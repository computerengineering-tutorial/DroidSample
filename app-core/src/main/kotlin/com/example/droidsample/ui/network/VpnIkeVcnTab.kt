package com.example.droidsample.ui.network

import android.app.Activity
import android.net.ipsec.ike.exceptions.IkeProtocolException
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import com.example.droidsample.network.DroidVpnService
import com.example.droidsample.network.IkeEapMode
import com.example.droidsample.network.IkeExceptionDiagnostic
import com.example.droidsample.network.IkeIdentificationType
import com.example.droidsample.network.IkeSessionLifecycleResult
import com.example.droidsample.network.IkeVpnAndVcnLab
import com.example.droidsample.network.IpSecTransformLabResult
import com.example.droidsample.network.ProvisionedVpnAction
import com.example.droidsample.network.TlsKeyingMaterialResult
import com.example.droidsample.network.VcnLifecycleAction
import com.example.droidsample.network.VcnLifecycleResult
import com.example.droidsample.network.VpnManagerProvisionResult
import com.example.droidsample.network.VpnTunnelStatus
import com.example.droidsample.theme.DroidSpacing
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricCard
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab exercising Android's IKEv2/IPsec (`android.net.ipsec.ike`),
 * EAP (`android.net.eap`), Virtual Carrier Network (`android.net.vcn`),
 * and TLS/ALPN (`android.net.ssl`) APIs via [IkeVpnAndVcnLab].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VpnIkeVcnTab(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lab = remember(context) { IkeVpnAndVcnLab(context) }

    var serverHost by remember { mutableStateOf("vpn.example.com") }
    var localId by remember { mutableStateOf("client@droidsample.local") }
    var remoteId by remember { mutableStateOf("vpn.example.com") }
    var eapUser by remember { mutableStateOf("droidsample-user") }
    var selectedEapMode by remember { mutableStateOf(IkeEapMode.EAP_MSCHAPV2) }
    var selectedIdType by remember { mutableStateOf(IkeIdentificationType.FQDN) }

    var ikeResult by remember {
        mutableStateOf(lab.buildAndInspectIkeParams(serverHost, localId, remoteId, selectedEapMode, eapUser, selectedIdType))
    }
    var ikeSessionResult by remember {
        mutableStateOf<IkeSessionLifecycleResult?>(lab.previewIkeSessionBuilder(serverHost, localId, remoteId, selectedIdType))
    }
    val ikeSessionEvents = remember { mutableStateListOf<String>() }

    DisposableEffect(lab) { onDispose { lab.closeOrKillIkeSession(forceKill = true) } }

    var vcnGatewayName by remember { mutableStateOf("DroidSampleVcnGateway") }
    var vcnWifiSsid by remember { mutableStateOf("CarrierWifi") }
    var vcnResult by remember { mutableStateOf(lab.inspectVcnConfigAndManager(vcnGatewayName, vcnWifiSsid)) }
    var vcnGroupUuidInput by remember { mutableStateOf("00000000-0000-4000-8000-000000000001") }
    var vcnLifecycleResult by remember { mutableStateOf<VcnLifecycleResult?>(null) }
    val vcnCallbackEvents = remember { mutableStateListOf<String>() }

    var selectedErrorCode by remember {
        mutableIntStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED else 24)
    }
    var exceptionDiag by remember { mutableStateOf(lab.diagnoseIkeProtocolError(selectedErrorCode)) }
    var runtimeExceptionDiag by remember { mutableStateOf<IkeExceptionDiagnostic?>(null) }

    var alpnInput by remember { mutableStateOf("h2,http/1.1") }
    var sslResult by remember { mutableStateOf(lab.probeSslCapabilities(listOf("h2", "http/1.1"))) }
    var keyingMaterialResult by remember { mutableStateOf<TlsKeyingMaterialResult?>(null) }

    var ipSecUseAead by remember { mutableStateOf(true) }
    var ipSecResult by remember { mutableStateOf<IpSecTransformLabResult?>(null) }
    var ipSecAsyncState by remember { mutableStateOf<String?>(null) }

    var vpnManagerResult by remember { mutableStateOf<VpnManagerProvisionResult?>(null) }

    val vpnStatus: VpnTunnelStatus by DroidVpnService.statusFlow.collectAsState()
    var vpnSessionInput by remember { mutableStateOf("DroidSampleVPN") }
    var vpnMtuInput by remember { mutableStateOf("1400") }
    var vpnAllowBypass by remember { mutableStateOf(true) }
    var vpnDisallowSelf by remember { mutableStateOf(false) }
    var vpnBindUnderlying by remember { mutableStateOf(true) }
    var vpnConsentNote by remember { mutableStateOf<String?>(null) }

    val startDroidVpn = {
        DroidVpnService.startTunnel(
            context = context,
            sessionName = vpnSessionInput,
            mtu = vpnMtuInput.toIntOrNull() ?: 1400,
            allowBypass = vpnAllowBypass,
            disallowedPackage = if (vpnDisallowSelf) context.packageName else null,
            httpProxyHost = "proxy.droidsample.local",
            httpProxyPort = 8080,
            bindUnderlyingNetworks = vpnBindUnderlying,
        )
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vpnConsentNote = "VPN consent granted; starting tunnel..."
            startDroidVpn()
        } else {
            vpnConsentNote = "VPN consent denied by user"
        }
    }

    var profileBypassable by remember { mutableStateOf(true) }
    var profileMetered by remember { mutableStateOf(false) }
    var profileUseUserPass by remember { mutableStateOf(false) }
    var ikev2ProfileResult by remember {
        mutableStateOf(lab.buildAndInspectIkev2VpnProfile(serverHost, localId, bypassable = profileBypassable, metered = profileMetered, useUsernamePasswordAuth = profileUseUserPass))
    }

    LabTabPage(modifier = modifier) {
        item {
            LabMetricCard(
                title = "VPN, IKEv2 & VCN Overview",
                metrics = listOf(
                    LabMetric("TUN Tunnel", if (vpnStatus.isRunning) "Active" else "Stopped", Icons.Default.VpnLock, if (vpnStatus.isRunning) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("IKEv2 Session", ikeSessionResult?.state ?: "Idle", Icons.Default.Shield, LabTone.INFO),
                    LabMetric("VCN Service", if (vcnResult.isVcnServiceAvailable) "Available" else "Unavailable", Icons.Default.SimCard, if (vcnResult.isVcnServiceAvailable) LabTone.SUCCESS else LabTone.NEUTRAL),
                    LabMetric("SSL / ALPN", sslResult.defaultProtocol, Icons.Default.Lock, LabTone.PRIMARY),
                ),
                columns = 2,
            )
        }

        item {
            LabSectionCard(
                title = "VpnService TUN & Ikev2VpnProfile",
                icon = Icons.Default.VpnLock,
                badge = { LabStatusBadge(if (vpnStatus.isRunning) "TUN UP" else "TUN DOWN", tone = if (vpnStatus.isRunning) LabTone.SUCCESS else LabTone.NEUTRAL) },
            ) {
                LabTextField(value = vpnSessionInput, onValueChange = { vpnSessionInput = it }, label = "VPN Session Name")
                LabTextField(value = vpnMtuInput, onValueChange = { vpnMtuInput = it }, label = "TUN MTU (1280-1500)", monospace = true)
                ToggleChips(
                    listOf(
                        Triple("allowBypass", vpnAllowBypass) { vpnAllowBypass = !vpnAllowBypass },
                        Triple("disallowSelf", vpnDisallowSelf) { vpnDisallowSelf = !vpnDisallowSelf },
                        Triple("underlyingNets", vpnBindUnderlying) { vpnBindUnderlying = !vpnBindUnderlying },
                    ),
                )
                LabActionRow(
                    listOf(
                        LabAction("Start VpnService TUN", {
                            val prepareIntent = DroidVpnService.prepareVpn(context)
                            if (prepareIntent != null) {
                                vpnConsentNote = "Requesting VpnService.prepare() consent..."
                                vpnPrepareLauncher.launch(prepareIntent)
                            } else {
                                vpnConsentNote = null
                                startDroidVpn()
                            }
                        }),
                        LabAction("Stop TUN", { DroidVpnService.stopTunnel(context) }, style = LabActionStyle.OUTLINED),
                    ),
                )
                vpnConsentNote?.let { LabBanner(message = it, tone = LabTone.INFO) }
                LabKeyValueList(
                    "TUN Active" to vpnStatus.isRunning.toString(),
                    "Session / MTU" to "${vpnStatus.sessionName} (${vpnStatus.mtu} B)",
                    "TUN FD" to (vpnStatus.tunFd?.toString() ?: "None"),
                    "Local / DNS" to "${vpnStatus.localAddress} / ${vpnStatus.dnsServer}",
                    "protect(socket)" to vpnStatus.protectedSocketOk.toString(),
                    "AlwaysOn / Lockdown" to "${vpnStatus.isAlwaysOn} / ${vpnStatus.isLockdownEnabled}",
                    "Bypass / Filter" to "${vpnStatus.bypassAllowed} / ${vpnStatus.appFilterMode}",
                    "HTTP Proxy" to vpnStatus.httpProxySummary,
                    "Last Event" to vpnStatus.lastEvent,
                    monospace = true,
                )

                HorizontalDivider()
                ToggleChips(
                    listOf(
                        Triple("Bypassable", profileBypassable) { profileBypassable = !profileBypassable },
                        Triple("Metered", profileMetered) { profileMetered = !profileMetered },
                        Triple(if (profileUseUserPass) "Auth: User/Pass" else "Auth: PSK", profileUseUserPass) { profileUseUserPass = !profileUseUserPass },
                    ),
                )
                OutlinedButton(
                    onClick = {
                        ikev2ProfileResult = lab.buildAndInspectIkev2VpnProfile(
                            serverAddr = serverHost,
                            identity = localId,
                            bypassable = profileBypassable,
                            metered = profileMetered,
                            maxMtu = vpnMtuInput.toIntOrNull() ?: 1360,
                            useUsernamePasswordAuth = profileUseUserPass,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Build & Inspect Ikev2VpnProfile") }

                if (ikev2ProfileResult.error != null) {
                    LabBanner(message = ikev2ProfileResult.error.orEmpty(), tone = LabTone.ERROR)
                } else {
                    LabKeyValueList(
                        "API Supported / TunnelParams" to "${ikev2ProfileResult.isSupportedApi} / ${ikev2ProfileResult.hasTunnelConnectionParams}",
                        "Profile Server / Mode" to "${ikev2ProfileResult.serverAddr} (${ikev2ProfileResult.authMode})",
                        "Profile MTU / Algos" to "${ikev2ProfileResult.maxMtu} / ${ikev2ProfileResult.allowedAlgorithmsCount}",
                        "Profile Proxy" to ikev2ProfileResult.proxySummary,
                        "Auto IP / NAT-T" to "${ikev2ProfileResult.isAutomaticIpVersionSelectionEnabled} / ${ikev2ProfileResult.isAutomaticNattKeepaliveTimerEnabled}",
                        "Platform Type" to "${ikev2ProfileResult.platformTypeString.ifBlank { "-" }} (code=${ikev2ProfileResult.platformType})",
                        "LocalRoutesExcl / NetVal" to "${ikev2ProfileResult.areLocalRoutesExcluded} / ${ikev2ProfileResult.isInternetValidationRequired}",
                        "PSK / User / Pass" to "psk=${ikev2ProfileResult.presharedKeyLength ?: "-"}B, user=${ikev2ProfileResult.username ?: "-"}, hasPass=${ikev2ProfileResult.hasPassword}",
                        "Keys/Certs (RSA/User/CA)" to "${ikev2ProfileResult.hasRsaPrivateKey} / ${ikev2ProfileResult.hasUserCert} / ${ikev2ProfileResult.hasServerRootCaCert}",
                        monospace = true,
                    )
                }

                HorizontalDivider()
                Text("VpnManager Provisioned Profile (API 30+/33+)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                LabActionRow(
                    ProvisionedVpnAction.entries.map { action ->
                        LabAction(action.label, {
                            val res = lab.manageProvisionedVpnProfile(action, serverHost, localId)
                            vpnManagerResult = res
                            res.consentIntent?.let { vpnPrepareLauncher.launch(it) }
                        }, style = LabActionStyle.OUTLINED)
                    },
                )
                vpnManagerResult?.let { vmRes ->
                    if (vmRes.error != null) {
                        LabBanner(message = "${vmRes.action.label}: ${vmRes.error}", tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "VpnManager (${vmRes.action.label})" to vmRes.detail,
                            "API Supported / Key" to "${vmRes.isSupportedApi} / ${vmRes.sessionKey ?: "-"}",
                            "Profile State" to vmRes.profileStateSummary,
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "IKEv2 SA & EAP Session Inspector", icon = Icons.Default.Shield, initialExpanded = true) {
                LabTextField(value = serverHost, onValueChange = { serverHost = it }, label = "IKEv2 Server Hostname", monospace = true)
                LabTextField(value = localId, onValueChange = { localId = it }, label = "Local FQDN Identity", monospace = true)
                LabTextField(value = remoteId, onValueChange = { remoteId = it }, label = "Remote FQDN Identity", monospace = true)
                LabTextField(value = eapUser, onValueChange = { eapUser = it }, label = "EAP Username / Identity", monospace = true)
                LabChipSelector(IkeEapMode.entries, selectedEapMode, { selectedEapMode = it }, { it.label })
                LabChipSelector(IkeIdentificationType.entries, selectedIdType, { selectedIdType = it }, { it.label })
                Button(
                    onClick = { ikeResult = lab.buildAndInspectIkeParams(serverHost, localId, remoteId, selectedEapMode, eapUser, selectedIdType) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Build & Inspect IKEv2 Params") }

                if (ikeResult.error != null) {
                    LabBanner(message = ikeResult.error.orEmpty(), tone = LabTone.ERROR)
                } else {
                    LabKeyValueList(
                        "API Supported" to ikeResult.isSupportedApi.toString(),
                        "Server" to ikeResult.serverHostname,
                        "Local ID (${ikeResult.localIdType.label})" to ikeResult.localIdentity,
                        "Remote ID" to ikeResult.remoteIdentity,
                        "IKE Proposal" to ikeResult.ikeProposalSummary,
                        "Child Proposal" to ikeResult.childProposalSummary,
                        "EAP (${ikeResult.eapMode.label})" to ikeResult.eapSummary,
                        "IKE Options" to ikeResult.ikeOptions.joinToString(),
                        "DPD / NAT-T" to "${ikeResult.dpdDelaySeconds}s / ${ikeResult.nattKeepAliveSeconds}s",
                        "Child Config Reqs" to ikeResult.childConfigRequestCount.toString(),
                        "Child Lifetimes" to "soft=${ikeResult.childSoftLifetimeSeconds}s, hard=${ikeResult.childHardLifetimeSeconds}s",
                        "IPv4 ID / Callback" to "${ikeResult.ipv4IdentificationSummary} / ready=${ikeResult.childCallbackReady}",
                        monospace = true,
                    )
                    val extraDetails = buildString {
                        if (ikeResult.allIdentificationsSummary.isNotEmpty()) {
                            appendLine("Identifications: ${ikeResult.allIdentificationsSummary.joinToString("; ")}")
                        }
                        if (ikeResult.supportedEncryptionAlgos.isNotEmpty()) {
                            appendLine("IKE Enc: ${ikeResult.supportedEncryptionAlgos.joinToString()}")
                        }
                        if (ikeResult.supportedIntegrityAlgos.isNotEmpty()) {
                            appendLine("IKE Integrity: ${ikeResult.supportedIntegrityAlgos.joinToString()}")
                        }
                        if (ikeResult.supportedPrfs.isNotEmpty()) {
                            appendLine("IKE PRFs: ${ikeResult.supportedPrfs.joinToString()}")
                        }
                        if (ikeResult.supportedDhGroups.isNotEmpty()) {
                            append("DH Groups: ${ikeResult.supportedDhGroups.joinToString()}")
                        }
                    }.trim()
                    if (extraDetails.isNotEmpty()) {
                        LabCodeBlock(text = extraDetails, title = "IKE Algorithms & Identifications")
                    }
                }

                HorizontalDivider()
                Text("IkeSession Lifecycle Wrapper (API 31+/35+)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                LabActionRow(
                    listOf(
                        LabAction("Preview IkeSession", { ikeSessionResult = lab.previewIkeSessionBuilder(serverHost, localId, remoteId, selectedIdType) }, style = LabActionStyle.OUTLINED),
                        LabAction("Start IkeSession", {
                            ikeSessionResult = lab.startIkeSession(serverHost, localId, remoteId, selectedIdType, ContextCompat.getMainExecutor(context)) { ev ->
                                ikeSessionEvents.add(0, ev)
                                if (ikeSessionEvents.size > 8) ikeSessionEvents.removeAt(ikeSessionEvents.lastIndex)
                            }
                        }),
                        LabAction("Open Child", { ikeSessionResult = lab.openAdditionalIkeChildSession { ikeSessionEvents.add(0, it) } }, style = LabActionStyle.OUTLINED),
                        LabAction("Close Child", { ikeSessionResult = lab.closeAdditionalIkeChildSession() }, style = LabActionStyle.OUTLINED),
                        LabAction("Dump (API 35+)", { ikeSessionResult = lab.dumpActiveIkeSession() }, style = LabActionStyle.OUTLINED),
                        LabAction("Close", { ikeSessionResult = lab.closeOrKillIkeSession(forceKill = false) }, style = LabActionStyle.OUTLINED),
                        LabAction("Kill", { ikeSessionResult = lab.closeOrKillIkeSession(forceKill = true) }, style = LabActionStyle.DESTRUCTIVE),
                    ),
                )
                ikeSessionResult?.let { sess ->
                    val rows = buildList {
                        add("IkeSession State" to "${sess.state} (API=${sess.isSupportedApi})")
                        if (sess.previewSummary.isNotEmpty()) add("Summary" to sess.previewSummary)
                    }
                    LabKeyValueList(items = rows, monospace = true)
                    if (sess.dumpOutput.isNotEmpty()) LabCodeBlock(text = sess.dumpOutput, title = "IkeSession Dump")
                    sess.error?.let { LabBanner(message = it, tone = LabTone.ERROR) }
                }
                if (ikeSessionEvents.isNotEmpty()) {
                    LabLogConsole(title = "IKE Session Events", logs = ikeSessionEvents, onClear = { ikeSessionEvents.clear() })
                }
            }
        }

        item {
            val errorChoices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                listOf(
                    "AUTH_FAILED" to IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED,
                    "NO_PROPOSAL" to IkeProtocolException.ERROR_TYPE_NO_PROPOSAL_CHOSEN,
                    "INVALID_KE" to IkeProtocolException.ERROR_TYPE_INVALID_KE_PAYLOAD,
                    "TS_UNACCEPTABLE" to IkeProtocolException.ERROR_TYPE_TS_UNACCEPTABLE,
                    "TEMP_FAILURE" to IkeProtocolException.ERROR_TYPE_TEMPORARY_FAILURE,
                    "CP_REQUIRED" to IkeProtocolException.ERROR_TYPE_FAILED_CP_REQUIRED,
                )
            } else {
                listOf("AUTH_FAILED" to 24, "NO_PROPOSAL" to 14)
            }

            LabCollapsibleSection(title = "IKEv2 Exception Diagnostics", icon = Icons.Default.Security) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs), verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                    errorChoices.forEach { (label, code) ->
                        FilterChip(
                            selected = selectedErrorCode == code,
                            onClick = { selectedErrorCode = code; exceptionDiag = lab.diagnoseIkeProtocolError(code) },
                            label = { Text(label) },
                        )
                    }
                    OutlinedButton(onClick = {
                        runtimeExceptionDiag = lab.diagnoseIkeException(IllegalStateException("Simulated IKE runtime fault"))
                    }) { Text("Probe Throwable") }
                }
                LabKeyValueList(
                    "Category" to "${exceptionDiag.category} (${exceptionDiag.codeName})",
                    "Retryable" to exceptionDiag.isRetryable.toString(),
                    monospace = true,
                )
                LabBanner(message = exceptionDiag.guidance, tone = LabTone.INFO)
                runtimeExceptionDiag?.let { diag ->
                    LabBanner(title = "Runtime Probe • ${diag.category}: ${diag.codeName}", message = diag.guidance, tone = LabTone.WARNING)
                }
            }
        }

        item {
            LabCollapsibleSection(title = "Virtual Carrier Network (VCN)", icon = Icons.Default.SimCard) {
                LabTextField(value = vcnGatewayName, onValueChange = { vcnGatewayName = it }, label = "VCN Gateway Name")
                LabTextField(value = vcnWifiSsid, onValueChange = { vcnWifiSsid = it }, label = "Underlying Wi-Fi Template SSID")
                Button(
                    onClick = { vcnResult = lab.inspectVcnConfigAndManager(vcnGatewayName, vcnWifiSsid) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Inspect VcnManager & Build VcnConfig") }
                if (vcnResult.error != null) {
                    LabBanner(message = vcnResult.error.orEmpty(), tone = LabTone.ERROR)
                } else {
                    val rows = buildList {
                        add("VcnManager Service" to "${vcnResult.isVcnServiceAvailable} (API=${vcnResult.isSupportedApi})")
                        add("Configured Groups (${vcnResult.configuredSubscriptionGroupsCount})" to vcnResult.configuredGroups.joinToString().ifBlank { "None" })
                        add("Sample Gateway" to vcnResult.sampleGatewayName)
                        add("Max MTU / SafeMode" to "${vcnResult.sampleMaxMtu} / ${vcnResult.sampleSafeModeEnabled}")
                        add("Exposed Caps" to vcnResult.sampleExposedCapabilities.joinToString())
                        add("Restricted Transports" to vcnResult.sampleRestrictedTransports.joinToString().ifBlank { "None" })
                        if (vcnResult.sampleUnderlyingPriorities.isNotEmpty()) {
                            add("Priorities" to vcnResult.sampleUnderlyingPriorities.joinToString(" -> "))
                        }
                    }
                    LabKeyValueList(items = rows, monospace = true)
                }

                HorizontalDivider()
                Text("VcnManager Lifecycle & Status Callback (API 31+)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                LabTextField(value = vcnGroupUuidInput, onValueChange = { vcnGroupUuidInput = it }, label = "Subscription Group ParcelUuid", monospace = true)
                LabActionRow(
                    VcnLifecycleAction.entries.map { action ->
                        LabAction(action.label, {
                            vcnLifecycleResult = lab.manageVcnLifecycle(
                                action = action,
                                groupUuidStr = vcnGroupUuidInput,
                                gatewayName = vcnGatewayName,
                                wifiSsidFilter = vcnWifiSsid,
                            ) { statusCode, statusLabel, gwErr ->
                                vcnCallbackEvents.add(0, "VcnStatusCallback: code=$statusCode ($statusLabel)${gwErr?.let { " err=$it" } ?: ""}")
                                vcnLifecycleResult = vcnLifecycleResult?.copy(
                                    latestStatusCode = statusCode,
                                    latestStatusLabel = statusLabel,
                                    lastGatewayError = gwErr,
                                )
                            }
                        }, style = LabActionStyle.OUTLINED)
                    },
                )
                vcnLifecycleResult?.let { vcnLife ->
                    if (vcnLife.error != null) {
                        LabBanner(message = "${vcnLife.action.label}: ${vcnLife.error}", tone = LabTone.WARNING)
                    }
                    LabKeyValueList(
                        "API Supported / Action" to "${vcnLife.isSupportedApi} / ${vcnLife.action.label}",
                        "Subscription Group UUID" to vcnLife.subscriptionGroupUuid,
                        "Callback Registered" to vcnLife.callbackRegistered.toString(),
                        "Latest Status" to "${vcnLife.latestStatusLabel} (code=${vcnLife.latestStatusCode ?: "-"})",
                        "Gateway Error" to (vcnLife.lastGatewayError ?: "None"),
                        "Detail" to vcnLife.detail.ifBlank { "-" },
                        monospace = true,
                    )
                }
                if (vcnCallbackEvents.isNotEmpty()) {
                    LabLogConsole("VcnStatusCallback Events", vcnCallbackEvents)
                }
            }
        }

        item {
            LabCollapsibleSection(title = "SSLSockets & SSLEngines ALPN Probe", icon = Icons.Default.Lock) {
                LabTextField(value = alpnInput, onValueChange = { alpnInput = it }, label = "ALPN Protocols (comma-separated)", monospace = true)
                LabActionRow(
                    listOf(
                        LabAction("Probe SSLSockets & SSLEngines", {
                            val protos = alpnInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            sslResult = lab.probeSslCapabilities(protos)
                        }),
                        LabAction("Export Keying Material (API 33+)", { keyingMaterialResult = lab.exportTlsKeyingMaterial() }, style = LabActionStyle.OUTLINED),
                    ),
                )
                if (sslResult.error != null) {
                    LabBanner(message = sslResult.error.orEmpty(), tone = LabTone.ERROR)
                } else {
                    LabKeyValueList(
                        "SSLContext Protocol" to "${sslResult.defaultProtocol} (API=${sslResult.isSupportedApi})",
                        "SSLEngines (Tickets)" to "${sslResult.engineSupported} (tickets=${sslResult.engineSessionTicketsConfigured})",
                        "SSLSockets (Tickets)" to "${sslResult.socketSupported} (tickets=${sslResult.socketSessionTicketsConfigured})",
                        "Socket ALPN" to sslResult.socketAlpnProtocolsConfigured.joinToString().ifBlank { "None" },
                        "Enabled Cipher Suites" to sslResult.enabledCipherSuitesCount.toString(),
                        monospace = true,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs)) {
                        sslResult.engineAlpnProtocolsConfigured.forEach { LabStatusBadge("ALPN: $it", tone = LabTone.INFO) }
                    }
                }
                keyingMaterialResult?.let { km ->
                    if (km.error != null) {
                        LabBanner(message = km.error, tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "API Supported / Length" to "${km.isSupportedApi} / ${km.requestedLength}B",
                            "SSLEngines.exportKeyingMaterial" to km.engineResult,
                            "SSLSockets.exportKeyingMaterial" to km.socketResult,
                            monospace = true,
                        )
                    }
                }
            }
        }

        item {
            LabCollapsibleSection(title = "IpSecManager & IpSecTransform Lifecycle (API 28+/35+)", icon = Icons.Default.Security) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(DroidSpacing.sm)) {
                    FilterChip(
                        selected = ipSecUseAead,
                        onClick = { ipSecUseAead = !ipSecUseAead },
                        label = { Text(if (ipSecUseAead) "AEAD (AES-GCM)" else "Enc + Auth (CBC+HMAC)") },
                    )
                    Button(onClick = {
                        ipSecAsyncState = null
                        ipSecResult = lab.runIpSecTransformLifecycleLab("127.0.0.1", ipSecUseAead, ContextCompat.getMainExecutor(context)) { ipSecAsyncState = it }
                    }) { Text("Run IpSecTransform Probe") }
                }
                ipSecResult?.let { res ->
                    if (res.error != null) {
                        LabBanner(message = res.error, tone = LabTone.ERROR)
                    } else {
                        LabKeyValueList(
                            "API / Dest / Built" to "${res.isSupportedApi} / ${res.destinationIp} / ${res.transformBuilt}",
                            "Allocated SPI" to (res.allocatedSpi?.toString() ?: "None"),
                            "Supported Algos" to res.supportedAlgorithms.size.toString(),
                            "OUT / IN" to "${res.appliedOutStatus} | ${res.appliedInStatus}",
                            "Remove" to res.removedStatus,
                            "State Query" to (ipSecAsyncState ?: res.stateQueryStatus),
                            monospace = true,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact wrapping row of toggleable [FilterChip]s rendered from `(label, selected, onClick)` triples.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToggleChips(items: List<Triple<String, Boolean, () -> Unit>>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(DroidSpacing.xs),
    ) {
        items.forEach { (label, selected, onClick) ->
            FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
        }
    }
}
