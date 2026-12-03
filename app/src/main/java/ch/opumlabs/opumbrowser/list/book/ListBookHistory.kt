package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.web.START_URL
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
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.book.DataBookHistory
import ch.opumlabs.opumbrowser.data.book.DataBookSearch
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.list.ListTask
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.util.Collections
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class ListBookHistory : ListTask() {
    var appContext: Context? = null
    var taskListener: ListTaskListener? = null
    private var loadJob: Job? = null
    private val scope = ownerScope()
    var searching: Boolean = false
    var searchText: String? = null
    var todayText: String? = null

    /** One load of the list: [run] in the background, then [deliver] (or [onStopped] after a cancel). */
    private class Load(private val listBookHistory: ListBookHistory) {
        private var scope: CoroutineScope? = null

        /** True once the load was cancelled (the row readers stop early). */
        private val stopped: Boolean get() = scope?.isActive != true
        var succeeded: Boolean = false
        var groups: ArrayList<GroupItem?>? = null
        var filtered: ArrayList<ChildItem?>? = null
        var ids: ArrayList<Long>? = null
        var groupChecked: BooleanArray? = null
        var groupCheckedCounts: IntArray? = null
        var itemChecked: BooleanArray? = null
        var checkedCount: Int = 0
        var selecting: Boolean = false
        var searching: Boolean = false
        var searchText: String? = null

        init {
            this.searching = listBookHistory.searching
            this.searchText = listBookHistory.searchText
            listBookHistory.taskListener?.onDone()
        }

        /**
         * Loads the history list (from the in-memory cache, or the database on first use),
         * applies the search filter, sorts it and builds the date groups and selection state.
         */
        fun run(scope: CoroutineScope) {
            this.scope = scope
            succeeded = true
            val owner = listBookHistory
            val context = owner.appContext
            if (ListSettings.bookHistFold.value == 5 && owner.todayText == null) {
                owner.todayText = TextFormat.datePattern("yyyy.MM.dd")
            }
            val query = searchText
            val search = searching
            var hasQuery = false
            if (search) {
                hasQuery = !query.isNullOrEmpty()
            }
            this.filtered = ArrayList()
            val enabled = BrowserSettings.historyTime.value != 0 && (!SyncSettings.secretMode.value || SecretSettings.secretHist.value != 0L)
            var minTime: Long = 0
            if (enabled) {
                if (BrowserSettings.historyTime.value != -1) {
                    minTime = System.currentTimeMillis() - (BrowserSettings.historyTime.value.toLong()) * 86400000L
                    if (SyncSettings.secretMode.value && SecretSettings.secretHist.value > minTime) {
                        minTime = SecretSettings.secretHist.value
                    }
                }
                val cached: MutableList<ChildItem?>? =
                    if (search) (if (hasQuery) DataBookSearch.instance(context).items else null) else DataBookHistory.instance(
                        context
                    ).items
                if (!cached.isNullOrEmpty()) {
                    for (item in ArrayList(cached)) {
                        if (stopped) {
                            return
                        }
                        if (item == null || item.time < minTime) {
                            continue
                        }
                        item.isChecked = false
                        if (!search) {
                            applyFold(item, owner.todayText)
                        }
                        this.filtered?.add(item)
                    }
                }
            }
            if (stopped) {
                return
            }
            if (!search && this.filtered.isNullOrEmpty() && enabled) {
                loadFromDb(context, owner, minTime)
                if (stopped) {
                    return
                }
            }
            val groups = ArrayList<GroupItem?>()
            this.groups = groups
            ids = ArrayList()
            val grouped = !search && ListSettings.bookHistFold.value != 0
            if (grouped) {
                val top = GroupItem()
                groups.add(top)
            }
            var list = this.filtered ?: return
            if (hasQuery && query != null && !list.isEmpty()) {
                val filtered: ArrayList<ChildItem?> = ArrayList()
                for (entry in list) {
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
                this.filtered = filtered
                list = filtered
            }
            if (!list.isEmpty()) {
                if (!search) {
                    try {
                        Collections.sort<ChildItem?>(
                            list,
                            MainUtil.childComparator(ListSettings.bookHistFold.value, ListSettings.bookHistItem.value, ListSettings.bookHistRvse.value)
                        )
                    } catch (e: Exception) {
                        AppLog.skipped("ListBookHistory.Load", e)
                    }
                }
                var selectable = 0
                if (selecting) {
                    selectable = list.size
                    itemChecked = BooleanArray(selectable)
                }
                var group: String? = null
                var groupCount = 0
                var groupSelected = 0
                var inGroup = 0
                var index = 0
                for (entry in list) {
                    if (stopped) {
                        return
                    }
                    val item = entry
                    if (item == null) {
                        continue
                    }
                    ids?.add(item.id)
                    if (grouped) {
                        if (!group.isNullOrEmpty() && group != item.groupKey) {
                            addGroup(groups, group, groupCount, groupSelected, index)
                            groupCount = 0
                            groupSelected = 0
                            inGroup = 0
                        }
                        group = item.groupKey
                        groupCount++
                        item.groupIndex = groups.size
                    } else {
                        item.groupIndex = 0
                    }
                    item.position = index
                    if (item.isChecked && itemChecked != null && index < selectable) {
                        itemChecked?.set(index, true)
                        checkedCount++
                        groupSelected++
                    }
                    inGroup++
                    index++
                    item.lowerName = null
                    item.sortExt = null
                    item.groupKey = null
                    item.sortName = null
                }
                if (!group.isNullOrEmpty()) {
                    addGroup(groups, group, groupCount, groupSelected, index)
                }
            }
            if (!grouped) {
                val all = GroupItem()
                all.itemCount = list.size
                all.checkedCount = checkedCount
                all.allChecked = checkedCount == list.size
                groups.add(all)
            }
            if (selecting && !groups.isEmpty()) {
                val size = groups.size
                val checkedArr = BooleanArray(size)
                val countArr = IntArray(size)
                groupChecked = checkedArr
                groupCheckedCounts = countArr
                for (entry in groups) {
                    if (stopped) {
                        return
                    }
                    val groupItem = entry as GroupItem
                    checkedArr[groupItem.groupPos] = groupItem.allChecked
                    countArr[groupItem.groupPos] = groupItem.checkedCount
                }
            }
            val data = DataBookHistory.instance(context)
            data.items = this.filtered
            data.itemIds = ids
        }

        /** Reads history rows newer than `minTime` into [.j].  */
        fun loadFromDb(context: Context?, owner: ListBookHistory, minTime: Long) {
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey(), minTime.toString())
            var cursor: Cursor? = null
            try {
                cursor = query(
                    DbBookHistory.get(context).writableDatabase,
                    "DbBookHistory_table",
                    null,
                    "_secret=? AND _time>?",
                    args,
                    null
                )
                if (cursor == null || !cursor.moveToFirst()) {
                    return
                }
                val colId = cursor.getColumnIndex("_id")
                val colPath = cursor.getColumnIndex("_path")
                val colTitle = cursor.getColumnIndex("_title")
                val colTime = cursor.getColumnIndex("_time")
                do {
                    val path = cursor.getString(colPath)
                    if (!path.isNullOrEmpty()) {
                        val item = ChildItem()
                        item.id = cursor.getLong(colId)
                        item.path = path
                        item.filePath = UrlUtil.pageUrlOrNull(path)
                        item.time = cursor.getLong(colTime)
                        item.name = cursor.getString(colTitle)
                        item.itemType = 11
                        item.iconColor = MainConst.ICON_LIGHT
                        item.subText = Companion.hostLabel(path)
                        if (path.startsWith("file:///")) {
                            item.iconRes =
                                if (START_URL == path) R.drawable.outline_home_black_24 else R.drawable.outline_offline_pin_black_24
                        } else {
                            item.iconRes = R.drawable.outline_public_black_24
                        }
                        applyFold(item, owner.todayText)
                        filtered?.add(item)
                    }
                } while (!stopped && cursor.moveToNext())
            } catch (e: Exception) {
                AppLog.skipped("ListBookHistory.loadFromDb", e)
            } finally {
                cursor?.close()
            }
        }

        /** A cancelled load that had started ends with onStart. */
        fun onStopped() {
            if (succeeded) listBookHistory.taskListener?.onStart()
        }

        fun deliver() {
            listBookHistory.taskListener?.let { listTaskListener ->
                val listTaskConfig = ListTaskConfig()
                if (BrowserSettings.historyTime.value != 0 && (!SyncSettings.secretMode.value || SecretSettings.secretHist.value != 0L)) {
                    listTaskConfig.groups = groups
                    listTaskConfig.items = filtered
                    listTaskConfig.markedIndex = -1
                }
                listTaskListener.onConfig(listTaskConfig)
            }
        }

        companion object {
            /** Host of the URL, else the part before the first path slash, else the first 20 characters.  */
            private fun hostLabel(path: String): String {
                val host = UrlUtil.hostOfUrl(path, false)
                if (!host.isNullOrEmpty()) {
                    return host
                }
                var prefix: String? = null
                if (path.length >= 6) {
                    val slash = path.indexOf('/', 5)
                    if (slash >= 5) {
                        prefix = path.substring(0, slash)
                    }
                }
                if (!prefix.isNullOrEmpty()) {
                    return prefix
                }
                return if (path.length > 20) path.substring(0, 20) else path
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
                offMain(appContext, "ListBookHistory.load") { load.run(this) }
            } catch (e: CancellationException) {
                load.onStopped()
                throw e
            }
            load.deliver()
        }
    }

    override fun isAlbum(): Boolean {
        return true
    }

    override fun load(scan: Boolean, deepScan: Boolean, reload: Boolean) {
        cancel()
        startLoad(Load(this))
    }

    override fun search(query: String?) {
        cancel()
        searching = true
        searchText = query
        startLoad(Load(this))
    }


    override fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
        cancel()
        startLoad(Load(this))
    }

    override fun endSearch() {
        searching = false
        searchText = null
    }

    companion object {
        @JvmStatic
        fun applyFold(childItem: ChildItem, todayText: String?) {
            val fold = ListSettings.bookHistFold.value
            if (fold == 6) {
                val subText = childItem.subText
                childItem.groupKey = subText
                childItem.sortName = subText
                if (!subText.isNullOrEmpty()) {
                    childItem.sortName = subText.lowercase()
                }
            } else if (fold == 5) {
                val dayText = TextFormat.formatDate(childItem.time, todayText, "yyyy.MM.dd")
                childItem.groupKey = dayText
                childItem.sortName = dayText
            }
            val name = childItem.name
            if (ListSettings.bookHistItem.value != 0 || name.isNullOrEmpty()) {
                return
            }
            childItem.lowerName = name.lowercase()
        }

        @JvmStatic
        fun addGroup(groupItems: ArrayList<GroupItem?>?, title: String?, itemCount: Int, checkedCount: Int, firstIndex: Int) {
            if (groupItems == null) {
                return
            }
            val groupItem = GroupItem()
            groupItem.groupPos = groupItems.size
            groupItem.title = title
            groupItem.itemCount = itemCount
            groupItem.checkedCount = checkedCount
            groupItem.allChecked = checkedCount == itemCount
            groupItems.add(groupItem)
        }
    }
}
