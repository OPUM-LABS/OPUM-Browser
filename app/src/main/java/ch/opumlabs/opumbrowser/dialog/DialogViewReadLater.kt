package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.readlater.ReadLater

/*
 * Read later inside the reader: a saved article opens from its stored text (no page, so offline too), its reading
 * position is kept on close and restored on the next open, and reading to the end marks it read. The reader's more
 * menu saves the open article (or removes it again).
 */

/** Builds the reader from the stored article when there is one; false when the reader reads the page as usual. */
internal fun DialogViewRead.startStoredArticle(): Boolean {
    val stored = storedArticle ?: return false
    val task = readTask ?: return false
    showCoverProgress()
    task.startLoadArticle(stored)
    return true
}

/** Scrolls a saved article back to where reading stopped, once, when its page has laid out (it may still be hidden). */
internal fun DialogViewRead.restoreReadLaterPosition(tries: Int = 0) {
    if (readLaterId < 0 || readLaterRestored) return
    val percent = readLaterStart
    if (percent <= 0 || percent >= ch.opumlabs.opumbrowser.readlater.ReadLaterText.READ_AT) return
    val page = this.page ?: return
    page.postDelayed({
        if (!alive || readLaterRestored) return@postDelayed
        val room = scrollRoom(page)
        if (room <= 0 || page.height == 0) {
            // not laid out yet: try again for a few seconds
            if (tries < 25) restoreReadLaterPosition(tries + 1)
            return@postDelayed
        }
        readLaterRestored = true
        page.scrollTo(0, room * percent / 100)
    }, if (tries == 0) 300L else 200L)
}

/** How far the reader page can scroll, in pixels (its content height is in CSS pixels). */
private fun scrollRoom(page: android.webkit.WebView): Int =
    (page.contentHeight * page.resources.displayMetrics.density).toInt() - page.height

/** Keeps how far a saved article was read (reaching the end marks it read). Called while the reader closes. */
internal fun DialogViewRead.saveReadLaterPosition() {
    val id = readLaterId
    val page = this.page
    val context = ctx?.applicationContext
    if (id < 0 || page == null || context == null || !readOpened) return
    val room = scrollRoom(page)
    val percent = if (room <= 0) 100 else (page.scrollY * 100L / room).toInt()
    runInBackground { ReadLater.setProgress(context, id, percent) }
}

/** Looks up whether the open page is saved, for the more menu's tick. */
internal fun DialogViewRead.checkReadLater() {
    val context = ctx?.applicationContext ?: return
    val url = pageUrl ?: return
    if (readLaterId >= 0) {
        readLaterSaved = true
        return
    }
    runInBackground {
        val saved = ReadLater.find(context, url) != null
        uiHandler?.post { readLaterSaved = saved }
    }
}

/** The more menu's "Read later": saves the open article, or removes it when it is saved already. */
internal fun DialogViewRead.toggleReadLater() {
    val context = ctx?.applicationContext ?: return
    val url = pageUrl ?: return
    val article = storedArticle ?: lastExtract
    val title = article?.title?.takeIf { it.isNotBlank() } ?: pageTitle
    val wasSaved = readLaterSaved
    runInBackground {
        val message = if (wasSaved) {
            ReadLater.find(context, url)?.let { ReadLater.remove(context, it.id) }
            AppR.string.read_later_removed
        } else {
            ReadLater.add(context, url, title, article)
            AppR.string.read_later_saved
        }
        uiHandler?.post {
            readLaterSaved = !wasSaved
            if (wasSaved && readLaterId >= 0) readLaterId = -1
            showToast(context, message)
        }
    }
}
