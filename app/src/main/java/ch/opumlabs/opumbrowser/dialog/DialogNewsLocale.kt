package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.data.DataTrans
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookLocale
import ch.opumlabs.opumbrowser.db.book.DbRecentLang
import ch.opumlabs.opumbrowser.db.book.DbRecentLang.Companion.addAsync
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg.DialogMsgListener
import ch.opumlabs.opumbrowser.dialog.DialogTransLang.TransNotiListener
import ch.opumlabs.opumbrowser.main.InitialSearch.initials
import ch.opumlabs.opumbrowser.main.InitialSearch.initialMatch
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainLangAdapter
import ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem
import ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangListener
import ch.opumlabs.opumbrowser.main.MainSelectAdapter.MainSelectListener
import ch.opumlabs.opumbrowser.main.MainTransLocale
import ch.opumlabs.opumbrowser.main.MainTransLocale.TransLocaleListener
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.PageScripts.translateJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.UrlUtil.httpsUrl
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainUtil.appLocaleTag
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefFloat.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefImage.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefList.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefRead.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSecret.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefTts.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefVideo.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZone.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtri.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.get
import ch.opumlabs.opumbrowser.ui.browser.DialogFrame
import ch.opumlabs.opumbrowser.view.MyWebSafe
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.WebData

/**
 * News region / language picker ([strArr] the region names, default `news_lang`): search field (also by Korean
 * initials) with a clear button, recent regions (each removable; a delete button clears them, after asking) above all
 * regions, the current one marked; picking one records it as recent and calls [MainSelectListener.onPick]. The translate
 * button (one-time dot `mLocNoti`) toggles translated names under each region (`mLocTrans`, names from [DbBookLocale]
 * or fetched by [MainTransLocale], with the Google Translate badge). When the language names are not cached yet
 * ([DataTrans]) they are fetched once through a hidden WebView with the old JS bridge. The list model
 * ([MainLangAdapter] as data), the search task and the fetches are the old code. Compose now (on
 * [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogNewsLocale(
    mainActivity: android.app.Activity?,
    codes: Array<String?>?,
    mainSelectListener: MainSelectListener?
) : ComposeBottomDialog(mainActivity) {
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var jsReady: Boolean = false
    var urlLoading: Boolean = false
    var pendingJs: String? = null
    var localeTag: String? = null
    var baseUrl: String? = null
    var initialLocale: Boolean = false
    var msgDialog: DialogSetMsg? = null
    var msgShown: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingHtml: String? = null
    var jsResult: String? = null
    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var selectListener: MainSelectListener? = mainSelectListener
    var transListener: TransNotiListener? = null
    var langCodes: Array<String?>? = codes
    var selectedLang: Int = ZtwoSettings.newsLang.value
    var pendingScroll: Int = -1
    /** Hidden holder of the name-fetch WebView and the [MainTransLocale] page (inside the sheet, invisible). */
    var dialogFrame: DialogFrame? = null
    private var queryJob: Job? = null
    var shownItems: MutableList<MainLangAdapter.MainLangItem?>? = null
    var allItems: ArrayList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
    var langAdapter: MainLangAdapter? = null
    var clearMode: Boolean = false
    var queryActive: Boolean = false
    var transLocale: MainTransLocale? = null
    var dbItems: ArrayList<String?>? = null
    var reloadPending: Boolean = false

    val mainHandler: Handler? = Handler(android.os.Looper.getMainLooper())

    private var query by mutableStateOf("")
    private var clearShown by mutableStateOf(false)
    private var deleteShown by mutableStateOf(false)
    private var transShown by mutableStateOf(false)
    private var transBusy by mutableStateOf(false)
    private var transOn by mutableStateOf(ZtwoSettings.locTrans.value)
    private var logoShown by mutableStateOf(false)
    internal var transNoti by mutableStateOf(ZtwoSettings.locNoti.value)
    internal var loading by mutableStateOf(true)
    private var version by mutableIntStateOf(0)
    internal var scrollTo by mutableIntStateOf(-1)


    internal fun refreshList() {
        val adapter = langAdapter
        if (adapter != null) {
            // the selected region's name (old row binding set it while drawing)
            val sel = adapter.sel
            for (k in 0 until adapter.getItemCount()) {
                val item = adapter.itemAt(k) ?: continue
                if (item.rowType == 0 && (item.code == sel || item.code == sel - 1000)) adapter.selectedCode = item.lang
            }
        }
        version++
    }

    init {
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { onQuery(it) },
                    placeholder = { Text(stringResource(AppR.string.search_url)) },
                    singleLine = true,
                    enabled = !loading,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    trailingIcon = {
                        if (clearShown) {
                            IconButton(onClick = { clearQuery() }) {
                                Icon(painterResource(AppR.drawable.outline_cancel_black_18), contentDescription = stringResource(AppR.string.close))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (deleteShown) {
                    IconButton(onClick = { clearModeClick().onClick(null) }) {
                        Icon(painterResource(AppR.drawable.outline_delete_black_20), contentDescription = stringResource(AppR.string.delete))
                    }
                }
                if (transShown) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        val translateLabel = stringResource(AppR.string.translate)
                        if (transBusy) {
                            Spinner(Modifier.size(24.dp))
                        } else {
                            IconButton(onClick = { RefreshTransClick().onClick(null) }, modifier = Modifier.semantics { contentDescription = translateLabel }) {
                                if (transOn) {
                                    Image(painterResource(AppR.drawable.outline_g_translate_color_18), contentDescription = null)
                                } else {
                                    Icon(painterResource(AppR.drawable.outline_g_translate_black_18), contentDescription = null)
                                }
                            }
                            if (transNoti) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 8.dp).size(8.dp)
                                        .background(MaterialTheme.colorScheme.error, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
            Box(Modifier.weight(1f, fill = false).heightIn(min = 72.dp)) {
                AndroidView(
                    factory = { ctx -> DialogFrame(ctx).also { dialogFrame = it } },
                    modifier = Modifier.matchParentSize().alpha(0f),
                )
                val listState = rememberLazyListState()
                val target = scrollTo
                LaunchedEffect(target) {
                    if (target >= 0) {
                        listState.scrollToItem(target)
                        scrollTo = -1
                    }
                }
                val adapter = langAdapter
                @Suppress("UNUSED_VARIABLE") val v = version
                if (adapter != null) {
                    val count = adapter.getItemCount()
                    LazyColumn(state = listState) {
                        items(count) { k ->
                            val item = adapter.itemAt(k)
                            if (item != null) LangRow(adapter, item)
                        }
                    }
                }
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp).align(Alignment.Center))
                }
                if (logoShown) {
                    Image(
                        painterResource(if (AppState.darkUi) AppR.drawable.trans_logo_short_back_dark else AppR.drawable.trans_logo_short_back_color),
                        contentDescription = null,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(width = 130.dp, height = 24.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { dismiss() }) { Text(stringResource(AppR.string.close)) }
            }
        }
        show()
        mainHandler?.post { start() }
    }

    @androidx.compose.runtime.Composable
    private fun LangRow(adapter: MainLangAdapter, item: MainLangItem) {
        if (item.rowType == 2) {
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            return
        }
        val match = item.match
        // old row: the current region's text is coloured (recent rows too); the check mark only in the full list
        val current = item.code == adapter.sel || item.code == adapter.sel - 1000
        val selected = item.rowType == 0 && current
        val highlight = MaterialTheme.colorScheme.error
        fun marked(name: String) = if (adapter.filtered && !match.isNullOrEmpty()) {
            buildAnnotatedString {
                val at = name.lowercase().indexOf(match)
                if (at < 0) append(name) else {
                    append(name.substring(0, at))
                    withStyle(SpanStyle(color = highlight)) { append(name.substring(at, at + match.length)) }
                    append(name.substring(at + match.length))
                }
            }
        } else buildAnnotatedString { append(name) }
        val color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        val translated = item.translated
        ListItem(
            headlineContent = { Text(marked(item.lang ?: ""), color = color) },
            supportingContent = if (adapter.showTranslated && !translated.isNullOrEmpty()) {
                { Text(marked(translated), color = if (current) color else MaterialTheme.colorScheme.onSurfaceVariant) }
            } else null,
            trailingContent = {
                if (item.rowType == 1 && !adapter.filtered) {
                    IconButton(onClick = { adapter.removeRecent(item) }) {
                        Icon(painterResource(AppR.drawable.outline_close_black_18), contentDescription = stringResource(AppR.string.close), modifier = Modifier.size(18.dp))
                    }
                } else if (selected && !adapter.filtered) {
                    Icon(painterResource(AppR.drawable.outline_check_black_24), contentDescription = null, tint = color)
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = if (selected && !adapter.filtered) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.clickable {
                var code = item.code
                if (code >= 1000) code -= 1000
                adapter.listener?.onPick(code, item.lang)
            },
        )
    }

    /** Search text changed. */
    private fun onQuery(newQuery: String) {
        query = newQuery
        var queryText: String? = if (newQuery.isNullOrEmpty()) null else newQuery
        if (queryText.isNullOrEmpty()) {
            applyClearMode(false)
        } else {
            applyClearMode(true)
            queryText = queryText.trim { it <= ' ' }
        }
        val empty = queryText.isNullOrEmpty()
        if (!empty || queryActive) {
            startQuery(queryText)
        }
        queryActive = !empty
    }

    /** Clear button. */
    private fun clearQuery() {
        applyClearMode(false)
        query = ""
        queryActive = false
        startQuery(null)
    }

    /** the list task, then (once) the hidden name fetch. */
    private fun start() {
        if (appContext == null) return
        if (dialogFrame == null) {
            mainHandler?.postDelayed({ start() }, 100)
            return
        }
        refreshTrans()
        mainHandler?.post { startNow() }
    }

    /** Search mode on / off: shows the clear button or the delete / translate buttons. */
    fun applyClearMode(clear: Boolean) {
        clearMode = clear
        clearShown = clear
        if (clear) {
            deleteShown = false
            transShown = false
            transBusy = false
        } else {
            val adapter = langAdapter
            var list: MutableList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
            if (adapter != null && DbRecentLang.limitOf(adapter.recentType) != 0) list = adapter.recent
            deleteShown = !(list.isNullOrEmpty())
            transShown = true
            transBusy = transLocale != null
        }
        version++
    }

    /** Scrolls to the selected region once the list is there. */
    fun scrollPending() {
        val pendingScrollNow = pendingScroll
        pendingScroll = -1
        if (pendingScrollNow < 1 || clearMode) return
        mainHandler?.post(refreshListStep(this, pendingScrollNow))
    }

    /** Translate button state and the Google Translate badge. */
    fun refreshTrans() {
        transOn = ZtwoSettings.locTrans.value
        applyClearMode(clearMode)
        logoShown = ZtwoSettings.locTrans.value && transLocale == null
    }

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        transLocale?.release()
        transLocale = null
        msgDialog?.dismiss()
        msgDialog = null
        queryJob?.cancel()
        langAdapter?.let { mainLangAdapter ->
            mainLangAdapter.lastCount = mainLangAdapter.getItemCount()
            mainLangAdapter.ctx = null
            mainLangAdapter.recent = null
            mainLangAdapter.items = null
            mainLangAdapter.selectedCode = null
            mainLangAdapter.listener = null
            clearHandler(mainLangAdapter.mainHandler)
            mainLangAdapter.mainHandler = null
            langAdapter = null
        }
        webSafe?.let { safe ->
            if (pageLoading) {
                pageLoading = false
                safe.stopLoading()
            }
            destroyWebViewNow(webSafe)
            webSafe = null
        }
        dialogFrame = null
        hostActivity = null
        appContext = null
        selectListener = null
        transListener = null
        langCodes = null
        shownItems = null
        allItems = null
        dbItems = null
        pendingJs = null
        localeTag = null
        baseUrl = null
        super.dismiss()
    }

    private fun startNow() {
        startQuery(null)
        if (DataTrans.instance(appContext)
                .hasLanguages() || this.webSafe != null || dialogFrame == null
        ) {
            return
        }
        val webSafe = MyWebSafe(hostActivity)
        this.webSafe = webSafe
        MainApp.resumeWebTimers(appContext, webSafe)
        this.webSafe?.setVisibility(View.INVISIBLE)
        dialogFrame?.addView(this.webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        mainHandler?.post(loadLangListTask())
    }
    internal inner class LangPicked : MainLangListener {
        override fun onPick(position: Int, lang: String?) {
            if (selectListener == null || lang.isNullOrEmpty()) {
                return
            }
            val mainLangAdapter = langAdapter
            var code: String? = null
            if (mainLangAdapter != null && (mainLangAdapter.recent.isNullOrEmpty() && !MainUtil.sameObject(mainLangAdapter.selectedCode, lang))) {
                code = mainLangAdapter.selectedCode
            }
            DbRecentLang.addAsync(appContext, 0, code, lang)
            selectListener?.onPick(position)
        }
        override fun onRemoved() {
            applyClearMode(clearMode)
        }
    }
    private fun refreshListStep(outer: DialogNewsLocale, position: Int): Runnable {
        return Runnable {
            val dialogNewsLocale = outer
            if (dialogNewsLocale.langAdapter == null || dialogNewsLocale.clearMode) return@Runnable
            dialogNewsLocale.scrollTo = position
        }
    }
    private fun refreshTransListTask(): Runnable {
        fun refreshTransNow() {
            if (appContext == null) {
                return
            }
            refreshTrans()
            langAdapter?.let { mainLangAdapter ->
                val showTranslated = ZtwoSettings.locTrans.value
                val clearMode = this.clearMode
                mainLangAdapter.showTranslated = showTranslated
                if (!clearMode) {
                    refreshList()
                }
            }
            scrollPending()
            reloadPending = false
        }
        return Runnable {
            ensureLocale()
            val items = this.dbItems
            if (items.isNullOrEmpty()) {
                this.dbItems = DbBookLocale.tagsOf(appContext, localeTag)
            }
            val dbItems = this.dbItems
            if (dbItems.isNullOrEmpty()) {
                startTranslate()
                reloadPending = false
                return@Runnable
            }
            applyTranslations()
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { refreshTransNow() }
        }
    }
    internal inner class ReleaseStep : TransLocaleListener {
        override fun onNames(names: ArrayList<String?>?) {
            val mainTransLocale = transLocale ?: return
            mainTransLocale.release()
            transLocale = null
            dbItems = names
            refreshTrans()
            langAdapter?.let { mainLangAdapter ->
                val showTranslated = ZtwoSettings.locTrans.value
                val clearMode = this@DialogNewsLocale.clearMode
                mainLangAdapter.showTranslated = showTranslated
                if (!clearMode) {
                    refreshList()
                }
            }
            scrollPending()
        }
    }
    private fun refreshTransNow() {
        refreshTrans()
    }
    private fun loadLangListTask(): Runnable {
        fun showLangListStep(): Runnable {
            fun prepareWebStep(): Runnable {
                fun runTransScriptStep(): Runnable {
                    return Runnable {
                        if (webSafe == null) {
                            return@Runnable
                        }
                        runInBackground(transScriptTask())
                    }
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                        webSafe.addJavascriptInterface(
                            WebAppInterface(),
                            "android"
                        )
                        val handler = mainHandler
                        if (handler == null) {
                            return@Runnable
                        }
                        handler.post(runTransScriptStep())
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    webSafe.setWebViewClient(LocalWebViewClient())
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post(prepareWebStep())
                }
            }
        }
        return Runnable {
            this.webSafe?.let { webSafe ->
                val settings = webSafe.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                webSafe.overScrollMode = 2
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(showLangListStep())
            }
        }
    }
    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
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
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = false
            webSafe.removeJavascriptInterface("android")
        }
    }


    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = true
            webSafe.addJavascriptInterface(WebAppInterface(), "android")
        }
    }
    private fun transScriptTask(): Runnable {
        fun evalTransScriptStep(): Runnable {
            fun evalJsNowTask(): Runnable {
                return Runnable {
                    val pendingJs: String?
                    if (this.webSafe != null) {
                        pendingJs = translateJs(null)
                        this.pendingJs = pendingJs
                        if (!jsReady || this.pendingJs.isNullOrEmpty()) {
                            return@Runnable
                        }
                        jsReady = false
                        evalJsNow(this.webSafe, this.pendingJs, true)
                        this.pendingJs = null
                    }
                }
            }
            return Runnable {
                val pendingHtml = this.pendingHtml
                this.pendingHtml = null
                if (pendingHtml.isNullOrEmpty()) return@Runnable
                val webSafe = this.webSafe ?: return@Runnable
                StreamUtil.loadHtml(webSafe, baseUrl, pendingHtml)
                runInBackground(evalJsNowTask())
            }
        }
        return Runnable {
            ensureLocale()
            this.pendingHtml =
                "<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes'/></head><body><p>test</p></body></html>"
            baseUrl = httpsUrl("opum_lang_", localeTag)
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            webSafe.post(evalTransScriptStep())
        }
    }
    private fun destroyWebView() {
        if (dialogFrame == null) return
        val safe = webSafe ?: return
        if (pageLoading) {
            pageLoading = false
            safe.stopLoading()
        }
        destroyWebViewNow(webSafe)
        webSafe = null
    }
    private fun jsResultTask(): Runnable {
        fun jsResultStep(): Runnable {
            return Runnable {
                if (dialogFrame == null) return@Runnable
                val webSafe = this.webSafe ?: return@Runnable
                if (pageLoading) {
                    pageLoading = false
                    webSafe.stopLoading()
                }
                destroyWebViewNow(this.webSafe)
                this.webSafe = null
            }
        }
        return Runnable {
            val jsResult = this.jsResult
            this.jsResult = null
            if (this.webSafe != null) {
                parseTransResult(appContext, jsResult)
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(jsResultStep())
            }
        }
    }
    private fun clearModeMsgListener(): DialogMsgListener {
        fun clearModeChosenTask(): Runnable {
            fun applyClearModeTask(): Runnable {
                return Runnable {
                    if (langAdapter != null) {
                        applyClearMode(clearMode)
                        refreshList()
                        msgDialog?.let { dialogSetMsg ->
                            dialogSetMsg.dismiss()
                            msgDialog = null
                        }
                    }
                }
            }
            return Runnable {
                val mainLangAdapter = langAdapter
                if (mainLangAdapter == null) {
                    return@Runnable
                }
                mainLangAdapter.clearRecent()
                mainHandler?.post(applyClearModeTask())
            }
        }
        return object : DialogMsgListener {
            override fun onConfirm() {
                val dialogSetMsg = msgDialog ?: return
                msgShown = false
                dialogSetMsg.startBusy()
                runInBackground(clearModeChosenTask())
            }

            override fun onHelp() {
                val dialogNewsLocale = this@DialogNewsLocale
                dialogNewsLocale.transListener?.let { transNotiListener ->
                    transNotiListener.onDone()
                    return
                }
                if (dialogNewsLocale.hostActivity == null) {
                    return
                }
                dialogNewsLocale.msgShown = true
                val intent = Intent(dialogNewsLocale.appContext, ch.opumlabs.opumbrowser.ui.settings.NewsSettingsActivity::class.java)
                intent.putExtra("EXTRA_NOTI", true)
                intent.putExtra("EXTRA_INDEX", 6)
                dialogNewsLocale.hostActivity?.startActivity(intent)
            }
        }
    }
    internal inner class MsgDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            msgDialog?.let { dialogSetMsg ->
                dialogSetMsg.dismiss()
                msgDialog = null
            }
            if (msgShown) {
                msgShown = false
                if (langAdapter == null) {
                    return
                }
                runInBackground(applyClearModeLaterTask())
            }
        }
    }
    private fun applyClearModeLaterTask(): Runnable {
        fun applyClearModeStep(): Runnable {
            return Runnable {
                if (langAdapter == null) {
                    return@Runnable
                }
                applyClearMode(clearMode)
                refreshList()
            }
        }
        return Runnable {
            val mainLangAdapter = langAdapter
            if (mainLangAdapter == null || !mainLangAdapter.trimRecent()) {
                return@Runnable
            }
            mainHandler?.post(applyClearModeStep())
        }
    }


    private fun clearModeClick(): View.OnClickListener {
        fun showClearModeMsg() {
            val dialogSetMsg: DialogSetMsg? = if (hostActivity == null) null else this.msgDialog
            if (hostActivity == null || dialogSetMsg != null) {
                return
            }
            msgShown = false
            val msgDialog = DialogSetMsg(
                hostActivity,
                true,
                AppR.string.lang_delete,
                AppR.string.delete,
                0,
                clearModeMsgListener()
            )
            this.msgDialog = msgDialog
            msgDialog.setOnDismissListener(MsgDialogDismiss())
        }
        return View.OnClickListener { view ->
            mainHandler?.post { showClearModeMsg() }
        }
    }
    internal inner class RefreshTransClick : View.OnClickListener {
        private fun refreshTransClick() {
            val dialogNewsLocale = this@DialogNewsLocale
            if (ZtwoSettings.locNoti.value) {
                ZtwoSettings.edit(dialogNewsLocale.appContext) { set(ZtwoSettings.locNoti, false) }
                dialogNewsLocale.transNoti = false
            }
            val locTrans = !ZtwoSettings.locTrans.value
            ZtwoSettings.edit(dialogNewsLocale.appContext) { set(ZtwoSettings.locTrans, locTrans) }
            if (ZtwoSettings.locTrans.value) {
                dialogNewsLocale.runInBackground(dialogNewsLocale.refreshTransListTask())
                return
            }
            dialogNewsLocale.refreshTrans()
            dialogNewsLocale.langAdapter?.let { mainLangAdapter ->
                val showTranslated = ZtwoSettings.locTrans.value
                val clearMode = dialogNewsLocale.clearMode
                mainLangAdapter.showTranslated = showTranslated
                if (!clearMode) {
                    this@DialogNewsLocale.refreshList()
                }
            }
            dialogNewsLocale.reloadPending = false
        }
        override fun onClick(view: View?) {
            val allItems = this@DialogNewsLocale.allItems
            if (allItems.isNullOrEmpty() || appContext == null) {
                return
            }
            val mainTransLocale = transLocale
            val context = appContext
            if (mainTransLocale != null) {
                showToast(context, AppR.string.wait_retry)
                return
            }
            if (!DataTrans.instance(context).hasLanguages()) {
                showToast(appContext, AppR.string.wait_retry)
            } else {
                if (reloadPending) {
                    return
                }
                reloadPending = true
                mainHandler?.post { refreshTransClick() }
            }
        }
    }


    /** The language lists: the recent ones (ending in a separator row), all or the matching ones, and whether filtered. */
    private class LangLists(val recent: MutableList<MainLangItem?>?, val items: ArrayList<MainLangItem?>?, val filtered: Boolean)

    /** Builds the language lists (once; later calls reuse them) and filters them by [query]. */
    private fun CoroutineScope.loadLanguages(query: String?): LangLists {
        val ctx = appContext ?: return LangLists(null, null, false)
        val adapter = langAdapter
        val recent: MutableList<MainLangItem?>?
        val all: ArrayList<MainLangItem?>?
        if (adapter != null) {
            recent = if (DbRecentLang.limitOf(adapter.recentType) != 0) adapter.recent else null
            all = allItems
        } else {
            val langs: Array<out String?> = langCodes ?: ctx.resources.getStringArray(AppR.array.news_lang)
            if (langs.isEmpty()) return LangLists(null, null, false)
            recent = readRecent(ctx, langs)
            var list: ArrayList<MainLangItem?>? = ArrayList()
            for (i in langs.indices) {
                if (!isActive) {
                    list = null
                    break
                }
                val item = MainLangItem()
                item.code = i
                item.lang = langs[i]
                item.tag = langs[i]?.lowercase()
                if (selectedLang == item.code) {
                    pendingScroll = (recent?.size ?: 0) + i
                }
                list?.add(item)
            }
            allItems = list
            all = list
        }
        if (all.isNullOrEmpty()) return LangLists(recent, all, false)
        shownItems = recent
        ensureLocale()
        if (ZtwoSettings.locTrans.value) {
            if (dbItems.isNullOrEmpty()) {
                dbItems = DbBookLocale.tagsOf(ctx, localeTag)
            }
            if (dbItems.isNullOrEmpty()) {
                startTranslate()
            } else {
                applyTranslations()
            }
        }
        if (query.isNullOrEmpty()) return LangLists(recent, all, false)
        val lower = query.lowercase()
        val initial = initialLocale
        val out: ArrayList<MainLangItem?> = ArrayList()
        for (item in all) {
            if (!isActive) return LangLists(recent, all, false)
            if (item == null || item.lang.isNullOrEmpty() || item.tag.isNullOrEmpty()) continue
            if (matchInto(item, item.lang, item.tag, lower, initial)) {
                out.add(item)
            } else if (ZtwoSettings.locTrans.value && !item.lowerTrans.isNullOrEmpty() &&
                matchInto(item, item.translated, item.lowerTrans, lower, initial)
            ) {
                out.add(item)
            }
        }
        return LangLists(recent, out, true)
    }

    /** The recently used languages (newest first, up to the limit) with a separator row after them; null for none. */
    private fun CoroutineScope.readRecent(ctx: Context, langs: Array<out String?>): MutableList<MainLangItem?>? {
        if (DbRecentLang.limitOf(0) == 0) return null
        var recent: MutableList<MainLangItem?>? = null
        try {
            DbUtil.query(
                DbRecentLang.get(ctx).writableDatabase,
                "DbRecentLang_table",
                arrayOf<String?>("_id", "_lang"),
                "_type=?",
                arrayOf<String?>("0"),
                "_time DESC"
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val idCol = cursor.getColumnIndex("_id")
                val langCol = cursor.getColumnIndex("_lang")
                var limit = DbRecentLang.limitOf(0)
                if (limit == -1) limit = Int.MAX_VALUE
                var count = 0
                while (true) {
                    if (!isActive) return null
                    val lang = cursor.getString(langCol)
                    val idx = if (lang.isNullOrEmpty()) -1 else langs.indexOf(lang)
                    if (idx != -1 && lang != null) {
                        val item = MainLangItem()
                        item.rowType = 1
                        item.id = cursor.getLong(idCol)
                        item.code = idx + 1000
                        item.lang = lang
                        item.tag = lang.lowercase()
                        if (selectedLang == idx) {
                            selectedLang = item.code
                            pendingScroll = count
                        }
                        if (recent == null) recent = ArrayList()
                        recent.add(item)
                        count++
                    }
                    if (count >= limit || !cursor.moveToNext()) break
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogNewsLocale.readRecent", e)
        }
        if (recent.isNullOrEmpty() || !isActive) return null
        val sep = MainLangItem()
        sep.rowType = 2
        sep.code = -1
        recent.add(sep)
        return recent
    }

    /** Shows the lists: into the adapter once it exists, else builds it (scrolled to the current language). */
    private fun showLanguages(lists: LangLists) {
        if (appContext == null) return
        langAdapter?.let { adapter ->
            adapter.items = lists.items
            adapter.filtered = lists.filtered
            refreshList()
            loading = false
            refreshList()
            return
        }
        val adapter = MainLangAdapter(appContext, 0, lists.recent, lists.items, selectedLang, LangPicked())
        langAdapter = adapter
        adapter.showTranslated = ZtwoSettings.locTrans.value
        applyClearMode(clearMode)
        scrollPending()
        loading = false
        refreshList()
    }

    /** Loads (and filters by [queryText]) the languages in the background. */
    private fun startQuery(queryText: String?) {
        queryJob?.cancel()
        queryJob = taskScope.launch {
            showLanguages(offMain(appContext, "DialogNewsLocale.query") { loadLanguages(queryText) })
        }
    }

    private fun matchInto(item: MainLangItem?, name: String?, lower: String?, match: String?, initial: Boolean): Boolean {
        if (initial) {
            val hit = initialMatch(name, lower, match)
            if (!hit.isNullOrEmpty()) {
                item?.match = hit.lowercase()
                return true
            }
        }
        if (lower == null || match == null) return false
        if (lower.contains(match)) {
            item?.match = match
            return true
        }
        return false
    }

    private inner class WebAppInterface {
        private fun checkLanguagesStep(): Runnable {
            return Runnable {
                val dialogNewsLocale = this@DialogNewsLocale
                val context = dialogNewsLocale.appContext
                if (context == null || DataTrans.instance(context).hasLanguages()) {
                    return@Runnable
                }
                injectTransJs(dialogNewsLocale.webSafe)
            }
        }

        @JavascriptInterface
        fun onJsResult(tag: String?, jsResult: String?) {
            if (tag.isNullOrEmpty() || tag != "onTransList") {
                return
            }
            val dialogNewsLocale = this@DialogNewsLocale
            if (dialogNewsLocale.webSafe != null) {
                if (!jsResult.isNullOrEmpty()) {
                    dialogNewsLocale.jsResult = jsResult
                    dialogNewsLocale.runInBackground(dialogNewsLocale.jsResultTask())
                } else {
                    dialogNewsLocale.mainHandler?.post { dialogNewsLocale.destroyWebView() }
                }
            }
        }

        @JavascriptInterface
        fun onObserDet(innerText: String?, found: Int) {
            if (found == 0) return
            val handler = mainHandler ?: return
            handler.post(checkLanguagesStep())
        }
    }


    fun loadUrl(pageUrl: String?) {
        if (this.webSafe != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    this.webSafe?.let { webSafe ->
                        webSafe.post(removeJsBridgeTask())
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
            val webSafe = this.webSafe ?: return
            webSafe.post(addJsBridgeTask())
        }
    }

    fun startTranslate() {
        if (dialogFrame == null || transLocale != null) {
            return
        }
        ensureLocale()
        transLocale = MainTransLocale(
            hostActivity,
            appContext,
            dialogFrame,
            shownItems,
            allItems,
            localeTag,
            ReleaseStep()
        )
        val handler = mainHandler ?: return
        handler.post { refreshTransNow() }
    }

    fun applyTranslations() {
        val allItems = this.allItems
        if (allItems.isNullOrEmpty()) {
            return
        }
        val size = allItems.size
        var itemIndex = 0
        while (true) {
            var translated: String? = null
            if (itemIndex >= size) {
                try {
                    break
                } catch (_: Exception) {
                    return
                }
            }
            val mainLangItem = allItems[itemIndex]
            itemIndex++
            if (mainLangItem != null) {
                val code = mainLangItem.code
                val dbItems = this.dbItems
                if (dbItems != null && code >= 0 && code < dbItems.size) {
                    translated = dbItems[code]
                }
                mainLangItem.translated = translated
                if (!translated.isNullOrEmpty()) {
                    mainLangItem.lowerTrans = translated.lowercase()
                }
                mainLangItem.corner = 2
            }
        }
        val list: MutableList<MainLangItem?>? = shownItems
        if (list.isNullOrEmpty()) {
            return
        }
        for (item in list) {
            if (item != null && item.rowType == 1) {
                val index = item.code - 1000
                val dbItems = this.dbItems
                val translated =
                    if (dbItems == null || index < 0 || index >= dbItems.size) null else dbItems[index]
                item.translated = translated
                if (!translated.isNullOrEmpty()) {
                    item.lowerTrans = translated.lowercase()
                }
                item.corner = 2
            }
        }
    }

    fun ensureLocale() {
        if (localeTag.isNullOrEmpty()) {
            val appTag = MainUtil.appLocaleTag()
            localeTag = appTag
            var isKorean = false
            if (!appTag.isNullOrEmpty()) {
                val lowerCase = appTag.lowercase()
                if (!lowerCase.isNullOrEmpty()) {
                    isKorean = lowerCase.startsWith("ko")
                }
            }
            initialLocale = isKorean
        }
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogNewsLocale = this@DialogNewsLocale
            if (dialogNewsLocale.webSafe != null) {
                dialogNewsLocale.pageLoading = false
                dialogNewsLocale.loadUrl(url)
                if (!dialogNewsLocale.finishHandled && !url.isNullOrEmpty() && (url != dialogNewsLocale.lastFinishedUrl)) {
                    dialogNewsLocale.finishHandled = true
                    dialogNewsLocale.lastFinishedUrl = url
                    dialogNewsLocale.mainHandler?.post(dialogNewsLocale.clearCacheTask())
                }
                dialogNewsLocale.jsReady = true
                if (dialogNewsLocale.pendingJs.isNullOrEmpty()) {
                    return
                }
                dialogNewsLocale.jsReady = false
                evalJsNow(dialogNewsLocale.webSafe, dialogNewsLocale.pendingJs, true)
                dialogNewsLocale.pendingJs = null
            }
        }
        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogNewsLocale = this@DialogNewsLocale
            if (dialogNewsLocale.webSafe == null) {
                return
            }
            dialogNewsLocale.pageLoading = true
            dialogNewsLocale.loadUrl(url)
        }
        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogNewsLocale = this@DialogNewsLocale
            dialogNewsLocale.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogNewsLocale.mainHandler ?: return true
            handler.post(dialogNewsLocale.dismissTask())
            return true
        }
        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val dialogNewsLocale = this@DialogNewsLocale
            if (dialogNewsLocale.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                dialogNewsLocale.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }
        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogNewsLocale = this@DialogNewsLocale
            if (dialogNewsLocale.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    dialogNewsLocale.loadUrl(url)
                }
            }
            return false
        }
    }



    companion object {
    }
}
