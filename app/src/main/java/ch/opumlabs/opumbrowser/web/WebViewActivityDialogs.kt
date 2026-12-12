package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.VideoType
import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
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
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogAllowPopup
import ch.opumlabs.opumbrowser.dialog.DialogBlockLink
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem
import ch.opumlabs.opumbrowser.dialog.DialogEditShort
import ch.opumlabs.opumbrowser.dialog.DialogLoadEmg
import ch.opumlabs.opumbrowser.dialog.DialogLoadHmg
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg
import ch.opumlabs.opumbrowser.dialog.DialogPreview
import ch.opumlabs.opumbrowser.dialog.DialogUrlLink
import ch.opumlabs.opumbrowser.dialog.DialogWebBookEdit
import ch.opumlabs.opumbrowser.dialog.DialogWebCerti
import ch.opumlabs.opumbrowser.dialog.DialogWebView
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.UrlExtract.googleRedirectTarget
import ch.opumlabs.opumbrowser.main.UrlUtil.hasFragmentPage
import ch.opumlabs.opumbrowser.main.UrlSites.hmgPageNumber
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomi
import ch.opumlabs.opumbrowser.main.UrlUtil.lofiUrl
import ch.opumlabs.opumbrowser.main.UrlSites.pinterestOriginal
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.web.WebEmgLoad
import ch.opumlabs.opumbrowser.web.WebHmgLoad
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.web.WebLoadView
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity

/*
 * The browser activity's dialogs functions, moved out of `WebViewActivity` as
 * extension functions with unchanged bodies (grouped by the feature fields they use). The state still lives in
 * the activity; later sweeps move it into holders and give these functions real names.
 */

fun WebViewActivity.showLoadHmgDialog(url: String?, forceLoad: kotlin.Boolean) {
    val loadUrl: String?
    val found: kotlin.Boolean
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    closeLoadHmgDialog()
    if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    if (dialogsState.loadDialogKind == 0) {
        dialogsState.loadDialogKind = 5
        if (hasFragmentPage(url)) {
            val cutIndex = url.lastIndexOf('-')
            loadUrl = if (cutIndex <= 0) null else url.substring(0, cutIndex)
            found = true
        } else {
            loadUrl = url
            found = false
        }
        if (((forceLoad == true) || found) && miscState.hmgLoad == null) {
            val webCoord = this.webCoord
            val webHmgLoad = WebHmgLoad()
            if (webCoord != null) {
                webHmgLoad.appContext = getApplicationContext()
                webHmgLoad.parentView = webCoord
                webHmgLoad.pageUrl = loadUrl
                webHmgLoad.imagePos = hmgPageNumber(loadUrl)
                val webNest = WebNestView(this)
                webHmgLoad.webNest = webNest
                webNest.setNoAutofill(true)
                webHmgLoad.webNest?.setVisibility(View.INVISIBLE)
                webHmgLoad.parentView?.addView(webHmgLoad.webNest, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                webHmgLoad.parentView?.post(webHmgLoad.createWebTask())
            }
            miscState.hmgLoad = webHmgLoad
        }
        val webHmgLoad = miscState.hmgLoad
        val page = if (webHmgLoad != null) webHmgLoad.webNest else currentPage
        if (page == null) {
            return
        }
        val dialogLoadHmg =
            DialogLoadHmg(this, page, loadUrl, forceLoad, loadHmgListener(this))
        dialogsState.loadHmgDialog = dialogLoadHmg
        dialogLoadHmg.setOnDismissListener(hmgLoadDismissed(this))
    }
}

fun WebViewActivity.closeAllDialogs() {
    dialogsState.clearRecentDialog?.let { dialogSetMsg ->
        dialogSetMsg.dismiss()
        dialogsState.clearRecentDialog = null
    }
    closeQuickDeleteDialog()
    closeQuickEditDialog()
    closeFavourites()
    closeDeleteItemDialog()
    closeTabGroupDeleteDialog()
    dialogsState.tabEditDialog?.let { dialogTabEdit ->
        dialogTabEdit.dismiss()
        dialogsState.tabEditDialog = null
    }
    closeVideoMenuDialog()
    dialogsState.setRateDialog?.let { dialogSetRate ->
        dialogSetRate.dismiss()
        dialogsState.setRateDialog = null
    }
    closeTabMenuDialog()
    pageQuick.closeNewsMenuDialog()
    dialogsState.newsLocaleDialog?.let { dialogNewsLocale ->
        dialogNewsLocale.dismiss()
        dialogsState.newsLocaleDialog = null
    }
    dialogsState.newsSearchDialog?.let { dialogNewsSearch ->
        dialogNewsSearch.dismiss()
        dialogsState.newsSearchDialog = null
    }
    dialogsState.bookEditDialog?.let { dialogWebBookEdit ->
        dialogWebBookEdit.dismiss()
        dialogsState.bookEditDialog = null
    }
    closeBookmarksDialog()
    closeHistoryDialog()
    dialogsState.editShortDialog?.let { dialogEditShort ->
        dialogEditShort.dismiss()
        dialogsState.editShortDialog = null
    }
    closeUrlLinkDialog()
    closeDownGuideDialog()
    closeDownUrlDialog()
    closeSetDownDialog()
    closeDownBlobDialog()
    resumePausedPage()
    dialogsState.captureDialog?.let { dialogCapture ->
        dialogCapture.dismiss()
        dialogsState.captureDialog = null
    }
    dialogsState.downPageDialog?.let { dialogDownPage ->
        dialogDownPage.dismiss()
        dialogsState.downPageDialog = null
    }
    dialogsState.printPageDialog?.let { dialogPrintPage ->
        dialogPrintPage.dismiss()
        dialogsState.printPageDialog = null
    }
    closeSetTransDialog()
    dialogsState.transLangDialog?.let { dialogTransLang ->
        dialogTransLang.dismiss()
        dialogsState.transLangDialog = null
    }
    closeTransMsgDialog()
    dialogsState.viewTransDialog?.let { dialogViewTrans ->
        dialogViewTrans.dismiss()
        dialogsState.viewTransDialog = null
    }
    closeSetUrlDialog()
    dialogsState.openTypeDialog?.let { dialogOpenType ->
        dialogOpenType.dismiss()
        dialogsState.openTypeDialog = null
    }
    closePopupMenuDialog()
    closeWebViewDialog()
    dialogsState.allowPopupDialog?.let { dialogAllowPopup ->
        dialogAllowPopup.dismiss()
        dialogsState.allowPopupDialog = null
    }
    dialogsState.blockLinkDialog?.let { dialogBlockLink ->
        dialogBlockLink.dismiss()
        dialogsState.blockLinkDialog = null
    }
    dialogsState.blockImageDialog?.let { dialogBlockImage ->
        dialogBlockImage.dismiss()
        dialogsState.blockImageDialog = null
    }
    dialogsState.areaPickGuideDialog?.let { dialogGuideArea ->
        dialogGuideArea.dismiss()
        dialogsState.areaPickGuideDialog = null
    }
    this.dialogsState.areaResizeGuideDialog?.let { resizeGuide ->
        resizeGuide.dismiss()
        this.dialogsState.areaResizeGuideDialog = null
    }
    dialogsState.editAreaDialog?.let { dialogEditArea ->
        dialogEditArea.dismiss()
        dialogsState.editAreaDialog = null
    }
    closeJsMessageDialog()
    dialogsState.promptDialog?.let { dialogPrompt ->
        dialogPrompt.dismiss()
        dialogsState.promptDialog = null
    }
    dialogsState.editAuthDialog?.let { dialogEditAuth ->
        dialogEditAuth.dismiss()
        dialogsState.editAuthDialog = null
    }
    closePermissionDialog()
    dialogsState.passInfoDialog?.let { dialogPassInfo ->
        dialogPassInfo.dismiss()
        dialogsState.passInfoDialog = null
    }
    dialogsState.webSelectDialog?.let { dialogWebSelect ->
        dialogWebSelect.dismiss()
        dialogsState.webSelectDialog = null
    }
    closeMenuDialogs()
    pageTabs.closeTabOverview()
    pageTabs.closeMiniTabOverview()
    closeLoadImgDialog()
    closeLoadEmgDialog()
    closeLoadHmgDialog()
    resumePausedPage()
    dialogsState.gridDialog?.let { webGridDialog ->
        webGridDialog.dismiss()
        dialogsState.gridDialog = null
    }
    resumePausedPage()
    dialogsState.siteDialog?.let { siteDlg ->
        siteDlg.dismiss()
        dialogsState.siteDialog = null
    }
    resumePausedPage()
    resumePausedPage()
    pageVideo.closeVideoListDialog()
    closeDownFontDialog()
    closePreviewDialog()
    closePreImageDialog()
    dialogsState.seekBrightDialog?.let { dialogSeekBright ->
        dialogSeekBright.dismiss()
        dialogsState.seekBrightDialog = null
    }
    dialogsState.seekWebTextDialog?.let { dialogSeekWebText ->
        dialogSeekWebText.dismiss()
        dialogsState.seekWebTextDialog = null
    }
    dialogsState.setFullDialog?.let { dialogSetFull ->
        dialogSetFull.dismiss()
        dialogsState.setFullDialog = null
    }
    dialogsState.setDarkDialog?.let { dialogSetDark ->
        dialogSetDark.dismiss()
        dialogsState.setDarkDialog = null
    }
    closeDarkConfirmDialog()
    dialogsState.setUseTtsDialog?.let { dialogSetUseTts ->
        dialogSetUseTts.dismiss()
        dialogsState.setUseTtsDialog = null
    }
    dialogsState.setAdblockDialog?.let { dialogSetAdblock ->
        dialogSetAdblock.dismiss()
        dialogsState.setAdblockDialog = null
    }
    dialogsState.setJavaDialog?.let { dialogSetJava ->
        dialogSetJava.dismiss()
        dialogsState.setJavaDialog = null
    }
    dialogsState.setTmemDialog?.let { dialogSetTmem ->
        dialogSetTmem.dismiss()
        dialogsState.setTmemDialog = null
    }
    if (isReaderOpen()) {
        val dialogViewRead = dialogsState.viewReadDialog
        dialogsState.viewReadDialog = null
        if (dialogViewRead != null && !pageState.readDialogOpen) {
            pageState.readDialogOpen = dialogViewRead.handleBack()
        }
        quickState.quickAddDialogOpen = false
    }
    resumePausedPage()
    dialogsState.viewSrcDialog?.let { dialogViewSrc ->
        dialogViewSrc.dismiss()
        dialogsState.viewSrcDialog = null
    }
    dialogsState.setPrivacyDialog?.let { dialogSetPrivacy ->
        dialogSetPrivacy.dismiss()
        dialogsState.setPrivacyDialog = null
    }
    dialogsState.setCookieDialog?.let { dialogSetCookie ->
        dialogSetCookie.dismiss()
        dialogsState.setCookieDialog = null
    }
    dialogsState.setScrFilDialog?.let { dialogSetScrFil ->
        dialogSetScrFil.dismiss()
        dialogsState.setScrFilDialog = null
    }
    dialogsState.certDialog?.let { dialogWebCerti ->
        dialogWebCerti.dismiss()
        dialogsState.certDialog = null
    }
    dialogsState.restartGuideDialog?.let { dialogConfirm ->
        dialogConfirm.dismiss()
        dialogsState.restartGuideDialog = null
    }
    dialogsState.restartNoticeDialog?.let { restartNoticeDialog ->
        restartNoticeDialog.dismiss()
        dialogsState.restartNoticeDialog = null
    }
    dialogsState.scriptInstallDialog?.let { scriptInstallDialog ->
        scriptInstallDialog.dismiss()
        dialogsState.scriptInstallDialog = null
    }
    val dialogUpdateScript = dialogsState.updateScriptDialog ?: return
    dialogUpdateScript.dismiss()
    dialogsState.updateScriptDialog = null
}

fun WebViewActivity.showLoadImgDialog(pageUrl: String?, forceLoad: kotlin.Boolean) {
    var mode: Int = 0
    val sourceUrl: String?
    val fromCache: kotlin.Boolean
    if (this.currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    closeLoadImgDialog()
    if (pageUrl.isNullOrEmpty() || START_URL == pageUrl || "about:blank" == pageUrl) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    if (dialogsState.loadDialogKind != 0) {
        return
    }
    dialogsState.loadDialogKind = 1
    if ((forceLoad == true)) {
        if (pageState.loadView == null) {
            pageState.loadView = WebLoadView(this, webCoord, pageUrl)
        }
        sourceUrl = pageUrl
        fromCache = false
        mode = 0
    } else if (this.currentPage?.fileUrl.isNullOrEmpty()) {
        val webLoadTask: WebLoadTask = WebLoadTask.instance()
        val currentPage = this.currentPage
        webLoadTask.started = true
        webLoadTask.loadWeb = currentPage
        webLoadTask.taskListener = null
        webLoadTask.loadState = 0
        webLoadTask.netError = false
        sourceUrl = pageUrl
        mode = 2
        fromCache = false
    } else {
        val fileUrl = this.currentPage?.fileUrl
        if (START_URL == fileUrl || "about:blank" == fileUrl) {
            dialogsState.loadDialogKind = 0
            showToast(this, AppR.string.not_supported_page)
            return
        } else if (!URLUtil.isNetworkUrl(fileUrl)) {
            dialogsState.loadDialogKind = 0
            showToast(this, AppR.string.invalid_url)
            return
        } else {
            if (pageState.loadView == null) {
                pageState.loadView = WebLoadView(this, webCoord, fileUrl)
            }
            sourceUrl = fileUrl
            fromCache = true
            mode = 0
        }
    }
    val dialogLoadImg = DialogLoadImg(this, sourceUrl, fromCache, forceLoad, mode, loadImgDialogListener(this))
    dialogsState.loadImgDialog = dialogLoadImg
    dialogLoadImg.setOnDismissListener(loadImgDialogDismissed(this))
}

fun WebViewActivity.showPreviewDialog(url: String?, dirName: String?, fromLink: kotlin.Boolean) {
    if (isClosing || dialogsState.previewDialog != null) {
        return
    }
    closePreviewDialog()
    if (url.isNullOrEmpty()) {
        showToast(this, AppR.string.invalid_url)
        return
    }
    // videos: full screen at once; the sheet it came from stays open, Back returns to it
    if (VideoType.opensInPlayer(url, dirName)) {
        playVideoInPlayer(firstUrlIn(url), url, false)
        return
    }
    dialogsState.previewDialogFromLink = fromLink
    dialogsState.previewDialogUrl = url
    val dialogPreview = DialogPreview(this, url, resolvePageLink(url), null, dirName, previewDialogListener(this))
    dialogsState.previewDialog = dialogPreview
    dialogPreview.setOnDismissListener(previewDialogDismissed(this))
}

fun WebViewActivity.closeDarkConfirmDialog() {
    val dialogConfirm = dialogsState.darkConfirmDialog ?: return
    dialogConfirm.dismiss()
    dialogsState.darkConfirmDialog = null
}

fun WebViewActivity.closeHistoryDialog() {
    resumePausedPage()
    val dialogListBook = dialogsState.historyDialog ?: return
    dialogListBook.dismiss()
    dialogsState.historyDialog = null
}

fun WebViewActivity.closeLoadEmgDialog() {
    val dialogLoadEmg = dialogsState.loadEmgDialog ?: return
    dialogLoadEmg.dismiss()
    dialogsState.loadEmgDialog = null
}

fun WebViewActivity.showDeleteTabsDialog(start: Int, tabIndex: Int, deleteMode: Int) {
    var tabCount: Int
    if (webCoord == null || dialogsState.showDeleteTabsDialogBusy) {
        return
    }
    // no second dialog until the next turn
    dialogsState.showDeleteTabsDialogJob = startJob { nextTurn() }
    if (!isClosing && (tabsState.tabBarSubView != null || !isAnyDialogOpen())) {
        closeDeleteItemDialog()
        val tabItems = tabsState.tabItems
        if (tabItems != null) {
            var size = tabItems.size
            if (deleteMode == 1) {
                size--
            } else if (deleteMode == 2) {
                val tab = tabItemAt(tabIndex)
                if (tab != null && tab.groupId != 0L) {
                    tabCount = 0
                    // the tabs of the selected tab's group (the ones "Close group" closes)
                    for (index in 0..<size) {
                        val other = tabItems[index]
                        if (other != null && other.groupId == tab.groupId) {
                            tabCount++
                        }
                    }
                    size = tabCount
                }
            } else if (deleteMode == 3) {
                val tabItem: WebTabItem? = if (start >= 0) tabItemAt(tabIndex) else null
                if (start >= 0 && tabItem != null && tabItem.groupId != 0L) {
                    tabCount = 0
                    for (index in start..<size) {
                        val tab = tabItems[index]
                        if (tab != null && tab.uid != tabItem.uid) {
                            if (tab.groupId != tabItem.groupId) {
                                break
                            } else {
                                tabCount++
                            }
                        }
                    }
                    size = tabCount
                }
            }
            if (size > 0) {
                closeSnackbar(false)
                val dialogDeleteItem = DialogDeleteItem(this, TabDeleteListener(this, tabsShowDeleteTabsDialogValue = tabIndex, dialogsShowDeleteTabsDialogValue = size, start = start, deleteMode = deleteMode))
                dialogsState.deleteItemDialog = dialogDeleteItem
                dialogDeleteItem.setOnDismissListener(deleteItemDialogDismissed(this))
            }
        }
    }
}

fun WebViewActivity.closeLoadHmgDialog() {
    val dialogLoadHmg = dialogsState.loadHmgDialog ?: return
    dialogLoadHmg.dismiss()
    dialogsState.loadHmgDialog = null
}

fun WebViewActivity.closeMenuDialogs() {
    if (menuTipDue && (dialogsState.menuMainDialog != null || dialogsState.menuListDialog != null)) {
        menuTipDue = false
        ch.opumlabs.opumbrowser.ui.tips.TipManager.forEvent(ch.opumlabs.opumbrowser.ui.tips.Tip.MENU)?.let { tip -> mainHandler?.postDelayed({ showTip(tip) }, 800) }
    }
    dialogsState.menuMainDialog?.let { dialogMenuMain ->
        dialogMenuMain.dismiss()
        dialogsState.menuMainDialog = null
        return
    }
    val dialogMenuList = dialogsState.menuListDialog ?: return
    if (!dialogsState.mainMenuClosing) {
        dialogsState.mainMenuClosing = dialogMenuList.startClose()
    }
    dialogsState.menuListDialog = null
}

fun WebViewActivity.showUrlLinkDialog(linkUrl: String?, imageUrl: String?, linkFlag: kotlin.Boolean, label: String?, fromFollowUp: kotlin.Boolean) {
    var openImageMode: Int = 0
    val shownImage: String?
    val quickItemIsLink = dialogsState.quickItemIsLink
    dialogsState.quickItemIsLink = false
    if (mainHandler == null || isClosing || isAnyDialogOpen()) {
        return
    }
    closeUrlLinkDialog()
    val redirectTarget = googleRedirectTarget(linkUrl)
    val noRedirect = redirectTarget.isNullOrEmpty()
    val noImage = imageUrl.isNullOrEmpty()
    if (noImage || pageState.pageHost.isNullOrEmpty()) {
        shownImage = imageUrl
    } else if (pageState.pageHost?.startsWith("www.pinterest.") == true) {
        val originalImage = pinterestOriginal(imageUrl)
        if (originalImage.isNullOrEmpty()) {
            shownImage = imageUrl
        } else {
            shownImage = originalImage
        }
    } else if (isHitomi(pageState.pageHost) && imageUrl.endsWith(".avif")) {
        shownImage = imageUrl.replace("/avif/", "/webp/").replace(".avif", ".webp")
    } else {
        shownImage = imageUrl
    }
    if ((fromFollowUp == true)) {
        if (noImage) {
            if (noRedirect) {
                if (areaState.areaToolbar == null) {
                    showToast(this, AppR.string.invalid_url)
                    return
                }
                return
            }
        } else if (shownImage?.startsWith("https://pbs.twimg.com/ext_tw_video_thumb/") == true && !pageState.pageHost.isNullOrEmpty() && pageState.pageHost == "x.com"
        ) {
            return
        }
    }
    if (quickItemIsLink) {
        openImageMode = 0
    } else {
        if (!noRedirect && ZoneSettings.openLink.value != 0) {
            if (areaState.areaToolbar == null) {
                hidePageOverlays(true)
                onUrlLinkAction(ZoneSettings.openLink.value, redirectTarget, label)
                return
            }
            return
        }
        var openImageMode = if (noImage) 0 else ZoneSettings.openImage.value
        if (noImage || openImageMode == 0) {
            openImageMode = 0
        } else if (openImageMode != 4 && openImageMode != 9) {
            if (areaState.areaToolbar == null) {
                hidePageOverlays(true)
                runLinkAction(shownImage, ZoneSettings.openImage.value, 0, label, linkFlag, null)
                return
            }
            return
        }
    }
    hidePageOverlays(true)
    var dialogTheme = AppR.style.DialogExpandTheme
    if (openImageMode == 4 || openImageMode == 9 || isLandscapeScreen()) {
        dialogTheme = 0
    }
    val dialogUrlLink =
        DialogUrlLink(this, dialogTheme, redirectTarget, shownImage, linkFlag, label, pageState.pageUrl, openImageMode, urlLinkListener(this))
    dialogsState.urlLinkDialog = dialogUrlLink
    dialogUrlLink.setOnDismissListener(urlLinkDialogDismissed(this))
}

fun WebViewActivity.closePermissionDialog() {
    val dialogPermission = dialogsState.permissionDialog ?: return
    dialogPermission.dismiss()
    dialogsState.permissionDialog = null
}

fun WebViewActivity.closePreviewDialog() {
    dialogsState.previewDialog?.let { dialogPreview ->
        dialogPreview.dismiss()
        dialogsState.previewDialog = null
    }
    dialogsState.previewDialogUrl = null
}

fun WebViewActivity.closeQuickDeleteDialog() {
    val dialogDeleteItem = dialogsState.quickDeleteDialog ?: return
    dialogDeleteItem.dismiss()
    dialogsState.quickDeleteDialog = null
}

fun WebViewActivity.showWebViewDialog(url: String?, mode: Int, referer: String?, externalFlag: kotlin.Boolean) {
    var referer = referer
    if (isClosing || dialogsState.webViewDialog != null) {
        return
    }
    closeWebViewDialog()
    if (referer.isNullOrEmpty()) {
        referer = pageState.pageUrl
    }
    val dialogWebView = DialogWebView(this, url, referer, externalFlag, mode, dialogWebListener(this, url = url))
    dialogsState.webViewDialog = dialogWebView
    dialogWebView.setOnDismissListener(webViewDialogDismissed(this))
}

fun WebViewActivity.closeTabGroupDeleteDialog() {
    val dialogDeleteItem = dialogsState.tabGroupDeleteDialog ?: return
    dialogDeleteItem.dismiss()
    dialogsState.tabGroupDeleteDialog = null
}

/**
 * The reader lies over the page: back, forward and the reader button close it first and leave the page where it was
 * (back used to step the hidden page back while the reader stayed). True when it was open.
 */
fun WebViewActivity.closeReaderFirst(): kotlin.Boolean {
    val reader = dialogsState.viewReadDialog ?: return false
    if (!isReaderOpen()) return false
    reader.handleBack()
    return true
}

fun WebViewActivity.isReaderOpen(): kotlin.Boolean {
    val dialogViewRead = dialogsState.viewReadDialog ?: return false
    return !dialogViewRead.miniWin.miniMode
}

fun WebViewActivity.closeTabMenuDialog() {
    val dialogTabMenu = dialogsState.tabMenuDialog ?: return
    dialogTabMenu.dismiss()
    dialogsState.tabMenuDialog = null
}

fun WebViewActivity.closeUrlLinkDialog() {
    val dialogUrlLink = dialogsState.urlLinkDialog ?: return
    dialogUrlLink.dismiss()
    dialogsState.urlLinkDialog = null
}

fun WebViewActivity.closeBookmarksDialog() {
    resumePausedPage()
    val dialogWebBookList = dialogsState.bookmarksDialog ?: return
    dialogWebBookList.dismiss()
    dialogsState.bookmarksDialog = null
}

fun WebViewActivity.closeWebViewDialog() {
    val dialogWebView = dialogsState.webViewDialog ?: return
    dialogWebView.dismiss()
    dialogsState.webViewDialog = null
}

/**
 * A dialog, sheet or panel of the browser is open (touches and new dialogs wait for it). [overFavourites]: the
 * favourites' overlay (editor or folder pop-up) does not count, it asks for its own dialogs.
 */
fun WebViewActivity.isAnyDialogOpen(overFavourites: kotlin.Boolean = false): kotlin.Boolean {
    val open = listOf<Any?>(
        dialogsState.clearRecentDialog,
        dialogsState.quickDeleteDialog,
        dialogsState.quickEditDialog,
        if (overFavourites) null else quickState.favourites,
        dialogsState.deleteItemDialog,
        dialogsState.tabGroupDeleteDialog,
        dialogsState.tabEditDialog,
        dialogsState.videoMenuDialog,
        dialogsState.setRateDialog,
        dialogsState.tabMenuDialog,
        dialogsState.newsMenuDialog,
        dialogsState.newsLocaleDialog,
        dialogsState.newsSearchDialog,
        dialogsState.pathsResetDialog,
        dialogsState.bookEditDialog,
        dialogsState.bookmarksDialog,
        dialogsState.historyDialog,
        dialogsState.editShortDialog,
        dialogsState.urlLinkDialog,
        dialogsState.downGuideDialog,
        dialogsState.downUrlDialog,
        dialogsState.setDownDialog,
        dialogsState.downBlobDialog,
        dialogsState.captureDialog,
        dialogsState.downPageDialog,
        dialogsState.printPageDialog,
        dialogsState.setTransDialog,
        dialogsState.transLangDialog,
        dialogsState.transMsgDialog,
        dialogsState.viewTransDialog,
        tabsState.setUrlDialog,
        dialogsState.openTypeDialog,
        dialogsState.popupMenuDialog,
        dialogsState.webViewDialog,
        dialogsState.allowPopupDialog,
        dialogsState.blockLinkDialog,
        dialogsState.blockImageDialog,
        dialogsState.areaPickGuideDialog,
        dialogsState.areaResizeGuideDialog,
        dialogsState.editAreaDialog,
        dialogsState.jsMessageDialog,
        dialogsState.promptDialog,
        dialogsState.editAuthDialog,
        dialogsState.permissionDialog,
        dialogsState.passInfoDialog,
        dialogsState.webSelectDialog,
        dialogsState.menuMainDialog,
        dialogsState.menuListDialog,
        tabsState.composeOverview,
        dialogsState.loadImgDialog,
        dialogsState.loadEmgDialog,
        dialogsState.loadHmgDialog,
        dialogsState.gridDialog,
        dialogsState.videoListDialog,
        dialogsState.downFontDialog,
        dialogsState.previewDialog,
        dialogsState.preImageDialog,
        dialogsState.seekBrightDialog,
        dialogsState.seekWebTextDialog,
        dialogsState.setFullDialog,
        dialogsState.setDarkDialog,
        dialogsState.darkConfirmDialog,
        dialogsState.setUseTtsDialog,
        dialogsState.setAdblockDialog,
        dialogsState.setJavaDialog,
        dialogsState.setTmemDialog,
        dialogsState.viewSrcDialog,
        dialogsState.setPrivacyDialog,
        dialogsState.setCookieDialog,
        dialogsState.setScrFilDialog,
        dialogsState.certDialog,
        dialogsState.restartGuideDialog,
        dialogsState.restartNoticeDialog,
        dialogsState.scriptInstallDialog,
        dialogsState.updateScriptDialog,
        tabsState.tabBarSubView,
    )
    if (open.any { it != null } || isReaderOpen() || translateBar.isOpen) return true
    return videoFrame?.hasSeekDialog() == true
}

fun WebViewActivity.closeQuickSettingsMenu() {
    if (dialogsState.quickSettingsMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.quickSettingsMenu?.dismissNow()
        dialogsState.quickSettingsMenu = null
    }
}

fun WebViewActivity.closeAllSnackbars() {
    tabsState.tabUndoSnackbar?.let { tabUndoSnackbar ->
        tabUndoSnackbar.hide(false)
        tabsState.tabUndoSnackbar = null
    }
    dialogsState.popupBlockSnackbar?.let { popupBlockSnackbar ->
        popupBlockSnackbar.hide(false)
        dialogsState.popupBlockSnackbar = null
    }
    barsState.appBlockSnackbar?.let { appBlockSnackbar ->
        appBlockSnackbar.hide(false)
        barsState.appBlockSnackbar = null
    }
    val snackbar = this.dialogsState.snackbar ?: return
    snackbar.hide(false)
    this.dialogsState.snackbar = null
}

fun WebViewActivity.showAllowPopupDialog() {
    if (currentPage == null || isClosing) {
        return
    }
    if (dialogsState.popupMenuDialog != null) {
        if (this.dialogsState.allowPopupDialog != null) {
            return
        }
    } else if (isAnyDialogOpen()) {
        return
    }
    this.dialogsState.allowPopupDialog?.let { dialogAllowPopup ->
        dialogAllowPopup.dismiss()
        this.dialogsState.allowPopupDialog = null
    }
    if (pageState.pageHost.isNullOrEmpty()) {
        showToast(this, AppR.string.invalid_url)
        return
    }
    val allowPopupDialog = DialogAllowPopup(this, currentPageUrl(false), adsDialogListener(this))
    this.dialogsState.allowPopupDialog = allowPopupDialog
    allowPopupDialog.setOnDismissListener(allowPopupDialogDismissed(this))
}

fun WebViewActivity.showBlockLinkDialog(url: String?) {
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    this.dialogsState.blockLinkDialog?.let { dialogBlockLink ->
        dialogBlockLink.dismiss()
        this.dialogsState.blockLinkDialog = null
    }
    if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    val blockLinkDialog = DialogBlockLink(this, pageState.pageUrl, url, adsDialogListener(this))
    this.dialogsState.blockLinkDialog = blockLinkDialog
    blockLinkDialog.setOnDismissListener(blockLinkDialogDismissed(this))
}

fun WebViewActivity.closeSnackbar(animate: kotlin.Boolean) {
    val tabUndoSnackbar = tabsState.tabUndoSnackbar ?: return
    tabUndoSnackbar.hide(animate)
    tabsState.tabUndoSnackbar = null
}

fun WebViewActivity.showDarkConfirmDialog() {
    if (!ZtriSettings.guideDark.value || isClosing) {
        return
    }
    if (dialogsState.setDarkDialog == null && isAnyDialogOpen()) {
        return
    }
    closeDarkConfirmDialog()
    val dialogConfirm =
        DialogConfirm(this as Activity, true, darkConfirmButtons(this))
    dialogsState.darkConfirmDialog = dialogConfirm
    dialogConfirm.setOnDismissListener(showDarkConfirmDialogDismiss(this))
}

fun WebViewActivity.closeSubMenu() {
    if (dialogsState.quickSubMenu != null) {
        popupMenu = dialogsState.quickSettingsMenu
        holdQuickMenuReopen()
        dialogsState.quickSubMenu?.dismissNow()
        dialogsState.quickSubMenu = null
    }
}

fun WebViewActivity.showLoadEmgDialog(url: String?, forceLoad: kotlin.Boolean) {
    val loadUrl: String?
    val found: kotlin.Boolean
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    closeLoadEmgDialog()
    if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
        showToast(this, AppR.string.not_supported_page)
        return
    }
    if (dialogsState.loadDialogKind == 0) {
        dialogsState.loadDialogKind = 3
        val host = UrlUtil.hostOf(url, false)
        if (!host.isNullOrEmpty() && url.startsWith("/lofi/s/", host.length)) {
            loadUrl = UrlUtil.lofiUrl(url, host)
            found = true
        } else {
            loadUrl = url
            found = false
        }
        if (((forceLoad == true) || found) && miscState.emgLoad == null) {
            val webCoord = this.webCoord
            val webEmgLoad = WebEmgLoad()
            if (webCoord != null) {
                webEmgLoad.appContext = getApplicationContext()
                webEmgLoad.parentView = webCoord
                webEmgLoad.pageUrl = loadUrl
                webEmgLoad.imagePos = -1
                val webNest = WebNestView(this)
                webEmgLoad.webNest = webNest
                webNest.setNoAutofill(true)
                webEmgLoad.webNest?.setVisibility(View.INVISIBLE)
                webEmgLoad.parentView?.addView(webEmgLoad.webNest, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
                webEmgLoad.parentView?.post(webEmgLoad.createWebTask())
            }
            miscState.emgLoad = webEmgLoad
        }
        val webEmgLoad = miscState.emgLoad
        val page = if (webEmgLoad != null) webEmgLoad.webNest else currentPage
        if (page == null) {
            return
        }
        val dialogLoadEmg = DialogLoadEmg(this, page, loadUrl, forceLoad, loadEmgListener(this))
        dialogsState.loadEmgDialog = dialogLoadEmg
        dialogLoadEmg.setOnDismissListener(emgLoadDismissed(this))
    }
}

/** The lock in the address bar: is the site secure, with a button to the full certificate (2026-11-20). */
fun WebViewActivity.showSiteSecurity() {
    if (isClosing || isAnyDialogOpen()) return
    closeMenuDialogs()
    ch.opumlabs.opumbrowser.dialog.SiteSecurityDialog(this, currentPage) { warned ->
        // the certificate of a warning page is not the page's own: show that one
        if (warned != null) ch.opumlabs.opumbrowser.dialog.DialogWebCerti(this, currentPage, warned) else onAddressMenuItem(7)
    }
}

fun WebViewActivity.showBookmarkEditDialog() {
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    dialogsState.bookEditDialog?.let { dialogWebBookEdit ->
        dialogWebBookEdit.dismiss()
        dialogsState.bookEditDialog = null
    }
    val url = currentPageUrl(true)
    if (url.isNullOrEmpty()) {
        return
    }
    val dialog =
        DialogWebBookEdit(this, null, url, pageTitleOf(currentPage, url), BrowserBookEditListener(this))
    dialogsState.bookEditDialog = dialog
    dialog.setOnDismissListener(bookEditDialogDismissed(this))
}

fun WebViewActivity.showEditShortDialog() {
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    dialogsState.editShortDialog?.let { dialogEditShort ->
        dialogEditShort.dismiss()
        dialogsState.editShortDialog = null
    }
    val url = currentPageUrl(true)
    if (url.isNullOrEmpty()) {
        return
    }
    val dialog =
        DialogEditShort(this, url, pageTitleOf(currentPage, url), BrowserEditShortListener(this))
    dialogsState.editShortDialog = dialog
    dialog.setOnDismissListener(editShortDialogDismissed(this))
}
