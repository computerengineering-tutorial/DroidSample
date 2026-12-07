package com.example.droidsample.network

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.IpSecAlgorithm
import android.net.IpSecManager
import android.net.IpSecTransform
import android.net.IpSecTransformState
import android.net.NetworkCapabilities
import android.net.PlatformVpnProfile
import android.net.ProxyInfo
import android.net.VpnManager
import android.net.eap.EapSessionConfig
import android.net.ipsec.ike.ChildSaProposal
import android.net.ipsec.ike.ChildSessionCallback
import android.net.ipsec.ike.ChildSessionConfiguration
import android.net.ipsec.ike.ChildSessionParams
import android.net.ipsec.ike.IkeDerAsn1DnIdentification
import android.net.ipsec.ike.IkeFqdnIdentification
import android.net.ipsec.ike.IkeIdentification
import android.net.ipsec.ike.IkeIpv4AddrIdentification
import android.net.ipsec.ike.IkeIpv6AddrIdentification
import android.net.ipsec.ike.IkeKeyIdIdentification
import android.net.ipsec.ike.IkeRfc822AddrIdentification
import android.net.ipsec.ike.IkeSaProposal
import android.net.ipsec.ike.IkeSession
import android.net.ipsec.ike.IkeSessionCallback
import android.net.ipsec.ike.IkeSessionConfiguration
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
import android.os.OutcomeReceiver
import android.os.ParcelUuid
import android.system.OsConstants
import androidx.annotation.RequiresApi
import java.io.PrintWriter
import java.io.StringWriter
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.security.auth.x500.X500Principal

/**
 * EAP authentication mode options supported by [IkeVpnAndVcnLab] for building [EapSessionConfig].
 */
enum class IkeEapMode(val label: String) {
    EAP_MSCHAPV2("EAP-MSCHAPv2"),
    EAP_AKA("EAP-AKA"),
    EAP_TTLS("EAP-TTLS (Inner MSCHAPv2)")
}

/**
 * Supported [IkeIdentification] subtypes in [IkeVpnAndVcnLab].
 */
enum class IkeIdentificationType(val label: String) {
    FQDN("FQDN"),
    IPV4_ADDR("IPv4 Addr"),
    IPV6_ADDR("IPv6 Addr"),
    KEY_ID("Key ID"),
    DER_ASN1_DN("DER ASN.1 DN"),
    RFC822_ADDR("RFC822 Email")
}

/**
 * Snapshot of [IkeSession] lifecycle preview, active session state, child session management,
 * and [IkeSession.dump] output (API 31+/35+).
 */
data class IkeSessionLifecycleResult(
    val isSupportedApi: Boolean,
    val state: String = "",
    val previewSummary: String = "",
    val dumpOutput: String = "",
    val error: String? = null
)

/**
 * Snapshot of supported IKEv2 SA algorithms and a built [IkeSessionParams] / [TunnelModeChildSessionParams]
 * diagnostic summary.
 */
data class IkeSaInspectionResult(
    val isSupportedApi: Boolean,
    val serverHostname: String = "",
    val localIdentity: String = "",
    val remoteIdentity: String = "",
    val localIdType: IkeIdentificationType = IkeIdentificationType.FQDN,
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
    val allIdentificationsSummary: List<String> = emptyList(),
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
    val authMode: String = "PSK",
    val maxMtu: Int = 0,
    val isBypassable: Boolean = false,
    val isMetered: Boolean = false,
    val isAutomaticIpVersionSelectionEnabled: Boolean = false,
    val isAutomaticNattKeepaliveTimerEnabled: Boolean = false,
    val allowedAlgorithmsCount: Int = 0,
    val hasTunnelConnectionParams: Boolean = false,
    val proxySummary: String = "",
    val presharedKeyLength: Int? = null,
    val username: String? = null,
    val hasPassword: Boolean = false,
    val hasRsaPrivateKey: Boolean = false,
    val hasUserCert: Boolean = false,
    val hasServerRootCaCert: Boolean = false,
    /** [PlatformVpnProfile.getType] integer constant. */
    val platformType: Int = 0,
    /** [PlatformVpnProfile.getTypeString] human-readable profile type. */
    val platformTypeString: String = "",
    /** Whether local routes are excluded via [PlatformVpnProfile.areLocalRoutesExcluded] (API 33+). */
    val areLocalRoutesExcluded: Boolean = false,
    /** Whether internet validation is required via [PlatformVpnProfile.isInternetValidationRequired] (API 33+). */
    val isInternetValidationRequired: Boolean = false,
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
 * Lifecycle actions supported for [VcnManager] (API 31+).
 *
 * @property label Short display label for UI buttons.
 */
enum class VcnLifecycleAction(val label: String) {
    /** Register a [VcnManager.VcnStatusCallback] for a subscription group UUID. */
    REGISTER_CALLBACK("Register Callback"),
    /** Unregister the active [VcnManager.VcnStatusCallback]. */
    UNREGISTER_CALLBACK("Unregister Callback"),
    /** Invoke [VcnManager.setVcnConfig] with a built [VcnConfig]. */
    SET_CONFIG("Set VcnConfig"),
    /** Invoke [VcnManager.clearVcnConfig] for the subscription group UUID. */
    CLEAR_CONFIG("Clear VcnConfig"),
}

/**
 * Result of a [VcnManager] lifecycle operation (`setVcnConfig`, `clearVcnConfig`,
 * `registerVcnStatusCallback`, `unregisterVcnStatusCallback`).
 *
 * @property isSupportedApi Whether the device runs Android 12 (API 31+).
 * @property action Executed [VcnLifecycleAction].
 * @property subscriptionGroupUuid Subscription group [ParcelUuid] string used for the operation.
 * @property callbackRegistered Whether a [VcnManager.VcnStatusCallback] is currently registered.
 * @property latestStatusCode Latest status code received by [VcnManager.VcnStatusCallback.onStatusChanged].
 * @property latestStatusLabel Human-readable label for [latestStatusCode].
 * @property lastGatewayError Latest error reported via [VcnManager.VcnStatusCallback.onGatewayConnectionError].
 * @property detail Summary of the executed [VcnManager] call.
 * @property error Optional error message if the operation failed or lacked carrier privileges.
 */
data class VcnLifecycleResult(
    val isSupportedApi: Boolean,
    val action: VcnLifecycleAction,
    val subscriptionGroupUuid: String = "",
    val callbackRegistered: Boolean = false,
    val latestStatusCode: Int? = null,
    val latestStatusLabel: String = "Not Registered",
    val lastGatewayError: String? = null,
    val detail: String = "",
    val error: String? = null,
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
 * Actions supported by [IkeVpnAndVcnLab.manageProvisionedVpnProfile] for `VpnManager` lifecycle.
 */
enum class ProvisionedVpnAction(val label: String) {
    PROVISION("Provision Profile"),
    START("Start Profile"),
    START_SESSION("Start Session (API 33+)"),
    STOP("Stop Profile"),
    DELETE("Delete Profile"),
    INSPECT_STATE("Inspect State (API 33+)")
}

/**
 * Result of running an [IpSecManager] / [IpSecTransform.Builder] / [IpSecAlgorithm] lifecycle probe.
 */
data class IpSecTransformLabResult(
    val isSupportedApi: Boolean,
    val destinationIp: String = "",
    val allocatedSpi: Int? = null,
    val supportedAlgorithms: List<String> = emptyList(),
    val transformBuilt: Boolean = false,
    val appliedOutStatus: String = "",
    val appliedInStatus: String = "",
    val removedStatus: String = "",
    val stateQueryStatus: String = "",
    val error: String? = null
)

/**
 * Result of executing a [VpnManager] provisioned-profile lifecycle operation (API 30+/33+).
 */
data class VpnManagerProvisionResult(
    val isSupportedApi: Boolean,
    val action: ProvisionedVpnAction,
    val consentIntent: Intent? = null,
    val sessionKey: String? = null,
    val profileStateSummary: String = "",
    val detail: String = "",
    val error: String? = null
)

/**
 * Result of probing `SSLEngines.exportKeyingMaterial` and `SSLSockets.exportKeyingMaterial` (API 33+).
 */
data class TlsKeyingMaterialResult(
    val isSupportedApi: Boolean,
    val label: String = "",
    val requestedLength: Int = 0,
    val engineResult: String = "",
    val socketResult: String = "",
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
    private var activeIkeSession: IkeSession? = null
    private var activeExtraChildCallback: ChildSessionCallback? = null
    private var activeVcnStatusCallback: Any? = null

    /**
     * Builds and inspects [IkeSaProposal], [ChildSaProposal], [EapSessionConfig],
     * [IkeSessionParams], [TunnelModeChildSessionParams], and all [IkeIdentification] subtypes (API 31+).
     *
     * @param serverHostname VPN gateway hostname.
     * @param localIdentity Local identity value string.
     * @param remoteIdentity Remote FQDN identity string.
     * @param eapMode EAP method to construct inside [EapSessionConfig].
     * @param username Username for MSCHAPv2 or identity for EAP.
     * @param localIdType Selected [IkeIdentificationType] subtype for `setLocalIdentification`.
     */
    fun buildAndInspectIkeParams(
        serverHostname: String = "vpn.example.com",
        localIdentity: String = "client@droidsample.local",
        remoteIdentity: String = "vpn.example.com",
        eapMode: IkeEapMode = IkeEapMode.EAP_MSCHAPV2,
        username: String = "droidsample-user",
        localIdType: IkeIdentificationType = IkeIdentificationType.FQDN
    ): IkeSaInspectionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSaInspectionResult(
                isSupportedApi = false,
                serverHostname = serverHostname,
                localIdentity = localIdentity,
                remoteIdentity = remoteIdentity,
                localIdType = localIdType,
                eapMode = eapMode,
                error = "IKEv2/EAP APIs require Android 12 (API 31+)"
            )
        }
        return buildAndInspectIkeParamsApi31(
            serverHostname = serverHostname,
            localIdentity = localIdentity,
            remoteIdentity = remoteIdentity,
            eapMode = eapMode,
            username = username,
            localIdType = localIdType
        )
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildAndInspectIkeParamsApi31(
        serverHostname: String,
        localIdentity: String,
        remoteIdentity: String,
        eapMode: IkeEapMode,
        username: String,
        localIdType: IkeIdentificationType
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
            val (localIdentification, localIdLabel) = buildIkeIdentification(localIdType, localIdentity)

            val ikeParamsBuilder = IkeSessionParams.Builder()
                .setServerHostname(serverHostname.ifBlank { "vpn.example.com" })
                .setLocalIdentification(localIdentification)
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
            val allIds = inspectAllIkeIdentificationSubtypes(localIdentity)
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
                localIdentity = describeIkeIdentification(ikeParams.localIdentification) ?: localIdLabel,
                remoteIdentity = describeIkeIdentification(ikeParams.remoteIdentification) ?: remoteIdentity,
                localIdType = localIdType,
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
                childCallbackReady = true,
                ipv4IdentificationSummary = ipv4Id.ipv4Address.hostAddress ?: "10.0.0.1",
                allIdentificationsSummary = allIds,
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
                localIdType = localIdType,
                eapMode = eapMode,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildIkeIdentification(
        type: IkeIdentificationType,
        rawValue: String
    ): Pair<IkeIdentification, String> {
        val trimmed = rawValue.trim()
        return when (type) {
            IkeIdentificationType.FQDN -> {
                val fqdn = trimmed.ifBlank { "client@droidsample.local" }
                IkeFqdnIdentification(fqdn) to "FQDN($fqdn)"
            }
            IkeIdentificationType.IPV4_ADDR -> {
                val addr = runCatching { InetAddress.getByName(trimmed) as? Inet4Address }.getOrNull()
                    ?: (InetAddress.getByName("10.0.0.2") as Inet4Address)
                IkeIpv4AddrIdentification(addr) to "IPv4(${addr.hostAddress})"
            }
            IkeIdentificationType.IPV6_ADDR -> {
                val addr = runCatching { InetAddress.getByName(trimmed) as? Inet6Address }.getOrNull()
                    ?: (InetAddress.getByName("2001:db8::2") as Inet6Address)
                IkeIpv6AddrIdentification(addr) to "IPv6(${addr.hostAddress})"
            }
            IkeIdentificationType.KEY_ID -> {
                val keyBytes = trimmed.ifBlank { "droidsample-key-id" }.toByteArray(Charsets.UTF_8)
                IkeKeyIdIdentification(keyBytes) to "KeyId(${keyBytes.size}B)"
            }
            IkeIdentificationType.DER_ASN1_DN -> {
                val dn = runCatching { X500Principal(trimmed) }.getOrElse {
                    X500Principal("CN=DroidSample,O=Example,C=US")
                }
                IkeDerAsn1DnIdentification(dn) to "DN(${dn.name})"
            }
            IkeIdentificationType.RFC822_ADDR -> {
                val rfc = if (trimmed.contains("@")) trimmed else "user@droidsample.local"
                IkeRfc822AddrIdentification(rfc) to "RFC822($rfc)"
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun inspectAllIkeIdentificationSubtypes(seed: String): List<String> {
        val fqdn = IkeFqdnIdentification(seed.ifBlank { "client.droidsample.local" })
        val ipv4 = IkeIpv4AddrIdentification(InetAddress.getByName("10.0.0.1") as Inet4Address)
        val ipv6 = IkeIpv6AddrIdentification(InetAddress.getByName("2001:db8::1") as Inet6Address)
        val keyId = IkeKeyIdIdentification("droidsample-key".toByteArray(Charsets.UTF_8))
        val asn1Dn = IkeDerAsn1DnIdentification(X500Principal("CN=DroidSample,O=Example,C=US"))
        val rfc822 = IkeRfc822AddrIdentification(if (seed.contains("@")) seed else "client@droidsample.local")
        return listOf(fqdn, ipv4, ipv6, keyId, asn1Dn, rfc822).mapNotNull(::describeIkeIdentification)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun describeIkeIdentification(id: IkeIdentification?): String? = when (id) {
        is IkeFqdnIdentification -> "FQDN: ${id.fqdn}"
        is IkeIpv4AddrIdentification -> "IPv4: ${id.ipv4Address.hostAddress}"
        is IkeIpv6AddrIdentification -> "IPv6: ${id.ipv6Address.hostAddress}"
        is IkeKeyIdIdentification -> "KeyId: ${id.keyId.size}B (${String(id.keyId, Charsets.UTF_8)})"
        is IkeDerAsn1DnIdentification -> "DER_ASN1_DN: ${id.derAsn1Dn.name}"
        is IkeRfc822AddrIdentification -> "RFC822: ${id.rfc822Name}"
        else -> id?.toString()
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
        config.eapIdentity.let { parts.add("id=${String(it, Charsets.UTF_8)}") }
        config.eapMsChapV2Config?.let { parts.add("MSCHAPv2(user=${it.username})") }
        config.eapAkaConfig?.let { parts.add("AKA(subId=${it.subId}, appType=${it.appType})") }
        config.eapTtlsConfig?.let { parts.add("TTLS(inner=true)") }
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
     * Exercises [VcnManager.registerVcnStatusCallback], [VcnManager.unregisterVcnStatusCallback],
     * [VcnManager.setVcnConfig], and [VcnManager.clearVcnConfig] on Android 12 (API 31+).
     *
     * Note: `setVcnConfig` and `clearVcnConfig` require carrier privileges (`SecurityException` is
     * caught and surfaced cleanly when running as a standard app).
     *
     * @param action [VcnLifecycleAction] to invoke.
     * @param groupUuidStr Subscription group [UUID] string (defaults to a deterministic sample UUID).
     * @param gatewayName Gateway connection name used when building [VcnConfig].
     * @param wifiSsidFilter Optional Wi-Fi SSID filter for [VcnWifiUnderlyingNetworkTemplate].
     * @param onStatusEvent Callback invoked asynchronously when [VcnManager.VcnStatusCallback] fires.
     */
    fun manageVcnLifecycle(
        action: VcnLifecycleAction,
        groupUuidStr: String = "00000000-0000-4000-8000-000000000001",
        gatewayName: String = "DroidSampleVcnGateway",
        wifiSsidFilter: String = "CarrierWifi",
        onStatusEvent: (Int?, String, String?) -> Unit = { _, _, _ -> },
    ): VcnLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return VcnLifecycleResult(
                isSupportedApi = false,
                action = action,
                subscriptionGroupUuid = groupUuidStr,
                error = "VcnManager lifecycle APIs require Android 12 (API 31+)",
            )
        }
        return manageVcnLifecycleApi31(action, groupUuidStr, gatewayName, wifiSsidFilter, onStatusEvent)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun manageVcnLifecycleApi31(
        action: VcnLifecycleAction,
        groupUuidStr: String,
        gatewayName: String,
        wifiSsidFilter: String,
        onStatusEvent: (Int?, String, String?) -> Unit,
    ): VcnLifecycleResult {
        val vcnManager = appContext.getSystemService(VcnManager::class.java)
            ?: return VcnLifecycleResult(
                isSupportedApi = true,
                action = action,
                subscriptionGroupUuid = groupUuidStr,
                error = "VcnManager system service unavailable",
            )
        val parsedUuid = try {
            ParcelUuid(UUID.fromString(groupUuidStr.trim()))
        } catch (_: Throwable) {
            ParcelUuid(UUID.fromString("00000000-0000-4000-8000-000000000001"))
        }

        return try {
            when (action) {
                VcnLifecycleAction.REGISTER_CALLBACK -> {
                    (activeVcnStatusCallback as? VcnManager.VcnStatusCallback)?.let { existing ->
                        try {
                            vcnManager.unregisterVcnStatusCallback(existing)
                        } catch (_: Throwable) {
                        }
                    }
                    val callback = object : VcnManager.VcnStatusCallback() {
                        override fun onStatusChanged(statusCode: Int) {
                            val label = vcnStatusLabel(statusCode)
                            onStatusEvent(statusCode, label, null)
                        }

                        override fun onGatewayConnectionError(
                            gatewayConnectionName: String,
                            errorCode: Int,
                            detail: Throwable?,
                        ) {
                            val err = "Gateway '$gatewayConnectionName' error=$errorCode (${detail?.message ?: "none"})"
                            onStatusEvent(null, "Gateway Error", err)
                        }
                    }
                    vcnManager.registerVcnStatusCallback(
                        parsedUuid,
                        Executors.newSingleThreadExecutor(),
                        callback,
                    )
                    activeVcnStatusCallback = callback
                    VcnLifecycleResult(
                        isSupportedApi = true,
                        action = action,
                        subscriptionGroupUuid = parsedUuid.toString(),
                        callbackRegistered = true,
                        latestStatusLabel = "Registered (awaiting callback)",
                        detail = "registerVcnStatusCallback($parsedUuid) succeeded",
                    )
                }

                VcnLifecycleAction.UNREGISTER_CALLBACK -> {
                    val existing = activeVcnStatusCallback as? VcnManager.VcnStatusCallback
                    if (existing != null) {
                        vcnManager.unregisterVcnStatusCallback(existing)
                        activeVcnStatusCallback = null
                        VcnLifecycleResult(
                            isSupportedApi = true,
                            action = action,
                            subscriptionGroupUuid = parsedUuid.toString(),
                            callbackRegistered = false,
                            latestStatusLabel = "Unregistered",
                            detail = "unregisterVcnStatusCallback() succeeded",
                        )
                    } else {
                        VcnLifecycleResult(
                            isSupportedApi = true,
                            action = action,
                            subscriptionGroupUuid = parsedUuid.toString(),
                            callbackRegistered = false,
                            latestStatusLabel = "Not Registered",
                            detail = "No active VcnStatusCallback to unregister",
                        )
                    }
                }

                VcnLifecycleAction.SET_CONFIG -> {
                    val vcnConfig = buildSampleVcnConfigApi31(gatewayName, wifiSsidFilter)
                    vcnManager.setVcnConfig(parsedUuid, vcnConfig)
                    VcnLifecycleResult(
                        isSupportedApi = true,
                        action = action,
                        subscriptionGroupUuid = parsedUuid.toString(),
                        callbackRegistered = activeVcnStatusCallback != null,
                        latestStatusLabel = "Config Applied",
                        detail = "setVcnConfig($parsedUuid) succeeded",
                    )
                }

                VcnLifecycleAction.CLEAR_CONFIG -> {
                    vcnManager.clearVcnConfig(parsedUuid)
                    VcnLifecycleResult(
                        isSupportedApi = true,
                        action = action,
                        subscriptionGroupUuid = parsedUuid.toString(),
                        callbackRegistered = activeVcnStatusCallback != null,
                        latestStatusLabel = "Config Cleared",
                        detail = "clearVcnConfig($parsedUuid) succeeded",
                    )
                }
            }
        } catch (t: Throwable) {
            VcnLifecycleResult(
                isSupportedApi = true,
                action = action,
                subscriptionGroupUuid = parsedUuid.toString(),
                callbackRegistered = activeVcnStatusCallback != null,
                error = "${t::class.simpleName}: ${t.message}",
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildSampleVcnConfigApi31(
        gatewayName: String,
        wifiSsidFilter: String,
    ): VcnConfig {
        val cellTemplate = VcnCellUnderlyingNetworkTemplate.Builder()
            .setMetered(VcnUnderlyingNetworkTemplate.MATCH_ANY)
            .setRoaming(VcnUnderlyingNetworkTemplate.MATCH_FORBIDDEN)
            .setInternet(VcnUnderlyingNetworkTemplate.MATCH_REQUIRED)
            .build()
        val wifiTemplate = VcnWifiUnderlyingNetworkTemplate.Builder()
            .setMetered(VcnUnderlyingNetworkTemplate.MATCH_ANY)
            .apply {
                if (wifiSsidFilter.isNotBlank()) {
                    setSsids(setOf(wifiSsidFilter))
                }
            }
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
        val gatewayConfig = VcnGatewayConnectionConfig.Builder(
            gatewayName.ifBlank { "DroidSampleVcnGateway" },
            IkeTunnelConnectionParams(ikeParams, childParams),
        )
            .addExposedCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setVcnUnderlyingNetworkPriorities(listOf(wifiTemplate, cellTemplate))
            .build()
        return VcnConfig.Builder(appContext)
            .addGatewayConnectionConfig(gatewayConfig)
            .build()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun vcnStatusLabel(statusCode: Int): String = when (statusCode) {
        VcnManager.VCN_STATUS_CODE_NOT_CONFIGURED -> "NOT_CONFIGURED"
        VcnManager.VCN_STATUS_CODE_INACTIVE -> "INACTIVE"
        VcnManager.VCN_STATUS_CODE_ACTIVE -> "ACTIVE"
        VcnManager.VCN_STATUS_CODE_SAFE_MODE -> "SAFE_MODE"
        else -> "STATUS($statusCode)"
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
                guidance = "Socket I/O failure (${exception.cause.message ?: exception.message}); check UDP 500/4500."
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
     * Builds and inspects an [Ikev2VpnProfile] using [Ikev2VpnProfile.Builder] (API 30+/33+),
     * reading all profile getters including `presharedKey`, `username`, `password`,
     * `rsaPrivateKey`, `userCert`, and `serverRootCaCert`.
     *
     * @param serverAddr VPN gateway hostname or IP address.
     * @param identity User identity string for IKEv2 authentication.
     * @param psk Pre-shared key string.
     * @param bypassable Whether the VPN allows apps to bypass it.
     * @param metered Whether the VPN connection is marked metered.
     * @param maxMtu Maximum transmission unit in bytes.
     * @param useUsernamePasswordAuth When `true`, configures `setAuthUsernamePassword`; otherwise uses `setAuthPsk`.
     */
    fun buildAndInspectIkev2VpnProfile(
        serverAddr: String = "vpn.example.com",
        identity: String = "client@droidsample.local",
        psk: String = "droidsample-psk",
        bypassable: Boolean = true,
        metered: Boolean = false,
        maxMtu: Int = 1360,
        useUsernamePasswordAuth: Boolean = false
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
            maxMtu = maxMtu,
            useUsernamePasswordAuth = useUsernamePasswordAuth
        )
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun buildAndInspectIkev2VpnProfileApi30(
        serverAddr: String,
        identity: String,
        psk: String,
        bypassable: Boolean,
        metered: Boolean,
        maxMtu: Int,
        useUsernamePasswordAuth: Boolean
    ): Ikev2VpnProfileInspectionResult {
        return try {
            val safeServer = serverAddr.ifBlank { "vpn.example.com" }
            val safeId = identity.ifBlank { "client@droidsample.local" }
            val builder = Ikev2VpnProfile.Builder(safeServer, safeId)
                .apply {
                    if (useUsernamePasswordAuth) {
                        setAuthUsernamePassword(safeId, "sample-pass", null)
                    } else {
                        setAuthPsk(psk.ifBlank { "droidsample-psk" }.toByteArray(Charsets.UTF_8))
                    }
                }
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
            val platformProfile: PlatformVpnProfile = profile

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
            val localRoutesExcluded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                platformProfile.areLocalRoutesExcluded()
            } else {
                false
            }
            val internetValidationReq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                platformProfile.isInternetValidationRequired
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
                authMode = if (useUsernamePasswordAuth) "Username/Password" else "PSK",
                maxMtu = profile.maxMtu,
                isBypassable = profile.isBypassable,
                isMetered = profile.isMetered,
                isAutomaticIpVersionSelectionEnabled = autoIp,
                isAutomaticNattKeepaliveTimerEnabled = autoNatt,
                allowedAlgorithmsCount = profile.allowedAlgorithms.size,
                hasTunnelConnectionParams = hasTunnelParams,
                proxySummary = profile.proxyInfo?.let { "${it.host}:${it.port}" } ?: "None",
                presharedKeyLength = profile.presharedKey?.size,
                username = profile.username,
                hasPassword = !profile.password.isNullOrEmpty(),
                hasRsaPrivateKey = profile.rsaPrivateKey != null,
                hasUserCert = profile.userCert != null,
                hasServerRootCaCert = profile.serverRootCaCert != null,
                platformType = platformProfile.type,
                platformTypeString = platformProfile.typeString,
                areLocalRoutesExcluded = localRoutesExcluded,
                isInternetValidationRequired = internetValidationReq,
            )
        } catch (t: Throwable) {
            Ikev2VpnProfileInspectionResult(
                isSupportedApi = true,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Creates a diagnostic [IkeSessionCallback] (API 31+) that reports [IkeSessionConfiguration]
     * connection info, remote vendor/app metadata, extension flags (MOBIKE/Fragmentation),
     * and EAP info (API 33+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    fun createDiagnosticIkeSessionCallback(
        onEvent: (String) -> Unit
    ): IkeSessionCallback = object : IkeSessionCallback {
        override fun onOpened(sessionConfiguration: IkeSessionConfiguration) {
            val connInfo = sessionConfiguration.ikeSessionConnectionInfo
            val mobike = sessionConfiguration.isIkeExtensionEnabled(IkeSessionConfiguration.EXTENSION_TYPE_MOBIKE)
            val frag = sessionConfiguration.isIkeExtensionEnabled(IkeSessionConfiguration.EXTENSION_TYPE_FRAGMENTATION)
            val eapMethod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sessionConfiguration.eapInfo?.eapMethodType?.toString() ?: "none"
            } else {
                "n/a"
            }
            onEvent(
                "IkeSession opened: local=${connInfo.localAddress.hostAddress}, " +
                    "remote=${connInfo.remoteAddress.hostAddress}, mobike=$mobike, frag=$frag, " +
                    "appVer=${sessionConfiguration.remoteApplicationVersion}, " +
                    "vendors=${sessionConfiguration.remoteVendorIds.size}, eap=$eapMethod"
            )
        }

        override fun onClosed() {
            onEvent("IkeSession closed")
        }

        override fun onClosedWithException(exception: IkeException) {
            val diag = diagnoseIkeException(exception)
            onEvent("IkeSession closedWithException: ${diag.codeName}")
        }

        override fun onError(exception: IkeException) {
            val diag = diagnoseIkeException(exception)
            onEvent("IkeSession error: ${diag.codeName}")
        }
    }

    /**
     * Validates and previews the [IkeSessionParams], [TunnelModeChildSessionParams],
     * [IkeSessionCallback], and [ChildSessionCallback] inputs required to construct an [IkeSession] (API 31+)
     * without opening a live socket.
     *
     * @param serverHostname VPN gateway hostname.
     * @param localIdentity Local identity string.
     * @param remoteIdentity Remote FQDN identity string.
     * @param localIdType Selected [IkeIdentificationType] subtype.
     */
    fun previewIkeSessionBuilder(
        serverHostname: String = "vpn.example.com",
        localIdentity: String = "client@droidsample.local",
        remoteIdentity: String = "vpn.example.com",
        localIdType: IkeIdentificationType = IkeIdentificationType.FQDN
    ): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession requires Android 12 (API 31+)"
            )
        }
        return previewIkeSessionBuilderApi31(serverHostname, localIdentity, remoteIdentity, localIdType)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun previewIkeSessionBuilderApi31(
        serverHostname: String,
        localIdentity: String,
        remoteIdentity: String,
        localIdType: IkeIdentificationType
    ): IkeSessionLifecycleResult {
        return runCatching {
            val (ikeParams, childParams) = buildPskIkeAndChildParams(
                serverHostname = serverHostname,
                localIdentity = localIdentity,
                remoteIdentity = remoteIdentity,
                localIdType = localIdType
            )
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Preview Ready",
                previewSummary = "IkeSession(host=${ikeParams.serverHostname}, " +
                    "localId=${describeIkeIdentification(ikeParams.localIdentification)}, " +
                    "proposals=${ikeParams.ikeSaProposals.size}, " +
                    "childReqs=${childParams.configurationRequests.size})"
            )
        }.getOrElse {
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Preview Error",
                error = "${it::class.simpleName}: ${it.message}"
            )
        }
    }

    /**
     * Instantiates and starts an [IkeSession] (API 31+) with diagnostic [IkeSessionCallback]
     * and [ChildSessionCallback] listeners.
     *
     * @param serverHostname VPN gateway hostname.
     * @param localIdentity Local identity string.
     * @param remoteIdentity Remote FQDN identity string.
     * @param localIdType Selected [IkeIdentificationType] subtype.
     * @param executor Executor for IKE and Child session callbacks.
     * @param onEvent Callback receiving asynchronous session lifecycle events.
     */
    fun startIkeSession(
        serverHostname: String = "vpn.example.com",
        localIdentity: String = "client@droidsample.local",
        remoteIdentity: String = "vpn.example.com",
        localIdType: IkeIdentificationType = IkeIdentificationType.FQDN,
        executor: Executor,
        onEvent: (String) -> Unit
    ): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession requires Android 12 (API 31+)"
            )
        }
        return startIkeSessionApi31(serverHostname, localIdentity, remoteIdentity, localIdType, executor, onEvent)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun startIkeSessionApi31(
        serverHostname: String,
        localIdentity: String,
        remoteIdentity: String,
        localIdType: IkeIdentificationType,
        executor: Executor,
        onEvent: (String) -> Unit
    ): IkeSessionLifecycleResult {
        closeOrKillIkeSession(forceKill = true)
        return runCatching {
            val (ikeParams, childParams) = buildPskIkeAndChildParams(
                serverHostname = serverHostname,
                localIdentity = localIdentity,
                remoteIdentity = remoteIdentity,
                localIdType = localIdType
            )
            val ikeCb = createDiagnosticIkeSessionCallback(onEvent)
            val childCb = createDiagnosticChildSessionCallback(onEvent)
            val session = IkeSession(appContext, ikeParams, childParams, executor, ikeCb, childCb)
            activeIkeSession = session
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Started",
                previewSummary = "IkeSession started for ${ikeParams.serverHostname}",
                dumpOutput = dumpIkeSessionIfSupported(session)
            )
        }.getOrElse {
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Start Failed",
                error = "${it::class.simpleName}: ${it.message}"
            )
        }
    }

    /**
     * Opens a secondary Child SA on the active [IkeSession] via [IkeSession.openChildSession] (API 31+).
     */
    fun openAdditionalIkeChildSession(onEvent: (String) -> Unit): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession.openChildSession requires API 31+"
            )
        }
        val session = activeIkeSession ?: return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "Idle",
            error = "No active IkeSession; start one first"
        )
        return runCatching {
            val childProposal = ChildSaProposal.Builder()
                .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
                .build()
            val childParams = TunnelModeChildSessionParams.Builder()
                .addChildSaProposal(childProposal)
                .addInternalAddressRequest(OsConstants.AF_INET)
                .build()
            val cb = createDiagnosticChildSessionCallback(onEvent)
            activeExtraChildCallback = cb
            session.openChildSession(childParams, cb)
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Child Requested",
                previewSummary = "openChildSession() invoked on active IkeSession"
            )
        }.getOrElse {
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Child Open Failed",
                error = "${it::class.simpleName}: ${it.message}"
            )
        }
    }

    /**
     * Closes the secondary Child SA via [IkeSession.closeChildSession] (API 31+).
     */
    fun closeAdditionalIkeChildSession(): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession.closeChildSession requires API 31+"
            )
        }
        val session = activeIkeSession ?: return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "Idle",
            error = "No active IkeSession"
        )
        val cb = activeExtraChildCallback ?: return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "No Extra Child",
            error = "No secondary ChildSessionCallback opened"
        )
        return runCatching {
            session.closeChildSession(cb)
            activeExtraChildCallback = null
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Child Closed",
                previewSummary = "closeChildSession() invoked"
            )
        }.getOrElse {
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Child Close Failed",
                error = "${it::class.simpleName}: ${it.message}"
            )
        }
    }

    /**
     * Dumps diagnostic state from the active [IkeSession] via [IkeSession.dump] (API 35+).
     */
    fun dumpActiveIkeSession(): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession requires API 31+"
            )
        }
        val session = activeIkeSession ?: return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "Idle",
            error = "No active IkeSession"
        )
        val dumpStr = dumpIkeSessionIfSupported(session)
        return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "Dumped",
            previewSummary = "IkeSession.dump() completed",
            dumpOutput = dumpStr
        )
    }

    /**
     * Gracefully closes ([IkeSession.close]) or forcefully terminates ([IkeSession.kill])
     * the active [IkeSession] (API 31+).
     */
    fun closeOrKillIkeSession(forceKill: Boolean = false): IkeSessionLifecycleResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return IkeSessionLifecycleResult(
                isSupportedApi = false,
                state = "Unsupported",
                error = "IkeSession requires API 31+"
            )
        }
        val session = activeIkeSession ?: return IkeSessionLifecycleResult(
            isSupportedApi = true,
            state = "Idle",
            previewSummary = "No active IkeSession"
        )
        activeIkeSession = null
        activeExtraChildCallback = null
        return runCatching {
            if (forceKill) {
                session.kill()
                IkeSessionLifecycleResult(
                    isSupportedApi = true,
                    state = "Killed",
                    previewSummary = "IkeSession.kill() completed"
                )
            } else {
                session.close()
                IkeSessionLifecycleResult(
                    isSupportedApi = true,
                    state = "Closed",
                    previewSummary = "IkeSession.close() completed"
                )
            }
        }.getOrElse {
            IkeSessionLifecycleResult(
                isSupportedApi = true,
                state = "Close Error",
                error = "${it::class.simpleName}: ${it.message}"
            )
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildPskIkeAndChildParams(
        serverHostname: String,
        localIdentity: String,
        remoteIdentity: String,
        localIdType: IkeIdentificationType
    ): Pair<IkeSessionParams, TunnelModeChildSessionParams> {
        val ikeProposal = IkeSaProposal.Builder()
            .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
            .addPseudorandomFunction(SaProposal.PSEUDORANDOM_FUNCTION_SHA2_256)
            .addDhGroup(SaProposal.DH_GROUP_2048_BIT_MODP)
            .build()
        val childProposal = ChildSaProposal.Builder()
            .addEncryptionAlgorithm(SaProposal.ENCRYPTION_ALGORITHM_AES_GCM_16, SaProposal.KEY_LEN_AES_256)
            .build()
        val (localId, _) = buildIkeIdentification(localIdType, localIdentity)
        val ikeParams = IkeSessionParams.Builder()
            .setServerHostname(serverHostname.ifBlank { "vpn.example.com" })
            .setLocalIdentification(localId)
            .setRemoteIdentification(IkeFqdnIdentification(remoteIdentity.ifBlank { "vpn.example.com" }))
            .addIkeSaProposal(ikeProposal)
            .setAuthPsk("droidsample-ike-psk".toByteArray(Charsets.UTF_8))
            .addIkeOption(IkeSessionParams.IKE_OPTION_MOBIKE)
            .build()
        val childParams = TunnelModeChildSessionParams.Builder()
            .addChildSaProposal(childProposal)
            .addInternalAddressRequest(OsConstants.AF_INET)
            .build()
        return ikeParams to childParams
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun dumpIkeSessionIfSupported(session: IkeSession): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return "IkeSession.dump(PrintWriter) requires API 35+"
        }
        return runCatching {
            val sw = StringWriter()
            session.dump(PrintWriter(sw))
            sw.toString().ifBlank { "(empty IkeSession dump)" }
        }.getOrElse { "dump() failed: ${it::class.simpleName}: ${it.message}" }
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

    /**
     * Exercises [IpSecManager], [IpSecTransform.Builder], [IpSecAlgorithm], and [IpSecTransform]
     * transport-mode lifecycle (API 28+, with API 35+ [IpSecTransform.requestIpSecTransformState]).
     *
     * @param destinationIp Target IPv4/IPv6 address for SPI allocation and transform binding.
     * @param useAuthenticatedEncryption When `true`, uses [IpSecAlgorithm.AUTH_CRYPT_AES_GCM] via
     * `setAuthenticatedEncryption`; otherwise configures separate `setEncryption` and `setAuthentication`.
     * @param executor Executor used for [IpSecTransform.requestIpSecTransformState] on API 35+.
     * @param onTransformState Async callback receiving the [IpSecTransformState] summary on API 35+.
     */
    fun runIpSecTransformLifecycleLab(
        destinationIp: String = "127.0.0.1",
        useAuthenticatedEncryption: Boolean = true,
        executor: Executor,
        onTransformState: (String) -> Unit
    ): IpSecTransformLabResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return IpSecTransformLabResult(
                isSupportedApi = false,
                destinationIp = destinationIp,
                error = "IpSecManager & IpSecTransform require Android 9 (API 28+)"
            )
        }
        return runIpSecTransformLifecycleLabApi28(
            destinationIp = destinationIp,
            useAuthenticatedEncryption = useAuthenticatedEncryption,
            executor = executor,
            onTransformState = onTransformState
        )
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun runIpSecTransformLifecycleLabApi28(
        destinationIp: String,
        useAuthenticatedEncryption: Boolean,
        executor: Executor,
        onTransformState: (String) -> Unit
    ): IpSecTransformLabResult {
        val ipSecManager = appContext.getSystemService(Context.IPSEC_SERVICE) as? IpSecManager
            ?: return IpSecTransformLabResult(
                isSupportedApi = true,
                destinationIp = destinationIp,
                error = "IpSecManager system service unavailable"
            )

        val supportedAlgos = runCatching {
            IpSecAlgorithm.getSupportedAlgorithms().sorted()
        }.getOrDefault(emptyList())

        val safeIp = destinationIp.ifBlank { "127.0.0.1" }
        var spi: IpSecManager.SecurityParameterIndex? = null
        var encapSocket: IpSecManager.UdpEncapsulationSocket? = null
        var transform: IpSecTransform? = null
        val socket = DatagramSocket()

        return try {
            val destAddr = InetAddress.getByName(safeIp)
            spi = ipSecManager.allocateSecurityParameterIndex(destAddr)
            encapSocket = ipSecManager.openUdpEncapsulationSocket()

            val builder = IpSecTransform.Builder(appContext)
                .setIpv4Encapsulation(encapSocket, 4500)

            if (useAuthenticatedEncryption) {
                val aeadKey = ByteArray(20) { idx -> (idx + 1).toByte() }
                val aeadAlgo = IpSecAlgorithm(IpSecAlgorithm.AUTH_CRYPT_AES_GCM, aeadKey, 128)
                builder.setAuthenticatedEncryption(aeadAlgo)
            } else {
                val encKey = ByteArray(16) { idx -> (idx + 1).toByte() }
                val authKey = ByteArray(32) { idx -> (idx + 17).toByte() }
                builder.setEncryption(IpSecAlgorithm(IpSecAlgorithm.CRYPT_AES_CBC, encKey))
                builder.setAuthentication(IpSecAlgorithm(IpSecAlgorithm.AUTH_HMAC_SHA256, authKey, 128))
            }

            transform = builder.buildTransportModeTransform(destAddr, spi)

            val outStatus = runCatching {
                ipSecManager.applyTransportModeTransform(socket, IpSecManager.DIRECTION_OUT, transform)
                "Applied DIRECTION_OUT"
            }.getOrElse { "DIRECTION_OUT: ${it::class.simpleName} (${it.message})" }

            val inStatus = runCatching {
                ipSecManager.applyTransportModeTransform(socket, IpSecManager.DIRECTION_IN, transform)
                "Applied DIRECTION_IN"
            }.getOrElse { "DIRECTION_IN: ${it::class.simpleName} (${it.message})" }

            val stateStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                requestTransformStateApi35(transform, executor, onTransformState)
                "Requested IpSecTransformState (API 35+)"
            } else {
                "IpSecTransformState requires API 35+"
            }

            val removeStatus = runCatching {
                ipSecManager.removeTransportModeTransforms(socket)
                "Removed transport transforms"
            }.getOrElse { "Remove: ${it::class.simpleName} (${it.message})" }

            IpSecTransformLabResult(
                isSupportedApi = true,
                destinationIp = safeIp,
                allocatedSpi = spi.spi,
                supportedAlgorithms = supportedAlgos,
                transformBuilt = true,
                appliedOutStatus = outStatus,
                appliedInStatus = inStatus,
                removedStatus = removeStatus,
                stateQueryStatus = stateStatus
            )
        } catch (t: Throwable) {
            IpSecTransformLabResult(
                isSupportedApi = true,
                destinationIp = safeIp,
                allocatedSpi = spi?.spi,
                supportedAlgorithms = supportedAlgos,
                error = "${t::class.simpleName}: ${t.message}"
            )
        } finally {
            runCatching { ipSecManager.removeTransportModeTransforms(socket) }
            runCatching { transform?.close() }
            runCatching { spi?.close() }
            runCatching { encapSocket?.close() }
            runCatching { socket.close() }
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun requestTransformStateApi35(
        transform: IpSecTransform,
        executor: Executor,
        onTransformState: (String) -> Unit
    ) {
        runCatching {
            transform.requestIpSecTransformState(
                executor,
                object : OutcomeReceiver<IpSecTransformState, RuntimeException> {
                    override fun onResult(result: IpSecTransformState) {
                        onTransformState(
                            "IpSecTransformState: bytes=${result.byteCount}, pkts=${result.packetCount}, " +
                                "txSeq=${result.txHighestSequenceNumber}, rxSeq=${result.rxHighestSequenceNumber}"
                        )
                    }

                    override fun onError(error: RuntimeException) {
                        onTransformState("IpSecTransformState error: ${error.message}")
                    }
                }
            )
        }.onFailure { t ->
            onTransformState("requestIpSecTransformState failed: ${t::class.simpleName}: ${t.message}")
        }
    }

    /**
     * Executes a [VpnManager] provisioned-profile lifecycle operation (`provisionVpnProfile`,
     * `startProvisionedVpnProfile`, `startProvisionedVpnProfileSession`, `stopProvisionedVpnProfile`,
     * `deleteProvisionedVpnProfile`, and `getProvisionedVpnProfileState`) on API 30+/33+.
     *
     * @param action The [ProvisionedVpnAction] to execute.
     * @param serverAddr VPN gateway hostname for provisioning.
     * @param identity User identity string for provisioning.
     * @param psk Pre-shared key for provisioning.
     */
    fun manageProvisionedVpnProfile(
        action: ProvisionedVpnAction,
        serverAddr: String = "vpn.example.com",
        identity: String = "client@droidsample.local",
        psk: String = "droidsample-psk"
    ): VpnManagerProvisionResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return VpnManagerProvisionResult(
                isSupportedApi = false,
                action = action,
                error = "VpnManager requires Android 11 (API 30+)"
            )
        }
        return manageProvisionedVpnProfileApi30(action, serverAddr, identity, psk)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun manageProvisionedVpnProfileApi30(
        action: ProvisionedVpnAction,
        serverAddr: String,
        identity: String,
        psk: String
    ): VpnManagerProvisionResult {
        val vpnManager = appContext.getSystemService(Context.VPN_MANAGEMENT_SERVICE) as? VpnManager
            ?: return VpnManagerProvisionResult(
                isSupportedApi = true,
                action = action,
                error = "VpnManager system service unavailable"
            )

        return try {
            when (action) {
                ProvisionedVpnAction.PROVISION -> {
                    val profile = Ikev2VpnProfile.Builder(
                        serverAddr.ifBlank { "vpn.example.com" },
                        identity.ifBlank { "client@droidsample.local" }
                    )
                        .setAuthPsk(psk.ifBlank { "droidsample-psk" }.toByteArray(Charsets.UTF_8))
                        .setBypassable(true)
                        .build()
                    val consent = vpnManager.provisionVpnProfile(profile)
                    VpnManagerProvisionResult(
                        isSupportedApi = true,
                        action = action,
                        consentIntent = consent,
                        detail = if (consent != null) {
                            "provisionVpnProfile returned consent Intent"
                        } else {
                            "provisionVpnProfile succeeded (already consented)"
                        }
                    )
                }

                ProvisionedVpnAction.START -> {
                    @Suppress("DEPRECATION")
                    vpnManager.startProvisionedVpnProfile()
                    VpnManagerProvisionResult(
                        isSupportedApi = true,
                        action = action,
                        detail = "startProvisionedVpnProfile() invoked"
                    )
                }

                ProvisionedVpnAction.START_SESSION -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        VpnManagerProvisionResult(
                            isSupportedApi = true,
                            action = action,
                            error = "startProvisionedVpnProfileSession requires Android 13 (API 33+)"
                        )
                    } else {
                        val key = vpnManager.startProvisionedVpnProfileSession()
                        VpnManagerProvisionResult(
                            isSupportedApi = true,
                            action = action,
                            sessionKey = key,
                            detail = "startProvisionedVpnProfileSession() -> sessionKey=$key"
                        )
                    }
                }

                ProvisionedVpnAction.STOP -> {
                    vpnManager.stopProvisionedVpnProfile()
                    VpnManagerProvisionResult(
                        isSupportedApi = true,
                        action = action,
                        detail = "stopProvisionedVpnProfile() invoked"
                    )
                }

                ProvisionedVpnAction.DELETE -> {
                    vpnManager.deleteProvisionedVpnProfile()
                    VpnManagerProvisionResult(
                        isSupportedApi = true,
                        action = action,
                        detail = "deleteProvisionedVpnProfile() invoked"
                    )
                }

                ProvisionedVpnAction.INSPECT_STATE -> {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        VpnManagerProvisionResult(
                            isSupportedApi = true,
                            action = action,
                            error = "getProvisionedVpnProfileState requires Android 13 (API 33+)"
                        )
                    } else {
                        val state = vpnManager.getProvisionedVpnProfileState()
                        val summary = if (state == null) {
                            "No provisioned VPN profile state"
                        } else {
                            "state=${state.state}, sessionId=${state.sessionId}, alwaysOn=${state.isAlwaysOn}, lockdown=${state.isLockdownEnabled}"
                        }
                        VpnManagerProvisionResult(
                            isSupportedApi = true,
                            action = action,
                            profileStateSummary = summary,
                            detail = summary
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            VpnManagerProvisionResult(
                isSupportedApi = true,
                action = action,
                error = "${t::class.simpleName}: ${t.message}"
            )
        }
    }

    /**
     * Probes `SSLEngines.exportKeyingMaterial` and `SSLSockets.exportKeyingMaterial` (API 33+,
     * RFC 5705 TLS keying material exporters).
     *
     * @param label Exporter label string (e.g. `"EXPERIMENTAL-DroidSample"`).
     * @param length Number of bytes to export.
     */
    fun exportTlsKeyingMaterial(
        label: String = "EXPERIMENTAL-DroidSample",
        length: Int = 32
    ): TlsKeyingMaterialResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return TlsKeyingMaterialResult(
                isSupportedApi = false,
                label = label,
                requestedLength = length,
                error = "exportKeyingMaterial requires Android 13 (API 33+)"
            )
        }
        return exportTlsKeyingMaterialApi33(
            label = label.ifBlank { "EXPERIMENTAL-DroidSample" },
            length = length.coerceIn(1, 128)
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun exportTlsKeyingMaterialApi33(label: String, length: Int): TlsKeyingMaterialResult {
        return try {
            val sslContext = SSLContext.getDefault()
            val engine = sslContext.createSSLEngine("example.com", 443)
            val contextBytes = "droidsample-ctx".toByteArray(Charsets.UTF_8)

            val engineRes = runCatching {
                val bytes = SSLEngines.exportKeyingMaterial(engine, label, contextBytes, length)
                if (bytes == null) "null (handshake not completed)"
                else "${bytes.size} bytes exported"
            }.getOrElse { "${it::class.simpleName}: ${it.message}" }

            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val socket = factory.createSocket() as SSLSocket
            val socketRes = try {
                runCatching {
                    val bytes = SSLSockets.exportKeyingMaterial(socket, label, contextBytes, length)
                    if (bytes == null) "null (handshake not completed)"
                    else "${bytes.size} bytes exported"
                }.getOrElse { "${it::class.simpleName}: ${it.message}" }
            } finally {
                runCatching { socket.close() }
            }

            TlsKeyingMaterialResult(
                isSupportedApi = true,
                label = label,
                requestedLength = length,
                engineResult = engineRes,
                socketResult = socketRes
            )
        } catch (t: Throwable) {
            TlsKeyingMaterialResult(
                isSupportedApi = true,
                label = label,
                requestedLength = length,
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
