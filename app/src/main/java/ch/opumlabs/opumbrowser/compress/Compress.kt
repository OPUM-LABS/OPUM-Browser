package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.graphics.Bitmap
import android.webkit.MimeTypeMap
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressListener
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.subtitle.Subtitle

import java.io.InputStream
import ch.opumlabs.opumbrowser.main.StreamUtil

open class Compress(var context: Context?, var path: String?, var referer: String?) {
    var realFilePath: String? = null
    var loadType: Int = 0
    var charsetName: String? = null
    var password: String? = null
    var pathNames: ArrayList<String?>? = ArrayList()
    var sortItems: ArrayList<SortItem?>? = null
    var entryTotal: Int = 0

    class SortItem {
        var name: String? = null
        var path: String? = null
        var sortKey: String? = null
    }

    open fun open(): Boolean {
        return false
    }

    open fun entryCount(): Int {
        return entryTotal
    }

    open fun syncNames() {
    }

    open fun setNameAt(index: Int, name: String?) {
    }

    open fun replaceName(index: Int, url: String?, name: String?) {
    }

    open fun release() {
        entryTotal = 0
        context = null
        path = null
        referer = null
        realFilePath = null
        loadType = 0
        charsetName = null
        password = null
        pathNames = null
        sortItems = null
    }

    open fun extractTo(target: String?, compressListener: CompressListener?): Boolean {
        return false
    }

    open fun coverBitmap(): Bitmap? {
        return null
    }

    open fun coverStream(): InputStream? {
        return null
    }

    open fun albumCount(): Int {
        val context = this.context ?: return 0
        return DataCmp.instance(context).pathCount()
    }

    open fun albumIndexOf(name: String?): Int {
        val context = this.context ?: return 0
        return DataCmp.instance(context).indexOfPath(name)
    }

    open fun albumItemAt(index: Int): ChildItem? {
        val context = this.context ?: return null
        return DataCmp.instance(context).itemAt(index)
    }

    open fun albumItems(): MutableList<ChildItem?>? {
        val context = this.context ?: return null
        return DataCmp.instance(context).items
    }

    open fun indexOfName(name: String?): Int {
        val names: ArrayList<String?>? = if (name.isNullOrEmpty()) null else pathNames
        if (name.isNullOrEmpty() || names.isNullOrEmpty()) {
            return -1
        }
        if (path.isNullOrEmpty()) {
            return names.indexOf(name)
        }
        val prefix = "${path}/"
        val relativeName = if (name.startsWith(prefix)) name.substring(prefix.length) else null
        if (relativeName.isNullOrEmpty()) {
            return -1
        }
        return names.indexOf(relativeName)
    }

    open fun nameAt(index: Int): String? {
        val pathNames = this.pathNames
        if (pathNames == null || index < 0 || index > pathNames.size - 1) {
            return null
        }
        if (path.isNullOrEmpty()) {
            return pathNames[index]
        }
        return path + "/" + (pathNames[index])
    }

    open fun streamFor(name: String?): InputStream? {
        return null
    }

    open fun bitmapAt(index: Int): Bitmap? {
        return null
    }

    open fun archiveType(): Int {
        return 0
    }

    fun realPath(): String? {
        if (realFilePath.isNullOrEmpty()) {
            realFilePath = CompressUtil.realPath(context, path)
        }
        return realFilePath
    }

    open fun load() {
    }

    companion object {
        @JvmStatic
        fun isDocExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            return isTextExt(ext) || ext == "asv" || ext == "csh" || ext == "doc" || ext == "docm" || ext == "docx" || ext == "dotm" || ext == "dotx" || ext == "h" || ext == "hwp" || ext == "mdb" || ext == "pdf" || ext == "potm" || ext == "potx" || ext == "ppam" || ext == "ppsm" || ext == "ppsx" || ext == "ppt" || ext == "pptm" || ext == "pptx" || ext == "rtf" || ext == "sldm" || ext == "sldx" || ext == "thmx" || ext == "xlam" || ext == "xls" || ext == "xlsb" || ext == "xlsm" || ext == "xlsx" || ext == "xltm" || ext == "xltx"
        }

        @JvmStatic
        fun isImageName(name: String, allowEmpty: Boolean, tarOnly: Boolean): Boolean {
            val dotIndex = if ((allowEmpty && name.isNullOrEmpty())) 0 else name.lastIndexOf('.')
            if ((allowEmpty && name.isNullOrEmpty()) || dotIndex == -1) {
                return false
            }
            var ext = name.substring(dotIndex + 1)
            if (tarOnly) {
                ext = ext.lowercase()
            }
            return isImageExt(ext)
        }

        @JvmStatic
        fun isImageExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            val mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mimeTypeFromExtension.isNullOrEmpty()) {
                return false
            }
            return mimeTypeFromExtension.lowercase().startsWith("image")
        }

        @JvmStatic
        fun isAudioExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            if (ext == "aac") {
                return true
            }
            val mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mimeTypeFromExtension.isNullOrEmpty()) {
                return false
            }
            val lowerCase = mimeTypeFromExtension.lowercase()
            return lowerCase.startsWith("audio") || lowerCase == "application/ogg" || lowerCase == "application/x-ogg"
        }

        @JvmStatic
        fun isPdfName(name: String?): Boolean {
            val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
            if (name.isNullOrEmpty() || dotIndex == -1) {
                return false
            }
            return isPdfExt(name.substring(dotIndex + 1).lowercase())
        }

        @JvmStatic
        fun isPdfExt(ext: String?): Boolean {
            return !ext.isNullOrEmpty() && ext == "pdf"
        }

        @JvmStatic
        fun isSubtitleExt(ext: String?): Boolean {
            var index: Int = 0
            if (ext.isNullOrEmpty()) {
                index = -1
            } else {
                index = 0
                while (index < 10 && ext != Subtitle.EXTENSIONS[index]) {
                    index++
                }
                if (index >= 10) {
                    index = -1
                }
            }
            return index != -1
        }

        @JvmStatic
        fun isSvgName(name: String?): Boolean {
            val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
            if (name.isNullOrEmpty() || dotIndex == -1) {
                return false
            }
            val lowerCase = name.substring(dotIndex + 1).lowercase()
            if (lowerCase.isNullOrEmpty()) {
                return false
            }
            return lowerCase == "svg"
        }

        @JvmStatic
        fun isTextExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            if (isSubtitleExt(ext)) {
                return true
            }
            val mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mimeTypeFromExtension.isNullOrEmpty()) {
                return false
            }
            return mimeTypeFromExtension.lowercase().startsWith("text")
        }

        @JvmStatic
        fun isVideoExt(ext: String?): Boolean {
            if (!ext.isNullOrEmpty() && (ext == "mp4" || ext == "ts" || ext == "webm" || ext == "avi" || ext == "flv" || ext == "mkv" || ext == "mov" || ext == "wmv" || ext == "3gp" || ext == "3gpp" || ext == "3g2" || ext == "3gpp2" || ext == "asf" || ext == "asx" || ext == "avs" || ext == "f4v" || ext == "hlv" || ext == "m1v" || ext == "m4v" || ext == "mp2" || ext == "mpe" || ext == "mpeg" || ext == "mpg" || ext == "mts" || ext == "ogv" || ext == "qt" || ext == "rm" || ext == "rmvb" || ext == "swf" || ext == "tp" || ext == "viv" || ext == "vivo" || ext == "vob" || ext == "wtv" || ext == "yuv")) {
                return true
            }
            if (ext.isNullOrEmpty() || ext.equals("mkv", ignoreCase = true)) {
                return false
            }
            val mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mimeTypeFromExtension.isNullOrEmpty()) {
                return false
            }
            return mimeTypeFromExtension.lowercase().startsWith("video")
        }

        @JvmStatic
        fun isMhtExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            return ext == "mht" || ext == "mhtml"
        }

        @JvmStatic
        fun create(context: Context?, type: Int, path: String?, referer: String?): Compress {
            var inputStream: InputStream?
            var isTar = false
            if (type == 12) {
                return CompressUtilUrl(context, path, referer)
            }
            if (type == 2) {
                return CompressUtilPdf(context, path, null)
            }
            if (!MainUri.isFile(context, path)) {
                return Compress(context, path, referer)
            }
            if (type == 1) {
                if (!CompressUtilZip.canOpen(context, path)) {
                    return Compress(context, path, referer)
                }
                val compressUtilAlbum = CompressUtilAlbum(context, path, null)
                compressUtilAlbum.password = "debug_logger_tag"
                return compressUtilAlbum
            }
            if (type != 3) {
                return Compress(context, path, referer)
            }
            if (CompressUtilZip.canOpen(context, path)) {
                return CompressUtilZip(context, path, null)
            }
            var tarFound = false
            if (context != null) {
                try {
                    inputStream = StreamUtil.openUriInput(context, path)
                    try {
                        if (inputStream != null && inputStream.available() % 512 == 0) {
                            if (inputStream.skip(99L) == 99L) {
                                val bytes = ByteArray(1)
                                isTar = inputStream.read(bytes, 0, 1) == 1 && bytes[0].toInt() == 0
                            }
                            tarFound = isTar
                            try {
                                inputStream.close()
                            } catch (_: Exception) {
                            }
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("Compress.create", e)
                    }
                } catch (_: Exception) {
                    inputStream = null
                }
            }
            return if (tarFound) CompressUtilTar(context, path, null) else Compress(context, path, referer)
        }

        @JvmStatic
        fun isAlbumName(name: String?): Boolean {
            val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
            if (name.isNullOrEmpty() || dotIndex == -1) {
                return false
            }
            return isAlbumExt(name.substring(dotIndex + 1).lowercase())
        }

        @JvmStatic
        fun isAlbumExt(ext: String?): Boolean {
            return !ext.isNullOrEmpty() && ext == "album"
        }

        @JvmStatic
        fun isApkExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            if (ext == "apk") {
                return true
            }
            val mimeTypeFromExtension = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (mimeTypeFromExtension.isNullOrEmpty()) {
                return false
            }
            return mimeTypeFromExtension.lowercase()
                .startsWith("application/vnd.android.package-archive")
        }

        @JvmStatic
        fun isArchiveName(name: String?): Boolean {
            val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
            if (name.isNullOrEmpty() || dotIndex == -1) {
                return false
            }
            return isArchiveExt(name.substring(dotIndex + 1).lowercase())
        }

        @JvmStatic
        fun isArchiveExt(ext: String?): Boolean {
            if (ext.isNullOrEmpty()) {
                return false
            }
            return ext == "zip" || ext == "jar" || ext == "cbz" || ext == "cbr" || ext == "cbt" || ext == "tar"
        }
    }
}
