package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.web.VideoSource
import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewParent
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import androidx.webkit.UserAgentMetadata
import android.webkit.WebView
import androidx.appcompat.app.AppCompatDelegate
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.lighterColor
import ch.opumlabs.opumbrowser.main.FileNames.deleteRecursive
import ch.opumlabs.opumbrowser.main.CancelNotificationsTask
import ch.opumlabs.opumbrowser.main.ClearHistoryNotiTask
import ch.opumlabs.opumbrowser.main.MainUtil.DestroyTask
import ch.opumlabs.opumbrowser.main.MainUtil.FlushCookiesCallback
import ch.opumlabs.opumbrowser.main.MainUtil.RestartActivityTask
import ch.opumlabs.opumbrowser.main.ShowSecretNotiTask
import ch.opumlabs.opumbrowser.main.MainUtil.quietWebClient
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectWindowOpenJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import java.io.File
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.plus
import kotlin.times
import kotlin.toString
import ch.opumlabs.opumbrowser.web.setDetached

object WebData {
    @JvmStatic
    fun clearBrowsingData(handler: Handler?, runnable: Runnable) {
        var canDelete: Boolean
        try {
            canDelete = WebViewFeature.isFeatureSupported("DELETE_BROWSING_DATA")
        } catch (_: Exception) {
            canDelete = false
        }
        if (!canDelete) {
            if (handler != null) {
                handler.post(runnable)
                return
            }
            return
        }
        try {
            // the space in use only (its WebView profile); the callback runs on [handler] like the fallbacks below
            // (it made a new thread pool per call before, never shut down)
            val webStorage = ch.opumlabs.opumbrowser.web.WebProfiles.webStorage()
            if (webStorage != null && WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                WebStorageCompat.deleteBrowsingData(
                    webStorage,
                    { work -> if (handler != null) handler.post(work) else work.run() },
                    runnable
                )
            } else {
                handler?.post(runnable)
            }

        } catch (_: Exception) {
            handler?.post(runnable)
        } catch (_: NoSuchMethodError) {
            handler?.post(runnable)
        }
    }

    @JvmStatic
    fun onPageRenderGone(webView: WebView?, renderProcessGoneDetail: RenderProcessGoneDetail?) {
        if (webView == null) {
            return
        }
        try {
            val parent: ViewParent? = if ((webView is WebNestView)) webView.parent else null
            if ((webView is WebNestView) && parent != null && (parent is WebNestFrame)) {
                val webNestFrame = parent
                val page = webView
                var didCrash = false
                if (renderProcessGoneDetail != null) {
                    try {
                        didCrash = renderProcessGoneDetail.didCrash()
                    } catch (e: Exception) {
                        AppLog.skipped("WebData.onPageRenderGone", e)
                    }
                }
                // ended to free memory (not a crash): every tab recovers in place instead of an app restart
                if (!didCrash && ch.opumlabs.opumbrowser.web.RendererRecovery.onRendererGone()) return
                webNestFrame.onPageDestroyed(page, !didCrash)
                return
            }
        } catch (e: Exception) {
            AppLog.skipped("WebData.onPageRenderGone", e)
        }
        onRenderGone(webView, renderProcessGoneDetail)
    }

    @JvmStatic
    fun onRenderGone(webView: WebView?, renderProcessGoneDetail: RenderProcessGoneDetail?) {
        if (webView != null) {
            val context = webView.context
            var didCrash = false
            destroyWebView(webView, false)
            if (renderProcessGoneDetail != null) {
                try {
                    didCrash = renderProcessGoneDetail.didCrash()
                } catch (e: Exception) {
                    AppLog.skipped("WebData.onRenderGone", e)
                }
            }
            if (didCrash || context == null) {
                return
            }
            // a helper web view (page loaders, dialogs) lost the shared renderer: the tabs recover in place
            if (ch.opumlabs.opumbrowser.web.RendererRecovery.onRendererGone()) return
            Background.run(context, RestartActivityTask(context))
        }
    }

    @JvmStatic
    fun detachWebView(webView: WebView?) {
        if (webView != null) {
            try {
                if (webView is WebNestView) {
                    webView.setDetached(true)
                }
            } catch (e: Exception) {
                AppLog.skipped("WebData.detachWebView", e)
            }
            detachFromParent(webView)
            try {
                webView.setWebViewClient(quietWebClient)
                webView.webChromeClient = null
                webView.setDownloadListener(null)
            } catch (e: Exception) {
                AppLog.skipped("WebData.detachWebView", e)
            }
        }
    }

    @JvmStatic
    fun chromeVersion(context: Context?): String {
        var version: String? = MainApp.chromeVersionCache
        if (version.isNullOrEmpty()) {
            initUserAgent(context)
            val defaultUserAgent: String? = MainApp.defaultUserAgent
            version = null
            val length = if (defaultUserAgent != null) defaultUserAgent.length else 0
            val chromeStart = if (defaultUserAgent != null && length != 0) defaultUserAgent.indexOf("Chrome/") else 0
            val index = if (defaultUserAgent != null && length != 0 && chromeStart >= 0) (chromeStart + 7) else 0
            val versionEnd = if (defaultUserAgent != null && length != 0 && chromeStart >= 0 && index < length) defaultUserAgent.indexOf(' ', index) else 0
            if (defaultUserAgent != null && length != 0 && chromeStart >= 0 && index < length && versionEnd > index && versionEnd <= length) {
                version = defaultUserAgent.substring(index, versionEnd)
            }
            if (version.isNullOrEmpty()) {
                return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            }
            MainApp.chromeVersionCache = version
        }
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }

    @JvmStatic
    fun destroyWebView(webView: WebView?, clearCache: Boolean) {
        if (webView == null) {
            return
        }
        detachWebView(webView)
        val mainWebDestroy: MainWebDestroy? = MainApp.webDestroy(webView.context)
        if (mainWebDestroy != null) {
            mainWebDestroy.add(webView)
        } else if (clearCache) {
            Handler(Looper.getMainLooper()).post(DestroyTask(webView))
        } else {
            try {
                webView.destroy()
            } catch (_: Exception) {
            }
        }
    }

    @JvmStatic
    fun userAgentPref(): String {
        val agent = ZtwoSettings.appAgent.value
        return (if (!agent.isNullOrEmpty()) agent else ChromeAgent.FALLBACK)
    }

    @JvmStatic
    fun transLangFromCookie(cookie: String?): String? {
        var length = if (cookie == null) 0 else cookie.length
        val transStart = if (cookie == null || length == 0) 0 else cookie.indexOf("googtrans")
        val langStart = if (cookie == null || length == 0 || transStart == -1) 0 else (transStart + 10)
        if (cookie == null || length == 0 || transStart == -1 || langStart >= length) {
            return null
        }
        val valueEnd = cookie.indexOf(';', langStart)
        if (valueEnd != -1) {
            length = valueEnd
        } else if (cookie.endsWith("\"")) {
            length--
        }
        val lastSlash = cookie.lastIndexOf('/', length)
        val codeStart = if (lastSlash == -1) 0 else (lastSlash + 1)
        if (lastSlash == -1 || codeStart >= length) {
            return null
        }
        val transCode = AlbumSettings.transCode.value
        if (!transCode.isNullOrEmpty() && transCode.length == length - codeStart && cookie.startsWith(
                transCode,
                codeStart
            )
        ) {
            return null
        }
        return cookie.substring(codeStart, length)
    }

    @JvmStatic
    fun reloadWithDesktopMode(webNestView: WebNestView?, exitedVideoType: VideoSource, videoWasImage: Boolean) {
        if (webNestView != null) {
            if (!videoWasImage) {
                PageScripts.injectWindowOpenJs(webNestView, exitedVideoType, webNestView.url, false)
            } else if (lacksAlgorithmicDark() && AppState.darkWeb) {
                val url = webNestView.url
                WebData.applyDesktopMode(webNestView, url, UrlUtil.hostOf(url, true), true)
            }
        }
    }

    @JvmStatic
    fun destroyWebViewNow(webView: WebView?) {
        if (webView == null) {
            return
        }
        destroyWebView(webView, true)
    }

    @JvmStatic
    fun clearCookies(context: Context?) {
        try {
            val cookieManager: CookieManager? = MainApp.cookieManager(context)
            cookieManager?.removeAllCookies(FlushCookiesCallback(context))
        } catch (e: Exception) {
            AppLog.skipped("WebData.clearCookies", e)
        } catch (_: NoSuchMethodError) {
        }
    }

    @JvmStatic
    fun setUserAgent(webSettings: WebSettings?, agent: String?) {
        if (webSettings == null) {
            return
        }
        try {
            webSettings.userAgentString = agent
        } catch (e: Exception) {
            AppLog.skipped("WebData.setUserAgent", e)
        }
        hideWebViewMarks(webSettings)
    }

    /** Chrome's agent ([ChromeAgent]) for a page the app loads by itself (reader, read later, page watch …). */
    @JvmStatic
    fun useChromeAgent(webView: WebView?) {
        val settings = try { webView?.settings } catch (_: Exception) { null } ?: return
        setUserAgent(settings, defaultUserAgent(webView?.context))
    }

    /**
     * Takes "Android WebView" out of the brands in the Sec-CH-UA client hints, as Chrome doesn't send it (Chromium and
     * its version stay). The X-Requested-With header with the app's package name can't be removed: its switch is
     * deprecated and WebView 158 (2026-12) no longer offers it.
     */
    private fun hideWebViewMarks(settings: WebSettings) {
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                val metadata = WebSettingsCompat.getUserAgentMetadata(settings)
                val brands = metadata.brandVersionList
                val kept = brands.filterNot { it.brand == WEBVIEW_BRAND }
                if (kept.size != brands.size) {
                    WebSettingsCompat.setUserAgentMetadata(
                        settings,
                        UserAgentMetadata.Builder(metadata).setBrandVersionList(kept).build(),
                    )
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebData.hideWebViewMarks", e)
        }
    }

    private const val WEBVIEW_BRAND = "Android WebView"

    @JvmStatic
    fun clearHandler(handler: Handler?) {
        handler?.removeCallbacksAndMessages(null)
    }

    @JvmStatic
    fun applyZoomSettings(webView: WebView?, landscape: Boolean) {
        if (webView == null) {
            return
        }
        val settings = webView.settings
        settings.textZoom = 100
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.domStorageEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = !landscape
        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.allowFileAccess = true
        settings.loadsImagesAutomatically = landscape
        @android.annotation.SuppressLint("SetJavaScriptEnabled") // a browser: pages need their scripts
        settings.javaScriptEnabled = true
        val context = webView.context
        MainApp.applyCookieSetting(context)
        MainApp.setThirdPartyCookies(context, webView, MainApp.cookiesAllowed(true))
        webView.overScrollMode = 2
    }

    @JvmStatic
    fun setAlgorithmicDark(webSettings: WebSettings?, darkWeb: Boolean) {
        if (webSettings == null || lacksAlgorithmicDark()) {
            return
        }
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(webSettings, darkWeb)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebData.setAlgorithmicDark", e)
        }
    }

    @JvmStatic
    fun freeMemory(context: Context?): Long {
        try {
            val activityManager = (context ?: return 0L).getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)
            return memoryInfo.availMem
        } catch (_: Exception) {
            return 0L
        }
    }

    @JvmStatic
    fun clearHistoryData(context: Context?) {
        if (context == null) {
            return
        }
        Background.run(context, ClearHistoryNotiTask(context))
    }

    @JvmStatic
    fun clearAppData(context: Context?) {
        if (context == null) {
            return
        }
        Background.run(context, CancelNotificationsTask(context))
    }

    @JvmStatic
    fun lockAppData(context: Context?) {
        if (!SecretSettings.secretNoti.value || context == null) {
            return
        }
        Background.run(context, ShowSecretNotiTask(context))
    }

    @JvmStatic
    fun initUserAgent(context: Context?) {
        if (MainApp.defaultUserAgent.isNullOrEmpty() || ZtwoSettings.appAgent.value.isNullOrEmpty()) {
            var userAgent: String? = MainApp.defaultUserAgent
            if (userAgent.isNullOrEmpty()) {
                userAgent = null
                if (context != null) {
                    try {
                        userAgent = WebSettings.getDefaultUserAgent(context)
                    } catch (e: Exception) {
                        AppLog.skipped("WebData.initUserAgent", e)
                    } catch (_: UnsatisfiedLinkError) {
                    }
                }
                if (userAgent.isNullOrEmpty()) {
                    return
                } else {
                    MainApp.defaultUserAgent = userAgent
                }
            }
            val agent = ChromeAgent.from(userAgent)
            if (agent == ZtwoSettings.appAgent.value) {
                return
            }
            ZtwoSettings.edit(context) { set(ZtwoSettings.appAgent, agent) }
        }
    }

    @JvmStatic
    fun applyNightMode() {
        AppCompatDelegate.setDefaultNightMode(
            when {
                BrowserSettings.themeSys.value -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                BrowserSettings.themeWeb.value == 1 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_NO
            }
        )
    }

    @JvmStatic
    fun needsDesktopMode(url: String?, host: String?): Boolean {
        if (host.isNullOrEmpty()) {
            return false
        }
        if (url == null) {
            return false
        }
        return needsTextZoom(url) || url.startsWith("https://www.amazon.") || host.endsWith("fandom.com") || host.endsWith(
            "www.elektra.com.mx"
        )
    }

    @JvmStatic
    fun applyDesktopMode(webView: WebView?, url: String?, resumeHost: String?, darkWeb: Boolean) {
        if (webView != null) {
            if (lacksAlgorithmicDark()) {
                if (START_URL == url) {
                    return
                }
            } else if (resumeHost.isNullOrEmpty() || !needsDesktopMode(url, resumeHost)) {
                return
            }
            val darkStyle = SiteDarkStyles.forPage(url, resumeHost, darkWeb, true)
            if (darkStyle.isNullOrEmpty()) {
                return
            }
            evalJs(webView, darkStyle, false)
        }
    }

    @JvmStatic
    fun flushCookies(context: Context?, sync: Boolean) {
        val mainApp: MainApp? = MainApp.from(context)
        if (mainApp == null || mainApp.cookieFlushPending) {
            return
        }
        mainApp.cookieFlushPending = true
        if (sync) {
            mainApp.execute(Runnable { mainApp.flush() })
            return
        }
        try {
            val cookieManager: CookieManager? =
                MainApp.cookieManager(mainApp.applicationContext)
            cookieManager?.flush()
        } catch (e: Exception) {
            AppLog.skipped("WebData.flushCookies", e)
        } catch (_: NoSuchMethodError) {
        }
        mainApp.cookieFlushPending = false
    }

    /**
     * True when the system WebView cannot darken pages itself (no ALGORITHMIC_DARKENING), so the app's own CSS
     * darkening is used. The answer is cached in [AppState.webViewHint]: 0 = not checked yet, 1 = lacking, 2 = supported.
     */
    @JvmStatic
    fun lacksAlgorithmicDark(): Boolean {
        var supported: Boolean
        var webViewHint: Int = AppState.webViewHint
        if (webViewHint == 0) {
            try {
                supported = WebViewFeature.isFeatureSupported("ALGORITHMIC_DARKENING")
            } catch (_: Exception) {
                supported = false
            }
            if (supported) {
                webViewHint = 2
                AppState.webViewHint = 2
            } else {
                AppState.webViewHint = 1
                webViewHint = 1
            }
        }
        return webViewHint == 1
    }

    @JvmStatic
    fun resetTextSizePref() {
        // the Colour theme with coloured bars: the bars take the theme colour; PrefWeb's
        // getters turn it into the night tone while the app is dark
        if (BrowserSettings.colorTheme.value && BrowserSettings.colorBars.value) {
            val color = BrowserSettings.themeColor.value or -0x1000000
            PrefWeb.headColor = color
            PrefWeb.iconColor = lighterColor(color)
            return
        }
        val index = BrowserSettings.headIndex.value
        if (index < 0 || index >= MainConst.headColors.size) {
            BrowserSettings.editLocal { set(BrowserSettings.headIndex, 16) }
        }
        val headColor = MainConst.headColors[BrowserSettings.headIndex.value]
        PrefWeb.headColor = headColor
        PrefWeb.iconColor = lighterColor(headColor)
    }

    @JvmStatic
    fun clearWebCache(webView: WebView?) {
        if (webView == null) {
            return
        }
        try {
            webView.clearCache(false)
        } catch (e: Exception) {
            AppLog.skipped("WebData.clearWebCache", e)
        }
    }

    @JvmStatic
    fun defaultUserAgent(context: Context?): String {
        initUserAgent(context)
        val agent = ZtwoSettings.appAgent.value
        return (if (!agent.isNullOrEmpty()) agent else ChromeAgent.FALLBACK)
    }

    @JvmStatic
    fun needsTextZoom(url: String?): Boolean {
        if (BrowserSettings.themeImg.value && BrowserSettings.imgBright.value != 100) {
            return START_URL != url
        }
        return false
    }

    @JvmStatic
    fun clearCacheDirs(context: Context?) {
        if (context != null) {
            try {
                val cacheDir = context.cacheDir
                deleteRecursive(cacheDir)
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
            } catch (e: Exception) {
                AppLog.skipped("WebData.clearCacheDirs", e)
            }
            try {
                val externalCacheDir = context.externalCacheDir ?: return
                FileNames.deleteRecursive(externalCacheDir)
                if (externalCacheDir.exists()) {
                    return
                }
                externalCacheDir.mkdirs()
            } catch (e: Exception) {
                AppLog.skipped("WebData.clearCacheDirs", e)
            }
        }
    }

    @JvmStatic
    fun needsDesktopUa(pageHost: String?): Boolean {
        val length = if (pageHost == null) 0 else pageHost.length
        if (pageHost == null || length < 8) {
            return false
        }
        if (pageHost.endsWith(".com")) {
            if (pageHost.startsWith("m.vk", length - 8)) {
                return true
            }
            if (length > 9 && pageHost.startsWith("openai", length - 10)) {
                return true
            }
        } else if (length >= 23 && pageHost.endsWith("biharbhumi.bihar.gov.in")) {
            return true
        }
        return false
    }

    @JvmStatic
    fun ensureWebViewDir(context: Context?) {
        if (context != null) {
            try {
                val file = File(context.dataDir.path, "app_webview")
                deleteRecursive(file)
                if (file.exists()) {
                    return
                }
                file.mkdirs()
            } catch (e: Exception) {
                AppLog.skipped("WebData.ensureWebViewDir", e)
            }
        }
    }
}
