package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import android.content.DialogInterface
import android.content.Intent
import android.view.View
import android.webkit.DownloadListener
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isVideoExt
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
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfBtnListener
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfListener
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl
import ch.opumlabs.opumbrowser.dialog.DialogSetDown
import ch.opumlabs.opumbrowser.dialog.DialogSetDown.SetDownListener
import ch.opumlabs.opumbrowser.dialog.setExtension
import ch.opumlabs.opumbrowser.dialog.updateList
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.AppIntents.openWithChooser
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames.dispositionFileName
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.lowerExtOf
import ch.opumlabs.opumbrowser.main.FileNames.safeFileName
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownBusyListener
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.UrlSites.isPhnGif
import ch.opumlabs.opumbrowser.main.UrlUtil.nextPageUrl
import ch.opumlabs.opumbrowser.main.UrlSites.phTitle
import ch.opumlabs.opumbrowser.main.flushFinished
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevPageListener
import ch.opumlabs.opumbrowser.wview.WebDownView
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList

/*
 * The browser activity's downloads callbacks and runnables (its former inner classes),
 * now top-level classes that get the activity as `wa`. Bodies unchanged except that activity members are reached
 * through `wa`.
 */

internal fun showDownNotiPanel(webViewActivity: WebViewActivity): Runnable {
    fun imageButtonListener(): FltViewListener {
        return object : FltViewListener {
            override fun onTap(view: View?, button: Int) {
                if (webViewActivity.floatingState.imageButton == null) {
                    return
                }
                webViewActivity.currentPage?.media?.setDownNoti(false)
                webViewActivity.floatingState.imageButton?.setNoti(false)
                webViewActivity.onDownIconClick(view)
            }

            override fun onGone() {
                webViewActivity.hideMoveHint()
            }

            override fun onLongPress(view: View?) {
                webViewActivity.showMoveHint(view)
            }
        }
    }
    return Runnable {
        if (webViewActivity.pageState.webBody == null || webViewActivity.mainHandler == null) {
            return@Runnable
        }
        webViewActivity.floatingState.imageButton?.let { webDownView ->
            webDownView.refreshIcon()
            return@Runnable
        }
        webViewActivity.barsState.downIconColor = 1234
        webViewActivity.pageBars.updateDownBadge()
        try {
            val imageButton = WebDownView(webViewActivity)
            webViewActivity.floatingState.imageButton = imageButton
            imageButton.refreshColors()
            webViewActivity.floatingState.imageButton?.setVisibility(View.GONE)
            webViewActivity.floatingState.imageButton?.setListener(imageButtonListener())
            val webBody = webViewActivity.pageState.webBody
            val imageButtonNow = webViewActivity.floatingState.imageButton
            val width = MainApp.dp48
            webViewActivity.floatingState.overlays?.addView(imageButtonNow, width, width)
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDownloadsHandlers.onLongPress", e)
        }
    }
}

internal fun downNotiPanelRefresh(webViewActivity: WebViewActivity) {
    webViewActivity.floatingState.imageButton?.showNow()
}

internal fun downPageDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.downPageDialog?.let { dialogDownPage ->
            dialogDownPage.dismiss()
            webViewActivity.dialogsState.downPageDialog = null
        }
    }
}

internal fun applyPendingDocFind(webViewActivity: WebViewActivity, findText: String? = null) {
    if (findText.isNullOrEmpty() || webViewActivity.currentPage == null) {
        return
    }
    webViewActivity.resetTranslate(false)
    loadHtml(webViewActivity.currentPage, webViewActivity.pageState.pageUrl, findText)
}

internal fun downUrlDialogApplyPending(webViewActivity: WebViewActivity) {
    webViewActivity.dialogsState.downUrlDialog?.let { dialogDownUrl ->
        dialogDownUrl.appCode = 0
        val downListItem = dialogDownUrl.downItemIn
        if (downListItem != null) {
            dialogDownUrl.downItemIn = null
            val url = downListItem.url
            dialogDownUrl.m3u8Url = url
            dialogDownUrl.downUrl = url
            dialogDownUrl.posterUrl = downListItem.audioUrl
            dialogDownUrl.fileSize = downListItem.fileSize
            dialogDownUrl.setExtension(downListItem.title)
            dialogDownUrl.updateList(false)
        } else {
            val m3u8Item = dialogDownUrl.m3u8In
            if (m3u8Item != null) {
                dialogDownUrl.m3u8In = null
                dialogDownUrl.pickM3u8(m3u8Item)
                dialogDownUrl.updateList(false)
            } else {
                val faceItem = dialogDownUrl.faceIn
                if (faceItem != null) {
                    dialogDownUrl.faceIn = null
                    val label = faceItem.label
                    dialogDownUrl.m3u8Url = DialogDownUrl.joinUrl(dialogDownUrl.downUrl, label)
                    dialogDownUrl.downUrl = faceItem.url
                    dialogDownUrl.posterUrl = faceItem.posterUrl
                    dialogDownUrl.fileSize = faceItem.fileSize
                    dialogDownUrl.setExtension(label)
                    dialogDownUrl.updateList(false)
                }
            }
        }
    }
}

class ShowDownUrlDialog(val wa: WebViewActivity, val fromBridge: Boolean = false, val name: String? = null, val source: Int = 0, val list: MutableList<WebViewActivity.FaceItem?>? = null, val reel: Boolean = false, val mode: Int = 0, val url: String? = null, val disposition: String? = null, val mime: String? = null, val length: Long = 0, val type: Int = 0, val label: String? = null, val faceItems: ArrayList<WebViewActivity.FaceItem?>? = null, val index: Int = 0, val listItems: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>? = null) : Runnable {
    override fun run() {
        val webViewActivity = wa
        val mode = this@ShowDownUrlDialog.mode
        val url = this@ShowDownUrlDialog.url
        val disposition = this@ShowDownUrlDialog.disposition
        val mime = this@ShowDownUrlDialog.mime
        val length = this@ShowDownUrlDialog.length
        val type = this@ShowDownUrlDialog.type
        val label = this@ShowDownUrlDialog.label
        val faceItems = this@ShowDownUrlDialog.faceItems
        val index = this@ShowDownUrlDialog.index
        val listItems = this@ShowDownUrlDialog.listItems
        val fromBridge = this@ShowDownUrlDialog.fromBridge
        val name = this@ShowDownUrlDialog.name
        val source = this@ShowDownUrlDialog.source
        val list = this@ShowDownUrlDialog.list
        val reel = this@ShowDownUrlDialog.reel
        if (webViewActivity.dialogsState.downUrlDialog == null) {
            webViewActivity.closeDownUrlDialog()
            webViewActivity.pageButtons.updateRssButton(false)
            val dialogDownUrl = DialogDownUrl(
                webViewActivity,
                url,
                label,
                name,
                disposition,
                mime,
                length,
                type,
                source,
                faceItems,
                index,
                list,
                mode,
                showDownBlobDialog(webViewActivity)
            )
            webViewActivity.dialogsState.downUrlDialog = dialogDownUrl
            if (source == 1) {
                val webCoord = webViewActivity.webCoord
                val currentPage = webViewActivity.currentPage
                dialogDownUrl.webCoord = webCoord
                dialogDownUrl.sourcePage = currentPage
                dialogDownUrl.startState = 1
            } else if (source == 2) {
                val webVideoFrame = webViewActivity.videoFrame
                val webCoord = webViewActivity.webCoord
                if (webVideoFrame != null) {
                    val currentPage = webViewActivity.currentPage
                    dialogDownUrl.webCoord = webCoord
                    dialogDownUrl.sourcePage = currentPage
                    dialogDownUrl.snsState = 1
                    dialogDownUrl.startState = 2
                } else if (reel) {
                    val currentPage = webViewActivity.currentPage
                    dialogDownUrl.webCoord = webCoord
                    dialogDownUrl.sourcePage = currentPage
                    dialogDownUrl.snsState = 2
                    dialogDownUrl.startState = 2
                } else {
                    dialogDownUrl.webCoord = webCoord
                    dialogDownUrl.sourcePage = null
                    dialogDownUrl.snsState = 0
                    dialogDownUrl.startState = 2
                }
            } else if (!faceItems.isNullOrEmpty()) {
                webViewActivity.dialogsState.downUrlDialog?.webCoord = webViewActivity.webCoord
            } else if (!listItems.isNullOrEmpty()) {
                val downUrlDialog = webViewActivity.dialogsState.downUrlDialog ?: return
                if (listItems.isEmpty()) {
                    downUrlDialog.loadState = 0
                } else {
                    downUrlDialog.loadState = 1
                }
                downUrlDialog.itemsIn = listItems
            } else if (fromBridge) {
                val downUrlDialog = webViewActivity.dialogsState.downUrlDialog
                if (fromBridge) {
                    downUrlDialog?.loadState = 2
                } else {
                    downUrlDialog?.loadState = 0
                }
            }
            val downUrlDialog = webViewActivity.dialogsState.downUrlDialog
            if (downUrlDialog != null) {
                downUrlDialog.posterListener = downPosterListener(webViewActivity)
                downUrlDialog.setOnDismissListener(downUrlDialogDismissed(webViewActivity))
            }
            if (webViewActivity.videoFrame != null) {
                webViewActivity.dialogsState.downUrlDialog?.noDim = true
            }
        }
    }
}

internal fun showSetDownDialog(wa: WebViewActivity, url: String? = null, name: String? = null, dirName: String? = null): Runnable {
    return Runnable {
        val webViewActivity = wa
        if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
            webViewActivity.closeSetDownDialog()
            if (webViewActivity.videoFrame != null) {
                webViewActivity.videoState.videoDialogOpen = true
                AppState.setOverlayDark(true)
            }
            val dialogSetDown = DialogSetDown(
                webViewActivity,
                url,
                dirName,
                setDownListener(webViewActivity, url = url, name = name, dirName = dirName)
            )
            webViewActivity.dialogsState.setDownDialog = dialogSetDown
            dialogSetDown.setOnDismissListener(setDownDialogDismissed(webViewActivity))
            if (webViewActivity.videoFrame != null) {
                webViewActivity.dialogsState.setDownDialog?.noDim = true
            }
        }
    }
}

internal fun openDownloadDialogTask(wa: WebViewActivity, url: String? = null, disposition: String? = null, mime: String? = null, referer: String? = null, title: String? = null, fileName: String? = null, faceItems: ArrayList<WebViewActivity.FaceItem?>? = null, listItems: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>? = null, pageUrl: String? = null, pageTitle: String? = null, length: Long = 0, type: Int = 0, external: Boolean = false, index: Int = 0, fromBridge: Boolean = false): Runnable {
    fun prepareDownloadStep(): Runnable {
        fun instagramReelUrl(page: String?): String? {
            if (page.isNullOrEmpty() || !page.startsWith("https://www.instagram.com/")) {
                return null
            }
            val at = page.indexOf("/reels/")
            if (at <= 0) {
                return null
            }
            val idStart = at + 7
            val slash = page.indexOf('/', idStart)
            if (slash > idStart && slash + 1 != page.length) {
                val head = page.substring(0, at)
                val tail = page.substring(slash)
                if (!head.isNullOrEmpty() && !tail.isNullOrEmpty()) {
                    return "$head/reel$tail"
                }
            }
            return page.replace("/reels/", "/reel/")
        }
        fun videoName(
            webViewActivity: WebViewActivity,
            url: String?,
            disposition: String?,
            pageTitle: String?
        ): String? {
            var name = dispositionFileName(disposition)
            if (!name.isNullOrEmpty()) {
                if (name.endsWith(".m3u8")) {
                    return name.substring(0, name.length - 4) + "mp4"
                }
                if (isVideoExt(lowerExtOf(name))) {
                    return name
                }
            } else {
                name = safeFileName(pageTitle)
                if (name.isNullOrEmpty()) {
                    return null
                }
            }
            if (webViewActivity.pageState.pageHost?.endsWith("pornhub.com") == true) {
                name = phTitle(name)
            }
            var ext: String? = "mp4"
            if (!url.isNullOrEmpty() && !url.startsWith("tsfile:")) {
                val urlExt = fileExtOf(url, false)
                if (isVideoExt(urlExt)) {
                    ext = urlExt
                }
            }
            return "$name.$ext"
        }
        return Runnable {
            val activity = wa
            val fromMenu = activity.pageState.fromMenu
            var url = url
            val disposition = disposition
            var mime = mime
            val length = length
            var type = type
            val referer = referer
            val title = title
            val fileName = fileName
            val extFlag = external
            val faceItemsNow = faceItems
            val index = index
            val listItemsNow = listItems
            val fromBridge = fromBridge
            val pageUrl = pageUrl
            val pageTitle = pageTitle

            var source = if (extFlag) 1 else 0
            var reel = false
            if (type == 5 && !url.isNullOrEmpty()) {
                if (url.startsWith("https://www.instagram.com/")) {
                    source = 2
                } else if (url == "insta_dummy") {
                    url = instagramReelUrl(pageUrl)
                    if (url.isNullOrEmpty()) {
                        url = pageUrl
                    }
                    source = 2
                    reel = true
                } else if (url == "twit_dummy") {
                    url = nextPageUrl(pageUrl)
                    if (url.isNullOrEmpty()) {
                        url = pageUrl
                    }
                    source = 1
                }
            }
            if (type == 0 && !mime.isNullOrEmpty()) {
                if (mime.startsWith("image")) {
                    type = 4
                } else if (mime.startsWith("video")) {
                    type = 5
                } else if (mime.startsWith("audio") || mime == "application/ogg" || mime == "application/x-ogg") {
                    type = 6
                }
            }
            var name: String?
            if (!fileName.isNullOrEmpty()) {
                name = fileName
            } else if (type == 5) {
                if (activity.pageState.pageHost?.endsWith("soundcloud.com") == true && !url.isNullOrEmpty() && url.contains(".mp3")
                ) {
                    mime = "audio/*"
                    name = "Sound.mp3"
                    type = 6
                } else {
                    name = videoName(activity, url, disposition, pageTitle)
                }
            } else if (type == 4 && activity.pageState.pageHost?.endsWith("pornhub.com") == true && UrlSites.isPhnGif(
                    url
                )
            ) {
                name = safeFileName(pageTitle)
                if (!name.isNullOrEmpty()) {
                    name = phTitle(name) + ".gif"
                }
            } else {
                name = null
            }
            if (!AlbumSettings.dappPkg.value.isNullOrEmpty() && !AlbumSettings.dappCls.value.isNullOrEmpty() && source == 0) {
                // An album folder is configured: save directly without asking.
                if (activity.mainHandler != null) {
                    activity.mainHandler?.post(ShowDownloadDialogTask(activity, tabsOpenDownloadDialogTaskText = name, url = url, miscOpenDownloadDialogTaskText = mime))
                }
                return@Runnable
            }
            val mode = 0
            activity.dialogsState.downloadPageUrl = referer
            if (activity.videoFrame != null) {
                activity.videoState.videoDialogOpen = true
                AppState.setOverlayDark(true)
            }
            val label = if (title.isNullOrEmpty()) activity.resolvePageLink(url) else title
            val pubList = activity.currentPage?.pubList
            if (activity.webCoord != null) {
                activity.webCoord?.post(ShowDownUrlDialog(activity, fromBridge = fromBridge, name = name, source = source, list = pubList, reel = reel, mode = mode, url = url, disposition = disposition, mime = mime, length = length, type = type, label = label, faceItems = faceItemsNow, index = index, listItems = listItemsNow))
            }
        }
    }
    return Runnable {
        wa.runInBackground(prepareDownloadStep())
    }
}

internal fun videoDownFound(webViewActivity: WebViewActivity) {
    if (webViewActivity.currentPage != null) {
        webViewActivity.videoState.videoDownFound = true
        webViewActivity.videoFrame?.setVideoDown(true)
        if (webViewActivity.isInputBusy() || webViewActivity.pageState.onYouTube) {
            return
        }
        var found = false
        if (ZoneSettings.downPos.value == 1 && webViewActivity.barsState.topDownIcon != null) {
            webViewActivity.currentPage?.media?.setDownNoti(true)
            webViewActivity.barsState.topDownIcon?.showDot(true, true)
            webViewActivity.barsState.topDownIcon?.setVisibility(View.VISIBLE)
        }
        if (ZoneSettings.downPos.value == 2 && webViewActivity.barsState.bottomDownIcon != null) {
            webViewActivity.currentPage?.media?.setDownNoti(true)
            webViewActivity.barsState.bottomDownIcon?.showDot(true, true)
            webViewActivity.barsState.bottomDownIcon?.setVisibility(View.VISIBLE)
        }
        if (ZoneSettings.downPos.value == 3 && webViewActivity.floatingState.imageButton != null) {
            val videoDownCount = webViewActivity.videoState.videoDownCount
            if (videoDownCount < 2) {
                webViewActivity.videoState.videoDownCount = videoDownCount + 1
                found = true
            }
            val currentPage = webViewActivity.currentPage
            if (currentPage != null && currentPage.media.downNotiHidden) {
                currentPage.media.setDownNoti(true)
                webViewActivity.floatingState.imageButton?.setNoti(true)
                found = true
            }
            if (found) {
                val updatePending = webViewActivity.pageBars.isBarUpdatePending()
                val webDownView = webViewActivity.floatingState.imageButton
                if (updatePending) {
                    webDownView?.showNow()
                } else {
                    webDownView?.pulse()
                }
            }
        }
        webViewActivity.pageBars.setDownIconAlert(true)
    }
}

internal fun placeDownIconsIfNeeded(webViewActivity: WebViewActivity) {
    if (webViewActivity.pageBars.needsDownIcon()) {
        webViewActivity.pageBars.placeDownIcons()
    }
}

class PageDownloadListener(val wa: WebViewActivity) : DownloadListener {
    override fun onDownloadStart(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long
    ) {
        wa.onPageDownload(url, contentDisposition, mimeType, contentLength, true)
    }
}

internal fun focusResumeDownloads(webViewActivity: WebViewActivity) {
    webViewActivity.focusPending = false
    if (webViewActivity.hasWindowFocusNow) return
    val mainApp = MainApp.from(webViewActivity.applicationContext) ?: return
    if (!mainApp.downBinding) return
    val mainDownSvc = mainApp.downService ?: return
    mainDownSvc.flushFinished(false)
}

internal fun downGuideDialogListener(webViewActivity: WebViewActivity): DialogConfListener {
    return object : DialogConfListener {
        override fun onResult(confirmed: Boolean) {
            if (confirmed) {
                ReadSettings.edit(webViewActivity.appContext) { set(ReadSettings.guideDown, false) }
            }
            webViewActivity.closeDownGuideDialog()
        }
    }
}

internal fun downGuideDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeDownGuideDialog()
        webViewActivity.runDownAction(0)
    }
}

internal fun onPageDownloadListener(webViewActivity: WebViewActivity): WebViewActivity.PrevPageListener {
    return object : WebViewActivity.PrevPageListener {
        override fun onDone() {
            val pendingDownloadUrl = webViewActivity.downloadsState.pendingDownloadUrl
            val pendingDownloadDisposition = webViewActivity.downloadsState.pendingDownloadDisposition
            val pendingDownloadMime = webViewActivity.downloadsState.pendingDownloadMime
            val pendingDownloadLength = webViewActivity.downloadsState.pendingDownloadLength
            val pendingDownloadUseCurrent = webViewActivity.downloadsState.pendingDownloadUseCurrent
            webViewActivity.downloadsState.pendingDownloadUrl = pendingDownloadUrl
            webViewActivity.downloadsState.pendingDownloadDisposition = pendingDownloadDisposition
            webViewActivity.downloadsState.pendingDownloadMime = pendingDownloadMime
            webViewActivity.downloadsState.pendingDownloadLength = pendingDownloadLength
            webViewActivity.downloadsState.pendingDownloadUseCurrent = pendingDownloadUseCurrent
            webViewActivity.startUrlDownload(pendingDownloadUrl, pendingDownloadDisposition, pendingDownloadMime, pendingDownloadLength)
        }
    }
}

class ShowDownloadDialogTask(val wa: WebViewActivity, val tabsOpenDownloadDialogTaskText: String? = null, val url: String? = null, val miscOpenDownloadDialogTaskText: String? = null) : Runnable {
    override fun run() {
        val webViewActivity = wa
        val url = this@ShowDownloadDialogTask.url
        val tabsOpenDownloadDialogTaskText = this@ShowDownloadDialogTask.tabsOpenDownloadDialogTaskText
        val miscOpenDownloadDialogTaskText = this@ShowDownloadDialogTask.miscOpenDownloadDialogTaskText
        AppIntents.openWithChooser(
            webViewActivity,
            AlbumSettings.dappPkg.value,
            AlbumSettings.dappCls.value,
            url,
            webViewActivity.pageState.pageUrl,
            tabsOpenDownloadDialogTaskText,
            miscOpenDownloadDialogTaskText
        )
    }
}

internal fun downUrlDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeDownUrlDialog()
        webViewActivity.pageButtons.updateImageButton(true)
        webViewActivity.dialogsState.downloadPageUrl = null
        if (ZtwoSettings.quickDown.value) {
            return@OnDismissListener
        }
        webViewActivity.pageButtons.updateRssButton(true)
    }
}

internal fun setDownListener(wa: WebViewActivity, url: String? = null, name: String? = null, dirName: String? = null): SetDownListener {
    return object : SetDownListener {
        override fun onPick(label: String?, packageName: String?, className: String?) {
            val webViewActivity = wa
            openWithChooser(webViewActivity, packageName, className, url, webViewActivity.pageState.pageUrl, name, dirName)
        }
    }
}

internal fun setDownDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeSetDownDialog()
    }
}

class DownBlobDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        wa.closeDownBlobDialog()
    }
}

internal fun downFontDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeDownFontDialog()
    }
}

internal fun runDownActionTask(wa: WebViewActivity, action: Int = 0): Runnable {
    return Runnable {
        val webViewActivity = wa
        val currentPage = webViewActivity.currentPage
        if (currentPage != null) {
            if (action == 0 && webViewActivity.videoFrame != null && webViewActivity.videoState.videoMode == VideoSource.INSTAGRAM) {
                webViewActivity.openMediaUrl(webViewActivity.pageState.pageUrl, null)
            } else {
                val downVideo = currentPage.media.downVideo
                if (downVideo.isNullOrEmpty()) {
                    if (action == 0) {
                        showToast(webViewActivity, AppR.string.no_down_video)
                    } else {
                        showToast(webViewActivity, AppR.string.not_support_video)
                    }
                } else if (downVideo == "face_dummy") {
                    evalJs(
                        webViewActivity.currentPage,
                        StringBuilder(("(function(){var nam=null;var eles=document.querySelectorAll(\"button[id='sb_btn_dn1']\");if(eles&&(eles.length>0)){for(var i=0;i<eles.length;i++){var tp=eles[i].getBoundingClientRect().top;if((tp>6)&&(tp<14)){nam=eles[i].name;break;}}}android.onFaceDet(nam,")).append(action).append(");})();").toString(),
                        true
                    )
                } else if (downVideo == "insta_dummy") {
                    if (action == 0) {
                        webViewActivity.openMediaUrl(downVideo, null)
                    } else {
                        webViewActivity.playVideoUrl(downVideo, false, action)
                    }
                } else if (downVideo == "twit_dummy") {
                    if (action == 0) {
                        webViewActivity.openMediaUrl(downVideo, null)
                    } else {
                        webViewActivity.playVideoUrl(downVideo, false, action)
                    }
                } else if (downVideo == "vid_dummy") {
                    webViewActivity.pageVideo.showVideoListDialog(action)
                    webViewActivity.dialogsState.videoListDialog?.startScan(1)
                } else if (downVideo == "pub_dummy") {
                    webViewActivity.pageVideo.showVideoListDialog(action)
                    webViewActivity.dialogsState.videoListDialog?.startScan(2)
                } else if (downVideo == "pgf_dummy") {
                    webViewActivity.pageVideo.showVideoListDialog(action)
                    webViewActivity.dialogsState.videoListDialog?.startScan(3)
                } else if (downVideo == "vkv_dummy") {
                    webViewActivity.pageVideo.showVideoListDialog(action)
                    if (webViewActivity.dialogsState.videoListDialog != null) {
                        val listeners = webViewActivity.dialogsState.vkvListListenerList
                        if (listeners.isNullOrEmpty()) {
                            webViewActivity.dialogsState.videoListDialog?.startVkv(
                                webViewActivity.webCoord,
                                vkvListListener(webViewActivity)
                            )
                        } else {
                            val newDialog = webViewActivity.dialogsState.videoListDialog
                            val vkvListListenerList = webViewActivity.dialogsState.vkvListListenerList
                            if (newDialog != null) {
                                newDialog.scanState = 5
                                newDialog.foundItems = vkvListListenerList
                                newDialog.foundState = 0
                            }
                        }
                    }
                } else {
                    val downList = webViewActivity.currentPage?.media?.downList
                    if (downList != null && downList.size > 1) {
                        webViewActivity.pageVideo.showVideoListDialog(action)
                    } else if (action == 0) {
                        webViewActivity.openMediaUrl(downVideo, null)
                    } else {
                        webViewActivity.playVideoUrl(downVideo, false, action)
                    }
                }
            }
        }
    }
}

internal fun downBusyListener(webViewActivity: WebViewActivity): DownBusyListener {
    return object : DownBusyListener {
        override fun hasFocus(): Boolean {
            return webViewActivity.hasWindowFocusNow
        }

        override fun isWaiting(): Boolean {
            if (webViewActivity.focusPending || webViewActivity.isBusy() || webViewActivity.dialogsState.menuJustClosed || webViewActivity.dialogsState.quickMenuJustClosed) {
                return true
            }
            val dialogSetMsg = webViewActivity.dialogsState.clearRecentDialog
            if (dialogSetMsg != null && dialogSetMsg.isOpen()) {
                return true
            }
            val dialogDeleteItem = webViewActivity.dialogsState.quickDeleteDialog
            if (dialogDeleteItem != null && dialogDeleteItem.isOpen()) {
                return true
            }
            val dialogQuickEdit = webViewActivity.dialogsState.quickEditDialog
            if (dialogQuickEdit != null && dialogQuickEdit.isOpen()) {
                return true
            }
            val deleteItemDialog = webViewActivity.dialogsState.deleteItemDialog
            if (deleteItemDialog != null && deleteItemDialog.isOpen()) {
                return true
            }
            val tabGroupDeleteDialog = webViewActivity.dialogsState.tabGroupDeleteDialog
            if (tabGroupDeleteDialog != null && tabGroupDeleteDialog.isOpen()) {
                return true
            }
            val dialogTabEdit = webViewActivity.dialogsState.tabEditDialog
            if (dialogTabEdit != null && dialogTabEdit.isOpen()) {
                return true
            }
            val dialogSetRate = webViewActivity.dialogsState.setRateDialog
            if (dialogSetRate != null && dialogSetRate.isOpen()) {
                return true
            }
            val dialogTabMenu = webViewActivity.dialogsState.tabMenuDialog
            if (dialogTabMenu != null && dialogTabMenu.isOpen()) {
                return true
            }
            val dialogNewsLocale = webViewActivity.dialogsState.newsLocaleDialog
            if (dialogNewsLocale != null && dialogNewsLocale.isOpen()) {
                return true
            }
            val dialogNewsSearch = webViewActivity.dialogsState.newsSearchDialog
            if (dialogNewsSearch != null && dialogNewsSearch.isOpen()) {
                return true
            }
            val dialogConfirm = webViewActivity.dialogsState.pathsResetDialog
            if (dialogConfirm != null && dialogConfirm.isOpen()) {
                return true
            }
            val dialogWebBookEdit = webViewActivity.dialogsState.bookEditDialog
            if (dialogWebBookEdit != null && dialogWebBookEdit.isOpen()) {
                return true
            }
            val dialogWebBookList = webViewActivity.dialogsState.bookmarksDialog
            if (dialogWebBookList != null && dialogWebBookList.isFullOpen()) {
                return true
            }
            val dialogListBook = webViewActivity.dialogsState.historyDialog
            if (dialogListBook != null && dialogListBook.isFullOpen()) {
                return true
            }
            val dialogEditShort = webViewActivity.dialogsState.editShortDialog
            if (dialogEditShort != null && dialogEditShort.isOpen()) {
                return true
            }
            val dialogUrlLink = webViewActivity.dialogsState.urlLinkDialog
            if (dialogUrlLink != null && dialogUrlLink.isOpen()) {
                return true
            }
            val downGuideDialog = webViewActivity.dialogsState.downGuideDialog
            if (downGuideDialog != null && downGuideDialog.isOpen()) {
                return true
            }
            val dialogDownUrl = webViewActivity.dialogsState.downUrlDialog
            if (dialogDownUrl != null && dialogDownUrl.isOpen()) {
                return true
            }
            val dialogSetDown = webViewActivity.dialogsState.setDownDialog
            if (dialogSetDown != null && dialogSetDown.isOpen()) {
                return true
            }
            val dialogDownBlob = webViewActivity.dialogsState.downBlobDialog
            if (dialogDownBlob != null && dialogDownBlob.isOpen()) {
                return true
            }
            val dialogCapture = webViewActivity.dialogsState.captureDialog
            if (dialogCapture != null && dialogCapture.isFullOpen()) {
                return true
            }
            val dialogDownPage = webViewActivity.dialogsState.downPageDialog
            if (dialogDownPage != null && dialogDownPage.isOpen()) {
                return true
            }
            val dialogPrintPage = webViewActivity.dialogsState.printPageDialog
            if (dialogPrintPage != null && dialogPrintPage.isOpen()) {
                return true
            }
            val dialogSetTrans = webViewActivity.dialogsState.setTransDialog
            if (dialogSetTrans != null && dialogSetTrans.isOpen()) {
                return true
            }
            val dialogTransLang = webViewActivity.dialogsState.transLangDialog
            if (dialogTransLang != null && dialogTransLang.isOpen()) {
                return true
            }
            val dialogTransMsg = webViewActivity.dialogsState.transMsgDialog
            if (dialogTransMsg != null && dialogTransMsg.isOpen()) {
                return true
            }
            val dialogViewTrans = webViewActivity.dialogsState.viewTransDialog
            if (dialogViewTrans != null && dialogViewTrans.isOpen()) {
                return true
            }
            val dialogSetUrl = webViewActivity.tabsState.setUrlDialog
            if (dialogSetUrl != null && dialogSetUrl.isOpen()) {
                return true
            }
            val dialogOpenType = webViewActivity.dialogsState.openTypeDialog
            if (dialogOpenType != null && dialogOpenType.isOpen()) {
                return true
            }
            val dialogPopupMenu = webViewActivity.dialogsState.popupMenuDialog
            if (dialogPopupMenu != null && dialogPopupMenu.isOpen()) {
                return true
            }
            val dialogWebView = webViewActivity.dialogsState.webViewDialog
            if (dialogWebView != null && dialogWebView.isOpen()) {
                return true
            }
            val dialogAllowPopup = webViewActivity.dialogsState.allowPopupDialog
            if (dialogAllowPopup != null && dialogAllowPopup.isOpen()) {
                return true
            }
            val dialogBlockLink = webViewActivity.dialogsState.blockLinkDialog
            if (dialogBlockLink != null && dialogBlockLink.isOpen()) {
                return true
            }
            val dialogBlockImage = webViewActivity.dialogsState.blockImageDialog
            if (dialogBlockImage != null && dialogBlockImage.isOpen()) {
                return true
            }
            val dialogGuideArea = webViewActivity.dialogsState.areaPickGuideDialog
            if (dialogGuideArea != null && dialogGuideArea.isOpen()) {
                return true
            }
            val resizeGuide = webViewActivity.dialogsState.areaResizeGuideDialog
            if (resizeGuide != null && resizeGuide.isOpen()) {
                return true
            }
            val dialogEditArea = webViewActivity.dialogsState.editAreaDialog
            if (dialogEditArea != null && dialogEditArea.isOpen()) {
                return true
            }
            val jsMessageDialog = webViewActivity.dialogsState.jsMessageDialog
            if (jsMessageDialog != null && jsMessageDialog.isOpen()) {
                return true
            }
            val dialogPrompt = webViewActivity.dialogsState.promptDialog
            if (dialogPrompt != null && dialogPrompt.isOpen()) {
                return true
            }
            val dialogEditAuth = webViewActivity.dialogsState.editAuthDialog
            if (dialogEditAuth != null && dialogEditAuth.isOpen()) {
                return true
            }
            val dialogPermission = webViewActivity.dialogsState.permissionDialog
            if (dialogPermission != null && dialogPermission.isOpen()) {
                return true
            }
            val dialogPassInfo = webViewActivity.dialogsState.passInfoDialog
            if (dialogPassInfo != null && dialogPassInfo.isOpen()) {
                return true
            }
            val dialogWebSelect = webViewActivity.dialogsState.webSelectDialog
            if (dialogWebSelect != null && dialogWebSelect.isOpen()) {
                return true
            }
            val dialogMenuMain = webViewActivity.dialogsState.menuMainDialog
            if (dialogMenuMain != null && dialogMenuMain.isOpen()) {
                return true
            }
            val overview = webViewActivity.tabsState.composeOverview
            if (overview != null && overview.isFullOpen()) {
                return true
            }
            val dialogLoadImg = webViewActivity.dialogsState.loadImgDialog
            if (dialogLoadImg != null && dialogLoadImg.isOpen()) {
                return true
            }
            val dialogLoadEmg = webViewActivity.dialogsState.loadEmgDialog
            if (dialogLoadEmg != null && dialogLoadEmg.isOpen()) {
                return true
            }
            val dialogLoadHmg = webViewActivity.dialogsState.loadHmgDialog
            if (dialogLoadHmg != null && dialogLoadHmg.isOpen()) {
                return true
            }
            val webGridDialog = webViewActivity.dialogsState.gridDialog
            if (webGridDialog != null && webGridDialog.isFullOpen()) {
                return true
            }
            val siteDlg = webViewActivity.dialogsState.siteDialog
            if (siteDlg != null && siteDlg.isFullOpen()) {
                return true
            }
            val dialogVideoList = webViewActivity.dialogsState.videoListDialog
            if (dialogVideoList != null && dialogVideoList.isOpen()) {
                return true
            }
            val dialogDownFont = webViewActivity.dialogsState.downFontDialog
            if (dialogDownFont != null && dialogDownFont.isOpen()) {
                return true
            }
            val dialogPreview = webViewActivity.dialogsState.previewDialog
            if (dialogPreview != null && dialogPreview.isFullOpen()) {
                return true
            }
            val dialogPreImage = webViewActivity.dialogsState.preImageDialog
            if (dialogPreImage != null && dialogPreImage.isOpen()) {
                return true
            }
            val dialogSeekBright = webViewActivity.dialogsState.seekBrightDialog
            if (dialogSeekBright != null && dialogSeekBright.isOpen()) {
                return true
            }
            val dialogSeekWebText = webViewActivity.dialogsState.seekWebTextDialog
            if (dialogSeekWebText != null && dialogSeekWebText.isOpen()) {
                return true
            }
            val dialogSetFull = webViewActivity.dialogsState.setFullDialog
            if (dialogSetFull != null && dialogSetFull.isOpen()) {
                return true
            }
            val dialogSetDark = webViewActivity.dialogsState.setDarkDialog
            if (dialogSetDark != null && dialogSetDark.isOpen()) {
                return true
            }
            val darkConfirmDialog = webViewActivity.dialogsState.darkConfirmDialog
            if (darkConfirmDialog != null && darkConfirmDialog.isOpen()) {
                return true
            }
            val dialogSetUseTts = webViewActivity.dialogsState.setUseTtsDialog
            if (dialogSetUseTts != null && dialogSetUseTts.isOpen()) {
                return true
            }
            val dialogSetAdblock = webViewActivity.dialogsState.setAdblockDialog
            if (dialogSetAdblock != null && dialogSetAdblock.isOpen()) {
                return true
            }
            val dialogSetJava = webViewActivity.dialogsState.setJavaDialog
            if (dialogSetJava != null && dialogSetJava.isOpen()) {
                return true
            }
            val dialogSetTmem = webViewActivity.dialogsState.setTmemDialog
            if (dialogSetTmem != null && dialogSetTmem.isOpen()) {
                return true
            }
            val dialogViewSrc = webViewActivity.dialogsState.viewSrcDialog
            if (dialogViewSrc != null && dialogViewSrc.isFullOpen()) {
                return true
            }
            val dialogSetPrivacy = webViewActivity.dialogsState.setPrivacyDialog
            if (dialogSetPrivacy != null && dialogSetPrivacy.isOpen()) {
                return true
            }
            val dialogSetCookie = webViewActivity.dialogsState.setCookieDialog
            if (dialogSetCookie != null && dialogSetCookie.isOpen()) {
                return true
            }
            val dialogSetScrFil = webViewActivity.dialogsState.setScrFilDialog
            if (dialogSetScrFil != null && dialogSetScrFil.isOpen()) {
                return true
            }
            val dialogWebCerti = webViewActivity.dialogsState.certDialog
            if (dialogWebCerti != null && dialogWebCerti.isOpen()) {
                return true
            }
            val restartGuideDialog = webViewActivity.dialogsState.restartGuideDialog
            if (restartGuideDialog != null && restartGuideDialog.isOpen()) {
                return true
            }
            val restartNoticeDialog = webViewActivity.dialogsState.restartNoticeDialog
            if (restartNoticeDialog != null && restartNoticeDialog.isOpen()) {
                return true
            }
            val scriptInstallDialog = webViewActivity.dialogsState.scriptInstallDialog
            if (scriptInstallDialog != null && scriptInstallDialog.isOpen()) {
                return true
            }
            val dialogUpdateScript = webViewActivity.dialogsState.updateScriptDialog
            if (dialogUpdateScript != null && dialogUpdateScript.isOpen()) {
                return true
            }
            val webVideoFrame = webViewActivity.videoFrame
            return webVideoFrame != null && webVideoFrame.consumesBack()
        }
    }
}

internal fun pathsResetDialogButtons(webViewActivity: WebViewActivity): DialogConfBtnListener {
    return object : DialogConfBtnListener {
        override fun onConfirm(confirmed: Boolean) {
            val dialogConfirm = webViewActivity.dialogsState.pathsResetDialog ?: return
            dialogConfirm.dismiss()
            webViewActivity.dialogsState.pathsResetDialog = null
        }

        override fun onButton() {
        }

        override fun onCancel() {
            webViewActivity.dialogsState.pathsResetDialog?.let { dialogConfirm ->
                dialogConfirm.dismiss()
                webViewActivity.dialogsState.pathsResetDialog = null
            }
            if (webViewActivity.currentPage == null) {
                return
            }
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.DownSettingsActivity::class.java)
            intent.putExtra("EXTRA_NOTI", true)
            intent.putExtra("EXTRA_INDEX", 2)
            webViewActivity.startActivity(intent)
        }
    }
}

internal fun pathsResetDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.pathsResetDialog?.let { dialogConfirm ->
            dialogConfirm.dismiss()
            webViewActivity.dialogsState.pathsResetDialog = null
        }
    }
}
