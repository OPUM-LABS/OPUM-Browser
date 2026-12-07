package ch.opumlabs.opumbrowser.web

import java.util.ArrayList

/**
 * One tab of the browser's tab list (a row of the tab table): [uid] its id, [parentId] the id of the previous tab,
 * [groupId] / [groupName] / [groupColor] its group, [position] its index, [groupPos] its bar position, [tabUrl] and
 * [tabTitle] address and title, [webFrame] the live page, [groupTabs] the members when this item stands for a group in a
 * tab bar / overview.
 *
 * Split screen (2026-12-07): a tab can show two pages. The half that has the focus is the item in the tab list; the
 * other half hangs on it as [splitTab] (never in the list itself). [splitRatio] is the share of the first half on
 * screen (left / top), [splitHeadFirst] says whether this item is that first half (focusing the other half swaps the
 * items, the screen order stays).
 */
class WebTabItem {
    var lastUsed: Long = 0
    var uid: Long = 0
    var parentId: Long = 0
    var groupId: Long = 0
    var groupName: String? = null
    var groupColor: Int = 0
    var position: Int = 0
    var groupPos: Int = 0
    var tabUrl: String? = null
    var tabTitle: String? = null
    var deskMode: Boolean = false
    var inGroup: Boolean = false
    var reloadPending: Boolean = false
    var webFrame: WebNestFrame? = null
    var groupTabs: ArrayList<WebTabItem?>? = null
    var splitTab: WebTabItem? = null
    var splitRatio: Float = 0.5f
    var splitHeadFirst: Boolean = true
}
