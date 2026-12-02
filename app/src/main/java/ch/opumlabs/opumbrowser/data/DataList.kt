package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.FileNames

abstract class DataList {
    var items: ArrayList<ChildItem?>? = null
    var paths: ArrayList<String?>? = null
    var pendingUris: ArrayList<UriItem?>? = null

    fun addItem(context: Context?, uriItem: UriItem?) {
        if (uriItem == null) {
            return
        }
        val childItem = makeChildItem(context, uriItem)
        if (childItem == null || childItem.path.isNullOrEmpty()) {
            return
        }
        if (items == null) {
            items = ArrayList()
        }
        val paths = this.paths
        if (paths == null) {
            this.paths = ArrayList()
        } else if (paths.contains(childItem.path)) {
            return
        }
        items?.add(childItem)
        this.paths?.add(childItem.path)
    }

    fun addUri(uriItem: UriItem?) {
        var pendingUris = this.pendingUris
        if (pendingUris == null) {
            pendingUris = ArrayList()
            this.pendingUris = pendingUris
        }
        pendingUris.add(uriItem)
    }

    fun removePath(path: String?) {
        if (path.isNullOrEmpty()) {
            return
        }
        val allPaths = this.paths
        if (allPaths.isNullOrEmpty()) {
            return
        }
        val index = allPaths.indexOf(path)
        if (index < 0) {
            return
        }
        val items = this.items
        if (items != null && index < items.size) {
            items.removeAt(index)
        }
        val paths = this.paths
        if (paths == null || index >= paths.size) {
            return
        }
        paths.removeAt(index)
    }

    fun pathCount(): Int {
        val paths = this.paths ?: return 0
        return paths.size
    }

    fun indexOfPath(name: String?): Int {
        if (name.isNullOrEmpty()) {
            return -1
        }
        val paths = this.paths
        if (paths.isNullOrEmpty()) {
            return -1
        }
        return paths.indexOf(name)
    }

    fun itemAt(pos: Int): ChildItem? {
        val items = this.items
        if (items == null || pos < 0 || pos >= items.size) {
            return null
        }
        return items[pos]
    }

    fun itemFor(path: String?): ChildItem? {
        if (path.isNullOrEmpty()) {
            return null
        }
        val paths = this.paths
        if (paths.isNullOrEmpty()) {
            return null
        }
        val index = paths.indexOf(path)
        if (index < 0) {
            return null
        }
        val items = this.items
        if (items == null || index >= items.size) {
            return null
        }
        return items[index]
    }

    abstract fun makeChildItem(context: Context?, uriItem: UriItem?): ChildItem?

    fun hasPath(path: String?): Boolean {
        if (path.isNullOrEmpty()) {
            return false
        }
        val paths = this.paths
        if (paths.isNullOrEmpty()) {
            return false
        }
        return paths.contains(path)
    }

    fun clear() {
        items = null
        paths = null
    }

    fun loadSearch(context: Context?, reload: Boolean) {
        val dataSearch: DataSearch = DataSearch.instance(context)
        if (reload) {
            items = dataSearch.items
            paths = dataSearch.paths
        } else {
            items = null
            paths = null
        }
        dataSearch.items = null
        dataSearch.paths = null
    }

    fun updateItem(itemId: Int, url: String?, path: String?, name: String?) {
        if (url.isNullOrEmpty() || path.isNullOrEmpty()) {
            return
        }
        val items = this.items
        val paths = this.paths
        if (items.isNullOrEmpty() || paths.isNullOrEmpty()) {
            return
        }
        val index = paths.indexOf(url)
        if (index < 0 || index >= items.size) {
            return
        }
        val childItem = items[index] ?: return
        childItem.path = path
        childItem.name = if (itemId == 1) FileNames.stripExtension(name) else name
        if (!childItem.badge.isNullOrEmpty()) {
            childItem.badge = FileNames.upperExtOf(name)
        }
        paths[index] = path
    }
}
