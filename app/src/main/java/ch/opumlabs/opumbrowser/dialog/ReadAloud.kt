package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.WebView
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.TtsItem
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.SpeechEngine
import ch.opumlabs.opumbrowser.main.SpeechGuard
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem

/**
 * Reading a page aloud paragraph by paragraph, for the reader ([DialogViewRead]) and the translation view
 * ([DialogViewTrans]): the position in the text, play / pause / stop / skip, the word marking on the page (the page
 * has the tts_mark script) and the [SpeechEngine]. The screen gives its page, language and controls through [Host].
 */
internal class ReadAloud(private val host: Host) {
    interface Host {
        val page: WebView?
        val context: Context?
        val activity: Activity?

        /** The paragraphs are a translation (positions are counted in the original paragraph). */
        val translated: Boolean

        /** Words are marked while they are spoken (else only when skipping). */
        val markWords: Boolean

        /** The speaking controls are shown: a start that was not asked for is left running. */
        val controlsShown: Boolean

        /** The language to speak, or null for the device language. */
        fun language(): String?

        /** False while the screen is not ready for a state change (it is being built or is gone). */
        fun canChangeState(): Boolean

        /** The state changed: the screen updates its controls (on the main thread). */
        fun onStateChanged()

        /** Reading stopped: the screen resets its controls. */
        fun onStopped()

        /** Reading paused. */
        fun onPaused() {}

        /** The engine is ready to speak. */
        fun onEngineReady() {}
    }

    val engine = SpeechEngine(Progress())

    /** The text in speakable pieces, or null when nothing is being read. */
    var paragraphs: ArrayList<TtsItem?>? = null
        private set

    /** The piece being read. */
    var index = 0
        private set

    /** Where in the piece the current utterance started, and where the last spoken word began (pause resumes there). */
    var startPos = 0
        private set
    private var endPos = 0

    var state = SpeechState.STOPPED
        private set

    /** Speaking, or about to (the play button shows pause). */
    var speaking = false

    /** The piece a skip moved to ([NO_MOVE]: none); reading jumps there shortly after the last skip. */
    private var moveIndex = NO_MOVE
    private var jump = false
    private var rangeStart = 0
    private var rangeEnd = 0

    /** The next marking also scrolls the page to the word (after play was pressed). */
    var restart = false

    private var queue: List<ReadItem?>? = null
    private val main = Handler(Looper.getMainLooper())

    /** Reading goes on at the piece the skips ended on (or the marking catches up while still speaking). */
    private val moveTask = Runnable {
        val target = if (!speaking) 0 else moveIndex
        if (!speaking || target == NO_MOVE) {
            return@Runnable
        }
        moveIndex = NO_MOVE
        jump = false
        if (state != SpeechState.PAUSED) {
            highlight(rangeStart, rangeEnd, index, false)
        } else {
            index = target - 1
            start(false, null)
        }
    }

    /** Makes the engine when there is none; true when it was made now. */
    fun initEngine(): Boolean = engine.create(host.context) { status ->
        if (status == TextToSpeech.ERROR) {
            reset()
        } else if (status == TextToSpeech.SUCCESS) {
            host.onEngineReady()
        }
    }

    /** The language for the next sentence. */
    fun applyLanguage() = engine.applyLanguage(host.language())

    /**
     * Starts reading: [fromStart] with [items] from their first piece, else the piece after the current one. Nothing to
     * read stops.
     */
    fun start(fromStart: Boolean, items: List<ReadItem?>?) {
        if (host.page == null) {
            return
        }
        clearSelection()
        speaking = true
        startPos = 0
        endPos = 0
        if (fromStart && items.isNullOrEmpty()) {
            stopped()
            return
        }
        queue = if (fromStart) items else null
        Background.run(host.context, Runnable { speakPiece() })
    }

    /** Speaks the queued text from its start, or the next piece. */
    private fun speakPiece() {
        val items = queue
        queue = null
        initEngine()
        if (engine.tts == null) {
            return
        }
        state = SpeechState.SPEAKING
        speaking = true
        try {
            if (items != null) {
                paragraphs = DialogViewRead.ttsChunks(items, host.translated)
                index = 0
            } else {
                index++
            }
            val text = paragraphs?.getOrNull(index)?.speech
            if (text.isNullOrEmpty()) {
                stopped()
                return
            }
            say(text)
        } catch (_: Exception) {
            state = SpeechState.STOPPED
            speaking = false
        }
    }

    /** Goes on after a pause, from the last spoken word. */
    fun resume() {
        initEngine()
        if (engine.tts == null) {
            return
        }
        state = SpeechState.SPEAKING
        speaking = true
        try {
            val text = paragraphs?.getOrNull(index)?.speech
            if (text.isNullOrEmpty()) {
                stopped()
                return
            }
            startPos += endPos
            val remaining = text.substring(startPos)
            if (remaining.isEmpty()) {
                stopped()
                return
            }
            say(remaining)
        } catch (_: Exception) {
            state = SpeechState.STOPPED
            speaking = false
        }
    }

    /** A dead engine is made again once; when it still does not speak, the screen says so (2026-11-26). */
    private fun say(text: String) {
        engine.stop()
        if (state == SpeechState.SPEAKING && engine.speak(host.context, text, prepare = { applyLanguage() }, onFailed = { failed() })) {
            setState(SpeechState.SPEAKING, true)
        }
    }

    /** Skips back ([step] 1), forward (2) or marks the current piece (0); reading goes on there 200 ms after the last skip. */
    fun move(step: Int) {
        val page = host.page ?: return
        val pieces = paragraphs ?: return
        var target = moveIndex
        if (target == NO_MOVE) {
            target = index
            moveIndex = target
        }
        if (step == 1) {
            target--
        } else if (step == 2) {
            target++
        }
        target = target.coerceAtMost(pieces.size - 1).coerceAtLeast(0)
        val text = pieces.getOrNull(target)?.speech
        if (text.isNullOrEmpty()) {
            return
        }
        speaking = true
        page.removeCallbacks(moveTask)
        if (step != 0) {
            pause(false)
        }
        highlight(0, text.length, target, true)
        moveIndex = target
        jump = true
        page.postDelayed(moveTask, 200L)
    }

    /** Forgets a pending skip. */
    fun clearMove() {
        moveIndex = NO_MOVE
        jump = false
    }

    /** The pause button: pauses, or stops when nothing is playing. */
    fun pauseOrStop() {
        speaking = false
        clearMove()
        if (state == SpeechState.STOPPED) {
            stop()
        } else {
            pause(true)
        }
    }

    fun pause(clearSelection: Boolean) {
        if (clearSelection) {
            clearSelection()
        }
        state = SpeechState.PAUSED
        engine.stop()
        host.onPaused()
    }

    fun stop() {
        SpeechGuard.cancelAll()
        clearSelection()
        state = SpeechState.STOPPED
        speaking = false
        paragraphs = null
        index = 0
        startPos = 0
        endPos = 0
        try {
            engine.stop()
            host.onStopped()
        } catch (e: Exception) {
            ch.opumlabs.opumbrowser.main.AppLog.skipped("ReadAloud.stop", e)
        }
    }

    /** Stops and frees the engine (the screen closes or the engine failed to start). */
    fun reset() {
        clearSelection()
        state = SpeechState.STOPPED
        speaking = false
        paragraphs = null
        index = 0
        startPos = 0
        endPos = 0
        engine.shutdown()
    }

    /** Reading aloud did not work: it stops, and a message offers Android's speech settings. */
    fun failed() {
        SpeechGuard.cancelAll()
        if (state == SpeechState.STOPPED && !speaking) return
        stopped()
        SpeechGuard.showDown(host.activity)
    }

    /** Nothing (more) to read. */
    private fun stopped() {
        state = SpeechState.STOPPED
        speaking = false
        paragraphs = null
        index = 0
        setState(SpeechState.STOPPED, false)
    }

    /** [translating]: still speaking while the translation runs, the controls are left as they are. */
    fun setState(state: SpeechState, translating: Boolean) {
        if (!host.canChangeState()) {
            return
        }
        this.state = state
        if (state == SpeechState.SPEAKING) {
            speaking = true
        } else {
            speaking = false
            clearSelection()
        }
        if (state == SpeechState.SPEAKING && translating) {
            return
        }
        main.post { host.onStateChanged() }
    }

    /** Marks the words from [start] to [end] of piece [piece]; [force] also reports where they are (to scroll there). */
    fun highlight(start: Int, end: Int, piece: Int, force: Boolean) {
        var scroll = force
        if (restart) {
            restart = false
            scroll = true
        }
        val markWords = host.markWords
        val page = host.page
        if ((!markWords && !scroll) || page == null) {
            return
        }
        val item = paragraphs?.getOrNull(piece) ?: return
        val offset = item.end
        val sb = StringBuilder("(function(){var ele=document.getElementById('")
        sb.append(item.start).append("');setSelRange(ele,").append(start + offset).append(",").append(offset + end).append(");")
        if (scroll) {
            sb.append("var tag='onTtsMark';var val=0;var bcr=null;if(range){bcr=range.getBoundingClientRect();}else{bcr=ele.getBoundingClientRect();}if(bcr){val=bcr.top+','+bcr.bottom;}android.onJsResult(tag,val);")
            if (!markWords) {
                sb.append("window.getSelection().removeAllRanges();")
            }
        }
        sb.append("})();")
        evalJsNow(page, sb.toString(), true)
    }

    fun clearSelection() {
        val page = host.page ?: return
        evalJsNow(page, "window.getSelection().removeAllRanges();", true)
    }

    private inner class Progress : UtteranceProgressListener() {
        override fun onDone(utteranceId: String?) {
            SpeechGuard.ended(utteranceId)
            val pieces = paragraphs
            if (pieces == null || index >= pieces.size - 1) {
                setState(SpeechState.STOPPED, false)
            } else {
                start(false, null)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            SpeechGuard.ended(utteranceId)
            main.post { failed() }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            @Suppress("DEPRECATION") onError(utteranceId)
        }

        override fun onStop(utteranceId: String?, interrupted: Boolean) {
            SpeechGuard.ended(utteranceId)
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            rangeStart = startPos + start
            rangeEnd = startPos + end
            endPos = start
            if (!jump) {
                highlight(rangeStart, rangeEnd, index, false)
            }
        }

        override fun onStart(utteranceId: String?) {
            SpeechGuard.started(utteranceId)
            when (state) {
                SpeechState.SPEAKING -> setState(SpeechState.SPEAKING, false)
                SpeechState.PAUSED -> pause(true)
                // started while stopped (a late start): stop it unless the controls are shown
                SpeechState.STOPPED -> if (!host.controlsShown) {
                    main.postDelayed({ if (!host.controlsShown) stop() }, 100L)
                }
            }
        }
    }

    companion object {
        const val NO_MOVE = -1234
    }
}
