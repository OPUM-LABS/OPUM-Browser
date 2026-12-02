package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.book.DataBookSearch
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.hasFolder
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.setOrder
import ch.opumlabs.opumbrowser.list.ListTask
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.SortChildUser
import ch.opumlabs.opumbrowser.R
import java.util.Collections
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

class ListBookWeb : ListTask() {
    var appContext: Context? = null
    var folderPath: String? = null
    var taskListener: ListTaskListener? = null
    private var loadJob: Job? = null
    private val scope = ownerScope()
    var lastFolder: String? = null
    var cachedItems: ArrayList<ChildItem?>? = null
    var searching: Boolean = false
    var searchText: String? = null

    /** One load of the list: [run] in the background, then [deliver] (or [onStopped] after a cancel). */
    private class Load(
        private val listBookWeb: ListBookWeb,
        forceReload: Boolean,
        folder: String?,
        checkedList: ArrayList<Long>?,
        markedList: ArrayList<Long>?
    ) {
        private var scope: CoroutineScope? = null

        /** True once the load was cancelled (the row readers stop early). */
        private val stopped: Boolean get() = scope?.isActive != true
        var succeeded: Boolean = false
        var folderLost: Boolean = false
        var forceReload: Boolean = false
        var folder: String? = null
        var checkedIds: ArrayList<Long>? = null
        var items: MutableList<ChildItem?>? = null
        var itemChecked: BooleanArray? = null
        var checkedCount: Int = 0
        var folderCount: Int = 0
        var fileCount: Int = 0
        var selecting: Boolean = false
        var markedIds: ArrayList<Long>? = null
        var searching: Boolean = false
        var searchText: String? = null
        var firstIndex: Int = -1
        var markedIndex: Int = -1
        var lastIndex: Int = -1

        init {
            this.forceReload = forceReload
            this.folder = folder
            this.checkedIds = checkedList
            this.markedIds = markedList
            this.searching = listBookWeb.searching
            this.searchText = listBookWeb.searchText
            listBookWeb.taskListener?.onDone()
        }

        /**
         * Loads one bookmark folder (or, in search mode, all bookmarks filtered by the query).
         */
        fun run(scope: CoroutineScope) {
            this.scope = scope
            succeeded = true
            val owner = listBookWeb
            val context = owner.appContext
            if (searching) {
                loadSearch(owner, context)
                return
            }
            folder = TextFormat.trimSlashes(folder)
            if (folder.isNullOrEmpty()) {
                folder = "/"
            } else {
                folder = "/" + folder
                if (!hasFolder(context, StreamUtil.uriDisplayName(null, folder), FileNames.parentPathOf(null, folder))) {
                    folder = "/"
                }
            }
            val prevFolder = owner.lastFolder
            if (folder != prevFolder) {
                owner.lastFolder = folder
                folderLost = true
            }
            if (stopped) {
                return
            }
            this.items = ArrayList()
            var selected: MutableList<Long>? = null
            if (checkedIds != null) {
                selecting = true
                selected = checkedIds
            }
            val isRoot = "/" == folder
            if (!isRoot) {
                val up = ChildItem()
                up.rowType = 1
                up.path = StreamUtil.uriDisplayName(null, folder)
                up.name = ".."
                up.iconColor = 0
                up.iconRes = R.drawable.outline_shift_2_black_24
                up.isDir = true
                this.items?.add(up)
                folderCount++
            }
            var items: ArrayList<ChildItem?>? = owner.cachedItems
            if (forceReload || folderLost || items.isNullOrEmpty()) {
                items = loadFolder(owner, context, folder, selected, markedIds)
                if (stopped) {
                    return
                }
            }
            if (!items.isNullOrEmpty()) {
                try {
                    if (ListSettings.bookWebUser.value) {
                        Collections.sort<ChildItem?>(items, SortChildUser())
                    } else {
                        Collections.sort<ChildItem?>(items, MainUtil.childComparator(0, ListSettings.bookWebItem.value, ListSettings.bookWebRvse.value))
                    }
                } catch (e: Exception) {
                    AppLog.skipped("ListBookWeb.Load", e)
                }
                this.items?.addAll(items)
            }
            owner.cachedItems = items
            val list = this.items ?: return
            if (list.isEmpty()) {
                return
            }
            val footer = ChildItem()
            footer.rowType = 2
            this.items?.add(footer)
            fileCount++
            var selectable = 0
            if (selecting) {
                selectable = list.size
                itemChecked = BooleanArray(selectable)
            }
            // After leaving a folder, remember it so the list can scroll back to it.
            var findPrev = false
            var target = prevFolder
            if (folderLost && !prevFolder.isNullOrEmpty()) {
                if (isRoot) {
                    findPrev = true
                    target = "/"
                } else if (folder == StreamUtil.uriDisplayName(null, prevFolder)) {
                    findPrev = true
                }
            }
            var index = 0
            for (entry in list) {
                if (stopped) {
                    return
                }
                val item = entry
                if (item == null) {
                    continue
                }
                if (!ListSettings.bookWebUser.value) {
                    item.position = index
                } else if (item.position != index) {
                    item.position = index
                    item.order = index.toLong()
                    setOrder(context, item, index)
                }
                if (item.isDir && findPrev && item.path == target) {
                    lastIndex = item.position
                    findPrev = false
                }
                if (item.isChecked && itemChecked != null && item.position < selectable) {
                    itemChecked?.set(item.position, true)
                    checkedCount++
                    if (firstIndex == -1) {
                        firstIndex = item.position
                    }
                }
                if (item.isMarked && markedIndex == -1) {
                    markedIndex = item.position
                }
                item.lowerName = null
                item.sortExt = null
                item.groupKey = null
                item.sortName = null
                index++
            }
        }

        /** Reads the rows of one bookmark folder. Returns null if the load was cancelled.  */
        fun loadFolder(
            owner: ListBookWeb,
            context: Context?,
            folder: String?,
            selected: MutableList<Long>?,
            marks: ArrayList<Long>?
        ): ArrayList<ChildItem?>? {
            if (context == null || folder.isNullOrEmpty()) {
                return null
            }
            val list: ArrayList<ChildItem?> = ArrayList()
            val selectedCount = if (selected != null) selected.size else 0
            val markCount = if (marks != null) marks.size else 0
            var found = 0
            var marked = 0
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), folder)
            var cursor: Cursor? = null
            try {
                cursor = query(
                    DbBookWeb.get(context).writableDatabase,
                    "DbBookWeb_table",
                    null,
                    "_secret=? AND _dir=?",
                    args,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colIsDir = cursor.getColumnIndex("_isdir")
                    val colPath = cursor.getColumnIndex("_path")
                    val colTitle = cursor.getColumnIndex("_title")
                    val colTime = cursor.getColumnIndex("_time")
                    val colOrder = cursor.getColumnIndex("_rsv4")
                    do {
                        val item = ChildItem()
                        item.isDir = cursor.getInt(colIsDir) == 1
                        item.dir = folder
                        item.name = cursor.getString(colTitle)
                        if (item.isDir) {
                            item.path = if ("/" == folder) "/" + item.name else folder + "/" + item.name
                            item.subText = " "
                            item.itemType = 0
                            item.iconColor = 0
                            item.iconRes = R.drawable.outline_folder_black_24
                        } else {
                            item.path = cursor.getString(colPath)
                            if (item.path.isNullOrEmpty()) {
                                continue
                            }
                            setLinkFields(item)
                        }
                        item.id = cursor.getLong(colId)
                        item.time = cursor.getLong(colTime)
                        if (ListSettings.bookWebUser.value) {
                            item.order = cursor.getLong(colOrder)
                            item.position = item.order.toInt()
                        } else {
                            lowerTitle(item)
                        }
                        if (found < selectedCount) {
                            if (selected == null) {
                                return null
                            }
                            item.isChecked = selected.contains(item.id)
                            if (item.isChecked) {
                                found++
                            }
                        }
                        if (marked < markCount) {
                            if (marks == null) {
                                return null
                            }
                            item.isMarked = marks.contains(item.id)
                            if (item.isMarked) {
                                marked++
                            }
                        }
                        list.add(item)
                    } while (!stopped && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookWeb.loadFolder", e)
            } finally {
                cursor?.close()
            }
            return if (stopped) null else list
        }

        /** Search mode: all bookmarks (cached in DataBookSearch), filtered by title or host.  */
        fun loadSearch(owner: ListBookWeb, context: Context?) {
            val query = searchText
            if (query.isNullOrEmpty()) {
                return
            }
            items = DataBookSearch.instance(context).items
            if (items.isNullOrEmpty()) {
                var all: ArrayList<ChildItem?>? = null
                if (context != null) {
                    all = ArrayList()
                    val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), "0")
                    var cursor: Cursor? = null
                    try {
                        cursor = query(
                            DbBookWeb.get(context).writableDatabase,
                            "DbBookWeb_table",
                            null,
                            "_secret=? AND _isdir=?",
                            args,
                            "_title ASC"
                        )
                        if (cursor != null && cursor.moveToFirst()) {
                            val colId = cursor.getColumnIndex("_id")
                            val colDir = cursor.getColumnIndex("_dir")
                            val colPath = cursor.getColumnIndex("_path")
                            val colTitle = cursor.getColumnIndex("_title")
                            val colTime = cursor.getColumnIndex("_time")
                            val colOrder = cursor.getColumnIndex("_rsv4")
                            do {
                                val item = ChildItem()
                                item.isDir = false
                                item.dir = cursor.getString(colDir)
                                item.name = cursor.getString(colTitle)
                                item.path = cursor.getString(colPath)
                                if (item.path.isNullOrEmpty()) {
                                    continue
                                }
                                setLinkFields(item)
                                item.id = cursor.getLong(colId)
                                item.time = cursor.getLong(colTime)
                                if (ListSettings.bookWebUser.value) {
                                    item.order = cursor.getLong(colOrder)
                                    item.position = item.order.toInt()
                                } else {
                                    lowerTitle(item)
                                }
                                all.add(item)
                            } while (!stopped && cursor.moveToNext())
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("ListBookWeb.loadSearch", e)
                    } finally {
                        cursor?.close()
                    }
                    if (stopped) {
                        all = null
                    }
                }
                items = all
                if (stopped) {
                    return
                }
                val cache = DataBookSearch.instance(context)
                cache.items = items
                cache.itemIds = null
            }
            val source = items
            if (source.isNullOrEmpty()) {
                return
            }
            val filtered: ArrayList<ChildItem?> = ArrayList()
            for (entry in source) {
                if (stopped) {
                    return
                }
                val item = entry as ChildItem
                val name = item.name
                val subText = item.subText
                if (!name.isNullOrEmpty() && name.lowercase().contains(query)) {
                    filtered.add(item)
                } else if (!subText.isNullOrEmpty() && subText.lowercase().contains(query)) {
                    filtered.add(item)
                }
            }
            items = filtered
            var index = 0
            for (entry in filtered) {
                if (stopped) {
                    return
                }
                entry?.position = index++
            }
        }

        /** A cancelled load that had started ends with onStart. */
        fun onStopped() {
            if (succeeded) listBookWeb.taskListener?.onStart()
        }

        fun deliver() {
            listBookWeb.taskListener?.let { listTaskListener ->
                val listTaskConfig = ListTaskConfig()
                listTaskConfig.items = items
                listTaskConfig.markedIndex = markedIndex
                listTaskConfig.folder = folder
                listTaskConfig.lastIndex = lastIndex
                listTaskListener.onConfig(listTaskConfig)
            }
        }

        companion object {
            private fun setLinkFields(item: ChildItem) {
                item.subText = UrlUtil.hostOfUrl(item.path, false)
                if (item.subText.isNullOrEmpty()) {
                    item.subText = item.path
                }
                item.filePath = UrlUtil.pageUrlOrNull(item.path)
                item.itemType = 11
                item.iconColor = MainConst.ICON_LIGHT
                item.iconRes = R.drawable.outline_public_black_24
            }
        }
    }

    override fun cancel() {
        loadJob?.cancel()
        loadJob = null
    }

    private fun startLoad(load: Load) {
        loadJob = scope.launch {
            try {
                offMain(appContext, "ListBookWeb.load") { load.run(this) }
            } catch (e: CancellationException) {
                load.onStopped()
                throw e
            }
            load.deliver()
        }
    }

    override fun currentFolder(): String? {
        return folderPath
    }

    override fun load(scan: Boolean, deepScan: Boolean, reload: Boolean) {
        loadMarks(true, folderPath, null, null)
    }

    override fun search(query: String?) {
        cancel()
        searching = true
        searchText = query
        startLoad(Load(this, false, folderPath, null, null))
    }


    override fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
        loadMarks(force, folderPath, null, null)
    }

    override fun loadMarks(force: Boolean, folderPath: String?, checkedIds: ArrayList<Long>?, markedIds: ArrayList<Long>?) {
        this.folderPath = folderPath
        cancel()
        startLoad(Load(this, force, folderPath, checkedIds, markedIds))
    }

    override fun endSearch() {
        searching = false
        searchText = null
    }

    companion object {
        @JvmStatic
        fun lowerTitle(childItem: ChildItem) {
            val name = childItem.name
            if (ListSettings.bookWebItem.value != 0 || name.isNullOrEmpty()) {
                return
            }
            childItem.lowerName = name.lowercase()
        }
    }
}
