package ch.opumlabs.opumbrowser.main

import java.util.ArrayList
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.R
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max

object MainUri {
    @JvmStatic
    fun treeDocUri(uri: Uri?): String? {
        try {
            val treeDocumentId = DocumentsContract.getTreeDocumentId(uri)
            val uriBuildDocumentUriUsingTree: Uri? = if (treeDocumentId.isNullOrEmpty()) null else DocumentsContract.buildDocumentUriUsingTree(
                    uri,
                    treeDocumentId
                )
            if (treeDocumentId.isNullOrEmpty() || uriBuildDocumentUriUsingTree == null) {
                return null
            }
            return uriBuildDocumentUriUsingTree.toString()
        } catch (_: Exception) {
            return null
        }
    }

    /**
     * Copies `src` to `dest`. Each side is a content uri when its flag is set, a plain
     * file path otherwise.
     */
    @JvmStatic
    fun copyUri(
        context: Context?,
        src: String?,
        dest: String?,
        srcIsUri: Boolean,
        destIsUri: Boolean
    ): Boolean {
        if (src.isNullOrEmpty() || dest.isNullOrEmpty()) {
            return false
        }
        var `in`: InputStream? = null
        var out: OutputStream? = null
        var ok = false
        // the source's size when it can be learnt cheaply (-1 = unknown): a copy of another size is not complete
        val expected = if (context == null) -1L else sourceSize(context, src, srcIsUri)
        var written = 0L
        try {
            if (context == null) {
                return false
            }
            `in` = if (srcIsUri) context.contentResolver
                .openInputStream(Uri.parse(src)) else StreamUtil.openFileInput(src)
            out = if (destIsUri) context.contentResolver
                .openOutputStream(Uri.parse(dest)) else StreamUtil.openFileOutput(dest, false)
            val buf = if (!srcIsUri && destIsUri) bufferFor(File(src).length()) else ByteArray(8192)
            // Without an output nothing is written, so it must not count as copied
            // (a move would delete the source)
            if (`in` != null && out != null) {
                while (true) {
                    val read = `in`.read(buf, 0, buf.size)
                    if (read == -1) break
                    out.write(buf, 0, read)
                    written += read
                }
                ok = true
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUri.copyUri", e)
        }
        if (out != null) {
            try {
                out.close()
            } catch (e: Exception) {
                // Providers may write the data only on close: a failure there means a lost copy
                AppLog.skipped("MainUri.copyUri close", e)
                ok = false
            }
        }
        if (`in` != null) {
            try {
                `in`.close()
            } catch (_: Exception) {
            }
        }
        if (ok && expected >= 0 && written != expected) {
            // a short (or longer) copy counts as failed, so a move keeps the source; the bad copy goes
            AppLog.skipped("MainUri.copyUri size", IllegalStateException("wrote $written of $expected bytes"))
            ok = false
            StreamUtil.deleteUri(context, dest)
        }
        return ok
    }

    /**
     * Size of the copy source in bytes, or -1 when it is not known: a file's length, or a content uri's
     * `OpenableColumns.SIZE` (providers that report no size or 0 count as unknown).
     */
    private fun sourceSize(context: Context, src: String, srcIsUri: Boolean): Long {
        try {
            if (!srcIsUri) {
                // a file: address is a path too, as in StreamUtil.openFileInput
                val path = if (src.startsWith("file:")) Uri.parse(src).path else src
                val file = File(path ?: return -1L)
                return if (file.isFile) file.length() else -1L
            }
            context.contentResolver.query(Uri.parse(src), arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (column >= 0 && !cursor.isNull(column)) {
                        val size = cursor.getLong(column)
                        if (size > 0) return size
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUri.sourceSize", e)
        }
        return -1L
    }

    @JvmStatic
    fun createUri(context: Context?, input: String?, dir: String?, fileName: String?): UriItem? {
        var savedMime: String?
        if (!isContentUri(input)) {
            return MainUriVol.createInVolume(context, input, dir, fileName)
        }
        var uri: Uri? = null
        var mime: String? = null
        if (context != null && !input.isNullOrEmpty()) {
            try {
                var docUri = Uri.parse(input)
                if (docUri != null) {
                    try {
                        val ext = FileNames.extOf(fileName)
                        mime = FileNames.mimeForExt(ext)
                        if (mime.isNullOrEmpty() || isSubtitleExt(ext)) {
                            mime = "application/octet-stream"
                        }
                        docUri = DocumentsContract.createDocument(
                            context.contentResolver,
                            docUri,
                            mime,
                            (fileName as String)
                        )
                        if (docUri != null) {
                            return MainUriDoc.uriItemFor(context, docUri, input, true)
                        }
                    } catch (_: Exception) {
                        val savedUri = docUri
                        savedMime = mime
                        uri = savedUri
                        val restoredMime = savedMime
                        docUri = uri
                        mime = restoredMime
                    }
                    return MainUriDoc.createIn(context, docUri, input, mime, splitNumber(fileName))
                }
            } catch (_: Exception) {
                savedMime = null
            }
        }
        return null
    }

    @JvmStatic
    fun bufferFor(length: Long): ByteArray {
        if (length <= 8192L) {
            return ByteArray(8192)
        }
        val size = if (length < 40960) length.toInt() else 8192
        try {
            return ByteArray(size)
        } catch (_: Exception) {
            if (size > 8192) {
                try {
                    return ByteArray(8192)
                } catch (_: Exception) {
                    return ByteArray(8192)
                } catch (_: OutOfMemoryError) {
                    return ByteArray(8192)
                }
            }
            return ByteArray(8192)
        } catch (_: OutOfMemoryError) {
            if (size > 8192) {
                try {
                    return ByteArray(8192)
                } catch (_: Exception) {
                    return ByteArray(8192)
                } catch (_: OutOfMemoryError) {
                    return ByteArray(8192)
                }
            }
            return ByteArray(8192)
        }
    }

    /**
     * Whether [folder] (a storage volume such as "external_primary" = its Download folder, or a picked folder's tree
     * address) already holds a file named [name]. Blocking (a content query): call it off the main thread.
     */
    @JvmStatic
    fun nameExists(context: Context?, folder: String?, name: String?): Boolean {
        if (context == null || folder.isNullOrEmpty() || name.isNullOrEmpty()) {
            return false
        }
        return try {
            if (isContentUri(folder)) {
                DocumentFile.fromTreeUri(context, Uri.parse(folder))?.findFile(name)?.exists() == true
            } else {
                context.contentResolver.query(
                    MediaStore.Downloads.getContentUri(folder), arrayOf(MediaStore.MediaColumns._ID),
                    MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    arrayOf(name, Environment.DIRECTORY_DOWNLOADS + "/"), null,
                )?.use { it.count > 0 } == true
            }
        } catch (_: Exception) {
            false
        }
    }

    @JvmStatic
    fun storageVolume(): String? {
        val picked = PrefPath.picked
        if (!picked.isNullOrEmpty()) {
            return picked
        }
        PrefPath.picked = "external_primary"
        return "external_primary"
    }

    @JvmStatic
    fun documentFile(context: Context?, input: String?): DocumentFile? {
        if (context == null || input.isNullOrEmpty()) {
            return null
        }
        try {
            return DocumentFile.fromSingleUri(context, Uri.parse(input))
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun splitNumber(name: String?): NumItem? {
        var baseName: String?
        if (name.isNullOrEmpty()) {
            return null
        }
        val dotIndex = name.lastIndexOf('.')
        var digits = 0
        var ext = ""
        if (dotIndex != -1) {
            baseName = name.substring(0, dotIndex)
            if (dotIndex < name.length) {
                ext = name.substring(dotIndex)
            }
        } else {
            baseName = name
        }
        val numberStart = if (baseName.endsWith(")")) baseName.lastIndexOf(" (") else 0
        if (baseName.endsWith(")") && numberStart != -1 && numberStart < baseName.length - 3) {
            try {
                val digitStart =
                    baseName.substring(numberStart + 2, baseName.length - 1).toInt()
                try {
                    baseName = name.substring(0, numberStart)
                } catch (e: Exception) {
                    AppLog.skipped("MainUri.splitNumber", e)
                }
                digits = digitStart
            } catch (e: Exception) {
                AppLog.skipped("MainUri.splitNumber", e)
            }
        }
        val numItem = NumItem()
        numItem.base = baseName
        numItem.suffix = ext
        numItem.prefix = baseName + " ("
        numItem.ext = ")" + ext
        numItem.counter = (digits + 1).toLong()
        return numItem
    }

    /**
     * Where a saved file lives, for people: "Device/Download/Sub" for a MediaStore item (content://media/<volume>/…),
     * else [displayPath] of its folder; null when unknown.
     */
    @JvmStatic
    fun locationLabel(context: Context?, path: String?): String? {
        if (context == null || path.isNullOrEmpty()) {
            return null
        }
        if (path.startsWith("content://media/")) {
            val volume = Uri.parse(path).pathSegments.firstOrNull()
            val relative = try {
                context.contentResolver.query(Uri.parse(path), arrayOf(android.provider.MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            } catch (_: Exception) {
                null
            }
            if (!relative.isNullOrEmpty()) {
                val device = context.getString(if (volume == null || volume == "external_primary" || volume == "external") R.string.storage_device else R.string.storage_sdcard)
                return device + "/" + relative.trimEnd('/')
            }
            return null
        }
        return displayPath(context, FileNames.parentPathOf(context, path) ?: path)
    }

    @JvmStatic
    fun displayPath(context: Context?, dir: String?): String? {
        if (dir.isNullOrEmpty()) {
            return null
        }
        return if (isContentUri(dir)) treeDisplayPath(context, dir) else volumeLabel(context, dir)
    }

    @JvmStatic
    fun fileNameOf(context: Context?, input: String?): String? {
        var parcelFileDescriptorOpenFileDescriptor: ParcelFileDescriptor?
        var dirPath: String? = null
        try {
            parcelFileDescriptorOpenFileDescriptor =
                (context ?: return null).contentResolver.openFileDescriptor(
                    Uri.parse(input), "r"
                )
            try {
                parcelFileDescriptorOpenFileDescriptor?.let { dirPath = "/proc/self/fd/" + it.detachFd() }
            } catch (e: Exception) {
                AppLog.skipped("MainUri.fileNameOf", e)
            }
        } catch (_: Exception) {
            parcelFileDescriptorOpenFileDescriptor = null
        }
        if (parcelFileDescriptorOpenFileDescriptor != null) {
            try {
                parcelFileDescriptorOpenFileDescriptor.close()
            } catch (_: Exception) {
            }
        }
        return dirPath
    }

    @JvmStatic
    fun createIn(context: Context?, input: String?, name: String?): UriItem? {
        if (input.isNullOrEmpty()) {
            return null
        }
        return if (isMediaUri(input)) MainUriVol.createUriItem(
            context,
            Uri.parse(input),
            name,
            null,
            false
        ) else MainUriDoc.uriItemFor(context, Uri.parse(input), name, false)
    }

    @JvmStatic
    fun treeDisplayPath(context: Context?, input: String?): String? {
        var input = input
        val splitAt: Int
        if (input.isNullOrEmpty()) {
            return null
        }
        if (input.endsWith("%3A")) {
            if (input.endsWith("/tree/primary%3A/document/primary%3A")) {
                return context?.getString(R.string.storage_device)
            }
            val lastSlash = input.lastIndexOf('/')
            if (lastSlash > 0 && lastSlash < input.length) {
                val lastPart = input.substring(lastSlash)
                if (input.endsWith("/tree" + lastPart + "/document" + lastPart)) {
                    return context?.getString(R.string.storage_sdcard)
                }
            }
        }
        val file = documentFile(context, input)
        if (file != null && file.canRead()) {
            return file.name
        }
        val encodedSlash = input.lastIndexOf("%2F")
        val encodedColon = input.lastIndexOf("%3A")
        val plainSlash = input.lastIndexOf('/')
        val lastSeparator = max(max(encodedSlash, encodedColon), plainSlash)
        val sepLength = if (lastSeparator == plainSlash) 1 else 3
        if (lastSeparator >= 0) {
            val length = input.length
            val index = sepLength + lastSeparator
            if (index < length) {
                input = input.substring(index)
            } else if (index == length) {
                if (lastSeparator == encodedSlash) {
                    splitAt = max(encodedColon, plainSlash)
                } else if (lastSeparator == encodedColon) {
                    splitAt = max(encodedSlash, plainSlash)
                } else {
                    splitAt = if (lastSeparator == plainSlash) max(encodedSlash, encodedColon) else 0
                }
                if (splitAt > 0) {
                    val nameStart = splitAt + (if (splitAt == plainSlash) 1 else 3)
                    if (nameStart < lastSeparator) {
                        input = input.substring(nameStart, lastSeparator)
                    }
                }
            }
        }
        return UrlUtil.urlDecode(input)
    }

    @JvmStatic
    fun fileSize(context: Context?, input: String?): Long {
        var statSize: Long
        var parcelFileDescriptorOpenFileDescriptor: ParcelFileDescriptor? = null
        try {
            parcelFileDescriptorOpenFileDescriptor =
                (context ?: return 0L).contentResolver.openFileDescriptor(
                    Uri.parse(input), "r"
                )
            statSize = parcelFileDescriptorOpenFileDescriptor?.statSize ?: 0
        } catch (_: Exception) {
            statSize = 0
        }
        if (parcelFileDescriptorOpenFileDescriptor != null) {
            try {
                parcelFileDescriptorOpenFileDescriptor.close()
            } catch (_: Exception) {
            }
        }
        return statSize
    }

    @JvmStatic
    fun findChild(ctx: Context?, input: String?, nameList: MutableList<String?>?): String? {
        if (!input.isNullOrEmpty()) {
            if (isContentUri(input)) {
                if (ctx != null && !input.isNullOrEmpty()) {
                    val isDir: Boolean
                    try {
                        isDir = (DocumentFile.fromSingleUri(ctx, Uri.parse(input)) ?: return "external_primary").isDirectory()
                    } catch (_: Exception) {
                        return "external_primary"
                    }

                    if (isDir) {
                        return input
                    }
                }
            } else if (nameList != null && nameList.isNotEmpty()) {
                val mutableIterator: MutableIterator<Any?> = nameList.iterator()

                while (mutableIterator.hasNext()) {
                    if (input == mutableIterator.next() as String?) {
                        return input
                    }
                }
            }
        }

        return "external_primary"
    }

    @JvmStatic
    fun externalVolumes(context: Context?): ArrayList<String?>? {
        if (context == null) {
            return null
        }
        val externalVolumeNames: MutableSet<String?>? = MediaStore.getExternalVolumeNames(context)
        if (externalVolumeNames == null || externalVolumeNames.isEmpty()) {
            return null
        }
        val volumes: ArrayList<String?> = ArrayList<String?>()
        for (volume in externalVolumeNames) {
            if (!volume.isNullOrEmpty()) {
                if ("external_primary" == volume) {
                    volumes.add(0, volume)
                } else {
                    volumes.add(volume)
                }
            }
        }
        return volumes
    }

    @JvmStatic
    fun volumeLabel(context: Context?, path: String?): String {
        if (context == null) {
            return ""
        }
        val sb = StringBuilder()
        if ("external_primary" == path) {
            sb.append(context.getString(R.string.storage_device))
        } else {
            sb.append(context.getString(R.string.storage_sdcard))
        }
        sb.append("/")
        sb.append(Environment.DIRECTORY_DOWNLOADS)
        return sb.toString()
    }

    @JvmStatic
    fun isMediaUri(newName: String?): Boolean {
        if (!newName.isNullOrEmpty()) {
            return newName.startsWith("content://media")
        }
        return false
    }

    @JvmStatic
    fun isContentUri(path: String?): Boolean {
        if (path.isNullOrEmpty()) {
            return false
        }
        return path.startsWith("content://")
    }

    @JvmStatic
    fun isFile(context: Context?, input: String?): Boolean {
        val uri: Uri? = if (context != null && !input.isNullOrEmpty()) Uri.parse(input) else null
        if (context != null && !input.isNullOrEmpty() && uri != null) {
            try {
                if (DocumentFile.fromSingleUri(context, uri)?.isFile() == true) {
                    return true
                }
            } catch (e: Exception) {
                AppLog.skipped("MainUri.isFile", e)
            }
        }
        return false
    }

    @JvmStatic
    fun moveUri(context: Context?, src: String?, dest: String?, srcIsUri: Boolean, destIsUri: Boolean): Boolean {
        if (isMediaUri(src)) {
            val copiedMedia = copyUri(context, src, dest, srcIsUri, destIsUri)
            if (copiedMedia) {
                StreamUtil.deleteUri(context, src)
            }
            return copiedMedia
        }
        val copied = copyUri(context, src, dest, srcIsUri, destIsUri)
        if (copied) {
            StreamUtil.deleteUri(context, src)
        }
        return copied
    }

    class NumItem {
        var base: String? = null
        var suffix: String? = null
        var prefix: String? = null
        var ext: String? = null
        var counter: Long = 0
        var digits: Int = 0
    }

    class UriItem {
        var type: Int = 0
        var uri: Uri? = null
        var dirPath: String? = null
        var dirName: String? = null
        var uriString: String? = null
        var name: String? = null
        var time: Long = 0
        var size: Long = 0
    }
}
