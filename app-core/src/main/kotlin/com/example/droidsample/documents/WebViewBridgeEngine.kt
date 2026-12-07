package com.example.droidsample.documents

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.BatteryManager
import android.os.Build
import android.os.Message
import android.view.View
import android.webkit.ClientCertRequest
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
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

            override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
                emitLifecycleEvent("onReceivedIcon: ${icon?.width ?: 0}x${icon?.height ?: 0}")
            }

            override fun onJsAlert(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult,
            ): Boolean {
                emitLifecycleEvent("onJsAlert: ${message.orEmpty()}")
                result.confirm()
                return true
            }

            override fun onJsConfirm(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult,
            ): Boolean {
                emitLifecycleEvent("onJsConfirm: ${message.orEmpty()}")
                result.confirm()
                return true
            }

            override fun onJsPrompt(
                view: WebView,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult,
            ): Boolean {
                emitLifecycleEvent("onJsPrompt: ${message.orEmpty()}")
                result.confirm(defaultValue ?: "")
                return true
            }

            override fun onJsBeforeUnload(
                view: WebView,
                url: String?,
                message: String?,
                result: JsResult,
            ): Boolean {
                emitLifecycleEvent("onJsBeforeUnload: ${url.orEmpty()}")
                result.confirm()
                return true
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback,
            ) {
                emitLifecycleEvent("onGeolocationPermissionsShowPrompt: $origin (denied by default)")
                callback.invoke(origin, false, false)
            }

            override fun onGeolocationPermissionsHidePrompt() {
                emitLifecycleEvent("onGeolocationPermissionsHidePrompt")
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                emitLifecycleEvent("onPermissionRequest: ${request.resources.joinToString()}")
                request.deny()
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                emitLifecycleEvent("onPermissionRequestCanceled")
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                emitLifecycleEvent("onShowFileChooser: mode=${fileChooserParams.mode}")
                return false
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                emitLifecycleEvent("onShowCustomView")
                callback?.onCustomViewHidden()
            }

            override fun onHideCustomView() {
                emitLifecycleEvent("onHideCustomView")
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                emitLifecycleEvent("onCreateWindow(dialog=$isDialog, gesture=$isUserGesture)")
                return false
            }

            override fun onCloseWindow(window: WebView) {
                emitLifecycleEvent("onCloseWindow")
            }

            override fun getVisitedHistory(callback: ValueCallback<Array<String>>) {
                super.getVisitedHistory(callback)
            }

            override fun getDefaultVideoPoster(): Bitmap? = super.getDefaultVideoPoster()

            override fun getVideoLoadingProgressView(): View? = super.getVideoLoadingProgressView()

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
                val message = "Safe Browsing hit (${describeSafeBrowsingThreat(threatType)}) on ${request.url}"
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

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val scheme = request.url.scheme.orEmpty()
                if (scheme == WebView.SCHEME_TEL.removeSuffix(":") ||
                    scheme == WebView.SCHEME_MAILTO.removeSuffix(":") ||
                    scheme == WebView.SCHEME_GEO.removeSuffix(":")
                ) {
                    emitLifecycleEvent("Intercepted external scheme: ${request.url}")
                    return true
                }
                return super.shouldOverrideUrlLoading(view, request)
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                emitLifecycleEvent("onPageCommitVisible: ${url.orEmpty()}")
            }

            override fun onLoadResource(view: WebView, url: String?) {
                // Avoid flooding log for every subresource; only note non-https resources.
                if (url != null && !url.startsWith("https://") && !url.startsWith("data:")) {
                    emitLifecycleEvent("onLoadResource: $url")
                }
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                emitLifecycleEvent("doUpdateVisitedHistory(reload=$isReload): ${url.orEmpty()}")
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView,
                handler: HttpAuthHandler,
                host: String,
                realm: String,
            ) {
                emitLifecycleEvent("onReceivedHttpAuthRequest: $host ($realm)")
                handler.cancel()
            }

            override fun onReceivedClientCertRequest(view: WebView, request: ClientCertRequest) {
                emitLifecycleEvent("onReceivedClientCertRequest: ${request.host}:${request.port}")
                request.cancel()
            }

            @RequiresApi(Build.VERSION_CODES.O)
            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail,
            ): Boolean {
                val msg = "onRenderProcessGone(crashed=${detail.didCrash()}, priority=${detail.rendererPriorityAtExit()})"
                _telemetryState.update { it.copy(lastError = msg) }
                emitEvent(
                    WebViewBridgeEvent(
                        timestampMs = System.currentTimeMillis(),
                        direction = BridgeDirection.ERROR,
                        payload = msg,
                    ),
                )
                return true
            }

            override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
                emitLifecycleEvent("onScaleChanged: $oldScale -> $newScale")
            }

            override fun onFormResubmission(
                view: WebView,
                dontResend: Message,
                resend: Message,
            ) {
                emitLifecycleEvent("onFormResubmission: cancelling resend")
                dontResend.sendToTarget()
            }
        }
    }

    /**
     * Returns a concise summary of [webView] title, handler thread, and error/threat classifiers.
     */
    fun inspectWebViewSummary(webView: WebView): String {
        val title = webView.title ?: "Untitled"
        val hasHandler = webView.handler != null
        return "title=$title, hasHandler=$hasHandler"
    }

    /**
     * Maps a [WebViewClient] `ERROR_*` constant to a human-readable label.
     */
    fun describeWebViewError(errorCode: Int): String = when (errorCode) {
        WebViewClient.ERROR_AUTHENTICATION -> "ERROR_AUTHENTICATION"
        WebViewClient.ERROR_BAD_URL -> "ERROR_BAD_URL"
        WebViewClient.ERROR_CONNECT -> "ERROR_CONNECT"
        WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "ERROR_FAILED_SSL_HANDSHAKE"
        WebViewClient.ERROR_FILE -> "ERROR_FILE"
        WebViewClient.ERROR_FILE_NOT_FOUND -> "ERROR_FILE_NOT_FOUND"
        WebViewClient.ERROR_HOST_LOOKUP -> "ERROR_HOST_LOOKUP"
        WebViewClient.ERROR_IO -> "ERROR_IO"
        WebViewClient.ERROR_PROXY_AUTHENTICATION -> "ERROR_PROXY_AUTHENTICATION"
        WebViewClient.ERROR_REDIRECT_LOOP -> "ERROR_REDIRECT_LOOP"
        WebViewClient.ERROR_TIMEOUT -> "ERROR_TIMEOUT"
        WebViewClient.ERROR_TOO_MANY_REQUESTS -> "ERROR_TOO_MANY_REQUESTS"
        WebViewClient.ERROR_UNSAFE_RESOURCE -> "ERROR_UNSAFE_RESOURCE"
        WebViewClient.ERROR_UNSUPPORTED_AUTH_SCHEME -> "ERROR_UNSUPPORTED_AUTH_SCHEME"
        WebViewClient.ERROR_UNSUPPORTED_SCHEME -> "ERROR_UNSUPPORTED_SCHEME"
        else -> "ERROR_UNKNOWN($errorCode)"
    }

    private fun describeSafeBrowsingThreat(threatType: Int): String = when (threatType) {
        WebViewClient.SAFE_BROWSING_THREAT_MALWARE -> "MALWARE"
        WebViewClient.SAFE_BROWSING_THREAT_PHISHING -> "PHISHING"
        WebViewClient.SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> "UNWANTED_SOFTWARE"
        WebViewClient.SAFE_BROWSING_THREAT_BILLING -> "BILLING"
        else -> "UNKNOWN($threatType)"
    }

    private fun emitLifecycleEvent(payload: String) {
        emitEvent(
            WebViewBridgeEvent(
                timestampMs = System.currentTimeMillis(),
                direction = BridgeDirection.LIFECYCLE,
                payload = payload,
            ),
        )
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
