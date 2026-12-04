package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.os.Message
import android.util.LruCache
import android.view.View
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.existsWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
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
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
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
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.insertTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.loadTabs
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.newUid
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.prevUid
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.setIcon
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg
import ch.opumlabs.opumbrowser.dialog.DialogViewRead
import ch.opumlabs.opumbrowser.dialog.DialogWebSelect
import ch.opumlabs.opumbrowser.dialog.openReader
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.filesSubdir
import ch.opumlabs.opumbrowser.main.FileNames.isRootPath
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.FileNames.pageTitleForFile
import ch.opumlabs.opumbrowser.main.FileNames.scriptNameFor
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.copyUri
import ch.opumlabs.opumbrowser.main.MainUrl.pathEnd
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.handleDownloadLink
import ch.opumlabs.opumbrowser.main.MainUtil.isKoreanLocale
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainWebDestroy.WebBusyListener
import ch.opumlabs.opumbrowser.main.Md5FileNameGenerator
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.youTubeAutoplayJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.StreamUtil.copyFileOrUri
import ch.opumlabs.opumbrowser.main.StreamUtil.openHttpConnection
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.UrlUtil.hostLabelUpper
import ch.opumlabs.opumbrowser.main.UrlUtil.hostNameOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.isFakeStream
import ch.opumlabs.opumbrowser.main.UrlSites.isHmgUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.main.UrlUtil.mimeForUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.shortHostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.siteNameOf
import ch.opumlabs.opumbrowser.main.UrlExtract.urlFromText
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeVideoId
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pull.MyPullView.OnRefreshListener
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.script.ScriptCache
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackItem
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebNestView.WebAnimListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebBackListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebStyleListener
import ch.opumlabs.opumbrowser.web.WebVideoFrame.VideoFrameListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.tabTitleFor
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.lang.Exception
import java.lang.StringBuilder
import java.util.UUID

/* Page tasks of the browser: the back-page chrome client, page scripts, bar refresh after a page change, page state and listeners, site fixes, playing videos, the full-screen video frame listener and small page dialogs. */

internal fun localWebViewClientTask(webViewActivity: WebViewActivity) {
    val retrying: Boolean
    if (!webViewActivity.videoState.isVideoPage || webViewActivity.videoState.videoRateOff) {
        retrying = false
    } else if (sameObject(webViewActivity.videoState.videoCheckUrl, webViewActivity.pageState.pageUrl)) {
        val page: WebNestView? = if (ZtwoSettings.youUnmute.value) webViewActivity.currentPage else null
        if (ZtwoSettings.youUnmute.value && page != null) {
            evalJs(
                page,
                "(function(){var ele=document.querySelector(\"button[class*='ytp-unmute']\");if(ele){ele.click();}})();",
                true
            )
        }
        retrying = false
    } else {
        webViewActivity.videoState.videoCheckUrl = webViewActivity.pageState.pageUrl
        youTubeAutoplayJs(webViewActivity.currentPage)
        retrying = webViewActivity.pageVideo.retryVideoRate()
    }
    webViewActivity.videoState.rateRetryPending = retrying
    if (retrying) {
        return
    }
    webViewActivity.resumeWebDestroy()
}

class BrowserVideoFrameListener(val wa: WebViewActivity) : VideoFrameListener {
    override fun activity(): WebViewActivity {
        return wa
    }

    fun pipFrameStep(): Runnable {
        return Runnable {
            val webViewActivity = wa
            webViewActivity.videoState.videoPip?.let { webVideoPip ->
                val webBody = webViewActivity.pageState.webBody
                val pageUrl = webViewActivity.pageState.pageUrl
                if (webBody != null) {
                    webVideoPip.layoutRtl = isRtl(webVideoPip.appContext)
                    webVideoPip.hostActivity = webViewActivity
                    webVideoPip.parentBody = webBody
                    webVideoPip.pageUrl = pageUrl
                    webVideoPip.videoId = youTubeVideoId(pageUrl)
                    webVideoPip.playState = 0
                    webVideoPip.setBackgroundColor(0xFF000000.toInt())
                    webVideoPip.parentBody?.addView(webVideoPip, -1, -1)
                    if (webVideoPip.appContext == null) {
                        return@Runnable
                    }
                    webVideoPip.post { webVideoPip.attachWeb() }
                }
            }
        }
    }

    override fun onDownload() {
        val guideDown = ReadSettings.guideDown.value
        val webViewActivity = wa
        if (guideDown) {
            webViewActivity.showDownGuideDialog()
        } else {
            webViewActivity.runDownAction(0)
        }
    }

    fun onFrame(position: Long) {
        wa.videoState.videoPip?.setYouPos(position)
    }
}

internal fun applyPageScriptsTask(webViewActivity: WebViewActivity): Runnable {
    fun applyPageScripts() {
        val retrying: Boolean
        if (!webViewActivity.videoState.isVideoPage || webViewActivity.videoState.videoRateOff) {
            retrying = false
        } else {
            youTubeAutoplayJs(webViewActivity.currentPage)
            retrying = webViewActivity.pageVideo.retryVideoRate()
        }
        webViewActivity.videoState.rateRetryPending = retrying
        if (retrying) {
            return
        }
        webViewActivity.resumeWebDestroy()
    }
    return Runnable {
        if (webViewActivity.currentPage != null) {
            webViewActivity.applyPageStyle()
            val page: WebNestView? = if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value) webViewActivity.currentPage else null
            if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value && page != null) {
                page.blocking.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, true)
            }
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { applyPageScripts() }
        }
    }
}

class BackPageChromeClient(val wa: WebViewActivity) : WebChromeClient() {

    private fun redrawTab() {
        val webViewActivity = wa
        val redrawTabIndex = webViewActivity.tabsState.redrawTabIndex
        val webTabBarAdapter = webViewActivity.tabsState.tabBar ?: return
        webTabBarAdapter.redrawAt(webTabBarAdapter.barPosOf(redrawTabIndex))
    }

    override fun onReceivedIcon(webView: WebView?, bitmap: Bitmap?) {
        if (webView == null || webView !is WebNestView) {
            return
        }
        val backIndex = (webView).backNav.backIndex
        wa.onPageIcon(webView, bitmap, backIndex, true)
    }

    override fun onReceivedTitle(webView: WebView?, title: String?) {
        if (webView == null || webView !is WebNestView) {
            return
        }
        val page = webView
        val backIndex = page.backNav.backIndex
        val webViewActivity = wa
        val tabItems = webViewActivity.tabsState.tabItems
        if (tabItems == null || backIndex < 0 || backIndex >= tabItems.size) {
            return
        }
        val url = webView.url
        if (url.isNullOrEmpty()) {
            return
        }
        val pageTitle = webViewActivity.pageTitleOf(webView, url)
        webViewActivity.tabItemAt(backIndex)?.let { tab ->
            tab.tabUrl = url
            tab.tabTitle = pageTitle
            tab.deskMode = page.deskMode
            webViewActivity.pageTabs.loadTabItemAsync(tab)
            if (webViewActivity.tabsState.tabBar != null) {
                webViewActivity.tabsState.redrawTabIndex = backIndex
                val webBody = webViewActivity.pageState.webBody
                if (webBody == null) {
                    return
                } else {
                    webBody.post { redrawTab() }
                }
            }
        }
        if (BrowserSettings.historyTime.value != 0) {
            if ((SyncSettings.secretMode.value && SecretSettings.secretHist.value == 0L) || START_URL == url) {
                return
            }
            webViewActivity.saveBookIcon(url, pageTitle, null, true, false)
        }
    }
}

internal fun refreshPageBarsTask(wa: WebViewActivity, urlChanged: Boolean = false, hostChanged: Boolean = false, videoHostEntered: Boolean = false) {
    val webViewActivity = wa
    if (videoHostEntered) {
        webViewActivity.barsState.barScroll?.setExpanded(false)
    } else if (hostChanged) {
        webViewActivity.barsState.barScroll?.setExpanded(true)
    }
    if (!urlChanged && webViewActivity.tabsState.tabBar == null) {
        webViewActivity.pageState.lastLoadUrl = null
        return
    }
    val webBody = webViewActivity.pageState.webBody
    if (webBody == null) {
        return
    }
    webBody.post(refreshTabBarTask(webViewActivity, urlChanged = urlChanged))
}

internal fun fakeTsCheck(wa: WebViewActivity, url: String? = null, page: String? = null) {
    val activity = wa
    if (url.isNullOrEmpty()) {
        return
    }
    var fake = false
    openHttpConnection(0, 0, activity.appContext, url, page, false)?.let { conn ->
        var `in`: InputStream? = null
        try {
            conn.doInput = true
            conn.connect()
            `in` = conn.inputStream
            val head = ByteArray(48)
            `in`.read(head, 0, 48)
            val headText = String(head)
            fake = !headText.isNullOrEmpty() && headText.contains("FFmpeg")
        } catch (_: Exception) {
            fake = false
        }
        try {
            if (`in` != null) {
                `in`.close()
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityPageTasks.fakeTsCheck", e)
        }
        conn.disconnect()
    }
    if (!fake) {
        activity.pageState.fakeTsMisses++
        return
    }
    activity.pageState.fakeTsMisses = 0
    activity.pageVideo.findPageVideos("tsfake:" + url, page, null, null)
}

/**
 * Opens the reader on the current page, or with [stored] on a saved read-later article ([readLaterId], last read to
 * [readLaterStart] percent) without reading any page.
 */
internal fun showViewReadDialog(wa: WebViewActivity, url: String? = null, title: String? = null, showQuickAddDialogQuickItem: ch.opumlabs.opumbrowser.quick.QuickItem? = null, fromHtml: Boolean = false, transOn: Boolean = false, stored: ReaderExtract.Result? = null, readLaterId: Long = -1L, readLaterStart: Int = 0) {
    val webViewActivity = wa
    val quickItem = showQuickAddDialogQuickItem
    webViewActivity.quickState.quickAddDialogOpen = false
    if (webViewActivity.dialogsState.viewReadDialog != null || webViewActivity.webCoord == null) {
        return
    }
    val dialogViewRead = DialogViewRead(webViewActivity)
    webViewActivity.dialogsState.viewReadDialog = dialogViewRead
    dialogViewRead.storedArticle = stored
    dialogViewRead.readLaterId = readLaterId
    dialogViewRead.readLaterStart = readLaterStart
    dialogViewRead.openReader(
        webViewActivity,
        webViewActivity.pageState.webBody,
        url,
        title,
        quickItem,
        fromHtml,
        webViewActivity.barsState.topBarColor,
        webViewActivity.barsState.bottomBarColor,
        webViewActivity.barsState.windowBgColor,
        transOn,
        readDialogListener(webViewActivity)
    )
}

internal fun showIntentSnackbar(wa: WebViewActivity, pendingIntent: android.content.Intent? = null) {
    val webViewActivity = wa
    val intent = pendingIntent
    if (webViewActivity.isAnyDialogOpen() || intent == null) {
        return
    }
    val snackItem = SnackItem()
    snackItem.intent = intent
    webViewActivity.pageButtons.updateUpButton(false)
    webViewActivity.closeAllSnackbars()
    val appBlockSnackbar = MySnackbar(webViewActivity)
    webViewActivity.barsState.appBlockSnackbar = appBlockSnackbar
    appBlockSnackbar.setAppBarView(webViewActivity.barsState.barScroll)
    webViewActivity.barsState.appBlockSnackbar?.snackItem = snackItem
    webViewActivity.barsState.appBlockSnackbar?.setActivity(webViewActivity)
    webViewActivity.barsState.appBlockSnackbar?.showWithButton(
        webViewActivity.webCoord,
        AppR.string.app_block_noti,
        1,
        showIntentSnackbarListener(webViewActivity)
    )
}

internal fun showSetMsgDialog(webViewActivity: WebViewActivity): Runnable {
    fun showScriptInstall() {
        var lockType: Int = 0
        val dialogSetMsg: DialogSetMsg? = if (webViewActivity.isClosing) null else webViewActivity.dialogsState.scriptInstallDialog
        if (webViewActivity.isClosing || dialogSetMsg != null) {
            return
        }
        val scriptInstallUrl = webViewActivity.dialogsState.scriptInstallUrl
        val scriptAlreadyInstalled = webViewActivity.barsState.scriptAlreadyInstalled
        val scriptName = scriptNameFor(webViewActivity.appContext, scriptInstallUrl)
        val sb = StringBuilder("< ")
        sb.append(webViewActivity.getString(AppR.string.user_script_title))
        sb.append(" >\n")
        if (!scriptName.isNullOrEmpty()) {
            sb.append(scriptName)
            sb.append("\n")
        }
        sb.append(webViewActivity.getString(AppR.string.install_confirm))
        if (scriptAlreadyInstalled) {
            sb.append("\n")
            sb.append(webViewActivity.getString(AppR.string.already_install))
            lockType = AppR.string.update
        } else {
            lockType = AppR.string.install
        }
        val scriptInstallDialog = DialogSetMsg(
            webViewActivity,
            sb.toString(),
            lockType,
            showUpdateScriptDialog(webViewActivity)
        )
        webViewActivity.dialogsState.scriptInstallDialog = scriptInstallDialog
        scriptInstallDialog.setOnDismissListener(scriptInstallDialogDismissed(webViewActivity))
    }
    return Runnable {
        val context = webViewActivity.appContext
        val scriptInstallUrl = webViewActivity.dialogsState.scriptInstallUrl
        val dbBookScript = DbBookScript.cached
        var scriptOn = false
        if (!scriptInstallUrl.isNullOrEmpty()) {
            if (DbUtil.existsWhere(
                    DbBookScript.get(context).writableDatabase,
                    "DbBookScript_table",
                    null,
                    "_downurl=?",
                    arrayOf<String?>(scriptInstallUrl)
                ) == 1
            ) {
                scriptOn = true
            }
        }
        webViewActivity.barsState.scriptAlreadyInstalled = scriptOn
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { showScriptInstall() }
    }
}

internal fun restoreTabFromUrl(wa: WebViewActivity, url: String? = null) {
    val webViewActivity = wa
    val secretMode = !SyncSettings.secretMode.value
    val saved = loadTabs(webViewActivity.appContext, secretMode)
    val size = if (saved != null) saved.size else 0
    val tab = WebTabItem()
    tab.uid = DbBookTab.newUid(saved)
    tab.parentId = DbBookTab.prevUid(size, saved)
    tab.position = size
    tab.tabUrl = url
    tab.tabTitle = WebViewActivity.tabTitleFor(webViewActivity.appContext, tab)
    tab.deskMode = BrowserSettings.deskLock.value
    insertTab(webViewActivity.appContext, tab, secretMode)
    if (SyncSettings.secretMode.value) {
        SyncSettings.editLocal { set(SyncSettings.normalIndex, size) }
    } else {
        PrefSync.currentSecretIndex = size
    }
    webViewActivity.switchSecretMode(secretMode)
}

fun WebViewActivity.attachPageListeners(webNestFrame: WebNestFrame?, webNestView: WebNestView?, index: Int) {
    if (index == 2 || webNestView == null) {
        return
    }
    if (index == 0) {
        webNestView.setWebViewClient(BrowserWebViewClient(this))
        webNestView.webChromeClient = BrowserChromeClient(this)
    }
    webNestView.setDownloadListener(PageDownloadListener(this))
    webNestView.setListener(pageViewListener(this))
    attachAnimListener(webNestView)
    webNestFrame?.setListener(pageFrameListener(this))
    registerForContextMenu(webNestView)
}

fun WebViewActivity.refreshPageState() {
    val urlChanged = pageState.urlChanged
    val hostChanged = pageState.hostChanged
    val videoHostEntered = pageState.videoHostEntered
    if (this.currentPage == null) {
        pageState.lastLoadUrl = null
        return
    }
    refreshStartPage()
    pageButtons.updateUpButton(true)
    val page = this.currentPage
    if (page != null) {
        pageBars.updateDownBadge()
        if (videoFrame == null || videoState.videoMode != VideoSource.INSTAGRAM) {
            val otherDownUrl: kotlin.Boolean = WebNestView.isOtherDownUrl(page.media.downUrl, pageState.pageUrl)
            val currentPage = this.currentPage
            if (otherDownUrl) {
                currentPage?.media?.resetMedia(null)
                videoState.videoDownFound = false
                videoFrame?.setVideoDown(false)
            } else if (!page.media.downVideo.isNullOrEmpty()) {
                videoState.videoDownFound = true
                videoFrame?.setVideoDown(true)
            }
            if (otherDownUrl) {
                pageButtons.updateImageButton(false)
            } else {
                pageButtons.updateImageButton(true)
            }
        } else {
            val isRootPath = !FileNames.isRootPath(pageState.pageUrl)
            videoState.videoDownFound = isRootPath
            videoFrame?.setVideoDown(isRootPath)
        }
        if (pageState.freshLoad) {
            pageState.freshLoad = false
        } else {
            webCoord?.post(refreshPageStateTask(this))
        }
    }
    pageButtons.updateImageButton(true)
    pageButtons.showUserButtons(true)
    if (!ZtwoSettings.quickDown.value) {
        pageButtons.updateRssButton(true)
    }
    pageButtons.updateZoomButton(true)
    if (onStartPage) {
        finishProgress()
    } else {
        offerScriptInstall(pageState.pageUrl)
    }
    if (!urlChanged && !hostChanged && tabsState.tabBar == null) {
        pageState.lastLoadUrl = null
        return
    }
    val webBody = pageState.webBody ?: return
    webBody.post { refreshPageBarsTask(this, urlChanged = urlChanged, hostChanged = hostChanged, videoHostEntered = videoHostEntered) }
}

fun WebViewActivity.rssButtonAllowed(): kotlin.Boolean {
    val page = currentPage
    return !SyncSettings.splash.value && page != null && onStartPage && !page.startEditing() && dialogsState.newsSearchDialog == null && dialogsState.downUrlDialog == null && !quickState.editingAddress && !barsState.keyboardOpen && quickState.favourites == null && videoFrame == null &&
        // news lives on its own page (2026-11-19): the button shows there only, not over the shortcuts
        page.startHost?.news?.onTop == true
}

fun WebViewActivity.playVideoUrl(source: String?, videoListListenerFlag: kotlin.Boolean, mode: Int) {
    val videoUrl: String?
    val fakeStream: kotlin.Boolean
    if (currentPage == null) {
        return
    }
    if (URLUtil.isNetworkUrl(source)) {
        videoUrl = source
        fakeStream = false
    } else {
        fakeStream = isFakeStream(source)
        videoUrl = firstUrlIn(source)
        if (!URLUtil.isNetworkUrl(videoUrl)) {
            showToast(this, AppR.string.not_support_video)
            return
        }
    }
    if (!fakeStream) {
        if ((videoListListenerFlag == true)) {
            openTextViewer(videoUrl, pageTitleOf(currentPage, videoUrl))
            return
        }
        val mime = mimeForExt(fileExtOf(videoUrl, false))
        if (!mime.isNullOrEmpty() && mime.startsWith("text")) {
            openTextViewer(videoUrl, pageTitleOf(currentPage, videoUrl))
            return
        }
    }
    if (fakeStream || !(videoUrl ?: return).endsWith(".gif")) {
        playVideoInPlayer(videoUrl, source, mode == 2)
    } else {
        requestImagePreview(videoUrl, null, false)
    }
}

fun WebViewActivity.restorePageItem() {
    val pageItem = barsState.pageItem
    val animPageIndex = barsState.animPageIndex
    barsState.pageItem = null
    val webNestFrame: WebNestFrame? = tabsState.currentFrame
    if (pageItem == null || webNestFrame == null) return
    val page = this.currentPage ?: return
    val deskMode = page.deskMode
    var currentPage = pageItem.webNestView
    if (currentPage == null) {
        currentPage = webNestFrame.createPageAt(animPageIndex)
        if (currentPage != null && !currentPage.blank.blankPageUrl.isNullOrEmpty()) {
            currentPage.setBarColors(pageThemeColor(), pageThemeLight())
        }
    }
    if (currentPage != null) {
        this.currentPage = currentPage
        tabsState.currentFrame?.pageIndex = animPageIndex
    }
    if (tabsState.layoutRtl) {
        this.currentPage?.resetSwipeShade()
        tabsState.currentFrame?.resetFakeX()
    }
    var url = this.currentPage?.url
    if (url.isNullOrEmpty()) {
        url = this.currentPage?.validPageUrl
    }
    val urlEmpty = url.isNullOrEmpty()
    val currentTabIndex = this.currentTabIndex
    if (urlEmpty) {
        tabItemAt(currentTabIndex)?.let { tab ->
            url = tab.tabUrl
        }
    } else {
        tabItemAt(currentTabIndex)?.let { tab ->
            tab.tabUrl = url
            tab.tabTitle = pageTitleOf(this.currentPage, url)
            tab.deskMode = deskMode
            pageTabs.loadTabItemAsync(tab)
        }
    }
    barsState.restoreDeskMode = deskMode
    pageState.restoredPageUrl = url
}

fun WebViewActivity.pageTitleOf(webView: WebView?, pageUrl: String?): String? {
    if (webView != null) {
        val title = webView.title
        if (!title.isNullOrEmpty()) {
            val siteName = UrlUtil.siteNameOf(title, false)
            if (!siteName.isNullOrEmpty()) {
                return siteName
            }
        }
    }
    val hostLabel = hostLabelUpper(hostNameOf(pageUrl, true))
    return if (!hostLabel.isNullOrEmpty()) hostLabel else getString(AppR.string.no_title)
}

fun WebViewActivity.openTextLink(url: String?): kotlin.Boolean {
    val host = hostOfUrl(url, true)
    if (url == null || host.isNullOrEmpty()) {
        return false
    }
    if (host == "github.com") {
        if (url.endsWith("?raw=true")) {
            openTextViewer(url, pageTitleOf(currentPage, url))
            return true
        }
    } else if (host == "raw.githubusercontent.com") {
        val mime = mimeForUrl(url)
        if (!mime.isNullOrEmpty() && mime.startsWith("text")) {
            openTextViewer(url, pageTitleOf(currentPage, url))
            return true
        }
    } else if (host.contains("easylist") && url.endsWith(".txt")) {
        openTextViewer(url, pageTitleOf(currentPage, url))
        return true
    }
    return false
}

fun WebViewActivity.playVideoInPlayer(url: String?, referer: String?, externalFlag: kotlin.Boolean) {
    if (barsState.playVideoInPlayerBusy) {
        return
    }
    val playVideoInPlayerTask = this.pageVideo.playVideoInPlayerTask(external = (externalFlag) == true, url = url, referer = referer)
    barsState.playVideoInPlayerJob = this.startJob {
        nextTurn()
        playVideoInPlayerTask.run()
    }
}

fun WebViewActivity.detectSiteFix() {
    if (currentPage == null) {
        return
    }
    translateState.transCheckedUrl = pageState.pageUrl
    barsState.siteFixMode = 0
    val pageHost = pageState.pageHost
    if (!pageHost.isNullOrEmpty()) {
        if (pageHost.endsWith("reddit.com")) {
            barsState.siteFixMode = 1
        } else if (pageHost.endsWith("github.com")) {
            barsState.siteFixMode = 2
        }
    }
    val siteFixMode = barsState.siteFixMode
    pageState.siteFixModeNow = siteFixMode
    if (siteFixMode == 0) {
        evalJs(
            currentPage,
            "(function(){android.onDocHtml(document.documentElement.innerHTML);})();",
            true
        )
        return
    }
    resetTranslate(false)
    currentPage?.prepareReload()
    stopTts()
}

class BackTabClient() : WebViewClient() {
    override fun onRenderProcessGone(
        webView: WebView?,
        renderProcessGoneDetail: RenderProcessGoneDetail?
    ): Boolean {
        onPageRenderGone(webView, renderProcessGoneDetail)
        return true
    }
}

internal fun webBackListener(webViewActivity: WebViewActivity): WebBackListener {
    fun injectScripts() {
        webViewActivity.injectUserScripts(true)
        if (!webViewActivity.videoState.isVideoPage || webViewActivity.videoState.videoRateOff) {
            webViewActivity.resumeWebDestroy()
            return
        }
        val handler = webViewActivity.mainHandler ?: return
        handler.post { localWebViewClientTask(webViewActivity) }
    }
    return object : WebBackListener {
        override fun onBack() {
            val userScript = PdfSettings.userScript.value
            if (userScript || (webViewActivity.videoState.isVideoPage && !webViewActivity.videoState.videoRateOff)) {
                webViewActivity.runInBackground(Runnable { injectScripts() })
            } else {
                webViewActivity.resumeWebDestroy()
            }
        }
    }
}

internal fun refreshPageStateTask(webViewActivity: WebViewActivity): Runnable {
    fun applySnsFixes() {
        webViewActivity.applySnsFixes()
    }
    return Runnable {
        webViewActivity.runInBackground(Runnable { applySnsFixes() })
    }
}

internal fun webAnimListener(webViewActivity: WebViewActivity): WebAnimListener {
    return object : WebAnimListener {
        override fun onAnimEnd(direction: Int, forward: Boolean) {
            webViewActivity.finishPageChange(direction, forward, null)
        }
    }
}

internal fun webBusyListener(webViewActivity: WebViewActivity): WebBusyListener {
    return object : WebBusyListener {
        override fun isBusy(): Boolean {
            if (webViewActivity.gestureState.touchInProgress || webViewActivity.barsState.keyboardOpen || webViewActivity.barsState.keyboardHiding) {
                return true
            }
            return webViewActivity.pageBars.isBarUpdatePending()
        }
    }
}

internal fun syncJsBridgeTask(wa: WebViewActivity, view: android.webkit.WebView? = null, url: String? = null) {
    val webViewActivity = wa
    val webView = view
    if (webView == null) {
        return
    }
    if (url.isNullOrEmpty() || !url.startsWith("http://")) {
        webView.addJavascriptInterface(BrowserJsInterface(webViewActivity), "android")
    } else {
        webView.removeJavascriptInterface("android")
    }
}

internal fun textZoomNudge2(webViewActivity: WebViewActivity) {
    webViewActivity.refreshPageState()
}

internal fun webStyleListener(webViewActivity: WebViewActivity): WebStyleListener {
    return object : WebStyleListener {
        override fun onStyleApplied() {
            // Style applied: refresh, and on the known comic sites start the image-list helper.
            val act = webViewActivity
            act.checkPageLanguage(true)
            val host = act.pageState.pageHost
            if (host.isNullOrEmpty()) {
                return
            }
            if (host.startsWith("manatoki")) {
                if (host.endsWith(".net")) {
                    act.miscState.comicHitomiPage = false
                    act.runInBackground { comicDetectScript(act) }
                }
            } else if (host.startsWith("newtoki")) {
                if (host.endsWith(".com")) {
                    act.miscState.comicHitomiPage = false
                    act.runInBackground { comicDetectScript(act) }
                }
            } else if (host.endsWith("hitomi.la") && UrlSites.isHmgUrl(act.pageState.pageUrl)) {
                act.miscState.comicHitomiPage = true
                act.runInBackground { comicDetectScript(act) }
            }
        }
    }
}

internal fun applyPageBarColor(wa: WebViewActivity, barColorSource: Int = 0): Runnable {
    return Runnable {
        val webViewActivity = wa
        webViewActivity.applyPageBarColor(webViewActivity.bridgeState.pageBarColor, barColorSource)
    }
}

internal fun updateProgress(webViewActivity: WebViewActivity) {
    webViewActivity.updatePageProgress(webViewActivity.pageState.pageProgress)
}

internal fun applyPageColors(webViewActivity: WebViewActivity) {
    webViewActivity.updateWindowBgColor(webViewActivity.pageThemeColor(), webViewActivity.pageThemeLight())
}

internal fun noOpClick(): View.OnClickListener {
    return View.OnClickListener { view ->
    }
}

internal fun zoomButtonListener(webViewActivity: WebViewActivity): FltViewListener {
    return object : FltViewListener {
        override fun onTap(view: View?, button: Int) {
            webViewActivity.applyTextZoom()
        }

        override fun onGone() {
            webViewActivity.hideMoveHint()
        }

        override fun onLongPress(view: View?) {
            webViewActivity.showMoveHint(view)
        }
    }
}

internal fun onRefreshListener(webViewActivity: WebViewActivity): OnRefreshListener {
    return object : OnRefreshListener {
        override fun onRefresh() {
            webViewActivity.pageButtons.onRefreshButton()
        }
    }
}

fun WebViewActivity.pageScheme(url: String?): Int {
    val pageUrl = pageState.pageUrl
    if (!url.isNullOrEmpty() && !pageUrl.isNullOrEmpty()) {
        if (pageUrl.startsWith("https://")) {
            // a certificate the phone does not trust: a warning instead of the lock (2026-11-28)
            return if (currentPage?.certProblem() == true) 3 else 1
        }
        if (pageUrl.startsWith("file://")) {
            return 2
        }
    }
    return 0
}

fun WebViewActivity.pauseWebDestroy() {
    webDestroy?.paused = true
}

fun WebViewActivity.loadScriptCache() {
    var scriptCacheTime: Long = 0
    var cursor: Cursor? = null
    val context = appContext
    val dbBookScript = DbBookScript.cached
    if (!PdfSettings.userScript.value || context == null) {
        scriptCacheTime = 0
    } else {
        try {
            cursor = DbUtil.query(
                DbBookScript.get(context).writableDatabase,
                "DbBookScript_table",
                arrayOf<String?>("_time"),
                "_enabled=?",
                arrayOf<String?>("1"),
                null
            )
            if (cursor != null) {
                try {
                    if (cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex("_time")
                        scriptCacheTime = 0
                        do {
                            try {
                                scriptCacheTime += cursor.getLong(columnIndex)
                            } catch (e: Exception) {
                                AppLog.skipped("WebViewActivityPageTasks.loadScriptCache", e)
                            }
                        } while (cursor.moveToNext())
                    } else {
                        scriptCacheTime = 0
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityPageTasks.loadScriptCache", e)
                }
            } else {
                scriptCacheTime = 0
            }
        } catch (_: Exception) {
            cursor = null
        }
        cursor?.close()
        if (scriptCacheTime < 0) {
            scriptCacheTime = 0
        }
    }
    if (miscState.scriptCacheTime != scriptCacheTime) {
        miscState.scriptCacheTime = scriptCacheTime
        val scriptCache = miscState.scriptCache
        if (scriptCache != null) {
            val criteriaList = scriptCache.criteriaList
            scriptCache.criteriaList = null
            if (criteriaList != null) {
                try {
                    scriptCache.scriptsByUrl.clear()
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityPageTasks.loadScriptCache", e)
                }
            }
            miscState.scriptCache = null
        }
        miscState.scriptCacheUrl = null
        if (miscState.scriptCacheTime != 0L) {
            try {
                miscState.scriptCacheUrl = UUID.randomUUID().toString()
                val newScriptCache = ScriptCache()
                miscState.scriptCache = newScriptCache
                newScriptCache.loadCriteria(appContext)
                injectUserScripts(true)
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityPageTasks.loadScriptCache", e)
            }
        }
    }
}

fun WebViewActivity.startWebClean() {
    var webClean = miscState.webClean
    if (webClean == null) {
        webClean = MainApp.webClean(appContext, true)
        miscState.webClean = webClean
        if (webClean == null) {
            return
        }
    }
    val context = appContext
    webClean.listener = webCleanListener
    webClean.fullLists = isKoreanLocale()
    if (webClean.listener == null || webClean.started) {
        return
    }
    webClean.started = true
    ch.opumlabs.opumbrowser.web.filter.UboFilter.installServiceWorkerClient(context)
    Background.run(context, webClean.UserBlockCopyTask(context))
}

fun WebViewActivity.addJsBridge(webNestView: WebNestView?) {
    if (webNestView == null || webNestView.jsAdded) {
        return
    }
    webNestView.setJsAdded(true)
    webNestView.addJavascriptInterface(BrowserJsInterface(this), "android")
    webNestView.uboCosmetic = ch.opumlabs.opumbrowser.web.filter.UboCosmetic.attach(webNestView)
    // pages that claim a dark theme but stay light get the normal web dark mode (WebDarkFix)
    WebDarkFix.attach(webNestView)
    translateState.langCheckRunning = false
}

fun WebViewActivity.attachAnimListener(webNestView: WebNestView?) {
    if (webNestView != null) {
        webNestView.ensureWebViewClient()
        if (webNestView.anim.animListener != null) {
            return
        }
        webNestView.anim.setAnimListener(webAnimListener(this))
    }
}

fun WebViewActivity.urlSplitIndex(pageHost: String?, url: String?): Int {
    val length = if (pageState.fakeTsMisses > 10 || pageHost == null || pageHost.startsWith("manatoki") || pageHost.startsWith("newtoki")) 0 else url?.length ?: 0
    val splitIndex = if (pageState.fakeTsMisses > 10 || pageHost == null || pageHost.startsWith("manatoki") || pageHost.startsWith("newtoki") || length < 10) 0 else pathEnd(url)
    if (pageState.fakeTsMisses > 10 || pageHost == null || pageHost.startsWith("manatoki") || pageHost.startsWith("newtoki") || length < 10 || splitIndex < 10 || splitIndex >= length) {
        return 0
    }
    return splitIndex
}

fun WebViewActivity.refererForRequest(url: String?, webResourceRequest: WebResourceRequest?): String? {
    var referer: String? = null
    try {
        val requestHeaders = webResourceRequest?.requestHeaders ?: return null
        val refererText = requestHeaders["Referer"]
        try {
            val requestUrl = urlFromText(url)
            if (!requestUrl.isNullOrEmpty()) {
                val cached = requestHeaders["Origin"]
                if (cached.isNullOrEmpty()) return refererText
                val mainApp = MainApp.from(appContext) ?: return refererText
                try {
                    var lruCache = mainApp.hostCache
                    if (lruCache == null) {
                        lruCache = LruCache<String, String>(40)
                        mainApp.hostCache = lruCache
                    }
                    lruCache.put(requestUrl, cached)
                    UrlUtil.hostOfUrl(requestUrl, false)?.let { lruCache.put(it, cached) }
                    return refererText
                } catch (_: Exception) {
                    return refererText
                }
            }
            return refererText
        } catch (_: Exception) {
            referer = refererText
        }
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityPageTasks.refererForRequest", e)
    }
    return referer
}

fun WebViewActivity.removeCoverView() {
    val coverScrollYNow = pageState.coverScrollY
    pageState.coverScrollY = 0
    this.pageState.coverView?.let { coverView ->
        coverView.setBackground(null)
        this.pageState.coverView?.release()
        val webBody = pageState.webBody
        if (webBody != null) {
            floatingState.overlays?.removeView(this.pageState.coverView)
        }
        this.pageState.coverView = null
    }
    val webCoord = this.webCoord ?: return
    webCoord.startCapture(null, 0L, null)
    this.webCoord?.postDelayed({ restoreScroll(this, coverScrollY = coverScrollYNow) }, 300L)
}

fun WebViewActivity.isScriptHost(url: String?): kotlin.Boolean {
    if (url.isNullOrEmpty()) {
        return false
    }
    return url == miscState.scriptCacheUrl
}

fun WebViewActivity.openTextViewer(url: String?, title: String?) {
    if (miscState.openTextViewerBusy) {
        return
    }
    val openTextViewerTask = openTextViewerTask(this, url = url, title = title)
    miscState.openTextViewerJob = this.startJob {
        nextTurn()
        openTextViewerTask.run()
    }
}

fun WebViewActivity.isPortalHome(): kotlin.Boolean {
    val pageHost = pageState.pageHost
    if (pageHost.isNullOrEmpty()) {
        return false
    }
    if (pageHost.endsWith("instagram.com")) {
        val pageUrl = pageState.pageUrl
        return pageUrl != null && pageUrl.length < 27
    }
    if (pageHost.endsWith("naver.com")) {
        val pageUrl = pageState.pageUrl
        return pageUrl != null && pageUrl.length < 21
    }
    if (pageHost.endsWith("daum.net")) {
        return "https://m.daum.net/?nil_top=mobile" == pageState.pageUrl
    }
    return false
}

fun WebViewActivity.finishActionMode() {
    val actionMode = dialogsState.actionMode ?: return
    actionMode.finish()
    dialogsState.actionMode = null
}

fun WebViewActivity.resumeWebDestroy() {
    val mainWebDestroy = webDestroy ?: return
    mainWebDestroy.paused = false
    mainWebDestroy.start(false)
}

fun WebViewActivity.saveBookIcon(url: String?, title: String?, bitmap: Bitmap?, isBook: kotlin.Boolean, update: kotlin.Boolean) {
    runInBackground(saveBookIconTask(this, url = url, title = title, bitmap = bitmap, isBook = (isBook) == true, update = (update) == true))
}

internal fun savedPageLoad(webViewActivity: WebViewActivity): Runnable {
    fun loadSavedPageStep(checked: Boolean) {
        if (webViewActivity.currentPage == null) {
            return
        }
        webViewActivity.loadPageUrl(webViewActivity.pageState.pageUrl, false, true)
        webViewActivity.currentPage?.openUrl(webViewActivity.pageState.pageUrl, null)
        if (checked) {
            webViewActivity.currentPage?.setFileUrl(null, webViewActivity.pageState.pageUrl)
        } else {
            showToast(webViewActivity, AppR.string.fail)
        }
    }
    return Runnable {
        val pageUrl = webViewActivity.pageState.pageUrl
        if (webViewActivity.appContext != null && pageUrl != null) {
            val path = filesSubdir(
                webViewActivity.appContext,
                ".page"
            ) + "/" + Md5FileNameGenerator().generate(pageUrl) + ".mht"
            val fileReady =
                if (File(path).exists()) true else copyFileOrUri(webViewActivity.appContext, webViewActivity.pageState.pageUrl, path)
            if (fileReady) {
                webViewActivity.pageState.pageUrl = "file://" + path
            } else {
                webViewActivity.pageState.pageUrl = "about:blank"
            }
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { loadSavedPageStep(fileReady) }
        }
    }
}

internal fun saveBookIconTask(wa: WebViewActivity, url: String? = null, title: String? = null, bitmap: android.graphics.Bitmap? = null, isBook: Boolean = false, update: Boolean = false): Runnable {
    return object : Runnable {
        override fun run() {
            val saved: Boolean
            val webViewActivity = wa
            // start-page shortcuts of this site without a picture take the favicon too
            try { ch.opumlabs.opumbrowser.quick.QuickIcons.rememberVisit(webViewActivity.appContext, url, bitmap) } catch (e: Exception) { AppLog.skipped("WebViewActivityPageTasks.run", e) }
            if (isBitmapOk(bitmap)) {
                val shortHost = UrlUtil.shortHostOf(url)
                val context = webViewActivity.appContext
                val dbBookIcon = DbBookIcon.cached
                if (context == null || shortHost.isNullOrEmpty() || isYouTubeHost(shortHost) || !isBitmapOk(bitmap)) {
                    saved = isBook
                } else {
                    val now = System.currentTimeMillis()
                    val hostArgs = arrayOf<String?>(shortHost)
                    val writableDatabase = DbBookIcon.get(context).writableDatabase
                    val hostExists = DbUtil.existsWhere(
                        writableDatabase,
                        "DbBookIcon_table",
                        arrayOf<String?>("_icon"),
                        "_host=?",
                        hostArgs
                    )
                    if (hostExists != 0) {
                        saved = isBook
                        val contentValues = android.content.ContentValues().also { cv -> cv.put("_host", shortHost) }
                        contentValues.put("_time", now)
                        if (hostExists == 1) {
                            updateWhere(
                                writableDatabase,
                                "DbBookIcon_table",
                                contentValues,
                                "_host=?",
                                hostArgs
                            )
                        } else {
                            try {
                                val byteArrayOutputStream = ByteArrayOutputStream()
                                bitmap.compress(
                                    Bitmap.CompressFormat.PNG,
                                    100,
                                    byteArrayOutputStream
                                )
                                contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                                byteArrayOutputStream.close()
                                insert(writableDatabase, "DbBookIcon_table", contentValues)
                            } catch (e: Exception) {
                                AppLog.skipped("WebViewActivityPageTasks.run", e)
                            }
                        }
                    } else {
                        saved = isBook
                    }
                }
            } else {
                saved = isBook
            }
            if (saved) {
                val context = webViewActivity.appContext
                val currentPage = webViewActivity.currentPage
                val displayUrl = if (currentPage == null) url else currentPage.displayUrl(url)
                val dbBookHistory = DbBookHistory.cached
                if (BrowserSettings.historyTime.value != 0 && ((!SyncSettings.secretMode.value || SecretSettings.secretHist.value != 0L) && context != null)) {
                    val fileTitle = pageTitleForFile(context, displayUrl)
                    if (!fileTitle.isNullOrEmpty()) {
                        val now = System.currentTimeMillis()
                        val titleArgs = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey(), fileTitle)
                        val writableDatabase = DbBookHistory.get(context).writableDatabase
                        val titleExists = existsWhere(
                            writableDatabase,
                            "DbBookHistory_table",
                            null,
                            "_secret=? AND _path=?",
                            titleArgs
                        )
                        if (titleExists != 0) {
                            val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", fileTitle); cv.put("_title", title) }
                            contentValues.put("_time", now)
                            if (titleExists == 1) {
                                updateWhere(
                                    writableDatabase,
                                    "DbBookHistory_table",
                                    contentValues,
                                    "_secret=? AND _path=?",
                                    titleArgs
                                )
                            } else {
                                contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.dataNumber())
                                insert(writableDatabase, "DbBookHistory_table", contentValues)
                            }
                        }
                    }
                }
            }
            if (update) {
                setIcon(webViewActivity.appContext, bitmap, url)
                webViewActivity.dialogsState.historyDialog?.clearIcons()
            }
        }
    }
}

internal fun handleUrlOverrideTask(webViewActivity: WebViewActivity, url: String, linkKind: Int, referer: String) {
    val host = hostOf(url, true)
    val type = linkKind - 100
    webViewActivity.runStartAction(
        MainUtil.handleDownloadLink(
            webViewActivity,
            webViewActivity.appContext,
            webViewActivity.currentPage,
            webViewActivity.pageState.pageUrl,
            webViewActivity.pageState.pageHost,
            url,
            host,
            type
        ), referer
    )
}

internal fun localChromeClientTask(wa: WebViewActivity, popupMessage: android.os.Message? = null) {
    val webViewActivity = wa
    val message = popupMessage
    if (message == null) {
        webViewActivity.pageState.popupWindowPending = false
        return
    }
    flushCookies(webViewActivity.appContext, true)
    if (webViewActivity.pageState.popupPage != null) {
        webViewActivity.destroyPopupPage()
    }
    webViewActivity.finishProgress()
    val webCoord = webViewActivity.webCoord
    if (webCoord == null) {
        return
    }
    webCoord.post { createPopupPage(webViewActivity, localChromeClientTaskMessage = message) }
}

internal fun fileChooserTask(wa: WebViewActivity, fileChooserStartValue: Int = 0) {
    val webViewActivity = wa
    if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
        webViewActivity.deliverFileChooserResult(null)
        return
    }
    webViewActivity.dialogsState.webSelectDialog?.let { dialogWebSelect ->
        dialogWebSelect.dismiss()
        webViewActivity.dialogsState.webSelectDialog = null
    }
    var theme = AppR.style.DialogExpandTheme
    if (webViewActivity.isLandscapeScreen()) {
        theme = 0
    }
    val webSelectDialog =
        DialogWebSelect(webViewActivity, theme, fileChooserStartValue, BrowserWebSelectListener(webViewActivity))
    webViewActivity.dialogsState.webSelectDialog = webSelectDialog
    webSelectDialog.setOnDismissListener(WebSelectDialogDismissed(webViewActivity))
}

class OpenSavedPage(val webViewActivity: WebViewActivity,
                       val path: String?,
                       val title: String?
) : Runnable {

    private fun openSavedPageStep(fileSourceUrl: String, loaded: Boolean, fileUrl: String?) {
        val webViewActivity = this.webViewActivity
        if (webViewActivity.currentPage == null) {
            return
        }
        webViewActivity.openInCurrentPage(fileSourceUrl, null)
        if (loaded) {
            webViewActivity.currentPage?.setFileUrl(fileUrl, fileSourceUrl)
        } else {
            showToast(webViewActivity, AppR.string.fail)
        }
    }

    override fun run() {
        val webViewActivity = this.webViewActivity
        val pathNow = this.path
        if (webViewActivity.appContext != null && pathNow != null) {
            val md5FileNameGenerator = Md5FileNameGenerator()
            val path =
                filesSubdir(webViewActivity.appContext, ".page") + "/" + md5FileNameGenerator.generate(pathNow) + ".mht"
            val fileReady = if (File(path).exists()) true else MainUri.copyUri(
                webViewActivity.appContext,
                pathNow,
                path,
                true,
                false
            )
            val fileUrl = if (fileReady) ("file://" + path) else "about:blank"
            val handler = webViewActivity.mainHandler ?: return
            handler.post { openSavedPageStep(fileUrl, fileReady, title) }
        }
    }
}
