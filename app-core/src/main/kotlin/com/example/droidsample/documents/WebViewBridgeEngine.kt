package com.example.droidsample.documents

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.BatteryManager
import android.os.Build
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.IOException
import java.net.URLConnection

/**
 * Reusable [WebView] configurator and instrumented JavaScript bridge engine.
 */
class WebViewBridgeEngine(
    private val context: Context,
) {
    private val appContext: Context = context.applicationContext

    private val _bridgeEvents = MutableSharedFlow<WebViewBridgeEvent>(
        extraBufferCapacity = 64,
    )
    val bridgeEvents: SharedFlow<WebViewBridgeEvent> = _bridgeEvents.asSharedFlow()

    private val _telemetryState = MutableStateFlow(WebViewTelemetryState())
    val telemetryState: StateFlow<WebViewTelemetryState> = _telemetryState.asStateFlow()

    val jsBridge: DroidSampleJsBridge = DroidSampleJsBridge(
        context = appContext,
        onEvent = ::emitEvent,
    )

    /** Extended controller exposing all additional [WebView] SDK APIs. */
    val extended: WebViewExtendedController = WebViewExtendedController(
        onEvent = ::emitEvent,
    )

    /**
     * Configures [webView] with JavaScript, Safe Browsing (API 26+), local asset interception,
     * [DroidSampleJsBridge], and instrumented [WebChromeClient] / [WebViewClient] callbacks.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun configureWebView(
        webView: WebView,
        assetBaseHost: String = DEFAULT_ASSET_HOST,
        allowFileAccess: Boolean = false,
    ) {
        val safeBrowsingActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.settings.safeBrowsingEnabled = true
            true
        } else {
            false
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            this.allowFileAccess = allowFileAccess
            allowContentAccess = false
        }

        _telemetryState.update { it.copy(safeBrowsingEnabled = safeBrowsingActive) }

        webView.removeJavascriptInterface(JS_BRIDGE_NAME)
        webView.addJavascriptInterface(jsBridge, JS_BRIDGE_NAME)

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                _telemetryState.update {
                    it.copy(
                        loadProgress = newProgress,
                        isLoading = newProgress in 1..99,
                    )
                }
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                _telemetryState.update { it.copy(pageTitle = title) }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                val payload = "[${consoleMessage.messageLevel()}] " +
                    "${consoleMessage.message()} " +
                    "(${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.CONSOLE,
                        payload = payload,
                    ),
                )
                return super.onConsoleMessage(consoleMessage)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? {
                val url = request.url
                if (url.scheme == "https" && url.host == assetBaseHost) {
                    val path = url.path.orEmpty()
                    if (path.startsWith(ASSETS_PATH_PREFIX)) {
                        val assetPath = path.removePrefix(ASSETS_PATH_PREFIX).trimStart('/')
                        if (assetPath.isNotEmpty() && !assetPath.contains("..")) {
                            return openAssetResponse(assetPath)
                        }
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                _telemetryState.update {
                    it.copy(
                        currentUrl = url,
                        isLoading = true,
                        lastError = null,
                    )
                }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.LIFECYCLE,
                        payload = "onPageStarted: ${url.orEmpty()}",
                    ),
                )
            }

            override fun onPageFinished(view: WebView, url: String?) {
                _telemetryState.update {
                    it.copy(
                        currentUrl = url,
                        isLoading = false,
                        loadProgress = 100,
                    )
                }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.LIFECYCLE,
                        payload = "onPageFinished: ${url.orEmpty()}",
                    ),
                )
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError,
            ) {
                val message = "WebResourceError(${error.errorCode}): ${error.description} " +
                    "for ${request.url}"
                if (request.isForMainFrame) {
                    _telemetryState.update { it.copy(isLoading = false, lastError = message) }
                }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.ERROR,
                        payload = message,
                    ),
                )
            }

            override fun onReceivedHttpError(
                view: WebView,
                request: WebResourceRequest,
                errorResponse: WebResourceResponse,
            ) {
                val message = "HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase} " +
                    "for ${request.url}"
                if (request.isForMainFrame) {
                    _telemetryState.update { it.copy(lastError = message) }
                }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.ERROR,
                        payload = message,
                    ),
                )
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError,
            ) {
                handler.cancel()
                val message = "SSL error (${error.primaryError}) on ${error.url}"
                _telemetryState.update {
                    it.copy(
                        sslErrorCount = it.sslErrorCount + 1,
                        lastError = message,
                    )
                }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.ERROR,
                        payload = message,
                    ),
                )
            }

            @RequiresApi(Build.VERSION_CODES.O_MR1)
            override fun onSafeBrowsingHit(
                view: WebView,
                request: WebResourceRequest,
                threatType: Int,
                callback: SafeBrowsingResponse,
            ) {
                val message = "Safe Browsing hit (threatType=$threatType) on ${request.url}"
                _telemetryState.update { it.copy(lastError = message) }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.ERROR,
                        payload = message,
                    ),
                )
                callback.backToSafety(true)
            }
        }
    }

    /**
     * Loads inline [htmlContent] under a virtual HTTPS origin so local scripts can interact
     * safely with [DroidSampleJsBridge].
     */
    fun loadHtml(
        webView: WebView,
        htmlContent: String,
        baseUrl: String = "https://$DEFAULT_ASSET_HOST/",
    ) {
        webView.loadDataWithBaseURL(baseUrl, htmlContent, "text/html", "UTF-8", null)
    }

    /**
     * Evaluates [script] inside [webView] and emits a [BridgeDirection.NATIVE_TO_JS] telemetry event.
     */
    fun evaluateJavascript(
        webView: WebView,
        script: String,
        onResult: ((String) -> Unit)? = null,
    ) {
        emitEvent(
            WebViewBridgeEvent(
                timestampMs = System.currentTimeMillis(),
                direction = BridgeDirection.NATIVE_TO_JS,
                payload = script,
            ),
        )
        webView.evaluateJavascript(script) { value ->
            onResult?.invoke(value ?: "null")
        }
    }

    private fun openAssetResponse(assetPath: String): WebResourceResponse? {
        return try {
            val stream = appContext.assets.open(assetPath)
            val mimeType = URLConnection.guessContentTypeFromName(assetPath)
                ?: "application/octet-stream"
            WebResourceResponse(mimeType, "UTF-8", stream)
        } catch (_: IOException) {
            null
        }
    }

    private fun emitEvent(event: WebViewBridgeEvent) {
        _bridgeEvents.tryEmit(event)
    }

    /**
     * JavaScript interface exposed to web content as `window.DroidSampleBridge`.
     */
    class DroidSampleJsBridge(
        private val context: Context,
        private val onEvent: (WebViewBridgeEvent) -> Unit,
    ) {
        @JavascriptInterface
        fun getDeviceInfoJson(): String {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val batteryPct = batteryManager
                ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?: -1
            val isCharging = batteryManager?.isCharging ?: false

            return JSONObject().apply {
                put("manufacturer", Build.MANUFACTURER)
                put("model", Build.MODEL)
                put("brand", Build.BRAND)
                put("sdkInt", Build.VERSION.SDK_INT)
                put("release", Build.VERSION.RELEASE)
                put("batteryPct", batteryPct)
                put("isCharging", isCharging)
            }.toString()
        }

        @JavascriptInterface
        fun getBatteryLevel(): Int {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            return batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        }

        @JavascriptInterface
        fun postMessage(payload: String) {
            onEvent(
                WebViewBridgeEvent(
                    timestampMs = System.currentTimeMillis(),
                    direction = BridgeDirection.JS_TO_NATIVE,
                    payload = payload,
                ),
            )
        }

        @JavascriptInterface
        fun logTelemetry(eventName: String, detail: String) {
            val json = JSONObject().apply {
                put("event", eventName)
                put("detail", detail)
            }.toString()
            onEvent(
                WebViewBridgeEvent(
                    timestampMs = System.currentTimeMillis(),
                    direction = BridgeDirection.JS_TO_NATIVE,
                    payload = json,
                ),
            )
        }
    }

    companion object {
        const val JS_BRIDGE_NAME = "DroidSampleBridge"
        const val DEFAULT_ASSET_HOST = "appassets.androidplatform.net"
        private const val ASSETS_PATH_PREFIX = "/assets/"
    }
}
