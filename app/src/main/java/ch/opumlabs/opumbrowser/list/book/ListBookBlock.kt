package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.pref.store.ListSettings

/**
 * Grouping / sort keys for the blocked-images list (Saved sites > blocked images). The old loader task that used to
 * live here was only reachable through the removed `ListTask.create` type 23; `SavedSitesActivity` loads the rows itself.
 */
object ListBookBlock {
    @JvmStatic
    fun applyFold(childItem: ChildItem?) {
        if (childItem == null) {
            return
        }
        if (ListSettings.bookBlockFold.value == 6) {
            val subText = childItem.subText
            childItem.groupKey = subText
            childItem.sortName = if (subText.isNullOrEmpty()) subText else subText.lowercase()
        }
        val name = childItem.name
        if (ListSettings.bookBlockItem.value != 0 || name.isNullOrEmpty()) {
            return
        }
        childItem.lowerName = name.lowercase()
    }
}
