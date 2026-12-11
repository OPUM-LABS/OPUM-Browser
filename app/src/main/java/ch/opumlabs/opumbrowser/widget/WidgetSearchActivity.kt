package ch.opumlabs.opumbrowser.widget

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.Extras
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import androidx.compose.runtime.mutableIntStateOf
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import android.content.ActivityNotFoundException
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.URLUtil
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.web.WebSearch.WebSchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * The search box opened from the home-screen search widget and the lock screen's voice search: type to get suggestions
 * (recent searches, history, bookmarks and quick links, each as enabled in the settings), pick one or press search to
 * open it in the browser; the engine button switches the search engine and the microphone starts voice search
 * (`EXTRA_VOICE` starts it straight away). When the app is locked and the screen was not opened from the lock
 * screen (`EXTRA_LOCK`) it hands over to the lock screen first. The class name stays because the widget's pending
 * intents and the lock screen refer to it. Replaces the old `MainActivity`-based screen.
 */
class WidgetSearchActivity : OpumComposeActivity() {

    private class Suggestion(val suggestKind: Int, val id: Long, val title: String?, val address: String?)

    private var voiceAtStart = false
    private var redirected = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        val fromLock = intent.getBooleanExtra("EXTRA_LOCK", false)
        voiceAtStart = intent.getBooleanExtra("EXTRA_VOICE", false)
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

    private fun open(address: String?) {
        if (address.isNullOrEmpty()) return
        finishAffinity()
        startActivity(AppIntents.browserIntent(applicationContext).putExtra("EXTRA_PATH", address))
    }

    private fun search(query: String) {
        val value = query.trim()
        if (value.isEmpty()) return
        open(UrlExtract.normalizeUrl(applicationContext, value))
    }

    private fun loadSuggestions(): List<Suggestion> {
        val context = applicationContext
        val result = ArrayList<Suggestion>()
        val flags = BrowserSettings.sugType.value
        val recentOn = (flags and 2) == 2
        val historyOn = (flags and 4) == 4
        val bookmarksOn = (flags and 8) == 8
        val quickOn = (flags and 16) == 16
        val secret = ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey()
        if (recentOn && DbBookRecent.isEnabled()) {
            try {
                DbBookRecent.loadItems(context)?.forEach { item -> if (item != null) result.add(Suggestion(37, item.id, item.title, null)) }
            } catch (e: Exception) {
                AppLog.skipped("WidgetSearchActivity.loadSuggestions", e)
            }
        }
        if (quickOn) {
            try {
                DbUtil.query(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", arrayOf("_id", "_path", "_title"), "_secret=?", arrayOf(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()), null)?.use {
                    val id = it.getColumnIndex("_id"); val path = it.getColumnIndex("_path"); val title = it.getColumnIndex("_title")
                    while (it.moveToNext()) {
                        val address = it.getString(path)
                        if (URLUtil.isNetworkUrl(address)) result.add(Suggestion(32, it.getLong(id), it.getString(title), address))
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WidgetSearchActivity.loadSuggestions", e)
            }
        }
        if (historyOn && BrowserSettings.historyTime.value != 0 && !(SyncSettings.secretMode.value && SecretSettings.secretHist.value == 0L)) {
            var since = 0L
            if (BrowserSettings.historyTime.value != -1) {
                since = System.currentTimeMillis() - BrowserSettings.historyTime.value * 86400000L
                if (SyncSettings.secretMode.value && SecretSettings.secretHist.value > since) since = SecretSettings.secretHist.value
            }
            try {
                DbUtil.query(DbBookHistory.get(context).writableDatabase, "DbBookHistory_table", arrayOf("_id", "_path", "_title"), "_secret=? AND _time>?", arrayOf(secret, since.toString()), "_time DESC")?.use {
                    val id = it.getColumnIndex("_id"); val path = it.getColumnIndex("_path"); val title = it.getColumnIndex("_title")
                    var count = 0
                    while (it.moveToNext() && count < 100) {
                        val address = it.getString(path)
                        if (URLUtil.isNetworkUrl(address)) { result.add(Suggestion(18, it.getLong(id), it.getString(title), address)); count++ }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WidgetSearchActivity.loadSuggestions", e)
            }
        }
        if (bookmarksOn) {
            try {
                DbUtil.query(DbBookWeb.get(context).writableDatabase, "DbBookWeb_table", arrayOf("_id", "_isdir", "_path", "_title"), "_secret=?", arrayOf(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()), null)?.use {
                    val id = it.getColumnIndex("_id"); val dir = it.getColumnIndex("_isdir"); val path = it.getColumnIndex("_path"); val title = it.getColumnIndex("_title")
                    while (it.moveToNext()) {
                        if (it.getInt(dir) == 1) continue
                        val address = it.getString(path)
                        if (URLUtil.isNetworkUrl(address)) result.add(Suggestion(17, it.getLong(id), it.getString(title), address))
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WidgetSearchActivity.loadSuggestions", e)
            }
        }
        return result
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

    @Composable
    override fun Content() {
        if (redirected) return
        val context: Context = this
        var query by remember { mutableStateOf("") }
        var items by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
        var clip by remember { mutableStateOf<String?>(null) }
        var engineMenu by remember { mutableStateOf(false) }
        var engineTick by remember { mutableIntStateOf(0) }
        var customEngines by remember { mutableStateOf<List<WebSchItem>>(emptyList()) }
        var clearAsk by remember { mutableStateOf(false) }
        val focus = remember { FocusRequester() }
        val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data?.getStringArrayListExtra("android.speech.extra.RESULTS")?.firstOrNull()
            if (result.resultCode == RESULT_OK && !spoken.isNullOrEmpty()) open(UrlExtract.searchUrlFor(spoken)) else if (result.resultCode == RESULT_OK) MainUtil.showToast(this, R.string.fail)
        }

        LaunchedEffect(Unit) {
            items = withContext(Dispatchers.IO) { loadSuggestions() }
            customEngines = withContext(Dispatchers.IO) { DbBookSearch.engines(context)?.filterNotNull() ?: emptyList() }
            try { focus.requestFocus() } catch (e: Exception) { AppLog.skipped("WidgetSearchActivity.Content", e) }
            if (voiceAtStart) { voiceAtStart = false; startVoice { voice.launch(it) } }
        }
        LaunchedEffect(Unit) {
            try {
                val manager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clip = manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()?.takeIf { it.isNotEmpty() && it.length < 2000 }
            } catch (e: Exception) {
                AppLog.skipped("WidgetSearchActivity.Content", e)
            }
        }

        val shown = remember(items, query) {
            val words = query.trim().lowercase().split(" ").filter { it.isNotEmpty() }
            if (words.isEmpty()) items.filter { it.suggestKind == 37 || it.suggestKind == 32 }.take(30)
            else items.filter { item ->
                val haystack = ((item.title ?: "") + " " + (item.address ?: "")).lowercase()
                words.all { haystack.contains(it) }
            }.take(40)
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { finish() }) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.web_edit_hint)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { search(query) }),
                        leadingIcon = {
                            Box {
                                IconButton(onClick = { engineMenu = true }) {
                                    val selected = ZtwoSettings.searchType.value
                                    @Suppress("UNUSED_EXPRESSION") engineTick
                                    if (selected in 0 until MainConst.engineIcons.size) ch.opumlabs.opumbrowser.ui.components.EngineLogo(selected, 24.dp) { Icon(painterResource(MainConst.engineIcons[selected]), contentDescription = stringResource(R.string.search_engine), tint = Color.Unspecified, modifier = Modifier.size(24.dp)) }
                                    else Icon(Sym.Search, contentDescription = stringResource(R.string.search_engine))
                                }
                                ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = engineMenu, onDismiss = { engineMenu = false }) {
                                    val enabled = MainUtil.zoneFlags()
                                    val korean = MainUtil.isKoreanLocale()
                                    for (position in 0 until MainConst.engineNames.size) {
                                        val index = if (korean) MainConst.engineOrderKo[position] else position
                                        if (index !in enabled.indices || !enabled[index]) continue
                                        DropdownMenuItem(
                                            leadingIcon = { ch.opumlabs.opumbrowser.ui.components.EngineLogo(index, 24.dp) { Icon(painterResource(MainConst.engineIcons[index]), null, tint = Color.Unspecified, modifier = Modifier.size(24.dp)) } },
                                            text = { Text(stringResource(MainConst.engineNames[index])) },
                                            onClick = {
                                                engineMenu = false
                                                if (ZtwoSettings.searchType.value != index) { ZtwoSettings.editLocal { set(ZtwoSettings.searchType, index) }; ZtwoSettings.editLocal { set(ZtwoSettings.searchUser, null) }; ZtwoSettings.editLocal { set(ZtwoSettings.searchColor, 0) }; PrefZtwo.saveSearch(applicationContext); engineTick++ }
                                            },
                                        )
                                    }
                                    for (engine in customEngines) {
                                        DropdownMenuItem(
                                            text = { Text(engine.name ?: "") },
                                            onClick = {
                                                engineMenu = false
                                                val index = engine.id.toInt() + 100
                                                ZtwoSettings.editLocal { set(ZtwoSettings.searchType, index) }; ZtwoSettings.editLocal { set(ZtwoSettings.searchUser, engine.engineUrl) }; ZtwoSettings.editLocal { set(ZtwoSettings.searchColor, engine.color) }; PrefZtwo.saveSearch(applicationContext); engineTick++
                                            },
                                        )
                                    }
                                }
                            }
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
                            else IconButton(onClick = { startVoice { voice.launch(it) } }) { Icon(painterResource(R.drawable.outline_mic_black_24), contentDescription = stringResource(R.string.voice_title), tint = MaterialTheme.colorScheme.onSurface) }
                        },
                    )
                    if (items.any { it.suggestKind == 37 }) {
                        IconButton(onClick = { clearAsk = true }) { Icon(Sym.Delete, contentDescription = stringResource(R.string.delete)) }
                    }
                }
                LazyColumn(Modifier.weight(1f)) {
                    val pasted = clip
                    if (pasted != null && query.isEmpty()) {
                        item(key = "clip") {
                            AppListItem(
                                headlineContent = { Text(pasted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.clickable { if (URLUtil.isValidUrl(pasted)) open(pasted) else search(pasted) },
                            )
                        }
                    }
                    items(shown, key = { "${it.suggestKind}-${it.id}" }) { suggestion ->
                        AppListItem(
                            leadingContent = {
                                Icon(
                                    painterResource(when (suggestion.suggestKind) { 37 -> R.drawable.outline_search_black_24; 17 -> R.drawable.outline_kid_star_black_24; 32 -> R.drawable.outline_public_black_24; else -> R.drawable.outline_history_black_24 }),
                                    contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                                )
                            },
                            headlineContent = { Text(suggestion.title?.takeIf { it.isNotEmpty() } ?: suggestion.address ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = suggestion.address?.let { address -> { Text(address, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                            modifier = Modifier.clickable { if (suggestion.suggestKind == 37) search(suggestion.title ?: "") else open(suggestion.address) },
                        )
                    }
                }
            }
        }

        if (clearAsk) {
            AlertDialog(
                onDismissRequest = { clearAsk = false },
                text = { Text(stringResource(R.string.recent_delete)) },
                confirmButton = {
                    TextButton(colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.error), onClick = {
                        clearAsk = false
                        items = items.filter { it.suggestKind != 37 }
                        lifecycleScope.launchWork(applicationContext, "WidgetSearch.clearRecent", { DbBookRecent.clearSecret(applicationContext, SyncSettings.secretMode.value) })
                    }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = { TextButton(onClick = { clearAsk = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}
