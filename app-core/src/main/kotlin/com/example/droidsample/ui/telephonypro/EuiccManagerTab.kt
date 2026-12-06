package com.example.droidsample.ui.telephonypro

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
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
import com.example.droidsample.telephonypro.DownloadableSubscriptionPreview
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
    val context = LocalContext.current
    val status by manager.status.collectAsState()
    var featureEnabled by remember { mutableStateOf(manager.isEuiccEnabled()) }
    var cardIdInput by rememberSaveable { mutableStateOf("") }
    var scopedSnapshot by remember { mutableStateOf<EuiccStatusSnapshot?>(null) }
    var activationCodeInput by rememberSaveable { mutableStateOf("LPA:1\$smdp.example.com\$MATCHING-ID") }
    var activationPreview by remember { mutableStateOf<DownloadableSubscriptionPreview?>(null) }
    var intentLaunchNotice by remember { mutableStateOf<String?>(null) }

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

        item {
            SectionCard(
                title = "DownloadableSubscription Inspector",
                subtitle = "DownloadableSubscription.forActivationCode(lpa) (API 28+)"
            ) {
                OutlinedTextField(
                    value = activationCodeInput,
                    onValueChange = { activationCodeInput = it },
                    label = { Text("LPA Activation Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        activationPreview = manager.inspectActivationCode(activationCodeInput)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Build & Inspect DownloadableSubscription")
                }
                activationPreview?.let { preview ->
                    if (preview.errorMessage != null) {
                        ErrorBanner(preview.errorMessage)
                    } else {
                        BooleanFlagChip("Valid Subscription", preview.isValid)
                        KeyValueRow(
                            label = "Encoded Activation Code",
                            value = preview.encodedActivationCode ?: "N/A",
                            monospace = true
                        )
                        KeyValueRow(
                            label = "Confirmation Code",
                            value = preview.confirmationCode ?: "None",
                            monospace = true
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "System eSIM Management Intents",
                subtitle = "ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS & ACTION_START_EUICC_ACTIVATION"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val intent = manager.createManageEmbeddedSubscriptionsIntent()
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            intentLaunchNotice = try {
                                context.startActivity(intent)
                                "Launched ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS."
                            } catch (t: Throwable) {
                                "No system eSIM manager activity handled ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS: ${t.message}"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Manage eSIMs")
                    }
                    OutlinedButton(
                        onClick = {
                            val intent = manager.createStartEuiccActivationIntent(useQrScanner = true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            intentLaunchNotice = try {
                                context.startActivity(intent)
                                "Launched eUICC activation flow."
                            } catch (t: Throwable) {
                                "No system eSIM activation activity available: ${t.message}"
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Start Activation")
                    }
                }
                intentLaunchNotice?.let { notice ->
                    InfoBanner(notice)
                }
            }
        }

        item {
            SectionCard(
                title = "eUICC Profile Operations (API 28+ / 33+)",
                subtitle = "downloadSubscription, switchToSubscription, deleteSubscription, updateSubscriptionNickname, isSimPortAvailable, startResolutionActivity"
            ) {
                var opStatus by remember { mutableStateOf<String?>(null) }
                val callbackIntent = remember(context) {
                    PendingIntent.getBroadcast(
                        context,
                        0,
                        Intent("com.example.droidsample.EUICC_CALLBACK"),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        opStatus = manager.downloadSubscriptionProfile(
                            activationCode = activationCodeInput,
                            switchAfterDownload = false,
                            callbackIntent = callbackIntent
                        ).getOrElse { "Download failed: ${it.message}" }
                    }) {
                        Text("Download Profile")
                    }
                    OutlinedButton(onClick = {
                        opStatus = manager.switchSubscriptionProfile(
                            subscriptionId = 1,
                            portIndex = 0,
                            callbackIntent = callbackIntent
                        ).getOrElse { "Switch failed: ${it.message}" }
                    }) {
                        Text("Switch Profile")
                    }
                    OutlinedButton(onClick = {
                        opStatus = manager.deleteSubscriptionProfile(
                            subscriptionId = 1,
                            callbackIntent = callbackIntent
                        ).getOrElse { "Delete failed: ${it.message}" }
                    }) {
                        Text("Delete Profile")
                    }
                    OutlinedButton(onClick = {
                        opStatus = manager.updateSubscriptionNicknameCompat(
                            subscriptionId = 1,
                            nickname = "DroidSample eSIM",
                            callbackIntent = callbackIntent
                        ).getOrElse { "Nickname failed: ${it.message}" }
                    }) {
                        Text("Update Nickname")
                    }
                    OutlinedButton(onClick = {
                        val avail = manager.isSimPortAvailableCompat(0)
                        opStatus = "SIM port 0 available (API 33+): ${avail ?: "Unavailable"}"
                    }) {
                        Text("Check Port 0")
                    }
                    OutlinedButton(onClick = {
                        opStatus = manager.startResolutionActivitySafely(
                            activity = context as? Activity,
                            requestCode = 9001,
                            resultIntent = Intent(),
                            callbackIntent = callbackIntent
                        ).getOrElse { "Resolution guarded: ${it.message}" }
                    }) {
                        Text("Start Resolution")
                    }
                }
                opStatus?.let { InfoBanner(it) }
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
