package ch.opumlabs.opumbrowser.web

import android.graphics.Paint
import android.view.Gravity
import android.view.ViewGroup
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
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogNewsMenu
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.dialog.DialogSetImage.ChangedListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.ImageUtil.loadDrawable
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.PrefEditor.Companion.withAlpha
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.browser.ScrollNavi
import ch.opumlabs.opumbrowser.view.MyGesNoti
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.wview.WebFltView
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import ch.opumlabs.opumbrowser.wview.WebUpView
import ch.opumlabs.opumbrowser.wview.WebUpView.UpViewListener
import java.lang.Exception

/** The floating buttons over the page (up, zoom, RSS, lock, translate, full screen, user buttons, image, list), the scroll bar and scroll arrows, and the gesture hints. */
class PageButtons(val wa: WebViewActivity) {
    /** Scrolling down (or dragging the scroll handle): the buttons fade out quickly. */
    fun hideAllButtons() {
        with(wa) {
            val webDownView = floatingState.imageButton
            if (webDownView != null && !webDownView.hideBlocked) {
                webDownView.vanish()
            }
            val webFltView = floatingState.userButton1
            if (webFltView != null && !webFltView.isHideBlocked()) {
                floatingState.userButton1?.vanish()
            }
            val userButton2 = floatingState.userButton2
            if (userButton2 != null && !userButton2.isHideBlocked()) {
                floatingState.userButton2?.vanish()
            }
            val userButton3 = floatingState.userButton3
            if (userButton3 != null && !userButton3.isHideBlocked()) {
                floatingState.userButton3?.vanish()
            }
            floatingState.rssButton?.let { rssButton ->
                val isKeptShown = rssButton.isKeptShown()
                if (!isKeptShown) {
                    rssButton.vanish()
                }
            }
            val translateButton = floatingState.translateButton
            if (translateButton != null && !translateButton.isHideBlocked()) {
                floatingState.translateButton?.vanish()
            }
            val zoomButton = floatingState.zoomButton
            if (zoomButton == null || zoomButton.isHideBlocked()) {
                return
            }
            floatingState.zoomButton?.vanish()

        }
    }

    /** Adds the RSS button (once), on the next turn. */
    fun addRssButton() {
        if (wa.floatingState.rssButton != null) return
        wa.mainHandler?.post(rssButtonTask())
    }

    private fun rssButtonTask(): Runnable {
        val webViewActivity = wa
        fun rssButtonListener(): FltViewListener {
            return object : FltViewListener {
                override fun onTap(view: View?, button: Int) {
                    val webFltView = webViewActivity.floatingState.rssButton ?: return
                    if (webFltView.isLoading) {
                        showToast(webViewActivity, AppR.string.wait_retry)
                        return
                    }
                    if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen() || webViewActivity.newsState.newsMenuOpen) {
                        return
                    }
                    webViewActivity.pageQuick.closeNewsMenuDialog()
                    webViewActivity.floatingState.rssButton?.applyHideBlocked(true)
                    webViewActivity.newsState.newsMenuOpen = false
                    webViewActivity.dialogsState.newsMenuDialog = DialogNewsMenu(
                        webViewActivity,
                        webViewActivity.pageState.webBody,
                        view,
                        webViewActivity.tabsState.layoutRtl,
                        showNewsSearchDialog(webViewActivity)
                    )
                }

                override fun onGone() {
                    webViewActivity.hideMoveHint()
                }

                override fun onLongPress(view: View?) {
                    webViewActivity.showMoveHint(view)
                }
            }
        }
        return Runnable {
            if (webViewActivity.floatingState.rssButton != null || webViewActivity.pageState.webBody == null) {
                return@Runnable
            }
            try {
                val webFltView = WebFltView(webViewActivity, 1)
                webViewActivity.floatingState.rssButton = webFltView
                webFltView.refreshColors()
                if (ZtwoSettings.quickDown.value || !webViewActivity.rssButtonAllowed()) {
                    webViewActivity.floatingState.rssButton?.setVisibility(View.GONE)
                } else {
                    if (webViewActivity.newsState.quickNews != null) {
                        webViewActivity.pageButtons.setRssLoading(true)
                    }
                    webViewActivity.floatingState.rssButton?.setVisibility(View.VISIBLE)
                }
                webViewActivity.floatingState.rssButton?.setFltListener(rssButtonListener())
                val webBody = webViewActivity.pageState.webBody
                val rssButton = webViewActivity.floatingState.rssButton
                val width = MainApp.dp48
                webViewActivity.floatingState.overlays?.addView(rssButton, width, width)
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityDialogsHandlers.onLongPress", e)
            }
        }
    }

    fun addLockButton() {
        with(wa) {
            val logins = if (floatingState.lockButton != null || mainHandler == null) null else securityState.siteLockList
            if (floatingState.lockButton != null || mainHandler == null || logins.isNullOrEmpty()) {
                return
            }
            mainHandler?.post(lockButtonTask(this))

        }
    }

    fun showUpButton() {
        with(wa) {
            val webUpView = this.floatingState.upButton ?: return
            if (webUpView.visibility != View.VISIBLE) {
                if (pageState.barOffset != 0) {
                    return
                } else {
                    webUpView.setAlpha(1.0f)
                }
            }
            webUpView.scheduleHide()
            webUpView.setVisibility(View.VISIBLE)

        }
    }

    @android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
    fun addScrollNavis() {
        with(wa) {
            if (webCoord != null) {
                try {
                    if (this.floatingState.leftScrollNavi == null) {
                        val leftScrollNavi = ScrollNavi(this)
                        this.floatingState.leftScrollNavi = leftScrollNavi
                        leftScrollNavi.setup(tabsState.layoutRtl, true)
                        this.floatingState.leftScrollNavi?.setVisibility(View.INVISIBLE)
                        // the edge's whole height: the liquid comes out where the finger is
                        val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MainApp.dp80, ViewGroup.LayoutParams.MATCH_PARENT)
                        layoutParams.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
                        floatingState.overlays?.addCoordView(this.floatingState.leftScrollNavi, layoutParams)
                    }
                    if (floatingState.rightScrollNavi == null) {
                        val rightScrollNavi = ScrollNavi(this)
                        floatingState.rightScrollNavi = rightScrollNavi
                        rightScrollNavi.setup(tabsState.layoutRtl, false)
                        floatingState.rightScrollNavi?.setVisibility(View.INVISIBLE)
                        val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MainApp.dp80, ViewGroup.LayoutParams.MATCH_PARENT)
                        layoutParams.gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                        floatingState.overlays?.addCoordView(floatingState.rightScrollNavi, layoutParams)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("PageButtons.addScrollNavis", e)
                }
            }

        }
    }

    fun setRssLoading(loading: kotlin.Boolean) {
        with(wa) {
            val webFltView = floatingState.rssButton ?: return
            webFltView.setLoad(loading)
            if (loading && ZtwoSettings.newsUse.value && rssButtonAllowed()) {
                floatingState.rssButton?.applyHideBlocked(true)
            } else {
                floatingState.rssButton?.applyHideBlocked(false)
            }

        }
    }

    fun placeUpButton() {
        with(wa) {
            var anchorGravity: Int = 0
            var rightMargin: Int = 0
            if (webCoord != null) {
                val upPos = ZoneSettings.showUpPos.value
                var leftMargin = 0
                if (upPos == 1) {
                    anchorGravity = 51
                    leftMargin = MainApp.dp4
                    rightMargin = 0
                } else if (upPos == 2) {
                    anchorGravity = 49
                    rightMargin = 0
                } else {
                    if (upPos != 3) {
                        return
                    }
                    rightMargin = MainApp.dp4
                    anchorGravity = 53
                }
                this.floatingState.upButton?.let { webUpView ->
                    val layoutParams = floatingState.overlays?.params(webUpView)
                    if (layoutParams != null) {
                        if (layoutParams.anchorGravity == anchorGravity && layoutParams.gravity == anchorGravity && layoutParams.leftMargin == leftMargin && layoutParams.rightMargin == rightMargin) {
                            return
                        }
                        layoutParams.anchorGravity = anchorGravity
                        layoutParams.gravity = anchorGravity
                        layoutParams.leftMargin = leftMargin
                        layoutParams.rightMargin = rightMargin
                        floatingState.overlays?.relayout(webUpView)
                        return
                    }
                    return
                }
                val dp48Px = MainApp.dp48
                // Anchored to the bottom bar, in the Compose overlay stack
                val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(dp48Px, dp48Px)
                layoutParams.anchor = ch.opumlabs.opumbrowser.ui.browser.OverlayParams.BOTTOM_BAR
                layoutParams.bottomMargin = MainApp.dp8
                layoutParams.anchorGravity = anchorGravity
                layoutParams.gravity = anchorGravity
                layoutParams.leftMargin = leftMargin
                layoutParams.rightMargin = rightMargin
                try {
                    val upButton = WebUpView(this)
                    this.floatingState.upButton = upButton
                    upButton.setVisibility(View.GONE)
                    upButton.setBgColors(onStartPage)
                    val wvaUpButtonListener = this.pageButtons.upButtonListener()
                    upButton.longPressEnabled = true
                    upButton.listener = wvaUpButtonListener
                    webCoord?.setMoveListener(this.pageButtons.upButtonPosition())
                    floatingState.overlays?.addCoordView(upButton, layoutParams)
                } catch (e: Exception) {
                    AppLog.skipped("PageButtons.placeUpButton", e)
                }
            }

        }
    }

    fun addZoomButton() {
        with(wa) {
            if (floatingState.zoomButton != null || pageState.webBody == null) {
                return
            }
            try {
                val webFltView = WebFltView(this, 4)
                floatingState.zoomButton = webFltView
                webFltView.refreshColors()
                floatingState.zoomButton?.setVisibility(View.GONE)
                floatingState.zoomButton?.setFltListener(zoomButtonListener(this))
                val webBody = pageState.webBody
                val zoomButton = floatingState.zoomButton
                val width = MainApp.dp48
                floatingState.overlays?.addView(zoomButton, width, width)
            } catch (e: Exception) {
                AppLog.skipped("PageButtons.addZoomButton", e)
            }

        }
    }

    fun refreshButtonIcons(code: Int) {
        with(wa) {
            val themeColor = topBarColor()
            barsState.topBarView?.updateMoreIcon(code, ColorUtil.barTint(themeColor, onStartPage))
            barsState.bottomBarView?.updateMoreIcon(code, ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage))
            floatingState.userButton1?.refreshIconFor(code, true)
            floatingState.userButton2?.refreshIconFor(code, true)
            floatingState.userButton3?.refreshIconFor(code, true)

        }
    }

    fun showUserButtons(visible: kotlin.Boolean) {
        with(wa) {
            if (!visible || quickState.editingAddress || barsState.keyboardOpen || videoFrame != null || SyncSettings.splash.value) {
                floatingState.userButton1?.hide(false)
                floatingState.userButton2?.hide(false)
                floatingState.userButton3?.let { userButton3 ->
                    userButton3.hide(false)
                    return
                }
                return
            }
            floatingState.userButton1?.show(false)
            floatingState.userButton2?.show(false)
            floatingState.userButton3?.show(false)

        }
    }

    fun updateRssButton(visible: kotlin.Boolean) {
        with(wa) {
            if (floatingState.rssButton == null || currentPage == null) {
                return
            }
            if ((visible == true) && ZtwoSettings.newsUse.value && rssButtonAllowed()) {
                floatingState.rssButton?.show(false)
            } else {
                floatingState.rssButton?.hide(false)
            }

        }
    }

    @android.annotation.SuppressLint("RtlHardcoded") // the physical side the user picked, or a screen edge: not mirrored for right-to-left
    fun updateScrollBar() {
        with(wa) {
            val scrollBar = this.floatingState.scrollBar ?: return
            if (ZoneSettings.scrollPos.value != 0) {
                scrollBar.setVisibility(View.INVISIBLE)
            } else {
                scrollBar.setVisibility(View.GONE)
            }
            currentPage?.setScrollPos(ZoneSettings.scrollPos.value)
            val scrollBarSide = this.floatingState.scrollBarSide
            val scrollPos = ZoneSettings.scrollPos.value
            if (scrollBarSide != scrollPos) {
                this.floatingState.scrollBarSide = scrollPos
                if (scrollPos == 0) return
                val layoutParams = floatingState.overlays?.params(this.floatingState.scrollBar) ?: return
                if (this.floatingState.scrollBarSide == 1) {
                    layoutParams.gravity = Gravity.LEFT
                    this.floatingState.scrollBar?.setPosLeft(true)
                } else {
                    layoutParams.gravity = Gravity.RIGHT
                    this.floatingState.scrollBar?.setPosLeft(false)
                }
                floatingState.overlays?.relayout(this.floatingState.scrollBar)
            }

        }
    }

    fun updateTranslateButton(visible: kotlin.Boolean) {
        with(wa) {
            if (floatingState.translateButton == null || currentPage == null || pageState.webBody == null) {
                return
            }
            if ((visible == true)) {
                if ((if (!isTranslateActive()) false else AlbumSettings.transPage.value && !AlbumSettings.transHide.value) && !isInputBusy() && !SyncSettings.splash.value) {
                    floatingState.translateButton?.show(false)
                    return
                }
            }
            floatingState.translateButton?.hide(false)

        }
    }

    fun updateZoomButton(visible: kotlin.Boolean) {
        with(wa) {
            if (floatingState.zoomButton == null) {
                return
            }
            if (!visible || !ZtriSettings.zoomIcon.value || isInputBusy() || SyncSettings.splash.value) {
                floatingState.zoomButton?.hide(false)
            } else {
                floatingState.zoomButton?.show(false)
            }

        }
    }

    fun closeFloatingPopupMenu() {
        with(wa) {
            if (floatingState.popupMenu != null) {
                popupMenu = null
                holdQuickMenuReopen()
                floatingState.popupMenu?.dismissNow()
                floatingState.popupMenu = null
            }

        }
    }

    fun resetScrollNavis(keep: kotlin.Boolean, animate: kotlin.Boolean) {
        with(wa) {
            if (gestureState.gestureMode != 0 || currentPage == null) {
                return
            }
            resetGestureState(true, false)
            if (!keep) {
                this.floatingState.leftScrollNavi?.hide()
                floatingState.rightScrollNavi?.let { rightScrollNavi ->
                    rightScrollNavi.hide()
                    return
                }
                return
            }
            val layoutRtl = tabsState.layoutRtl
            val leftScrollNavi = this.floatingState.leftScrollNavi
            if (layoutRtl) {
                if ((animate == true)) {
                    leftScrollNavi?.hide()
                    floatingState.rightScrollNavi?.let { rightScrollNavi ->
                        rightScrollNavi.hide()
                        return
                    }
                    return
                }
                leftScrollNavi?.hide()
                floatingState.rightScrollNavi?.let { rightScrollNavi ->
                    rightScrollNavi.hide()
                    return
                }
                return
            }
            if ((animate == true)) {
                leftScrollNavi?.hide()
                floatingState.rightScrollNavi?.let { rightScrollNavi ->
                    rightScrollNavi.hide()
                    return
                }
                return
            }
            leftScrollNavi?.hide()
            floatingState.rightScrollNavi?.hide()

        }
    }

    fun hasFloatingButtons(): kotlin.Boolean {
        with(wa) {
            val mode = if (floatingState.floatingShown || barsState.keyboardOpen) 0 else gestureState.gestureZone
            if (floatingState.floatingShown || barsState.keyboardOpen || mode == 1 || mode == 2) {
                return false
            }
            return !(floatingState.imageButton == null && floatingState.userButton1 == null && floatingState.userButton2 == null && floatingState.userButton3 == null && floatingState.rssButton == null && floatingState.translateButton == null && floatingState.zoomButton == null)

        }
    }

    fun addUserButton(slot: Int) {
        with(wa) {
            val index: Int
            val webFltView: WebFltView?
            if (slot == 7) {
                index = FloatSettings.flt2Icon.value
            } else {
                index = if (slot == 8) FloatSettings.flt3Icon.value else FloatSettings.flt1Icon.value
            }
            if (index >= 0 && index < ch.opumlabs.opumbrowser.main.MainConst.mainMenuNames.size && index != 0) {
                if (slot == 7) {
                    webFltView = floatingState.userButton2
                } else {
                    webFltView = if (slot == 8) floatingState.userButton3 else floatingState.userButton1
                }
                if (webFltView != null || pageState.webBody == null) {
                    return
                }
                try {
                    val newButton = WebFltView(this, slot)
                    newButton.refreshColors()
                    newButton.setFltListener(this.pageButtons.floatGroupListener())
                    val webBody = pageState.webBody
                    val width = MainApp.dp48
                    floatingState.overlays?.addView(newButton, width, width)
                    if (slot == 7) {
                        floatingState.userButton2 = newButton
                        return
                    } else if (slot == 8) {
                        floatingState.userButton3 = newButton
                        return
                    } else {
                        floatingState.userButton1 = newButton
                        return
                    }
                } catch (_: Exception) {
                    return
                }
            }
            if (slot == 7) {
                floatingState.userButton2?.let { userButton2 ->
                    userButton2.release()
                    val webBody = pageState.webBody
                    if (webBody != null) {
                        floatingState.overlays?.removeView(floatingState.userButton2)
                    }
                    floatingState.userButton2 = null
                    return
                }
                return
            }
            if (slot == 8) {
                floatingState.userButton3?.let { userButton3 ->
                    userButton3.release()
                    val webBody = pageState.webBody
                    if (webBody != null) {
                        floatingState.overlays?.removeView(floatingState.userButton3)
                    }
                    floatingState.userButton3 = null
                    return
                }
                return
            }
            val userButton1 = floatingState.userButton1 ?: return
            userButton1.release()
            pageState.webBody?.let { webBody ->
                floatingState.overlays?.removeView(floatingState.userButton1)
            }
            floatingState.userButton1 = null

        }
    }

    fun addGestureHint() {
        with(wa) {
            if (floatingState.gestureHint != null || webCoord == null) {
                return
            }
            val gestureHint = MyGesNoti(this)
            floatingState.gestureHint = gestureHint
            gestureHint.setVisibility(View.GONE)
            val dp64Px = MainApp.dp64
            val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(dp64Px, dp64Px)
            layoutParams.gravity = Gravity.CENTER
            floatingState.overlays?.addCoordView(floatingState.gestureHint, layoutParams)

        }
    }

    fun dismissHints(): kotlin.Boolean {
        with(wa) {
            if ((gestureState.touchDownEdge != 0 && BrowserSettings.showNavi.value) || quickState.editingAddress) {
                return true
            }
            val webMoveText = floatingState.moveHint
            if (webMoveText != null && webMoveText.shown) {
                if (webMoveText.touching) {
                    return true
                }
                webMoveText.hideSoon()
            }
            val webAreaText = longPressState.linkTitlePill
            if (webAreaText != null && webAreaText.shown) {
                if (webAreaText.touching) {
                    return true
                }
                webAreaText.hideSoon()
            }
            val webAreaMenu = areaState.areaMenu
            if (webAreaMenu != null && webAreaMenu.shown) {
                if (webAreaMenu.touching) {
                    return true
                }
                webAreaMenu.hideSoon()
            }
            val webAreaView = areaState.areaToolbar
            if (webAreaView != null && webAreaView.touched) {
                return true
            }
            val tabUndoSnackbar = tabsState.tabUndoSnackbar
            if (tabUndoSnackbar != null && tabUndoSnackbar.hintShown) {
                return true
            }
            val popupBlockSnackbar = dialogsState.popupBlockSnackbar
            if (popupBlockSnackbar != null && popupBlockSnackbar.hintShown) {
                return true
            }
            val appBlockSnackbar = barsState.appBlockSnackbar
            if (appBlockSnackbar != null && appBlockSnackbar.hintShown) {
                return true
            }
            val snackbar = this.dialogsState.snackbar
            if ((snackbar != null && snackbar.hintShown)) return true
            val page = currentPage ?: return true
            if (page.startEditing() || quickState.favourites != null) return true
            val webFltView = floatingState.lockButton
            if (webFltView != null && webFltView.touching) {
                return true
            }
            val webTtsView = speechState.ttsButton
            if (webTtsView != null && webTtsView.touching) {
                return true
            }
            val webUpView = floatingState.upButton
            if ((webUpView != null && webUpView.touching) || floatingState.upButtonHidden) {
                return true
            }
            val webDownView = floatingState.imageButton
            if (webDownView != null && webDownView.touching) {
                return true
            }
            if (floatingState.stick?.touching == true) return true
            val userButton1 = floatingState.userButton1
            if (userButton1 != null && userButton1.touching) {
                return true
            }
            val userButton2 = floatingState.userButton2
            if (userButton2 != null && userButton2.touching) {
                return true
            }
            val userButton3 = floatingState.userButton3
            if (userButton3 != null && userButton3.touching) {
                return true
            }
            val rssButton = floatingState.rssButton
            if (rssButton != null && rssButton.touching) {
                return true
            }
            val translateButton = floatingState.translateButton
            if (translateButton != null && translateButton.touching) {
                return true
            }
            val zoomButton = floatingState.zoomButton
            if (zoomButton != null && zoomButton.touching) {
                return true
            }
            val dialogViewRead = dialogsState.viewReadDialog
            return dialogViewRead != null && dialogViewRead.hintTouch

        }
    }

    fun resetHintTouch() {
        with(wa) {
            floatingState.moveHint?.touching = false
            longPressState.linkTitlePill?.touching = false
            areaState.areaMenu?.touching = false
            areaState.areaToolbar?.touched = false
            tabsState.tabUndoSnackbar?.hintShown = false
            dialogsState.popupBlockSnackbar?.hintShown = false
            barsState.appBlockSnackbar?.hintShown = false
            dialogsState.snackbar?.hintShown = false
            floatingState.lockButton?.touching = false
            speechState.ttsButton?.touching = false
            floatingState.upButton?.touching = false
            floatingState.imageButton?.touching = false
            floatingState.stick?.touching = false
            floatingState.userButton1?.touching = false
            floatingState.userButton2?.touching = false
            floatingState.userButton3?.touching = false
            floatingState.rssButton?.touching = false
            floatingState.translateButton?.touching = false
            floatingState.zoomButton?.touching = false
            dialogsState.viewReadDialog?.hintTouch = false

        }
    }

    fun onRefreshButton() {
        with(wa) {
            if (currentPage != null) {
                reloadPage()
                if (currentPage?.url.isNullOrEmpty()) {
                    updatePageProgress(100)
                }
                // the start page's news load again on a reload (StartPageHost.reloadNow): they are no longer stopped
                // here right after, which threw away the load the reload had just started (2026-12-04)
            }

        }
    }

    fun upButtonListener(): UpViewListener {
        val webViewActivity = wa
        return object : UpViewListener {
            override fun onTap() {
                webViewActivity.pageScroll(true, true)
            }

            override fun onHold() {
                var iconColor: Int = 0
                var arrowIcon: Int = 0
                val fillColor: Int
                val shiftBase: Int
                val webCoord = webViewActivity.webCoord ?: return
                val webUpView = webViewActivity.floatingState.upButton
                val onStartPage = webViewActivity.onStartPage
                var upButtonHidden = false
                if (webUpView != null) {
                    val darkPage = ColorUtil.isDarkPage(onStartPage)
                    val alpha = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(EditorSettings.upAlpha.value, ch.opumlabs.opumbrowser.pref.ButtonTint.UP_BASE)
                    if (darkPage) {
                        fillColor = withAlpha(0xFF000000.toInt(), alpha)
                        arrowIcon = AppR.drawable.outline_arrow_upward_dark_24
                        iconColor = 0xC0757575.toInt()
                    } else {
                        fillColor = withAlpha(-1, alpha)
                        arrowIcon = AppR.drawable.outline_arrow_upward_black_24
                        iconColor = 0x80757575.toInt()
                    }
                    val drawable = loadDrawable(webCoord.context, arrowIcon)
                    webCoord.iconDrawable = drawable
                    if (drawable != null) {
                        val paint = Paint()
                        webCoord.iconFill = paint
                        paint.setAntiAlias(true)
                        webCoord.iconFill?.style = Paint.Style.FILL
                        webCoord.iconFill?.setColor(fillColor)
                        val iconStroke = Paint()
                        webCoord.iconStroke = iconStroke
                        iconStroke.setAntiAlias(true)
                        webCoord.iconStroke?.style = Paint.Style.STROKE
                        webCoord.iconStroke?.strokeWidth = MainApp.dp1.toFloat()
                        webCoord.iconStroke?.setColor(iconColor)
                        webCoord.areaWidth = webCoord.width
                        webCoord.areaHeight = webCoord.height
                        val iconWidth = MainApp.dp48
                        webCoord.iconWidth = iconWidth
                        webCoord.iconHeight = iconWidth
                        webCoord.iconHalf = iconWidth / 2
                        webCoord.iconRadius = MainApp.dp16
                        val upPos = ZoneSettings.showUpPos.value
                        if (upPos == 1) {
                            shiftBase = MainApp.dp4
                        } else {
                            val freeWidth = webCoord.areaWidth - iconWidth
                            shiftBase = if (upPos == 3) freeWidth - MainApp.dp4 else Math.round(freeWidth / 2.0f)
                        }
                        val dragOffsetY = (webCoord.areaHeight - webCoord.iconHeight) - MainApp.dp4
                        webCoord.iconShiftX = (webUpView.x.toInt()) - shiftBase
                        webCoord.iconShiftY = (webUpView.y.toInt()) - dragOffsetY
                        webCoord.dragOffsetX = shiftBase - webCoord.touchX
                        webCoord.dragOffsetY = dragOffsetY - webCoord.touchY
                        webCoord.moveIcon(shiftBase, dragOffsetY)
                        upButtonHidden = true
                    }
                }
                webViewActivity.floatingState.upButtonHidden = upButtonHidden
            }
        }
    }

    fun upButtonPosition(): DialogSeekListener {
        val webViewActivity = wa
        return object : DialogSeekListener {
            override fun onValue(newValue: Int) {
                webViewActivity.floatingState.upButtonHidden = false
                if (webViewActivity.floatingState.upButton == null) {
                    return
                }
                if (ZoneSettings.showUpPos.value != newValue) {
                    ZoneSettings.edit(webViewActivity.appContext) { set(ZoneSettings.showUpPos, newValue) }
                    webViewActivity.pageButtons.placeUpButton()
                    webViewActivity.pageButtons.applyUpButtonPos()
                }
                webViewActivity.pageButtons.showUpButton()
            }
        }
    }

    fun scrollStopped() {
        val webViewActivity = wa
        if (webViewActivity.currentPage != null) {
            val scrollBar: MyScrollBar? = if (ZoneSettings.scrollPos.value != 0) webViewActivity.floatingState.scrollBar else null
            if (ZoneSettings.scrollPos.value != 0 && scrollBar != null) {
                scrollBar.updatePos(0, 0)
            }
            webViewActivity.pageButtons.updateTransFloatButton(true)
            webViewActivity.pageButtons.updateUpButton(true)
        }
        webViewActivity.pageState.scrollStopPending = false
    }

    fun updateTransFloat(urlChanged: Boolean = false) {
        val webViewActivity = wa
        val translateActive = if (!webViewActivity.isTranslateActive()) false else AlbumSettings.transPage.value && !AlbumSettings.transHide.value
        val webFltView = webViewActivity.floatingState.translateButton
        if (translateActive) {
            if (webFltView == null && webViewActivity.pageState.webBody != null) {
                try {
                    val translateButton = WebFltView(webViewActivity, 3)
                    webViewActivity.floatingState.translateButton = translateButton
                    translateButton.refreshColors()
                    webViewActivity.floatingState.translateButton?.setVisibility(View.GONE)
                    webViewActivity.floatingState.translateButton?.setFltListener(transFloatListener(webViewActivity))
                    val webBody = webViewActivity.pageState.webBody
                    val translateButtonNow = webViewActivity.floatingState.translateButton
                    val width = MainApp.dp48
                    wa.floatingState.overlays?.addView(translateButtonNow, width, width)
                } catch (e: Exception) {
                    AppLog.skipped("PageButtons.updateTransFloat", e)
                }
            }
            webViewActivity.pageButtons.updateTranslateButton(true)
        } else if (urlChanged || AlbumSettings.transHide.value) {
            // a new page, or the button was just hidden in the settings
            val webBody: MyWebBody? = if (webFltView != null) webViewActivity.pageState.webBody else null
            if (webFltView != null && webBody != null) {
                if (!AlbumSettings.transPage.value || AlbumSettings.transHide.value || AlbumSettings.transMode.value == 0) {
                    webBody.post { webViewActivity.pageButtons.removeTransFloat() }
                } else {
                    webFltView.hide(false)
                }
            }
        } else if (webFltView != null) {
            webFltView.hide(false)
        }
        webViewActivity.webCoord?.post { addTransFloat(webViewActivity, updateTransFloatFlag = urlChanged) }
    }

    fun removeTransFloat() {
        val webViewActivity = wa
        val webFltView = webViewActivity.floatingState.translateButton ?: return
        webFltView.release()
        webViewActivity.pageState.webBody?.let { webBody ->
            webViewActivity.floatingState.overlays?.removeView(webViewActivity.floatingState.translateButton)
        }
        webViewActivity.floatingState.translateButton = null
    }

    fun removeListFloat() {
        val webViewActivity = wa
        val webFltView = webViewActivity.floatingState.lockButton ?: return
        webFltView.release()
        webViewActivity.pageState.webBody?.let { webBody ->
            webViewActivity.floatingState.overlays?.removeView(webViewActivity.floatingState.lockButton)
        }
        webViewActivity.floatingState.lockButton = null
    }

    fun listFloatPopup(): MyPopupListener {
        val webViewActivity = wa
        return object : MyPopupListener {
            override fun onClose() {
                webViewActivity.closeLockMenu()
            }

            override fun onItem(view: View?, id: Int): Boolean {
                val logins = if (webViewActivity.floatingState.lockButton != null) webViewActivity.securityState.siteLockList else null
                val index = if (webViewActivity.floatingState.lockButton != null && !logins.isNullOrEmpty()) (id / 2) else 0
                val childItem: ChildItem? = if (webViewActivity.floatingState.lockButton != null && !logins.isNullOrEmpty() && index < logins.size) logins[index] else null
                if (webViewActivity.floatingState.lockButton != null && !logins.isNullOrEmpty() && index < logins.size && childItem != null) {
                    // the account: fill this login into the page; the key below it: copy its password
                    if (id % 2 == 0) {
                        webViewActivity.closeLockMenu()
                        webViewActivity.fillLogin(childItem.url, childItem.subText)
                        return true
                    }
                    ch.opumlabs.opumbrowser.main.SecretClip.copyPassword(webViewActivity, childItem.subText)
                }
                return true
            }
        }
    }

    fun zoomButtonChanged(): ChangedListener {
        val webViewActivity = wa
        return object : ChangedListener {
            override fun onChanged() {
                if (webViewActivity.currentPage != null) {
                    if (ZtriSettings.zoomIcon.value) {
                        webViewActivity.pageButtons.addZoomButton()
                        webViewActivity.floatingState.zoomButton?.refreshColors()
                        webViewActivity.pageButtons.updateZoomButton(true)
                        return
                    }
                    webViewActivity.floatingState.zoomButton?.let { webFltView ->
                        webFltView.release()
                        val webBody = webViewActivity.pageState.webBody
                        if (webBody != null) {
                            webViewActivity.floatingState.overlays?.removeView(webViewActivity.floatingState.zoomButton)
                        }
                        webViewActivity.floatingState.zoomButton = null
                    }
                }
            }
        }
    }

    fun floatGroupListener(): FltViewListener {
        val webViewActivity = wa
        return object : FltViewListener {
            override fun onTap(view: View?, button: Int) {
                webViewActivity.floatingState.userButton1?.show(false)
                webViewActivity.floatingState.userButton2?.show(false)
                webViewActivity.floatingState.userButton3?.show(false)
                webViewActivity.runMenuItem(view, button)
            }

            override fun onGone() {
                webViewActivity.hideMoveHint()
            }

            override fun onLongPress(view: View?) {
                webViewActivity.showMoveHint(view)
            }
        }
    }

    fun addFullscreenButton(): Runnable {
        val webViewActivity = wa
        fun fullscreenButtonListener(): FltViewListener {
            fun openLoadDialog() {
                webViewActivity.openLoadDialog(webViewActivity.pageState.fullscreenButtonMode)
            }
            return object : FltViewListener {
                override fun onTap(view: View?, button: Int) {
                    val webBody = webViewActivity.pageState.webBody ?: return
                    webBody.post { openLoadDialog() }
                }

                override fun onGone() {
                    webViewActivity.hideMoveHint()
                }

                override fun onLongPress(view: View?) {
                    webViewActivity.showMoveHint(view)
                }
            }
        }
        return Runnable {
            if (webViewActivity.floatingState.fullscreenButton != null || webViewActivity.pageState.webBody == null) {
                return@Runnable
            }
            try {
                val webFltView = WebFltView(webViewActivity, 5)
                webViewActivity.floatingState.fullscreenButton = webFltView
                webFltView.refreshColors()
                webViewActivity.floatingState.fullscreenButton?.applyHideBlocked(true)
                webViewActivity.floatingState.fullscreenButton?.setFltListener(fullscreenButtonListener())
                val webBody = webViewActivity.pageState.webBody
                val fullscreenButton = webViewActivity.floatingState.fullscreenButton
                val width = MainApp.dp48
                webViewActivity.floatingState.overlays?.addView(fullscreenButton, width, width)
            } catch (e: Exception) {
                AppLog.skipped("PageButtons.onLongPress", e)
            }
        }
    }

    fun removeFullscreenButton() {
        val webViewActivity = wa
        val webFltView = webViewActivity.floatingState.fullscreenButton ?: return
        webFltView.release()
        webViewActivity.pageState.webBody?.let { webBody ->
            webViewActivity.floatingState.overlays?.removeView(webViewActivity.floatingState.fullscreenButton)
        }
        webViewActivity.floatingState.fullscreenButton = null
    }

    fun removeNewsFloat() {
        val webViewActivity = wa
        val webFltView = webViewActivity.floatingState.rssButton ?: return
        webFltView.release()
        webViewActivity.pageState.webBody?.let { webBody ->
            webViewActivity.floatingState.overlays?.removeView(webViewActivity.floatingState.rssButton)
        }
        webViewActivity.floatingState.rssButton = null
    }

    fun showFloatingButtons() {
        val webViewActivity = wa
        val scrollBar = webViewActivity.floatingState.scrollBar
        if (scrollBar == null || !scrollBar.dragging) {
            webViewActivity.pageButtons.updateImageButton(true)
            webViewActivity.pageButtons.showUserButtons(true)
            webViewActivity.pageButtons.updateRssButton(true)
            webViewActivity.pageButtons.updateTranslateButton(true)
            webViewActivity.pageButtons.updateZoomButton(true)
        } else {
            webViewActivity.pageButtons.hideAllButtons()
        }
        webViewActivity.floatingState.floatingShown = false
    }

    fun refreshFloatingButtons() {
        val webViewActivity = wa
        val scrollBar = webViewActivity.floatingState.scrollBar
        if (scrollBar == null || !scrollBar.dragging) {
            webViewActivity.pageButtons.hideAllButtons()
        } else {
            webViewActivity.pageButtons.updateImageButton(true)
            webViewActivity.pageButtons.showUserButtons(true)
            webViewActivity.pageButtons.updateRssButton(true)
            webViewActivity.pageButtons.updateTranslateButton(true)
            webViewActivity.pageButtons.updateZoomButton(true)
        }
        webViewActivity.floatingState.floatingShown = false
    }

    /**
     * Shows or hides the video button: on a YouTube watch page always (its YouTube actions), elsewhere when the page has
     * a video. (Until 2026-11-26 YouTube had a button of its own.)
     */
    fun updateImageButton(visible: kotlin.Boolean) {
        with(wa) {
            val youTube = pageState.onYouTube
            val page: WebNestView? = currentPage
            if (!visible || isInputBusy() || (youTube && !videoState.isVideoPage) || SyncSettings.splash.value || page == null) {
                floatingState.imageButton?.hide(false)
                pageBars.showDownIcons(false)
                pageBars.setDownIconAlert(false)
                return
            }
            val noVideo = !youTube && page.media.downVideo.isNullOrEmpty()
            val webDownView = floatingState.imageButton
            if (noVideo) {
                webDownView?.hide(false)
                pageBars.showDownIcons(false)
                pageBars.setDownIconAlert(false)
                return
            }
            if (webDownView != null) {
                if (ZoneSettings.downPos.value == 3) {
                    webDownView.showNow()
                } else {
                    webDownView.hide(false)
                }
            }
            pageBars.showDownIcons(true)
            pageBars.setDownIconAlert(true)

        }
    }

    fun updateTransFloatButton(visible: kotlin.Boolean) {
        with(wa) {
            if (translateState.transFloatButton == null) {
                return
            }
            if ((visible == true)) {
                if ((if (isTranslateActive() && translateState.transState == TranslateState.DETECTED) translateState.transReady else false) && !quickState.editingAddress && !barsState.keyboardOpen && tabsState.tabUndoSnackbar == null && dialogsState.popupBlockSnackbar == null && barsState.appBlockSnackbar == null && dialogsState.snackbar == null && !SyncSettings.splash.value) {
                    translateState.transFloatButton?.setVisibility(View.VISIBLE)
                    return
                }
            }
            translateState.transFloatButton?.setVisibility(View.GONE)

        }
    }

    fun updateUpButton(visible: kotlin.Boolean) {
        with(wa) {
            val webUpView = floatingState.upButton
            if (webUpView == null) return
            val page = currentPage ?: return
            if (!visible || ZoneSettings.showUpPos.value == 0 || floatingState.upButtonHidden || quickState.editingAddress || barsState.keyboardOpen || tabsState.tabUndoSnackbar != null || dialogsState.popupBlockSnackbar != null || barsState.appBlockSnackbar != null || dialogsState.snackbar != null || SyncSettings.splash.value) {
                webUpView.hide()
                return
            }
            if (if (!onStartPage) page.scrollY <= (pageState.webBody ?: return).rectBottom else page.startHost?.model?.farDown != true) {
                floatingState.upButton?.hide()
            } else {
                showUpButton()
            }

        }
    }

    fun applyUpButtonPos() {
        with(wa) {
            val view = translateState.transFloatButton
            val layoutParams = floatingState.overlays?.params(view)
            if (view == null || layoutParams == null) {
                return
            }
            val anchorGravity = if (ZoneSettings.showUpPos.value == 3) 51 else 53
            if (layoutParams.anchorGravity == anchorGravity && layoutParams.gravity == anchorGravity) {
                return
            }
            layoutParams.anchorGravity = anchorGravity
            layoutParams.gravity = anchorGravity
            floatingState.overlays?.relayout(view)

        }
    }
}
