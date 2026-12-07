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
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.AutofillDiagnosticsHelper
import com.example.droidsample.identity.AutofillStatusReport
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabKeyValueRow
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabTone

/** Tab for inspecting Autofill framework diagnostics and testing session lifecycle calls. */
@Composable
internal fun AutofillTab(modifier: Modifier = Modifier) {
    LabScrollPage(modifier = modifier) {
        LabBanner(
            title = "Autofill Framework Diagnostics",
            message = "Inspect AutofillManager availability, active autofill service, and test session lifecycle calls.",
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

    var oneShotSnapshot by remember { mutableStateOf<AutofillStatusReport?>(null) }
    var lastActionFeedback by remember { mutableStateOf<String?>(null) }
    var targetEditText by remember { mutableStateOf<EditText?>(null) }

    LabSectionCard(title = "Live Autofill Status (StateFlow)") {
        LabBooleanList(
            "isAutofillSupported" to status.isSupported,
            "isEnabled" to status.isEnabled,
            "hasEnabledAutofillServices" to status.hasEnabledAutofillServices,
            trueLabel = "true",
            falseLabel = "false",
        )
        LabKeyValueRow(
            label = "Service Component (API 28+)",
            value = status.serviceComponentName ?: if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) "Requires API 28+" else "None",
            monospace = true,
        )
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
            ),
        )
    }

    oneShotSnapshot?.let { snap ->
        LabBanner(
            title = "One-Shot inspectStatus() Snapshot",
            message = "supported=${snap.isSupported}, enabled=${snap.isEnabled}, hasServices=${snap.hasEnabledAutofillServices}, service=${snap.serviceComponentName ?: "null"}",
            tone = LabTone.INFO,
        )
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
                    lastActionFeedback = if (requested) "requestAutofill(view) dispatched" else "requestAutofill(view) returned false (unsupported or disabled)"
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

    lastActionFeedback?.let { LabBanner(message = it, tone = LabTone.INFO) }
}
