package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.view.View
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.R as AppR
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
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
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg.LoadImgListener
import ch.opumlabs.opumbrowser.dialog.DialogPreview.PreviewListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogVideoList.VkvListListener
import ch.opumlabs.opumbrowser.dialog.DialogVideoMenu.VideoMenuListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.MainUtil.isAudioPlaying
import ch.opumlabs.opumbrowser.main.PageScripts.injectVideoObserver
import ch.opumlabs.opumbrowser.main.WebData.clearHistoryData
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.web.WebGridDialog.WebImgListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import ch.opumlabs.opumbrowser.web.WebViewActivity.SortFace
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import java.util.Collections

/* Videos and image galleries of a page: the video button's menu, site video scans, play speed, the video list, image loaders and previews. */

internal fun videoMenuListener(wa: WebViewActivity, isLong: Boolean = false): VideoMenuListener {
    return object : VideoMenuListener {
        override fun onClose() {
            val webViewActivity = wa
            webViewActivity.downloadsState.videoMenuClosing = false
            webViewActivity.closeVideoMenuDialog()
        }

        override fun onAction(action: Int) {
            val webViewActivity = wa
            webViewActivity.closeVideoMenuDialog()
            if (isLong) {
                webViewActivity.pageVideo.runVideoAction(action)
            } else {
                webViewActivity.runDownAction(action)
            }
        }
    }
}

internal fun vkvListListener(webViewActivity: WebViewActivity): VkvListListener {
    return object : VkvListListener {
        override fun onList(downListItems: ArrayList<ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem?>?) {
            webViewActivity.dialogsState.vkvListListenerList = downListItems
        }
    }
}

internal fun runVideoActionListener(webViewActivity: WebViewActivity): DialogApplyListener {
    fun retryVideoAction() {
        val runnable = webViewActivity.videoActionRetry
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.removeCallbacks(runnable)
        if (webViewActivity.gestureState.touchInProgress || webViewActivity.pageBars.isBarUpdatePending()) {
            webViewActivity.webCoord?.postDelayed(runnable, 800L)
        } else {
            webViewActivity.webCoord?.post(runnable)
        }
    }
    return object : DialogApplyListener {
        override fun onApply() {
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.postDelayed(Runnable { retryVideoAction() }, 500L)
        }
    }
}

internal fun retryVideoRateNow(webViewActivity: WebViewActivity) {
    val rateRetryPending = webViewActivity.videoState.rateRetryPending
    val runnable = webViewActivity.videoRateRetry
    if (!webViewActivity.pageVideo.checkVideoRate()) {
        webViewActivity.videoState.rateScriptUrl = null
        webViewActivity.webCoord?.let { webCoord ->
            webCoord.removeCallbacks(runnable)
            if (webViewActivity.gestureState.touchInProgress || webViewActivity.pageBars.isBarUpdatePending()) {
                webViewActivity.webCoord?.postDelayed(runnable, 800L)
            } else {
                webViewActivity.webCoord?.post(runnable)
            }
        }
    }
    if (rateRetryPending) {
        webViewActivity.resumeWebDestroy()
    }
}

internal fun videoRateInject(webViewActivity: WebViewActivity): Runnable = Runnable {
    if (webViewActivity.videoState.videoRateInjectBusy) {
        return@Runnable
    }
    // one injection per turn
    webViewActivity.videoState.videoRateInjectJob = webViewActivity.startJob { webViewActivity.nextTurn() }
    webViewActivity.pageVideo.injectVideoRateScript(true, (ZtwoSettings.youSpeedRate.value).compareTo(1.0f) != 0)
}

internal fun videoRateInjectForce(webViewActivity: WebViewActivity): Runnable = Runnable {
    if (webViewActivity.videoState.videoRateInjectBusy) {
        return@Runnable
    }
    // one injection per turn
    webViewActivity.videoState.videoRateInjectJob = webViewActivity.startJob { webViewActivity.nextTurn() }
    webViewActivity.pageVideo.injectVideoRateScript(false, true)
}

internal fun facebookVideoScan(webViewActivity: WebViewActivity) {
    webViewActivity.pageVideo.findPageVideos("face_dummy", null, null, null)
}

internal fun instagramVideoScan(webViewActivity: WebViewActivity) {
    webViewActivity.pageVideo.findPageVideos("insta_dummy", null, null, null)
}

internal fun twitterVideoScan(webViewActivity: WebViewActivity) {
    webViewActivity.pageVideo.findPageVideos("twit_dummy", null, null, null)
}

internal fun vkVideoScan(webViewActivity: WebViewActivity) {
    webViewActivity.pageVideo.findPageVideos("vkv_dummy", null, null, null)
}

internal fun loadImgDialogListener(webViewActivity: WebViewActivity): LoadImgListener {
    return object : LoadImgListener {
        override fun openNewUrl(url: String?) {
            webViewActivity.removeLoadView()
            webViewActivity.closeLoadImgDialog()
            webViewActivity.addTabInGroup(null, url, true, null)
        }

        override fun onImages(images: ArrayList<String?>?, title: String?): Boolean {
            return false
        }

        override fun onClose(isDone: Boolean) {
            webViewActivity.removeLoadView()
            webViewActivity.closeLoadImgDialog()
            webViewActivity.miscState.dataCachesDirty = true
        }
    }
}

internal fun loadImgDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.loadDialogKind = 0
        webViewActivity.removeLoadView()
        webViewActivity.closeLoadImgDialog()
    }
}

internal fun loadEmgListener(webViewActivity: WebViewActivity): LoadImgListener {
    return object : LoadImgListener {
        override fun openNewUrl(url: String?) {
            webViewActivity.miscState.emgLoad?.let { webEmgLoad ->
                webEmgLoad.release()
                webViewActivity.miscState.emgLoad = null
            }
            webViewActivity.closeLoadEmgDialog()
            webViewActivity.addTabInGroup(null, url, true, null)
        }

        override fun onImages(images: ArrayList<String?>?, title: String?): Boolean {
            return false
        }

        override fun onClose(isDone: Boolean) {
            webViewActivity.miscState.emgLoad?.let { webEmgLoad ->
                webEmgLoad.release()
                webViewActivity.miscState.emgLoad = null
            }
            webViewActivity.closeLoadEmgDialog()
            webViewActivity.miscState.dataCachesDirty = true
        }
    }
}

internal fun emgLoadDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.loadDialogKind = 0
        webViewActivity.miscState.emgLoad?.let { webEmgLoad ->
            webEmgLoad.release()
            webViewActivity.miscState.emgLoad = null
        }
        webViewActivity.closeLoadEmgDialog()
    }
}

internal fun loadHmgListener(webViewActivity: WebViewActivity): LoadImgListener {
    return object : LoadImgListener {
        override fun openNewUrl(url: String?) {
            webViewActivity.miscState.hmgLoad?.let { webHmgLoad ->
                webHmgLoad.release()
                webViewActivity.miscState.hmgLoad = null
            }
            webViewActivity.closeLoadHmgDialog()
            webViewActivity.addTabInGroup(null, url, true, null)
        }

        override fun onImages(images: ArrayList<String?>?, title: String?): Boolean {
            return false
        }

        override fun onClose(isDone: Boolean) {
            webViewActivity.miscState.hmgLoad?.let { webHmgLoad ->
                webHmgLoad.release()
                webViewActivity.miscState.hmgLoad = null
            }
            webViewActivity.closeLoadHmgDialog()
            webViewActivity.miscState.dataCachesDirty = true
        }
    }
}

internal fun hmgLoadDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.loadDialogKind = 0
        webViewActivity.miscState.hmgLoad?.let { webHmgLoad ->
            webHmgLoad.release()
            webViewActivity.miscState.hmgLoad = null
        }
        webViewActivity.closeLoadHmgDialog()
    }
}

class OpenEmgGalleryDismiss() : WebImgListener

class GallerySiteImageListener() : WebImgListener

internal fun videoListDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    fun updateImageButton() {
        webViewActivity.pageButtons.updateImageButton(true)
    }
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.pageVideo.closeVideoListDialog()
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@OnDismissListener
        }
        webCoord.post { updateImageButton() }
    }
}

class OpenMediaTask(val wa: WebViewActivity, val videoListListenerFlag: Boolean = false, val showDownBlobDialogValue: Int = 0, val showDownBlobDialogText: String? = null) : Runnable {
    override fun run() {
        val webViewActivity = wa
        val showDownBlobDialogText = this@OpenMediaTask.showDownBlobDialogText
        val videoListListenerFlag = this@OpenMediaTask.videoListListenerFlag
        val showDownBlobDialogValue = this@OpenMediaTask.showDownBlobDialogValue
        if (showDownBlobDialogValue == 0) {
            webViewActivity.openMediaUrl(showDownBlobDialogText, null)
        } else {
            webViewActivity.playVideoUrl(showDownBlobDialogText, videoListListenerFlag, showDownBlobDialogValue)
        }
    }
}

internal fun previewDialogListener(webViewActivity: WebViewActivity): PreviewListener {
    return object : PreviewListener {
        override fun copyUrl(url: String?) {
            copyTextToast(webViewActivity, AppR.string.copied_clipboard, "Copied URL", url)
        }

        override fun openFile(url: String?, size: Long, isVideo: Boolean) {
            val previewDialogUrl = webViewActivity.dialogsState.previewDialogUrl
            webViewActivity.closePreviewDialog()
            webViewActivity.closeAllDialogs()
            if (isVideo) {
                webViewActivity.requestImagePreview(url, null, false)
            } else {
                webViewActivity.playVideoInPlayer(url, previewDialogUrl, false)
            }
        }

        override fun download(url: String?, mimeType: String?) {
            webViewActivity.closePreviewDialog()
            webViewActivity.closeAllDialogs()
            webViewActivity.requestSetDownDialog(url, null, mimeType)
        }

        override fun share(url: String?) {
            webViewActivity.closePreviewDialog()
            webViewActivity.closeAllDialogs()
            webViewActivity.openIntentUrl(url, null)
        }

        override fun openWith(url: String?, mimeType: String?) {
            if (webViewActivity.miscState.previewDialogListenerBusy) {
                return
            }
            webViewActivity.closePreviewDialog()
            val fromLink = webViewActivity.dialogsState.previewDialogFromLink
            webViewActivity.miscState.previewDialogListenerJob = webViewActivity.startJob {
                webViewActivity.nextTurn()
                if (!fromLink) {
                    // from the download sheet: it takes the picked item
                    downUrlDialogApplyPending(webViewActivity)
                } else {
                    webViewActivity.pageVideo.closeVideoListDialog()
                    webViewActivity.nextTurn()
                    webViewActivity.openMediaUrl(url, mimeType)
                }
            }
        }
    }
}

internal fun previewDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closePreviewDialog()
        webViewActivity.dialogsState.previewDialogFromLink = false
    }
}

internal fun preImageDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        val handedOff = (dialogInterface as? ch.opumlabs.opumbrowser.dialog.DialogPreImage)?.handedOff == true
        webViewActivity.closePreImageDialog()
        // the preview replaced the link menu: it shows again only when an action continues there
        if (handedOff) webViewActivity.dialogsState.urlLinkDialog?.window?.decorView?.visibility = android.view.View.VISIBLE else webViewActivity.closeUrlLinkDialog()
    }
}

internal fun pauseBackPlay(webViewActivity: WebViewActivity): Runnable {
    fun setBackgroundPlayStep(checked: Boolean) {
        webViewActivity.setBackgroundPlay(checked)
    }
    return Runnable {
        val audioPlaying = MainUtil.isAudioPlaying(webViewActivity.appContext)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { setBackgroundPlayStep(audioPlaying) }
    }
}

fun WebViewActivity.clearBackPlay(enabled: kotlin.Boolean) {
    ch.opumlabs.opumbrowser.ui.viewer.BackPlayGuard.end(this, this)
    videoState.backPlayOn = false
    bridgeState.backPlayAudioOnly = false
    bridgeState.backPlaySrc = null
    if ((enabled == true)) {
        clearHistoryData(appContext)
    }
}

fun WebViewActivity.isSameRatePage(): kotlin.Boolean {
    try {
        val rateScriptUrl = videoState.rateScriptUrl
        val length = if (rateScriptUrl == null) 0 else rateScriptUrl.length
        val rateUrl: String? = pageState.pageUrl
        val rateLength = if (rateScriptUrl == null || length == 0 || rateUrl == null) 0 else rateUrl.length
        if (rateScriptUrl == null || length == 0 || rateUrl == null || rateLength == 0) {
            return false
        }
        if (length > rateLength) {
            return rateScriptUrl.startsWith(rateUrl)
        }
        return if (length < rateLength) rateUrl.startsWith(rateScriptUrl) else (videoState.rateScriptUrl == pageState.pageUrl)
    } catch (_: Exception) {
        return false
    }
}

fun WebViewActivity.requestImagePreview(imageUrl: String?, referer: String?, fromLink: kotlin.Boolean) {
    if (miscState.requestImagePreviewBusy) {
        return
    }
    captureState.previewImageUrl = imageUrl
    captureState.previewReferer = referer
    captureState.imagePreviewFromLink = fromLink
    val previewTask = openImagePreviewTask(this)
    miscState.requestImagePreviewJob = startJob {
        nextTurn()
        previewTask.run()
    }
}

/**
 * Watches the page for a playable video (assets/js/video_detect.js). [inject]: a native-app host page, where the video
 * only counts once the page data has the banner tag (video_detect_ham).
 */
fun WebViewActivity.injectVideoDetect(inject: kotlin.Boolean, withAudio: kotlin.Boolean) {
    val sb = StringBuilder()
    if (inject) {
        sb.append(JsAssets.text("video_detect_ham"))
    }
    sb.append(JsAssets.fill("video_detect", "hamCheck" to if (inject) JsAssets.text("video_detect_ham_check") else ""))
    injectVideoObserver(currentPage, sb, withAudio)
}

fun WebViewActivity.setBackgroundPlay(checked: kotlin.Boolean) {
    val currentPage = this.currentPage ?: return
    if (!checked) {
        currentPage.pauseOnce()
        MainApp.pauseWebTimers(appContext, this.currentPage)
    } else {
        videoState.backPlayOn = true
        currentPage.setBackPlay(true)
        runInBackground(Runnable { this.pageVideo.videoPlayListenerScript() })
        // with the app lock: the workspace stays open while the page plays; the screen going off locks (and stops it,
        // its notification too)
        ch.opumlabs.opumbrowser.ui.viewer.BackPlayGuard.begin(this, this) { stopBackgroundPlay(true, false) }
    }
}

fun WebViewActivity.stopBackgroundPlay(enabled: kotlin.Boolean, pause: kotlin.Boolean) {
    if (videoState.backPlayOn) {
        clearBackPlay(enabled)
        if (!isPaused) return
        val page = currentPage ?: return
        if ((pause == true)) {
            page.reload()
        }
        currentPage?.setBackPlay(false)
        currentPage?.pauseOnce()
        MainApp.pauseWebTimers(appContext, currentPage)
    }
}

fun WebViewActivity.parseMediaDefinitions(scriptText: String?): kotlin.Boolean {
    var root: JsonObject? = null
    var definitions: JsonArray? = null
    var size = 0
    var posterUrl: String? = null
    var urlElement: JsonElement? = null
    var height = 0
    if (!scriptText.isNullOrEmpty() && (scriptText.endsWith("}") || scriptText.endsWith("};"))) {
        try {
            val jsonStart = scriptText.indexOf('{')
            if (jsonStart != -1) {
                root = JsonParser.parseString(
                    if (scriptText.endsWith("};")) scriptText.substring(
                        jsonStart,
                        scriptText.length - 1
                    ) else scriptText.substring(jsonStart)
                ).asJsonObject
                try {
                    definitions = root["mediaDefinitions"].asJsonArray
                    try {
                        size = definitions.size()
                    } catch (_: Exception) {
                        size = 0
                    }
                } catch (_: Exception) {
                    definitions = null
                }
                if (size != 0) {
                    var qualities: ArrayList<WebViewActivity.FaceItem?>? = null
                    for (i in 0..<size) {
                        try {
                            val jsonObject = definitions?.get(i) as JsonObject?
                            val urlElement = jsonObject?.get("videoUrl")
                            if (jsonObject != null && urlElement != null) {
                                val streamUrl = urlElement.asString
                                val height = if (URLUtil.isNetworkUrl(streamUrl)) jsonObject["quality"]?.asInt ?: 0 else 0
                                if (height > 0) {
                                    if (qualities == null) {
                                        qualities = ArrayList()
                                    }
                                    qualities.add(FaceItem(streamUrl, height, "" + height, false))
                                    bridgeState.snsFixUrl = null
                                }
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityMediaHandlers.parseMediaDefinitions", e)
                        }
                    }
                    if (!qualities.isNullOrEmpty()) {
                        bridgeState.videoQualitiesFound = true
                        try {
                            Collections.sort<FaceItem?>(qualities, SortFace())
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityMediaHandlers.parseMediaDefinitions", e)
                        }
                        val urls: ArrayList<String?> = ArrayList()
                        for (any in qualities) {
                            if (any != null) {
                                urls.add(any.url)
                            }
                        }
                        try {
                            val imageElement = root["image_url"]
                            if (imageElement != null) {
                                posterUrl = imageElement.asString
                                if (!URLUtil.isNetworkUrl(posterUrl)) {
                                    posterUrl = null
                                }
                            } else {
                                posterUrl = null
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityMediaHandlers.parseMediaDefinitions", e)
                        }
                        currentPage?.media?.resetMedia(qualities)
                        pageVideo.findPageVideos(null, null, posterUrl, urls)
                        return true
                    }
                }
            }
        } catch (_: Exception) {
            root = null
            definitions = null
        }
    }
    return false
}

fun WebViewActivity.openMediaUrl(url: String?, mime: String?) {
    if (currentPage == null || isClosing) {
        return
    }
    val fileExt = fileExtOf(url, false)
    val mimeType = if (mime.isNullOrEmpty()) mimeForExt(fileExt) else mime
    if (!mimeType.isNullOrEmpty()) {
        if (mimeType.startsWith("video")) {
            openDownloadDialog(url, null, mimeType, 0L, 5, url)
            return
        } else if (mimeType.startsWith("audio")) {
            openDownloadDialog(url, null, mimeType, 0L, 6, url)
            return
        } else if (mimeType.startsWith("image")) {
            openDownloadDialog(url, null, mimeType, 0L, 4, url)
            return
        }
    }
    if (isSubtitleExt(fileExt)) {
        openDownloadDialog(url, null, mimeType, 0L, 7, url)
    } else {
        openDownloadDialog(url, null, "video/*", 0L, 5, url)
    }
}
