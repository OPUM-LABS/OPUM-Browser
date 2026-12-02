package ch.opumlabs.opumbrowser.web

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
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.main.MainActivity
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebVideoFrame
import android.webkit.WebChromeClient.CustomViewCallback
import ch.opumlabs.opumbrowser.web.WebVideoFrame.VideoFrameListener
import android.content.Context
import android.util.AttributeSet
import android.view.View

open class WebVideoFrame : FrameLayout {
    // subclasses hold the context in a nullable field; a null one is a programming error
    constructor(context: Context?) : super(context!!)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    interface VideoFrameListener {
        fun onDownload()

        /** The browser screen that owns the player, or null for other hosts (reader view).  */
        fun activity(): WebViewActivity? {
            return null
        }
    }

    open fun setupFrame(title: String?, downloadable: Boolean, videoFrameListener: VideoFrameListener?) {
    }

    open fun showVideo(
        mainActivity: MainActivity?,
        viewGroup: ViewGroup?,
        webNestView: WebNestView?,
        pageUrl: String?,
        mode: VideoSource,
        view: View?,
        customViewCallback: CustomViewCallback?
    ) {
    }

    open fun onPipEnded() {
    }

    open fun onPermissionResult(requestCode: Int, resultCode: Int): Boolean {
        return false
    }

    open fun onMediaKey(keyCode: Int): Boolean {
        return false
    }

    open val videoType: VideoSource
        get() = VideoSource.PAGE

    open fun consumesBack(): Boolean {
        return false
    }

    open fun scriptLoaded() {
    }

    open fun isReloadPending(): Boolean {
        return false
    }

    open fun isDialogOpen(): Boolean {
        return false
    }

    open fun isBusy(): Boolean {
        return false
    }

    open fun hasSeekDialog(): Boolean {
        return false
    }

    open fun isInPip(): Boolean {
        return false
    }

    open fun stopPipAuto() {
    }

    open fun onVideoInfo(hasVideo: Boolean, paused: Boolean, duration: String?) {
    }

    open fun onVideoEvent(event: String?, eventValue: String?) {
    }

    open fun onSeekResult(position: String?, duration: String?) {
    }

    open fun setTitle(title: String?) {
    }

    open fun setUrl(pageUrl: String?) {
    }

    open fun setVideoDown(downloadable: Boolean) {
    }

    open fun setYouDialog(rateOff: Boolean) {
    }

    open fun releaseFrame() {
    }

    open fun exitCustomView() {
    }

    open fun cancelHides() {
    }

    open fun pipSkipForward() {
    }

    open fun pipSkipBack() {
    }

    open fun pipTogglePlay() {
    }

    open fun enterPipMode(manual: Boolean) {
    }

    open fun updateDownIcon() {
    }

    open fun hideMenus() {
    }
}
