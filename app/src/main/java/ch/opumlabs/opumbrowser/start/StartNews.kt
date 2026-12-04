package ch.opumlabs.opumbrowser.start

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.quick.RssFeeds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The news page of the start page (2026-12-03, start page rewrite): its tabs (Top stories from Google News or the
 * custom news address, My feeds, each feed), the articles of the tab shown, and the loading notice. The top stories
 * come back from the browser's news loader through [onList], [onProgress], [onTranslated] and [onTranslatedDone];
 * the feeds are read here. Main thread.
 */
class StartNews(context: Context, private val actions: StartActions, private val scope: CoroutineScope) {
    private val app = context.applicationContext

    /** The tabs: (key, label). */
    var tabs by mutableStateOf<List<Pair<String, String>>>(emptyList())
        private set
    /** The key of the tab shown ([TAB_TOP], [TAB_ALL] or a feed's address). */
    var tab by mutableStateOf("")
        private set
    var articles by mutableStateOf<List<QuickItem>>(emptyList())
        private set
    /** The top stories are being fetched. */
    var loading by mutableStateOf(false)
        private set
    /** The news loader's progress (its bar under "News loading…"). */
    var progress by mutableIntStateOf(0)
        private set
    /** The notice instead of articles (a string), 0 = none. */
    var notice by mutableIntStateOf(0)
        private set
    /** Bumped when the articles' texts or pictures changed in place (a translation, a lead image). */
    var version by mutableIntStateOf(0)
        private set
    var open = false
        private set
    /** The index (in the loader's list) of the first article in view: the translation starts there. */
    var firstShown = 0

    private var rssJob: Job? = null
    /** A translation was wanted while another one ran. */
    private var transPending = false

    val onTop: Boolean get() = open && tab == TAB_TOP

    /** Opens the news page on the tab used last. */
    fun open() {
        if (open) return
        open = true
        RssFeeds.migrateCustomNews(app)
        show(ZtwoSettings.newsTab.value ?: "")
    }

    fun close() {
        if (!open) return
        open = false
        rssJob?.cancel()
        actions.rssButton(false)
    }

    /** Shows tab [wanted] (the first tab when it is gone) and remembers it. */
    fun show(wanted: String) {
        if (!open) return
        val list = tabsNow()
        tabs = list
        val key = list.firstOrNull { it.first == wanted }?.first ?: list.first().first
        if (ZtwoSettings.newsTab.value != key) ZtwoSettings.edit(app) { set(ZtwoSettings.newsTab, key) }
        tab = key
        if (key == TAB_TOP) {
            val data = DataNews.instance(app)
            val stale = !hasArticles(data.items) || System.currentTimeMillis() > data.loadedAt + STALE_MS
            applyTop(data.items)
            if (stale) loadTop()
            actions.rssButton(true)
        } else {
            actions.rssButton(false)
            applyRss(RssFeeds.items, RssFeeds.stale() && RssFeeds.feeds().isNotEmpty())
            if (RssFeeds.stale()) loadRss(false)
        }
    }

    /**
     * Back on the page (from its settings, a dialog): the tabs follow the settings and the feed list; a tab that is gone
     * gives way; stale news are read again.
     */
    fun resume() {
        if (!open) return
        val list = tabsNow()
        if (list.none { it.first == tab }) {
            show(TAB_ALL)
            return
        }
        tabs = list
        if (tab == TAB_TOP) {
            val data = DataNews.instance(app)
            if (!loading && System.currentTimeMillis() > data.loadedAt + STALE_MS) loadTop()
        } else if (RssFeeds.stale()) {
            loadRss(false)
        }
    }

    /**
     * A pull down or the reload button on the news page: the shown tab is read again now, whatever its age (it used to
     * wait for 30 minutes, so a pull mostly did nothing, owner 2026-12-04). What was read before stays until the new list is in.
     */
    fun reloadNow() {
        if (!open) return
        val list = tabsNow()
        if (list.none { it.first == tab }) {
            show(TAB_ALL)
            return
        }
        tabs = list
        if (tab == TAB_TOP) {
            if (!loading) loadTop()
        } else {
            loadRss(false)
        }
    }

    /** After the feeds dialog: My feeds (or the feed's own tab) again, read again. */
    fun feedsChanged() = show(if (tab == TAB_TOP) TAB_ALL else tab)

    /** The top stories' source changed (language, address, topic): they are read again. */
    fun sourceChanged() {
        if (open && tab == TAB_TOP) loadTop()
    }

    /** The loading was stopped (the browser's stop button): what was read before shows. */
    fun stopped() {
        if (!loading) return
        loading = false
        applyTop(DataNews.instance(app).items)
    }

    private fun loadTop() {
        loading = true
        progress = actions.newsProgress()
        if (articles.isEmpty()) notice = R.string.news_loading
        actions.loadNews()
    }

    /** The loader is done: [list] its result ([isOk]) or what is left to show. */
    fun onList(list: MutableList<QuickItem?>?, isOk: Boolean) {
        loading = false
        applyTop(if (isOk) DataNews.instance(app).items else list)
    }

    fun onProgress(value: Int) {
        progress = value
    }

    /** The loader's list with translated titles. */
    fun onTranslated(list: MutableList<QuickItem?>?) = applyTop(list)

    /** A translation run ended; one that was waiting starts now. */
    fun onTranslatedDone(isOk: Boolean) {
        version++
        if (isOk || !transPending) return
        transPending = false
        checkTranslation(DataNews.instance(app).items)
    }

    private fun applyTop(list: MutableList<QuickItem?>?) {
        if (tab != TAB_TOP) return
        articles = list.orEmpty().filterNotNull().filter { it.itemKind == 7 }
        notice = when {
            articles.isNotEmpty() -> 0
            loading -> R.string.news_loading
            else -> R.string.no_news
        }
        version++
        checkTranslation(list)
    }

    /** Titles are translated when the user wants them translated and the language changed since (as the old page did). */
    private fun checkTranslation(list: MutableList<QuickItem?>?) {
        if (actions.translating()) {
            transPending = true
            return
        }
        transPending = false
        if (!ZtwoSettings.newsTitle.value || list.isNullOrEmpty() || !hasArticles(list)) return
        if (!ZtwoSettings.newsUse.value && ZtwoSettings.newsAllow.value) return
        if (MainUtil.sameObject(DataNews.instance(app).newsPick, ZtwoSettings.newsPick.value)) return
        for (item in list) {
            if (item == null) continue
            item.transTitle = null
            item.sourceName = null
            item.transState = 0
        }
        actions.translateNews(list)
    }

    private fun applyRss(all: List<QuickItem>, reading: Boolean) {
        val key = tab
        if (key == TAB_TOP) return
        articles = if (key == TAB_ALL) all else all.filter { it.link == key }
        notice = when {
            articles.isNotEmpty() -> 0
            reading -> R.string.rss_loading
            RssFeeds.feeds().isEmpty() -> R.string.rss_empty
            else -> R.string.rss_nothing
        }
        version++
    }

    /** Reads the feeds in the background; [force] after a change. */
    private fun loadRss(force: Boolean) {
        if (rssJob?.isActive == true) {
            if (!force) return
            rssJob?.cancel()
        }
        if (RssFeeds.feeds().isEmpty()) {
            applyRss(emptyList(), false)
            return
        }
        applyRss(if (force) emptyList() else RssFeeds.items, true)
        rssJob = scope.launch {
            withContext(Dispatchers.IO) { RssFeeds.load(app) }
            if (!open || tab == TAB_TOP) return@launch
            tabs = tabsNow()
            applyRss(RssFeeds.items, false)
        }
    }

    /** A picture or a translated title of an article came in. */
    fun changed() {
        version++
    }

    private fun tabsNow(): List<Pair<String, String>> {
        val list = ArrayList<Pair<String, String>>()
        if (ZtwoSettings.newsUse.value) list.add(TAB_TOP to app.getString(R.string.news_top))
        list.add(TAB_ALL to app.getString(R.string.news_my_feeds))
        for (feed in RssFeeds.feeds()) list.add(feed to RssFeeds.titleOf(feed))
        return list
    }

    companion object {
        const val TAB_TOP = StartPageModel.TAB_TOP
        const val TAB_ALL = StartPageModel.TAB_ALL
        /** Top stories older than this are fetched again when the tab shows. */
        const val STALE_MS = 1_800_000L

        fun hasArticles(list: List<QuickItem?>?): Boolean = list?.any { it != null && it.itemKind == 7 } == true
    }
}
