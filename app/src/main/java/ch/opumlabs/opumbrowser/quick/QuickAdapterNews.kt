package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.main.MainUtil
import java.util.ArrayList
import android.os.Handler
import android.os.Looper
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.main.ImageUtil

// The news and RSS rows of the quick list: applying a new list, its head item, the pictures and refreshing the shown range.

/** Shows [articles] on a feeds tab (filtered to [rssFilter]); [loading] true while the feeds are being read. */
fun QuickAdapter.applyRss(all: List<QuickItem>, loading: Boolean) {
    val filter = rssFilter
    val articles = if (filter == null) all else all.filter { it.link == filter }
    val rows = ArrayList<QuickItem>()
    rows.add(QuickItem().also { it.itemKind = 5 })
    rssNotice = when {
        articles.isNotEmpty() -> 0
        loading -> R.string.rss_loading
        RssFeeds.feeds().isEmpty() -> R.string.rss_empty
        else -> R.string.rss_nothing
    }
    if (rssNotice != 0) rows.add(QuickItem().also { it.itemKind = 6 })
    rows.addAll(articles)
    rssRows = rows
    if (rssPage) notifyDataSetChanged()
}

fun QuickAdapter.checkNewsHead(list: MutableList<QuickItem?>?) {
    if (list == null || list.size != 3) {
        newsHeadOnly = false
        newsDragPos = -1
        return
    }
    val it: MutableIterator<Any?> = list.iterator()
    while (it.hasNext()) {
        val quickItem = it.next() as QuickItem?
        if (quickItem != null && quickItem.itemKind == 6) {
            newsHeadOnly = true
            return
        }
    }
    newsHeadOnly = false
    newsDragPos = -1
}

/** Shows a news item's image, looking up (and the first time fetching) the article's lead image.  */
fun QuickAdapter.loadNewsImage(item: QuickItem, view: MyRoundImage?, position: Int) {
    if (view == null || appContext == null) {
        return
    }
    if (item.imageUrl.isNullOrEmpty()) {
        val news = DataNews.instance(appContext)
        var cached: QuickItem? = null
        val newsItems = news.items
        if (item.newsIndex >= 0 && newsItems != null && item.newsIndex < newsItems.size) {
            cached = newsItems[item.newsIndex]
        }
        item.imageUrl = if (cached != null) cached.imageUrl else null
        if (item.imageUrl.isNullOrEmpty()) {
            applyThumb(view, null)
            if (item.path.isNullOrEmpty() || item.path?.startsWith("https://news.google.com/rss/articles/") == true || item.isChecked) {
                return
            }
            item.isChecked = true
            runInBackground { fetchDocumentTask(item.path, position) }
            return
        }
    }
    val bitmap = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, item.imageUrl))
    if (ImageUtil.isBitmapOk(bitmap)) {
        applyThumb(view, bitmap)
        return
    }
    applyThumb(view, null)
    val request = ViewItem()
    request.itemType = 7
    request.url = item.imageUrl
    request.position = position
    request.cacheType = 2
    request.iconUrl = item.path
    loadThumb(request, view)
}

fun QuickAdapter.applyNewsList(list: MutableList<QuickItem?>?, refresh: Boolean) {
    var refresh = refresh
    if (appContext == null) {
        return
    }
    newsItems = list
    checkNewsHead(list)
    if (!list.isNullOrEmpty() && mainHandler == null) {
        mainHandler = Handler(Looper.getMainLooper())
    }
    val rows = this.items
    if (!rows.isNullOrEmpty()) {
        val items = this.items
        (items?.get(items.size - 1))?.let { quickItem ->
            val newsOn: Boolean = QuickAdapter.newsEnabled()
            val itemKind = quickItem.itemKind
            if (newsOn) {
                if (itemKind == 8) {
                    val itemsNow = this.items
                    itemsNow?.removeAt(itemsNow.size - 1)
                    refresh = true
                }
            } else if (itemKind != 8) {
                val moreItem = QuickItem()
                moreItem.itemKind = 8
                this.items?.add(moreItem)
                refresh = true
            }
        }
    }
    if (refresh) {
        refreshNewsRange()
    }
    checkNewsChange(newsItems)
}

fun QuickAdapter.checkNewsChange(list: MutableList<QuickItem?>?) {
    val quickListener = itemListener ?: return
    if (quickListener.hasTransNews()) {
        newsPending = true
        return
    }
    newsPending = false
    if (!ZtwoSettings.newsTitle.value || newsHeadOnly) {
        return
    }
    if ((!ZtwoSettings.newsUse.value && ZtwoSettings.newsAllow.value) || list.isNullOrEmpty()) {
        return
    }
    if (MainUtil.sameObject(DataNews.instance(appContext).newsPick, ZtwoSettings.newsPick.value)) {
        val it: MutableIterator<Any?> = list.iterator()
        while (it.hasNext()) {
            val quickItem = it.next() as QuickItem?
            if (quickItem != null && quickItem.itemKind == 7) {
                if (quickItem.transState != 0) {
                    return
                }
            }
        }
        return
    }
    val iterator: MutableIterator<Any?> = list.iterator()
    while (iterator.hasNext()) {
        val quickItem = iterator.next() as QuickItem?
        if (quickItem != null) {
            quickItem.transTitle = null
            quickItem.sourceName = null
            quickItem.transState = 0
        }
    }
    itemListener?.translateNews(list)
}

fun QuickAdapter.refreshNewsRange() {
    try {
        val count = itemCount
        val list = newsItems
        var added = 0
        val size = if (list == null) 0 else list.size
        val overflow = count - size
        var index = overflow - 1
        if (index <= 0) {
            notifyItemRangeChanged(0, count)
            return
        }
        while (index >= 0) {
            val quickItem = itemAt(index)
            if (quickItem != null) {
                if (quickItem.itemKind == 7) {
                    break
                } else {
                    added++
                }
            }
            index--
        }
        notifyItemRangeChanged(overflow - added, size + added)
    } catch (_: Exception) {
        notifyDataSetChanged()
    }
}
