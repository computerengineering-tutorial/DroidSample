package com.example.droidsample.localnet

/**
 * Status of a Wi-Fi Direct (P2P) peer device.
 */
enum class WifiP2pDeviceStatus {
    CONNECTED,
    INVITED,
    FAILED,
    AVAILABLE,
    UNAVAILABLE,
    UNKNOWN
}

/**
 * Immutable representation of a discovered Wi-Fi Direct peer.
 */
data class WifiP2pPeer(
    val deviceName: String,
    val deviceAddress: String,
    val primaryDeviceType: String? = null,
    val isGroupOwner: Boolean = false,
    val status: WifiP2pDeviceStatus = WifiP2pDeviceStatus.UNKNOWN
)

/**
 * Immutable state of a Wi-Fi Direct group.
 */
data class WifiP2pGroupState(
    val isGroupFormed: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerAddress: String? = null,
    val networkName: String? = null,
    val passphrase: String? = null,
    val clients: List<WifiP2pPeer> = emptyList()
)

/**
 * Connection lifecycle state for Wi-Fi Direct (P2P).
 */
sealed interface WifiP2pConnectionState {
    data object Unavailable : WifiP2pConnectionState
    data object Idle : WifiP2pConnectionState
    data object Discovering : WifiP2pConnectionState
    data class Connecting(val deviceAddress: String) : WifiP2pConnectionState
    data class Connected(val group: WifiP2pGroupState) : WifiP2pConnectionState
    data class Error(val message: String, val reasonCode: Int? = null) : WifiP2pConnectionState
}

/**
 * Message exchanged over a Wi-Fi Direct TCP socket (text or file metadata).
 */
data class WifiP2pMessage(
    val senderAddress: String,
    val content: String,
    val isFile: Boolean = false,
    val fileName: String? = null,
    val byteCount: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val isIncoming: Boolean = true
)

/**
 * Session lifecycle state for Wi-Fi Aware (NAN).
 */
sealed interface WifiAwareSessionState {
    data object Unavailable : WifiAwareSessionState
    data object Idle : WifiAwareSessionState
    data object Attaching : WifiAwareSessionState
    data object Attached : WifiAwareSessionState
    data class Error(val message: String, val code: Int? = null) : WifiAwareSessionState
}

/**
 * Immutable representation of a service discovered over Wi-Fi Aware (NAN).
 */
data class WifiAwareDiscoveredService(
    val serviceName: String,
    val peerId: Int,
    val serviceSpecificInfo: ByteArray? = null,
    val matchFilter: List<ByteArray> = emptyList(),
    val distanceMm: Int? = null
) {
    val serviceSpecificInfoText: String?
        get() = serviceSpecificInfo?.decodeToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WifiAwareDiscoveredService) return false
        if (serviceName != other.serviceName) return false
        if (peerId != other.peerId) return false
        if (!serviceSpecificInfo.contentEqualsNullable(other.serviceSpecificInfo)) return false
        if (matchFilter.size != other.matchFilter.size) return false
        for (i in matchFilter.indices) {
            if (!matchFilter[i].contentEquals(other.matchFilter[i])) return false
        }
        if (distanceMm != other.distanceMm) return false
        return true
    }

    override fun hashCode(): Int {
        var result = serviceName.hashCode()
        result = 31 * result + peerId
        result = 31 * result + (serviceSpecificInfo?.contentHashCode() ?: 0)
        result = 31 * result + matchFilter.fold(0) { acc, bytes -> 31 * acc + bytes.contentHashCode() }
        result = 31 * result + (distanceMm ?: 0)
        return result
    }
}

/**
 * Message received or sent over Wi-Fi Aware L2 messaging.
 */
data class WifiAwareMessage(
    val peerId: Int,
    val payload: ByteArray,
    val timestampMs: Long = System.currentTimeMillis(),
    val isIncoming: Boolean = true
) {
    val payloadText: String
        get() = payload.decodeToString()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WifiAwareMessage) return false
        return peerId == other.peerId &&
            payload.contentEquals(other.payload) &&
            timestampMs == other.timestampMs &&
            isIncoming == other.isIncoming
    }

    override fun hashCode(): Int {
        var result = peerId
        result = 31 * result + payload.contentHashCode()
        result = 31 * result + timestampMs.hashCode()
        result = 31 * result + isIncoming.hashCode()
        return result
    }
}

/**
 * Summary of an 802.11mc RTT-capable Wi-Fi Access Point found in scan results.
 */
data class RttAccessPoint(
    val ssid: String,
    val bssid: String,
    val frequencyMhz: Int,
    val channelWidth: Int,
    val rssi: Int
)

/**
 * Immutable Wi-Fi RTT (802.11mc) ranging measurement for a single responder.
 */
data class RttMeasurement(
    val bssid: String,
    val ssid: String?,
    val distanceMm: Int,
    val stdDevMm: Int,
    val rssi: Int,
    val numAttemptedMeasurements: Int,
    val numSuccessfulMeasurements: Int,
    val timestampMillis: Long
)

/**
 * Lifecycle and result state for Wi-Fi RTT ranging.
 */
sealed interface WifiRttState {
    data object Unsupported : WifiRttState
    data object Unavailable : WifiRttState
    data object Idle : WifiRttState
    data object Ranging : WifiRttState
    data class Results(val measurements: List<RttMeasurement>) : WifiRttState
    data class Error(val message: String, val statusCode: Int? = null) : WifiRttState
}

/**
 * Immutable representation of a Network Service Discovery (NSD / mDNS) service.
 */
data class NsdServiceRecord(
    val name: String,
    val type: String,
    val host: String? = null,
    val port: Int = 0,
    val txtAttributes: Map<String, String> = emptyMap(),
    val isResolved: Boolean = false
)

/**
 * Lifecycle state for NSD registration and discovery.
 */
sealed interface NsdDiscoveryState {
    data object Idle : NsdDiscoveryState
    data class Discovering(val serviceType: String) : NsdDiscoveryState
    data class Registered(val serviceName: String, val serviceType: String, val port: Int) : NsdDiscoveryState
    data class Error(val message: String, val errorCode: Int? = null) : NsdDiscoveryState
}

/**
 * Immutable UWB hardware capabilities reported by the active session scope.
 */
data class UwbCapabilities(
    val isSupported: Boolean,
    val supportsDistance: Boolean = false,
    val supportsAzimuth: Boolean = false,
    val supportsElevation: Boolean = false,
    val minRangingIntervalMs: Int? = null
)

/**
 * Immutable UWB ranging measurement containing distance, azimuth, and elevation.
 */
data class UwbRangingMeasurement(
    val peerAddress: String,
    val distanceMeters: Float?,
    val azimuthDegrees: Float?,
    val elevationDegrees: Float?,
    val elapsedRealtimeNanos: Long
)

/**
 * Lifecycle and measurement events emitted during UWB ranging.
 */
sealed interface UwbRangingResult {
    data object Unsupported : UwbRangingResult
    data object Idle : UwbRangingResult
    data object Initializing : UwbRangingResult
    data class Active(val measurement: UwbRangingMeasurement) : UwbRangingResult
    data class PeerDisconnected(val peerAddress: String, val reason: Int) : UwbRangingResult
    data class Error(val message: String) : UwbRangingResult
}

/** Null-safe equality check comparing two nullable [ByteArray] instances by reference or content. */
private fun ByteArray?.contentEqualsNullable(other: ByteArray?): Boolean {
    if (this === other) return true
    if (this == null || other == null) return false
    return this.contentEquals(other)
}
