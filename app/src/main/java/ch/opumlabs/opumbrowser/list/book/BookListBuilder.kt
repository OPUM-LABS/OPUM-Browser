package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.main.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import ch.opumlabs.opumbrowser.data.book.DataBookList
import ch.opumlabs.opumbrowser.data.book.DataBookSearch
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskListener
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem
import ch.opumlabs.opumbrowser.R
import java.util.Collections
import java.util.function.BiConsumer
import java.util.function.BooleanSupplier
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier

/**
 * Shared loader behind the simple book lists (ad/popup/link/... site lists, permissions, filters,
 * user rules, scripts, albums, PDFs, archives). The lists only differ in the cache, the table reader and the sort/group preferences, which are
 * passed in as a [Spec].
 * 
 * 
 * Flow: take the in-memory cache (or, outside search, read the table when the cache is empty),
 * mark selected rows, filter by the search query, sort, split into groups and build the
 * selection arrays, then store the result back into the cache.
 */
class BookListBuilder(
    private val scope: CoroutineScope,
    val context: Context?,
    private val search: Boolean,
    private val query: String?,
    /** Path to highlight (just added/edited entry), or null.  */
    val highlight: String?,
    private val spec: Spec
) {
    /** What differs between the lists.  */
    class Spec
    /**
     * @param cache      the list's in-memory cache
     * @param rows       reads the whole table, calling [.add] per row
     * @param prepare    sets the item's group / sort keys
     * @param comparator sort order from the list's preferences
     * @param grouped    whether the list is grouped (sort-by-domain mode)
     */(
        val cache: Function<Context?, DataBookList>,
        val rows: BiConsumer<Context?, BookListBuilder>,
        val prepare: Consumer<ChildItem>,
        val comparator: Supplier<Comparator<ChildItem?>?>,
        val grouped: BooleanSupplier
    ) {
        var matchDomain: Boolean = false

        /** Search also matches the item's domain label, not just its title.  */
        fun matchDomain(): Spec {
            this.matchDomain = true
            return this
        }
    }

    /** True until the highlighted row has been found.  */
    var highlightPending: Boolean = false

    // results, copied into the list task's own fields
    var groups: ArrayList<GroupItem?>? = null
    var items: ArrayList<ChildItem?>? = null
    var ids: ArrayList<Long>? = null
    var groupChecked: BooleanArray? = null
    var groupCheckedCounts: IntArray? = null
    var itemChecked: BooleanArray? = null
    var checkedCount: Int = 0
    var selecting: Boolean = false
    var highlightGroups: ArrayList<Int>? = null
    var highlightGroup: Int = -1
    var highlightIndex: Int = -1

    init {
        this.highlightPending = !highlight.isNullOrEmpty()
    }

    /** True once the load was cancelled (row readers stop early). */
    fun cancelled(): Boolean = !scope.isActive

    /** Adds a row read from the table.  */
    fun add(item: ChildItem?) {
        if (item != null) {
            spec.prepare.accept(item)
        }
        items?.add(item)
    }

    /** Flags `item` as the highlighted row if it is the requested path (case-insensitive, first match).  */
    fun checkHighlight(item: ChildItem) {
        if (highlightPending && highlight.equals(item.path, ignoreCase = true)) {
            highlightPending = false
            item.isMarked = true
        }
    }

    /** Runs the load. Returns false when cancelled (results are then incomplete).  */
    fun build(listener: ListTaskListener?): Boolean {
        val hasQuery = search && !query.isNullOrEmpty()
        var items = ArrayList<ChildItem?>()
        this.items = items
        val cached: MutableList<ChildItem?>? =
            if (search) (if (hasQuery) DataBookSearch.instance(context).items else null) else spec.cache.apply(
                context
            ).items
        if (!cached.isNullOrEmpty()) {
            for (item in ArrayList(cached)) {
                if (cancelled()) {
                    return false
                }
                if (item == null) continue
                item.isChecked = false
                item.isMarked = false
                if (!search) {
                    spec.prepare.accept(item)
                }
                items.add(item)
            }
        }
        if (cancelled()) {
            return false
        }
        if (!search && items.isEmpty()) {
            spec.rows.accept(context, this)
            if (cancelled()) {
                return false
            }
        }
        val groupList = ArrayList<GroupItem?>()
        groups = groupList
        ids = ArrayList()
        val grouped = !search && spec.grouped.asBoolean
        if (grouped) {
            val top = GroupItem()
            groups?.add(top)
        }
        if (hasQuery && items.isNotEmpty()) {
            val filtered: ArrayList<ChildItem?> = ArrayList()
            for (entry in items) {
                if (cancelled()) {
                    return false
                }
                val item = entry as ChildItem
                if (contains(item.name) || (spec.matchDomain && contains(item.subText))) {
                    filtered.add(item)
                }
            }
            items = filtered
            this.items = items
        }
        if (items.isNotEmpty() && !assign(grouped)) {
            return false
        }
        if (!grouped) {
            val all = GroupItem()
            all.itemCount = items.size
            all.checkedCount = checkedCount
            all.allChecked = checkedCount == items.size
            groups?.add(all)
        }
        if (selecting && !groupList.isEmpty()) {
            val checkedArr = BooleanArray(groupList.size)
            val countArr = IntArray(groupList.size)
            groupChecked = checkedArr
            groupCheckedCounts = countArr
            for (entry in groupList) {
                if (cancelled()) {
                    return false
                }
                val group = entry as GroupItem
                checkedArr[group.groupPos] = group.allChecked
                countArr[group.groupPos] = group.checkedCount
            }
        }
        val cache = spec.cache.apply(context)
        cache.items = this.items
        cache.itemIds = ids
        return true
    }

    private fun contains(path: String?): Boolean {
        val q = query ?: return false
        return !path.isNullOrEmpty() && path.lowercase().contains(q)
    }

    /** Sorts, then assigns group/position indexes, selection and highlight state to each item.  */
    private fun assign(grouped: Boolean): Boolean {
        val items = this.items ?: return false
        val groupList = this.groups ?: return false
        if (!search) {
            try {
                Collections.sort(items, spec.comparator.get())
            } catch (e: Exception) {
                AppLog.skipped("BookListBuilder.assign", e)
            }
        }
        var selectable = 0
        if (selecting) {
            selectable = items.size
            itemChecked = BooleanArray(selectable)
        }
        var groupKey: String? = null
        var groupSize = 0
        var groupChecked = 0
        var inGroup = 0
        var index = 0
        for (entry in items) {
            if (cancelled()) {
                return false
            }
            val item = entry
            if (item == null) {
                continue
            }
            ids?.add(item.id)
            var group = 0
            if (grouped) {
                if (!groupKey.isNullOrEmpty() && groupKey != item.groupKey) {
                    Companion.addGroup(groupList, groupKey, groupSize, groupChecked, index)
                    groupSize = 0
                    groupChecked = 0
                    inGroup = 0
                }
                groupKey = item.groupKey
                groupSize++
                group = groupList.size
            }
            item.groupIndex = group
            item.position = index
            if (item.isChecked && itemChecked != null && index < selectable) {
                itemChecked?.set(index, true)
                checkedCount++
                groupChecked++
            }
            if (item.isMarked) {
                if (highlightGroup != group) {
                    highlightGroup = group
                    val highlighted = highlightGroups ?: ArrayList<Int>().also { highlightGroups = it }
                    if (!highlighted.contains(item.groupIndex)) {
                        highlighted.add(item.groupIndex)
                    }
                }
                if (highlightIndex == -1) {
                    highlightIndex = item.position
                }
            }
            inGroup++
            index++
            item.lowerName = null
            item.sortExt = null
            item.groupKey = null
            item.sortName = null
        }
        if (!groupKey.isNullOrEmpty()) {
            Companion.addGroup(groupList, groupKey, groupSize, groupChecked, index)
        }
        return true
    }

    companion object {
        /** Closes a group of `size` items ending before `end`.  */
        @JvmStatic
        fun addGroup(groups: ArrayList<GroupItem?>, title: String?, size: Int, checked: Int, end: Int) {
            val group = GroupItem()
            group.groupPos = groups.size
            group.title = title
            group.itemCount = size
            group.checkedCount = checked
            group.allChecked = checked == size
            groups.add(group)
        }

        // ---- row helpers ----
        /** A site-list row with the common display defaults.  */
        @JvmStatic
        fun siteItem(id: Long, path: String?, time: Long): ChildItem {
            val item = ChildItem()
            item.id = id
            item.path = path
            item.name = path
            item.time = time
            item.itemType = 0
            item.iconColor = MainConst.ICON_LIGHT
            item.iconRes = R.drawable.outline_public_black_24
            return item
        }
    }
}
