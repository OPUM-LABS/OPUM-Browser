package ch.opumlabs.opumbrowser.web

import android.os.Handler
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.MarginLayoutParams
import android.view.inputmethod.EditorInfo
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
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.isEnabled
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.ColorUtil.themeIconColor
import ch.opumlabs.opumbrowser.main.ImageUtil.iconResFor
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil.downMenuCount
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomInsetTotal
import ch.opumlabs.opumbrowser.main.ScreenUtil.closeKeyboard
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasTopTitle
import ch.opumlabs.opumbrowser.main.ScreenUtil.openKeyboard
import ch.opumlabs.opumbrowser.main.ScreenUtil.postRequestLayout
import ch.opumlabs.opumbrowser.main.ScreenUtil.removeFromParent
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntList
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.pathOfUrl
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.script.CriterionMatcher.matches
import ch.opumlabs.opumbrowser.ui.browser.BarFace
import ch.opumlabs.opumbrowser.ui.browser.BarScroll
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.view.MyBarView.BarListener
import ch.opumlabs.opumbrowser.view.MyEditAuto
import ch.opumlabs.opumbrowser.view.MyEditAuto.EditAutoListener
import ch.opumlabs.opumbrowser.view.MyTouchFrame
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.barSizeFor
import ch.opumlabs.opumbrowser.wview.WebDownView
import java.lang.Exception
import kotlin.math.max

/** The browser's top and bottom bars: building and laying them out, their colours, scroll-hiding, the address field and its editing, the navigation, tab-count and download icons, and the keyboard's room. */
class PageBars(val wa: WebViewActivity) {
    fun updateBarBehavior() {
        with(wa) {
            val currentPage = this.currentPage
            val locked = currentPage != null && (currentPage.errors.sslShown || currentPage.errors.crashShown)
            dialogsState.topBehavior?.locked = locked
            barsState.behaviorBot?.locked = locked
            barsState.barScroll?.publish(true)

        }
    }

    fun resetBarTouch() {
        with(wa) {
            barsState.touchFrame?.touchActive = false
            barsState.topBarView?.barTouched = false
            barsState.bottomBarView?.barTouched = false

        }
    }

    fun setUpEditorBar() {
        with(wa) {
            if (barsState.editorBar == null || barsState.editorBarReady) {
                return
            }
            barsState.editorBarReady = true
            barsState.editorBar?.useExtraIds(MainSettings.addrIds())
            barsState.editorBar?.setListener(mainBarListener(this))
            barsState.engineIcon?.updateEngineIcon()
            barsState.engineIcon?.setOnClickListener(engineMenuClick(this))
            barsState.addrLeftIcon?.setOnClickListener(this.pageBars.editorClearClick())
            barsState.addrRightIcon?.setOnClickListener(editorCopyUrlClick(this))
            barsState.deleteIcon?.setOnClickListener(clearRecentClick(this))
            dialogsState.editAuto?.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            dialogsState.editAuto?.setOldKeyListener(keyBackListener)
            dialogsState.editAuto?.setEditAutoListener(this.pageBars.editorAutoListener())
            dialogsState.editAuto?.setOnEditorActionListener(EditorAction(this))
            layoutBars()
            if (pageState.startupPending) return
            val handler = mainHandler ?: return
            handler.post { editorBarColors(this) }

        }
    }

    fun createEditorBar() {
        with(wa) {
            if (barsState.editorBar != null) {
                return
            }
            val editText = AppR.id.edit_text
            val editorBar = ch.opumlabs.opumbrowser.view.EditorBar(this)
            editorBar.setVisibility(View.GONE)
            val editAuto = MyEditAuto(this)
            editAuto.id = editText
            editAuto.gravity = Gravity.CENTER_VERTICAL
            editAuto.setFocusable(true)
            editAuto.setFocusableInTouchMode(true)
            editAuto.setSingleLine(true)
            editAuto.textDirection = 3
            editAuto.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
            editAuto.setTextCursorDrawable(AppR.drawable.edit_cursor)
            editAuto.setHint(AppR.string.web_edit_hint)
            editAuto.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_SEARCH
            editAuto.setSelectAllOnFocus(true)
            editAuto.setBackground(null)
            // filling its place in the bar, not WRAP_CONTENT (what Compose's AndroidView gives a view without params):
            // with WRAP_CONTENT every typed letter asked for a new layout, TextView put off scrolling the cursor into
            // view until then, and a long address drew the cursor one letter before the end (owner, 2026-12-17)
            editAuto.layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            editorBar.setEdit(editAuto)
            barsState.editorBar = editorBar
            barsState.engineIcon = editorBar.engineIcon
            barsState.addrLeftIcon = editorBar.leftIcon
            barsState.addrRightIcon = editorBar.rightIcon
            barsState.deleteIcon = editorBar.deleteIcon
            this.dialogsState.editAuto = editAuto
            barsState.editorBarReady = false
            barsState.barLayoutMode = 0
            barsState.editorBarColor = 1234

        }
    }

    fun addTabBar(themeColor: Int, themeLight: Int) {
        with(wa) {
            if (barsState.touchFrame != null || barsState.topBarFrame == null || barsState.bottomBarFrame == null) {
                return
            }
            barsState.touchFrame = MyTouchFrame(this)
            tabsState.tabBarView = ComposeTabBar(this)
            // two fingers spread apart on the tab bar open the tab previews
            tabsState.tabBarView?.onSpread = { TabBarPreviews.toggle(this) }
            barsState.touchFrame?.addView(tabsState.tabBarView, -1, -1)
            val tabBar = BrowserSettings.tabBar.value
            if (tabBar != 0) {
                if (tabBar == 1 || tabBar == 2) {
                    barsState.topBarFrame?.setChild(barsState.touchFrame, 2)
                } else {
                    barsState.bottomBarFrame?.setChild(barsState.touchFrame, 2)
                }
            }
            val tabBarHeight = PdfSettings.tabAdd.value
            this.tabsState.tabBarHeight = tabBarHeight
            if (tabBarHeight != 0) {
                val marginLayoutParams = tabsState.tabBarView?.layoutParams as MarginLayoutParams?
                if (marginLayoutParams != null) {
                    if (PdfSettings.tabAdd.value == 3) {
                        marginLayoutParams.setMargins(0, 0, MainApp.dp48, 0)
                    } else {
                        marginLayoutParams.setMargins(MainApp.dp48, 0, 0, 0)
                    }
                }
                addSideButton(themeColor, themeLight)
            }

        }
    }

    fun barAddressText(): String? {
        with(wa) {
            var shownUrl: String? = null
            if (onStartPage || pageState.pageUrl.isNullOrEmpty()) {
                return null
            }
            if (PdfSettings.addrType.value == 2) {
                return pageTitleOf(this.currentPage, pageState.pageUrl)
            }
            if (!onStartPage) {
                shownUrl = pageState.pageUrl
                this.currentPage?.let { currentPage ->
                    shownUrl = currentPage.displayUrl(shownUrl)
                }
            }
            if (sameObject(shownUrl, barsState.barAddressSource)) {
                return barsState.barAddressCached
            }
            barsState.barAddressSource = shownUrl
            val address = UrlUtil.pathOfUrl(shownUrl, true)
            barsState.barAddressCached = address
            return address

        }
    }

    fun buildMainBars(hostText: String?, hostColor: Int, count: Int, title: String?, barWidth: Int) {
        with(wa) {
            val pageColor: Int
            val pageLight: Int
            val items = TextFormat.parseIntList(MainSettings.topItems.value)
            val showTrans = showTransIcon()
            // the top bar at the bottom takes the bottom bar's colour (it sits in that bar's frame)
            pageColor = topBarColor()
            pageLight = topBarLight()
            val topTint = ColorUtil.barTint(pageColor, onStartPage)
            val topBarView = barsState.topBarView
            if (topBarView != null) {
                topBarView.setupBar(this, items, hostText, title, hostColor, showTrans, currentTabIndex, count, onStartPage, topTint, pageLight, barWidth, 1)
                return
            }
            if (items == null || items.isEmpty()) {
                return
            }
            val newBar = MyBarView(this)
            barsState.topBarView = newBar
            newBar.setupBar(this, items, hostText, title, hostColor, showTrans, currentTabIndex, count, onStartPage, topTint, pageLight, barWidth, 1)
            if (PdfSettings.topToBottom.value) {
                barsState.bottomBarFrame?.setChild(barsState.topBarView, 0)
            } else {
                barsState.topBarFrame?.setChild(barsState.topBarView, 0)
            }
            barsState.topBarView?.setListener(this.pageBars.topBarListener())
            if (ZoneSettings.downPos.value == 1) {
                placeDownIcons()
            }

        }
    }

    fun applyBarScrollRange() {
        with(wa) {
            val appBarLayout = barsState.barScroll ?: return
            var range = max(ScreenUtil.topBarHeight(), ScreenUtil.bottomInsetTotal())
            if (range == 0) {
                range = MainApp.dp48
            } else if (BrowserSettings.fixTop.value) {
                range += MainApp.dp48
            }
            appBarLayout.setRange(range)
            val webNestLayout = pageLayout ?: return
            if (BrowserSettings.fixTop.value) {
                webNestLayout.translationY = 0.0f
            } else {
                webNestLayout.translationY = ScreenUtil.topBarHeight().toFloat()
            }

        }
    }

    fun setBarAddress(url: String?) {
        with(wa) {
            val pageColor: Int
            val pageLight: Int
            val webViewActivity: WebViewActivity?
            val host: String?
            val addressPath = addressPathText()
            val scheme = pageScheme(url)
            val showTrans = showTransIcon()
            // the top bar at the bottom takes the bottom bar's colour (it sits in that bar's frame)
            pageColor = topBarColor()
            pageLight = topBarLight()
            val topBarView = barsState.topBarView
            if (topBarView != null) {
                val topTint = ColorUtil.barTint(pageColor, onStartPage)
                val addrFace = topBarView.addrFace
                if (addrFace != null) {
                    webViewActivity = this
                    host = url
                    addrFace.setupHost(scheme, topTint, webViewActivity, host, addressPath, showTrans)
                    addrFace.setTrnsPreColor(if (showTrans) themeIconColor(topTint, pageLight) else 0)
                } else {
                    webViewActivity = this
                    host = url
                }
            } else {
                webViewActivity = this
                host = url
            }
            val bottomBarView = webViewActivity.barsState.bottomBarView ?: return
            val bottomTint = ColorUtil.barTint(ColorUtil.bottomBarColor(), webViewActivity.onStartPage)
            val addrFace = bottomBarView.addrFace ?: return
            addrFace.setupHost(scheme, bottomTint, webViewActivity, host, addressPath, showTrans)
            addrFace.setTrnsPreColor(if (showTrans) themeIconColor(bottomTint, ColorUtil.bottomBarLight()) else 0)

        }
    }

    fun tintBars(barsTinted: kotlin.Boolean) {
        with(wa) {
            pageState.barsTinted = (barsTinted) == true
            val pageColor = topBarColor()
            barsState.topBarView?.applyStarred(ColorUtil.barTint(pageColor, onStartPage), barsTinted)
            barsState.bottomBarView?.applyStarred(ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage), barsTinted)

        }
    }

    fun setDownIconAlert(alert: kotlin.Boolean) {
        with(wa) {
            val pageColor = topBarColor()
            barsState.topBarView?.let { topBarView ->
                val topTint = ColorUtil.barTint(pageColor, onStartPage)
                topBarView.downAlert = (alert) == true
                val downIcon = topBarView.downIcon
                if (downIcon != null) {
                    downIcon.setImageResource(
                        if ((alert == true)) AppR.drawable.outline_download_for_offline_red_24 else iconResFor(
                            64,
                            topTint
                        )
                    )
                    topBarView.applyIconAlpha(topBarView.downIcon, 64, topTint)
                }
            }
            barsState.bottomBarView?.let { bottomBarView ->
                val plainTint = ColorUtil.barTint(0, onStartPage)
                bottomBarView.downAlert = (alert) == true
                val downIcon = bottomBarView.downIcon
                if (downIcon != null) {
                    downIcon.setImageResource(
                        if ((alert == true)) AppR.drawable.outline_download_for_offline_red_24 else iconResFor(
                            64,
                            plainTint
                        )
                    )
                    bottomBarView.applyIconAlpha(bottomBarView.downIcon, 64, plainTint)
                }
            }
            val handler: Handler? = if ((alert == true) && needsDownIcon()) mainHandler else null
            if ((alert == true) && needsDownIcon() && handler != null) {
                handler.post { placeDownIconsIfNeeded(this) }
            }

        }
    }

    fun isBarUpdatePending(): kotlin.Boolean {
        with(wa) {
            return barsState.barUpdateBusy || isBusy()

        }
    }

    /** The page loading as the address pill's fill ([BarFace.setLoad]), in both bars. */
    fun setLoadFill(fraction: Float, colour: Int) {
        with(wa) {
            barsState.topBarView?.addrFace?.setLoad(fraction, colour)
            barsState.bottomBarView?.addrFace?.setLoad(fraction, colour)
        }
    }

    /** A bar shows the address pill (it shows the page loading, so the loading line is not needed). */
    fun hasAddressField(): kotlin.Boolean = with(wa) {
        barsState.topBarView?.hasAddress == true || barsState.bottomBarView?.hasAddress == true
    }

    fun setBarIconsLoading(loading: kotlin.Boolean) {
        with(wa) {
            barsState.topBarView?.setIconLoad(loading)
            barsState.bottomBarView?.setIconLoad(loading)

        }
    }

    fun needsDownIcon(): kotlin.Boolean {
        with(wa) {
            val downPos = ZoneSettings.downPos.value
            if (downPos != 1) {
                return downPos == 2 && barsState.bottomBarView.let { it != null && it.downIcon == null }
            }
            val topBarView = barsState.topBarView
            return topBarView != null && topBarView.downIcon == null

        }
    }

    fun updateNavButtons() {
        with(wa) {
            val currentPage = this.currentPage ?: return
            val addPage = ZtwoSettings.addPage.value

            // Back: the page (or the page list of the tab) can go back, or there is a tab before this one.
            val tabItems = tabsState.tabItems
            val canBack = !tabItems.isNullOrEmpty() && run {
                val pageBack = if (addPage) {
                    val frame = tabsState.currentFrame
                    val pageItems = frame?.pageItems
                    frame?.pageValid?.canGoBack() == true ||
                        (frame != null && pageItems != null && pageItems.size >= 2 && frame.currentPageIndex > 0)
                } else {
                    currentPage.canGoBack()
                }
                pageBack || currentTabIndex > 0
            }

            // Forward: the page can go forward, or the tab's page list has a page after this one.
            val canForward = if (addPage) {
                val frame = tabsState.currentFrame
                val pageItems = frame?.pageItems
                frame?.pageValid?.canGoForward() == true ||
                    (frame != null && pageItems != null && pageItems.size >= 2 && frame.currentPageIndex < pageItems.size - 1)
            } else {
                currentPage.canGoForward()
            }

            for (bar in listOf(barsState.topBarView, barsState.bottomBarView)) {
                bar ?: continue
                bar.backIcon?.setClickEnabled(canBack)
                bar.forwardIcon?.setClickEnabled(canForward)
            }

        }
    }

    fun updateTabCountIcons() {
        with(wa) {
            val tabItems = tabsState.tabItems
            val size = if (tabItems != null) tabItems.size else 0
            val pageColor = topBarColor()
            barsState.topBarView?.let { topBarView ->
                val currentTabIndex = this.currentTabIndex
                val topTint = ColorUtil.barTint(pageColor, onStartPage)
                topBarView.tabFace?.setupTab(currentTabIndex, size, topTint)
            }
            val bottomBarView = barsState.bottomBarView ?: return
            val tabIndex = this.currentTabIndex
            val plainTint = ColorUtil.barTint(0, onStartPage)
            bottomBarView.tabFace?.setupTab(tabIndex, size, plainTint)

        }
    }

    /** Turns the bars off for [lock] when [disabled], or back on. */
    fun setBarsDisabled(lock: BarsLock, disabled: Boolean) {
        with(wa) {
            if (currentPage != null) {
                tabsState.barsLock = if (disabled) lock else BarsLock.NONE
                applyBodyColors(pageThemeColor(), navBarColorNow())
                if (tabsState.barsLock != BarsLock.QUICK_FOLDER) {
                    barsState.topBarFrame?.setDisabled(disabled)
                }
                if (!quickState.editingAddress) {
                    barsState.bottomBarFrame?.setVisibility(if (disabled) View.INVISIBLE else View.VISIBLE)
                }
                currentPage?.setErrorView(!disabled)
                floatingState.lockButton?.let { webFltView ->
                    if (disabled || quickState.editingAddress) {
                        webFltView.setVisibility(View.GONE)
                    } else {
                        webFltView.setVisibility(View.VISIBLE)
                    }
                }
            }

        }
    }

    fun refreshBarFrames() {
        with(wa) {
            barsState.topBarFrame?.updateLayout()
            barsState.bottomBarFrame?.updateLayout()

        }
    }

    fun showDownIcons(show: kotlin.Boolean) {
        with(wa) {
            this.barsState.topDownIcon?.let { topDownIcon ->
                if ((show == true) && ZoneSettings.downPos.value == 1) {
                    topDownIcon.setVisibility(View.VISIBLE)
                } else {
                    topDownIcon.setVisibility(View.GONE)
                }
            }
            val bottomDownIcon = barsState.bottomDownIcon ?: return
            if ((show == true) && ZoneSettings.downPos.value == 2) {
                bottomDownIcon.setVisibility(View.VISIBLE)
            } else {
                bottomDownIcon.setVisibility(View.GONE)
            }

        }
    }

    fun barColorsChanged(color: Int): kotlin.Boolean {
        with(wa) {
            var color = color
            if (barsState.themeColor != color) {
                return true
            }
            barsState.topBarView?.let { topBarView ->
                if (PdfSettings.topToBottom.value) {
                    color = ColorUtil.bottomBarColor()
                }
                if (topBarView.colorType != ColorUtil.barTint(color, onStartPage)) {
                    return true
                }
            }
            val bottomBarView = barsState.bottomBarView
            return !(bottomBarView == null || bottomBarView.colorType == ColorUtil.barTint(
                    0,
                    onStartPage
                )
            )

        }
    }

    fun applyDownIconColor(color: Int, tintColor: Int) {
        with(wa) {
            var color = color
            var tintColor = tintColor
            val iconView = this.barsState.topDownIcon
            if (iconView == null && barsState.bottomDownIcon == null) {
                return
            }
            if (PdfSettings.topToBottom.value) {
                color = ColorUtil.bottomBarColor()
                tintColor = ColorUtil.bottomBarLight()
            }
            val onStartPage = this.onStartPage
            if (iconView == null) {
                color = 0
            }
            val tint = ColorUtil.barTint(color, onStartPage)
            if (barsState.downIconColor != tint) {
                barsState.downIconColor = tint
                val downCount = downMenuCount(tint, false)
                this.barsState.topDownIcon?.let { topDownIcon ->
                    topDownIcon.setImageResource(downCount)
                    this.barsState.topDownIcon?.setAlpha(BarFace.pressScale(tint))
                    this.barsState.topDownIcon?.setBgPreColor(themeIconColor(tint, tintColor))
                }
                barsState.bottomDownIcon?.let { bottomDownIcon ->
                    bottomDownIcon.setImageResource(downCount)
                    barsState.bottomDownIcon?.setAlpha(BarFace.pressScale(tint))
                    barsState.bottomDownIcon?.setBgPreColor(themeIconColor(tint, tintColor))
                }
            }

        }
    }

    fun tintDownIcon() {
        with(wa) {
            var pageColor = topBarColor()
            val onStartPage = this.onStartPage
            if (this.barsState.topDownIcon == null) {
                pageColor = 0
            }
            val downCount = downMenuCount(ColorUtil.barTint(pageColor, onStartPage), false)
            this.barsState.topDownIcon?.let { topDownIcon ->
                topDownIcon.setImageResource(downCount)
                return
            }
            barsState.bottomDownIcon?.setImageResource(downCount)

        }
    }

    /** The colour setting of the bar that holds the address: the bottom bar's, or the top bar's (the page's theme colour). */
    /** The address is in the bottom bar (else the top bar). */
    private fun addressInBottom(): Boolean =
        TextFormat.parseIntList(ch.opumlabs.opumbrowser.pref.store.MainSettings.botItems.value)?.contains(1) == true

    /** The pill colour the address bar shows right now (0: none yet), for the typing bar. */
    fun addressPillColor(): Int = with(wa) {
        (if (addressInBottom()) barsState.bottomBarView else barsState.topBarView)?.addrFace?.pillColor ?: 0
    }

    /** The tone of the bar holding the address, without a blur behind (0: none yet), for the typing bar. */
    fun addressBarTone(): Int = with(wa) {
        (if (addressInBottom()) barsState.bottomBarFrame else barsState.topBarFrame)?.unblurredTone() ?: 0
    }

    fun editorBarSource(): Int {
        with(wa) {
            val address = 1 // the address bar's id in the bar layouts
            // the top bar keeps its colour when it is shown at the bottom
            val inBottom = TextFormat.parseIntList(ch.opumlabs.opumbrowser.pref.store.MainSettings.botItems.value)?.contains(address) == true
            return if (inBottom) ColorUtil.bottomBarColor() else barsState.themeColor

        }
    }

    fun setAddressEditing(editing: kotlin.Boolean) {
        with(wa) {
            val found: kotlin.Boolean
            if (pageState.addressEditStarted || this.dialogsState.editAuto == null || quickState.editingAddress == editing) {
                return
            }
            quickState.editingAddress = (editing) == true
            pageState.addressEditStarted = (editing) == true
            val pageColor = pageThemeColor()
            val pageLight = pageThemeLight()
            if (quickState.favourites == null) {
                lockBarScroll(editing)
            }
            this.barsState.topBarFrame?.let { topBarFrame ->
                if (!editing) {
                    topBarFrame.setVisibility(View.VISIBLE)
                } else if (isSingleBarMode()) {
                    this.barsState.topBarFrame?.setVisibility(View.GONE)
                }
            }
            this.barsState.bottomBarFrame?.let { bottomBarFrame ->
                if (MainConst.isApi30) {
                    if ((editing == true)) {
                        bottomBarFrame.setVisibility(View.GONE)
                    } else {
                        bottomBarFrame.setVisibility(View.VISIBLE)
                    }
                } else if ((editing == true)) {
                    bottomBarFrame.setVisibility(View.GONE)
                } else {
                    webCoord?.postDelayed(Runnable { showBottomBarFrame(this) }, 200L)
                }
            }
            layoutBars()
            barsState.editorBar?.let { addrView ->
                if ((editing == true)) {
                    var addressText = dialogsState.addressMenuText
                    if (addressText.isNullOrEmpty()) {
                        if (onStartPage) {
                            addressText = null
                        } else {
                            addressText = pageState.pageUrl
                            val currentPage = this.currentPage
                            if (currentPage != null) {
                                addressText = currentPage.displayUrl(addressText)
                            }
                        }
                        if (addressText.isNullOrEmpty()) {
                            found = true
                        } else {
                            found = false
                        }
                    } else {
                        found = false
                    }
                    if (found) {
                        this.dialogsState.editAuto?.setText(null as CharSequence?)
                    }
                    this.dialogsState.editAuto?.setTextAt(-1, addressText)
                    setAddressEditMode(found)
                    if (barsState.editorBar != null) {
                        val singleBar = isSingleBarMode()
                        // the colour of the bar the address sits in (2026-11-25): the typing bar matches it
                        val topTint = ColorUtil.barTint(if (singleBar) pageColor else editorBarSource(), onStartPage)
                        // see-through over the start page picture only when the page is dark: in the light theme the
                        // typing bar takes the bar colour like on a web page (2026-12-03)
                        val darkBars = isDarkBars(onStartPage) && ColorUtil.isDarkPage(onStartPage)
                        if (barsState.editorBarColor != topTint) {
                            barsState.editorBarColor = topTint
                            barsState.editorBarDark = darkBars
                            val iconColor = themeIconColor(topTint, pageLight)
                            barsState.editorBar?.applyExtraTint(topTint, iconColor)
                            barsState.editorBar?.applyColors(topTint, pageLight, darkBars, singleBar, addressPillColor(), addressBarTone())
                            this.dialogsState.editAuto?.setTextColor(BarFace.pressColorFor(topTint, false))
                            this.dialogsState.editAuto?.setHintTextColor(BarFace.pressColorFor(topTint, true))
                            this.dialogsState.editAuto?.let { ch.opumlabs.opumbrowser.pref.ButtonTint.tintCursor(it, topTint, BarFace.pressColorFor(topTint, false)) }
                            val addrLeftIcon = barsState.addrLeftIcon
                            if (topTint == 0) {
                                addrLeftIcon?.setImageResource(AppR.drawable.outline_close_black_24)
                                barsState.addrRightIcon?.setImageResource(AppR.drawable.outline_content_copy_black_24)
                                barsState.deleteIcon?.setImageResource(AppR.drawable.outline_delete_black_24)
                            } else {
                                addrLeftIcon?.setImageResource(AppR.drawable.outline_close_dark_24)
                                barsState.addrRightIcon?.setImageResource(AppR.drawable.outline_content_copy_dark_24)
                                barsState.deleteIcon?.setImageResource(AppR.drawable.outline_delete_dark_24)
                            }
                            val pressScale = BarFace.pressScale(topTint)
                            barsState.addrLeftIcon?.setMaxAlpha(pressScale)
                            barsState.addrRightIcon?.setMaxAlpha(pressScale)
                            barsState.deleteIcon?.setMaxAlpha(pressScale)
                            barsState.engineIcon?.setBgPreColor(iconColor)
                            barsState.addrLeftIcon?.setBgPreColor(iconColor)
                            barsState.addrRightIcon?.setBgPreColor(iconColor)
                            barsState.deleteIcon?.setBgPreColor(iconColor)
                        } else if (barsState.editorBarDark != darkBars) {
                            barsState.editorBarDark = darkBars
                            barsState.editorBar?.applyColors(topTint, pageLight, darkBars, singleBar, addressPillColor(), addressBarTone())
                        } else {
                            val editorBar = barsState.editorBar
                            if (editorBar != null && singleBar != editorBar.editing) {
                                editorBar.applyColors(topTint, pageLight, darkBars, singleBar, addressPillColor(), addressBarTone())
                            }
                        }
                        barsState.engineIcon?.updateEngineIcon()
                    }
                    barsState.editorBar?.setVisibility(View.VISIBLE)
                } else {
                    addrView.setVisibility(View.GONE)
                }
            }
            if ((editing == true)) {
                barsState.barScroll?.setExpanded(true)
                hideFloatingButtons()
                floatingState.lockButton?.setVisibility(View.GONE)
            } else {
                closeEngineMenu()
                updateBarBehavior()
                floatingState.lockButton?.setVisibility(View.VISIBLE)
                applyPageBarColor(pageColor, pageLight)
                pageButtons.updateTransFloatButton(true)
                pageButtons.updateUpButton(true)
                pageButtons.updateImageButton(true)
                pageButtons.showUserButtons(true)
                if (!ZtwoSettings.quickDown.value) {
                    pageButtons.updateRssButton(true)
                }
                pageButtons.updateTranslateButton(true)
                pageButtons.updateZoomButton(true)
                cancelSuggestions()
            }
            if (!editing) {
                this.currentPage?.let { currentPage ->
                    applyEditColor(false)
                    showSearchPanel(false)
                    closeFavourites(onlyFolder = true)
                }
            } else if (quickState.editingAddress) {
                webCoord?.post { startSearchPanel(this) }
            }
            val editAuto = this.dialogsState.editAuto ?: return
            if ((editing == true)) {
                editAuto.post(this.pageBars.editorFocusSequence())
            } else {
                closeKeyboard(appContext, editAuto)
            }

        }
    }

    fun layoutBars() {
        with(wa) {
            var editorHeight: Int
            val editorGravity: Int
            var keyboardPad: Int
            val topPad: Int
            if (barsState.editorBar == null || webCoord == null) {
                return
            }
            val firstLayout = barsState.barLayoutMode == 0
            val bottomBarView = barsState.bottomBarView
            if (bottomBarView == null || !bottomBarView.hasAddress) {
                val topBarView = barsState.topBarView
                if (topBarView == null || !topBarView.hasAddress) {
                    if (hasTopTitle()) {
                        barsState.barLayoutMode = 2
                    } else {
                        barsState.barLayoutMode = 1
                    }
                } else if (PdfSettings.topToBottom.value) {
                    barsState.barLayoutMode = 2
                } else {
                    barsState.barLayoutMode = 1
                }
            } else {
                barsState.barLayoutMode = 2
            }
            val searchModel = this.quickState.searchPanel?.model
            if (searchModel != null) {
                if (isSingleBarMode()) {
                    topPad = barSizeFor(true)
                    keyboardPad = 0
                } else {
                    keyboardPad = barSizeFor(false)
                    topPad = 0
                }
                if (MainConst.isApi30) {
                    keyboardPad += barsState.keyboardBottomMargin
                }
                searchModel.topPad = topPad
                searchModel.bottomPad = keyboardPad
            }
            if (dialogsState.editAuto != null) {
                val bottomPad = if (isSingleBarMode()) 0 else barsState.keyboardBottomMargin
                if (barsState.editorBar?.paddingBottom != bottomPad) {
                    barsState.editorBar?.setPadding(0, 0, 0, bottomPad)
                }
                if (isSingleBarMode()) {
                    editorHeight = barSizeFor(true)
                    editorGravity = 48
                } else {
                    editorHeight = barSizeFor(false)
                    if (MainConst.isApi30) {
                        editorHeight += barsState.keyboardBottomMargin
                    }
                    editorGravity = 80
                }
                if (firstLayout) {
                    val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, editorHeight)
                    layoutParams.gravity = editorGravity
                    floatingState.overlays?.addCoordView(barsState.editorBar, layoutParams)
                    return
                }
                (floatingState.overlays?.params(barsState.editorBar))?.let { params ->
                    if (params.height == editorHeight && params.gravity == editorGravity) {
                        return
                    }
                    params.height = editorHeight
                    params.gravity = editorGravity
                    floatingState.overlays?.relayout(barsState.editorBar)
                }
            }

        }
    }

    fun updateDownBadge() {
        with(wa) {
            videoState.videoDownCount = 0
            val currentPage = this.currentPage ?: return
            this.barsState.topDownIcon?.let { topDownIcon ->
                topDownIcon.showDot(currentPage.media.downNoti, true)
                return
            }
            barsState.bottomDownIcon?.let { bottomDownIcon ->
                bottomDownIcon.showDot(currentPage.media.downNoti, true)
                return
            }
            floatingState.imageButton?.setNoti(currentPage.media.downNoti)

        }
    }

    fun setAddressEditMode(editing: kotlin.Boolean) {
        with(wa) {
            val editorBar = barsState.editorBar ?: return
            editorBar.showExtras(editing)
            val addrLeftIcon = barsState.addrLeftIcon
            if (editing) {
                addrLeftIcon?.visible = false
                barsState.addrRightIcon?.visible = false
                this.barsState.deleteIcon?.visible = false
                return
            }
            addrLeftIcon?.visible = true
            barsState.addrRightIcon?.visible = true
            val recentEnabled = DbBookRecent.isEnabled()
            val deleteIcon = this.barsState.deleteIcon
            if (recentEnabled) {
                deleteIcon?.visible = true
            } else {
                deleteIcon?.visible = false
            }

        }
    }

    fun buildBottomBar(hostText: String?, hostColor: Int, count: Int, title: String?, barWidth: Int) {
        with(wa) {
            val items = TextFormat.parseIntList(MainSettings.botItems.value)
            val showTrans = showTransIcon()
            val bottomTint = ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage)
            val light = ColorUtil.bottomBarLight()
            val bottomBarView = barsState.bottomBarView
            if (bottomBarView != null) {
                bottomBarView.setupBar(this, items, hostText, title, hostColor, showTrans, currentTabIndex, count, onStartPage, bottomTint, light, barWidth, 2)
                return
            }
            if (items == null || items.isEmpty()) {
                return
            }
            val newBar = MyBarView(this)
            barsState.bottomBarView = newBar
            newBar.setupBar(this, items, hostText, title, hostColor, showTrans, currentTabIndex, count, onStartPage, bottomTint, light, barWidth, 2)
            barsState.bottomBarFrame?.setChild(barsState.bottomBarView, 1)
            barsState.bottomBarView?.setListener(this.pageBars.bottomBarListener())
            if (ZoneSettings.downPos.value == 2) {
                placeDownIcons()
            }

        }
    }

    fun placeDownIcons() {
        with(wa) {
            val oldIcon: ch.opumlabs.opumbrowser.ui.browser.BarIndicator? = if (ZoneSettings.downPos.value != 1) barsState.topDownIcon else null
            if (ZoneSettings.downPos.value != 1 && oldIcon != null) {
                removeFromParent(oldIcon)
                barsState.topDownIcon = null
            }
            val iconView: ch.opumlabs.opumbrowser.ui.browser.BarIndicator? = if (ZoneSettings.downPos.value != 2) barsState.bottomDownIcon else null
            if (ZoneSettings.downPos.value != 2 && iconView != null) {
                removeFromParent(iconView)
                barsState.bottomDownIcon = null
            }
            val webDownView: WebDownView? = if (ZoneSettings.downPos.value != 3) this.floatingState.imageButton else null
            if (ZoneSettings.downPos.value != 3 && webDownView != null) {
                removeFromParent(webDownView)
                this.floatingState.imageButton?.release()
                this.floatingState.imageButton = null
            }
            val downPos = ZoneSettings.downPos.value
            if (downPos == 1) {
                if (barsState.topBarView == null) return
                val uiHandler = mainHandler ?: return
                if (barsState.topDownIcon != null) {
                    tintDownIcon()
                    return
                } else {
                    uiHandler.post(this.pageBars.showTopDownButton())
                    return
                }
            }
            if (downPos == 2) {
                if (barsState.bottomBarView == null) return
                val uiHandler = mainHandler ?: return
                if (barsState.bottomDownIcon != null) {
                    tintDownIcon()
                    return
                } else {
                    uiHandler.post(this.pageBars.showBottomDownButton())
                    return
                }
            }
            if (downPos != 3 || pageState.webBody == null) return
            val handler = mainHandler ?: return
            val imageButton = this.floatingState.imageButton
            if (imageButton != null) {
                imageButton.refreshIcon()
            } else {
                handler.post(showDownNotiPanel(this))
            }

        }
    }

    fun tintBarFrames(themeColor: Int) {
        with(wa) {
            // full width on the start page too, like on web pages (the floating round bar went, owner 2026-12-03)
            barsState.topBarFrame?.applyTintFor(themeColor, onStartPage)
            barsState.bottomBarFrame?.applyTint(onStartPage)

        }
    }

    fun postBarUpdate() {
        with(wa) {
            if (barsState.barUpdateBusy || this.webCoord == null) {
                return
            }
            val activity = this
            barsState.barUpdateJob = startJob {
                nextTurn()
                // no longer pending once it runs (as before: gestureEnd may post the next update)
                barsState.barUpdateJob = null
                gestureEnd(activity)
            }

        }
    }

    /**
     * A finger comes down before the end of the last touch was dealt with ([postBarUpdate]; on a busy phone its turn comes
     * late): do that now. Touches are blocked until then, so the second tap of a double tap got lost (2026-12-12).
     */
    fun finishBarUpdate() {
        with(wa) {
            val waiting = barsState.barUpdateJob ?: return
            if (!waiting.isActive) return
            barsState.barUpdateJob = null
            waiting.cancel()
            gestureEnd(this)
        }
    }

    fun refreshTopBar(themeColor: Int, themeLight: Int) {
        with(wa) {
            var themeColor = themeColor
            val iconTint: Int
            val webViewActivity: WebViewActivity?
            val addressText = barAddressText()
            val pathText = addressPathText()
            val scheme = pageScheme(addressText)
            val showTrans = showTransIcon()
            val tabItems = tabsState.tabItems
            val size = if (tabItems != null) tabItems.size else 0
            // the top bar at the bottom takes the bottom bar's colour (it sits in that bar's frame; it was given the
            // light bar's dark icons while the frame showed the colour, owner 2026-12-03)
            if (PdfSettings.topToBottom.value) {
                themeColor = ColorUtil.bottomBarColor()
                iconTint = ColorUtil.bottomBarLight()
            } else {
                iconTint = themeLight
            }
            val topBarView = barsState.topBarView
            if (topBarView != null) {
                val currentTabIndex = this.currentTabIndex
                val onStartPage = this.onStartPage
                webViewActivity = this
                topBarView.retint(webViewActivity, addressText, pathText, scheme, showTrans, currentTabIndex, size, onStartPage, ColorUtil.barTint(themeColor, onStartPage), iconTint)
            } else {
                webViewActivity = this
            }
            val tintNow = iconTint
            webViewActivity.barsState.bottomBarView?.let { bottomBarView ->
                val currentTabIndex = webViewActivity.currentTabIndex
                val onStartPage = webViewActivity.onStartPage
                bottomBarView.retint(webViewActivity, addressText, pathText, scheme, showTrans, currentTabIndex, size, onStartPage, ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage), ColorUtil.bottomBarLight())
            }
            webViewActivity.pageBars.applyDownIconColor(themeColor, tintNow)

        }
    }

    /** Sets the keyboard fields of [WebBarsState] from [WebBarsState.keyboardHeight] (0: the keyboard is closed). */
    fun updateKeyboardState() {
        with(wa) {
            if (barsState.keyboardHeight == 0) {
                barsState.keyboardOpen = false
                barsState.keyboardInset = 0
                barsState.keyboardBottomMargin = 0
                return
            }
            val webBody = pageState.webBody ?: return
            barsState.keyboardOpen = true
            val height = webBody.height - webBody.paddingTop
            val keyboardHeight = barsState.keyboardHeight
            barsState.keyboardInset = height - keyboardHeight
            barsState.keyboardBottomMargin = keyboardHeight - webBody.paddingBottom

        }
    }

    fun updateTransIcon(urlChanged: kotlin.Boolean) {
        with(wa) {
            val pageColor: Int
            val pageLight: Int
            if ((urlChanged == true)) {
                setBarAddress(barAddressText())
            } else {
                val showTrans = showTransIcon()
                pageColor = topBarColor()
                pageLight = topBarLight()
                barsState.topBarView?.let { topBarView ->
                    val topTint = ColorUtil.barTint(pageColor, onStartPage)
                    val addrFace = topBarView.addrFace
                    if (addrFace != null) {
                        addrFace.setupIcons(this, showTrans, topTint)
                        addrFace.setTrnsPreColor(if (showTrans) themeIconColor(topTint, pageLight) else 0)
                    }
                }
                barsState.bottomBarView?.let { bottomBarView ->
                    val bottomTint = ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage)
                    val addrFace = bottomBarView.addrFace
                    if (addrFace != null) {
                        addrFace.setupIcons(this, showTrans, bottomTint)
                        addrFace.setTrnsPreColor(if (showTrans) themeIconColor(bottomTint, ColorUtil.bottomBarLight()) else 0)
                    }
                }
                if (showTrans) showTranslateTip()
            }
            val webCoord = this.webCoord ?: return
            webCoord.post { this.pageButtons.updateTransFloat(urlChanged = (urlChanged) == true) }

        }
    }

    fun showTopDownButton(): Runnable {
        val webViewActivity = wa
        fun topDownClick(): View.OnClickListener {
            return View.OnClickListener { view ->
                if (webViewActivity.barsState.topDownIcon == null) {
                    return@OnClickListener
                }
                webViewActivity.currentPage?.media?.setDownNoti(false)
                webViewActivity.barsState.topDownIcon?.showDot(false, true)
                webViewActivity.onDownIconClick(view)
            }
        }
        return Runnable {
            if (webViewActivity.barsState.topBarView == null || webViewActivity.mainHandler == null) {
                return@Runnable
            }
            if (webViewActivity.barsState.topDownIcon != null) {
                webViewActivity.pageBars.tintDownIcon()
                return@Runnable
            }
            webViewActivity.barsState.downIconColor = 1234
            webViewActivity.pageBars.updateDownBadge()
            try {
                val topDownIcon = ch.opumlabs.opumbrowser.ui.browser.BarIndicator(webViewActivity)
                webViewActivity.barsState.topDownIcon = topDownIcon
                topDownIcon.setDownIcon(true)
                webViewActivity.currentPage?.media?.setDownNoti(true)
                webViewActivity.barsState.topDownIcon?.showDot(true, false)
                webViewActivity.barsState.topDownIcon?.setOnClickListener(topDownClick())
                webViewActivity.pageBars.applyDownIconColor(webViewActivity.pageThemeColor(), webViewActivity.pageThemeLight())
                webViewActivity.pageButtons.updateImageButton(true)
                webViewActivity.barsState.topBarView?.addView(webViewActivity.barsState.topDownIcon, MainApp.dp48, -1)
            } catch (e: Exception) {
                AppLog.skipped("PageBars.topDownClick", e)
            }
        }
    }

    fun showBottomDownButton(): Runnable {
        val webViewActivity = wa
        fun bottomDownClick(): View.OnClickListener {
            return View.OnClickListener { view ->
                if (webViewActivity.barsState.bottomDownIcon == null) {
                    return@OnClickListener
                }
                webViewActivity.currentPage?.media?.setDownNoti(false)
                webViewActivity.barsState.bottomDownIcon?.showDot(false, true)
                webViewActivity.onDownIconClick(view)
            }
        }
        return Runnable {
            if (webViewActivity.barsState.bottomBarView == null || webViewActivity.mainHandler == null) {
                return@Runnable
            }
            if (webViewActivity.barsState.bottomDownIcon != null) {
                webViewActivity.pageBars.tintDownIcon()
                return@Runnable
            }
            webViewActivity.barsState.downIconColor = 1234
            webViewActivity.pageBars.updateDownBadge()
            try {
                val bottomDownIcon = ch.opumlabs.opumbrowser.ui.browser.BarIndicator(webViewActivity)
                webViewActivity.barsState.bottomDownIcon = bottomDownIcon
                bottomDownIcon.setDownIcon(true)
                webViewActivity.currentPage?.media?.setDownNoti(true)
                webViewActivity.barsState.bottomDownIcon?.showDot(true, false)
                webViewActivity.barsState.bottomDownIcon?.setOnClickListener(bottomDownClick())
                webViewActivity.pageBars.applyDownIconColor(webViewActivity.pageThemeColor(), webViewActivity.pageThemeLight())
                webViewActivity.pageButtons.updateImageButton(true)
                webViewActivity.barsState.bottomBarView?.addView(webViewActivity.barsState.bottomDownIcon, MainApp.dp48, -1)
            } catch (e: Exception) {
                AppLog.skipped("PageBars.bottomDownClick", e)
            }
        }
    }

    fun editorFocusSequence(): Runnable {
        fun focusEditorStep(): Runnable {
            fun showKeyboardStep(): Runnable {
                fun clearEditBusy() {
                    wa.pageState.addressEditStarted = false
                }
                return Runnable {
                    val webViewActivity = wa
                    val editAuto = webViewActivity.dialogsState.editAuto
                    if (editAuto == null) {
                        return@Runnable
                    }
                    openKeyboard(webViewActivity.appContext, editAuto)
                    wa.dialogsState.editAuto?.postDelayed(Runnable { clearEditBusy() }, 600L)
                }
            }
            return Runnable {
                val webViewActivity = wa
                val editAuto = webViewActivity.dialogsState.editAuto
                if (editAuto == null) {
                    return@Runnable
                }
                editAuto.selectAll()
                webViewActivity.dialogsState.editAuto?.post(showKeyboardStep())
            }
        }
        return Runnable {
            val webViewActivity = wa
            val editAuto = webViewActivity.dialogsState.editAuto
            if (editAuto == null) {
                return@Runnable
            }
            editAuto.requestFocus()
            webViewActivity.dialogsState.editAuto?.post(focusEditorStep())
        }
    }

    fun barOffsetListener(): BarScroll.OffsetListener {
        return object : BarScroll.OffsetListener {
            override fun onOffsetChanged(offset: Int) {
                val webViewActivity = wa
                webViewActivity.pageState.barOffset = offset
                val appBarLayout = webViewActivity.barsState.barScroll
                if (appBarLayout != null && appBarLayout.getHeight() > 0) {
                    // float division
                    val height = (offset.toFloat() / appBarLayout.getHeight()) + 1.0f
                    webViewActivity.floatingState.upButton?.setAlpha(height)
                    webViewActivity.translateState.transFloatButton?.setAlpha(height)
                }
            }
        }
    }

    fun topBarListener(): BarListener {
        val webViewActivity = wa
        return object : BarListener {
            override fun onItemClick(id: Int, view: View?, isLong: Boolean) {
                webViewActivity.onBarItemClick(webViewActivity.barsState.topBarView, view, id)
            }
        }
    }

    fun bottomBarListener(): BarListener {
        val webViewActivity = wa
        return object : BarListener {
            override fun onItemClick(id: Int, view: View?, isLong: Boolean) {
                webViewActivity.onBarItemClick(webViewActivity.barsState.bottomBarView, view, id)
            }
        }
    }

    fun editorClearClick(): View.OnClickListener {
        val webViewActivity = wa
        return View.OnClickListener { view ->
            if (webViewActivity.dialogsState.editAuto == null || webViewActivity.isAnyDialogOpen()) {
                return@OnClickListener
            }
            webViewActivity.dialogsState.editAuto?.setTextAt(-1, null)
            postRequestLayout(webViewActivity.dialogsState.editAuto)
        }
    }

    fun editorAutoListener(): EditAutoListener {
        val webViewActivity = wa
        return object : EditAutoListener {
            override fun onText(input: String?): Boolean {
                val editAuto = webViewActivity.dialogsState.editAuto
                if (editAuto == null || !webViewActivity.quickState.editingAddress) {
                    return false
                }
                val completed = if (ZtwoSettings.autoComp.value) editAuto.updateComplete(input) else false
                // fetch what Enter would open once the typing pauses (with the inline completion, as Enter takes it)
                Preload.onTyping(editAuto, { webViewActivity.quickState.editingAddress && webViewActivity.dialogsState.editAuto === editAuto }) { editAuto.autoText }
                webViewActivity.pageBars.setAddressEditMode(input.isNullOrEmpty())
                webViewActivity.closeFavourites(onlyFolder = true)
                return completed
            }
        }
    }

    fun expandBars() {
        val webViewActivity = wa
        webViewActivity.barsState.barScroll?.setExpanded(true)
    }
}
