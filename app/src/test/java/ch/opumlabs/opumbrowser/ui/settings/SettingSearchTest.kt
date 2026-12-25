package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The settings search: what matches, in which order, and that its hand-written parts fit the pages (2026-12-25). */
class SettingSearchTest {
    private val index = listOf(
        SettingItem(1, 1, "Bookmark sync", "With other browsers", listOf("WebDAV", "Nextcloud Bookmarks")),
        SettingItem(2, 1, "Long press on a bar button", "Tap a button in the preview", listOf("Hold")),
        SettingItem(3, 1, "Button size", null),
        SettingItem(4, 1, "Bar", "Holds the buttons"),
    )

    private fun found(query: String) = SettingSearchIndex.search(index, query).map { it.item.itemId }

    @Test
    fun wordsMatchInAnyOrder() {
        assertEquals(listOf(2), found("tap & hold"))
        assertEquals(listOf(2), found("button bar press"))
        assertEquals(listOf(3), found("SIZE"))
        assertEquals(emptyList<Int>(), found("bookmark size"))
        assertEquals(emptyList<Int>(), found("  "))
        assertEquals(emptyList<Int>(), found("&"))
    }

    @Test
    fun beginningsOfWordsComeFirst() {
        assertEquals(listOf(2, 3, 4), found("button"))
        assertEquals(listOf(2, 4), found("hold"))
        assertEquals(listOf(3, 1), found("iz") + found("cloud"))
        val locks = listOf(SettingItem(5, 1, "Typing in the address bar", null), SettingItem(6, 1, "App lock", null, listOf("PIN")))
        assertEquals(listOf(6, 5), SettingSearchIndex.search(locks, "pin").map { it.item.itemId })
    }

    @Test
    fun theWordThatFoundItIsNamed() {
        assertEquals(listOf("WebDAV"), SettingSearchIndex.search(index, "webdav").single().by)
        assertTrue(SettingSearchIndex.search(index, "bookmark").single().by.isEmpty())
    }

    @Test
    fun hiddenWordsBelongToRowsOfTheIndex() {
        val rows = HashSet<Pair<Int, Int>>()
        for (list in listOf(SettingSearchGenerated.rows, SettingSearchIndex.manual)) {
            for (i in list.indices step 3) rows.add(list[i] to list[i + 1])
        }
        for (row in SettingSearchIndex.words.keys) assertTrue("no row $row", row in rows)
        assertTrue((SettingsPage.LAYOUT to R.string.bar_hold) in rows)
        assertTrue((SettingsPage.SITES to R.string.camera) in rows)
    }
}
