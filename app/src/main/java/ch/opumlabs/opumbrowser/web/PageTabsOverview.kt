package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.graphics.Bitmap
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
import ch.opumlabs.opumbrowser.dialog.ListTabListener
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabOverview
import java.util.ArrayList

// The tab overview (full screen and mini): opening and closing it, and what it reports back.

fun PageTabs.tabListDialogDismiss(): DialogInterface.OnDismissListener {
    val webViewActivity = wa
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeTabGroupDeleteDialog()
    }
}

fun PageTabs.tabOverviewListener(): ListTabListener {
    fun applyOverviewStep(apply: Boolean, items: ArrayList<WebTabItem?>?, position: Int, secret: Boolean) {
        val webViewActivity = wa
        val secretMode = SyncSettings.secretMode.value
        val tabItems = items
        if (secretMode == secret) {
            if (apply) {
                webViewActivity.pageTabs.applyTabList(position, tabItems)
                return
            } else {
                webViewActivity.selectTab(position, false)
                return
            }
        }
        if (apply) {
            webViewActivity.pageTabs.setTabList(tabItems, position)
        }
        if (secret) {
            PrefSync.currentSecretIndex = position
        } else {
            SyncSettings.editLocal { set(SyncSettings.normalIndex, position) }
        }
        webViewActivity.switchSecretMode(secret)
    }
    fun reloadForModeStep(secret: Boolean, items: ArrayList<WebTabItem?>?, tabIndex: Int, secretMode: Boolean) {
        val webViewActivity = wa
        webViewActivity.pageTabs.reloadTabsForMode(secret, items, tabIndex, secretMode)
    }
    return object : ListTabListener {
        override fun newTabInGroup(tabs: ArrayList<WebTabItem?>?, position: Int, groupId: Long, groupName: String?, groupColor: Int) {
            wa.addTabToGroupFromOverview(tabs, position, groupId, groupName, groupColor)
        }

        override fun onClose(isSecret: Boolean, tabs: ArrayList<WebTabItem?>?, position: Int, isLast: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.closeTabOverview()
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { reloadForModeStep(isSecret, tabs, position, isLast) }
        }

        override fun barHeight(): Int {
            val webBody = wa.pageState.webBody ?: return 0
            return webBody.rectWidth
        }

        override fun refreshBar() {
            wa.tabsState.tabBar?.notifyAllTabs()
        }

        override fun applyList(position: Int, tabs: ArrayList<WebTabItem?>?) {
            wa.pageTabs.applyTabList(position, tabs)
        }

        override fun selectTab(isSecret: Boolean, tabs: ArrayList<WebTabItem?>?, position: Int, isNew: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.closeTabOverview()
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { applyOverviewStep(isSecret, tabs, position, isNew) }
        }
    }
}

fun PageTabs.miniTabOverviewListener(): ListTabListener {
    fun applyMiniOverviewStep(apply: Boolean, items: ArrayList<WebTabItem?>?, position: Int, secret: Boolean) {
        val webViewActivity = wa
        val secretMode = SyncSettings.secretMode.value
        val tabItems = items
        if (secretMode == secret) {
            if (apply) {
                webViewActivity.pageTabs.applyTabList(position, tabItems)
                return
            } else {
                webViewActivity.selectTab(position, false)
                return
            }
        }
        if (apply) {
            webViewActivity.pageTabs.setTabList(tabItems, position)
        }
        if (secret) {
            PrefSync.currentSecretIndex = position
        } else {
            SyncSettings.editLocal { set(SyncSettings.normalIndex, position) }
        }
        webViewActivity.switchSecretMode(secret)
    }
    fun reloadMiniForModeStep(secret: Boolean, items: ArrayList<WebTabItem?>?, tabIndex: Int, secretMode: Boolean) {
        val webViewActivity = wa
        webViewActivity.pageTabs.reloadTabsForMode(secret, items, tabIndex, secretMode)
    }
    return object : ListTabListener {
        override fun newTabInGroup(tabs: ArrayList<WebTabItem?>?, position: Int, groupId: Long, groupName: String?, groupColor: Int) {
            wa.addTabToGroupFromOverview(tabs, position, groupId, groupName, groupColor)
        }

        override fun onClose(isSecret: Boolean, tabs: ArrayList<WebTabItem?>?, position: Int, isLast: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.closeMiniTabOverview()
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { reloadMiniForModeStep(isSecret, tabs, position, isLast) }
        }

        override fun barHeight(): Int {
            val webBody = wa.pageState.webBody ?: return 0
            return webBody.rectWidth
        }

        override fun refreshBar() {
            wa.tabsState.tabBar?.notifyAllTabs()
        }

        override fun applyList(position: Int, tabs: ArrayList<WebTabItem?>?) {
            wa.pageTabs.applyTabList(position, tabs)
        }

        override fun selectTab(isSecret: Boolean, tabs: ArrayList<WebTabItem?>?, position: Int, isNew: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.closeMiniTabOverview()
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { applyMiniOverviewStep(isSecret, tabs, position, isNew) }
        }
    }
}

fun PageTabs.showTabOverview() {
    with(wa) {
        if (tabsState.gestureDetector == null || currentPage == null || isClosing || isAnyDialogOpen() || overviewCapturing) return
        // first pictures of the page and the bars as they are now: the zoom and the current card show the page
        // (2026-11-27), and the bars slide away while it shrinks (2026-12-13)
        val page = currentPage
        val tab = tabItemAt(currentTabIndex)
        if (ZoneSettings.tabListType.value != 2 && !tabsState.restarting && !isExiting && page != null && !page.blank.blankPending && tab != null) {
            overviewCapturing = true
            captureSplitSide()
            copyForOverview(page, bars = barsState.barScroll?.canSlideAway() == true) { picture, bars ->
                overviewCapturing = false
                if (isFinishing || isDestroyed || isClosing || isAnyDialogOpen()) return@copyForOverview
                if (picture != null) storeTabPicture(tab, picture)
                openTabOverview(picture, bars) { if (bars.isNotEmpty()) barsAwayUnderOverview(page, tab) }
            }
            return
        }
        openTabOverview(null, emptyList()) {}

    }
}

/**
 * Opens the tab overview; [picture] is the current page's fresh picture, or null (then the queued capture runs), [bars]
 * the browser bars' pictures to slide away. [covered] runs once the overview covers the screen.
 */
fun PageTabs.openTabOverview(picture: android.graphics.Bitmap?, bars: List<BarPicture>, covered: () -> Unit) {
    with(wa) {
        closeTabOverview()
        var fastList = false
        closeSnackbar(false)
        val miniMode = ZoneSettings.tabMiniMode.value
        tabsState.tabOverviewAnim = miniMode
        if (miniMode && ZoneSettings.tabListType.value == 0) {
            fastList = true
        }
        tabsState.tabOverviewFast = fastList
        if (picture != null) {
            if (!isExiting) tabsState.currentFrame?.let { ReloadCover.take(it) }
        } else {
            captureTabPreview(currentTabIndex)
        }
        // a switch to another space from the overview shows this space's screen when it is opened again
        SpaceCover.takeOnOverview(this)
        if (!tabsState.tabOverviewAnim) {
            pausePage()
        }
        val overview = ComposeTabOverview(this, tabsState.tabItems, this.pageTabs.tabOverviewListener(), currentPicture = picture, barPictures = bars, onCovered = covered)
        tabsState.composeOverview = overview
        overview.setOnDismissListener { dialogInterface ->
            barsBackFromOverview()
            tabsState.composeOverview = null
            tabOverviewDismissed(this).onDismiss(dialogInterface)
        }

    }
}

fun PageTabs.showMiniTabOverview() {
    with(wa) {
        if (tabsState.gestureDetector == null || currentPage == null || isClosing || isAnyDialogOpen()) {
            return
        }
        closeMiniTabOverview()
        closeSnackbar(false)
        val miniMode = ZoneSettings.tabMiniMode.value
        tabsState.tabOverviewAnim = miniMode
        tabsState.tabOverviewFast = miniMode && ZoneSettings.tabListType.value == 0
        captureTabPreview(currentTabIndex)
        SpaceCover.takeOnOverview(this)
        val landscape = isLandscapeScreen()
        val dialogTheme = if (landscape) 0 else AppR.style.DialogExpandTheme
        if (!tabsState.tabOverviewAnim) {
            pausePage()
        }
        val overview = ComposeTabOverview(this, tabsState.tabItems, this.pageTabs.miniTabOverviewListener(), mini = true)
        tabsState.composeOverview = overview
        overview.setOnDismissListener { dialogInterface ->
            tabsState.composeOverview = null
            miniTabOverviewDismissed(this).onDismiss(dialogInterface)
        }

    }
}

fun PageTabs.closeTabOverview() {
    with(wa) {
        resumePausedPage()
        val overview = tabsState.composeOverview ?: return
        tabsState.composeOverview = null
        overview.dismiss()

    }
}

fun PageTabs.closeMiniTabOverview() {
    with(wa) {
        resumePausedPage()
        val overview = tabsState.composeOverview ?: return
        tabsState.composeOverview = null
        overview.dismiss()

    }
}

/** The bars that went away for the tab overview ([barsAwayUnderOverview]) slide back in (once). */
fun WebViewActivity.barsBackFromOverview() {
    if (!barsState.awayForOverview) return
    barsState.awayForOverview = false
    barsState.barScroll?.setExpanded(true)
}
