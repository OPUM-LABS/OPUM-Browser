package ch.opumlabs.opumbrowser.web

import android.view.View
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
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBarIcons
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.PopMenuItem
import java.util.ArrayList

// The tab bar: binding and tinting it, its items, the tab menu and the bar's sub view.

fun PageTabs.bindTabBar(themeColor: Int, themeLight: Int) {
    with(wa) {
        if (barsState.touchFrame == null || tabsState.tabBarView == null) {
            return
        }
        this.tabsState.tabBar = WebTabBar(appContext, tabsState.tabItems, currentTabIndex, onStartPage, themeColor, themeLight, tabBarListener(this))
        val webTabBarAdapter = this.tabsState.tabBar
        val tabBar = tabsState.tabBarView ?: return
        webTabBarAdapter?.composeBar = tabBar
        tabBar.adapter = webTabBarAdapter
        tabBar.dragListener = tabDragListener(this)
        tintTabBar(themeColor, themeLight, false)
        if (currentTabIndex > 2) {
            tabsState.tabBarView?.postDelayed(Runnable { tabBarScrollToCurrent(this) }, 100L)
        }

    }
}

fun PageTabs.refreshTabBar(scrollPos: Int, force: kotlin.Boolean) {
    with(wa) {
        clampTabIndex()
        if (currentPage == null || tabsState.tabBarView == null || tabsState.tabBar == null || tabsState.tabItems == null) {
            return
        }
        val currentTabIndex = this.currentTabIndex
        val pageColor = pageThemeColor()
        val pageLight = pageThemeLight()
        tabsState.tabBar?.applyTint(tabsState.tabItems, currentTabIndex, onStartPage, pageColor, pageLight, force)
        tintSideButton(pageColor, pageLight)
        var size = 0
        val tabs: ArrayList<WebTabItem?>? = if (scrollPos != 0) tabsState.tabItems else null
        if (scrollPos != 0 && tabs != null) {
            size = tabs.size
        }
        if (size > 2) {
            tabsState.tabBarView?.postDelayed(tabBarScrollTo(this, currentTabIndex, scrollPos), 100L)
        }

    }
}

fun PageTabs.tabBarItemAtTouch(): Int {
    with(wa) {
        val touchTabIndex = tabsState.touchTabIndex
        if (touchTabIndex != -1) {
            return touchTabIndex
        }
        this.tabsState.tabBar?.let { webTabBarAdapter ->
            val int = tabsState.touchDownX.toInt()
            val touchY = gestureState.touchDownY.toInt()
            val tabBar = tabsState.tabBarView
            val position = if (tabBar == null) -1 else tabBar.tabAt(int, touchY)
            val tab = if (position == -1) null else webTabBarAdapter.itemAt(position)
            if (tab != null) {
                return if (tab.groupTabs != null) WebTabBar.groupColor(tab) + 10000 else tab.position
            }
        }
        return -1

    }
}

fun PageTabs.removeTabBarSubView() {
    with(wa) {
        val webTabBarSubView = tabsState.tabBarSubView ?: return
        webTabBarSubView.release()
        pageState.webBody?.let { webBody ->
            floatingState.overlays?.removeView(tabsState.tabBarSubView)
        }
        tabsState.tabBarSubView = null

    }
}

fun PageTabs.showTabMenu(view: View?, groupStart: Int, position: Int, isGroup: kotlin.Boolean) {
    with(wa) {
        if (floatingState.popupMenu == null) {
            pageButtons.closeFloatingPopupMenu()
            if (view != null) {
                val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                val tabItems = tabsState.tabItems
                if (tabItems != null && tabItems.size > 1) {
                    if (groupStart != -1) {
                        popMenuItems.add(PopMenuItem(0, AppR.string.group_other_tab))
                    }
                    if (!isGroup || (tabsState.tabBar?.count() ?: 0) > 1) {
                        popMenuItems.add(PopMenuItem(1, AppR.string.delete_other_tab))
                    }
                    popMenuItems.add(PopMenuItem(2, AppR.string.delete_all_tab))
                }
                popMenuItems.add(PopMenuItem(3, AppR.string.new_url))
                popMenuItems.add(PopMenuItem(4, AppR.string.group_url))
                popMenuItems.add(PopMenuItem(5, AppR.string.back_url))
                if (!isGroup) {
                    popMenuItems.add(PopMenuItem(6, AppR.string.copy_url))
                    popMenuItems.add(PopMenuItem(7, AppR.string.share_url))
                    popMenuItems.add(PopMenuItem(8, AppR.string.open_with))
                    // split screen: the current tab opens the split sheet, another tab joins the current one
                    val pressed = tabsState.tabBar?.shownAt(position)
                    val current = tabItemAt(currentTabIndex)
                    if (pressed != null && current != null) {
                        if (pressed.uid == current.uid) {
                            popMenuItems.add(PopMenuItem(10, AppR.string.split_screen))
                        } else if (pressed.splitTab == null && current.splitTab == null) {
                            popMenuItems.add(PopMenuItem(9, AppR.string.split_with_tab))
                        }
                    }
                }
                val popupMenu = MyPopupMenu(
                    this,
                    pageState.webBody,
                    view,
                    popMenuItems,
                    ColorUtil.isDarkPage(onStartPage),
                    tabPopupListener(this, groupStart, position, isGroup)
                )
                floatingState.popupMenu = popupMenu
                this.popupMenu = popupMenu
                val webCoord = this.webCoord ?: return
                webCoord.post { popupMenuClosed(this) }
            }
        }

    }
}

fun PageTabs.tintTabBar(barColor: Int, themeLight: Int, apply: kotlin.Boolean) {
    with(wa) {
        var barColor = barColor
        var themeLight = themeLight
        if (barsState.touchFrame == null || tabsState.tabBar == null) {
            return
        }
        tintSideButton(barColor, themeLight)
        if ((apply == true)) {
            val webTabBarAdapter = tabsState.tabBar ?: return
            val currentTabIndex = this.currentTabIndex
            val onStartPage = this.onStartPage
            if (isDarkBarIcons(barColor, onStartPage)) {
                barColor = 0
                themeLight = 0
            }
            val list = webTabBarAdapter.shownItems
            if (list == null || currentTabIndex < 0 || currentTabIndex >= list.size) {
                return
            }
            val darkPage = ColorUtil.isDarkPage(onStartPage)
            if (webTabBarAdapter.shownIndex == currentTabIndex && webTabBarAdapter.darkPage == darkPage && webTabBarAdapter.barColor == barColor) {
                return
            }
            webTabBarAdapter.selectedPos = webTabBarAdapter.barPosOf(currentTabIndex)
            webTabBarAdapter.shownIndex = currentTabIndex
            webTabBarAdapter.darkPage = darkPage
            webTabBarAdapter.barColor = barColor
            webTabBarAdapter.tintColor = if (barColor != 0) themeLight else 0
            webTabBarAdapter.tintMode = ColorUtil.barTint(barColor, onStartPage)
            webTabBarAdapter.redrawAll()
            webTabBarAdapter.notifyAllTabs()
        }

    }
}

fun PageTabs.closeTabBarSubView() {
    with(wa) {
        val webTabBarSubView = tabsState.tabBarSubView ?: return
        val popupFrame = webTabBarSubView.popupFrame
        if (popupFrame == null) {
            webTabBarSubView.release()
        } else {
            popupFrame.setOpen(
                webTabBarSubView.anchorPos,
                webTabBarSubView.frameSize,
                false,
                webTabBarSubView.removeTabBarSubViewStep()
            )
        }

    }
}

fun PageTabs.onTabBarItemClick(touchTabIndex: Int, targetIndex: Int) {
    with(wa) {
        if (touchTabIndex == -1 || tabsState.tabBarUpdating) {
            return
        }
        if (touchTabIndex == currentTabIndex) {
            runMenuItem(null, 38)
            return
        }
        if (touchTabIndex < 10000) {
            switchToTab(touchTabIndex)
            return
        }
        showTabGroupDeleteDialog(touchTabIndex - 10000)
        if (tabsState.tabBar != null) {
            webCoord?.post { tabBarItemRefresh(this, targetIndex = targetIndex) }
        }

    }
}

fun PageTabs.refreshTabBarItems(scrollIndex: Int) {
    with(wa) {
        val webTabBarAdapter: WebTabBar? = tabsState.tabBar
        val tabs: ArrayList<WebTabItem?>? = tabsState.tabItems
        if (tabsState.tabBarView == null || webTabBarAdapter == null || tabs == null) {
            tabsState.tabBarUpdating = false
        } else {
            tabsState.tabBarUpdating = true
            webTabBarAdapter.updateList(tabs, currentTabIndex, scrollIndex, false, tabBarChangeListener(this))
        }

    }
}
