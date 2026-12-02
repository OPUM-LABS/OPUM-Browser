package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressSort
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.InputStream
import java.util.Collections
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

@Suppress("deprecation")
class CompressUtilTar(context: Context?, path: String?, referer: String?) : Compress(context, path, referer) {
    override fun load() {
        var tarArchiveInputStream: TarArchiveInputStream?
        var index = 0
        entryTotal = 0
        if (path.isNullOrEmpty()) {
            return
        }
        this.sortItems = ArrayList()
        entryTotal = 0
        var nonUtf = true
        try {
            tarArchiveInputStream = openTarStream(path)
            if (tarArchiveInputStream != null) {
                while (true) {
                    try {
                        val tarArchiveEntry = tarArchiveInputStream.nextTarEntry
                        if (tarArchiveEntry == null) {
                            nonUtf = false
                            break
                        }
                        if (!tarArchiveEntry.isDirectory()) {
                            val name = tarArchiveEntry.name
                            val sortItem: SortItem? = if (Compress.isImageName(name, true, true)) CompressUtil.sortItemFor(name) else null
                            if (Compress.isImageName(name, true, true) && sortItem != null) {
                                val sortItems = this.sortItems
                                if (sortItems == null) {
                                    break
                                } else {
                                    sortItems.add(sortItem)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("CompressUtilTar.load", e)
                    }
                }
                try {
                    tarArchiveInputStream.close()
                } catch (_: Exception) {
                }
                if (nonUtf) {
                    this.sortItems = null
                    return
                }
                val sortItems = this.sortItems
                if (sortItems.isNullOrEmpty()) {
                    return
                }
                val size = sortItems.size
                entryTotal = size
                if (size <= 0) return
                val items = this.sortItems ?: return
                if (this.pathNames == null) return
                try {
                    Collections.sort<SortItem?>(items, CompressSort())
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilTar.load", e)
                }
                val sortItemsNow = this.sortItems ?: return
                val itemCount = sortItemsNow.size
                while (index < itemCount) {
                    val sortItem = sortItemsNow[index] as SortItem
                    index++
                    val pathNames: ArrayList<String?>? = this.pathNames
                    if (this.sortItems == null || pathNames == null) {
                        return
                    } else {
                        pathNames.add(sortItem.name)
                    }
                }
                this.sortItems = null
            }
        } catch (_: Exception) {
            tarArchiveInputStream = null
        }
    }

    override fun open(): Boolean {
        var entryTotal: Int = 0
        var found: Boolean = false
        this.entryTotal = 0
        if (path.isNullOrEmpty()) {
            return false
        }
        var tarArchiveInputStream: TarArchiveInputStream? = null
        try {
            tarArchiveInputStream = openTarStream(path)
            if (tarArchiveInputStream == null) {
                return false
            }
            entryTotal = 0
            while (tarArchiveInputStream.nextTarEntry != null) {
                try {
                    entryTotal++
                } catch (_: Exception) {
                    found = true
                }
            }
            found = false
            try {
                tarArchiveInputStream.close()
            } catch (_: Exception) {
            }
            if (found) {
                return false
            }
            this.entryTotal = entryTotal
            return entryTotal > 0
        } catch (_: Exception) {
            return false
        }
    }

    fun openTarStream(path: String?): TarArchiveInputStream? {
        var nonUtf: Boolean = false
        var tarArchiveInputStream: TarArchiveInputStream? = null
        if (path.isNullOrEmpty()) {
            return null
        }
        try {
            if (charsetName.isNullOrEmpty()) {
                charsetName = MainConst.defaultCharset
            }
            nonUtf = false
            tarArchiveInputStream = TarArchiveInputStream(StreamUtil.openUriInput(context, path), charsetName)
        } catch (_: Exception) {
            nonUtf = "UTF-8" != charsetName
        }
        if (!nonUtf) {
            return tarArchiveInputStream
        }
        try {
            charsetName = "UTF-8"
            return TarArchiveInputStream(StreamUtil.openUriInput(context, path), charsetName)
        } catch (_: Exception) {
            return tarArchiveInputStream
        }
    }

    override fun streamFor(name: String?): InputStream? {
        val tarArchiveInputStream: TarArchiveInputStream?
        var tarArchiveEntry: TarArchiveEntry?
        if (name.isNullOrEmpty()) {
            return null
        }
        val dirPrefix = "${path}/"
        val relName: String = if (name.startsWith(dirPrefix)) name.substring(dirPrefix.length) else return null
        if (relName.isNullOrEmpty()) {
            return null
        }
        try {
            tarArchiveInputStream = openTarStream(path)
            if (tarArchiveInputStream == null) {
                return null
            }
            while (true) {
                try {
                    tarArchiveEntry = tarArchiveInputStream.nextTarEntry
                    if (tarArchiveEntry != null) {
                        if (relName == tarArchiveEntry.name) {
                            return tarArchiveInputStream
                        }
                        continue
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilTar.streamFor", e)
                }
                try {
                    tarArchiveInputStream.close()
                } catch (_: Exception) {
                }
                return null
            }
        } catch (_: Exception) {
            return null
        }
    }

    override fun bitmapAt(index: Int): Bitmap? {
        var tarArchiveInputStream: TarArchiveInputStream?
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
                tarArchiveInputStream = null
                try {
                    tarArchiveInputStream = openTarStream(this.path)
                    if (tarArchiveInputStream != null) {
                        while (true) {
                            val tarArchiveEntry = tarArchiveInputStream.nextTarEntry
                            if (tarArchiveEntry == null) {
                                break
                            }
                            if (path == tarArchiveEntry.name) {
                                bytes = CompressUtil.readBytes(
                                    tarArchiveInputStream,
                                    tarArchiveEntry.size.toInt()
                                )
                                break
                            }
                        }
                    }
                } catch (_: Exception) {
                    bytes = null
                } finally {
                    if (tarArchiveInputStream != null) {
                        try {
                            tarArchiveInputStream.close()
                        } catch (_: Exception) {
                        }
                    }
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
}
