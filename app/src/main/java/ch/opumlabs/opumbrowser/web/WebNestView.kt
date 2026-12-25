package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import androidx.core.view.ViewCompat

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.WebData.setUserAgent
import ch.opumlabs.opumbrowser.main.WebData.chromeVersion
import ch.opumlabs.opumbrowser.main.PageScripts.evalPageJs
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.needsDesktopMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeUrl
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.isOfflineMht
import ch.opumlabs.opumbrowser.main.UrlUtil.offlineUrlFor
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.shortHostOf
import ch.opumlabs.opumbrowser.main.ImageUtil.cachedIcon
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.ScreenUtil.pxToDp
import ch.opumlabs.opumbrowser.main.WebData.resetTextSizePref
import ch.opumlabs.opumbrowser.main.MainUtil.isSecretLocked
import ch.opumlabs.opumbrowser.main.UrlUtil.offlinePathFor
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.CrashGuard
import android.webkit.WebView
import android.webkit.WebResourceRequest
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.web.WebNestView.WebHtmlListener
import android.webkit.ValueCallback
import android.webkit.WebSettings
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import ch.opumlabs.opumbrowser.web.WebSslView.SslViewListener
import ch.opumlabs.opumbrowser.web.WebSslView
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.os.Bundle
import ch.opumlabs.opumbrowser.view.MyWebView
import androidx.core.view.NestedScrollingChild
import android.animation.ValueAnimator
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView.WebBundleListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebStyleListener
import ch.opumlabs.opumbrowser.web.WebCrashView
import androidx.core.view.NestedScrollingChildHelper
import ch.opumlabs.opumbrowser.main.MainWebDestroy
import ch.opumlabs.opumbrowser.web.WebNestView.WebAnimListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebBackListener
import ch.opumlabs.opumbrowser.db.book.DbTabState.StateItem
import ch.opumlabs.opumbrowser.web.WebCrashView.CrashViewListener
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.os.Looper
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import android.view.ViewParent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.webkit.WebHistoryItem
import ch.opumlabs.opumbrowser.web.WebNestFrame.PageItem
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.view.View
import java.io.File
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import java.util.HashMap
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

class WebNestView(context: Context?) : MyWebView(context), NestedScrollingChild {
    var fileShownUrl: String? = null
    /** Settings this page was set up with. */
    val applied = PageApplied(this)
    /** Slide animation between pages. */
    val anim = PageAnim(this)
    /** Certificate-error and crash-page state of this page. */
    val errors = PageErrorState(this)
    /** Tab-state saving of this page. */
    val save = PageSave(this)
    /** Swipe shade and backdrop drawing of this page. */
    val shade = PageShade(this)
    var inOnDraw: Boolean = false
    var inDispatchDraw: Boolean = false
    var pendingLoadUrl: String? = null
    var pendingLoadHeaders: HashMap<String, String>? = null
    var offlineUrl: String? = null
    var offlineHtml: String? = null
    var overScrollX: Boolean = false
    /** Style and overlay scripts. */
    val styling = PageStyle(this)
    var overScrollY: Boolean = false
    var swipeTouch: Boolean = false
    var multiTouch: Boolean = false
    var pullAllowed: Boolean = false

    /** The pull-to-refresh circle has this touch (the page got a cancel and waits). */
    private var pullHeld = false
    var hasScrolled: Boolean = false
    var pageState: Int = 0
        private set
    var newPageMode: Boolean
    var scrollTop: Int = 0
    var currentUrl: String? = null
    var scrollExtent: Int = 0
    var fileUrl: String? = null
    var scrollRange: Int = 0
    var namuUrl: String? = null
    var fileSourceUrl: String? = null
    /** The native start page, while it shows (2026-12-03, start page rewrite; see WebNestViewStart.kt). */
    var startHost: ch.opumlabs.opumbrowser.start.StartPageHost? = null
    /** Made on first use: WebView's constructor may ask for the address before this class's fields are set. */
    private var trailRef: ch.opumlabs.opumbrowser.start.StartTrail? = null
    /** Where this tab's start pages sit in its history. */
    val trail: ch.opumlabs.opumbrowser.start.StartTrail
        get() = trailRef ?: ch.opumlabs.opumbrowser.start.StartTrail().also { trailRef = it }
    /** A back or forward move of ours is on its way ([historyVisited]). */
    internal var historyByUs = false
    /** The address opened from the start page once the move back under it has arrived. */
    internal var openAfterBack: String? = null
    internal var openAfterBackReferer: String? = null
    var bookUrl: String? = null
    var startPage: Boolean = false
    /** Content blocking (ads, clean-up) of this page. */
    val blocking = PageBlocking(this)
    var alive: Boolean
    /** Videos and downloads this page found. */
    val media = PageMedia(this)
    var uiHandler: Handler?
    private var backPlay: Boolean = false
    var hasSetting: Boolean = false
        private set
    var backPlayHeld: Boolean = false
    var layoutRtl: Boolean
    /** The userscripts put into this page, for the bridge's userscript calls ([ch.opumlabs.opumbrowser.script.ScriptsRun]). */
    val scriptsRun = ch.opumlabs.opumbrowser.script.ScriptsRun()
    var jsAdded: Boolean = false
        private set

    /**
     * The token our scripts pass to the page bridge's sensitive calls ([PageSecret.newToken], 2026-12-17 review); made
     * when a [BrowserJsInterface] first goes onto this page, null while none ever did (helper views keep their own
     * bridges and get no token). Not new per page load: pages kept in the back/forward cache come back with the
     * listeners our scripts added once per page, which hold the token they were given.
     */
    @Volatile
    var bridgeToken: String? = null
    var lifeState: Int = 0
    var resumedFromPause: Boolean = false
    var windowClosed: Boolean = false
    internal var detached: Boolean = false
    var loading: Boolean = false
    var visibilityChanged: Boolean = false
    var clientSet: Boolean = false
    var fillBackground: Boolean = false
    var touchY: Int = 0
    var googleSearch: Boolean = false
    var touchLocation: IntArray
    var instanceTag: String? = null
    var touchLocation2: IntArray
    var checkedDocUrl: String? = null
    var touchOffsetY: Int = 0
    var webCleanCache: WebClean? = null
    /** Cosmetic bridge of the uBlock Origin-compatible engine (null unless its test switch was on when attached). */
    var uboCosmetic: ch.opumlabs.opumbrowser.web.filter.UboCosmetic? = null
    var scrollHelper: NestedScrollingChildHelper?
    var viewListener: WebViewListener? = null
    /** Back target outside the history. */
    val backNav = PageBackNav(this)
    var webDestroy: MainWebDestroy? = null
        private set
    /** What this page does when it resumes. */
    val resume = PageResume(this)
    internal var htmlListener: WebHtmlListener? = null
    var barColor: Int = 0
    /** Blank placeholder waiting for its saved state. */
    val blank = PageBlank(this)
    var barColor2: Int = 0
    internal var hasIcon: Boolean = false
    var deskMode: Boolean = false
    var swipeOffset: Float = 0f
    var docCheckUrl: String? = null

    private fun pageSetupTask() {
        val url: String?
        val resumeBlank: Boolean
        var host: String?
        val addPage: Boolean
        val addPageSetting: Boolean
        val desktop: Boolean
        val visibilityChanged: Boolean
        var needsRefresh: Boolean
        var settings: WebSettings?
        val hideImage: Boolean
        val hideImageSetting: Boolean
        val preRaster: Boolean
        val preRasterSetting: Boolean
        val textSize: Int
        val textSizeSetting: Int
        val scrollPos: Int
        val scrollPosSetting: Int
        val blockAmp: Boolean
        val blockAmpSetting: Boolean
        val enableJs: Boolean
        val enableJsSetting: Boolean
        val darkWeb: Boolean
        val darkWebSetting: Boolean
        val resumeDarkFix: Boolean
        val resumeQuick: Boolean
        val isStartPage: Boolean
        val darkUi: Boolean
        val darkUiSetting: Boolean
        var uiChanged: Boolean
        val uiHandler: Handler?
        val webSslView: WebSslView?
        val webCrashView: WebCrashView?
        val textZoom: Int
        val newTextSize: Int
        if (alive) {
            var newPage = true
            if (lifeState == 1) {
                val context = this.context
                setViewCookie(context)
                if (!blank.blankPending) {
                    if (blank.blankPageUrl.isNullOrEmpty()) {
                        url = getUrl()
                        resumeBlank = false
                    } else {
                        url = blank.blankPageUrl
                        resumeBlank = true
                    }
                    currentUrl = url
                    host = null
                    blank.blankPageUrl = null
                    addPage = applied.addPageState
                    addPageSetting = ZtwoSettings.addPage.value
                    if (addPage != addPageSetting) {
                        setAddPage(addPageSetting)
                    }
                    desktop = isDesktopAgent()
                    visibilityChanged = this.visibilityChanged
                    this.visibilityChanged = false
                    if (!BrowserSettings.deskLock.value || deskMode || mobileChosen) {
                        needsRefresh = visibilityChanged
                        settings = null
                    } else {
                        deskMode = true
                        settings = this.settings
                        setUserAgent(settings, chromeVersion(context))
                        needsRefresh = true
                    }
                    if (applied.agentTypeState != ZtwoSettings.agentType.value) {
                        if (settings == null) {
                            settings = this.settings
                        }
                        if (applyUserAgent(context, ZtwoSettings.agentType.value, settings)) {
                            needsRefresh = true
                        }
                    }
                    if (desktop != isDesktopAgent()) {
                        evalPageJs(this, url, UrlUtil.hostOf((url ?: ""), true))
                        needsRefresh = true
                    }
                    hideImage = applied.hideImageState
                    hideImageSetting = ZoneSettings.hideImage.value
                    if (hideImage != hideImageSetting) {
                        setHideImage(hideImageSetting)
                        needsRefresh = true
                    }
                    preRaster = applied.preRasterState
                    preRasterSetting = ZoneSettings.preRaster.value
                    if (preRaster != preRasterSetting) {
                        setPreRaster(preRasterSetting)
                    }
                    textSize = applied.textSizeState
                    textSizeSetting = ZoneSettings.textSize.value
                    if (textSize != textSizeSetting) {
                        setTextSize(textSizeSetting)
                    }
                    scrollPos = applied.scrollPosState
                    scrollPosSetting = ZoneSettings.scrollPos.value
                    if (scrollPos != scrollPosSetting) {
                        setScrollPos(scrollPosSetting)
                    }
                    // reload only when the font setting really changed (not on every return to the page from a
                    // menu, the bookmarks or another app)
                    if (applied.fontBoldState != ZoneSettings.fontBold.value || !MainUtil.sameObject(applied.fontPathState, ZoneSettings.fontPath.value)) {
                        applied.fontPathState = ZoneSettings.fontPath.value
                        applied.fontBoldState = ZoneSettings.fontBold.value
                        needsRefresh = true
                    }
                    if (applied.webScaleState != ZtwoSettings.webScale.value) {
                        if (settings == null) {
                            settings = this.settings
                        }
                        textZoom = settings.textZoom
                        newTextSize = ZoneSettings.textSize.value
                        if (textZoom != newTextSize) {
                            settings.textZoom = newTextSize
                        }
                        applied.webScaleState = ZtwoSettings.webScale.value
                        needsRefresh = true
                    }
                    blockAmp = applied.blockAmpState
                    blockAmpSetting = PdfSettings.blockAmp.value
                    if (blockAmp != blockAmpSetting) {
                        applied.blockAmpState = blockAmpSetting
                        if (!needsRefresh && UrlSites.isGoogleSearch(url)) {
                            if (PdfSettings.blockAmp.value) {
                                runInBackground { injectAmpJsTask() }
                            } else {
                                needsRefresh = true
                            }
                        }
                    }
                    enableJs = applied.enableJsState
                    enableJsSetting = BrowserSettings.enableJs.value
                    if (enableJs != enableJsSetting) {
                        setEnableJs(enableJsSetting)
                        if (BrowserSettings.enableJs.value) {
                            applyJsBlock(url, UrlUtil.hostOfUrl((url ?: ""), true), true)
                        }
                    }
                    darkWeb = applied.darkWebState
                    darkWebSetting = AppState.darkWeb
                    if (darkWeb != darkWebSetting) {
                        applied.darkWebState = darkWebSetting
                        applied.themeImgState = BrowserSettings.themeImg.value
                        applied.imgBrightState = BrowserSettings.imgBright.value
                        if (WebData.lacksAlgorithmicDark()) {
                            if (!needsRefresh || blank.blankPending || resumeBlank) {
                                resumeDarkFix = false
                            } else {
                                resumeDarkFix = true
                            }
                            if (resumeDarkFix) {
                                host = UrlUtil.hostOf((url ?: ""), true)
                            }
                        } else {
                            if (settings == null) {
                                settings = this.settings
                            }
                            setAlgorithmicDark(settings, AppState.darkWeb)
                            host = UrlUtil.hostOf((url ?: ""), true)
                            if (!WebData.needsDesktopMode(url, host) && !needsRefresh && !blank.blankPending && !resumeBlank) {
                                resumeDarkFix = true
                            } else {
                                resumeDarkFix = false
                            }
                        }
                    } else {
                        resumeDarkFix = false
                        if (applied.themeImgState == BrowserSettings.themeImg.value || applied.imgBrightState != BrowserSettings.imgBright.value) {
                            host = if (darkWebSetting) UrlUtil.hostOf((url ?: ""), true) else null
                            applyDarkImageStyle(url, host)
                        }
                    }
                    resumeQuick = startHost != null
                    isStartPage = START_URL == url
                    if (applied.startPageState != isStartPage) {
                        applied.startPageState = isStartPage
                        applyStartPage(isStartPage)
                    }
                    if (coversPage()) {
                        barColor = 0
                        barColor2 = 0
                    }
                    darkUi = applied.darkUiState
                    darkUiSetting = AppState.darkUi
                    if (darkUi != darkUiSetting) {
                        applied.darkUiState = darkUiSetting
                        webSslView = errors.sslView
                        webSslView?.applyDark()
                        webCrashView = errors.crashView
                        webCrashView?.applyDark()
                        netErrorView?.applyDark()
                        uiChanged = true
                    } else {
                        uiChanged = false
                    }
                    if (applied.darkModeState == isDarkMode() || applied.darkHomeState != BrowserSettings.darkHome.value) {
                        applied.darkModeState = isDarkMode()
                        applied.darkHomeState = BrowserSettings.darkHome.value
                        uiChanged = true
                    }
                    if (!ZtwoSettings.addPage.value && (ZtwoSettings.tabOpen.value and 2) != 2) {
                        newPage = false
                    }
                    if (newPageMode != newPage) {
                        newPageMode = newPage
                        if (!needsRefresh) {
                            needsRefresh = UrlSites.isYouTubeUrl((url ?: ""))
                        }
                    }
                } else {
                    url = null
                    resumeBlank = false
                    host = null
                    needsRefresh = false
                    resumeDarkFix = false
                    resumeQuick = false
                    uiChanged = false
                }
                resume.resumeUrl = url
                resume.resumeHost = host
                resume.resumeBlank = resumeBlank
                resume.resumeReload = needsRefresh
                resume.resumeDarkFix = resumeDarkFix
                resume.resumeQuick = resumeQuick
                resume.resumeUiChanged = uiChanged
                uiHandler = this.uiHandler
                if (uiHandler == null) {
                    return
                }
                uiHandler.post(resume.resumePageTask())
            }
        }
    }

    internal inner class SslViewCallbacks : SslViewListener {
        override fun onClose() {
            // "Continue" on the certificate error page
            errors.sslBypassedHost = errors.sslPendingHost
            removeSslView()
        }

        override fun onSettings() {
            viewListener?.openAdvanced()
        }

        override fun onProceed() {
            // "Go back": to the page before, or to the start page when the tab has none (a new tab)
            removeSslView()
            val activity = context as? WebViewActivity ?: return
            // the warning can be on the other half of a split now: that half goes back, not the focused one
            if (activity.currentPage !== this@WebNestView) {
                if (canGoBack()) goBack()
                return
            }
            if (canGoBack()) activity.goBackFromBackKey(null) else activity.runMenuItem(null, 28)
        }
    }




    internal inner class CrashViewCallbacks : CrashViewListener {
        override fun onAction(action: Int) {
            viewListener?.onCrashAction(action)
        }

        override fun onRefresh(url: String?) {
            removeCrashView(url)
        }
    }



    private fun stopLoadingTask() {
        stopLoading()
    }

    private fun loadPendingUrlTask() {
        loadPendingUrl()
    }

    fun loadHtmlTask(): Runnable {
        fun loadOffline() {
            val offlineUrl = this.offlineUrl
            val offlineHtml = this.offlineHtml
            this.offlineUrl = null
            this.offlineHtml = null
            if (offlineHtml.isNullOrEmpty()) {
                return
            }
            StreamUtil.loadHtml(this, offlineUrl, offlineHtml)
        }
        return Runnable {
            this.offlineHtml = WebClean.blockedPageHtml(context, this.offlineUrl)
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { loadOffline() }
        }
    }







    internal inner class PageAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (anim.pageAnimator != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (anim.pageAnimator != null) {
                    anim.animValue = animatedValue
                    if (inOnDraw || inDispatchDraw || anim.animRunning) {
                        return
                    }
                    anim.animRunning = true
                    MainApp.postToMain(context, anim.animRunnable)
                }
            }
        }
    }











    private class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            if (webView is WebNestView) {
                webView.setWebLoading(false)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            if (webView is WebNestView) {
                webView.setWebLoading(true)
            }
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            onPageRenderGone(webView, renderProcessGoneDetail)
            return true
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            return true
        }
    }

    interface WebAnimListener {
        fun onAnimEnd(direction: Int, forward: Boolean)
    }

    interface WebBackListener {
        fun onBack()
    }

    interface WebBundleListener {
        fun onBundle()
    }

    interface WebHtmlListener {
        fun onHtml(pageUrl: String?, html: String?)
    }

    interface WebStyleListener {
        /** Called once the page style was applied. */
        fun onStyleApplied()
    }

    interface WebViewListener {
        fun onCrashAction(action: Int)

        fun openAdvanced()

        fun onProgress(progress: Int)

        fun canPull(): Boolean

        fun onScrollStop()

        fun onBlockCount(count: Int)

        fun onPull(x: Float, y: Float, action: Int): Boolean

        fun onPageCommit(pageUrl: String?)

        /** Swipes did not move a page that the web filter left locked behind a hidden dialog ([checkScrollLock]). */
        fun onScrollStuck(view: WebNestView) {}
    }

    init {
        this.touchLocation = IntArray(2)
        this.touchLocation2 = IntArray(2)
        this.alive = true
        this.uiHandler = Handler(Looper.getMainLooper())
        // every page view (tabs and helpers): the page bridge is not in other sites' frames
        PageSecret.attachFrameGuard(this)
        MainApp.resumeWebTimers(context, this)
        this.layoutRtl = isRtl(context)
        if (BrowserSettings.deskLock.value) {
            this.deskMode = true
        }
        this.newPageMode = ZtwoSettings.addPage.value || (ZtwoSettings.tabOpen.value and 2) == 2
        this.scrollHelper = NestedScrollingChildHelper(this)
        setNestedScrollingEnabled(true)
        setBackgroundColor(0)
    }




    fun pauseOnce() {
        if (lifeState == 2) {
            return
        }
        onPause()
    }



    fun prepareReload(): Boolean {
        if (!alive) {
            return true
        }
        googleSearch = false
        val url = getUrl()
        if (!url.isNullOrEmpty()) {
            val realPageUrl = realUrl(url, true)
            if (!realPageUrl.isNullOrEmpty()) {
                blocking.blockUrl = null
                blocking.adsBlocked = 0
                blocking.popsBlocked = 0
                shade.drawBackdrop = false
                shade.drawBackdropOnce = false
                if (url == realPageUrl) {
                    reload()
                    return true
                }
                if (url.startsWith("file:///")) {
                    getContext()
                }
                openUrl(realPageUrl, null)
                return true
            }
        }
        return false
    }



    /** The network error page over this tab (2026-11-28), null when none is showing. */
    var netErrorView: WebNetErrorView? = null




    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(context, runnable)
    }









    fun stopIfLoading() {
        if (loading) {
            loading = false
            visibilityChanged = true
            val handler = uiHandler ?: return
            handler.post { stopLoadingTask() }
        }
    }


    fun notifyHtml(href: String?, innerHTML: String?) {
        htmlListener?.onHtml(href, innerHTML)
    }


    fun applyStartPage(startPage: Boolean) {
        this.startPage = startPage
        if (!startPage) {
            removeStartHost()
            return
        }
        removeSslView()
        removeCrashView(null)
        removeNetError()
        barColor = 0
        barColor2 = 0
        addStartHost()
    }




    fun evalJsRaw(script: String?, valueCallback: ValueCallback<String>?) {
        if (alive) {
            webDestroy?.busyChecked = true
            super.evaluateJavascript(PageSecret.rewrite(script ?: "", bridgeToken), valueCallback)
        }
    }

    /** The page bridge goes in under this run's secret name ([PageSecret]); the scripts still say `android`. */
    @android.annotation.SuppressLint("JavascriptInterface")
    override fun addJavascriptInterface(obj: Any, name: String) {
        super.addJavascriptInterface(obj, PageSecret.bridgeName(name))
    }

    override fun removeJavascriptInterface(name: String) {
        super.removeJavascriptInterface(PageSecret.bridgeName(name))
    }

    fun loadPendingUrl() {
        val pendingLoadUrl = this.pendingLoadUrl
        val map = pendingLoadHeaders
        this.pendingLoadUrl = null
        pendingLoadHeaders = null
        if (pendingLoadUrl == null) {
            return
        }
        if (map == null) {
            super.loadUrl(pendingLoadUrl)
            return
        }
        try {
            super.loadUrl(pendingLoadUrl, map)
        } catch (_: Exception) {
            super.loadUrl(pendingLoadUrl)
        }
    }



    public override fun computeVerticalScrollExtent(): Int {
        val extent = super.computeVerticalScrollExtent()
        scrollExtent = extent
        return extent
    }

    /** The page itself scrolls up and down by more than a sliver (else its content sits in a scrolling box). */
    fun scrollsItself(): Boolean {
        val extent = super.computeVerticalScrollExtent()
        return super.computeVerticalScrollRange() - extent > extent / 8
    }

    /** Scrolls the page for the scroll stick, up to its ends. */
    fun stickScroll(dx: Int, dy: Int) {
        val maxX = (super.computeHorizontalScrollRange() - super.computeHorizontalScrollExtent()).coerceAtLeast(0)
        val maxY = (super.computeVerticalScrollRange() - super.computeVerticalScrollExtent()).coerceAtLeast(0)
        val x = if (dx == 0) scrollX else (scrollX + dx).coerceIn(0, maxX)
        val y = if (dy == 0) scrollY else (scrollY + dy).coerceIn(0, maxY)
        if (x != scrollX || y != scrollY) scrollTo(x, y)
    }

    public override fun computeVerticalScrollOffset(): Int {
        return super.computeVerticalScrollOffset()
    }

    public override fun computeVerticalScrollRange(): Int {
        val range = super.computeVerticalScrollRange()
        scrollRange = range
        if (pageState != 4) {
            if (range > getHeight()) {
                setPageState(4)
            } else {
                setPageState(2)
            }
        }
        return scrollRange
    }


    /**
     * While the start page ([startHost]) shows it is the page: accessibility services (TalkBack, UI tests) get its
     * own nodes. Otherwise the WebView's provider describes the web content and hides child views.
     */
    override fun getAccessibilityNodeProvider(): android.view.accessibility.AccessibilityNodeProvider? =
        if (startHost != null) null else super.getAccessibilityNodeProvider()

    override fun destroy() {
        if (alive) {
            alive = false
            clearHandler(uiHandler)
            uiHandler = null
            removeAllViewsInLayout()
            super.destroy()
            anim.setAnimListener(null)
            htmlListener = null
            backNav.backListener = null
            anim.pageAnimator?.let { pageAnimator ->
                pageAnimator.cancel()
                anim.pageAnimator = null
            }
            removeSslView()
            removeCrashView(null)
            removeNetError()
            startPage = false
            startHost?.release()
            startHost = null
            scrollHelper = null
            viewListener = null
            styling.styleListener = null
            applied.fontPathState = null
            fileUrl = null
            fileSourceUrl = null
            bookUrl = null
            media.downUrl = null
            media.downVideo = null
            media.videoUrls = null
            media.videoPageUrls = null
            media.videoPosters = null
            media.downloadedVideos = null
            media.failedImages = null
            media.faceItems = null
            blocking.blockUrl = null
            blank.blankUrl = null
            shade.shadePaint = null
            shade.wallPaint = null
            shade.edgePaint = null
            blocking.adsHost = null
            blocking.adsBareHost = null
            webCleanCache = null
            webDestroy = null
        }
    }

    public override fun dispatchDraw(canvas: Canvas) {
        val edgePaint = this.shade.edgePaint
        val wallPaint = this.shade.wallPaint
        if (!alive || detached) {
            return
        }
        inDispatchDraw = true
        if (wallPaint == null || edgePaint == null) {
            super.dispatchDraw(canvas)
            inDispatchDraw = false
            return
        }
        if (this.swipeOffset <= 0.0f) {
            super.dispatchDraw(canvas)
            inDispatchDraw = false
            return
        }
        if (!coversPage()) {
            super.dispatchDraw(canvas)
            inDispatchDraw = false
            return
        }
        if (shade.shadeAlpha == 0) {
            inDispatchDraw = false
            return
        }
        val width = getWidth()
        if (width != 0) {
            val right = width.toFloat()
            if (this.swipeOffset < right) {
                val height = getHeight()
                val scrollX = getScrollX()
                val scrollY = getScrollY()
                val scrollXF = scrollX.toFloat()
                val scrollYF = scrollY.toFloat()
                canvas.translate(scrollXF, scrollYF)
                val lastWallColor = this.shade.lastWallColor
                if (layoutRtl) {
                    if (lastWallColor != 0) {
                        canvas.drawRect(0.0f, 0.0f, this.swipeOffset, height.toFloat(), wallPaint)
                    }
                    val dx = this.swipeOffset - right
                    canvas.translate(dx - scrollXF, -scrollY.toFloat())
                    super.dispatchDraw(canvas)
                    canvas.translate(scrollXF - dx, scrollYF)
                    canvas.drawRect(this.swipeOffset, 0.0f, right, height.toFloat(), edgePaint)
                } else {
                    if (lastWallColor != 0) {
                        canvas.drawRect(this.swipeOffset, 0.0f, right, height.toFloat(), wallPaint)
                    }
                    val swipeOffset = this.swipeOffset
                    canvas.translate(swipeOffset - scrollXF, -scrollY.toFloat())
                    super.dispatchDraw(canvas)
                    canvas.translate(scrollXF - swipeOffset, scrollYF)
                    canvas.drawRect(0.0f, 0.0f, this.swipeOffset, height.toFloat(), edgePaint)
                }
                inDispatchDraw = false
                return
            }
        }
        inDispatchDraw = false
    }

    override fun dispatchNestedFling(velocityX: Float, velocityY: Float, consumed: Boolean): Boolean {
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.dispatchNestedFling(velocityX, velocityY, consumed)
    }

    override fun dispatchNestedPreFling(velocityX: Float, velocityY: Float): Boolean {
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.dispatchNestedPreFling(velocityX, velocityY)
    }

    /**
     * The browser's bar scroll-hide: the page's touch-scroll deltas go straight to it instead of through
     * Android nested scrolling to the coordinator's old `AppBarLayout`. Null outside the browser activity.
     */
    private val screenPos = IntArray(2)

    /**
     * This touch moved the page with the bars. While the page moves with the finger the WebView sees the finger stand
     * still over its content, so a slow drag read as a long press (text selection, link or image menu) although the
     * finger travelled: the long press is refused for such a touch (2026-12-11).
     */
    private var barsMovedPage = false

    /**
     * Where this touch went down and whether it has since moved past the touch slop. The bars wait for the slop: the
     * WebView starts scrolling only after it saw the finger travel that far over its content, and while the page moves
     * with the bars it sees the finger stand still, so it started 25 px late once the bars stopped (a stall in the
     * middle of the swipe, owner 2026-12-11, tab bar alone at the top). Now it starts first, as on any drag.
     */
    private var downY = 0

    /**
     * The finger's speed on screen (px/s, + = down) when it lifts, for the bars' snap: a flick takes the bars the way it
     * goes instead of to the nearer end, so they don't pull the page back against the flinging content (2026-12-11).
     * Screen coordinates, because the page itself moves with the bars; worked out from the last ~80 ms by hand, since
     * Android's VelocityTracker gave 0 for a short flick of only a few events.
     */
    private val fingerTimes = LongArray(8)
    private val fingerYs = FloatArray(8)
    private var fingerCount = 0
    private var liftSpeedY = 0f

    private fun trackFinger(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { fingerCount = 0; liftSpeedY = 0f }
            MotionEvent.ACTION_CANCEL -> { fingerCount = 0; liftSpeedY = 0f; return }
        }
        val slot = fingerCount % fingerTimes.size
        fingerTimes[slot] = event.eventTime
        fingerYs[slot] = event.rawY
        fingerCount++
        if (event.actionMasked != MotionEvent.ACTION_UP) return
        val last = (fingerCount - 1) % fingerTimes.size
        var first = last
        for (back in 1 until minOf(fingerCount, fingerTimes.size)) {
            val i = (fingerCount - 1 - back) % fingerTimes.size
            if (fingerTimes[last] - fingerTimes[i] > 80) break
            first = i
        }
        val ms = fingerTimes[last] - fingerTimes[first]
        liftSpeedY = if (ms > 0) (fingerYs[last] - fingerYs[first]) * 1000f / ms else 0f
    }

    /** Where the page saw the finger touch down, and whether it saw it leave its own slop since (see the lift). */
    private var pageDownY = 0f
    private var pageSawMove = false
    private var pastSlop = false
    private var downX = 0f

    /** This touch left the slop sideways first (a carousel, a slider): the bars stay out of it (2026-12-11). */
    private var sideways = false
    private val barSlop: Int by lazy { android.view.ViewConfiguration.get(getContext()).scaledTouchSlop + MainApp.dp4 }

    override fun performLongClick(): Boolean {
        if (barsMovedPage) return true
        return super.performLongClick()
    }

    override fun performLongClick(x: Float, y: Float): Boolean {
        if (barsMovedPage) return true
        return super.performLongClick(x, y)
    }

    /** This view's top on screen (includes the page container's translation). */
    private fun screenY(): Int {
        getLocationInWindow(screenPos)
        return screenPos[1]
    }

    private fun barScroll(): ch.opumlabs.opumbrowser.ui.browser.BarScroll? {
        var ctx: android.content.Context? = context
        while (ctx != null) {
            if (ctx is WebViewActivity) {
                // Only the browser's own pages drive the bars. Web views in dialogs (link preview, …) share the
                // activity context; they must not slide the bars or the page behind them.
                val pageArea = ctx.pageLayout ?: return null
                var node: android.view.ViewParent? = parent
                while (node != null) {
                    if (node === pageArea) return ctx.barsState.barScroll
                    node = node.parent
                }
                return null
            }
            ctx = (ctx as? android.content.ContextWrapper)?.baseContext
        }
        return null
    }

    override fun dispatchNestedPreScroll(
        dx: Int,
        dy: Int,
        consumed: IntArray?,
        offsetInWindow: IntArray?
    ): Boolean {
        barScroll()?.let { bars ->
            // In bar layouts where the page follows the top bar, the page moves on screen while the bars slide. Report
            // that movement as the window offset (as the old coordinator did) so the touch handling below compensates;
            // reporting 0 made the page scroll with the finger AND shift with the bar, so the content jumped.
            val before = screenY()
            val used = bars.preScroll(dy)
            val moved = screenY() - before
            if (offsetInWindow != null) { offsetInWindow[0] = 0; offsetInWindow[1] = moved }
            if (consumed != null) { consumed[0] = 0; consumed[1] = used }
            return used != 0 || moved != 0
        }
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.dispatchNestedPreScroll(dx, dy, consumed, offsetInWindow, ViewCompat.TYPE_TOUCH)
    }

    override fun dispatchNestedScroll(dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int, dyUnconsumed: Int, offsetInWindow: IntArray?): Boolean {
        barScroll()?.let { bars ->
            val before = screenY()
            // the touch loop passes its window offset as "consumed" here, which is not a page scroll;
            // the bars only need the unconsumed part, as before the offset was reported
            bars.postScroll(0, dyUnconsumed)
            val moved = screenY() - before
            if (offsetInWindow != null) { offsetInWindow[0] = 0; offsetInWindow[1] = moved }
            return moved != 0
        }
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.dispatchNestedScroll(dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, offsetInWindow, ViewCompat.TYPE_TOUCH)
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            hasScrolled = false
            overScrollX = false
            overScrollY = false
            fillBackground = false
            if (shade.drawBackdrop || shade.drawBackdropOnce) {
                shade.drawBackdrop = false
                shade.drawBackdropOnce = false
                if (ColorUtil.isDarkBars(startPage)) {
                    invalidate()
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_MOVE && swipeTouch) {
            event.action = 3
        }
        swipeTouch = false
        return super.dispatchTouchEvent(event)
    }

    /**
     * The page's drawing as a node of its own (glass look): the bars draw this same node again, blurred, behind
     * themselves. The page still draws only once per frame; drawing the WebView a second time made it blink (most
     * frames came out blank, owner saw it, 2026-12-03).
     */
    var glassNode: android.graphics.RenderNode? = null
        private set

    override fun draw(canvas: Canvas) {
        if (!alive || detached) {
            return
        }
        if (!ch.opumlabs.opumbrowser.main.Glass.on() || !canvas.isHardwareAccelerated || width <= 0 || height <= 0) {
            glassNode = null
            super.draw(canvas)
            return
        }
        // a new node when the page's size changes: its GPU layer kept its first size (the page part under the
        // navigation bar, added later, then stayed unblurred behind the bar)
        val node = glassNode?.takeIf { it.width == width && it.height == height } ?: android.graphics.RenderNode("page").also {
            // drawn once into a GPU layer: the bars then draw that finished picture; the WebView itself must not be
            // drawn twice in one frame (it then came out blank on most frames)
            it.setUseCompositingLayer(true, null)
            it.setPosition(0, 0, width, height)
            glassNode?.discardDisplayList()
            glassNode = it
        }
        val record = node.beginRecording(width, height)
        try {
            // the canvas comes moved by the scroll; the layer holds the visible part only, so the scroll goes in here
            record.translate(-scrollX.toFloat(), -scrollY.toFloat())
            super.draw(record)
        } finally {
            node.endRecording()
        }
        val save = canvas.save()
        canvas.translate(scrollX.toFloat(), scrollY.toFloat())
        canvas.drawRenderNode(node)
        canvas.restoreToCount(save)
    }

    fun ensureWebViewClient() {
        if (clientSet) {
            return
        }
        setWebViewClient(LocalWebViewClient())
    }

    override fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
        if (alive) {
            val mainWebDestroy = webDestroy
            mainWebDestroy?.busyChecked = true
            if (!(if (mainWebDestroy == null) false else mainWebDestroy.jsBlocked)) {
                super.evaluateJavascript(PageSecret.rewrite(script, bridgeToken), resultCallback)
                return
            }
            val handler = uiHandler ?: return
            handler.post { evalJsRawTask(script, resultCallback) }
        }
    }

    fun realUrl(url: String?, strict: Boolean): String? {
        var url = url
        val length: Int
        val schemeEnd: Int
        val pathStart: Int
        if (url.isNullOrEmpty()) {
            return url
        }
        if (strict) {
            val file = fileUrl
            if (!file.isNullOrEmpty() && !file.startsWith("file:///offline")) {
                url = file
            }
            if (isOfflineMht(url) && url.startsWith("file:///data/")) {
                val filePath = url.substring(7)
                if (!filePath.isNullOrEmpty() && !File(filePath).exists()) {
                    url = "file:///expired"
                }
            }
        }
        if (url.startsWith("https://gdriveplayer")) {
            return "data:text/html;charset=utf-8,<?xml version=\"1.0\"encoding=\"UTF-8\"?><html><head><style>html{background-color:black;}</style></head><body><iframe src=\"" + url + "\"frameborder=\"0\"width=\"100%\"height=\"100%\"allowfullscreen></iframe></body></html>"
        }
        if (isDesktopAgent()) {
            if (url.startsWith("http")) {
                if (url.startsWith("://m.", 4)) {
                    length = url.length
                    schemeEnd = 9
                } else if (url.startsWith("s://m.", 4)) {
                    length = url.length
                    schemeEnd = 10
                } else {
                    length = 0
                    schemeEnd = 0
                }
                pathStart = if (length > schemeEnd) url.indexOf('/', schemeEnd) else -1
                if (length > schemeEnd && (pathStart <= schemeEnd || pathStart >= length - 2)) {
                    val sb = StringBuilder()
                    if (schemeEnd == 9) {
                        sb.append("http://")
                    } else {
                        sb.append("https://")
                    }
                    sb.append(url.substring(schemeEnd))
                    return sb.toString()
                }
            }
        } else if (url.startsWith("https://www.youtube.com")) {
            return "https://m." + url.substring(12)
        }
        return url
    }








    override fun getFavicon(): Bitmap? {
        if (startPage) {
            return null
        }
        val shortHost = UrlUtil.shortHostOf(getUrl())
        getContext()
        val cached = ImageUtil.cachedIcon(shortHost)
        if (ImageUtil.isBitmapOk(cached)) {
            return cached
        }
        if (hasIcon) {
            return super.getFavicon()
        }
        return null
    }

    val longHeight: Int
        get() {
            val height = getHeight()
            if (height == 0) {
                return 0
            }
            return ScreenUtil.pxToDp(getContext(), ((height / 2) + height).toFloat()).toInt()
        }

    val pageUrl: String?
        get() {
            if (blank.blankPending) {
                return blank.blankUrl
            }
            return if (!blank.blankPageUrl.isNullOrEmpty()) blank.blankPageUrl else this.currentUrl
        }

    var pageX: Float
        get() = this.swipeOffset
        set(f) {
            var f = f
            val firstDraw: Boolean
            if (this.shade.drawBackdrop) {
                firstDraw = false
            } else {
                firstDraw = true
                this.shade.drawBackdrop = true
            }
            if (this.layoutRtl) {
                if (f <= 0.0f) {
                    f = 0.1f
                } else if (f >= getWidth()) {
                    f = getWidth() - 0.1f
                }
            }
            if (java.lang.Float.compare(this.swipeOffset, f) == 0) {
                if (firstDraw && ColorUtil.isDarkBars(this.startPage)) {
                    invalidate()
                    return
                }
                return
            }
            this.swipeOffset = f
            shade.ensureShadePaints()
            shade.updateShadeAlpha()
            invalidate()
        }

    val pubList: MutableList<FaceItem?>?
        get() = this.media.faceItems

    val themeColor: Int
        get() {
            val i = BrowserSettings.headMode()
            if (i == 0) {
                return 0
            }
            if (i != 2) {
                return this.barColor
            }
            val color = PrefWeb.headColor
            if (color != 0) {
                return color
            }
            WebData.resetTextSizePref()
            return PrefWeb.headColor
        }

    val themeLight: Int
        get() {
            val i = BrowserSettings.headMode()
            if (i == 0) {
                return 0
            }
            if (i != 2) {
                if (this.barColor == 0) {
                    this.barColor2 = 0
                }
                return this.barColor2
            }
            val color = PrefWeb.iconColor
            if (color != 0) {
                return color
            }
            WebData.resetTextSizePref()
            return PrefWeb.iconColor
        }

    override fun getTitle(): String? {
        if (START_URL == getUrl()) {
            return "OPUM Browser"
        }
        val title = super.getTitle()
        if ("shortcut.html" == title) {
            return null
        }
        return title
    }

    val transPos: Int
        get() {
            return startHost?.news?.firstShown ?: 0
        }

    override fun getUrl(): String? {
        // while the start page shows, the tab is on the start page whatever site is under it
        val url = if (trailRef?.shown == true) START_URL else super.getUrl()
        currentUrl = url
        return url
    }

    /** The address of the site in the WebView (under the start page when it shows). */
    val realUrl: String? get() = super.getUrl()

    override fun canGoBack(): Boolean = trail.canGoBack(history().first)

    override fun canGoForward(): Boolean {
        val (index, size) = history()
        return trail.canGoForward(index, size)
    }

    /** Back in the WebView's own history (the trail knows). */
    internal fun webGoBack() {
        historyByUs = true
        super.goBack()
    }

    internal fun webGoForward() {
        historyByUs = true
        super.goForward()
    }

    /** [by] entries back (negative) or forward in the WebView's own history (the trail knows). */
    internal fun webJump(by: Int) {
        historyByUs = true
        super.goBackOrForward(by)
    }

    /** Straight to [place] in this page's history, over any number of steps (web/TabTrail.kt). */
    internal fun jumpTo(place: ch.opumlabs.opumbrowser.start.StartTrail.Place) {
        blocking.blockUrl = null
        blocking.adsBlocked = 0
        blocking.popsBlocked = 0
        val (index, size) = history()
        runStep(trail.jump(place, index, size))
    }

    val validPageUrl: String?
        get() = displayUrl(this.pageUrl)

    override fun goBack() {
        blocking.blockUrl = null
        blocking.adsBlocked = 0
        blocking.popsBlocked = 0
        runStep(trail.back(history().first))
    }

    override fun goForward() {
        blocking.blockUrl = null
        blocking.adsBlocked = 0
        blocking.popsBlocked = 0
        val (index, size) = history()
        runStep(trail.forward(index, size))
    }


    override fun hasNestedScrollingParent(): Boolean {
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.hasNestedScrollingParent(ViewCompat.TYPE_TOUCH)
    }


    override fun isNestedScrollingEnabled(): Boolean {
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.isNestedScrollingEnabled
    }


    fun taggedUrl(url: String?): String? {
        if (url.isNullOrEmpty()) {
            return null
        }
        if (instanceTag.isNullOrEmpty()) {
            try {
                instanceTag = Integer.toHexString(System.identityHashCode(this))
            } catch (e: Exception) {
                AppLog.skipped("WebNestView.taggedUrl", e)
            }
            if (instanceTag.isNullOrEmpty()) {
                return url
            }
        }
        val sb = StringBuilder().append(url)
        sb.append(instanceTag)
        return sb.toString()
    }


    override fun loadUrl(url: String) {
        openUrl(url, null)
    }



    fun displayUrl(pageUrl: String?): String? {
        if (isOfflineMht(pageUrl)) {
            return if (!fileUrl.isNullOrEmpty()) fileUrl else offlineUrlFor(pageUrl)
        }
        return pageUrl
    }

    override fun onCheckIsTextEditor(): Boolean {
        try {
            return super.onCheckIsTextEditor()
        } catch (_: Throwable) {
            return true
        }
    }

    override fun onCreateInputConnection(editorInfo: EditorInfo?): InputConnection? {
        var inputConnectionOnCreateInputConnection: InputConnection?
        try {
            inputConnectionOnCreateInputConnection = super.onCreateInputConnection(editorInfo)
        } catch (_: Exception) {
            inputConnectionOnCreateInputConnection = null
        }
        // the keyboard's action key stays what the page asks for (2026-11-28; before, every field got "Search"): a
        // user name field followed by a password field gets Next, which moves to the password field, and the last
        // field Go / Done, which sends the form. Incognito: the keyboard does not learn what is typed.
        if (editorInfo != null && isSecretLocked()) {
            editorInfo.imeOptions = editorInfo.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        return inputConnectionOnCreateInputConnection
    }

    public override fun onDetachedFromWindow() {
        anim.pageAnimator?.let { pageAnimator ->
            pageAnimator.cancel()
            anim.pageAnimator = null
        }
        super.onDetachedFromWindow()
    }

    public override fun onDraw(canvas: Canvas) {
        val edgePaint = this.shade.edgePaint
        val shadePaint = this.shade.shadePaint
        if (!alive || detached) {
            return
        }
        if (startHost != null) {
            // the site under the start page is not drawn
            placeStartHost()
            return
        }
        inOnDraw = true
        val webSslView: WebSslView? = if (errors.sslShown) errors.sslView else null
        if (errors.sslShown && webSslView != null) {
            webSslView.translationY = getScrollY().toFloat()
        }
        val webCrashView: WebCrashView? = if (errors.crashShown) errors.crashView else null
        if (errors.crashShown && webCrashView != null) {
            webCrashView.translationY = getScrollY().toFloat()
        }
        netErrorView?.translationY = getScrollY().toFloat()
        if (shadePaint == null || edgePaint == null) {
            if ((shade.drawBackdrop || fillBackground) && !coversPage()) {
                canvas.drawColor(if (AppState.darkWeb) 0xFF000000.toInt() else -1)
            }
            super.onDraw(canvas)
            inOnDraw = false
            return
        }
        if (this.swipeOffset <= 0.0f) {
            if ((shade.drawBackdrop || fillBackground) && !coversPage()) {
                canvas.drawColor(if (AppState.darkWeb) 0xFF000000.toInt() else -1)
            }
            super.onDraw(canvas)
            inOnDraw = false
            return
        }
        if (coversPage()) {
            super.onDraw(canvas)
            inOnDraw = false
            return
        }
        if (shade.shadeAlpha == 0) {
            inOnDraw = false
            return
        }
        val width = getWidth()
        if (width != 0) {
            val right = width.toFloat()
            if (this.swipeOffset < right) {
                val height = getHeight()
                val scrollX = getScrollX()
                val scrollY = getScrollY()
                val scrollXF = scrollX.toFloat()
                val scrollYF = scrollY.toFloat()
                canvas.translate(scrollXF, scrollYF)
                val swipeOffset = this.swipeOffset
                val paint = shadePaint
                if (layoutRtl) {
                    val bottom = height.toFloat()
                    canvas.drawRect(0.0f, 0.0f, swipeOffset, bottom, paint)
                    val dx = this.swipeOffset - right
                    canvas.translate(dx - scrollXF, -scrollY.toFloat())
                    super.onDraw(canvas)
                    canvas.translate(scrollXF - dx, scrollYF)
                    canvas.drawRect(this.swipeOffset, 0.0f, right, bottom, edgePaint)
                } else {
                    val pageBottom = height.toFloat()
                    canvas.drawRect(swipeOffset, 0.0f, right, pageBottom, paint)
                    val offset = this.swipeOffset
                    canvas.translate(offset - scrollXF, -scrollY.toFloat())
                    super.onDraw(canvas)
                    canvas.translate(scrollXF - offset, scrollYF)
                    canvas.drawRect(0.0f, 0.0f, this.swipeOffset, pageBottom, edgePaint)
                }
                inOnDraw = false
                return
            }
        }
        inOnDraw = false
    }

    public override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
        overScrollX = clampedX
        overScrollY = clampedY
        super.onOverScrolled(scrollX, scrollY, clampedX, clampedY)
    }

    override fun onPause() {
        if (!alive || lifeState == 2) {
            return
        }
        resumedFromPause = false
        lifeState = 2
        shade.drawBackdropOnce = ColorUtil.isDarkBars(startPage)
        fillBackground = !coversPage()
        backPlay = false
        backPlayHeld = false
        ensureWebViewClient()
        super.onPause()
        applied.darkModeState = isDarkMode()
        applied.darkHomeState = BrowserSettings.darkHome.value
        applied.startPageState = startPage
    }

    override fun onResume() {
        val lifeState = if (!alive) 0 else this.lifeState
        if (!alive || lifeState == 1) {
            return
        }
        resumedFromPause = lifeState == 2
        this.lifeState = 1
        applyRendererPriority() // the memory mode may have changed in the settings meanwhile
        styling.styleRetries = 0
        styling.styleRunning = false
        swipeOffset = 0.0f
        shade.shadeAlpha = 0
        shade.drawBackdropOnce = ColorUtil.isDarkBars(startPage)
        fillBackground = !coversPage()
        backNav.backTab = false
        backNav.backFrame = null
        backNav.backUrlValue = null
        backNav.backHost = null
        backPlay = false
        backPlayHeld = false
        super.onResume()
        MainApp.resumeWebTimers(getContext(), this)
        val handler = uiHandler ?: return
        handler.post { pageSetupTask() }
    }

    public override fun onScrollChanged(scrollX: Int, scrollY: Int, oldScrollX: Int, oldScrollY: Int) {
        hasScrolled = true
        scrollTop = scrollY
        placeStartHost()
        super.onScrollChanged(scrollX, scrollY, oldScrollX, oldScrollY)
        viewListener?.onProgress(scrollY)
    }

    override fun onTouchEvent(motionEvent: MotionEvent?): Boolean {
        if (motionEvent != null) { stuckScroll.trackStuckScroll(motionEvent); doubleTap.track(motionEvent) }
        if (swipeOffset > 0.0f) {
            return super.onTouchEvent(motionEvent)
        }
        if (motionEvent == null) {
            return false
        }
        val actionMasked = motionEvent.actionMasked
        var handled = false
        if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            multiTouch = true
        } else if (actionMasked == MotionEvent.ACTION_DOWN || actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
            multiTouch = false
        }
        if (multiTouch) {
            return super.onTouchEvent(motionEvent)
        }
        val y = Math.round(motionEvent.y)
        trackFinger(motionEvent)
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            this.touchOffsetY = 0
            barsMovedPage = false
            downY = y
            downX = motionEvent.x
            pastSlop = false
            sideways = false
            if (BrowserSettings.showStatus.value) {
                pullAllowed = true
            } else {
                pullAllowed = y > MainApp.dp16
            }
        }
        if (actionMasked == MotionEvent.ACTION_DOWN) pullHeld = false
        if (pullAllowed && ZoneSettings.pullRefresh.value) {
            val canPull = !hasScrolled && pageState == 1
            val webViewListener: WebViewListener? = if ((canPull || overScrollY)) viewListener else null
            if ((canPull || overScrollY) && webViewListener != null && webViewListener.canPull() && ((canPull || scrollTop == 0) && webViewListener.onPull(
                    motionEvent.x,
                    y.toFloat(),
                    actionMasked
                ))) {
                pullHeld = true
                motionEvent.action = 3
                return super.onTouchEvent(motionEvent)
            }
            if (pullHeld && actionMasked == MotionEvent.ACTION_MOVE) {
                // the pull was pushed back up past where it started (2026-12-10, owner: the page only scrolled again
                // after lifting the finger): the page takes the same finger from here, as if it had just touched down
                pullHeld = false
                pullAllowed = false
                val down = MotionEvent.obtain(motionEvent)
                down.action = MotionEvent.ACTION_DOWN
                super.onTouchEvent(down)
                down.recycle()
                touchOffsetY = 0
                touchY = y
                startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL)
                return true
            }
        }
        val motionEventObtain = MotionEvent.obtain(motionEvent)
        motionEventObtain.offsetLocation(0.0f, this.touchOffsetY.toFloat())
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            handled = super.onTouchEvent(motionEventObtain)
            touchY = y
            pageDownY = motionEventObtain.y
            pageSawMove = false
            startNestedScroll(ViewCompat.SCROLL_AXIS_VERTICAL)
        } else if (actionMasked == MotionEvent.ACTION_UP) {
            // The bars took the whole move (a short flick): the page saw a finger that hardly moved and would take the
            // lift as a tap, opening a link or a picture under it (2026-12-11). It is a swipe, so the page gets a cancel.
            if (barsMovedPage && !pageSawMove) motionEventObtain.action = MotionEvent.ACTION_CANCEL
            val result = super.onTouchEvent(motionEventObtain)
            stopNestedScroll()
            pullAllowed = false
            handled = result
        } else if (actionMasked == MotionEvent.ACTION_MOVE) {
            var dy = touchY - y
            val scrollConsumed = touchLocation2
            val touchLocation = this.touchLocation
            // Browser bars: when the page container moves with the top bar, the WebView must see the
            // finger in its own coordinates (a finger moving together with the page did not move over the content),
            // and only our last position takes the page's movement into account, so the bars keep getting the
            // finger's real travel. The old pattern also shifted the WebView's event, which made it scroll on top of
            // the page moving: the page jumped while the bars slid.
            val barMode = barScroll() != null
            var pageMoved = 0
            if (!pastSlop) {
                val across = kotlin.math.abs(motionEvent.x - downX)
                val along = kotlin.math.abs(y - downY).toFloat()
                if (along > barSlop || across > barSlop) {
                    pastSlop = true
                    sideways = across > along
                }
            }
            val barsTake = !barMode || (pastSlop && !sideways)
            if (barsTake && dispatchNestedPreScroll(0, dy, scrollConsumed, touchLocation)) {
                dy -= scrollConsumed[1]
                val offsetY = touchLocation[1]
                touchY = y - offsetY
                if (barMode) {
                    pageMoved = offsetY
                    if (offsetY != 0) barsMovedPage = true
                } else {
                    motionEventObtain.offsetLocation(0.0f, -offsetY.toFloat())
                    this.touchOffsetY += touchLocation[1]
                }
            }
            // "last" follows the finger even while nothing is consumed, so the bars get only the latest distance and
            // see the direction change when the finger turns back.
            if (barMode) touchY = y - pageMoved
            // The page has just moved by [pageMoved] with the bars, but this event was measured before: give the WebView
            // the finger where it is over the moved page. Without it the WebView lagged one event behind the page, so
            // the content jumped ahead when the bars started sliding and stalled when they stopped (owner 2026-12-11,
            // tab bar at the top, where the page follows the top bar). Only this event: the next one is measured after.
            if (barMode && pageMoved != 0) motionEventObtain.offsetLocation(0.0f, -pageMoved.toFloat())
            if (!pageSawMove && kotlin.math.abs(motionEventObtain.y - pageDownY) > barSlop) pageSawMove = true
            handled = super.onTouchEvent(motionEventObtain)
            if (barsTake && dispatchNestedScroll(0, touchLocation[1], 0, dy, touchLocation)) {
                if (barMode) {
                    touchY -= touchLocation[1]
                } else {
                    motionEventObtain.offsetLocation(0.0f, touchLocation[1].toFloat())
                    val touchOffsetY = this.touchOffsetY
                    val consumed = touchLocation[1]
                    this.touchOffsetY = touchOffsetY + consumed
                    touchY -= consumed
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            val result = super.onTouchEvent(motionEventObtain)
            stopNestedScroll()
            pullAllowed = false
            handled = result
        }
        motionEventObtain.recycle()
        return handled
    }

    /** Locked-page detection. */
    val stuckScroll = PageStuckScroll(this)

    private val doubleTap = PageDoubleTap(this)




    public override fun onWindowVisibilityChanged(visibility: Int) {
        if (backPlay && visibility == View.GONE) {
            backPlayHeld = true
        } else {
            backPlayHeld = false
            super.onWindowVisibilityChanged(visibility)
        }
    }


    override fun post(action: Runnable?): Boolean {
        if (alive) {
            return super.post(action)
        }
        return false
    }

    override fun postDelayed(action: Runnable?, delayMillis: Long): Boolean {
        if (alive) {
            return super.postDelayed(action, delayMillis)
        }
        return false
    }

    fun resetSwipeShade() {
        if (java.lang.Float.compare(swipeOffset, 0.0f) == 0) {
            return
        }
        swipeOffset = 0.0f
        shade.shadeAlpha = 0
        invalidate()
    }


    override fun reload() {
        // the start page reads its favourites and news again (a pull down on the news page, the reload button)
        startHost?.let { host ->
            host.reloadNow()
            post { if (alive && trail.shown) webViewClient.onPageFinished(this, START_URL) }
            return
        }
        if (alive) {
            loading = true
            styling.overlayUrl = null
            webDestroy?.paused = true
            super.reload()
        }
    }






    fun setBackPlay(backPlay: Boolean) {
        if (this.backPlay != backPlay) {
            this.backPlay = backPlay
            if (backPlay) {
                backPlayHeld = false
            } else if (backPlayHeld) {
                backPlayHeld = false
                super.onWindowVisibilityChanged(View.GONE)
            }
        }
    }






    /** Switched to mobile from the menu while desktop for all tabs is on: this tab stays mobile (2026-11-27). */
    var mobileChosen: Boolean = false







    fun setHasSetting(hasSetting: Boolean) {
        this.hasSetting = hasSetting
    }



    fun setJsAdded(jsAdded: Boolean) {
        this.jsAdded = jsAdded
    }


    override fun setNestedScrollingEnabled(enabled: Boolean) {
        val nestedScrollingChildHelper = scrollHelper ?: return
        nestedScrollingChildHelper.setNestedScrollingEnabled(enabled)
    }




    fun setPageState(pageState: Int) {
        if (pageState > this.pageState) {
            this.pageState = pageState
        }
    }

    /**
     * The renderer's priority from the memory mode ([ch.opumlabs.opumbrowser.pref.store.MemoryPlan.yieldRenderer]): kept
     * important while the browser is on screen, and let go before the app when it is out of sight, if the mode allows.
     * The pages share one renderer process, so it is set on every page alike.
     */
    fun applyRendererPriority() {
        try {
            setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, ch.opumlabs.opumbrowser.pref.store.MemoryPlan.yieldRenderer())
        } catch (e: Exception) {
            AppLog.skipped("WebNestView.applyRendererPriority", e)
        }
    }











    override fun setVisibility(visibility: Int) {
        val parent: ViewParent? = if (!visibilityChanged && visibility == View.VISIBLE && getVisibility() != View.VISIBLE) getParent() else null
        if (!visibilityChanged && visibility == View.VISIBLE && getVisibility() != View.VISIBLE && parent != null && (parent is WebNestFrame)) {
            val webNestFrame = parent
            if (!webNestFrame.visibilityChanged) {
                webNestFrame.visibilityChanged = true
                webNestFrame.uiHandler?.post { webNestFrame.forceRelayoutTask() }
            }
        }
        super.setVisibility(visibility)
    }

    fun setWebDestroy(mainWebDestroy: MainWebDestroy?) {
        webDestroy = mainWebDestroy
    }


    /** Scroll position to bring back once this page has loaded again (it was released to save memory, 2026-11-21). */
    var restoreScrollX: Int = 0
    var restoreScrollY: Int = 0

    /**
     * The page finished loading: scrolls back to [restoreScrollY] / [restoreScrollX], once. Pages that grow while
     * loading images get a few more tries; a scroll by the user in between stops them.
     */
    fun restoreScrollIfPending() {
        if (restoreScrollY <= 0 && restoreScrollX <= 0) return
        val url = getUrl()
        if (url.isNullOrEmpty() || url == "about:blank") return
        val x = restoreScrollX
        val y = restoreScrollY
        restoreScrollX = 0
        restoreScrollY = 0
        var last = -1
        var stopped = false
        for (delay in longArrayOf(0L, 300L, 800L, 1600L)) {
            postDelayed({
                if (stopped || !alive || detached) return@postDelayed
                if (last >= 0 && scrollY != last) { stopped = true; return@postDelayed } // the user scrolled
                if (scrollY >= y) { stopped = true; return@postDelayed }
                scrollTo(x, y)
                last = scrollY
            }, delay)
        }
    }

    override fun setWebViewClient(webViewClient: WebViewClient) {
        var webViewClient = webViewClient
        super.setWebViewClient(webViewClient)
        clientSet = true
    }


    override fun startNestedScroll(axes: Int): Boolean {
        if (barScroll() != null) return true
        val nestedScrollingChildHelper = scrollHelper ?: return false
        return nestedScrollingChildHelper.startNestedScroll(axes, ViewCompat.TYPE_TOUCH)
    }

    override fun stopNestedScroll() {
        barScroll()?.let { bars ->
            bars.stop(liftSpeedY)
            liftSpeedY = 0f
            return
        }
        val nestedScrollingChildHelper = scrollHelper ?: return
        nestedScrollingChildHelper.stopNestedScroll(ViewCompat.TYPE_TOUCH)
    }

    fun isNotLive(): Boolean {
        return !alive || detached || backNav.backTab || blank.blankPending || !blank.blankPageUrl.isNullOrEmpty()
    }


    fun isOverScrolled(): Boolean {
        return overScrollX && !overScrollY
    }

    fun coversPage(): Boolean {
        return startPage || errors.sslShown || errors.crashShown || netErrorView != null
    }

    fun openUrl(rawUrl: String?, blobPageUrl: String?) {
        if (!alive) return
        if (rawUrl == START_URL) {
            showHome()
            return
        }
        if (!openFromStart(rawUrl, blobPageUrl)) return
        // tracking parameters ($removeparam rules of the filter lists) are removed before the page is loaded
        val pageUrl = ch.opumlabs.opumbrowser.web.filter.UboFilter.cleanAddress(getContext(), rawUrl) ?: rawUrl
        val found: Boolean
        if (alive) {
            var gpcOn = true
            loading = true
            var map: HashMap<String, String>? = null
            styling.overlayUrl = null
            googleSearch = false
            val context = getContext()
            var offlinePath = offlinePathFor(context, pageUrl)
            if (DataBookLink.instance(context).hasPage(offlinePath)) {
                offlineUrl = offlinePath
                runInBackground(loadHtmlTask())
                return
            }
            webDestroy?.paused = true
            MainApp.applyCookieSetting(context)
            if (offlinePath != null && offlinePath.startsWith("chrome://crash")) {
                offlinePath = "about:blank"
            }
            val dnt = SecretSettings.secureDnt.value
            if (dnt == 1) {
                found = true
            } else {
                found = if (dnt == 2) SyncSettings.secretMode.value else false
            }
            if (found) {
                map = HashMap()
                map.put("DNT", "1")
            }
            val gpc = SecretSettings.secureGpc.value
            if (gpc != 1) {
                gpcOn = if (gpc == 2) SyncSettings.secretMode.value else false
            }
            if (gpcOn) {
                if (map == null) {
                    map = HashMap()
                }
                map.put("Sec-GPC", "1")
            }
            if (PdfSettings.saveData.value) {
                if (map == null) {
                    map = HashMap()
                }
                map.put("Save-Data", "on")
            }
            if (!blobPageUrl.isNullOrEmpty() && !blobPageUrl.startsWith("file:///")) {
                if (map == null) {
                    map = HashMap()
                }
                map.put("referer", blobPageUrl)
            }
            pendingLoadUrl = offlinePath
            pendingLoadHeaders = map
            val handler = uiHandler ?: return
            handler.post { loadPendingUrlTask() }
        }
    }

    fun restoreState(blankUrl: String?, stateItem: StateItem?) {
        if (CrashGuard.takeSafeStart()) {
            // the app crashed twice right after starting: show the start page instead of the page that was open
            ch.opumlabs.opumbrowser.main.MainUtil.showToast(context, ch.opumlabs.opumbrowser.R.string.safe_start_note)
            openUrl(START_URL, null)
            return
        }
        val pages: ArrayList<WebNestFrame.PageItem?>?
        val bundle: Bundle?
        if (stateItem != null) {
            bundle = stateItem.bundle
            pages = stateItem.pages
        } else {
            pages = null
            bundle = null
        }
        if (!pages.isNullOrEmpty()) {
            val parent = getParent()
            if (parent is WebNestFrame) {
                parent.restorePage(this, pages)
            }
        }
        if (bundle != null) {
            try {
                val webBackForwardListRestoreState = restoreState(bundle)
                val currentItem: WebHistoryItem? = if (webBackForwardListRestoreState != null) webBackForwardListRestoreState.currentItem else null
                if (webBackForwardListRestoreState != null && currentItem != null && !currentItem.getUrl().isNullOrEmpty()) {
                    // where the start pages sat between the restored sites
                    trail.load(bundle.getIntArray(START_TRAIL_KEY))
                    trail.restored(webBackForwardListRestoreState.currentIndex)
                    return
                }
            } catch (e: Exception) {
                AppLog.skipped("WebNestView.restoreState", e)
            }
        }
        openUrl(blankUrl, null)
    }


    companion object {
        @JvmStatic
        fun isOtherDownUrl(downUrl: String?, pageUrl: String?): Boolean {
            val samePrefix: Boolean
            if (MainUtil.sameObject(downUrl, pageUrl)) {
                return false
            }
            val length = if (downUrl != null) downUrl.length else 0
            val pageLength = if (downUrl != null && length != 0 && pageUrl != null) pageUrl.length else 0
            if (downUrl != null && length != 0 && pageUrl != null && pageLength != 0) {
                if (length < pageLength) {
                    if (pageUrl.startsWith("#", length)) {
                        samePrefix = pageUrl.startsWith(downUrl)
                        return !samePrefix
                    }
                } else if (pageLength < length && downUrl.startsWith("#", pageLength)) {
                    samePrefix = downUrl.startsWith(pageUrl)
                    return !samePrefix
                }
            }
            return true
        }
    }
}
