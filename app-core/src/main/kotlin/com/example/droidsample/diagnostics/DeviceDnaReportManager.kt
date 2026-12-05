package com.example.droidsample.diagnostics

import android.app.ActivityManager
import android.app.KeyguardManager
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.midi.MidiManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.telephony.TelephonyManager
import android.telephony.euicc.EuiccManager
import android.view.Display
import androidx.annotation.RequiresApi
import androidx.biometric.BiometricManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Immutable snapshot of hardware, OS, and capability diagnostics ("Device DNA").
 */
data class DeviceDnaReport(
    val generatedAtEpochMs: Long,
    val build: BuildDna,
    val memoryStorage: MemoryStorageDna,
    val display: DisplayDna,
    val camera: CameraDna,
    val audio: AudioDna,
    val sensors: SensorDna,
    val telephony: TelephonyDna,
    val connectivity: ConnectivityDna,
    val security: SecurityDna
) {
    /**
     * Exports the full Device DNA profile as formatted JSON.
     */
    fun toJson(): String {
        val root = JSONObject().apply {
            put("generatedAtEpochMs", generatedAtEpochMs)
            put("build", JSONObject().apply {
                put("manufacturer", build.manufacturer)
                put("brand", build.brand)
                put("model", build.model)
                put("device", build.device)
                put("hardware", build.hardware)
                put("board", build.board)
                put("bootloader", build.bootloader)
                put("fingerprint", build.fingerprint)
                put("sdkInt", build.sdkInt)
                put("release", build.release)
                put("securityPatch", build.securityPatch)
                put("socManufacturer", build.socManufacturer ?: JSONObject.NULL)
                put("socModel", build.socModel ?: JSONObject.NULL)
                put("supportedAbis", JSONArray(build.supportedAbis))
                put("supported64BitAbis", JSONArray(build.supported64BitAbis))
                put("supported32BitAbis", JSONArray(build.supported32BitAbis))
            })
            put("memoryStorage", JSONObject().apply {
                put("cpuCores", memoryStorage.cpuCores)
                put("totalRamBytes", memoryStorage.totalRamBytes)
                put("availableRamBytes", memoryStorage.availableRamBytes)
                put("lowMemory", memoryStorage.lowMemory)
                put("memoryClassMb", memoryStorage.memoryClassMb)
                put("largeMemoryClassMb", memoryStorage.largeMemoryClassMb)
                put("internalStorageTotalBytes", memoryStorage.internalStorageTotalBytes)
                put("internalStorageAvailableBytes", memoryStorage.internalStorageAvailableBytes)
            })
            put("display", JSONObject().apply {
                put("widthPx", display.widthPx)
                put("heightPx", display.heightPx)
                put("densityDpi", display.densityDpi)
                put("density", display.density.toDouble())
                put("refreshRateHz", display.refreshRateHz.toDouble())
                put("supportedRefreshRatesHz", JSONArray(display.supportedRefreshRatesHz.map { it.toDouble() }))
                put("isHdr", display.isHdr)
                put("hdrTypes", JSONArray(display.hdrTypes))
                put("isWideColorGamut", display.isWideColorGamut)
            })
            put("camera", JSONObject().apply {
                put("hasCameraFeature", camera.hasCameraFeature)
                put("hasFrontCamera", camera.hasFrontCamera)
                put("hasConcurrentCamera", camera.hasConcurrentCamera)
                put("cameras", JSONArray().apply {
                    camera.cameras.forEach { cam ->
                        put(JSONObject().apply {
                            put("cameraId", cam.cameraId)
                            put("lensFacing", cam.lensFacing)
                            put("hardwareLevel", cam.hardwareLevel)
                            put("capabilities", JSONArray(cam.capabilities))
                        })
                    }
                })
            })
            put("audio", JSONObject().apply {
                put("hasMicrophone", audio.hasMicrophone)
                put("hasLowLatencyAudio", audio.hasLowLatencyAudio)
                put("hasProAudio", audio.hasProAudio)
                put("hasMidi", audio.hasMidi)
                put("midiDeviceCount", audio.midiDeviceCount)
                put("outputDevicesCount", audio.outputDevicesCount)
                put("inputDevicesCount", audio.inputDevicesCount)
                put("spatializerSupported", audio.spatializerSupported)
                put("spatializerEnabled", audio.spatializerEnabled)
                put("spatializerHeadTrackerAvailable", audio.spatializerHeadTrackerAvailable)
            })
            put("sensors", JSONObject().apply {
                put("totalSensors", sensors.totalSensors)
                put("hasAccelerometer", sensors.hasAccelerometer)
                put("hasGyroscope", sensors.hasGyroscope)
                put("hasMagnetometer", sensors.hasMagnetometer)
                put("hasBarometer", sensors.hasBarometer)
                put("hasStepCounter", sensors.hasStepCounter)
                put("hasHeartRate", sensors.hasHeartRate)
                put("hasProximity", sensors.hasProximity)
                put("hasLight", sensors.hasLight)
                put("sensorNames", JSONArray(sensors.sensorNames))
            })
            put("telephony", JSONObject().apply {
                put("hasTelephonyFeature", telephony.hasTelephonyFeature)
                put("phoneType", telephony.phoneType)
                put("simState", telephony.simState)
                put("networkOperatorName", telephony.networkOperatorName ?: JSONObject.NULL)
                put("isEsimSupported", telephony.isEsimSupported)
                put("is5gCapable", telephony.is5gCapable)
                put("activeNetworkTransports", JSONArray(telephony.activeNetworkTransports))
            })
            put("connectivity", JSONObject().apply {
                put("hasNfc", connectivity.hasNfc)
                put("isNfcEnabled", connectivity.isNfcEnabled)
                put("hasNfcHce", connectivity.hasNfcHce)
                put("hasBluetooth", connectivity.hasBluetooth)
                put("hasBluetoothLe", connectivity.hasBluetoothLe)
                put("isBleExtendedAdvertisingSupported", connectivity.isBleExtendedAdvertisingSupported)
                put("isBleLeAudioSupported", connectivity.isBleLeAudioSupported)
                put("hasWifi", connectivity.hasWifi)
                put("hasWifiDirect", connectivity.hasWifiDirect)
                put("hasWifiAware", connectivity.hasWifiAware)
                put("hasWifiRtt", connectivity.hasWifiRtt)
                put("hasUwb", connectivity.hasUwb)
            })
            put("security", JSONObject().apply {
                put("hasStrongBoxKeystore", security.hasStrongBoxKeystore)
                put("isDeviceSecure", security.isDeviceSecure)
                put("biometricStrongStatus", security.biometricStrongStatus)
                put("biometricWeakStatus", security.biometricWeakStatus)
                put("deviceCredentialStatus", security.deviceCredentialStatus)
            })
        }
        return root.toString(2)
    }

    /**
     * Exports the full Device DNA profile as a structured Markdown report.
     */
    fun toMarkdown(): String = buildString {
        appendLine("# Device DNA Report")
        appendLine("- **Generated At (Epoch ms):** $generatedAtEpochMs")
        appendLine()

        appendLine("## 1. Build / SoC / ABI")
        appendLine("- **Device:** ${build.manufacturer} ${build.brand} ${build.model} (`${build.device}`)")
        appendLine("- **Android:** ${build.release} (API ${build.sdkInt}), Security Patch: ${build.securityPatch}")
        appendLine("- **Hardware / Board:** `${build.hardware}` / `${build.board}`")
        appendLine("- **SoC:** ${build.socManufacturer ?: "N/A"} ${build.socModel ?: ""}".trim())
        appendLine("- **ABIs:** ${build.supportedAbis.joinToString(", ").ifEmpty { "None" }}")
        appendLine()

        appendLine("## 2. Memory & Storage")
        appendLine("- **CPU Cores:** ${memoryStorage.cpuCores}")
        appendLine("- **RAM:** ${formatMb(memoryStorage.availableRamBytes)} MB free / ${formatMb(memoryStorage.totalRamBytes)} MB total (Low Memory: ${memoryStorage.lowMemory})")
        appendLine("- **App Heap Class:** ${memoryStorage.memoryClassMb} MB (Large: ${memoryStorage.largeMemoryClassMb} MB)")
        appendLine("- **Internal Storage:** ${formatMb(memoryStorage.internalStorageAvailableBytes)} MB free / ${formatMb(memoryStorage.internalStorageTotalBytes)} MB total")
        appendLine()

        appendLine("## 3. Display / HDR / Refresh Rates")
        appendLine("- **Resolution:** ${display.widthPx}x${display.heightPx} @ ${display.densityDpi} dpi (${display.density}x)")
        appendLine("- **Refresh Rate:** ${display.refreshRateHz} Hz (Supported: ${display.supportedRefreshRatesHz.joinToString(", ") { "${it}Hz" }})")
        appendLine("- **HDR:** ${display.isHdr} (Types: ${display.hdrTypes.joinToString(", ").ifEmpty { "None" }})")
        appendLine("- **Wide Color Gamut:** ${display.isWideColorGamut}")
        appendLine()

        appendLine("## 4. Camera")
        appendLine("- **Camera Feature:** ${camera.hasCameraFeature}, Front: ${camera.hasFrontCamera}, Concurrent: ${camera.hasConcurrentCamera}")
        if (camera.cameras.isEmpty()) {
            appendLine("- **Cameras:** None detected or unavailable")
        } else {
            camera.cameras.forEach { cam ->
                appendLine("- **Camera `${cam.cameraId}`:** Facing=${cam.lensFacing}, Level=${cam.hardwareLevel}, Capabilities=[${cam.capabilities.joinToString(", ")}]")
            }
        }
        appendLine()

        appendLine("## 5. Audio / Spatializer / MIDI")
        appendLine("- **Mic:** ${audio.hasMicrophone}, **Low-Latency:** ${audio.hasLowLatencyAudio}, **Pro Audio:** ${audio.hasProAudio}")
        appendLine("- **Audio Devices:** ${audio.outputDevicesCount} outputs, ${audio.inputDevicesCount} inputs")
        appendLine("- **Spatializer:** Supported=${audio.spatializerSupported}, Enabled=${audio.spatializerEnabled}, HeadTracker=${audio.spatializerHeadTrackerAvailable}")
        appendLine("- **MIDI:** Feature=${audio.hasMidi}, Devices=${audio.midiDeviceCount}")
        appendLine()

        appendLine("## 6. Sensors (${sensors.totalSensors} total)")
        appendLine("- **Core:** Accel=${sensors.hasAccelerometer}, Gyro=${sensors.hasGyroscope}, Mag=${sensors.hasMagnetometer}, Baro=${sensors.hasBarometer}")
        appendLine("- **Biometrics/Env:** StepCounter=${sensors.hasStepCounter}, HeartRate=${sensors.hasHeartRate}, Proximity=${sensors.hasProximity}, Light=${sensors.hasLight}")
        appendLine()

        appendLine("## 7. Telephony / eSIM / 5G")
        appendLine("- **Telephony Feature:** ${telephony.hasTelephonyFeature}, PhoneType=${telephony.phoneType}, SIM=${telephony.simState}")
        appendLine("- **Operator:** ${telephony.networkOperatorName ?: "N/A"}")
        appendLine("- **eSIM Supported:** ${telephony.isEsimSupported}, **5G Capable:** ${telephony.is5gCapable}")
        appendLine("- **Active Transports:** ${telephony.activeNetworkTransports.joinToString(", ").ifEmpty { "None" }}")
        appendLine()

        appendLine("## 8. Connectivity")
        appendLine("- **NFC:** Feature=${connectivity.hasNfc}, Enabled=${connectivity.isNfcEnabled}, HCE=${connectivity.hasNfcHce}")
        appendLine("- **Bluetooth:** Classic=${connectivity.hasBluetooth}, BLE=${connectivity.hasBluetoothLe}, ExtAdv=${connectivity.isBleExtendedAdvertisingSupported}, LE Audio=${connectivity.isBleLeAudioSupported}")
        appendLine("- **Wi-Fi:** Feature=${connectivity.hasWifi}, Direct=${connectivity.hasWifiDirect}, Aware=${connectivity.hasWifiAware}, RTT=${connectivity.hasWifiRtt}")
        appendLine("- **UWB:** ${connectivity.hasUwb}")
        appendLine()

        appendLine("## 9. Keystore / StrongBox / Biometric")
        appendLine("- **StrongBox Keystore:** ${security.hasStrongBoxKeystore}")
        appendLine("- **Device Secure (PIN/Pattern/Password):** ${security.isDeviceSecure}")
        appendLine("- **Biometric Strong:** ${security.biometricStrongStatus}")
        appendLine("- **Biometric Weak:** ${security.biometricWeakStatus}")
        appendLine("- **Device Credential:** ${security.deviceCredentialStatus}")
    }

    private fun formatMb(bytes: Long): Long = bytes / (1024L * 1024L)
}

/**
 * Device build, OS version, SoC, and supported ABI metadata.
 */
data class BuildDna(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val hardware: String,
    val board: String,
    val bootloader: String,
    val fingerprint: String,
    val sdkInt: Int,
    val release: String,
    val securityPatch: String,
    val socManufacturer: String?,
    val socModel: String?,
    val supportedAbis: List<String>,
    val supported64BitAbis: List<String>,
    val supported32BitAbis: List<String>
)

/**
 * CPU core count, RAM availability, and internal storage capacity metrics.
 */
data class MemoryStorageDna(
    val cpuCores: Int,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemory: Boolean,
    val memoryClassMb: Int,
    val largeMemoryClassMb: Int,
    val internalStorageTotalBytes: Long,
    val internalStorageAvailableBytes: Long
)

/**
 * Display resolution, density, refresh rate, HDR, and wide color gamut capabilities.
 */
data class DisplayDna(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val density: Float,
    val refreshRateHz: Float,
    val supportedRefreshRatesHz: List<Float>,
    val isHdr: Boolean,
    val hdrTypes: List<String>,
    val isWideColorGamut: Boolean
)

/**
 * Hardware profile and supported capabilities for a single camera device.
 */
data class CameraUnitDna(
    val cameraId: String,
    val lensFacing: String,
    val hardwareLevel: String,
    val capabilities: List<String>
)

/**
 * Aggregate camera feature support and enumerated [CameraUnitDna] entries.
 */
data class CameraDna(
    val hasCameraFeature: Boolean,
    val hasFrontCamera: Boolean,
    val hasConcurrentCamera: Boolean,
    val cameras: List<CameraUnitDna>
)

/**
 * Audio hardware features, MIDI support, I/O device counts, and spatializer status.
 */
data class AudioDna(
    val hasMicrophone: Boolean,
    val hasLowLatencyAudio: Boolean,
    val hasProAudio: Boolean,
    val hasMidi: Boolean,
    val midiDeviceCount: Int,
    val outputDevicesCount: Int,
    val inputDevicesCount: Int,
    val spatializerSupported: Boolean,
    val spatializerEnabled: Boolean,
    val spatializerHeadTrackerAvailable: Boolean
)

/**
 * Available hardware sensor count, common sensor presence flags, and sensor names.
 */
data class SensorDna(
    val totalSensors: Int,
    val hasAccelerometer: Boolean,
    val hasGyroscope: Boolean,
    val hasMagnetometer: Boolean,
    val hasBarometer: Boolean,
    val hasStepCounter: Boolean,
    val hasHeartRate: Boolean,
    val hasProximity: Boolean,
    val hasLight: Boolean,
    val sensorNames: List<String>
)

/**
 * Telephony capability, SIM/network state, eSIM and 5G support, and active transports.
 */
data class TelephonyDna(
    val hasTelephonyFeature: Boolean,
    val phoneType: String,
    val simState: String,
    val networkOperatorName: String?,
    val isEsimSupported: Boolean,
    val is5gCapable: Boolean,
    val activeNetworkTransports: List<String>
)

/**
 * NFC, Bluetooth/BLE, Wi-Fi, and UWB hardware and feature support flags.
 */
data class ConnectivityDna(
    val hasNfc: Boolean,
    val isNfcEnabled: Boolean,
    val hasNfcHce: Boolean,
    val hasBluetooth: Boolean,
    val hasBluetoothLe: Boolean,
    val isBleExtendedAdvertisingSupported: Boolean,
    val isBleLeAudioSupported: Boolean,
    val hasWifi: Boolean,
    val hasWifiDirect: Boolean,
    val hasWifiAware: Boolean,
    val hasWifiRtt: Boolean,
    val hasUwb: Boolean
)

/**
 * Hardware-backed keystore, lock screen security, and biometric availability statuses.
 */
data class SecurityDna(
    val hasStrongBoxKeystore: Boolean,
    val isDeviceSecure: Boolean,
    val biometricStrongStatus: String,
    val biometricWeakStatus: String,
    val deviceCredentialStatus: String
)

/**
 * Represents the collection lifecycle state of a device DNA report.
 */
sealed interface DeviceDnaState {
    data object Idle : DeviceDnaState
    data object Collecting : DeviceDnaState
    data class Ready(val report: DeviceDnaReport) : DeviceDnaState
    data class Error(val message: String) : DeviceDnaState
}

/**
 * Aggregates device hardware, OS, connectivity, and security capabilities into a [DeviceDnaReport].
 */
class DeviceDnaReportManager(context: Context) {

    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager

    private val _state = MutableStateFlow<DeviceDnaState>(DeviceDnaState.Idle)
    val state: StateFlow<DeviceDnaState> = _state.asStateFlow()

    /**
     * Collects a fresh [DeviceDnaReport] on [Dispatchers.IO] and updates [state].
     */
    suspend fun collectReport(): Result<DeviceDnaReport> {
        _state.value = DeviceDnaState.Collecting
        return withContext(Dispatchers.IO) {
            runCatching {
                DeviceDnaReport(
                    generatedAtEpochMs = System.currentTimeMillis(),
                    build = collectBuildDna(),
                    memoryStorage = collectMemoryStorageDna(),
                    display = collectDisplayDna(),
                    camera = collectCameraDna(),
                    audio = collectAudioDna(),
                    sensors = collectSensorDna(),
                    telephony = collectTelephonyDna(),
                    connectivity = collectConnectivityDna(),
                    security = collectSecurityDna()
                )
            }.onSuccess { report ->
                _state.value = DeviceDnaState.Ready(report)
            }.onFailure { error ->
                _state.value = DeviceDnaState.Error(error.message ?: "Failed to collect Device DNA")
            }
        }
    }

    private fun collectBuildDna(): BuildDna {
        val socMfg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MANUFACTURER else null
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else null
        return BuildDna(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            model = Build.MODEL,
            device = Build.DEVICE,
            hardware = Build.HARDWARE,
            board = Build.BOARD,
            bootloader = Build.BOOTLOADER,
            fingerprint = Build.FINGERPRINT,
            sdkInt = Build.VERSION.SDK_INT,
            release = Build.VERSION.RELEASE,
            securityPatch = Build.VERSION.SECURITY_PATCH,
            socManufacturer = socMfg,
            socModel = socModel,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            supported64BitAbis = Build.SUPPORTED_64_BIT_ABIS.toList(),
            supported32BitAbis = Build.SUPPORTED_32_BIT_ABIS.toList()
        )
    }

    private fun collectMemoryStorageDna(): MemoryStorageDna {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        return MemoryStorageDna(
            cpuCores = Runtime.getRuntime().availableProcessors(),
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            lowMemory = memInfo.lowMemory,
            memoryClassMb = am?.memoryClass ?: 0,
            largeMemoryClassMb = am?.largeMemoryClass ?: 0,
            internalStorageTotalBytes = statFs?.totalBytes ?: 0L,
            internalStorageAvailableBytes = statFs?.availableBytes ?: 0L
        )
    }

    private fun collectDisplayDna(): DisplayDna {
        val dm = appContext.resources.displayMetrics
        val displayManager = appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)

        val refreshRate = display?.refreshRate ?: 60f
        val supportedRates = display?.supportedModes
            ?.map { it.refreshRate }
            ?.distinct()
            ?.sorted()
            ?: listOf(refreshRate)

        val hdrTypes = extractHdrTypes(display)
        val isWideGamut = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.resources.configuration.isScreenWideColorGamut
        } else {
            false
        }

        return DisplayDna(
            widthPx = dm.widthPixels,
            heightPx = dm.heightPixels,
            densityDpi = dm.densityDpi,
            density = dm.density,
            refreshRateHz = refreshRate,
            supportedRefreshRatesHz = supportedRates,
            isHdr = hdrTypes.isNotEmpty(),
            hdrTypes = hdrTypes,
            isWideColorGamut = isWideGamut
        )
    }

    @Suppress("DEPRECATION")
    private fun extractHdrTypes(display: Display?): List<String> {
        if (display == null) return emptyList()
        val rawTypes: IntArray = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            display.mode.supportedHdrTypes
        } else {
            display.hdrCapabilities?.supportedHdrTypes ?: intArrayOf()
        }
        return rawTypes.map { type ->
            when (type) {
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "DOLBY_VISION"
                Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10_PLUS"
                else -> "UNKNOWN($type)"
            }
        }
    }

    private fun collectCameraDna(): CameraDna {
        val hasCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        val hasFront = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
        val hasConcurrent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_CONCURRENT)
        } else {
            false
        }

        val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val units = runCatching {
            cameraManager?.cameraIdList?.mapNotNull { id ->
                runCatching {
                    val chars = cameraManager.getCameraCharacteristics(id)
                    val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
                        CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                        CameraCharacteristics.LENS_FACING_BACK -> "BACK"
                        CameraCharacteristics.LENS_FACING_EXTERNAL -> "EXTERNAL"
                        else -> "UNKNOWN"
                    }
                    val level = mapHardwareLevel(chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL))
                    val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                        ?.map { mapCameraCapability(it) }
                        ?: emptyList()
                    CameraUnitDna(
                        cameraId = id,
                        lensFacing = facing,
                        hardwareLevel = level,
                        capabilities = caps
                    )
                }.getOrNull()
            } ?: emptyList()
        }.getOrDefault(emptyList())

        return CameraDna(
            hasCameraFeature = hasCamera,
            hasFrontCamera = hasFront,
            hasConcurrentCamera = hasConcurrent,
            cameras = units
        )
    }

    private fun mapHardwareLevel(level: Int?): String = when (level) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            level == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL
        ) {
            "EXTERNAL"
        } else {
            "UNKNOWN"
        }
    }

    private fun mapCameraCapability(cap: Int): String = when (cap) {
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE -> "BACKWARD_COMPATIBLE"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR -> "MANUAL_SENSOR"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING -> "MANUAL_POST_PROCESSING"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW -> "RAW"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_READ_SENSOR_SETTINGS -> "READ_SENSOR_SETTINGS"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE -> "BURST_CAPTURE"
        CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT -> "DEPTH_OUTPUT"
        else -> "CAP_$cap"
    }

    private fun collectAudioDna(): AudioDna {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val outputs = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.size ?: 0
        val inputs = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.size ?: 0

        val (spatialSupported, spatialEnabled, headTracker) =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && audioManager != null) {
                readSpatializerInfo(audioManager)
            } else {
                Triple(false, false, false)
            }

        val hasMidi = pm.hasSystemFeature(PackageManager.FEATURE_MIDI)
        val midiCount = if (hasMidi) countMidiDevices() else 0

        return AudioDna(
            hasMicrophone = pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
            hasLowLatencyAudio = pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_LOW_LATENCY),
            hasProAudio = pm.hasSystemFeature(PackageManager.FEATURE_AUDIO_PRO),
            hasMidi = hasMidi,
            midiDeviceCount = midiCount,
            outputDevicesCount = outputs,
            inputDevicesCount = inputs,
            spatializerSupported = spatialSupported,
            spatializerEnabled = spatialEnabled,
            spatializerHeadTrackerAvailable = headTracker
        )
    }

    @RequiresApi(Build.VERSION_CODES.S_V2)
    private fun readSpatializerInfo(audioManager: AudioManager): Triple<Boolean, Boolean, Boolean> {
        val spatializer = audioManager.spatializer
        val headTracker = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            spatializer.isHeadTrackerAvailable
        } else {
            false
        }
        return Triple(spatializer.isAvailable, spatializer.isEnabled, headTracker)
    }

    @Suppress("DEPRECATION")
    private fun countMidiDevices(): Int {
        val midiManager = appContext.getSystemService(Context.MIDI_SERVICE) as? MidiManager ?: return 0
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                midiManager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM).size
            } else {
                midiManager.devices.size
            }
        }.getOrDefault(0)
    }

    private fun collectSensorDna(): SensorDna {
        val sm = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val all = sm?.getSensorList(Sensor.TYPE_ALL) ?: emptyList()
        return SensorDna(
            totalSensors = all.size,
            hasAccelerometer = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
            hasGyroscope = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
            hasMagnetometer = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
            hasBarometer = sm?.getDefaultSensor(Sensor.TYPE_PRESSURE) != null,
            hasStepCounter = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null,
            hasHeartRate = sm?.getDefaultSensor(Sensor.TYPE_HEART_RATE) != null,
            hasProximity = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null,
            hasLight = sm?.getDefaultSensor(Sensor.TYPE_LIGHT) != null,
            sensorNames = all.map { it.name }.distinct()
        )
    }

    private fun collectTelephonyDna(): TelephonyDna {
        val hasTelephony = pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val tm = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

        @Suppress("DEPRECATION")
        val phoneType = when (tm?.phoneType) {
            TelephonyManager.PHONE_TYPE_GSM -> "GSM"
            TelephonyManager.PHONE_TYPE_CDMA -> "CDMA"
            TelephonyManager.PHONE_TYPE_SIP -> "SIP"
            TelephonyManager.PHONE_TYPE_NONE -> "NONE"
            else -> "UNKNOWN"
        }
        val simState = when (tm?.simState) {
            TelephonyManager.SIM_STATE_READY -> "READY"
            TelephonyManager.SIM_STATE_ABSENT -> "ABSENT"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN_REQUIRED"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK_REQUIRED"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "NETWORK_LOCKED"
            TelephonyManager.SIM_STATE_NOT_READY -> "NOT_READY"
            else -> "UNKNOWN"
        }

        val isEsim = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val euicc = appContext.getSystemService(Context.EUICC_SERVICE) as? EuiccManager
            euicc?.isEnabled == true
        } else {
            false
        }

        val is5gCapable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && tm != null) {
            try {
                (tm.supportedRadioAccessFamily and TelephonyManager.NETWORK_TYPE_BITMASK_NR) != 0L
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }

        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val transports = buildList {
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("WIFI")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("CELLULAR")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) add("BLUETOOTH")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("ETHERNET")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
            }
        }

        return TelephonyDna(
            hasTelephonyFeature = hasTelephony,
            phoneType = phoneType,
            simState = simState,
            networkOperatorName = tm?.networkOperatorName?.takeIf { it.isNotBlank() },
            isEsimSupported = isEsim,
            is5gCapable = is5gCapable,
            activeNetworkTransports = transports
        )
    }

    private fun collectConnectivityDna(): ConnectivityDna {
        val hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
        val nfcEnabled = if (hasNfc) {
            runCatching { NfcAdapter.getDefaultAdapter(appContext)?.isEnabled == true }.getOrDefault(false)
        } else {
            false
        }

        val hasBt = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        val hasBle = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val btAdapter = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

        val extAdv = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { btAdapter?.isLeExtendedAdvertisingSupported == true }.getOrDefault(false)
        } else {
            false
        }

        val leAudio = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                btAdapter?.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)
        } else {
            false
        }

        val hasWifiAware = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
        } else {
            false
        }

        val hasWifiRtt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
        } else {
            false
        }

        return ConnectivityDna(
            hasNfc = hasNfc,
            isNfcEnabled = nfcEnabled,
            hasNfcHce = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION),
            hasBluetooth = hasBt,
            hasBluetoothLe = hasBle,
            isBleExtendedAdvertisingSupported = extAdv,
            isBleLeAudioSupported = leAudio,
            hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI),
            hasWifiDirect = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT),
            hasWifiAware = hasWifiAware,
            hasWifiRtt = hasWifiRtt,
            hasUwb = pm.hasSystemFeature("android.hardware.uwb")
        )
    }

    private fun collectSecurityDna(): SecurityDna {
        val hasStrongBox = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
        } else {
            false
        }
        val keyguard = appContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val biometricManager = BiometricManager.from(appContext)

        return SecurityDna(
            hasStrongBoxKeystore = hasStrongBox,
            isDeviceSecure = keyguard?.isDeviceSecure == true,
            biometricStrongStatus = mapBiometricStatus(
                biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            ),
            biometricWeakStatus = mapBiometricStatus(
                biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            ),
            deviceCredentialStatus = mapBiometricStatus(
                biometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            )
        )
    }

    private fun mapBiometricStatus(code: Int): String = when (code) {
        BiometricManager.BIOMETRIC_SUCCESS -> "AVAILABLE"
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "NO_HARDWARE"
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "HW_UNAVAILABLE"
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "NONE_ENROLLED"
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "SECURITY_UPDATE_REQUIRED"
        BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> "UNSUPPORTED"
        BiometricManager.BIOMETRIC_STATUS_UNKNOWN -> "UNKNOWN"
        else -> "CODE_$code"
    }
}
