package com.example.droidsample.display

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Manages Picture-in-Picture (PiP) configuration and Multi-Window mode inspection.
 *
 * Wraps [PictureInPictureParams.Builder] (API 26+), `setAutoEnterEnabled` /
 * `setSeamlessResizeEnabled` (API 31+), `setTitle` / `setSubtitle` /
 * `setExpandedAspectRatio` / `setCloseAction` (API 33+), [RemoteAction] construction,
 * [Rational] inspection, and [Activity.isInPictureInPictureMode] /
 * [Activity.isInMultiWindowMode] state queries.
 */
class PipAndMultiWindowController(context: Context) {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(
        PipConfigState(isPipSupported = isPipSupported())
    )

    /**
     * Current PiP and Multi-Window state for UI binding.
     */
    val state: StateFlow<PipConfigState> = _state.asStateFlow()

    /**
     * Returns true if the device supports Picture-in-Picture (API 26+ with system feature).
     */
    fun isPipSupported(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    /**
     * Reads [Activity.isInPictureInPictureMode] and [Activity.isInMultiWindowMode] and updates [state].
     */
    fun refreshWindowModeState(activity: Activity): PipConfigState {
        val updated = _state.value.copy(
            isPipSupported = isPipSupported(),
            isInPipMode = activity.isInPictureInPictureMode,
            isInMultiWindowMode = activity.isInMultiWindowMode,
            lastError = null
        )
        _state.value = updated
        return updated
    }

    /**
     * Parses and inspects a [Rational] string (e.g. `"16/9"`, `"4/3"`, `"NaN"`).
     */
    fun inspectRational(raw: String): String = runCatching {
        val r = Rational.parseRational(raw.trim())
        val kind = when {
            r.isNaN -> "NaN"
            r.isInfinite -> "Infinite"
            r.isZero -> "Zero"
            r.isFinite -> String.format(Locale.US, "%.3f", r.toDouble())
            else -> "${r.toFloat()}"
        }
        "${r.numerator}/${r.denominator} ($kind)"
    }.getOrElse { "Invalid Rational: ${it.message}" }

    /**
     * Builds a [RemoteAction] for use in Picture-in-Picture controls (API 26+).
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildRemoteAction(
        icon: Icon,
        title: String,
        contentDescription: String,
        pendingIntent: PendingIntent,
        enabled: Boolean = true,
        shouldShowIcon: Boolean = true,
    ): RemoteAction {
        return RemoteAction(icon, title, contentDescription, pendingIntent).apply {
            isEnabled = enabled
            setShouldShowIcon(shouldShowIcon)
        }
    }

    /**
     * Builds [PictureInPictureParams] (API 26+) with aspect ratio, optional [RemoteAction] list,
     * [sourceRectHint], API 31+ `autoEnterEnabled` / `seamlessResizeEnabled`, and API 33+
     * `title`, `subtitle`, `expandedAspectRatio`, and `closeAction`.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        aspectRatioNumerator: Int = 16,
        aspectRatioDenominator: Int = 9,
        autoEnterEnabled: Boolean = true,
        seamlessResizeEnabled: Boolean = true,
        actions: List<RemoteAction> = emptyList(),
        title: String = "DroidSample PiP",
        subtitle: String = "Video Lab",
        expandedAspectRatio: Rational? = null,
        closeAction: RemoteAction? = null,
        sourceRectHint: Rect? = null,
    ): PictureInPictureParams {
        validateAspectRatio(aspectRatioNumerator, aspectRatioDenominator)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(aspectRatioNumerator, aspectRatioDenominator))
            .setActions(actions)

        if (sourceRectHint != null) {
            builder.setSourceRectHint(sourceRectHint)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(seamlessResizeEnabled)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            builder.setTitle(title)
            builder.setSubtitle(subtitle)
            if (expandedAspectRatio != null) {
                builder.setExpandedAspectRatio(expandedAspectRatio)
            }
            if (closeAction != null) {
                builder.setCloseAction(closeAction)
            }
        }

        return builder.build()
    }

    /**
     * Updates [activity]'s Picture-in-Picture parameters without immediately entering PiP mode.
     */
    fun updatePipParams(
        activity: Activity,
        aspectRatioNumerator: Int = _state.value.aspectRatioNumerator,
        aspectRatioDenominator: Int = _state.value.aspectRatioDenominator,
        autoEnterEnabled: Boolean = _state.value.autoEnterEnabled,
        seamlessResizeEnabled: Boolean = _state.value.seamlessResizeEnabled
    ): Result<PipConfigState> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isPipSupported()) {
            return unsupportedFailure()
        }
        return updatePipParamsApi26(
            activity = activity,
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = emptyList()
        )
    }

    /**
     * Updates [activity]'s Picture-in-Picture parameters with custom [RemoteAction] controls (API 26+).
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun updatePipParamsApi26(
        activity: Activity,
        aspectRatioNumerator: Int = _state.value.aspectRatioNumerator,
        aspectRatioDenominator: Int = _state.value.aspectRatioDenominator,
        autoEnterEnabled: Boolean = _state.value.autoEnterEnabled,
        seamlessResizeEnabled: Boolean = _state.value.seamlessResizeEnabled,
        actions: List<RemoteAction> = emptyList(),
        title: String = _state.value.title,
        subtitle: String = _state.value.subtitle,
        expandedAspectRatio: Rational? = null,
        closeAction: RemoteAction? = null,
        sourceRectHint: Rect? = null,
    ): Result<PipConfigState> = runCatching {
        check(isPipSupported()) { "Picture-in-Picture is not supported on this device" }
        val params = buildPipParams(
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = actions,
            title = title,
            subtitle = subtitle,
            expandedAspectRatio = expandedAspectRatio,
            closeAction = closeAction,
            sourceRectHint = sourceRectHint,
        )
        activity.setPictureInPictureParams(params)
        val updated = snapshotFromParams(
            activity = activity,
            params = params,
            fallbackNumerator = aspectRatioNumerator,
            fallbackDenominator = aspectRatioDenominator,
            fallbackAutoEnter = autoEnterEnabled,
            fallbackSeamless = seamlessResizeEnabled,
            fallbackTitle = title,
            fallbackSubtitle = subtitle,
        )
        _state.value = updated
        updated
    }.onFailure { error ->
        _state.value = _state.value.copy(lastError = error.message)
    }

    /**
     * Enters Picture-in-Picture mode on [activity] with the configured aspect ratio and flags.
     */
    fun enterPipMode(
        activity: Activity,
        aspectRatioNumerator: Int = _state.value.aspectRatioNumerator,
        aspectRatioDenominator: Int = _state.value.aspectRatioDenominator,
        autoEnterEnabled: Boolean = _state.value.autoEnterEnabled,
        seamlessResizeEnabled: Boolean = _state.value.seamlessResizeEnabled
    ): Result<PipConfigState> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isPipSupported()) {
            return unsupportedFailure()
        }
        return enterPipModeApi26(
            activity = activity,
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = emptyList()
        )
    }

    /**
     * Enters Picture-in-Picture mode on [activity] with custom [RemoteAction] controls (API 26+).
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun enterPipModeApi26(
        activity: Activity,
        aspectRatioNumerator: Int = _state.value.aspectRatioNumerator,
        aspectRatioDenominator: Int = _state.value.aspectRatioDenominator,
        autoEnterEnabled: Boolean = _state.value.autoEnterEnabled,
        seamlessResizeEnabled: Boolean = _state.value.seamlessResizeEnabled,
        actions: List<RemoteAction> = emptyList(),
        title: String = _state.value.title,
        subtitle: String = _state.value.subtitle,
        expandedAspectRatio: Rational? = null,
        closeAction: RemoteAction? = null,
        sourceRectHint: Rect? = null,
    ): Result<PipConfigState> = runCatching {
        check(isPipSupported()) { "Picture-in-Picture is not supported on this device" }
        val params = buildPipParams(
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = actions,
            title = title,
            subtitle = subtitle,
            expandedAspectRatio = expandedAspectRatio,
            closeAction = closeAction,
            sourceRectHint = sourceRectHint,
        )
        val entered = activity.enterPictureInPictureMode(params)
        check(entered) { "Activity could not enter Picture-in-Picture mode" }

        val updated = snapshotFromParams(
            activity = activity,
            params = params,
            fallbackNumerator = aspectRatioNumerator,
            fallbackDenominator = aspectRatioDenominator,
            fallbackAutoEnter = autoEnterEnabled,
            fallbackSeamless = seamlessResizeEnabled,
            fallbackTitle = title,
            fallbackSubtitle = subtitle,
        )
        _state.value = updated
        updated
    }.onFailure { error ->
        _state.value = _state.value.copy(lastError = error.message)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun snapshotFromParams(
        activity: Activity,
        params: PictureInPictureParams,
        fallbackNumerator: Int,
        fallbackDenominator: Int,
        fallbackAutoEnter: Boolean,
        fallbackSeamless: Boolean,
        fallbackTitle: String,
        fallbackSubtitle: String,
    ): PipConfigState {
        val ratio = params.aspectRatio ?: Rational(fallbackNumerator, fallbackDenominator)
        val rationalSummary = "${ratio.numerator}/${ratio.denominator} (${String.format(Locale.US, "%.2f", ratio.toFloat())})"
        val autoEnter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.isAutoEnterEnabled else fallbackAutoEnter
        val seamless = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) params.isSeamlessResizeEnabled else fallbackSeamless
        val resolvedTitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) params.title?.toString() ?: fallbackTitle else fallbackTitle
        val resolvedSubtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) params.subtitle?.toString() ?: fallbackSubtitle else fallbackSubtitle
        val expandedLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            params.expandedAspectRatio?.let { "${it.numerator}:${it.denominator}" } ?: "None"
        } else {
            "Requires API 33+"
        }
        val hasClose = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) params.closeAction != null else false

        return _state.value.copy(
            isPipSupported = true,
            isInPipMode = activity.isInPictureInPictureMode,
            isInMultiWindowMode = activity.isInMultiWindowMode,
            aspectRatioNumerator = ratio.numerator,
            aspectRatioDenominator = ratio.denominator,
            autoEnterEnabled = autoEnter,
            seamlessResizeEnabled = seamless,
            actionsCount = params.actions.size,
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            expandedAspectRatioLabel = expandedLabel,
            hasCloseAction = hasClose,
            hasSourceRectHint = params.sourceRectHint != null,
            rationalSummary = rationalSummary,
            lastError = null,
        )
    }

    private fun validateAspectRatio(numerator: Int, denominator: Int) {
        require(numerator > 0 && denominator > 0) {
            "Aspect ratio numerator and denominator must be positive ($numerator/$denominator)"
        }
        val ratio = numerator.toDouble() / denominator.toDouble()
        require(ratio in MIN_PIP_ASPECT_RATIO..MAX_PIP_ASPECT_RATIO) {
            "Aspect ratio $ratio is outside Android's supported PiP bounds ($MIN_PIP_ASPECT_RATIO..$MAX_PIP_ASPECT_RATIO)"
        }
    }

    private fun unsupportedFailure(): Result<PipConfigState> {
        val message = "Picture-in-Picture requires Android 8.0 (API 26+) and device support"
        _state.value = _state.value.copy(isPipSupported = false, lastError = message)
        return Result.failure(UnsupportedOperationException(message))
    }

    private companion object {
        const val MIN_PIP_ASPECT_RATIO = 1.0 / 2.39
        const val MAX_PIP_ASPECT_RATIO = 2.39
    }
}
