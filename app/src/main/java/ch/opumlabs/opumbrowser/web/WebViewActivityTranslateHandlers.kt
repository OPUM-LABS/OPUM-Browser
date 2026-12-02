package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.speech.tts.TextToSpeech
import android.view.View
import android.webkit.URLUtil
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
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
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransLangListener
import ch.opumlabs.opumbrowser.dialog.DialogViewTrans
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.main.AppIntents.openCustomTab
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainTransNews.TransNewsListener
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalLongPressJs
import ch.opumlabs.opumbrowser.main.PageScripts.hideDivsByClass
import ch.opumlabs.opumbrowser.main.PageScripts.translateWatchJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.UrlUtil.langPrefix
import ch.opumlabs.opumbrowser.main.WebData.transLangFromCookie
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.web.WebTransControl.TransCtrlListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList

/*
 * The browser activity's translate callbacks and runnables (its former inner classes),
 * now top-level classes that get the activity as `wa`. Bodies unchanged except that activity members are reached
 * through `wa`.
 */

internal fun transLangPicked(webViewActivity: WebViewActivity): TransLangListener {
    return object : TransLangListener {
        override fun onLanguage(lang: String?) {
            webViewActivity.dialogsState.transLangDialog?.let { dialogTransLang ->
                dialogTransLang.dismiss()
                webViewActivity.dialogsState.transLangDialog = null
            }
            if (webViewActivity.translateState.transState != TranslateState.DETECTED || lang.isNullOrEmpty()) {
                return
            }
            webViewActivity.runInBackground { applyTransLangTask(webViewActivity, lang) }
        }
    }
}

internal fun transLangDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.transLangDialog?.let { dialogTransLang ->
            dialogTransLang.dismiss()
            webViewActivity.dialogsState.transLangDialog = null
        }
    }
}

internal fun viewTransDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.viewTransDialog?.let { dialogViewTrans ->
            dialogViewTrans.dismiss()
            webViewActivity.dialogsState.viewTransDialog = null
        }
    }
}

internal fun newsTranslateListener(webViewActivity: WebViewActivity): TransNewsListener {
    return object : TransNewsListener {
        override fun onDone(isOk: Boolean) {
            val mainTransNews = webViewActivity.newsState.transNews ?: return
            if (!isOk) {
                mainTransNews.release()
                webViewActivity.newsState.transNews = null
            }
            webViewActivity.currentPage?.setTransLoaded(isOk)
        }

        override fun targetCount(): Int {
            val currentPage = webViewActivity.currentPage ?: return 0
            return currentPage.transPos
        }
    }
}

internal fun showSetTransDialogListener(webViewActivity: WebViewActivity): DialogApplyListener {
    return object : DialogApplyListener {
        override fun onApply() {
            val currentPage = webViewActivity.currentPage ?: return
            val url = currentPage.url
            if (url.isNullOrEmpty() || "about:blank" == url) {
                showToast(webViewActivity, AppR.string.blank_page)
                webViewActivity.translateState.lastTransLang = null
            } else if (url.startsWith("file:///")) {
                showToast(webViewActivity, AppR.string.not_supported_page)
                webViewActivity.translateState.lastTransLang = null
            } else {
                webViewActivity.onTranslateButton(AlbumSettings.transPick.value)
                webViewActivity.translateState.lastTransLang = null
            }
        }
    }
}

internal fun showTransMsgDialogListener(webViewActivity: WebViewActivity): ResultListener {
    return object : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            webViewActivity.closeTransMsgDialog()
            if (deskMode) {
                webViewActivity.detectSiteFix()
                return
            }
            val currentUrl = webViewActivity.currentPageUrl(false)
            if (URLUtil.isNetworkUrl(currentUrl)) {
                openCustomTab(webViewActivity, null, currentUrl)
            } else {
                showToast(webViewActivity, AppR.string.not_supported_page)
            }
        }
    }
}

internal fun createIntro(webViewActivity: WebViewActivity) {
    ch.opumlabs.opumbrowser.ui.onboarding.OnboardingActivity.open(webViewActivity)
}

internal fun transCtrlListener(webViewActivity: WebViewActivity): TransCtrlListener {
    return object : TransCtrlListener {
        override fun onClose() {
            webViewActivity.translateBar.close()
        }

        override fun onOriginal() {
            val currentPage = webViewActivity.currentPage
            if (currentPage != null && !currentPage.jsAdded) {
                showToast(webViewActivity, AppR.string.http_warning)
                return
            }
            if (webViewActivity.translateState.transState == TranslateState.DETECTING) {
                showToast(webViewActivity, AppR.string.wait_retry)
                return
            }
            webViewActivity.translateBar.hide()
            if (webViewActivity.translateState.transState == TranslateState.DETECTED) {
                evalConfirmJs(webViewActivity.currentPage, "restore")
            }
        }

        override fun onMenu(view: View?) {
            if (webViewActivity.dialogsState.transCtrlMenu == null) {
                webViewActivity.closeTransCtrlMenu()
                if (view != null) {
                    val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                    popMenuItems.add(PopMenuItem(0, AppR.string.setting))
                    popMenuItems.add(PopMenuItem(1, AppR.string.locale))
                    popMenuItems.add(PopMenuItem(2, AppR.string.info))
                    val transCtrlMenu = MyPopupMenu(
                        webViewActivity,
                        webViewActivity.pageState.webBody,
                        view,
                        popMenuItems,
                        AppState.darkUi,
                        transLangMenuListener(webViewActivity)
                    )
                    webViewActivity.dialogsState.transCtrlMenu = transCtrlMenu
                    webViewActivity.popupMenu = transCtrlMenu
                    val webCoord = webViewActivity.webCoord ?: return
                    webCoord.post { transCtrlMenuClosed(webViewActivity) }
                }
            }
        }

        override fun onTranslate() {
            val currentPage = webViewActivity.currentPage
            if (currentPage != null && !currentPage.jsAdded) {
                showToast(webViewActivity, AppR.string.http_warning)
                return
            }
            webViewActivity.onTranslateButton(webViewActivity.translateState.transLangCode)
            if (webViewActivity.translateState.transState == TranslateState.DETECTED && webViewActivity.translateState.transLangCode.isNullOrEmpty()) {
                showToast(webViewActivity, AppR.string.select_lang)
            }
        }
    }
}

internal fun transLangMenuListener(webViewActivity: WebViewActivity): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            webViewActivity.closeTransCtrlMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            if (id == 0) {
                webViewActivity.translateBar.hide()
                webViewActivity.translateState.transDialogFromMenu = true
                webViewActivity.showSetTransDialog()
                return true
            }
            if (id == 1) {
                webViewActivity.translateBar.close()
                if (!webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
                    webViewActivity.dialogsState.transLangDialog?.let { dialogTransLang ->
                        dialogTransLang.dismiss()
                        webViewActivity.dialogsState.transLangDialog = null
                    }
                    if (!DataTrans.instance(webViewActivity.appContext).hasLanguages() && webViewActivity.translateState.transState == TranslateState.DETECTING) {
                        showToast(webViewActivity, AppR.string.wait_retry)
                        return true
                    }
                    val transLangDialog =
                        DialogTransLang(webViewActivity, false, transLangPicked(webViewActivity))
                    webViewActivity.dialogsState.transLangDialog = transLangDialog
                    transLangDialog.setOnDismissListener(transLangDialogDismiss(webViewActivity))
                    return true
                }
            } else if (id == 2) {
                webViewActivity.translateBar.hide()
                webViewActivity.addTabInGroup(null, "https://support.google.com/translate", true, null)
            }
            return true
        }
    }
}

internal fun transCtrlMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.transCtrlMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun showTransResult(webViewActivity: WebViewActivity, transText: String? = null) {
    val actionModeMenuClickText = webViewActivity.translateState.actionModeMenuClickText
    webViewActivity.translateState.actionModeMenuClickText = null
    if (webViewActivity.currentPage != null && !webViewActivity.isClosing && !webViewActivity.isAnyDialogOpen()) {
        webViewActivity.dialogsState.viewTransDialog?.let { dialogViewTrans ->
            dialogViewTrans.dismiss()
            webViewActivity.dialogsState.viewTransDialog = null
        }
        if (transText.isNullOrEmpty() || transText == "\"\"") {
            showToast(webViewActivity, AppR.string.empty)
        } else {
            webViewActivity.stopTts()
            val viewTransDialog =
                DialogViewTrans(webViewActivity, transText, actionModeMenuClickText, webViewActivity.translateState.transLangCode)
            webViewActivity.dialogsState.viewTransDialog = viewTransDialog
            viewTransDialog.setOnDismissListener(viewTransDialogDismiss(webViewActivity))
        }
    }
    webViewActivity.finishActionMode()
}

internal fun applyTransLangTask(outer: WebViewActivity, lang: String?) {
    evalLongPressJs(outer.currentPage, lang)
}

class TransScriptTask(val webViewActivity: WebViewActivity,
                         val isShown: Boolean
) : Runnable {
    override fun run() {
        val webViewActivity = this.webViewActivity
        val script = if (isShown) PageScripts.translateWatchJs() else PageScripts.translateJs(webViewActivity.translateState.transBannerClass)
        evalJs(webViewActivity.currentPage, script, true)
    }
}

internal fun parseTransResultTask(webViewActivity: WebViewActivity, html: String? = null): Runnable {
    return Runnable {
        if (webViewActivity.currentPage == null) {
            return@Runnable
        }
        parseTransResult(webViewActivity.appContext, html)
    }
}

internal fun langPrefixTask(webViewActivity: WebViewActivity, html: String? = null): Runnable {
    return Runnable {
        if (webViewActivity.currentPage == null || !webViewActivity.translateState.transBannerClass.isNullOrEmpty()) {
            return@Runnable
        }
        val prefix = langPrefix(html)
        webViewActivity.translateState.transBannerClass = prefix
        if (prefix.length > 2) {
            hideDivsByClass(webViewActivity.currentPage, prefix)
        }
    }
}

internal fun languageCheckScript(webViewActivity: WebViewActivity): Runnable {
    fun checkLangScript() {
        if (webViewActivity.currentPage == null) {
            return
        }
        val sb =
            StringBuilder("(function(){var tag='onCheckLang';var val='0';var dce=document.documentElement;if(dce){val=dce.lang;")
        if (TtsSettings.ttsMode.value) {
            sb.append("if(!window.sbtts){window.sbtts=true;function myTts(evt){var ele=evt.target||evt.srcElement;if(ele){var txt=ele.innerText;if(txt&&(txt.length<")
            sb.append(TextToSpeech.getMaxSpeechInputLength())
            sb.append(")){android.onTextDet(txt);}}}document.addEventListener('click',myTts);}")
        }
        sb.append("}if(android&&android.onJsResult){android.onJsResult(tag,val);}else{alert('sb:lang='+val);}})();")
        evalJs(webViewActivity.currentPage, sb.toString(), true)
    }
    return Runnable {
        if (!webViewActivity.onStartPage && (TtsSettings.ttsMode.value || webViewActivity.shouldAutoTranslate(true))) {
            if (webViewActivity.currentPage != null) {
                webViewActivity.runInBackground(Runnable { checkLangScript() })
                return@Runnable
            } else {
                webViewActivity.translateState.langCheckTries = 0
                webViewActivity.translateState.langCheckRunning = false
                return@Runnable
            }
        }
        webViewActivity.speechState.ttsLang = null
        if (webViewActivity.translateState.autoTransPending) {
            webViewActivity.translateState.autoTransPending = false
            webViewActivity.postTransIconUpdate()
        }
        webViewActivity.translateState.langCheckTries = 0
        webViewActivity.translateState.langCheckRunning = false
    }
}

internal fun autoTranslateCheck(webViewActivity: WebViewActivity, title: String? = null) {
    var langMatch = false
    webViewActivity.translateState.langCheckRunning = false
    if (!TtsSettings.ttsMode.value) {
        webViewActivity.speechState.ttsLang = null
    } else if (!sameObject(webViewActivity.speechState.ttsLang, title)) {
        webViewActivity.speechState.ttsLang = title
    }
    if (!webViewActivity.shouldAutoTranslate(true)) {
        if (webViewActivity.translateState.autoTransPending) {
            webViewActivity.translateState.autoTransPending = false
            webViewActivity.postTransIconUpdate()
            return
        }
        return
    }
    if (AlbumSettings.transMode.value != 2) {
        if (webViewActivity.videoState.isVideoHost) {
            langMatch = true
        } else {
            val pageHost = webViewActivity.pageState.pageHost
            if (pageHost.isNullOrEmpty()) {
                langMatch = true
            } else if (!pageHost.endsWith("tiktok.com") && !title.isNullOrEmpty()) {
                if (AlbumSettings.transCode.value.isNullOrEmpty()) {
                    MainApp.currentLocale().let { locale ->
                        val language = locale.language
                        if (!language.isNullOrEmpty()) {
                            langMatch = title.startsWith(language)
                        }
                    }
                } else {
                    langMatch = AlbumSettings.transCode.value?.let { title.startsWith(it) } == true
                }
            }
        }
    }
    webViewActivity.translateState.pageInTransLang = langMatch
    checkTransJs(webViewActivity.currentPage, "onTransExist")
}

internal fun setTransDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeSetTransDialog()
        if (AlbumSettings.transMode.value == 0) {
            webViewActivity.translateState.autoTransPending = false
        }
        webViewActivity.pageBars.updateTransIcon(false)
        webViewActivity.floatingState.translateButton?.refreshColors()
        webViewActivity.applyTransLang()
    }
}

internal fun transMsgDialogCancelled(webViewActivity: WebViewActivity): DialogInterface.OnCancelListener {
    return DialogInterface.OnCancelListener { dialogInterface ->
        webViewActivity.closeTransMsgDialog()
    }
}

internal fun transMsgDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeTransMsgDialog()
    }
}

internal fun transCodeResult(webViewActivity: WebViewActivity): ValueCallback<String> {
    return object : ValueCallback<String> {
        override fun onReceiveValue(cookies: String?) {
            val cookieLang = transLangFromCookie(cookies)
            if (cookieLang.isNullOrEmpty() || cookieLang == AlbumSettings.transCode.value) {
                return
            }
            AlbumSettings.edit(webViewActivity.appContext) { set(AlbumSettings.transCode, cookieLang) }
        }
    }
}

internal fun addTransFloat(wa: WebViewActivity, updateTransFloatFlag: Boolean = false) {
    val webViewActivity = wa
    if ((webViewActivity.isTranslateActive() && webViewActivity.translateState.transState == TranslateState.DETECTED) && webViewActivity.translateState.transReady) {
        if (webViewActivity.translateState.transFloatButton == null && webViewActivity.webCoord != null) {
            val panelWidth = Math.round(dpToPx(webViewActivity.appContext, 130.0f))
            val panelMargin = Math.round(dpToPx(webViewActivity.appContext, 24.0f))
            val anchorGravity = if (ZoneSettings.showUpPos.value == 3) 51 else 53
            // Anchored to the bottom bar, in the Compose overlay stack
            val layoutParams = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(panelWidth, panelMargin)
            layoutParams.anchor = ch.opumlabs.opumbrowser.ui.browser.OverlayParams.BOTTOM_BAR
            layoutParams.anchorGravity = anchorGravity
            layoutParams.gravity = anchorGravity
            try {
                val view = View(webViewActivity)
                webViewActivity.translateState.transFloatButton = view
                if (AppState.darkUi) {
                    view.setBackgroundResource(AppR.drawable.trans_logo_short_back_white)
                } else {
                    view.setBackgroundResource(AppR.drawable.trans_logo_short_back_color)
                }
                wa.floatingState.overlays?.addCoordView(webViewActivity.translateState.transFloatButton, layoutParams)
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityTranslateHandlers.addTransFloat", e)
            }
        }
        webViewActivity.pageButtons.updateTransFloatButton(true)
    } else if (!updateTransFloatFlag) {
        webViewActivity.pageButtons.updateTransFloatButton(false)
    } else if (webViewActivity.translateState.transFloatButton != null && webViewActivity.webCoord != null) {
        val transMode = AlbumSettings.transMode.value
        if (transMode == 1 || transMode == 2) {
            webViewActivity.pageButtons.updateTransFloatButton(false)
        } else {
            webViewActivity.webCoord?.post { addTransFloat2(webViewActivity) }
        }
    }
    webViewActivity.webCoord?.post { webViewActivity.translateBar.refresh() }
}

internal fun postTransIconUpdate(webViewActivity: WebViewActivity) {
    webViewActivity.pageBars.updateTransIcon(false)
}

class CheckTransTask(val wa: WebViewActivity) : Runnable {
    override fun run() {
        val webViewActivity = wa
        webViewActivity.pageBars.updateTransIcon(false)
        if (!sameObject(webViewActivity.translateState.transCheckedUrl, webViewActivity.pageState.pageUrl)) {
            webViewActivity.translateBar.close()
            webViewActivity.detectSiteFix()
        } else if (webViewActivity.translateState.transMsgPending) {
            webViewActivity.translateState.transMsgPending = false
            webViewActivity.translateBar.close()
            webViewActivity.showTransMsgDialog()
        }
    }
}

internal fun transFloatListener(webViewActivity: WebViewActivity): FltViewListener {
    return object : FltViewListener {
        override fun onTap(view: View?, button: Int) {
            webViewActivity.translateBar.open(view)
        }

        override fun onGone() {
            webViewActivity.hideMoveHint()
        }

        override fun onLongPress(view: View?) {
            webViewActivity.showMoveHint(view)
        }
    }
}

internal fun addTransFloat2(webViewActivity: WebViewActivity) {
    val view = webViewActivity.translateState.transFloatButton ?: return
    webViewActivity.floatingState.overlays?.removeView(view)
    webViewActivity.translateState.transFloatButton = null
}
