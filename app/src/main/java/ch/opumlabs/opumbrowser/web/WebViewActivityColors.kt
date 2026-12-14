package ch.opumlabs.opumbrowser.web

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.widget.FrameLayout
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.R as AppR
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
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.ColorUtil.blendColors
import ch.opumlabs.opumbrowser.main.ColorUtil.editorTextColor
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBarIcons
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.ColorUtil.themeIconColor
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.youTubeNoAdsJs
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyDisplayCutout
import ch.opumlabs.opumbrowser.main.ScreenUtil.navBarInset
import ch.opumlabs.opumbrowser.main.ScreenUtil.statusBarInsetPx
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.WebData.resetTextSizePref
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.browser.BarFace
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyBarFrame
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.Zn
import java.lang.Exception
import java.lang.StringBuilder

fun WebViewActivity.applyThemeColors(themeColor: Int, themeLight: Int, filterTint: Int) {
    if (this.webCoord != null) {
        barsState.themeColor = themeColor
        miscState.themeLight = themeLight
        updateWindowBgColor(themeColor, themeLight)
        applyBodyColors(themeColor, filterTint)
        pageBars.tintBarFrames(themeColor)
        pageBars.refreshTopBar(themeColor, themeLight)
        pageTabs.tintTabBar(themeColor, themeLight, true)
        val webCoord = this.webCoord ?: return
        webCoord.post { applyBarColors(this) }
    }
}

fun WebViewActivity.applySystemBars() {
    if (this.webCoord == null) return
    val cutOut = if (videoFrame != null) VideoSettings.cutOut.value else true
    applyDisplayCutout(getWindow(), barsState.showStatusBar, cutOut)
    // a newer call reads the newest bar state: the older one is not needed any more
    barsState.applySystemBarsJob?.cancel()
    barsState.applySystemBarsJob = startJob {
        nextTurn()
        ScreenUtil.applySystemBarsMode(window, decorViewCached(), insetsControllerCompat(), barsState.showStatusBar, barsState.showNavBar)
        nextTurn()
        ScreenUtil.toggleSystemBars(window, decorViewCached(), insetsControllerCompat(), barsState.showStatusBar, barsState.showNavBar)
        nextTurn()
        watchWindowHeight()
    }
}

/**
 * The system bar strips next to the browser bars take the bars' tone (MyBarFrame.BAR_LIGHT / BAR_DARK) instead of pure white /
 * black, so bar and strip read as one surface (2026-11-19). Other colours (site theme, see-through) stay.
 */
private fun barTone(color: Int): Int = when (color) {
    -1, MainConst.ICON_LIGHT -> ch.opumlabs.opumbrowser.view.MyBarFrame.BAR_LIGHT
    0xFF000000.toInt() -> ch.opumlabs.opumbrowser.view.MyBarFrame.BAR_DARK
    else -> color
}

/**
 * The status bar's colour when the top bar sits at the top: the top bar's own colour (the site's theme colour, or the
 * light / dark bar colour), so the two read as one band. 0 when the top bar is moved to the bottom.
 */
fun WebViewActivity.statusColorFromTopBar(): Int {
    if (PdfSettings.topToBottom.value || barsState.topBarFrame == null) return 0
    // the bars in the theme colour: the strip takes that colour, like the bar does
    val source = if (BrowserSettings.headMode() == 2) pageThemeColor() else barsState.themeColor
    val tint = ColorUtil.barTint(source, onStartPage)
    return when (tint) {
        0 -> ch.opumlabs.opumbrowser.view.MyBarFrame.BAR_LIGHT
        1 -> ch.opumlabs.opumbrowser.view.MyBarFrame.BAR_DARK
        else -> tint or -0x1000000
    }
}

/**
 * The navigation bar's colour while the bars are in the theme colour (and the bottom bar is shown): the bottom bar's
 * colour, so bar and strip read as one band; 0 otherwise (the strip keeps its usual tone).
 */
fun WebViewActivity.naviColorFromBottomBar(): Int {
    if (BrowserSettings.headMode() != 2 || barsState.bottomBarFrame == null) return 0
    val tint = ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage)
    return when (tint) {
        0, 1 -> 0
        else -> tint or -0x1000000
    }
}

fun WebViewActivity.captureBarColors(window: Window?, topBarColor: Int, bottomBarColor: Int) {
    // top bar at the top (owner's request, 2026-11-19): the status bar takes its colour
    val fromBar = statusColorFromTopBar()
    val newTopBarColor = if (fromBar != 0) fromBar else topBarColor
    // coloured bars: the navigation bar takes the bottom bar's colour
    val fromBottom = naviColorFromBottomBar()
    val newBottomBarColor = if (fromBottom != 0) fromBottom else bottomBarColor
    // the browser draws edge to edge on every supported Android version (minSdk 32): the strips behind the status and
    // navigation bars are the body's own (WebBody topColor / botColor), never the window's bar colours
    val webBody = pageState.webBody ?: return
    if (barsState.topBarColor == 1234) {
        barsState.topBarColor = webBody.topColor
    }
    if (barsState.bottomBarColor == 1234) {
        barsState.bottomBarColor = webBody.botColor
    }
    // the body may have been rebuilt (theme switched while open): it gets the colours again either way (its setters
    // skip repeats)
    barsState.topBarColor = newTopBarColor
    webBody.topColor = newTopBarColor
    barsState.bottomBarColor = newBottomBarColor
    webBody.botColor = newBottomBarColor
    val dialogViewRead = dialogsState.viewReadDialog ?: return
    val statusColor = barsState.topBarColor
    val naviColor = barsState.bottomBarColor
    val windowBgColor = barsState.windowBgColor
    dialogViewRead.statusColor = statusColor
    dialogViewRead.naviColor = naviColor
    dialogViewRead.windowColor = windowBgColor
    dialogViewRead.savedStatusColor = statusColor
    dialogViewRead.savedNaviColor = naviColor
    dialogViewRead.savedWindowColor = windowBgColor
}

fun WebViewActivity.tintProgressBar(pressed: Int) {
    if (pageState.progressBar == null) {
        return
    }
    if (isDarkBars(onStartPage)) {
        pageState.progressBar?.applyColors(0xC8FFFFFF.toInt(), 0)
        return
    }
    if (BrowserSettings.headMode() == 0 || pressed == 0) {
        val darkUi = AppState.darkUi
        val progressBar = pageState.progressBar
        if (darkUi) {
            progressBar?.applyColors(0xC8FFFFFF.toInt(), 0xFF000000.toInt())
            return
        } else {
            progressBar?.applyColors(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false), -1)
            return
        }
    }
    val darkUi = AppState.darkUi
    val progressBar = pageState.progressBar
    if (darkUi) {
        progressBar?.applyColors(0xC8FFFFFF.toInt(), pressed)
    } else {
        progressBar?.applyColors(-1, pressed)
    }
}

fun WebViewActivity.onThemeChanged(force: kotlin.Boolean) {
    val onStartPage = this.onStartPage
    pageState.themeOnStart = onStartPage
    barsState.windowBgColor = 0
    dialogsState.viewReadDialog?.let { dialogViewRead ->
        val topBarColor = barsState.topBarColor
        val bottomBarColor = barsState.bottomBarColor
        dialogViewRead.statusColor = topBarColor
        dialogViewRead.naviColor = bottomBarColor
        dialogViewRead.windowColor = 0
        dialogViewRead.savedStatusColor = topBarColor
        dialogViewRead.savedNaviColor = bottomBarColor
        dialogViewRead.savedWindowColor = 0
    }
    if (!onStartPage || currentPage == null) {
        return
    }
    if (!force) {
        updateWindowBgColor(pageThemeColor(), pageThemeLight())
        return
    }
    applyThemeColors(pageThemeColor(), pageThemeLight(), navBarColorNow())
}

fun WebViewActivity.applyPageStyle() {
    var sb: StringBuilder?
    if (videoFrame == null) {
        val currentPage = this.currentPage ?: return
        currentPage.applyPageStyle(true, currentTabIndex, webStyleListener(this))
        return
    }
    if (pageState.onYouTube) {
        this.currentPage?.let { currentPage ->
            if (BrowserSettings.adsBlock.value) {
                val styleJs = youTubeNoAdsJs()
                if (styleJs.isNullOrEmpty()) {
                    sb = null
                } else {
                    sb = StringBuilder().append(styleJs)
                }
            } else {
                sb = null
            }
            if (sb == null) {
                sb = StringBuilder()
            }
            sb.append("if(window.sb_win_open){window.sb_win_open.disconnect();window.sb_win_open=null;}")
            sb.insert(0, "(function(){")
            sb.append("})();")
            evalJs(currentPage, sb.toString(), true)
        }
        pageVideo.retryVideoRate()
    }
    videoFrame?.setUrl(pageState.pageUrl)
}

fun WebViewActivity.setSystemBarsHidden(savedG: kotlin.Boolean, savedWebU: kotlin.Boolean, force: kotlin.Boolean) {
    if (!force && barsState.showStatusBar == savedG && barsState.showNavBar == savedWebU) {
        watchWindowHeight()
        return
    }
    if (pageState.webBody != null) {
        barsState.showStatusBar = (savedG) == true
        barsState.showNavBar = (savedWebU) == true
        val activity = this
        barsState.setSystemBarsHiddenJob = startJob {
            nextTurn()
            barsState.keyHelper?.applyMode(barsState.showStatusBar, barsState.showNavBar)
            applyPageLayout()
            nextTurn()
            updateSystemBarPadding(barsState.showStatusBar, barsState.showNavBar)
            // two turns, as before: the layout settles before the app bar expands
            nextTurn()
            nextTurn()
            barsState.barScroll?.setExpanded(true)
            webCoord?.postDelayed({ applySystemBarsAfterExpandTask(activity) }, 300L)
        }
    }
}

fun WebViewActivity.postWindowBackgroundUpdate() {
    if (barsState.postWindowBackgroundUpdateBusy) {
        // a newer colour came while the last one was being applied: it is applied right after (2026-12-03: dropped,
        // the black chosen before the start page was known stayed behind the start page's picture, and the picture
        // went black once the news page closed; seen when a debugger slowed the start)
        barsState.windowBackgroundAgain = true
        return
    }
    val activity = this
    barsState.postWindowBackgroundUpdateJob = startJob {
        do {
            barsState.windowBackgroundAgain = false
            nextTurn()
            applyWindowBackground(activity)
        } while (barsState.windowBackgroundAgain)
    }
}

fun WebViewActivity.setWindowBackground(bitmap: Bitmap?, fromImage: kotlin.Boolean) {
    try {
        if (isBitmapOk(bitmap)) {
            getWindow().setBackgroundDrawable(BitmapDrawable(getResources(), bitmap))
        } else {
            getWindow().setBackgroundDrawable(ColorDrawable(0xFF000000.toInt()))
        }
        barsState.windowBgMode = if ((fromImage == true)) 2 else 1
        barsState.windowBgKey = 1234
    } catch (_: Exception) {
        barsState.windowBgMode = 0
        barsState.windowBgKey = 1234
    }
    mainHandler?.postDelayed(Runnable { windowBackgroundCheck(this) }, 100L)
}

fun WebViewActivity.updateWindowBgColor(themeColor: Int, themeLight: Int) {
    val windowBgColor: Int
    if (tabsState.animFromStartPage || webCoord == null) {
        return
    }
    var newWindowBgColor = 1234
    if (useDarkWindow()) {
        windowBgColor = 1234
    } else {
        windowBgColor = if (AppState.darkUi) 0xFF000000.toInt() else -1
    }
    val windowBgColorNow = barsState.windowBgColor
    val currentFrame: WebNestFrame? = tabsState.currentFrame
    if (windowBgColorNow != 1234 || windowBgColor == 1234 || currentFrame == null || (!currentFrame.touchBlocked && currentFrame.addAnim == null)) {
        newWindowBgColor = windowBgColor
    }
    if (windowBgColorNow != newWindowBgColor) {
        barsState.windowBgColor = newWindowBgColor
        dialogsState.viewReadDialog?.let { dialogViewRead ->
            val topBarColor = barsState.topBarColor
            val bottomBarColor = barsState.bottomBarColor
            dialogViewRead.statusColor = topBarColor
            dialogViewRead.naviColor = bottomBarColor
            dialogViewRead.windowColor = newWindowBgColor
            dialogViewRead.savedStatusColor = topBarColor
            dialogViewRead.savedNaviColor = bottomBarColor
            dialogViewRead.savedWindowColor = newWindowBgColor
        }
        postWindowBackgroundUpdate()
        pageBars.tintBarFrames(themeColor)
        pageBars.refreshTopBar(themeColor, themeLight)
        pageTabs.tintTabBar(themeColor, themeLight, true)
    }
    if (tabsState.nextPageAnim || tabsState.addTabAnim) return
    val webNestFrame = tabsState.currentFrame ?: return
    webNestFrame.setDarkMode(onStartPage)
}

fun WebViewActivity.applyEditColor(keep: kotlin.Boolean) {
    val body = pageState.webBody ?: return
    if (!keep) {
        body.setEditColor(0)
        return
    }
    // the strong dim only behind a dark page: a light start page gets the light one like a web page (2026-12-03)
    val darkPage = ColorUtil.isDarkPage(onStartPage)
    if (!isSingleBarMode()) {
        if (darkPage) {
            pageState.webBody?.setEditColor(0x81000000.toInt())
            return
        } else {
            pageState.webBody?.setEditColor(553648128)
            return
        }
    }
    val darkBars = isDarkBars(onStartPage) && darkPage
    val webBody = pageState.webBody
    if (darkBars) {
        webBody?.setEditColor(0x81000000.toInt())
    } else {
        webBody?.setEditColor(0)
    }
}

fun WebViewActivity.applyBodyColors(themeColor: Int, filterTint: Int) {
    pageState.colorsForStart = onStartPage
    val webBody = pageState.webBody
    if (videoFrame != null || webBody == null) {
        return
    }
    if (MainConst.isApi30) {
        webBody.setFilterColor(filterTint)
    } else {
        val newThemeColor = if (!TtsSettings.handMode.value) 0 else themeColor
        if (webBody.themeColor != newThemeColor || webBody.filterTint != filterTint) {
            webBody.themeColor = newThemeColor
            webBody.filterTint = filterTint
            webBody.invalidate()
        }
    }
    tintHandModeBar(themeColor)
    // in quick-access edit mode the body follows the start page; otherwise it follows the app theme
    val barsLock = tabsState.barsLock
    val darkBody = if (barsLock == BarsLock.QUICK_EDIT) ColorUtil.isDarkPage(onStartPage) else AppState.darkUi
    var topColor = if (barsLock == BarsLock.QUICK_EDIT || darkBody) 0xFF000000.toInt() else MainConst.ICON_LIGHT
    var navBarColor = if (barsLock != BarsLock.NONE || AppState.darkUi) 0xFF000000.toInt() else -1
    if (filterTint != 0) {
        topColor = blendColors(topColor, filterTint)
        navBarColor = blendColors(navBarColor, filterTint)
    }
    captureBarColors(getWindow(), if (PdfSettings.topToBottom.value) topColor else barTone(topColor), barTone(navBarColor))
    reapplyBarLook()
}

/**
 * Sets the status and navigation bar icons (light or dark) again. A handled configuration change (display size) can
 * leave the system's default white icons on a light bar (2026-12-03), so it runs after every one, not only in dark mode.
 */
fun WebViewActivity.reapplyBarLook() {
    val darkBody = if (tabsState.barsLock == BarsLock.QUICK_EDIT) ColorUtil.isDarkPage(onStartPage) else AppState.darkUi
    val webCoord = this.webCoord ?: return
    webCoord.post { applyBodyColorsTask(this, darkBody, true) }
}

fun WebViewActivity.checkWindowBackground() {
    val windowBgMode = barsState.windowBgMode
    if (windowBgMode != 0) {
        if (barsState.windowBgKey != barsState.windowBgColor) {
            postWindowBackgroundUpdate()
        } else {
            if (windowBgMode == 3 || !useDarkWindow()) {
                return
            }
            if ((barsState.windowBgMode == 2) == isLandscapeScreen()) {
                return
            }
            postWindowBackgroundUpdate()
        }
    }
}

/** [lock] true stops the bars from following the page scroll (was the AppBarLayout child's scroll flags 0 / 21). */
fun WebViewActivity.lockBarScroll(lock: kotlin.Boolean) {
    val bars = barsState.barScroll ?: return
    bars.enabled = !lock
}

/**
 * Glass look (owner, 2026-12-03): how much of the navigation bar's height [nav] the bottom bar covers, so the page runs
 * under it and bar and navigation strip are one piece of glass; 0 when not (glass off and a solid bottom bar, no bar at
 * the bottom, keyboard open, landscape, video). A see-through bottom bar without glass covers it too (owner, 2026-12-05:
 * the navigation strip stayed solid under it). A change re-places the bar and everything measured from it.
 */
fun WebViewActivity.updateNavUnderBar(nav: Int, keyboard: Boolean): Int {
    val seeThrough = ch.opumlabs.opumbrowser.main.Glass.on() || ch.opumlabs.opumbrowser.pref.store.EditorSettings.botAlpha.value > 0
    val underBar = if (nav > 0 && !keyboard && videoFrame == null && !isLandscapeScreen() && seeThrough &&
        ScreenUtil.bottomBarsHeight() > 0
    ) nav else 0
    if (ScreenUtil.navUnderBar != underBar) {
        ScreenUtil.navUnderBar = underBar
        barsState.bottomBarFrame?.setNavPad(underBar)
        pageState.webBody?.invalidate()
        if (webCoord != null) {
            applyPageLayout()
            pageBars.applyBarScrollRange()
            pageButtons.updateScrollBar()
        }
    }
    return underBar
}

fun WebViewActivity.navBarColorNow(): Int {
    if (videoFrame != null) {
        return 0
    }
    return editorTextColor()
}

fun WebViewActivity.updateSystemBarPadding(showStatusBar: kotlin.Boolean, showNavBar: kotlin.Boolean) {
    if (MainConst.isApi30 || pageState.webBody == null) return
    val window = getWindow() ?: return
    val navPadding = if ((showStatusBar == true) || !showNavBar || videoFrame != null || isLandscapeScreen()) 0 else navBarInset(appContext, window, decorViewCached())
    if (pageState.webBody?.paddingBottom != navPadding) {
        pageState.webBody?.setPadding(0, 0, 0, navPadding)
    }
}

fun WebViewActivity.applyTopInset(showBars: kotlin.Boolean) {
    var body: MyWebBody? = null
    if (webCoord != null) {
        handState.handEnterAnim?.cancel()
        handState.handExitAnim?.cancel()
        val body = pageState.webBody
        val topInset = if (!showBars || quickState.editingAddress || barsState.keyboardOpen || videoFrame != null || !isPortraitSingleWindow() || body == null) 0 else body.handTopPos(this)
        Zn = topInset
        val isApi = MainConst.isApi30
        val webBody = pageState.webBody
        if (isApi) {
            pageThemeColor()
            if (webBody != null) {
                webBody.insetTop = topInset
                webBody.topColor = webBody.topBarColor
            }
        } else if (topInset == 0) {
            webBody?.setOldTheme(0)
        } else {
            webBody?.setOldTheme(pageThemeColor())
        }
        webCoord?.translationY = 0.0f
        val layoutParams = webCoord?.layoutParams as RelativeLayout.LayoutParams?
        if (layoutParams == null || layoutParams.topMargin == topInset) {
            return
        }
        layoutParams.topMargin = topInset
        webCoord?.requestLayout()
    }
}

fun WebViewActivity.statusBarInset(): Int {
    val webBody = pageState.webBody ?: return 0
    if (MainConst.isApi30) {
        return webBody.rectTop
    }
    if (BrowserSettings.showStatus.value) {
        return statusBarInsetPx(appContext, getWindow(), decorViewCached())
    }
    return 0
}

fun WebViewActivity.refreshThemeColors() {
    if (currentPage != null) {
        val themeColor = pageThemeColor()
        val themeLight = pageThemeLight()
        currentPage?.setDarkUi(AppState.darkUi)
        applyThemeColors(themeColor, themeLight, navBarColorNow())
        areaState.areaPicker?.bar?.applyDark()
        quickState.searchPanel?.model?.let { it.look++ }
    }
}

fun WebViewActivity.pageThemeLight(): Int {
    val currentPage = this.currentPage
    val themeHead = BrowserSettings.headMode()
    if (themeHead == 0) {
        return 0
    }
    if (themeHead == 2) {
        val iconColor = PrefWeb.iconColor
        if (iconColor != 0) {
            return iconColor
        }
        WebData.resetTextSizePref()
        return PrefWeb.iconColor
    }
    if (onStartPage || currentPage == null) {
        return 0
    }
    if (!currentPage.blank.blankPending) {
        return currentPage.themeLight
    }
    currentPage.setBarColors(barsState.themeColor, miscState.themeLight)
    return miscState.themeLight
}

fun WebViewActivity.useDarkWindow(): kotlin.Boolean {
    if (!isDarkMode()) {
        return false
    }
    if (onStartPage) {
        return true
    }
    return if (TtsSettings.webLand.value != 0 || TtsSettings.webLand2.value != 0) isLandscapeScreen() else false
}

fun WebViewActivity.applySideMargins(landscape: kotlin.Boolean) {
    val webCoord = this.webCoord
    if (webCoord == null) return
    val layoutParams = (webCoord.layoutParams as RelativeLayout.LayoutParams?) ?: return
    if ((landscape == true)) {
        layoutParams.leftMargin = TtsSettings.webLand.value
        layoutParams.rightMargin = TtsSettings.webLand2.value
    } else {
        layoutParams.leftMargin = 0
        layoutParams.rightMargin = 0
    }
}

@android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
fun WebViewActivity.addSideButton(themeColor: Int, themeLight: Int) {
    if (this.floatingState.sideButton != null) {
        tintSideButton(themeColor, themeLight)
        val layoutParams = this.floatingState.sideButton?.layoutParams as FrameLayout.LayoutParams?
        if (layoutParams != null) {
            if (PdfSettings.tabAdd.value == 3) {
                layoutParams.gravity = Gravity.RIGHT
            } else {
                layoutParams.gravity = Gravity.LEFT
            }
        }
        this.floatingState.sideButton?.requestLayout()
        return
    }
    val sideButton = IconButton(this)
    this.floatingState.sideButton = sideButton
    tintSideButton(themeColor, themeLight)
    val layoutParams = FrameLayout.LayoutParams(MainApp.dp48, MATCH_PARENT)
    if (PdfSettings.tabAdd.value == 3) {
        layoutParams.gravity = Gravity.RIGHT
    } else {
        layoutParams.gravity = Gravity.LEFT
    }
    barsState.touchFrame?.addView(this.floatingState.sideButton, layoutParams)
    this.floatingState.sideButton?.setOnClickListener(tabAddClick(this))
}

fun WebViewActivity.applyPageBarColor(themeColor: Int, themeLight: Int) {
    if (quickState.editingAddress || !pageBars.barColorsChanged(themeColor)) {
        return
    }
    applyThemeColors(themeColor, themeLight, navBarColorNow())
}

fun WebViewActivity.isPortraitSingleWindow(): kotlin.Boolean {
    val webBody = pageState.webBody
    if (webBody == null || webBody.width > webBody.height) {
        return false
    }
    return !isInMultiWindowMode()
}

fun WebViewActivity.topBarModeHidden(): kotlin.Boolean {
    return !BrowserSettings.showNavi.value && ZoneSettings.gesLeft.value == 2 && hasSideGestures()
}

fun WebViewActivity.bottomBarModeHidden(): kotlin.Boolean {
    return !BrowserSettings.showNavi.value && ZoneSettings.gesRight.value == 2 && hasSideGestures()
}

fun WebViewActivity.isSingleBarMode(): kotlin.Boolean {
    return barsState.barLayoutMode == 1
}

fun WebViewActivity.tintSideButton(themeColor: Int, themeLight: Int) {
    var themeColor = themeColor
    var themeLight = themeLight
    if (this.floatingState.sideButton == null) {
        return
    }
    if (isDarkBarIcons(themeColor, onStartPage)) {
        themeColor = 0
        themeLight = 0
    }
    val tint = ColorUtil.barTint(themeColor, onStartPage)
    val sideButton = this.floatingState.sideButton
    if (tint == 0) {
        sideButton?.setImageResource(AppR.drawable.outline_add_black_24)
    } else {
        sideButton?.setImageResource(AppR.drawable.outline_add_dark_24)
    }
    this.floatingState.sideButton?.setAlpha(BarFace.pressScale(tint))
    this.floatingState.sideButton?.setBgPreColor(themeIconColor(tint, themeLight))
}
