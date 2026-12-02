package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressListener
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressSort
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import net.lingala.zip4j.model.FileHeader
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Collections
import java.util.Locale
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

@Suppress("deprecation")
open class CompressUtilZip(context: Context?, path: String?, referer: String?) : Compress(context, path, referer) {
    var openZip: ZipFile? = null
    var zip2: CompressUtilZip2? = null

    /**
     * Lists the entries: an album (archive type 3) keeps its stored order and leaves out the leading `icon_album`
     * entry; a plain zip keeps image names only, sorted by name.
     */
    override fun load() {
        entryTotal = 0
        if (!open()) return
        val isAlbum = archiveType() == 3
        val names: List<String?> = zip2?.let { z ->
            try { z.openZip?.headerList()?.filterNotNull()?.filter { !it.isDirectory }?.map { it.fileName } } catch (_: Exception) { null }
        } ?: openZip?.let { z ->
            Collections.list(z.entries).filter { !it.isDirectory }.map { it.name }
        } ?: return
        val items = ArrayList<SortItem?>()
        for ((position, name) in names.withIndex()) {
            if (name.isNullOrEmpty()) continue
            if (isAlbum) {
                if (position == 0 && name == "icon_album") continue
            } else if (!Compress.isImageName(name, true, true)) {
                continue
            }
            CompressUtil.sortItemFor(name)?.let { items.add(it) }
        }
        if (items.isEmpty()) return
        if (!isAlbum) {
            try {
                Collections.sort(items, CompressSort())
            } catch (e: Exception) {
                AppLog.skipped("CompressUtilZip.load", e)
            }
        }
        val pathNames = this.pathNames ?: return
        pathNames.clear()
        items.forEach { pathNames.add(it?.name) }
        entryTotal = items.size
        sortItems = null
    }

    override fun open(): Boolean {
        var nonUtf: Boolean = false
        entryTotal = 0
        if (!path.isNullOrEmpty()) {
            if (charsetName.isNullOrEmpty()) {
                charsetName = MainConst.defaultCharset
            }
            var fileHeaders: List<FileHeader?>? = null
            this.zip2 = null
            if (password.isNullOrEmpty() && FileNames.fileSizeOf(context, path) < 2146435072) {
                if (realFilePath.isNullOrEmpty()) {
                    realFilePath = CompressUtil.realPath(context, path)
                }
                try {
                    val zipFile = ZipFile(realFilePath, charsetName)
                    openZip = zipFile
                    val entries = java.util.Collections.list(zipFile.entries)
                    entryTotal = if (entries == null) 0 else entries.size
                    nonUtf = false
                } catch (_: Exception) {
                    nonUtf = "UTF-8" != charsetName
                }
                if (nonUtf) {
                    try {
                        charsetName = "UTF-8"
                        val zipFile = ZipFile(realFilePath, charsetName)
                        openZip = zipFile
                        val entries = java.util.Collections.list(zipFile.entries)
                        entryTotal = if (entries == null) 0 else entries.size
                    } catch (e: Exception) {
                        AppLog.skipped("CompressUtilZip.open", e)
                    }
                }
                return entryTotal > 0
            }
            val zip2 = CompressUtilZip2()
            this.zip2 = zip2
            if (realFilePath.isNullOrEmpty()) {
                realFilePath = CompressUtil.realPath(context, path)
            }
            if (zip2.extract(realFilePath, charsetName, password)) {
                zip2.openZip?.let { zipFile ->
                    try {
                        fileHeaders = zipFile.headerList()
                    } catch (e: Exception) {
                        AppLog.skipped("CompressUtilZip.open", e)
                    }
                }
                entryTotal = if (fileHeaders == null) 0 else fileHeaders.size
            } else if ("UTF-8" != charsetName) {
                charsetName = "UTF-8"
                if (zip2.extract(realFilePath, "UTF-8", password)) {
                    zip2.openZip?.let { zipFile ->
                        try {
                            fileHeaders = zipFile.headerList()
                        } catch (e: Exception) {
                            AppLog.skipped("CompressUtilZip.open", e)
                        }
                    }
                    entryTotal = if (fileHeaders == null) 0 else fileHeaders.size
                }
            }
            if (entryTotal > 0) {
                return true
            }
        }
        return false
    }

    override fun release() {
        super.release()
        zip2?.let { compressUtilZip ->
            compressUtilZip.openZip = null
            zip2 = null
        }
        val zipFile = openZip ?: return
        try {
            zipFile.close()
        } catch (_: Exception) {
        }
        openZip = null
    }

    override fun extractTo(target: String?, compressListener: CompressListener?): Boolean {
        var headers: List<FileHeader?>?
        var listener: CompressListener?
        var path: String?
        var read = 0
        var extracted = false
        if (this.path.isNullOrEmpty()) return false
        val compressUtilZip = zip2 ?: return false
        val context = this.context
        val zipFile = compressUtilZip.openZip ?: return false
        try {
            headers = zipFile.headerList()
        } catch (_: Exception) {
            headers = null
        }
        if (headers.isNullOrEmpty()) {
            return false
        }
        val padded = TextFormat.zeroPadFormat(TextFormat.signOf(headers.size))
        val size = headers.size
        var entryCount = 0
        var index = 0
        while (index < size) {
            index++
            val fileHeader = headers[index]
            if (compressListener != null && compressListener.isCancelled) {
                return false
            }
            if (fileHeader != null) {
                if (entryCount == 0) {
                    entryCount++
                } else {
                    try {
                        if (fileHeader.isDirectory) {
                            listener = compressListener
                            read = entryCount
                            extracted = false
                            path = null
                        } else {
                            val sb = StringBuilder()
                            if (padded.isNullOrEmpty()) {
                                sb.append(entryCount)
                            } else {
                                sb.append(String.format(Locale.US, padded, entryCount))
                            }
                            sb.append(".jpg")
                            path = sb.toString()
                            read = entryCount + 1
                            try {
                                listener = compressListener
                                try {
                                    extracted = CompressUtil.unzipEntry(
                                        context,
                                        zipFile.getInputStream(fileHeader),
                                        target,
                                        path,
                                        fileHeader.uncompressedSize,
                                        listener
                                    )
                                    path = path
                                } catch (_: Exception) {
                                    path = path
                                    entryCount = read
                                    read = entryCount
                                    extracted = false
                                }
                            } catch (_: Exception) {
                                listener = compressListener
                            }
                        }
                    } catch (_: Exception) {
                        listener = compressListener
                        path = null
                    }
                    listener?.onDone(target + "/" + path, extracted)
                    entryCount = read
                }
            }
        }
        return true
    }

    override fun coverBitmap(): Bitmap? {
        var headers: List<FileHeader?>?
        if (!path.isNullOrEmpty()) {
            val pathNames = this.pathNames
            if (pathNames.isNullOrEmpty()) {
                val zip2 = CompressUtilZip2()
                this.zip2 = zip2
                if (realFilePath.isNullOrEmpty()) {
                    realFilePath = CompressUtil.realPath(context, path)
                }
                if (zip2.extract(realFilePath, null, "debug_logger_tag")) {
                    val zipFile = zip2.openZip
                    if (zipFile != null) {
                        try {
                            headers = zipFile.headerList()
                        } catch (_: Exception) {
                            headers = null
                        }
                    } else {
                        headers = null
                    }
                    if (!headers.isNullOrEmpty()) {
                        val newPathNames: ArrayList<String?> = ArrayList()
                        this.pathNames = newPathNames
                        newPathNames.add((headers[0] as FileHeader).fileName)
                        this.pathNames?.let { names ->
                            return bitmapAt(0)
                        }
                    }
                } else {
                    val names = this.pathNames
                    if (!names.isNullOrEmpty()) {
                        return bitmapAt(0)
                    }
                }
            } else {
                this.pathNames?.let { names ->
                    return bitmapAt(0)
                }
            }
        }
        return null
    }

    override fun coverStream(): InputStream? {
        var headers: List<FileHeader?>?
        if (!path.isNullOrEmpty()) {
            val pathNames = this.pathNames
            if (pathNames.isNullOrEmpty()) {
                val zip2 = CompressUtilZip2()
                this.zip2 = zip2
                if (realFilePath.isNullOrEmpty()) {
                    realFilePath = CompressUtil.realPath(context, path)
                }
                if (zip2.extract(realFilePath, null, "debug_logger_tag")) {
                    val zipFile = zip2.openZip
                    if (zipFile != null) {
                        try {
                            headers = zipFile.headerList()
                        } catch (_: Exception) {
                            headers = null
                        }
                    } else {
                        headers = null
                    }
                    if (!headers.isNullOrEmpty()) {
                        val newPathNames: ArrayList<String?> = ArrayList()
                        this.pathNames = newPathNames
                        newPathNames.add((headers[0] as FileHeader).fileName)
                        this.pathNames?.let { names ->
                            return streamFor(nameAt(0))
                        }
                    }
                } else {
                    val names = this.pathNames
                    if (!names.isNullOrEmpty()) {
                        return streamFor(nameAt(0))
                    }
                }
            } else {
                this.pathNames?.let { names ->
                    return streamFor(nameAt(0))
                }
            }
        }
        return null
    }

    override fun streamFor(name: String?): InputStream? {
        if (!name.isNullOrEmpty()) {
            val prefix = "${path}/"
            val relativeName = if (name.startsWith(prefix)) name.substring(prefix.length) else null
            if (!relativeName.isNullOrEmpty()) {
                val compressUtilZip = zip2
                try {
                    if (compressUtilZip != null) {
                        compressUtilZip.openZip?.let { zipFile ->
                            return zipFile.getInputStream(zipFile.getFileHeader(relativeName))
                        }
                    } else {
                        openZip?.let { zipFile ->
                            val entry: ZipArchiveEntry? = zipFile.getEntry(relativeName)
                            val zipArchiveEntry =
                                entry
                            if (zipArchiveEntry != null) {
                                return zipFile.getInputStream(zipArchiveEntry)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilZip.streamFor", e)
                }
            }
        }
        return null
    }

    override fun bitmapAt(index: Int): Bitmap? {
        var bytes: ByteArray? = null
        val names: ArrayList<String?>? = if (!this.path.isNullOrEmpty()) pathNames else null
        if (!this.path.isNullOrEmpty() && names != null && index >= 0 && index <= names.size - 1) {
            val bitmap = ImageUtil.cachedBitmapAny(nameAt(index))
            if (ImageUtil.isBitmapOk(bitmap)) {
                return bitmap
            }
            val path = names[index]
            if (path.isNullOrEmpty()) {
                bytes = null
            } else {
                val compressUtilZip = zip2
                try {
                    if (compressUtilZip != null) {
                        val zipFile = compressUtilZip.openZip
                        if (zipFile != null) {
                            val zipInputStream = zipFile.getInputStream(zipFile.getFileHeader(path))
                            val extractedPaths = CompressUtil.extractedPaths
                            try {
                                val byteArrayOutputStream = ByteArrayOutputStream()
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val read = zipInputStream.read(buffer, 0, 8192)
                                    if (read == -1) {
                                        break
                                    }
                                    byteArrayOutputStream.write(buffer, 0, read)
                                }
                                byteArrayOutputStream.flush()
                                byteArrayOutputStream.close()
                                bytes = byteArrayOutputStream.toByteArray()
                            } catch (_: Exception) {
                                bytes = null
                            } catch (_: OutOfMemoryError) {
                                bytes = null
                            }
                            try {
                                zipInputStream.close()
                            } catch (_: Exception) {
                            }
                        } else {
                            bytes = null
                        }
                    } else {
                        val zipFile = openZip
                        val zipArchiveEntry: ZipArchiveEntry? = zipFile?.getEntry(path)
                        if (zipFile != null && zipArchiveEntry != null) {
                            bytes = CompressUtil.readBytes(zipFile.getInputStream(zipArchiveEntry), zipArchiveEntry.size.toInt())
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilZip.bitmapAt", e)
                }
            }
            if (bytes != null) {
                val options = BitmapFactory.Options()
                options.inJustDecodeBounds = true
                BitmapUtil.decodeBytesWith(bytes, bytes.size, options)
                val outWidth = options.outWidth
                val dp48Px = MainApp.dp48
                if (outWidth > dp48Px || options.outHeight > dp48Px) {
                    options.inSampleSize = ImageUtil.sampleSizeFor(outWidth, options.outHeight, dp48Px, dp48Px)
                }
                options.inJustDecodeBounds = false
                return BitmapUtil.decodeBytesWith(bytes, bytes.size, options)
            }
        }
        return null
    }

    override fun archiveType(): Int {
        return 2
    }

    companion object {
        @JvmStatic
        fun canOpen(context: Context?, path: String?): Boolean {
            var inputStream: InputStream?
            var found = false
            if (context == null) {
                return false
            }
            try {
                inputStream = StreamUtil.openUriInput(context, path)
                try {
                    val bytes = ByteArray(2)
                    if (inputStream != null && inputStream.read(
                            bytes,
                            0,
                            2
                        ) == 2 && bytes[0].toInt() == 80 && bytes[1].toInt() == 75
                    ) {
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilZip.canOpen", e)
                }
            } catch (_: Exception) {
                inputStream = null
            }
            if (inputStream != null) {
                try {
                    inputStream.close()
                } catch (_: Exception) {
                }
            }
            return found
        }
    }
}

/** zip4j's header list is a raw Java `List`: typed here, each entry checked. */
/** zip4j's untyped header list as file headers. */
internal fun net.lingala.zip4j.core.ZipFile.headerList(): List<FileHeader?>? = getFileHeaders()?.map { it as FileHeader? }
