package com.example.droidsample.input

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Diagnostics wrapper around [AccessibilityManager] and system accessibility/display settings.
 */
class AccessibilityDiagnostics(context: Context) {

    private val appContext: Context = context.applicationContext
    private val accessibilityManager: AccessibilityManager? =
        appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager

    private val _snapshot = MutableStateFlow(buildSnapshot())

    /** Latest snapshot of accessibility state, enabled services, and display/animation settings. */
    val snapshot: StateFlow<AccessibilityEnvironmentSnapshot> = _snapshot.asStateFlow()

    private var activeSubscription: ListenerHandle? = null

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
        } else {
            null
        }

        return ListenerHandle {
            manager.removeAccessibilityStateChangeListener(stateListener)
            manager.removeTouchExplorationStateChangeListener(touchListener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && servicesListener != null) {
                manager.removeAccessibilityServicesStateChangeListener(servicesListener)
            }
        }
    }

    private fun buildSnapshot(): AccessibilityEnvironmentSnapshot {
        val manager = accessibilityManager
        val isEnabled = manager?.isEnabled == true
        val isTouchExploration = manager?.isTouchExplorationEnabled == true
        val services = manager
            ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .orEmpty()
            .map(::mapServiceInfo)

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

        return AccessibilityEnvironmentSnapshot(
            isEnabled = isEnabled,
            isTouchExplorationEnabled = isTouchExploration,
            enabledServices = services,
            fontScale = fontScale,
            animatorDurationScale = animatorDurationScale,
            transitionAnimationScale = transitionAnimationScale,
            windowAnimationScale = windowAnimationScale,
            highContrastTextEnabled = highContrastText,
            isAudioDescriptionRequested = audioDescriptionRequested,
            capturedAtMs = System.currentTimeMillis(),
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

        return AccessibilityServiceSummary(
            id = info.id.orEmpty(),
            packageName = packageName,
            label = label,
            feedbackTypes = decodeFeedbackTypes(info.feedbackType),
            capabilities = decodeCapabilities(info.capabilities),
        )
    }

    private fun decodeFeedbackTypes(feedbackType: Int): List<String> = buildList {
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_SPOKEN)) add("SPOKEN")
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_HAPTIC)) add("HAPTIC")
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_AUDIBLE)) add("AUDIBLE")
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_VISUAL)) add("VISUAL")
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_GENERIC)) add("GENERIC")
        if (hasFlag(feedbackType, AccessibilityServiceInfo.FEEDBACK_BRAILLE)) add("BRAILLE")
    }

    private fun decodeCapabilities(capabilities: Int): List<String> = buildList {
        if (hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT)) {
            add("RETRIEVE_WINDOW_CONTENT")
        }
        if (hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_TOUCH_EXPLORATION)) {
            add("TOUCH_EXPLORATION")
        }
        if (hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FILTER_KEY_EVENTS)) {
            add("FILTER_KEY_EVENTS")
        }
        if (hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_CONTROL_MAGNIFICATION)) {
            add("CONTROL_MAGNIFICATION")
        }
        if (hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES)) {
            add("PERFORM_GESTURES")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_REQUEST_FINGERPRINT_GESTURES)
        ) {
            add("FINGERPRINT_GESTURES")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            hasFlag(capabilities, AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT)
        ) {
            add("TAKE_SCREENSHOT")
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
