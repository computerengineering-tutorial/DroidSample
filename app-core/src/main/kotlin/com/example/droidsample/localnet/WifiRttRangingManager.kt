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
                rssi = scan.level
            )
        }
        return Result.success(responders)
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
                val secConfig = if (enable80211azSecure) buildSecureRangingConfig() else null
                val responders = targets.map {
                    buildResponderConfig(it, enable80211azNtb = enable80211azSecure, secureRangingConfig = secConfig)
                }
                requestBuilder.addResponders(responders)
            } else {
                requestBuilder.addAccessPoints(targets)
            }
        } else {
            requestBuilder.addAccessPoints(targets)
        }
        val request = requestBuilder.build()

        _rttState.value = WifiRttState.Ranging

        return suspendCancellableCoroutine { cont ->
            rtt.startRanging(
                request,
                callbackExecutor,
                object : RangingResultCallback() {
                    override fun onRangingFailure(code: Int) {
                        _rttState.value = WifiRttState.Error(
                            message = "RTT ranging failed with code $code",
                            statusCode = code
                        )
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("RTT ranging failed ($code)")))
                        }
                    }

                    override fun onRangingResults(results: List<RangingResult>) {
                        val mapped = results
                            .filter { it.status == RangingResult.STATUS_SUCCESS }
                            .map { result ->
                                val mac = result.macAddress?.toString().orEmpty()
                                val isAz = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM &&
                                    result.is80211azNtbMeasurement
                                val responderLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    result.unverifiedResponderLocation?.formatSummary()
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
                                    responderLocationSummary = responderLoc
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
}
