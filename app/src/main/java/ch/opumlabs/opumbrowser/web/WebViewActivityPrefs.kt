package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.quick.applyNewsChange
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeUrl
import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.MainUtil.isSecretLocked
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.MainUtil.hasVideoButton
import ch.opumlabs.opumbrowser.pref.PrefSet.putSpeedRate
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.removeFromParent
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.ColorUtil.themeIconColor
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntList
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarSize
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomBarHeightPref
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasTopTabBar
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyImageOrientation
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyIncognitoIme
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import android.view.ViewGroup.MarginLayoutParams
import ch.opumlabs.opumbrowser.view.MyBarFrame
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.pref.PrefFloat
import java.lang.StringBuilder
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.Zn
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.hasCustomZones
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ColorUtil

fun WebViewActivity.snapshotDisplayPrefs(darkStart: kotlin.Boolean) {
    savedSettings.savedDarkStart = (darkStart) == true
    savedSettings.savedDarkWeb = AppState.darkWeb
    pageState.savedThemeImg = BrowserSettings.themeImg.value
    savedSettings.savedImgBright = BrowserSettings.imgBright.value
    savedSettings.savedThemeColor = pageThemeColor()
}

fun WebViewActivity.snapshotPrefs() {
    savedSettings.savedTabLimit = ZtwoSettings.tabLimit.value
    savedSettings.savedTopItems = MainSettings.topItems.value
    savedSettings.savedBotItems = MainSettings.botItems.value
    savedSettings.savedBotLongs = MainSettings.botLongs.value
    savedSettings.savedGroups = MainSettings.barGroups.value
    savedSettings.savedTopToBottom = PdfSettings.topToBottom.value
    savedSettings.savedBarsSide = PdfSettings.barsSide.value
    savedSettings.savedFixTop = BrowserSettings.fixTop.value
    savedSettings.savedFixBot = BrowserSettings.fixBot.value
    savedSettings.savedTopBarSize = ScreenUtil.topBarSize()
    savedSettings.savedBottomBarHeight = ScreenUtil.bottomBarHeightPref()
    val tabBar = BrowserSettings.tabBar.value
    savedSettings.savedTabBar = tabBar
    savedSettings.savedTabAccent = BrowserSettings.tabAccent.value
    savedSettings.savedTabColor = BrowserSettings.tabColor.value
    savedSettings.savedTabClose = PdfSettings.tabClose.value
    savedSettings.savedTabWidth = PdfSettings.tabWidth.value
    var found = false
    savedSettings.savedTabHeight = if (tabBar == 1 || tabBar == 2) PdfSettings.tabHeight.value else 0
    savedSettings.savedTabBarHeight = if (ScreenUtil.hasTopTabBar()) PdfSettings.tabHeight.value else 0
    savedSettings.savedBotSwipe = MainSettings.botSwipe.value
    savedSettings.savedAddrItems = MainSettings.addrItems.value
    savedSettings.savedMenuItems = MainSettings.menuItems.value
    savedSettings.savedMidItems = MainSettings.midItems.value
    savedSettings.savedAppRotation = MainSettings.appRotation.value
    savedSettings.savedZoneGestureOff = isZoneGestureOff()
    savedSettings.savedCustomZones = hasCustomZones()
    savedSettings.savedDarkStart = ColorUtil.isDarkPage(onStartPage)
    savedSettings.savedDarkWeb = AppState.darkWeb
    pageState.savedThemeImg = BrowserSettings.themeImg.value
    savedSettings.savedImgBright = BrowserSettings.imgBright.value
    savedSettings.savedDarkHome = BrowserSettings.darkHome.value
    savedSettings.savedNavColor = navBarColorNow()
    savedSettings.savedShowStatus = BrowserSettings.showStatus.value
    savedSettings.savedShowNavi = BrowserSettings.showNavi.value
    savedSettings.savedAddrType = PdfSettings.addrType.value
    savedSettings.savedScrollPos = ZoneSettings.scrollPos.value
    savedSettings.savedBarAlphas = barLookKey()
    savedSettings.savedUpAlpha = EditorSettings.upAlpha.value
    savedSettings.savedShowUpPos = ZoneSettings.showUpPos.value
    savedSettings.savedAddPage = ZtwoSettings.addPage.value
    savedSettings.savedHideImage = ZoneSettings.hideImage.value
    savedSettings.savedDownPos = ZoneSettings.downPos.value
    savedSettings.savedZoneO_Q4 = ZoneSettings.showPip.value
    savedSettings.savedShowFull = ZoneSettings.showFull.value
    savedSettings.savedShowDown = ZoneSettings.showDown.value
    savedSettings.savedIconArgb = PrefEditor.iconArgb
    savedSettings.savedYouRate = ZoneSettings.youRate.value
    savedSettings.savedBlockSsl = PdfSettings.blockSsl.value
    savedSettings.savedEditorq = PrefEditor.color
    savedSettings.savedZoneO_a5 = ZoneSettings.gesCenter.value
    savedSettings.savedWebLand = TtsSettings.webLand.value
    savedSettings.savedWebLand2 = TtsSettings.webLand2.value
    savedSettings.savedHandTop = TtsSettings.handTop.value
    savedSettings.savedTransMode = AlbumSettings.transMode.value
    savedSettings.savedTransPage = AlbumSettings.transPage.value
    savedSettings.savedTransHide = AlbumSettings.transHide.value
    translateState.lastTransLang = translateState.transLangCode
    savedSettings.savedTrnsArgb = PrefEditor.trnsArgb
    savedSettings.savedZoomIcon = ZtriSettings.zoomIcon.value
    savedSettings.savedZoomArgb = PrefEditor.zoomArgb
    savedSettings.savedFloatj = FloatSettings.flt1Icon.value
    savedSettings.savedFlt2Icon = FloatSettings.flt2Icon.value
    savedSettings.savedFlt3Icon = FloatSettings.flt3Icon.value
    savedSettings.savedFloats = PrefFloat.flt1Argb
    savedSettings.savedFlt2Argb = PrefFloat.flt2Argb
    savedSettings.savedFlt3Argb = PrefFloat.flt3Argb
    savedSettings.savedThemeHead = BrowserSettings.headMode()
    savedSettings.savedThemeColor = pageThemeColor()
    val newsUse = ZtwoSettings.newsUse.value
    savedSettings.savedNewsUse = newsUse
    savedSettings.savedNewsUrl = ZtwoSettings.newsUrl.value
    savedSettings.savedNewsLang = ZtwoSettings.newsLang.value
    if (newsUse && ZtwoSettings.newsTitle.value) {
        found = true
    }
    savedSettings.savedNewsTitle = found
    savedSettings.savedNewsPick = if (found) ZtwoSettings.newsPick.value else ""
    savedSettings.savedNewsIcon = ZtriSettings.newsIcon.value
    savedSettings.savedNewsArgb = PrefEditor.newsArgb
    savedSettings.savedZtwor = ZtwoSettings.tabIndi.value
    savedSettings.savedSecretLocked = isSecretLocked()
    savedSettings.savedRecentLimit = ZtwoSettings.recentLimit.value
    savedSettings.savedRecentSecret = ZtwoSettings.recentSecret.value
    savedSettings.savedSecretx = SecretSettings.savePass.value
    savedSettings.savedYouUnmute = ZtwoSettings.youUnmute.value
}

fun WebViewActivity.applyChangedPrefs(themeColor: Int, themeLight: Int) {
    val found: kotlin.Boolean
    val barChanged: kotlin.Boolean
    val needRebuild: kotlin.Boolean
    var barsChanged: kotlin.Boolean
    val layoutChanged: kotlin.Boolean
    var webViewActivity = this
    if (webViewActivity.webCoord != null) {
        val savedZtwo = webViewActivity.savedSettings.savedTabLimit
        val tabLimit = ZtwoSettings.tabLimit.value
        if (savedZtwo != tabLimit) {
            webViewActivity.savedSettings.savedTabLimit = tabLimit
            webViewActivity.pageTabs.applyTabLimit(tabLimitApplied(webViewActivity))
        }
        // a group's buttons changed: both bars are rebuilt (a group's icon is its lead button's)
        val groupsChanged = !sameObject(webViewActivity.savedSettings.savedGroups, MainSettings.barGroups.value)
        webViewActivity.savedSettings.savedGroups = null
        val changed = groupsChanged || !sameObject(webViewActivity.savedSettings.savedTopItems, MainSettings.topItems.value)
        var tintChanged = false
        val bottomChanged = if (!groupsChanged && sameObject(webViewActivity.savedSettings.savedBotItems, MainSettings.botItems.value) && sameObject(
                webViewActivity.savedSettings.savedBotLongs,
                MainSettings.botLongs.value
            )
        ) false else true
        webViewActivity.savedSettings.savedTopItems = null
        webViewActivity.savedSettings.savedBotItems = null
        webViewActivity.savedSettings.savedBotLongs = null
        if (webViewActivity.savedSettings.savedTopToBottom != PdfSettings.topToBottom.value || webViewActivity.savedSettings.savedBarsSide != PdfSettings.barsSide.value) {
            barChanged = true
            found = true
        } else {
            found = changed
            barChanged = false
        }
        if (found || bottomChanged) {
            needRebuild = false
            val addressText = webViewActivity.pageBars.barAddressText()
            val pathText = webViewActivity.addressPathText()
            val topChanged = barChanged
            val scheme = webViewActivity.pageScheme(addressText)
            val tabItems = webViewActivity.tabsState.tabItems
            val size = if (tabItems != null) tabItems.size else 0
            val areaWidth = webViewActivity.pageAreaWidth()
            webViewActivity.updateSplitLand(webViewActivity.isLandscapeScreen())
            val barView: MyBarView? = if (topChanged) webViewActivity.barsState.topBarView else null
            if (topChanged && barView != null) {
                val topBarFrame = webViewActivity.barsState.topBarFrame
                if (topBarFrame != null && topBarFrame.mainBar != null) {
                    topBarFrame.mainBar = null
                    removeFromParent(barView)
                }
                val bottomBarFrame = webViewActivity.barsState.bottomBarFrame
                val topBar: MyBarView? = if (bottomBarFrame != null) webViewActivity.barsState.topBarView else null
                if (bottomBarFrame != null && topBar != null && bottomBarFrame.mainBar != null) {
                    bottomBarFrame.mainBar = null
                    removeFromParent(topBar)
                }
                webViewActivity.barsState.topBarView = null
                webViewActivity.barsState.topDownIcon?.let { topDownIcon ->
                    removeFromParent(topDownIcon)
                    webViewActivity.barsState.topDownIcon = null
                }
            }
            val count = size
            if (found) {
                webViewActivity.pageBars.buildMainBars(addressText, scheme, count, pathText, areaWidth)
            }
            webViewActivity = this
            if (bottomChanged) {
                webViewActivity.pageBars.buildBottomBar(addressText, scheme, count, pathText, areaWidth)
            }
            webViewActivity.pageBars.tintBars(webViewActivity.pageState.barsTinted)
            webViewActivity.pageBars.updateNavButtons()
            val barFrame: MyBarFrame? = if (found && isDarkBars(webViewActivity.onStartPage)) webViewActivity.barsState.topBarFrame else null
            if (found && isDarkBars(webViewActivity.onStartPage) && barFrame != null) {
                barFrame.reapplyRound()
            }
            barsChanged = true
        } else {
            barsChanged = false
        }
        val barView: MyBarView? = if (!sameObject(webViewActivity.savedSettings.savedBotSwipe, MainSettings.botSwipe.value)) webViewActivity.barsState.bottomBarView else null
        if (!sameObject(webViewActivity.savedSettings.savedBotSwipe, MainSettings.botSwipe.value) && barView != null) {
            barView.shownIds = TextFormat.parseIntList(MainSettings.botSwipe.value)
        }
        webViewActivity.savedSettings.savedBotSwipe = null
        if (!sameObject(webViewActivity.savedSettings.savedAddrItems, MainSettings.addrItems.value) && webViewActivity.barsState.editorBar != null) {
            val barTint = ColorUtil.barTint(if (webViewActivity.isSingleBarMode()) themeColor else 0, webViewActivity.onStartPage)
            val iconColor = themeIconColor(barTint, themeLight)
            webViewActivity.barsState.editorBar?.useExtraIds(MainSettings.addrIds())
            webViewActivity.barsState.editorBar?.applyExtraTint(barTint, iconColor)
        }
        webViewActivity.savedSettings.savedAddrItems = null
        val topBarSize = ScreenUtil.topBarSize()
        val bottomBarHeight = ScreenUtil.bottomBarHeightPref()
        val tabBar = BrowserSettings.tabBar.value
        val savedPdf = if (tabBar == 1 || tabBar == 2) PdfSettings.tabHeight.value else 0
        val tabBarHeightNow = if (ScreenUtil.hasTopTabBar()) PdfSettings.tabHeight.value else 0
        if (webViewActivity.savedSettings.savedFixTop == BrowserSettings.fixTop.value && webViewActivity.savedSettings.savedFixBot == BrowserSettings.fixBot.value && webViewActivity.savedSettings.savedTopBarSize == topBarSize && webViewActivity.savedSettings.savedBottomBarHeight == bottomBarHeight && webViewActivity.savedSettings.savedTabBar == BrowserSettings.tabBar.value && webViewActivity.savedSettings.savedTabAccent == BrowserSettings.tabAccent.value && webViewActivity.savedSettings.savedTabColor == BrowserSettings.tabColor.value && webViewActivity.savedSettings.savedTabClose == PdfSettings.tabClose.value && webViewActivity.savedSettings.savedTabWidth == PdfSettings.tabWidth.value && webViewActivity.savedSettings.savedTabHeight == savedPdf && webViewActivity.savedSettings.savedTabBarHeight == tabBarHeightNow) {
            if (barsChanged) {
                webViewActivity.pageBars.refreshBarFrames()
                webViewActivity.pageBars.layoutBars()
                webViewActivity.applyPageLayout()
                return
            }
            return
        }
        webViewActivity.pageFind.exit(true)
        if (webViewActivity.savedSettings.savedTabBar != BrowserSettings.tabBar.value) {
            webViewActivity.barsState.touchFrame?.let { touchFrame ->
                removeFromParent(touchFrame)
                webViewActivity.barsState.touchFrame = null
                webViewActivity.tabsState.tabBarView = null
                val sideButton = webViewActivity.floatingState.sideButton
                if (sideButton != null) {
                    sideButton.release()
                    webViewActivity.floatingState.sideButton = null
                }
                val tabBarNow = webViewActivity.tabsState.tabBar
                if (tabBarNow != null) {
                    tabBarNow.release()
                    webViewActivity.tabsState.tabBar = null
                }
            }
            if (BrowserSettings.tabBar.value != 0) {
                pageBars.addTabBar(themeColor, themeLight)
                pageTabs.bindTabBar(themeColor, themeLight)
                tintChanged = true
            }
            val barFrame: MyBarFrame? = if (!found && isDarkBars(webViewActivity.onStartPage)) webViewActivity.barsState.topBarFrame else null
            if (!found && isDarkBars(webViewActivity.onStartPage) && barFrame != null) {
                barFrame.reapplyRound()
            }
            layoutChanged = true
        } else {
            layoutChanged = false
        }
        if (webViewActivity.savedSettings.savedTopBarSize != topBarSize || webViewActivity.savedSettings.savedBottomBarHeight != bottomBarHeight || webViewActivity.savedSettings.savedTabHeight != savedPdf || webViewActivity.savedSettings.savedTabBarHeight != tabBarHeightNow) {
            webViewActivity.updateSplitLand(webViewActivity.isLandscapeScreen())
            webViewActivity.applyThemeColors(themeColor, themeLight, webViewActivity.navBarColorNow())
            barsChanged = true
        }
        if (barsChanged || layoutChanged) {
            webViewActivity.pageBars.refreshBarFrames()
            if (barsChanged) {
                webViewActivity.pageBars.layoutBars()
            }
        }
        webViewActivity.applyPageLayout()
        webViewActivity.pageBars.updateBarBehavior()
        if (tintChanged) {
            webViewActivity.pageTabs.refreshTabBar(2, true)
        } else if ((webViewActivity.savedSettings.savedTabAccent != BrowserSettings.tabAccent.value || webViewActivity.savedSettings.savedTabColor != BrowserSettings.tabColor.value || webViewActivity.savedSettings.savedTabClose != PdfSettings.tabClose.value || webViewActivity.savedSettings.savedTabWidth != PdfSettings.tabWidth.value || webViewActivity.savedSettings.savedTabHeight != savedPdf || webViewActivity.savedSettings.savedTabBarHeight != tabBarHeightNow)) {
            webViewActivity.tabsState.tabBar?.notifyAllTabs()
        }
        webViewActivity.savedSettings.savedFixTop = BrowserSettings.fixTop.value
        webViewActivity.savedSettings.savedFixBot = BrowserSettings.fixBot.value
        webViewActivity.savedSettings.savedTopBarSize = topBarSize
        webViewActivity.savedSettings.savedBottomBarHeight = bottomBarHeight
        webViewActivity.savedSettings.savedTabBar = BrowserSettings.tabBar.value
        webViewActivity.savedSettings.savedTabAccent = BrowserSettings.tabAccent.value
        webViewActivity.savedSettings.savedTabColor = BrowserSettings.tabColor.value
        webViewActivity.savedSettings.savedTabClose = PdfSettings.tabClose.value
        webViewActivity.savedSettings.savedTabWidth = PdfSettings.tabWidth.value
        webViewActivity.savedSettings.savedTabHeight = savedPdf
        webViewActivity.savedSettings.savedTabBarHeight = tabBarHeightNow
    }
}

fun WebViewActivity.applySettingsChange(themeOnly: kotlin.Boolean) {
    val darkChanged: kotlin.Boolean
    var topOffset: Int = 0
    if (!themeOnly) {
        val themeColor = pageThemeColor()
        val themeLight = pageThemeLight()
        if (this.webCoord != null) {
            applyChangedPrefs(themeColor, themeLight)
            pageBars.applyBarScrollRange()
            val currentPage = this.currentPage
            val quickPanel: QuickView? = if (currentPage != null) currentPage.quickPanel else null
            if (currentPage != null && quickPanel != null && quickPanel.isQuickDown() && quickPanel.itemAdapter != null && quickPanel.topOffset != (quickPanel.availableHeight(
                    0
                ).also { topOffset = it })) {
                quickPanel.topOffset = topOffset
                quickPanel.itemAdapter?.updateHeaderHeight(quickPanel.availableHeight(quickPanel.gridView?.height ?: 0), true)
            }
            if (!sameObject(savedSettings.savedMenuItems, MainSettings.menuItems.value)) {
                dialogsState.mainMenuItems = TextFormat.parseIntList(MainSettings.menuItems.value)
            }
            savedSettings.savedMenuItems = null
            if (!sameObject(savedSettings.savedMidItems, MainSettings.midItems.value)) {
                dialogsState.mainMenuItems2 = TextFormat.parseIntList(MainSettings.midItems.value)
            }
            savedSettings.savedMidItems = null
            val savedMain = savedSettings.savedAppRotation
            val appRotation = MainSettings.appRotation.value
            if (savedMain != appRotation) {
                savedSettings.savedAppRotation = appRotation
                applyImageOrientation(this)
            }
            val zoneGestureOff = isZoneGestureOff()
            if (savedSettings.savedZoneGestureOff != zoneGestureOff) {
                savedSettings.savedZoneGestureOff = zoneGestureOff
                if (zoneGestureOff) {
                    pageButtons.addScrollNavis()
                } else {
                    this.floatingState.leftScrollNavi?.let { leftScrollNavi ->
                        leftScrollNavi.release()
                        this.floatingState.leftScrollNavi = null
                    }
                    floatingState.rightScrollNavi?.let { rightScrollNavi ->
                        rightScrollNavi.release()
                        floatingState.rightScrollNavi = null
                    }
                }
            }
            val customZones: kotlin.Boolean = hasCustomZones()
            if (savedSettings.savedCustomZones != customZones) {
                savedSettings.savedCustomZones = customZones
                if (customZones) {
                    pageButtons.addGestureHint()
                } else {
                    floatingState.gestureHint?.let { gestureHint ->
                        gestureHint.release()
                        val webCoord = this.webCoord
                        if (webCoord != null) {
                            floatingState.overlays?.removeView(floatingState.gestureHint)
                        }
                        floatingState.gestureHint = null
                    }
                }
            }
            val savedShowStatus = this.savedSettings.savedShowStatus
            val showStatus = BrowserSettings.showStatus.value
            if (savedShowStatus != showStatus || savedSettings.savedShowNavi != BrowserSettings.showNavi.value) {
                this.savedSettings.savedShowStatus = showStatus
                val savedWeb = BrowserSettings.showNavi.value
                savedSettings.savedShowNavi = savedWeb
                setSystemBarsHidden(showStatus, savedWeb, false)
            }
            val savedPdfH = this.savedSettings.savedAddrType
            val savedAddrType = PdfSettings.addrType.value
            if (savedPdfH != savedAddrType) {
                this.savedSettings.savedAddrType = savedAddrType
                barsState.barAddressSource = null
                barsState.barAddressCached = null
                pageState.addressPathSource = null
                pageState.addressPathCached = null
                pageBars.setBarAddress(pageBars.barAddressText())
            }
            val tabBarHeight = this.tabsState.tabBarHeight
            val tabAdd = PdfSettings.tabAdd.value
            if (tabBarHeight != tabAdd) {
                this.tabsState.tabBarHeight = tabAdd
                val recyclerView: ComposeTabBar? = if (barsState.touchFrame != null) tabsState.tabBarView else null
                if (barsState.touchFrame != null && recyclerView != null) {
                    if (tabAdd == 0) {
                        val marginLayoutParams =
                            recyclerView.layoutParams as MarginLayoutParams?
                        marginLayoutParams?.setMargins(0, 0, 0, 0)
                        tabsState.tabBarView?.requestLayout()
                        this.floatingState.sideButton?.let { sideButton ->
                            sideButton.release()
                            barsState.touchFrame?.removeView(this.floatingState.sideButton)
                            this.floatingState.sideButton = null
                        }
                    } else {
                        val marginLayoutParams =
                            recyclerView.layoutParams as MarginLayoutParams?
                        if (marginLayoutParams != null) {
                            if (PdfSettings.tabAdd.value == 3) {
                                marginLayoutParams.setMargins(0, 0, MainApp.dp48, 0)
                            } else {
                                marginLayoutParams.setMargins(MainApp.dp48, 0, 0, 0)
                            }
                        }
                        tabsState.tabBarView?.requestLayout()
                        addSideButton(pageThemeColor(), pageThemeLight())
                    }
                }
            }
            val savedScrollPos = this.savedSettings.savedScrollPos
            val scrollPos = ZoneSettings.scrollPos.value
            if (savedScrollPos != scrollPos) {
                this.savedSettings.savedScrollPos = scrollPos
                pageButtons.updateScrollBar()
            }
            val savedEditor = savedSettings.savedBarAlphas
            // both bars' transparency and the glass look ([barLookKey])
            val newSavedEditor = barLookKey()
            if (savedEditor != newSavedEditor) {
                savedSettings.savedBarAlphas = newSavedEditor
                pageBars.tintBarFrames(themeColor)
                // the glass look decides whether the page runs under the navigation bar
                reapplyInsetPadding()
            }
            val oldUpAlpha = savedSettings.savedUpAlpha
            val upAlpha = EditorSettings.upAlpha.value
            if (oldUpAlpha != upAlpha) {
                savedSettings.savedUpAlpha = upAlpha
                floatingState.upButton?.setBgColors(onStartPage)
            }
            val savedShowUpPos = this.savedSettings.savedShowUpPos
            val showUpPos = ZoneSettings.showUpPos.value
            if (savedShowUpPos != showUpPos) {
                this.savedSettings.savedShowUpPos = showUpPos
                if (showUpPos != 0) {
                    pageButtons.placeUpButton()
                    pageButtons.updateUpButton(true)
                } else {
                    pageButtons.updateUpButton(false)
                }
                pageButtons.applyUpButtonPos()
            }
            val savedZone = savedSettings.savedDownPos
            val downPos = ZoneSettings.downPos.value
            if (savedZone != downPos || savedSettings.savedZoneO_Q4 != ZoneSettings.showPip.value || savedSettings.savedShowFull != ZoneSettings.showFull.value || savedSettings.savedShowDown != ZoneSettings.showDown.value || savedSettings.savedIconArgb != PrefEditor.iconArgb) {
                savedSettings.savedDownPos = downPos
                savedSettings.savedZoneO_Q4 = ZoneSettings.showPip.value
                savedSettings.savedShowFull = ZoneSettings.showFull.value
                savedSettings.savedShowDown = ZoneSettings.showDown.value
                savedSettings.savedIconArgb = PrefEditor.iconArgb
                pageBars.updateDownBadge()
                if (ZoneSettings.downPos.value != 0) {
                    pageBars.placeDownIcons()
                }
                floatingState.imageButton?.refreshColors()
                pageBars.applyDownIconColor(pageThemeColor(), pageThemeLight())
                pageButtons.updateImageButton(true)
            }
            // the YouTube play speed (the YouTube button merged into the video button, 2026-11-26)
            if (savedSettings.savedYouRate != ZoneSettings.youRate.value) {
                savedSettings.savedYouRate = ZoneSettings.youRate.value
                if ((!hasVideoButton() || !ZtwoSettings.youSpeedSave.value) && (ZtwoSettings.youSpeedRate.value).compareTo(1.0f) != 0) {
                    ZtwoSettings.editLocal { set(ZtwoSettings.youSpeedRate, 1.0f) }
                    putSpeedRate(appContext, 1.0f)
                }
                pageButtons.updateImageButton(true)
            }
            val savedZtwo = savedSettings.savedAddPage
            val addPage = ZtwoSettings.addPage.value
            if (savedZtwo != addPage) {
                savedSettings.savedAddPage = addPage
                this.currentPage?.setAddPage(addPage)
                tabsState.currentFrame?.setAddPage(ZtwoSettings.addPage.value)
            }
            val oldHideImage = savedSettings.savedHideImage
            val hideImage = ZoneSettings.hideImage.value
            if (oldHideImage != hideImage) {
                savedSettings.savedHideImage = hideImage
                pageButtons.refreshButtonIcons(6)
            }
            val darkPage = ColorUtil.isDarkPage(onStartPage)
            if (savedSettings.savedDarkStart == darkPage && savedSettings.savedDarkWeb == AppState.darkWeb && savedSettings.savedNavColor == navBarColorNow()) {
                darkChanged = false
            } else {
                darkChanged = applyDarkMode(savedSettings.savedNavColor, savedSettings.savedDarkStart, savedSettings.savedDarkWeb)
                savedSettings.savedDarkStart = darkPage
                savedSettings.savedDarkWeb = AppState.darkWeb
                savedSettings.savedNavColor = navBarColorNow()
            }
            val savedWeb = pageState.savedThemeImg
            val savedThemeImg = BrowserSettings.themeImg.value
            if (savedWeb != savedThemeImg || savedSettings.savedImgBright != BrowserSettings.imgBright.value) {
                pageState.savedThemeImg = savedThemeImg
                savedSettings.savedImgBright = BrowserSettings.imgBright.value
                val page: WebNestView? = if (!darkChanged) this.currentPage else null
                if (!darkChanged && page != null) {
                    page.applyDarkImageStyle(pageState.pageUrl, pageState.pageHost)
                }
            }
            val savedPdf = this.savedSettings.savedBlockSsl
            val savedBlockSsl = PdfSettings.blockSsl.value
            if (savedPdf != savedBlockSsl) {
                this.savedSettings.savedBlockSsl = savedBlockSsl
                val page: WebNestView? = if (savedBlockSsl) this.currentPage else null
                if (savedBlockSsl && page != null) {
                    page.removeSslView()
                }
            }
            val savedEditorq = savedSettings.savedEditorq
            val color = PrefEditor.color
            if (savedEditorq != color) {
                savedSettings.savedEditorq = color
                speechState.ttsButton?.refreshColors()
            }
            val savedZoneOANow = savedSettings.savedZoneO_a5
            val savedGesCenter = ZoneSettings.gesCenter.value
            if (savedZoneOANow != savedGesCenter) {
                savedSettings.savedZoneO_a5 = savedGesCenter
                val page: WebNestView? = if (savedGesCenter != 2) this.currentPage else null
                if (savedGesCenter != 2 && page != null) {
                    val sb = StringBuilder()
                    sb.append("var elw=document.querySelectorAll(\"*[style*='translate']\");if(elw&&(elw.length>0)){for(var i=0;i<elw.length;i++){elw[i].addEventListener(\"touchstart\",function(){android.onSlideDet();});}}")
                    sb.insert(0, "(function(){")
                    sb.append("})();")
                    evalJs(page, sb.toString(), true)
                }
            }
            val savedTts = savedSettings.savedWebLand
            val savedWebLand = TtsSettings.webLand.value
            if (savedTts != savedWebLand || savedSettings.savedWebLand2 != TtsSettings.webLand2.value) {
                savedSettings.savedWebLand = savedWebLand
                savedSettings.savedWebLand2 = TtsSettings.webLand2.value
                val landscape = isLandscapeScreen()
                applySideMargins(landscape)
                updateSplitLand(landscape)
                pageBars.refreshBarFrames()
            }
            val oldHandTop = this.savedSettings.savedHandTop
            val savedHandTop = TtsSettings.handTop.value
            if (oldHandTop != savedHandTop) {
                this.savedSettings.savedHandTop = savedHandTop
                if (TtsSettings.handMode.value && !isLandscapeScreen()) {
                    applyTopInset(true)
                    val body: MyWebBody? = if (TtsSettings.handMode.value && TtsSettings.handNoti.value && barsState.handModeBar != null) pageState.webBody else null
                    if (TtsSettings.handMode.value && TtsSettings.handNoti.value && barsState.handModeBar != null && body != null) {
                        val handTop = body.handTopPos(this)
                        Zn = handTop
                        if (MainConst.isApi30) {
                            val webBody = pageState.webBody
                            pageThemeColor()
                            if (webBody != null) {
                                webBody.insetTop = handTop
                                webBody.topColor = webBody.topBarColor
                            }
                        }
                        if (barsState.handModeBar?.height != handTop) {
                            barsState.handModeBar?.layoutParams?.height = handTop
                            barsState.handModeBar?.requestLayout()
                        }
                    }
                }
            }
            val savedAlbum = savedSettings.savedTransMode
            val transMode = AlbumSettings.transMode.value
            if (savedAlbum != transMode || savedSettings.savedTransPage != AlbumSettings.transPage.value || savedSettings.savedTransHide != AlbumSettings.transHide.value) {
                savedSettings.savedTransMode = transMode
                savedSettings.savedTransPage = AlbumSettings.transPage.value
                savedSettings.savedTransHide = AlbumSettings.transHide.value
                pageBars.updateTransIcon(false)
            }
            applyTransLang()
            val oldTrnsArgb = savedSettings.savedTrnsArgb
            val trnsArgb = PrefEditor.trnsArgb
            if (oldTrnsArgb != trnsArgb) {
                savedSettings.savedTrnsArgb = trnsArgb
                floatingState.translateButton?.refreshColors()
            }
            val savedZtri = savedSettings.savedZoomIcon
            val zoomIcon = ZtriSettings.zoomIcon.value
            if (savedZtri != zoomIcon) {
                savedSettings.savedZoomIcon = zoomIcon
                if (zoomIcon) {
                    pageButtons.addZoomButton()
                } else {
                    floatingState.zoomButton?.let { webFltView ->
                        webFltView.release()
                        val webBody = pageState.webBody
                        if (webBody != null) {
                            floatingState.overlays?.removeView(floatingState.zoomButton)
                        }
                        floatingState.zoomButton = null
                    }
                }
            }
            val oldZoomArgb = savedSettings.savedZoomArgb
            val zoomArgb = PrefEditor.zoomArgb
            if (oldZoomArgb != zoomArgb) {
                savedSettings.savedZoomArgb = zoomArgb
                floatingState.zoomButton?.refreshColors()
            }
            // the size of all floating buttons (2026-11-27)
            if (floatingState.savedSize != FloatSettings.fltSize.value) {
                floatingState.savedSize = FloatSettings.fltSize.value
                val f = floatingState
                for (button in listOf(floatingState.imageButton, speechState.ttsButton, f.lockButton, f.translateButton, f.zoomButton, f.userButton1, f.userButton2, f.userButton3, f.fullscreenButton, f.rssButton)) {
                    button?.applySize()
                }
            }
            val savedFloatj = savedSettings.savedFloatj
            val flt1Icon = FloatSettings.flt1Icon.value
            if (savedFloatj != flt1Icon) {
                savedSettings.savedFloatj = flt1Icon
                pageButtons.addUserButton(6)
                floatingState.userButton1?.setIconView(FloatSettings.flt1Icon.value)
            }
            val savedFloat = savedSettings.savedFlt2Icon
            val flt2Icon = FloatSettings.flt2Icon.value
            if (savedFloat != flt2Icon) {
                savedSettings.savedFlt2Icon = flt2Icon
                pageButtons.addUserButton(7)
                floatingState.userButton2?.setIconView(FloatSettings.flt2Icon.value)
            }
            val oldFlt3Icon = savedSettings.savedFlt3Icon
            val flt3Icon = FloatSettings.flt3Icon.value
            if (oldFlt3Icon != flt3Icon) {
                savedSettings.savedFlt3Icon = flt3Icon
                pageButtons.addUserButton(8)
                floatingState.userButton3?.setIconView(FloatSettings.flt3Icon.value)
            }
            val savedFloats = savedSettings.savedFloats
            val flt1Argb = PrefFloat.flt1Argb
            if (savedFloats != flt1Argb) {
                savedSettings.savedFloats = flt1Argb
                floatingState.userButton1?.refreshColors()
            }
            val savedFlt2Argb = this.savedSettings.savedFlt2Argb
            val flt2Argb = PrefFloat.flt2Argb
            if (savedFlt2Argb != flt2Argb) {
                this.savedSettings.savedFlt2Argb = flt2Argb
                floatingState.userButton2?.refreshColors()
            }
            val oldFlt3Argb = savedSettings.savedFlt3Argb
            val flt3Argb = PrefFloat.flt3Argb
            if (oldFlt3Argb != flt3Argb) {
                savedSettings.savedFlt3Argb = flt3Argb
                floatingState.userButton3?.refreshColors()
            }
            pageButtons.showUserButtons(true)
            val oldHeadMode = savedSettings.savedThemeHead
            val headMode = BrowserSettings.headMode()
            if (oldHeadMode != headMode) {
                savedSettings.savedThemeHead = headMode
                savedSettings.savedThemeColor = themeColor
                if (headMode == 1) {
                    val currentTabIndex = this.currentTabIndex
                    val page = this.currentPage
                    val pageUrl = pageState.pageUrl
                    if (page != null && headMode == 1 && currentTabIndex != -1) {
                        val sb = StringBuilder()
                        if (UrlSites.isYouTubeUrl(pageUrl) || isImagePath(pageUrl)) {
                            sb.append("android.onThemeDet('")
                            sb.append(currentTabIndex)
                            sb.append("','btc');")
                        } else {
                            sb.append("if(document.head){var tema=document.querySelector(\"meta[name=theme-color]\");if(tema){android.onThemeDet('")
                            sb.append(currentTabIndex)
                            sb.append("',tema.content);}else{android.onThemeDet('")
                            sb.append(currentTabIndex)
                            sb.append("',null);}}")
                        }
                        sb.insert(0, "(function(){")
                        sb.append("})();")
                        evalJs(page, sb.toString(), true)
                    }
                } else {
                    applyPageBarColor(themeColor, themeLight)
                }
            } else if (savedSettings.savedThemeColor != themeColor) {
                savedSettings.savedThemeColor = themeColor
                applyPageBarColor(themeColor, themeLight)
            } else {
                val savedDarkHome = savedSettings.savedDarkHome
                val savedWeb = BrowserSettings.darkHome.value
                if (savedDarkHome != savedWeb) {
                    savedSettings.savedDarkHome = savedWeb
                    if (headMode == 2 && onStartPage) {
                        barsState.themeColor = themeColor + 1
                        applyPageBarColor(themeColor, themeLight)
                    }
                }
            }
            if (savedSettings.savedNewsUse != ZtwoSettings.newsUse.value || savedSettings.savedNewsIcon != ZtriSettings.newsIcon.value || !sameObject(savedSettings.savedNewsUrl, ZtwoSettings.newsUrl.value)) {
                val savedZtri = ZtriSettings.newsIcon.value
                savedSettings.savedNewsIcon = savedZtri
                if (ZtwoSettings.newsUse.value && savedZtri && !QuickView.isCustomNewsUrl()) {
                    pageButtons.addRssButton()
                } else if (floatingState.rssButton != null) {
                    mainHandler?.post { this.pageButtons.removeNewsFloat() }
                }
            }
            val oldNewsArgb = savedSettings.savedNewsArgb
            val newsArgb = PrefEditor.newsArgb
            if (oldNewsArgb != newsArgb) {
                savedSettings.savedNewsArgb = newsArgb
                floatingState.rssButton?.refreshColors()
            }
            val newsUse = ZtwoSettings.newsUse.value
            val newsTitle = newsUse && ZtwoSettings.newsTitle.value
            val newsPick = if (newsTitle) ZtwoSettings.newsPick.value else ""
            if (savedSettings.savedNewsUse != newsUse || savedSettings.savedNewsLang != ZtwoSettings.newsLang.value || savedSettings.savedNewsTitle != newsTitle || !sameObject(
                    savedSettings.savedNewsPick,
                    newsPick
                ) || !sameObject(savedSettings.savedNewsUrl, ZtwoSettings.newsUrl.value)
            ) {
                savedSettings.savedNewsUse = ZtwoSettings.newsUse.value
                savedSettings.savedNewsLang = ZtwoSettings.newsLang.value
                savedSettings.savedNewsTitle = newsTitle
                val page = this.currentPage
                val quickView: QuickView? = if (page != null) page.quickPanel else null
                if (page != null && quickView != null) {
                    quickView.applyNewsChange(true)
                }
            }
            savedSettings.savedNewsPick = null
            savedSettings.savedNewsUrl = null
            val savedZtwor = savedSettings.savedZtwor
            val tabIndi = ZtwoSettings.tabIndi.value
            if (savedZtwor != tabIndi) {
                savedSettings.savedZtwor = tabIndi
                pageBars.updateTabCountIcons()
            }
            val secretLocked = isSecretLocked()
            if (savedSettings.savedSecretLocked != secretLocked) {
                savedSettings.savedSecretLocked = secretLocked
                applyIncognitoIme(dialogsState.editAuto)
                pageFind.applyIncognitoIme()
            }
            val oldRecentLimit = savedSettings.savedRecentLimit
            val recentLimit = ZtwoSettings.recentLimit.value
            if (oldRecentLimit != recentLimit || savedSettings.savedRecentSecret != ZtwoSettings.recentSecret.value) {
                savedSettings.savedRecentLimit = recentLimit
                val savedZtwo = ZtwoSettings.recentSecret.value
                savedSettings.savedRecentSecret = savedZtwo
                if (recentLimit != -1 || !savedZtwo) {
                    runInBackground(Runnable { applyRecentLimit(this) })
                }
            }
            applyPageScripts(false)
            if (PassManager.button) {
                pageButtons.addLockButton()
            } else if (floatingState.lockButton != null) {
                mainHandler?.post { this.pageButtons.removeListFloat() }
            }
            val savedSecretx = savedSettings.savedSecretx
            val savePass = SecretSettings.savePass.value
            if (savedSecretx != savePass) {
                savedSettings.savedSecretx = savePass
                if (savePass) {
                    checkSavePassword()
                }
            }
            val oldYouUnmute = savedSettings.savedYouUnmute
            val youUnmute = ZtwoSettings.youUnmute.value
            if (oldYouUnmute != youUnmute) {
                savedSettings.savedYouUnmute = youUnmute
                val page: WebNestView? = if (youUnmute && isYouTubeWatch(pageState.pageUrl)) this.currentPage else null
                if (youUnmute && isYouTubeWatch(pageState.pageUrl) && page != null) {
                    evalJs(
                        page,
                        "(function(){var ele=document.querySelector(\"button[class*='ytp-unmute']\");if(ele){ele.click();}})();",
                        true
                    )
                }
            }
        }
        pageButtons.updateImageButton(true)
        if (ZtwoSettings.dayMemory.value != 0 && !savedSettings.applySettingsChangeBusy) {
            val activity = this
            savedSettings.applySettingsChangeJob = startJob {
                nextTurn()
                closeExpiredTabs(activity)
            }
        }
    }
    val webCoord = this.webCoord ?: return
    webCoord.post(applySettingsChangeTask(this))
}

/** Both bars' transparency and the glass look in one number (glass × 1 000 000 + top × 1000 + bottom), to see a change. */
internal fun barLookKey(): Int =
    EditorSettings.botAlpha.value + EditorSettings.topAlpha.value * 1000 +
        (if (ch.opumlabs.opumbrowser.pref.store.BrowserSettings.glass.value) 1_000_000 else 0)
