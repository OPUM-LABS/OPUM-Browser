package ch.opumlabs.opumbrowser.list

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.data.DataAlbum
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.data.DataList
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.data.DataSearch
import ch.opumlabs.opumbrowser.data.DataUtil
import ch.opumlabs.opumbrowser.db.DbAlbum
import ch.opumlabs.opumbrowser.db.DbCmp
import ch.opumlabs.opumbrowser.db.DbPdf
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.list.ListScan.ListScanListener
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import java.util.Collections
import ch.opumlabs.opumbrowser.main.FileNames

/** The three file lists (Viewers → Album / PDF / ZIP). Each has its own sort and fold settings ([ListSettings.foldOf]). */
enum class FileKind(
    /** Folder-scan type for [ListScan] and the `EXTRA_TYPE` of the list screen. */
    val scanType: Int,
    val table: String,
    val itemType: Int,
    val iconRes: Int,
) {
    ALBUM(1, "DbAlbum_table", 4, R.drawable.outline_local_library_black_24),
    PDF(2, "DbPdf_table", 5, R.drawable.outline_picture_as_pdf_black_24),
    ZIP(3, "DbCmp_table", 0, R.drawable.outline_folder_zip_black_24);

    /** Set while a scan result is being loaded, so the scan's own reload is skipped once. */
    var scanned: Boolean = false

    fun data(context: Context?): DataList = when (this) {
        ALBUM -> DataAlbum.instance(context)
        PDF -> DataPdf.instance(context)
        ZIP -> DataCmp.instance(context)
    }

    fun db(context: Context?): SQLiteOpenHelper = when (this) {
        ALBUM -> DbAlbum.get(context)
        PDF -> DbPdf.get(context)
        ZIP -> DbCmp.get(context)
    }

    fun addItem(context: Context?, uriItem: UriItem?) = when (this) {
        ALBUM -> DbAlbum.addItem(context, uriItem)
        PDF -> DbPdf.addItem(context, uriItem)
        ZIP -> DbCmp.addItem(context, uriItem)
    }

    fun removePath(context: Context?, path: String?) = when (this) {
        ALBUM -> DbAlbum.removePath(context, path)
        PDF -> DbPdf.removePath(context, path)
        ZIP -> DbCmp.removePath(context, path)
    }

    fun accepts(name: String?): Boolean = when (this) {
        ALBUM -> Compress.isAlbumName(name)
        PDF -> Compress.isPdfName(name)
        ZIP -> Compress.isArchiveName(name)
    }

    /** The file opened last; the list scrolls to it. */
    fun lastPath(): String? = when (this) {
        ALBUM -> PathSettings.albumPath.value
        PDF -> PathSettings.pdfPath.value
        ZIP -> PathSettings.cmpPath.value
    }

    fun scanFolder(): String? = when (this) {
        ALBUM -> PathSettings.scanAlbum.value
        PDF -> PathSettings.scanPdf.value
        ZIP -> PathSettings.scanZip.value
    }

    /** Albums are listed without their extension. */
    fun displayName(name: String?): String? = if (this == ALBUM) FileNames.stripExtension(name) else name

    companion object {
        @JvmStatic
        fun of(type: Int): FileKind = when (type) {
            2 -> PDF
            3 -> ZIP
            else -> ALBUM
        }
    }
}

/** Loads one [FileKind] list: stored rows, scanned files, search results; sorts and groups them into its [DataList]. */
class ListTaskFiles(var context: Context?, var listener: ListTaskListener?, val kind: FileKind) : ListTask() {
    private var loadJob: Job? = null
    private val scope = ownerScope()
    var scanner: ListScan? = null
    var scanOn: Boolean = false
    var deepScan: Boolean = false
    var reloadFlag: Boolean = false
    private var saveJob: Job? = null
    var searching: Boolean = false
    var searchText: String? = null

    private fun scanListener(): ListScanListener {
        return object : ListScanListener {
            override fun onScanned() {
                scanner = null
                context?.let { context ->
                    val data = kind.data(context)
                    val uriItems: ArrayList<UriItem?>? = data.pendingUris
                    data.pendingUris = null
                    if (!kind.scanned) {
                        startLoad(false, true, null, false, uriItems, null)
                    }
                    kind.scanned = false
                    if (!uriItems.isNullOrEmpty()) {
                        // stores the scanned files in their table
                        saveJob?.cancel()
                        saveJob = scope.launch {
                            offMain(context, "ListTaskFiles.save") {
                                for (uriItem in uriItems) {
                                    if (!isActive) break
                                    if (uriItem != null) DataUtil.insertUri(context, uriItem)
                                }
                            }
                        }
                    }
                }
                listener?.onLoading()
            }

            override fun onScanFailed() {
                scanner = null
                context?.let { context ->
                    kind.data(context).pendingUris = null
                }
                listener?.onLoaded()
            }
        }
    }

    /** One load of the list: [run] in the background, then [deliver] (or [onStopped] after a cancel). */
    private class Load(
        private val owner: ListTaskFiles,
        var forceReload: Boolean,
        var checkExists: Boolean,
        var currentPath: String?,
        var findCurrent: Boolean,
        var newUris: ArrayList<UriItem?>?,
        var markedPaths: ArrayList<String?>?,
    ) {
        private var scope: CoroutineScope? = null

        /** True once the load was stopped (the readers stop early). */
        private val stopped: Boolean get() = scope?.isActive != true
        val kind = owner.kind
        val searching = owner.searching
        val searchText = owner.searchText
        val reloadFlag = owner.reloadFlag
        var succeeded: Boolean = false
        var groups: ArrayList<GroupItem?>? = null
        var items: ArrayList<ChildItem?>? = null
        var paths: ArrayList<String?>? = null
        var groupChecked: BooleanArray? = null
        var groupCheckedCounts: IntArray? = null
        var itemChecked: BooleanArray? = null
        var checkedCount: Int = 0
        var selecting: Boolean = false
        var highlightGroups: ArrayList<Int>? = null
        var addedCount: Int = 0
        var lastGroup: Int = -1
        var firstChecked: Int = -1

        init {
            owner.reloadFlag = false
            owner.listener?.onDone()
        }

        /**
         * Builds the list: cached entries (or search results), files found by the last scan, and, when needed, the
         * rows stored in the kind's table; then sorts, groups and selects them and publishes the result to its data.
         */
        fun run(scope: CoroutineScope) {
            this.scope = scope
            succeeded = true
            val ctx = owner.context
            if (stopped) {
                return
            }
            if (this.findCurrent) {
                this.findCurrent = !currentPath.isNullOrEmpty()
            }
            val query = searchText
            val search = searching
            val hasQuery = search && !query.isNullOrEmpty()
            var items = ArrayList<ChildItem?>()
            var paths = ArrayList<String?>()
            this.items = items
            this.paths = paths
            val cached: MutableList<ChildItem?>? = if (search) {
                if (hasQuery) DataSearch.instance(ctx).items else null
            } else {
                kind.data(ctx).items
            }
            var foundCurrent = false
            if (!cached.isNullOrEmpty()) {
                val markedPaths = this.markedPaths
                val markCount = markedPaths?.size ?: 0
                var markSeen = 0
                for (entry in ArrayList(cached)) {
                    val item = entry ?: continue
                    if (stopped) {
                        return
                    }
                    if (checkExists && !MainUri.isFile(ctx, item.path)) {
                        // file is gone: forget it
                        kind.removePath(ctx, item.path)
                        continue
                    }
                    if (this.findCurrent && !foundCurrent && currentPath == item.path) {
                        foundCurrent = true
                    }
                    item.isChecked = false
                    if (markSeen < markCount) {
                        item.isMarked = markedPaths?.contains(item.path) == true
                        if (item.isMarked) {
                            markSeen++
                        }
                    } else {
                        item.isMarked = false
                    }
                    if (!search) {
                        applyFold(item, kind)
                    }
                    items.add(item)
                    paths.add(item.path)
                }
            }
            val newUris = this.newUris
            if (!search && !newUris.isNullOrEmpty()) {
                // newly scanned files that are not in the list yet
                val known = paths.size
                var seen = 0
                val added = ArrayList<String?>()
                for (uri in newUris) {
                    if (stopped) {
                        return
                    }
                    if (uri == null || !kind.accepts(uri.name)) {
                        continue
                    }
                    if (seen < known && paths.contains(uri.uriString)) {
                        seen++
                        continue
                    }
                    val item = toChildItem(uri, kind) ?: continue
                    items.add(item)
                    added.add(item.path)
                    addedCount++
                }
                paths.addAll(added)
            }
            if (stopped) {
                return
            }
            if (!search && (forceReload || items.isEmpty())) {
                foundCurrent = loadStored(ctx, foundCurrent, items, paths)
                if (stopped) {
                    return
                }
            }
            if (this.findCurrent && !foundCurrent) {
                // the current file is not known yet: add it
                MainUri.createIn(ctx, currentPath, null)?.let { uri ->
                    kind.addItem(ctx, uri)
                    items.add(toChildItem(uri, kind))
                }
            }
            val groups = ArrayList<GroupItem?>()
            this.groups = groups
            paths = ArrayList()
            this.paths = paths
            val grouped = !search && ListSettings.foldOf(kind).value != 0
            if (grouped) {
                groups.add(GroupItem())
            }
            if (hasQuery && items.isNotEmpty()) {
                val filtered = ArrayList<ChildItem?>()
                for (item in items) {
                    if (stopped) {
                        return
                    }
                    val name = item?.name
                    if (!name.isNullOrEmpty() && name.lowercase().contains(query)) {
                        filtered.add(item)
                    }
                }
                items = filtered
                this.items = items
            }
            if (items.isNotEmpty()) {
                if (!search) {
                    try {
                        Collections.sort(
                            items,
                            MainUtil.childComparator(ListSettings.foldOf(kind).value, ListSettings.itemOf(kind).value, ListSettings.rvseOf(kind).value),
                        )
                    } catch (e: Exception) {
                        AppLog.skipped("ListTaskFiles.Load", e)
                    }
                }
                var total = 0
                if (selecting) {
                    total = items.size
                    this.itemChecked = BooleanArray(total)
                }
                var findCurrent = false
                if (!reloadFlag) {
                    if (currentPath == null) {
                        currentPath = kind.lastPath()
                    }
                    findCurrent = !currentPath.isNullOrEmpty()
                }
                var groupCount = 0
                var groupSelected = 0
                var index = 0
                var groupName: String? = null
                var groupKey: String? = null
                val itemChecked = this.itemChecked
                for (item in items) {
                    if (stopped) {
                        return
                    }
                    if (item == null) {
                        continue
                    }
                    paths.add(item.path)
                    if (grouped) {
                        if (!groupKey.isNullOrEmpty() && groupKey != item.groupKey) {
                            addGroup(groups, groupName, groupCount, groupSelected)
                            groupCount = 0
                            groupSelected = 0
                        }
                        groupKey = item.groupKey
                        groupName = item.dirName
                        groupCount++
                        item.groupIndex = groups.size
                    } else {
                        item.groupIndex = 0
                    }
                    item.position = index
                    if (findCurrent && item.path == currentPath) {
                        findCurrent = false
                    }
                    if (item.isChecked && itemChecked != null && item.position < total) {
                        itemChecked[item.position] = true
                        checkedCount++
                        groupSelected++
                    }
                    if (item.isMarked) {
                        if (lastGroup != item.groupIndex) {
                            lastGroup = item.groupIndex
                            val highlightGroups = this.highlightGroups ?: ArrayList<Int>().also { this.highlightGroups = it }
                            if (!highlightGroups.contains(item.groupIndex)) {
                                highlightGroups.add(item.groupIndex)
                            }
                        }
                        if (firstChecked == -1) {
                            firstChecked = item.position
                        }
                    }
                    index++
                    item.lowerName = null
                    item.sortExt = null
                    item.groupKey = null
                    item.sortName = null
                }
                if (!groupName.isNullOrEmpty()) {
                    addGroup(groups, groupName, groupCount, groupSelected)
                }
            }
            if (!grouped) {
                val all = GroupItem()
                all.itemCount = items.size
                all.checkedCount = checkedCount
                all.allChecked = checkedCount == items.size
                groups.add(all)
            }
            if (selecting && groups.isNotEmpty()) {
                val size = groups.size
                val groupChecked = BooleanArray(size)
                val groupCheckedCounts = IntArray(size)
                this.groupChecked = groupChecked
                this.groupCheckedCounts = groupCheckedCounts
                for (group in groups) {
                    if (stopped) {
                        return
                    }
                    if (group == null) continue
                    groupChecked[group.groupPos] = group.allChecked
                    groupCheckedCounts[group.groupPos] = group.checkedCount
                }
            }
            val data = kind.data(ctx)
            data.items = items
            data.paths = paths
        }

        /** Adds the stored rows that are not listed yet; returns the updated "current file found" flag. */
        fun loadStored(ctx: Context?, foundCurrent: Boolean, items: ArrayList<ChildItem?>, paths: ArrayList<String?>): Boolean {
            var foundCurrent = foundCurrent
            var cursor: Cursor? = null
            try {
                cursor = query(kind.db(ctx).writableDatabase, kind.table, null, null, null, null)
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colDir = cursor.getColumnIndex("_dir")
                    val colDname = cursor.getColumnIndex("_dname")
                    val colPath = cursor.getColumnIndex("_path")
                    val colName = cursor.getColumnIndex("_name")
                    val colTime = cursor.getColumnIndex("_time")
                    val colSize = cursor.getColumnIndex("_size")
                    val colIcon = cursor.getColumnIndex("_icon")
                    val colCount = cursor.getColumnIndex("_count")
                    val colIndex = cursor.getColumnIndex("_index")
                    val colPage = cursor.getColumnIndex("_page")
                    val known = if (forceReload) paths.size else 0
                    var seen = 0
                    do {
                        val name = cursor.getString(colName)
                        if (!kind.accepts(name)) {
                            continue
                        }
                        val path = cursor.getString(colPath)
                        if (path.isNullOrEmpty()) {
                            continue
                        }
                        if (seen < known && paths.contains(path)) {
                            seen++
                            continue
                        }
                        if (findCurrent && !foundCurrent && currentPath == path) {
                            foundCurrent = true
                        }
                        val item = newItem(kind, name)
                        item.dir = cursor.getString(colDir)
                        item.dirName = cursor.getString(colDname)
                        item.path = path
                        item.id = cursor.getLong(colId)
                        if (colIcon != -1) {
                            item.filePath = cursor.getString(colIcon)
                        }
                        item.count = cursor.getLong(colCount).toInt()
                        item.index = cursor.getLong(colIndex).toInt()
                        item.page = cursor.getInt(colPage)
                        item.time = cursor.getLong(colTime)
                        item.size = cursor.getLong(colSize)
                        applyFold(item, kind)
                        items.add(item)
                    } while (!stopped && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListTaskFiles.loadStored", e)
            }
            cursor?.close()
            return foundCurrent
        }

        /** A stopped load that had started ends with onStart. */
        fun onStopped() {
            if (succeeded) {
                owner.listener?.onStart()
            }
        }

        fun deliver() {
            if (owner.scanOn) {
                owner.refresh(owner.deepScan)
            }
            owner.listener?.let { listener ->
                val config = ListTaskConfig()
                config.groups = groups
                config.items = items
                config.markedIndex = firstChecked
                config.addedCount = addedCount
                listener.onConfig(config)
            }
        }
    }

    override fun cancel() {
        loadJob?.cancel()
        loadJob = null
        scanner?.cancel()
        scanner = null
    }

    override fun isAlbum(): Boolean = true

    override fun hasThumbs(): Boolean = true

    override fun isBusy(): Boolean {
        return scanOn || scanner != null
    }

    override fun refresh(deepScan: Boolean) {
        scanOn = false
        this.deepScan = false
        kind.scanned = false
        if (loadJob.running) {
            scanOn = true
            return
        }
        scanner?.cancel()
        val scanner = ListScan(context, kind.scanType, deepScan, scanListener())
        this.scanner = scanner
        scanner.start()
    }

    override fun loadPaths(paths: ArrayList<String?>?, checkExists: Boolean) {
        startLoad(false, checkExists, null, false, null, paths)
    }

    override fun load(scan: Boolean, deepScan: Boolean, reload: Boolean) {
        scanOn = scan && !kind.scanFolder().isNullOrEmpty()
        this.deepScan = deepScan
        reloadFlag = reload
        startLoad(true, false, null, false, null, null)
    }

    override fun search(query: String?) {
        cancel()
        scanOn = false
        deepScan = false
        reloadFlag = true
        searching = true
        searchText = query
        launchLoad(Load(this, false, false, null, false, null, null))
    }

    override fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
        startLoad(force, false, path, findCurrent, null, null)
    }

    override fun endSearch() {
        searching = false
        searchText = null
    }

    fun startLoad(
        force: Boolean,
        checkExists: Boolean,
        path: String?,
        findCurrent: Boolean,
        newUris: ArrayList<UriItem?>?,
        markedPaths: ArrayList<String?>?,
    ) {
        kind.scanned = false
        cancel()
        launchLoad(Load(this, force, checkExists, path, findCurrent, newUris, markedPaths))
    }

    private fun launchLoad(load: Load) {
        loadJob = scope.launch {
            try {
                offMain(context, "ListTaskFiles.load") { load.run(this) }
            } catch (e: CancellationException) {
                load.onStopped()
                throw e
            }
            load.deliver()
        }
    }

    companion object {
        /** A row of [kind] named [name], with its type, icon and (ZIP, grouped by type) extension badge. */
        private fun newItem(kind: FileKind, name: String?): ChildItem {
            val item = ChildItem()
            item.name = kind.displayName(name)
            item.itemType = kind.itemType
            item.iconColor = MainConst.ICON_LIGHT
            item.iconRes = kind.iconRes
            if (kind == FileKind.ZIP && ListSettings.zipFold.value == 4) {
                item.badge = FileNames.upperExtOf(name)
            }
            return item
        }

        @JvmStatic
        fun toChildItem(uriItem: UriItem?, kind: FileKind): ChildItem? {
            if (uriItem == null) {
                return null
            }
            val item = newItem(kind, uriItem.name)
            item.dir = uriItem.dirPath
            item.dirName = uriItem.dirName
            item.path = uriItem.uriString
            item.time = uriItem.time
            item.size = uriItem.size
            applyFold(item, kind)
            return item
        }

        /**
         * Sets the sort keys: fold 1 groups by folder; fold 4 groups ZIP files by extension. ZIP names sort without
         * their extension (extension second); album and PDF names sort as shown.
         */
        @JvmStatic
        fun applyFold(item: ChildItem, kind: FileKind) {
            val fold = ListSettings.foldOf(kind).value
            if (fold == 1) {
                item.groupKey = item.dir
                item.sortName = item.dirName?.lowercase()
            } else if (fold == 4 && kind == FileKind.ZIP) {
                if (item.badge.isNullOrEmpty()) {
                    item.badge = FileNames.upperExtOf(item.name)
                }
                item.groupKey = item.badge
                item.sortName = item.badge?.lowercase()
            }
            val name = item.name
            if (name.isNullOrEmpty()) {
                return
            }
            val lowerCase = name.lowercase()
            val dotIndex = if (kind == FileKind.ZIP) lowerCase.lastIndexOf('.') else -1
            if (dotIndex != -1) {
                item.lowerName = lowerCase.substring(0, dotIndex)
                item.sortExt = lowerCase.substring(dotIndex + 1)
            } else {
                item.lowerName = lowerCase
                item.sortExt = null
            }
        }

        @JvmStatic
        fun addGroup(groups: ArrayList<GroupItem?>, title: String?, itemCount: Int, checkedCount: Int) {
            val groupItem = GroupItem()
            groupItem.groupPos = groups.size
            groupItem.title = title
            groupItem.itemCount = itemCount
            groupItem.checkedCount = checkedCount
            groupItem.allChecked = checkedCount == itemCount
            groups.add(groupItem)
        }
    }
}
