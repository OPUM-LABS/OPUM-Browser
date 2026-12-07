package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogSaveConfirm
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.SshKeyRowLayout
import ch.opumlabs.opumbrowser.ssh.SshKeyRowLayout.OwnKey
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog
import ch.opumlabs.opumbrowser.ui.components.Sym

/** Zone key of key row [r] in the editor. */
private fun rowZone(r: Int) = "k$r"
private fun rowOf(zone: String?): Int? = zone?.takeIf { it.startsWith("k") }?.substring(1)?.toIntOrNull()

/** A "new own key" tile in the tray (not a key: it opens the form). */
private const val NEW_OWN = -2

/**
 * The SSH key row editor (2026-12-06, Toolbars & controls; owner: "drag and drop like the menu configurator"): the rows
 * as they show above the keyboard, at most [SshKeyRowLayout.MAX_ROWS]; how many are always shown (1 or 2, the others
 * open with the row's arrow); below, every key grouped, and the user's own keys (a label that types a text). Hold a key
 * to drag it to another place or row, onto the empty row to start a new one, or down onto the list to remove it; tap a
 * key in the list to add it. Saved with the check; leaving asks, as the menu editor does.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
class SshKeyRowSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val origOwn = remember { SshKeyRowLayout.parseOwn(MainSettings.sshOwnKeys.value) }
        val origRows = remember { SshKeyRowLayout.parse(MainSettings.sshKeyRows.value, origOwn) }
        val origShown = remember { MainSettings.sshKeyShown.value.coerceIn(1, SshKeyRowLayout.MAX_SHOWN) }
        var saved by remember { mutableStateOf(Triple(origRows, origOwn, origShown)) }
        val rows = remember { mutableStateListOf<List<Int>>().also { it.addAll(origRows) } }
        val own = remember { mutableStateListOf<OwnKey>().also { it.addAll(origOwn) } }
        var shown by remember { mutableIntStateOf(origShown) }
        var placed by remember { mutableStateOf<Pair<Int, Int>?>(null) } // (row, index)
        var ownMenu by remember { mutableStateOf<OwnKey?>(null) }
        var editingOwn by remember { mutableStateOf<OwnKey?>(null) }
        var deletingOwn by remember { mutableStateOf<OwnKey?>(null) }
        var resetting by remember { mutableStateOf(false) }
        val changed = rows.toList() != saved.first || own.toList() != saved.second || shown != saved.third

        fun label(id: Int): String {
            own.firstOrNull { it.id == id }?.let { return it.label }
            val key = SshKeyRowLayout.key(id) ?: return ""
            return if (key.kind == SshKeyRowLayout.Kind.PASTE) context.getString(R.string.ssh_paste) else key.label
        }

        /** Takes [id] out of wherever it is (each key once), then drops empty rows. */
        fun remove(id: Int) {
            for (r in rows.indices) if (id in rows[r]) rows[r] = rows[r] - id
            rows.removeAll { it.isEmpty() }
        }

        fun insert(id: Int, row: Int, index: Int) {
            if (row >= rows.size) rows.add(listOf(id)) else rows[row] = rows[row].toMutableList().apply { add(index.coerceIn(0, size), id) }
        }

        /** Adds [id] at the end of the last row (a key already there moves). */
        fun add(id: Int) {
            remove(id)
            if (rows.isEmpty()) rows.add(listOf(id)) else rows[rows.size - 1] = rows.last() + id
        }

        fun save() {
            MainSettings.edit(context) {
                // the default rows are kept as "" (the setting's own default), so a later change of them still reaches
                set(MainSettings.sshKeyRows, if (rows.toList() == SshKeyRowLayout.DEFAULT) "" else SshKeyRowLayout.format(rows.toList()))
                set(MainSettings.sshOwnKeys, SshKeyRowLayout.formatOwn(own.toList()))
                set(MainSettings.sshKeyShown, shown)
            }
            saved = Triple(rows.toList(), own.toList(), shown)
        }

        fun leave() {
            if (!changed) { finish(); return }
            DialogSaveConfirm(this, object : DialogSeekListener {
                override fun onValue(newValue: Int) {
                    if (newValue == 0) save()
                    finish()
                }
            })
        }

        val dnd = remember { DndState() }
        dnd.onDrop = drop@{ item, zone, index ->
            val target = rowOf(zone)
            when {
                item.zone == TRAY && target != null -> {
                    remove(item.id)
                    insert(item.id, target.coerceAtMost(rows.size), index)
                }
                item.zone != TRAY && zone == TRAY -> remove(item.id)
                item.zone != TRAY && target != null -> {
                    val from = rowOf(item.zone) ?: return@drop
                    if (from == target) {
                        val list = rows[from].toMutableList()
                        val to = if (index > item.index) index - 1 else index
                        if (to != item.index) { list.add(to.coerceIn(0, list.size - 1), list.removeAt(item.index)); rows[from] = list }
                    } else {
                        // into another row (or the empty one under the last): the row left behind closes if empty
                        val wasLast = rows[from].size == 1
                        rows[from] = rows[from] - item.id
                        val at = if (wasLast && target > from) target - 1 else target
                        rows.removeAll { it.isEmpty() }
                        insert(item.id, at.coerceAtMost(rows.size), index)
                    }
                }
            }
        }

        BackHandler { leave() }
        val (rootMod, rootOrigin) = rememberRootOrigin()

        androidx.compose.material3.Scaffold(
            topBar = {
                ch.opumlabs.opumbrowser.ui.components.SettingsTopBar(stringResource(R.string.ssh_keyrow), { leave() }, actions = {
                    IconButton(onClick = { resetting = true }) { Icon(Sym.Refresh, contentDescription = stringResource(R.string.reset)) }
                    if (changed) IconButton(onClick = { save(); finish() }) { Icon(Sym.Check, contentDescription = stringResource(R.string.ok)) }
                })
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize().then(rootMod)) {
                Column(Modifier.fillMaxSize()) {
                    // the rows, as they show above the keyboard
                    Column(
                        Modifier.fillMaxWidth().weight(3f, fill = false).verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        for (r in 0 until minOf(rows.size + 1, SshKeyRowLayout.MAX_ROWS)) {
                            val title = if (r < shown) stringResource(R.string.ssh_keyrow_row, r + 1) else stringResource(R.string.ssh_keyrow_row_hidden, r + 1)
                            if (r < rows.size) {
                                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp))
                                KeyGrid(dnd, r, rows[r], ::label) { index -> placed = r to index }
                            } else {
                                EmptyBarZone(dnd, rowZone(r), stringResource(R.string.ssh_keyrow_drop), Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp))
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.ssh_keyrow_shown), modifier = Modifier.weight(1f))
                        SingleChoiceSegmentedButtonRow(Modifier.width(140.dp)) {
                            for (n in 1..SshKeyRowLayout.MAX_SHOWN) {
                                SegmentedButton(
                                    selected = shown == n, shape = SegmentedButtonDefaults.itemShape(n - 1, SshKeyRowLayout.MAX_SHOWN), icon = {},
                                    onClick = { shown = n }, label = { Text(n.toString()) },
                                )
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.ssh_keyrow_hint), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    HorizontalDivider()
                    KeyTray(
                        dnd, Modifier.fillMaxWidth().weight(2f), used = rows.flatten().toSet(), own = own, label = ::label,
                        onTap = { id ->
                            when {
                                id == NEW_OWN -> editingOwn = OwnKey(0, "", "", false)
                                id >= SshKeyRowLayout.OWN_FIRST -> ownMenu = own.firstOrNull { it.id == id }
                                else -> add(id)
                            }
                        },
                        removeHint = { context.getString(R.string.drop_remove) },
                    )
                }
                DragGhost(dnd, rootOrigin, face = { _, text ->
                    Box(contentAlignment = Alignment.Center) {
                        Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }) { item -> label(item.id) }
            }
        }

        // a key in a row: move it to another row, remove it, or edit an own key
        placed?.let { (r, index) ->
            val id = rows.getOrNull(r)?.getOrNull(index)
            if (id == null) { placed = null; return@let }
            OpumSheetDialog(
                onDismissRequest = { placed = null },
                title = { Text(label(id), fontFamily = FontFamily.Monospace) },
                text = {
                    Column {
                        for (to in 0 until minOf(rows.size + 1, SshKeyRowLayout.MAX_ROWS)) {
                            if (to == r || (to == rows.size && rows[r].size == 1)) continue
                            ActionRow(stringResource(R.string.ssh_move_to_row, to + 1)) {
                                placed = null
                                val wasLast = rows[r].size == 1
                                rows[r] = rows[r] - id
                                rows.removeAll { it.isEmpty() }
                                val at = if (wasLast && to > r) to - 1 else to
                                insert(id, at.coerceAtMost(rows.size), Int.MAX_VALUE)
                            }
                        }
                        own.firstOrNull { it.id == id }?.let { key -> ActionRow(stringResource(R.string.edit)) { placed = null; editingOwn = key } }
                        ActionRow(stringResource(R.string.remove_item)) { placed = null; remove(id) }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { placed = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        // an own key in the list: add it, edit it or delete it
        ownMenu?.let { key ->
            OpumSheetDialog(
                onDismissRequest = { ownMenu = null },
                title = { Text(key.label, fontFamily = FontFamily.Monospace) },
                text = {
                    Column {
                        if (rows.none { key.id in it }) ActionRow(stringResource(R.string.ssh_keyrow_add)) { ownMenu = null; add(key.id) }
                        ActionRow(stringResource(R.string.edit)) { ownMenu = null; editingOwn = key }
                        ActionRow(stringResource(R.string.delete)) { ownMenu = null; deletingOwn = key }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { ownMenu = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        editingOwn?.let { key ->
            OwnKeyForm(key, onDismiss = { editingOwn = null }) { done ->
                editingOwn = null
                if (done.id == 0) {
                    if (!SshKeyRowLayout.canAddOwn(own)) return@OwnKeyForm
                    val made = done.copy(id = SshKeyRowLayout.nextOwnId(own))
                    own.add(made)
                    add(made.id)
                } else {
                    val i = own.indexOfFirst { it.id == done.id }
                    if (i >= 0) own[i] = done
                }
            }
        }
        deletingOwn?.let { key ->
            ConfirmDialog(
                message = stringResource(R.string.ssh_own_delete_confirm, key.label),
                onConfirm = { remove(key.id); own.removeAll { it.id == key.id } },
                onDismiss = { deletingOwn = null },
            )
        }
        if (resetting) {
            ConfirmDialog(
                title = stringResource(R.string.reset),
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    rows.clear(); rows.addAll(SshKeyRowLayout.DEFAULT)
                    shown = 1
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** Row [r]'s keys as a grid of equal cells (the drag and drop's live preview needs a grid), each a drag source. */
    @Composable
    private fun KeyGrid(dnd: DndState, r: Int, keys: List<Int>, label: (Int) -> String, onTap: (Int) -> Unit) {
        val zone = rowZone(r)
        BoxWithConstraints(Modifier.fillMaxWidth().dropZone(dnd, zone).dropMarker(dnd, zone)) {
            val cell = 58.dp
            val cols = (maxWidth / cell).toInt().coerceAtLeast(1)
            dnd.shape(zone, cols = cols)
            dnd.trim(zone, keys.size)
            Column {
                // the place after the last key, only while the last line has room: on a full line the drag and drop finds
                // the place one line down by itself, and an empty line under the keys would only take room
                val cells = keys.size + if (keys.isEmpty() || keys.size % cols != 0) 1 else 0
                for (start in 0 until cells step cols) {
                    Row {
                        for (i in start until minOf(start + cols, cells)) {
                            if (i == keys.size) {
                                // the place after the last key, where a key dropped at the end lands
                                Box(Modifier.size(cell, 48.dp).dropTail(dnd, zone))
                                continue
                            }
                            val id = keys[i]
                            Box(
                                Modifier.size(cell, 48.dp).padding(2.dp).dropSlot(dnd, zone, i).liveShift(dnd, zone, i)
                                    .dragSource(dnd, DragItem(id, zone, i)) { onTap(i) },
                            ) { KeyCap(label(id), Modifier.fillMaxSize()) }
                        }
                    }
                }
            }
        }
    }

    /** The list under the rows: every key by group and the own keys, as tiles to drag up (tap adds one). */
    @Composable
    private fun KeyTray(
        dnd: DndState,
        modifier: Modifier,
        used: Set<Int>,
        own: List<OwnKey>,
        label: (Int) -> String,
        onTap: (Int) -> Unit,
        removeHint: () -> String,
    ) {
        val groups = listOf(
            R.string.ssh_keys_basic to SshKeyRowLayout.GROUP_KEYS,
            R.string.ssh_keys_move to SshKeyRowLayout.GROUP_MOVE,
            R.string.ssh_keys_fn to SshKeyRowLayout.GROUP_FN,
            R.string.ssh_keys_signs to SshKeyRowLayout.GROUP_SIGNS,
            R.string.ssh_keys_ctrl to SshKeyRowLayout.GROUP_CTRL,
        )
        val dragged = dnd.drag
        val hint = if (dragged != null && dragged.zone != TRAY) removeHint() else null
        val over = hint != null && dnd.hover()?.first == TRAY
        Box(modifier.dropZone(dnd, TRAY)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val cols = (maxWidth.value / 64f).toInt().coerceIn(4, 10)
                LazyColumn(Modifier.fillMaxSize()) {
                    fun section(title: Int, ids: List<Int>) {
                        item(key = "h$title") {
                            Text(
                                stringResource(title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                            )
                        }
                        ids.chunked(cols).forEachIndexed { n, chunk ->
                            item(key = "r$title-$n") {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                    for (id in chunk) {
                                        Box(Modifier.weight(1f).height(52.dp).padding(2.dp)) {
                                            if (id == NEW_OWN) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer,
                                                    modifier = Modifier.fillMaxSize().clickable(role = Role.Button) { onTap(NEW_OWN) },
                                                ) { Box(contentAlignment = Alignment.Center) { Icon(Sym.Add, stringResource(R.string.ssh_own_new)) } }
                                            } else {
                                                TrayKey(dnd, id, label(id), id in used) { onTap(id) }
                                            }
                                        }
                                    }
                                    repeat(cols - chunk.size) { Box(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                    for ((title, group) in groups) section(title, SshKeyRowLayout.BUILT_IN.filter { it.group == group }.map { it.id })
                    section(R.string.ssh_keys_own, own.map { it.id } + NEW_OWN)
                }
            }
            if (hint != null) {
                Box(
                    Modifier.fillMaxSize().background(
                        if (over) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                        RoundedCornerShape(16.dp),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        hint, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                        color = if (over) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun TrayKey(dnd: DndState, id: Int, label: String, used: Boolean, onTap: () -> Unit) {
        Box(Modifier.fillMaxSize().dragSource(dnd, DragItem(id, TRAY, -1), onTap)) {
            KeyCap(label, Modifier.fillMaxSize())
            if (used) {
                Icon(
                    Sym.Check, null, tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(14.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp),
                )
            }
        }
    }

    /** A key as it looks in the row above the keyboard. */
    @Composable
    private fun KeyCap(label: String, modifier: Modifier) {
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    /** An own key: its label, the text it types and whether Enter follows. */
    @Composable
    private fun OwnKeyForm(initial: OwnKey, onDismiss: () -> Unit, onSave: (OwnKey) -> Unit) {
        var label by remember { mutableStateOf(initial.label) }
        var text by remember { mutableStateOf(initial.text) }
        var enter by remember { mutableStateOf(initial.enter) }
        OpumSheet(onDismiss = onDismiss, title = stringResource(if (initial.id == 0) R.string.ssh_own_new else R.string.edit)) {
            val field = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
            OutlinedTextField(
                value = label, onValueChange = { label = SshKeyRowLayout.clean(it).replace("\n", "").take(12) }, singleLine = true,
                label = { Text(stringResource(R.string.ssh_own_label)) }, placeholder = { Text("ll") }, modifier = field,
            )
            OutlinedTextField(
                value = text, onValueChange = { text = SshKeyRowLayout.clean(it).take(500) }, minLines = 2, maxLines = 6,
                label = { Text(stringResource(R.string.ssh_own_text)) }, placeholder = { Text("ls -la") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace), modifier = field,
            )
            Row(
                Modifier.fillMaxWidth().toggleable(enter, role = Role.Checkbox) { enter = it }.padding(horizontal = 24.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = enter, onCheckedChange = null)
                Text(stringResource(R.string.ssh_own_enter), modifier = Modifier.padding(start = 16.dp))
            }
            DialogButtonRow(Modifier.padding(top = 12.dp)) {
                DialogButton(stringResource(R.string.cancel), onDismiss, filled = false)
                DialogButton(
                    stringResource(R.string.save),
                    { onSave(initial.copy(label = label.trim(), text = text, enter = enter)) },
                    enabled = label.isNotBlank() && (text.isNotEmpty() || enter),
                )
            }
        }
    }
}
