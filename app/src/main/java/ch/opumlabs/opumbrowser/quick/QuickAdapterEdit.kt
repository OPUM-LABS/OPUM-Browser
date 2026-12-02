package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem
import java.util.ArrayList
import android.content.ContentValues
import android.view.View
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.orderOf
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.deletePath
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.insertItem
import ch.opumlabs.opumbrowser.main.TextFormat.stripPunctuation
import java.util.regex.Pattern
import ch.opumlabs.opumbrowser.main.TextFormat

// Edit mode of the quick list: checking items, moving them and saving the order, adding, renaming and deleting.

fun QuickAdapter.firstChecked(): QuickItem? {
    val items = this.items
    if (items.isNullOrEmpty()) {
        return null
    }
    for (quickItem in items) {
        if (quickItem != null && quickItem.itemKind == 0 && quickItem.isChecked) {
            return quickItem
        }
    }
    return null
}

fun QuickAdapter.allChecked(): Boolean {
    val items = this.items
    if (!items.isNullOrEmpty()) {
        val size = items.size
        var checked = 0
        for (quickItem in items) {
            if (quickItem != null && quickItem.itemKind == 0 && quickItem.isChecked) {
                checked++
            }
        }
        val itemCount = (items.size - (if (hasHeader) 1 else 0)) - footerCount
        if (itemCount > 0 && checked >= itemCount) {
            return true
        }
    }
    return false
}

fun QuickAdapter.moveItem(fromOrder: Int, toOrder: Int): Boolean {
    var footerStart: Int = 0
    var size: Int = 0
    val rows = this.items
    if (rows == null || fromOrder < ((if (hasHeader) 1 else 0).also {
            footerStart = it
        }) || toOrder < footerStart || fromOrder >= ((rows.size - footerCount).also {
            size = it
        }) || toOrder >= size || orderBusy) {
        return false
    }
    orderBusy = true
    this.items?.let { items ->
        val moved = itemAt(fromOrder)
        if (moved != null) {
            moved.order = toOrder
            moved.changed = true
        }
        val target = itemAt(toOrder)
        if (target != null) {
            target.order = fromOrder
            target.changed = true
        }
        val quickItem = items.removeAt(fromOrder)
        if (quickItem != null) {
            items.add(toOrder, quickItem)
        }
    }
    notifyItemMoved(fromOrder, toOrder)
    orderBusy = false
    return true
}

fun QuickAdapter.saveOrder(view: View?): Boolean {
    val quickItems: ArrayList<QuickAdapter.QuickItem?>? = if (appContext == null) null else items
    if (appContext == null || quickItems.isNullOrEmpty() || orderBusy) {
        return false
    }
    orderBusy = true
    var found = false
    var order = 0
    for (quickItem in quickItems) {
        if (quickItem != null && quickItem.itemKind == 0) {
            if ((quickItem.changed || quickItem.order != order) && !quickItem.path.isNullOrEmpty()) {
                quickItem.order = order
                val contentValues = ContentValues()
                contentValues.put("_order", quickItem.order)
                updateWhere(
                    get(appContext).writableDatabase,
                    "DbBookQuick_table",
                    contentValues,
                    "_secret=? AND _path=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), quickItem.path)
                )
                found = true
            }
            quickItem.changed = false
            order++
        }
    }
    if (found && view != null) {
        view.post { notifyDataSetChangedTask() }
    }
    orderBusy = false
    return found
}

fun QuickAdapter.setAllChecked(isChecked: Boolean, editMode: Boolean) {
    val items = this.items
    if (items.isNullOrEmpty()) {
        return
    }
    for (quickItem in items) {
        if (quickItem != null && quickItem.itemKind == 0) {
            quickItem.isChecked = isChecked
        }
    }
    val rows = host
    if (rows != null && rows.firstVisible() >= 0) {
        for (iT in rows.firstVisible()..rows.lastVisible()) {
            applyEditAlpha(iT, true)
        }
    }
}

fun QuickAdapter.applyEditMode(pos: Int, editMode: Boolean) {
    if (this.editMode != editMode) {
        this.editMode = editMode
        if (editMode) {
            val quickItem = itemAt(pos)
            if (quickItem != null && quickItem.itemKind == 0) {
                quickItem.isChecked = true
            }
            val rows = host
            if (rows != null && rows.firstVisible() >= 0) {
                for (iT in rows.firstVisible()..rows.lastVisible()) {
                    applyEditAlpha(iT, false)
                }
            }
            return
        }
        val items = this.items
        if (!items.isNullOrEmpty()) {
            val size = items.size
            var index = 0
            while (index < size) {
                val quickItem = items[index]
                index++
                if (quickItem != null && quickItem.itemKind == 0) {
                    quickItem.isChecked = false
                }
            }
        }
        notifyDataSetChanged()
    }
}

fun QuickAdapter.updateItem(oldPath: String?, path: String?, label: String?, color: Int, quickSubItems: ArrayList<QuickSubItem?>?) {
    val items: ArrayList<QuickAdapter.QuickItem?>? = if (oldPath.isNullOrEmpty() || path.isNullOrEmpty()) null else this.items
    if (oldPath.isNullOrEmpty() || path.isNullOrEmpty() || items.isNullOrEmpty()) {
        return
    }
    for (rawQuickItem in items) {
        val quickItem = rawQuickItem as QuickItem
        if (oldPath == quickItem.path) {
            val patternCompile = Pattern.compile("\\p{Punct}")
            quickItem.path = path
            quickItem.label = label
            quickItem.title = TextFormat.stripPunctuation(label, patternCompile)
            quickItem.color = color
            quickItem.subItems = quickSubItems
            break
        }
    }
    notifyDataSetChanged()
}

fun QuickAdapter.insertItem(path: String?, color: Int, order: Int, label: String?) {
    if (path.isNullOrEmpty() || label.isNullOrEmpty()) return
    val quickItems = items ?: return
    if (quickItems.isEmpty() || order < 0 || order > (quickItems.size - (if (hasHeader) 1 else 0)) - footerCount) return
    val quickItem = QuickItem()
    quickItem.path = path
    quickItem.label = label
    quickItem.title = TextFormat.stripPunctuation(label, null)
    quickItem.color = color
    quickItem.order = order
    val index = order + (if (hasHeader) 1 else 0)
    if (index <= quickItems.size - footerCount) {
        items?.add(index, quickItem)
    } else if (listMode != 1) {
        return
    } else {
        items?.add(quickItem)
    }
    notifyDataSetChanged()
}

fun QuickAdapter.deleteChecked(folderPath: String?): Boolean {
    val quickItems: ArrayList<QuickAdapter.QuickItem?>? = if (appContext == null) null else this.items
    if (appContext == null || quickItems.isNullOrEmpty()) {
        return false
    }
    val kept = ArrayList<QuickItem?>()
    var items: ArrayList<QuickItem?>? = kept
    val size = quickItems.size
    var found = false
    var index = 0
    while (true) {
        if (index >= size) {
            break
        }
        val quickItem = quickItems[index]
        index++
        if (quickItem != null) {
            if (quickItem.itemKind != 0) {
                kept.add(quickItem)
            } else if (!quickItem.isChecked || quickItem.path.isNullOrEmpty()) {
                kept.add(quickItem)
            } else if (!quickItem.isFolder) {
                if (deleteWhere(
                        get(appContext).writableDatabase,
                        "DbBookQuick_table",
                        "_secret=? AND _path=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), quickItem.path)
                    ) > 0
                ) {
                    found = true
                }
            } else if (deletePath(appContext, quickItem.path, true)) {
                found = true
            }
        }
    }
    if (!folderPath.isNullOrEmpty() && kept.size < 2) {
        if (kept.size == 1) {
            val quickItem = kept[0]
            val order = if (!quickItem?.path.isNullOrEmpty()) orderOf(
                    appContext,
                    folderPath
                ) else 0
            if (quickItem != null && !quickItem.path.isNullOrEmpty() && order != -1) {
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), quickItem.path)
                val contentValues = android.content.ContentValues().also { cv -> cv.put("_rsv1", "") }
                contentValues.put("_order", order)
                updateWhere(
                    get(appContext).writableDatabase,
                    "DbBookQuick_table",
                    contentValues,
                    "_secret=? AND _path=?",
                    args
                )
                deletePath(appContext, folderPath, false)
            }
        } else {
            deletePath(appContext, folderPath, false)
        }
        items = null
    }
    this.items = items
    return found
}

fun QuickAdapter.applyEditAlpha(pos: Int, animate: Boolean) {
    val quickHolder: QuickHolder = rowAt(pos) ?: return
    val view: View = quickHolder.itemView
    val quickItem: QuickItem = itemAt(quickHolder.pos) ?: return
    if (quickItem.itemKind == 1) {
        view.setAlpha(if (editMode) 0.4f else 1.0f)
    } else {
        view.setAlpha(1.0f)
    }
    if (quickItem.itemKind == 0) {
        val tile = quickHolder.tile ?: return
        tile.checkShown = editMode
        if (editMode) tile.setChecked(quickItem.isChecked, animate)
    }
}

fun QuickAdapter.checkedCount(): Int {
    val items = this.items
    var checked = 0
    if (!items.isNullOrEmpty()) {
        for (quickItem in items) {
            if (quickItem != null && quickItem.itemKind == 0 && quickItem.isChecked) {
                checked++
            }
        }
    }
    return checked
}
