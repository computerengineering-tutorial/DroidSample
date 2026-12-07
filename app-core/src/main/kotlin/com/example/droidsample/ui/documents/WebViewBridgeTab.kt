package com.example.droidsample.ui.documents

import android.os.Build
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.droidsample.documents.BridgeDirection
import com.example.droidsample.documents.WebViewBridgeEngine
import com.example.droidsample.documents.WebViewBridgeEvent
import com.example.droidsample.documents.WebViewTelemetryState
import com.example.droidsample.ui.common.LabAction
import com.example.droidsample.ui.common.LabActionRow
import com.example.droidsample.ui.common.LabActionStyle
import com.example.droidsample.ui.common.LabBanner
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCommandCard
import com.example.droidsample.ui.common.LabFormatters
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabLogConsole
import com.example.droidsample.ui.common.LabMetric
import com.example.droidsample.ui.common.LabMetricGrid
import com.example.droidsample.ui.common.LabScrollPage
import com.example.droidsample.ui.common.LabSectionCard
import com.example.droidsample.ui.common.LabStatusBadge
import com.example.droidsample.ui.common.LabTone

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

private val JS_PRESETS = listOf(
    "onNativeMessage()" to "window.onNativeMessage('Ping from Kotlin')",
    "document.title" to "document.title",
    "Roundtrip postMessage" to "DroidSampleBridge.postMessage('Echo via evalJS')",
)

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
            if (eventLog.size > 100) eventLog.removeAt(eventLog.lastIndex)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    val filterOptions = remember { listOf<BridgeDirection?>(null) + BridgeDirection.entries }
    val filteredLogs = remember(eventLog.toList(), selectedDirectionFilter) {
        val filter = selectedDirectionFilter
        val events = if (filter == null) eventLog else eventLog.filter { it.direction == filter }
        events.take(30).map { "${LabFormatters.formatTimestamp(it.timestampMs)} [${it.direction.name}] ${it.payload}" }
    }

    LabScrollPage(modifier = modifier) {
        WebViewTelemetryCard(telemetry = telemetry)

        LabSectionCard(
            title = "Embedded WebView",
            headerAction = {
                LabActionRow(
                    listOf(
                        LabAction(
                            label = "Reload HTML",
                            icon = Icons.Filled.Refresh,
                            style = LabActionStyle.OUTLINED,
                            enabled = webViewRef != null,
                            onClick = {
                                val wv = webViewRef
                                if (wv != null) bridgeEngine.loadHtml(wv, DEMO_BRIDGE_HTML)
                            },
                        ),
                        LabAction(
                            label = "Inspect",
                            style = LabActionStyle.TONAL,
                            enabled = webViewRef != null,
                            onClick = {
                                val wv = webViewRef
                                if (wv != null) {
                                    lastEvalResult = "${bridgeEngine.inspectWebViewSummary(wv)} | ${bridgeEngine.describeWebViewError(-1)}"
                                }
                            },
                        ),
                    ),
                )
            },
        ) {
            if (webViewInitError != null) {
                LabBanner(message = "WebView unavailable: ${webViewInitError.orEmpty()}", tone = LabTone.ERROR)
            } else {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().height(230.dp),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            try {
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                    bridgeEngine.configureWebView(this)
                                    bridgeEngine.loadHtml(this, DEMO_BRIDGE_HTML)
                                    webViewRef = this
                                }
                            } catch (t: Throwable) {
                                webViewInitError = t.message ?: "Unable to initialize WebView."
                                android.widget.TextView(ctx).apply { text = webViewInitError }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        LabCommandCard(
            title = "Kotlin → JS Bridge",
            value = jsScriptInput,
            onValueChange = { jsScriptInput = it },
            fieldLabel = "JavaScript Expression",
            buttonLabel = "Evaluate JS",
            monospace = true,
            enabled = webViewRef != null && jsScriptInput.isNotBlank(),
            icon = Icons.Filled.Javascript,
            onExecute = {
                val wv = webViewRef
                if (wv != null) bridgeEngine.evaluateJavascript(wv, jsScriptInput) { lastEvalResult = it }
            },
            extraContent = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JS_PRESETS.forEach { (label, expr) ->
                        AssistChip(onClick = { jsScriptInput = expr }, label = { Text(label) })
                    }
                }
                if (lastEvalResult != null) {
                    LabCodeBlock(text = "Result: $lastEvalResult", title = "Eval Output", maxHeight = 96.dp)
                }
            },
        )

        WebViewExtendedControlsSection(webView = webViewRef, controller = bridgeEngine.extended)

        LabSectionCard(
            title = "Bridge Event Filter",
            badge = { LabStatusBadge("${eventLog.size} total", tone = LabTone.NEUTRAL) },
        ) {
            LabChipSelector(
                options = filterOptions,
                selected = selectedDirectionFilter,
                onSelect = { selectedDirectionFilter = it },
                labelProvider = { it?.name ?: "All" },
                scrollable = true,
            )
        }

        LabLogConsole(
            title = "Bridge & Telemetry Log",
            logs = filteredLogs,
            onClear = { eventLog.clear() },
            emptyMessage = "No bridge events recorded yet.",
        )
    }
}

/** Displays current WebView telemetry including Safe Browsing status and SSL error metrics. */
@Composable
private fun WebViewTelemetryCard(telemetry: WebViewTelemetryState) {
    val safeBrowsingLabel = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O -> "Unsupported (< API 26)"
        telemetry.safeBrowsingEnabled -> "Enabled (API 26+)"
        else -> "Disabled"
    }

    LabSectionCard(
        title = "WebView Telemetry",
        icon = Icons.Filled.Security,
        badge = { LabStatusBadge(safeBrowsingLabel, tone = if (telemetry.safeBrowsingEnabled) LabTone.SUCCESS else LabTone.WARNING) },
    ) {
        if (telemetry.isLoading) {
            LinearProgressIndicator(
                progress = { (telemetry.loadProgress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        LabMetricGrid(
            metrics = listOf(
                LabMetric("Load Progress", "${telemetry.loadProgress}%", tone = LabTone.PRIMARY),
                LabMetric("SSL Errors", "${telemetry.sslErrorCount}", tone = if (telemetry.sslErrorCount > 0) LabTone.ERROR else LabTone.SUCCESS),
            ),
            columns = 2,
        )
        LabKeyValueList(
            "Title" to (telemetry.pageTitle ?: "—"),
            "URL" to (telemetry.currentUrl ?: "—"),
            "Safe Browsing" to safeBrowsingLabel,
            monospace = true,
        )
        if (telemetry.lastError != null) {
            LabBanner(message = telemetry.lastError.orEmpty(), title = "Last Error", tone = LabTone.ERROR)
        }
    }
}
