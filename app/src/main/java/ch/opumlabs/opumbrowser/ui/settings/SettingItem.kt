package ch.opumlabs.opumbrowser.ui.settings

/**
 * One entry of the settings search index ([SettingSearchIndex]): the page to open, the option on it, and the texts the
 * search matches (kept in lower case once, so typing does not lower-case the whole index again).
 * Moved out of the old `setting/SettingListAdapter` (2026-11-17), whose View adapter was already gone. Its 27 other
 * constructors and the View fields (view type, icon, check state, colours, row position) were never used and are gone
 * (2026-11-22).
 */
class SettingItem(
    /** The settings page ([SettingsPage]). */
    val itemId: Int,
    /** Position of the option on its page (generated rows from 1, hand-written ones from 1000). */
    val optionId: Int,
    val titleText: String,
    /** The option's summary, or the page name when the option has none. */
    val summaryText: String?,
    /** Other words the option is found by (what can be chosen on it); shown only when the search needed them. */
    val words: List<String> = emptyList(),
) {
    val titleLower: String = titleText.lowercase()
    val summaryLower: String? = summaryText?.takeIf { it.isNotEmpty() }?.lowercase()
    val wordsLower: List<String> = words.map { it.lowercase() }
}
