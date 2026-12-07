package ch.opumlabs.opumbrowser.web

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.launchWork
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.Cursor
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ActionMode
import android.view.ContextMenu
import android.view.ContextMenu.ContextMenuInfo
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.behavior.MyBehaviorBot
import ch.opumlabs.opumbrowser.behavior.MyBehaviorTop
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogSetTts
import ch.opumlabs.opumbrowser.dialog.DialogWebView
import ch.opumlabs.opumbrowser.dialog.applyColors
import ch.opumlabs.opumbrowser.dialog.applyTextStyle
import ch.opumlabs.opumbrowser.main.AppActions
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.AppIntents.lockIntent
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkTheme
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUri.isContentUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.isChinaLocale
import ch.opumlabs.opumbrowser.main.MainUtil.isLockEnabled
import ch.opumlabs.opumbrowser.main.MainUtil.notifyBookUpdate
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainWebDestroy
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyDisplayCutout
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyScreenOrientation
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomInsetTotal
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.ScreenUtil.screenSize
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.WebData.initUserAgent
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.resetTextSizePref
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putInt
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.browser.BarScroll
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyBarFrame
import ch.opumlabs.opumbrowser.view.MyEditAuto
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.web.WebNestLayout
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.AnchorHandler
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.Zn
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.homePageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import java.lang.Exception
import java.util.ArrayList
import kotlin.math.max

/*
 * The bodies of the browser activity's lifecycle callbacks (onCreate with the start-up load, onResume, onPause,
 * onConfigurationChanged, onNewIntent, onKeyDown, …). The activity keeps each member with its signature as a one-line
 * call; `super` calls come in as lambdas (`superOnCreate`, …), so they run at the same point as before. Finish, exit and
 * onDestroy are in WebViewActivityExit.kt, activity and permission results in WebViewActivityResults.kt.
 */

fun WebViewActivity.lifecycleOnActionModeStarted(actionMode: ActionMode?, superOnActionModeStarted: (ActionMode?) -> Unit) {
    if (isReaderOpen()) {
        dialogsState.viewReadDialog?.setActionMode(actionMode)
        superOnActionModeStarted(actionMode)
        return
    }
    dialogsState.actionMode = null
    if (!quickState.editingAddress && actionMode != null) {
        try {
            val menu = actionMode.menu
            if (menu != null) {
                val size = menu.size()
                var maxId = -1
                var maxOrder = -1
                for (index in 0..<size) {
                    val item = menu.getItem(index) ?: continue
                    maxId = max(maxId, item.itemId)
                    maxOrder = max(maxOrder, item.order)
                }
                menu.add(0, maxId + 1, maxOrder + 1, AppR.string.google_trans)
                    .setOnMenuItemClickListener(actionModeMenuClick(this))
                addHighlightItem(actionMode, menu, maxId + 2, maxOrder + 2)
                dialogsState.actionMode = actionMode
                val webBody: MyWebBody? = if (currentPage != null) pageState.webBody else null
                if (currentPage != null && webBody != null) {
                    webBody.post { invalidateActionMode(this) }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycle.lifecycleOnActionModeStarted", e)
        }
    }
    superOnActionModeStarted(actionMode)
}

fun WebViewActivity.lifecycleOnConfigurationChanged(configuration: Configuration, superOnConfigurationChanged: (Configuration) -> Unit) {
    superOnConfigurationChanged(configuration)
    closeVideoMenuDialog()
    closeTabMenuDialog()
    pageQuick.closeNewsMenuDialog()
    closeUrlLinkDialog()
    closeSetUrlDialog()
    dialogsState.openTypeDialog?.let { dialogOpenType ->
        dialogOpenType.dismiss()
        dialogsState.openTypeDialog = null
    }
    closePopupMenuDialog()
    dialogsState.webSelectDialog?.let { dialogWebSelect ->
        dialogWebSelect.dismiss()
        dialogsState.webSelectDialog = null
    }
    closeMenuDialogs()
    pageTabs.removeTabBarSubView()
    translateBar.close()
    hidePageOverlays(true)
    var landscape = false
    if (isPaused) {
        AppState.setThemeDark(isDarkTheme(true, configuration))
        AppState.darkWeb = isDarkTheme(false, configuration)
    } else {
        val darkPage = ColorUtil.isDarkPage(onStartPage)
        val darkWeb = AppState.darkWeb
        val navBarColor = navBarColorNow()
        AppState.setThemeDark(isDarkTheme(true, configuration))
        AppState.darkWeb = isDarkTheme(false, configuration)
        applyDarkMode(navBarColor, darkPage, darkWeb)
    }
    if (videoFrame == null) {
        updateSystemBarPadding(BrowserSettings.showStatus.value, BrowserSettings.showNavi.value)
        this.webCoord?.post(configChangeRelayout(this))
    }
    val isLandscape = isLandscapeScreen()
    val orientationChanged = miscState.lastLandscape != isLandscape
    miscState.lastLandscape = isLandscape
    applySideMargins(isLandscape)
    val webVideoFrame = videoFrame
    if (webVideoFrame != null && !isPaused) {
        webVideoFrame.hideMenus()
    }
    // the first open dialog (in this order) adapts to the new size and colours; an open dialog that needs nothing still
    // keeps the ones after it from being touched
    val dialogViewRead = dialogsState.viewReadDialog
    val dialogViewSrc = dialogsState.viewSrcDialog
    val dialogSeekWebText = dialogsState.seekWebTextDialog
    when {
        quickState.favourites?.isFolder == true -> {
            closeQuickDeleteDialog()
            closeQuickEditDialog()
            closeFavourites()
        }
        dialogsState.captureDialog != null -> dialogsState.captureDialog?.applyEditSize(isLandscape)
        dialogsState.setTransDialog != null -> {}
        dialogsState.downUrlDialog != null -> dialogsState.downUrlDialog?.updateLayout(isLandscape)
        dialogsState.allowPopupDialog != null || dialogsState.blockLinkDialog != null || dialogsState.blockImageDialog != null ||
            dialogsState.videoListDialog != null || dialogsState.downFontDialog != null -> {}
        dialogSeekWebText != null ->
            dialogSeekWebText.sampleFrame?.setVisibility(if (isLandscape && dialogSeekWebText.isSmallScreen()) View.GONE else View.VISIBLE)
        dialogsState.setFullDialog != null || dialogsState.setAdblockDialog != null || dialogsState.setJavaDialog != null || dialogsState.setTmemDialog != null -> {}
        dialogViewRead != null -> {
            dialogViewRead.ttsDialog?.let { ttsDialog ->
                if (isLandscape) {
                    val mainActivity = dialogViewRead.activity
                    if (mainActivity != null) {
                        landscape = mainActivity.smallScreen
                    }
                } else {
                    landscape = isLandscape
                }
                ttsDialog.applyLandscape(landscape)
            }
            val darkUi = AppState.darkUi
            if (dialogViewRead.configChanged != darkUi) {
                dialogViewRead.configChanged = darkUi
                dialogViewRead.applyColors()
                if (dialogViewRead.page != null) {
                    val color = if (darkUi) "'white'" else "'black'"
                    evalJs(
                        dialogViewRead.page,
                        "(function(){var els=document.querySelectorAll('p');if(els&&(els.length>0)){for(var i=0;i<els.length;i++){els[i].style.color=$color;}}})();",
                        true
                    )
                }
            }
        }
        dialogViewSrc != null -> {
            val darkUi = AppState.darkUi
            if (dialogViewSrc.darkShown != darkUi) {
                dialogViewSrc.darkShown = darkUi
                dialogViewSrc.applyTheme()
                if (WebData.lacksAlgorithmicDark()) {
                    dialogViewSrc.applyDarkCss(darkUi)
                } else {
                    setAlgorithmicDark(dialogViewSrc.srcView?.settings, darkUi)
                }
            }
        }
        dialogsState.bookmarksDialog != null || dialogsState.historyDialog != null -> {}
        dialogsState.gridDialog != null -> dialogsState.gridDialog?.refresh()
        else -> {
            dialogsState.siteDialog?.refresh()
            dialogsState.setUseTtsDialog?.ttsDialog?.applyLandscape(isLandscape)
        }
    }
    val dialogPreview = dialogsState.previewDialog
    if (dialogPreview != null) {
        dialogPreview.updateLayout(isLandscape)
    } else {
        dialogsState.preImageDialog?.applyLandscape(isLandscape)
    }
    quickState.searchPanel?.model?.columns = searchColumns(isLandscape)
    pageVideo.applyVideoOrientation(true)
    if (orientationChanged == isDarkBars(onStartPage)) {
        this.webCoord?.let { webCoord ->
            webCoord.post { configThemeChanged(this) }
            return
        }
        return
    }
    if (!PdfSettings.topToBottom.value) {
        return
    }
    this.webCoord?.post { onConfigurationChanged(this) }
}

fun WebViewActivity.lifecycleOnCreate(bundle: Bundle?, superOnCreate: (Bundle?) -> Unit) {
    var debugEnabled = false
    var pageUrl: String? = null
    var createFlag = false
    var created = false
    var useAppKeypad = false
    var startUrl: String? = null
    var myWebBody: MyWebBody? = null
    var webViewActivity: WebViewActivity? = null
    var handler: Handler? = null
    var webNestLayout: WebNestLayout? = null
    var appBarLayout: BarScroll? = null
    var wvaBarOffsetListener: BarScroll.OffsetListener? = null
    var layoutParams: RelativeLayout.LayoutParams? = null
    var body: MyWebBody? = null
    var handTop = 0
    var themeColor = 0
    var themeLight = 0
    var mainAppO: MainApp? = null
    var sugEngine = 0
    val activity = this
    activity.ownBackHandling = true
    activity.isBrowserScreen = true
    // start the page renderer right after the first frame (first start of the process only; it waits for the
    // launch to finish, so the window is not touched here)
    WebStartUp.begin(activity)
    RendererRecovery.attach(activity)
    // rebuilt for another space: starts like after a restart (its open tab, nothing of the screen it replaces)
    val spaceSwitch = WorkspaceSwitch.takeRelaunch()
    if (spaceSwitch) {
        // a watched page's notification for that space: its page opens in a new tab there
        val pending = WorkspaceSwitch.takePendingUrl()
        activity.intent = AppIntents.browserIntent(activity).putExtra("EXTRA_PATH", pending ?: "web_restart_url")
        if (pending != null) activity.intent.putExtra("EXTRA_EXT", true)
    }
    superOnCreate(if (spaceSwitch) null else bundle)
    activity.installSplashScreen()
    activity.registerBackCallback(activity.keyBackListener)
    val isApi = MainConst.isApi30
    if (isApi) {
        activity.installInsetsListener()
        applyDisplayCutout(activity.window, false, true)
    }
    val applicationContext = activity.applicationContext
    activity.appContext = applicationContext
    activity.barsState.topBarColor = 1234
    activity.barsState.bottomBarColor = 1234
    MainApp.from(applicationContext)?.let { mainApp ->
        mainApp.payState = 0
        mainApp.pendingVideoUrl = null
        mainApp.instaAppId = null
        mainApp.notificationCache = null
        mainApp.clipboardCache = null
        mainApp.inputMethodCache = null
        mainApp.cookieCache = null
        mainApp.mainHandler = null
        AppState.appLocale = null
        AppState.localeCache = null
    }
    activity.tabsState.layoutRtl = isRtl(activity.appContext)
    activity.miscState.resumeAfterCreate = true
    if (BrowserSettings.sugEngine.value < 0) {
        if (MainUtil.isChinaLocale()) {
            BrowserSettings.editLocal { set(BrowserSettings.sugEngine, 1) }
            sugEngine = 1
        } else {
            BrowserSettings.editLocal { set(BrowserSettings.sugEngine, 2) }
            sugEngine = 2
        }
        putInt(activity.appContext, 14, sugEngine, "mSugEng")
    }
    activity.launchForResult(null, RequestCode.QUICK_SETTINGS)
    activity.launchForResult(null, RequestCode.QUICK_ADD)
    activity.launchForResult(null, RequestCode.MAIN_SETTINGS)
    activity.launchForResult(null, RequestCode.UNLOCK_SECRET)
    activity.launchForResult(null, RequestCode.DOWNLOAD_LIST)
    activity.launchForResult(null, RequestCode.CAMERA_OR_FILE)
    activity.launchForResult(null, RequestCode.PICK_IMAGES)
    activity.launchForResult(null, RequestCode.PICK_FILES)
    activity.launchForResult(null, RequestCode.IMAGE_FILE)
    activity.launchForResult(null, RequestCode.EDIT_IMAGE)
    activity.launchForResult(null, RequestCode.VOICE_SEARCH)
    activity.launchForResult(null, RequestCode.CLEAN_SETTINGS)
    activity.launchForResult(null, RequestCode.SAVE_LOCATION)
    activity.launchForResult(null, RequestCode.UNLOCK)
    activity.launchForResult(null, RequestCode.DIALOG_SETTINGS)
    activity.launchForResult(null, RequestCode.UNLOCK_SITE)
    activity.launchForResult(null, RequestCode.UNLOCK_LAUNCH)
    activity.launchForResult(null, RequestCode.UNLOCK_SPACE)
    val webTopView = AppR.id.web_top_view
    val webBotView = AppR.id.web_bot_view
    val webCastCtrl = AppR.id.web_cast_ctrl
    val barTop = MyBehaviorTop(activity, null)
    val barBot = MyBehaviorBot(activity, null)
    activity.dialogsState.topBehavior = barTop
    activity.barsState.behaviorBot = barBot
    val webBody = MyWebBody(activity)
    webBody.flipSides = isRtl(activity)
    if (isApi) {
        val topBarColor = if (AppState.darkUi) 0xFF000000.toInt() else -1
        webBody.topBarColor = topBarColor
        webBody.bottomColor = topBarColor
        webBody.topPaint = MyWebBody.fillPaint(topBarColor)
        webBody.bottomPaint = MyWebBody.fillPaint(webBody.bottomColor)
        val topHeight = MainApp.dp48
        webBody.topHeight = topHeight
        webBody.bottomHeight = topHeight
        webBody.topRect = Rect()
        webBody.bottomRect = Rect()
        webBody.editTint = 0
        webBody.editPaint = MyWebBody.fillPaint(0)
        webBody.editLeftRect = Rect()
        webBody.editTopRect = Rect()
        webBody.editRightRect = Rect()
        webBody.editBottomRect = Rect()
    }
    webBody.layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
    val webCoord = MyWebCoord(activity)
    webBody.addView(webCoord, ch.opumlabs.opumbrowser.outline.LegacyViews.relativeParams(MATCH_PARENT, MATCH_PARENT, RelativeLayout.ABOVE, webCastCtrl))
    var barReserve = max(ScreenUtil.topBarHeight(), ScreenUtil.bottomInsetTotal())
    if (barReserve == 0) {
        barReserve = MainApp.dp48
    } else if (BrowserSettings.fixTop.value) {
        barReserve += MainApp.dp48
    }
    // The bars' scroll-hide is a Compose / Material 3 state (BarScroll) instead of an AppBarLayout in
    // the coordinator; the bars follow its offset through the listener below (formulas of MyBehaviorTop / Bot).
    val barScroll = BarScroll()
    barScroll.setRange(barReserve)
    val pageLayout = WebNestLayout(activity)
    webCoord.addView(pageLayout, -1, -1)
    // just switched to this space: the picture of its open tab shows from the first frame on
    if (!SyncSettings.secretMode.value) {
        SpaceCover.showEarly(activity, pageLayout, ch.opumlabs.opumbrowser.pref.store.Workspaces.currentNumber(), ch.opumlabs.opumbrowser.pref.PrefSync.normalIndex)
    }
    // The overlay stack (Compose layers above the legacy tree) exists before the bars, which are its
    // lowest coordinator-band slots: top bar at the top, bottom bar at the bottom of the coordinator's area.
    val overlayStack = ch.opumlabs.opumbrowser.ui.browser.OverlayStack(webBody)
    webBody.overlays = overlayStack
    overlayStack.setPadding(webBody.paddingLeft, webBody.paddingTop, webBody.paddingRight, webBody.paddingBottom)
    activity.floatingState.overlays = overlayStack
    val barFrame = MyBarFrame(activity)
    barFrame.setIsTop(true)
    barFrame.id = webTopView
    val topParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, WRAP_CONTENT)
    topParams.gravity = Gravity.TOP
    overlayStack.addCoordView(barFrame, topParams, 0)
    val bottomBarFrame = MyBarFrame(activity)
    bottomBarFrame.id = webBotView
    bottomBarFrame.setNavPad(ScreenUtil.navUnderBar)
    val bottomParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, WRAP_CONTENT)
    bottomParams.gravity = Gravity.BOTTOM
    overlayStack.addCoordView(bottomBarFrame, bottomParams, 1)
    // The bars slide by moving their slots (shiftY). The overlays anchored to a bar follow its edges (coordinator
    // coordinates), and in bar layouts 1 / 2 the page follows the top bar's bottom edge (was MyBehaviorWebTop).
    val pushBars = Runnable {
        val coordH = webCoord.height
        val topTop = topParams.shiftY.toInt()
        val topBottom = topTop + (if (barFrame.visibility == View.GONE) 0 else barFrame.height)
        val botH = if (bottomBarFrame.visibility == View.GONE) 0 else bottomBarFrame.height
        val botTop = coordH - botH + bottomParams.shiftY.toInt()
        overlayStack.setBars(topTop, topBottom, botTop, coordH + bottomParams.shiftY.toInt())
        if (activity.barsState.pageFollowsTopBar) {
            activity.pageLayout?.translationY = topBottom.toFloat()
        }
    }
    activity.pageState.pushBars = pushBars
    barScroll.offsetListeners.add(BarScroll.OffsetListener { top ->
        topParams.shiftY = barTop.shift(barFrame, top, barScroll.getHeight())
        bottomParams.shiftY = barBot.shift(bottomBarFrame, top, barScroll.getHeight())
        overlayStack.relayout(barFrame)
        overlayStack.relayout(bottomBarFrame)
        pushBars.run()
    })
    // A bar's height or visibility change re-places it (the behaviours did this on every coordinator layout).
    val replace = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
        if (bottom - top != oldBottom - oldTop) barScroll.publish(true)
        pushBars.run()
    }
    webCoord.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
        activity.floatingState.overlays?.setCoordRect(left, top, right - left, bottom - top)
        pushBars.run()
    }
    barFrame.addOnLayoutChangeListener(replace)
    bottomBarFrame.addOnLayoutChangeListener(replace)
    val frameLayout = FrameLayout(activity)
    frameLayout.id = webCastCtrl
    frameLayout.setVisibility(View.GONE)
    val bottomViewParams = RelativeLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    bottomViewParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
    webBody.addView(frameLayout, bottomViewParams)
    activity.pageState.webBody = webBody
    activity.webCoord = webCoord
    activity.barsState.barScroll = barScroll
    activity.pageLayout = pageLayout
    activity.barsState.topBarFrame = barFrame
    activity.barsState.bottomBarFrame = bottomBarFrame
    // The content view is a Compose root that hosts the hand-built layout (BrowserScreen).
    ch.opumlabs.opumbrowser.ui.browser.BrowserScreen.setContent(activity, webBody, barScroll, overlayStack)
    MainApp.updateDarkMode(activity.resources)
    if (SyncSettings.splash.value) {
        // (the browser used to hold back its first draw until the intro overlay was there, WvaFirstDrawListener; the
        // first start now opens the setup wizard, OnboardingActivity, so the browser draws normally behind it)
        initUserAgent(activity.appContext)
        if (SecretSettings.checkTab.value) {
            SecretSettings.edit(activity.appContext) { set(SecretSettings.checkTab, false) }
        }
        debugEnabled = true
    } else {
        debugEnabled = true
        applyScreenOrientation(activity)
    }
    if (PdfSettings.debugMode.value) {
        WebView.setWebContentsDebuggingEnabled(debugEnabled)
    }
    activity.currentTabIndex = if (SyncSettings.secretMode.value) PrefSync.currentSecretIndex else SyncSettings.normalIndex.value
    val data = activity.intent.data
    if (data != null) {
        val newPageUrl = data.toString()
        activity.pageState.pageUrl = newPageUrl
        if (isContentUri(newPageUrl) && "content" == activity.intent
                .getScheme() && ("text/html" != activity.intent.type)
        ) {
            created = true
            activity.pageState.savedPageLoadPending = true
            createFlag = created
            pageUrl = null
        } else {
            pageUrl = null
            createFlag = true
        }
    } else {
        val stringExtra = activity.intent.getStringExtra("EXTRA_PATH")
        activity.pageState.pageUrl = stringExtra
        if ("web_restart_url" == stringExtra) {
            created = true
            activity.dialogsState.setupAfterCreate = true
            createFlag = created
            pageUrl = null
        } else {
            val booleanExtra =
                activity.intent.getBooleanExtra("EXTRA_START", false)
            activity.dialogsState.extraStart = booleanExtra
            if (booleanExtra || "short_new_tab" != activity.pageState.pageUrl) {
                pageUrl = null
                createFlag = true
            } else {
                pageUrl = null
                activity.pageState.pageUrl = null
                createFlag = true
                activity.pageState.startupPending = true
                activity.launchedExternally =
                    activity.intent.getBooleanExtra("EXTRA_LAUNCH_LOCK", false)
            }
        }
    }
    if (!activity.dialogsState.setupAfterCreate) {
        if (activity.pageState.pageUrl.isNullOrEmpty()) {
            activity.dialogsState.useCurrentTab = createFlag
            activity.pageState.useAppKeypad = TtsSettings.appKeypad.value
            if ("..home_link" == BrowserSettings.startPage.value) {
                startUrl = homePageUrl()
            } else {
                startUrl = normalizeUrl(null, BrowserSettings.startPage.value)
                if (startUrl.isNullOrEmpty()) {
                    startUrl = null
                }
            }
            activity.pageState.pageUrl = startUrl
        } else {
            if (TtsSettings.appKeypad.value) {
                useAppKeypad = false
                activity.pageState.useAppKeypad =
                    activity.intent.getBooleanExtra("EXTRA_KEYPAD", false)
            } else {
                useAppKeypad = false
            }
            activity.tabsState.addTabPending = activity.intent.getBooleanExtra("EXTRA_EXT", useAppKeypad)
            activity.launchedExternally =
                activity.intent.getBooleanExtra("EXTRA_LAUNCH_LOCK", useAppKeypad)
        }
        activity.onStartPage = START_URL == activity.pageState.pageUrl
        if (TtsSettings.skipKeypad.value) {
            TtsSettings.edit(activity.appContext) { set(TtsSettings.skipKeypad, useAppKeypad) }
            activity.pageState.useAppKeypad = useAppKeypad
        }
        activity.barsState.showStatusBar = true
        activity.barsState.showNavBar = true
        activity.pageState.textZoomPending = true
        activity.pageState.textZoomNudged = useAppKeypad
        activity.setupLock = Any()
        activity.runInBackground(createSetup(activity))
        if (activity.webDestroy == null) {
            activity.webDestroy = MainWebDestroy(
                activity,
                activity.mainHandler,
                webBusyListener(activity)
            )
            mainAppO = MainApp.from(activity.applicationContext)
            if (mainAppO != null) {
                val mainWebDestroy = activity.webDestroy
                val downBusyListener = downBusyListener(activity)
                mainAppO.webDestroy = mainWebDestroy
                mainAppO.downBusyListener = downBusyListener
            }
        }
        myWebBody = activity.pageState.webBody
        webViewActivity = activity
        if (myWebBody != null) {
            val insetListener = mainInsetListener(activity)
            activity.insetView = myWebBody
            activity.insetListener = insetListener
            activity.initMainScreenOn(activity.webCoord)
            activity.screenOnFresh = true
            activity.updateScreenOn(true)
            activity.pageState.webBody?.setSizeListener(bodySizeListener(activity))
            webNestLayout = activity.pageLayout
            if (webNestLayout != null) {
                if (BrowserSettings.fixTop.value) {
                    webNestLayout.translationY = 0.0f
                } else {
                    webNestLayout.translationY = ScreenUtil.topBarHeight().toFloat()
                }
            }
            if (BrowserSettings.headMode() == 2) {
                themeColor = PrefWeb.headColor
                if (themeColor == 0) {
                    WebData.resetTextSizePref()
                    themeColor = PrefWeb.headColor
                }
                activity.barsState.themeColor = themeColor
                themeLight = PrefWeb.iconColor
                if (themeLight == 0) {
                    WebData.resetTextSizePref()
                    themeLight = PrefWeb.iconColor
                }
                activity.miscState.themeLight = themeLight
            } else {
                activity.barsState.themeColor = 0
                activity.miscState.themeLight = 0
            }
            activity.pageBars.tintBarFrames(activity.barsState.themeColor)
            if (TtsSettings.webLand.value == 0 || TtsSettings.webLand2.value != 0) {
                val landscape = activity.isLandscapeScreen()
                activity.applySideMargins(landscape)
                activity.updateSplitLand(landscape)
                activity.pageBars.refreshBarFrames()
            }
            if (TtsSettings.handMode.value) {
                layoutParams =
                    activity.webCoord?.layoutParams as RelativeLayout.LayoutParams?
                if (layoutParams != null) {
                    body = activity.pageState.webBody
                    if (body == null) {
                        handTop = 0
                    } else {
                        handTop = body.handTopPos(activity)
                    }
                    Zn = handTop
                    if (isApi) {
                        val webBodyNow = activity.pageState.webBody
                        activity.pageThemeColor()
                        if (webBodyNow != null) {
                            webBodyNow.insetTop = handTop
                            webBodyNow.topColor = webBodyNow.topBarColor
                        }
                    }
                    layoutParams.topMargin = handTop
                }
                activity.updateHandListener()
                activity.addHandModeBar()
            }
            activity.pageBars.updateBarBehavior()
            activity.webCoord?.setTouchListener(pageTouchListener(activity))
            activity.pageState.barOffset = 0
            val barScroll = activity.barsState.barScroll
            appBarLayout = barScroll
            wvaBarOffsetListener = activity.pageBars.barOffsetListener()
            if (barScroll != null && !barScroll.offsetListeners.contains(wvaBarOffsetListener)) {
                barScroll.offsetListeners.add(wvaBarOffsetListener)
            }
            val sizeItem = screenSize(activity)
            val screenWidth = if (sizeItem != null) sizeItem.width else 0
            activity.updateSplitLand(activity.isLandscapeScreen())
            activity.pageBars.buildMainBars(null, 0, 0, null, screenWidth)
            val wva = this
            wva.pageBars.buildBottomBar(null, 0, 0, null, screenWidth)
            wva.pageBars.refreshBarFrames()
            webViewActivity = wva
        }
        if (webViewActivity.miscState.eventReceiver == null) {
            webViewActivity.miscState.eventReceiver = BrowserEventReceiver(webViewActivity)
            val intentFilter = IntentFilter()
            intentFilter.addAction(AppActions.DOWN_COMPLETE)
            intentFilter.addAction(AppActions.DOWN_DELETE)
            intentFilter.addAction(AppActions.PIP_FRWD)
            intentFilter.addAction(AppActions.PIP_PLAY)
            intentFilter.addAction(AppActions.PIP_FFWD)
            intentFilter.addAction(AppActions.BACK_STOP)
            intentFilter.addAction(AppActions.SECRET_EXIT)
            ContextCompat.registerReceiver(webViewActivity, webViewActivity.miscState.eventReceiver, intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        handler = webViewActivity.mainHandler
        if (handler != null) {
            handler.post(createViews(webViewActivity))
            ch.opumlabs.opumbrowser.ui.tips.TipManager.sessionStarted(webViewActivity)
            if (!SyncSettings.splash.value || webViewActivity.pageState.webBody == null) {
                return
            }
            val activity = webViewActivity
            activity.runInBackground { initGlide(activity) }
            webViewActivity.mainHandler?.let { mainHandler ->
                val introActivity = webViewActivity
                mainHandler.post { createIntro(introActivity) }
                return
            }
            return
        }
    }
    activity.dialogsState.useCurrentTab = createFlag
    activity.pageState.pageUrl = pageUrl
    useAppKeypad = false
    activity.onStartPage = START_URL == activity.pageState.pageUrl
    if (TtsSettings.skipKeypad.value) {
        TtsSettings.edit(activity.appContext) { set(TtsSettings.skipKeypad, useAppKeypad) }
        activity.pageState.useAppKeypad = useAppKeypad
    }
    activity.barsState.showStatusBar = true
    activity.barsState.showNavBar = true
    activity.pageState.textZoomPending = true
    activity.pageState.textZoomNudged = useAppKeypad
    activity.setupLock = Any()
    activity.runInBackground(createSetup(activity))
    if (activity.webDestroy == null) {
        activity.webDestroy = MainWebDestroy(
            activity,
            activity.mainHandler,
            webBusyListener(activity)
        )
        mainAppO = MainApp.from(activity.applicationContext)
        if (mainAppO != null) {
            val mainWebDestroy = activity.webDestroy
            val wvaDownBusyListener = downBusyListener(activity)
            mainAppO.webDestroy = mainWebDestroy
            mainAppO.downBusyListener = wvaDownBusyListener
        }
    }
    myWebBody = activity.pageState.webBody
    webViewActivity = activity
    if (myWebBody != null) {
        val wvaMainInsetListener = mainInsetListener(activity)
        activity.insetView = myWebBody
        activity.insetListener = wvaMainInsetListener
        activity.initMainScreenOn(activity.webCoord)
        activity.screenOnFresh = true
        activity.updateScreenOn(true)
        activity.pageState.webBody?.setSizeListener(bodySizeListener(activity))
        webNestLayout = activity.pageLayout
        if (webNestLayout != null) {
            if (BrowserSettings.fixTop.value) {
                webNestLayout.translationY = 0.0f
            } else {
                webNestLayout.translationY = ScreenUtil.topBarHeight().toFloat()
            }
        }
        if (BrowserSettings.headMode() == 2) {
            themeColor = PrefWeb.headColor
            if (themeColor == 0) {
                WebData.resetTextSizePref()
                themeColor = PrefWeb.headColor
            }
            activity.barsState.themeColor = themeColor
            themeLight = PrefWeb.iconColor
            if (themeLight == 0) {
                WebData.resetTextSizePref()
                themeLight = PrefWeb.iconColor
            }
            activity.miscState.themeLight = themeLight
        } else {
            activity.barsState.themeColor = 0
            activity.miscState.themeLight = 0
        }
        activity.pageBars.tintBarFrames(activity.barsState.themeColor)
        if (TtsSettings.webLand.value == 0) {
            val landscape = activity.isLandscapeScreen()
            activity.applySideMargins(landscape)
            activity.updateSplitLand(landscape)
            activity.pageBars.refreshBarFrames()
        } else {
            val landscape = activity.isLandscapeScreen()
            activity.applySideMargins(landscape)
            activity.updateSplitLand(landscape)
            activity.pageBars.refreshBarFrames()
        }
        if (TtsSettings.handMode.value) {
            layoutParams = activity.webCoord?.layoutParams as RelativeLayout.LayoutParams?
            if (layoutParams != null) {
                body = activity.pageState.webBody
                if (body == null) {
                    handTop = 0
                } else {
                    handTop = body.handTopPos(activity)
                }
                Zn = handTop
                if (isApi) {
                    val webBodyNow = activity.pageState.webBody
                    activity.pageThemeColor()
                    if (webBodyNow != null) {
                        webBodyNow.insetTop = handTop
                        webBodyNow.topColor = webBodyNow.topBarColor
                    }
                }
                layoutParams.topMargin = handTop
            }
            activity.updateHandListener()
            activity.addHandModeBar()
        }
        activity.pageBars.updateBarBehavior()
        activity.webCoord?.setTouchListener(pageTouchListener(activity))
        activity.pageState.barOffset = 0
        val barScroll = activity.barsState.barScroll
        appBarLayout = barScroll
        wvaBarOffsetListener = activity.pageBars.barOffsetListener()
        if (barScroll != null && !barScroll.offsetListeners.contains(wvaBarOffsetListener)) {
            barScroll.offsetListeners.add(wvaBarOffsetListener)
        }
        val sizeItem = screenSize(activity)
        val screenWidth = if (sizeItem != null) sizeItem.width else 0
        activity.updateSplitLand(activity.isLandscapeScreen())
        activity.pageBars.buildMainBars(null, 0, 0, null, screenWidth)
        val wva = this
        wva.pageBars.buildBottomBar(null, 0, 0, null, screenWidth)
        wva.pageBars.refreshBarFrames()
        webViewActivity = wva
    }
    if (webViewActivity.miscState.eventReceiver == null) {
        webViewActivity.miscState.eventReceiver = BrowserEventReceiver(webViewActivity)
        val intentFilter = IntentFilter()
        intentFilter.addAction(AppActions.DOWN_COMPLETE)
        intentFilter.addAction(AppActions.DOWN_DELETE)
        intentFilter.addAction(AppActions.PIP_FRWD)
        intentFilter.addAction(AppActions.PIP_PLAY)
        intentFilter.addAction(AppActions.PIP_FFWD)
        intentFilter.addAction(AppActions.BACK_STOP)
        intentFilter.addAction(AppActions.SECRET_EXIT)
        ContextCompat.registerReceiver(webViewActivity, webViewActivity.miscState.eventReceiver, intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    handler = webViewActivity.mainHandler
    handler?.post(createViews(webViewActivity))
}

fun WebViewActivity.lifecycleOnCreateContextMenu(contextMenu: ContextMenu?, view: View?, contextMenuInfo: ContextMenuInfo?) {
    val extra: String?
    val pageHost = pageState.pageHost
    if (!pageHost.isNullOrEmpty() && pageHost.startsWith("www.pinterest.")) {
        val webBody: MyWebBody? = pageState.webBody
        if (currentPage == null || webBody == null) {
            return
        } else {
            webBody.postDelayed(Runnable { pinterestBodyReset(this) }, 400L)
        }
    }
    val page: WebNestView? = if (areaState.areaToolbar == null && videoFrame == null) currentPage else null
    if (areaState.areaToolbar == null && videoFrame == null && page != null) {
        try {
            val hitTestResult = page.hitTestResult
            val type = hitTestResult.type
            var linkUrl: String? = null
            if (type == 5) {
                extra = hitTestResult.extra
            } else if (type == 7) {
                linkUrl = hitTestResult.extra
                extra = null
            } else {
                extra = if (type == 8) hitTestResult.extra else null
            }
            currentPage?.requestFocusNodeHref(AnchorHandler(this, linkUrl, extra).obtainMessage())
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycle.lifecycleOnCreateContextMenu", e)
        }
    }
}

fun WebViewActivity.lifecycleOnKeyDown(keyCode: Int, keyEvent: KeyEvent?, superOnKeyDown: (Int, KeyEvent?) -> kotlin.Boolean): kotlin.Boolean {
    when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {
            val up = keyCode == KeyEvent.KEYCODE_VOLUME_UP
            if (ZoneSettings.volScroll.value && !gestureState.touchInProgress && pageScroll(up, false)) {
                return true
            }
        }
        KeyEvent.KEYCODE_ALT_LEFT -> runMenuItem(null, 26)
        KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_FORWARD -> runMenuItem(null, 27)
        KeyEvent.KEYCODE_F5 -> runMenuItem(null, 35)
        // media keys go to the video player first
        KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP,
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
            val videoFrame = this.videoFrame
            if (videoFrame != null && videoFrame.onMediaKey(keyCode)) {
                return true
            }
        }
    }
    return superOnKeyDown(keyCode, keyEvent)
}

fun WebViewActivity.lifecycleOnNewIntent(intent: Intent, superOnNewIntent: (Intent) -> Unit) {
    val booleanExtra: kotlin.Boolean
    superOnNewIntent(intent)
    if (appContext == null) {
        appContext = getApplicationContext()
    }
    if (mainHandler == null) {
        mainHandler = Handler(Looper.getMainLooper())
    }
    tabsState.layoutRtl = isRtl(appContext)
    // "Download with OPUM Browser": only the download dialog, taken in onResume (takeSharedDownload); the page stays as it is
    if (intent.getBooleanExtra(SharedDownload.EXTRA, false)) {
        pageState.startupPending = false
        pageState.useAppKeypad = false
        return
    }
    // an address of another workspace (a watched page's notification): that space opens with it
    if (WorkspaceSwitch.openFromIntent(this, intent)) {
        pageState.startupPending = false
        pageState.useAppKeypad = false
        return
    }
    val data = intent.data
    val stringExtra = if (data != null) data.toString() else intent.getStringExtra("EXTRA_PATH")
    if (stringExtra.isNullOrEmpty()) {
        val editAuto: MyEditAuto? = if (TtsSettings.appKeypad.value) this.dialogsState.editAuto else null
        if (TtsSettings.appKeypad.value && editAuto != null) {
            editAuto.postDelayed(Runnable { startAddressEdit(this) }, 200L)
        }
        pageState.startupPending = false
        pageState.useAppKeypad = false
        return
    }
    MainApp.resumeWebTimers(appContext, currentPage)
    TabFrameLog.step(this, "newIntent", tabsState.currentFrame, "restored=${dialogsState.hasNewIntent} adding=${tabsState.addTabImplBusy}")
    if (videoFrame != null) {
        pageVideo.exitVideoFrame()
    }
    hidePageOverlays(true)
    closeAllDialogs()
    closePopupMenus()
    MainApp.applyCookieSetting(appContext)
    if (dialogsState.hasNewIntent) {
        startWebClean()
    } else {
        dialogsState.hasNewIntent = true
        setUpPageUi()
    }
    tabsState.addTabPending = false
    val intentHost = UrlUtil.hostOfUrl(stringExtra, true)
    if (intentHost.isNullOrEmpty() || !(intentHost.contains("google") || intentHost.contains("adclick") || intentHost.contains(
            "doubleclick"
        ))
    ) {
        booleanExtra = intent.getBooleanExtra("EXTRA_EXT", false)
        if (newIntentPending && booleanExtra) {
            tabsState.addTabPending = true
        }
    } else {
        booleanExtra = false
    }
    launchedExternally = intent.getBooleanExtra("EXTRA_LAUNCH_LOCK", false)
    launchUrl = stringExtra
    if (!booleanExtra || BrowserSettings.popBlock.value == 0 || DataBookPop.instance(appContext).hasSiteOf(pageState.pageUrl, pageState.pageHost)) {
        tabsState.addTabFromIntent = true
        addTabInGroup(null, stringExtra, false, null)
        tabsState.addTabFromIntent = false
    } else if (!stringExtra.isNullOrEmpty()) {
        runInBackground(onNewIntentTask(this, intentUrl = stringExtra))
    }
    newIntentPending = false
    pageState.startupPending = false
    pageState.useAppKeypad = false
}

fun WebViewActivity.lifecycleOnPause(superOnPause: () -> Unit) {
    // changed bookmarks go to the sync server once the browser is left
    ch.opumlabs.opumbrowser.sync.BookmarkSync.onLeave(applicationContext)
    // leaving the app: the page is fully drawn by now, a good moment for the tab overview snapshot
    // not while switching to another space: the picture would be stored under the new one
    if (!isFinishing() && !(tabsState.restarting || WorkspaceSwitch.isLeaving(this)) && tabsState.composeOverview == null) pageTabs.captureTabPreview(currentTabIndex)
    pageVideo.applyVideoOrientation(false)
    val runnable = newsState.newsRefreshTask
    val webBody: MyWebBody? = if (runnable != null) pageState.webBody else null
    if (runnable != null && webBody != null) {
        webBody.removeCallbacks(runnable)
    }
    this.isClosing = isFinishing()
    MainApp.from(appContext)?.let { mainApp ->
        mainApp.notificationCache = null
        mainApp.clipboardCache = null
        mainApp.inputMethodCache = null
        mainApp.cookieCache = null
        mainApp.mainHandler = null
    }
    superOnPause()
    var isGoogle = true
    isPaused = true
    dialogsState.hasNewIntent = false
    snapshotPrefs()
    this.currentPage?.let { currentPage ->
        val tab: WebTabItem? = if (!(tabsState.restarting || WorkspaceSwitch.isLeaving(this)) && !isExiting && !this.isClosing && !currentPage.blank.blankPending) tabItemAt(currentTabIndex) else null
        if (!(tabsState.restarting || WorkspaceSwitch.isLeaving(this)) && !isExiting && !this.isClosing && !currentPage.blank.blankPending && tab != null) {
            this.currentPage?.save?.saveTabState(tabsState.currentFrame, tab.uid, tab.tabUrl, null)
        }
        val app = MainApp.from(appContext)
        if (app?.pendingVideoUrl.isNullOrEmpty() && videoFrame?.isInPip() != true) {
            if (ZoneSettings.backPlay.value) {
                isGoogle = isGoogleSearch(pageState.pageUrl)
            }
            if (isGoogle) {
                setBackgroundPlay(false)
            } else {
                runInBackground(pauseBackPlay(this))
            }
        }
    }
    if (this.isClosing) {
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
    } else {
        if (pageState.coverView != null) {
            removeCoverView()
        }
        if (pageState.popupPage != null) {
            destroyPopupPage()
        }
        stopTts()
    }
    val isClosing = this.isClosing
    dialogsState.bookmarksDialog?.let { dialogWebBookList ->
        dialogWebBookList.closeSubs(isClosing)
        notifyBookUpdate(appContext, false)
    }
    dialogsState.historyDialog?.onPrefChanged(isClosing)
    val dialogSetTrans = dialogsState.setTransDialog
    dialogsState.webViewDialog?.pausePage()
    val dialogAllowPopup = dialogsState.allowPopupDialog
    val dialogBlockLink = dialogsState.blockLinkDialog
    val dialogBlockImage = dialogsState.blockImageDialog
    val dialogEditArea = dialogsState.editAreaDialog
    val previewDialog: DialogWebView? = if (dialogEditArea != null) dialogEditArea.previewDialog else null
    if (dialogEditArea != null && previewDialog != null) {
        previewDialog.pausePage()
    }
    dialogsState.gridDialog?.closeChildren(isClosing)
    dialogsState.siteDialog?.closeChildren(isClosing)
    this.dialogsState.previewDialog?.pauseMedia()
    val dialogSetUseTts = dialogsState.setUseTtsDialog
    val dialogSetTts: DialogSetTts? = if (dialogSetUseTts != null) dialogSetUseTts.ttsDialog else null
    if (dialogSetUseTts != null && dialogSetTts != null) {
        dialogSetTts.stopSpeaking()
    }
    val dialogSetAdblock = dialogsState.setAdblockDialog
    val dialogSetJava = dialogsState.setJavaDialog
    val dialogSetTmem = dialogsState.setTmemDialog
    dialogsState.viewReadDialog?.let { dialogViewRead ->
        dialogViewRead.ttsDialog?.stopSpeaking()
        dialogViewRead.finishActionMode()
    }
    val webCoord = this.webCoord ?: return
    webCoord.post { pauseSecureFlag(this) }
    if ((tabsState.restarting || WorkspaceSwitch.isLeaving(this))) {
        return
    }
    runInBackground(Runnable { pauseSave(this) })
}

fun WebViewActivity.lifecycleOnResume(superOnResume: () -> Unit) {
    val payState: Int
    newIntentPending = false
    RendererRecovery.onResume(this)
    ch.opumlabs.opumbrowser.sync.BookmarkSync.onReturn(applicationContext)
    val launchedExternally = this.launchedExternally
    this.launchedExternally = false
    val appContext = appContext ?: getApplicationContext().also { appContext = it }
    ch.opumlabs.opumbrowser.glide.ImageCache.init(appContext)
    if (mainHandler == null) {
        mainHandler = Handler(Looper.getMainLooper())
    }
    tabsState.layoutRtl = isRtl(appContext)
    superOnResume()
    // an action the SSH screen left for the browser (Workspaces from SSH mode, 2026-12-06)
    ch.opumlabs.opumbrowser.ssh.SshSessions.takeWebAction().takeIf { it > 0 }?.let { action ->
        webCoord?.post { if (!isClosing) runMenuItem(webCoord, action) }
    }
    // inactive tabs to the archive (Settings > Tabs), a moment after the screen is back
    TabArchive.schedule(this)
    refreshDailyPicture()
    // a link shared with "Download with OPUM Browser" (WebDownloadShare)
    takeSharedDownload()
    takeReadLaterOpen()
    takeHighlightOpen()
    val createBusy = miscState.resumeAfterCreate
    miscState.resumeAfterCreate = false
    isPaused = false
    isClosing = false
    tabsState.restarting = false
    pageState.finishRequested = false
    pageState.adsDialogUrl = null
    this.videoFrame?.onPipEnded()
    videoState.videoPip?.let { webVideoPip ->
        val eventReceiver = webVideoPip.eventReceiver
        if (eventReceiver != null) {
            webVideoPip.hostActivity?.unregisterReceiver(eventReceiver)
            webVideoPip.eventReceiver = null
        }
        val viewGroup = webVideoPip.parentBody
        if (viewGroup != null) {
            viewGroup.removeView(webVideoPip)
            webVideoPip.parentBody = null
        }
        val loadCover = webVideoPip.loadCover
        if (loadCover != null) {
            loadCover.release()
            webVideoPip.loadCover = null
        }
        val webSafe = webVideoPip.webSafe
        if (webSafe != null) {
            if (webVideoPip.pageLoading) {
                webVideoPip.pageLoading = false
                webSafe.stopLoading()
            }
            destroyWebViewNow(webVideoPip.webSafe)
            webVideoPip.webSafe = null
        }
        webVideoPip.hostActivity = null
        webVideoPip.appContext = null
        webVideoPip.pageUrl = null
        webVideoPip.videoId = null
        videoState.videoPip = null
    }
    if (videoState.backPlayOn || TtsSettings.checkBack.value) {
        clearBackPlay(true)
    }
    miscState.leavingByIntent = false
    if (dialogsState.gridDialog == null && dialogsState.siteDialog == null) {
        clearDataCaches()
    }
    if (createBusy) {
        updateWindowBgColor(pageThemeColor(), pageThemeLight())
    } else {
        if (dialogsState.hasNewIntent) {
            startWebClean()
        } else {
            dialogsState.hasNewIntent = true
            setUpPageUi()
        }
        releaseStuckWaits()
        currentPage?.onResume()
        splitSidePage()?.onResume()
        captureState.printJob?.let { printJob ->
            if (pageState.webBody == null) {
                captureState.printJob = null
            } else {
                try {
                    if (printJob.isCompleted()) {
                        showToast(this, AppR.string.print_success)
                    } else if (printJob.isFailed()) {
                        showToast(this, AppR.string.print_fail)
                    } else if (!printJob.isCancelled()) {
                        captureState.printJob?.cancel()
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityLifecycle.lifecycleOnResume", e)
                }
                captureState.printJob = null
            }
        }
        searchShortcutsChanged()
        dialogsState.bookmarksDialog?.refresh(true)
        dialogsState.historyDialog?.refresh(true)
        dialogsState.setTransDialog?.refreshState(true)
        dialogsState.webViewDialog?.resumePage()
        dialogsState.allowPopupDialog?.refreshState(true)
        dialogsState.blockLinkDialog?.refreshBlock(true)
        dialogsState.blockImageDialog?.applyBlocked(true)
        val dialogEditArea = dialogsState.editAreaDialog
        val previewDialog: DialogWebView? = if (dialogEditArea != null) dialogEditArea.previewDialog else null
        if (dialogEditArea != null && previewDialog != null) {
            previewDialog.resumePage()
        }
        dialogsState.gridDialog?.onShowAgain()
        dialogsState.siteDialog?.onShowAgain()
        this.dialogsState.previewDialog?.resumeMedia()
        dialogsState.setAdblockDialog?.refreshState(true)
        dialogsState.setJavaDialog?.refreshState(true)
        dialogsState.setTmemDialog?.refreshState(true)
        dialogsState.viewReadDialog?.applyTextStyle()
        val videoFrame = this.videoFrame
        if (videoFrame != null) {
            videoFrame.stopPipAuto()
        } else {
            barsState.barScroll?.setExpanded(true)
        }
        val context = appContext
        if (PdfSettings.payConfirm.value) {
            payState = 2
        } else {
            val mainApp = MainApp.from(context)
            payState = if (mainApp == null) 0 else mainApp.payState
        }
        val handler = mainHandler
    }
    if (createBusy) {
        ch.opumlabs.opumbrowser.ui.viewer.ImagePreviewActivity.backgroundChanged = false
        applySettingsChange(true)
        if (AppState.startupPending || BrowserSettings.checkDown.value) {
            runInBackground { resumeInit(this) }
        }
    } else {
        runInBackground(resumeSettingsTask(this))
    }
    pageVideo.applyVideoOrientation(true)
    if (launchedExternally && isLockEnabled()) {
        val intent = lockIntent(appContext, SecretSettings.lockType.value)
        intent.putExtra(Extras.KIND, LockComposeActivity.UNLOCK_OPEN)
        if (launchUrl.isNullOrEmpty()) {
            intent.putExtra("EXTRA_PATH", pageState.pageUrl)
        } else {
            intent.putExtra("EXTRA_PATH", launchUrl)
        }
        launchExternalForResult(intent, RequestCode.UNLOCK_LAUNCH)
    } else {
        launchUrl = null
    }
    val handler = mainHandler ?: return
    handler.post { onResumeTask(this) }
}

fun WebViewActivity.lifecycleOnWindowFocusChanged(hasWindowFocusNow: Boolean, superOnWindowFocusChanged: (Boolean) -> Unit) {
    this.hasWindowFocusNow = hasWindowFocusNow
    if (hasWindowFocusNow) {
        focusPending = false
        dialogsState.menuJustClosed = false
        dialogsState.quickMenuJustClosed = false
        videoFrame?.cancelHides()
    } else {
        mainHandler?.let { handler ->
            focusPending = true
            handler.postDelayed(Runnable { focusResumeDownloads(this) }, 800L)
        }
    }
    superOnWindowFocusChanged(hasWindowFocusNow)
    if (!hasWindowFocusNow) {
        if (gestureState.gestureMode == 0 && currentPage != null) {
            resetGestureState(true, false)
            floatingState.leftScrollNavi?.setVisibility(View.INVISIBLE)
            floatingState.rightScrollNavi?.setVisibility(View.INVISIBLE)
        }
        pageState.pullView?.resetSpinner()
    }
}

fun WebViewActivity.lifecycleStartActivity(intent: Intent?) {
    if (intent != null) {
        val categories: MutableSet<String?>? = if (!miscState.launchingOwnActivity) intent.categories else null
        if (!miscState.launchingOwnActivity && categories != null) {
            val it = categories.iterator()
            while (it.hasNext()) {
                if (Intent.CATEGORY_BROWSABLE == it.next()) {
                    if (webCoord != null) {
                        val data = intent.data
                        var isGoogleNews = false
                        if (data != null) {
                            val url = data.toString()
                            if (!url.isNullOrEmpty()) {
                                isGoogleNews = url.startsWith("https://news.google.com")
                            }
                        }
                        if (isGoogleNews) {
                            return
                        }
                        webCoord?.post { showIntentSnackbar(this, pendingIntent = intent) }
                        return
                    }
                    return
                }
            }
        }
        startExternalActivity(intent)
    }
}

internal fun startupNewTab(webViewActivity: WebViewActivity) {
    if (webViewActivity.currentPage == null) {
        return
    }
    if (webViewActivity.pageState.startupPending) {
        webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), false, null)
    }
    val editAuto: MyEditAuto? = if (webViewActivity.pageState.useAppKeypad && TtsSettings.appKeypad.value) webViewActivity.dialogsState.editAuto else null
    if (webViewActivity.pageState.useAppKeypad && TtsSettings.appKeypad.value && editAuto != null) {
        editAuto.postDelayed(Runnable { startAddressEdit(webViewActivity) }, 200L)
    }
    webViewActivity.pageState.startupPending = false
    webViewActivity.pageState.useAppKeypad = false
}

/**
 * Start-up: the site lists are read in the background (skipped once the job is cancelled by pause / close), then the
 * start page reloads on the next turn.
 */
internal suspend fun startupLoad(webViewActivity: WebViewActivity) {
    fun reloadStartPage() {
        if (webViewActivity.currentPage != null) {
            webViewActivity.closeAllDialogs()
            if (webViewActivity.pageState.savedPageLoadPending) {
                webViewActivity.pageState.savedPageLoadPending = false
                webViewActivity.pageState.stateItem = null
                webViewActivity.runInBackground(savedPageLoad(webViewActivity))
                return
            }
            webViewActivity.currentPage?.let { currentPage ->
                val resolvedUrl = currentPage.realUrl(webViewActivity.pageState.pageUrl, false)
                if (!webViewActivity.pageState.startupPending) {
                    webViewActivity.loadPageUrl(resolvedUrl, false, true)
                }
                val handler = webViewActivity.mainHandler ?: return
                handler.post { restorePageStateTask(webViewActivity, restoreUrl = resolvedUrl) }
            }
        }
    }
    fun pathsOf(helper: SQLiteOpenHelper?, table: String?): ArrayList<String?> {
        val list = ArrayList<String?>()
        if (helper == null) {
            return list
        }
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(
                helper.writableDatabase,
                table,
                arrayOf<String?>("_path"),
                null,
                null,
                null
            )
            if (cursor != null && cursor.moveToFirst()) {
                val col = cursor.getColumnIndex("_path")
                do {
                    val path = cursor.getString(col)
                    if (!path.isNullOrEmpty()) {
                        list.add(path)
                    }
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityLifecycle.pathsOf", e)
        } finally {
            if (cursor != null) {
                try {
                    cursor.close()
                } catch (_: Exception) {
                }
            }
        }
        return list
    }
    webViewActivity.inBackground {
        if (webViewActivity.pageState.addPullViewBusy && webViewActivity.appContext != null) {
            try {
                val ads = DataBookAds.instance(webViewActivity.appContext)
                if (ads.sites.isNullOrEmpty()) {
                    ads.sites = pathsOf(DbBookAds.get(webViewActivity.appContext), "DbBookAds_table")
                }
                val over = DataBookOver.instance(webViewActivity.appContext)
                if (over.paths.isNullOrEmpty()) {
                    over.paths = pathsOf(DbBookOver.get(webViewActivity.appContext), "DbBookOver_table")
                }
                val pop = DataBookPop.instance(webViewActivity.appContext)
                if (pop.sites.isNullOrEmpty()) {
                    pop.sites = pathsOf(DbBookPop.get(webViewActivity.appContext), "DbBookPop_table")
                }
                val link = DataBookLink.instance(webViewActivity.appContext)
                if (link.links.isNullOrEmpty()) {
                    link.links = pathsOf(DbBookLink.get(webViewActivity.appContext), "DbBookLink_table")
                }
                val java = DataBookJava.instance(webViewActivity.appContext)
                if (java.sites.isNullOrEmpty()) {
                    java.sites = pathsOf(DbBookJava.get(webViewActivity.appContext), "DbBookJava_table")
                }
                val tmem = DataBookTmem.instance(webViewActivity.appContext)
                if (tmem.sites.isNullOrEmpty()) {
                    tmem.sites = pathsOf(DbBookTmem.get(webViewActivity.appContext), "DbBookTmem_table")
                }
                val trans = DataBookTrans.instance(webViewActivity.appContext)
                if (trans.sites.isNullOrEmpty()) {
                    trans.sites = pathsOf(DbBookTrans.get(webViewActivity.appContext), "DbBookTrans_table")
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityLifecycle.pathsOf", e)
            }
        }
    }
    webViewActivity.nextTurn()
    reloadStartPage()
}

internal fun addPullView(webViewActivity: WebViewActivity) {
    webViewActivity.currentPage?.applyStartPage(webViewActivity.onStartPage)
}

fun WebViewActivity.startPageSetup() {
    val webCoord = this.webCoord
    if (webCoord == null || pageState.startPageSetupDone) {
        return
    }
    pageState.startPageSetupDone = true
    setupLock = null
    val splash = SyncSettings.splash.value
    if (!splash && pageState.startPageSetupBusy) {
        return
    }
    val job = startJob { runStartPageSetup() }
    // behind the splash screen start-up does not count as busy (as before)
    if (!splash) pageState.startPageSetupJob = job
}

/** Builds the start page step by step, one main-thread turn apart: views, settings, bridge, listeners, frame, buttons. */
private suspend fun WebViewActivity.runStartPageSetup() {
    nextTurn()
    if (BrowserSettings.tabBar.value == 0) {
        createPageViews()
    } else {
        pageBars.addTabBar(barsState.themeColor, miscState.themeLight)
        nextTurn()
        pageTabs.bindTabBar(barsState.themeColor, miscState.themeLight)
        nextTurn()
        createPageViews()
    }
    nextTurn()
    applyWebSettings(currentPage, 0)
    nextTurn()
    addJsBridge(currentPage)
    nextTurn()
    WebViewActivity.applyDarkSettings(currentPage)
    nextTurn()
    attachPageListeners(tabsState.currentFrame, currentPage, 0)
    nextTurn()
    bindFrameToTab()
    nextTurn()
    addPullView()
    if (currentPage == null) return
    nextTurn()
    addFloatingButtons()
    finishStartup()
}

fun WebViewActivity.watchWindowHeight() {
    if (MainConst.isApi30) {
        return
    }
    if (!barsState.windowHeightWatched) {
        barsState.windowHeightWatched = true
        heightListener = windowHeightListener(this)
    }
    if (barsState.barsRelayoutPending) {
        barsState.barsRelayoutPending = false
        val handler = mainHandler ?: return
        handler.postDelayed(windowHeightCheck(this), 800L)
    }
}

/** Wikipedia's picture of the day as the start page's background: a new one once a day, then the page is redrawn with it. */
fun WebViewActivity.refreshDailyPicture() {
    val dp = ch.opumlabs.opumbrowser.quick.DailyPicture
    if (dp.themeStale) {
        dp.themeStale = false
        onThemeChanged(true)
    }
    if (!dp.due() || dp.busy) return
    dp.busy = true
    val metrics = resources.displayMetrics
    val context = applicationContext
    lifecycleScope.launchWork(context, "DailyPicture.refresh", {
        try {
            dp.refresh(context, metrics.widthPixels, metrics.heightPixels)
        } finally {
            dp.busy = false
        }
    }) { changed ->
        if (!changed || isFinishing) return@launchWork
        if (!ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode()) ch.opumlabs.opumbrowser.pref.PrefWeb.saveQuickBack(context, true)
        // always the full theme: with a picture already set (a new day, another source) the bars kept the old
        // picture's frost (2026-12-04)
        onThemeChanged(true)
    }
}
