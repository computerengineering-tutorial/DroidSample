package com.example.droidsample.ui.systempro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.droidsample.systempro.PrivacySandboxAndBugreportLab
import com.example.droidsample.systempro.PrivacySandboxSnapshot
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBooleanRow
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabSwitchRow
import com.example.droidsample.ui.common.LabTabPage
import com.example.droidsample.ui.common.LabTextField
import com.example.droidsample.ui.common.LabTone

/**
 * Interactive tab for `android.adservices.*` Privacy Sandbox probes (API 34+/35+)
 * and `android.os.BugreportManager` (API 29+/31+).
 */
@Composable
internal fun PrivacySandboxTab(
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val lab = remember(appContext) { PrivacySandboxAndBugreportLab(appContext) }

    var adsSdkName by remember { mutableStateOf(appContext.packageName) }
    var recordObservation by remember { mutableStateOf(false) }
    var sandboxSnapshot by remember { mutableStateOf(PrivacySandboxSnapshot()) }
    var bugreportProbe by remember { mutableStateOf(lab.probeBugreportManager()) }
    val logs = remember { mutableStateListOf<String>() }

    fun appendLog(entry: String) {
        logs.add(0, entry)
        if (logs.size > 40) logs.removeAt(logs.lastIndex)
    }

    LabTabPage(modifier = modifier) {
        item {
            LabSectionCard(
                title = "Privacy Sandbox (android.adservices.*)",
                subtitle = "Topics, AdId, AppSetId, Measurement & Protected APIs",
                badge = {
                    LabStatusBadge(
                        text = if (sandboxSnapshot.adServicesEnabled) "ENABLED" else "STATE: ${sandboxSnapshot.supported}",
                        tone = if (sandboxSnapshot.adServicesEnabled) LabTone.SUCCESS else LabTone.INFO,
                    )
                },
            ) {
                LabTextField(
                    value = adsSdkName,
                    onValueChange = { adsSdkName = it },
                    label = "Ads SDK Name (Topics)",
                )
                LabSwitchRow(
                    title = "Record Topics Observation",
                    subtitle = "Sets GetTopicsRequest.Builder.setShouldRecordObservation",
                    checked = recordObservation,
                    onCheckedChange = { recordObservation = it },
                )
                LabBooleanRow("AdServices Platform Supported", sandboxSnapshot.supported)
                LabBooleanRow(
                    "AdServicesState Enabled",
                    sandboxSnapshot.adServicesEnabled,
                    trueLabel = "Enabled",
                    falseLabel = "Disabled",
                )
                LabBooleanRow(
                    "Limit Ad Tracking",
                    sandboxSnapshot.limitAdTracking,
                    trueLabel = "Limited",
                    falseLabel = "Allowed",
                )
                LabBooleanRow(
                    "AdSelectionManager",
                    sandboxSnapshot.adSelectionAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabBooleanRow(
                    "CustomAudienceManager",
                    sandboxSnapshot.customAudienceAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabBooleanRow(
                    "ProtectedSignalsManager (35+)",
                    sandboxSnapshot.protectedSignalsAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabBooleanRow(
                    "OnDevicePersonalization (35+)",
                    sandboxSnapshot.onDevicePersonalizationAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabKeyValueList(
                    "AD_SERVICES Ext Version" to sandboxSnapshot.adServicesExtensionVersion.toString(),
                    "Topics Status" to sandboxSnapshot.topicsStatus,
                    "Topics / Encrypted" to "${sandboxSnapshot.topicsCount} / ${sandboxSnapshot.encryptedTopicsCount}",
                    "AdId" to sandboxSnapshot.adIdValue,
                    "AppSetId" to sandboxSnapshot.appSetIdValue,
                    "AppSet Scope" to sandboxSnapshot.appSetScope,
                    "Measurement API" to sandboxSnapshot.measurementApiStatus,
                    "Last Error" to (sandboxSnapshot.lastError ?: "None"),
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Probe All AdServices", {
                            lab.probeAdServices(
                                adsSdkName = adsSdkName,
                                recordObservation = recordObservation,
                            ) { result ->
                                sandboxSnapshot = result
                                appendLog("AdServices probe: enabled=${result.adServicesEnabled}, ext=${result.adServicesExtensionVersion}")
                            }
                        }),
                        LabAction("Query Topics", {
                            lab.queryTopics(adsSdkName, recordObservation) { status, count, enc ->
                                sandboxSnapshot = sandboxSnapshot.copy(
                                    topicsStatus = status,
                                    topicsCount = count,
                                    encryptedTopicsCount = enc,
                                )
                                appendLog("Topics: $status (enc=$enc)")
                            }
                        }, style = LabActionStyle.TONAL),
                        LabAction("Query Ad & AppSet IDs", {
                            lab.queryAdAndAppSetIds { adId, limit, appSetId, scope ->
                                sandboxSnapshot = sandboxSnapshot.copy(
                                    adIdValue = adId,
                                    limitAdTracking = limit,
                                    appSetIdValue = appSetId,
                                    appSetScope = scope,
                                )
                                appendLog("AdId=$adId (limit=$limit), AppSetId=$appSetId ($scope)")
                            }
                        }, style = LabActionStyle.OUTLINED),
                        LabAction("Measurement Status", {
                            lab.queryMeasurementStatus { status ->
                                sandboxSnapshot = sandboxSnapshot.copy(measurementApiStatus = status)
                                appendLog("Measurement API: $status")
                            }
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabSectionCard(
                title = "BugreportManager (API 29+/31+)",
                subtitle = "Connectivity bugreport & cancellation probes (requires DUMP)",
                badge = {
                    LabStatusBadge(
                        text = if (bugreportProbe.serviceAvailable) "READY" else "UNAVAILABLE",
                        tone = if (bugreportProbe.serviceAvailable) LabTone.INFO else LabTone.WARNING,
                    )
                },
            ) {
                LabBooleanRow("BugreportManager Supported", bugreportProbe.supported)
                LabBooleanRow(
                    "Bugreport Service Available",
                    bugreportProbe.serviceAvailable,
                    trueLabel = "Available",
                    falseLabel = "Unavailable",
                )
                LabKeyValueList(
                    "Status" to bugreportProbe.statusLabel,
                    "Last Error / Note" to (bugreportProbe.lastError ?: "None"),
                )
                LabActionRow(
                    actions = listOf(
                        LabAction("Probe Service", {
                            bugreportProbe = lab.probeBugreportManager()
                            appendLog("Bugreport probe: ${bugreportProbe.statusLabel}")
                        }),
                        LabAction("Start Connectivity Bugreport", {
                            lab.startConnectivityBugreport { status ->
                                bugreportProbe = bugreportProbe.copy(statusLabel = status)
                                appendLog(status)
                            }.fold(
                                onSuccess = { msg ->
                                    bugreportProbe = bugreportProbe.copy(statusLabel = msg, lastError = null)
                                    appendLog(msg)
                                    onShowMessage(msg)
                                },
                                onFailure = { err ->
                                    val msg = "${err::class.java.simpleName}: ${err.message}"
                                    bugreportProbe = bugreportProbe.copy(lastError = msg)
                                    appendLog("startConnectivityBugreport -> $msg")
                                    onShowMessage(msg)
                                },
                            )
                        }, style = LabActionStyle.TONAL),
                        LabAction("Cancel Bugreport", {
                            lab.cancelBugreport().fold(
                                onSuccess = {
                                    bugreportProbe = bugreportProbe.copy(statusLabel = "Cancelled", lastError = null)
                                    appendLog("cancelBugreport() succeeded")
                                    onShowMessage("Cancelled bugreport")
                                },
                                onFailure = { err ->
                                    val msg = "${err::class.java.simpleName}: ${err.message}"
                                    bugreportProbe = bugreportProbe.copy(lastError = msg)
                                    appendLog("cancelBugreport -> $msg")
                                    onShowMessage(msg)
                                },
                            )
                        }, style = LabActionStyle.OUTLINED),
                    ),
                )
            }
        }

        item {
            LabLogConsole(
                title = "Privacy Sandbox & Bugreport Log",
                logs = logs,
                onClear = { logs.clear() },
            )
        }
    }
}
