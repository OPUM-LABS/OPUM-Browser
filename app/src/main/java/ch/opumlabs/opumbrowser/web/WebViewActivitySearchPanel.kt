package ch.opumlabs.opumbrowser.web

import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.ui.geometry.Rect
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.glide.ImageCache
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.main.FileNames.copyText
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SuggestOrder
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.search.BrowserSearchSource
import ch.opumlabs.opumbrowser.search.SearchItem
import ch.opumlabs.opumbrowser.search.SearchPanel
import ch.opumlabs.opumbrowser.search.SearchPanelModel
import ch.opumlabs.opumbrowser.search.SearchSuggestions
import ch.opumlabs.opumbrowser.search.SiteSearch
import ch.opumlabs.opumbrowser.search.SuggestSettings
import ch.opumlabs.opumbrowser.ui.browser.OverlayParams
import ch.opumlabs.opumbrowser.ui.lists.QuickAddActivity
import ch.opumlabs.opumbrowser.ui.lists.SearchEngineListActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

// The search panel over the page while the address is edited (2026-12-03, search panel rewrite, stage 4): created
// once with the browser's views ([addSearchPanel]), shown and hidden with the address edit ([showSearchPanel]).

/** Creates the panel (hidden) over the page. */
internal fun WebViewActivity.addSearchPanel() {
    if (quickState.searchPanel != null || webCoord == null) return
    val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    val model = SearchPanelModel(BrowserSearchSource(this), scope, Dispatchers.IO)
    val panel = SearchPanel(this, model, BrowserSearchActions(this))
    panel.visibility = View.GONE
    quickState.searchPanel = panel
    floatingState.overlays?.addCoordView(panel, OverlayParams(MATCH_PARENT, MATCH_PARENT))
}

/** Shows the panel as the address edit starts ([on]), or hides it as the edit ends. */
internal fun WebViewActivity.showSearchPanel(on: Boolean) {
    val panel = quickState.searchPanel ?: return
    val model = panel.model
    if (!on) {
        panel.dismissMenu()
        dialogsState.editAuto?.setTypedListener(null)
        model.end()
        panel.visibility = View.GONE
        return
    }
    val reversed = !isSingleBarMode()
    model.dark = onStartPage
    model.plus = ZtriSettings.quickPlus.value
    model.columns = searchColumns(isLandscapeScreen())
    model.hasClip = MainUtil.hasClipboard(appContext)
    model.clipText = null
    dialogsState.editAuto?.setTypedListener { searchTyped(it) }
    if (panel.visibility != View.VISIBLE) {
        model.begin(ZtriSettings.qckSchType.value, suggestSettings(reversed))
        panel.visibility = View.VISIBLE
        lookForSiteSearch()
    } else {
        // shown already (a second start of the same edit): the shortcuts are read again
        model.reversed = reversed
        model.loadShortcuts()
    }
}

/** The text in the address field changed. */
internal fun WebViewActivity.searchTyped(text: String?) {
    val panel = quickState.searchPanel ?: return
    if (!quickState.editingAddress) return
    // no suggestions at all: the shortcuts stay (a site's own search is still offered)
    if (BrowserSettings.sugEngine.value == 0 && BrowserSettings.sugType.value == 0 && !BrowserSettings.siteSearch.value) return
    panel.model.search(text.orEmpty())
}

/** The lists to suggest from (history, bookmarks, favourites) were read. */
internal fun WebViewActivity.searchListsLoaded(history: List<SearchItem?>?, bookmarks: List<SearchItem?>?, favourites: List<SearchItem?>?) {
    val panel = quickState.searchPanel ?: return
    panel.model.setLists(SearchSuggestions.Lists(history?.filterNotNull(), bookmarks?.filterNotNull(), favourites?.filterNotNull()))
}

/** The shortcuts (favourites, recent searches) changed elsewhere: the panel reads them again. */
internal fun WebViewActivity.searchShortcutsChanged() {
    quickState.searchPanel?.model?.loadShortcuts()
}

/** Text was copied while the address is edited: the panel offers it. */
internal fun WebViewActivity.searchClipCopied(text: String?) {
    val model = quickState.searchPanel?.model ?: return
    if (text.isNullOrEmpty()) return
    model.clipText = text
    model.hasClip = true
}

private fun WebViewActivity.suggestSettings(reversed: Boolean) = SuggestSettings(
    order = SuggestOrder.current(),
    reversed = reversed,
    korean = MainUtil.isKoreanLocale(),
    findInPage = START_URL != pageState.pageUrl,
    engine = BrowserSettings.sugEngine.value != 0,
    siteSearch = siteSearchUrl()?.let { SiteSearch.cached(it) },
    label = { source ->
        getString(
            when (source) {
                SearchSuggestions.HISTORY -> R.string.history
                SearchSuggestions.BOOKMARKS -> R.string.bookmark
                else -> R.string.quick_access
            },
        )
    },
)

/** Favourites per row in the panel ([ZtriSettings.quickPort] / [ZtriSettings.quickLand], 5 when unset). */
internal fun searchColumns(landscape: Boolean): Int {
    var port = ZtriSettings.quickPort.value
    if (port == 0) {
        ZtriSettings.editLocal { set(ZtriSettings.quickPort, 5) }
        port = 5
    }
    var land = ZtriSettings.quickLand.value
    if (land == 0) {
        ZtriSettings.editLocal { set(ZtriSettings.quickLand, 5) }
        land = 5
    }
    val columns = if (landscape) land else port
    return if (columns == 0) 5 else columns
}

/** The page whose own search is offered ("search on this site"), or null: on the start page, or when it is switched off. */
private fun WebViewActivity.siteSearchUrl(): String? =
    pageState.pageUrl?.takeIf { BrowserSettings.siteSearch.value && it != START_URL && !onStartPage }

/** Looks for the open site's own search (once per site and app run); the panel offers it when it is found. */
private fun WebViewActivity.lookForSiteSearch() {
    val url = siteSearchUrl() ?: return
    // the open site's icon for the row, kept by host (the web view hands it out on the main thread only)
    val host = UrlUtil.shortHostOf(url)
    if (ImageUtil.cachedIcon(host) == null) ImageUtil.cacheIcon(host, currentPage?.favicon)
    SiteSearch.detect(appContext, currentPage, url) { found ->
        // the edit may have ended, or another page opened, meanwhile
        if (found != null && quickState.editingAddress && pageState.pageUrl == url) quickState.searchPanel?.model?.setSiteSearch(found)
    }
}

/** What the panel's taps do. */
private class BrowserSearchActions(private val wa: WebViewActivity) : SearchPanel.Actions {
    /** The address edit ends (the bar leaves edit mode). */
    private fun leaveEdit() {
        wa.pageState.addressEditStarted = false
        wa.pageBars.setAddressEditing(false)
    }

    override fun openSite(path: String) {
        val url = UrlExtract.normalizeUrl(null, path)
        if (wa.currentPage == null) return
        leaveEdit()
        if (url.isNullOrEmpty()) return
        if (hasZtwoFlag(8)) wa.addTabPlain(null, url, true, null) else wa.openInCurrentPage(url, null)
    }

    override fun addFavourite() {
        if (wa.currentPage == null) return
        leaveEdit()
        val intent = Intent(wa.appContext, QuickAddActivity::class.java)
        if (!wa.onStartPage) {
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(wa.currentPageUrl(false))
            intent.putExtra("EXTRA_PATH", checkedUrl)
            intent.putExtra("EXTRA_NAME", wa.pageTitleOf(wa.currentPage, checkedUrl))
        }
        wa.launchExternalForResult(intent, RequestCode.QUICK_ADD)
    }

    override fun openFolder(path: String, anchor: Rect) {
        if (wa.currentPage == null) return
        wa.openFavouritesFolder(path, anchor)
    }

    override fun edit(path: String) {
        if (wa.currentPage == null) return
        wa.openFavouritesEditor(path)
    }

    override fun openRecent(item: SearchItem) = wa.onSearchItemClick(item)

    override fun copyRecent(item: SearchItem) {
        val title = item.title
        if (title.isNullOrEmpty()) {
            showToast(wa, R.string.empty)
            return
        }
        copyText(wa, R.string.copied_clipboard, "Copied text", title)
        wa.searchClipCopied(title)
    }

    override fun deleteRecent(item: SearchItem) {
        wa.quickState.searchPanel?.model?.deleteRecent(item)
    }

    override fun fillRecent(item: SearchItem) {
        val path = item.path
        if (!path.isNullOrEmpty()) fillText(path)
        else if (!item.title.isNullOrEmpty()) fillText("${item.title} ")
    }

    override fun openSuggestion(item: SearchItem) = wa.onSearchItemClick(item)

    override fun fillText(text: String) {
        val field = wa.dialogsState.editAuto ?: return
        field.setTextAt(text.length, text)
    }

    override fun openText(text: String) = wa.finishAddressEdit(text)

    override fun copySuggestion(item: SearchItem) {
        val path = item.path
        val copied = if (path.isNullOrEmpty()) item.title else path
        if (copied.isNullOrEmpty()) return
        copyText(wa, R.string.copied_clipboard, if (path.isNullOrEmpty()) "Copied text" else "Copied URL", copied)
        wa.searchClipCopied(copied)
    }

    override fun endEdit() = leaveEdit()

    override fun addSiteEngine() {
        val found = wa.pageState.pageUrl?.let { SiteSearch.cached(it) } ?: return
        val template = SiteSearch.engineTemplate(found.template) ?: return
        leaveEdit()
        val intent = Intent(wa, SearchEngineListActivity::class.java)
            .putExtra(SearchEngineListActivity.EXTRA_NAME, found.label)
            .putExtra(SearchEngineListActivity.EXTRA_URL, template)
            .putExtra(SearchEngineListActivity.EXTRA_ICON_HOST, wa.pageState.pageUrl?.let { UrlUtil.shortHostOf(it) })
        wa.startActivity(intent)
    }

    override fun icon(item: SearchItem): Bitmap? {
        // "search on this site": the icon of the open site (the search itself may run on another host)
        if (item.itemKind == SearchSuggestions.SITE) {
            val page = wa.pageState.pageUrl ?: return null
            return ImageUtil.cachedIcon(UrlUtil.shortHostOf(page))?.takeIf { ImageUtil.isBitmapOk(it) }
        }
        val path = item.path
        val type = item.type
        if (path.isNullOrEmpty() || type == 37) return null
        // a favourite with its own colour shows its letter
        if (type == 32 && item.letterColor != 0 && item.letterColor != MainConst.ICON_LIGHT) return null
        // a site the engine suggests gets its favicon like a history entry
        val listType = if (type == 0) ListKind.HISTORY else type
        val byHost = listType == ListKind.HISTORY || listType == ListKind.TAB_BAR
        val cached = if (byHost) ImageUtil.cachedIcon(UrlUtil.shortHostOf(path)) else ImageCache.get(ImageCache.key(2, path))
        if (ImageUtil.isBitmapOk(cached)) return cached
        val loaded = try {
            ImageUtil.loadAlbumThumb(listType, item.id, wa.appContext, path)
        } catch (_: Exception) {
            null
        } ?: return null
        if (byHost) ImageUtil.cacheIcon(UrlUtil.shortHostOf(path), loaded) else ImageCache.put(ImageCache.key(2, path), loaded)
        return loaded
    }
}
