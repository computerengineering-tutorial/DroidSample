package com.example.droidsample.documents

import android.content.Context
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.Rect
import android.net.Uri
import android.net.http.SslCertificate
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.Message
import android.util.LongSparseArray
import android.util.SparseArray
import android.view.DragEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.View
import android.view.ViewStructure
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeProvider
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.textclassifier.TextClassifier
import android.view.translation.TranslationCapability
import android.view.translation.ViewTranslationRequest
import android.view.translation.ViewTranslationResponse
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SafeBrowsingResponse
import android.webkit.ValueCallback
import android.webkit.WebBackForwardList
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import androidx.annotation.RequiresApi
import java.util.function.Consumer

/**
 * Extended controller exposing all [WebView] navigation, content, find/zoom, scrolling,
 * lifecycle, security, renderer-process, input/event, autofill, and translation APIs
 * with API-level guards and safe exception handling.
 */
class WebViewExtendedController(
    private val onEvent: (WebViewBridgeEvent) -> Unit,
) {

    private inline fun <T> runApi(name: String, block: () -> T): Result<T> {
        return try {
            val value = block()
            emitLifecycle("$name -> ok")
            Result.success(value)
        } catch (t: Throwable) {
            emitError("$name failed: ${t.message ?: t::class.java.simpleName}")
            Result.failure(t)
        }
    }

    private fun emitLifecycle(message: String) {
        onEvent(
            WebViewBridgeEvent(
                timestampMs = System.currentTimeMillis(),
                direction = BridgeDirection.LIFECYCLE,
                payload = message,
            ),
        )
    }

    private fun emitError(message: String) {
        onEvent(
            WebViewBridgeEvent(
                timestampMs = System.currentTimeMillis(),
                direction = BridgeDirection.ERROR,
                payload = message,
            ),
        )
    }

    // -------------------------------------------------------------------------
    // Navigation & History
    // -------------------------------------------------------------------------

    /** Returns whether [webView] has a back history item. */
    fun canGoBack(webView: WebView): Boolean =
        runApi("canGoBack") { webView.canGoBack() }.getOrDefault(false)

    /** Returns whether [webView] has a forward history item. */
    fun canGoForward(webView: WebView): Boolean =
        runApi("canGoForward") { webView.canGoForward() }.getOrDefault(false)

    /** Returns whether [webView] can go back or forward the given number of [steps]. */
    fun canGoBackOrForward(webView: WebView, steps: Int): Boolean =
        runApi("canGoBackOrForward($steps)") { webView.canGoBackOrForward(steps) }.getOrDefault(false)

    /** Navigates back in [webView] history. */
    fun goBack(webView: WebView): Result<Unit> =
        runApi("goBack") { webView.goBack() }

    /** Navigates forward in [webView] history. */
    fun goForward(webView: WebView): Result<Unit> =
        runApi("goForward") { webView.goForward() }

    /** Navigates [steps] back (negative) or forward (positive) in [webView] history. */
    fun goBackOrForward(webView: WebView, steps: Int): Result<Unit> =
        runApi("goBackOrForward($steps)") { webView.goBackOrForward(steps) }

    /** Copies the [WebBackForwardList] of [webView]. */
    fun copyBackForwardList(webView: WebView): WebBackForwardList? =
        runApi("copyBackForwardList") { webView.copyBackForwardList() }.getOrNull()

    /** Clears [webView] internal back/forward history. */
    fun clearHistory(webView: WebView): Result<Unit> =
        runApi("clearHistory") { webView.clearHistory() }

    /** Stops the current page load in [webView]. */
    fun stopLoading(webView: WebView): Result<Unit> =
        runApi("stopLoading") { webView.stopLoading() }

    /** Reloads the current URL in [webView]. */
    fun reload(webView: WebView): Result<Unit> =
        runApi("reload") { webView.reload() }

    /** Returns the original URL for the current page in [webView]. */
    fun getOriginalUrl(webView: WebView): String? =
        runApi("getOriginalUrl") { webView.originalUrl }.getOrNull()

    // -------------------------------------------------------------------------
    // Content Loading, Data & Archives
    // -------------------------------------------------------------------------

    /** Loads the given [url] in [webView]. */
    fun loadUrl(webView: WebView, url: String): Result<Unit> =
        runApi("loadUrl($url)") { webView.loadUrl(url) }

    /** Loads inline [data] into [webView]. */
    fun loadData(
        webView: WebView,
        data: String,
        mimeType: String? = "text/html",
        encoding: String? = "UTF-8",
    ): Result<Unit> = runApi("loadData") { webView.loadData(data, mimeType, encoding) }

    /** Loads [url] using HTTP POST with [postData]. */
    fun postUrl(webView: WebView, url: String, postData: ByteArray): Result<Unit> =
        runApi("postUrl($url)") { webView.postUrl(url, postData) }

    /** Saves the current view as a web archive at [filename]. */
    fun saveWebArchive(webView: WebView, filename: String): Result<Unit> =
        runApi("saveWebArchive($filename)") { webView.saveWebArchive(filename) }

    /** Saves the current view as a web archive with optional auto-naming and [callback]. */
    fun saveWebArchive(
        webView: WebView,
        basename: String,
        autoname: Boolean,
        callback: ValueCallback<String?>?,
    ): Result<Unit> = runApi("saveWebArchive($basename, autoname=$autoname)") {
        webView.saveWebArchive(basename, autoname, callback)
    }

    /** Queries whether the current document contains images, delivering the result to [response]. */
    fun documentHasImages(webView: WebView, response: Message): Result<Unit> =
        runApi("documentHasImages") { webView.documentHasImages(response) }

    /** Captures a [Picture] of the current [webView] contents. */
    @Suppress("DEPRECATION")
    fun capturePicture(webView: WebView): Picture? =
        runApi("capturePicture") { webView.capturePicture() }.getOrNull()

    /** Clears the [webView] display. */
    @Suppress("DEPRECATION")
    fun clearView(webView: WebView): Result<Unit> =
        runApi("clearView") { webView.clearView() }

    /** Clears saved form auto-complete data from [webView]. */
    fun clearFormData(webView: WebView): Result<Unit> =
        runApi("clearFormData") { webView.clearFormData() }

    // -------------------------------------------------------------------------
    // Find in Page & Zoom
    // -------------------------------------------------------------------------

    /** Synchronously finds all occurrences of [find] on the page. */
    @Suppress("DEPRECATION")
    fun findAll(webView: WebView, find: String): Int =
        runApi("findAll($find)") { webView.findAll(find) }.getOrDefault(0)

    /** Asynchronously finds all occurrences of [find] on the page. */
    fun findAllAsync(webView: WebView, find: String): Result<Unit> =
        runApi("findAllAsync($find)") { webView.findAllAsync(find) }

    /** Highlights and scrolls to the next ([forward]) find match. */
    fun findNext(webView: WebView, forward: Boolean): Result<Unit> =
        runApi("findNext($forward)") { webView.findNext(forward) }

    /** Clears active find-on-page highlights. */
    fun clearMatches(webView: WebView): Result<Unit> =
        runApi("clearMatches") { webView.clearMatches() }

    /** Registers a [WebView.FindListener] on [webView]. */
    fun setFindListener(webView: WebView, listener: WebView.FindListener?): Result<Unit> =
        runApi("setFindListener") { webView.setFindListener(listener) }

    /** Shows the find dialog pre-populated with [text]. */
    @Suppress("DEPRECATION")
    fun showFindDialog(webView: WebView, text: String?, showIme: Boolean): Boolean =
        runApi("showFindDialog") { webView.showFindDialog(text, showIme) }.getOrDefault(false)

    /** Returns whether [webView] can zoom in. */
    @Suppress("DEPRECATION")
    fun canZoomIn(webView: WebView): Boolean =
        runApi("canZoomIn") { webView.canZoomIn() }.getOrDefault(false)

    /** Returns whether [webView] can zoom out. */
    @Suppress("DEPRECATION")
    fun canZoomOut(webView: WebView): Boolean =
        runApi("canZoomOut") { webView.canZoomOut() }.getOrDefault(false)

    /** Zooms in [webView] by one step. */
    fun zoomIn(webView: WebView): Boolean =
        runApi("zoomIn") { webView.zoomIn() }.getOrDefault(false)

    /** Zooms out [webView] by one step. */
    fun zoomOut(webView: WebView): Boolean =
        runApi("zoomOut") { webView.zoomOut() }.getOrDefault(false)

    /** Zooms [webView] by [zoomFactor]. */
    fun zoomBy(webView: WebView, zoomFactor: Float): Result<Unit> =
        runApi("zoomBy($zoomFactor)") { webView.zoomBy(zoomFactor) }

    /** Invokes the on-screen zoom picker controls for [webView]. */
    fun invokeZoomPicker(webView: WebView): Result<Unit> =
        runApi("invokeZoomPicker") { webView.invokeZoomPicker() }

    /** Sets the initial scale percentage for [webView]. */
    fun setInitialScale(webView: WebView, scaleInPercent: Int): Result<Unit> =
        runApi("setInitialScale($scaleInPercent)") { webView.setInitialScale(scaleInPercent) }

    /** Returns the current scale of [webView]. */
    @Suppress("DEPRECATION")
    fun getScale(webView: WebView): Float =
        runApi("getScale") { webView.scale }.getOrDefault(1f)

    // -------------------------------------------------------------------------
    // Scrolling, Layout & Appearance
    // -------------------------------------------------------------------------

    /** Scrolls the contents of [webView] up by half a page or to [top]. */
    fun pageUp(webView: WebView, top: Boolean): Boolean =
        runApi("pageUp($top)") { webView.pageUp(top) }.getOrDefault(false)

    /** Scrolls the contents of [webView] down by half a page or to [bottom]. */
    fun pageDown(webView: WebView, bottom: Boolean): Boolean =
        runApi("pageDown($bottom)") { webView.pageDown(bottom) }.getOrDefault(false)

    /** Flings [webView] with velocity ([vx], [vy]). */
    fun flingScroll(webView: WebView, vx: Int, vy: Int): Result<Unit> =
        runApi("flingScroll($vx, $vy)") { webView.flingScroll(vx, vy) }

    /** Computes scroll offsets for [webView]. */
    fun computeScroll(webView: WebView): Result<Unit> =
        runApi("computeScroll") { webView.computeScroll() }

    /** Returns the height of the HTML content in [webView]. */
    fun getContentHeight(webView: WebView): Int =
        runApi("getContentHeight") { webView.contentHeight }.getOrDefault(0)

    /** Sets the background [color] of [webView]. */
    fun setBackgroundColor(webView: WebView, color: Int): Result<Unit> =
        runApi("setBackgroundColor") { webView.setBackgroundColor(color) }

    /** Sets the rendering [layerType] and optional [paint] on [webView]. */
    fun setLayerType(webView: WebView, layerType: Int, paint: Paint? = null): Result<Unit> =
        runApi("setLayerType($layerType)") { webView.setLayerType(layerType, paint) }

    /** Sets the over-scroll [mode] on [webView]. */
    fun setOverScrollMode(webView: WebView, mode: Int): Result<Unit> =
        runApi("setOverScrollMode($mode)") { webView.overScrollMode = mode }

    /** Sets the scrollbar [style] on [webView]. */
    fun setScrollBarStyle(webView: WebView, style: Int): Result<Unit> =
        runApi("setScrollBarStyle($style)") { webView.scrollBarStyle = style }

    /** Returns whether the horizontal scrollbar overlays the view. */
    @Suppress("DEPRECATION")
    fun overlayHorizontalScrollbar(webView: WebView): Boolean =
        runApi("overlayHorizontalScrollbar") { webView.overlayHorizontalScrollbar() }.getOrDefault(false)

    /** Returns whether the vertical scrollbar overlays the view. */
    @Suppress("DEPRECATION")
    fun overlayVerticalScrollbar(webView: WebView): Boolean =
        runApi("overlayVerticalScrollbar") { webView.overlayVerticalScrollbar() }.getOrDefault(false)

    /** Sets whether the horizontal scrollbar overlays [webView]. */
    @Suppress("DEPRECATION")
    fun setHorizontalScrollbarOverlay(webView: WebView, overlay: Boolean): Result<Unit> =
        runApi("setHorizontalScrollbarOverlay($overlay)") {
            webView.setHorizontalScrollbarOverlay(overlay)
        }

    /** Sets whether the vertical scrollbar overlays [webView]. */
    @Suppress("DEPRECATION")
    fun setVerticalScrollbarOverlay(webView: WebView, overlay: Boolean): Result<Unit> =
        runApi("setVerticalScrollbarOverlay($overlay)") {
            webView.setVerticalScrollbarOverlay(overlay)
        }

    // -------------------------------------------------------------------------
    // Lifecycle, Timers, Cache & State
    // -------------------------------------------------------------------------

    /** Pauses [webView] timers, animations, and geolocation. */
    fun onPause(webView: WebView): Result<Unit> =
        runApi("onPause") { webView.onPause() }

    /** Resumes [webView] after a previous [onPause]. */
    fun onResume(webView: WebView): Result<Unit> =
        runApi("onResume") { webView.onResume() }

    /** Pauses all layout, parsing, and JavaScript timers for all WebViews. */
    fun pauseTimers(webView: WebView): Result<Unit> =
        runApi("pauseTimers") { webView.pauseTimers() }

    /** Resumes all layout, parsing, and JavaScript timers for all WebViews. */
    fun resumeTimers(webView: WebView): Result<Unit> =
        runApi("resumeTimers") { webView.resumeTimers() }

    /** Clears the resource cache (and optionally disk files). */
    fun clearCache(webView: WebView, includeDiskFiles: Boolean): Result<Unit> =
        runApi("clearCache(includeDiskFiles=$includeDiskFiles)") {
            webView.clearCache(includeDiskFiles)
        }

    /** Requests [webView] to free as much memory as possible. */
    @Suppress("DEPRECATION")
    fun freeMemory(webView: WebView): Result<Unit> =
        runApi("freeMemory") { webView.freeMemory() }

    /** Saves the state of [webView] into [outState]. */
    fun saveState(webView: WebView, outState: Bundle): WebBackForwardList? =
        runApi("saveState") { webView.saveState(outState) }.getOrNull()

    /** Restores the state of [webView] from [inState]. */
    fun restoreState(webView: WebView, inState: Bundle): WebBackForwardList? =
        runApi("restoreState") { webView.restoreState(inState) }.getOrNull()

    /** Enables full-document drawing for offscreen captures (call before WebView creation). */
    fun enableSlowWholeDocumentDraw(): Result<Unit> =
        runApi("enableSlowWholeDocumentDraw") { WebView.enableSlowWholeDocumentDraw() }

    // -------------------------------------------------------------------------
    // Messaging, Callbacks & Listeners
    // -------------------------------------------------------------------------

    /** Creates a two-port [WebMessagePort] channel for communicating with the page. */
    fun createWebMessageChannel(webView: WebView): Array<WebMessagePort>? =
        runApi("createWebMessageChannel") { webView.createWebMessageChannel() }.getOrNull()

    /** Posts a [WebMessage] to the main frame matching [targetOrigin]. */
    fun postWebMessage(webView: WebView, message: WebMessage, targetOrigin: Uri): Result<Unit> =
        runApi("postWebMessage") { webView.postWebMessage(message, targetOrigin) }

    /** Posts a [WebView.VisualStateCallback] to be invoked when visual state is ready. */
    fun postVisualStateCallback(
        webView: WebView,
        requestId: Long,
        callback: WebView.VisualStateCallback,
    ): Result<Unit> = runApi("postVisualStateCallback($requestId)") {
        webView.postVisualStateCallback(requestId, callback)
    }

    /** Registers a [DownloadListener] on [webView]. */
    fun setDownloadListener(webView: WebView, listener: DownloadListener?): Result<Unit> =
        runApi("setDownloadListener") { webView.setDownloadListener(listener) }

    /** Registers a legacy [WebView.PictureListener] on [webView]. */
    @Suppress("DEPRECATION")
    fun setPictureListener(webView: WebView, listener: WebView.PictureListener?): Result<Unit> =
        runApi("setPictureListener") { webView.setPictureListener(listener) }

    /** Requests the href of the focused anchor element, delivered to [hrefMsg]. */
    fun requestFocusNodeHref(webView: WebView, hrefMsg: Message?): Result<Unit> =
        runApi("requestFocusNodeHref") { webView.requestFocusNodeHref(hrefMsg) }

    /** Requests the URL of the last touched image, delivered to [msg]. */
    fun requestImageRef(webView: WebView, msg: Message): Result<Unit> =
        runApi("requestImageRef") { webView.requestImageRef(msg) }

    // -------------------------------------------------------------------------
    // Security, SSL, Auth, Safe Browsing & Renderer Process
    // -------------------------------------------------------------------------

    /** Returns the SSL certificate for the main top-level page. */
    fun getCertificate(webView: WebView): SslCertificate? =
        runApi("getCertificate") { webView.certificate }.getOrNull()

    /** Sets the SSL [certificate] for the main top-level page. */
    @Suppress("DEPRECATION")
    fun setCertificate(webView: WebView, certificate: SslCertificate?): Result<Unit> =
        runApi("setCertificate") { webView.setCertificate(certificate) }

    /** Clears the SSL preferences table stored by [webView]. */
    fun clearSslPreferences(webView: WebView): Result<Unit> =
        runApi("clearSslPreferences") { webView.clearSslPreferences() }

    /** Clears stored client certificate preferences across all WebViews. */
    fun clearClientCertPreferences(onCleared: Runnable?): Result<Unit> =
        runApi("clearClientCertPreferences") { WebView.clearClientCertPreferences(onCleared) }

    /** Retrieves stored HTTP auth credentials for [host] and [realm]. */
    @Suppress("DEPRECATION")
    fun getHttpAuthUsernamePassword(
        webView: WebView,
        host: String,
        realm: String,
    ): Array<String>? = runApi("getHttpAuthUsernamePassword($host)") {
        webView.getHttpAuthUsernamePassword(host, realm)
    }.getOrNull()

    /** Stores HTTP auth credentials for [host] and [realm]. */
    @Suppress("DEPRECATION")
    fun setHttpAuthUsernamePassword(
        webView: WebView,
        host: String,
        realm: String,
        username: String,
        password: String,
    ): Result<Unit> = runApi("setHttpAuthUsernamePassword($host)") {
        webView.setHttpAuthUsernamePassword(host, realm, username, password)
    }

    /** Saves username/password credentials for [host]. */
    @Suppress("DEPRECATION")
    fun savePassword(
        webView: WebView,
        host: String,
        username: String,
        password: String,
    ): Result<Unit> = runApi("savePassword($host)") {
        webView.savePassword(host, username, password)
    }

    /** Returns whether private browsing is enabled in [webView]. */
    @Suppress("DEPRECATION")
    fun isPrivateBrowsingEnabled(webView: WebView): Boolean =
        runApi("isPrivateBrowsingEnabled") { webView.isPrivateBrowsingEnabled }.getOrDefault(false)

    /** Initializes Safe Browsing (API 27+). */
    fun startSafeBrowsing(context: Context, callback: ValueCallback<Boolean>?): Result<Unit> =
        runApi("startSafeBrowsing") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                WebView.startSafeBrowsing(context.applicationContext, callback)
            } else {
                callback?.onReceiveValue(false)
            }
        }

    /** Sets the Safe Browsing allowlist of [hosts] (API 27+). */
    @Suppress("DEPRECATION")
    fun setSafeBrowsingWhitelist(
        hosts: List<String>,
        callback: ValueCallback<Boolean>?,
    ): Result<Unit> = runApi("setSafeBrowsingWhitelist(${hosts.size} hosts)") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            WebView.setSafeBrowsingWhitelist(hosts, callback)
        } else {
            callback?.onReceiveValue(false)
        }
    }

    /** Returns the Safe Browsing privacy policy [Uri] (API 27+). */
    fun getSafeBrowsingPrivacyPolicyUrl(): Uri? = runApi("getSafeBrowsingPrivacyPolicyUrl") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            WebView.getSafeBrowsingPrivacyPolicyUrl()
        } else {
            null
        }
    }.getOrNull()

    /** Returns the [PackageInfo] for the active WebView provider (API 26+). */
    fun getCurrentWebViewPackage(): PackageInfo? = runApi("getCurrentWebViewPackage") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WebView.getCurrentWebViewPackage()
        } else {
            null
        }
    }.getOrNull()

    /** Returns the [ClassLoader] used to load the WebView implementation (API 28+). */
    fun getWebViewClassLoader(): ClassLoader? = runApi("getWebViewClassLoader") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.getWebViewClassLoader()
        } else {
            null
        }
    }.getOrNull()

    /** Returns the [Looper] used by [webView] (API 28+). */
    fun getWebViewLooper(webView: WebView): Looper? = runApi("getWebViewLooper") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            webView.webViewLooper
        } else {
            Looper.getMainLooper()
        }
    }.getOrNull()

    /** Sets the data directory [suffix] for the current process (API 28+, must precede WebView init). */
    fun setDataDirectorySuffix(suffix: String): Result<Unit> = runApi("setDataDirectorySuffix($suffix)") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix(suffix)
        }
    }

    /** Disables WebView in the current process (API 28+, throws if WebView is already initialized). */
    fun disableWebView(): Result<Unit> = runApi("disableWebView") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.disableWebView()
        }
    }

    /** Enables or disables remote debugging of WebView contents. */
    fun setWebContentsDebuggingEnabled(enabled: Boolean): Result<Unit> =
        runApi("setWebContentsDebuggingEnabled($enabled)") {
            WebView.setWebContentsDebuggingEnabled(enabled)
        }

    /** Returns the requested renderer priority for [webView] (API 26+). */
    fun getRendererRequestedPriority(webView: WebView): Int =
        runApi("getRendererRequestedPriority") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                webView.rendererRequestedPriority
            } else {
                0
            }
        }.getOrDefault(0)

    /** Returns whether renderer priority is waived when [webView] is not visible (API 26+). */
    fun getRendererPriorityWaivedWhenNotVisible(webView: WebView): Boolean =
        runApi("getRendererPriorityWaivedWhenNotVisible") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                webView.rendererPriorityWaivedWhenNotVisible
            } else {
                false
            }
        }.getOrDefault(false)

    /** Sets the renderer priority policy for [webView] (API 26+). */
    fun setRendererPriorityPolicy(
        webView: WebView,
        rendererRequestedPriority: Int,
        waivedWhenNotVisible: Boolean,
    ): Result<Unit> = runApi("setRendererPriorityPolicy($rendererRequestedPriority)") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.setRendererPriorityPolicy(rendererRequestedPriority, waivedWhenNotVisible)
        }
    }

    /** Returns the [WebViewRenderProcess] associated with [webView] (API 29+). */
    fun getWebViewRenderProcess(webView: WebView): WebViewRenderProcess? =
        runApi("getWebViewRenderProcess") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                webView.webViewRenderProcess
            } else {
                null
            }
        }.getOrNull()

    /** Returns the active [WebViewRenderProcessClient] on [webView] (API 29+). */
    fun getWebViewRenderProcessClient(webView: WebView): WebViewRenderProcessClient? =
        runApi("getWebViewRenderProcessClient") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                webView.webViewRenderProcessClient
            } else {
                null
            }
        }.getOrNull()

    /** Sets the [WebViewRenderProcessClient] on [webView] (API 29+). */
    fun setWebViewRenderProcessClient(
        webView: WebView,
        client: WebViewRenderProcessClient?,
    ): Result<Unit> = runApi("setWebViewRenderProcessClient") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            webView.setWebViewRenderProcessClient(client)
        }
    }

    // -------------------------------------------------------------------------
    // Metadata, HitTest, Network, Address & Accessibility
    // -------------------------------------------------------------------------

    /** Returns the favicon [Bitmap] for the current page. */
    fun getFavicon(webView: WebView): Bitmap? =
        runApi("getFavicon") { webView.favicon }.getOrNull()

    /** Returns the [WebView.HitTestResult] for the last touched node. */
    fun getHitTestResult(webView: WebView): WebView.HitTestResult? =
        runApi("getHitTestResult") { webView.hitTestResult }.getOrNull()

    /** Notifies [webView] of network availability (`navigator.onLine`). */
    fun setNetworkAvailable(webView: WebView, networkUp: Boolean): Result<Unit> =
        runApi("setNetworkAvailable($networkUp)") { webView.setNetworkAvailable(networkUp) }

    /** Searches [addr] for a street address using WebView's legacy address detector. */
    @Suppress("DEPRECATION")
    fun findAddress(addr: String): String? =
        runApi("findAddress") { WebView.findAddress(addr) }.getOrNull()

    /** Returns the accessibility class name for [webView]. */
    fun getAccessibilityClassName(webView: WebView): CharSequence? =
        runApi("getAccessibilityClassName") { webView.accessibilityClassName }.getOrNull()

    /** Returns the [AccessibilityNodeProvider] for [webView]. */
    fun getAccessibilityNodeProvider(webView: WebView): AccessibilityNodeProvider? =
        runApi("getAccessibilityNodeProvider") { webView.accessibilityNodeProvider }.getOrNull()

    /** Returns the [TextClassifier] used by [webView] (API 27+). */
    fun getTextClassifier(webView: WebView): TextClassifier? =
        runApi("getTextClassifier") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                webView.textClassifier
            } else {
                null
            }
        }.getOrNull()

    /** Sets the [TextClassifier] used by [webView] (API 27+). */
    fun setTextClassifier(webView: WebView, textClassifier: TextClassifier?): Result<Unit> =
        runApi("setTextClassifier") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                webView.setTextClassifier(textClassifier)
            }
        }

    // -------------------------------------------------------------------------
    // Input, Key, Motion, Focus & View Events
    // -------------------------------------------------------------------------

    /** Dispatches a [KeyEvent] to [webView]. */
    fun dispatchKeyEvent(webView: WebView, event: KeyEvent): Boolean =
        runApi("dispatchKeyEvent(${event.keyCode})") { webView.dispatchKeyEvent(event) }.getOrDefault(false)

    /** Forwards [onKeyDown] to [webView]. */
    fun onKeyDown(webView: WebView, keyCode: Int, event: KeyEvent): Boolean =
        runApi("onKeyDown($keyCode)") { webView.onKeyDown(keyCode, event) }.getOrDefault(false)

    /** Forwards [onKeyUp] to [webView]. */
    fun onKeyUp(webView: WebView, keyCode: Int, event: KeyEvent): Boolean =
        runApi("onKeyUp($keyCode)") { webView.onKeyUp(keyCode, event) }.getOrDefault(false)

    /** Forwards [onKeyMultiple] to [webView]. */
    fun onKeyMultiple(
        webView: WebView,
        keyCode: Int,
        repeatCount: Int,
        event: KeyEvent,
    ): Boolean = runApi("onKeyMultiple($keyCode, $repeatCount)") {
        webView.onKeyMultiple(keyCode, repeatCount, event)
    }.getOrDefault(false)

    /** Forwards a touch [MotionEvent] to [webView]. */
    fun onTouchEvent(webView: WebView, event: MotionEvent): Boolean =
        runApi("onTouchEvent(${event.action})") { webView.onTouchEvent(event) }.getOrDefault(false)

    /** Forwards a hover [MotionEvent] to [webView]. */
    fun onHoverEvent(webView: WebView, event: MotionEvent): Boolean =
        runApi("onHoverEvent(${event.action})") { webView.onHoverEvent(event) }.getOrDefault(false)

    /** Forwards a generic [MotionEvent] to [webView]. */
    fun onGenericMotionEvent(webView: WebView, event: MotionEvent): Boolean =
        runApi("onGenericMotionEvent(${event.action})") {
            webView.onGenericMotionEvent(event)
        }.getOrDefault(false)

    /** Forwards a trackball [MotionEvent] to [webView]. */
    fun onTrackballEvent(webView: WebView, event: MotionEvent): Boolean =
        runApi("onTrackballEvent(${event.action})") {
            webView.onTrackballEvent(event)
        }.getOrDefault(false)

    /** Sets whether trackball events map to arrow keys. */
    @Suppress("DEPRECATION")
    fun setMapTrackballToArrowKeys(webView: WebView, setMap: Boolean): Result<Unit> =
        runApi("setMapTrackballToArrowKeys($setMap)") {
            webView.setMapTrackballToArrowKeys(setMap)
        }

    /** Resolves the [PointerIcon] for [event] at [pointerIndex]. */
    fun onResolvePointerIcon(
        webView: WebView,
        event: MotionEvent,
        pointerIndex: Int,
    ): PointerIcon? = runApi("onResolvePointerIcon($pointerIndex)") {
        webView.onResolvePointerIcon(event, pointerIndex)
    }.getOrNull()

    /** Forwards a [DragEvent] to [webView]. */
    fun onDragEvent(webView: WebView, event: DragEvent): Boolean =
        runApi("onDragEvent(${event.action})") { webView.onDragEvent(event) }.getOrDefault(false)

    /** Performs a long-click on [webView]. */
    fun performLongClick(webView: WebView): Boolean =
        runApi("performLongClick") { webView.performLongClick() }.getOrDefault(false)

    /** Returns whether [webView] is currently acting as a text editor. */
    fun onCheckIsTextEditor(webView: WebView): Boolean =
        runApi("onCheckIsTextEditor") { webView.onCheckIsTextEditor() }.getOrDefault(false)

    /** Creates an [InputConnection] for [webView] given [outAttrs]. */
    fun onCreateInputConnection(webView: WebView, outAttrs: EditorInfo): InputConnection? =
        runApi("onCreateInputConnection") { webView.onCreateInputConnection(outAttrs) }.getOrNull()

    /** Finds the currently focused view inside [webView]. */
    fun findFocus(webView: WebView): View? =
        runApi("findFocus") { webView.findFocus() }.getOrNull()

    /** Requests focus in [direction] with optional [previouslyFocusedRect]. */
    fun requestFocus(
        webView: WebView,
        direction: Int = View.FOCUS_DOWN,
        previouslyFocusedRect: Rect? = null,
    ): Boolean = runApi("requestFocus($direction)") {
        webView.requestFocus(direction, previouslyFocusedRect)
    }.getOrDefault(false)

    /** Requests that [rect] of [child] be scrolled onto the screen. */
    fun requestChildRectangleOnScreen(
        webView: WebView,
        child: View,
        rect: Rect,
        immediate: Boolean,
    ): Boolean = runApi("requestChildRectangleOnScreen") {
        webView.requestChildRectangleOnScreen(child, rect, immediate)
    }.getOrDefault(false)

    /** Notifies [webView] of a global focus change. */
    @Suppress("DEPRECATION")
    fun onGlobalFocusChanged(webView: WebView, oldFocus: View?, newFocus: View?): Result<Unit> =
        runApi("onGlobalFocusChanged") { webView.onGlobalFocusChanged(oldFocus, newFocus) }

    /** Notifies [webView] of a window focus change. */
    fun onWindowFocusChanged(webView: WebView, hasWindowFocus: Boolean): Result<Unit> =
        runApi("onWindowFocusChanged($hasWindowFocus)") {
            webView.onWindowFocusChanged(hasWindowFocus)
        }

    /** Notifies [webView] that a child view was added. */
    @Suppress("DEPRECATION")
    fun onChildViewAdded(webView: WebView, parent: View?, child: View?): Result<Unit> =
        runApi("onChildViewAdded") { webView.onChildViewAdded(parent, child) }

    /** Notifies [webView] that a child view was removed. */
    @Suppress("DEPRECATION")
    fun onChildViewRemoved(webView: WebView, parent: View?, child: View?): Result<Unit> =
        runApi("onChildViewRemoved") { webView.onChildViewRemoved(parent, child) }

    /** Notifies [webView] that a temporary detach has started. */
    fun onStartTemporaryDetach(webView: WebView): Result<Unit> =
        runApi("onStartTemporaryDetach") { webView.onStartTemporaryDetach() }

    /** Notifies [webView] that a temporary detach has finished. */
    fun onFinishTemporaryDetach(webView: WebView): Result<Unit> =
        runApi("onFinishTemporaryDetach") { webView.onFinishTemporaryDetach() }

    /** Returns whether [webView] should delay child pressed state. */
    @Suppress("DEPRECATION")
    fun shouldDelayChildPressedState(webView: WebView): Boolean =
        runApi("shouldDelayChildPressedState") {
            webView.shouldDelayChildPressedState()
        }.getOrDefault(false)

    /** Applies [insets] to [webView]. */
    fun onApplyWindowInsets(webView: WebView, insets: WindowInsets): WindowInsets? =
        runApi("onApplyWindowInsets") { webView.onApplyWindowInsets(insets) }.getOrNull()

    // -------------------------------------------------------------------------
    // Autofill, Virtual Structure & Translation
    // -------------------------------------------------------------------------

    /** Applies autofill [values] to virtual views inside [webView] (API 26+). */
    @RequiresApi(Build.VERSION_CODES.O)
    fun autofill(webView: WebView, values: SparseArray<AutofillValue>): Result<Unit> =
        runApi("autofill(${values.size()} entries)") { webView.autofill(values) }

    /** Returns whether virtual view [virtualId] is visible to the user for autofill (API 28+). */
    fun isVisibleToUserForAutofill(webView: WebView, virtualId: Int): Boolean =
        runApi("isVisibleToUserForAutofill($virtualId)") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                webView.isVisibleToUserForAutofill(virtualId)
            } else {
                false
            }
        }.getOrDefault(false)

    /** Populates [structure] with virtual view hierarchy for accessibility/assist. */
    fun onProvideVirtualStructure(webView: WebView, structure: ViewStructure): Result<Unit> =
        runApi("onProvideVirtualStructure") { webView.onProvideVirtualStructure(structure) }

    /** Populates [structure] with virtual view hierarchy for autofill (API 26+). */
    @RequiresApi(Build.VERSION_CODES.O)
    fun onProvideAutofillVirtualStructure(
        webView: WebView,
        structure: ViewStructure,
        flags: Int,
    ): Result<Unit> = runApi("onProvideAutofillVirtualStructure(flags=$flags)") {
        webView.onProvideAutofillVirtualStructure(structure, flags)
    }

    /** Populates [structure] with virtual view hierarchy for content capture (API 29+). */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun onProvideContentCaptureStructure(
        webView: WebView,
        structure: ViewStructure,
        flags: Int,
    ): Result<Unit> = runApi("onProvideContentCaptureStructure(flags=$flags)") {
        webView.onProvideContentCaptureStructure(structure, flags)
    }

    /** Creates virtual view translation requests for [virtualIds] (API 31+). */
    @RequiresApi(Build.VERSION_CODES.S)
    fun onCreateVirtualViewTranslationRequests(
        webView: WebView,
        virtualIds: LongArray,
        supportedFormats: IntArray,
        requestsCollector: Consumer<ViewTranslationRequest>,
    ): Result<Unit> = runApi("onCreateVirtualViewTranslationRequests(${virtualIds.size})") {
        webView.onCreateVirtualViewTranslationRequests(virtualIds, supportedFormats, requestsCollector)
    }

    /** Delivers virtual view translation [response] entries to [webView] (API 31+). */
    @RequiresApi(Build.VERSION_CODES.S)
    fun onVirtualViewTranslationResponses(
        webView: WebView,
        response: LongSparseArray<ViewTranslationResponse>,
    ): Result<Unit> = runApi("onVirtualViewTranslationResponses(${response.size()})") {
        webView.onVirtualViewTranslationResponses(response)
    }

    /** Dispatches creation of [ViewTranslationRequest] objects for [requests] (API 31+). */
    @RequiresApi(Build.VERSION_CODES.S)
    fun dispatchCreateViewTranslationRequest(
        webView: WebView,
        requests: MutableMap<AutofillId, LongArray>,
        supportedFormats: IntArray,
        capability: TranslationCapability,
        responses: MutableList<ViewTranslationRequest>,
    ): Result<Unit> = runApi("dispatchCreateViewTranslationRequest(${requests.size})") {
        webView.dispatchCreateViewTranslationRequest(requests, supportedFormats, capability, responses)
    }

    // -------------------------------------------------------------------------
    // 11. CookieManager, WebMessagePort, History & RenderProcess Controls
    // -------------------------------------------------------------------------

    /**
     * Inspects [CookieManager] policies and stored cookies for [url] on [webView].
     */
    fun inspectCookies(webView: WebView, url: String): CookieSnapshot {
        val cm = CookieManager.getInstance()
        return CookieSnapshot(
            acceptCookie = cm.acceptCookie(),
            acceptThirdPartyCookies = cm.acceptThirdPartyCookies(webView),
            hasCookies = cm.hasCookies(),
            cookieHeader = cm.getCookie(url) ?: "(none)",
        )
    }

    /**
     * Updates [CookieManager] accept-cookie and third-party-cookie policies for [webView].
     */
    fun setCookiePolicy(
        webView: WebView,
        acceptCookies: Boolean,
        acceptThirdParty: Boolean,
    ): Result<Unit> = runApi("setCookiePolicy(accept=$acceptCookies, 3p=$acceptThirdParty)") {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(acceptCookies)
        cm.setAcceptThirdPartyCookies(webView, acceptThirdParty)
    }

    /**
     * Sets a [cookie] string for [url] via [CookieManager.setCookie] and flushes to storage.
     */
    fun setCookieValue(url: String, cookie: String): Result<Unit> = runApi("setCookie($url)") {
        val cm = CookieManager.getInstance()
        cm.setCookie(url, cookie)
        cm.flush()
    }

    /**
     * Removes session cookies via [CookieManager.removeSessionCookies].
     */
    fun clearSessionCookies(onComplete: (Boolean) -> Unit = {}): Result<Unit> =
        runApi("removeSessionCookies") {
            CookieManager.getInstance().removeSessionCookies { removed ->
                onComplete(removed)
            }
        }

    /**
     * Removes all cookies via [CookieManager.removeAllCookies].
     */
    fun clearAllCookies(onComplete: (Boolean) -> Unit = {}): Result<Unit> =
        runApi("removeAllCookies") {
            CookieManager.getInstance().removeAllCookies { removed ->
                onComplete(removed)
            }
        }

    /**
     * Creates a [WebMessagePort] channel on [webView], sends [message] across port 0,
     * listens for a reply on port 0, and closes the ports cleanly.
     */
    fun testWebMessagePortRoundTrip(
        webView: WebView,
        message: String,
        onStatus: (String) -> Unit,
    ): Result<Unit> = runApi("WebMessagePort.roundTrip") {
        val ports = webView.createWebMessageChannel()
        val port0 = ports[0]
        val port1 = ports[1]
        port0.setWebMessageCallback(
            object : WebMessagePort.WebMessageCallback() {
                override fun onMessage(port: WebMessagePort, msg: WebMessage?) {
                    onStatus("WebMessagePort reply: ${msg?.data.orEmpty()}")
                    port.close()
                }
            },
        )
        port0.postMessage(WebMessage(message))
        port1.close()
        onStatus("Posted '$message' via WebMessagePort channel")
    }

    /**
     * Inspects [WebBackForwardList] entries on [webView] using `getCurrentIndex`,
     * `getCurrentItem`, and `getItemAtIndex`.
     */
    fun inspectBackForwardHistory(webView: WebView): List<String> {
        val list = webView.copyBackForwardList()
        val currentIdx = list.currentIndex
        val currentTitle = list.currentItem?.title ?: list.currentItem?.url ?: "none"
        val items = mutableListOf("currentIndex=$currentIdx ($currentTitle), size=${list.size}")
        for (i in 0 until list.size) {
            val item = list.getItemAtIndex(i)
            items.add("#$i: ${item.title ?: "Untitled"} (${item.url})")
        }
        return items
    }

    /**
     * Attempts to terminate the [WebViewRenderProcess] hosting [webView] (API 29+).
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun terminateRenderProcess(webView: WebView): Result<Boolean> =
        runApi("WebViewRenderProcess.terminate") {
            webView.webViewRenderProcess?.terminate() ?: false
        }

    /**
     * Applies a Safe Browsing action (`proceed` or `interstitial`) to [response] (API 27+).
     */
    @RequiresApi(Build.VERSION_CODES.O_MR1)
    fun handleSafeBrowsingAction(
        response: SafeBrowsingResponse,
        proceed: Boolean,
    ): Result<Unit> = runApi("SafeBrowsingResponse(proceed=$proceed)") {
        if (proceed) {
            response.proceed(false)
        } else {
            response.showInterstitial(true)
        }
    }
}
