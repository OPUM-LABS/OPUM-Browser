package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.ui.browser.groupNotch
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.Dp
import ch.opumlabs.opumbrowser.ui.browser.ActionCatalog
import ch.opumlabs.opumbrowser.ui.browser.MenuActionIcon
import ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogSaveConfirm
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

internal const val BLANK = 68
internal const val MID_MAX = 9
private const val MENU_ZONE = "menu"
/** The two free places of the top row (between Web Filter and Settings). */
private const val HEAD_ZONE = "head"
private const val QUICK_ZONE = "quick"

/**
 * The menu editor (drag and drop, 2026-11-19): a preview of the menu as it opens (header, actions in the chosen style,
 * "All actions", quick bar) with the style and columns under it, and the grouped, searchable action list below. Hold an
 * action to drag it to another place or between the menu and the quick bar, or down onto the list to remove it; drag new
 * actions (and spaces) up from the list, or tap one to add it to the menu. Tap an item to change, move or remove it.
 * Ready-made layouts are in the ⋮ menu. The lists are saved with the check; leaving asks. Style and columns apply at once.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
class MenuSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val orig = remember {
            Pair(
                MenuCatalog.clean(TextFormat.parseIntList(MainSettings.menuItems.value))?.toList() ?: emptyList(),
                MenuCatalog.clean(TextFormat.parseIntList(MainSettings.midItems.value))?.toList() ?: emptyList(),
            )
        }
        var savedMenu by remember { mutableStateOf(orig.first) }
        var savedMid by remember { mutableStateOf(orig.second) }
        val menu: SnapshotStateList<Int> = remember { mutableStateListOf<Int>().also { it.addAll(orig.first) } }
        val mid: SnapshotStateList<Int> = remember { mutableStateListOf<Int>().also { it.addAll(orig.second) } }
        // the top row's two free places (0 = empty)
        var savedHead by remember { mutableStateOf(MenuCatalog.headSlots(MainSettings.headItems.value).toList()) }
        val head: SnapshotStateList<Int> = remember { mutableStateListOf<Int>().also { it.addAll(savedHead) } }
        var headPick by remember { mutableStateOf<Int?>(null) }
        var columns by remember { mutableIntStateOf(if (MainSettings.menuColumns.value == 0) 5 else MainSettings.menuColumns.value) }
        var style by remember { mutableIntStateOf(MainSettings.menuType.value) }
        var action by remember { mutableStateOf<Pair<Boolean, Int>?>(null) } // (inMenu, index)
        var picking by remember { mutableStateOf<Pair<Boolean, Int>?>(null) } // (inMenu, index or -1 to add)
        var clearing by remember { mutableStateOf<Boolean?>(null) }
        var resetting by remember { mutableStateOf(false) }
        val changed = menu.toList() != savedMenu || mid.toList() != savedMid || head.toList() != savedHead

        OnScreenResume { columns = if (MainSettings.menuColumns.value == 0) 5 else MainSettings.menuColumns.value }

        fun listFor(inMenu: Boolean) = if (inMenu) menu else mid

        fun save() {
            MainSettings.edit(context) {
                if (menu.toList() != savedMenu) { set(MainSettings.menuItems, TextFormat.joinIntList(menu.toIntArray()) ?: ""); savedMenu = menu.toList() }
                if (mid.toList() != savedMid) { set(MainSettings.midItems, TextFormat.joinIntList(mid.toIntArray()) ?: ""); savedMid = mid.toList() }
                if (head.toList() != savedHead) { set(MainSettings.headItems, head.joinToString(",")); savedHead = head.toList() }
            }
        }

        fun apply(preset: Pair<IntArray, IntArray>) {
            menu.clear(); menu.addAll(preset.first.toList())
            mid.clear(); mid.addAll(preset.second.toList())
        }

        fun reset() {
            MainSettings.reset(context, listOf(MainSettings.menuItems, MainSettings.midItems, MainSettings.headItems, MainSettings.menuType, MainSettings.menuColumns))
            head.clear(); head.addAll(MenuCatalog.headSlots(MainSettings.headItems.value).toList())
            savedHead = head.toList()
            style = MainSettings.menuType.value
            columns = MainSettings.menuColumns.value
            apply(MenuCatalog.STANDARD)
            savedMenu = menu.toList()
            savedMid = mid.toList()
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

        fun add(inMenu: Boolean) {
            if (!inMenu && mid.size >= MID_MAX) { MainUtil.showToast(context, R.string.not_space); return }
            picking = inMenu to -1
        }

        val dnd = remember { DndState() }
        // the live preview opens a gap only where the drop would be taken (the quick bar holds MID_MAX)
        dnd.accepts = { item, zone ->
            when (zone) {
                TRAY -> true
                MENU_ZONE -> true
                QUICK_ZONE -> item.zone == QUICK_ZONE || mid.size < MID_MAX
                HEAD_ZONE -> item.id != BLANK
                else -> false
            }
        }
        dnd.onDrop = drop@{ item, zone, index ->
            val target = if (zone == MENU_ZONE || zone == QUICK_ZONE) zone else null
            fun listOf2(zone: String) = if (zone == MENU_ZONE) menu else mid
            // the top row: a place takes the action (an action from the menu or quick bar trades places with the one
            // there); an action taken out of the top row leaves its place empty
            if (zone == HEAD_ZONE) {
                if (item.id == BLANK) return@drop
                val at = dnd.slotAt(HEAD_ZONE, dnd.pointer) ?: return@drop
                when (item.zone) {
                    TRAY -> head[at] = item.id
                    HEAD_ZONE -> { val other = head[at]; head[at] = head[item.index]; head[item.index] = other }
                    else -> {
                        val list = listOf2(item.zone)
                        val old = head[at]
                        head[at] = item.id
                        if (old > 0) list[item.index] = old else list.removeAt(item.index)
                    }
                }
                return@drop
            }
            if (item.zone == HEAD_ZONE) {
                when {
                    zone == TRAY -> head[item.index] = 0
                    target != null -> {
                        if (target == QUICK_ZONE && mid.size >= MID_MAX) { MainUtil.showToast(context, R.string.not_space); return@drop }
                        listOf2(target).add(index.coerceIn(0, listOf2(target).size), item.id)
                        head[item.index] = 0
                    }
                }
                return@drop
            }
            when {
                item.zone == TRAY && target != null -> {
                    if (target == QUICK_ZONE && mid.size >= MID_MAX) { MainUtil.showToast(context, R.string.not_space); return@drop }
                    listOf2(target).add(index.coerceIn(0, listOf2(target).size), item.id)
                }
                item.zone != TRAY && zone == TRAY -> listOf2(item.zone).removeAt(item.index)
                item.zone != TRAY && target != null -> {
                    if (item.zone == target) {
                        val list = listOf2(target)
                        val to = if (index > item.index) index - 1 else index
                        if (to != item.index) list.add(to.coerceIn(0, list.size - 1), list.removeAt(item.index))
                    } else {
                        if (target == QUICK_ZONE && mid.size >= MID_MAX) { MainUtil.showToast(context, R.string.not_space); return@drop }
                        val id = listOf2(item.zone).removeAt(item.index)
                        listOf2(target).add(index.coerceIn(0, listOf2(target).size), id)
                    }
                }
            }
        }

        BackHandler { leave() }
        val (rootMod, rootOrigin) = rememberRootOrigin()

        androidx.compose.material3.Scaffold(
            topBar = {
                ch.opumlabs.opumbrowser.ui.components.SettingsTopBar(stringResource(R.string.list_menu), { leave() }, actions = {
                    // resets the whole page (menu, quick bar, style, columns) after asking
                    IconButton(onClick = { resetting = true }) { Icon(Sym.Refresh, contentDescription = stringResource(R.string.reset)) }
                    if (changed) IconButton(onClick = { save(); finish() }) { Icon(Sym.Check, contentDescription = stringResource(R.string.ok)) }
                })
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize().then(rootMod)) {
                Column(Modifier.fillMaxSize()) {
                    MenuPreview(dnd, menu, mid, head, style, columns, onTap = { inMenu, index -> action = inMenu to index }, onTapHead = { headPick = it })
                    // style and columns, applied at once
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var open by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text(stringResource(styleLabel(style)), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Icon(Sym.ArrowDropDown, null)
                            }
                            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = open, onDismiss = { open = false }) {
                                for (kind in intArrayOf(4, 3, 2, 1, 0)) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(styleLabel(kind))) },
                                        trailingIcon = { if (style == kind) Icon(Sym.Check, null) },
                                        onClick = { open = false; style = kind; MainSettings.edit(context) { set(MainSettings.menuType, kind) } },
                                    )
                                }
                            }
                        }
                        if (style != 0 && style != 1) {
                            val counts = intArrayOf(4, 5, 6)
                            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                                counts.forEachIndexed { index, count ->
                                    SegmentedButton(
                                        selected = columns == count, shape = SegmentedButtonDefaults.itemShape(index, counts.size), icon = {},
                                        onClick = { columns = count; MainSettings.edit(context) { set(MainSettings.menuColumns, count) } },
                                        label = { Text(count.toString()) },
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.dnd_hint_menu), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    HorizontalDivider()
                    ActionTray(
                        dnd, Modifier.fillMaxWidth().weight(1f), used = (menu + mid + head).toSet(),
                        onTap = { id -> menu.add(id) },
                        extraGroup = R.string.space_title to intArrayOf(BLANK),
                        removeHint = { context.getString(R.string.drop_remove) },
                    )
                }
                DragGhost(dnd, rootOrigin) { item -> editorLabelPlain(context, item.id) }
            }
        }

        action?.let { (inMenu, index) ->
            val list = listFor(inMenu)
            if (index >= list.size) { action = null; return@let }
            val other = listFor(!inMenu)
            ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
                onDismissRequest = { action = null },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (list[index] == BLANK) Box(Modifier.size(28.dp)) else MenuActionIcon(list[index], 28.dp)
                        Text(editorLabel(list[index]), modifier = Modifier.padding(start = 12.dp))
                    }
                },
                text = {
                    Column {
                        ActionRow(stringResource(R.string.do_change)) { action = null; picking = inMenu to index }
                        ActionRow(stringResource(if (inMenu) R.string.move_to_quick else R.string.move_to_menu)) {
                            if (inMenu && other.size >= MID_MAX) MainUtil.showToast(context, R.string.not_space) else other.add(list.removeAt(index))
                            action = null
                        }
                        ActionRow(stringResource(R.string.remove_item)) { list.removeAt(index); action = null }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { action = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        picking?.let { (inMenu, index) ->
            ch.opumlabs.opumbrowser.ui.components.OpumSheetBox(onDismiss = { picking = null }) {
                androidx.compose.foundation.layout.Box {
                    Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
                        Text(
                            stringResource(if (index < 0) R.string.add_action else R.string.do_change), style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                        ActionCatalog(
                            onPick = { id ->
                                val list = listFor(inMenu)
                                if (index < 0) list.add(id) else if (index < list.size) list[index] = id
                                picking = null
                            },
                            chosen = (menu + mid).toSet(), maxHeight = 460.dp,
                        )
                        TextButton(onClick = { picking = null }, modifier = Modifier.align(Alignment.End).padding(end = 12.dp)) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }
        }
        headPick?.let { at ->
            ch.opumlabs.opumbrowser.ui.components.OpumSheetBox(onDismiss = { headPick = null }) {
                Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
                    Text(stringResource(R.string.do_change), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
                    ActionCatalog(
                        onPick = { id -> if (at < head.size) head[at] = id; headPick = null },
                        chosen = (menu + mid + head).toSet(), maxHeight = 460.dp,
                    )
                    Row(Modifier.align(Alignment.End).padding(end = 12.dp)) {
                        if (at < head.size && head[at] > 0) TextButton(onClick = { head[at] = 0; headPick = null }) { Text(stringResource(R.string.remove_item)) }
                        TextButton(onClick = { headPick = null }) { Text(stringResource(R.string.cancel)) }
                    }
                }
            }
        }
        clearing?.let { inMenu ->
            ConfirmDialog(
                message = stringResource(R.string.del_all_confirm),
                title = stringResource(R.string.clear_list),
                onConfirm = { listFor(inMenu).clear() },
                onDismiss = { clearing = null },
            )
        }
        if (resetting) {
            ConfirmDialog(
                title = stringResource(R.string.reset),
                message = stringResource(R.string.reset_setting),
                onConfirm = { reset() },
                onDismiss = { resetting = false },
            )
        }
    }

    /**
     * The menu as it opens in the browser: the labelled header (for orientation), the actions in the chosen style (pages of
     * the grid separated), the fixed "All actions" tile, and the quick bar. Items are drag sources; the grid and the quick
     * bar are drop zones.
     */
    @Composable
    private fun MenuPreview(dnd: DndState, menu: List<Int>, mid: List<Int>, head: List<Int>, style: Int, columns: Int, onTap: (Boolean, Int) -> Unit, onTapHead: (Int) -> Unit) {
        val list = style == 0 || style == 1
        val cols = if (list) 1 else columns.coerceAtLeast(1)
        val perPage = if (style == 2 || list) Int.MAX_VALUE else cols * (if (style == 3) 2 else 3)
        Surface(
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 8.dp, bottomEnd = 8.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Column {
                // top row, as in the menu: Web Filter and Settings stay (dimmed, with a lock; a tap says so), the two
                // places between them take any action (drop one, or tap to choose)
                val filterName = stringResource(R.string.mh_cleaner)
                val settingsName = stringResource(R.string.setting)
                val fixedText = stringResource(R.string.menu_fixed_row, filterName, settingsName)
                val fixedContext = LocalContext.current
                val hover = dnd.drag?.takeIf { it.id != BLANK }?.let { if (dnd.hover()?.first == HEAD_ZONE) dnd.slotAt(HEAD_ZONE, dnd.pointer) else null }
                Row(Modifier.fillMaxWidth().height(52.dp).dropZone(dnd, HEAD_ZONE).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable
                    fun Fixed(name: String) {
                        Row(
                            Modifier.weight(1f).fillMaxHeight().clickable { FileNames.showToastText(fixedContext, fixedText) }.alpha(0.55f),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(painterResource(R.drawable.outline_lock_white_24), fixedText, Modifier.size(12.dp))
                            Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp))
                        }
                    }
                    Fixed(filterName)
                    head.forEachIndexed { at, id ->
                        val ring = if (hover == at) MaterialTheme.colorScheme.primary else if (id <= 0) MaterialTheme.colorScheme.outline else androidx.compose.ui.graphics.Color.Transparent
                        Box(
                            Modifier.weight(1f).fillMaxHeight().padding(2.dp).dropSlot(dnd, HEAD_ZONE, at)
                                .border(if (hover == at) 2.dp else 1.dp, ring, RoundedCornerShape(10.dp))
                                .then(if (id > 0) Modifier.dragSource(dnd, DragItem(id, HEAD_ZONE, at)) { onTapHead(at) } else Modifier.clickable { onTapHead(at) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (id > 0) PreviewCell(id, false)
                            else Text(stringResource(R.string.head_empty), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Fixed(settingsName)
                }
                HorizontalDivider()
                dnd.trim(MENU_ZONE, menu.size)
                dnd.shape(MENU_ZONE, cols = cols)
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 250.dp).verticalScroll(rememberScrollState())
                        .dropZone(dnd, MENU_ZONE).dropMarker(dnd, MENU_ZONE).padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    val cells = menu.indices.toList() + listOf(-1) // -1: the "All actions" tile
                    cells.chunked(perPage).forEachIndexed { page, pageCells ->
                        if (page > 0) {
                            Text(
                                "· ${page + 1} ·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), textAlign = TextAlign.Center,
                            )
                        }
                        for (row in pageCells.chunked(cols)) {
                            Row(Modifier.fillMaxWidth()) {
                                for (index in row) {
                                    val id = if (index < 0) MenuCatalog.ALL else menu[index]
                                    val cell = Modifier.weight(1f).height(if (list) 36.dp else 62.dp)
                                    if (index < 0) {
                                        Box(cell.dropTail(dnd, MENU_ZONE).liveShift(dnd, MENU_ZONE, menu.size).alpha(0.6f)) { PreviewCell(id, list) }
                                    } else {
                                        Box(cell.dropSlot(dnd, MENU_ZONE, index).liveShift(dnd, MENU_ZONE, index).dragSource(dnd, DragItem(id, MENU_ZONE, index)) { onTap(true, index) }) { PreviewCell(id, list) }
                                    }
                                }
                                repeat(cols - row.size) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                HorizontalDivider()
                dnd.trim(QUICK_ZONE, mid.size)
                dnd.shape(QUICK_ZONE)
                if (mid.isEmpty()) {
                    EmptyBarZone(dnd, QUICK_ZONE, stringResource(R.string.drop_add_bar), Modifier.fillMaxWidth().height(48.dp).padding(6.dp))
                } else {
                    Row(Modifier.fillMaxWidth().height(56.dp).dropZone(dnd, QUICK_ZONE).dropMarker(dnd, QUICK_ZONE).padding(horizontal = 4.dp)) {
                        mid.forEachIndexed { index, id ->
                            Box(Modifier.weight(1f).fillMaxHeight().dropSlot(dnd, QUICK_ZONE, index).liveShift(dnd, QUICK_ZONE, index).dragSource(dnd, DragItem(id, QUICK_ZONE, index)) { onTap(false, index) }) {
                                PreviewCell(id, false)
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PreviewCell(id: Int, list: Boolean) {
        val label = if (id == MenuCatalog.ALL) stringResource(R.string.all_actions) else editorLabel(id)
        if (list) {
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (id == MenuCatalog.ALL) MenuActionIcon(id, 18.dp) else EditorIcon(id, 18.dp)
                Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
            }
        } else {
            Column(Modifier.fillMaxSize().padding(2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (id == MenuCatalog.ALL) MenuActionIcon(id, 20.dp) else EditorIcon(id, 20.dp)
                Text(
                    label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }

    private fun styleLabel(kind: Int) = when (kind) {
        0 -> R.string.small_list
        1 -> R.string.large_list
        3 -> R.string.two_lines
        4 -> R.string.three_lines
        else -> R.string.expand_mode
    }
}

@Composable
internal fun editorLabel(id: Int): String = if (id == BLANK) stringResource(R.string.space_title) else stringResource(MenuCatalog.labelRes(id))

/** An item's icon in the editors: blank space, the address bar (search icon), the menu button, or the action's icon. */
@Composable
internal fun EditorIcon(id: Int, size: Dp) {
    when (id) {
        BLANK -> Box(Modifier.size(size))
        1 -> Icon(painterResource(R.drawable.outline_search_black_24), null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(size))
        2 -> Icon(painterResource(ImageUtil.moreIconFor(ColorUtil.barTint(0, false), false)), null, tint = androidx.compose.ui.graphics.Color.Unspecified, modifier = Modifier.size(size))
        else -> if (ch.opumlabs.opumbrowser.ui.browser.BarGroups.isGroup(id)) {
            // a button group: its lead button's icon (a stack while empty) with the corner notch
            val lead = ch.opumlabs.opumbrowser.ui.browser.LocalGroupMembers.current(id).firstOrNull() ?: ch.opumlabs.opumbrowser.ui.browser.BarGroups.NEW
            Box(Modifier.size(size).groupNotch(MaterialTheme.colorScheme.onSurface)) { MenuActionIcon(lead, size) }
        } else MenuActionIcon(id, size)
    }
}

@Composable
internal fun ActionRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
internal fun itemLabel(id: Int, inMenu: Boolean): String = when (id) {
    BLANK -> stringResource(R.string.space_title)
    1 -> stringResource(R.string.address_bar)
    else -> stringResource(if (inMenu) ImageUtil.menuIconAt(id) else ImageUtil.menuLabelAt(id))
}
