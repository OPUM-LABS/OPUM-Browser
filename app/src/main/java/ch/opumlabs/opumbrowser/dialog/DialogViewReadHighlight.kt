package ch.opumlabs.opumbrowser.dialog

import android.view.ActionMode
import android.view.Menu
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.highlight.HighlightJs
import ch.opumlabs.opumbrowser.highlight.HighlightPage
import ch.opumlabs.opumbrowser.highlight.HighlightSheet

/*
 * Highlights in the reader (2026-12-04): the same passages as on the page (kept by the article's address), marked
 * when the article has loaded; "Highlight" in the selection menu keeps a new one, a tap on a mark opens its sheet.
 */

/** Adds "Highlight" to the reader's text-selection menu. */
internal fun DialogViewRead.addHighlightItem(actionMode: ActionMode, menu: Menu, id: Int, order: Int) {
    page?.evaluateJavascript(HighlightJs.REMEMBER, null)
    menu.add(0, id, order, AppR.string.highlight).setOnMenuItemClickListener {
        val context = ctx
        val page = this.page
        if (context != null && page != null) HighlightPage.saveSelection(context, page, pageUrl, pageTitle, reader = true) { markPageBelow() }
        actionMode.finish()
        true
    }
}

/** Marks the article's passages once it has loaded. */
internal fun DialogViewRead.showHighlights() {
    val context = ctx ?: return
    val page = this.page ?: return
    HighlightPage.show(context, page, pageUrl, reader = true)
}

/** A tap on a mark in the reader ([ReadJsInterface.onHighlightTap]). */
internal fun DialogViewRead.highlightTapped(id: String?) {
    val context = ctx ?: return
    HighlightPage.tapped(context, id, pageUrl) { item ->
        if (!alive) return@tapped
        HighlightSheet(context, item) { showHighlights(); markPageBelow() }
    }
}

/** Marks the browser page under the reader again, so a passage kept or changed here shows there too. */
private fun DialogViewRead.markPageBelow() {
    val context = ctx ?: return
    val web = readListener?.currentWeb() ?: return
    HighlightPage.show(context, web, pageUrl)
}
