package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.AppActions
import android.view.View

import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlUtil.translateUrlFor
import ch.opumlabs.opumbrowser.main.MainUtil.hasVideoButton
import ch.opumlabs.opumbrowser.main.ScreenUtil.pipAspectRatio
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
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
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.main.MainActivity
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.view.MyWebSafe
import org.json.JSONObject
import android.widget.FrameLayout
import android.content.Intent
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.web.WebVideoPip
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.main.MainUtil.SizeItem
import android.app.PendingIntent
import android.app.RemoteAction
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import ch.opumlabs.opumbrowser.R
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData

class WebVideoPip(context: Context) : FrameLayout(context) {
    var hostActivity: MainActivity? = null
    var appContext: Context? = null
    var layoutRtl: Boolean = false
    var parentBody: ViewGroup? = null
    var loadCover: LoadCover? = null
    var eventReceiver: EventReceiver? = null
    var pageUrl: String? = null
    var coverTime: Long = 0
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var urlLoading: Boolean = false
    var videoId: String? = null
    var coverShown: Boolean = false
    var playState: Int = 0
    var youSizeSet: Boolean = false
    var pipWidth: Int = 0
    var pipHeight: Int = 0
    var sizeRequested: Boolean = false
    var resumePos: Long = 0
    var transUrl: String? = null
    var playerHtml: String? = null
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null

    fun attachWeb() {
        val mainActivity = hostActivity ?: return
        val webSafe = MyWebSafe(mainActivity)
        MainApp.resumeWebTimers(appContext, webSafe)
        webSafe.setBackgroundColor(0xFF000000.toInt())
        addView(webSafe, -1, -1)
        val coverView =
            LoadCover(mainActivity, -1, dpToPx(mainActivity, 2.0f).toInt(), MainApp.dp24)
        coverView.setBackColor(0xA1000000.toInt())
        coverView.setBackgroundColor(0xFF000000.toInt())
        coverView.setVisibility(View.GONE)
        addView(coverView, -1, -1)
        this.webSafe = webSafe
        loadCover = coverView
        post { registerReceiver() }
    }

    private fun applyYouSizeNow() {
        applyYouSize()
        sizeRequested = false
    }

    private fun updatePipParamsNow() {
        updatePipParams()
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = false
            webSafe.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = true
            webSafe.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun hideCoverTask(): Runnable {
        return Runnable {
            if (hostActivity == null) {
                return@Runnable
            }
            if (coverShown) {
                coverShown = false
                this.loadCover?.let { loadCover ->
                    coverTime = 0L
                    loadCover.hideCover(true)
                }
            }
            val mainActivity = hostActivity
            val playError = R.string.play_error
            showToast(mainActivity, playError)
        }
    }

    private fun coverTimeout() {
        if (hostActivity == null || coverTime == 0L || System.currentTimeMillis() - coverTime < 5000) {
            return
        }
        coverTime = 0L
        val mainActivity = hostActivity
        val serverDelay = R.string.server_delay
        showToast(mainActivity, serverDelay)
    }

    private fun registerReceiver() {
        if (appContext == null) {
            return
        }
        val host = hostActivity
        if (host != null && eventReceiver == null) {
            val receiver = EventReceiver()
            eventReceiver = receiver
            val intentFilter = IntentFilter()
            intentFilter.addAction(AppActions.VIDEO_FRWD)
            intentFilter.addAction(AppActions.VIDEO_PLAY)
            intentFilter.addAction(AppActions.VIDEO_FFWD)
            intentFilter.addAction(AppActions.MUSIC_PAUSE)
            ContextCompat.registerReceiver(host, receiver, intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        post { applyWebSettingsNow() }
    }

    private fun applyWebSettingsNow() {
        applyWebSettings()
    }

    private fun loadPlayerTask(): Runnable {
        fun loadPlayerStep(): Runnable {
            fun showCoverStep(): Runnable {
                return Runnable {
                    if (this.webSafe != null) {
                        coverShown = true
                        playState = 0
                        if (loadCover != null) {
                            coverTime = System.currentTimeMillis()
                            loadCover?.showNow(true)
                            loadCover?.postDelayed(Runnable { coverTimeout() }, 5000L)
                        }
                        val mainActivity = hostActivity
                        if (mainActivity == null) {
                            return@Runnable
                        }
                        mainActivity.runInBackground(buildPlayerHtmlTask())
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    setWebSettin3(webSafe)
                    if (appContext == null) {
                        return@Runnable
                    }
                    post(showCoverStep())
                }
            }
        }
        return Runnable {
            this.webSafe?.let { webSafe ->
                setWebSettin2(webSafe)
                if (appContext == null) {
                    return@Runnable
                }
                post(loadPlayerStep())
            }
        }
    }

    private fun buildPlayerHtmlTask(): Runnable {
        fun loadPlayerHtml() {
            val transUrl = this.transUrl
            val playerHtml = this.playerHtml
            this.transUrl = null
            this.playerHtml = null
            val webSafe = this.webSafe ?: return
            StreamUtil.loadHtml(webSafe, transUrl, playerHtml)
        }
        return Runnable {
            this.transUrl = UrlUtil.translateUrlFor(pageUrl)
            this.playerHtml = (StringBuilder(("<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>html{background-color:black;}body{margin:0;}iframe{display:block;width:100vw;height:100vh;}</style></head><body><iframe id='ytplayer'type='text/html'src='https://www.youtube.com/embed/")).append(videoId).append("?autoplay=1&controls=0&origin=")).append(pageUrl).append("'frameborder='0'></iframe></body></html>").toString()
            if (appContext == null) {
                return@Runnable
            }
            post { loadPlayerHtml() }
        }
    }

    private fun youPaused() {
        if (playState != 0) return
        val webSafe = this.webSafe ?: return
        evalJsNow(
            webSafe,
            JsAssets.text("youtube_pip_watch"),
            true
        )
    }

    private fun seekResumeTask(): Runnable {
        fun seekResumeStep(): Runnable {
            fun checkPlayingStep(): Runnable {
                fun seekResumeNow() {
                    if (playState != 1) {
                        return
                    }
                    playState = 2
                    seekResume()
                }
                return Runnable {
                    val webSafe: MyWebSafe? = if (playState == 1) this.webSafe else null
                    if (playState == 1 && webSafe != null) {
                        evalJsNow(
                            webSafe,
                            "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.play();}})();",
                            false
                        )
                    }
                    if (appContext == null) {
                        return@Runnable
                    }
                    postDelayed(Runnable { seekResumeNow() }, 1000L)
                }
            }
            return Runnable {
                if (MainUtil.hasVideoButton() && (ZtwoSettings.youSpeedRate.value).compareTo(1.0f) != 0) {
                    if (playState == 1 && this.webSafe != null) {
                        evalJsNow(
                            this.webSafe,
                            "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.playbackRate=" + ZtwoSettings.youSpeedRate.value + ";}})();",
                            false
                        )
                    }
                }
                if (appContext == null) {
                    return@Runnable
                }
                postDelayed(checkPlayingStep(), 100L)
            }
        }
        return Runnable {
            val loop = VideoSettings.loop.value
            if (loop) {
                if (playState == 1 && this.webSafe != null) {
                    evalJsNow(
                        this.webSafe,
                        "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.loop=" + VideoSettings.loop.value + ";}})();",
                        false
                    )
                }
            }
            if (appContext == null) {
                return@Runnable
            }
            postDelayed(seekResumeStep(), 100L)
        }
    }

    internal inner class VideoReadyResumeTask : Runnable {

        private fun videoReadyStep() {
            onVideoReady()
        }

        override fun run() {
            val resumePos = this@WebVideoPip.resumePos
            this@WebVideoPip.resumePos = 0L
            if (resumePos > 0 && playState != 0 && webSafe != null) {
                evalJsNow(
                    webSafe,
                    StringBuilder(("(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){var dur=ele.duration;if(dur>0){var pos=")).append(resumePos).append(";if(pos<dur){ele.currentTime=pos;}}}})();").toString(),
                    false
                )
            }
            if (appContext == null) {
                return
            }
            postDelayed({ videoReadyStep() }, 100L)
        }
    }

    private fun videoReadyTask() {
        onVideoReady()
    }

    inner class EventReceiver : BroadcastReceiver() {

        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) {
                val action = intent.action
                val webVideoPip = this@WebVideoPip
                when (action) {
                    AppActions.MUSIC_PAUSE -> {
                        val playState = webVideoPip.playState
                        val webSafe: MyWebSafe? = if (playState != 0 && playState != 3) webVideoPip.webSafe else null
                        if (playState != 0 && playState != 3 && webSafe != null) {
                            evalJsNow(
                                webSafe,
                                "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.pause();}})();",
                                true
                            )
                            return
                        }
                    }

                    AppActions.VIDEO_FFWD -> {
                        val webSafe: MyWebSafe? = if (webVideoPip.playState != 0) webVideoPip.webSafe else null
                        if (webVideoPip.playState != 0 && webSafe != null) {
                            evalJsNow(
                                webSafe,
                                "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){var pos=ele.currentTime;if(pos+10<ele.duration){ele.currentTime=pos+10;}else{ele.currentTime=ele.duration;}}})();",
                                true
                            )
                            return
                        }
                    }

                    AppActions.VIDEO_FRWD -> {
                        val webSafe: MyWebSafe? = if (webVideoPip.playState != 0) webVideoPip.webSafe else null
                        if (webVideoPip.playState != 0 && webSafe != null) {
                            evalJsNow(
                                webSafe,
                                "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){var pos=ele.currentTime;if(pos>10){ele.currentTime=pos-10;}else{ele.currentTime=0;}}})();",
                                true
                            )
                            return
                        }
                    }

                    AppActions.VIDEO_PLAY -> {
                        val playState = webVideoPip.playState
                        if (playState != 2) {
                            val webSafe: MyWebSafe? = if (playState != 0 && playState != 2) webVideoPip.webSafe else null
                            if (playState != 0 && playState != 2 && webSafe != null) {
                                evalJsNow(
                                    webSafe,
                                    "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.play();}})();",
                                    true
                                )
                                return
                            }
                        } else if (playState != 0 && playState != 3 && webVideoPip.webSafe != null) {
                            evalJsNow(
                                webVideoPip.webSafe,
                                "(function(){var ele=document.querySelector(\"iframe[id='ytplayer']\");if(ele){ele=ele.contentDocument.querySelector('video');}if(ele){ele.pause();}})();",
                                true
                            )
                            return
                        }
                    }
                }
            }
        }
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onYouLoaded(state: String?) {
            val loaded = "1" == state
            val webVideoPip = this@WebVideoPip
            if (!loaded) {
                webVideoPip.scheduleCheck()
            } else {
                webVideoPip.playState = 1
                if (webVideoPip.appContext == null) {
                    return
                }
                webVideoPip.postDelayed(webVideoPip.seekResumeTask(), 100L)
            }
        }

        @JavascriptInterface
        fun onYouPaused(state: String?) {
            val paused = "1" == state
            val webVideoPip = this@WebVideoPip
            if (paused) {
                webVideoPip.playState = 3
            } else {
                webVideoPip.playState = 2
            }
            webVideoPip.seekResume()
        }
    }

    private val youSize: SizeItem?
        get() {
            val url = this.pageUrl ?: return null
            try {
                val document =
                    Jsoup.connect(url).referrer(url).userAgent(WebData.defaultUserAgent(this.appContext)).get()
                val pageJson: JSONObject? = ReadHtml.jsonLd(document)
                val format: JSONObject? = if (pageJson == null) null else pageJson.getJSONObject("streamingData")
                        .getJSONArray("formats").getJSONObject(0)
                val videoWidth = if (pageJson == null || format == null) 0 else format.getInt("width")
                val videoHeight = if (pageJson == null || format == null || videoWidth <= 0) 0 else format.getInt("height")
                if (pageJson == null || format == null || videoWidth <= 0 || videoHeight <= 0) {
                    return null
                }
                return SizeItem(videoWidth, videoHeight)
            } catch (_: Exception) {
                return null
            } catch (_: LinkageError) {
                return null
            } catch (_: OutOfMemoryError) {
                return null
            }
        }

    fun setWebSettin2(webView: WebView?) {
        if (webView == null) {
            return
        }
        webView.setWebViewClient(LocalWebViewClient())
    }

    fun setWebSettin3(webView: WebView?) {
        if (webView == null) {
            return
        }
        urlLoading = true
        webView.addJavascriptInterface(WebAppInterface(), "android")
    }

    private fun setWebSetting(webView: WebView?) {
        if (webView == null) {
            return
        }
        val settings = webView.settings
        settings.textZoom = 100
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptEnabled = true
        webView.overScrollMode = 2
    }

    fun loadUrl(pageUrl: String?) {
        if (this.webSafe != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    this.webSafe?.let { webSafe ->
                        webSafe.post(removeJsBridgeTask())
                        return
                    }
                    return
                }
                return
            }
            if (urlLoading) {
                return
            }
            this.urlLoading = true
            val webSafe = this.webSafe ?: return
            webSafe.post(addJsBridgeTask())
        }
    }

    fun scheduleCheck() {
        if (playState != 0 || webSafe == null || appContext == null) {
            return
        }
        postDelayed(Runnable { youPaused() }, 300L)
    }

    fun applyWebSettings() {
        val webSafe = this.webSafe ?: return
        setWebSetting(webSafe)
        if (appContext == null) {
            return
        }
        post(loadPlayerTask())
    }

    fun updatePipParams() {
        val playIcon: Int
        val playLabel: String?
        val rewindIcon: Int
        val forwardIcon: Int
        val context: Context = appContext ?: return
        val playing = playState == 2
        val packageName = context.packageName
        val intent = Intent(AppActions.VIDEO_FRWD)
        intent.setPackage(packageName)
        val broadcast = PendingIntent.getBroadcast(appContext, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val playIntent = Intent(AppActions.VIDEO_PLAY)
        playIntent.setPackage(packageName)
        val playBroadcast = PendingIntent.getBroadcast(appContext, 1, playIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val ffwdIntent = Intent(AppActions.VIDEO_FFWD)
        ffwdIntent.setPackage(packageName)
        val ffwdBroadcast = PendingIntent.getBroadcast(appContext, 2, ffwdIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (playing) {
            playIcon = R.drawable.baseline_pause_white_24
            playLabel = "pause"
        } else {
            playIcon = R.drawable.baseline_play_arrow_white_24
            playLabel = "play"
        }
        if (layoutRtl) {
            rewindIcon = R.drawable.baseline_fast_forward_white_24
            forwardIcon = R.drawable.baseline_fast_rewind_white_24
        } else {
            rewindIcon = R.drawable.baseline_fast_rewind_white_24
            forwardIcon = R.drawable.baseline_fast_forward_white_24
        }
        val iconCreateWithResource = Icon.createWithResource(appContext, rewindIcon)
        val createWithResource = Icon.createWithResource(appContext, playIcon)
        val ffwdIcon = Icon.createWithResource(appContext, forwardIcon)
        val remoteActions: ArrayList<RemoteAction?> = ArrayList()
        remoteActions.add(RemoteAction(iconCreateWithResource, "frwd", "frwd", broadcast))
        remoteActions.add(RemoteAction(createWithResource, playLabel, playLabel, playBroadcast))
        remoteActions.add(RemoteAction(ffwdIcon, "ffwd", "ffwd", ffwdBroadcast))
        var pipWidth = this.pipWidth
        var pipHeight = this.pipHeight
        if (pipWidth == 0 || pipHeight == 0) {
            pipWidth = 1280
            pipHeight = 720
        }
        try {
            val builder = android.app.PictureInPictureParams.Builder()
            builder.setActions(remoteActions)
            builder.setAspectRatio(ScreenUtil.pipAspectRatio(pipWidth, pipHeight))
            hostActivity?.setPictureInPictureParams(builder.build())
        } catch (e: Exception) {
            AppLog.skipped("WebVideoPip.updatePipParams", e)
        }
    }

    fun onVideoReady() {
        if (coverShown) {
            coverShown = false
            this.loadCover?.let { loadCover ->
                coverTime = 0L
                loadCover.hideCover(true)
            }
        }
        if (youSizeSet) {
            updatePipParams()
            return
        }
        if (sizeRequested) {
            return
        }
        sizeRequested = true
        val mainActivity = hostActivity ?: return
        mainActivity.runInBackground(Runnable { applyYouSizeNow() })
    }

    fun seekResume() {
        val resumePos = this.resumePos
        val context = appContext
        if (resumePos > 0) {
            if (context != null) {
                postDelayed(VideoReadyResumeTask(), 100L)
            }
        } else {
            if (context == null) {
                return
            }
            post { videoReadyTask() }
        }
    }

    fun applyYouSize() {
        this.youSize?.let { youSize ->
            pipWidth = youSize.width
            pipHeight = youSize.height
        }
        youSizeSet = true
        if (appContext == null) {
            return
        }
        post(Runnable { updatePipParamsNow() })
    }

    fun setYouPos(resumePos: Long) {
        this.resumePos = resumePos / 1000
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val webVideoPip = this@WebVideoPip
            if (webVideoPip.webSafe == null) {
                return
            }
            webVideoPip.pageLoading = false
            webVideoPip.loadUrl(url)
            if (!webVideoPip.finishHandled && !url.isNullOrEmpty() && (url != webVideoPip.lastFinishedUrl)) {
                webVideoPip.finishHandled = true
                webVideoPip.lastFinishedUrl = url
                webVideoPip.post(webVideoPip.clearCacheTask())
            }
            webVideoPip.scheduleCheck()
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webVideoPip = this@WebVideoPip
            if (webVideoPip.webSafe == null) {
                return
            }
            webVideoPip.pageLoading = true
            webVideoPip.loadUrl(url)
            webVideoPip.scheduleCheck()
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webVideoPip = this@WebVideoPip
            webVideoPip.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            webVideoPip.post(webVideoPip.hideCoverTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webVideoPip = this@WebVideoPip
            if (webVideoPip.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                webVideoPip.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webVideoPip = this@WebVideoPip
            if (webVideoPip.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webVideoPip.loadUrl(url)
                }
            }
            return true
        }
    }

    companion object {
    }
}
