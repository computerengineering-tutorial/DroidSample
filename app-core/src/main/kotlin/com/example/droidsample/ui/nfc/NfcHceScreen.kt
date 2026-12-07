package com.example.droidsample.ui.nfc

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.nfc.NdefMessage
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.nfc.HceApduHistoryRepository
import com.example.droidsample.nfc.NfcReaderModeConfig
import com.example.droidsample.nfc.NfcReaderModeManager
import com.example.droidsample.nfc.OmapiInspector
import com.example.droidsample.ui.common.DroidLabScaffold
import com.example.droidsample.ui.common.LabTab

/**
 * Tabs available in [NfcHceScreen].
 *
 * @property title Human-readable tab label.
 * @property icon Leading icon displayed in the tab bar.
 */
enum class NfcHceTab(val title: String, val icon: ImageVector) {
    /** NFC hardware status, ReaderMode polling controls, and tag/NDEF inspector. */
    READER("Reader & Tags", Icons.Default.Contactless),

    /** Interactive NDEF record builder and next-tap tag writer. */
    NDEF_WRITER("NDEF Writer", Icons.Default.EditNote),

    /** Live Host Card Emulation APDU exchange log and simulator. */
    HCE_APDU("HCE APDU Log", Icons.Default.Terminal),

    /** OMAPI Secure Element reader, ATR, and APDU channel inspector. */
    OMAPI("Secure Element", Icons.Default.Security),
}

/**
 * Top-level screen for NFC hardware diagnostics, ReaderMode tag inspection,
 * NDEF message building/writing, and Host Card Emulation (HCE) APDU live logging.
 */
@Composable
fun NfcHceScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val readerModeManager = remember(context) { NfcReaderModeManager(context) }
    val omapiInspector = remember(context) { OmapiInspector(context) }

    val hardwareStatus by readerModeManager.hardwareStatus.collectAsStateWithLifecycle()
    val scannedTag by readerModeManager.scannedTag.collectAsStateWithLifecycle()
    val writeResult by readerModeManager.writeResult.collectAsStateWithLifecycle()
    val apduLogs by HceApduHistoryRepository.logs.collectAsStateWithLifecycle()
    val pollingFrames by HceApduHistoryRepository.pollingFrames.collectAsStateWithLifecycle()
    val omapiState by omapiInspector.state.collectAsStateWithLifecycle()
    val broadcastActions = remember(readerModeManager) { readerModeManager.getAdapterBroadcastActions() }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(NfcHceTab.READER.ordinal) }
    var readerConfig by remember { mutableStateOf(NfcReaderModeConfig()) }
    var isWriteArmed by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, readerModeManager, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readerModeManager.refreshHardwareStatus()
            } else if (event == Lifecycle.Event.ON_PAUSE && activity != null) {
                if (readerModeManager.hardwareStatus.value.readerModeActive) {
                    readerModeManager.disableReaderMode(activity)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (activity != null && readerModeManager.hardwareStatus.value.readerModeActive) {
                readerModeManager.disableReaderMode(activity)
            }
            omapiInspector.shutdown()
        }
    }

    val openNfcSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    val armWriteMessage: (NdefMessage?) -> Unit = { message ->
        readerModeManager.setPendingWriteMessage(message)
        isWriteArmed = message != null
        if (message != null && activity != null && !hardwareStatus.readerModeActive && hardwareStatus.enabled) {
            readerModeManager.enableReaderMode(activity, readerConfig)
        }
    }

    val subtitle = when {
        !hardwareStatus.supported -> "No NFC Hardware"
        hardwareStatus.readerModeActive -> "ReaderMode Active"
        hardwareStatus.enabled -> "NFC Ready"
        else -> "NFC Disabled"
    }

    DroidLabScaffold(
        title = "NFC & HCE Lab",
        subtitle = subtitle,
        onBack = onBack,
        modifier = modifier,
        tabs = NfcHceTab.entries.map { tab ->
            LabTab(
                title = tab.title,
                icon = tab.icon,
                badge = if (tab == NfcHceTab.HCE_APDU && apduLogs.isNotEmpty()) "${apduLogs.size}" else null,
            )
        },
        selectedTabIndex = selectedTabIndex,
        onSelectTab = { selectedTabIndex = it },
    ) {
        when (NfcHceTab.entries[selectedTabIndex]) {
            NfcHceTab.READER -> NfcReaderTab(
                hardwareStatus = hardwareStatus,
                readerConfig = readerConfig,
                onConfigChange = { updated ->
                    readerConfig = updated
                    if (hardwareStatus.readerModeActive && activity != null) {
                        readerModeManager.enableReaderMode(activity, updated)
                    }
                },
                hasActivity = activity != null,
                onRefreshStatus = { readerModeManager.refreshHardwareStatus() },
                onEnableReader = { if (activity != null) readerModeManager.enableReaderMode(activity, readerConfig) },
                onDisableReader = { if (activity != null) readerModeManager.disableReaderMode(activity) },
                onOpenNfcSettings = openNfcSettings,
                scannedTag = scannedTag,
                onClearTag = { readerModeManager.clearScannedTag() },
                onToggleObserveMode = { enabled -> readerModeManager.setObserveModeEnabled(enabled) },
                onApplyDiscoveryTech = { pollTech, listenTech ->
                    if (activity != null) {
                        readerModeManager.applyDiscoveryTechnology(activity, pollTech, listenTech)
                    }
                },
                onResetDiscoveryTech = {
                    if (activity != null) {
                        readerModeManager.resetDiscoveryTechnology(activity)
                    }
                },
                supportedBroadcastActions = broadcastActions,
            )

            NfcHceTab.NDEF_WRITER -> NdefWriterTab(
                hardwareStatus = hardwareStatus,
                isWriteArmed = isWriteArmed,
                writeResult = writeResult,
                onArmWrite = armWriteMessage,
                onClearWriteResult = {
                    readerModeManager.clearWriteResult()
                    isWriteArmed = false
                },
            )

            NfcHceTab.HCE_APDU -> HceApduTab(
                hardwareStatus = hardwareStatus,
                logs = apduLogs,
                pollingFrames = pollingFrames,
                onRecordSampleExchange = { HceApduHistoryRepository.recordExchange(it) },
                onClearLogs = { HceApduHistoryRepository.clear() },
                onClearPollingFrames = { HceApduHistoryRepository.clearPollingFrames() },
            )

            NfcHceTab.OMAPI -> OmapiSecureElementTab(
                state = omapiState,
                onConnect = { omapiInspector.connect() },
                onRefreshReaders = { omapiInspector.refreshReaders() },
                onShutdown = { omapiInspector.shutdown() },
                onProbeApdu = { reader, aid, cmd, logical ->
                    omapiInspector.probeApdu(reader, aid, cmd, logical)
                },
            )
        }
    }
}

/**
 * Unwraps [ContextWrapper] layers to locate the host [Activity], or `null` if none exists.
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
