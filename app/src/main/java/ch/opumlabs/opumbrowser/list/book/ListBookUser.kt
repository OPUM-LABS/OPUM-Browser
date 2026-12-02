package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.book.DataBookUser
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.GroupItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.util.function.BiConsumer
import java.util.function.BooleanSupplier
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier

class ListBookUser : BuilderBookList(SPEC, "ListBookUser.load") {
    override fun isAlbum(): Boolean {
        return true
    }

    companion object {
        /** Cache, table reader and sort settings for this list; see [BookListBuilder].  */
        val SPEC: BookListBuilder.Spec = BookListBuilder.Spec(
            Function { c: Context? -> DataBookUser.instance(c) },
            BiConsumer { context: Context?, b: BookListBuilder ->
                Companion.readRows(
                    context,
                    b
                )
            },
            Consumer { childItem: ChildItem -> Companion.applyFold(childItem) },
            Supplier<Comparator<ChildItem?>?> { MainUtil.childComparator(ListSettings.bookUserFold.value, ListSettings.bookUserItem.value, ListSettings.bookUserRvse.value) as Comparator<ChildItem?>? },
            BooleanSupplier { ListSettings.bookUserFold.value != 0 })

        @JvmStatic
        fun applyFold(childItem: ChildItem) {
            if (ListSettings.bookUserFold.value == 6) {
                val subText = childItem.subText
                childItem.groupKey = subText
                childItem.sortName = subText
                if (!subText.isNullOrEmpty()) {
                    childItem.sortName = subText.lowercase()
                }
            }
            val name = childItem.name
            if (ListSettings.bookUserItem.value != 0 || name.isNullOrEmpty()) {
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

        /** User filter rules: one rule per row, with its enabled flag.  */
        private fun readRows(context: Context?, builder: BookListBuilder) {
            var cursor: Cursor? = null
            try {
                cursor = query(
                    DbBookUser.get(context).writableDatabase,
                    "DbBookUser_table",
                    null,
                    null,
                    null,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colPath = cursor.getColumnIndex("_path")
                    val colTime = cursor.getColumnIndex("_time")
                    val colUse = cursor.getColumnIndex("_use")
                    do {
                        val path = cursor.getString(colPath)
                        if (!path.isNullOrEmpty()) {
                            val item: ChildItem = BookListBuilder.siteItem(
                                cursor.getLong(colId),
                                path,
                                cursor.getLong(colTime)
                            )
                            item.isEnabled = cursor.getInt(colUse) == 1
                            item.iconRes = R.drawable.outline_verified_user_black_24
                            item.subText = DbBookUser.hostOfRule(path)
                            builder.checkHighlight(item)
                            builder.add(item)
                        }
                    } while (!builder.cancelled() && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookUser.readRows", e)
            }
            cursor?.close()
        }
    }
}
