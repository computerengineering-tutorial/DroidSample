package com.example.droidsample.ui.documents

import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.documents.BridgeDirection
import com.example.droidsample.documents.WebViewBridgeEngine
import com.example.droidsample.documents.WebViewBridgeEvent
import com.example.droidsample.documents.WebViewTelemetryState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DEMO_BRIDGE_HTML = """<!DOCTYPE html>
<html>
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>DroidSample JS Bridge Demo</title>
  <style>
    body { font-family: sans-serif; margin: 12px; background: #f8fafc; color: #0f172a; }
    h3 { margin: 0 0 8px 0; color: #0b57d0; }
    .row { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 10px; }
    button {
      background: #0b57d0; color: #fff; border: none; border-radius: 6px;
      padding: 8px 10px; font-size: 13px; cursor: pointer;
    }
    button.secondary { background: #475569; }
    pre {
      background: #e2e8f0; padding: 8px; border-radius: 6px;
      font-size: 12px; white-space: pre-wrap; word-break: break-word;
    }
  </style>
</head>
<body>
  <h3>window.DroidSampleBridge</h3>
  <div class="row">
    <button onclick="readDeviceInfo()">Get Device Info</button>
    <button onclick="readBattery()">Get Battery</button>
    <button class="secondary" onclick="sendBridgeMessage()">postMessage()</button>
    <button class="secondary" onclick="sendTelemetry()">logTelemetry()</button>
    <button class="secondary" onclick="emitConsole()">console.log()</button>
  </div>
  <pre id="output">Tap a button or evaluate JS from Kotlin...</pre>
  <script>
    function show(text) {
      document.getElementById('output').textContent = text;
    }
    function readDeviceInfo() {
      if (!window.DroidSampleBridge) { show('Bridge unavailable'); return; }
      var info = window.DroidSampleBridge.getDeviceInfoJson();
      show('DeviceInfo:\n' + info);
      window.DroidSampleBridge.logTelemetry('device_info_read', info);
    }
    function readBattery() {
      if (!window.DroidSampleBridge) { show('Bridge unavailable'); return; }
      var level = window.DroidSampleBridge.getBatteryLevel();
      show('Battery Level: ' + level + '%');
      window.DroidSampleBridge.postMessage('battery=' + level + '%');
    }
    function sendBridgeMessage() {
      if (!window.DroidSampleBridge) return;
      var msg = 'Hello from JS at ' + new Date().toISOString();
      window.DroidSampleBridge.postMessage(msg);
      show('Sent to Kotlin: ' + msg);
    }
    function sendTelemetry() {
      if (!window.DroidSampleBridge) return;
      window.DroidSampleBridge.logTelemetry('button_click', 'demo_html_telemetry');
      show('Logged telemetry event to Kotlin');
    }
    function emitConsole() {
      console.log('Demo console message from WebView');
      show('Emitted console.log()');
    }
    window.onNativeMessage = function(payload) {
      show('Kotlin -> JS:\n' + payload);
      return 'ack:' + payload;
    };
  </script>
</body>
</html>"""

/**
 * Interactive tab hosting an instrumented [WebView] via [WebViewBridgeEngine] with
 * Kotlin -> JS evaluation, JS -> Kotlin bridge callbacks, and a live event log.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WebViewBridgeTab(
    bridgeEngine: WebViewBridgeEngine,
    modifier: Modifier = Modifier,
) {
    val telemetry by bridgeEngine.telemetryState.collectAsStateWithLifecycle()
    val eventLog = remember { mutableStateListOf<WebViewBridgeEvent>() }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewInitError by remember { mutableStateOf<String?>(null) }
    var jsScriptInput by remember { mutableStateOf("window.onNativeMessage('Hello from Kotlin!')") }
    var lastEvalResult by remember { mutableStateOf<String?>(null) }
    var selectedDirectionFilter by remember { mutableStateOf<BridgeDirection?>(null) }

    LaunchedEffect(bridgeEngine) {
        bridgeEngine.bridgeEvents.collect { event ->
            eventLog.add(0, event)
            if (eventLog.size > 100) {
                eventLog.removeAt(eventLog.lastIndex)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WebViewTelemetryCard(telemetry = telemetry)

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Embedded WebView",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = {
                            webViewRef?.let { bridgeEngine.loadHtml(it, DEMO_BRIDGE_HTML) }
                        },
                        enabled = webViewRef != null,
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Reload HTML")
                    }
                }

                if (webViewInitError != null) {
                    Text(
                        text = "WebView unavailable: ${webViewInitError.orEmpty()}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                try {
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        bridgeEngine.configureWebView(this)
                                        bridgeEngine.loadHtml(this, DEMO_BRIDGE_HTML)
                                        webViewRef = this
                                    }
                                } catch (t: Throwable) {
                                    webViewInitError = t.message ?: "Unable to initialize WebView."
                                    android.widget.TextView(ctx).apply {
                                        text = webViewInitError
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Kotlin → JS Bridge",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { jsScriptInput = "window.onNativeMessage('Ping from Kotlin')" },
                        label = { Text("onNativeMessage()") },
                    )
                    AssistChip(
                        onClick = { jsScriptInput = "document.title" },
                        label = { Text("document.title") },
                    )
                    AssistChip(
                        onClick = { jsScriptInput = "DroidSampleBridge.postMessage('Echo via evalJS')" },
                        label = { Text("Roundtrip postMessage") },
                    )
                }

                OutlinedTextField(
                    value = jsScriptInput,
                    onValueChange = { jsScriptInput = it },
                    label = { Text("JavaScript Expression") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            val wv = webViewRef ?: return@Button
                            bridgeEngine.evaluateJavascript(wv, jsScriptInput) { result ->
                                lastEvalResult = result
                            }
                        },
                        enabled = webViewRef != null && jsScriptInput.isNotBlank(),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Evaluate JS")
                    }

                    lastEvalResult?.let { result ->
                        Text(
                            text = "Result: $result",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        WebViewExtendedControlsSection(
            webView = webViewRef,
            controller = bridgeEngine.extended,
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Bridge & Telemetry Log (${eventLog.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = { eventLog.clear() },
                        enabled = eventLog.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Clear")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = selectedDirectionFilter == null,
                        onClick = { selectedDirectionFilter = null },
                        label = { Text("All") },
                    )
                    BridgeDirection.entries.forEach { direction ->
                        FilterChip(
                            selected = selectedDirectionFilter == direction,
                            onClick = {
                                selectedDirectionFilter =
                                    if (selectedDirectionFilter == direction) null else direction
                            },
                            label = { Text(direction.name) },
                        )
                    }
                }

                val filteredEvents = remember(eventLog.toList(), selectedDirectionFilter) {
                    val filter = selectedDirectionFilter
                    if (filter == null) eventLog.toList() else eventLog.filter { it.direction == filter }
                }

                if (filteredEvents.isEmpty()) {
                    Text(
                        text = "No bridge events recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    filteredEvents.take(30).forEach { event ->
                        BridgeEventRow(event = event)
                    }
                }
            }
        }
    }
}

/** Displays current WebView telemetry including Safe Browsing status. */
@Composable
private fun WebViewTelemetryCard(telemetry: WebViewTelemetryState) {
    val safeBrowsingLabel = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O -> "Unsupported (< API 26)"
        telemetry.safeBrowsingEnabled -> "Enabled (API 26+)"
        else -> "Disabled"
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = "WebView Telemetry",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (telemetry.isLoading) {
                LinearProgressIndicator(
                    progress = { (telemetry.loadProgress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(
                text = "Title: ${telemetry.pageTitle ?: "—"} • Progress: ${telemetry.loadProgress}%",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "URL: ${telemetry.currentUrl ?: "—"}",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Safe Browsing: $safeBrowsingLabel • SSL Errors: ${telemetry.sslErrorCount}",
                style = MaterialTheme.typography.bodySmall,
            )
            telemetry.lastError?.let { err ->
                Text(
                    text = "Last Error: $err",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/** Renders a single [WebViewBridgeEvent] entry with a timestamp and direction badge. */
@Composable
private fun BridgeEventRow(event: WebViewBridgeEvent) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }
    val timeLabel = remember(event.timestampMs) { formatter.format(Date(event.timestampMs)) }

    val badgeContainer = when (event.direction) {
        BridgeDirection.JS_TO_NATIVE -> MaterialTheme.colorScheme.primaryContainer
        BridgeDirection.NATIVE_TO_JS -> MaterialTheme.colorScheme.secondaryContainer
        BridgeDirection.CONSOLE -> MaterialTheme.colorScheme.tertiaryContainer
        BridgeDirection.LIFECYCLE -> MaterialTheme.colorScheme.surfaceContainerHighest
        BridgeDirection.ERROR -> MaterialTheme.colorScheme.errorContainer
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = badgeContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = event.direction.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Text(
                text = event.payload,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
