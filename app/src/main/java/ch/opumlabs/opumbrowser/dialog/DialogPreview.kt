package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.view.anyListener
import ch.opumlabs.opumbrowser.ui.components.GuideState
import ch.opumlabs.opumbrowser.ui.components.PinchGuideCard
import android.view.ViewGroup
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import java.util.HashMap
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.drawable.PictureDrawable
import android.net.Uri
import android.os.Handler
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.webkit.DownloadListener
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ImageView.ScaleType
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.StreamUtil.htmlDataUri
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.UrlUtil.isFakeStream
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.UrlHeaders.requestHeadersFor
import ch.opumlabs.opumbrowser.video.VideoSeekControl
import ch.opumlabs.opumbrowser.video.VideoSeekControl.SeekCtrlListener
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.view.MyPlayerView
import ch.opumlabs.opumbrowser.view.MyPlayerView.PlayerViewListener
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher.AttacherListener
import ch.opumlabs.opumbrowser.zoom.ZoomVideoAttacher
import ch.opumlabs.opumbrowser.zoom.ZoomVideoAttacher.VideoAttacherListener
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Media preview (download list / browser / save sheets; [pageUrl] the URL, [referer] referer, [bitmap] a ready picture,
 * [mimeType] the MIME type): a black card in the middle of a dimmed screen with the picture (zoomable, SVG too), video
 * (the app's player with the seek bar, or the page's own video in a WebView for blobs / failed players) or audio
 * (WebView player); a tap shows the actions for a few seconds: download, move, share, copy link, open (each through
 * [PreviewListener]). The media logic (players, Glide, WebView, zoom, one-time pinch guide `mGuidePrev`) is the old
 * code on the old views; the card, the action buttons and their fading are Compose. Same constructor, shows itself.
 */
class DialogPreview(
    mainActivity: android.app.Activity?,
    pageUrl: String?,
    referer: String?,
    bitmap: Bitmap?,
    mimeType: String?,
    previewListener: PreviewListener?
) : ComposeFullDialog(mainActivity) {
    /** Compose stand-in for the old fading action layer (`MyFadeFrame`). */
    class Fade(private val ui: Handler) {
        var shown by mutableStateOf(false)
        private var autoHide = true
        private val hide = Runnable { shown = false }
        fun setAutoHide(newAutoHide: Boolean) { autoHide = newAutoHide; if (!newAutoHide) ui.removeCallbacks(hide) }
        fun hideNow(animate: Boolean) { ui.removeCallbacks(hide); shown = false }
        fun showNow(animate: Boolean) { ui.removeCallbacks(hide); shown = true; if (autoHide) ui.postDelayed(hide, 3000) }
        fun toggle(show: Boolean) { if (show) showNow(true) else hideNow(true) }
        fun isShown(): Boolean = shown
        fun restartHide() { ui.removeCallbacks(hide); if (shown && autoHide) ui.postDelayed(hide, 3000) }
        fun cancelHide() { ui.removeCallbacks(hide) }
    }

    /** Compose stand-in for a button that only changed visibility. */
    class UiPart(visible: Boolean) {
        var shown by mutableStateOf(visible)
    }

    /**
     * The media area (old: the two `FrameLayout`s `mediaArea` / `contentArea`), drawn by Compose (2026-11-17). It holds the render
     * surface (the picture's `ImageView`, the player view or the web player, each shown through `AndroidView`) and
     * the media height; posts go to the dialog's handler. [alive] replaces the old "frame is not null" checks.
     */
    inner class MediaArea {
        val surfaces = mutableStateListOf<View>()
        var heightDp by mutableIntStateOf(320)
        /** Audio: the web player is a bar at the bottom with a music note in the middle. */
        var audio by mutableStateOf(false)
        fun addView(view: View?, index: Int, lp: ViewGroup.LayoutParams? = null) { if (view != null && view !in surfaces) surfaces.add(view) }
        fun removeView(view: View?) { surfaces.remove(view) }
        fun post(r: Runnable?): Boolean = r != null && mainHandler.post(r)
        fun postDelayed(r: Runnable?, ms: Long): Boolean = r != null && mainHandler.postDelayed(r, ms)
        fun removeCallbacks(runnable: Runnable?) { if (runnable != null) mainHandler.removeCallbacks(runnable) }
    }

    /** The "server is slow" note under the media (old `AppCompatTextView`). */
    class NoteState {
        var shown by mutableStateOf(false)
    }

    /** The loading cover over the media (old `LoadCover`): [canScale] fade in, [duration] hide, black back while loading. */
    class CoverState(private val ui: Handler) {
        var shown by mutableStateOf(false)
        var black by mutableStateOf(false)
        fun show(dialogWebBookDir: Boolean) { shown = true }
        fun hide(fade: Boolean) { shown = false }
        fun reset() { shown = false }
        fun setBackgroundColor(color: Int) { black = color != 0 }
        fun setBackground(d: Any?) { black = false }
        fun postDelayed(runnable: Runnable, ms: Long) { ui.postDelayed(runnable, ms) }
    }


    val mainHandler: Handler = Handler(android.os.Looper.getMainLooper())

    var imageZoom: ZoomImageAttacher? = null
    var videoZoom: ZoomVideoAttacher? = null
    var gestureDetect: GestureDetector? = null
    var noteShown: Boolean = false
    var noteTime: Long = 0
    var glide: GlideRequests? = null
    var imageFailed: Boolean = false
    var videoName: String? = null
    var currentUrl: String? = null
    var playerStarted: Boolean = false
    var touchMoved: Boolean = false
    var imageUrlIn: String? = null
    var imageListener: RequestListener<Any?>? = null
    var mediaUrlCopy: String? = null
    var thumbListener: RequestListener<Any?>? = null
    var webPageUrl: String? = null
    var webUrlIn: String? = null
    var downUrl: String? = null
    var downExt: String? = null
    var downMime: String? = null
    var htmlUrlIn: String? = null
    var htmlRefererIn: String? = null
    var hostActivity: android.app.Activity? = mainActivity
    var htmlMimeIn: String? = null
    var appCtx: Context? = context
    var audioUrlIn: String? = null
    var listener: PreviewListener? = previewListener
    var audioUrl: String? = null
    var pageUrl: String? = pageUrl
    var webUrlOut: String? = null
    var mediaUrl: String? = null
    var finishHandled: Boolean = false
    var referer: String? = referer
    var lastFinishedUrl: String? = null
    var hideRunnable: Runnable? = null
    var mimeType: String? = mimeType
    var seekValue: Int = 0
    var mediaType: Int = 0
    var seekTarget: Int = 0
    var loadedOnce: Boolean = false
    /** Outer frame of the media (alive check, posts). */
    var mediaArea: MediaArea? = null
    /** The media frame (picture / player / web player, cover, server-delay note, pinch guide). */
    var contentArea: MediaArea? = null
    var playerView: MyPlayerView? = null
    var seekControl: VideoSeekControl? = null
    var seekVisible: Boolean = false
    var seekPos: Int = 0
    var previewImage: ImageView? = null
    var webSafe: MyWebSafe? = null
    var webLoading: Boolean = false
    /** Old: the music-note view over the audio player (now [MediaArea.audio]); kept as a "shown" marker. */
    var webPaused: Any? = null
    var noteState: NoteState? = null
    var coverState: CoverState? = null
    var fadeFrame: Fade? = null
    var openPart: UiPart? = null
    var guideState: GuideState? = null
    /** The video seek bar is set up (drawn with the fading actions). */
    private var seekShown by mutableStateOf(false)

    init {
        var mime = mimeType
        imageListener = PlayVideoLoadListener()
        thumbListener = HideNoteLoadListener()
        hideRunnable = Runnable { restartHideNow() }
        if (UrlUtil.isFakeStream(pageUrl)) {
            loadedOnce = true
            mime = "video/*"
        }
        this.mimeType = mime
        mediaUrl = if ("blob:" == mime) pageUrl else firstUrlIn(pageUrl)
        val ctx = context
        val media = MediaArea()
        val small = ((mainActivity as? MainActivity)?.isLandscapeScreen() ?: ScreenUtil.isLandscape(ctx)) && ((mainActivity as? MainActivity)?.smallScreen ?: ScreenUtil.isSmallScreen(ctx))
        media.heightDp = if (small) 280 else 320
        mediaArea = media
        contentArea = media
        if (ImageUtil.isBitmapOk(bitmap)) {
            val imageView = ImageView(ctx)
            imageView.scaleType = ScaleType.FIT_CENTER
            media.addView(imageView, -1)
            imageView.setImageBitmap(bitmap)
            previewImage = imageView
        } else {
            noteState = NoteState()
            coverState = CoverState(mainHandler)
            fadeFrame = Fade(mainHandler)
            openPart = UiPart(true)
        }
        val fade = fadeFrame
        val open = openPart
        val note = noteState
        val cover = coverState
        setPage {
            val none = remember { MutableInteractionSource() }
            Box(
                Modifier.fillMaxSize().background(Color(0x99000000.toInt())).clickable(interactionSource = none, indication = null) { dismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Color.Black)
                        .clickable(interactionSource = none, indication = null) { }
                        .padding(vertical = 16.dp)
                ) {
                    MediaBox(media, note, cover)
                    if (fade != null && fade.shown) {
                        (if (seekShown) seekControl else null)?.let { seek ->
                            AndroidView(factory = { seek }, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
                        }
                        Row(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                            val colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color(0xA0000000.toInt()), contentColor = Color.White)
                            FilledTonalIconButton(onClick = { HideNowClick().onClick(null) }, colors = colors) { Icon(painterResource(AppR.drawable.outline_download_white_24), null) }
                            FilledTonalIconButton(onClick = { DownloadClick().onClick(null) }, colors = colors) { Icon(painterResource(AppR.drawable.outline_open_with_white_24), null) }
                            FilledTonalIconButton(onClick = { ShareClick().onClick(null) }, colors = colors) { Icon(painterResource(AppR.drawable.outline_share_white_24), null) }
                            FilledTonalIconButton(onClick = { ShowNowClick().onClick(null) }, colors = colors) { Icon(painterResource(AppR.drawable.outline_link_white_24), null) }
                            if (open?.shown != false) {
                                FilledTonalIconButton(onClick = { ActionClick().onClick(null) }, colors = colors) { Icon(painterResource(AppR.drawable.outline_open_in_new_white_24), null) }
                            }
                        }
                    }
                }
            }
        }
        show()
        if (previewImage != null && ImageUtil.isBitmapOk(bitmap)) releaseVideoZoom()
        if (previewImage == null) media.post(MimeForExtTask())
    }

    /** The dialog is up. */
    fun isShowingNow(): Boolean = isShowing


    internal inner class MimeForExtTask : Runnable {
        private fun showGuide() {
            if (!ReadSettings.guidePrev.value || guideState != null || contentArea == null) return
            val handler = mainHandler
            handler.post(showGuideTask())
        }
        override fun run() {
            var fileExt: String?
            if (mediaArea != null) {
                if (mimeType.isNullOrEmpty()) {
                    fileExt = fileExtOf(this@DialogPreview.mediaUrl, false)
                    mimeType = FileNames.mimeForExt(fileExt)
                } else {
                    fileExt = null
                }
                val mime = mimeType
                if (!mime.isNullOrEmpty()) {
                    if (mime.startsWith("audio")) {
                        val mediaUrl = this@DialogPreview.mediaUrl
                        if (mediaArea != null) {
                            mediaType = 6
                            releasePlayer()
                            previewImage?.let { imageView ->
                                contentArea?.removeView(imageView)
                                previewImage = null
                            }
                            if (this@DialogPreview.webSafe == null) {
                                val webSafe = MyWebSafe(hostActivity)
                                this@DialogPreview.webSafe = webSafe
                                MainApp.resumeWebTimers(appCtx, webSafe)
                                this@DialogPreview.webSafe?.setBackgroundColor(0xFF000000.toInt())
                                contentArea?.addView(this@DialogPreview.webSafe, 0)
                            }
                            audioUrlIn = mediaUrl
                            mainHandler.post { loadAudioUrl() }
                        }
                    } else if (mime.startsWith("image")) {
                        if (fileExt.isNullOrEmpty()) {
                            fileExt = fileExtOf(this@DialogPreview.mediaUrl, false)
                        }
                        playVideo(this@DialogPreview.mediaUrl, fileExt)
                    }
                }
                if (mediaType == 0) {
                    showVideo(this@DialogPreview.mediaUrl)
                }
                if (!ReadSettings.guidePrev.value || mediaType == 6) {
                    return
                }
                mediaArea?.post { showGuide() }
            }
        }
    }
    private fun showGuideTask(): Runnable {
        return Runnable {
            if (ReadSettings.guidePrev.value) {
                if (guideState != null || contentArea == null) {
                    return@Runnable
                }
                guideState = GuideState()
            }
        }
    }
    /** First touch on the media while the pinch guide shows: never show it again, fade it out (old listener 14). */
    fun guideTouched() {
        if (ReadSettings.guidePrev.value) ReadSettings.edit(appCtx) { set(ReadSettings.guidePrev, false) }
        guideState?.hideNow(true)
    }

    /** The guide has faded out: drop it (old listener 13). */
    fun guideGone() {
        guideState?.reset()
        guideState = null
    }
    internal inner class ShowNoteLaterTask : Runnable {
        override fun run() {
            if (noteState == null || noteTime == 0L || System.currentTimeMillis() - noteTime < 5000) {
                return
            }
            noteTime = 0L
            noteState?.shown = true
        }
    }
    private fun glideUrlForTask(): Runnable {
        fun loadImageStep(): Runnable {
            return Runnable {
                val imageUrlIn = this.imageUrlIn
                this.imageUrlIn = null
                val glide = glide
                val previewImage = previewImage
                if (glide == null || previewImage == null) {
                    return@Runnable
                }
                val isNetworkImage = URLUtil.isNetworkUrl(imageUrlIn)
                val diskCacheStrategy = DiskCacheStrategy.NONE
                if (isNetworkImage) {
                    imageFailed = true
                    (glide.load(UrlHeaders.glideUrlFor(appCtx, imageUrlIn, referer))
                        .diskCacheStrategy(diskCacheStrategy)).anyListener(imageListener)
                        .into(previewImage)
                } else {
                    imageFailed = false
                    (glide.load(imageUrlIn).diskCacheStrategy(diskCacheStrategy)).anyListener(
                        imageListener
                    ).into(previewImage)
                }
            }
        }
        return Runnable {
            val dialogPreview = this@DialogPreview
            dialogPreview.hostActivity?.let { mainActivity ->
                if (dialogPreview.glide == null) {
                    dialogPreview.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogPreview.mainHandler
                handler.post(loadImageStep())
            }
        }
    }
    internal inner class PlayVideoLoadListener : RequestListener<Any?> {
        private fun playVideoNow() {
            playVideo(mediaUrl, videoName)
        }
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (previewImage == null) {
                return true
            }
            if (!imageFailed || referer.isNullOrEmpty()) {
                hideNote()
                previewImage?.setScaleType(ScaleType.CENTER_INSIDE)
                previewImage?.setImageResource(AppR.drawable.outline_error_dark_web_48)
                return true
            }
            val isApi = MainConst.isApi28
            referer = null
            previewImage?.post { playVideoNow() }
            return true
        }
        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            if (previewImage != null) {
                hideNote()
                previewImage?.setScaleType(ScaleType.FIT_CENTER)
                releaseVideoZoom()
            }
            return false
        }
    }
    private fun loadMediaTask(): Runnable {
        fun loadMediaStep() {
            val dialogPreview = this
            val mediaUrlCopy = dialogPreview.mediaUrlCopy
            dialogPreview.mediaUrlCopy = null
            val glide = dialogPreview.glide
            val previewImage = dialogPreview.previewImage
            if (glide == null || previewImage == null) {
                return
            }
            if (!URLUtil.isNetworkUrl(mediaUrlCopy)) {
                dialogPreview.imageFailed = false
                ((glide.`as`(PictureDrawable::class.java)).load(mediaUrlCopy)).anyListener(
                    dialogPreview.thumbListener
                ).into(previewImage)
            } else {
                dialogPreview.imageFailed = true
                ((glide.`as`(PictureDrawable::class.java)).load(
                    UrlHeaders.glideUrlFor(dialogPreview.appCtx, mediaUrlCopy, dialogPreview.referer)
                )).anyListener(dialogPreview.thumbListener).into(previewImage)
            }
        }
        return Runnable {
            val dialogPreview = this@DialogPreview
            dialogPreview.hostActivity?.let { mainActivity ->
                if (dialogPreview.glide == null) {
                    dialogPreview.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogPreview.mainHandler
                handler.post { loadMediaStep() }
            }
        }
    }
    internal inner class HideNoteLoadListener : RequestListener<Any?> {
        private fun reloadMedia() {
            mediaUrlCopy = mediaUrl
            runInBackground(loadMediaTask())
        }
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (previewImage == null) {
                return true
            }
            if (imageFailed && !referer.isNullOrEmpty()) {
                val isApi = MainConst.isApi28
                referer = null
                previewImage?.post { reloadMedia() }
                return true
            }
            hideNote()
            previewImage?.setLayerType(View.LAYER_TYPE_NONE, null)
            previewImage?.setScaleType(ScaleType.CENTER_INSIDE)
            previewImage?.setImageResource(AppR.drawable.outline_error_dark_web_48)
            return true
        }
        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            if (previewImage != null) {
                hideNote()
                previewImage?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                previewImage?.setScaleType(ScaleType.FIT_CENTER)
                releaseVideoZoom()
            }
            return false
        }
    }


    private fun applyZoomSettings() {
        val webPageUrl = this.webPageUrl
        this.webPageUrl = null
        val webSafe = this.webSafe ?: return
        applyZoomSettings(webSafe, true)
        this.webSafe?.setWebViewClient(LocalWebViewClient())
        this.webSafe?.setDownloadListener(PageDownloadListener())
        webUrlIn = webPageUrl
        val handler = mainHandler
        handler.post { loadWebUrl() }
    }
    internal inner class PageDownloadListener : DownloadListener {
        override fun onDownloadStart(
            url: String?,
            userAgent: String?,
            contentDisposition: String?,
            mimeType: String?,
            contentLength: Long
        ) {
            var mimeType = mimeType
            val webSafe = this@DialogPreview.webSafe ?: return
            var ext: String? = null
            webSafe.setDownloadListener(null)
            if (url.isNullOrEmpty()) {
                return
            }
            if (url != pageUrl) {
                pageUrl = url
                if (mimeType.isNullOrEmpty()) {
                    ext = fileExtOf(url, false)
                    mimeType = FileNames.mimeForExt(ext)
                }
                if (!mimeType.isNullOrEmpty() && mimeType.startsWith("video")) {
                    showNote()
                    StreamUtil.htmlDataUri(url, true)?.let { this@DialogPreview.webSafe?.loadUrl(it) }
                    return
                }
            }
            downUrl = url
            downExt = ext
            downMime = mimeType
            val handler = mainHandler
            handler.post(StartDownloadTask())
        }
    }
    private fun loadWebUrl() {
        val referer: String?
        val headers: HashMap<String, String>?
        val safe: MyWebSafe?
        val webUrlIn = this.webUrlIn
        this.webUrlIn = null
        if (webSafe != null) {
            fadeFrame?.showNow(false)
            showNote()
            if (webUrlIn == null) {
                return
            }
            val host = UrlUtil.hostOf(webUrlIn, true)
            if (host.isNullOrEmpty() || !(host.endsWith("dcinside.com") || host.endsWith(
                    "dcinside.co.kr"
                ))
            ) {
                referer = this.referer
                if (webSafe != null) {
                    headers = UrlHeaders.requestHeadersFor(appCtx, webUrlIn, referer)
                    safe = webSafe
                    if (headers != null) {
                        safe?.loadUrl(webUrlIn, headers)
                    } else {
                        safe?.loadUrl(webUrlIn)
                    }
                }
            } else {
                val length = host.length
                if (!webUrlIn.startsWith("viewmovie", length + 1) || webUrlIn.indexOf(
                        ".php",
                        length + 10
                    ) == -1 || webUrlIn.lastIndexOf("&type=mp4", webUrlIn.length - 4) == -1
                ) {
                    referer = this.referer
                    if (webSafe != null) {
                        headers = UrlHeaders.requestHeadersFor(appCtx, webUrlIn, referer)
                        safe = webSafe
                        if (headers != null) {
                            safe?.loadUrl(webUrlIn, headers)
                        } else {
                            safe?.loadUrl(webUrlIn)
                        }
                    }
                } else {
                    StreamUtil.htmlDataUri(webUrlIn, true)?.let { webSafe?.loadUrl(it) }
                }
            }
            if (gestureDetect != null) {
                return
            }
            imageZoom?.let { zoomImageAttacher ->
                zoomImageAttacher.detach()
                imageZoom = null
            }
            videoZoom?.let { zoomVideoAttacher ->
                zoomVideoAttacher.detach()
                videoZoom = null
            }
            gestureDetect =
                GestureDetector(appCtx, TapGestures())
        }
    }
    internal inner class StartDownloadTask : Runnable {
        override fun run() {
            val downUrl = this@DialogPreview.downUrl
            val downExt = this@DialogPreview.downExt
            val downMime = this@DialogPreview.downMime
            this@DialogPreview.downUrl = null
            this@DialogPreview.downExt = null
            this@DialogPreview.downMime = null
            if (webSafe != null) {
                releaseWeb()
                htmlUrlIn = downUrl
                htmlRefererIn = downExt
                htmlMimeIn = downMime
                val handler = mainHandler
                handler.post { showPreviewMedia() }
            }
        }
    }
    private fun showPreviewMedia() {
        val htmlUrlIn = this.htmlUrlIn
        var referer = htmlRefererIn
        var mime = htmlMimeIn
        this.htmlUrlIn = null
        htmlRefererIn = null
        htmlMimeIn = null
        if (mediaArea == null) {
            return
        }
        if (mime.isNullOrEmpty()) {
            if (referer.isNullOrEmpty()) {
                referer = fileExtOf(htmlUrlIn, false)
            }
            mime = FileNames.mimeForExt(referer)
        }
        if (mime.isNullOrEmpty() || !mime.startsWith("image")) {
            showVideo(htmlUrlIn)
        } else {
            playVideo(htmlUrlIn, referer)
        }
    }
    private fun loadAudioUrl() {
        val audioUrlIn = this.audioUrlIn
        this.audioUrlIn = null
        if (webSafe != null) {
            this.fadeFrame?.let { fadeFrame ->
                fadeFrame.setAutoHide(false)
                this.fadeFrame?.shown = true
            }
            openPart?.shown = false
            // audio: the web player becomes a bar at the bottom, a music note in the middle
            contentArea?.audio = true
            if (webPaused == null) webPaused = true
            audioUrl = audioUrlIn
            val handler = mainHandler
            handler.post { playAudio() }
        }
    }
    private fun playAudio() {
        val audioUrl = this.audioUrl
        this.audioUrl = null
        val webSafe = this.webSafe ?: return
        applyZoomSettings(webSafe, true)
        this.webSafe?.setWebViewClient(LocalWebViewClient())
        webUrlOut = audioUrl
        val handler = mainHandler
        handler.post { loadWebOut() }
    }
    private fun loadWebOut() {
        val webUrlOut = this.webUrlOut
        this.webUrlOut = null
        val webSafe = this.webSafe ?: return
        webSafe.loadUrl(StreamUtil.htmlDataUri(webUrlOut, false) ?: return)
    }
    private fun updateBaseMatrixStep(): PlayerViewListener {
        return object : PlayerViewListener {
            override fun onVideoSize(width: Int, height: Int) {
                videoZoom?.updateBaseMatrix(width, height, 0, true)
            }

            override fun onPlaying(playing: Boolean) {
                if (playing) {
                    showNote()
                    return
                }
                hideNote()
                if (seekVisible) {
                    return
                }
                seekVisible = true
                seekControl?.refreshLater()
            }

            override fun onProgress() {
                seekControl?.refreshLater()
            }

            override fun onCompleted() {
                hideNote()
                releasePlayer()
                val handler = mainHandler
                handler.postDelayed({ showVideoTask() }, 400L)
            }
        }
    }
    private fun addSeekControlTask() {
        if (playerView == null || fadeFrame == null || seekControl != null) {
            return
        }
        seekControl = VideoSeekControl(appCtx ?: return)
        seekShown = true
        mainHandler.post { startSeekControlTask() }
    }
    internal inner class CloseClick : View.OnClickListener {
        override fun onClick(view: View?) {
            dismiss()
        }
    }
    private fun startSeekControlTask() {
        val videoSeekControl = seekControl
        if (videoSeekControl == null) {
            return
        }
        videoSeekControl.start(appCtx, seekControlListener())
    }
    private fun seekControlListener(): SeekCtrlListener {
        return object : SeekCtrlListener {
            override fun isZoomed(): Boolean {
                val zoomVideoAttacher = videoZoom ?: return false
                return zoomVideoAttacher.handledTouch
            }

            override fun seekTo(position: Int, isFinal: Boolean) {
                if (this@DialogPreview.playerView != null) {
                    if (!isFinal) {
                        this@DialogPreview.seekTo(position)
                        return
                    }
                    seekPos = position
                    if (touchMoved) {
                        return
                    }
                    val runnable = hideRunnable
                    seekValue = position
                    mediaArea?.let { frameLayout ->
                        frameLayout.removeCallbacks(runnable)
                        mediaArea?.post(runnable)
                    }
                    seekPos = -1
                }
            }

            override fun pause() {
                val playerView = this@DialogPreview.playerView ?: return
                playerView.playPause(false, true)
                hideNote()
            }

            override fun position(): Int {
                val playerView = this@DialogPreview.playerView ?: return 0
                return playerView.position
            }

            override fun duration(): Int {
                val playerView = this@DialogPreview.playerView ?: return 0
                return playerView.duration
            }

            override fun isPlaying(): Boolean {
                (this@DialogPreview.playerView)?.let { playerView ->
                    val mediaPlayer = playerView.player
                    if (mediaPlayer != null && playerView.prepared) {
                        return mediaPlayer.isPlaying
                    }
                }
                return false
            }

            override fun play() {
                val playerView = this@DialogPreview.playerView ?: return
                playerView.playPause(true, true)
            }
        }
    }
    private fun showVideoTask() {
        if (!playerStarted) {
            playerStarted = true
            currentUrl = null
            showVideo(this.mediaUrl)
            return
        }
        val loadedOnce = this.loadedOnce
        val mediaUrl = this.mediaUrl
        if (loadedOnce) {
            showWeb(mediaUrl)
            return
        }
        val fileExt = fileExtOf(mediaUrl, false)
        val mime = FileNames.mimeForExt(fileExt)
        if (mime.isNullOrEmpty() || !mime.startsWith("image")) {
            showWeb(this.mediaUrl)
        } else {
            mimeType = mime
            playVideo(this.mediaUrl, fileExt)
        }
    }
    private fun toggleStep(): AttacherListener {
        return object : AttacherListener {
            override fun onMatrixChanged(rectF: RectF?, isZoomed: Boolean) {
            }

            override fun onTouch(motionEvent: MotionEvent?, isDown: Boolean) {
                val found: Boolean
                val zoomImageAttacher = imageZoom
                if (zoomImageAttacher == null) {
                    found = true
                } else {
                    val rect = zoomImageAttacher.displayRect
                    if (rect.top <= -1.0f) {
                        found = false
                    } else {
                        found = true
                    }
                }
            }

            override fun onTap(): Boolean {
                val fadeFrame: Fade? = if (mediaType == 4) this@DialogPreview.fadeFrame else null
                if (mediaType == 4 && fadeFrame != null) {
                    fadeFrame.toggle(!fadeFrame.isShown())
                }
                return true
            }

            override fun canScale(): Boolean {
                return false
            }

            override fun onDoubleTap() {
            }
        }
    }
    private fun videoToggleStep(): VideoAttacherListener {
        return object : VideoAttacherListener {
            override fun onMatrixChanged(rectF: RectF?) {
            }

            override fun onTap(): Boolean {
                val fadeFrame: Fade? = if (playerView != null) this@DialogPreview.fadeFrame else null
                if (playerView != null && fadeFrame != null) {
                    fadeFrame.toggle(!fadeFrame.isShown())
                }
                return true
            }

            override fun canScale(): Boolean {
                return false
            }

            override fun onDoubleTap() {
            }

            override fun onTouch(motionEvent: MotionEvent?) {
                val found: Boolean
                val zoomVideoAttacher = videoZoom
                if (zoomVideoAttacher == null) {
                    found = true
                } else {
                    val rect = zoomVideoAttacher.displayRect
                    if (rect.top <= -1.0f) {
                        found = false
                    } else {
                        found = true
                    }
                }
            }
        }
    }
    internal inner class TapGestures : SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val dialogPreview = this@DialogPreview
            val fadeFrame: Fade? = if (dialogPreview.mediaType != 6) dialogPreview.fadeFrame else null
            if (dialogPreview.mediaType != 6 && fadeFrame != null) {
                fadeFrame.toggle(!fadeFrame.isShown())
            }
            return true
        }
    }
    internal inner class ClearCacheTask : Runnable {
        override fun run() {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }
    internal inner class DismissTask : Runnable {
        override fun run() {
            this@DialogPreview.dismiss()
        }
    }
    private fun restartHideNow() {
        val seekValue = this.seekValue
        val fadeFrame = this.fadeFrame ?: return
        fadeFrame.restartHide()
        if (seekValue >= 0) {
            seekTarget = seekValue
            val frameLayout = mediaArea ?: return
            frameLayout.postDelayed(Runnable { seekToNow() }, 100L)
        }
    }
    private fun seekToNow() {
        seekTo(seekTarget)
    }


    internal inner class HideNowClick : View.OnClickListener {
        override fun onClick(view: View?) {
            val fadeFrame: Fade? = if (mediaType != 6) this@DialogPreview.fadeFrame else null
            if (mediaType != 6 && fadeFrame != null) {
                fadeFrame.hideNow(true)
            }
            listener?.openWith(pageUrl, mimeType)
        }
    }
    internal inner class DownloadClick : View.OnClickListener {
        override fun onClick(view: View?) {
            val fadeFrame: Fade? = if (mediaType != 6) this@DialogPreview.fadeFrame else null
            if (mediaType != 6 && fadeFrame != null) {
                fadeFrame.hideNow(true)
            }
            listener?.download(mediaUrl, mimeType)
        }
    }
    internal inner class ShareClick : View.OnClickListener {
        override fun onClick(view: View?) {
            val fadeFrame: Fade? = if (mediaType != 6) this@DialogPreview.fadeFrame else null
            if (mediaType != 6 && fadeFrame != null) {
                fadeFrame.hideNow(true)
            }
            listener?.share(mediaUrl)
        }
    }
    internal inner class ShowNowClick : View.OnClickListener {
        override fun onClick(view: View?) {
            val fadeFrame: Fade? = if (mediaType != 6) this@DialogPreview.fadeFrame else null
            if (mediaType != 6 && fadeFrame != null) {
                fadeFrame.showNow(true)
            }
            listener?.copyUrl(mediaUrl)
        }
    }
    internal inner class ActionClick : View.OnClickListener {
        override fun onClick(view: View?) {
            if (mediaType != 6) {
                val fadeFrame = this@DialogPreview.fadeFrame
                fadeFrame?.hideNow(true)
                val previewListener = listener ?: return
                previewListener.openFile(mediaUrl, 0L, mediaType == 4)
            }
        }
    }

    interface PreviewListener {
        fun copyUrl(url: String?)

        fun openFile(url: String?, size: Long, isVideo: Boolean)

        fun download(url: String?, mimeType: String?)

        fun share(url: String?)

        fun openWith(url: String?, mimeType: String?)
    }

    fun hideNote() {
        if (noteShown) {
            noteShown = false
            noteTime = 0L
            noteState?.shown = false
            this.coverState?.let { coverState ->
                coverState.setBackground(null)
                this.coverState?.hide(true)
            }
        }
    }

    fun updateLayout(landscape: Boolean) {
        var landscape = landscape
        if (contentArea == null || mediaType == 6) {
            return
        }
        if (landscape) {
            landscape = (hostActivity as? MainActivity)?.smallScreen ?: ScreenUtil.isSmallScreen(context)
        }
        val area = contentArea ?: return
        if (landscape) {
            area.heightDp = 280
            imageZoom?.let { zoomImageAttacher ->
                zoomImageAttacher.resetMatrix()
                return
            }
            return
        }
        area.heightDp = 320
        imageZoom?.resetMatrix()
    }

    fun pauseMedia() {
        webSafe?.onPause()
        playerView?.stop()
    }

    fun releasePlayer() {
        this.playerView?.let { playerView ->
            playerView.stop()
            clearHandler(playerView.mainHandler)
            playerView.mainHandler = null
            playerView.ctx = null
            playerView.playerListener = null
            playerView.mediaUri = null
            playerView.referer = null
            playerView.userAgentText = null
            contentArea?.removeView(this.playerView)
            this.playerView = null
        }
        val videoSeekControl = seekControl ?: return
        videoSeekControl.release()
        seekControl = null
        seekShown = false
    }

    fun releaseWeb() {
        this.webSafe?.let { webSafe ->
            if (webLoading) {
                webLoading = false
                webSafe.stopLoading()
            }
            destroyWebViewNow(this.webSafe)
            this.webSafe = null
        }
        if (webPaused != null) {
            contentArea?.audio = false
            webPaused = null
        }
    }

    fun resumeMedia() {
        webSafe?.onResume()
        val playerView = this.playerView ?: return
        playerView.open(playerView.mediaUri, playerView.referer, playerView.userAgentText)
    }

    fun releaseVideoZoom() {
        val image = previewImage
        if (imageZoom != null || image == null) {
            return
        }
        videoZoom?.let { zoomVideoAttacher ->
            zoomVideoAttacher.detach()
            videoZoom = null
        }
        gestureDetect = null
        imageZoom = ZoomImageAttacher(image, toggleStep())
    }

    fun playVideo(mediaUrlCopy: String?, videoName: String?) {
        if (mediaArea == null) {
            return
        }
        this.videoName = videoName
        mediaType = 4
        releasePlayer()
        releaseWeb()
        if (previewImage == null) {
            val imageView = ImageView(hostActivity)
            previewImage = imageView
            contentArea?.addView(imageView, 0)
        }
        fadeFrame?.showNow(false)
        showNote()
        if (isSvgName(guessDownloadName(mediaUrlCopy, null, null, true))) {
            this.mediaUrlCopy = mediaUrlCopy
            runInBackground(loadMediaTask())
        } else {
            imageUrlIn = mediaUrlCopy
            runInBackground(glideUrlForTask())
        }
    }

    fun seekTo(seekPos: Int) {
        if (seekPos < 0) return
        val playerView = this.playerView ?: return
        this.seekPos = -1
        if (playerView.duration != 0) {
            playerView.seekPos = seekPos
            playerView.player?.seekTo(seekPos)
        }
        val coverState = this.coverState ?: return
        noteShown = true
        coverState.setBackground(null)
        this.coverState?.show(true)
    }

    fun showVideo(input: String?) {
        if (mediaArea != null) {
            if (!currentUrl.isNullOrEmpty() && currentUrl == input) {
                hideNote()
                return
            }
            currentUrl = input
            mediaType = 5
            previewImage?.let { imageView ->
                contentArea?.removeView(imageView)
                previewImage = null
            }
            releaseWeb()
            if (this.playerView == null) {
                val playerView = MyPlayerView(hostActivity ?: return)
                this.playerView = playerView
                contentArea?.addView(playerView, 0)
            }
            seekVisible = false
            seekPos = -1
            this.playerView?.setListener(updateBaseMatrixStep())
            val player = this.playerView
            if (videoZoom == null && player != null) {
                imageZoom?.let { zoomImageAttacher ->
                    zoomImageAttacher.detach()
                    imageZoom = null
                }
                gestureDetect = null
                videoZoom = ZoomVideoAttacher(player, videoToggleStep())
            }
            val referer = if (playerStarted) null else this.referer
            val playerView = this.playerView ?: return
            if (!input.isNullOrEmpty()) {
                playerView.open(Uri.parse(input), input, referer)
            }
            if (seekControl != null) return
            val handler = mainHandler
            handler.post { addSeekControlTask() }
        }
    }

    fun showWeb(webPageUrl: String?) {
        if (mediaArea != null) {
            if ("blob:" == mimeType) {
                mimeType = "image/*"
                mediaType = 4
            } else {
                mediaType = 5
            }
            releasePlayer()
            previewImage?.let { imageView ->
                contentArea?.removeView(imageView)
                previewImage = null
            }
            if (this.webSafe == null) {
                val webSafe = MyWebSafe(hostActivity)
                this.webSafe = webSafe
                MainApp.resumeWebTimers(appCtx, webSafe)
                this.webSafe?.setBackgroundColor(0xFF000000.toInt())
                contentArea?.addView(this.webSafe, 0)
            }
            this.webPageUrl = webPageUrl
            val handler = mainHandler
            handler.post { applyZoomSettings() }
        }
    }

    fun showNote() {
        if (coverState == null) {
            return
        }
        noteShown = true
        noteTime = System.currentTimeMillis()
        coverState?.setBackgroundColor(0xFF000000.toInt())
        coverState?.show(true)
        coverState?.postDelayed(ShowNoteLaterTask(), 5000L)
    }
    public override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (fadeFrame != null) {
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                seekPos = -1
                touchMoved = true
            } else if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                touchMoved = false
                seekValue = seekPos
                mediaArea?.let { frameLayout ->
                    val runnable = hideRunnable
                    frameLayout.removeCallbacks(runnable)
                    mediaArea?.post(runnable)
                }
                seekPos = -1
            }
        }
        gestureDetect?.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogPreview = this@DialogPreview
            if (dialogPreview.webSafe == null) {
                return
            }
            dialogPreview.webLoading = false
            if (!dialogPreview.finishHandled && !url.isNullOrEmpty() && (url != dialogPreview.lastFinishedUrl)) {
                dialogPreview.finishHandled = true
                dialogPreview.lastFinishedUrl = url
                dialogPreview.mainHandler.post(dialogPreview.ClearCacheTask())
            }
            val webSafe: MyWebSafe? = if (dialogPreview.mediaType == 5) dialogPreview.webSafe else null
            if (dialogPreview.mediaType == 5 && webSafe != null) {
                evalJsNow(
                    webSafe,
                    "(function(){var ele=document.querySelector(\"video\");if(ele){ele.muted=true;ele.loop=true;ele.style.width='100%';ele.setAttribute('controlsList','nodownload');if(ele.paused){ele.play();}}})();",
                    false
                )
            }
            dialogPreview.hideNote()
        }
        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogPreview = this@DialogPreview
            val webSafe = dialogPreview.webSafe ?: return
            dialogPreview.webLoading = true
            if (dialogPreview.mediaType == 5) {
                evalJsNow(
                    webSafe,
                    "(function(){var ele=document.querySelector(\"video\");if(ele){ele.muted=true;ele.loop=true;ele.style.width='100%';ele.setAttribute('controlsList','nodownload');if(ele.paused){ele.play();}}})();",
                    false
                )
            }
            dialogPreview.hideNote()
        }
        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogPreview = this@DialogPreview
            dialogPreview.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogPreview.mainHandler
            handler.post(dialogPreview.DismissTask())
            return true
        }
        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            return false
        }
    }

    override fun dismiss() {
        if (appCtx == null) {
            super.dismiss()
            return
        }
        glide?.let { requests ->
            previewImage?.let { requests.clear(it) }
            glide = null
        }
        playerView?.let { player ->
            player.stop()
            clearHandler(player.mainHandler)
            player.mainHandler = null
            player.ctx = null
            player.playerListener = null
            player.mediaUri = null
            player.referer = null
            player.userAgentText = null
            playerView = null
        }
        seekControl?.release()
        seekControl = null
        webSafe?.let { web ->
            if (webLoading) {
                webLoading = false
                web.stopLoading()
            }
            destroyWebViewNow(webSafe)
            webSafe = null
        }
        coverState?.reset()
        coverState = null
        fadeFrame?.cancelHide()
        fadeFrame = null
        guideState?.reset()
        guideState = null
        imageZoom?.detach()
        imageZoom = null
        videoZoom?.detach()
        videoZoom = null
        hostActivity = null
        appCtx = null
        listener = null
        pageUrl = null
        mediaUrl = null
        referer = null
        mimeType = null
        mediaArea = null
        contentArea = null
        previewImage = null
        webPaused = null
        noteState = null
        gestureDetect = null
        videoName = null
        currentUrl = null
        super.dismiss()
    }

    /**
     * The media: the current surface through `AndroidView`, the music note for audio, the slow-server note, the
     * loading cover and the pinch guide (whose first touch is seen in the early pass, so it still reaches the media).
     */
    @Composable
    private fun MediaBox(media: MediaArea, note: NoteState?, cover: CoverState?) {
        val guide = guideState
        Box(
            Modifier.fillMaxWidth().height(media.heightDp.dp).pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && guideState?.shown == true) guideTouched()
                    }
                }
            }
        ) {
            for (view in media.surfaces) {
                key(view) {
                    val bar = media.audio && view === webSafe
                    AndroidView(
                        factory = { view },
                        modifier = if (bar) Modifier.fillMaxWidth().wrapContentHeight().align(Alignment.BottomCenter) else Modifier.fillMaxSize(),
                    )
                }
            }
            if (media.audio) {
                Icon(
                    painterResource(AppR.drawable.baseline_music_note_dark_24), null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(with(LocalDensity.current) { MainApp.dp64.toDp() }).align(Alignment.Center).alpha(0.4f),
                )
            }
            if (note?.shown == true) {
                Text(
                    stringResource(AppR.string.server_delay), color = Color(MainConst.TEXT_LIGHT), fontSize = 14.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }
            if (cover?.shown == true) {
                Box(
                    Modifier.fillMaxSize().then(if (cover.black) Modifier.background(Color.Black) else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val px = with(LocalDensity.current) { MainApp.dp24.toDp() }
                    CircularProgressIndicator(Modifier.size(px), color = Color(MainConst.TEXT_LIGHT), strokeWidth = 2.dp)
                }
            }
            if (guide != null) PinchGuideCard(guide, onGone = { if (guideState === guide) guideGone() }, modifier = Modifier.matchParentSize())
        }
    }

    companion object {
    }
}
