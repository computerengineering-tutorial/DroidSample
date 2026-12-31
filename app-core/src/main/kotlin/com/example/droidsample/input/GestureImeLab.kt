package com.example.droidsample.input

import android.content.Context
import android.content.Intent
import android.gesture.Gesture
import android.gesture.GestureLibraries
import android.gesture.GestureLibrary
import android.graphics.Color
import android.graphics.RectF
import android.inputmethodservice.ExtractEditText
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.View
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.DeleteGesture
import android.view.inputmethod.DeleteRangeGesture
import android.view.inputmethod.EditorBoundsInfo
import android.view.inputmethod.HandwritingGesture
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.InputMethodSubtype
import android.view.inputmethod.InsertGesture
import android.view.inputmethod.SelectGesture
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Diagnostics and interactive lab for [android.gesture.GestureLibrary] stroke recognition
 * and [InputMethodManager] / stylus handwriting & [HandwritingGesture] capabilities.
 */
class GestureImeLab(context: Context) {

    private val appContext: Context = context.applicationContext
    private val inputMethodManager: InputMethodManager? =
        appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    private val gestureLibrary: GestureLibrary =
        GestureLibraries.fromPrivateFile(appContext, GESTURE_STORE_FILE).apply {
            load()
        }

    private var lastGesture: Gesture? = null

    private val _gestureSummary = MutableStateFlow(buildGestureSummary(emptyList(), null))

    /** Current state of the private [GestureLibrary] and last recognized gesture. */
    val gestureSummary: StateFlow<GestureLibrarySummary> = _gestureSummary.asStateFlow()

    private val _imeReport = MutableStateFlow(buildImeReport())

    /** Current [InputMethodManager] and stylus handwriting diagnostics report. */
    val imeReport: StateFlow<ImeStylusReport> = _imeReport.asStateFlow()

    /** Refreshes both [gestureSummary] and [imeReport]. */
    fun refreshAll() {
        _gestureSummary.value = buildGestureSummary(_gestureSummary.value.lastRecognized, lastGesture)
        _imeReport.value = buildImeReport()
    }

    /**
     * Recognizes [gesture] against the private [GestureLibrary] and updates [gestureSummary].
     */
    fun recognizeGesture(gesture: Gesture): List<GesturePredictionResult> {
        lastGesture = gesture
        gesture.toBitmap(64, 64, 4, Color.CYAN)
        val predictions = gestureLibrary.recognize(gesture)
            .map { pred -> GesturePredictionResult(name = pred.name, score = pred.score) }
            .sortedByDescending { it.score }
            .take(5)
        _gestureSummary.value = buildGestureSummary(predictions, gesture)
        return predictions
    }

    /**
     * Saves [gesture] under [name] into the private [GestureLibrary] and persists to disk.
     */
    fun saveGesture(name: String, gesture: Gesture): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        lastGesture = gesture
        gestureLibrary.addGesture(trimmed, gesture)
        val saved = gestureLibrary.save()
        _gestureSummary.value = buildGestureSummary(_gestureSummary.value.lastRecognized, gesture)
        return saved
    }

    /**
     * Removes all templates named [name] from the private [GestureLibrary].
     */
    fun removeGestureEntry(name: String): Boolean {
        gestureLibrary.removeEntry(name)
        val saved = gestureLibrary.save()
        _gestureSummary.value = buildGestureSummary(emptyList(), lastGesture)
        return saved
    }

    /**
     * Triggers [InputMethodManager.startStylusHandwriting] for [view] on API 33+.
     */
    fun startStylusHandwriting(view: View): String {
        val imm = inputMethodManager ?: return "InputMethodManager unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return "Stylus handwriting requires Android 13 (API 33)+"
        }
        return runCatching {
            imm.startStylusHandwriting(view)
            "Requested startStylusHandwriting()"
        }.getOrElse { "Failed: ${it.message}" }
    }

    /**
     * Prepares or accepts stylus handwriting delegation for [view] on API 34+.
     */
    fun triggerHandwritingDelegation(view: View, accept: Boolean): String {
        val imm = inputMethodManager ?: return "InputMethodManager unavailable"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return "Handwriting delegation requires Android 14 (API 34)+"
        }
        return runCatching {
            if (accept) {
                val accepted = imm.acceptStylusHandwritingDelegation(view)
                "acceptStylusHandwritingDelegation() -> $accepted"
            } else {
                imm.prepareStylusHandwritingDelegation(view)
                "prepareStylusHandwritingDelegation() called"
            }
        }.getOrElse { "Failed: ${it.message}" }
    }

    /**
     * Returns an [Intent] to open language or stylus handwriting settings for [imeId], if supported.
     */
    fun createImeSettingsIntent(imeId: String, stylusSettings: Boolean): Intent? {
        val imm = inputMethodManager ?: return null
        val info = imm.inputMethodList.firstOrNull { it.id == imeId } ?: return null
        return if (stylusSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.createStylusHandwritingSettingsActivityIntent()
        } else if (!stylusSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            info.createImeLanguageSettingsActivityIntent()
        } else {
            null
        }
    }

    /**
     * Formats a [HandwritingGesture] instance into a human-readable diagnostic string (API 34+).
     */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    fun describeHandwritingGesture(gesture: HandwritingGesture?): String {
        if (gesture == null) {
            return "Ready (API 34+): DeleteGesture / SelectGesture / InsertGesture | Granularity: CHAR=${HandwritingGesture.GRANULARITY_CHARACTER}, WORD=${HandwritingGesture.GRANULARITY_WORD}"
        }
        val fallback = gesture.fallbackText.orEmpty()
        return when (gesture) {
            is DeleteGesture -> "DeleteGesture(area=${gesture.deletionArea}, granularity=${gesture.granularity}, fallback='$fallback')"
            is DeleteRangeGesture -> "DeleteRangeGesture(start=${gesture.deletionStartArea}, end=${gesture.deletionEndArea}, granularity=${gesture.granularity}, fallback='$fallback')"
            is SelectGesture -> "SelectGesture(area=${gesture.selectionArea}, granularity=${gesture.granularity}, fallback='$fallback')"
            is InsertGesture -> "InsertGesture(point=${gesture.insertionPoint}, text='${gesture.textToInsert}', fallback='$fallback')"
            else -> "${gesture::class.java.simpleName}(fallback='$fallback')"
        }
    }

    /**
     * Inspects active and enabled [InputMethodSubtype] entries via [InputMethodManager]
     * and summarizes [InputMethodService] / [ExtractEditText] lifecycle capabilities.
     */
    fun inspectActiveImeSubtypes(): ImeSubtypeInspection {
        val imm = inputMethodManager
        val currentInfo: InputMethodInfo? = if (imm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { imm.currentInputMethodInfo }.getOrNull()
        } else {
            imm?.enabledInputMethodList?.firstOrNull()
        }
        val currentSubtype = runCatching { imm?.currentInputMethodSubtype }.getOrNull()
        val lastSubtype = runCatching { imm?.lastInputMethodSubtype }.getOrNull()
        val enabledSubtypes = if (imm != null) {
            runCatching { imm.getEnabledInputMethodSubtypeList(currentInfo, true) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val formattedSubtypes = enabledSubtypes.map { formatSubtype(it) }
        @Suppress("DEPRECATION")
        val backDispositions = "DEFAULT=${InputMethodService.BACK_DISPOSITION_DEFAULT}, " +
            "DISMISS=${InputMethodService.BACK_DISPOSITION_WILL_DISMISS}, " +
            "KEEP=${InputMethodService.BACK_DISPOSITION_WILL_NOT_DISMISS}, " +
            "NONE=${InputMethodService.BACK_DISPOSITION_ADJUST_NOTHING}"
        val imsSummary = buildString {
            append("${InputMethodService::class.java.simpleName} ")
            append("(back=[$backDispositions]) | ")
            append("${ExtractEditText::class.java.simpleName}: fullscreen extract host ")
            append("(isInputMethodTarget, startInternalChanges/finishInternalChanges, setExtractedText)")
        }
        return ImeSubtypeInspection(
            currentImeId = currentInfo?.id ?: "Unavailable (API 34+ or no enabled IME)",
            currentSubtypeLocale = currentSubtype?.let { resolveSubtypeLocale(it) } ?: "None",
            currentSubtypeMode = currentSubtype?.mode?.ifBlank { "default" } ?: "None",
            lastSubtypeLocale = lastSubtype?.let { resolveSubtypeLocale(it) } ?: "None",
            enabledSubtypes = formattedSubtypes,
            inputMethodServiceSummary = imsSummary,
        )
    }

    /**
     * Builds a diagnostic [EditorBoundsInfo] (API 33+) and [DeleteRangeGesture] (API 34+) sample.
     */
    fun buildEditorBoundsAndDeleteRangeSample(): EditorBoundsDeleteRangeSample {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return EditorBoundsDeleteRangeSample(
                editorBounds = "Requires Android 13 (API 33)+",
                handwritingBounds = "Requires Android 13 (API 33)+",
                deleteRangeSummary = "Requires Android 14 (API 34)+",
                supported = false,
            )
        }
        val boundsInfo = EditorBoundsInfo.Builder()
            .setEditorBounds(RectF(0f, 0f, 640f, 120f))
            .setHandwritingBounds(RectF(-16f, -16f, 656f, 136f))
            .build()
        val deleteRangeText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val gesture = DeleteRangeGesture.Builder()
                .setDeletionStartArea(RectF(10f, 10f, 80f, 50f))
                .setDeletionEndArea(RectF(200f, 10f, 280f, 50f))
                .setGranularity(HandwritingGesture.GRANULARITY_WORD)
                .setFallbackText("delete range")
                .build()
            describeHandwritingGesture(gesture)
        } else {
            "DeleteRangeGesture requires Android 14 (API 34)+"
        }
        return EditorBoundsDeleteRangeSample(
            editorBounds = boundsInfo.editorBounds?.toShortString() ?: "null",
            handwritingBounds = boundsInfo.handwritingBounds?.toShortString() ?: "null",
            deleteRangeSummary = deleteRangeText,
            supported = true,
        )
    }

    private fun resolveSubtypeLocale(subtype: InputMethodSubtype): String {
        val tag = subtype.languageTag
        if (!tag.isNullOrBlank()) return tag
        @Suppress("DEPRECATION")
        return subtype.locale.ifBlank { "und" }
    }

    private fun formatSubtype(subtype: InputMethodSubtype): String {
        val locale = resolveSubtypeLocale(subtype)
        val mode = subtype.mode.ifBlank { "default" }
        return "$locale ($mode, aux=${subtype.isAuxiliary}, override=${subtype.overridesImplicitlyEnabledSubtype()})"
    }

    private fun buildGestureSummary(
        predictions: List<GesturePredictionResult>,
        gesture: Gesture?,
    ): GestureLibrarySummary {
        val entries = gestureLibrary.gestureEntries.orEmpty().sorted()
        entries.firstOrNull()?.let { first -> gestureLibrary.getGestures(first) }
        val bounds = gesture?.boundingBox
        val boundsText = if (bounds != null) {
            "[${bounds.left.toInt()},${bounds.top.toInt()}..${bounds.right.toInt()},${bounds.bottom.toInt()}]"
        } else {
            "N/A"
        }
        return GestureLibrarySummary(
            totalEntries = entries.size,
            entryNames = entries,
            lastRecognized = predictions,
            lastStrokeCount = gesture?.strokesCount ?: 0,
            lastLengthPx = gesture?.length ?: 0f,
            lastBoundsSummary = boundsText,
        )
    }

    private fun buildImeReport(): ImeStylusReport {
        val imm = inputMethodManager
        val enabled = imm?.enabledInputMethodList.orEmpty()
        val enabledIds = enabled.map { it.id }.toSet()
        val installed = imm?.inputMethodList.orEmpty()

        val stylusAvail = if (imm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { imm.isStylusHandwritingAvailable }.getOrDefault(false)
        } else false

        val connectionlessAvail = if (imm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { imm.isConnectionlessStylusHandwritingAvailable }.getOrDefault(false)
        } else false

        val gestureNotes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            describeHandwritingGesture(null)
        } else {
            "HandwritingGesture APIs require Android 14 (API 34)+"
        }

        return ImeStylusReport(
            isAcceptingText = imm?.isAcceptingText == true,
            isActive = imm?.isActive == true,
            isStylusHandwritingAvailable = stylusAvail,
            isConnectionlessStylusHandwritingAvailable = connectionlessAvail,
            enabledImes = enabled.map { mapImeInfo(it, isEnabled = true) },
            installedImes = installed.map { mapImeInfo(it, isEnabled = it.id in enabledIds) },
            cursorAnchorSummary = buildSampleCursorAnchorSummary(),
            handwritingGestureNotes = gestureNotes,
        )
    }

    private fun mapImeInfo(info: InputMethodInfo, isEnabled: Boolean): ImeEntrySummary {
        val supportsStylus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            info.supportsStylusHandwriting()
        } else false
        val supportsConnectionless = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            info.supportsConnectionlessStylusHandwriting()
        } else false

        return ImeEntrySummary(
            id = info.id,
            packageName = info.packageName,
            serviceName = info.serviceName,
            settingsActivity = info.settingsActivity,
            subtypeCount = info.subtypeCount,
            supportsStylusHandwriting = supportsStylus,
            supportsConnectionlessStylusHandwriting = supportsConnectionless,
            isEnabled = isEnabled,
        )
    }

    private fun buildSampleCursorAnchorSummary(): String {
        val info = CursorAnchorInfo.Builder()
            .setSelectionRange(0, 5)
            .setComposingText(0, "Hello")
            .setInsertionMarkerLocation(12f, 4f, 20f, 24f, CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION)
            .build()
        val base = "sel=[${info.selectionStart}..${info.selectionEnd}] comp='${info.composingText}' marker=(x=${info.insertionMarkerHorizontal}, top=${info.insertionMarkerTop}, base=${info.insertionMarkerBaseline}, bot=${info.insertionMarkerBottom})"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val lines = info.visibleLineBounds.size
            val hasAppearance = info.textAppearanceInfo != null
            "$base | lines=$lines appearance=$hasAppearance"
        } else {
            base
        }
    }

    private companion object {
        const val GESTURE_STORE_FILE = "droidsample_gestures"
    }
}
