package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.start.StartTrail

// A tab's own history (2026-12-25): every page the tab went through, to jump along (ui/browser/TabTrailSheet.kt).
//
// It has three layers. With "keep pages" on (the default) each page opened is a WebView of its own, kept in the tab's
// frame ([WebNestFrame.pageItems]); each WebView has a history (pages that change their address, forms); and start pages
// sit between the entries ([StartTrail]). The list shows them as one line, in the order Back and Forward walk it.

/** One stop of a tab's history. */
data class TrailStop(
    /** The kept page it belongs to (0 without kept pages). */
    val pageIndex: Int,
    /** Where in that page's own history; null: a page not loaded now, it comes back as it was left. */
    val place: StartTrail.Place?,
    val url: String,
    val title: String?,
    /** The page shown now. */
    val current: Boolean,
) {
    val isStart: Boolean get() = url == START_URL
}

/** The open tab's history, oldest first (in a split screen: of the half in use). */
fun WebViewActivity.tabTrail(): List<TrailStop> {
    val page = currentPage ?: return emptyList()
    val frame = tabsState.currentFrame
    val items = if (ZtwoSettings.addPage.value) frame?.pageItems else null
    if (frame == null || items.isNullOrEmpty()) return page.stops(0, true)
    val now = frame.currentPageIndex
    val list = ArrayList<TrailStop>()
    for ((index, item) in items.withIndex()) {
        val view = if (index == now) page else item?.webNestView
        if (view != null && (index == now || view.loaded)) {
            list += view.stops(index, index == now, passed = index < now)
        } else {
            val url = view?.pageUrl ?: item?.pageUrl ?: item?.url
            if (!url.isNullOrEmpty()) list += TrailStop(index, null, url, titleOf(view?.title ?: item?.title, url), false)
        }
    }
    return list
}

/** The page is there, not only its address (released to save memory, or a tab not opened since the start). */
private val WebNestView.loaded: Boolean get() = !blank.blankPending && blank.blankPageUrl.isNullOrEmpty()

/** This page's stops; [passed]: the tab went on to another page, so what lay ahead when it left is a dead end, left out. */
private fun WebNestView.stops(pageIndex: Int, front: Boolean, passed: Boolean = false): List<TrailStop> {
    val history = try { copyBackForwardList() } catch (_: Exception) { null }
    val size = history?.size ?: 0
    val index = if (size == 0) -1 else history?.currentIndex ?: -1
    val now = trail.placeNow(index)
    val list = ArrayList<TrailStop>()
    val places = trail.places(index, size)
    for (place in if (passed) places.take(places.indexOf(now) + 1) else places) {
        val here = front && place == now
        if (place.start) {
            list += TrailStop(pageIndex, place, START_URL, null, here)
            continue
        }
        val item = history?.getItemAtIndex(place.at)
        val url = displayUrl(item?.url)
        if (url.isNullOrEmpty() || url == "about:blank" && !here) continue
        list += TrailStop(pageIndex, place, url, titleOf(item?.title, url), here)
    }
    if (list.none { it.current } && front) {
        // nothing loaded yet: the address on its way
        val url = pageUrl
        if (!url.isNullOrEmpty()) list += TrailStop(pageIndex, null, url, titleOf(title, url), true)
    }
    return list
}

/** A title worth showing: not empty, not the address again (WebView gives that until the page has one). */
internal fun titleOf(title: String?, url: String): String? =
    title?.trim()?.takeIf { it.isNotEmpty() && it != url && !url.endsWith("://$it") && !url.endsWith("://$it/") }

/** The titles the browser's history knows for [urls] (pages not loaded now). Not on the main thread. */
fun titlesFromHistory(context: android.content.Context, urls: Collection<String>): Map<String, String> {
    val found = HashMap<String, String>()
    for (url in urls.distinct()) {
        try {
            DbUtil.query(
                DbBookHistory.get(context).writableDatabase, "DbBookHistory_table", arrayOf("_title"),
                "_secret=? AND _path=?", arrayOf(Workspaces.dataKey(), url), null,
            )?.use { if (it.moveToFirst()) titleOf(it.getString(0), url)?.let { title -> found[url] = title } }
        } catch (e: Exception) {
            AppLog.skipped("TabTrail.titlesFromHistory", e)
        }
    }
    return found
}

/** Goes straight to [stop] in the open tab, however many steps away; Back and Forward go on from there. */
fun WebViewActivity.jumpInTab(stop: TrailStop) {
    if (stop.current || tabsState.goBackPageBusy || tabsState.startGoForwardBusy || isClosing) return
    val frame = tabsState.currentFrame ?: return
    if (frame.backAnim != null || tabsState.tabSwipeState != 0 || tabsState.pageSwipeState != 0) return
    closeReaderFirst()
    tabsState.goBackPageJob = startJob {
        tabsState.lastPageNoticeShown = false
        pageButtons.resetScrollNavis(true, true)
        val from = frame.currentPageIndex
        if (ZtwoSettings.addPage.value && stop.pageIndex != from) {
            if (frame.pageItemAt(stop.pageIndex) == null) return@startJob
            if (startPageChange(4, stop.pageIndex < from, null, stop.pageIndex)) finishPageChangeSteps(null)
        }
        stop.place?.let { currentPage?.jumpTo(it) }
    }
}
