package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import android.view.Gravity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyDesktopMode
import ch.opumlabs.opumbrowser.main.ScreenUtil.setActivityOrientation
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
import ch.opumlabs.opumbrowser.main.MainApp
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.view.MyWebBody
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.web.WebVideoFrame
import android.view.GestureDetector
import android.webkit.WebChromeClient.CustomViewCallback
import ch.opumlabs.opumbrowser.web.WebVideoFrame.VideoFrameListener
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.View.OnTouchListener
import ch.opumlabs.opumbrowser.web.WebVideoImage
import android.content.Context
import android.view.View
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData

class WebVideoImage(var ctx: Context?) : WebVideoFrame(ctx) {
    var hostActivity: MainActivity? = null
    var parentView: ViewGroup? = null
    var webNest: WebNestView? = null
    var customView: View? = null
    var customCallback: CustomViewCallback? = null
    var frameListener: VideoFrameListener? = null
    var downButton: IconButton? = null
    var videoState: VideoSource = VideoSource.PAGE
    var hideTime: Long = 0
    var showTime: Long = 0
    var controlsHidden: Boolean = false
    var downEnabled: Boolean = false
    var scriptPending: Boolean = false
    var clickBusy: Boolean = false
    var tapDetector: GestureDetector? = null
    var hideRunnable: Runnable?
    var downShown: Boolean = false

    internal inner class DownButtonTouch : OnTouchListener {
        override fun onTouch(view: View?, event: MotionEvent?): Boolean {
            if (event == null) {
                return false
            }
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                val viewGroup = parentView ?: return false
                viewGroup.removeCallbacks(this@WebVideoImage.hideRunnable)
                return false
            }
            if (actionMasked != MotionEvent.ACTION_UP && actionMasked != MotionEvent.ACTION_CANCEL) {
                return false
            }
            scheduleHide()
            return false
        }
    }

    private fun scheduleHideNow() {
        if (videoState != VideoSource.INSTAGRAM || frameListener == null) {
            scriptPending = false
            return
        }
        val context = ctx
        if (this.downButton == null && context != null) {
            val button = IconButton(context)
            this.downButton = button
            this.downButton?.applyColors(0xA1000000.toInt(), 0xA1757575.toInt())
            this.downButton?.applyRadii(MainApp.dp16.toFloat(), MainApp.dp20.toFloat())
            this.downButton?.setImageResource(R.drawable.outline_download_white_24)
            val downEnabled = this.downEnabled
            val downButton = this.downButton
            if (downEnabled) {
                downButton?.setVisibility(View.VISIBLE)
                scheduleHide()
            } else {
                downButton?.setVisibility(View.GONE)
            }
            this.downButton?.setOnTouchListener(DownButtonTouch())
            this.downButton?.setOnClickListener(downButtonClick())
            tapDetector = GestureDetector(ctx, TapGestures())
            val dp48Px = MainApp.dp48
            val layoutParams = LayoutParams(dp48Px, dp48Px)
            layoutParams.gravity = Gravity.BOTTOM or Gravity.END
            layoutParams.bottomMargin = dpToPx(ctx, 120.0f).toInt()
            layoutParams.marginEnd = MainApp.dp4
            addView(this.downButton, layoutParams)
        }
        scriptPending = false
    }

    private fun setVideoDownTask(): Runnable {
        return Runnable {
            setVideoDown(downShown)
        }
    }

    private fun clearClickBusy() {
        clickBusy = false
    }

    private fun showControlsLater() {
        if (controlsHidden) {
            return
        }
        showControls(true)
    }

    private fun hideControlsTask(): Runnable {
        return Runnable {
            val viewGroup = parentView
            if (viewGroup == null) {
                return@Runnable
            }
            viewGroup.invalidate()
            hideControls(false)
        }
    }

    private fun showControlsNow() {
        val viewGroup = parentView ?: return
        viewGroup.invalidate()
        showControls(false)
    }

    private fun downButtonClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (clickBusy) {
                    return
                }
                clickBusy = true
                scheduleHide()
                frameListener?.onDownload()
                val viewGroup = parentView ?: return
                viewGroup.postDelayed(Runnable { clearClickBusy() }, 100L)
            }
        }
    }

    internal inner class TapGestures : SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val webVideoImage = this@WebVideoImage
            val buttonImage = webVideoImage.downButton
            if (buttonImage == null || !webVideoImage.downEnabled || buttonImage.isPressed()) {
                return false
            }
            val visibility = buttonImage.visibility
            val downButton = webVideoImage.downButton
            if (visibility == View.VISIBLE) {
                downButton?.setVisibility(View.GONE)
                return false
            }
            downButton?.setVisibility(View.VISIBLE)
            webVideoImage.scheduleHide()
            return false
        }
    }

    private fun hideDownButton() {
        val buttonImage = downButton
        if (buttonImage == null || !downEnabled || buttonImage.isPressed() || buttonImage.visibility != View.VISIBLE) {
            return
        }
        downButton?.setVisibility(View.GONE)
    }

    private fun setBackgroundColorTask(): Runnable {
        return Runnable {
            if (hostActivity == null) {
                return@Runnable
            }
            setBackgroundColor(0xFF000000.toInt())
            setOnClickListener(frameClick())
            Background.run(ctx, applyOrientationTask())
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
            hostActivity?.let { mainActivity ->
                if (videoState == VideoSource.READER) {
                    ScreenUtil.setActivityOrientation(mainActivity, 4)
                }
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post { hideControlsNowTask() }
            }
        }
    }

    private fun hideControlsNowTask() {
        if (webNest != null) {
            if (videoState == VideoSource.READER) {
                hideControls(true)
            } else if (WebData.lacksAlgorithmicDark() && AppState.darkWeb) {
                val url = webNest?.url
                WebData.applyDesktopMode(webNest, url, UrlUtil.hostOf(url, true), false)
            }
            val viewGroup = parentView
            if (viewGroup == null) {
                return
            }
            viewGroup.post(holdScreenOnTask())
        }
    }

    private fun holdScreenOnTask(): Runnable {
        return Runnable {
            hostActivity?.let { mainActivity ->
                mainActivity.holdScreenOn(this, true)
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post { scheduleHideNow() }
            }
        }
    }

    init {
        this.hideRunnable = Runnable { hideDownButton() }
    }

    fun hideControls(animate: Boolean) {
        if (parentView != null) {
            if (animate) {
                controlsHidden = false
                hideTime = System.currentTimeMillis()
                parentView?.postDelayed({ showControlsLater() }, 3000L)
            } else if (System.currentTimeMillis() - hideTime > 1000) {
                return
            }
            parentView?.post(hideControlsTask())
        }
    }

    fun showControls(animate: Boolean) {
        if (parentView != null) {
            if (animate) {
                showTime = System.currentTimeMillis()
            } else if (System.currentTimeMillis() - showTime > 1000) {
                return
            }
            parentView?.post { showControlsNow() }
        }
    }

    override fun setupFrame(title: String?, downloadable: Boolean, videoFrameListener: VideoFrameListener?) {
        frameListener = videoFrameListener
        setVideoDown(downloadable)
        val viewGroup = parentView ?: return
        viewGroup.post(setBackgroundColorTask())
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
        if (mainActivity == null || viewGroup == null || webNestView == null) {
            return
        }
        scriptPending = true
        hostActivity = mainActivity
        parentView = viewGroup
        webNest = webNestView
        videoState = mode
        customView = view
        customCallback = customViewCallback
        // On the browser screen the full-screen video goes into the Compose overlay stack (top band), so it
        // covers the bars, which are Compose layers above the page body now.
        val stack = (viewGroup as? ch.opumlabs.opumbrowser.view.MyWebBody)?.overlays
        if (stack != null) stack.addView(this, -1, -1) else viewGroup.addView(this, -1, -1)
        addView(customView, -1, -1)
    }

    override fun updateDownIcon() {
        if (true != downEnabled) {
            downShown = true
            val viewGroup = parentView ?: return
            viewGroup.post(setVideoDownTask())
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
            hideControls(true)
        } else {
            controlsHidden = true
        }
        tapDetector?.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    override val videoType: VideoSource
        get() {
        return this.videoState
    }

    override fun scriptLoaded() {
        scriptPending = false
    }

    override fun isBusy(): Boolean {
        return scriptPending
    }

    override fun setVideoDown(downloadable: Boolean) {
        downEnabled = downloadable
        val downButton = this.downButton ?: return
        if (!downloadable) {
            downButton.setVisibility(View.GONE)
        } else {
            downButton.setVisibility(View.VISIBLE)
            scheduleHide()
        }
    }

    override fun releaseFrame() {
        hostActivity?.let { mainActivity ->
            mainActivity.holdScreenOn(this, false)
            hostActivity = null
        }
        this.downButton?.let { downButton ->
            downButton.release()
            this.downButton = null
        }
        webNest = null
        frameListener = null
        val viewGroup = parentView ?: return
        (viewGroup as? ch.opumlabs.opumbrowser.view.MyWebBody)?.overlays?.removeView(this)
        viewGroup.removeView(this)
        parentView = null
    }

    override fun exitCustomView() {
        customCallback?.let { customViewCallback ->
            customViewCallback.onCustomViewHidden()
            customCallback = null
        }
        customView?.let { view ->
            removeView(view)
            customView = null
        }
        tapDetector = null
    }

    fun scheduleHide() {
        if (downButton == null) return
        val viewGroup = parentView ?: return
        val runnable = hideRunnable
        viewGroup.removeCallbacks(runnable)
        parentView?.postDelayed(runnable, 3000L)
    }

    companion object {
    }
}
