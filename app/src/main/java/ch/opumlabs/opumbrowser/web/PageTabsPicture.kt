package ch.opumlabs.opumbrowser.web

import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.web.WebNestView

// Tab pictures: capturing the page under the bars and storing the picture for the tab overview.

/**
 * The shape (width / height) of the current page's overview picture: the page down to the bottom toolbar
 * ([pageVisibleBottom]); 0 when the page is not laid out. The tab overview gives its cards this shape on wide screens.
 */
fun PageTabs.pagePictureShape(): Float {
    with(wa) {
        // a split: the whole page area (both halves), as the pair card shows it; by what is on screen, since the overview
        // may have just taken the split apart while both halves still lie under it
        val page: android.view.View = pageLayout?.takeIf { it.split != null } ?: currentPage ?: return 0f
        if (page.width <= 0 || page.height <= 0) return 0f
        val at = IntArray(2)
        page.getLocationInWindow(at)
        val h = minOf(page.height, pageVisibleBottom().let { if (it == Int.MAX_VALUE) Int.MAX_VALUE else it - at[1] })
        return if (h > 0) page.width.toFloat() / h else 0f

    }
}

/** Where the page stops being visible (window pixels): the top of the bottom toolbar when it covers the page. */
fun PageTabs.pageVisibleBottom(): Int {
    with(wa) {
        val bar = barsState.bottomBarFrame ?: return Int.MAX_VALUE
        if (!bar.isShown || bar.height <= 0) return Int.MAX_VALUE
        val at = IntArray(2)
        bar.getLocationInWindow(at)
        return at[1]

    }
}

/** A browser bar as it looked when the tab overview opened: its picture and its place on the screen. [up]: it leaves upward. */
class BarPicture(val bitmap: android.graphics.Bitmap, val left: Int, val top: Int, val up: Boolean)

/**
 * Pictures for the opening tab overview, all of the same moment: the page between the bars, and with [bars] the bars
 * themselves, which the overview slides away while the page already shrinks into its card (owner, 2026-12-13: the real
 * bars slid away first and only then the overview began, a noticeable wait).
 */
fun PageTabs.copyForOverview(page: WebNestView, bars: Boolean, done: (android.graphics.Bitmap?, List<BarPicture>) -> Unit) {
    with(wa) {
        val shown = if (bars) listOfNotNull(barsState.topBarFrame?.let { it to true }, barsState.bottomBarFrame?.let { it to false })
            .filter { (bar, _) -> bar.isShown && bar.alpha > 0f && bar.height > 0 } else emptyList()
        val pictures = ArrayList<BarPicture>()
        var picture: android.graphics.Bitmap? = null
        var waiting = shown.size + 1
        fun arrived() { if (--waiting == 0) done(picture, pictures) }
        TabSnapshot.copyFromScreen(this, page, pageVisibleBottom()) { picture = it; arrived() }
        for ((bar, up) in shown) {
            val at = IntArray(2)
            bar.getLocationOnScreen(at)
            TabSnapshot.copyVisible(this, bar) { copy ->
                if (copy != null) pictures.add(BarPicture(copy, at[0].coerceAtLeast(0), at[1].coerceAtLeast(0), up))
                arrived()
            }
        }
    }
}

/**
 * The overview covers the browser: the real bars go away under it, so that they slide back in when it closes
 * ([barsBackFromOverview]), and [tab]'s picture is taken again as the whole page, with what lay under the bars.
 */
fun PageTabs.barsAwayUnderOverview(page: WebNestView, tab: WebTabItem) {
    with(wa) {
        if (barsState.awayForOverview || isFinishing || isDestroyed) return
        val scroll = barsState.barScroll?.takeIf { it.canSlideAway() } ?: return
        val decor = window?.decorView ?: return
        barsState.awayForOverview = true
        scroll.setExpandedNow(false)
        decor.postDelayed({
            if (!barsState.awayForOverview || tabsState.composeOverview?.isShowing != true || currentPage !== page) return@postDelayed
            TabSnapshot.copyFromScreen(this, page) { picture -> if (picture != null && barsState.awayForOverview) storeTabPicture(tab, picture) }
            captureSplitSide()
        }, WHOLE_PAGE_MS)
    }
}

/** Stores [bitmap] as [tab]'s overview picture (and hands it to an open overview), like a queued capture. */
fun PageTabs.storeTabPicture(tab: WebTabItem, bitmap: android.graphics.Bitmap) {
    with(wa) {
        val key = ch.opumlabs.opumbrowser.glide.ImageCache.key(2, tab.tabUrl + tab.deskMode + ch.opumlabs.opumbrowser.pref.store.SyncSettings.secretMode.value)
        webCoord?.post(StoreTabThumb(this, tabId = tab.uid, cacheKey = key, bitmap = bitmap))

    }
}

/** A split: the other half's picture too, as it is on screen (the overview's pair card shows both halves). */
fun PageTabs.captureSplitSide() {
    with(wa) {
        val side = tabItemAt(currentTabIndex)?.splitTab ?: return
        val sidePage = splitSidePage() ?: return
        if (sidePage.blank.blankPending || sidePage.width <= 0) return
        TabSnapshot.copyFromScreen(this, sidePage, pageVisibleBottom()) { picture -> if (picture != null) storeTabPicture(side, picture) }
    }
}

fun PageTabs.captureTabPreview(currentTabIndex: Int) {
    with(wa) {
        // the same moments suit the reload picture: page loaded, overview opening, browser leaving the screen
        if (!isExiting) tabsState.currentFrame?.let { ReloadCover.take(it) }
        val page: WebNestView? = currentPage
        if (ZoneSettings.tabListType.value == 2 || tabsState.restarting || isExiting || tabsState.currentFrame == null || page == null || page.blank.blankPending) return
        val currentTab = tabItemAt(currentTabIndex) ?: return
        captureSplitSide()
        // the page as it is on screen; redrawn into a canvas (the old way) only when it cannot be copied
        TabSnapshot.copyFromScreen(this, page, pageVisibleBottom()) { picture ->
            if (picture != null) {
                storeTabPicture(currentTab, picture)
            } else {
                webCoord?.post(captureTabPreviewTask(this, captureTabPreviewPage = page, tabItem = currentTab))
            }
        }

    }
}

/** Time for the page to draw in its new size once the bars are gone, before its whole picture is taken. */
private const val WHOLE_PAGE_MS = 150L
