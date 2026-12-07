package com.example.droidsample.diagnostics

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.flagging.AconfigPackage
import android.os.flagging.AconfigStorageReadException
import androidx.annotation.RequiresApi
import java.util.concurrent.Executor

/**
 * Snapshot of [KeyguardManager] lock, security, and listener availability state.
 */
data class KeyguardSnapshot(
    val isKeyguardLocked: Boolean,
    val isKeyguardSecure: Boolean,
    val isDeviceLocked: Boolean,
    val isDeviceSecure: Boolean,
    val inRestrictedInputMode: Boolean,
    val listenerSupportedApi33: Boolean,
    val lastListenerEvent: String
)

/**
 * Result of probing a boolean flag via [AconfigPackage] on Android 16 (API 36+).
 */
data class AconfigProbeResult(
    val packageName: String,
    val flagName: String,
    val defaultValue: Boolean,
    val resolvedValue: Boolean?,
    val supportedApi36: Boolean,
    val statusLabel: String,
    val errorCodeLabel: String?,
    val errorMessage: String?
)

/**
 * Lab wrapping [KeyguardManager] live lock-state inspection/listeners and Android 16 (API 36)
 * [AconfigPackage] / [AconfigStorageReadException] flag probing.
 */
class PlatformFlagsAndSecurityLab(private val context: Context) {

    private val appContext = context.applicationContext
    private val keyguardManager: KeyguardManager? =
        appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val mainExecutor = Executor { runnable -> mainHandler.post(runnable) }

    /**
     * Collects current lock, security, and restricted-input state from [KeyguardManager].
     */
    fun inspectKeyguard(lastListenerEvent: String = "Not listening"): KeyguardSnapshot {
        val km = keyguardManager
        return KeyguardSnapshot(
            isKeyguardLocked = km?.isKeyguardLocked == true,
            isKeyguardSecure = km?.isKeyguardSecure == true,
            isDeviceLocked = km?.isDeviceLocked == true,
            isDeviceSecure = km?.isDeviceSecure == true,
            inRestrictedInputMode = km?.inKeyguardRestrictedInputMode() == true,
            listenerSupportedApi33 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            lastListenerEvent = lastListenerEvent
        )
    }

    /**
     * Registers a [KeyguardManager.KeyguardLockedStateListener] on API 33+ and returns an
     * unregister lambda.
     */
    fun observeKeyguardLockedState(onChanged: (Boolean) -> Unit): () -> Unit {
        val km = keyguardManager ?: return {}
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return {}
        }
        return observeKeyguardLockedStateApi33(km, onChanged)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun observeKeyguardLockedStateApi33(
        km: KeyguardManager,
        onChanged: (Boolean) -> Unit
    ): () -> Unit {
        val listener = KeyguardManager.KeyguardLockedStateListener { locked ->
            onChanged(locked)
        }
        km.addKeyguardLockedStateListener(mainExecutor, listener)
        return {
            runCatching { km.removeKeyguardLockedStateListener(listener) }
        }
    }

    /**
     * Requests keyguard dismissal via [KeyguardManager.requestDismissKeyguard] on API 26+.
     */
    fun requestKeyguardDismiss(activity: Activity, onOutcome: (String) -> Unit) {
        val km = keyguardManager
        if (km == null) {
            onOutcome("KeyguardManager unavailable")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onOutcome("requestDismissKeyguard requires API 26+")
            return
        }
        requestKeyguardDismissApi26(km, activity, onOutcome)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun requestKeyguardDismissApi26(
        km: KeyguardManager,
        activity: Activity,
        onOutcome: (String) -> Unit
    ) {
        km.requestDismissKeyguard(
            activity,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    onOutcome("Keyguard dismiss succeeded")
                }

                override fun onDismissCancelled() {
                    onOutcome("Keyguard dismiss cancelled")
                }

                override fun onDismissError() {
                    onOutcome("Keyguard dismiss error")
                }
            }
        )
    }

    /**
     * Builds a legacy device-credential confirmation [Intent] via
     * [KeyguardManager.createConfirmDeviceCredentialIntent].
     */
    @Suppress("DEPRECATION")
    fun buildConfirmCredentialIntent(title: String, description: String): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Deprecated on API 29+; still callable for diagnostic intent inspection when needed.
            return keyguardManager?.createConfirmDeviceCredentialIntent(title, description)
        }
        return keyguardManager?.createConfirmDeviceCredentialIntent(title, description)
    }

    /**
     * Loads [AconfigPackage] and reads a boolean flag via [AconfigPackage.getBooleanFlagValue] on API 36+,
     * mapping [AconfigStorageReadException] error codes cleanly.
     */
    fun probeAconfigFlag(
        packageName: String,
        flagName: String,
        defaultValue: Boolean
    ): AconfigProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return AconfigProbeResult(
                packageName = packageName,
                flagName = flagName,
                defaultValue = defaultValue,
                resolvedValue = null,
                supportedApi36 = false,
                statusLabel = "Requires Android 16 (API 36+); current SDK is ${Build.VERSION.SDK_INT}",
                errorCodeLabel = null,
                errorMessage = null
            )
        }
        return probeAconfigFlagApi36(packageName, flagName, defaultValue)
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun probeAconfigFlagApi36(
        packageName: String,
        flagName: String,
        defaultValue: Boolean
    ): AconfigProbeResult {
        return try {
            val pkg = AconfigPackage.load(packageName)
            val value = pkg.getBooleanFlagValue(flagName, defaultValue)
            AconfigProbeResult(
                packageName = packageName,
                flagName = flagName,
                defaultValue = defaultValue,
                resolvedValue = value,
                supportedApi36 = true,
                statusLabel = "Resolved",
                errorCodeLabel = null,
                errorMessage = null
            )
        } catch (e: AconfigStorageReadException) {
            AconfigProbeResult(
                packageName = packageName,
                flagName = flagName,
                defaultValue = defaultValue,
                resolvedValue = null,
                supportedApi36 = true,
                statusLabel = "AconfigStorageReadException",
                errorCodeLabel = mapAconfigErrorCode(e.errorCode),
                errorMessage = e.message
            )
        } catch (e: Exception) {
            AconfigProbeResult(
                packageName = packageName,
                flagName = flagName,
                defaultValue = defaultValue,
                resolvedValue = null,
                supportedApi36 = true,
                statusLabel = e.javaClass.simpleName,
                errorCodeLabel = null,
                errorMessage = e.message
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun mapAconfigErrorCode(code: Int): String = when (code) {
        AconfigStorageReadException.ERROR_CANNOT_READ_STORAGE_FILE -> "ERROR_CANNOT_READ_STORAGE_FILE ($code)"
        AconfigStorageReadException.ERROR_CONTAINER_NOT_FOUND -> "ERROR_CONTAINER_NOT_FOUND ($code)"
        AconfigStorageReadException.ERROR_GENERIC -> "ERROR_GENERIC ($code)"
        AconfigStorageReadException.ERROR_PACKAGE_NOT_FOUND -> "ERROR_PACKAGE_NOT_FOUND ($code)"
        AconfigStorageReadException.ERROR_STORAGE_SYSTEM_NOT_FOUND -> "ERROR_STORAGE_SYSTEM_NOT_FOUND ($code)"
        else -> "ERROR_UNKNOWN ($code)"
    }
}
