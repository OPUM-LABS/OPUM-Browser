package ch.opumlabs.opumbrowser.data

import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlUtil

class DataCast : DataList() {
    override fun makeChildItem(context: Context?, uriItem: UriItem?): ChildItem? {
        if (uriItem == null) {
            return null
        }
        val childItem = ChildItem()
        childItem.path = uriItem.uriString
        val name = uriItem.name
        childItem.name = name
        childItem.time = uriItem.time
        childItem.size = uriItem.size
        val type = uriItem.type
        childItem.listType = type
        childItem.iconColor = MainConst.ICON_LIGHT
        if (type == 4) {
            childItem.itemType = 1
            childItem.iconRes = R.drawable.outline_image_black_24
        } else if (type == 6) {
            childItem.itemType = 3
            childItem.iconRes = R.drawable.baseline_music_note_black_24
            childItem.mimeType = UrlUtil.mimeForUrl(name)
        } else {
            childItem.itemType = 2
            childItem.iconRes = R.drawable.baseline_play_arrow_black_24
            childItem.mimeType = UrlUtil.mimeForUrl(name)
        }
        lowerName(childItem)
        return childItem
    }

    companion object {
        /** Lower-case name without extension, and the extension, for sorting (was `ListTaskCast.lowerName`). */
        private fun lowerName(childItem: ChildItem?) {
            val name = childItem?.name
            if (childItem == null || name.isNullOrEmpty()) {
                return
            }
            val lowerCase = name.lowercase()
            val dotIndex = lowerCase.lastIndexOf('.')
            if (dotIndex != -1) {
                childItem.lowerName = lowerCase.substring(0, dotIndex)
                childItem.sortExt = lowerCase.substring(dotIndex + 1)
            } else {
                childItem.lowerName = lowerCase
                childItem.sortExt = null
            }
        }

        @JvmStatic
        fun instance(context: Context?): DataCast {
            val mainApp = MainApp.from(context) ?: return DataCast()
            mainApp.dataCast?.let { dataCastNow ->
                return dataCastNow
            }
            synchronized(DataCast::class.java) {
                mainApp.dataCast?.let { return it }
                val dataCast = DataCast()
                mainApp.dataCast = dataCast
                return dataCast
            }
        }
    }
}
