package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.needsTextZoom
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings

/**
 * Dark pages through a style tag (id sb_dark_style): per-site CSS where the WebView can't darken pages itself
 * ([lacksAlgorithmicDark]), and a few sites that need their own rules on every version. Pages where text zoom applies
 * also get their images dimmed to the brightness setting. [REMOVE] takes the tag out again.
 */
internal object SiteDarkStyles {
    const val REMOVE = "var edk=document.getElementById('sb_dark_style');if(edk){document.head.removeChild(edk);}"

    private const val YOUTUBE_CSS = "html,body{background:black !important;color:white !important;}div[class*=\"metadata\"],div[class*=\"comment\"],*[class=\"section\"]{color:white;}div[class*=\"text\"],div[class*=\"cbox\"],span[class*=\"title\"],button[class*=\"comment\"],button[class*=\"button\"]{color:#aaa;}ytm-badge,div[class*=\"comment-simplebox-input\"]{-webkit-filter:invert(1)hue-rotate(180deg);}"
    private const val PAGE_CSS = "html,img,video,iframe,canvas,*[style*=\"url(\"]{-webkit-filter:invert(1)hue-rotate(180deg);}"
    private const val AMAZON_CSS = "span[class=\"a-button-inner\"]{background:black !important;color:white !important;}"
    private const val FANDOM_CSS = "body{background:black !important;color:white !important;}p{color:white !important;}"
    private const val ELEKTRA_CSS = "div[class*=\"imageContainer\"]{-webkit-filter:invert(1)hue-rotate(180deg);}"

    /**
     * The style script for the page: the site's dark CSS, [REMOVE] when dark mode is off ([secret]: the page may still
     * carry the tag), or null when there is nothing to do.
     */
    @JvmStatic
    fun forPage(pageUrl: String?, pageHost: String?, darkWeb: Boolean, secret: Boolean): String? {
        if (lacksAlgorithmicDark()) {
            if ((!darkWeb && !secret) || pageUrl.isNullOrEmpty()) {
                return null
            }
            if (isImagePath(pageUrl) || MEDIA_ENDINGS.any { pageUrl.endsWith(it) }) {
                return imageDimJs(pageUrl, darkWeb, secret)
            }
            if (pageHost.isNullOrEmpty() || PLAIN_HOSTS.any { pageHost.endsWith(it) }) {
                return imageDimJs(pageUrl, darkWeb, secret)
            }
            if (!darkWeb) {
                return REMOVE
            }
            return styleTag(pageUrl, if (isYouTubeHost(pageHost)) YOUTUBE_CSS else PAGE_CSS)
        }
        if (pageHost.isNullOrEmpty()) {
            return null
        }
        val siteCss = when {
            !pageUrl.isNullOrEmpty() && pageUrl.startsWith("https://www.amazon.") -> AMAZON_CSS
            pageHost.endsWith("fandom.com") -> FANDOM_CSS
            pageHost.endsWith("www.elektra.com.mx") -> ELEKTRA_CSS
            else -> return imageDimJs(pageUrl, darkWeb, secret)
        }
        if (!darkWeb) {
            return if (secret) REMOVE else null
        }
        return styleTag(pageUrl, siteCss)
    }

    /** Only the image dimming (where text zoom applies); [REMOVE] when dark mode is off and [secret]. */
    @JvmStatic
    fun imageDimJs(pageUrl: String?, darkWeb: Boolean, secret: Boolean): String? {
        if (!needsTextZoom(pageUrl)) {
            return null
        }
        if (darkWeb) {
            return styleTag(pageUrl, "")
        }
        return if (secret) REMOVE else null
    }

    private val MEDIA_ENDINGS = listOf(".mp4", ".webm", ".m3u8", ".mov", ".flv", ".aac", ".mp3")
    private val PLAIN_HOSTS = listOf("giphy.com", "pornhub.com", "imdb.com", "wowhead.com")

    private fun styleTag(pageUrl: String?, css: String): String {
        val dim = if (needsTextZoom(pageUrl)) "img{-webkit-filter:brightness(${BrowserSettings.imgBright.value}%);}" else ""
        return "if(document.head){if(!document.getElementById('sb_dark_style')){var ele=document.createElement('style');ele.id='sb_dark_style';ele.innerText='$css$dim';document.head.appendChild(ele);}}"
    }
}
