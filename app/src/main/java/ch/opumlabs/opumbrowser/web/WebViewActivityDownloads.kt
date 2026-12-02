package ch.opumlabs.opumbrowser.web

import android.database.Cursor
import android.view.View
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown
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
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import ch.opumlabs.opumbrowser.dialog.DialogVideoMenu
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.main.AppIntents.openInExternalApp
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.TextFormat.trimMemoryCaches
import ch.opumlabs.opumbrowser.main.UrlUtil.hasFragmentPage
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlSites.isEmgUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.isFakeStream
import ch.opumlabs.opumbrowser.main.UrlSites.isHmgUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.lofiUrl
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBoolNow
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebGridDialog
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.hasCustomZones
import java.lang.Exception

/*
 * The browser activity's downloads functions, moved out of `WebViewActivity` as
 * extension functions with unchanged bodies (grouped by the feature fields they use). The state still lives in
 * the activity; later sweeps move it into holders and give these functions real names.
 */

fun WebViewActivity.closeDownFontDialog() {
    val dialogDownFont = dialogsState.downFontDialog ?: return
    dialogDownFont.dismiss()
    dialogsState.downFontDialog = null
}

fun WebViewActivity.addFloatingButtons() {
    if (webCoord != null) {
        if (ZoneSettings.downPos.value == 3 && floatingState.imageButton == null) {
            pageBars.placeDownIcons()
        }
        if (isZoneGestureOff()) {
            pageButtons.addScrollNavis()
        }
        if (ZoneSettings.showUpPos.value != 0) {
            pageButtons.placeUpButton()
        }
        if (ZtriSettings.zoomIcon.value) {
            pageButtons.addZoomButton()
        }
        pageButtons.addUserButton(6)
        pageButtons.addUserButton(7)
        pageButtons.addUserButton(8)
        if (ZtwoSettings.newsUse.value && ZtriSettings.newsIcon.value && !QuickView.isCustomNewsUrl()) {
            pageButtons.addRssButton()
        }
        if (hasCustomZones()) {
            pageButtons.addGestureHint()
        }
    }
}

fun WebViewActivity.showVideoMenu(view: View?, isLong: kotlin.Boolean) {
    if (isClosing || isAnyDialogOpen() || downloadsState.videoMenuClosing) {
        return
    }
    closeVideoMenuDialog()
    if (view == null) {
        return
    }
    downloadsState.videoMenuClosing = false
    // one video button for every page ([isLong]: the YouTube actions)
    floatingState.imageButton?.applyHideBlocked(true)
    dialogsState.videoMenuDialog = DialogVideoMenu(this, pageState.webBody, view, isLong, tabsState.layoutRtl, videoMenuListener(this, isLong = (isLong) == true))
}

fun WebViewActivity.isFreshPage(): kotlin.Boolean {
    val currentPage = this.currentPage
    return currentPage != null && (currentPage.pageState == 0 || currentPage.pageState == 1) && !currentPage.canGoBack()
}

fun WebViewActivity.closeVideoMenuDialog() {
    dialogsState.videoMenuDialog?.let { dialogVideoMenu ->
        if (!downloadsState.videoMenuClosing) {
            downloadsState.videoMenuClosing = dialogVideoMenu.startClose()
        }
        dialogsState.videoMenuDialog = null
    }
    floatingState.imageButton?.applyHideBlocked(false)
}

fun WebViewActivity.clearDownCheckFlag() {
    if (BrowserSettings.checkDown.value) {
        BrowserSettings.editLocal { set(BrowserSettings.checkDown, false) }
        putBoolNow(14, appContext, "mCheckDown", false)
    }
}

fun WebViewActivity.hideFloatingButtons() {
    hidePageOverlays(true)
    pageButtons.updateTransFloatButton(false)
    pageButtons.updateUpButton(false)
    if (floatingState.imageButton != null && ZoneSettings.downPos.value == 3) {
        pageButtons.updateImageButton(false)
    }
    pageButtons.showUserButtons(false)
    pageButtons.updateRssButton(false)
    pageButtons.updateTranslateButton(false)
    pageButtons.updateZoomButton(false)
}

fun WebViewActivity.loadImageForOpen(imageOpenUrl: String?, uriString: String?, isOpen: Boolean) {
    if (appContext == null) {
        return
    }
    val dialogDownUrl = dialogsState.downUrlDialog
    if (dialogDownUrl == null) {
        showToast(this, AppR.string.down_start)
    } else if (dialogDownUrl.nodesBuilt && !dialogDownUrl.imageOpened) {
        dialogDownUrl.imageOpened = true
        val height = dialogDownUrl.formNode.getHeight() + dialogDownUrl.headerNode.getHeight()
        dialogDownUrl.bodyNode.visibility = View.INVISIBLE
        dialogDownUrl.formNode.visibility = View.INVISIBLE
        dialogDownUrl.rootNode.setBusy(height, 0, true, false)
    }
    pageState.imageOpenUrl = imageOpenUrl
    pageState.imageOpenReferer = uriString
    runInBackground(LoadImageForOpenTask(this, isOpen))
}

fun WebViewActivity.startUrlDownload(url: String?, disposition: String?, mime: String?, length: Long) {
    if (url.isNullOrEmpty()) {
        showToast(this, AppR.string.invalid_url)
        return
    }
    if (url.startsWith("blob:")) {
        runInBackground(blobDownloadScript(this, url = url, mime = disposition, disposition = mime, length = length))
        return
    }
    if (!URLUtil.isNetworkUrl(url) && !url.startsWith("data:image/")) {
        showToast(this, AppR.string.invalid_url)
    } else {
        val phpDownload = "application/octet-stream" == mime && !url.isNullOrEmpty() && url.contains("/index.php?")
        openDownloadDialog(url, disposition, mime, length, 0, null, phpDownload)
    }
}

fun WebViewActivity.onPageDownload(url: String?, disposition: String?, mime: String?, length: Long, useCurrent: kotlin.Boolean) {
    var pageState: Int = 0
    if (url.isNullOrEmpty()) {
        showToast(this, AppR.string.invalid_url)
        return
    }
    if (offerScriptInstall(url)) {
        return
    }
    val page: WebNestView? = currentPage
    pageState = if (!useCurrent || page == null || page.canGoBack()) 0 else page.pageState
    if (!useCurrent || page == null || page.canGoBack() || !(url == this.pageState.pageUrl || pageState == 0 || pageState == 1)) {
        startUrlDownload(url, disposition, mime, length)
        return
    }
    downloadsState.pendingDownloadUrl = url
    downloadsState.pendingDownloadDisposition = disposition
    downloadsState.pendingDownloadMime = mime
    downloadsState.pendingDownloadLength = length
    downloadsState.pendingDownloadUseCurrent = (useCurrent) == true
    goBackPage(onPageDownloadListener(this))
}

fun WebViewActivity.openQuickFolder(originX: Int, originY: Int, cellSize: Int, folderPath: String?, rowCount: Int) {
    if (isClosing || isAnyDialogOpen()) {
        return
    }
    pageQuick.closeQuickSubView()
    if (dialogsState.openQuickFolderBusy) {
        return
    }
    val openQuickFolderTask = this.pageQuick.createQuickSubView(folderPath = folderPath, originX = originX, originY = originY, cellSize = cellSize, rowCount = rowCount)
    dialogsState.openQuickFolderJob = this.startJob {
        nextTurn()
        openQuickFolderTask.run()
    }
}

fun WebViewActivity.checkPendingDownloads() {
    val app = MainApp.from(appContext)
    var found = false
    if (app != null && app.downBinding) {
        clearDownCheckFlag()
        return
    }
    val context = appContext
    if (context != null) {
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(
                DbBookDown.get(context).writableDatabase,
                "DbBookDown_table",
                arrayOf<String?>("_status"),
                "_status!=?",
                arrayOf<String?>(DownStatus.DONE.toString()),
                null
            )
            if (cursor != null && cursor.moveToFirst()) {
                val columnIndex = cursor.getColumnIndex("_status")
                do {
                    val status = cursor.getInt(columnIndex)
                    if (status != DownStatus.DONE && status != DownStatus.FAILED && status != DownStatus.INVALID) {
                        found = true
                        break
                    }
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogs.checkPendingDownloads", e)
        }
        if (cursor != null) {
            try {
                cursor.close()
            } catch (_: Exception) {
            }
        }
    }
    if (!found) {
        clearDownCheckFlag()
        return
    }
    if (isPaused) {
        return
    }
    clearDownCheckFlag()
    val mainApp = MainApp.from(getApplicationContext())
    if (mainApp == null || mainApp.downService != null || mainApp.downStarting) {
        return
    }
    mainApp.downStarting = true
    mainApp.pendingRefresh = true
    mainApp.bindDownService()
}

fun WebViewActivity.openLoadDialog(mode: Int) {
    if (mode == 0) {
        showLoadImgDialog(pageState.pageUrl, false)
        return
    }
    if (mode == 1) {
        showLoadHmgDialog(pageState.pageUrl, false)
    } else if (mode == 2) {
        showLoadEmgDialog(pageState.pageUrl, false)
    } else if (mode == 3) {
        showLoadEmgDialog(pageState.pageUrl, false)
    }
}

fun WebViewActivity.downloadLink(url: String?) {
    closeAllDialogs()
    if (url.isNullOrEmpty()) {
        showToast(this, AppR.string.empty)
        return
    }
    if ("file:///android_asset/shortcut.html" == url) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    val openedExternal = openInExternalApp(this, url)
    if (openedExternal) {
        return
    }
    requestSetDownDialog(url, null, null)
}

fun WebViewActivity.openEmgGallery(pageUrl: String?, forceLoad: kotlin.Boolean) {
    val mode: Int
    val found: kotlin.Boolean
    val url: String?
    val siteUrl: String?
    var siteBase: String? = null
    var isLofi = false
    if (isEmgUrl(pageUrl)) {
        if (this.currentPage == null || isClosing || isAnyDialogOpen()) {
            return
        }
        resumePausedPage()
        if (pageUrl.isNullOrEmpty() || "file:///android_asset/shortcut.html" == pageUrl || "about:blank" == pageUrl) {
            showToast(this, AppR.string.not_supported_page)
            return
        }
        if (dialogsState.loadDialogKind == 0) {
            dialogsState.loadDialogKind = 4
            val host = hostOf(pageUrl, false)
            val length = if (host != null) host.length else 0
            if (host != null && length != 0) {
                isLofi = pageUrl.startsWith("/lofi/s/", length)
            }
            val galleryUrl = if (isLofi) lofiUrl(pageUrl, host) else pageUrl
            pausePage()
            openGallerySite(galleryUrl, 1)
            return
        }
        return
    }
    val isHmg = isHmgUrl(pageUrl)
    val page = this.currentPage
    if (isHmg) {
        if (page == null || isClosing || isAnyDialogOpen()) {
            return
        }
        resumePausedPage()
        if (pageUrl.isNullOrEmpty() || "file:///android_asset/shortcut.html" == pageUrl || "about:blank" == pageUrl) {
            showToast(this, AppR.string.not_supported_page)
            return
        }
        if (dialogsState.loadDialogKind == 0) {
            dialogsState.loadDialogKind = 6
            if (hasFragmentPage(pageUrl)) {
                val dashIndex = pageUrl.lastIndexOf('-')
                if (dashIndex > 0) {
                    siteBase = pageUrl.substring(0, dashIndex)
                }
                siteUrl = siteBase
            } else {
                siteUrl = pageUrl
            }
            pausePage()
            openGallerySite(siteUrl, 2)
            return
        }
        return
    }
    if (page == null || isClosing || isAnyDialogOpen()) {
        return
    }
    resumePausedPage()
    dialogsState.gridDialog?.let { webGridDialog ->
        webGridDialog.dismiss()
        dialogsState.gridDialog = null
    }
    if (pageUrl.isNullOrEmpty() || "file:///android_asset/shortcut.html" == pageUrl || "about:blank" == pageUrl) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    if (dialogsState.loadDialogKind != 0) {
        return
    }
    dialogsState.loadDialogKind = 2
    if ((forceLoad == true)) {
        url = pageUrl
        found = false
        mode = 0
    } else if (this.currentPage?.fileUrl.isNullOrEmpty()) {
        val webLoadTask: WebLoadTask = WebLoadTask.instance()
        val currentPage = this.currentPage
        webLoadTask.started = true
        webLoadTask.loadWeb = currentPage
        webLoadTask.taskListener = null
        webLoadTask.loadState = 0
        webLoadTask.netError = false
        mode = 2
        found = false
        url = pageUrl
    } else {
        val fileUrl = this.currentPage?.fileUrl
        if ("file:///android_asset/shortcut.html" == fileUrl || "about:blank" == fileUrl) {
            dialogsState.loadDialogKind = 0
            showToast(this, AppR.string.not_supported_page)
            return
        } else if (!URLUtil.isNetworkUrl(fileUrl)) {
            dialogsState.loadDialogKind = 0
            showToast(this, AppR.string.invalid_url)
            return
        } else {
            url = fileUrl
            mode = 0
            found = true
        }
    }
    pausePage()
    val gridDialog = WebGridDialog(this, url, found, forceLoad, mode, OpenEmgGalleryDismiss())
    dialogsState.gridDialog = gridDialog
    gridDialog.setOnDismissListener(gridDialogDismissed(this))
}

/** Opens the Compose gallery-site picker (kind 1 / 2, see [WebSiteDialog]); closing it resets the pending-dialog state like the old pickers. */
fun WebViewActivity.openGallerySite(url: String?, siteKind: Int) {
    dialogsState.siteDialog?.dismiss()
    val dialog = WebSiteDialog(this, url, siteKind, GallerySiteImageListener())
    dialogsState.siteDialog = dialog
    dialog.setOnDismissListener {
        resumePausedPage()
        dialogsState.siteDialog?.dismiss()
        dialogsState.siteDialog = null
        clearDataCaches()
        runInBackground(Runnable { TextFormat.trimMemoryCaches() })
    }
}

fun WebViewActivity.closeDownBlobDialog() {
    val dialogDownBlob = dialogsState.downBlobDialog ?: return
    dialogDownBlob.dismiss()
    dialogsState.downBlobDialog = null
    if (videoFrame != null) {
        videoState.videoDialogOpen = false
        setOverlayDark(this, false)
    }
}

fun WebViewActivity.closeDownUrlDialog() {
    val dialogDownUrl = dialogsState.downUrlDialog ?: return
    dialogDownUrl.dismiss()
    dialogsState.downUrlDialog = null
    if (videoFrame != null) {
        videoState.videoDialogOpen = false
        setOverlayDark(this, false)
    }
}

fun WebViewActivity.closeDownGuideDialog() {
    val dialogConfirm = dialogsState.downGuideDialog ?: return
    dialogConfirm.dismiss()
    dialogsState.downGuideDialog = null
    if (videoFrame != null) {
        videoState.videoDialogOpen = false
        setOverlayDark(this, false)
    }
}

fun WebViewActivity.requestOpenTypeDialog(longExtra: Long, intExtra: Int, path: String?, mime: String?, type: Int) {
    if (videoFrame != null || isReaderOpen()) {
        return
    }
    val handler = mainHandler ?: return
    handler.post(ShowOpenTypeDialog(this, openTypeId = longExtra, openKind = intExtra, withoutFile = ((type) != 0), path = path, mime = mime))
}

fun WebViewActivity.closeSetDownDialog() {
    val dialogSetDown = dialogsState.setDownDialog ?: return
    dialogSetDown.dismiss()
    dialogsState.setDownDialog = null
    if (videoFrame != null) {
        videoState.videoDialogOpen = false
        setOverlayDark(this, false)
    }
}

fun WebViewActivity.showDownGuideDialog() {
    if (!ReadSettings.guideDown.value || isClosing || isAnyDialogOpen()) {
        return
    }
    closeDownGuideDialog()
    if (videoFrame != null) {
        videoState.videoDialogOpen = true
        AppState.setOverlayDark(true)
    }
    val dialogConfirm = DialogConfirm(this, downGuideDialogListener(this))
    dialogsState.downGuideDialog = dialogConfirm
    dialogConfirm.setOnDismissListener(downGuideDialogDismissed(this))
    if (videoFrame != null) {
        dialogsState.downGuideDialog?.noDim = true
    }
}

fun WebViewActivity.openLoadDialogFor(url: String?, forceLoad: kotlin.Boolean) {
    if (isClosing) {
        return
    }
    if (isEmgUrl(url)) {
        showLoadEmgDialog(url, forceLoad)
    } else if (isHmgUrl(url)) {
        showLoadHmgDialog(url, forceLoad)
    } else {
        showLoadImgDialog(url, forceLoad)
    }
}

fun WebViewActivity.onDownIconClick(view: View?) {
    // the same button on a YouTube page: the YouTube actions
    if (pageState.onYouTube) {
        pageVideo.onVideoButtonClick(view)
        return
    }
    val showPip = ZoneSettings.showPip.value
    val showFull = ZoneSettings.showFull.value
    var index = if (showFull) (if (showPip) 1 else 0) + 1 else if (showPip) 1 else 0
    if (ZoneSettings.showDown.value) {
        index++
    }
    if (index > 1) {
        showVideoMenu(view, false)
        return
    }
    if (showPip) {
        runDownAction(2)
        return
    }
    if (showFull) {
        runDownAction(1)
    } else if (ReadSettings.guideDown.value) {
        showDownGuideDialog()
    } else {
        runDownAction(0)
    }
}

fun WebViewActivity.openIntentUrl(path: String?, name: String?) {
    if (miscState.openIntentUrlBusy) {
        return
    }
    val openIntentUrlTask = openIntentUrlTask(this, path = path, name = name)
    miscState.openIntentUrlJob = this.startJob {
        nextTurn()
        openIntentUrlTask.run()
    }
}

fun WebViewActivity.requestSetDownDialog(url: String?, name: String?, dirName: String?) {
    if (downloadsState.requestSetDownDialogBusy) {
        return
    }
    val requestSetDownDialogTask = showSetDownDialog(this, url = url, name = name, dirName = dirName)
    downloadsState.requestSetDownDialogJob = this.startJob {
        nextTurn()
        requestSetDownDialogTask.run()
    }
}

fun WebViewActivity.runDownAction(action: Int) {
    if (downloadsState.runDownActionBusy) {
        return
    }
    val runDownActionTask = runDownActionTask(this, action = action)
    downloadsState.runDownActionJob = this.startJob {
        nextTurn()
        runDownActionTask.run()
    }
}

/** [phpDownload]: the file comes from a PHP script (index.php?…), see [WebCaptureState.downDialogIsPhp]. */
fun WebViewActivity.openDownloadDialog(url: String?, disposition: String?, mime: String?, length: Long, downType: Int, referer: String?, phpDownload: Boolean = false) {
    val type: Int
    val popupTitle = pageState.popupTitle
    val jsBridgeBusy = pageState.downloadFromBlob
    val videoDownListenerText = pageState.videoDownListenerText
    val externalDownload = pageState.externalDownload
    val videoJsonResultList = pageState.videoJsonResultList
    val videoJsonIndex = videoState.videoJsonIndex
    val downloadItems = pageState.downloadItems
    val downloadFromBridge = bridgeState.downloadFromBridge
    pageState.popupTitle = null
    pageState.downloadFromBlob = false
    pageState.videoDownListenerText = null
    pageState.externalDownload = false
    pageState.videoJsonResultList = null
    pageState.downloadItems = null
    captureState.downDialogIsPhp = phpDownload
    if (currentPage == null || isClosing) {
        return
    }
    if (!jsBridgeBusy && !url.isNullOrEmpty() && url.startsWith("blob:")) {
        runInBackground(blobDownloadScript(this, url = url, mime = disposition, disposition = mime, length = length))
        return
    }
    var dialogMime = mime
    if (isFakeStream(url)) {
        dialogMime = "video/*"
        type = 5
    } else {
        type = downType
    }
    pageState.fromMenu = false
    val webCoord = this.webCoord ?: return
    val page = currentPage ?: return
    webCoord.post(openDownloadDialogTask(this, url = url, disposition = disposition, mime = dialogMime, referer = referer, title = popupTitle, fileName = videoDownListenerText, faceItems = videoJsonResultList, listItems = downloadItems, pageUrl = page.url, pageTitle = page.title, length = length, type = type, external = externalDownload, index = videoJsonIndex, fromBridge = downloadFromBridge))
}
