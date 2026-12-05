package com.example.droidsample.network

import android.content.Context
import android.net.Ikev2VpnProfile
import android.net.IpSecTransform
import android.net.NetworkCapabilities
import android.net.ProxyInfo
import android.net.eap.EapSessionConfig
import android.net.ipsec.ike.ChildSaProposal
import android.net.ipsec.ike.ChildSessionCallback
import android.net.ipsec.ike.ChildSessionConfiguration
import android.net.ipsec.ike.ChildSessionParams
import android.net.ipsec.ike.IkeFqdnIdentification
import android.net.ipsec.ike.IkeIpv4AddrIdentification
import android.net.ipsec.ike.IkeSaProposal
import android.net.ipsec.ike.IkeSessionParams
import android.net.ipsec.ike.IkeTunnelConnectionParams
import android.net.ipsec.ike.SaProposal
import android.net.ipsec.ike.TunnelModeChildSessionParams
import android.net.ipsec.ike.exceptions.IkeException
import android.net.ipsec.ike.exceptions.IkeIOException
import android.net.ipsec.ike.exceptions.IkeInternalException
import android.net.ipsec.ike.exceptions.IkeNetworkLostException
import android.net.ipsec.ike.exceptions.IkeProtocolException
import android.net.ssl.SSLEngines
import android.net.ssl.SSLSockets
import android.net.vcn.VcnCellUnderlyingNetworkTemplate
import android.net.vcn.VcnConfig
import android.net.vcn.VcnGatewayConnectionConfig
import android.net.vcn.VcnManager
import android.net.vcn.VcnUnderlyingNetworkTemplate
import android.net.vcn.VcnWifiUnderlyingNetworkTemplate
import android.os.Build
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.net.Inet4Address
import java.net.InetAddress
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * EAP authentication mode options supported by [IkeVpnAndVcnLab] for building [EapSessionConfig].
 */
enum class IkeEapMode(val label: String) {
    EAP_MSCHAPV2("EAP-MSCHAPv2"),
    EAP_AKA("EAP-AKA"),
    EAP_TTLS("EAP-TTLS (Inner MSCHAPv2)")
}

/**
 * Snapshot of supported IKEv2 SA algorithms and a built [IkeSessionParams] / [TunnelModeChildSessionParams]
 * diagnostic summary.
 */
data class IkeSaInspectionResult(
    val isSupportedApi: Boolean,
    val serverHostname: String = "",
    val localIdentity: String = "",
    val remoteIdentity: String = "",
    val eapMode: IkeEapMode = IkeEapMode.EAP_MSCHAPV2,
    val ikeProposalSummary: String = "",
    val childProposalSummary: String = "",
    val supportedEncryptionAlgos: List<String> = emptyList(),
    val supportedIntegrityAlgos: List<String> = emptyList(),
    val supportedPrfs: List<String> = emptyList(),
    val supportedDhGroups: List<String> = emptyList(),
    val ikeOptions: List<String> = emptyList(),
    val childConfigRequestCount: Int = 0,
    val childHardLifetimeSeconds: Int = 0,
    val childSoftLifetimeSeconds: Int = 0,
    val childCallbackReady: Boolean = false,
    val ipv4IdentificationSummary: String = "",
    val dpdDelaySeconds: Int = 0,
    val nattKeepAliveSeconds: Int = 0,
    val eapSummary: String = "",
    val error: String? = null
)

/**
 * Snapshot of an [Ikev2VpnProfile] built via [Ikev2VpnProfile.Builder] (API 30+/33+).
 */
data class Ikev2VpnProfileInspectionResult(
    val isSupportedApi: Boolean,
    val serverAddr: String = "",
    val userIdentity: String = "",
    val maxMtu: Int = 0,
    val isBypassable: Boolean = false,
    val isMetered: Boolean = false,
    val isAutomaticIpVersionSelectionEnabled: Boolean = false,
    val isAutomaticNattKeepaliveTimerEnabled: Boolean = false,
    val allowedAlgorithmsCount: Int = 0,
    val hasTunnelConnectionParams: Boolean = false,
    val proxySummary: String = "",
    val error: String? = null
)

/**
 * Snapshot of Virtual Carrier Network ([VcnManager]) state and a sample [VcnConfig] inspection.
 */
data class VcnInspectionResult(
    val isSupportedApi: Boolean,
    val isVcnServiceAvailable: Boolean = false,
    val configuredSubscriptionGroupsCount: Int = 0,
    val configuredGroups: List<String> = emptyList(),
    val sampleGatewayName: String = "",
    val sampleMaxMtu: Int = 0,
    val sampleSafeModeEnabled: Boolean = false,
    val sampleExposedCapabilities: List<String> = emptyList(),
    val sampleUnderlyingPriorities: List<String> = emptyList(),
    val sampleRestrictedTransports: List<String> = emptyList(),
    val error: String? = null
)

/**
 * Diagnostic classification of an [IkeException] or [IkeProtocolException] error code.
 */
data class IkeExceptionDiagnostic(
    val category: String,
    val codeName: String,
    val isRetryable: Boolean,
    val guidance: String
)

/**
 * Result of probing Android [SSLSockets] and [SSLEngines] capabilities (API 29+), including
 * ALPN and session ticket support.
 */
data class SslCapabilityProbeResult(
    val isSupportedApi: Boolean,
    val defaultProtocol: String = "",
    val supportedProtocols: List<String> = emptyList(),
    val engineSupported: Boolean = false,
    val engineSessionTicketsConfigured: Boolean = false,
    val engineAlpnProtocolsConfigured: List<String> = emptyList(),
    val socketSupported: Boolean = false,
    val socketSessionTicketsConfigured: Boolean = false,
    val socketAlpnProtocolsConfigured: List<String> = emptyList(),
    val enabledCipherSuitesCount: Int = 0,
    val error: String? = null
)

/**
 * Lab for inspecting Android's IKEv2/IPsec (`android.net.ipsec.ike`), EAP (`android.net.eap`),
 * Virtual Carrier Network (`android.net.vcn`), and TLS/ALPN (`android.net.ssl`) APIs.
 *
 * All API 29+/31+/33+ calls are guarded with `Build.VERSION.SDK_INT` checks and `@RequiresApi`
 * annotations for safe execution on devices down to `minSdk = 24`.
 */
class IkeVpnAndVcnLab(context: Context) {

    private val appContext = context.applicationContext

    /**
     * Builds and inspects [IkeSaProposal], [ChildSaProposal], [EapSessionConfig],
     * [IkeSessionParams], and [TunnelModeChildSessionParams] (API 31+).
     *
     * @param serverHostname VPN gateway hostname.
     * @param localIdentity Local FQDN identity string.
     * @param remoteIdentity Remote FQDN identity string.
     * @param eapMode EAP method to construct inside [EapSessionConfig].
     * @param username Username for MSCHAPv2 or identity for EAP.
     */
    fun buildAndInspectIkeParams(
        serverHostname: String = "vpn.example.com",
        localIdentity: String = "client@droidsample.local",
        remoteIdentity: String = "vpn.example.com",
        eapMode: IkeEapMode = IkeEapMode.EAP_MSCHAPV2,
        username: String = "droidsample-user"
    ): IkeSaInspectionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSaInspectionResult(
                isSupportedApi = false,
                serverHostname = serverHostname,
                localIdentity = localIdentity,
                remoteIdentity = remoteIdentity,
                eapMode = eapMode,
                error = "IKEv2/EAP APIs require Android 12 (API 31+)"
            )
        }
        return buildAndInspectIkeParamsApi31(
            serverHostname = serverHostname,
            localIdentity = localIdentity,
            remoteIdentity = remoteIdentity,
            eapMode = eapMode,
            username = username
        )
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAndInspectIkeParamsApi31(
        serverHostname: String,
        localIdentity: String,
        remoteIdentity: String,
        eapMode: IkeEapMode,
        username: String
    ): IkeSaInspectionResult {
        return try {
            val ikeProposal = IkeSaProposal.Builder()
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_CBC, SaProposal.KEY_LEN_AES_256)
                .addIntegrityAlgorithm(SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA2_256_128)
                .addPseudorandomFunction(SaProposal.PSEUDORANDOM_FUNCTION_SHA2_256)
                .addDhGroup(SaProposal.DH_GROUP_2048_BIT_MODP)
                .build()

            val childProposal = ChildSaProposal.Builder()
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
                .addIntegrityAlgorithm(SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA2_256_128)
                .addDhGroup(SaProposal.DH_GROUP_2048_BIT_MODP)
                .build()

            val eapConfig = buildEapSessionConfig(eapMode, username)

            val ikeParamsBuilder = IkeSessionParams.Builder()
                .setServerHostname(serverHostname.ifBlank { "vpn.example.com" })
                .setLocalIdentification(IkeFqdnIdentification(localIdentity.ifBlank { "client@droidsample.local" }))
                .setRemoteIdentification(IkeFqdnIdentification(remoteIdentity.ifBlank { "vpn.example.com" }))
                .addIkeSaProposal(ikeProposal)
                .setAuthEap(null, eapConfig)
                .addIkeOption(IkeSessionParams.IKE_OPTION_MOBIKE)
                .addIkeOption(IkeSessionParams.IKE_OPTION_FORCE_PORT_4500)
                .setDpdDelaySeconds(30)
                .setNattKeepAliveDelaySeconds(20)
                .setLifetimeSeconds(14400, 7200)

            val ikeParams = ikeParamsBuilder.build()

            val childParams = TunnelModeChildSessionParams.Builder()
                .addChildSaProposal(childProposal)
                .addInternalAddressRequest(OsConstants.AF_INET)
                .addInternalAddressRequest(OsConstants.AF_INET6)
                .addInternalDnsServerRequest(OsConstants.AF_INET)
                .addInternalDnsServerRequest(OsConstants.AF_INET6)
                .setLifetimeSeconds(3600, 1800)
                .build()

            val baseChildParams: ChildSessionParams = childParams
            val ipv4Id = IkeIpv4AddrIdentification(InetAddress.getByName("10.0.0.1") as Inet4Address)
            val childCallback = createDiagnosticChildSessionCallback {}

            val optionsList = buildList {
                if (ikeParams.hasIkeOption(IkeSessionParams.IKE_OPTION_MOBIKE)) add("MOBIKE")
                if (ikeParams.hasIkeOption(IkeSessionParams.IKE_OPTION_FORCE_PORT_4500)) add("FORCE_PORT_4500")
                if (ikeParams.hasIkeOption(IkeSessionParams.IKE_OPTION_EAP_ONLY_AUTH)) add("EAP_ONLY_AUTH")
                if (ikeParams.hasIkeOption(IkeSessionParams.IKE_OPTION_INITIAL_CONTACT)) add("INITIAL_CONTACT")
            }

            IkeSaInspectionResult(
                isSupportedApi = true,
                serverHostname = ikeParams.serverHostname,
                localIdentity = (ikeParams.localIdentification as? IkeFqdnIdentification)?.fqdn ?: localIdentity,
                remoteIdentity = (ikeParams.remoteIdentification as? IkeFqdnIdentification)?.fqdn ?: remoteIdentity,
                eapMode = eapMode,
                ikeProposalSummary = "Enc=${ikeProposal.encryptionAlgorithms.size}, Int=${ikeProposal.integrityAlgorithms.size}, PRF=${ikeProposal.pseudorandomFunctions.size}, DH=${ikeProposal.dhGroups.size}",
                childProposalSummary = "Enc=${childProposal.encryptionAlgorithms.size}, Int=${childProposal.integrityAlgorithms.size}, DH=${childProposal.dhGroups.size}",
                supportedEncryptionAlgos = IkeSaProposal.getSupportedEncryptionAlgorithms().map(::formatEncryptionAlgo),
                supportedIntegrityAlgos = IkeSaProposal.getSupportedIntegrityAlgorithms().map(::formatIntegrityAlgo),
                supportedPrfs = IkeSaProposal.getSupportedPseudorandomFunctions().map(::formatPrf),
                supportedDhGroups = SaProposal.getSupportedDhGroups().map(::formatDhGroup),
                ikeOptions = optionsList,
                childConfigRequestCount = childParams.configurationRequests.size,
                childHardLifetimeSeconds = baseChildParams.hardLifetimeSeconds,
                childSoftLifetimeSeconds = baseChildParams.softLifetimeSeconds,
                childCallbackReady = childCallback != null,
                ipv4IdentificationSummary = ipv4Id.ipv4Address.hostAddress ?: "10.0.0.1",
                dpdDelaySeconds = ikeParams.dpdDelaySeconds,
                nattKeepAliveSeconds = ikeParams.nattKeepAliveDelaySeconds,
                eapSummary = describeEapConfig(eapConfig)
            )
        } catch (t: Throwable) {
            IkeSaInspectionResult(
                isSupportedApi = true,
                serverHostname = serverHostname,
                localIdentity = localIdentity,
                remoteIdentity = remoteIdentity,
                eapMode = eapMode,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildEapSessionConfig(mode: IkeEapMode, username: String): EapSessionConfig {
        val safeUser = username.ifBlank { "droidsample-user" }
        val builder = EapSessionConfig.Builder()
            .setEapIdentity(safeUser.toByteArray(Charsets.UTF_8))

        return when (mode) {
            IkeEapMode.EAP_MSCHAPV2 -> {
                builder.setEapMsChapV2Config(safeUser, "sample-secret").build()
            }
            IkeEapMode.EAP_AKA -> {
                builder.setEapAkaConfig(0, android.telephony.TelephonyManager.APPTYPE_USIM).build()
            }
            IkeEapMode.EAP_TTLS -> {
                val inner = EapSessionConfig.Builder()
                    .setEapIdentity(safeUser.toByteArray(Charsets.UTF_8))
                    .setEapMsChapV2Config(safeUser, "sample-secret")
                    .build()
                builder.setEapTtlsConfig(null, inner).build()
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun describeEapConfig(config: EapSessionConfig): String {
        val parts = mutableListOf<String>()
        config.eapIdentity?.let { parts.add("id=${String(it, Charsets.UTF_8)}") }
        config.eapMsChapV2Config?.let { parts.add("MSCHAPv2(user=${it.username})") }
        config.eapAkaConfig?.let { parts.add("AKA(subId=${it.subId}, appType=${it.appType})") }
        config.eapTtlsConfig?.let { parts.add("TTLS(inner=${it.innerEapSessionConfig != null})") }
        return parts.joinToString(", ")
    }

    /**
     * Inspects [VcnManager] configured subscription groups and constructs a sample
     * [VcnConfig] with [VcnCellUnderlyingNetworkTemplate], [VcnWifiUnderlyingNetworkTemplate],
     * and [VcnGatewayConnectionConfig] for diagnostic inspection (API 31+).
     *
     * @param gatewayName Name for the sample [VcnGatewayConnectionConfig].
     * @param wifiSsidFilter Optional SSID filter for the underlying Wi-Fi template.
     */
    fun inspectVcnConfigAndManager(
        gatewayName: String = "DroidSampleVcnGateway",
        wifiSsidFilter: String = "CarrierWifi"
    ): VcnInspectionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return VcnInspectionResult(
                isSupportedApi = false,
                error = "Virtual Carrier Network (VCN) APIs require Android 12 (API 31+)"
            )
        }
        return inspectVcnConfigAndManagerApi31(gatewayName, wifiSsidFilter)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectVcnConfigAndManagerApi31(
        gatewayName: String,
        wifiSsidFilter: String
    ): VcnInspectionResult {
        return try {
            val vcnManager = appContext.getSystemService(VcnManager::class.java)
            val configuredGroups = try {
                vcnManager?.configuredSubscriptionGroups?.map { it.toString() } ?: emptyList()
            } catch (_: SecurityException) {
                listOf("Requires carrier privilege / READ_PHONE_STATE to query")
            }

            val cellTemplate = VcnCellUnderlyingNetworkTemplate.Builder()
                .setMetered(VcnUnderlyingNetworkTemplate.MATCH_ANY)
                .setRoaming(VcnUnderlyingNetworkTemplate.MATCH_FORBIDDEN)
                .setInternet(VcnUnderlyingNetworkTemplate.MATCH_REQUIRED)
                .setMinDownstreamBandwidthKbps(5000, 1000)
                .setMinUpstreamBandwidthKbps(1000, 256)
                .build()

            val wifiTemplate = VcnWifiUnderlyingNetworkTemplate.Builder()
                .setMetered(VcnUnderlyingNetworkTemplate.MATCH_ANY)
                .apply {
                    if (wifiSsidFilter.isNotBlank()) {
                        setSsids(setOf(wifiSsidFilter))
                    }
                }
                .setMinDownstreamBandwidthKbps(10000, 2000)
                .build()

            val ikeProposal = IkeSaProposal.Builder()
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
                .addPseudorandomFunction(SaProposal.PSEUDORANDOM_FUNCTION_SHA2_256)
                .addDhGroup(SaProposal.DH_GROUP_2048_BIT_MODP)
                .build()

            val childProposal = ChildSaProposal.Builder()
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
                .build()

            val ikeParams = IkeSessionParams.Builder()
                .setServerHostname("vcn-gw.example.com")
                .setLocalIdentification(IkeFqdnIdentification("ue@vcn.example.com"))
                .setRemoteIdentification(IkeFqdnIdentification("vcn-gw.example.com"))
                .addIkeSaProposal(ikeProposal)
                .setAuthPsk("droidsample-vcn-psk".toByteArray(Charsets.UTF_8))
                .build()

            val childParams = TunnelModeChildSessionParams.Builder()
                .addChildSaProposal(childProposal)
                .addInternalAddressRequest(OsConstants.AF_INET)
                .build()

            val tunnelParams = IkeTunnelConnectionParams(ikeParams, childParams)

            val gatewayConfig = VcnGatewayConnectionConfig.Builder(
                gatewayName.ifBlank { "DroidSampleVcnGateway" },
                tunnelParams
            )
                .addExposedCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addExposedCapability(NetworkCapabilities.NET_CAPABILITY_MMS)
                .setMaxMtu(1360)
                .setMinUdpPort4500NatTimeoutSeconds(120)
                .setSafeModeEnabled(true)
                .setVcnUnderlyingNetworkPriorities(listOf(wifiTemplate, cellTemplate))
                .build()

            val vcnConfigBuilder = VcnConfig.Builder(appContext)
                .addGatewayConnectionConfig(gatewayConfig)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vcnConfigBuilder.setRestrictedUnderlyingNetworkTransports(
                    setOf(NetworkCapabilities.TRANSPORT_CELLULAR)
                )
            }
            val vcnConfig = vcnConfigBuilder.build()

            val gw = vcnConfig.gatewayConnectionConfigs.firstOrNull()
            val exposedCaps = gw?.exposedCapabilities?.map { cap ->
                when (cap) {
                    NetworkCapabilities.NET_CAPABILITY_INTERNET -> "INTERNET"
                    NetworkCapabilities.NET_CAPABILITY_MMS -> "MMS"
                    NetworkCapabilities.NET_CAPABILITY_SUPL -> "SUPL"
                    NetworkCapabilities.NET_CAPABILITY_IMS -> "IMS"
                    else -> "CAP($cap)"
                }
            } ?: emptyList()

            val priorities = gw?.vcnUnderlyingNetworkPriorities?.map { template ->
                when (template) {
                    is VcnWifiUnderlyingNetworkTemplate ->
                        "WiFi(ssids=${template.ssids}, minDown=${template.minEntryDownstreamBandwidthKbps}kbps)"
                    is VcnCellUnderlyingNetworkTemplate -> {
                        val cellExtra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ", net=${matchLabel(template.internet)}, ims=${matchLabel(template.ims)}, " +
                                "mms=${matchLabel(template.mms)}, cbs=${matchLabel(template.cbs)}, " +
                                "dun=${matchLabel(template.dun)}, rcs=${matchLabel(template.rcs)}, " +
                                "opp=${matchLabel(template.opportunistic)}, " +
                                "plmns=${template.operatorPlmnIds.size}, carrierIds=${template.simSpecificCarrierIds.size}"
                        } else {
                            ""
                        }
                        "Cell(roaming=${matchLabel(template.roaming)}, minDown=${template.minEntryDownstreamBandwidthKbps}kbps$cellExtra)"
                    }
                    else -> template::class.simpleName ?: "Template"
                }
            } ?: emptyList()

            val restrictedTransports = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                vcnConfig.restrictedUnderlyingNetworkTransports.map { t ->
                    when (t) {
                        NetworkCapabilities.TRANSPORT_CELLULAR -> "CELLULAR"
                        NetworkCapabilities.TRANSPORT_WIFI -> "WIFI"
                        else -> "TRANSPORT($t)"
                    }
                }
            } else {
                emptyList()
            }

            VcnInspectionResult(
                isSupportedApi = true,
                isVcnServiceAvailable = vcnManager != null,
                configuredSubscriptionGroupsCount = configuredGroups.size,
                configuredGroups = configuredGroups,
                sampleGatewayName = gw?.gatewayConnectionName ?: gatewayName,
                sampleMaxMtu = gw?.maxMtu ?: 0,
                sampleSafeModeEnabled = gw?.isSafeModeEnabled ?: false,
                sampleExposedCapabilities = exposedCaps,
                sampleUnderlyingPriorities = priorities,
                sampleRestrictedTransports = restrictedTransports
            )
        } catch (t: Throwable) {
            VcnInspectionResult(
                isSupportedApi = true,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Classifies an [IkeException] instance or [IkeProtocolException] error code into
     * actionable diagnostics for IKEv2 VPN troubleshooting (API 31+).
     *
     * @param errorType IKEv2 protocol error constant (e.g. [IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED]).
     */
    fun diagnoseIkeProtocolError(errorType: Int): IkeExceptionDiagnostic {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeExceptionDiagnostic(
                category = "Unsupported",
                codeName = "API < 31",
                isRetryable = false,
                guidance = "IKEv2 exception constants require API 31+."
            )
        }
        return when (errorType) {
            IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED -> IkeExceptionDiagnostic(
                category = "Authentication",
                codeName = "AUTHENTICATION_FAILED",
                isRetryable = false,
                guidance = "Verify PSK, EAP credentials, or client/CA X.509 certificates."
            )
            IkeProtocolException.ERROR_TYPE_NO_PROPOSAL_CHOSEN -> IkeExceptionDiagnostic(
                category = "Negotiation",
                codeName = "NO_PROPOSAL_CHOSEN",
                isRetryable = false,
                guidance = "Align IkeSaProposal/ChildSaProposal encryption, PRF, and DH group with server."
            )
            IkeProtocolException.ERROR_TYPE_INVALID_KE_PAYLOAD -> IkeExceptionDiagnostic(
                category = "Negotiation",
                codeName = "INVALID_KE_PAYLOAD",
                isRetryable = true,
                guidance = "Server rejected DH group; retry with server-preferred DH group."
            )
            IkeProtocolException.ERROR_TYPE_TS_UNACCEPTABLE -> IkeExceptionDiagnostic(
                category = "Traffic Selector",
                codeName = "TS_UNACCEPTABLE",
                isRetryable = false,
                guidance = "Check inbound/outbound IkeTrafficSelector IP ranges and ports."
            )
            IkeProtocolException.ERROR_TYPE_TEMPORARY_FAILURE -> IkeExceptionDiagnostic(
                category = "Transient",
                codeName = "TEMPORARY_FAILURE",
                isRetryable = true,
                guidance = "Gateway is temporarily overloaded; retry with exponential backoff."
            )
            IkeProtocolException.ERROR_TYPE_FAILED_CP_REQUIRED -> IkeExceptionDiagnostic(
                category = "Configuration",
                codeName = "FAILED_CP_REQUIRED",
                isRetryable = false,
                guidance = "Ensure TunnelModeChildSessionParams includes internal address/DNS requests."
            )
            else -> IkeExceptionDiagnostic(
                category = "Protocol",
                codeName = "ERROR_TYPE($errorType)",
                isRetryable = false,
                guidance = "Inspect IKEv2 notify payload error type $errorType."
            )
        }
    }

    /**
     * Classifies a runtime [IkeException] subclass into a structured diagnostic summary (API 31+).
     */
    fun diagnoseIkeException(exception: Throwable): IkeExceptionDiagnostic {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeExceptionDiagnostic(
                category = "Unsupported",
                codeName = exception::class.simpleName ?: "Throwable",
                isRetryable = false,
                guidance = exception.message ?: "IKEv2 requires API 31+."
            )
        }
        return when (exception) {
            is IkeProtocolException -> diagnoseIkeProtocolError(exception.errorType)
            is IkeNetworkLostException -> IkeExceptionDiagnostic(
                category = "Network Lost",
                codeName = "IkeNetworkLostException",
                isRetryable = true,
                guidance = "Underlying network ${exception.network} was lost; rebind or enable MOBIKE."
            )
            is IkeIOException -> IkeExceptionDiagnostic(
                category = "I/O",
                codeName = "IkeIOException",
                isRetryable = true,
                guidance = "Socket I/O failure (${exception.cause?.message ?: exception.message}); check UDP 500/4500."
            )
            is IkeInternalException -> IkeExceptionDiagnostic(
                category = "Internal",
                codeName = "IkeInternalException",
                isRetryable = false,
                guidance = exception.message ?: "Internal IKEv2 stack error."
            )
            is IkeException -> IkeExceptionDiagnostic(
                category = "IKE",
                codeName = exception::class.simpleName ?: "IkeException",
                isRetryable = false,
                guidance = exception.message ?: "General IKEv2 session error."
            )
            else -> IkeExceptionDiagnostic(
                category = "Other",
                codeName = exception::class.simpleName ?: "Throwable",
                isRetryable = false,
                guidance = exception.message ?: "Non-IKE exception."
            )
        }
    }

    /**
     * Builds and inspects an [Ikev2VpnProfile] using [Ikev2VpnProfile.Builder] (API 30+/33+).
     *
     * @param serverAddr VPN gateway hostname or IP address.
     * @param identity User identity string for IKEv2 authentication.
     * @param psk Pre-shared key string.
     * @param bypassable Whether the VPN allows apps to bypass it.
     * @param metered Whether the VPN connection is marked metered.
     * @param maxMtu Maximum transmission unit in bytes.
     */
    fun buildAndInspectIkev2VpnProfile(
        serverAddr: String = "vpn.example.com",
        identity: String = "client@droidsample.local",
        psk: String = "droidsample-psk",
        bypassable: Boolean = true,
        metered: Boolean = false,
        maxMtu: Int = 1360
    ): Ikev2VpnProfileInspectionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Ikev2VpnProfileInspectionResult(
                isSupportedApi = false,
                error = "Ikev2VpnProfile requires Android 11 (API 30+)"
            )
        }
        return buildAndInspectIkev2VpnProfileApi30(
            serverAddr = serverAddr,
            identity = identity,
            psk = psk,
            bypassable = bypassable,
            metered = metered,
            maxMtu = maxMtu
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildAndInspectIkev2VpnProfileApi30(
        serverAddr: String,
        identity: String,
        psk: String,
        bypassable: Boolean,
        metered: Boolean,
        maxMtu: Int
    ): Ikev2VpnProfileInspectionResult {
        return try {
            val safeServer = serverAddr.ifBlank { "vpn.example.com" }
            val safeId = identity.ifBlank { "client@droidsample.local" }
            val builder = Ikev2VpnProfile.Builder(safeServer, safeId)
                .setAuthPsk(psk.ifBlank { "droidsample-psk" }.toByteArray(Charsets.UTF_8))
                .setBypassable(bypassable)
                .setMetered(metered)
                .setMaxMtu(maxMtu.coerceIn(1280, 1500))
                .setProxy(ProxyInfo.buildDirectProxy("proxy.droidsample.local", 8080))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                builder.setLocalRoutesExcluded(false)
                    .setRequiresInternetValidation(true)
                    .setAutomaticIpVersionSelectionEnabled(true)
                    .setAutomaticNattKeepaliveTimerEnabled(true)
            }

            val profile = builder.build()

            val autoIp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                profile.isAutomaticIpVersionSelectionEnabled
            } else {
                false
            }
            val autoNatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                profile.isAutomaticNattKeepaliveTimerEnabled
            } else {
                false
            }
            val hasTunnelParams = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                profile.ikeTunnelConnectionParams != null
            } else {
                false
            }

            Ikev2VpnProfileInspectionResult(
                isSupportedApi = true,
                serverAddr = profile.serverAddr,
                userIdentity = profile.userIdentity,
                maxMtu = profile.maxMtu,
                isBypassable = profile.isBypassable,
                isMetered = profile.isMetered,
                isAutomaticIpVersionSelectionEnabled = autoIp,
                isAutomaticNattKeepaliveTimerEnabled = autoNatt,
                allowedAlgorithmsCount = profile.allowedAlgorithms.size,
                hasTunnelConnectionParams = hasTunnelParams,
                proxySummary = profile.proxyInfo?.let { "${it.host}:${it.port}" } ?: "None"
            )
        } catch (t: Throwable) {
            Ikev2VpnProfileInspectionResult(
                isSupportedApi = true,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Creates a diagnostic [ChildSessionCallback] (API 31+) that reports [ChildSessionConfiguration]
     * traffic selectors, IPsec transform lifecycle, and session close events.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun createDiagnosticChildSessionCallback(
        onEvent: (String) -> Unit
    ): ChildSessionCallback = object : ChildSessionCallback {
        override fun onOpened(configuration: ChildSessionConfiguration) {
            val inTs = configuration.inboundTrafficSelectors.size
            val outTs = configuration.outboundTrafficSelectors.size
            onEvent("ChildSession opened (inTS=$inTs, outTS=$outTs)")
        }

        override fun onClosed() {
            onEvent("ChildSession closed")
        }

        override fun onClosedWithException(exception: IkeException) {
            val diag = diagnoseIkeException(exception)
            onEvent("ChildSession closedWithException: ${diag.codeName}")
        }

        override fun onIpSecTransformCreated(ipSecTransform: IpSecTransform, direction: Int) {
            onEvent("IpSecTransform created (dir=$direction)")
        }

        override fun onIpSecTransformDeleted(ipSecTransform: IpSecTransform, direction: Int) {
            onEvent("IpSecTransform deleted (dir=$direction)")
        }
    }

    /**
     * Probes `android.net.ssl.SSLSockets` and `android.net.ssl.SSLEngines` (API 29+)
     * for platform TLS socket/engine support, session ticket configuration, and ALPN negotiation setup.
     *
     * @param alpnProtocols List of ALPN protocol identifiers to configure (e.g., `["h2", "http/1.1"]`).
     */
    fun probeSslCapabilities(
        alpnProtocols: List<String> = listOf("h2", "http/1.1")
    ): SslCapabilityProbeResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return SslCapabilityProbeResult(
                isSupportedApi = false,
                error = "android.net.ssl.SSLSockets and SSLEngines require Android 10 (API 29+)"
            )
        }
        return probeSslCapabilitiesApi29(alpnProtocols)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun probeSslCapabilitiesApi29(alpnProtocols: List<String>): SslCapabilityProbeResult {
        return try {
            val sslContext = SSLContext.getDefault()
            val engine = sslContext.createSSLEngine("example.com", 443)
            val engineSupported = SSLEngines.isSupportedEngine(engine)
            if (engineSupported) {
                SSLEngines.setUseSessionTickets(engine, true)
            }
            val sslParams = engine.sslParameters.apply {
                applicationProtocols = alpnProtocols.toTypedArray()
            }
            engine.sslParameters = sslParams

            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val socket = factory.createSocket() as SSLSocket
            var socketSupported = false
            var socketAlpn: List<String> = emptyList()
            try {
                socketSupported = SSLSockets.isSupportedSocket(socket)
                if (socketSupported) {
                    SSLSockets.setUseSessionTickets(socket, true)
                }
                val socketParams = socket.sslParameters.apply {
                    applicationProtocols = alpnProtocols.toTypedArray()
                }
                socket.sslParameters = socketParams
                socketAlpn = socket.sslParameters.applicationProtocols?.toList() ?: emptyList()
            } finally {
                runCatching { socket.close() }
            }

            SslCapabilityProbeResult(
                isSupportedApi = true,
                defaultProtocol = sslContext.protocol,
                supportedProtocols = engine.supportedProtocols.toList(),
                engineSupported = engineSupported,
                engineSessionTicketsConfigured = engineSupported,
                engineAlpnProtocolsConfigured = engine.sslParameters.applicationProtocols?.toList() ?: emptyList(),
                socketSupported = socketSupported,
                socketSessionTicketsConfigured = socketSupported,
                socketAlpnProtocolsConfigured = socketAlpn,
                enabledCipherSuitesCount = engine.enabledCipherSuites.size
            )
        } catch (t: Throwable) {
            SslCapabilityProbeResult(
                isSupportedApi = true,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    private fun matchLabel(value: Int): String = when (value) {
        VcnUnderlyingNetworkTemplate.MATCH_ANY -> "ANY"
        VcnUnderlyingNetworkTemplate.MATCH_REQUIRED -> "REQUIRED"
        VcnUnderlyingNetworkTemplate.MATCH_FORBIDDEN -> "FORBIDDEN"
        else -> value.toString()
    }

    private fun formatEncryptionAlgo(algo: Int): String = when (algo) {
        SaProposal.ENCRYPTION_ALGORITHM_AES_CBC -> "AES_CBC"
        SaProposal.ENCRYPTION_ALGORITHM_AES_CTR -> "AES_CTR"
        SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_8 -> "AES_GCM_8"
        SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_12 -> "AES_GCM_12"
        SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16 -> "AES_GCM_16"
        SaProposal.ENCRYPTION_ALGORITHM_CHACHA20_POLY1305 -> "CHACHA20_POLY1305"
        SaProposal.ENCRYPTION_ALGORITHM_3DES -> "3DES"
        else -> "ENC($algo)"
    }

    private fun formatIntegrityAlgo(algo: Int): String = when (algo) {
        SaProposal.INTEGRITY_ALGORITHM_NONE -> "NONE"
        SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA1_96 -> "HMAC_SHA1_96"
        SaProposal.INTEGRITY_ALGORITHM_AES_XCBC_96 -> "AES_XCBC_96"
        SaProposal.INTEGRITY_ALGORITHM_AES_CMAC_96 -> "AES_CMAC_96"
        SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA2_256_128 -> "HMAC_SHA2_256_128"
        SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA2_384_192 -> "HMAC_SHA2_384_192"
        SaProposal.INTEGRITY_ALGORITHM_HMAC_SHA2_512_256 -> "HMAC_SHA2_512_256"
        else -> "INT($algo)"
    }

    private fun formatPrf(prf: Int): String = when (prf) {
        SaProposal.PSEUDORANDOM_FUNCTION_HMAC_SHA1 -> "HMAC_SHA1"
        SaProposal.PSEUDORANDOM_FUNCTION_AES128_XCBC -> "AES128_XCBC"
        SaProposal.PSEUDORANDOM_FUNCTION_AES128_CMAC -> "AES128_CMAC"
        SaProposal.PSEUDORANDOM_FUNCTION_SHA2_256 -> "SHA2_256"
        SaProposal.PSEUDORANDOM_FUNCTION_SHA2_384 -> "SHA2_384"
        SaProposal.PSEUDORANDOM_FUNCTION_SHA2_512 -> "SHA2_512"
        else -> "PRF($prf)"
    }

    private fun formatDhGroup(group: Int): String = when (group) {
        SaProposal.DH_GROUP_NONE -> "NONE"
        SaProposal.DH_GROUP_1024_BIT_MODP -> "1024_MODP"
        SaProposal.DH_GROUP_1536_BIT_MODP -> "1536_MODP"
        SaProposal.DH_GROUP_2048_BIT_MODP -> "2048_MODP"
        SaProposal.DH_GROUP_3072_BIT_MODP -> "3072_MODP"
        SaProposal.DH_GROUP_4096_BIT_MODP -> "4096_MODP"
        SaProposal.DH_GROUP_CURVE_25519 -> "CURVE_25519"
        else -> "DH($group)"
    }
}
