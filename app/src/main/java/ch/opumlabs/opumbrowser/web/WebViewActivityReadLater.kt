package ch.opumlabs.opumbrowser.web

import android.content.Intent
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.readlater.ReadLater
import ch.opumlabs.opumbrowser.view.MySnackbar

/*
 * Read later in the browser: the menu action keeps the open page's article as reader text ([saveForLater]); a saved
 * article opens in the reader from that text, offline too ([openReadLater]). The list screen and the start-page tile
 * hand an entry over through [ReadLaterOpen].
 */

/** An entry the list screen chose, taken when the browser shows again ([takeReadLaterOpen]). Main thread. */
internal object ReadLaterOpen {
    /** The entry to open in the reader. */
    var id: Long = -1L
    /** Or an address to open as a page. */
    var url: String? = null
}

/** Saves the open page to read later (its article as reader text when one is found), with a snackbar. */
fun WebViewActivity.saveForLater() {
    val page = currentPage ?: return
    val url = page.url
    val context = appContext ?: return
    if (url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) {
        showToast(context, AppR.string.invalid_url)
        return
    }
    val title = page.title
    ReaderExtract.run(page, url) { found ->
        Background.run(context) {
            val saved = ReadLater.find(context, url)
            val id = saved?.id ?: ReadLater.add(context, url, found?.title?.takeIf { it.isNotBlank() } ?: title, found)
            mainHandler?.post { showReadLaterSnackbar(id, saved != null) }
        }
    }
}

/** "Saved for later" with "Open list"; when the page was saved already, also "Remove". */
private fun WebViewActivity.showReadLaterSnackbar(id: Long, already: Boolean) {
    if (isClosing || webCoord == null) return
    val context = appContext ?: return
    pageButtons.updateUpButton(false)
    closeAllSnackbars()
    val bar = MySnackbar(this)
    dialogsState.snackbar = bar
    bar.setAppBarView(barsState.barScroll)
    bar.snackType = 5
    bar.show(
        webCoord,
        if (already) AppR.string.read_later_already else AppR.string.read_later_saved,
        AppR.string.read_later_open,
        if (already && id >= 0) AppR.string.read_later_remove else 0,
        object : MySnackbar.SnackbarListener {
            override fun onFirst() = openReadLaterList()
            override fun onSecond() {
                Background.run(context) { ReadLater.remove(context, id) }
                showToast(context, AppR.string.read_later_removed)
            }
            override fun onDismissed() {}
            override fun onDismiss() {
                if (dialogsState.snackbar === bar) dialogsState.snackbar = null
            }
        })
}

/** Opens the read-later list screen. */
fun WebViewActivity.openReadLaterList() {
    val context = appContext ?: return
    startActivity(Intent(context, ch.opumlabs.opumbrowser.ui.lists.ReadLaterActivity::class.java))
}

/** Opens a saved article in the reader from its stored text; one saved as an address only opens as a page. */
fun WebViewActivity.openReadLater(id: Long) {
    val context = appContext ?: return
    Background.run(context) {
        val item = ReadLater.item(context, id)
        val article = if (item?.stored == true) ReadLater.article(context, id) else null
        mainHandler?.post {
            if (isClosing) return@post
            when {
                item == null -> showToast(context, AppR.string.read_later_failed)
                article == null -> {
                    // saved as an address only (offline, or the article was not found): the page opens, and its
                    // text is fetched again for next time
                    openInCurrentPage(item.url, null)
                    ch.opumlabs.opumbrowser.readlater.ReadLaterFetch.save(context, item.url, item.title)
                }
                else -> {
                    closeAllSnackbars()
                    showViewReadDialog(this, item.url, item.title, stored = article, readLaterId = item.id, readLaterStart = item.progress)
                }
            }
        }
    }
}

/** Opens what the list screen chose, once the browser has a page again. */
fun WebViewActivity.takeReadLaterOpen(tries: Int = 0) {
    val id = ReadLaterOpen.id
    val url = ReadLaterOpen.url
    if (id < 0 && url == null) return
    val handler = mainHandler ?: return
    if (currentPage == null || isClosing || !hasWindowFocus()) {
        // behind the app lock: the next resume asks again
        if (isPaused && tries > 0) return
        if (tries < 30) handler.postDelayed({ takeReadLaterOpen(tries + 1) }, 200L) else { ReadLaterOpen.id = -1L; ReadLaterOpen.url = null }
        return
    }
    ReadLaterOpen.id = -1L
    ReadLaterOpen.url = null
    if (url != null) openInCurrentPage(url, null) else openReadLater(id)
}
