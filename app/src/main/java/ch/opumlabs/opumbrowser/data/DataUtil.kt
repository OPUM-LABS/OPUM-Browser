package ch.opumlabs.opumbrowser.data

import android.content.ContentValues
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import android.content.Context
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.db.DbAlbum
import ch.opumlabs.opumbrowser.db.DbCmp
import ch.opumlabs.opumbrowser.db.DbPdf
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum
import ch.opumlabs.opumbrowser.db.book.DbBookCmp
import ch.opumlabs.opumbrowser.db.book.DbBookPdf
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.FileNames

object DataUtil {
    @JvmStatic
    fun addUri(context: Context?, newKind: Int, uriItem: UriItem?) {
        if (newKind != 0) {
            if (newKind == 1) {
                DataAlbum.instance(context).addItem(context, uriItem)
                DbAlbum.addItem(context, uriItem)
            } else if (newKind == 2) {
                DataPdf.instance(context).addItem(context, uriItem)
                DbPdf.addItem(context, uriItem)
            } else if (newKind == 3) {
                DataCmp.instance(context).addItem(context, uriItem)
                DbCmp.addItem(context, uriItem)
            }
        }
    }

    @JvmStatic
    fun insertUri(context: Context?, uriItem: UriItem) {
        val type = uriItem.type
        if (type == 1) {
            DbAlbum.addItem(context, uriItem)
        } else if (type == 2) {
            DbPdf.addItem(context, uriItem)
        } else if (type == 3) {
            DbCmp.addItem(context, uriItem)
        }
    }

    @JvmStatic
    fun removePath(context: Context?, listType: Int, path: String?) {
        if (listType == ListKind.ALBUM) {
            DataAlbum.instance(context).removePath(path)
            DbAlbum.removePath(context, path)
            val dbBookAlbum = DbBookAlbum.cached
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            DbUtil.deleteWhere(
                DbBookAlbum.get(context).writableDatabase,
                "DbBookAlbum_table",
                "_path=?",
                arrayOf<String?>(path)
            )
            return
        }
        if (listType == ListKind.PDF) {
            DataPdf.instance(context).removePath(path)
            DbPdf.removePath(context, path)
            val dbBookPdf = DbBookPdf.cached
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            DbUtil.deleteWhere(
                DbBookPdf.get(context).writableDatabase,
                "DbBookPdf_table",
                "_path=?",
                arrayOf<String?>(path)
            )
            return
        }
        if (listType == ListKind.ARCHIVE) {
            DataCmp.instance(context).removePath(path)
            DbCmp.removePath(context, path)
            val dbBookCmp = DbBookCmp.cached
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            DbUtil.deleteWhere(
                DbBookCmp.get(context).writableDatabase,
                "DbBookCmp_table",
                "_path=?",
                arrayOf<String?>(path)
            )
        }
    }

    @JvmStatic
    fun fileKind(name: String?): Int {
        val lowerExt = FileNames.lowerExtOf(name) ?: return 0
        if (Compress.isAlbumExt(lowerExt)) {
            return 1
        }
        if (Compress.isPdfExt(lowerExt)) {
            return 2
        }
        return if (Compress.isArchiveExt(lowerExt)) 3 else 0
    }

    @JvmStatic
    fun saveFile(context: Context?, oldKind: Int, newKind: Int, url: String?, newPath: String?, uriItem: UriItem) {
        var oldDir: String?
        if (url.isNullOrEmpty()) {
            return
        }
        if (oldKind == 1) {
            oldDir = PathSettings.albumPath.value
        } else if (oldKind == 2) {
            oldDir = PathSettings.pdfPath.value
        } else {
            oldDir = if (oldKind == 3) PathSettings.cmpPath.value else null
        }
        if (!oldDir.isNullOrEmpty()) {
            val trimmedUrl = url.trimEnd('/')
            if (trimmedUrl.isNotEmpty()) {
                oldDir = oldDir.trimEnd('/')
                if (!oldDir.isNullOrEmpty() && trimmedUrl == oldDir) {
                    val path = if (oldKind != newKind) "" else newPath
                    if (oldKind == 1) {
                        PathSettings.edit(context) { set(PathSettings.albumPath, path) }
                    } else if (oldKind == 2) {
                        PathSettings.edit(context) { set(PathSettings.pdfPath, path) }
                    } else if (oldKind == 3) {
                        PathSettings.edit(context) { set(PathSettings.cmpPath, path) }
                    }
                }
            }
        }
        if (oldKind != newKind) {
            removePath(context, oldKind, url)
            addUri(context, newKind, uriItem)
            return
        }
        if (newKind == 1) {
            DataAlbum.instance(context).updateItem(newKind, url, newPath, uriItem.name)
            val name = uriItem.name
            val dbAlbum = DbAlbum.cached
            if (context != null && !url.isNullOrEmpty()) {
                ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(url)
                val contentValues = ContentValues()
                contentValues.put("_path", newPath)
                contentValues.put("_name", name)
                contentValues.put("_icon", FileNames.cacheFilePathFor(context, newPath))
                DbUtil.updateWhere(
                    DbAlbum.get(context).writableDatabase,
                    "DbAlbum_table",
                    contentValues,
                    "_path=?",
                    arrayOf<String?>(url)
                )
            }
            val nameNow = uriItem.name
            val dbBookAlbum = DbBookAlbum.cached
            if (context == null || url.isNullOrEmpty() || newPath.isNullOrEmpty()) {
                return
            }
            DbUtil.updateWhere(
                DbBookAlbum.get(context).writableDatabase,
                "DbBookAlbum_table",
                android.content.ContentValues().also { cv -> cv.put("_path", newPath); cv.put("_name", nameNow) },
                "_path=?",
                arrayOf<String?>(url)
            )
            return
        }
        if (newKind == 2) {
            DataPdf.instance(context).updateItem(newKind, url, newPath, uriItem.name)
            val nameNow = uriItem.name
            val dbPdf = DbPdf.cached
            if (context != null && !url.isNullOrEmpty()) {
                ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(url)
                val contentValues = ContentValues()
                contentValues.put("_path", newPath)
                contentValues.put("_name", nameNow)
                contentValues.put("_icon", FileNames.cacheFilePathFor(context, newPath))
                DbUtil.updateWhere(
                    DbPdf.get(context).writableDatabase,
                    "DbPdf_table",
                    contentValues,
                    "_path=?",
                    arrayOf<String?>(url)
                )
            }
            val name = uriItem.name
            val dbBookPdf = DbBookPdf.cached
            if (context == null || url.isNullOrEmpty() || newPath.isNullOrEmpty()) {
                return
            }
            DbUtil.updateWhere(
                DbBookPdf.get(context).writableDatabase,
                "DbBookPdf_table",
                android.content.ContentValues().also { cv -> cv.put("_path", newPath); cv.put("_name", name) },
                "_path=?",
                arrayOf<String?>(url)
            )
            return
        }
        if (newKind == 3) {
            DataCmp.instance(context).updateItem(newKind, url, newPath, uriItem.name)
            val nameNow = uriItem.name
            val dbCmp = DbCmp.cached
            if (context != null && !url.isNullOrEmpty()) {
                ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(url)
                val contentValues = ContentValues()
                contentValues.put("_path", newPath)
                contentValues.put("_name", nameNow)
                DbUtil.updateWhere(
                    DbCmp.get(context).writableDatabase,
                    "DbCmp_table",
                    contentValues,
                    "_path=?",
                    arrayOf<String?>(url)
                )
            }
            val name = uriItem.name
            val dbBookCmp = DbBookCmp.cached
            if (context == null || url.isNullOrEmpty() || newPath.isNullOrEmpty()) {
                return
            }
            DbUtil.updateWhere(
                DbBookCmp.get(context).writableDatabase,
                "DbBookCmp_table",
                android.content.ContentValues().also { cv -> cv.put("_path", newPath); cv.put("_name", name) },
                "_path=?",
                arrayOf<String?>(url)
            )
        }
    }
}
