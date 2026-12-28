package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.list.FileType
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.DataUtil
import ch.opumlabs.opumbrowser.data.book.DataBookDown
import ch.opumlabs.opumbrowser.data.book.DataBookSearch
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.list.ListTask
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.util.Collections
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.FileNames

class ListBookDown : ListTask() {
    var appContext: Context? = null
    var taskListener: ListTaskListener? = null
    private var loadJob: Job? = null
    private val scope = ownerScope()
    var searching: Boolean = false
    var searchText: String? = null

    /** One load of the list: [run] in the background, then [deliver] (or [onStopped] after a cancel). */
    private class Load(private val listBookDown: ListBookDown, forceReload: Boolean) {
        private var scope: CoroutineScope? = null

        /** True once the load was cancelled (the row readers stop early). */
        private val stopped: Boolean get() = scope?.isActive != true
        var succeeded: Boolean = false
        var forceReload: Boolean = false
        var highlightPath: String? = null
        var findByPath: Boolean = false
        var groups: ArrayList<GroupItem?>? = null
        var items: ArrayList<ChildItem?>? = null
        var ids: ArrayList<Long>? = null
        var groupChecked: BooleanArray? = null
        var groupCheckedCounts: IntArray? = null
        var itemChecked: BooleanArray? = null
        var checkedCount: Int = 0
        var selecting: Boolean = false
        var searching: Boolean = false
        var searchText: String? = null

        init {
            this.forceReload = forceReload
            this.searching = listBookDown.searching
            this.searchText = listBookDown.searchText
            this.highlightPath = null
            this.findByPath = false
            listBookDown.taskListener?.onDone()
        }

        fun run(scope: CoroutineScope) {
            this.scope = scope
            succeeded = true
            val owner = listBookDown
            val context = owner.appContext
            val query = searchText
            val search = searching
            val hasQuery = search && !query.isNullOrEmpty()
            var items = ArrayList<ChildItem?>()
            this.items = items
            val minTime = if (SyncSettings.secretMode.value && SecretSettings.secretDown.value > 0) SecretSettings.secretDown.value else 0
            // Secret mode without a secret session shows nothing.
            val hidden = SyncSettings.secretMode.value && SecretSettings.secretDown.value == 0L

            if (search) {
                if (hasQuery) {
                    var all: MutableList<ChildItem?>? = DataBookSearch.instance(context).items
                    // With the "all types" filter the list view seeds this cache from the download list;
                    // with a type filter it is cleared and everything is read again here.
                    if (ListSettings.bookDownType.value != 0 && (all.isNullOrEmpty())) {
                        all = null
                        if (context != null && !hidden) {
                            all = ArrayList()
                            loadDownloads(context, minTime, false, all) { stopped }
                            if (stopped) {
                                return
                            }
                            loadPages(context, minTime, false, all) { stopped }
                        }
                        if (stopped) {
                            return
                        }
                        val cache = DataBookSearch.instance(context)
                        cache.items = all
                        cache.itemIds = null
                    }
                    if (!all.isNullOrEmpty()) {
                        for (entry in ArrayList(all)) {
                            if (stopped) {
                                return
                            }
                            val item = entry as ChildItem
                            if (item.time >= minTime) {
                                item.isChecked = false
                                items.add(item)
                            }
                        }
                    }
                    if (stopped) {
                        return
                    }
                }
            } else {
                if (!forceReload && !hidden) {
                    val cached: MutableList<ChildItem?>? = DataBookDown.instance(context).items
                    if (!cached.isNullOrEmpty()) {
                        for (item in ArrayList(cached)) {
                            if (stopped) {
                                return
                            }
                            if (item == null || item.time < minTime) {
                                continue
                            }
                            item.isChecked = false
                            applyFold(item)
                            items.add(item)
                        }
                    }
                    if (stopped) {
                        return
                    }
                }
                if (forceReload || items.isEmpty()) {
                    if (!hidden) {
                        loadDownloads(context, minTime, true, items) { stopped }
                        if (stopped) {
                            return
                        }
                    }
                    if ((ListSettings.bookDownType.value == 0 || ListSettings.bookDownType.value == 8) && !hidden) {
                        loadPages(context, minTime, true, items) { stopped }
                    }
                    if (stopped) {
                        return
                    }
                }
            }

            val groupList = ArrayList<GroupItem?>()
            groups = groupList
            ids = ArrayList()
            val grouped = !search && ListSettings.bookDownFold.value != 0
            if (grouped) {
                // Slot 0 is reserved; section headers start at index 1.
                val first = GroupItem()
                groups?.add(first)
            }
            if (hasQuery && items.isNotEmpty()) {
                val found: ArrayList<ChildItem?> = ArrayList()
                for (entry in items) {
                    if (stopped) {
                        return
                    }
                    val item = entry as ChildItem
                    val name = item.name
                    if (!name.isNullOrEmpty() && name.lowercase().contains(query)) {
                        found.add(item)
                    }
                }
                items = found
                this.items = items
            }
            if (items.isNotEmpty()) {
                if (!search) {
                    try {
                        Collections.sort<ChildItem?>(
                            this.items.orEmpty(),
                            MainUtil.childComparator(ListSettings.bookDownFold.value, ListSettings.bookDownItem.value, ListSettings.bookDownRvse.value)
                        )
                    } catch (e: Exception) {
                        AppLog.skipped("ListBookDown.Load", e)
                    }
                }
                var checkSize = 0
                if (selecting) {
                    checkSize = items.size
                    itemChecked = BooleanArray(checkSize)
                }
                var groupType = -1
                var groupStatus = -1
                var groupName: String? = null
                var groupKey: String? = null
                var groupCount = 0
                var groupChecked = 0
                var indexInGroup = 0
                var pos = 0
                for (entry in items) {
                    if (stopped) {
                        return
                    }
                    val item = entry
                    if (item == null) {
                        continue
                    }
                    // Saved pages share the id space with downloads; they are stored negated.
                    ids?.add(if (item.listType == FileType.SAVED_PAGE) -item.id else item.id)
                    if (grouped) {
                        if (!groupKey.isNullOrEmpty() && groupKey != item.groupKey) {
                            addGroup(
                                groups,
                                owner.groupTitle(groupType, groupStatus, groupName),
                                groupCount,
                                groupChecked,
                                pos
                            )
                            groupCount = 0
                            groupChecked = 0
                            indexInGroup = 0
                        }
                        groupKey = item.groupKey
                        groupName = item.dirName
                        groupType = if (item.listType == FileType.PDF) FileType.DOCUMENT else item.listType
                        groupStatus = item.status
                        groupCount++
                        item.groupIndex = groupList.size
                    } else {
                        item.groupIndex = 0
                    }
                    item.position = pos
                    if (item.isChecked && itemChecked != null && item.position < checkSize) {
                        itemChecked?.set(item.position, true)
                        checkedCount++
                        groupChecked++
                    }
                    indexInGroup++
                    pos++
                    item.lowerName = null
                    item.sortExt = null
                    item.groupKey = null
                    item.sortName = null
                }
                if (!groupName.isNullOrEmpty()) {
                    addGroup(
                        groups,
                        owner.groupTitle(groupType, groupStatus, groupName),
                        groupCount,
                        groupChecked,
                        pos
                    )
                }
            }
            if (!grouped) {
                val group = GroupItem()
                group.itemCount = items.size
                group.checkedCount = checkedCount
                group.allChecked = checkedCount == group.itemCount
                groups?.add(group)
            }
            if (selecting && !groupList.isEmpty()) {
                val size = groupList.size
                val checkedArr = BooleanArray(size)
                val countArr = IntArray(size)
                this.groupChecked = checkedArr
                groupCheckedCounts = countArr
                for (entry in groupList) {
                    if (stopped) {
                        return
                    }
                    val group = entry as GroupItem
                    checkedArr[group.groupPos] = group.allChecked
                    countArr[group.groupPos] = group.checkedCount
                }
            }
            val cache = DataBookDown.instance(context)
            cache.items = this.items
            cache.itemIds = ids as MutableList<Long>?
        }

        /** A cancelled load that had started ends with onStart. */
        fun onStopped() {
            if (succeeded) listBookDown.taskListener?.onStart()
        }

        fun deliver() {
            listBookDown.taskListener?.let { listTaskListener ->
                val listTaskConfig = ListTaskConfig()
                if (!SyncSettings.secretMode.value || SecretSettings.secretDown.value != 0L) {
                    listTaskConfig.groups = groups
                    listTaskConfig.items = items
                    listTaskConfig.markedIndex = -1
                }
                listTaskListener.onConfig(listTaskConfig)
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
                offMain(appContext, "ListBookDown.load") { load.run(this) }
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
        startLoad(Load(this, true))
    }

    override fun search(query: String?) {
        cancel()
        searching = true
        searchText = query
        startLoad(Load(this, true))
    }


    override fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
        cancel()
        startLoad(Load(this, force))
    }

    override fun endSearch() {
        searching = false
        searchText = null
    }

    fun groupTitle(groupType: Int, groupStatus: Int, groupName: String?): String? {
        val context = appContext
        if (groupStatus == 1 || groupStatus == 2 || groupStatus == 4) {
            return if (context == null) "Download" else context.getString(R.string.download)
        }
        if (ListSettings.bookDownFold.value != 3) {
            return groupName
        }
        val length = MainConst.downFilterValues.size
        var last = length - 1
        for (index in 0..<length) {
            if (groupType == MainConst.downFilterValues[index]) {
                last = index
                break
            }
        }
        val filterNames = MainConst.downFilterNames
        return context?.getString(filterNames[last % filterNames.size])
    }

    companion object {
        /**
         * Whether a download called [name], stored as [type], belongs under the filter chip [filter] (0 = all). Albums
         * and archives are stored as "others", so they are told by their name.
         */
        fun fits(filter: Int, type: Int, name: String?): Boolean {
            if (filter == 0) return true
            val kind = if (type == FileType.OTHER) DataUtil.fileKind(name) else 0
            return filter == if (kind == FileType.ALBUM || kind == FileType.ARCHIVE) kind else type
        }

        /** An album or ZIP file the app made: its own path stands where a download has its address. */
        fun isMade(item: ChildItem): Boolean = !item.path.isNullOrEmpty() && item.path == item.url

        /**
         * Reads DbBookDown rows of the current (normal / secret) mode newer than `minTime`.
         * In list mode rows are filtered by the type filter and get their sort keys. [stopped] ends the read early.
         */
        fun loadDownloads(
            context: Context?,
            minTime: Long,
            listMode: Boolean,
            out: MutableList<ChildItem?>,
            stopped: () -> Boolean = { false },
        ) {
            var previous: MutableList<ChildItem?>? = null
            var previousLoaded = false
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookDown.get(context).writableDatabase,
                    "DbBookDown_table",
                    null,
                    "_secret=? AND _time>?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey(), minTime.toString()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colStatus = cursor.getColumnIndex("_status")
                    val colType = cursor.getColumnIndex("_type")
                    val colUrl = cursor.getColumnIndex("_url")
                    val colRsv = cursor.getColumnIndex("_rsv1")
                    val colCheck = cursor.getColumnIndex("_rsv2")
                    val colDir = cursor.getColumnIndex("_dir")
                    val colDname = cursor.getColumnIndex("_dname")
                    val colPath = cursor.getColumnIndex("_path")
                    val colName = cursor.getColumnIndex("_name")
                    val colSize = cursor.getColumnIndex("_size")
                    val colRead = cursor.getColumnIndex("_read")
                    val colTime = cursor.getColumnIndex("_time")
                    val colFast = cursor.getColumnIndex("_fast")
                    val rsv4Col = cursor.getColumnIndex("_rsv4")
                    do {
                        val path = cursor.getString(colPath)
                        if (path.isNullOrEmpty()) {
                            continue
                        }
                        var name = cursor.getString(colName)
                        if (name.isNullOrEmpty()) {
                            name = FileNames.parentPathOf(context, path)
                        }
                        var type = cursor.getInt(colType)
                        if (type == 0) {
                            type = FileNames.archiveIconFor(name)
                        }
                        if (listMode && !fits(ListSettings.bookDownType.value, type, name)) {
                            continue
                        }
                        val item = ChildItem()
                        item.listType = type
                        item.id = cursor.getLong(colId)
                        item.status = cursor.getInt(colStatus)
                        item.url = cursor.getString(colUrl)
                        item.referer = cursor.getString(colRsv)
                        item.check = cursor.getString(colCheck)
                        item.dir = cursor.getString(colDir)
                        item.dirName = cursor.getString(colDname)
                        item.path = path
                        item.name = name
                        item.time = cursor.getLong(colTime)
                        item.size = cursor.getLong(colSize)
                        item.readSize = cursor.getLong(colRead)
                        if (item.listType == FileType.VIDEO) {
                            item.blockPerms = cursor.getInt(colFast)
                        }
                        if (item.status == DownStatus.RUNNING) {
                            // Still downloading: take size / progress from the in-memory list.
                            if (item.size == 0L) {
                                if (!previousLoaded) {
                                    previous = DataBookDown.instance(context).items
                                    previousLoaded = true
                                }
                                if (previous != null) {
                                    for (old in previous) {
                                        if (old != null && old.id == item.id) {
                                            item.size = old.size
                                            item.readSize = old.readSize
                                            break
                                        }
                                    }
                                }
                            }
                        } else if (item.status == DownStatus.DONE || item.status == DownStatus.FAILED || item.status == DownStatus.INVALID) {
                            if (item.size == 0L) {
                                item.size = FileNames.fileSizeOf(context, item.path)
                            }
                        } else if (item.status == DownStatus.PAUSED) {
                            item.isSecret = cursor.getInt(rsv4Col) == 1
                        }
                        MainUtil.classifyChildIfNeeded(item)
                        if (listMode) {
                            applyFold(item)
                        }
                        out.add(item)
                    } while (!stopped() && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookDown.loadDownloads", e)
            }
            cursor?.close()
        }

        /** Reads saved web pages (DbBookPage); they appear in the list as type 8, status "done".  */
        fun loadPages(context: Context?, minTime: Long, listMode: Boolean, out: MutableList<ChildItem?>, stopped: () -> Boolean = { false }) {
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookPage.get(context).writableDatabase,
                    "DbBookPage_table",
                    null,
                    "_secret=? AND _time>?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey(), minTime.toString()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colDir = cursor.getColumnIndex("_dir")
                    val colDname = cursor.getColumnIndex("_dname")
                    val colPath = cursor.getColumnIndex("_path")
                    val colName = cursor.getColumnIndex("_name")
                    val colUrl = cursor.getColumnIndex("_url")
                    val colTime = cursor.getColumnIndex("_time")
                    val colSize = cursor.getColumnIndex("_size")
                    do {
                        val path = cursor.getString(colPath)
                        if (path.isNullOrEmpty()) {
                            continue
                        }
                        var name = cursor.getString(colName)
                        if (name.isNullOrEmpty()) {
                            name = FileNames.parentPathOf(context, path)
                        }
                        val item = ChildItem()
                        item.listType = FileType.SAVED_PAGE
                        item.id = cursor.getLong(colId)
                        item.status = DownStatus.DONE
                        item.dir = cursor.getString(colDir)
                        item.dirName = cursor.getString(colDname)
                        item.path = path
                        item.name = FileNames.stripExtension(name)
                        item.url = cursor.getString(colUrl)
                        item.filePath = UrlUtil.pageUrlOrNull(path)
                        item.time = cursor.getLong(colTime)
                        item.size = cursor.getLong(colSize)
                        item.itemType = 11
                        item.iconColor = MainConst.ICON_LIGHT
                        item.iconRes = R.drawable.outline_public_black_24
                        if (listMode) {
                            applyFold(item)
                        }
                        out.add(item)
                    } while (!stopped() && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookDown.loadPages", e)
            }
            cursor?.close()
        }

        @JvmStatic
        fun applyFold(childItem: ChildItem) {
            val groupKey: String?
            val fold = ListSettings.bookDownFold.value
            if (fold != 0) {
                val status = childItem.status
                if (status == DownStatus.RUNNING || status == DownStatus.PAUSED || status == DownStatus.FAILED) {
                    childItem.groupKey = "43"
                    childItem.sortName = "43"
                } else if (fold == 1) {
                    childItem.groupKey = childItem.dir
                    val dirName = childItem.dirName
                    childItem.sortName = dirName
                    if (!dirName.isNullOrEmpty()) {
                        childItem.sortName = dirName.lowercase()
                    }
                } else if (fold == 3) {
                    val listType = childItem.listType
                    if (listType == FileType.PDF) {
                        groupKey = "7"
                        childItem.groupKey = "7"
                    } else {
                        groupKey = listType.toString()
                        childItem.groupKey = groupKey
                    }
                    childItem.sortName = groupKey
                }
            }
            val name = childItem.name
            if (ListSettings.bookDownItem.value != 0 || name.isNullOrEmpty()) {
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
