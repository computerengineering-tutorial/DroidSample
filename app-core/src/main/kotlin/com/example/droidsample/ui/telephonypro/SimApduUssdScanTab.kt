package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.NetworkScanRequest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.NetworkScanSnapshot
import com.example.droidsample.telephonypro.NetworkScanStatus
import com.example.droidsample.telephonypro.SimApduChannelLab
import com.example.droidsample.telephonypro.SimApduResult
import com.example.droidsample.telephonypro.SimLogicalChannelOpenResult
import com.example.droidsample.telephonypro.UssdResponse
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Tab for opening SIM logical channels, transmitting APDUs, and running USSD or cell scan actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimApduUssdScanTab(
    lab: SimApduChannelLab,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    // APDU state
    var aidInput by rememberSaveable { mutableStateOf("A0000000871002FF49FFFF89040B00FF") }
    var openP2Input by rememberSaveable { mutableStateOf("0") }
    var channelIdInput by rememberSaveable { mutableStateOf("1") }
    var claInput by rememberSaveable { mutableStateOf("0x00") }
    var insInput by rememberSaveable { mutableStateOf("0xA4") }
    var p1Input by rememberSaveable { mutableStateOf("0x04") }
    var p2Input by rememberSaveable { mutableStateOf("0x00") }
    var p3Input by rememberSaveable { mutableStateOf("0x00") }
    var dataHexInput by rememberSaveable { mutableStateOf("") }
    var apduBusy by remember { mutableStateOf(false) }
    var openChannelResult by remember { mutableStateOf<SimLogicalChannelOpenResult?>(null) }
    var apduStatusMessage by remember { mutableStateOf<String?>(null) }
    var apduErrorMessage by remember { mutableStateOf<String?>(null) }
    val apduHistory = remember { mutableStateListOf<SimApduResult>() }

    // USSD state
    var ussdInput by rememberSaveable { mutableStateOf("*#06#") }
    var ussdBusy by remember { mutableStateOf(false) }
    var ussdResult by remember { mutableStateOf<UssdResponse?>(null) }
    var ussdError by remember { mutableStateOf<String?>(null) }

    // NetworkScan state
    var isPeriodicScan by rememberSaveable { mutableStateOf(false) }
    var searchPeriodicitySec by rememberSaveable { mutableFloatStateOf(5f) }
    var maxSearchTimeSec by rememberSaveable { mutableFloatStateOf(30f) }
    var incrementalResults by rememberSaveable { mutableStateOf(true) }
    var incrementalPeriodicitySec by rememberSaveable { mutableFloatStateOf(3f) }
    var scanSnapshot by remember { mutableStateOf<NetworkScanSnapshot?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            scanJob?.cancel()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. SIM APDU Logical Channel Lab
        item {
            SectionCard(
                title = "SIM APDU Logical Channel Lab",
                subtitle = "Open, transmit APDU & close UICC channels (requires carrier privileges or MODIFY_PHONE_STATE)"
            ) {
                OutlinedTextField(
                    value = aidInput,
                    onValueChange = { aidInput = it },
                    label = { Text("Application ID (AID Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = { aidInput = "A0000000871002FF49FFFF89040B00FF" },
                        label = { Text("USIM AID") }
                    )
                    AssistChip(
                        onClick = { aidInput = "A0000000871004FF49FFFF89040B00FF" },
                        label = { Text("ISIM AID") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = openP2Input,
                        onValueChange = { openP2Input = it },
                        label = { Text("Open P2") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val p2 = parseFlexibleInt(openP2Input) ?: 0
                            apduBusy = true
                            apduErrorMessage = null
                            apduStatusMessage = null
                            scope.launch {
                                val res = lab.openLogicalChannel(aidInput.trim(), p2)
                                apduBusy = false
                                res.onSuccess { opened ->
                                    openChannelResult = opened
                                    channelIdInput = opened.channelId.toString()
                                    apduStatusMessage = "Opened channel ${opened.channelId} (status=${opened.status})"
                                }.onFailure { err ->
                                    apduErrorMessage = err.message ?: err.javaClass.simpleName
                                }
                            }
                        },
                        enabled = !apduBusy && aidInput.isNotBlank()
                    ) {
                        Text("Open Channel")
                    }
                }

                openChannelResult?.let { opened ->
                    KeyValueRow("Opened Channel ID", opened.channelId.toString(), monospace = true)
                    KeyValueRow("Open Status", opened.status.toString(), monospace = true)
                    KeyValueRow("Select Response", opened.selectResponseHex ?: "None", monospace = true)
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = channelIdInput,
                        onValueChange = { channelIdInput = it },
                        label = { Text("Ch ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = claInput,
                        onValueChange = { claInput = it },
                        label = { Text("CLA") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = insInput,
                        onValueChange = { insInput = it },
                        label = { Text("INS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = p1Input,
                        onValueChange = { p1Input = it },
                        label = { Text("P1") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = p2Input,
                        onValueChange = { p2Input = it },
                        label = { Text("P2") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = p3Input,
                        onValueChange = { p3Input = it },
                        label = { Text("P3") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = dataHexInput,
                    onValueChange = { dataHexInput = it },
                    label = { Text("APDU Data Hex (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val ch = parseFlexibleInt(channelIdInput)
                            val cla = parseFlexibleInt(claInput)
                            val ins = parseFlexibleInt(insInput)
                            val p1 = parseFlexibleInt(p1Input)
                            val p2 = parseFlexibleInt(p2Input)
                            val p3 = parseFlexibleInt(p3Input)
                            if (ch == null || cla == null || ins == null || p1 == null || p2 == null || p3 == null) {
                                apduErrorMessage = "Invalid integer/hex APDU parameters."
                                return@Button
                            }
                            apduBusy = true
                            apduErrorMessage = null
                            apduStatusMessage = null
                            scope.launch {
                                val res = lab.transmitApdu(ch, cla, ins, p1, p2, p3, dataHexInput.trim())
                                apduBusy = false
                                res.onSuccess { apduRes ->
                                    apduHistory.add(0, apduRes)
                                    if (apduHistory.size > 10) {
                                        apduHistory.removeAt(apduHistory.lastIndex)
                                    }
                                    apduStatusMessage = "SW=${apduRes.statusWordHex} (success=${apduRes.isSuccess})"
                                }.onFailure { err ->
                                    apduErrorMessage = err.message ?: err.javaClass.simpleName
                                }
                            }
                        },
                        enabled = !apduBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Transmit APDU")
                    }

                    OutlinedButton(
                        onClick = {
                            val ch = parseFlexibleInt(channelIdInput)
                            if (ch == null) {
                                apduErrorMessage = "Invalid channel ID."
                                return@OutlinedButton
                            }
                            apduBusy = true
                            apduErrorMessage = null
                            apduStatusMessage = null
                            scope.launch {
                                val res = lab.closeLogicalChannel(ch)
                                apduBusy = false
                                res.onSuccess { closed ->
                                    apduStatusMessage = "Close channel $ch returned $closed"
                                }.onFailure { err ->
                                    apduErrorMessage = err.message ?: err.javaClass.simpleName
                                }
                            }
                        },
                        enabled = !apduBusy
                    ) {
                        Text("Close Ch")
                    }
                }

                if (apduErrorMessage != null) {
                    ErrorBanner(apduErrorMessage!!)
                }
                if (apduStatusMessage != null) {
                    InfoBanner(apduStatusMessage!!)
                }

                apduHistory.firstOrNull()?.let { latest ->
                    HorizontalDivider()
                    KeyValueRow("Latest Channel", latest.channelId.toString(), monospace = true)
                    KeyValueRow("Status Word", "${latest.statusWordHex} (SW1=${latest.statusWord1}, SW2=${latest.statusWord2})", monospace = true)
                    KeyValueRow("APDU Success", latest.isSuccess.toString())
                    KeyValueRow("Payload Hex", latest.payloadHex.ifEmpty { "(empty)" }, monospace = true)
                    KeyValueRow("Raw Response", latest.responseHex.ifEmpty { "(empty)" }, monospace = true)
                }
            }
        }

        // 2. USSD Request (API 26+)
        item {
            SectionCard(
                title = "USSD Request Runner",
                subtitle = "TelephonyManager.sendUssdRequest (API 26+, requires CALL_PHONE)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    InfoBanner("USSD requests require Android 8.0 (API 26+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    OutlinedTextField(
                        value = ussdInput,
                        onValueChange = { ussdInput = it },
                        label = { Text("USSD Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("*#06#", "*#21#", "*123#").forEach { preset ->
                            AssistChip(
                                onClick = { ussdInput = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            ussdBusy = true
                            ussdError = null
                            ussdResult = null
                            scope.launch {
                                val res = lab.sendUssdRequest(ussdInput.trim())
                                ussdBusy = false
                                res.onSuccess { response ->
                                    ussdResult = response
                                }.onFailure { err ->
                                    ussdError = err.message ?: err.javaClass.simpleName
                                }
                            }
                        },
                        enabled = !ussdBusy && ussdInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (ussdBusy) "Sending USSD..." else "Send USSD Request")
                    }

                    if (ussdError != null) {
                        ErrorBanner(ussdError!!)
                    }

                    when (val resp = ussdResult) {
                        is UssdResponse.Success -> {
                            InfoBanner("USSD Success (${resp.request}): ${resp.response}")
                        }
                        is UssdResponse.Failure -> {
                            ErrorBanner("USSD Failure (${resp.request}) code=${resp.failureCode}: ${resp.message}")
                        }
                        null -> Unit
                    }
                }
            }
        }

        // 3. Cellular Network Scan (API 28+)
        item {
            SectionCard(
                title = "Cellular Network Scan",
                subtitle = "TelephonyManager.requestNetworkScan (API 28+, requires ACCESS_FINE_LOCATION)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    InfoBanner("NetworkScan requires Android 9 (API 28+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !isPeriodicScan,
                            onClick = { isPeriodicScan = false },
                            label = { Text("One-Shot") }
                        )
                        FilterChip(
                            selected = isPeriodicScan,
                            onClick = { isPeriodicScan = true },
                            label = { Text("Periodic") }
                        )
                    }

                    Column {
                        Text(
                            text = "Search Periodicity: ${searchPeriodicitySec.roundToInt()}s",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = searchPeriodicitySec,
                            onValueChange = { searchPeriodicitySec = it },
                            valueRange = 5f..30f
                        )
                        Text(
                            text = "Max Search Time: ${maxSearchTimeSec.roundToInt()}s",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = maxSearchTimeSec,
                            onValueChange = { maxSearchTimeSec = it },
                            valueRange = 10f..120f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Incremental Results", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = incrementalResults,
                            onCheckedChange = { incrementalResults = it }
                        )
                    }

                    if (incrementalResults) {
                        Text(
                            text = "Incremental Periodicity: ${incrementalPeriodicitySec.roundToInt()}s",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Slider(
                            value = incrementalPeriodicitySec,
                            onValueChange = { incrementalPeriodicitySec = it },
                            valueRange = 1f..10f
                        )
                    }

                    val isScanning = scanJob?.isActive == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                scanJob?.cancel()
                                val scanType = if (isPeriodicScan) {
                                    NetworkScanRequest.SCAN_TYPE_PERIODIC
                                } else {
                                    NetworkScanRequest.SCAN_TYPE_ONE_SHOT
                                }
                                scanJob = scope.launch {
                                    lab.observeNetworkScan(
                                        scanType = scanType,
                                        searchPeriodicitySec = searchPeriodicitySec.roundToInt(),
                                        maxSearchTimeSec = maxSearchTimeSec.roundToInt(),
                                        incrementalResults = incrementalResults,
                                        incrementalResultsPeriodicitySec = incrementalPeriodicitySec.roundToInt()
                                    ).catch { err ->
                                        scanSnapshot = NetworkScanSnapshot(
                                            status = NetworkScanStatus.ERROR,
                                            errorMessage = err.message ?: "Scan flow failed."
                                        )
                                    }.collect { snapshot ->
                                        scanSnapshot = snapshot
                                    }
                                }
                            },
                            enabled = !isScanning,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isScanning) "Scanning..." else "Start Network Scan")
                        }
                        if (isScanning) {
                            OutlinedButton(
                                onClick = {
                                    scanJob?.cancel()
                                    scanJob = null
                                }
                            ) {
                                Text("Stop")
                            }
                        }
                    }

                    scanSnapshot?.let { snap ->
                        HorizontalDivider()
                        KeyValueRow("Scan Status", snap.status.name, monospace = true)
                        KeyValueRow("Cells Found", snap.cells.size.toString(), monospace = true)
                        KeyValueRow("Updated", formatTimestamp(snap.timestampMs), monospace = true)
                        if (snap.errorCode != null) {
                            KeyValueRow("Error Code", snap.errorCode.toString(), monospace = true)
                        }
                        if (snap.errorMessage != null) {
                            ErrorBanner(snap.errorMessage)
                        }
                    }
                }
            }
        }

        val cells = scanSnapshot?.cells.orEmpty()
        if (cells.isNotEmpty()) {
            item {
                Text(
                    text = "Scanned Cells (${cells.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(cells) { cell ->
                SectionCard(
                    title = "${cell.radioType} • ${cell.operatorAlphaLong ?: "Unknown Operator"}",
                    subtitle = if (cell.isRegistered) "Registered" else "Neighbor / Available"
                ) {
                    KeyValueRow(
                        label = "PLMN (MCC-MNC)",
                        value = "${cell.mcc ?: "?"}-${cell.mnc ?: "?"}",
                        monospace = true
                    )
                    KeyValueRow(
                        label = "Signal Strength",
                        value = cell.signalStrengthDbm?.let { "$it dBm" } ?: "N/A",
                        monospace = true
                    )
                }
            }
        }
    }
}
