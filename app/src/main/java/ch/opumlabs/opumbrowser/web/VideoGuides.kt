package ch.opumlabs.opumbrowser.web

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Gravity
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import ch.opumlabs.opumbrowser.main.MainActivity
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.view.MyFadeFrame
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.view.MyFadeListener
import android.view.View.OnTouchListener
import android.view.View.OnLongClickListener
import android.view.View

/**
 * The one-time guides over the full-screen player: double tap to seek, and long press for the icons. Each shows until the user dismisses it, then is switched off in the settings. Held by [WebVideoFull.guides].
 */
class VideoGuides(private val player: WebVideoFull) {
    var doubleTapGuide: MyFadeFrame? = null
    var longPressGuide: MyFadeFrame? = null
    var guideShown: Boolean = false
    var guideReady: Boolean = false

    @android.annotation.SuppressLint("ClickableViewAccessibility") // the touch dismisses; a click listener does the same for TalkBack
    fun showDoubleTapGuideTask() {
        val guidePlayer = VideoSettings.guidePlayer.value
        if (!guidePlayer) {
            return
        }
        if (this.doubleTapGuide != null || player.sizeFrame == null) return
        val doubleTapGuide = ch.opumlabs.opumbrowser.video.VideoGuide.updownGuide(player.ownerActivity) ?: return
        this.doubleTapGuide = doubleTapGuide
        doubleTapGuide.setListener(DoubleTapGuideFade())
        this.doubleTapGuide?.setOnTouchListener(DoubleTapGuideTouch())
        // TalkBack activates by click, not by touch: the same dismissal as a click
        doubleTapGuide.setOnClickListener { dismissDoubleTapGuide() }
        val viewGroup = player.container
        if (viewGroup == null) {
            return
        }
        viewGroup.post { addDoubleTapGuideTask() }
    }

    internal inner class DoubleTapGuideFade : MyFadeListener {

        private fun removeDoubleTapGuide() {
            (this@VideoGuides.doubleTapGuide)?.let { doubleTapGuide ->
                doubleTapGuide.release()
                player.removeView(this@VideoGuides.doubleTapGuide)
                this@VideoGuides.doubleTapGuide = null
            }
            if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value) {
                showLongPressGuide(true)
            }
        }

        override fun onFadeEnd(shown: Boolean) {
            if (shown) return
            val viewGroup = player.container ?: return
            viewGroup.post { removeDoubleTapGuide() }
        }

        override fun onFadeStart(shown: Boolean, animate: Boolean) {
        }
    }

    internal inner class DoubleTapGuideTouch : OnTouchListener {
        // dismisses on the first touch, as before; TalkBack uses the click listener set next to it
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        override fun onTouch(view: View?, event: MotionEvent?): Boolean {
            dismissDoubleTapGuide()
            return true
        }
    }

    private fun addDoubleTapGuideTask() {
        val guidePlayer = VideoSettings.guidePlayer.value
        if (!guidePlayer) {
            return
        }
        val doubleTapGuide = this.doubleTapGuide
        if (doubleTapGuide == null) {
            return
        }
        player.addView(doubleTapGuide, -1, -1)
    }

    internal fun showLongPressGuideTask() {
        val guideShown = this.guideShown
        val mainActivity: MainActivity? = if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value && this.doubleTapGuide == null && this.longPressGuide == null && player.sizeFrame != null) player.ownerActivity else null
        if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value && this.doubleTapGuide == null && this.longPressGuide == null && player.sizeFrame != null && mainActivity != null) {
            val longPressGuide = MyFadeFrame(mainActivity)
            val left = MainApp.dp40
            longPressGuide.setPadding(left, left, left, left)
            val guideText = mainActivity.getString(AppR.string.video_icon_guide) + "\n" + mainActivity.getString(AppR.string.change_in_setting)
            val card = VideoGuideCardView(mainActivity, guideText) { view -> longPressGuideCloseClick().onClick(view) }
            longPressGuide.addView(card, android.widget.FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).also { it.gravity = Gravity.CENTER })
            this.longPressGuide = longPressGuide
            player.controlsPanel?.hide(false)
            player.dismissBrightDialog()
            player.dismissAudioDialog()
            player.dismissRotationMenu()
            player.dismissZoomMenu()
            player.dismissSpeedMenu()
            if (guideShown) {
                this.longPressGuide?.setVisibility(View.INVISIBLE)
            }
            this.longPressGuide?.setListener(LongPressGuideFade())
            this.longPressGuide?.setOnClickListener(longPressGuideClick())
            this.longPressGuide?.setOnLongClickListener(longPressGuideLongClick())
            guideReady = guideShown
            player.container?.post { checkGuidesTask() }
        }
    }

    private fun longPressGuideCloseClick(): View.OnClickListener {
        return object : View.OnClickListener {
            override fun onClick(view: View?) {
                val guideLong = VideoSettings.guideLongPress.value
                val webVideoFull = player
                if (guideLong) {
                    VideoSettings.edit(webVideoFull.ctx) { set(VideoSettings.guideLongPress, false) }
                }
                longPressGuide?.hide(true)
            }
        }
    }

    internal inner class LongPressGuideFade : MyFadeListener {

        private fun removeLongPressGuide() {
            val longPressGuide = this@VideoGuides.longPressGuide ?: return
            longPressGuide.release()
            player.removeView(this@VideoGuides.longPressGuide)
            this@VideoGuides.longPressGuide = null
        }

        override fun onFadeEnd(shown: Boolean) {
            if (shown) return
            val viewGroup = player.container ?: return
            viewGroup.post { removeLongPressGuide() }
        }

        override fun onFadeStart(shown: Boolean, animate: Boolean) {
        }
    }

    private fun longPressGuideClick(): View.OnClickListener {
        return object : View.OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun longPressGuideLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                val guideLong = VideoSettings.guideLongPress.value
                val webVideoFull = player
                if (guideLong) {
                    VideoSettings.edit(webVideoFull.ctx) { set(VideoSettings.guideLongPress, false) }
                }
                longPressGuide?.hide(true)
                webVideoFull.longPressed = true
                webVideoFull.showControls(true, true)
                return true
            }
        }
    }

    private fun checkGuidesTask() {
        val guideReady = this.guideReady
        val fadeFrame: MyFadeFrame? = if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value) longPressGuide else null
        if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value && fadeFrame != null) {
            player.addView(fadeFrame, -1, -1)
            if (guideReady) {
                longPressGuide?.show(true)
            }
        }
    }

    /** Hides the one-time double-tap guide for good (any touch on it, or a click from TalkBack). */
    fun dismissDoubleTapGuide() {
        if (VideoSettings.guidePlayer.value) {
            VideoSettings.edit(player.ctx) { set(VideoSettings.guidePlayer, false) }
        }
        doubleTapGuide?.hide(true)
    }

    fun showLongPressGuide(guideShown: Boolean) {
        if (VideoSettings.guideLongPress.value && PdfSettings.iconLong.value && doubleTapGuide == null && longPressGuide == null && player.sizeFrame != null && player.ctx != null) {
            this.guideShown = guideShown
            player.container?.post { showLongPressGuideTask() }
        }
    }
}
