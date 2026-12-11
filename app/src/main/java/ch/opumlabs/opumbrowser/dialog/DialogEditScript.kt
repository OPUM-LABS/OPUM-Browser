package ch.opumlabs.opumbrowser.dialog

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.DialogInterface
import android.database.Cursor
import android.graphics.Bitmap
import android.os.Handler
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.saveScript
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.UrlUtil.httpsUrl
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.showToastText
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.script.Script
import ch.opumlabs.opumbrowser.script.Script.Companion.parse
import ch.opumlabs.opumbrowser.web.WebSrcView
import org.apache.commons.text.StringEscapeUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Full-screen user-script editor ([childItem] = the script to edit, null = a new one from the template): the source
 * sits in an html textarea inside a [WebSrcView] (read back through the "android" JS interface); the check button
 * saves (parse, name / namespace clash = "exists", else stored in DbBookScript and reported to [EditUrlListener.onSaved]
 * on dismiss), back asks to save when there are changes ([DialogSaveConfirm]). Compose now (on [ComposeFullDialog]:
 * top bar + the web editor + a loading cover); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogEditScript(
    mainActivity: android.app.Activity?,
    childItem: ChildItem?,
    editUrlListener: EditUrlListener?
) : ComposeFullDialog(mainActivity) {
    /** Compose stand-in for the old header buttons and cover view (visibility / enabled). */
    class UiPart(visible: Boolean) {
        var shown by mutableStateOf(visible)
        var on by mutableStateOf(true)
        fun setEnabled(newOn: Boolean) { on = newOn }
    }

    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    val mainHandler: Handler? = ui

    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var editListener: EditUrlListener? = editUrlListener
    var scriptItem: ChildItem? = childItem
    var forceLoad: Boolean = false
    var backButton: UiPart? = null
    var saveButton: UiPart? = null
    var srcView: WebSrcView? = null
    var pageLoading: Boolean = false
    var loadCover: UiPart? = null
    var jsReady: Boolean = false
    var pageReady: Boolean = false
    var scriptName: String? = null
    var scriptTitle: String? = null
    var scriptMatch: String? = null
    var originalText: String? = null
    var currentText: String? = null
    var saveConfirm: DialogSaveConfirm? = null
    var urlLoading: Boolean = false
    var baseUrl: String? = null
    var saving: Boolean = false
    var savePending: Boolean = false
    var localeName: String? = null
    var pageHtml: String? = null
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingJs: String? = null
    var closeAfterSave: Boolean = false
    var edited: Boolean = false
    var pendingText: String? = null
    var needsReload: Boolean = false
    var itemId: Long = 0

    private var web by mutableStateOf<WebSrcView?>(null)
    private var dark by mutableStateOf(AppState.darkUi)

    /** Theme switched while open (called by the list screen). */
    fun applyTheme() {
        dark = AppState.darkUi
        srcView?.setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
    }

    init {
        val back = UiPart(true)
        val save = UiPart(false)
        val cover = UiPart(false)
        backButton = back
        saveButton = save
        loadCover = cover
        setPage {
            val dark = this.dark
            Surface(
                Modifier.fillMaxSize(), color = if (dark) Color.Black else Color(0xFFF8F8F8.toInt()),
                contentColor = if (dark) Color(0xFFFAFAFA.toInt()) else Color.Black,
            ) {
                Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { requestText(true) }, enabled = back.on) {
                            Icon(painterResource(AppR.drawable.outline_chevron_left_black_24), stringResource(AppR.string.navigate_up))
                        }
                        Text(
                            stringResource(AppR.string.user_script_title), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 12.dp),
                        )
                        if (save.shown) {
                            IconButton(onClick = { requestText(false) }, enabled = save.on) {
                                Icon(painterResource(AppR.drawable.outline_check_black_24), stringResource(AppR.string.save))
                            }
                        }
                    }
                    Box(
                        Modifier.weight(1f).fillMaxWidth()
                            .background(if (dark) Color(0xFF212121.toInt()) else Color.White)
                    ) {
                        web?.let { view ->
                            AndroidView(
                                // MATCH_PARENT: with AndroidView's default WRAP_CONTENT the WebView gets a 0-height viewport (100vh = 0).
                                factory = { view.apply { layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT) } }, modifier = Modifier.fillMaxSize().padding(start = 8.dp, top = 8.dp, end = 16.dp, bottom = 8.dp))
                        }
                        if (cover.shown) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
                        }
                    }
                }
            }
        }
        window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setCanceledOnTouchOutside(false)
        show()
        ui.post { start() }
        runInBackground { queryTask() }
    }


    /** the web editor, then its setup ([SetWebViewClientTask]). */
    private fun start() {
        if (appContext == null || hostActivity == null) return
        val webSrcView = WebSrcView(hostActivity)
        webSrcView.setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
        srcView = webSrcView
        web = webSrcView
        loadCover?.shown = true
        ui.post(setWebViewClientTask())
    }

    /** Old `SrcViewListener` (only drew a scroll shadow). */
    private fun srcViewListener(): ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener {
        return object : ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener {
            override fun onCrashAction(action: Int) {}

            override fun openAdvanced() {}

            override fun onProgress(progress: Int) {}

            override fun canPull(): Boolean = false

            override fun onScrollStop() {}

            override fun onBlockCount(count: Int) {}

            override fun onPull(x: Float, y: Float, action: Int): Boolean = false

            override fun onPageCommit(pageUrl: String?) {}
        }
    }

    private fun setWebViewClientTask(): Runnable {
        fun loadPageStep(): Runnable {
            fun startLoadStep(): Runnable {
                return Runnable {
                    srcView?.let { webSrcView ->
                        urlLoading = true
                        webSrcView.addJavascriptInterface(
                            WebAppInterface(),
                            "android"
                        )
                        jsReady = true
                        if (pendingJs.isNullOrEmpty()) return@Runnable
                        val handler = mainHandler ?: return@Runnable
                        handler.post { runPendingJsTask() }
                    }
                }
            }
            return Runnable {
                srcView?.let { webSrcView ->
                    webSrcView.setWebViewClient(LocalWebViewClient())
                    webSrcView.webChromeClient = LocalChromeClient()
                    webSrcView.setListener(srcViewListener())
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post(startLoadStep())
                }
            }
        }
        return Runnable {
            srcView?.let { webSrcView ->
                val settings = webSrcView.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                webSrcView.overScrollMode = 2
                webSrcView.setVerticalScrollBarEnabled(false)
                webSrcView.setHorizontalScrollBarEnabled(false)
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadPageStep())
            }
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(srcView)
            finishHandled = false
        }
    }
    private fun dismissTask(): Runnable {
        return Runnable {
            dismiss()
        }
    }
    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val webSrcView = srcView
            if (webSrcView == null) {
                return@Runnable
            }
            urlLoading = false
            webSrcView.removeJavascriptInterface("android")
        }
    }
    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val webSrcView = srcView
            if (webSrcView == null) {
                return@Runnable
            }
            urlLoading = true
            webSrcView.addJavascriptInterface(WebAppInterface(), "android")
        }
    }
    private fun runPendingJsTask() {
        if (!jsReady || this.pendingJs.isNullOrEmpty()) {
            return
        }
        val pendingJs = this.pendingJs
        this.pendingJs = null
        if (srcView != null) {
            loadCover?.shown = false
            StreamUtil.loadHtml(srcView, baseUrl, pendingJs)
        }
    }
    private fun saveScriptNow() {
        val closeAfterSave = this.closeAfterSave
        val edited = this.edited
        this.closeAfterSave = false
        saving = false
        if (!edited) {
            if (closeAfterSave || forceLoad) {
                dismiss()
                return
            } else {
                saveScript()
                return
            }
        }
        if (!closeAfterSave) {
            saveScript()
            return
        }
        val dialogSaveConfirm: DialogSaveConfirm? = if (hostActivity == null) null else this.saveConfirm
        if (hostActivity == null || dialogSaveConfirm != null) {
            return
        }
        val saveConfirm =
            DialogSaveConfirm(hostActivity, saveConfirmListener())
        this.saveConfirm = saveConfirm
        saveConfirm.setOnDismissListener(SaveConfirmDialogDismiss())
    }
    private fun saveConfirmListener(): DialogSeekListener {
        return object : DialogSeekListener {
            override fun onValue(newValue: Int) {
                val unusedZero: Int = syntheticZero
                (this@DialogEditScript.saveConfirm)?.let { dialogSaveConfirm ->
                    dialogSaveConfirm.dismiss()
                    this@DialogEditScript.saveConfirm = null
                }
                if (newValue == 0) {
                    saveScript()
                } else {
                    dismiss()
                }
            }
        }
    }
    internal inner class SaveConfirmDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val unusedZero: Int = syntheticZero
            val dialogSaveConfirm = saveConfirm ?: return
            dialogSaveConfirm.dismiss()
            saveConfirm = null
        }
    }
    private fun queryTask() {
        val item = scriptItem
        var content: String? = null
        if (item != null) {
            scriptTitle = item.name
            scriptMatch = item.namespace
            if (!item.name.isNullOrEmpty() && !item.namespace.isNullOrEmpty()) {
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbBookScript.get(appContext).writableDatabase,
                        "DbBookScript_table",
                        arrayOf<String?>("_content"),
                        "_name=? AND _namespace=?",
                        arrayOf<String?>(item.name, item.namespace),
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        content = cursor.getString(cursor.getColumnIndex("_content"))
                    }
                } catch (_: Exception) {
                    content = null
                }
                cursor?.close()
            }
        }
        if (item != null && !content.isNullOrEmpty()) {
            forceLoad = true
        } else {
            val title = defaultName()
            content =
                ("// ==UserScript==\n// @name             " + title + "\n// @namespace        "
                        + (if (title.isNullOrEmpty()) null else "userscript://" + title.lowercase())
                        + "\n// @version          1.0\n// @description      User\n// @run-at           document-end\n"
                        + "// @match            https://*\n// ==/UserScript==\n\n(function() {\n\n    // your code here\n\n})();\n")
        }
        originalText = content
        val color = if (AppState.darkUi) "#fafafa;" else "black;"
        val background = if (AppState.darkUi) "#171717;'>" else "white;'>"
        val page = StringBuilder(
            ("<!DOCTYPE html><html dir='auto'><head><meta charset=\"utf-8\"/>"
                    + "<meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/>"
                    + "<style>body{margin:0;padding:0;}</style></head><body><textarea style='display:block;margin:0;padding:0;"
                    + "width:100vw;height:100vh;border:none;outline:none;font-size:12px;color:")
        )
        page.append(color)
        page.append("background-color:")
        page.append(background)
        if (!content.isNullOrEmpty()) {
            var escaped: String?
            try {
                escaped = StringEscapeUtils.escapeHtml4(content)
            } catch (_: Exception) {
                escaped = null
            }
            page.append(escaped)
        }
        page.append("</textarea></body></html>")
        pendingJs = page.toString()
        baseUrl = httpsUrl("opum_script_", null)
        if (jsReady && !pendingJs.isNullOrEmpty() && mainHandler != null) {
            mainHandler.post { runPendingJsTask() }
        }
    }
    private fun defaultNameTask(): Runnable {
        fun applyDefaultName() {
            val unusedZero: Int = syntheticZero
            var text = pendingText
            pendingText = null
            this.backButton?.let { backButton ->
                backButton.setEnabled(true)
                saveButton?.setEnabled(true)
                loadCover?.shown = false
                if (needsReload) {
                    showToast(this.appContext, AppR.string.exist_name)
                } else if (itemId > 0) {
                    dismiss()
                } else {
                    if (text.isNullOrEmpty()) {
                        val sb = StringBuilder("Error\n")
                        text = sb.append(this.appContext?.getString(AppR.string.check_format).orEmpty()).toString()
                    }
                    FileNames.showToastText(this.appContext, text)
                }
            }
            savePending = false
        }
        return Runnable {
            var charset: String?
            var scriptName: String?
            val saved: ChildItem?
            val dataBookScript: DataBookScript?
            val list: MutableList<Long>?
            val unusedZero: Int = syntheticZero
            this.appContext?.let { context ->
                pendingText = null
                needsReload = false
                itemId = 0L
                val childItem = scriptItem
                val currentText = this.currentText
                if (childItem != null) {
                    charset = childItem.path
                    scriptName = childItem.name
                } else {
                    charset = null
                    scriptName = null
                }
                if (charset.isNullOrEmpty()) {
                    scriptName = defaultName()
                    if (scriptName.isNullOrEmpty()) {
                        charset = null
                    } else {
                        charset = "userscript://" + scriptName.lowercase()
                    }
                }
                val localeI: Locale? = if (localeName.isNullOrEmpty()) MainApp.currentLocale() else null
                if (localeName.isNullOrEmpty() && localeI != null) {
                    val language = localeI.language
                    if (!language.isNullOrEmpty()) {
                        val locale = Locale.US
                        val lowerCase = language.lowercase(locale)
                        val country = localeI.country
                        val localeTag = if (!country.isNullOrEmpty()) "$lowerCase-${country.lowercase(locale)}" else null
                        localeName = lowerCase
                        pageHtml = localeTag
                    }
                }
                val script =
                    parse(context, charset, scriptName, currentText, localeName, pageHtml, true)
                pendingText = Script.pendingText
                Script.pendingText = null
                if (script != null) {
                    val name = script.name
                    val namespace = script.namespace
                    if (MainUtil.sameObject(name, scriptTitle) && MainUtil.sameObject(namespace, scriptMatch)) {
                        saved = DbBookScript.saveScript(
                            context,
                            script,
                            childItem,
                            localeName,
                            pageHtml
                        )
                        if (saved != null) {
                            scriptTitle = name
                            scriptMatch = namespace
                            dataBookScript = DataBookScript.instance(context)
                            list = dataBookScript.itemIds
                            if (list != null) {
                                dataBookScript.putItem(saved)
                            }
                            itemId = saved.id
                        }
                    } else {
                        val appContext = this.appContext
                        val dbBookScript = DbBookScript.cached
                        if (name.isNullOrEmpty() || namespace.isNullOrEmpty()) {
                            saved = DbBookScript.saveScript(
                                context,
                                script,
                                childItem,
                                localeName,
                                pageHtml
                            )
                            if (saved != null) {
                                scriptTitle = name
                                scriptMatch = namespace
                                dataBookScript = DataBookScript.instance(context)
                                list = dataBookScript.itemIds
                                if (list != null && list.isNotEmpty()) {
                                    dataBookScript.putItem(saved)
                                }
                                itemId = saved.id
                            }
                        } else if (DbUtil.existsWhere(
                                DbBookScript.get(appContext).writableDatabase,
                                "DbBookScript_table",
                                null,
                                "_name=? AND _namespace=?",
                                arrayOf<String?>(name, namespace)
                            ) == 1
                        ) {
                            needsReload = true
                        } else {
                            saved = DbBookScript.saveScript(
                                context,
                                script,
                                childItem,
                                localeName,
                                pageHtml
                            )
                            if (saved != null) {
                                scriptTitle = name
                                scriptMatch = namespace
                                dataBookScript = DataBookScript.instance(context)
                                list = dataBookScript.itemIds
                                if (list != null) {
                                    dataBookScript.putItem(saved)
                                }
                                itemId = saved.id
                            }
                        }
                    }
                }
            }
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { applyDefaultName() }
        }
    }

    private inner class LocalChromeClient : WebChromeClient() {
        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            if (newProgress == 100) {
                val unusedZero: Int = syntheticZero
                val dialogEditScript = this@DialogEditScript
                if (dialogEditScript.pageReady) {
                    return
                }
                dialogEditScript.pageReady = true
                dialogEditScript.saveButton?.shown = true
            }
        }
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onEditText(currentText: String?) {
            var currentText = currentText
            val unusedZero: Int = syntheticZero
            if (currentText.isNullOrEmpty()) {
                currentText = null
            }
            val dialogEditScript = this@DialogEditScript
            dialogEditScript.currentText = currentText
            dialogEditScript.edited = !MainUtil.sameObject(currentText, dialogEditScript.originalText)
            val handler = dialogEditScript.mainHandler ?: return
            handler.post { dialogEditScript.saveScriptNow() }
        }
    }

    fun loadUrl(pageUrl: String?) {
        if (srcView != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    srcView?.let { webSrcView ->
                        webSrcView.post(removeJsBridgeTask())
                        return
                    }
                    return
                }
                return
            }
            if (urlLoading) {
                return
            }
            this.urlLoading = true
            val webSrcView = srcView ?: return
            webSrcView.post(addJsBridgeTask())
        }
    }

    fun requestText(closeAfterSave: Boolean): Boolean {
        if (!pageReady) return false
        val webSrcView = srcView ?: return false
        if (!saving && !savePending) {
            saving = true
            this.closeAfterSave = closeAfterSave
            evalJs(webSrcView, "android.onEditText(document.querySelector('textarea').value);", true)
        }
        return true
    }

    fun defaultName(): String? {
        var name: String?
        if (!scriptName.isNullOrEmpty()) {
            return scriptName
        }
        val now = System.currentTimeMillis()
        try {
            name =
                SimpleDateFormat("yyyyMMddhhmmssSSS", MainApp.currentLocale()).format(Date(now))
        } catch (_: Exception) {
            name = now.toString()
        }
        val userName = if (name.isNullOrEmpty()) null else "User.$name"
        scriptName = userName
        return userName
    }

    fun saveScript() {
        if (srcView == null || editListener == null) {
            return
        }
        if (currentText.isNullOrEmpty()) {
            showToast(appContext, AppR.string.empty)
            return
        }
        savePending = true
        backButton?.setEnabled(false)
        saveButton?.setEnabled(false)
        loadCover?.shown = true
        runInBackground(defaultNameTask())
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogEditScript = this@DialogEditScript
            if (dialogEditScript.srcView != null) {
                dialogEditScript.pageLoading = false
                dialogEditScript.loadUrl(url)
                if (!dialogEditScript.finishHandled && !url.isNullOrEmpty() && (url != dialogEditScript.lastFinishedUrl)) {
                    dialogEditScript.finishHandled = true
                    dialogEditScript.lastFinishedUrl = url
                    dialogEditScript.mainHandler?.post(dialogEditScript.clearCacheTask())
                }
                if (dialogEditScript.pageReady) {
                    return
                }
                dialogEditScript.pageReady = true
                val saveButton = dialogEditScript.saveButton ?: return
                saveButton.shown = true
            }
        }
        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogEditScript = this@DialogEditScript
            if (dialogEditScript.srcView == null) {
                return
            }
            dialogEditScript.pageLoading = true
            dialogEditScript.loadUrl(url)
        }
        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val unusedZero: Int = syntheticZero
            val dialogEditScript = this@DialogEditScript
            dialogEditScript.srcView = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogEditScript.mainHandler ?: return true
            handler.post(dialogEditScript.dismissTask())
            return true
        }
        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val dialogEditScript = this@DialogEditScript
            if (dialogEditScript.srcView != null && webResourceRequest != null && webResourceRequest.url != null) {
                dialogEditScript.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }
        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogEditScript = this@DialogEditScript
            if (dialogEditScript.srcView != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    dialogEditScript.loadUrl(url)
                }
            }
            return true
        }
    }

    /** Back may first ask to save the changes: no preview. */
    override fun backCloses(): Boolean = false

    fun tryClose() {
        if (requestText(true)) return
        dismiss()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        tryClose()
    }

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        saveConfirm?.dismiss()
        saveConfirm = null
        editListener?.let { editUrlListener ->
            // Cleared first: the list's listener dismisses this dialog again from inside the callback.
            editListener = null
            val itemIdNow = itemId
            if (itemIdNow > 0) editUrlListener.onSaved(itemIdNow, null, null)
        }
        srcView?.let { webSrcView ->
            if (pageLoading) {
                pageLoading = false
                webSrcView.stopLoading()
            }
            destroyWebViewNow(srcView)
            srcView = null
        }
        hostActivity = null
        appContext = null
        scriptItem = null
        scriptName = null
        scriptTitle = null
        scriptMatch = null
        originalText = null
        currentText = null
        baseUrl = null
        localeName = null
        pageHtml = null
        super.dismiss()
    }

    companion object {
        const val syntheticZero: Int = 0
    }
}
