package ch.opumlabs.opumbrowser.widget

import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.webkit.URLUtil
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SuggestOrder
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.search.BrowserSearchSource
import ch.opumlabs.opumbrowser.search.SearchItem
import ch.opumlabs.opumbrowser.search.SearchPanelModel
import ch.opumlabs.opumbrowser.search.SearchSuggestions
import ch.opumlabs.opumbrowser.search.SuggestSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.browser.SuggestionRow
import ch.opumlabs.opumbrowser.ui.browser.SuggestionRowData
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.EngineLogo
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.SuggestEngines
import ch.opumlabs.opumbrowser.web.WebSearch.WebSchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The search box opened from the home-screen search widget and the lock screen's voice search: type to get suggestions
 * (recent searches, history, bookmarks and quick links, each as enabled in the settings), pick one or press search to
 * open it in the browser; the engine button switches the search engine and the microphone starts voice search
 * (`EXTRA_VOICE` starts it straight away). When the app is locked and the screen was not opened from the lock
 * screen (`EXTRA_LOCK`) it hands over to the lock screen first. The class name stays because the widget's pending
 * intents and the lock screen refer to it. Replaces the old `MainActivity`-based screen.
 */
class WidgetSearchActivity : OpumComposeActivity() {

    private var voiceAtStart by mutableStateOf(false)
    private var redirected = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        val fromLock = intent.getBooleanExtra("EXTRA_LOCK", false)
        voiceAtStart = savedInstanceState == null && intent.getBooleanExtra("EXTRA_VOICE", false)
        val context = applicationContext
        MainApp.loadSettingsOnce(context, resources)
        if (fromLock || MainUtil.isLockEnabled()) MainApp.from(context)?.skipLockOnce = true
        if (!fromLock && MainUtil.isLockEnabled()) {
            redirected = true
            super.onCreate(savedInstanceState)
            finishAffinity()
            startActivity(AppIntents.lockIntent(context, SecretSettings.lockType.value).putExtra(Extras.KIND, LockComposeActivity.VOICE_WIDGET).putExtra("EXTRA_VOICE", voiceAtStart))
            return
        }
        super.onCreate(savedInstanceState)
    }

    /** The widget was tapped again while this page was still open behind the home screen. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        voiceAtStart = intent.getBooleanExtra("EXTRA_VOICE", false)
    }

    private fun open(address: String?) {
        if (address.isNullOrEmpty()) return
        // started first: while this page is still there, the app was not left and the lock is not asked for again
        startActivity(WidgetOpenActivity.browser(applicationContext).putExtra("EXTRA_PATH", address))
        finish()
    }

    private fun search(query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        open(UrlExtract.normalizeUrl(applicationContext, value))
    }

    /** The lists to suggest from, as the browser's address bar reads them (history, bookmarks, favourites; each when switched on). */
    private fun loadLists(): SearchSuggestions.Lists {
        val context = applicationContext
        val flags = BrowserSettings.sugType.value
        val shared = Workspaces.sharedKey()
        val history = if ((flags and SearchSuggestions.HISTORY) != 0) historySince()?.let { since ->
            rows(DbBookHistory.get(context).writableDatabase, "DbBookHistory_table", 18, "_secret=? AND _time>?", arrayOf(Workspaces.dataKey(), since.toString()), "_time DESC", 100)
        } else null
        val bookmarks = if ((flags and SearchSuggestions.BOOKMARKS) != 0) {
            rows(DbBookWeb.get(context).writableDatabase, "DbBookWeb_table", 17, "_secret=? AND (_isdir IS NULL OR _isdir<>1)", arrayOf(shared), null, Int.MAX_VALUE)
        } else null
        val favourites = if ((flags and SearchSuggestions.FAVOURITES) != 0) {
            rows(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", 32, "_secret=?", arrayOf(shared), null, Int.MAX_VALUE)
        } else null
        return SearchSuggestions.Lists(history, bookmarks, favourites)
    }

    /** From when on the history is suggested, or null when it is not kept. */
    private fun historySince(): Long? {
        val days = BrowserSettings.historyTime.value
        val secret = SyncSettings.secretMode.value
        if (days == 0 || (secret && SecretSettings.secretHist.value == 0L)) return null
        if (days == -1) return 0L
        val since = System.currentTimeMillis() - days * 86400000L
        return if (secret) maxOf(since, SecretSettings.secretHist.value) else since
    }

    private fun rows(db: SQLiteDatabase, table: String, type: Int, where: String, args: Array<String?>, order: String?, max: Int): List<SearchItem> {
        val list = ArrayList<SearchItem>()
        try {
            DbUtil.query(db, table, arrayOf("_id", "_path", "_title"), where, args, order)?.use {
                while (it.moveToNext() && list.size < max) {
                    val address = it.getString(1)
                    if (!URLUtil.isNetworkUrl(address)) continue
                    list.add(SearchItem().apply { this.type = type; id = it.getLong(0); path = address; title = it.getString(2); urlStart = UrlUtil.schemeKind(address) })
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WidgetSearchActivity.rows", e)
        }
        return list
    }

    private fun suggestSettings() = SuggestSettings(
        order = SuggestOrder.current(), reversed = true, korean = MainUtil.isKoreanLocale(), engine = BrowserSettings.sugEngine.value != 0,
        label = { getString(when (it) { SearchSuggestions.HISTORY -> R.string.history; SearchSuggestions.BOOKMARKS -> R.string.bookmark; else -> R.string.quick_access }) },
    )

    /** The site's stored icon for a suggestion (blocking). */
    private fun icon(item: SearchItem): Bitmap? = item.path?.let { address ->
        val host = UrlUtil.shortHostOf(address)
        ImageUtil.cachedIcon(host)?.takeIf { ImageUtil.isBitmapOk(it) }
            ?: DbBookIcon.iconOf(applicationContext, host)?.also { ImageUtil.cacheIcon(host, it) }
    }

    private fun startVoice(launch: (Intent) -> Unit) {
        try {
            val speech = Intent("android.speech.action.RECOGNIZE_SPEECH")
            speech.putExtra("android.speech.extra.LANGUAGE_MODEL", "web_search")
            MainUtil.languageTag(AppState.appLocale)?.takeIf { it.isNotEmpty() }?.let { speech.putExtra("android.speech.extra.LANGUAGE", it) }
            launch(speech)
        } catch (_: ActivityNotFoundException) {
            MainUtil.showToast(this, R.string.apps_none)
        } catch (_: Exception) {
            MainUtil.showToast(this, R.string.not_supported)
        }
    }

    /**
     * The address bar's typing view without a page behind it: the field at the bottom next to the keyboard, what it offers
     * above it, the nearest first. Nothing typed: the copied text and the recent searches.
     */
    @Composable
    override fun Content() {
        if (redirected) return
        val scope = rememberCoroutineScope()
        val model = remember { SearchPanelModel(BrowserSearchSource(applicationContext), scope, Dispatchers.IO) }
        var text by remember { mutableStateOf(TextFieldValue("")) }
        var clip by remember { mutableStateOf<String?>(null) }
        var clearAsk by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data?.getStringArrayListExtra("android.speech.extra.RESULTS")?.firstOrNull()
            if (result.resultCode == RESULT_OK && !spoken.isNullOrEmpty()) open(UrlExtract.searchUrlFor(spoken)) else if (result.resultCode == RESULT_OK) MainUtil.showToast(this, R.string.fail)
        }

        fun type(value: TextFieldValue) {
            val changed = value.text != text.text
            text = value
            if (changed) model.search(value.text)
        }
        fun fill(value: String) = type(TextFieldValue(value, TextRange(value.length)))

        LaunchedEffect(Unit) {
            model.begin(SearchPanelModel.TYPE_RECENT, suggestSettings())
            try { focus.requestFocus() } catch (e: Exception) { AppLog.skipped("WidgetSearchActivity.Content", e) }
            model.setLists(withContext(Dispatchers.IO) { loadLists() })
        }
        DisposableEffect(Unit) { onDispose { model.end() } }
        LaunchedEffect(voiceAtStart) { if (voiceAtStart) { voiceAtStart = false; startVoice { voice.launch(it) } } }
        // the clipboard can only be read once the window has the focus
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused) {
            if (focused && clip == null) clip = withContext(Dispatchers.IO) { FileNames.clipboardText(applicationContext) }?.trim()?.takeIf { it.isNotEmpty() && it.length < 2000 }
        }

        val typed = text.text.isNotBlank()
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(vertical = 8.dp)) {
                    if (typed) {
                        itemsIndexed(model.rows.asReversed(), key = { index, item -> "${item.itemKind}:${item.type}:${item.id}:$index" }) { _, item ->
                            Row(item, model) { fill(it) }
                        }
                    } else {
                        clip?.let { copied ->
                            item(key = "clip") {
                                AppListItem(
                                    leadingContent = { Icon(painterResource(R.drawable.outline_content_copy_black_20), null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                    headlineContent = { Text(copied, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(stringResource(R.string.copied_text)) },
                                    modifier = Modifier.clickable { if (URLUtil.isValidUrl(copied)) open(copied) else search(copied) },
                                )
                            }
                        }
                        itemsIndexed(model.recent, key = { _, item -> "recent:${item.id}" }) { _, item -> Row(item, model) { fill(it) } }
                        if (model.recent.isNotEmpty()) {
                            item(key = "clear") {
                                TextButton(onClick = { clearAsk = true }, modifier = Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.delete_all)) }
                            }
                        }
                    }
                }
                Field(text, focus, { type(it) }) { startVoice { voice.launch(it) } }
            }
        }

        if (clearAsk) {
            ConfirmDialog(
                message = stringResource(R.string.recent_delete),
                onConfirm = {
                    val secret = SyncSettings.secretMode.value
                    lifecycleScope.launchWork(applicationContext, "WidgetSearch.clearRecent", { DbBookRecent.clearSecret(applicationContext, secret) }) { model.loadShortcuts() }
                },
                onDismiss = { clearAsk = false },
            )
        }
    }

    /** The field as a pill in the theme's colours, like the browser's while typing: the engine, the text, clear or microphone. */
    @Composable
    private fun Field(text: TextFieldValue, focus: FocusRequester, onType: (TextFieldValue) -> Unit, onVoice: () -> Unit) {
        val clear = Color.Transparent
        TextField(
            value = text, onValueChange = onType,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(focus),
            singleLine = true,
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = clear, unfocusedIndicatorColor = clear,
            ),
            placeholder = { Text(stringResource(R.string.web_edit_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, keyboardType = KeyboardType.Uri),
            keyboardActions = KeyboardActions(onSearch = { search(text.text) }),
            leadingIcon = { EngineButton() },
            trailingIcon = {
                if (text.text.isNotEmpty()) IconButton(onClick = { onType(TextFieldValue("")) }) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
                else IconButton(onClick = onVoice) { Icon(painterResource(R.drawable.outline_mic_black_24), contentDescription = stringResource(R.string.voice_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            },
        )
    }

    /** One suggestion or recent search. */
    @Composable
    private fun Row(item: SearchItem, model: SearchPanelModel, fill: (String) -> Unit) {
        val icon by produceState<Bitmap?>(null, item.path) { value = if (item.path.isNullOrEmpty()) null else withContext(Dispatchers.IO) { icon(item) } }
        val engine = ZtwoSettings.searchType.value.let { if (SuggestEngines.hasService(it)) it else -1 }
        SuggestionRow(
            SuggestionRowData(
                rowKind = item.itemKind, type = item.type, title = item.title, url = item.path, query = item.query ?: model.query, urlStart = item.urlStart,
                icon = icon, letterColor = 0, dark = false, reversed = true, corner = 0, engine = engine,
            ),
            onClick = { if (item.itemKind == SearchSuggestions.ROW) item.path?.takeIf { it.isNotEmpty() }?.let { open(if (URLUtil.isValidUrl(it)) it else "http://$it") } ?: search(item.title.orEmpty()) },
            onLongClick = {},
            onDelete = { model.deleteRecent(item) },
            onFill = { fill(item.path?.takeIf { it.isNotEmpty() } ?: "${item.title.orEmpty()} ") },
        )
    }

    /** The search engine's logo; a tap offers the others. */
    @Composable
    private fun EngineButton() {
        var menu by remember { mutableStateOf(false) }
        var selected by remember { mutableIntStateOf(ZtwoSettings.searchType.value) }
        var custom by remember { mutableStateOf<List<WebSchItem>>(emptyList()) }
        LaunchedEffect(Unit) { custom = withContext(Dispatchers.IO) { DbBookSearch.engines(applicationContext)?.filterNotNull().orEmpty() } }

        fun choose(type: Int, address: String?, color: Int) {
            menu = false
            if (type == selected && type < CUSTOM_ENGINES) return
            ZtwoSettings.editLocal { set(ZtwoSettings.searchType, type); set(ZtwoSettings.searchUser, address); set(ZtwoSettings.searchColor, color) }
            PrefZtwo.saveSearch(applicationContext)
            selected = type
        }

        Box {
            IconButton(onClick = { menu = true }) {
                if (selected in MainConst.engineIcons.indices) Logo(selected, stringResource(R.string.search_engine))
                else Icon(Sym.Search, contentDescription = stringResource(R.string.search_engine))
            }
            BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                val enabled = MainUtil.zoneFlags()
                val korean = MainUtil.isKoreanLocale()
                for (position in MainConst.engineNames.indices) {
                    val index = if (korean) MainConst.engineOrderKo[position] else position
                    if (enabled.getOrNull(index) != true) continue
                    DropdownMenuItem(leadingIcon = { Logo(index, null) }, text = { Text(stringResource(MainConst.engineNames[index])) }, onClick = { choose(index, null, 0) })
                }
                for (engine in custom) {
                    DropdownMenuItem(text = { Text(engine.name.orEmpty()) }, onClick = { choose(engine.id.toInt() + CUSTOM_ENGINES, engine.engineUrl, engine.color) })
                }
            }
        }
    }

    @Composable
    private fun Logo(engine: Int, label: String?) = Box(if (label == null) Modifier else Modifier.semantics { contentDescription = label }) {
        EngineLogo(engine, 24.dp) { Icon(painterResource(MainConst.engineIcons[engine]), null, tint = Color.Unspecified, modifier = Modifier.size(24.dp)) }
    }

    private companion object {
        /** Search engines the user added are stored as their id plus this. */
        const val CUSTOM_ENGINES = 100
    }
}
