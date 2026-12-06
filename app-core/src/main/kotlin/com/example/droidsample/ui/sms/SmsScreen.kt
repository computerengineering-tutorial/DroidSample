package com.example.droidsample.ui.sms

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.sms.DefaultSmsRoleManager
import com.example.droidsample.sms.MmsMetadataHelper
import com.example.droidsample.sms.SmsDatabaseRepository
import com.example.droidsample.sms.SmsDiagnosticsHelper
import com.example.droidsample.sms.SmsRetrieverHelper
import com.example.droidsample.sms.SmsRolePrivilege
import com.example.droidsample.sms.SmsSenderHelper
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabPermissionBanner
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTab
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTone
import com.example.droidsample.ui.common.rememberLabPermissionState

/**
 * Tabs available in [SmsScreen], each corresponding to a messaging feature view.
 *
 * @property title Short tab label displayed in the scrollable tab bar.
 * @property icon Material icon paired with the tab label.
 */
enum class SmsTab(val title: String, val icon: ImageVector) {
    /** SMS composer, encoding HUD, SIM routing, and dispatch history. */
    COMPOSER("Composer", Icons.AutoMirrored.Filled.Send),

    /** Telephony SMS conversation browser, thread reader, and quick reply. */
    INBOX("Inbox & Threads", Icons.Default.Forum),

    /** Real-time SMS_RECEIVED PDU and WAP_PUSH_RECEIVED MMS broadcast monitor. */
    MONITOR("Live Monitor", Icons.Default.Sensors),

    /** Zero-permission SMS Retriever, User Consent, and OTP parsing lab. */
    OTP("OTP Lab", Icons.Default.Password),

    /** SmsManager, carrier config, SubmitPdu, raw PDU, and MMS diagnostics. */
    DIAGNOSTICS("Diagnostics", Icons.Default.Terminal),

    /** Default SMS app role status and Android privilege matrix. */
    ROLE("Default Role", Icons.Default.AdminPanelSettings),
}

/**
 * Top-level SMS, MMS, and Messaging screen hosting a scrollable tab bar for composer, inbox,
 * live monitor, OTP verification lab, carrier diagnostics, and default SMS role management.
 */
@Composable
fun SmsScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val senderHelper = remember(context) { SmsSenderHelper(context) }
    val dbRepository = remember(context) { SmsDatabaseRepository(context) }
    val retrieverHelper = remember(context) { SmsRetrieverHelper(context) }
    val mmsHelper = remember(context) { MmsMetadataHelper(context) }
    val roleManager = remember(context) { DefaultSmsRoleManager(context) }
    val diagnosticsHelper = remember(context) { SmsDiagnosticsHelper(context) }

    DisposableEffect(Unit) {
        senderHelper.registerCallbacks()
        mmsHelper.registerWapPushReceiver()
        onDispose {
            senderHelper.unregisterCallbacks()
            mmsHelper.unregisterWapPushReceiver()
            retrieverHelper.stopRetriever()
        }
    }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var isDefaultSms by remember { mutableStateOf(roleManager.isDefaultSmsApp()) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { isDefaultSms = roleManager.isDefaultSmsApp() }

    val permissionState = rememberLabPermissionState(
        listOf(
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.RECEIVE_WAP_PUSH,
            Manifest.permission.READ_PHONE_STATE,
        ),
    )

    val tabs = remember { SmsTab.entries.map { LabTab(it.title, it.icon) } }
    val launchRoleRequest: () -> Unit = {
        roleManager.createRequestRoleIntent()?.let(roleLauncher::launch)
    }

    DroidLabScaffold(
        title = "SMS, MMS & Messaging",
        subtitle = if (isDefaultSms) "Role: Default SMS App (Full R/W)" else "Role: Standard Client (Read Only)",
        onBack = onBack,
        tabs = tabs,
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
        actions = {
            if (!isDefaultSms && roleManager.isRoleAvailable()) {
                FilledTonalButton(onClick = launchRoleRequest) { Text("Set Default") }
            }
        },
        topBanner = {
            LabPermissionBanner(
                state = permissionState,
                title = "SMS & Telephony Permissions",
                description = "Grant SMS and phone permissions for sending, reading threads, and live PDU monitoring.",
                optional = true,
            )
        },
        modifier = modifier,
    ) {
        when (SmsTab.entries[selectedTabIndex.coerceIn(0, SmsTab.entries.lastIndex)]) {
            SmsTab.COMPOSER -> SmsComposerView(senderHelper, Modifier.fillMaxSize())
            SmsTab.INBOX -> SmsInboxView(dbRepository, senderHelper, Modifier.fillMaxSize())
            SmsTab.MONITOR -> SmsMonitorView(mmsHelper, Modifier.fillMaxSize())
            SmsTab.OTP -> SmsVerificationView(retrieverHelper, Modifier.fillMaxSize())
            SmsTab.DIAGNOSTICS -> SmsDiagnosticsView(diagnosticsHelper, Modifier.fillMaxSize())
            SmsTab.ROLE -> SmsRoleDetailsView(
                roleManager = roleManager,
                isDefault = isDefaultSms,
                onRequestRole = launchRoleRequest,
                onRefresh = { isDefaultSms = roleManager.isDefaultSmsApp() },
            )
        }
    }
}

/**
 * Composable view showing whether this app holds `Role.ROLE_SMS`, controls to request or refresh
 * the default SMS role, and the Android Default SMS App privilege matrix.
 */
@Composable
fun SmsRoleDetailsView(
    roleManager: DefaultSmsRoleManager,
    isDefault: Boolean,
    onRequestRole: () -> Unit,
    onRefresh: () -> Unit,
) {
    LabTabPage {
        item {
            LabInfoSection(
                "Default SMS Role Status",
                "Active Role" to if (isDefault) "Default SMS App Active" else "Secondary SMS Client",
                "System Default Package" to roleManager.getCurrentDefaultSmsPackage(),
                "Role.ROLE_SMS Available" to if (roleManager.isRoleAvailable()) "Yes" else "No",
                icon = Icons.Default.AdminPanelSettings,
                tone = if (isDefault) LabTone.SUCCESS else LabTone.INFO,
                badge = { LabStatusBadge(if (isDefault) "Default" else "Read-Only", if (isDefault) LabTone.SUCCESS else LabTone.NEUTRAL) },
            )
        }
        item {
            LabActionRow(
                listOf(
                    LabAction("Request Role.ROLE_SMS", onRequestRole, Icons.Default.VpnKey, enabled = !isDefault && roleManager.isRoleAvailable()),
                    LabAction("Refresh Status", onRefresh, style = LabActionStyle.OUTLINED),
                ),
            )
        }
        item {
            LabBanner(
                title = "Android Default SMS App Security Matrix",
                message = "Since Android 4.4 (KitKat) and Android 10 (Q) RoleManager, core SMS database write access is restricted to the single user-selected Default SMS application.",
                tone = LabTone.INFO,
            )
        }
        items(DefaultSmsRoleManager.PRIVILEGES) { privilege: SmsRolePrivilege ->
            LabSectionCard(
                title = privilege.title,
                icon = if (privilege.isDefaultOnly) Icons.Default.VpnKey else Icons.Default.Check,
                tone = if (privilege.isDefaultOnly) LabTone.PRIMARY else LabTone.SUCCESS,
                badge = {
                    if (privilege.isDefaultOnly) LabStatusBadge("Default Only", LabTone.ERROR)
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = privilege.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = if (privilege.isDefaultOnly) Icons.Default.VpnKey else Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                }
            }
        }
    }
}
