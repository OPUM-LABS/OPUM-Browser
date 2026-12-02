package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadWebListener
import kotlin.Array
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String

internal fun DialogViewRead.setPartPlayNow() {
    val result = partRead.partPlayResult
    partRead.partPlayResult = null
    setPartPlay(result)
    finishActionMode()
}

internal fun DialogViewRead.ttsStartNow() {
    ttsStart()
}

internal fun DialogViewRead.showSpeakBarNow() {
    if (htmlLoading) {
        showSpeakBar(true)
    }
}

internal fun DialogViewRead.hideSpeakBarNow() {
    try {
        if (!aloud.speaking) {
            hideSpeakBar()
        }
        this.speakFocusBtn?.let { speakFocusBtn ->
            speakFocusBtn.setLoad(false)
            this.speakFocusBtn = null
        }
        updatePlayIcon()
    } catch (e: Exception) {
        AppLog.skipped("DialogViewRead.hideSpeakBarNow", e)
    }
}

internal fun DialogViewRead.readProgressListener(): ReadWebListener {
    return object : ReadWebListener {
        override fun onProgress(progress: Int) {
            setProgressBar(progress)
        }

        override fun onDone() {
            val progressBar = this@readProgressListener.progressBar ?: return
            if (progressBar.drawSkipped) {
                showCoverProgress()
            } else {
                coverLoading = true
            }
        }
    }
}

internal fun DialogViewRead.setIconCurr(mini: Boolean) {
    if (lockClick()) {
        return
    }
    if (!isBusy(true)) {
        setTtsMove(0)
    } else if (mini) {
        showToast(ctx, AppR.string.wait_retry)
    }
}

internal fun DialogViewRead.setPartPlay(result: String?) {
    if (result.isNullOrEmpty()) {
        showToast(ctx, AppR.string.empty)
        return
    }
    val parts: Array<String?> =
        result.split(",".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
    if (parts.size != 4) {
        showToast(ctx, AppR.string.play_error)
        return
    }
    var startPart = parseColorSafe(parts[0])
    var startPos = parseColorSafe(parts[1])
    var endPart = parseColorSafe(parts[2])
    var endPos = parseColorSafe(parts[3])
    if (startPart == -1 || startPos == -1 || endPart == -1 || endPos == -1) {
        showToast(ctx, AppR.string.play_error)
        return
    }
    if (startPart == endPart && startPos == endPos) {
        showToast(ctx, AppR.string.play_error)
        return
    }
    if (startPart > endPart || (startPart == endPart && startPos > endPos)) {
        // selected backwards: swap the ends so the range runs forward
        val firstPart = endPart
        val firstPos = endPos
        endPart = startPart
        endPos = startPos
        startPart = firstPart
        startPos = firstPos
    }
    partRead.partPlay = true
    partRead.partStart = startPart
    partRead.partStartPos = startPos
    partRead.partEnd = endPart
    partRead.partEndPos = endPos
    if (!translation.autoTrans || translation.transDone) {
        startReading(true)
    } else {
        translatePage(false)
    }
    showSpeakBar(true)
}

/** Skips back ([state] 1), forward (2) or to the current piece (0). */
internal fun DialogViewRead.setTtsMove(state: Int) = aloud.move(state)

internal fun DialogViewRead.stopTts() = aloud.stop()

internal fun DialogViewRead.hideSpeakBar() {
    val speakBar = this.speakBar
    if (speakBar == null || !speakBarShown) {
        return
    }
    speakBarShown = false
    speakFocusBtn = null
    speakBar.hide(true)
}


/** Makes the read-aloud engine when there is none; true when it was made now. */
internal fun DialogViewRead.initTts(): Boolean = aloud.initEngine()

internal fun DialogViewRead.pauseTts(pause: Boolean) = aloud.pause(pause)

internal fun DialogViewRead.resetTts() = aloud.reset()

/** Goes on reading after a pause. */
internal fun DialogViewRead.speakNow() = aloud.resume()

internal fun DialogViewRead.ttsNext() {
    if (lockClick()) {
        return
    }
    if (isBusy(true)) {
        showToast(ctx, AppR.string.wait_retry)
    } else {
        setTtsMove(2)
    }
}

internal fun DialogViewRead.ttsPause() {
    if (lockClick()) {
        return
    }
    if (isBusy(true)) {
        showToast(ctx, AppR.string.wait_retry)
        return
    }
    aloud.pauseOrStop()
    hideSpeakBar()
}

internal fun DialogViewRead.ttsStart() {
    if (aloud.speaking) {
        return
    }
    if (isBusy(false)) {
        showToast(ctx, AppR.string.wait_retry)
        return
    }
    val ttsState = aloud.state
    if (ttsState == SpeechState.PAUSED) {
        aloud.resume()
    } else if (ttsState == SpeechState.STOPPED) {
        partRead.partPlay = false
        if (!translation.autoTrans || translation.transDone) {
            startReading(true)
        } else {
            translatePage(false)
        }
    }
    aloud.restart = true
    showSpeakBar(false)
}

internal fun DialogViewRead.ttsPrev() {
    if (lockClick()) {
        return
    }
    if (isBusy(true)) {
        showToast(ctx, AppR.string.wait_retry)
    } else {
        setTtsMove(1)
    }
}

internal fun DialogViewRead.updatePlayIcon() {
    if (!miniWin.miniMode) return
    val buttonImage = this.playBtn ?: return
    val darkUi = AppState.darkUi
    val speakMode = aloud.speaking
    if (darkUi) {
        if (speakMode) {
            buttonImage.setImageResource(AppR.drawable.baseline_pause_dark_24)
        } else {
            buttonImage.setImageResource(AppR.drawable.baseline_play_arrow_dark_24)
        }
    } else if (speakMode) {
        buttonImage.setImageResource(AppR.drawable.baseline_pause_black_24)
    } else {
        buttonImage.setImageResource(AppR.drawable.baseline_play_arrow_black_24)
    }
    val busy = isBusy(false)
    val playBtn = this.playBtn
    if (busy) {
        playBtn?.setLoading(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), true)
    } else {
        playBtn?.setLoad(false)
    }
}

internal fun DialogViewRead.applyTtsIcons() {
    val res: Int
    val rewindIcon: Int
    if (layoutRtl) {
        if (AppState.darkUi) {
            res = AppR.drawable.baseline_fast_forward_dark_24
            rewindIcon = AppR.drawable.baseline_fast_rewind_dark_24
        } else {
            res = AppR.drawable.baseline_fast_forward_black_24
            rewindIcon = AppR.drawable.baseline_fast_rewind_black_24
        }
    } else if (AppState.darkUi) {
        res = AppR.drawable.baseline_fast_rewind_dark_24
        rewindIcon = AppR.drawable.baseline_fast_forward_dark_24
    } else {
        res = AppR.drawable.baseline_fast_rewind_black_24
        rewindIcon = AppR.drawable.baseline_fast_forward_black_24
    }
    this.prevBtn?.let { prevBtn ->
        prevBtn.setImageResource(res)
        nextBtn?.setImageResource(rewindIcon)
    }
    val rewindBtn = this.rewindBtn ?: return
    rewindBtn.setImageResource(res)
    forwardBtn?.setImageResource(rewindIcon)
}

internal fun DialogViewRead.applyTtsSettings() {
    aloud.initEngine()
    aloud.engine.applySettings()
}

/**
 * The read-aloud language: the TTS setting, else the translation target, the news locale or the page language (null:
 * the device language).
 */
internal fun DialogViewRead.readAloudLanguage(): String? = when {
    !TtsSettings.ttsLang.value.isNullOrEmpty() -> TtsSettings.ttsLang.value
    translation.autoTrans && !AlbumSettings.transCode.value.isNullOrEmpty() -> AlbumSettings.transCode.value
    readFromHtml -> newsLocale?.toString()
    else -> pageLang
}

internal fun DialogViewRead.updateSpeakBar() {
    if (aloud.speaking) return
    val fadeFrame = speakBar ?: return
    if (miniWin.miniMode || miniWin.miniAnim != null) {
        fadeFrame.hide(false)
    } else {
        updateBottomRows()
        speakBar?.show(true)
    }
}

internal fun DialogViewRead.showSpeakBar(show: Boolean) {
    if (speakBar == null || speakBarShown) {
        return
    }
    speakBarShown = true
    aloud.clearMove()
    speakFocusBtn = stopBtn
    if (isBusy(true)) {
        speakFocusBtn?.setLoading(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), true)
    }
    updatePlayIcon()
    if (miniWin.miniMode || miniWin.miniAnim != null) {
        speakBar?.hide(false)
    } else {
        updateBottomRows()
        speakBar?.show(show)
    }
}
