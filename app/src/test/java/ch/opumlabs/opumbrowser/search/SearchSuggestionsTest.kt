package ch.opumlabs.opumbrowser.search

import ch.opumlabs.opumbrowser.pref.store.SuggestOrder
import ch.opumlabs.opumbrowser.web.SuggestEngines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun recentSearch(id: Long, title: String) = SearchItem().also {
    it.type = 37
    it.id = id
    it.title = title
}

internal fun site(type: Int, id: Long, title: String, path: String) = SearchItem().also {
    it.type = type
    it.id = id
    it.title = title
    it.path = path
    it.urlStart = path.indexOf("://").let { at -> if (at < 0) 0 else at + 3 }
}

class SearchSuggestionsTest {
    private val labels: (Int) -> String = { source ->
        when (source) {
            SearchSuggestions.HISTORY -> "History"
            SearchSuggestions.BOOKMARKS -> "Bookmarks"
            else -> "Favourites"
        }
    }

    private fun settings(reversed: Boolean = false, order: List<Int> = SuggestOrder.ALL, findInPage: Boolean = false, korean: Boolean = false) =
        SuggestSettings(order, reversed, korean = korean, findInPage = findInPage, engine = true, label = labels)

    /** The rows as short text: "r:title" a suggestion, "#title" a label, "find" the find row. */
    private fun List<SearchItem>.text() = map {
        when (it.itemKind) {
            SearchSuggestions.LABEL -> "#${it.title}"
            SearchSuggestions.FIND -> "find"
            SearchSuggestions.SITE -> "site"
            else -> "r:${it.title}"
        }
    }

    private val history = listOf(
        site(18, 1, "Weather Zurich", "https://weather.example/zurich"),
        site(18, 2, "News", "https://news.example/"),
        site(18, 3, "All about weather", "https://example.org/w"),
    )

    @Test
    fun nothingTypedGivesNoRows() {
        val rows = SearchSuggestions.build("  ", listOf(recentSearch(1, "weather")), SearchSuggestions.Lists(history), emptyList(), settings())
        assertTrue(rows.isEmpty())
    }

    @Test
    fun sourcesFollowTheOrderTopDown() {
        val rows = SearchSuggestions.build(
            "weather",
            listOf(recentSearch(9, "weather today")),
            SearchSuggestions.Lists(history = history),
            listOf(SuggestEngines.Suggestion("weather paris", null)),
            settings(order = listOf(4, 2, 1, 8, 16)),
        )
        // history first (earliest match first: "Weather Zurich" at 0, then "All about weather" at 10), then recent, then the engine
        assertEquals(listOf("#History", "r:Weather Zurich", "r:All about weather", "r:weather today", "r:weather paris"), rows.text())
    }

    @Test
    fun upsideDownWithTheBarAtTheBottom() {
        val rows = SearchSuggestions.build(
            "weather",
            listOf(recentSearch(9, "weather today"), recentSearch(8, "weather tomorrow")),
            SearchSuggestions.Lists(history = history),
            listOf(SuggestEngines.Suggestion("weather paris", null), SuggestEngines.Suggestion("weather geneva", null)),
            settings(reversed = true, order = listOf(2, 1, 4, 8, 16), findInPage = true),
        )
        // the first source nearest the bar, i.e. at the bottom; each source's own rows upside down too; find at the very bottom
        assertEquals(
            listOf(
                "r:All about weather", "r:Weather Zurich", "#History",
                "r:weather geneva", "r:weather paris",
                "r:weather tomorrow", "r:weather today",
                "find",
            ),
            rows.text(),
        )
    }

    @Test
    fun findInPageAtTheBarEnd() {
        val rows = SearchSuggestions.build("zzz", null, SearchSuggestions.Lists(), emptyList(), settings(findInPage = true))
        assertEquals(listOf("find"), rows.text())
        assertEquals("zzz", rows[0].title)
    }

    @Test
    fun siteSearchSitsNextToFindInPageWithTheTypedWords() {
        val found = SiteSearch.Found("https://ex.com/s?q=%s", "ex.com")
        val top = settings(findInPage = true).also { it.siteSearch = found }
        val rows = SearchSuggestions.build("Grüne Äpfel", null, SearchSuggestions.Lists(), emptyList(), top)
        assertEquals(listOf("find", "site"), rows.text())
        assertEquals("ex.com", rows[1].title)
        assertEquals("https://ex.com/s?q=Gr%C3%BCne+%C3%84pfel", rows[1].path)
        assertEquals(1, rows[1].type)
        val bottom = settings(reversed = true, findInPage = true).also { it.siteSearch = SiteSearch.Found("https://ex.com/s?q=%s&x=%20", "ex.com") }
        val reversedRows = SearchSuggestions.build("a", null, SearchSuggestions.Lists(), emptyList(), bottom)
        assertEquals(listOf("site", "find"), reversedRows.text())
        // a search the engines can't store has no "+"
        assertEquals(0, reversedRows[0].type)
    }

    @Test
    fun aListGivesAtMostTenAndSortsByTitleOnEqualMatch() {
        val many = (1..15).map { site(18, it.toLong(), "item %02d".format(16 - it), "https://x.example/$it") }
        val rows = SearchSuggestions.build("item", null, SearchSuggestions.Lists(history = many), emptyList(), settings())
        assertEquals(11, rows.size)
        // the first ten found (titles item 15 .. item 06), then sorted by title
        assertEquals("r:item 06", rows.text()[1])
        assertEquals("r:item 15", rows.text()[10])
    }

    @Test
    fun addressMatchesAfterTheScheme() {
        val items = listOf(site(18, 1, "Start", "https://http.example/"), site(18, 2, "Other", "https://other.example/"))
        val rows = SearchSuggestions.build("http", null, SearchSuggestions.Lists(history = items), emptyList(), settings())
        // "https://" itself does not count: only the first site, whose host holds the text
        assertEquals(listOf("#History", "r:Start"), rows.text())
        assertEquals(8, rows[1].order)
    }

    @Test
    fun recentSearchMatchesOnceAndCarriesTheText() {
        val rows = SearchSuggestions.build("Wea", listOf(recentSearch(1, "Weather"), recentSearch(2, "news")), SearchSuggestions.Lists(), emptyList(), settings(korean = true))
        assertEquals(listOf("r:Weather"), rows.text())
        assertEquals("wea", rows[0].query)
    }

    @Test
    fun koreanInitialsMatchRecentSearches() {
        val rows = SearchSuggestions.build("ㄴㅆ", listOf(recentSearch(1, "날씨"), recentSearch(2, "뉴스")), SearchSuggestions.Lists(), emptyList(), settings(korean = true))
        assertEquals(listOf("r:날씨"), rows.text())
        val none = SearchSuggestions.build("ㄴㅆ", listOf(recentSearch(1, "날씨")), SearchSuggestions.Lists(), emptyList(), settings(korean = false))
        assertTrue(none.isEmpty())
    }

    @Test
    fun rowsAreCopiesTheListsStayAsTheyWere() {
        val item = site(18, 1, "Weather", "https://weather.example/")
        val rows = SearchSuggestions.build("ther", null, SearchSuggestions.Lists(history = listOf(item)), emptyList(), settings())
        assertTrue(rows[1] !== item)
        assertEquals(3, rows[1].order)
        assertEquals(0, item.order)
        assertEquals(null, item.sortKey)
    }
}
