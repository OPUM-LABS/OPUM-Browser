
package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.os.Handler
import java.lang.Exception
import ch.opumlabs.opumbrowser.main.SpeechEngine

/** The browser's text-to-speech engine (shared [SpeechEngine] code), made on first use. */
internal val WebViewActivity.speech: SpeechEngine
    get() = speechState.engine ?: SpeechEngine(TtsProgressListener(this)).also { speechState.engine = it }

fun WebViewActivity.applyTtsSettings() {
    initTts()
    if (speech.tts == null) {
        return
    }
    speech.applySettings()
    speechState.ttsLang = null
    checkPageLanguage(true)
}

/** Read-aloud language: the setting, else the page's language, else the device language. */
fun WebViewActivity.applyTtsLanguage() {
    speech.applyLanguage(TtsSettings.ttsLang.value.takeUnless { it.isNullOrEmpty() } ?: speechState.ttsLang)
}

fun WebViewActivity.initTts(): kotlin.Boolean {
    if (TtsSettings.ttsMode.value && appContext != null) {
        if (speech.tts == null) {
            try {
                if (!speech.create(appContext, ttsInitListener(this))) {
                    return false
                }
                if (!TtsSettings.ttsIcon.value) {
                    removeTtsPanel()
                    return true
                }
                if (speechState.ttsButton != null) return true
                val handler = mainHandler ?: return true
                handler.post(showTtsPanel(this))
                return true
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivitySpeech.initTts", e)
            }
        } else {
            if (!TtsSettings.ttsIcon.value) {
                removeTtsPanel()
                return false
            }
            val handler: Handler? = if (speechState.ttsButton == null) mainHandler else null
            if (speechState.ttsButton == null && handler != null) {
                handler.post(showTtsPanel(this))
                return false
            }
        }
    }
    return false
}

/** Reading aloud did not work: the stop button goes, and a message offers Android's speech settings. */
fun WebViewActivity.ttsFailed() {
    ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll()
    speechState.pageSpeechBlocked = false
    if (!speechState.ttsSpeaking && !speechState.ttsPanelShown) return
    speechState.ttsSpeaking = false
    updateTtsPanel(false, false)
    if (!isPaused && !isClosing) ch.opumlabs.opumbrowser.main.SpeechGuard.showDown(this)
}

fun WebViewActivity.shutdownTts() {
    speechState.pageSpeechBlocked = true
    speechState.ttsSpeaking = false
    speechState.ttsLang = null
    speech.forgetLanguage()
    removeTtsPanel()
    if (speech.tts == null) {
        speechState.pageSpeechBlocked = false
    } else {
        runInBackground(Runnable { ttsShutdown(this) })
    }
}

fun WebViewActivity.updateTtsPanel(isShown: kotlin.Boolean, animate: kotlin.Boolean) {
    speechState.pageSpeechBlocked = (animate) == true
    speechState.ttsPanelShown = (isShown) == true
    val handler: Handler? = if (speechState.ttsButton != null) mainHandler else null
    if (speechState.ttsButton != null && handler != null) {
        handler.post(updateTtsPanel(this, isShown, animate))
    } else {
        speechState.pageSpeechBlocked = false
        speechState.ttsPanelShown = false
    }
}

fun WebViewActivity.removeTtsPanel() {
    if (speechState.ttsButton == null) return
    val handler = mainHandler ?: return
    handler.post { removeTtsPanel(this) }
}

fun WebViewActivity.stopTts() {
    ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll()
    speechState.pageSpeechBlocked = true
    speechState.ttsSpeaking = false
    speechState.ttsPanelShown = false
    if (speech.tts == null) {
        speechState.pageSpeechBlocked = false
        return
    }
    speechState.ttsButton?.fadeAway()
    runInBackground(Runnable { ttsStop(this) })
}
