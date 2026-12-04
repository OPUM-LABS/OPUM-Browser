package ch.opumlabs.opumbrowser.web

import android.content.Intent
import android.view.ActionMode
import android.view.Menu
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.highlight.HighlightJs
import ch.opumlabs.opumbrowser.highlight.HighlightPage
import ch.opumlabs.opumbrowser.highlight.HighlightSheet
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.highlight.Highlights

/*
 * Highlights in the browser (2026-12-04): "Highlight" in the text-selection menu keeps the selection, a page's passages
 * are marked when it has loaded, and a tap on a mark opens its sheet (colour, note, delete). The list screen hands a
 * passage over through [HighlightOpen] to open its page there.
 */

/** A passage the list screen chose, taken when the browser shows again ([takeHighlightOpen]). Main thread. */
internal object HighlightOpen {
    var url: String? = null
    var id: Long = -1L
}

/** Adds "Highlight" to a page's text-selection menu, after the other items. */
internal fun WebViewActivity.addHighlightItem(actionMode: ActionMode, menu: Menu, id: Int, order: Int) {
    if (onStartPage) return
    currentPage?.evaluateJavascript(HighlightJs.REMEMBER, null)
    menu.add(0, id, order, AppR.string.highlight).setOnMenuItemClickListener {
        highlightSelection()
        actionMode.finish()
        true
    }
}

/** Keeps the selected text of the open page as a passage. */
internal fun WebViewActivity.highlightSelection() {
    val page = currentPage ?: return
    val context = appContext ?: return
    val url = page.url
    if (url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) {
        showToast(context, AppR.string.not_supported_page)
        return
    }
    HighlightPage.saveSelection(context, page, url, page.title)
}

/** Marks the open page's passages (after it loaded); [focus] scrolls to one. */
internal fun WebViewActivity.showHighlights() {
    val page = currentPage ?: return
    val context = appContext ?: return
    val url = page.url
    if (onStartPage || url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) return
    Background.run(context) {
        // most pages have none: the page script runs only for those that do
        if (!Highlights.any(context, url)) return@run
        mainHandler?.post {
            if (currentPage !== page) return@post
            // the list's passage scrolls into view once, on the first page that has passages
            val focus = miscState.highlightFocus
            miscState.highlightFocus = -1L
            HighlightPage.show(context, page, url, focus = focus)
        }
    }
}

/** A tap on a mark of the open page ([BrowserJsInterface.onHighlightTap]). */
internal fun WebViewActivity.highlightTapped(id: String?) {
    val page = currentPage ?: return
    val context = appContext ?: return
    val url = page.url
    HighlightPage.tapped(context, id, url) { item ->
        if (isClosing || currentPage !== page) return@tapped
        HighlightSheet(this, item) { HighlightPage.show(context, page, url) }
    }
}

/** Opens the highlights list screen. */
fun WebViewActivity.openHighlightList() {
    val context = appContext ?: return
    startActivity(Intent(context, ch.opumlabs.opumbrowser.ui.lists.HighlightsActivity::class.java))
}

/** Opens the page the list screen chose and scrolls to the passage once it is marked. */
fun WebViewActivity.takeHighlightOpen(tries: Int = 0) {
    val url = HighlightOpen.url ?: return
    val handler = mainHandler ?: return
    if (currentPage == null || isClosing || !hasWindowFocus()) {
        if (tries < 30) handler.postDelayed({ takeHighlightOpen(tries + 1) }, 200L) else HighlightOpen.url = null
        return
    }
    HighlightOpen.url = null
    miscState.highlightFocus = HighlightOpen.id
    HighlightOpen.id = -1L
    openInCurrentPage(url, null)
}
