package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import kotlin.Boolean
import kotlin.Comparator
import kotlin.Int
import kotlin.plus
import kotlin.times
import ch.opumlabs.opumbrowser.main.TextFormat.compareLongs
import ch.opumlabs.opumbrowser.main.TextFormat.compareStrings
import ch.opumlabs.opumbrowser.main.TextFormat.compareStringsIgnoreCase

// Sort orders for file and folder rows (date, type, name, size, time, user order).

class SortChildData(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            if (other == null) {
                return 0
            }
        } else {
            if (other == null) {
                return -1
            }
            val isDir = childItem.isDir
            val reversed = this.reversed
            if ((!isDir && !other.isDir) || !ListSettings.bookWebFtop.value) {
                val statusNow = childItem.status
                val status = if (statusNow == DownStatus.RUNNING) 0 else other.status
                if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                    if (other.status != DownStatus.RUNNING) {
                        return -1
                    }
                    if (statusNow == DownStatus.RUNNING) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                    if (status != DownStatus.PAUSED) {
                        return -1
                    }
                    if (statusNow == DownStatus.PAUSED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else {
                    if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                        val sortType = this.sortType
                        if (sortType != 0) {
                            val bySortName = compareStrings(childItem.sortName, other.sortName, reversed)
                            if (bySortName != 0) {
                                return bySortName
                            }
                            val byGroup = if ((sortType == 1 || sortType == 2)) compareStringsIgnoreCase(
                                    childItem.groupKey,
                                    other.groupKey,
                                    reversed
                                ) else 0
                            if ((sortType == 1 || sortType == 2) && byGroup != 0) {
                                return byGroup
                            }
                        }
                        val byType = compareLongs(childItem.listType.toLong(), other.listType.toLong(), reversed)
                        if (byType != 0) {
                            return byType
                        }
                        val byExt = compareStringsIgnoreCase(childItem.sortExt, other.sortExt, reversed)
                        if (byExt != 0) {
                            return byExt
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        if (byName != 0) {
                            return byName
                        }
                        val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                        return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                    }
                    if (status != DownStatus.FAILED) {
                        return -1
                    }
                    if (statusNow == DownStatus.FAILED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                }
            } else {
                if (!other.isDir) {
                    return -1
                }
                if (isDir) {
                    val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                    if (byName != 0) {
                        return byName
                    }
                    val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                    return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                }
            }
        }
        return 1
    }
}

class SortChildExt(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            if (other == null) {
                return 0
            }
        } else {
            if (other == null) {
                return -1
            }
            val isDir = childItem.isDir
            val reversed = this.reversed
            if ((!isDir && !other.isDir) || !ListSettings.bookWebFtop.value) {
                val statusNow = childItem.status
                val status = if (statusNow == DownStatus.RUNNING) 0 else other.status
                if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                    if (other.status != DownStatus.RUNNING) {
                        return -1
                    }
                    if (statusNow == DownStatus.RUNNING) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                    if (status != DownStatus.PAUSED) {
                        return -1
                    }
                    if (statusNow == DownStatus.PAUSED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else {
                    if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                        val sortType = this.sortType
                        if (sortType != 0) {
                            val bySortName = compareStrings(childItem.sortName, other.sortName, reversed)
                            if (bySortName != 0) {
                                return bySortName
                            }
                            val byGroup = if ((sortType == 1 || sortType == 2)) compareStringsIgnoreCase(
                                    childItem.groupKey,
                                    other.groupKey,
                                    reversed
                                ) else 0
                            if ((sortType == 1 || sortType == 2) && byGroup != 0) {
                                return byGroup
                            }
                        }
                        val byExt = compareStringsIgnoreCase(childItem.sortExt, other.sortExt, reversed)
                        if (byExt != 0) {
                            return byExt
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        if (byName != 0) {
                            return byName
                        }
                        val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                        return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                    }
                    if (status != DownStatus.FAILED) {
                        return -1
                    }
                    if (statusNow == DownStatus.FAILED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                }
            } else {
                if (!other.isDir) {
                    return -1
                }
                if (isDir) {
                    val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                    if (byName != 0) {
                        return byName
                    }
                    val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                    return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                }
            }
        }
        return 1
    }
}

class SortChildName(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            if (other == null) {
                return 0
            }
        } else {
            if (other == null) {
                return -1
            }
            val isDir = childItem.isDir
            val reversed = this.reversed
            if ((!isDir && !other.isDir) || !ListSettings.bookWebFtop.value) {
                val statusNow = childItem.status
                val status = if (statusNow == DownStatus.RUNNING) 0 else other.status
                if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                    if (other.status != DownStatus.RUNNING) {
                        return -1
                    }
                    if (statusNow == DownStatus.RUNNING) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                    if (status != DownStatus.PAUSED) {
                        return -1
                    }
                    if (statusNow == DownStatus.PAUSED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else {
                    if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                        val sortType = this.sortType
                        if (sortType != 0) {
                            val bySortName = compareStrings(childItem.sortName, other.sortName, reversed)
                            if (bySortName != 0) {
                                return bySortName
                            }
                            val byGroup = if ((sortType == 1 || sortType == 2)) compareStringsIgnoreCase(
                                    childItem.groupKey,
                                    other.groupKey,
                                    reversed
                                ) else 0
                            if ((sortType == 1 || sortType == 2) && byGroup != 0) {
                                return byGroup
                            }
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        if (byName != 0) {
                            return byName
                        }
                        val byExt = compareStringsIgnoreCase(childItem.sortExt, other.sortExt, reversed)
                        if (byExt != 0) {
                            return byExt
                        }
                        val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                        if (byPath != 0) {
                            return byPath
                        }
                        val byOrder = compareLongs(childItem.order, other.order, reversed)
                        return if (byOrder != 0) byOrder else compareLongs(childItem.time, other.time, reversed)
                    }
                    if (status != DownStatus.FAILED) {
                        return -1
                    }
                    if (statusNow == DownStatus.FAILED) {
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                }
            } else {
                if (!other.isDir) {
                    return -1
                }
                if (isDir) {
                    val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                    if (byName != 0) {
                        return byName
                    }
                    val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                    return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                }
            }
        }
        return 1
    }
}

class SortChildSize(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            if (other == null) {
                return 0
            }
        } else {
            if (other == null) {
                return -1
            }
            val isDir = childItem.isDir
            val reversed = this.reversed
            if ((!isDir && !other.isDir) || !ListSettings.bookWebFtop.value) {
                val statusNow = childItem.status
                val status = if (statusNow == DownStatus.RUNNING) 0 else other.status
                if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                    if (other.status != DownStatus.RUNNING) {
                        return -1
                    }
                    if (statusNow == DownStatus.RUNNING) {
                        val bySize = compareLongs(childItem.size, other.size, reversed)
                        if (bySize != 0) {
                            return bySize
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                    if (status != DownStatus.PAUSED) {
                        return -1
                    }
                    if (statusNow == DownStatus.PAUSED) {
                        val bySize = compareLongs(childItem.size, other.size, reversed)
                        if (bySize != 0) {
                            return bySize
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                } else {
                    if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                        val sortType = this.sortType
                        if (sortType != 0) {
                            val bySortName = compareStrings(childItem.sortName, other.sortName, reversed)
                            if (bySortName != 0) {
                                return bySortName
                            }
                            val byGroup = if ((sortType == 1 || sortType == 2)) compareStringsIgnoreCase(
                                    childItem.groupKey,
                                    other.groupKey,
                                    reversed
                                ) else 0
                            if ((sortType == 1 || sortType == 2) && byGroup != 0) {
                                return byGroup
                            }
                        }
                        val bySize = compareLongs(childItem.size, other.size, reversed)
                        if (bySize != 0) {
                            return bySize
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        if (byName != 0) {
                            return byName
                        }
                        val byExt = compareStringsIgnoreCase(childItem.sortExt, other.sortExt, reversed)
                        if (byExt != 0) {
                            return byExt
                        }
                        val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                        return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                    }
                    if (status != DownStatus.FAILED) {
                        return -1
                    }
                    if (statusNow == DownStatus.FAILED) {
                        val bySize = compareLongs(childItem.size, other.size, reversed)
                        if (bySize != 0) {
                            return bySize
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        return if (byName != 0) byName else compareLongs(childItem.time, other.time, reversed)
                    }
                }
            } else {
                if (!other.isDir) {
                    return -1
                }
                if (isDir) {
                    val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                    if (byName != 0) {
                        return byName
                    }
                    val byPath = compareStringsIgnoreCase(childItem.path, other.path, reversed)
                    return if (byPath != 0) byPath else compareLongs(childItem.time, other.time, reversed)
                }
            }
        }
        return 1
    }
}

class SortChildTime(var sortType: Int, var reversed: Boolean) : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            if (other == null) {
                return 0
            }
        } else {
            if (other == null) {
                return -1
            }
            val isDir = childItem.isDir
            val reversed = this.reversed
            if ((!isDir && !other.isDir) || !ListSettings.bookWebFtop.value) {
                val statusNow = childItem.status
                val status = if (statusNow == DownStatus.RUNNING) 0 else other.status
                if (statusNow == DownStatus.RUNNING || status == DownStatus.RUNNING) {
                    if (other.status != DownStatus.RUNNING) {
                        return -1
                    }
                    if (statusNow == DownStatus.RUNNING) {
                        val byTime = compareLongs(childItem.time, other.time, reversed)
                        return if (byTime != 0) byTime else compareStrings(childItem.lowerName, other.lowerName, reversed)
                    }
                } else if (statusNow == DownStatus.PAUSED || status == DownStatus.PAUSED) {
                    if (status != DownStatus.PAUSED) {
                        return -1
                    }
                    if (statusNow == DownStatus.PAUSED) {
                        val byTime = compareLongs(childItem.time, other.time, reversed)
                        return if (byTime != 0) byTime else compareStrings(childItem.lowerName, other.lowerName, reversed)
                    }
                } else {
                    if (statusNow != DownStatus.FAILED && status != DownStatus.FAILED) {
                        val sortType = this.sortType
                        if (sortType != 0) {
                            val bySortName = compareStrings(childItem.sortName, other.sortName, reversed)
                            if (bySortName != 0) {
                                return bySortName
                            }
                            val byGroup = if ((sortType == 1 || sortType == 2)) compareStringsIgnoreCase(
                                    childItem.groupKey,
                                    other.groupKey,
                                    reversed
                                ) else 0
                            if ((sortType == 1 || sortType == 2) && byGroup != 0) {
                                return byGroup
                            }
                        }
                        val byTime = compareLongs(childItem.time, other.time, reversed)
                        if (byTime != 0) {
                            return byTime
                        }
                        val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                        if (byName != 0) {
                            return byName
                        }
                        val byExt = compareStringsIgnoreCase(childItem.sortExt, other.sortExt, reversed)
                        return if (byExt != 0) byExt else compareStringsIgnoreCase(childItem.path, other.path, reversed)
                    }
                    if (status != DownStatus.FAILED) {
                        return -1
                    }
                    if (statusNow == DownStatus.FAILED) {
                        val byTime = compareLongs(childItem.time, other.time, reversed)
                        return if (byTime != 0) byTime else compareStrings(childItem.lowerName, other.lowerName, reversed)
                    }
                }
            } else {
                if (!other.isDir) {
                    return -1
                }
                if (isDir) {
                    val byTime = compareLongs(childItem.time, other.time, reversed)
                    if (byTime != 0) {
                        return byTime
                    }
                    val byName = compareStrings(childItem.lowerName, other.lowerName, reversed)
                    return if (byName != 0) byName else compareStringsIgnoreCase(childItem.path, other.path, reversed)
                }
            }
        }
        return 1
    }
}

class SortChildUser : Comparator<ChildItem?> {
    override fun compare(first: ChildItem?, second: ChildItem?): Int {
        val childItem = first
        val other = second
        if (childItem == null) {
            return if (other == null) 0 else 1
        }
        if (other == null) {
            return -1
        }
        val byOrder = compareLongs(childItem.order, other.order, false)
        if (byOrder != 0) {
            return byOrder
        }
        val byTime = compareLongs(childItem.time, other.time, false)
        if (byTime != 0) {
            return byTime
        }
        val byName = compareStrings(childItem.name, other.name, false)
        return if (byName != 0) byName else compareStringsIgnoreCase(childItem.path, other.path, false)
    }
}
