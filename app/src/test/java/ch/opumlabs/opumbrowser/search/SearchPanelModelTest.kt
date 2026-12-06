package ch.opumlabs.opumbrowser.search

import ch.opumlabs.opumbrowser.pref.store.SuggestOrder
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.web.SuggestEngines
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchPanelModelTest {

    private class FakeSource : SearchSource {
        var favs = listOf(Favourite("https://a.example/", "A", "A", 0, false, false))
        val recentList = mutableListOf(recentSearch(1, "weather"), recentSearch(2, "news"))
        var suggestRecent = true
        val deleted = ArrayList<Long>()
        val types = ArrayList<Int>()
        var stops = 0
        /** Engine answers per text; a text missing here answers nothing. */
        val answers = HashMap<String, List<String>>()
        /** When set, the engine waits for it (a slow request). */
        var gate: CompletableDeferred<Unit>? = null

        override fun favourites() = favs
        override fun recent() = recentList.toList()
        override fun recentForSuggestions() = if (suggestRecent) recentList.toList() else null
        override fun deleteRecent(item: SearchItem) {
            deleted.add(item.id)
            recentList.removeAll { it.id == item.id }
        }
        override fun engine(query: String): List<SuggestEngines.Suggestion> {
            gate?.let { runBlocking { it.await() } }
            return answers[query].orEmpty().map { SuggestEngines.Suggestion(it, null) }
        }
        override fun stopEngine() {
            stops++
        }
        override fun saveType(type: Int) {
            types.add(type)
        }
    }

    private fun settings(findInPage: Boolean = false) =
        SuggestSettings(SuggestOrder.ALL, reversed = false, findInPage = findInPage, engine = true)

    private fun TestScope.model(source: FakeSource): SearchPanelModel {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return SearchPanelModel(source, this, dispatcher)
    }

    @Test
    fun beginLoadsTheShortcutsOfTheType() = runTest {
        val source = FakeSource()
        val model = model(source)
        model.begin(SearchPanelModel.TYPE_FAVOURITES, settings())
        advanceUntilIdle()
        assertEquals(1, model.favourites.size)
        assertTrue(model.recent.isEmpty())

        model.chooseType(SearchPanelModel.TYPE_RECENT)
        advanceUntilIdle()
        assertEquals(listOf("weather", "news"), model.recent.map { it.title })
        assertEquals(listOf(SearchPanelModel.TYPE_RECENT), source.types)

        // the same type again: nothing stored
        model.chooseType(SearchPanelModel.TYPE_RECENT)
        advanceUntilIdle()
        assertEquals(1, source.types.size)
    }

    @Test
    fun typingShowsSuggestionsAndEmptyTextTheShortcuts() = runTest {
        val source = FakeSource()
        source.answers["Wea"] = listOf("weather paris")
        val model = model(source)
        model.begin(SearchPanelModel.TYPE_FAVOURITES, settings())
        model.search(" Wea ")
        advanceUntilIdle()
        assertEquals(listOf("weather", "weather paris"), model.rows.map { it.title })
        assertEquals("wea", model.query)
        assertTrue(model.showsSuggestions)

        model.search("")
        advanceUntilIdle()
        assertTrue(model.rows.isEmpty())
        assertFalse(model.showsSuggestions)
        assertEquals("", model.query)
    }

    @Test
    fun onlyTheFindRowIsNotASuggestion() = runTest {
        val model = model(FakeSource())
        model.begin(SearchPanelModel.TYPE_FAVOURITES, settings(findInPage = true))
        model.search("zzz")
        advanceUntilIdle()
        assertEquals(1, model.rows.size)
        assertFalse(model.showsSuggestions)
    }

    @Test
    fun aSiteSearchFoundLaterIsOfferedForTheTextTypedAlready() = runTest {
        val model = model(FakeSource())
        model.begin(SearchPanelModel.TYPE_FAVOURITES, settings(findInPage = true))
        model.search("ZZZ")
        advanceUntilIdle()
        assertFalse(model.showsSuggestions)
        model.setSiteSearch(SiteSearch.Found("https://ex.com/s?q=%s", "ex.com"))
        advanceUntilIdle()
        assertTrue(model.showsSuggestions)
        assertEquals("https://ex.com/s?q=ZZZ", model.rows.first { it.itemKind == SearchSuggestions.SITE }.path)
    }

    @Test
    fun newerTextDropsTheOlderSearch() = runTest {
        val source = FakeSource()
        source.answers["w"] = listOf("w old")
        source.answers["we"] = listOf("we new")
        val io = StandardTestDispatcher(testScheduler)
        val model = SearchPanelModel(source, this, io)
        model.begin(SearchPanelModel.TYPE_NONE, settings())
        model.search("w")
        model.search("we")
        advanceUntilIdle()
        assertEquals(listOf("weather", "we new"), model.rows.map { it.title })
        assertEquals("we", model.query)
    }

    @Test
    fun theListsArriveLaterAndTheTextIsSearchedAgain() = runTest {
        val source = FakeSource()
        source.suggestRecent = false
        val model = model(source)
        model.begin(SearchPanelModel.TYPE_FAVOURITES, settings())
        model.search("zur")
        advanceUntilIdle()
        assertTrue(model.rows.isEmpty())

        model.setLists(SearchSuggestions.Lists(history = listOf(site(18, 5, "Zurich", "https://zurich.example/"))))
        advanceUntilIdle()
        assertEquals(listOf(null, "Zurich"), model.rows.map { if (it.itemKind == SearchSuggestions.LABEL) null else it.title })
    }

    @Test
    fun deletingARecentSearchTakesItOutEverywhere() = runTest {
        val source = FakeSource()
        val model = model(source)
        model.begin(SearchPanelModel.TYPE_RECENT, settings())
        model.search("e")
        advanceUntilIdle()
        assertEquals(listOf("weather", "news"), model.recent.map { it.title })
        val news = model.rows.first { it.title == "news" }

        model.deleteRecent(news)
        advanceUntilIdle()
        assertEquals(listOf("weather"), model.rows.map { it.title })
        assertEquals(listOf("weather"), model.recent.map { it.title })
        assertEquals(listOf(2L), source.deleted)
    }

    @Test
    fun endStopsTheEngineAndClears() = runTest {
        val source = FakeSource()
        source.answers["we"] = listOf("we new")
        val model = model(source)
        model.begin(SearchPanelModel.TYPE_NONE, settings())
        model.search("we")
        advanceUntilIdle()
        val before = source.stops
        model.end()
        advanceUntilIdle()
        assertTrue(model.rows.isEmpty())
        assertTrue(source.stops > before)
    }
}
