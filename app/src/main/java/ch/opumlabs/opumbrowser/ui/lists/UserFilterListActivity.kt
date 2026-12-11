package ch.opumlabs.opumbrowser.ui.lists

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.list.ListKind
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.book.DataBookUser
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.dialog.DialogDeleteBook
import ch.opumlabs.opumbrowser.dialog.DialogDeleteBook.DeleteBookListener
import ch.opumlabs.opumbrowser.dialog.DialogEditCmd
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogSetSort
import ch.opumlabs.opumbrowser.dialog.DialogWebView
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskConfig
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskSimpleListener
import ch.opumlabs.opumbrowser.list.book.ListBookUser
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The user's own ad-filter rules (Filters & scripts > "User filter"; replaces the type 25 page of `DialogListBook`):
 * one row per rule (`DbBookUser_table`) with the site it applies to and an on / off switch; tap edits the rule
 * (`DialogEditCmd`), long-press offers delete; + adds a rule; the menu has turn all on / off, sort (`DialogSetSort`
 * type 25, the list's sort settings as before), info (the Adblock Plus "how to write filters" page in the web sheet,
 * as before) and delete all. Rows come from the old loader `ListBookUser` (same sorting); switches write `_use` and
 * refresh the browser's rule cache (`DataBookUser`).
 */
class UserFilterListActivity : OpumComposeActivity() {
    companion object {
        private const val HELP = "https://help.adblockplus.org/hc/en-us/articles/360062733293-How-to-write-filters#basic"
        private const val UBO_HELP = "https://github.com/gorhill/uBlock/wiki/Static-filter-syntax"
    }

    private var task: ListBookUser? = null
    private lateinit var editAsText: androidx.activity.result.ActivityResultLauncher<android.content.Intent>
    private var items by mutableStateOf<List<ChildItem>>(emptyList())
    private var loaded by mutableStateOf(false)
    private val switched = mutableStateMapOf<Long, Boolean>()
    private val uboOn: Boolean get() = true

    private val listener = object : ListTaskSimpleListener() {
        override fun onConfig(listTaskConfig: ListTaskConfig?) {
            val list = listTaskConfig?.items?.filterNotNull()?.filter { it.rowType == 0 } ?: emptyList()
            runOnUiThread {
                switched.clear()
                items = list
                loaded = true
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        reload()
    }

    override fun onDestroy() {
        task?.cancel()
        super.onDestroy()
        if (isFinishing) ListReturn.fire()
    }

    private fun reload() {
        // rules may have changed (edit, delete, My filters): the engine rebuilds when they did
        ch.opumlabs.opumbrowser.web.filter.UboFilter.onListsChanged(applicationContext)
        task?.cancel()
        val listBookUser = ListBookUser().also { it.appContext = this; it.taskListener = listener }
        task = listBookUser
        listBookUser.load(false, false, false)
    }

    private fun legacy(factory: (android.app.Activity) -> android.app.Dialog?) {
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(this as android.app.Activity, onDismiss = { reload() }, factory = factory)
    }

    /** Add (null) or edit a rule. */
    private fun edit(item: ChildItem?) {
        var dialog: DialogEditCmd? = null
        legacy { host ->
            DialogEditCmd(host, item?.id ?: 0L, item?.path, false, object : EditUrlListener {
                override fun onSaved(id: Long, path: String?, extra: String?) { dialog?.dismiss() }
            }).also { dialog = it }
        }
    }

    private fun setEnabled(list: List<ChildItem>, on: Boolean) {
        val context: Context = this
        for (item in list) {
            item.isEnabled = on
            switched[item.id] = on
        }
        val ids = list.map { it.id }
        lifecycleScope.launchWork(context, "UserFilterList.setUse", {
            for (id in ids) {
                try { DbBookUser.setUse(context, id, on) } catch (e: Exception) { AppLog.skipped("UserFilterListActivity.setEnabled", e) }
            }
            DataBookUser.instance(context).clear()
            ch.opumlabs.opumbrowser.web.filter.UboFilter.onListsChanged(context)
        })
    }

    private fun delete(list: List<ChildItem>, all: Boolean) {
        if (list.isEmpty()) return
        var dialog: DialogDeleteBook? = null
        dialog = DialogDeleteBook(
            this, ListKind.USER_FILTERS, ArrayList<ChildItem?>(list), null, all, true,
            object : DeleteBookListener {
                override fun onCancelled() {}
                override fun onDeleted() {
                    reload()
                    dialog?.dismiss()
                }
            },
        )
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        editAsText = androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
        ) { reload() }
        var moreMenu by remember { mutableStateOf(false) }
        var rowMenu by remember { mutableIntStateOf(-1) }
        Scaffold(
            topBar = {
                SettingsTopBar(
                    title = stringResource(R.string.user_filter),
                    onBack = { finish() },
                    actions = {
                        IconButton(onClick = { edit(null) }) {
                            Icon(Sym.Add, contentDescription = stringResource(R.string.add))
                        }
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = moreMenu, onDismiss = { moreMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.used_on)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_verified_user_black_24) }, onClick = { moreMenu = false; setEnabled(items, true) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.not_used)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_block_black_24) }, onClick = { moreMenu = false; setEnabled(items, false) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.sort)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_sort_black_24) }, onClick = {
                                    moreMenu = false
                                    var dialog: DialogSetSort? = null
                                    legacy { host ->
                                        DialogSetSort(host, 25, object : DialogApplyListener {
                                            override fun onApply() { dialog?.dismiss() }
                                        }).also { dialog = it }
                                    }
                                })
                                if (uboOn) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.ubo_edit_as_text)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_edit_black_24) }, onClick = {
                                        moreMenu = false
                                        editAsText.launch(android.content.Intent(this@UserFilterListActivity, MyFiltersActivity::class.java))
                                    })
                                }
                                DropdownMenuItem(text = { Text(stringResource(R.string.info)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_info_black_24) }, onClick = {
                                    moreMenu = false
                                    val help = if (uboOn) UBO_HELP else HELP
                                    legacy { host -> DialogWebView(host, help, help, false, 2, null) }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete_all)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_delete_sweep_black_24) }, colors = ch.opumlabs.opumbrowser.ui.components.destructiveItemColors(), onClick = { moreMenu = false; delete(items, true) })
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (items.isEmpty() && loaded) {
                    ch.opumlabs.opumbrowser.ui.components.EmptyState(icon = R.drawable.outline_verified_user_black_24, title = stringResource(R.string.down_empty_filter))
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + padding.calculateBottomPadding())) {
                    itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                        val on = switched[item.id] ?: item.isEnabled
                        Box {
                            AppListItem(
                                leadingContent = {
                                    Icon(painterResource(R.drawable.outline_verified_user_black_24), null, modifier = Modifier.size(24.dp))
                                },
                                headlineContent = { Text(item.path ?: "", maxLines = 3, overflow = TextOverflow.Ellipsis) },
                                supportingContent = {
                                    Column {
                                        item.subText?.takeIf { it.isNotEmpty() }?.let { host -> Text(host, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        val err = remember(item.path, uboOn) {
                                            if (uboOn) item.path?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("!") }?.let { ch.opumlabs.opumbrowser.web.filter.UboEngine.validate(it) } else null
                                        }
                                        if (err != null) {
                                            Text(stringResource(R.string.ubo_rule_not_supported, err), color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                },
                                trailingContent = { Switch(checked = on, onCheckedChange = { setEnabled(listOf(item), it) }) },
                                modifier = Modifier.combinedClickable(onClick = { edit(item) }, onLongClick = { rowMenu = index }),
                            )
                            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = rowMenu == index, onDismiss = { rowMenu = -1 }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_edit_black_24) }, onClick = { rowMenu = -1; edit(item) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_delete_black_20) }, colors = ch.opumlabs.opumbrowser.ui.components.destructiveItemColors(), onClick = { rowMenu = -1; delete(listOf(item), false) })
                            }
                        }
                    }
                }
            }
        }
    }
}
