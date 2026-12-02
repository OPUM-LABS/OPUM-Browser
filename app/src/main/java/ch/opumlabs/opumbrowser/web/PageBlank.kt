package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabState.Companion.stateById
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.db.book.DbTabState.StateItem
import ch.opumlabs.opumbrowser.db.book.DbTabState

/**
 * A tab restored as a blank placeholder: its saved state is loaded from the database the first time the tab is shown. Held by [WebNestView.blank].
 */
class PageBlank(private val view: WebNestView) {
    var blankPending: Boolean = false
    var blankId: Long = 0
    var blankUrl: String? = null
    var blankPageUrl: String? = null
    var blankState: StateItem? = null

    fun restoreBlankTask(): Runnable {
        fun restoreBlank() {
            val stateItem = blankState
            blankState = null
            view.restoreState(blankUrl, stateItem)
            blankPending = false
            blankUrl = null
        }
        return Runnable {
            blankState = DbTabState.stateById(view.context, blankId)
            val handler = view.uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { restoreBlank() }
        }
    }
}
