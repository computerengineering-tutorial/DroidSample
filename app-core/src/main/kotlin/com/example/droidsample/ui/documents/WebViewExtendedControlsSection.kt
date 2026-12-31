package com.example.droidsample.ui.documents

import android.graphics.Color as AndroidColor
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
import android.webkit.SafeBrowsingResponse
import android.webkit.WebMessage
import android.webkit.WebView
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.droidsample.documents.CookieSnapshot
import com.example.droidsample.documents.WebViewExtendedController
import com.example.droidsample.ui.common.LabBooleanList
import com.example.droidsample.ui.common.LabChipSelector
import com.example.droidsample.ui.common.LabCodeBlock
import com.example.droidsample.ui.common.LabCollapsibleSection
import com.example.droidsample.ui.common.LabKeyValueList
import com.example.droidsample.ui.common.LabTextField
import java.io.File
import java.util.function.Consumer

/** Categories of extended WebView SDK APIs shown in [WebViewExtendedControlsSection]. */
private enum class ExtendedApiCategory(val label: String) {
    NAVIGATION("Nav & Content"),
    FIND_ZOOM("Find, Zoom & Scroll"),
    LIFECYCLE_MSG("Lifecycle & Messaging"),
    SECURITY_PROCESS("Security & Process"),
    EVENTS_AUTOFILL("Events, Focus & Autofill"),
    COOKIES_HISTORY("Cookies, Ports & History"),
}

/** Descriptor for an extended [WebView] SDK action chip. */
private data class WebApiAction(
    val label: String,
    val requiresWebView: Boolean = true,
    val extraEnabled: Boolean = true,
    val onRun: (WebView?) -> Unit,
)

/**
 * Interactive lab section exposing all extended [WebView] SDK APIs from [WebViewExtendedController].
 */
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
    val lastViewStructure by remember { mutableStateOf<ViewStructure?>(null) }
    var cookieSnapshot by remember { mutableStateOf<CookieSnapshot?>(null) }

    LabCollapsibleSection(
        title = "WebView SDK API Lab",
        subtitle = selectedCategory.label,
        initialExpanded = true,
        modifier = modifier,
    ) {
        LabCodeBlock(text = lastApiOutput, title = "SDK Output", maxHeight = 96.dp)
        LabChipSelector(
            options = ExtendedApiCategory.entries,
            selected = selectedCategory,
            onSelect = { selectedCategory = it },
            labelProvider = { it.label },
            scrollable = true,
        )

        val actions = when (selectedCategory) {
            ExtendedApiCategory.NAVIGATION -> {
                LabTextField(value = urlInput, onValueChange = { urlInput = it }, label = "URL for loadUrl / postUrl")
                navigationActions(controller, urlInput, context.cacheDir) { lastApiOutput = it }
            }
            ExtendedApiCategory.FIND_ZOOM -> {
                LabTextField(value = findQuery, onValueChange = { findQuery = it }, label = "Find Query")
                findZoomActions(controller, findQuery) { lastApiOutput = it }
            }
            ExtendedApiCategory.LIFECYCLE_MSG -> lifecycleActions(controller, savedBundle, { savedBundle = it }) { lastApiOutput = it }
            ExtendedApiCategory.SECURITY_PROCESS -> securityActions(controller, context) { lastApiOutput = it }
            ExtendedApiCategory.EVENTS_AUTOFILL -> eventsAutofillActions(controller, context, lastDragEvent, lastViewStructure, { lastDragEvent = it }) { lastApiOutput = it }
            ExtendedApiCategory.COOKIES_HISTORY -> {
                LabTextField(value = urlInput, onValueChange = { urlInput = it }, label = "Cookie Target URL")
                cookieSnapshot?.let { snap ->
                    LabBooleanList(
                        "acceptCookie" to snap.acceptCookie,
                        "acceptThirdPartyCookies" to snap.acceptThirdPartyCookies,
                        "hasCookies" to snap.hasCookies,
                        trueLabel = "Enabled",
                        falseLabel = "Disabled",
                    )
                    LabKeyValueList("Cookie Header" to snap.cookieHeader, monospace = true)
                }
                cookiesAndHistoryActions(
                    controller = controller,
                    url = urlInput,
                    onSnapshot = { cookieSnapshot = it },
                    onOutput = { lastApiOutput = it },
                )
            }
        }
        WebApiChipGrid(webView = webView, actions = actions)
    }
}

/** Renders a wrapping [FlowRow] of [AssistChip]s for the given [actions]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebApiChipGrid(webView: WebView?, actions: List<WebApiAction>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        actions.forEach { action ->
            AssistChip(
                onClick = { action.onRun(webView) },
                enabled = (!action.requiresWebView || webView != null) && action.extraEnabled,
                label = { Text(action.label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}

/** Builds navigation, content-loading, and archive [WebApiAction] entries. */
private fun navigationActions(
    controller: WebViewExtendedController,
    urlInput: String,
    cacheDir: File,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("canGoBack") { wv -> onOutput("canGoBack = ${controller.canGoBack(wv!!)}") },
    WebApiAction("canGoForward") { wv -> onOutput("canGoForward = ${controller.canGoForward(wv!!)}") },
    WebApiAction("canGoBackOrForward(-1)") { wv -> onOutput("canGoBackOrForward(-1) = ${controller.canGoBackOrForward(wv!!, -1)}") },
    WebApiAction("goBack") { wv -> controller.goBack(wv!!); onOutput("goBack() invoked") },
    WebApiAction("goForward") { wv -> controller.goForward(wv!!); onOutput("goForward() invoked") },
    WebApiAction("goBackOrForward(-1)") { wv -> controller.goBackOrForward(wv!!, -1); onOutput("goBackOrForward(-1) invoked") },
    WebApiAction("copyBackForwardList") { wv ->
        val list = controller.copyBackForwardList(wv!!)
        onOutput("history size = ${list?.size ?: 0}, currentIdx = ${list?.currentIndex ?: -1}")
    },
    WebApiAction("clearHistory") { wv -> controller.clearHistory(wv!!); onOutput("clearHistory() invoked") },
    WebApiAction("stopLoading") { wv -> controller.stopLoading(wv!!); onOutput("stopLoading() invoked") },
    WebApiAction("reload") { wv -> controller.reload(wv!!); onOutput("reload() invoked") },
    WebApiAction("getOriginalUrl") { wv -> onOutput("originalUrl = ${controller.getOriginalUrl(wv!!)}") },
    WebApiAction("loadUrl") { wv -> controller.loadUrl(wv!!, urlInput); onOutput("loadUrl($urlInput) invoked") },
    WebApiAction("loadData") { wv -> controller.loadData(wv!!, "<html><body><h3>Loaded via loadData()</h3></body></html>"); onOutput("loadData() invoked") },
    WebApiAction("postUrl") { wv -> controller.postUrl(wv!!, urlInput, "demo=1".toByteArray()); onOutput("postUrl($urlInput) invoked") },
    WebApiAction("saveWebArchive(file)") { wv ->
        val file = File(cacheDir, "webview_archive.mht").absolutePath
        controller.saveWebArchive(wv!!, file)
        onOutput("saveWebArchive($file) invoked")
    },
    WebApiAction("saveWebArchive(auto)") { wv ->
        val base = File(cacheDir, "webview_auto").absolutePath
        controller.saveWebArchive(wv!!, base, true) { onOutput("saveWebArchive(auto) -> $it") }
    },
    WebApiAction("documentHasImages") { wv -> controller.documentHasImages(wv!!, mainMsg { onOutput("documentHasImages -> arg1=${it.arg1}") }) },
    WebApiAction("capturePicture") { wv ->
        val pic = controller.capturePicture(wv!!)
        onOutput("capturePicture -> ${pic?.width ?: 0}x${pic?.height ?: 0}")
    },
    WebApiAction("clearView") { wv -> controller.clearView(wv!!); onOutput("clearView() invoked") },
    WebApiAction("clearFormData") { wv -> controller.clearFormData(wv!!); onOutput("clearFormData() invoked") },
    WebApiAction("getFavicon") { wv ->
        val bmp = controller.getFavicon(wv!!)
        onOutput("favicon = ${bmp?.let { "${it.width}x${it.height}" } ?: "null"}")
    },
    WebApiAction("getHitTestResult") { wv ->
        val hit = controller.getHitTestResult(wv!!)
        onOutput("hitTest type=${hit?.type}, extra=${hit?.extra}")
    },
)

/** Builds in-page find, zoom, and scroll [WebApiAction] entries. */
private fun findZoomActions(
    controller: WebViewExtendedController,
    findQuery: String,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("findAll") { wv -> onOutput("findAll($findQuery) -> ${controller.findAll(wv!!, findQuery)}") },
    WebApiAction("findAllAsync") { wv -> controller.findAllAsync(wv!!, findQuery); onOutput("findAllAsync($findQuery) invoked") },
    WebApiAction("findNext(true)") { wv -> controller.findNext(wv!!, true); onOutput("findNext(true) invoked") },
    WebApiAction("clearMatches") { wv -> controller.clearMatches(wv!!); onOutput("clearMatches() invoked") },
    WebApiAction("setFindListener") { wv ->
        controller.setFindListener(wv!!) { active, total, done -> onOutput("FindListener: $active/$total done=$done") }
        onOutput("FindListener attached")
    },
    WebApiAction("showFindDialog") { wv -> onOutput("showFindDialog -> ${controller.showFindDialog(wv!!, findQuery, true)}") },
    WebApiAction("canZoomIn") { wv -> onOutput("canZoomIn = ${controller.canZoomIn(wv!!)}") },
    WebApiAction("canZoomOut") { wv -> onOutput("canZoomOut = ${controller.canZoomOut(wv!!)}") },
    WebApiAction("zoomIn") { wv -> onOutput("zoomIn = ${controller.zoomIn(wv!!)}") },
    WebApiAction("zoomOut") { wv -> onOutput("zoomOut = ${controller.zoomOut(wv!!)}") },
    WebApiAction("zoomBy(1.25f)") { wv -> controller.zoomBy(wv!!, 1.25f); onOutput("zoomBy(1.25f) invoked") },
    WebApiAction("invokeZoomPicker") { wv -> controller.invokeZoomPicker(wv!!); onOutput("invokeZoomPicker() invoked") },
    WebApiAction("setInitialScale(100)") { wv -> controller.setInitialScale(wv!!, 100); onOutput("setInitialScale(100) invoked") },
    WebApiAction("getScale") { wv -> onOutput("scale = ${controller.getScale(wv!!)}") },
    WebApiAction("pageUp(false)") { wv -> onOutput("pageUp = ${controller.pageUp(wv!!, false)}") },
    WebApiAction("pageDown(false)") { wv -> onOutput("pageDown = ${controller.pageDown(wv!!, false)}") },
    WebApiAction("flingScroll(0, 300)") { wv -> controller.flingScroll(wv!!, 0, 300); onOutput("flingScroll(0, 300) invoked") },
    WebApiAction("computeScroll") { wv -> controller.computeScroll(wv!!); onOutput("computeScroll() invoked") },
    WebApiAction("getContentHeight") { wv -> onOutput("contentHeight = ${controller.getContentHeight(wv!!)}") },
    WebApiAction("setBackgroundColor") { wv -> controller.setBackgroundColor(wv!!, AndroidColor.WHITE); onOutput("setBackgroundColor(WHITE) invoked") },
    WebApiAction("setLayerType(HARDWARE)") { wv -> controller.setLayerType(wv!!, View.LAYER_TYPE_HARDWARE, null); onOutput("setLayerType(HARDWARE) invoked") },
    WebApiAction("setOverScrollMode") { wv -> controller.setOverScrollMode(wv!!, View.OVER_SCROLL_IF_CONTENT_SCROLLS); onOutput("setOverScrollMode(IF_CONTENT_SCROLLS) invoked") },
    WebApiAction("setScrollBarStyle") { wv -> controller.setScrollBarStyle(wv!!, View.SCROLLBARS_INSIDE_OVERLAY); onOutput("setScrollBarStyle(INSIDE_OVERLAY) invoked") },
    WebApiAction("overlayHorizontalScrollbar") { wv -> onOutput("overlayHorizontalScrollbar = ${controller.overlayHorizontalScrollbar(wv!!)}") },
    WebApiAction("overlayVerticalScrollbar") { wv -> onOutput("overlayVerticalScrollbar = ${controller.overlayVerticalScrollbar(wv!!)}") },
    WebApiAction("setHorizontalScrollbarOverlay") { wv -> controller.setHorizontalScrollbarOverlay(wv!!, true); onOutput("setHorizontalScrollbarOverlay(true) invoked") },
    WebApiAction("setVerticalScrollbarOverlay") { wv -> controller.setVerticalScrollbarOverlay(wv!!, true); onOutput("setVerticalScrollbarOverlay(true) invoked") },
)

/** Builds lifecycle, state-saving, and messaging [WebApiAction] entries. */
@Suppress("DEPRECATION")
private fun lifecycleActions(
    controller: WebViewExtendedController,
    savedBundle: Bundle?,
    onSaveBundle: (Bundle) -> Unit,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("onPause") { wv -> controller.onPause(wv!!); onOutput("onPause() invoked") },
    WebApiAction("onResume") { wv -> controller.onResume(wv!!); onOutput("onResume() invoked") },
    WebApiAction("pauseTimers") { wv -> controller.pauseTimers(wv!!); onOutput("pauseTimers() invoked") },
    WebApiAction("resumeTimers") { wv -> controller.resumeTimers(wv!!); onOutput("resumeTimers() invoked") },
    WebApiAction("clearCache(true)") { wv -> controller.clearCache(wv!!, true); onOutput("clearCache(true) invoked") },
    WebApiAction("freeMemory") { wv -> controller.freeMemory(wv!!); onOutput("freeMemory() invoked") },
    WebApiAction("saveState") { wv ->
        val bundle = Bundle()
        val list = controller.saveState(wv!!, bundle)
        onSaveBundle(bundle)
        onOutput("saveState -> ${list?.size ?: 0} history items saved")
    },
    WebApiAction("restoreState", extraEnabled = savedBundle != null) { wv ->
        val list = controller.restoreState(wv!!, savedBundle!!)
        onOutput("restoreState -> ${list?.size ?: 0} history items restored")
    },
    WebApiAction("enableSlowWholeDocumentDraw", requiresWebView = false) {
        controller.enableSlowWholeDocumentDraw()
        onOutput("enableSlowWholeDocumentDraw() invoked")
    },
    WebApiAction("createWebMessageChannel") { wv -> onOutput("createWebMessageChannel -> ${controller.createWebMessageChannel(wv!!)?.size ?: 0} ports") },
    WebApiAction("postWebMessage") { wv -> controller.postWebMessage(wv!!, WebMessage("Hello from postWebMessage"), Uri.parse("*")); onOutput("postWebMessage() invoked") },
    WebApiAction("postVisualStateCallback") { wv ->
        controller.postVisualStateCallback(
            wv!!,
            101L,
            object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) = onOutput("VisualStateCallback complete id=$requestId")
            },
        )
    },
    WebApiAction("setDownloadListener") { wv ->
        controller.setDownloadListener(wv!!, DownloadListener { url, _, _, mime, len -> onOutput("DownloadListener: $url ($mime, $len B)") })
        onOutput("DownloadListener attached")
    },
    WebApiAction("setPictureListener") { wv ->
        controller.setPictureListener(wv!!, WebView.PictureListener { _, pic -> onOutput("PictureListener: ${pic?.width ?: 0}x${pic?.height ?: 0}") })
        onOutput("PictureListener attached")
    },
    WebApiAction("requestFocusNodeHref") { wv -> controller.requestFocusNodeHref(wv!!, mainMsg { onOutput("focusNodeHref url=${it.data.getString("url")}") }) },
    WebApiAction("requestImageRef") { wv -> controller.requestImageRef(wv!!, mainMsg { onOutput("imageRef url=${it.data.getString("url")}") }) },
)

/** Builds SSL, HTTP auth, Safe Browsing, and renderer-process [WebApiAction] entries. */
private fun securityActions(
    controller: WebViewExtendedController,
    context: android.content.Context,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("getCertificate") { wv -> onOutput("certificate = ${controller.getCertificate(wv!!)?.issuedTo?.dName ?: "null"}") },
    WebApiAction("setCertificate(null)") { wv -> controller.setCertificate(wv!!, null); onOutput("setCertificate(null) invoked") },
    WebApiAction("clearSslPreferences") { wv -> controller.clearSslPreferences(wv!!); onOutput("clearSslPreferences() invoked") },
    WebApiAction("clearClientCertPreferences", requiresWebView = false) {
        controller.clearClientCertPreferences { onOutput("clearClientCertPreferences completed") }
    },
    WebApiAction("setHttpAuthUsernamePassword") { wv -> controller.setHttpAuthUsernamePassword(wv!!, "example.com", "realm", "user", "pass"); onOutput("setHttpAuthUsernamePassword(example.com) invoked") },
    WebApiAction("getHttpAuthUsernamePassword") { wv -> onOutput("httpAuth = ${controller.getHttpAuthUsernamePassword(wv!!, "example.com", "realm")?.joinToString(":") ?: "null"}") },
    WebApiAction("savePassword") { wv -> controller.savePassword(wv!!, "example.com", "user", "pass"); onOutput("savePassword(example.com) invoked") },
    WebApiAction("isPrivateBrowsingEnabled") { wv -> onOutput("isPrivateBrowsingEnabled = ${controller.isPrivateBrowsingEnabled(wv!!)}") },
    WebApiAction("startSafeBrowsing", requiresWebView = false) { controller.startSafeBrowsing(context) { onOutput("startSafeBrowsing -> $it") } },
    WebApiAction("setSafeBrowsingWhitelist", requiresWebView = false) { controller.setSafeBrowsingWhitelist(listOf("example.com")) { onOutput("setSafeBrowsingWhitelist -> $it") } },
    WebApiAction("getSafeBrowsingPrivacyPolicyUrl", requiresWebView = false) { onOutput("privacyPolicyUrl = ${controller.getSafeBrowsingPrivacyPolicyUrl()}") },
    WebApiAction("getCurrentWebViewPackage", requiresWebView = false) {
        val pkg = controller.getCurrentWebViewPackage()
        onOutput("WebView pkg = ${pkg?.packageName ?: "unknown"} (${pkg?.versionName ?: "?"})")
    },
    WebApiAction("getWebViewClassLoader", requiresWebView = false) { onOutput("classLoader = ${controller.getWebViewClassLoader()?.javaClass?.simpleName}") },
    WebApiAction("getWebViewLooper") { wv -> onOutput("looper = ${controller.getWebViewLooper(wv!!)?.thread?.name}") },
    WebApiAction("setDataDirectorySuffix", requiresWebView = false) {
        val res = controller.setDataDirectorySuffix("droidsample")
        onOutput("setDataDirectorySuffix -> ${if (res.isSuccess) "ok" else res.exceptionOrNull()?.message}")
    },
    WebApiAction("disableWebView", requiresWebView = false) {
        val res = controller.disableWebView()
        onOutput("disableWebView -> ${if (res.isSuccess) "ok" else res.exceptionOrNull()?.message}")
    },
    WebApiAction("setWebContentsDebuggingEnabled", requiresWebView = false) { controller.setWebContentsDebuggingEnabled(true); onOutput("setWebContentsDebuggingEnabled(true) invoked") },
    WebApiAction("getRendererRequestedPriority") { wv -> onOutput("rendererPriority = ${controller.getRendererRequestedPriority(wv!!)}") },
    WebApiAction("getRendererPriorityWaived") { wv -> onOutput("priorityWaived = ${controller.getRendererPriorityWaivedWhenNotVisible(wv!!)}") },
    WebApiAction("setRendererPriorityPolicy") { wv -> controller.setRendererPriorityPolicy(wv!!, WebView.RENDERER_PRIORITY_IMPORTANT, false); onOutput("setRendererPriorityPolicy(IMPORTANT, false) invoked") },
    WebApiAction("getWebViewRenderProcess") { wv -> onOutput("renderProcess = ${controller.getWebViewRenderProcess(wv!!)?.toString() ?: "null"}") },
    WebApiAction("getWebViewRenderProcessClient") { wv -> onOutput("renderProcessClient = ${controller.getWebViewRenderProcessClient(wv!!)?.javaClass?.simpleName ?: "null"}") },
    WebApiAction("setWebViewRenderProcessClient") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            controller.setWebViewRenderProcessClient(
                wv!!,
                object : WebViewRenderProcessClient() {
                    override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) = onOutput("RenderProcess unresponsive")
                    override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) = onOutput("RenderProcess responsive")
                },
            )
            onOutput("WebViewRenderProcessClient attached")
        } else {
            onOutput("setWebViewRenderProcessClient requires API 29+")
        }
    },
    WebApiAction("setNetworkAvailable(true)") { wv -> controller.setNetworkAvailable(wv!!, true); onOutput("setNetworkAvailable(true) invoked") },
    WebApiAction("findAddress", requiresWebView = false) { onOutput("findAddress -> ${controller.findAddress("1600 Amphitheatre Pkwy, Mountain View, CA 94043")}") },
    WebApiAction("getAccessibilityClassName") { wv -> onOutput("a11yClass = ${controller.getAccessibilityClassName(wv!!)}") },
    WebApiAction("getAccessibilityNodeProvider") { wv -> onOutput("a11yProvider = ${controller.getAccessibilityNodeProvider(wv!!)}") },
    WebApiAction("getTextClassifier") { wv -> onOutput("textClassifier = ${controller.getTextClassifier(wv!!)}") },
    WebApiAction("setTextClassifier(NO_OP)") { wv ->
        val classifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) TextClassifier.NO_OP else null
        controller.setTextClassifier(wv!!, classifier)
        onOutput("setTextClassifier(NO_OP) invoked")
    },
)

/** Builds key/motion event, focus, autofill, and translation [WebApiAction] entries. */
private fun eventsAutofillActions(
    controller: WebViewExtendedController,
    context: android.content.Context,
    lastDragEvent: DragEvent?,
    lastViewStructure: ViewStructure?,
    onCaptureDragEvent: (DragEvent) -> Unit,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("dispatchKeyEvent") { wv -> onOutput("dispatchKeyEvent = ${controller.dispatchKeyEvent(wv!!, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE))}") },
    WebApiAction("onKeyDown") { wv -> onOutput("onKeyDown = ${controller.onKeyDown(wv!!, KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE))}") },
    WebApiAction("onKeyUp") { wv -> onOutput("onKeyUp = ${controller.onKeyUp(wv!!, KeyEvent.KEYCODE_SPACE, KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE))}") },
    WebApiAction("onKeyMultiple") { wv -> onOutput("onKeyMultiple = ${controller.onKeyMultiple(wv!!, KeyEvent.KEYCODE_A, 1, KeyEvent(SystemClock.uptimeMillis(), "a", 0, 0))}") },
    WebApiAction("onTouchEvent") { wv -> withMotionEvent(MotionEvent.ACTION_DOWN) { onOutput("onTouchEvent = ${controller.onTouchEvent(wv!!, it)}") } },
    WebApiAction("onHoverEvent") { wv -> withMotionEvent(MotionEvent.ACTION_HOVER_MOVE) { onOutput("onHoverEvent = ${controller.onHoverEvent(wv!!, it)}") } },
    WebApiAction("onGenericMotionEvent") { wv -> withMotionEvent(MotionEvent.ACTION_SCROLL) { onOutput("onGenericMotionEvent = ${controller.onGenericMotionEvent(wv!!, it)}") } },
    WebApiAction("onTrackballEvent") { wv -> withMotionEvent(MotionEvent.ACTION_MOVE, 1f, 1f) { onOutput("onTrackballEvent = ${controller.onTrackballEvent(wv!!, it)}") } },
    WebApiAction("setMapTrackballToArrowKeys") { wv -> controller.setMapTrackballToArrowKeys(wv!!, true); onOutput("setMapTrackballToArrowKeys(true) invoked") },
    WebApiAction("onResolvePointerIcon") { wv -> withMotionEvent(MotionEvent.ACTION_HOVER_MOVE) { onOutput("pointerIcon = ${controller.onResolvePointerIcon(wv!!, it, 0)}") } },
    WebApiAction("onDragEvent") { wv ->
        wv!!.setOnDragListener { _, event -> onCaptureDragEvent(event); controller.onDragEvent(wv, event) }
        val ev = lastDragEvent
        onOutput(if (ev != null) "onDragEvent = ${controller.onDragEvent(wv, ev)}" else "DragListener attached; onDragEvent ready for DragEvent")
    },
    WebApiAction("performLongClick") { wv -> onOutput("performLongClick = ${controller.performLongClick(wv!!)}") },
    WebApiAction("onCheckIsTextEditor") { wv -> onOutput("onCheckIsTextEditor = ${controller.onCheckIsTextEditor(wv!!)}") },
    WebApiAction("onCreateInputConnection") { wv -> onOutput("inputConnection = ${controller.onCreateInputConnection(wv!!, EditorInfo())}") },
    WebApiAction("findFocus") { wv -> onOutput("findFocus = ${controller.findFocus(wv!!)?.javaClass?.simpleName}") },
    WebApiAction("requestFocus") { wv -> onOutput("requestFocus = ${controller.requestFocus(wv!!, View.FOCUS_DOWN, null)}") },
    WebApiAction("requestChildRectangleOnScreen") { wv -> onOutput("requestChildRectangleOnScreen = ${controller.requestChildRectangleOnScreen(wv!!, wv, Rect(0, 0, 100, 100), true)}") },
    WebApiAction("onGlobalFocusChanged") { wv -> controller.onGlobalFocusChanged(wv!!, null, wv); onOutput("onGlobalFocusChanged() invoked") },
    WebApiAction("onWindowFocusChanged") { wv -> controller.onWindowFocusChanged(wv!!, true); onOutput("onWindowFocusChanged(true) invoked") },
    WebApiAction("onChildViewAdded") { wv -> controller.onChildViewAdded(wv!!, wv, null); onOutput("onChildViewAdded() invoked") },
    WebApiAction("onChildViewRemoved") { wv -> controller.onChildViewRemoved(wv!!, wv, null); onOutput("onChildViewRemoved() invoked") },
    WebApiAction("onStartTemporaryDetach") { wv -> controller.onStartTemporaryDetach(wv!!); onOutput("onStartTemporaryDetach() invoked") },
    WebApiAction("onFinishTemporaryDetach") { wv -> controller.onFinishTemporaryDetach(wv!!); onOutput("onFinishTemporaryDetach() invoked") },
    WebApiAction("shouldDelayChildPressedState") { wv -> onOutput("shouldDelayChildPressedState = ${controller.shouldDelayChildPressedState(wv!!)}") },
    WebApiAction("onApplyWindowInsets") { wv ->
        val insets = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) WindowInsets.Builder().build() else wv!!.rootWindowInsets
        if (insets != null) {
            controller.onApplyWindowInsets(wv!!, insets)
            onOutput("onApplyWindowInsets() invoked")
        } else {
            onOutput("rootWindowInsets unavailable")
        }
    },
    WebApiAction("autofill") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val values = SparseArray<AutofillValue>().apply { put(1, AutofillValue.forText("demo")) }
            controller.autofill(wv!!, values)
            onOutput("autofill() invoked")
        } else {
            onOutput("autofill requires API 26+")
        }
    },
    WebApiAction("isVisibleToUserForAutofill") { wv -> onOutput("isVisibleToUserForAutofill = ${controller.isVisibleToUserForAutofill(wv!!, 0)}") },
    WebApiAction("onProvideVirtualStructure") { wv ->
        val s = lastViewStructure
        if (s != null) { controller.onProvideVirtualStructure(wv!!, s); onOutput("onProvideVirtualStructure() invoked") } else onOutput("onProvideVirtualStructure: awaits system ViewStructure")
    },
    WebApiAction("onProvideAutofillVirtualStructure") { wv ->
        val s = lastViewStructure
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && s != null) { controller.onProvideAutofillVirtualStructure(wv!!, s, 0); onOutput("onProvideAutofillVirtualStructure() invoked") } else onOutput("onProvideAutofillVirtualStructure: requires API 26+ & system ViewStructure")
    },
    WebApiAction("onProvideContentCaptureStructure") { wv ->
        val s = lastViewStructure
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && s != null) { controller.onProvideContentCaptureStructure(wv!!, s, 0); onOutput("onProvideContentCaptureStructure() invoked") } else onOutput("onProvideContentCaptureStructure: requires API 29+ & system ViewStructure")
    },
    WebApiAction("onCreateVirtualViewTranslationRequests") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            controller.onCreateVirtualViewTranslationRequests(wv!!, longArrayOf(1L), intArrayOf(TranslationSpec.DATA_FORMAT_TEXT), Consumer { onOutput("TranslationRequest: ${it.autofillId}") })
            onOutput("onCreateVirtualViewTranslationRequests() invoked")
        } else {
            onOutput("onCreateVirtualViewTranslationRequests requires API 31+")
        }
    },
    WebApiAction("onVirtualViewTranslationResponses") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) { controller.onVirtualViewTranslationResponses(wv!!, LongSparseArray()); onOutput("onVirtualViewTranslationResponses() invoked") } else onOutput("onVirtualViewTranslationResponses requires API 31+")
    },
    WebApiAction("dispatchCreateViewTranslationRequest") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val tm = context.getSystemService(TranslationManager::class.java)
            val cap = tm?.getOnDeviceTranslationCapabilities(TranslationSpec.DATA_FORMAT_TEXT, TranslationSpec.DATA_FORMAT_TEXT)?.firstOrNull()
            if (cap != null) {
                controller.dispatchCreateViewTranslationRequest(wv!!, mutableMapOf(), intArrayOf(TranslationSpec.DATA_FORMAT_TEXT), cap, mutableListOf())
                onOutput("dispatchCreateViewTranslationRequest() invoked")
            } else {
                onOutput("No on-device TranslationCapability available")
            }
        } else {
            onOutput("dispatchCreateViewTranslationRequest requires API 31+")
        }
    },
)

/** Creates a main-looper [Message] that routes callbacks into [onMessage]. */
private fun mainMsg(onMessage: (Message) -> Unit): Message =
    Message.obtain(Handler(Looper.getMainLooper()) { m -> onMessage(m); true })

/** Obtains a synthetic [MotionEvent], executes [block], and guarantees recycling. */
private inline fun withMotionEvent(action: Int, x: Float = 10f, y: Float = 10f, block: (MotionEvent) -> Unit) {
    val now = SystemClock.uptimeMillis()
    val ev = MotionEvent.obtain(now, now, action, x, y, 0)
    try {
        block(ev)
    } finally {
        ev.recycle()
    }
}

/** Builds the list of [WebApiAction] chips for cookies, [android.webkit.WebMessagePort], history, and render-process controls. */
private fun cookiesAndHistoryActions(
    controller: WebViewExtendedController,
    url: String,
    onSnapshot: (CookieSnapshot) -> Unit,
    onOutput: (String) -> Unit,
): List<WebApiAction> = listOf(
    WebApiAction("Inspect Cookies") { wv ->
        val snap = controller.inspectCookies(wv!!, url)
        onSnapshot(snap)
        onOutput("Cookies: accept=${snap.acceptCookie}, 3p=${snap.acceptThirdPartyCookies}, has=${snap.hasCookies}")
    },
    WebApiAction("Enable Cookies + 3P") { wv ->
        controller.setCookiePolicy(wv!!, acceptCookies = true, acceptThirdParty = true)
        onSnapshot(controller.inspectCookies(wv, url))
        onOutput("Enabled cookies & 3rd-party cookies")
    },
    WebApiAction("Set Sample Cookie") { wv ->
        controller.setCookieValue(url, "droidsample_session=ok; Path=/")
        onSnapshot(controller.inspectCookies(wv!!, url))
        onOutput("Set cookie on $url")
    },
    WebApiAction("Clear Session Cookies") { wv ->
        controller.clearSessionCookies { removed ->
            onOutput("removeSessionCookies -> $removed")
        }
        onSnapshot(controller.inspectCookies(wv!!, url))
    },
    WebApiAction("Clear All Cookies") { wv ->
        controller.clearAllCookies { removed ->
            onOutput("removeAllCookies -> $removed")
        }
        onSnapshot(controller.inspectCookies(wv!!, url))
    },
    WebApiAction("WebMessagePort Test") { wv ->
        controller.testWebMessagePortRoundTrip(wv!!, "ping_from_port0") { status ->
            onOutput(status)
        }
    },
    WebApiAction("Inspect BackForwardList") { wv ->
        val history = controller.inspectBackForwardHistory(wv!!)
        onOutput(history.joinToString("\n"))
    },
    WebApiAction("Terminate RenderProcess (29+)") { wv ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val res = controller.terminateRenderProcess(wv!!)
            onOutput("terminateRenderProcess -> ${res.getOrNull()}")
        } else {
            onOutput("terminateRenderProcess requires API 29+")
        }
    },
    WebApiAction("SafeBrowsingResponse Demo (27+)", requiresWebView = false) { _ ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            @Suppress("DEPRECATION")
            val demoResponse = object : SafeBrowsingResponse() {
                override fun showInterstitial(allowReporting: Boolean) {}
                override fun proceed(report: Boolean) {}
                override fun backToSafety(report: Boolean) {}
            }
            controller.handleSafeBrowsingAction(demoResponse, proceed = true)
            onOutput("SafeBrowsingResponse.proceed(false) invoked")
        } else {
            onOutput("SafeBrowsingResponse requires API 27+")
        }
    },
)
