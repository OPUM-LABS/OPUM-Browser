package ch.opumlabs.opumbrowser.list.book

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import android.database.Cursor
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.util.function.BiConsumer
import java.util.function.BooleanSupplier
import java.util.function.Consumer
import java.util.function.Function
import java.util.function.Supplier

class ListBookScript : BuilderBookList(SPEC, "ListBookScript.load") {
    companion object {
        /** Cache, table reader and sort settings for this list; see [BookListBuilder].  */
        val SPEC: BookListBuilder.Spec = BookListBuilder.Spec(
            Function { c: Context? -> DataBookScript.instance(c) },
            BiConsumer { context: Context?, b: BookListBuilder ->
                Companion.readRows(
                    context,
                    b
                )
            },
            Consumer { childItem: ChildItem -> Companion.applyFold(childItem) },
            Supplier<Comparator<ChildItem?>?> { MainUtil.childComparator(0, ListSettings.bookScrItem.value, ListSettings.bookScrRvse.value) as Comparator<ChildItem?>? },
            BooleanSupplier { false })

        @JvmStatic
        fun applyFold(childItem: ChildItem) {
            val name = childItem.name
            if (ListSettings.bookScrItem.value != 0 || name.isNullOrEmpty()) {
                return
            }
            childItem.lowerName = name.lowercase()
        }

        /** User scripts, using the localized name/description when it matches the app language.  */
        private fun readRows(context: Context?, builder: BookListBuilder) {
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookScript.get(context).writableDatabase,
                    "DbBookScript_table",
                    arrayOf<String?>(
                        "_id",
                        "_downurl",
                        "_name",
                        "_namespace",
                        "_time",
                        "_enabled",
                        "_version",
                        "_icon",
                        "_descript",
                        "_loccode",
                        "_locname",
                        "_locdesc",
                        "_author"
                    ),
                    null,
                    null,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colId = cursor.getColumnIndex("_id")
                    val colUrl = cursor.getColumnIndex("_downurl")
                    val colName = cursor.getColumnIndex("_name")
                    val colSpace = cursor.getColumnIndex("_namespace")
                    val colTime = cursor.getColumnIndex("_time")
                    val colEnabled = cursor.getColumnIndex("_enabled")
                    val colVersion = cursor.getColumnIndex("_version")
                    val colIcon = cursor.getColumnIndex("_icon")
                    val colDesc = cursor.getColumnIndex("_descript")
                    val colLocCode = cursor.getColumnIndex("_loccode")
                    val colLocName = cursor.getColumnIndex("_locname")
                    val colLocDesc = cursor.getColumnIndex("_locdesc")
                    val colAuthor = cursor.getColumnIndex("_author")
                    var lang: String? = null
                    var langCountry: String? = null
                    val locale = MainApp.currentLocale()
                    if (!locale.language.isNullOrEmpty()) {
                        lang = locale.language.lowercase()
                        val country = locale.country
                        if (!country.isNullOrEmpty()) {
                            langCountry = lang + "-" + country.lowercase()
                        }
                    }
                    do {
                        val id = cursor.getLong(colId)
                        val url = cursor.getString(colUrl)
                        val name = cursor.getString(colName)
                        val space = cursor.getString(colSpace)
                        if (id == 0L || url.isNullOrEmpty() || name.isNullOrEmpty() || space.isNullOrEmpty()
                        ) {
                            continue
                        }
                        val version = cursor.getString(colVersion)
                        val item = ChildItem()
                        item.id = id
                        item.path = url
                        item.name = name
                        item.namespace = space
                        item.time = cursor.getLong(colTime)
                        item.isEnabled = cursor.getInt(colEnabled) == 1
                        item.itemType = 0
                        item.iconColor = MainConst.ICON_LIGHT
                        item.iconRes = R.drawable.outline_extension_black_24
                        item.subText = if (version.isNullOrEmpty()) null else "v" + version
                        item.dir = cursor.getString(colIcon)
                        item.dirName = cursor.getString(colDesc)
                        item.author = cursor.getString(colAuthor)
                        val locCode = cursor.getString(colLocCode)
                        if (!locCode.isNullOrEmpty() && (locCode == langCountry || locCode == lang)) {
                            item.badge = cursor.getString(colLocName)
                            item.mimeType = cursor.getString(colLocDesc)
                        }
                        builder.checkHighlight(item)
                        builder.add(item)
                    } while (!builder.cancelled() && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("ListBookScript.readRows", e)
            }
            cursor?.close()
        }
    }
}
