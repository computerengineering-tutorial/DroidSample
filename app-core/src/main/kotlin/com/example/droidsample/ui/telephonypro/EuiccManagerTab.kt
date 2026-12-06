package com.example.droidsample.ui.telephonypro

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.droidsample.telephonypro.DownloadableSubscriptionPreview
import com.example.droidsample.telephonypro.EuiccProfileManager
import com.example.droidsample.telephonypro.EuiccStatusSnapshot
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabQuickActions
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Tab for inspecting eSIM/eUICC status and card info, or showing an API 28+ requirement banner.
 */
@Composable
internal fun EuiccManagerTab(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        LabTabPage(modifier = modifier) {
            item {
                LabSectionCard(title = "eSIM / EuiccManager", subtitle = "Android 9 (API 28+) required") {
                    LabBanner("EuiccManager and UiccCardInfo APIs require Android 9 (API 28+). Current device SDK is ${Build.VERSION.SDK_INT}.")
                }
            }
        }
        return
    }
    val context = LocalContext.current
    val manager = remember(context) { EuiccProfileManager(context.applicationContext) }
    EuiccManagerApi28Content(manager = manager, modifier = modifier)
}

/**
 * API 28+ content displaying [EuiccProfileManager] status, card-scoped snapshots, and refresh controls.
 */
@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun EuiccManagerApi28Content(
    manager: EuiccProfileManager,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status by manager.status.collectAsState()
    var featureEnabled by remember { mutableStateOf(manager.isEuiccEnabled()) }
    var cardIdInput by rememberSaveable { mutableStateOf("") }
    var scopedSnapshot by remember { mutableStateOf<EuiccStatusSnapshot?>(null) }
    var activationCodeInput by rememberSaveable { mutableStateOf("LPA:1\$smdp.example.com\$MATCHING-ID") }
    var activationPreview by remember { mutableStateOf<DownloadableSubscriptionPreview?>(null) }
    var intentLaunchNotice by remember { mutableStateOf<String?>(null) }
    var opStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (status == null) {
            manager.refresh()
            featureEnabled = manager.isEuiccEnabled()
        }
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "eSIM / EuiccManager Inspector",
                subtitle = "Inspect eUICC hardware status, EID, OS version, memory & UICC slots",
            ) {
                LabQuickActions("Refresh eUICC Status" to {
                    manager.refresh()
                    featureEnabled = manager.isEuiccEnabled()
                }, style = LabActionStyle.FILLED)
                LabBooleanList(
                    *buildList {
                        add("Feature + Enabled" to featureEnabled)
                        status?.let {
                            add("EuiccManager.isEnabled" to it.isEnabled)
                            add("OTA Updatable" to it.isOtaUpdatable)
                        }
                    }.toTypedArray(),
                    trueLabel = "YES",
                    falseLabel = "NO",
                )
            }
        }

        status?.let { snap ->
            item { EuiccSnapshotCard(title = "Default eUICC Snapshot", snapshot = snap) }
        }

        item {
            LabSectionCard(
                title = "Inspect by Card ID",
                subtitle = "EuiccManager.createForCardId(cardId) (API 29+)",
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    LabBanner("createForCardId() and getUiccCardsInfo() require Android 10 (API 29+). Current SDK: ${Build.VERSION.SDK_INT}.")
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LabTextField(
                            value = cardIdInput,
                            onValueChange = { cardIdInput = it },
                            label = "Card ID",
                            keyboardType = KeyboardType.Number,
                            monospace = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { cardIdInput.trim().toIntOrNull()?.let { scopedSnapshot = manager.inspectForCardId(it) } },
                            enabled = cardIdInput.trim().toIntOrNull() != null,
                        ) { Text("Inspect") }
                    }
                }
            }
        }

        scopedSnapshot?.let { scoped ->
            item { EuiccSnapshotCard(title = "Scoped eUICC Snapshot (cardId=${scoped.cardId})", snapshot = scoped) }
        }

        val cards = status?.uiccCards.orEmpty()
        if (cards.isNotEmpty()) {
            item { Text("UICC / eUICC Cards (${cards.size})", style = MaterialTheme.typography.titleMedium) }
            items(cards, key = { "${it.cardId}_${it.slotIndex}" }) { card ->
                LabSectionCard(
                    title = "Card ID ${card.cardId} • Slot ${card.slotIndex}",
                    subtitle = if (card.isEuicc) "Embedded UICC (eSIM)" else "Physical UICC",
                ) {
                    LabBooleanList(
                        "eUICC" to card.isEuicc,
                        "Removable" to card.isRemovable,
                        "MEP Supported" to card.isMultipleEnabledProfilesSupported,
                        trueLabel = "YES",
                        falseLabel = "NO",
                    )
                    LabKeyValueList(
                        "Physical Slot Index" to "${card.physicalSlotIndex}",
                        "EID" to (card.eid ?: "N/A"),
                        monospace = true,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        LabQuickActions("Inspect Card ${card.cardId} via createForCardId" to {
                            cardIdInput = card.cardId.toString()
                            scopedSnapshot = manager.inspectForCardId(card.cardId)
                        }, style = LabActionStyle.OUTLINED)
                    }
                }
            }
        } else if (status != null) {
            item {
                LabSectionCard(title = "UICC Cards", subtitle = "TelephonyManager.getUiccCardsInfo() (API 29+)") {
                    LabBanner("No UICC card metadata returned (may require READ_PHONE_STATE or API 29+).")
                }
            }
        }

        item {
            LabCommandCard(
                title = "DownloadableSubscription Inspector",
                subtitle = "DownloadableSubscription.forActivationCode(lpa) (API 28+)",
                value = activationCodeInput,
                onValueChange = { activationCodeInput = it },
                fieldLabel = "LPA Activation Code",
                buttonLabel = "Build & Inspect DownloadableSubscription",
                onExecute = { activationPreview = manager.inspectActivationCode(activationCodeInput) },
                monospace = true,
                extraContent = activationPreview?.let { preview ->
                    {
                        if (preview.errorMessage != null) {
                            LabBanner(preview.errorMessage, tone = LabTone.ERROR)
                        } else {
                            LabBooleanRow("Valid Subscription", preview.isValid, trueLabel = "YES", falseLabel = "NO")
                            LabKeyValueList(
                                "Encoded Activation Code" to (preview.encodedActivationCode ?: "N/A"),
                                "Confirmation Code" to (preview.confirmationCode ?: "None"),
                                monospace = true,
                            )
                        }
                    }
                },
            )
        }

        item {
            LabSectionCard(
                title = "System eSIM Management Intents",
                subtitle = "ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS & ACTION_START_EUICC_ACTIVATION",
            ) {
                LabQuickActions(
                    "Manage eSIMs" to {
                        val intent = manager.createManageEmbeddedSubscriptionsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        intentLaunchNotice = runCatching { context.startActivity(intent); "Launched ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS." }
                            .getOrElse { "No system eSIM manager activity handled ACTION_MANAGE_EMBEDDED_SUBSCRIPTIONS: ${it.message}" }
                    },
                    "Start Activation" to {
                        val intent = manager.createStartEuiccActivationIntent(useQrScanner = true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        intentLaunchNotice = runCatching { context.startActivity(intent); "Launched eUICC activation flow." }
                            .getOrElse { "No system eSIM activation activity available: ${it.message}" }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                intentLaunchNotice?.let { LabBanner(it) }
            }
        }

        item {
            LabSectionCard(
                title = "eUICC Profile Operations (API 28+ / 33+)",
                subtitle = "downloadSubscription, switchToSubscription, deleteSubscription, updateSubscriptionNickname, isSimPortAvailable, startResolutionActivity",
            ) {
                val callbackIntent = remember(context) {
                    PendingIntent.getBroadcast(
                        context,
                        0,
                        Intent("com.example.droidsample.EUICC_CALLBACK"),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }
                LabQuickActions(
                    "Download Profile" to {
                        opStatus = manager.downloadSubscriptionProfile(activationCodeInput, false, callbackIntent)
                            .getOrElse { "Download failed: ${it.message}" }
                    },
                    "Switch Profile" to {
                        opStatus = manager.switchSubscriptionProfile(1, 0, callbackIntent)
                            .getOrElse { "Switch failed: ${it.message}" }
                    },
                    "Delete Profile" to {
                        opStatus = manager.deleteSubscriptionProfile(1, callbackIntent)
                            .getOrElse { "Delete failed: ${it.message}" }
                    },
                    "Update Nickname" to {
                        opStatus = manager.updateSubscriptionNicknameCompat(1, "DroidSample eSIM", callbackIntent)
                            .getOrElse { "Nickname failed: ${it.message}" }
                    },
                    "Check Port 0" to {
                        opStatus = "SIM port 0 available (API 33+): ${manager.isSimPortAvailableCompat(0) ?: "Unavailable"}"
                    },
                    "Start Resolution" to {
                        opStatus = manager.startResolutionActivitySafely(context as? Activity, 9001, Intent(), callbackIntent)
                            .getOrElse { "Resolution guarded: ${it.message}" }
                    },
                    style = LabActionStyle.OUTLINED,
                )
                opStatus?.let { LabBanner(it) }
            }
        }
    }
}

/**
 * Card rendering the fields and any error message from an [EuiccStatusSnapshot].
 */
@Composable
private fun EuiccSnapshotCard(
    title: String,
    snapshot: EuiccStatusSnapshot,
) {
    LabSectionCard(title = title, subtitle = "Captured at ${LabFormatters.formatTimestamp(snapshot.timestampMs)}") {
        snapshot.errorMessage?.let { LabBanner(it, tone = LabTone.ERROR) }
        LabKeyValueList(
            "Enabled" to snapshot.isEnabled.toString(),
            "EID" to (snapshot.eid ?: "Unavailable"),
            "OS Version" to (snapshot.osVersion ?: "Unavailable"),
            "Available Memory (API 35+)" to (snapshot.availableMemoryBytes?.let { "$it bytes" } ?: "Unavailable"),
            "OTA Updatable" to snapshot.isOtaUpdatable.toString(),
            monospace = true,
        )
        snapshot.cardId?.let { cardId ->
            HorizontalDivider()
            LabKeyValueList("Scoped Card ID" to cardId.toString(), monospace = true)
        }
    }
}
