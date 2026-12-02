package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.list.FileType
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.FileNames

abstract class DataBookList {
    var items: MutableList<ChildItem?>? = null
    var itemIds: MutableList<Long>? = null

    fun addItem(childItem: ChildItem?) {
        if (childItem != null) {
            var id = childItem.id
            if (id > 0) {
                if (childItem.listType == FileType.SAVED_PAGE) {
                    id = -id
                }
                if (items == null) {
                    items = ArrayList()
                }
                val list = itemIds
                if (list == null) {
                    itemIds = ArrayList()
                } else if (list.contains(id)) {
                    return
                }
                items?.add(childItem)
                itemIds?.add(id)
            }
        }
    }

    fun removeId(id: Long) {
        if (id == 0L) {
            return
        }
        val list = this.itemIds
        if (list.isNullOrEmpty()) {
            return
        }
        val index = list.indexOf(id)
        if (index < 0) {
            return
        }
        val items = this.items
        if (items != null && index < items.size) {
            items.removeAt(index)
        }
        val itemIds = this.itemIds
        if (itemIds == null || index >= itemIds.size) {
            return
        }
        itemIds.removeAt(index)
    }

    /** Drops the "user filter" entry from the cache.  */
    fun removeUserFilter() {
        val list = items ?: return
        for (item in list) {
            if (item != null && "sb_user_filter_path" == item.path) {
                removeId(item.id)
                return
            }
        }
    }

    fun itemFor(id: Long): ChildItem? {
        if (id <= 0) {
            return null
        }
        val list = itemIds
        if (list.isNullOrEmpty()) {
            return null
        }
        val index = list.indexOf(id)
        if (index < 0) {
            return null
        }
        val items = this.items
        if (items != null && index < items.size) {
            return items[index]
        }
        return null
    }

    fun clear() {
        items = null
        itemIds = null
    }

    fun loadSearch(context: Context?, secret: Boolean) {
        val dataBookSearch: DataBookSearch = DataBookSearch.instance(context)
        if (secret) {
            items = dataBookSearch.items
            itemIds = dataBookSearch.itemIds
        } else {
            items = null
            itemIds = null
        }
        dataBookSearch.items = null
        dataBookSearch.itemIds = null
    }

    fun updateItem(itemId: Long, listType: Int, path: String?, name: String?) {
        var itemId = itemId
        val list = items
        val itemIds = this.itemIds
        if (itemId <= 0 || path.isNullOrEmpty() || list.isNullOrEmpty() || itemIds.isNullOrEmpty()) {
            return
        }
        if (listType == FileType.SAVED_PAGE) {
            itemId = -itemId
        }
        val index = itemIds.indexOf(itemId)
        if (index < 0 || index >= list.size) {
            return
        }
        val childItem = list[index] ?: return
        childItem.listType = listType
        childItem.path = path
        if (listType != FileType.SAVED_PAGE) {
            childItem.name = name
        } else {
            childItem.name = FileNames.stripExtension(name)
            childItem.filePath = UrlUtil.pageUrlOrNull(path)
        }
    }

    fun saveSearch(context: Context?) {
        val dataBookSearch: DataBookSearch = DataBookSearch.instance(context)
        val list = items
        val itemIds = this.itemIds
        dataBookSearch.items = list
        dataBookSearch.itemIds = itemIds
    }

    fun putItem(childItem: ChildItem?) {
        if (childItem == null || childItem.id <= 0) {
            return
        }
        val list = items
        val itemIds = this.itemIds
        if (list.isNullOrEmpty() || itemIds.isNullOrEmpty()) {
            addItem(childItem)
            return
        }
        val listType = childItem.listType
        var id = childItem.id
        if (listType == FileType.SAVED_PAGE) {
            id = -id
        }
        val index = itemIds.indexOf(id)
        if (index < 0 || index >= list.size) {
            addItem(childItem)
        } else {
            list[index] = childItem
        }
    }
}
