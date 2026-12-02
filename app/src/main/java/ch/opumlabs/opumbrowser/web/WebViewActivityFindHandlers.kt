
package ch.opumlabs.opumbrowser.web

import android.view.View

import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebViewActivity

/*
 * What happens when the keyboard opens or closes: the bars, the page margin, the find bar ([PageFind]) and the
 * one-time login-form check.
 */

internal fun keyboardRelayout(wa: WebViewActivity): Runnable {
    fun updateBottomBarForKeyboardTask(): Runnable {
        fun updateBars() {
            val webViewActivity = wa
            if (webViewActivity.barsState.keyboardOpen) {
                return
            }
            webViewActivity.updateBottomBarForKeyboard()
            if (wa.pageFind.isOpen && !wa.pageFind.inTopBar) wa.pageFind.closeIfEmpty()
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.pageBars.updateKeyboardState()
            webViewActivity.pageBars.layoutBars()
            webViewActivity.applyFindBarMargin()
            webViewActivity.restorePageBottomMargin()
            if (webViewActivity.barsState.keyboardOpen) return@Runnable
            val handler = webViewActivity.mainHandler ?: return@Runnable
            handler.post { updateBars() }
        }
    }
    return Runnable {
        val handMode = TtsSettings.handMode.value
        val webViewActivity = wa
        if (handMode) {
            webViewActivity.applyTopInset(!webViewActivity.barsState.keyboardOpen)
        }
        if (webViewActivity.barsState.keyboardOpen) {
            webViewActivity.updateBottomBarForKeyboard()
            if (!webViewActivity.quickState.editingAddress && !webViewActivity.securityState.loginFormChecked) {
                webViewActivity.securityState.loginFormChecked = true
                webViewActivity.checkSavePassword()
            }
            webViewActivity.hideFloatingButtons()
        } else {
            if (webViewActivity.pageFind.inTopBar) webViewActivity.pageFind.closeIfEmpty()
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(updateBottomBarForKeyboardTask())
    }
}

internal fun findScrollToTouch(webViewActivity: WebViewActivity) {
    val page = webViewActivity.currentPage ?: return
    val height = webViewActivity.barsState.keyboardInset - webViewActivity.pageFind.heightAboveKeyboard
    page.scrollTo(
        0,
        page.scrollY - (height - ((webViewActivity.gestureState.touchDownY + MainApp.dp48).toInt()))
    )
}

internal fun showBottomBarFrame(webViewActivity: WebViewActivity) {
    if (!webViewActivity.quickState.editingAddress && !webViewActivity.pageFind.isOpen && webViewActivity.tabsState.barsLock == BarsLock.NONE) {
        val webCoord = webViewActivity.webCoord
        if (!webViewActivity.barsState.keyboardOpen || webCoord == null || webCoord.paddingBottom == 0) {
            webViewActivity.barsState.bottomBarFrame?.setVisibility(View.VISIBLE)
        }
    }
}

