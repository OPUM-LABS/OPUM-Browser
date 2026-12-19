package ch.opumlabs.opumbrowser.ui.ssh

import ch.opumlabs.opumbrowser.ui.components.centredAtMost
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.FrostedGlass
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshFavouriteStore
import ch.opumlabs.opumbrowser.ssh.SshTarget
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.start.Cell
import ch.opumlabs.opumbrowser.start.EditBarsContent
import ch.opumlabs.opumbrowser.start.FavouriteLook
import ch.opumlabs.opumbrowser.start.FavouriteTile
import ch.opumlabs.opumbrowser.start.FolderPopup
import ch.opumlabs.opumbrowser.start.GridDrag
import ch.opumlabs.opumbrowser.start.MenuButton
import ch.opumlabs.opumbrowser.start.SpaceChip
import ch.opumlabs.opumbrowser.start.StartActions
import ch.opumlabs.opumbrowser.start.StartPageModel
import ch.opumlabs.opumbrowser.start.StartPictureBox
import ch.opumlabs.opumbrowser.start.StartStyle
import ch.opumlabs.opumbrowser.start.tap
import ch.opumlabs.opumbrowser.start.tileGestures
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The SSH start screen (2026-12-06), SSH mode's "new tab", built from the browser start page's own parts: its picture or
 * the theme colour, the ⋮ menu (Start page settings, Background, Add, At the bottom; [ch.opumlabs.opumbrowser.start.StartMenu]),
 * and the saved servers as its favourites grid ([StartPageModel] over [SshFavouriteStore]) in the Favourites look and
 * columns: a tap connects, a long press edits (select, move, delete, edit), a server dropped on another makes a folder,
 * a folder opens its pop-up. Above (or below, at the bottom) the quick-connect field (`user@host[:port]`) and the Keys
 * and Logins chips. [topPad] / [bottomPad] keep it clear of the bars; the editing bars and the folder pop-up are drawn
 * over the whole screen by [SshStartOverlays].
 */
@Composable
fun SshStartScreen(
    model: StartPageModel,
    actions: StartActions,
    sessions: List<SshConnection>,
    topPad: Dp,
    bottomPad: Dp,
    focusQuick: Int,
    menuAnchor: android.view.View?,
    onQuick: (SshTarget) -> Unit,
    onKeys: () -> Unit,
    onLogins: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val style = sshStartStyle()
    val look = FavouriteLook.current()
    val landscape = ScreenUtil.isLandscape(context)
    val columns = (if (landscape) ZtriSettings.quickLand.value else ZtriSettings.quickPort.value).takeIf { it > 0 }
        ?: FavouriteLook.columns(look, landscape)
    val atBottom by ZtwoSettings.quickDown.flow.collectAsState()
    // followed, not read once: a server's open mark goes when its session closes
    val openHosts = sessions.filter { s -> androidx.compose.runtime.key(s) { s.state.collectAsState().value } != SshConnection.State.CLOSED }
        .map { it.host.id }.toSet()
    val favourites = model.favourites
    // the + tile as the start page's ("Add button" setting); with no servers yet it is always there
    val plus = ZtriSettings.quickPlus.value || (model.loaded && favourites.isEmpty())
    val state = rememberLazyGridState()
    val drag = remember(model) {
        GridDrag(
            state = state,
            items = { model.favourites },
            canStart = { !model.saving },
            started = { if (!model.editing) model.startEditing(it) },
            move = { from, to -> model.move(from, to) },
            merge = { from, to -> model.merge(from, to) },
            ended = { model.dragEnded() },
        )
    }
    val tileCount = favourites.size + (if (plus) 1 else 0)
    val rows = if (tileCount == 0) 0 else (tileCount + columns - 1) / columns

    // the page's colour, also under the picture (dark or light as the page draws on it) so nothing old shows through
    val ground = if (!style.picture) Color(style.background) else if (style.dark) Color.Black else Color.White
    StartPictureBox(shown = style.picture, fallback = ground) {
        Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(top = 40.dp).centredAtMost(FavouriteLook.contentDp(columns).dp).padding(horizontal = 8.dp)) {
                var headPx by remember { mutableIntStateOf(0) }
                // at the bottom the free space above the servers holds the field at its bottom; when more is needed,
                // the page scrolls
                val head: Dp = maxOf(maxHeight - (FavouriteLook.cellDp(look) * rows).dp - 16.dp, with(density) { headPx.toDp() }, 1.dp)
                val field: @Composable () -> Unit = {
                    Column(Modifier.fillMaxWidth().onSizeChanged { headPx = it.height }) {
                        QuickField(style, focusQuick, onQuick)
                        Row(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(style, stringResource(R.string.ssh_keys), onKeys) { Icon(SshIcons.Key, null, Modifier.size(18.dp), tint = it) }
                            Chip(style, stringResource(R.string.ssh_logins), onLogins) { Icon(SshIcons.Login, null, Modifier.size(18.dp), tint = it) }
                        }
                        if (model.loaded && favourites.isEmpty()) {
                            Text(
                                stringResource(R.string.ssh_hosts_empty), color = Color(style.labelColor), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium,
                                // on a card like the field and chips, so it can be read on a picture too
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)
                                    .clip(RoundedCornerShape(20.dp)).background(cardColor(style)).padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
                LazyVerticalGrid(columns = GridCells.Fixed(columns), state = state, modifier = Modifier.fillMaxSize()) {
                    item(key = KEY_HEAD, span = { GridItemSpan(maxLineSpan) }) {
                        if (atBottom) {
                            Box(Modifier.fillMaxWidth().height(head)) { Box(Modifier.align(Alignment.BottomStart)) { field() } }
                        } else {
                            Box(Modifier.padding(bottom = 8.dp)) { field() }
                        }
                    }
                    for (favourite in favourites) {
                        item(key = favourite.path) {
                            Cell(favourite.path, drag, model.editing) { press ->
                                Box {
                                    FavouriteTile(
                                        favourite, style, look, model.editing, favourite.path in model.checked,
                                        Modifier.onGloballyPositioned { sshTileBounds[favourite.path] = it.boundsInRoot() }
                                            .clip(RoundedCornerShape(8.dp)).indication(press, ripple())
                                            .pointerInput(favourite.path) { tileGestures(press, drag, favourite.path) { tap(model, actions, favourite) } }
                                            .semantics(mergeDescendants = true) {
                                                role = Role.Button
                                                onClick { tap(model, actions, favourite); true }
                                                onLongClick { model.startEditing(favourite.path); true }
                                            },
                                    )
                                    // a session to this server is open
                                    val id = SshFavouriteStore.hostId(favourite.path)
                                    if (id != null && id in openHosts && !model.editing) {
                                        Box(
                                            Modifier.align(Alignment.TopCenter)
                                                .offset(x = (FavouriteLook.discDp(look) / 2).dp, y = FavouriteLook.discTopDp(look).dp)
                                                .size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (plus) {
                        item(key = KEY_ADD) {
                            val press = remember { MutableInteractionSource() }
                            val addLabel = stringResource(R.string.ssh_add_host)
                            FavouriteTile(
                                null, style, look, model.editing, false,
                                Modifier.graphicsLayer { alpha = if (model.editing) 0.4f else 1f }.clip(RoundedCornerShape(8.dp))
                                    .indication(press, ripple())
                                    .pointerInput(Unit) { tileGestures(press, null, null) { if (!model.editing) actions.addFavourite() } }
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        contentDescription = addLabel
                                        onClick { if (!model.editing) actions.addFavourite(); true }
                                    },
                            )
                        }
                    }
                    item(key = KEY_FOOT, span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
                }
                drag.AutoScroll()
            }
            // the start page's ⋮ menu, in the same corner
            if (!model.editing) {
                SpaceChip(style, actions, Modifier.align(Alignment.TopStart), inSsh = true)
                MenuButton(style, actions, menuAnchor, Modifier.align(Alignment.TopEnd))
            }
        }
    }
}

private const val KEY_HEAD = "\u0000head"
private const val KEY_ADD = "\u0000add"
private const val KEY_FOOT = "\u0000foot"

/** Where each tile of the start screen sits on the screen (a folder's pop-up opens next to it). */
private val sshTileBounds = androidx.compose.runtime.mutableStateMapOf<String, Rect>()

/** The start page's look now (theme, picture of the mode in use, Glass), redrawn when any of them changes. */
@Composable
private fun sshStartStyle(): StartStyle {
    val darkUi by ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState()
    val darkHome by BrowserSettings.darkHome.flow.collectAsState()
    val quickBack by BrowserSettings.quickBack.flow.collectAsState()
    val quickBackSecret by BrowserSettings.quickBackSecret.flow.collectAsState()
    val secret by SyncSettings.secretMode.flow.collectAsState()
    val glass by BrowserSettings.glass.flow.collectAsState()
    return StartStyle.now(darkUi, darkHome, if (secret) quickBackSecret else quickBack, glass)
}

/**
 * What the start screen draws over the whole SSH screen, bars included: while editing, the start page's editing bars
 * (back, count, select all; Delete, Edit), and an open folder's pop-up between the bars (as on the browser's start page).
 * [statusPad] / [navigationPad]: the system bars; [topPad] / [bottomPad]: the bars with them.
 */
@Composable
fun SshStartOverlays(model: StartPageModel, actions: StartActions, statusPad: Dp, navigationPad: Dp, topPad: Dp, bottomPad: Dp) {
    val style = sshStartStyle()
    if (model.editing) {
        val night = ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(true)
        val barColor = if (night) Color.Black else Color(0xFFF8F8F8)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(statusPad).background(barColor))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                EditBarsContent(
                    night = night,
                    selected = model.checked.size,
                    total = model.favourites.size,
                    headHeight = 48.dp,
                    onBack = { model.stopEditing() },
                    onToggleAll = { model.toggleAll() },
                    onDelete = {
                        val count = model.checked.size
                        if (count > 0) actions.confirmDelete(count, model.singleChecked()) { model.deleteChecked() }
                    },
                    onEdit = { model.singleChecked()?.let { fav -> actions.editFavourite(fav) { model.stopEditing(); model.reload() } } },
                )
            }
            Box(Modifier.fillMaxWidth().height(navigationPad).background(barColor))
        }
    }
    val folder = model.openFolder
    if (folder != null) {
        val shift = with(LocalDensity.current) { topPad.toPx() }
        Box(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
            // the tile's place, counted from the pop-up's own top
            FolderPopup(model, actions, style, sshTileBounds[folder]?.translate(0f, -shift), FavouriteLook.current())
        }
    }
}

/**
 * The card colour of the start screen's field, chips and note: the browser start page's chips (HomeStrip) — solid
 * in the theme's colour, or see-through glass on a picture with the glass look (following the transparency slider).
 */
@Composable
private fun cardColor(style: StartStyle): Color {
    val slider by EditorSettings.topAlpha.flow.collectAsState()
    return if (style.picture && style.glass) {
        (if (style.dark) Color(0xFF101317) else Color(0xFFF4F5F7)).copy(alpha = Glass.chipOpacity(slider))
    } else {
        FrostedGlass.solid(style.dark)
    }
}

/** "user@host[:port]" and go, without saving the server first; [focus] changes ask for the keyboard (the address pill). */
@Composable
private fun QuickField(style: StartStyle, focus: Int, onQuick: (SshTarget) -> Unit) {
    val state = rememberTextFieldState()
    val text = state.text.toString().trim()
    val target = SshUri.parse(text, plainToo = true)?.takeIf { !it.user.isNullOrEmpty() }
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus > 0) try { requester.requestFocus() } catch (_: Exception) {} }
    fun go() { target?.let { onQuick(it); state.clearText() } }
    val ink = Color(style.labelColor)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).clip(RoundedCornerShape(28.dp)).background(cardColor(style))
            .heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SshIcons.Terminal, null, tint = ink.copy(alpha = 0.8f))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (text.isEmpty()) Text(stringResource(R.string.ssh_quick_hint), color = ink.copy(alpha = 0.6f), fontSize = 16.sp, maxLines = 1)
            BasicTextField(
                state = state, lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = ink, fontSize = 16.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onKeyboardAction = { go() },
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
            )
        }
        if (target != null) {
            val label = stringResource(R.string.ssh_connect)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClickLabel = label) { go() },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.KeyboardArrowRight, label, tint = MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

@Composable
private fun Chip(style: StartStyle, label: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val ink = Color(style.labelColor)
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(cardColor(style)).clickable(onClick = onClick)
            .heightIn(min = 40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon(ink)
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}
