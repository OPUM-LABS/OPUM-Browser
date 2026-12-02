package ch.opumlabs.opumbrowser.web

import android.database.Cursor
import android.webkit.WebViewDatabase
import ch.opumlabs.opumbrowser.R as AppR
import com.bumptech.glide.Glide
import ch.opumlabs.opumbrowser.data.DataAlbum
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.DbUtil.query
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
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.clearAll
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.clearOld
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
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
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearAll
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.trimOld
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearAll
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.FileNames.deleteRecursive
import ch.opumlabs.opumbrowser.main.FileNames.showToastText
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.WebData.clearAppData
import ch.opumlabs.opumbrowser.main.WebData.clearBrowsingData
import ch.opumlabs.opumbrowser.main.WebData.clearCacheDirs
import ch.opumlabs.opumbrowser.main.WebData.clearCookies
import ch.opumlabs.opumbrowser.main.WebData.ensureWebViewDir
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.saveIndexes
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebNestView.WebBundleListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.io.File
import java.lang.Exception
import java.util.Locale

/* Leaving the browser: finish, exit (with its clean-up of page data) and destroy. */

fun WebViewActivity.lifecycleFinish() {
    val messageId: Int
    if (tabsState.restarting) {
        return
    }
    tabsState.restarting = true
    pageState.sendingToBackground = false
    if (BrowserSettings.exitNoti.value) {
        val deleteSummary = ch.opumlabs.opumbrowser.ui.settings.PrivacySettingsActivity.exitDeleteSummary(this)
        if (!deleteSummary.isNullOrEmpty()) {
            val exitDelete = BrowserSettings.exitDelete.value
            if (exitDelete == 126) {
                messageId = AppR.string.exit_noti_2
            } else {
                var exitNoti = AppR.string.exit_noti_1
                val noteText = if ((exitDelete and 4) == 4) AppR.string.exit_noti_2 else exitNoti
                if ((exitDelete and 8) != 8 && (exitDelete and 16) != 16) {
                    exitNoti = noteText
                }
                messageId = if ((exitDelete and 32) == 32 || (exitDelete and 64) == 64) AppR.string.exit_noti_2 else exitNoti
            }
            showToastText(this, String.format(Locale.US, getString(messageId), deleteSummary))
        }
    }
    miscState.filterService?.let { mainFilterSvc ->
        mainFilterSvc.release()
        miscState.filterService = null
    }
    miscState.scriptService?.let { mainScriptSvc ->
        mainScriptSvc.release()
        miscState.scriptService = null
    }
    val handler = mainHandler ?: return
    handler.post { exitCleanup(this) }
}

fun WebViewActivity.lifecycleOnDestroy(superOnDestroy: () -> Unit) {
    miscState.eventReceiver?.let { eventReceiver ->
        unregisterReceiver(eventReceiver)
        miscState.eventReceiver = null
    }
    DataTrans.instance(appContext).languages = null
    if (!isClosing) {
        isClosing = true
        pageState.addPullViewJob?.cancel()
        closeAllDialogs()
        closePopupMenus()
        miscState.filterService?.let { mainFilterSvc ->
            mainFilterSvc.release()
            miscState.filterService = null
        }
        miscState.scriptService?.let { mainScriptSvc ->
            mainScriptSvc.release()
            miscState.scriptService = null
        }
        shutdownTts()
    }
    videoFrame?.let { webVideoFrame ->
        webVideoFrame.exitCustomView()
        videoFrame = null
    }
    superOnDestroy()
    cancelSuggestions()
    newsState.quickNews?.let { quickNews ->
        quickNews.release()
        newsState.quickNews = null
    }
    newsState.newsListType = 0
    newsState.transNews?.let { mainTransNews ->
        mainTransNews.release()
        newsState.transNews = null
    }
    removeLoadView()
    miscState.emgLoad?.let { webEmgLoad ->
        webEmgLoad.release()
        miscState.emgLoad = null
    }
    miscState.hmgLoad?.let { webHmgLoad ->
        webHmgLoad.release()
        miscState.hmgLoad = null
    }
    miscState.glide = null
    pageFind.exit(true)
    clearPermissionRequest()
    webDestroy?.let { mainWebDestroy ->
        mainWebDestroy.outer = null
        mainWebDestroy.handler = null
        mainWebDestroy.webBusyListener = null
        mainWebDestroy.delItems = null
        webDestroy = null
    }
    this.barsState.keyHelper?.let { keyHelper ->
        keyHelper.keyListener = null
        keyHelper.decorRoot = null
        keyHelper.padView = null
        this.barsState.keyHelper = null
    }
    pageState.webBody?.let { webBody ->
        webBody.topPaint = null
        webBody.topRect = null
        webBody.bottomPaint = null
        webBody.bottomRect = null
        webBody.editPaint = null
        webBody.editLeftRect = null
        webBody.editTopRect = null
        webBody.editRightRect = null
        webBody.editBottomRect = null
        webBody.sizeCallback = null
        webBody.handCallback = null
        pageState.webBody = null
    }
    this.webCoord?.let { webCoord ->
        webCoord.clearIcon()
        webCoord.seekListener = null
        webCoord.captureListener = null
        webCoord.pullListener = null
        this.webCoord = null
    }
    this.barsState.topBarFrame?.let { topBarFrame ->
        topBarFrame.linePaint = null
        topBarFrame.mainBar = null
        topBarFrame.secondBar = null
        topBarFrame.tabBarView = null
        this.barsState.topBarFrame = null
    }
    this.barsState.bottomBarFrame?.let { bottomBarFrame ->
        bottomBarFrame.linePaint = null
        bottomBarFrame.mainBar = null
        bottomBarFrame.secondBar = null
        bottomBarFrame.tabBarView = null
        this.barsState.bottomBarFrame = null
    }
    barsState.topBarView?.let { topBarView ->
        topBarView.release()
        barsState.topBarView = null
    }
    barsState.bottomBarView?.let { bottomBarView ->
        bottomBarView.release()
        barsState.bottomBarView = null
    }
    barsState.editorBar?.let { editorBar ->
        editorBar.release()
        barsState.editorBar = null
    }
    this.barsState.engineIcon?.let { engineIcon ->
        engineIcon.release()
        this.barsState.engineIcon = null
    }
    barsState.addrLeftIcon?.let { addrLeftIcon ->
        addrLeftIcon.release()
        barsState.addrLeftIcon = null
    }
    barsState.addrRightIcon?.let { addrRightIcon ->
        addrRightIcon.release()
        barsState.addrRightIcon = null
    }
    this.barsState.deleteIcon?.let { deleteIcon ->
        deleteIcon.release()
        this.barsState.deleteIcon = null
    }
    this.dialogsState.editAuto?.let { editAuto ->
        editAuto.release()
        this.dialogsState.editAuto = null
    }
    pageState.progressBar?.let { progressBar ->
        progressBar.release()
        pageState.progressBar = null
    }
    tabsState.currentFrame?.let { webNestFrame ->
        webNestFrame.releaseFrame()
        tabsState.currentFrame = null
    }
    currentPage = null
    this.pageState.pullView?.let { pullView ->
        pullView.refreshListener = null
        pullView.spinner = null
        pullView.decelerate = null
        pullView.scaleDownAnim = null
        pullView.alphaStartAnim = null
        pullView.alphaMaxAnim = null
        this.pageState.pullView = null
    }
    this.tabsState.swipeTabFrame?.let { swipeTabFrame ->
        swipeTabFrame.releaseFrame()
        this.tabsState.swipeTabFrame = null
    }
    tabsState.swipePrevFrame?.let { swipePrevFrame ->
        swipePrevFrame.releaseFrame()
        tabsState.swipePrevFrame = null
    }
    tabsState.tabBarView = null
    this.floatingState.sideButton?.let { sideButton ->
        sideButton.release()
        this.floatingState.sideButton = null
    }
    tabsState.tabBar?.let { webTabBarAdapter ->
        webTabBarAdapter.release()
        tabsState.tabBar = null
    }
    this.floatingState.scrollBar?.let { scrollBar ->
        scrollBar.releaseAll()
        this.floatingState.scrollBar = null
    }
    floatingState.upButton?.let { webUpView ->
        webUpView.release()
        floatingState.upButton = null
    }
    this.barsState.topDownIcon?.let { topDownIcon ->
        this.barsState.topDownIcon = null
    }
    barsState.bottomDownIcon?.let { bottomDownIcon ->
        barsState.bottomDownIcon = null
    }
    floatingState.imageButton?.let { webDownView ->
        webDownView.release()
        floatingState.imageButton = null
    }
    this.floatingState.leftScrollNavi?.let { leftScrollNavi ->
        leftScrollNavi.release()
        this.floatingState.leftScrollNavi = null
    }
    floatingState.rightScrollNavi?.let { rightScrollNavi ->
        rightScrollNavi.release()
        floatingState.rightScrollNavi = null
    }
    floatingState.gestureHint?.let { gestureHint ->
        gestureHint.release()
        floatingState.gestureHint = null
    }
    dialogsState.mainMenuItems = null
    dialogsState.mainMenuItems2 = null
    barsState.barScroll = null
    pageLayout = null
    dialogsState.topBehavior = null
    barsState.behaviorBot = null
    barsState.touchFrame = null
    translateState.transLangCode = null
    translateState.transText = null
    translateState.transBannerClass = null
    pageState.pageUrl = null
    pageState.stateItem = null
    pageState.blobPageUrl = null
    bridgeState.instaAppId = null
    pageState.videoPageUrl = null
    videoState.videoCheckUrl = null
    videoState.rateScriptUrl = null
    pageState.adsDialogUrl = null
    captureState.printJob = null
    tabsState.gestureDetector = null
    tabsState.replaceTabs(null)
    tabsState.tabUsageOrder = null
    if (!pageState.finishRequested || AppState.exiting) {
        return
    }
    AppState.exiting = true
    try {
        System.exit(0)
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityExit.lifecycleOnDestroy", e)
    }
}

fun WebViewActivity.finishImpl(superFinish: () -> Unit) {
    var found = false
    var cursor: Cursor? = null
    var time: Long = 0
    if (SyncSettings.secretMode.value) {
        clearAppData(appContext)
    }
    PrefSync.saveIndexes(appContext)
    flushCookies(appContext, false)
    miscState.webClean?.let { webClean ->
        webClean.userBlocks = null
        webClean.userBlocksCopy = null
        webClean.started = false
        webClean.listener = null
        miscState.webClean = null
    }
    if ((BrowserSettings.exitDelete.value and 2) == 2) {
        DbBookRecent.clearAll(appContext)
    } else if (ZtwoSettings.recentLimit.value > 0) {
        trimOld(appContext, false)
        if (ZtwoSettings.recentSecret.value) {
            trimOld(appContext, true)
        }
    }
    val deleteBit = BrowserSettings.exitDelete.value and 4
    val context = appContext
    if (deleteBit == 4) {
        DbBookHistory.clearAll(context)
        found = true
    } else {
        DbBookHistory.clearOld(context)
        found = false
    }
    if ((BrowserSettings.exitDelete.value and 8) == 8) {
        ensureWebViewDir(appContext)
    }
    if ((BrowserSettings.exitDelete.value and 16) == 16) {
        val appContext = appContext
        ch.opumlabs.opumbrowser.glide.ImageCache.clearMemory()
        // Glide's disk cache may only be cleared off the main thread; finish() runs on it, so the old inline
        // assertBackgroundThread made this silently skip and the image cache survived "clear cache on exit"
        val glideContext = appContext?.applicationContext
        if (glideContext != null) {
            Background.run(glideContext) {
                try {
                    Glide.get(glideContext).clearDiskCache()
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityExit.finishImpl", e)
                }
            }
        }
        clearCacheDirs(appContext)
    }
    val exitDelete = BrowserSettings.exitDelete.value
    val deleteCookies = (exitDelete and 32) == 32
    val deleteCache = (exitDelete and 64) == 64
    val prefSync = PrefSync.get(appContext, false)
    if (deleteCookies) {
        val appContext = appContext
        if (deleteCache) {
            DbBookTab.clearAll(appContext)
            SyncSettings.editLocal { set(SyncSettings.normalIndex, 0) }
            PrefSync.currentSecretIndex = 0
            PrefSync.normalIndex = 0
            PrefSync.savedIndex = 0
            prefSync.removeKey("mNormalIndex")
            prefSync.removeKey("mSecretIndex")
        } else {
            DbBookTab.clearSecret(appContext, false)
            SyncSettings.editLocal { set(SyncSettings.normalIndex, 0) }
            PrefSync.normalIndex = 0
            prefSync.removeKey("mNormalIndex")
        }
    } else if (deleteCache) {
        DbBookTab.clearSecret(appContext, true)
        PrefSync.currentSecretIndex = 0
        PrefSync.savedIndex = 0
        prefSync.removeKey("mSecretIndex")
    }
    prefSync.save()
    if (found && deleteCookies && deleteCache) {
        val appContext = appContext
        if (appContext == null) {
            val dbBookIcon = DbBookIcon.cached
        } else {
            deleteWhere(DbBookIcon.get(appContext).writableDatabase, "DbBookIcon_table", null, null)
        }
    } else {
        val appContext = appContext
        val dbBookIcon = DbBookIcon.cached
        if (appContext != null) {
            try {
                cursor = DbUtil.query(
                    DbBookIcon.get(appContext).writableDatabase,
                    "DbBookIcon_table",
                    arrayOf<String?>("_time"),
                    null,
                    null,
                    "_time DESC"
                )
                if (cursor != null) {
                    try {
                        if (cursor.count <= 500 || !cursor.moveToPosition(499)) {
                            time = 0
                        } else {
                            time = cursor.getLong(cursor.getColumnIndex("_time"))
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityExit.finishImpl", e)
                    }
                } else {
                    time = 0
                }
            } catch (_: Exception) {
                cursor = null
            }
            cursor?.close()
            if (time > 0) {
                DbUtil.deleteWhere(
                    DbBookIcon.get(appContext).writableDatabase,
                    "DbBookIcon_table",
                    "_time<?",
                    arrayOf<String?>(time.toString())
                )
            }
        }
    }
    val pageContext = appContext
    if (pageContext != null) {
        try {
            deleteRecursive(File(pageContext.filesDir, ".page"))
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityExit.finishImpl", e)
        }
    }
    MainApp.lastToast = null
    val mainApp = MainApp.from(getApplicationContext())
    if (mainApp == null || !mainApp.downBinding) {
        pageState.finishRequested = true
    }
    superFinish()
}

/** Exit: closes the current tab (in the background, like before), shows the next one's address, then finishes. */
internal fun WebViewActivity.startExitApp() {
    if (tabsState.exitAppBusy) return
    val activity = this
    tabsState.exitAppJob = startJob {
        val closeTab = tabsState.currentFrame != null && tabItemAt(currentTabIndex) != null
        if (closeTab) {
            isExiting = true
            activity.removeTabAt(activity.currentTabIndex)
            val tab = tabItemAt(currentTabIndex)
            val pageUrl = if (tab != null) tab.tabUrl else null
            if (pageUrl.isNullOrEmpty()) {
                pageState.pageUrl = "file:///android_asset/shortcut.html"
                onStartPage = true
            } else {
                pageState.pageUrl = pageUrl
                onStartPage = "file:///android_asset/shortcut.html" == pageUrl
            }
        }
        nextTurn()
        finish()
    }
}

internal fun clearOnExit(webViewActivity: WebViewActivity): Runnable {
    return Runnable {
        val exitDelete = BrowserSettings.exitDelete.value
        if (exitDelete == 126) {
            webViewActivity.sendAppToBackground()
            return@Runnable
        }
        if (SyncSettings.secretMode.value) {
            if ((exitDelete and 64) == 64) {
                webViewActivity.sendAppToBackground()
                return@Runnable
            }
        } else if ((exitDelete and 32) == 32) {
            webViewActivity.sendAppToBackground()
            return@Runnable
        }
        val page: WebNestView? = webViewActivity.currentPage
        if (webViewActivity.isExiting || page == null || page.blank.blankPending) {
            webViewActivity.sendAppToBackground()
            return@Runnable
        }
        val tab = webViewActivity.tabItemAt(webViewActivity.currentTabIndex)
        if (tab == null) {
            webViewActivity.sendAppToBackground()
            return@Runnable
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.postDelayed(Runnable { sendToBackground(webViewActivity) }, 1000L)
        webViewActivity.currentPage?.save?.saveTabState(
            webViewActivity.tabsState.currentFrame,
            tab.uid,
            tab.tabUrl,
            BundleSavedToBackground(webViewActivity)
        )
    }
}

internal fun exitCleanup(webViewActivity: WebViewActivity) {
    val historyBit = BrowserSettings.exitDelete.value and 4
    val exitDelete = BrowserSettings.exitDelete.value
    val cacheBit = exitDelete and 8
    val handler = webViewActivity.mainHandler
    if (cacheBit == 8) {
        clearBrowsingData(handler, exitCleanup2(webViewActivity))
        return
    }
    if ((exitDelete and 16) != 16) {
        handler?.post(clearOnExit(webViewActivity))
    } else {
        if (handler == null) {
            return
        }
        handler.post(exitClearPage(webViewActivity))
    }
}

internal fun exitClearPage(webViewActivity: WebViewActivity): Runnable {
    fun clearHistoryStep() {
        webViewActivity.currentPage?.let { currentPage ->
            try {
                currentPage.clearHistory()
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityExit.clearHistoryStep", e)
            }
        }
        webViewActivity.mainHandler?.post(clearOnExit(webViewActivity))
    }
    return Runnable {
        webViewActivity.currentPage?.let { currentPage ->
            try {
                currentPage.clearCache(true)
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityExit.clearHistoryStep", e)
            }
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { clearHistoryStep() }
    }
}

internal fun restartBrowserTask(webViewActivity: WebViewActivity) {
    webViewActivity.restartBrowser()
}

internal fun restartBundleListener(webViewActivity: WebViewActivity): WebBundleListener {
    fun restartBrowser() {
        webViewActivity.restartBrowser()
    }
    return object : WebBundleListener {
        override fun onBundle() {
            val handler = webViewActivity.mainHandler ?: return
            handler.post { restartBrowser() }
        }
    }
}

internal fun restartClearAuth(wa: WebViewActivity): Runnable {
    fun clearAuthStep(): Runnable {
        fun clearCookies() {
            clearCookies(wa.appContext)
            val webViewActivity = wa
            webViewActivity.runInBackground { restartWithUrlTask(webViewActivity) }
        }
        return Runnable {
            val webViewActivity = wa
            try {
                WebViewDatabase.getInstance(webViewActivity.appContext).clearHttpAuthUsernamePassword()
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityExit.clearCookies", e)
            } catch (_: NoSuchMethodError) {
            }
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { clearCookies() }
        }
    }
    return Runnable {
        val handler = wa.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(clearAuthStep())
    }
}

internal fun exitCleanup2(wa: WebViewActivity): Runnable {
    fun exitCleanupStep(): Runnable {
        fun exitClearCookies() {
            clearCookies(wa.appContext)
            val webViewActivity = wa
            val deleteBit = BrowserSettings.exitDelete.value and 16
            val handler = webViewActivity.mainHandler
            if (deleteBit != 16) {
                handler?.post(clearOnExit(webViewActivity))
            } else {
                if (handler == null) {
                    return
                }
                handler.post(exitClearPage(webViewActivity))
            }
        }
        return Runnable {
            val webViewActivity = wa
            try {
                WebViewDatabase.getInstance(webViewActivity.appContext).clearHttpAuthUsernamePassword()
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityExit.exitClearCookies", e)
            } catch (_: NoSuchMethodError) {
            }
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { exitClearCookies() }
        }
    }
    return Runnable {
        val handler = wa.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(exitCleanupStep())
    }
}

internal fun sendToBackground(webViewActivity: WebViewActivity) {
    webViewActivity.sendAppToBackground()
}

class BundleSavedToBackground(val wa: WebViewActivity) : WebBundleListener {

    private fun sendToBackground() {
        val webViewActivity = wa
        webViewActivity.sendAppToBackground()
    }

    override fun onBundle() {
        val handler = wa.mainHandler ?: return
        handler.post { sendToBackground() }
    }
}

internal fun sendAppToBackground(webViewActivity: WebViewActivity) {
    webViewActivity.finishWithCleanup()
}

internal fun restartAppBundleListener(webViewActivity: WebViewActivity): WebBundleListener {
    fun restartApp() {
        webViewActivity.restartApp()
    }
    return object : WebBundleListener {
        override fun onBundle() {
            val handler = webViewActivity.mainHandler ?: return
            handler.post { restartApp() }
        }
    }
}

fun WebViewActivity.clearDataCaches() {
    if (dialogsState.loadDialogKind != 0 || miscState.dataCachesDirty) {
        dialogsState.loadDialogKind = 0
        miscState.dataCachesDirty = false
        DataAlbum.instance(appContext).clear()
        DataPdf.instance(appContext).clear()
        DataCmp.instance(appContext).clear()
        val dataUrl = DataUrl.instance(appContext)
        dataUrl.urls = null
        dataUrl.thumbUrls = null
    }
}

fun WebViewActivity.restartApp() {
    if (miscState.appRestartRequested) {
        return
    }
    miscState.appRestartRequested = true
    Background.run(appContext) { restartNow(this) }
}
