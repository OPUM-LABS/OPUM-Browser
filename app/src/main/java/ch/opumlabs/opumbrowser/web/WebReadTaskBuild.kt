package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.web.ReadHtml.childText
import ch.opumlabs.opumbrowser.web.ReadHtml.firstImage
import ch.opumlabs.opumbrowser.web.ReadHtml.imageSrc
import ch.opumlabs.opumbrowser.web.ReadHtml.jsonLd
import ch.opumlabs.opumbrowser.web.ReadHtml.posterUrl
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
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
import ch.opumlabs.opumbrowser.main.MainUtil
import org.json.JSONObject
import androidx.webkit.URLUtilCompat
import ch.opumlabs.opumbrowser.web.WebReadTask
import net.dankito.readability4j.Article
import org.jsoup.select.NodeTraversor
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.FileNames

// Building the reader page from the parsed article: the paragraphs and pictures (as read items) and the reader's HTML.

/** A YouTube page: the description as the article, the embedded player, and a preview image. */
fun WebReadTask.parseJsonArticle(videoId: String?, document: Document?) {
    val videoJson = jsonLd(document)

    val paragraphs = videoJson?.let { descriptionParagraphs(it) }
    imageList = if (paragraphs.isNullOrEmpty()) arrayListOf<String?>("YouTube") else paragraphs

    // the embeddable player, and its height in % of its width
    var embedUrl = try {
        videoJson?.getJSONObject("microformat")?.getJSONObject("playerMicroformatRenderer")
            ?.getJSONObject("embed")?.getString("iframeUrl")
    } catch (_: Exception) {
        null
    }
    if (!URLUtil.isNetworkUrl(embedUrl)) embedUrl = null
    if (embedUrl != null && videoJson != null) {
        imageIndex = embedRatio(videoJson)
    } else if (!videoId.isNullOrEmpty()) {
        embedUrl = "https://www.youtube.com/embed/$videoId"
    }
    imageText = embedUrl

    if (wantSubTitle && subTitle.isNullOrEmpty()) {
        val thumbnail = videoJson?.let { largestThumbnail(it) }
        val image = when {
            !thumbnail.isNullOrEmpty() -> thumbnail
            !videoId.isNullOrEmpty() -> "https://img.youtube.com/vi/$videoId/0.jpg"
            else -> null
        }
        subTitle = image
        webReadListener?.onImageUrl(image)
    }
}

/** The video's description, one entry per paragraph (the whole text when it has only one); null when there is none. */
private fun WebReadTask.descriptionParagraphs(videoJson: JSONObject): ArrayList<String?>? = try {
    val raw = videoJson.getJSONObject("videoDetails").getString("shortDescription")
    val body = raw.replace("\r\n", "\n")
    if (body.isNullOrEmpty()) {
        null
    } else {
        val parts = body.split("\n\n").dropLastWhile { it.isEmpty() }
        if (parts.size < 2) {
            arrayListOf<String?>(body)
        } else {
            parts.map { it.trim { c -> c <= ' ' } }.filter { it.isNotEmpty() }.toCollection(ArrayList<String?>())
        }
    }
} catch (_: Exception) {
    null
}

/** The embedded player's height in % of its width, or 0 when the page does not say. */
private fun WebReadTask.embedRatio(videoJson: JSONObject): Int = try {
    val embed = videoJson.getJSONObject("microformat").getJSONObject("playerMicroformatRenderer").getJSONObject("embed")
    val width = embed.getInt("width")
    val height = if (width > 0) embed.getInt("height") else 0
    if (height > 0) Math.round(height.toFloat() / width * 100.0f) else 0
} catch (_: Exception) {
    0
}

/** The last (largest) thumbnail with a web address. */
private fun WebReadTask.largestThumbnail(videoJson: JSONObject): String? {
    val thumbnails = try {
        videoJson.getJSONObject("thumbnail").getJSONArray("thumbnails")
    } catch (_: Exception) {
        return null
    }
    for (i in thumbnails.length() - 1 downTo 0) {
        val url = try {
            thumbnails.getJSONObject(i).getString("url")
        } catch (_: Exception) {
            continue
        }
        if (URLUtil.isNetworkUrl(url)) return url
    }
    return null
}

private val BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^>]*>")

fun WebReadTask.parseParagraphs(videoId: String?, document: Document?) {
    var imgUrl: String?
    if (document == null) return
    val elementsSelect = document.select("p")
    if (elementsSelect.isEmpty()) return
    val size = elementsSelect.size
    var frameIndex = 0
    var element: Element? = null
    var first = true
    var imageList: ArrayList<String?>? = null
    for (paragraph in elementsSelect) {
        // plain text, line breaks kept as U+2028: the reader escapes it (any page can reach this path with a made-up og:url)
        val html = org.jsoup.parser.Parser.unescapeEntities(
            paragraph.html().replace("\n", "").replace(BREAK, "\u2028").replace(TAG, ""), false,
        )
        if (html.isNotBlank()) {
            val oneLineHtml = html
            if (first) {
                articleTitle = oneLineHtml
                first = false
            } else {
                if (imageList == null) {
                    imageList = ArrayList()
                }
                imageList.add(oneLineHtml)
            }
        }
    }
    this.imageList = imageList
    if (articleTitle.isNullOrEmpty()) {
        articleTitle = "YouTube"
    }
    val frames = document.select("iframe")
    if (frames.isEmpty()) {
        return
    }
    val frameCount = frames.size
    while (true) {
        if (frameIndex >= frameCount) {
            imgUrl = null
            break
        }
        val frame = frames[frameIndex] as Element?
        frameIndex++
        if (frame != null) {
            imgUrl = frame.attr("src")
            if (URLUtil.isNetworkUrl(imgUrl)) {
                element = frame
                break
            }
        }
    }
    if (element != null) {
        if (imgUrl.isNullOrEmpty() && !videoId.isNullOrEmpty()) {
            imgUrl = "https://www.youtube.com/embed/" + videoId
        }
        if (imgUrl.isNullOrEmpty()) {
            return
        }
        imageText = imgUrl
        val imgWidth = parseIntSafe(element.attr("width"))
        val imgHeight = if (imgWidth <= 0) 0 else parseIntSafe(element.attr("height"))
        if (imgWidth <= 0 || imgHeight <= 0) {
            return
        }
        imageIndex = Math.round((imgHeight / imgWidth) * 100.0f)
    }
}

fun WebReadTask.buildHtml(article: Article?, body: String?): String {
    val element: Element?
    val found: Boolean
    var imageName: String?
    val elementSelectFirst: Element?
    val posterNode: Element?
    val videoPoster: String?
    val firstImage: String?
    val articleTitle = this.articleTitle
    var subTitle = this.subTitle
    if (article != null) {
        element = article.articleContent
        cleanFigures(element)
    } else {
        element = null
    }
    val sb =
        StringBuilder("<!DOCTYPE html><html dir='auto'><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes'/>")
    if (!body.isNullOrEmpty()) {
        sb.append(body)
    }
    if (!subTitle.isNullOrEmpty()) {
        sb.append("<meta property='og:image' content='").append(subTitle).append("'>")
    }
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
    sb.append("<style>body{margin:0 auto;max-width:720px;box-sizing:border-box;padding:16px 16px 40px 16px;}figure,picture{margin:0;}figcaption{margin:0 auto 40px auto;}img{margin:0 auto 20px auto;display:block;max-width:100%;height:auto;}iframe{margin:0 auto 20px auto;display:block;max-width:100%;height:52vw;}svg{margin:0;width:16px;height:16px;}h1,h2{margin:0 auto 20px auto;line-height:1.4;word-wrap:break-word;font-size:24px;}p{margin:0 auto 32px auto;line-height:1.6;word-wrap:break-word;font-size:18px;}a{margin:0 auto 32px auto;line-height:1.6;word-wrap:break-word;font-size:18px;text-decoration:none;}")
    if (!AppState.darkWeb) {
        sb.append("a:link{color:#4080FF;}")
    }
    sb.append("</style></head><body>")
    var hasBody = true
    if (articleTitle.isNullOrEmpty()) {
        found = false
    } else {
        val heading: Element? = if (!articleTitle.isNullOrEmpty() && element != null) element.selectFirst("h1,h2") else null
        if (!articleTitle.isNullOrEmpty() && element != null && heading != null) {
            val headingText = heading.text()
            if (!(articleTitle.isNullOrEmpty() || headingText.isNullOrEmpty() || articleTitle.length < headingText.length) && articleTitle.startsWith(
                    headingText
                )) {
                heading.text("")
            }
        }
        sb.append("<title>").append(articleTitle).append("</title><h2>").append(articleTitle)
        sb.append("</h2>")
        found = true
    }
    if (element != null) {
        if (subTitle.isNullOrEmpty()) {
            imageName = null
        } else {
            imageName = FileNames.stripExtension(URLUtilCompat.guessFileName(subTitle, null, "image/*"))
            if (imageName.isNullOrEmpty()) {
                imageName = null
            } else {
                val dotParts: Array<String>? =
                    imageName.split(".").dropLastWhile { it.isEmpty() }.toTypedArray()
                if (dotParts != null && dotParts.size > 1) {
                    var longest = ""
                    for (part in dotParts) {
                        if (part.length > longest.length) {
                            longest = part
                        }
                    }
                    if (!longest.isNullOrEmpty()) {
                        imageName = longest
                    }
                }
                val underscoreParts: Array<String>? =
                    imageName.split("_").dropLastWhile { it.isEmpty() }.toTypedArray()
                if (underscoreParts != null && underscoreParts.size > 1) {
                    var longestPart = ""
                    for (longest in underscoreParts) {
                        if (longest.length > longestPart.length) {
                            longestPart = longest
                        }
                    }
                    if (!longestPart.isNullOrEmpty()) {
                        imageName = longestPart
                    }
                }
            }
        }
        if (imageName == null || imageName.length <= 5) {
            elementSelectFirst = element.selectFirst("img[src*='http'],amp-img[src*='http']")
            if (elementSelectFirst != null) {
                firstImage = imageSrc(elementSelectFirst)
                if (firstImage.isNullOrEmpty()) {
                    posterNode = element.selectFirst("[poster*='http']")
                    if (posterNode != null) {
                        videoPoster = posterUrl(posterNode)
                        if (!videoPoster.isNullOrEmpty()) {
                            if (subTitle.isNullOrEmpty()) {
                                subTitle = videoPoster
                            }
                            posterNode.removeAttr("poster")
                            posterNode.html("")
                        }
                    }
                } else {
                    if (subTitle.isNullOrEmpty()) {
                        subTitle = firstImage
                    }
                    elementSelectFirst.removeAttr("src")
                    elementSelectFirst.html("")
                }
            } else {
                posterNode = element.selectFirst("[poster*='http']")
                if (posterNode != null) {
                    videoPoster = posterUrl(posterNode)
                    if (!videoPoster.isNullOrEmpty()) {
                        if (subTitle.isNullOrEmpty()) {
                            subTitle = videoPoster
                        }
                        posterNode.removeAttr("poster")
                        posterNode.html("")
                    }
                }
            }
        } else {
            val imageNode =
                element.selectFirst("img[src*='$imageName'],amp-img[src*='$imageName']")
            if (imageNode != null) {
                imageNode.removeAttr("src")
                imageNode.html("")
            } else {
                val posterTarget = element.selectFirst("[poster*='" + imageName + "']")
                if (posterTarget != null) {
                    posterTarget.removeAttr("poster")
                    posterTarget.html("")
                } else {
                    elementSelectFirst =
                        element.selectFirst("img[src*='http'],amp-img[src*='http']")
                    if (elementSelectFirst != null) {
                        firstImage = imageSrc(elementSelectFirst)
                        if (firstImage.isNullOrEmpty()) {
                            if (subTitle.isNullOrEmpty()) {
                                subTitle = firstImage
                            }
                            elementSelectFirst.removeAttr("src")
                            elementSelectFirst.html("")
                        } else {
                            posterNode = element.selectFirst("[poster*='http']")
                            if (posterNode != null) {
                                videoPoster = posterUrl(posterNode)
                                if (!videoPoster.isNullOrEmpty()) {
                                    if (subTitle.isNullOrEmpty()) {
                                        subTitle = videoPoster
                                    }
                                    posterNode.removeAttr("poster")
                                    posterNode.html("")
                                }
                            }
                        }
                    } else {
                        posterNode = element.selectFirst("[poster*='http']")
                        if (posterNode != null) {
                            videoPoster = posterUrl(posterNode)
                            if (!videoPoster.isNullOrEmpty()) {
                                if (subTitle.isNullOrEmpty()) {
                                    subTitle = videoPoster
                                }
                                posterNode.removeAttr("poster")
                                posterNode.html("")
                            }
                        }
                    }
                }
            }
        }
    }
    if (!subTitle.isNullOrEmpty()) {
        val secureImage = subTitle.replace("http://", "https://")
        sb.append("<img src='")
        sb.append(secureImage)
        sb.append("' onerror=\"this.style.display='none';\"></img>")
    }
    if (article == null) {
        hasBody = found
    } else {
        val articleContent = article.articleContent
        val bodyHtml = if (articleContent != null) articleContent.html() else null
        if (bodyHtml.isNullOrEmpty()) {
            hasBody = found
        } else {
            val cleanBody =
                bodyHtml.replace("<p>Your browser doesn't support HTML5 video.</p>", "")
            if (cleanBody.isNullOrEmpty()) {
                hasBody = found
            } else {
                sb.append(cleanBody)
            }
        }
    }
    // no article text: nothing to show (the reader says so and stays closed)
    if (!hasBody) return ""
    sb.append("</body></html>")
    return sb.toString()
}

fun WebReadTask.buildItems(article: Article?): ArrayList<ReadItem?>? {
    this.readItems = ArrayList()
    if (article != null) {
        try {
            article.articleContent?.let { element ->
                cleanFigures(element)
                headPending = !this.articleTitle.isNullOrEmpty()
                headStarted = !subTitle.isNullOrEmpty()
                NodeTraversor.traverse(TextNodeVisitor(), element)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebReadTaskBuild.buildItems", e)
        }
    }
    if (!subTitle.isNullOrEmpty()) {
        val readItem = ReadItem()
        readItem.itemKind = 3
        readItem.subTitle = subTitle
        this.readItems?.add(0, readItem)
    }
    if (!this.articleTitle.isNullOrEmpty()) {
        val readItem = ReadItem()
        readItem.itemKind = 1
        readItem.articleTitle = this.articleTitle
        this.readItems?.add(0, readItem)
    }
    val items = this.readItems
    if (items.isNullOrEmpty()) {
        return null
    }
    val rawItems: ArrayList<ReadItem?> = ArrayList<ReadItem?>()
    val readItems = items
    val size = readItems.size
    var index = 0
    while (index < size) {
        val readItem = readItems[index]
        index++
        if (readItem != null && readItem.itemKind != 0) {
            val sb = readItem.textBuilder
            if (sb == null) {
                rawItems.add(readItem)
            } else {
                val itemText = sb.toString()
                readItem.textBuilder = null
                if (!itemText.isNullOrEmpty()) {
                    var trimmedText: String? = itemText.trim { it <= ' ' }
                    if (trimmedText.isNullOrEmpty() || (trimmedText.startsWith("Your browser does") && (trimmedText.startsWith(
                            "n't support",
                            17
                        ) || trimmedText.startsWith(" not support", 17)))
                    ) {
                        trimmedText = null
                    }
                    if (!trimmedText.isNullOrEmpty()) {
                        readItem.articleTitle = trimmedText
                        rawItems.add(readItem)
                    }
                }
            }
        }
    }
    if (rawItems.isEmpty()) {
        return null
    }
    val merged: ArrayList<ReadItem?> = ArrayList()
    val frameCount = rawItems.size
    var found = false
    for (frame in 0..<frameCount) {
        val entry = rawItems[frame]
        if (entry == null || entry.itemKind != 2) {
            merged.add(entry)
        } else {
            val frameIndex = frame - 1
            val readItem =
                if (frameIndex < 0 || frameIndex >= rawItems.size) null else rawItems[frameIndex]
            if (readItem == null || readItem.itemKind != 2 || !MainUtil.sameObject(
                    entry.articleTitle,
                    readItem.articleTitle
                )
            ) {
                val articleTitle = entry.articleTitle
                val length = if (articleTitle != null) articleTitle.length else 0
                if (articleTitle != null && length != 0 && length <= 40) {
                    val last = length - 1
                    if (articleTitle[last] != '.' && articleTitle[last] != '?' && articleTitle[last].code != 12290) {
                        entry.isTitle = true
                        found = true
                    }
                }
                merged.add(entry)
            }
        }
    }
    if (merged.isEmpty()) {
        return null
    }
    if (found) {
        val mergedCount = merged.size
        for (i in 0..<mergedCount) {
            val readItem = merged[i]
            if (readItem != null && readItem.itemKind == 2) {
                if ("\"" != readItem.articleTitle) {
                    break
                }
                merged.removeAt(i)
                break
            }
        }
        if (merged.isEmpty()) {
            return null
        }
        for (pos in merged.size - 1 downTo -1 + 1) {
            val readItem = merged[pos]
            if (readItem != null && readItem.itemKind == 2) {
                if ("\"" != readItem.articleTitle) {
                    break
                }
                merged.removeAt(pos)
                break
            }
        }
        if (merged.isEmpty()) {
            return null
        }
        val mergedSize = merged.size
        for (i in 0..<mergedSize) {
            val titleItem = merged[i]
            if (titleItem != null && titleItem.isTitle) {
                val nextIndex = i + 1
                val readItem =
                    if (nextIndex < 0 || nextIndex >= merged.size) null else merged[nextIndex]
                if (readItem == null || !readItem.isTitle) {
                    titleItem.isTitle = false
                }
            }
        }
    }
    return merged
}

fun WebReadTask.lastTextBuilder(create: Boolean): StringBuilder? {
    this.readItems?.let { readItems ->
        val size = readItems.size
        var readItem = if (size > 0) readItems[size - 1] else null
        if (create) {
            if (readItem == null || readItem.itemKind != 2) {
                readItem = ReadItem()
                readItem.itemKind = 2
                readItems.add(readItem)
            }
            val sb = readItem.textBuilder
            if (sb != null) {
                return sb
            }
            val textBuilder = StringBuilder()
            readItem.textBuilder = textBuilder
            return textBuilder
        }
        if (readItem != null && readItem.itemKind == 2) {
            return readItem.textBuilder
        }
    }
    return null
}

fun WebReadTask.headerItems(): ArrayList<ReadItem?> {
    val readItems: ArrayList<ReadItem?> = ArrayList()
    if (!this.articleTitle.isNullOrEmpty()) {
        val readItem = ReadItem()
        readItem.itemKind = 1
        readItem.articleTitle = this.articleTitle
        readItems.add(readItem)
    }
    if (!imageText.isNullOrEmpty()) {
        val readItem = ReadItem()
        readItem.itemKind = 4
        readItem.imageText = imageText
        readItems.add(readItem)
    } else if (!subTitle.isNullOrEmpty()) {
        val readItem = ReadItem()
        readItem.itemKind = 3
        readItem.subTitle = subTitle
        readItems.add(readItem)
    }
    val imageList = this.imageList
    if (!imageList.isNullOrEmpty()) {
        val imageListNow = imageList
        val size = imageListNow.size
        for (itemText in imageListNow) {
            if (!itemText.isNullOrEmpty()) {
                val lines =
                    itemText.split("\n").dropLastWhile { it.isEmpty() }.toTypedArray()
                if (lines.size < 2) {
                    val readItem = ReadItem()
                    readItem.itemKind = 2
                    readItem.articleTitle = itemText
                    readItems.add(readItem)
                } else {
                    var readItem: ReadItem? = null
                    for (articleTitle in lines) {
                        if (!articleTitle.isNullOrEmpty()) {
                            readItem = ReadItem()
                            readItem.itemKind = 2
                            readItem.articleTitle = articleTitle
                            readItem.isTitle = true
                            readItems.add(readItem)
                        }
                    }
                    readItem?.isTitle = false
                }
            }
        }
    }
    return readItems
}

fun WebReadTask.cleanFigures(element: Element?) {
    if (element != null) {
        val figures = element.select("figure")
        if (figures.isNotEmpty()) {
            val size = figures.size
            for (figure in figures) {
                figure.html(childText(figure, false))
            }
        }
        val pictures = element.select("picture")
        if (pictures.isNotEmpty()) {
            val size = pictures.size
            for (picture in pictures) {
                picture.html(childText(picture, false))
            }
        }
        if (!withVideo) return
        val elementsSelect = element.select("video")
        if (elementsSelect.isEmpty()) return
        val size = elementsSelect.size
        for (video in elementsSelect) {
            video.html(childText(video, true))
        }
    }
}
