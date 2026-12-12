package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.VideoType
import ch.opumlabs.opumbrowser.main.UrlSites
import android.content.DialogInterface
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.view.View
import android.webkit.URLUtil
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.R as AppR
import com.google.gson.JsonParser
import ch.opumlabs.opumbrowser.db.DbUtil.insert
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
import ch.opumlabs.opumbrowser.dialog.DialogDownFont
import ch.opumlabs.opumbrowser.dialog.DialogSetRate
import ch.opumlabs.opumbrowser.dialog.DialogVideoList
import ch.opumlabs.opumbrowser.dialog.DialogVideoList.VideoListListener
import ch.opumlabs.opumbrowser.main.AppIntents.openVideoWithApp
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.FileNames.isRootPath
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil.hasVideoButton
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.findMediaJs
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeShorts
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeIdOf
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putSpeedRate
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import ch.opumlabs.opumbrowser.web.WebViewActivity.SortFace
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.select.Elements

/**
 * Video on the page: finding a page's videos, full screen in and out, playback speed, the video list and download.
 * Full screen in and out run as jobs (videoState.videoEnterBusy / videoExitBusy); every step first checks that the
 * video is still (or no longer) shown, since the page can end or start one meanwhile.
 */
class PageVideo(val wa: WebViewActivity) {
    private companion object {
        /** How long media controls' "PiP mode" waits on YouTube for the tap on full screen. */
        const val PIP_ON_FULL_MS = 15_000L
    }
    fun showVideoListDialog(type: Int) {
        with(wa) {
            if (currentPage == null || isClosing || isAnyDialogOpen()) {
                return
            }
            closeVideoListDialog()
            if (videoFrame != null) {
                videoState.videoDialogOpen = true
                AppState.setOverlayDark(true)
            }
            val dialogVideoList = DialogVideoList(this, currentPage, pageState.pageUrl, type, this.pageVideo.videoListListener())
            dialogsState.videoListDialog = dialogVideoList
            dialogVideoList.setOnDismissListener(videoListDialogDismissed(this))
            if (videoFrame != null) {
                dialogsState.videoListDialog?.noDim = true
            }

        }
    }

    fun closeVideoListDialog() {
        with(wa) {
            val dialogVideoList = dialogsState.videoListDialog ?: return
            dialogVideoList.dismiss()
            dialogsState.videoListDialog = null
            if (videoFrame == null || dialogsState.downUrlDialog != null) {
                return
            }
            videoState.videoDialogOpen = false
            setOverlayDark(this, false)

        }
    }

    fun setUpVideoFrame() {
        with(wa) {
            if (videoFrame == null) {
                return
            }
            val videoMode = videoState.videoMode
            var downFound = true
            if (videoMode == VideoSource.INSTAGRAM) {
                downFound = true xor FileNames.isRootPath(pageState.pageUrl)
                videoState.videoDownFound = downFound
            } else if (!videoState.videoDownFound || videoMode == VideoSource.YOUTUBE) {
                downFound = false
            }
            videoFrame?.setupFrame(pageTitleOf(currentPage, pageState.pageUrl), downFound, BrowserVideoFrameListener(this))

        }
    }

    fun findPageVideos(src: String?, page: String?, poster: String?, pageVideos: ArrayList<String?>?) {
        with(wa) {
            var found = false
            if (pageVideos != null) {
                for (videoUrl in pageVideos) {
                    val currentPage = this.currentPage ?: return
                    if (currentPage.media.addPageVideo(pageState.pageUrl, videoUrl, page, poster)) {
                        found = true
                    }
                }
            } else {
                if (src == null) return
                val webPage = this.currentPage ?: return
                if (webPage.media.addPageVideo(pageState.pageUrl, src, page, poster)) {
                    found = true
                }
            }
            if (found) {
                val handler = mainHandler ?: return
                handler.post { videoDownFound(this) }
                return
            }
            videoState.videoDownFound = true
            videoFrame?.updateDownIcon()

        }
    }

    fun parseVideoJson(kind: Int, json: String?) {
        with(wa) {
            var resolution = 0
            var videoSrc: String? = null
            var dashXml: String? = null
            var document: Document? = null
            var faces: ArrayList<WebViewActivity.FaceItem?>? = null
            var posterUrl: String? = null
            var faceItems: ArrayList<FaceItem?>? = null
            var elements: Elements? = null
            var childCount = 0
            var elementsChildren: Elements? = null
            var quality = 0
            var qualityLabel: String? = null
            var handler: Handler? = null
            if (currentPage == null || json.isNullOrEmpty()) {
                return
            }
            var labelStart = 0
            if (!URLUtil.isNetworkUrl(json)) {
                try {
                    val jsonObject = JsonParser.parseString(json).asJsonObject
                    val jsonElement = jsonObject["src"]
                    videoSrc = if (jsonElement != null) jsonElement.asString else null
                    try {
                        val widthJson = jsonObject["width"]
                        resolution = if (widthJson != null) widthJson.asInt else 0
                        try {
                            var dashJson = jsonObject["dashManifest"]
                            if (dashJson == null) {
                                dashJson = jsonObject["dash_manifest"]
                            }
                            dashXml = if (dashJson != null) dashJson.asString else null
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogs.parseVideoJson", e)
                        }
                    } catch (_: Exception) {
                        resolution = 0
                    }
                } catch (_: Exception) {
                    resolution = 0
                    videoSrc = null
                }
                if (!dashXml.isNullOrEmpty()) {
                    try {
                        document = Jsoup.parse(dashXml, pageState.pageUrl.orEmpty(), Parser.xmlParser())
                    } catch (_: Exception) {
                        document = null
                    } catch (_: LinkageError) {
                        document = null
                    } catch (_: OutOfMemoryError) {
                        document = null
                    }
                    if (document != null) {
                        try {
                            var elementsSelect = document.select("[mimeType*='mp4']")
                            if (elementsSelect.isNotEmpty()) {
                                var size = elementsSelect.size
                                var index = 0
                                faces = null
                                posterUrl = null
                                while (index < size) {
                                    try {
                                        val element = elementsSelect[index] as Element?
                                        index++
                                        if (element != null && element.children().also { elementsChildren = it }.size != 0) {
                                            val isAudio = "audio/mp4" == element.attr("mimeType")
                                            if (isAudio) {
                                                quality = labelStart
                                                qualityLabel = null
                                            } else {
                                                qualityLabel = element.attr("FBQualityLabel")
                                                if (qualityLabel.length < 2) {
                                                    elements = elementsSelect
                                                    childCount = size
                                                    break
                                                }
                                                quality = parseIntSafe(qualityLabel.substring(labelStart, qualityLabel.length - 1))
                                            }
                                            val children = elementsChildren ?: continue
                                            val elementsChildrenSize = children.size
                                            var childIndex = labelStart
                                            while (true) {
                                                if (childIndex >= elementsChildrenSize) {
                                                    elements = elementsSelect
                                                    childCount = size
                                                    break
                                                }
                                                val child = children[childIndex] as Element?
                                                childIndex++
                                                if (child != null) {
                                                    elements = elementsSelect
                                                    if ("BaseURL" == child.tagName()) {
                                                        val html = child.html()
                                                        if (!html.isNullOrEmpty()) {
                                                            childCount = size
                                                            val cleanHtml = html.replace("amp;", "")
                                                            if (!cleanHtml.isNullOrEmpty()) {
                                                                if (!isAudio) {
                                                                    if (faces == null) {
                                                                        val newFaces = ArrayList<FaceItem?>()
                                                                        if (resolution != 0) {
                                                                            try {
                                                                                if (!videoSrc.isNullOrEmpty()
                                                                                ) {
                                                                                    newFaces.add(
                                                                                        FaceItem(
                                                                                            videoSrc,
                                                                                            resolution,
                                                                                            resolution.toString() + "p",
                                                                                            false
                                                                                        )
                                                                                    )
                                                                                }
                                                                            } catch (_: Exception) {
                                                                                faces = newFaces
                                                                            }
                                                                        }
                                                                        faces = newFaces
                                                                    }
                                                                    if (quality == resolution && !videoSrc.isNullOrEmpty()
                                                                    ) {
                                                                        break
                                                                    }
                                                                    faces.add(
                                                                        FaceItem(
                                                                            cleanHtml,
                                                                            quality,
                                                                            qualityLabel,
                                                                            true
                                                                        )
                                                                    )
                                                                    break
                                                                }
                                                                posterUrl = cleanHtml
                                                                break
                                                            }
                                                            size = childCount
                                                        }
                                                    }
                                                    elementsSelect = elements
                                                }
                                            }
                                        } else {
                                            elements = elementsSelect
                                            childCount = size
                                            break
                                        }
                                        size = childCount
                                        elementsSelect = elements
                                        labelStart = 0
                                    } catch (e: Exception) {
                                        AppLog.skipped("WebViewActivityDialogs.parseVideoJson", e)
                                    }
                                }
                                if (!faces.isNullOrEmpty()) {
                                    if (!posterUrl.isNullOrEmpty()) {
                                        for (face in faces) {
                                            if (face != null && face.isHidden) {
                                                face.isHidden = false
                                                face.posterUrl = posterUrl
                                            }
                                        }
                                    }
                                    try {
                                        Collections.sort(faces, SortFace())
                                    } catch (e: Exception) {
                                        AppLog.skipped("PageVideo.parseVideoJson", e)
                                    }
                                    faceItems = ArrayList<FaceItem?>(faces)
                                }
                            }
                        } catch (_: Exception) {
                            faces = null
                            posterUrl = null
                        }
                    }
                }
                if (faceItems == null && !videoSrc.isNullOrEmpty()) {
                    faceItems = ArrayList<FaceItem?>()
                    if (resolution != 0) {
                        faceItems.add(FaceItem(videoSrc, resolution, resolution.toString() + "p", false))
                    } else {
                        faceItems.add(FaceItem(videoSrc, 0, "SRC", false))
                    }
                }
                if (videoSrc.isNullOrEmpty()) {
                    videoSrc = (faceItems?.firstOrNull())?.url
                }
                val src = videoSrc ?: return
                handler = mainHandler ?: return
                handler.post { this.pageVideo.videoJsonResult(faceItems, src, kind) }
            }
            videoSrc = json
            resolution = 0
            faceItems = null
            faceItems = ArrayList<FaceItem?>()
            if (resolution != 0) {
                faceItems.add(FaceItem(videoSrc, resolution, resolution.toString() + "p", false))
            } else {
                faceItems.add(FaceItem(videoSrc, 0, "SRC", false))
            }
            val src = if (videoSrc.isNullOrEmpty()) return else videoSrc
            handler = mainHandler ?: return
            handler.post { this.pageVideo.videoJsonResult(faceItems, src, kind) }

        }
    }

    /** The video button on a YouTube page: its YouTube actions (picture-in-picture, play speed), or their menu. */
    fun onVideoButtonClick(view: View?) {
        with(wa) {
            val youPip = ZoneSettings.showPip.value
            if ((if (ZoneSettings.youRate.value) (if (youPip) 1 else 0) + 1 else if (youPip) 1 else 0) > 1) {
                showVideoMenu(view, true)
            } else if (youPip) {
                runVideoAction(2)
            } else {
                runVideoAction(3)
            }

        }
    }

    fun injectVideoRateScript(withRate: kotlin.Boolean, withSpeed: kotlin.Boolean) {
        with(wa) {
            if (currentPage == null) {
                return
            }
            videoState.rateScriptUrl = pageState.pageUrl
            val sb =
                StringBuilder("(function(){var ele=document.querySelector(\"video\");if(!ele)return;window.yspd=true;")
            if ((withRate == true)) {
                sb.append("ele.addEventListener(\"ratechange\",function(){android.onRateDet(this.playbackRate);});")
            }
            if ((withSpeed == true)) {
                sb.append("ele.playbackRate=")
                sb.append(ZtwoSettings.youSpeedRate.value)
                sb.append(";")
            }
            sb.append("})();")
            evalJs(currentPage, sb.toString(), false)

        }
    }

    fun retryVideoRate(): kotlin.Boolean {
        with(wa) {
            if (checkVideoRate()) {
                return false
            }
            videoState.rateScriptUrl = null
            val webCoord = this.webCoord ?: return false
            webCoord.postDelayed(Runnable { retryVideoRateNow(this) }, 1000L)
            return true

        }
    }

    fun checkVideoPage(pageUrl: String?) {
        with(wa) {
            var videoRateOff = false
            if (!pageState.onYouTube) {
                videoState.isVideoPage = false
                videoState.isVideoHost = false
                videoState.videoRateOff = false
                pageState.videoPageUrl = null
                videoState.videoCheckUrl = null
                videoState.rateScriptUrl = null
                return
            }
            videoState.isVideoPage = isYouTubeWatch(pageUrl)
            videoState.isVideoHost = isYouTubeShorts(pageUrl)
            val length = if (pageUrl != null) pageUrl.length else 0
            val hashIndex = if (pageUrl != null && length != 0) pageUrl.lastIndexOf('#') else 0
            if (pageUrl != null && length != 0 && hashIndex > 0 && hashIndex < length - 1) {
                videoRateOff = true
            }
            videoState.videoRateOff = videoRateOff
            val videoPageUrl = pageState.videoPageUrl
            if (videoState.isVideoPage && !videoState.isVideoHost) {
                pageState.videoPageUrl = youTubeIdOf(pageUrl)
            } else {
                pageState.videoPageUrl = null
            }
            if (sameObject(pageState.videoPageUrl, videoPageUrl)) {
                return
            }
            videoState.rateScriptUrl = null

        }
    }

    fun runVideoAction(action: Int) {
        with(wa) {
            if (currentPage != null) {
                if (action != 3) {
                    if (!isYouTubeWatch(pageState.pageUrl)) {
                        showToast(this, AppR.string.not_support_video)
                        return
                    } else {
                        pipYouTube()
                        return
                    }
                }
                if (isClosing || isAnyDialogOpen()) {
                    return
                }
                dialogsState.setRateDialog?.let { dialogSetRate ->
                    dialogSetRate.dismiss()
                    dialogsState.setRateDialog = null
                }
                videoState.lastYouSpeedSave = ZtwoSettings.youSpeedSave.value
                var rateIndex = -1
                if (hasVideoButton() && ZtwoSettings.youSpeedSave.value) {
                    var index = 0
                    while (true) {
                        val speeds: FloatArray = WebVideoFull.SPEEDS
                        if (index >= 8) {
                            break
                        }
                        if ((ZtwoSettings.youSpeedRate.value).compareTo(speeds[index]) == 0) {
                            rateIndex = index
                            break
                        }
                        index++
                    }
                } else {
                    val webCoord = this.webCoord
                    if (webCoord == null) {
                        return
                    } else {
                        webCoord.postDelayed(Runnable { this.pageVideo.videoRateQuery() }, 100L)
                    }
                }
                val setRateDialog = DialogSetRate(this, rateIndex, runVideoActionListener(this))
                dialogsState.setRateDialog = setRateDialog
                setRateDialog.setOnDismissListener(this.pageVideo.setRateDialogDismissed())
            }

        }
    }

    /**
     * Media controls' "PiP mode" on a YouTube watch page (2026-12-09). The page's own video goes into the PiP window:
     * from full screen at once. Otherwise the next full screen of this page goes straight into PiP: a page may only
     * enter full screen from a real tap, which the app cannot make, so a hint asks for the tap on YouTube's button.
     * Before, the watch page's address went to the app's video player, which cannot play it ("Fail").
     */
    private fun pipYouTube() {
        with(wa) {
            val frame = videoFrame
            if (frame != null) {
                frame.enterPipMode(true)
                return
            }
            val page = currentPage ?: return
            videoState.pipOnFull = true
            showToast(this, AppR.string.pip_tap_full)
            page.removeCallbacks(pipOnFullEnd)
            page.postDelayed(pipOnFullEnd, PIP_ON_FULL_MS)
        }
    }

    /** The armed "PiP on full screen" ends when the user does not tap full screen in time. */
    private val pipOnFullEnd = Runnable { wa.videoState.pipOnFull = false }

    fun applyVideoOrientation(lock: kotlin.Boolean) {
        with(wa) {
            val webVideoFrame = videoFrame
            if (webVideoFrame != null && (videoState.videoDialogOpen || webVideoFrame.isDialogOpen())) {
                setOverlayDark(this, lock)
                return
            }
            val dialogCapture = dialogsState.captureDialog
            if (dialogCapture == null || !dialogCapture.editShown) {
                return
            }
            setOverlayDark(this, lock)

        }
    }

    fun checkVideoRate(): kotlin.Boolean {
        with(wa) {
            if (videoState.isVideoPage && !videoState.videoRateOff) {
                if (isSameRatePage()) {
                    mainHandler?.let { handler ->
                        handler.post(this.pageVideo.videoRateCheck())
                        return true
                    }
                } else {
                    if (hasVideoButton() && ZtwoSettings.youSpeedSave.value) {
                        return false
                    }
                    if ((ZtwoSettings.youSpeedRate.value).compareTo(1.0f) != 0) {
                        ZtwoSettings.editLocal { set(ZtwoSettings.youSpeedRate, 1.0f) }
                        putSpeedRate(appContext, 1.0f)
                    }
                }
            }
            return true

        }
    }

    /**
     * The browser side of a page's full-screen video, one main-thread turn per step after [shown] (the video view is in
     * place): the page is quieted, the bars turn black and hide, the cut-out and system bars follow, then the frame is set
     * up.
     */
    suspend fun enterVideoSteps(shown: CompletableDeferred<Unit>) {
        with(wa) {
            shown.await()
            nextTurn()
            pageState.addressEditStarted = false
            pageBars.setAddressEditing(false)
            if (TtsSettings.handMode.value) {
                TtsSettings.edit(appContext) { set(TtsSettings.handMode, false) }
                updateHandListener()
                applyTopInset(false)
                removeHandModeBar()
            }
            hideFloatingButtons()
            closeAllSnackbars()
            stopTts()
            pageFind.exit(true)
            hidePageOverlays(true)
            nextTurn()
            if (videoFrame == null) return
            barsState.showStatusBar = false
            barsState.showNavBar = false
            currentPage?.settings?.let { settings ->
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
            }
            nextTurn()
            if (videoFrame == null) return
            pageState.webBody?.setFilterColor(0)
            barsState.keyHelper?.applyMode(false, false)
            nextTurn()
            if (videoFrame == null) return
            updateSystemBarPadding(false, false)
            nextTurn()
            if (videoFrame == null) return
            nextTurn()
            if (videoFrame == null) return
            captureBarColors(window, 0xFF000000.toInt(), 0xFF000000.toInt())
            nextTurn()
            if (videoFrame == null) return
            ScreenUtil.applyBarAppearance(window, decorViewCached(), insetsControllerCompat(), true, true)
            nextTurn()
            if (videoFrame == null) return
            ScreenUtil.applyDisplayCutout(window, barsState.showStatusBar, VideoSettings.cutOut.value)
            nextTurn()
            if (videoFrame == null) return
            ScreenUtil.applySystemBarsMode(window, decorViewCached(), insetsControllerCompat(), barsState.showStatusBar, barsState.showNavBar)
            nextTurn()
            if (videoFrame == null) return
            ScreenUtil.toggleSystemBars(window, decorViewCached(), insetsControllerCompat(), barsState.showStatusBar, barsState.showNavBar)
            setUpVideoFrame()

        }
    }

    /** Leaves full-screen video: the frame is released and the page, brightness, rotation, theme and bars come back. */
    fun exitVideoFrame() {
        with(wa) {
            val webVideoFrame = videoFrame ?: return
            videoFrame = null
            webVideoFrame.exitCustomView()
            val exitedVideoType = webVideoFrame.videoType
            val videoWasImage = webVideoFrame is WebVideoImage
            videoState.videoExitJob = startJob {
                nextTurn()
                webVideoFrame.releaseFrame()
                nextTurn()
                closeDownGuideDialog()
                closeDownUrlDialog()
                closeSetDownDialog()
                closeVideoListDialog()
                nextTurn()
                // a new video meanwhile keeps everything as it is
                if (videoFrame != null) return@startJob
                WebData.reloadWithDesktopMode(currentPage, exitedVideoType, videoWasImage)
                nextTurn()
                if (videoFrame != null) return@startJob
                if (!videoWasImage) {
                    ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
                }
                val activity = wa
                inBackground {
                    if (activity.videoFrame == null) ScreenUtil.applyRotationLock(exitedVideoType, activity, videoWasImage)
                }
                nextTurn()
                if (videoFrame != null) return@startJob
                currentPage?.settings?.let { settings ->
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(true)
                }
                nextTurn()
                if (videoFrame != null) return@startJob
                // no dialog over the video is left (they were closed above), so nothing keeps the screens dark
                videoState.videoDialogOpen = false
                ScreenUtil.setOverlayDark(wa, false)
                val darkUi = AppState.darkUi
                if (videoState.videoExitDark != darkUi) {
                    videoState.videoExitDark = darkUi
                    refreshThemeColors()
                } else {
                    applyBodyColors(pageThemeColor(), navBarColorNow())
                }
                nextTurn()
                if (videoFrame == null) {
                    setSystemBarsHidden(BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, true)
                }
            }

        }
    }

    fun showVideoDownDialog(pageUrl: String? = null) {
        val webViewActivity = wa
        if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen() || pageUrl.isNullOrEmpty() || webViewActivity.videoFrame != null) {
            return
        }
        webViewActivity.closeDownFontDialog()
        val dialogDownFont = DialogDownFont(
            webViewActivity,
            pageUrl,
            webViewActivity.pageState.pageUrl,
            webViewActivity.pageVideo.videoDownListener()
        )
        webViewActivity.dialogsState.downFontDialog = dialogDownFont
        dialogDownFont.setOnDismissListener(downFontDialogDismissed(webViewActivity))
    }

    fun videoRateQuery() {
        val webViewActivity = wa
        if (webViewActivity.dialogsState.setRateDialog == null) {
            return
        }
        evalJs(
            webViewActivity.currentPage,
            "(function(){var ele=document.querySelector(\"video\");if(ele){android.onRateGet(ele.playbackRate);}})();",
            true
        )
    }

    fun setRateDialogDismissed(): DialogInterface.OnDismissListener {
        val webViewActivity = wa
        fun injectRateScript() {
            webViewActivity.pageVideo.injectVideoRateScript(true, false)
        }
        return DialogInterface.OnDismissListener { dialogInterface ->
            webViewActivity.dialogsState.setRateDialog?.let { dialogSetRate ->
                dialogSetRate.dismiss()
                webViewActivity.dialogsState.setRateDialog = null
            }
            val lastYouSpeedSave = webViewActivity.videoState.lastYouSpeedSave
            val changed = ZtwoSettings.youSpeedSave.value
            if (lastYouSpeedSave != changed) {
                webViewActivity.videoState.lastYouSpeedSave = changed
                if (!changed) return@OnDismissListener
                val webCoord = webViewActivity.webCoord ?: return@OnDismissListener
                webCoord.post { injectRateScript() }
            }
        }
    }

    fun videoJsonResult(items: ArrayList<WebViewActivity.FaceItem?>?, url: String, result: Int) {
        val webViewActivity = wa
        val videoJsonResultList = items
        if (videoJsonResultList == null || url.isNullOrEmpty()) {
            showToast(webViewActivity, AppR.string.no_down_video)
            return
        }
        webViewActivity.pageState.videoJsonResultList = videoJsonResultList
        webViewActivity.videoState.videoJsonIndex = result
        webViewActivity.openDownloadDialog(url, null, "video/*", 0L, 5, url)
    }

    /** A playlist found by its content ("m3fake:" address): its name does not say so, the player has to be told. */
    private fun streamType(source: String?): String? =
        if (source?.startsWith("m3fake:") == true) "application/x-mpegurl" else null

    fun playVideoInPlayerTask(external: Boolean = false, url: String? = null, referer: String? = null): Runnable {
        return Runnable {
            val videoPos: Int
            val current: WebNestView?
            var playPageUrl: String?
            val webViewActivity = wa
            val pip = external
            if (webViewActivity.currentPage != null) {
                var opened = true
                if (pip) {
                    val mainApp = MainApp.from(webViewActivity.appContext)
                    val pendingUrl = if (mainApp != null) mainApp.pendingVideoUrl else null
                    if (pendingUrl.isNullOrEmpty() || pendingUrl != url) {
                        videoPos = webViewActivity.currentPage?.videoIndex(referer) ?: -1
                        if (UrlSites.isGoogleUserContent(referer)) {
                            playPageUrl = referer
                        } else {
                            current = webViewActivity.currentPage
                            if (current == null) {
                                playPageUrl = webViewActivity.pageState.pageUrl
                            } else {
                                playPageUrl = current.videoPageUrl(videoPos)
                                if (playPageUrl.isNullOrEmpty()) {
                                    playPageUrl = webViewActivity.pageState.pageUrl
                                }
                            }
                        }
                        val posterUrl = webViewActivity.currentPage?.videoPoster(videoPos)
                        val intent =
                            Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.viewer.VideoPlayerActivity::class.java)
                        intent.setDataAndType(Uri.parse(url), streamType(referer))
                        intent.putExtra("EXTRA_ORG", referer)
                        intent.putExtra("EXTRA_PIP", pip)
                        intent.putExtra("EXTRA_POPUP", true)
                        intent.putExtra("EXTRA_URL", playPageUrl)
                        intent.putExtra("EXTRA_HOST", webViewActivity.pageState.pageHost)
                        // the page title for the media card of background playback
                        intent.putExtra("EXTRA_TITLE", webViewActivity.currentPage?.title)
                        intent.putExtra("EXTRA_THUMB", posterUrl)
                        intent.putExtra("EXTRA_INDEX", 0)
                        webViewActivity.startActivity(intent)
                    }
                } else if (AlbumSettings.playPkg.value.isNullOrEmpty() || AlbumSettings.playCls.value.isNullOrEmpty()) {
                    videoPos = webViewActivity.currentPage?.videoIndex(referer) ?: -1
                    if (UrlSites.isGoogleUserContent(referer)) {
                        playPageUrl = referer
                    } else {
                        current = webViewActivity.currentPage
                        if (current == null) {
                            playPageUrl = webViewActivity.pageState.pageUrl
                        } else {
                            playPageUrl = current.videoPageUrl(videoPos)
                            if (playPageUrl.isNullOrEmpty()) {
                                playPageUrl = webViewActivity.pageState.pageUrl
                            }
                        }
                    }
                    val posterUrl = webViewActivity.currentPage?.videoPoster(videoPos)
                    val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.viewer.VideoPlayerActivity::class.java)
                    intent.setDataAndType(Uri.parse(url), streamType(referer))
                    intent.putExtra("EXTRA_ORG", referer)
                    intent.putExtra("EXTRA_PIP", pip)
                    intent.putExtra("EXTRA_POPUP", true)
                    intent.putExtra("EXTRA_URL", playPageUrl)
                    intent.putExtra("EXTRA_HOST", webViewActivity.pageState.pageHost)
                    // the page title for the media card of background playback
                    intent.putExtra("EXTRA_TITLE", webViewActivity.currentPage?.title)
                    intent.putExtra("EXTRA_THUMB", posterUrl)
                    intent.putExtra("EXTRA_INDEX", 0)
                    webViewActivity.startActivity(intent)
                } else {
                    val playPkg: String = AlbumSettings.playPkg.value.orEmpty()
                    val playCls: String = AlbumSettings.playCls.value.orEmpty()
                    if (!openVideoWithApp(webViewActivity, playPkg, playCls, url, 1) && !openVideoWithApp(
                            webViewActivity,
                            playPkg,
                            playCls,
                            url,
                            2
                        ) && !openVideoWithApp(webViewActivity, playPkg, playCls, url, 3)
                    ) {
                        opened = openVideoWithApp(webViewActivity, playPkg, playCls, url, 0)
                    }
                }
            }
        }
    }

    fun videoRateCheck(): Runnable {
        val webViewActivity = wa
        fun rateScriptCallback(): ValueCallback<String> {
            return object : ValueCallback<String> {
                override fun onReceiveValue(value: String?) {
                    if ("true" == value) {
                        return
                    }
                    webViewActivity.videoState.rateScriptUrl = null
                }
            }
        }
        return Runnable {
            val currentPage = webViewActivity.currentPage
            if (currentPage == null) {
                return@Runnable
            }
            currentPage.evaluateJavascript("window.yspd", rateScriptCallback())
        }
    }

    fun videoListListener(): VideoListListener {
        val webViewActivity = wa
        return object : VideoListListener {
            override fun download(url: String?, type: Int, referer: String?, isLive: Boolean) {
                if (webViewActivity.currentPage == null || url.isNullOrEmpty()) {
                    return
                }
                webViewActivity.pageVideo.closeVideoListDialog()
                if (webViewActivity.captureState.downBlobBusy) {
                    return
                }
                val downBlobTask = OpenMediaTask(webViewActivity, videoListListenerFlag = isLive, showDownBlobDialogValue = type, showDownBlobDialogText = url)
                webViewActivity.captureState.downBlobJob = webViewActivity.startJob {
                    webViewActivity.nextTurn()
                    downBlobTask.run()
                }
            }

            override fun play(url: String?, referer: String?) {
                webViewActivity.pageVideo.closeVideoListDialog()
                webViewActivity.openIntentUrl(url, referer)
            }

            override fun openWith(url: String?, mimeType: String?, referer: String?) {
                webViewActivity.pageVideo.closeVideoListDialog()
                webViewActivity.requestSetDownDialog(url, mimeType, referer)
            }

            override fun onScanEmpty() {
                val currentPage = webViewActivity.currentPage ?: return
                try {
                    val videoUrls = currentPage.media.videoUrls
                    if (videoUrls.isNullOrEmpty()) {
                        currentPage.media.hasDummyVideo = false
                        currentPage.media.hasM3u8 = false
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityPageHandlers.onScanEmpty", e)
                }
            }

            override fun showInfo(url: String?, info: String?, isLive: Boolean) {
                if (webViewActivity.currentPage == null || url.isNullOrEmpty()) {
                    return
                }
                if (isLive) {
                    webViewActivity.openTextViewer(url, info)
                } else {
                    // what the list says about the entry; without a hint it is a video (it is the video list)
                    val mime = VideoType.typeOfAddress(url) ?: VideoType.typeOfAddress(info) ?: "video/*"
                    webViewActivity.showPreviewDialog(url, mime, true)
                }
            }
        }
    }

    fun videoDownListener(): VideoListListener {
        val webViewActivity = wa
        return object : VideoListListener {
            override fun download(url: String?, type: Int, referer: String?, isLive: Boolean) {
                if (webViewActivity.currentPage == null || url.isNullOrEmpty()) {
                    return
                }
                webViewActivity.closeDownFontDialog()
                webViewActivity.pageState.videoDownListenerText = referer
                webViewActivity.openDownloadDialog(url, null, null, 0L, 0, null)
            }

            override fun play(url: String?, referer: String?) {
                webViewActivity.closeDownFontDialog()
                webViewActivity.openIntentUrl(url, referer)
            }

            override fun openWith(url: String?, mimeType: String?, referer: String?) {
                webViewActivity.closeDownFontDialog()
                webViewActivity.requestSetDownDialog(url, mimeType, referer)
            }

            override fun onScanEmpty() {
            }

            override fun showInfo(url: String?, info: String?, isLive: Boolean) {
            }
        }
    }

    fun videoPlayListenerScript() {
        val webViewActivity = wa
        val currentPage = webViewActivity.currentPage ?: return
        val sb = findMediaJs(null)
        sb.append("if(ele&&!ele.paused){android.onVideoAddListener(ele.src,false,true);")
        sb.append("function myVideoPlaying(evt){var src=null;var ele=evt.target||evt.srcElement;if(ele){src=ele.src;}android.onVideoPaused(src,false);}")
        sb.append("function myVideoPaused(evt){var src=null;var ele=evt.target||evt.srcElement;if(ele){src=ele.src;}android.onVideoPaused(src,true);}")
        sb.append("ele.addEventListener(\"playing\",myVideoPlaying);")
        sb.append("ele.addEventListener(\"pause\",myVideoPaused);}")
        sb.append("else{android.onVideoAddListener(null,false,false);}")
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(currentPage, sb.toString(), true)
    }
}
