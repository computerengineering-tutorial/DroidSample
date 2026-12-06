package com.example.droidsample.localnet

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.MacAddress
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.WifiSsid
import android.net.wifi.rtt.CivicLocationKeys
import android.net.wifi.rtt.PasnConfig
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.ResponderConfig
import android.net.wifi.rtt.ResponderLocation
import android.net.wifi.rtt.SecureRangingConfig
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * Manages Wi-Fi RTT (IEEE 802.11mc) ranging against nearby RTT-capable Access Points.
 */
@RequiresApi(Build.VERSION_CODES.P)
class WifiRttRangingManager(
    context: Context
) : AutoCloseable {

    private val appContext: Context = context.applicationContext
    private val wifiRttManager: WifiRttManager? =
        appContext.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
    private val wifiManager: WifiManager? =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val callbackExecutor: Executor = ContextCompat.getMainExecutor(appContext)
    private var receiverRegistered = false

    private val _isSupported = MutableStateFlow(checkHardwareSupport())
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _rttState = MutableStateFlow<WifiRttState>(
        when {
            !_isSupported.value -> WifiRttState.Unsupported
            wifiRttManager?.isAvailable == true -> WifiRttState.Idle
            else -> WifiRttState.Unavailable
        }
    )
    val rttState: StateFlow<WifiRttState> = _rttState.asStateFlow()

    private val _rttCapableAccessPoints = MutableStateFlow<List<RttAccessPoint>>(emptyList())
    val rttCapableAccessPoints: StateFlow<List<RttAccessPoint>> =
        _rttCapableAccessPoints.asStateFlow()

    private val _measurements = MutableStateFlow<List<RttMeasurement>>(emptyList())
    val measurements: StateFlow<List<RttMeasurement>> = _measurements.asStateFlow()

    private val _configDiagnostics = MutableStateFlow<String?>(null)

    /** Latest [ResponderConfig] and [PasnConfig] inspection summary. */
    val configDiagnostics: StateFlow<String?> = _configDiagnostics.asStateFlow()

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == WifiRttManager.ACTION_WIFI_RTT_STATE_CHANGED) {
                val available = wifiRttManager?.isAvailable == true
                _rttState.value = if (available) WifiRttState.Idle else WifiRttState.Unavailable
            }
        }
    }

    init {
        if (_isSupported.value) {
            ContextCompat.registerReceiver(
                appContext,
                stateReceiver,
                IntentFilter(WifiRttManager.ACTION_WIFI_RTT_STATE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    /**
     * Checks whether the device supports Wi-Fi RTT hardware.
     */
    fun checkHardwareSupport(): Boolean {
        return wifiRttManager != null &&
            appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
    }

    /**
     * Returns true if the runtime permission required for Wi-Fi RTT ranging is granted.
     */
    fun hasRequiredPermission(): Boolean {
        val hasFineLocation = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasFineLocation || ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            hasFineLocation
        }
    }

    /**
     * Scans cached Wi-Fi [ScanResult]s for 802.11mc RTT-capable Access Points
     * and updates [rttCapableAccessPoints].
     */
    @SuppressLint("MissingPermission")
    fun scanRttCapableAccessPoints(): Result<List<ScanResult>> {
        val manager = wifiManager
            ?: return Result.failure(UnsupportedOperationException("WifiManager unavailable"))
        if (!hasRequiredPermission()) {
            return Result.failure(SecurityException("Missing location or nearby Wi-Fi permission"))
        }

        val responders = manager.scanResults
            .filter { it.is80211mcResponder }
            .take(RangingRequest.getMaxPeers())

        _rttCapableAccessPoints.value = responders.map { scan ->
            RttAccessPoint(
                ssid = scan.extractSsid(),
                bssid = scan.BSSID.orEmpty(),
                frequencyMhz = scan.frequency,
                channelWidth = scan.channelWidth,
                rssi = scan.level,
                scanDetails = scan.formatScanDetails()
            )
        }
        return Result.success(responders)
    }

    /**
     * Reads platform Wi-Fi RTT hardware characteristics from [WifiRttManager.getRttCharacteristics]
     * on API 35+ (and secure HE-LTF / frame-protection keys on API 36+).
     */
    fun readRttCharacteristics(): Result<String> {
        val manager = wifiRttManager
            ?: return Result.failure(UnsupportedOperationException("WifiRttManager unavailable"))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return Result.failure(UnsupportedOperationException("getRttCharacteristics requires API 35+"))
        }
        return runCatching {
            val bundle = manager.rttCharacteristics
            val flags = buildList {
                if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_LCI)) add("LCI")
                if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_LCR)) add("LCR")
                if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_NTB_INITIATOR)) add("NTB_Init")
                if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_ONE_SIDED_RTT)) add("OneSided")
                if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_STA_RESPONDER)) add("StaResp")
                if (Build.VERSION.SDK_INT >= 36) {
                    if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_RANGING_FRAME_PROTECTION_SUPPORTED)) {
                        add("FrameProt")
                    }
                    if (bundle.getBoolean(WifiRttManager.CHARACTERISTICS_KEY_BOOLEAN_SECURE_HE_LTF_SUPPORTED)) {
                        add("SecureHeLtf")
                    }
                    val maxVer = bundle.getInt(
                        WifiRttManager.CHARACTERISTICS_KEY_INT_MAX_SUPPORTED_SECURE_HE_LTF_PROTO_VERSION,
                        0
                    )
                    add("HeLtfMaxVer=$maxVer")
                }
            }
            val summary = "RTT Characteristics: ${flags.ifEmpty { listOf("none") }.joinToString(", ")}"
            _configDiagnostics.value = summary
            summary
        }
    }

    /**
     * Builds a diagnostic [RangingResult] via [RangingResult.Builder] (API 35+) to verify
     * 802.11mc and 802.11az NTB LTF/spatial-stream builder parameters.
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun buildDiagnosticRangingResult(bssid: String, distanceMm: Int = 1500): Result<RttMeasurement> {
        return runCatching {
            val mac = MacAddress.fromString(bssid)
            val result = RangingResult.Builder(
                RangingResult.STATUS_SUCCESS,
                mac,
                System.currentTimeMillis(),
                distanceMm
            )
                .set80211mcMeasurement(false)
                .set80211azNtbMeasurement(true)
                .set80211azInitiatorTxLtfRepetitionsCount(2)
                .set80211azResponderTxLtfRepetitionsCount(2)
                .set80211azNumberOfTxSpatialStreams(2)
                .set80211azNumberOfRxSpatialStreams(2)
                .build()
            RttMeasurement(
                bssid = result.macAddress?.toString().orEmpty(),
                ssid = null,
                distanceMm = result.distanceMm,
                stdDevMm = result.distanceStdDevMm,
                rssi = result.rssi,
                numAttemptedMeasurements = result.numAttemptedMeasurements,
                numSuccessfulMeasurements = result.numSuccessfulMeasurements,
                timestampMillis = result.rangingTimestampMillis,
                is80211mcMeasurement = result.is80211mcMeasurement(),
                is80211azNtb = result.is80211azNtbMeasurement(),
                initiatorTxLtfRepetitions = result.get80211azInitiatorTxLtfRepetitionsCount(),
                responderTxLtfRepetitions = result.get80211azResponderTxLtfRepetitionsCount(),
                txSpatialStreams = result.get80211azNumberOfTxSpatialStreams(),
                rxSpatialStreams = result.get80211azNumberOfRxSpatialStreams()
            )
        }
    }

    /**
     * Returns the default RTT burst size from [RangingRequest.getDefaultRttBurstSize] on API 31+,
     * or `8` on older platforms.
     */
    fun getDefaultBurstSize(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RangingRequest.getDefaultRttBurstSize()
        } else {
            8
        }
    }

    /**
     * Builds a [PasnConfig] for Pre-Association Security Negotiation (PASN) on API 36+.
     */
    @RequiresApi(36)
    fun buildPasnConfig(
        ssid: String? = null,
        password: String? = null,
        baseAkms: Int = PasnConfig.AKM_PASN,
        ciphers: Int = PasnConfig.CIPHER_CCMP_128
    ): PasnConfig {
        return PasnConfig.Builder(baseAkms, ciphers).apply {
            if (!ssid.isNullOrBlank()) {
                setWifiSsid(WifiSsid.fromBytes(ssid.encodeToByteArray()))
            }
            if (!password.isNullOrEmpty()) {
                setPassword(password)
            }
        }.build()
    }

    /**
     * Inspects a [PasnConfig] and returns a summary of AKMs, ciphers, SSID, password presence,
     * and comeback cookie (API 36+).
     */
    @RequiresApi(36)
    fun inspectPasnConfig(config: PasnConfig): String {
        val ssidText = config.wifiSsid?.let { String(it.bytes) } ?: "none"
        val hasPwd = !config.password.isNullOrEmpty()
        val cookieLen = config.pasnComebackCookie?.size ?: 0
        return "PasnConfig(akms=0x${config.baseAkms.toString(16)}, ciphers=0x${config.ciphers.toString(16)}, " +
            "ssid=$ssidText, hasPwd=$hasPwd, cookie=${cookieLen}B)"
    }

    /**
     * Inspects a [ResponderConfig] and returns a summary of MAC, type, channel, preamble,
     * 802.11mc/az support, and secure ranging config.
     */
    fun inspectResponderConfig(config: ResponderConfig): String {
        val azPart = if (Build.VERSION.SDK_INT >= 36) {
            val secInfo = config.secureRangingConfig?.let { sec ->
                val pasn = sec.getPasnConfig()
                "sec(rfp=${sec.isRangingFrameProtectionEnabled()}, heltf=${sec.isSecureHeLtfEnabled()}, pasnAkms=${pasn.akms})"
            } ?: "sec=null"
            ", 11az=${config.is80211azNtbSupported()}, $secInfo"
        } else {
            ""
        }
        return "Responder(mac=${config.macAddress}, type=${config.responderType}, " +
            "freq=${config.frequencyMhz}MHz, bw=${config.channelWidth}, " +
            "cf0=${config.centerFreq0Mhz}, cf1=${config.centerFreq1Mhz}, " +
            "preamble=${config.preamble}, 11mc=${config.is80211mcSupported()}$azPart)"
    }

    /**
     * Builds a [SecureRangingConfig] wrapping a [PasnConfig] for 802.11az secure ranging on API 36+.
     */
    @RequiresApi(36)
    fun buildSecureRangingConfig(
        pasnConfig: PasnConfig = buildPasnConfig(),
        enableFrameProtection: Boolean = true,
        enableSecureHeLtf: Boolean = true
    ): SecureRangingConfig {
        return SecureRangingConfig.Builder(pasnConfig)
            .setRangingFrameProtectionEnabled(enableFrameProtection)
            .setSecureHeLtfEnabled(enableSecureHeLtf)
            .build()
    }

    /**
     * Builds a [ResponderConfig] from a [ScanResult] using [ResponderConfig.Builder] (API 31+),
     * optionally attaching 802.11az NTB and [SecureRangingConfig] (API 36+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun buildResponderConfig(
        scanResult: ScanResult,
        enable80211azNtb: Boolean = false,
        secureRangingConfig: SecureRangingConfig? = null
    ): ResponderConfig {
        val mac = MacAddress.fromString(scanResult.BSSID)
        return ResponderConfig.Builder()
            .setMacAddress(mac)
            .setResponderType(ResponderConfig.RESPONDER_AP)
            .setFrequencyMhz(scanResult.frequency)
            .setChannelWidth(scanResult.channelWidth)
            .set80211mcSupported(scanResult.is80211mcResponder)
            .apply {
                if (Build.VERSION.SDK_INT >= 36) {
                    set80211azNtbSupported(enable80211azNtb)
                    if (secureRangingConfig != null) {
                        setSecureRangingConfig(secureRangingConfig)
                    }
                }
            }
            .build()
    }

    /**
     * Builds and inspects a [RangingRequest] exercising single-AP, responder, non-802.11mc (API 33+),
     * and Wi-Fi Aware peer MAC (API 28+) builder paths without transmitting a live frame.
     */
    @SuppressLint("MissingPermission")
    fun buildCustomRangingRequestDiagnostics(
        peerMacAddress: String = "02:00:00:00:00:02"
    ): Result<String> {
        return runCatching {
            val scanTargets = scanRttCapableAccessPoints().getOrDefault(emptyList())
            val builder = RangingRequest.Builder()
            val addedParts = mutableListOf<String>()
            scanTargets.firstOrNull()?.let { firstAp ->
                builder.addAccessPoint(firstAp)
                addedParts += "11mcAP=${firstAp.BSSID}"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    builder.addResponder(ResponderConfig.fromScanResult(firstAp))
                    addedParts += "responder=1"
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && scanTargets.isNotEmpty()) {
                builder.addNon80211mcCapableAccessPoint(scanTargets.first())
                builder.addNon80211mcCapableAccessPoints(scanTargets.take(2))
                addedParts += "non11mc=${scanTargets.take(2).size}"
            }
            val peerMac = MacAddress.fromString(peerMacAddress)
            builder.addWifiAwarePeer(peerMac)
            addedParts += "awarePeer=$peerMac"

            val request = builder.build()
            val burst = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) request.getRttBurstSize() else getDefaultBurstSize()
            val secMode = if (Build.VERSION.SDK_INT >= 36) request.getSecurityMode() else 0
            val summary = "Custom RangingRequest(${addedParts.joinToString(", ")}, burst=$burst, secMode=$secMode)"
            _configDiagnostics.value = summary
            summary
        }
    }

    /**
     * Performs a Wi-Fi RTT ranging request against [accessPoints] (or scans for RTT-capable APs
     * when [accessPoints] is null) with optional [burstSize] (API 31+), [securityMode] (API 36+),
     * and [enable80211azSecure] (API 36+), emitting [List<RttMeasurement>].
     */
    @SuppressLint("MissingPermission")
    suspend fun startRanging(
        accessPoints: List<ScanResult>? = null,
        burstSize: Int? = null,
        securityMode: WifiRttSecurityMode = WifiRttSecurityMode.OPEN,
        enable80211azSecure: Boolean = false
    ): Result<List<RttMeasurement>> {
        val rtt = wifiRttManager
        if (!_isSupported.value || rtt == null) {
            _rttState.value = WifiRttState.Unsupported
            return Result.failure(UnsupportedOperationException("Wi-Fi RTT is not supported"))
        }
        if (!rtt.isAvailable) {
            _rttState.value = WifiRttState.Unavailable
            return Result.failure(IllegalStateException("Wi-Fi RTT is currently unavailable"))
        }
        if (!hasRequiredPermission()) {
            val err = SecurityException("Missing Wi-Fi RTT permission")
            _rttState.value = WifiRttState.Error(err.message ?: "Missing permission")
            return Result.failure(err)
        }

        val targets = (accessPoints ?: scanRttCapableAccessPoints().getOrElse {
            _rttState.value = WifiRttState.Error(it.message ?: "Failed to read scan results")
            return Result.failure(it)
        }).filter { it.is80211mcResponder }.take(RangingRequest.getMaxPeers())

        if (targets.isEmpty()) {
            _measurements.value = emptyList()
            _rttState.value = WifiRttState.Results(emptyList())
            return Result.success(emptyList())
        }

        val ssidByBssid = targets.associate {
            (it.BSSID ?: "").lowercase() to it.extractSsid()
        }

        val requestBuilder = RangingRequest.Builder()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val resolvedBurst = (burstSize ?: getDefaultBurstSize())
                .coerceIn(RangingRequest.getMinRttBurstSize(), RangingRequest.getMaxRttBurstSize())
            requestBuilder.setRttBurstSize(resolvedBurst)
            if (Build.VERSION.SDK_INT >= 36) {
                requestBuilder.setSecurityMode(securityMode.toPlatformMode())
                val pasnConfig = buildPasnConfig()
                val secConfig = if (enable80211azSecure) buildSecureRangingConfig(pasnConfig) else null
                val responders = targets.map {
                    buildResponderConfig(it, enable80211azNtb = enable80211azSecure, secureRangingConfig = secConfig)
                }
                val respDiag = responders.firstOrNull()?.let { inspectResponderConfig(it) }
                _configDiagnostics.value = listOfNotNull(inspectPasnConfig(pasnConfig), respDiag)
                    .joinToString(" | ")
                requestBuilder.addResponders(responders)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    targets.firstOrNull()?.let { scan ->
                        _configDiagnostics.value = inspectResponderConfig(ResponderConfig.fromScanResult(scan))
                    }
                }
                requestBuilder.addAccessPoints(targets)
            }
        } else {
            requestBuilder.addAccessPoints(targets)
        }
        val request = requestBuilder.build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val secStr = if (Build.VERSION.SDK_INT >= 36) ", secMode=${request.getSecurityMode()}" else ""
            val reqInfo = "RangingRequest(burst=${request.getRttBurstSize()}$secStr)"
            _configDiagnostics.value = listOfNotNull(_configDiagnostics.value, reqInfo).joinToString(" | ")
        }

        _rttState.value = WifiRttState.Ranging

        return suspendCancellableCoroutine { cont ->
            rtt.startRanging(
                request,
                callbackExecutor,
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {
                        val codeLabel = when (code) {
                            RangingResultCallback.STATUS_CODE_FAIL -> "FAIL"
                            RangingResultCallback.STATUS_CODE_FAIL_RTT_NOT_AVAILABLE -> "RTT_NOT_AVAILABLE"
                            else -> "CODE_$code"
                        }
                        _rttState.value = WifiRttState.Error(
                            message = "RTT ranging failed: $codeLabel ($code)",
                            statusCode = code
                        )
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("RTT ranging failed ($codeLabel)")))
                        }
                    }

                    override fun onRangingResults(results: List<RangingResult>) {
                        val failedStatuses = results
                            .filter { it.status != RangingResult.STATUS_SUCCESS }
                            .map { failed ->
                                when (failed.status) {
                                    RangingResult.STATUS_FAIL -> "FAIL"
                                    RangingResult.STATUS_RESPONDER_DOES_NOT_SUPPORT_IEEE80211MC -> "NO_80211MC"
                                    RangingResult.UNSPECIFIED -> "UNSPECIFIED"
                                    else -> "STATUS_${failed.status}"
                                }
                            }
                        if (failedStatuses.isNotEmpty() && results.none { it.status == RangingResult.STATUS_SUCCESS }) {
                            _configDiagnostics.value = "RTT failures: ${failedStatuses.joinToString(", ")}"
                        }
                        val mapped = results
                            .filter { it.status == RangingResult.STATUS_SUCCESS }
                            .map { result ->
                                val mac = result.macAddress?.toString()
                                    ?: result.peerHandle?.let { "peer#${it.hashCode()}" }.orEmpty()
                                val isMc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                    result.is80211mcMeasurement()
                                } else {
                                    true
                                }
                                val isAz = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                                    result.is80211azNtbMeasurement()
                                val responderLocObj = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    result.unverifiedResponderLocation
                                } else {
                                    null
                                }
                                val responderLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    responderLocObj?.formatSummary()
                                } else {
                                    null
                                }
                                val responderLocDetail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    responderLocObj?.formatDetailedSummary()
                                } else {
                                    null
                                }
                                val lciHex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    result.lci?.takeIf { it.isNotEmpty() }?.joinToString("") { "%02x".format(it) }
                                } else {
                                    null
                                }
                                val lcrHex = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    result.lcr?.takeIf { it.isNotEmpty() }?.joinToString("") { "%02x".format(it) }
                                } else {
                                    null
                                }
                                RttMeasurement(
                                    bssid = mac,
                                    ssid = ssidByBssid[mac.lowercase()],
                                    distanceMm = result.distanceMm,
                                    stdDevMm = result.distanceStdDevMm,
                                    rssi = result.rssi,
                                    numAttemptedMeasurements = result.numAttemptedMeasurements,
                                    numSuccessfulMeasurements = result.numSuccessfulMeasurements,
                                    timestampMillis = result.rangingTimestampMillis,
                                    is80211mcMeasurement = isMc,
                                    is80211azNtb = isAz,
                                    initiatorTxLtfRepetitions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.get80211azInitiatorTxLtfRepetitionsCount()
                                    } else {
                                        null
                                    },
                                    responderTxLtfRepetitions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.get80211azResponderTxLtfRepetitionsCount()
                                    } else {
                                        null
                                    },
                                    txSpatialStreams = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.get80211azNumberOfTxSpatialStreams()
                                    } else {
                                        null
                                    },
                                    rxSpatialStreams = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.get80211azNumberOfRxSpatialStreams()
                                    } else {
                                        null
                                    },
                                    measurementBandwidth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.measurementBandwidth
                                    } else {
                                        null
                                    },
                                    measurementFrequencyMhz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.measurementChannelFrequencyMHz
                                    } else {
                                        null
                                    },
                                    minTimeBetweenNtbMicros = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.minTimeBetweenNtbMeasurementsMicros
                                    } else {
                                        null
                                    },
                                    maxTimeBetweenNtbMicros = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                                        result.maxTimeBetweenNtbMeasurementsMicros
                                    } else {
                                        null
                                    },
                                    pasnComebackAfterMillis = if (Build.VERSION.SDK_INT >= 36) {
                                        result.pasnComebackAfterMillis
                                    } else {
                                        null
                                    },
                                    hasPasnComebackCookie = if (Build.VERSION.SDK_INT >= 36) {
                                        result.pasnComebackCookie?.isNotEmpty() == true
                                    } else {
                                        false
                                    },
                                    secureHeLtfProtocolVersion = if (Build.VERSION.SDK_INT >= 36) {
                                        result.secureHeLtfProtocolVersion
                                    } else {
                                        null
                                    },
                                    lciHex = lciHex,
                                    lcrHex = lcrHex,
                                    isRangingAuthenticated = if (Build.VERSION.SDK_INT >= 36) {
                                        result.isRangingAuthenticated
                                    } else {
                                        false
                                    },
                                    isRangingFrameProtected = if (Build.VERSION.SDK_INT >= 36) {
                                        result.isRangingFrameProtected
                                    } else {
                                        false
                                    },
                                    isSecureHeLtfEnabled = if (Build.VERSION.SDK_INT >= 36) {
                                        result.isSecureHeLtfEnabled
                                    } else {
                                        false
                                    },
                                    responderLocationSummary = responderLoc,
                                    responderLocationDetail = responderLocDetail
                                )
                            }
                        _measurements.value = mapped
                        _rttState.value = WifiRttState.Results(mapped)
                        if (cont.isActive) {
                            cont.resume(Result.success(mapped))
                        }
                    }
                }
            )
        }
    }

    override fun close() {
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(stateReceiver) }
            receiverRegistered = false
        }
    }

    private fun ScanResult.extractSsid(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wifiSsid?.toString().orEmpty()
        } else {
            @Suppress("DEPRECATION")
            SSID.orEmpty()
        }
    }

    private fun ScanResult.formatScanDetails(): String {
        val widthLabel = when (channelWidth) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> "20MHz"
            ScanResult.CHANNEL_WIDTH_40MHZ -> "40MHz"
            ScanResult.CHANNEL_WIDTH_80MHZ -> "80MHz"
            ScanResult.CHANNEL_WIDTH_160MHZ -> "160MHz"
            ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> "80+80MHz"
            ScanResult.CHANNEL_WIDTH_320MHZ -> "320MHz"
            else -> "width($channelWidth)"
        }
        val parts = mutableListOf(widthLabel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val stdLabel = when (getWifiStandard()) {
                ScanResult.WIFI_STANDARD_LEGACY -> "Legacy"
                ScanResult.WIFI_STANDARD_11N -> "11n"
                ScanResult.WIFI_STANDARD_11AC -> "11ac"
                ScanResult.WIFI_STANDARD_11AX -> "11ax"
                ScanResult.WIFI_STANDARD_11AD -> "11ad"
                ScanResult.WIFI_STANDARD_11BE -> "11be"
                ScanResult.WIFI_STANDARD_UNKNOWN -> "UnknownStd"
                else -> "Std(${getWifiStandard()})"
            }
            parts += stdLabel
            parts += "IEs=${getInformationElements().size}"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val ch = ScanResult.convertFrequencyMhzToChannelIfSupported(frequency)
            val roundTripFreq = if (ch > 0) {
                ScanResult.convertChannelToFrequencyMhzIfSupported(ch, ScanResult.WIFI_BAND_60_GHZ)
            } else {
                ScanResult.UNSPECIFIED
            }
            parts += "ch=$ch(60G=${roundTripFreq})"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val secTypes = getSecurityTypes()
            if (secTypes.isNotEmpty()) {
                parts += "sec=${secTypes.joinToString("/")}"
            }
            val mloLinks = getAffiliatedMloLinks()
            val mldMac = getApMldMacAddress()
            val linkId = getApMloLinkId()
            if (mloLinks.isNotEmpty() || mldMac != null) {
                parts += "MLO(link=$linkId, links=${mloLinks.size}, mld=${mldMac ?: "none"})"
            }
            if (isTwtResponder) parts += "TWT"
        }
        if (isPasspointNetwork) parts += "Passpoint"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM && is80211azNtbResponder) {
            parts += "802.11az"
        }
        if (Build.VERSION.SDK_INT >= 36) {
            if (isRangingFrameProtectionRequired) parts += "RFP"
            if (isSecureHeLtfSupported) parts += "SecureHE-LTF"
        }
        return parts.joinToString(" • ")
    }

    @RequiresApi(36)
    private fun WifiRttSecurityMode.toPlatformMode(): Int = when (this) {
        WifiRttSecurityMode.OPEN -> RangingRequest.SECURITY_MODE_OPEN
        WifiRttSecurityMode.OPPORTUNISTIC -> RangingRequest.SECURITY_MODE_OPPORTUNISTIC
        WifiRttSecurityMode.SECURE_AUTH -> RangingRequest.SECURITY_MODE_SECURE_AUTH
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun ResponderLocation.formatSummary(): String {
        val parts = mutableListOf<String>()
        if (isLciSubelementValid) {
            parts += "${"%.5f".format(latitude)}, ${"%.5f".format(longitude)}"
        }
        val civic = toCivicLocationSparseArray()
        if (civic != null) {
            val building = civic.get(CivicLocationKeys.BUILDING)
            val floor = civic.get(CivicLocationKeys.FLOOR)
            val city = civic.get(CivicLocationKeys.CITY)
            listOfNotNull(building, floor?.let { "Floor $it" }, city)
                .takeIf { it.isNotEmpty() }
                ?.let { parts += it.joinToString(", ") }
        }
        return parts.joinToString(" • ").ifBlank { "LCI/LCR present" }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun ResponderLocation.formatDetailedSummary(): String {
        val parts = mutableListOf<String>()
        if (isLciSubelementValid) {
            val lciVer = when (getLciVersion()) {
                ResponderLocation.LCI_VERSION_1 -> "v1"
                else -> "v${getLciVersion()}"
            }
            val datumLabel = when (getDatum()) {
                ResponderLocation.DATUM_WGS84 -> "WGS84"
                ResponderLocation.DATUM_NAD83_NAV88 -> "NAD83_NAV88"
                ResponderLocation.DATUM_NAD83_MLLW -> "NAD83_MLLW"
                ResponderLocation.DATUM_UNDEFINED -> "UNDEFINED"
                else -> "DATUM_${getDatum()}"
            }
            val moveLabel = when (getExpectedToMove()) {
                ResponderLocation.LOCATION_FIXED -> "FIXED"
                ResponderLocation.LOCATION_VARIABLE -> "VARIABLE"
                ResponderLocation.LOCATION_MOVEMENT_UNKNOWN -> "UNKNOWN"
                ResponderLocation.LOCATION_RESERVED -> "RESERVED"
                else -> "MOVE_${getExpectedToMove()}"
            }
            val altLabel = when (getAltitudeType()) {
                ResponderLocation.ALTITUDE_METERS -> "m"
                ResponderLocation.ALTITUDE_FLOORS -> "floors"
                ResponderLocation.ALTITUDE_UNDEFINED -> "undef"
                else -> "type_${getAltitudeType()}"
            }
            parts += "LCI$lciVer datum=$datumLabel move=$moveLabel " +
                "lat=${"%.5f".format(latitude)}±${"%.1f".format(latitudeUncertainty)}m " +
                "lon=${"%.5f".format(longitude)}±${"%.1f".format(longitudeUncertainty)}m " +
                "alt=${"%.1f".format(altitude)}±${"%.1f".format(altitudeUncertainty)}m($altLabel)"
        }
        if (isZaxisSubelementValid) {
            parts += "Z(floor=${getFloorNumber()}, h=${"%.2f".format(heightAboveFloorMeters)}±${"%.2f".format(heightAboveFloorUncertaintyMeters)}m)"
        }
        val civic = toCivicLocationSparseArray()
        if (civic != null) {
            val civicKeys = listOf(
                CivicLocationKeys.LANGUAGE,
                CivicLocationKeys.SCRIPT,
                CivicLocationKeys.COUNTRY,
                CivicLocationKeys.STATE,
                CivicLocationKeys.COUNTY,
                CivicLocationKeys.CITY,
                CivicLocationKeys.BOROUGH,
                CivicLocationKeys.NEIGHBORHOOD,
                CivicLocationKeys.GROUP_OF_STREETS,
                CivicLocationKeys.PRD,
                CivicLocationKeys.STREET_NAME_PRE_MODIFIER,
                CivicLocationKeys.PRIMARY_ROAD_NAME,
                CivicLocationKeys.ROAD_SECTION,
                CivicLocationKeys.BRANCH_ROAD_NAME,
                CivicLocationKeys.SUBBRANCH_ROAD_NAME,
                CivicLocationKeys.STS,
                CivicLocationKeys.STREET_NAME_POST_MODIFIER,
                CivicLocationKeys.POD,
                CivicLocationKeys.HOUSE_NUMBER,
                CivicLocationKeys.HNO,
                CivicLocationKeys.HNS,
                CivicLocationKeys.LMK,
                CivicLocationKeys.LOC,
                CivicLocationKeys.NAM,
                CivicLocationKeys.BUILDING,
                CivicLocationKeys.FLOOR,
                CivicLocationKeys.APT,
                CivicLocationKeys.ROOM,
                CivicLocationKeys.DESK,
                CivicLocationKeys.TYPE_OF_PLACE,
                CivicLocationKeys.POSTAL_CODE,
                CivicLocationKeys.PCN,
                CivicLocationKeys.PO_BOX,
                CivicLocationKeys.ADDITIONAL_CODE
            )
            val civicVals = civicKeys.mapNotNull { civic.get(it) }
            if (civicVals.isNotEmpty()) {
                parts += "Civic(${civicVals.joinToString(", ")})"
            }
        }
        toCivicLocationAddress()?.let { addr ->
            addr.getAddressLine(0)?.let { parts += "Addr($it)" }
        }
        toLocation().let { loc ->
            parts += "Loc(${"%.5f".format(loc.latitude)},${"%.5f".format(loc.longitude)})"
        }
        if (colocatedBssids.isNotEmpty()) {
            parts += "Colocated=${colocatedBssids.size}"
        }
        mapImageUri?.let { uri ->
            parts += "Map=${mapImageMimeType ?: "img"}:$uri"
        }
        parts += "RegAgree=${getRegisteredLocationAgreementIndication()}"
        return parts.joinToString(" • ")
    }
}
