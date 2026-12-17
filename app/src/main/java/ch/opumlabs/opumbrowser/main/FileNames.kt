package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.START_URL
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.graphics.ColorUtils
import androidx.webkit.URLUtilCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isAlbumExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isApkExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isAudioExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isMhtExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isPdfExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isVideoExt
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.AppIntents.restartLater
import ch.opumlabs.opumbrowser.main.ColorUtil.isLightColor
import ch.opumlabs.opumbrowser.main.MainUtil.MessageToastTask
import ch.opumlabs.opumbrowser.main.MainUtil.appVersion
import ch.opumlabs.opumbrowser.main.MainUtil.cancelToast
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.lastIndexOfCharIn
import ch.opumlabs.opumbrowser.main.TextFormat.parseFloatSafe
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.TextFormat.parseLongSafe
import ch.opumlabs.opumbrowser.main.TextFormat.sizeTextShort
import ch.opumlabs.opumbrowser.main.TextFormat.timestampName
import ch.opumlabs.opumbrowser.main.TextFormat.trimSpaceDash
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.isOfflineMht
import ch.opumlabs.opumbrowser.main.UrlSites.isTumblrMedia
import ch.opumlabs.opumbrowser.main.UrlUtil.mimeForUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.offlineUrlFor
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.subtitle.Subtitle
import ch.opumlabs.opumbrowser.ui.state.AppState
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.Array
import kotlin.Boolean
import kotlin.CharSequence
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.also
import kotlin.arrayOf
import kotlin.floatArrayOf
import kotlin.math.max
import kotlin.plus
import kotlin.times
import kotlin.toString
import org.apache.commons.text.StringEscapeUtils

object FileNames {
    /** Emoji and symbol characters left out of file names; and characters a file name may not hold. Built once. */
    private val NAME_SYMBOLS by lazy {
        listOf(
            "[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]&&[^()-]+", "\\p{InEmoticons}&&[^()-]+", "\\p{So}&&[^()-]+",
            "\\p{InMiscellaneousSymbolsAndPictographs}&&[^()-]+",
        ).map { it.toRegex() }
    }
    private val NAME_FORBIDDEN = "[\\\\/:*?\"<>|]".toRegex()

    @JvmStatic
    fun parseColorText(valueText: String?): Int {
        var valueText = valueText
        var length = if (valueText != null) valueText.length else 0
        if (valueText != null && length != 0) {
            if (length != 3 || "btc" != valueText) {
                try {
                    if (valueText[0] == '#') {
                        val commaIndex = valueText.indexOf(',')
                        if (commaIndex == 4 || commaIndex == 7) {
                            val hexPart = valueText.substring(0, commaIndex)
                            if (!hexPart.isNullOrEmpty()) {
                                length = hexPart.length
                                valueText = hexPart
                            }
                        }
                        if (length == 4) {
                            val red = valueText.substring(1, 2)
                            val green = valueText.substring(2, 3)
                            val blue = valueText.substring(3, 4)
                            valueText =
                                "#" + red + red + green + green + blue + blue
                        }
                    } else if (valueText.startsWith("rgb")) {
                        if (valueText.startsWith("a(", 3)) {
                            val rgbaParts: Array<String> =
                                valueText.substring(5, length - 1).split(",")
                                    .dropLastWhile { it.isEmpty() }.toTypedArray()
                            if (rgbaParts.size == 4) {
                                val rgbaColor = Color.rgb(
                                    parseIntSafe(rgbaParts[0].trim { it <= ' ' }),
                                    parseIntSafe(rgbaParts[1].trim { it <= ' ' }),
                                    parseIntSafe(rgbaParts[2].trim { it <= ' ' })
                                )
                                if ((!AppState.darkUi || rgbaColor != 0xFF000000.toInt()) && !isLightColor(rgbaColor)) {
                                    return rgbaColor
                                }
                            }
                        } else if (valueText.startsWith("(", 3)) {
                            val rgbParts: Array<String> =
                                valueText.substring(4, length - 1).split(",")
                                    .dropLastWhile { it.isEmpty() }.toTypedArray()
                            if (rgbParts.size == 3) {
                                val rgbColor = Color.rgb(
                                    parseIntSafe(rgbParts[0].trim { it <= ' ' }),
                                    parseIntSafe(rgbParts[1].trim { it <= ' ' }),
                                    parseIntSafe(rgbParts[2].trim { it <= ' ' })
                                )
                                if ((!AppState.darkUi || rgbColor != 0xFF000000.toInt()) && !isLightColor(rgbColor)) {
                                    return rgbColor
                                }
                            }
                        }
                    } else if (valueText.startsWith("hsl(")) {
                        val hslParts: Array<String> =
                            valueText.substring(4, length - 1).split(",")
                                .dropLastWhile { it.isEmpty() }.toTypedArray()
                        if (hslParts.size == 3) {
                            var saturation = hslParts[1].trim { it <= ' ' }
                            if (saturation.endsWith("%")) {
                                saturation = saturation.substring(0, saturation.length - 1)
                            }
                            var lightness = hslParts[2].trim { it <= ' ' }
                            if (lightness.endsWith("%")) {
                                lightness = lightness.substring(0, lightness.length - 1)
                            }
                            val hslColor =
                                ColorUtils.HSLToColor(
                                    floatArrayOf(
                                        parseIntSafe(hslParts[0].trim { it <= ' ' }).toFloat(),
                                        parseFloatSafe(saturation),
                                        parseFloatSafe(lightness)
                                    )
                                )
                            if ((!AppState.darkUi || hslColor != 0xFF000000.toInt()) && !isLightColor(hslColor)) {
                                return hslColor
                            }
                        }
                    }
                    val color = Color.parseColor(valueText)
                    if ((!AppState.darkUi || color != 0xFF000000.toInt()) && !isLightColor(color)) {
                        return color
                    }
                } catch (e: Exception) {
                    AppLog.skipped("FileNames.parseColorText", e)
                }
            } else if (!AppState.darkUi) {
                return 0xFF000000.toInt()
            }
        }
        return 0
    }

    @JvmStatic
    fun filesSubdir(context: Context?, subdir: String?): String? {
        if (context == null || subdir == null) {
            return null
        }
        val file = File(context.filesDir, subdir)
        if (file.isDirectory() || file.mkdir()) {
            return file.path
        }
        return null
    }

    @JvmStatic
    fun uniqueFile(file: File): File? {
        if (!file.isDirectory()) {
            return file
        }
        val fileArrListFiles = file.listFiles()
        var found: File? = null
        if (fileArrListFiles != null && fileArrListFiles.isNotEmpty()) {
            var lastSize: Long = 0
            for (entry in fileArrListFiles) {
                var child: File? = entry
                if (entry.isDirectory()) {
                    child = FileNames.uniqueFile(entry)
                }
                if (child != null) {
                    val length = child.length()
                    if (length > lastSize) {
                        found = child
                        lastSize = length
                    }
                }
            }
        }
        return found
    }

    @JvmStatic
    fun feedbackText(context: Context?, path: String?): String {
        val sb = StringBuilder()
        if (path != null && START_URL != path) {
            sb.append(path)
            sb.append("\n\n")
        }
        sb.append("-- App ")
        sb.append(appVersion(context))
        sb.append(", Android ")
        sb.append(Build.VERSION.RELEASE)
        val webViewHint: Int = AppState.webViewHint
        if (webViewHint == 1) {
            sb.append(". --\n\n")
        } else if (webViewHint == 2) {
            sb.append(" --\n\n")
        } else {
            sb.append(".. --\n\n")
        }
        return sb.toString()
    }

    @JvmStatic
    fun isRootPath(pageUrl: String?): Boolean {
        val host = hostOf(pageUrl, true)
        var length = if (host == null) 0 else host.length
        if (host == null || length == 0) {
            return false
        }
        val schemeEnd = length + 1
        val pageUrlSize = (pageUrl ?: return false).length
        val slashIndex = pageUrl.indexOf('/', schemeEnd)
        return schemeEnd >= pageUrlSize || slashIndex == -1 || slashIndex + 1 == pageUrlSize
    }

    @JvmStatic
    fun downFilePath(context: Context?, path: String?): String? {
        if (context == null || path.isNullOrEmpty()) {
            return null
        }
        return filesSubdir(context, ".down") + "/" + Md5FileNameGenerator().generate(path)
    }

    @JvmStatic
    fun lastSeparatorBefore(end: Int, text: String?): Int {
        val length = if (text != null) text.length else 0
        if (text != null && length != 0 && end >= 0 && end <= length) {
            return max(
                max(text.lastIndexOf('/', end), text.lastIndexOf('?', end)),
                max(text.lastIndexOf('=', end), text.lastIndexOf('&', end))
            )
        }
        return -1
    }

    @JvmStatic
    fun fileNumberSuffix(lowerCase: String?): String? {
        var index = -1
        val length = if (lowerCase != null) lowerCase.length else 0
        if (lowerCase != null && length != 0) {
            var dotIndex = lowerCase.lastIndexOf('.')
            while (dotIndex > 0 && dotIndex < length) {
                val lastDigit = dotIndex - 1
                if (lowerCase[lastDigit] >= '0' && lowerCase[lastDigit] <= '9' && length != 0 && lastDigit > 0) {
                    var digitPos = lastDigit
                    while (digitPos > 0) {
                        val prevPos = digitPos - 1
                        if (lowerCase[prevPos] < '0' || lowerCase[prevPos] > '9') {
                            break
                        }
                        digitPos--
                    }
                    if (digitPos > 0 && lowerCase[digitPos - 1] != '.') {
                        index = lastDigit
                        break
                    }
                }
                dotIndex = lowerCase.lastIndexOf('.', lastDigit)
            }
        }
        if (index <= 0 || lowerCase == null) {
            return lowerCase
        }
        val afterDigits = index + 1
        while (index > 0) {
            val beforePos = index - 1
            if (lowerCase[beforePos] < '0' || lowerCase[beforePos] > '9') {
                break
            }
            index--
        }
        val sb = StringBuilder()
        if (index > 0) {
            sb.append(lowerCase.substring(0, index))
        }
        if (afterDigits < lowerCase.length) {
            sb.append(lowerCase.substring(afterDigits))
        }
        return sb.toString()
    }

    @JvmStatic
    fun archiveIconFor(name: String?): Int {
        val lowerExt = lowerExtOf(name)
        if (lowerExt.isNullOrEmpty()) {
            return 43
        }
        if (isMhtExt(lowerExt)) {
            return 31
        }
        if (isImageExt(lowerExt)) {
            return 4
        }
        if (isVideoExt(lowerExt)) {
            return 5
        }
        if (isAudioExt(lowerExt)) {
            return 6
        }
        return if (Compress.isDocExt(lowerExt)) 7 else 43
    }

    @JvmStatic
    fun nextFileInFolder(filePath: String?): String? {
        var baseName: String?
        var index: Int
        if (filePath.isNullOrEmpty()) {
            return filePath
        }
        val file = File(filePath)
        val parentDir = file.parentFile ?: return filePath
        val fileArrListFiles = parentDir.listFiles()
        if (fileArrListFiles == null || fileArrListFiles.isEmpty()) {
            return filePath
        }
        val path = parentDir.path
        val name = file.name
        val dotIndex = name.lastIndexOf('.')
        var ext = ""
        if (dotIndex != -1) {
            baseName = name.substring(0, dotIndex)
            if (dotIndex < name.length) {
                ext = name.substring(dotIndex)
            }
        } else {
            baseName = name
        }
        val numberStart = if (!baseName.endsWith(")")) 0 else baseName.lastIndexOf(" (")
        if (!baseName.endsWith(")") || numberStart == -1 || numberStart >= baseName.length - 3) {
            index = 1
        } else {
            try {
                index = baseName.substring(numberStart + 2, baseName.length - 1).toInt()
                try {
                    baseName = name.substring(0, numberStart)
                } catch (e: Exception) {
                    AppLog.skipped("FileNames.nextFileInFolder", e)
                }
            } catch (_: Exception) {
                index = 1
            }
        }
        // the next "name (n).ext" no file in the folder already has
        val taken = HashSet<String>()
        for (f in fileArrListFiles) taken.add(f.name.lowercase())
        while (true) {
            index++
            val candidate = baseName + " (" + index + ")" + ext
            if (candidate.lowercase() !in taken) return path + "/" + candidate
        }
    }

    @JvmStatic
    fun archiveKindOf(name: String?): Int {
        val lowerExt = lowerExtOf(name)
        if (lowerExt.isNullOrEmpty()) {
            return R.drawable.outline_draft_black_24
        }
        if (isAlbumExt(lowerExt)) {
            return R.drawable.outline_local_library_black_24
        }
        if (isPdfExt(lowerExt)) {
            return R.drawable.outline_picture_as_pdf_black_24
        }
        if (Compress.isArchiveExt(lowerExt)) {
            return R.drawable.outline_folder_zip_black_24
        }
        if (isImageExt(lowerExt)) {
            return R.drawable.outline_image_black_24
        }
        if (isVideoExt(lowerExt)) {
            return R.drawable.baseline_play_arrow_black_24
        }
        if (isAudioExt(lowerExt)) {
            return R.drawable.baseline_music_note_black_24
        }
        if (Compress.isDocExt(lowerExt)) {
            return R.drawable.outline_description_black_24
        }
        if (isMhtExt(lowerExt)) {
            return R.drawable.outline_public_black_24
        }
        return if (isApkExt(lowerExt)) R.drawable.outline_android_black_24 else R.drawable.outline_draft_black_24
    }

    @JvmStatic
    fun uniqueName(names: Collection<String?>?, name: String?): String? {
        if (names.isNullOrEmpty() || !names.contains(name)) {
            return name
        }
        var index = 1
        do {
            index++
        } while (names.contains(name + " (" + index + ")"))
        return name + " (" + index + ")"
    }

    @JvmStatic
    fun appContextOf(context: Context?): Context? {
        return context?.applicationContext ?: context
    }

    @JvmStatic
    fun baseNameAndExt(name: String?): String? {
        var baseName: String?
        if (name.isNullOrEmpty()) {
            return null
        }
        val dotIndex = name.lastIndexOf('.')
        var extPos = 0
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
                val readTimeout =
                    baseName.substring(numberStart + 2, baseName.length - 1).toInt()
                try {
                    baseName = name.substring(0, numberStart)
                } catch (e: Exception) {
                    AppLog.skipped("FileNames.baseNameAndExt", e)
                }
                extPos = readTimeout
            } catch (e: Exception) {
                AppLog.skipped("FileNames.baseNameAndExt", e)
            }
        }
        return baseName + " (" + (extPos + 1) + ")" + ext
    }

    @JvmStatic
    fun imageTypeOf(path: String?): String {
        if (path.isNullOrEmpty()) {
            return "jpg"
        }
        val options = BitmapFactory.Options()
        options.inJustDecodeBounds = true
        try {
            BitmapFactory.decodeFile(path, options)
        } catch (e: Exception) {
            AppLog.skipped("FileNames.imageTypeOf", e)
        } catch (_: OutOfMemoryError) {
        }
        val outMimeType = options.outMimeType
        if (outMimeType.isNullOrEmpty()) {
            return "jpg"
        }
        val lowerCase = outMimeType.lowercase()
        if (lowerCase.contains("gif")) {
            return "gif"
        }
        if (lowerCase.contains("png")) {
            return "png"
        }
        return if (lowerCase.contains("ico")) "ico" else "jpg"
    }

    /**
     * File extension of the last path segment of `url` (ignoring query and fragment), or null.
     * Upper-cased with `upper`; mixed-case extensions are otherwise lower-cased. "gif" urls that
     * are really mp4 (`.gif?type=mp4`) report mp4.
     */
    @JvmStatic
    fun fileExtOf(url: String?, upper: Boolean): String? {
        var ext: String? = null
        var end = if (url != null) url.length else 0
        if (url != null && end != 0) {
            try {
                val query = url.indexOf('?')
                if (query >= 0) {
                    end = query
                }
                var slash = url.lastIndexOf('/', end)
                if (slash < 0) {
                    slash = 0
                }
                val hash = lastIndexOfCharIn(url, '#', slash, end)
                if (hash > slash && hash < end) {
                    end = hash
                }
                val dot = lastIndexOfCharIn(url, '.', slash, end)
                if (dot >= slash) {
                    val start = dot + 1
                    var hasUpper = false
                    var pos = start
                    while (pos < end) {
                        val c = url[pos]
                        if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                            pos++
                            continue
                        }
                        if (c >= 'A' && c <= 'Z') {
                            hasUpper = true
                            pos++
                            continue
                        }
                        end = pos
                        break
                        pos++
                    }
                    if (end > start) {
                        ext = url.substring(start, end)
                        if (upper) {
                            ext = ext.uppercase()
                        } else if (hasUpper) {
                            ext = ext.lowercase()
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("FileNames.fileExtOf", e)
            }
        }
        if (ext.isNullOrEmpty()) {
            return null
        }
        if (url == null) {
            return null
        }
        if ((if (upper) "GIF" else "gif") == ext && url.lowercase().contains(".gif?type=mp4")) {
            return if (upper) "MP4" else "mp4"
        }
        return ext
    }

    @JvmStatic
    fun dataUriExt(url: String?): String {
        if (url.isNullOrEmpty() || !url.startsWith("data:image/")) {
            return "jpg"
        }
        val semicolon = url.indexOf(';', 11)
        return if (semicolon <= 11) "jpg" else url.substring(11, semicolon)
    }

    /**
     * Suggested file name for downloading `url` with the given Content-Disposition and mime
     * type. Fixes up the extension to match the media type (and subtitle files), and with
     * `clean` strips characters that are not allowed in file names.
     */
    @JvmStatic
    fun guessDownloadName(url: String?, disposition: String?, mime: String?, clean: Boolean): String? {
        var mime = mime
        if (url.isNullOrEmpty()) {
            return null
        }
        var urlExt: String? = null
        if ("video/*" == mime) {
            // A "video" that is really an audio file.
            if (url.endsWith(".aac")) {
                mime = "audio/aac"
            } else if (url.endsWith(".mp3")) {
                mime = "audio/mp3"
            } else {
                urlExt = fileExtOf(url, false)
                if ("aac" == urlExt) {
                    mime = "audio/aac"
                } else if ("mp3" == urlExt) {
                    mime = "audio/mp3"
                }
            }
        }
        var subExt: String? = null
        if (mime.isNullOrEmpty() || mime.startsWith("video") || mime.startsWith("text")) {
            subExt = subtitleExt(url, urlExt)
            if (!subExt.isNullOrEmpty()) {
                mime = "text/*"
            }
        }
        var name = dispositionFileName(disposition)
        // The server's name is decoded already: decoding it again would turn "%25xx" text into other letters
        val fromDisposition = !name.isNullOrEmpty()
        if (name.isNullOrEmpty()) {
            if (mime.isNullOrEmpty()) {
                mime = mimeForPath(url)
            }
            name = URLUtilCompat.guessFileName(
                url,
                disposition,
                if (!mime.isNullOrEmpty() && mime.endsWith("octet-stream")) null else mime
            )
        } else if (mime.isNullOrEmpty()) {
            mime = mimeForUrl(name)
        }
        if ("downloadfile.bin" == name && !urlExt.isNullOrEmpty()) {
            // Use the path segment before the extension, e.g. ".../name/aac" style urls.
            val path = urlDecode(url)
            val at = if (!path.isNullOrEmpty()) path.lastIndexOf(urlExt) else 0
            val slash = if (!path.isNullOrEmpty() && at > 0 && at < url.length) path.lastIndexOf('/', at - 1) else 0
            if (!path.isNullOrEmpty() && at > 0 && at < url.length && slash > 0 && slash + 1 < at - 1) {
                val segment = path.substring(slash + 1, at - 1)
                if (!segment.isNullOrEmpty()) {
                    name = segment
                }
            }
        }
        if (clean) {
            name = if (fromDisposition && name != null) cleanName(name) else safeFileName(name)
        }
        if (name.isNullOrEmpty() || mime.isNullOrEmpty()) {
            return timestampName(null, null)
        }
        if (!subExt.isNullOrEmpty()) {
            return if (isSubtitleExt(lowerExtOf(name))) name else FileNames.withExt(name, subExt)
        }
        if (mime.startsWith("image")) {
            val ext = lowerExtOf(name)
            if ("gifv" == ext) {
                return FileNames.withExt(name, "gif")
            }
            if (!isImageExt(ext)) {
                val sub = if (mime.length > 6) mime.substring(6) else null
                return FileNames.withExt(name, if (sub != null && isImageExt(sub)) sub else "jpg")
            }
        } else if (mime.startsWith("video")) {
            if (!isVideoExt(lowerExtOf(name))) {
                val sub = if (mime.length > 6) mime.substring(6) else null
                return FileNames.withExt(name, if (sub != null && isVideoExt(sub)) sub else "mp4")
            }
        } else if (mime.startsWith("audio") && !isAudioExt(lowerExtOf(name))) {
            val sub = if (mime.length > 6) mime.substring(6) else null
            return FileNames.withExt(name, if (sub != null && isAudioExt(sub)) sub else "mp3")
        }
        return name
    }

    /** Subtitle extension (without dot) of `url`, or null.  */
    private fun subtitleExt(url: String?, urlExt: String?): String? {
        if (url.isNullOrEmpty()) {
            return null
        }
        for (dotted in Subtitle.DOT_EXTENSIONS) {
            if (url.endsWith(dotted)) {
                return dotted.substring(1)
            }
        }
        val ext = if (urlExt.isNullOrEmpty()) fileExtOf(url, false) else urlExt
        if (ext.isNullOrEmpty()) {
            return null
        }
        for (known in Subtitle.EXTENSIONS) {
            if (ext == known) {
                return known
            }
        }
        return null
    }

    /** Replaces (or adds) the extension of `name`.  */
    private fun withExt(name: String?, ext: String?): String {
        var name = name.orEmpty()
        val dot = name.lastIndexOf('.')
        if (dot != -1) {
            name = name.substring(0, dot)
        }
        return name + "." + ext
    }

    @JvmStatic
    fun positionText(count: Int, index: Int): String {
        if (count == 0) {
            return "0 / 0"
        }
        return (index + 1).toString() + " / " + count
    }

    @JvmStatic
    fun fileExtFromName(name: String?, lower: Boolean): String? {
        var extEnd: Int = 0
        val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
        if (name.isNullOrEmpty() || dotIndex == -1) {
            return null
        }
        val fileExt = fileExtOf(name.substring(dotIndex), false)
        if (fileExt.isNullOrEmpty() || fileExt.length > 4) {
            val queryIndex = name.lastIndexOf('?', dotIndex)
            if (queryIndex == -1) {
                return null
            }
            return fileExtFromName(name.substring(0, queryIndex), lower)
        }
        if (lower) {
            if (fileExt == "jpeg" || fileExt == "jpe") {
                return "jpg"
            }
            if (!isImageExt(fileExt)) {
                if (UrlSites.isTumblrMedia(name)) {
                    if ("gifv" == fileExt) {
                        return "gif"
                    }
                    if ("pnj" == fileExt) {
                        return "png"
                    }
                }
                return null
            }
        } else if (!isImageExt(fileExt)) {
            val extEnd = name.lastIndexOf('?', dotIndex)
            if (extEnd != -1) {
                return fileExtFromName(name.substring(0, extEnd), lower)
            }
        }
        return fileExt
    }

    @JvmStatic
    fun backupDirPath(context: Context?, secret: Boolean, backdropLandscape: Boolean): String? {
        if (backdropLandscape) {
            if (!MainApp.backLandPath.isNullOrEmpty()) {
                return MainApp.backLandPath
            }
            if (!MainApp.backLandPath2.isNullOrEmpty()) {
                val backLandPath: String? = MainApp.backLandPath2
                MainApp.backLandPath = backLandPath
                return backLandPath
            }
        } else {
            if (!MainApp.backPortPath.isNullOrEmpty()) {
                return MainApp.backPortPath
            }
            if (!MainApp.backPortPath2.isNullOrEmpty()) {
                val backPortPath: String? = MainApp.backPortPath2
                MainApp.backPortPath = backPortPath
                return backPortPath
            }
        }
        if (context == null) return null
        val filesDir = context.filesDir ?: return null
        val path = filesDir.path
        if (path.isNullOrEmpty()) {
            return null
        }
        val backDir = "$path/.back/"
        MainApp.backPortPath = backDir + if (secret) "sec_port.jpg" else "back.jpg"
        val landPath = backDir + if (secret) "sec_land.jpg" else "nor_land.jpg"
        MainApp.backLandPath = landPath
        return if (backdropLandscape) landPath else MainApp.backPortPath
    }

    @JvmStatic
    fun extOf(name: String?): String? {
        val dotIndex = if (name.isNullOrEmpty()) 0 else name.lastIndexOf('.')
        val extStart = if (name.isNullOrEmpty() || dotIndex == -1) 0 else (dotIndex + 1)
        if (name.isNullOrEmpty() || dotIndex == -1 || extStart >= name.length) {
            return null
        }
        val ext = name.substring(extStart)
        if (ext.isNullOrEmpty()) {
            return null
        }
        val trimmedExt = ext.trim { it <= ' ' }
        if (trimmedExt.isNullOrEmpty()) {
            return null
        }
        return trimmedExt
    }

    @JvmStatic
    fun backupDirPath2(context: Context?, secret: Boolean, land: Boolean): String? {
        if (land) {
            if (!MainApp.backLandPath2.isNullOrEmpty()) {
                return MainApp.backLandPath2
            }
        } else if (!MainApp.backPortPath2.isNullOrEmpty()) {
            return MainApp.backPortPath2
        }
        val filesDir = filesSubdir(context, ".back")
        if (filesDir.isNullOrEmpty()) {
            return null
        }
        val backDir = "$filesDir/"
        MainApp.backPortPath2 = backDir + if (secret) "sec_port.jpg" else "back.jpg"
        val landPath = backDir + if (secret) "sec_land.jpg" else "nor_land.jpg"
        MainApp.backLandPath2 = landPath
        return if (land) landPath else MainApp.backPortPath2
    }

    @JvmStatic
    fun lowerExtOf(name: String?): String? {
        val ext = extOf(name) ?: return null
        return ext.lowercase()
    }

    @JvmStatic
    fun shareText(activity: Activity?, path: String?, name: String?): Boolean {
        if (activity != null && !path.isNullOrEmpty()) {
            try {
                val intent = Intent(Intent.ACTION_SEND)
                intent.type = "text/plain"
                intent.putExtra(Intent.EXTRA_TEXT, path)
                if (!name.isNullOrEmpty()) {
                    intent.putExtra(Intent.EXTRA_TITLE, name)
                    intent.putExtra(Intent.EXTRA_SUBJECT, name)
                }
                intent.putExtra("EXTRA_IN_APP", true)
                activity.startActivity(
                    Intent.createChooser(
                        intent,
                        activity.getString(R.string.share)
                    )
                )
                return true
            } catch (_: ActivityNotFoundException) {
                showToast(activity, R.string.apps_none)
            } catch (_: Exception) {
                showToast(activity, R.string.not_supported)
                return false
            }
        }
        return false
    }

    @JvmStatic
    fun upperExtOf(name: String?): String? {
        val ext = extOf(name) ?: return null
        return ext.uppercase()
    }

    @JvmStatic
    fun backupItemName(count: Int, index: Int, part: Int, path: String?): String? {
        if (path.isNullOrEmpty()) {
            return null
        }
        return path + "." + count + "." + index + "." + part + ".b"
    }

    @JvmStatic
    fun pageTitleForFile(context: Context?, fileSourceUrl: String?): String? {
        var length: Int = 0
        var cursor: Cursor?
        if (!isOfflineMht(fileSourceUrl)) {
            return fileSourceUrl
        }
        val dbBookPage = DbBookPage.cached
        var pageUrl: String? = null
        val underscore = if (context != null && !fileSourceUrl.isNullOrEmpty()) fileSourceUrl.lastIndexOf('_') else 0
        val index = if (context != null && !fileSourceUrl.isNullOrEmpty() && underscore >= 0) (underscore + 1) else 0
        if (context != null && !fileSourceUrl.isNullOrEmpty() && underscore >= 0 && index < ((fileSourceUrl.length - 4).also { length = it })) {
            val savedTime = parseLongSafe(fileSourceUrl.substring(index, length))
            if (savedTime != 0L) {
                try {
                    cursor = DbUtil.queryById(
                        DbBookPage.get(context).writableDatabase,
                        "DbBookPage_table",
                        arrayOf<String?>("_url"),
                        savedTime
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                pageUrl = cursor.getString(cursor.getColumnIndexOrThrow("_url"))
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("FileNames.pageTitleForFile", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
        }
        return if (pageUrl.isNullOrEmpty()) offlineUrlFor(fileSourceUrl) else pageUrl
    }

    @JvmStatic
    fun scriptNameFor(context: Context?, url: String?): String? {
        val length = if (url != null) url.length else 0
        if (url != null && length != 0) {
            if (length <= 13 || !url.startsWith("userscript://")) {
                val fileName =
                    if (URLUtil.isNetworkUrl(url)) guessDownloadName(url, null, null, true) else parentPathOf(context, url)
                val nameLength = if (fileName == null) 0 else fileName.length
                if (fileName == null || nameLength == 0) {
                    return fileName
                }
                val userJsIndex = fileName.lastIndexOf(".user.js")
                if (userJsIndex > 0 && userJsIndex < nameLength) {
                    return fileName.substring(0, userJsIndex)
                }
                val dotIndex = fileName.lastIndexOf('.')
                return if (dotIndex <= 0 || dotIndex >= nameLength) fileName else fileName.substring(
                    0,
                    dotIndex
                )
            }
            val tail = url.substring(13)
            if (!tail.isNullOrEmpty()) {
                return if (!tail.startsWith("user.")) tail else ("U" + tail.substring(
                    1
                ))
            }
        }
        return url
    }

    @JvmStatic
    fun filterFilePath(context: Context?, path: String?): String? {
        if (context == null || path.isNullOrEmpty()) {
            return null
        }
        return filesSubdir(context, ".filter") + "/" + Md5FileNameGenerator().generate(path)
    }

    @JvmStatic
    fun hasImageExtAt(length: Int, pageUrl: String): Boolean {
        val index = length - 4
        if (pageUrl[index] == '.') {
            val extStart = length - 3
            return pageUrl.startsWith("jpg", extStart) || pageUrl.startsWith("png", extStart) || pageUrl.startsWith(
                "gif",
                extStart
            )
        }
        if (pageUrl[length - 5] == '.') {
            return pageUrl.startsWith("webp", index) || pageUrl.startsWith("jpeg", index)
        }
        return false
    }

    @JvmStatic
    fun replaceExt(cleaned: String?, ext: String?): String? {
        if (cleaned.isNullOrEmpty() || ext.isNullOrEmpty()) {
            return null
        }
        if (cleaned.length <= ext.length) {
            return cleaned + ext
        }
        val dotIndex = cleaned.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex >= cleaned.length) {
            return cleaned + ext
        }
        val oldExt = cleaned.substring(dotIndex)
        if (oldExt.isNullOrEmpty()) {
            return cleaned + ext
        }
        if (oldExt == ext) {
            return cleaned
        }
        return if (oldExt.length > 4) (cleaned + ext) else (cleaned.substring(
            0,
            dotIndex
        ) + ext)
    }

    @JvmStatic
    fun isImagePath(url: String?): Boolean {
        // the part after '#' never changes what is loaded: Wikipedia's image viewer puts a file name there
        // ("…/Matterhorn#/media/File:x.jpg"), which made a whole article count as an image (its viewport was replaced)
        val pageUrl = url?.substringBefore('#')
        val length = if (pageUrl == null) 0 else pageUrl.length
        if (pageUrl == null || length < 10) {
            return false
        }
        if (pageUrl.startsWith("data:image/") || hasImageExtAt(length, pageUrl)) {
            return true
        }
        val queryIndex = pageUrl.indexOf('?')
        if (queryIndex < 10) {
            return false
        }
        return hasImageExtAt(queryIndex, pageUrl)
    }

    /**
     * The name to show for the file at [address] (a path, a web or a content address): the name its provider gives,
     * since a content address often ends in a mere number, else the address's last part. Not on the main thread.
     */
    fun shownName(context: Context, address: String?): String? {
        if (address.isNullOrEmpty()) return null
        val uri = try { android.net.Uri.parse(address) } catch (_: Exception) { null }
        if (uri?.scheme == "content") {
            val given = try {
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            } catch (_: Exception) {
                null
            }
            if (!given.isNullOrBlank()) return given
        }
        val plain = if (uri?.scheme?.startsWith("http") == true) address.substringBefore('#').substringBefore('?') else address
        return android.net.Uri.decode(plain).trimEnd('/').substringAfterLast('/').ifEmpty { address }
    }

    /** A name for the copy of the picture at [address], without an ending; not on the main thread. */
    fun copyName(context: Context, address: String?, alpha: Boolean): String? {
        if (address?.startsWith("content://") == true) {
            shownName(context, address)?.let(::stripExtension)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return stripExtension(guessDownloadName(address, null, if (alpha) "image/png" else "image/jpg", true))
    }

    /** Writes [text] as the file [name] into the app's cache, to share it; its path, null when that fails. */
    fun shareCopy(context: Context, name: String, text: String): String? = try {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        File(folder, name.replace('/', '_')).apply { writeText(text) }.path
    } catch (e: Exception) {
        AppLog.skipped("FileNames.shareCopy", e)
        null
    }

    @JvmStatic
    fun parentPathOf(context: Context?, dir: String?): String? {
        var index: Int
        val length = if (dir == null) 0 else dir.length
        if (dir == null || length == 0) {
            return null
        }
        if (context != null && MainUri.isContentUri(dir)) {
            return MainUri.treeDisplayPath(context, dir)
        }
        var trimmedLength = length
        while (true) {
            index = trimmedLength - 1
            if (index <= 0 || dir[index] != '/') {
                break
            }
            trimmedLength--
        }
        if (trimmedLength > 1) {
            val lastSlash = dir.lastIndexOf('/', index)
            val nameStart = if (lastSlash >= 0) (lastSlash + 1) else 0
            if (lastSlash >= 0 && nameStart < trimmedLength) {
                return if (trimmedLength == length) dir.substring(nameStart) else dir.substring(nameStart, trimmedLength)
            }
            if (trimmedLength != length) {
                return dir.substring(0, trimmedLength)
            }
        } else if (length != 1) {
            return dir.substring(0, 1)
        }
        return dir
    }

    @JvmStatic
    fun showToastText(context: Context?, toastText: CharSequence?) {
        if (context == null) {
            return
        }
        cancelToast()
        ch.opumlabs.opumbrowser.ui.components.OpumMessage.show(context, toastText)
    }

    @JvmStatic
    fun sizePairText(readSize: Long, size: Long): String {
        return sizeTextShort(readSize) + " / " + sizeTextShort(size)
    }

    @JvmStatic
    fun truncateUtf8(room: Int, text: String?): String? {
        if (text.isNullOrEmpty()) {
            return text
        }
        var cut: String = text
        var bytes = cut.toByteArray()
        if (bytes.size <= room) {
            return cut.trim { it <= ' ' }
        }
        while (bytes.size > room) {
            if (cut.length < 2) {
                return cut.trim { it <= ' ' }
            }
            cut = cut.substring(0, cut.length - 1)
            bytes = cut.toByteArray()
            if (bytes.size <= room) {
                return cut.trim { it <= ' ' }
            }
        }
        return cut.trim { it <= ' ' }
    }

    @JvmStatic
    fun isReadableFile(context: Context?, path: String?): Boolean {
        if (path.isNullOrEmpty()) {
            return false
        }
        if (MainUri.isContentUri(path)) {
            return MainUri.isFile(context, path)
        }
        val file = File(path)
        return file.isFile() && file.canRead()
    }

    @JvmStatic
    fun fileSizeOf(context: Context?, path: String?): Long {
        if (path.isNullOrEmpty()) {
            return 0L
        }
        return if (MainUri.isContentUri(path)) MainUri.fileSize(context, path) else File(path).length()
    }

    @JvmStatic
    fun pairText(doneText: String?, totalText: String?): String {
        return "$doneText / $totalText"
    }

    @JvmStatic
    fun unescapeJavaText(escaped: String?): String? {
        if (escaped.isNullOrEmpty()) {
            return null
        }
        try {
            try {
                return StringEscapeUtils.unescapeJava(escaped)
            } catch (_: OutOfMemoryError) {
                return StringEscapeUtils.unescapeJava(escaped)
            }
        } catch (_: Exception) {
            return null
        } catch (_: LinkageError) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun readerFontPath(context: Context?): String? {
        if (!MainApp.readerFontPathCache.isNullOrEmpty()) {
            return MainApp.readerFontPathCache
        }
        val fontDir = filesSubdir(context, ".font")
        if (fontDir.isNullOrEmpty()) {
            return null
        }
        val fontPath = "$fontDir/read.ttf"
        MainApp.readerFontPathCache = fontPath
        return fontPath
    }

    @JvmStatic
    fun safeTitleFileName(room: Int, pageTitle: String?, fallback: String?): String? {
        if (!pageTitle.isNullOrEmpty()) {
            val safeName = safeFileName(pageTitle)
            val truncated = FileNames.truncateUtf8(
                room,
                (if (safeName.isNullOrEmpty()) null else NAME_SYMBOLS.fold(safeName) { name, symbols -> name.replace(symbols, "") })
            )
            if (!truncated.isNullOrEmpty()) {
                return truncated
            }
        }
        return fallback
    }

    @JvmStatic
    fun cacheFilePath(context: Context?, name: String?): String? {
        if (context == null) return null
        val cacheDir = context.cacheDir ?: return null
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        return cacheDir.path + "/" + name
    }

    @JvmStatic
    fun stripExtension(name: String?): String? {
        if (name.isNullOrEmpty()) {
            return null
        }
        val dotIndex = name.lastIndexOf('.')
        return if (dotIndex != -1) name.substring(0, dotIndex) else name
    }

    @JvmStatic
    fun fileTimeStamp(time: Long): String {
        return SimpleDateFormat("yyyyMMdd_HHmmss", MainApp.currentLocale()).format(Date(time))
    }

    @JvmStatic
    fun newCacheFilePath(context: Context?): String? {
        if (context == null) return null
        val cacheDir = context.cacheDir ?: return null
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        return cacheDir.path + "/" + System.currentTimeMillis()
    }

    /**
     * [full] as a plain file name: decoded first, then the characters a name may not hold (`/` and `\\` among them)
     * become `-`, and "." / ".." are refused. Until 2026-12-10 it decoded after cleaning, so a title or a server's name
     * with `%2F` got its slashes back (and a name that did not decode came back as it was): a page could have named a
     * file "../../…" and had it written outside the download folder.
     */
    @JvmStatic
    fun safeFileName(full: String?): String? {
        if (full.isNullOrEmpty()) {
            return full
        }
        return cleanName(percentDecode(full))
    }

    /** [name] made safe for a file without decoding it (for names that were decoded already). */
    private fun cleanName(name: String): String? = plainName(trimSpaceDash(name.replace(NAME_FORBIDDEN, "-")))

    /** Only "%xx" sequences decoded: a "+" stays a plus ("C++ Primer.pdf"), it is no space in names. */
    private fun percentDecode(text: String): String =
        try { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") } catch (_: Exception) { text }

    /** Whether [target] lies inside [dir] (after resolving "..", links and the like). */
    @JvmStatic
    fun isInside(dir: java.io.File, target: java.io.File): Boolean = try {
        val base = dir.canonicalPath.trimEnd('/') + "/"
        target.canonicalPath.startsWith(base)
    } catch (_: Exception) {
        false
    }

    /** [name] unless it is "." or ".." (folder names, not files), then "-". */
    private fun plainName(name: String?): String? = if (name == "." || name == "..") "-" else name

    @JvmStatic
    fun cacheFilePathFor(context: Context?, path: String?): String? {
        if (context == null || path.isNullOrEmpty()) {
            return null
        }
        return filesSubdir(context, ".cache") + "/" + Md5FileNameGenerator().generate(path)
    }

    @JvmStatic
    fun highlightText(content: String?, color: Int, index: Int, query: String?): SpannableString? {
        if (content == null) {
            return null
        }
        val spannableString = SpannableString(content)
        if (query != null) {
            try {
                val lowerCase = content.lowercase()
                var length = lowerCase.length
                val matchIndex = if (index < length) lowerCase.indexOf(query, index) else 0
                if (index < length && matchIndex >= 0 && matchIndex < length) {
                    val matchEnd = query.length + matchIndex
                    if (matchEnd <= length) {
                        length = matchEnd
                    }
                    if (color == 0xFF1E66C8.toInt()) {
                        spannableString.setSpan(StyleSpan(1), matchIndex, length, 33)
                        return spannableString
                    }
                    spannableString.setSpan(ForegroundColorSpan(color), matchIndex, length, 33)
                }
            } catch (e: Exception) {
                AppLog.skipped("FileNames.highlightText", e)
            }
        }
        return spannableString
    }

    @JvmStatic
    fun durationText(durationMs: Long, millis: Long): String {
        if (durationMs == 0L) {
            return "00:00"
        }
        val seconds = millis / 1000
        var hours = seconds / 3600
        val minutes = (seconds / 60) % 60
        val secs = seconds % 60
        if (durationMs < 3600000) {
            return String.format(Locale.US, "%02d:%02d", minutes, secs)
        }
        if (hours > 999) {
            hours = 999
        }
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    }

    @JvmStatic
    fun clipboardText(context: Context?): String? {
        if (context == null) {
            return null
        }
        try {
            val clipboardManager: ClipboardManager = MainApp.clipboard(context) ?: return null
            val primaryClip: ClipData? = clipboardManager.primaryClip
            if (!clipboardManager.hasPrimaryClip() || clipboardManager.primaryClipDescription == null || primaryClip == null) return null
            val itemAt = primaryClip.getItemAt(0) ?: return null
            itemAt.text?.let { clip ->
                return clip.toString()
            }
            itemAt.uri?.let { uri ->
                return uri.path
            }
            return null
        } catch (e: Exception) {
            AppLog.skipped("FileNames.clipboardText", e)
        } catch (_: OutOfMemoryError) {
        }
        return null
    }

    @JvmStatic
    fun mimeForExt(ext: String?): String? {
        if (ext.isNullOrEmpty()) {
            return null
        }
        val lowerCase = ext.lowercase()
        if (lowerCase == "gifv") {
            return "image/gif"
        }
        if (lowerCase == "m3u8") {
            return "video/*"
        }
        if (lowerCase == "flv") {
            return "video/x-flv"
        }
        if (lowerCase == "aac") {
            return "audio/aac"
        }
        return if (isSubtitleExt(lowerCase)) "text/*" else MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(lowerCase)
    }

    @JvmStatic
    fun userFontPath(context: Context?): String? {
        if (!MainApp.userFontPathCache.isNullOrEmpty()) {
            return MainApp.userFontPathCache
        }
        val fontDir = filesSubdir(context, ".font")
        if (fontDir.isNullOrEmpty()) {
            return null
        }
        val fontPath = "$fontDir/font.ttf"
        MainApp.userFontPathCache = fontPath
        return fontPath
    }

    /** Copies file `str` to `str2`; a partial target is deleted on failure.  */
    @JvmStatic
    fun copyFile(portraitPath: String?, landscapePath: String?): Boolean {
        if (portraitPath.isNullOrEmpty() || landscapePath.isNullOrEmpty()) {
            return false
        }
        var ok = false
        try {
            FileInputStream(portraitPath).use { `in` ->
                FileOutputStream(landscapePath).use { out ->
                    `in`.getChannel().use { source ->
                        out.channel.use { target ->
                            source.transferTo(0, source.size(), target)
                            ok = true
                        }
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("FileNames.copyFile", e)
        }
        if (!ok) {
            val file = File(landscapePath)
            if (file.exists()) {
                file.delete()
            }
        }
        return ok
    }

    @JvmStatic
    fun mimeForPath(url: String?): String? {
        return mimeForExt(fileExtOf(url, false))
    }

    @JvmStatic
    fun copyText(context: Context?, copiedClipboard: Int, label: String?, valueText: String?) {
        var label = label
        if (context == null || valueText.isNullOrEmpty()) {
            return
        }
        if (label.isNullOrEmpty()) {
            label = "text"
        }
        try {
            MainApp.clipboard(context)?.setPrimaryClip(ClipData.newPlainText(label, valueText))
            if (copiedClipboard != 0) {
                Handler(Looper.getMainLooper()).post(MessageToastTask(context, copiedClipboard))
            }
        } catch (e: Exception) {
            AppLog.skipped("FileNames.copyText", e)
        } catch (_: OutOfMemoryError) {
        }
    }

    @JvmStatic
    fun readTextFile(context: Context?, inputStream: InputStream?, trim: Boolean): String? {
        var bufferedReader: BufferedReader?
        var content: String? = null
        if (inputStream != null) {
            try {
                bufferedReader = if (trim) BufferedReader(
                    InputStreamReader(
                        GZIPInputStream(inputStream),
                        "UTF-8"
                    )
                ) else BufferedReader(
                    InputStreamReader(inputStream, "UTF-8")
                )
                var sb: StringBuilder? = null
                while (true) {
                    try {
                        val line = bufferedReader.readLine()
                        if (line == null) {
                            break
                        }
                        if (!line.isNullOrEmpty()) {
                            if (sb == null) {
                                sb = StringBuilder()
                            } else {
                                sb.append("\n")
                            }
                            sb.append(line)
                        }
                    } catch (e: Exception) {
                        // a broken stream throws on every read: stop (before 2026-12-01 this looped forever, e.g. a
                        // search-suggestion request closed while being read); what was read so far is kept
                        AppLog.skipped("FileNames.readTextFile", e)
                        break
                    } catch (_: OutOfMemoryError) {
                        restartLater(context)
                        break
                    }
                }
                if (sb != null) {
                    content = sb.toString()
                }
            } catch (_: Exception) {
                bufferedReader = null
            } catch (_: OutOfMemoryError) {
                bufferedReader = null
            }
            if (bufferedReader != null) {
                try {
                    bufferedReader.close()
                } catch (_: Exception) {
                }
            }
            try {
                inputStream.close()
            } catch (_: Exception) {
            }
        }
        return content
    }

    @JvmStatic
    fun deleteRecursive(file: File) {
        try {
            if (!file.isDirectory()) {
                if (file.exists()) {
                    file.delete()
                    return
                }
                return
            }
            val fileArrListFiles = file.listFiles()
            if (fileArrListFiles != null && fileArrListFiles.isNotEmpty()) {
                for (child in fileArrListFiles) {
                    if (child.isDirectory()) {
                        deleteRecursive(child)
                    } else if (child.exists()) {
                        child.delete()
                    }
                }
            }
            if (file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            AppLog.skipped("FileNames.deleteRecursive", e)
        }
    }

    @JvmStatic
    fun dispositionFileName(disposition: String?): String? {
        val length = disposition?.length ?: 0
        val filenameIndex = if (disposition == null || length < 10) -1 else
                disposition.indexOf("filename=", ignoreCase = true)
        if (disposition == null || filenameIndex == -1 || filenameIndex + 9 >= length) {
            return null
        }
        var nameStart = filenameIndex + 9
        while (nameStart < length && disposition[nameStart] == ' ') nameStart++
        val quoteEnd = if (nameStart < length && disposition[nameStart] == '"') disposition.indexOf('"', nameStart + 1) else -1
        val rawName = if (quoteEnd > nameStart + 1) {
            disposition.substring(nameStart + 1, quoteEnd)
        } else {
            // An unquoted value ends at the next parameter ("filename=a.pdf; size=1234")
            disposition.substring(nameStart).substringBefore(';').trim('"', ' ')
        }
        val decodedName = percentDecode(rawName)
        // only the name: any folder part the server sent is dropped (RFC 6266), so a download stays in its folder
        val name = decodedName.substringAfterLast('/').substringAfterLast('\\').trim { it <= ' ' }
        return if (name.isEmpty()) null else plainName(name)
    }
}
