package com.example.droidsample.systempro

import android.content.Context
import android.os.Build
import android.os.StrictMode
import android.os.strictmode.CleartextNetworkViolation
import android.os.strictmode.ContentUriWithoutPermissionViolation
import android.os.strictmode.CredentialProtectedWhileLockedViolation
import android.os.strictmode.CustomViolation
import android.os.strictmode.DiskReadViolation
import android.os.strictmode.DiskWriteViolation
import android.os.strictmode.ExplicitGcViolation
import android.os.strictmode.FileUriExposedViolation
import android.os.strictmode.ImplicitDirectBootViolation
import android.os.strictmode.IncorrectContextUseViolation
import android.os.strictmode.InstanceCountViolation
import android.os.strictmode.IntentReceiverLeakedViolation
import android.os.strictmode.LeakedClosableViolation
import android.os.strictmode.NetworkViolation
import android.os.strictmode.NonSdkApiUsedViolation
import android.os.strictmode.ResourceMismatchViolation
import android.os.strictmode.ServiceConnectionLeakedViolation
import android.os.strictmode.SqliteObjectLeakedViolation
import android.os.strictmode.UnbufferedIoViolation
import android.os.strictmode.UnsafeIntentLaunchViolation
import android.os.strictmode.UntaggedSocketViolation
import android.os.strictmode.Violation
import android.os.strictmode.WebViewMethodCalledOnWrongThreadViolation
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executor

/**
 * Interactive lab for configuring `StrictMode.ThreadPolicy` and `StrictMode.VmPolicy`,
 * classifying all `android.os.strictmode.Violation` subclasses (API 28+), and triggering
 * safe, non-fatal violations for live observation.
 */
class StrictModeLab(private val context: Context) {

    private val mainExecutor: Executor = Executor { runnable ->
        android.os.Handler(context.mainLooper).post(runnable)
    }

    private val _violationLogs = MutableStateFlow<List<String>>(emptyList())

    /** Live [StateFlow] of formatted `StrictMode` violation log entries. */
    val violationLogs: StateFlow<List<String>> = _violationLogs.asStateFlow()

    /**
     * Applies a `StrictMode.ThreadPolicy` built from [config] (never `penaltyDeath`).
     */
    fun applyThreadPolicy(config: StrictModeThreadConfig): String {
        val builder = StrictMode.ThreadPolicy.Builder()
        if (config.detectDiskReads) builder.detectDiskReads() else builder.permitDiskReads()
        if (config.detectDiskWrites) builder.detectDiskWrites() else builder.permitDiskWrites()
        if (config.detectNetwork) builder.detectNetwork() else builder.permitNetwork()
        if (config.detectCustomSlowCalls) builder.detectCustomSlowCalls() else builder.permitCustomSlowCalls()
        if (config.detectResourceMismatches) builder.detectResourceMismatches() else builder.permitResourceMismatches()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (config.detectUnbufferedIo) builder.detectUnbufferedIo() else builder.permitUnbufferedIo()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (config.detectExplicitGc) builder.detectExplicitGc() else builder.permitExplicitGc()
        }
        if (config.penaltyLog) builder.penaltyLog()
        if (config.penaltyDropBox) builder.penaltyDropBox()
        if (config.penaltyFlashScreen) builder.penaltyFlashScreen()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.penaltyListener(mainExecutor) { violation ->
                appendViolation("THREAD", violation)
            }
        }
        val policy = builder.build()
        StrictMode.setThreadPolicy(policy)
        return policy.toString()
    }

    /**
     * Applies a `StrictMode.VmPolicy` built from [config] (never `penaltyDeath`).
     */
    fun applyVmPolicy(config: StrictModeVmConfig): String {
        val builder = StrictMode.VmPolicy.Builder()
        if (config.detectActivityLeaks) builder.detectActivityLeaks()
        if (config.detectLeakedClosableObjects) builder.detectLeakedClosableObjects()
        if (config.detectLeakedSqlLiteObjects) builder.detectLeakedSqlLiteObjects()
        if (config.detectLeakedRegistrationObjects) builder.detectLeakedRegistrationObjects()
        if (config.detectCleartextNetwork) builder.detectCleartextNetwork()
        if (config.detectFileUriExposure) builder.detectFileUriExposure()
        if (config.detectUntaggedSockets) builder.detectUntaggedSockets()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config.detectContentUriWithoutPermission) {
            builder.detectContentUriWithoutPermission()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (config.detectNonSdkApiUsage) builder.detectNonSdkApiUsage() else builder.permitNonSdkApiUsage()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (config.detectCredentialProtectedWhileLocked) builder.detectCredentialProtectedWhileLocked()
            if (config.detectImplicitDirectBoot) builder.detectImplicitDirectBoot()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (config.detectIncorrectContextUse) builder.detectIncorrectContextUse()
            if (config.detectUnsafeIntentLaunch) builder.detectUnsafeIntentLaunch() else builder.permitUnsafeIntentLaunch()
        }
        if (Build.VERSION.SDK_INT >= 36) {
            if (config.detectBlockedBackgroundActivityLaunch) {
                builder.detectBlockedBackgroundActivityLaunch()
            } else {
                builder.ignoreBlockedBackgroundActivityLaunch()
            }
        }
        builder.setClassInstanceLimit(StrictModeLab::class.java, 4)
        if (config.penaltyLog) builder.penaltyLog()
        if (config.penaltyDropBox) builder.penaltyDropBox()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.penaltyListener(mainExecutor) { violation ->
                appendViolation("VM", violation)
            }
        }
        val policy = builder.build()
        StrictMode.setVmPolicy(policy)
        return policy.toString()
    }

    /**
     * Enables `StrictMode.enableDefaults()` for standard debug-safe detection.
     */
    fun enableDefaults(): Pair<String, String> {
        StrictMode.enableDefaults()
        return readCurrentPolicies()
    }

    /**
     * Resets `ThreadPolicy` to `permitAll()` so normal UI operations are unrestricted.
     */
    fun permitAllThreadPolicy(): Pair<String, String> {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().permitAll().build())
        return readCurrentPolicies()
    }

    /**
     * Returns string representations of `StrictMode.getThreadPolicy()` and `StrictMode.getVmPolicy()`.
     */
    fun readCurrentPolicies(): Pair<String, String> {
        return StrictMode.getThreadPolicy().toString() to StrictMode.getVmPolicy().toString()
    }

    /**
     * Triggers a safe `StrictMode.noteSlowCall` on the calling thread.
     */
    fun triggerSafeSlowCall(label: String = "DroidSample:SimulatedSlowCall") {
        StrictMode.noteSlowCall(label)
        appendLog("[SLOW_CALL] Invoked noteSlowCall('$label')")
    }

    /**
     * Demonstrates `StrictMode.allowThreadDiskReads()` / `allowThreadDiskWrites()` scoping
     * and optionally triggers a non-fatal listener-only `DiskReadViolation` when requested.
     */
    fun triggerSafeDiskReadDemo(triggerViolation: Boolean) {
        val probeFile = File(context.cacheDir, "strictmode_probe.txt")
        if (triggerViolation) {
            val saved = StrictMode.getThreadPolicy()
            val listenerBuilder = StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .penaltyLog()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                listenerBuilder.penaltyListener(mainExecutor) { violation ->
                    appendViolation("THREAD", violation)
                }
            }
            StrictMode.setThreadPolicy(listenerBuilder.build())
            runCatching { probeFile.exists() }
            StrictMode.setThreadPolicy(saved)
        } else {
            val oldPolicy = StrictMode.allowThreadDiskWrites()
            try {
                probeFile.writeText("strictmode-ok")
                val readPolicy = StrictMode.allowThreadDiskReads()
                try {
                    val len = probeFile.readText().length
                    appendLog("[SCOPED_IO] Scoped write+read succeeded ($len chars) without violation")
                } finally {
                    StrictMode.setThreadPolicy(readPolicy)
                }
            } finally {
                StrictMode.setThreadPolicy(oldPolicy)
            }
        }
    }

    /**
     * Clears the recorded `StrictMode` violation log.
     */
    fun clearLogs() {
        _violationLogs.value = emptyList()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun appendViolation(scope: String, violation: Violation) {
        val classification = classifyViolation(violation)
        appendLog("[$scope] $classification: ${violation.message ?: "(no message)"}")
    }

    private fun appendLog(entry: String) {
        _violationLogs.value = (listOf(entry) + _violationLogs.value).take(50)
    }

    /**
     * Classifies an `android.os.strictmode.Violation` across all 22+ platform subclasses (API 28+).
     */
    @RequiresApi(Build.VERSION_CODES.P)
    fun classifyViolation(violation: Violation): String = when {
        violation is CustomViolation -> "CustomViolation"
        violation is DiskReadViolation -> "DiskReadViolation"
        violation is DiskWriteViolation -> "DiskWriteViolation"
        violation is NetworkViolation -> "NetworkViolation"
        violation is ResourceMismatchViolation -> "ResourceMismatchViolation"
        violation is UnbufferedIoViolation -> "UnbufferedIoViolation"
        violation is CleartextNetworkViolation -> "CleartextNetworkViolation"
        violation is ContentUriWithoutPermissionViolation -> "ContentUriWithoutPermissionViolation"
        violation is FileUriExposedViolation -> "FileUriExposedViolation"
        violation is InstanceCountViolation -> "InstanceCountViolation"
        violation is IntentReceiverLeakedViolation -> "IntentReceiverLeakedViolation"
        violation is LeakedClosableViolation -> "LeakedClosableViolation"
        violation is NonSdkApiUsedViolation -> "NonSdkApiUsedViolation"
        violation is ServiceConnectionLeakedViolation -> "ServiceConnectionLeakedViolation"
        violation is SqliteObjectLeakedViolation -> "SqliteObjectLeakedViolation"
        violation is UntaggedSocketViolation -> "UntaggedSocketViolation"
        violation is WebViewMethodCalledOnWrongThreadViolation -> "WebViewMethodCalledOnWrongThreadViolation"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && violation is CredentialProtectedWhileLockedViolation ->
            "CredentialProtectedWhileLockedViolation"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && violation is ImplicitDirectBootViolation ->
            "ImplicitDirectBootViolation"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && violation is IncorrectContextUseViolation ->
            "IncorrectContextUseViolation"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && violation is UnsafeIntentLaunchViolation ->
            "UnsafeIntentLaunchViolation"
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && violation is ExplicitGcViolation ->
            "ExplicitGcViolation"
        else -> violation::class.java.simpleName
    }
}
