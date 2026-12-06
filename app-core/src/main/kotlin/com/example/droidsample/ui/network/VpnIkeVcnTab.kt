package com.example.droidsample.ui.network

import android.app.Activity
import android.net.ipsec.ike.exceptions.IkeProtocolException
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.example.droidsample.network.VpnManagerProvisionResult

/**
 * Interactive tab exercising Android's IKEv2/IPsec (`android.net.ipsec.ike`),
 * EAP (`android.net.eap`), Virtual Carrier Network (`android.net.vcn`),
 * and TLS/ALPN (`android.net.ssl`) APIs via [IkeVpnAndVcnLab].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VpnIkeVcnTab(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lab = remember(context) { IkeVpnAndVcnLab(context) }

    var serverHost by remember { mutableStateOf("vpn.example.com") }
    var localId by remember { mutableStateOf("client@droidsample.local") }
    var remoteId by remember { mutableStateOf("vpn.example.com") }
    var eapUser by remember { mutableStateOf("droidsample-user") }
    var selectedEapMode by remember { mutableStateOf(IkeEapMode.EAP_MSCHAPV2) }
    var selectedIdType by remember { mutableStateOf(IkeIdentificationType.FQDN) }

    var ikeResult by remember {
        mutableStateOf(
            lab.buildAndInspectIkeParams(
                serverHostname = serverHost,
                localIdentity = localId,
                remoteIdentity = remoteId,
                eapMode = selectedEapMode,
                username = eapUser,
                localIdType = selectedIdType
            )
        )
    }
    var ikeSessionResult by remember {
        mutableStateOf<IkeSessionLifecycleResult?>(
            lab.previewIkeSessionBuilder(
                serverHostname = serverHost,
                localIdentity = localId,
                remoteIdentity = remoteId,
                localIdType = selectedIdType
            )
        )
    }
    val ikeSessionEvents = remember { mutableStateListOf<String>() }

    DisposableEffect(lab) {
        onDispose { lab.closeOrKillIkeSession(forceKill = true) }
    }

    var vcnGatewayName by remember { mutableStateOf("DroidSampleVcnGateway") }
    var vcnWifiSsid by remember { mutableStateOf("CarrierWifi") }
    var vcnResult by remember {
        mutableStateOf(lab.inspectVcnConfigAndManager(vcnGatewayName, vcnWifiSsid))
    }

    var selectedErrorCode by remember {
        mutableIntStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED
            } else {
                24
            }
        )
    }
    var exceptionDiag by remember {
        mutableStateOf(lab.diagnoseIkeProtocolError(selectedErrorCode))
    }
    var runtimeExceptionDiag by remember {
        mutableStateOf<IkeExceptionDiagnostic?>(null)
    }

    var alpnInput by remember { mutableStateOf("h2,http/1.1") }
    var sslResult by remember {
        mutableStateOf(lab.probeSslCapabilities(listOf("h2", "http/1.1")))
    }
    var keyingMaterialResult by remember {
        mutableStateOf<TlsKeyingMaterialResult?>(null)
    }

    var ipSecUseAead by remember { mutableStateOf(true) }
    var ipSecResult by remember { mutableStateOf<IpSecTransformLabResult?>(null) }
    var ipSecAsyncState by remember { mutableStateOf<String?>(null) }

    var vpnManagerResult by remember { mutableStateOf<VpnManagerProvisionResult?>(null) }

    val vpnStatus by DroidVpnService.statusFlow.collectAsState()
    var vpnSessionInput by remember { mutableStateOf("DroidSampleVPN") }
    var vpnMtuInput by remember { mutableStateOf("1400") }
    var vpnAllowBypass by remember { mutableStateOf(true) }
    var vpnDisallowSelf by remember { mutableStateOf(false) }
    var vpnBindUnderlying by remember { mutableStateOf(true) }
    var vpnConsentNote by remember { mutableStateOf<String?>(null) }
    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vpnConsentNote = "VPN consent granted; starting tunnel..."
            DroidVpnService.startTunnel(
                context = context,
                sessionName = vpnSessionInput,
                mtu = vpnMtuInput.toIntOrNull() ?: 1400,
                allowBypass = vpnAllowBypass,
                disallowedPackage = if (vpnDisallowSelf) context.packageName else null,
                httpProxyHost = "proxy.droidsample.local",
                httpProxyPort = 8080,
                bindUnderlyingNetworks = vpnBindUnderlying
            )
        } else {
            vpnConsentNote = "VPN consent denied by user"
        }
    }

    var profileBypassable by remember { mutableStateOf(true) }
    var profileMetered by remember { mutableStateOf(false) }
    var profileUseUserPass by remember { mutableStateOf(false) }
    var ikev2ProfileResult by remember {
        mutableStateOf(
            lab.buildAndInspectIkev2VpnProfile(
                serverAddr = serverHost,
                identity = localId,
                bypassable = profileBypassable,
                metered = profileMetered,
                useUsernamePasswordAuth = profileUseUserPass
            )
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 0. DroidVpnService (android.net.VpnService) & Ikev2VpnProfile
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.VpnLock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "VpnService TUN & Ikev2VpnProfile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = vpnSessionInput,
                        onValueChange = { vpnSessionInput = it },
                        label = { Text("VPN Session Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = vpnMtuInput,
                        onValueChange = { vpnMtuInput = it },
                        label = { Text("TUN MTU (1280-1500)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = vpnAllowBypass,
                            onClick = { vpnAllowBypass = !vpnAllowBypass },
                            label = { Text("allowBypass") }
                        )
                        FilterChip(
                            selected = vpnDisallowSelf,
                            onClick = { vpnDisallowSelf = !vpnDisallowSelf },
                            label = { Text("disallowSelf") }
                        )
                        FilterChip(
                            selected = vpnBindUnderlying,
                            onClick = { vpnBindUnderlying = !vpnBindUnderlying },
                            label = { Text("underlyingNets") }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val prepareIntent = DroidVpnService.prepareVpn(context)
                                if (prepareIntent != null) {
                                    vpnConsentNote = "Requesting VpnService.prepare() consent..."
                                    vpnPrepareLauncher.launch(prepareIntent)
                                } else {
                                    vpnConsentNote = null
                                    DroidVpnService.startTunnel(
                                        context = context,
                                        sessionName = vpnSessionInput,
                                        mtu = vpnMtuInput.toIntOrNull() ?: 1400,
                                        allowBypass = vpnAllowBypass,
                                        disallowedPackage = if (vpnDisallowSelf) context.packageName else null,
                                        httpProxyHost = "proxy.droidsample.local",
                                        httpProxyPort = 8080,
                                        bindUnderlyingNetworks = vpnBindUnderlying
                                    )
                                }
                            }
                        ) {
                            Text("Start VpnService TUN")
                        }
                        OutlinedButton(
                            onClick = { DroidVpnService.stopTunnel(context) }
                        ) {
                            Text("Stop TUN")
                        }
                    }

                    vpnConsentNote?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    HorizontalDivider()
                    IkeKeyValueRow("TUN Active", vpnStatus.isRunning.toString())
                    IkeKeyValueRow("TUN FD", vpnStatus.tunFd?.toString() ?: "None")
                    IkeKeyValueRow("Local / DNS", "${vpnStatus.localAddress} / ${vpnStatus.dnsServer}")
                    IkeKeyValueRow("protect(socket)", vpnStatus.protectedSocketOk.toString())
                    IkeKeyValueRow("AlwaysOn / Lockdown", "${vpnStatus.isAlwaysOn} / ${vpnStatus.isLockdownEnabled}")
                    IkeKeyValueRow("Bypass / Filter", "${vpnStatus.bypassAllowed} / ${vpnStatus.appFilterMode}")
                    IkeKeyValueRow("HTTP Proxy", vpnStatus.httpProxySummary)
                    IkeKeyValueRow("Last Event", vpnStatus.lastEvent)

                    HorizontalDivider()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = profileBypassable,
                            onClick = { profileBypassable = !profileBypassable },
                            label = { Text("Bypassable") }
                        )
                        FilterChip(
                            selected = profileMetered,
                            onClick = { profileMetered = !profileMetered },
                            label = { Text("Metered") }
                        )
                        FilterChip(
                            selected = profileUseUserPass,
                            onClick = { profileUseUserPass = !profileUseUserPass },
                            label = { Text(if (profileUseUserPass) "Auth: User/Pass" else "Auth: PSK") }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            ikev2ProfileResult = lab.buildAndInspectIkev2VpnProfile(
                                serverAddr = serverHost,
                                identity = localId,
                                bypassable = profileBypassable,
                                metered = profileMetered,
                                maxMtu = vpnMtuInput.toIntOrNull() ?: 1360,
                                useUsernamePasswordAuth = profileUseUserPass
                            )
                        }
                    ) {
                        Text("Build & Inspect Ikev2VpnProfile")
                    }

                    if (ikev2ProfileResult.error != null) {
                        Text(
                            text = ikev2ProfileResult.error ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        IkeKeyValueRow("Profile Server / Mode", "${ikev2ProfileResult.serverAddr} (${ikev2ProfileResult.authMode})")
                        IkeKeyValueRow("Profile MTU / Proxy", "${ikev2ProfileResult.maxMtu} / ${ikev2ProfileResult.proxySummary}")
                        IkeKeyValueRow(
                            "Auto IP / NAT-T",
                            "${ikev2ProfileResult.isAutomaticIpVersionSelectionEnabled} / ${ikev2ProfileResult.isAutomaticNattKeepaliveTimerEnabled}"
                        )
                        IkeKeyValueRow(
                            "PSK / User / Pass",
                            "psk=${ikev2ProfileResult.presharedKeyLength ?: "-"}B, user=${ikev2ProfileResult.username ?: "-"}, hasPass=${ikev2ProfileResult.hasPassword}"
                        )
                        IkeKeyValueRow(
                            "Keys/Certs (RSA/User/CA)",
                            "${ikev2ProfileResult.hasRsaPrivateKey} / ${ikev2ProfileResult.hasUserCert} / ${ikev2ProfileResult.hasServerRootCaCert}"
                        )
                    }

                    HorizontalDivider()
                    Text(
                        text = "VpnManager Provisioned Profile (API 30+/33+)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProvisionedVpnAction.entries.forEach { action ->
                            OutlinedButton(
                                onClick = {
                                    val res = lab.manageProvisionedVpnProfile(
                                        action = action,
                                        serverAddr = serverHost,
                                        identity = localId
                                    )
                                    vpnManagerResult = res
                                    res.consentIntent?.let { vpnPrepareLauncher.launch(it) }
                                }
                            ) {
                                Text(action.label)
                            }
                        }
                    }
                    vpnManagerResult?.let { vmRes ->
                        if (vmRes.error != null) {
                            Text(
                                text = "${vmRes.action.label}: ${vmRes.error}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            IkeKeyValueRow("VpnManager (${vmRes.action.label})", vmRes.detail)
                        }
                    }
                }
            }
        }

        // 1. IKEv2 & EAP Session Builder / Inspector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "IKEv2 SA & EAP Session Inspector",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = serverHost,
                        onValueChange = { serverHost = it },
                        label = { Text("IKEv2 Server Hostname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = localId,
                        onValueChange = { localId = it },
                        label = { Text("Local FQDN Identity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = remoteId,
                        onValueChange = { remoteId = it },
                        label = { Text("Remote FQDN Identity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = eapUser,
                        onValueChange = { eapUser = it },
                        label = { Text("EAP Username / Identity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IkeEapMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedEapMode == mode,
                                onClick = { selectedEapMode = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IkeIdentificationType.entries.forEach { idType ->
                            FilterChip(
                                selected = selectedIdType == idType,
                                onClick = { selectedIdType = idType },
                                label = { Text(idType.label) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            ikeResult = lab.buildAndInspectIkeParams(
                                serverHostname = serverHost,
                                localIdentity = localId,
                                remoteIdentity = remoteId,
                                eapMode = selectedEapMode,
                                username = eapUser,
                                localIdType = selectedIdType
                            )
                        }
                    ) {
                        Text("Build & Inspect IKEv2 Params")
                    }

                    HorizontalDivider()

                    if (ikeResult.error != null) {
                        Text(
                            text = ikeResult.error ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        IkeKeyValueRow("Server", ikeResult.serverHostname)
                        IkeKeyValueRow("Local ID (${ikeResult.localIdType.label})", ikeResult.localIdentity)
                        IkeKeyValueRow("IKE Proposal", ikeResult.ikeProposalSummary)
                        IkeKeyValueRow("Child Proposal", ikeResult.childProposalSummary)
                        IkeKeyValueRow("EAP Config", ikeResult.eapSummary)
                        IkeKeyValueRow("IKE Options", ikeResult.ikeOptions.joinToString())
                        IkeKeyValueRow(
                            "DPD / NAT-T",
                            "${ikeResult.dpdDelaySeconds}s / ${ikeResult.nattKeepAliveSeconds}s"
                        )
                        IkeKeyValueRow("Child Config Reqs", ikeResult.childConfigRequestCount.toString())
                        IkeKeyValueRow(
                            "Child Lifetimes",
                            "soft=${ikeResult.childSoftLifetimeSeconds}s, hard=${ikeResult.childHardLifetimeSeconds}s"
                        )
                        IkeKeyValueRow("IPv4 ID / Callback", "${ikeResult.ipv4IdentificationSummary} / ready=${ikeResult.childCallbackReady}")

                        if (ikeResult.allIdentificationsSummary.isNotEmpty()) {
                            Text(
                                text = "All IkeIdentification Subtypes:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            ikeResult.allIdentificationsSummary.forEach { idSummary ->
                                Text(
                                    text = "• $idSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        if (ikeResult.supportedEncryptionAlgos.isNotEmpty()) {
                            Text(
                                text = "Supported IKE Enc: ${ikeResult.supportedEncryptionAlgos.joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (ikeResult.supportedDhGroups.isNotEmpty()) {
                            Text(
                                text = "Supported DH Groups: ${ikeResult.supportedDhGroups.joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    HorizontalDivider()
                    Text(
                        text = "IkeSession Lifecycle Wrapper (API 31+/35+)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                ikeSessionResult = lab.previewIkeSessionBuilder(
                                    serverHostname = serverHost,
                                    localIdentity = localId,
                                    remoteIdentity = remoteId,
                                    localIdType = selectedIdType
                                )
                            }
                        ) {
                            Text("Preview IkeSession")
                        }
                        Button(
                            onClick = {
                                val exec = ContextCompat.getMainExecutor(context)
                                ikeSessionResult = lab.startIkeSession(
                                    serverHostname = serverHost,
                                    localIdentity = localId,
                                    remoteIdentity = remoteId,
                                    localIdType = selectedIdType,
                                    executor = exec,
                                    onEvent = { ev ->
                                        ikeSessionEvents.add(0, ev)
                                        if (ikeSessionEvents.size > 8) {
                                            ikeSessionEvents.removeAt(ikeSessionEvents.lastIndex)
                                        }
                                    }
                                )
                            }
                        ) {
                            Text("Start IkeSession")
                        }
                        OutlinedButton(
                            onClick = {
                                ikeSessionResult = lab.openAdditionalIkeChildSession { ev ->
                                    ikeSessionEvents.add(0, ev)
                                }
                            }
                        ) {
                            Text("Open Child")
                        }
                        OutlinedButton(
                            onClick = { ikeSessionResult = lab.closeAdditionalIkeChildSession() }
                        ) {
                            Text("Close Child")
                        }
                        OutlinedButton(
                            onClick = { ikeSessionResult = lab.dumpActiveIkeSession() }
                        ) {
                            Text("Dump (API 35+)")
                        }
                        OutlinedButton(
                            onClick = { ikeSessionResult = lab.closeOrKillIkeSession(forceKill = false) }
                        ) {
                            Text("Close")
                        }
                        OutlinedButton(
                            onClick = { ikeSessionResult = lab.closeOrKillIkeSession(forceKill = true) }
                        ) {
                            Text("Kill")
                        }
                    }
                    ikeSessionResult?.let { sess ->
                        IkeKeyValueRow("IkeSession State", sess.state)
                        if (sess.previewSummary.isNotEmpty()) {
                            IkeKeyValueRow("Summary", sess.previewSummary)
                        }
                        if (sess.dumpOutput.isNotEmpty()) {
                            Text(
                                text = "Dump: ${sess.dumpOutput}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        sess.error?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (ikeSessionEvents.isNotEmpty()) {
                        ikeSessionEvents.forEach { ev ->
                            Text(
                                text = "• $ev",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 2. IKE Exception Diagnostics
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "IKEv2 Exception Diagnostics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val errorChoices = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        listOf(
                            "AUTH_FAILED" to IkeProtocolException.ERROR_TYPE_AUTHENTICATION_FAILED,
                            "NO_PROPOSAL" to IkeProtocolException.ERROR_TYPE_NO_PROPOSAL_CHOSEN,
                            "INVALID_KE" to IkeProtocolException.ERROR_TYPE_INVALID_KE_PAYLOAD,
                            "TS_UNACCEPTABLE" to IkeProtocolException.ERROR_TYPE_TS_UNACCEPTABLE,
                            "TEMP_FAILURE" to IkeProtocolException.ERROR_TYPE_TEMPORARY_FAILURE,
                            "CP_REQUIRED" to IkeProtocolException.ERROR_TYPE_FAILED_CP_REQUIRED
                        )
                    } else {
                        listOf("AUTH_FAILED" to 24, "NO_PROPOSAL" to 14)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        errorChoices.forEach { (label, code) ->
                            FilterChip(
                                selected = selectedErrorCode == code,
                                onClick = {
                                    selectedErrorCode = code
                                    exceptionDiag = lab.diagnoseIkeProtocolError(code)
                                },
                                label = { Text(label) }
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                runtimeExceptionDiag = lab.diagnoseIkeException(
                                    IllegalStateException("Simulated IKE runtime fault")
                                )
                            }
                        ) {
                            Text("Probe Throwable")
                        }
                    }

                    IkeKeyValueRow("Category", "${exceptionDiag.category} (${exceptionDiag.codeName})")
                    IkeKeyValueRow("Retryable", exceptionDiag.isRetryable.toString())
                    Text(
                        text = exceptionDiag.guidance,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    runtimeExceptionDiag?.let { diag ->
                        HorizontalDivider()
                        IkeKeyValueRow("Runtime Probe", "${diag.category}: ${diag.codeName}")
                        Text(
                            text = diag.guidance,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // 3. Virtual Carrier Network (VCN) Manager & Config
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SimCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Virtual Carrier Network (VCN)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = vcnGatewayName,
                        onValueChange = { vcnGatewayName = it },
                        label = { Text("VCN Gateway Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = vcnWifiSsid,
                        onValueChange = { vcnWifiSsid = it },
                        label = { Text("Underlying Wi-Fi Template SSID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            vcnResult = lab.inspectVcnConfigAndManager(vcnGatewayName, vcnWifiSsid)
                        }
                    ) {
                        Text("Inspect VcnManager & Build VcnConfig")
                    }

                    if (vcnResult.error != null) {
                        Text(
                            text = vcnResult.error ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        IkeKeyValueRow("VcnManager Service", vcnResult.isVcnServiceAvailable.toString())
                        IkeKeyValueRow("Configured Groups", vcnResult.configuredGroups.joinToString().ifBlank { "None" })
                        IkeKeyValueRow("Sample Gateway", vcnResult.sampleGatewayName)
                        IkeKeyValueRow("Max MTU / SafeMode", "${vcnResult.sampleMaxMtu} / ${vcnResult.sampleSafeModeEnabled}")
                        IkeKeyValueRow("Exposed Caps", vcnResult.sampleExposedCapabilities.joinToString())
                        if (vcnResult.sampleUnderlyingPriorities.isNotEmpty()) {
                            Text(
                                text = "Priorities: ${vcnResult.sampleUnderlyingPriorities.joinToString(" -> ")}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // 4. SSLSockets & SSLEngines ALPN Probe
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SSLSockets & SSLEngines ALPN Probe",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedTextField(
                        value = alpnInput,
                        onValueChange = { alpnInput = it },
                        label = { Text("ALPN Protocols (comma-separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val protos = alpnInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                sslResult = lab.probeSslCapabilities(protos)
                            }
                        ) {
                            Text("Probe SSLSockets & SSLEngines")
                        }
                        OutlinedButton(
                            onClick = {
                                keyingMaterialResult = lab.exportTlsKeyingMaterial()
                            }
                        ) {
                            Text("Export Keying Material (API 33+)")
                        }
                    }

                    if (sslResult.error != null) {
                        Text(
                            text = sslResult.error ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        IkeKeyValueRow("SSLContext Protocol", sslResult.defaultProtocol)
                        IkeKeyValueRow("SSLEngines Supported", sslResult.engineSupported.toString())
                        IkeKeyValueRow("SSLSockets Supported", sslResult.socketSupported.toString())
                        IkeKeyValueRow("Enabled Cipher Suites", sslResult.enabledCipherSuitesCount.toString())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            sslResult.engineAlpnProtocolsConfigured.forEach { proto ->
                                SuggestionChip(onClick = {}, label = { Text("ALPN: $proto") })
                            }
                        }
                    }
                    keyingMaterialResult?.let { km ->
                        HorizontalDivider()
                        if (km.error != null) {
                            Text(
                                text = km.error ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            IkeKeyValueRow("SSLEngines.exportKeyingMaterial", km.engineResult)
                            IkeKeyValueRow("SSLSockets.exportKeyingMaterial", km.socketResult)
                        }
                    }
                }
            }
        }

        // 5. IpSecManager & IpSecTransform.Builder Lifecycle (API 28+/35+)
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "IpSecManager & IpSecTransform Lifecycle (API 28+/35+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = ipSecUseAead,
                            onClick = { ipSecUseAead = !ipSecUseAead },
                            label = { Text(if (ipSecUseAead) "AEAD (AES-GCM)" else "Enc + Auth (CBC+HMAC)") }
                        )
                        Button(
                            onClick = {
                                ipSecAsyncState = null
                                ipSecResult = lab.runIpSecTransformLifecycleLab(
                                    destinationIp = "127.0.0.1",
                                    useAuthenticatedEncryption = ipSecUseAead,
                                    executor = ContextCompat.getMainExecutor(context),
                                    onTransformState = { stateMsg -> ipSecAsyncState = stateMsg }
                                )
                            }
                        ) {
                            Text("Run IpSecTransform Probe")
                        }
                    }
                    ipSecResult?.let { res ->
                        if (res.error != null) {
                            Text(
                                text = res.error ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            IkeKeyValueRow("Allocated SPI", res.allocatedSpi?.toString() ?: "None")
                            IkeKeyValueRow("Supported Algos", res.supportedAlgorithms.size.toString())
                            IkeKeyValueRow("OUT / IN", "${res.appliedOutStatus} | ${res.appliedInStatus}")
                            IkeKeyValueRow("Remove", res.removedStatus)
                            IkeKeyValueRow("State Query", ipSecAsyncState ?: res.stateQueryStatus)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

/**
 * Displays a two-column monospace key-value row for IKE/VPN/VCN diagnostics.
 */
@Composable
private fun IkeKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.weight(0.58f)
        )
    }
}
