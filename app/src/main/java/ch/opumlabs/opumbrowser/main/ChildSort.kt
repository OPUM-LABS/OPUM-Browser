package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.TextFormat.compareLongs
import ch.opumlabs.opumbrowser.main.TextFormat.compareStrings
import ch.opumlabs.opumbrowser.main.TextFormat.compareStringsIgnoreCase

// Sort orders for file and folder rows (date, type, name, size, time, user order).

/**
 * The frame every sort order of the file and folder rows shares: running downloads first, then paused ones, failed
 * ones last, and folders on top when that setting is on; in between the rows go by their group ([sortType] 1 or 2:
 * name, then group key) and then by the order's own keys ([byKeys]). Rows of the same running / paused / failed kind
 * go by [sameStatus], two folders by [folders]. (Five near copies of this until the 2026-12-10 clean-up.)
 */
abstract class ChildSortOrder(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    /** Two rows in the normal state, after the group keys. */
    protected abstract fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int

    /** Two running, two paused or two failed rows: by name, then time. */
    protected open fun sameStatus(a: ChildItem, b: ChildItem, r: Boolean): Int = nameThenTime(a, b, r)

    /** Two folders (folders on top): by name, path, time. */
    protected open fun folders(a: ChildItem, b: ChildItem, r: Boolean): Int = namePathTime(a, b, r)

    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        if (first == null) {
            if (second == null) return 0
            return 1
        }
        if (second == null) return -1
        val r = reversed
        if ((!first.isDir && !second.isDir) || !ListSettings.bookWebFtop.value) {
            val statusNow = first.status
            val status = if (statusNow == DownStatus.RUNNING) 0 else second.status
            if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                if (second.status != DownStatus.RUNNING) return -1
                if (statusNow == DownStatus.RUNNING) return sameStatus(first, second, r)
            } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                if (status != DownStatus.PAUSED) return -1
                if (statusNow == DownStatus.PAUSED) return sameStatus(first, second, r)
            } else {
                if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                    val sortType = this.sortType
                    if (sortType != 0) {
                        val bySortName = compareStrings(first.sortName, second.sortName, r)
                        if (bySortName != 0) return bySortName
                        if (sortType == 1 || sortType == 2) {
                            val byGroup = compareStringsIgnoreCase(first.groupKey, second.groupKey, r)
                            if (byGroup != 0) return byGroup
                        }
                    }
                    return byKeys(first, second, r)
                }
                if (status != DownStatus.FAILED) return -1
                if (statusNow == DownStatus.FAILED) return sameStatus(first, second, r)
            }
        } else {
            if (!second.isDir) return -1
            if (first.isDir) return folders(first, second, r)
        }
        return 1
    }

    protected companion object {
        fun nameThenTime(a: ChildItem, b: ChildItem, r: Boolean): Int {
            val byName = compareStrings(a.lowerName, b.lowerName, r)
            return if (byName != 0) byName else compareLongs(a.time, b.time, r)
        }

        fun namePathTime(a: ChildItem, b: ChildItem, r: Boolean): Int {
            val byName = compareStrings(a.lowerName, b.lowerName, r)
            if (byName != 0) return byName
            return pathThenTime(a, b, r)
        }

        fun pathThenTime(a: ChildItem, b: ChildItem, r: Boolean): Int {
            val byPath = compareStringsIgnoreCase(a.path, b.path, r)
            return if (byPath != 0) byPath else compareLongs(a.time, b.time, r)
        }

        fun timeThenName(a: ChildItem, b: ChildItem, r: Boolean): Int {
            val byTime = compareLongs(a.time, b.time, r)
            return if (byTime != 0) byTime else compareStrings(a.lowerName, b.lowerName, r)
        }
    }
}

/** By kind (list type), then extension, name, path, time. */
class SortChildData(sortType: Int, reversed: Boolean) : ChildSortOrder(sortType, reversed) {
    override fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val byType = compareLongs(a.listType.toLong(), b.listType.toLong(), r)
        if (byType != 0) return byType
        val byExt = compareStringsIgnoreCase(a.sortExt, b.sortExt, r)
        if (byExt != 0) return byExt
        return namePathTime(a, b, r)
    }
}

/** By extension, then name, path, time. */
class SortChildExt(sortType: Int, reversed: Boolean) : ChildSortOrder(sortType, reversed) {
    override fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val byExt = compareStringsIgnoreCase(a.sortExt, b.sortExt, r)
        if (byExt != 0) return byExt
        return namePathTime(a, b, r)
    }
}

/** By name, then extension, path, the user's order, time. */
class SortChildName(sortType: Int, reversed: Boolean) : ChildSortOrder(sortType, reversed) {
    override fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val byName = compareStrings(a.lowerName, b.lowerName, r)
        if (byName != 0) return byName
        val byExt = compareStringsIgnoreCase(a.sortExt, b.sortExt, r)
        if (byExt != 0) return byExt
        val byPath = compareStringsIgnoreCase(a.path, b.path, r)
        if (byPath != 0) return byPath
        val byOrder = compareLongs(a.order, b.order, r)
        return if (byOrder != 0) byOrder else compareLongs(a.time, b.time, r)
    }
}

/** By size, then name, extension, path, time (running / paused / failed rows by size first too). */
class SortChildSize(sortType: Int, reversed: Boolean) : ChildSortOrder(sortType, reversed) {
    override fun sameStatus(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val bySize = compareLongs(a.size, b.size, r)
        return if (bySize != 0) bySize else nameThenTime(a, b, r)
    }

    override fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val bySize = compareLongs(a.size, b.size, r)
        if (bySize != 0) return bySize
        val byName = compareStrings(a.lowerName, b.lowerName, r)
        if (byName != 0) return byName
        val byExt = compareStringsIgnoreCase(a.sortExt, b.sortExt, r)
        if (byExt != 0) return byExt
        return pathThenTime(a, b, r)
    }
}

/** By time, then name, extension, path (folders too: time, name, path). */
class SortChildTime(sortType: Int, reversed: Boolean) : ChildSortOrder(sortType, reversed) {
    override fun sameStatus(a: ChildItem, b: ChildItem, r: Boolean): Int = timeThenName(a, b, r)

    override fun byKeys(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val byTime = compareLongs(a.time, b.time, r)
        if (byTime != 0) return byTime
        val byName = compareStrings(a.lowerName, b.lowerName, r)
        if (byName != 0) return byName
        val byExt = compareStringsIgnoreCase(a.sortExt, b.sortExt, r)
        return if (byExt != 0) byExt else compareStringsIgnoreCase(a.path, b.path, r)
    }

    override fun folders(a: ChildItem, b: ChildItem, r: Boolean): Int {
        val byTime = compareLongs(a.time, b.time, r)
        if (byTime != 0) return byTime
        val byName = compareStrings(a.lowerName, b.lowerName, r)
        return if (byName != 0) byName else compareStringsIgnoreCase(a.path, b.path, r)
    }
}

/** The user's own order (drag), then time, name, path; the same in both directions. */
class SortChildUser : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        if (first == null) {
            return if (second == null) 0 else 1
        }
        if (second == null) {
            return -1
        }
        val byOrder = compareLongs(first.order, second.order, false)
        if (byOrder != 0) {
            return byOrder
        }
        val byTime = compareLongs(first.time, second.time, false)
        if (byTime != 0) {
            return byTime
        }
        val byName = compareStrings(first.name, second.name, false)
        return if (byName != 0) byName else compareStringsIgnoreCase(first.path, second.path, false)
    }
}
