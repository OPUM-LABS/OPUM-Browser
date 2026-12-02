package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.schemeKind
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import android.content.Context
import android.content.Intent
import android.util.Patterns
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageExt
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.addAsync
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.isEnabled
import ch.opumlabs.opumbrowser.main.FileNames.fileExtFromName
import ch.opumlabs.opumbrowser.main.FileNames.fileNumberSuffix
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import java.net.URISyntaxException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.math.min
import kotlin.plus
import kotlin.times
import kotlin.toString

/**
 * Getting urls out of text, redirect links, intent urls and spoken searches.
 */
object UrlExtract {
    @JvmStatic
    fun googleRedirectTarget(siteUrl: String?): String? {
        val length = if (siteUrl == null) 0 else siteUrl.length
        val urlStart = if (siteUrl == null || length == 0 || !siteUrl.startsWith("https://www.google.com/")) 0 else siteUrl.indexOf("&url=http", 23)
        if (siteUrl == null || length == 0 || !siteUrl.startsWith("https://www.google.com/") || urlStart < 23 || urlStart + 9 >= length) {
            return siteUrl
        }
        val start = urlStart + 5
        val valueStart = urlStart + 9
        val urlEnd = siteUrl.indexOf('&', valueStart)
        val target =
            if (urlEnd <= valueStart || urlEnd >= length) siteUrl.substring(start) else siteUrl.substring(
                start,
                urlEnd
            )
        try {
            return URLDecoder.decode(target, "UTF-8")
        } catch (_: Exception) {
            return target
        }
    }

    @JvmStatic
    fun urlFromText(text: String?): String? {
        val httpIndex = if (!text.isNullOrEmpty()) text.indexOf("http") else 0
        if (!text.isNullOrEmpty() && httpIndex > 0 && httpIndex < text.length) {
            val urlText = text.substring(httpIndex)
            if (!urlText.isNullOrEmpty()) {
                return urlText
            }
        }
        return text
    }

    @JvmStatic
    fun firstUrlIn(downUrl: String?): String? {
        val length = if (downUrl != null) downUrl.length else 0
        val httpIndex = if (downUrl != null && length != 0) downUrl.indexOf("http") else 0
        if (downUrl != null && length != 0 && httpIndex > 0 && httpIndex < length) {
            val index = httpIndex + 4
            val separatorIndex = if (index < length) downUrl.indexOf("<,>", index) else -1
            val firstUrl =
                if (separatorIndex <= httpIndex || separatorIndex >= length) downUrl.substring(httpIndex) else downUrl.substring(
                    httpIndex,
                    separatorIndex
                )
            if (!firstUrl.isNullOrEmpty()) {
                return firstUrl
            }
        }
        return downUrl
    }

    @JvmStatic
    fun urlInParens(text: String?): String? {
        val httpIndex = if (text.isNullOrEmpty()) 0 else text.indexOf("http")
        val parenIndex = if (text.isNullOrEmpty() || httpIndex == -1) 0 else text.indexOf(')', httpIndex)
        if (text.isNullOrEmpty() || httpIndex == -1 || parenIndex == -1) {
            return null
        }
        var url = text.substring(httpIndex, parenIndex)
        if (url.isNullOrEmpty()) {
            return null
        }
        if (url.endsWith("'") || url.endsWith("\"")) {
            url = url.let { s -> s.substring(0, s.length - 1) }
            if (url.isNullOrEmpty()) {
                return null
            }
        }
        val cleanUrl = url.replace(" ", "").replace('\\', '%')
        if (cleanUrl.isNullOrEmpty()) {
            return null
        }
        return urlDecode(cleanUrl)
    }

    @JvmStatic
    fun hasKnownScheme(url: String?): Boolean {
        if (url.isNullOrEmpty()) {
            return false
        }
        return url.startsWith("https:") || url.startsWith("http:") || url.startsWith("file:") || url.startsWith(
            "content:"
        ) || url.startsWith("inline:") || url.startsWith("data:") || url.startsWith("about:") || url.startsWith(
            "blob:"
        ) || url.startsWith("chrome:") || url.startsWith("javascript:") || url.startsWith("view-source:")
    }

    @JvmStatic
    fun extractRedirect(url: String?): String? {
        val schemeEnd = schemeKind(url)
        if (schemeEnd == 0) {
            return url
        }
        if (url == null) {
            return null
        }
        val lowerCase = url.lowercase()
        val httpsIndex = lowerCase.indexOf("https://", schemeEnd)
        var end = -1
        if (httpsIndex != -1) {
            val start = httpsIndex + 8
            val httpsAmp = url.indexOf('&', start)
            val httpsQuote = url.indexOf('"', start)
            if (httpsAmp != -1) {
                end = if (httpsQuote != -1) min(httpsAmp, httpsQuote) else httpsAmp
            } else if (httpsQuote != -1) {
                end = httpsQuote
            }
            return if (end <= httpsIndex || end > url.length) url else url.substring(httpsIndex, end)
        }
        val httpIndex = lowerCase.indexOf("http://", schemeEnd)
        if (httpIndex != -1) {
            val start = httpIndex + 7
            val httpAmp = url.indexOf('&', start)
            val httpQuote = url.indexOf('"', start)
            if (httpAmp != -1) {
                end = if (httpQuote != -1) min(httpAmp, httpQuote) else httpAmp
            } else if (httpQuote != -1) {
                end = httpQuote
            }
            return if (end <= httpIndex || end > url.length) url else url.substring(
                httpIndex,
                end
            )
        }
        val encodedHttpsIndex = lowerCase.indexOf("https%3a%2f%2f", schemeEnd)
        if (encodedHttpsIndex != -1) {
            var encodedHttps = url.substring(encodedHttpsIndex)
            try {
                encodedHttps = URLDecoder.decode(encodedHttps, "UTF-8")
            } catch (e: Exception) {
                AppLog.skipped("UrlExtract.extractRedirect", e)
            }
            val encodedHttpsAmp = encodedHttps.indexOf('&')
            val encodedHttpsQuote = encodedHttps.indexOf('"')
            if (encodedHttpsAmp != -1) {
                end = if (encodedHttpsQuote != -1) min(encodedHttpsAmp, encodedHttpsQuote) else encodedHttpsAmp
            } else if (encodedHttpsQuote != -1) {
                end = encodedHttpsQuote
            }
            return if (end <= 0 || end > encodedHttps.length) encodedHttps else encodedHttps.substring(
                0,
                end
            )
        }
        val encodedHttpIndex = lowerCase.indexOf("http%3a%2f%2f", schemeEnd)
        if (encodedHttpIndex == -1) {
            val viewImageIndex = lowerCase.indexOf("/bbs/view_image.php?fn=", schemeEnd)
            val start = if (viewImageIndex == -1) 0 else (viewImageIndex + 23)
            if (viewImageIndex == -1 || start >= url.length) {
                return url
            }
            val host = hostOf(url, false)
            var viewImageTail = url.substring(start)
            try {
                viewImageTail = URLDecoder.decode(viewImageTail, "UTF-8")
            } catch (e: Exception) {
                AppLog.skipped("UrlExtract.extractRedirect", e)
            }
            return "$host$viewImageTail"
        }
        var encodedHttp = url.substring(encodedHttpIndex)
        try {
            encodedHttp = URLDecoder.decode(encodedHttp, "UTF-8")
        } catch (e: Exception) {
            AppLog.skipped("UrlExtract.extractRedirect", e)
        }
        val encodedHttpAmp = encodedHttp.indexOf('&')
        val encodedHttpQuote = encodedHttp.indexOf('"')
        if (encodedHttpAmp != -1) {
            end = if (encodedHttpQuote != -1) min(encodedHttpAmp, encodedHttpQuote) else encodedHttpAmp
        } else if (encodedHttpQuote != -1) {
            end = encodedHttpQuote
        }
        return if (end <= 0 || end > encodedHttp.length) encodedHttp else encodedHttp.substring(
            0,
            end
        )
    }

    @JvmStatic
    fun intentToUrl(url: String?, strict: Boolean): String? {
        var url = url
        if (url.isNullOrEmpty()) {
            return null
        }
        if (!url.startsWith("intent")) {
            if (url.isNullOrEmpty()) {
                return null
            }
            try {
                val httpIndex = url.indexOf("http", 4)
                if (httpIndex < 4) {
                    return null
                }
                val decodedUrl = URLDecoder.decode(url.substring(httpIndex), "UTF-8")
                if (URLUtil.isNetworkUrl(decodedUrl)) {
                    return decodedUrl
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }
        try {
            val uri = Intent.parseUri(url, Intent.URI_INTENT_SCHEME) ?: return null
            url = uri.getStringExtra("browser_fallback_url")
            if (url.isNullOrEmpty() || url.startsWith("https://play.google.com")) {
                return null
            }
        } catch (e: URISyntaxException) {
            AppLog.skipped("UrlExtract.intentToUrl", e)
        }
        if (strict) {
            val host = UrlUtil.hostOf(url, true)
            if (host.isNullOrEmpty() || !host.endsWith("yahoo.co.jp")) {
                return null
            }
        }
        if (hasKnownScheme(url)) {
            return url
        }
        return null
    }

    @JvmStatic
    fun searchUrlFor(spoken: String?): String? {
        var spoken = spoken
        val engineUrl: String?
        if (spoken.isNullOrEmpty()) {
            return spoken
        }
        try {
            spoken = URLEncoder.encode(spoken, "UTF-8")
        } catch (e: Exception) {
            AppLog.skipped("UrlExtract.searchUrlFor", e)
        }
        if (ZtwoSettings.searchType.value < 10) {
            engineUrl = MainConst.engineUrls[ZtwoSettings.searchType.value]
        } else if (ZtwoSettings.searchUser.value.isNullOrEmpty()) {
            engineUrl = MainConst.engineUrls[4]
        } else {
            engineUrl = if (!ZtwoSettings.searchForm.value) ZtwoSettings.searchUser.value else null
        }
        return if (!engineUrl.isNullOrEmpty()) "$engineUrl$spoken" else String.format(
            Locale.US,
            ZtwoSettings.searchUser.value.orEmpty(),
            spoken
        )
    }

    @JvmStatic
    fun normalizeUrl(context: Context?, path: String?): String? {
        var result = path
        if (!path.isNullOrEmpty()) {
            result = path
            if (!URLUtil.isValidUrl(path)) {
                result = path
                if (!path.startsWith("chrome://")) {
                    result = path
                    if (!path.startsWith("data:image/")) {
                        result = path
                        if (!path.startsWith("blob:")) {
                            if (context != null && DbBookRecent.isEnabled()) {
                                addAsync(context, path)
                            }

                            if (Patterns.WEB_URL.matcher(path).matches()) {
                                // an address typed without a scheme: https unless "Connect with HTTPS" is off
                                val scheme = if (PdfSettings.onlyHttps.value) "https://" else "http://"

                                result = scheme + path
                            } else {
                                result = UrlExtract.searchUrlFor(path)
                            }
                        }
                    }
                }
            }
        }

        if (result == null) {
            return result
        } else {
            val length = result.length
            var hostEnd: Int = 16
            if (length >= 16 && result.startsWith("http")) {
                if (result.startsWith("s://naver.com", 4)) {
                    hostEnd = 17
                } else if (!result.startsWith("://naver.com", 4)) {
                    return result
                }

                return if (hostEnd >= length) "https://m.naver.com" else ("https://m.naver.com" + result.substring(
                    hostEnd
                ))
            } else {
                return result
            }
        }
    }

    @JvmStatic
    fun extractUrl(input: String?): String? {
        var start: Int
        if (input.isNullOrEmpty()) {
            return null
        }
        if (input.startsWith("https://")) {
            start = 8
        } else {
            start = if (input.startsWith("http://")) 7 else 0
        }
        if (start == 0 || start >= input.length) {
            return input
        }
        val httpIndex = input.indexOf("http", start)
        if (httpIndex > 0) {
            val schemeStart = httpIndex + 4
            if (input.startsWith("s://", schemeStart)) {
                start = httpIndex + 8
                if (start >= input.length) {
                    return input
                }
            } else if (input.startsWith("://", schemeStart)) {
                start = httpIndex + 7
                if (start >= input.length) {
                    return input
                }
            }
        }
        val tail = input.substring(start)
        val slashIndex = tail.indexOf('/')
        if (slashIndex <= 0 || slashIndex >= tail.length) {
            return tail
        }
        val hostPart = tail.substring(0, slashIndex)
        if (hostPart.isNullOrEmpty()) {
            return tail
        }
        val hostPartSize = hostPart.length
        val numberSuffix = fileNumberSuffix(hostPart)
        if (numberSuffix.isNullOrEmpty()) {
            return tail
        }
        val sb = StringBuilder().append(numberSuffix)
        sb.append(tail.substring(hostPartSize))
        val found = sb.toString()
        val ext = fileExtFromName(found, false)
        if (!numberSuffix.endsWith("tumblr.com") || !numberSuffix.contains("media")) {
            if (!isImageExt(ext)) {
                return found
            }
        } else if (!isImageExt(ext) && ("gifv" != ext) && ("pnj" != ext)) {
            return null
        }
        val extIndex = found.lowercase().lastIndexOf(ext ?: return found)
        val length = if (extIndex != -1) (ext.length + extIndex) else 0
        if (extIndex != -1 && length <= found.length) {
            return found.substring(0, length)
        }
        return found
    }
}
