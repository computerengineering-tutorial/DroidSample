package com.example.droidsample.input

import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityRequestPreparer
import androidx.annotation.RequiresApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.Executor

/**
 * Diagnostics wrapper around [AccessibilityManager], [AccessibilityServiceInfo],
 * and system accessibility/display settings.
 */
class AccessibilityDiagnostics(context: Context) {

    private val appContext: Context = context.applicationContext
    private val accessibilityManager: AccessibilityManager? =
        appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(android.os.Looper.getMainLooper()).post(runnable)
    }

    private val _snapshot = MutableStateFlow(buildSnapshot())

    /** Latest snapshot of accessibility state, enabled/installed services, and display/animation settings. */
    val snapshot: StateFlow<AccessibilityEnvironmentSnapshot> = _snapshot.asStateFlow()

    private var activeSubscription: ListenerHandle? = null
    private var activePreparer: AccessibilityRequestPreparer? = null

    /** Captures a fresh [AccessibilityEnvironmentSnapshot] and updates [snapshot]. */
    fun captureSnapshot(): AccessibilityEnvironmentSnapshot {
        return buildSnapshot().also { _snapshot.value = it }
    }

    /**
     * Registers platform accessibility state listeners to keep [snapshot] updated.
     * Pair with [stopListening].
     */
    fun startListening() {
        val manager = accessibilityManager ?: return
        if (activeSubscription != null) return
        activeSubscription = registerPlatformListeners(manager) {
            captureSnapshot()
        }
        captureSnapshot()
    }

    /** Unregisters any active accessibility listeners. */
    fun stopListening() {
        val handle = activeSubscription ?: return
        handle.unregister()
        activeSubscription = null
    }

    /**
     * Cold [Flow] emitting [AccessibilityEnvironmentSnapshot] whenever accessibility state
     * or enabled services change.
     */
    fun observeEnvironment(): Flow<AccessibilityEnvironmentSnapshot> = callbackFlow {
        val manager = accessibilityManager
        if (manager == null) {
            trySend(buildSnapshot())
            close()
            return@callbackFlow
        }

        trySend(buildSnapshot())
        val handle = registerPlatformListeners(manager) {
            trySend(buildSnapshot())
        }

        awaitClose {
            handle.unregister()
        }
    }.distinctUntilChanged()

    /**
     * Returns the accessibility-recommended timeout in milliseconds (API 29+), or
     * [originalTimeoutMs] on earlier API levels.
     */
    fun getRecommendedTimeoutMillis(
        originalTimeoutMs: Int,
        uiContentFlags: Int = 0,
    ): Int {
        val manager = accessibilityManager ?: return originalTimeoutMs
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            manager.getRecommendedTimeoutMillis(originalTimeoutMs, uiContentFlags)
        } else {
            originalTimeoutMs
        }
    }

    /**
     * Interrupts any ongoing accessibility feedback via [AccessibilityManager.interrupt].
     */
    fun interruptFeedback(): Boolean {
        val manager = accessibilityManager ?: return false
        if (!manager.isEnabled) return false
        manager.interrupt()
        return true
    }

    /**
     * Sends a diagnostic announcement [AccessibilityEvent] via [AccessibilityManager.sendAccessibilityEvent].
     */
    fun sendDiagnosticAnnouncement(message: String): Boolean {
        val manager = accessibilityManager ?: return false
        if (!manager.isEnabled) return false
        @Suppress("DEPRECATION")
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_ANNOUNCEMENT).apply {
            packageName = appContext.packageName
            className = AccessibilityDiagnostics::class.java.name
            text.add(message)
        }
        return runCatching {
            manager.sendAccessibilityEvent(event)
            true
        }.getOrDefault(false)
    }

    /**
     * Registers a sample [AccessibilityRequestPreparer] for [view] on API 27+ and immediately
     * detaches any previous preparer.
     */
    fun toggleRequestPreparer(view: View): Boolean {
        val manager = accessibilityManager ?: return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return false
        val existing = activePreparer
        if (existing != null) {
            manager.removeAccessibilityRequestPreparer(existing)
            activePreparer = null
            return false
        }
        val preparer = createRequestPreparer(view)
        manager.addAccessibilityRequestPreparer(preparer)
        activePreparer = preparer
        return true
    }

    /**
     * Inspects [view]'s [AccessibilityNodeInfo] tree, action list, focus, view-ID lookup,
     * and available extra data keys.
     */
    fun inspectRootViewAccessibilityNode(view: View): AccessibilityNodeInspection {
        @Suppress("DEPRECATION")
        val blankProbe = AccessibilityNodeInfo.obtain()
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            blankProbe.recycle()
        }

        val rootNode = view.createAccessibilityNodeInfo() ?: run {
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.obtain(view)
        }
        val actions = rootNode.actionList.orEmpty()
        val sampleActions = actions.take(8).map { action ->
            val label = action.label?.toString()?.takeIf { it.isNotBlank() }
            if (label != null) "${label}(0x${action.id.toString(16)})" else "0x${action.id.toString(16)}"
        }
        val extraData = rootNode.availableExtraData.orEmpty().map { it }
        val isSensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            rootNode.isAccessibilityDataSensitive
        } else {
            false
        }
        val viewIdMatches = runCatching {
            rootNode.findAccessibilityNodeInfosByViewId("${appContext.packageName}:id/content").size
        }.getOrDefault(0)
        val hasInputFocus = runCatching {
            rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != null
        }.getOrDefault(false)
        val hasA11yFocus = runCatching {
            rootNode.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY) != null
        }.getOrDefault(false)

        val treeBuilder = StringBuilder()
        appendNodeTree(rootNode, depth = 0, maxDepth = 2, out = treeBuilder)

        return AccessibilityNodeInspection(
            rootClassName = rootNode.className?.toString() ?: view::class.java.simpleName,
            childCount = rootNode.childCount,
            actionCount = actions.size,
            sampleActions = sampleActions,
            availableExtraData = extraData,
            isDataSensitive = isSensitive,
            viewIdMatchCount = viewIdMatches,
            hasInputFocusNode = hasInputFocus,
            hasAccessibilityFocusNode = hasA11yFocus,
            treeSummary = treeBuilder.toString().trimEnd(),
        )
    }

    /**
     * Builds a sample [GestureDescription] using [GestureDescription.Builder] and
     * [GestureDescription.StrokeDescription] (API 24+/26+).
     */
    fun buildSampleGestureDescription(displayId: Int = 0): GestureDescriptionSample {
        val path = Path().apply {
            moveTo(120f, 320f)
            lineTo(420f, 320f)
        }
        val stroke = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            GestureDescription.StrokeDescription(path, 0L, 250L, false)
        } else {
            GestureDescription.StrokeDescription(path, 0L, 250L)
        }
        val builder = GestureDescription.Builder().addStroke(stroke)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setDisplayId(displayId)
        }
        val description = builder.build()
        val resolvedDisplayId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            description.displayId
        } else {
            displayId
        }
        val primaryStroke = description.getStroke(0)
        val willContinue = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            primaryStroke.willContinue()
        } else {
            false
        }
        val summary = "strokes=${description.strokeCount}/${GestureDescription.getMaxStrokeCount()}, " +
            "duration=${primaryStroke.duration}ms (max=${GestureDescription.getMaxGestureDuration()}ms), " +
            "start=${primaryStroke.startTime}ms, displayId=$resolvedDisplayId, willContinue=$willContinue"

        return GestureDescriptionSample(
            strokeCount = description.strokeCount,
            maxStrokeCount = GestureDescription.getMaxStrokeCount(),
            maxGestureDurationMs = GestureDescription.getMaxGestureDuration(),
            strokeDurationMs = primaryStroke.duration,
            willContinue = willContinue,
            displayId = resolvedDisplayId,
            summary = summary,
        )
    }

    private fun appendNodeTree(
        node: AccessibilityNodeInfo,
        depth: Int,
        maxDepth: Int,
        out: StringBuilder,
    ) {
        val indent = "  ".repeat(depth)
        val cls = node.className?.toString()?.substringAfterLast('.') ?: "Node"
        out.append("$indent- $cls (children=${node.childCount}, actions=${node.actionList.size})\n")
        if (depth >= maxDepth) return
        val limit = minOf(node.childCount, 4)
        for (i in 0 until limit) {
            val child = node.getChild(i) ?: continue
            appendNodeTree(child, depth + 1, maxDepth, out)
        }
        if (node.childCount > limit) {
            out.append("$indent  ... (+${node.childCount - limit} more)\n")
        }
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private fun createRequestPreparer(view: View): AccessibilityRequestPreparer {
        return object : AccessibilityRequestPreparer(
            view,
            AccessibilityRequestPreparer.REQUEST_TYPE_EXTRA_DATA,
        ) {
            override fun onPrepareExtraData(
                virtualViewId: Int,
                extraDataKey: String?,
                args: android.os.Bundle?,
                requestCompleteCallback: android.os.Message,
            ) {
                requestCompleteCallback.sendToTarget()
            }
        }
    }

    private fun registerPlatformListeners(
        manager: AccessibilityManager,
        onChanged: () -> Unit,
    ): ListenerHandle {
        val stateListener = AccessibilityManager.AccessibilityStateChangeListener { onChanged() }
        val touchListener = AccessibilityManager.TouchExplorationStateChangeListener { onChanged() }
        manager.addAccessibilityStateChangeListener(stateListener)
        manager.addTouchExplorationStateChangeListener(touchListener)

        val servicesListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = AccessibilityManager.AccessibilityServicesStateChangeListener { onChanged() }
            manager.addAccessibilityServicesStateChangeListener(listener)
            listener
        } else null

        val audioDescListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val listener = AccessibilityManager.AudioDescriptionRequestedChangeListener { onChanged() }
            manager.addAudioDescriptionRequestedChangeListener(mainExecutor, listener)
            listener
        } else null

        val highContrastListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            val listener = AccessibilityManager.HighContrastTextStateChangeListener { onChanged() }
            manager.addHighContrastTextStateChangeListener(mainExecutor, listener)
            listener
        } else null

        return ListenerHandle {
            manager.removeAccessibilityStateChangeListener(stateListener)
            manager.removeTouchExplorationStateChangeListener(touchListener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && servicesListener != null) {
                manager.removeAccessibilityServicesStateChangeListener(servicesListener)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && audioDescListener != null) {
                manager.removeAudioDescriptionRequestedChangeListener(audioDescListener)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && highContrastListener != null) {
                manager.removeHighContrastTextStateChangeListener(highContrastListener)
            }
        }
    }

    private fun buildSnapshot(): AccessibilityEnvironmentSnapshot {
        val manager = accessibilityManager
        val isEnabled = manager?.isEnabled == true
        val isTouchExploration = manager?.isTouchExplorationEnabled == true
        val enabledServices = manager
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .orEmpty()
            .map(::mapServiceInfo)

        val installedServices = manager
            ?.installedAccessibilityServiceList
            .orEmpty()
            .map(::mapServiceInfo)

        @Suppress("DEPRECATION")
        manager?.accessibilityServiceList

        val resolver = appContext.contentResolver
        val fontScale = appContext.resources.configuration.fontScale
        val animatorDurationScale = readGlobalFloat(
            Settings.Global.ANIMATOR_DURATION_SCALE,
            defaultValue = 1.0f,
        )
        val transitionAnimationScale = readGlobalFloat(
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            defaultValue = 1.0f,
        )
        val windowAnimationScale = readGlobalFloat(
            Settings.Global.WINDOW_ANIMATION_SCALE,
            defaultValue = 1.0f,
        )
        val highContrastText = runCatching {
            Settings.Secure.getInt(resolver, HIGH_TEXT_CONTRAST_ENABLED_KEY, 0) == 1
        }.getOrDefault(false)

        val audioDescriptionRequested = if (
            manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            manager.isAudioDescriptionRequested
        } else {
            false
        }

        val a11yButtonSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            AccessibilityManager.isAccessibilityButtonSupported()
        } else false

        val platformHighContrast = if (
            manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA
        ) {
            manager.isHighContrastTextEnabled
        } else highContrastText

        val fromA11yTool = if (
            manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        ) {
            manager.isRequestFromAccessibilityTool
        } else false

        val focusColor = if (
            manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            manager.accessibilityFocusColor
        } else 0

        val focusStrokeWidth = if (
            manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            manager.accessibilityFocusStrokeWidth
        } else 0

        return AccessibilityEnvironmentSnapshot(
            isEnabled = isEnabled,
            isTouchExplorationEnabled = isTouchExploration,
            enabledServices = enabledServices,
            fontScale = fontScale,
            animatorDurationScale = animatorDurationScale,
            transitionAnimationScale = transitionAnimationScale,
            windowAnimationScale = windowAnimationScale,
            highContrastTextEnabled = highContrastText,
            isAudioDescriptionRequested = audioDescriptionRequested,
            capturedAtMs = System.currentTimeMillis(),
            installedServices = installedServices,
            isAccessibilityButtonSupported = a11yButtonSupported,
            isHighContrastPlatformEnabled = platformHighContrast,
            isRequestFromAccessibilityTool = fromA11yTool,
            focusColor = focusColor,
            focusStrokeWidth = focusStrokeWidth,
        )
    }

    private fun readGlobalFloat(key: String, defaultValue: Float): Float {
        return runCatching {
            Settings.Global.getFloat(appContext.contentResolver, key, defaultValue)
        }.getOrDefault(defaultValue)
    }

    private fun mapServiceInfo(info: AccessibilityServiceInfo): AccessibilityServiceSummary {
        val pm = appContext.packageManager
        val serviceComponent = info.resolveInfo?.serviceInfo
        val packageName = serviceComponent?.packageName.orEmpty()
        val label = info.resolveInfo?.loadLabel(pm)?.toString()
            ?: info.id
            ?: "Unknown Service"

        @Suppress("DEPRECATION")
        val descFallback = info.description
        val loadedDesc = info.loadDescription(pm).orEmpty().ifBlank { descFallback.orEmpty() }
        val loadedSummary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            info.loadSummary(pm)?.toString().orEmpty()
        } else ""
        val loadedIntro = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            info.loadIntro(pm)?.toString().orEmpty()
        } else ""

        val interactiveTimeout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.interactiveUiTimeoutMillis
        } else 0
        val nonInteractiveTimeout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.nonInteractiveUiTimeoutMillis
        } else 0
        val motionSources = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.motionEventSources
        } else 0
        val tileService = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.tileServiceName.orEmpty()
        } else ""
        val isA11yTool = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.isAccessibilityTool
        } else false

        return AccessibilityServiceSummary(
            id = info.id.orEmpty(),
            packageName = packageName,
            label = label,
            feedbackTypes = decodeFeedbackTypes(info.feedbackType),
            capabilities = decodeCapabilities(info.capabilities),
            description = loadedDesc,
            intro = loadedIntro,
            summary = loadedSummary,
            flagsDecoded = decodeFlags(info.flags),
            interactiveUiTimeoutMs = interactiveTimeout,
            nonInteractiveUiTimeoutMs = nonInteractiveTimeout,
            motionEventSources = motionSources,
            settingsActivityName = info.settingsActivityName.orEmpty(),
            tileServiceName = tileService,
            isAccessibilityTool = isA11yTool,
            canRetrieveWindowContent = (info.capabilities and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT) != 0,
        )
    }

    private fun decodeFeedbackTypes(feedbackType: Int): List<String> = buildList {
        val masks = listOf(
            AccessibilityServiceInfo.FEEDBACK_SPOKEN,
            AccessibilityServiceInfo.FEEDBACK_HAPTIC,
            AccessibilityServiceInfo.FEEDBACK_AUDIBLE,
            AccessibilityServiceInfo.FEEDBACK_VISUAL,
            AccessibilityServiceInfo.FEEDBACK_GENERIC,
            AccessibilityServiceInfo.FEEDBACK_BRAILLE,
        )
        masks.forEach { mask ->
            if (hasFlag(feedbackType, mask)) {
                add(AccessibilityServiceInfo.feedbackTypeToString(mask))
            }
        }
    }

    private fun decodeCapabilities(capabilities: Int): List<String> = buildList {
        val masks = buildList {
            add(AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT)
            add(AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_TOUCH_EXPLORATION)
            add(AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS)
            add(AccessibilityServiceInfo.CAPABILITY_CAN_CONTROL_MAGNIFICATION)
            add(AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES)
            @Suppress("DEPRECATION")
            add(AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_ENHANCED_WEB_ACCESSIBILITY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FINGERPRINT_GESTURES)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT)
            }
        }
        masks.forEach { mask ->
            if (hasFlag(capabilities, mask)) {
                add(AccessibilityServiceInfo.capabilityToString(mask))
            }
        }
    }

    private fun decodeFlags(flags: Int): List<String> = buildList {
        val masks = buildList {
            add(AccessibilityServiceInfo.DEFAULT)
            add(AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS)
            add(AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE)
            @Suppress("DEPRECATION")
            add(AccessibilityServiceInfo.FLAG_REQUEST_ENHANCED_WEB_ACCESSIBILITY)
            add(AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS)
            add(AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS)
            add(AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(AccessibilityServiceInfo.FLAG_ENABLE_ACCESSIBILITY_VOLUME)
                add(AccessibilityServiceInfo.FLAG_REQUEST_ACCESSIBILITY_BUTTON)
                add(AccessibilityServiceInfo.FLAG_REQUEST_FINGERPRINT_GESTURES)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(AccessibilityServiceInfo.FLAG_REQUEST_SHORTCUT_WARNING_DIALOG_SPOKEN_FEEDBACK)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(AccessibilityServiceInfo.FLAG_REQUEST_MULTI_FINGER_GESTURES)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AccessibilityServiceInfo.FLAG_REQUEST_2_FINGER_PASSTHROUGH)
                add(AccessibilityServiceInfo.FLAG_SERVICE_HANDLES_DOUBLE_TAP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(AccessibilityServiceInfo.FLAG_INPUT_METHOD_EDITOR)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(AccessibilityServiceInfo.FLAG_SEND_MOTION_EVENTS)
            }
        }
        masks.forEach { mask ->
            if (hasFlag(flags, mask)) {
                AccessibilityServiceInfo.flagToString(mask)?.let(::add)
            }
        }
    }

    private fun hasFlag(mask: Int, flag: Int): Boolean = (mask and flag) == flag

    private fun interface ListenerHandle {
        fun unregister()
    }

    private companion object {
        const val HIGH_TEXT_CONTRAST_ENABLED_KEY = "high_text_contrast_enabled"
    }
}
