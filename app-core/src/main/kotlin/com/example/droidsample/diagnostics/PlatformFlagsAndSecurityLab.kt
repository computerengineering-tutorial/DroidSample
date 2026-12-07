package com.example.droidsample.diagnostics

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.CpuUsageInfo
import android.os.Debug
import android.os.DropBoxManager
import android.os.FileObserver
import android.os.Handler
import android.os.HardwarePropertiesManager
import android.os.Looper
import android.os.flagging.AconfigPackage
import android.os.flagging.AconfigStorageReadException
import androidx.annotation.RequiresApi
import java.io.File
import java.util.Locale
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
 * Snapshot of [HardwarePropertiesManager] thermal/CPU/fan telemetry and [Debug] native/PSS memory metrics.
 *
 * @property hardwarePropertiesAvailable Whether [HardwarePropertiesManager] system service was obtained.
 * @property hardwarePropertiesStatus Human-readable status or [SecurityException] note for hardware properties.
 * @property cpuUsagesSummary Per-core `active/total` summary from [CpuUsageInfo].
 * @property cpuTempsCurrentC Current CPU temperatures in Celsius.
 * @property cpuTempsThrottlingC Throttling CPU temperature thresholds in Celsius.
 * @property gpuTempsCurrentC Current GPU temperatures in Celsius.
 * @property gpuTempsThrottlingC Throttling GPU temperature thresholds in Celsius.
 * @property batteryTempsCurrentC Current battery temperatures in Celsius.
 * @property batteryTempsThrottlingC Throttling battery temperature thresholds in Celsius.
 * @property skinTempsCurrentC Current skin temperatures in Celsius.
 * @property skinTempsThrottlingC Throttling skin temperature thresholds in Celsius.
 * @property fanSpeedsRpm Reported fan speeds in RPM.
 * @property debuggerConnected Whether [Debug.isDebuggerConnected] is currently true.
 * @property nativeHeapSizeBytes Total native heap size from [Debug.getNativeHeapSize].
 * @property nativeHeapAllocatedBytes Allocated native heap size from [Debug.getNativeHeapAllocatedSize].
 * @property nativeHeapFreeBytes Free native heap size from [Debug.getNativeHeapFreeSize].
 * @property pssKb Process PSS in KiB from [Debug.getPss].
 * @property totalPssKb Total PSS in KiB from [Debug.MemoryInfo.getTotalPss].
 * @property dalvikPssKb Dalvik PSS in KiB from [Debug.MemoryInfo.dalvikPss].
 * @property nativePssKb Native PSS in KiB from [Debug.MemoryInfo.nativePss].
 * @property otherPssKb Other PSS in KiB from [Debug.MemoryInfo.otherPss].
 */
data class HardwareCpuAndMemorySnapshot(
    val hardwarePropertiesAvailable: Boolean,
    val hardwarePropertiesStatus: String,
    val cpuUsagesSummary: String,
    val cpuTempsCurrentC: String,
    val cpuTempsThrottlingC: String,
    val gpuTempsCurrentC: String,
    val gpuTempsThrottlingC: String,
    val batteryTempsCurrentC: String,
    val batteryTempsThrottlingC: String,
    val skinTempsCurrentC: String,
    val skinTempsThrottlingC: String,
    val fanSpeedsRpm: String,
    val debuggerConnected: Boolean,
    val nativeHeapSizeBytes: Long,
    val nativeHeapAllocatedBytes: Long,
    val nativeHeapFreeBytes: Long,
    val pssKb: Long,
    val totalPssKb: Int,
    val dalvikPssKb: Int,
    val nativePssKb: Int,
    val otherPssKb: Int,
)

/**
 * Snapshot of [DropBoxManager] tag status and latest entry inspection.
 *
 * @property serviceAvailable Whether [DropBoxManager] system service was obtained.
 * @property queriedTag Tag checked via [DropBoxManager.isTagEnabled].
 * @property tagEnabled Whether [queriedTag] is enabled in [DropBoxManager].
 * @property status Human-readable inspection status or [SecurityException] note.
 * @property entryTag Tag of the fetched [DropBoxManager.Entry], if any.
 * @property entryTimeMillis Timestamp in milliseconds of the fetched entry, if any.
 * @property entryTextPreview Text preview (up to 512 chars) from [DropBoxManager.Entry.getText].
 */
data class DropBoxSnapshot(
    val serviceAvailable: Boolean,
    val queriedTag: String,
    val tagEnabled: Boolean,
    val status: String,
    val entryTag: String?,
    val entryTimeMillis: Long?,
    val entryTextPreview: String?,
)

/**
 * Lab wrapping [KeyguardManager] live lock-state inspection/listeners and Android 16 (API 36)
 * [AconfigPackage] / [AconfigStorageReadException] flag probing.
 */
class PlatformFlagsAndSecurityLab(private val context: Context) {

    private val appContext = context.applicationContext
    private val keyguardManager: KeyguardManager? =
        appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private val hardwarePropertiesManager: HardwarePropertiesManager? =
        appContext.getSystemService(Context.HARDWARE_PROPERTIES_SERVICE) as? HardwarePropertiesManager
    private val dropBoxManager: DropBoxManager? =
        appContext.getSystemService(Context.DROPBOX_SERVICE) as? DropBoxManager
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

    /**
     * Collects [HardwarePropertiesManager] CPU usage, thermal, and fan metrics alongside [Debug]
     * native heap and PSS memory telemetry.
     */
    @RequiresApi(Build.VERSION_CODES.N)
    fun inspectHardwareAndDebugMetrics(): HardwareCpuAndMemorySnapshot {
        val memInfo = Debug.MemoryInfo()
        Debug.getMemoryInfo(memInfo)

        val hpm = hardwarePropertiesManager
        var hwStatus = if (hpm == null) "HardwarePropertiesManager unavailable" else "Readable"
        var cpuUsages = "Unavailable"
        var cpuCur = "Unavailable"
        var cpuThr = "Unavailable"
        var gpuCur = "Unavailable"
        var gpuThr = "Unavailable"
        var batCur = "Unavailable"
        var batThr = "Unavailable"
        var skinCur = "Unavailable"
        var skinThr = "Unavailable"
        var fans = "Unavailable"

        if (hpm != null) {
            try {
                cpuUsages = formatCpuUsages(hpm.cpuUsages)
                cpuCur = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                        HardwarePropertiesManager.TEMPERATURE_CURRENT,
                    )
                )
                cpuThr = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                        HardwarePropertiesManager.TEMPERATURE_THROTTLING,
                    )
                )
                gpuCur = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_GPU,
                        HardwarePropertiesManager.TEMPERATURE_CURRENT,
                    )
                )
                gpuThr = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_GPU,
                        HardwarePropertiesManager.TEMPERATURE_THROTTLING,
                    )
                )
                batCur = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_BATTERY,
                        HardwarePropertiesManager.TEMPERATURE_CURRENT,
                    )
                )
                batThr = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_BATTERY,
                        HardwarePropertiesManager.TEMPERATURE_THROTTLING,
                    )
                )
                skinCur = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_SKIN,
                        HardwarePropertiesManager.TEMPERATURE_CURRENT,
                    )
                )
                skinThr = formatTemperatures(
                    hpm.getDeviceTemperatures(
                        HardwarePropertiesManager.DEVICE_TEMPERATURE_SKIN,
                        HardwarePropertiesManager.TEMPERATURE_THROTTLING,
                    )
                )
                fans = formatTemperatures(hpm.fanSpeeds, unitSuffix = " RPM")
            } catch (se: SecurityException) {
                hwStatus = "Restricted (SecurityException: ${se.message ?: "requires DEVICE_POWER / system privilege"})"
                val restricted = "Restricted (SecurityException)"
                cpuUsages = restricted
                cpuCur = restricted
                cpuThr = restricted
                gpuCur = restricted
                gpuThr = restricted
                batCur = restricted
                batThr = restricted
                skinCur = restricted
                skinThr = restricted
                fans = restricted
            } catch (e: Exception) {
                hwStatus = "Error (${e.javaClass.simpleName}: ${e.message})"
            }
        }

        return HardwareCpuAndMemorySnapshot(
            hardwarePropertiesAvailable = hpm != null,
            hardwarePropertiesStatus = hwStatus,
            cpuUsagesSummary = cpuUsages,
            cpuTempsCurrentC = cpuCur,
            cpuTempsThrottlingC = cpuThr,
            gpuTempsCurrentC = gpuCur,
            gpuTempsThrottlingC = gpuThr,
            batteryTempsCurrentC = batCur,
            batteryTempsThrottlingC = batThr,
            skinTempsCurrentC = skinCur,
            skinTempsThrottlingC = skinThr,
            fanSpeedsRpm = fans,
            debuggerConnected = Debug.isDebuggerConnected(),
            nativeHeapSizeBytes = Debug.getNativeHeapSize(),
            nativeHeapAllocatedBytes = Debug.getNativeHeapAllocatedSize(),
            nativeHeapFreeBytes = Debug.getNativeHeapFreeSize(),
            pssKb = Debug.getPss(),
            totalPssKb = memInfo.totalPss,
            dalvikPssKb = memInfo.dalvikPss,
            nativePssKb = memInfo.nativePss,
            otherPssKb = memInfo.otherPss,
        )
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private fun formatCpuUsages(usages: Array<CpuUsageInfo>?): String {
        if (usages == null || usages.isEmpty()) return "None"
        return usages.mapIndexed { index, info ->
            "#$index: ${info.active}/${info.total}"
        }.joinToString(", ")
    }

    @RequiresApi(Build.VERSION_CODES.N)
    private fun formatTemperatures(values: FloatArray?, unitSuffix: String = " °C"): String {
        if (values == null || values.isEmpty()) return "None"
        return values.joinToString(", ") { value ->
            if (value == HardwarePropertiesManager.UNDEFINED_TEMPERATURE) {
                "Undefined"
            } else {
                String.format(Locale.US, "%.1f%s", value, unitSuffix)
            }
        }
    }

    /**
     * Inspects [DropBoxManager] tag enablement and fetches the next available [DropBoxManager.Entry]
     * while catching [SecurityException] gracefully on non-privileged apps.
     */
    fun inspectDropBox(tag: String = "data_app_crash"): DropBoxSnapshot {
        val dbm = dropBoxManager
            ?: return DropBoxSnapshot(
                serviceAvailable = false,
                queriedTag = tag,
                tagEnabled = false,
                status = "DropBoxManager unavailable",
                entryTag = null,
                entryTimeMillis = null,
                entryTextPreview = null,
            )

        return try {
            val enabled = dbm.isTagEnabled(tag)
            val entry = dbm.getNextEntry(null, 0L)
            if (entry == null) {
                DropBoxSnapshot(
                    serviceAvailable = true,
                    queriedTag = tag,
                    tagEnabled = enabled,
                    status = "Readable (no DropBox entries available)",
                    entryTag = null,
                    entryTimeMillis = null,
                    entryTextPreview = null,
                )
            } else {
                entry.use { e ->
                    DropBoxSnapshot(
                        serviceAvailable = true,
                        queriedTag = tag,
                        tagEnabled = enabled,
                        status = "Entry retrieved",
                        entryTag = e.tag,
                        entryTimeMillis = e.timeMillis,
                        entryTextPreview = e.getText(512),
                    )
                }
            }
        } catch (se: SecurityException) {
            DropBoxSnapshot(
                serviceAvailable = true,
                queriedTag = tag,
                tagEnabled = false,
                status = "Restricted (SecurityException: ${se.message ?: "requires READ_LOGS / DUMP"})",
                entryTag = null,
                entryTimeMillis = null,
                entryTextPreview = null,
            )
        } catch (e: Exception) {
            DropBoxSnapshot(
                serviceAvailable = true,
                queriedTag = tag,
                tagEnabled = false,
                status = "Error (${e.javaClass.simpleName}: ${e.message})",
                entryTag = null,
                entryTimeMillis = null,
                entryTextPreview = null,
            )
        }
    }

    /**
     * Starts a live [FileObserver] watching `CREATE | MODIFY | DELETE` events inside [Context.getFilesDir].
     *
     * @return An idempotent callback that stops watching when invoked.
     */
    fun observeFilesDirEvents(onEvent: (String) -> Unit): () -> Unit {
        val dir = appContext.filesDir
        val mask = FileObserver.CREATE or FileObserver.MODIFY or FileObserver.DELETE
        val observer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            createFileObserverApi29(dir, mask, onEvent)
        } else {
            createFileObserverLegacy(dir, mask, onEvent)
        }
        observer.startWatching()
        return { observer.stopWatching() }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createFileObserverApi29(
        dir: File,
        mask: Int,
        onEvent: (String) -> Unit,
    ): FileObserver = object : FileObserver(dir, mask) {
        override fun onEvent(event: Int, path: String?) {
            dispatchFileObserverEvent(event, path, onEvent)
        }
    }

    @Suppress("DEPRECATION")
    private fun createFileObserverLegacy(
        dir: File,
        mask: Int,
        onEvent: (String) -> Unit,
    ): FileObserver = object : FileObserver(dir.absolutePath, mask) {
        override fun onEvent(event: Int, path: String?) {
            dispatchFileObserverEvent(event, path, onEvent)
        }
    }

    private fun dispatchFileObserverEvent(
        event: Int,
        path: String?,
        onEvent: (String) -> Unit,
    ) {
        val cleanEvent = event and FileObserver.ALL_EVENTS
        val labels = buildList {
            if ((cleanEvent and FileObserver.CREATE) != 0) add("CREATE")
            if ((cleanEvent and FileObserver.MODIFY) != 0) add("MODIFY")
            if ((cleanEvent and FileObserver.DELETE) != 0) add("DELETE")
            if (isEmpty()) add("EVENT(0x${cleanEvent.toString(16)})")
        }.joinToString("|")
        val target = path ?: "<filesDir>"
        mainHandler.post { onEvent("$labels: $target") }
    }

    /**
     * Creates, modifies, and deletes a temporary probe file inside [Context.getFilesDir] to exercise
     * [FileObserver] callbacks.
     */
    fun triggerFilesDirTestCycle(): String {
        val probeFile = File(appContext.filesDir, "droidsample_observer_probe.txt")
        return try {
            probeFile.writeText("probe=${System.currentTimeMillis()}\n")
            probeFile.appendText("modified=true\n")
            val deleted = probeFile.delete()
            "Wrote, modified & deleted ${probeFile.name} (deleted=$deleted)"
        } catch (e: Exception) {
            "FileObserver test cycle failed: ${e.message}"
        }
    }
}
