package com.example.droidsample.ui.identity

import android.os.Build
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.identity.AutofillDiagnosticsHelper
import com.example.droidsample.identity.AutofillStatusReport

/**
 * Tab for inspecting Autofill framework diagnostics and testing session lifecycle calls.
 */
@Composable
internal fun AutofillTab(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Autofill Framework Diagnostics",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Inspect AutofillManager availability, active autofill service, and test session lifecycle calls.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && AutofillDiagnosticsHelper.isApiSupported()) {
            AutofillSupportedContent()
        } else {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "AutofillManager Unavailable",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Android Autofill Framework requires API 26 (Android 8.0) or higher. Current SDK: ${Build.VERSION.SDK_INT}.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * Interactive Autofill diagnostics UI shown on API 26+ devices where Autofill is supported.
 */
@RequiresApi(Build.VERSION_CODES.O)
@Composable
private fun AutofillSupportedContent() {
    val context = LocalContext.current
    val helper = remember(context) { AutofillDiagnosticsHelper(context) }
    val status by helper.status.collectAsStateWithLifecycle()

    var oneShotSnapshot by remember { mutableStateOf<AutofillStatusReport?>(null) }
    var lastActionFeedback by remember { mutableStateOf<String?>(null) }
    var targetEditText by remember { mutableStateOf<EditText?>(null) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Live Autofill Status (StateFlow)",
                style = MaterialTheme.typography.titleSmall
            )
            StatusRow(
                label = "isAutofillSupported",
                value = status.isSupported.toString(),
                isHighlighted = status.isSupported
            )
            StatusRow(
                label = "isEnabled",
                value = status.isEnabled.toString(),
                isHighlighted = status.isEnabled
            )
            StatusRow(
                label = "hasEnabledAutofillServices",
                value = status.hasEnabledAutofillServices.toString(),
                isHighlighted = status.hasEnabledAutofillServices
            )
            StatusRow(
                label = "Service Component (API 28+)",
                value = status.serviceComponentName ?: if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                    "Requires API 28+"
                } else {
                    "None"
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val updated = helper.refreshStatus()
                        lastActionFeedback = "refreshStatus() -> isEnabled=${updated.isEnabled}"
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh")
                }
                OutlinedButton(
                    onClick = {
                        oneShotSnapshot = helper.inspectStatus()
                        lastActionFeedback = "inspectStatus() read without mutating StateFlow"
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect")
                }
            }
        }
    }

    if (oneShotSnapshot != null) {
        val snap = oneShotSnapshot!!
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "One-Shot inspectStatus() Snapshot",
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "supported=${snap.isSupported}, enabled=${snap.isEnabled}, " +
                        "hasServices=${snap.hasEnabledAutofillServices}, service=${snap.serviceComponentName ?: "null"}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Autofill Session Sandbox",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "Native Android EditText views with AUTOFILL_HINT_USERNAME & AUTOFILL_HINT_PASSWORD:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AndroidView(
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
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val view = targetEditText
                    val requested = if (view != null) helper.requestAutofill(view) else false
                    lastActionFeedback = if (requested) {
                        "requestAutofill(view) dispatched"
                    } else {
                        "requestAutofill(view) returned false (unsupported or disabled)"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Request Autofill on Username Field")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val committed = helper.commit()
                        lastActionFeedback = "commit() returned $committed"
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Commit")
                }
                OutlinedButton(
                    onClick = {
                        val cancelled = helper.cancel()
                        lastActionFeedback = "cancel() returned $cancelled"
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Cancel")
                }
            }
        }
    }

    if (lastActionFeedback != null) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = lastActionFeedback!!,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
