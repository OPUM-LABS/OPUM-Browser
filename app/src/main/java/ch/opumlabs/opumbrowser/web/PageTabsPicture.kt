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
        // a split: the whole page area (both halves), as the pair card shows it
        val page: android.view.View = (if (currentSplit() != null) pageLayout else null) ?: currentPage ?: return 0f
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

/**
 * The page copied for the opening tab overview with the bottom toolbar hidden (2026-11-27), so the picture also has
 * what lies under the toolbar. The toolbar stays hidden through the zoom: [done] gets the picture and the call that
 * brings it back, which the overview makes once it covers the screen (so the toolbar never blinks). If no frame is
 * drawn within [BAR_HIDE_MAX_MS] the toolbar comes back and the copy stops at it; without a toolbar over the page it
 * is a plain copy. Other picture moments stop at the toolbar instead ([pageVisibleBottom]).
 */
fun PageTabs.copyPageUnderBars(page: WebNestView, done: (android.graphics.Bitmap?, () -> Unit) -> Unit) {
    with(wa) {
        val bar = barsState.bottomBarFrame
        val decor = getWindow()?.decorView
        if (bar == null || decor == null || !bar.isShown || bar.alpha == 0f || pageVisibleBottom() == Int.MAX_VALUE) {
            TabSnapshot.copyFromScreen(this, page, pageVisibleBottom()) { picture -> done(picture) {} }
            return
        }
        val alpha = bar.alpha
        var shown = false
        val stick = floatingState.stick // it lies over the page too
        val showBar: () -> Unit = { if (!shown) { shown = true; if (bar.alpha == 0f) bar.alpha = alpha; stick?.alpha = 1f } }
        var over = false
        bar.alpha = 0f
        stick?.alpha = 0f
        // once the frame without the toolbar is on screen, copy it
        decor.viewTreeObserver.registerFrameCommitCallback {
            if (!over) TabSnapshot.copyFromScreen(this, page) { picture -> if (!over) { over = true; done(picture, showBar) } }
        }
        decor.invalidate()
        // a frame that never comes must not leave the toolbar hidden: then the copy stops at the toolbar
        decor.postDelayed({
            if (!over) {
                over = true
                showBar()
                TabSnapshot.copyFromScreen(this, page, pageVisibleBottom()) { picture -> done(picture) {} }
            }
        }, BAR_HIDE_MAX_MS)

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

/** The longest the toolbar stays hidden for the overview's picture. */
private const val BAR_HIDE_MAX_MS = 250L
