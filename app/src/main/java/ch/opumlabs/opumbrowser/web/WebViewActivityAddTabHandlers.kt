package ch.opumlabs.opumbrowser.web

import android.animation.ValueAnimator
import android.view.View
import ch.opumlabs.opumbrowser.db.DbUtil.insert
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
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.insertTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.newUid
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.prevUid
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.setGroup
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.setParent
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.updateParents
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.UrlUtil.hostNameOf
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestFrame.BackAnimUpdate
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabViewListener
import java.lang.Exception
import java.util.ArrayList

/** The back tab is in place: [nestView] opens [backTabUrl] and the current frame shows the shade animation. */
internal fun WebViewActivity.releaseBackTab(nestView: WebNestView, backTabUrl: String?) {
    val webNestFrame = tabsState.currentFrame ?: return
    nestView.openUrl(backTabUrl, pageState.pageUrl)
    if (webNestFrame.backAnim == null) {
        webNestFrame.cancelAddAnim()
        if (webNestFrame.width != 0 || ((webNestFrame.parent as? View)?.width ?: 0) != 0) {
            webNestFrame.shade.ensureShadePaints()
            val distance = MainApp.dp48 shl 1
            webNestFrame.backAnimValue = 0
            webNestFrame.backAnimRunning = false
            val backAnim = ValueAnimator.ofInt(0, distance)
            webNestFrame.backAnim = backAnim
            backAnim.duration = 600L
            backAnim.addUpdateListener(webNestFrame.BackAnimUpdate())
            backAnim.addListener(webNestFrame.drawShadeAnimListener())
            backAnim.start()
        }
    }
    pageBars.updateTabCountIcons()
    pageTabs.refreshTabBar(0, true)
    tabsState.lastPageNoticeShown = false
}

/**
 * "New tab" in a group of the tab overview: takes over the overview's list ([list], current tab at [position]), then adds a
 * new tab right after the group (the `inGroup` path keeps it next to the group's tabs) and makes it join group [groupId]
 * with [name] and [colour] ([WebTabsState.nextTabGroup], used by `insertTabItem`). Works for a new, empty group too.
 */
fun WebViewActivity.addTabToGroupFromOverview(list: ArrayList<WebTabItem?>?, position: Int, groupId: Long, name: String?, colour: Int) {
    pageTabs.closeTabOverview()
    val coord = webCoord ?: return
    val activity = this
    coord.post {
        val add = {
            activity.tabsState.nextTabGroup = Triple(groupId, name, colour)
            activity.pageTabs.addTabImpl(null, WebViewActivity.newTabUrl(), true, true, false, object : WebViewActivity.TabAddListener {
                override fun onTabAdded(isAdded: Boolean) {
                    activity.tabsState.nextTabGroup = null
                    activity.pageTabs.onTabAdded(isAdded)
                }
            })
        }
        if (!list.isNullOrEmpty()) {
            activity.pageTabs.setTabList(list, position)
            activity.pageTabs.reloadTabViews(object : WebViewActivity.TabViewListener { override fun onTabView() = add() })
        } else {
            add()
        }
    }
}

/** Inserts a tab into the list (main thread only) and queues its rows ([TabWrites]); returns its index. */
fun WebViewActivity.insertTabItem(insertAt: Int, tabUrl: String?, webNestFrame: WebNestFrame?, wasInGroup: kotlin.Boolean, newGrouped: kotlin.Boolean): Int {
    try {
        val wasGrouped: kotlin.Boolean
        val grouped: kotlin.Boolean
        if (tabsState.tabItems == null) {
            tabsState.replaceTabs(ArrayList())
            wasGrouped = false
            grouped = false
        } else {
            wasGrouped = (wasInGroup) == true
            grouped = (newGrouped) == true
        }
        val backItem: WebTabItem?
        if (webNestFrame != null) {
            backItem = webNestFrame.backItem
            webNestFrame.backItem = null
        } else {
            backItem = null
        }
        var currentTabIndex = -1
        if (backItem != null && backItem.groupId != 0L) {
            val tab = tabItemAt(backItem.position - 1)
            if (tab != null && tab.groupId == backItem.groupId) {
                currentTabIndex = backItem.position - 1
            } else {
                val backNeighbour = tabItemAt(backItem.position)
                if (backNeighbour != null && backNeighbour.groupId == backItem.groupId) {
                    currentTabIndex = backItem.position
                }
            }
        }
        if (currentTabIndex == -1) {
            currentTabIndex = insertAt - 1
        }
        val currentItem = tabItemAt(currentTabIndex)
        var now: Long = 0
        var groupName: String? = null
        var groupColor = 0
        var groupTab = false
        if (currentItem != null) {
            var updated = false
            if (backItem != null && backItem.groupId != 0L) {
                if (currentItem.groupId == 0L) {
                    currentItem.groupId = backItem.groupId
                    currentItem.groupName = backItem.groupName
                    currentItem.groupColor = backItem.groupColor
                    updated = true
                }
            }
            now = currentItem.groupId
            groupName = currentItem.groupName
            groupColor = currentItem.groupColor
            if (grouped && now == 0L) {
                now = System.currentTimeMillis()
                currentItem.groupId = now
                updated = true
            }
            if (updated) {
                val groupUid = currentItem.uid
                val groupId = now
                TabWrites.run(appContext, "insertTabItem.group") { context -> setGroup(context, groupUid, groupId) }
            }
            groupTab = wasGrouped || grouped
        }
        val tabs = tabsState.tabItems ?: return 0
        var size = insertAt
        if (groupTab && now != 0L) {
            while (size < tabs.size) {
                val lastTab = tabs[size]
                if (lastTab != null && lastTab.groupId != now) {
                    break
                }
                size++
            }
        }
        if (size > tabs.size) {
            size = tabs.size
        }
        val webTabItem = if (backItem != null) backItem else WebTabItem()
        var tabTitle = webTabItem.tabTitle
        if (tabTitle.isNullOrEmpty()) {
            if (START_URL == tabUrl) {
                tabTitle = "OPUM Browser"
            } else {
                tabTitle = hostNameOf(tabUrl, true)
            }
        }
        if (groupTab || now != 0L) {
            webTabItem.groupId = now
            webTabItem.groupName = groupName
            webTabItem.groupColor = groupColor
        }
        // "New tab" in a group of the tab overview (also a brand-new, still empty group)
        tabsState.nextTabGroup?.let { forcedGroup ->
            tabsState.nextTabGroup = null
            webTabItem.groupId = forcedGroup.first
            webTabItem.groupName = forcedGroup.second
            webTabItem.groupColor = forcedGroup.third
        }
        webTabItem.uid = DbBookTab.newUid((tabsState.tabItems))
        webTabItem.parentId = DbBookTab.prevUid(size, (tabsState.tabItems))
        webTabItem.position = size
        webTabItem.tabUrl = tabUrl
        webTabItem.tabTitle = tabTitle
        webTabItem.deskMode = BrowserSettings.deskLock.value
        webTabItem.webFrame = webNestFrame
        webNestFrame?.setTabUid(webTabItem.uid)
        val row = TabWrites.rowOf(webTabItem)
        val secret = SyncSettings.secretMode.value
        TabWrites.run(appContext, "insertTabItem.insert") { context -> insertTab(context, row, secret) }
        // a closed split brought back (Undo): its other half comes back with it
        if (webTabItem.splitTab != null) writeSplit(webTabItem)
        val next = tabItemAt(size)
        if (next != null && next.parentId != webTabItem.uid) {
            next.parentId = webTabItem.uid
            val childUid = next.uid
            val parentUid = webTabItem.uid
            TabWrites.run(appContext, "insertTabItem.parent") { context -> setParent(context, childUid, parentUid) }
        }
        if (size >= tabs.size) {
            tabs.add(webTabItem)
        } else {
            tabs.add(size, webTabItem)
        }
        var position = size + 1
        if (position < tabs.size) {
            val tabItemsSize = tabs.size
            var prevUid = DbBookTab.prevUid(position, (tabsState.tabItems))
            var reparented: ArrayList<WebTabItem?>? = null
            while (position < tabItemsSize) {
                (tabs[position])?.let { tab ->
                    val changed = tab.parentId != prevUid
                    tab.parentId = prevUid
                    tab.position = position
                    prevUid = tab.uid
                    if (changed) {
                        if (reparented == null) {
                            reparented = ArrayList()
                        }
                        val copy = WebTabItem()
                        copy.uid = tab.uid
                        copy.parentId = tab.parentId
                        reparented.add(copy)
                    }
                }
                position++
            }
            val rows = reparented
            if (!rows.isNullOrEmpty()) {
                TabWrites.run(appContext, "insertTabItem.parents") { context -> DbBookTab.updateParents(context, rows) }
            }
        }
        return size
    } catch (_: Exception) {
        return 0
    }
}

internal fun tabAddFailed(webViewActivity: WebViewActivity): WebViewActivity.TabAddListener {
    return object : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            if (isAdded) {
                return
            }
            webViewActivity.destroyPendingPage()
        }
    }
}

internal fun tabAddFailedReset(webViewActivity: WebViewActivity): WebViewActivity.TabAddListener {
    return object : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            webViewActivity.tabsState.pendingTabUrl = null
            if (isAdded) {
                return
            }
            webViewActivity.destroyPendingPage()
        }
    }
}

internal fun tabAddDone(webViewActivity: WebViewActivity): WebViewActivity.TabAddListener {
    return object : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            webViewActivity.pageTabs.onTabAdded(isAdded)
        }
    }
}
