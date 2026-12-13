package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickSubItem
import android.view.View
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem
import ch.opumlabs.opumbrowser.dialog.DialogQuickEdit
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.start.StartActions
import ch.opumlabs.opumbrowser.view.MyRoundImage

/** What the native start page asks of the browser (2026-12-03, start page rewrite). */
class BrowserStartActions(private val wa: WebViewActivity) : StartActions {
    private val quick get() = BrowserStartCommands(wa)

    override fun openUrl(url: String) = quick.openSearchSource(0, url)

    override fun addFavourite() = quick.openSearchSource(1, null)

    override fun showMenu(anchor: View) = quick.showSettingsMenu(anchor)

    override fun openSpace(number: Int) = WorkspaceSwitch.open(wa, number)

    override fun openSsh() = wa.openSsh(null)

    override fun newSpace() = ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.show(wa, adding = true)

    override fun openAllBooks() {
        if (!wa.isBusy()) wa.runMenuItem(null, 29)
    }

    override fun openReadLater(id: Long) {
        if (!wa.isBusy()) wa.openReadLater(id)
    }

    override fun openReadLaterList() = wa.openReadLaterList()

    override fun openPageWatchList() = wa.openPageWatchList()

    override fun openNewsSettings() = quick.openNewsSettings()

    override fun pull(x: Float, y: Float, action: Int): Boolean {
        val listener = wa.currentPage?.viewListener ?: return false
        return listener.canPull() && listener.onPull(x, y, action)
    }

    override fun loadNews() = quick.loadNews()

    override fun newsProgress(): Int = quick.newsListType()

    override fun translating(): Boolean = quick.hasTransNews()

    override fun translateNews(list: MutableList<QuickItem?>) = quick.translateNews(list)

    override fun rssButton(on: Boolean) {
        if (wa.webCoord == null) return
        if (on) quick.addRssButton()
        wa.pageButtons.updateRssButton(on)
    }

    override fun openArticle(item: QuickItem) = quick.openNewsItem(item)

    override fun articleMenu(item: QuickItem, longPress: Boolean) = quick.showLinkDialog(item, longPress)

    override fun barScroll() = wa.barsState.barScroll

    override fun scrolled() {
        if (wa.onStartPage) wa.pageButtons.updateUpButton(true)
    }

    override fun editing(on: Boolean) {
        if (wa.webCoord == null) return
        wa.pageBars.setBarsDisabled(BarsLock.QUICK_EDIT, on)
        if (on) wa.pageButtons.updateRssButton(false)
    }

    override fun confirmDelete(count: Int, single: Favourite?, yes: () -> Unit) {
        if (wa.isClosing || wa.isBusy() || wa.isAnyDialogOpen(overFavourites = true)) return
        wa.closeQuickDeleteDialog()
        // the header (icon and name, or "n items") as the old editor showed it
        val head = wa.pageQuick.quickDeleteListener(single?.let { quickItemOf(it) }, count)
        val dialog = DialogDeleteItem(wa, object : DialogDeleteItem.DelItemListener {
            override fun onDelete() {
                yes()
                wa.closeQuickDeleteDialog()
            }

            override fun bindHead(myRoundImage: MyRoundImage?, appCompatTextView: androidx.appcompat.widget.AppCompatTextView?) =
                head.bindHead(myRoundImage, appCompatTextView)
        })
        wa.dialogsState.quickDeleteDialog = dialog
        dialog.setOnDismissListener(wa.pageQuick.quickDeleteDialogDismiss())
    }

    override fun editFavourite(favourite: Favourite, saved: () -> Unit) {
        if (wa.isClosing || wa.isBusy() || wa.isAnyDialogOpen(overFavourites = true)) return
        wa.closeQuickEditDialog()
        val item = quickItemOf(favourite)
        val dialog = DialogQuickEdit(
            wa, favourite.folder, favourite.path, favourite.label, null, favourite.color, true,
            if (favourite.folder) item.subItems else null,
            object : DialogQuickEdit.QuickEditListener {
                override fun onSaved(path: String?, color: Int, order: Int, title: String?) {
                    wa.closeQuickEditDialog()
                    showToast(wa, R.string.changed)
                    saved()
                }

                override fun onSavedCustom(oldPath: String?, path: String?, title: String?, color: Int, quickSubItems: ArrayList<QuickSubItem?>?) {
                    wa.closeQuickEditDialog()
                    showToast(wa, R.string.changed)
                    saved()
                }
            },
            favourite.letterOnly,
        )
        wa.dialogsState.quickEditDialog = dialog
        dialog.setOnDismissListener(quickEditDialogDismissed(wa))
    }

    /** The old row type the dialogs take. */
    private fun quickItemOf(favourite: Favourite) = QuickItem().also {
        it.path = favourite.path
        it.label = favourite.label
        it.title = favourite.letter
        it.color = favourite.color
        it.isFolder = favourite.folder
        it.letterOnly = favourite.letterOnly
        it.subItems = ArrayList(favourite.folderIcons.map { icon ->
            QuickSubItem().also { sub ->
                sub.iconUrl = icon.path
                sub.letterText = icon.letter
                sub.color = icon.color
                sub.letterOnly = icon.letterOnly
            }
        })
    }
}
