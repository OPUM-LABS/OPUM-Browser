package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.discover.Feature
import ch.opumlabs.opumbrowser.ui.discover.FeatureControl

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
    internal val manual = intArrayOf(
        // the two editors: the hit opens the page itself, not the page with its link
        SettingsPage.LAYOUT, R.string.layout_title, 0,
        SettingsPage.MENU, R.string.list_menu, 0,
        // the Layout editor's button sheet (tap a button in the preview): what holding or swiping it does (2026-12-25)
        SettingsPage.LAYOUT, R.string.bar_hold, R.string.bar_button_sum,
        SettingsPage.LAYOUT, R.string.discover_swipes_title, R.string.bar_button_sum,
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
        // the permissions on the Site settings page come from a list (2026-12-25)
        *SiteData.permissionKinds.flatMap { (_, label) -> listOf(SettingsPage.SITES, label, 0) }.toIntArray(),
        // the page itself; its cards come from their list
        SettingsPage.DISCOVER, R.string.discover, R.string.discover_sum,
        *Feature.entries.flatMap { listOf(SettingsPage.DISCOVER, it.title, it.text) }.toIntArray(),
    )

    /**
     * What can be chosen on a row, or done behind it: the search finds the row by these too, without a result of its own
     * for each (2026-12-25). Only words somebody would look for, not "Never" or "Unlimited".
     */
    internal val words: Map<Pair<Int, Int>, List<Int>> = mapOf(
        (SettingsPage.LAYOUT to R.string.layout_title) to
            listOf(R.string.address_bar, R.string.at_bottom, R.string.group_action, R.string.move_to_bottom_bar, R.string.move_to_top_bar),
        (SettingsPage.LAYOUT to R.string.bar_hold) to listOf(R.string.gesture_hold),
        (SettingsPage.LAYOUT to R.string.discover_swipes_title) to listOf(R.string.gesture_swipe, R.string.gesture_swipe_down),
        (SettingsPage.MENU to R.string.list_menu) to
            listOf(R.string.expand_mode, R.string.small_list, R.string.large_list, R.string.column_count),
        (SettingsPage.THEME to R.string.theme_mode) to listOf(R.string.theme_light, R.string.theme_dark),
        (SettingsPage.THEME to R.string.color_title) to listOf(R.string.theme_color_wheel),
        (SettingsPage.TAB_BAR to R.string.show_tab_bar) to listOf(R.string.tab_bar_screen_top, R.string.tab_bar_screen_bottom),
        (SettingsPage.START_PAGES to R.string.home_page) to listOf(R.string.blank_page),
        (SettingsPage.SECURITY to R.string.app_lock) to listOf(R.string.lock_pin, R.string.lock_pattern, R.string.finger_print),
        (SettingsPage.PASSWORD to R.string.hd_saved_passwords) to listOf(R.string.pass_check, R.string.pass_add),
        (SettingsPage.BOOKMARK_SYNC to R.string.bsync_title) to
            listOf(R.string.bsync_webdav, R.string.bsync_nc, R.string.bsync_git, R.string.bsync_s3),
        (SettingsPage.BACKUP to R.string.auto_backup) to listOf(R.string.auto_backup_daily, R.string.auto_backup_weekly),
        (SettingsPage.MEMORY to R.string.mem_mode) to listOf(R.string.mem_mode_save, R.string.mem_mode_fast),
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
                    hand && page == SettingsPage.LAYOUT && title != pageNames[page] -> pageNames[page]?.let { "$it · $barNames" } ?: barNames
                    else -> pageNames[page]
                }
                val more = words[page to rows[i + 1]].orEmpty().map { context.getString(it) }
                out.add(SettingItem(page, i / 3 + if (hand) 1000 else 1, title, summary, more))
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
        // a Discover card that only leads to a setting is left out when that setting is in the list under the same name
        val cards = Feature.entries.filter { it.control is FeatureControl.SetUp || it.control is FeatureControl.OnOff }
            .map { context.getString(it.title) }.toSet()
        val named = out.filter { it.itemId != SettingsPage.DISCOVER }.map { it.titleText }.toSet()
        out.removeAll { it.itemId == SettingsPage.DISCOVER && it.titleText in cards && it.titleText in named }
        return ArrayList(out.map { row ->
            if (pages[row.itemId] != row.titleText || row.summaryText != row.titleText) row
            else SettingItem(row.itemId, row.optionId, row.titleText, about[row.itemId] ?: openedFrom[row.itemId] ?: row.summaryText, row.words)
        })
    }

    /** A search result: the row, and which of its [SettingItem.words] it took to find it. */
    class Hit(val item: SettingItem, val by: List<String>)

    private val gaps = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    /**
     * The rows that hold every word of [query], in any order and at any place in a word ("tap & hold" = tap and hold).
     * First come those where a word of the title begins with it, then those where a choice does ("pin": the app lock
     * before "Typing"), then the rest of the titles, the summaries and the choices.
     */
    fun search(index: List<SettingItem>, query: String): List<Hit> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val parts = needle.split(gaps).filter { it.isNotEmpty() }.ifEmpty { listOf(needle) }
        val ranked = Array(5) { ArrayList<Hit>() }
        for (item in index) {
            val ranks = parts.map { rank(item, it) }
            if (-1 in ranks) continue
            val byWord = parts.filterIndexed { i, _ -> ranks[i] == 1 || ranks[i] == 4 }
            ranked[ranks.max()].add(Hit(item, item.words.filterIndexed { i, _ -> byWord.any { it in item.wordsLower[i] } }))
        }
        return ranked.flatMap { it }
    }

    /** Where [part] is in [item], best place first (see [search]); -1 = nowhere. */
    private fun rank(item: SettingItem, part: String): Int = when {
        beginsWord(item.titleLower, part) -> 0
        item.wordsLower.any { beginsWord(it, part) } -> 1
        part in item.titleLower -> 2
        item.summaryLower?.contains(part) == true -> 3
        item.wordsLower.any { part in it } -> 4
        else -> -1
    }

    private fun beginsWord(text: String, part: String): Boolean {
        var at = text.indexOf(part)
        while (at >= 0) {
            if (at == 0 || !text[at - 1].isLetterOrDigit()) return true
            at = text.indexOf(part, at + 1)
        }
        return false
    }
}
