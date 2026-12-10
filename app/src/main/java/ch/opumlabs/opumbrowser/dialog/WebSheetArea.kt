package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.R as AppR
import android.content.DialogInterface
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.dialog.DialogEditArea.EditAreaListener
import ch.opumlabs.opumbrowser.dialog.DialogGuideArea.DialogAreaListener
import ch.opumlabs.opumbrowser.main.PageScripts.areaMultiJs
import ch.opumlabs.opumbrowser.main.PageScripts.areaUpScript
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.main.PageScripts.areaScriptJs
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.wview.WebAreaView
import ch.opumlabs.opumbrowser.wview.WebAreaView.WebAreaListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.web.applyPageStyle

/**
 * Block area in the web sheet: the area view laid over the page, the selected element's text and preview script, and the guide and edit dialogs. Held by [DialogWebView.area].
 */
class WebSheetArea(private val sheet: DialogWebView) {
    var areaText: String? = null
    var areaPreviewJs: String? = null
    var areaView: WebAreaView? = null
    var areaTouched: Boolean = false
    var areaGuideDialog: DialogGuideArea? = null
    var editAreaDialog: DialogEditArea? = null

    fun openAreaViewTask() {
        val dialogWebView = sheet
        if (dialogWebView.area.areaView != null || dialogWebView.webFrameView == null) {
            dialogWebView.pendingAction = false
            return
        }
        try {
            val webAreaView = WebAreaView(dialogWebView.appCtx ?: run { dialogWebView.pendingAction = false; return })
            dialogWebView.area.areaView = webAreaView
            webAreaView.setVisibility(View.INVISIBLE)
            dialogWebView.area.areaView?.setFltListener(dialogWebView.area.areaActions())
            val frameLayout = dialogWebView.webFrameView
            val areaView = dialogWebView.area.areaView
            if (frameLayout != null && areaView != null) {
                frameLayout.addView(areaView, areaView.getViewWidth(), areaView.getViewHeight())
            }
            val handler = dialogWebView.mainHandler
            if (handler == null) {
                return
            }
            handler.post { dialogWebView.area.placeAreaView() }
        } catch (_: Exception) {
            dialogWebView.pendingAction = false
        }
    }

    private fun areaActions(): WebAreaListener {
        return object : WebAreaListener {
            override fun onClose() {
                clearArea(true)
            }

            override fun onDone() {
                if (areaView == null) return
                val page = sheet.page ?: return
                page.evaluateJavascript(
                    "(function(){if(!window.sbcmd)return null;var cmd=window.sbcmd;var eles=window.sbattr;if(eles){eles.forEach((ele)=>{if(!ele)ele='null';cmd+='!@!'+ele;});}return cmd;})();",
                    areaTextCallback()
                )
            }

            override fun onMultiToggled() {
                if (areaView != null) {
                    evalJs(sheet.page, areaMultiJs(ReadSettings.areaMulti.value), true)
                }
            }

            override fun onHelp() {
                if (sheet.hostActivity == null || sheet.hasDialog()) {
                    return
                }
                (this@WebSheetArea.areaGuideDialog)?.let { dialogGuideArea ->
                    dialogGuideArea.dismiss()
                    this@WebSheetArea.areaGuideDialog = null
                }
                val areaGuideDialog =
                    DialogGuideArea(sheet.hostActivity, 0, guideAreaListener())
                this@WebSheetArea.areaGuideDialog = areaGuideDialog
                areaGuideDialog.setOnDismissListener(AreaGuideDialogDismiss())
            }
        }
    }

    private fun placeAreaView() {
        areaView?.let { webAreaView ->
            webAreaView.placeIn(sheet.webFrameView, -5678, -5678)
            areaView?.setVisibility(View.VISIBLE)
        }
        sheet.trans.transRunning = false
        if (areaView != null) {
            sheet.trans.transRunning = true
            sheet.runInBackground(areaScriptTask())
        }
        sheet.pendingAction = false
    }

    fun areaScriptTask(): Runnable {
        @android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
        fun areaScript() {
            val webPage: WebNestView? = if (areaView != null) sheet.page else null
            if (areaView != null && webPage != null) {
                webPage.setOnTouchListener(AreaTouch())
            }
            sheet.trans.transRunning = false
        }
        return Runnable {
            if (areaView != null) {
                val areaJs = PageScripts.areaScriptJs(false)
                if (areaView != null) {
                    evalJs(sheet.page, areaJs, true)
                }
            }
            val dialogFrame = sheet.dialogFrame
            if (dialogFrame == null) {
                return@Runnable
            }
            dialogFrame.post { areaScript() }
        }
    }

    internal inner class AreaTouch : OnTouchListener {
        @android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
        override fun onTouch(view: View?, event: MotionEvent?): Boolean {
            if (event == null) {
                return false
            }
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                if (areaView != null) {
                    areaTouched = true
                    evalJs(sheet.page, "window.sbtouch=true;", true)
                    return false
                }
            } else if (actionMasked == MotionEvent.ACTION_UP) {
                if (areaView != null) {
                    areaTouched = false
                    (sheet.dialogFrame)?.let { dialogFrame ->
                        dialogFrame.postDelayed(Runnable { runAreaUpScript() }, 200L)
                        return false
                    }
                }
            }
            return false
        }
    }

    private fun runAreaUpScript() {
        if (areaView == null || areaTouched) {
            return
        }
        evalJs(sheet.page, areaUpScript(), true)
    }

    private fun areaTextCallback(): ValueCallback<String> {
        fun applyAreaText() {
            val css: String?
            val pendingJs = sheet.pendingJs
            sheet.pendingJs = null
            if (sheet.hostActivity == null || sheet.hasDialog()) {
                return
            }
            if (pendingJs.isNullOrEmpty()) {
                css = null
            } else {
                val resultText = FileNames.unescapeJavaText(stripQuotes(pendingJs))
                if (resultText.isNullOrEmpty() || "null" == resultText || "undefined" == resultText) {
                    css = null
                } else {
                    css = resultText
                }
            }
            if (css.isNullOrEmpty()) {
                showToast(sheet.appCtx, AppR.string.backup_target)
                return
            }
            this.editAreaDialog?.let { dialogEditArea ->
                dialogEditArea.dismiss()
                this.editAreaDialog = null
            }
            val editAreaDialog = DialogEditArea(
                sheet.hostActivity,
                sheet.pageUrl,
                sheet.pageHost,
                css,
                sheet.trans.transState == TranslateState.DETECTED && sheet.trans.transOn,
                EditAreaApplied()
            )
            this.editAreaDialog = editAreaDialog
            editAreaDialog.setOnDismissListener(EditAreaDialogDismiss())
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                val pendingJs = value
                if (areaView != null) {
                    sheet.pendingJs = pendingJs
                    val dialogFrame = sheet.dialogFrame ?: return
                    dialogFrame.post { applyAreaText() }
                }
            }
        }
    }

    private fun guideAreaListener(): DialogAreaListener {
        return object : DialogAreaListener {
            override fun onPick() {
            }

            override fun onHelp() {
                val dialogGuideArea: DialogGuideArea? = if (sheet.hostActivity == null) null else sheet.trans.transGuideDialog
                if (sheet.hostActivity == null || dialogGuideArea != null) {
                    return
                }
                val transGuideDialog = DialogGuideArea(sheet.hostActivity, 1, null)
                sheet.trans.transGuideDialog = transGuideDialog
                transGuideDialog.setOnDismissListener(sheet.trans.TransGuideDialogDismiss())
            }
        }
    }

    internal inner class AreaGuideDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogGuideArea = areaGuideDialog ?: return
            dialogGuideArea.dismiss()
            areaGuideDialog = null
        }
    }

    internal inner class EditAreaApplied : EditAreaListener {
        override fun onApply(host: String?, cmd: String?, script: String?) {
            if (cmd.isNullOrEmpty()) {
                return
            }
            // the element picker saved a user rule: the uBlock Origin-compatible engine picks it up
            ch.opumlabs.opumbrowser.web.filter.UboFilter.onListsChanged(sheet.appCtx)
            evalJs(sheet.page, script, true)
        }
    }

    internal inner class EditAreaDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogEditArea = editAreaDialog ?: return
            dialogEditArea.dismiss()
            editAreaDialog = null
        }
    }

    fun clearArea(confirm: Boolean) {
        if (areaView != null) {
            if (confirm) {
                evalJs(
                    sheet.page,
                    "(function(){window.sblast=null;window.sbchkc=false;myClr();document.removeEventListener('touchstart',myTc1);document.removeEventListener('touchmove',myTc2);document.removeEventListener('touchend',myTc3);})();",
                    true
                )
            }
            val dialogFrame = sheet.dialogFrame ?: return
            dialogFrame.post { sheet.releaseTask() }
        }
    }

    fun confirmArea(confirm: Boolean) {
        sheet.confirmPending = !confirm
        val page = sheet.page
        if (confirm) {
            evalConfirmJs(page, "restore")
        } else {
            evalConfirmJs(page, "confirm")
        }
    }

    fun applyAreaStyle() {
        val page = sheet.page ?: return
        page.applyPageStyle(true, -1, null)
        if (sheet.page != null) {
            val areaText = this.areaText
            if (areaText.isNullOrEmpty() || areaText != UrlUtil.stripHostPrefix(sheet.pageHost)) {
                return
            }
            evalJsNow(sheet.page, areaPreviewJs, true)
        }
    }
}
