package ch.opumlabs.opumbrowser.web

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
import ch.opumlabs.opumbrowser.dialog.DialogSetTrans
import ch.opumlabs.opumbrowser.dialog.DialogTransMsg
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity

/** The translate dialogs of the browser (settings sheet and the "page is in another language" notice). */

fun WebViewActivity.showSetTransDialog() {
    if (currentPage == null || isClosing) {
        return
    }
    if (translateState.transDialogFromMenu || !isAnyDialogOpen()) {
        closeSetTransDialog()
        translateState.lastTransLang = translateState.transLangCode
        val dialogSetTrans = DialogSetTrans(this, currentPageUrl(false), showSetTransDialogListener(this))
        dialogsState.setTransDialog = dialogSetTrans
        dialogSetTrans.setOnDismissListener(setTransDialogDismiss(this))
    }
}

fun WebViewActivity.showTransMsgDialog() {
    if (isClosing || isAnyDialogOpen()) {
        return
    }
    closeTransMsgDialog()
    val dialogTransMsg = DialogTransMsg(this, showTransMsgDialogListener(this))
    dialogsState.transMsgDialog = dialogTransMsg
    dialogTransMsg.setOnCancelListener(transMsgDialogCancelled(this))
    dialogsState.transMsgDialog?.setOnDismissListener(transMsgDialogDismissed(this))
}

fun WebViewActivity.closeSetTransDialog() {
    dialogsState.setTransDialog?.let { dialogSetTrans ->
        dialogSetTrans.dismiss()
        dialogsState.setTransDialog = null
    }
    translateState.transDialogFromMenu = false
}

fun WebViewActivity.closeTransMsgDialog() {
    val dialogTransMsg = dialogsState.transMsgDialog ?: return
    dialogTransMsg.dismiss()
    dialogsState.transMsgDialog = null
}

fun WebViewActivity.onTranslateButton(transText: String?) {
    val transState = translateState.transState
    if (transState == TranslateState.DETECTING) {
        showToast(this, AppR.string.wait_retry)
        return
    }
    if (transState == TranslateState.BLOCKED) {
        closeSetTransDialog()
        translateBar.close()
        showTransMsgDialog()
        return
    }
    translateBar.hide()
    if (translateState.transState != TranslateState.DETECTED) {
        translateState.reset()
        translateState.transActive = true
        translateState.transMsgPending = true
        this.translateState.transText = null
        translateState.transRequested = false
        if (AlbumSettings.transMode.value == 0) {
            translateState.autoTransPending = false
        }
        pageBars.updateTransIcon(false)
        if (transText.isNullOrEmpty()) {
            this.translateState.transText = AlbumSettings.transPick.value
        } else {
            this.translateState.transText = transText
        }
        checkTransJs(currentPage, "onTransUser")
    } else if (!applyTransLang()) {
        evalConfirmJs(currentPage, "confirm")
    }
    closeSetTransDialog()
}

fun WebViewActivity.resetTranslate(urlChanged: kotlin.Boolean) {
    translateState.reset()
    translateState.transActive = true
    translateState.transMsgPending = false
    translateState.transLangCode = null
    translateState.transText = null
    translateState.transRequested = true
    if (AlbumSettings.transMode.value == 0) {
        translateState.autoTransPending = false
    }
    pageBars.updateTransIcon(urlChanged)
}

fun WebViewActivity.isTranslateActive(): kotlin.Boolean {
    if (!AlbumSettings.transIcon.value && !translateState.transActive && !translateState.autoTransPending) {
        return false
    }
    val onStartPage = this.onStartPage
    return !onStartPage
}

fun WebViewActivity.applyTransLang(): kotlin.Boolean {
    val lastTransLang = this.translateState.lastTransLang
    this.translateState.lastTransLang = null
    if (translateState.transState != TranslateState.DETECTED || lastTransLang.isNullOrEmpty() || AlbumSettings.transPick.value.isNullOrEmpty() || lastTransLang == AlbumSettings.transPick.value) {
        return false
    }
    val transPick = AlbumSettings.transPick.value
    if (transPick.isNullOrEmpty()) {
        return true
    }
    runInBackground { applyTransLangTask(this, transPick) }
    return true
}

fun WebViewActivity.showTransIcon(): kotlin.Boolean {
    if (AlbumSettings.transHide.value) return false
    if (isTranslateActive()) {
        return !AlbumSettings.transPage.value
    }
    return false
}

fun WebViewActivity.postTransIconUpdate() {
    if (currentPage == null) return
    val webBody = pageState.webBody ?: return
    webBody.post { postTransIconUpdate(this) }
}
