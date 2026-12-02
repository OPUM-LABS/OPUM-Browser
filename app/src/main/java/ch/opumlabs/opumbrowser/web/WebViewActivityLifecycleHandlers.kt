package ch.opumlabs.opumbrowser.web

import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.view.GestureDetector
import android.view.View
import android.view.Window
import androidx.core.view.ViewCompat
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.clearDone
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.pathById
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.urlById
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
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.hasPath
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.nextColor
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.loadTabs
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.hasPath
import ch.opumlabs.opumbrowser.db.book.DbTabState
import ch.opumlabs.opumbrowser.db.book.DbTabState.Companion.stateById
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.help.KeyHelper
import ch.opumlabs.opumbrowser.main.AppActions
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.BitmapUtil.decodeResource
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.ImageUtil.backupBitmapCopy
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainActivity.MainHeightListener
import ch.opumlabs.opumbrowser.main.MainActivity.MainInsetListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.noOp
import ch.opumlabs.opumbrowser.main.MainUtil.notifyBookUpdate
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.findMediaJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyWindowBrightness
import ch.opumlabs.opumbrowser.main.ScreenUtil.initMaxTextureSize
import ch.opumlabs.opumbrowser.main.ScreenUtil.updateCutoutInsets
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.TextFormat.trimMemoryCaches
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.WebData.initUserAgent
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefPath.Companion.savePaths
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBoolNow
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.saveIndexes
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.saveNews
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.MyBarView.BarListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.widget.WidgetSearchProviderDark
import ch.opumlabs.opumbrowser.widget.WidgetSearchProviderLight
import java.io.ByteArrayOutputStream
import java.lang.Exception
import java.util.ArrayList

/* The browser's lifecycle listeners: window height, configuration change, app events, start-up, resume, exit, saving the tab list and the main bar listener. */

internal fun windowHeightCheck(webViewActivity: WebViewActivity): Runnable {
    fun statusBarCheck() {
        if (BrowserSettings.showStatus.value) {
            MainSettings.editLocal { set(MainSettings.statusConfirmed, false) }
        }
        if (BrowserSettings.showNavi.value) {
            MainSettings.editLocal { set(MainSettings.naviConfirmed, false) }
            MainSettings.editLocal { set(MainSettings.naviHeight, 0) }
        }
        updateCutoutInsets(webViewActivity.appContext, webViewActivity.window, webViewActivity.decorViewCached())
        if (webViewActivity.videoFrame != null) return
        val handler = webViewActivity.mainHandler ?: return
        handler.post { updateSystemBarPadding(webViewActivity) }
    }
    return Runnable {
        webViewActivity.runInBackground(Runnable { statusBarCheck() })
    }
}

internal fun windowHeightListener(webViewActivity: WebViewActivity): MainHeightListener {
    return object : MainHeightListener {
        override fun onHeightChanged() {
            if (webViewActivity.videoFrame != null) return
            val handler = webViewActivity.mainHandler ?: return
            handler.post { updateSystemBarPadding(webViewActivity) }
        }
    }
}

internal fun configChangeRelayout(webViewActivity: WebViewActivity): Runnable {
    fun relayout() {
        if (webViewActivity.videoFrame == null && isDarkMode()) {
            if (TtsSettings.webLand.value == 0 && TtsSettings.webLand2.value == 0) {
                return
            }
            val themeColor = webViewActivity.pageThemeColor()
            webViewActivity.updateWindowBgColor(themeColor, webViewActivity.pageThemeLight())
            webViewActivity.applyBodyColors(themeColor, webViewActivity.navBarColorNow())
        }
    }
    return Runnable {
        if (webViewActivity.videoFrame == null) {
            val webCoord = webViewActivity.webCoord
            if (webCoord == null) {
                return@Runnable
            }
            webCoord.post { relayout() }
        }
    }
}

class BrowserEventReceiver(val wa: WebViewActivity) : BroadcastReceiver() {

    private fun handleEvent() {
        val webViewActivity = wa
        val intent = webViewActivity.downloadsState.eventReceiverItem
        var downPath: String? = null
        webViewActivity.downloadsState.eventReceiverItem = null
        if (intent == null || webViewActivity.webCoord == null) {
            return
        }
        val status = intent.getIntExtra("EXTRA_STATUS", DownStatus.DONE)
        if (ZoneSettings.notiDown.value || status != DownStatus.DONE) {
            val downId = intent.getLongExtra("EXTRA_ID", -1L)
            val mime = intent.getStringExtra(Extras.MIME)
            if (status != DownStatus.PAUSED) {
                if (status == DownStatus.DONE) {
                    downPath = DbBookDown.pathById(webViewActivity.appContext, downId)
                } else {
                    downPath = DbBookDown.urlById(webViewActivity.appContext, downId)
                    if (status == DownStatus.FAILED && MainDownSvc.isLiveUrl(downPath)) {
                        downPath = "live"
                    }
                }
            }
            webViewActivity.requestOpenTypeDialog(downId, status, downPath, mime, 0)
        }
    }

    private fun eventReceiverLaterTask(): Runnable {
        fun handleEventText() {
            val webViewActivity = wa
            val eventReceiverText = webViewActivity.downloadsState.eventReceiverText
            webViewActivity.downloadsState.eventReceiverText = null
            if (webViewActivity.webCoord == null) {
                return
            }
            MainUtil.noOp(eventReceiverText)
        }
        return Runnable {
            val webViewActivity = wa
            if (webViewActivity.webCoord == null) {
                return@Runnable
            }
            webViewActivity.runInBackground(Runnable { handleEventText() })
        }
    }

    private fun pipSkipBack() {
        val webViewActivity = wa
        webViewActivity.videoFrame?.let { webVideoFrame ->
            webVideoFrame.pipSkipBack()
            return
        }
        if (webViewActivity.videoState.backPlayOn) {
            val currentPage = webViewActivity.currentPage
            val backPlaySrc = webViewActivity.bridgeState.backPlaySrc
            if (currentPage != null) {
                val sb = findMediaJs(backPlaySrc)
                sb.append("if(ele){var pos=ele.currentTime;if(pos>10){ele.currentTime=pos-10;}else{ele.currentTime=0;}}")
                sb.insert(0, "(function(){")
                sb.append("})();")
                evalJs(currentPage, sb.toString(), false)
            }
        }
    }

    private fun pipTogglePlay() {
        val webViewActivity = wa
        webViewActivity.videoFrame?.let { webVideoFrame ->
            webVideoFrame.pipTogglePlay()
            return
        }
        if (webViewActivity.videoState.backPlayOn) {
            val currentPage = webViewActivity.currentPage
            val backPlaySrc = webViewActivity.bridgeState.backPlaySrc
            if (currentPage != null) {
                val sb = findMediaJs(backPlaySrc)
                sb.append("if(ele){if(ele.paused){ele.play();}else{ele.pause();}}")
                sb.insert(0, "(function(){")
                sb.append("})();")
                evalJs(currentPage, sb.toString(), false)
            }
        }
    }

    private fun pipSkipForward() {
        val webViewActivity = wa
        webViewActivity.videoFrame?.let { webVideoFrame ->
            webVideoFrame.pipSkipForward()
            return
        }
        if (webViewActivity.videoState.backPlayOn) {
            val currentPage = webViewActivity.currentPage
            val backPlaySrc = webViewActivity.bridgeState.backPlaySrc
            if (currentPage != null) {
                val sb = findMediaJs(backPlaySrc)
                sb.append("if(ele){var pos=ele.currentTime;if(pos+10<ele.duration){ele.currentTime=pos+10;}else{ele.currentTime=ele.duration;}}")
                sb.insert(0, "(function(){")
                sb.append("})();")
                evalJs(currentPage, sb.toString(), false)
            }
        }
    }

    private fun stopBackgroundPlayTask(): Runnable {
        return Runnable {
            val webViewActivity = wa
            webViewActivity.stopBackgroundPlay(true, !webViewActivity.bridgeState.backPlayAudioOnly)
        }
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent != null) {
            val action = intent.action
            val webViewActivity = wa
            when (action) {
                AppActions.BACK_STOP -> if (webViewActivity.webCoord != null && webViewActivity.videoState.backPlayOn) {
                    webViewActivity.mainHandler?.post(stopBackgroundPlayTask())
                }

                AppActions.SECRET_EXIT -> if (webViewActivity.webCoord != null && SyncSettings.secretMode.value) {
                    webViewActivity.switchSecretMode(false)
                    return
                }

                AppActions.DOWN_DELETE -> if (webViewActivity.webCoord != null) {
                    val stringExtra = intent.getStringExtra("EXTRA_PATH")
                    if (!stringExtra.isNullOrEmpty()) {
                        webViewActivity.downloadsState.eventReceiverText = stringExtra
                        webViewActivity.webCoord?.postDelayed(eventReceiverLaterTask(), 2000L)
                    }
                }

                AppActions.DOWN_COMPLETE -> if (webViewActivity.webCoord != null) {
                    webViewActivity.downloadsState.eventReceiverItem = intent
                    webViewActivity.runInBackground(Runnable { handleEvent() })
                }

                AppActions.PIP_FFWD -> if (webViewActivity.webCoord != null) {
                    val exitHandler: Handler? = if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn)) webViewActivity.mainHandler else null
                    if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn) && exitHandler != null) {
                        exitHandler.post { pipSkipForward() }
                    }
                }

                AppActions.PIP_FRWD -> if (webViewActivity.webCoord != null) {
                    val pauseHandler: Handler? = if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn)) webViewActivity.mainHandler else null
                    if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn) && pauseHandler != null) {
                        pauseHandler.post { pipSkipBack() }
                    }
                }

                AppActions.PIP_PLAY -> if (webViewActivity.webCoord != null) {
                    val playHandler: Handler? = if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn)) webViewActivity.mainHandler else null
                    if ((webViewActivity.videoFrame != null || webViewActivity.videoState.backPlayOn) && playHandler != null) {
                        playHandler.post { pipTogglePlay() }
                    }
                }
            }
        }
    }
}

class TabEditApplied(val wa: WebViewActivity) : DialogApplyListener {
    override fun onApply() {
        val webViewActivity = wa
        webViewActivity.dialogsState.tabEditDialog?.let { dialogTabEdit ->
            dialogTabEdit.dismiss()
            webViewActivity.dialogsState.tabEditDialog = null
        }
        webViewActivity.tabsState.tabBar?.notifyAllTabs()
    }
}

internal fun mainBarListener(webViewActivity: WebViewActivity): BarListener {
    return object : BarListener {
        override fun onItemClick(id: Int, view: View?, isLong: Boolean) {
            // 0 was the "https:// / www." menu, removed 2026-11-27 (it took the focus, the keyboard closed and the menu was
            // left floating); older settings may still list it, the bar skips it
            if (id == 0) return
            if (id != 1) {
                if (id != 2 || webViewActivity.dialogsState.menuItemBusy) {
                    return
                }
                webViewActivity.startVoiceSearch()
                return
            }
            // 1: the QR button (it only closed the editing before; 2026-11-27)
            webViewActivity.startQrScan()
        }
    }
}

internal fun applyBarColors(webViewActivity: WebViewActivity) {
    val themeColor = webViewActivity.barsState.themeColor
    val themeLight = webViewActivity.miscState.themeLight
    webViewActivity.pageFind.applyColors(themeColor, themeLight)
    webViewActivity.tintProgressBar(themeColor)
    webViewActivity.floatingState.upButton?.setBgColors(webViewActivity.onStartPage)
    webViewActivity.translateState.transFloatButton?.let { view ->
        if (AppState.darkUi) {
            view.setBackgroundResource(AppR.drawable.trans_logo_short_back_white)
        } else {
            view.setBackgroundResource(AppR.drawable.trans_logo_short_back_color)
        }
    }
    webViewActivity.floatingState.scrollBar?.setPreColor(if (AppState.darkUi) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt())
    webViewActivity.pageState.pullView?.applyColors(webViewActivity.onStartPage)
}

internal fun resumeInit(webViewActivity: WebViewActivity) {
    val updated = AppState.startupPending
    val activity = webViewActivity
    if (updated) {
        AppState.startupPending = false
        try {
            DbBookDown.clearDone(activity.appContext)
            if (!MainSettings.widgetBook.value.isNullOrEmpty()) {
                notifyBookUpdate(activity.appContext, true)
            }
            activity.appContext?.let { context ->
                val light = Intent(context, WidgetSearchProviderLight::class.java)
                light.action = AppActions.SRCHGET_UPDATE
                context.sendBroadcast(light)
                val dark = Intent(context, WidgetSearchProviderDark::class.java)
                dark.action = AppActions.SRCHGET_UPDATE
                context.sendBroadcast(dark)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycleHandlers.resumeInit", e)
        }
    }
    if (BrowserSettings.checkDown.value || updated) {
        activity.checkPendingDownloads()
    }
}

/**
 * Safety net for states that wait for an outside callback (keyboard animation, pop-up creation, secret mode switch):
 * when a touch has been blocked for long, they are let go. The browser's own multi-step actions are jobs and end by
 * themselves (WebViewActivityJobs.kt), so they are not touched here.
 */
fun WebViewActivity.releaseStuckWaits() {
    gestureState.blockedTouchDownTime = 0L
    barsState.imeAnimating = false
    pageState.popupWindowPending = false
    dialogsState.secretModeSwitching = false
    val webVideoFrame = videoFrame ?: return
    webVideoFrame.scriptLoaded()
}

fun WebViewActivity.isInputBusy(): kotlin.Boolean {
    this.currentPage?.let { currentPage ->
        return quickState.editingAddress || barsState.keyboardOpen || currentPage.coversPage() || quickState.quickSchEdit != null || videoFrame != null
    }
    return false
}

fun WebViewActivity.finishStartup() {
    val found: kotlin.Boolean
    if (webCoord != null) {
        if (!quickState.tabBarRefreshed) {
            quickState.tabBarRefreshed = true
            pageTabs.refreshTabBar(2, true)
        }
        val window: Window? = if (!MainConst.isApi30 && barsState.keyHelper == null && appContext != null) getWindow() else null
        if (!MainConst.isApi30 && barsState.keyHelper == null && appContext != null && window != null) {
            window.setSoftInputMode(16)
            barsState.keyHelper =
                KeyHelper(appContext, webCoord, BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, keyHelperListener(this))
        }
        if (!barsState.imeAnimationSet) {
            barsState.imeAnimationSet = true
            decorViewCached()?.let { view ->
                val wvaQuickSearchImeAnimation: QuickSearchImeAnimation = QuickSearchImeAnimation(this)
                ViewCompat.setWindowInsetsAnimationCallback(view, wvaQuickSearchImeAnimation)
            }
        }
        startWebClean()
        if (!quickState.sdkVersionChecked) {
            quickState.sdkVersionChecked = true
            var isFolder = false
            if (PathSettings.sdkVer.value < Build.VERSION.SDK_INT) {
                PathSettings.editLocal { set(PathSettings.sdkVer, Build.VERSION.SDK_INT) }
                found = true
            } else {
                found = false
            }
            if (PathSettings.checkPath.value) {
                PathSettings.editLocal { set(PathSettings.checkPath, false) }
                if (PathSettings.pathDown.value.isNullOrEmpty() && PathSettings.pathAlbum.value.isNullOrEmpty() && PathSettings.docUri.value.isNullOrEmpty()
                ) {
                    isFolder = true
                } else {
                    PathSettings.editLocal { set(PathSettings.pathDown, "") }
                    PathSettings.editLocal { set(PathSettings.pathAlbum, "") }
                    PathSettings.editLocal { set(PathSettings.docUri, "") }
                    PrefPath.savePaths(appContext)
                    if (!isClosing && !isAnyDialogOpen()) {
                        dialogsState.pathsResetDialog?.let { dialogConfirm ->
                            dialogConfirm.dismiss()
                            dialogsState.pathsResetDialog = null
                        }
                        val pathsResetDialog = DialogConfirm(
                            this,
                            null as String?,
                            null as String?,
                            pathsResetDialogButtons(this)
                        )
                        dialogsState.pathsResetDialog = pathsResetDialog
                        pathsResetDialog.setOnDismissListener(pathsResetDialogDismissed(this))
                    }
                }
            } else {
                isFolder = found
            }
            if (isFolder) {
                PrefPath.savePaths(appContext)
            }
        }
        if (tabsState.gestureDetector == null) {
            tabsState.gestureDetector = GestureDetector(this, GestureZoneListener(this))
        }
        val handler = mainHandler ?: return
    }
}

fun WebViewActivity.tabsForSave(): ArrayList<WebTabItem?>? {
    val tabItems = tabsState.tabItems
    var changed: ArrayList<WebTabItem?>? = null
    if (!tabItems.isNullOrEmpty()) {
        try {
            var previousUid: Long = -1
            var position = 0
            for (tab in tabItems) {
                if (tab != null) {
                    val newParent = tab.parentId != previousUid
                    tab.parentId = previousUid
                    tab.position = position
                    previousUid = tab.uid
                    position++
                    if (newParent) {
                        if (changed == null) {
                            changed = ArrayList()
                        }
                        val copy = WebTabItem()
                        copy.uid = tab.uid
                        copy.parentId = tab.parentId
                        changed.add(copy)
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycleHandlers.tabsForSave", e)
        }
    }
    return changed
}

internal fun mainInsetListener(webViewActivity: WebViewActivity): MainInsetListener {
    return object : MainInsetListener {
        override fun onInsetChanged(bottom: Int) {
            val runnable = webViewActivity.insetTask
            val keyboardOpen = bottom > 0
            if (keyboardOpen) {
                if (webViewActivity.isAnyDialogOpen()) {
                    return
                }
            } else if (!webViewActivity.barsState.keyboardOpen) {
                return
            }
            webViewActivity.barsState.keyboardHeight = bottom
            webViewActivity.barsState.keyboardOpen = keyboardOpen
            val handler = webViewActivity.mainHandler ?: return
            handler.removeCallbacks(runnable)
            webViewActivity.mainHandler?.post(runnable)
        }

        override fun onImeHidden() {
            if (webViewActivity.quickState.editingAddress || webViewActivity.barsState.keyboardOpen) {
                webViewActivity.pageBars.updateKeyboardState()
                webViewActivity.pageBars.layoutBars()
                webViewActivity.applyFindBarMargin()
            }
        }
    }
}

internal fun applySystemBarsAfterExpandTask(webViewActivity: WebViewActivity) {
    webViewActivity.applySystemBars()
}

internal fun updateSystemBarPadding(webViewActivity: WebViewActivity) {
    val showStatusBar = BrowserSettings.showStatus.value
    val showNavBar = BrowserSettings.showNavi.value
    webViewActivity.updateSystemBarPadding(showStatusBar, showNavBar)
}

internal fun createViews(wa: WebViewActivity): Runnable {
    fun createViewsStep(): Runnable {
        fun setUpEditorBarStep(): Runnable {
            fun applySystemBars() {
                val webViewActivity = wa
                val showStatus = BrowserSettings.showStatus.value
                val showNavi = BrowserSettings.showNavi.value
                webViewActivity.setSystemBarsHidden(showStatus, showNavi, false)
                val setupLock = wa.setupLock ?: return
                synchronized(setupLock) {
                    val activity = wa
                    activity.dialogsState.viewsCreated = true
                    if (activity.dialogsState.setupDone) {
                        activity.startPageSetup()
                    }
                }
            }
            return Runnable {
                val webViewActivity = wa
                webViewActivity.pageBars.setUpEditorBar()
                val handler = wa.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { applySystemBars() }
            }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.pageBars.createEditorBar()
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(setUpEditorBarStep())
        }
    }
    return Runnable {
        val webViewActivity = wa
        webViewActivity.pageQuick.addQuickSearch()
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(createViewsStep())
    }
}

internal fun onNewIntentTask(wa: WebViewActivity, intentUrl: String? = null): Runnable {
    fun handleIntentStep(checked: Boolean) {
        val webViewActivity = wa
        val intentUrl = intentUrl
        if (checked) {
            webViewActivity.showPopupBlockedSnackbar(intentUrl, null)
            return
        }
        webViewActivity.tabsState.addTabFromIntent = true
        webViewActivity.addTabInGroup(null, intentUrl, false, null)
        webViewActivity.tabsState.addTabFromIntent = false
    }
    return Runnable {
        val webViewActivity = wa
        // filter engine: the lists' $popup rules, blocked addresses, ad-like third-party targets
        val popupBlocked = ch.opumlabs.opumbrowser.web.filter.UboFilter.checkPopup(intentUrl, webViewActivity.pageState.pageUrl) == true
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { handleIntentStep(popupBlocked) }
    }
}

internal fun initGlide(webViewActivity: WebViewActivity) {
    if (webViewActivity.miscState.glide == null) {
        webViewActivity.miscState.glide = GlideApp.with(webViewActivity)
    }
}

internal fun invalidateActionMode(webViewActivity: WebViewActivity) {
    val actionMode = webViewActivity.dialogsState.actionMode ?: return
    try {
        actionMode.invalidateContentRect()
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityLifecycleHandlers.invalidateActionMode", e)
    }
}

internal fun configThemeChanged(webViewActivity: WebViewActivity) {
    webViewActivity.onThemeChanged(true)
    if (!PdfSettings.topToBottom.value) return
    val webCoord = webViewActivity.webCoord ?: return
    webCoord.post { onConfigurationChanged(webViewActivity) }
}

internal fun onConfigurationChanged(webViewActivity: WebViewActivity) {
    webViewActivity.updateSplitLand(webViewActivity.isLandscapeScreen())
    webViewActivity.pageBars.refreshBarFrames()
}

internal fun setWindowBackgroundTask(webViewActivity: WebViewActivity): Runnable {
    fun setWindowBackground() {
        val windowBgLandscape = webViewActivity.barsState.windowBgLandscape
        val bitmap = webViewActivity.barsState.windowBgBitmap
        webViewActivity.barsState.windowBgBitmap = null
        webViewActivity.setWindowBackground(bitmap, windowBgLandscape)
    }
    return Runnable {
        val landscape = webViewActivity.isLandscapeScreen()
        webViewActivity.barsState.windowBgLandscape = landscape
        webViewActivity.barsState.windowBgBitmap = backupBitmapCopy(webViewActivity.appContext, landscape)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { setWindowBackground() }
    }
}

internal fun windowBackgroundCheck(webViewActivity: WebViewActivity) {
    webViewActivity.checkWindowBackground()
}

internal fun createSetup(webViewActivity: WebViewActivity): Runnable {
    fun createSetupStep(): Runnable {
        fun lockedSetup() {
            val setupLock = webViewActivity.setupLock ?: return
            synchronized(setupLock) {
                webViewActivity.dialogsState.setupDone = true
                if (webViewActivity.dialogsState.viewsCreated) {
                    webViewActivity.startPageSetup()
                }
            }
        }
        return Runnable {
            webViewActivity.pageBars.updateTabCountIcons()
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { lockedSetup() }
        }
    }
    return Runnable {
        var onStartPage: Boolean = false
        val uid: Long
        val pageUrl: String?
        MainApp.loadSettingsOnce(webViewActivity.appContext, webViewActivity.resources)
        initUserAgent(webViewActivity.appContext)
        initMaxTextureSize(webViewActivity.appContext)
        MainApp.applyCookieSetting(webViewActivity.appContext)
        if (SecretSettings.initQuick.value) {
            SecretSettings.editLocal { set(SecretSettings.initQuick, false) }
            putBoolNow(9, webViewActivity.appContext, "mInitQuick", false)
            val context = webViewActivity.appContext
            val dbBookQuick = DbBookQuick.cached
            if (context != null) {
                val siteUrls = arrayOf<String?>(
                    "https://www.google.com/",
                    "https://m.youtube.com/",
                    "https://m.facebook.com/",
                    "https://www.instagram.com/",
                    "https://x.com/"
                )
                val args =
                    arrayOf<String?>("Google", "YouTube", "Facebook", "Instagram", "X")
                val siteIcons = intArrayOf(
                    AppR.drawable.baseline_search_google,
                    AppR.drawable.baseline_search_youtube,
                    AppR.drawable.ic_facebook,
                    AppR.drawable.ic_instagram,
                    AppR.drawable.ic_twitter
                )
                for (index in 0..4) {
                    val uriString = siteUrls[index]
                    if (!DbBookQuick.hasPath(context, uriString)) {
                        val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", uriString) }
                        contentValues.put("_title", args[index])
                        contentValues.put("_order", index)
                        contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
                        val bitmap = decodeResource(context.resources, siteIcons[index])
                        if (isBitmapOk(bitmap)) {
                            try {
                                val byteArrayOutputStream = ByteArrayOutputStream()
                                bitmap.compress(
                                    Bitmap.CompressFormat.PNG,
                                    100,
                                    byteArrayOutputStream
                                )
                                contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                                byteArrayOutputStream.close()
                            } catch (e: Exception) {
                                AppLog.skipped("WebViewActivityLifecycleHandlers.lockedSetup", e)
                            }
                        } else {
                            contentValues.put("_rsv4", nextColor())
                        }
                        insert(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", contentValues)
                    }
                }
            }
        }
        if (ZtwoSettings.newsTopic.value == 9) {
            ZtwoSettings.editLocal { set(ZtwoSettings.newsTopic, 0) }
            ZtwoSettings.editLocal { set(ZtwoSettings.newsSearch, "") }
            PrefZtwo.saveNews(webViewActivity.appContext)
        }
        val createBusy = webViewActivity.dialogsState.setupAfterCreate
        val addTabPending = webViewActivity.tabsState.addTabPending
        val createFlag = webViewActivity.dialogsState.extraStart
        webViewActivity.dialogsState.setupAfterCreate = false
        webViewActivity.tabsState.addTabPending = false
        webViewActivity.dialogsState.extraStart = false
        try {
            val exitDelete = BrowserSettings.exitDelete.value
            if (exitDelete != 126) {
                val secret = SyncSettings.secretMode.value
                if (secret) {
                    if ((exitDelete and 64) != 64) {
                        webViewActivity.tabsState.replaceTabs(loadTabs(webViewActivity.appContext, secret))
                    }
                } else if ((exitDelete and 32) != 32) {
                    webViewActivity.tabsState.replaceTabs(loadTabs(webViewActivity.appContext, secret))
                }
            }
            val items = webViewActivity.tabsState.tabItems
            if (items.isNullOrEmpty()) {
                webViewActivity.currentTabIndex = webViewActivity.insertTabItem(0, WebViewActivity.newTabUrl(), null, false, false)
            }
            if (webViewActivity.dialogsState.useCurrentTab) {
                val tab = webViewActivity.tabItemAt(webViewActivity.currentTabIndex)
                if (tab != null) {
                    uid = tab.uid
                    pageUrl = tab.tabUrl
                    webViewActivity.pageState.deskModeStart = tab.deskMode
                } else {
                    uid = 0
                    pageUrl = null
                }
                if (createBusy || BrowserSettings.startPage.value.isNullOrEmpty()) {
                    if (pageUrl.isNullOrEmpty()) {
                        webViewActivity.pageState.pageUrl = "file:///android_asset/shortcut.html"
                        webViewActivity.onStartPage = true
                        if (tab != null) {
                            tab.tabUrl = "file:///android_asset/shortcut.html"
                        }
                    } else {
                        webViewActivity.pageState.pageUrl = pageUrl
                        webViewActivity.onStartPage = "file:///android_asset/shortcut.html" == pageUrl
                        webViewActivity.pageState.stateItem = DbTabState.stateById(webViewActivity.appContext, uid)
                    }
                    if (webViewActivity.pageState.startupPending) {
                        webViewActivity.onStartPage = false
                    }
                }
            } else if (!addTabPending) {
                if (!createFlag) {
                    val tabItems = webViewActivity.tabsState.tabItems.orEmpty()
                    val size = tabItems.size
                    var index = 0
                    while (true) {
                        if (index >= size) {
                            webViewActivity.currentTabIndex = webViewActivity.insertTabItem(
                                webViewActivity.nextTabInsertIndex(false),
                                webViewActivity.pageState.pageUrl,
                                null,
                                false,
                                false
                            )
                            break
                        }
                        val tab = tabItems[index]
                        index++
                        if (tab != null && sameObject(webViewActivity.pageState.pageUrl, tab.tabUrl)) {
                            webViewActivity.currentTabIndex = tab.position
                            webViewActivity.pageState.deskModeStart = tab.deskMode
                            webViewActivity.pageState.stateItem = DbTabState.stateById(webViewActivity.appContext, tab.uid)
                            break
                        }
                    }
                }
            } else if (!webViewActivity.pageState.pageUrl.isNullOrEmpty()) {
                val insertedIndex = webViewActivity.insertTabItem(
                    webViewActivity.nextTabInsertIndex(false),
                    webViewActivity.pageState.pageUrl,
                    null,
                    false,
                    false
                )
                webViewActivity.currentTabIndex = insertedIndex
                val tab = webViewActivity.tabItemAt(insertedIndex)
                tab?.reloadPending = true
            }
            webViewActivity.pageTabs.clampTabIndex()
            if (BrowserSettings.deskLock.value) {
                webViewActivity.pageState.deskModeStart = true
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycleHandlers.lockedSetup", e)
        }
        if (!webViewActivity.pageState.startupPending && webViewActivity.onStartPage != (("file:///android_asset/shortcut.html" == webViewActivity.pageState.pageUrl).also {
                onStartPage = it
            })) {
            webViewActivity.onStartPage = onStartPage
            webViewActivity.dialogsState.setupStarted = true
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(createSetupStep())
    }
}

internal fun onResumeTask(webViewActivity: WebViewActivity) {
    if (webViewActivity.mainHandler != null) {
        applyWindowBrightness(webViewActivity.window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
        if (PdfSettings.userScript.value) {
            webViewActivity.runInBackground { resumeScriptCacheTask(webViewActivity) }
        } else {
            val cacheExpired = webViewActivity.miscState.scriptCacheTime != 0L
            webViewActivity.miscState.scriptCacheTime = 0L
            webViewActivity.miscState.scriptCache?.let { scriptCache ->
                val criteriaList = scriptCache.criteriaList
                scriptCache.criteriaList = null
                if (criteriaList != null) {
                    try {
                        scriptCache.scriptsByUrl.clear()
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityLifecycleHandlers.onResumeTask", e)
                    }
                }
                webViewActivity.miscState.scriptCache = null
            }
            webViewActivity.miscState.scriptCacheUrl = null
            if (cacheExpired) {
                webViewActivity.reloadPage()
            }
        }
    }
}

internal fun pauseSave(webViewActivity: WebViewActivity) {
    val settingsLoaded = AppState.settingsLoaded
    if (!settingsLoaded && !webViewActivity.isClosing) {
        MainApp.loadSettingsOnce(webViewActivity.appContext, webViewActivity.resources)
        webViewActivity.snapshotPrefs()
    }
    PrefSync.saveIndexes(webViewActivity.appContext)
    flushCookies(webViewActivity.appContext, false)
    if (webViewActivity.isClosing) {
        return
    }
    TextFormat.trimMemoryCaches()
}
