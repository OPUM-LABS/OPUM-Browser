package ch.opumlabs.opumbrowser.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.web.SuggestEngines
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Where the search panel reads and writes (the browser's stores; a test gives its own). Called on the IO dispatcher. */
interface SearchSource {
    /** The favourites in their order. */
    fun favourites(): List<Favourite>

    /** The recent searches, newest first. */
    fun recent(): List<SearchItem>

    /** The recent searches to suggest from, or null when they are not suggested. */
    fun recentForSuggestions(): List<SearchItem>?

    /** Deletes a recent search (by its id). */
    fun deleteRecent(item: SearchItem)

    /** The search engine's suggestions for [query] (blocking, empty when there are none or the request failed). */
    fun engine(query: String): List<SuggestEngines.Suggestion>

    /** Drops the engine request under way, if any (a newer text came). */
    fun stopEngine()

    /** Stores the panel type ([SearchPanelModel.type]). */
    fun saveType(type: Int)
}

/**
 * What the search panel shows (2026-12-03, search panel rewrite): one place instead of the old panel's busy flags.
 * With nothing typed it shows its shortcuts ([type]: favourites, recent searches or nothing) and the copied text; with
 * text typed, the [rows] of suggestions. Main thread; the source is read on [io].
 */
class SearchPanelModel(
    private val source: SearchSource,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) {
    /** What the panel shows when nothing is typed. */
    var type by mutableIntStateOf(TYPE_FAVOURITES)
        private set

    /** The favourites (type [TYPE_FAVOURITES]). */
    var favourites by mutableStateOf<List<Favourite>>(emptyList())
        private set

    /** The recent searches (type [TYPE_RECENT]). */
    var recent by mutableStateOf<List<SearchItem>>(emptyList())
        private set

    /** The clipboard holds text: the panel offers it ("Copied text"). */
    var hasClip by mutableStateOf(false)

    /** The copied text when it is known (copied from the panel), else null: it is read when asked for. */
    var clipText by mutableStateOf<String?>(null)

    /** The suggestions for [query], nearest the bar first as [SuggestSettings.reversed] says. */
    var rows by mutableStateOf<List<SearchItem>>(emptyList())
        private set

    /** The text the [rows] are for (trimmed, lower case; matches in them are highlighted). */
    var query by mutableStateOf("")
        private set

    /** The suggestions show instead of the shortcuts: at least one real suggestion was found. */
    val showsSuggestions: Boolean get() = rows.any { it.itemKind == SearchSuggestions.ROW || it.itemKind == SearchSuggestions.SITE }

    /** The start page is behind (the old panel's dark flag; the colours follow `ColorUtil.isDarkPage` / `isDarkBars`). */
    var dark by mutableStateOf(false)

    /** Bumped when the theme changed (the colours are read from settings that are not Compose state). */
    var look by mutableIntStateOf(0)

    /** The bar is at the bottom: the panel grows up from it and its lists are upside down. */
    var reversed by mutableStateOf(true)

    /** The favourites end with the "add" tile. */
    var plus by mutableStateOf(false)

    /** Favourites per row. */
    var columns by mutableIntStateOf(5)

    /** The room kept free at the top and the bottom (the bars and the keyboard), in pixels. */
    var topPad by mutableIntStateOf(0)
    var bottomPad by mutableIntStateOf(0)

    private var settings = SuggestSettings(emptyList(), reversed = true)
    private var lists = SearchSuggestions.Lists()
    /** The text last searched, as typed (trimmed): [query] is in lower case. */
    private var typed = ""
    private var searchJob: Job? = null
    /** Searches run one after another: an older one can't drop the engine request of a newer one. */
    private val searchLock = Mutex()
    private var shortcutsJob: Job? = null

    /** An address edit starts: the stored [type], how to suggest and the lists to search; the shortcuts load. */
    fun begin(type: Int, settings: SuggestSettings, lists: SearchSuggestions.Lists = SearchSuggestions.Lists()) {
        this.type = type
        this.settings = settings
        this.lists = lists
        reversed = settings.reversed
        clearRows()
        loadShortcuts()
    }

    /** The lists to search arrived (they are read in the background after the edit starts); the text is searched again. */
    fun setLists(lists: SearchSuggestions.Lists) {
        this.lists = lists
        if (typed.isNotEmpty()) search(typed)
    }

    /** The open site's own search was found ([SiteSearch.detect]): offered from now on, also for the text typed already. */
    fun setSiteSearch(found: SiteSearch.Found?) {
        if (settings.siteSearch === found) return
        settings.siteSearch = found
        if (typed.isNotEmpty()) search(typed)
    }

    /** The user chose another panel type. */
    fun chooseType(type: Int) {
        if (type == this.type) return
        this.type = type
        scope.launch(io) { source.saveType(type) }
        loadShortcuts()
    }

    /** Reads the shortcuts of the current [type] again (after a change elsewhere). */
    fun loadShortcuts() {
        shortcutsJob?.cancel()
        val type = this.type
        shortcutsJob = scope.launch {
            when (type) {
                TYPE_FAVOURITES -> favourites = withContext(io) { source.favourites() }
                TYPE_RECENT -> recent = withContext(io) { source.recent() }
            }
        }
    }

    /** The typed text changed: the suggestions for it replace the ones for older text (whose search is dropped). */
    fun search(text: String) {
        searchJob?.cancel()
        val typed = text.trim()
        this.typed = typed
        if (typed.isEmpty()) {
            clearRows()
            return
        }
        val settings = this.settings
        val lists = this.lists
        // the older search's request ends at once instead of running to its timeout
        scope.launch(io) { source.stopEngine() }
        searchJob = scope.launch {
            val found = withContext(io) {
                searchLock.withLock {
                    val engine = if (settings.engine) source.engine(typed) else emptyList()
                    SearchSuggestions.build(typed, source.recentForSuggestions(), lists, engine, settings)
                }
            }
            rows = found
            query = typed.lowercase()
        }
    }

    /** Deletes a recent search, from the suggestions and the shortcuts at once. */
    fun deleteRecent(item: SearchItem) {
        val id = item.id
        rows = rows.filterNot { it.itemKind == SearchSuggestions.ROW && it.type == item.type && it.id == id }
        recent = recent.filterNot { it.id == id }
        scope.launch(io) { source.deleteRecent(item) }
    }

    /** The address edit ends: nothing keeps running. */
    fun end() {
        shortcutsJob?.cancel()
        clearRows()
    }

    private fun clearRows() {
        searchJob?.cancel()
        searchJob = null
        // closing a connection may wait on the network: not on the main thread
        scope.launch(io) { source.stopEngine() }
        rows = emptyList()
        query = ""
        typed = ""
    }

    companion object {
        /** [type] values as `ZtriSettings.qckSchType` stores them. */
        const val TYPE_NONE = 0
        const val TYPE_FAVOURITES = 1
        const val TYPE_RECENT = 2
    }
}
