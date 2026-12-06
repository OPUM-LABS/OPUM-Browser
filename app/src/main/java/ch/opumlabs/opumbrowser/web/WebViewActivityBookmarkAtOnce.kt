package ch.opumlabs.opumbrowser.web

import android.content.ContentValues
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainUtil.notifyBookUpdate
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.view.MySnackbar

// "Bookmark at once" (action 82, 2026-12-06): the page goes into the bookmarks' top folder of the workspace without the
// dialog; a snackbar offers Edit (the usual dialog, which updates the same bookmark) and Undo.

/** Bookmarks the open page at once, or says it is bookmarked already. */
fun WebViewActivity.bookmarkAtOnce() {
    val page = currentPage ?: return
    val context = appContext ?: return
    val url = currentPageUrl(true)
    if (url.isNullOrEmpty() || onStartPage) {
        showToast(context, AppR.string.not_supported_page)
        return
    }
    if (pageState.barsTinted) {
        showBookmarkSnackbar(url, added = false)
        return
    }
    val title = pageTitleOf(page, url)
    val favicon = page.favicon
    Background.run(context) {
        val icon = if (ImageUtil.isBitmapOk(favicon)) favicon else ImageUtil.siteIcon(context, url)
        val values = ContentValues()
        values.put("_isdir", 0 as Int?)
        values.put("_path", url)
        values.put("_time", System.currentTimeMillis())
        DbBookWeb.editItem(context, arrayOf("_icon", "_id"), arrayOf(Workspaces.sharedKey(), url), values, "/", url, title, icon)
        mainHandler?.post {
            if (isClosing) return@post
            if (currentPageUrl(true) == url) pageBars.tintBars(true)
            notifyBookUpdate(context, false)
            showBookmarkSnackbar(url, added = true)
        }
    }
}

/** "Added to bookmarks" with Edit and Undo, or "Already in bookmarks" with Edit. */
private fun WebViewActivity.showBookmarkSnackbar(url: String, added: Boolean) {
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
        if (added) AppR.string.bookmark_added else AppR.string.bookmark_already,
        AppR.string.edit,
        if (added) AppR.string.undo_action else 0,
        object : MySnackbar.SnackbarListener {
            override fun onFirst() = showBookmarkEditDialog()
            override fun onSecond() {
                Background.run(context) {
                    val id = DbBookWeb.idByPath(context, url)
                    if (id > 0) DbBookWeb.deleteById(context, id)
                    mainHandler?.post {
                        if (currentPageUrl(true) == url) pageBars.tintBars(false)
                        notifyBookUpdate(context, false)
                    }
                }
            }
            override fun onDismissed() {}
            override fun onDismiss() {
                if (dialogsState.snackbar === bar) dialogsState.snackbar = null
            }
        })
}
