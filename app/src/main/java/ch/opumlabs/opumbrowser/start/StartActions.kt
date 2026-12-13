package ch.opumlabs.opumbrowser.start

import android.view.View
import ch.opumlabs.opumbrowser.quick.QuickItem

/**
 * What the start page asks of the browser around it (2026-12-03, start page rewrite): the few things it cannot do
 * itself. Main thread.
 */
interface StartActions {
    /** Opens [url] (a favourite, a bookmark or a tile). */
    fun openUrl(url: String)

    /** Opens the favourite [favourite] (a site; folders open their pop-up): its address in the browser, a server in SSH. */
    fun openFavourite(favourite: Favourite) =
        openUrl(ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl(null, favourite.path) ?: favourite.path)

    /** Opens the screen that adds a favourite. */
    fun addFavourite()

    /** Shows the start page's menu (⋮) at [anchor]. */
    fun showMenu(anchor: View)

    /** Opens workspace [number] (the chip at the top left). */
    fun openSpace(number: Int)

    /** Opens SSH mode. */
    fun openSsh()

    /** Opens the form for a new workspace. */
    fun newSpace()

    /** Opens the list of all bookmarks. */
    fun openAllBooks()

    /** Opens a saved read-later article in the reader. */
    fun openReadLater(id: Long)

    /** Opens the read-later list. */
    fun openReadLaterList()

    /** The watched-pages list (the page-changes tile's big view). */
    fun openPageWatchList()

    /** Opens the news settings. */
    fun openNewsSettings()

    /** Editing started or ended: the browser's bars step aside while it lasts. */
    fun editing(on: Boolean)

    /** Asks before deleting [count] favourites ([single] when it is one); [yes] deletes them. */
    fun confirmDelete(count: Int, single: Favourite?, yes: () -> Unit)

    /** Opens the editor of [favourite]; [saved] runs when it was changed. */
    fun editFavourite(favourite: Favourite, saved: () -> Unit)

    /** A touch of a pull down at the top of the page ([action] as in `MotionEvent`); true while it pulls. */
    fun pull(x: Float, y: Float, action: Int): Boolean

    /** Fetches the top stories; the result comes back through [StartNews.onList]. */
    fun loadNews()

    /** The news loader's progress now. */
    fun newsProgress(): Int

    /** A translation of news titles is running. */
    fun translating(): Boolean

    /** Translates the titles of [list] (the loader's list); the result comes back through [StartNews.onTranslated]. */
    fun translateNews(list: MutableList<QuickItem?>)

    /** Shows or hides the floating news button (the top stories' menu). */
    fun rssButton(on: Boolean)

    /** Opens a news article as the news settings say. */
    fun openArticle(item: QuickItem)

    /** The link menu of a news article ([longPress]: as a long press on a link). */
    fun articleMenu(item: QuickItem, longPress: Boolean)

    /** The page scrolled (the browser's up button may show or hide). */
    fun scrolled()

    /** The browser's bars that hide while the page scrolls (null: none to move). */
    fun barScroll(): ch.opumlabs.opumbrowser.ui.browser.BarScroll?
}
