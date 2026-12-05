package com.example.droidsample.ui.nfc

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.nfc.NdefMessage
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.nfc.HceApduHistoryRepository
import com.example.droidsample.nfc.NfcReaderModeConfig
import com.example.droidsample.nfc.NfcReaderModeManager

/**
 * Tabs available in [NfcHceScreen].
 */
enum class NfcHceTab(val title: String, val icon: ImageVector) {
    READER("Reader & Tags", Icons.Default.Contactless),
    NDEF_WRITER("NDEF Writer", Icons.Default.EditNote),
    HCE_APDU("HCE APDU Log", Icons.Default.Terminal)
}

/**
 * Top-level screen for NFC hardware diagnostics, ReaderMode tag inspection,
 * NDEF message building/writing, and Host Card Emulation (HCE) APDU live logging.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NfcHceScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val readerModeManager = remember(context) { NfcReaderModeManager(context) }

    val hardwareStatus by readerModeManager.hardwareStatus.collectAsStateWithLifecycle()
    val scannedTag by readerModeManager.scannedTag.collectAsStateWithLifecycle()
    val writeResult by readerModeManager.writeResult.collectAsStateWithLifecycle()
    val apduLogs by HceApduHistoryRepository.logs.collectAsStateWithLifecycle()

    var selectedTabIndex by remember { mutableIntStateOf(NfcHceTab.READER.ordinal) }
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
        }
    }

    val enableReader: () -> Unit = {
        if (activity != null) {
            readerModeManager.enableReaderMode(activity, readerConfig)
        }
    }

    val disableReader: () -> Unit = {
        if (activity != null) {
            readerModeManager.disableReaderMode(activity)
        }
    }

    val openNfcSettings: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_NFC_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val armWriteMessage: (NdefMessage?) -> Unit = { message ->
        readerModeManager.setPendingWriteMessage(message)
        isWriteArmed = message != null
        if (message != null && activity != null && !hardwareStatus.readerModeActive && hardwareStatus.enabled) {
            readerModeManager.enableReaderMode(activity, readerConfig)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("NFC & HCE Lab") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                modifier = Modifier.fillMaxWidth(),
                edgePadding = 16.dp
            ) {
                NfcHceTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = { Text(tab.title) },
                        icon = { Icon(tab.icon, contentDescription = null) }
                    )
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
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
                        onEnableReader = enableReader,
                        onDisableReader = disableReader,
                        onOpenNfcSettings = openNfcSettings,
                        scannedTag = scannedTag,
                        onClearTag = { readerModeManager.clearScannedTag() }
                    )

                    NfcHceTab.NDEF_WRITER -> NdefWriterTab(
                        hardwareStatus = hardwareStatus,
                        isWriteArmed = isWriteArmed,
                        writeResult = writeResult,
                        onArmWrite = armWriteMessage,
                        onClearWriteResult = {
                            readerModeManager.clearWriteResult()
                            isWriteArmed = false
                        }
                    )

                    NfcHceTab.HCE_APDU -> HceApduTab(
                        hardwareStatus = hardwareStatus,
                        logs = apduLogs,
                        onRecordSampleExchange = { log ->
                            HceApduHistoryRepository.recordExchange(log)
                        },
                        onClearLogs = { HceApduHistoryRepository.clear() }
                    )
                }
            }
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
