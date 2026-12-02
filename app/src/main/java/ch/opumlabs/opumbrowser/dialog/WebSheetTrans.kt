package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.content.DialogInterface
import android.view.View
import android.webkit.ValueCallback
import android.widget.FrameLayout
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransLangListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransNotiListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.UrlUtil.langPrefix
import ch.opumlabs.opumbrowser.main.WebData.transLangFromCookie
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransJs
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.PageScripts.hideDivsByClass
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.web.WebTransControl
import ch.opumlabs.opumbrowser.web.WebTransControl.TransCtrlListener
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.web.setListener

/**
 * Page translation in the web sheet: the state of the translate script, the chosen language, the language and guide dialogs, and the floating translate control. Held by [DialogWebView.trans].
 */
class WebSheetTrans(private val sheet: DialogWebView) {
    var transRunning: Boolean = false
    var transState: TranslateState = TranslateState.IDLE
    var transOn: Boolean = false
    var transLang: String? = null
    var transPick: String? = null
    var transBannerClass: String? = null
    var transLangDialog: DialogTransLang? = null
    var notiListener: TransNotiListener? = null
    var transGuideDialog: DialogGuideArea? = null
    var transListJson: String? = null
    var transClassResult: String? = null
    var transControl: WebTransControl? = null
    var menuTransControl: WebTransControl? = null
    var transFrame: FrameLayout? = null
    /** Invisible view placed over the Compose translate button, so the translate control can point at it. */
    var transAnchor: View? = null
    var transX = 0f
    var transY = 0f
    var transW = 0
    var transH = 0

    /** Translate button (old `HasDialogClick`, with the anchor placed over the Compose button). */
    fun onTranslate() {
        val root = sheet.dialogFrame ?: return
        val anchor = transAnchor ?: return
        val loc = IntArray(2)
        root.getLocationInWindow(loc)
        anchor.layoutParams = RelativeLayout.LayoutParams(maxOf(transW, 1), maxOf(transH, 1))
        anchor.translationX = transX - loc[0]
        anchor.translationY = transY - loc[1]
        sheet.hasDialogClick().onClick(anchor)
    }

    fun transLangFromCookieCallback(): ValueCallback<String> {
        return object : ValueCallback<String> {
            override fun onReceiveValue(cookies: String?) {
                val cookieLang = transLangFromCookie(cookies)
                if (cookieLang.isNullOrEmpty() || cookieLang == AlbumSettings.transCode.value) {
                    return
                }
                AlbumSettings.edit(sheet.appCtx) { set(AlbumSettings.transCode, cookieLang) }
            }
        }
    }

    fun parseTransResultTask(): Runnable {
        return Runnable {
            val result = transListJson
            transListJson = null
            if (sheet.page == null) {
                return@Runnable
            }
            parseTransResult(sheet.appCtx, result)
        }
    }

    fun langPrefixTask(): Runnable {
        return Runnable {
            val jsResult = transClassResult
            transClassResult = null
            if (sheet.page == null || !transBannerClass.isNullOrEmpty()) {
                return@Runnable
            }
            val prefix = langPrefix(jsResult)
            transBannerClass = prefix
            if (prefix.length > 2) {
                hideDivsByClass(sheet.page, prefix)
            }
        }
    }

    fun showTransMenuTask(): Runnable {
        fun placeTransMenuStep() {
            var leftMargin: Int
            var popupWidth: Int = 0
            val webTransControl = menuTransControl
            val view = sheet.customView
            menuTransControl = null
            sheet.customView = null
            if (webTransControl == null || this.transControl != null) {
                return
            }
            this.transControl = webTransControl
            try {
                val dialogFrame = sheet.dialogFrame ?: return
                val dialogPos = IntArray(2)
                val viewPos = IntArray(2)
                dialogFrame.getLocationOnScreen(dialogPos)
                (view ?: return).getLocationOnScreen(viewPos)
                var pivotYPx = 0
                val offsetX = viewPos[0] - dialogPos[0]
                val offsetY = viewPos[1] - dialogPos[1]
                val width = view.width
                val height = view.height
                val boxWidth = dialogFrame.width
                var boxHeight = dialogFrame.height
                val pivotXPx = offsetX + width
                val dp48Px = MainApp.dp48
                var pivotX = pivotXPx - (dp48Px / 2)
                if (pivotX > boxWidth) {
                    pivotX = boxWidth
                }
                if (pivotX < 0) {
                    pivotX = 0
                }
                var popupWidth = if (boxWidth <= boxHeight) 0 else (dp48Px * 7)
                if (boxWidth <= boxHeight || boxWidth <= popupWidth) {
                    leftMargin = 0
                    popupWidth = -1
                } else {
                    leftMargin = pivotX - (popupWidth / 2)
                    val maxLeft = boxWidth - popupWidth
                    if (leftMargin > maxLeft) {
                        leftMargin = maxLeft
                    }
                    if (leftMargin < 0) {
                        leftMargin = 0
                    }
                    pivotX -= leftMargin
                    val maxPivotX = boxWidth - leftMargin
                    if (pivotX > maxPivotX) {
                        pivotX = maxPivotX
                    }
                    if (pivotX < 0) {
                        pivotX = 0
                    }
                }
                val popupHeight = MainApp.dp8 * 9
                var topMargin = MainApp.dp48 + offsetY
                val maxTop = boxHeight - popupHeight
                if (topMargin > maxTop) {
                    topMargin = maxTop
                }
                if (topMargin < 0) {
                    var index = offsetY + (height / 2)
                    if (index > popupHeight) {
                        index = popupHeight
                    }
                    if (index <= boxHeight) {
                        boxHeight = index
                    }
                    topMargin = 0
                    if (boxHeight >= 0) {
                        pivotYPx = boxHeight
                    }
                }
                val transControl = webTransControl
                transControl.pivotXPx = pivotX
                transControl.pivotYPx = pivotYPx
                transControl.setVisibility(View.INVISIBLE)
                this.transControl?.setListener(transControlActions())
                val layoutParams = FrameLayout.LayoutParams(popupWidth, popupHeight)
                if (popupWidth != -1) {
                    if (sheet.layoutRtl) {
                        layoutParams.rightMargin = boxWidth - (leftMargin + popupWidth)
                    } else {
                        layoutParams.leftMargin = leftMargin
                    }
                }
                layoutParams.topMargin = topMargin
                val frameLayout = FrameLayout(sheet.appCtx ?: return)
                transFrame = frameLayout
                frameLayout.addView(this.transControl, layoutParams)
                transFrame?.setOnClickListener(transFrameClick())
                dialogFrame.addView(transFrame, -1, -1)
                sheet.mainHandler?.post { showTransStateTask() }
            } catch (e: Exception) {
                AppLog.skipped("DialogWebView.placeTransMenuStep", e)
            }
        }
        return Runnable {
            menuTransControl?.applyMode(1)
            val handler = sheet.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { placeTransMenuStep() }
        }
    }

    fun transControlActions(): TransCtrlListener {
        return object : TransCtrlListener {
            override fun onClose() {
                removeTransFrame()
            }

            override fun onOriginal() {
                if (!sheet.loadPending) {
                    showToast(sheet.appCtx, AppR.string.http_warning)
                    return
                }
                if (transState == TranslateState.DETECTING) {
                    showToast(sheet.appCtx, AppR.string.wait_retry)
                    return
                }
                sheet.hideCover()
                stopTrans()
                if (transState == TranslateState.DETECTED) {
                    sheet.area.confirmArea(true)
                }
            }

            override fun onMenu(view: View?) {
                if (sheet.hostActivity == null || transLangDialog != null) {
                    return
                }
                dismissTransLang()
                if (!DataTrans.instance(sheet.appCtx).hasLanguages() && transState == TranslateState.DETECTING) {
                    showToast(sheet.appCtx, AppR.string.wait_retry)
                    return
                }
                val dialogTransLang =
                    DialogTransLang(sheet.hostActivity, false, TransLangPicked())
                transLangDialog = dialogTransLang
                if (notiListener != null) {
                    dialogTransLang.transListener = TransNotiDone()
                }
                dialogTransLang.setOnDismissListener(TransLangDialogDismiss())
            }

            override fun onTranslate() {
                if (!sheet.loadPending) {
                    showToast(sheet.appCtx, AppR.string.http_warning)
                    return
                }
                if (transState == TranslateState.DETECTING) {
                    showToast(sheet.appCtx, AppR.string.wait_retry)
                    return
                }
                stopTrans()
                if (transState == TranslateState.DETECTED) {
                    sheet.area.confirmArea(false)
                }
                startTrans(transLang)
                if (transState == TranslateState.DETECTED && transLang.isNullOrEmpty()) {
                    showToast(sheet.appCtx, AppR.string.select_lang)
                }
            }
        }
    }

    private fun transFrameClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            stopTrans()
        }
    }

    private fun showTransStateTask() {
        val webTransControl = transControl
        if (webTransControl == null) {
            return
        }
        val transState = this.transState
        webTransControl.showState(transLang, transOn, transState)
        transControl?.animateShow(true)
    }

    internal inner class TransLangPicked : TransLangListener {
        override fun onLanguage(lang: String?) {
            dismissTransLang()
            stopTrans()
            if (this@WebSheetTrans.transState == TranslateState.DETECTED) {
                sheet.confirmPending = true
                if (!lang.isNullOrEmpty()) {
                    sheet.runInBackground(sheet.evalLongPressJsTask(sheet, lang))
                }
            }
            startTrans(lang)
        }
    }

    internal inner class TransNotiDone : TransNotiListener {
        override fun onDone() {
            dismissTransLang()
            notiListener?.onDone()
        }
    }

    internal inner class TransLangDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            dismissTransLang()
        }
    }

    internal inner class TransGuideDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogGuideArea = transGuideDialog ?: return
            dialogGuideArea.dismiss()
            transGuideDialog = null
        }
    }

    fun dismissTransLang() {
        val dialogTransLang = transLangDialog ?: return
        dialogTransLang.dismiss()
        transLangDialog = null
    }

    fun stopTrans() {
        transControl?.animateShow(false)
    }

    fun removeTransFrame() {
        val frameLayout = transFrame
        val webTransControl = transControl
        transFrame = null
        transControl = null
        if (frameLayout != null) {
            try {
                sheet.dialogFrame?.removeView(frameLayout)
            } catch (_: Exception) {
                return
            }
        }
        webTransControl?.release()
    }

    fun startTrans(transPick: String?) {
        sheet.confirmPending = true
        if (transPick.isNullOrEmpty()) {
            this.transPick = AlbumSettings.transPick.value
        } else {
            this.transPick = transPick
        }
        checkTransJs(sheet.page, "onTransUser")
    }
}
