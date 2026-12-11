package ch.opumlabs.opumbrowser.ui.lists

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.list.ListKind
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.URLUtil
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.dialog.DialogDeleteBook
import ch.opumlabs.opumbrowser.dialog.DialogDeleteBook.DeleteBookListener
import ch.opumlabs.opumbrowser.dialog.DialogEditScript
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogInfo
import ch.opumlabs.opumbrowser.ui.components.AutoUpdateDialog
import ch.opumlabs.opumbrowser.dialog.DialogSetFilter
import ch.opumlabs.opumbrowser.dialog.DialogSetFilter.SetFilterListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogSetSort
import ch.opumlabs.opumbrowser.dialog.DialogUpdateFilter
import ch.opumlabs.opumbrowser.dialog.DialogUpdateScript
import ch.opumlabs.opumbrowser.list.ListTask
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskConfig
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskSimpleListener
import ch.opumlabs.opumbrowser.list.book.ListBookFilter
import ch.opumlabs.opumbrowser.list.book.ListBookScript
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The ad-block filter lists (`EXTRA_TYPE` 24) and the UserScripts (26). Rows come from the old loaders
 * ([ListBookFilter], [ListBookScript]) so the stored entries, sorting and the browser's caches are unchanged. The
 * switch turns an entry on or off; tapping opens it (a filter's text file, the user filter rules, or the script
 * editor). The entry menu has update, delete, edit, share and details; the top bar adds new entries, sorts, updates
 * everything that is turned on and opens the auto-update setting. Replaces the type 24 / 26 pages of the old list
 * dialog; the editors that still need the old browser activity run through `DialogShow.direct`.
 */
class FilterScriptListActivity : OpumComposeActivity() {

    companion object {
        private const val USER_FILTER = "sb_user_filter_path"
        private const val FILTER_HELP = "https://help.adblockplus.org/hc/en-us/articles/360062733293-How-to-write-filters#basic"
        /** Filter syntax help while the uBlock Origin-compatible engine is in use. */
        private const val UBO_FILTER_HELP = "https://github.com/gorhill/uBlock/wiki/Static-filter-syntax"
    }

    private var type = ListKind.FILTERS
    private var task: ListTask? = null
    private var itemsState by mutableStateOf<List<ChildItem>>(emptyList())
    private var loaded by mutableStateOf(false)
    /** Rule counts per list path (uBlock Origin engine only), filled in the background. */
    private val listInfos = mutableStateMapOf<String, ch.opumlabs.opumbrowser.web.filter.UboFilter.ListInfo>()
    private val uboOn: Boolean get() = type == ListKind.FILTERS

    private val listener = object : ListTaskSimpleListener() {
        override fun onConfig(listTaskConfig: ListTaskConfig?) {
            val list = listTaskConfig?.items?.filterNotNull() ?: emptyList()
            runOnUiThread {
                itemsState = list
                loaded = true
                loadListInfos(list)
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        type = if (intent.getIntExtra(Extras.KIND, ListKind.FILTERS) == ListKind.SCRIPTS) ListKind.SCRIPTS else ListKind.FILTERS
        super.onCreate(savedInstanceState)
        reload()
    }

    override fun onDestroy() {
        task?.cancel()
        super.onDestroy()
    }

    private fun reload() {
        task?.cancel()
        val newTask: ListTask = if (type == ListKind.SCRIPTS) {
            ListBookScript().also { it.appContext = this; it.taskListener = listener }
        } else {
            ListBookFilter().also { it.appContext = this; it.taskListener = listener }
        }
        task = newTask
        newTask.load(false, false, false)
    }

    /** Counts the rules of every list in the background (cached by file version in `UboFilter`). */
    private fun loadListInfos(list: List<ChildItem>) {
        if (!uboOn) return
        val paths = list.mapNotNull { it.path }
        val app = applicationContext
        // one list after another; stops when the screen closes
        lifecycleScope.launch {
            for (p in paths) {
                val info = offMain(app, "FilterScriptList.listInfo") { ch.opumlabs.opumbrowser.web.filter.UboFilter.listInfo(app, p) } ?: continue
                listInfos[p] = info
            }
        }
    }

    private fun listInfoText(info: ch.opumlabs.opumbrowser.web.filter.UboFilter.ListInfo): String {
        val parts = ArrayList<String>()
        parts.add(resources.getQuantityString(R.plurals.ubo_list_rules, info.rules, java.text.NumberFormat.getIntegerInstance().format(info.rules)))
        if (info.rejected > 0) {
            parts.add(getString(R.string.ubo_list_rejected, java.text.NumberFormat.getIntegerInstance().format(info.rejected)))
        }
        val h = info.expiresHours
        if (h != null && h > 0) {
            parts.add(
                if (h % 24 == 0) resources.getQuantityString(R.plurals.ubo_list_expires_days, h / 24, h / 24)
                else resources.getQuantityString(R.plurals.ubo_list_expires_hours, h, h),
            )
        }
        return parts.joinToString(" · ")
    }

    private fun legacy(requestCodes: IntArray = IntArray(0), factory: (android.app.Activity) -> android.app.Dialog?) {
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(this as android.app.Activity, requestCodes = requestCodes, onDismiss = { reload() }, factory = factory)
    }

    private fun clearCaches() {
        if (type == ListKind.SCRIPTS) DataBookScript.instance(this).clear() else DataBookFilter.instance(this).clear()
    }

    private fun setEnabled(item: ChildItem, on: Boolean) {
        item.isEnabled = on
        val context: Context = this
        lifecycleScope.launchWork(context, "FilterScriptList.setEnabled", {
            try {
                if (type == ListKind.SCRIPTS) {
                    val name = item.name
                    val space = item.namespace
                    if (!name.isNullOrEmpty() && !space.isNullOrEmpty()) {
                        val values = ContentValues()
                        values.put("_enabled", if (on) 1 else 0)
                        DbUtil.updateWhere(DbBookScript.get(context).writableDatabase, "DbBookScript_table", values, "_name=? AND _namespace=?", arrayOf(name, space))
                    }
                } else {
                    val values = ContentValues()
                    values.put("_use", if (on) 1 else 0)
                    DbUtil.updateWhere(DbBookFilter.get(context).writableDatabase, "DbBookFilter_table", values, "_id=?", arrayOf(item.id.toString()))
                }
            } catch (e: Exception) {
                AppLog.skipped("FilterScriptListActivity.setEnabled", e)
            }
            clearCaches()
        })
    }

    private fun deleteItem(item: ChildItem) {
        var dialog: DialogDeleteBook? = null
        dialog = DialogDeleteBook(
            this, type, ArrayList<ChildItem?>(listOf(item)), null, false, true,
            object : DeleteBookListener {
                override fun onCancelled() {}
                override fun onDeleted() {
                    reload()
                    dialog?.dismiss()
                }
            },
        )
    }

    private fun updateItems(list: MutableList<ChildItem?>?, item: ChildItem?, url: String?, title: String?, id: Long) {
        if (type == ListKind.SCRIPTS) {
            var dialog: DialogUpdateScript? = null
            dialog = DialogUpdateScript(this, list, item, url, object : EditUrlListener {
                override fun onSaved(id: Long, path: String?, extra: String?) { reload(); dialog?.dismiss() }
            })
        } else {
            var dialog: DialogUpdateFilter? = null
            dialog = DialogUpdateFilter(this, list, url, title, object : DialogApplyListener {
                override fun onApply() { reload(); dialog?.dismiss() }
            })
        }
    }

    private fun updateEnabled() {
        val enabled = ArrayList<ChildItem?>(itemsState.filter { it.rowType == 0 && it.isEnabled })
        if (enabled.isEmpty()) return
        updateItems(enabled, null, null, null, -1L)
    }

    private fun addFromUrl() {
        var dialog: DialogEditUrl? = null
        val blank = ChildItem().also { it.id = -1L }
        dialog = DialogEditUrl(this, type, blank, object : EditUrlListener {
            override fun onSaved(id: Long, path: String?, extra: String?) {
                dialog?.dismiss()
                if (path.isNullOrEmpty()) { reload(); return }
                updateItems(null, null, path, extra, id)
            }
        })
    }

    private fun openUserFilter() {
        ListReturn.set { reload() }
        startActivity(Intent(this, UserFilterListActivity::class.java))
    }

    private fun open(item: ChildItem) {
        if (type == ListKind.SCRIPTS) {
            var dialog: DialogEditScript? = null
            legacy { host ->
                DialogEditScript(host, item, object : EditUrlListener {
                    override fun onSaved(id: Long, path: String?, extra: String?) { dialog?.dismiss() }
                }).also { dialog = it }
            }
            return
        }
        if (item.path == USER_FILTER) { openUserFilter(); return }
        val file = if (URLUtil.isNetworkUrl(item.path)) item.filePath else item.path
        if (!FileNames.isReadableFile(this, file)) {
            MainUtil.showToast(this, R.string.invalid_file)
            return
        }
        startActivity(Intent(this, ch.opumlabs.opumbrowser.ui.viewer.TextViewerActivity::class.java).putExtra("EXTRA_PATH", file))
    }

    private fun share(item: ChildItem) {
        if (type == ListKind.SCRIPTS || URLUtil.isNetworkUrl(item.path)) {
            FileNames.shareText(this, item.path, item.name)
        } else if (item.path == USER_FILTER) {
            val context: Context = this
            lifecycleScope.launchWork(context, "FilterScriptList.share", {
                val rules = StringBuilder()
                try {
                    DbUtil.query(DbBookUser.get(context).writableDatabase, "DbBookUser_table", null, null, null, null)?.use { cursor ->
                        val col = cursor.getColumnIndex("_path")
                        while (cursor.moveToNext()) {
                            val rule = cursor.getString(col)
                            if (!rule.isNullOrEmpty()) {
                                if (rules.isNotEmpty()) rules.append('\n')
                                rules.append(rule)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("FilterScriptListActivity.share", e)
                }
                rules.toString()
            }) { rules -> FileNames.shareText(this, rules, item.name) }
        } else {
            AppIntents.shareFile(24, this, item.path, item.name, null)
        }
    }

    private fun edit(item: ChildItem) {
        if (item.path == USER_FILTER) { openUserFilter(); return }
        var dialog: DialogEditUrl? = null
        dialog = DialogEditUrl(this, 24, item, object : EditUrlListener {
            override fun onSaved(id: Long, path: String?, extra: String?) {
                dialog?.dismiss()
                if (path.isNullOrEmpty()) { reload(); return }
                updateItems(null, null, path, extra, id)
            }
        })
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val toggled = remember { mutableStateMapOf<Long, Boolean>() }
        var addMenu by remember { mutableStateOf(false) }
        var moreMenu by remember { mutableStateOf(false) }
        var autoUpdate by remember { mutableStateOf(false) }
        var rowMenu by remember { mutableIntStateOf(-1) }
        var rejectedOf by remember { mutableStateOf<ch.opumlabs.opumbrowser.web.filter.UboFilter.ListInfo?>(null) }
        var offerDone by remember { mutableStateOf(ch.opumlabs.opumbrowser.pref.store.AlbumSettings.uboOfferDone.value) }
        val missingDefaults = if (uboOn && loaded && !offerDone) DialogSetFilter.missingUboDefaults(itemsState.map { it.path }) else emptyList()

        Scaffold(
            topBar = {
                SettingsTopBar(
                    title = stringResource(if (type == ListKind.SCRIPTS) R.string.user_script_title else R.string.ads_filter),
                    onBack = { finish() },
                    actions = {
                        Box {
                            IconButton(onClick = {
                                addMenu = true
                            }) { Icon(Sym.Add, contentDescription = stringResource(R.string.add)) }
                            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = addMenu, onDismiss = { addMenu = false }) {
                                if (type == ListKind.FILTERS) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.add_from_list)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_add_black_24) }, onClick = {
                                        addMenu = false
                                        var dialog: DialogSetFilter? = null
                                        legacy { host ->
                                            DialogSetFilter(host, false, object : SetFilterListener {
                                                override fun onAdded(added: ArrayList<ChildItem?>?) {
                                                    dialog?.dismiss()
                                                    if (!added.isNullOrEmpty()) runOnUiThread { updateItems(added, null, null, null, -1L) }
                                                }
                                            }).also { dialog = it }
                                        }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.add_from_list) + " (uBlock Origin)") }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_add_black_24) }, onClick = {
                                        addMenu = false
                                        var dialog: DialogSetFilter? = null
                                        legacy { host ->
                                            DialogSetFilter(host, DialogSetFilter.CATALOG_UBO, object : SetFilterListener {
                                                override fun onAdded(added: ArrayList<ChildItem?>?) {
                                                    dialog?.dismiss()
                                                    if (!added.isNullOrEmpty()) runOnUiThread { updateItems(added, null, null, null, -1L) }
                                                }
                                            }).also { dialog = it }
                                        }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.add_from_list) + " (Brave)") }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_add_black_24) }, onClick = {
                                        addMenu = false
                                        var dialog: DialogSetFilter? = null
                                        legacy { host ->
                                            DialogSetFilter(host, DialogSetFilter.CATALOG_BRAVE, object : SetFilterListener {
                                                override fun onAdded(added: ArrayList<ChildItem?>?) {
                                                    dialog?.dismiss()
                                                    if (!added.isNullOrEmpty()) runOnUiThread { updateItems(added, null, null, null, -1L) }
                                                }
                                            }).also { dialog = it }
                                        }
                                    })
                                } else {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.new_script)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_add_black_24) }, onClick = {
                                        addMenu = false
                                        var dialog: DialogEditScript? = null
                                        legacy { host ->
                                            DialogEditScript(host, null, object : EditUrlListener {
                                                override fun onSaved(id: Long, path: String?, extra: String?) { dialog?.dismiss() }
                                            }).also { dialog = it }
                                        }
                                    })
                                }
                                DropdownMenuItem(text = { Text(stringResource(R.string.add_from_url)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_link_black_24) }, onClick = { addMenu = false; addFromUrl() })
                            }
                        }
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = moreMenu, onDismiss = { moreMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.update)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_refresh_black_20) }, onClick = { moreMenu = false; updateEnabled() })
                                DropdownMenuItem(text = { Text(stringResource(R.string.sort)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_sort_black_24) }, onClick = {
                                    moreMenu = false
                                    var dialog: DialogSetSort? = null
                                    legacy { host ->
                                        DialogSetSort(host, type, object : DialogApplyListener {
                                            override fun onApply() { dialog?.dismiss() }
                                        }).also { dialog = it }
                                    }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.auto_update)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_restart_alt_black_20) }, onClick = {
                                    moreMenu = false
                                    autoUpdate = true
                                })
                                if (type == ListKind.FILTERS) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.info)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_info_black_24) }, onClick = {
                                        moreMenu = false
                                        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(if (uboOn) UBO_FILTER_HELP else FILTER_HELP))) } catch (e: Exception) { AppLog.skipped("FilterScriptListActivity.onApply", e) }
                                    })
                                }
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (itemsState.isEmpty() && loaded) {
                    ch.opumlabs.opumbrowser.ui.components.EmptyState(icon = R.drawable.outline_description_black_24, title = stringResource(R.string.down_empty_filter))
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + padding.calculateBottomPadding())) {
                    if (missingDefaults.isNotEmpty()) {
                        item(key = "ubo-offer") {
                            androidx.compose.material3.Card(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(stringResource(R.string.ubo_offer_title), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        stringResource(R.string.ubo_offer_text) + "\n" + missingDefaults.joinToString(", ") { it[0] ?: "" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    androidx.compose.foundation.layout.Row(
                                        Modifier.fillMaxWidth().padding(top = 8.dp),
                                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                                    ) {
                                        androidx.compose.material3.TextButton(onClick = {
                                            offerDone = true
                                            ch.opumlabs.opumbrowser.pref.store.AlbumSettings.edit(this@FilterScriptListActivity) {
                                                set(ch.opumlabs.opumbrowser.pref.store.AlbumSettings.uboOfferDone, true)
                                            }
                                        }) { Text(stringResource(R.string.close)) }
                                        androidx.compose.material3.TextButton(onClick = {
                                            offerDone = true
                                            val app = this@FilterScriptListActivity
                                            ch.opumlabs.opumbrowser.pref.store.AlbumSettings.edit(app) {
                                                set(ch.opumlabs.opumbrowser.pref.store.AlbumSettings.uboOfferDone, true)
                                                set(ch.opumlabs.opumbrowser.pref.store.AlbumSettings.uboAdd, DialogSetFilter.uboDefaultSelection())
                                            }
                                            val add = ArrayList<ChildItem?>()
                                            for (f in missingDefaults) add.add(ChildItem().also { it.path = f[1]; it.name = f[0] })
                                            updateItems(add, null, null, null, -1L)
                                        }) { Text(stringResource(R.string.add)) }
                                    }
                                }
                            }
                        }
                    }
                    items(itemsState, key = { "${it.id}-${it.name}-${it.path}" }) { item ->
                        val index = itemsState.indexOf(item)
                        val on = toggled[item.id] ?: item.isEnabled
                        AppListItem(
                            leadingContent = {
                                val res = if (item.iconRes != 0) item.iconRes else R.drawable.outline_public_black_24
                                Icon(painterResource(res), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(32.dp))
                            },
                            headlineContent = {
                                Text(item.badge?.takeIf { it.isNotEmpty() } ?: item.name ?: item.path ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Column {
                                    val info = listOfNotNull(item.dateText, item.subText).filter { it.isNotEmpty() }.joinToString("  ")
                                    if (info.isNotEmpty()) Text(info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val stats = item.path?.let { listInfos[it] }
                                    if (stats != null) Text(listInfoText(stats), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (type == ListKind.SCRIPTS) {
                                        val desc = item.mimeType?.takeIf { it.isNotEmpty() } ?: item.dirName
                                        if (!desc.isNullOrEmpty()) Text(desc, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            },
                            trailingContent = {
                                Box {
                                    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(checked = on, onCheckedChange = { toggled[item.id] = it; setEnabled(item, it) })
                                        IconButton(onClick = { rowMenu = index }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                                    }
                                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = rowMenu == index, onDismiss = { rowMenu = -1 }) {
                                        val network = URLUtil.isNetworkUrl(item.path)
                                        DropdownMenuItem(text = { Text(stringResource(R.string.update)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_refresh_black_20) }, onClick = {
                                            rowMenu = -1
                                            if (type == ListKind.SCRIPTS) updateItems(null, item, null, null, item.id)
                                            else updateItems(null, null, item.path, item.name, item.id)
                                        })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_delete_black_20) }, colors = ch.opumlabs.opumbrowser.ui.components.destructiveItemColors(), onClick = { rowMenu = -1; deleteItem(item) })
                                        if (type == ListKind.FILTERS && (item.path == USER_FILTER || network)) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_edit_black_24) }, onClick = { rowMenu = -1; edit(item) })
                                        }
                                        if (type == ListKind.FILTERS || network) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_share_black_24) }, onClick = { rowMenu = -1; share(item) })
                                        }
                                        val stats = item.path?.let { listInfos[it] }
                                        if (stats != null && stats.rejected > 0) {
                                            DropdownMenuItem(text = { Text(stringResource(R.string.ubo_rejected_title)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_block_black_24) }, onClick = {
                                                rowMenu = -1
                                                rejectedOf = stats
                                            })
                                        }
                                        DropdownMenuItem(text = { Text(stringResource(R.string.details)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_info_black_24) }, onClick = {
                                            rowMenu = -1
                                            var dialog: DialogInfo? = null
                                            legacy { host -> DialogInfo(host, type, item).also { dialog = it } }
                                        })
                                    }
                                }
                            },
                            modifier = Modifier.clickable { open(item) },
                        )
                    }
                }
            }
        }
        if (autoUpdate) AutoUpdateDialog(this, type == ListKind.SCRIPTS) { autoUpdate = false }
        rejectedOf?.let { info ->
            val more = info.rejected - info.rejectedSamples.size
            ch.opumlabs.opumbrowser.ui.components.InfoDialog(
                title = stringResource(R.string.ubo_rejected_title),
                message = info.rejectedSamples.joinToString("\n\n") + if (more > 0) "\n\n… +$more" else "",
                onDismiss = { rejectedOf = null },
            )
        }
    }
}
