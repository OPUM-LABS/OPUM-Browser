package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlHeaders
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.view.MenuItem
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.R as AppR
import com.bumptech.glide.request.transition.Transition
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabState.Companion.saveState
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.AppIntents.restartActivity
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkResources
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.StreamUtil.userFontResponse
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlHeaders.glideUrlFor
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeShorts
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.pref.PrefPdf
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.saveQuickBack
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequest
import ch.opumlabs.opumbrowser.view.MyGlideTarget
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.view.MyWebCoord.MyTouchListener
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.web.WebClean.WebCleanListener
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestFrame.WebFrameListener
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevBackListener
import java.io.File
import java.lang.Exception
import java.lang.StringBuilder
import java.net.URLDecoder

/*
 * The browser activity's page callbacks and runnables: page and frame listeners, page scripts, the back-page client
 * and touch, scroll and theme helpers. They are top-level and get the activity
 * as `wa`.
 */

internal fun pageViewListener(webViewActivity: WebViewActivity): WebViewListener {
    return object : WebViewListener {
        override fun onScrollStuck(view: WebNestView) {
            val activity = webViewActivity
            if (view !== activity.currentPage || activity.webCoord == null || activity.isClosing) return
            val host = UrlUtil.hostOfUrl(view.url, false)
            if (host.isNullOrEmpty()) return
            activity.pageButtons.updateUpButton(false)
            activity.closeAllSnackbars()
            val bar = ch.opumlabs.opumbrowser.view.MySnackbar(activity)
            activity.dialogsState.snackbar = bar
            bar.setAppBarView(activity.barsState.barScroll)
            bar.snackType = 5
            bar.show(activity.webCoord, AppR.string.scroll_lock_hint, AppR.string.scroll_unlock, AppR.string.scroll_show_dialog,
                object : ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener {
                    override fun onFirst() {
                        view.stuckScroll.unlockScroll()
                        ch.opumlabs.opumbrowser.web.filter.ScrollUnlock.remember(activity.appContext, host)
                    }
                    override fun onSecond() {
                        ch.opumlabs.opumbrowser.web.filter.ScrollUnlock.showDialogOnce(host)
                        view.reload()
                    }
                    override fun onDismissed() {}
                    override fun onDismiss() {
                        if (activity.dialogsState.snackbar === bar) activity.dialogsState.snackbar = null
                    }
                })
        }

        override fun onCrashAction(action: Int) {
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.MainSettingsActivity::class.java)
            intent.putExtra("EXTRA_NOTI", true)
            intent.putExtra("EXTRA_INDEX", action)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.launchExternalForResult(intent, RequestCode.MAIN_SETTINGS)
        }

        override fun openAdvanced() {
            // SSL error blocking lives on the Privacy page since the settings were regrouped (2026-11-19)
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.SiteSafetySettingsActivity::class.java)
            intent.putExtra("EXTRA_NOTI", true)
            intent.putExtra("EXTRA_INDEX", 12)
            webViewActivity.startActivity(intent)
        }

        override fun onProgress(progress: Int) {
            val runnable = webViewActivity.pageViewTask
            if (webViewActivity.currentPage == null || webViewActivity.pageState.scrollStopPending) {
                return
            }
            webViewActivity.pageState.scrollStopPending = true
            webViewActivity.floatingState.scrollBar?.removeCallbacks(runnable)
            webViewActivity.floatingState.scrollBar?.post(runnable)
        }

        override fun canPull(): Boolean {
            val pullMode: Int
            val pullView = webViewActivity.pageState.pullView ?: return false
            if (webViewActivity.pageState.barOffset != 0) {
                pullView.resetSpinner()
                return false
            }
            if (sameObject(webViewActivity.pageState.pageViewListenerText, webViewActivity.pageState.pageUrl)) {
                pullMode = webViewActivity.pageState.pullMode
            } else {
                val pageUrl = webViewActivity.pageState.pageUrl
                webViewActivity.pageState.pageViewListenerText = pageUrl
                val pageHost = webViewActivity.pageState.pageHost
                if (pageHost.isNullOrEmpty()) {
                    pullMode = 0
                } else if (pageHost.endsWith("youtube.com")) {
                    if (isYouTubeShorts(pageUrl)) {
                        pullMode = 1
                    } else {
                        pullMode = 0
                    }
                } else if (pageHost.endsWith("pornhub.com")) {
                    val length = if (pageUrl == null) 0 else pageUrl.length
                    val hostIndex = if (pageUrl == null || length == 0) 0 else pageUrl.indexOf("pornhub.com/")
                    val pathIndex = if (pageUrl == null || length == 0 || hostIndex == -1) 0 else pageUrl.indexOf(
                            "shorties/",
                            hostIndex + 12
                        )
                    if (pageUrl == null || length == 0 || hostIndex == -1 || pathIndex == -1 || pathIndex + 9 >= length) {
                        pullMode = 0
                    } else {
                        pullMode = 1
                    }
                } else if (pageHost.endsWith("tiktok.com")) {
                    pullMode = 1
                } else if (pageHost.endsWith("flipkart.com")) {
                    pullMode = 2
                } else {
                    pullMode = 0
                }
                webViewActivity.pageState.pullMode = pullMode
            }
            if (pullMode != 1) {
                return true
            }
            webViewActivity.pageState.pullView?.resetSpinner()
            return false
        }

        override fun onScrollStop() {
            webViewActivity.pageBars.updateBarBehavior()
        }

        override fun onBlockCount(count: Int) {
            webViewActivity.addBlockCount(count, false)
        }

        override fun onPull(x: Float, y: Float, action: Int): Boolean {
            val pullView = webViewActivity.pageState.pullView ?: return false
            return pullView.onTouchStep(x, y, action)
        }

        override fun onPageCommit(pageUrl: String?) {
            webViewActivity.pageBars.updateBarBehavior()
            if (pageUrl.isNullOrEmpty()) return
            val page = webViewActivity.currentPage ?: return
            page.openUrl(pageUrl, null)
        }
    }
}

internal fun pageFrameListener(wa: WebViewActivity): WebFrameListener {
    fun updateWindowBg() {
        val webViewActivity = wa
        if (webViewActivity.barsState.windowBgColor == 1234) {
            val themeColor = webViewActivity.pageThemeColor()
            webViewActivity.updateWindowBgColor(themeColor, webViewActivity.pageThemeLight())
            if (isDarkMode() && webViewActivity.pageState.colorsForStart != webViewActivity.onStartPage) {
                webViewActivity.applyBodyColors(themeColor, webViewActivity.navBarColorNow())
            }
        }
        webViewActivity.resumeAddressEditAfterAdd()
        webViewActivity.refreshAfterPageChange()
    }
    fun checkFramePage() {
        val webViewActivity = wa
        webViewActivity.tabsState.currentFrame?.let { webNestFrame ->
            val pageUrl = webViewActivity.pageState.pageUrl
            if (webNestFrame.addPending && !webNestFrame.addHidden && ZtwoSettings.addPage.value) {
                val tabUid = webNestFrame.tabUid
                if (tabUid > 0) {
                    saveState(webNestFrame.context, tabUid, pageUrl, null, webNestFrame.listToStr)
                }
            }
        }
        restartActivity(webViewActivity, null, webViewActivity.onStartPage)
    }
    return object : WebFrameListener {
        override fun onFrameAnim(direction: Int, forward: Boolean) {
            val webViewActivity = wa
            if (direction == 1) {
                webViewActivity.pageTabs.finishTabFrameAnim()
                webViewActivity.pageTabs.layoutTabFrames()
                val webCoord = webViewActivity.webCoord ?: return
                webCoord.post { updateWindowBg() }
                return
            }
            webViewActivity.pageTabs.finishTabAnim(direction, forward)
            val page: WebNestView? = webViewActivity.currentPage
            if (!webViewActivity.onStartPage || page == null) return
            val quickView = page.quickPanel ?: return
            quickView.refreshPending = false
            if (quickView.refreshed) {
                quickView.refreshed = false
                quickView.notifyShown(false)
            }
        }

        override fun onWebRemoved(webNestView: WebNestView?, pageIndex: Int) {
            val webViewActivity = wa
            if (webViewActivity.pageState.frameShownHandled || webViewActivity.tabsState.currentFrame == null || (webNestView != webViewActivity.currentPage) || webViewActivity.pageState.pageFrameBusy) {
                return
            }
            webViewActivity.pageState.pageFrameJob = webViewActivity.startJob {
                webViewActivity.rebuildRemovedPageSteps(pageIndex)
            }
        }

        override fun onFrameClosed(reason: Int, toPrevious: Boolean) {
            var webViewActivity: WebViewActivity? = null
            val webNestFrame: WebNestFrame? = if (reason != 4) null else (wa.also {
                    webViewActivity = it
                }).tabsState.currentFrame
            if (reason != 4 || webNestFrame == null || (webViewActivity ?: return).currentPage == null) {
                return
            }
            if (webViewActivity.tabsState.currentFrame?.pageItemAt(if (toPrevious) webNestFrame.pageIndex - 1 else webNestFrame.pageIndex + 1) != null) {
                webViewActivity.currentPage?.setVisibility(View.GONE)
            }
        }

        override fun onFrameShown() {
            val webViewActivity = wa
            if (webViewActivity.pageState.frameShownHandled) {
                return
            }
            webViewActivity.pageState.frameShownHandled = true
            if (webViewActivity.pageState.pageFrameListenerBusy) {
                return
            }
            webViewActivity.pageState.pageFrameListenerJob = webViewActivity.startJob {
                webViewActivity.inBackground { checkFramePage() }
            }
        }

        override fun onFrameAnimEnd(direction: Int, forward: Boolean, fromUser: Boolean) {
            val webViewActivity = wa
            if (fromUser) {
                webViewActivity.finishPageChange(direction, forward, null)
            } else {
                webViewActivity.pageTabs.finishTabAnim(direction, forward)
            }
        }
    }
}

internal fun jsBridgeRemove(webViewActivity: WebViewActivity) {
    val jsBridgePage = webViewActivity.pageState.jsBridgePage
    webViewActivity.pageState.jsBridgePage = null
    if (jsBridgePage == null) {
        return
    }
    jsBridgePage.setJsAdded(false)
    jsBridgePage.removeJavascriptInterface("android")
}

internal fun jsBridgeAdd(webViewActivity: WebViewActivity) {
    val jsBridgePage = webViewActivity.pageState.jsBridgePage
    webViewActivity.pageState.jsBridgePage = null
    if (jsBridgePage == null) {
        return
    }
    jsBridgePage.setJsAdded(true)
    jsBridgePage.addJavascriptInterface(BrowserJsInterface(webViewActivity), "android")
}

internal fun webCleanListener(webViewActivity: WebViewActivity): WebCleanListener {
    fun applyWebCleanStep(): Runnable {
        fun runWebClean() {
            val webClean = webViewActivity.miscState.webClean ?: return
            val context = webViewActivity.appContext
            if (context == null) return
            val notifications = MainApp.notifications(context) ?: return
            notifications.cancel(2147483638)
        }
        return Runnable {
            webViewActivity.runInBackground(Runnable { runWebClean() })
        }
    }
    return object : WebCleanListener {
        override fun injectCss(host: String?, css: String?) {
            val activity = webViewActivity
            if (activity.currentPage == null || !sameObject(host, UrlUtil.stripHostPrefix(activity.pageState.pageHost))) {
                return
            }
            evalJs(activity.currentPage, css, true)
            activity.addBlockCount(1, false)
        }

        override fun filtersLoaded(notified: Boolean, changed: Boolean) {
            val activity = webViewActivity
            if (notified) {
                if (activity.pageState.webBody == null) {
                    return
                }
                activity.pageState.webBody?.postDelayed(applyWebCleanStep(), 1000L)
            }
            if (activity.pageState.webBody != null && activity.miscState.filterService == null && PdfSettings.filterTime.value != 0L && PdfSettings.filterDay.value != 0) {
                val now = System.currentTimeMillis()
                if (now >= PdfSettings.filterTime.value + (PdfSettings.filterDay.value.toLong()) * 86400000L) {
                    PdfSettings.editLocal { set(PdfSettings.filterTime, now) }
                    val pref = PrefPdf.get(activity.appContext, false)
                    pref.putLong(PdfSettings.filterTime.value, "mFilterTime")
                    pref.saveAsync()
                    activity.runInBackground(LoadFilterList(activity))
                }
            }
            val web = activity.currentPage
            val progressBar = activity.pageState.progressBar
            if (changed && !activity.onStartPage && BrowserSettings.adsBlock.value && progressBar != null && web != null) {
                web.setAdsChanged(true)
                web.blocking.startAdsClean(activity.pageState.pageUrl, activity.pageState.pageHost, progressBar.drawSkipped)
                web.setAdsChanged(false)
            }
        }
    }
}

internal fun runJavascriptUrl(wa: WebViewActivity, bookListListenerText: String? = null) {
    val webViewActivity = wa
    var script: String? = null
    if (webViewActivity.currentPage == null) {
        return
    }
    val listText: String? = if (bookListListenerText != null) bookListListenerText.trim { it <= ' ' } else null
    if (bookListListenerText != null && listText != null && listText.length >= 12 && listText.startsWith("javascript:")) {
        script = listText.substring(11)
    }
    evalJs(webViewActivity.currentPage, script, true)
}

internal fun restorePageStateTask(wa: WebViewActivity, restoreUrl: String? = null) {
    val webViewActivity = wa
    webViewActivity.currentPage?.let { currentPage ->
        currentPage.restoreState(restoreUrl, webViewActivity.pageState.stateItem)
        webViewActivity.pageState.stateItem = null
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return
        }
        handler.post { startupNewTab(webViewActivity) }
    }
}

internal fun loadPageUrlTask(wa: WebViewActivity, urlChanged: Boolean = false, hostChanged: Boolean = false, videoHostEntered: Boolean = false, pageChanged: Boolean = false) {
    val webViewActivity = wa
    if (webViewActivity.currentPage == null) {
        webViewActivity.pageState.lastLoadUrl = null
        return
    }
    val themeColor = webViewActivity.pageThemeColor()
    var deskMode = true
    if ((webViewActivity.quickState.editingAddress || !webViewActivity.pageBars.barColorsChanged(themeColor)) && (!isDarkMode() || webViewActivity.pageState.themeOnStart == webViewActivity.onStartPage)) {
        deskMode = false
    }
    webViewActivity.pageState.themeOnStart = webViewActivity.onStartPage
    if (deskMode) {
        webViewActivity.applyThemeColors(themeColor, webViewActivity.pageThemeLight(), webViewActivity.navBarColorNow())
    }
    val webBody = webViewActivity.pageState.webBody
    if (webBody == null) {
        return
    }
    webBody.post { pageUrlChangedTask(webViewActivity, urlChanged = urlChanged, hostChanged = hostChanged, videoHostEntered = videoHostEntered, pageChanged = pageChanged) }
}

internal fun pageUrlChangedTask(wa: WebViewActivity, urlChanged: Boolean = false, hostChanged: Boolean = false, videoHostEntered: Boolean = false, pageChanged: Boolean = false) {
    val webViewActivity = wa
    if (webViewActivity.currentPage == null) {
        webViewActivity.pageState.lastLoadUrl = null
        return
    }
    if (pageChanged) {
        if (webViewActivity.translateState.transRequested) {
            webViewActivity.resetTranslate(urlChanged)
        } else {
            webViewActivity.translateState.reset()
            webViewActivity.translateState.transActive = false
            webViewActivity.translateState.transMsgPending = false
            webViewActivity.translateState.transLangCode = null
            webViewActivity.translateState.transText = null
            webViewActivity.translateState.transRequested = false
            if (AlbumSettings.transMode.value == 0) {
                webViewActivity.translateState.autoTransPending = false
            }
            webViewActivity.pageBars.updateTransIcon(urlChanged)
        }
    } else if (urlChanged) {
        webViewActivity.pageBars.setBarAddress(webViewActivity.pageBars.barAddressText())
    }
    webViewActivity.pageBars.updateNavButtons()
    val webBody = webViewActivity.pageState.webBody
    if (webBody == null) {
        return
    }
    webBody.post { textZoomNudge(webViewActivity, urlChanged = urlChanged, hostChanged = hostChanged, videoHostEntered = videoHostEntered) }
}

internal fun textZoomNudge(wa: WebViewActivity, urlChanged: Boolean = false, hostChanged: Boolean = false, videoHostEntered: Boolean = false) {
    val webViewActivity = wa
    val currentPage = webViewActivity.currentPage
    if (currentPage == null) {
        webViewActivity.pageState.lastLoadUrl = null
        return
    }
    if (webViewActivity.pageState.textZoomPending) {
        webViewActivity.pageState.textZoomPending = false
        if (ZoneSettings.textSize.value != 100) {
            webViewActivity.pageState.textZoomNudged = true
            currentPage.settings.textZoom = ZoneSettings.textSize.value - 1
        }
    } else {
        if (!webViewActivity.pageState.textZoomNudged) {
            webViewActivity.pageState.urlChanged = urlChanged
            webViewActivity.pageState.hostChanged = hostChanged
            webViewActivity.pageState.videoHostEntered = videoHostEntered
            webViewActivity.refreshPageState()
            return
        }
        webViewActivity.pageState.textZoomNudged = false
        currentPage.settings.textZoom = ZoneSettings.textSize.value
    }
    webViewActivity.pageState.urlChanged = urlChanged
    webViewActivity.pageState.hostChanged = hostChanged
    webViewActivity.pageState.videoHostEntered = videoHostEntered
    val webBody = webViewActivity.pageState.webBody
    if (webBody == null) {
        return
    }
    webBody.post { textZoomNudge2(webViewActivity) }
}

class WebAppInterfaceTask(val wa: WebViewActivity) : Runnable {

    private fun resumePageStep() {
        val currentPage = wa.currentPage
        if (currentPage == null) {
            return
        }
        currentPage.onResume()
    }

    override fun run() {
        val webViewActivity = wa
        val currentPage = webViewActivity.currentPage
        if (currentPage == null || webViewActivity.pageState.webBody == null) {
            return
        }
        currentPage.pauseOnce()
        webViewActivity.pageState.webBody?.postDelayed({ resumePageStep() }, 1000L)
    }
}

internal fun clearPageCacheTask(webViewActivity: WebViewActivity) {
    clearWebCache(webViewActivity.currentPage)
    webViewActivity.pageState.videoCheckStarted = false
}

internal fun xcomSnsScript(webViewActivity: WebViewActivity) {
    val pageHost = webViewActivity.pageState.pageHost
    if (pageHost.isNullOrEmpty() || pageHost != "x.com") {
        return
    }
    evalJs(webViewActivity.currentPage, "(function(){mySns(document);})();", false)
}

internal fun runStartActionTask(webViewActivity: WebViewActivity, action: Int, url: String) {
    var titlePart: String? = null
    if (webViewActivity.currentPage != null) {
        if (webViewActivity.isShowingStartPage()) {
            webViewActivity.loadPageUrl("file:///android_asset/shortcut.html", false, true)
            webViewActivity.currentPage?.applyStartPage(webViewActivity.onStartPage)
            return
        }
        var targetUrl: String? = null
        if (action == 2) {
            webViewActivity.finishProgress()
            webViewActivity.currentPage?.openUrl(url, null)
            return
        }
        if (action == 3) {
            webViewActivity.openInNextPage(url, webViewActivity.pageState.pageUrl, false)
            return
        }
        if (action == 4) {
            webViewActivity.addTabInGroup(null, url, true, null)
            return
        }
        if (action == 6) {
            webViewActivity.finishProgress()
            webViewActivity.openDownloadDialog(url, null, "application/pdf", 0L, 2, null)
            return
        }
        if (action == 7) {
            webViewActivity.finishProgress()
            if (!url.isNullOrEmpty()) {
                if (url.startsWith("abp:subscribe")) {
                    val httpIndex = url.indexOf("http")
                    val endMark = if (httpIndex > 0 && httpIndex < url.length) url.indexOf(
                            ".txt",
                            httpIndex
                        ) else 0
                    val index = if (httpIndex > 0 && httpIndex < url.length && endMark > httpIndex) (endMark + 4) else 0
                    if (httpIndex > 0 && httpIndex < url.length && endMark > httpIndex && index <= url.length) {
                        targetUrl = url.substring(httpIndex, index)
                    }
                } else if (url.startsWith("https://subscribe.adblockplus.org/?location=http")) {
                    val txtIndex = url.indexOf(".txt", 44)
                    val endIndex = if (txtIndex <= 44) 0 else (txtIndex + 4)
                    if (txtIndex <= 44 || endIndex > url.length) {
                        val titleIndex = url.indexOf("&title=", 44)
                        if (titleIndex > 44 && titleIndex <= url.length) {
                            titlePart = url.substring(44, titleIndex)
                        }
                    } else {
                        titlePart = url.substring(44, endIndex)
                    }
                    if (!titlePart.isNullOrEmpty()) {
                        try {
                            targetUrl = URLDecoder.decode(titlePart, "UTF-8")
                        } catch (_: Exception) {
                            targetUrl = titlePart
                        }
                    }
                }
            }
            copyTextToast(webViewActivity, AppR.string.copied_clipboard, "Copied URL", targetUrl)
            return
        }
        if (action == 8) {
            webViewActivity.finishProgress()
            webViewActivity.addBlockCount(1, true)
            return
        }
        if (action == 9) {
            val currentPage = webViewActivity.currentPage ?: return
            currentPage.offlineUrl = url
            currentPage.runInBackground(currentPage.loadHtmlTask())
            return
        }
        if (action == 11) {
            webViewActivity.finishProgress()
            if (webViewActivity.isFreshPage()) {
                webViewActivity.goBackPage(popupBlockedOnBack(webViewActivity, url))
                return
            } else {
                webViewActivity.showPopupBlockedSnackbar(url, null)
                return
            }
        }
        if (action == 13) {
            webViewActivity.finishProgress()
            if (webViewActivity.isFreshPage()) {
                webViewActivity.miscState.overrideUrl = url
            }
            webViewActivity.showAppBlockedSnackbar(url, url)
            return
        }
        if (action != 14) {
            webViewActivity.finishProgress()
            return
        }
        webViewActivity.finishProgress()
        if (webViewActivity.isFreshPage()) {
            webViewActivity.miscState.overrideUrl = url
        }
    }
}

internal fun fileChooserStart(webViewActivity: WebViewActivity) {
    val valueCallback = webViewActivity.pageState.valueCallback
    val fileChooserParams = webViewActivity.pageState.fileChooserParams
    webViewActivity.pageState.valueCallback = valueCallback
    webViewActivity.pageState.fileChooserParams = fileChooserParams
    webViewActivity.deliverFileChooserResult(null)
    webViewActivity.pageState.fileChooserCallback = valueCallback
    webViewActivity.pageState.fileChooserCallback2 = null
    webViewActivity.pageState.fileChooserCallback3 = null
    var index = 0
    val acceptTypes: Array<String?>? = if (fileChooserParams != null) fileChooserParams.acceptTypes else null
    if (fileChooserParams != null && acceptTypes != null && acceptTypes.isNotEmpty()) {
        val length = acceptTypes.size
        var acceptMask = 0
        while (index < length) {
            var acceptType = acceptTypes[index]
            if (acceptType != null) {
                if (acceptType.startsWith(".")) {
                    acceptType = mimeForExt(acceptType)
                }
                if (acceptType == null) {
                    acceptMask = acceptMask or 16
                } else if (acceptType.startsWith("image")) {
                    acceptMask = acceptMask or 2
                } else if (acceptType.startsWith("video")) {
                    acceptMask = acceptMask or 4
                } else if (acceptType.startsWith("audio") || acceptType == "application/ogg" || acceptType == "application/x-ogg") {
                    acceptMask = acceptMask or 8
                } else {
                    acceptMask = acceptMask or 16
                }
            }
            index++
        }
        index = if (acceptMask == 16) acceptMask or 2 else acceptMask
    }
    val webCoord = webViewActivity.webCoord ?: return
    webCoord.post { fileChooserTask(webViewActivity, fileChooserStartValue = index) }
}

class LoadImageForOpenTask(val webViewActivity: WebViewActivity,
                              val isOpen: Boolean
) : Runnable {

    internal inner class FileTarget : MyGlideTarget<File>() {

        private fun openFileStep() {
            val wvaLoadImageForOpenTask = this@LoadImageForOpenTask
            val webViewActivity = wvaLoadImageForOpenTask.webViewActivity
            webViewActivity.closeDownUrlDialog()
            wvaLoadImageForOpenTask.webViewActivity.requestOpenTypeDialog(0L, 4, null, null, 1)
        }

        override fun onResourceReady(resource: File, transition: Transition<in File>?) {
            val file = resource as File?
            val webViewActivity = this@LoadImageForOpenTask.webViewActivity
            val imageOpenUrl = webViewActivity.pageState.imageOpenUrl
            val imageOpenReferer = webViewActivity.pageState.imageOpenReferer
            webViewActivity.pageState.imageOpenUrl = null
            webViewActivity.pageState.imageOpenReferer = null
            if (webViewActivity.appContext != null) {
                webViewActivity.captureState.openImagePath = imageOpenReferer
                webViewActivity.captureState.openImageFile = file
                webViewActivity.captureState.openImageBitmap = null
                webViewActivity.runInBackground(openLoadedImage(webViewActivity))
            }
            webViewActivity.currentPage?.addDownloadedVideo(imageOpenUrl, false)
        }

        override fun onLoadFailed(errorDrawable: Drawable?) {
            val webViewActivity = this@LoadImageForOpenTask.webViewActivity
            val imageOpenUrl = webViewActivity.pageState.imageOpenUrl
            webViewActivity.pageState.imageOpenUrl = null
            webViewActivity.pageState.imageOpenReferer = null
            webViewActivity.currentPage?.addFailedImage(imageOpenUrl)
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { openFileStep() }
        }
    }

    internal inner class BitmapTarget : MyGlideTarget<Bitmap>() {

        private fun openImage() {
            val wvaLoadImageForOpenTask = this@LoadImageForOpenTask
            val webViewActivity = wvaLoadImageForOpenTask.webViewActivity
            webViewActivity.closeDownUrlDialog()
            wvaLoadImageForOpenTask.webViewActivity.requestOpenTypeDialog(0L, 4, null, null, 1)
        }

        override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
            val bitmap = resource as Bitmap?
            val webViewActivity = this@LoadImageForOpenTask.webViewActivity
            val imageOpenUrl = webViewActivity.pageState.imageOpenUrl
            val imageOpenReferer = webViewActivity.pageState.imageOpenReferer
            webViewActivity.pageState.imageOpenUrl = null
            webViewActivity.pageState.imageOpenReferer = null
            if (webViewActivity.appContext != null) {
                webViewActivity.captureState.openImagePath = imageOpenReferer
                webViewActivity.captureState.openImageFile = null
                webViewActivity.captureState.openImageBitmap = bitmap
                webViewActivity.runInBackground(openLoadedImage(webViewActivity))
            }
            webViewActivity.currentPage?.addDownloadedVideo(imageOpenUrl, false)
        }

        override fun onLoadFailed(errorDrawable: Drawable?) {
            val webViewActivity = this@LoadImageForOpenTask.webViewActivity
            val imageOpenUrl = webViewActivity.pageState.imageOpenUrl
            webViewActivity.pageState.imageOpenUrl = null
            webViewActivity.pageState.imageOpenReferer = null
            webViewActivity.currentPage?.addFailedImage(imageOpenUrl)
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { openImage() }
        }
    }

    override fun run() {
        val webViewActivity = this.webViewActivity
        val imageOpenUrl = webViewActivity.pageState.imageOpenUrl
        val isOpen = this.isOpen
        if (!isOpen) {
            val glideRequest = ((GlideApp.with(webViewActivity) ?: return).asBitmap().load(imageOpenUrl) as GlideRequest<*>).diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
            @Suppress("UNCHECKED_CAST")
            (glideRequest as GlideRequest<Any?>).into(BitmapTarget() as com.bumptech.glide.request.target.Target<Any?>)
        } else {
            val glideRequest = ((GlideApp.with(webViewActivity) ?: return).downloadOnly().load(
                UrlHeaders.glideUrlFor(
                    webViewActivity.appContext,
                    imageOpenUrl,
                    webViewActivity.pageState.pageUrl
                )
            ) as GlideRequest<*>).diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
            @Suppress("UNCHECKED_CAST")
            (glideRequest as GlideRequest<Any?>).into(FileTarget() as com.bumptech.glide.request.target.Target<Any?>)
        }
    }
}

internal fun blobDownloadScript(wa: WebViewActivity, url: String? = null, mime: String? = null, disposition: String? = null, length: Long = 0): Runnable {
    return object : Runnable {
        override fun run() {
            val webViewActivity = wa
            val currentPage = webViewActivity.currentPage ?: return
            val script = JsAssets.fill(
                "blob_download",
                "url" to url.toString(),
                "mime" to mime.toString(),
                "disposition" to disposition.toString(),
                "length" to length.toString()
            )
            evalJs(currentPage, script, true)
        }
    }
}

internal fun coverViewCheck(wa: WebViewActivity, scrollRange: Int = 0): Runnable {
    fun showCaptureDialog() {
        val webViewActivity = wa
        webViewActivity.runInBackground(showCaptureDialog(webViewActivity, coverViewCheckBusy = true))
    }
    return Runnable {
        val webViewActivity = wa
        val page: WebNestView? = webViewActivity.currentPage
        if (webViewActivity.pageState.coverView == null || page == null) {
            webViewActivity.removeCoverView()
            return@Runnable
        }
        if (scrollRange != page.computeVerticalScrollRange()) {
            webViewActivity.finishCoverView()
            return@Runnable
        }
        val webBody = webViewActivity.pageState.webBody
        if (webBody == null) {
            return@Runnable
        }
        webBody.postDelayed(Runnable { showCaptureDialog() }, 200L)
    }
}

internal fun restoreScroll(wa: WebViewActivity, coverScrollY: Int = 0) {
    val webViewActivity = wa
    val currentPage = webViewActivity.currentPage
    if (currentPage == null || coverScrollY == currentPage.scrollY) {
        return
    }
    webViewActivity.currentPage?.scrollTo(0, coverScrollY)
}

internal fun checkPasswordField(webViewActivity: WebViewActivity) {
    val currentPage = webViewActivity.currentPage ?: return
    evalJs(
        currentPage,
        "(function(){var tag='onCheckPass';var val=0;var ele=document.querySelector(\"input[type='password']\");if(ele){val=1;}android.onJsResult(tag,val);})();",
        false
    )
}

internal fun applyDarkSettingTask(webViewActivity: WebViewActivity) {
    val darkWeb = AppState.darkWeb
    val navBarColor = webViewActivity.navBarColorNow()
    val resources = webViewActivity.resources
    AppState.setThemeDark(isDarkResources(resources, true))
    AppState.darkWeb = isDarkResources(resources, false)
    val darkApplied = webViewActivity.applyDarkMode(navBarColor, webViewActivity.savedSettings.savedDarkStart, darkWeb)
    val savedWeb = webViewActivity.pageState.savedThemeImg
    val savedThemeImg = BrowserSettings.themeImg.value
    if (savedWeb != savedThemeImg || webViewActivity.savedSettings.savedImgBright != BrowserSettings.imgBright.value) {
        webViewActivity.pageState.savedThemeImg = savedThemeImg
        webViewActivity.savedSettings.savedImgBright = BrowserSettings.imgBright.value
        val page: WebNestView? = if (!darkApplied) webViewActivity.currentPage else null
        if (!darkApplied && page != null) {
            page.applyDarkImageStyle(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost)
        }
    }
    if (AppState.webViewHint == 1 && ZtriSettings.guideDark.value && AppState.darkWeb && !webViewActivity.savedSettings.savedDarkWeb) {
        webViewActivity.showDarkConfirmDialog()
    }
    val darkPage = ColorUtil.isDarkPage(webViewActivity.onStartPage)
    if (webViewActivity.savedSettings.savedDarkStart != darkPage) {
        webViewActivity.snapshotDisplayPrefs(darkPage)
        return
    }
    val themeColor = webViewActivity.pageThemeColor()
    if (webViewActivity.savedSettings.savedThemeColor != themeColor) {
        webViewActivity.applyPageBarColor(themeColor, webViewActivity.pageThemeLight())
    }
    webViewActivity.snapshotDisplayPrefs(darkPage)
}

internal fun applyTheme(webViewActivity: WebViewActivity) {
    if (webViewActivity.currentPage == null) {
        return
    }
    if (isDarkMode()) {
        webViewActivity.onThemeChanged(false)
    } else {
        saveQuickBack(webViewActivity.appContext, true)
        webViewActivity.onThemeChanged(true)
    }
}

internal fun comicNavScript(webViewActivity: WebViewActivity, navMode: Int = 0) {
    val selector: String?
    var cssSelector: String? = null
    if (navMode == 0) {
        selector = "span[class='page-desc']"
    } else {
        selector = if (navMode == 1) "div[class='mobile-navbar-inner']" else null
    }
    if (selector != null) {
        if (navMode == 0) {
            cssSelector =
                "float:right;width:28px;height:28px;padding:0;border:2px solid #818181;border-radius:14px;font-size:18px;text-align:center;color:white;background:black;"
        } else if (navMode == 1) {
            cssSelector =
                "margin-top:8px;margin-left:10px;width:28px;height:28px;padding:0;border:none;border-radius:14px;font-size:18px;font-weight:bold;text-align:center;color:white;background:black;"
        }
        if (cssSelector == null) {
            return
        }
        val sb = StringBuilder(("(function(){var ele=document.querySelector(\"")).append(selector).append("\");if(!ele)return;for(var i=0;i<ele.childNodes.length;i++){var bid=ele.childNodes[i].id;if(bid=='sb_comic_view')return;}var btn=document.createElement(\"button\");btn.id='sb_comic_view';btn.innerHTML='⛶';btn.style='").append(cssSelector).append("';btn.onclick=function(e){e.stopPropagation();android.onComicView(")
        sb.append(navMode)
        sb.append(");};ele.appendChild(btn);})();")
        evalJs(webViewActivity.currentPage, sb.toString(), true)
    }
}

internal fun pinterestBodyReset(webViewActivity: WebViewActivity) {
    val pageHost = webViewActivity.pageState.pageHost
    if (pageHost.isNullOrEmpty() || !pageHost.startsWith("www.pinterest.")) return
    val page = webViewActivity.currentPage ?: return
    page.evaluateJavascript("document.body.style='';", null)
}

internal fun clearLongPressScript(webViewActivity: WebViewActivity) {
    evalJs(
        webViewActivity.currentPage,
        JsAssets.text("long_press_block"),
        true
    )
}

internal fun actionModeMenuClick(webViewActivity: WebViewActivity): MenuItem.OnMenuItemClickListener {
    fun selectedTextCallback(): ValueCallback<String> {
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                val valueText = value
                if (webViewActivity.currentPage == null) {
                    return
                }
                webViewActivity.translateState.actionModeMenuClickText = stripQuotes(valueText)
                evalJs(
                    webViewActivity.currentPage,
                    "(function(){var tag='onActionTrans';var val=window.getSelection().toString();android.onJsResult(tag,val);})();",
                    true
                )
            }
        }
    }
    return object : MenuItem.OnMenuItemClickListener {
        override fun onMenuItemClick(menuItem: MenuItem): Boolean {
            val currentPage = webViewActivity.currentPage ?: return true
            currentPage.evaluateJavascript(
                "document.documentElement.lang",
                selectedTextCallback()
            )
            return true
        }
    }
}

internal fun bodySizeListener(webViewActivity: WebViewActivity): ImageSizeListener {
    return object : ImageSizeListener {
        override fun onSize(view: View?, width: Int, height: Int) {
            webViewActivity.checkWindowBackground()
            if (!TtsSettings.handMode.value) return
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { handModeLayout(webViewActivity) }
        }
    }
}

internal fun pageTouchListener(webViewActivity: WebViewActivity): MyTouchListener {
    return object : MyTouchListener {
        override fun onPull(x: Float, y: Float, action: Int): Boolean {
            if (webViewActivity.pageState.pinchActive) return false
            val pullView = webViewActivity.pageState.pullView ?: return false
            if (webViewActivity.pageState.barOffset != 0) {
                pullView.resetSpinner()
                return false
            }
            val currentPage = webViewActivity.currentPage
            if (currentPage == null || !currentPage.coversPage()) {
                return pullView.onTouchStep(x, y, action)
            }
            webViewActivity.pageState.pullView?.resetSpinner()
            return false
        }
    }
}

internal fun prevBackListener(webViewActivity: WebViewActivity): WebViewActivity.PrevBackListener {
    return object : WebViewActivity.PrevBackListener {
        override fun onBack(isLong: Boolean) {
            val currentPage = webViewActivity.currentPage ?: return
            if (!isLong) {
                webViewActivity.updatePageProgress(currentPage.progress)
                webViewActivity.currentPage?.stopLoading()
            } else if (webViewActivity.tabsState.addTabAnim) {
                webViewActivity.tabsState.tabUndoAllowed = BrowserSettings.tabRestore.value
            }
        }
    }
}

internal fun scrollBarListener(webViewActivity: WebViewActivity): MyScrollBar.ScrollBarListener {
    return object : MyScrollBar.ScrollBarListener {
        override fun scrollTo(position: Int) {
            val currentPage = webViewActivity.currentPage ?: return
            currentPage.scrollTo(0, position)
        }

        override fun scrollPos(): Int {
            val currentPage = webViewActivity.currentPage ?: return 0
            return currentPage.scrollTop
        }

        override fun onDragEnd() {
        }

        override fun scrollRange(): Int {
            val currentPage = webViewActivity.currentPage ?: return 0
            return currentPage.scrollRange
        }

        override fun scrollExtent(): Int {
            val currentPage = webViewActivity.currentPage ?: return 0
            return currentPage.scrollExtent
        }
    }
}

class BackPageClient(val wa: WebViewActivity) : WebViewClient() {

    override fun doUpdateVisitedHistory(webView: WebView?, url: String?, isReload: Boolean) {
        (webView as? WebNestView)?.historyVisited()
    }

    private fun backPage() {
        val webViewActivity = wa
        val backPageClientPage = webViewActivity.pageState.backPageClientPage
        webViewActivity.pageState.backPageClientPage = null
        if (backPageClientPage == null) {
            return
        }
        backPageClientPage.applyPageStyle(true, backPageClientPage.backNav.backIndex, null)
        if (BrowserSettings.adsBlock.value) {
            backPageClientPage.blocking.startAdsClean(backPageClientPage.backNav.backUrl, backPageClientPage.backNav.backHost, false)
        }
        flushCookies(webViewActivity.appContext, false)
    }

    private fun backFinished() {
        val webViewActivity = wa
        val backFinishedPage = webViewActivity.pageState.backFinishedPage
        webViewActivity.pageState.backFinishedPage = null
        if (backFinishedPage == null) {
            return
        }
        backFinishedPage.applyPageStyle(true, backFinishedPage.backNav.backIndex, null)
        if (BrowserSettings.adsBlock.value) {
            backFinishedPage.blocking.startAdsClean(backFinishedPage.backNav.backUrl, backFinishedPage.backNav.backHost, false)
        }
        flushCookies(webViewActivity.appContext, false)
    }

    private fun pause() {
        val webViewActivity = wa
        val backHiddenPage = webViewActivity.pageState.backHiddenPage
        webViewActivity.pageState.backHiddenPage = null
        if (backHiddenPage == null) return
        val backFrame = backHiddenPage.backNav.backFrame ?: return
        if (backFrame.visibility != View.INVISIBLE) return
        backHiddenPage.onPause()
        backFrame.setVisibility(View.GONE)
    }

    override fun onPageFinished(webView: WebView?, url: String?) {
        // the back page is hidden: no loading indicator
        val webViewActivity: WebViewActivity? = wa
        val backFinishedPage: WebNestView? = webView as? WebNestView ?: return
        if (webViewActivity == null) {
            return
        }
        webViewActivity.syncJsBridge(webView, url)
        if (backFinishedPage == null) {
            return
        }
        backFinishedPage.backNav.backUrl = url
        webViewActivity.pageState.backFinishedPage = backFinishedPage
        webViewActivity.runInBackground(Runnable { backFinished() })
        if (BrowserSettings.enableJs.value) {
            backFinishedPage.applyJsBlock(url, backFinishedPage.backNav.backHost, true)
        }
        val backFrame = backFinishedPage.backNav.backFrame
        if (backFrame == null || backFrame.visibility != View.INVISIBLE) {
            return
        }
        webViewActivity.pageState.backHiddenPage = backFinishedPage
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post { pause() }
    }

    override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
        // the back page is hidden: no loading indicator
        val webViewActivity: WebViewActivity? = wa
        val backPageClientPage: WebNestView? = webView as? WebNestView ?: return
        if (webViewActivity == null) {
            return
        }
        webViewActivity.syncJsBridge(webView, url)
        if (backPageClientPage == null) {
            return
        }
        backPageClientPage.backNav.backUrl = url
        webViewActivity.pageState.backPageClientPage = backPageClientPage
        webViewActivity.runInBackground(Runnable { backPage() })
        if (BrowserSettings.enableJs.value) {
            backPageClientPage.applyJsBlock(url, backPageClientPage.backNav.backHost, false)
        }
    }

    override fun onRenderProcessGone(
        webView: WebView?,
        renderProcessGoneDetail: RenderProcessGoneDetail?
    ): kotlin.Boolean {
        onPageRenderGone(webView, renderProcessGoneDetail)
        return true
    }

    override fun shouldInterceptRequest(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): WebResourceResponse? {
        if (webView != null && (webView is WebNestView)) {
            val page = webView
            if (webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                val webViewActivity = wa
                webViewActivity.syncJsBridge(webView, url)
                val webResourceResponse: WebResourceResponse? = if (ZoneSettings.userFont.value) userFontResponse(webViewActivity.appContext, url) else null
                if (ZoneSettings.userFont.value && webResourceResponse != null) {
                    return webResourceResponse
                }
                val backUrl = page.backNav.backUrl
                val backHost = page.backNav.backHost
                val adsData = if (BrowserSettings.adsBlock.value) DataBookAds.instance(webViewActivity.appContext)
                    .hasSiteOf(backUrl, backHost) else true
                val siteFixMode = webViewActivity.siteFixModeFor(backHost)
                if (!adsData) {
                    val webClean = webViewActivity.miscState.webClean
                    val webResourceResponse = if (webClean == null) null else webClean.intercept(
                        webViewActivity.appContext,
                        webView,
                        webResourceRequest,
                        backUrl,
                        backHost,
                        url,
                        siteFixMode
                    )
                    if (webResourceResponse != null) {
                        return webResourceResponse
                    }
                } else if (siteFixMode != 0) {
                    return WebClean.blockPageResponse(
                        webViewActivity.appContext,
                        webResourceRequest,
                        url,
                        siteFixMode
                    )
                }
            }
        }
        return null
    }

    override fun shouldOverrideUrlLoading(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): kotlin.Boolean {
        if (webResourceRequest != null && webResourceRequest.url != null) {
            val url = webResourceRequest.url.toString()
            val webViewActivity = wa
            webViewActivity.syncJsBridge(webView, url)
            flushCookies(webViewActivity.appContext, true)
        }
        return false
    }
}
