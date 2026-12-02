package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.AppLog
import java.util.ArrayList
import android.content.Context
import android.os.Handler
import android.text.Html
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.main.TextFormat.datePattern
import ch.opumlabs.opumbrowser.main.TextFormat.formatDate
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Collections
import java.util.Locale
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class QuickNewsCustom(rfcDates: Boolean) : QuickNews(rfcDates) {
    var feedItems: MutableList<QuickAdapter.QuickItem?>? = null

    private fun loadFeedTask(): Runnable {
        fun deliverFeed() {
            val list = feedItems
            feedItems = null
            val newsListListener = newsListener ?: return
            newsListListener.onList(list, false)
            newsListener = null
        }
        return Runnable {
            var items: ArrayList<QuickAdapter.QuickItem?>? = null
            var feed: Document?
            try {
                feed = feedUrl?.let { Jsoup.connect(it).parser(Parser.xmlParser()).get() }
            } catch (_: Exception) {
                feed = null
            } catch (_: LinkageError) {
                feed = null
            } catch (_: OutOfMemoryError) {
                feed = null
            }
            if (feed != null) {
                try {
                    val cached = DataNews.instance(appContext).items
                    for (element in feed.select("item")) {
                        if (appContext == null) {
                            items = null
                            break
                        }
                        val item = parseEntry(element, (cached)) ?: continue
                        if (items == null) {
                            items = ArrayList()
                        }
                        items.add(item)
                    }
                    if (!items.isNullOrEmpty()) {
                        try {
                            Collections.sort<QuickItem?>(items, SortNews())
                        } catch (e: Exception) {
                            AppLog.skipped("QuickNewsCustom.deliverFeed", e)
                        }
                    } else {
                        items = null
                    }
                } catch (e: Exception) {
                    AppLog.skipped("QuickNewsCustom.deliverFeed", e)
                }
            }
            val list: MutableList<QuickAdapter.QuickItem?> = QuickNews.withHeader(items)
            ch.opumlabs.opumbrowser.glide.ThumbLoader.stopAll()
            DataNews.instance(appContext).setItems(list)
            feedItems = list
            if (mainHandler != null) {
                mainHandler?.post { deliverFeed() }
            }
        }
    }

    override fun start(
        context: Context?,
        handler: Handler?,
        url: String?,
        newsListListener: NewsListListener?
    ) {
        super.start(context, handler, url, newsListListener)
        runInBackground(loadFeedTask())
    }

    fun parseEntry(element: Element?, list: MutableList<QuickAdapter.QuickItem?>?): QuickItem? {
        var epochMilli: Long
        val dateText: String?
        var dashIndex: Int = 0
        var newImageUrl: String? = null
        if (element != null) {
            var itemTitle: String? = plainText(element.getElementsByTag("title").html())
            if (!itemTitle.isNullOrEmpty()) {
                val itemLink: String? = plainText(element.getElementsByTag("link").html())
                if (URLUtil.isNetworkUrl(itemLink)) {
                    val elementsByTag = element.getElementsByTag("source")
                    var description: String? = plainText(elementsByTag.html())
                    if (description.isNullOrEmpty()) {
                        description = UrlUtil.siteNameOf(itemLink, false)
                    }
                    if (!description.isNullOrEmpty()) {
                        // "Title - Source" where the source is the description: keep only the title
                        val dashIndex = if (itemTitle.isNullOrEmpty() || !itemTitle.endsWith(description)) -1 else itemTitle.length - description.length - 3
                        val shortTitle = if (dashIndex <= 0 || !itemTitle.startsWith(" - ", dashIndex)) null else itemTitle.substring(0, dashIndex)
                        if (!shortTitle.isNullOrEmpty()) {
                            itemTitle = shortTitle
                        }
                    }
                    val imageUrl: String? = plainText(elementsByTag.attr("url"))
                    val favicon = if (URLUtil.isNetworkUrl(imageUrl)) UrlUtil.faviconUrlFor(imageUrl) else null
                    var pubDateText: String? = element.getElementsByTag("pubDate").html()
                    val length = if (pubDateText == null) 0 else pubDateText.length
                    if (pubDateText == null || length == 0) {
                        pubDateText = null
                    } else if (length > 4 && pubDateText.endsWith(" GMT")) {
                        pubDateText = pubDateText.substring(0, length - 4)
                    } else if (length > 6 && pubDateText.endsWith(" +0000")) {
                        pubDateText = pubDateText.substring(0, length - 6)
                    }
                    var time: Long = 0
                    if (!pubDateText.isNullOrEmpty()) {
                        try {
                            var simpleDateFormat = dateFormat
                            if (simpleDateFormat == null) {
                                simpleDateFormat = SimpleDateFormat(datePattern, Locale.US)
                                dateFormat = simpleDateFormat
                            }
                            epochMilli = (simpleDateFormat.parse(pubDateText) ?: throw java.text.ParseException(pubDateText, 0)).time
                        } catch (_: Exception) {
                            try {
                                var dateTimeFormatterOfPattern = dateFormatter
                                if (dateTimeFormatterOfPattern == null) {
                                    dateTimeFormatterOfPattern =
                                        DateTimeFormatter.ofPattern(datePattern, Locale.US)
                                    dateFormatter = dateTimeFormatterOfPattern
                                }
                                epochMilli =
                                    LocalDateTime.parse(pubDateText, dateTimeFormatterOfPattern)
                                        .atOffset(
                                            ZoneOffset.UTC
                                        ).toInstant().toEpochMilli()
                            } catch (_: Exception) {
                                epochMilli = 0
                            }
                        }
                        if (epochMilli == 0L) {
                            dateText = null
                        } else {
                            var prevDate = this.prevDate
                            if (prevDate == null) {
                                prevDate = datePattern("yyyy.MM.dd HH:mm:ss")
                                this.prevDate = prevDate
                            }
                            dateText = TextFormat.formatDate(epochMilli, prevDate, "yyyy.MM.dd HH:mm:ss")
                        }
                        if (!dateText.isNullOrEmpty()) {
                            pubDateText = dateText
                        }
                        time = epochMilli
                    }
                    if (!list.isNullOrEmpty() && !itemLink.isNullOrEmpty()) {
                        val it: MutableIterator<Any?> = list.iterator()
                        while (it.hasNext()) {
                            val quickItem = it.next() as QuickItem?
                            if (quickItem != null && itemLink == quickItem.path) {
                                newImageUrl = quickItem.imageUrl
                                break
                            }
                        }
                    }
                    val quickItem = QuickItem()
                    quickItem.itemKind = 7
                    quickItem.label = itemTitle
                    quickItem.summary = description
                    quickItem.path = itemLink
                    quickItem.imageUrl = newImageUrl
                    quickItem.thumbUrl = favicon
                    quickItem.sourceHtml = pubDateText
                    quickItem.time = time
                    return quickItem
                }
            }
        }
        return null
    }

    companion object {
        @JvmStatic
        fun plainText(html: String?): String? {
            var html = html
            if (!html.isNullOrEmpty()) {
                val spannedFromHtml = if (html.isNullOrEmpty()) null else Html.fromHtml(html, 0)
                if (spannedFromHtml != null) {
                    val plain = spannedFromHtml.toString()
                    if (!plain.isNullOrEmpty()) {
                        html = plain
                    }
                }
                val trimmed = html.trim { it <= ' ' }
                if (!trimmed.isNullOrEmpty()) {
                    return trimmed.replace("amp;", "")
                }
            }
            return null
        }
    }
}
