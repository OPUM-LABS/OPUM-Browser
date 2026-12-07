package ch.opumlabs.opumbrowser.web

import android.content.ContentValues
import android.view.View
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames.pageTitleForFile
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.hostNameOf
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestFrame.PageItem
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.SHOW_ADDED_TAB_MS
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabLimitListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabViewListener
import java.lang.Exception
import java.util.ArrayList
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * The browser's tabs: adding, switching and swiping between them, the tab bar, the tab overview and tab pictures.
 * Adding a tab runs as one job (tabsState.addTabImplBusy); a second add asked for meanwhile is dropped (a double tap
 * must not add two tabs) and its listener hears false.
 * Swiping lives in PageTabsSwipe.kt, the tab bar in PageTabsBar.kt, the overview in PageTabsOverview.kt and tab
 * pictures in PageTabsPicture.kt (extension functions on this class).
 */
class PageTabs(val wa: WebViewActivity) {
    fun addTabImpl(webNestFrame: WebNestFrame?, url: String?, isTop: Boolean, inGroup: Boolean, autoGroup: Boolean, tabAddListener: TabAddListener?) {
        with(wa) {
            if (tabsState.addTabImplBusy) {
                TabFrameLog.step(this, "addTabImpl dropped (add already running)", tabsState.currentFrame)
                tabAddListener?.onTabAdded(false)
                return
            }
            TabFrameLog.step(this, "addTabImpl start", tabsState.currentFrame, "url=${url?.take(60)}")
            pageState.hasRealPage = false
            val addTabPending = tabsState.addTabPending
            val addTabFromIntent = tabsState.addTabFromIntent
            tabsState.addTabPending = false
            tabsState.addTabFromIntent = false
            if (webCoord == null) {
                tabAddListener?.onTabAdded(false)
                return
            }
            if (videoFrame != null) {
                pageVideo.exitVideoFrame()
            }
            hidePageOverlays(true)
            hideKeyboard()
            tabsState.noTabUndo = false
            if (addTabFromIntent && !addTabPending && !pageState.pageUrl.isNullOrEmpty() && pageState.pageUrl == url) {
                tabAddListener?.onTabAdded(false)
                finishProgress()
                return
            }
            if (webNestFrame == null && openTextLink(url)) {
                tabAddListener?.onTabAdded(false)
                finishProgress()
                return
            }
            barsState.barScroll?.setExpanded(true)
            closeSnackbar(true)
            pageFind.exit(false)
            settleSwipes()
            tabsState.addTabImplJob = startJob {
                addTabSteps(webNestFrame, url, isTop, inGroup, autoGroup, addTabFromIntent, addTabPending, tabAddListener)
            }

        }
    }

    /**
     * One main-thread turn per step: the old page quieted and paused, the new frame / page put in place, set up (settings,
     * bridge, dark mode, listeners), the tab inserted (background), the tab limit applied, the page loaded, then shown.
     */
    suspend fun addTabSteps(
        givenFrame: WebNestFrame?, url: String?, isTop: Boolean, inGroup: Boolean, autoGroup: Boolean,
        fromIntent: Boolean, pending: Boolean, tabAddListener: TabAddListener?,
    ) {
        with(wa) {
            nextTurn()
            var themeColor = 0
            var themeLight = 0
            var slideIn = false
            var desktop = false
            val oldPage = currentPage
            if (oldPage != null) {
                desktop = oldPage.deskMode
                themeColor = pageThemeColor()
                themeLight = pageThemeLight()
                slideIn = true
                currentPage?.setWebViewClient(MainUtil.quietWebClient)
                currentPage?.webChromeClient = null
                currentPage?.setDownloadListener(null)
                tabsState.addTabAnim = true
                if (!(isTop && AlbumSettings.tabAnim.value)) {
                    tabsState.animFromStartPage = onStartPage
                    slideIn = false
                }
            }
            nextTurn()
            WebViewActivity.pauseMedia(currentPage)
            nextTurn()
            // the given frame (a restored tab), or a new page (the pending one when there is one)
            TabFrameLog.step(this, "step95 before swap", tabsState.currentFrame, "given=${givenFrame != null}")
            var frame = givenFrame
            var page: WebNestView? = null
            if (frame != null) {
                ScreenUtil.detachFromParent(frame)
                page = frame.ensureCurrentPage()
                if (page == null) {
                    frame.destroyFrame(null)
                    frame = null
                }
            }
            var animateFrame = false
            val freshPage: Boolean
            val reusedPending: Boolean
            if (frame == null || page == null) {
                val isShortcutPage = START_URL == url
                val pendingPage = pageState.pendingPage
                if (pendingPage != null) {
                    pageState.webBody?.removeViewInLayout(pendingPage)
                    currentPage = pendingPage
                    pageState.pendingPage = null
                    pendingPage.setVisibility(View.VISIBLE)
                    reusedPending = true
                } else {
                    pauseWebDestroy()
                    val newPage = WebNestView(this)
                    currentPage = newPage
                    attachWebDestroy(newPage)
                    currentPage?.startPage = isShortcutPage
                    reusedPending = false
                }
                freshPage = true
            } else {
                tabsState.currentFrame = frame
                currentPage = page
                freshPage = false
                reusedPending = false
                if (slideIn) {
                    animateFrame = true
                } else {
                    tabsState.addTabAnim = false
                }
            }
            nextTurn()
            if (freshPage && currentPage != null) {
                val isShortcutPage = START_URL == url
                currentPage?.applyDeskMode(desktop)
                currentPage?.setBarColors(themeColor, themeLight)
                val newFrame = WebNestFrame(this)
                tabsState.currentFrame = newFrame
                newFrame.setDarkBars(isShortcutPage)
                newFrame.addPage(currentPage, 0, 0)
            }
            destroyPendingPage()
            tabsState.currentFrame?.setAddNeed(slideIn)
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
            val backItem = tabsState.currentFrame?.backItem
            val insertAt = backItem?.position ?: nextTabInsertIndex(inGroup || autoGroup)
            val insertedIndex = insertTabItem(insertAt, url, tabsState.currentFrame, inGroup, autoGroup)
            currentTabIndex = insertedIndex
            val tab: WebTabItem? = if (pending) tabItemAt(insertedIndex) else null
            if (pending && tab != null) {
                tab.reloadPending = true
            }
            nextTurn()
            applyTabLimitAndWait()
            layoutTabFrames()
            nextTurn()
            if (frame != null || reusedPending) {
                pageState.hasRealPage = "about:blank" != url
                loadPageUrl(url, true, true)
                checkPageLanguage(true)
            } else {
                if (fromIntent) {
                    pageState.pageUrl = null
                    onStartPage = false
                    pageState.blobPageUrl = null
                    pageState.onYouTube = false
                    pageVideo.checkVideoPage(null)
                    dialogsState.nativeAppHostPage = false
                    bridgeState.lastHamTag = null
                }
                if (currentPage != null) {
                    var pendingTabUrl = tabsState.pendingTabUrl
                    tabsState.pendingTabUrl = null
                    if (pendingTabUrl.isNullOrEmpty()) {
                        pendingTabUrl = pageState.pageUrl
                    }
                    val resolvedUrl = currentPage?.realUrl(url, false)
                    loadPageUrl(resolvedUrl, false, true)
                    pageState.blobPageUrl = pendingTabUrl
                    currentPage?.openUrl(resolvedUrl, pendingTabUrl)
                }
            }
            nextTurn()
            showAddedTab(animateFrame, reusedPending)
            if (reusedPending && pageState.popupPending) {
                // a pop-up that reused the pending page: back first, then the add is over
                tabsState.goBackPageJob?.join()
                suspendCancellableCoroutine { cont ->
                    goBackPage(object : WebViewActivity.PrevPageListener {
                        override fun onDone() {
                            if (cont.isActive) cont.resume(Unit)
                        }
                    })
                }
            }
            if (reusedPending) {
                applyPageScripts(true)
            }
            pageState.popupPending = false
            tabAddListener?.onTabAdded(isTop && !animateFrame)

        }
    }

    /** The new tab's frame slides in, or shows after [SHOW_ADDED_TAB_MS] when its page has not painted by then. */
    fun showAddedTab(animateFrame: Boolean, reusedPending: Boolean) {
        with(wa) {
            val webNestFrame: WebNestFrame? = if (animateFrame || reusedPending) tabsState.currentFrame else null
            if ((animateFrame || reusedPending) && webNestFrame != null) {
                webNestFrame.startAddAnim()
            }
            TabFrameLog.step(this, "step100 shown", tabsState.currentFrame, "anim=${animateFrame || reusedPending}")
            TabFrameLog.checkAfterAdd(this) { tabsState.currentFrame }
            // The new frame waits hidden (setAddNeed) until its page first paints (onPageCommitVisible / onPageFinished call
            // finishTabFrameAnim, which slides it in). On a slow or stalled page that never came, so the previous tab stayed
            // on screen and took the touches although the new tab was current. Show it after SHOW_ADDED_TAB_MS anyway.
            val added = tabsState.currentFrame
            if (!(animateFrame || reusedPending) && added != null) {
                added.postDelayed({
                    if (!isFinishing && tabsState.currentFrame === added && added.touchBlocked && added.addAnim == null &&
                        added.visibility != View.VISIBLE
                    ) {
                        TabFrameLog.step(this, "show added tab (page not painted yet)", added)
                        finishTabFrameAnim()
                    }
                }, SHOW_ADDED_TAB_MS)
            }
            pageBars.updateTabCountIcons()
            refreshTabBar(1, true)
            tabsState.lastPageNoticeShown = false

        }
    }

    /** The tab list after a switch from the tab bar: a fresh tab when none is left, else the views reloaded. */
    fun finishTabSwitch(switchIndex: Int, switchFrame: WebNestFrame?) {
        with(wa) {
            val tabItems = tabsState.tabItems
            if (tabItems == null || tabItems.isEmpty()) {
                addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
                if (switchFrame != null) {
                    offerTabUndo(switchFrame)
                }
                refreshTabBarItems(switchIndex)
            } else {
                reloadTabViews(tabUndoReload(this, switchFrame = switchFrame, switchIndex = switchIndex))
            }

        }
    }

    fun saveTabItem(loadTabItemAsyncTabItem: WebTabItem? = null) {
        val webViewActivity = wa
        loadTabItemAsyncTabItem?.let { tab ->
            val context = webViewActivity.appContext
            val uid = tab.uid
            var tabUrl = tab.tabUrl
            val currentPage = webViewActivity.currentPage
            if (currentPage != null) {
                tabUrl = currentPage.displayUrl(tabUrl)
            }
            var tabTitle = tab.tabTitle
            val deskMode = tab.deskMode
            val secretMode = SyncSettings.secretMode.value
            val dbBookTab = DbBookTab.cached
            if (context == null || uid <= 0) {
                return
            }
            val fileTitle = pageTitleForFile(context, tabUrl)
            if (fileTitle.isNullOrEmpty()) {
                return
            }
            if (tabTitle.isNullOrEmpty()) {
                tabTitle =
                    if (START_URL == fileTitle) "OPUM Browser" else UrlUtil.hostNameOf(
                        fileTitle,
                        false
                    )
                if (tabTitle.isNullOrEmpty()) {
                    return
                }
            }
            val contentValues = ContentValues()
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.numberFor(secretMode))
            contentValues.put("_path", fileTitle)
            contentValues.put("_title", tabTitle)
            contentValues.put("_desk", if (deskMode) 1 else 0)
            DbUtil.updateWhere(
                DbBookTab.get(context).writableDatabase,
                "DbBookTab3_table",
                contentValues,
                "_uid=?",
                arrayOf<String?>(uid.toString())
            )
        }
    }

    fun restartWithTab() {
        with(wa) {
            closeMenuDialogs()
            if (tabsState.restarting) {
                return
            }
            tabsState.restarting = true
            miscState.appRestartRequested = false
            val page: WebNestView? = currentPage
            if (isExiting || page == null || page.blank.blankPending) {
                restartApp()
                return
            }
            val currentTab = tabItemAt(currentTabIndex)
            if (currentTab == null) {
                restartApp()
                return
            }
            val handler = mainHandler ?: return
            handler.postDelayed(Runnable { restartApp() }, 1000L)
            currentPage?.save?.saveTabState(tabsState.currentFrame, currentTab.uid, currentTab.tabUrl, restartAppBundleListener(this))

        }
    }

    fun offerTabUndo(webNestFrame: WebNestFrame?) {
        with(wa) {
            if (!tabsState.noTabUndo && webNestFrame != null && webCoord != null) {
                webNestFrame.setVisibility(View.GONE)
                webCoord?.post(tabUndoSnackbar(this, undoFrame = webNestFrame))
            } else {
                tabsState.noTabUndo = false
                webNestFrame?.destroyFrame(null)
            }

        }
    }

    fun createBackTab(backUrl: String?) {
        with(wa) {
            if (this.webCoord == null || tabsState.createBackTabBusy) {
                return
            }
            settleSwipes()
            val isStartPage = START_URL == backUrl
            pauseWebDestroy()
            val newPage = WebNestView(this)
            attachWebDestroy(newPage)
            newPage.startPage = isStartPage
            newPage.setBackTab(true)
            newPage.applyDeskMode(false)
            val webNestFrame = WebNestFrame(this)
            webNestFrame.setDarkBars(isStartPage)
            webNestFrame.addPage(newPage, 0, 0)
            newPage.setScrollPos(ZoneSettings.scrollPos.value)
            newPage.setWebViewClient(BackTabClient())
            newPage.setBackListener(webBackListener(this))
            val activity = this
            tabsState.createBackTabJob = startJob {
                nextTurn()
                applyWebSettings(newPage, 1)
                nextTurn()
                addJsBridge(newPage)
                nextTurn()
                WebViewActivity.applyDarkSettings(newPage)
                nextTurn()
                attachPageListeners(webNestFrame, newPage, 1)
                val inGroup = activity.pageTabs.isInTabGroup(activity.currentTabIndex)
                val autoGroup = ch.opumlabs.opumbrowser.pref.store.TtsSettings.autoGroup.value
                val insertedIndex = activity.insertTabItem(activity.nextTabInsertIndex(inGroup || autoGroup), backUrl, webNestFrame, inGroup, autoGroup)
                activity.touchTabUsage(insertedIndex)
                nextTurn()
                newPage.backNav.backUrlValue = backUrl
                newPage.setWebViewClient(BackPageClient(activity))
                newPage.webChromeClient = BackPageChromeClient(activity)
                webNestFrame.setVisibility(View.INVISIBLE)
                nextTurn()
                applyTabLimitAndWait()
                layoutTabFrames()
                nextTurn()
                if (tabsState.currentFrame != null) releaseBackTab(newPage, backUrl)
            }

        }
    }

    fun switchToTab(index: Int) {
        with(wa) {
            var frame: WebNestFrame?
            val webViewActivity: WebViewActivity
            val tab = tabItemAt(index)
            if (tab == null) {
                tabsState.tabBarUpdating = false
                return
            }
            if (tabsState.switchToTabBusy) {
                return
            }
            // closed from the tab bar: offers Undo, whatever an earlier Back left in the flag
            tabsState.noTabUndo = false
            finishProgress()
            pageFind.exit(true)
            val webNestFrame = tab.webFrame
            frame = null
            if (webNestFrame != null) {
                detachFromParent(webNestFrame)
                val tabRestore = BrowserSettings.tabRestore.value
                val webFrame = tab.webFrame
                if (tabRestore) {
                    webFrame?.backItem = tab
                    frame = webFrame
                } else {
                    webFrame?.destroyFrame(null)
                    tab.webFrame = null
                }
            }
            if (BrowserSettings.tabRestore.value && frame == null) {
                webViewActivity = this
                frame =
                    webViewActivity.pageTabs.createTabFrame(tab.uid, tab.tabUrl, tab.deskMode, false)
                frame.backItem = tab
            } else {
                webViewActivity = this
            }
            val switchFrame = frame
            tabsState.switchToTabJob = startJob {
                nextTurn()
                webViewActivity.removeTabAt(index)
                nextTurn()
                webViewActivity.pageTabs.finishTabSwitch(index, switchFrame)
            }

        }
    }

    /**
     * Rebuilds the tab views and calls [tabViewListener] when the current tab shows again. A reload asked for while one
     * runs waits for it and then runs (before, the second one was dropped together with its listener).
     */
    fun reloadTabViews(tabViewListener: TabViewListener?) {
        with(wa) {
            val running = tabsState.reloadTabViewsJob
            tabsState.reloadTabViewsJob = startJob {
                running?.join()
                reloadTabViewsNow(tabViewListener)
            }

        }
    }

    suspend fun reloadTabViewsNow(tabViewListener: TabViewListener?) {
        with(wa) {
            var relinked: ArrayList<WebTabItem?>? = null
            val tabs: ArrayList<WebTabItem?>? = if (currentPage != null) tabsState.tabItems else null
            val current = if (currentPage != null && tabs != null) currentTabIndex else 0
            if (currentPage != null && tabs != null && current >= 0 && current < tabs.size) {
                closeSnackbar(true)
                this.webCoord?.clearCloseHint()
                tabsState.tabSwipeState = 0
                tabsState.swipePrevFrame = null
                tabsState.swipeNextFrame = null
                tabsState.tabSwipeForward = false
                tabsState.swipeTabFrame = null
                tabsState.swipeNextTabFrame = null
                pageFind.exit(true)
                try {
                    val allTabs = tabsState.tabItems.orEmpty()
                    val size = allTabs.size
                    var previousUid: Long = -1
                    var position = 0
                    for (tab in allTabs) {
                        if (tab != null) {
                            val otherParent = tab.parentId != previousUid
                            tab.parentId = previousUid
                            tab.position = position
                            previousUid = tab.uid
                            position++
                            if (otherParent) {
                                if (relinked == null) {
                                    relinked = ArrayList()
                                }
                                val copy = WebTabItem()
                                copy.uid = tab.uid
                                copy.parentId = tab.parentId
                                relinked.add(copy)
                            }
                            val webNestFrame: WebNestFrame? = if (tab.position != currentTabIndex) tab.webFrame else null
                            if (tab.position != currentTabIndex && webNestFrame != null) {
                                webNestFrame.refreshPage()
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("PageTabs.reloadTabViews", e)
                }
            }
            val relinkedTabs = relinked
            if (!relinkedTabs.isNullOrEmpty()) {
                nextTurn()
                TabWrites.run(appContext, "reloadTabViews.parents") { context -> ch.opumlabs.opumbrowser.db.book.DbBookTab.updateParents(context, relinkedTabs) }
            }
            reattachTabViews(tabViewListener)

        }
    }

    fun loadTabItemAsync(webTabItem: WebTabItem?) {
        with(wa) {
            runInBackground { this.pageTabs.saveTabItem(loadTabItemAsyncTabItem = webTabItem) }

        }
    }

    fun createTabFrame(blankId: Long, pageUrl: String?, deskMode: kotlin.Boolean, loadNow: kotlin.Boolean): WebNestFrame {
        with(wa) {
            val isShortcutPage = START_URL == pageUrl
            val webNestFrame = WebNestFrame(this)
            webNestFrame.setTabUid(blankId)
            webNestFrame.setDarkBars(isShortcutPage)
            webNestFrame.setVisibility(View.INVISIBLE)
            if (!loadNow) {
                val pageItem = PageItem()
                pageItem.blankPending = true
                pageItem.blankId = blankId
                pageItem.pageUrl = pageUrl
                pageItem.deskMode = (deskMode) == true
                val pageItems: ArrayList<WebNestFrame.PageItem?> = ArrayList()
                pageItems.add(pageItem)
                webNestFrame.pageItems = pageItems
                webNestFrame.currentPageIndex = 0
                webNestFrame.addPending = webNestFrame.addNeeded
                webNestFrame.setListener(pageFrameListener(this))
                return webNestFrame
            }
            pauseWebDestroy()
            val newPage = WebNestView(this)
            attachWebDestroy(newPage)
            newPage.startPage = isShortcutPage
            newPage.blank.blankPending = true
            newPage.blank.blankUrl = pageUrl
            newPage.applyDeskMode(deskMode)
            webNestFrame.addPage(newPage, 0, 0)
            newPage.setScrollPos(ZoneSettings.scrollPos.value)
            newPage.ensureWebViewClient()
            webNestFrame.setListener(pageFrameListener(this))
            return webNestFrame

        }
    }

    fun layoutTabFrames() {
        with(wa) {
            val prevTabIndex: Int
            val curTabIndex: Int
            val nextTabIndex: Int
            var prevFrame: WebNestFrame?
            var nextFrame: WebNestFrame?
            var curFrame: WebNestFrame?
            var keptPrevFrame: WebNestFrame?
            var found: kotlin.Boolean
            if (this.pageLayout != null) {
                val tabItems = tabsState.tabItems
                var insertPos = 0
                val size = if (tabItems == null) 0 else tabItems.size
                if (size == 1) {
                    curTabIndex = currentTabIndex
                    prevTabIndex = -1
                    nextTabIndex = -1
                } else if (size == 2) {
                    val currentTabIndexNow = currentTabIndex
                    if (currentTabIndexNow == 0) {
                        curTabIndex = currentTabIndexNow
                        nextTabIndex = currentTabIndexNow + 1
                        prevTabIndex = -1
                    } else {
                        prevTabIndex = currentTabIndexNow - 1
                        curTabIndex = currentTabIndexNow
                        nextTabIndex = -1
                    }
                } else if (size > 2) {
                    val currentTabIndexNow = currentTabIndex
                    var index = currentTabIndexNow - 1
                    val nextIndex = currentTabIndexNow + 1
                    if (ZtwoSettings.tabLoop.value) {
                        if (index < 0) {
                            index = size - 1
                        }
                        if (nextIndex >= size) {
                            curTabIndex = currentTabIndexNow
                            prevTabIndex = index
                            nextTabIndex = 0
                        } else {
                            curTabIndex = currentTabIndexNow
                            prevTabIndex = index
                            nextTabIndex = nextIndex
                        }
                    } else {
                        curTabIndex = currentTabIndexNow
                        prevTabIndex = index
                        nextTabIndex = nextIndex
                    }
                } else {
                    prevTabIndex = -1
                    curTabIndex = -1
                    nextTabIndex = -1
                }
                val pageLayout = this.pageLayout ?: return
                val childCount = pageLayout.childCount
                if (childCount > 0) {
                    prevFrame = null
                    nextFrame = null
                    curFrame = null
                    for (index in childCount - 1 downTo -1 + 1) {
                        val childAt = pageLayout.getChildAt(index)
                        if (childAt != null && (childAt is WebNestFrame)) {
                            val childFrame = childAt
                            val tab = tabItemAt(prevTabIndex)
                            val prevTabFrame: WebNestFrame? = tab?.webFrame
                            if (tab == null || prevTabFrame == null || (prevTabFrame != childAt)) {
                                val curItem = tabItemAt(curTabIndex)
                                val curTabFrame: WebNestFrame? = curItem?.webFrame
                                if (curItem == null || curTabFrame == null || (curTabFrame != childAt)) {
                                    val nextItem = tabItemAt(nextTabIndex)
                                    val nextTabFrame: WebNestFrame? = nextItem?.webFrame
                                    val splitFrame = curItem?.splitTab?.webFrame
                                    if (splitFrame != null && splitFrame === childAt) {
                                        // the current split's other half stays (layoutSplit below)
                                    } else if (nextItem == null || nextTabFrame == null || (nextTabFrame != childAt)) {
                                        detachFrame(childFrame)
                                    } else {
                                        nextFrame = childFrame
                                    }
                                } else {
                                    curFrame = childFrame
                                }
                            } else {
                                prevFrame = childFrame
                            }
                        }
                    }
                } else {
                    prevFrame = null
                    nextFrame = null
                    curFrame = null
                }
                if (tabsState.tabItems != null) {
                    if (prevFrame == null || tabItemAt(prevTabIndex) != null) {
                        keptPrevFrame = prevFrame
                    } else {
                        detachFrame(prevFrame)
                        keptPrevFrame = null
                    }
                    if (nextFrame != null && tabItemAt(nextTabIndex) == null) {
                        detachFrame(nextFrame)
                        nextFrame = null
                    }
                    val prevItemToAttach: WebTabItem? = if (keptPrevFrame == null) tabItemAt(prevTabIndex) else null
                    if (keptPrevFrame == null && prevItemToAttach != null) {
                        try {
                            val webFrame = prevItemToAttach.webFrame
                            if (webFrame == null) {
                                prevItemToAttach.webFrame =
                                    createTabFrame(prevItemToAttach.uid, prevItemToAttach.tabUrl, prevItemToAttach.deskMode, false)
                            } else {
                                detachFromParent(webFrame)
                            }
                            this.pageLayout?.moveFrameTo(prevItemToAttach.webFrame, 0)
                            keptPrevFrame = prevItemToAttach.webFrame
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogs.layoutTabFrames", e)
                        }
                    }
                    val curItemToAttach: WebTabItem? = if (curFrame != null) null else tabItemAt(curTabIndex)
                    if (curItemToAttach == null) {
                        found = false
                    } else {
                        try {
                            val webFrame = curItemToAttach.webFrame
                            if (webFrame == null) {
                                curItemToAttach.webFrame =
                                    createTabFrame(curItemToAttach.uid, curItemToAttach.tabUrl, curItemToAttach.deskMode, true)
                            } else {
                                detachFromParent(webFrame)
                            }
                            curItemToAttach.webFrame?.ensureCurrentPage()
                            val prevIndex = if (keptPrevFrame == null) 0 else pageLayout.indexOfChild(keptPrevFrame)
                            this.pageLayout?.moveFrameTo(
                                curItemToAttach.webFrame,
                                if (keptPrevFrame == null || prevIndex < 0) 0 else prevIndex + 1
                            )
                            curFrame = curItemToAttach.webFrame
                            found = true
                        } catch (_: Exception) {
                            found = false
                        }
                    }
                    val tab: WebTabItem? = if (nextFrame == null) tabItemAt(nextTabIndex) else null
                    if (nextFrame == null && tab != null) {
                        try {
                            val webFrame = tab.webFrame
                            if (webFrame == null) {
                                tab.webFrame =
                                    createTabFrame(tab.uid, tab.tabUrl, tab.deskMode, false)
                            } else {
                                detachFromParent(webFrame)
                            }
                            val frameIndex = if (curFrame != null) pageLayout.indexOfChild(curFrame) else 0
                            if (curFrame != null && frameIndex >= 0) {
                                insertPos = frameIndex + 1
                            }
                            this.pageLayout?.moveFrameTo(tab.webFrame, insertPos)
                            nextFrame = tab.webFrame
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogs.layoutTabFrames", e)
                        }
                    }
                    layoutSplit(curFrame)
                    if (found) {
                        this.pageLayout?.requestLayout()
                    }
                    touchTabUsage(currentTabIndex)
                    if (tabsState.addTabAnim) {
                        return
                    }
                    if (keptPrevFrame != null) {
                        try {
                            val visibility = keptPrevFrame.visibility
                            if (visibility == View.VISIBLE) {
                                keptPrevFrame.setVisibility(View.GONE)
                            }
                            if (visibility != View.INVISIBLE) {
                                keptPrevFrame.refreshPage()
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogs.layoutTabFrames", e)
                        }
                    }
                    if (nextFrame != null) {
                        try {
                            val visibility = nextFrame.visibility
                            if (visibility == View.VISIBLE) {
                                nextFrame.setVisibility(View.GONE)
                            }
                            if (visibility != View.INVISIBLE) {
                                nextFrame.refreshPage()
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogs.layoutTabFrames", e)
                        }
                    }
                    trimOldTabs()
                }
            }

        }
    }

    fun isInTabGroup(currentTabIndex: Int): kotlin.Boolean {
        with(wa) {
            val tab = tabItemAt(currentTabIndex) ?: return false
            val prevItem = tabItemAt(currentTabIndex - 1)
            if (prevItem != null && prevItem.groupId == tab.groupId) {
                return true
            }
            val nextItem = tabItemAt(currentTabIndex + 1)
            return nextItem != null && nextItem.groupId == tab.groupId

        }
    }

    fun reloadTabsForMode(secret: kotlin.Boolean, tabs: ArrayList<WebTabItem?>?, currentTabIndex: Int, secretMode: kotlin.Boolean) {
        with(wa) {
            if (SyncSettings.secretMode.value != secretMode) {
                if ((secret == true)) {
                    setTabList(tabs, currentTabIndex)
                }
                switchSecretMode(secretMode)
                return
            }
            if (!secret) {
                addTabPlain(null, newTabUrl(), true, tabAddDone(this))
                return
            }
            if (tabs.isNullOrEmpty()) {
                rebuildTabs(false)
                return
            }
            setTabList(tabs, currentTabIndex)
            reloadTabViews(reloadTabsAdd(this))

        }
    }

    /** Puts [tabs] in place of the tab list and makes [index] the current tab. */
    fun setTabList(tabs: ArrayList<WebTabItem?>?, index: Int) {
        with(wa) {
            tabsState.replaceTabs(tabs)
            currentTabIndex = index

        }
    }

    fun applyTabList(currentTabIndex: Int, tabs: ArrayList<WebTabItem?>?) {
        with(wa) {
            if (tabs.isNullOrEmpty()) {
                rebuildTabs(false)
                return
            }
            setTabList(tabs, currentTabIndex)
            reloadTabViews(TabBarRefresh(this))

        }
    }

    fun clampTabIndex() {
        with(wa) {
            val tabItems = tabsState.tabItems
            var currentSecretIndex = 0
            val size = if (tabItems != null) tabItems.size else 0
            var currentTabIndex = this.currentTabIndex
            if (currentTabIndex >= size) {
                currentTabIndex = size - 1
                this.currentTabIndex = currentTabIndex
            }
            if (currentTabIndex < 0) {
                this.currentTabIndex = 0
            } else {
                currentSecretIndex = currentTabIndex
            }
            if (SyncSettings.secretMode.value) {
                val tabBarScrollIndex = PrefSync.currentSecretIndex
                if (tabBarScrollIndex != currentSecretIndex) {
                    dialogsState.tabBarScrollIndex = tabBarScrollIndex
                    PrefSync.currentSecretIndex = currentSecretIndex
                    return
                }
                return
            }
            val tabBarScrollIndex = SyncSettings.normalIndex.value
            if (tabBarScrollIndex != currentSecretIndex) {
                dialogsState.tabBarScrollIndex = tabBarScrollIndex
                SyncSettings.editLocal { set(SyncSettings.normalIndex, currentSecretIndex) }
            }

        }
    }

    fun onTabAdded(isAdded: kotlin.Boolean) {
        with(wa) {
            val addressEditAfterAdd = BrowserSettings.tabKeypad.value && (isAdded == true)
            barsState.addressEditAfterAdd = addressEditAfterAdd
            if (!addressEditAfterAdd || AlbumSettings.tabAnim.value) {
                return
            }
            resumeAddressEditAfterAdd()

        }
    }

    fun applyTabLimit(tabLimitListener: TabLimitListener?) {
        with(wa) {
            var tabsToClose: ArrayList<WebTabItem?>?
            var tabsToReparent: ArrayList<WebTabItem?>?
            val tabs: ArrayList<WebTabItem?>? = tabsState.tabItems
            if (ZtwoSettings.tabLimit.value < 3 || tabs == null || tabs.size <= ZtwoSettings.tabLimit.value) {
                tabLimitListener?.onLimitApplied(false)
                return
            }
            if (dialogsState.applyTabLimitBusy) {
                return
            }
            val keptTabs: ArrayList<WebTabItem?> = ArrayList()
            val oldTabs = tabsState.tabItems.orEmpty()
            val size = oldTabs.size
            val currentTabIndex = this.currentTabIndex
            val tabLimit = ZtwoSettings.tabLimit.value
            var index = currentTabIndex - (tabLimit / 2)
            if (index < 0) {
                index = 0
            }
            var lastIndex = (index + tabLimit) - 1
            if (lastIndex >= size) {
                lastIndex = size - 1
                index = size - tabLimit
            }
            var parentId: Long = -1
            var tabIndex = 0
            tabsToClose = null
            tabsToReparent = null
            var position = 0
            // every tab once: outside [index, lastIndex] it is closed, inside it is kept (a null entry is dropped)
            while (tabIndex < size) {
                val tab = oldTabs[tabIndex]
                if (tab != null) {
                    if (tabIndex < index || tabIndex > lastIndex) {
                        val webNestFrame = tab.webFrame
                        if (webNestFrame != null) {
                            webNestFrame.destroyFrame(null)
                            tab.webFrame = null
                        }
                        if (tabsToClose == null) {
                            tabsToClose = ArrayList()
                        }
                        tabsToClose.add(tab)
                    } else {
                        keptTabs.add(tab)
                        val otherParent = tab.parentId != parentId
                        tab.parentId = parentId
                        tab.position = position
                        parentId = tab.uid
                        position++
                        if (otherParent) {
                            if (tabsToReparent == null) {
                                tabsToReparent = ArrayList()
                            }
                            val copy = WebTabItem()
                            copy.uid = tab.uid
                            copy.parentId = tab.parentId
                            tabsToReparent.add(copy)
                        }
                    }
                }
                tabIndex++
            }
            tabsState.replaceTabs(keptTabs)
            this.currentTabIndex -= index
            val closedTabs = tabsToClose
            val reparentedTabs = tabsToReparent
            dialogsState.applyTabLimitJob = startJob {
                nextTurn()
                if (!closedTabs.isNullOrEmpty() || !reparentedTabs.isNullOrEmpty()) {
                    TabWrites.run(appContext, "applyTabLimit") { context ->
                        ch.opumlabs.opumbrowser.db.book.DbBookTab.updateParents(context, reparentedTabs)
                        ch.opumlabs.opumbrowser.db.book.DbBookTab.deleteTabs(context, closedTabs)
                    }
                }
                clampTabIndex()
                nextTurn()
                tabLimitListener?.onLimitApplied(true)
            }

        }
    }
}
