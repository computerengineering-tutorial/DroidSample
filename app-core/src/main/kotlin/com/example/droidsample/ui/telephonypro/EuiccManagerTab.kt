package com.example.droidsample.ui.telephonypro

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.EuiccProfileManager
import com.example.droidsample.telephonypro.EuiccStatusSnapshot

/** Tab for inspecting eSIM/eUICC status and card info, or showing an API 28+ requirement banner. */
@Composable
internal fun EuiccManagerTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(
                    title = "eSIM / EuiccManager",
                    subtitle = "Android 9 (API 28+) required"
                ) {
                    InfoBanner(
                        "EuiccManager and UiccCardInfo APIs require Android 9 (API 28+). " +
                            "Current device SDK is ${Build.VERSION.SDK_INT}."
                    )
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val manager = remember(context) { EuiccProfileManager(context.applicationContext) }
    EuiccManagerApi28Content(manager = manager, modifier = modifier)
}

/** API 28+ content displaying [EuiccProfileManager] status, card-scoped snapshots, and refresh controls. */
@OptIn(ExperimentalLayoutApi::class)
@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun EuiccManagerApi28Content(
    manager: EuiccProfileManager,
    modifier: Modifier = Modifier
) {
    val status by manager.status.collectAsState()
    var featureEnabled by remember { mutableStateOf(manager.isEuiccEnabled()) }
    var cardIdInput by rememberSaveable { mutableStateOf("") }
    var scopedSnapshot by remember { mutableStateOf<EuiccStatusSnapshot?>(null) }

    LaunchedEffect(Unit) {
        if (status == null) {
            manager.refresh()
            featureEnabled = manager.isEuiccEnabled()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(
                title = "eSIM / EuiccManager Inspector",
                subtitle = "Inspect eUICC hardware status, EID, OS version, memory & UICC slots"
            ) {
                Button(
                    onClick = {
                        manager.refresh()
                        featureEnabled = manager.isEuiccEnabled()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh eUICC Status")
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BooleanFlagChip("Feature + Enabled", featureEnabled)
                    status?.let { snap ->
                        BooleanFlagChip("EuiccManager.isEnabled", snap.isEnabled)
                        BooleanFlagChip("OTA Updatable", snap.isOtaUpdatable)
                    }
                }
            }
        }

        status?.let { snap ->
            item {
                EuiccSnapshotCard(
                    title = "Default eUICC Snapshot",
                    snapshot = snap
                )
            }
        }

        item {
            SectionCard(
                title = "Inspect by Card ID",
                subtitle = "EuiccManager.createForCardId(cardId) (API 29+)"
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    InfoBanner(
                        "createForCardId() and getUiccCardsInfo() require Android 10 (API 29+). " +
                            "Current SDK: ${Build.VERSION.SDK_INT}."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = cardIdInput,
                            onValueChange = { cardIdInput = it },
                            label = { Text("Card ID") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = cardIdInput.trim().toIntOrNull()
                                if (parsed != null) {
                                    scopedSnapshot = manager.inspectForCardId(parsed)
                                }
                            },
                            enabled = cardIdInput.trim().toIntOrNull() != null
                        ) {
                            Text("Inspect")
                        }
                    }
                }
            }
        }

        scopedSnapshot?.let { scoped ->
            item {
                EuiccSnapshotCard(
                    title = "Scoped eUICC Snapshot (cardId=${scoped.cardId})",
                    snapshot = scoped
                )
            }
        }

        val cards = status?.uiccCards.orEmpty()
        if (cards.isNotEmpty()) {
            item {
                Text(
                    text = "UICC / eUICC Cards (${cards.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(cards, key = { "${it.cardId}_${it.slotIndex}" }) { card ->
                SectionCard(
                    title = "Card ID ${card.cardId} • Slot ${card.slotIndex}",
                    subtitle = if (card.isEuicc) "Embedded UICC (eSIM)" else "Physical UICC"
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BooleanFlagChip("eUICC", card.isEuicc)
                        BooleanFlagChip("Removable", card.isRemovable)
                        BooleanFlagChip("MEP Supported", card.isMultipleEnabledProfilesSupported)
                    }
                    KeyValueRow("Physical Slot Index", card.physicalSlotIndex.toString(), monospace = true)
                    KeyValueRow("EID", card.eid ?: "N/A", monospace = true)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        OutlinedButton(
                            onClick = {
                                cardIdInput = card.cardId.toString()
                                scopedSnapshot = manager.inspectForCardId(card.cardId)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Inspect Card ${card.cardId} via createForCardId")
                        }
                    }
                }
            }
        } else if (status != null) {
            item {
                SectionCard(
                    title = "UICC Cards",
                    subtitle = "TelephonyManager.getUiccCardsInfo() (API 29+)"
                ) {
                    Text(
                        text = "No UICC card metadata returned (may require READ_PHONE_STATE or API 29+).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Card rendering the fields and any error message from an [EuiccStatusSnapshot]. */
@Composable
private fun EuiccSnapshotCard(
    title: String,
    snapshot: EuiccStatusSnapshot
) {
    SectionCard(
        title = title,
        subtitle = "Captured at ${formatTimestamp(snapshot.timestampMs)}"
    ) {
        if (snapshot.errorMessage != null) {
            ErrorBanner(snapshot.errorMessage)
        }
        KeyValueRow("Enabled", snapshot.isEnabled.toString())
        KeyValueRow("EID", snapshot.eid ?: "Unavailable", monospace = true)
        KeyValueRow("OS Version", snapshot.osVersion ?: "Unavailable", monospace = true)
        KeyValueRow(
            label = "Available Memory (API 35+)",
            value = snapshot.availableMemoryBytes?.let { "$it bytes" } ?: "Unavailable",
            monospace = true
        )
        KeyValueRow("OTA Updatable", snapshot.isOtaUpdatable.toString())
        if (snapshot.cardId != null) {
            HorizontalDivider()
            KeyValueRow("Scoped Card ID", snapshot.cardId.toString(), monospace = true)
        }
    }
}
