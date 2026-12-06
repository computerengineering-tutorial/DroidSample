package com.example.droidsample.ranging

import android.content.Context
import android.os.Build
import android.os.CancellationSignal
import android.ranging.DataNotificationConfig
import android.ranging.RangingCapabilities
import android.ranging.RangingConfig
import android.ranging.RangingData
import android.ranging.RangingDevice
import android.ranging.RangingManager
import android.ranging.RangingMeasurement
import android.ranging.RangingPreference
import android.ranging.RangingSession
import android.ranging.SensorFusionParams
import android.ranging.SessionConfig
import android.ranging.ble.cs.BleCsRangingCapabilities
import android.ranging.ble.cs.BleCsRangingParams
import android.ranging.ble.rssi.BleRssiRangingParams
import android.ranging.oob.DeviceHandle
import android.ranging.oob.OobInitiatorRangingConfig
import android.ranging.oob.OobResponderRangingConfig
import android.ranging.oob.TransportHandle
import android.ranging.raw.RawInitiatorRangingConfig
import android.ranging.raw.RawRangingDevice
import android.ranging.raw.RawResponderRangingConfig
import android.ranging.uwb.UwbAddress
import android.ranging.uwb.UwbComplexChannel
import android.ranging.uwb.UwbRangingCapabilities
import android.ranging.uwb.UwbRangingParams
import android.ranging.wifi.rtt.RttRangingCapabilities
import android.ranging.wifi.rtt.RttRangingParams
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Supported ranging technologies exposed by Android 16 (`android.ranging.RangingManager`).
 */
enum class RangingTech(
    val label: String,
    val description: String
) {
    UWB("UWB", "Ultra-Wideband precise distance & AoA (azimuth/elevation)"),
    BLE_CS("BLE CS", "Bluetooth LE Channel Sounding phase-based ranging"),
    BLE_RSSI("BLE RSSI", "Bluetooth LE signal strength proximity estimation"),
    WIFI_NAN_RTT("Wi-Fi NAN RTT", "Wi-Fi Neighbor Awareness Networking Round-Trip Time")
}

/**
 * Device role in a ranging session (`RangingPreference.DEVICE_ROLE_*`).
 */
enum class RangingRole(val label: String) {
    INITIATOR("Initiator"),
    RESPONDER("Responder")
}

/**
 * Ranging session configuration type (`RangingConfig.RANGING_SESSION_*`).
 */
enum class RangingSessionType(val label: String) {
    RAW("Raw"),
    OOB("OOB")
}

/**
 * Availability state for a ranging technology from `RangingCapabilities`.
 */
enum class TechAvailability(val label: String) {
    ENABLED("Enabled"),
    NOT_SUPPORTED("Not Supported"),
    DISABLED_USER("Disabled by User"),
    DISABLED_REGULATORY("Disabled (Regulatory)"),
    DISABLED_USER_RESTRICTIONS("Disabled (Restrictions)"),
    UNKNOWN("Unknown")
}

/**
 * Snapshot of UWB hardware capabilities (`UwbRangingCapabilities`).
 */
data class UwbCapabilityInfo(
    val supportedChannels: List<Int>,
    val supportedConfigIds: List<Int> = emptyList(),
    val supportedPreambleIndexes: List<Int> = emptyList(),
    val supportedSlotDurations: List<Int> = emptyList(),
    val supportedNotificationConfigurations: List<Int> = emptyList(),
    val supportedRangingUpdateRates: List<Int> = emptyList(),
    val minimumRangingIntervalMs: Long? = null,
    val isDistanceSupported: Boolean,
    val isAzimuthSupported: Boolean,
    val isElevationSupported: Boolean,
    val isRangingIntervalReconfigureSupported: Boolean,
    val isBackgroundRangingSupported: Boolean = false
)

/**
 * Snapshot of BLE Channel Sounding capabilities (`BleCsRangingCapabilities`).
 */
data class CsCapabilityInfo(
    val supportedSecurityLevels: Set<Int>
)

/**
 * Snapshot of Wi-Fi NAN RTT capabilities (`RttRangingCapabilities`).
 */
data class RttCapabilityInfo(
    val hasPeriodicRangingHardwareFeature: Boolean
)

/**
 * Immutable snapshot of device ranging capabilities for UI rendering.
 */
data class RangingCapabilitiesSnapshot(
    val isApi36Supported: Boolean = Build.VERSION.SDK_INT >= 36,
    val availability: Map<RangingTech, TechAvailability> = emptyMap(),
    val uwb: UwbCapabilityInfo? = null,
    val cs: CsCapabilityInfo? = null,
    val rtt: RttCapabilityInfo? = null,
    val lastUpdatedMillis: Long = 0L,
    val statusMessage: String = if (Build.VERSION.SDK_INT >= 36) {
        "Tap Refresh to query RangingManager capabilities."
    } else {
        "Android 16 (API 36) required for android.ranging. Running on API ${Build.VERSION.SDK_INT}."
    }
)

/**
 * Confidence level mapped from `RangingMeasurement.CONFIDENCE_*`.
 */
enum class MeasurementConfidence(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low"),
    UNKNOWN("Unknown")
}

/**
 * Single telemetry measurement derived from `android.ranging.RangingData` and `RangingMeasurement`.
 */
data class RangingDataSample(
    val technology: RangingTech,
    val peerUuid: String,
    val distanceMeters: Double?,
    val distanceConfidence: MeasurementConfidence = MeasurementConfidence.UNKNOWN,
    val azimuthDegrees: Double?,
    val azimuthConfidence: MeasurementConfidence = MeasurementConfidence.UNKNOWN,
    val elevationDegrees: Double?,
    val elevationConfidence: MeasurementConfidence = MeasurementConfidence.UNKNOWN,
    val rssiDbm: Int?,
    val timestampMillis: Long
)

/**
 * Update rate preset for raw ranging parameters (`RawRangingDevice.UPDATE_RATE_*`).
 */
enum class RangingUpdateRateOption(val label: String) {
    NORMAL("Normal"),
    INFREQUENT("Infrequent"),
    FREQUENT("Frequent")
}

/**
 * Data notification mode (`DataNotificationConfig.NOTIFICATION_CONFIG_*`).
 */
enum class DataNotificationMode(val label: String) {
    ENABLE("Enable"),
    DISABLE("Disable"),
    PROXIMITY_EDGE("Proximity Edge"),
    PROXIMITY_LEVEL("Proximity Level")
}

/**
 * OOB ranging mode (`OobInitiatorRangingConfig.RANGING_MODE_*`).
 */
enum class OobRangingModeOption(val label: String) {
    AUTO("Auto"),
    FUSED("Fused"),
    HIGH_ACCURACY("High Accuracy"),
    HIGH_ACCURACY_PREFERRED("High Accuracy Preferred")
}

/**
 * OOB security level (`OobInitiatorRangingConfig.SECURITY_LEVEL_*`).
 */
enum class OobSecurityLevelOption(val label: String) {
    BASIC("Basic"),
    SECURE("Secure")
}

/**
 * BLE Channel Sounding location type (`BleCsRangingParams.LOCATION_TYPE_*`).
 */
enum class CsLocationTypeOption(val label: String) {
    UNKNOWN("Unknown"),
    INDOOR("Indoor"),
    OUTDOOR("Outdoor")
}

/**
 * BLE Channel Sounding sight type (`BleCsRangingParams.SIGHT_TYPE_*`).
 */
enum class CsSightTypeOption(val label: String) {
    UNKNOWN("Unknown"),
    LINE_OF_SIGHT("LOS"),
    NON_LINE_OF_SIGHT("NLOS")
}

/**
 * Inspection snapshot of the OOB `TransportHandle` loopback channel.
 */
data class OobTransportSnapshot(
    val isRegistered: Boolean = false,
    val sentPackets: Int = 0,
    val receivedPackets: Int = 0,
    val lastSentHex: String = "",
    val lastReceivedHex: String = "",
    val lastEvent: String = "Idle"
)

/**
 * UI state for the interactive Ranging Session Lab tab.
 */
data class RangingSessionUiState(
    val isApi36Supported: Boolean = Build.VERSION.SDK_INT >= 36,
    val sessionState: String = if (Build.VERSION.SDK_INT >= 36) "Idle" else "Unavailable (API < 36)",
    val isSessionActive: Boolean = false,
    val selectedTech: RangingTech = RangingTech.UWB,
    val selectedRole: RangingRole = RangingRole.INITIATOR,
    val selectedSessionType: RangingSessionType = RangingSessionType.RAW,
    val rangingIntervalMs: Int = 200,
    val updateRate: RangingUpdateRateOption = RangingUpdateRateOption.NORMAL,
    // SessionConfig options
    val sensorFusionEnabled: Boolean = true,
    val angleOfArrivalNeeded: Boolean = true,
    val measurementsLimit: Int = 0,
    val dataNotificationMode: DataNotificationMode = DataNotificationMode.ENABLE,
    val proximityNearCm: Int = 50,
    val proximityFarCm: Int = 300,
    // UWB options
    val uwbChannel: Int = 9,
    val uwbPreambleIndex: Int = 10,
    val uwbSlotDurationMs: Int = 2,
    val uwbProvisionedKeyEnabled: Boolean = false,
    // BLE CS / RSSI options
    val peerBluetoothAddress: String = "AA:BB:CC:00:11:22",
    val csSecurityLevelOne: Boolean = true,
    val csLocationType: CsLocationTypeOption = CsLocationTypeOption.INDOOR,
    val csSightType: CsSightTypeOption = CsSightTypeOption.LINE_OF_SIGHT,
    // Wi-Fi NAN RTT options
    val rttServiceName: String = "droidsample_rtt",
    val rttPeriodicHwEnabled: Boolean = false,
    // OOB options
    val oobRangingMode: OobRangingModeOption = OobRangingModeOption.AUTO,
    val oobSecurityLevel: OobSecurityLevelOption = OobSecurityLevelOption.BASIC,
    val oobFastestIntervalMs: Int = 100,
    val oobSlowestIntervalMs: Int = 1000,
    val oobTransport: OobTransportSnapshot = OobTransportSnapshot(),
    // Telemetry
    val latestSample: RangingDataSample? = null,
    val sampleHistory: List<RangingDataSample> = emptyList(),
    val builtConfigSummary: String = "",
    val eventLog: List<String> = emptyList()
)

/**
 * Coordinates Android 16 (`android.ranging`) capability discovery and ranging session lifecycle
 * with safe `Build.VERSION.SDK_INT >= 36` guards for `minSdk = 24`.
 */
class RangingLabManager(private val context: Context) {

    private val _capabilitiesState = MutableStateFlow(RangingCapabilitiesSnapshot())
    val capabilitiesState: StateFlow<RangingCapabilitiesSnapshot> = _capabilitiesState.asStateFlow()

    private val _sessionState = MutableStateFlow(RangingSessionUiState())
    val sessionState: StateFlow<RangingSessionUiState> = _sessionState.asStateFlow()

    private val executor: Executor = Executors.newSingleThreadExecutor()

    private var capabilitiesCallback: Any? = null
    private var activeSession: Any? = null
    private var cancellationSignal: CancellationSignal? = null
    private var activePeerDevice: Any? = null
    private var activeOobTransport: Any? = null

    /**
     * Queries `RangingManager` for current technology availability and hardware capabilities.
     */
    fun refreshCapabilities() {
        if (Build.VERSION.SDK_INT < 36) {
            _capabilitiesState.update {
                it.copy(
                    isApi36Supported = false,
                    availability = RangingTech.entries.associateWith { TechAvailability.NOT_SUPPORTED },
                    statusMessage = "android.ranging requires Android 16 (API 36). Current API: ${Build.VERSION.SDK_INT}."
                )
            }
            return
        }
        registerCapabilitiesApi36()
    }

    /**
     * Unregisters any active `RangingCapabilitiesCallback`.
     */
    fun unregisterCapabilities() {
        if (Build.VERSION.SDK_INT >= 36) {
            unregisterCapabilitiesApi36()
        }
    }

    /**
     * Selects the active [RangingTech] for the next session.
     */
    fun selectTechnology(tech: RangingTech) {
        _sessionState.update { it.copy(selectedTech = tech) }
    }

    /**
     * Selects the [RangingRole] (Initiator or Responder) for the next session.
     */
    fun selectRole(role: RangingRole) {
        _sessionState.update { it.copy(selectedRole = role) }
    }

    /**
     * Selects the [RangingSessionType] (Raw or OOB) for the next session.
     */
    fun selectSessionType(sessionType: RangingSessionType) {
        _sessionState.update { it.copy(selectedSessionType = sessionType) }
    }

    /**
     * Updates the [RangingUpdateRateOption] applied to raw ranging parameter builders.
     */
    fun selectUpdateRate(rate: RangingUpdateRateOption) {
        _sessionState.update { it.copy(updateRate = rate) }
    }

    /**
     * Toggles [SensorFusionParams] enablement in [SessionConfig].
     */
    fun setSensorFusionEnabled(enabled: Boolean) {
        _sessionState.update { it.copy(sensorFusionEnabled = enabled) }
    }

    /**
     * Toggles whether Angle of Arrival (AoA) is requested in [SessionConfig].
     */
    fun setAngleOfArrivalNeeded(needed: Boolean) {
        _sessionState.update { it.copy(angleOfArrivalNeeded = needed) }
    }

    /**
     * Updates the [DataNotificationMode] and proximity thresholds in [DataNotificationConfig].
     */
    fun updateDataNotificationConfig(
        mode: DataNotificationMode,
        nearCm: Int = _sessionState.value.proximityNearCm,
        farCm: Int = _sessionState.value.proximityFarCm
    ) {
        _sessionState.update {
            it.copy(
                dataNotificationMode = mode,
                proximityNearCm = nearCm.coerceAtLeast(10),
                proximityFarCm = farCm.coerceAtLeast(nearCm + 10)
            )
        }
    }

    /**
     * Updates UWB-specific parameters (`UwbComplexChannel`, slot duration, and session key mode).
     */
    fun updateUwbParams(
        channel: Int = _sessionState.value.uwbChannel,
        preambleIndex: Int = _sessionState.value.uwbPreambleIndex,
        slotDurationMs: Int = _sessionState.value.uwbSlotDurationMs,
        provisionedKeyEnabled: Boolean = _sessionState.value.uwbProvisionedKeyEnabled
    ) {
        _sessionState.update {
            it.copy(
                uwbChannel = channel,
                uwbPreambleIndex = preambleIndex,
                uwbSlotDurationMs = slotDurationMs,
                uwbProvisionedKeyEnabled = provisionedKeyEnabled
            )
        }
    }

    /**
     * Updates BLE Channel Sounding parameters (`BleCsRangingParams`).
     */
    fun updateBleCsParams(
        securityLevelOne: Boolean = _sessionState.value.csSecurityLevelOne,
        locationType: CsLocationTypeOption = _sessionState.value.csLocationType,
        sightType: CsSightTypeOption = _sessionState.value.csSightType
    ) {
        _sessionState.update {
            it.copy(
                csSecurityLevelOne = securityLevelOne,
                csLocationType = locationType,
                csSightType = sightType
            )
        }
    }

    /**
     * Updates Wi-Fi NAN RTT parameters (`RttRangingParams`).
     */
    fun updateRttParams(
        serviceName: String = _sessionState.value.rttServiceName,
        periodicHwEnabled: Boolean = _sessionState.value.rttPeriodicHwEnabled
    ) {
        _sessionState.update {
            it.copy(
                rttServiceName = serviceName.ifBlank { "droidsample_rtt" },
                rttPeriodicHwEnabled = periodicHwEnabled
            )
        }
    }

    /**
     * Updates OOB initiator/responder configuration parameters (`OobInitiatorRangingConfig`).
     */
    fun updateOobParams(
        mode: OobRangingModeOption = _sessionState.value.oobRangingMode,
        securityLevel: OobSecurityLevelOption = _sessionState.value.oobSecurityLevel
    ) {
        _sessionState.update {
            it.copy(
                oobRangingMode = mode,
                oobSecurityLevel = securityLevel
            )
        }
    }

    /**
     * Inspects the current `RangingPreference`, `SessionConfig`, and technology-specific params
     * without starting hardware ranging, or triggers a loopback frame on `TransportHandle`.
     */
    fun inspectCurrentConfigAndLoopback(sendLoopbackProbe: Boolean = false) {
        if (Build.VERSION.SDK_INT < 36) {
            appendLog("Config inspection requires API 36 (device is API ${Build.VERSION.SDK_INT}).")
            return
        }
        inspectCurrentConfigApi36(sendLoopbackProbe)
    }

    /**
     * Creates and starts a `RangingSession` using the selected technology, role, and session type.
     */
    fun startSession() {
        if (Build.VERSION.SDK_INT < 36) {
            appendLog("Skipped start: android.ranging requires API 36 (device is API ${Build.VERSION.SDK_INT}).")
            return
        }
        startSessionApi36()
    }

    /**
     * Stops and closes any active `RangingSession`.
     */
    fun stopSession() {
        if (Build.VERSION.SDK_INT < 36) {
            _sessionState.update { it.copy(isSessionActive = false, sessionState = "Unavailable (API < 36)") }
            return
        }
        stopSessionApi36()
    }

    /**
     * Reconfigures the active session's ranging interval in milliseconds.
     */
    fun reconfigureInterval(intervalMs: Int) {
        _sessionState.update { it.copy(rangingIntervalMs = intervalMs) }
        if (Build.VERSION.SDK_INT >= 36) {
            reconfigureIntervalApi36(intervalMs)
        } else {
            appendLog("Interval preference updated to ${intervalMs}ms (API < 36 fallback).")
        }
    }

    /**
     * Adds a peer device configuration to an already-open session (`addDeviceToRangingSession`).
     */
    fun addPeerDevice() {
        if (Build.VERSION.SDK_INT < 36) {
            appendLog("addDeviceToRangingSession requires API 36.")
            return
        }
        addPeerDeviceApi36()
    }

    /**
     * Removes the tracked peer device from an open session (`removeDeviceFromRangingSession`).
     */
    fun removePeerDevice() {
        if (Build.VERSION.SDK_INT < 36) {
            appendLog("removeDeviceFromRangingSession requires API 36.")
            return
        }
        removePeerDeviceApi36()
    }

    /**
     * Releases callbacks and closes any open ranging session.
     */
    fun dispose() {
        unregisterCapabilities()
        stopSession()
    }

    @RequiresApi(36)
    private fun getRangingManager(): RangingManager? =
        context.getSystemService(RangingManager::class.java)

    @RequiresApi(36)
    private fun registerCapabilitiesApi36() {
        val manager = getRangingManager()
        if (manager == null) {
            _capabilitiesState.update {
                it.copy(statusMessage = "RangingManager system service is unavailable on this device.")
            }
            return
        }

        unregisterCapabilitiesApi36()

        val callback = RangingManager.RangingCapabilitiesCallback { capabilities ->
            val mappedAvailability = mapAvailability(capabilities.technologyAvailability)
            val uwbInfo = capabilities.uwbCapabilities?.toInfo()
            val csInfo = capabilities.csCapabilities?.toInfo()
            val rttInfo = capabilities.rttRangingCapabilities?.toInfo()

            _capabilitiesState.update {
                it.copy(
                    isApi36Supported = true,
                    availability = mappedAvailability,
                    uwb = uwbInfo,
                    cs = csInfo,
                    rtt = rttInfo,
                    lastUpdatedMillis = System.currentTimeMillis(),
                    statusMessage = "Capabilities updated from RangingManager."
                )
            }
        }

        try {
            manager.registerCapabilitiesCallback(executor, callback)
            capabilitiesCallback = callback
        } catch (se: SecurityException) {
            _capabilitiesState.update {
                it.copy(statusMessage = "Missing android.permission.RANGING: ${se.message}")
            }
        } catch (t: Throwable) {
            _capabilitiesState.update {
                it.copy(statusMessage = "Failed to register capabilities callback: ${t.message}")
            }
        }
    }

    @RequiresApi(36)
    private fun unregisterCapabilitiesApi36() {
        val existing = capabilitiesCallback as? RangingManager.RangingCapabilitiesCallback ?: return
        try {
            getRangingManager()?.unregisterCapabilitiesCallback(existing)
        } catch (_: Throwable) {
            // Ignore cleanup errors on teardown.
        } finally {
            capabilitiesCallback = null
        }
    }

    @RequiresApi(36)
    private fun startSessionApi36() {
        val manager = getRangingManager()
        if (manager == null) {
            appendLog("RangingManager service not found.")
            return
        }

        stopSessionApi36()

        val current = _sessionState.value
        val callback = object : RangingSession.Callback {
            override fun onOpened() {
                _sessionState.update { it.copy(isSessionActive = true, sessionState = "Opened") }
                appendLog("Session opened (${current.selectedTech.label}, ${current.selectedRole.label}, ${current.selectedSessionType.label}).")
            }

            override fun onOpenFailed(reason: Int) {
                _sessionState.update { it.copy(isSessionActive = false, sessionState = "Open Failed ($reason)") }
                appendLog("Session open failed with reason code $reason.")
            }

            override fun onStarted(peer: RangingDevice, technology: Int) {
                activePeerDevice = peer
                val techLabel = technologyFromInt(technology).label
                _sessionState.update { it.copy(isSessionActive = true, sessionState = "Ranging ($techLabel)") }
                appendLog("Ranging started with peer ${peer.uuid} via $techLabel.")
            }

            override fun onResults(peer: RangingDevice, data: RangingData) {
                val sample = data.toSample(peer)
                _sessionState.update { state ->
                    state.copy(
                        latestSample = sample,
                        sampleHistory = (listOf(sample) + state.sampleHistory).take(20)
                    )
                }
            }

            override fun onStopped(peer: RangingDevice, technology: Int) {
                val techLabel = technologyFromInt(technology).label
                appendLog("Ranging stopped with peer ${peer.uuid} ($techLabel).")
            }

            override fun onClosed(reason: Int) {
                _sessionState.update { it.copy(isSessionActive = false, sessionState = "Closed ($reason)") }
                appendLog("Session closed (reason=$reason).")
            }
        }

        try {
            val session = manager.createRangingSession(executor, callback)
                ?: throw IllegalStateException("createRangingSession returned null")
            val preference = buildRangingPreference(
                tech = current.selectedTech,
                role = current.selectedRole,
                sessionType = current.selectedSessionType
            )
            activeSession = session
            _sessionState.update { it.copy(sessionState = "Starting…") }
            cancellationSignal = session.start(preference)
            appendLog(
                "Requested start: role=${preference.deviceRole}, sessionType=${preference.rangingParams?.rangingSessionType}"
            )
        } catch (se: SecurityException) {
            _sessionState.update { it.copy(isSessionActive = false, sessionState = "Permission Denied") }
            appendLog("SecurityException (grant android.permission.RANGING): ${se.message}")
        } catch (t: Throwable) {
            _sessionState.update { it.copy(isSessionActive = false, sessionState = "Error") }
            appendLog("Failed to start RangingSession: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    @RequiresApi(36)
    private fun stopSessionApi36() {
        val session = activeSession as? RangingSession
        try {
            cancellationSignal?.cancel()
            session?.stop()
            session?.close()
        } catch (t: Throwable) {
            appendLog("Error stopping session: ${t.message}")
        } finally {
            cancellationSignal = null
            activeSession = null
            activePeerDevice = null
            _sessionState.update { it.copy(isSessionActive = false, sessionState = "Idle") }
        }
    }

    @RequiresApi(36)
    private fun reconfigureIntervalApi36(intervalMs: Int) {
        val session = activeSession as? RangingSession
        if (session == null) {
            appendLog("Interval set to ${intervalMs}ms (will apply when session starts).")
            return
        }
        try {
            session.reconfigureRangingInterval(intervalMs)
            appendLog("Reconfigured ranging interval to ${intervalMs}ms.")
        } catch (t: Throwable) {
            appendLog("reconfigureRangingInterval failed: ${t.message}")
        }
    }

    @RequiresApi(36)
    private fun addPeerDeviceApi36() {
        val session = activeSession as? RangingSession
        if (session == null) {
            appendLog("Start a session before adding a peer device.")
            return
        }
        val state = _sessionState.value
        try {
            val config = buildRangingConfig(state.selectedTech, state.selectedRole, state.selectedSessionType)
            session.addDeviceToRangingSession(config)
            appendLog("Added peer device config (${state.selectedTech.label}).")
        } catch (t: Throwable) {
            appendLog("addDeviceToRangingSession failed: ${t.message}")
        }
    }

    @RequiresApi(36)
    private fun removePeerDeviceApi36() {
        val session = activeSession as? RangingSession
        val peer = activePeerDevice as? RangingDevice
        if (session == null || peer == null) {
            appendLog("No active peer device to remove.")
            return
        }
        try {
            session.removeDeviceFromRangingSession(peer)
            appendLog("Removed peer device ${peer.uuid}.")
        } catch (t: Throwable) {
            appendLog("removeDeviceFromRangingSession failed: ${t.message}")
        }
    }

    @RequiresApi(36)
    private fun inspectCurrentConfigApi36(sendLoopbackProbe: Boolean) {
        val state = _sessionState.value
        val preference = buildRangingPreference(
            tech = state.selectedTech,
            role = state.selectedRole,
            sessionType = state.selectedSessionType
        )
        val sessionCfg = preference.sessionConfig
        val dataNotif = sessionCfg.dataNotificationConfig
        val fusion = sessionCfg.sensorFusionParams
        val paramsDetail = preference.rangingParams?.let(::summarizeRangingConfig) ?: "none"
        val summary = buildString {
            append("Role=${preference.deviceRole}, ")
            append("AoA=${sessionCfg.isAngleOfArrivalNeeded}, ")
            append("Limit=${sessionCfg.rangingMeasurementsLimit}, ")
            append("SensorFusion=${fusion.isSensorFusionEnabled}, ")
            append("NotifType=${dataNotif.notificationConfigType} (${dataNotif.proximityNearCm}..${dataNotif.proximityFarCm}cm), ")
            append("Tech=${state.selectedTech.label}/${state.selectedSessionType.label} | ")
            append(paramsDetail)
        }
        _sessionState.update { it.copy(builtConfigSummary = summary) }
        appendLog("Built RangingPreference: $summary")

        if (sendLoopbackProbe) {
            val transport = (activeOobTransport as? DemoLoopbackTransportHandle)
                ?: DemoLoopbackTransportHandle().also { activeOobTransport = it }
            transport.registerReceiveCallback(executor, object : TransportHandle.ReceiveCallback {
                override fun onReceiveData(data: ByteArray) {
                    val hex = data.joinToString(" ") { "%02X".format(it) }
                    _sessionState.update { s ->
                        s.copy(
                            oobTransport = s.oobTransport.copy(
                                isRegistered = true,
                                receivedPackets = s.oobTransport.receivedPackets + 1,
                                lastReceivedHex = hex,
                                lastEvent = "onReceiveData (${data.size} B)"
                            )
                        )
                    }
                    appendLog("OOB TransportHandle.onReceiveData: $hex")
                }

                override fun onSendFailed() {
                    _sessionState.update { s ->
                        s.copy(oobTransport = s.oobTransport.copy(lastEvent = "onSendFailed"))
                    }
                }

                override fun onDisconnect() {
                    _sessionState.update { s ->
                        s.copy(oobTransport = s.oobTransport.copy(lastEvent = "onDisconnect"))
                    }
                }

                override fun onReconnect() {
                    _sessionState.update { s ->
                        s.copy(oobTransport = s.oobTransport.copy(lastEvent = "onReconnect"))
                    }
                }

                override fun onClose() {
                    _sessionState.update { s ->
                        s.copy(oobTransport = s.oobTransport.copy(isRegistered = false, lastEvent = "onClose"))
                    }
                }
            })
            val probe = byteArrayOf(0x4F, 0x4F, 0x42, (state.oobTransport.sentPackets + 1).toByte())
            transport.sendData(probe)
            transport.simulateLoopbackReceive(probe)
        }
    }

    @RequiresApi(36)
    private fun buildRangingPreference(
        tech: RangingTech,
        role: RangingRole,
        sessionType: RangingSessionType
    ): RangingPreference {
        val state = _sessionState.value
        val deviceRole = when (role) {
            RangingRole.INITIATOR -> RangingPreference.DEVICE_ROLE_INITIATOR
            RangingRole.RESPONDER -> RangingPreference.DEVICE_ROLE_RESPONDER
        }
        val config = buildRangingConfig(tech, role, sessionType)
        val notifType = when (state.dataNotificationMode) {
            DataNotificationMode.ENABLE -> DataNotificationConfig.NOTIFICATION_CONFIG_ENABLE
            DataNotificationMode.DISABLE -> DataNotificationConfig.NOTIFICATION_CONFIG_DISABLE
            DataNotificationMode.PROXIMITY_EDGE -> DataNotificationConfig.NOTIFICATION_CONFIG_PROXIMITY_EDGE
            DataNotificationMode.PROXIMITY_LEVEL -> DataNotificationConfig.NOTIFICATION_CONFIG_PROXIMITY_LEVEL
        }
        val dataNotificationConfig = DataNotificationConfig.Builder()
            .setNotificationConfigType(notifType)
            .setProximityNearCm(state.proximityNearCm)
            .setProximityFarCm(state.proximityFarCm)
            .build()
        val sensorFusionParams = SensorFusionParams.Builder()
            .setSensorFusionEnabled(state.sensorFusionEnabled)
            .build()
        val sessionConfig = SessionConfig.Builder()
            .setAngleOfArrivalNeeded(state.angleOfArrivalNeeded)
            .setRangingMeasurementsLimit(state.measurementsLimit)
            .setDataNotificationConfig(dataNotificationConfig)
            .setSensorFusionParams(sensorFusionParams)
            .build()
        return RangingPreference.Builder(deviceRole, config)
            .setSessionConfig(sessionConfig)
            .build()
    }

    @RequiresApi(36)
    private fun buildRangingConfig(
        tech: RangingTech,
        role: RangingRole,
        sessionType: RangingSessionType
    ): RangingConfig {
        val state = _sessionState.value
        val peerDevice = RangingDevice.Builder()
            .setUuid(UUID.randomUUID())
            .build()
        activePeerDevice = peerDevice

        return when (sessionType) {
            RangingSessionType.OOB -> {
                val transport = DemoLoopbackTransportHandle().also { activeOobTransport = it }
                val deviceHandle = DeviceHandle.Builder(peerDevice, transport).build()
                val oobMode = when (state.oobRangingMode) {
                    OobRangingModeOption.AUTO -> OobInitiatorRangingConfig.RANGING_MODE_AUTO
                    OobRangingModeOption.FUSED -> OobInitiatorRangingConfig.RANGING_MODE_FUSED
                    OobRangingModeOption.HIGH_ACCURACY -> OobInitiatorRangingConfig.RANGING_MODE_HIGH_ACCURACY
                    OobRangingModeOption.HIGH_ACCURACY_PREFERRED ->
                        OobInitiatorRangingConfig.RANGING_MODE_HIGH_ACCURACY_PREFERRED
                }
                val oobSecurity = when (state.oobSecurityLevel) {
                    OobSecurityLevelOption.BASIC -> OobInitiatorRangingConfig.SECURITY_LEVEL_BASIC
                    OobSecurityLevelOption.SECURE -> OobInitiatorRangingConfig.SECURITY_LEVEL_SECURE
                }
                when (role) {
                    RangingRole.INITIATOR -> {
                        val handles = listOf(deviceHandle)
                        val oobBuilder = OobInitiatorRangingConfig.Builder()
                            .setRangingMode(oobMode)
                            .setSecurityLevel(oobSecurity)
                            .setFastestRangingInterval(Duration.ofMillis(state.oobFastestIntervalMs.toLong()))
                            .setSlowestRangingInterval(Duration.ofMillis(state.oobSlowestIntervalMs.toLong()))
                        if (handles.size == 1) {
                            oobBuilder.addDeviceHandle(handles.first())
                        } else {
                            oobBuilder.addDeviceHandles(handles)
                        }
                        oobBuilder.build()
                    }
                    RangingRole.RESPONDER -> OobResponderRangingConfig.Builder(deviceHandle).build()
                }
            }
            RangingSessionType.RAW -> {
                val rawDevice = buildRawRangingDevice(peerDevice, tech)
                when (role) {
                    RangingRole.INITIATOR -> {
                        val rawDevices = listOf(rawDevice)
                        val rawBuilder = RawInitiatorRangingConfig.Builder()
                        if (rawDevices.size == 1) {
                            rawBuilder.addRawRangingDevice(rawDevices.first())
                        } else {
                            rawBuilder.addRawRangingDevices(rawDevices)
                        }
                        rawBuilder.build()
                    }
                    RangingRole.RESPONDER -> RawResponderRangingConfig.Builder()
                        .setRawRangingDevice(rawDevice)
                        .build()
                }
            }
        }
    }

    @RequiresApi(36)
    private fun buildRawRangingDevice(peerDevice: RangingDevice, tech: RangingTech): RawRangingDevice {
        val state = _sessionState.value
        val updateRate = when (state.updateRate) {
            RangingUpdateRateOption.NORMAL -> RawRangingDevice.UPDATE_RATE_NORMAL
            RangingUpdateRateOption.INFREQUENT -> RawRangingDevice.UPDATE_RATE_INFREQUENT
            RangingUpdateRateOption.FREQUENT -> RawRangingDevice.UPDATE_RATE_FREQUENT
        }
        val builder = RawRangingDevice.Builder().setRangingDevice(peerDevice)
        when (tech) {
            RangingTech.UWB -> {
                val localAddr = UwbAddress.fromBytes(byteArrayOf(0x01, 0x02))
                val peerAddr = UwbAddress.fromBytes(byteArrayOf(0x03, 0x04))
                val complexChannel = UwbComplexChannel.Builder()
                    .setChannel(state.uwbChannel)
                    .setPreambleIndex(state.uwbPreambleIndex)
                    .build()
                val slotDuration = if (state.uwbSlotDurationMs == 1) {
                    UwbRangingParams.DURATION_1_MS
                } else {
                    UwbRangingParams.DURATION_2_MS
                }
                val configId = if (state.uwbProvisionedKeyEnabled) {
                    UwbRangingParams.CONFIG_PROVISIONED_UNICAST_DS_TWR
                } else {
                    UwbRangingParams.CONFIG_UNICAST_DS_TWR
                }
                val uwbBuilder = UwbRangingParams.Builder(
                    1001,
                    configId,
                    localAddr,
                    peerAddr
                )
                    .setComplexChannel(complexChannel)
                    .setSlotDuration(slotDuration)
                    .setRangingUpdateRate(updateRate)
                if (state.uwbProvisionedKeyEnabled) {
                    uwbBuilder.setSessionKeyInfo(ByteArray(16) { (it + 1).toByte() })
                }
                builder.setUwbRangingParams(uwbBuilder.build())
            }
            RangingTech.BLE_CS -> {
                val locationType = when (state.csLocationType) {
                    CsLocationTypeOption.UNKNOWN -> BleCsRangingParams.LOCATION_TYPE_UNKNOWN
                    CsLocationTypeOption.INDOOR -> BleCsRangingParams.LOCATION_TYPE_INDOOR
                    CsLocationTypeOption.OUTDOOR -> BleCsRangingParams.LOCATION_TYPE_OUTDOOR
                }
                val sightType = when (state.csSightType) {
                    CsSightTypeOption.UNKNOWN -> BleCsRangingParams.SIGHT_TYPE_UNKNOWN
                    CsSightTypeOption.LINE_OF_SIGHT -> BleCsRangingParams.SIGHT_TYPE_LINE_OF_SIGHT
                    CsSightTypeOption.NON_LINE_OF_SIGHT -> BleCsRangingParams.SIGHT_TYPE_NON_LINE_OF_SIGHT
                }
                val securityLevel = if (state.csSecurityLevelOne) {
                    BleCsRangingCapabilities.CS_SECURITY_LEVEL_ONE
                } else {
                    BleCsRangingCapabilities.CS_SECURITY_LEVEL_FOUR
                }
                val csParams = BleCsRangingParams.Builder(state.peerBluetoothAddress)
                    .setLocationType(locationType)
                    .setSightType(sightType)
                    .setSecurityLevel(securityLevel)
                    .setRangingUpdateRate(updateRate)
                    .build()
                builder.setCsRangingParams(csParams)
            }
            RangingTech.BLE_RSSI -> {
                val rssiParams = BleRssiRangingParams.Builder(state.peerBluetoothAddress)
                    .setRangingUpdateRate(updateRate)
                    .build()
                builder.setBleRssiRangingParams(rssiParams)
            }
            RangingTech.WIFI_NAN_RTT -> {
                val rttParams = RttRangingParams.Builder(state.rttServiceName)
                    .setPeriodicRangingHwFeatureEnabled(state.rttPeriodicHwEnabled)
                    .setRangingUpdateRate(updateRate)
                    .build()
                builder.setRttRangingParams(rttParams)
            }
        }
        return builder.build()
    }

    @RequiresApi(36)
    private fun summarizeRangingConfig(config: RangingConfig): String {
        val sessionTypeLabel = when (config.rangingSessionType) {
            RangingConfig.RANGING_SESSION_OOB -> "OOB"
            RangingConfig.RANGING_SESSION_RAW -> "RAW"
            else -> "TYPE(${config.rangingSessionType})"
        }
        return when (config) {
            is RawInitiatorRangingConfig -> {
                val devs = config.rawRangingDevices
                "[$sessionTypeLabel] RawInit(${devs.size}): " + devs.joinToString("; ") { summarizeRawRangingDevice(it) }
            }
            is RawResponderRangingConfig -> {
                "[$sessionTypeLabel] RawResp: " + summarizeRawRangingDevice(config.rawRangingDevice)
            }
            is OobInitiatorRangingConfig -> {
                val handles = config.deviceHandles
                val range = config.getRangingIntervalRange()
                "[$sessionTypeLabel] OobInit(mode=${config.rangingMode}, sec=${config.securityLevel}, " +
                    "fast=${config.fastestRangingInterval.toMillis()}ms, slow=${config.slowestRangingInterval.toMillis()}ms, " +
                    "range=$range, handles=${handles.size}: [${handles.joinToString { h -> "dev=${h.rangingDevice.uuid}, tx=${h.getTransportHandle().javaClass.simpleName}" }}])"
            }
            is OobResponderRangingConfig -> {
                val h = config.deviceHandle
                "[$sessionTypeLabel] OobResp(dev=${h.rangingDevice.uuid}, tx=${h.getTransportHandle().javaClass.simpleName})"
            }
            else -> "[$sessionTypeLabel] $config"
        }
    }

    @RequiresApi(36)
    private fun summarizeRawRangingDevice(raw: RawRangingDevice): String {
        val parts = mutableListOf("dev=${raw.rangingDevice.uuid}")
        raw.uwbRangingParams?.let { uwb ->
            val randomShort = UwbAddress.createRandomShortAddress()
            val cfgLabel = when (uwb.configId) {
                UwbRangingParams.CONFIG_UNICAST_DS_TWR -> "UNICAST_DS_TWR"
                UwbRangingParams.CONFIG_MULTICAST_DS_TWR -> "MULTICAST_DS_TWR"
                UwbRangingParams.CONFIG_PROVISIONED_UNICAST_DS_TWR -> "PROV_UNICAST_DS_TWR"
                UwbRangingParams.CONFIG_PROVISIONED_MULTICAST_DS_TWR -> "PROV_MULTICAST_DS_TWR"
                UwbRangingParams.CONFIG_PROVISIONED_INDIVIDUAL_MULTICAST_DS_TWR -> "PROV_INDIV_MULTICAST"
                UwbRangingParams.CONFIG_PROVISIONED_UNICAST_DS_TWR_VERY_FAST -> "PROV_UNICAST_VERY_FAST"
                else -> "CFG(${uwb.configId})"
            }
            val subSession = if (uwb.subSessionId == UwbRangingParams.SUB_SESSION_UNDEFINED) {
                "none"
            } else {
                uwb.subSessionId.toString()
            }
            val addrLenInfo = "short=${UwbAddress.SHORT_ADDRESS_BYTE_LENGTH}B/ext=${UwbAddress.EXTENDED_ADDRESS_BYTE_LENGTH}B"
            parts.add(
                "UWB(sid=${uwb.sessionId}, sub=$subSession, cfg=$cfgLabel, " +
                    "local=${uwb.deviceAddress} (${uwb.deviceAddress.addressBytes.size}B), " +
                    "peer=${uwb.peerAddress} (${uwb.peerAddress.addressBytes.size}B), " +
                    "ch=${uwb.complexChannel.channel}/p=${uwb.complexChannel.preambleIndex}, " +
                    "slot=${uwb.slotDuration}, rate=${uwb.rangingUpdateRate}, " +
                    "keyLen=${uwb.sessionKeyInfo?.size ?: 0}, subKeyLen=${uwb.subSessionKeyInfo?.size ?: 0}, " +
                    "randSample=$randomShort [$addrLenInfo])"
            )
        }
        raw.csRangingParams?.let { cs ->
            parts.add(
                "BLE_CS(peer=${cs.peerBluetoothAddress}, loc=${cs.locationType}, " +
                    "sight=${cs.sightType}, sec=${cs.securityLevel}, rate=${cs.rangingUpdateRate})"
            )
        }
        raw.bleRssiRangingParams?.let { rssi ->
            parts.add(
                "BLE_RSSI(peer=${rssi.peerBluetoothAddress}, rate=${rssi.rangingUpdateRate})"
            )
        }
        raw.rttRangingParams?.let { rtt ->
            parts.add(
                "RTT(svc=${rtt.serviceName}, periodicHw=${rtt.isPeriodicRangingHwFeatureEnabled}, " +
                    "rate=${rtt.rangingUpdateRate}, matchFilterLen=${rtt.matchFilter?.size ?: 0})"
            )
        }
        return parts.joinToString(" · ")
    }

    @RequiresApi(36)
    private fun mapAvailability(raw: Map<Int, Int>): Map<RangingTech, TechAvailability> {
        return RangingTech.entries.associateWith { tech ->
            when (raw[techToInt(tech)]) {
                RangingCapabilities.ENABLED -> TechAvailability.ENABLED
                RangingCapabilities.NOT_SUPPORTED -> TechAvailability.NOT_SUPPORTED
                RangingCapabilities.DISABLED_USER -> TechAvailability.DISABLED_USER
                RangingCapabilities.DISABLED_REGULATORY -> TechAvailability.DISABLED_REGULATORY
                RangingCapabilities.DISABLED_USER_RESTRICTIONS -> TechAvailability.DISABLED_USER_RESTRICTIONS
                else -> TechAvailability.UNKNOWN
            }
        }
    }

    @RequiresApi(36)
    private fun techToInt(tech: RangingTech): Int = when (tech) {
        RangingTech.UWB -> RangingManager.UWB
        RangingTech.BLE_CS -> RangingManager.BLE_CS
        RangingTech.BLE_RSSI -> RangingManager.BLE_RSSI
        RangingTech.WIFI_NAN_RTT -> RangingManager.WIFI_NAN_RTT
    }

    @RequiresApi(36)
    private fun technologyFromInt(value: Int): RangingTech = when (value) {
        RangingManager.UWB -> RangingTech.UWB
        RangingManager.BLE_CS -> RangingTech.BLE_CS
        RangingManager.BLE_RSSI -> RangingTech.BLE_RSSI
        RangingManager.WIFI_NAN_RTT -> RangingTech.WIFI_NAN_RTT
        else -> RangingTech.UWB
    }

    @RequiresApi(36)
    private fun UwbRangingCapabilities.toInfo() = UwbCapabilityInfo(
        supportedChannels = supportedChannels.toList(),
        supportedConfigIds = supportedConfigIds.toList(),
        supportedPreambleIndexes = supportedPreambleIndexes.toList(),
        supportedSlotDurations = supportedSlotDurations.toList(),
        supportedNotificationConfigurations = supportedNotificationConfigurations.toList(),
        supportedRangingUpdateRates = supportedRangingUpdateRates.toList(),
        minimumRangingIntervalMs = minimumRangingInterval.toMillis(),
        isDistanceSupported = isDistanceMeasurementSupported,
        isAzimuthSupported = isAzimuthalAngleSupported,
        isElevationSupported = isElevationAngleSupported,
        isRangingIntervalReconfigureSupported = isRangingIntervalReconfigurationSupported,
        isBackgroundRangingSupported = isBackgroundRangingSupported
    )

    @RequiresApi(36)
    private fun BleCsRangingCapabilities.toInfo() = CsCapabilityInfo(
        supportedSecurityLevels = supportedSecurityLevels.toSet()
    )

    @RequiresApi(36)
    private fun RttRangingCapabilities.toInfo() = RttCapabilityInfo(
        hasPeriodicRangingHardwareFeature = hasPeriodicRangingHardwareFeature()
    )

    @RequiresApi(36)
    private fun RangingData.toSample(peer: RangingDevice) = RangingDataSample(
        technology = technologyFromInt(rangingTechnology),
        peerUuid = peer.uuid.toString().take(8),
        distanceMeters = distance?.measurement,
        distanceConfidence = distance.toConfidence(),
        azimuthDegrees = azimuth?.measurement,
        azimuthConfidence = azimuth.toConfidence(),
        elevationDegrees = elevation?.measurement,
        elevationConfidence = elevation.toConfidence(),
        rssiDbm = if (hasRssi()) getRssi() else null,
        timestampMillis = timestampMillis
    )

    @RequiresApi(36)
    private fun RangingMeasurement?.toConfidence(): MeasurementConfidence = when (this?.confidence) {
        RangingMeasurement.CONFIDENCE_HIGH -> MeasurementConfidence.HIGH
        RangingMeasurement.CONFIDENCE_MEDIUM -> MeasurementConfidence.MEDIUM
        RangingMeasurement.CONFIDENCE_LOW -> MeasurementConfidence.LOW
        else -> MeasurementConfidence.UNKNOWN
    }

    private fun appendLog(message: String) {
        _sessionState.update { state ->
            state.copy(eventLog = (listOf(message) + state.eventLog).take(30))
        }
    }

    @RequiresApi(36)
    private inner class DemoLoopbackTransportHandle : TransportHandle {
        private var receiveCallback: TransportHandle.ReceiveCallback? = null
        private var callbackExecutor: Executor? = null

        override fun sendData(data: ByteArray) {
            val hex = data.joinToString(" ") { "%02X".format(it) }
            _sessionState.update { s ->
                s.copy(
                    oobTransport = s.oobTransport.copy(
                        sentPackets = s.oobTransport.sentPackets + 1,
                        lastSentHex = hex,
                        lastEvent = "sendData (${data.size} B)"
                    )
                )
            }
        }

        override fun registerReceiveCallback(
            executor: Executor,
            callback: TransportHandle.ReceiveCallback
        ) {
            callbackExecutor = executor
            receiveCallback = callback
            _sessionState.update { s ->
                s.copy(
                    oobTransport = s.oobTransport.copy(
                        isRegistered = true,
                        lastEvent = "registerReceiveCallback"
                    )
                )
            }
        }

        fun simulateLoopbackReceive(data: ByteArray) {
            val cb = receiveCallback ?: return
            val exec = callbackExecutor ?: executor
            exec.execute { cb.onReceiveData(data) }
        }

        override fun close() {
            receiveCallback?.onClose()
            receiveCallback = null
            callbackExecutor = null
        }
    }
}
