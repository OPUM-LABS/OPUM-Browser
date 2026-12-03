package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.web.ReadHtml
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.web.TabGridListener
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings

import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.main.MainItem
import java.util.ArrayList
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.webkit.URLUtil
import android.widget.ImageView
import android.widget.ImageView.ScaleType
import androidx.recyclerview.widget.RecyclerView
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.deleteById
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.main.FileNames.copyText
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.quick.tiles.HomeTiles
import ch.opumlabs.opumbrowser.quick.tiles.TileHost

class QuickAdapter(
    var appContext: Context?,
    listModeParam: Int,
    var darkState: Boolean,
    var itemListener: QuickListener?
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var recentItems: MutableList<ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem?>? = null
    var recentListener: QuickRcntListener? = null
    var recentBusy: Boolean = false
    var frozenCount: Int = 0
    var hasHeader: Boolean = false
    var footerCount: Int = 0
    var listMode: Int
    var reversed: Boolean = false
    var headerHeight: Int = 0
    var tabListener: TabGridListener? = null
    var items: ArrayList<QuickItem?>? = null
    var newsItems: MutableList<QuickItem?>? = null
    var newsLoading: Boolean = false
    var editMode: Boolean = false
    var listLoader: MainListLoader?
    var mainHandler: Handler? = null
    var orderBusy: Boolean = false
    var userAgent: String? = null
    var newsPending: Boolean = false
    var newsHeadOnly: Boolean = false
    var newsDragPos: Int = -1
    var recentMode: Boolean = false

    private fun tileLoadListener(): ListLoadListener {
        return object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
                val holder = (if (childItem == null) null else holderOf(view)) ?: return
                val tile = holder.tile ?: return
                val pos = holder.pos
                if (childItem == null) {
                    return
                }
                if (pos != childItem.position) return
                val item = itemAt(pos) ?: return
                tileFallback(tile, item, if (holder.tileMode != 1) backColor() else 0)
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                val holder = (if (childItem == null) null else holderOf(view)) ?: return
                val tile = holder.tile ?: return
                val pos = holder.pos
                if (childItem == null) {
                    return
                }
                if (pos != childItem.position) return
                val back = if (holder.tileMode != 1) backColor() else 0
                if (ImageUtil.isBitmapOk(bitmap)) {
                    tile.iconBitmap(bitmap, back)
                    return
                }
                val item = itemAt(pos) ?: return
                tileFallback(tile, item, back)
            }
        }
    }

    private fun itemClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val quickHolder: QuickHolder? = holderOf(view)
            if (quickHolder == null) return@OnClickListener
            val quickListener = itemListener ?: return@OnClickListener
            quickListener.onItemClick(quickHolder, quickHolder.pos)
        }
    }

    private fun itemLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                val quickHolder: QuickHolder? = holderOf(view)
                val quickListener: QuickListener? = if (quickHolder != null) itemListener else null
                if (quickHolder != null && quickListener != null) {
                    quickListener.onItemLongClick(quickHolder, quickHolder.pos)
                }
                return true
            }
        }
    }

    private fun recentAtClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (recentListener == null) return@OnClickListener
            val item = recentAt(positionOf(view)) ?: return@OnClickListener
            val listener = recentListener?.owner()?.searchListener
            listener?.onItemClick(item)
        }
    }

    private fun recentAtLongClick(): OnLongClickListener {
        fun copyTitleTask(clipText: String?) {
            copyText(appContext, R.string.copied_clipboard, "Copied text", clipText)
            if (recentListener != null) {
                recentListener?.owner()?.setLoadClip(clipText)
            }
        }
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                if (recentListener == null) return true
                val searchItem = recentAt(positionOf(view)) ?: return true
                val title = searchItem.title
                if (title.isNullOrEmpty()) {
                    showToast(appContext, R.string.empty)
                    return true
                }
                runInBackground { copyTitleTask(title) }
                return true
            }
        }
    }

    private fun deleteRecentClick(): View.OnClickListener {
        fun deleteRecentTask(index: Int): Runnable {
            fun refreshRecent() {
                notifyDataSetChanged()
                recentBusy = false
            }
            return Runnable {
                val searchItem = recentAt(index)
                if (searchItem == null) {
                    return@Runnable
                }
                val list = recentItems
                if (!list.isNullOrEmpty()) {
                    try {
                        list.remove(searchItem)
                        deleteById(appContext, searchItem.id)
                        DataBookRecent.instance(appContext).changed = false
                        if (mainHandler == null) {
                            mainHandler = Handler(Looper.getMainLooper())
                        }
                        mainHandler?.post { refreshRecent() }
                        return@Runnable
                    } catch (e: Exception) {
                        AppLog.skipped("QuickAdapter.refreshRecent", e)
                    }
                }
                recentBusy = false
            }
        }
        return View.OnClickListener { view ->
            if (recentBusy) {
                return@OnClickListener
            }
            recentBusy = true
            runInBackground(deleteRecentTask(positionOf(view)))
        }
    }

    private fun recentPathClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (recentListener == null) return@OnClickListener
            val searchItem = recentAt(positionOf(view)) ?: return@OnClickListener
            val path = searchItem.path
            if (!path.isNullOrEmpty()) {
                recentListener?.onRecentPick(path.length, path)
            } else {
                if (searchItem.title.isNullOrEmpty()) {
                    return@OnClickListener
                }
                val fillText = "${searchItem.title} "
                (recentListener as QuickSearch.SetQueryStep).onRecentPick(fillText.length, fillText)
            }
        }
    }

    internal fun notifyDataSetChangedTask() {
        notifyDataSetChanged()
    }

    private fun thumbListener(): ViewItemListener {
        return object : ViewItemListener {
            override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {
            }

            override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                if (viewItem == null || appContext == null || !ImageUtil.isBitmapOk(bitmap)) return
                val quickHolder = holderOf(view) ?: return
                if (quickHolder.sourceIcon == null || quickHolder.pos != viewItem.position) return
                quickHolder.sourceIcon?.setImageBitmap(bitmap)
            }
        }
    }

    private fun changedClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            tabListener?.let { tabGridListener ->
                (tabGridListener as QuickView.ScrollPageStep).onChanged()
            }
        }
    }

    private fun findByPathStep(): ViewItemListener {
        return object : ViewItemListener {
            override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {
                if (viewItem != null) {
                    val quickHolder: QuickHolder? = if (appContext == null) null else holderOf(view)
                    val quickItem: QuickItem? = if (appContext == null || quickHolder == null || quickHolder.thumb == null || quickHolder.pos != viewItem.position) null else findByPath(
                            viewItem.iconUrl
                        )
                    if (appContext == null || quickHolder == null || quickHolder.thumb == null || quickHolder.pos != viewItem.position || quickItem == null) {
                        return
                    }
                    val thumb = quickHolder.thumb
                    val position = viewItem.position
                    if (thumb == null || quickItem.thumbUrl.isNullOrEmpty()) {
                        return
                    }
                    val bitmap = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, quickItem.thumbUrl))
                    if (ImageUtil.isBitmapOk(bitmap)) {
                        applyThumb(thumb, bitmap)
                        return
                    }
                    val failItem = ViewItem()
                    failItem.itemType = 7
                    failItem.url = quickItem.thumbUrl
                    failItem.position = position
                    failItem.cacheType = 2
                    loadThumb(failItem, thumb)
                }
            }

            override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                if (viewItem != null) {
                    if (appContext == null || !ImageUtil.isBitmapOk(bitmap)) return
                    val quickHolder = holderOf(view) ?: return
                    if (quickHolder.thumb == null || quickHolder.pos != viewItem.position) return
                    applyThumb(quickHolder.thumb, bitmap)
                }
            }
        }
    }

    internal fun fetchDocumentTask(url: String?, generation: Int) {
        val page = fetchDocument(url)
        if (page == null || mainHandler == null) {
            return
        }
        var image = ReadHtml.mainImage(page, true)
        if (image.isNullOrEmpty()) {
            var redirect: String? = null
            try {
                page.selectFirst("script")?.let { script ->
                    val code = script.html()
                    val at = if (!code.isNullOrEmpty()) code.indexOf("location.href='http") else 0
                    val end = if (!code.isNullOrEmpty() && at != -1) code.indexOf('\'', at + 20) else 0
                    if (!code.isNullOrEmpty() && at != -1 && end != -1) {
                        redirect = code.substring(at + 15, end)
                        if (MainUtil.sameObject(redirect, page.location())) {
                            redirect = null
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("QuickAdapter.fetchDocumentTask", e)
            }
            val target = fetchDocument(redirect)
            if (target == null || mainHandler == null) {
                return
            }
            image = ReadHtml.mainImage(target, true)
            if (image.isNullOrEmpty()) {
                return
            }
        }
        val item = findByPath(url)
        if (item == null) {
            return
        }
        val news = DataNews.instance(appContext)
        if (item.newsIndex >= 0 && item.newsIndex < (news.items?.size ?: 0)) {
            (news.items?.get(item.newsIndex))?.let { cached ->
                cached.imageUrl = image
                news.loadedAt = System.currentTimeMillis()
            }
        }
        item.imageUrl = image
        if (mainHandler != null) {
            mainHandler?.post { findByPathTask(this, url, generation) }
        }
    }

    private fun findByPathTask(outer: QuickAdapter, iconUrl: String?, generation: Int) {
        val quickAdapter = outer
        val quickItem = quickAdapter.findByPath(iconUrl)
        if (quickItem == null) return
        val quickHolder = quickItem.quickHolder ?: return
        val position = quickHolder.pos
        if (position != generation || quickItem.imageUrl.isNullOrEmpty()) {
            return
        }
        quickAdapter.loadNewsImage(quickItem, quickHolder.thumb, generation)
    }

    private fun cardOpenClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (itemListener == null) return@OnClickListener
            val quickItem = itemAt(positionOf(view)) ?: return@OnClickListener
            itemListener?.openNewsItem(quickItem)
        }
    }

    private fun cardLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                if (itemListener == null) return false
                val quickItem = itemAt(positionOf(view)) ?: return false
                itemListener?.showLinkDialog(quickItem, true)
                return true
            }
        }
    }

    private fun cardMoreClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (itemListener == null) return@OnClickListener
            val quickItem = itemAt(positionOf(view)) ?: return@OnClickListener
            itemListener?.showLinkDialog(quickItem, false)
        }
    }

    class QuickHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        var sourceIcon: MyRoundImage? = null
        /** The start page's spacer row (item kind 9). */
        var homeHeader: QuickHomeHeader? = null
        /** The start page's tile row under the shortcuts (item kind 10, shortcuts at the top). */
        var tilesRow: QuickTilesRow? = null
        var tileMode: Int = 0
        var thumb: MyRoundImage? = null
        var bar: MyProgressBar? = null
        /** The row's position in the Compose grid (−1 when it sits in a RecyclerView). */
        var gridPos: Int = -1

        /** The row's adapter position, in the grid or in a RecyclerView. */
        val pos: Int get() = if (gridPos >= 0) gridPos else bindingAdapterPosition

        /** Shortcut tiles (types 0 and 1): the Compose tile, which is also the item view. */
        var tile: QuickTileView? = null
        /** Search mode: the Compose recent-search row, which is also the item view. */
        var searchRow: QuickSearchRow? = null
        /** Types 3–5: the Compose notice row, which is also the item view. */
        var notice: QuickNoticeCard? = null
        /** Type 7: the Compose news card (its thumbnail and source icon are [transState] and [tileMode]). */
        var news: QuickNewsCard? = null
    }

    class QuickItem {
        var itemKind: Int = 0
        var isFolder: Boolean = false
        var path: String? = null
        var link: String? = null
        var label: String? = null
        var title: String? = null
        var color: Int = 0
        /** The user chose the letter in the editor (1-byte `_icon`): no favicon. */
        var letterOnly: Boolean = false
        var order: Int = 0
        var isChecked: Boolean = false
        var changed: Boolean = false
        var subItems: ArrayList<QuickSubItem?>? = null
        var blockStart: Int = 0
        var keyEnd: Int = 0
        var newsIndex: Int = 0
        var imageUrl: String? = null
        var thumbUrl: String? = null
        var summary: String? = null
        var time: Long = 0
        var sourceHtml: String? = null
        var quickHolder: QuickHolder? = null
        var transTitle: String? = null
        var sourceName: String? = null
        var transState: Int = 0
    }

    interface QuickListener {
        fun isLandscape(): Boolean

        fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean)

        fun hasTransNews(): Boolean

        fun openNewsItem(quickItem: QuickItem?)

        fun newsListType(): Int

        fun openNewsSettings()

        fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?)

        fun onItemClick(quickHolder: QuickHolder?, position: Int)

        fun onEditMode(enabled: Boolean)

        fun onItemLongClick(quickHolder: QuickHolder?, position: Int)
    }

    /** Implemented by QuickSearch.CardOpenClick (recent searches in the quick search panel).  */
    interface QuickRcntListener {
        fun onRecentPick(cursor: Int, query: String?)

        fun owner(): QuickSearch?
    }

    class QuickSubItem {
        var iconUrl: String? = null
        var letterText: String? = null
        var color: Int = 0
        /** The user chose the letter in the editor (1-byte `_icon`): no favicon. */
        var letterOnly: Boolean = false
    }

    /**
     * The news page (2026-11-19): the list shows the news only (header, cards, notices). Off, the start page shows no
     * news; its spacer row carries the home strip ([QuickHomeHeader]) with the "News" chip that turns this on.
     */
    var newsPage: Boolean = false

    /** The RSS reader (2026-11-19): with [newsPage], the list shows [rssRows] instead of the news. */
    var rssPage: Boolean = false
    /** Masthead, then a notice (loading / no feeds / nothing read) or the articles. */
    internal var rssRows: List<QuickItem> = emptyList()
    /** The RSS notice's text (0 = none). */
    internal var rssNotice = 0

    /** The News page's tab labels and the selected one (set by QuickView). */
    var tabLabels: List<String> = emptyList()
    var tabIndex: Int = 0
    /** On a feeds tab: only this feed's articles (null = all feeds). */
    var rssFilter: String? = null
    private val topHeader = QuickItem().also { it.itemKind = 5 }

    /** The rows of the open page: the RSS rows or the news. */
    private fun pageRows(): List<QuickItem?>? = if (this.rssPage) rssRows else (this.newsItems ?: listOf(topHeader))

    /** Taps of the home strip. */
    interface HomeListener {
        fun openNews()
        fun closeNews()
        fun selectTab(index: Int)
        fun addFeed()
        fun openBook(path: String)
        fun openAllBooks()
    }

    var homeListener: HomeListener? = null
    private var homeBooks: List<QuickHomeHeader.Book> = emptyList()
    private var homeBooksAt = 0L
    private var homeBooksJob: kotlinx.coroutines.Job? = null

    /** True while the start page's spacer row shows the home strip (news on, or bookmarks). */
    fun homeStripWanted(): Boolean =
        this.darkState && this.listMode == 0 && (ZtwoSettings.newsButton.value || homeBooks.isNotEmpty() || HomeTiles.enabled())

    /** Forget the loaded bookmarks so the next bind reads them again (the start page was shown again). */
    fun refreshHomeBooks() {
        homeBooksAt = 0L
    }

    /** The most recent bookmarks (current secret mode) with their favicons; the strip updates when done. */
    private fun loadHomeBooks() {
        val context = appContext ?: return
        if (homeBooksJob?.isActive == true) return
        homeBooksAt = System.currentTimeMillis()
        val secret = SyncSettings.secretMode.value
        homeBooksJob = iconScope.launch {
            val list = kotlinx.coroutines.withContext(QuickIcons.loads) { readHomeBooks(context, secret) }
            if (appContext == null) return@launch
            val hadStrip = homeStripWanted()
            val same = list.size == homeBooks.size && list.indices.all { list[it].id == homeBooks[it].id && list[it].title == homeBooks[it].title && (list[it].icon == null) == (homeBooks[it].icon == null) }
            homeBooks = list
            if (same) return@launch
            if (hadStrip != homeStripWanted() && !ZtwoSettings.quickDown.value) {
                // shortcuts at the top: the spacer is the strip's height or nothing
                headerHeight = if (homeStripWanted()) Math.round(QuickHomeHeader.STRIP_DP * context.resources.displayMetrics.density) else 1
                notifyDataSetChanged()
                return@launch
            }
            val header = rowAt(0)?.homeHeader
            if (header != null) bindHomeHeader(header) else notifyItemChanged(0)
        }
    }

    private fun readHomeBooks(context: Context, secret: Boolean): List<QuickHomeHeader.Book> {
        val out = ArrayList<QuickHomeHeader.Book>()
        var cursor: android.database.Cursor? = null
        try {
            cursor = ch.opumlabs.opumbrowser.db.DbUtil.query(
                ch.opumlabs.opumbrowser.db.book.DbBookWeb.get(context).writableDatabase, "DbBookWeb_table",
                arrayOf<String?>("_id", "_path", "_title"),
                "_secret=? AND (_isdir IS NULL OR _isdir=0) AND _path IS NOT NULL AND _path<>''",
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()), "_time DESC LIMIT " + QuickHomeHeader.BOOK_COUNT,
            )
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    val id = cursor.getLong(0)
                    val path = cursor.getString(1) ?: continue
                    var title = cursor.getString(2)
                    if (title.isNullOrEmpty()) title = UrlUtil.shortHostOf(path) ?: path
                    var icon: android.graphics.Bitmap? = try { ImageUtil.loadAlbumThumb(17, id, context, path) } catch (_: Exception) { null }
                    if (!ImageUtil.isBitmapOk(icon)) {
                        val host = UrlUtil.shortHostOf(path)
                        icon = if (host.isNullOrEmpty()) null else try { ch.opumlabs.opumbrowser.db.book.DbBookIcon.iconOf(context, host) } catch (_: Exception) { null }
                    }
                    out.add(QuickHomeHeader.Book(id, path, title, icon?.takeIf { ImageUtil.isBitmapOk(it) }))
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("QuickAdapter.readHomeBooks", e)
        } finally {
            cursor?.close()
        }
        return out
    }

    private fun webStyle0(): Boolean = ColorUtil.isDarkBars(this.darkState)

    private val newsDateFormat = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm:ss", java.util.Locale.US)

    /** "2 hours ago" for a news date ("yyyy.MM.dd HH:mm:ss"); other texts as they are. */
    private fun newsAge(date: String?): String {
        if (date.isNullOrEmpty()) return ""
        val time = try { synchronized(newsDateFormat) { newsDateFormat.parse(date)?.time } } catch (_: Exception) { null } ?: return date
        val now = System.currentTimeMillis()
        if (time > now + 60_000L || now - time > 7L * 86_400_000L) return date
        return android.text.format.DateUtils.getRelativeTimeSpanString(time, now, android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()
    }

    /** Fills the spacer row's home strip. */
    /** The start page draws in its dark colours. */
    private fun homeDark(): Boolean = if (!ColorUtil.isDarkBars(darkState)) AppState.darkUi else (AppState.darkUi || BrowserSettings.darkHome.value)

    private fun bindHomeHeader(header: QuickHomeHeader) {
        HomeTiles.sync()
        header.heightPx = headerHeight
        header.atBottom = ZtwoSettings.quickDown.value
        header.dark = homeDark()
        header.picture = ColorUtil.isDarkMode()
        header.showAddTile = HomeTiles.enabled()
        header.tileHost = tileHost
        header.inert = { editMode }
        header.showNews = ZtwoSettings.newsButton.value
        header.books = homeBooks
        header.hasBooks = homeBooks.isNotEmpty()
        // inert while the shortcuts are being edited
        header.onNews = { if (!editMode) homeListener?.openNews() }
        header.onBook = { if (!editMode) homeListener?.openBook(it.path) }
        header.onAllBooks = { if (!editMode) homeListener?.openAllBooks() }
        if (System.currentTimeMillis() - homeBooksAt > 3000L) loadHomeBooks()
    }

    /** What shows the rows: the Compose grid ([QuickGridView]). */
    var host: RowHost? = null

    /** The holder now showing [pos], or null when it is not on screen. */
    fun rowAt(pos: Int): QuickHolder? = host?.rowAt(pos)

    /** Finds rows by position for whatever displays the adapter. */
    interface RowHost {
        fun rowAt(pos: Int): QuickHolder?
        fun firstVisible(): Int
        fun lastVisible(): Int
    }

    /** The tiles changed (added, removed, resized, moved): size the spacer again and redraw. */
    private val tilesChanged: () -> Unit = {
        if (lastAvail >= 0) updateHeaderHeight(lastAvail, lastDown)
        notifyDataSetChanged()
    }

    init {
        listMode = listModeParam
        updateHeaderFooter()
        listLoader = MainListLoader(appContext, false, tileLoadListener())
        HomeTiles.listeners.add(tilesChanged)
    }

    /** The row that holds the tiles under the shortcuts ([tilesRowShown]); one object, so the grid keeps its key. */
    private val tilesItem = QuickItem().also { it.itemKind = 10 }

    /** The start page has tiles and the shortcuts sit at the top: the tiles get a row of their own below them. */
    fun tilesRowShown(): Boolean = darkState && listMode == 0 && !ZtwoSettings.quickDown.value && HomeTiles.shown().isNotEmpty()

    /** What the tiles may do on the start page: open an address, nothing while the shortcuts are being edited. */
    private val tileHost = TileHost(open = { homeListener?.openBook(it) }, inert = { editMode })

    fun bookCount(): Int {
        val items = this.items
        val size = if (items == null || items.isEmpty()) 0 else ((items.size - (if (hasHeader) 1 else 0)) - footerCount)
        if (items == null || items.isEmpty() || size < 0) {
            return 0
        }
        return size
    }

    fun itemAt(pos: Int): QuickItem? {
        var pos = pos
        if (newsPage) return pageRows()?.getOrNull(pos)
        val offset: Int
        this.items?.let { items ->
            val size = items.size
            if (pos >= 0 && pos < size) {
                return items[pos]
            }
            if (importCardShown() && showsQuick() && (listMode == 0 || listMode == 3)) {
                if (size != (if (hasHeader) 1 else 0) + footerCount) {
                    offset = 0
                } else {
                    if (pos == size) {
                        val quickItem = QuickItem()
                        quickItem.itemKind = 3
                        return quickItem
                    }
                    offset = 1
                }
            } else {
                offset = 0
            }
            pos = (pos - size) - offset
        }
        // the start page shows no news (they have their own page); after the shortcuts may come the tile row
        if (darkState && listMode == 0) return if (pos == 0 && tilesRowShown()) tilesItem else null
        if (!darkState || !newsEnabled()) return null
        val list = newsItems ?: return null
        if (pos < 0 || pos >= list.size) return null
        return list[pos]
    }

    fun fetchDocument(url: String?): Document? {
        if (!URLUtil.isNetworkUrl(url) || mainHandler == null) {
            return null
        }
        if (userAgent.isNullOrEmpty()) {
            userAgent = WebData.defaultUserAgent(appContext)
        }
        try {
            if (url == null) {
                return null
            }
            return Jsoup.connect(url).referrer(url).userAgent(userAgent ?: return null).get()
        } catch (_: Exception) {
            return null
        } catch (_: LinkageError) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    fun findByPath(iconUrl: String?): QuickItem? {
        val list: MutableList<QuickItem?>? = if (!iconUrl.isNullOrEmpty()) newsItems else null
        if (!iconUrl.isNullOrEmpty() && !list.isNullOrEmpty()) {
            for (quickItem in list) {
                if (quickItem != null && iconUrl == quickItem.path) {
                    return quickItem
                }
            }
        }
        return null
    }

    fun recentAt(index: Int): SearchItem? {
        var index = index
        val list = recentItems
        if (list == null || index < 0 || index >= list.size) {
            return null
        }
        if (reversed) {
            index = (list.size - 1) - index
        }
        return list[index]
    }

    /**
     * Height of the shortcut rows beyond the first (2026-11-20). The spacer above the shortcuts ([updateHeaderHeight])
     * used to leave room for one row only; further rows went under the bottom bars (cut off with the single bar, hidden
     * with two bars) and were to be scrolled into view on opening, which did not happen. Now the spacer leaves room for
     * every row, counting the "+" tile.
     */
    private fun extraRowsHeight(): Int {
        if (!ZtriSettings.quickUse.value) return 0
        val tiles = bookCount() + (if (ZtriSettings.quickPlus.value) 1 else 0)
        if (tiles == 0) return 0
        val listener = itemListener
        val landscape = if (listener == null) isLandscape(appContext) else listener.isLandscape()
        var columns = if (landscape) ZtriSettings.quickLand.value else ZtriSettings.quickPort.value
        if (columns <= 0) columns = 5
        val rows = (tiles + columns - 1) / columns
        return (rows - 1).coerceAtLeast(0) * MainApp.dp90
    }

    /**
     * Extra height of the shortcut grid beyond its first row, scrolled away on opening. 0 since 2026-11-20: the spacer
     * already leaves room for all rows ([extraRowsHeight]), so nothing has to be scrolled.
     */
    fun headerSize(): Int {
        return 0
    }

    fun showsQuick(): Boolean {
        val listMode = this.listMode
        if (listMode == 2 || listMode == 3) {
            return ZtriSettings.qckSchType.value == 1
        }
        return ZtriSettings.quickUse.value
    }

    fun release() {
        HomeTiles.listeners.remove(tilesChanged)
        frozenCount = getItemCount()
        iconJobs.clear()
        iconScope.coroutineContext[kotlinx.coroutines.Job]?.cancelChildren()
        listLoader?.let { mainListLoader ->
            mainListLoader.release()
            listLoader = null
        }
        appContext = null
        itemListener = null
        tabListener = null
        items = null
        newsItems = null
        clearHandler(mainHandler)
        mainHandler = null
        userAgent = null
        recentItems = null
        recentListener = null
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(appContext, runnable)
    }

    fun updateHeaderFooter() {
        val listMode = this.listMode
        if (listMode == 1) {
            hasHeader = false
            footerCount = 0
            return
        }
        if (listMode == 2) {
            if (recentMode) {
                hasHeader = false
                footerCount = 0
                return
            } else {
                hasHeader = false
                footerCount = 1
                return
            }
        }
        if (!showsQuick()) {
            hasHeader = true
            footerCount = 0
        } else if (darkState && newsEnabled()) {
            hasHeader = true
            footerCount = 1
        } else {
            hasHeader = true
            footerCount = 2
        }
    }

    /** Input of the last [updateHeaderHeight] and the rows height it reserved, so [syncRows] can redo it. */
    private var lastAvail = -1
    private var lastDown = false
    private var reservedRows = -1

    /**
     * The spacer was sized before the shortcuts were loaded (no rows to reserve yet); redo it when the number of rows has
     * changed since (2026-11-20). Called when the spacer's view type is asked for, i.e. on every list refresh.
     */
    private fun syncRows() {
        if (lastAvail < 0 || !lastDown) return
        if (extraRowsHeight() != reservedRows) updateHeaderHeight(lastAvail, lastDown)
    }

    fun updateHeaderHeight(headerHeight: Int, quickDown: Boolean) {
        HomeTiles.sync()
        sizeHeader(headerHeight, quickDown)
        // shortcuts at the bottom: the tiles sit in the spacer above the strip; when they need more than the free
        // space the spacer grows and the page scrolls
        val ctx = appContext ?: return
        if (darkState && listMode == 0 && quickDown) {
            val tiles = HomeTiles.heightPx(ctx)
            if (tiles > 0) {
                val strip = if (homeStripWanted()) Math.round(QuickHomeHeader.STRIP_DP * ctx.resources.displayMetrics.density) else 0
                this.headerHeight = maxOf(this.headerHeight, tiles + strip)
            }
        }
    }

    private fun sizeHeader(headerHeight: Int, quickDown: Boolean) {
        lastAvail = headerHeight
        lastDown = quickDown
        reservedRows = extraRowsHeight()
        val listMode = this.listMode
        if (listMode == 1) {
            this.headerHeight = 1
            return
        }
        if (listMode == 2) {
            this.headerHeight = 1
            return
        }
        if (!darkState) {
            if (!quickDown) {
                this.headerHeight = MainApp.dp16
                return
            }
            val newHeaderHeight = (headerHeight - MainApp.dp90) - MainApp.dp48 - extraRowsHeight()
            this.headerHeight = newHeaderHeight
            if (newHeaderHeight < 1) {
                this.headerHeight = 1
                return
            }
            return
        }
        if (!quickDown) {
            // shortcuts at the top: the spacer holds just the home strip, above them
            val ctx = appContext
            this.headerHeight = if (ctx != null && homeStripWanted()) Math.round(QuickHomeHeader.STRIP_DP * ctx.resources.displayMetrics.density) else 1
            return
        }
        if (showsQuick()) {
            val newHeaderHeight = headerHeight - MainApp.dp90 - extraRowsHeight()
            this.headerHeight = newHeaderHeight
            if (newHeaderHeight < 1) {
                this.headerHeight = 1
                return
            }
            return
        }
        if (!newsEnabled()) {
            this.headerHeight = 1
            return
        }
        this.headerHeight = headerHeight
        if (headerHeight < 1) {
            this.headerHeight = 1
        }
    }

    fun updatePlusItem() {
        val quickItems: ArrayList<QuickAdapter.QuickItem?>? = items
        if (!showsQuick() || listMode == 1 || quickItems == null || quickItems.isEmpty()) return
        val quickItem = itemAt(quickItems.size - footerCount) ?: return
        val quickPlus = ZtriSettings.quickPlus.value
        val itemKind = quickItem.itemKind
        if (quickPlus) {
            if (itemKind == 2) {
                quickItem.itemKind = 1
            }
        } else if (itemKind == 1) {
            quickItem.itemKind = 2
        }
    }

    fun loadThumb(viewItem: ViewItem?, myRoundImage: MyRoundImage?) {
        if (appContext == null) {
            return
        }
        ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, myRoundImage, findByPathStep())
    }

    fun applyThumb(myRoundImage: MyRoundImage?, bitmap: Bitmap?) {
        val res: Int
        if (myRoundImage == null) {
            return
        }
        if (ImageUtil.isBitmapOk(bitmap)) {
            if (bitmap.width > (bitmap.height shl 1)) {
                myRoundImage.setScaleType(ScaleType.FIT_CENTER)
            } else {
                myRoundImage.setScaleType(ScaleType.CENTER_CROP)
            }
            myRoundImage.setImageBitmap(bitmap)
            return
        }
        if (QuickView.isCustomNewsUrl()) {
            res =
                if (ColorUtil.isDarkPage(darkState)) R.drawable.outline_newspaper_dark_24 else R.drawable.outline_newspaper_black_24
        } else {
            res = R.drawable.google_news
        }
        myRoundImage.setScaleType(ScaleType.CENTER_INSIDE)
        myRoundImage.setImageResource(res)
    }

    fun applyList(list: ArrayList<QuickItem?>?, flat: Boolean) {
        val newsItems: MutableList<QuickItem?>?
        recentMode = false
        listLoader?.clearQueue()
        updateHeaderFooter()
        recentItems = null
        this.items = list
        if (flat && darkState && newsEnabled()) {
            if (ZtwoSettings.newsUse.value) {
                newsItems = DataNews.instance(appContext).items
            } else {
                val items: ArrayList<QuickItem?> = ArrayList()
                val quickItem = QuickItem()
                quickItem.itemKind = 4
                quickItem.newsIndex = 0
                items.add(quickItem)
                newsItems = items
            }
            applyNewsList(newsItems, false)
        }
        notifyDataSetChanged()
    }

    /**
     * The "Import" card under incognito's empty shortcuts. Off since 2026-11-24: incognito shows the shortcuts of the
     * space it came from, so there is nothing to import.
     */
    private fun importCardShown(): Boolean = false

    /** Fills the loading notice (type 6): message, colours, and the bar's progress / visibility. */
    fun styleNotice(holder: QuickHolder?) {
        val card = holder?.notice ?: return
        val bar = card.bar ?: return
        card.message = card.context.getString(if (newsLoading) R.string.news_loading else R.string.no_news)
        if (rssPage) {
            card.message = if (rssNotice != 0) card.context.getString(rssNotice) else ""
            card.cardColor = 0
            card.textColor = if (AppState.darkUi || (ColorUtil.isDarkBars(darkState) && BrowserSettings.darkHome.value)) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
            card.barShown = false
            return
        }
        val dark: Boolean
        if (ColorUtil.isDarkBars(darkState)) {
            dark = AppState.darkUi || BrowserSettings.darkHome.value
            card.cardColor = if (dark) 0xFF000000.toInt() else -1
        } else {
            dark = AppState.darkUi
            card.cardColor = 0
        }
        card.textColor = if (dark) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
        if (dark) bar.applyColors(0xC8FFFFFF.toInt(), 0xFF212121.toInt()) else bar.applyColors(0xFF3949AB.toInt(), MainConst.ICON_LIGHT)
        if (QuickView.isCustomNewsUrl() || !newsLoading) {
            card.barShown = false
            return
        }
        bar.progress = (itemListener?.newsListType() ?: 0).toFloat()
        card.barShown = true
    }

    override fun getItemCount(): Int {
        val frozenCount = this.frozenCount
        if (frozenCount != 0) {
            return frozenCount
        }
        if (recentMode) {
            val recentItems = this.recentItems ?: return 0
            return recentItems.size
        }
        if (newsPage) return pageRows()?.size ?: 0
        val items = this.items
        var size = if (items != null) items.size else 0
        if (importCardShown() && showsQuick() && (listMode == 0 || listMode == 3)) {
            if (size == (if (hasHeader) 1 else 0) + footerCount) {
                size++
            }
        }
        if (darkState && listMode == 0) return size + (if (tilesRowShown()) 1 else 0)
        return if (darkState && newsEnabled()) (newsItems?.size ?: 0) + size else size
    }

    override fun getItemViewType(position: Int): Int {
        if (recentMode) {
            return 0
        }
        val quickItem = itemAt(position) ?: return if (PdfSettings.quickSmall.value) 1 else 0
        val itemKind = quickItem.itemKind
        if (itemKind == 9) {
            syncRows()
            return headerHeight + 9
        }
        if (itemKind == 10) {
            // the tile row; its height is part of the type, so a new height makes a new row
            return TILES_ROW_TYPE - (appContext?.let { HomeTiles.heightPx(it) } ?: 0)
        }
        if (itemKind == 2) {
            return 2
        }
        if (itemKind == 3) {
            return 3
        }
        if (itemKind == 4) {
            return 4
        }
        if (itemKind == 5) {
            return 5
        }
        if (itemKind == 6) {
            return 6
        }
        if (itemKind == 7) {
            return 7
        }
        if (itemKind == 8) {
            return 8
        }
        return if (PdfSettings.quickSmall.value) 1 else 0
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        var manyItems = false
        val res: Int
        val quickHolder = holder as QuickHolder
        val view = quickHolder.itemView
        if (recentMode) {
            val searchItem = recentAt(position)
            val row = quickHolder.searchRow
            if (searchItem != null && row != null) {
                view.setTag(quickHolder)
                view.setOnClickListener(recentAtClick())
                view.setOnLongClickListener(recentAtLongClick())
                val dark = ColorUtil.isDarkPage(darkState)
                view.setBackgroundResource(if (dark) R.drawable.selector_normal_dark else R.drawable.selector_normal)
                row.text = searchItem.title ?: ""
                row.textColor = if (dark) 0xFFC1C1C1.toInt() else 0xFF000000.toInt()
                row.pressColor = if (dark) 0xFF3F3F3F.toInt() else 0xFFE0E0E0.toInt()
                row.historyIcon = if (dark) R.drawable.outline_history_dark_24 else R.drawable.outline_history_black_24
                row.deleteIcon = if (dark) R.drawable.outline_close_dark_18 else R.drawable.outline_close_black_18
                // the arrow points down-left when the panel sits at the bottom
                row.fillIcon = when {
                    reversed -> if (dark) R.drawable.outline_south_west_dark_20 else R.drawable.outline_south_west_black_20
                    else -> if (dark) R.drawable.outline_north_west_dark_20 else R.drawable.outline_north_west_black_20
                }
                row.onDelete = { deleteRecentClick().onClick(it) }
                row.onFill = { recentPathClick().onClick(it) }
            }
            return
        }
        val quickItem = itemAt(position) ?: return
        quickItem.quickHolder = quickHolder
        quickHolder.tilesRow?.let { row ->
            row.dark = homeDark()
            row.picture = ColorUtil.isDarkMode()
            row.host = tileHost
            return
        }
        val tileState = quickItem.itemKind
        if (tileState == 1) {
            view.setAlpha(if (editMode) 0.4f else 1.0f)
        } else {
            view.setAlpha(1.0f)
        }
        val itemKindNow = quickItem.itemKind
        if (itemKindNow == 2) {
            view.setTag(null)
            return
        }
        if (itemKindNow == 8) {
            if (darkState && newsEnabled()) {
                val list = newsItems
                manyItems = (if (list == null) 0 else list.size) > 5 && (view is ImageView)
            }
            view.setTag(null)
            if (!manyItems) {
                if (view is ImageView) {
                    view.setImageDrawable(null)
                }
                view.setBackground(null)
                return
            }
            view.setOnClickListener(changedClick())
            if (ColorUtil.isDarkBars(darkState)) {
                if (view is ImageView) {
                    view.setImageResource(R.drawable.outline_list_footer_dark_24)
                }
                res = R.drawable.selector_round_gray
            } else if (AppState.darkUi) {
                if (view is ImageView) {
                    view.setImageResource(R.drawable.outline_list_footer_dark_24)
                }
                res = R.drawable.selector_round_dark
            } else {
                if (view is ImageView) {
                    view.setImageResource(R.drawable.outline_list_footer_black_24)
                }
                res = R.drawable.selector_round
            }
            view.setBackgroundResource(res)
            return
        }
        val listMode = this.listMode
        if (itemKindNow == 9) {
            view.setTag(null)
            if (view is QuickHomeHeader) {
                bindHomeHeader(view)
                return
            }
            if (listMode == 0 && (view is ImageView)) {
                if (!ZtwoSettings.quickDown.value || isDarkMode() || headerHeight <= (MainApp.dp90 shl 1)) {
                    view.setImageDrawable(null)
                    return
                } else {
                    view.setImageResource(R.drawable.ic_logo_gray_24)
                    return
                }
            }
            return
        }
        view.setTag(quickHolder)
        val itemKind = quickItem.itemKind
        if (itemKind == 4 || itemKind == 5) {
            bindNotice(quickHolder, itemKind)
            return
        }
        if (itemKind == 6) {
            newsDragPos = position
            styleNotice(quickHolder)
            return
        }
        if (itemKind == 7) {
            bindNews(quickHolder, quickItem, position)
            return
        }
        if (itemKind == 3) {
            bindNotice(quickHolder, 3)
            return
        }
        view.setOnClickListener(itemClick())
        view.setOnLongClickListener(itemLongClick())
        bindTile(quickHolder, quickItem, position)
    }

    /** Binds a shortcut tile (types 0 / 1) at [pos]: background, disc, label, selection check and icon. */
    private fun bindTile(holder: QuickHolder, item: QuickItem, pos: Int) {
        val tile = holder.tile ?: return
        val view = holder.itemView
        val res = when {
            listMode == 0 && ColorUtil.isDarkBars(darkState) -> R.drawable.selector_round_gray
            ColorUtil.isDarkPage(darkState) -> R.drawable.selector_round_dark
            else -> R.drawable.selector_round
        }
        view.setBackgroundResource(res)
        if (holder.tileMode == 1) tile.discColor = backColor()
        val back = if (holder.tileMode != 1) backColor() else 0
        if (item.itemKind == 1) {
            // the "add" tile
            tile.iconCircle(back, if (ColorUtil.isDarkPage(darkState)) R.drawable.outline_add_dark_24 else R.drawable.outline_add_black_24)
            // not drawn, but read out by TalkBack
            tile.label = view.context.getString(R.string.add)
            tile.labelShown = false
            tile.checkShown = false
            return
        }
        val darkPage = AppState.darkUi || BrowserSettings.darkHome.value
        val (labelColor, darkCheck) = when {
            !ColorUtil.isDarkBars(darkState) -> if (AppState.darkUi) Pair(MainConst.TEXT_LIGHT, true) else Pair(0xFF000000.toInt(), false)
            listMode == 0 -> if (darkPage) Pair(-1, true) else Pair(0xFF000000.toInt(), false)
            else -> if (darkPage) Pair(MainConst.TEXT_LIGHT, true) else Pair(0xFF000000.toInt(), false)
        }
        tile.labelColor = labelColor
        tile.labelShadow = ColorUtil.isDarkBars(darkState)
        tile.frosted = ch.opumlabs.opumbrowser.main.Glass.on()
        if (darkCheck) {
            tile.setCheckColors(0xFF000000.toInt(), R.drawable.baseline_check_circle_dark_24, R.drawable.outline_radio_button_unchecked_dark_24)
        } else {
            tile.setCheckColors(-1, R.drawable.baseline_check_circle_black_24, R.drawable.outline_radio_button_unchecked_black_24)
        }
        val itemLabel = item.label
        tile.label = if (itemLabel.isNullOrEmpty()) view.context.getString(R.string.group_title) else itemLabel
        tile.labelShown = true
        tile.checkShown = editMode
        if (editMode) tile.setChecked(item.isChecked, false)
        if (appContext == null) return
        val folder: ArrayList<QuickAdapter.QuickSubItem?>? = if (item.isFolder) item.subItems else null
        if (!folder.isNullOrEmpty()) {
            tile.iconFolder(pos, folder, SyncSettings.secretMode.value, back)
            return
        }
        val color = item.color
        val colored = color != 0 && color != MainConst.ICON_LIGHT
        if (item.isFolder) {
            tile.iconImage(DbBookQuick.iconRes(if (colored) color else -65536))
            return
        }
        // the letter on the shortcut's colour, unless a favicon is known or found (QuickIcons)
        if (item.path.isNullOrEmpty() || item.letterOnly) {
            letterTile(tile, item, back)
            return
        }
        val secret = SyncSettings.secretMode.value
        QuickIcons.cached(item.path, secret)?.let { cached ->
            tile.iconBitmap(cached, back)
            return
        }
        letterTile(tile, item, back)
        val path = item.path
        val context = appContext
        val job = iconJobs.remove(holder)
        job?.cancel()
        iconJobs[holder] = iconScope.launch {
            val bitmap = kotlinx.coroutines.withContext(QuickIcons.loads) { QuickIcons.load(context, path, secret) }
            iconJobs.remove(holder)
            if (bitmap == null || this@QuickAdapter.appContext == null) return@launch
            // the row may show another shortcut by now
            if (holder.pos != pos || itemAt(pos)?.path != path) return@launch
            holder.tile?.iconBitmap(bitmap, if (holder.tileMode != 1) backColor() else 0)
        }
    }

    /** Favicon loads of the shortcut tiles now bound (one per holder; a re-bind cancels the old one). */
    private val iconScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate + kotlinx.coroutines.SupervisorJob())
    private val iconJobs = HashMap<QuickHolder, kotlinx.coroutines.Job>()

    /** The shortcut's letter on its own colour (or on [back] when it has none). */
    private fun letterTile(tile: QuickTileView, item: QuickItem, back: Int) {
        val color = item.color
        tile.iconLetter(item.title, darkState, if (color != 0 && color != MainConst.ICON_LIGHT) color else back)
    }

    /** Binds a news article (type 7): texts, thumbnail and source icon (loaded as before), colours. */
    private fun bindNews(holder: QuickHolder, item: QuickItem, pos: Int) {
        val card = holder.news ?: return
        card.onOpen = { cardOpenClick().onClick(it) }
        card.onLongPress = { cardLongClick().onLongClick(it) }
        card.onMore = { cardMoreClick().onClick(it) }
        val darkPage = ColorUtil.isDarkPage(darkState)
        card.sourceIcon.setTag(holder)
        card.thumb.setTag(holder)
        // the translated title / source when the user reads news translated
        var title = item.label
        var source = item.summary
        val translated = ZtwoSettings.newsTitle.value && item.transState == 2 && !item.transTitle.isNullOrEmpty()
        if (translated) {
            title = item.transTitle
            if (!item.sourceName.isNullOrEmpty()) source = item.sourceName
        }
        card.title = title ?: ""
        card.source = "$source · ${newsAge(item.sourceHtml)}"
        card.paper = newsPage
        card.sourceName = source ?: ""
        card.age = newsAge(item.sourceHtml)
        card.badge = if (!translated) 0 else if (darkPage) R.drawable.trans_logo_short_trans_white else R.drawable.trans_logo_short_trans_color
        val icon = card.sourceIcon
        if (appContext != null) {
            val fallback = if (darkPage) R.drawable.outline_public_dark_web_24 else R.drawable.outline_public_black_24
            if (item.thumbUrl.isNullOrEmpty()) {
                icon.setImageResource(fallback)
            } else {
                val cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, item.thumbUrl))
                if (ImageUtil.isBitmapOk(cached)) {
                    icon.setImageBitmap(cached)
                } else {
                    icon.setImageResource(fallback)
                    val request = ViewItem()
                    request.itemType = 7
                    request.url = item.thumbUrl
                    request.position = pos
                    request.cacheType = 2
                    ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(request, icon, thumbListener())
                }
            }
        }
        loadNewsImage(item, card.thumb, pos)
        val webStyle = ColorUtil.isDarkBars(darkState)
        val dark = if (webStyle) AppState.darkUi || BrowserSettings.darkHome.value else AppState.darkUi
        card.cardColor = if (!webStyle) 0 else if (dark) 0xFF000000.toInt() else -1
        card.joinsAbove = webStyle && item.newsIndex == 1
        card.textColor = if (dark) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
        card.moreIcon = if (dark) R.drawable.outline_more_vert_dark_20 else R.drawable.outline_more_vert_black_20
        card.pressColor = if (dark) 0xFF3F3F3F.toInt() else 0xFFE0E0E0.toInt()
        card.dark = dark
    }

    /** Binds a notice row: 3 import button, 4 news-start card, 5 news header (colours follow the page style). */
    private fun bindNotice(holder: QuickHolder, type: Int) {
        val card = holder.notice ?: return
        // "web style" pages use the page's own black / white; otherwise the app theme
        val webStyle = ColorUtil.isDarkBars(darkState)
        val dark = if (webStyle) AppState.darkUi || BrowserSettings.darkHome.value else AppState.darkUi
        card.topPad = if (type == 3) 0 else bottomPad()
        if (type == 5) {
            // on the news page: the masthead (the grid already starts below the ⋮ button's row)
            card.topPad = if (newsPage) 0 else bottomPad()
            card.pageMode = newsPage
            card.dark = if (webStyle0()) AppState.darkUi || BrowserSettings.darkHome.value else AppState.darkUi
            card.dateText = android.text.format.DateUtils.formatDateTime(
                card.context, System.currentTimeMillis(),
                android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_YEAR,
            )
            card.onBack = { homeListener?.closeNews() }
            card.mastTitle = card.context.getString(R.string.news_title)
            card.tabs = tabLabels
            card.selectedTab = tabIndex
            card.onTab = { homeListener?.selectTab(it) }
            card.onAddFeed = { homeListener?.addFeed() }
            val height = if (newsPage) dpToPx(card.context, 164.0f).toInt() else dpToPx(card.context, 144.0f).toInt()
            val lp = card.layoutParams
            if (lp != null && lp.height != height) { lp.height = height; card.layoutParams = lp }
        }
        card.pressColor = if (dark) 0xFF3F3F3F.toInt() else 0xFFE0E0E0.toInt()
        when (type) {
            3 -> {
                card.textColor = if (dark) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
                card.buttonColor = backColor()
                card.pressColor = if (dark) 0xFF3F3F3F.toInt() else 553648128
                card.onMain = { itemListener?.onItemClick(null, positionOf(holder.itemView)) }
            }
            4 -> {
                card.cardColor = when {
                    dark -> 0xFF212121.toInt()
                    webStyle -> -1
                    else -> QuickNoticeCard.OUTLINE_GREY
                }
                card.textColor = if (dark) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
                card.closeIcon = if (dark) R.drawable.outline_close_dark_24 else R.drawable.outline_close_black_24
                card.onClose = { itemListener?.onEditMode(false) }
                card.onMain = { itemListener?.onEditMode(true) }
            }
            else -> {
                card.cardColor = when {
                    !webStyle -> 0
                    dark -> 0xFF000000.toInt()
                    else -> -1
                }
                card.textColor = if (dark) 0xFFB0B0B0.toInt() else 0xFF000000.toInt()
                // the old "sources" button did nothing (its action was lost): not shown
                card.settingsIcon = if (newsPage) (if (dark) R.drawable.outline_settings_dark_24 else R.drawable.outline_settings_black_24)
                    else (if (dark) R.drawable.outline_settings_dark_20 else R.drawable.outline_settings_black_20)
                card.onSettings = { itemListener?.openNewsSettings() }
            }
        }
    }

    /** No favicon: a red folder image for folders, otherwise the shortcut's letter on [back]. */
    private fun tileFallback(tile: QuickTileView, item: QuickItem, back: Int) {
        if (item.isFolder) tile.iconImage(DbBookQuick.iconRes(-65536)) else tile.iconLetter(item.title, darkState, back)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val context = parent.context
        if (context == null) {
            throw IllegalStateException("no view holder for view type")
        }
        if (viewType <= TILES_ROW_TYPE) {
            val row = QuickTilesRow(context)
            row.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, (TILES_ROW_TYPE - viewType).coerceAtLeast(1))
            val holder = QuickHolder(row)
            holder.tileMode = viewType
            holder.tilesRow = row
            return holder
        }
        if (recentMode) {
            // a recent search (search panel)
            val row = QuickSearchRow(context)
            row.minimumHeight = MainApp.dp56
            row.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            val holder = QuickHolder(row)
            holder.tileMode = viewType
            holder.searchRow = row
            return holder
        }
        if (viewType >= 9 && darkState && listMode == 0) {
            // the start page's spacer with the home strip
            val header = QuickHomeHeader(context)
            header.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, headerHeight)
            val holder = QuickHolder(header)
            holder.tileMode = viewType
            holder.homeHeader = header
            return holder
        }
        if (viewType >= 9) {
            val imageView = ImageView(context)
            imageView.setScaleType(ScaleType.CENTER_INSIDE)
            imageView.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, headerHeight)
            val quickHolder = QuickHolder(imageView)
            quickHolder.tileMode = viewType
            return quickHolder
        }
        if (viewType == 2) {
            val view = View(context)
            view.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, 1)
            val quickHolder = QuickHolder(view)
            quickHolder.tileMode = viewType
            return quickHolder
        }
        if (viewType == 3 || viewType == 4 || viewType == 5) {
            // notice rows: import button, news-start card, news header
            val card = QuickNoticeCard(context, viewType)
            val height = when (viewType) {
                3 -> MainApp.dp90
                4 -> dpToPx(context, 280.0f).toInt()
                else -> dpToPx(context, 144.0f).toInt()
            }
            card.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, height)
            val holder = QuickHolder(card)
            holder.tileMode = viewType
            holder.notice = card
            return holder
        }
        if (viewType == 6) {
            // the news loading notice; its bar is driven from QuickView through holder.z
            val card = QuickNoticeCard(context, 6)
            card.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, dpToPx(context, 168.0f).toInt())
            val holder = QuickHolder(card)
            holder.tileMode = viewType
            holder.notice = card
            holder.bar = card.bar
            return holder
        }
        if (viewType != 7) {
            if (viewType == 8) {
                val imageView = ImageView(context)
                imageView.setScaleType(ScaleType.CENTER_INSIDE)
                imageView.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MainApp.dp90)
                val quickHolder = QuickHolder(imageView)
                quickHolder.tileMode = viewType
                return quickHolder
            }
            // shortcut tiles: type 0 normal, type 1 compact (small icon on a disc)
            val tile = QuickTileView(context, viewType == 1)
            tile.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MainApp.dp90)
            val tileHolder = QuickHolder(tile)
            tileHolder.tileMode = viewType
            tileHolder.tile = tile
            return tileHolder
        }
        // a news article
        val card = QuickNewsCard(context)
        card.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val holder = QuickHolder(card)
        holder.tileMode = viewType
        holder.news = card
        holder.thumb = card.thumb
        holder.sourceIcon = card.sourceIcon
        return holder
    }

    fun backColor(): Int {
        val darkBars = ColorUtil.isDarkBars(darkState)
        val listMode = this.listMode
        if (darkBars) {
            if (listMode == 0) {
                return if (AppState.darkUi || BrowserSettings.darkHome.value) 0xFF000000.toInt() else -1
            }
            return if (AppState.darkUi || BrowserSettings.darkHome.value) 0xFF000000.toInt() else MainConst.HOME_BG_LIGHT
        }
        if (AppState.darkUi) {
            return if (listMode == 0) 0xFF212121.toInt() else 0xFF000000.toInt()
        }
        return MainConst.HOME_BG_LIGHT
    }

    companion object {
        /** View types at or below this are the tile row; the row's height in px is subtracted from it. */
        const val TILES_ROW_TYPE = -1000

        @JvmStatic
        fun bottomPad(): Int {
            if (ZtriSettings.quickUse.value || ZtwoSettings.quickDown.value) {
                return MainApp.dp48 shl 1
            }
            return 0
        }

        @JvmStatic
        fun holderOf(view: View?): QuickHolder? {
            if (view == null) return null
            val tag = view.tag ?: return null
            if ((tag !is QuickHolder)) return null
            return tag
        }

        @JvmStatic
        fun positionOf(view: View?): Int {
            val quickHolder: QuickHolder = holderOf(view) ?: return -1
            return quickHolder.pos
        }

        @JvmStatic
        fun newsEnabled(): Boolean {
            return ZtwoSettings.newsUse.value || ZtwoSettings.newsAllow.value
        }
    }
}
