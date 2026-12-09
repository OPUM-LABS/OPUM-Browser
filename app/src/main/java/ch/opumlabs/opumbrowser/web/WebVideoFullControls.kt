package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppPermission
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.AppActions
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.pxToDp
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyDisplayCutout
import ch.opumlabs.opumbrowser.main.AppIntents.lacksPermission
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
import android.content.Intent
import android.app.PendingIntent
import android.app.RemoteAction
import android.app.PictureInPictureParams
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import android.content.Context
import android.graphics.drawable.Icon
import android.util.Rational
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.ScreenUtil

internal fun WebVideoFull.clearTopHidePendingTask() {
    topHidePending = false
}

internal fun WebVideoFull.setPipParamTask(enabled: Boolean) {
    setPipParam2(enabled)
}

internal fun WebVideoFull.updateLiftTask() {
    if (liftSpacer1 == null) {
        return
    }
    updateLift()
    liftSpacer3?.shown = true
}

internal fun WebVideoFull.hideControlsTask(): Runnable {
    return Runnable {
        controlsPanel?.hide(false)
    }
}

internal fun WebVideoFull.restartControlsTask() {
    val controlsPanel = this.controlsPanel
    if (controlsPanel == null) {
        return
    }
    if (controlsPanel.isShowingNow()) {
        this.controlsPanel?.hide(false)
    } else {
        this.controlsPanel?.show(false)
    }
}

internal fun WebVideoFull.hideTopLaterNow() {
    if (rotationMenu != null) {
        hideTopLater()
    }
}

internal fun WebVideoFull.seekProgressListener(): DialogSeekListener {
    return object : DialogSeekListener {
        override fun onValue(newValue: Int) {
            seekProgress?.progress = newValue
        }
    }
}

internal fun WebVideoFull.applyDisplayCutout() {
    val mainActivity = ownerActivity ?: return
    applyDisplayCutout(mainActivity.window, false, VideoSettings.cutOut.value)
}

internal fun WebVideoFull.hideDownloadBtnTask() {
    val downloadBtn = this.downloadBtn
    if (downloadBtn == null) {
        return
    }
    downShown = false
    downloadBtn.shown = false
}

internal fun WebVideoFull.restartPlaybackTask() {
    val pausedState = this.pausedState
    val page = this.page
    if (pausedState) {
        evalJs(page, "myVidPause();", false)
    } else {
        evalJs(page, "myVidPlay();", false)
    }
    postLayout()
}

internal fun WebVideoFull.togglePlayTask(): Runnable = Runnable {
    evalJs(this.page, "myVidToggle();", false)
    postLayout()
}

internal fun WebVideoFull.skipBackTask(): Runnable = Runnable {
    evalJs(page, "myVidFrwd();", false)
    postLayout()
}

internal fun WebVideoFull.skipForwardTask(): Runnable = Runnable {
    evalJs(page, "myVidFfwd();", false)
    postLayout()
}

internal fun WebVideoFull.clearSeekTask() {
    videoSeeked = false
    seekTarget = -1L
}

internal fun WebVideoFull.applyPageZoomNow() {
    if (pinchShrink || pipBuilder != null || page == null) {
        return
    }
    if (pinchApplied) {
        applyPageZoom()
    } else {
        videoSize
    }
}

internal fun WebVideoFull.hideControlsUnlessContinue() {
    if (youContinue) return
    val fadeRelative = controlsPanel ?: return
    fadeRelative.hide(false)
}

/**
 * Picture-in-picture with the home gesture (2026-11-26): while a full-screen video plays and "PiP on home" is on,
 * the system shrinks the window smoothly as the gesture starts (auto-enter) instead of after the app has left;
 * [enterPipMode] from onUserLeaveHint still prepares the video. Off while paused and when the video closes, so
 * leaving a normal page never starts picture-in-picture. YouTube keeps the old way (after leaving): youtube_pip_hold
 * has to be in place before the window shrinks, or YouTube leaves full screen.
 */
internal fun WebVideoFull.updateAutoPip(closing: Boolean = false) {
    val activity = ownerActivity ?: return
    val on = !closing && VideoSettings.pipOnHome.value && videoReady && !videoGone && !videoPaused &&
        videoKind != VideoSource.YOUTUBE && !pinchShrink && !lacksPermission(ctx, AppPermission.PICTURE_IN_PICTURE)
    try {
        val builder = PictureInPictureParams.Builder()
        val w = videoWidth
        val h = videoHeight
        if (on && w > 0 && h > 0) {
            val value = w.toFloat() / h
            builder.setAspectRatio(if (value < 0.42f) Rational(42, 100) else if (value > 2.39f) Rational(239, 100) else Rational(w, h))
        }
        activity.setPictureInPictureParams(builder.setAutoEnterEnabled(on).build())
    } catch (e: Exception) {
        AppLog.skipped("WebVideoFull.updateAutoPip", e)
    }
}

internal fun WebVideoFull.setIconPlay(videoPaused: Boolean) {
    updateAutoPip()
    val playBtn = this.playBtn ?: return
    if (videoPaused) {
        playBtn.setImageResource(AppR.drawable.baseline_play_arrow_white_24)
    } else {
        playBtn.setImageResource(AppR.drawable.baseline_pause_white_24)
    }
}

internal fun WebVideoFull.setIconShow(shown: Boolean) {
    if (backBtn == null) {
        return
    }
    if (shown) {
        updateLift()
        if (this.videoKind == VideoSource.YOUTUBE) {
            titleText?.shown = true
        }
        backBtn?.shown = true
        topRow?.shown = true
        lockCheck?.shown = true
        if (!videoReady || videoGone) {
            rewindBtn?.shown = false
            playBtn?.shown = false
            forwardBtn?.shown = false
        } else {
            rewindBtn?.shown = true
            playBtn?.shown = true
            forwardBtn?.shown = true
        }
        val videoKind = this.videoKind
        if (videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) {
            downShown = false
            downloadBtn?.shown = false
        } else {
            val downloadable = this.downloadable
            downShown = downloadable
            downloadBtn?.shown = downloadable
        }
        brightBtn?.shown = true
        brightText?.shown = true
        volumeBtn?.shown = true
        volumeText?.shown = true
    } else {
        titleText?.shown = false
        backBtn?.shown = false
        topRow?.shown = false
        lockCheck?.shown = false
        rewindBtn?.shown = false
        playBtn?.shown = false
        forwardBtn?.shown = false
        downShown = false
        downloadBtn?.shown = false
        brightBtn?.shown = false
        brightText?.shown = false
        volumeBtn?.shown = false
        volumeText?.shown = false
    }
    applyShowTime()
}

internal fun WebVideoFull.setPipParam2(enabled: Boolean) {
    val playIcon: Int
    val action: String
    val rewindIcon: Int
    val forwardIcon: Int
    val context: Context? = ctx
    if (context == null || pipBuilder == null) {
        return
    }
    try {
        if (videoReady && !videoGone) {
            val videoPaused = this.videoPaused
            val packageName = context.packageName
            val intent = Intent(AppActions.PIP_FRWD)
            intent.setPackage(packageName)
            val broadcast = PendingIntent.getBroadcast(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val playIntent = Intent(AppActions.PIP_PLAY)
            playIntent.setPackage(packageName)
            val playBroadcast = PendingIntent.getBroadcast(ctx, 1, playIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val ffwdIntent = Intent(AppActions.PIP_FFWD)
            ffwdIntent.setPackage(packageName)
            val ffwdBroadcast = PendingIntent.getBroadcast(ctx, 2, ffwdIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            if (videoPaused) {
                playIcon = AppR.drawable.baseline_play_arrow_white_24
                action = "play"
            } else {
                playIcon = AppR.drawable.baseline_pause_white_24
                action = "pause"
            }
            if (layoutRtl) {
                rewindIcon = AppR.drawable.baseline_fast_forward_white_24
                forwardIcon = AppR.drawable.baseline_fast_rewind_white_24
            } else {
                rewindIcon = AppR.drawable.baseline_fast_rewind_white_24
                forwardIcon = AppR.drawable.baseline_fast_forward_white_24
            }
            val iconCreateWithResource = Icon.createWithResource(ctx, rewindIcon)
            val createWithResource = Icon.createWithResource(ctx, playIcon)
            val ffwdIcon = Icon.createWithResource(ctx, forwardIcon)
            val remoteActions: ArrayList<RemoteAction?> = ArrayList()
            remoteActions.add(RemoteAction(iconCreateWithResource, "frwd", "frwd", broadcast))
            remoteActions.add(RemoteAction(createWithResource, action, action, playBroadcast))
            remoteActions.add(RemoteAction(ffwdIcon, "ffwd", "ffwd", ffwdBroadcast))
            pipBuilder?.setActions(remoteActions)
        }
        val mainActivity = ownerActivity
        val builder = pipBuilder ?: return
        if (!enabled) {
            mainActivity?.setPictureInPictureParams(builder.build())
            return
        }
        mainActivity?.enterPictureInPictureMode(builder.build())
        container?.post { pipBrightnessTask() }
    } catch (e: Exception) {
        AppLog.skipped("WebVideoFull.setPipParam2", e)
    }
}

internal fun WebVideoFull.setVideoLoop(loop: Boolean) {
    if (page == null) {
        return
    }
    evalJs(page, "myVidLoop(" + loop + ");", true)
}

internal fun WebVideoFull.enterPip() {
    if (pinchShrink || pipBuilder != null || page == null) {
        return
    }
    if (!videoReady) {
        pipPending = true
        return
    }
    container?.postDelayed(Runnable { applyPageZoomNow() }, 200L)
}

internal fun WebVideoFull.hideOnSeek() {
    if (youExpanded || youDialog) {
        hideControlsNow()
    }
}

internal fun WebVideoFull.isControlPressed(longPress: Boolean): Boolean {
    val backBtn = this.backBtn ?: return false
    // the new bottom row's "more" button and the tray's brightness / volume are buttons too (2026-11-20)
    if (backBtn.isPressed() || lockCheck?.isPressed() == true || rewindBtn?.isPressed() == true || playBtn?.isPressed() == true || forwardBtn?.isPressed() == true || notiCheck?.isPressed() == true || downloadBtn?.isPressed() == true ||
        controls?.more?.isPressed() == true || brightBtn?.isPressed() == true || volumeBtn?.isPressed() == true) {
        return true
    }
    if (longPress) {
        return false
    }
    return rotateBtn?.isPressed() == true || zoomBtn?.isPressed() == true || loopBtn?.isPressed() == true || speedBtn?.isPressed() == true || pipBtn?.isPressed() == true || settingsBtn?.isPressed() == true
}

internal fun WebVideoFull.applyShowTime() {
    val controlsPanel = this.controlsPanel ?: return
    val videoKind = this.videoKind
    if (videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) {
        controlsPanel.setShowTime(2000)
    } else if (PdfSettings.videoIcon.value) {
        controlsPanel.setShowTime(2000)
    } else {
        controlsPanel.setShowTime(1000)
    }
}

internal fun WebVideoFull.showControls(delayed: Boolean, force: Boolean): Boolean {
    val fadeRelative = controlsPanel
    val buttonCheck = lockCheck
    if (isControlPressed(false) || !(force || (guides.doubleTapGuide == null && guides.longPressGuide == null)) || fadeRelative == null || buttonCheck == null) {
        return false
    }
    if (pipBuilder != null) {
        container?.let { viewGroup ->
            viewGroup.post(hideControlsTask())
            return true
        }
    } else if (buttonCheck.isChecked == true) {
        container?.let { viewGroup ->
            viewGroup.post { restartControlsTask() }
            return true
        }
    } else if (youExpanded || youDialog || fadeRelative.isShowingNow() == true) {
        container?.let { viewGroup ->
            viewGroup.post(hideControlsTask())
            return true
        }
    } else if (youContinue && !delayed) {
        container?.let { viewGroup ->
            viewGroup.post(hideControlsTask())
            return true
        }
    } else if (PdfSettings.iconLong.value == delayed) {
        if (!videoReady && !videoGone && !scriptPending) {
            runInBackground { injectVideoJsTask() }
        }
        container?.let { viewGroup ->
            viewGroup.post(hideOnSeekTask())
            return true
        }
    }
    return true
}

internal fun WebVideoFull.updateLoopIcon() {
    val loopBtn = this.loopBtn ?: return
    if (VideoSettings.loop.value) {
        loopBtn.setImageResource(AppR.drawable.outline_repeat_white_24)
    } else {
        loopBtn.setImageResource(AppR.drawable.outline_arrow_right_alt_white_24)
    }
}

internal fun WebVideoFull.updateRotateIcon() {
    val rotateBtn = this.rotateBtn ?: return
    val rotation = VideoSettings.rotation.value
    if (rotation == 1) {
        rotateBtn.setImageResource(AppR.drawable.outline_screen_lock_portrait_white_24)
    } else if (rotation == 2) {
        rotateBtn.setImageResource(AppR.drawable.outline_screen_lock_landscape_white_24)
    } else {
        rotateBtn.setImageResource(AppR.drawable.outline_screen_rotation_white_24)
    }
}

internal fun WebVideoFull.hideTopLater() {
    val viewGroup = container ?: return
    topHidePending = true
    viewGroup.postDelayed({ clearTopHidePendingTask() }, 800L)
}

/** +10 s, at once; quick taps add up in the page (see `myVidFfwd`). */
internal fun WebVideoFull.skipForward() {
    if (videoSeeked || container == null) {
        return
    }
    skipForwardTask().run()
}

/** −10 s, at once; quick taps add up in the page (see `myVidFrwd`). */
internal fun WebVideoFull.skipBack() {
    if (videoSeeked || container == null) {
        return
    }
    skipBackTask().run()
}

internal fun WebVideoFull.applyPageZoom() {
    val left: Int
    val objectFit: String?
    val pageWidth: Int
    if (pinchShrink || page == null) {
        return
    }
    var widthDp: Int = Math.round(ScreenUtil.pxToDp(ctx, getWidth().toFloat()))
    var heightDp: Int = Math.round(ScreenUtil.pxToDp(ctx, getHeight().toFloat()))
    val pinchScale = this.pinchScale
    var top = 0
    val zoomed = pinchScale > 0.0f
    if (VideoSettings.ratio.value == 0 && zoomed) {
        var zoomedWidth = Math.round(widthDp * pinchScale)
        if (zoomedWidth > heightDp) {
            pageWidth = Math.round(heightDp / pinchScale)
            zoomedWidth = heightDp
        } else {
            pageWidth = widthDp
        }
        var index = (widthDp - pageWidth) / 2
        val offsetX = (heightDp - zoomedWidth) / 2
        if (index < 0) {
            index = 0
        }
        top = index
        widthDp = pageWidth
        left = if (offsetX >= 0) offsetX else 0
        heightDp = zoomedWidth
    } else {
        left = 0
    }
    val ratio = VideoSettings.ratio.value
    if (ratio == 1) {
        objectFit = "fill"
    } else {
        objectFit = if (ratio == 2) "cover" else "contain"
    }
    val sb = StringBuilder("(function(){if(!vdEle)return;var vst=vdEle.style;")
    if (zoomed) {
        sb.append("vst.left='")
        sb.append(top)
        sb.append("px';vst.top='")
        sb.append(left)
        sb.append("px';vst.width='")
        sb.append(widthDp)
        sb.append("px';vst.height='")
        sb.append(heightDp)
        sb.append("px';")
    }
    sb.append("vst.objectFit='").append(objectFit).append("';})();")
    evalJs(page, sb.toString(), true)
}

/** Play / pause at once (it waited 100 ms and ignored taps meanwhile before 2026-11-26). */
internal fun WebVideoFull.togglePlay() {
    if (container == null) {
        return
    }
    togglePlayTask().run()
}

internal fun WebVideoFull.updateLift() {
    if (liftSpacer1 == null) {
        return
    }
    val mainActivity = ownerActivity
    val landscape = if (mainActivity == null) isLandscape(ctx) else mainActivity.isLandscapeScreen()
    val view = liftSpacer1
    if (landscape) {
        view?.shown = false
        liftSpacer2?.shown = true
    } else {
        view?.shown = true
        liftSpacer2?.shown = false
    }
}

internal fun WebVideoFull.hideControlsNow() {
    if (controlsPanel == null) {
        return
    }
    resetTouch()
    controlsPanel?.hide(false)
    seekProgress?.hide(false, false)
    brightProgress?.hide(false, false)
    volumeProgress?.hide(false, false)
}
