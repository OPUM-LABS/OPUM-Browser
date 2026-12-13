package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.Extras
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefTts
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.OutsideMark
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsJump
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import java.util.Locale
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Settings › Translate & read aloud › Text to Speech (2026-11-26: the voice was a dialog, the stop button's colour the
 * colour editor): reading aloud on or off, the voice (language, speed, tone, a sample to listen to), and the stop
 * button with the phone preview (in the middle while a text is read). Opened from the browser's read-aloud dialog
 * (`EXTRA_POPUP`) it tells the browser when reading aloud was switched (`EXTRA_TYPE` [SettingsResult.READ_ALOUD]).
 */
class TtsSettingsActivity : OpumComposeActivity() {
    private var fromPopup = false
    private var ttsAtStart = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        fromPopup = intent.getBooleanExtra("EXTRA_POPUP", false)
        ttsAtStart = TtsSettings.ttsMode.value
        super.onCreate(savedInstanceState)
    }

    override fun finish() {
        if (fromPopup && ttsAtStart != TtsSettings.ttsMode.value) {
            ttsAtStart = TtsSettings.ttsMode.value
            setResult(RESULT_OK, Intent().putExtra(Extras.KIND, SettingsResult.READ_ALOUD))
        }
        super.finish()
    }

    @Composable
    override fun Content() {
        val context: Context = this
        val on = rememberPref({ TtsSettings.ttsMode.value }) { TtsSettings.edit(context) { set(TtsSettings.ttsMode, it) } }
        val stopIcon = rememberPref({ TtsSettings.ttsIcon.value }) { TtsSettings.edit(context) { set(TtsSettings.ttsIcon, it) } }
        // speed and tone in tenths (5 = 0.5x), language as a locale tag ("" = the engine detects it)
        val lang = rememberPref({ TtsSettings.ttsLang.value ?: "" }) { TtsSettings.edit(context) { set(TtsSettings.ttsLang, it) } }
        val rate = rememberPref({ (TtsSettings.ttsRate.value.coerceIn(0.5f, 3f) * 10f).let { Math.round(it) } }) {
            TtsSettings.edit(context) { set(TtsSettings.ttsRate, it / 10f) }
        }
        val pitch = rememberPref({ (TtsSettings.ttsPitch.value.coerceIn(0.5f, 2f) * 10f).let { Math.round(it) } }) {
            TtsSettings.edit(context) { set(TtsSettings.ttsPitch, it / 10f) }
        }
        val color = rememberPref({ EditorSettings.ttsColor.value }) { c ->
            val at = MainConst.gradientColors.indexOf(c)
            EditorSettings.edit(context) {
                set(EditorSettings.ttsColor, c)
                if (at >= 0) set(EditorSettings.ttsPos, MainConst.presetPositions[at])
            }
            PrefEditor.color = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.ttsColor.value, EditorSettings.ttsAlpha.value)
        }
        val alpha = rememberPref({ EditorSettings.ttsAlpha.value }) {
            EditorSettings.edit(context) { set(EditorSettings.ttsAlpha, it) }
            PrefEditor.color = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(EditorSettings.ttsColor.value, EditorSettings.ttsAlpha.value)
        }
        var liveAlpha by remember { mutableIntStateOf(ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alpha.value)) }
        var languages by remember { mutableStateOf<List<Locale>?>(null) }
        var picking by remember { mutableStateOf(false) }
        var flash by remember { mutableStateOf(false) }
        LaunchedEffect(flash) { if (flash) { kotlinx.coroutines.delay(1800); flash = false } }
        var jump by remember { mutableStateOf<SettingsJump?>(null) }
        var resetting by remember { mutableStateOf(false) }
        val auto = stringResource(R.string.auto_detect)
        val sample = stringResource(R.string.tts_sample_text)

        // a speech engine for the language list, the engine's name and the sample, while the page is open. It is made
        // again when it died (the engine's process can crash; calls to a dead one fail without a word).
        val tts = remember { arrayOfNulls<TextToSpeech>(1) }
        var engineName by remember { mutableStateOf<String?>(null) }
        var speaking by remember { mutableStateOf(false) }
        val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

        /** The sample did not play: a message offers Android's speech settings ([SpeechGuard]). */
        fun failed() {
            speaking = false
            ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll()
            ch.opumlabs.opumbrowser.main.SpeechGuard.showDown(this@TtsSettingsActivity)
        }

        fun release() {
            try { tts[0]?.stop(); tts[0]?.shutdown() } catch (_: Exception) {}
            tts[0] = null
        }

        fun connect(then: ((TextToSpeech?) -> Unit)? = null) {
            release()
            try {
                tts[0] = TextToSpeech(context) { status ->
                    val engine = tts[0]
                    if (status != TextToSpeech.SUCCESS || engine == null) {
                        tts[0] = null
                        then?.invoke(null)
                        return@TextToSpeech
                    }
                    engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = ch.opumlabs.opumbrowser.main.SpeechGuard.started(utteranceId)
                        override fun onDone(utteranceId: String?) { ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId); main.post { speaking = false } }
                        override fun onStop(utteranceId: String?, interrupted: Boolean) { ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId); main.post { speaking = false } }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) { ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId); main.post { failed() } }
                        override fun onError(utteranceId: String?, errorCode: Int) { @Suppress("DEPRECATION") onError(utteranceId) }
                    })
                    engineName = try { engine.engines?.firstOrNull { it.name == engine.defaultEngine }?.label ?: engine.defaultEngine } catch (_: Exception) { null }
                    languages = try {
                        val preferred = MainApp.currentLocale().language
                        engine.availableLanguages?.toList()?.sortedWith(compareBy<Locale>({ preferred == null || it.language != preferred }, { it.displayName })) ?: emptyList()
                    } catch (_: Exception) { emptyList() }
                    then?.invoke(engine)
                }
            } catch (_: Exception) {
                then?.invoke(null)
            }
        }

        DisposableEffect(Unit) {
            connect()
            onDispose { ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll(); release() }
        }

        /** Says the sample; a dead engine is made again once, and a second failure says so ([SpeechGuard]). */
        fun speakSample() {
            speaking = true
            ch.opumlabs.opumbrowser.main.SpeechGuard.speak(
                tts[0], sample.replace('\n', ' '), "sample",
                prepare = { engine ->
                    val locale = MainUtil.parseLocale(lang.value.ifEmpty { null })
                    if (locale != null && engine.isLanguageAvailable(locale) >= 0) engine.language = locale else engine.language = MainApp.currentLocale()
                    engine.setSpeechRate(rate.value / 10f)
                    engine.setPitch(pitch.value / 10f)
                },
                recreate = { done -> connect(done) },
                onFailed = { failed() },
            )
        }

        fun stopSample() {
            ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll()
            try { tts[0]?.stop() } catch (_: Exception) {}
            speaking = false
        }

        SettingsScaffold(
            title = stringResource(R.string.tts_mode),
            onBack = { finish() },
            onReset = { resetting = true },
            jumpTo = jump,
            above = {
                StopPreview(stopIcon.value, ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color.value, liveAlpha), flash) {
                    flash = true
                    jump = SettingsJump(getString(R.string.stop_icon))
                }
            },
        ) {
            item { SettingSwitchRow(title = stringResource(R.string.tts_on), checked = on.value, onCheckedChange = on::set) }
            settingsFooter(getString(R.string.tts_info_1))
            settingsHeader(getString(R.string.hd_voice))
            item {
                SettingRow(
                    title = stringResource(R.string.tts_engine),
                    summary = engineName ?: stringResource(R.string.wait_retry),
                    onClick = { ch.opumlabs.opumbrowser.main.SpeechGuard.openSettings(context) },
                    mark = { OutsideMark() },
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.locale),
                    value = MainUtil.parseLocale(lang.value.ifEmpty { null })?.displayName ?: auto,
                    onClick = { if (languages == null) FileNames.showToastText(context, getString(R.string.wait_retry)) else picking = true },
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.voice_speed), value = rate.value, range = 5..30,
                    label = { "%.1fx".format(it / 10f) }, onValueChange = rate::set,
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.voice_tone), value = pitch.value, range = 5..20,
                    label = { "%.1fx".format(it / 10f) }, onValueChange = pitch::set,
                )
            }
            item {
                SettingRow(
                    title = stringResource(if (speaking) R.string.stop else R.string.tts_sample), summary = sample,
                    onClick = { if (speaking) stopSample() else speakSample() },
                )
            }
            settingsFooter(getString(R.string.tts_guide_1))
            settingsHeader(getString(R.string.hd_screen_button))
            item { SettingSwitchRow(title = stringResource(R.string.stop_icon), checked = stopIcon.value, onCheckedChange = { flash = true; stopIcon.set(it) }) }
            item {
                ButtonColorCircles(
                    title = stringResource(R.string.icon_color), enabled = stopIcon.value, reason = stringResource(R.string.stop_btn_off),
                    selected = color.value, transparency = liveAlpha,
                ) { flash = true; color.set(it) }
            }
            item {
                ButtonAlphaRow(
                    title = stringResource(R.string.color_alpha),
                    alpha.value, enabled = stopIcon.value,
                    onSet = { alpha.set(it); liveAlpha = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(it) }, onLive = { liveAlpha = it },
                )
            }
            settingsFooter(getString(R.string.stop_icon_info) + " " + getString(R.string.drag_move_guide))
        }

        if (picking) {
            val list = languages.orEmpty()
            ChoiceDialog(
                title = stringResource(R.string.locale),
                options = listOf(auto) + list.map { it.displayName },
                selectedIndex = if (lang.value.isEmpty()) 0 else 1 + list.indexOfFirst { it.toString() == lang.value },
                onSelect = { index -> lang.set(if (index == 0) "" else list[index - 1].toString()) },
                onDismiss = { picking = false },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    on.reload(TtsSettings.ttsMode.value); stopIcon.reload(TtsSettings.ttsIcon.value)
                    lang.reload(TtsSettings.ttsLang.value ?: ""); rate.reload(10); pitch.reload(10)
                    color.reload(EditorSettings.ttsColor.value); alpha.reload(EditorSettings.ttsAlpha.value); liveAlpha = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(alpha.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** The phone with the stop button in the middle, where the browser shows it while a text is read; a tap on it calls [onTapButton]. */
    @Composable
    private fun StopPreview(shown: Boolean, argb: Int, flash: Boolean, onTapButton: () -> Unit) {
        val bars = PreviewBars(
            BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, BrowserSettings.fixTop.value, BrowserSettings.fixBot.value,
            PdfSettings.topToBottom.value,
            TextFormat.parseIntList(MainSettings.topItems.value)?.toList().orEmpty(),
            TextFormat.parseIntList(MainSettings.botItems.value)?.toList().orEmpty(),
            EditorSettings.topAlpha.value.coerceIn(0, 90), EditorSettings.botAlpha.value.coerceIn(0, 90),
            BrowserSettings.tabBar.value, currentPreviewTabs(),
        )
        val density = LocalDensity.current
        fun spot(height: Float, width: Float): Triple<Float, Float, Float> = with(density) {
            val size = 30.dp.toPx()
            Triple((width - size) / 2f, (height - size) / 2f + 64.dp.toPx() * PreviewSize.SCALE, size)
        }
        PhonePreview(
            bars,
            onTap = { at, places, width ->
                if (!shown) return@PhonePreview
                val r = spot(places.below + (if (bars.showNavi) with(density) { PreviewSize.sys.toPx() } else 0f), width)
                val slack = with(density) { 8.dp.toPx() }
                if (at.x in (r.first - slack)..(r.first + r.third + slack) && at.y in (r.second - slack)..(r.second + r.third + slack)) onTapButton()
            },
            over = { _, _ ->
                if (shown) {
                    var box by remember { mutableStateOf(IntSize.Zero) }
                    Box(Modifier.fillMaxSize().onSizeChanged { box = it }) {
                        val r = spot(box.height.toFloat(), box.width.toFloat())
                        PreviewRoundButton(r.first, r.second, with(density) { r.third.toDp() }, argb, R.drawable.baseline_stop_black_24, flash)
                    }
                }
            },
            scrolling = false,
        )
        Text(
            stringResource(R.string.look_tap_guide), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        )
    }

    companion object {
        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            val color = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
            val pos = MainConst.presetPositions[5]
            if (TtsSettings.ttsMode.value) TtsSettings.reset(context, listOf(TtsSettings.ttsMode))
            if (!TtsSettings.ttsLang.value.isNullOrEmpty() || TtsSettings.ttsRate.value.compareTo(1.0f) != 0 || TtsSettings.ttsPitch.value.compareTo(1.0f) != 0) {
                TtsSettings.editLocal { set(TtsSettings.ttsLang, "") }; TtsSettings.editLocal { set(TtsSettings.ttsRate, 1.0f) }; TtsSettings.editLocal { set(TtsSettings.ttsPitch, 1.0f) }
                val prefs = PrefTts.get(context, false)
                prefs.removeKey("mTtsLang"); prefs.removeKey("mTtsRate"); prefs.removeKey("mTtsPitch"); prefs.save()
            }
            if (!TtsSettings.ttsIcon.value) TtsSettings.reset(context, listOf(TtsSettings.ttsIcon))
            if (EditorSettings.ttsAlpha.value == ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME && EditorSettings.ttsColor.value == color && EditorSettings.ttsPos.value.compareTo(pos) == 0) return
            EditorSettings.editLocal { set(EditorSettings.ttsAlpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }
            EditorSettings.editLocal { set(EditorSettings.ttsColor, color) }
            EditorSettings.editLocal { set(EditorSettings.ttsPos, pos) }
            PrefEditor.color = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
            val prefs = PrefEditor.get(context)
            prefs.removeKey("mTtsAlpha"); prefs.removeKey("mTtsColor"); prefs.removeKey("mTtsPos"); prefs.save()
        }
    }
}
