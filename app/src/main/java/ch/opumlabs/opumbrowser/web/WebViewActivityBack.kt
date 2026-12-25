package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.R as AppR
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
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevBackListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevPageListener

/*
 * Back navigation as one job (2026-12-01): the page's own history, the previous kept page of the tab (page change
 * animation), the last-page notice, or closing the tab. [goBackPage] and [goBackFromBackKey] start it; the job is the
 * "back busy" state (tabsState.goBackPageBusy).
 */

/** Back from the toolbar or a gesture; [prevPageListener] hears when the back step is over. */
fun WebViewActivity.goBackPage(prevPageListener: PrevPageListener?) {
    if (tabsState.goBackPageBusy) {
        return
    }
    if (closeReaderFirst()) {
        prevPageListener?.onDone()
        return
    }
    val webNestFrame = tabsState.currentFrame
    if (webNestFrame != null && webNestFrame.backAnim == null && tabsState.tabSwipeState == 0 && tabsState.pageSwipeState == 0) {
        tabsState.goBackPageJob = startJob { goBackSteps(false, null, prevPageListener) }
    } else {
        prevPageListener?.onDone()
    }
}

/** Back from the back key; [prevBackListener] hears whether the browser handled it (false: leave the app). */
fun WebViewActivity.goBackFromBackKey(prevBackListener: PrevBackListener?) {
    val edgeGestureStarted = gestureState.edgeGestureStarted
    gestureState.edgeGestureStarted = false
    if (tabsState.goBackPageBusy) {
        prevBackListener?.onBack(true)
        return
    }
    resetEdgeTouch()
    gestureState.fromEdgeGesture = edgeGestureStarted
    tabsState.goBackPageJob = startJob {
        nextTurn()
        goBackSteps(true, prevBackListener, null)
    }
}

private suspend fun WebViewActivity.goBackSteps(fromKey: Boolean, prevBackListener: PrevBackListener?, prevPageListener: PrevPageListener?) {
    val fromEdgeGesture = gestureState.fromEdgeGesture
    gestureState.fromEdgeGesture = false
    securityState.savePassHost = null
    securityState.savePassUser = null
    securityState.savePassWord = null
    securityState.savePassUrl = null
    pageButtons.resetScrollNavis(true, true)
    val startPage = currentPage
    if (startPage == null) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(false)
        return
    }
    val canGoBack = startPage.canGoBack()
    nextTurn()
    val webNestFrame = tabsState.currentFrame
    val page: WebNestView? = currentPage
    if (webNestFrame == null || page == null) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(false)
        return
    }
    if (ZtwoSettings.addPage.value && !canGoBack) {
        val list = webNestFrame.pageItems
        if (list != null && list.size >= 2 && webNestFrame.currentPageIndex > 0) {
            // the previous kept page of the tab
            tabsState.lastPageNoticeShown = false
            val more = startPageChange(4, true, prevPageListener)
            prevBackListener?.onBack(true)
            if (more) finishPageChangeSteps(prevPageListener)
            return
        }
    } else if (canGoBack) {
        tabsState.lastPageNoticeShown = false
        page.goBack()
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    if (currentSplit() != null) {
        // split screen: back on the first page of a half closes that half (after the notice), the other half stays
        if (MainSettings.lastNoti.value && !tabsState.lastPageNoticeShown) {
            tabsState.lastPageNoticeShown = true
            showToast(this, AppR.string.split_back_closes)
        } else {
            tabsState.lastPageNoticeShown = false
            finishProgress()
            pageFind.exit(true)
            closeSplitHalf(focused = true)
        }
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    if (MainSettings.lastNoti.value && !tabsState.lastPageNoticeShown) {
        if (MainSettings.doubleBack.value) {
            val tab = tabItemAt(currentTabIndex)
            if (tab != null && tab.reloadPending) {
                miscState.exitOnBackArmed = true
                prevPageListener?.onDone()
                prevBackListener?.onBack(false)
                return
            }
            if (otherTabItemAt(currentTabIndex) == null) {
                prevPageListener?.onDone()
                prevBackListener?.onBack(false)
                return
            }
        }
        tabsState.lastPageNoticeShown = true
        showToast(this, AppR.string.last_page_noti)
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    val current = tabItemAt(currentTabIndex)
    if (current != null && current.reloadPending) {
        miscState.exitOnBackArmed = true
        prevPageListener?.onDone()
        prevBackListener?.onBack(false)
        return
    }
    if (TtsSettings.lastExit.value) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(false)
        return
    }
    val previousTab = otherTabItemAt(currentTabIndex)
    if (previousTab == null) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(false)
        return
    }
    if (currentPage == null) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    if (fromEdgeGesture && !hasPrevTab()) {
        if (MainSettings.lastNoti.value) {
            showToast(this, AppR.string.last_page_noti)
        }
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    // close this tab and go to the previous one; a tab closed by the Back button offers no Undo (set here, not when Back
    // starts: a Back that only went to the page before left it set, and the next close of a tab had no Undo either)
    if (!fromKey) tabsState.noTabUndo = BrowserSettings.tabRestore.value
    finishProgress()
    pageFind.exit(true)
    if (!fromKey || !AlbumSettings.tabAnim.value) {
        prevBackListener?.onBack(true)
        closeTabPageSteps(previousTab, prevPageListener)
        return
    }
    if (tabsState.tabSwipeState != 0) {
        prevPageListener?.onDone()
        prevBackListener?.onBack(true)
        return
    }
    pageTabs.dragPrevTab(if (tabsState.layoutRtl) (currentPage?.width ?: 0) - 0.5f else 0.5f, 2)
    prevBackListener?.onBack(true)
    nextTurn()
    pageTabs.animateTabSwipe(2, true)
    if (tabsState.tabSwipeState == 0) {
        closeTabPageSteps(previousTab, prevPageListener)
        return
    }
    val closingPage = currentPage
    closingPage?.windowClosed = true
    evalJs(closingPage, "window.close();", false)
    prevPageListener?.onDone()
}

/**
 * Closes the current tab and shows [tab] (the one before it), one main-thread turn per step: the page is told it
 * closes, its media and web view pause, the frame is kept for undo (or destroyed), the tab is removed in the
 * background and the tab views reload; [prevPageListener] hears it once the previous tab shows.
 */
internal suspend fun WebViewActivity.closeTabPageSteps(tab: WebTabItem?, prevPageListener: PrevPageListener?) {
    if (tab == null || currentPage == null) {
        prevPageListener?.onDone()
        return
    }
    nextTurn()
    val page = currentPage
    if (page == null) {
        prevPageListener?.onDone()
        return
    }
    page.windowClosed = true
    evalJs(page, "window.close();", false)
    hidePageOverlays(true)
    nextTurn()
    if (tabsState.currentFrame == null) {
        prevPageListener?.onDone()
        return
    }
    WebViewActivity.pauseMedia(currentPage)
    nextTurn()
    if (tabsState.currentFrame == null) {
        prevPageListener?.onDone()
        return
    }
    WebViewActivity.pauseWebView(currentPage)
    nextTurn()
    val webNestFrame = tabsState.currentFrame
    if (webNestFrame == null) {
        prevPageListener?.onDone()
        return
    }
    ScreenUtil.detachFromParent(webNestFrame)
    val keptFrame: WebNestFrame? = if (BrowserSettings.tabRestore.value) {
        webNestFrame.backItem = tab
        webNestFrame
    } else {
        webNestFrame.destroyFrame(null)
        null
    }
    nextTurn()
    val activity = this
    activity.removeTabAt(activity.currentTabIndex)
    nextTurn()
    pageTabs.reloadTabViews(object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            if (keptFrame != null) {
                pageTabs.offerTabUndo(keptFrame)
            }
            pageTabs.refreshTabBar(1, true)
            prevPageListener?.onDone()
        }
    })
}

/** A page change in the tab's kept pages, outside back navigation (frame animation end, page swipe, forward). */
fun WebViewActivity.finishPageChange(direction: Int, pageSwipeForward: Boolean, prevPageListener: PrevPageListener?) {
    if (startPageChange(direction, pageSwipeForward, prevPageListener)) {
        startJob { finishPageChangeSteps(prevPageListener) }
    }
}

/** Ends the page animation; false when nothing more is to do (no kept page to restore: [prevPageListener] was told). */
internal fun WebViewActivity.startPageChange(direction: Int, pageSwipeForward: Boolean, prevPageListener: PrevPageListener?, toPage: Int = -1): Boolean {
    pageTabs.finishPageAnim(direction, pageSwipeForward, toPage)
    if (barsState.pageItem == null) {
        refreshAfterPageChange()
        prevPageListener?.onDone()
        return false
    }
    return true
}

/**
 * Restores the kept page after a page change, one main-thread turn per step: media and web view of the old page pause,
 * the kept page item comes back, its settings / bridge / listeners are set when it has none, then it resumes and
 * [prevPageListener] hears it.
 */
internal suspend fun WebViewActivity.finishPageChangeSteps(prevPageListener: PrevPageListener?) {
    nextTurn()
    WebViewActivity.pauseMedia(currentPage)
    nextTurn()
    WebViewActivity.pauseWebView(currentPage)
    nextTurn()
    restorePageItem()
    nextTurn()
    val restoreDeskMode = barsState.restoreDeskMode
    val restoredPageUrl = pageState.restoredPageUrl
    pageState.restoredPageUrl = null
    val page: WebNestView? = if (tabsState.currentFrame == null) null else currentPage
    if (page != null) {
        if (!page.hasSetting) {
            applyWebSettings(page, 0)
            nextTurn()
            addJsBridge(currentPage)
            nextTurn()
            WebViewActivity.applyDarkSettings(currentPage)
            nextTurn()
            attachPageListeners(tabsState.currentFrame, currentPage, 0)
            nextTurn()
        } else {
            page.setWebViewClient(BrowserWebViewClient(this))
            currentPage?.webChromeClient = BrowserChromeClient(this)
            currentPage?.setDownloadListener(PageDownloadListener(this))
        }
    }
    tabsState.pendingDeskMode = restoreDeskMode
    pageState.pendingPageUrl = restoredPageUrl
    nextTurn()
    resumeCurrentPage()
    refreshAfterPageChange()
    prevPageListener?.onDone()
}

/**
 * A tab swiped away: like [closeTabPageSteps] (media and web view pause, the frame is kept for undo or destroyed, the
 * tab is removed in the background), then a fresh tab when none is left, else the tab views reload.
 */
internal suspend fun WebViewActivity.finishTabCloseSteps(tab: WebTabItem) {
    nextTurn()
    if (tabsState.currentFrame == null) return
    WebViewActivity.pauseMedia(currentPage)
    nextTurn()
    if (tabsState.currentFrame == null) return
    WebViewActivity.pauseWebView(currentPage)
    nextTurn()
    val webNestFrame = tabsState.currentFrame ?: return
    ScreenUtil.detachFromParent(webNestFrame)
    val keptFrame: WebNestFrame? = if (BrowserSettings.tabRestore.value) {
        webNestFrame.backItem = tab
        webNestFrame
    } else {
        webNestFrame.destroyFrame(null)
        null
    }
    nextTurn()
    val activity = this
    activity.removeTabAt(activity.currentTabIndex)
    nextTurn()
    val tabItems = tabsState.tabItems
    if (tabItems == null || tabItems.isEmpty()) {
        addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
        if (keptFrame != null) {
            pageTabs.offerTabUndo(keptFrame)
        }
    } else {
        pageTabs.reloadTabViews(object : WebViewActivity.TabViewListener {
            override fun onTabView() {
                if (keptFrame != null) {
                    pageTabs.offerTabUndo(keptFrame)
                }
                pageTabs.refreshTabBar(1, true)
            }
        })
    }
    refreshAfterPageChange()
}

/**
 * The block page's "Go back": the page before in this tab (each page of a tab is its own WebView, so the browser's own
 * back, not WebView history), or the start page when there is none (a new tab).
 */
fun WebViewActivity.blockPageBack() {
    val page = currentPage ?: return
    val frame = tabsState.currentFrame
    when {
        frame != null && frame.pageIndex > 0 -> goBackPage(null)
        page.canGoBack() -> page.goBack()
        else -> page.loadUrl(ch.opumlabs.opumbrowser.pref.store.BrowserSettings.homePage.value ?: START_URL)
    }
}

fun WebViewActivity.startGoForward() {
    if (tabsState.startGoForwardBusy) {
        return
    }
    resetEdgeTouch()
    tabsState.startGoForwardJob = startJob { goForwardSteps() }
}

/** Forward: in the page's own history, or to the next kept page of the tab (two main-thread turns). */
private suspend fun WebViewActivity.goForwardSteps() {
    nextTurn()
    pageButtons.resetScrollNavis(true, false)
    val canGoForward = currentPage?.canGoForward() ?: return
    nextTurn()
    val webNestFrame = tabsState.currentFrame
    if (webNestFrame == null) return
    val page = currentPage ?: return
    if (ZtwoSettings.addPage.value && !canGoForward) {
        val list = webNestFrame.pageItems
        val size = if (list != null) list.size else 0
        if (list != null && size >= 2 && webNestFrame.currentPageIndex < size - 1) {
            tabsState.lastPageNoticeShown = false
            finishPageChange(4, false, null)
        }
    } else if (canGoForward) {
        tabsState.lastPageNoticeShown = false
        page.goForward()
    }
}
