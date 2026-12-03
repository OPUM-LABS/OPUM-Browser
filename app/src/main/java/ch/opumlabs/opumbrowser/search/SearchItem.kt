package ch.opumlabs.opumbrowser.search

/**
 * One row of the search panel: a recent search, a history / bookmark / favourite entry or an engine suggestion
 * ([type] is the list it comes from, `ListKind`; [itemKind] is [SearchSuggestions.ROW], [SearchSuggestions.LABEL] or
 * [SearchSuggestions.FIND]). Moved here from the old suggestion list on 2026-12-03.
 */
class SearchItem {
    var type: Int = 0
    var itemKind: Int = 0
    var order: Int = 0
    var id: Long = 0
    var path: String? = null
    var title: String? = null
    var letterColor: Int = 0
    var sortKey: String? = null
    var query: String? = null
    var urlStart: Int = 0
}
