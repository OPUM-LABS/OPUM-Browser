package ch.opumlabs.opumbrowser.web

import android.text.TextUtils
import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.StreamUtil.parseJson
import ch.opumlabs.opumbrowser.main.TextFormat.parseFontList
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeIdOf
import ch.opumlabs.opumbrowser.main.ScreenUtil.isFullScreenOff
import ch.opumlabs.opumbrowser.main.FileNames.parentPathOf
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import org.json.JSONObject
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem

/**
 * Reading a page's HTML for the reader: its main picture, child text, Open Graph address and JSON-LD data,
 * and the head and body of the reader page built from them.
 */
object ReadHtml {

    @JvmStatic
    fun ampImage(document: Document?): String? {
        if (document == null) {
            return null
        }
        try {
            val elementsSelect = document.select("amp-img")
            if (elementsSelect.isNotEmpty()) {
                for (element in elementsSelect) {
                    val src = imageSrc(element)
                    if (!src.isNullOrEmpty()) {
                        return src
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.ampImage", e)
        }
        return null
    }

    @JvmStatic
    fun figureImage(document: Document?): String? {
        if (document == null) {
            return null
        }
        try {
            val elementsSelect = document.select("figure")
            if (elementsSelect.isNotEmpty()) {
                for (element in elementsSelect) {
                    val childImage: String? = firstChildImage(element)
                    if (!childImage.isNullOrEmpty()) {
                        return childImage
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.figureImage", e)
        }
        return null
    }

    @JvmStatic
    fun firstChildImage(element: Element?): String? {
        if (element == null) return null
        val elementsChildren = element.children()
        for (child in elementsChildren) {
            val src = imageSrc(child)
            if (!src.isNullOrEmpty()) {
                return src
            }
            val childImage: String? = firstChildImage(child)
            if (!childImage.isNullOrEmpty()) {
                return childImage
            }
        }
        return null
    }

    @JvmStatic
    fun mainImage(document: Document?, poster: Boolean): String? {
        var src: String? = null
        if (document == null) {
            return null
        }
        if (poster) {
            val ogImage = ogUrl(document)
            if (UrlSites.isYouTubeWatch(ogImage)) {
                val youTubeId = UrlSites.youTubeIdOf(ogImage)
                val youTubeThumb = if (youTubeId.isNullOrEmpty()) null else "https://img.youtube.com/vi/$youTubeId/0.jpg"
                if (!youTubeThumb.isNullOrEmpty()) {
                    return youTubeThumb
                }
            }
        }
        try {
            val elementsSelect = document.select("meta[property=og:image]")
            if (elementsSelect.isNotEmpty()) {
                val metaContent = elementsSelect.attr("content")
                if (isGoodImage(metaContent)) {
                    src = metaContent
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.mainImage", e)
        }
        if (!src.isNullOrEmpty()) {
            return src
        }
        val figure: String? = figureImage(document)
        if (!figure.isNullOrEmpty()) {
            return figure
        }
        val picture: String? = pictureImage(document)
        if (!picture.isNullOrEmpty()) {
            return picture
        }
        val firstImg = firstImage(document)
        return if (!firstImg.isNullOrEmpty()) firstImg else ampImage(document)
    }

    @JvmStatic
    fun htmlHead(dark: Boolean, firstLoad: Boolean): StringBuilder {
        val textColor = if (AppState.darkUi) "white;}" else "black;}"
        val sb =
            StringBuilder().append("<!DOCTYPE html><html dir='auto'><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>")
        if (AppState.darkUi) {
            sb.append("::selection{background:#1976d2;color:white;}")
        } else {
            sb.append("::selection{background:#b3e5fc;color:black;}")
        }
        sb.append("font{background:transparent !important;box-shadow:none !important;}")
        if (dark) {
            sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:16px 16px 40px 16px;}")
        } else {
            sb.append("@font-face{font-family:opum_user_font;src:url(\"opum_user_font.ttf\")}body,body *:not([class*=\"icon\"]):not([class^=\"fa\"]):not(ion-icon){font-family:opum_user_font !important;}")
            if (firstLoad) {
                if (ScreenUtil.isFullScreenOff()) {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:48px 16px 440px 16px;}")
                } else {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:20px 16px 440px 16px;}")
                }
            } else if (ScreenUtil.isFullScreenOff()) {
                sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:48px 16px 80px 16px;}")
            } else {
                sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:20px 16px 80px 16px;}")
            }
            sb.append("img{margin:0 auto 20px auto;display:block;max-width:100%;height:auto;user-select:none;}")
        }
        sb.append("p{margin:0 auto 32px auto;line-height:1.6;word-wrap:break-word;font-size:18px;color:").append(textColor).append("</style>")
        if (ReadSettings.fontBold.value) {
            sb.append("<style id='sb_bold_style'>body,body *:not([class*=\"icon\"]):not([class^=\"fa\"]):not(ion-icon){font-weight:bold !important;}</style>")
        }
        sb.append("</head><body>")
        return sb
    }

    /**
     * The page's text and addresses go into the reader's own HTML escaped: text the site showed as code
     * (`<img onerror=…>`) must stay text, and a quote in an address must not end the attribute.
     */
    private fun text(value: String?): String = TextUtils.htmlEncode(value.orEmpty()).replace("\n", "<br>").replace("\u2028", "<br>")

    private fun attr(value: String?): String = TextUtils.htmlEncode(value.orEmpty())

    @JvmStatic
    fun childText(element: Element?, poster: Boolean): String {
        if (element == null) return ""
        val elementsChildren = element.children()
        for (child in elementsChildren) {
            val childSrc: String? = if (poster) posterUrl(child) else imageSrc(child)
            if (!childSrc.isNullOrEmpty()) {
                return "<img src='${attr(childSrc.replace("http://", "https://"))}' onerror=\"this.style.display='none';\"></img>"
            }
            val innerText: String = childText(child, poster)
            if (!innerText.isNullOrEmpty()) {
                return innerText
            }
        }
        return ""
    }

    @JvmStatic
    fun imageSrc(element: Element?): String? {
        if (element == null) return null
        val attributes = element.attributes()
        if ("amp-img" == element.tagName()) {
            for (attribute in attributes) {
                val key = attribute.key
                if ("placeholder" == key) {
                    return null
                }
                if ("width" == key || "height" == key) {
                    if (parseIntSafe(attribute.value) < 40) {
                        return null
                    }
                }
            }
        }
        for (attribute in attributes) {
            val parsedValue = TextFormat.parseFontList(attribute.value)
            if (parsedValue != null && isGoodImage(parsedValue)) {
                return parsedValue
            }
        }
        return null
    }

    @JvmStatic
    fun firstImage(document: Document?): String? {
        if (document == null) {
            return null
        }
        try {
            val elementsSelect = document.select("img")
            if (elementsSelect.isNotEmpty()) {
                for (element in elementsSelect) {
                    val src = imageSrc(element)
                    if (!src.isNullOrEmpty()) {
                        return src
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.firstImage", e)
        }
        return null
    }

    @JvmStatic
    fun buildPage(
        readItems: ArrayList<ReadItem?>?,
        withVideo: Boolean,
        dark: Boolean,
        firstLoad: Boolean,
        head: String?,
        imageIndex: Int
    ): String? {
        val sb: StringBuilder?
        var frameIndex = imageIndex
        if (readItems.isNullOrEmpty()) {
            return null
        }
        var inList = false
        if (dark) {
            val textColor = if (AppState.darkUi) "white;}" else "black;}"
            if (frameIndex <= 0) {
                frameIndex = 56
            } else if (frameIndex > 100) {
                frameIndex = 100
            }
            sb = StringBuilder()
            sb.append("<!DOCTYPE html><html dir='auto'><head><meta charset=\"utf-8\"/><meta property='og:url' content='https://www.youtube.com/watch?v=sb_read_")
            sb.append(head)
            sb.append("'>")
            if (withVideo) {
                sb.append("<meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>")
                if (AppState.darkUi) {
                    sb.append("::selection{background:#1976d2;color:white;}")
                } else {
                    sb.append("::selection{background:#b3e5fc;color:black;}")
                }
                sb.append("font{background:transparent !important;box-shadow:none !important;}@font-face{font-family:opum_user_font;src:url(\"opum_user_font.ttf\")}body,body *:not([class*=\"icon\"]):not([class^=\"fa\"]):not(ion-icon){font-family:opum_user_font !important;}")
                if (ScreenUtil.isFullScreenOff()) {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:48px 0 80px 0;}")
                } else {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:20px 0 80px 0;}")
                }
                sb.append("img{padding:0 16px 0 16px;margin:0 auto 20px auto;display:block;max-width:100%;height:auto;user-select:none;}iframe{margin:40px auto 40px auto;display:block;width:100vw;height:")
                sb.append(frameIndex)
                sb.append("vw;user-select:none;}p{padding:0 16px 0 16px;margin:0 auto 32px auto;line-height:1.6;word-wrap:break-word;font-size:18px;color:")
                sb.append(textColor)
                sb.append("</style>")
                if (ReadSettings.fontBold.value) {
                    sb.append("<style id='sb_bold_style'>body,body *:not([class*=\"icon\"]):not([class^=\"fa\"]):not(ion-icon){font-weight:bold !important;}</style>")
                }
                sb.append("</head><body>")
            } else {
                sb.append("<meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes'/>")
                if (ZoneSettings.userFont.value || ZoneSettings.fontBold.value) {
                    sb.append("<style id='sb_font_style'>")
                    if (ZoneSettings.userFont.value) {
                        sb.append("@font-face{font-family:opum_user_font;src:url(\"opum_user_font.ttf\")}")
                    }
                    sb.append("body,body *:not([class*=\"icon\"]):not([class^=\"fa\"]):not(ion-icon){")
                    if (ZoneSettings.userFont.value) {
                        sb.append("font-family:opum_user_font !important;")
                    }
                    if (ZoneSettings.fontBold.value) {
                        sb.append("font-weight:bold !important;")
                    }
                    sb.append("}</style>")
                }
                sb.append("<style>")
                if (ScreenUtil.isFullScreenOff()) {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:48px 0 40px 0;}")
                } else {
                    sb.append("body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:20px 0 40px 0;}")
                }
                sb.append("img{padding:0 16px 0 16px;margin:0 auto 20px auto;display:block;max-width:100%;height:auto;}iframe{margin:40px auto 40px auto;display:block;width:100vw;height:")
                sb.append(frameIndex)
                sb.append("vw;}p{padding:0 16px 0 16px;margin:0 auto 32px auto;line-height:1.6;word-wrap:break-word;font-size:18px;}</style></head><body>")
            }
        } else {
            sb = htmlHead(false, firstLoad)
        }
        val size = readItems.size
        var newIndex = 0
        var index = 0
        var first = true
        while (index < size) {
            val readItem = readItems[index]
            index++
            if (readItem != null) {
                val itemKind = readItem.itemKind
                if (itemKind != 1 && itemKind != 3) {
                    first = inList
                }
                if (itemKind == 1) {
                    if (!readItem.articleTitle.isNullOrEmpty()) {
                        val textColor = if (AppState.darkUi) "white;'>" else "black;'>"
                        readItem.index = newIndex
                        sb.append("<p id='")
                        sb.append(newIndex)
                        if (dark) {
                            sb.append("'style='padding:0 16px 0 16px;margin:0 auto 20px auto;line-height:1.4;word-wrap:break-word;font-size:24px;font-weight:bold;color:")
                        } else {
                            sb.append("'style='margin:0 auto 20px auto;line-height:1.4;word-wrap:break-word;font-size:24px;font-weight:bold;color:")
                        }
                        sb.append(textColor)
                        sb.append(text(readItem.articleTitle))
                        sb.append("</p>")
                        newIndex++
                    }
                } else if (itemKind == 2) {
                    if (!readItem.articleTitle.isNullOrEmpty()) {
                        readItem.index = newIndex
                        sb.append("<p id='")
                        sb.append(newIndex)
                        if (readItem.isTitle) {
                            val textColor = if (AppState.darkUi) "white;'>" else "black;'>"
                            if (dark) {
                                sb.append("'style='padding:0 16px 0 16px;margin:0 auto 0 auto;line-height:1.6;word-wrap:break-word;font-size:18px;color:")
                            } else {
                                sb.append("'style='margin:0 auto 0 auto;line-height:1.6;word-wrap:break-word;font-size:18px;color:")
                            }
                            sb.append(textColor)
                        } else {
                            sb.append("'>")
                        }
                        sb.append(text(readItem.articleTitle))
                        sb.append("</p>")
                        newIndex++
                    }
                } else if (itemKind == 3) {
                    if (!readItem.subTitle.isNullOrEmpty()) {
                        readItem.subTitle = readItem.subTitle?.replace("http://", "https://")
                        if (first) {
                            if (dark) {
                                sb.append("<img style='padding:0 16px 0 16px;margin:0 auto 24px auto;display:block;max-width:100%;width:100%;height:auto;user-select:none;' src='")
                            } else {
                                sb.append("<img style='margin:0 auto 24px auto;display:block;max-width:100%;width:100%;height:auto;user-select:none;' src='")
                            }
                            first = false
                        } else {
                            sb.append("<img src='")
                        }
                        sb.append(attr(readItem.subTitle))
                        sb.append("' onerror=\"this.style.display='none';\"></img>")
                    }
                } else if (itemKind == 4 && URLUtil.isNetworkUrl(readItem.imageText)) {
                    // web addresses only: a javascript: frame would run in the reader with the site's address
                    sb.append("<iframe src='")
                    sb.append(attr(readItem.imageText))
                    sb.append("' frameborder='0'></iframe>")
                }
                inList = false
            }
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    @JvmStatic
    fun ogUrl(document: Document?): String? {
        if (document == null) {
            return null
        }
        try {
            val elementsSelect = document.select("meta[property=og:url]")
            if (elementsSelect.isNotEmpty()) {
                val ogContent = elementsSelect.attr("content")
                if (URLUtil.isNetworkUrl(ogContent)) {
                    return ogContent
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.ogUrl", e)
        }
        return null
    }

    @JvmStatic
    fun pictureImage(document: Document?): String? {
        if (document == null) {
            return null
        }
        try {
            val elementsSelect = document.select("picture")
            if (elementsSelect.isNotEmpty()) {
                for (element in elementsSelect) {
                    val childImage: String? = firstChildImage(element)
                    if (!childImage.isNullOrEmpty()) {
                        return childImage
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ReadHtml.pictureImage", e)
        }
        return null
    }

    @JvmStatic
    fun posterUrl(element: Element?): String? {
        if (element == null) return null
        val attributes = element.attributes()
        for (attribute in attributes) {
            if ("poster" == attribute.key) {
                val parsedValue = TextFormat.parseFontList(attribute.value)
                if (parsedValue != null && isGoodImage(parsedValue)) {
                    return parsedValue
                }
            }
        }
        return null
    }

    @JvmStatic
    fun filterItems(readItems: ArrayList<ReadItem?>?): ArrayList<ReadItem?>? {
        var kept: ArrayList<ReadItem?>? = null
        if (!readItems.isNullOrEmpty()) {
            for (readItem in readItems) {
                if (readItem != null && (readItem.itemKind == 1 || readItem.itemKind == 2)) {
                    if (!readItem.articleTitle.isNullOrEmpty()) {
                        if (kept == null) {
                            kept = ArrayList()
                        }
                        kept.add(readItem)
                    }
                }
            }
        }
        return kept
    }

    @JvmStatic
    fun jsonLd(document: Document?): JSONObject? {
        var jsonText: String? = null
        if (document == null) return null
        val elementsSelect = document.select("script")
        if (elementsSelect.isEmpty()) return null
        for (element in elementsSelect) {
            jsonText = element.html()
            if (!jsonText.isNullOrEmpty() && jsonText.startsWith("var ytInitialPlayerResponse = {\"responseContext")) {
                jsonText = jsonText.substring(30)
                break
            }
        }
        return parseJson(jsonText)
    }

    @JvmStatic
    fun isGoodImage(dir: String): Boolean {
        if (!URLUtil.isNetworkUrl(dir) || dir.endsWith("icon.png") || dir.endsWith("logo.png") || dir.endsWith(
                "svg"
            ) || dir.startsWith("https://news.google.com") || dir.startsWith("https://imgmo.seoul.co.kr/img//mexpand")
        ) {
            return false
        }
        val parentPath = FileNames.parentPathOf(null, dir)
        if (parentPath == null || parentPath.length >= 10) {
            return true
        }
        return if (parentPath.contains("icon") || parentPath.contains("logo")) false else true
    }
}
