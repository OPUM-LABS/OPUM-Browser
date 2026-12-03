package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.quick.QuickView.Companion.TAB_TOP
import ch.opumlabs.opumbrowser.quick.QuickView.Companion.TAB_ALL
import ch.opumlabs.opumbrowser.quick.QuickView.Companion.topics
import ch.opumlabs.opumbrowser.quick.QuickView.Companion.hasNews
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.R
import java.util.ArrayList
import android.database.Cursor
import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconFromCursor
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.insertItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.main.ImageUtil

// News page of [QuickView]: news tabs, RSS loading and scrolling to news items.

internal fun QuickView.scrollToNewsItemTask(): Runnable {
    fun scrollToNewsStep(items3: ArrayList<QuickAdapter.QuickItem?>?): Runnable {
        fun scrollToNewsNow() {
            val topicList: Array<String?>? = topics
            scrollToNews()
        }
        return Runnable {
            if (itemAdapter != null) {
                scheduleScroll()
                itemAdapter?.applyList(items3, true)
                newsChanged = true
                setButtonView(true)
                quickListener?.loadSearchItems()
                editPending = false
                if (quickDown) {
                    gridView?.postDelayed(Runnable { scrollToNewsNow() }, 200L)
                }
            }
        }
    }
    return Runnable {
        val context = ctx
        var list: ArrayList<QuickAdapter.QuickItem?>? = null
        if (context != null) {
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase, "DbBookQuick_table", null, "_secret=?",
                    arrayOf<String?>("0"), "_order ASC"
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colType = cursor.getColumnIndex("_rsv5")
                    val colExtra = cursor.getColumnIndex("_rsv1")
                    val colPath = cursor.getColumnIndex("_path")
                    val colTitle = cursor.getColumnIndex("_title")
                    val colIcon = cursor.getColumnIndex("_icon")
                    val colColor = cursor.getColumnIndex("_rsv4")
                    val colOrder = cursor.getColumnIndex("_order")
                    do {
                        val type = cursor.getInt(colType)
                        val extra = cursor.getString(colExtra)
                        val path = cursor.getString(colPath)
                        val title = cursor.getString(colTitle)
                        val color = cursor.getInt(colColor)
                        val order = cursor.getInt(colOrder)
                        var icon: Bitmap? = null
                        if (color == 0 || color == MainConst.ICON_LIGHT) {
                            icon = iconFromCursor(cursor, colIcon, path, false)
                            if (ImageUtil.isBitmapOk(icon)) {
                                MainListLoader.cacheListIcon(path, icon, true)
                            }
                        }
                        insertItem(context, type, extra, path, title, icon, color, order)
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("QuickView.scrollToNewsNow", e)
            }
            cursor?.close()
            list = loadItems(context, true, !ZtwoSettings.newsUse.value, false)
        }
        secretShown = false
        if (uiHandler != null) {
            uiHandler?.post(scrollToNewsStep(list))
        }
    }
}

fun QuickView.scrollToNews() {
    val quickAdapter: QuickAdapter? = itemAdapter
    val headerOffset = if (!quickDown || gridManager == null || quickAdapter == null) 0 else (quickAdapter.headerSize() - 1)
    if (!quickDown || gridManager == null || quickAdapter == null || headerOffset <= 0) {
        return
    }
    gridManager?.scrollToPositionWithOffset(0, -headerOffset)
}

/**
 * Back on the News page (e.g. from its settings): the tabs follow the settings and the feed list; a tab that is gone
 * (Top stories switched off, a removed feed) gives way to the first one; a changed feed list is read again.
 * The scroll position stays.
 */
internal fun QuickView.onNewsResume() {
    val adapter = itemAdapter ?: return
    if (!adapter.newsPage) return
    val key = if (!adapter.rssPage) TAB_TOP else (adapter.rssFilter ?: TAB_ALL)
    if (newsTabs().none { it.first == key }) {
        showNewsTab(TAB_ALL)
        return
    }
    refreshNewsTabs()
    if (adapter.rssPage && RssFeeds.stale()) loadRss(false)
}

fun QuickView.applyNewsChange(landscape: Boolean) {
    if (itemAdapter != null) {
        var newsPickOn = false
        if (ZtwoSettings.newsAllow.value && ZtwoSettings.newsUse.value && onStartPage) {
            ZtwoSettings.edit(ctx) { set(ZtwoSettings.newsAllow, false) }
        }
        updateQuickUse()
        val newsUseState = ZtwoSettings.newsUse.value
        this.newsUseState = newsUseState
        newsUrlState = ZtwoSettings.newsUrl.value
        newsLangState = ZtwoSettings.newsLang.value
        if (newsUseState && ZtwoSettings.newsTitle.value) {
            newsPickOn = true
        }
        this.newsPickOn = newsPickOn
        newsPickState = if (newsPickOn) ZtwoSettings.newsPick.value else ""
        if (newsUseState && onStartPage) {
            if (newsUseShown) {
                return
            }
            loadNews(landscape)
        } else {
            newsTime = 0L
            scheduleScroll()
            itemAdapter?.applyNewsList(null, true)
            newsChanged = true
        }
    }
}

fun QuickView.setNewsPrepared(list: MutableList<QuickItem?>?) {
    itemAdapter?.applyNewsList(list, true)
}

fun QuickView.loadNews(enabled: Boolean) {
    val quickAdapter = itemAdapter ?: return
    // news are fetched only while the news page is open (no request for every start page / new tab)
    if (onStartPage && (!quickAdapter.newsPage || quickAdapter.rssPage)) {
        val list = DataNews.instance(ctx).items
        if (!enabled && hasNews(list)) {
            newsTime = DataNews.instance(ctx).loadedAt
            itemAdapter?.applyNewsList((list), true)
        }
        return
    }
    if (!enabled) {
        val context = ctx
        val list = DataNews.instance(context).items
        if (hasNews(list)) {
            newsTime = DataNews.instance(context).loadedAt
            scheduleScroll()
            itemAdapter?.applyNewsList((list), true)
            newsChanged = true
            return
        }
    }
    quickListener?.loadNews()
    post(updateHeaderFooterTask())
}

/** The News page's tabs: (key, label) — Top stories (Google News, when on), My feeds, then each feed. */
fun QuickView.newsTabs(): List<Pair<String, String>> {
    val ctx = this.ctx ?: return emptyList()
    val list = ArrayList<Pair<String, String>>()
    if (ZtwoSettings.newsUse.value) list.add(TAB_TOP to ctx.getString(ch.opumlabs.opumbrowser.R.string.news_top))
    list.add(TAB_ALL to ctx.getString(ch.opumlabs.opumbrowser.R.string.news_my_feeds))
    for (feed in RssFeeds.feeds()) list.add(feed to RssFeeds.titleOf(feed))
    return list
}

/** Passes the tabs and the selected one to the masthead. */
private fun QuickView.refreshNewsTabs() {
    val adapter = itemAdapter ?: return
    val tabs = newsTabs()
    val key = when {
        !adapter.rssPage -> TAB_TOP
        adapter.rssFilter == null -> TAB_ALL
        else -> adapter.rssFilter
    }
    adapter.tabLabels = tabs.map { it.second }
    adapter.tabIndex = tabs.indexOfFirst { it.first == key }.coerceAtLeast(0)
    if (adapter.newsPage) adapter.notifyItemChanged(0)
}

/**
 * Opens the News page (2026-11-20: news and RSS are one page) on the tab used last: Top stories (Google News),
 * My feeds (all feeds mixed) or one feed. Each tab is fetched only while it is shown.
 */
fun QuickView.openNewsPage() {
    val adapter = itemAdapter ?: return
    if (adapter.newsPage || adapter.editMode) return
    RssFeeds.migrateCustomNews(ctx)
    adapter.newsPage = true
    applyNewsBackdrop()
    showNewsTab(ZtwoSettings.newsTab.value ?: "")
}

/** Shows tab [key] (falls back to the first tab when it is gone) and remembers it. */
fun QuickView.showNewsTab(wantedKey: String) {
    val adapter = itemAdapter ?: return
    if (!adapter.newsPage) return
    val tabs = newsTabs()
    val key = tabs.firstOrNull { it.first == wantedKey }?.first ?: tabs.first().first
    if (ZtwoSettings.newsTab.value != key) ZtwoSettings.edit(ctx) { set(ZtwoSettings.newsTab, key) }
    val activity = webActivity()
    if (key == TAB_TOP) {
        adapter.rssPage = false
        adapter.rssFilter = null
        refreshNewsTabs()
        adapter.notifyDataSetChanged()
        gridView?.scrollWhenLaidOut(0)
        val data = DataNews.instance(ctx)
        val stale = !hasNews(data.items) || System.currentTimeMillis() > data.loadedAt + 1800000
        loadNews(stale)
        quickListener?.addRssButton()
        activity?.pageButtons?.updateRssButton(true)
    } else {
        adapter.rssPage = true
        adapter.rssFilter = if (key == TAB_ALL) null else key
        refreshNewsTabs()
        adapter.applyRss(RssFeeds.items, RssFeeds.stale() && RssFeeds.feeds().isNotEmpty())
        adapter.notifyDataSetChanged()
        gridView?.scrollWhenLaidOut(0)
        activity?.pageButtons?.updateRssButton(false)
        if (RssFeeds.stale()) loadRss(false)
    }
}

/** Reads the feeds in the background and shows the result if the RSS page is still open; [force] after a change. */
fun QuickView.loadRss(force: Boolean) {
    val adapter = itemAdapter ?: return
    if (!adapter.rssPage) return
    if (rssJob?.isActive == true) {
        if (!force) return
        rssJob?.cancel()
    }
    val context = ctx?.applicationContext
    if (RssFeeds.feeds().isEmpty()) {
        adapter.applyRss(emptyList(), false)
        return
    }
    adapter.applyRss(if (force) emptyList() else RssFeeds.items, true)
    rssJob = rssScope.launch {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { RssFeeds.load(context) }
        val a = itemAdapter ?: return@launch
        if (a.rssPage) {
            refreshNewsTabs()
            a.applyRss(RssFeeds.items, false)
        }
    }
}

/** Back to the start page (shortcuts at the bottom again). */
fun QuickView.closeNewsPage() {
    val adapter = itemAdapter ?: return
    if (!adapter.newsPage) return
    adapter.newsPage = false
    adapter.rssPage = false
    applyNewsBackdrop()
    adapter.notifyDataSetChanged()
    webActivity()?.pageButtons?.updateRssButton(false)
    // back to the shortcuts at the bottom (more than one row: the first rows scrolled up as when the page opens)
    val extra = if (quickDown) adapter.headerSize() - 1 else 0
    gridView?.scrollWhenLaidOut(0, if (extra > 0) extra else 0)
}
