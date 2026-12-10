package ch.opumlabs.opumbrowser.search

import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlExtract.hasKnownScheme
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.start.SearchShortcuts
import ch.opumlabs.opumbrowser.ui.theme.appColorScheme
import ch.opumlabs.opumbrowser.start.ShortcutFavourites
import ch.opumlabs.opumbrowser.start.ShortcutRecent
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.ui.browser.CopiedTextRow
import ch.opumlabs.opumbrowser.ui.browser.SuggestionRow
import ch.opumlabs.opumbrowser.ui.browser.SuggestionRowData
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.web.SuggestEngines
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The search panel over the page while the address is edited (2026-12-03, search panel rewrite; replaces QuickSearch
 * and the suggestion list): with nothing typed the shortcuts ([SearchPanelModel.type]) and the copied text, with text
 * typed the suggestions. It draws [model] as it is; [actions] does what the taps ask. The free room for the bars and
 * the keyboard is [SearchPanelModel.topPad] / [SearchPanelModel.bottomPad]; a tap on the free part ends the edit.
 */
/** Line breaks and tabs, left out of the one-line preview (built once). */
private val LINE_BREAKS = "[\\f\\n\\r\\t\\x0B]".toRegex()

@android.annotation.SuppressLint("ViewConstructor") // made in code only, never from a layout file
class SearchPanel(
    context: Context,
    val model: SearchPanelModel,
    private val actions: Actions,
) : ComposeOverlay(context) {
    /** What the panel's taps do (the browser). */
    interface Actions : SearchShortcuts.Listener {
        /** A suggestion tapped: its site, its search, or "find in page". */
        fun openSuggestion(item: SearchItem)

        /** Puts [text] into the address field (the fill arrows). */
        fun fillText(text: String)

        /** Opens or searches the copied [text]. */
        fun openText(text: String)

        /** A long press on a suggestion: its address (or text) is copied. */
        fun copySuggestion(item: SearchItem)

        /** A tap outside the panel's content: the edit ends. */
        fun endEdit()

        /** The "+" of the "search on this site" row: the site's search is kept as a search engine. */
        fun addSiteEngine()

        /** The site icon of a suggestion, or null (blocking: called off the main thread). */
        fun icon(item: SearchItem): Bitmap?
    }

    /** Where the type menu opens: a plain view kept over the ▼ button (the app's menus anchor to views). */
    private val menuAnchor = View(context)
    private var menu: MyPopupMenu? = null

    init {
        addView(menuAnchor, LayoutParams(ch.opumlabs.opumbrowser.main.MainApp.dp48, ch.opumlabs.opumbrowser.main.MainApp.dp48))
        setPage({ model.look; ColorUtil.isDarkPage(model.dark) }) {
            // the colours come from settings that are not Compose state: a new look draws the panel anew
            androidx.compose.runtime.key(model.look) { Panel() }
        }
    }

    @Composable
    private fun Panel() {
        val density = LocalDensity.current
        // the strong dim only behind a dark page: a light start page gets the light one (2026-12-03)
        val dim = if (ColorUtil.isDarkPage(model.dark)) Color(0x81000000) else Color(0x21000000)
        val reversed = model.reversed
        Box(
            Modifier.fillMaxSize().background(dim)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { actions.endEdit() },
        ) {
            Column(
                Modifier.fillMaxSize().padding(
                    top = with(density) { model.topPad.toDp() },
                    bottom = with(density) { model.bottomPad.toDp() } + if (reversed) 0.dp else 16.dp,
                ),
                verticalArrangement = if (reversed) Arrangement.Bottom else Arrangement.Top,
            ) {
                if (model.showsSuggestions) Suggestions(reversed) else Shortcuts(reversed)
            }
        }
    }

    /** The favourites or recent searches, the copied text and the ▼ type button, from the bar outwards. */
    @Composable
    private fun Shortcuts(reversed: Boolean) {
        val darkPage = ColorUtil.isDarkPage(model.dark)
        val darkBars = ColorUtil.isDarkBars(model.dark)
        val type = model.type
        val grid = type == SearchPanelModel.TYPE_FAVOURITES && model.favourites.isNotEmpty()
        val recent = type == SearchPanelModel.TYPE_RECENT && model.recent.isNotEmpty()
        val clip = model.hasClip
        if (!grid && !recent && !clip) {
            TypeButton(darkPage)
            return
        }
        // the theme's colours (Own, System, Neutral), not fixed greys and black (owner, 2026-12-05): the copied text sits on
        // the holder, the favourites on a lighter card inside it
        val scheme = appColorScheme(darkPage)
        val holder = scheme.surfaceContainer
        val side = if (type == SearchPanelModel.TYPE_RECENT || !darkBars) 0.dp else 4.dp
        val scroll = rememberScrollState()
        // the newest content sits next to the bar: a bottom panel starts scrolled to its end
        if (reversed) LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        Column(Modifier.fillMaxWidth().padding(horizontal = side).verticalScroll(scroll)) {
            if (reversed) TypeButton(darkPage)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(holder)) {
                if (clip && !reversed) ClipRowPart(reversed)
                if (grid) {
                    Box(
                        Modifier.fillMaxWidth()
                            .padding(top = if (clip && !reversed) 8.dp else 0.dp, bottom = if (clip && reversed) 8.dp else 0.dp)
                            .clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainerHigh)
                            .padding(horizontal = if (darkBars) 4.dp else 8.dp),
                    ) {
                        ShortcutFavourites(model.favourites, model.plus, model.columns, darkPage, actions)
                    }
                }
                if (recent) ShortcutRecent(model.recent, reversed, darkPage, actions)
                if (clip && reversed) ClipRowPart(reversed)
            }
            if (!reversed) TypeButton(darkPage)
        }
    }

    /** The ▼ button at the end of the panel: the type menu. */
    @Composable
    private fun TypeButton(darkPage: Boolean) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            IconButton(
                onClick = { showTypeMenu(darkPage) },
                modifier = Modifier.size(48.dp).onGloballyPositioned {
                    // keep the menu's anchor view over the button
                    val at = it.positionInWindow()
                    val own = IntArray(2).also { xy -> getLocationInWindow(xy) }
                    menuAnchor.translationX = at.x - own[0]
                    menuAnchor.translationY = at.y - own[1]
                },
            ) {
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(appColorScheme(darkPage).surfaceContainer), contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(if (darkPage) R.drawable.outline_arrow_drop_down_dark_24 else R.drawable.outline_arrow_drop_down_black_24),
                        stringResource(R.string.quick_access),
                        tint = Color.Unspecified,
                    )
                }
            }
        }
    }

    private fun showTypeMenu(darkPage: Boolean) {
        if (menu != null) return
        val type = model.type
        val items = arrayListOf(
            PopMenuItem(0, R.string.quick_access, type == SearchPanelModel.TYPE_FAVOURITES),
            PopMenuItem(1, R.string.recent_search, type == SearchPanelModel.TYPE_RECENT),
            PopMenuItem(2, R.string.not_used, type == SearchPanelModel.TYPE_NONE),
        )
        val activity = context as? ch.opumlabs.opumbrowser.main.MainActivity
        val shown = MyPopupMenu(activity, this, menuAnchor, items, darkPage, object : MyPopupMenu.MyPopupListener {
            override fun onClose() {
                menu = null
            }

            override fun onItem(view: View?, id: Int): Boolean {
                model.chooseType(
                    when (id) {
                        0 -> SearchPanelModel.TYPE_FAVOURITES
                        1 -> SearchPanelModel.TYPE_RECENT
                        else -> SearchPanelModel.TYPE_NONE
                    },
                )
                return true
            }
        })
        menu = shown
        activity?.popupMenu = shown
    }

    /** Closes the type menu (the edit ended). */
    fun dismissMenu() {
        menu?.dismissNow()
        menu = null
    }

    /** The "Copied text" row: the text is read from the clipboard only when it is asked for. */
    @Composable
    private fun ClipRowPart(reversed: Boolean) {
        val scope = rememberCoroutineScope()
        var preview by remember { mutableStateOf(false) }
        var previewText by remember { mutableStateOf<String?>(null) }
        val label = stringResource(R.string.copied_text)
        suspend fun text(): String? = model.clipText ?: withContext(Dispatchers.IO) { FileNames.clipboardText(context) }
        CopiedTextRow(
            text = if (preview) previewText.orEmpty() else label,
            preview = preview,
            reversed = reversed,
            onOpen = {
                scope.launch {
                    val clip = text()
                    if (clip.isNullOrEmpty()) showToast(context, R.string.empty) else actions.openText(clip)
                }
            },
            onTogglePreview = {
                preview = !preview
                if (preview) scope.launch { previewText = previewOf(text()) }
            },
            onFill = {
                scope.launch {
                    val clip = text()
                    if (clip.isNullOrEmpty()) showToast(context, R.string.empty)
                    else actions.fillText(if (!hasKnownScheme(clip)) "$clip " else clip)
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        )
    }

    /** The suggestions, nearest the bar first; the outer corner rounded. */
    @Composable
    private fun Suggestions(reversed: Boolean) {
        val rows = model.rows
        val query = model.query
        val dark = ColorUtil.isDarkPage(model.dark)
        val side = if (ColorUtil.isDarkBars(model.dark)) 4.dp else 0.dp
        val engine = ZtwoSettings.searchType.value.let { if (SuggestEngines.hasService(it)) it else -1 }
        // a bottom list is laid out from the bottom: its first row (the farthest from the bar) is the last laid out
        val shown = if (reversed) rows.asReversed() else rows
        val state = rememberLazyListState()
        LaunchedEffect(rows) { state.scrollToItem(0) }
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = side),
            state = state,
            reverseLayout = reversed,
        ) {
            itemsIndexed(shown, key = { index, item -> "${item.itemKind}:${item.type}:${item.id}:${item.title}:$index" }) { index, item ->
                val outer = index == shown.lastIndex
                val icon by produceState<Bitmap?>(null, item.path) {
                    value = if ((item.itemKind == SearchSuggestions.ROW || item.itemKind == SearchSuggestions.SITE) && !item.path.isNullOrEmpty() && item.type != 37) {
                        withContext(Dispatchers.IO) { actions.icon(item) }
                    } else null
                }
                SuggestionRow(
                    SuggestionRowData(
                        rowKind = item.itemKind, type = item.type, title = item.title, url = item.path, query = item.query ?: query,
                        urlStart = item.urlStart, icon = icon, letterColor = if (item.type == 32) item.letterColor else 0,
                        dark = dark, reversed = reversed, corner = if (!outer) 0 else if (reversed) 1 else 2, engine = engine,
                    ),
                    onClick = { actions.openSuggestion(item) },
                    onLongClick = { actions.copySuggestion(item) },
                    onDelete = { model.deleteRecent(item) },
                    onFill = {
                        if (item.itemKind == SearchSuggestions.SITE) {
                            actions.addSiteEngine()
                            return@SuggestionRow
                        }
                        val path = item.path
                        if (!path.isNullOrEmpty()) actions.fillText(path)
                        else if (!item.title.isNullOrEmpty()) actions.fillText("${item.title} ")
                    },
                )
            }
        }
    }

    /** At most 100 characters on one line, with breaks and spaces that keep it from wrapping oddly (the old preview). */
    private fun previewOf(text: String?): String? {
        if (text.isNullOrEmpty()) return text
        return text.take(100).replace(" ", " ").replace("-", "‑").replace("/", "⁄")
            .replace(LINE_BREAKS, "")
    }
}
