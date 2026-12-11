package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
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
import ch.opumlabs.opumbrowser.db.book.DbRecentLang
import ch.opumlabs.opumbrowser.db.book.DbRecentLang.Companion.addAsync
import ch.opumlabs.opumbrowser.dialog.DialogSetMsg.DialogMsgListener
import ch.opumlabs.opumbrowser.main.InitialSearch.initials
import ch.opumlabs.opumbrowser.main.InitialSearch.initialMatch
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainLangAdapter
import ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem
import ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangListener
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.PageScripts.translateJs
import ch.opumlabs.opumbrowser.main.PageScripts.injectTransJs
import ch.opumlabs.opumbrowser.main.MainUtil.isKoreanLocale
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.MainUtil.parseTransResult
import ch.opumlabs.opumbrowser.main.UrlUtil.httpsUrl
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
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
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.get
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
 * Translation target language picker (news language when [newsMode]): search field (also by Korean initials) with a
 * clear button, recent languages (each removable; a delete button clears them, after asking) above all languages,
 * the current one marked; picking one stores it (`AlbumSettings.transPick.value` / `ZtwoSettings.newsPick.value`), records it as recent and calls
 * [TransLangListener]. When the language names are not cached yet ([DataTrans]) they are fetched once through a hidden
 * WebView with the old JS bridge. The list model ([MainLangAdapter] as data), the search task and the fetch are the
 * old code. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogTransLang(
    mainActivity: android.app.Activity?,
    newsMode: Boolean,
    transLangListener: TransLangListener?,
) : ComposeBottomDialog(mainActivity) {
    var msgShown: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingHtml: String? = null
    var jsResult: String? = null
    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var langListener: TransLangListener? = transLangListener
    var transListener: TransNotiListener? = null
    var newsMode: Boolean = newsMode
    var recentType: Int = if (newsMode) 1 else 2
    var pickedLang: String? = if (newsMode) ZtwoSettings.newsPick.value else AlbumSettings.transPick.value
    var selectedLang: Int = -1
    var scrollPos: Int = -1
    var koreanLocale: Boolean = MainUtil.isKoreanLocale()
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var jsReady: Boolean = false
    var urlLoading: Boolean = false
    var pendingJs: String? = null
    var baseUrl: String? = null
    private var queryJob: Job? = null
    var allItems: ArrayList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
    var langAdapter: MainLangAdapter? = null
    /** Search text present (clear button shown). */
    var clearMode: Boolean = false
    var queryActive: Boolean = false
    var msgDialog: DialogSetMsg? = null

    val mainHandler: Handler? = Handler(Looper.getMainLooper())

    private var query by mutableStateOf("")
    private var clearShown by mutableStateOf(false)
    private var deleteShown by mutableStateOf(false)
    internal var loading by mutableStateOf(true)
    private var version by mutableIntStateOf(0)
    internal var scrollTo by mutableIntStateOf(-1)
    private var webHolder: android.widget.FrameLayout? = null

    internal fun refreshList() {
        val adapter = langAdapter
        if (adapter != null) {
            // the selected language's name (old row binding set it while drawing)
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
                            IconButton(onClick = { onQuery(""); applyClearMode(false); startQuery(null) }) {
                                Icon(painterResource(AppR.drawable.outline_cancel_black_18), contentDescription = stringResource(AppR.string.close))
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                if (deleteShown) {
                    IconButton(onClick = { askDeleteRecent() }) {
                        Icon(painterResource(AppR.drawable.outline_delete_black_20), contentDescription = stringResource(AppR.string.delete))
                    }
                }
            }
            Box(Modifier.weight(1f, fill = false).heightIn(min = 72.dp)) {
                AndroidView(
                    factory = { ctx -> android.widget.FrameLayout(ctx).also { webHolder = it } },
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
        val name = item.lang ?: ""
        val match = item.match
        val selected = item.rowType == 0 && !adapter.filtered && (item.code == adapter.sel || item.code == adapter.sel - 1000)
        val label = if (adapter.filtered && !match.isNullOrEmpty()) {
            buildAnnotatedString {
                val at = name.lowercase().indexOf(match)
                if (at < 0) append(name) else {
                    append(name.substring(0, at))
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) { append(name.substring(at, at + match.length)) }
                    append(name.substring(at + match.length))
                }
            }
        } else buildAnnotatedString { append(name) }
        ListItem(
            headlineContent = { Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
            trailingContent = {
                if (item.rowType == 1) {
                    IconButton(onClick = { adapter.removeRecent(item) }) {
                        Icon(painterResource(AppR.drawable.outline_close_black_18), contentDescription = stringResource(AppR.string.close), modifier = Modifier.size(18.dp))
                    }
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            ),
            modifier = Modifier.clickable {
                var code = item.code
                if (code >= 1000) code -= 1000
                adapter.listener?.onPick(code, item.lang)
            },
        )
    }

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
        if (!empty || queryActive) startQuery(queryText)
        queryActive = !empty
    }

    private fun askDeleteRecent() {
        if (hostActivity == null || msgDialog != null) return
        msgShown = false
        val msg = DialogSetMsg(hostActivity, true, AppR.string.lang_delete, AppR.string.delete, 0, applyClearModeStep())
        msgDialog = msg
        msg.setOnDismissListener(MsgDialogDismiss())
    }

    /** Shows the list, or first fetches the language names through the hidden WebView. */
    private fun start() {
        if (DataTrans.instance(appContext).hasLanguages()) {
            startQuery(null)
            return
        }
        val act = hostActivity ?: return
        val holder = webHolder
        if (webSafe != null || holder == null) {
            mainHandler?.postDelayed({ start() }, 100)
            return
        }
        val web = MyWebSafe(act)
        webSafe = web
        MainApp.resumeWebTimers(appContext, web)
        web.setVisibility(View.INVISIBLE)
        holder.addView(web, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        mainHandler?.post(setWebViewClientTask())
    }

    private fun setWebViewClientTask(): Runnable {
        fun loadPageStep(): Runnable {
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
                handler.post(loadPageStep())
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
            this.pendingHtml =
                "<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=5.0,user-scalable=yes'/></head><body><p>test</p></body></html>"
            baseUrl = httpsUrl("opum_lang_", null)
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            webSafe.post(evalTransScriptStep())
        }
    }

    private fun releaseWebNow() {
        releaseWeb()
    }

    private fun jsResultTask(): Runnable {
        fun releaseWebNow() {
            releaseWeb()
        }
        return Runnable {
            val jsResult = this.jsResult
            this.jsResult = null
            if (webSafe != null) {
                parseTransResult(appContext, jsResult)
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { releaseWebNow() }
            }
        }
    }

    internal inner class LangPicked : MainLangListener {
        override fun onPick(position: Int, lang: String?) {
            if (langListener == null || lang.isNullOrEmpty()) {
                return
            }
            if (newsMode) {
                if (!ZtwoSettings.newsTitle.value || lang != ZtwoSettings.newsPick.value) {
                    ZtwoSettings.editLocal { set(ZtwoSettings.newsTitle, true) }
                    ZtwoSettings.editLocal { set(ZtwoSettings.newsPick, lang) }
                    val context = appContext
                    val prefZtwo: PrefZtwo? = if (context != null) PrefZtwo.get(context, false) else null
                    if (context != null && prefZtwo != null) {
                        prefZtwo.putBool("mNewsTitle", ZtwoSettings.newsTitle.value)
                        prefZtwo.putString("mNewsPick", ZtwoSettings.newsPick.value)
                        prefZtwo.saveAsync()
                    }
                }
            } else if (lang != AlbumSettings.transPick.value) {
                AlbumSettings.editLocal { set(AlbumSettings.transPick, lang) }
                AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                PrefAlbum.saveTrans(appContext)
            }
            val mainLangAdapter = langAdapter
            var code: String? = null
            if (mainLangAdapter != null && (mainLangAdapter.recent.isNullOrEmpty() && !MainUtil.sameObject(mainLangAdapter.selectedCode, lang))) {
                code = mainLangAdapter.selectedCode
            }
            DbRecentLang.addAsync(appContext, recentType, code, lang)
            langListener?.onLanguage(lang)
        }

        override fun onRemoved() {
            applyClearMode(clearMode)
            refreshList()
        }
    }

    private fun applyClearModeStep(): DialogMsgListener {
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
                val dialogTransLang = this@DialogTransLang
                dialogTransLang.transListener?.let { transNotiListener ->
                    transNotiListener.onDone()
                    return
                }
                if (dialogTransLang.hostActivity == null) {
                    return
                }
                dialogTransLang.msgShown = true
                val intent = Intent(dialogTransLang.appContext, ch.opumlabs.opumbrowser.ui.settings.TransSettingsActivity::class.java)
                intent.putExtra("EXTRA_NOTI", true)
                intent.putExtra("EXTRA_INDEX", 3)
                dialogTransLang.hostActivity?.startActivity(intent)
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
        fun applyClearModeNow() {
            if (langAdapter == null) {
                return
            }
            applyClearMode(clearMode)
            refreshList()
        }
        return Runnable {
            val mainLangAdapter = langAdapter
            if (mainLangAdapter == null || !mainLangAdapter.trimRecent()) {
                return@Runnable
            }
            mainHandler?.post { applyClearModeNow() }
        }
    }

    /** The language lists: the recent ones (ending in a divider row), all or the matching ones, and whether filtered. */
    private class LangLists(val recent: MutableList<MainLangItem?>?, val items: ArrayList<MainLangItem?>?, val filtered: Boolean)

    /** Builds the language lists (once; later calls reuse them) and filters them by [query]. */
    private fun CoroutineScope.loadLanguages(query: String?): LangLists {
        if (appContext == null) return LangLists(null, null, false)
        val recent: MutableList<MainLangItem?>?
        val all: ArrayList<MainLangItem?>?
        val adapter = langAdapter
        if (adapter != null) {
            // Adapter already built: reuse its recent list and the full language list.
            recent = if (DbRecentLang.limitOf(adapter.recentType) != 0) adapter.recent else null
            all = allItems
        } else {
            val langs = DataTrans.instance(appContext).languages
            if (langs.isNullOrEmpty()) return LangLists(null, null, false)
            recent = loadRecent(langs)
            var list: ArrayList<MainLangItem?>? = ArrayList()
            for (code in langs.indices) {
                if (!isActive) {
                    list = null
                    break
                }
                val item = MainLangItem()
                item.code = code
                item.lang = langs[code]
                item.tag = item.lang?.lowercase()
                if (!pickedLang.isNullOrEmpty() && pickedLang == item.lang) {
                    pickedLang = null
                    selectedLang = item.code
                    scrollPos = (recent?.size ?: 0) + code
                }
                list?.add(item)
            }
            allItems = list
            all = list
        }
        if (all.isNullOrEmpty() || query.isNullOrEmpty()) return LangLists(recent, all, false)
        // Filter by the search query.
        val lower = query.lowercase()
        val result: ArrayList<MainLangItem?> = ArrayList()
        for (item in all) {
            if (!isActive) return LangLists(recent, all, false)
            if (item == null || item.lang.isNullOrEmpty() || item.tag.isNullOrEmpty()) continue
            if (koreanLocale) {
                val match = initialMatch(item.lang, item.tag, lower)
                if (!match.isNullOrEmpty()) {
                    item.match = match.lowercase()
                    result.add(item)
                    continue
                }
            }
            if (item.tag?.contains(lower) == true) {
                item.match = lower
                result.add(item)
            }
        }
        return LangLists(recent, result, true)
    }

    /** Recently used languages (newest first, limited per type) followed by a divider item; null for none or when cancelled. */
    private fun CoroutineScope.loadRecent(langs: List<String?>): MutableList<MainLangItem?>? {
        val type = recentType
        if (DbRecentLang.limitOf(type) == 0) return null
        var recent: MutableList<MainLangItem?>? = null
        try {
            DbUtil.query(
                DbRecentLang.get(appContext).writableDatabase,
                "DbRecentLang_table",
                arrayOf<String?>("_id", "_lang"),
                "_type=?",
                arrayOf<String?>(type.toString()),
                "_time DESC"
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return@use
                val idCol = cursor.getColumnIndex("_id")
                val langCol = cursor.getColumnIndex("_lang")
                var limit = DbRecentLang.limitOf(type)
                if (limit == -1) limit = Int.MAX_VALUE
                var count = 0
                do {
                    if (!isActive) return null
                    val lang = cursor.getString(langCol)
                    val index = if (!lang.isNullOrEmpty()) langs.indexOf(lang) else 0
                    if (!lang.isNullOrEmpty() && index != -1) {
                        val item = MainLangItem()
                        item.rowType = 1
                        item.id = cursor.getLong(idCol)
                        item.code = index + 1000
                        item.lang = lang
                        item.tag = lang.lowercase()
                        if (!pickedLang.isNullOrEmpty() && pickedLang == item.lang) {
                            pickedLang = null
                            selectedLang = item.code
                            scrollPos = count
                        }
                        if (recent == null) recent = ArrayList()
                        recent.add(item)
                        count++
                    }
                } while (count < limit && cursor.moveToNext())
            }
        } catch (_: Exception) {
            // keep whatever was read before the failure
        }
        if (recent.isNullOrEmpty() || !isActive) return null
        val divider = MainLangItem()
        divider.rowType = 2
        divider.code = -1
        recent.add(divider)
        return recent
    }

    /** Shows the lists: into the adapter once it exists, else builds it (scrolled to the picked language). */
    private fun showLanguages(lists: LangLists) {
        langAdapter?.let { adapter ->
            adapter.items = lists.items
            adapter.filtered = lists.filtered
            refreshList()
            return
        }
        val adapter = MainLangAdapter(appContext, recentType, lists.recent, lists.items, selectedLang, LangPicked())
        langAdapter = adapter
        applyClearMode(clearMode)
        refreshList()
        loading = false
        if (scrollPos >= 1) scrollTo = scrollPos
    }

    interface TransLangListener {
        fun onLanguage(lang: String?)
    }

    interface TransNotiListener {
        fun onDone()
    }

    private inner class WebAppInterface {

        private fun checkLanguagesStep(): Runnable {
            return Runnable {
                val dialogTransLang = this@DialogTransLang
                val context = dialogTransLang.appContext
                if (context == null || DataTrans.instance(context).hasLanguages()) {
                    return@Runnable
                }
                injectTransJs(dialogTransLang.webSafe)
            }
        }

        @JavascriptInterface
        fun onJsResult(tag: String?, jsResult: String?) {
            if (tag.isNullOrEmpty() || tag != "onTransList") {
                return
            }
            val dialogTransLang = this@DialogTransLang
            if (dialogTransLang.webSafe != null) {
                if (!jsResult.isNullOrEmpty()) {
                    dialogTransLang.jsResult = jsResult
                    dialogTransLang.runInBackground(dialogTransLang.jsResultTask())
                } else {
                    dialogTransLang.mainHandler?.post { dialogTransLang.releaseWebNow() }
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

    fun startQuery(query: String?) {
        queryJob?.cancel()
        queryJob = taskScope.launch {
            showLanguages(offMain(appContext, "DialogTransLang.query") { loadLanguages(query) })
        }
    }

    /** Clear button (search text) or recent-delete button. */
    fun applyClearMode(clear: Boolean) {
        clearMode = clear
        clearShown = clear
        if (clear) {
            deleteShown = false
            return
        }
        val adapter = langAdapter
        var list: MutableList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
        if (adapter != null && DbRecentLang.limitOf(adapter.recentType) != 0) list = adapter.recent
        deleteShown = !(list.isNullOrEmpty())
    }

    /** The language names arrived (or failed): drop the WebView and show the list. */
    fun releaseWeb() {
        webSafe?.let { web ->
            if (pageLoading) {
                pageLoading = false
                web.stopLoading()
            }
            webHolder?.removeView(web)
            destroyWebViewNow(webSafe)
            webSafe = null
        }
        if (DataTrans.instance(appContext).hasLanguages()) {
            startQuery(null)
        } else {
            loading = false
            showToast(appContext, AppR.string.fail)
        }
    }

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        msgDialog?.dismiss()
        msgDialog = null
        queryJob?.cancel()
        webSafe?.let { web ->
            if (pageLoading) {
                pageLoading = false
                web.stopLoading()
            }
            webHolder?.removeView(web)
            destroyWebViewNow(webSafe)
            webSafe = null
        }
        langAdapter?.let { adapter ->
            adapter.lastCount = adapter.getItemCount()
            adapter.ctx = null
            adapter.recent = null
            adapter.items = null
            adapter.selectedCode = null
            adapter.listener = null
            clearHandler(adapter.mainHandler)
            adapter.mainHandler = null
            langAdapter = null
        }
        hostActivity = null
        appContext = null
        langListener = null
        transListener = null
        pickedLang = null
        pendingJs = null
        baseUrl = null
        allItems = null
        super.dismiss()
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogTransLang = this@DialogTransLang
            if (dialogTransLang.webSafe != null) {
                dialogTransLang.pageLoading = false
                dialogTransLang.loadUrl(url)
                if (!dialogTransLang.finishHandled && !url.isNullOrEmpty() && (url != dialogTransLang.lastFinishedUrl)) {
                    dialogTransLang.finishHandled = true
                    dialogTransLang.lastFinishedUrl = url
                    dialogTransLang.mainHandler?.post(dialogTransLang.clearCacheTask())
                }
                dialogTransLang.jsReady = true
                if (dialogTransLang.pendingJs.isNullOrEmpty()) {
                    return
                }
                dialogTransLang.jsReady = false
                evalJsNow(dialogTransLang.webSafe, dialogTransLang.pendingJs, true)
                dialogTransLang.pendingJs = null
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogTransLang = this@DialogTransLang
            if (dialogTransLang.webSafe == null) {
                return
            }
            dialogTransLang.pageLoading = true
            dialogTransLang.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogTransLang = this@DialogTransLang
            dialogTransLang.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogTransLang.mainHandler ?: return true
            handler.post(dialogTransLang.dismissTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val dialogTransLang = this@DialogTransLang
            if (dialogTransLang.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                dialogTransLang.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val dialogTransLang = this@DialogTransLang
            if (dialogTransLang.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    dialogTransLang.loadUrl(url)
                }
            }
            return false
        }
    }

    companion object {
    }
}
