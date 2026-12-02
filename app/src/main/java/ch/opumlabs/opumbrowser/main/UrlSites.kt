package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import kotlin.Array
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.also
import kotlin.plus
import kotlin.times
import kotlin.toString

/**
 * Site rules: recognising particular sites (YouTube, Google, comic and image hosts) and their url quirks.
 */
object UrlSites {
    @JvmStatic
    fun hmgPageNumber(url: String?): Int {
        if (url == null || !UrlSites.isHmgUrl(url)) {
            return -1
        }
        val hashIndex = url.lastIndexOf('#')
        if (hashIndex < 0 || hashIndex + 1 >= url.length) {
            return -1
        }
        var pageText = url.substring(hashIndex + 1)
        val dashIndex = pageText.indexOf('-')
        if (dashIndex > 0) {
            pageText = pageText.substring(0, dashIndex)
        }
        val pageIndex = parseIntSafe(pageText) - 1
        return if (pageIndex < 0) -1 else pageIndex
    }

    @JvmStatic
    fun isFilmizle(pageHost: String?): Boolean {
        if (!pageHost.isNullOrEmpty() && pageHost.contains("filmizle")) {
            return pageHost.contains("4k") || pageHost.contains("sene")
        }
        return false
    }

    @JvmStatic
    fun isTumblrMedia(lowerCase: String?): Boolean {
        val host = hostOf(lowerCase, true)
        return !host.isNullOrEmpty() && host.endsWith("tumblr.com") && host.contains("media")
    }

    @JvmStatic
    fun isXLoginPage(pageUrl: String?, pageHost: String?): Boolean {
        if (pageUrl.isNullOrEmpty() || pageHost.isNullOrEmpty() || (pageHost != "x.com")) {
            return false
        }
        return pageUrl.endsWith("login") || pageUrl.endsWith("signup")
    }

    @JvmStatic
    fun phTitle(name: String?): String? {
        if (!name.isNullOrEmpty() && name.length > 14 && name.endsWith(" - Pornhub.com")) {
            val trimmedName = name.let { s -> s.substring(0, s.length - 14) }
            if (!trimmedName.isNullOrEmpty()) {
                return trimmedName
            }
        }
        return name
    }

    @JvmStatic
    fun isPhnGif(url: String?): Boolean {
        val host = hostOf(url, true)
        if (url == null) {
            return false
        }
        if (!host.isNullOrEmpty() && host.endsWith("phncdn.com") && url.startsWith(
                "/pics/gifs/",
                host.length
            )
        ) {
            return "gif".equals(fileExtOf(url, false), ignoreCase = true)
        }
        return false
    }

    @JvmStatic
    fun pinterestOriginal(url: String?): String? {
        val sizeStart = if (url.isNullOrEmpty() || !url.startsWith("https://i.pinimg.com/") || url.startsWith(
                "736x/",
                21
            )) 0 else url.indexOf("x/", 21)
        val sizeEnd = if (url.isNullOrEmpty() || !url.startsWith("https://i.pinimg.com/") || url.startsWith(
                "736x/",
                21
            ) || sizeStart <= 21) 0 else parseColorSafe(
                url.substring(
                    21,
                    sizeStart
                )
            )
        val sizeAt = if (url.isNullOrEmpty() || !url.startsWith("https://i.pinimg.com/") || url.startsWith(
                "736x/",
                21
            ) || sizeStart <= 21 || sizeEnd == -1 || sizeEnd >= 736) 0 else (sizeStart + 2)
        if (url.isNullOrEmpty() || !url.startsWith("https://i.pinimg.com/") || url.startsWith(
                "736x/",
                21
            ) || sizeStart <= 21 || sizeEnd == -1 || sizeEnd >= 736 || sizeAt >= url.length) {
            return null
        }
        val tail = url.substring(sizeAt)
        if (tail.isNullOrEmpty()) {
            return null
        }
        return "https://i.pinimg.com/736x/" + tail
    }

    @JvmStatic
    fun isUserScriptUrl(scriptInstallUrl: String?): Boolean {
        val pathEnd = MainUrl.pathEnd(scriptInstallUrl)
        if (scriptInstallUrl == null) {
            return false
        }
        if (pathEnd >= 6 && scriptInstallUrl.startsWith(".user.js", pathEnd - 5) && URLUtil.isNetworkUrl(scriptInstallUrl)) {
            return !scriptInstallUrl.startsWith("https://github.com/")
        }
        return false
    }

    @JvmStatic
    fun jsDelivrToGithub(path: String?): String? {
        if (path == null || path.length <= 28 || !path.startsWith("https://cdn.jsdelivr.net/gh/")) {
            return null
        }
        var masterIndex = path.indexOf("@master/", 28)
        masterIndex = if (masterIndex == -1) path.indexOf("@main/", 28) else 0
        if (masterIndex == -1 && masterIndex == -1) {
            return null
        }
        val repo = path.substring(28, masterIndex)
        if (repo.isNullOrEmpty()) {
            return null
        }
        val filePath = path.substring(masterIndex + 1)
        if (filePath.isNullOrEmpty()) {
            return null
        }
        return "https://raw.githubusercontent.com/$repo/$filePath"
    }

    @JvmStatic
    fun isYouTubeHost(pageHost: String?): Boolean {
        val length = if (pageHost == null) 0 else pageHost.length
        if (pageHost == null || length < 11 || !pageHost.endsWith("youtube.com")) {
            return false
        }
        if (length == 11) {
            return true
        }
        if (length >= 13) {
            if (pageHost.startsWith("m.", length - 13)) {
                return true
            }
            if (length >= 15 && pageHost.startsWith("www.", length - 15)) {
                return true
            }
        }
        return pageHost.startsWith("/", length - 12)
    }

    @JvmStatic
    fun isYouTubeShorts(pageUrl: String?): Boolean {
        if (pageUrl.isNullOrEmpty()) {
            return false
        }
        val youTubeAt = pageUrl.indexOf("youtube.com/")
        if (youTubeAt == -1) {
            return false
        }
        val shortsAt = pageUrl.indexOf("shorts/", youTubeAt + 12)
        return shortsAt != -1 && shortsAt + 7 < pageUrl.length
    }

    @JvmStatic
    fun isYouTubeUrl(pageUrl: String?): Boolean {
        return isYouTubeHost(hostOf(pageUrl, true))
    }

    @JvmStatic
    fun isDcinsideImage(url: String?): Boolean {
        val host = hostOf(url, true)
        if (host.isNullOrEmpty()) {
            return false
        }
        if (!host.endsWith("dcinside.com") && !host.endsWith("dcinside.co.kr")) {
            return false
        }
        val length = host.length
        val start = length + 1
        if (url == null) {
            return false
        }
        if (url.startsWith("viewimage", start)) {
            return url.indexOf(".php", length + 10) != -1
        }
        return url.startsWith("dccon", start) && url.indexOf(".php", length + 6) != -1
    }

    @JvmStatic
    fun isYouTubeWatch(url: String?): Boolean {
        val hostIndex = if (url.isNullOrEmpty()) 0 else url.indexOf("youtube.com/")
        if (url.isNullOrEmpty() || hostIndex == -1) {
            return false
        }
        val watchIndex = url.indexOf("watch?", hostIndex + 12)
        if (watchIndex != -1) {
            val videoParam = url.indexOf("v=", watchIndex + 6)
            return videoParam != -1 && videoParam + 2 < url.length
        }
        val shortsIndex = url.indexOf("shorts/", watchIndex + 12)
        return shortsIndex != -1 && shortsIndex + 7 < url.length
    }

    @JvmStatic
    fun isHmgPath(title: String): Boolean {
        val host = hostOf(title, true)
        val length = if (host == null) 0 else host.length
        if (host == null || length == 0) {
            return false
        }
        return title.startsWith("/h/", length)
    }

    @JvmStatic
    fun isEmgUrl(page: String?): Boolean {
        return isEmgPath(page, hostOf(page, true))
    }

    @JvmStatic
    fun isEmgPath(page: String?, path: String?): Boolean {
        val length = if (path == null) 0 else path.length
        if (path == null || length == 0 || !path.endsWith("e-hentai.org")) {
            return false
        }
        if (page == null) {
            return false
        }
        return page.startsWith("/s/", length) || page.startsWith("/lofi/s/", length)
    }

    @JvmStatic
    fun isGoogleUserContent(url: String?): Boolean {
        val host = hostOf(url, true)
        if (host.isNullOrEmpty()) {
            return false
        }
        return host.endsWith("googleusercontent.com")
    }

    @JvmStatic
    fun stripHitomiTitle(rawTitle: String?, title: String?): String? {
        return if (rawTitle.isNullOrEmpty() || title.isNullOrEmpty() || !rawTitle.endsWith("hitomi.la") || 12 >= title.length || !title.endsWith(
                " | Hitomi.la"
            )
        ) title else title.let { s -> s.substring(0, s.length - 12) }
    }

    @JvmStatic
    fun isGoogleHome(pageHost: String?): Boolean {
        val length = if (pageHost == null) 0 else pageHost.length
        if (pageHost == null || length == 0 || !pageHost.endsWith("google.com")) {
            return false
        }
        if (length > 10 && pageHost.lastIndexOf('.', length - 10) != length - 11) {
            return pageHost == "https://google.com"
        }
        return true
    }

    @JvmStatic
    fun comicSiteKind(host: String?): Int {
        if (host.isNullOrEmpty()) {
            return 0
        }
        if (host.endsWith("hitomi.la")) {
            return 1
        }
        return if (host.endsWith("manatoki.net") || host.endsWith("newtoki.com")) 2 else 0
    }

    @JvmStatic
    fun isGoogleSearch(pageUrl: String?): Boolean {
        if (pageUrl.isNullOrEmpty()) {
            return false
        }
        return pageUrl.startsWith("https://www.google.com/search")
    }

    @JvmStatic
    fun youTubeIdOf(pageUrl: String?): String? {
        var length: Int = 0
        val hostIndex = if (pageUrl.isNullOrEmpty()) 0 else pageUrl.indexOf("youtube.com/")
        val watchIndex = if (pageUrl.isNullOrEmpty() || hostIndex == -1) 0 else pageUrl.indexOf("watch?", hostIndex + 12)
        val videoParam = if (pageUrl.isNullOrEmpty() || hostIndex == -1 || watchIndex == -1) 0 else pageUrl.indexOf("v=", watchIndex + 6)
        val start = if (pageUrl.isNullOrEmpty() || hostIndex == -1 || watchIndex == -1 || videoParam == -1) 0 else (videoParam + 2)
        if (pageUrl.isNullOrEmpty() || hostIndex == -1 || watchIndex == -1 || videoParam == -1 || start >= (pageUrl.length.also { length = it })) {
            return null
        }
        val end = videoParam + 13
        return if (end >= length) pageUrl.substring(start) else pageUrl.substring(start, end)
    }

    @JvmStatic
    fun youTubeVideoId(pageUrl: String?): String? {
        val length = if (pageUrl == null) 0 else pageUrl.length
        val hostIndex = if (pageUrl == null || length == 0) 0 else pageUrl.indexOf("youtube.com/")
        if (pageUrl == null || length == 0 || hostIndex == -1) {
            return null
        }
        val watchIndex = pageUrl.indexOf("watch?", hostIndex + 12)
        if (watchIndex != -1) {
            val videoParam = pageUrl.indexOf("v=", watchIndex + 6)
            val start = if (videoParam == -1) 0 else (videoParam + 2)
            if (videoParam == -1 || start >= length) {
                return null
            }
            val end = videoParam + 13
            return if (end >= length) pageUrl.substring(start) else pageUrl.substring(start, end)
        }
        val shortsIndex = pageUrl.indexOf("shorts/", watchIndex + 12)
        val start = if (shortsIndex == -1) 0 else (shortsIndex + 7)
        if (shortsIndex == -1 || start >= length) {
            return null
        }
        val end = shortsIndex + 18
        return if (end >= length) pageUrl.substring(start) else pageUrl.substring(start, end)
    }

    @JvmStatic
    fun isHitomi(pageHost: String?): Boolean {
        if (pageHost.isNullOrEmpty()) {
            return false
        }
        return pageHost.endsWith("hitomi.la")
    }

    @JvmStatic
    fun isHmgUrl(url: String?): Boolean {
        return isHitomiReader(url, hostOf(url, true))
    }

    @JvmStatic
    fun isHitomiReader(url: String?, host: String?): Boolean {
        val length = if (host == null) 0 else host.length
        if (host == null || length == 0 || !host.endsWith("hitomi.la")) {
            return false
        }
        if (url == null) {
            return false
        }
        return url.startsWith("/reader/", length)
    }

    @JvmStatic
    fun githubRawToRepo(path: String?): String? {
        var parts: Array<String>? = null
        val pathText: String?
        val length = if (path == null || path.length <= 34 || !path.startsWith("https://raw.githubusercontent.com/")) 0 else (path.substring(
                34
            ).split("/".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                .also { parts = it }).size
        if (path == null || path.length <= 34 || !path.startsWith("https://raw.githubusercontent.com/") || length < 4) {
            return null
        }
        val partList = parts ?: return null
        val user = partList[0]
        val repo = partList[1]
        var index = 3
        if (length >= 5 && partList[2] == "refs" && partList[3] == "heads") {
            pathText = partList[4]
            index = 5
        } else {
            pathText = partList[2]
        }
        val sb = StringBuilder()
        while (index < length) {
            sb.append(partList[index])
            if (index < length - 1) {
                sb.append("/")
            }
            index++
        }
        val url = sb.toString()
        if (url.isEmpty()) {
            return null
        }
        return (StringBuilder("https://cdn.jsdelivr.net/gh/").append(user).append("/").append(repo).append("@")).append(pathText).append("/").append(url).toString()
    }
}
