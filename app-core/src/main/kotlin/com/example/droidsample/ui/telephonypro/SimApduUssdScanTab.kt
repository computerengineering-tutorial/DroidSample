package com.example.droidsample.ui.telephonypro

import android.os.Build
import android.telephony.NetworkScanRequest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabInfoSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLabeledSlider
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Tab for opening SIM logical channels, transmitting APDUs, and running USSD or cellular network scan actions.
 */
@Composable
internal fun SimApduUssdScanTab(
    lab: SimApduChannelLab,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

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

    var ussdInput by rememberSaveable { mutableStateOf("*#06#") }
    var ussdBusy by remember { mutableStateOf(false) }
    var ussdResult by remember { mutableStateOf<UssdResponse?>(null) }
    var ussdError by remember { mutableStateOf<String?>(null) }

    var isPeriodicScan by rememberSaveable { mutableStateOf(false) }
    var searchPeriodicitySec by rememberSaveable { mutableFloatStateOf(5f) }
    var maxSearchTimeSec by rememberSaveable { mutableFloatStateOf(30f) }
    var incrementalResults by rememberSaveable { mutableStateOf(true) }
    var incrementalPeriodicitySec by rememberSaveable { mutableFloatStateOf(3f) }
    var scanSnapshot by remember { mutableStateOf<NetworkScanSnapshot?>(null) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) { onDispose { scanJob?.cancel() } }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "SIM APDU Logical Channel Lab",
                subtitle = "Open, transmit APDU & close UICC channels (requires carrier privileges or MODIFY_PHONE_STATE)",
            ) {
                LabTextField(value = aidInput, onValueChange = { aidInput = it }, label = "Application ID (AID Hex)", monospace = true)
                LabQuickActions(
                    "USIM AID" to { aidInput = "A0000000871002FF49FFFF89040B00FF" },
                    "ISIM AID" to { aidInput = "A0000000871004FF49FFFF89040B00FF" },
                    style = LabActionStyle.OUTLINED,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LabTextField(value = openP2Input, onValueChange = { openP2Input = it }, label = "Open P2", monospace = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            val p2 = LabFormatters.parseFlexibleInt(openP2Input) ?: 0
                            apduBusy = true; apduErrorMessage = null; apduStatusMessage = null
                            scope.launch {
                                val res = lab.openLogicalChannel(aidInput.trim(), p2)
                                apduBusy = false
                                res.onSuccess { opened ->
                                    openChannelResult = opened
                                    channelIdInput = opened.channelId.toString()
                                    apduStatusMessage = "Opened channel ${opened.channelId} (status=${opened.status})"
                                }.onFailure { apduErrorMessage = it.message ?: it.javaClass.simpleName }
                            }
                        },
                        enabled = !apduBusy && aidInput.isNotBlank(),
                    ) { Text("Open Channel") }
                }

                openChannelResult?.let { opened ->
                    LabKeyValueList(
                        "Opened Channel ID" to "${opened.channelId}",
                        "Open Status" to "${opened.status}",
                        "Select Response" to (opened.selectResponseHex ?: "None"),
                        monospace = true,
                    )
                }

                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(channelIdInput, { channelIdInput = it }, "Ch ID", monospace = true, modifier = Modifier.weight(1f))
                    LabTextField(claInput, { claInput = it }, "CLA", monospace = true, modifier = Modifier.weight(1f))
                    LabTextField(insInput, { insInput = it }, "INS", monospace = true, modifier = Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTextField(p1Input, { p1Input = it }, "P1", monospace = true, modifier = Modifier.weight(1f))
                    LabTextField(p2Input, { p2Input = it }, "P2", monospace = true, modifier = Modifier.weight(1f))
                    LabTextField(p3Input, { p3Input = it }, "P3", monospace = true, modifier = Modifier.weight(1f))
                }
                LabTextField(value = dataHexInput, onValueChange = { dataHexInput = it }, label = "APDU Data Hex (optional)", monospace = true)

                LabActionRow(
                    listOf(
                        LabAction("Transmit APDU", {
                            val ch = LabFormatters.parseFlexibleInt(channelIdInput)
                            val cla = LabFormatters.parseFlexibleInt(claInput)
                            val ins = LabFormatters.parseFlexibleInt(insInput)
                            val p1 = LabFormatters.parseFlexibleInt(p1Input)
                            val p2 = LabFormatters.parseFlexibleInt(p2Input)
                            val p3 = LabFormatters.parseFlexibleInt(p3Input)
                            if (ch == null || cla == null || ins == null || p1 == null || p2 == null || p3 == null) {
                                apduErrorMessage = "Invalid integer/hex APDU parameters."
                            } else {
                                apduBusy = true; apduErrorMessage = null; apduStatusMessage = null
                                scope.launch {
                                    val res = lab.transmitApdu(ch, cla, ins, p1, p2, p3, dataHexInput.trim())
                                    apduBusy = false
                                    res.onSuccess { apduRes ->
                                        apduHistory.add(0, apduRes)
                                        if (apduHistory.size > 10) apduHistory.removeAt(apduHistory.lastIndex)
                                        apduStatusMessage = "SW=${apduRes.statusWordHex} (success=${apduRes.isSuccess})"
                                    }.onFailure { apduErrorMessage = it.message ?: it.javaClass.simpleName }
                                }
                            }
                        }, enabled = !apduBusy),
                        LabAction("Close Ch", {
                            val ch = LabFormatters.parseFlexibleInt(channelIdInput)
                            if (ch == null) {
                                apduErrorMessage = "Invalid channel ID."
                            } else {
                                apduBusy = true; apduErrorMessage = null; apduStatusMessage = null
                                scope.launch {
                                    val res = lab.closeLogicalChannel(ch)
                                    apduBusy = false
                                    res.onSuccess { apduStatusMessage = "Close channel $ch returned $it" }
                                        .onFailure { apduErrorMessage = it.message ?: it.javaClass.simpleName }
                                }
                            }
                        }, style = LabActionStyle.OUTLINED, enabled = !apduBusy),
                    ),
                )

                apduErrorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
                apduStatusMessage?.let { LabBanner(it) }

                apduHistory.firstOrNull()?.let { latest ->
                    HorizontalDivider()
                    LabKeyValueList(
                        "Latest Channel" to "${latest.channelId}",
                        "Status Word" to "${latest.statusWordHex} (SW1=${latest.statusWord1}, SW2=${latest.statusWord2})",
                        "APDU Success" to latest.isSuccess.toString(),
                        "Payload Hex" to latest.payloadHex.ifEmpty { "(empty)" },
                        "Raw Response" to latest.responseHex.ifEmpty { "(empty)" },
                        monospace = true,
                    )
                }
            }
        }

        item {
            LabSectionCard(
                title = "USSD Request Runner",
                subtitle = "TelephonyManager.sendUssdRequest (API 26+, requires CALL_PHONE)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    LabBanner("USSD requests require Android 8.0 (API 26+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    LabTextField(value = ussdInput, onValueChange = { ussdInput = it }, label = "USSD Code", monospace = true)
                    LabQuickActions(
                        *listOf("*#06#", "*#21#", "*123#").map { preset -> preset to { ussdInput = preset } }.toTypedArray(),
                        style = LabActionStyle.OUTLINED,
                    )
                    LabActionRow(
                        listOf(
                            LabAction(if (ussdBusy) "Sending USSD..." else "Send USSD Request", {
                                ussdBusy = true; ussdError = null; ussdResult = null
                                scope.launch {
                                    val res = lab.sendUssdRequest(ussdInput.trim())
                                    ussdBusy = false
                                    res.onSuccess { ussdResult = it }
                                        .onFailure { ussdError = it.message ?: it.javaClass.simpleName }
                                }
                            }, enabled = !ussdBusy && ussdInput.isNotBlank()),
                        ),
                    )
                    ussdError?.let { LabBanner(it, tone = LabTone.ERROR) }
                    when (val resp = ussdResult) {
                        is UssdResponse.Success -> LabBanner("USSD Success (${resp.request}): ${resp.response}", tone = LabTone.SUCCESS)
                        is UssdResponse.Failure -> LabBanner("USSD Failure (${resp.request}) code=${resp.failureCode}: ${resp.message}", tone = LabTone.ERROR)
                        null -> Unit
                    }
                }
            }
        }

        item {
            LabSectionCard(
                title = "Cellular Network Scan",
                subtitle = "TelephonyManager.requestNetworkScan (API 28+, requires ACCESS_FINE_LOCATION)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    LabBanner("NetworkScan requires Android 9 (API 28+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    LabChipSelector(
                        options = listOf(false, true),
                        selected = isPeriodicScan,
                        onSelect = { isPeriodicScan = it },
                        labelProvider = { if (it) "Periodic" else "One-Shot" },
                    )
                    LabLabeledSlider("Search Periodicity", searchPeriodicitySec, { searchPeriodicitySec = it }, "${searchPeriodicitySec.roundToInt()}s", valueRange = 5f..30f)
                    LabLabeledSlider("Max Search Time", maxSearchTimeSec, { maxSearchTimeSec = it }, "${maxSearchTimeSec.roundToInt()}s", valueRange = 10f..120f)
                    LabSwitchRow("Incremental Results", incrementalResults, { incrementalResults = it })
                    if (incrementalResults) {
                        LabLabeledSlider("Incremental Periodicity", incrementalPeriodicitySec, { incrementalPeriodicitySec = it }, "${incrementalPeriodicitySec.roundToInt()}s", valueRange = 1f..10f)
                    }

                    val isScanning = scanJob?.isActive == true
                    LabActionRow(
                        buildList {
                            add(LabAction(if (isScanning) "Scanning..." else "Start Network Scan", {
                                scanJob?.cancel()
                                val scanType = if (isPeriodicScan) NetworkScanRequest.SCAN_TYPE_PERIODIC else NetworkScanRequest.SCAN_TYPE_ONE_SHOT
                                scanJob = scope.launch {
                                    lab.observeNetworkScan(
                                        scanType = scanType,
                                        searchPeriodicitySec = searchPeriodicitySec.roundToInt(),
                                        maxSearchTimeSec = maxSearchTimeSec.roundToInt(),
                                        incrementalResults = incrementalResults,
                                        incrementalResultsPeriodicitySec = incrementalPeriodicitySec.roundToInt(),
                                    ).catch { err ->
                                        scanSnapshot = NetworkScanSnapshot(status = NetworkScanStatus.ERROR, errorMessage = err.message ?: "Scan flow failed.")
                                    }.collect { scanSnapshot = it }
                                }
                            }, enabled = !isScanning))
                            if (isScanning) {
                                add(LabAction("Stop", { scanJob?.cancel(); scanJob = null }, style = LabActionStyle.OUTLINED))
                            }
                        },
                    )

                    scanSnapshot?.let { snap ->
                        HorizontalDivider()
                        LabKeyValueList(
                            *buildList {
                                add("Scan Status" to snap.status.name)
                                add("Cells Found" to "${snap.cells.size}")
                                add("Updated" to LabFormatters.formatTimestamp(snap.timestampMs))
                                snap.errorCode?.let { add("Error Code" to "$it") }
                            }.toTypedArray(),
                            monospace = true,
                        )
                        snap.errorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
                    }
                }
            }
        }

        val cells = scanSnapshot?.cells.orEmpty()
        if (cells.isNotEmpty()) {
            item { Text("Scanned Cells (${cells.size})", style = MaterialTheme.typography.titleMedium) }
            items(cells) { cell ->
                LabInfoSection(
                    "${cell.radioType} • ${cell.operatorAlphaLong ?: "Unknown Operator"}",
                    "PLMN (MCC-MNC)" to "${cell.mcc ?: "?"}-${cell.mnc ?: "?"}",
                    "Signal Strength" to (cell.signalStrengthDbm?.let { "$it dBm" } ?: "N/A"),
                    subtitle = if (cell.isRegistered) "Registered" else "Neighbor / Available",
                    monospace = true,
                )
            }
        }
    }
}
