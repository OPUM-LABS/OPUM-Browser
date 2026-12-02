package ch.opumlabs.opumbrowser.web

import android.view.View
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.quick.QuickView

/*
 * Opening a link as the next page of the current tab (the tab keeps its pages), as one job (2026-12-01): the
 * pageState.openInNextPageBusy state while it runs.
 */

/** Opens [url] (or the given HTML) as the next page of the current tab. */
fun WebViewActivity.openInNextPage(url: String?, refererOrHtml: String?, isHtml: Boolean) {
    if (tabsState.currentFrame == null || pageState.openInNextPageBusy) {
        return
    }
    pageState.hasRealPage = false
    if (videoFrame != null) {
        pageVideo.exitVideoFrame()
    }
    hidePageOverlays(true)
    hideKeyboard()
    if (!isHtml && openTextLink(url)) {
        finishProgress()
        destroyPendingPage()
        return
    }
    pageFind.exit(false)
    settleSwipes()
    pageState.openInNextPageJob = startJob { openInNextPageSteps(url, refererOrHtml, isHtml) }
}

/** One main-thread turn per step: old page quieted and paused, new page added, set up, loaded, bars tinted. */
private suspend fun WebViewActivity.openInNextPageSteps(url: String?, refererOrHtml: String?, isHtml: Boolean) {
    nextTurn()
    val frame = tabsState.currentFrame
    if (frame == null) {
        destroyPendingPage()
        return
    }
    val pageIndex = frame.pageIndex + 1
    val childIndex = frame.childIndexFor(pageIndex)
    var deskMode = false
    var themeColor = 0
    var themeLight = 0
    val oldPage = currentPage
    if (oldPage != null) {
        deskMode = oldPage.deskMode
        themeColor = pageThemeColor()
        themeLight = pageThemeLight()
        val quickView: QuickView? = if (onStartPage) currentPage?.quickPanel else null
        if (onStartPage && quickView != null) {
            quickView.editing = true
        }
        currentPage?.setWebViewClient(MainUtil.quietWebClient)
        currentPage?.webChromeClient = null
        currentPage?.setDownloadListener(null)
        tabsState.nextPageAnim = true
        tabsState.animFromStartPage = onStartPage
    }
    nextTurn()
    WebViewActivity.pauseMedia(currentPage)
    nextTurn()
    if (tabsState.currentFrame == null) {
        destroyPendingPage()
        return
    }
    var reusedPending = false
    val pending = pageState.pendingPage
    if (pending != null) {
        pageState.webBody?.removeViewInLayout(pending)
        currentPage = pending
        pageState.pendingPage = null
        pending.setVisibility(View.VISIBLE)
        reusedPending = true
    } else {
        pauseWebDestroy()
        val newPage = WebNestView(this)
        currentPage = newPage
        attachWebDestroy(newPage)
    }
    nextTurn()
    val page = (if (tabsState.currentFrame == null) null else currentPage) ?: return
    page.applyDeskMode(deskMode)
    currentPage?.setBarColors(themeColor, themeLight)
    tabsState.currentFrame?.addPage(currentPage, pageIndex, childIndex)
    pageButtons.updateScrollBar()
    nextTurn()
    applyWebSettings(currentPage, 0)
    nextTurn()
    addJsBridge(currentPage)
    nextTurn()
    WebViewActivity.applyDarkSettings(currentPage)
    nextTurn()
    attachPageListeners(tabsState.currentFrame, currentPage, 0)
    nextTurn()
    val loadPage = (if (tabsState.currentFrame == null) null else currentPage) ?: return
    if (reusedPending) {
        pageState.hasRealPage = "about:blank" != url
        loadPageUrl(url, false, true)
        checkPageLanguage(true)
        applyPageScripts(true)
    } else {
        val resolvedUrl = loadPage.realUrl(url, false)
        loadPageUrl(resolvedUrl, false, true)
        if (isHtml) {
            StreamUtil.loadHtml(currentPage, resolvedUrl, refererOrHtml)
        } else {
            pageState.blobPageUrl = refererOrHtml
            currentPage?.openUrl(resolvedUrl, refererOrHtml)
        }
    }
    nextTurn()
    val webTabBarAdapter = tabsState.tabBar
    val tabs = if (webTabBarAdapter != null) tabsState.tabItems else null
    if (webTabBarAdapter != null && tabs != null) {
        webTabBarAdapter.applyTint(tabs, currentTabIndex, onStartPage, themeColor, themeLight, true)
        tintSideButton(themeColor, themeLight)
    }
    val nestFrame: WebNestFrame? = if (!tabsState.nextPageAnim) tabsState.currentFrame else null
    if (!tabsState.nextPageAnim && nestFrame != null) {
        nestFrame.postBlankTime()
    }
    tabsState.lastPageNoticeShown = false
}

/**
 * The current page's web view was removed (its renderer went away): a new page takes its place in the frame, is set up
 * (settings, bridge, dark mode, listeners), loads the address again and shows the "page crashed" notice; one
 * main-thread turn per step.
 */
internal suspend fun WebViewActivity.rebuildRemovedPageSteps(attachIndex: Int) {
    nextTurn()
    val frame = tabsState.currentFrame ?: return
    if (videoFrame != null) {
        pageVideo.exitVideoFrame()
    }
    hidePageOverlays(true)
    hideKeyboard()
    finishProgress()
    pageFind.exit(false)
    settleSwipes()
    val pageIndex = frame.pageIndex
    var deskMode = false
    var themeColor = 0
    var themeLight = 0
    val oldPage = currentPage
    if (oldPage != null) {
        deskMode = oldPage.deskMode
        themeColor = pageThemeColor()
        themeLight = pageThemeLight()
    }
    pauseWebDestroy()
    val newPage = WebNestView(this)
    currentPage = newPage
    attachWebDestroy(newPage)
    newPage.applyDeskMode(deskMode)
    newPage.setBarColors(themeColor, themeLight)
    tabsState.currentFrame?.let { webNestFrame ->
        webNestFrame.attachPage(newPage, attachIndex)
        webNestFrame.releasePage(webNestFrame.pageItemAt(pageIndex), newPage, true)
    }
    pageButtons.updateScrollBar()
    nextTurn()
    applyWebSettings(currentPage, 0)
    nextTurn()
    addJsBridge(currentPage)
    nextTurn()
    WebViewActivity.applyDarkSettings(currentPage)
    nextTurn()
    attachPageListeners(tabsState.currentFrame, currentPage, 0)
    nextTurn()
    if (currentPage == null) return
    loadPageUrl(pageState.pageUrl, false, true)
    tabsState.lastPageNoticeShown = false
    if (pageState.pageUrl.isNullOrEmpty()) return
    nextTurn()
    val page = currentPage
    if (page != null && !pageState.pageUrl.isNullOrEmpty()) {
        barsState.barScroll?.setExpanded(true)
        val pageUrl = pageState.pageUrl
        page.removeSslView()
        page.errors.crashShown = true
        val webCrashView = page.errors.crashView
        if (webCrashView == null) {
            page.errors.crashUrlIn = pageUrl
            page.uiHandler?.post { page.removeCrashViewTask() }
        } else {
            webCrashView.crashUrl = pageUrl
            page.errors.crashView?.applyPadding()
            page.errors.crashView?.setVisibility(View.VISIBLE)
        }
        pageBars.updateBarBehavior()
    }
}
