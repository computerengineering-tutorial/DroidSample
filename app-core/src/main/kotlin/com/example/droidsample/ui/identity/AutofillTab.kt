package com.example.droidsample.ui.identity

import android.os.Build
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.AppAutofillService
import com.example.droidsample.identity.AutofillDiagnosticsHelper
import com.example.droidsample.identity.AutofillStatusReport
import com.example.droidsample.identity.AutofillTransformationDiagnostics
import com.example.droidsample.identity.AutofillValidatorsSnapshot
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTone

/** Tab for inspecting Autofill framework diagnostics and testing session lifecycle calls. */
@Composable
internal fun AutofillTab(modifier: Modifier = Modifier) {
    LabScrollPage(modifier = modifier) {
        LabBanner(
            title = "Autofill Framework Diagnostics",
            message = "Inspect AutofillManager availability, field classification, AutofillCallback events, and AppAutofillService.",
            tone = LabTone.INFO,
            icon = Icons.Default.Password,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && AutofillDiagnosticsHelper.isApiSupported()) {
            AutofillSupportedContent()
        } else {
            LabBanner(
                title = "AutofillManager Unavailable",
                message = "Android Autofill Framework requires API 26 (Android 8.0) or higher. Current SDK: ${Build.VERSION.SDK_INT}.",
                tone = LabTone.ERROR,
            )
        }
    }
}

/** Interactive Autofill diagnostics UI shown on API 26+ devices where Autofill is supported. */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun AutofillSupportedContent() {
    val context = LocalContext.current
    val helper = remember(context) { AutofillDiagnosticsHelper(context) }
    val status by helper.status.collectAsStateWithLifecycle()
    val callbackEvents by helper.callbackEvents.collectAsStateWithLifecycle()

    var oneShotSnapshot by remember { mutableStateOf<AutofillStatusReport?>(null) }
    var transformDiagnostics by remember { mutableStateOf<AutofillTransformationDiagnostics?>(null) }
    var validatorsSnapshot by remember { mutableStateOf<AutofillValidatorsSnapshot?>(null) }
    var lastActionFeedback by remember { mutableStateOf<String?>(null) }
    var targetEditText by remember { mutableStateOf<EditText?>(null) }

    DisposableEffect(helper) {
        onDispose { helper.unregisterCallback() }
    }

    LabSectionCard(title = "Live Autofill Status (StateFlow)") {
        AutofillStatusDetails(status)
        LabActionRow(
            listOf(
                LabAction("Refresh", icon = Icons.Default.Refresh, onClick = {
                    val updated = helper.refreshStatus()
                    lastActionFeedback = "refreshStatus() -> isEnabled=${updated.isEnabled}"
                }),
                LabAction("Inspect", icon = Icons.Default.Search, style = LabActionStyle.OUTLINED, onClick = {
                    oneShotSnapshot = helper.inspectStatus()
                    lastActionFeedback = "inspectStatus() read without mutating StateFlow"
                }),
                LabAction("Register Callback", icon = Icons.Default.NotificationsActive, style = LabActionStyle.OUTLINED, onClick = {
                    lastActionFeedback = "registerCallback() -> ${helper.registerCallback()}"
                }),
                LabAction("Unregister Callback", style = LabActionStyle.OUTLINED, onClick = {
                    lastActionFeedback = "unregisterCallback() -> ${helper.unregisterCallback()}"
                }),
            ),
        )
    }

    oneShotSnapshot?.let { snap ->
        LabSectionCard(title = "One-Shot inspectStatus() Snapshot", tone = LabTone.INFO) {
            AutofillStatusDetails(snap)
        }
    }

    LabSectionCard(
        title = "Autofill Session Sandbox",
        subtitle = "Native Android EditText views with AUTOFILL_HINT_USERNAME & AUTOFILL_HINT_PASSWORD",
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    val usernameField = EditText(ctx).apply {
                        hint = "Username"
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                        setAutofillHints(View.AUTOFILL_HINT_USERNAME)
                        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                    }
                    val passwordField = EditText(ctx).apply {
                        hint = "Password"
                        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                        setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
                        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
                    }
                    targetEditText = usernameField
                    addView(usernameField)
                    addView(passwordField)
                }
            },
        )
        LabActionRow(
            listOf(
                LabAction("Request Autofill", onClick = {
                    val requested = targetEditText?.let { helper.requestAutofill(it) } ?: false
                    lastActionFeedback = if (requested) "requestAutofill(view) dispatched" else "requestAutofill(view) returned false"
                }),
                LabAction("Show Fill Dialog", style = LabActionStyle.OUTLINED, onClick = {
                    lastActionFeedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val shown = targetEditText?.let { helper.showAutofillDialog(it) } ?: false
                        "showAutofillDialog(view) -> $shown"
                    } else {
                        "showAutofillDialog() requires API 33+"
                    }
                }),
                LabAction("Notify View Lifecycle", style = LabActionStyle.OUTLINED, onClick = {
                    val ok = targetEditText?.let { helper.notifyViewLifecycleSample(it, true) } ?: false
                    lastActionFeedback = "notifyViewLifecycleSample() -> $ok"
                }),
                LabAction("Commit", icon = Icons.Default.CheckCircle, style = LabActionStyle.OUTLINED, onClick = {
                    lastActionFeedback = "commit() returned ${helper.commit()}"
                }),
                LabAction("Cancel", icon = Icons.Default.Close, style = LabActionStyle.OUTLINED, onClick = {
                    lastActionFeedback = "cancel() returned ${helper.cancel()}"
                }),
            ),
        )
    }

    LabSectionCard(
        title = "Field Classification & Service Controls",
        subtitle = "UserData configuration (API 28+) and service opt-out",
    ) {
        LabActionRow(
            listOf(
                LabAction("Set Sample UserData", style = LabActionStyle.TONAL, onClick = {
                    lastActionFeedback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        "configureSampleUserData() -> ${helper.configureSampleUserData("droidsample-ud", "demo@droidsample.dev")}"
                    } else {
                        "setUserData() requires API 28+"
                    }
                }),
                LabAction("Build Transformations & Classification", style = LabActionStyle.OUTLINED, onClick = {
                    transformDiagnostics = helper.buildTransformationAndClassificationDiagnostics(targetEditText)
                    lastActionFeedback = "Built Autofill transformation & FieldClassification diagnostics"
                }),
                LabAction("Inspect Validators & Sanitizers", style = LabActionStyle.OUTLINED, onClick = {
                    validatorsSnapshot = helper.inspectAutofillValidatorsAndSanitizers(targetEditText)
                    lastActionFeedback = "Inspected Autofill validators & sanitizers"
                }),
                LabAction("Disable Autofill Services", style = LabActionStyle.DESTRUCTIVE, onClick = {
                    lastActionFeedback = "disableAutofillServices() -> ${helper.disableAutofillServices()}"
                }),
            ),
        )
        transformDiagnostics?.let { diag ->
            LabKeyValueList(
                "DateTransformation (27+)" to diag.dateTransformationSummary,
                "CharSequenceTransformation (27+)" to diag.charSequenceTransformationSummary,
                "BatchUpdates (28+)" to diag.batchUpdatesSummary,
                "FieldClassification (34+)" to diag.fieldClassificationSummary,
                monospace = true,
            )
        }
        validatorsSnapshot?.let { snap ->
            LabBooleanList(
                "Validators Supported (27+)" to snap.isValidatorsSupported,
                "Sanitizers Supported (28+)" to snap.isSanitizersSupported,
                trueLabel = "Yes",
                falseLabel = "No",
            )
            LabKeyValueList(
                "LuhnChecksumValidator (27+)" to snap.luhnValidatorSummary,
                "RegexValidator (27+)" to snap.regexValidatorSummary,
                "DateValueSanitizer (28+)" to snap.dateSanitizerSummary,
                "SaveInfo.Builder (27–28+)" to snap.saveInfoSummary,
                monospace = true,
                copyable = true,
            )
        }
    }

    LabLogConsole(
        title = "AutofillCallback & Session Events",
        logs = callbackEvents,
        onClear = { helper.clearEvents() },
        emptyMessage = "Register AutofillCallback or run a sandbox action to observe events.",
    )

    LabCollapsibleSection(title = "AppAutofillService & Intent Extras", initialExpanded = false) {
        LabKeyValueList(items = AppAutofillService.describeCapabilities(context), monospace = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val inlinePres = remember(context) { AppAutofillService.buildSampleInlinePresentation(context, "Demo Chip") }
            val inlineViewReady = remember { AppAutofillService.configureInlineContentView(null, true) }
            LabKeyValueRow(
                label = "Sample InlinePresentation",
                value = "pinned=${inlinePres.isPinned}, min=${inlinePres.inlinePresentationSpec.minSize}, viewConfigured=$inlineViewReady",
                monospace = true,
            )
        }
        LabKeyValueRow(
            label = "Supported Intent Extras",
            value = helper.supportedIntentExtras().joinToString("\n"),
            monospace = true,
            maxLines = 6,
        )
    }

    lastActionFeedback?.let { LabBanner(message = it, tone = LabTone.INFO) }
}

/** Renders all fields of an [AutofillStatusReport]. */
@Composable
private fun AutofillStatusDetails(report: AutofillStatusReport) {
    LabBooleanList(
        "isAutofillSupported" to report.isSupported,
        "isEnabled" to report.isEnabled,
        "hasEnabledAutofillServices" to report.hasEnabledAutofillServices,
        "isFieldClassificationEnabled" to report.isFieldClassificationEnabled,
        trueLabel = "true",
        falseLabel = "false",
    )
    LabKeyValueList(
        "Service Component (API 28+)" to (report.serviceComponentName ?: "None"),
        "Default Classification Algo" to (report.defaultClassificationAlgorithm ?: "None"),
        "Available Algos" to (report.availableClassificationAlgorithms.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "None"),
        "UserData ID" to (report.userDataId ?: "None"),
        "Next AutofillId" to (report.nextAutofillId ?: "Unavailable"),
        monospace = true,
    )
}
