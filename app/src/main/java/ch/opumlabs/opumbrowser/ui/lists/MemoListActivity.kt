package ch.opumlabs.opumbrowser.ui.lists

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.EmptyState
import ch.opumlabs.opumbrowser.ui.components.ListFab
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.components.listPadding
import ch.opumlabs.opumbrowser.ui.components.readableSide
import ch.opumlabs.opumbrowser.ui.components.rememberFabScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Memo list: short notes kept on the device ([MemoStore]). A tap opens a memo on its own page, which saves by itself;
 * the menu (⋮ or a long press) copies, shares, deletes (with undo) and moves it; + starts a new one; the bar has
 * search and delete all.
 */
class MemoListActivity : OpumComposeActivity() {
    private val store by lazy { MemoStore(applicationContext) }

    @Composable
    override fun Content() {
        // the open memo: -1 none, 0 a new one
        var open by rememberSaveable { mutableLongStateOf(-1L) }
        var memos by remember { mutableStateOf<List<Memo>?>(null) }
        val snack = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        suspend fun reload() { memos = withContext(Dispatchers.IO) { store.load() } }
        LaunchedEffect(Unit) { reload() }
        fun change(block: () -> Unit) {
            scope.launch { withContext(Dispatchers.IO) { block() }; reload() }
        }
        val deleted = stringResource(R.string.deleted)
        val undo = stringResource(R.string.undo_action)
        fun delete(memo: Memo) {
            scope.launch {
                withContext(Dispatchers.IO) { store.delete(memo.id) }
                reload()
                if (snack.showSnackbar(deleted, undo, duration = androidx.compose.material3.SnackbarDuration.Long) == SnackbarResult.ActionPerformed) {
                    withContext(Dispatchers.IO) { store.restore(memo) }
                    reload()
                }
            }
        }
        if (open >= 0) {
            val list = memos ?: return
            val memo = list.firstOrNull { it.id == open }
            Editor(memo, onClose = { open = -1L; change { } }, onDelete = { open = -1L; delete(it) })
        } else {
            MemoList(memos, snack, onOpen = { open = it }, onDelete = { delete(it) }, change = { change(it) })
        }
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    private fun MemoList(memos: List<Memo>?, snack: SnackbarHostState, onOpen: (Long) -> Unit, onDelete: (Memo) -> Unit, change: (() -> Unit) -> Unit) {
        var query by rememberSaveable { mutableStateOf("") }
        var searching by rememberSaveable { mutableStateOf(false) }
        var deletingAll by remember { mutableStateOf(false) }
        val all = memos.orEmpty()
        val shown = if (query.isBlank()) all else all.filter { it.text.contains(query.trim(), ignoreCase = true) }
        val fab = rememberFabScroll()
        BackHandler(searching) { searching = false; query = "" }
        Scaffold(
            modifier = Modifier.nestedScroll(fab.connection),
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                SettingsTopBar(
                    title = stringResource(R.string.memo_title),
                    onBack = { finish() },
                    actions = {
                        if (all.isNotEmpty()) {
                            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                                Icon(if (searching) Sym.Close else Sym.Search, stringResource(if (searching) R.string.close else R.string.search_action))
                            }
                            IconButton(onClick = { deletingAll = true }) { Icon(Sym.Delete, stringResource(R.string.delete_all)) }
                        }
                    },
                )
            },
            floatingActionButton = { ListFab(onClick = { onOpen(0L) }, label = stringResource(R.string.add), expanded = fab.expanded) },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (searching) {
                    val focus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_action)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp + readableSide(), vertical = 8.dp).focusRequester(focus),
                    )
                }
                if (memos != null && shown.isEmpty()) {
                    if (query.isBlank()) EmptyState(R.drawable.outline_sticky_note_black_24, stringResource(R.string.memo_empty), stringResource(R.string.memo_empty_hint))
                    else EmptyState(R.drawable.outline_sticky_note_black_24, stringResource(R.string.memo_none))
                }
                LazyColumn(contentPadding = listPadding(96.dp + padding.calculateBottomPadding())) {
                    items(shown, key = { it.id }) { memo ->
                        MemoRow(memo, all, onOpen, onDelete, change, Modifier.animateItem())
                    }
                }
            }
        }
        if (deletingAll) {
            ConfirmDialog(
                message = stringResource(R.string.del_all_confirm), title = stringResource(R.string.delete_all),
                onConfirm = { change { store.deleteAll() } }, onDismiss = { deletingAll = false },
            )
        }
    }

    @Composable
    private fun MemoRow(memo: Memo, all: List<Memo>, onOpen: (Long) -> Unit, onDelete: (Memo) -> Unit, change: (() -> Unit) -> Unit, modifier: Modifier) {
        var menu by remember { mutableStateOf(false) }
        val index = all.indexOfFirst { it.id == memo.id }
        val date = remember(memo.time) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(memo.time)) }
        fun swap(other: Memo) = change { store.setOrder(memo.id, other.order); store.setOrder(other.id, memo.order) }
        AppListItem(
            headlineContent = { Text(memo.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = {
                Column {
                    if (memo.rest.isNotEmpty()) Text(memo.rest, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(date, style = MaterialTheme.typography.labelMedium)
                }
            },
            trailingContent = {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                    BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                        BubbleMenuItem(stringResource(R.string.copy_text), { menu = false; copy(memo.text) }, R.drawable.outline_content_copy_black_24)
                        BubbleMenuItem(stringResource(R.string.share), { menu = false; share(memo.text) }, R.drawable.outline_share_black_24)
                        BubbleMenuItem(stringResource(R.string.delete), { menu = false; onDelete(memo) }, R.drawable.outline_delete_black_24)
                        if (index > 0) {
                            BubbleMenuItem(stringResource(R.string.move_top), { menu = false; change { store.setOrder(memo.id, all.first().order - 1) } }, R.drawable.outline_vertical_align_top_black_24)
                            BubbleMenuItem(stringResource(R.string.move_up), { menu = false; swap(all[index - 1]) }, R.drawable.outline_keyboard_arrow_up_black_24)
                        }
                        if (index in 0 until all.size - 1) {
                            BubbleMenuItem(stringResource(R.string.move_down), { menu = false; swap(all[index + 1]) }, R.drawable.outline_keyboard_arrow_down_black_24)
                            BubbleMenuItem(stringResource(R.string.move_bot), { menu = false; change { store.setOrder(memo.id, all.last().order + 1) } }, R.drawable.outline_vertical_align_bottom_black_24)
                        }
                    }
                }
            },
            modifier = modifier.combinedClickable(onClick = { onOpen(memo.id) }, onLongClick = { menu = true }),
        )
    }

    /** One memo on the whole page. Saves a moment after typing, when the app goes away and on leaving; an emptied memo goes. */
    @OptIn(FlowPreview::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    private fun Editor(memo: Memo?, onClose: () -> Unit, onDelete: (Memo) -> Unit) {
        val state = rememberTextFieldState(memo?.text.orEmpty())
        // the memo's id once it was saved for the first time; kept when the screen is made anew
        val draft = rememberSaveable(saver = androidx.compose.runtime.saveable.Saver({ it.id }, { Draft(it) })) { Draft(memo?.id ?: 0L) }
        val scope = rememberCoroutineScope()
        val focus = remember { FocusRequester() }
        val writer = remember { Dispatchers.IO.limitedParallelism(1) }
        fun write(last: Boolean, after: () -> Unit = {}) {
            val text = state.text.toString()
            // the activity's scope: leaving the page must not cut the last save off
            lifecycleScope.launch {
                withContext(writer) {
                    if (text.isNotBlank()) draft.id = store.save(draft.id, text)
                    else if (last && draft.id > 0) store.delete(draft.id)
                }
                after()
            }
        }
        LaunchedEffect(state) { snapshotFlow { state.text.toString() }.drop(1).debounce(600).collect { write(false) } }
        LaunchedEffect(Unit) { if (memo == null) focus.requestFocus() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { write(false) }
        BackHandler { write(true, onClose) }
        Scaffold(
            topBar = {
                SettingsTopBar(
                    title = "",
                    onBack = { write(true, onClose) },
                    actions = {
                        IconButton(onClick = { state.undoState.undo() }, enabled = state.undoState.canUndo) {
                            Icon(painterResource(R.drawable.outline_undo_white_24), stringResource(R.string.undo_action))
                        }
                        IconButton(onClick = { state.undoState.redo() }, enabled = state.undoState.canRedo) {
                            Icon(painterResource(R.drawable.outline_redo_white_24), stringResource(R.string.a11y_redo))
                        }
                        val some = state.text.isNotBlank()
                        IconButton(onClick = { copy(state.text.toString()) }, enabled = some) {
                            Icon(painterResource(R.drawable.outline_content_copy_black_24), stringResource(R.string.copy_text))
                        }
                        IconButton(onClick = { share(state.text.toString()) }, enabled = some) { Icon(Sym.Share, stringResource(R.string.share)) }
                        IconButton(enabled = some, onClick = {
                            val text = state.text.toString()
                            scope.launch {
                                val id = withContext(writer) { store.save(draft.id, text) }
                                val now = withContext(writer) { store.load().firstOrNull { it.id == id } }
                                if (now != null) onDelete(now) else onClose()
                            }
                        }) { Icon(Sym.Delete, stringResource(R.string.delete)) }
                    },
                )
            },
        ) { padding ->
            TextField(
                state = state,
                placeholder = { Text(stringResource(R.string.memo_write)) },
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                // the space is inside the field: a tap beside the text still goes to it
                contentPadding = PaddingValues(horizontal = 16.dp + readableSide(), vertical = 16.dp),
                modifier = Modifier.fillMaxSize().padding(padding).imePadding().focusRequester(focus),
            )
        }
    }

    private class Draft(@Volatile var id: Long)

    private fun copy(text: String) {
        MainUtil.copyTextToast(this, R.string.copied_clipboard, "Copied memo", text)
    }

    private fun share(text: String) {
        FileNames.shareText(this, text, null)
    }
}
