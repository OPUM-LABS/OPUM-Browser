package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.UrlSites.isDcinsideImage
import ch.opumlabs.opumbrowser.main.UrlSites.isTumblrMedia
import android.content.Context
import android.net.Uri
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageExt
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.extOf
import ch.opumlabs.opumbrowser.main.FileNames.fileExtFromName
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.fileNumberSuffix
import ch.opumlabs.opumbrowser.main.FileNames.lastSeparatorBefore
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.FileNames.mimeForPath
import ch.opumlabs.opumbrowser.main.MainUtil.appLocaleTag
import ch.opumlabs.opumbrowser.main.MainUtil.nativeHost
import ch.opumlabs.opumbrowser.main.MainUtil.nativeHostBare
import ch.opumlabs.opumbrowser.main.MainUtil.twitUrl
import ch.opumlabs.opumbrowser.main.PageScripts.b5Find
import ch.opumlabs.opumbrowser.main.PageScripts.getSearchImage
import ch.opumlabs.opumbrowser.main.StreamUtil.openFileInput
import ch.opumlabs.opumbrowser.main.StreamUtil.openHeadConnection
import ch.opumlabs.opumbrowser.main.TextFormat.indexOfCharIn
import ch.opumlabs.opumbrowser.main.TextFormat.trimSlashes
import ch.opumlabs.opumbrowser.main.WebData.userAgentPref
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import kotlin.Array
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.Long
import kotlin.String
import kotlin.Throws
import kotlin.math.min
import kotlin.plus
import kotlin.times
import kotlin.toString

object UrlUtil {
    /** A `javascript:` address (any case, leading spaces): never taken from another app. */
    @JvmStatic
    fun isScriptUrl(url: String?): Boolean = url != null && url.trimStart().startsWith("javascript:", ignoreCase = true)

    /**
     * A `file:` address inside the app's own private folder (settings, databases, saved passwords): never opened from
     * another app's link, which could otherwise make the browser show them (2026-12-10).
     */
    @JvmStatic
    fun isPrivateFile(context: android.content.Context?, url: String?): Boolean {
        if (context == null || url == null || !url.trimStart().startsWith("file:", ignoreCase = true)) return false
        return try {
            val path = android.net.Uri.parse(url.trim()).path ?: return false
            val target = java.io.File(path).canonicalPath
            val own = listOfNotNull(context.applicationInfo.dataDir, "/data/data/" + context.packageName)
                .map { java.io.File(it).canonicalPath.trimEnd('/') }
            own.any { target == it || target.startsWith("$it/") } || target.contains("/" + context.packageName + "/")
        } catch (_: Exception) {
            true
        }
    }

    /**
     * A file source another app hands a viewer that points into the app's own data: a private `file:` address or plain
     * path ([isPrivateFile]), or a `content:` address of the app's own provider (it maps the app's files and cache, and
     * the app can always read its own provider). Unknown forms count as private.
     */
    @JvmStatic
    fun isPrivateSource(context: android.content.Context?, source: String?): Boolean {
        if (context == null || source.isNullOrBlank()) return false
        val text = source.trim()
        if (text.startsWith("/")) return isPrivateFile(context, "file://$text")
        return when (android.net.Uri.parse(text).scheme?.lowercase()) {
            "file" -> isPrivateFile(context, text)
            "content" -> isPrivateOwnContent(context, android.net.Uri.parse(text))
            else -> true
        }
    }

    /**
     * A `content:` address of the app's own file provider (res/xml/file_paths.xml) that leads into its private data:
     * "root" and "external" map storage (checked as files there), the app's files and caches are private. Other apps'
     * providers are theirs.
     */
    private fun isPrivateOwnContent(context: android.content.Context, uri: android.net.Uri): Boolean {
        if (!uri.authority.orEmpty().startsWith(context.packageName)) return false
        val segments = uri.pathSegments
        val rest = segments.drop(1).joinToString("/")
        return when (segments.firstOrNull()) {
            "root" -> isPrivateFile(context, "file:///$rest")
            @Suppress("DEPRECATION")
            "external" -> isPrivateFile(context, "file://" + android.os.Environment.getExternalStorageDirectory().path + "/" + rest)
            else -> true
        }
    }

    /** An address another app sent that is not opened: `javascript:` or a private `file:` ([isPrivateFile]). */
    @JvmStatic
    fun refusedFromOutside(context: android.content.Context?, url: String?): Boolean = isScriptUrl(url) || isPrivateFile(context, url)

    /**
     * [url] without its last slash when it belongs to a site, null for the app's own pages (start page, SSH, empty tab):
     * settings for "this site" or "this page" make no sense there.
     */
    @JvmStatic
    fun sitePage(url: String?): String? {
        if (url.isNullOrEmpty() || url.startsWith("file:///android_asset/") || url.startsWith("ssh:") || url.startsWith("about:")) return null
        return TextFormat.trimTrailingSlash(url)
    }

    @JvmStatic
    fun isHttpUrl(pageUrl: String?): Boolean {
        if (pageUrl.isNullOrEmpty()) {
            return false
        }
        return pageUrl.startsWith("http://")
    }

    @JvmStatic
    fun urlDecode(source: String?): String? {
        if (source.isNullOrEmpty()) {
            return null
        }
        try {
            return URLDecoder.decode(source, "UTF-8")
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun pathOfUrl(url: String?, keepSlash: Boolean): String? {
        var index: Int
        if (url == null || (keepSlash && url.isEmpty())) {
            return null
        }
        val schemeIndex = url.indexOf("://")
        if (schemeIndex == -1) {
            val firstSlash = url.indexOf('/')
            if (firstSlash != -1) {
                if (firstSlash > 0) {
                    return url.substring(0, firstSlash)
                }
                index = firstSlash + 1
            }
            return url
        }
        index = schemeIndex + 3
        if (index < url.length) {
            var pathSlash = url.indexOf('/', index)
            if (pathSlash == -1) {
                return url.substring(index)
            }
            if (pathSlash == index) {
                index++
                if (index < url.length) {
                    pathSlash = url.indexOf('/', index)
                    if (pathSlash == -1) {
                        return url.substring(index)
                    }
                }
            }
            return if (pathSlash <= index) url.substring(index) else url.substring(index, pathSlash)
        }
        return url
    }

    @JvmStatic
    fun absoluteUrl(src: String?, base: String?): String? {
        if (src.isNullOrEmpty() || base.isNullOrEmpty()) {
            return null
        }
        if (src.startsWith("//")) {
            return if (base.startsWith("https://")) ("https:" + src) else ("http:" + src)
        }
        val trimmedSrc = trimSlashes(src)
        if (trimmedSrc.isNullOrEmpty()) {
            return null
        }
        return "$base/$trimmedSrc"
    }

    @JvmStatic
    fun searchImageUrl(searchType: Int, query: String?): String? {
        var query = query
        if (query.isNullOrEmpty()) {
            return null
        }
        val searchImage = getSearchImage(searchType)
        if (searchImage.isNullOrEmpty()) {
            return null
        }
        try {
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            if (!encodedQuery.isNullOrEmpty()) {
                query = encodedQuery
            }
        } catch (e: Exception) {
            AppLog.skipped("UrlUtil.searchImageUrl", e)
        }
        return if (searchType == 1) String.format(Locale.US, searchImage, query, query, query) else "$searchImage$query"
    }

    @JvmStatic
    fun stripWww(pageHost: String?): String? {
        val length = if (pageHost == null) 0 else pageHost.length
        if (pageHost == null || length == 0) {
            return null
        }
        if (length > 4 && pageHost.startsWith("www.")) {
            return pageHost.substring(4)
        }
        if (length <= 2 || !pageHost.startsWith(".", 1)) {
            return if (length <= 7 || !pageHost.startsWith("mobile.")) pageHost else pageHost.substring(7)
        }
        return pageHost.substring(2)
    }

    @JvmStatic
    fun hostNameOf(url: String?, stripWwwFlag: Boolean): String? {
        val strippedHost = stripWww(hostOfUrl(url, stripWwwFlag))
        return if (strippedHost.isNullOrEmpty()) url else strippedHost
    }

    @JvmStatic
    fun hostOfUrl(input: String?, stripWww: Boolean): String? {
        if (stripWww && input.isNullOrEmpty()) {
            return null
        }
        var schemeEnd = 8
        if (input == null) {
            return null
        }
        if (!input.startsWith("https://")) {
            if (input.startsWith("http://")) {
                schemeEnd = 7
            } else if (!input.startsWith("file:///")) {
                if (!input.startsWith("file://")) {
                    if (input.startsWith("data:")) {
                        return null
                    }
                    return Uri.parse(input).host
                }
                schemeEnd = 7
            }
        }
        if (schemeEnd >= input.length) {
            return null
        }
        val pathSlash = input.indexOf('/', schemeEnd)
        val host = if (pathSlash <= schemeEnd) input.substring(schemeEnd) else input.substring(schemeEnd, pathSlash)
        if (!input.startsWith("http") || !host.contains('@')) return host
        // "https://bank.example@other.site/" is other.site: what stands before the @ is a user name
        return host.substringBefore('?').substringBefore('#').substringAfterLast('@')
    }

    @JvmStatic
    fun langPrefix(text: String?): String {
        val length = if (text == null) 0 else text.length
        val dashIndex = if (text == null || length < 5) 0 else text.indexOf('-')
        val langEnd = if (text == null || length < 5 || dashIndex <= 0) 0 else (dashIndex + 1)
        if (text == null || length < 5 || dashIndex <= 0 || langEnd >= length) {
            return "-"
        }
        val prefix = text.substring(0, langEnd)
        return if (prefix.isNullOrEmpty()) "-" else prefix
    }

    @JvmStatic
    fun hostOf(url: String?, stripWww: Boolean): String? {
        if (url == null || (stripWww && url.isEmpty())) {
            return null
        }
        var schemeEnd = 8
        if (!url.startsWith("https://")) {
            if (url.startsWith("http://")) {
                schemeEnd = 7
            } else if (!url.startsWith("file:///")) {
                if (url.startsWith("file://")) {
                    schemeEnd = 7
                } else {
                    schemeEnd = 0
                }
            }
        }
        if (schemeEnd == 0 || schemeEnd >= url.length) {
            return null
        }
        val pathSlash = url.indexOf('/', schemeEnd)
        if (pathSlash == -1) {
            return url
        }
        if (pathSlash > schemeEnd) {
            return url.substring(0, pathSlash)
        }
        return null
    }

    @JvmStatic
    fun siteNameOf(tabTitle: String?, stripWww: Boolean): String? {
        var hostName = hostNameOf(tabTitle, stripWww)
        val length = if (hostName == null) 0 else hostName.length
        if (hostName == null || length == 0) {
            return tabTitle
        }
        var lastDot = hostName.lastIndexOf('.')
        if (lastDot > 0 && lastDot < length && length - lastDot < 5) {
            val prevDot = hostName.lastIndexOf('.', lastDot - 1)
            if (prevDot > 0 && prevDot < lastDot && lastDot - prevDot < 4) {
                lastDot = prevDot
            }
            val withoutTld = hostName.substring(0, lastDot)
            if (!withoutTld.isNullOrEmpty()) {
                hostName = withoutTld
            }
        }
        val upperLabel = hostLabelUpper(hostName)
        return if (!upperLabel.isNullOrEmpty()) upperLabel else hostName
    }

    @JvmStatic
    fun translateUrlFor(pageUrl: String?): String {
        return "https://" + hostOfUrl(pageUrl, true) + "/" + appLocaleTag()
    }

    @JvmStatic
    fun httpsUrl(host: String?, localeTag: String?): String {
        var localeTag = localeTag
        if (localeTag.isNullOrEmpty()) {
            localeTag = appLocaleTag()
        }
        return "https://$host$localeTag"
    }

    @JvmStatic
    fun mixUrlOf(url: String?): String? {
        val length = if (url != null) url.length else 0
        if (url != null && length >= 5 && url.startsWith("mix:")) {
            val separator = url.indexOf("<,>", 4)
            val firstUrl =
                if (separator <= 4 || separator >= length) url.substring(4) else url.substring(
                    4,
                    separator
                )
            if (!firstUrl.isNullOrEmpty()) {
                return "https:" + firstUrl
            }
        }
        return url
    }

    @JvmStatic
    fun imageUrlFor(url: String, found: Boolean): String? {
        if (!parentUrlOf(url).isNullOrEmpty() && !url.contains("{{")) {
            val lowerCase = url.lowercase()
            if (lowerCase.indexOf("?page_url=http", 7) == -1) {
                val fileExt = fileExtFromName(url, false)
                if (fileExt.isNullOrEmpty() || isImageExt(fileExt)) {
                    return url
                }
                if ((isTumblrMedia(url) && ("gifv" == fileExt || "pnj" == fileExt)) || !found || isDcinsideImage(lowerCase)) {
                    return url
                }
            }
        }
        return null
    }

    @JvmStatic
    fun shortHostOf(path: String?): String? {
        return stripHostPrefix(hostOfUrl(path, true))
    }

    @JvmStatic
    fun nextPageUrl(input: String?): String? {
        var idSegment: String?
        val url: String?
        var pageNo: Long
        var prevSeparator: Int = 0
        var parsedPageNo: Long
        val length = if (input != null) input.length else 0
        var separator = if (input != null && length != 0) lastSeparatorBefore(length, input) else 0
        if (input != null && length != 0 && separator != -1) {
            idSegment = input.substring(separator + 1)
            if (idSegment.isNullOrEmpty()) {
                pageNo = -1
            } else {
                try {
                    pageNo = idSegment.toLong()
                } catch (_: Exception) {
                    pageNo = -1
                }
            }
            if (pageNo == -1L || idSegment.length < 6) {
                while (separator > 1) {
                    prevSeparator = lastSeparatorBefore(separator - 1, input)
                    if (prevSeparator == -1) break
                    val segment = input.substring(prevSeparator + 1, separator)
                    if (segment.isNullOrEmpty()) {
                        parsedPageNo = -1
                    } else {
                        try {
                            parsedPageNo = segment.toLong()
                        } catch (_: Exception) {
                            parsedPageNo = -1
                        }
                    }
                    if (parsedPageNo != -1L && segment.length > 5) {
                        idSegment = segment
                        break
                    }
                    separator = prevSeparator
                }
            }
        } else {
            idSegment = null
        }
        if (!idSegment.isNullOrEmpty()) {
            url = twitUrl
            if (!url.isNullOrEmpty()) {
                return "$url$idSegment"
            }
        }
        return null
    }

    @JvmStatic
    fun sameSite(pageHost: String?, otherUrl: String?): Boolean {
        var pageHost = pageHost
        var otherUrl = otherUrl
        if (!pageHost.isNullOrEmpty() && !otherUrl.isNullOrEmpty()) {
            try {
                if (pageHost.endsWith("prospekt.com") && otherUrl.endsWith("prospekte.com")) {
                    return true
                }
                val pageSchemeEnd = pageHost.indexOf("://")
                if (pageSchemeEnd != -1) {
                    pageHost = pageHost.substring(pageSchemeEnd + 3)
                }
                val pageParts: Array<String?> =
                    pageHost.split(".").dropLastWhile { it.isEmpty() }.toTypedArray()
                val length = pageParts.size
                if (length == 0) {
                    return false
                }
                val otherSchemeEnd = otherUrl.indexOf("://")
                if (otherSchemeEnd != -1) {
                    otherUrl = otherUrl.substring(otherSchemeEnd + 3)
                }
                val otherParts: Array<String?> =
                    otherUrl.split(".").dropLastWhile { it.isEmpty() }.toTypedArray()
                val otherPartsSize = otherParts.size
                if (otherPartsSize == 0) {
                    return false
                }
                var commonLength = min(length, otherPartsSize)
                if (commonLength > 2) {
                    commonLength--
                }
                if (commonLength <= 0) {
                    return false
                }
                val cut = commonLength + 1
                for (index in 1..<cut) {
                    if (pageParts[length - index] != otherParts[otherPartsSize - index]) {
                        return false
                    }
                }
                return true
            } catch (e: Exception) {
                AppLog.skipped("UrlUtil.sameSite", e)
            }
        }
        return false
    }

    @JvmStatic
    fun lofiUrl(url: String, agent: String?): String? {
        return if (agent.isNullOrEmpty()) url else "$agent/s/${url.substring(agent.length + 8)}"
    }

    @JvmStatic
    fun isOfflineMht(fileSourceUrl: String?): Boolean {
        if (!fileSourceUrl.isNullOrEmpty() && fileSourceUrl.startsWith("file:///")) {
            return fileSourceUrl.endsWith(".mht")
        }
        return false
    }

    @Throws(IOException::class)
    @JvmStatic
    fun urlInputStream(filePath: String?): ContentLengthInputStream? {
        if (filePath.isNullOrEmpty()) {
            return null
        }
        return ContentLengthInputStream(
            BufferedInputStream(openFileInput(filePath), 32768),
            File(filePath).length().toInt()
        )
    }

    @JvmStatic
    fun offlineUrlFor(path: String?): String {
        val lastSlash = if (!path.isNullOrEmpty()) path.lastIndexOf('/') else 0
        if (!path.isNullOrEmpty() && lastSlash > 0 && lastSlash < path.length) {
            val fileName = path.substring(lastSlash)
            if (!fileName.isNullOrEmpty()) {
                return "file:///offline" + fileName
            }
        }
        return "file:///offline"
    }

    @JvmStatic
    fun parentUrlOf(url: String): String? {
        var trimmed = trimSlashes(url)
        if (trimmed.isNullOrEmpty()) {
            return null
        }
        if (url.startsWith("https://") || url.startsWith("http://")) {
            val host = hostOf(url, false)
            if (host.isNullOrEmpty() || host == trimmed) {
                return null
            }
        }
        val lastSlash = trimmed.lastIndexOf('/')
        if (lastSlash != -1) {
            trimmed = trimmed.substring(lastSlash + 1)
            if (trimmed.isNullOrEmpty()) {
                return null
            }
        }
        val lowerCase = trimmed.lowercase()
        for (placeholder in MainConst.placeholderWords) {
            if (lowerCase.contains(placeholder)) {
                return null
            }
        }
        return trimmed
    }

    @JvmStatic
    fun offlinePathFor(context: Context?, page: String?): String? {
        if (isOfflineMht(page)) {
            var path: String? = null
            if (!page.isNullOrEmpty() && page.startsWith("file:///offline/") && context != null) {
                val fileName = page.substring(15)
                if (!fileName.isNullOrEmpty()) {
                    path = context.filesDir.toString() + "/.page" + fileName
                }
            }
            if (!path.isNullOrEmpty()) {
                return if (File(path).exists()) path else "file:///expired"
            }
        }
        return page
    }

    /**
     * The icon of the site at [siteUrl], asked from that site itself (`/favicon.ico`), so no other service learns which
     * sites are bookmarked (2026-11-26; Google's favicon service before).
     */
    @JvmStatic
    fun faviconUrlFor(siteUrl: String?): String? {
        val host = pathOfUrl(siteUrl, true)?.lowercase()
        if (host.isNullOrEmpty() || host.contains(' ')) {
            return null
        }
        if (siteUrl == null) {
            return null
        }
        val scheme = if (siteUrl.startsWith("http://", ignoreCase = true)) "http" else "https"
        return "$scheme://$host/favicon.ico"
    }

    @JvmStatic
    fun isIpAddress(pageUrl: String?): Boolean {
        if (pageUrl == null) {
            return false
        }
        val length = pageUrl.length
        if (length == 0) {
            return false
        }
        val lastIndex = min(length - 1, 80)
        for (pattern in MainConst.loginWords) {
            try {
                if (b5Find(pageUrl, pattern, lastIndex)) {
                    return true
                }
            } catch (e: Exception) {
                AppLog.skipped("UrlUtil.isIpAddress", e)
            }
        }
        return false
    }

    @JvmStatic
    fun isImageUrl(context: Context?, audioUrl: String?, referer: String?): Boolean {
        var contentType: String?
        val httpURLConnection = openHeadConnection(context, audioUrl, referer, 0, 0, false, userAgentPref(), true)
        var found = false
        if (httpURLConnection == null) {
            return false
        }
        try {
            httpURLConnection.doInput = true
            httpURLConnection.connect()
            if (httpURLConnection.responseCode == 200) {
                try {
                    contentType = httpURLConnection.contentType
                } catch (_: Exception) {
                    contentType = null
                }
                found = contentType.isNullOrEmpty() || !contentType.startsWith("text/html")
                if (!found) {
                    val mime = mimeForPath(audioUrl)
                    if (!mime.isNullOrEmpty() && mime.startsWith("text/html")) {
                        found = true
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("UrlUtil.isImageUrl", e)
        }
        httpURLConnection.disconnect()
        return found
    }

    /** A web address whose path ends in ".pdf"; what follows "?" does not count ("viewer.html?file=a.pdf" is a page). */
    @JvmStatic
    fun isPdfUrl(url: String): Boolean =
        (url.startsWith("https://", true) || url.startsWith("http://", true)) &&
            url.substringBefore('#').substringBefore('?').endsWith(".pdf", ignoreCase = true)

    @JvmStatic
    fun schemeKind(path: String?): Int {
        if (path.isNullOrEmpty()) {
            return 0
        }
        if (path.startsWith("https://")) {
            return 8
        }
        if (path.startsWith("http://")) {
            return 7
        }
        if (path.startsWith("file:///")) {
            return 8
        }
        return if (path.startsWith("file://")) 7 else 0
    }

    @JvmStatic
    fun pageUrlOrNull(path: String?): String? {
        if (path.isNullOrEmpty() || "about:blank" == path) {
            return null
        }
        return path
    }

    @JvmStatic
    fun isFakeStream(url: String?): Boolean {
        if (url.isNullOrEmpty()) {
            return false
        }
        return url.startsWith("m3fake:") || url.startsWith("tsfake:")
    }

    @JvmStatic
    fun stripHostPrefix(pageHost: String?): String? {
        val numberSuffix = fileNumberSuffix(pageHost)
        val length = if (numberSuffix == null) 0 else numberSuffix.length
        if (numberSuffix == null || length == 0) {
            return numberSuffix
        }
        if (length > 4 && numberSuffix.startsWith("www.")) {
            return numberSuffix.substring(4)
        }
        if (length <= 2 || !numberSuffix.startsWith(".", 1)) {
            return if (length <= 7 || !numberSuffix.startsWith("mobile.")) numberSuffix else numberSuffix.substring(7)
        }
        return numberSuffix.substring(2)
    }

    @JvmStatic
    fun hostLabelUpper(host: String?): String? {
        var host = host
        var length = if (host == null) 0 else host.length
        if (host == null || length == 0) {
            return null
        }
        if (length == 1) {
            return host.uppercase()
        }
        if (length > 2 && host.startsWith(".", 1)) {
            host = host.substring(2)
            length -= 2
            if (length == 1) {
                return host.uppercase()
            }
        }
        val sb = StringBuilder()
        sb.append(host.substring(0, 1).uppercase())
        if (length <= 5 || !(host.endsWith(".com") || host.endsWith(".net"))) {
            sb.append(host.substring(1))
        } else {
            sb.append(host.substring(1, length - 4))
        }
        return sb.toString()
    }

    @JvmStatic
    fun mimeForUrl(name: String?): String? {
        return mimeForExt(extOf(name))
    }

    @JvmStatic
    fun matchesNativeHost(pageHost: String?, strict: Boolean): Boolean {
        if (pageHost.isNullOrEmpty() || nativeHost.isNullOrEmpty()) {
            return false
        }
        val host = nativeHost ?: return false
        if (pageHost.endsWith(host)) {
            return true
        }
        if (!strict || nativeHostBare.isNullOrEmpty()) {
            return false
        }
        return pageHost == nativeHostBare
    }

    @JvmStatic
    fun hasFragmentPage(url: String?): Boolean {
        if (url.isNullOrEmpty()) {
            return false
        }
        val length = url.length
        val hashIndex = url.lastIndexOf('#')
        if (hashIndex < 0 || hashIndex + 1 >= length) {
            return false
        }
        val from = hashIndex + 1
        val dashIndex = indexOfCharIn(url, '-', from, length)
        return dashIndex > from && dashIndex + 1 <= length
    }

}
