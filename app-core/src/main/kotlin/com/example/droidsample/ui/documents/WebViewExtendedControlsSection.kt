package com.example.droidsample.ui.documents

import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.util.LongSparseArray
import android.util.SparseArray
import android.view.DragEvent
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewStructure
import android.view.WindowInsets
import android.view.autofill.AutofillValue
import android.view.inputmethod.EditorInfo
import android.view.textclassifier.TextClassifier
import android.view.translation.TranslationManager
import android.view.translation.TranslationSpec
import android.webkit.DownloadListener
import android.webkit.WebMessage
import android.webkit.WebView
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.droidsample.documents.WebViewExtendedController
import java.io.File
import java.util.function.Consumer

/** Categories of extended WebView SDK APIs shown in [WebViewExtendedControlsSection]. */
private enum class ExtendedApiCategory(val label: String) {
    NAVIGATION("Nav & Content"),
    FIND_ZOOM("Find, Zoom & Scroll"),
    LIFECYCLE_MSG("Lifecycle & Messaging"),
    SECURITY_PROCESS("Security & Process"),
    EVENTS_AUTOFILL("Events, Focus & Autofill"),
}

/**
 * Interactive lab card exposing all extended [WebView] SDK APIs from [WebViewExtendedController].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WebViewExtendedControlsSection(
    webView: WebView?,
    controller: WebViewExtendedController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf(ExtendedApiCategory.NAVIGATION) }
    var lastApiOutput by remember { mutableStateOf("Tap any WebView SDK action below.") }
    var urlInput by remember { mutableStateOf("https://example.com") }
    var findQuery by remember { mutableStateOf("DroidSample") }
    var savedBundle by remember { mutableStateOf<Bundle?>(null) }
    var lastDragEvent by remember { mutableStateOf<DragEvent?>(null) }
    var lastViewStructure by remember { mutableStateOf<ViewStructure?>(null) }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "WebView SDK API Lab",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            Text(
                text = lastApiOutput,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ExtendedApiCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = { Text(category.label) },
                    )
                }
            }

            when (selectedCategory) {
                ExtendedApiCategory.NAVIGATION -> NavigationAndContentControls(
                    webView = webView,
                    controller = controller,
                    urlInput = urlInput,
                    onUrlChange = { urlInput = it },
                    cacheDir = context.cacheDir,
                    onOutput = { lastApiOutput = it },
                )

                ExtendedApiCategory.FIND_ZOOM -> FindZoomAndScrollControls(
                    webView = webView,
                    controller = controller,
                    findQuery = findQuery,
                    onFindQueryChange = { findQuery = it },
                    onOutput = { lastApiOutput = it },
                )

                ExtendedApiCategory.LIFECYCLE_MSG -> LifecycleAndMessagingControls(
                    webView = webView,
                    controller = controller,
                    savedBundle = savedBundle,
                    onSaveBundle = { savedBundle = it },
                    onOutput = { lastApiOutput = it },
                )

                ExtendedApiCategory.SECURITY_PROCESS -> SecurityAndProcessControls(
                    webView = webView,
                    controller = controller,
                    onOutput = { lastApiOutput = it },
                )

                ExtendedApiCategory.EVENTS_AUTOFILL -> EventsAndAutofillControls(
                    webView = webView,
                    controller = controller,
                    lastDragEvent = lastDragEvent,
                    lastViewStructure = lastViewStructure,
                    onCaptureDragEvent = { lastDragEvent = it },
                    onOutput = { lastApiOutput = it },
                )
            }
        }
    }
}

/** Controls for WebView history navigation, URL loading, and content actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NavigationAndContentControls(
    webView: WebView?,
    controller: WebViewExtendedController,
    urlInput: String,
    onUrlChange: (String) -> Unit,
    cacheDir: File,
    onOutput: (String) -> Unit,
) {
    val enabled = webView != null
    OutlinedTextField(
        value = urlInput,
        onValueChange = onUrlChange,
        label = { Text("URL for loadUrl / postUrl") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ActionChip("canGoBack", enabled) {
            onOutput("canGoBack = ${controller.canGoBack(webView!!)}")
        }
        ActionChip("canGoForward", enabled) {
            onOutput("canGoForward = ${controller.canGoForward(webView!!)}")
        }
        ActionChip("canGoBackOrForward(-1)", enabled) {
            onOutput("canGoBackOrForward(-1) = ${controller.canGoBackOrForward(webView!!, -1)}")
        }
        ActionChip("goBack", enabled) {
            controller.goBack(webView!!)
            onOutput("goBack() invoked")
        }
        ActionChip("goForward", enabled) {
            controller.goForward(webView!!)
            onOutput("goForward() invoked")
        }
        ActionChip("goBackOrForward(-1)", enabled) {
            controller.goBackOrForward(webView!!, -1)
            onOutput("goBackOrForward(-1) invoked")
        }
        ActionChip("copyBackForwardList", enabled) {
            val list = controller.copyBackForwardList(webView!!)
            onOutput("history size = ${list?.size ?: 0}, currentIdx = ${list?.currentIndex ?: -1}")
        }
        ActionChip("clearHistory", enabled) {
            controller.clearHistory(webView!!)
            onOutput("clearHistory() invoked")
        }
        ActionChip("stopLoading", enabled) {
            controller.stopLoading(webView!!)
            onOutput("stopLoading() invoked")
        }
        ActionChip("reload", enabled) {
            controller.reload(webView!!)
            onOutput("reload() invoked")
        }
        ActionChip("getOriginalUrl", enabled) {
            onOutput("originalUrl = ${controller.getOriginalUrl(webView!!)}")
        }
        ActionChip("loadUrl", enabled) {
            controller.loadUrl(webView!!, urlInput)
            onOutput("loadUrl($urlInput) invoked")
        }
        ActionChip("loadData", enabled) {
            controller.loadData(webView!!, "<html><body><h3>Loaded via loadData()</h3></body></html>")
            onOutput("loadData() invoked")
        }
        ActionChip("postUrl", enabled) {
            controller.postUrl(webView!!, urlInput, "demo=1".toByteArray())
            onOutput("postUrl($urlInput) invoked")
        }
        ActionChip("saveWebArchive(file)", enabled) {
            val file = File(cacheDir, "webview_archive.mht").absolutePath
            controller.saveWebArchive(webView!!, file)
            onOutput("saveWebArchive($file) invoked")
        }
        ActionChip("saveWebArchive(auto)", enabled) {
            val base = File(cacheDir, "webview_auto").absolutePath
            controller.saveWebArchive(webView!!, base, true) { savedPath ->
                onOutput("saveWebArchive(auto) -> $savedPath")
            }
        }
        ActionChip("documentHasImages", enabled) {
            val msg = Message.obtain(
                Handler(Looper.getMainLooper()) { m ->
                    onOutput("documentHasImages -> arg1=${m.arg1}")
                    true
                },
            )
            controller.documentHasImages(webView!!, msg)
        }
        ActionChip("capturePicture", enabled) {
            val pic = controller.capturePicture(webView!!)
            onOutput("capturePicture -> ${pic?.width ?: 0}x${pic?.height ?: 0}")
        }
        ActionChip("clearView", enabled) {
            controller.clearView(webView!!)
            onOutput("clearView() invoked")
        }
        ActionChip("clearFormData", enabled) {
            controller.clearFormData(webView!!)
            onOutput("clearFormData() invoked")
        }
        ActionChip("getFavicon", enabled) {
            val bmp = controller.getFavicon(webView!!)
            onOutput("favicon = ${bmp?.let { "${it.width}x${it.height}" } ?: "null"}")
        }
        ActionChip("getHitTestResult", enabled) {
            val hit = controller.getHitTestResult(webView!!)
            onOutput("hitTest type=${hit?.type}, extra=${hit?.extra}")
        }
    }
}

/** Controls for WebView in-page find, zoom, and scroll actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FindZoomAndScrollControls(
    webView: WebView?,
    controller: WebViewExtendedController,
    findQuery: String,
    onFindQueryChange: (String) -> Unit,
    onOutput: (String) -> Unit,
) {
    val enabled = webView != null
    OutlinedTextField(
        value = findQuery,
        onValueChange = onFindQueryChange,
        label = { Text("Find Query") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ActionChip("findAll", enabled) {
            val count = controller.findAll(webView!!, findQuery)
            onOutput("findAll($findQuery) -> $count")
        }
        ActionChip("findAllAsync", enabled) {
            controller.findAllAsync(webView!!, findQuery)
            onOutput("findAllAsync($findQuery) invoked")
        }
        ActionChip("findNext(true)", enabled) {
            controller.findNext(webView!!, true)
            onOutput("findNext(true) invoked")
        }
        ActionChip("clearMatches", enabled) {
            controller.clearMatches(webView!!)
            onOutput("clearMatches() invoked")
        }
        ActionChip("setFindListener", enabled) {
            controller.setFindListener(webView!!) { activeOrdinal, numberOfMatches, isDone ->
                onOutput("FindListener: $activeOrdinal/$numberOfMatches done=$isDone")
            }
            onOutput("FindListener attached")
        }
        ActionChip("showFindDialog", enabled) {
            val shown = controller.showFindDialog(webView!!, findQuery, true)
            onOutput("showFindDialog -> $shown")
        }
        ActionChip("canZoomIn", enabled) {
            onOutput("canZoomIn = ${controller.canZoomIn(webView!!)}")
        }
        ActionChip("canZoomOut", enabled) {
            onOutput("canZoomOut = ${controller.canZoomOut(webView!!)}")
        }
        ActionChip("zoomIn", enabled) {
            onOutput("zoomIn = ${controller.zoomIn(webView!!)}")
        }
        ActionChip("zoomOut", enabled) {
            onOutput("zoomOut = ${controller.zoomOut(webView!!)}")
        }
        ActionChip("zoomBy(1.25f)", enabled) {
            controller.zoomBy(webView!!, 1.25f)
            onOutput("zoomBy(1.25f) invoked")
        }
        ActionChip("invokeZoomPicker", enabled) {
            controller.invokeZoomPicker(webView!!)
            onOutput("invokeZoomPicker() invoked")
        }
        ActionChip("setInitialScale(100)", enabled) {
            controller.setInitialScale(webView!!, 100)
            onOutput("setInitialScale(100) invoked")
        }
        ActionChip("getScale", enabled) {
            onOutput("scale = ${controller.getScale(webView!!)}")
        }
        ActionChip("pageUp(false)", enabled) {
            onOutput("pageUp = ${controller.pageUp(webView!!, false)}")
        }
        ActionChip("pageDown(false)", enabled) {
            onOutput("pageDown = ${controller.pageDown(webView!!, false)}")
        }
        ActionChip("flingScroll(0, 300)", enabled) {
            controller.flingScroll(webView!!, 0, 300)
            onOutput("flingScroll(0, 300) invoked")
        }
        ActionChip("computeScroll", enabled) {
            controller.computeScroll(webView!!)
            onOutput("computeScroll() invoked")
        }
        ActionChip("getContentHeight", enabled) {
            onOutput("contentHeight = ${controller.getContentHeight(webView!!)}")
        }
        ActionChip("setBackgroundColor", enabled) {
            controller.setBackgroundColor(webView!!, Color.WHITE)
            onOutput("setBackgroundColor(WHITE) invoked")
        }
        ActionChip("setLayerType(HARDWARE)", enabled) {
            controller.setLayerType(webView!!, View.LAYER_TYPE_HARDWARE, null)
            onOutput("setLayerType(HARDWARE) invoked")
        }
        ActionChip("setOverScrollMode", enabled) {
            controller.setOverScrollMode(webView!!, View.OVER_SCROLL_IF_CONTENT_SCROLLS)
            onOutput("setOverScrollMode(IF_CONTENT_SCROLLS) invoked")
        }
        ActionChip("setScrollBarStyle", enabled) {
            controller.setScrollBarStyle(webView!!, View.SCROLLBARS_INSIDE_OVERLAY)
            onOutput("setScrollBarStyle(INSIDE_OVERLAY) invoked")
        }
        ActionChip("overlayHorizontalScrollbar", enabled) {
            onOutput("overlayHorizontalScrollbar = ${controller.overlayHorizontalScrollbar(webView!!)}")
        }
        ActionChip("overlayVerticalScrollbar", enabled) {
            onOutput("overlayVerticalScrollbar = ${controller.overlayVerticalScrollbar(webView!!)}")
        }
        ActionChip("setHorizontalScrollbarOverlay", enabled) {
            controller.setHorizontalScrollbarOverlay(webView!!, true)
            onOutput("setHorizontalScrollbarOverlay(true) invoked")
        }
        ActionChip("setVerticalScrollbarOverlay", enabled) {
            controller.setVerticalScrollbarOverlay(webView!!, true)
            onOutput("setVerticalScrollbarOverlay(true) invoked")
        }
    }
}

/** Controls for WebView lifecycle, state persistence, cache, and messaging APIs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LifecycleAndMessagingControls(
    webView: WebView?,
    controller: WebViewExtendedController,
    savedBundle: Bundle?,
    onSaveBundle: (Bundle) -> Unit,
    onOutput: (String) -> Unit,
) {
    val enabled = webView != null
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ActionChip("onPause", enabled) {
            controller.onPause(webView!!)
            onOutput("onPause() invoked")
        }
        ActionChip("onResume", enabled) {
            controller.onResume(webView!!)
            onOutput("onResume() invoked")
        }
        ActionChip("pauseTimers", enabled) {
            controller.pauseTimers(webView!!)
            onOutput("pauseTimers() invoked")
        }
        ActionChip("resumeTimers", enabled) {
            controller.resumeTimers(webView!!)
            onOutput("resumeTimers() invoked")
        }
        ActionChip("clearCache(true)", enabled) {
            controller.clearCache(webView!!, true)
            onOutput("clearCache(true) invoked")
        }
        ActionChip("freeMemory", enabled) {
            controller.freeMemory(webView!!)
            onOutput("freeMemory() invoked")
        }
        ActionChip("saveState", enabled) {
            val bundle = Bundle()
            val list = controller.saveState(webView!!, bundle)
            onSaveBundle(bundle)
            onOutput("saveState -> ${list?.size ?: 0} history items saved")
        }
        ActionChip("restoreState", enabled && savedBundle != null) {
            val list = controller.restoreState(webView!!, savedBundle!!)
            onOutput("restoreState -> ${list?.size ?: 0} history items restored")
        }
        ActionChip("enableSlowWholeDocumentDraw", true) {
            controller.enableSlowWholeDocumentDraw()
            onOutput("enableSlowWholeDocumentDraw() invoked")
        }
        ActionChip("createWebMessageChannel", enabled) {
            val ports = controller.createWebMessageChannel(webView!!)
            onOutput("createWebMessageChannel -> ${ports?.size ?: 0} ports")
        }
        ActionChip("postWebMessage", enabled) {
            controller.postWebMessage(webView!!, WebMessage("Hello from postWebMessage"), Uri.parse("*"))
            onOutput("postWebMessage() invoked")
        }
        ActionChip("postVisualStateCallback", enabled) {
            controller.postVisualStateCallback(
                webView!!,
                101L,
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        onOutput("VisualStateCallback complete id=$requestId")
                    }
                },
            )
        }
        ActionChip("setDownloadListener", enabled) {
            controller.setDownloadListener(
                webView!!,
                DownloadListener { url, _, _, mimeType, contentLength ->
                    onOutput("DownloadListener: $url ($mimeType, $contentLength B)")
                },
            )
            onOutput("DownloadListener attached")
        }
        @Suppress("DEPRECATION")
        ActionChip("setPictureListener", enabled) {
            controller.setPictureListener(
                webView!!,
                WebView.PictureListener { _, picture ->
                    onOutput("PictureListener: ${picture?.width ?: 0}x${picture?.height ?: 0}")
                },
            )
            onOutput("PictureListener attached")
        }
        ActionChip("requestFocusNodeHref", enabled) {
            val msg = Message.obtain(
                Handler(Looper.getMainLooper()) { m ->
                    onOutput("focusNodeHref url=${m.data.getString("url")}")
                    true
                },
            )
            controller.requestFocusNodeHref(webView!!, msg)
        }
        ActionChip("requestImageRef", enabled) {
            val msg = Message.obtain(
                Handler(Looper.getMainLooper()) { m ->
                    onOutput("imageRef url=${m.data.getString("url")}")
                    true
                },
            )
            controller.requestImageRef(webView!!, msg)
        }
    }
}

/** Controls for WebView SSL certificates, HTTP auth, and renderer process APIs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityAndProcessControls(
    webView: WebView?,
    controller: WebViewExtendedController,
    onOutput: (String) -> Unit,
) {
    val context = LocalContext.current
    val enabled = webView != null
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ActionChip("getCertificate", enabled) {
            val cert = controller.getCertificate(webView!!)
            onOutput("certificate = ${cert?.issuedTo?.dName ?: "null"}")
        }
        ActionChip("setCertificate(null)", enabled) {
            controller.setCertificate(webView!!, null)
            onOutput("setCertificate(null) invoked")
        }
        ActionChip("clearSslPreferences", enabled) {
            controller.clearSslPreferences(webView!!)
            onOutput("clearSslPreferences() invoked")
        }
        ActionChip("clearClientCertPreferences", true) {
            controller.clearClientCertPreferences {
                onOutput("clearClientCertPreferences completed")
            }
        }
        ActionChip("setHttpAuthUsernamePassword", enabled) {
            controller.setHttpAuthUsernamePassword(webView!!, "example.com", "realm", "user", "pass")
            onOutput("setHttpAuthUsernamePassword(example.com) invoked")
        }
        ActionChip("getHttpAuthUsernamePassword", enabled) {
            val creds = controller.getHttpAuthUsernamePassword(webView!!, "example.com", "realm")
            onOutput("httpAuth = ${creds?.joinToString(":") ?: "null"}")
        }
        ActionChip("savePassword", enabled) {
            controller.savePassword(webView!!, "example.com", "user", "pass")
            onOutput("savePassword(example.com) invoked")
        }
        ActionChip("isPrivateBrowsingEnabled", enabled) {
            onOutput("isPrivateBrowsingEnabled = ${controller.isPrivateBrowsingEnabled(webView!!)}")
        }
        ActionChip("startSafeBrowsing", true) {
            controller.startSafeBrowsing(context) { ok ->
                onOutput("startSafeBrowsing -> $ok")
            }
        }
        ActionChip("setSafeBrowsingWhitelist", true) {
            controller.setSafeBrowsingWhitelist(listOf("example.com")) { ok ->
                onOutput("setSafeBrowsingWhitelist -> $ok")
            }
        }
        ActionChip("getSafeBrowsingPrivacyPolicyUrl", true) {
            onOutput("privacyPolicyUrl = ${controller.getSafeBrowsingPrivacyPolicyUrl()}")
        }
        ActionChip("getCurrentWebViewPackage", true) {
            val pkg = controller.getCurrentWebViewPackage()
            onOutput("WebView pkg = ${pkg?.packageName ?: "unknown"} (${pkg?.versionName ?: "?"})")
        }
        ActionChip("getWebViewClassLoader", true) {
            onOutput("classLoader = ${controller.getWebViewClassLoader()?.javaClass?.simpleName}")
        }
        ActionChip("getWebViewLooper", enabled) {
            onOutput("looper = ${controller.getWebViewLooper(webView!!)?.thread?.name}")
        }
        ActionChip("setDataDirectorySuffix", true) {
            val res = controller.setDataDirectorySuffix("droidsample")
            onOutput("setDataDirectorySuffix -> ${if (res.isSuccess) "ok" else res.exceptionOrNull()?.message}")
        }
        ActionChip("disableWebView", true) {
            val res = controller.disableWebView()
            onOutput("disableWebView -> ${if (res.isSuccess) "ok" else res.exceptionOrNull()?.message}")
        }
        ActionChip("setWebContentsDebuggingEnabled", true) {
            controller.setWebContentsDebuggingEnabled(true)
            onOutput("setWebContentsDebuggingEnabled(true) invoked")
        }
        ActionChip("getRendererRequestedPriority", enabled) {
            onOutput("rendererPriority = ${controller.getRendererRequestedPriority(webView!!)}")
        }
        ActionChip("getRendererPriorityWaived", enabled) {
            onOutput("priorityWaived = ${controller.getRendererPriorityWaivedWhenNotVisible(webView!!)}")
        }
        ActionChip("setRendererPriorityPolicy", enabled) {
            controller.setRendererPriorityPolicy(webView!!, WebView.RENDERER_PRIORITY_IMPORTANT, false)
            onOutput("setRendererPriorityPolicy(IMPORTANT, false) invoked")
        }
        ActionChip("getWebViewRenderProcess", enabled) {
            val proc = controller.getWebViewRenderProcess(webView!!)
            onOutput("renderProcess = ${proc?.toString() ?: "null"}")
        }
        ActionChip("getWebViewRenderProcessClient", enabled) {
            val client = controller.getWebViewRenderProcessClient(webView!!)
            onOutput("renderProcessClient = ${client?.javaClass?.simpleName ?: "null"}")
        }
        ActionChip("setWebViewRenderProcessClient", enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                controller.setWebViewRenderProcessClient(
                    webView!!,
                    object : WebViewRenderProcessClient() {
                        override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) {
                            onOutput("RenderProcess unresponsive")
                        }

                        override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) {
                            onOutput("RenderProcess responsive")
                        }
                    },
                )
                onOutput("WebViewRenderProcessClient attached")
            } else {
                onOutput("setWebViewRenderProcessClient requires API 29+")
            }
        }
        ActionChip("setNetworkAvailable(true)", enabled) {
            controller.setNetworkAvailable(webView!!, true)
            onOutput("setNetworkAvailable(true) invoked")
        }
        ActionChip("findAddress", true) {
            val addr = controller.findAddress("1600 Amphitheatre Pkwy, Mountain View, CA 94043")
            onOutput("findAddress -> $addr")
        }
        ActionChip("getAccessibilityClassName", enabled) {
            onOutput("a11yClass = ${controller.getAccessibilityClassName(webView!!)}")
        }
        ActionChip("getAccessibilityNodeProvider", enabled) {
            onOutput("a11yProvider = ${controller.getAccessibilityNodeProvider(webView!!)}")
        }
        ActionChip("getTextClassifier", enabled) {
            onOutput("textClassifier = ${controller.getTextClassifier(webView!!)}")
        }
        ActionChip("setTextClassifier(NO_OP)", enabled) {
            val classifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) TextClassifier.NO_OP else null
            controller.setTextClassifier(webView!!, classifier)
            onOutput("setTextClassifier(NO_OP) invoked")
        }
    }
}

/** Controls for WebView key events, drag-and-drop, focus, and autofill APIs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventsAndAutofillControls(
    webView: WebView?,
    controller: WebViewExtendedController,
    lastDragEvent: DragEvent?,
    lastViewStructure: ViewStructure?,
    onCaptureDragEvent: (DragEvent) -> Unit,
    onOutput: (String) -> Unit,
) {
    val context = LocalContext.current
    val enabled = webView != null
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ActionChip("dispatchKeyEvent", enabled) {
            val ev = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
            onOutput("dispatchKeyEvent = ${controller.dispatchKeyEvent(webView!!, ev)}")
        }
        ActionChip("onKeyDown", enabled) {
            val ev = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
            onOutput("onKeyDown = ${controller.onKeyDown(webView!!, KeyEvent.KEYCODE_SPACE, ev)}")
        }
        ActionChip("onKeyUp", enabled) {
            val ev = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE)
            onOutput("onKeyUp = ${controller.onKeyUp(webView!!, KeyEvent.KEYCODE_SPACE, ev)}")
        }
        ActionChip("onKeyMultiple", enabled) {
            val ev = KeyEvent(SystemClock.uptimeMillis(), "a", 0, 0)
            onOutput("onKeyMultiple = ${controller.onKeyMultiple(webView!!, KeyEvent.KEYCODE_A, 1, ev)}")
        }
        ActionChip("onTouchEvent", enabled) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
            try {
                onOutput("onTouchEvent = ${controller.onTouchEvent(webView!!, ev)}")
            } finally {
                ev.recycle()
            }
        }
        ActionChip("onHoverEvent", enabled) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_HOVER_MOVE, 10f, 10f, 0)
            try {
                onOutput("onHoverEvent = ${controller.onHoverEvent(webView!!, ev)}")
            } finally {
                ev.recycle()
            }
        }
        ActionChip("onGenericMotionEvent", enabled) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_SCROLL, 10f, 10f, 0)
            try {
                onOutput("onGenericMotionEvent = ${controller.onGenericMotionEvent(webView!!, ev)}")
            } finally {
                ev.recycle()
            }
        }
        ActionChip("onTrackballEvent", enabled) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE, 1f, 1f, 0)
            try {
                onOutput("onTrackballEvent = ${controller.onTrackballEvent(webView!!, ev)}")
            } finally {
                ev.recycle()
            }
        }
        ActionChip("setMapTrackballToArrowKeys", enabled) {
            controller.setMapTrackballToArrowKeys(webView!!, true)
            onOutput("setMapTrackballToArrowKeys(true) invoked")
        }
        ActionChip("onResolvePointerIcon", enabled) {
            val now = SystemClock.uptimeMillis()
            val ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_HOVER_MOVE, 10f, 10f, 0)
            try {
                val icon = controller.onResolvePointerIcon(webView!!, ev, 0)
                onOutput("pointerIcon = $icon")
            } finally {
                ev.recycle()
            }
        }
        ActionChip("onDragEvent", enabled) {
            webView!!.setOnDragListener { _, event ->
                onCaptureDragEvent(event)
                controller.onDragEvent(webView, event)
            }
            val ev = lastDragEvent
            if (ev != null) {
                onOutput("onDragEvent = ${controller.onDragEvent(webView, ev)}")
            } else {
                onOutput("DragListener attached; onDragEvent ready for DragEvent")
            }
        }
        ActionChip("performLongClick", enabled) {
            onOutput("performLongClick = ${controller.performLongClick(webView!!)}")
        }
        ActionChip("onCheckIsTextEditor", enabled) {
            onOutput("onCheckIsTextEditor = ${controller.onCheckIsTextEditor(webView!!)}")
        }
        ActionChip("onCreateInputConnection", enabled) {
            val conn = controller.onCreateInputConnection(webView!!, EditorInfo())
            onOutput("inputConnection = $conn")
        }
        ActionChip("findFocus", enabled) {
            onOutput("findFocus = ${controller.findFocus(webView!!)?.javaClass?.simpleName}")
        }
        ActionChip("requestFocus", enabled) {
            onOutput("requestFocus = ${controller.requestFocus(webView!!, View.FOCUS_DOWN, null)}")
        }
        ActionChip("requestChildRectangleOnScreen", enabled) {
            val ok = controller.requestChildRectangleOnScreen(webView!!, webView, Rect(0, 0, 100, 100), true)
            onOutput("requestChildRectangleOnScreen = $ok")
        }
        ActionChip("onGlobalFocusChanged", enabled) {
            controller.onGlobalFocusChanged(webView!!, null, webView)
            onOutput("onGlobalFocusChanged() invoked")
        }
        ActionChip("onWindowFocusChanged", enabled) {
            controller.onWindowFocusChanged(webView!!, true)
            onOutput("onWindowFocusChanged(true) invoked")
        }
        ActionChip("onChildViewAdded", enabled) {
            controller.onChildViewAdded(webView!!, webView, null)
            onOutput("onChildViewAdded() invoked")
        }
        ActionChip("onChildViewRemoved", enabled) {
            controller.onChildViewRemoved(webView!!, webView, null)
            onOutput("onChildViewRemoved() invoked")
        }
        ActionChip("onStartTemporaryDetach", enabled) {
            controller.onStartTemporaryDetach(webView!!)
            onOutput("onStartTemporaryDetach() invoked")
        }
        ActionChip("onFinishTemporaryDetach", enabled) {
            controller.onFinishTemporaryDetach(webView!!)
            onOutput("onFinishTemporaryDetach() invoked")
        }
        ActionChip("shouldDelayChildPressedState", enabled) {
            onOutput("shouldDelayChildPressedState = ${controller.shouldDelayChildPressedState(webView!!)}")
        }
        ActionChip("onApplyWindowInsets", enabled) {
            val insets = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsets.Builder().build()
            } else {
                webView!!.rootWindowInsets
            }
            if (insets != null) {
                controller.onApplyWindowInsets(webView!!, insets)
                onOutput("onApplyWindowInsets() invoked")
            } else {
                onOutput("rootWindowInsets unavailable")
            }
        }
        ActionChip("autofill", enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val values = SparseArray<AutofillValue>().apply {
                    put(1, AutofillValue.forText("demo"))
                }
                controller.autofill(webView!!, values)
                onOutput("autofill() invoked")
            } else {
                onOutput("autofill requires API 26+")
            }
        }
        ActionChip("isVisibleToUserForAutofill", enabled) {
            onOutput("isVisibleToUserForAutofill = ${controller.isVisibleToUserForAutofill(webView!!, 0)}")
        }
        ActionChip("onProvideVirtualStructure", enabled) {
            val structure = lastViewStructure
            if (structure != null) {
                controller.onProvideVirtualStructure(webView!!, structure)
                onOutput("onProvideVirtualStructure() invoked")
            } else {
                onOutput("onProvideVirtualStructure: awaits system ViewStructure")
            }
        }
        ActionChip("onProvideAutofillVirtualStructure", enabled) {
            val structure = lastViewStructure
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && structure != null) {
                controller.onProvideAutofillVirtualStructure(webView!!, structure, 0)
                onOutput("onProvideAutofillVirtualStructure() invoked")
            } else {
                onOutput("onProvideAutofillVirtualStructure: requires API 26+ & system ViewStructure")
            }
        }
        ActionChip("onProvideContentCaptureStructure", enabled) {
            val structure = lastViewStructure
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && structure != null) {
                controller.onProvideContentCaptureStructure(webView!!, structure, 0)
                onOutput("onProvideContentCaptureStructure() invoked")
            } else {
                onOutput("onProvideContentCaptureStructure: requires API 29+ & system ViewStructure")
            }
        }
        ActionChip("onCreateVirtualViewTranslationRequests", enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                controller.onCreateVirtualViewTranslationRequests(
                    webView!!,
                    longArrayOf(1L),
                    intArrayOf(TranslationSpec.DATA_FORMAT_TEXT),
                    Consumer { req -> onOutput("TranslationRequest: ${req.autofillId}") },
                )
                onOutput("onCreateVirtualViewTranslationRequests() invoked")
            } else {
                onOutput("onCreateVirtualViewTranslationRequests requires API 31+")
            }
        }
        ActionChip("onVirtualViewTranslationResponses", enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                controller.onVirtualViewTranslationResponses(webView!!, LongSparseArray())
                onOutput("onVirtualViewTranslationResponses() invoked")
            } else {
                onOutput("onVirtualViewTranslationResponses requires API 31+")
            }
        }
        ActionChip("dispatchCreateViewTranslationRequest", enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val tm = context.getSystemService(TranslationManager::class.java)
                val cap = tm?.getOnDeviceTranslationCapabilities(
                    TranslationSpec.DATA_FORMAT_TEXT,
                    TranslationSpec.DATA_FORMAT_TEXT,
                )?.firstOrNull()
                if (cap != null) {
                    controller.dispatchCreateViewTranslationRequest(
                        webView!!,
                        mutableMapOf(),
                        intArrayOf(TranslationSpec.DATA_FORMAT_TEXT),
                        cap,
                        mutableListOf(),
                    )
                    onOutput("dispatchCreateViewTranslationRequest() invoked")
                } else {
                    onOutput("No on-device TranslationCapability available")
                }
            } else {
                onOutput("dispatchCreateViewTranslationRequest requires API 31+")
            }
        }
    }
}

/** Compact chip button for triggering an extended WebView API action. */
@Composable
private fun ActionChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
    )
}
