package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainConst
import androidx.compose.runtime.getValue
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SuggestOrder
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.browser.prepareForLegacyRecycler
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.StreamUtil.openHttpConnection
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.isEnabled
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.copyText
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.script.CriterionMatcher.matches
import ch.opumlabs.opumbrowser.main.MainUtil.isKoreanLocale
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.deleteById
import ch.opumlabs.opumbrowser.main.InitialSearch.initialMatch
import ch.opumlabs.opumbrowser.main.FileNames.readTextFile
import ch.opumlabs.opumbrowser.main.TextFormat.compareStringsIgnoreCase
import ch.opumlabs.opumbrowser.main.MainUtil.appLocaleTag
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainApp
import android.view.ViewGroup
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.os.Looper
import ch.opumlabs.opumbrowser.view.MyRecyclerView
import androidx.recyclerview.widget.RecyclerView
import android.view.View.OnLongClickListener
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import android.view.ViewOutlineProvider
import ch.opumlabs.opumbrowser.web.WebSearchAdapter
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.WebSearchListener
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.os.Handler
import android.view.View
import ch.opumlabs.opumbrowser.web.BrowserQuickSearchListener
import android.widget.Filter.FilterResults
import android.widget.Filter
import ch.opumlabs.opumbrowser.R
import java.lang.Exception
import java.net.HttpURLConnection
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import java.util.Locale
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class WebSearchAdapter(
    var webViewActivity: WebViewActivity?,
    var historyItems: ArrayList<SearchItem?>?,
    var bookItems: ArrayList<SearchItem?>?,
    var suggestItems: ArrayList<SearchItem?>?,
    var isDark: Boolean,
    var isReversed: Boolean,
    var webSearchListener: WebSearchListener?
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var recentEnabled: Boolean
    var query: String? = null
    var items: ArrayList<SearchItem?>? = null
    var listLoader: MainListLoader?
    var connection: HttpURLConnection? = null
    var filtering: Boolean = false
    var mainHandler: Handler?
    var listView: MyRecyclerView? = null
    var lastCount: Int = 0
    var pendingItems: ArrayList<SearchItem?>? = null
    var shownSize: Int = 0
    val searchFilter: Filter = TitleFilter()
    val hasHeader: Boolean = true
    val koreanLocale: Boolean = isKoreanLocale()

    private fun iconLoadListener(): ListLoadListener {
        return object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (childItem != null) {
                    val searchHolder = view?.tag as? SearchHolder
                    if (searchHolder is ComposeSearchHolder && searchHolder.bindingAdapterPosition == childItem.position) {
                        searchHolder.icon = bitmap
                    }
                }
            }
        }
    }

    private fun disconnectTask(connection: HttpURLConnection): Runnable {
        return Runnable {
            connection.disconnect()
        }
    }

    internal inner class DeleteClick : View.OnClickListener {

        fun deleteItemTask(outer: DeleteClick?, position: Int): Runnable {
            fun refreshListStep(): Runnable {
                return Runnable {
                    val deleteClick = outer
                    notifyDataSetChanged()
                    filtering = false
                }
            }
            return Runnable {
                val searchItem = itemAt(position)
                if (searchItem == null) {
                    filtering = false
                    return@Runnable
                }
                val webViewActivity = this@WebSearchAdapter.webViewActivity
                val items = this@WebSearchAdapter.items
                if (!items.isNullOrEmpty()) {
                    try {
                        this@WebSearchAdapter.items?.remove(searchItem)
                        val dataBookRecent = DataBookRecent.instance(webViewActivity)
                        dataBookRecent.items?.remove(searchItem)
                        dataBookRecent.changed = true
                        DbBookRecent.deleteById(webViewActivity, searchItem.id)
                        (this@WebSearchAdapter.webSearchListener)?.let { webSearchListener ->
                            (webSearchListener as BrowserQuickSearchListener).loadRecent()
                        }
                        val handler = mainHandler
                        if (handler == null) {
                            return@Runnable
                        }
                        handler.post(refreshListStep())
                        return@Runnable
                    } catch (e: Exception) {
                        AppLog.skipped("WebSearchAdapter.refreshListStep", e)
                    }
                }
                filtering = false
            }
        }

        override fun onClick(view: View?) {
            if (filtering) {
                return
            }
            filtering = true
            runInBackground(deleteItemTask(this, positionOf(view)))
        }
    }

    internal inner class FillClick : View.OnClickListener {
        override fun onClick(view: View?) {
            if (this@WebSearchAdapter.webSearchListener == null) return
            val searchItem = itemAt(positionOf(view)) ?: return
            if (!searchItem.path.isNullOrEmpty()) {
                val webSearchListener = this@WebSearchAdapter.webSearchListener
                val path = searchItem.path ?: return
                (webSearchListener as BrowserQuickSearchListener).setQuery(path.length, path)
            } else {
                if (searchItem.title.isNullOrEmpty()) {
                    return
                }
                val fillText = "${searchItem.title} "
                (this@WebSearchAdapter.webSearchListener as BrowserQuickSearchListener).setQuery(fillText.length, fillText)
            }
        }
    }

    private fun itemClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (webSearchListener == null) return@OnClickListener
            val searchItem = itemAt(positionOf(view)) ?: return@OnClickListener
            (webSearchListener as BrowserQuickSearchListener).onItemClick(searchItem)
        }
    }

    internal inner class ItemLongClick : OnLongClickListener {

        fun copyItemTask(position: Int) {
            val itemPath: String?
            val copyLabel: String?
            itemAt(position)?.let { searchItem ->
                if (searchItem.path.isNullOrEmpty()) {
                    itemPath = searchItem.title
                    copyLabel = "Copied text"
                } else {
                    itemPath = searchItem.path
                    copyLabel = "Copied URL"
                }
                copyText(webViewActivity, R.string.copied_clipboard, copyLabel, itemPath)
                val webSearchListener = this@WebSearchAdapter.webSearchListener
                if (webSearchListener != null) {
                    (webSearchListener as BrowserQuickSearchListener).setClipText(itemPath)
                }
            }
        }

        override fun onLongClick(view: View?): Boolean {
            runInBackground { copyItemTask(positionOf(view)) }
            return true
        }
    }

    internal inner class ItemOutline(val roundTop: Boolean,
                                     val roundBottom: Boolean
    ) : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            val dp16Px = MainApp.dp16
            val roundTop = this.roundTop
            val roundBottom = this.roundBottom
            if (!roundTop) {
                if (roundBottom) {
                    outline.setRoundRect(0, -dp16Px, view.width, view.height, dp16Px.toFloat())
                }
            } else if (roundBottom) {
                outline.setRoundRect(0, 0, view.width, view.height, dp16Px.toFloat())
            } else {
                outline.setRoundRect(0, 0, view.width, view.height + dp16Px, dp16Px.toFloat())
            }
        }
    }

    internal inner class TitleFilter : Filter() {
        override fun convertResultToString(resultValue: Any?): CharSequence? {
            if (resultValue != null && (resultValue is SearchItem)) {
                return resultValue.title
            }
            return null
        }

        override fun performFiltering(charSequence: CharSequence?): FilterResults? {
            val webSearchAdapter = this@WebSearchAdapter
            val koreanLocaleNow = webSearchAdapter.koreanLocale
            val isReversedNow = webSearchAdapter.isReversed
            if (webSearchAdapter.webSearchListener != null && !charSequence.isNullOrEmpty()) {
                val query = charSequence.toString().trim { it <= ' ' }
                if (!query.isNullOrEmpty()) {
                    val lowerCase = query.lowercase()
                    val values: ArrayList<SearchItem?> = ArrayList<SearchItem?>()
                    // each source is collected on its own, then joined in the chosen order (SuggestOrder, nearest the bar first)
                    val groups = HashMap<Int, ArrayList<SearchItem?>>()
                    fun group(source: Int): ArrayList<SearchItem?> = groups.getOrPut(source) { ArrayList() }
                    val recentItems =
                        if (!webSearchAdapter.recentEnabled) null else DataBookRecent.instance(webSearchAdapter.webViewActivity).items
                    if (!recentItems.isNullOrEmpty()) {
                        val size = recentItems.size
                        var recentMatches: ArrayList<SearchItem?>? = null
                        var index = 0
                        while (index < size) {
                            val searchItem = recentItems[index] as SearchItem
                            index++
                            val title = searchItem.title
                            if (!title.isNullOrEmpty()) {
                                val locale = Locale.US
                                val lowerTitle = title.lowercase(locale)
                                if (koreanLocaleNow) {
                                    val initialHit = initialMatch(searchItem.title, lowerTitle, lowerCase)
                                    if (!initialHit.isNullOrEmpty()) {
                                        searchItem.query = initialHit.lowercase(locale)
                                        if (recentMatches == null) {
                                            recentMatches = ArrayList<SearchItem?>()
                                        }
                                        if (isReversedNow) {
                                            recentMatches.add(0, searchItem)
                                        } else {
                                            recentMatches.add(searchItem)
                                        }
                                    }
                                }
                                if (lowerTitle.indexOf(lowerCase) != -1) {
                                    searchItem.query = lowerCase
                                    if (recentMatches == null) {
                                        recentMatches = ArrayList<SearchItem?>()
                                    }
                                    if (isReversedNow) {
                                        recentMatches.add(0, searchItem)
                                    } else {
                                        recentMatches.add(searchItem)
                                    }
                                }
                            }
                        }
                        if (!recentMatches.isNullOrEmpty()) {
                            group(2).addAll(recentMatches)
                        }
                    }
                    // suggestions of the chosen search engine (SuggestEngines; custom engines have none)
                    (if (BrowserSettings.sugEngine.value != 0) SuggestEngines.url(ZtwoSettings.searchType.value, query, MainUtil.appLocaleTag()) else null)?.let { serviceUrl ->
                        webSearchAdapter.closeConnection(true)
                        // 3 s each: 1 s was too short on mobile data, and the filter drops answers to old input anyway
                        val connection = openHttpConnection(3000, 3000, webSearchAdapter.webViewActivity, serviceUrl, null, false)
                        webSearchAdapter.connection = connection
                        var response: String? = null
                        if (connection != null) {
                            response = try { FileNames.readTextFile(null, connection.inputStream, false) } catch (_: Exception) { null }
                            webSearchAdapter.closeConnection(true)
                        }
                        val engineItems = ArrayList<SearchItem?>()
                        for (suggestion in SuggestEngines.parse(response, query)) {
                            val searchItem = SearchItem()
                            searchItem.title = suggestion.title
                            searchItem.path = suggestion.url
                            if (koreanLocaleNow) {
                                val initialHit = initialMatch(suggestion.title, suggestion.title.lowercase(Locale.US), lowerCase)
                                if (!initialHit.isNullOrEmpty()) searchItem.query = initialHit.lowercase(Locale.US)
                            }
                            engineItems.add(searchItem)
                        }
                        if (isReversedNow) Collections.reverse(engineItems)
                        group(SuggestOrder.ENGINE).addAll(engineItems)
                    }
                    val historyItems = webSearchAdapter.historyItems
                    if (!historyItems.isNullOrEmpty()) {
                        webSearchAdapter.buildItems(
                            R.string.history,
                            lowerCase,
                            webSearchAdapter.historyItems,
                            group(4)
                        )
                    }
                    val bookItems = webSearchAdapter.bookItems
                    if (!bookItems.isNullOrEmpty()) {
                        webSearchAdapter.buildItems(
                            R.string.bookmark,
                            lowerCase,
                            webSearchAdapter.bookItems,
                            group(8)
                        )
                    }
                    val suggestItems = webSearchAdapter.suggestItems
                    if (!suggestItems.isNullOrEmpty()) {
                        webSearchAdapter.buildItems(
                            R.string.quick_access,
                            lowerCase,
                            webSearchAdapter.suggestItems,
                            group(16)
                        )
                    }
                    // with the bar at the bottom the list is upside down: the first source goes to the bottom
                    for (source in SuggestOrder.current()) {
                        val items = groups[source] ?: continue
                        if (isReversedNow) values.addAll(0, items) else values.addAll(items)
                    }
                    val webSearchListener = webSearchAdapter.webSearchListener
                    if (webSearchListener != null && (webSearchListener as BrowserQuickSearchListener).showClip()) {
                        val searchItem = SearchItem()
                        searchItem.itemKind = 2
                        searchItem.title = lowerCase
                        if (isReversedNow) {
                            values.add(searchItem)
                        } else {
                            values.add(0, searchItem)
                        }
                    }
                    if (values.isEmpty()) {
                        return null
                    }
                    val searchItem = SearchItem()
                    searchItem.itemKind = 3
                    if (isReversedNow) {
                        values.add(0, searchItem)
                    } else {
                        values.add(searchItem)
                    }
                    val results = FilterResults()
                    results.values = values
                    results.count = values.size
                    return results
                }
            }
            return null
        }

        override fun publishResults(
            charSequence: CharSequence?,
            filterResults: FilterResults?
        ) {
            val webSearchAdapter = this@WebSearchAdapter
            webSearchAdapter.query = null
            if (webSearchAdapter.webSearchListener != null) {
                if (filterResults == null || filterResults.count - (if (webSearchAdapter.hasHeader) 1 else 0) <= 0) {
                    webSearchAdapter.pendingItems = null
                    if (webSearchAdapter.filtering) {
                        return
                    }
                    webSearchAdapter.filtering = true
                    val handler = webSearchAdapter.mainHandler ?: return
                    handler.post { webSearchAdapter.applyPendingItems() }
                    return
                }
                if (!charSequence.isNullOrEmpty()) {
                    val query = charSequence.toString().trim { it <= ' ' }
                    if (!query.isNullOrEmpty()) {
                        webSearchAdapter.query = query.lowercase()
                    }
                }
                // the filter hands its results over as `Any`: a list of search items (each checked)
                val list = filterResults.values as List<*>
                val pendingItems: ArrayList<SearchItem?> = ArrayList()
                for (entry in list) {
                    pendingItems.add(entry as SearchItem?)
                }
                webSearchAdapter.pendingItems = pendingItems
                if (webSearchAdapter.filtering) {
                    return
                }
                webSearchAdapter.filtering = true
                webSearchAdapter.mainHandler?.post { webSearchAdapter.applyPendingItems() }
            }
        }
    }

    private fun applyPendingItems() {
        if (webSearchListener == null) {
            return
        }
        val pendingItems = this.pendingItems
        val size = if (pendingItems != null) pendingItems.size else 0
        val count = if (isReversed) size - 1 else -1
        if (shownSize != size) {
            shownSize = size
            listView?.stopScroll()
        }
        items = pendingItems
        notifyDataSetChanged()
        (webSearchListener as BrowserQuickSearchListener).onItemsShown(count, size != 0)
        filtering = false
    }

    /** Spacer rows (and the base of [ComposeSearchHolder]); used by [positionOf] to find a row's position. */
    open class SearchHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        /** Row position for lists that are not RecyclerViews (the news-search drop-down) and for the icon loader. */
        var itemPos: Int = 0
    }

    /** A row of the list drawn by Compose ([ch.opumlabs.opumbrowser.ui.browser.SuggestionRow]); the adapter feeds it in [bindCompose]. */
    class ComposeSearchHolder(view: View) : SearchHolder(view) {
        var data: ch.opumlabs.opumbrowser.ui.browser.SuggestionRowData? by androidx.compose.runtime.mutableStateOf(null)
        var icon: Bitmap? by androidx.compose.runtime.mutableStateOf(null)
        var rowPosition: Int = 0
    }

    class SearchItem {
        var type: Int = 0
        var itemKind: Int = 0
        var order: Int = 0
        var id: Long = 0
        var path: String? = null
        var title: String? = null
        var letterColor: Int = 0
        var sortKey: String? = null
        var query: String? = null
        var urlStart: Int = 0
    }

    private class SortSearch(var descending: Boolean) : Comparator<SearchItem?> {
        var sign: Int

        init {
            this.sign = if (descending) -1 else 1
        }

        override fun compare(first: SearchItem?, second: SearchItem?): Int {
            var order: Int = 0
            val searchItem = first
            val other = second
            val sign = this.sign
            if (searchItem == null) {
                if (other == null) {
                    return 0
                }
            } else {
                val index = if (other == null) 0 else searchItem.order
                if (other == null || index < (other.order.also { order = it })) {
                    return -sign
                }
                if (index <= order) {
                    return compareStringsIgnoreCase(searchItem.sortKey, other.sortKey, descending)
                }
            }
            return sign
        }
    }

    interface WebSearchListener {
        fun onItemsShown(count: Int, isEmpty: Boolean)

        fun headerCount(): Int

        fun loadRecent()

        fun showClip(): Boolean

        fun setClipText(clipText: String?)

        fun setQuery(cursor: Int, query: String?)

        fun onItemClick(searchItem: SearchItem?)
    }

    init {
        recentEnabled = DbBookRecent.isEnabled() && (BrowserSettings.sugType.value and 2) == 2
        mainHandler = Handler(Looper.getMainLooper())
        listLoader = MainListLoader(webViewActivity, false, iconLoadListener())
    }

    fun closeConnection(disconnect: Boolean) {
        val httpURLConnection = connection
        if (disconnect) {
            if (httpURLConnection != null) {
                httpURLConnection.disconnect()
                connection = null
                return
            }
            return
        }
        connection = null
        if (httpURLConnection == null) {
            return
        }
        runInBackground(disconnectTask(httpURLConnection))
    }

    override fun getItemCount(): Int {
        val lastCount = this.lastCount
        if (lastCount != 0) {
            return lastCount
        }
        val rows = items ?: return 0
        return rows.size
    }

    override fun getItemViewType(position: Int): Int {
        var viewType: Int
        var headerHeight: Int = 0
        val searchItem = itemAt(position) ?: return 0
        val itemKind = searchItem.itemKind
        if (itemKind != 3) {
            return itemKind
        }
        if (isReversed) {
            val webSearchListener = this.webSearchListener
            viewType = 1
            val headers = if (webSearchListener != null) (webSearchListener as BrowserQuickSearchListener).headerCount() else 0
            headerHeight = MainApp.dp56
            if (webSearchListener != null && headers > headerHeight) {
                viewType = headers - headerHeight
            }
        } else {
            viewType = MainApp.dp56
        }
        return viewType + 3
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is ComposeSearchHolder) {
            bindCompose(holder, position)
            return
        }
        // The only other rows are the empty spacer rows (kind 3) that keep the list clear of the bar; a tap on one
        // goes to the listener like before.
        val row = holder.itemView
        row.setTag(holder)
        if (itemAt(position)?.itemKind == 3) row.setOnClickListener(itemClick())
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        if (context == null) {
            throw IllegalStateException("no view holder for view type")
        }
        if (viewType >= 3) {
            val spacer = FrameLayout(context)
            spacer.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, viewType - 3)
            return SearchHolder(spacer)
        }
        return createComposeHolder(context)
    }

    private fun createComposeHolder(context: android.content.Context): RecyclerView.ViewHolder {
        val view = androidx.compose.ui.platform.ComposeView(context)
        view.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        // the list is a legacy RecyclerView: see prepareForLegacyRecycler
        view.prepareForLegacyRecycler()
        val holder = ComposeSearchHolder(view)
        view.setTag(holder)
        view.setContent {
            holder.data?.let { data ->
                ch.opumlabs.opumbrowser.ui.theme.OpumTheme(darkTheme = data.dark) {
                    ch.opumlabs.opumbrowser.ui.browser.SuggestionRow(
                        data = data.copy(icon = holder.icon),
                        onClick = { itemAt(holder.rowPosition)?.let { item -> webSearchListener?.onItemClick(item) } },
                        onLongClick = {
                            val longClick = ItemLongClick()
                            runInBackground { longClick.copyItemTask(holder.rowPosition) }
                        },
                        onDelete = {
                            if (!filtering) {
                                filtering = true
                                val delete = DeleteClick()
                                runInBackground(delete.deleteItemTask(delete, holder.rowPosition))
                            }
                        },
                        onFill = {
                            val item = itemAt(holder.rowPosition)
                            if (item != null) {
                                val path = item.path
                                if (!path.isNullOrEmpty()) {
                                    webSearchListener?.setQuery(path.length, path)
                                } else if (!item.title.isNullOrEmpty()) {
                                    val query = item.title + " "
                                    webSearchListener?.setQuery(query.length, query)
                                }
                            }
                        },
                    )
                }
            }
        }
        return holder
    }

    /** Fills a Compose row from item [position]: kind, texts, highlight, icon (cached favicon, or load it) and the rounded outer row. */
    private fun bindCompose(holder: ComposeSearchHolder, position: Int) {
        val item = itemAt(position) ?: return
        holder.rowPosition = position
        holder.itemView.setTag(holder)
        val type = item.type
        var icon: Bitmap? = null
        val loader = listLoader
        // a site the engine suggests (type 0 with an address) gets its favicon like a history entry (list type 18)
        if (item.itemKind == 0 && loader != null && type != 37 && !item.path.isNullOrEmpty()) {
            val colour = if (type != 32) 0 else item.letterColor
            if (type != 32 || colour == 0 || colour == MainConst.ICON_LIGHT) {
                val child = ChildItem()
                child.listType = if (type == 0) ListKind.HISTORY else type
                child.itemType = 11
                child.path = item.path
                child.name = item.title
                child.filePath = item.path
                child.id = item.id
                child.position = position
                val cached = MainListLoader.cachedIconFor(child)
                if (ImageUtil.isBitmapOk(cached)) icon = cached else loader.enqueue(child, holder.itemView)
            }
        }
        holder.icon = icon
        val header = if (hasHeader) 1 else 0
        val corner = if (isReversed) (if (position == header) 1 else 0) else (if (position == itemCount - 1 - header) 2 else 0)
        holder.data = ch.opumlabs.opumbrowser.ui.browser.SuggestionRowData(
            rowKind = item.itemKind, type = type, title = item.title, url = item.path, query = query, urlStart = item.urlStart,
            icon = null, letterColor = if (type == 32) item.letterColor else 0,
            dark = ColorUtil.isDarkPage(isDark), reversed = isReversed, corner = corner,
            // the chosen search engine, whose icon marks its suggestions
            engine = ZtwoSettings.searchType.value.let { if (SuggestEngines.hasService(it)) it else -1 },
        )
    }

    fun itemAt(pos: Int): SearchItem? {
        val rows = items
        if (rows == null || pos < 0 || pos >= rows.size) {
            return null
        }
        return rows[pos]
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(webViewActivity, runnable)
    }

    fun applyCorners(view: View?, newTop: Int) {
        // Rounds the outer corner of the first (reversed list) or last suggestion row; [hasHeader] adds a header row.
        val header = if (hasHeader) 1 else 0
        val top: Boolean
        val bottom: Boolean
        if (isReversed) {
            top = newTop == header
            bottom = false
        } else {
            top = false
            bottom = newTop == getItemCount() - 1 - header
        }
        if (!top && !bottom) {
            view?.clipToOutline = false
            return
        }
        if (view == null) {
            return
        }
        view.outlineProvider = ItemOutline(top, bottom)
        view.clipToOutline = true
    }

    fun buildItems(history: Int, query: String, items: ArrayList<SearchItem?>?, out: ArrayList<SearchItem?>?) {
        val isReversed = this.isReversed
        try {
            val matches: ArrayList<WebSearchAdapter.SearchItem?> = ArrayList()
            val size = (items ?: return).size
            var matchIndex = 0
            var index = 0
            while (index < size) {
                val searchItem = items[index] as SearchItem
                index++
                if (!searchItem.path.isNullOrEmpty() && !searchItem.title.isNullOrEmpty()) {
                    val title = searchItem.title ?: return
                    val locale = Locale.US
                    val sortKey = title.lowercase(locale)
                    searchItem.sortKey = sortKey
                    val lowerCase = (searchItem.path ?: continue).lowercase(locale)
                    var keyMatch = sortKey.indexOf(query)
                    val urlMatch = lowerCase.indexOf(query, searchItem.urlStart)
                    if (urlMatch == -1) {
                        searchItem.order = keyMatch
                    } else if (keyMatch == -1) {
                        searchItem.order = urlMatch
                        keyMatch = urlMatch
                    } else {
                        keyMatch = min(keyMatch, urlMatch)
                        searchItem.order = keyMatch
                    }
                    if (keyMatch != -1) {
                        matches.add(searchItem)
                        matchIndex++
                        if (matchIndex > 9) {
                            break
                        }
                    } else {
                        continue
                    }
                }
            }
            if (matches.isEmpty()) {
                return
            }
            try {
                Collections.sort<SearchItem?>(matches, SortSearch(isReversed))
            } catch (e: Exception) {
                AppLog.skipped("WebSearchAdapter.buildItems", e)
            }
            val searchItem = SearchItem()
            searchItem.itemKind = 1
            searchItem.title = (webViewActivity ?: return).getString(history)
            if (isReversed) {
                matches.add(searchItem)
                out?.addAll(0, matches)
            } else {
                matches.add(0, searchItem)
                out?.addAll(matches)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebSearchAdapter.buildItems", e)
        }
    }

    companion object {
        @JvmStatic
        fun positionOf(view: View?): Int {
            val searchHolder = view?.tag as? SearchHolder ?: return -1
            return searchHolder.bindingAdapterPosition
        }
    }
}
