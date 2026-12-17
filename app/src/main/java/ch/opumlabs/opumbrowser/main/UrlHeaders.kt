package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleUserContent
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import android.content.Context
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.main.WebData.userAgentPref
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import java.net.HttpURLConnection
import java.util.HashMap
import kotlin.Boolean
import kotlin.Exception
import kotlin.String
import kotlin.plus
import kotlin.times

/**
 * Request headers, cookies and accept types for page, video and image requests.
 */
object UrlHeaders {
    @JvmStatic
    fun isMediaResponse(httpURLConnection: HttpURLConnection): Boolean {
        try {
            val contentType = httpURLConnection.contentType
            if (contentType.isNullOrEmpty()) {
                return false
            }
            return contentType.startsWith("image") || contentType.startsWith("video") || contentType.startsWith(
                "audio"
            )
        } catch (_: Exception) {
            return false
        }
    }

    @JvmStatic
    fun requestHeadersFor2(context: Context?, videoUrl: String?, pageUrl: String?): HashMap<String, String> {
        var pageUrl = pageUrl
        val cookies: String?
        val referer: String?
        val map: HashMap<String, String> = HashMap()
        var found = false
        if (isGoogleSearch(pageUrl)) {
            referer = null
            cookies = null
        } else {
            if (isGoogleUserContent(videoUrl)) {
                pageUrl = videoUrl
            } else if (pageUrl.isNullOrEmpty()) {
                val mainApp: MainApp? = MainApp.from(context)
                if (mainApp != null && "https://missav.com" == mainApp.hostCacheValue(videoUrl)) {
                    found = true
                }
            } else {
                MainApp.from(context)?.let { mainApp ->
                    val cachedHost = mainApp.hostCacheValue(videoUrl)
                    if (!cachedHost.isNullOrEmpty()) {
                        map.put("Origin", cachedHost)
                    }
                }
            }
            val cookie = cookieFor(context, videoUrl)
            if (pageUrl.isNullOrEmpty()) {
                pageUrl = videoUrl
            }
            val pageReferer = pageUrl
            cookies = cookie
            referer = pageReferer
        }
        map.put("Accept", acceptHeaderFor(videoUrl))
        map.put("Accept-Encoding", "gzip, identity")
        if (!found) {
            map.put("User-Agent", userAgentPref())
        }
        if (!referer.isNullOrEmpty()) {
            map.put("Referer", referer)
        }
        if (!cookies.isNullOrEmpty()) {
            map.put("Cookie", cookies)
        }
        return map
    }

    @JvmStatic
    fun acceptHeaderFor(url: String?): String {
        if (isImagePath(url)) {
            return "application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.9"
        }
        var isMedia = false
        if (MainUrl.isMediaUrl(url, false)) {
            return "application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.9"
        }
        val host = hostOf(url, true)
        if (!host.isNullOrEmpty() && (host.endsWith("giphy.com") || host.endsWith("tumblr.com"))) {
            isMedia = host.contains("media")
        }
        return if (!isMedia) "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.9" else "application/xhtml+xml,application/xml;q=0.9,image/webp,image/apng,*/*;q=0.8,application/signed-exchange;v=b3;q=0.9"
    }

    /**
     * The cookies the browser keeps for [url], for a request to [url] itself. Never the page's (the referer's): they
     * would go to whatever host the file is on (2026-12-17 review: a picture on another server got the page's login).
     */
    @JvmStatic
    fun cookieFor(context: Context?, url: String?): String? {
        if (url.isNullOrEmpty()) return null
        val cookieManager = MainApp.cookieManager(context) ?: return null
        return cookieManager.getCookie(url)
    }

    @JvmStatic
    fun requestHeadersFor(context: Context?, referer: String?, userAgentText: String?): HashMap<String, String>? {
        var userAgentText = userAgentText
        val cookie: String?
        if (!referer.isNullOrEmpty()) {
            try {
                val map: HashMap<String, String> = HashMap()
                var found = false
                if (isGoogleSearch(userAgentText)) {
                    cookie = null
                    userAgentText = null
                } else {
                    if (UrlSites.isGoogleUserContent(referer)) {
                        userAgentText = referer
                    } else if (userAgentText.isNullOrEmpty()) {
                        val mainApp: MainApp? = MainApp.from(context)
                        if (mainApp != null && "https://missav.com" == mainApp.hostCacheValue(referer)) {
                            found = true
                        }
                    } else {
                        MainApp.from(context)?.let { mainApp ->
                            val cachedHost = mainApp.hostCacheValue(referer)
                            if (!cachedHost.isNullOrEmpty()) {
                                map.put("Origin", cachedHost)
                            }
                        }
                    }
                    cookie = cookieFor(context, referer) // the address asked for (named referer here)
                    if (userAgentText.isNullOrEmpty()) {
                        userAgentText = referer
                    }
                }
                map.put("Accept", UrlHeaders.acceptHeaderFor(referer))
                map.put("Accept-Encoding", "identity")
                if (!found) {
                    map.put("User-Agent", userAgentPref())
                }
                if (!userAgentText.isNullOrEmpty()) {
                    map.put("Referer", userAgentText)
                }
                if (!cookie.isNullOrEmpty()) {
                    map.put("Cookie", cookie)
                }
                return map
            } catch (e: Exception) {
                AppLog.skipped("UrlHeaders.requestHeadersFor", e)
            }
        }
        return null
    }

    @JvmStatic
    fun glideUrlFor(context: Context?, imageUrl: String?, referer: String?): GlideUrl? {
        var referer = referer
        val cookie: String?
        var refererValue: String? = null
        if (imageUrl.isNullOrEmpty()) {
            return null
        }
        if (isGoogleSearch(referer)) {
            cookie = null
        } else {
            if (isGoogleUserContent(imageUrl)) {
                referer = imageUrl
            }
            val refererCookie = cookieFor(context, imageUrl)
            if (referer.isNullOrEmpty()) {
                referer = imageUrl
            }
            cookie = refererCookie
            refererValue = referer
        }
        val builder = LazyHeaders.Builder()
        builder.addHeader("Accept", acceptHeaderFor(imageUrl))
        builder.addHeader("Accept-Encoding", "identity")
        builder.addHeader("User-Agent", userAgentPref())
        if (!refererValue.isNullOrEmpty()) {
            builder.addHeader("Referer", refererValue)
        }
        if (!cookie.isNullOrEmpty()) {
            builder.addHeader("Cookie", cookie)
        }
        return GlideUrl(imageUrl, builder.build())
    }
}
