package ch.opumlabs.opumbrowser.ui.viewer

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.content.Intent
import android.graphics.Typeface
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.URLUtil
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import ch.opumlabs.opumbrowser.ui.components.EdgeBar
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import ch.opumlabs.opumbrowser.db.book.DbBookVpos
import androidx.compose.runtime.snapshotFlow
import androidx.activity.compose.BackHandler
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.Button
import ch.opumlabs.opumbrowser.ui.components.EmptyState
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogSaveSource
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefPdf
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.TtsDetailDialog
import ch.opumlabs.opumbrowser.ui.settings.FontSettingsActivity
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Plain-text viewer (`.txt`, `.xml`, source files, or a page address): opens `EXTRA_PATH` (a file path, content URI or
 * web address, with `EXTRA_REFERER` / `EXTRA_NAME`) or the intent's data. The text is a [TextPane]: whole paragraphs
 * (they were cut into pieces before 2026-12-14), a long press selects, pinch changes the size (the stored text size
 * percent), find, line numbers for source files. A tap shows or hides the bars; while the text is read aloud it goes on
 * from the tapped paragraph. Where the text was left is remembered. The pencil opens the text in [TextEditorActivity]
 * (2026-12-17); once it saved there, the text is read again.
 */
class TextViewerActivity : OpumComposeActivity() {

    companion object {
        const val EXTRA_PATH = "EXTRA_PATH"
        const val EXTRA_REFERER = "EXTRA_REFERER"
        const val EXTRA_NAME = "EXTRA_NAME"
        private const val TEXT_MIN = 50
        private const val TEXT_MAX = 500
        private const val BASE_SP = 18f
        private const val SOURCE_SP = 13f
        /** The longest text that is read. */
        private const val LIMIT = 24 * 1024 * 1024
        private val PLAIN = setOf("", "txt", "text", "md", "log", "srt", "vtt", "smi")
        private val MARKUP = setOf("htm", "html", "xhtml", "xml", "svg", "rss", "opml")
    }

    private var source: String? = null
    private var referer: String? = null
    private var name: String? = null
    /** The name to show: the one given, else the file's own. */
    private var title by mutableStateOf<String?>(null)
    private var sheet by mutableStateOf<ShownText?>(null)
    /** The first character on screen (kept for the next time) and the one to start with. */
    private var seen = 0
    private var restoreAt by mutableIntStateOf(0)
    private var loading by mutableStateOf(true)
    private var loadToken = 0
    private var textPercent by mutableIntStateOf(ReadSettings.textSize.value)
    private var exactPercent = 0f
    private var typefaceTick by mutableIntStateOf(0)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingStart = false
    private var speakState by mutableIntStateOf(0) // 0 stopped, 1 playing, 2 paused
    /** The piece read aloud now (characters of the text). */
    private var spoken by mutableStateOf<IntRange?>(null)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        // from another app: only its file, never one of the app's own (OutsideIntents)
        if (!ch.opumlabs.opumbrowser.main.OutsideIntents.screen(this)) { super.onCreate(savedInstanceState); finish(); return }
        readIntent(intent)
        textPercent = ReadSettings.textSize.value.coerceIn(TEXT_MIN, TEXT_MAX)
        super.onCreate(savedInstanceState)
        ScreenUtil.applyScreenOrientation(this)
        load()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!ch.opumlabs.opumbrowser.main.OutsideIntents.screen(this, intent)) return
        setIntent(intent)
        stopSpeaking()
        savePosition()
        readIntent(intent)
        load()
    }

    private fun readIntent(intent: Intent) {
        val data = intent.data
        if (data != null) {
            source = data.toString()
            referer = null
            name = null
        } else {
            source = intent.getStringExtra(EXTRA_PATH)
            referer = intent.getStringExtra(EXTRA_REFERER)
            name = intent.getStringExtra(EXTRA_NAME)
        }
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
        typefaceTick++
        if (speakState != 0) applyTtsPrefs()
    }

    override fun onPause() {
        super.onPause()
        saveTextSize()
        savePosition()
    }

    override fun onDestroy() {
        loadToken++
        stopSpeaking()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun saveTextSize() {
        ReadSettings.edit(applicationContext) { set(ReadSettings.textSize, textPercent) }
    }

    private fun savePosition() {
        val path = source ?: return
        if (sheet == null) return
        DbBookVpos.savePosition(applicationContext, seen, path)
    }

    private fun load() {
        val path = source
        val ref = referer
        val given = name
        val token = ++loadToken
        sheet = null
        title = given
        seen = 0
        loading = true
        if (path.isNullOrEmpty()) {
            loading = false
            return
        }
        val context = applicationContext
        lifecycleScope.launchWork(context, "TextViewer.load", {
            val shown = given?.takeIf { it.isNotBlank() } ?: FileNames.shownName(context, path)
            var failedMemory = false
            val text = try {
                val bytes = if (URLUtil.isNetworkUrl(path)) StreamUtil.download(context, path, ref, LIMIT)
                else StreamUtil.openUriInput(context, path)?.use { StreamUtil.readUpTo(it, LIMIT) }
                bytes?.takeIf { it.isNotEmpty() }?.let { ShownText(TextRows.decode(it, StreamUtil::guessCharset), extension(shown) in MARKUP) }
            } catch (e: Exception) {
                AppLog.skipped("TextViewerActivity.load", e)
                null
            } catch (_: OutOfMemoryError) {
                failedMemory = true
                null
            }
            Loaded(shown, text, DbBookVpos.positionOf(context, path), failedMemory)
        }) { result ->
            if (token != loadToken) return@launchWork
            title = result.name
            restoreAt = result.position
            seen = result.position
            sheet = result.sheet
            loading = false
            if (result.failedMemory) MainUtil.showToast(this, R.string.out_of_memory)
        }
    }

    private class Loaded(val name: String?, val sheet: ShownText?, val position: Int, val failedMemory: Boolean)

    private fun extension(name: String?): String = name?.substringAfterLast('.', "")?.lowercase().orEmpty()

    private fun shareText() {
        val text = sheet?.text ?: return
        val file = title?.takeIf { it.contains('.') } ?: "${title ?: "text"}.txt"
        lifecycleScope.launchWork(applicationContext, "TextViewer.share", {
            FileNames.shareCopy(applicationContext, file, text)
        }) { path -> if (path != null) AppIntents.shareFile(0, this, path, null, "text/plain") }
    }

    // ---- speech ----

    private fun applyTtsPrefs() {
        val engine = tts ?: return
        if (!ttsReady) return
        try {
            val tag = TtsSettings.ttsLang.value
            val locale = if (!tag.isNullOrEmpty()) Locale.forLanguageTag(tag) else Locale.getDefault()
            engine.language = locale
            val rate = TtsSettings.ttsRate.value.coerceIn(0.5f, 3.0f)
            val pitch = TtsSettings.ttsPitch.value.coerceIn(0.5f, 2.0f)
            engine.setSpeechRate(rate)
            engine.setPitch(pitch)
        } catch (e: Exception) {
            AppLog.skipped("TextViewerActivity.applyTtsPrefs", e)
        }
    }

    /** Reads aloud from character [from] on. */
    private fun startSpeaking(from: Int) {
        val text = sheet?.text ?: return
        val piece = TextRows.speech(text, from) ?: return
        spoken = piece
        speakState = 1
        if (tts == null) {
            pendingStart = true
            tts = ch.opumlabs.opumbrowser.main.SpeechGuard.create(applicationContext, speechListener) { engine ->
                runOnUiThread {
                    if (engine == null) {
                        speechFailed()
                    } else {
                        ttsReady = true
                        applyTtsPrefs()
                        if (pendingStart && speakState == 1) speakCurrent()
                        pendingStart = false
                    }
                }
            }
        } else if (ttsReady) {
            speakCurrent()
        }
    }

    private fun speakCurrent() {
        val text = sheet?.text ?: return
        val piece = spoken ?: return
        val words = text.substring(piece.first, piece.last + 1).take(TextToSpeech.getMaxSpeechInputLength())
        // a dead engine is made again once; when it still does not speak, the viewer says so (2026-11-26)
        ch.opumlabs.opumbrowser.main.SpeechGuard.speak(
            tts, words, "at${piece.first}",
            recreate = { done ->
                ch.opumlabs.opumbrowser.main.SpeechGuard.release(tts)
                ttsReady = false
                tts = ch.opumlabs.opumbrowser.main.SpeechGuard.create(applicationContext, speechListener) { engine ->
                    runOnUiThread { if (engine != null) { ttsReady = true; applyTtsPrefs() }; done(engine) }
                }
            },
            onFailed = { speechFailed() },
        )
    }

    /** What the engine reports while speaking: the next piece when one is done; a failure stops and says so. */
    private val speechListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) { ch.opumlabs.opumbrowser.main.SpeechGuard.started(utteranceId) }
        override fun onStop(utteranceId: String?, interrupted: Boolean) { ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId) }
        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId)
            runOnUiThread { speechFailed() }
        }
        override fun onError(utteranceId: String?, errorCode: Int) { @Suppress("DEPRECATION") onError(utteranceId) }
        override fun onDone(utteranceId: String?) {
            ch.opumlabs.opumbrowser.main.SpeechGuard.ended(utteranceId)
            runOnUiThread {
                if (speakState == 1 && utteranceId == "at${spoken?.first}") moveSpeaking(1)
            }
        }
    }

    /** Speaking did not work: it stops, and a message offers Android's speech settings. */
    private fun speechFailed() {
        if (speakState == 0) return
        stopSpeaking()
        ch.opumlabs.opumbrowser.main.SpeechGuard.showDown(this)
    }

    /** The next ([delta] 1) or the previous piece; after the last one speaking ends. */
    private fun moveSpeaking(delta: Int) {
        val text = sheet?.text ?: return
        val now = spoken ?: return
        val next = TextRows.speech(text, if (delta > 0) now.last + 1 else TextRows.speechBefore(text, now.first))
        if (next == null) { stopSpeaking(); return }
        spoken = next
        if (speakState == 1) speakCurrent()
    }

    private fun pauseSpeaking() {
        if (speakState != 1) return
        speakState = 2
        tts?.stop()
    }

    private fun stopSpeaking() {
        ch.opumlabs.opumbrowser.main.SpeechGuard.cancelAll()
        speakState = 0
        spoken = null
        pendingStart = false
        try { tts?.stop() } catch (_: Exception) {}
    }

    // ---- screen ----

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context: Context = this
        val state = rememberLazyListState()
        val snack = remember { SnackbarHostState() }
        var bars by remember { mutableStateOf(true) }
        var menu by remember { mutableStateOf(false) }
        var ttsDialog by remember { mutableStateOf(false) }
        var panel by remember { mutableIntStateOf(0) } // 1 brightness, 2 text size, 3 volume
        var wrap by remember { mutableStateOf(ReadSettings.textWrap.value) }
        val finder = remember { TextFinder() }
        val shown = sheet
        val source = extension(title) !in PLAIN
        val family = remember(typefaceTick, source) {
            var face: Typeface? = null
            if (ReadSettings.userFont.value && !ReadSettings.fontPath.value.isNullOrEmpty()) {
                face = StreamUtil.loadTypeface(context, FileNames.readerFontPath(context))
            } else if (ReadSettings.fontBold.value) {
                face = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            if (source) FontFamily.Monospace else face?.let { FontFamily(it) } ?: FontFamily.Default
        }
        val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (result.resultCode == RESULT_OK && uri != null) {
                AppIntents.keepUriPermission(applicationContext, uri)
                stopSpeaking()
                savePosition()
                finder.close()
                this.source = uri.toString()
                referer = null
                name = null
                load()
            }
        }

        // the editor hands back RESULT_OK once it saved: the file is read again (2026-12-17)
        val edit = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                stopSpeaking()
                savePosition()
                load()
            }
        }
        fun startEditor() {
            stopSpeaking()
            edit.launch(TextEditorActivity.intent(context, this@TextViewerActivity.source, title, referer))
        }

        // where the text was left, then keeping track of where it is
        LaunchedEffect(shown) {
            if (shown == null) return@LaunchedEffect
            state.scrollToItem(if (restoreAt > 0) TextRows.rowAt(shown.rows, restoreAt) else 0)
            snapshotFlow { state.firstVisibleItemIndex }.collect { seen = shown.rows.getOrNull(it)?.start ?: 0 }
        }
        LaunchedEffect(spoken) {
            val at = spoken?.first ?: return@LaunchedEffect
            val row = TextRows.rowAt(shown?.rows ?: return@LaunchedEffect, at)
            if (state.layoutInfo.visibleItemsInfo.none { it.index == row }) state.animateScrollToItem(row)
        }
        FindInText(finder, shown, state) { seen }
        BackHandler(finder.open) { finder.close() }
        // the bars make room while the finger scrolls on, and come back on the way up
        val follow = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.UserInput) {
                        if (consumed.y < -8f) bars = false else if (consumed.y > 8f) bars = true
                    }
                    return Offset.Zero
                }
            }
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize().imePadding()) {
                val edges = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
                when {
                    shown != null -> TextPane(
                        shown, state, family, (if (source) SOURCE_SP else BASE_SP) * textPercent / 100f, wrap, numbers = source, finder = finder,
                        padding = PaddingValues(start = 16.dp, end = 16.dp, top = edges.calculateTopPadding() + 72.dp, bottom = edges.calculateBottomPadding() + 80.dp),
                        onZoom = { zoomText(it) },
                        onTap = { row -> if (speakState != 0) startSpeaking(shown.rows[row].start) else if (!finder.open) bars = !bars },
                        modifier = Modifier.fillMaxSize().nestedScroll(follow), spoken = spoken,
                    )
                    loading -> Spinner(Modifier.align(Alignment.Center))
                    this@TextViewerActivity.source == null -> EmptyState(
                        R.drawable.outline_sticky_note_black_24, stringResource(R.string.txt_viewer), modifier = Modifier.align(Alignment.Center),
                        action = {
                            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                                androidx.compose.material3.OutlinedButton(onClick = { startActivity(TextEditorActivity.intent(context, null)) }) { Text(stringResource(R.string.text_new)) }
                                Button(onClick = { pickFile(openDoc) }) { Text(stringResource(R.string.open_file)) }
                            }
                        },
                    )
                    else -> Text(stringResource(R.string.empty), Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyLarge)
                }

                // keeps the clock readable while the bar is away
                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)).statusBarsPadding())
                EdgeBar(bars || finder.open || shown == null, top = true, Modifier.align(Alignment.TopCenter)) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        Box(Modifier.statusBarsPadding().displayCutoutPadding().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
                            if (finder.open) {
                                FindBar(finder)
                            } else {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { finish() }) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                                    Text(
                                        title ?: stringResource(R.string.doc),
                                        Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    IconButton(onClick = { finder.open = true }, enabled = shown != null) { Icon(Sym.Search, stringResource(R.string.find_word)) }
                                    IconButton(onClick = { startEditor() }, enabled = shown != null) { Icon(Sym.Edit, stringResource(R.string.edit)) }
                                    Box {
                                        IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                                        BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                                            val network = URLUtil.isNetworkUrl(this@TextViewerActivity.source)
                                            BubbleMenuItem(stringResource(R.string.open_file), { menu = false; pickFile(openDoc) }, R.drawable.outline_sticky_note_black_24)
                                            BubbleMenuItem(stringResource(R.string.text_new), { menu = false; startActivity(TextEditorActivity.intent(context, null)) }, R.drawable.outline_description_black_24)
                                            BubbleMenuItem(stringResource(R.string.share), { menu = false; shareText() }, R.drawable.outline_share_black_24, enabled = shown != null)
                                            if (network) {
                                                BubbleMenuItem(stringResource(R.string.save), { menu = false; saveText(snack) }, R.drawable.outline_download_black_24, enabled = shown != null)
                                                BubbleMenuItem(stringResource(R.string.copy_url), {
                                                    menu = false
                                                    MainUtil.copyTextToast(context, R.string.copied_clipboard, "Copied URL", this@TextViewerActivity.source)
                                                }, R.drawable.outline_link_black_24)
                                            }
                                            BubbleMenuItem(stringResource(R.string.text_wrap), {
                                                menu = false
                                                wrap = !wrap
                                                ReadSettings.edit(applicationContext) { set(ReadSettings.textWrap, wrap) }
                                            }, R.drawable.outline_wrap_text_black_24, checked = wrap)
                                            BubbleMenuItem(stringResource(R.string.font), {
                                                menu = false
                                                startActivity(Intent(context, FontSettingsActivity::class.java).putExtra(FontSettingsActivity.EXTRA_PAGE, true))
                                            }, R.drawable.outline_text_fields_black_24)
                                            BubbleMenuItem(stringResource(R.string.tts_settings_item), {
                                                menu = false
                                                stopSpeaking()
                                                ttsDialog = true
                                            }, R.drawable.outline_volume_up_black_24)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                EdgeBar((bars || speakState != 0) && shown != null && !finder.open, top = false, Modifier.align(Alignment.BottomCenter)) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(
                            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { panel = 1 }) { Icon(painterResource(R.drawable.outline_brightness_6_black_24), stringResource(R.string.brightness)) }
                            IconButton(onClick = { panel = 2 }) { Icon(painterResource(R.drawable.outline_text_fields_black_24), stringResource(R.string.text_size)) }
                            IconButton(onClick = { panel = 3 }) { Icon(painterResource(R.drawable.outline_volume_up_black_24), stringResource(R.string.volume)) }
                            Box(Modifier.weight(1f))
                            if (speakState != 0) {
                                IconButton(onClick = { moveSpeaking(-1) }) { Icon(painterResource(R.drawable.baseline_fast_rewind_black_24), stringResource(R.string.seek_rewind)) }
                            }
                            if (speakState == 1) {
                                IconButton(onClick = { pauseSpeaking() }) { Icon(painterResource(R.drawable.baseline_pause_black_24), stringResource(R.string.pause)) }
                            } else {
                                IconButton(onClick = { startSpeaking(spoken?.first ?: firstWhole(state) ?: seen) }) { Icon(painterResource(R.drawable.baseline_play_arrow_black_24), stringResource(R.string.speak_page)) }
                            }
                            if (speakState != 0) {
                                IconButton(onClick = { stopSpeaking() }) { Icon(painterResource(R.drawable.baseline_stop_black_24), stringResource(R.string.stop)) }
                                IconButton(onClick = { moveSpeaking(1) }) { Icon(painterResource(R.drawable.baseline_fast_forward_black_24), stringResource(R.string.seek_forward)) }
                            }
                        }
                    }
                }

                SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp))

                if (panel != 0) {
                    ModalBottomSheet(onDismissRequest = { if (panel == 2) saveTextSize(); panel = 0 }) {
                        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                            when (panel) {
                                1 -> BrightnessControls()
                                2 -> {
                                    Text(stringResource(R.string.text_size) + ": $textPercent%", style = MaterialTheme.typography.titleMedium)
                                    AppSlider(
                                        value = textPercent.toFloat(),
                                        onValueChange = { textPercent = it.roundToInt().coerceIn(TEXT_MIN, TEXT_MAX) },
                                        valueRange = TEXT_MIN.toFloat()..TEXT_MAX.toFloat(),
                                    )
                                    TextButton(onClick = { textPercent = 100 }) { Text(stringResource(R.string.reset)) }
                                }
                                3 -> VolumeControls()
                            }
                        }
                    }
                }
            }
        }
        if (ttsDialog) TtsDetailDialog(context) { ttsDialog = false; applyTtsPrefs() }
    }

    /** Where the first paragraph starts that begins on screen. */
    private fun firstWhole(state: LazyListState): Int? =
        state.layoutInfo.visibleItemsInfo.firstOrNull { it.offset >= 0 }?.let { sheet?.rows?.getOrNull(it.index)?.start }

    /** Size changes from a pinch come in tiny steps, so they are added up before they are rounded. */
    private fun zoomText(by: Float) {
        if (exactPercent.roundToInt() != textPercent) exactPercent = textPercent.toFloat()
        exactPercent = (exactPercent * by).coerceIn(TEXT_MIN.toFloat(), TEXT_MAX.toFloat())
        textPercent = exactPercent.roundToInt()
    }

    private fun pickFile(launcher: androidx.activity.result.ActivityResultLauncher<Intent>) {
        try {
            launcher.launch(
                Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/*", "application/json", "application/xml", "application/javascript"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),
            )
        } catch (e: Exception) {
            AppLog.skipped("TextViewerActivity.pickFile", e)
        }
    }

    /** Saves a text from the web as a file. */
    private fun saveText(snack: SnackbarHostState) {
        val text = sheet?.text ?: return
        var dialog: DialogSaveSource? = null
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(this, requestCodes = intArrayOf(19), onResult = { c, r, intent -> dialog?.onPickResult(c, r, intent) }) { host ->
            DialogSaveSource(host, title, text, null, object : DownPageListener {
                override fun onSave(url: String?, path: String?, bitmap: android.graphics.Bitmap?) {
                    dialog?.dismiss()
                    lifecycleScope.launch {
                        if (path.isNullOrEmpty()) {
                            snack.showSnackbar(getString(R.string.save_fail))
                        } else if (snack.showSnackbar(getString(R.string.save_success), getString(R.string.open_with)) == SnackbarResult.ActionPerformed) {
                            AppIntents.openWithApp(this@TextViewerActivity, path, "text/plain", true, false)
                        }
                    }
                }
            }).also { dialog = it }
        }
    }

    @Composable
    private fun BrightnessControls() {
        var user by remember { mutableStateOf(PdfSettings.userBrightness.value) }
        var value by remember { mutableFloatStateOf(PdfSettings.brightness.value.toFloat()) }
        fun store() {
            PdfSettings.editLocal { set(PdfSettings.userBrightness, user) }
            PdfSettings.editLocal { set(PdfSettings.brightness, value.roundToInt()) }
            ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
            val editor = PrefPdf.get(applicationContext, false)
            editor.putBool("mUserBright", user)
            editor.putInt(PdfSettings.brightness.value, "mBright")
            editor.saveAsync()
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.user_defined), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = user, onCheckedChange = { user = it; store() })
        }
        Text(stringResource(R.string.brightness) + ": ${value.roundToInt()}%", Modifier.padding(top = 8.dp))
        AppSlider(
            value = value,
            onValueChange = { value = it; if (user) store() },
            valueRange = 0f..100f,
            enabled = user,
            modifier = Modifier.alpha(if (user) 1f else 0.5f),
        )
        Text(stringResource(R.string.bright_info), style = MaterialTheme.typography.bodySmall)
    }

    @Composable
    private fun VolumeControls() {
        val audio = remember { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        var value by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
        Text(stringResource(R.string.volume) + ": ${(value * 100 / max).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
        AppSlider(
            value = value,
            onValueChange = { value = it; audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.roundToInt(), 0) },
            valueRange = 0f..max.toFloat(),
            steps = (max - 1).coerceAtLeast(0),
        )
    }
}
