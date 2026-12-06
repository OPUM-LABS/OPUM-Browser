package ch.opumlabs.opumbrowser.search

import ch.opumlabs.opumbrowser.main.InitialSearch.initialMatch
import ch.opumlabs.opumbrowser.web.SuggestEngines
import java.util.Locale

/**
 * The suggestions for what is typed in the address bar (2026-12-03, search panel rewrite): the old list filter's
 * rules, without the list. The sources are matched one by one, then joined in [SuggestSettings.order], nearest the
 * bar first: with the bar at the bottom ([SuggestSettings.reversed]) the whole list is upside down.
 *
 * Rows are copies, so the lists kept for the whole edit are never changed by a search.
 */
object SearchSuggestions {
    /** Source numbers as [ch.opumlabs.opumbrowser.pref.store.SuggestOrder] stores them. */
    const val RECENT = 2
    const val HISTORY = 4
    const val BOOKMARKS = 8
    const val FAVOURITES = 16

    /** Row kinds: a suggestion, a section label, the "find in page" row, the "search on this site" row (3 is the browser's own). */
    const val ROW = 0
    const val LABEL = 1
    const val FIND = 2
    const val SITE = 4

    /** At most this many matches from each list (history, bookmarks, favourites). */
    const val LIST_MAX = 10

    /** The lists searched while the address is edited; null for a source that is off or empty. */
    class Lists(
        val history: List<SearchItem>? = null,
        val bookmarks: List<SearchItem>? = null,
        val favourites: List<SearchItem>? = null,
    )

    /**
     * The rows for [query] (empty when nothing is typed). [recent] is the recent searches (null when they are not
     * suggested), [engine] the search engine's answer.
     */
    fun build(
        query: String,
        recent: List<SearchItem>?,
        lists: Lists,
        engine: List<SuggestEngines.Suggestion>,
        settings: SuggestSettings,
    ): List<SearchItem> {
        val typed = query.trim()
        if (typed.isEmpty()) return emptyList()
        val lower = typed.lowercase()
        val reversed = settings.reversed
        val groups = HashMap<Int, List<SearchItem>>()

        // recent searches whose title holds the text (or, in Korean, whose syllables start with the typed initials)
        if (!recent.isNullOrEmpty()) {
            val matches = ArrayList<SearchItem>()
            for (item in recent) {
                val title = item.title
                if (title.isNullOrEmpty()) continue
                val lowerTitle = title.lowercase(Locale.US)
                // one row per search: the old filter added a search twice when both ways matched
                val hit = if (lowerTitle.contains(lower)) lower
                else if (settings.korean) initialMatch(title, lowerTitle, lower)?.takeIf { it.isNotEmpty() }?.lowercase(Locale.US)
                else null
                if (hit != null) {
                    val row = item.copyRow().also { it.query = hit }
                    if (reversed) matches.add(0, row) else matches.add(row)
                }
            }
            if (matches.isNotEmpty()) groups[RECENT] = matches
        }

        // the search engine's suggestions
        if (engine.isNotEmpty()) {
            val rows = engine.map { suggestion ->
                SearchItem().also { row ->
                    row.title = suggestion.title
                    row.path = suggestion.url
                    if (settings.korean) {
                        val hit = initialMatch(suggestion.title, suggestion.title.lowercase(Locale.US), lower)
                        if (!hit.isNullOrEmpty()) row.query = hit.lowercase(Locale.US)
                    }
                }
            }
            groups[ENGINE] = if (reversed) rows.asReversed() else rows
        }

        listRows(lower, lists.history, settings, HISTORY)?.let { groups[HISTORY] = it }
        listRows(lower, lists.bookmarks, settings, BOOKMARKS)?.let { groups[BOOKMARKS] = it }
        listRows(lower, lists.favourites, settings, FAVOURITES)?.let { groups[FAVOURITES] = it }

        val rows = ArrayList<SearchItem>()
        for (source in settings.order) {
            val items = groups[source] ?: continue
            if (reversed) rows.addAll(0, items) else rows.addAll(items)
        }
        // "search on this site" with the text, next to "find in page"; its type is 1 when it can be kept as a search engine
        val site = settings.siteSearch
        if (site != null) {
            val row = SearchItem().also {
                it.itemKind = SITE
                it.title = site.label
                it.path = SiteSearch.searchUrl(site.template, typed)
                it.type = if (SiteSearch.engineTemplate(site.template) != null) 1 else 0
            }
            if (reversed) rows.add(row) else rows.add(0, row)
        }
        // "find in page" with the text, at the bar end (only on a site)
        if (settings.findInPage) {
            val find = SearchItem().also {
                it.itemKind = FIND
                it.title = lower
            }
            if (reversed) rows.add(find) else rows.add(0, find)
        }
        return rows
    }

    /** The engine's place in [SuggestSettings.order]. */
    private const val ENGINE = ch.opumlabs.opumbrowser.pref.store.SuggestOrder.ENGINE

    /**
     * The first [LIST_MAX] items of [items] whose title or address holds [lower], earliest match first, then by
     * title; the source's label ahead of them (after them when the list is upside down). Null when none match.
     */
    private fun listRows(lower: String, items: List<SearchItem>?, settings: SuggestSettings, source: Int): List<SearchItem>? {
        if (items.isNullOrEmpty()) return null
        val matches = ArrayList<SearchItem>()
        for (item in items) {
            val path = item.path
            val title = item.title
            if (path.isNullOrEmpty() || title.isNullOrEmpty()) continue
            val sortKey = title.lowercase(Locale.US)
            val inTitle = sortKey.indexOf(lower)
            val inPath = path.lowercase(Locale.US).indexOf(lower, item.urlStart.coerceIn(0, path.length))
            val at = when {
                inPath == -1 -> inTitle
                inTitle == -1 -> inPath
                else -> minOf(inTitle, inPath)
            }
            if (at == -1) continue
            matches.add(item.copyRow().also {
                it.sortKey = sortKey
                it.order = at
            })
            if (matches.size >= LIST_MAX) break
        }
        if (matches.isEmpty()) return null
        val sign = if (settings.reversed) -1 else 1
        matches.sortWith { a, b ->
            when {
                a.order != b.order -> (if (a.order < b.order) -1 else 1) * sign
                else -> compareKeys(a.sortKey, b.sortKey) * sign
            }
        }
        val label = SearchItem().also {
            it.itemKind = LABEL
            it.title = settings.label(source)
        }
        if (settings.reversed) matches.add(label) else matches.add(0, label)
        return matches
    }

    /** Titles in order, an empty one last. */
    private fun compareKeys(first: String?, second: String?): Int = when {
        first.isNullOrEmpty() && second.isNullOrEmpty() -> 0
        first.isNullOrEmpty() -> 1
        second.isNullOrEmpty() -> -1
        else -> first.compareTo(second)
    }
}

/** How the suggestions are built during one address edit. */
class SuggestSettings(
    /** The sources nearest the bar first ([ch.opumlabs.opumbrowser.pref.store.SuggestOrder.current]). */
    val order: List<Int>,
    /** The bar is at the bottom: the list is upside down. */
    val reversed: Boolean,
    /** Korean: a recent search or a suggestion also matches by its syllables' initials. */
    val korean: Boolean = false,
    /** A site is shown: the list offers "find in page". */
    val findInPage: Boolean = false,
    /** The search engine is asked for suggestions. */
    val engine: Boolean = false,
    /** The label above a list's rows ([SearchSuggestions.HISTORY], [SearchSuggestions.BOOKMARKS], [SearchSuggestions.FAVOURITES]). */
    val label: (Int) -> String = { "" },
    /** The open site's own search ([SiteSearch]), offered as a row; set when it is found during the edit. */
    var siteSearch: SiteSearch.Found? = null,
)

/** A copy of a row (the copy gets its own match data). */
internal fun SearchItem.copyRow(): SearchItem {
    val from = this
    return SearchItem().also {
        it.type = from.type
        it.itemKind = from.itemKind
        it.order = from.order
        it.id = from.id
        it.path = from.path
        it.title = from.title
        it.letterColor = from.letterColor
        it.sortKey = from.sortKey
        it.query = from.query
        it.urlStart = from.urlStart
    }
}
