package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.PrefSet.putSpeedRate
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.nextPageUrl
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalLongPressJs
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.AppIntents.addShortcut
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransClassJs
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.main.FileNames.parseColorText
import ch.opumlabs.opumbrowser.main.ColorUtil.lighterColor
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.findScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.valueKeys
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.putValue
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import android.speech.tts.TextToSpeech
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.data.DataTrans
import android.webkit.MimeTypeMap
import ch.opumlabs.opumbrowser.script.WebViewXmlHttpRequest
import android.util.Base64
import android.webkit.URLUtil
import java.lang.Exception
import java.lang.StringBuilder
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.dialog.setReadHtml

/**
 * [page]: the page this bridge object was added to. Userscript calls only work for scripts that run there, and the
 * calls act on this page, not on whatever tab is in front (2026-12-17 review).
 */
class BrowserJsInterface(val wa: WebViewActivity, private val page: WebNestView? = null) {
    var url: String? = null

    /**
     * The page this bridge belongs to is the one in front. The bridge is a property of its page's window, so a page
     * can find it; calls that act on the tab in front (dialogs, bars, the focused page's state) are dropped when they
     * come from a background tab or the other half of a split.
     */
    private fun inFront(): Boolean = page != null && page === wa.currentPage

    /**
     * The call carries this page's token ([WebNestView.bridgeToken]): [PageSecret.rewrite] puts it as the first value
     * into the app's own calls of the methods in its token list. A page that only found the bridge does not know it.
     * This raises the bar, it is not a wall: a page that wraps the bridge or addEventListener before our scripts run
     * can still catch the token.
     */
    private fun tokenOk(token: String?): Boolean {
        val own = page?.bridgeToken ?: return false
        return token == own
    }

    private fun initTtsTask(text: String?) {
        val webViewActivity = wa
        var speechText = text
        if (!TtsSettings.ttsMode.value || webViewActivity.speechState.pageSpeechBlocked || webViewActivity.isPaused || webViewActivity.videoFrame != null || speechText.isNullOrEmpty()
        ) {
            return
        }
        webViewActivity.speechState.pageSpeechBlocked = true
        webViewActivity.initTts()
        if (webViewActivity.speech.tts == null) {
            webViewActivity.speechState.pageSpeechBlocked = false
            return
        }
        webViewActivity.speechState.ttsSpeaking = true
        try {
            val maxSpeechInputLength = TextToSpeech.getMaxSpeechInputLength()
            if (speechText.length > maxSpeechInputLength) {
                speechText = speechText.substring(0, maxSpeechInputLength)
            }
            webViewActivity.speech.stop()
            // a dead engine is made again once; when it still does not speak, the browser says so (2026-11-26)
            if (webViewActivity.speech.speak(
                    webViewActivity.appContext, speechText,
                    prepare = { webViewActivity.applyTtsLanguage() },
                    onFailed = { webViewActivity.ttsFailed() },
                )
            ) {
                webViewActivity.updateTtsPanel(true, true)
            }
        } catch (_: Exception) {
            webViewActivity.speechState.pageSpeechBlocked = false
            webViewActivity.speechState.ttsSpeaking = false
        }
    }

    private fun stopBackgroundPlayTask(): Runnable {
        return Runnable {
            val webViewActivity = wa
            val addedPlaySrc = webViewActivity.bridgeState.addedPlaySrc
            val backPlayPaused = webViewActivity.bridgeState.backPlayPaused
            val backPlayAudio = webViewActivity.bridgeState.backPlayAudio
            webViewActivity.bridgeState.addedPlaySrc = null
            if ("undefined" == addedPlaySrc) {
                webViewActivity.bridgeState.backPlaySrc = null
            } else {
                webViewActivity.bridgeState.backPlaySrc = addedPlaySrc
            }
            webViewActivity.bridgeState.backPlayIsPaused = backPlayPaused
            val backPlayOn = webViewActivity.videoState.backPlayOn
            if (backPlayOn && backPlayOn && webViewActivity.currentPage != null) {
                if (!(if (backPlayAudio || webViewActivity.pageState.pageHost.isNullOrEmpty() || !(webViewActivity.pageState.pageHost.orEmpty().endsWith(
                            "soundcloud.com"
                        ) || webViewActivity.pageState.pageHost.orEmpty().endsWith("promodj.com") || webViewActivity.pageState.pageHost.orEmpty().endsWith(
                            "radiorecord.ru"
                        ))
                    ) backPlayAudio else true)
                ) {
                    webViewActivity.stopBackgroundPlay(false, false)
                } else {
                    webViewActivity.bridgeState.backPlayAudioOnly = backPlayAudio
                    addShortcut(webViewActivity.appContext, webViewActivity.currentPage, webViewActivity.bridgeState.backPlayIsPaused, backPlayAudio)
                }
            }
        }
    }

    private fun addShortcut() {
        val webViewActivity = wa
        val pausedSrc = webViewActivity.bridgeState.pausedSrc
        val videoPaused = webViewActivity.bridgeState.videoPaused
        webViewActivity.bridgeState.pausedSrc = null
        if ("undefined" == pausedSrc) {
            webViewActivity.bridgeState.backPlaySrc = null
        } else {
            webViewActivity.bridgeState.backPlaySrc = pausedSrc
        }
        webViewActivity.bridgeState.backPlayIsPaused = videoPaused
        if (webViewActivity.videoState.backPlayOn) {
            addShortcut(webViewActivity.appContext, webViewActivity.currentPage, videoPaused, true)
        }
    }

    private fun openBlobDialog(blobUrl: String?, blobDisposition: String?, blobMime: String?, blobLength: Long) {
        val webViewActivity = wa
        webViewActivity.pageState.downloadFromBlob = true
        webViewActivity.openDownloadDialog(blobUrl, blobDisposition, blobMime, blobLength, 38, null)
    }

    private fun closeDownBlobDialog() {
        val webViewActivity = wa
        webViewActivity.closeDownBlobDialog()
        webViewActivity.requestOpenTypeDialog(0L, 4, null, null, 0)
    }

    private fun resetMediaTask() {
        val webViewActivity = wa
        val vidDetKind = webViewActivity.bridgeState.vidDetKind
        val currentPage = webViewActivity.currentPage
        if (currentPage == null) {
            return
        }
        if (vidDetKind == 1) {
            currentPage.media.resetMedia(null)
            webViewActivity.pageVideo.findPageVideos("pub_dummy", null, null, null)
        } else if (vidDetKind != 2) {
            webViewActivity.pageVideo.findPageVideos("vid_dummy", null, null, null)
        } else {
            currentPage.media.resetMedia(null)
            webViewActivity.pageVideo.findPageVideos("pgf_dummy", null, null, null)
        }
    }

    private fun openNextPageUrl(snsUrl: String?) {
        val webViewActivity = wa
        val nextUrl = nextPageUrl(snsUrl)
        if (nextUrl.isNullOrEmpty()) {
            showToast(webViewActivity, AppR.string.no_down_video)
        } else {
            webViewActivity.pageState.externalDownload = true
            webViewActivity.openDownloadDialog(nextUrl, null, "video/*", 0L, 5, null)
        }
    }

    inner class AddBlockCountTask(private val cls: String?) : Runnable {
        /** Hides the elements of the class name the page reported ([class*="x"],[data-role*="x"]) on this page. */
        override fun run() {
            val activity = wa
            if (cls.isNullOrEmpty()) {
                return
            }
            // hide the reported class on this page right away (the old engine also saved it per host in DbAdsCmd)
            val selector = "[class*=\"" + cls + "\"],[data-role*=\"" + cls + "\"]"
            evalJs(
                page,
                "(function(){var s=document.createElement('style');s.textContent='" + selector.replace("'", "\\'") +
                    "{display:none !important;}';(document.head||document.documentElement).appendChild(s);})();",
                true,
            )
            activity.addBlockCount(1, false)
        }
    }

    inner class ClearFndTagTask : Runnable {
        /**
         * Google ad tags the old engine's tag finder reported (`android.onFndTag`). The finder was only injected by the
         * old engine (removed with the uBlock Origin migration), so this only clears the reported values.
         */
        override fun run() {
            val webViewActivity = wa
        }
    }

    inner class HasLanguagesTask : Runnable {

        private fun longPressJs() {
            val webViewActivity = wa
            val transResult = webViewActivity.translateState.transResult
            webViewActivity.translateState.transResult = null
            evalLongPressJs(webViewActivity.currentPage, transResult)
            val activity = wa
            val context = activity.appContext
            if (context != null && !DataTrans.instance(context).hasLanguages()) {
                injectTransJs(activity.currentPage)
            }
            val act = wa
            if (act.translateState.transBannerClass.isNullOrEmpty()) {
                PageScripts.checkTransClassJs(act.currentPage)
            }
        }

        private fun checkLanguages() {
            val webViewActivity = wa
            val context = webViewActivity.appContext
            if (context != null && !DataTrans.instance(context).hasLanguages()) {
                injectTransJs(webViewActivity.currentPage)
            }
            val activity = wa
            if (activity.translateState.transBannerClass.isNullOrEmpty()) {
                PageScripts.checkTransClassJs(activity.currentPage)
            }
        }

        override fun run() {
            val webViewActivity = wa
            webViewActivity.pageBars.updateTransIcon(false)
            if (webViewActivity.translateState.transState == TranslateState.DETECTING) {
                return
            }
            val transText = webViewActivity.translateState.transText
            webViewActivity.translateState.transText = null
            if (!transText.isNullOrEmpty()) {
                webViewActivity.translateState.transResult = transText
                webViewActivity.runInBackground(Runnable { longPressJs() })
            } else {
                val page: WebNestView? = if (!AlbumSettings.transPick.value.isNullOrEmpty()) webViewActivity.currentPage else null
                if (!AlbumSettings.transPick.value.isNullOrEmpty() && page != null) {
                    page.evaluateJavascript(
                        "document.cookie",
                        transCodeResult(webViewActivity)
                    )
                }
                webViewActivity.runInBackground(Runnable { checkLanguages() })
            }
        }
    }

    private fun openLoadDialog(comicMode: Int) {
        val webViewActivity = wa
        webViewActivity.openLoadDialog(comicMode)
    }

    inner class ExtractImagesTask(private val loadHtml: String?) : Runnable {
        override fun run() {
            WebLoadTask.instance().extractImages(loadHtml)
        }
    }

    private fun videoInfo() {
        val webViewActivity = wa
        val vidHasVideo = webViewActivity.bridgeState.vidHasVideo
        val vidPaused = webViewActivity.bridgeState.vidPaused
        val vidDuration = webViewActivity.bridgeState.vidDuration
        webViewActivity.bridgeState.vidDuration = null
        webViewActivity.videoFrame?.onVideoInfo(vidHasVideo, vidPaused, vidDuration)
    }

    private fun addTabPlain() {
        val url = this.url
        this.url = null
        val webViewActivity = wa
        webViewActivity.addTabPlain(null, url, true, null)
    }

    private fun openFansDownload(fansVideoUrl: String?) {
        val webViewActivity = wa
        if (fansVideoUrl.isNullOrEmpty()) {
            showToast(webViewActivity, AppR.string.no_down_video)
            return
        }
        webViewActivity.pageState.downloadItems = null
        webViewActivity.bridgeState.downloadFromBridge = true
        webViewActivity.openDownloadDialog(fansVideoUrl, null, "video/*", 0L, 5, null)
    }

    @JavascriptInterface
    fun onBlobDown(token: String?, url: String?, disposition: String?, mime: String?, length: Long) {
        // blob_download.js hands over the blob: link it made, or the network address when the fetch failed
        if (!tokenOk(token) || !inFront() || url == null || !(url.startsWith("blob:") || URLUtil.isNetworkUrl(url))) return
        val webViewActivity = wa
        // the values go to the task itself: kept in shared fields, two calls close together overwrote each other
        // (2026-12-17 review), here and in the other bridge calls below
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post { openBlobDialog(url, disposition, mime, length) }
    }

    @JavascriptInterface
    fun onBlobRead(dataText: String?, index: Int, total: Int, size: Int) {
        val webViewActivity = wa
        if (inFront() && webViewActivity.dialogsState.downBlobDialog != null) {
            if (!dataText.isNullOrEmpty()) {
                webViewActivity.dialogsState.downBlobDialog?.onChunk(index, total, size, dataText)
                return
            }
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { closeDownBlobDialog() }
        }
    }

    @JavascriptInterface
    fun onComicDet(navMode: Int) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.runInBackground { comicNavScript(webViewActivity, navMode = navMode) }
    }

    @JavascriptInterface
    fun onComicView(comicMode: Int) {
        val webViewActivity = wa
        if (inFront()) {
            val webBody = webViewActivity.pageState.webBody ?: return
            webBody.post { openLoadDialog(comicMode) }
        }
    }

    /**
     * On the main thread: this bridge's page is in front and shows the site the browser has for the page in front
     * (not a page that is just being left for another site).
     */
    private fun onOwnSite(): Boolean {
        val own = page ?: return false
        return own === wa.currentPage && UrlUtil.hostOfUrl(own.realUrl, true) == wa.pageState.pageHost
    }

    @JavascriptInterface
    fun onDocHtml(token: String?, html: String?) {
        if (html.isNullOrEmpty() || !tokenOk(token) || !inFront()) {
            return
        }
        val webViewActivity = wa
        val body = webViewActivity.pageState.webBody ?: return
        // the html is shown under the page's address: only the page's own, while it still shows that site
        body.post { if (onOwnSite()) applyPendingDocFind(webViewActivity, findText = html) }
    }

    @JavascriptInterface
    fun onFaceDet(token: String?, json: String?, faceKind: Int) {
        if (!tokenOk(token) || !inFront()) return
        val jsonEmpty = json.isNullOrEmpty()
        val webViewActivity = wa
        if (!jsonEmpty) {
            webViewActivity.runInBackground(Runnable { parseVideoJson(json, faceKind) })
        } else {
            val handler = webViewActivity.mainHandler ?: return
            handler.post { faceNoVideoToast() }
        }
    }

    @JavascriptInterface
    fun onFansDet(token: String?, html: String?, poster: String?, mode: Int) {
        if (!tokenOk(token) || !inFront()) return
        val isIframe = "iframe" == poster
        val webViewActivity = wa
        if (!isIframe) {
            webViewActivity.runInBackground(JsDownloadDialogTask(this@BrowserJsInterface, html, poster, mode))
            return
        }
        // a video address to download: network addresses only
        if (!html.isNullOrEmpty() && !URLUtil.isNetworkUrl(html)) return
        val handler = webViewActivity.mainHandler ?: return
        handler.post { openFansDownload(html) }
    }

    @JavascriptInterface
    fun onFndTag(fndTagIds: String?, fndTagJson: String?) {
        if (fndTagIds.isNullOrEmpty() || fndTagJson.isNullOrEmpty()) {
            return
        }
        val webViewActivity = wa
        webViewActivity.runInBackground(ClearFndTagTask())
    }

    @JavascriptInterface
    fun onHamTag(lastHamTag: String?) {
        // a class name only: it goes into a script string and a CSS selector (AddBlockCountTask), and the page chooses it
        if (lastHamTag.isNullOrEmpty() || lastHamTag.length > 100 || !lastHamTag.all { (it.isLetterOrDigit() && it.code < 128) || it == '-' || it == '_' }) {
            return
        }
        val webViewActivity = wa
        if (!inFront() || lastHamTag == webViewActivity.bridgeState.lastHamTag) {
            return
        }
        webViewActivity.bridgeState.lastHamTag = lastHamTag
        webViewActivity.runInBackground(AddBlockCountTask(lastHamTag))
    }

    /** A tap on a highlight's mark (HighlightJs); the browser checks it belongs to the open page. */
    @JavascriptInterface
    fun onHighlightTap(id: String?) {
        if (!inFront()) return
        wa.mainHandler?.post { wa.highlightTapped(id) }
    }

    @JavascriptInterface
    fun onJsResult(callback: String?, result: String?) {
        if (callback.isNullOrEmpty() || !inFront()) {
            return
        }
        val isRedditCheck = callback == "onCheckReddit"
        val webViewActivity = wa
        if (isRedditCheck) {
            if (("1" != result) || webViewActivity.currentPage == null) return
            val webBody = webViewActivity.pageState.webBody ?: return
            webBody.post(WebAppInterfaceTask(webViewActivity))
            return
        }
        var autoTransPending = false
        if (callback == "onCheckPass") {
            if ("1" == result) {
                webViewActivity.securityState.loginFormChecked = true
                webViewActivity.runInBackground(Runnable { checkSiteLock(webViewActivity) })
                return
            } else {
                webViewActivity.securityState.lockCheckedHost = null
                webViewActivity.securityState.siteLockCheckPending = false
                return
            }
        }
        if (callback == "onCheckLang") {
            if ("0" == result) {
                webViewActivity.translateState.langCheckRunning = false
                webViewActivity.checkPageLanguage(false)
                return
            } else {
                webViewActivity.runInBackground { autoTranslateCheck(webViewActivity, title = result) }
                return
            }
        }
        if (callback == "onTransUser") {
            if ("1" != result) {
                webViewActivity.runInBackground(TransScriptTask(webViewActivity, "2" == result))
                return
            }
            webViewActivity.translateState.blocked()
            webViewActivity.translateState.transLangCode = null
            webViewActivity.translateState.transText = null
            if (webViewActivity.currentPage == null) return
            val webBody = webViewActivity.pageState.webBody ?: return
            webBody.post(CheckTransTask(webViewActivity))
            return
        }
        if (callback == "onTransExist") {
            val transExists = "2" == result
            val autoTransPendingNow = webViewActivity.translateState.autoTransPending
            if (AlbumSettings.transMode.value == 0) {
                webViewActivity.translateState.autoTransPending = false
            } else {
                autoTransPending = transExists || !webViewActivity.translateState.pageInTransLang
                webViewActivity.translateState.autoTransPending = autoTransPending
            }
            if (autoTransPendingNow != autoTransPending) {
                webViewActivity.postTransIconUpdate()
            }
            if (!transExists && !webViewActivity.translateState.transRequested) {
                if (webViewActivity.translateState.pageInTransLang) {
                    return
                }
                val transMode = AlbumSettings.transMode.value
                if (transMode != 1 && transMode != 2) {
                    return
                }
            }
            webViewActivity.translateState.transText = AlbumSettings.transPick.value
            webViewActivity.runInBackground(TransScriptTask(webViewActivity, transExists))
            return
        }
        if (callback == "onTransList") {
            if (webViewActivity.currentPage == null || result.isNullOrEmpty()) {
                return
            }
            webViewActivity.runInBackground(parseTransResultTask(webViewActivity, html = result))
            return
        }
        if (callback != "onTransClass") {
            if (callback == "onActionTrans") {
                webViewActivity.webCoord?.let { webCoord ->
                    webCoord.post { showTransResult(webViewActivity, transText = result) }
                    return
                }
                return
            }
            return
        }
        if (webViewActivity.currentPage != null) {
            if ("0" == result) {
                webViewActivity.translateState.transBannerClass = "-"
                return
            }
            if (result.isNullOrEmpty()) {
                webViewActivity.translateState.transBannerClass = "-"
            } else if (webViewActivity.translateState.transBannerClass.isNullOrEmpty()) {
                webViewActivity.runInBackground(langPrefixTask(webViewActivity, html = result))
            }
        }
    }

    @JavascriptInterface
    fun onLoadHtml(loadHtml: String?) {
        if (!inFront()) return
        val webViewActivity = wa
        val webBody = webViewActivity.pageState.webBody ?: return
        webBody.post(ExtractImagesTask(loadHtml))
    }

    @JavascriptInterface
    fun onLongPars2(html: String?) {
        val webViewActivity = wa
        if (inFront() && webViewActivity.areaState.areaPicker == null && webViewActivity.videoFrame == null && webViewActivity.longPressState.longPressImage.isNullOrEmpty() && webViewActivity.videoFrame == null
        ) {
            webViewActivity.runInBackground(LongPressInspect(webViewActivity, html = html))
        }
    }

    @JavascriptInterface
    fun onLongParse() {
        val webViewActivity = wa
        if (inFront() && webViewActivity.areaState.areaPicker == null && webViewActivity.videoFrame == null && !webViewActivity.bridgeState.longParseDone && webViewActivity.longPressState.longPressImage.isNullOrEmpty() && webViewActivity.videoFrame == null
        ) {
            webViewActivity.bridgeState.longParseDone = true
            webViewActivity.runInBackground(Runnable { clearLongPressScript(webViewActivity) })
        }
    }

    @JavascriptInterface
    fun onObserDet(token: String?, transLangCode: String?, transReady: Int) {
        // it can set the translation language: only from our translate watcher in the page in front
        if (!tokenOk(token) || !inFront()) return
        val webViewActivity = wa
        if (transReady == 0) {
            webViewActivity.translateState.detecting()
        } else {
            webViewActivity.translateState.detected(transReady == 2)
            webViewActivity.translateState.transLangCode = transLangCode
            if (AlbumSettings.transPick.value.isNullOrEmpty()) {
                AlbumSettings.editLocal { set(AlbumSettings.transPick, transLangCode) }
                AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                PrefAlbum.saveTrans(webViewActivity.appContext)
            }
            if (sameObject(webViewActivity.translateState.transText, transLangCode)) {
                webViewActivity.translateState.transText = null
            }
        }
        if (AlbumSettings.transMode.value != 0) {
            webViewActivity.translateState.autoTransPending = true
        }
        webViewActivity.translateState.transMsgPending = false
        val handler = webViewActivity.mainHandler ?: return
        handler.post(HasLanguagesTask())
    }

    @JavascriptInterface
    fun onPageState(pageState: Int) {
        page?.setPageState(pageState)
    }

    @JavascriptInterface
    fun onPassClick() {
        // a login is being sent: OPUM's manager offers to save it, Android's autofill must not as well
        if (!inFront()) return
        val webViewActivity = wa
        if (PassManager.builtIn) webViewActivity.runOnUiThread { PassManager.cancelAutofill(webViewActivity) }
    }

    /** A form with an address was sent (AddressFill): offer to save it. */
    @JavascriptInterface
    fun onAddrResult(token: String?, json: String?) {
        if (json == null || json.length > 4000 || !tokenOk(token) || !inFront()) return
        val webViewActivity = wa
        webViewActivity.runOnUiThread {
            if (!onOwnSite()) return@runOnUiThread
            if (PassManager.builtIn) PassManager.cancelAutofill(webViewActivity)
            webViewActivity.offerAddressSave(json)
        }
    }

    /** The user tapped into a field of an address form (AddressFill): offer the fill bar. */
    @JavascriptInterface
    fun onAddrFocus() {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.runOnUiThread { webViewActivity.offerAddressFill() }
    }

    @JavascriptInterface
    fun onPassResult(token: String?, savePassUser: String?, savePassWord: String?) {
        if (savePassUser == null || savePassUser.length < 3 || savePassWord == null || savePassWord.length < 8 || savePassUser == savePassWord) {
            return
        }
        if (!tokenOk(token) || !inFront()) return
        val webViewActivity = wa
        // a login is offered for saving only for the site the calling page shows, while it is the page in front
        webViewActivity.runOnUiThread {
            if (!onOwnSite()) return@runOnUiThread
            webViewActivity.securityState.loginFormChecked = true
            webViewActivity.securityState.savePassHost = webViewActivity.pageState.pageHost
            webViewActivity.securityState.savePassUser = savePassUser
            webViewActivity.securityState.savePassWord = savePassWord
            webViewActivity.securityState.savePassUrl = webViewActivity.pageState.pageUrl
        }
    }

    @JavascriptInterface
    fun onPhPstDet(poster: String?, poster2Url: String?, match: String?) {
        val webViewActivity = wa
        if (!inFront()) {
            return
        }
        webViewActivity.runInBackground { notePhVideoSourceTask(poster, poster2Url, match) }
    }

    @JavascriptInterface
    fun onPstDet(match: String?, poster: String?, poster2Url: String?) {
        val webViewActivity = wa
        if (!inFront()) {
            return
        }
        webViewActivity.runInBackground { noteVideoSourceTask(match, poster, poster2Url) }
    }

    @JavascriptInterface
    fun onRateDet(token: String?, playbackRate: kotlin.Float) {
        // it changes the saved video speed: only from our script in the page in front, and only a real speed
        if (!tokenOk(token) || !inFront() || !(playbackRate >= 0.0625f && playbackRate <= 16f)) return
        val rateDiff = (ZtwoSettings.youSpeedRate.value).compareTo(playbackRate)
        val webViewActivity = wa
        if (rateDiff != 0) {
            if (webViewActivity.isSameRatePage()) {
                ZtwoSettings.editLocal { set(ZtwoSettings.youSpeedRate, playbackRate) }
                putSpeedRate(webViewActivity.appContext, playbackRate)
            }
        }
        webViewActivity.dialogsState.setRateDialog?.selectCurrent()
    }

    @JavascriptInterface
    fun onRateGet(token: String?, playbackRate: kotlin.Float) {
        if (!tokenOk(token) || !inFront() || !(playbackRate >= 0.0625f && playbackRate <= 16f)) return
        val webViewActivity = wa
        if (webViewActivity.dialogsState.setRateDialog != null) {
            if ((ZtwoSettings.youSpeedRate.value).compareTo(playbackRate) != 0) {
                ZtwoSettings.editLocal { set(ZtwoSettings.youSpeedRate, playbackRate) }
                putSpeedRate(webViewActivity.appContext, playbackRate)
            }
            webViewActivity.dialogsState.setRateDialog?.selectCurrent()
        }
    }

    @JavascriptInterface
    fun onReadHtml(innerHTML: String?) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.dialogsState.viewReadDialog?.setReadHtml(innerHTML)
    }

    @JavascriptInterface
    fun onSlideDet() {
        if (!inFront()) return
        wa.barsState.resetIcons = true
    }

    @JavascriptInterface
    fun onSnsDet(token: String?, snsUrl: String?, snsType: Int) {
        // types 1 and 2 open a download for the address: network (or the video's blob:) addresses only
        if (!tokenOk(token) || !inFront()) return
        if ((snsType == 1 || snsType == 2) && !snsUrl.isNullOrEmpty() && !URLUtil.isNetworkUrl(snsUrl) && !snsUrl.startsWith("blob:")) return
        val webViewActivity = wa
        if (snsType == 1) {
            webViewActivity.mainHandler?.let { handler ->
                handler.post { openSnsUrl(snsUrl) }
                return
            }
            return
        }
        if (snsType == 2) {
            webViewActivity.mainHandler?.let { handler ->
                handler.post { openNextPageUrl(snsUrl) }
                return
            }
            return
        }
        if (snsType == 3) {
            webViewActivity.runInBackground(youTubeImageTask(snsUrl))
            return
        }
        if (snsType == 4) {
            if (!URLUtil.isNetworkUrl(snsUrl) || snsUrl == webViewActivity.bridgeState.lastSnsUrl) {
                return
            }
            webViewActivity.bridgeState.lastSnsUrl = snsUrl
            webViewActivity.runInBackground(Runnable { findSnsVideos(snsUrl) })
            return
        }
        if (!snsUrl.isNullOrEmpty()) {
            webViewActivity.runInBackground(Runnable { parseSnsVideoJson(snsUrl) })
        } else {
            val handler = webViewActivity.mainHandler ?: return
            handler.post { snsNoVideoToast() }
        }
    }

    @JavascriptInterface
    fun onTextDet(token: String?, speechText: String?) {
        if (TtsSettings.ttsMode.value && tokenOk(token) && inFront()) {
            val webViewActivity = wa
            if (webViewActivity.speechState.pageSpeechBlocked || webViewActivity.isPaused || webViewActivity.videoFrame != null) {
                return
            }
            val dialogViewRead = webViewActivity.dialogsState.viewReadDialog
            if ((dialogViewRead == null || !dialogViewRead.aloud.speaking) && !speechText.isNullOrEmpty()) {
                webViewActivity.runInBackground { initTtsTask(speechText) }
            }
        }
    }

    @JavascriptInterface
    fun onThemeDet(part: String?, color: String?) {
        val partColor = parseColorSafe(part)
        if (partColor != -1) {
            val webViewActivity = wa
            if (webViewActivity.tabsState.currentFrame == null || webViewActivity.currentPage == null || page == null) {
                return
            }
            // the tab number comes from the page: the colour goes only to this bridge's own page
            val tab = webViewActivity.tabItemAt(partColor)
            val webNestFrame: WebNestFrame? = if (tab != null) tab.webFrame else null
            if (tab != null && webNestFrame != null && webNestFrame == webViewActivity.tabsState.currentFrame) {
                if (page !== webViewActivity.currentPage) return
                val themeColor = parseColorText(color)
                if (webViewActivity.pageBars.barColorsChanged(themeColor)) {
                    webViewActivity.bridgeState.pageBarColor = themeColor
                    val lighterTheme = lighterColor(themeColor)
                    webViewActivity.currentPage?.setBarColors(webViewActivity.bridgeState.pageBarColor, lighterTheme)
                    webViewActivity.mainHandler?.let { handler ->
                        handler.post(applyPageBarColor(webViewActivity, barColorSource = lighterTheme))
                        return
                    }
                    return
                }
                return
            }
            if (tab == null || tab.webFrame == null) {
                return
            }
            val parsedColor = parseColorText(color)
            val lightColor = lighterColor(parsedColor)
            val webFrame = tab.webFrame
            (webFrame?.pageItemAt(webFrame.currentPageIndex))?.let { pageItem ->
                if (pageItem.webNestView === page) page.setBarColors(parsedColor, lightColor)
            }
        }
    }

    /** A userscript call: the guard value matches and the named script runs on this page's current site. */
    private fun scriptMay(scriptName: String?, scriptNamespace: String?, cacheUrl: String?): Boolean =
        wa.isScriptHost(cacheUrl) && page?.scriptsRun?.mayUse(scriptName, scriptNamespace) == true

    @JavascriptInterface
    fun onUsDeleteValue(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, key: String?) {
        val webViewActivity = wa
        try {
            if (scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                val context = webViewActivity.appContext
                val dbBookScript = DbBookScript.cached
                if (scriptName.isNullOrEmpty() || scriptNamespace.isNullOrEmpty() || key.isNullOrEmpty()) {
                    return
                }
                DbUtil.deleteWhere(
                    DbBookScript.get(context).writableDatabase,
                    "DbBookScript_table_value",
                    "_name=? AND _namespace=? AND _key=?",
                    arrayOf<String?>(scriptName, scriptNamespace, key)
                )
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onUsDeleteValue", e)
        }
    }

    @JavascriptInterface
    fun onUsGetResourceText(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, resourceName: String?): String {
        val webViewActivity = wa
        try {
            if (!scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                return ""
            }
            val script = findScript(webViewActivity.appContext, scriptName, scriptNamespace) ?: return ""
            for (scriptResource in script.resourceList.orEmpty()) {
                val data = scriptResource?.data
                if (scriptResource?.name == resourceName && data != null) {
                    return kotlin.text.String(data, charset("UTF-8"))
                }
            }
            return ""
        } catch (_: Exception) {
            return ""
        }
    }

    @JavascriptInterface
    fun onUsGetResourceURL(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, resourceName: String?): String {
        val webViewActivity = wa
        try {
            if (!scriptMay(scriptName, scriptNamespace, cacheUrl)) return ""
            val script = findScript(webViewActivity.appContext, scriptName, scriptNamespace) ?: return ""
            for (scriptResource in script.resourceList.orEmpty()) {
                if (scriptResource != null && scriptResource.name == resourceName) {
                    val fileExtensionFromUrl =
                        MimeTypeMap.getFileExtensionFromUrl(scriptResource.url)
                    val sb = StringBuilder("data:").append(if (fileExtensionFromUrl.isNullOrEmpty()) "application/octet-stream" else MimeTypeMap.getSingleton()
                            .getMimeTypeFromExtension(fileExtensionFromUrl)).append(";base64,")
                    sb.append(Base64.encodeToString(scriptResource.data, 0))
                    return sb.toString()
                }
            }
            return ""
        } catch (_: Exception) {
            return ""
        }
    }

    @JavascriptInterface
    fun onUsGetValue(
        scriptName: String?,
        scriptNamespace: String?,
        cacheUrl: String?,
        key: String?,
        defaultValue: String?
    ): String? {
        val webViewActivity = wa
        try {
            if (!scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                return defaultValue
            }
            return getValue(webViewActivity.appContext, scriptName, scriptNamespace, key) ?: defaultValue
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onUsGetValue", e)
        }
        return null
    }

    @JavascriptInterface
    fun onUsListValues(scriptName: String?, scriptNamespace: String?, cacheUrl: String?): String {
        val webViewActivity = wa
        try {
            if (!scriptMay(scriptName, scriptNamespace, cacheUrl)) return ""
            val keys = valueKeys(webViewActivity.appContext, scriptName, scriptNamespace) ?: return ""
            if (keys.isEmpty()) return ""
            var sb: StringBuilder? = null
            for (key in keys) {
                if (sb == null) {
                    sb = StringBuilder()
                } else {
                    sb.append(",")
                }
                sb.append(key)
            }
            return if (sb != null) sb.toString() else ""
        } catch (_: Exception) {
            return ""
        }
    }

    @JavascriptInterface
    fun onUsLog(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, message: String?) {
    }

    @JavascriptInterface
    fun onUsOpenInTab(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, url: String?) {
        val webViewActivity = wa
        try {
            if (url.isNullOrEmpty()) {
                return
            }
            if (scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                this.url = url
                webViewActivity.webCoord?.post { addTabPlain() }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onUsOpenInTab", e)
        }
    }

    @JavascriptInterface
    fun onUsSetClipboard(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, dataText: String?) {
        val webViewActivity = wa
        try {
            if (dataText.isNullOrEmpty()) {
                return
            }
            if (scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                copyTextToast(webViewActivity, AppR.string.copied_clipboard, "Copied data", dataText)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onUsSetClipboard", e)
        }
    }

    @JavascriptInterface
    fun onUsSetValue(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, key: String?, valueText: String?) {
        val webViewActivity = wa
        try {
            if (scriptMay(scriptName, scriptNamespace, cacheUrl)) {
                putValue(webViewActivity.appContext, scriptName, scriptNamespace, key, valueText)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onUsSetValue", e)
        }
    }

    @JavascriptInterface
    fun onUsXmlHttpRequest(scriptName: String?, scriptNamespace: String?, cacheUrl: String?, details: String?): String {
        val webViewActivity = wa
        try {
            // the request answers on this page; the local-network rule needs its site, known for the page in front
            return if (scriptMay(scriptName, scriptNamespace, cacheUrl)) WebViewXmlHttpRequest(
                webViewActivity.appContext,
                page,
                details
            ).also { it.pageHost = if (inFront()) webViewActivity.pageState.pageHost else null }.send().toJson() else ""
        } catch (_: Exception) {
            return ""
        }
    }

    @JavascriptInterface
    fun onVidDe2(url: String?, poster: String?) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.runInBackground(Runnable { findPageVideos(url, poster) })
    }

    @JavascriptInterface
    fun onVidDe3(text: String?, kind: Int) {
        if (!inFront()) return
        val textEmpty = text.isNullOrEmpty()
        val webViewActivity = wa
        if (!textEmpty) {
            webViewActivity.runInBackground(Runnable { parseMediaDefinitions(text, kind) })
        } else {
            val handler = webViewActivity.mainHandler ?: return
            handler.post { showEmptyVideoList() }
        }
    }

    @JavascriptInterface
    fun onVidDet(detKind: Int) {
        val webViewActivity = wa
        if (inFront() && sameObject(webViewActivity.bridgeState.snsFixUrl, webViewActivity.pageState.pageUrl)) {
            webViewActivity.bridgeState.snsFixUrl = null
            if (detKind == 1 || detKind == 2) {
                webViewActivity.bridgeState.videoQualitiesFound = true
            }
            webViewActivity.bridgeState.vidDetKind = detKind
            webViewActivity.runInBackground { resetMediaTask() }
        }
    }

    @JavascriptInterface
    fun onVidFound(hasVideo: Boolean, paused: Boolean, duration: String?) {
        val webViewActivity = wa
        if (inFront() && webViewActivity.videoFrame != null) {
            webViewActivity.bridgeState.vidHasVideo = hasVideo
            webViewActivity.bridgeState.vidPaused = paused
            webViewActivity.bridgeState.vidDuration = duration
            val handler = webViewActivity.mainHandler ?: return
            handler.post { videoInfo() }
        }
    }

    @JavascriptInterface
    fun onVidResult(event: String?, youConVal: String?) {
        if (!inFront()) return
        wa.videoFrame?.onVideoEvent(event, youConVal)
    }

    @JavascriptInterface
    fun onVidTime(position: String?, duration: String?) {
        if (!inFront()) return
        wa.videoFrame?.onSeekResult(position, duration)
    }

    @JavascriptInterface
    fun onVideoAddListener(playSrc: String?, paused: Boolean, audio: Boolean) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.bridgeState.addedPlaySrc = playSrc
        webViewActivity.bridgeState.backPlayPaused = paused
        webViewActivity.bridgeState.backPlayAudio = audio
        val handler = webViewActivity.mainHandler ?: return
        handler.post(stopBackgroundPlayTask())
    }

    @JavascriptInterface
    fun onVideoPaused(src: String?, flag: Boolean) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.bridgeState.pausedSrc = src
        webViewActivity.bridgeState.videoPaused = flag
        val handler = webViewActivity.mainHandler ?: return
        handler.post { addShortcut() }
    }

    @JavascriptInterface
    fun onViewHtml(href: String?, innerHTML: String?) {
        if (!inFront()) return
        val webViewActivity = wa
        webViewActivity.dialogsState.loadEmgDialog?.let { dialogLoadEmg ->
            val webNest = dialogLoadEmg.webNest
            if (webNest != null) {
                webNest.notifyHtml(href, innerHTML)
                return
            }
            return
        }
        val dialogLoadHmg = webViewActivity.dialogsState.loadHmgDialog
        if (dialogLoadHmg == null) return
        val page = dialogLoadHmg.webNest ?: return
        page.notifyHtml(href, innerHTML)
    }
}
