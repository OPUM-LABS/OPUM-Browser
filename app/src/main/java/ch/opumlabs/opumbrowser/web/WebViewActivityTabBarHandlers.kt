package ch.opumlabs.opumbrowser.web

import android.content.ContentValues
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil.existsWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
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
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.setIcon
import ch.opumlabs.opumbrowser.db.book.DbTabThumb
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogSetPrivacy.TabDeletedListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.TabDragListener
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebTabBarSubView
import ch.opumlabs.opumbrowser.web.WebTabBarSubView.TabBarSubListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabLimitListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabViewListener
import java.lang.Exception
import java.util.ArrayList
import kotlin.math.min

internal fun tabBarListener(webViewActivity: WebViewActivity): WebTabBar.Listener {
    fun clampTabIndexListener(): WebViewActivity.TabViewListener {
        return object : WebViewActivity.TabViewListener {
            override fun onTabView() {
                webViewActivity.pageTabs.clampTabIndex()
            }
        }
    }
    return object : WebTabBar.Listener {
        override fun onListChanged() {
            val webTabBarAdapter = webViewActivity.tabsState.tabBar ?: return
            try {
                webTabBarAdapter.applyList(webViewActivity.currentTabIndex, webViewActivity.tabsState.tabItems)
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityTabBarHandlers.onListChanged", e)
            }
        }

        override fun onCloseTab(position: Int, view: View?, isGroup: Boolean) {
            if (!isGroup) {
                if (webViewActivity.tabsState.currentFrame == null || webViewActivity.isBusy() || webViewActivity.tabsState.tabBarUpdating) {
                    return
                }
                if (position == webViewActivity.currentTabIndex) {
                    webViewActivity.runMenuItem(null, 38)
                    return
                } else {
                    webViewActivity.pageTabs.switchToTab(position)
                    return
                }
            }
            if (webViewActivity.dialogsState.tabBarItemMenu == null) {
                webViewActivity.closeTabBarItemMenu()
                if (view != null) {
                    val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                    popMenuItems.add(PopMenuItem(0, AppR.string.edit))
                    popMenuItems.add(PopMenuItem(1, AppR.string.delete))
                    val tabBarItemMenu = MyPopupMenu(
                        webViewActivity,
                        webViewActivity.pageState.webBody,
                        view,
                        popMenuItems,
                        ColorUtil.isDarkPage(webViewActivity.onStartPage),
                        tabBarItemMenuListener(webViewActivity, position)
                    )
                    webViewActivity.dialogsState.tabBarItemMenu = tabBarItemMenu
                    webViewActivity.popupMenu = tabBarItemMenu
                    webViewActivity.webCoord?.post { tabBarItemMenuClosed(webViewActivity) }
                }
            }
        }

        override fun onTabLongPress(
            view: View?,
            position: Int,
            dragFrom: Int,
            isGroup: Boolean
        ) {
            webViewActivity.pageTabs.showTabMenu(view, -1, position, isGroup)
            webViewActivity.tabsState.tabMenuDragFrom = dragFrom
            webViewActivity.tabsState.tabDragStart = dragFrom
        }

        override fun onTabClick(x: Int, position: Int, width: Int, isGroup: Boolean) {
            if (!isGroup) {
                webViewActivity.selectTab(position, true)
                return
            }
            if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
                return
            }
            webViewActivity.pageTabs.removeTabBarSubView()
            if (webViewActivity.tabsState.tabBar != null) {
                val themeColor = webViewActivity.pageThemeColor()
                val themeLight = webViewActivity.pageThemeLight()
                val webTabBarSubView = WebTabBarSubView(webViewActivity)
                webTabBarSubView.hostContext = webViewActivity
                webViewActivity.tabsState.tabBarSubView = webTabBarSubView
                webTabBarSubView.open(
                    webViewActivity.pageState.webBody,
                    x,
                    webViewActivity.tabsState.tabItems,
                    webViewActivity.currentTabIndex,
                    position,
                    width,
                    webViewActivity.onStartPage,
                    themeColor,
                    themeLight,
                    BrowserTabBarSubListener(webViewActivity)
                )
                val handler = webViewActivity.mainHandler ?: return
                handler.post { showTabBarSubView(webViewActivity) }
            }
        }

        override fun onTabsMerged(position: Int, tabs: ArrayList<WebTabItem?>?) {
            if (tabs.isNullOrEmpty()) {
                webViewActivity.rebuildTabs(false)
            } else {
                webViewActivity.pageTabs.setTabList(tabs, position)
                webViewActivity.pageTabs.reloadTabViews(clampTabIndexListener())
            }
        }
    }
}

internal fun tabDragListener(webViewActivity: WebViewActivity): TabDragListener {
    fun finishDrag() {
        if (webViewActivity.tabsState.tabDragMoved) {
            webViewActivity.tabsState.tabDragMoved = false
            val webTabBarAdapter = webViewActivity.tabsState.tabBar ?: return
            if (webViewActivity.tabsState.tabMenuDragFrom != webViewActivity.tabsState.tabDragStart) {
                webTabBarAdapter.rebuild(true)
            } else {
                webTabBarAdapter.redrawAll()
            }
        }
    }
    return object : TabDragListener {
        override fun onDragState(state: Int) {
            if (state == 1) {
                webViewActivity.tabsState.tabDragMoved = false
                webViewActivity.tabsState.tabDragging = true
            } else if (state == 2) {
                webViewActivity.tabsState.tabDragMoved = true
                webViewActivity.tabsState.tabDragging = false
            } else if (state == 0 && webViewActivity.tabsState.tabDragMoved) {
                webViewActivity.webCoord?.post { finishDrag() }
            }
        }

        override fun onMove(from: Int, to: Int): Boolean {
            val webTabBarAdapter = webViewActivity.tabsState.tabBar ?: return false
            webViewActivity.tabsState.tabDragStart = to
            return webTabBarAdapter.moveItem(from, to)
        }

        override fun onMerge(from: Int, to: Int) {
            var size: Int = 0
            var to = to
            var tabItem: WebTabItem? = null
            var groupHead: WebTabItem? = null
            val group: ArrayList<WebTabItem?>?
            val groupMembers: ArrayList<WebTabItem?>?
            val head: WebTabItem?
            val groupSize: Int
            var groupIndex: Int
            var other: WebTabItem
            var shownItem: WebTabItem?
            webViewActivity.tabsState.tabBar?.let { webTabBarAdapter ->
                val tabBarView = webViewActivity.tabsState.tabBarView
                val tabItems = webTabBarAdapter.tabItems
                val size = tabItems?.size ?: 0
                val inRange = tabItems != null && from >= 0 && to >= 0 && from < size && to < size
                val tabItem = if (inRange) webTabBarAdapter.itemAt(from) else null
                val groupHead = if (tabItem != null) webTabBarAdapter.itemAt(to) else null
                if (tabItem != null && groupHead != null) {
                    val now = System.currentTimeMillis()
                    val groupTabs = groupHead.groupTabs
                    val tabItemsNow = webTabBarAdapter.tabItems
                    if (groupTabs != null) {
                        tabItemsNow?.remove(tabItem)
                        val firstChild = groupHead.groupTabs?.get(0)
                        if (firstChild == null) {
                            webTabBarAdapter.rebuild(false)
                            tabBarView?.post { webTabBarAdapter.notifyAllTabsNow() }
                        } else {
                            val groupTabsNow = tabItem.groupTabs
                            if (groupTabsNow != null) {
                                for (entry in groupTabsNow) {
                                    val tab = entry as WebTabItem
                                    val shownAt = webTabBarAdapter.shownAt(tab.position)
                                    val shownFirst: WebTabItem? = if (shownAt != null) webTabBarAdapter.shownAt(firstChild.position) else null
                                    if (shownAt != null && shownFirst != null) {
                                        shownAt.groupId = shownFirst.groupId
                                        shownAt.groupName = shownFirst.groupName
                                        shownAt.groupColor = shownFirst.groupColor
                                        tab.inGroup = true
                                        groupHead.groupTabs?.add(tab)
                                    }
                                }
                            } else {
                                val shownAt = webTabBarAdapter.shownAt(tabItem.position)
                                val shownFirst: WebTabItem? = if (shownAt != null) webTabBarAdapter.shownAt(firstChild.position) else null
                                if (shownAt != null && shownFirst != null) {
                                    shownAt.groupId = shownFirst.groupId
                                    shownAt.groupName = shownFirst.groupName
                                    shownAt.groupColor = shownFirst.groupColor
                                    tabItem.inGroup = true
                                    groupHead.groupTabs?.add(tabItem)
                                }
                            }
                            webTabBarAdapter.rebuild(false)
                            tabBarView?.post { webTabBarAdapter.notifyAllTabsNow() }
                        }
                    } else {
                        tabItemsNow?.remove(groupHead)
                        webTabBarAdapter.tabItems?.remove(tabItem)
                        val shownAt = webTabBarAdapter.shownAt(groupHead.position)
                        if (shownAt != null) {
                            shownAt.groupId = now
                            groupHead.inGroup = true
                            val groupTabsNow = tabItem.groupTabs
                            val firstTab: WebTabItem? = groupTabsNow?.get(0)
                            if (firstTab == null) {
                                group = ArrayList()
                                group.add(groupHead)
                                groupMembers = tabItem.groupTabs
                                if (groupMembers != null) {
                                    groupSize = groupMembers.size
                                    groupIndex = 0
                                    while (groupIndex < groupSize) {
                                        val otherEntry = groupMembers[groupIndex]
                                        groupIndex++
                                        other = otherEntry as WebTabItem
                                        shownItem = webTabBarAdapter.shownAt(other.position)
                                        if (shownItem != null) {
                                            shownItem.groupId = now
                                            other.inGroup = true
                                            group.add(other)
                                        }
                                    }
                                } else {
                                    head = webTabBarAdapter.shownAt(tabItem.position)
                                    if (head != null) {
                                        head.groupId = now
                                        tabItem.inGroup = true
                                        group.add(tabItem)
                                    }
                                }
                                if (from < to) {
                                    to--
                                }
                                val copy = WebTabItem()
                                copy.groupTabs = group
                                webTabBarAdapter.tabItems?.add(to, copy)
                                webTabBarAdapter.rebuild(false)
                                tabBarView?.post { webTabBarAdapter.notifyAllTabsNow() }
                            } else {
                                val shownFirstTab = webTabBarAdapter.shownAt(firstTab.position)
                                if (shownFirstTab != null) {
                                    shownAt.groupName = shownFirstTab.groupName
                                    shownAt.groupColor = shownFirstTab.groupColor
                                    group = ArrayList()
                                    group.add(groupHead)
                                    groupMembers = tabItem.groupTabs
                                    if (groupMembers != null) {
                                        groupSize = groupMembers.size
                                        groupIndex = 0
                                        while (groupIndex < groupSize) {
                                            val nextEntry = groupMembers[groupIndex]
                                            groupIndex++
                                            other = nextEntry as WebTabItem
                                            shownItem = webTabBarAdapter.shownAt(other.position)
                                            if (shownItem != null) {
                                                shownItem.groupId = now
                                                other.inGroup = true
                                                group.add(other)
                                            }
                                        }
                                    } else {
                                        head = webTabBarAdapter.shownAt(tabItem.position)
                                        if (head != null) {
                                            head.groupId = now
                                            tabItem.inGroup = true
                                            group.add(tabItem)
                                        }
                                    }
                                    if (from < to) {
                                        to--
                                    }
                                    val otherCopy = WebTabItem()
                                    otherCopy.groupTabs = group
                                    webTabBarAdapter.tabItems?.add(to, otherCopy)
                                    webTabBarAdapter.rebuild(false)
                                    tabBarView?.post { webTabBarAdapter.notifyAllTabsNow() }
                                }
                            }
                        }
                    }
                }
            }
            webViewActivity.tabsState.tabDragMoved = false
        }

        override fun onSwiped(position: Int) {
            if (webViewActivity.tabsState.tabDragging) {
                webViewActivity.tabsState.tabDragging = false
                webViewActivity.tabsState.tabBar?.let { webTabBarAdapter ->
                    val touchTabIndex = webViewActivity.tabsState.touchTabIndex
                    var tabIndex = -1
                    if (touchTabIndex != -1) {
                        webViewActivity.pageTabs.onTabBarItemClick(touchTabIndex, position)
                        return
                    }
                    val tab = webTabBarAdapter.itemAt(position)
                    if (tab != null) {
                        tabIndex =
                            if (tab.groupTabs != null) WebTabBar.groupColor(tab) + 10000 else tab.position
                    }
                    webViewActivity.pageTabs.onTabBarItemClick(tabIndex, position)
                }
            }
        }

        override fun onSwipePos(state: Int) {
            webViewActivity.tabsState.dragTabIndex = state
        }
    }
}

internal fun tabBarScrollToCurrent(webViewActivity: WebViewActivity) {
    val webTabBarAdapter = webViewActivity.tabsState.tabBar
    val barPos = if (webTabBarAdapter == null) 0 else webTabBarAdapter.barPosOf(webViewActivity.currentTabIndex)
    if (webTabBarAdapter == null || barPos == -1) {
        return
    }
    webViewActivity.tabsState.tabBarView?.scrollTo(barPos)
}

internal fun tabAddClick(wa: WebViewActivity): View.OnClickListener {
    fun tabAddedListener(): WebViewActivity.TabAddListener {
        return object : WebViewActivity.TabAddListener {
            override fun onTabAdded(isAdded: Boolean) {
                val webViewActivity = wa
                webViewActivity.pageTabs.onTabAdded(isAdded)
            }
        }
    }
    return View.OnClickListener { view ->
        val webViewActivity = wa
        if (webViewActivity.tabsState.currentFrame == null || webViewActivity.isBusy()) {
            return@OnClickListener
        }
        webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), true, tabAddedListener())
    }
}

internal fun tabBarScrollTo(webViewActivity: WebViewActivity, position: Int, modeParam: Int): Runnable {
    val mode: Int
    mode = modeParam
    return Runnable {
        val webTabBarAdapter = webViewActivity.tabsState.tabBar
        val barPos = if (webTabBarAdapter == null) 0 else webTabBarAdapter.barPosOf(position)
        if (webTabBarAdapter == null || barPos == -1) {
            return@Runnable
        }
        if (mode != 1) {
            webViewActivity.tabsState.tabBarView?.scrollTo(barPos)
            return@Runnable
        }
        val tabItems = webViewActivity.tabsState.tabItems
        val size = if (tabItems != null) tabItems.size else 0
        val tabBarScrollIndex = webViewActivity.dialogsState.tabBarScrollIndex
        if ((tabBarScrollIndex == 0 && webViewActivity.currentTabIndex == size - 1) || (webViewActivity.currentTabIndex == 0 && tabBarScrollIndex == size - 1)) {
            webViewActivity.tabsState.tabBarView?.scrollTo(barPos)
        } else {
            webViewActivity.tabsState.tabBarView?.smoothScrollTo(barPos)
        }
    }
}

internal fun tabBarChangeListener(webViewActivity: WebViewActivity): WebTabBar.ChangeListener {
    fun refreshTabBar() {
        webViewActivity.pageTabs.refreshTabBar(0, true)
        webViewActivity.tabsState.tabBarUpdating = false
    }
    return object : WebTabBar.ChangeListener {
        override fun onChanged() {
            val tabBarView = webViewActivity.tabsState.tabBarView ?: return
            tabBarView.postDelayed(Runnable { refreshTabBar() }, 300L)
        }
    }
}

internal fun tabBarItemRefresh(wa: WebViewActivity, targetIndex: Int = 0) {
    val webViewActivity = wa
    val webTabBarAdapter = webViewActivity.tabsState.tabBar
    if (webTabBarAdapter == null) {
        return
    }
    if (targetIndex != -1) {
        webTabBarAdapter.notifyChanged(targetIndex)
    } else {
        webTabBarAdapter.notifyAllTabs()
    }
}

class BrowserTabBarSubListener(val wa: WebViewActivity) : TabBarSubListener {
    override fun activity(): WebViewActivity {
        return wa
    }

    private fun subTabAddedListener(): WebViewActivity.TabAddListener {
        return object : WebViewActivity.TabAddListener {
            override fun onTabAdded(isAdded: Boolean) {
                val webViewActivity = wa
                webViewActivity.pageTabs.onTabAdded(isAdded)
            }
        }
    }

    internal inner class CloseSubViewTask : Runnable {
        override fun run() {
            val webViewActivity = wa
            webViewActivity.pageTabs.closeTabBarSubView()
        }
    }

    fun onTabPicked(currentTabIndex: Int, refresh: Boolean) {
        val webViewActivity = wa
        if (webViewActivity.tabsState.currentFrame == null || webViewActivity.isBusy()) {
            return
        }
        webViewActivity.currentTabIndex = currentTabIndex
        val webTabBarAdapter: WebTabBar? = if (refresh) webViewActivity.tabsState.tabBar else null
        if (refresh && webTabBarAdapter != null) {
            webTabBarAdapter.selectedPos = webTabBarAdapter.barPosOf(currentTabIndex)
            webTabBarAdapter.shownIndex = currentTabIndex
        }
        webViewActivity.pageTabs.closeTabBarSubView()
        webViewActivity.openInNewTab(WebViewActivity.newTabUrl(), subTabAddedListener())
    }

    fun onTabChecked(index: Int, last: Boolean) {
        val webViewActivity = wa
        if (webViewActivity.tabsState.currentFrame == null || webViewActivity.isBusy() || webViewActivity.tabsState.tabBarUpdating) {
            return
        }
        if (last) {
            webViewActivity.pageTabs.closeTabBarSubView()
        }
        if (index == webViewActivity.currentTabIndex) {
            webViewActivity.runMenuItem(null, 38)
        } else {
            webViewActivity.pageTabs.switchToTab(index)
        }
    }
}

internal fun showTabBarSubView(webViewActivity: WebViewActivity) {
    val webBody = webViewActivity.pageState.webBody
    if (webBody == null) return
    val webTabBarSubView = webViewActivity.tabsState.tabBarSubView ?: return
    webViewActivity.floatingState.overlays?.addView(webTabBarSubView, -1, -1)
    val tabBarSubView = webTabBarSubView
    if (tabBarSubView.popupFrame != null) {
        tabBarSubView.post { tabBarSubView.setOpenTask() }
    }
}

internal fun refreshTabBarTask(wa: WebViewActivity, urlChanged: Boolean = false): Runnable {
    return Runnable {
        val webViewActivity = wa
        webViewActivity.tabsState.tabBar?.let { webTabBarAdapter ->
            webTabBarAdapter.redrawAt(webTabBarAdapter.barPosOf(webViewActivity.currentTabIndex))
        }
        if (urlChanged) {
            webViewActivity.runInBackground(Runnable { refreshFileUrl(webViewActivity) })
        } else {
            webViewActivity.pageState.lastLoadUrl = null
        }
    }
}

class StoreTabThumb(val wa: WebViewActivity, val tabId: Long = 0, val cacheKey: String? = null, val bitmap: android.graphics.Bitmap? = null) : Runnable {

    private fun saveThumbStep(): Runnable {
        return object : Runnable {
            override fun run() {
                val activity = wa
                val tabId = this@StoreTabThumb.tabId
                val cacheKey = this@StoreTabThumb.cacheKey
                val bitmap = this@StoreTabThumb.bitmap
                val context = activity.appContext
                if (context != null && tabId > 0 && isBitmapOk(bitmap)) {
                    val png: ByteArray? = TabSnapshot.encode(bitmap)
                    if (png != null && png.isNotEmpty()) {
                        val args = arrayOf<String?>(tabId.toString())
                        val db = DbTabThumb.get(context).writableDatabase
                        val state = existsWhere(db, "DbTabThumb_table", null, "_uid=?", args)
                        if (state != 0) {
                            val values = ContentValues()
                            values.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.dataNumber())
                            values.put("_uid", tabId)
                            values.put("_tkey", cacheKey)
                            values.put("_thumb", png)
                            if (state == 1) {
                                updateWhere(db, "DbTabThumb_table", values, "_uid=?", args)
                            } else {
                                insert(db, "DbTabThumb_table", values)
                            }
                        }
                    }
                }
                if (!isBitmapOk(bitmap)) return
                // kept in the memory cache, so the overview shows it without reading the database again; the overview
                // open right now (it was opened while this was captured) gets it directly
                ch.opumlabs.opumbrowser.glide.ImageCache.put(TabSnapshot.memoryKey(tabId, cacheKey), bitmap)
                activity.mainHandler?.post { activity.tabsState.composeOverview?.onSnapshot(tabId, bitmap) }
            }
        }
    }

    override fun run() {
        wa.runInBackground(saveThumbStep())
    }
}

internal fun tabBarThumbUpdate(wa: WebViewActivity, bitmap: android.graphics.Bitmap? = null, tabIndex: Int = 0) {
    val webViewActivity = wa
    webViewActivity.tabsState.tabBar?.let { webTabBarAdapter ->
        val barPos = webTabBarAdapter.barPosOf(tabIndex)
        val webTabItem: WebTabItem? = webTabBarAdapter.itemAt(barPos)
        if (webTabItem != null && webTabItem.groupTabs == null) {
            val webTabItem: WebTabItem? = webTabBarAdapter.shownAt(WebTabBar.groupColor(webTabItem))
            webTabBarAdapter.setIcon(webTabItem, barPos, bitmap)
        }
    }
}

/** After a tab was selected: the tab bar and the page state follow once the tab views are back. */
internal fun selectTabShownListener(wa: WebViewActivity, select: Boolean): WebViewActivity.TabViewListener =
    object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            wa.pageTabs.refreshTabBar(if (select) 1 else 2, false)
            wa.refreshAfterPageChange()
        }
    }

internal fun tabMenuDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeTabMenuDialog()
    }
}

internal fun miniTabOverviewDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.pageTabs.closeMiniTabOverview()
        val miniMode = ZoneSettings.tabMiniMode.value
        val fastList = miniMode && ZoneSettings.tabListType.value == 0
        if (miniMode == webViewActivity.tabsState.tabOverviewAnim && fastList == webViewActivity.tabsState.tabOverviewFast) {
            return@OnDismissListener
        }
        if (miniMode) {
            webViewActivity.pageTabs.showMiniTabOverview()
        } else {
            webViewActivity.pageTabs.showTabOverview()
        }
    }
}

class TabBarRefresh(val wa: WebViewActivity) : WebViewActivity.TabViewListener {
    override fun onTabView() {
        wa.pageTabs.refreshTabBar(2, true)
    }
}

internal fun tabDeletedListener(webViewActivity: WebViewActivity): TabDeletedListener {
    return object : TabDeletedListener {
        override fun onDeleted() {
            webViewActivity.rebuildTabs(false)
        }
    }
}

internal fun tabLimitApplied(webViewActivity: WebViewActivity): WebViewActivity.TabLimitListener {
    fun refreshAfterLimit() {
        webViewActivity.pageFind.exit(true)
        webViewActivity.pageTabs.refreshTabBar(2, true)
    }
    return object : WebViewActivity.TabLimitListener {
        override fun onLimitApplied(isChanged: Boolean) {
            if (isChanged) {
                webViewActivity.pageBars.updateTabCountIcons()
                webViewActivity.pageTabs.layoutTabFrames()
                val webCoord = webViewActivity.webCoord ?: return
                webCoord.post { refreshAfterLimit() }
            }
        }
    }
}

internal fun tabOverviewDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.pageTabs.closeTabOverview()
        val miniMode = ZoneSettings.tabMiniMode.value
        val fastList = miniMode && ZoneSettings.tabListType.value == 0
        if (miniMode != webViewActivity.tabsState.tabOverviewAnim || fastList != webViewActivity.tabsState.tabOverviewFast) {
            if (miniMode) {
                webViewActivity.pageTabs.showMiniTabOverview()
            } else {
                webViewActivity.pageTabs.showTabOverview()
            }
        }
    }
}

fun WebViewActivity.openInNewTab(url: String?, tabAddListener: TabAddListener?) {
    pageTabs.addTabImpl(null, url, true, true, true, tabAddListener)
}

fun WebViewActivity.goToNextTab() {
    if (tabsState.tabSwipeState != 0) return
    val tabs = tabsState.tabItems ?: return
    if (tabs.size < 2) return
    val coord: MyWebCoord? = if ((ZtwoSettings.tabLoop.value || currentTabIndex < tabs.size - 1)) webCoord else null
    if ((ZtwoSettings.tabLoop.value || currentTabIndex < tabs.size - 1) && coord != null) {
        coord.post(swipeToNextTab(this))
    }
}

fun WebViewActivity.hasPrevTab(): kotlin.Boolean {
    return ZtriSettings.lastSwipe.value && currentTabIndex > 0 && (tabsState.tabItems?.size ?: 0) > 1
}

fun WebViewActivity.otherTabItemAt(currentTabIndex: Int): WebTabItem? {
    try {
        val tabItems = tabsState.tabItems
        if (tabItems == null || tabItems.size < 2 || currentTabIndex <= 0 || currentTabIndex >= tabItems.size) {
            return null
        }
        return tabItems[currentTabIndex]
    } catch (_: Exception) {
        return null
    }
}

fun WebViewActivity.trimOldTabs() {
    var oldestTab: Long = 0
    var webCoord: MyWebCoord? = null
    var tabs: ArrayList<WebTabItem?>? = null
    tabs = if (ZtwoSettings.tabMemory.value < 3) null else tabsState.tabItems
    if (ZtwoSettings.tabMemory.value < 3 || tabs == null || tabs.size <= ZtwoSettings.tabMemory.value) {
        oldestTab = 0
    } else {
        try {
            val list = tabsState.tabUsageOrder
            if (list.isNullOrEmpty()) {
                oldestTab = 0
            } else {
                oldestTab = list[0]
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityTabBarHandlers.trimOldTabs", e)
        }
    }
    webCoord = if (oldestTab == 0L) null else this.webCoord
    if (oldestTab == 0L || webCoord == null) {
        return
    }
    webCoord.post(TrimOldTabs(this, oldestTab))
}

fun WebViewActivity.touchTabUsage(currentTabIndex: Int) {
    val tab = tabItemAt(currentTabIndex)
    if (tab == null) {
        tabsState.tabUsageOrder = null
        return
    }
    try {
        if (ZtwoSettings.tabMemory.value < 3) {
            tab.lastUsed = System.currentTimeMillis()
            DbBookTab.setLastUsed(appContext, tab.uid, tab.lastUsed)
            tabsState.tabUsageOrder = null
            return
        }
        val list = tabsState.tabUsageOrder
        if (list == null) {
            tabsState.tabUsageOrder = ArrayList()
        } else {
            val lastUsed = tab.lastUsed
            if (lastUsed != 0L) {
                list.remove(lastUsed)
            }
        }
        val now = System.currentTimeMillis()
        tab.lastUsed = now
        DbBookTab.setLastUsed(appContext, tab.uid, now)
        tabsState.tabUsageOrder?.add(now)
        val keepCount = min(ZtwoSettings.tabMemory.value, tabsState.tabItems?.size ?: 0)
        val size = tabsState.tabUsageOrder?.size ?: 0
        if (size > keepCount) {
            tabsState.tabUsageOrder = tabsState.tabUsageOrder?.subList(size - keepCount, size)
        }
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityTabBarHandlers.touchTabUsage", e)
    }
}

fun WebViewActivity.tabItemAt(currentTabIndex: Int): WebTabItem? {
    try {
        val tabItems = tabsState.tabItems
        if (tabItems == null || currentTabIndex < 0 || currentTabIndex >= tabItems.size) {
            return null
        }
        return tabItems[currentTabIndex]
    } catch (_: Exception) {
        return null
    }
}

fun WebViewActivity.forgetTabItem(webTabItem: WebTabItem?) {
    if (ZtwoSettings.tabMemory.value < 3 || webTabItem == null || webTabItem.lastUsed == 0L) {
        return
    }
    try {
        val list = tabsState.tabUsageOrder
        if (list.isNullOrEmpty()) {
            return
        }
        tabsState.tabUsageOrder?.remove(webTabItem.lastUsed)
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityTabBarHandlers.forgetTabItem", e)
    }
}

internal fun storeTabPreviewTask(wa: WebViewActivity, nestView: ch.opumlabs.opumbrowser.web.WebNestView? = null, tabId: Long = 0, cacheKey: String? = null, f12fi: android.graphics.Bitmap? = null, canvas: android.graphics.Canvas? = null) {
    val webViewActivity = wa
    val page = nestView
    val bitmap = f12fi
    if (canvas == null || !isBitmapOk(bitmap) || page == null || page.isNotLive()) {
        return
    }
    page.shade.drawBackdropOnce = isDarkBars(page.startPage)
    page.swipeOffset = 0.0f
    page.shade.shadeAlpha = 0
    try {
        page.draw(canvas)
        // a page that has not drawn yet gives a blank picture: keep the older snapshot instead
        if (TabSnapshot.isBlank(bitmap)) return
        webViewActivity.webCoord?.post(StoreTabThumb(webViewActivity, tabId = tabId, cacheKey = cacheKey, bitmap = bitmap))
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityTabBarHandlers.storeTabPreviewTask", e)
    } catch (_: OutOfMemoryError) {
    }
}

class TabEditDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        val webViewActivity = wa
        val dialogTabEdit = webViewActivity.dialogsState.tabEditDialog ?: return
        dialogTabEdit.dismiss()
        webViewActivity.dialogsState.tabEditDialog = null
    }
}

fun WebViewActivity.nextTabInsertIndex(grouped: kotlin.Boolean): Int {
    val currentTabIndex = this.currentTabIndex
    var index = currentTabIndex + 1
    val items: ArrayList<WebTabItem?>? = if (TtsSettings.tabLast.value) tabsState.tabItems else null
    if (TtsSettings.tabLast.value && items != null) {
        if (!grouped) {
            return items.size
        }
        val currentTab = tabItemAt(currentTabIndex)
        val tabs: ArrayList<WebTabItem?>? = if (currentTab != null && currentTab.groupId != 0L) tabsState.tabItems else null
        if (currentTab != null && currentTab.groupId != 0L && tabs != null && index >= 0 && index < tabs.size) {
            val groupId = currentTab.groupId
            val size = tabs.size
            var lastInGroup = index
            while (index < size) {
                (tabs[index])?.let { tab ->
                    if (tab.groupId != groupId) {
                        return index
                    }
                    lastInGroup = index
                }
                index++
            }
            return lastInGroup
        }
    }
    return index
}

fun WebViewActivity.bindFrameToTab() {
    if (pageState.pullView != null || webCoord == null || currentPage == null) {
        return
    }
    tabItemAt(currentTabIndex)?.let { currentTab ->
        val webNestFrame = tabsState.currentFrame
        currentTab.webFrame = webNestFrame
        webNestFrame?.setTabUid(currentTab.uid)
    }
    pageTabs.layoutTabFrames()
}

fun WebViewActivity.pageUrlForTab(): String? {
    val currentPage = this.currentPage ?: return null
    var url = currentPage.url
    if (url.isNullOrEmpty()) {
        url = this.currentPage?.validPageUrl
        val currentTab: WebTabItem? = if (url.isNullOrEmpty()) tabItemAt(currentTabIndex) else null
        if (url.isNullOrEmpty() && currentTab != null) {
            return currentTab.tabUrl
        }
    }
    return url
}

fun WebViewActivity.rebuildTabs(keepCurrent: kotlin.Boolean): kotlin.Boolean {
    var found = false
    if (webCoord == null || pageState.rebuildTabsBusy) {
        return false
    }
    // no second rebuild until the next turn (the tabs are saved in the background meanwhile)
    pageState.rebuildTabsJob = startJob { nextTurn() }
    val tabs: ArrayList<WebTabItem?>? = if (currentPage != null) tabsState.tabItems else null
    if (currentPage != null && tabs != null && tabs.isNotEmpty()) {
        finishProgress()
        pageFind.exit(true)
        val tabItems = tabsState.tabItems.orEmpty()
        for (tab in tabItems) {
            val webNestFrame: WebNestFrame? = if (tab != null) tab.webFrame else null
            if (tab != null && webNestFrame != null) {
                if (webNestFrame.destroyFrame(currentPage)) {
                    currentPage = null
                }
                tab.webFrame = null
            }
        }
        saveOpenTabsTask(this, keepCurrent).run()
        found = true
    }
    return found
}

fun WebViewActivity.detachFrame(webNestFrame: WebNestFrame?) {
    if (pageLayout != null) {
        try {
            val visibility = (webNestFrame ?: return).visibility != View.GONE
            if (webNestFrame.splitSide) {
                // a split's other half leaves the screen: its page goes quiet like any page that is not shown
                webNestFrame.splitSide = false
                webNestFrame.pageValid?.let { page ->
                    page.setWebViewClient(ch.opumlabs.opumbrowser.main.MainUtil.quietWebClient)
                    page.webChromeClient = null
                    page.setDownloadListener(null)
                    WebViewActivity.pauseMedia(page)
                }
            }
            webNestFrame.trimAfter(visibility)
            if (visibility) {
                webNestFrame.setVisibility(View.GONE)
            }
            webNestFrame.refreshPage()
            pageLayout?.removeViewInLayout(webNestFrame)
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityTabBarHandlers.detachFrame", e)
        }
    }
}
