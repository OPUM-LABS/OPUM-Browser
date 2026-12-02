package ch.opumlabs.opumbrowser.main

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import java.util.Locale

/**
 * One text-to-speech engine for a screen that reads aloud (browser, reader, translation view): made on first use, keeps
 * the speech rate, pitch and language it set (so they are only set again when they change), is made again by
 * [SpeechGuard] when it died, and is shut down with the screen. [progress] hears when an utterance starts and ends.
 */
class SpeechEngine(private val progress: UtteranceProgressListener) {
    /** The engine, or null before [create] / after [shutdown]. */
    var tts: TextToSpeech? = null
        private set
    private var rateSet = 1f
    private var pitchSet = 1f
    private var languageSet: String? = null

    /** Makes the engine when there is none; true when it was made now ([onInit] then hears when it is ready). */
    fun create(context: Context?, onInit: TextToSpeech.OnInitListener): Boolean {
        if (context == null || tts != null) {
            return false
        }
        return try {
            val engine = TextToSpeech(context, onInit)
            engine.setOnUtteranceProgressListener(progress)
            tts = engine
            rateSet = 1f
            pitchSet = 1f
            languageSet = null
            true
        } catch (e: Exception) {
            AppLog.skipped("SpeechEngine.create", e)
            false
        }
    }

    /** Rate and pitch from the settings (kept within 0.5–3 and 0.5–2, the settings corrected too); set when changed. */
    fun applySettings() {
        val engine = tts ?: return
        val rate = TtsSettings.ttsRate.value.coerceIn(0.5f, 3.0f)
        if (rate != TtsSettings.ttsRate.value) TtsSettings.editLocal { set(TtsSettings.ttsRate, rate) }
        val pitch = TtsSettings.ttsPitch.value.coerceIn(0.5f, 2.0f)
        if (pitch != TtsSettings.ttsPitch.value) TtsSettings.editLocal { set(TtsSettings.ttsPitch, pitch) }
        try {
            if (rate != rateSet) {
                rateSet = rate
                engine.setSpeechRate(rate)
            }
            if (pitch != pitchSet) {
                pitchSet = pitch
                engine.setPitch(pitch)
            }
        } catch (e: Exception) {
            AppLog.skipped("SpeechEngine.applySettings", e)
        }
    }

    /**
     * Speaks [language] (a locale such as "en_US"), or the device language when it is empty or the engine lacks it.
     * Set only when it changed since the last call.
     */
    fun applyLanguage(language: String?) {
        val engine = tts ?: return
        val wanted = if (language.isNullOrEmpty()) MainApp.currentLocale().toString() else language
        if (wanted == languageSet) {
            return
        }
        languageSet = wanted
        var locale: Locale? = MainUtil.parseLocale(wanted)
        if (locale == null || !isAvailable(engine, locale)) {
            locale = MainApp.currentLocale()
        }
        try {
            engine.language = locale
        } catch (e: Exception) {
            AppLog.skipped("SpeechEngine.applyLanguage", e)
        }
    }

    /** The language is set again on the next [applyLanguage] (the page or setting changed). */
    fun forgetLanguage() {
        languageSet = null
    }

    val isSpeaking: Boolean
        get() = try {
            tts?.isSpeaking == true
        } catch (_: Exception) {
            false
        }

    /** Stops what is being said. */
    fun stop() {
        try {
            val engine = tts
            if (engine != null && engine.isSpeaking) {
                engine.stop()
            }
        } catch (e: Exception) {
            AppLog.skipped("SpeechEngine.stop", e)
        }
    }

    /**
     * Says [text] ([SpeechGuard.speak]): rate and pitch, then [prepare] (the language) are set first, also on an engine
     * made again; [onFailed] runs when no engine could say it.
     */
    fun speak(
        context: Context?,
        text: String,
        id: String = "0",
        queue: Int = TextToSpeech.QUEUE_FLUSH,
        prepare: () -> Unit,
        onFailed: () -> Unit,
    ): Boolean = SpeechGuard.speak(
        tts, text, id, queue,
        prepare = { applySettings(); prepare() },
        recreate = { done -> recreate(context, done) },
        onFailed = onFailed,
    )

    /** Lets the (dead) engine go and makes a new one; [onReady] gets it once it can speak, or null. */
    fun recreate(context: Context?, onReady: (TextToSpeech?) -> Unit) {
        SpeechGuard.release(tts)
        tts = null
        rateSet = 1f
        pitchSet = 1f
        languageSet = null
        if (context == null) {
            onReady(null)
            return
        }
        tts = SpeechGuard.create(context, progress, onReady)
    }

    /** Stops and frees the engine. */
    fun shutdown() {
        val engine = tts ?: return
        tts = null
        languageSet = null
        try {
            if (engine.isSpeaking) {
                engine.stop()
            }
            engine.shutdown()
        } catch (e: Exception) {
            AppLog.skipped("SpeechEngine.shutdown", e)
        }
    }

    private fun isAvailable(engine: TextToSpeech, locale: Locale): Boolean = try {
        val status = engine.isLanguageAvailable(locale)
        status == TextToSpeech.LANG_AVAILABLE || status == TextToSpeech.LANG_COUNTRY_AVAILABLE || status == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
    } catch (_: Exception) {
        false
    }
}
