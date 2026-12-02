package ch.opumlabs.opumbrowser.web

import android.net.Uri
import android.os.Handler
import android.view.View
import android.webkit.JsResult
import android.webkit.WebView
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
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem
import ch.opumlabs.opumbrowser.dialog.DialogMenuList
import ch.opumlabs.opumbrowser.dialog.DialogMenuMain
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg
import ch.opumlabs.opumbrowser.dialog.DialogSetUrl
import ch.opumlabs.opumbrowser.dialog.DialogWebCerti
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasTopTitle
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntList
import ch.opumlabs.opumbrowser.main.UrlUtil.stripWww
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.Exception

/** Closing the browser's menus and small dialogs, the address dialog, the JS alert and the bar item click. */

fun WebViewActivity.closeJsMessageDialog() {
    tabsState.jsResult?.let { jsResult ->
        jsResult.cancel()
        tabsState.jsResult = null
    }
    val dialogSetMsg = dialogsState.jsMessageDialog ?: return
    dialogSetMsg.dismiss()
    dialogsState.jsMessageDialog = null
}

fun WebViewActivity.showSetUrlDialog(isLink: kotlin.Boolean) {
    val cookieLabel: String?
    var found: kotlin.Boolean
    if (currentPage == null || isClosing || isAnyDialogOpen()) {
        return
    }
    closeSetUrlDialog()
    val page: WebNestView? = currentPage
    if ((isLink == true) || page == null) {
        cookieLabel = null
        found = false
    } else {
        val url = page.url
        if (url.isNullOrEmpty() || "file:///android_asset/shortcut.html" == url || "about:blank" == url) {
            cookieLabel = null
        } else {
            cookieLabel = getString(AppR.string.delete_cookie) + " (" + stripWww(pageState.pageHost) + ")"
            if (url.startsWith("https://")) {
                found = true
            }
        }
        found = false
    }
    val menuLabel = cookieLabel
    val dialogTheme = if (isLandscapeScreen()) 0 else AppR.style.DialogExpandTheme
    val dialogSetUrl = DialogSetUrl(this, dialogTheme, isLink, menuLabel, found, setUrlMenuListener(this, isLink))
    tabsState.setUrlDialog = dialogSetUrl
    dialogSetUrl.setOnDismissListener(setUrlDialogDismissed(this))
}

fun WebViewActivity.showTabGroupDeleteDialog(index: Int) {
    if (isClosing || isAnyDialogOpen()) {
        return
    }
    closeTabGroupDeleteDialog()
    val tab = tabItemAt(index)
    if (tab == null || tab.groupId == 0L) {
        return
    }
    closeSnackbar(false)
    val dialogDeleteItem = DialogDeleteItem(this, tabGroupDeleteListener(this, showTabGroupDeleteDialogTabItem = tab, index = index, groupId = tab.groupId))
    dialogsState.tabGroupDeleteDialog = dialogDeleteItem
    dialogDeleteItem.setOnDismissListener(this.pageTabs.tabListDialogDismiss())
}

fun WebViewActivity.closeLoadImgDialog() {
    val dialogLoadImg = dialogsState.loadImgDialog ?: return
    dialogLoadImg.dismiss()
    dialogsState.loadImgDialog = null
}

fun WebViewActivity.closePopupMenuDialog() {
    val dialogPopupMenu = dialogsState.popupMenuDialog ?: return
    dialogPopupMenu.dismiss()
    dialogsState.popupMenuDialog = null
}

fun WebViewActivity.closePreImageDialog() {
    dialogsState.preImageDialog?.let { dialogPreImage ->
        dialogPreImage.dismiss()
        dialogsState.preImageDialog = null
    }
    pageState.linkActionUrl = null
}

fun WebViewActivity.onBarItemClick(myBarView: MyBarView?, view: View?, itemId: Int) {
    if (gestureState.gestureDirection != 0 || myBarView == null) {
        return
    }
    if (itemId == 1001) {
        translateBar.open(view)
        return
    }
    if (itemId == 1002) {
        showSiteSecurity()
        return
    }
    if (itemId == 35) {
        if (myBarView.iconLoading) {
            if (currentPage == null) {
                return
            }
            val canGoBackInFrame = tabsState.nextPageAnim && tabsState.currentFrame?.let { frame ->
                frame.pageValid?.canGoBack() == true || ((frame.pageItems?.size ?: 0) >= 2 && frame.currentPageIndex > 0)
            } == true
            if (canGoBackInFrame || tabsState.addTabAnim) {
                goBackFromBackKey(prevBackListener(this))
                return
            } else {
                updatePageProgress(currentPage?.progress ?: 0)
                currentPage?.stopLoading()
                return
            }
        }
        myBarView.setIconLoad(true)
    } else if (itemId == 51) {
        barsState.barItemView = view
    }
    runMenuItem(view, itemId)
}

fun WebViewActivity.closeQuickEditDialog() {
    val dialogQuickEdit = dialogsState.quickEditDialog ?: return
    dialogQuickEdit.dismiss()
    dialogsState.quickEditDialog = null
}

fun WebViewActivity.closeSetUrlDialog() {
    val dialogSetUrl = tabsState.setUrlDialog ?: return
    dialogSetUrl.dismiss()
    tabsState.setUrlDialog = null
}

fun WebViewActivity.closeDeleteItemDialog() {
    val dialogDeleteItem = dialogsState.deleteItemDialog ?: return
    dialogDeleteItem.dismiss()
    dialogsState.deleteItemDialog = null
}

fun WebViewActivity.refreshAfterPageChange() {
    val currentPage = this.currentPage
    if (currentPage != null && isDarkMode() && ((currentPage.shade.drawBackdrop || currentPage.shade.drawBackdropOnce) && currentPage.height - MainSettings.statusHeight.value <= currentPage.width)) {
        currentPage.uiHandler?.post(currentPage.shade.clearBackdropTask())
    }
    val webNestFrame = tabsState.currentFrame
    val handler: Handler? = if (webNestFrame != null && isDarkMode() && webNestFrame.keepVisible && webNestFrame.height - MainSettings.statusHeight.value <= webNestFrame.width) webNestFrame.uiHandler else null
    if (webNestFrame != null && isDarkMode() && webNestFrame.keepVisible && webNestFrame.height - MainSettings.statusHeight.value <= webNestFrame.width && handler != null) {
        handler.post(webNestFrame.shade.clearBackdropTask())
    }
    val page: WebNestView? = this.currentPage
    if (!onStartPage || page == null) return
    val quickView = page.quickPanel ?: return
    quickView.refreshPending = false
    if (quickView.refreshed) {
        quickView.refreshed = false
        quickView.notifyShown(false)
    }
}

/**
 * URL of the current tab (falling back to the last requested URL), normalized by the web view.
 * Returns null when there is none; with `notify` a toast says why.
 */
fun WebViewActivity.currentPageUrl(notify: kotlin.Boolean): String? {
    if (currentPage == null) {
        return null
    }
    var url = currentPage?.url
    if (url.isNullOrEmpty()) {
        url = pageState.pageUrl
        if (url.isNullOrEmpty()) {
            if ((notify == true)) {
                showToast(this, AppR.string.empty)
            }
            return null
        }
    }
    val normalized = currentPage?.displayUrl(url)
    if (!normalized.isNullOrEmpty()) {
        return normalized
    }
    if ((notify == true)) {
        showToast(this, AppR.string.invalid_url)
    }
    return null
}

fun WebViewActivity.closeEngineMenu() {
    if (dialogsState.engineMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.engineMenu?.dismissNow()
        dialogsState.engineMenu = null
    }
}

fun WebViewActivity.closePopupMenus() {
    closeAddressMenu()
    closeEngineMenu()
    pageButtons.closeFloatingPopupMenu()
    closeTabBarItemMenu()
    closeQuickSettingsMenu()
    closeSubMenu()
    closeTransCtrlMenu()
    closeLockMenu()
}

fun WebViewActivity.closeLockMenu() {
    if (dialogsState.lockMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.lockMenu?.dismissNow()
        dialogsState.lockMenu = null
    }
}

fun WebViewActivity.showJsAlert(message: String?, jsResult: JsResult?) {
    if (isClosing) {
        return
    }
    closeJsMessageDialog()
    tabsState.jsResult = jsResult
    val dialogSetMsg = DialogSetMsg(this, message, AppR.string.ok, JsMessageDialogApply(this))
    dialogsState.jsMessageDialog = dialogSetMsg
    dialogSetMsg.setOnCancelListener(jsMessageDialogCancelled(this))
    dialogsState.jsMessageDialog?.setOnDismissListener(jsMessageDialogDismissed(this))
}

fun WebViewActivity.holdQuickMenuReopen() {
    val handler = mainHandler ?: return
    dialogsState.quickMenuJustClosed = true
    handler.postDelayed(Runnable { holdQuickMenuReopen(this) }, 800L)
}

fun WebViewActivity.applyDarkMode(navBarColor: Int, darkPage: kotlin.Boolean, savedDarkWeb: kotlin.Boolean): kotlin.Boolean {
    if (currentPage == null) {
        return false
    }
    if (darkPage != ColorUtil.isDarkPage(onStartPage)) {
        refreshThemeColors()
    } else if (navBarColor != navBarColorNow()) {
        applyBodyColors(pageThemeColor(), navBarColorNow())
    }
    if (savedDarkWeb == AppState.darkWeb) {
        return false
    }
    val webNestFrame: WebNestFrame? = if (!tabsState.nextPageAnim && !tabsState.addTabAnim) tabsState.currentFrame else null
    if (!tabsState.nextPageAnim && !tabsState.addTabAnim && webNestFrame != null) {
        webNestFrame.setDarkMode(onStartPage)
    }
    currentPage?.setDarkWeb(AppState.darkWeb)
    floatingState.lockButton?.refreshAlpha(true)
    val webTtsView = speechState.ttsButton
    webTtsView?.refreshColors()
    floatingState.userButton1?.refreshTheme()
    floatingState.userButton2?.refreshTheme()
    floatingState.userButton3?.refreshTheme()
    floatingState.rssButton?.refreshAlpha(true)
    floatingState.translateButton?.refreshAlpha(true)
    floatingState.zoomButton?.refreshAlpha(true)
    return true
}

fun WebViewActivity.closeTabBarItemMenu() {
    if (dialogsState.tabBarItemMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.tabBarItemMenu?.dismissNow()
        dialogsState.tabBarItemMenu = null
    }
}

fun WebViewActivity.closeTransCtrlMenu() {
    if (dialogsState.transCtrlMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.transCtrlMenu?.dismissNow()
        dialogsState.transCtrlMenu = null
    }
}

fun WebViewActivity.closeAddressMenu() {
    if (dialogsState.addressMenu != null) {
        popupMenu = null
        holdQuickMenuReopen()
        dialogsState.addressMenu?.dismissNow()
        dialogsState.addressMenu = null
    }
}

fun WebViewActivity.showMainMenu(view: View?) {
    markMenuTipDue()
    if (tabsState.gestureDetector == null || isClosing || isAnyDialogOpen()) {
        return
    }
    if (MainSettings.menuType.value == 0 && dialogsState.mainMenuClosing) {
        return
    }
    closeMenuDialogs()
    if (currentPage != null) {
        dialogsState.mainMenuAnchor = view
        dialogsState.mainMenuActionDone = false
        dialogsState.mainMenuClosing = false
        val sheetMenu = MainSettings.menuType.value == 0 && barsState.bottomBarView?.hasMenu != true &&
            (barsState.topBarView?.hasMenu == true || !hasTopTitle())
        if (dialogsState.mainMenuItems == null) {
            dialogsState.mainMenuItems = TextFormat.parseIntList(MainSettings.menuItems.value)
        }
        if (dialogsState.mainMenuItems2 == null) {
            dialogsState.mainMenuItems2 = TextFormat.parseIntList(MainSettings.midItems.value)
        }
        val landscape = isLandscapeScreen()
        val blockedCount = if (BrowserSettings.adsBlock.value || BrowserSettings.popBlock.value != 0) (currentPage?.blocking?.blockedCount ?: 0) else 0
        var theme = AppR.style.DialogExpandTheme
        if (MainSettings.menuType.value == 0 || landscape) {
            theme = 0
        }
        val mainMenuActions = mainMenuActions(this)
        if (MainSettings.menuType.value == 0) {
            dialogsState.menuListDialog = DialogMenuList(
                this,
                appContext,
                pageState.webBody,
                dialogsState.mainMenuAnchor,
                dialogsState.mainMenuItems,
                dialogsState.mainMenuItems2,
                sheetMenu,
                tabsState.layoutRtl,
                blockedCount,
                mainMenuActions
            )
            return
        }
        ch.opumlabs.opumbrowser.ui.state.DesktopState.on = currentPage?.deskMode == true
        val dialogMenuMain = DialogMenuMain(
            this,
            theme,
            dialogsState.mainMenuItems,
            dialogsState.mainMenuItems2,
            landscape,
            tabsState.layoutRtl,
            blockedCount,
            mainMenuActions
        )
        dialogsState.menuMainDialog = dialogMenuMain
        dialogMenuMain.setOnDismissListener(menuDialogsDismissed(this))
    }
}

fun WebViewActivity.onAddressMenuItem(newValue: Int) {
    if (currentPage != null) {
        when (newValue) {
            0 -> {
                val currentUrl = currentPageUrl(false)
                if (currentUrl.isNullOrEmpty()) {
                    showToast(this, AppR.string.empty)
                    return
                } else {
                    copyTextToast(this, AppR.string.copied_clipboard, "Copied URL", currentUrl)
                    return
                }
            }

            1 -> {
                val currentUrl = currentPageUrl(false)
                if (currentUrl.isNullOrEmpty()) {
                    showToast(this, AppR.string.empty)
                    return
                } else {
                    openIntentUrl(currentUrl, currentPage?.title)
                    return
                }
            }

            2 -> {
                runInBackground(OnAddressMenuItemTask(this))
                return
            }

            3 -> {
                runInBackground(PasteAddressTask(this))
                return
            }

            4 -> {
                addTabPlain(null, currentPageUrl(false), true, null)
                return
            }

            5 -> {
                downloadLink(currentPageUrl(false))
                return
            }

            6 -> {
                // "Delete cookies (site)": the site's cookies and stored data.
                val pageUrl = pageState.pageUrl
                val host = try { android.net.Uri.parse(pageUrl ?: "").host } catch (_: Exception) { null }
                if (pageUrl == null || host.isNullOrEmpty()) {
                    return
                }
                val done = DeletedToast(this)
                if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DELETE_BROWSING_DATA)) {
                    try {
                        WebProfiles.webStorage()?.let { storage ->
                            androidx.webkit.WebStorageCompat.deleteBrowsingDataForSite(storage, host, { it.run() }, done)
                            return
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityDialogs.onAddressMenuItem", e)
                    }
                }
                // older WebView: expire the site's cookies one by one
                deleteSiteCookies(pageUrl, host)
                done.run()
                return
            }

            7 -> {
                if (isClosing || isAnyDialogOpen()) {
                    return
                }
                dialogsState.certDialog?.let { dialogWebCerti ->
                    dialogWebCerti.dismiss()
                    dialogsState.certDialog = null
                }
                val certDialog = DialogWebCerti(this, currentPage)
                dialogsState.certDialog = certDialog
                certDialog.setOnDismissListener(certDialogDismissed(this))
                return
            }

            else -> return
        }

    }
}

/** The menu tip waits for the first menu to close (see [showMainMenu]). */
internal var menuTipDue = false

/** A menu opens: when it closes, the menu tip may come (once ever). */
fun markMenuTipDue() { menuTipDue = true }

fun WebViewActivity.runMenuItem(view: View?, itemId: Int) {
    // a family opens its members (MenuCatalog.families), wherever it was placed
    ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.family(itemId)?.let { family ->
        closeMenuDialogs()
        ch.opumlabs.opumbrowser.ui.browser.ActionFamilySheet(this, family, onStartPage) { member -> runMenuItem(view, member) }
        return
    }
    dialogsState.menuItemCode = itemId
    dialogsState.menuItemView = view
    val webCoord = this.webCoord ?: return
    webCoord.post(mainMenuItemTask(this))
}

fun WebViewActivity.holdMenuReopen() {
    val handler = mainHandler ?: return
    dialogsState.menuJustClosed = true
    handler.postDelayed(Runnable { menuReopenRelease(this) }, 800L)
}
