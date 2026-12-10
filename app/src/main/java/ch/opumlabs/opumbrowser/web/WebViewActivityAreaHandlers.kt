package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.webkit.ValueCallback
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
import ch.opumlabs.opumbrowser.dialog.DialogEditArea
import ch.opumlabs.opumbrowser.dialog.DialogEditArea.EditAreaListener
import ch.opumlabs.opumbrowser.dialog.DialogGuideArea
import ch.opumlabs.opumbrowser.dialog.DialogGuideArea.DialogAreaListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.PageScripts.areaMultiJs
import ch.opumlabs.opumbrowser.main.PageScripts.areaScriptJs
import ch.opumlabs.opumbrowser.main.PageScripts.areaUpScript
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectOverlayJs
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.wview.WebAreaMenu
import ch.opumlabs.opumbrowser.wview.WebAreaMenu.WebAreaMenuListener
import ch.opumlabs.opumbrowser.wview.WebAreaView
import ch.opumlabs.opumbrowser.wview.WebAreaView.WebAreaListener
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

internal fun areaToolbarListener(webViewActivity: WebViewActivity): WebAreaListener {
    return object : WebAreaListener {
        override fun onClose() {
            // watch mode: the watch sheet comes back
            webViewActivity.watchPickClosed()
            webViewActivity.hidePageOverlays(true)
        }

        override fun onDone() {
            if (webViewActivity.areaState.areaToolbar == null) return
            // watch mode (Watch this page): the picked part goes to the watch sheet, not to the block editor
            if (webViewActivity.areaState.watchPick != null) {
                webViewActivity.watchPartPicked()
                return
            }
            val page = webViewActivity.currentPage ?: return
            page.evaluateJavascript(
                "(function(){if(!window.sbcmd)return null;var cmd=window.sbcmd;var eles=window.sbattr;if(eles){eles.forEach((ele)=>{if(!ele)ele='null';cmd+='!@!'+ele;});}return cmd;})();",
                areaResultCallback(webViewActivity)
            )
        }

        override fun onMultiToggled() {
            if (webViewActivity.areaState.areaToolbar != null) {
                evalJs(webViewActivity.currentPage, areaMultiJs(ReadSettings.areaMulti.value), true)
            }
        }

        override fun onHelp() {
            if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
                return
            }
            webViewActivity.dialogsState.areaPickGuideDialog?.let { dialogGuideArea ->
                dialogGuideArea.dismiss()
                webViewActivity.dialogsState.areaPickGuideDialog = null
            }
            val pickGuide =
                DialogGuideArea(webViewActivity, 0, areaPickGuideListener(webViewActivity))
            webViewActivity.dialogsState.areaPickGuideDialog = pickGuide
            pickGuide.setOnDismissListener(areaPickGuideDismissed(webViewActivity))
            webViewActivity.dialogsState.areaPickGuideDialog?.pickMode = true
        }
    }
}

internal fun areaReinjectScript(wa: WebViewActivity, areaPageTouchBusy: Boolean = false) {
    val webViewActivity = wa
    if (webViewActivity.areaState.areaToolbar == null || areaPageTouchBusy) {
        return
    }
    evalJs(webViewActivity.currentPage, PageScripts.areaUpScript(), true)
}

internal fun areaResultCallback(webViewActivity: WebViewActivity): ValueCallback<String> {
    fun areaResult() {
        val url: String?
        val areaResultCallbackText = webViewActivity.areaState.areaResultCallbackText
        webViewActivity.areaState.areaResultCallbackText = null
        if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
            return
        }
        if (areaResultCallbackText.isNullOrEmpty()) {
            url = null
        } else {
            val areaText = unescapeJavaText(stripQuotes(areaResultCallbackText))
            if (areaText.isNullOrEmpty() || "null" == areaText || "undefined" == areaText) {
                url = null
            } else {
                url = areaText
            }
        }
        if (url.isNullOrEmpty()) {
            showToast(webViewActivity, AppR.string.backup_target)
            return
        }
        webViewActivity.dialogsState.editAreaDialog?.let { dialogEditArea ->
            dialogEditArea.dismiss()
            webViewActivity.dialogsState.editAreaDialog = null
        }
        val editAreaDialog = DialogEditArea(
            webViewActivity,
            webViewActivity.pageState.pageUrl,
            webViewActivity.pageState.pageHost,
            url,
            webViewActivity.translateState.transState == TranslateState.DETECTED && webViewActivity.translateState.transReady,
            editAreaListener(webViewActivity)
        )
        webViewActivity.dialogsState.editAreaDialog = editAreaDialog
        editAreaDialog.setOnDismissListener(editAreaDialogDismissed(webViewActivity))
    }
    return object : ValueCallback<String> {
        override fun onReceiveValue(value: String?) {
            val result = value
            if (webViewActivity.areaState.areaToolbar != null) {
                webViewActivity.areaState.areaResultCallbackText = result
                val webCoord = webViewActivity.webCoord ?: return
                webCoord.post { areaResult() }
            }
        }
    }
}

internal fun areaPickGuideListener(webViewActivity: WebViewActivity): DialogAreaListener {
    return object : DialogAreaListener {
        override fun onPick() {
            webViewActivity.dialogsState.areaPickGuideDialog?.let { dialogGuideArea ->
                dialogGuideArea.dismiss()
                webViewActivity.dialogsState.areaPickGuideDialog = null
            }
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
            val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.PopupSettingsActivity::class.java)
            intent.putExtra("EXTRA_NOTI", true)
            intent.putExtra("EXTRA_INDEX", 3)
            intent.putExtra("EXTRA_PATH", checkedUrl)
            webViewActivity.launchExternalForResult(intent, RequestCode.CLEAN_SETTINGS)
        }

        override fun onHelp() {
            val dialogGuideArea: DialogGuideArea? = if (webViewActivity.isClosing) null else webViewActivity.dialogsState.areaResizeGuideDialog
            if (webViewActivity.isClosing || dialogGuideArea != null) {
                return
            }
            val resizeGuide = DialogGuideArea(webViewActivity, 1, null)
            webViewActivity.dialogsState.areaResizeGuideDialog = resizeGuide
            resizeGuide.setOnDismissListener(areaResizeGuideDismissed(webViewActivity))
        }
    }
}

internal fun areaPickGuideDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.areaPickGuideDialog?.let { dialogGuideArea ->
            dialogGuideArea.dismiss()
            webViewActivity.dialogsState.areaPickGuideDialog = null
        }
    }
}

internal fun areaResizeGuideDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.areaResizeGuideDialog?.let { dialogGuideArea ->
            dialogGuideArea.dismiss()
            webViewActivity.dialogsState.areaResizeGuideDialog = null
        }
    }
}

internal fun editAreaDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.editAreaDialog?.let { dialogEditArea ->
            dialogEditArea.dismiss()
            webViewActivity.dialogsState.editAreaDialog = null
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

@android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
internal fun removeAreaToolbar(webViewActivity: WebViewActivity) {
    val webAreaView = webViewActivity.areaState.areaToolbar ?: return
    webAreaView.release()
    webViewActivity.pageState.webBody?.removeView(webViewActivity.areaState.areaToolbar)
    webViewActivity.areaState.areaToolbar = null
    webViewActivity.areaState.watchPick = null
    webViewActivity.currentPage?.setOnTouchListener(null)
}

/** Turns on area selection: the page script in the background, then the page's touch handler on the next turn. */
@android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
internal fun WebViewActivity.startAreaSelect() {
    val activity = this
    areaState.areaSelectJob = startJob {
        inBackground {
            if (activity.areaState.areaToolbar != null) {
                val areaJs = areaScriptJs(activity.dialogsState.areaToolbarOn)
                if (activity.areaState.areaToolbar != null) {
                    evalJs(activity.currentPage, areaJs, true)
                }
            }
        }
        nextTurn()
        val page: WebNestView? = if (areaState.areaToolbar != null) currentPage else null
        if (areaState.areaToolbar != null && page != null) {
            page.setOnTouchListener(areaPageTouch(activity))
        }
    }
}

internal fun areaPageTouch(webViewActivity: WebViewActivity): OnTouchListener {
    return object : OnTouchListener {
        @android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
        override fun onTouch(view: View?, event: MotionEvent?): Boolean {
            if (event == null) {
                return false
            }
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                if (webViewActivity.areaState.areaToolbar != null) {
                    evalJs(webViewActivity.currentPage, "window.sbtouch=true;", true)
                    return false
                }
            } else if (actionMasked == MotionEvent.ACTION_UP) {
                if (webViewActivity.areaState.areaToolbar != null) {
                    webViewActivity.webCoord?.let { webCoord ->
                        webCoord.postDelayed({ areaReinjectScript(webViewActivity, areaPageTouchBusy = true) }, 200L)
                        return false
                    }
                }
            }
            return false
        }
    }
}

internal fun editAreaListener(webViewActivity: WebViewActivity): EditAreaListener {
    return object : EditAreaListener {
        override fun onApply(host: String?, cmd: String?, script: String?) {
            if (cmd.isNullOrEmpty()) {
                return
            }
            // the element picker saved a user rule: the uBlock Origin-compatible engine picks it up
            ch.opumlabs.opumbrowser.web.filter.UboFilter.onListsChanged(webViewActivity.appContext)
            evalJs(webViewActivity.currentPage, script, true)
        }
    }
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

/** Adds the area toolbar to the page body and places it one turn later, once it is measured. */
internal suspend fun WebViewActivity.addAreaToolbar() {
    val webBody = pageState.webBody
    if (areaState.areaToolbar != null || webBody == null || videoFrame != null) {
        return
    }
    try {
        val webAreaView = WebAreaView(this)
        areaState.areaToolbar = webAreaView
        webAreaView.setVisibility(View.INVISIBLE)
        areaState.areaToolbar?.setFltListener(areaToolbarListener(this))
        webBody.addView(webAreaView, webAreaView.getViewWidth(), webAreaView.getViewHeight())
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityAreaHandlers.addAreaToolbar", e)
        return
    }
    nextTurn()
    placeAreaToolbar(this)
}

fun WebViewActivity.addAreaToolbar(openFlag: kotlin.Boolean) {
    if (isClosing || areaState.areaToolbar != null || pageState.webBody == null || videoFrame != null || areaState.areaToolbarBusy) {
        return
    }
    dialogsState.areaToolbarOn = (openFlag) == true
    areaState.areaToolbarJob = startJob {
        nextTurn()
        addAreaToolbar()
    }
}

internal fun areaMenuListener(webViewActivity: WebViewActivity): WebAreaMenuListener {
    return object : WebAreaMenuListener {
        override fun onClear() {
            webViewActivity.tabsState.touchDownX = webViewActivity.areaState.areaMenuX.toFloat()
            webViewActivity.gestureState.touchDownY = webViewActivity.areaState.areaMenuY.toFloat()
            webViewActivity.addAreaToolbar(true)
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

internal fun placeAreaToolbar(webViewActivity: WebViewActivity) {
    val touchX: Int
    val touchY: Int
    webViewActivity.areaState.areaToolbar?.let { webAreaView ->
        if (webViewActivity.dialogsState.areaToolbarOn) {
            touchX = webViewActivity.tabsState.touchDownX.toInt()
            touchY = webViewActivity.gestureState.touchDownY.toInt()
        } else {
            touchX = -1234
            touchY = -1234
        }
        webAreaView.placeIn(webViewActivity.pageState.webBody, touchX, touchY)
        webViewActivity.areaState.areaToolbar?.setVisibility(View.VISIBLE)
    }
    if (webViewActivity.areaState.areaToolbar != null) {
        webViewActivity.startAreaSelect()
    }
}
