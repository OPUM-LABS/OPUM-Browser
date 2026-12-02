package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.view.View
import android.webkit.ValueCallback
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
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainTransText
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.main.UrlUtil.langPrefix
import ch.opumlabs.opumbrowser.main.WebData.transLangFromCookie
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.PageScripts.hideDivsByClass
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.web.WebReadTask
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.web.WebTransControl.TransCtrlListener
import kotlin.Boolean
import kotlin.Exception
import kotlin.String
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.TransSheetDismiss
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.TransLangPicked
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.TransLangDialogDismiss
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.ReleaseStep
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.SpeakNowDismiss

internal fun DialogViewRead.showTransNow() {
    val jsResult = translation.actionTransResult
    translation.actionTransResult = null
    showTrans(jsResult)
    finishActionMode()
}

internal fun DialogViewRead.setTransJsNow() {
    if (page != null) {
        translation.transJsCache = translation.transJs
        if (ReadSettings.autoTrans.value) {
            setTransJs(false)
        }
    }
}

internal fun DialogViewRead.cacheTransJs() {
    if (page == null) {
        return
    }
    translation.transJsCache = translation.transJs
    setTransJs(false)
}

internal fun DialogViewRead.transLangFromCookieCallback(): ValueCallback<String> {
    return object : ValueCallback<String> {
        override fun onReceiveValue(cookies: String?) {
            val cookieLang = transLangFromCookie(cookies)
            if (cookieLang.isNullOrEmpty() || cookieLang == AlbumSettings.transCode.value) {
                return
            }
            AlbumSettings.edit(this@transLangFromCookieCallback.ctx) { set(AlbumSettings.transCode, cookieLang) }
        }
    }
}

internal fun DialogViewRead.parseTransResultTask(): Runnable {
    return Runnable {
        val jsResult = translation.transListJson
        translation.transListJson = null
        if (page == null) {
            return@Runnable
        }
        parseTransResult(ctx, jsResult)
    }
}

internal fun DialogViewRead.langPrefixTask(): Runnable {
    return Runnable {
        val jsResult = translation.transClassResult
        translation.transClassResult = null
        if (page == null || !translation.transBannerClass.isNullOrEmpty()) {
            return@Runnable
        }
        val prefix = langPrefix(jsResult)
        translation.transBannerClass = prefix
        if (prefix.length > 2) {
            hideDivsByClass(page, prefix)
        }
    }
}

internal fun DialogViewRead.showTransControlTask(): Runnable {
    fun showTransControlStep(): Runnable {
        return Runnable {
            val webTransControl = translation.transControl
            translation.transControl = null
            if (webTransControl == null || translation.sheetTransControl != null) {
                return@Runnable
            }
            translation.sheetTransControl = webTransControl
            try {
                webTransControl.showState(translation.transLang, translation.autoTrans, translation.transState)
                webTransControl.setListener(transControlActions())
                // The translate bar in a Compose sheet, page behind not dimmed (was a bare MyDialogBottom).
                // place 3: 40 dp logo inset + one button row + margin
                val barHeight = ScreenUtil.dpToPx(ctx, 40.0f).toInt() + MainApp.dp48 + MainApp.dp16
                val sheet = ch.opumlabs.opumbrowser.ui.browser.ViewSheetDialog(activity, webTransControl, false, barHeight)
                bottomSheet = sheet
                sheet.setOnDismissListener(TransSheetDismiss())
            } catch (e: Exception) {
                AppLog.skipped("DialogViewRead.showTransControlStep", e)
            }
        }
    }
    return Runnable {
        translation.transControl?.applyMode(3)
        val handler = uiHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(showTransControlStep())
    }
}

internal fun DialogViewRead.setTransJs(enabled: Boolean) {
    if (!translation.transJsPending || translation.transJsCache.isNullOrEmpty()) {
        return
    }
    val transJsCache = translation.transJsCache
    translation.transJsPending = false
    translation.transJsCache = null
    if (enabled) {
        showCoverProgress()
    }
    evalJsNow(page, transJsCache, true)
}

internal fun DialogViewRead.startAutoTrans() {
    val readItems: ArrayList<WebReadTask.ReadItem?>? = if (!htmlLoading || !pageVisible || translation.transRunning || !alive) null else paragraphList
    if (!htmlLoading || !pageVisible || translation.transRunning || !alive || readItems.isNullOrEmpty()) {
        return
    }
    if (!ReadSettings.autoTrans.value || translation.autoTrans) {
        uiHandler?.post { startReadingNow() }
    }
}

internal fun DialogViewRead.dismissTransSheet() {
    this.bottomSheet?.let { bottomSheet ->
        bottomSheet.dismiss()
        this.bottomSheet = null
    }
    val webTransControl = translation.sheetTransControl ?: return
    webTransControl.release()
    translation.sheetTransControl = null
}

internal fun DialogViewRead.startTrans() {
    translation.transApplied = false
    translation.transPickLast = AlbumSettings.transPick.value
    translation.transJsPending = true
    if (translation.autoTrans) {
        translation.autoTrans = false
        runInBackground(Runnable { cacheTransJs() })
    } else if (ReadSettings.autoTrans.value) {
        setTransJs(false)
    }
}

internal fun DialogViewRead.showTrans(result: String?) {
    if (activity == null || hasDialog()) {
        return
    }
    val dialogViewTrans = translation.transDialog
    var locale: String? = null
    if (dialogViewTrans != null) {
        dialogViewTrans.dismiss()
        translation.transDialog = null
    }
    if (result.isNullOrEmpty() || result == "\"\"") {
        showToast(ctx, AppR.string.empty)
        return
    }
    if (aloud.state == SpeechState.SPEAKING) {
        pauseTts(true)
    }
    if (readFromHtml) {
        this.newsLocale?.let { newsLocale ->
            locale = newsLocale.toString()
        }
    } else if (!pageLang.isNullOrEmpty()) {
        locale = pageLang
    }
    val transDialog = DialogViewTrans(activity, result, locale, translation.transLang)
    translation.transDialog = transDialog
    transDialog.setOnDismissListener(SpeakNowDismiss())
}

internal fun DialogViewRead.translatePage(enabled: Boolean) {
    if (alive) {
        if (translation.transText != null) {
            showToast(ctx, AppR.string.wait_retry)
            return
        }
        if (enabled) {
            translation.transFromSpeak = true
            showCoverProgress()
        } else {
            aloud.speaking = true
            speakFocusBtn?.setLoading(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), true)
            updatePlayIcon()
        }
        translation.transText = MainTransText(
            activity,
            ctx,
            webBody,
            paragraphList,
            0,
            webHtml,
            ReleaseStep()
        )
    }
}

internal fun DialogViewRead.transControlActions(): TransCtrlListener {
    return object : TransCtrlListener {
        override fun onOriginal() {
            if (!translation.transJsCache.isNullOrEmpty()) {
                dismissTransSheet()
                return
            }
            if (translation.transState == TranslateState.DETECTING) {
                showToast(ctx, AppR.string.wait_retry)
                return
            }
            dismissTransSheet()
            if (translation.transState == TranslateState.DETECTED) {
                evalConfirmJs(page, "restore")
            }
        }

        override fun onMenu(view: View?) {
            val dialogTransLang: DialogTransLang? = if (activity == null) null else this@transControlActions.translation.transLangDialog
            if (activity == null || dialogTransLang != null) {
                return
            }
            if (!DataTrans.instance(ctx).hasLanguages() && translation.transState == TranslateState.DETECTING) {
                showToast(ctx, AppR.string.wait_retry)
                return
            }
            val transLangDialog =
                DialogTransLang(activity, false, TransLangPicked())
            this@transControlActions.translation.transLangDialog = transLangDialog
            transLangDialog.setOnDismissListener(TransLangDialogDismiss())
        }

        override fun onTranslate() {
            if (!translation.transJsCache.isNullOrEmpty()) {
                dismissTransSheet()
                setTransJs(true)
            } else {
                if (translation.transState == TranslateState.DETECTING) {
                    showToast(ctx, AppR.string.wait_retry)
                    return
                }
                dismissTransSheet()
                if (translation.transState == TranslateState.DETECTED) {
                    evalConfirmJs(page, "confirm")
                }
            }
        }

        override fun onClose() {
        }
    }
}
