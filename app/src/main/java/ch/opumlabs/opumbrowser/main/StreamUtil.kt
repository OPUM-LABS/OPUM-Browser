package ch.opumlabs.opumbrowser.main

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.util.Base64
import android.webkit.WebResourceResponse
import android.webkit.WebView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.AppIntents.fileProviderUri
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.main.FileNames.mimeForPath
import ch.opumlabs.opumbrowser.main.FileNames.newCacheFilePath
import ch.opumlabs.opumbrowser.main.FileNames.parentPathOf
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
import ch.opumlabs.opumbrowser.main.FileNames.userFontPath
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.base64NoWrap
import ch.opumlabs.opumbrowser.main.UrlHeaders.acceptHeaderFor
import ch.opumlabs.opumbrowser.main.UrlHeaders.cookieFor
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.WebData.userAgentPref
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import java.io.BufferedWriter
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import kotlin.Boolean
import kotlin.ByteArray
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Throws
import kotlin.code
import kotlin.math.max
import kotlin.plus
import kotlin.times
import kotlin.toString
import org.json.JSONObject
import org.mozilla.universalchardet.UniversalDetector

/**
 * Up to [max] bytes of the stream (fewer at its end). `InputStream.readNBytes` does the same but needs Android 13, and
 * the app runs from Android 12L on (2026-12-10: it crashed importing an SSH key there).
 */
fun java.io.InputStream.readUpTo(max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - out.size()))
        if (n <= 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

object StreamUtil {
    @JvmStatic
    fun deleteUri(context: Context?, input: String?): Boolean {
        if (input.isNullOrEmpty()) {
            return false
        }
        if (!MainUri.isContentUri(input)) {
            return File(input).delete()
        }
        val resolver = context?.contentResolver ?: return false
        try {
            if (MainUri.isMediaUri(input)) {
                if (!input.isNullOrEmpty() && resolver
                        .delete(Uri.parse(input), null, null) > 0
                ) {
                    return true
                }
            } else if (!input.isNullOrEmpty()) {
                return DocumentsContract.deleteDocument(
                    resolver,
                    Uri.parse(input)
                )
            }
        } catch (e: Exception) {
            AppLog.skipped("StreamUtil.deleteUri", e)
        }
        return false
    }

    @JvmStatic
    fun parseJson(json: String?): JSONObject? {
        if (json.isNullOrEmpty()) {
            return null
        }
        try {
            return JSONObject(json)
        } catch (_: Exception) {
            return null
        }
    }

    /**
     * Blocking: whether the server answers byte ranges (asks for the first byte and wants `206` with a matching
     * `Content-Range`). Split ("fast") downloads use it before they split (2026-11-20).
     */
    @JvmStatic
    fun supportsRanges(context: Context?, url: String?, referer: String?): Boolean {
        val conn = openHttpConnection(15_000, 15_000, context, url, referer, false) ?: return false
        return try {
            conn.setRequestProperty("Range", "bytes=0-0")
            conn.connect()
            conn.responseCode == 206 && (conn.getHeaderField("Content-Range")?.trim()?.startsWith("bytes 0-0/") == true)
        } catch (_: Exception) {
            false
        } finally {
            try { conn.disconnect() } catch (_: Exception) { }
        }
    }

    @JvmStatic
    fun openHttpConnection(
        connectTimeout: Int,
        readTimeout: Int,
        context: Context?,
        url: String?,
        referer: String?,
        gzip: Boolean
    ): HttpURLConnection? {
        return openHeadConnection(context, url, referer, connectTimeout, readTimeout, gzip, userAgentPref(), false)
    }

    @JvmStatic
    fun openHeadConnection(
        context: Context?,
        url: String?,
        referer: String?,
        connectTimeout: Int,
        readTimeout: Int,
        gzip: Boolean,
        agent: String?,
        noCache: Boolean
    ): HttpURLConnection? {
        var referer = referer
        var agent = agent
        val cookie: String?
        if (!url.isNullOrEmpty()) {
            try {
                val httpURLConnection = URL(url).openConnection() as HttpURLConnection
                if (noCache) {
                    httpURLConnection.requestMethod = "HEAD"
                }
                if (connectTimeout == 0) {
                    httpURLConnection.connectTimeout = 5000
                } else if (connectTimeout > 0) {
                    httpURLConnection.connectTimeout = connectTimeout
                }
                if (readTimeout == 0) {
                    httpURLConnection.readTimeout = 20000
                } else if (readTimeout > 0) {
                    httpURLConnection.readTimeout = readTimeout
                }
                var found = false
                if (isGoogleSearch(referer)) {
                    cookie = null
                    referer = null
                } else {
                    if (UrlSites.isGoogleUserContent(url)) {
                        referer = url
                    } else if (referer.isNullOrEmpty()) {
                        val mainApp: MainApp? = MainApp.from(context)
                        if (mainApp != null && "https://missav.com" == mainApp.hostCacheValue(url)) {
                            found = true
                        }
                    } else {
                        MainApp.from(context)?.let { mainApp ->
                            val cachedHost = mainApp.hostCacheValue(url)
                            if (!cachedHost.isNullOrEmpty()) {
                                httpURLConnection.setRequestProperty("Origin", cachedHost)
                            }
                        }
                    }
                    cookie = cookieFor(context, url)
                    if (referer.isNullOrEmpty()) {
                        referer = url
                    }
                }
                httpURLConnection.setRequestProperty("Accept", UrlHeaders.acceptHeaderFor(url))
                httpURLConnection.setRequestProperty(
                    "Accept-Encoding",
                    if (gzip) "gzip, identity" else "identity"
                )
                if (!found) {
                    if (agent.isNullOrEmpty()) {
                        agent = userAgentPref()
                    }
                    httpURLConnection.setRequestProperty("User-Agent", agent)
                }
                if (!referer.isNullOrEmpty()) {
                    httpURLConnection.setRequestProperty("Referer", referer)
                }
                if (!cookie.isNullOrEmpty()) {
                    httpURLConnection.setRequestProperty("Cookie", cookie)
                }
                return httpURLConnection
            } catch (e: Exception) {
                AppLog.skipped("StreamUtil.openHeadConnection", e)
            }
        }
        return null
    }

    /** Opens `str` for writing: a content:// URI through the resolver, otherwise a local file.  */
    @Throws(IOException::class)
    @JvmStatic
    fun openOutput(context: Context?, input: String?, append: Boolean): OutputStream? {
        if (MainUri.isContentUri(input)) {
            if (context == null) {
                return null
            }
            return context.contentResolver
                .openOutputStream(Uri.parse(input), if (append) "wa" else "w")
        }
        return openFileOutput(input, append)
    }

    @JvmStatic
    fun writeBytesEntry(bufferedWriter: BufferedWriter, save: String?, bytes: ByteArray?): Boolean {
        var encoded = base64NoWrap(bytes)
        if (encoded.isNullOrEmpty()) {
            encoded = "null"
        }
        try {
            bufferedWriter.write(save)
            bufferedWriter.write("\n")
            bufferedWriter.write("b")
            bufferedWriter.write("\n")
            bufferedWriter.write(encoded)
            bufferedWriter.write("\n")
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /** Opens `str` for reading: a content:// URI through the resolver, otherwise as a file path.  */
    @Throws(IOException::class)
    @JvmStatic
    fun openUriInput(context: Context?, input: String?): InputStream? {
        if (MainUri.isContentUri(input)) {
            if (context == null) {
                return null
            }
            return context.contentResolver.openInputStream(Uri.parse(input))
        }
        return openFileInput(input)
    }

    @JvmStatic
    fun writeIntEntry(bufferedWriter: BufferedWriter, save: String?, intValue: Int): Boolean {
        try {
            bufferedWriter.write(save)
            bufferedWriter.write("\n")
            bufferedWriter.write("i")
            bufferedWriter.write("\n")
            bufferedWriter.write(intValue.toString())
            bufferedWriter.write("\n")
            return true
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun writeLineMark(bufferedWriter: BufferedWriter): Boolean {
        try {
            bufferedWriter.write("//|#_line_#|//")
            bufferedWriter.write("\n")
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /** Opens a local file for reading.  */
    @Throws(IOException::class)
    @JvmStatic
    fun openFileInput(src: String?): InputStream? {
        // a file: address is a path too (Paths.get would read "file:///..." as a relative path)
        val path = if (src != null && src.startsWith("file:")) android.net.Uri.parse(src).path else src
        return Files.newInputStream(Paths.get(path))
    }

    @JvmStatic
    fun writeLongEntry(bufferedWriter: BufferedWriter, save: String?, longNumber: Long): Boolean {
        try {
            bufferedWriter.write(save)
            bufferedWriter.write("\n")
            bufferedWriter.write("l")
            bufferedWriter.write("\n")
            bufferedWriter.write(longNumber.toString())
            bufferedWriter.write("\n")
            return true
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun writeStringEntry(bufferedWriter: BufferedWriter, key: String?, value: String?): Boolean {
        var value = value
        if (value.isNullOrEmpty()) {
            value = "null"
        }
        try {
            bufferedWriter.write(key)
            bufferedWriter.write("\n")
            bufferedWriter.write("s")
            bufferedWriter.write("\n")
            bufferedWriter.write(value)
            bufferedWriter.write("\n")
            return true
        } catch (_: Exception) {
            return false
        }
    }

    /** Opens a local file for writing (`z`: append).  */
    @Throws(IOException::class)
    @JvmStatic
    fun openFileOutput(pathText: String?, append: Boolean): OutputStream? {
        val path = Paths.get(pathText)
        return if (append) Files.newOutputStream(
            path,
            StandardOpenOption.CREATE,
            StandardOpenOption.APPEND
        ) else Files.newOutputStream(path)
    }

    @JvmStatic
    fun decodeDataUri(context: Context?, dataUri: String?): Bitmap? {
        var bitmap: Bitmap?
        var byteArrayInputStream: ByteArrayInputStream? = null
        var bitmapDecodeStream: Bitmap? = null
        if (context == null || dataUri.isNullOrEmpty()) {
            return null
        }
        try {
            val commaIndex = dataUri.indexOf(',')
            val dataStart = if (commaIndex < 0) 0 else (commaIndex + 1)
            if (commaIndex < 0 || dataStart >= dataUri.length) {
                return null
            }
            val dataStream =
                ByteArrayInputStream(Base64.decode(dataUri.substring(dataStart).toByteArray(), 0))
            try {
                bitmapDecodeStream = BitmapFactory.decodeStream(dataStream)
            } catch (e: Exception) {
                AppLog.skipped("StreamUtil.decodeDataUri", e)
            } catch (_: OutOfMemoryError) {
            }
            bitmap = bitmapDecodeStream
            byteArrayInputStream = dataStream
        } catch (_: Exception) {
            bitmap = null
        } catch (_: OutOfMemoryError) {
            bitmap = null
        }
        if (byteArrayInputStream != null) {
            try {
                byteArrayInputStream.close()
            } catch (_: Exception) {
            }
        }
        return bitmap
    }

    @JvmStatic
    fun uriDisplayName(context: Context?, dir: String?): String? {
        var dir = dir
        if (!dir.isNullOrEmpty()) {
            if (context != null && MainUri.isContentUri(dir)) {
                if (dir.isNullOrEmpty()) {
                    return null
                }
                MainUri.documentFile(context, dir)
                val start = max(
                    max(dir.lastIndexOf("%2F"), dir.lastIndexOf("%3A")),
                    dir.lastIndexOf('/')
                )
                return if (start <= 0 || start >= dir.length) dir else dir.substring(0, start)
            }
            var trimmed: String = dir
            while (trimmed.endsWith("/")) {
                if (trimmed.length <= 1) {
                    return "/"
                }
                trimmed = trimmed.substring(0, trimmed.length - 1)
            }
            val lastSlash = trimmed.lastIndexOf('/')
            if (lastSlash != -1) {
                val parentDir = trimmed.substring(0, lastSlash)
                if (!parentDir.isNullOrEmpty()) {
                    return parentDir
                }
            }
        }
        return "/"
    }

    @JvmStatic
    fun htmlDataUri(webUrlIn: String?, hidden: Boolean): String? {
        if (webUrlIn.isNullOrEmpty()) {
            return webUrlIn
        }
        return if (hidden) "data:text/html;charset=utf-8,<?xml version=\"1.0\"encoding=\"UTF-8\"?><html><head><style>html{background-color:black;}</style><meta name=\"viewport\"content=\"width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes\"></head><body><video src=\"$webUrlIn\"width=\"100%\"height=\"100%\"muted autoplay loop controls controlsList=\"nodownload\"></video></body></html>" else "data:text/html;charset=utf-8,<?xml version=\"1.0\"encoding=\"UTF-8\"?><html><head><style>html{background-color:black;}</style><meta name=\"viewport\"content=\"width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no\"></head><body><audio src=\"$webUrlIn\"style=\"width:100%\"preload=\"auto\"autoplay loop controls controlsList=\"nodownload noplaybackrate\"></audio></body></html>"
    }

    @JvmStatic
    fun uriFileName(context: Context?, path: String?): String? {
        if (path.isNullOrEmpty()) {
            return null
        }
        if (context == null || !MainUri.isContentUri(path)) {
            return stripExtension(parentPathOf(context, path))
        }
        val displayPath = MainUri.treeDisplayPath(context, path)
        if (displayPath.isNullOrEmpty()) {
            return null
        }
        val dotIndex = displayPath.lastIndexOf('.')
        return if (dotIndex <= 0 || dotIndex > displayPath.length) displayPath else displayPath.substring(
            0,
            dotIndex
        )
    }

    @JvmStatic
    fun loadHtml(webView: WebView?, baseUrl: String?, html: String?) {
        var baseUrl = baseUrl
        if (webView == null || html.isNullOrEmpty()) {
            return
        }
        if (!baseUrl.isNullOrEmpty() && baseUrl.startsWith("https://m.youtube.com/")) {
            baseUrl = "https://www" + baseUrl.substring(9)
        }
        val base = baseUrl
        webView.loadDataWithBaseURL(base, html, "text/html; charset=utf-8", "UTF-8", base)
    }

    /** The character set the first part of [bytes] looks like, null when the detector cannot tell. */
    fun guessCharset(bytes: ByteArray): String? {
        val detector = UniversalDetector(null)
        var at = 0
        while (at < bytes.size && !detector.isDone) {
            val count = minOf(8192, bytes.size - at)
            detector.handleData(bytes, at, count)
            at += count
        }
        detector.dataEnd()
        val charset = detector.detectedCharset
        detector.reset()
        return charset
    }

    /** At most [limit] bytes of the web address [url] (with the site's cookies and [referer]), null when it fails. */
    fun download(context: Context?, url: String, referer: String?, limit: Int): ByteArray? {
        val connection = openHttpConnection(0, 0, context, url, referer, true) ?: return null
        return try {
            if (connection.responseCode != 200) return null
            val plain = connection.inputStream
            (if ("gzip" == connection.contentEncoding) java.util.zip.GZIPInputStream(plain) else plain).use { readUpTo(it, limit) }
        } catch (e: Exception) {
            AppLog.skipped("StreamUtil.download", e)
            null
        } finally {
            connection.disconnect()
        }
    }

    /** What [input] gives, at most [limit] bytes. */
    fun readUpTo(input: InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (out.size() < limit) {
            val count = input.read(buffer, 0, minOf(buffer.size, limit - out.size()))
            if (count <= 0) break
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    @JvmStatic
    fun uriFileSize(context: Context, input: String?): Long {
        var statSize: Long = 0
        if (input.isNullOrEmpty()) {
            return 0L
        }
        var parcelFileDescriptorOpenFileDescriptor: ParcelFileDescriptor? = null
        try {
            parcelFileDescriptorOpenFileDescriptor =
                context.contentResolver.openFileDescriptor(
                    Uri.parse(input), "r"
                )
            parcelFileDescriptorOpenFileDescriptor?.let { statSize = it.statSize }
        } catch (_: SecurityException) {
            statSize = -1234
        } catch (e: Exception) {
            AppLog.skipped("StreamUtil.uriFileSize", e)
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
    fun retryKind(code: Int): Int {
        if (code == 429 || code == 503 || code == 504) {
            return 1
        }
        return if (code / 100 == 3) 2 else 0
    }

    @JvmStatic
    fun copyUriToFile(context: Context?, own: String?, parts: String?): Boolean {
        var outputStream: OutputStream?
        var found = false
        if (!own.isNullOrEmpty() && !parts.isNullOrEmpty()) {
            var inputStream: InputStream? = null
            try {
                outputStream = openOutput(context, own, true)
            } catch (_: Exception) {
                outputStream = null
            }
            if (outputStream != null) {
                if (!parts.isNullOrEmpty()) {
                    try {
                        inputStream = openUriInput(context, parts)
                        if (inputStream != null) {
                            val bytes = ByteArray(8192)
                            while (true) {
                                val read = inputStream.read(bytes, 0, 8192)
                                if (read == -1) {
                                    break
                                }
                                outputStream.write(bytes, 0, read)
                            }
                            found = true
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("StreamUtil.copyUriToFile", e)
                    }
                    if (inputStream != null) {
                        try {
                            inputStream.close()
                        } catch (_: Exception) {
                        }
                    }
                }
                try {
                    outputStream.close()
                } catch (_: Exception) {
                }
            }
        }
        return found
    }

    @JvmStatic
    fun moveFileOrUri(context: Context?, path: String?, uriString: String?): Boolean {
        if (path.isNullOrEmpty() || uriString.isNullOrEmpty()) {
            return false
        }
        val srcIsContent = MainUri.isContentUri(path)
        val destIsContent = MainUri.isContentUri(uriString)
        if (srcIsContent || destIsContent) {
            return MainUri.moveUri(context, path, uriString, srcIsContent, destIsContent)
        }
        val file = File(path)
        if (file.exists()) {
            return file.renameTo(File(uriString))
        }
        return false
    }

    @JvmStatic
    fun copyFileOrUri(context: Context?, src: String?, dest: String?): Boolean {
        if (src.isNullOrEmpty() || dest.isNullOrEmpty()) {
            return false
        }
        val srcIsContent = MainUri.isContentUri(src)
        val destIsContent = MainUri.isContentUri(dest)
        return if (srcIsContent || destIsContent) MainUri.copyUri(context, src, dest, srcIsContent, destIsContent) else copyFile(src, dest)
    }

    @JvmStatic
    fun userFontResponse(context: Context?, url: String?): WebResourceResponse? {
        var inputStream: InputStream?
        if (url.isNullOrEmpty() || !url.contains("opum_user_font.ttf")) {
            return null
        }
        try {
            inputStream = openFileInput(userFontPath(context))
            try {
                return WebResourceResponse("application/x-font-ttf", "UTF-8", inputStream)
            } catch (_: Exception) {
                if (inputStream != null) {
                    try {
                        inputStream.close()
                    } catch (_: Exception) {
                    }
                }
                return null
            }
        } catch (_: Exception) {
            inputStream = null
        }
        return null
    }

    /**
     * Content length of `url` (0 if unknown). An HTML response counts only when the url
     * itself points at an HTML file, so error / login pages are not mistaken for the download.
     */
    @JvmStatic
    fun contentLengthOf(context: Context?, url: String?, referer: String?): Long {
        if (url.isNullOrEmpty()) {
            return 0
        }
        val conn = openHeadConnection(context, url, referer, 0, 0, false, userAgentPref(), true) ?: return 0
        var length: Long = 0
        try {
            conn.doInput = true
            conn.connect()
            var type: String? = null
            try {
                type = conn.contentType
            } catch (e: Exception) {
                AppLog.skipped("StreamUtil.contentLengthOf", e)
            }
            var ok = type.isNullOrEmpty() || !type.startsWith("text/html")
            if (!ok) {
                val expected = mimeForPath(url)
                ok = !expected.isNullOrEmpty() && expected.startsWith("text/html")
            }
            if (ok) {
                length = conn.contentLengthLong
            }
        } catch (e: Exception) {
            AppLog.skipped("StreamUtil.contentLengthOf", e)
        }
        conn.disconnect()
        return length
    }

    @JvmStatic
    fun loadTypeface(context: Context?, path: String?): Typeface? {
        if (path.isNullOrEmpty()) {
            return null
        }
        try {
            return if (MainUri.isContentUri(path)) Typeface.createFromFile(
                MainUri.fileNameOf(
                    context,
                    path
                )
            ) else Typeface.createFromFile(path)
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun newMediaUri(requestCode: Int, mainActivity: android.app.Activity?, secret: Boolean): Uri? {
        if (mainActivity != null) {
            try {
                val cachePath = newCacheFilePath(mainActivity)
                if (!cachePath.isNullOrEmpty()) {
                    val sb = StringBuilder()
                    sb.append(cachePath)
                    sb.append(if (secret) ".mp4" else ".jpg")
                    val uri = fileProviderUri(mainActivity, sb.toString())
                    val intent =
                        Intent(if (secret) "android.media.action.VIDEO_CAPTURE" else "android.media.action.IMAGE_CAPTURE")
                    intent.putExtra("output", uri)
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    (mainActivity as? ActivityHost)?.launchExternalForResult(intent, requestCode)
                    return uri
                }
            } catch (_: Exception) {
                showToast(mainActivity, R.string.not_supported)
                return null
            }
        }
        return null
    }
}
