package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.PrefSet.putBool
import ch.opumlabs.opumbrowser.pref.PrefSet.putInt
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.isSaving
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.FileNames.clipboardText
import ch.opumlabs.opumbrowser.main.MainUtil.notifyBookUpdate
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.idByPath
import ch.opumlabs.opumbrowser.main.UrlUtil.pageUrlOrNull
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyNightMode
import ch.opumlabs.opumbrowser.main.UrlUtil.stripWww
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.deleteById
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.content.Intent
import android.app.Activity
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import android.content.DialogInterface
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.dialog.DialogSeekBright
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg
import ch.opumlabs.opumbrowser.dialog.DialogTabEdit
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.dialog.DialogTabMenu
import ch.opumlabs.opumbrowser.dialog.DialogPopupMenu
import ch.opumlabs.opumbrowser.dialog.DialogSeekWebText
import ch.opumlabs.opumbrowser.dialog.DialogSetFull
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.dialog.DialogSetDark
import ch.opumlabs.opumbrowser.dialog.DialogSetUseTts
import ch.opumlabs.opumbrowser.dialog.DialogSetJava
import ch.opumlabs.opumbrowser.dialog.DialogViewSrc
import ch.opumlabs.opumbrowser.dialog.DialogSetPrivacy
import ch.opumlabs.opumbrowser.dialog.DialogSetCookie
import ch.opumlabs.opumbrowser.dialog.DialogSetScrFil
import ch.opumlabs.opumbrowser.dialog.DialogDownPage
import ch.opumlabs.opumbrowser.dialog.DialogPrintPage
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.dialog.DialogMenuMain.DownMenuListener
import android.view.View
import java.util.ArrayList
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.homePageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.FileNames

internal fun addressMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.addressMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

class OnAddressMenuItemTask(val wa: WebViewActivity) : Runnable {

    internal inner class AddressMenuStep(
                                         val addressText: String?
    ) : Runnable {
        override fun run() {
            val addressText = this.addressText
            val addressTextEmpty = addressText.isNullOrEmpty()
            val webViewActivity = wa
            if (addressTextEmpty) {
                val empty = AppR.string.empty
                showToast(webViewActivity, empty)
            } else {
                webViewActivity.dialogsState.addressMenuText = addressText
                webViewActivity.pageBars.setAddressEditing(true)
                webViewActivity.dialogsState.addressMenuText = null
            }
        }
    }

    override fun run() {
        val webViewActivity = wa
        val clipText = FileNames.clipboardText(webViewActivity.appContext)
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post(AddressMenuStep(clipText))
    }
}

class PasteAddressTask(val wa: WebViewActivity) : Runnable {

    internal inner class OpenAddressUrlStep(
                                         val url: String?
    ) : Runnable {
        override fun run() {
            val url = this.url
            val urlEmpty = url.isNullOrEmpty()
            val webViewActivity = wa
            if (!urlEmpty) {
                webViewActivity.openInCurrentPage(url, null)
            } else {
                val empty = AppR.string.empty
                showToast(webViewActivity, empty)
            }
        }
    }

    override fun run() {
        val webViewActivity = wa
        val clipText = FileNames.clipboardText(webViewActivity.appContext)
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post(OpenAddressUrlStep(clipText))
    }
}

internal fun popupMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.floatingState.popupMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun tabBarItemMenuListener(webViewActivity: WebViewActivity, index: Int): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            webViewActivity.closeTabBarItemMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            webViewActivity.closeMenuDialogs()
            var index = index
            if (id != 0) {
                webViewActivity.showTabGroupDeleteDialog(index)
                return true
            }
            if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                webViewActivity.dialogsState.tabEditDialog?.let { dialogTabEdit ->
                    dialogTabEdit.dismiss()
                    webViewActivity.dialogsState.tabEditDialog = null
                }
                val tab = webViewActivity.tabItemAt(index)
                if (tab != null) {
                    val groupId = tab.groupId
                    if (groupId != 0L) {
                        val tabs: ArrayList<WebTabItem?> = ArrayList()
                        val tabItems = webViewActivity.tabsState.tabItems.orEmpty()
                        val size = tabItems.size
                        while (index < size) {
                            val tab = tabItems[index]
                            if (tab != null) {
                                if (tab.groupId != groupId) {
                                    break
                                }
                                tabs.add(tab)
                            }
                            index++
                        }
                        if (tabs.isNotEmpty()) {
                            webViewActivity.closeSnackbar(false)
                            val tabEditDialog = DialogTabEdit(
                                webViewActivity,
                                webViewActivity.tabsState.tabItems,
                                tabs,
                                tab.groupName,
                                tab.groupColor,
                                TabEditApplied(webViewActivity)
                            )
                            webViewActivity.dialogsState.tabEditDialog = tabEditDialog
                            tabEditDialog.setOnDismissListener(TabEditDialogDismissed(webViewActivity))
                        }
                    }
                }
            }
            return true
        }
    }
}

internal fun tabBarItemMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.tabBarItemMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun quickMenuListener(wa: WebViewActivity): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            wa.closeQuickSettingsMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            val webViewActivity = wa
            if (id == 0) {
                webViewActivity.launchExternalForResult(
                    Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.QuickSettingsActivity::class.java),
                    RequestCode.QUICK_SETTINGS
                )
                return true
            }
            if (id == 1) {
                webViewActivity.startActivity(
                    Intent(
                        webViewActivity.appContext,
                        ch.opumlabs.opumbrowser.ui.settings.NewsSettingsActivity::class.java
                    )
                )
                return true
            }
            if (id != 2) {
                if (id != 3) {
                    if (id == 4) {
                        val quickDown = !ZtwoSettings.quickDown.value
                        ZtwoSettings.edit(webViewActivity.appContext) { set(ZtwoSettings.quickDown, quickDown) }
                    }
                } else if (webViewActivity.currentPage != null) {
                    webViewActivity.pageState.addressEditStarted = false
                    webViewActivity.pageBars.setAddressEditing(false)
                    webViewActivity.launchExternalForResult(
                        Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.lists.QuickAddActivity::class.java),
                        RequestCode.QUICK_ADD
                    )
                    return true
                }
                return true
            }
            if (webViewActivity.dialogsState.quickSubMenu == null) {
                webViewActivity.closeSubMenu()
                // [view] is the ⋮ button: the Background menu takes the first menu's place there (it used to open on
                // top of it, so the first menu's last row showed below and it looked like one menu, 2026-12-02)
                if (view != null) {
                    webViewActivity.closeQuickSettingsMenu()
                    webViewActivity.pageState.cameraUri = null
                    // one choice of three, as radio buttons (was "Change", "Not used" and a switch, which mixed buttons
                    // and a toggle, owner 2026-12-04); "Own picture…" opens the picture screen even when chosen already
                    val popMenuItems = ch.opumlabs.opumbrowser.start.StartMenu.backgroundRows()
                    val quickSubMenu = MyPopupMenu(
                        webViewActivity,
                        webViewActivity.pageState.webBody,
                        view,
                        popMenuItems,
                        ColorUtil.isDarkPage(webViewActivity.onStartPage),
                        QuickSubMenuListener(webViewActivity)
                    )
                    webViewActivity.dialogsState.quickSubMenu = quickSubMenu
                    webViewActivity.popupMenu = quickSubMenu
                    webViewActivity.webCoord?.let { webCoord ->
                        webCoord.post { quickMenuHoldListener(webViewActivity) }
                        return false
                    }
                }
            }
            return false
        }
    }
}

internal fun quickSettingsMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.quickSettingsMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun quickMenuHoldListener(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.quickSubMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

class MainMenuItemTask(val wa: WebViewActivity, val menuItemText: String? = null) : Runnable {

    private fun untintBars() {
        val webViewActivity = wa
        if (sameObject(webViewActivity.currentPageUrl(false), menuItemText)) {
            webViewActivity.pageBars.tintBars(false)
        }
        webViewActivity.dialogsState.bookmarkEditOpening = false
        notifyBookUpdate(webViewActivity.appContext, false)
    }

    override fun run() {
        val webViewActivity = wa
        val bookId = idByPath(webViewActivity.appContext, this@MainMenuItemTask.menuItemText)
        if (bookId > 0) {
            val context = webViewActivity.appContext
            pageUrlOrNull(this@MainMenuItemTask.menuItemText)
            DbBookWeb.deleteById(context, bookId)
        }
        if (webViewActivity.currentPage == null) return
        val webBody = webViewActivity.pageState.webBody ?: return
        webBody.post { untintBars() }
    }
}

internal fun setUrlMenuListener(webViewActivity: WebViewActivity, isLink: Boolean): DialogSeekListener {
    return object : DialogSeekListener {
        override fun onValue(newValue: Int) {
            webViewActivity.closeSetUrlDialog()
            if (!isLink) {
                webViewActivity.onAddressMenuItem(newValue)
                return
            }
            if (newValue == 0) {
                webViewActivity.showBookmarkEditDialog()
                return
            }
            if (newValue == 1) {
                webViewActivity.pageQuick.showQuickEditDialog(null)
                return
            }
            if (newValue == 2) {
                webViewActivity.showEditShortDialog()
                return
            }
            if (newValue == 3) {
                val homeUrl = webViewActivity.currentPageUrl(true)
                if (homeUrl.isNullOrEmpty()) {
                    return
                }
                if (homeUrl != BrowserSettings.homePage.value) {
                    BrowserSettings.edit(webViewActivity.appContext) { set(BrowserSettings.homePage, homeUrl) }
                }
                showToast(webViewActivity, AppR.string.setted)
                return
            }
            if (newValue == 4) {
                val startUrl = webViewActivity.currentPageUrl(true)
                if (startUrl.isNullOrEmpty()) {
                    return
                }
                if (startUrl != BrowserSettings.startPage.value) {
                    BrowserSettings.edit(webViewActivity.appContext) { set(BrowserSettings.startPage, startUrl) }
                }
                showToast(webViewActivity, AppR.string.setted)
            }
        }
    }
}

internal fun showPopupMenuDialog(wa: WebViewActivity): SnackbarListener {
    fun popupTabAdded(): WebViewActivity.TabAddListener {
        return object : WebViewActivity.TabAddListener {
            override fun onTabAdded(isAdded: Boolean) {
                wa.tabsState.pendingTabUrl = null
            }
        }
    }
    return object : SnackbarListener {
        override fun onSecond() {
            val webViewActivity = wa
            val popupBlockSnackbar = webViewActivity.dialogsState.popupBlockSnackbar
            if (popupBlockSnackbar == null) return
            val snackItem = popupBlockSnackbar.snackItem ?: return
            val pkg = snackItem.pkg
            var pendingUrl = snackItem.pendingUrl
            val popNoti = ZoneSettings.popNoti.value
            if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                webViewActivity.closePopupMenuDialog()
                if (!pkg.isNullOrEmpty() && "about:blank" != pkg) {
                    val theme = if (webViewActivity.isLandscapeScreen()) 0 else AppR.style.DialogExpandTheme
                    if (pendingUrl.isNullOrEmpty()) {
                        pendingUrl = webViewActivity.pageState.pageUrl
                    }
                    val dialogPopupMenu = DialogPopupMenu(
                        webViewActivity,
                        theme,
                        pkg,
                        pendingUrl,
                        popNoti,
                        popupMenuListener(webViewActivity)
                    )
                    webViewActivity.dialogsState.popupMenuDialog = dialogPopupMenu
                    dialogPopupMenu.setOnDismissListener(popupMenuDialogDismissed(webViewActivity))
                }
            }
            if (ZoneSettings.popNoti.value) {
                ZoneSettings.edit(webViewActivity.appContext) { set(ZoneSettings.popNoti, false) }
            }
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val webViewActivity = wa
            val popupBlockSnackbar = webViewActivity.dialogsState.popupBlockSnackbar
            if (popupBlockSnackbar == null) return
            val snackItem = popupBlockSnackbar.snackItem ?: return
            val pkg = snackItem.pkg
            webViewActivity.tabsState.pendingTabUrl = snackItem.pendingUrl
            webViewActivity.addTabInGroup(null, pkg, true, popupTabAdded())
        }

        override fun onDismiss() {
            wa.dialogsState.popupBlockSnackbar = null
        }
    }
}

internal fun lockMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.lockMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun mainMenuActions(webViewActivity: WebViewActivity): DownMenuListener {
    return object : DownMenuListener {
        override fun onClose() {
            webViewActivity.dialogsState.mainMenuClosing = false
            webViewActivity.closeMenuDialogs()
            if (webViewActivity.dialogsState.mainMenuActionDone) {
                webViewActivity.showMainMenu(webViewActivity.dialogsState.mainMenuAnchor)
            }
        }

        override fun onItem(view: View?, id: Int) {
            webViewActivity.runMenuItem(view, id)
        }

        override fun onDownloads() {
            if (webViewActivity.currentPage == null) {
                return
            }
            // the menu's shield: the Web Filter summary for a web page, the Web Filter settings on the start page
            if (!webViewActivity.onStartPage && webViewActivity.openAdblockDialog()) return
            webViewActivity.closeMenuDialogs()
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.CleanSettingsActivity::class.java)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.launchExternalForResult(intent, RequestCode.CLEAN_SETTINGS)
        }

        override fun onHistory() {
            webViewActivity.dialogsState.mainMenuActionDone = true
            webViewActivity.closeMenuDialogs()
        }

        override fun onLongPress() {
            webViewActivity.closeMenuDialogs()
            webViewActivity.startActivity(
                Intent(
                    webViewActivity.appContext,
                    ch.opumlabs.opumbrowser.ui.settings.MenuSettingsActivity::class.java
                )
            )
        }

        override fun onSettings() {
            if (webViewActivity.currentPage == null) {
                return
            }
            webViewActivity.closeMenuDialogs()
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.MainSettingsActivity::class.java)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.launchExternalForResult(intent, RequestCode.MAIN_SETTINGS)
        }

        override fun onEdit() {
            val guideRest = ZtriSettings.guideRest.value
            if (!guideRest) {
                val dialogSetMsg: DialogSetMsg? = if (webViewActivity.isClosing) null else webViewActivity.dialogsState.restartNoticeDialog
                if (webViewActivity.isClosing || dialogSetMsg != null) {
                    return
                }
                val restartNoticeDialog = DialogSetMsg(
                    webViewActivity,
                    AppR.string.restart_noti,
                    AppR.string.restart_title,
                    restartNoticeDialogListener(webViewActivity)
                )
                webViewActivity.dialogsState.restartNoticeDialog = restartNoticeDialog
                restartNoticeDialog.setOnDismissListener(restartNoticeDialogDismissed(webViewActivity))
                return
            }
            val dialogConfirm: DialogConfirm? = if (ZtriSettings.guideRest.value && !webViewActivity.isClosing) webViewActivity.dialogsState.restartGuideDialog else null
            if (ZtriSettings.guideRest.value && !webViewActivity.isClosing && dialogConfirm == null) {
                val restartGuideDialog = DialogConfirm(
                    webViewActivity as Activity,
                    webViewActivity.getString(
                        AppR.string.restart_guide_1
                    ) + "\n\n" + webViewActivity.getString(AppR.string.restart_guide_2) + "\n\n" + webViewActivity.getString(
                        AppR.string.restart_guide_3
                    ) + "\n" + webViewActivity.getString(AppR.string.restart_guide_4),
                    true,
                    restartGuideDialogListener(webViewActivity)
                )
                webViewActivity.dialogsState.restartGuideDialog = restartGuideDialog
                restartGuideDialog.setOnDismissListener(restartGuideDialogDismissed(webViewActivity))
            }
        }

        override fun onExtra() {
            webViewActivity.closeMenuDialogs()
        }
    }
}

internal fun mainMenuItemTask(webViewActivity: WebViewActivity): Runnable {
    return object : Runnable {
        override fun run() {
            val menuItemCode = webViewActivity.dialogsState.menuItemCode
            val view = webViewActivity.dialogsState.menuItemView
            webViewActivity.dialogsState.menuItemView = null
            when (menuItemCode) {
                1 -> {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.currentPage != null) {
                        if (!webViewActivity.dialogsState.touchWasGesture) {
                            webViewActivity.pageBars.setAddressEditing(true)
                        } else {
                            webViewActivity.dialogsState.touchWasGesture = false
                        }
                        return
                    }
                }

                2 -> webViewActivity.showMainMenu(view)
                3 -> {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.closeHistoryDialog()
                        webViewActivity.pausePage()
                        val historyDialog = WebHistoryDialog(webViewActivity, historyListListener(webViewActivity))
                        webViewActivity.dialogsState.historyDialog = historyDialog
                        historyDialog.setOnDismissListener(historyDialogDismiss(webViewActivity))
                        return
                    }
                }

                4 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.launchExternalForResult(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java
                        ), RequestCode.DOWNLOAD_LIST
                    )
                }

                5 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), true, tabAddDone(webViewActivity))
                }

                6 -> if (webViewActivity.currentPage != null) {
                    webViewActivity.closeMenuDialogs()
                    val hideImage = !ZoneSettings.hideImage.value
                    ZoneSettings.edit(webViewActivity.appContext) { set(ZoneSettings.hideImage, hideImage) }
                    webViewActivity.pageButtons.refreshButtonIcons(menuItemCode)
                    webViewActivity.currentPage?.setHideImage(ZoneSettings.hideImage.value)
                    webViewActivity.reloadPage()
                }

                7 -> {
                    webViewActivity.currentPage?.let { currentPage ->
                        val url = currentPage.url
                        if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
                            showToast(webViewActivity, AppR.string.not_supported_page)
                        } else {
                            webViewActivity.closeMenuDialogs()
                            if (!webViewActivity.isBusy()) {
                                webViewActivity.openLoadDialogFor(url, false)
                            }
                        }
                    }
                }

                8 -> {
                    webViewActivity.currentPage?.let { currentPage ->
                        val url = currentPage.url
                        if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
                            showToast(webViewActivity, AppR.string.not_supported_page)
                        } else {
                            webViewActivity.closeMenuDialogs()
                            if (!webViewActivity.isBusy()) {
                                webViewActivity.openEmgGallery(url, false)
                            }
                        }
                    }
                }

                9 -> {
                    // one tap: the visible page is saved at once, a preview offers share / edit / long screenshot / delete
                    // (2026-11-27; was a "Normal mode / Scroll mode" sheet, then crop and a name / folder sheet)
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.takeScreenshot()
                }

                10 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.launchExternalForResult(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.viewer.ImageEditActivity::class.java
                        ), RequestCode.EDIT_IMAGE
                    )
                }

                11 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showSetTransDialog()
                }

                12 -> if (webViewActivity.currentPage != null) {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (currentUrl.isNullOrEmpty() || "about:blank" == currentUrl) {
                        showToast(webViewActivity, AppR.string.blank_page)
                    } else {
                        webViewActivity.closeMenuDialogs()
                        webViewActivity.openIntentUrl(currentUrl, webViewActivity.currentPage?.title)
                    }
                }

                13 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showEditShortDialog()
                }

                14 -> {
                    webViewActivity.currentPage?.let { currentPage ->
                        if (START_URL != currentPage.url) {
                            webViewActivity.closeMenuDialogs()
                            webViewActivity.pageFind.open(null)
                        } else {
                            showToast(webViewActivity, AppR.string.not_supported_page)
                        }
                    }
                }

                15 -> {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (currentUrl.isNullOrEmpty() || START_URL == currentUrl) {
                        showToast(webViewActivity, AppR.string.not_supported_page)
                        return
                    } else {
                        webViewActivity.closeMenuDialogs()
                        if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                            webViewActivity.dialogsState.downPageDialog?.let { dialogDownPage ->
                                dialogDownPage.dismiss()
                                webViewActivity.dialogsState.downPageDialog = null
                            }
                            val downPageDialog = DialogDownPage(
                                webViewActivity,
                                currentUrl,
                                webViewActivity.pageTitleOf(webViewActivity.currentPage, currentUrl),
                                webViewActivity.currentPage?.favicon,
                                downPageListener(webViewActivity)
                            )
                            webViewActivity.dialogsState.downPageDialog = downPageDialog
                            downPageDialog.setOnDismissListener(downPageDialogDismiss(webViewActivity))
                            return
                        }
                    }
                }

                16 -> {
                    webViewActivity.currentPage?.let { currentPage ->
                        if (START_URL == currentPage.url) {
                            showToast(webViewActivity, AppR.string.not_supported_page)
                            return
                        } else {
                            webViewActivity.closeMenuDialogs()
                            if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                                val dialogPrintPage = webViewActivity.dialogsState.printPageDialog
                                if (dialogPrintPage != null) {
                                    dialogPrintPage.dismiss()
                                    webViewActivity.dialogsState.printPageDialog = null
                                }
                                val printPageDialog = DialogPrintPage(
                                    webViewActivity,
                                    webViewActivity.pageTitleOf(webViewActivity.currentPage, webViewActivity.pageState.pageUrl),
                                    webViewActivity.currentPage?.favicon,
                                    printPagePathListener(webViewActivity)
                                )
                                webViewActivity.dialogsState.printPageDialog = printPageDialog
                                printPageDialog.setOnDismissListener(printPageDialogDismissed(webViewActivity))
                                return
                            }
                        }
                    }
                }

                17 -> if (webViewActivity.currentPage != null) {
                    // a switch for the current tab (2026-11-27; was a sheet with mobile / this tab / all tabs and the user
                    // agent: all tabs and the user agent are in Settings > Web pages > Links and identity)
                    webViewActivity.closeMenuDialogs()
                    val page = webViewActivity.currentPage ?: return
                    val desktop = !page.deskMode
                    // with desktop for all tabs on, switching off keeps this tab mobile
                    page.mobileChosen = !desktop && BrowserSettings.deskLock.value
                    webViewActivity.dialogsState.deskModeBefore = page.isDesktopAgent()
                    setDeskDialogListener(webViewActivity).onChanged(desktop)
                    ch.opumlabs.opumbrowser.ui.state.DesktopState.on = page.deskMode
                    return
                }

                18 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.seekBrightDialog?.let { dialogSeekBright ->
                            dialogSeekBright.dismiss()
                            webViewActivity.dialogsState.seekBrightDialog = null
                        }
                        val seekBrightDialog =
                            DialogSeekBright(webViewActivity, webViewActivity.window, 0, null)
                        webViewActivity.dialogsState.seekBrightDialog = seekBrightDialog
                        seekBrightDialog.setOnDismissListener(seekBrightDialogDismissed(webViewActivity))
                        return
                    }
                }

                19 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.seekWebTextDialog?.let { dialogSeekWebText ->
                            dialogSeekWebText.dismiss()
                            webViewActivity.dialogsState.seekWebTextDialog = null
                        }
                        webViewActivity.pageButtons.updateZoomButton(false)
                        val dialog = DialogSeekWebText(
                            webViewActivity,
                            webViewActivity.currentPage,
                            webViewActivity.pageButtons.zoomButtonChanged()
                        )
                        webViewActivity.dialogsState.seekWebTextDialog = dialog
                        dialog.setOnDismissListener(seekWebTextDialogDismissed(webViewActivity))
                        return
                    }
                }

                20 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setFullDialog?.let { dialogSetFull ->
                            dialogSetFull.dismiss()
                            webViewActivity.dialogsState.setFullDialog = null
                        }
                        webViewActivity.barsState.showStatusBar = BrowserSettings.showStatus.value
                        webViewActivity.barsState.showNavBar = BrowserSettings.showNavi.value
                        webViewActivity.savedSettings.savedFixTop = BrowserSettings.fixTop.value
                        webViewActivity.savedSettings.savedFixBot = BrowserSettings.fixBot.value
                        webViewActivity.barsState.barsRelayoutPending = false
                        val setFullDialog =
                            DialogSetFull(webViewActivity, barsSettingApply(webViewActivity))
                        webViewActivity.dialogsState.setFullDialog = setFullDialog
                        setFullDialog.setOnDismissListener(setFullDialogDismissed(webViewActivity))
                        return
                    }
                }

                21 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!DbBookTab.isSaving) {
                        val secret = SyncSettings.secretMode.value
                        if (!webViewActivity.dialogsState.secretModeSwitching) {
                            webViewActivity.switchSecretMode(!secret)
                        } else {
                            showToast(webViewActivity, AppR.string.wait_retry)
                        }
                    } else {
                        showToast(webViewActivity, AppR.string.wait_retry)
                    }
                }

                22 -> if (webViewActivity.currentPage != null) {
                    webViewActivity.closeMenuDialogs()
                    val themeSys = BrowserSettings.themeSys.value
                    val themeUi = BrowserSettings.themeUi.value
                    val themeWeb = BrowserSettings.themeWeb.value
                    val darkPage = ColorUtil.isDarkPage(webViewActivity.onStartPage)
                    val darkWeb = AppState.darkWeb
                    val navBarColor = webViewActivity.navBarColorNow()
                    if (AppState.darkUi && AppState.darkWeb) {
                        BrowserSettings.editLocal { set(BrowserSettings.themeSys, false) }
                        BrowserSettings.editLocal { set(BrowserSettings.themeUi, 0) }
                        BrowserSettings.editLocal { set(BrowserSettings.themeWeb, 0) }
                        AppState.setThemeDark(false)
                        AppState.darkWeb = false
                    } else {
                        BrowserSettings.editLocal { set(BrowserSettings.themeSys, false) }
                        BrowserSettings.editLocal { set(BrowserSettings.themeUi, 1) }
                        BrowserSettings.editLocal { set(BrowserSettings.themeWeb, 1) }
                        AppState.setThemeDark(true)
                        AppState.darkWeb = true
                    }
                    if (themeSys != BrowserSettings.themeSys.value || themeUi != BrowserSettings.themeUi.value || themeWeb != BrowserSettings.themeWeb.value) {
                        val context = webViewActivity.appContext
                        val prefWeb: PrefWeb? = if (context != null) PrefWeb.get(context, false) else null
                        if (context != null && prefWeb != null) {
                            prefWeb.putBool("mThemeSys", BrowserSettings.themeSys.value)
                            prefWeb.putInt(BrowserSettings.themeUi.value, "mThemeUi")
                            prefWeb.putInt(BrowserSettings.themeWeb.value, "mThemeWeb")
                            prefWeb.saveAsync()
                        }
                        WebData.applyNightMode()
                    }
                    // only light / dark changes here; the chosen colours stay (coloured bars take their night tone)
                    webViewActivity.applyDarkMode(navBarColor, darkPage, darkWeb)
                    if (AppState.webViewHint == 1 && ZtriSettings.guideDark.value && AppState.darkWeb && !darkWeb) {
                        webViewActivity.showDarkConfirmDialog()
                        return
                    }
                }

                23 -> {
                    webViewActivity.closeMenuDialogs()
                    val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.lists.AlbumListActivity::class.java)
                    webViewActivity.startActivity(intent)
                    webViewActivity.miscState.dataCachesDirty = true
                }

                25 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.finish()
                }

                26 -> if (webViewActivity.tabsState.currentFrame != null) {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.closeReaderFirst()) {
                        return
                    }
                    if (!webViewActivity.isBusy()) {
                        webViewActivity.goBackFromBackKey(null)
                    }
                }

                27 -> if (webViewActivity.tabsState.currentFrame != null) {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.closeReaderFirst()) {
                        return
                    }
                    if (!webViewActivity.isBusy()) {
                        webViewActivity.startGoForward()
                    }
                }

                28 -> {
                    webViewActivity.closeMenuDialogs()
                    // on the news page, Home goes back to the start page's shortcuts
                    val start = if (webViewActivity.onStartPage) webViewActivity.currentPage?.startHost?.model else null
                    if (start != null && start.newsOpen) {
                        start.closeNews()
                    } else if (!ZoneSettings.homeClose.value) {
                        webViewActivity.openInCurrentPage(WebViewActivity.homePageUrl(), null)
                    } else {
                        webViewActivity.rebuildTabs(true)
                    }
                }

                29 -> {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.closeBookmarksDialog()
                        val searchUrl = AlbumSettings.webBookDir.value
                        webViewActivity.pausePage()
                        val dialogWebBookList = WebBookmarksDialog(
                            webViewActivity,
                            searchUrl,
                            null,
                            0,
                            bookListListener(webViewActivity)
                        )
                        webViewActivity.dialogsState.bookmarksDialog = dialogWebBookList
                        dialogWebBookList.infoListener = BrowserBookInfoListener(webViewActivity)
                        dialogWebBookList.setOnDismissListener(mainMenuItemDismiss(webViewActivity))
                        return
                    }
                }

                30 -> if (webViewActivity.tabsState.currentFrame != null) {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.dialogsState.viewsCreated && !webViewActivity.isBusy()) {
                        if (!ZoneSettings.tabMiniMode.value) {
                            webViewActivity.pageTabs.showTabOverview()
                        } else {
                            webViewActivity.pageTabs.showMiniTabOverview()
                        }
                        return
                    }
                }

                31 -> {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    // a news article read over the start page: switching the reader off shows the article itself (it
                    // used to close the reader and leave only the news list, owner 2026-12-04); Back leads to the news
                    val article = if (webViewActivity.onStartPage && webViewActivity.isReaderOpen()) {
                        webViewActivity.dialogsState.viewReadDialog?.pageUrl?.takeIf { it.isNotEmpty() && it != START_URL }
                    } else null
                    // the reader button switches the reader off again
                    if (webViewActivity.closeReaderFirst()) {
                        webViewActivity.closeMenuDialogs()
                        if (article != null) webViewActivity.openInCurrentPage(article, webViewActivity.pageState.pageUrl)
                        return
                    }
                    if (!currentUrl.isNullOrEmpty() && START_URL != currentUrl) {
                        webViewActivity.closeMenuDialogs()
                        webViewActivity.pageQuick.showQuickAddDialog(currentUrl, null, false)
                        return
                    } else {
                        showToast(webViewActivity, AppR.string.not_supported_page)
                        return
                    }
                }

                32 -> {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (currentUrl.isNullOrEmpty() || START_URL == currentUrl) {
                        showToast(webViewActivity, AppR.string.not_supported_page)
                        return
                    } else {
                        webViewActivity.closeMenuDialogs()
                        if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                            webViewActivity.resumePausedPage()
                            webViewActivity.dialogsState.viewSrcDialog?.let { dialogViewSrc ->
                                dialogViewSrc.dismiss()
                                webViewActivity.dialogsState.viewSrcDialog = null
                            }
                            webViewActivity.pausePage()
                            val currentPage = webViewActivity.currentPage
                            val viewSrcDialog = DialogViewSrc(
                                webViewActivity,
                                currentPage,
                                currentUrl,
                                webViewActivity.pageTitleOf(currentPage, currentUrl)
                            )
                            webViewActivity.dialogsState.viewSrcDialog = viewSrcDialog
                            viewSrcDialog.setOnDismissListener(viewSrcDialogDismissed(webViewActivity))
                            return
                        }
                    }
                }

                33 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.startActivity(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.lists.MemoListActivity::class.java
                        )
                    )
                }

                34 -> webViewActivity.closeMenuDialogs()

                35 -> if (webViewActivity.currentPage != null) {
                    webViewActivity.closeMenuDialogs()
                    val currentPage = webViewActivity.currentPage
                    val webCrashView = currentPage?.errors?.crashView
                    if (webCrashView != null) {
                        currentPage.removeCrashView(webCrashView.crashUrl)
                    } else {
                        webViewActivity.pageButtons.onRefreshButton()
                    }
                }

                36 -> {
                    webViewActivity.closeMenuDialogs()
                    val tabs: ArrayList<WebTabItem?>? = if (webViewActivity.tabsState.tabSwipeState == 0) webViewActivity.tabsState.tabItems else null
                    if (webViewActivity.tabsState.tabSwipeState == 0 && tabs != null && tabs.size >= 2) {
                        val webCoord: MyWebCoord? = if ((ZtwoSettings.tabLoop.value || webViewActivity.currentTabIndex > 0)) webViewActivity.webCoord else null
                        if ((ZtwoSettings.tabLoop.value || webViewActivity.currentTabIndex > 0) && webCoord != null) {
                            webCoord.post(swipeToPrevTab(webViewActivity))
                        }
                        return
                    }
                }

                37 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.goToNextTab()
                }

                38 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageTabs.previewPrevTab()
                }

                39 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showDeleteTabsDialog(0, 0, 0)
                }

                40 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setPrivacyDialog?.let { dialogSetPrivacy ->
                            dialogSetPrivacy.dismiss()
                            webViewActivity.dialogsState.setPrivacyDialog = null
                        }
                        val setPrivacyDialog = DialogSetPrivacy(
                            webViewActivity,
                            false,
                            true,
                            tabDeletedListener(webViewActivity)
                        )
                        webViewActivity.dialogsState.setPrivacyDialog = setPrivacyDialog
                        setPrivacyDialog.setOnDismissListener(setPrivacyDialogDismissed(webViewActivity))
                        return
                    }
                }

                41 -> {}

                42 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.startActivity(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.lists.UserAgentListActivity::class.java
                        )
                    )
                }

                43 -> if (webViewActivity.currentPage != null) {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (!currentUrl.isNullOrEmpty()) {
                        webViewActivity.closeMenuDialogs()
                        copyTextToast(webViewActivity, AppR.string.copied_clipboard, "Copied URL", currentUrl)
                    } else {
                        showToast(webViewActivity, AppR.string.blank_page)
                    }
                }

                44 -> if (webViewActivity.currentPage != null) {
                    if (!webViewActivity.dialogsState.touchWasGesture) {
                        webViewActivity.closeMenuDialogs()
                        webViewActivity.pageBars.setAddressEditing(true)
                    } else {
                        webViewActivity.dialogsState.touchWasGesture = false
                    }
                }

                45 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showSetUrlDialog(true)
                }

                46 -> if (!webViewActivity.isPortraitSingleWindow()) {
                    showToast(webViewActivity, AppR.string.not_support_land)
                } else {
                    webViewActivity.closeMenuDialogs()
                    if (!TtsSettings.handMode.value) {
                        webViewActivity.enterHandMode()
                    } else {
                        webViewActivity.exitHandMode()
                    }
                }

                47 -> {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (currentUrl.isNullOrEmpty() || START_URL == currentUrl) {
                        showToast(webViewActivity, AppR.string.not_supported_page)
                    } else {
                        webViewActivity.closeMenuDialogs()
                        webViewActivity.applyTextZoom()
                    }
                }

                48 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setCookieDialog?.let { dialogSetCookie ->
                            dialogSetCookie.dismiss()
                            webViewActivity.dialogsState.setCookieDialog = null
                        }
                        val setCookieDialog =
                            DialogSetCookie(webViewActivity, applyViewCookie(webViewActivity))
                        webViewActivity.dialogsState.setCookieDialog = setCookieDialog
                        setCookieDialog.setOnDismissListener(setCookieDialogDismissed(webViewActivity))
                        return
                    }
                }

                49 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setJavaDialog?.let { dialogSetJava ->
                            dialogSetJava.dismiss()
                            webViewActivity.dialogsState.setJavaDialog = null
                        }
                        val setJavaDialog = DialogSetJava(
                            webViewActivity,
                            webViewActivity.currentPageUrl(false),
                            jsToggleListener(webViewActivity)
                        )
                        webViewActivity.dialogsState.setJavaDialog = setJavaDialog
                        setJavaDialog.setOnDismissListener(setJavaDialogDismissed(webViewActivity))
                        return
                    }
                }

                50 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.startActivity(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.viewer.TextViewerActivity::class.java
                        )
                    )
                }

                51 -> {
                    webViewActivity.closeMenuDialogs()
                    val barItemView = webViewActivity.barsState.barItemView
                    if (barItemView == null) {
                        webViewActivity.showSetUrlDialog(false)
                    } else {
                        if (webViewActivity.dialogsState.addressMenu == null) {
                            webViewActivity.closeAddressMenu()
                            webViewActivity.dialogsState.addressMenuText = null
                            val items: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                            // icons as in the address dialog (DialogSetUrl), for quicker scanning (owner, 2026-11-20)
                            val darkMenu = ColorUtil.isDarkPage(webViewActivity.onStartPage)
                            fun icon(item: PopMenuItem, black: Int, dark: Int) = item.also { it.iconRes = if (darkMenu) dark else black }
                            items.add(icon(PopMenuItem(0, AppR.string.copy_url), AppR.drawable.outline_link_black_24, AppR.drawable.outline_link_dark_24))
                            items.add(icon(PopMenuItem(1, AppR.string.share_url), AppR.drawable.outline_share_black_24, AppR.drawable.outline_share_dark_24))
                            items.add(icon(PopMenuItem(2, AppR.string.paste_url), AppR.drawable.outline_content_paste_black_24, AppR.drawable.outline_content_paste_dark_24))
                            items.add(icon(PopMenuItem(3, AppR.string.open_copied_url), AppR.drawable.outline_open_in_new_black_24, AppR.drawable.outline_open_in_new_dark_24))
                            items.add(icon(PopMenuItem(4, AppR.string.open_new_tab), AppR.drawable.outline_tab_new_right_black_24, AppR.drawable.outline_tab_new_right_dark_24))
                            items.add(icon(PopMenuItem(5, AppR.string.open_with), AppR.drawable.outline_apps_black_24, AppR.drawable.outline_apps_dark_24))
                            webViewActivity.currentPage?.let { currentPage ->
                                val url = currentPage.url
                                if (!url.isNullOrEmpty() && (START_URL != url) && ("about:blank" != url)) {
                                    items.add(
                                        icon(PopMenuItem(
                                            6,
                                            webViewActivity.getString(AppR.string.delete_cookie) + " (" + stripWww(
                                                webViewActivity.pageState.pageHost
                                            ) + ")"
                                        ), AppR.drawable.outline_delete_sweep_black_24, AppR.drawable.outline_delete_sweep_dark_24)
                                    )
                                    if (url.startsWith("https://")) {
                                        items.add(icon(PopMenuItem(7, AppR.string.view_certi), AppR.drawable.outline_verified_user_black_24, AppR.drawable.outline_verified_user_dark_24))
                                    }
                                }
                            }
                            val addressMenu = MyPopupMenu(
                                webViewActivity,
                                webViewActivity.pageState.webBody,
                                barItemView,
                                items,
                                ColorUtil.isDarkPage(webViewActivity.onStartPage),
                                addressMenuListener(webViewActivity)
                            )
                            // speech bubble pointing at the address bar, so it is clear where the menu belongs (2026-11-20)
                            addressMenu.bubble = true
                            webViewActivity.dialogsState.addressMenu = addressMenu
                            webViewActivity.popupMenu = addressMenu
                            webViewActivity.webCoord?.post { addressMenuClosed(webViewActivity) }
                        }
                        webViewActivity.barsState.barItemView = null
                    }
                }

                52 -> webViewActivity.runInBackground(pasteMenuUrlTask(webViewActivity))
                53 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.dialogsState.menuItemBusy) {
                        webViewActivity.startVoiceSearch()
                    }
                }

                54 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setScrFilDialog?.let { dialogSetScrFil ->
                            dialogSetScrFil.dismiss()
                            webViewActivity.dialogsState.setScrFilDialog = null
                        }
                        val setScrFilDialog =
                            DialogSetScrFil(webViewActivity, navColorSeek(webViewActivity))
                        webViewActivity.dialogsState.setScrFilDialog = setScrFilDialog
                        setScrFilDialog.setOnDismissListener(setScrFilDialogDismissed(webViewActivity))
                        return
                    }
                }

                55 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageScroll(true, true)
                }

                56 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageScroll(false, true)
                }

                57 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageScroll(true, false)
                }

                58 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageScroll(false, false)
                }

                59 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showDeleteTabsDialog(0, webViewActivity.currentTabIndex, 1)
                }

                60 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setUseTtsDialog?.let { dialogSetUseTts ->
                            dialogSetUseTts.dismiss()
                            webViewActivity.dialogsState.setUseTtsDialog = null
                        }
                        val setUseTtsDialog =
                            DialogSetUseTts(webViewActivity, ttsSettingApply(webViewActivity))
                        webViewActivity.dialogsState.setUseTtsDialog = setUseTtsDialog
                        setUseTtsDialog.setOnDismissListener(useTtsDialogDismiss(webViewActivity))
                        return
                    }
                }

                61 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.startActivity(
                        Intent(
                            webViewActivity.appContext,
                            ch.opumlabs.opumbrowser.ui.settings.GestureSettingsActivity::class.java
                        )
                    )
                }

                62 -> if (webViewActivity.openAdblockDialog()) return

                63 -> {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.currentPage != null && !webViewActivity.dialogsState.bookmarkEditOpening) {
                        webViewActivity.dialogsState.bookmarkEditOpening = true
                        if (!webViewActivity.pageState.barsTinted) {
                            webViewActivity.showBookmarkEditDialog()
                            webViewActivity.dialogsState.bookmarkEditOpening = false
                        } else {
                            val menuUrl = webViewActivity.currentPageUrl(false)
                            if (!menuUrl.isNullOrEmpty()) {
                                webViewActivity.runInBackground(MainMenuItemTask(webViewActivity, menuItemText = menuUrl))
                            } else {
                                webViewActivity.pageBars.tintBars(false)
                                webViewActivity.dialogsState.bookmarkEditOpening = false
                                notifyBookUpdate(webViewActivity.appContext, false)
                            }
                        }
                        return
                    }
                }

                64 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!ReadSettings.guideDown.value) {
                        webViewActivity.runDownAction(0)
                    } else {
                        webViewActivity.showDownGuideDialog()
                    }
                }

                65 -> {
                    webViewActivity.closeMenuDialogs()
                    val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
                    val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.MainSettingsActivity::class.java)
                    intent.putExtra("EXTRA_PATH", checkedUrl)
                    webViewActivity.launchExternalForResult(intent, RequestCode.MAIN_SETTINGS)
                }

                66 -> {
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.dialogsState.setDarkDialog?.let { dialogSetDark ->
                            dialogSetDark.dismiss()
                            webViewActivity.dialogsState.setDarkDialog = null
                        }
                        webViewActivity.snapshotDisplayPrefs(ColorUtil.isDarkPage(webViewActivity.onStartPage))
                        val setDarkDialog =
                            DialogSetDark(webViewActivity, setDarkListener(webViewActivity))
                        webViewActivity.dialogsState.setDarkDialog = setDarkDialog
                        setDarkDialog.setOnDismissListener(setDarkDialogDismissed(webViewActivity))
                        return
                    }
                }

                67 -> if (webViewActivity.currentPage != null) {
                    webViewActivity.downloadLink(webViewActivity.currentPageUrl(false))
                }

                69 -> {
                    val currentUrl = webViewActivity.currentPageUrl(false)
                    if (currentUrl.isNullOrEmpty() || START_URL == currentUrl) {
                        showToast(webViewActivity, AppR.string.not_supported_page)
                    } else {
                        webViewActivity.closeMenuDialogs()
                        webViewActivity.pageQuick.showQuickAddDialog(currentUrl, null, true)
                    }
                }

                70 -> {
                    webViewActivity.closeMenuDialogs()
                    if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        webViewActivity.closeTabMenuDialog()
                        var theme = AppR.style.DialogExpandTheme
                        if (webViewActivity.isLandscapeScreen()) {
                            theme = 0
                        }
                        val tabItems = webViewActivity.tabsState.tabItems
                        val dialogTabMenu = DialogTabMenu(
                            webViewActivity,
                            theme,
                            tabItems != null && tabItems.size > 1,
                            ShowSetTmemDialog(webViewActivity)
                        )
                        webViewActivity.dialogsState.tabMenuDialog = dialogTabMenu
                        dialogTabMenu.setOnDismissListener(tabMenuDialogDismissed(webViewActivity))
                        return
                    }
                }

                71 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openInNewTab(WebViewActivity.newTabUrl(), tabAddDone(webViewActivity))
                }

                72 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.pageTabs.createBackTab(WebViewActivity.newTabUrl())
                }

                75 -> {
                    // This site: the page info of the lock in the address bar (security, permissions, site data); the menu
                    // closes first (the page info does not open over another window)
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showSiteSecurity()
                    return
                }

                76 -> {
                    // Restart the app (asks first, as the menu's header button did)
                    mainMenuActions(webViewActivity).onEdit()
                    return
                }

                77 -> {
                    // Read later: the page's article is kept as reader text (WebViewActivityReadLater)
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.saveForLater()
                    return
                }

                78 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openReadLaterList()
                    return
                }

                79 -> {
                    // Watch this page: checked in the background, a change shows a notification (WebViewActivityPageWatch)
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openPageWatch()
                    return
                }

                80 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openPageWatchList()
                    return
                }

                81 -> {
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openHighlightList()
                    return
                }

                82 -> {
                    // Bookmark at once: no dialog, a snackbar with Edit and Undo (WebViewActivityBookmarkAtOnce)
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.bookmarkAtOnce()
                    return
                }

                83 -> {
                    // the SSH client (ui/ssh/SshActivity); off until turned on in Settings › General
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.openSsh(null)
                    return
                }

                84 -> {
                    // split screen (web/PageSplit.kt): pick the other half, or the split's own choices
                    webViewActivity.closeMenuDialogs()
                    webViewActivity.showSplitSheet()
                    return
                }

                85 -> {
                    // tab previews (web/TabBarPreviews.kt): the tab bar opens into page pictures
                    webViewActivity.closeMenuDialogs()
                    TabBarPreviews.toggle(webViewActivity)
                    return
                }

                86 -> {
                    // this tab's history (web/TabTrail.kt): the pages it went through, to jump along
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                        ch.opumlabs.opumbrowser.ui.browser.TabTrailSheet.show(webViewActivity) {
                            webViewActivity.mainHandler?.post { if (!webViewActivity.isClosing) webViewActivity.runMenuItem(null, 3) }
                        }
                    }
                    return
                }

                74 -> {
                    // Workspaces: pick Main, a workspace or a new one (WorkspaceSheet)
                    webViewActivity.closeMenuDialogs()
                    if (!webViewActivity.isClosing) ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.show(webViewActivity)
                    return
                }

                73 -> {
                    webViewActivity.currentPage?.let { currentPage ->
                        val url = currentPage.url
                        if (url.isNullOrEmpty() || START_URL == url || "about:blank" == url) {
                            showToast(webViewActivity, AppR.string.not_supported_page)
                        } else {
                            webViewActivity.closeMenuDialogs()
                            webViewActivity.startAreaPicker(false)
                        }
                    }
                }
            }

        }
    }
}

internal fun pasteMenuUrlTask(webViewActivity: WebViewActivity): Runnable {
    fun openMenuUrlStep(url: String?) {
        val urlEmpty = url.isNullOrEmpty()
        if (urlEmpty) {
            showToast(webViewActivity, AppR.string.empty)
            return
        }
        webViewActivity.closeMenuDialogs()
        webViewActivity.openInCurrentPage(url, null)
    }
    return Runnable {
        val clipText = FileNames.clipboardText(webViewActivity.appContext)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { openMenuUrlStep(clipText) }
    }
}

internal fun offerAreaMenuTask(webViewActivity: WebViewActivity) {
    if (BrowserSettings.areaBlock.value) {
        if (webViewActivity.longPressState.longPressPending || webViewActivity.longPressState.longPressHandled || webViewActivity.dialogsState.urlLinkDialog != null || webViewActivity.dialogsState.actionMode != null) return
        val page = webViewActivity.currentPage ?: return
        page.swipeTouch = true
        if (webViewActivity.isClosing || webViewActivity.areaState.areaMenuBusy) {
            return
        }
        webViewActivity.areaState.areaMenuJob = webViewActivity.startJob {
            webViewActivity.nextTurn()
            webViewActivity.addAreaMenu()
        }
    }
}

internal fun clearRecentClick(webViewActivity: WebViewActivity): View.OnClickListener {
    fun showClearRecent() {
        if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
            return
        }
        webViewActivity.dialogsState.clearRecentDialog?.let { dialogSetMsg ->
            dialogSetMsg.dismiss()
            webViewActivity.dialogsState.clearRecentDialog = null
        }
        val clearRecentDialog = DialogSetMsg(
            webViewActivity,
            true,
            AppR.string.recent_delete,
            AppR.string.delete,
            0,
            dialogMsgListener(webViewActivity)
        )
        webViewActivity.dialogsState.clearRecentDialog = clearRecentDialog
        clearRecentDialog.setOnDismissListener(clearRecentDialogDismissed(webViewActivity))
    }
    return View.OnClickListener { view ->
        if (webViewActivity.webCoord == null || webViewActivity.isAnyDialogOpen()) {
            return@OnClickListener
        }
        webViewActivity.pageState.addressEditStarted = false
        webViewActivity.pageBars.setAddressEditing(false)
        webViewActivity.webCoord?.post { showClearRecent() }
    }
}

internal fun mainMenuItemDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    fun menuDismissUrl() {
        val mainMenuItemDismissUrl = webViewActivity.dialogsState.mainMenuItemDismissUrl
        webViewActivity.dialogsState.mainMenuItemDismissUrl = null
        webViewActivity.updateFileUrl(mainMenuItemDismissUrl)
    }
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeBookmarksDialog()
        webViewActivity.currentPage?.let { currentPage ->
            webViewActivity.dialogsState.mainMenuItemDismissUrl = currentPage.url
            webViewActivity.runInBackground(Runnable { menuDismissUrl() })
        }
        notifyBookUpdate(webViewActivity.appContext, false)
    }
}
