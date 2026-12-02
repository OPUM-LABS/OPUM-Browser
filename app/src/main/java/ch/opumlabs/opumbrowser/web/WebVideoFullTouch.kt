package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyWindowBrightness
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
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
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.web.WebVideoProgress.WebVidProgListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import android.view.View
import java.lang.Exception
import kotlin.math.abs
import ch.opumlabs.opumbrowser.main.ScreenUtil

internal fun WebVideoFull.volumeProgressListener(): WebVidProgListener {
    return object : WebVidProgListener {
        override fun onLevelSent(level: Int) {
            seekBase = level.toLong()
        }
    }
}

internal fun WebVideoFull.applyWindowBrightness() {
    val mainActivity = ownerActivity ?: return
    brightnessState = VideoSettings.brightness.value
    ScreenUtil.applyWindowBrightness(mainActivity.window, VideoSettings.brightness.value, VideoSettings.userBrightness.value)
}

internal fun WebVideoFull.pipBrightnessTask() {
    val mainActivity = ownerActivity
    if (mainActivity == null) {
        return
    }
    ScreenUtil.applyWindowBrightness(mainActivity.window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
}

internal fun WebVideoFull.applyBrightnessTask(): Runnable = Runnable {
    brightnessApplied = false
    applyBrightness()
}

internal fun WebVideoFull.brightProgressListener(): DialogSeekListener {
    return object : DialogSeekListener {
        override fun onValue(newValue: Int) {
            brightProgress?.progress = newValue
        }
    }
}

internal fun WebVideoFull.finishGestureNow() {
    touchHandled = false
    finishGesture()
}

internal fun WebVideoFull.seekToTouch() {
    val seekTouchUpTime = this.seekTouchUpTime
    if (seekTouchUpTime >= 0) {
        var duration = this.duration
        val seekMs = (seekTouchUpTime / 1000.0f) * duration
        val seekSec = seekMs / 1000.0f
        val seekLong = seekMs.toLong()
        if (seekLong <= duration) {
            duration = seekLong
        }
        seekTarget = if (duration >= 0) duration else 0L
        if (videoSeeked || page == null) {
            return
        }
        evalJs(page, "myVidSeekPos(" + seekSec + ");", false)
    }
}

internal fun WebVideoFull.setSeekTouchUp(seekTouchUpTime: Long) {
    if (seekTouchUpTime >= 0) {
        this.seekTouchUpTime = seekTouchUpTime
        val viewGroup = container ?: return
        viewGroup.postDelayed(Runnable { seekToTouch() }, 100L)
    }
}

internal fun WebVideoFull.setTouchLock(locked: Boolean) {
    val lockCheck = this.lockCheck
    if (lockCheck == null || locked == lockCheck.isChecked) {
        return
    }
    if (locked) {
        setIconShow(false)
        this.lockCheck?.shown = true
        this.lockCheck?.setChecked(true, true)
        notiCheck?.shown = false
        showToast(ownerActivity, AppR.string.touch_locked)
        return
    }
    setIconShow(PdfSettings.videoIcon.value)
    this.lockCheck?.shown = true
    this.lockCheck?.setChecked(false, true)
    notiCheck?.shown = true
    showToast(ownerActivity, AppR.string.touch_unlocked)
}

internal fun WebVideoFull.setTouchMove(motionEvent: MotionEvent?) {
    lastEvent = motionEvent
    val viewGroup = container ?: return
    val runnable = moveRunnable
    viewGroup.removeCallbacks(runnable)
    container?.post(runnable)
}

internal fun WebVideoFull.dismissBrightDialog() {
    val dialogSeekBright = brightDialog ?: return
    dialogSeekBright.dismiss()
    brightDialog = null
    dialogOpen = false
    setOverlayDark(ownerActivity, false)
}

internal fun WebVideoFull.resetTouch() {
    touchMoved = false
    gesture = 0
    seekMoved = false
    longPressed = false
    seekBase = -1L
}

internal fun WebVideoFull.inZone(x: Int, y: Int): Boolean {
    if (sizeKnown) {
        return false
    }
    val zoneLeft = this.zoneLeft
    val zoneTop = this.zoneTop
    val zoneRight = this.zoneRight
    val zoneBottom = this.zoneBottom
    return zoneLeft < zoneRight && zoneTop < zoneBottom && x >= zoneLeft && x < zoneRight && y >= zoneTop && y < zoneBottom
}

/** Height of the bottom gesture area with gesture navigation; 0 with the 3-button bar (it has no such strip). */
internal fun WebVideoFull.gestureAreaHeight(view: View): Int {
    val insets = androidx.core.view.ViewCompat.getRootWindowInsets(view) ?: return 0
    return try {
        val buttons = insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.tappableElement()).bottom
        if (buttons > 0) 0
        else insets.getInsetsIgnoringVisibility(androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures()).bottom
    } catch (_: Exception) {
        0
    }
}

internal fun WebVideoFull.applyBrightness() {
    if (container == null) return
    val mainActivity = ownerActivity ?: return
    if (brightnessApplied) return
    val brightnessState = this.brightnessState
    val brightness = VideoSettings.brightness.value
    if (brightnessState != brightness) {
        brightnessApplied = true
        this.brightnessState = brightness
        ScreenUtil.applyWindowBrightness(mainActivity.window, VideoSettings.brightness.value, VideoSettings.userBrightness.value)
        val viewGroup = container
        val runnable = hideRunnable
        viewGroup?.removeCallbacks(runnable)
        container?.postDelayed(runnable, 100L)
    }
}

internal fun WebVideoFull.handleMove() {
    var lastEvent = this.lastEvent
    if (!touchHandled && lastEvent != null && container != null) {
        if (touchMoved) {
            if (youExpanded || youDialog) {
                hideControlsNow()
                return
            }

            var controlsPanel = this.controlsPanel
            if (controlsPanel != null && controlsPanel.visibility == View.VISIBLE && (inZone(
                    lastEvent.x.toInt(),
                    lastEvent.y.toInt()
                ) || isControlPressed(true))) {
                resetTouch()
                seekProgress?.hide(true, false)
                brightProgress?.hide(true, false)
                volumeProgress?.hide(true, false)
                return
            }

            var gesture = this.gesture
            if (gesture == 0) {
                var x = lastEvent.x
                val distX = abs(x - downX)
                val distY = abs(lastEvent.y - downY)
                if (longPressed) {
                    x = MainApp.dp10.toFloat()
                    if (distX > x || distY > x) {
                        resetTouch()
                        this.controlsPanel?.hide(false)

                        seekProgress?.hide(false, false)
                        brightProgress?.hide(false, false)
                        volumeProgress?.hide(false, false)
                        return
                    }
                } else if (distX > distY) {
                    if (distX > MainApp.dp10) {
                        if (VideoSettings.dragSeek.value && downY < height - bottomInset) {
                            // after a seek, start from where it went (unless that is unknown)
                            val canSeek = if (videoSeeked) {
                                videoPosition = seekTarget
                                duration > 0L && seekTarget >= 0L
                            } else {
                                true
                            }
                            if (canSeek) requestPosition()
                            if (canSeek && duration > 0L && videoPosition >= 0L) {
                                seekMoved = false
                                this.gesture = 3
                                controlsPanel = this.controlsPanel
                                controlsPanel?.hide(false)

                                seekProgress?.hide(false, false)
                                brightProgress?.hide(false, false)
                                volumeProgress?.showSeek(duration, videoPosition)
                                if (this.gesture != 0 && touchView != null) {
                                    lastEvent = MotionEvent.obtain(lastEvent)
                                    lastEvent.action = 1
                                    touchView?.dispatchTouchEvent(lastEvent)
                                    return
                                }

                                return
                            }

                            if (canSeek && !seekMoved && videoGone && !seekStarted) {
                                seekStarted = true
                                showToast(ownerActivity, AppR.string.not_support_video)
                            }
                        }

                        seekMoved = true
                        this.controlsPanel?.hide(false)

                        seekProgress?.hide(false, false)
                        brightProgress?.hide(false, false)
                        return
                    }
                } else if (!seekMoved && distY > MainApp.dp10) {
                    if (x < width / 2.0f) {
                        if (VideoSettings.dragBright.value) {
                            this.gesture = 1
                            controlsPanel = this.controlsPanel
                            controlsPanel?.hide(false)

                            brightProgress?.hide(false, false)
                            volumeProgress?.hide(false, false)
                            seekProgress?.applyBrightness()
                        }
                    } else if (VideoSettings.dragVolume.value) {
                        this.gesture = 2
                        controlsPanel = this.controlsPanel
                        controlsPanel?.hide(false)

                        seekProgress?.hide(false, false)
                        volumeProgress?.hide(false, false)
                        brightProgress?.applyBrightness()
                    }

                    if (this.gesture != 0 && touchView != null) {
                        lastEvent = MotionEvent.obtain(lastEvent)
                        lastEvent.action = 1
                        touchView?.dispatchTouchEvent(lastEvent)
                        return
                    }
                }
            } else if (gesture == 1) {
                if (seekProgress?.onDrag(lastEvent, lastEvent.y - downY)?.compareTo(-1.0f) == 0) {
                    downY = lastEvent.y
                    return
                }
            } else if (gesture == 2) {
                if (brightProgress?.onDrag(lastEvent, lastEvent.y - downY)?.compareTo(-1.0f) == 0) {
                    downY = lastEvent.y
                    return
                }
            } else if (gesture == 3) {
                val deltaX = lastEvent.x - downX
                gesture = VideoSettings.seekSense.value
                var dy = deltaX
                if (gesture > 0) {
                    dy = deltaX
                    if (gesture != 100) {
                        dy = deltaX * (gesture / 100.0f)
                    }
                }

                if (volumeProgress?.onDrag(lastEvent, dy)?.compareTo(-1.0f) == 0) {
                    downX = lastEvent.x
                    return
                }
            }
        } else if (videoKind == VideoSource.YOUTUBE && downY > height - MainApp.dp20 && abs(lastEvent.y - downY) > MainApp.dp10) {
            this.controlsPanel?.hide(false)
        }
    }
}

internal fun WebVideoFull.finishGesture() {
    val lastGesture = this.lastGesture
    val lastSeekBase = this.lastSeekBase
    controlsPanel?.restartTimer()
    if (lastGesture == 1) {
        seekProgress?.let { webVideoProgress ->
            webVideoProgress.hide(true, false)
            return
        }
        return
    }
    if (lastGesture == 2) {
        brightProgress?.let { webVideoProgress ->
            webVideoProgress.hide(true, false)
            return
        }
        return
    }
    if (lastGesture == 3) {
        volumeProgress?.let { webVideoProgress ->
            webVideoProgress.hide(true, false)
            setSeekTouchUp(lastSeekBase)
            return
        }
        return
    }
    val videoKind = this.videoKind
    if (videoKind == VideoSource.YOUTUBE || videoKind == VideoSource.YOUTUBE_EMBED) {
        hideOnSeek()
    }
}
