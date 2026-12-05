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
 *
 * @property deviceName Human-readable peer device name.
 * @property deviceAddress MAC address of the peer device.
 * @property primaryDeviceType Primary WPS device type string, if advertised.
 * @property secondaryDeviceType Secondary WPS device type string, if advertised.
 * @property isGroupOwner Whether the peer is currently acting as Group Owner.
 * @property status Current connection/discovery status of the peer.
 * @property wpsSummary Summary of WPS capabilities and service discovery support.
 * @property bootstrappingSummary Summary of supported Wi-Fi Direct R2 pairing bootstrapping methods (API 36+).
 * @property ipAddress Resolved IP address of the peer, if available (API 36+).
 * @property wfdSummary Summary of the peer's Wi-Fi Display (WFD) capabilities, if present.
 */
data class WifiP2pPeer(
    val deviceName: String,
    val deviceAddress: String,
    val primaryDeviceType: String? = null,
    val secondaryDeviceType: String? = null,
    val isGroupOwner: Boolean = false,
    val status: WifiP2pDeviceStatus = WifiP2pDeviceStatus.UNKNOWN,
    val wpsSummary: String? = null,
    val bootstrappingSummary: String? = null,
    val ipAddress: String? = null,
    val wfdSummary: String? = null
)

/**
 * Immutable state of a Wi-Fi Direct group.
 *
 * @property isGroupFormed Whether a P2P group is currently formed.
 * @property isGroupOwner Whether the local device is the Group Owner.
 * @property groupOwnerAddress IP address of the Group Owner, if resolved.
 * @property networkName SSID/network name of the P2P group.
 * @property passphrase WPA2/WPA3 passphrase of the P2P group (Group Owner only).
 * @property clients Connected peer devices in the group.
 * @property frequencyMhz Operating frequency of the group in MHz (API 29+).
 * @property groupOwnerBssid BSSID MAC address of the Group Owner (API 36+).
 * @property securityType Security type constant from `WifiP2pGroup` (API 35+).
 */
data class WifiP2pGroupState(
    val isGroupFormed: Boolean = false,
    val isGroupOwner: Boolean = false,
    val groupOwnerAddress: String? = null,
    val networkName: String? = null,
    val passphrase: String? = null,
    val clients: List<WifiP2pPeer> = emptyList(),
    val frequencyMhz: Int? = null,
    val groupOwnerBssid: String? = null,
    val securityType: Int? = null
)

/**
 * Operating band options for `WifiP2pConfig.Builder.setGroupOperatingBand` (API 29+).
 */
enum class WifiP2pOperatingBand {
    /** Automatic band selection. */
    AUTO,

    /** 2.4 GHz band. */
    BAND_2GHZ,

    /** 5 GHz band. */
    BAND_5GHZ,

    /** 6 GHz band. */
    BAND_6GHZ
}

/**
 * Group client IP provisioning modes for `WifiP2pConfig.Builder.setGroupClientIpProvisioningMode` (API 33+).
 */
enum class WifiP2pIpProvisioningMode {
    /** Standard IPv4 DHCP provisioning. */
    IPV4_DHCP,

    /** IPv6 link-local provisioning. */
    IPV6_LINK_LOCAL
}

/**
 * Summary of Wi-Fi Display (WFD / Miracast) capabilities and R2 device info.
 *
 * @property isEnabled Whether WFD is enabled.
 * @property deviceInfo Raw WFD device info bitmask.
 * @property r2DeviceInfo Raw WFD R2 device info bitmask (API 34+).
 * @property deviceType WFD device type constant.
 * @property r2DeviceType WFD R2 device type constant (API 34+).
 * @property isR2Supported Whether WFD R2 is supported (API 34+).
 * @property controlPort RTSP control port.
 * @property maxThroughput Maximum throughput in Mbps.
 * @property isSessionAvailable Whether a WFD session is currently available.
 * @property isContentProtectionSupported Whether HDCP content protection is supported.
 * @property isCoupledSinkSupportedAtSink Whether coupled sink operation is supported at the sink.
 * @property isCoupledSinkSupportedAtSource Whether coupled sink operation is supported at the source.
 * @property decodedCapabilities Human-readable breakdown of [deviceInfo] bitmask flags.
 */
data class WifiP2pWfdSummary(
    val isEnabled: Boolean,
    val deviceInfo: Int,
    val r2DeviceInfo: Int,
    val deviceType: Int,
    val r2DeviceType: Int,
    val isR2Supported: Boolean,
    val controlPort: Int,
    val maxThroughput: Int,
    val isSessionAvailable: Boolean,
    val isContentProtectionSupported: Boolean = false,
    val isCoupledSinkSupportedAtSink: Boolean = false,
    val isCoupledSinkSupportedAtSource: Boolean = false,
    val decodedCapabilities: String = ""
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
 *
 * @property serviceName Name of the discovered NAN service.
 * @property peerId Hash identifier for the remote `PeerHandle`.
 * @property serviceSpecificInfo Optional service-specific payload bytes.
 * @property matchFilter List of match filter byte arrays advertised by the publisher.
 * @property distanceMm Estimated distance to the peer in millimeters, if ranging is active.
 * @property peerCipherSuite Cipher suite negotiated/advertised by the peer (API 33+).
 * @property scidHex Hex-encoded Security Context Identifier (SCID) bytes, if present (API 33+).
 * @property pairedAlias Paired device alias if the peer is already paired (API 34+).
 * @property pairingSummary Human-readable summary of the peer's [android.net.wifi.aware.AwarePairingConfig] (API 34+).
 */
data class WifiAwareDiscoveredService(
    val serviceName: String,
    val peerId: Int,
    val serviceSpecificInfo: ByteArray? = null,
    val matchFilter: List<ByteArray> = emptyList(),
    val distanceMm: Int? = null,
    val peerCipherSuite: Int? = null,
    val scidHex: String? = null,
    val pairedAlias: String? = null,
    val pairingSummary: String? = null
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
        if (peerCipherSuite != other.peerCipherSuite) return false
        if (scidHex != other.scidHex) return false
        if (pairedAlias != other.pairedAlias) return false
        if (pairingSummary != other.pairingSummary) return false
        return true
    }

    override fun hashCode(): Int {
        var result = serviceName.hashCode()
        result = 31 * result + peerId
        result = 31 * result + (serviceSpecificInfo?.contentHashCode() ?: 0)
        result = 31 * result + matchFilter.fold(0) { acc, bytes -> 31 * acc + bytes.contentHashCode() }
        result = 31 * result + (distanceMm ?: 0)
        result = 31 * result + (peerCipherSuite ?: 0)
        result = 31 * result + (scidHex?.hashCode() ?: 0)
        result = 31 * result + (pairedAlias?.hashCode() ?: 0)
        result = 31 * result + (pairingSummary?.hashCode() ?: 0)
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
 *
 * @property ssid Network SSID.
 * @property bssid Access Point BSSID.
 * @property frequencyMhz Primary channel frequency in MHz.
 * @property channelWidth Channel width constant from `ScanResult`.
 * @property rssi Signal strength in dBm.
 * @property scanDetails Optional decoded `ScanResult` capabilities (Wi-Fi standard, security, MLO, IEs).
 */
data class RttAccessPoint(
    val ssid: String,
    val bssid: String,
    val frequencyMhz: Int,
    val channelWidth: Int,
    val rssi: Int,
    val scanDetails: String? = null
)

/**
 * Instant communication band options for Wi-Fi Aware (NAN) publish/subscribe configs (API 33+).
 */
enum class WifiAwareInstantBand {
    /** No specific band preference. */
    UNSPECIFIED,

    /** 2.4 GHz band. */
    BAND_2GHZ,

    /** 5 GHz band. */
    BAND_5GHZ,

    /** 6 GHz band. */
    BAND_6GHZ
}

/**
 * Summary of Wi-Fi Aware hardware [android.net.wifi.aware.Characteristics].
 *
 * @property maxServiceNameLength Maximum service name length in bytes.
 * @property maxServiceSpecificInfoLength Maximum service-specific info length in bytes.
 * @property maxMatchFilterLength Maximum match filter length in bytes.
 * @property supportedDataInterfaces Number of supported NAN data interfaces.
 * @property supportedDataPaths Number of supported NAN data paths.
 * @property supportedPublishSessions Number of supported publish sessions.
 * @property supportedSubscribeSessions Number of supported subscribe sessions.
 * @property supportedCipherSuites Bitmask of supported data-path cipher suites.
 * @property supportedPairingCipherSuites Bitmask of supported NAN pairing cipher suites (API 34+).
 * @property isPairingSupported Whether NAN pairing is supported (API 34+).
 * @property isInstantCommunicationModeSupported Whether instant communication mode is supported (API 33+).
 * @property isSuspensionSupported Whether NAN session suspension is supported (API 35+).
 */
data class WifiAwareCharacteristicsSummary(
    val maxServiceNameLength: Int,
    val maxServiceSpecificInfoLength: Int,
    val maxMatchFilterLength: Int,
    val supportedDataInterfaces: Int,
    val supportedDataPaths: Int,
    val supportedPublishSessions: Int,
    val supportedSubscribeSessions: Int,
    val supportedCipherSuites: Int,
    val supportedPairingCipherSuites: Int = 0,
    val isPairingSupported: Boolean = false,
    val isInstantCommunicationModeSupported: Boolean = false,
    val isSuspensionSupported: Boolean = false
)

/**
 * Summary of currently available Wi-Fi Aware resources from `AwareResources` (API 31+).
 *
 * @property availableDataPaths Available NAN data paths count.
 * @property availablePublishSessions Available publish sessions count.
 * @property availableSubscribeSessions Available subscribe sessions count.
 */
data class WifiAwareResourcesSummary(
    val availableDataPaths: Int,
    val availablePublishSessions: Int,
    val availableSubscribeSessions: Int
)

/**
 * Summary of a single Wi-Fi Aware data-path channel from `WifiAwareChannelInfo` (API 33+).
 *
 * @property frequencyMhz Channel center frequency in MHz.
 * @property bandwidth Channel bandwidth constant.
 * @property spatialStreamCount Number of spatial streams on this channel.
 */
data class WifiAwareChannelSummary(
    val frequencyMhz: Int,
    val bandwidth: Int,
    val spatialStreamCount: Int
)

/**
 * Summary of a Wi-Fi Aware data-path `WifiAwareNetworkInfo` (API 29+, channel info API 33+).
 *
 * @property peerIpv6Address Peer link-local IPv6 address string, if present.
 * @property port Peer transport port number.
 * @property transportProtocol Transport protocol constant (e.g., TCP/UDP).
 * @property channels Negotiated NAN data-path channels (API 33+).
 */
data class WifiAwareNetworkInfoSummary(
    val peerIpv6Address: String?,
    val port: Int,
    val transportProtocol: Int,
    val channels: List<WifiAwareChannelSummary> = emptyList()
)

/**
 * Security mode options for Wi-Fi RTT `RangingRequest.Builder.setSecurityMode` (API 36+).
 */
enum class WifiRttSecurityMode {
    /** Open (unauthenticated) ranging. */
    OPEN,

    /** Opportunistic secure ranging. */
    OPPORTUNISTIC,

    /** Mutually authenticated secure ranging (PASN/Secure HE-LTF). */
    SECURE_AUTH
}

/**
 * Immutable Wi-Fi RTT (802.11mc / 802.11az) ranging measurement for a single responder.
 */
data class RttMeasurement(
    val bssid: String,
    val ssid: String?,
    val distanceMm: Int,
    val stdDevMm: Int,
    val rssi: Int,
    val numAttemptedMeasurements: Int,
    val numSuccessfulMeasurements: Int,
    val timestampMillis: Long,
    val is80211mcMeasurement: Boolean = true,
    val is80211azNtb: Boolean = false,
    val initiatorTxLtfRepetitions: Int? = null,
    val responderTxLtfRepetitions: Int? = null,
    val txSpatialStreams: Int? = null,
    val rxSpatialStreams: Int? = null,
    val measurementBandwidth: Int? = null,
    val measurementFrequencyMhz: Int? = null,
    val minTimeBetweenNtbMicros: Long? = null,
    val maxTimeBetweenNtbMicros: Long? = null,
    val pasnComebackAfterMillis: Long? = null,
    val hasPasnComebackCookie: Boolean = false,
    val secureHeLtfProtocolVersion: Int? = null,
    val lciHex: String? = null,
    val lcrHex: String? = null,
    val isRangingAuthenticated: Boolean = false,
    val isRangingFrameProtected: Boolean = false,
    val isSecureHeLtfEnabled: Boolean = false,
    val responderLocationSummary: String? = null,
    val responderLocationDetail: String? = null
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
 *
 * @property name Service instance name.
 * @property type Service type (e.g., `"_http._tcp."`).
 * @property host Primary resolved IP address string.
 * @property port Resolved service port.
 * @property txtAttributes Decoded TXT record key/value pairs.
 * @property isResolved Whether host/port resolution has completed.
 * @property hostname Resolved mDNS hostname (API 34+).
 * @property hostAddresses All resolved IP addresses (API 34+).
 * @property networkName String representation of the associated `Network` (API 34+).
 * @property subtypes Advertised mDNS subtypes from `NsdServiceInfo.getSubtypes()` (API 35+).
 */
data class NsdServiceRecord(
    val name: String,
    val type: String,
    val host: String? = null,
    val port: Int = 0,
    val txtAttributes: Map<String, String> = emptyMap(),
    val isResolved: Boolean = false,
    val hostname: String? = null,
    val hostAddresses: List<String> = emptyList(),
    val networkName: String? = null,
    val subtypes: Set<String> = emptySet()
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
