package ch.opumlabs.opumbrowser.web

import android.view.View
import android.webkit.WebView
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.PopMenuItem

/*
 * Split screen (2026-12-07): one tab that shows two pages, side by side or one above the other (WebNestLayout.split).
 *
 * The half with the focus is the tab list's item (so everything that works on "the current tab" works unchanged); the
 * other half hangs on it as WebTabItem.splitTab and its page keeps running with the browser's clients, which leave the
 * bars alone for it (isSplitSidePage). Touching the other half focuses it first: the two items swap places in the list
 * (focusSplitSide), the screen order stays (splitHeadFirst).
 */

/** The current tab when it is a split, else null. */
internal fun WebViewActivity.currentSplit(): WebTabItem? = tabItemAt(currentTabIndex)?.takeIf { it.splitTab != null }

/** [view] is the page of the current split's other half (its events must not touch the bars). */
fun WebViewActivity.isSplitSidePage(view: WebView?): Boolean {
    if (view == null) return false
    val side = tabItemAt(currentTabIndex)?.splitTab?.webFrame ?: return false
    return view.parent === side
}

/** The other half's page changed (address, title): its tab notes it, written to its row. */
fun WebViewActivity.noteSplitSidePage(view: WebView?) {
    val side = tabItemAt(currentTabIndex)?.splitTab ?: return
    val page = view as? WebNestView ?: return
    val url = page.displayUrl(page.url) ?: return
    val title = page.title
    if (url == side.tabUrl && title == side.tabTitle) return
    side.tabUrl = url
    if (!title.isNullOrEmpty()) side.tabTitle = title
    val uid = side.uid
    val tabTitle = side.tabTitle
    TabWrites.run(appContext, "PageSplit.noteSide") { context -> DbBookTab.setPathTitle(context, uid, url, tabTitle) }
}

/** After a split change: the tab list changed (a tab joined, left or swapped places), so the tab bar is rebuilt. */
private fun WebViewActivity.splitShownListener(): WebViewActivity.TabViewListener {
    val activity = this
    return object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            activity.pageTabs.refreshTabBar(2, true)
            activity.refreshAfterPageChange()
        }
    }
}

/** The other half's page, while the current tab is a split. */
internal fun WebViewActivity.splitSidePage(): WebNestView? =
    tabItemAt(currentTabIndex)?.splitTab?.webFrame?.pageValid

/**
 * Puts the current tab's other half (if any) next to [curFrame] in the page area, or ends the split layout. Called by
 * PageTabs.layoutTabFrames after the current frame is in place.
 */
internal fun WebViewActivity.layoutSplit(curFrame: WebNestFrame?) {
    val layout = pageLayout ?: return
    val head = tabItemAt(currentTabIndex)
    val side = head?.splitTab
    if (head == null || side == null || curFrame == null) {
        layout.split?.side?.splitSide = false
        layout.split = null
        fitScrollBarToSplit()
        return
    }
    try {
        // a frame destroyed meanwhile (all pages rebuilt, a closed tab not brought back) is made again
        val frame = side.webFrame?.takeIf { it.alive }
            ?: pageTabs.createTabFrame(side.uid, side.tabUrl, side.deskMode, true).also { side.webFrame = it }
        if (frame.parent !== layout) {
            detachFromParent(frame)
            layout.moveFrameTo(frame, layout.indexOfChild(curFrame) + 1)
        }
        frame.splitSide = true
        curFrame.splitSide = false
        curFrame.splitPartner = frame
        frame.splitPartner = null
        frame.visibility = View.VISIBLE
        frame.ensureCurrentPage()?.let { setUpSidePage(it) }
        val old = layout.split
        if (old == null || old.head !== curFrame || old.side !== frame) {
            layout.split = WebNestLayout.Split(curFrame, frame, head.splitRatio, head.splitHeadFirst)
        } else {
            old.ratio = head.splitRatio
            old.headFirst = head.splitHeadFirst
            layout.requestLayout()
            layout.invalidate()
        }
        // no theme colour (0): the plain bars' light or dark surface
        val theme = pageThemeColor().takeIf { it ushr 24 != 0 }
            ?: if (ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode()) 0xFF1F1F1F.toInt() else 0xFFFFFFFF.toInt()
        layout.setSplitColors(theme, splitAccent())
        if (layout.splitListener == null) layout.splitListener = splitDividerListener(this)
        if (layout.splitCovered == null) layout.splitCovered = { splitCoveredBottom(layout) }
        if (layout.laidOut == null) layout.laidOut = { fitScrollBarToSplit() }
    } catch (e: Exception) {
        AppLog.skipped("PageSplit.layoutSplit", e)
    }
}

/**
 * The page's scroll slider stays in the focused half (owner, 2026-12-08: over both halves it looked like a glitch and
 * it wasn't clear which half it scrolls): its margins are set to that half's edges, and back to 0 without a split.
 */
internal fun WebViewActivity.fitScrollBarToSplit() {
    val bar = floatingState.scrollBar ?: return
    val params = floatingState.overlays?.params(bar) ?: return
    val s = pageLayout?.split
    var l = 0; var t = 0; var r = 0; var b = 0
    val overlays = floatingState.overlays ?: return
    if (s != null && s.head.isLaidOut && s.head.width > 0) {
        // the area the slider is laid out in (the coordinator's), and the focused half, both in window coordinates
        val area = overlays.coordInWindow()
        val at = IntArray(2).also { s.head.getLocationInWindow(it) }
        l = (at[0] - area[0]).coerceAtLeast(0)
        t = (at[1] - area[1]).coerceAtLeast(0)
        r = (area[2] - (at[0] + s.head.width)).coerceAtLeast(0)
        b = (area[3] - (at[1] + s.head.height)).coerceAtLeast(0)
    }
    if (params.topMargin == t && params.bottomMargin == b && params.leftMargin == l && params.rightMargin == r) return
    params.topMargin = t; params.bottomMargin = b; params.leftMargin = l; params.rightMargin = r
    overlays.relayout(bar)
}

/** The other half's page: settings and scripts like any page, the browser's clients (quiet for the bars), running. */
private fun WebViewActivity.setUpSidePage(page: WebNestView) {
    if (!page.hasSetting) {
        applyWebSettings(page, 0)
        addJsBridge(page)
        WebViewActivity.applyDarkSettings(page)
    }
    page.url?.let { page.blocking.ownUrl = it }
    page.setWebViewClient(BrowserWebViewClient(this))
    page.webChromeClient = BrowserChromeClient(this)
    page.setDownloadListener(null)
    page.visibility = View.VISIBLE
    page.onResume()
}

/** How much of [layout]'s bottom the bottom bar covers while it shows (its hiding on scroll does not count). */
private fun WebViewActivity.splitCoveredBottom(layout: WebNestLayout): Int {
    val bar = barsState.bottomBarFrame ?: return 0
    if (bar.visibility != View.VISIBLE || bar.height == 0 || layout.height == 0) return 0
    val area = webCoord?.height ?: return 0
    // both at rest, wherever scrolling has slid them by now: else the divider jumps when the halves are laid out again
    // with the bars away (a tap into the other half)
    val top = barsState.topBarFrame
    val layoutTop = layout.top + if (barsState.pageFollowsTopBar) (if (top == null || top.visibility == View.GONE) 0 else top.height) else layout.translationY.toInt()
    return (layoutTop + layout.height - (area - bar.height)).coerceIn(0, layout.height / 2)
}

private fun WebViewActivity.splitAccent(): Int {
    val value = android.util.TypedValue()
    return if (theme.resolveAttribute(android.R.attr.colorAccent, value, true) && value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT) {
        value.data
    } else {
        0xFF3D6FD8.toInt()
    }
}

/** The list item's place in the tab list and group, handed from [from] to [to] (the other half takes the focus). */
private fun moveListPlace(from: WebTabItem, to: WebTabItem) {
    to.parentId = from.parentId
    to.position = from.position
    to.groupId = from.groupId
    to.groupName = from.groupName
    to.groupColor = from.groupColor
    to.groupPos = from.groupPos
    to.inGroup = from.inGroup
    from.groupId = 0
    from.groupName = null
    from.groupColor = 0
    from.inGroup = false
    from.parentId = 0
}

/** Writes split tab [head] and its other half (an undone close also comes back through here, with a new uid). */
internal fun WebViewActivity.writeSplit(head: WebTabItem) {
    val side = head.splitTab ?: return
    val headRow = TabWrites.rowOf(head).also { it.splitRatio = head.splitRatio; it.splitHeadFirst = head.splitHeadFirst; it.position = head.position }
    val sideRow = TabWrites.rowOf(side)
    val secret = SyncSettings.secretMode.value
    TabWrites.run(appContext, "PageSplit.writeSplit") { context -> DbBookTab.setSplit(context, headRow, sideRow, secret) }
}

/**
 * Gives the focus to the other half of the current split (a touch landed there, or a link opens there): the halves
 * swap their places in the tab list, the bars follow the newly focused page. Returns false when there is no split.
 */
fun WebViewActivity.focusSplitSide(): Boolean {
    val tabs = tabsState.tabItems ?: return false
    val index = currentTabIndex
    val head = tabs.getOrNull(index) ?: return false
    val side = head.splitTab ?: return false
    val sideFrame = side.webFrame ?: return false
    val sidePage = sideFrame.ensureCurrentPage() ?: return false
    val headFrame = head.webFrame ?: return false
    if (tabsState.selectTabBusy) return false
    closeLoginFillBar()
    pageFind.exit(true)
    moveListPlace(head, side)
    side.splitTab = head
    head.splitTab = null
    side.splitRatio = head.splitRatio
    side.splitHeadFirst = !head.splitHeadFirst
    tabs[index] = side
    // the page roles: the touched page gets the bars, the other one keeps running quietly
    currentPage?.setDownloadListener(null)
    tabsState.currentFrame = sideFrame
    currentPage = sidePage
    attachPageListeners(sideFrame, sidePage, 0)
    sideFrame.splitSide = false
    headFrame.splitSide = true
    sideFrame.splitPartner = headFrame
    headFrame.splitPartner = null
    pageLayout?.split = WebNestLayout.Split(sideFrame, headFrame, side.splitRatio, side.splitHeadFirst)
    writeSplit(side)
    pageTabs.reloadTabViews(splitShownListener())
    return true
}

/**
 * Makes the current tab a split: [with] (an open tab of this mode, taken out of the list) or a new tab with [url]
 * (null: the new-tab page) becomes the other half. [focusNew] gives the focus to the new half when it shows.
 */
fun WebViewActivity.startSplit(with: WebTabItem?, url: String?, focusNew: Boolean) {
    val tabs = tabsState.tabItems ?: return
    val head = tabItemAt(currentTabIndex) ?: return
    if (head.splitTab != null || with === head || with?.splitTab != null) return
    val side: WebTabItem
    if (with != null) {
        val at = tabs.indexOf(with)
        if (at < 0) return
        tabs.removeAt(at)
        if (at < currentTabIndex) currentTabIndex--
        // the saved index too, or the next start opens the tab after this one
        pageTabs.clampTabIndex()
        side = with
        side.groupId = 0
        side.groupName = null
        side.groupColor = 0
        side.inGroup = false
    } else {
        side = WebTabItem()
        side.uid = DbBookTab.newUid(allTabsWithHalves())
        side.tabUrl = url ?: WebViewActivity.newTabUrl()
        side.deskMode = ch.opumlabs.opumbrowser.pref.store.BrowserSettings.deskLock.value
    }
    side.parentId = 0
    head.splitTab = side
    head.splitRatio = 0.5f
    head.splitHeadFirst = true
    writeSplit(head)
    val shown = splitShownListener()
    pageTabs.reloadTabViews(object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            shown.onTabView()
            if (focusNew) focusSplitSide()
        }
    })
}

/**
 * Link menu › Open in split screen: [url] opens in the other half of the current split (the focus stays where it is),
 * or the current tab becomes a split with [url] in its new half.
 */
fun WebViewActivity.openInSplit(url: String?) {
    if (url.isNullOrEmpty()) return
    val head = tabItemAt(currentTabIndex) ?: return
    val side = head.splitTab
    if (side == null) {
        startSplit(null, url, focusNew = false)
        return
    }
    val page = splitSidePage()
    if (page != null) {
        page.openUrl(url, null)
    } else {
        side.tabUrl = url
        pageTabs.reloadTabViews(splitShownListener())
    }
}

/** Every tab of the mode, the other halves of splits included (for a new tab id that is not taken). */
private fun WebViewActivity.allTabsWithHalves(): ArrayList<WebTabItem?> {
    val all = ArrayList<WebTabItem?>()
    for (tab in tabsState.tabItems.orEmpty()) {
        if (tab == null) continue
        all.add(tab)
        tab.splitTab?.let { all.add(it) }
    }
    return all
}

/** The divider was let go: the new share of the first half is kept. */
internal fun WebViewActivity.setSplitRatio(ratio: Float) {
    val head = currentSplit() ?: return
    head.splitRatio = ratio
    pageLayout?.split?.ratio = ratio
    val row = TabWrites.rowOf(head).also { it.splitRatio = head.splitRatio; it.splitHeadFirst = head.splitHeadFirst }
    TabWrites.run(appContext, "PageSplit.ratio") { context -> DbBookTab.setSplitRatio(context, row) }
}

/** The halves change sides (double tap on the divider, or the menu). */
fun WebViewActivity.swapSplitSides() {
    val head = currentSplit() ?: return
    head.splitHeadFirst = !head.splitHeadFirst
    head.splitRatio = 1f - head.splitRatio
    pageLayout?.split?.let {
        it.headFirst = head.splitHeadFirst
        it.ratio = head.splitRatio
    }
    pageLayout?.requestLayout()
    pageLayout?.invalidate()
    val row = TabWrites.rowOf(head).also { it.splitRatio = head.splitRatio; it.splitHeadFirst = head.splitHeadFirst }
    TabWrites.run(appContext, "PageSplit.swap") { context -> DbBookTab.setSplitRatio(context, row) }
}

/** Closes one half of the current split: [focused] the half with the focus, else the other one. The rest is a normal tab. */
fun WebViewActivity.closeSplitHalf(focused: Boolean) {
    if (focused) {
        if (!focusSplitSide()) return
        // the focus moved: the half to close is now the other one; wait for the views to settle
        tabsState.selectTabJob = startJob {
            tabsState.reloadTabViewsJob?.join()
            closeSplitHalf(false)
        }
        return
    }
    val head = currentSplit() ?: return
    val side = head.splitTab ?: return
    head.splitTab = null
    head.webFrame?.splitPartner = null
    pageLayout?.split = null
    side.webFrame?.let { frame ->
        frame.splitSide = false
        frame.destroyFrame(null)
        side.webFrame = null
    }
    val headRow = TabWrites.rowOf(head)
    val gone = arrayListOf<WebTabItem?>(TabWrites.rowOf(side))
    TabWrites.run(appContext, "PageSplit.closeHalf") { context ->
        DbBookTab.clearSplit(context, headRow, null)
        DbBookTab.deleteTabs(context, gone)
    }
    pageTabs.reloadTabViews(splitShownListener())
}

/**
 * The half pushed off by the divider becomes a tab of its own, right after the split's tab (2026-12-08; it was closed
 * before): [focused] the half with the focus, else the other one. The half that stays keeps the screen and the focus.
 * A short hint says where the half went, since it leaves the screen.
 */
fun WebViewActivity.splitOutHalf(focused: Boolean) {
    if (focused) {
        if (!focusSplitSide()) return
        // the focus moved: the half to move out is now the other one; wait for the views to settle
        tabsState.selectTabJob = startJob {
            tabsState.reloadTabViewsJob?.join()
            if (separateSplit()) showToast(this@splitOutHalf, R.string.split_moved_out)
        }
        return
    }
    if (separateSplit()) showToast(this, R.string.split_moved_out)
}

/**
 * Ends the current split: both halves become normal tabs, next to each other (the other half right after). False when
 * there was no split to end.
 */
fun WebViewActivity.separateSplit(): Boolean {
    val tabs = tabsState.tabItems ?: return false
    val head = currentSplit() ?: return false
    val side = head.splitTab ?: return false
    head.splitTab = null
    head.webFrame?.splitPartner = null
    pageLayout?.split = null
    side.webFrame?.splitSide = false
    side.groupId = head.groupId
    side.groupName = head.groupName
    side.groupColor = head.groupColor
    side.inGroup = head.inGroup
    // a parent that matches no tab: the relink writes the real one
    side.parentId = Long.MIN_VALUE
    val at = (currentTabIndex + 1).coerceAtMost(tabs.size)
    tabs.add(at, side)
    val headRow = TabWrites.rowOf(head)
    val sideRow = TabWrites.rowOf(side)
    TabWrites.run(appContext, "PageSplit.separate") { context -> DbBookTab.clearSplit(context, headRow, sideRow) }
    pageTabs.reloadTabViews(splitShownListener())
    return true
}

/**
 * The menu of a tap on the divider (owner, 2026-12-13: dragging to an edge was the only way out one could see): the same
 * three entries as the Split screen sheet, at the divider's [grip].
 */
private fun WebViewActivity.showDividerMenu(grip: android.graphics.Rect) {
    val layout = pageLayout ?: return
    if (currentSplit() == null) return
    fun item(id: Int, icon: Int, title: Int) = PopMenuItem(id, title).apply { iconRes = icon; iconTinted = true }
    val items = listOf(
        item(1, R.drawable.outline_split_screen_black_24, R.string.split_separate),
        item(2, R.drawable.outline_swap_horiz_black_24, R.string.split_swap),
        item(3, R.drawable.outline_close_black_24, R.string.split_close_side),
    )
    val menu = MyPopupMenu(this, layout, layout, items, ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(onStartPage), object : MyPopupMenu.MyPopupListener {
        override fun onClose() {}
        override fun onItem(view: android.view.View?, id: Int): Boolean {
            // the menu closes first; then the split changes under it
            layout.post {
                when (id) {
                    1 -> separateSplit()
                    2 -> swapSplitSides()
                    3 -> closeSplitHalf(focused = true)
                }
            }
            return true
        }
    })
    menu.bubble = true
    menu.anchorPart = grip
}

private fun splitDividerListener(wa: WebViewActivity) = object : WebNestLayout.SplitListener {
    override fun onSplitRatio(ratio: Float) = wa.setSplitRatio(ratio)
    override fun onSplitSwap() = wa.swapSplitSides()
    override fun onSplitMenu(grip: android.graphics.Rect) = wa.showDividerMenu(grip)
    override fun onSplitSeparate() { wa.separateSplit() }
    override fun onSplitFocusSide() { wa.focusSplitSide() }
    override fun onSplitClose(first: Boolean) {
        val head = wa.currentSplit() ?: return
        // the first half on screen is the focused one when it comes first
        wa.closeSplitHalf(focused = first == head.splitHeadFirst)
    }
    override fun onSplitOut(first: Boolean) {
        val head = wa.currentSplit() ?: return
        wa.splitOutHalf(focused = first == head.splitHeadFirst)
    }
}
