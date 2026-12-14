package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.content.Intent
import android.view.View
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
import ch.opumlabs.opumbrowser.ui.browser.OverlayParams
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectOverlayJs
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.wview.WebAreaMenu
import ch.opumlabs.opumbrowser.wview.WebAreaMenu.WebAreaMenuListener
import java.lang.Exception

internal fun allowPopupDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.allowPopupDialog?.let { dialogAllowPopup ->
            dialogAllowPopup.dismiss()
            webViewActivity.dialogsState.allowPopupDialog = null
        }
    }
}

internal fun blockLinkDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.blockLinkDialog?.let { dialogBlockLink ->
            dialogBlockLink.dismiss()
            webViewActivity.dialogsState.blockLinkDialog = null
        }
    }
}

internal fun blockImageDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.blockImageDialog?.let { dialogBlockImage ->
            dialogBlockImage.dismiss()
            webViewActivity.dialogsState.blockImageDialog = null
        }
    }
}

internal fun comicDetectScript(webViewActivity: WebViewActivity) {
    val selector: String?
    val hitomi = webViewActivity.miscState.comicHitomiPage
    if (hitomi) {
        selector = if (hitomi) "div[class='mobile-navbar-inner']" else null
    } else {
        selector = "span[class='page-desc']"
    }
    if (selector == null) {
        return
    }
    val script = JsAssets.fill(
        "comic_detect",
        "selector" to selector,
        "captchaCheck" to if (hitomi) "" else "if(ele.parentNode.innerHTML.includes('Captcha'))return true;",
        "kind" to if (hitomi) "1" else "0"
    )
    evalJs(webViewActivity.currentPage, script, true)
}

internal fun pageAdScripts(webViewActivity: WebViewActivity) {
    val currentPage = webViewActivity.currentPage ?: return
    if (TtsSettings.checkOver.value != 0) {
        injectOverlayJs(currentPage)
    }
    if (webViewActivity.onStartPage || !BrowserSettings.adsBlock.value) return
    val page = webViewActivity.currentPage ?: return
    page.blocking.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost)
}

internal fun WebViewActivity.stopAreaPicker() {
    val picker = areaState.areaPicker ?: return
    areaState.areaPicker = null
    areaState.watchPick = null
    picker.stop()
    floatingState.overlays?.removeView(picker.bar)
}

/** Shows the area menu at the touch point (a new menu is placed one turn later, once it is measured). */
internal suspend fun WebViewActivity.addAreaMenu() {
    val body = pageState.webBody ?: return
    if (videoFrame != null) return
    val x = tabsState.touchDownX.toInt()
    val y = gestureState.touchDownY.toInt()
    areaState.areaMenuX = x
    areaState.areaMenuY = y
    areaState.areaMenu?.let { webAreaMenu ->
        webAreaMenu.show(body, x, y)
        return
    }
    try {
        val areaMenu = WebAreaMenu(this)
        areaState.areaMenu = areaMenu
        areaMenu.setVisibility(View.INVISIBLE)
        areaState.areaMenu?.setFltListener(areaMenuListener(this))
        body.addView(areaMenu, areaMenu.getViewWidth(), areaMenu.getViewHeight())
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityAreaHandlers.addAreaMenu", e)
        return
    }
    nextTurn()
    placeAreaMenu(this)
}

/**
 * Starts picking a part of the page, to hide it or (with [WebAreaState.watchPick]) to watch it. [pressed]: at the place
 * of the long press that opened the menu.
 */
fun WebViewActivity.startAreaPicker(pressed: Boolean) {
    val page = currentPage ?: return
    val overlays = floatingState.overlays ?: return
    if (isClosing || areaState.areaPicker != null || videoFrame != null) return
    val draft = areaState.watchPick
    val picker = AreaPicker(
        this, page = { currentPage }, address = { Pair(pageState.pageUrl, pageState.pageHost) },
        onWatch = if (draft == null) null else { css -> watchPartPicked(css) },
        onClose = {
            // watch mode: the watch sheet comes back
            watchPickClosed()
            hidePageOverlays(true)
        },
    )
    areaState.areaPicker = picker
    val bar = picker.bar
    val params = OverlayParams(-1, -2)
    var moved = 0f
    params.place = { w, h ->
        val lowest = h - ScreenUtil.bottomInsetTotal() - bar.measuredHeight
        val highest = minOf(ScreenUtil.topBarHeight(), lowest)
        moved = moved.coerceIn((highest - lowest).toFloat(), 0f)
        Pair((w - bar.measuredWidth) / 2, lowest + moved.toInt())
    }
    bar.onDrag = { moved += it; overlays.relayout(bar) }
    overlays.addCoordView(bar, params)
    val at = IntArray(2)
    val body = IntArray(2)
    page.getLocationInWindow(at)
    webCoord?.getLocationInWindow(body)
    picker.start(pressed, tabsState.touchDownX + body[0] - at[0], gestureState.touchDownY + body[1] - at[1])
}

internal fun areaMenuListener(webViewActivity: WebViewActivity): WebAreaMenuListener {
    return object : WebAreaMenuListener {
        override fun onClear() {
            webViewActivity.tabsState.touchDownX = webViewActivity.areaState.areaMenuX.toFloat()
            webViewActivity.gestureState.touchDownY = webViewActivity.areaState.areaMenuY.toFloat()
            webViewActivity.startAreaPicker(true)
        }

        override fun onSettings() {
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.PopupSettingsActivity::class.java)
            intent.putExtra("EXTRA_NOTI", true)
            intent.putExtra("EXTRA_INDEX", 6)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.launchExternalForResult(intent, RequestCode.CLEAN_SETTINGS)
        }
    }
}

internal fun placeAreaMenu(webViewActivity: WebViewActivity) {
    webViewActivity.areaState.areaMenu?.let { webAreaMenu ->
        webAreaMenu.place(webViewActivity.pageState.webBody, webViewActivity.areaState.areaMenuX, webViewActivity.areaState.areaMenuY)
        webViewActivity.areaState.areaMenu?.setVisibility(View.VISIBLE)
    }
}
