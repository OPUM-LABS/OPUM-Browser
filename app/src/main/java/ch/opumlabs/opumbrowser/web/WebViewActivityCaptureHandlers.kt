package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.shortHostOf
import ch.opumlabs.opumbrowser.main.ImageUtil.cachedIcon
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.main.StreamUtil.copyFileOrUri
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.AppIntents.openWithChooser
import ch.opumlabs.opumbrowser.main.AppIntents.quickViewPdf
import ch.opumlabs.opumbrowser.main.ImageUtil.saveBitmapPng
import ch.opumlabs.opumbrowser.main.MainUri.createIn
import ch.opumlabs.opumbrowser.main.MainUri.storageVolume
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.addFile
import ch.opumlabs.opumbrowser.main.WebData.freeMemory
import ch.opumlabs.opumbrowser.main.MainUri.createUri
import ch.opumlabs.opumbrowser.main.MainUri.moveUri
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.iconOf
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.content.Intent
import ch.opumlabs.opumbrowser.db.DbUtil
import android.view.ViewParent
import android.content.DialogInterface
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.dialog.DialogDownBlob
import ch.opumlabs.opumbrowser.dialog.DialogCapture
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import android.content.ContentValues
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import android.content.ActivityNotFoundException
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownUrlListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownBlob.DialogBlobListener
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.dialog.DialogPrintPage.PathChangeListener
import android.print.PrintManager
import android.print.PrintAttributes
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.URLUtil
import java.io.ByteArrayOutputStream
import java.io.File
import java.lang.Exception
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.WebData

internal fun openImagePreviewTask(wa: WebViewActivity): Runnable {
    return Runnable {
        val webViewActivity = wa
        val previewImageUrl = webViewActivity.captureState.previewImageUrl
        var previewReferer = webViewActivity.captureState.previewReferer
        val previewFromLink = webViewActivity.captureState.imagePreviewFromLink
        webViewActivity.captureState.previewImageUrl = null
        webViewActivity.captureState.previewReferer = null
        if (previewReferer.isNullOrEmpty()) {
            previewReferer = webViewActivity.pageState.pageUrl
        }
        try {
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.viewer.ImagePreviewActivity::class.java)
            intent.putExtra("EXTRA_PATH", previewImageUrl)
            intent.putExtra("EXTRA_REFERER", previewReferer)
            intent.putExtra("EXTRA_POPUP", previewFromLink)
            webViewActivity.startActivity(intent)
        } catch (_: Exception) {
            showToast(webViewActivity, AppR.string.not_supported)
        }
    }
}

internal fun showDownBlobDialog(wa: WebViewActivity): DownUrlListener {
    return object : DownUrlListener {
        override fun currentWeb(): WebNestView? {
            return wa.currentPage
        }

        override fun openApp(url: String?, name: String?) {
            val webViewActivity = wa
            webViewActivity.closeDownUrlDialog()
            webViewActivity.openIntentUrl(url, name)
        }

        override fun openWith(url: String?, name: String?, dirName: String?) {
            val webViewActivity = wa
            webViewActivity.closeDownUrlDialog()
            webViewActivity.requestSetDownDialog(url, name, dirName)
        }

        override fun onDownload(
            url: String?,
            uriItem: UriItem?,
            type: Int,
            isAudio: Boolean,
            name: String?,
            dirName: String?
        ) {
            var isAudio = isAudio
            var dirName = dirName
            val webViewActivity = wa
            val phpDownload = webViewActivity.captureState.downDialogIsPhp
            webViewActivity.captureState.downDialogIsPhp = false
            if (uriItem == null) {
                webViewActivity.closeDownUrlDialog()
                return
            }
            if (type == 1) {
                if (phpDownload) {
                    webViewActivity.loadImageForOpen(url, uriItem.uriString, true)
                    return
                } else if (!URLUtil.isNetworkUrl(url)) {
                    webViewActivity.loadImageForOpen(url, uriItem.uriString, false)
                    return
                }
            } else if (type == 3) {
                webViewActivity.closeDownUrlDialog()
                if (webViewActivity.isClosing || webViewActivity.dialogsState.downBlobDialog != null) {
                    return
                }
                webViewActivity.closeDownBlobDialog()
                val downItem = DownItem()
                downItem.url = url
                downItem.referer = webViewActivity.pageState.pageUrl
                downItem.uriItem = uriItem
                downItem.path = uriItem.uriString
                if (webViewActivity.videoFrame != null) {
                    webViewActivity.videoState.videoDialogOpen = true
                    AppState.setOverlayDark(true)
                }
                val dialogDownBlob = DialogDownBlob(
                    webViewActivity,
                    webViewActivity.currentPage,
                    downItem,
                    BrowserBlobListener(webViewActivity)
                )
                webViewActivity.dialogsState.downBlobDialog = dialogDownBlob
                dialogDownBlob.setOnDismissListener(DownBlobDialogDismissed(webViewActivity))
                if (webViewActivity.videoFrame != null) {
                    webViewActivity.dialogsState.downBlobDialog?.noDim = true
                    return
                }
                return
            }
            webViewActivity.closeDownUrlDialog()
            val mainApp = MainApp.from(webViewActivity.applicationContext)
            if (mainApp == null) {
                showToast(webViewActivity, AppR.string.down_fail)
                return
            }
            if (isGoogleUserContent(url)) {
                dirName = url
            } else if (sameObject(url, dirName)) {
                dirName = webViewActivity.pageState.blobPageUrl
            }
            if (type == 1) {
                isAudio = false
            }
            mainApp.startDownload(url, dirName, uriItem, isAudio)
            val currentPage = webViewActivity.currentPage ?: return
            if (type == 1) {
                currentPage.addDownloadedVideo(url, false)
                return
            }
            if (!webViewActivity.dialogsState.downloadPageUrl.isNullOrEmpty()) {
                webViewActivity.currentPage?.addDownloadedVideo(webViewActivity.dialogsState.downloadPageUrl, true)
            }
            if (name.isNullOrEmpty()) {
                return
            }
            webViewActivity.currentPage?.addDownloadedVideo(name, true)
        }

        override fun openInApp(appCode: Int, url: String?) {
            val webViewActivity = wa
            if (webViewActivity.currentPage == null || url.isNullOrEmpty()) {
                return
            }
            webViewActivity.closeDownUrlDialog()
            if (webViewActivity.captureState.downBlobBusy) {
                return
            }
            val downBlobTask = OpenMediaTask(webViewActivity, showDownBlobDialogValue = appCode, showDownBlobDialogText = url)
            webViewActivity.captureState.downBlobJob = webViewActivity.startJob {
                webViewActivity.nextTurn()
                downBlobTask.run()
            }
        }

        override fun preview(url: String?, name: String?, dirName: String?, isImage: Boolean) {
            val webViewActivity = wa
            if (isImage) {
                val opened = quickViewPdf(webViewActivity, url)
                if (opened) {
                    webViewActivity.closeDownUrlDialog()
                    return
                }
                return
            }
            if (dirName.isNullOrEmpty() || !dirName.startsWith("text")) {
                webViewActivity.showPreviewDialog(url, dirName, false)
            } else {
                webViewActivity.openTextViewer(url, name)
            }
        }

        override fun share(url: String?, name: String?, dirName: String?) {
            val webViewActivity = wa
            webViewActivity.closeDownUrlDialog()
            AppIntents.openWithChooser(
                webViewActivity,
                AlbumSettings.dappPkg.value,
                AlbumSettings.dappCls.value,
                url,
                webViewActivity.pageState.pageUrl,
                name,
                dirName
            )
        }
    }
}

internal fun openLoadedImage(wa: WebViewActivity): Runnable {
    fun openSavedImage() {
        val webViewActivity = wa
        val openImageSaved = webViewActivity.captureState.openImageSaved
        val openLoadedImageText = webViewActivity.captureState.openLoadedImageText
        val openImageDownId = webViewActivity.captureState.openImageDownId
        webViewActivity.captureState.openLoadedImageText = null
        webViewActivity.closeDownUrlDialog()
        if (!openImageSaved) {
            webViewActivity.requestOpenTypeDialog(0L, 4, null, null, 1)
        } else if (ZoneSettings.notiDown.value) {
            webViewActivity.requestOpenTypeDialog(openImageDownId, 3, openLoadedImageText, "image/*", 0)
        } else {
            showToast(webViewActivity, AppR.string.down_complete)
        }
    }
    return Runnable {
        val saved: Boolean
        val webViewActivity = wa
        val openImagePath = webViewActivity.captureState.openImagePath
        val file = webViewActivity.captureState.openImageFile
        val bitmap = webViewActivity.captureState.openImageBitmap
        webViewActivity.captureState.openImagePath = null
        webViewActivity.captureState.openImageFile = null
        webViewActivity.captureState.openImageBitmap = null
        var downId: Long = 0
        if (isBitmapOk(bitmap)) {
            saved = saveBitmapPng(webViewActivity.appContext, bitmap, openImagePath)
        } else {
            saved = if (file == null || file.length() <= 0) false else copyFileOrUri(
                webViewActivity.appContext,
                file.path,
                openImagePath
            )
        }
        val uriItem: UriItem? = if (saved) createIn(webViewActivity.appContext, openImagePath, MainUri.storageVolume()) else null
        if (saved && uriItem != null) {
            downId = DbBookDown.addFile(webViewActivity.appContext, openImagePath, webViewActivity.pageState.pageUrl, uriItem)
        }
        webViewActivity.captureState.openImageSaved = saved
        webViewActivity.captureState.openLoadedImageText = openImagePath
        webViewActivity.captureState.openImageDownId = downId
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { openSavedImage() }
    }
}

class BrowserBlobListener(val wa: WebViewActivity) : DialogBlobListener {
    override fun onSaved(id: Long, path: String?, mimeType: String?) {
        val notiDown = ZoneSettings.notiDown.value
        val webViewActivity = wa
        if (!notiDown) {
            showToast(webViewActivity, AppR.string.down_complete)
        } else {
            webViewActivity.requestOpenTypeDialog(id, 3, path, mimeType, 0)
        }
    }
}

internal fun showCaptureDialog(wa: WebViewActivity, coverViewCheckBusy: Boolean = false): Runnable {
    fun showCapture() {
        var memoryHeight: Int = 0
        var maxHeight: Int = 0
        val webViewActivity = wa
        val coverViewCheckBusy = coverViewCheckBusy
        val captureFreeMemory = webViewActivity.captureState.captureFreeMemory
        if (webViewActivity.currentPage == null || webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
            return
        }
        webViewActivity.resumePausedPage()
        val dialogCapture = webViewActivity.dialogsState.captureDialog
        var bitmap: Bitmap? = null
        if (dialogCapture != null) {
            dialogCapture.dismiss()
            webViewActivity.dialogsState.captureDialog = null
        }
        if (!coverViewCheckBusy || webViewActivity.onStartPage) {
            webViewActivity.tabsState.currentFrame?.let { webNestFrame ->
                try {
                    val width = webNestFrame.width
                    var height = webNestFrame.height
                    if (width != 0 && height != 0) {
                        val memoryHeight = if (captureFreeMemory > 0) (captureFreeMemory / ((width.toLong()) shl 5)).toInt() else 0
                        if (captureFreeMemory > 0 && height > memoryHeight) {
                            height = memoryHeight
                        }
                        val float = -ScreenUtil.topBarHeight().toFloat()
                        val frameWidth = Math.round(width.toFloat())
                        val frameHeight = Math.round(height + float)
                        val parent: ViewParent? = if (frameWidth != 0 && frameHeight > 0) webNestFrame.parent else null
                        if (frameWidth != 0 && frameHeight > 0 && parent != null && (parent is ViewGroup)) {
                            webNestFrame.resetOffsets()
                            val viewGroup = parent
                            val bitmapCreateBitmap = Bitmap.createBitmap(
                                frameWidth,
                                frameHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            val canvas = Canvas(bitmapCreateBitmap)
                            canvas.drawColor(if (AppState.darkWeb) 0xFF000000.toInt() else -1)
                            if ((float).compareTo(0.0f) != 0) {
                                canvas.translate(0.0f, float)
                            }
                            viewGroup.draw(canvas)
                            bitmap = bitmapCreateBitmap
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityDialogsHandlers.showCapture", e)
                } catch (_: OutOfMemoryError) {
                }
            }
        } else {
            if (webViewActivity.pageState.coverView == null) {
                webViewActivity.removeCoverView()
                return
            }
            webViewActivity.currentPage?.let { currentPage ->
                try {
                    val width = currentPage.width
                    var height = currentPage.height
                    if (width != 0 && height != 0) {
                        val maxHeight = if (captureFreeMemory > 0) (captureFreeMemory / ((width.toLong()) shl 5)).toInt() else 0
                        if (captureFreeMemory > 0 && height > maxHeight) {
                            height = maxHeight
                        }
                        val halfWidth = Math.round(width * 0.5f)
                        val halfHeight = Math.round(height * 0.5f)
                        if (halfWidth != 0 && halfHeight != 0) {
                            currentPage.invalidate()
                            val bitmapCreateBitmap = Bitmap.createBitmap(
                                halfWidth,
                                halfHeight,
                                Bitmap.Config.ARGB_8888
                            )
                            val canvas = Canvas(bitmapCreateBitmap)
                            canvas.drawColor(if (AppState.darkWeb) 0xFF000000.toInt() else -1)
                            canvas.scale(0.5f, 0.5f)
                            currentPage.draw(canvas)
                            bitmap = bitmapCreateBitmap
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityDialogsHandlers.showCapture", e)
                } catch (_: OutOfMemoryError) {
                }
            }
            webViewActivity.removeCoverView()
        }
        if (!isBitmapOk(bitmap)) {
            showToast(webViewActivity, AppR.string.image_fail)
            return
        }
        webViewActivity.pausePage()
        val captureDialog = DialogCapture(
            webViewActivity,
            bitmap,
            coverViewCheckBusy,
            webViewActivity.pageTitleOf(webViewActivity.currentPage, webViewActivity.pageState.pageUrl)
        )
        webViewActivity.dialogsState.captureDialog = captureDialog
        captureDialog.setOnDismissListener(captureDialogDismissed(webViewActivity))
    }
    return Runnable {
        val webViewActivity = wa
        webViewActivity.captureState.captureFreeMemory = WebData.freeMemory(webViewActivity.appContext)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { showCapture() }
    }
}

internal fun captureDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.resumePausedPage()
        webViewActivity.dialogsState.captureDialog?.let { dialogCapture ->
            dialogCapture.dismiss()
            webViewActivity.dialogsState.captureDialog = null
        }
    }
}

class DownPageResult(val wa: WebViewActivity, val pageUrl: String? = null, val path: String? = null, val icon: android.graphics.Bitmap? = null) : ValueCallback<String> {

    private fun savedSnackbarListener(): SnackbarListener {
        return object : SnackbarListener {
            override fun onSecond() {
            }

            override fun onDismissed() {
            }

            override fun onFirst() {
            }

            override fun onDismiss() {
                wa.dialogsState.snackbar = null
            }
        }
    }

    internal inner class SaveResultStep : Runnable {

        private fun showSaveResultStep(): Runnable {
            fun failSnackbarListener(): SnackbarListener {
                return object : SnackbarListener {
                    override fun onSecond() {
                    }

                    override fun onDismissed() {
                    }

                    override fun onFirst() {
                    }

                    override fun onDismiss() {
                        wa.dialogsState.snackbar = null
                    }
                }
            }
            fun openSavedSnackbarListener(): SnackbarListener {
                return object : SnackbarListener {
                    override fun onSecond() {
                    }

                    override fun onDismissed() {
                    }

                    override fun onFirst() {
                        val saveResultStep = this@SaveResultStep
                        val webViewActivity = wa
                        val uriItem = webViewActivity.captureState.uriItem
                        webViewActivity.captureState.uriItem = null
                        if (uriItem == null) return
                        val context = webViewActivity.appContext ?: return
                        val intent = Intent(context, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
                        intent.putExtra("EXTRA_PATH", uriItem.uriString)
                        wa.launchExternalForResult(intent, RequestCode.DOWNLOAD_LIST)
                    }

                    override fun onDismiss() {
                        wa.dialogsState.snackbar = null
                    }
                }
            }
            return Runnable {
                val webViewActivity = wa
                if (webViewActivity.currentPage == null) {
                    return@Runnable
                }
                webViewActivity.pageButtons.updateUpButton(false)
                wa.closeAllSnackbars()
                wa.dialogsState.snackbar = MySnackbar(wa)
                val activity = wa
                activity.dialogsState.snackbar?.setAppBarView(activity.barsState.barScroll)
                val act = wa
                val uriItem = act.captureState.uriItem
                val snackbar = act.dialogsState.snackbar
                if (uriItem == null) {
                    snackbar?.showSingle(act.webCoord, AppR.string.save_fail, failSnackbarListener())
                } else {
                    snackbar?.showWithButton(act.webCoord, AppR.string.save_success, 2, openSavedSnackbarListener())
                }
            }
        }

        /**
         * Moves the archived page into the download folder, records it in DbBookPage (with the
         * site icon) and shows the result.
         */
        override fun run() {
            val activity = wa
            val pageUrl = this@DownPageResult.pageUrl
            val name = this@DownPageResult.path
            val icon = this@DownPageResult.icon
            val temp = activity.captureState.downPageResultText
            activity.captureState.downPageResultText = null
            if (temp.isNullOrEmpty()) {
                return
            }
            var saved: UriItem? = null
            val size = File(temp).length()
            if (size > 0) {
                val target = MainUri.createUri(activity.appContext, MainUri.storageVolume(), null, name)
                if (target == null) {
                    saved = null
                } else if (MainUri.moveUri(activity.appContext, temp, target.uriString, false, true)) {
                    target.size = size
                    recordPage(activity.appContext, target, pageUrl, icon)
                    saved = target
                }
            }
            activity.captureState.uriItem = saved
            if (activity.mainHandler != null) {
                activity.mainHandler?.post(showSaveResultStep())
            }
        }

        private fun recordPage(
            context: Context?,
            item: UriItem?,
            pageUrl: String?,
            icon: Bitmap?
        ) {
            var icon = icon
            if (item == null) {
                return
            }
            if (context == null || item.uriString.isNullOrEmpty()) {
                return
            }
            if (!isBitmapOk(icon) && !pageUrl.isNullOrEmpty()) {
                val host = UrlUtil.shortHostOf(pageUrl)
                icon = cachedIcon(host)
                if (!isBitmapOk(icon)) {
                    icon = DbBookIcon.iconOf(context, host)
                }
            }
            val values = ContentValues()
            values.put("_dir", item.dirPath)
            values.put("_dname", item.dirName)
            values.put("_path", item.uriString)
            values.put("_name", item.name)
            values.put("_time", System.currentTimeMillis())
            values.put("_size", item.size)
            values.put("_url", pageUrl)
            val where = "_secret=? AND _path=?"
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), item.uriString)
            var state = 0
            var hasIcon = false
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookPage.get(context).writableDatabase,
                    "DbBookPage_table",
                    arrayOf<String?>("_icon"),
                    where,
                    args,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    state = 1
                    try {
                        val blob =
                            if (isBitmapOk(icon)) cursor.getBlob(cursor.getColumnIndex("_icon")) else null
                        hasIcon = blob != null && blob.isNotEmpty()
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityDialogsHandlers.recordPage", e)
                    }
                } else {
                    state = 2
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityDialogsHandlers.recordPage", e)
            }
            cursor?.close()
            if (state == 0) {
                return
            }
            if (!hasIcon && isBitmapOk(icon)) {
                try {
                    val out = ByteArrayOutputStream()
                    icon.compress(Bitmap.CompressFormat.PNG, 100, out)
                    values.put("_icon", out.toByteArray())
                    out.close()
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityDialogsHandlers.recordPage", e)
                }
            }
            if (state == 1) {
                updateWhere(
                    DbBookPage.get(context).writableDatabase,
                    "DbBookPage_table",
                    values,
                    where,
                    args
                )
            } else {
                values.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
                insert(DbBookPage.get(context).writableDatabase, "DbBookPage_table", values)
            }
        }
    }

    override fun onReceiveValue(value: String?) {
        val result = value
        val resultEmpty = result.isNullOrEmpty()
        val webViewActivity = wa
        if (!resultEmpty) {
            webViewActivity.captureState.downPageResultText = result
            webViewActivity.runInBackground(SaveResultStep())
        } else {
            if (webViewActivity.webCoord == null) {
                return
            }
            webViewActivity.pageButtons.updateUpButton(false)
            webViewActivity.closeAllSnackbars()
            val snackbar = MySnackbar(webViewActivity)
            webViewActivity.dialogsState.snackbar = snackbar
            snackbar.setAppBarView(webViewActivity.barsState.barScroll)
            webViewActivity.dialogsState.snackbar?.showSingle(
                webViewActivity.webCoord,
                AppR.string.save_fail,
                savedSnackbarListener()
            )
        }
    }
}

internal fun printPagePathListener(webViewActivity: WebViewActivity): PathChangeListener {
    return object : PathChangeListener {
        override fun onPath(path: String?) {
            val pathEmpty = path.isNullOrEmpty()
            if (pathEmpty) {
                showToast(webViewActivity, AppR.string.input_name)
                return
            }
            webViewActivity.dialogsState.printPageDialog?.let { dialogPrintPage ->
                dialogPrintPage.dismiss()
                webViewActivity.dialogsState.printPageDialog = null
            }
            webViewActivity.printPage(webViewActivity.currentPage, path)
        }
    }
}

internal fun printPageDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.printPageDialog?.let { dialogPrintPage ->
            dialogPrintPage.dismiss()
            webViewActivity.dialogsState.printPageDialog = null
        }
    }
}

internal fun printPageTask(webViewActivity: WebViewActivity, title: String): Runnable {
    fun noPrintAppToast() {
        val webViewActivity = webViewActivity
        val appsNone = AppR.string.apps_none
        showToast(webViewActivity, appsNone)
    }
    fun printNotSupportedToast() {
        val webViewActivity = webViewActivity
        val notSupported = AppR.string.not_supported
        showToast(webViewActivity, notSupported)
    }
    return Runnable {
        val printDocumentAdapter = webViewActivity.captureState.printAdapter ?: return@Runnable
        webViewActivity.captureState.printAdapter = null
        try {
            webViewActivity.captureState.printJob =
                (webViewActivity.getSystemService(Context.PRINT_SERVICE) as PrintManager).print(
                    title,
                    printDocumentAdapter,
                    PrintAttributes.Builder().build()
                )
        } catch (_: ActivityNotFoundException) {
            webViewActivity.captureState.printJob = null
            webViewActivity.webCoord?.post { noPrintAppToast() }
        } catch (_: Exception) {
            webViewActivity.captureState.printJob = null
            webViewActivity.webCoord?.post { printNotSupportedToast() }
        }
    }
}
