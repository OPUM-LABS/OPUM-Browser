package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebNestView
import android.view.MotionEvent
import java.lang.Exception

/**
 * (2026-11-23, see filter/ScrollUnlock) Spots a page locked behind a dialog the web filter hid: two vertical swipes that hardly move the page ask the page script, and the user can unlock it. Held by [WebNestView.stuckScroll].
 */
class PageStuckScroll(private val view: WebNestView) {
    private var stuckDownX = 0f
    private var stuckDownY = 0f
    private var stuckDownScroll = 0
    private var stuckSwipes = 0
    /** The page address that was already checked, so a page is asked at most once. */
    private var stuckCheckedUrl: String? = null

    /** Counts clearly vertical swipes after which the page has hardly moved; the second one in a row asks the page. */
    fun trackStuckScroll(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stuckDownX = ev.x
                stuckDownY = ev.y
                stuckDownScroll = view.scrollY
            }
            MotionEvent.ACTION_UP -> {
                val dy = Math.abs(ev.y - stuckDownY)
                if (dy < MainApp.dp48 * 2 || dy < 2 * Math.abs(ev.x - stuckDownX)) return
                // a page that scrolls moves about as far as the finger; a locked one only shows the bars' small offset
                if (Math.abs(view.scrollY - stuckDownScroll) > dy / 3) { stuckSwipes = 0; return }
                stuckSwipes++
                val url = view.getUrl()
                if (stuckSwipes >= 2 && url != null && url != stuckCheckedUrl) {
                    stuckCheckedUrl = url
                    checkScrollLock()
                }
            }
        }
    }

    /** Asks the page script whether it is locked behind a dialog the web filter hid; tells the listener if so. */
    private fun checkScrollLock() {
        try {
            view.evaluateJavascript("(window.__opumScrollCheck ? window.__opumScrollCheck() : null)") { result ->
                if (result != null && result.contains("\"stuck\":true")) view.viewListener?.onScrollStuck(view)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebNestView.checkScrollLock", e)
        }
    }

    /** Lifts the page's scroll lock (the user's "Unlock scrolling"). */
    fun unlockScroll() {
        try {
            view.evaluateJavascript("(window.__opumUnlock ? window.__opumUnlock() : false)", null)
        } catch (e: Exception) {
            AppLog.skipped("WebNestView.unlockScroll", e)
        }
    }
}
