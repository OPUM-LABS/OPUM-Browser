package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import android.database.Cursor
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * Editor for the home page (type 1), the start page (type 2) and the new-tab page (type 3): a URL field, three quick
 * choices and the bookmarks / history to pick from. The result extra `EXTRA_TYPE` tells the settings page what changed.
 */
class HomeSettingsActivity : OpumComposeActivity() {

    private class Entry(val title: String?, val url: String?, val dir: Boolean)

    @Composable
    override fun Content() {
        val context: Context = this
        val type = remember { intent.getIntExtra(Extras.KIND, 1) }
        val current = remember { intent.getStringExtra("EXTRA_PATH") }
        var url by remember {
            mutableStateOf(
                run {
                    var value = when (type) { 1 -> BrowserSettings.homePage.value; 2 -> BrowserSettings.startPage.value; else -> BrowserSettings.tabPage.value }
                    if ("..home_link" == value) value = BrowserSettings.homePage.value
                    if (!value.isNullOrEmpty()) value = value.trim()
                    if (type != 2 && value.isNullOrEmpty()) value = START_URL
                    value ?: ""
                }
            )
        }
        var tab by remember { mutableIntStateOf(0) }
        var dir by remember { mutableStateOf("/") }
        var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }
        val secret = SyncSettings.secretMode.value

        LaunchedEffect(tab, dir) {
            loaded = false
            entries = withContext(Dispatchers.IO) { if (tab == 0) loadBookmarks(context, dir, secret) else loadHistory(context, secret) }
            loaded = true
        }

        fun save() {
            val trimmed = url.trim()
            if (trimmed.isNullOrEmpty()) {
                MainUtil.showToast(context, R.string.input_url)
                return
            }
            val changed = when (type) {
                1 -> if (trimmed != BrowserSettings.homePage.value) { BrowserSettings.edit(context) { set(BrowserSettings.homePage, trimmed) }; true } else false
                2 -> if (trimmed != BrowserSettings.startPage.value) { BrowserSettings.edit(context) { set(BrowserSettings.startPage, trimmed) }; true } else false
                else -> if (trimmed != BrowserSettings.tabPage.value) { BrowserSettings.edit(context) { set(BrowserSettings.tabPage, trimmed) }; true } else false
            }
            if (changed) setResult(RESULT_OK, Intent().putExtra(Extras.KIND, type))
            finish()
        }

        SettingsScaffold(
            title = stringResource(when (type) { 1 -> R.string.home_page; 2 -> R.string.start_page; else -> R.string.new_url }),
            onBack = { finish() },
            actions = {
                IconButton(onClick = { save() }) { Icon(Sym.Check, contentDescription = stringResource(R.string.ok)) }
            },
        ) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("URL") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        trailingIcon = {
                            if (url.isNotEmpty()) {
                                IconButton(onClick = { url = "" }) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
                            } else {
                                IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                                ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                                    for (prefix in listOf("https://", "www.")) {
                                        DropdownMenuItem(text = { Text(prefix) }, onClick = { url = prefix; menu = false })
                                    }
                                }
                            }
                        },
                    )
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { url = START_URL }, label = { Text(stringResource(R.string.opum_home)) })
                        AssistChip(onClick = { url = current ?: "" }, label = { Text(stringResource(R.string.current_page)) })
                        AssistChip(onClick = { url = "about:blank" }, label = { Text(stringResource(R.string.blank_page)) })
                    }
                    SecondaryTabRow(selectedTabIndex = tab, containerColor = TabRowDefaults.primaryContainerColor, contentColor = TabRowDefaults.primaryContentColor, modifier = Modifier.padding(top = 8.dp)) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.bookmark)) })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.history)) })
                    }
                }
            }
            if (tab == 0 && dir != "/") {
                item {
                    AppListItem(
                        modifier = Modifier.clickable { dir = dir.substringBeforeLast('/').ifEmpty { "/" } },
                        headlineContent = { Text("..") },
                    )
                }
            }
            items(entries) { entry ->
                AppListItem(
                    modifier = Modifier.clickable {
                        if (entry.dir) dir = if (dir == "/") "/" + entry.title else dir + "/" + entry.title
                        else url = entry.url ?: ""
                    },
                    headlineContent = { Text(entry.title ?: entry.url ?: "", maxLines = 1) },
                    supportingContent = if (entry.dir) null else ({ Text(entry.url ?: "", maxLines = 1) }),
                )
            }
            if (loaded && entries.isEmpty()) {
                // the shared empty state (2026-11-20): the tab showed an empty area
                item {
                    ch.opumlabs.opumbrowser.ui.components.EmptyState(
                        icon = if (tab == 0) R.drawable.outline_kid_star_black_24 else R.drawable.outline_history_black_24,
                        title = stringResource(if (tab == 0) R.string.no_bookmark else R.string.no_history),
                        modifier = Modifier.padding(top = 32.dp),
                    )
                }
            }
        }
    }

    private fun loadBookmarks(context: Context, dir: String, secret: Boolean): List<Entry> {
        val list = ArrayList<Entry>()
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(
                DbBookWeb.get(context).writableDatabase, "DbBookWeb_table",
                arrayOf<String?>("_isdir", "_path", "_title"), "_secret=? AND _dir=?",
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), dir), null,
            )
            if (cursor != null && cursor.moveToFirst()) {
                val isDir = cursor.getColumnIndex("_isdir")
                val path = cursor.getColumnIndex("_path")
                val title = cursor.getColumnIndex("_title")
                do {
                    val folder = cursor.getInt(isDir) == 1
                    val url = cursor.getString(path)
                    if (!folder && url.isNullOrEmpty()) continue
                    list.add(Entry(cursor.getString(title), url, folder))
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("HomeSettingsActivity.loadBookmarks", e)
        }
        cursor?.close()
        return list.sortedWith(compareByDescending<Entry> { it.dir }.thenBy { (it.title ?: "").lowercase() })
    }

    private fun loadHistory(context: Context, secret: Boolean): List<Entry> {
        if (secret && SecretSettings.secretHist.value == 0L) return emptyList() // history is not saved in secret mode
        var since = if (BrowserSettings.historyTime.value == -1) 0L else System.currentTimeMillis() - BrowserSettings.historyTime.value * 86400000L
        if (BrowserSettings.historyTime.value != -1 && secret && SecretSettings.secretHist.value > since) since = SecretSettings.secretHist.value
        val list = ArrayList<Entry>()
        var cursor: Cursor? = null
        try {
            cursor = DbUtil.query(
                DbBookHistory.get(context).writableDatabase, "DbBookHistory_table",
                arrayOf<String?>("_path", "_title"), "_secret=? AND _time>?",
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret), since.toString()), "_time DESC",
            )
            if (cursor != null && cursor.moveToFirst()) {
                val path = cursor.getColumnIndex("_path")
                val title = cursor.getColumnIndex("_title")
                do {
                    list.add(Entry(cursor.getString(title), cursor.getString(path), false))
                } while (list.size < 100 && cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("HomeSettingsActivity.loadHistory", e)
        }
        cursor?.close()
        return list
    }
}
