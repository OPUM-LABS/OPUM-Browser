package ch.opumlabs.opumbrowser.dialog

import android.content.DialogInterface
import android.graphics.Bitmap
import android.webkit.URLUtil
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.ui.theme.OpumTheme
import ch.opumlabs.opumbrowser.ui.viewer.FindBar
import ch.opumlabs.opumbrowser.ui.viewer.FindInText
import ch.opumlabs.opumbrowser.ui.viewer.TextFinder
import ch.opumlabs.opumbrowser.ui.viewer.TextPane
import ch.opumlabs.opumbrowser.ui.viewer.TextRows
import ch.opumlabs.opumbrowser.ui.viewer.ShownText
import ch.opumlabs.opumbrowser.web.WebNestView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The page's source ([pageUrl] its address, [pageTitle] its title) as coloured text with line numbers ([TextPane]):
 * as the server sends it, or (menu) the page as it is now, after its scripts changed it; that one is also shown when the
 * address cannot be read again. Find, copy, share, save ([DialogSaveSource]), line breaks on / off; two fingers change
 * the size. Until 2026-12-14 this was the web view's own "view-source:" page with its tiny text.
 */
class DialogViewSrc(
    mainActivity: MainActivity?,
    webNestView: WebNestView?,
    private val pageUrl: String?,
    private val pageTitle: String?,
) : ComposeFullDialog(mainActivity) {

    private var host: MainActivity? = mainActivity
    private var page: WebNestView? = webNestView
    var saveDialog: DialogSaveSource? = null
        private set

    private var sheet by mutableStateOf<ShownText?>(null)
    private var loading by mutableStateOf(true)
    /** Shows the page as it is now instead of what the server sent. */
    private var live by mutableStateOf(false)
    private var loadJob: Job? = null
    private val finder = TextFinder()
    private val snack = SnackbarHostState()

    init {
        setPage {
            // follows a theme change while it is open
            val dark by AppState.darkUiFlow.collectAsState()
            OpumTheme(darkTheme = dark) { Page() }
        }
        @Suppress("DEPRECATION") window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setCanceledOnTouchOutside(false)
        show()
        host?.swapScreenOnView(window?.decorView?.findViewById(android.R.id.content), true)
        load(false)
    }

    private fun load(now: Boolean) {
        live = now
        loading = true
        loadJob?.cancel()
        val context = context.applicationContext
        val address = pageUrl
        loadJob = taskScope.launch {
            var text: String? = null
            if (!now && address != null && URLUtil.isNetworkUrl(address)) {
                text = offMain(context, "DialogViewSrc.load") {
                    StreamUtil.download(context, address, address, LIMIT)?.let { TextRows.decode(it, StreamUtil::guessCharset) }
                }
            }
            if (text.isNullOrBlank()) {
                val quoted = pageNow()
                live = true
                text = offMain(context, "DialogViewSrc.unquote") {
                    if (quoted.isNullOrEmpty() || quoted == "null") null else FileNames.unescapeJavaText(TextFormat.stripQuotes(quoted))
                }
            }
            val source = text
            sheet = if (source.isNullOrBlank()) null else offMain(context, "DialogViewSrc.colour") { ShownText(source, source.trimStart().startsWith("<")) }
            loading = false
        }
    }

    /** The page's HTML as the web view has it now, as a JavaScript string. */
    private suspend fun pageNow(): String? = suspendCancellableCoroutine { waiting ->
        val view = page
        if (view == null) {
            waiting.resume(null)
        } else {
            view.evaluateJavascript(
                "(function(){var d=document.doctype;return (d?'<!DOCTYPE '+d.name+'>\\n':'')+document.documentElement.outerHTML;})();",
            ) { if (waiting.isActive) waiting.resume(it) }
        }
    }

    @Composable
    private fun Page() {
        val state = rememberLazyListState()
        val shown = sheet
        var percent by remember { mutableFloatStateOf(ReadSettings.sourceSize.value.toFloat()) }
        var wrap by remember { mutableStateOf(ReadSettings.textWrap.value) }
        var menu by remember { mutableStateOf(false) }
        // another source starts at its top
        LaunchedEffect(shown) { if (shown != null) state.scrollToItem(0) }
        FindInText(finder, shown, state) { shown?.rows?.getOrNull(state.firstVisibleItemIndex)?.start ?: 0 }
        androidx.compose.runtime.DisposableEffect(Unit) {
            onDispose { ReadSettings.edit(context) { set(ReadSettings.sourceSize, percent.toInt()) } }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().imePadding()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Box(Modifier.statusBarsPadding().displayCutoutPadding().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
                        if (finder.open) {
                            FindBar(finder)
                        } else {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { dismiss() }) { Icon(Sym.ArrowBack, stringResource(R.string.navigate_up)) }
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.page_source), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Text(
                                        pageUrl ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { finder.open = true }, enabled = shown != null) { Icon(Sym.Search, stringResource(R.string.find_word)) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                                    BubbleMenu(menu, { menu = false }) {
                                        val ready = shown != null
                                        BubbleMenuItem(stringResource(R.string.source_live), { menu = false; load(!live) }, R.drawable.outline_web_black_24, checked = live, enabled = !loading)
                                        BubbleMenuItem(stringResource(R.string.text_wrap), {
                                            menu = false
                                            wrap = !wrap
                                            ReadSettings.edit(context) { set(ReadSettings.textWrap, wrap) }
                                        }, R.drawable.outline_wrap_text_black_24, checked = wrap)
                                        BubbleMenuItem(stringResource(R.string.copy_text), { menu = false; copy() }, R.drawable.outline_content_copy_black_24, enabled = ready)
                                        BubbleMenuItem(stringResource(R.string.share), { menu = false; share() }, R.drawable.outline_share_black_24, enabled = ready)
                                        BubbleMenuItem(stringResource(R.string.save), { menu = false; save() }, R.drawable.outline_download_black_24, enabled = ready)
                                    }
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                    if (shown != null && !loading) {
                        TextPane(
                            shown, state, FontFamily.Monospace, BASE_SP * percent / 100f, wrap, numbers = true, finder = finder,
                            padding = PaddingValues(start = 4.dp, end = 12.dp, top = 8.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp),
                            onZoom = { percent = (percent * it).coerceIn(50f, 300f) }, onTap = {}, modifier = Modifier.fillMaxSize().displayCutoutPadding(),
                        )
                    } else if (loading) {
                        Spinner(Modifier.align(Alignment.Center))
                    } else {
                        Text(stringResource(R.string.empty), Modifier.align(Alignment.Center), style = MaterialTheme.typography.bodyLarge)
                    }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()))
                }
            }
        }
    }

    private fun copy() {
        val text = sheet?.text ?: return
        // the clipboard refuses very large texts; those can be shared or saved
        if (text.length > CLIP_LIMIT) MainUtil.showToast(context, R.string.text_too_long) else MainUtil.copyTextToast(context, R.string.copied_clipboard, "Page source", text)
    }

    private fun share() {
        val text = sheet?.text ?: return
        val activity = host ?: return
        val name = FileNames.safeTitleFileName(100, pageTitle, "Source") ?: "Source"
        taskScope.launch {
            val path = offMain(context, "DialogViewSrc.share") { FileNames.shareCopy(context, "$name.txt", text) }
            if (path != null) AppIntents.shareFile(0, activity, path, null, "text/plain")
        }
    }

    private fun save() {
        val activity = host ?: return
        if (saveDialog != null) return
        saveDialog = DialogSaveSource(activity, pageTitle, sheet?.text, null, object : DownPageListener {
            override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                taskScope.launch { saved(path) }
            }
        }).also {
            it.setOnDismissListener(DialogInterface.OnDismissListener { saveDialog = null })
        }
    }

    private suspend fun saved(path: String?) {
        saveDialog?.dismiss()
        if (path.isNullOrEmpty()) {
            snack.showSnackbar(context.getString(R.string.save_fail))
        } else if (snack.showSnackbar(context.getString(R.string.save_success), context.getString(R.string.open_with)) == SnackbarResult.ActionPerformed) {
            AppIntents.openWithApp(host, path, "text/plain", true, false)
        }
    }

    /** The dialog is up. */
    fun isOpen(): Boolean = isShowing

    /** Back first closes find: no preview then. */
    override fun backCloses(): Boolean = !finder.open

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (finder.open) finder.close() else dismiss()
    }

    override fun dismiss() {
        saveDialog?.dismiss()
        saveDialog = null
        host?.swapScreenOnView(null, false)
        host = null
        page = null
        super.dismiss()
    }

    companion object {
        private const val BASE_SP = 13f
        /** The longest source that is read. */
        private const val LIMIT = 12 * 1024 * 1024
        private const val CLIP_LIMIT = 250_000
    }
}
