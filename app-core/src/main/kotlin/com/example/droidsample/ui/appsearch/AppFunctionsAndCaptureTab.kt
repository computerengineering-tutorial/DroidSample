package com.example.droidsample.ui.appsearch

import android.app.appfunctions.AppFunctionManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.appsearch.AppFunctionStateSnapshot
import com.example.droidsample.appsearch.AppSearchAiManager
import com.example.droidsample.appsearch.ContentCaptureSnapshot
import kotlinx.coroutines.launch

private val SAMPLE_FUNCTION_IDS = listOf(
    "com.example.droidsample.searchNotes",
    "com.example.droidsample.createNote",
    "com.example.droidsample.summarizePage"
)

/**
 * Interactive tab for inspecting and toggling `AppFunctionManager` (API 36)
 * and `ContentCaptureManager` (API 29+).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppFunctionsAndCaptureTab(
    manager: AppSearchAiManager,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appFunctionsSupported = remember { manager.isAppFunctionsSupported() }
    var functionId by remember { mutableStateOf(SAMPLE_FUNCTION_IDS.first()) }
    var targetPackage by remember { mutableStateOf(context.packageName) }
    var executionQuery by remember { mutableStateOf("AppSearch") }
    var functionSnapshot by remember { mutableStateOf<AppFunctionStateSnapshot?>(null) }
    var executionOutput by remember { mutableStateOf<String?>(null) }

    var captureSnapshot by remember { mutableStateOf(manager.inspectContentCapture()) }
    var locusIdInput by remember { mutableStateOf("locus-notes-1") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: AppFunctionManager (API 36)
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "AppFunctionManager (API 36)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (appFunctionsSupported) {
                            "Supported on Android 16 (API ${Build.VERSION.SDK_INT})"
                        } else {
                            "Requires Android 16 (API 36). Current API: ${Build.VERSION.SDK_INT}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (appFunctionsSupported) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SAMPLE_FUNCTION_IDS.forEach { sampleId ->
                            AssistChip(
                                onClick = { functionId = sampleId },
                                label = { Text(sampleId.substringAfterLast('.')) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = functionId,
                        onValueChange = { functionId = it },
                        label = { Text("Function Identifier") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = appFunctionsSupported && functionId.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    manager.queryAppFunctionState(functionId.trim())
                                        .onSuccess {
                                            functionSnapshot = it
                                            onShowMessage("Queried $functionId")
                                        }
                                        .onFailure { onShowMessage(it.message ?: "Query failed") }
                                }
                            }
                        ) {
                            Text("Query Enabled")
                        }

                        OutlinedButton(
                            enabled = appFunctionsSupported && functionId.isNotBlank(),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 36) {
                                    scope.launch {
                                        manager.setAppFunctionState(
                                            functionId.trim(),
                                            AppFunctionManager.APP_FUNCTION_STATE_DEFAULT
                                        ).onSuccess {
                                            functionSnapshot = it
                                            onShowMessage("Set DEFAULT")
                                        }.onFailure { onShowMessage(it.message ?: "Set failed") }
                                    }
                                }
                            }
                        ) {
                            Text("DEFAULT")
                        }

                        OutlinedButton(
                            enabled = appFunctionsSupported && functionId.isNotBlank(),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 36) {
                                    scope.launch {
                                        manager.setAppFunctionState(
                                            functionId.trim(),
                                            AppFunctionManager.APP_FUNCTION_STATE_ENABLED
                                        ).onSuccess {
                                            functionSnapshot = it
                                            onShowMessage("Set ENABLED")
                                        }.onFailure { onShowMessage(it.message ?: "Set failed") }
                                    }
                                }
                            }
                        ) {
                            Text("ENABLED")
                        }

                        OutlinedButton(
                            enabled = appFunctionsSupported && functionId.isNotBlank(),
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 36) {
                                    scope.launch {
                                        manager.setAppFunctionState(
                                            functionId.trim(),
                                            AppFunctionManager.APP_FUNCTION_STATE_DISABLED
                                        ).onSuccess {
                                            functionSnapshot = it
                                            onShowMessage("Set DISABLED")
                                        }.onFailure { onShowMessage(it.message ?: "Set failed") }
                                    }
                                }
                            }
                        ) {
                            Text("DISABLED")
                        }
                    }

                    functionSnapshot?.let { snap ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "State: ${snap.stateLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Function: ${snap.functionId} • Enabled=${snap.enabled}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                snap.errorMessage?.let { err ->
                                    Text(
                                        text = "Note: $err",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    OutlinedTextField(
                        value = targetPackage,
                        onValueChange = { targetPackage = it },
                        label = { Text("Target Package") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = executionQuery,
                        onValueChange = { executionQuery = it },
                        label = { Text("ExecuteAppFunctionRequest param 'query'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = appFunctionsSupported && functionId.isNotBlank(),
                        onClick = {
                            scope.launch {
                                manager.executeSampleAppFunction(
                                    targetPackage = targetPackage.trim(),
                                    functionId = functionId.trim(),
                                    paramQuery = executionQuery.trim()
                                ).onSuccess {
                                    executionOutput = it
                                    onShowMessage("Executed $functionId")
                                }.onFailure {
                                    executionOutput = "Error: ${it.message}"
                                    onShowMessage(it.message ?: "Execution failed")
                                }
                            }
                        }
                    ) {
                        Text("Execute AppFunction")
                    }

                    executionOutput?.let { out ->
                        Text(
                            text = out,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Section 2: ContentCaptureManager (API 29+)
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ContentCaptureManager (API 29+)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    ContentCaptureDetails(
                        snapshot = captureSnapshot,
                        onToggleEnabled = { enabled ->
                            manager.setContentCaptureEnabled(enabled)
                                .onSuccess {
                                    captureSnapshot = manager.inspectContentCapture()
                                    onShowMessage("ContentCapture enabled=$it")
                                }
                                .onFailure { onShowMessage(it.message ?: "Toggle failed") }
                        },
                        onRefresh = {
                            captureSnapshot = manager.inspectContentCapture()
                            onShowMessage("Refreshed ContentCapture state")
                        }
                    )

                    HorizontalDivider()

                    OutlinedTextField(
                        value = locusIdInput,
                        onValueChange = { locusIdInput = it },
                        label = { Text("LocusId for DataRemovalRequest") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = captureSnapshot.isSupported,
                            onClick = {
                                manager.removeContentCaptureData(
                                    everything = false,
                                    locusIdValue = locusIdInput.trim()
                                ).onSuccess { onShowMessage(it) }
                                    .onFailure { onShowMessage(it.message ?: "Remove failed") }
                            }
                        ) {
                            Text("Remove LocusId Data")
                        }
                        OutlinedButton(
                            enabled = captureSnapshot.isSupported,
                            onClick = {
                                manager.removeContentCaptureData(everything = true)
                                    .onSuccess { onShowMessage(it) }
                                    .onFailure { onShowMessage(it.message ?: "Remove failed") }
                            }
                        ) {
                            Text("Remove Everything")
                        }
                    }
                }
            }
        }
    }
}

/** Displays ContentCapture service availability, enablement toggle, and refresh controls. */
@Composable
private fun ContentCaptureDetails(
    snapshot: ContentCaptureSnapshot,
    onToggleEnabled: (Boolean) -> Unit,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (snapshot.isSupported) "Service Available" else "Unavailable",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Component: ${snapshot.serviceComponentName ?: "none"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = snapshot.isEnabled,
                enabled = snapshot.isSupported,
                onCheckedChange = onToggleEnabled
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Conditions: ${snapshot.conditionsCount}",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(onClick = onRefresh) {
                Text("Inspect")
            }
        }

        if (snapshot.conditionDescriptions.isNotEmpty()) {
            snapshot.conditionDescriptions.forEach { desc ->
                Text(
                    text = "• $desc",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        if (snapshot.dataShareErrorCodes.isNotEmpty()) {
            Text(
                text = "DataShare Error Constants:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            snapshot.dataShareErrorCodes.forEach { (name, code) ->
                Text(
                    text = "$name = $code",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
