package ch.opumlabs.opumbrowser.main

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
import ch.opumlabs.opumbrowser.main.MainUri.NumItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

object MainUriVol {
    /**
     * Creates a directory entry named after `num` (adding a counter on clashes, or a timestamp
     * after 20 tries) and returns its name, or null.
     */
    @JvmStatic
    fun insertNumbered(context: Context?, uri: Uri?, values: ContentValues?, num: NumItem?): String? {
        if (context == null || uri == null || num == null) {
            return null
        }
        try {
            val name =
                if (num.digits > 20) num.base + "_" + System.currentTimeMillis() + num.suffix else num.prefix + num.counter + num.ext
            var exists = false
            var cursor: Cursor? = null
            try {
                cursor = context.contentResolver.query(
                    uri, null, "_display_name=? AND mime_type=?",
                    arrayOf<String?>(name, "vnd.android.document/directory"), null
                )
                exists = cursor != null && cursor.moveToFirst()
            } catch (e: Exception) {
                AppLog.skipped("MainUriVol.insertNumbered", e)
            }
            if (cursor != null) {
                try {
                    cursor.close()
                } catch (_: Exception) {
                }
            }
            if (exists) {
                return name
            }
            if (values == null) {
                return null
            }
            values.put("_display_name", name)
            context.contentResolver.insert(uri, values)?.let { created ->
                return MainUri.treeDisplayPath(context, created.toString())
            }
            if (num.digits > 20) {
                return null
            }
            num.counter++
            num.digits++
            return insertNumbered(context, uri, values, num)
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun findMediaUri(context: Context?, dir: String?, sub: String?): String? {
        var dir = dir
        var contentValues: ContentValues?
        var cursorQuery: Cursor?
        var uri: Uri? = null
        if (context != null && !sub.isNullOrEmpty()) {
            try {
                if (dir.isNullOrEmpty()) {
                    dir = "external_primary"
                }
                var contentUri: Uri? = MediaStore.Downloads.getContentUri(dir)
                if (contentUri != null) {
                    var found = false
                    try {
                        cursorQuery = context.contentResolver.query(
                            contentUri,
                            null,
                            "_display_name=? AND mime_type=?",
                            arrayOf<String?>(sub, "vnd.android.document/directory"),
                            null
                        )
                        if (cursorQuery != null) {
                            try {
                                if (cursorQuery.moveToFirst()) {
                                    found = true
                                }
                            } catch (e: Exception) {
                                AppLog.skipped("MainUriVol.findMediaUri", e)
                            }
                        }
                    } catch (_: Exception) {
                        cursorQuery = null
                    }
                    if (cursorQuery != null) {
                        try {
                            cursorQuery.close()
                        } catch (_: Exception) {
                            contentValues = null
                            uri = contentUri
                            contentUri = uri
                            return MainUriVol.insertNumbered(context, contentUri, contentValues, MainUri.splitNumber(sub))
                        }
                    }
                    if (found) {
                        return sub
                    }
                    contentValues = ContentValues()
                    try {
                        contentValues.put("_display_name", sub)
                        contentValues.put("mime_type", "vnd.android.document/directory")
                        val uriInsert =
                            context.contentResolver.insert(contentUri, contentValues)
                        if (uriInsert != null) {
                            return MainUri.treeDisplayPath(context, uriInsert.toString())
                        }
                    } catch (_: Exception) {
                        uri = contentUri
                        contentUri = uri
                    }
                    return insertNumbered(context, contentUri, contentValues, MainUri.splitNumber(sub))
                }
            } catch (_: Exception) {
                contentValues = null
            }
        }
        return null
    }

    @JvmStatic
    fun insertWith(
        context: Context?,
        uri: Uri?,
        contentValues: ContentValues,
        volume: String?,
        dir: String?,
        numItem: NumItem?
    ): UriItem? {
        val uriInsert: Uri?
        if (context == null || uri == null || numItem == null) {
            return null
        }
        try {
            if (numItem.digits > 20) {
                contentValues.put(
                    "_display_name",
                    numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                )
                uriInsert = context.contentResolver.insert(uri, contentValues)
            } else {
                contentValues.put("_display_name", numItem.prefix + numItem.counter + numItem.ext)
                uriInsert = context.contentResolver.insert(uri, contentValues)
            }
            if (uriInsert != null) {
                return createUriItem(context, uriInsert, volume, dir, true)
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUriVol.insertWith", e)
        }
        val digits = numItem.digits
        if (digits > 20) {
            return null
        }
        numItem.counter++
        numItem.digits = digits + 1
        return insertWith(context, uri, contentValues, volume, dir, numItem)
    }

    /**
     * Creates file `name` in the Downloads collection of volume `volume` (Android 10+),
     * optionally inside sub folder `dir`. If the name is taken, falls back to a numbered name.
     */
    @JvmStatic
    fun createInVolume(context: Context?, volume: String?, dir: String?, name: String?): UriItem? {
        var volume = volume
        if (context == null || name.isNullOrEmpty()) {
            return null
        }
        if (volume.isNullOrEmpty()) {
            volume = "external_primary"
        }
        val collection: Uri?
        try {
            collection = MediaStore.Downloads.getContentUri(volume)
        } catch (_: Exception) {
            return null
        }
        val values = ContentValues()
        try {
            val ext = FileNames.extOf(name)
            var mime = FileNames.mimeForExt(ext)
            if (mime.isNullOrEmpty() || isSubtitleExt(ext)) {
                mime = "application/octet-stream"
            }
            if (!dir.isNullOrEmpty()) {
                values.put("relative_path", Environment.DIRECTORY_DOWNLOADS + "/" + dir)
            }
            values.put("_display_name", name)
            values.put("mime_type", mime)
            context.contentResolver.insert(collection, values)?.let { created ->
                return createUriItem(context, created, volume, dir, true)
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUriVol.createInVolume", e)
        }
        try {
            return insertWith(context, collection, values, volume, dir, MainUri.splitNumber(name))
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun createUriItem(context: Context?, uri: Uri?, dirPath: String?, dirName: String?, isDir: Boolean): UriItem? {
        if (context == null || uri == null) {
            return null
        }
        try {
            val uriItem = UriItem()
            uriItem.uri = uri
            uriItem.uriString = uri.toString()
            if (!dirPath.isNullOrEmpty()) {
                if (dirName.isNullOrEmpty()) {
                    uriItem.dirPath = dirPath + "/" + Environment.DIRECTORY_DOWNLOADS
                    uriItem.dirName = Environment.DIRECTORY_DOWNLOADS
                } else {
                    uriItem.dirPath = dirPath + "/" + Environment.DIRECTORY_DOWNLOADS + "/" + dirName
                    uriItem.dirName = dirName
                }
            }
            val documentFile = DocumentFile.fromSingleUri(context, uri) ?: return null
            uriItem.name = documentFile.name
            if (isDir) {
                uriItem.time = System.currentTimeMillis()
                return uriItem
            }
            uriItem.time = documentFile.lastModified()
            val fileSize = documentFile.length()
            uriItem.size = fileSize
            if (fileSize == 0L) {
                uriItem.size = MainUri.fileSize(context, uriItem.uriString)
            }
            return uriItem
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun createNumbered(context: Context?, uri: Uri?, numItem: NumItem?, mime: String?): UriItem? {
        var mime = mime
        if (context == null || uri == null || numItem == null) {
            return null
        }
        try {
            val contentValues = ContentValues()
            if (numItem.digits > 20) {
                contentValues.put(
                    "_display_name",
                    numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                )
            } else {
                contentValues.put("_display_name", numItem.prefix + numItem.counter + numItem.ext)
            }
            if (mime.isNullOrEmpty()) {
                mime = "application/octet-stream"
            }
            contentValues.put("mime_type", mime)
            if (context.contentResolver.update(uri, contentValues, null, null) > 0) {
                return createUriItem(context, uri, null, null, false)
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUriVol.createNumbered", e)
        }
        val digits = numItem.digits
        if (digits > 20) {
            return null
        }
        numItem.counter++
        numItem.digits = digits + 1
        return createNumbered(context, uri, numItem, mime)
    }
}
