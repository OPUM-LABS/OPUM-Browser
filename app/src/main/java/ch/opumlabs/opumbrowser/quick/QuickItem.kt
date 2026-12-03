package ch.opumlabs.opumbrowser.quick

/**
 * One row of the favourites (`DbBookQuick`) or one news article (`DataNews`): the record the stores read and write.
 * It sat inside the old start page's adapter until that went (2026-12-03, start page rewrite, stage 6).
 */
class QuickItem {
    var itemKind: Int = 0
    var isFolder: Boolean = false
    var path: String? = null
    var link: String? = null
    var label: String? = null
    var title: String? = null
    var color: Int = 0
    /** The user chose the letter in the editor (1-byte `_icon`): no favicon. */
    var letterOnly: Boolean = false
    var order: Int = 0
    var isChecked: Boolean = false
    var changed: Boolean = false
    var subItems: ArrayList<QuickSubItem?>? = null
    var blockStart: Int = 0
    var keyEnd: Int = 0
    var newsIndex: Int = 0
    var imageUrl: String? = null
    var thumbUrl: String? = null
    var summary: String? = null
    var time: Long = 0
    var sourceHtml: String? = null
    var transTitle: String? = null
    var sourceName: String? = null
    var transState: Int = 0
}

/** One site inside a folder, as the folder's mosaic shows it. */
class QuickSubItem {
    var iconUrl: String? = null
    var letterText: String? = null
    var color: Int = 0
    /** The user chose the letter in the editor (1-byte `_icon`): no favicon. */
    var letterOnly: Boolean = false
}
