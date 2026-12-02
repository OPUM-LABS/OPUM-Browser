package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.quick.loadNewsImage
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.webkit.WebView
import ch.opumlabs.opumbrowser.R as AppR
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
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownPosterListener
import ch.opumlabs.opumbrowser.dialog.DialogEditShort.EditShortListener
import ch.opumlabs.opumbrowser.dialog.DialogPopupMenu
import ch.opumlabs.opumbrowser.dialog.DialogPreview.PreviewListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg.DialogMsgListener
import ch.opumlabs.opumbrowser.dialog.DialogUrlLink.UrlLinkListener
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.DialogReadListener
import ch.opumlabs.opumbrowser.dialog.DialogWebBookEdit.BookEditListener
import ch.opumlabs.opumbrowser.dialog.DialogWebSelect.WebSelectListener
import ch.opumlabs.opumbrowser.dialog.DialogWebView.DialogWebListener
import ch.opumlabs.opumbrowser.dialog.ListBookListener
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.dialog.closeReader
import ch.opumlabs.opumbrowser.main.AppIntents.pickContent
import ch.opumlabs.opumbrowser.main.AppIntents.pickImages
import ch.opumlabs.opumbrowser.main.AppIntents.requestCamera
import ch.opumlabs.opumbrowser.main.FileNames.filesSubdir
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.main.MainUtil.notifyBookUpdate
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.getContent
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyWindowBrightness
import ch.opumlabs.opumbrowser.main.ScreenUtil.screenSize
import ch.opumlabs.opumbrowser.main.StreamUtil.newMediaUri
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.TextFormat.trimMemoryCaches
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.quick.QuickAdapter
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.web.WebBookmarksDialog.BookInfoListener
import ch.opumlabs.opumbrowser.web.WebBookmarksDialog.BookListListener
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener

/* Listeners the browser hands to its dialogs and lists: bookmarks, history, links, downloads, pop-up menu, reader, desktop mode, page settings and ads. */

internal fun bookListListener(webViewActivity: WebViewActivity): BookListListener {
    fun bookActionStep(bookUrl: String?, stateParam: Int): Runnable {
        val state: Int
        state = stateParam
    
        return Runnable {
            var isScript = false
            val trimmedUrl: String? = if (bookUrl != null) bookUrl.trim { it <= ' ' } else null
            if (bookUrl != null && trimmedUrl != null && trimmedUrl.length >= 12) {
                isScript = trimmedUrl.startsWith("javascript:")
            }
            if (isScript) {
                webViewActivity.runInBackground { runJavascriptUrl(webViewActivity, bookListListenerText = bookUrl) }
                return@Runnable
            }
            if (state == 3) {
                webViewActivity.addTabPlain(null, bookUrl, true, null)
                return@Runnable
            }
            if (state == 4) {
                webViewActivity.openInNewTab(bookUrl, null)
            } else if (state == 5) {
                webViewActivity.pageTabs.createBackTab(bookUrl)
            } else if (hasZtwoFlag(16)) {
                webViewActivity.addTabPlain(null, bookUrl, true, null)
            } else {
                webViewActivity.openInCurrentPage(bookUrl, null)
            }
        }
    }
    return object : BookListListener {
        override fun onPick(path: String?) {
        }

        override fun onAction(action: Int, path: String?) {
            webViewActivity.closeBookmarksDialog()
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post(bookActionStep(path, action))
        }
    }
}

class BrowserBookInfoListener(val wa: WebViewActivity) : BookInfoListener {
    // WebBookmarksDialog.BookInfoListener
    override val icon: Bitmap?
        get() {
        val currentPage = wa.currentPage ?: return null
        return currentPage.favicon
    }

    // WebBookmarksDialog.BookInfoListener
    override val title: String?
        get() {
        val webViewActivity = wa
        return webViewActivity.pageTitleOf(webViewActivity.currentPage, webViewActivity.pageState.pageUrl)
    }

    // WebBookmarksDialog.BookInfoListener
    override val url: String?
        get() {
        return wa.currentPageUrl(true)
    }
}

internal fun historyListListener(webViewActivity: WebViewActivity): ListBookListener {
    fun historyActionStep(byteValueParam: Int, childItem: ChildItem): Runnable {
        val byteValue: Int
        byteValue = byteValueParam
    
        return Runnable {
            if (byteValue == 3) {
                val path = childItem.path
                webViewActivity.addTabPlain(null, path, true, null)
            } else if (byteValue == 4) {
                val path = childItem.path
                webViewActivity.openInNewTab(path, null)
            } else if (byteValue == 5) {
                val path = childItem.path
                webViewActivity.pageTabs.createBackTab(path)
            } else if (hasZtwoFlag(32)) {
                webViewActivity.addTabPlain(null, childItem.path, true, null)
            } else {
                webViewActivity.openInCurrentPage(childItem.path, null)
            }
        }
    }
    return object : ListBookListener {
        override fun onItem(position: Int, childItem: ChildItem?, action: Int) {
            webViewActivity.closeHistoryDialog()
            val webCoord = webViewActivity.webCoord ?: return
            if (childItem == null) {
                return
            }
            webCoord.post(historyActionStep(action, childItem))
        }

        override fun onClosed() {
        }
    }
}

class BrowserEditShortListener(val wa: WebViewActivity) : EditShortListener {
    override fun onCreated() {
        wa.miscState.leavingByIntent = true
    }

    override val icon: Bitmap?
        get() {
        val currentPage = wa.currentPage ?: return null
        return currentPage.favicon
    }
}

internal fun urlLinkListener(webViewActivity: WebViewActivity): UrlLinkListener {
    return object : UrlLinkListener {
        override fun onAction(action: Int, url: String?, label: String?) {
            webViewActivity.onUrlLinkAction(action, url, label)
        }

        override fun barHeight(): Int {
            val webBody = webViewActivity.pageState.webBody ?: return 0
            if (MainConst.isApi30) {
                return webBody.rectHeight
            }
            val sizeItem = screenSize(webViewActivity) ?: return 0
            return sizeItem.height
        }

        override fun runAction(url: String?, action: Int, type: Int, referer: String?, isImage: Boolean, title: String?) {
            webViewActivity.runLinkAction(url, action, type, referer, isImage, title)
        }

        override fun linkUrl(): String? {
            return webViewActivity.longPressState.longPressVideo
        }
    }
}

internal fun openTextViewerTask(wa: WebViewActivity, url: String? = null, title: String? = null): Runnable {
    return Runnable {
        val webViewActivity = wa
        if (webViewActivity.currentPage != null) {
            val pageLink = webViewActivity.resolvePageLink(url)
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.viewer.TextViewerActivity::class.java)
            intent.putExtra("EXTRA_PATH", url)
            intent.putExtra("EXTRA_REFERER", pageLink)
            intent.putExtra("EXTRA_NAME", title)
            webViewActivity.startActivity(intent)
        }
    }
}

internal fun downPosterListener(webViewActivity: WebViewActivity): DownPosterListener {
    return object : DownPosterListener {
        override fun posterUrl(url: String?): String? {
            val currentPage = webViewActivity.currentPage ?: return null
            return currentPage.videoPoster(currentPage.videoIndex(url))
        }
    }
}

internal fun downPageListener(webViewActivity: WebViewActivity): DownPageListener {
    return object : DownPageListener {
        override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
            val currentPage = webViewActivity.currentPage ?: return
            webViewActivity.currentPage?.saveWebArchive(
                filesSubdir(
                    webViewActivity.appContext,
                    ".page"
                ) + "/" + System.currentTimeMillis() + ".mht",
                false,
                DownPageResult(webViewActivity, pageUrl = url, path = path, icon = currentPage.favicon)
            )
        }
    }
}

internal fun popupMenuListener(wa: WebViewActivity): DialogPopupMenu.PopupMenuListener {
    fun popupTabAdded(): WebViewActivity.TabAddListener {
        return object : WebViewActivity.TabAddListener {
            override fun onTabAdded(isAdded: Boolean) {
                wa.tabsState.pendingTabUrl = null
            }
        }
    }
    fun closePopupMenu() {
        val webViewActivity = wa
        webViewActivity.closePopupMenuDialog()
    }
    return object : DialogPopupMenu.PopupMenuListener {
        override fun onItem(id: Int, url: String?, referer: String?) {
            val webViewActivity = wa
            if (id == 0) {
                webViewActivity.closePopupMenuDialog()
                webViewActivity.showWebViewDialog(url, 1, referer, false)
                return
            }
            if (id == 1) {
                webViewActivity.tabsState.pendingTabUrl = referer
                webViewActivity.addTabInGroup(null, url, true, popupTabAdded())
                webViewActivity.closePopupMenuDialog()
                return
            }
            if (id == 2) {
                webViewActivity.closePopupMenuDialog()
                webViewActivity.openLoadDialogFor(url, true)
            } else if (id == 3) {
                webViewActivity.closePopupMenuDialog()
                webViewActivity.openEmgGallery(url, true)
            } else if (id == 4) {
                webViewActivity.showAllowPopupDialog()
                val handler = webViewActivity.mainHandler ?: return
                handler.post { closePopupMenu() }
            }
        }
    }
}

internal fun runLinkActionListener(webViewActivity: WebViewActivity): DialogAdsListener {
    fun runLinkAction() {
        val runLinkActionListenerText = webViewActivity.pageState.runLinkActionListenerText
        webViewActivity.pageState.runLinkActionListenerText = null
        WebClean.removeImages(webViewActivity.currentPage, runLinkActionListenerText)
    }
    return object : DialogAdsListener {
        override fun onApply(
            changed: Boolean,
            jsChanged: Boolean,
            listChanged: Boolean,
            userChanged: Boolean,
            refreshPage: Boolean,
            pageUrl: String?
        ) {
            val noPageUrl = pageUrl.isNullOrEmpty()
            if (!noPageUrl) {
                webViewActivity.pageState.runLinkActionListenerText = pageUrl
                webViewActivity.runInBackground(Runnable { runLinkAction() })
            }
            webViewActivity.onAdsDialogResult(jsChanged, listChanged, userChanged, refreshPage)
        }
    }
}

internal fun desktopModeListener(webViewActivity: WebViewActivity): ResultListener {
    fun closePermissionDialog() {
        webViewActivity.closePermissionDialog()
    }
    return object : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            val permissionRequest = webViewActivity.pageState.permissionRequest
            val permissionOrigin = webViewActivity.pageState.permissionOrigin
            val callback = webViewActivity.pageState.dialogGeoCallback
            webViewActivity.pageState.permissionRequest = null
            webViewActivity.pageState.permissionOrigin = null
            webViewActivity.pageState.dialogGeoCallback = null
            var permissionAllow = webViewActivity.permissionState.permissionAllow
            if (deskMode) {
                var permissionBlock = webViewActivity.pageState.permissionBlock
                if (webViewActivity.permissionState.offerCamera) {
                    permissionAllow = permissionAllow or 2
                    permissionBlock = permissionBlock and -3
                }
                if (webViewActivity.permissionState.offerMic) {
                    permissionAllow = permissionAllow or 4
                    permissionBlock = permissionBlock and -5
                }
                if (webViewActivity.permissionState.offerMidi) {
                    permissionAllow = permissionAllow or 16
                    permissionBlock = permissionBlock and -17
                }
                if (webViewActivity.permissionState.offerLocation) {
                    permissionAllow = permissionAllow or 8
                    permissionBlock = permissionBlock and -9
                }
                val grantCamera = webViewActivity.permissionState.grantCamera
                val grantMic = webViewActivity.permissionState.grantMic
                val asked = when {
                    grantCamera && grantMic -> webViewActivity.requestSitePermission(1)
                    grantCamera -> webViewActivity.requestSitePermission(2)
                    grantMic -> webViewActivity.requestSitePermission(3)
                    webViewActivity.permissionState.grantLocation -> webViewActivity.requestSitePermission(4)
                    else -> false
                }
                if (asked) {
                    // the system permission dialog takes the screen: not the user leaving (no picture-in-picture)
                    webViewActivity.miscState.leavingByIntent = true
                    webViewActivity.permissionState.permissionRequest2 = permissionRequest
                    webViewActivity.permissionState.geoOrigin = permissionOrigin
                    webViewActivity.permissionState.promptGeoCallback = callback
                    webViewActivity.pageState.pendingPermissionAllow = permissionAllow
                    webViewActivity.permissionState.promptBlockMask = permissionBlock
                } else {
                    if (permissionRequest != null) {
                        permissionRequest.grant(permissionRequest.resources)
                    } else if (callback != null && !permissionOrigin.isNullOrEmpty()) {
                        callback.invoke(permissionOrigin, true, false)
                    }
                    webViewActivity.pageState.permissionHost = webViewActivity.pageState.pageHost
                    webViewActivity.pageState.sitePermissionAllow = permissionAllow
                    webViewActivity.pageState.saveBlockMask = permissionBlock
                    webViewActivity.runInBackground(savePermissionTask(webViewActivity))
                }
            } else {
                var blockMask = webViewActivity.pageState.permissionBlock
                if (webViewActivity.permissionState.offerCamera) {
                    permissionAllow = permissionAllow and -3
                    blockMask = blockMask or 2
                }
                if (webViewActivity.permissionState.offerMic) {
                    permissionAllow = permissionAllow and -5
                    blockMask = blockMask or 4
                }
                if (webViewActivity.permissionState.offerMidi) {
                    permissionAllow = permissionAllow and -17
                    blockMask = blockMask or 16
                }
                if (webViewActivity.permissionState.offerLocation) {
                    permissionAllow = permissionAllow and -9
                    blockMask = blockMask or 8
                }
                if (permissionRequest != null) {
                    permissionRequest.deny()
                } else if (callback != null && !permissionOrigin.isNullOrEmpty()) {
                    callback.invoke(permissionOrigin, false, false)
                }
                webViewActivity.pageState.permissionHost = webViewActivity.pageState.pageHost
                webViewActivity.pageState.sitePermissionAllow = permissionAllow
                webViewActivity.pageState.saveBlockMask = blockMask
                webViewActivity.runInBackground(savePermissionTask(webViewActivity))
            }
            val handler = webViewActivity.mainHandler ?: return
            handler.post { closePermissionDialog() }
        }
    }
}

internal fun onAdsDialogResult(webViewActivity: WebViewActivity) {
    webViewActivity.currentPage?.blocking?.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, true)
}

internal fun jsToggleListener(webViewActivity: WebViewActivity): DialogAdsListener {
    return object : DialogAdsListener {
        override fun onApply(
            changed: Boolean,
            jsChanged: Boolean,
            listChanged: Boolean,
            userChanged: Boolean,
            refreshPage: Boolean,
            pageUrl: String?
        ) {
            val currentPage = webViewActivity.currentPage ?: return
            if (changed) {
                currentPage.setEnableJs(jsChanged)
            }
            if (refreshPage) {
                webViewActivity.reloadPage()
            }
        }
    }
}

internal fun readDialogListener(webViewActivity: WebViewActivity): DialogReadListener {
    fun openInGroupStep(url: String) {
        webViewActivity.addTabInGroup(null, url, true, null)
    }
    fun applyBarColorsStep(topBarColor: Int, bottomBarColor: Int, windowBgColor: Int) {
        val topBarColor = webViewActivity.barsState.topBarColor
        val topBarColorNow = topBarColor
        if (topBarColor != topBarColorNow || webViewActivity.barsState.bottomBarColor != bottomBarColor) {
            webViewActivity.barsState.topBarColor = topBarColorNow
            webViewActivity.barsState.bottomBarColor = bottomBarColor
            webViewActivity.applyBodyColors(webViewActivity.pageThemeColor(), webViewActivity.navBarColorNow())
        }
        if (webViewActivity.barsState.windowBgColor != windowBgColor) {
            webViewActivity.postWindowBackgroundUpdate()
        }
    }
    return object : DialogReadListener {
        override fun currentWeb(): WebNestView? {
            return webViewActivity.currentPage
        }

        override fun openUrl(url: String?) {
            val dialogViewRead = webViewActivity.dialogsState.viewReadDialog
            webViewActivity.dialogsState.viewReadDialog = null
            if (dialogViewRead != null && !webViewActivity.pageState.readDialogOpen) {
                webViewActivity.pageState.readDialogOpen = dialogViewRead.handleBack()
            }
            webViewActivity.quickState.quickAddDialogOpen = false
            webViewActivity.translateState.lastTransLang = null
            val webCoord = webViewActivity.webCoord ?: return
            if (url == null) {
                return
            }
            webCoord.post { openInGroupStep(url) }
        }

        override fun openInNewTab(url: String?) {
            val currentPage = webViewActivity.currentPage
            val quickView: QuickView? = if (currentPage == null) null else currentPage.quickPanel
            val quickAdapter: QuickAdapter? = if (currentPage == null || quickView == null) null else quickView.itemAdapter
            val rows = if (currentPage == null || quickView == null || quickAdapter == null || url.isNullOrEmpty()) null else quickAdapter.host
            if (rows == null || quickAdapter == null || rows.firstVisible() < 0) {
                return
            }
            // the news card of the article just read gets its picture again
            for (iT in rows.firstVisible()..rows.lastVisible()) {
                val quickHolder: QuickHolder? = rows.rowAt(iT)
                val quickItem: QuickItem? = if (quickHolder != null) quickAdapter.itemAt(quickHolder.pos) else null
                if (quickHolder != null && quickItem != null && quickItem.itemKind == 7 && url == quickItem.path) {
                    quickAdapter.loadNewsImage(quickItem, quickHolder.thumb, iT)
                    return
                }
            }
        }

        override fun onClosed() {
            webViewActivity.stopTts()
            webViewActivity.finishActionMode()
            webViewActivity.currentPage?.pauseOnce()
        }

        override fun applyColors(topColor: Int, bottomColor: Int, backColor: Int) {
            webViewActivity.currentPage?.onResume()
            if ((webViewActivity.barsState.topBarColor == topColor && webViewActivity.barsState.bottomBarColor == bottomColor && webViewActivity.barsState.windowBgColor == backColor)) return
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { applyBarColorsStep(topColor, bottomColor, backColor) }
        }

        override fun printPage(webView: WebView?, title: String?) {
            webViewActivity.printPage(webView, title)
        }

        override fun onSpeak() {
            val dialogViewRead = webViewActivity.dialogsState.viewReadDialog
            webViewActivity.dialogsState.viewReadDialog = null
            dialogViewRead?.closeReader(null)
            webViewActivity.pageState.readDialogOpen = false
            webViewActivity.quickState.quickAddDialogOpen = false
            webViewActivity.applyTransLang()
        }

        override fun isSpeaking(): Boolean {
            if (!webViewActivity.speechState.ttsPanelShown) {
                return false
            }
            webViewActivity.stopTts()
            return true
        }
    }
}

internal fun applyViewCookie(webViewActivity: WebViewActivity): DialogApplyListener {
    return object : DialogApplyListener {
        override fun onApply() {
            val currentPage = webViewActivity.currentPage ?: return
            currentPage.setViewCookie(webViewActivity.appContext)
        }
    }
}

internal fun navColorSeek(webViewActivity: WebViewActivity): DialogSeekListener {
    return object : DialogSeekListener {
        override fun onValue(newValue: Int) {
            if (webViewActivity.currentPage == null) {
                return
            }
            webViewActivity.applyBodyColors(webViewActivity.pageThemeColor(), newValue)
        }
    }
}

internal fun menuReopenRelease(webViewActivity: WebViewActivity) {
    webViewActivity.dialogsState.menuJustClosed = false
}

internal fun holdQuickMenuReopen(webViewActivity: WebViewActivity) {
    webViewActivity.dialogsState.quickMenuJustClosed = false
}

internal fun urlLinkDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeUrlLinkDialog()
        webViewActivity.longPressState.longPressVideo = null
    }
}

internal fun setUrlDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeSetUrlDialog()
    }
}

internal fun popupMenuDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closePopupMenuDialog()
    }
}

internal fun dialogWebListener(wa: WebViewActivity, url: String? = null): DialogWebListener {
    return object : DialogWebListener {
        override fun onAction(action: Int, url: String?, label: String?) {
            val webViewActivity = wa
            webViewActivity.closeWebViewDialog()
            webViewActivity.onUrlLinkAction(action, url, label)
        }

        override fun onClosed() {
            val webViewActivity = wa
            webViewActivity.closeWebViewDialog()
            webViewActivity.showAllowPopupDialog()
        }

        override fun onDownload(url: String?, userAgent: String?, mimeType: String?, size: Long) {
            wa.onPageDownload(url, userAgent, mimeType, size, false)
        }

        override fun onNewWindow(webNestView: WebNestView?, url: String?) {
            val webViewActivity = wa
            webViewActivity.closeWebViewDialog()
            if (webNestView == null) {
                webViewActivity.addTabInGroup(null, url, true, null)
                return
            }
            val isShortcutPage = "file:///android_asset/shortcut.html" == url
            webNestView.startPage = isShortcutPage
            val webNestFrame = WebNestFrame(webViewActivity)
            webNestFrame.setDarkBars(isShortcutPage)
            webNestFrame.addPage(webNestView, 0, 0)
            webViewActivity.addTabInGroup(webNestFrame, url, true, null)
        }

        override fun onShown() {
            val webViewActivity = wa
            webViewActivity.closeWebViewDialog()
            webViewActivity.openLoadDialogFor(url, true)
        }

        override fun onHidden() {
            val webViewActivity = wa
            webViewActivity.closeWebViewDialog()
            webViewActivity.openEmgGallery(url, true)
        }
    }
}

internal fun webViewDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeWebViewDialog()
    }
}

internal fun quickEditDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeQuickEditDialog()
    }
}

internal fun deleteItemDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeDeleteItemDialog()
    }
}

class JsMessageDialogApply(val wa: WebViewActivity) : DialogApplyListener {
    override fun onApply() {
        val webViewActivity = wa
        webViewActivity.tabsState.jsResult?.let { jsResult ->
            jsResult.confirm()
            webViewActivity.tabsState.jsResult = null
        }
        webViewActivity.closeJsMessageDialog()
    }
}

internal fun jsMessageDialogCancelled(webViewActivity: WebViewActivity): DialogInterface.OnCancelListener {
    return DialogInterface.OnCancelListener { dialogInterface ->
        webViewActivity.closeJsMessageDialog()
    }
}

internal fun jsMessageDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeJsMessageDialog()
    }
}

internal fun menuDialogsDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeMenuDialogs()
        if (webViewActivity.dialogsState.mainMenuActionDone) {
            webViewActivity.showMainMenu(webViewActivity.dialogsState.mainMenuAnchor)
        }
    }
}

class ExitFindOnApply(val wa: WebViewActivity) : DialogApplyListener {
    override fun onApply() {
        wa.pageFind.exit(true)
    }
}

internal fun historyDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeHistoryDialog()
    }
}

internal fun dialogMsgListener(webViewActivity: WebViewActivity): DialogMsgListener {
    fun clearRecentStep(): Runnable {
        fun closeClearRecent() {
            val dialogSetMsg = webViewActivity.dialogsState.clearRecentDialog ?: return
            dialogSetMsg.dismiss()
            webViewActivity.dialogsState.clearRecentDialog = null
        }
        return Runnable {
            DbBookRecent.clearSecret(webViewActivity.appContext, SyncSettings.secretMode.value)
            val webCoord = webViewActivity.webCoord
            if (webCoord == null) {
                return@Runnable
            }
            webCoord.post { closeClearRecent() }
        }
    }
    return object : DialogMsgListener {
        override fun onConfirm() {
            val dialogSetMsg = webViewActivity.dialogsState.clearRecentDialog ?: return
            dialogSetMsg.startBusy()
            webViewActivity.runInBackground(clearRecentStep())
        }

        override fun onHelp() {
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            // recent searches live on Start page & search › Search (2026-11-26)
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.SearchSettingsActivity::class.java)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.startActivity(intent)
        }
    }
}

internal fun clearRecentDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.clearRecentDialog?.let { dialogSetMsg ->
            dialogSetMsg.dismiss()
            webViewActivity.dialogsState.clearRecentDialog = null
        }
    }
}

class DeletedToast(val wa: WebViewActivity) : Runnable {

    private fun deletedToast() {
        val webViewActivity = wa
        val deleted = AppR.string.deleted
        showToast(webViewActivity, deleted)
    }

    override fun run() {
        val handler = wa.mainHandler ?: return
        handler.post { deletedToast() }
    }
}

class BrowserBookEditListener(val wa: WebViewActivity) : BookEditListener {
    override fun onSaved(id: Long, folder: String?, url: String?) {
        val added = AppR.string.added
        val webViewActivity = wa
        showToast(webViewActivity, added)
        webViewActivity.pageBars.tintBars(true)
        notifyBookUpdate(webViewActivity.appContext, false)
    }

    override val icon: Bitmap?
        get() {
        val currentPage = wa.currentPage ?: return null
        return currentPage.favicon
    }
}

internal fun bookEditDialogDismissed(wa: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        val webViewActivity = wa
        webViewActivity.dialogsState.bookEditDialog?.let { dialogWebBookEdit ->
            dialogWebBookEdit.dismiss()
            webViewActivity.dialogsState.bookEditDialog = null
        }
    }
}

internal fun editShortDialogDismissed(wa: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        val webViewActivity = wa
        webViewActivity.dialogsState.editShortDialog?.let { dialogEditShort ->
            dialogEditShort.dismiss()
            webViewActivity.dialogsState.editShortDialog = null
        }
    }
}

class BrowserWebSelectListener(val wa: WebViewActivity) : WebSelectListener {
    override fun onPick(type: Int) {
        val activity = wa
        if (openPicker(activity, type)) {
            activity.miscState.leavingByIntent = true
        } else {
            activity.deliverFileChooserResult(null)
        }
    }

    /** Opens the camera (10 photo, 11 video) or a file picker for the page's file field. False when none opened. */
    private fun openPicker(activity: WebViewActivity, type: Int): Boolean {
        if (type == 10 || type == 11) {
            if (requestCamera(activity, if (type == 10) 28 else 29)) return true
            val mediaUri = newMediaUri(RequestCode.CAMERA_OR_FILE, activity, type == 11)
            activity.pageState.cameraUri = mediaUri
            return mediaUri != null
        }
        if ((type == 4 || type == 5) && getContent(activity, type, true, RequestCode.CAMERA_OR_FILE)) {
            return true
        }
        if (type == 4 && pickImages(RequestCode.PICK_IMAGES, activity, true)) {
            activity.pageState.fileChooserCallback2 = activity.pageState.fileChooserCallback
            activity.pageState.fileChooserCallback = null
            return true
        }
        if (pickContent(activity, type, true, RequestCode.PICK_FILES)) {
            activity.pageState.fileChooserCallback3 = activity.pageState.fileChooserCallback
            activity.pageState.fileChooserCallback = null
            return true
        }
        showToast(activity, AppR.string.apps_none)
        return false
    }

    override fun onCancel() {
        wa.deliverFileChooserResult(null)
    }
}

class WebSelectDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        val webViewActivity = wa
        val dialogWebSelect = webViewActivity.dialogsState.webSelectDialog ?: return
        dialogWebSelect.dismiss()
        webViewActivity.dialogsState.webSelectDialog = null
    }
}

internal fun urlLinkPreviewListener(webViewActivity: WebViewActivity): PreviewListener {
    return object : PreviewListener {
        override fun copyUrl(url: String?) {
            copyTextToast(webViewActivity, AppR.string.copied_clipboard, "Copied URL", url)
        }

        override fun openFile(url: String?, size: Long, isVideo: Boolean) {
            webViewActivity.closePreImageDialog()
            webViewActivity.closeUrlLinkDialog()
            webViewActivity.requestImagePreview(url, null, false)
        }

        override fun download(url: String?, mimeType: String?) {
            val linkActionUrl = webViewActivity.pageState.linkActionUrl
            webViewActivity.closePreImageDialog()
            webViewActivity.closeUrlLinkDialog()
            webViewActivity.requestSetDownDialog(url, linkActionUrl, mimeType)
        }

        override fun share(url: String?) {
            val linkActionUrl = webViewActivity.pageState.linkActionUrl
            webViewActivity.closePreImageDialog()
            webViewActivity.closeUrlLinkDialog()
            webViewActivity.openIntentUrl(url, linkActionUrl)
        }

        override fun openWith(url: String?, mimeType: String?) {
            webViewActivity.closePreImageDialog()
            webViewActivity.dialogsState.urlLinkDialog?.loadImageData(true)
        }
    }
}

internal fun gridDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    fun trimCaches() {
        TextFormat.trimMemoryCaches()
    }
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.resumePausedPage()
        webViewActivity.dialogsState.gridDialog?.let { webGridDialog ->
            webGridDialog.dismiss()
            webViewActivity.dialogsState.gridDialog = null
        }
        webViewActivity.clearDataCaches()
        webViewActivity.runInBackground(Runnable { trimCaches() })
    }
}

internal fun viewSrcDialogDismissed(wa: WebViewActivity): DialogInterface.OnDismissListener {
    fun restoreBrightnessStep() {
        val webViewActivity = wa
        if (webViewActivity.mainHandler == null) {
            return
        }
        applyWindowBrightness(webViewActivity.window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
    }
    return DialogInterface.OnDismissListener { dialogInterface ->
        val webViewActivity = wa
        webViewActivity.resumePausedPage()
        webViewActivity.dialogsState.viewSrcDialog?.let { dialogViewSrc ->
            dialogViewSrc.dismiss()
            webViewActivity.dialogsState.viewSrcDialog = null
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@OnDismissListener
        }
        handler.post { restoreBrightnessStep() }
    }
}
