package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.View
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.FileNames.feedbackText
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.web.WebSnsLoad
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.LoadPreviewTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.UpdateSizeStep
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DismissLinkDialogDismiss

internal fun DialogDownUrl.coverClick(): Runnable {
    return Runnable {
        if (!coverShown) return@Runnable
        val coverView = loadCover
        if (coverView.visibility != View.VISIBLE) return@Runnable
        statusText?.visibility = View.VISIBLE
    }
}

internal fun DialogDownUrl.errorReportClick(): View.OnClickListener {
    return View.OnClickListener { view ->
        if (hostActivity != null) {
            val sb = StringBuilder()
            val errorType = this.errorType
            if (errorType == 0) {
                sb.append("X download error")
            } else if (errorType == 1) {
                sb.append("Instagram download error")
            } else {
                sb.append("Facebook download error")
            }
            sb.append("\n\nError code : 1\n\n")
            sb.append(feedbackText(appCtx, referer))
            try {
                val intent = Intent(Intent.ACTION_SENDTO)
                intent.data = Uri.parse("mailto:")
                intent.putExtra(
                    Intent.EXTRA_EMAIL,
                    arrayOf<String?>("app@opum.ch")
                )
                intent.putExtra(
                    Intent.EXTRA_SUBJECT,
                    appCtx?.getString(AppR.string.download)
                )
                intent.putExtra(Intent.EXTRA_TEXT, sb.toString())
                hostActivity?.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                showToast(appCtx, AppR.string.apps_none)
            } catch (_: Exception) {
                showToast(appCtx, AppR.string.apps_none)
            }
        }
    }
}

internal fun DialogDownUrl.dismissLinkDialog() {
    val dialogDownLink = linkDialog ?: return
    dialogDownLink.dismiss()
    linkDialog = null
}

internal fun DialogDownUrl.startSnsLoad(position: Int, snsType: Int, downUrl: String?) {
    if (snsLoad != null || webCoord == null) return
    val line = lineFrame
    lineNode.visibility = View.GONE
    formNode.visibility = View.GONE
    setProgress(30)
    setWaiting(true)
    statusText?.visibility = View.VISIBLE
    snsLoad = WebSnsLoad(
        hostActivity,
        webCoord,
        sourcePage,
        downUrl,
        position,
        snsType,
        snsState,
        setWaitingStep()
    )
}

internal fun DialogDownUrl.cancelSnsLoad() {
    val webSnsLoad = snsLoad ?: return
    webSnsLoad.snsTask?.let { webSnsTask ->
        webSnsTask.cancel()
        webSnsTask.taskListener = null
        webSnsLoad.snsTask = null
    }
    webSnsLoad.twitLoad?.let { webSnsTwit ->
        webSnsTwit.release()
        webSnsLoad.twitLoad = null
    }
    webSnsLoad.instaLoad?.let { webSnsInsta ->
        webSnsInsta.release()
        webSnsLoad.instaLoad = null
    }
    webSnsLoad.webSafe?.let { webSafe ->
        if (webSnsLoad.pageLoading) {
            webSnsLoad.pageLoading = false
            webSafe.stopLoading()
        }
        destroyWebViewNow(webSnsLoad.webSafe)
        webSnsLoad.webSafe = null
    }
    webSnsLoad.hostActivity = null
    webSnsLoad.appContext = null
    webSnsLoad.loadListener = null
    webSnsLoad.parentView = null
    webSnsLoad.mediaUrl = null
    webSnsLoad.pageUrl = null
    webSnsLoad.jsPart1 = null
    webSnsLoad.jsPart2 = null
    webSnsLoad.webNest = null
    if (PdfSettings.debugMode.value) {
        WebView.setWebContentsDebuggingEnabled(true)
    }
    snsLoad = null
}

internal fun DialogDownUrl.showLoadError() {
    if (!nodesBuilt) return
    val coverView = loadCover
    coverView.visibility = View.GONE
    setWaiting(false)
    statusText?.visibility = View.VISIBLE
    formNode.visibility = View.VISIBLE
    val faces = faceItems
    if (faces.isNullOrEmpty()) {
        this.msgText?.visibility = View.GONE
        mainButton.setText(AppR.string.retry)
        return
    }
    val msgText = this.msgText
    if (msgActive) {
        fastButton.visibility = View.VISIBLE
        this.msgText?.setText(AppR.string.retry)
    }
    mainButton.setText(AppR.string.list)
}

internal fun DialogDownUrl.showSnsWaiting() {
    if (!statusActive || snsLoad == null) {
        return
    }
    setWaiting(true)
    statusText?.visibility = View.VISIBLE
    formNode.visibility = View.GONE
    msgText?.visibility = View.VISIBLE
    setProgress(30)
    val webSnsLoad = snsLoad ?: return
    val webSafe = webSnsLoad.webSafe
    val pageUrl = webSnsLoad.pageUrl
    if (webSafe != null && pageUrl != null) {
        webSnsLoad.loading = true
        webSnsLoad.retryPosted = false
        webSnsLoad.retryCount = 0
        webSafe.loadUrl(pageUrl)
    }
}

internal fun DialogDownUrl.openExternal() {
    if (appCode != 0) {
        if (urlListener != null) {
            urlListener?.openInApp(appCode, firstUrlIn(downUrl))
            return
        }
        return
    }
    if (AlbumSettings.dappPkg.value.isNullOrEmpty() || AlbumSettings.dappCls.value.isNullOrEmpty()) {
        updateList(false)
    } else {
        if (urlListener == null) {
            return
        }
        urlListener?.share(firstUrlIn(downUrl), nameField.str(), contentType)
    }
}

internal fun DialogDownUrl.loadPreview() {
    previewImage?.setVisibility(View.INVISIBLE)
    tick++
    var referer: String? = null
    if (URLUtil.isNetworkUrl(posterSrc)) {
        val refererNow = this.referer
        if (previewFailed) {
            val isApi = MainConst.isApi28
        } else {
            referer = refererNow
        }
        previewGlideUrl = UrlHeaders.glideUrlFor(appCtx, posterSrc, referer)
    } else {
        previewGlideUrl = null
    }
    runInBackground(LoadPreviewTask())
}

internal fun DialogDownUrl.openLinkDialog(downUrl: String?) {
    val fileSize: Long
    if (hostActivity != null && sizeDialog == null && linkDialog == null) {
        dismissLinkDialog()
        val downListItem = pickedItem
        if (downListItem != null) {
            fileSize = downListItem.fileSize
        } else {
            val m3u8Item = pickedM3u8
            if (m3u8Item != null) {
                fileSize = m3u8Item.fileSize
            } else {
                val faceItem = pickedFace
                fileSize = if (faceItem != null) faceItem.fileSize else this.fileSize
            }
        }
        val dialogDownLink =
            DialogDownLink(hostActivity, downUrl, referer, fileSize, UpdateSizeStep())
        linkDialog = dialogDownLink
        dialogDownLink.setOnDismissListener(DismissLinkDialogDismiss())
    }
}

/** Moves the loaded picture into the header (it is shown instead of the icon and name). */
internal fun DialogDownUrl.applyPreviewSize(drawable: Drawable?) {
    val lineFrame = this.lineFrame
    if (drawable == null || previewImage == null || thumbImage != null || !nodesBuilt) {
        return
    }
    try {
        val intrinsicWidth = drawable.intrinsicWidth
        val intrinsicHeight = drawable.intrinsicHeight
        var width = if (intrinsicWidth <= 0 || intrinsicHeight <= 0) 0 else (lineFrame.getWidth() - (MainApp.dp16 shl 1))
        if (intrinsicWidth <= 0 || intrinsicHeight <= 0 || width <= 0) {
            return
        }
        val aspect = intrinsicWidth.toFloat() / intrinsicHeight
        val previewHeight = dpToPx(appCtx, 140.0f).toInt()
        val previewWidth = Math.round(previewHeight * aspect)
        if (previewWidth <= width) {
            width = previewWidth
        }
        val preview = previewImage
        previewImage = null
        detachFromParent(preview)
        thumbImage = preview
        this.lineFrame.addView(preview, FrameLayout.LayoutParams(width, previewHeight))
    } catch (e: Exception) {
        AppLog.skipped("DialogDownUrl.applyPreviewSize", e)
    }
}
