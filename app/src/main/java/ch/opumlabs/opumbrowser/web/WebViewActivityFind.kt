
package ch.opumlabs.opumbrowser.web

import android.view.View

import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.main.MainApp
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.web.WebViewActivity

/*
 * The browser activity's page-margin handling while the keyboard or the find bar ([PageFind]) is up, plus selecting a
 * tab and reloading the page.
 */

fun WebViewActivity.applyFindBarMargin() {
    if (quickState.editingAddress || onStartPage) {
        return
    }
    val keyboardBottomMargin = this.barsState.keyboardBottomMargin
    val webCoord = this.webCoord
    val layoutParams: RelativeLayout.LayoutParams? = if (webCoord != null) (webCoord.layoutParams as RelativeLayout.LayoutParams?) else null
    if (webCoord != null && layoutParams != null && layoutParams.bottomMargin != keyboardBottomMargin) {
        layoutParams.bottomMargin = keyboardBottomMargin
        this.webCoord?.requestLayout()
    }
    if (this.barsState.keyboardBottomMargin != 0) {
        if (pageFind.typing) return
        val height = barsState.keyboardInset - pageFind.heightAboveKeyboard
        if (gestureState.touchDownY + MainApp.dp40 < height) return
        val handler = mainHandler ?: return
        handler.postDelayed(Runnable { findScrollToTouch(this) }, 200L)
    }
}

fun WebViewActivity.updateBottomBarForKeyboard() {
    val bottomBarFrame = this.barsState.bottomBarFrame ?: return
    if (!barsState.keyboardOpen) {
        if (tabsState.barsLock == BarsLock.NONE) {
            bottomBarFrame.setVisibility(View.VISIBLE)
        }
    } else if (quickState.editingAddress) {
        bottomBarFrame.setVisibility(View.GONE)
    } else if (!pageFind.isOpen) {
        bottomBarFrame.setVisibility(View.GONE)
    } else if (isSingleBarMode()) {
        this.barsState.bottomBarFrame?.setVisibility(View.GONE)
    }
}

fun WebViewActivity.restorePageBottomMargin() {
    if (!BrowserSettings.fixBot.value || quickState.editingAddress || onStartPage || pageFind.isOpen || isAnyDialogOpen()) {
        return
    }
    if (barsState.keyboardOpen) {
        barsState.findBarMargin = 0
        setPageBottomMargin(0)
        return
    }
    val findBarMargin = barsState.findBarMargin
    if (findBarMargin != 0) {
        setPageBottomMargin(findBarMargin)
        barsState.findBarMargin = 0
    }
}

fun WebViewActivity.selectTab(currentTabIndex: Int, select: kotlin.Boolean) {
    if (tabsState.currentFrame == null || currentPage == null) return
    val tabs = tabsState.tabItems ?: return
    if (currentTabIndex < 0 || currentTabIndex >= tabs.size || tabsState.selectTabBusy) return
    closeLoginFillBar()
    finishProgress()
    pageFind.exit(true)
    val changed = this.currentTabIndex != currentTabIndex
    this.currentTabIndex = currentTabIndex
    pageTabs.clampTabIndex()
    val activity = this
    if (!changed) {
        tabsState.selectTabJob = startJob {
            nextTurn()
            pageTabs.reloadTabViews(selectTabShownListener(activity, select))
        }
        return
    }
    if (barsState.keyboardOpen && !barsState.addressEditAfterAdd) {
        hideKeyboard()
    }
    currentPage?.setWebViewClient(ch.opumlabs.opumbrowser.main.MainUtil.quietWebClient)
    currentPage?.webChromeClient = null
    currentPage?.setDownloadListener(null)
    hidePageOverlays(true)
    tabsState.selectTabJob = startJob {
        nextTurn()
        WebViewActivity.pauseMedia(currentPage)
        nextTurn()
        WebViewActivity.pauseWebView(currentPage)
        nextTurn()
        pageTabs.reloadTabViews(selectTabShownListener(activity, false))
    }
}


fun WebViewActivity.reloadPage() {
    if (currentPage != null) {
        translateState.transRequested = false
        hidePageOverlays(true)
        stopTts()
        if (currentPage?.prepareReload() == true || pageState.pageUrl.isNullOrEmpty()) {
            return
        }
        currentPage?.openUrl(pageState.pageUrl, null)
    }
}

