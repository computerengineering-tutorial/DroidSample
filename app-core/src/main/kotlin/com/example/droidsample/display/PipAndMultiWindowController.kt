package com.example.droidsample.display

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages Picture-in-Picture (PiP) configuration and Multi-Window mode inspection.
 *
 * Wraps [PictureInPictureParams.Builder] (API 26+), `setAutoEnterEnabled` /
 * `setSeamlessResizeEnabled` (API 31+), [RemoteAction] construction, and
 * [Activity.isInPictureInPictureMode] / [Activity.isInMultiWindowMode] state queries.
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
     * Builds a [RemoteAction] for use in Picture-in-Picture controls (API 26+).
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildRemoteAction(
        icon: Icon,
        title: String,
        contentDescription: String,
        pendingIntent: PendingIntent
    ): RemoteAction {
        return RemoteAction(icon, title, contentDescription, pendingIntent)
    }

    /**
     * Builds [PictureInPictureParams] (API 26+) with aspect ratio, optional [RemoteAction] list,
     * and API 31+ `autoEnterEnabled` / `seamlessResizeEnabled` flags.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        aspectRatioNumerator: Int = 16,
        aspectRatioDenominator: Int = 9,
        autoEnterEnabled: Boolean = true,
        seamlessResizeEnabled: Boolean = true,
        actions: List<RemoteAction> = emptyList()
    ): PictureInPictureParams {
        validateAspectRatio(aspectRatioNumerator, aspectRatioDenominator)
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(aspectRatioNumerator, aspectRatioDenominator))
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(seamlessResizeEnabled)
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
        actions: List<RemoteAction> = emptyList()
    ): Result<PipConfigState> = runCatching {
        check(isPipSupported()) { "Picture-in-Picture is not supported on this device" }
        val params = buildPipParams(
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = actions
        )
        activity.setPictureInPictureParams(params)
        val updated = _state.value.copy(
            isPipSupported = true,
            isInPipMode = activity.isInPictureInPictureMode,
            isInMultiWindowMode = activity.isInMultiWindowMode,
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actionsCount = actions.size,
            lastError = null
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
        actions: List<RemoteAction> = emptyList()
    ): Result<PipConfigState> = runCatching {
        check(isPipSupported()) { "Picture-in-Picture is not supported on this device" }
        val params = buildPipParams(
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actions = actions
        )
        val entered = activity.enterPictureInPictureMode(params)
        check(entered) { "Activity could not enter Picture-in-Picture mode" }

        val updated = _state.value.copy(
            isPipSupported = true,
            isInPipMode = activity.isInPictureInPictureMode,
            isInMultiWindowMode = activity.isInMultiWindowMode,
            aspectRatioNumerator = aspectRatioNumerator,
            aspectRatioDenominator = aspectRatioDenominator,
            autoEnterEnabled = autoEnterEnabled,
            seamlessResizeEnabled = seamlessResizeEnabled,
            actionsCount = actions.size,
            lastError = null
        )
        _state.value = updated
        updated
    }.onFailure { error ->
        _state.value = _state.value.copy(lastError = error.message)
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
