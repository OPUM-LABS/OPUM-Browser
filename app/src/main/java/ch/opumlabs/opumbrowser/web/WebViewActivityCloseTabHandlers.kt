package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.webkit.DownloadListener
import androidx.appcompat.widget.AppCompatTextView
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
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
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteTabs
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.insertTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.updateParents
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem.DelItemListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackItem
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.applyDarkSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.homePageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabViewListener
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList

internal fun tabUndoReload(wa: WebViewActivity, switchFrame: ch.opumlabs.opumbrowser.web.WebNestFrame? = null, switchIndex: Int = 0): WebViewActivity.TabViewListener {
    return object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            val webViewActivity = wa
            switchFrame?.let { webNestFrame ->
                webViewActivity.pageTabs.offerTabUndo(webNestFrame)
            }
            webViewActivity.pageTabs.refreshTabBarItems(switchIndex)
        }
    }
}

class TabDeleteListenerTask(val wa: WebViewActivity, val tabDeleteListenerTabItem: WebTabItem? = null) : Runnable {

    private fun deleteTabStep(): Runnable {
        fun tabBarRefreshedListener(): WebViewActivity.TabViewListener {
            fun closeDeleteItem() {
                val webViewActivity = wa
                webViewActivity.closeDeleteItemDialog()
            }
            return object : WebViewActivity.TabViewListener {
                override fun onTabView() {
                    val webViewActivity = wa
                    webViewActivity.pageTabs.refreshTabBar(2, true)
                    val webCoord = wa.webCoord ?: return
                    webCoord.post { closeDeleteItem() }
                }
            }
        }
        return Runnable {
            val webViewActivity = wa
            val tabViewListener = tabBarRefreshedListener()
            webViewActivity.pageTabs.reloadTabViews(tabViewListener)
        }
    }

    override fun run() {
        val webViewActivity = wa
        val tabDeleteListenerTabItem = this@TabDeleteListenerTask.tabDeleteListenerTabItem ?: return
        tabDeleteListenerTabItem.uid = System.currentTimeMillis()
        tabDeleteListenerTabItem.parentId = -1L
        tabDeleteListenerTabItem.position = 0
        tabDeleteListenerTabItem.groupId = 0L
        tabDeleteListenerTabItem.groupName = null
        tabDeleteListenerTabItem.groupColor = 0
        // the kept tab becomes the only one: all rows go, its row comes back
        val row = TabWrites.rowOf(tabDeleteListenerTabItem)
        val secret = SyncSettings.secretMode.value
        TabWrites.run(webViewActivity.appContext, "TabDeleteListenerTask") { context ->
            DbBookTab.clearOpen(context, secret)
            insertTab(context, row, secret)
        }
        val tabItems: ArrayList<WebTabItem?> = ArrayList()
        webViewActivity.tabsState.replaceTabs(tabItems)
        tabItems.add(tabDeleteListenerTabItem)
        webViewActivity.currentTabIndex = 0
        webViewActivity.pageTabs.clampTabIndex()
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post(deleteTabStep())
    }
}

/** Downloads started on a reloaded page go to the browser's download handling. */
internal fun reloadDownloadListener(activity: WebViewActivity): DownloadListener =
    DownloadListener { url, _, contentDisposition, mimeType, contentLength ->
        activity.onPageDownload(url, contentDisposition, mimeType, contentLength, true)
    }

/**
 * Attaches the current tab's frame and page again (also after a renderer crash), one main-thread turn per step: frame,
 * page settings / clients, layout, then the page loads and [tabViewListener] hears it.
 */
internal suspend fun WebViewActivity.reattachTabViews(tabViewListener: WebViewActivity.TabViewListener?) {
    nextTurn()
    val tab: WebTabItem? = if (tabsState.currentFrame != null && currentPage != null) tabItemAt(currentTabIndex) else null
    if (tabsState.currentFrame != null && currentPage != null && tab != null) {
        var webNestFrame = tab.webFrame
        if (webNestFrame == null) {
            webNestFrame = pageTabs.createTabFrame(tab.uid, tab.tabUrl, tab.deskMode, true)
            tab.webFrame = webNestFrame
        }
        webNestFrame.ensureCurrentPage()?.let { page ->
            tabsState.currentFrame = tab.webFrame
            currentPage = page
        }
    }
    nextTurn()
    val page: WebNestView? = if (tabsState.currentFrame == null) null else currentPage
    if (tabsState.currentFrame != null && page != null) {
        if (!page.hasSetting) {
            pageUrlForTab()
            applyWebSettings(currentPage, 0)
            nextTurn()
            addJsBridge(currentPage)
            nextTurn()
            WebViewActivity.applyDarkSettings(currentPage)
            nextTurn()
            attachPageListeners(tabsState.currentFrame, currentPage, 0)
        } else {
            page.setWebViewClient(BrowserWebViewClient(this))
            currentPage?.webChromeClient = BrowserChromeClient(this)
            currentPage?.setDownloadListener(reloadDownloadListener(this))
        }
    }
    nextTurn()
    if (tabsState.currentFrame != null && currentPage != null) {
        pageTabs.layoutTabFrames()
    }
    nextTurn()
    val webNestFrame = tabsState.currentFrame
    if (webNestFrame != null && currentPage != null) {
        webNestFrame.shade.clearBackdrop()
        if (webNestFrame.swipeOffset.compareTo(0.0f) != 0 || webNestFrame.pageX.compareTo(0.0f) != 0) {
            webNestFrame.swipeOffset = 0.0f
            webNestFrame.pageX = 0.0f
            webNestFrame.invalidate()
        }
        tabsState.currentFrame?.syncAddPage(false)
        tabsState.currentFrame?.setVisibility(View.VISIBLE)
        loadPageUrl(pageUrlForTab(), false, true)
        checkPageLanguage(true)
        pageBars.updateTabCountIcons()
        tabsState.lastPageNoticeShown = false
    }
    tabViewListener?.onTabView()
}

internal fun tabUndoSnackbar(wa: WebViewActivity, undoFrame: ch.opumlabs.opumbrowser.web.WebNestFrame? = null): Runnable {
    fun undoSnackbarListener(): SnackbarListener {
        fun restoreClosedTab() {
            val webViewActivity = wa
            val webNestFrame = webViewActivity.tabsState.tabUndoSnackbarFrame
            webViewActivity.tabsState.tabUndoSnackbarFrame = null
            if (webNestFrame == null || !webNestFrame.alive) return
            val page = webNestFrame.ensureCurrentPage() ?: return
            webNestFrame.resetOffsets()
            webNestFrame.syncAddPage(true)
            webNestFrame.setVisibility(View.VISIBLE)
            val backItem = webNestFrame.backItem
            if (backItem == null || backItem.groupId == 0L) {
                webViewActivity.addTabPlain(webNestFrame, page.url, true, null)
            } else {
                webViewActivity.addTabInGroup(webNestFrame, page.url, true, null)
            }
            webViewActivity.tabsState.tabBarSubView?.post(tabUndoSnackbarTask(webViewActivity))
        }
        return object : SnackbarListener {
            override fun onSecond() {
            }

            override fun onDismissed() {
                wa.tabsState.tabBarSubView?.closedItem = null
            }

            override fun onFirst() {
                val webViewActivity = wa
                val tabUndoSnackbar = webViewActivity.tabsState.tabUndoSnackbar
                if (tabUndoSnackbar == null) return
                val snackItem = tabUndoSnackbar.snackItem ?: return
                webViewActivity.tabsState.tabUndoSnackbarFrame = snackItem.frame
                val webCoord = webViewActivity.webCoord ?: return
                webCoord.post { restoreClosedTab() }
            }

            override fun onDismiss() {
                wa.tabsState.tabUndoSnackbar = null
            }
        }
    }
    return Runnable {
        val viewGroup: ViewGroup?
        val webViewActivity = wa
        val webNestFrame = undoFrame
        if (webNestFrame == null) {
            return@Runnable
        }
        val snackItem = SnackItem()
        snackItem.frame = webNestFrame
        var attached = false
        webViewActivity.pageButtons.updateUpButton(false)
        webViewActivity.closeAllSnackbars()
        val webTabBarSubView = webViewActivity.tabsState.tabBarSubView
        if (webTabBarSubView == null) {
            viewGroup = webViewActivity.webCoord
        } else {
            val popupFrame = webTabBarSubView.popupFrame
            if (popupFrame != null && !popupFrame.isClosed) {
                attached = true
                viewGroup = webTabBarSubView
            } else {
                viewGroup = webViewActivity.webCoord
            }
        }
        val snackbarParent = viewGroup
        val toastBar = MySnackbar(webViewActivity)
        webViewActivity.tabsState.tabUndoSnackbar = toastBar
        toastBar.setAppBarView(webViewActivity.barsState.barScroll)
        if (attached) {
            webViewActivity.tabsState.tabUndoSnackbar?.elevation = MainApp.dp16.toFloat()
        }
        webViewActivity.tabsState.tabUndoSnackbar?.snackItem = snackItem
        val tabUndoSnackbar = webViewActivity.tabsState.tabUndoSnackbar ?: return@Runnable
        val undelete = AppR.string.undo_action
        val undoSnackbarListener: SnackbarListener = undoSnackbarListener()
        // the closed tab's title and favicon (2026-12-08), "A | B" for a split
        webNestFrame.backItem?.let { tab ->
            val own = WebViewActivity.tabTitleFor(webViewActivity, tab).orEmpty()
            val side = tab.splitTab
            val title = if (side == null) own else {
                val other = WebViewActivity.tabTitleFor(webViewActivity, side).orEmpty()
                if (tab.splitHeadFirst) "$own | $other" else "$other | $own"
            }
            val url = tab.tabUrl
            val start = START_URL == url
            // the closed page's own icon, else the icon cache (a page just opened may not be in it yet)
            val icon = if (start || url.isNullOrEmpty() || url.startsWith("file:///") || url.startsWith("/data/")) null
                else webNestFrame.pageItemAt(webNestFrame.currentPageIndex)?.webNestView?.favicon?.takeIf { ImageUtil.isBitmapOk(it) }
                    ?: ImageUtil.cachedIcon(UrlUtil.shortHostOf(url))
            tabUndoSnackbar.setClosedTab(title, icon, start)
        }
        tabUndoSnackbar.snackType = 2
        tabUndoSnackbar.show(snackbarParent, 0, undelete, 0, undoSnackbarListener)
    }
}

internal fun tabUndoSnackbarTask(webViewActivity: WebViewActivity): Runnable = Runnable {
    val webTabBarSubView = webViewActivity.tabsState.tabBarSubView
    val list: MutableList<WebTabItem?>? = webTabBarSubView?.groupTabs
    if (webTabBarSubView == null || list == null) return@Runnable
    val tab = webTabBarSubView.closedItem ?: return@Runnable
    try {
        val closedPos = webTabBarSubView.closedPos
        webTabBarSubView.groupSelected = closedPos
        list.add(closedPos, tab)
        webTabBarSubView.renumberTabs()
        webTabBarSubView.tabAdapter?.applyTint(
            webTabBarSubView.groupTabs,
            webTabBarSubView.groupSelected,
            webTabBarSubView.onStartPage,
            webTabBarSubView.tintColor,
            webTabBarSubView.tintColor2,
            true
        )
        webTabBarSubView.tabBar?.postDelayed(Runnable { webTabBarSubView.scrollToGroup() }, 300L)
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityCloseTabHandlers.tabUndoSnackbarTask", e)
    }
}

class TabDeleteListener(val wa: WebViewActivity, val tabsShowDeleteTabsDialogValue: Int = 0, val dialogsShowDeleteTabsDialogValue: Int = 0, val start: Int = 0, val deleteMode: Int = 0) : DelItemListener {

    internal inner class CloseDeleteDialogStep : Runnable {
        override fun run() {
            val webViewActivity = wa
            webViewActivity.closeDeleteItemDialog()
        }
    }

    override fun onDelete() {
        var deleted: Int
        val webViewActivity = wa
        if (webViewActivity.dialogsState.deleteItemDialog != null) {
            val deleteMode = this.deleteMode
            var rebuilt = false
            var index = 0
            if (deleteMode == 1) {
                val tabsShowDeleteTabsDialogValue = this.tabsShowDeleteTabsDialogValue
                val tab: WebTabItem? = if (webViewActivity.currentPage != null) webViewActivity.tabItemAt(tabsShowDeleteTabsDialogValue) else null
                if (webViewActivity.currentPage != null && tab != null) {
                    webViewActivity.finishProgress()
                    webViewActivity.pageFind.exit(true)
                    val tabItems = webViewActivity.tabsState.tabItems
                    val size = tabItems?.size ?: 0
                    while (index < size) {
                        val other = tabItems?.get(index)
                        index++
                        val webNestFrame: WebNestFrame? = if (other != null && other.uid != tab.uid) other.webFrame else null
                        if (other != null && webNestFrame != null) {
                            webNestFrame.destroyFrame(null)
                            other.webFrame = null
                        }
                    }
                    TabDeleteListenerTask(webViewActivity, tabDeleteListenerTabItem = tab).run()
                    rebuilt = true
                }
            } else if (deleteMode == 2) {
                val tabItem = webViewActivity.tabItemAt(this.tabsShowDeleteTabsDialogValue)
                if (tabItem != null) {
                    val groupId = tabItem.groupId
                    if (groupId != 0L) {
                        val closedTabs: ArrayList<WebTabItem?> = ArrayList()
                        val undoTabs: ArrayList<WebTabItem?> = ArrayList()
                        val tabs = webViewActivity.tabsState.tabItems.orEmpty()
                        val size = tabs.size
                        deleted = 0
                        for (i in 0..<size) {
                            val tab = tabs[i] ?: continue
                            if (tab.groupId == groupId) {
                                closedTabs.add(tab)
                            } else {
                                tab.webFrame?.let { webNestFrame ->
                                    webNestFrame.destroyFrame(null)
                                    tab.webFrame = null
                                }
                                undoTabs.add(tab)
                                if (tab.position <= webViewActivity.currentTabIndex) {
                                    deleted++
                                }
                            }
                        }
                        if (undoTabs.isNotEmpty()) {
                            DeleteGroupTabsTask(webViewActivity, deletedTabs = closedTabs, groupTabs = undoTabs, deleteMode = deleted).run()
                            rebuilt = true
                        }
                    }
                }
            } else if (deleteMode == 3) {
                val tab = webViewActivity.tabItemAt(this.tabsShowDeleteTabsDialogValue)
                if (tab != null) {
                    val groupId = tab.groupId
                    if (groupId != 0L) {
                        val uid = tab.uid
                        val otherTabs = ArrayList<WebTabItem?>()
                        val tabs = webViewActivity.tabsState.tabItems.orEmpty()
                        val size = tabs.size
                        for (i in start..<size) {
                            val otherTab = tabs[i]
                            if (otherTab != null && otherTab.uid != uid) {
                                if (otherTab.groupId != groupId) {
                                    break
                                }
                                otherTab.webFrame?.let { webNestFrame ->
                                    webNestFrame.destroyFrame(null)
                                    otherTab.webFrame = null
                                }
                                otherTabs.add(otherTab)
                            }
                        }
                        if (otherTabs.isNotEmpty()) {
                            DeleteTabsTask(webViewActivity, otherTabs).run()
                            rebuilt = true
                        }
                    }
                }
            } else {
                rebuilt = webViewActivity.rebuildTabs(false)
            }
            if (rebuilt) return
            val webCoord = wa.webCoord ?: return
            webCoord.post(CloseDeleteDialogStep())
        }
    }

    override fun bindHead(myRoundImage: MyRoundImage?, appCompatTextView: AppCompatTextView?) {
        val webViewActivity = wa
        val dialogsShowDeleteTabsDialogValue = this.dialogsShowDeleteTabsDialogValue
        if (webViewActivity.dialogsState.deleteItemDialog == null) {
            return
        }
        val sb = StringBuilder()
        sb.append(dialogsShowDeleteTabsDialogValue)
        sb.append(" ")
        sb.append((webViewActivity.appContext ?: return).getString(if (dialogsShowDeleteTabsDialogValue > 1) AppR.string.tab_items else AppR.string.tab_item))
        myRoundImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24)
        appCompatTextView?.setText(sb.toString())
    }
}

internal fun closeExpiredTabs(webViewActivity: WebViewActivity) {
    val dayMemory = ZtwoSettings.dayMemory.value
    val tabs: ArrayList<WebTabItem?>? = if (dayMemory != 0) webViewActivity.tabsState.tabItems else null
    if (dayMemory != 0 && tabs != null) {
        val now =
            System.currentTimeMillis() - ((ZtwoSettings.dayMemory.value.toLong()) * 86400000)
        try {
            webViewActivity.tabsState.currentFrame?.let { currentFrame ->
                currentFrame.removePagesOfTab(now, true)
                val size = tabs.size
                for (index in 0..<size) {
                    val tab: WebTabItem? = if (index != webViewActivity.currentTabIndex) (tabs[index]) else null
                    val webNestFrame: WebNestFrame? = if (index != webViewActivity.currentTabIndex && tab != null) tab.webFrame else null
                    if (index != webViewActivity.currentTabIndex && tab != null && webNestFrame != null) {
                        if (webNestFrame.childCount != 0 && !webNestFrame.pageItems.isNullOrEmpty()) {
                            tab.webFrame?.removePagesOfTab(now, false)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityCloseTabHandlers.closeExpiredTabs", e)
        }
    }
}

class TrimOldTabs(val activity: WebViewActivity,
                     val cutoff: Long
) : Runnable {
    /**
     * Memory saving: blanks the web views wa.of tabs more than one position away from the current tab (wa.L2) that
     * were last used before a, unless their site is wa.on the keep-in-memory list (DataBookTmem).
     */
    override fun run() {
        val cutoff = this.cutoff
        val activity = this.activity
        val tabs = activity.tabsState.tabItems
        if (cutoff == 0L || tabs == null) {
            return
        }
        try {
            val keep = DataBookTmem.instance(activity.appContext)
            val hasKeep = !keep.sites.isNullOrEmpty()
            val low = activity.currentTabIndex - 2
            val high = activity.currentTabIndex + 2
            val size = tabs.size
            for (index in 0..<size) {
                if (index > low && index < high) {
                    continue
                }
                val tab = tabs[index]
                if (tab == null || tab.lastUsed >= cutoff || tab.webFrame == null) {
                    continue
                }
                val frame = tab.webFrame ?: continue
                val empty = frame.childCount == 0 || frame.pageItems.isNullOrEmpty()
                if (empty) {
                    continue
                }
                if (hasKeep && kept(activity, tab.tabUrl)) {
                    continue
                }
                frame.setBlankView(false)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityCloseTabHandlers.run", e)
        }
    }

    private fun kept(activity: WebViewActivity?, url: String?): Boolean =
        MemoryRelease.keptInMemory(activity?.appContext, url)
}

/** Removes the tab at [index] from the list (main thread) and queues its row removal ([TabWrites]). */
fun WebViewActivity.removeTabAt(index: Int) {
    val tab = tabItemAt(index) ?: return
    forgetTabItem(tab)
    tabsState.tabItems?.removeAt(index)
    val currentTabIndex = this.currentTabIndex
    if (index <= currentTabIndex) {
        this.currentTabIndex = currentTabIndex - 1
    }
    pageTabs.clampTabIndex()
    val uid = tab.uid
    val parents = tabsForSave()
    TabWrites.run(appContext, "removeTabAt") { context ->
        DbBookTab.updateParents(context, parents)
        DbBookTab.deleteById(context, uid)
    }
}

class DeleteTabsTask(val webViewActivity: WebViewActivity,
                        val tabs: ArrayList<WebTabItem?>
) : Runnable {

    private fun deleteDoneStep(): Runnable {
        fun closeDeleteDialogStep(): Runnable {
            return Runnable {
                val webViewActivity = this.webViewActivity
                webViewActivity.closeDeleteItemDialog()
            }
        }
        fun deleteReloadedListener(): WebViewActivity.TabViewListener {
            fun closeDeleteDialogAfterReload() {
                val webViewActivity = this.webViewActivity
                webViewActivity.closeDeleteItemDialog()
            }
            return object : WebViewActivity.TabViewListener {
                override fun onTabView() {
                    val webViewActivity = this@DeleteTabsTask.webViewActivity
                    webViewActivity.pageTabs.refreshTabBar(2, true)
                    val webCoord = this@DeleteTabsTask.webViewActivity.webCoord ?: return
                    webCoord.post { closeDeleteDialogAfterReload() }
                }
            }
        }
        return Runnable {
            val webViewActivity = this.webViewActivity
            webViewActivity.tabsState.tabItems?.let { tabItems ->
                if (tabItems.isNotEmpty()) {
                    webViewActivity.pageTabs.reloadTabViews(deleteReloadedListener())
                    return@Runnable
                }
                webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
                webViewActivity.pageTabs.refreshTabBar(2, true)
                val webCoord = webViewActivity.webCoord
                if (webCoord == null) {
                    return@Runnable
                }
                webCoord.post(closeDeleteDialogStep())
            }
        }
    }

    override fun run() {
        val tabs = this.tabs
        var itemIndex = 0
        for (entry in tabs) {
            val tab = entry as WebTabItem
            val tabItems = this.webViewActivity.tabsState.tabItems
            if (tabItems.isNullOrEmpty()) {
                break
            }
            this.webViewActivity.forgetTabItem(tab)
            this.webViewActivity.tabsState.tabItems?.remove(tab)
            if (tab.position <= this.webViewActivity.currentTabIndex) {
                itemIndex++
            }
        }
        val webViewActivity = this.webViewActivity
        webViewActivity.currentTabIndex -= itemIndex
        webViewActivity.pageTabs.clampTabIndex()
        val parents = webViewActivity.tabsForSave()
        val closed = ArrayList(this.tabs)
        TabWrites.run(webViewActivity.appContext, "DeleteTabsTask") { context ->
            DbBookTab.updateParents(context, parents)
            DbBookTab.deleteTabs(context, closed)
        }
        val webCoord = this.webViewActivity.webCoord ?: return
        webCoord.post(deleteDoneStep())
    }
}

class DeleteGroupTabsTask(val wa: WebViewActivity, val deletedTabs: ArrayList<WebTabItem?>? = null, val groupTabs: ArrayList<WebTabItem?>? = null, val deleteMode: Int = 0) : Runnable {

    private fun refreshAfterDeleteStep(): Runnable {
        fun closeDialogAfterRefresh() {
            val webViewActivity = wa
            webViewActivity.closeDeleteItemDialog()
        }
        fun refreshAfterDeleteListener(): WebViewActivity.TabViewListener {
            fun closeDialogAfterReload() {
                val webViewActivity = wa
                webViewActivity.closeDeleteItemDialog()
            }
            return object : WebViewActivity.TabViewListener {
                override fun onTabView() {
                    val webViewActivity = wa
                    webViewActivity.pageTabs.refreshTabBar(2, true)
                    val webCoord = wa.webCoord ?: return
                    webCoord.post { closeDialogAfterReload() }
                }
            }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.tabsState.tabItems?.let { tabItems ->
                if (tabItems.isNotEmpty()) {
                    webViewActivity.pageTabs.reloadTabViews(refreshAfterDeleteListener())
                    return@Runnable
                }
                webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
                webViewActivity.pageTabs.refreshTabBar(2, true)
                val webCoord = webViewActivity.webCoord
                if (webCoord == null) {
                    return@Runnable
                }
                webCoord.post { closeDialogAfterRefresh() }
            }
        }
    }

    override fun run() {
        val webViewActivity = wa
        val deletedTabs = this@DeleteGroupTabsTask.deletedTabs
        val groupTabs = this@DeleteGroupTabsTask.groupTabs
        val deleteMode = this@DeleteGroupTabsTask.deleteMode
        val activity = wa
        activity.tabsState.replaceTabs(deletedTabs)
        activity.currentTabIndex -= deleteMode
        activity.pageTabs.clampTabIndex()
        val parents = wa.tabsForSave()
        val closed = groupTabs?.let { ArrayList(it) }
        TabWrites.run(wa.appContext, "DeleteGroupTabsTask") { context ->
            DbBookTab.updateParents(context, parents)
            DbBookTab.deleteTabs(context, closed)
        }
        val webCoord = wa.webCoord ?: return
        webCoord.post(refreshAfterDeleteStep())
    }
}

internal fun saveOpenTabsTask(webViewActivity: WebViewActivity, keepCurrent: Boolean): Runnable {
    fun rebuildTabsStep(checked: Boolean): Runnable {
        fun closeDialogAfterRebuild() {
            val webViewActivity = webViewActivity
            webViewActivity.closeDeleteItemDialog()
        }
        return Runnable {
            val webViewActivity = webViewActivity
            if (checked) {
                webViewActivity.addTabPlain(null, WebViewActivity.homePageUrl(), false, null)
            } else {
                webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
            }
            val webCoord = webViewActivity.webCoord
            if (webCoord == null) {
                return@Runnable
            }
            webCoord.post { closeDialogAfterRebuild() }
        }
    }
    return Runnable {
        val secret = SyncSettings.secretMode.value
        TabWrites.run(webViewActivity.appContext, "saveOpenTabsTask") { context -> DbBookTab.clearOpen(context, secret) }
        webViewActivity.pageTabs.setTabList(null, 0)
        webViewActivity.pageTabs.clampTabIndex()
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post(rebuildTabsStep(keepCurrent))
    }
}

internal fun captureTabPreviewTask(wa: WebViewActivity, captureTabPreviewPage: ch.opumlabs.opumbrowser.web.WebNestView? = null, tabItem: WebTabItem? = null): Runnable {
    fun capturePreview() {
        val webViewActivity = wa
        val page = captureTabPreviewPage
        val tab = tabItem
        if (tab == null || page == null || page.isNotLive()) {
            return
        }
        val thumbKey = ch.opumlabs.opumbrowser.glide.ImageCache.key(2, tab.tabUrl + tab.deskMode + SyncSettings.secretMode.value)
        if (page.isNotLive()) {
            return
        }
        try {
            val width = page.width
            val height = page.height
            if (width == 0 || height == 0) {
                return
            }
            // only the top of the page, about the shape of an overview card (TabSnapshot.size)
            val size = TabSnapshot.size(width, height) ?: return
            val thumbWidth = size.first
            val thumbHeight = size.second
            val scrollX = page.scrollX
            val scrollY = page.scrollY
            val bitmapCreateBitmap =
                Bitmap.createBitmap(thumbWidth, thumbHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmapCreateBitmap)
            canvas.drawColor(if (AppState.darkWeb) 0xFF000000.toInt() else -1)
            canvas.scale(TabSnapshot.SCALE, TabSnapshot.SCALE)
            if (scrollX != 0 || scrollY != 0) {
                canvas.translate(-scrollX.toFloat(), -scrollY.toFloat())
            }
            webViewActivity.webCoord?.post { storeTabPreviewTask(webViewActivity, nestView = page, tabId = tab.uid, cacheKey = thumbKey, f12fi = bitmapCreateBitmap, canvas = canvas) }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityCloseTabHandlers.capturePreview", e)
        } catch (_: OutOfMemoryError) {
        }
    }
    return Runnable {
        wa.runInBackground(Runnable { capturePreview() })
    }
}

internal fun reloadTabsAdd(wa: WebViewActivity): WebViewActivity.TabViewListener {
    fun tabAddedListener(): WebViewActivity.TabAddListener {
        return object : WebViewActivity.TabAddListener {
            override fun onTabAdded(isAdded: Boolean) {
                val webViewActivity = wa
                webViewActivity.pageTabs.onTabAdded(isAdded)
            }
        }
    }
    return object : WebViewActivity.TabViewListener {
        override fun onTabView() {
            wa.addTabPlain(null, WebViewActivity.newTabUrl(), true, tabAddedListener())
        }
    }
}

class TabGroupDeleteTask(val webViewActivity: WebViewActivity,
                            val tabs: ArrayList<WebTabItem?>,
                            val index: Int
) : Runnable {

    internal inner class GroupDeleteDoneStep(val outer: TabGroupDeleteTask,
                                             val index: Int
    ) : Runnable {

        private fun closeGroupDialog() {
            val deleteTask = outer
            val webViewActivity = deleteTask.webViewActivity
            webViewActivity.closeTabGroupDeleteDialog()
            showToast(deleteTask.webViewActivity, AppR.string.deleted)
        }

        private fun groupDeleteReloadedListener(tabIndex: Int): WebViewActivity.TabViewListener {
            fun closeGroupDialogAfterReload() {
                val webViewActivity = outer.webViewActivity
                webViewActivity.closeTabGroupDeleteDialog()
                showToast(outer.webViewActivity, AppR.string.deleted)
            }
            return object : WebViewActivity.TabViewListener {
                override fun onTabView() {
                    val deleteTask = outer
                    val webViewActivity = deleteTask.webViewActivity
                    webViewActivity.pageTabs.refreshTabBarItems(tabIndex)
                    val webCoord = deleteTask.webViewActivity.webCoord ?: return
                    webCoord.post { closeGroupDialogAfterReload() }
                }
            }
        }

        override fun run() {
            val webViewActivity = outer.webViewActivity
            val tabItems = webViewActivity.tabsState.tabItems ?: return
            val size = tabItems.size
            val index = this.index
            if (size != 0) {
                webViewActivity.pageTabs.reloadTabViews(groupDeleteReloadedListener(index))
                return
            }
            webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
            webViewActivity.pageTabs.refreshTabBarItems(index)
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { closeGroupDialog() }
        }
    }

    override fun run() {
        val tabs = this.tabs
        val size = tabs.size
        var closedBefore = 0
        var index = 0
        while (index < size) {
            val tab = tabs[index] as WebTabItem
            index++
            val tabItems = this.webViewActivity.tabsState.tabItems
            if (tabItems.isNullOrEmpty()) {
                break
            }
            this.webViewActivity.forgetTabItem(tab)
            this.webViewActivity.tabsState.tabItems?.remove(tab)
            if (tab.position <= this.webViewActivity.currentTabIndex) {
                closedBefore++
            }
        }
        val webViewActivity = this.webViewActivity
        webViewActivity.currentTabIndex -= closedBefore
        webViewActivity.pageTabs.clampTabIndex()
        val parents = webViewActivity.tabsForSave()
        val closed = ArrayList(this.tabs)
        TabWrites.run(webViewActivity.appContext, "TabGroupDeleteTask") { context ->
            DbBookTab.updateParents(context, parents)
            DbBookTab.deleteTabs(context, closed)
        }
        val webCoord = this.webViewActivity.webCoord ?: return
        webCoord.post(GroupDeleteDoneStep(this, this.index))
    }
}

internal fun tabGroupDeleteListener(wa: WebViewActivity, showTabGroupDeleteDialogTabItem: WebTabItem? = null, index: Int = 0, groupId: Long = 0): DelItemListener {
    fun groupDeleteDialog() {
        val webViewActivity = wa
        val dialogDeleteItem = webViewActivity.dialogsState.tabGroupDeleteDialog ?: return
        showToast(webViewActivity, AppR.string.fail)
    }
    return object : DelItemListener {
        override fun onDelete() {
            var size: Int = 0
            val webViewActivity = wa
            val startIndex = index
            if (webViewActivity.dialogsState.tabGroupDeleteDialog != null) {
                val tabItems = webViewActivity.tabsState.tabItems
                if (tabItems != null && startIndex < (tabItems.size.also { size = it })) {
                    val items = ArrayList<WebTabItem?>()
                    for (index in startIndex..<size) {
                        val tab = tabItems[index] ?: continue
                        if (tab.groupId != groupId) {
                            break
                        }
                        tab.webFrame?.let { webNestFrame ->
                            webNestFrame.destroyFrame(null)
                            tab.webFrame = null
                        }
                        items.add(tab)
                    }
                    if (items.isNotEmpty()) {
                        TabGroupDeleteTask(webViewActivity, items, startIndex).run()
                        return
                    }
                }
                val webCoord = wa.webCoord ?: return
                webCoord.post { groupDeleteDialog() }
            }
        }

        override fun bindHead(myRoundImage: MyRoundImage?, appCompatTextView: AppCompatTextView?) {
            val webViewActivity = wa
            if (showTabGroupDeleteDialogTabItem == null || webViewActivity.dialogsState.tabGroupDeleteDialog == null) {
                return
            }
            var groupName = showTabGroupDeleteDialogTabItem.groupName
            if (groupName.isNullOrEmpty()) {
                groupName = webViewActivity.getString(AppR.string.group_title)
            }
            myRoundImage?.showIcon(0, WebTabBar.colorIndex(showTabGroupDeleteDialogTabItem.groupColor, AppState.darkUi))
            appCompatTextView?.setText(groupName)
        }
    }
}
