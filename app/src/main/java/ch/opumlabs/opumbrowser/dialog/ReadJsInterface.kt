package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R as AppR
import android.view.View
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransClassJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.web.WebNestView
import kotlin.Int
import kotlin.String

class ReadJsInterface(private val dialog: DialogViewRead) {

    /** A tap on a highlight's mark (HighlightJs); the reader checks it belongs to the open article. */
    @JavascriptInterface
    fun onHighlightTap(id: String?) {
        dialog.uiHandler?.post { dialog.highlightTapped(id) }
    }

    private fun articleReady() {
        val dialogViewRead = dialog
        if (dialogViewRead.ctx != null) {
            dialogViewRead.hideCoverProgress()
            val view: View? = if (dialogViewRead.alive) dialogViewRead.fullView else null
            if (dialogViewRead.alive && view != null) {
                if (AppState.darkUi) {
                    view.setBackgroundResource(AppR.drawable.trans_logo_short_back_dark)
                } else {
                    view.setBackgroundResource(AppR.drawable.trans_logo_short_back_color)
                }
                if (dialogViewRead.translation.transState != TranslateState.DETECTED || !dialogViewRead.translation.autoTrans) {
                    view.setVisibility(View.GONE)
                } else if (view.visibility != View.VISIBLE) {
                    dialogViewRead.scrollShift = 0
                    view.setAlpha(1.0f)
                    view.translationY = 0.0f
                    view.setVisibility(View.VISIBLE)
                }
            }
            dialogViewRead.translation.sheetTransControl?.let { webTransControl ->
                webTransControl.showState(
                    dialogViewRead.translation.transLang,
                    dialogViewRead.translation.autoTrans,
                    dialogViewRead.translation.transState
                )
            }
            if (dialogViewRead.htmlLoading) {
                dialogViewRead.startAutoTrans()
            } else {
                dialogViewRead.stopTts()
            }
            if (dialogViewRead.translation.transState != TranslateState.DETECTING) {
                val transPickLast = dialogViewRead.translation.transPickLast
                dialogViewRead.translation.transPickLast = null
                if (transPickLast.isNullOrEmpty()) {
                    val page: WebNestView? = if (!AlbumSettings.transPick.value.isNullOrEmpty()) dialogViewRead.page else null
                    if (!AlbumSettings.transPick.value.isNullOrEmpty() && page != null) {
                        page.evaluateJavascript(
                            "document.cookie",
                            dialogViewRead.transLangFromCookieCallback()
                        )
                    }
                } else if (!transPickLast.isNullOrEmpty()) {
                    dialogViewRead.runInBackground(dialog.evalLongPressJsTask(dialogViewRead, transPickLast))
                }
                val context = dialogViewRead.ctx
                if (context != null && !DataTrans.instance(context).hasLanguages()) {
                    injectTransJs(dialogViewRead.page)
                }
                if (dialogViewRead.translation.transBannerClass.isNullOrEmpty()) {
                    checkTransClassJs(dialogViewRead.page)
                }
            }
        }
    }

    @JavascriptInterface
    fun onJsResult(callback: String?, result: String?) {
        if (callback.isNullOrEmpty()) {
            return
        }
        val isTransList = callback == "onTransList"
        val dialogViewRead = dialog
        if (isTransList) {
            if (dialogViewRead.page == null || result.isNullOrEmpty()) {
                return
            }
            dialogViewRead.translation.transListJson = result
            dialogViewRead.runInBackground(dialogViewRead.parseTransResultTask())
            return
        }
        if (callback == "onTransClass") {
            if (dialogViewRead.page != null) {
                if ("0" == result) {
                    dialogViewRead.translation.transBannerClass = "-"
                    return
                }
                if (result.isNullOrEmpty()) {
                    dialogViewRead.translation.transBannerClass = "-"
                    return
                } else {
                    if (dialogViewRead.translation.transBannerClass.isNullOrEmpty()) {
                        dialogViewRead.translation.transClassResult = result
                        dialogViewRead.runInBackground(dialogViewRead.langPrefixTask())
                        return
                    }
                    return
                }
            }
            return
        }
        if (callback == "onTtsMark") {
            dialogViewRead.uiHandler?.let { handler ->
                handler.post(dialog.parseFloatOrTask(dialogViewRead, result))
                return
            }
            return
        }
        if (callback == "onPartPlay") {
            dialogViewRead.partRead.partPlayResult = result
            dialogViewRead.uiHandler?.let { handler ->
                handler.post { dialogViewRead.setPartPlayNow() }
                return
            }
            return
        }
        if (callback == "onActionTrans") {
            dialogViewRead.translation.actionTransResult = result
            dialogViewRead.uiHandler?.post { dialogViewRead.showTransNow() }
        }
    }

    @JavascriptInterface
    fun onObserDet(transLang: String?, autoTrans: Int) {
        val dialogViewRead = dialog
        if (autoTrans == 0) {
            dialogViewRead.translation.transState = TranslateState.DETECTING
        } else {
            dialogViewRead.translation.transState = TranslateState.DETECTED
            dialogViewRead.translation.autoTrans = autoTrans == 2
            dialogViewRead.translation.transLang = transLang
            if (AlbumSettings.transPick.value.isNullOrEmpty()) {
                AlbumSettings.editLocal { set(AlbumSettings.transPick, transLang) }
                AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                saveTrans(dialogViewRead.ctx)
            }
            if (MainUtil.sameObject(dialogViewRead.translation.transPickLast, transLang)) {
                dialogViewRead.translation.transPickLast = null
            }
        }
        dialogViewRead.translation.transDone = false
        val handler = dialogViewRead.uiHandler ?: return
        handler.post { articleReady() }
    }
}
