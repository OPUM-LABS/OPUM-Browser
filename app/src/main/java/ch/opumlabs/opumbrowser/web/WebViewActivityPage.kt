package ch.opumlabs.opumbrowser.web

import android.graphics.Bitmap
import android.os.Handler
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.MarginLayoutParams
import android.webkit.WebView
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.loadScripts
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.setIcon
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.scrollArticle
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.handleDownloadLink
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.shouldOpenInNewTab
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalPageJs
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomInsetTotal
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasBottomTitle
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlExtract.hasKnownScheme
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isXLoginPage
import ch.opumlabs.opumbrowser.main.UrlUtil.matchesNativeHost
import ch.opumlabs.opumbrowser.main.UrlUtil.shortHostOf
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.WebData.chromeVersion
import ch.opumlabs.opumbrowser.main.WebData.clearBrowsingData
import ch.opumlabs.opumbrowser.main.WebData.initUserAgent
import ch.opumlabs.opumbrowser.main.WebData.needsDesktopUa
import ch.opumlabs.opumbrowser.main.WebData.resetTextSizePref
import ch.opumlabs.opumbrowser.main.WebData.setUserAgent
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pull.MyPullView
import ch.opumlabs.opumbrowser.script.Script
import ch.opumlabs.opumbrowser.script.Script.Companion.buildScript
import ch.opumlabs.opumbrowser.script.ScriptCache
import ch.opumlabs.opumbrowser.script.ScriptId
import ch.opumlabs.opumbrowser.ui.browser.BarScroll
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.applyDarkSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.pauseMedia
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.pauseWebView
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.scriptMatches
import java.lang.Exception
import java.net.URLDecoder
import java.util.ArrayList
import kotlin.math.max

/*
 * The browser activity's page functions, moved out of `WebViewActivity` as
 * extension functions with unchanged bodies (grouped by the feature fields they use). The state still lives in
 * the activity; later sweeps move it into holders and give these functions real names.
 */

/**
 * Injects the enabled userscripts matching the current url: true for "document-end" (or unset) scripts,
 * false for "document-start". The matching script list is cached per url in the ScriptCache (Mb).
 */
fun WebViewActivity.injectUserScripts(atEnd: Boolean) {
    if (!PdfSettings.userScript.value) {
        return
    }
    val url = pageState.pageUrl
    currentPage?.scriptsRun?.pageAt(pageState.pageHost)
    val cache = miscState.scriptCache
    var scripts: Array<Script?>? = null
    if (cache != null) {
        synchronized(cache) {
            scripts = if (url.isNullOrEmpty()) null else cache.scriptsByUrl[url]
        }
        if (scripts == null) {
            var ids: Array<ScriptId>? = null
            try {
                val all = cache.criteriaList
                if (!url.isNullOrEmpty() && all != null && all.isNotEmpty()) {
                    var matched: ArrayList<ScriptId>? = null
                    for (criteria in all) {
                        if (scriptMatches(criteria, url)) {
                            if (matched == null) {
                                matched = ArrayList()
                            }
                            matched.add(criteria)
                        }
                    }
                    if (!matched.isNullOrEmpty()) {
                        ids = matched.toTypedArray()
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityPage.injectUserScripts", e)
            }
            val loaded = if (ids == null) null else DbBookScript.loadScripts(this, ids, true)
            scripts = if (loaded == null) arrayOfNulls<Script>(0) else loaded
            synchronized(cache) {
                if (!url.isNullOrEmpty()) {
                    cache.scriptsByUrl.put(url, scripts)
                }
            }
        }
    }
    if (scripts == null || scripts.isEmpty()) {
        return
    }
    for (script in scripts) {
        if (script == null) {
            continue
        }
        val runAt = script.runAt
        val inject =
            if (atEnd) (runAt.isNullOrEmpty() || "document-end" == runAt) else ("document-start" == runAt)
        if (inject) {
            currentPage?.scriptsRun?.ran(script.name, script.namespace, pageState.pageHost)
            evalJs(currentPage, buildScript(script, miscState.scriptCacheUrl), true)
        }
    }
}

fun WebViewActivity.dragPrevPage(pageX: kotlin.Float) {
    val webNestFrame = tabsState.currentFrame
    if (webNestFrame == null || this.currentPage == null) {
        return
    }
    try {
        (tabsState.currentFrame?.pageItemAt(webNestFrame.pageIndex - 1))?.let { pageItem ->
            val page = pageItem.webNestView
            val currentPage = this.currentPage
            dialogsState.swipePage = currentPage
            currentPage?.pageX = pageX
            if (page == null || page.visibility == View.VISIBLE) {
                return
            }
            if (!page.blank.blankPageUrl.isNullOrEmpty()) {
                page.setBackgroundColor(0)
            }
            page.setVisibility(View.VISIBLE)
            attachAnimListener(page)
        }
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityPage.dragPrevPage", e)
    }
}

fun WebViewActivity.resumePausedPage() {
    if (pagePaused) {
        pagePaused = false
        currentPage?.onResume()
    }
}

fun WebViewActivity.resolvePageLink(url: String?): String? {
    if (isGoogleUserContent(url)) {
        return url
    }
    val currentPage = this.currentPage ?: return pageState.pageUrl
    val videoPage = currentPage.videoPageUrl(currentPage.videoIndex(url))
    return if (!videoPage.isNullOrEmpty()) videoPage else pageState.pageUrl
}

fun WebViewActivity.pageScroll(up: kotlin.Boolean, smooth: kotlin.Boolean): kotlin.Boolean {
    // the article in front, not the page it lies over
    PageStick.openReader(this)?.let { it.scrollArticle(up, smooth); return true }
    var barThreshold: Int = 0
    var scrollThreshold: Int = 0
    val webPage = this.currentPage
    if (webPage != null && videoFrame == null) {
        if (webPage.coversPage()) {
            if (ZtwoSettings.newsUse.value && onStartPage) {
                this.currentPage?.startHost?.model?.pageScroll(up)
                if (!up) {
                    this.barsState.barScroll?.let { barScroll ->
                        barScroll.setExpanded(false)
                        return true
                    }
                } else if (smooth == true && this.barsState.barScroll != null) {
                    this.barsState.barScroll?.setExpanded(true)
                    return true
                }
            }
        } else if (ZtwoSettings.scrollAnim.value) {
            val currentPage = this.currentPage
            if ((up == true)) {
                currentPage?.pageUp(smooth)
                val bars: BarScroll? = if (smooth) this.barsState.barScroll else null
                if (smooth && bars != null) {
                    bars.setExpanded(true)
                    return true
                }
            } else {
                currentPage?.pageDown(smooth)
                this.barsState.barScroll?.let { bars ->
                    bars.setExpanded(false)
                    return true
                }
            }
        } else {
            val page = webPage
            if ((smooth == true)) {
                if ((up == true)) {
                    if (page.scrollY > 0) {
                        this.currentPage?.scrollTo(0, 0)
                    }
                    this.barsState.barScroll?.let { bars ->
                        bars.setExpanded(true)
                        return true
                    }
                } else {
                    val maxScrollY =
                        page.computeVerticalScrollRange() - pageVisibleHeight()
                    if (maxScrollY > page.scrollY) {
                        this.currentPage?.scrollTo(0, maxScrollY)
                    }
                    this.barsState.barScroll?.let { bars ->
                        bars.setExpanded(false)
                        return true
                    }
                }
            } else if ((up == true)) {
                val scrollY = page.scrollY
                var step = pageVisibleHeight()
                val scrollThreshold = if (pageState.barOffset == 0) (MainApp.dp8 * 15) else 0
                if (pageState.barOffset == 0 && step > scrollThreshold) {
                    step -= scrollThreshold
                }
                var index = scrollY - step
                if (index < 0) {
                    index = 0
                }
                if (index < scrollY) {
                    this.currentPage?.scrollTo(0, index)
                }
                val bars: BarScroll? = if ((smooth == true)) this.barsState.barScroll else null
                if ((smooth == true) && bars != null) {
                    bars.setExpanded(true)
                    return true
                }
            } else {
                val currentY = page.scrollY
                var step = pageVisibleHeight()
                val barThreshold = if (pageState.barOffset == 0) (MainApp.dp8 * 15) else 0
                if (pageState.barOffset == 0 && step > barThreshold) {
                    step -= barThreshold
                }
                var targetY = currentY + step
                val maxScrollY = page.computeVerticalScrollRange() - step
                if (targetY > maxScrollY) {
                    targetY = maxScrollY
                }
                if (targetY > currentY) {
                    this.currentPage?.scrollTo(0, targetY)
                }
                this.barsState.barScroll?.setExpanded(false)
            }
        }
        return true
    }
    return false
}

fun WebViewActivity.pageCanGoForward(): kotlin.Boolean {
    var canGoForwardCache = pageState.canGoForwardCache
    if (canGoForwardCache == 0) {
        val currentPage = this.currentPage ?: return false
        if (currentPage.canGoForward()) {
            pageState.canGoForwardCache = 1
            canGoForwardCache = 1
        } else {
            canGoForwardCache = 2
            pageState.canGoForwardCache = 2
        }
    }
    return canGoForwardCache == 1
}

fun WebViewActivity.pageCanGoBack(): kotlin.Boolean {
    var canGoBackCache = pageState.canGoBackCache
    if (canGoBackCache == 0) {
        val currentPage = this.currentPage ?: return false
        if (currentPage.canGoBack()) {
            pageState.canGoBackCache = 1
            canGoBackCache = 1
        } else {
            canGoBackCache = 2
            pageState.canGoBackCache = 2
        }
    }
    return canGoBackCache == 1
}

fun WebViewActivity.createPageViews() {
    if (pageState.pullView != null || webCoord == null) {
        return
    }
    pauseWebDestroy()
    val currentPage = WebNestView(this)
    this.currentPage = currentPage
    attachWebDestroy(currentPage)
    currentPage.startPage = onStartPage
    currentPage.applyDeskMode(pageState.deskModeStart)
    val webNestFrame = WebNestFrame(this)
    tabsState.currentFrame = webNestFrame
    webNestFrame.setDarkBars(onStartPage)
    // just switched to this space: its open tab shows how it looked until its page has loaded
    if (!SyncSettings.secretMode.value) {
        SpaceCover.showOnStart(webNestFrame, ch.opumlabs.opumbrowser.pref.store.Workspaces.currentNumber(), ch.opumlabs.opumbrowser.pref.PrefSync.normalIndex)
    }
    val currentFrame = tabsState.currentFrame
    val page = this.currentPage
    currentFrame?.addPage(page, 0, 0)
}

fun WebViewActivity.applyPageLayout() {
    var followsTopBar: kotlin.Boolean
    if (pageLayout != null) {
        val topBarHeight = ScreenUtil.topBarHeight()
        var topMargin = 0
        val pageTopMargin = if (BrowserSettings.fixTop.value) topBarHeight else 0
        val pageBottomMargin = if (BrowserSettings.fixBot.value) ScreenUtil.bottomInsetTotal() else 0
        if (pageLayout != null) {
            if (BrowserSettings.fixTop.value) {
                followsTopBar = false
            } else {
                followsTopBar = true
                val tabBar = if (!ScreenUtil.hasBottomTitle()) BrowserSettings.tabBar.value else 0
                if (!ScreenUtil.hasBottomTitle() && tabBar != 1 && tabBar != 2) {
                    followsTopBar = false
                }
            }
            if (pageState.pageTopMargin != pageTopMargin || pageState.pageBottomMargin != pageBottomMargin || pageState.pageFollowsSet != followsTopBar) {
                pageState.pageTopMargin = pageTopMargin
                pageState.pageBottomMargin = pageBottomMargin
                pageState.pageFollowsSet = followsTopBar
                val params = pageLayout?.layoutParams as android.widget.FrameLayout.LayoutParams?
                if (params != null) {
                    val webNestLayout = pageLayout
                    // The page follows the top bar's bottom edge (was the MyBehaviorWebTop coordinator behaviour).
                    barsState.pageFollowsTopBar = followsTopBar
                    if (followsTopBar) {
                        pageState.pushBars?.run()
                    } else {
                        webNestLayout?.translationY = 0.0f
                    }
                    (params as MarginLayoutParams).topMargin = pageTopMargin
                    (params as MarginLayoutParams).bottomMargin = pageBottomMargin
                    pageLayout?.requestLayout()
                }
            }
        }
        this.currentPage?.let { currentPage ->
            currentPage.errors.sslView?.applyPadding()
            currentPage.errors.crashView?.applyPadding()
        }
        this.floatingState.scrollBar?.let { scrollBar ->
            // the scroll bar stays between the top bar and the bottom bar, also when the bars hide while scrolling
            // (it used the page's bottom margin, which is 0 then, and ran behind the bottom bar) (2026-11-19)
            scrollBar.topInset = topBarHeight
            scrollBar.bottomInset = ScreenUtil.bottomInsetTotal()
        }
        val progressBar = pageState.progressBar
        val layoutParams = floatingState.overlays?.params(progressBar)
        if (progressBar == null || layoutParams == null) {
            return
        }
        if (!BrowserSettings.showStatus.value && ScreenUtil.topBarHeight() == 0) {
            topMargin = MainApp.dp4 / 2
        }
        if (layoutParams.topMargin == topMargin) {
            return
        }
        layoutParams.topMargin = topMargin
        floatingState.overlays?.relayout(progressBar)
    }
}

fun WebViewActivity.syncJsBridge(webView: WebView?, url: String?) {
    if (webView != null) {
        if (webView !is WebNestView) {
            webView.post { syncJsBridgeTask(this, view = webView, url = url) }
            return
        }
        val jsBridgePage = webView
        val isHttp = isHttpUrl(url)
        val jsAdded = jsBridgePage.jsAdded
        if (isHttp) {
            if (jsAdded) {
                jsBridgePage.setJsAdded(false)
                translateState.langCheckRunning = false
                pageState.jsBridgePage = jsBridgePage
                jsBridgePage.post { jsBridgeRemove(this) }
                return
            }
            return
        }
        if (jsAdded) {
            return
        }
        jsBridgePage.setJsAdded(true)
        translateState.langCheckRunning = false
        pageState.jsBridgePage = jsBridgePage
        jsBridgePage.post { jsBridgeAdd(this) }
    }
}

fun WebViewActivity.isShowingStartPage(): kotlin.Boolean {
    val currentPage = this.currentPage ?: return false
    if (onStartPage) {
        return true
    }
    return START_URL == currentPage.url
}

fun WebViewActivity.restartBrowser() {
    if (pageState.browserRestartRequested) {
        return
    }
    pageState.browserRestartRequested = true
    if (webCoord == null) {
        return
    }
    if (videoState.backPlayOn) {
        clearBackPlay(true)
        val page: WebNestView? = if (isPaused) currentPage else null
        if (isPaused && page != null) {
            page.setBackPlay(false)
            pauseWebView(currentPage)
        }
    }
    if (SyncSettings.secretMode.value) {
        runInBackground { restartWithUrlTask(this) }
        return
    }
    if (SecretSettings.keepLogin.value) {
        runInBackground { restartWithUrlTask(this) }
    } else {
        clearBrowsingData(mainHandler, restartClearAuth(this))
    }
}

fun WebViewActivity.removeLoadView() {
    val webLoadView = pageState.loadView ?: return
    webLoadView.release()
    pageState.loadView = null
}

fun WebViewActivity.pageThemeColor(): Int {
    val currentPage = this.currentPage
    val themeHead = BrowserSettings.headMode()
    if (themeHead == 0) {
        return 0
    }
    if (themeHead == 2) {
        val headColor = PrefWeb.headColor
        if (headColor != 0) {
            return headColor
        }
        WebData.resetTextSizePref()
        return PrefWeb.headColor
    }
    if (onStartPage || currentPage == null) {
        return 0
    }
    if (!currentPage.blank.blankPending) {
        return currentPage.themeColor
    }
    currentPage.setBarColors(barsState.themeColor, miscState.themeLight)
    return barsState.themeColor
}

/** The top bar's colour: the page's, or the bottom bar's while the top bar sits at the bottom (in that bar's frame). */
fun WebViewActivity.topBarColor(): Int = if (PdfSettings.topToBottom.value) ColorUtil.bottomBarColor() else pageThemeColor()

/** The lighter tint that goes with [topBarColor]. */
fun WebViewActivity.topBarLight(): Int = if (PdfSettings.topToBottom.value) ColorUtil.bottomBarLight() else pageThemeLight()

fun WebViewActivity.pageAreaWidth(): Int {
    pageLayout?.let { webNestLayout ->
        return webNestLayout.width
    }
    pageState.webBody?.let { webBody ->
        return webBody.rectWidth
    }
    return 0
}

fun WebViewActivity.applyPageScripts(force: kotlin.Boolean) {
    val onStartPage = this.onStartPage
    if (onStartPage) return
    val page = currentPage ?: return
    if (!force) {
        if (BrowserSettings.adsBlock.value || TtsSettings.checkOver.value != 0) {
            runInBackground(Runnable { pageAdScripts(this) })
            return
        }
        return
    }
    val progressBar = pageState.progressBar
    if (progressBar != null && !progressBar.drawSkipped) {
        return
    }
    if (!onStartPage && BrowserSettings.adsBlock.value) {
        page.blocking.setAdsRunning(true)
    }
    runInBackground(applyPageScriptsTask(this))
}

fun WebViewActivity.pausePage() {
    pagePaused = true
    finishActionMode()
    currentPage?.pauseOnce()
}

fun WebViewActivity.grantSitePermission(requestCode: Int) {
    if (requestCode != 24) {
        permissionState.grantAllowed(permissionState.permissionRequest2)
    } else if (permissionState.promptGeoCallback != null && !permissionState.geoOrigin.isNullOrEmpty()) {
        permissionState.promptGeoCallback?.invoke(permissionState.geoOrigin, true, false)
    }
    val pageHost = permissionState.askingHost
    val pendingPermissionAllow = pageState.pendingPermissionAllow
    val permissionKind = this.permissionState.promptBlockMask
    pageState.permissionHost = pageHost
    pageState.sitePermissionAllow = pendingPermissionAllow
    pageState.saveBlockMask = permissionKind
    runInBackground(savePermissionTask(this))
}

fun WebViewActivity.finishCoverView() {
    val page: WebNestView? = currentPage
    if (pageState.coverView == null || page == null) {
        removeCoverView()
        return
    }
    val webBody = pageState.webBody ?: return
    webBody.postDelayed(coverViewCheck(this, scrollRange = page.computeVerticalScrollRange()), 200L)
}

fun WebViewActivity.hidePageOverlays(hide: kotlin.Boolean) {
    hideMoveHint()
    longPressState.linkTitlePill?.hideSoon()
    areaState.areaMenu?.hideSoon()
    if (areaState.areaToolbar != null) {
        if ((hide == true)) {
            evalJs(
                currentPage,
                "(function(){window.sblast=null;window.sbchkc=false;myClr();document.removeEventListener('touchstart',myTc1);document.removeEventListener('touchmove',myTc2);document.removeEventListener('touchend',myTc3);})();",
                true
            )
        }
        val webCoord = this.webCoord ?: return
        webCoord.post { removeAreaToolbar(this) }
    }
}

fun WebViewActivity.applyTextZoom() {
    val currentPage = this.currentPage ?: return
    val textZoom = currentPage.settings.textZoom
    if (textZoom != ZtriSettings.zoomSize.value) {
        pageState.textZoomPending = false
        pageState.textZoomNudged = false
        this.currentPage?.settings?.textZoom = ZtriSettings.zoomSize.value
    } else if (textZoom != ZoneSettings.textSize.value) {
        pageState.textZoomPending = false
        pageState.textZoomNudged = false
        this.currentPage?.settings?.textZoom = ZoneSettings.textSize.value
    }
}

fun WebViewActivity.resumeCurrentPage() {
    val pendingDeskMode = tabsState.pendingDeskMode
    val pendingPageUrl = pageState.pendingPageUrl
    pageState.pendingPageUrl = null
    if (tabsState.currentFrame == null) return
    val page = this.currentPage ?: return
    page.onResume()
    this.currentPage?.setVisibility(View.VISIBLE)
    val currentPage = this.currentPage
    if (currentPage != null && currentPage.deskMode != pendingDeskMode) {
        val isDesktopAgent = currentPage.isDesktopAgent()
        currentPage.deskMode = pendingDeskMode
        if (pendingDeskMode) {
            setUserAgent(currentPage.settings, chromeVersion(currentPage.context))
        } else {
            currentPage.applyUserAgent(currentPage.context, ZtwoSettings.agentType.value, null)
        }
        if (isDesktopAgent != currentPage.isDesktopAgent()) {
            val url = currentPage.url
            evalPageJs(currentPage, url, UrlUtil.hostOf(url, true))
        }
        currentPage.prepareReload()
    }
    tabsState.currentFrame?.trimBefore()
    loadPageUrl(pendingPageUrl, true, true)
    checkPageLanguage(true)
    tabsState.currentFrame?.postBlankTime()
    tabsState.lastPageNoticeShown = false
}

fun WebViewActivity.settleSwipes() {
    val tabSwipeState = tabsState.tabSwipeState
    if (tabSwipeState != 0) {
        pageTabs.finishTabAnim(tabSwipeState, tabsState.tabSwipeForward)
    }
    val pageSwipeState = tabsState.pageSwipeState
    if (pageSwipeState != 0) {
        pageTabs.finishPageAnim(pageSwipeState, tabsState.pageSwipeForward)
        if (barsState.pageItem != null) {
            pauseMedia(currentPage)
            pauseWebView(currentPage)
            restorePageItem()
            val restoreDeskMode = barsState.restoreDeskMode
            val restoredPageUrl = pageState.restoredPageUrl
            pageState.restoredPageUrl = null
            val webNestFrame = tabsState.currentFrame
            val page: WebNestView? = if (webNestFrame != null) currentPage else null
            if (webNestFrame != null && page != null) {
                if (page.hasSetting) {
                    page.setWebViewClient(BrowserWebViewClient(this))
                    currentPage?.webChromeClient = BrowserChromeClient(this)
                    currentPage?.setDownloadListener(PageDownloadListener(this))
                } else {
                    applyWebSettings(page, 0)
                    addJsBridge(page)
                    applyDarkSettings(page)
                    attachPageListeners(webNestFrame, page, 0)
                }
                tabsState.pendingDeskMode = restoreDeskMode
                pageState.pendingPageUrl = restoredPageUrl
            }
            resumeCurrentPage()
        }
    }
}

fun WebViewActivity.onPageIcon(webView: WebView?, bitmap: Bitmap?, tabIndex: Int, tabOnly: kotlin.Boolean) {
    val found: kotlin.Boolean
    if (webView != null) {
        val url = webView.url
        if (url.isNullOrEmpty() || url.startsWith("file:///") || !isBitmapOk(bitmap) || (webView !is WebNestView)) {
            return
        }
        val page = webView
        page.setHasIcon(true)
        val bookUrl = page.bookUrl
        if (bookUrl.isNullOrEmpty() || bookUrl != url) {
            found = false
        } else {
            page.bookUrl = null
            found = true
        }
        saveBookIcon(url, null, bitmap, false, found)
        val tab: WebTabItem? = if (tabsState.tabBar != null) tabItemAt(tabIndex) else null
        val webCoord: MyWebCoord? = if (tabsState.tabBar != null && tab != null && sameObject(
                UrlUtil.shortHostOf(url),
                shortHostOf(tab.tabUrl)
            )) this.webCoord else null
        if (tabsState.tabBar != null && tab != null && sameObject(
                UrlUtil.shortHostOf(url),
                shortHostOf(tab.tabUrl)
            ) && webCoord != null) {
            webCoord.post { tabBarThumbUpdate(this, bitmap = bitmap, tabIndex = tabIndex) }
        }
        if ((tabOnly == true)) {
            return
        }
        dialogsState.quickEditDialog?.let { dialogQuickEdit ->
            if (dialogQuickEdit.iconImage == null || dialogQuickEdit.largeIcon || dialogQuickEdit.editMode || dialogQuickEdit.iconLoading || dialogQuickEdit.iconColor != 0 || !isBitmapOk(
                    bitmap
                )
            ) {
                return
            }
            dialogQuickEdit.setIcon(bitmap)
            return
        }
        dialogsState.bookEditDialog?.let { dialogWebBookEdit ->
            dialogWebBookEdit.setIcon(bitmap)
            return
        }
        dialogsState.editShortDialog?.let { dialogEditShort ->
            if (dialogEditShort.iconLoading && dialogEditShort.iconImage != null && isBitmapOk(bitmap)) {
                dialogEditShort.setIcon(bitmap)
                return
            }
            return
        }
        dialogsState.downPageDialog?.let { dialogDownPage ->
            dialogDownPage.setIcon(bitmap)
            return
        }
        val dialogPrintPage = dialogsState.printPageDialog
        if (dialogPrintPage == null || !isBitmapOk(bitmap)) {
            return
        }
        dialogPrintPage.setThumb(bitmap)
    }
}

fun WebViewActivity.runStartAction(action: Int, referer: String?): kotlin.Boolean {
    if (action != 0) {
        this.webCoord?.let { webCoord ->
            val refererNow = referer ?: return false
            webCoord.post { runStartActionTask(this, action, refererNow) }
            return true
        }
    } else {
        if (!isShowingStartPage()) {
            return false
        }
        loadPageUrl(START_URL, false, true)
        this.currentPage?.let { currentPage ->
            currentPage.applyStartPage(onStartPage)
            return true
        }
    }
    return true
}

fun WebViewActivity.handleUrlOverride(source: String?): kotlin.Boolean {
    var url: String?
    var webViewActivity: WebViewActivity?
    var linkMode: Int
    val decodedUrl: String?
    if (this.currentPage != null) {
        if (areaState.areaToolbar != null) {
            finishProgress()
            return true
        }
        if (!source.isNullOrEmpty() && source.endsWith("aionet.meb.gov.tr/sahte.aspx")) {
            finishProgress()
            return true
        }
        if (openTextLink(source)) {
            finishProgress()
            return true
        }
        if (hasKnownScheme(source)) {
            val linkType = 4
            if (source.isNullOrEmpty()) {
                url = source
            } else if (source.startsWith("http")) {
                if (!source.startsWith("s://", 4) && !source.startsWith("://", 4)) {
                    try {
                        decodedUrl = URLDecoder.decode(source, "UTF-8")
                        url = decodedUrl
                    } catch (_: Exception) {
                        url = source
                    }
                }
                url = source
            } else {
                if (source.startsWith("file:") && source.endsWith("#")) {
                    decodedUrl = START_URL
                    if (source.startsWith(START_URL)) {
                        url = decodedUrl
                    }
                }
                url = source
            }
            val context = appContext
            val currentPage = this.currentPage
            val pageUrl = pageState.pageUrl
            val pageHost = pageState.pageHost
            var startAction = 0
            if (currentPage == null || url.isNullOrEmpty() || url.startsWith("blob:")) {
                webViewActivity = this
            } else {
                if (url.startsWith("data:")) {
                    if (url.startsWith("text/html", 5)) {
                        startAction = 11
                    }
                    webViewActivity = this
                }
                val host = hostOf(url, false)
                // 0 load in this page, 3 next page of the tab (Instant back), 4 new tab ("open links in a new tab")
                linkMode = if (needsDesktopUa(pageHost) || needsDesktopUa(host)) {
                    0
                } else if ((ZtwoSettings.tabOpen.value and 2) != 2 || sameObject(pageUrl, url) || currentPage.pageState != 4) {
                    // A page that moves on by itself while loading (a script redirect, e.g. a benchmark's next test)
                    // stays in its page: the 0 here was overwritten with 4 before, so each such step became a new tab.
                    if (MainUtil.shouldOpenInNewTab(currentPage, pageUrl, pageHost, url, host, true)) 3 else 0
                } else {
                    linkType
                }
                if (linkMode == 0) {
                    val linkUrl: String? = url
                    webViewActivity = this
                    startAction = MainUtil.handleDownloadLink(
                        webViewActivity,
                        context,
                        currentPage,
                        pageUrl,
                        pageHost,
                        linkUrl,
                        host,
                        linkMode
                    )
                    url = linkUrl
                } else {
                    webViewActivity = this
                    startAction = linkMode + 100
                }
            }
            if (startAction < 100) {
                return webViewActivity.runStartAction(startAction, source)
            }
            webViewActivity.webCoord?.let { webCoord ->
                val urlNow = url ?: return false
                val sourceNow = source ?: return false
                webCoord.post { handleUrlOverrideTask(webViewActivity, urlNow, startAction, sourceNow) }
                return true
            }
        } else {
            this.webCoord?.let { webCoord ->
                webCoord.post { urlOverrideTask(this, source) }
                return true
            }
        }
    }
    return true
}

fun WebViewActivity.setUpPageUi() {
    if (webCoord == null) {
        return
    }
    addSearchPanel()
    pageBars.createEditorBar()
    pageBars.setUpEditorBar()
    if (pageState.pullView == null && webCoord != null && BrowserSettings.tabBar.value != 0) {
        val themeColor = barsState.themeColor
        val themeLight = miscState.themeLight
        pageBars.addTabBar(themeColor, themeLight)
        pageTabs.bindTabBar(themeColor, themeLight)
        webCoord?.post { this.pageBars.expandBars() }
    }
    createPageViews()
    val page: WebNestView? = if (pageState.pullView == null && webCoord != null) currentPage else null
    if (pageState.pullView == null && webCoord != null && page != null) {
        val webNestFrame = tabsState.currentFrame
        applyWebSettings(page, 0)
        addJsBridge(page)
        applyDarkSettings(page)
        attachPageListeners(webNestFrame, page, 0)
    }
    bindFrameToTab()
    addPullView()
    addFloatingButtons()
    finishStartup()
}

fun WebViewActivity.attachWebDestroy(webNestView: WebNestView?) {
    webNestView?.setWebDestroy(webDestroy)
}

fun WebViewActivity.setPageBottomMargin(bottomMargin: Int) {
    val webNestLayout = pageLayout ?: return
    val layoutParams = webNestLayout.layoutParams as? MarginLayoutParams ?: return
    val currentMargin = layoutParams.bottomMargin
    if (currentMargin == bottomMargin) return
    barsState.findBarMargin = currentMargin
    layoutParams.bottomMargin = bottomMargin
    webNestLayout.requestLayout()
}

fun WebViewActivity.applyWebSettings(webNestView: WebNestView?, stage: Int) {
    if (webNestView == null) {
        return
    }
    val index = ZoneSettings.textSize.value
    if (index < 50 || index > 500) {
        ZoneSettings.editLocal { set(ZoneSettings.textSize, 100) }
    }
    webNestView.setHasSetting(true)
    attachWebDestroy(webNestView)
    val settings = webNestView.settings
    settings.textZoom = ZoneSettings.textSize.value
    settings.setSupportZoom(true)
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.domStorageEnabled = true
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.setSupportMultipleWindows(true)
    settings.mediaPlaybackRequiresUserGesture = false
    // like Chrome: insecure scripts, frames and requests on an https page are blocked, insecure pictures and media
    // still show (2026-12-10; everything was let through before, and an http script could change an https page)
    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    settings.allowFileAccess = true
    if (ZoneSettings.hideImage.value) {
        settings.loadsImagesAutomatically = false
    }
    if (ZoneSettings.preRaster.value) {
        settings.offscreenPreRaster = true
    }
    enableEngineCaches(settings)
    webNestView.applyRendererPriority()
    if (stage == 0) {
        initUserAgent(appContext)
    }
    val deskMode = webNestView.deskMode
    val context = appContext
    if (deskMode) {
        setUserAgent(settings, chromeVersion(context))
    } else {
        webNestView.applyUserAgent(context, ZtwoSettings.agentType.value, settings)
    }
    webNestView.setEnableJs(BrowserSettings.enableJs.value)
    webNestView.setViewCookie(appContext)
    webNestView.overScrollMode = 2
}

@android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
fun WebViewActivity.addPullView() {
    if (pageState.pullView != null || webCoord == null || this.currentPage == null) {
        return
    }
    pageState.pullView = MyPullView(this, onStartPage)
    val dp40Px = MainApp.dp40
    // These three sat between the bars (child indices 2–4): first in the overlay stack's coordinator band
    val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(dp40Px, dp40Px)
    layoutParams.gravity = Gravity.CENTER_HORIZONTAL
    layoutParams.unclipped = true
    floatingState.overlays?.addCoordView(pageState.pullView, layoutParams, 0)
    var topMargin = 0
    pageState.progressBar = MyProgressBar(this, 0)
    tintProgressBar(barsState.themeColor)
    pageState.progressBar?.setVisibility(View.GONE)
    // the address pill is the loading bar; the line only where no bar has one
    pageState.progressBar?.mirror = { fraction, colour -> pageBars.setLoadFill(fraction, colour) }
    pageState.progressBar?.lineHidden = { pageBars.hasAddressField() }
    val barParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, MainApp.dp4)
    barParams.anchor = ch.opumlabs.opumbrowser.ui.browser.OverlayParams.TOP_BAR
    if (PdfSettings.topToBottom.value) {
        // the address bar is at the bottom: the loading line sits on its top edge, the one facing the page (2026-11-19)
        barParams.anchor = ch.opumlabs.opumbrowser.ui.browser.OverlayParams.BOTTOM_BAR
        barParams.anchorGravity = 48
        barParams.gravity = Gravity.TOP
        pageState.progressBar?.alongTopEdge = true
    } else {
        barParams.anchorGravity = 80
        barParams.gravity = Gravity.BOTTOM
    }
    if (!BrowserSettings.showStatus.value && ScreenUtil.topBarHeight() == 0) {
        topMargin = MainApp.dp4 / 2
    }
    barParams.topMargin = topMargin
    floatingState.overlays?.addCoordView(pageState.progressBar, barParams, 1)
    val bar = MyScrollBar(this)
    this.floatingState.scrollBar = bar
    bar.setPreColor(if (AppState.darkUi) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt())
    floatingState.scrollBarSide = ZoneSettings.scrollPos.value
    val sideParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MainApp.dp16 shl 1, MATCH_PARENT)
    if (floatingState.scrollBarSide == 1) {
        sideParams.gravity = Gravity.LEFT
    } else {
        sideParams.gravity = Gravity.RIGHT
    }
    floatingState.overlays?.addCoordView(this.floatingState.scrollBar, sideParams, 2)
    val scrollPos = ZoneSettings.scrollPos.value
    val scrollBar = this.floatingState.scrollBar
    if (scrollPos != 0) {
        scrollBar?.setVisibility(View.INVISIBLE)
    } else {
        scrollBar?.setVisibility(View.GONE)
    }
    this.currentPage?.setScrollPos(ZoneSettings.scrollPos.value)
    applyPageLayout()
    pageState.pullView?.setListener(onRefreshListener(this))
    this.floatingState.scrollBar?.setListener(scrollBarListener(this))
    if (onStartPage) {
        val webBody = pageState.webBody
        if (webBody == null) {
            return
        } else {
            webBody.post { addPullView(this) }
        }
    }
    val isPaused = this.isPaused
    val currentPage = this.currentPage
    if (isPaused) {
        currentPage?.pauseOnce()
    } else {
        currentPage?.onResume()
    }
    pageState.pullViewAdded = true
    pageBars.setBarAddress(pageBars.barAddressText())
    if (pageState.addPullViewBusy) {
        return
    }
    val activity = this
    pageState.addPullViewJob = startJob { startupLoad(activity) }
}

fun WebViewActivity.updatePageProgress(pageProgress: Int) {
    pageState.pageProgress = pageProgress
    if (pageProgress == 100) maybeShowPageTip()
    val loadBar = pageState.progressBar ?: return
    if (areaState.areaToolbar != null) {
        loadBar.setSkipDraw(true)
        pageBars.setBarIconsLoading(false)
        return
    }
    val currentPage = this.currentPage
    if (currentPage != null && currentPage.shade.drawBackdropOnce) {
        loadBar.setSkipDraw(true)
        pageBars.setBarIconsLoading(false)
        return
    }
    val progressValue = Math.round(loadBar.progress)
    if (pageProgress == 100 && progressValue == 100) {
        pageState.progressBar?.setSkipDraw(true)
        pageBars.setBarIconsLoading(false)
        return
    }
    pageBars.setBarIconsLoading(true)
    val progressBar = loadBar
    val drawSkipped = progressBar.drawSkipped
    val runnable = progressTask
    if (drawSkipped) {
        progressBar.startBar()
        pageState.pageProgress = max(pageProgress, 50)
        pageState.progressBar?.removeCallbacks(runnable)
        pageState.progressBar?.post(runnable)
        return
        return
    }
    if (progressValue < pageProgress) {
        progressBar.progress = (progressValue + 3).toFloat()
        pageState.progressBar?.removeCallbacks(runnable)
        pageState.progressBar?.post(runnable)
    }
}

fun WebViewActivity.loadPageUrl(url: String?, isReload: kotlin.Boolean, pageChanged: kotlin.Boolean) {
    var url = url
    var pageChanged = pageChanged
    var handler: Handler? = null
    var addButtonHandler: Handler? = null
    var readdButtonHandler: Handler? = null
    var hostChanged = false
    var videoHostEntered = false
    var removeButtonHandler: Handler? = null
    var removeLockHandler: Handler? = null
    var urlChanged = true
    pageState.freshLoad = !isReload
    if (!pageState.pullViewAdded || currentPage == null) {
        pageState.lastLoadUrl = null
        return
    }
    if (!url.isNullOrEmpty() && url.startsWith("data:text/html")) {
        url = currentPage?.url
    }
    // the site under the start page loading by itself: the tab stays on the start page
    if (currentPage?.trail?.let { it.shown && !it.leaving } == true) url = START_URL
    if (sameObject(pageState.lastLoadUrl, url)) {
        return
    }
    pageState.lastLoadUrl = url
    pageFind.exit(true)
    val onYouTube = pageState.onYouTube
    val videoRateOff = videoState.videoRateOff
    val pageUrl = pageState.pageUrl
    var hostChangedOut = false
    if (!sameObject(pageUrl, url) || pageState.pageHost.isNullOrEmpty()) {
        if (translateState.transRequested && !url.isNullOrEmpty() && !pageState.pageUrl.isNullOrEmpty() && !url.startsWith(
                "data:text/html"
            ) && pageState.pageUrl?.startsWith("data:text/html") != true
        ) {
            translateState.transRequested = false
        }
        val pageHost = pageState.pageHost
        pageState.pageUrl = url
        val blobPageUrl = pageState.pageUrl
        pageState.blobPageUrl = blobPageUrl
        val isShortcutPage = START_URL == blobPageUrl
        onStartPage = isShortcutPage
        dialogsState.nativeAppHostPage = !isShortcutPage && matchesNativeHost(pageState.pageHost, false)
        bridgeState.lastHamTag = null
        pageState.textZoomPending = true
        pageState.textZoomNudged = false
        pageState.segmentsFound = false
        pageState.segmentLengths = null
        pageState.segmentSplits = null
        pageState.segmentExts = null
        pageState.siteFixMainFrame = false
        bridgeState.lastSnsUrl = null
        bridgeState.backPlaySrc = null
        translateState.langCheckRunning = false
        longPressState.longPressPending = true
        hideMoveHint()
        longPressState.linkTitlePill?.hideSoon()
        areaState.areaMenu?.hideSoon()
        currentPage?.setUrlChanged(pageState.pageUrl)
        finishActionMode()
        if (!isXLoginPage(pageState.pageUrl, pageState.pageHost)) {
            pageState.passwordCheckDone = false
            securityState.loginFormChecked = false
            securityState.lockCheckedUrl = null
            securityState.siteLockList = null
            removeLockHandler = mainHandler
            if (floatingState.lockButton != null && removeLockHandler != null) {
                removeLockHandler.post { this.pageButtons.removeListFloat() }
            }
        }
        val pageHostNow = pageState.pageHost
        if (pageHostNow.isNullOrEmpty()) {
            removeButtonHandler = mainHandler
            if (floatingState.fullscreenButton != null && removeButtonHandler != null) {
                removeButtonHandler.post { this.pageButtons.removeFullscreenButton() }
            }
        } else if (pageHostNow.endsWith("e-hentai.org")) {
            val host = UrlUtil.hostOf(pageState.pageUrl, true)
            if (!host.isNullOrEmpty() && pageState.pageUrl?.startsWith("/s/", host.length) == true) {
                pageState.fullscreenButtonMode = 2
                readdButtonHandler = mainHandler
                if (floatingState.fullscreenButton == null && readdButtonHandler != null) {
                    readdButtonHandler.post(this.pageButtons.addFullscreenButton())
                }
            } else {
                if (!host.isNullOrEmpty() && pageState.pageUrl?.startsWith("/lofi/s/", host.length) == true) {
                    pageState.fullscreenButtonMode = 3
                    addButtonHandler = mainHandler
                    if (floatingState.fullscreenButton == null && addButtonHandler != null) {
                        addButtonHandler.post(this.pageButtons.addFullscreenButton())
                    }
                } else if (floatingState.fullscreenButton != null) {
                    mainHandler?.post { this.pageButtons.removeFullscreenButton() }
                }
            }
        } else if (floatingState.fullscreenButton != null) {
            handler?.post { this.pageButtons.removeFullscreenButton() }
        }
        if (sameObject(pageHost, pageState.pageHost)) {
            hostChanged = false
        } else {
            pageState.fakeTsMisses = 0
            if (onStartPage) {
                currentPage?.setBarColors(0, 0)
            }
            securityState.passInfoListenerText = null
            bridgeState.instaAppId = null
            val transMode = AlbumSettings.transMode.value
            if (transMode != 1 && transMode != 2 && !translateState.transRequested) {
                translateState.transCheckedUrl = null
                barsState.siteFixMode = 0
            }
            hostChanged = true
        }
        val isVideoHost = videoState.isVideoHost
        pageVideo.checkVideoPage(pageState.pageUrl)
        if (!isVideoHost && videoState.isVideoHost) {
            hostChangedOut = true
        }
        videoFrame?.setYouDialog(videoState.videoRateOff)
        val enteredVideoHost = hostChangedOut
        hostChangedOut = hostChanged
        videoHostEntered = enteredVideoHost
        pageChanged = true
    } else {
        videoHostEntered = false
        urlChanged = false
    }
    if (onYouTube && pageState.onYouTube) {
        if (videoState.videoRateOff) {
            pageState.lastLoadUrl = null
            return
        } else if (videoRateOff && !pageUrl.isNullOrEmpty() && pageState.pageUrl?.let { pageUrl.startsWith(it) } == true) {
            pageState.lastLoadUrl = null
            return
        }
    }
    val webBody = pageState.webBody ?: return
    webBody.post { loadPageUrlTask(this, urlChanged = urlChanged, hostChanged = hostChangedOut, videoHostEntered = videoHostEntered, pageChanged = (pageChanged) == true) }
}

fun WebViewActivity.refreshStartPage() {
    if (barsState.barScroll != null) {
        pageBars.updateBarBehavior()
        val themeColor = pageThemeColor()
        updateWindowBgColor(themeColor, pageThemeLight())
        if (isDarkMode() && pageState.colorsForStart != onStartPage) {
            applyBodyColors(themeColor, navBarColorNow())
        }
        if (currentPage == null) return
        val webBody = pageState.webBody ?: return
        webBody.post { refreshStartPage(this) }
    }
}

fun WebViewActivity.pageVisibleHeight(): Int {
    val height = ((currentPage?.height ?: 0) - ScreenUtil.topBarHeight()) - ScreenUtil.bottomInsetTotal()
    if (height < 0) {
        return 0
    }
    return height
}

fun WebViewActivity.finishProgress() {
    val progressBar = pageState.progressBar
    if (progressBar != null && !progressBar.drawSkipped) {
        updatePageProgress(100)
    }
}

fun WebViewActivity.openInCurrentPage(url: String?, blobPageUrl: String?) {
    if (currentPage != null) {
        closeAllDialogs()
        hidePageOverlays(true)
        if (MainUtil.shouldOpenInNewTab(currentPage, pageState.pageUrl, pageState.pageHost, url, null, false)) {
            openInNextPage(url, blobPageUrl, false)
        } else {
            if (openTextLink(url)) {
                return
            }
            val resolvedUrl = currentPage?.realUrl(url, false)
            loadPageUrl(resolvedUrl, false, true)
            pageState.blobPageUrl = blobPageUrl
            currentPage?.openUrl(resolvedUrl, blobPageUrl)
        }
    }
}

fun WebViewActivity.sendAppToBackground() {
    if (pageState.sendingToBackground) {
        return
    }
    pageState.sendingToBackground = true
    Background.run(appContext) { sendAppToBackground(this) }
    moveTaskToBack(true)
    val currentPage = this.currentPage ?: return
    currentPage.pauseOnce()
    MainApp.pauseWebTimers(appContext, this.currentPage)
}
