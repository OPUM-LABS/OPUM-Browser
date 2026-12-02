package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.ReadHtml
import ch.opumlabs.opumbrowser.web.TranslateState
import android.app.Activity
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.DialogInterface
import android.graphics.Bitmap
import android.os.Handler
import android.view.View
import android.view.View.OnLongClickListener
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransLangListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainTransText
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.WebData.destroyWebView
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.main.UrlUtil.langPrefix
import ch.opumlabs.opumbrowser.main.PageScripts.evalLongPressJs
import ch.opumlabs.opumbrowser.main.WebData.transLangFromCookie
import ch.opumlabs.opumbrowser.main.PageScripts.checkTransClassJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.PageScripts.translateJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.PageScripts.ttsMarkJs
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.UrlUtil.httpsUrl
import ch.opumlabs.opumbrowser.main.PageScripts.hideDivsByClass
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebReadTask
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.web.WebTransControl
import ch.opumlabs.opumbrowser.web.WebTransControl.TransCtrlListener
import kotlin.Any
import kotlin.Array
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.also
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.web.setNoAutofill
import ch.opumlabs.opumbrowser.web.setWebLoading

class DialogViewTrans(mainActivity: MainActivity?, transPick: String?, pageLang: String?, transPickLast: String?) : ComposeBottomDialog(mainActivity) {
    var speakBarState: Any? = null
    var barClosed: Boolean = false
    var rewindBtn: TransBtn? = null
    var pauseBtn: TransBtn? = null
    var stopBtn: TransBtn? = null
    var currentBtn: TransBtn? = null
    var searchBtn: TransBtn? = null
    var forwardBtn: TransBtn? = null
    var clickLocked: Boolean = false
    var loadPending: Boolean = false
    var urlPending: Boolean = false
    var pendingUrl: String? = null
    var transState: TranslateState = TranslateState.IDLE
    var autoTrans: Boolean = false
    var transLang: String? = null
    var transText: String? = null
    var transBannerClass: String? = null
    var baseUrl: String? = null
    var transLangDialog: DialogTransLang? = null
    var transDone: Boolean = false
    var transTextView: MainTransText? = null
    var hostActivity: MainActivity? = null
    var transPickLast: String? = null
    var appCtx: Context? = null
    var transCodeLast: String? = null
    private var contentView: View? = null
    var finishHandled: Boolean = false
    var sheetFrame: FrameLayout? = null
    var lastFinishedUrl: String? = null
    var page: WebNestView? = null
    var pageHtml: String? = null
    var speakButton: TransBtn? = null
    var transListJson: String? = null
    var logo: TransLogo? = null
    var transClassResult: String? = null
    var transFrame: FrameLayout? = null
    var transControlIn: WebTransControl? = null
    var transControl: WebTransControl? = null
    var transPick: String? = null
    var pageLang: String? = null
    var transRunning: Boolean = false
    /** Reading aloud (shared with the reader). */
    internal val aloud = ReadAloud(AloudHost())
    var pageJs: String? = null
    var transItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?>? = null

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val page = this.page
            if (page == null) {
                return@Runnable
            }
            urlPending = false
            page.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val page = this.page
            if (page == null) {
                return@Runnable
            }
            urlPending = true
            page.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun transScriptTask(): Runnable {
        fun evalTransScriptStep(): Runnable {
            fun evalJsNowTask(): Runnable {
                return Runnable {
                    val pendingUrl: String?
                    if (this.page != null) {
                        pendingUrl = translateJs(transBannerClass)
                        this.pendingUrl = pendingUrl
                        if (!loadPending || this.pendingUrl.isNullOrEmpty()) {
                            return@Runnable
                        }
                        val pendingUrlNow = this.pendingUrl
                        loadPending = false
                        this.pendingUrl = null
                        evalJsNow(this.page, pendingUrlNow, true)
                    }
                }
            }
            return Runnable {
                val result = pageHtml
                pageHtml = null
                if (result.isNullOrEmpty()) return@Runnable
                val page = this.page ?: return@Runnable
                StreamUtil.loadHtml(page, baseUrl, result)
                this.page?.setVisibility(View.VISIBLE)
                runInBackground(evalJsNowTask())
                aloud.initEngine()
                aloud.engine.applySettings()
            }
        }
        return Runnable {
            var picked: String?
            val transPick = this.transPick
            if (transPick.isNullOrEmpty()) {
                picked = null
            } else {
                val plainPick = transPick.replace(" ", " ")
                if (plainPick.isNullOrEmpty()) {
                    picked = null
                } else {
                    picked = plainPick.trim { it <= ' ' }
                }
            }
            if (picked.isNullOrEmpty()) {
                picked = ""
            }
            val sb = ReadHtml.htmlHead(true, false)
            val transItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?> = ArrayList()
            val lines: Array<String?> =
                picked.split("\n".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            if (lines.size <= 1) {
                val readItem = ReadItem()
                readItem.index = 0
                readItem.articleTitle = picked
                transItems.add(readItem)
                sb.append("<p id='")
                sb.append(readItem.index)
                sb.append("'>")
                sb.append(readItem.articleTitle)
                sb.append("</p>")
            } else {
                var index = 0
                for (rawLine in lines) {
                    if (!rawLine.isNullOrEmpty()) {
                        val lineText = rawLine.trim { it <= ' ' }
                        if (!lineText.isNullOrEmpty()) {
                            val readItem = ReadItem()
                            readItem.index = index
                            readItem.articleTitle = lineText
                            transItems.add(readItem)
                            sb.append("<p id='")
                            sb.append(readItem.index)
                            sb.append("'>")
                            sb.append(readItem.articleTitle)
                            sb.append("</p>")
                            index++
                        }
                    }
                }
            }
            this.transItems = transItems
            sb.append("</body></html>")
            pageHtml = sb.toString()
            baseUrl = httpsUrl("soul_trans_", null)
            val page = this.page
            if (page == null) {
                return@Runnable
            }
            page.post(evalTransScriptStep())
        }
    }

    private fun transLangFromCookieCallback(): ValueCallback<String> {
        return object : ValueCallback<String> {
            override fun onReceiveValue(cookies: String?) {
                val cookieLang = transLangFromCookie(cookies)
                if (cookieLang.isNullOrEmpty() || cookieLang == AlbumSettings.transCode.value) {
                    return
                }
                AlbumSettings.edit(this@DialogViewTrans.appCtx) { set(AlbumSettings.transCode, cookieLang) }
            }
        }
    }

    private fun parseTransResultTask(): Runnable {
        return Runnable {
            val result = transListJson
            transListJson = null
            if (page == null) {
                return@Runnable
            }
            parseTransResult(appCtx, result)
        }
    }

    private fun langPrefixTask(): Runnable {
        return Runnable {
            val jsResult = transClassResult
            transClassResult = null
            if (page == null || !transBannerClass.isNullOrEmpty()) {
                return@Runnable
            }
            val prefix = langPrefix(jsResult)
            transBannerClass = prefix
            if (prefix.length > 2) {
                hideDivsByClass(page, prefix)
            }
        }
    }

    private fun evalLongPressJsTask(outer: DialogViewTrans, script: String?): Runnable {
        return Runnable {
            evalLongPressJs(outer.page, script)
        }
    }

    private fun showTransControlTask(): Runnable {
        fun showTransControlStep(): Runnable {
            return Runnable {
                val webTransControl = transControlIn
                transControlIn = null
                val transControl = this.transControl
                if (transControl == null && transFrame != null && webTransControl != null) {
                    this.transControl = webTransControl
                    try {
                        val transState = this.transState
                        webTransControl.showState(transLang, autoTrans, transState)
                        this.transControl?.setListener(transControlActions())
                        transFrame?.addView(this.transControl, -1, -2)
                    } catch (e: Exception) {
                        AppLog.skipped("DialogViewTrans.showTransControlStep", e)
                    }
                }
                if (page != null) {
                    runInBackground(transScriptTask())
                }
            }
        }
        return Runnable {
            transControlIn?.applyMode(2)
            val handler = mainHandler
            handler.post(showTransControlStep())
        }
    }

    internal inner class TransLangPicked : TransLangListener {
        override fun onLanguage(lang: String?) {
            transLangDialog?.let { dialogTransLang ->
                dialogTransLang.dismiss()
                transLangDialog = null
            }
            if (transState != TranslateState.DETECTED || lang.isNullOrEmpty()) {
                return
            }
            runInBackground(evalLongPressJsTask(this@DialogViewTrans, lang))
        }
    }

    internal inner class TransLangDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogTransLang = transLangDialog ?: return
            dialogTransLang.dismiss()
            transLangDialog = null
        }
    }

    private fun clearBarNow() {
        try {
            if (!aloud.speaking) {
                clearBar()
            }
            this.speakButton?.let { speakButton ->
                if (!aloud.speaking && autoTrans) {
                    speakButton.visible = true
                }
                val currentBtn = this.currentBtn
                if (currentBtn != null) {
                    currentBtn.setLoad(false)
                    this.currentBtn = null
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogViewTrans.clearBarNow", e)
        }
    }

    private fun setDeskResult(): ResultListener {
        return object : ResultListener {
            override fun onChanged(deskMode: Boolean) {
                transTextView?.let { mainTransText ->
                    mainTransText.release()
                    transTextView = null
                }
                if (page != null) {
                    transDone = true
                    aloud.start(true, transItems)
                    (this@DialogViewTrans.currentBtn)?.let { buttonImage ->
                        buttonImage.setLoad(false)
                        this@DialogViewTrans.currentBtn = null
                    }
                }
            }
        }
    }

    private fun injectPageJsTask(): Runnable {
        return Runnable {
            if (page != null) {
                val pageScript = ttsMarkJs()
                pageJs = pageScript
                if (pageScript.isNullOrEmpty()) {
                    return@Runnable
                }
                evalJsNow(page, pageJs, true)
            }
        }
    }

    private fun parseFloatOrTask(outer: DialogViewTrans, range: String?): Runnable {
        return Runnable {
            val rangeParts = range?.split(",".toRegex())?.dropLastWhile { it.isEmpty() }
            if (rangeParts == null || rangeParts.size != 2) return@Runnable
            val dialogViewTrans = outer
            val partTop =
                Math.round(ScreenUtil.dpToPx(dialogViewTrans.appCtx, TextFormat.parseFloatOr(rangeParts[0], -1.0f)))
            val partBottom =
                Math.round(ScreenUtil.dpToPx(dialogViewTrans.appCtx, TextFormat.parseFloatOr(rangeParts[1], -1.0f)))
            if (partTop == -1 || partBottom == -1) return@Runnable
            val page = dialogViewTrans.page ?: return@Runnable
            val scrollY = page.scrollY - MainApp.dp16
            val dp4Px = MainApp.dp4
            val index = (scrollY - dp4Px) + partTop
            val bottom = dp4Px + scrollY + partBottom
            if (index < scrollY) {
                dialogViewTrans.page?.scrollTo(0, index)
                return@Runnable
            }
            val scrollDownTo = min(index, bottom - ((dialogViewTrans.sheetFrame ?: return@Runnable).height - (MainApp.dp8 * 10)))
            if (scrollDownTo > scrollY) {
                dialogViewTrans.page?.scrollTo(0, scrollDownTo)
            }
        }
    }

    private fun showBarTask() {
        showBar()
    }

    private fun initTtsClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (aloud.speaking) {
                return@OnClickListener
            }
            if (isBusy(false)) {
                showToast(appCtx, AppR.string.wait_retry)
                return@OnClickListener
            }
            val ttsState = aloud.state
            if (ttsState == SpeechState.PAUSED) {
                aloud.resume()
            } else if (ttsState == SpeechState.STOPPED) {
                if (!autoTrans || transDone) {
                    aloud.start(true, transItems)
                } else if (sheetFrame != null) {
                    if (transTextView != null) {
                        showToast(appCtx, AppR.string.wait_retry)
                    } else {
                        aloud.speaking = true
                        currentBtn?.setLoading(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), true)
                        transTextView = MainTransText(
                            hostActivity,
                            appCtx,
                            sheetFrame,
                            transItems,
                            dpToPx(appCtx, 240.0f).toInt(),
                            baseUrl,
                            setDeskResult()
                        )
                    }
                }
            }
            aloud.restart = true
            if (hostActivity == null || contentView == null || transLangDialog != null || barClosed) {
                return@OnClickListener
            }
            barClosed = true
            clearBar()
            contentView?.post { showBarTask() }
        }
    }

    internal inner class LockClick : View.OnClickListener {
        override fun onClick(view: View?) {
            if (lockClick()) {
                return
            }
            if (this@DialogViewTrans.isBusy(true)) {
                showToast(appCtx, AppR.string.wait_retry)
            } else {
                aloud.move(1)
            }
        }
    }

    private fun ttsBackClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (lockClick()) {
                return@OnClickListener
            }
            if (isBusy(true)) {
                showToast(appCtx, AppR.string.wait_retry)
            } else {
                aloud.move(0)
            }
        }
    }

    private fun ttsForwardClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (lockClick()) {
                return@OnClickListener
            }
            if (isBusy(true)) {
                showToast(appCtx, AppR.string.wait_retry)
            } else {
                aloud.move(2)
            }
        }
    }

    private fun pauseBtnClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (lockClick()) {
                return@OnClickListener
            }
            if (isBusy(true)) {
                showToast(appCtx, AppR.string.wait_retry)
                return@OnClickListener
            }
            aloud.pauseOrStop()
            clearBar()
        }
    }

    private fun stopBtnClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (lockClick()) {
                return@OnClickListener
            }
            if (isBusy(true)) {
                showToast(appCtx, AppR.string.wait_retry)
                return@OnClickListener
            }
            aloud.speaking = false
            aloud.clearMove()
            aloud.stop()
            clearBar()
        }
    }

    private fun unlockClickTask(): Runnable {
        return Runnable {
            clickLocked = false
        }
    }

    private fun setNoAutofillTask() {
        if (sheetFrame != null) {
            val webPage = WebNestView(hostActivity)
            this.page = webPage
            webPage.setNoAutofill(true)
            val darkUi = AppState.darkUi
            val page = this.page
            if (darkUi) {
                page?.setBackgroundColor(0xFF212121.toInt())
            } else {
                page?.setBackgroundColor(android.graphics.Color.WHITE)
            }
            this.page?.setVisibility(View.GONE)
            this.page?.setOnLongClickListener(pageLongClick())
            sheetFrame?.addView(this.page, 0, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            val handler = mainHandler
            handler.post(setupTransControlTask())
        }
    }

    private fun pageLongClick(): OnLongClickListener {
        return object : OnLongClickListener {
            override fun onLongClick(view: View?): Boolean {
                return aloud.speaking
            }
        }
    }

    private fun setupTransControlTask(): Runnable {
        fun setupTransControlStep(): Runnable {
            fun preparePageStep(): Runnable {
                fun addTransControl() {
                    if (page == null || transControl != null || transFrame == null || transControlIn != null) {
                        return
                    }
                    transControlIn = WebTransControl(hostActivity ?: return)
                    val handler = mainHandler
                    handler.post(showTransControlTask())
                }
                return Runnable {
                    this.page?.let { page ->
                        urlPending = true
                        page.addJavascriptInterface(
                            WebAppInterface(),
                            "android"
                        )
                        val handler = mainHandler
                        handler.post { addTransControl() }
                    }
                }
            }
            return Runnable {
                this.page?.let { page ->
                    page.setWebViewClient(LocalWebViewClient())
                    val handler = mainHandler
                    handler.post(preparePageStep())
                }
            }
        }
        return Runnable {
            this.page?.let { page ->
                val settings = page.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                page.overScrollMode = 2
                page.setVerticalScrollBarEnabled(false)
                page.setHorizontalScrollBarEnabled(false)
                val handler = mainHandler
                handler.post(setupTransControlStep())
            }
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(page)
            finishHandled = false
        }
    }

    private fun dismissTask(): Runnable {
        return Runnable {
            dismiss()
        }
    }

    private inner class WebAppInterface {

        private fun transState() {
            val dialogViewTrans = this@DialogViewTrans
            dialogViewTrans.transControl?.let { webTransControl ->
                webTransControl.showState(
                    dialogViewTrans.transLang,
                    dialogViewTrans.autoTrans,
                    dialogViewTrans.transState
                )
            }
            dialogViewTrans.stopTts()
            dialogViewTrans.clearBar()
            if (dialogViewTrans.transState != TranslateState.DETECTING) {
                val transText = dialogViewTrans.transText
                dialogViewTrans.transText = null
                if (transText.isNullOrEmpty()) {
                    val page: WebNestView? = if (!AlbumSettings.transPick.value.isNullOrEmpty()) dialogViewTrans.page else null
                    if (!AlbumSettings.transPick.value.isNullOrEmpty() && page != null) {
                        page.evaluateJavascript(
                            "document.cookie",
                            dialogViewTrans.transLangFromCookieCallback()
                        )
                    }
                } else if (!transText.isNullOrEmpty()) {
                    dialogViewTrans.runInBackground(evalLongPressJsTask(dialogViewTrans, transText))
                }
                val context = dialogViewTrans.appCtx
                if (context != null && !DataTrans.instance(context).hasLanguages()) {
                    injectTransJs(dialogViewTrans.page)
                }
                if (dialogViewTrans.transBannerClass.isNullOrEmpty()) {
                    checkTransClassJs(dialogViewTrans.page)
                }
            }
        }

        @JavascriptInterface
        fun onJsResult(callback: String?, result: String?) {
            if (callback.isNullOrEmpty()) {
                return
            }
            val isTransList = callback == "onTransList"
            val dialogViewTrans = this@DialogViewTrans
            if (isTransList) {
                if (dialogViewTrans.page == null || result.isNullOrEmpty()) {
                    return
                }
                dialogViewTrans.transListJson = result
                dialogViewTrans.runInBackground(dialogViewTrans.parseTransResultTask())
                return
            }
            if (callback != "onTransClass") {
                if (callback == "onTtsMark") {
                    val handler = dialogViewTrans.mainHandler
                    handler.post(parseFloatOrTask(dialogViewTrans, result))
                    return
                    return
                }
                return
            }
            if (dialogViewTrans.page != null) {
                if ("0" == result) {
                    dialogViewTrans.transBannerClass = "-"
                    return
                }
                if (result.isNullOrEmpty()) {
                    dialogViewTrans.transBannerClass = "-"
                } else if (dialogViewTrans.transBannerClass.isNullOrEmpty()) {
                    dialogViewTrans.transClassResult = result
                    dialogViewTrans.runInBackground(dialogViewTrans.langPrefixTask())
                }
            }
        }

        @JavascriptInterface
        fun onObserDet(transLang: String?, autoTrans: Int) {
            val dialogViewTrans = this@DialogViewTrans
            if (autoTrans == 0) {
                dialogViewTrans.transState = TranslateState.DETECTING
            } else {
                dialogViewTrans.transState = TranslateState.DETECTED
                dialogViewTrans.autoTrans = autoTrans == 2
                dialogViewTrans.transLang = transLang
                if (AlbumSettings.transPick.value.isNullOrEmpty()) {
                    AlbumSettings.editLocal { set(AlbumSettings.transPick, transLang) }
                    AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                    PrefAlbum.saveTrans(dialogViewTrans.appCtx)
                }
                if (MainUtil.sameObject(dialogViewTrans.transText, transLang)) {
                    dialogViewTrans.transText = null
                }
            }
            dialogViewTrans.transDone = false
            val transFrame = dialogViewTrans.transFrame ?: return
            transFrame.post { transState() }
        }
    }

    init {
        this.hostActivity = mainActivity
        this.appCtx = context
        this.transPick = transPick
        this.pageLang = pageLang
        this.transRunning = true
        this.transPickLast = transPickLast
        this.transCodeLast = AlbumSettings.transCode.value
        speakButton = TransBtn()
        logo = TransLogo().also { it.res = 1 }
        setSheet { Sheet() }
        show()
    }

    // ------------------------------------------------------------------ Compose chrome

    /** A round button whose look the engine sets through the old `MyButtonImage` calls. */
    class TransBtn {
        var visible by mutableStateOf(true)
        var res by mutableIntStateOf(0)
        var loading by mutableStateOf(false)
        var click: View.OnClickListener? = null
        fun setImageResource(newRes: Int) { res = newRes }
        fun setOnClickListener(newClick: View.OnClickListener?) { click = newClick }
        fun setLoading(color: Int, loadingFlag: Boolean) { loading = true }
        fun setLoad(newLoading: Boolean) { loading = newLoading }
    }

    /** The "Google Translate" logo at the bottom end of the text area. */
    class TransLogo {
        var res by mutableIntStateOf(0)
        fun setBackgroundResource(newRes: Int) { res = newRes }
    }


    val mainHandler: Handler = Handler(android.os.Looper.getMainLooper())

    private var barState by mutableStateOf(false)
    private var barVersion by mutableIntStateOf(0)
    private var composedOnce = false

    @androidx.compose.runtime.Composable
    private fun Sheet() {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val dark = AppState.darkUi
        val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        Box(Modifier.fillMaxWidth().heightIn(min = 240.dp, max = screen * 0.7f)) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).also { frame ->
                        sheetFrame = frame
                        contentView = frame
                        if (!composedOnce) {
                            composedOnce = true
                            transState = TranslateState.DETECTING
                            transText = AlbumSettings.transPick.value
                            speakButton?.setOnClickListener(initTtsClick())
                            mainHandler.post { setNoAutofillTask() }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            val play = speakButton
            if (play != null && play.visible) {
                Box(
                    Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = 16.dp).size(48.dp)
                        .background(Color(if (dark) 0xFF505050.toInt() else MainConst.ICON_LIGHT), CircleShape).clip(CircleShape)
                        .clickable { play.click?.onClick(null) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (play.loading) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                    else Icon(
                        painterResource(if (dark) AppR.drawable.baseline_play_arrow_dark_24 else AppR.drawable.baseline_play_arrow_black_24),
                        contentDescription = null,
                    )
                }
            }
            logo?.let { logo ->
                if (logo.res != 0) Image(
                    painterResource(if (dark) AppR.drawable.trans_logo_short_back_dark else AppR.drawable.trans_logo_short_back_color),
                    contentDescription = null, modifier = Modifier.align(Alignment.BottomEnd).width(130.dp).height(24.dp),
                )
            }
        }
        // the line that holds the translate bar
        AndroidView(
            factory = { ctx -> FrameLayout(ctx).also { transFrame = it } },
            modifier = Modifier.fillMaxWidth().height(with(density) { MainApp.dp48.toDp() }),
        )
        if (barState) {
            barVersion
            Row(
                Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 8.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                BarButton(rewindBtn, AppR.drawable.baseline_fast_rewind_black_24)
                BarButton(pauseBtn, AppR.drawable.baseline_pause_black_24)
                BarButton(stopBtn, AppR.drawable.baseline_stop_black_24)
                BarButton(searchBtn, AppR.drawable.outline_search_black_24)
                BarButton(forwardBtn, AppR.drawable.baseline_fast_forward_black_24)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun BarButton(button: TransBtn?, icon: Int) {
        if (button == null) return
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable { button.click?.onClick(null) },
            contentAlignment = Alignment.Center,
        ) {
            if (button.loading) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
            else Icon(painterResource(icon), contentDescription = null)
        }
    }

    /** Shows the playback bar (old `ShowBarTask` / `29` / `35`: a popup window with five round buttons). */
    fun showBar() {
        if (speakBarState != null || transFrame == null) {
            barClosed = false
            return
        }
        transFrame?.setAlpha(0.4f)
        rewindBtn = TransBtn(); pauseBtn = TransBtn(); stopBtn = TransBtn(); searchBtn = TransBtn(); forwardBtn = TransBtn()
        aloud.clearMove()
        currentBtn = stopBtn
        if (isBusy(true)) {
            currentBtn?.setLoading(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), true)
        }
        rewindBtn?.setOnClickListener(LockClick())
        searchBtn?.setOnClickListener(ttsBackClick())
        forwardBtn?.setOnClickListener(ttsForwardClick())
        pauseBtn?.setOnClickListener(pauseBtnClick())
        stopBtn?.setOnClickListener(stopBtnClick())
        speakBarState = Any()
        barState = true
        barVersion++
        barClosed = false
    }

    fun loadPage(pageUrl: String?) {
        if (this.page != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlPending = this.urlPending
            if (isHttp) {
                if (urlPending) {
                    this.urlPending = false
                    this.page?.let { page ->
                        page.post(removeJsBridgeTask())
                        return
                    }
                    return
                }
                return
            }
            if (urlPending) {
                return
            }
            this.urlPending = true
            val page = this.page ?: return
            page.post(addJsBridgeTask())
        }
    }

    fun lockClick(): Boolean {
        if (clickLocked) {
            return true
        }
        clickLocked = true
        val handler = mainHandler
        handler.post(unlockClickTask())
        return false
    }

    /** Hides the playback bar (old: dismissed its popup window). */
    fun clearBar() {
        speakBarState = null
        barState = false
        rewindBtn = null
        pauseBtn = null
        stopBtn = null
        currentBtn = null
        searchBtn = null
        forwardBtn = null
        barVersion++
        transFrame?.setAlpha(1.0f)
    }

    fun isBusy(checkTrans: Boolean): Boolean {
        return transRunning || (checkTrans && autoTrans && !transDone) || transState == TranslateState.DETECTING
    }

    fun resetTts() = aloud.reset()

    /** The translation view's side of [ReadAloud]: its page, language and playback bar. */
    private inner class AloudHost : ReadAloud.Host {
        override val page: WebView? get() = this@DialogViewTrans.page
        override val context: Context? get() = appCtx
        override val activity: Activity? get() = hostActivity
        override val translated: Boolean get() = autoTrans
        override val markWords: Boolean get() = true
        override val controlsShown: Boolean get() = speakBarState != null

        /** TTS setting, translation target or page language (null: the device language). */
        override fun language(): String? = when {
            !TtsSettings.ttsLang.value.isNullOrEmpty() -> TtsSettings.ttsLang.value
            autoTrans && !AlbumSettings.transCode.value.isNullOrEmpty() -> AlbumSettings.transCode.value
            else -> pageLang
        }

        override fun canChangeState(): Boolean = speakButton != null && contentView != null
        override fun onStateChanged() = clearBarNow()
        override fun onStopped() {
            if (autoTrans) {
                speakButton?.visible = true
            }
            currentBtn?.let { button ->
                button.setLoad(false)
                currentBtn = null
            }
        }
        override fun onEngineReady() {
            transRunning = false
        }
    }

    fun stopTts() = aloud.stop()

    public override fun dismiss() {
        if (appCtx == null) {
            return
        }
        if (!transPickLast.isNullOrEmpty() && transPickLast != AlbumSettings.transPick.value) {
            AlbumSettings.editLocal { set(AlbumSettings.transPick, this@DialogViewTrans.transPickLast) }
            AlbumSettings.editLocal { set(AlbumSettings.transCode, this@DialogViewTrans.transCodeLast) }
            PrefAlbum.saveTrans(appCtx)
        }
        transPickLast = null
        transCodeLast = null
        transTextView?.let { mainTransText ->
            mainTransText.release()
            transTextView = null
        }
        resetTts()
        transLangDialog?.let { dialogTransLang ->
            dialogTransLang.dismiss()
            transLangDialog = null
        }
        contentView = null
        this.page?.let { page ->
            destroyWebView(page, true)
            this.page = null
        }
        speakButton = null
        transFrame = null
        transControl?.let { webTransControl ->
            webTransControl.release()
            transControl = null
        }
        hostActivity = null
        appCtx = null
        sheetFrame = null
        logo = null
        transPick = null
        pageLang = null
        pageJs = null
        transItems = null
        pendingUrl = null
        transLang = null
        transText = null
        transBannerClass = null
        baseUrl = null
        super.dismiss()
    }

    /** Back: closes the playback bar first (stopping the reading), then the sheet. */
    fun closeBar() {
        if (speakBarState == null) {
            dismiss()
        } else {
            stopTts()
            clearBar()
        }
    }

    /** Back closes the translate bar first: no preview. */
    override fun backCloses(): Boolean = false

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        closeBar()
    }

    private fun transControlActions(): TransCtrlListener {
        return object : TransCtrlListener {
            override fun onOriginal() {
                val transState = this@DialogViewTrans.transState
                if (transState == TranslateState.DETECTING) {
                    showToast(appCtx, AppR.string.wait_retry)
                } else if (transState == TranslateState.DETECTED) {
                    evalConfirmJs(page, "restore")
                }
            }

            override fun onMenu(view: View?) {
                val dialogTransLang: DialogTransLang? = if (hostActivity != null) this@DialogViewTrans.transLangDialog else null
                if (hostActivity != null && dialogTransLang == null) {
                    if (!DataTrans.instance(appCtx).hasLanguages() && this@DialogViewTrans.transState == TranslateState.DETECTING) {
                        showToast(appCtx, AppR.string.wait_retry)
                        return
                    }
                    val transLangDialog =
                        DialogTransLang(hostActivity, false, TransLangPicked())
                    this@DialogViewTrans.transLangDialog = transLangDialog
                    transLangDialog.setOnDismissListener(TransLangDialogDismiss())
                }
            }

            override fun onTranslate() {
                val transState = this@DialogViewTrans.transState
                if (transState == TranslateState.DETECTING) {
                    showToast(appCtx, AppR.string.wait_retry)
                } else if (transState == TranslateState.DETECTED) {
                    evalConfirmJs(page, "confirm")
                }
            }

            override fun onClose() {
            }
        }
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogViewTrans = this@DialogViewTrans
            val page = dialogViewTrans.page ?: return
            page.setWebLoading(false)
            dialogViewTrans.loadPage(url)
            if (!dialogViewTrans.finishHandled && !url.isNullOrEmpty() && (url != dialogViewTrans.lastFinishedUrl)) {
                dialogViewTrans.finishHandled = true
                dialogViewTrans.lastFinishedUrl = url
                val handler = dialogViewTrans.mainHandler
                handler.post(dialogViewTrans.clearCacheTask())
            }
            dialogViewTrans.loadPending = true
            if (!dialogViewTrans.pendingUrl.isNullOrEmpty()) {
                val pendingUrl = dialogViewTrans.pendingUrl
                dialogViewTrans.loadPending = false
                dialogViewTrans.pendingUrl = null
                evalJsNow(dialogViewTrans.page, pendingUrl, true)
            }
            if (dialogViewTrans.pageJs.isNullOrEmpty()) {
                dialogViewTrans.runInBackground(dialogViewTrans.injectPageJsTask())
            } else {
                evalJsNow(dialogViewTrans.page, dialogViewTrans.pageJs, true)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogViewTrans = this@DialogViewTrans
            val page = dialogViewTrans.page ?: return
            page.setWebLoading(true)
            dialogViewTrans.loadPage(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogViewTrans = this@DialogViewTrans
            dialogViewTrans.page = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogViewTrans.mainHandler
            handler.post(dialogViewTrans.dismissTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val dialogViewTrans = this@DialogViewTrans
            if (dialogViewTrans.page != null && webResourceRequest != null && webResourceRequest.url != null) {
                dialogViewTrans.loadPage(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogViewTrans = this@DialogViewTrans
            if (dialogViewTrans.page != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    dialogViewTrans.loadPage(url)
                }
            }
            return false
        }
    }

    companion object {
    }
}
