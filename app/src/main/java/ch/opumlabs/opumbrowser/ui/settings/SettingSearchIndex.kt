package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import ch.opumlabs.opumbrowser.R

/**
 * The settings search index (rebuilt 2026-11-20). The rows come from [SettingSearchGenerated], which the build writes
 * from the settings pages themselves (`app/settings-index.gradle`), so a new or moved setting is searchable without
 * touching this file. The hand-written list that was here fell behind (bar transparency, the News page, Favourites,
 * the video player and more could not be found).
 *
 * Only add to [manual] what the build cannot see as a row: controls that are not `SettingRow`-style rows (the sliders
 * in the Layout editor) or rows whose title is computed. Each result shows the page it is on as its second line;
 * opening it scrolls that page to the row with the same title.
 */
object SettingSearchIndex {
    /** Page id, title, summary (0 = the page's name), three ints per entry. */
    private val manual = intArrayOf(
        // the Layout editor's bar panel (tap a bar chip): height of the top / bottom bar
        SettingsPage.LAYOUT, R.string.size_height, 0,
        SettingsPage.LAYOUT, R.string.layout_single, 0,
        SettingsPage.LAYOUT, R.string.layout_side, R.string.layout_side_sum,
        // the SSH key row editor (2026-12-06): not rows, but things to find
        SettingsPage.SSH_KEYS, R.string.ssh_keyrow, R.string.ssh_keyrow_sum,
        SettingsPage.SSH_KEYS, R.string.ssh_keyrow_shown, 0,
        SettingsPage.SSH_KEYS, R.string.ssh_keys_own, 0,
        // the video player's and the image viewer's settings pages are only titled "Settings"
        SettingsPage.VIDEO, R.string.video, 0,
        SettingsPage.IMAGE, R.string.image, 0,
        // "Lock with" (LockChoice.kt) on the pages of the three locks that can use the app lock, and the app lock row
        // under the workspaces (2026-11-27)
        SettingsPage.PASSWORD, R.string.lock_with, 0,
        SettingsPage.BLOCKED, R.string.lock_with, 0,
        SettingsPage.VIDEO, R.string.lock_with, 0,
        SettingsPage.WORKSPACES, R.string.app_lock, 0,
        // the Gestures page (2026-11-27): the zones' options are in a sheet, the gesture rows have computed titles
        SettingsPage.GESTURE, R.string.zone_top, 0,
        SettingsPage.GESTURE, R.string.zone_bottom, 0,
        SettingsPage.GESTURE, R.string.zone_left, 0,
        SettingsPage.GESTURE, R.string.zone_right, 0,
        SettingsPage.GESTURE, R.string.swipe, 0,
        SettingsPage.GESTURE, R.string.swipe_sense, 0,
        SettingsPage.GESTURE, R.string.tab_gesture, 0,
        // the page itself; its cards come from their list
        SettingsPage.DISCOVER, R.string.discover, R.string.discover_sum,
        *ch.opumlabs.opumbrowser.ui.discover.Feature.entries.flatMap { listOf(SettingsPage.DISCOVER, it.title, it.text) }.toIntArray(),
    )

    /** Page names for pages whose own title says nothing in a result list. */
    private val pageNameOverrides = mapOf(SettingsPage.VIDEO to R.string.video, SettingsPage.IMAGE to R.string.image)

    @JvmStatic
    fun build(context: Context?): ArrayList<SettingItem>? {
        if (context == null) return null
        val pageNames = HashMap<Int, String>()
        val titles = SettingSearchGenerated.pageTitles
        for (i in titles.indices step 2) pageNames[titles[i]] = context.getString(titles[i + 1])
        for ((page, name) in pageNameOverrides) pageNames[page] = context.getString(name)
        // the bars' names with the Layout editor's controls, so "transparency" shows which bars it is about
        val barNames = context.getString(R.string.top_bar) + ", " + context.getString(R.string.bot_bar)

        val links = SettingSearchGenerated.links
        val opens = HashSet<Pair<Int, Int>>()
        for (i in links.indices step 2) opens.add(Pair(links[i], links[i + 1]))
        // what the start page says about its pages; the others show the page that opens them
        val about = settingsPageGroups.flatMap { it.entries }.associate { it.id to context.getString(it.summaryRes) }
        val openedFrom = HashMap<Int, String>()

        val out = ArrayList<SettingItem>()
        val seen = HashSet<String>()
        fun add(rows: IntArray, hand: Boolean) {
            for (i in rows.indices step 3) {
                val page = rows[i]
                val title = context.getString(rows[i + 1])
                if (!seen.add("$page/$title")) continue
                val summary = when {
                    rows[i + 2] != 0 -> context.getString(rows[i + 2])
                    hand && page == SettingsPage.LAYOUT -> pageNames[page]?.let { "$it · $barNames" } ?: barNames
                    else -> pageNames[page]
                }
                out.add(SettingItem(page, i / 3 + if (hand) 1000 else 1, title, summary))
            }
        }
        add(SettingSearchGenerated.rows, hand = false)
        add(manual, hand = true)
        // a page was found twice: itself and the row that opens it, both with the same title. One is enough.
        val pages = pageNames.filter { (page, name) -> "$page/$name" in seen }
        out.removeAll { row ->
            val page = pages.keys.firstOrNull { pages[it] == row.titleText && Pair(row.itemId, it) in opens }
            if (page != null) pageNames[row.itemId]?.let { openedFrom.putIfAbsent(page, it) }
            page != null
        }
        return ArrayList(out.map { row ->
            if (pages[row.itemId] != row.titleText || row.summaryText != row.titleText) row
            else SettingItem(row.itemId, row.optionId, row.titleText, about[row.itemId] ?: openedFrom[row.itemId] ?: row.summaryText)
        })
    }
}
