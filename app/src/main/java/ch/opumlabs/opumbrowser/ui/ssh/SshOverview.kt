package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import ch.opumlabs.opumbrowser.ui.browser.CARD_FADE_IN
import ch.opumlabs.opumbrowser.ui.browser.CARD_FADE_OUT
import ch.opumlabs.opumbrowser.ui.browser.CARD_GLIDE
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ui.browser.TAB_LAYOUTS
import ch.opumlabs.opumbrowser.ui.browser.TabOverviewSizes
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.browser.halo
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.browser.StartMark
import ch.opumlabs.opumbrowser.ui.browser.SelectTick
import ch.opumlabs.opumbrowser.ui.browser.StartPictureBackdrop
import ch.opumlabs.opumbrowser.ui.browser.swipeToClose
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

/** Height of the title strip under a card's picture (as the tab overview's). */
private val CARD_STRIP = 46.dp

/**
 * Select mode (2026-12-08, as the tab overview's): a long press on a session's card or row starts it, a tap ticks or
 * unticks; the start screen's card is not ticked.
 */
private class Choice {
    var selecting by mutableStateOf(false)
    val chosen = androidx.compose.runtime.mutableStateListOf<Long>()
    fun toggle(id: Long) { if (id in chosen) chosen.remove(id) else chosen.add(id) }
    fun end() { selecting = false; chosen.clear() }
}

private val LocalChoice = androidx.compose.runtime.staticCompositionLocalOf { Choice() }

/** A card's title: the server's, or for a split both halves' ("A | B"). */
private val LocalTitle = androidx.compose.runtime.staticCompositionLocalOf<(SshConnection) -> String> { { it.host.title } }

/**
 * A card's or row's tap and long press: opens it, or in select mode ticks it; a long press starts select mode
 * (sessions only).
 */
@Composable
private fun Modifier.pickOrTick(c: SshConnection?, onPick: (SshConnection?) -> Unit): Modifier {
    val choice = LocalChoice.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    return combinedClickable(
        onClick = { if (choice.selecting) { if (c != null) choice.toggle(c.id) } else onPick(c) },
        onLongClick = if (c == null) null else ({
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            if (!choice.selecting) { choice.selecting = true; choice.chosen.clear() }
            choice.toggle(c.id)
        }),
    )
}

/** The tab overview's view types (`ZoneSettings.tabListType`, shared with the browser): grid, list, simple, stack, carousel. */
private const val GRID = 0
private const val SIMPLE = 2
private const val STACK = 3
private const val CAROUSEL = 4

/**
 * The session overview of SSH mode (2026-12-06), opened from the tab-count button like the browser's tab overview and
 * laid out the same way: its view type (grid, list, simple, stack, carousel; the browser's own setting, so both change
 * together) is picked with the header's button. A card per session (a picture of its screen taken when it was left,
 * the server's colour, name and address, an X), the current one outlined; the cards starting where the tab overview's
 * start (its "Tabs start" setting); pinch the grid for bigger or smaller cards (kept).
 *
 * Since 2026-12-08 it looks and acts like the tab overview (owner: "the look and feel from web mode, just other
 * content"): the header row (back, view type, close all, ⋮ with the tab overview's own outline colour, background
 * picture, "Tabs start" and swipe delete), the "SSH" switch on its own row (the workspace menu with Web and
 * Workspaces), "Add server" and "New session" at the bottom, the start page's picture behind the cards, swipe a card
 * aside to close it, and the zoom: the screen shrinks into its card when the overview opens, a tapped card grows into
 * the screen, Back zooms into the current card.
 *
 * The start screen has its own card while it is open (2026-12-07), as the browser's start page is a tab in its overview
 * and as the tab bar shows it: so the overview is never empty. A place is a session, or null for the start screen.
 * [pageTop] / [pageBottom]: the bars' heights in pixels (the page area the zoom starts from and ends in). [onPick]
 * brings a place to the front under the overview; [onDismiss] closes the overview.
 */
@Composable
fun SshOverview(
    sessions: List<SshConnection>,
    front: Long?,
    addressAtBottom: Boolean,
    pageTop: Int,
    pageBottom: Int,
    onPick: (SshConnection?) -> Unit,
    onDismiss: () -> Unit,
    onClose: (SshConnection?) -> Unit,
    onNew: () -> Unit,
    onNewServer: () -> Unit,
    onCloseAll: () -> Unit,
    onWeb: () -> Unit,
    onWorkspaces: () -> Unit,
    titleOf: (SshConnection) -> String = { it.host.title },
    onSplit: (SshConnection, SshConnection) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val layoutNow by ZoneSettings.tabListType.flow.collectAsState()
    val layout = layoutNow.coerceIn(0, 4)
    // "Tabs start" (shared with the tab overview): 0 follows the address bar, 1 top, 2 bottom
    var startPos by remember { mutableIntStateOf(ZtwoSettings.tabCurrentPos.value) }
    val atBottom = when (startPos) { 1 -> false; 2 -> true; else -> addressAtBottom }
    // bumped when the outline colour changed, so the cards draw it at once
    var outlineTick by remember { mutableIntStateOf(0) }
    // the tab overview's own ground: black in the dark theme, a light grey otherwise
    val ground = if (AppState.darkUi) Color.Black else Color(0xFFF8F8F8)
    val chooseLayout: (Int) -> Unit = { value -> if (value != layout) ZoneSettings.edit(context) { set(ZoneSettings.tabListType, value) } }
    // the places in the tab bar's order: the sessions, then the start screen while it is open
    val allPlaces: List<SshConnection?> = if (front == null) sessions + null else sessions
    // the search (as the tab overview's): the server's name, its address, or a split's titles
    var query by remember { mutableStateOf<String?>(null) }
    val newSessionLabel = stringResource(R.string.ssh_new_session)
    val places = query?.trim()?.takeIf { it.isNotEmpty() }?.let { q ->
        allPlaces.filter { c ->
            if (c == null) newSessionLabel.contains(q, true)
            else titleOf(c).contains(q, true) || c.host.title.contains(q, true) || c.host.target.label().contains(q, true)
        }
    } ?: allPlaces
    val choice = remember { Choice() }
    val ticked = sessions.filter { it.id in choice.chosen }
    // two sessions, neither in a split already: Split puts them in one
    val canSplit = ticked.size == 2 && ticked.all { ch.opumlabs.opumbrowser.ssh.SshSessions.splitOf(it.id) == null }
    val splitTicked = {
        if (canSplit) { val (a, b) = ticked; choice.end(); onSplit(a, b); onDismiss() }
    }
    // with a split ticked, Split turns into Separate (as in the tab overview); the sessions go on, the overview stays
    val apart = ticked.any { ch.opumlabs.opumbrowser.ssh.SshSessions.splitOf(it.id) != null }
    val separateTicked = { val pairs = ticked; choice.end(); pairs.forEach { ch.opumlabs.opumbrowser.ssh.SshSessions.unsplit(it.id) } }
    val closeTicked = { val gone = ticked; choice.end(); gone.forEach { onClose(it) } }
    // "Mini mode" (the tab overview's setting): a sheet over the lower two thirds, without the zoom
    val mini = remember { ZoneSettings.tabMiniMode.value }
    // the start screen's card can't be closed while it is the only place (there is nothing to show in its stead)
    val close: (SshConnection?) -> Unit = { if (it != null || sessions.isNotEmpty()) onClose(it) }
    val closable: (SshConnection?) -> Boolean = { it != null || sessions.isNotEmpty() }

    // the zoom (as the tab overview's): the card pictures' places on screen, the one opening, the overview's fade
    val current = places.firstOrNull { it?.id == front }
    val zoom = remember { ZoomState(entering = !mini && pictureOf(current) != null, off = mini) }
    val pick: (SshConnection?) -> Unit = { c -> if (!zoom.open(c)) { onPick(c); onDismiss() } }
    // Back ends select mode first, then the search
    BackHandler {
        when {
            choice.selecting -> choice.end()
            query != null -> query = null
            zoom.opening == null && !zoom.open(current) -> onDismiss()
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalChoice provides choice, LocalTitle provides titleOf) {
    val none = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().then(
            if (mini) Modifier.background(Color.Black.copy(alpha = 0.32f)).clickable(interactionSource = none, indication = null) { onDismiss() } else Modifier,
        ),
    ) {
    Surface(
        color = ground, contentColor = scheme.onSurface,
        shape = if (mini) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else androidx.compose.ui.graphics.RectangleShape,
        modifier = (if (mini) Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.66f).clickable(interactionSource = none, indication = null) { } else Modifier.fillMaxSize())
            .graphicsLayer { alpha = zoom.behind.value },
    ) {
        // the start page's picture behind the cards, as in the tab overview
        StartPictureBackdrop()
        // a card in the page's own shape on a wide screen (a phone on its side), as in the tab overview: the terminal's
        // picture then fills its card instead of being cut to a tall portrait one
        val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
        val wide = remember(window, pageTop, pageBottom) {
            val h = window.height - pageTop - pageBottom
            if (h > 0 && window.width > h) window.width.toFloat() / h else null
        }
        val cards: @Composable (Modifier) -> Unit = { m ->
            Box(m) {
                androidx.compose.runtime.key(outlineTick) {
                    when (layout) {
                        GRID -> CardGrid(places, front, atBottom, closable, pick, close, zoom, wide)
                        STACK, CAROUSEL -> Carousel(places, front, layout == STACK, closable, pick, close, zoom, wide)
                        else -> Rows(places, front, atBottom, layout == SIMPLE, closable, pick, close)
                    }
                }
            }
        }
        val back = { if (zoom.opening == null && !zoom.open(current)) onDismiss() }
        val toggleSearch = { query = if (query == null) "" else null }
        val toggleMini = { ZoneSettings.edit(context) { set(ZoneSettings.tabMiniMode, !ZoneSettings.tabMiniMode.value) }; onDismiss() }
        val searchField: @Composable () -> Unit = {
            val q = query
            if (q != null) KeepRoom(choice.selecting) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                LaunchedEffect(Unit) { try { focus.requestFocus() } catch (_: Exception) { } }
                androidx.compose.material3.OutlinedTextField(
                    value = q, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).focusRequester(focus),
                    label = { Text(stringResource(R.string.search_url)) },
                )
            }
        }
        val onStartPos: (Int) -> Unit = { startPos = it; ZtwoSettings.edit(context) { set(ZtwoSettings.tabCurrentPos, it); set(ZtwoSettings.tabDown, it == 2) } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // a phone on its side: the header and the buttons move to a rail at the side, so the cards keep the height
            // (as the tab overview's side rail, on the left or on the right as its "controls on the right" says)
            if (maxWidth > maxHeight && maxHeight < TabOverviewSizes.RAIL_MAX_HEIGHT.dp) {
                val railRight by ZoneSettings.tabRailRight.flow.collectAsState()
                Row(Modifier.fillMaxSize().then(if (mini) Modifier else Modifier.statusBarsPadding()).navigationBarsPadding().displayCutoutPadding()) {
                    val rail: @Composable () -> Unit = {
                        SideRail(
                            sessions.isNotEmpty(), layout, chooseLayout, back, onCloseAll, startPos, onStartPos, { outlineTick++ },
                            allPlaces.size, onWeb, onWorkspaces, onNewServer, onNew, toggleSearch, toggleMini,
                            sessions, canSplit || apart, apart, if (apart) separateTicked else splitTicked, closeTicked,
                        )
                    }
                    // the real sides, also in right-to-left languages (as the tab overview)
                    val railLast = railRight == (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Ltr)
                    if (!railLast) { rail(); androidx.compose.material3.VerticalDivider() }
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        searchField()
                        cards(Modifier.weight(1f).fillMaxWidth())
                    }
                    if (railLast) { androidx.compose.material3.VerticalDivider(); rail() }
                }
            } else {
        Column(Modifier.fillMaxSize().padding(top = if (mini) 8.dp else topPadOf(), bottom = bottomPadOf())) {
            if (choice.selecting) SelectHeader(sessions) else Header(sessions.isNotEmpty(), layout, chooseLayout, back, onCloseAll, startPos, onStartPos, { outlineTick++ }, toggleSearch, toggleMini)
            searchField()
            // while selecting the SSH row (and the search) keep their room, unseen, so the cards stay where they are
            // (as the tab overview's, owner 2026-12-12: the cards jumped up when select mode started)
            KeepRoom(choice.selecting) { SpaceRow(allPlaces.size, onWeb, onWorkspaces) }
            cards(Modifier.weight(1f).fillMaxWidth())
            androidx.compose.material3.HorizontalDivider()
            ch.opumlabs.opumbrowser.ui.components.CapFontScale {
                if (choice.selecting) SelectButtons(canSplit || apart, apart, ticked.isNotEmpty(), if (apart) separateTicked else splitTicked, closeTicked)
                else Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    val tabPicture by ZoneSettings.tabPicture.flow.collectAsState()
                    androidx.compose.material3.OutlinedButton(
                        onClick = onNewServer, modifier = Modifier.weight(1f).padding(start = 12.dp, end = 6.dp),
                        // on the background picture the outlined button gets a ground of its own (as the tab overview's)
                        colors = if (tabPicture) androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = scheme.surface.copy(alpha = 0.9f)) else androidx.compose.material3.ButtonDefaults.outlinedButtonColors(),
                    ) {
                        Icon(SshIcons.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.ssh_add_host), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                    }
                    androidx.compose.material3.Button(onClick = onNew, modifier = Modifier.weight(1f).padding(start = 6.dp, end = 12.dp)) {
                        Icon(Sym.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.ssh_new_session), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
            }
        }
    }
    EnterZoom(zoom, current, front, pageTop, pageBottom, closable(current))
    OpenZoom(zoom, front, pageTop, pageBottom, closable, onPick, onDismiss)
    }
    }
}

/** [content] keeps its room while [hidden]: unseen, untouchable and silent for TalkBack (as the tab overview's). */
@Composable
private fun KeepRoom(hidden: Boolean, content: @Composable () -> Unit) {
    Box(if (hidden) Modifier.clearAndSetSemantics {} else Modifier) {
        Box(Modifier.graphicsLayer { alpha = if (hidden) 0f else 1f }) { content() }
        if (hidden) Box(Modifier.matchParentSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } })
    }
}

/** The header in select mode, as the tab overview's: X, how many are ticked, and "All". */
@Composable
private fun SelectHeader(sessions: List<SshConnection>) {
    val choice = LocalChoice.current
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { choice.end() }) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
        Text(
            ch.opumlabs.opumbrowser.main.TextFormat.countLabel(choice.chosen.size, sessions.size), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(stringResource(R.string.all), style = MaterialTheme.typography.labelLarge)
        androidx.compose.material3.Checkbox(
            checked = sessions.isNotEmpty() && choice.chosen.size == sessions.size,
            onCheckedChange = { all -> choice.chosen.clear(); if (all) choice.chosen.addAll(sessions.map { it.id }) },
        )
    }
}

/** The bottom row in select mode: Split (two sessions; Separate when a split is ticked, [apart]) and Close, as the tab overview's Split and Delete. */
@Composable
private fun SelectButtons(canSplit: Boolean, apart: Boolean, any: Boolean, onSplit: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.TextButton(onClick = onSplit, enabled = canSplit, modifier = Modifier.weight(1f)) {
            Icon(painterResource(R.drawable.outline_split_screen_black_24), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(if (apart) R.string.split_separate_action else R.string.split_action), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
        androidx.compose.material3.TextButton(onClick = onClose, enabled = any, modifier = Modifier.weight(1f)) {
            Icon(Sym.Close, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.close), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun topPadOf(): Dp = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
private fun bottomPadOf(): Dp = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/**
 * The zoom between the screen and its card, as the tab overview's (2026-12-08). [rects]: where each card's picture is
 * on screen (by [keyOf]); [opening]: the place whose card is growing into the screen; [behind]: the overview's
 * opacity (it fades once the picture fills the screen, so the bars show around it); [entered]: the opening zoom is over.
 */
private class ZoomState(entering: Boolean, val off: Boolean = false) {
    val rects = HashMap<Long, androidx.compose.ui.geometry.Rect>()
    var opening by mutableStateOf<Holder?>(null)
    var entered by mutableStateOf(false)
    val animated = !off && android.animation.ValueAnimator.areAnimatorsEnabled()
    // with an opening zoom the overview stays hidden until the screen's picture covers the page (the screen shows
    // through meanwhile), so the overview never flashes up for a frame before the zoom starts
    val behind = Animatable(if (animated && entering) 0f else 1f)

    /** A place in a box (null is the start screen, so it can't be the box itself). */
    class Holder(val place: SshConnection?)

    /** Starts the zoom of [c]'s card into the screen; false when it can't (no picture, card not on screen, no animations). */
    fun open(c: SshConnection?): Boolean {
        if (!animated || opening != null || !entered) return false
        val r = rects[keyOf(c)] ?: return false
        if (r.isEmpty || pictureOf(c) == null) return false
        opening = Holder(c)
        return true
    }
}

/** The picture of [c]'s screen (null: the start screen's), as its card shows it. */
private fun pictureOf(c: SshConnection?): android.graphics.Bitmap? = if (c == null) SshSessions.startPicture.value else SshSessions.pictures[c.id]

/** The page area between the bars, in the overview's pixels. */
private fun pageRect(size: androidx.compose.ui.unit.IntSize, top: Int, bottom: Int) =
    androidx.compose.ui.geometry.Rect(0f, top.toFloat(), size.width.toFloat(), (size.height - bottom).toFloat().coerceAtLeast(top + 1f))

/** The screen shrinking into the current card as the overview opens; takes every touch while it runs. */
@Composable
private fun EnterZoom(zoom: ZoomState, current: SshConnection?, front: Long?, top: Int, bottom: Int, withX: Boolean) {
    if (zoom.entered) return
    val picture = remember { pictureOf(current) }
    if (!zoom.animated || picture == null) { LaunchedEffect(Unit) { zoom.behind.snapTo(1f); zoom.entered = true }; return }
    val progress = remember { Animatable(0f) }
    var card by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    LaunchedEffect(Unit) {
        // the card's place is known after the first layout (the carousel brings the current card to the middle first)
        var frames = 0
        while (zoom.rects[keyOf(current)].let { it == null || it.isEmpty } && frames++ < 30) androidx.compose.runtime.withFrameNanos { }
        val target = zoom.rects[keyOf(current)]
        if (target == null || target.isEmpty) { zoom.behind.snapTo(1f); zoom.entered = true; return@LaunchedEffect }
        card = target
        // the picture covers the whole page now, so the overview can be there at once and shows around it as it shrinks
        zoom.behind.snapTo(1f)
        progress.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        zoom.entered = true
    }
    ZoomLayer { size ->
        val page = pageRect(size, top, bottom)
        val p = progress.value
        // until the card's place is known the picture covers the page, so nothing jumps
        val r = androidx.compose.ui.geometry.lerp(page, card ?: page, if (card == null) 0f else p)
        ZoomCard(current, current?.id == front, picture, r, p, withX)
    }
}

/** A tapped card (or Back's current one) growing into the screen; then the place is brought to the front and the overview fades. */
@Composable
private fun OpenZoom(zoom: ZoomState, front: Long?, top: Int, bottom: Int, withX: (SshConnection?) -> Boolean, onPick: (SshConnection?) -> Unit, onDismiss: () -> Unit) {
    val open = zoom.opening ?: return
    val c = open.place
    val picture = remember(open) { pictureOf(c) }
    val from = remember(open) { zoom.rects[keyOf(c)] }
    val progress = remember(open) { Animatable(0f) }
    val fade = remember(open) { Animatable(1f) }
    LaunchedEffect(open) {
        progress.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        onPick(c)
        zoom.behind.animateTo(0f, androidx.compose.animation.core.tween(140))
        // a moment for the screen below to draw, then the picture fades into it (as the tab overview's) instead of vanishing
        delay(60)
        fade.animateTo(0f, androidx.compose.animation.core.tween(180))
        onDismiss()
    }
    if (picture == null || from == null) return
    ZoomLayer { size ->
        val r = androidx.compose.ui.geometry.lerp(from, pageRect(size, top, bottom), progress.value)
        ZoomCard(c, c?.id == front, picture, r, 1f - progress.value, withX(c), fade.value)
    }
}

/** A full-size layer over the overview for a zoom: takes every touch, and gives its size to [content]. */
@Composable
private fun ZoomLayer(content: @Composable (androidx.compose.ui.unit.IntSize) -> Unit) {
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        if (size != androidx.compose.ui.unit.IntSize.Zero) content(size)
    }
}

/** [c]'s card on its way between the screen ([cardness] 0, the picture at [r]) and the overview (1, exactly the card). */
@Composable
private fun ZoomCard(c: SshConnection?, current: Boolean, picture: android.graphics.Bitmap, r: androidx.compose.ui.geometry.Rect, cardness: Float, withX: Boolean, alpha: Float = 1f) {
    val density = LocalDensity.current
    with(density) {
        Card(
            c, current,
            Modifier.offset { androidx.compose.ui.unit.IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                .width(r.width.toDp()).height(r.height.toDp() + CARD_STRIP)
                .graphicsLayer { this.alpha = alpha },
            pictureAspect = null, onClose = if (withX) ({}) else null, cardness = cardness, shownPicture = picture,
        )
    }
}

/** The cards in columns (the grid): pinch for bigger or smaller cards. */
@Composable
private fun CardGrid(
    places: List<SshConnection?>, front: Long?, atBottom: Boolean, closable: (SshConnection?) -> Boolean,
    onPick: (SshConnection?) -> Unit, onClose: (SshConnection?) -> Unit, zoomState: ZoomState, wide: Float?,
) {
    val context = LocalContext.current
    var zoom by remember { mutableIntStateOf(MainSettings.sshZoom.value.coerceIn(TabOverviewSizes.ZOOM_MIN, TabOverviewSizes.ZOOM_MAX)) }
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var scale = 1f
                var pinching = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.count { it.pressed }
                    if (pressed == 0) break
                    if (pressed >= 2) { pinching = true; scale *= event.calculateZoom() }
                    if (pinching) event.changes.forEach { it.consume() }
                }
                if (pinching) {
                    val next = TabOverviewSizes.pinched(zoom, scale)
                    if (next != zoom) {
                        zoom = next
                        MainSettings.edit(context) { set(MainSettings.sshZoom, next) }
                    }
                }
            }
        },
    ) {
        val columns = TabOverviewSizes.cardColumns(maxWidth.value, tablet, zoom)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            reverseLayout = atBottom,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, if (atBottom) Alignment.Bottom else Alignment.Top),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(places, key = { keyOf(it) }) { c ->
                Card(
                    c, c?.id == front,
                    // swipe a card aside to close it, as in the tab overview ("Swipe delete"); the others glide into
                    // the gap (as the tab overview's, 2026-12-12)
                    Modifier.animateItem(fadeInSpec = CARD_FADE_IN, placementSpec = CARD_GLIDE, fadeOutSpec = CARD_FADE_OUT).fillMaxWidth().then(if (closable(c)) Modifier.swipeToClose(keyOf(c)) { onClose(c) } else Modifier).pickOrTick(c, onPick),
                    // on a wide screen the picture in the page's own shape (as the tab overview's cards)
                    pictureAspect = wide ?: 0.85f, onClose = if (closable(c)) ({ onClose(c) }) else null,
                    onPictureAt = { zoomState.rects[keyOf(c)] = it },
                )
            }
        }
    }
}

/** The list (icon, name and address) and the simple list (name only) as rows; on a wide screen in columns. */
@Composable
private fun Rows(
    places: List<SshConnection?>, front: Long?, atBottom: Boolean, simple: Boolean, closable: (SshConnection?) -> Boolean,
    onPick: (SshConnection?) -> Unit, onClose: (SshConnection?) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = TabOverviewSizes.rowColumns(maxWidth.value)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            reverseLayout = atBottom,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, if (atBottom) Alignment.Bottom else Alignment.Top),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(places, key = { keyOf(it) }) { c ->
                val swipe = Modifier.animateItem(fadeInSpec = CARD_FADE_IN, placementSpec = CARD_GLIDE, fadeOutSpec = CARD_FADE_OUT)
                    .then(if (closable(c)) Modifier.swipeToClose(keyOf(c)) { onClose(c) } else Modifier)
                if (c == null) StartRow(front == null, simple, swipe.pickOrTick(null, onPick), if (closable(null)) ({ onClose(null) }) else null)
                else SessionRow(c, c.id == front, simple, swipe.pickOrTick(c, onPick), { onClose(c) })
            }
        }
    }
}

/** The start screen's row in the list layouts: the start page's house sign, its name, and X when it can be closed. */
@Composable
private fun StartRow(current: Boolean, simple: Boolean, modifier: Modifier, onClose: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val accent = accent()
    Surface(
        shape = RoundedCornerShape(12.dp), color = scheme.surfaceContainer,
        border = BorderStroke(if (current) 2.5.dp else 1.dp, if (current) accent else scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(if (simple) 48.dp else 68.dp).halo(current, accent, 12.dp).then(modifier),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (simple) 28.dp else 36.dp).background(scheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Sym.Home, null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(if (simple) 16.dp else 20.dp))
            }
            Text(
                stringResource(R.string.ssh_new_session), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            if (onClose != null) IconButton(onClick = onClose) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
        }
    }
}

/** Whether [c]'s card is a split of two sessions (it then has a button to take them apart). */
@Composable
private fun inSplit(c: SshConnection?): Boolean {
    val pairs by ch.opumlabs.opumbrowser.ssh.SshSessions.splits.collectAsState()
    return c != null && pairs.any { it.has(c.id) }
}

/** A row of the list layouts, as the tab overview's: the server's colour as the icon, its name (and address), X. */
@Composable
private fun SessionRow(c: SshConnection, current: Boolean, simple: Boolean, modifier: Modifier, onClose: () -> Unit) {
    val choice = LocalChoice.current
    val scheme = MaterialTheme.colorScheme
    val state by c.state.collectAsState()
    val accent = accent()
    val rowHeight = if (simple) 48.dp else 68.dp
    Surface(
        shape = RoundedCornerShape(12.dp), color = scheme.surfaceContainer,
        border = BorderStroke(if (current) 2.5.dp else 1.dp, if (current) accent else scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(rowHeight).halo(current, accent, 12.dp).then(modifier),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // the server's icon as on the start screen, else the terminal sign on its colour
            val iconKey = shownIcon(c)
            val iconRes = ch.opumlabs.opumbrowser.ssh.ServerIcon.drawable(iconKey)
            if (iconRes != 0) {
                ch.opumlabs.opumbrowser.start.TileBadge.Icon(
                    iconRes, ch.opumlabs.opumbrowser.ssh.ServerIcon.isLogo(iconKey), c.host.color, false,
                    Modifier.size(if (simple) 28.dp else 36.dp),
                )
            } else Box(
                Modifier.size(if (simple) 28.dp else 36.dp).background(serverColour(c), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(SshIcons.Terminal, null, tint = Color.White, modifier = Modifier.size(if (simple) 16.dp else 20.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(LocalTitle.current(c), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                if (!simple) Text(
                    if (state == SshConnection.State.CLOSED) stringResource(R.string.ssh_closed) else c.host.target.label(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
            if (choice.selecting) SelectTick(c.id in choice.chosen, Modifier.padding(12.dp))
            else {
                if (inSplit(c)) IconButton(onClick = { ch.opumlabs.opumbrowser.ssh.SshSessions.unsplit(c.id) }) {
                    Icon(painterResource(R.drawable.outline_split_screen_black_24), contentDescription = stringResource(R.string.split_separate), modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onClose) { Icon(Sym.Close, contentDescription = stringResource(R.string.ssh_close_session)) }
            }
        }
    }
}

/** The carousel's sessions as last drawn (their keys), and after a close each one's old place from the card then in focus. */
private class CarouselMove(var order: List<Long>) {
    var from: Map<Long, Int> = emptyMap()
    var progress by mutableStateOf(Animatable(0f))
    var round by mutableIntStateOf(0)
}

/**
 * The stack ([vertical]: cards stacked up and down) and the carousel (cover flow), as the tab overview's: one card in
 * focus in the middle, the others smaller and tucked under it, following the swipe. Tap a side card to bring it to the
 * middle, tap the middle one to open it; throw a card across (sideways in the stack, up in the carousel) to close it.
 */
@Composable
private fun Carousel(
    places: List<SshConnection?>, front: Long?, vertical: Boolean, closable: (SshConnection?) -> Boolean,
    onPick: (SshConnection?) -> Unit, onClose: (SshConnection?) -> Unit, zoomState: ZoomState, wide: Float?,
) {
    val choice = LocalChoice.current
    val start = places.indexOfFirst { it?.id == front }.coerceAtLeast(0)
    val count by rememberUpdatedState(places.size)
    val pager = rememberPagerState(initialPage = start) { count }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // a session closed: the others slide from where they were instead of jumping (as the tab overview's, 2026-12-12);
    // read here, before the pager measures the new list, its current page is still the one the cards were around
    val move = remember { CarouselMove(places.map { keyOf(it) }) }
    val keys = places.map { keyOf(it) }
    if (move.order != keys) {
        val old = move.order
        if (abs(old.size - keys.size) in 1..3 && (keys.all { it in old } || old.all { it in keys })) {
            val focus = pager.currentPage
            move.from = old.withIndex().associate { (i, k) -> k to i - focus }
            // a new one on purpose: it has to stand at 1 in this very frame (a snap in the effect comes a frame late)
            @android.annotation.SuppressLint("RememberInComposition")
            move.progress = Animatable(1f)
            move.round++
        }
        move.order = keys
    }
    LaunchedEffect(move.round) {
        move.progress.animateTo(0f, androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // the tab overview's card shapes: squarer in the stack, tall in the carousel; on a wide screen (a phone on its
        // side) the picture in the page's own shape with the title strip under it, so the screen's picture fills it
        val aspect = wide ?: if (vertical) 0.78f else 0.62f
        val stripRoom = if (wide != null) CARD_STRIP else 0.dp
        val cardWidth = if (vertical) minOf(maxWidth * 0.88f, (maxHeight * 0.66f - stripRoom) * aspect, if (wide != null) 720.dp else 480.dp)
            else minOf(maxWidth * 0.62f, (maxHeight * 0.72f - stripRoom) * aspect, if (wide != null) 640.dp else 340.dp)
        val cardHeight = if (wide != null) cardWidth / aspect + CARD_STRIP
            else if (vertical) cardWidth / aspect else minOf(cardWidth / 0.46f, maxHeight * 0.86f)
        // one page of the pager, along its axis
        val slot = with(density) { (if (vertical) cardHeight else cardWidth).toPx() * 0.62f }
        val item: @Composable (Int) -> Unit = item@{ page ->
            if (page !in places.indices) return@item
            val c = places[page]
            val swipe = remember(keyOf(c)) { Animatable(0f) }
            val distance = { page - pager.currentPage - pager.currentPageOffsetFraction }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val gesture = if (!closable(c)) Modifier else Modifier.pointerInput(keyOf(c), vertical) {
                    val span = (if (vertical) size.width else size.height).toFloat()
                    val onEnd: () -> Unit = {
                        val moved = swipe.value
                        scope.launch {
                            if (abs(moved) > span * 0.35f) {
                                swipe.animateTo((if (moved < 0f) -1f else 1f) * span * 1.3f)
                                onClose(c)
                                delay(400)
                            }
                            swipe.animateTo(0f)
                        }
                    }
                    if (vertical) {
                        detectHorizontalDragGestures(onDragEnd = onEnd, onDragCancel = onEnd) { change, amount ->
                            change.consume(); scope.launch { swipe.snapTo(swipe.value + amount) }
                        }
                    } else {
                        // up only: a card is thrown off the top
                        detectVerticalDragGestures(onDragEnd = onEnd, onDragCancel = onEnd) { change, amount ->
                            change.consume(); scope.launch { swipe.snapTo((swipe.value + amount).coerceAtMost(0f)) }
                        }
                    }
                }
                val tap = Modifier.pointerInput(keyOf(c), page) {
                    detectTapGestures(
                        onLongPress = {
                            if (c != null) {
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                if (!choice.selecting) { choice.selecting = true; choice.chosen.clear() }
                                choice.toggle(c.id)
                            }
                        },
                    ) {
                        // a side card comes to the middle and opens there in one tap; in select mode its tick changes at
                        // once (as the tab overview's, owner 2026-12-12; before, the first tap only brought it over)
                        when {
                            choice.selecting -> {
                                if (c != null) choice.toggle(c.id)
                                if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page) }
                            }
                            page == pager.currentPage -> onPick(c)
                            else -> scope.launch { pager.animateScrollToPage(page); onPick(c) }
                        }
                    }
                }
                val transform = Modifier.graphicsLayer {
                    // while sliding after a close: how many places the card moved, shown that far back (1 → 0)
                    val left = move.progress.value
                    val was = if (left > 0f) move.from[keyOf(c)] else null
                    val moved = if (was != null) (was - (page - pager.currentPage)) * left else 0f
                    val d = distance() + moved
                    val far = abs(d)
                    if (vertical) {
                        translationY = -d * size.height * 0.32f + moved * slot
                        val scale = (1f - 0.08f * far).coerceAtLeast(0.6f)
                        scaleX = scale; scaleY = scale
                        translationX = swipe.value
                        alpha = (1f - abs(swipe.value) / size.width).coerceIn(0f, 1f) * (if (far > 3.5f) 0f else 1f)
                    } else {
                        translationX = -d * size.width * 0.08f + moved * slot
                        val scale = (1f - 0.16f * far).coerceAtLeast(0.55f)
                        scaleX = scale; scaleY = scale
                        rotationY = (-d * 32f).coerceIn(-55f, 55f)
                        cameraDistance = 12f * density.density
                        translationY = swipe.value
                        alpha = (1f - abs(swipe.value) / size.height).coerceIn(0f, 1f) * (if (far > 2.5f) 0f else 1f)
                    }
                }
                Card(
                    c, c?.id == front,
                    Modifier.width(cardWidth).height(cardHeight).then(transform).then(gesture).then(tap)
                        .semantics { onClick { onPick(c); true } },
                    pictureAspect = null,
                    onClose = if (closable(c)) ({ onClose(c) }) else null,
                    // only the card in the middle zooms (the others are turned and shrunk)
                    onPictureAt = { r -> if (page == pager.currentPage && abs(pager.currentPageOffsetFraction) < 0.01f) zoomState.rects[keyOf(c)] = r else zoomState.rects.remove(keyOf(c)) },
                )
            }
        }
        val fling = PagerDefaults.flingBehavior(
            state = pager, pagerSnapDistance = PagerSnapDistance.atMost(50),
            decayAnimationSpec = remember { androidx.compose.animation.core.exponentialDecay(frictionMultiplier = 0.4f) },
        )
        // the stacking order only changes where the middle passes half a card (the distances to the cards swap order at
        // whole and half places), so the cards recompose there and not on every scroll frame
        val stackAt by remember(pager) {
            androidx.compose.runtime.derivedStateOf { kotlin.math.floor((pager.currentPage + pager.currentPageOffsetFraction) * 2f) / 2f + 0.25f }
        }
        if (vertical) {
            VerticalPager(
                state = pager, modifier = Modifier.fillMaxSize(), flingBehavior = fling, pageSize = PageSize.Fixed(cardHeight * 0.62f),
                contentPadding = PaddingValues(vertical = (maxHeight - cardHeight * 0.62f) / 2), beyondViewportPageCount = 4,
                key = { index -> if (index in places.indices) keyOf(places[index]) else (-2L - index) },
            ) { page ->
                Box(Modifier.zIndex(-abs(page - stackAt)).requiredHeight(cardHeight), contentAlignment = Alignment.Center) { item(page) }
            }
        } else {
            HorizontalPager(
                state = pager, modifier = Modifier.fillMaxSize(), flingBehavior = fling, pageSize = PageSize.Fixed(cardWidth * 0.62f),
                contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth * 0.62f) / 2), beyondViewportPageCount = 3,
                key = { index -> if (index in places.indices) keyOf(places[index]) else (-2L - index) },
            ) { page ->
                Box(Modifier.zIndex(-abs(page - stackAt)).requiredWidth(cardWidth), contentAlignment = Alignment.Center) { item(page) }
            }
        }
    }
}

/**
 * The header row, as the tab overview's: back, then the view type, close all and ⋮ (the tab overview's own outline
 * colour, background picture, "Tabs start" and swipe delete: the same settings, so both overviews follow them).
 */
@Composable
private fun Header(
    canCloseAll: Boolean, layout: Int, onLayout: (Int) -> Unit, onBack: () -> Unit, onCloseAll: () -> Unit,
    startPos: Int, onStartPos: (Int) -> Unit, onOutline: () -> Unit, onSearch: () -> Unit, onMini: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
        Box(Modifier.weight(1f))
        LayoutButton(layout, onLayout)
        SearchButton(onSearch)
        IconButton(onClick = onCloseAll, enabled = canCloseAll) { Icon(Sym.Delete, contentDescription = stringResource(R.string.delete_all_tab)) }
        MoreButton(startPos, onStartPos, onOutline, onMini, inRail = false)
    }
}

@Composable
private fun SearchButton(onSearch: () -> Unit) =
    IconButton(onClick = onSearch) { Icon(Sym.Search, contentDescription = stringResource(R.string.search_action)) }

/**
 * The side rail on a phone held sideways, as the tab overview's (2026-12-08): the header's buttons, the "SSH" switch
 * and the Add server / New session buttons in a narrow column beside the cards, so the cards keep the height.
 */
@Composable
private fun SideRail(
    canCloseAll: Boolean, layout: Int, onLayout: (Int) -> Unit, onBack: () -> Unit, onCloseAll: () -> Unit,
    startPos: Int, onStartPos: (Int) -> Unit, onOutline: () -> Unit,
    count: Int, onWeb: () -> Unit, onWorkspaces: () -> Unit, onNewServer: () -> Unit, onNew: () -> Unit,
    onSearch: () -> Unit, onMini: () -> Unit,
    sessions: List<SshConnection>, canSplit: Boolean, apart: Boolean, onSplit: () -> Unit, onCloseTicked: () -> Unit,
) {
    val choice = LocalChoice.current
    // the top part scrolls when the screen is very short; Add server / New session keep their place at the bottom
    Column(Modifier.width(140.dp).fillMaxHeight().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (choice.selecting) {
                IconButton(onClick = { choice.end() }) { Icon(Sym.Close, contentDescription = stringResource(R.string.close)) }
                Text(
                    ch.opumlabs.opumbrowser.main.TextFormat.countLabel(choice.chosen.size, sessions.size),
                    style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.all), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.material3.Checkbox(
                        checked = sessions.isNotEmpty() && choice.chosen.size == sessions.size,
                        onCheckedChange = { all -> choice.chosen.clear(); if (all) choice.chosen.addAll(sessions.map { it.id }) },
                    )
                }
            } else {
                Row {
                    IconButton(onClick = onBack) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                    MoreButton(startPos, onStartPos, onOutline, onMini, inRail = true)
                }
                Row {
                    LayoutButton(layout, onLayout)
                    SearchButton(onSearch)
                }
                IconButton(onClick = onCloseAll, enabled = canCloseAll) { Icon(Sym.Delete, contentDescription = stringResource(R.string.delete_all_tab)) }
                SpaceRow(count, onWeb, onWorkspaces, inRail = true)
            }
        }
        // the rail is narrow: icons, with the names for TalkBack
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            if (choice.selecting) {
                IconButton(onClick = onSplit, enabled = canSplit) {
                    Icon(painterResource(R.drawable.outline_split_screen_black_24), contentDescription = stringResource(if (apart) R.string.split_separate_action else R.string.split_action))
                }
                IconButton(onClick = onCloseTicked, enabled = choice.chosen.isNotEmpty()) {
                    Icon(Sym.Close, contentDescription = stringResource(R.string.close))
                }
            } else {
                androidx.compose.material3.OutlinedIconButton(onClick = onNewServer) {
                    Icon(SshIcons.Terminal, contentDescription = stringResource(R.string.ssh_add_host))
                }
                androidx.compose.material3.FilledIconButton(onClick = onNew) {
                    Icon(Sym.Add, contentDescription = stringResource(R.string.ssh_new_session))
                }
            }
        }
    }
}

/** The view type button, as the tab overview's: the icon shows the current one. */
@Composable
private fun LayoutButton(layout: Int, onLayout: (Int) -> Unit) {
    var layoutMenu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { layoutMenu = true }) {
            Icon(painterResource(TAB_LAYOUTS.first { it.first == layout }.third), contentDescription = stringResource(R.string.type))
        }
        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = layoutMenu, onDismiss = { layoutMenu = false }) {
            for ((value, label, icon) in TAB_LAYOUTS) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(icon) },
                    onClick = { layoutMenu = false; onLayout(value) },
                    trailingIcon = { if (layout == value) Icon(Sym.Check, contentDescription = null) },
                )
            }
        }
    }
}

/**
 * ⋮ of the header: the tab overview's outline colour, background picture, "Tabs start" and swipe delete; [inRail]:
 * in the side rail also "Tab overview controls on the right", as the tab overview offers it only there.
 */
@Composable
private fun MoreButton(startPos: Int, onStartPos: (Int) -> Unit, onOutline: () -> Unit, onMini: () -> Unit, inRail: Boolean) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var posMenu by remember { mutableStateOf(false) }
    val tabPicture by ZoneSettings.tabPicture.flow.collectAsState()
    val swipeDelete by ZoneSettings.swipeDelete.flow.collectAsState()
    Box {
        IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.outline_color)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_palette_black_24) },
                onClick = {
                    menu = false
                    (context as? android.app.Activity)?.let { activity ->
                        ch.opumlabs.opumbrowser.dialog.DialogEditIcon(activity, 6, object : ch.opumlabs.opumbrowser.dialog.DialogEditorText.EditorSetListener {
                            override fun onApply(color: Int, label: String?) = onOutline()
                        }).setOnDismissListener { onOutline() }
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mini_mode)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_center_focus_weak_black_24) },
                onClick = { menu = false; onMini() },
                trailingIcon = { if (ZoneSettings.tabMiniMode.value) Icon(Sym.Check, contentDescription = null) },
            )
            if (inRail) {
                val railRight by ZoneSettings.tabRailRight.flow.collectAsState()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.tab_rail_right)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_tab_move_black_24) },
                    onClick = { menu = false; ZoneSettings.edit(context) { set(ZoneSettings.tabRailRight, !ZoneSettings.tabRailRight.value) } },
                    trailingIcon = { if (railRight) Icon(Sym.Check, contentDescription = null) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tab_picture)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_wallpaper_black_24) },
                onClick = { menu = false; ZoneSettings.edit(context) { set(ZoneSettings.tabPicture, !ZoneSettings.tabPicture.value) } },
                trailingIcon = { if (tabPicture) Icon(Sym.Check, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tab_current_pos)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_tab_move_black_24) },
                onClick = { menu = false; posMenu = true },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.swipe_delete)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_swipe_down_black_24) },
                onClick = {
                    menu = false
                    // as the tab overview's switch: the setting and its old preference together
                    val value = !ZoneSettings.swipeDelete.value
                    ZoneSettings.editLocal { set(ZoneSettings.swipeDelete, value) }
                    ch.opumlabs.opumbrowser.pref.PrefSet.putBool(15, context, "mSwipeDelete", value)
                },
                trailingIcon = { if (swipeDelete) Icon(Sym.Check, contentDescription = null) },
            )
        }
        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = posMenu, onDismiss = { posMenu = false }) {
            for ((value, label) in listOf(0 to R.string.pos_like_address, 1 to R.string.at_top, 2 to R.string.at_bottom)) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) }, onClick = { posMenu = false; onStartPos(value) },
                    trailingIcon = { if (startPos == value) Icon(Sym.Check, contentDescription = null) },
                )
            }
        }
    }
}

/**
 * "SSH" with the count on a row of its own, as the tab overview's Tabs | Incognito switch (SSH has no incognito, so it
 * is the one button): a tap opens the workspace menu, where Web and the workspaces lead back to the browser.
 */
@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
private fun SpaceRow(count: Int, onWeb: () -> Unit, onWorkspaces: () -> Unit, inRail: Boolean = false) {
    var menu by remember { mutableStateOf(false) }
    ch.opumlabs.opumbrowser.ui.components.CapFontScale {
        Box(Modifier.fillMaxWidth().padding(horizontal = if (inRail) 0.dp else 12.dp, vertical = 4.dp)) {
            // the browser overview's Material 3 Expressive button (2026-12-10): filled, its corners squish when pressed
            // and spring back (the one button has no neighbour to widen into)
            val round = androidx.compose.foundation.shape.CircleShape
            androidx.compose.material3.ToggleButton(
                checked = true, onCheckedChange = { menu = true },
                modifier = Modifier.fillMaxWidth(),
                shapes = androidx.compose.material3.ToggleButtonShapes(round, androidx.compose.material3.ToggleButtonDefaults.pressedShape, round),
            ) {
                Icon(SshIcons.Terminal, contentDescription = null, modifier = Modifier.size(18.dp).padding(end = 4.dp))
                Text("${stringResource(R.string.ssh_title)} $count", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                Icon(Sym.ArrowDropDown, contentDescription = null)
            }
            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.ssh_web)) }, leadingIcon = { Icon(SshIcons.Web, null) }, onClick = { menu = false; onWeb() })
                DropdownMenuItem(text = { Text(stringResource(R.string.workspaces)) }, leadingIcon = { Icon(painterResource(ch.opumlabs.opumbrowser.main.ImageUtil.iconResFor(74, 0)), null) }, onClick = { menu = false; onWorkspaces() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ssh_title)) }, leadingIcon = { Icon(SshIcons.Terminal, null) },
                    trailingIcon = { Icon(Sym.Check, null) }, onClick = { menu = false },
                )
            }
        }
    }
}

/** The app's highlight colour (the current card's outline and glow), as the tab overview's. */
private fun accent(): Color = Color(PrefEditor.gridArgb or (0xFF shl 24))

/** A place's key in the lists: the session's id, or the start screen's own. */
private fun keyOf(c: SshConnection?): Long = c?.id ?: ch.opumlabs.opumbrowser.ssh.SshHistory.START

/** The server's colour (blue when none was picked). */
/** The icon [c]'s server shows ([ch.opumlabs.opumbrowser.ssh.ServerIcon]), read again when servers change (a system found). */
@Composable
private fun shownIcon(c: SshConnection): String? {
    val context = androidx.compose.ui.platform.LocalContext.current
    val saved by ch.opumlabs.opumbrowser.ssh.DbSsh.version.collectAsState()
    val icon by androidx.compose.runtime.produceState(ch.opumlabs.opumbrowser.ssh.ServerIcon.shown(c.host), c.host.id, saved) {
        val now = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ch.opumlabs.opumbrowser.ssh.DbSsh.host(context, c.host.id) }
        value = ch.opumlabs.opumbrowser.ssh.ServerIcon.shown(now ?: c.host)
    }
    return icon
}

private fun serverColour(c: SshConnection): Color = if (c.host.color != 0) Color(c.host.color or (0xFF shl 24)) else Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false))

/**
 * A session's card, as the tab overview's: its screen's picture with a small X on it, then a strip with the server's
 * colour, name and address; the current one outlined and glowing in the app's highlight colour. [pictureAspect]: the
 * picture's shape in a grid; null fills the card's given height (stack, carousel). [c] null: the start screen's card
 * (its picture, the house sign, its name); [onClose] null: no X. [cardness] below 1: on its way to or from the screen in
 * a zoom (square corners and no outline at 0, the strip and the X fading in near 1), [shownPicture] the zoom's picture;
 * [onPictureAt] gets where the picture is on screen (for the zoom).
 */
@Composable
private fun Card(
    c: SshConnection?, current: Boolean, modifier: Modifier, pictureAspect: Float?, onClose: (() -> Unit)?,
    cardness: Float = 1f, shownPicture: android.graphics.Bitmap? = null, onPictureAt: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val picture = shownPicture ?: pictureOf(c)
    val k = cardness.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(14.dp * k)
    val accent = accent()
    Column(
        modifier.then(if (k >= 1f) Modifier.halo(current, accent, 14.dp) else Modifier).clip(shape)
            .border(if (current) BorderStroke(2.5.dp * k, accent) else BorderStroke(1.dp * k, scheme.outlineVariant), shape)
            .background(scheme.surfaceContainer.copy(alpha = (k / 0.3f).coerceIn(0f, 1f))),
    ) {
        val pictureBox = if (pictureAspect != null) Modifier.fillMaxWidth().aspectRatio(pictureAspect) else Modifier.fillMaxWidth().weight(1f)
        Box(
            pictureBox.background(scheme.surface)
                .then(if (onPictureAt != null) Modifier.onGloballyPositioned { onPictureAt(it.boundsInRoot()) } else Modifier),
        ) {
            if (picture != null) {
                val image = remember(picture) { picture.asImageBitmap() }
                Image(
                    image, null, contentScale = ContentScale.Crop, alignment = Alignment.TopStart,
                    modifier = Modifier.fillMaxSize(),
                )
                // the start screen's card: the start page's house over its picture, as the tab overview's start page card
                if (c == null) StartMark(Modifier.align(Alignment.Center), k)
            } else {
                Icon(if (c == null) Sym.Home else SshIcons.Terminal, null, tint = scheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
            // select mode: the tick in the corner instead of the close button
            val choice = LocalChoice.current
            if (choice.selecting && c != null && k >= 1f) SelectTick(c.id in choice.chosen, Modifier.align(Alignment.TopStart).padding(8.dp))
            // a small close button on the picture, as on the tab overview's cards
            val closeLabel = stringResource(if (c == null) R.string.close else R.string.ssh_close_session)
            // left of it on a split: take the two sessions apart
            val separateLabel = stringResource(R.string.split_separate)
            if (c != null && inSplit(c) && !choice.selecting) Box(
                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 40.dp).size(26.dp)
                    .graphicsLayer { alpha = ((k - 0.7f) / 0.3f).coerceIn(0f, 1f) }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)).clickable { ch.opumlabs.opumbrowser.ssh.SshSessions.unsplit(c.id) }
                    .semantics { contentDescription = separateLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.outline_split_screen_black_24), null, tint = Color.White, modifier = Modifier.size(16.dp)) }
            if (onClose != null && !choice.selecting) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp)
                    .graphicsLayer { alpha = ((k - 0.7f) / 0.3f).coerceIn(0f, 1f) }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClose).semantics { contentDescription = closeLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Row(
            Modifier.fillMaxWidth().height(CARD_STRIP).graphicsLayer { alpha = (k / 0.3f).coerceIn(0f, 1f) }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (c == null) {
                Icon(Sym.Home, null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    stringResource(R.string.ssh_new_session), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                return@Row
            }
            val state by c.state.collectAsState()
            val iconKey = shownIcon(c)
            val iconRes = ch.opumlabs.opumbrowser.ssh.ServerIcon.drawable(iconKey)
            if (iconRes != 0) {
                ch.opumlabs.opumbrowser.start.TileBadge.Icon(
                    iconRes, ch.opumlabs.opumbrowser.ssh.ServerIcon.isLogo(iconKey), c.host.color, false, Modifier.size(22.dp),
                )
            } else {
                WorkspaceDot(c.host.color, 10.dp)
            }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(LocalTitle.current(c), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (state == SshConnection.State.CLOSED) stringResource(R.string.ssh_closed) else c.host.target.label(),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
