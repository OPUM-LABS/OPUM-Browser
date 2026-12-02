package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.util.Log
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.Md5FileNameGenerator
import net.lingala.zip4j.io.ZipInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

object CompressUtil {
    val extractedPaths: ArrayList<String?> = ArrayList()

    @JvmStatic
    fun sortItemFor(name: String?): Compress.SortItem? {
        var name: String = name ?: return null
        if (name.isEmpty()) {
            return null
        }
        val sortItem = Compress.SortItem()
        while (name.endsWith("/")) {
            if (name.length <= 1) {
                sortItem.name = name
                sortItem.path = null
                sortItem.sortKey = name
                return sortItem
            }
            name = name.let { s -> s.substring(0, s.length - 1) }
        }
        val lastSlash = name.lastIndexOf('/')
        val nameStart = if (lastSlash == -1) 0 else (lastSlash + 1)
        if (lastSlash == -1 || nameStart >= name.length) {
            sortItem.name = name
            sortItem.path = null
            sortItem.sortKey = name
            return sortItem
        }
        sortItem.name = name
        sortItem.path = name.substring(0, lastSlash)
        sortItem.sortKey = name.substring(nameStart)
        return sortItem
    }

    @JvmStatic
    fun realPath(context: Context?, source: String?): String? {
        if (source == null || !MainUri.isContentUri(source)) {
            return source
        }
        val fileName = MainUri.fileNameOf(context, source)
        try {
            if (fileName != null && File(fileName).canRead()) {
                return fileName
            }
        } catch (e: Exception) {
            AppLog.skipped("CompressUtil.realPath", e)
        }
        val viewerDir = FileNames.cacheFilePath(context, ".viewer") ?: return null
        try {
            val file = File(viewerDir)
            if (!file.exists()) {
                file.mkdirs()
            }
        } catch (e: Exception) {
            AppLog.skipped("CompressUtil.realPath", e)
        }
        val hashName = Md5FileNameGenerator().generate(source)
        val cachedPath = "$viewerDir/$hashName"
        try {
            val hashNames = extractedPaths
            if (hashNames.contains(hashName)) {
                if (File(cachedPath).exists()) {
                    return cachedPath
                }
            } else {
                hashNames.add(hashName)
                if (hashNames.size > 10) {
                    File(viewerDir + "/" + (hashNames[0])).delete()
                    hashNames.removeAt(0)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("CompressUtil.realPath", e)
        }
        if (!MainUri.copyUri(context, source, cachedPath, true, false)) {
            var filePart: String? = null
            if (!source.isNullOrEmpty() && source.startsWith("content://")) {
                try {
                    val decoded = URLDecoder.decode(source, "UTF-8")
                    val fileIndex = decoded.indexOf("file://", 10)
                    if (fileIndex != -1) {
                        filePart = decoded.substring(fileIndex)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtil.realPath", e)
                }
            }
            if (!FileNames.copyFile(filePart, cachedPath)) {
                return source
            }
        }
        return cachedPath
    }

    @JvmStatic
    fun readBytes(inputStream: InputStream?, length: Int): ByteArray? {
        var length = length
        var bytes: ByteArray? = null
        if (inputStream == null) {
            return null
        }
        try {
            val byteArray = ByteArray(length)
            var index = 0
            while (length > 0) {
                val read = inputStream.read(byteArray, index, length)
                if (read == -1) {
                    break
                }
                index += read
                length -= read
            }
            if (length != 0) {
                Log.e("CompressUtil", "size = " + length)
            }
            bytes = byteArray
        } catch (e: Exception) {
            AppLog.skipped("CompressUtil.readBytes", e)
        } catch (err: OutOfMemoryError) {
            AppLog.skipped("CompressUtil.readBytes", err)
        }
        try {
            inputStream.close()
        } catch (_: Exception) {
        }
        return bytes
    }

    @JvmStatic
    fun unzipEntry(
        context: Context?,
        zipInputStream: ZipInputStream,
        input: String?,
        entryName: String?,
        total: Long,
        compressListener: CompressListener?
    ): Boolean {
        val buffer: ByteArray?
        var read: Int = 0
        var found = false
        if (!input.isNullOrEmpty() && !entryName.isNullOrEmpty()) {
            var done: Long = 0
            var outputStreamOpenOutputStream: OutputStream? = null
            if (total != 0L) {
                val uriItem = MainUri.createUri(context, input, null, entryName)
                if (uriItem != null) {
                    try {
                        val uri = uriItem.uri
                        outputStreamOpenOutputStream = if (context == null || uri == null) null else context.contentResolver.openOutputStream(uri)
                    } catch (e: Exception) {
                        AppLog.skipped("CompressUtil.unzipEntry", e)
                    }
                    val outputStream = outputStreamOpenOutputStream
                    if (compressListener != null) {
                        compressListener.onEntry(entryName)
                        if (compressListener.isCancelled) {
                            found = true
                        } else if (outputStream != null) {
                            try {
                                buffer = ByteArray(8192)
                                while (true) {
                                    read = zipInputStream.read(buffer, 0, 8192)
                                    if (read == -1 || (compressListener.isCancelled)) {
                                        break
                                    }
                                    outputStream.write(buffer, 0, read)
                                    val doneNow = done + (read.toLong())
                                    compressListener.onProgress(entryName, total, doneNow)
                                    done = doneNow
                                }
                                found = true
                            } catch (e: Exception) {
                                AppLog.skipped("CompressUtil.unzipEntry", e)
                            }
                        }
                    } else if (outputStream != null) {
                        found = true
                    }
                    if (outputStream != null) {
                        try {
                            outputStream.close()
                        } catch (_: Exception) {
                        }
                    }
                }
            } else if (MainUri.createUri(context, input, null, entryName) != null) {
                return true
            }
        }
        return found
    }

    interface CompressListener {
        fun onDone(path: String?, isOk: Boolean)

        fun onEntry(entryName: String?)

        fun onProgress(entryName: String?, total: Long, done: Long)

        val isCancelled: Boolean
    }

    class CompressSort : Comparator<Compress.SortItem?> {
        override fun compare(first: Compress.SortItem?, second: Compress.SortItem?): Int {
            val sortItem = first
            val other = second
            if (sortItem == null) {
                return if (other == null) 0 else 1
            }
            if (other == null) {
                return -1
            }
            val order = TextFormat.compareStringsIgnoreCase(sortItem.path, other.path, false)
            return if (order != 0) order else TextFormat.compareStrings(sortItem.sortKey, other.sortKey, false)
        }
    }
}
