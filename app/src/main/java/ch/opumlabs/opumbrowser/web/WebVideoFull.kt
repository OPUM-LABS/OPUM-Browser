package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.AppPermission
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.KeyEvent
import android.view.Gravity
import android.app.Activity
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainUtil.hasVideoButton
import ch.opumlabs.opumbrowser.main.AppIntents.lockIntent
import ch.opumlabs.opumbrowser.main.ScreenUtil.setActivityOrientation
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyWindowBrightness
import ch.opumlabs.opumbrowser.main.PageScripts.injectWindowOpenJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyVideoRotation
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyDisplayCutout
import ch.opumlabs.opumbrowser.main.AppIntents.lacksPermission
import ch.opumlabs.opumbrowser.main.AppIntents.openPermissionScreen
import ch.opumlabs.opumbrowser.main.TextFormat.parseFloatSafe
import ch.opumlabs.opumbrowser.main.TextFormat.parseFloatOr
import ch.opumlabs.opumbrowser.pref.PrefSet.putSpeedRate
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
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.main.MainActivity
import android.content.Intent
import ch.opumlabs.opumbrowser.view.MyWebBody
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.MainConst
import android.app.PictureInPictureParams
import android.content.DialogInterface
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.web.WebVideoFrame
import ch.opumlabs.opumbrowser.web.WebVideoProgress
import android.view.GestureDetector
import android.webkit.WebChromeClient.CustomViewCallback
import ch.opumlabs.opumbrowser.web.WebVideoFrame.VideoFrameListener
import ch.opumlabs.opumbrowser.view.MySizeFrame
import ch.opumlabs.opumbrowser.view.MyFadeRelative
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.dialog.DialogSeekBright
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.web.BrowserVideoFrameListener
import ch.opumlabs.opumbrowser.view.MyFadeLinear.MyVisibleListener
import android.view.GestureDetector.SimpleOnGestureListener
import ch.opumlabs.opumbrowser.web.WebVideoProgress.WebVidProgListener
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.PopMenuItem
import android.content.Context
import android.util.Rational
import android.view.View
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import kotlin.math.max
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat

class WebVideoFull(var ctx: Context?) : WebVideoFrame(ctx) {
    /** The Compose controls behind the fields below (n..F, J..L). */
    var controls: VideoFullControls? = null
    var notiCheck: VfCheck? = null
    var videoWidth: Int = 0
    var downloadBtn: VfButton? = null
    var videoHeight: Int = 0
    var brightBtn: VfButton? = null
    var pinchScale: Float = 0f
    var brightText: VfText? = null
    var pinchApplied: Boolean = false
    var volumeBtn: VfButton? = null
    var pinchShrink: Boolean = false
    var volumeText: VfText? = null
    var dialogOpen: Boolean = false
    var seekProgress: WebVideoProgress? = null
    var reloadPending: Boolean = false
    var brightProgress: WebVideoProgress? = null
    var volumeProgress: WebVideoProgress? = null
    var scriptPending: Boolean = false
    var liftSpacer1: VfSpacer? = null
    var touchHandled: Boolean = false
    var liftSpacer2: VfSpacer? = null
    var clickLocked: Boolean = false
    var liftSpacer3: VfSpacer? = null
    var sizeKnown: Boolean = false
    var liftShown: Boolean = false
    var zoneLeft: Int = 0
    /** One-time guides over the player. */
    val guides = VideoGuides(this)
    var zoneTop: Int = 0
    var zoneRight: Int = 0
    var videoKind: VideoSource = VideoSource.PAGE
    var zoneBottom: Int = 0
    var videoTitle: String? = null
    var bottomInset: Int = 0

    /**
     * Room kept free at the bottom for Android's gesture area (2026-11-20): with gesture navigation the page's own
     * controls (its seek bar) sat right on the bottom edge, where a drag can turn into "go home". 0 with buttons.
     */
    var gestureLift: Int = 0
    var videoReady: Boolean = false
    var cutOut: Boolean = false
    var videoGone: Boolean = false
    var seekStarted: Boolean = false
    internal var videoPaused: Boolean = false
    var seekBase: Long = 0
    var downStateChanged: Boolean = false
    var videoSeeked: Boolean = false
    var pendingSpeed: Float = 0f
    var brightnessState: Int = 0
    var brightnessApplied: Boolean = false
    var hideRunnable: Runnable?
    var ownerActivity: MainActivity? = null
    var duration: Long = 0
    var pausedState: Boolean = false
    var videoPosition: Long = 0
    var rateValue: Float = 0f
    var layoutRtl: Boolean = false
    var seekTarget: Long = 0
    var pendingRate: Float = 0f
    var topHidePending: Boolean = false
    var positionRequested: Boolean = false
    var videoSizeText: String? = null
    var menuHidePending: Boolean = false
    var gestures: GestureDetector? = null
    var moveRunnable: Runnable?
    var container: ViewGroup? = null
    var touchMoved: Boolean = false
    var lastEvent: MotionEvent? = null
    var page: WebNestView? = null
    var downX: Float = 0f
    var longPressRunnable: Runnable?
    var videoUrl: String? = null
    var downY: Float = 0f
    var lastGesture: Int = 0
    var touchView: View? = null
    var gesture: Int = 0
    var lastSeekBase: Long = 0
    var viewCallback: CustomViewCallback? = null
    var seekMoved: Boolean = false
    var seekTouchUpTime: Long = 0
    var frameListener: VideoFrameListener? = null
    var youContinue: Boolean = false
    var sizeFrame: MySizeFrame? = null
    var youExpanded: Boolean = false
    var controlsPanel: MyFadeRelative? = null
    internal var youDialog: Boolean = false
    var titleText: VfText? = null
    var longPressed: Boolean = false
    var backBtn: VfButton? = null
    var doubleTapped: Boolean = false
    var topRow: VfSpacer? = null
    var rotationMenu: MyPopupMenu? = null
    var rotateBtn: VfButton? = null
    var zoomMenu: MyPopupMenu? = null
    var zoomBtn: VfButton? = null
    var speedMenu: MyPopupMenu? = null
    var loopBtn: VfButton? = null
    var pageBusy: Boolean = false
    var speedBtn: VfButton? = null
    var brightDialog: DialogSeekBright? = null
    var pipBtn: VfButton? = null
    var audioDialog: DialogSeekAudio? = null
    var settingsBtn: VfButton? = null
    var pipBuilder: PictureInPictureParams.Builder? = null
    var lockCheck: VfCheck? = null
    var pipAuto: Boolean = false
    var rewindBtn: VfButton? = null
    var downloadable: Boolean = false
    var playBtn: VfButton? = null
    var downShown: Boolean = false
    var forwardBtn: VfButton? = null
    var pipPending: Boolean = false
    /** Opened for media controls' "PiP mode" (YouTube): goes into PiP as soon as the video reports in. */
    var pipOnReady: Boolean = false

    internal fun videoSizeListener(): ImageSizeListener {
        return object : ImageSizeListener {
            override fun onSize(view: View?, width: Int, height: Int) {
                sizeKnown = true
                zoneLeft = 0
                zoneTop = 0
                zoneRight = 0
                zoneBottom = 0
                enterPip()
                volumeProgress?.applySize(width, height)
            }
        }
    }

    private fun enterPipModeClick(): OnClickListener {
        fun enterPipNow() {
            if (ownerActivity == null) {
                return
            }
            enterPipMode(true)
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { enterPipNow() }, 100L)
            }
        }
    }

    internal fun setNotiClick(): OnClickListener {
        fun toggleNotiStep() {
            val webVideoFull = this
            if (webVideoFull.ownerActivity == null) {
                return
            }
            webVideoFull.pipAuto = true
            val intent = Intent(webVideoFull.ctx, ch.opumlabs.opumbrowser.ui.settings.VideoSettingsActivity::class.java)
            intent.putExtra("EXTRA_WEB", true)
            webVideoFull.ownerActivity?.startActivity(intent)
            webVideoFull.postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed({ toggleNotiStep() }, 100L)
            }
        }
    }

    internal fun lockIntentClick(): OnClickListener {
        fun toggleLock() {
            val lockCheck = this.lockCheck ?: return
            if (!lockCheck.isChecked) {
                setTouchLock(true)
                postLayout()
                return
            }
            val type = SecretSettings.guardType(3)
            if (type == 0) {
                setTouchLock(false)
                postLayout()
            } else {
                if (ownerActivity == null) {
                    return
                }
                pipAuto = true
                val intent = AppIntents.lockIntent(ctx, type)
                intent.putExtra("EXTRA_PASS", SecretSettings.guardPass(3))
                intent.putExtra(Extras.KIND, LockComposeActivity.VERIFY_FULL_SCREEN)
                ownerActivity?.launchExternalForResult(intent, RequestCode.UNLOCK)
                postLayout()
            }
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { toggleLock() }, 100L)
            }
        }
    }

    private fun seekBackClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                } else if (layoutRtl) {
                    skipForward()
                } else {
                    skipBack()
                }
            }
        }
    }

    private fun togglePlayClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                } else {
                    togglePlay()
                }
            }
        }
    }

    private fun seekForwardClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                } else if (layoutRtl) {
                    skipBack()
                } else {
                    skipForward()
                }
            }
        }
    }

    private fun setIconShowClick(): OnClickListener {
        fun toggleIcon() {
            val webVideoFull = this@WebVideoFull
            if (webVideoFull.notiCheck == null) {
                return
            }
            val showIcon = !PdfSettings.videoIcon.value
            PdfSettings.edit(webVideoFull.ctx) { set(PdfSettings.videoIcon, showIcon) }
            webVideoFull.notiCheck?.setAlpha(if (PdfSettings.videoIcon.value) 1.0f else 0.4f)
            webVideoFull.notiCheck?.setChecked(PdfSettings.videoIcon.value, true)
            webVideoFull.setIconShow(PdfSettings.videoIcon.value)
            webVideoFull.controlsPanel?.show(false)
            webVideoFull.postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { toggleIcon() }, 100L)
            }
        }
    }

    internal inner class DownloadClick : OnClickListener {

        private fun downloadStep() {
            frameListener?.let { videoFrameListener ->
                (videoFrameListener as BrowserVideoFrameListener).onDownload()
            }
            postLayout()
        }

        override fun onClick(view: View?) {
            if (clickLocked) {
                return
            }
            clickLocked = true
            val viewGroup = container ?: return
            viewGroup.postDelayed({ downloadStep() }, 100L)
        }
    }

    private fun showBrightDialogClick(): OnClickListener {
        fun showBrightDialog() {
            if (ownerActivity != null && brightDialog == null && audioDialog == null) {
                dismissBrightDialog()
                controlsPanel?.hide(false)
                dialogOpen = true
                AppState.setOverlayDark(true)
                val mainActivity = ownerActivity
                val dialogSeekBright = DialogSeekBright(
                    mainActivity,
                    mainActivity?.window,
                    1,
                    seekProgressListener()
                )
                brightDialog = dialogSeekBright
                dialogSeekBright.setOnDismissListener(BrightDialogDismiss())
                brightDialog?.noDim = true
            }
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { showBrightDialog() }, 100L)
            }
        }
    }

    private fun showAudioDialogClick(): OnClickListener {
        fun showAudioDialog() {
            if (ownerActivity != null && brightDialog == null && audioDialog == null) {
                dismissAudioDialog()
                controlsPanel?.hide(false)
                dialogOpen = true
                AppState.setOverlayDark(true)
                val dialogSeekAudio =
                    DialogSeekAudio(ownerActivity, brightProgressListener())
                audioDialog = dialogSeekAudio
                dialogSeekAudio.setOnDismissListener(AudioDialogDismiss())
                audioDialog?.noDim = true
            }
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { showAudioDialog() }, 100L)
            }
        }
    }

    private fun controlsVisibleListener(): MyVisibleListener {
        fun layoutTopRow() {
            val linearLayout: View? = if (!sizeKnown) null else topRow?.anchor
            val width = if (!sizeKnown || linearLayout == null) 0 else linearLayout.width
            val height = if (!sizeKnown || linearLayout == null || width == 0) 0 else linearLayout.height
            if (!sizeKnown || linearLayout == null || width == 0 || height == 0) {
                return
            }
            sizeKnown = false
            val location = IntArray(2)
            linearLayout.getLocationOnScreen(location)
            val zoneLeft = location[0]
            val zoneTop = location[1]
            val dp4Px = MainApp.dp4
            this.zoneLeft = zoneLeft - dp4Px
            this.zoneTop = zoneTop - dp4Px
            zoneRight = width + zoneLeft + dp4Px
            zoneBottom = height + zoneTop + dp4Px
        }
        return object : MyVisibleListener {
            override fun onVisible(visible: Boolean) {
                if (!visible) return
                val viewGroup = container ?: return
                viewGroup.post { layoutTopRow() }
            }
        }
    }

    internal inner class SeekForwardGestures : SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            val leftArea: Int
            val rightArea: Int
            val action: Int
            val webVideoFull = this@WebVideoFull
            var guided = false
            val buttonCheck: VfCheck? = if (!webVideoFull.isControlPressed(false) && webVideoFull.controlsPanel != null) webVideoFull.lockCheck else null
            if (!webVideoFull.isControlPressed(false) && webVideoFull.controlsPanel != null && buttonCheck != null && webVideoFull.pipBuilder == null && !buttonCheck.isChecked) {
                val mainActivity = webVideoFull.ownerActivity
                if (mainActivity?.isLandscapeScreen() ?: isLandscape(webVideoFull.ctx)) {
                    leftArea = VideoSettings.landAreaLeft.value
                    rightArea = VideoSettings.landAreaRight.value
                } else {
                    leftArea = VideoSettings.portAreaLeft.value
                    rightArea = VideoSettings.portAreaRight.value
                }
                val x = e.x
                if (x < leftArea) {
                    action = VideoSettings.tapLeft.value
                } else {
                    action =
                        if (x > ((webVideoFull.width - rightArea).toFloat())) VideoSettings.tapRight.value else VideoSettings.tapCenter.value
                }
                guided = true
                if (action == 0) {
                    if (webVideoFull.videoGone) {
                        showToast(webVideoFull.ownerActivity, AppR.string.not_support_video)
                        return true
                    }
                    webVideoFull.skipBack()
                    webVideoFull.doubleTapped = true
                    return true
                }
                if (action == 1) {
                    if (webVideoFull.videoGone) {
                        showToast(webVideoFull.ownerActivity, AppR.string.not_support_video)
                        return true
                    }
                    webVideoFull.skipForward()
                    webVideoFull.doubleTapped = true
                    return true
                }
                if (action == 2) {
                    if (webVideoFull.videoGone) {
                        showToast(webVideoFull.ownerActivity, AppR.string.not_support_video)
                        return true
                    }
                    webVideoFull.togglePlay()
                    webVideoFull.doubleTapped = true
                }
            }
            return guided
        }

        override fun onLongPress(e: MotionEvent) {
            val webVideoFull = this@WebVideoFull
            webVideoFull.longPressed = true
            webVideoFull.showControls(true, false)
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            return this@WebVideoFull.showControls(false, false)
        }
    }











    private fun brightnessProgressListener(): WebVidProgListener {
        return object : WebVidProgListener {
            override fun onLevelSent(level: Int) {
                applyBrightness()
            }
        }
    }


    private fun setBackgroundColorTask(): Runnable {
        return Runnable {
            if (ownerActivity == null) {
                return@Runnable
            }
            layoutRtl = isRtl(ctx)
            setBackgroundColor(0xFF000000.toInt())
            setOnClickListener(frameClick())
            runInBackground(applyOrientationTask())
        }
    }

    private fun frameClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun applyOrientationTask(): Runnable {
        return Runnable {
            ownerActivity?.let { mainActivity ->
                val rotation = VideoSettings.rotation.value
                if (rotation == 1) {
                    ScreenUtil.setActivityOrientation(mainActivity, 7)
                } else if (rotation == 2) {
                    ScreenUtil.setActivityOrientation(mainActivity, 6)
                } else {
                    ScreenUtil.setActivityOrientation(mainActivity, 4)
                }
                val viewGroup = container
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(holdScreenOnTask())
            }
        }
    }

    private fun holdScreenOnTask(): Runnable {
        return Runnable {
            ownerActivity?.let { mainActivity ->
                mainActivity.holdScreenOn(this, true)
                val viewGroup = container
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post { setWindowBrightness() }
            }
        }
    }

    private fun setWindowBrightness() {
        val mainActivity = ownerActivity ?: return
        brightnessState = VideoSettings.brightness.value
        ScreenUtil.applyWindowBrightness(mainActivity.window, VideoSettings.brightness.value, VideoSettings.userBrightness.value)
        val viewGroup = container ?: return
        viewGroup.post { queryVideo() }
    }

    internal fun queryVideo() {
        if (ownerActivity == null) {
            return
        }
        val page = this.page
        if (page != null && !page.deskMode) {
            val videoKind = this.videoKind
            if (videoKind != VideoSource.YOUTUBE) {
                if (videoKind == VideoSource.PAGE) {
                    evalJs(
                        page,
                        "(function(){var val=0;var ele=document.querySelector(\"iframe[src*='youtube']\");if(ele){val=1;}android.onVidResult('onYouType',val);})();",
                        false
                    )
                }
            } else if (!liftShown && liftSpacer1 != null) {
                liftShown = true
                container?.post { updateLiftTask() }
            }
        }
        runInBackground(Runnable { injectWindowOpenJs() })
    }

    private fun injectWindowOpenJs() {
        if (ownerActivity != null) {
            PageScripts.injectWindowOpenJs(page, videoKind, videoUrl, true)
            val viewGroup = container ?: return
            viewGroup.post { buildControls() }
        }
    }

    private fun buildControls() {
        val mainActivity = ownerActivity ?: return
        if (this.sizeFrame == null) {
            val sizeFrame = MySizeFrame(mainActivity)
            val fadeRelative = MyFadeRelative(mainActivity)
            fadeRelative.setAnimTime(100)
            fadeRelative.setTouchable(true)
            fadeRelative.setAutoHide(true)
            fadeRelative.setVisibility(View.GONE)
            sizeFrame.addView(fadeRelative, -1, -1)
            // all buttons and labels are one Compose page (VideoFullControls) inside the fading frame
            val controls = VideoFullControls()
            fadeRelative.addView(VideoFullControlsView(mainActivity, controls), -1, -1)
            this.controls = controls
            this.sizeFrame = sizeFrame
            controlsPanel = fadeRelative
            titleText = controls.title
            backBtn = controls.back
            topRow = controls.topRow
            rotateBtn = controls.rotate
            // the rotation lock only on phones: tablets and foldables turn freely (Android 16 ignores it there)
            controls.rotate.shown = !ScreenUtil.isLargeDevice(ctx)
            zoomBtn = controls.zoom
            loopBtn = controls.next
            speedBtn = controls.speed
            pipBtn = controls.pip
            settingsBtn = controls.settings
        }
        val viewGroup = container ?: return
        viewGroup.post(initControlsTask())
    }

    private fun initControlsTask(): Runnable {
        fun initControlsStep(): Runnable {
            fun buildControlsStep(): Runnable {
                fun startVideoScripts() {
                    if (ownerActivity != null) {
                        runInBackground(Runnable { startVideoJs() })
                        val viewGroup = container ?: return
                        viewGroup.postDelayed(Runnable { clearReloadPending() }, 1000L)
                    }
                }
                return Runnable {
                    initControls()
                    val viewGroup = container
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post { startVideoScripts() }
                }
            }
            return Runnable {
                val sizeFrame: MySizeFrame? = if (seekProgress == null) this.sizeFrame else null
                val mainActivity: MainActivity? = if (seekProgress == null && sizeFrame != null) ownerActivity else null
                if (seekProgress == null && sizeFrame != null && mainActivity != null) {
                    // brightness, volume and seek overlays (content is Compose, see WebVideoProgress)
                    val webVideoProgress = WebVideoProgress(mainActivity)
                    webVideoProgress.build(1)
                    // the pills sit at the top centre under the back button, like OPUM's player (were mid-screen)
                    val pillTop = MainApp.dp64 + MainApp.dp8
                    sizeFrame.addView(webVideoProgress, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also { it.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; it.topMargin = pillTop })
                    val brightProgress = WebVideoProgress(mainActivity)
                    brightProgress.build(2)
                    sizeFrame.addView(brightProgress, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also { it.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; it.topMargin = pillTop })
                    val width = sizeFrame.width
                    val height = sizeFrame.height
                    val guideSize = if (width == 0 || height == 0) 0 else (min(width, height) - (MainApp.dp64 shl 1))
                    val volumeProgress = WebVideoProgress(mainActivity)
                    if (width == 0 || height == 0 || guideSize <= 0) {
                        volumeProgress.build(3, -1)
                    } else {
                        volumeProgress.barWidth = MainApp.dp40 + guideSize
                        volumeProgress.build(3, guideSize)
                    }
                    sizeFrame.addView(volumeProgress, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also { it.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; it.topMargin = pillTop })
                    seekProgress = webVideoProgress
                    this.brightProgress = brightProgress
                    this.volumeProgress = volumeProgress
                }
                val viewGroup = container
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(buildControlsStep())
            }
        }
        return Runnable {
            val controls = this.controls
            if (lockCheck == null && controls != null) {
                lockCheck = controls.lock
                rewindBtn = controls.rewind
                playBtn = controls.play
                forwardBtn = controls.forward
                notiCheck = controls.icons
                downloadBtn = controls.download
                brightBtn = controls.bright
                brightText = controls.brightText
                volumeBtn = controls.volume
                volumeText = controls.volumeText
                liftSpacer1 = controls.lift1
                liftSpacer2 = controls.lift2
                liftSpacer3 = controls.lift3
            }
            val viewGroup = container
            if (viewGroup == null) {
                return@Runnable
            }
            viewGroup.post(initControlsStep())
        }
    }


    internal fun startVideoJs() {
        injectVideoJs()
        scriptPending = false
    }

    internal fun clearReloadPending() {
        reloadPending = false
    }

    private fun noOpTask() {
        videoSize
    }



    private fun unlockClickTask(): Runnable {
        return Runnable {
            clickLocked = false
        }
    }

    internal fun backBtnClick(): OnClickListener {
        fun exitVideo() {
            val activity = frameListener?.activity()
            if (activity != null) {
                activity.pageVideo.exitVideoFrame()
            }
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { exitVideo() }, 100L)
            }
        }
    }


    internal fun injectVideoJsTask() {
        injectVideoJs()
    }

    internal fun hideOnSeekTask(): Runnable {
        fun hideOnSeekNow() {
            hideOnSeek()
        }
        return Runnable {
            if (controlsPanel != null) {
                updateRotateIcon()
                updateLoopIcon()
                if (rewindBtn != null) {
                    updateLift()
                    if (PdfSettings.videoIcon.value && videoReady && !videoGone) {
                        rewindBtn?.shown = true
                        playBtn?.shown = true
                        forwardBtn?.shown = true
                    } else {
                        rewindBtn?.shown = false
                        playBtn?.shown = false
                        forwardBtn?.shown = false
                    }
                    val userBrightness = VideoSettings.userBrightness.value
                    val brightText = this.brightText
                    if (userBrightness) {
                        brightText?.setText(VideoSettings.brightness.value.toString() + "%")
                    } else {
                        brightText?.setText("S")
                    }
                    val progress = brightProgress?.progress
                    volumeText?.setText(progress.toString())
                    val volumeBtn = this.volumeBtn
                    if (progress == 0) {
                        volumeBtn?.setImageResource(AppR.drawable.outline_volume_off_white_24)
                    } else {
                        volumeBtn?.setImageResource(AppR.drawable.outline_volume_up_white_24)
                    }
                }
                controlsPanel?.show(false)
                val videoKind = this.videoKind
                val viewGroup: ViewGroup? = if ((videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED)) container else null
                if ((videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) && viewGroup != null) {
                    viewGroup.postDelayed(Runnable { hideOnSeekNow() }, 200L)
                }
            }
        }
    }

    private fun setVideoDownTask(): Runnable {
        return Runnable {
            setVideoDown(downStateChanged)
        }
    }

    private fun rotationMenuListener(): MyPopupListener {
        return object : MyPopupListener {
            override fun onClose() {
                dismissRotationMenu()
            }

            override fun onItem(view: View?, id: Int): Boolean {
                if (VideoSettings.rotation.value == id) {
                    return true
                }
                val webVideoFull = this@WebVideoFull
                VideoSettings.edit(webVideoFull.ctx) { set(VideoSettings.rotation, id) }
                applyVideoRotation(webVideoFull.ownerActivity)
                webVideoFull.updateRotateIcon()
                return true
            }
        }
    }


    private fun zoomMenuListener(): MyPopupListener {
        return object : MyPopupListener {
            override fun onClose() {
                dismissZoomMenu()
            }

            override fun onItem(view: View?, id: Int): Boolean {
                val length = id % MainConst.videoSizeNames.size
                val ratio = VideoSettings.ratio.value
                val webVideoFull = this@WebVideoFull
                if (ratio == length) {
                    webVideoFull.controlsPanel?.let { controlsPanel ->
                        controlsPanel.hide(false)
                        return true
                    }
                } else {
                    VideoSettings.edit(webVideoFull.ctx) { set(VideoSettings.ratio, length) }
                    webVideoFull.applyPageZoom()
                    webVideoFull.controlsPanel?.hide(false)
                }
                return true
            }
        }
    }

    internal inner class DismissRotationMenuClick : OnClickListener {

        private fun rotationMenuStep() {
            val rotateBtn = this@WebVideoFull.rotateBtn
            if (rotateBtn == null) {
                return
            }
            if (this@WebVideoFull.rotationMenu == null) {
                dismissRotationMenu()
                val controlsPanel = this@WebVideoFull.controlsPanel
                controlsPanel?.setAutoHide(false)
                val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                popMenuItems.add(PopMenuItem(0, AppR.string.rotation, VideoSettings.rotation.value == 0))
                popMenuItems.add(PopMenuItem(1, AppR.string.view_port, VideoSettings.rotation.value == 1))
                popMenuItems.add(PopMenuItem(2, AppR.string.view_land, VideoSettings.rotation.value == 2))
                val rotationMenu = MyPopupMenu(
                    ownerActivity,
                    container,
                    rotateBtn.anchor,
                    popMenuItems,
                    true,
                    rotationMenuListener()
                )
                this@WebVideoFull.rotationMenu = rotationMenu
                ownerActivity?.popupMenu = rotationMenu
                container?.post { hideTopLaterNow() }
            }
            postLayout()
        }

        override fun onClick(view: View?) {
            if (clickLocked) {
                return
            }
            clickLocked = true
            val viewGroup = container ?: return
            viewGroup.postDelayed({ rotationMenuStep() }, 100L)
        }
    }


    private fun speedMenuListener(): MyPopupListener {
        fun applyRate() {
            val pendingRate = this.pendingRate
            this.pendingRate = 0.0f
            if ((pendingRate).compareTo(0.0f) == 0 || page == null) {
                return
            }
            evalJs(page, "myVidRat2(" + pendingRate + ");", false)
        }
        return object : MyPopupListener {
            override fun onClose() {
                dismissSpeedMenu()
            }

            override fun onItem(view: View?, id: Int): Boolean {
                val pendingSpeed = this@WebVideoFull.pendingSpeed
                this@WebVideoFull.pendingSpeed = 0.0f
                val pendingRate: kotlin.Float = SPEEDS[id % 8]
                if ((pendingRate).compareTo(pendingSpeed) != 0) {
                    this@WebVideoFull.pendingRate = pendingRate
                    container?.let { viewGroup ->
                        viewGroup.postDelayed(Runnable { applyRate() }, 500L)
                        return true
                    }
                }
                return true
            }
        }
    }



    internal inner class BrightDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            dismissBrightDialog()
        }
    }


    internal inner class AudioDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            dismissAudioDialog()
        }
    }

    private fun evalJsTask(): Runnable {
        return Runnable {
            evalJs(page, "myChkPlay();", false)
        }
    }


    private fun zoomBtnClick(): OnClickListener {
        fun zoom() {
            val zoomBtn = this.zoomBtn ?: return
            if (pinchShrink) {
                showToast(ownerActivity, AppR.string.not_support_video)
            } else if (this.zoomMenu == null) {
                dismissZoomMenu()
                controlsPanel?.setAutoHide(false)
                val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                val length = MainConst.videoSizeNames.size
                var index = 0
                while (true) {
                    var loop = true
                    if (index >= length) {
                        break
                    }
                    val nameRes = MainConst.videoSizeNames[index]
                    if (index != VideoSettings.ratio.value) {
                        loop = false
                    }
                    popMenuItems.add(PopMenuItem(index, nameRes, loop))
                    index++
                }
                val zoomMenu = MyPopupMenu(
                    ownerActivity,
                    container,
                    zoomBtn.anchor,
                    popMenuItems,
                    true,
                    zoomMenuListener()
                )
                this.zoomMenu = zoomMenu
                ownerActivity?.popupMenu = zoomMenu
                container?.post { hideTopIfZoomMenu() }
            }
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { zoom() }, 100L)
            }
        }
    }

    private fun applyVideoSizeTask() {
        setIconPlay(videoPaused)
        if (pipBuilder != null) {
            applyVideoSize(false, false)
        }
    }

    private fun dismissSpeedMenuTask() {
        val speedBtn = this.speedBtn
        val rateValue = this.rateValue
        this.rateValue = 0.0f
        if (this.speedMenu == null) {
            dismissSpeedMenu()
            if (speedBtn != null) {
                this.controlsPanel?.setAutoHide(false)
                val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                var index = 0
                while (true) {
                    val speeds: FloatArray = SPEEDS
                    if (index >= 8) {
                        break
                    }
                    val rate = speeds[index]
                    if (index == 3) {
                        popMenuItems.add(
                            PopMenuItem(
                                index,
                                AppR.string.normal_rate,
                                (rate).compareTo(rateValue) == 0
                            )
                        )
                    } else {
                        popMenuItems.add(PopMenuItem(rate.toString(), (rate).compareTo(rateValue) == 0, index))
                    }
                    index++
                }
                pendingSpeed = rateValue
                val speedMenu = MyPopupMenu(
                    ownerActivity,
                    container,
                    speedBtn.anchor,
                    popMenuItems,
                    true,
                    speedMenuListener()
                )
                this.speedMenu = speedMenu
                ownerActivity?.popupMenu = speedMenu
                container?.post { hideTopIfSpeedMenuTask() }
            }
        }
        pageBusy = false
    }


    private fun resetVideoSize() {
        val videoSizeText = this.videoSizeText
        this.videoSizeText = null
        videoWidth = 0
        videoHeight = 0
        var pinchScale = -1.0f
        if (!videoSizeText.isNullOrEmpty() && videoSizeText != "0") {
            val sizeParts = videoSizeText.split("/".toRegex()).dropLastWhile { it.isEmpty() }
            if (sizeParts.size != 2) {
                pinchScale = 0.0f
            } else {
                val videoWidthPx: Int = parsePx(sizeParts[0])
                val videoHeightPx: Int = parsePx(sizeParts[1])
                if (videoWidthPx == 0 || videoHeightPx == 0) {
                    pinchScale = 0.0f
                } else {
                    videoWidth = videoWidthPx
                    videoHeight = videoHeightPx
                    pinchScale = videoHeightPx.toFloat() / videoWidthPx
                }
            }
        }
        this.pinchScale = pinchScale
        pinchApplied = true
        val pinchShrink = pinchScale < 0.0f
        this.pinchShrink = pinchShrink
        if (pinchShrink) {
            return
        }
        applyPageZoom()
    }

    private fun loopBtnClick(): OnClickListener {
        fun loop() {
            val webVideoFull = this@WebVideoFull
            val context = webVideoFull.ctx ?: return
            if (webVideoFull.videoGone) {
                showToast(webVideoFull.ownerActivity, AppR.string.not_support_video)
                webVideoFull.postLayout()
                return
            }
            val loop = !VideoSettings.loop.value
            VideoSettings.edit(context) { set(VideoSettings.loop, loop) }
            webVideoFull.updateLoopIcon()
            if (VideoSettings.loop.value) {
                showToast(webVideoFull.ownerActivity, AppR.string.repeat_on)
            } else {
                showToast(webVideoFull.ownerActivity, AppR.string.repeat_off)
            }
            webVideoFull.setVideoLoop(VideoSettings.loop.value)
            webVideoFull.postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { loop() }, 100L)
            }
        }
    }


    private fun hideOnSeekEvent() {
        hideOnSeek()
    }

    private fun hideOnSeekDialog() {
        hideOnSeek()
    }

    private fun handleMoveNow() {
        try {
            handleMove()
        } catch (e: Exception) {
            AppLog.skipped("WebVideoFull.handleMoveNow", e)
        }
    }



    private fun speedBtnClick(): OnClickListener {
        fun speed() {
            if (videoGone) {
                showToast(ownerActivity, AppR.string.not_support_video)
            } else {
                videoRate
            }
            postLayout()
        }
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickLocked) {
                    return
                }
                clickLocked = true
                val viewGroup = container ?: return
                viewGroup.postDelayed(Runnable { speed() }, 100L)
            }
        }
    }

    init {
        this.hideRunnable = applyBrightnessTask()
        this.moveRunnable = Runnable { handleMoveNow() }
        this.longPressRunnable = Runnable { finishGestureNow() }
    }

    /** Asks the page's video script for the current position (once), unless it is already known. */
    internal fun requestPosition() {
        if (videoGone || videoPosition >= 0 || positionRequested) return
        val page = this.page ?: return
        positionRequested = true
        evalJs(page, if (duration > 0) "myVidPos();" else "myVidTime();", true)
    }

    val videoRate: Unit

        get() {
            val webPage = this.page
            if (webPage == null || this.pageBusy) {
                return
            }
            this.pageBusy = true
            evalJs(webPage, "myVidRate();", false)
        }

    val videoSize: Unit

        get() {
            if (this.pipBuilder != null) return
            val webPage = this.page ?: return
            evalJs(webPage, "myVidSize();", false)
        }









    private fun setVideoPaused(pausedState: Boolean) {
        if (clickLocked) {
            return
        }
        clickLocked = true
        this.pausedState = pausedState
        val viewGroup = container ?: return
        viewGroup.postDelayed({ restartPlaybackTask() }, 100L)
    }








    fun initControls() {
        if (sizeFrame != null) {
            setTitle(videoTitle)
            sizeFrame?.setListener(videoSizeListener())
            controlsPanel?.setVisibleListener(controlsVisibleListener())
            seekProgress?.start(1, brightnessProgressListener())
            brightProgress?.start(2, null)
            volumeProgress?.start(3, volumeProgressListener())
            backBtn?.setOnClickListener(backBtnClick())
            updateRotateIcon()
            rotateBtn?.setOnClickListener(DismissRotationMenuClick())
            zoomBtn?.setOnClickListener(zoomBtnClick())
            updateLoopIcon()
            loopBtn?.setOnClickListener(loopBtnClick())
            speedBtn?.setOnClickListener(speedBtnClick())
            pipBtn?.setOnClickListener(enterPipModeClick())
            settingsBtn?.setOnClickListener(setNotiClick())
            lockCheck?.setCheckArea(true)
            lockCheck?.setOnClickListener(lockIntentClick())
            rewindBtn?.setOnClickListener(seekBackClick())
            playBtn?.setOnClickListener(togglePlayClick())
            forwardBtn?.setOnClickListener(seekForwardClick())
            notiCheck?.setAlpha(if (PdfSettings.videoIcon.value) 1.0f else 0.4f)
            notiCheck?.setChecked(PdfSettings.videoIcon.value, false)
            notiCheck?.setOnClickListener(setIconShowClick())
            downloadBtn?.setOnClickListener(DownloadClick())
            brightBtn?.setOnClickListener(showBrightDialogClick())
            volumeBtn?.setOnClickListener(showAudioDialogClick())
            gestures = GestureDetector(ctx, SeekForwardGestures())
            setIconShow(PdfSettings.videoIcon.value)
            if (videoKind == VideoSource.YOUTUBE && !liftShown && liftSpacer1 != null) {
                liftShown = true
                container?.post { updateLiftTask() }
            }
            addView(sizeFrame, LayoutParams(MATCH_PARENT, MATCH_PARENT).also { it.bottomMargin = gestureLift })
            val guidePlayer = VideoSettings.guidePlayer.value
            if (!guidePlayer) {
                if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value) {
                    guides.showLongPressGuide(false)
                    return
                }
                return
            }
            if (!guidePlayer || guides.doubleTapGuide != null || sizeFrame == null) return
            val viewGroup = container ?: return
            viewGroup.post { guides.showDoubleTapGuideTask() }
        }
    }


    /** Watches the full-screen video (assets/js/video_full.js, with the YouTube parts on YouTube). */
    fun injectVideoJs() {
        val page = this.page ?: return
        val youTube = videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED
        val script = JsAssets.fill(
            "video_full",
            "youVars" to if (youTube) JsAssets.text("video_full_youtube_vars") else "",
            "youWatch" to if (youTube) JsAssets.text("video_full_youtube_watch") else "",
            "loop" to VideoSettings.loop.value.toString(),
            "resume" to if (videoKind == VideoSource.YOUTUBE) "if(psd){vdEle.play();}" else ""
        )
        evalJs(page, script, true)
    }



    fun markVideoGone() {
        if (pipBuilder != null) {
            return
        }
        videoGone = true
        duration = -1L
        videoPosition = -1L
        seekTarget = -1L
    }

    fun postLayout() {
        val viewGroup = container ?: return
        viewGroup.postDelayed(unlockClickTask(), 100L)
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(ctx, runnable)
    }





    override fun setupFrame(title: String?, downloadable: Boolean, videoFrameListener: VideoFrameListener?) {
        videoTitle = title
        frameListener = videoFrameListener
        setTitle(title)
        setVideoDown(downloadable)
        val viewGroup = container ?: return
        viewGroup.post(setBackgroundColorTask())
    }

    fun applyVideoSize(manualSize: Boolean, manual: Boolean) {
        if (ctx == null) {
            return
        }
        var videoWidth = this.videoWidth
        var videoHeight = this.videoHeight
        if (videoWidth == 0 || videoHeight == 0) {
            videoWidth = 1280
            videoHeight = 720
        }
        val builder = android.app.PictureInPictureParams.Builder()
        pipBuilder = builder
        builder.setAspectRatio(Rational(videoWidth, videoHeight))
        if (!manualSize || manual) {
            runInBackground { setPipParamTask(manualSize) }
        } else {
            setPipParam2(manualSize)
        }
    }

    override fun showVideo(
        mainActivity: MainActivity?,
        viewGroup: ViewGroup?,
        webNestView: WebNestView?,
        pageUrl: String?,
        mode: VideoSource,
        view: View?,
        customViewCallback: CustomViewCallback?
    ) {
        if (viewGroup == null || webNestView == null) {
            return
        }
        scriptPending = true
        ownerActivity = mainActivity
        container = viewGroup
        page = webNestView
        videoUrl = pageUrl
        videoKind = mode
        touchView = view
        viewCallback = customViewCallback
        reloadPending = true
        sizeKnown = true
        duration = -1L
        videoPosition = -1L
        seekTarget = -1L
        if (mode == VideoSource.YOUTUBE) {
            bottomInset = MainApp.dp64 + MainApp.dp16
        } else {
            bottomInset = MainApp.dp64
        }
        cutOut = VideoSettings.cutOut.value
        // On the browser screen the full-screen video goes into the Compose overlay stack (top band), so it
        // covers the bars, which are Compose layers above the page body now.
        val stack = (viewGroup as? ch.opumlabs.opumbrowser.view.MyWebBody)?.overlays
        if (stack != null) stack.addView(this, -1, -1) else viewGroup.addView(this, -1, -1)
        // the page's video (with its own controls) and OPUM's controls end above the gesture area
        gestureLift = gestureAreaHeight(viewGroup)
        bottomInset += gestureLift
        addView(touchView, LayoutParams(MATCH_PARENT, MATCH_PARENT).also { it.bottomMargin = gestureLift })
    }



    override fun updateDownIcon() {
        val videoKind = this.videoKind
        var found = false
        val canDownload = !(videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED)
        if (downloadBtn != null && canDownload && PdfSettings.videoIcon.value && lockCheck?.isChecked != true) {
            found = true
        }
        if (canDownload == downloadable && found == downShown) {
            return
        }
        downStateChanged = true
        val viewGroup = container ?: return
        viewGroup.post(setVideoDownTask())
    }


    /**
     * Enters picture-in-picture (Android 8+, when allowed); `manual` = requested by the user
     * (shows hints), otherwise automatic on leaving the app when VideoSettings.pipOnHome.value is on.
     */
    override fun enterPipMode(manual: Boolean) {
        if (ownerActivity == null || !(manual || VideoSettings.pipOnHome.value) || pipAuto) {
            return
        }
        if (lacksPermission(ctx, AppPermission.PICTURE_IN_PICTURE)) {
            if (manual) {
                openPermissionScreen(ownerActivity, AppPermission.PICTURE_IN_PICTURE)
            }
            return
        }
        // YouTube: the full-screen video itself goes into the PiP window (2026-12-09). The old separate embedded
        // player is refused by YouTube in apps ("This video is unavailable", error 152-4); YouTube would also leave
        // full screen as the window shrinks, so youtube_pip_hold keeps it until PiP ends.
        if (videoKind == VideoSource.YOUTUBE) evalJs(page, JsAssets.text("youtube_pip_hold"), true)
        if (controlsPanel != null) {
            controlsPanel?.hide(false)
        }
        dismissBrightDialog()
        dismissAudioDialog()
        dismissRotationMenu()
        dismissZoomMenu()
        dismissSpeedMenu()
        applyGestureLift(0)
        applyVideoSize(true, manual)
    }

    /**
     * Bottom margin of the page's video and of OPUM's controls: [gestureLift] above the gesture area in full screen,
     * 0 in the PiP window (2026-12-09: the margin stayed and the picture sat smaller in the window, on every site).
     */
    private fun applyGestureLift(lift: Int) {
        for (view in listOf(touchView, sizeFrame)) {
            val params = view?.layoutParams as? MarginLayoutParams ?: continue
            if (params.bottomMargin == lift) continue
            params.bottomMargin = lift
            view.layoutParams = params
        }
    }


    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        val viewGroup: ViewGroup?
        if (VideoSettings.guidePlayer.value || guides.doubleTapGuide != null || guides.longPressGuide != null || pipBuilder != null || event == null || seekProgress == null || brightProgress == null || volumeProgress == null) {
            return super.dispatchTouchEvent(event)
        }
        if (touchHandled) {
            resetTouch()
            return true
        }
        val lockCheck = this.lockCheck
        if (lockCheck != null && lockCheck.isChecked) {
            resetTouch()
            gestures?.onTouchEvent(event)
            this.lockCheck?.onTouchEvent(event)
            return true
        }
        if (doubleTapped) {
            resetTouch()
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
                doubleTapped = false
            }
            gestures?.onTouchEvent(event)
            return true
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            resetTouch()
            val videoKind = this.videoKind
            if ((videoKind != VideoSource.YOUTUBE && videoKind != VideoSource.YOUTUBE_EMBED) || (!youExpanded && !youDialog)) {
                this.downX = event.x
                this.downY = event.y
                val controlsPanel = this.controlsPanel
                if (controlsPanel == null || controlsPanel.visibility != View.VISIBLE || (!inZone(
                        this.downX.toInt(),
                        this.downY.toInt()
                    ) && !isControlPressed(true))) {
                    val downX = this.downX
                    if (downX >= MainApp.dp20) {
                        val width = getWidth()
                        val dp20Px = MainApp.dp20
                        if (downX <= width - dp20Px) {
                            val downY = this.downY
                            if (downY >= dp20Px && downY <= getHeight() - MainApp.dp20) {
                                touchMoved = true
                                videoPosition = -1L
                            }
                        }
                    }
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_UP) {
            lastEvent = null
            if (!touchHandled) {
                touchHandled = true
                lastGesture = gesture
                lastSeekBase = seekBase
                viewGroup = container
                if (viewGroup != null) {
                    val runnable = longPressRunnable
                    viewGroup.removeCallbacks(runnable)
                    container?.post(runnable)
                }
            }
            resetTouch()
        } else if (actionMasked == MotionEvent.ACTION_MOVE) {
            setTouchMove(event)
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            lastEvent = null
            if (!touchHandled) {
                touchHandled = true
                lastGesture = gesture
                lastSeekBase = seekBase
                viewGroup = container
                if (viewGroup != null) {
                    val runnable = longPressRunnable
                    viewGroup.removeCallbacks(runnable)
                    container?.post(runnable)
                }
            }
            resetTouch()
        }
        gestures?.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    override fun onPipEnded() {
        pipBuilder = null
        applyGestureLift(gestureLift)
        if (videoKind == VideoSource.YOUTUBE) evalJs(page, JsAssets.text("youtube_pip_release"), true)
        enterPip()
        val viewGroup = container ?: return
        viewGroup.post { applyWindowBrightness() }
    }


    override fun onPermissionResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != RequestCode.UNLOCK) {
            return false
        }
        if (resultCode != Activity.RESULT_OK) {
            return true
        }
        setTouchLock(false)
        return true
    }


    override fun onMediaKey(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_HEADSETHOOK || keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            if (controlsPanel != null && gesture != 3) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                    return true
                }
                togglePlay()
                return true
            }
        } else if (keyCode == KeyEvent.KEYCODE_MEDIA_STOP) {
            if (controlsPanel != null && gesture != 3) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                    return true
                }
                setVideoPaused(true)
                return true
            }
        } else if (keyCode != KeyEvent.KEYCODE_MEDIA_PLAY) {
            if (keyCode != KeyEvent.KEYCODE_MEDIA_PAUSE) {
                return false
            }
            if (controlsPanel != null) {
                if (videoGone) {
                    showToast(ownerActivity, AppR.string.not_support_video)
                    return true
                }
                setVideoPaused(true)
                return true
            }
        } else if (controlsPanel != null && gesture != 3) {
            if (videoGone) {
                showToast(ownerActivity, AppR.string.not_support_video)
                return true
            }
            setVideoPaused(false)
            return true
        }
        return true
    }


    override val videoType: VideoSource
        get() {
        return this.videoKind
    }

    override fun consumesBack(): Boolean {
        if (topHidePending || menuHidePending) {
            return true
        }
        val dialogSeekBright = brightDialog
        if (dialogSeekBright != null && dialogSeekBright.isOpen()) {
            return true
        }
        val dialogSeekAudio = audioDialog
        return dialogSeekAudio != null && dialogSeekAudio.isOpen()
    }


    override fun scriptLoaded() {
        scriptPending = false
    }


    override fun isReloadPending(): Boolean {
        return reloadPending
    }


    override fun isDialogOpen(): Boolean {
        return dialogOpen
    }


    override fun isBusy(): Boolean {
        val dialogSeekBright = brightDialog
        if (dialogSeekBright != null && dialogSeekBright.isShownNow()) {
            return true
        }
        val dialogSeekAudio = audioDialog
        if (dialogSeekAudio == null || !dialogSeekAudio.isShownNow()) {
            return scriptPending
        }
        return true
    }


    override fun hasSeekDialog(): Boolean {
        return !(brightDialog == null && audioDialog == null)
    }


    override fun isInPip(): Boolean {
        return pipBuilder != null
    }

    override fun hideMenus() {
        dismissRotationMenu()
        dismissZoomMenu()
        dismissSpeedMenu()
        controlsPanel?.hide(false)
    }

    override fun stopPipAuto() {
        if (pipAuto) {
            pipAuto = false
            val viewGroup = container
            if (viewGroup == null) {
                return
            } else {
                viewGroup.postDelayed(evalJsTask(), 500L)
            }
        }
        applyShowTime()
        if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value) {
            guides.showLongPressGuide(false)
        }
        val cutOut = this.cutOut
        val newCutOut = VideoSettings.cutOut.value
        if (cutOut != newCutOut) {
            this.cutOut = newCutOut
            val viewGroup = container ?: return
            viewGroup.post { applyDisplayCutout() }
        }
    }

    override fun onVideoInfo(hasVideo: Boolean, paused: Boolean, duration: String?) {
        videoReady = true
        if (!hasVideo || duration.isNullOrEmpty() || "undefined" == duration) {
            markVideoGone()
        } else {
            var durationMs = (TextFormat.parseFloatSafe(duration) * 1000.0f).toLong()
            if (durationMs < 0) {
                durationMs = 0
            }
            this.duration = durationMs
        }
        videoPaused = paused
        container?.post { applyVideoSizeTask() }
        if (pipPending) {
            pipPending = false
            enterPip()
        }
        if (pipOnReady) {
            pipOnReady = false
            container?.postDelayed({ enterPipMode(true) }, 300L)
        }
    }

    /** Messages from the page's video script (state, duration, position, rate, size, YouTube UI).  */
    override fun onVideoEvent(event: String?, eventValue: String?) {
        if (event.isNullOrEmpty()) {
            return
        }
        when (event) {
            "onYouType" -> if ("1" == eventValue) {
                videoKind = VideoSource.YOUTUBE_EMBED
                val activity = frameListener?.activity()
                if (activity != null && activity.videoFrame != null) {
                    activity.videoState.videoMode = VideoSource.YOUTUBE_EMBED
                }
                if (downloadable) {
                    downloadable = false
                    if (downloadBtn != null && container != null) {
                        container?.post { hideDownloadBtnTask() }
                    }
                }
            }

            "onVidPaused" -> {
                videoPaused = "1" == eventValue
                if (container != null) {
                    container?.post { applyVideoSizeTask() }
                }
            }

            "onVidDur" -> {
                if (videoGone) {
                    return
                }
                if (eventValue.isNullOrEmpty() || "undefined" == eventValue) {
                    markVideoGone()
                } else {
                    duration = max((TextFormat.parseFloatSafe(eventValue) * 1000.0f).toLong(), 0L)
                }
            }

            "onVidPos" -> {
                positionRequested = false
                if (videoGone) {
                    return
                }
                if (eventValue.isNullOrEmpty() || "undefined" == eventValue) {
                    markVideoGone()
                    return
                }
                var position = (TextFormat.parseFloatSafe(eventValue) * 1000.0f).toLong()
                position = max(min(position, duration), 0L)
                videoPosition = position
                seekTarget = -1L
            }

            "onVidRate" -> if (speedBtn != null) {
                val rate: kotlin.Float = TextFormat.parseFloatOr(eventValue, 1.0f)
                rateValue = rate
                if (container != null) {
                    container?.post { dismissSpeedMenuTask() }
                    rememberRate(rate)
                }
            }

            "onVidRat2" -> if (eventValue.isNullOrEmpty() || "0" == eventValue) {
                markVideoGone()
            } else {
                rememberRate(TextFormat.parseFloatOr(eventValue, 1.0f))
            }

            "onVidSize" -> {
                videoSizeText = eventValue
                runInBackground(Runnable { resetVideoSize() })
            }

            "onYouCon" -> {
                if ((videoKind != VideoSource.YOUTUBE && videoKind != VideoSource.YOUTUBE_EMBED) || PdfSettings.iconLong.value) {
                    youContinue = false
                    return
                }
                youContinue = "1" == eventValue
                if (!youContinue && container != null) {
                    container?.post { hideControlsUnlessContinue() }
                }
            }

            "onYouExp" -> {
                youExpanded = "visible" == eventValue
                if (youExpanded && container != null) {
                    container?.post { hideOnSeekEvent() }
                }
            }

            "onVidSeek" -> if ("1" == eventValue) {
                videoSeeked = true
            } else if (container != null) {
                container?.postDelayed({ clearSeekTask() }, 100L)
            }

            else -> {}
        }

    }

    /** Remembers the playback speed for YouTube-type players when speed memory is on.  */
    private fun rememberRate(rate: kotlin.Float) {
        if ((videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) && MainUtil.hasVideoButton() && ZtwoSettings.youSpeedRate.value.compareTo(rate) != 0
        ) {
            ZtwoSettings.editLocal { set(ZtwoSettings.youSpeedRate, rate) }
            putSpeedRate(ctx, rate)
        }
    }

    override fun onSeekResult(position: String?, duration: String?) {
        positionRequested = false
        if (videoGone) {
            return
        }
        if (position.isNullOrEmpty() || "undefined" == position) {
            markVideoGone()
            return
        }
        var positionMs = (TextFormat.parseFloatSafe(position) * 1000.0f).toLong()
        if (positionMs < 0) {
            positionMs = 0
        }
        this.duration = positionMs
        var durationMs = (TextFormat.parseFloatSafe(duration) * 1000.0f).toLong()
        val durationNow = this.duration
        if (durationMs > durationNow) {
            durationMs = durationNow
        }
        val videoPosition = if (durationMs >= 0) durationMs else 0L
        this.videoPosition = videoPosition
        seekTarget = -1L
    }

    override fun setTitle(title: String?) {
        videoTitle = title
        if (videoKind != VideoSource.YOUTUBE) return
        val textView = titleText ?: return
        textView.setText(title)
        if (!PdfSettings.videoIcon.value || lockCheck?.isChecked == true) {
            titleText?.shown = false
        } else {
            titleText?.shown = true
        }
    }

    override fun setUrl(pageUrl: String?) {
        if (MainUtil.sameObject(videoUrl, pageUrl)) {
            return
        }
        videoUrl = pageUrl
        duration = -1L
        videoPosition = -1L
        seekTarget = -1L
        val viewGroup = container ?: return
        viewGroup.postDelayed({ noOpTask() }, 800L)
    }

    override fun setVideoDown(downloadable: Boolean) {
        var downloadable = downloadable
        val videoKind = this.videoKind
        if (videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) {
            this.downloadable = false
            downloadable = false
        } else {
            this.downloadable = downloadable
        }
        val downloadBtn = this.downloadBtn ?: return
        if (downloadable && PdfSettings.videoIcon.value && lockCheck?.isChecked != true) {
            downShown = true
            downloadBtn.shown = true
        } else {
            downShown = false
            downloadBtn.shown = false
        }
    }

    override fun setYouDialog(rateOff: Boolean) {
        youDialog = rateOff
        if (!rateOff) return
        val viewGroup = container ?: return
        viewGroup.post { hideOnSeekDialog() }
    }

    override fun releaseFrame() {
        updateAutoPip(closing = true)
        dismissBrightDialog()
        dismissAudioDialog()
        dismissRotationMenu()
        dismissZoomMenu()
        dismissSpeedMenu()
        ownerActivity?.let { mainActivity ->
            mainActivity.holdScreenOn(this, false)
            ownerActivity = null
        }
        this.sizeFrame?.let { sizeFrame ->
            sizeFrame.sizeCallback = null
            this.sizeFrame = null
        }
        this.controlsPanel?.let { controlsPanel ->
            controlsPanel.release()
            this.controlsPanel = null
        }
        this.backBtn?.let { backBtn ->
            backBtn.clearClick()
            this.backBtn = null
        }
        this.rotateBtn?.let { rotateBtn ->
            rotateBtn.clearClick()
            this.rotateBtn = null
        }
        this.zoomBtn?.let { zoomBtn ->
            zoomBtn.clearClick()
            this.zoomBtn = null
        }
        this.loopBtn?.let { loopBtn ->
            loopBtn.clearClick()
            this.loopBtn = null
        }
        this.speedBtn?.let { speedBtn ->
            speedBtn.clearClick()
            this.speedBtn = null
        }
        this.pipBtn?.let { pipBtn ->
            pipBtn.clearClick()
            this.pipBtn = null
        }
        this.settingsBtn?.let { settingsBtn ->
            settingsBtn.clearClick()
            this.settingsBtn = null
        }
        this.lockCheck?.let { lockCheck ->
            lockCheck.clearClick()
            this.lockCheck = null
        }
        this.rewindBtn?.let { rewindBtn ->
            rewindBtn.clearClick()
            this.rewindBtn = null
        }
        this.playBtn?.let { playBtn ->
            playBtn.clearClick()
            this.playBtn = null
        }
        this.forwardBtn?.let { forwardBtn ->
            forwardBtn.clearClick()
            this.forwardBtn = null
        }
        this.notiCheck?.let { notiCheck ->
            notiCheck.clearClick()
            this.notiCheck = null
        }
        this.downloadBtn?.let { downloadBtn ->
            downloadBtn.clearClick()
            this.downloadBtn = null
        }
        this.brightBtn?.let { brightBtn ->
            brightBtn.clearClick()
            this.brightBtn = null
        }
        this.volumeBtn?.let { volumeBtn ->
            volumeBtn.clearClick()
            this.volumeBtn = null
        }
        seekProgress?.let { webVideoProgress ->
            webVideoProgress.release()
            seekProgress = null
        }
        this.brightProgress?.let { brightProgress ->
            brightProgress.release()
            this.brightProgress = null
        }
        this.volumeProgress?.let { volumeProgress ->
            volumeProgress.release()
            this.volumeProgress = null
        }
        guides.doubleTapGuide?.let { doubleTapGuide ->
            doubleTapGuide.release()
            guides.doubleTapGuide = null
        }
        guides.longPressGuide?.let { longPressGuide ->
            longPressGuide.release()
            guides.longPressGuide = null
        }
        ctx = null
        page = null
        videoUrl = null
        frameListener = null
        titleText = null
        topRow = null
        brightText = null
        liftSpacer1 = null
        liftSpacer2 = null
        liftSpacer3 = null
        volumeText = null
        videoTitle = null
        gestures = null
        pipBuilder = null
        val viewGroup = container ?: return
        (viewGroup as? ch.opumlabs.opumbrowser.view.MyWebBody)?.overlays?.removeView(this)
        viewGroup.removeView(this)
        container = null
    }

    override fun exitCustomView() {
        updateAutoPip(closing = true)
        viewCallback?.let { customViewCallback ->
            customViewCallback.onCustomViewHidden()
            viewCallback = null
        }
        touchView?.let { view ->
            removeView(view)
            touchView = null
        }
        val sb = StringBuilder("(function(){")
        val videoKind = this.videoKind
        if (videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) {
            sb.append("if(youConOsb){youConOsb.disconnect();youConOsb=null;}if(youExpOsb){youExpOsb.disconnect();youExpOsb=null;}")
        }
        sb.append("if(vdEle){vdEle.removeEventListener('playing',myVidPlaying);vdEle.removeEventListener('pause',myVidPaused);vdEle.removeEventListener('seeking',myVidSeeking);vdEle.removeEventListener('seeked',myVidSeeked);vdEle.removeEventListener('timeupdate',myVidDur);vdEle=null;}})();")
        evalJs(page, sb.toString(), true)
    }

    override fun cancelHides() {
        topHidePending = false
        menuHidePending = false
    }

    override fun pipSkipForward() {
        if (pipBuilder == null) {
            return
        }
        if (videoGone) {
            showToast(ownerActivity, AppR.string.not_support_video)
        } else {
            skipForward()
        }
    }

    override fun pipSkipBack() {
        if (pipBuilder == null) {
            return
        }
        if (videoGone) {
            showToast(ownerActivity, AppR.string.not_support_video)
        } else {
            skipBack()
        }
    }

    override fun pipTogglePlay() {
        if (pipBuilder == null) {
            return
        }
        if (videoGone) {
            showToast(ownerActivity, AppR.string.not_support_video)
        } else {
            // youtube_pip_hold lets this pause through (other pauses in PiP are YouTube's own and get undone)
            if (videoKind == VideoSource.YOUTUBE) evalJs(page, "window.__opumPauseOk=Date.now();", true)
            togglePlay()
        }
    }

    companion object {
        val SPEEDS: FloatArray = floatArrayOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        @JvmStatic
        fun parsePx(valueText: String?): Int {
            if (!valueText.isNullOrEmpty()) {
                if (!valueText.endsWith("px")) {
                    return parseIntSafe(valueText)
                }
                if (valueText.length >= 3) {
                    return parseIntSafe(valueText.substring(0, valueText.length - 2))
                }
            }
            return 0
        }
    }
}
