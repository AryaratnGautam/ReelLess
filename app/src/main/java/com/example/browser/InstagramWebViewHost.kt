package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ScriptHandler
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import com.example.diagnostics.DiagnosticsRepository
import com.example.diagnostics.FilterInitStatus
import com.example.diagnostics.OriginStatus
import com.example.filtering.ReelsFilterScript
import com.example.filtering.ReelsRouteMatcher
import com.example.settings.FilterSettings
import java.net.URI
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

sealed interface BrowserError {
    data class NetworkOrPage(val message: String) : BrowserError
    data object Timeout : BrowserError
    data object WebViewInitFailed : BrowserError
    data object RendererCrashed : BrowserError
}

data class FileChooserRequest(
    val mimeTypes: Array<String>,
    val allowMultiple: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FileChooserRequest) return false
        return allowMultiple == other.allowMultiple && mimeTypes.contentEquals(other.mimeTypes)
    }

    override fun hashCode(): Int {
        return 31 * mimeTypes.contentHashCode() + allowMultiple.hashCode()
    }
}

data class WebViewSessionSnapshot(
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val currentAllowedHost: String? = null,
    val error: BrowserError? = null,
    val filterWarning: Boolean = false,
    val rendererUnresponsive: Boolean = false,
    val blockedNoticeToken: Long = 0L,
    val pendingExternalUrl: String? = null,
    val pendingFileChooser: FileChooserRequest? = null,
)

/**
 * Dedicated controller that creates and owns the Android WebView instance,
 * configures strict security safeguards, handles renderer crashes/unresponsiveness,
 * supports safe SAF file selection, and injects origin-scoped Reels filtering scripts.
 */
class InstagramWebViewHost(
    appContext: Context,
    private val diagnosticsRepository: DiagnosticsRepository,
) {
    private val applicationContext: Context = appContext.applicationContext
    private val contextWrapper = MutableContextWrapper(applicationContext)

    private var webView: WebView? = null
    private var scriptHandler: ScriptHandler? = null
    private var currentSettings: FilterSettings = FilterSettings()
    private var hasLoadedInitialUrl: Boolean = false
    private var isForegroundAttached: Boolean = false
    private var pendingRendererRecovery: Boolean = false
    private var rendererCrashCount: Int = 0
    private var lastKnownJsBlockedCount: Int = 0
    private var lastNativeRedirectMs: Long = 0L
    private var wasInDirectMessages: Boolean = false
    private var allowedSingleDmReelId: String? = null
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null

    private val _snapshot = MutableStateFlow(WebViewSessionSnapshot())
    val snapshot: StateFlow<WebViewSessionSnapshot> = _snapshot.asStateFlow()

    fun attachActivityContext(activityContext: Context): WebView? {
        contextWrapper.baseContext = activityContext
        isForegroundAttached = true

        if (pendingRendererRecovery) {
            pendingRendererRecovery = false
            recoverFromRendererCrash()
        }

        val instance = ensureWebViewCreated() ?: return null
        val parent = instance.parent as? ViewGroup
        if (parent != null) {
            parent.removeView(instance)
        }
        if (!hasLoadedInitialUrl) {
            hasLoadedInitialUrl = true
            instance.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
        }
        return instance
    }

    fun detachActivityContext(view: WebView) {
        isForegroundAttached = false
        val parent = view.parent as? ViewGroup
        parent?.removeView(view)
        contextWrapper.baseContext = applicationContext
    }

    fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    fun updateSettings(newSettings: FilterSettings) {
        val changed = newSettings != currentSettings
        currentSettings = newSettings
        if (!changed) return

        val view = webView ?: return
        registerDocumentStartFilterIfSupported(view, newSettings)

        val currentUrl = view.url
        if (InstagramNavigationPolicy.isAllowedInstagramOrigin(currentUrl)) {
            view.evaluateJavascript(
                ReelsFilterScript.buildUpdateConfigScript(newSettings),
            ) {
                refreshDiagnosticsFromPage(view)
            }
        }
    }

    fun goBackInWebView(): Boolean {
        val view = webView ?: return false
        return if (view.canGoBack()) {
            view.goBack()
            true
        } else {
            false
        }
    }

    fun reloadInstagramHome() {
        _snapshot.update {
            it.copy(error = null, rendererUnresponsive = false)
        }
        if (webView == null) {
            rendererCrashCount = 0
            val created = ensureWebViewCreated()
            if (created != null) {
                hasLoadedInitialUrl = true
                created.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
            }
            return
        }
        hasLoadedInitialUrl = true
        webView?.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
    }

    fun retryLoad() {
        _snapshot.update { it.copy(error = null, rendererUnresponsive = false) }
        val view = webView
        if (view == null) {
            rendererCrashCount = 0
            val created = ensureWebViewCreated() ?: return
            hasLoadedInitialUrl = true
            created.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
            return
        }
        if (view.url.isNullOrBlank()) {
            hasLoadedInitialUrl = true
            view.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
        } else {
            view.reload()
        }
    }

    fun markLoadTimedOut() {
        _snapshot.update {
            it.copy(
                isLoading = false,
                error = BrowserError.Timeout,
            )
        }
    }

    fun clearPendingExternalUrl() {
        _snapshot.update { it.copy(pendingExternalUrl = null) }
    }

    fun deliverFileChooserResult(uris: Array<Uri>?) {
        val callback = pendingFileCallback
        pendingFileCallback = null
        _snapshot.update { it.copy(pendingFileChooser = null) }
        callback?.onReceiveValue(uris)
    }

    /**
     * Clears cached web resources and form data while preserving login session cookies.
     */
    fun clearCacheOnly() {
        webView?.apply {
            clearCache(true)
            clearFormData()
        }
    }

    /**
     * Clears cookies, web storage, cache, and history, signing the user out of Instagram.
     */
    fun clearWebsiteCookiesAndSession() {
        cancelPendingFileChooser()
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
        WebStorage.getInstance().deleteAllData()

        webView?.apply {
            stopLoading()
            clearCache(true)
            clearHistory()
            clearFormData()
        }
        hasLoadedInitialUrl = false
        lastKnownJsBlockedCount = 0
        diagnosticsRepository.resetSession()
        _snapshot.value = WebViewSessionSnapshot()
    }

    fun destroy() {
        cancelPendingFileChooser()
        flushCookies()
        scriptHandler?.remove()
        scriptHandler = null
        webView?.let { view ->
            val parent = view.parent as? ViewGroup
            parent?.removeView(view)
            view.stopLoading()
            view.destroy()
        }
        webView = null
        hasLoadedInitialUrl = false
    }

    private fun cancelPendingFileChooser() {
        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = null
        _snapshot.update { it.copy(pendingFileChooser = null) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewCreated(): WebView? {
        webView?.let { return it }

        return runCatching {
            val documentStartSupported =
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            val safeBrowsingSupported =
                WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)

            diagnosticsRepository.recordWebViewCapabilities(
                documentStartSupported = documentStartSupported,
                safeBrowsingSupported = safeBrowsingSupported,
                engineVersion = ReelsFilterScript.FILTER_ENGINE_VERSION,
            )

            val isNightMode =
                (contextWrapper.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES

            val created = WebView(contextWrapper).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                isFocusable = true
                isFocusableInTouchMode = true
                scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
                setBackgroundColor(if (isNightMode) Color.BLACK else Color.WHITE)
                setOnLongClickListener { view ->
                    val hitType = (view as? WebView)?.hitTestResult?.type
                    hitType != WebView.HitTestResult.EDIT_TEXT_TYPE
                }

                settings.apply {
                    // JavaScript, DOM storage, and HTTP cache for fast native-like Instagram loading.
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT

                    // Use a standard mobile Chrome User-Agent without the '; wv)' embedded WebView
                    // marker so Instagram/Meta web login and SSO do not break or trigger app walls.
                    val defaultUa = userAgentString ?: ""
                    if (defaultUa.isNotBlank()) {
                        userAgentString = defaultUa
                            .replace("; wv)", ")")
                            .replace("Version/4.0 ", "")
                    }

                    // Strict security controls: block mixed content and file/content URIs.
                    // Route window.open / target="_blank" through this WebView's shouldOverrideUrlLoading
                    // so Instagram/Meta auth popups work without blank child windows.
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    javaScriptCanOpenWindowsAutomatically = true
                    setSupportMultipleWindows(false)
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }

                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                    WebSettingsCompat.setSafeBrowsingEnabled(settings, true)
                }

                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
                    WebViewCompat.setWebViewRenderProcessClient(
                        this,
                        object : WebViewRenderProcessClient() {
                            override fun onRenderProcessUnresponsive(
                                view: WebView,
                                renderer: WebViewRenderProcess?,
                            ) {
                                _snapshot.update { it.copy(rendererUnresponsive = true) }
                            }

                            override fun onRenderProcessResponsive(
                                view: WebView,
                                renderer: WebViewRenderProcess?,
                            ) {
                                _snapshot.update { it.copy(rendererUnresponsive = false) }
                            }
                        },
                    )
                }

                // Support Instagram + Meta cross-subdomain/auth cookies required during web login & 2FA.
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)

                // No addJavascriptInterface(): untrusted web content cannot invoke native code.

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        _snapshot.update {
                            it.copy(
                                progress = newProgress.coerceIn(0, 100),
                                isLoading = newProgress < 100,
                                canGoBack = view?.canGoBack() ?: false,
                            )
                        }
                    }

                    override fun onShowFileChooser(
                        webView: WebView?,
                        filePathCallback: ValueCallback<Array<Uri>>?,
                        fileChooserParams: FileChooserParams?,
                    ): Boolean {
                        if (filePathCallback == null) return false
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = filePathCallback

                        val acceptTypes = fileChooserParams?.acceptTypes
                            ?.filter { it.isNotBlank() }
                            ?.toTypedArray()
                            ?.takeIf { it.isNotEmpty() }
                            ?: arrayOf("image/*", "video/*")
                        val allowMultiple =
                            fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE

                        _snapshot.update {
                            it.copy(
                                pendingFileChooser = FileChooserRequest(
                                    mimeTypes = acceptTypes,
                                    allowMultiple = allowMultiple,
                                )
                            )
                        }
                        return true
                    }
                }

                webViewClient = createSecureWebViewClient(documentStartSupported)
            }

            // Register origin-scoped document-start script BEFORE loadUrl().
            registerDocumentStartFilterIfSupported(created, currentSettings)

            webView = created
            created
        }.getOrElse {
            _snapshot.update {
                it.copy(isLoading = false, error = BrowserError.WebViewInitFailed)
            }
            null
        }
    }

    private fun registerDocumentStartFilterIfSupported(
        view: WebView,
        settings: FilterSettings,
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            return
        }
        scriptHandler?.remove()
        scriptHandler = WebViewCompat.addDocumentStartJavaScript(
            view,
            ReelsFilterScript.buildDocumentStartScript(settings),
            InstagramNavigationPolicy.ALLOWED_ORIGIN_RULES,
        )
    }

    private fun createSecureWebViewClient(documentStartSupported: Boolean): WebViewClient {
        return object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val targetUrl = request?.url?.toString()
                val isMainFrame = request?.isForMainFrame ?: true
                if (!isMainFrame) {
                    return false
                }

                val currentPath = extractPathSafely(view?.url)
                val fromDirect = wasInDirectMessages || ReelsRouteMatcher.isDirectMessagePath(currentPath)

                return when (
                    val decision = InstagramNavigationPolicy.evaluateTopLevelNavigation(
                        url = targetUrl,
                        blockDirectReelsRoutes = currentSettings.effectiveBlockRoutes,
                        hasUserGesture = request?.hasGesture() == true,
                        fromDirectContext = fromDirect,
                        allowedSingleReelId = allowedSingleDmReelId,
                    )
                ) {
                    is NavigationDecision.AllowInWebView -> {
                        val targetPath = extractPathSafely(targetUrl)
                        if (ReelsRouteMatcher.isDirectMessagePath(targetPath)) {
                            wasInDirectMessages = true
                            allowedSingleDmReelId = null
                        } else if (!ReelsRouteMatcher.isReelsOnlyPath(targetPath)) {
                            wasInDirectMessages = false
                            allowedSingleDmReelId = null
                        }
                        false
                    }
                    is NavigationDecision.AllowSingleDmReel -> {
                        wasInDirectMessages = false
                        allowedSingleDmReelId = decision.reelId
                        false
                    }
                    is NavigationDecision.LoadSafeFallback -> {
                        view?.post { view.loadUrl(decision.url) }
                        true
                    }
                    is NavigationDecision.RedirectReelToHome -> {
                        wasInDirectMessages = false
                        allowedSingleDmReelId = null
                        onReelRouteRedirected(view, decision.redirectUrl)
                        true
                    }
                    is NavigationDecision.OpenInExternalBrowser -> {
                        _snapshot.update { it.copy(pendingExternalUrl = decision.url) }
                        true
                    }
                    is NavigationDecision.RejectUnsafeUrl -> {
                        diagnosticsRepository.recordOriginStatus(OriginStatus.BlockedOrExternal)
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                val allowedHost = InstagramNavigationPolicy.extractAllowedHost(url)
                val authHost = InstagramNavigationPolicy.extractAuthHost(url)
                diagnosticsRepository.recordOriginStatus(
                    when {
                        allowedHost != null -> OriginStatus.AllowedInstagram(allowedHost)
                        authHost != null -> OriginStatus.AllowedInstagram(authHost)
                        else -> OriginStatus.BlockedOrExternal
                    }
                )
                _snapshot.update {
                    it.copy(
                        isLoading = true,
                        error = null,
                        filterWarning = false,
                        rendererUnresponsive = false,
                        currentAllowedHost = allowedHost ?: authHost,
                        canGoBack = view?.canGoBack() ?: false,
                    )
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                val targetView = view ?: return
                val allowedHost = InstagramNavigationPolicy.extractAllowedHost(url)
                val authHost = InstagramNavigationPolicy.extractAuthHost(url)
                if (allowedHost != null) {
                    diagnosticsRepository.recordOriginStatus(OriginStatus.AllowedInstagram(allowedHost))
                } else if (authHost != null) {
                    diagnosticsRepository.recordOriginStatus(OriginStatus.AllowedInstagram(authHost))
                }
                _snapshot.update {
                    it.copy(
                        currentAllowedHost = allowedHost ?: authHost,
                        canGoBack = targetView.canGoBack(),
                    )
                }

                val decision = InstagramNavigationPolicy.evaluateTopLevelNavigation(
                    url = url,
                    blockDirectReelsRoutes = currentSettings.effectiveBlockRoutes,
                    hasUserGesture = true,
                    fromDirectContext = wasInDirectMessages,
                    allowedSingleReelId = allowedSingleDmReelId,
                )
                when (decision) {
                    is NavigationDecision.RedirectReelToHome -> {
                        wasInDirectMessages = false
                        allowedSingleDmReelId = null
                        onReelRouteRedirected(targetView, decision.redirectUrl)
                    }
                    is NavigationDecision.AllowSingleDmReel -> {
                        wasInDirectMessages = false
                        allowedSingleDmReelId = decision.reelId
                        targetView.evaluateJavascript(
                            ReelsFilterScript.buildUpdateConfigScript(currentSettings),
                            null,
                        )
                    }
                    else -> {
                        val path = extractPathSafely(url)
                        if (ReelsRouteMatcher.isDirectMessagePath(path)) {
                            wasInDirectMessages = true
                            allowedSingleDmReelId = null
                        } else if (!ReelsRouteMatcher.isReelsOnlyPath(path)) {
                            wasInDirectMessages = false
                            allowedSingleDmReelId = null
                        }
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val targetView = view ?: return
                flushCookies()

                val allowedHost = InstagramNavigationPolicy.extractAllowedHost(url)
                val authHost = InstagramNavigationPolicy.extractAuthHost(url)
                _snapshot.update {
                    it.copy(
                        isLoading = false,
                        progress = 100,
                        filterWarning = false,
                        currentAllowedHost = allowedHost ?: authHost,
                        canGoBack = targetView.canGoBack(),
                    )
                }

                if (allowedHost == null) {
                    if (authHost != null) {
                        diagnosticsRepository.recordOriginStatus(OriginStatus.AllowedInstagram(authHost))
                    } else {
                        diagnosticsRepository.recordOriginStatus(OriginStatus.BlockedOrExternal)
                    }
                    return
                }

                diagnosticsRepository.recordOriginStatus(OriginStatus.AllowedInstagram(allowedHost))

                if (!documentStartSupported) {
                    targetView.evaluateJavascript(
                        ReelsFilterScript.buildDocumentStartScript(currentSettings),
                    ) {
                        refreshDiagnosticsFromPage(targetView, usedFallback = true)
                    }
                } else {
                    diagnosticsRepository.recordFilterInitStatus(FilterInitStatus.DocumentStartActive)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                        ?: "Network connection error"
                    _snapshot.update {
                        it.copy(
                            isLoading = false,
                            error = BrowserError.NetworkOrPage(desc),
                        )
                    }
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?,
            ) {
                // Never ignore TLS/certificate errors. Always cancel and surface an error state.
                handler?.cancel()
                _snapshot.update {
                    it.copy(
                        isLoading = false,
                        error = BrowserError.NetworkOrPage(
                            "Secure TLS connection could not be verified."
                        ),
                    )
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                cancelPendingFileChooser()
                scriptHandler?.remove()
                scriptHandler = null

                view?.let { deadView ->
                    (deadView.parent as? ViewGroup)?.removeView(deadView)
                    runCatching { deadView.destroy() }
                }
                webView = null
                hasLoadedInitialUrl = false

                if (isForegroundAttached) {
                    recoverFromRendererCrash()
                } else {
                    pendingRendererRecovery = true
                }
                return true
            }
        }
    }

    private fun recoverFromRendererCrash() {
        if (rendererCrashCount < MAX_RENDERER_CRASHES) {
            rendererCrashCount++
            val fresh = ensureWebViewCreated()
            if (fresh != null) {
                hasLoadedInitialUrl = true
                fresh.loadUrl(InstagramNavigationPolicy.INSTAGRAM_HOME_URL)
            }
        } else {
            _snapshot.update {
                it.copy(
                    isLoading = false,
                    rendererUnresponsive = false,
                    error = BrowserError.RendererCrashed,
                )
            }
        }
    }

    private fun onReelRouteRedirected(view: WebView?, redirectUrl: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNativeRedirectMs < REDIRECT_COOLDOWN_MS) {
            return
        }
        lastNativeRedirectMs = now
        diagnosticsRepository.incrementRedirectedRoutes()
        if (currentSettings.showBlockedNotice) {
            _snapshot.update { it.copy(blockedNoticeToken = System.nanoTime()) }
        }
        view?.post {
            view.loadUrl(redirectUrl)
        }
    }

    private fun refreshDiagnosticsFromPage(
        view: WebView,
        usedFallback: Boolean = !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT),
    ) {
        view.evaluateJavascript(ReelsFilterScript.READ_STATE_JS) { rawResult ->
            val parsed = parseReadStateResult(rawResult)
            if (parsed == null) {
                diagnosticsRepository.recordFilterInitStatus(
                    FilterInitStatus.Failed("Filter status unavailable")
                )
                _snapshot.update { it.copy(filterWarning = true) }
                return@evaluateJavascript
            }

            val initialized = parsed.optBoolean("initialized", false)
            val hiddenCount = parsed.optInt("hiddenCount", 0)
            val blockedRoutes = parsed.optInt("blockedRoutes", 0)
            val lastError = parsed.optString("lastError", "")

            if (lastError.isNotBlank() || !initialized) {
                diagnosticsRepository.recordFilterInitStatus(
                    FilterInitStatus.Failed(lastError.ifBlank { "Filter did not initialize" })
                )
                _snapshot.update { it.copy(filterWarning = true) }
            } else {
                diagnosticsRepository.recordFilterInitStatus(
                    if (usedFallback) {
                        FilterInitStatus.FallbackEvaluateActive
                    } else {
                        FilterInitStatus.DocumentStartActive
                    }
                )
                diagnosticsRepository.updateSessionHiddenCount(hiddenCount)
                if (blockedRoutes > lastKnownJsBlockedCount) {
                    val delta = blockedRoutes - lastKnownJsBlockedCount
                    repeat(delta) { diagnosticsRepository.incrementRedirectedRoutes() }
                    lastKnownJsBlockedCount = blockedRoutes
                    if (currentSettings.showBlockedNotice) {
                        _snapshot.update { it.copy(blockedNoticeToken = System.nanoTime()) }
                    }
                }
                _snapshot.update { it.copy(filterWarning = false) }
            }
        }
    }

    private fun parseReadStateResult(rawResult: String?): JSONObject? {
        if (rawResult.isNullOrBlank() || rawResult == "null") return null
        return try {
            val unwrapped = if (rawResult.startsWith("\"") && rawResult.endsWith("\"")) {
                JSONObject("{\"v\":$rawResult}").getString("v")
            } else {
                rawResult
            }
            JSONObject(unwrapped)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractPathSafely(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { URI(url.trim()).path }.getOrNull()
    }

    private companion object {
        const val MAX_RENDERER_CRASHES = 3
        const val REDIRECT_COOLDOWN_MS = 800L
    }
}
