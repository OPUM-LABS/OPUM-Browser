package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.list.FilterSource
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.io.File
import java.util.function.BiConsumer
import java.util.function.BooleanSupplier
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

class ListBookFilter : BuilderBookList(SPEC, "ListBookFilter.load") {
    companion object {
        /** Cache, table reader and sort settings for this list; see [BookListBuilder].  */
        val SPEC: BookListBuilder.Spec = BookListBuilder.Spec(
            Function { c: Context? -> DataBookFilter.instance(c) },
            BiConsumer { context: Context?, b: BookListBuilder ->
                Companion.readRows(
                    context ?: return@BiConsumer,
                    b
                )
            },
            Consumer { childItem: ChildItem -> Companion.applyFold(childItem) },
            Supplier<Comparator<ChildItem?>?> { MainUtil.childComparator(0, ListSettings.bookFilterItem.value, ListSettings.bookFilterRvse.value) as Comparator<ChildItem?>? },
            BooleanSupplier { false })

        @JvmStatic
        fun applyFold(childItem: ChildItem) {
            val itemMode = ListSettings.bookFilterItem.value
            val name = childItem.name
            if ((itemMode == 0 || itemMode == 1) && !name.isNullOrEmpty()) {
                childItem.lowerName = name.lowercase()
            }
        }

        /** Ad-block filter lists: built-in, downloaded (file or content URI) and the user filter entry.  */
        private fun readRows(context: Context, builder: BookListBuilder) {
            var cursor: Cursor? = null
            try {
                cursor = query(
                    DbBookFilter.get(context).writableDatabase,
                    "DbBookFilter_table",
                    null,
                    null,
                    null,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colPath = cursor.getColumnIndex("_path")
                    val colTitle = cursor.getColumnIndex("_title")
                    val colTime = cursor.getColumnIndex("_time")
                    val colUse = cursor.getColumnIndex("_use")
                    do {
                        val path = cursor.getString(colPath)
                        if (!path.isNullOrEmpty()) {
                            val item = ChildItem()
                            item.id = cursor.getLong(colId)
                            item.path = path
                            item.time = cursor.getLong(colTime)
                            item.isEnabled = cursor.getInt(colUse) == 1
                            item.itemType = 0
                            val icon = DbBookFilter.iconOf(path)
                            item.iconRes = icon
                            val branded =
                                icon == R.drawable.outline_verified_user_red_24 || icon == R.drawable.ic_adblock || icon == R.drawable.ic_adguard
                            item.iconColor = if (branded) 0 else MainConst.ICON_LIGHT
                            if (icon == R.drawable.outline_verified_user_red_24) {
                                item.listType = FilterSource.USER
                            } else if (icon == R.drawable.ic_adblock) {
                                item.listType = FilterSource.ADBLOCK
                            } else if (icon == R.drawable.ic_adguard) {
                                item.listType = FilterSource.ADGUARD
                            } else if (icon == R.drawable.outline_public_black_24) {
                                item.listType = FilterSource.WEB
                            } else {
                                item.listType = FilterSource.OTHER
                            }
                            if ("sb_user_filter_path" == path) {
                                item.name = context.getString(R.string.user_filter)
                            } else if (MainUri.isContentUri(path)) {
                                item.name = cursor.getString(colTitle)
                                item.size = StreamUtil.uriFileSize(context, path)
                                if (item.size == -1234L) {
                                    item.dateText = context.getString(R.string.permission_removed)
                                } else {
                                    item.subText = TextFormat.sizeLabel(item.size)
                                }
                            } else {
                                item.name = cursor.getString(colTitle)
                                val filePath = FileNames.filterFilePath(context, path)
                                item.filePath = filePath
                                if (!filePath.isNullOrEmpty()) {
                                    item.size = File(filePath).length()
                                    item.subText = TextFormat.sizeLabel(item.size)
                                }
                            }
                            builder.checkHighlight(item)
                            builder.add(item)
                        }
                    } while (!builder.cancelled() && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookFilter.readRows", e)
            }
            cursor?.close()
        }
    }
}
