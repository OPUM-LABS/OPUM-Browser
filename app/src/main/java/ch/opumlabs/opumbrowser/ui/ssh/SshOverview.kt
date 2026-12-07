package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.DropdownMenu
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

/** Height of the title strip under a card's picture (as the tab overview's). */
private val CARD_STRIP = 46.dp

/** The tab overview's view types (`ZoneSettings.tabListType`, shared with the browser): grid, list, simple, stack, carousel. */
private const val GRID = 0
private const val SIMPLE = 2
private const val STACK = 3
private const val CAROUSEL = 4

/**
 * The session overview of SSH mode (2026-12-06), opened from the tab-count button like the browser's tab overview and
 * laid out the same way: its view type (grid, list, simple, stack, carousel; the browser's own setting, so both change
 * together) is picked with the header's button. A card per session (a picture of its screen taken when it was left,
 * the server's colour, name and address, an X), the current one outlined; the header at the top and the cards starting
 * where the tab overview's start (its "Tabs start" setting); pinch the grid for bigger or smaller cards (kept). The header has the workspace menu
 * with Web and Workspaces (the way back to the browser), Close all and a + for the start screen.
 *
 * The start screen has its own card while it is open (2026-12-07), as the browser's start page is a tab in its overview
 * and as the tab bar shows it: so the overview is never empty. A place is a session, or null for the start screen.
 */
@Composable
fun SshOverview(
    sessions: List<SshConnection>,
    front: Long?,
    atBottom: Boolean,
    topPad: Dp,
    bottomPad: Dp,
    onPick: (SshConnection?) -> Unit,
    onClose: (SshConnection?) -> Unit,
    onNew: () -> Unit,
    onCloseAll: () -> Unit,
    onWeb: () -> Unit,
    onWorkspaces: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val layoutNow by ZoneSettings.tabListType.flow.collectAsState()
    val layout = layoutNow.coerceIn(0, 4)
    // the tab overview's own ground: black in the dark theme, a light grey otherwise
    val ground = if (AppState.darkUi) Color.Black else Color(0xFFF8F8F8)
    val chooseLayout: (Int) -> Unit = { value -> if (value != layout) ZoneSettings.edit(context) { set(ZoneSettings.tabListType, value) } }
    // the places in the tab bar's order: the sessions, then the start screen while it is open
    val places: List<SshConnection?> = if (front == null) sessions + null else sessions
    // the start screen's card can't be closed while it is the only place (there is nothing to show in its stead)
    val close: (SshConnection?) -> Unit = { if (it != null || sessions.isNotEmpty()) onClose(it) }
    val closable: (SshConnection?) -> Boolean = { it != null || sessions.isNotEmpty() }
    Surface(color = ground, contentColor = scheme.onSurface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
            // the header stays at the top, as the tab overview's, wherever the cards start
            Header(places.size, sessions.isNotEmpty(), layout, chooseLayout, onNew, onCloseAll, onWeb, onWorkspaces)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (layout) {
                    GRID -> CardGrid(places, front, atBottom, closable, onPick, close)
                    STACK, CAROUSEL -> Carousel(places, front, layout == STACK, closable, onPick, close)
                    else -> Rows(places, front, atBottom, layout == SIMPLE, closable, onPick, close)
                }
            }
        }
    }
}

/** The cards in columns (the grid): pinch for bigger or smaller cards. */
@Composable
private fun CardGrid(
    places: List<SshConnection?>, front: Long?, atBottom: Boolean, closable: (SshConnection?) -> Boolean,
    onPick: (SshConnection?) -> Unit, onClose: (SshConnection?) -> Unit,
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
                Card(c, c?.id == front, Modifier.fillMaxWidth().clickable { onPick(c) }, pictureAspect = 0.85f, onClose = if (closable(c)) ({ onClose(c) }) else null)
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
                if (c == null) StartRow(front == null, simple, { onPick(null) }, if (closable(null)) ({ onClose(null) }) else null)
                else SessionRow(c, c.id == front, simple, { onPick(c) }, { onClose(c) })
            }
        }
    }
}

/** The start screen's row in the list layouts: the start page's house sign, its name, and X when it can be closed. */
@Composable
private fun StartRow(current: Boolean, simple: Boolean, onPick: () -> Unit, onClose: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val accent = accent()
    Surface(
        shape = RoundedCornerShape(12.dp), color = scheme.surfaceContainer,
        border = BorderStroke(if (current) 2.5.dp else 1.dp, if (current) accent else scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(if (simple) 48.dp else 68.dp).halo(current, accent, 12.dp).clickable(onClick = onPick),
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

/** A row of the list layouts, as the tab overview's: the server's colour as the icon, its name (and address), X. */
@Composable
private fun SessionRow(c: SshConnection, current: Boolean, simple: Boolean, onPick: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val state by c.state.collectAsState()
    val accent = accent()
    val rowHeight = if (simple) 48.dp else 68.dp
    Surface(
        shape = RoundedCornerShape(12.dp), color = scheme.surfaceContainer,
        border = BorderStroke(if (current) 2.5.dp else 1.dp, if (current) accent else scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().height(rowHeight).halo(current, accent, 12.dp).clickable(onClick = onPick),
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
                Text(c.host.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                if (!simple) Text(
                    if (state == SshConnection.State.CLOSED) stringResource(R.string.ssh_closed) else c.host.target.label(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onClose) { Icon(Sym.Close, contentDescription = stringResource(R.string.ssh_close_session)) }
        }
    }
}

/**
 * The stack ([vertical]: cards stacked up and down) and the carousel (cover flow), as the tab overview's: one card in
 * focus in the middle, the others smaller and tucked under it, following the swipe. Tap a side card to bring it to the
 * middle, tap the middle one to open it; throw a card across (sideways in the stack, up in the carousel) to close it.
 */
@Composable
private fun Carousel(
    places: List<SshConnection?>, front: Long?, vertical: Boolean, closable: (SshConnection?) -> Boolean,
    onPick: (SshConnection?) -> Unit, onClose: (SshConnection?) -> Unit,
) {
    val start = places.indexOfFirst { it?.id == front }.coerceAtLeast(0)
    val count by rememberUpdatedState(places.size)
    val pager = rememberPagerState(initialPage = start) { count }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // the tab overview's card shapes: squarer in the stack, tall in the carousel
        val cardWidth = if (vertical) minOf(maxWidth * 0.88f, maxHeight * 0.66f * 0.78f, 480.dp) else minOf(maxWidth * 0.62f, maxHeight * 0.72f * 0.62f, 340.dp)
        val cardHeight = if (vertical) cardWidth / 0.78f else minOf(cardWidth / 0.46f, maxHeight * 0.86f)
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
                    detectTapGestures { if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page) } else onPick(c) }
                }
                val transform = Modifier.graphicsLayer {
                    val d = distance()
                    val far = abs(d)
                    if (vertical) {
                        translationY = -d * size.height * 0.32f
                        val scale = (1f - 0.08f * far).coerceAtLeast(0.6f)
                        scaleX = scale; scaleY = scale
                        translationX = swipe.value
                        alpha = (1f - abs(swipe.value) / size.width).coerceIn(0f, 1f) * (if (far > 3.5f) 0f else 1f)
                    } else {
                        translationX = -d * size.width * 0.08f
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
                )
            }
        }
        val fling = PagerDefaults.flingBehavior(
            state = pager, pagerSnapDistance = PagerSnapDistance.atMost(50),
            decayAnimationSpec = remember { androidx.compose.animation.core.exponentialDecay(frictionMultiplier = 0.4f) },
        )
        if (vertical) {
            VerticalPager(
                state = pager, modifier = Modifier.fillMaxSize(), flingBehavior = fling, pageSize = PageSize.Fixed(cardHeight * 0.62f),
                contentPadding = PaddingValues(vertical = (maxHeight - cardHeight * 0.62f) / 2), beyondViewportPageCount = 4,
                key = { index -> if (index in places.indices) keyOf(places[index]) else (-2L - index) },
            ) { page ->
                Box(Modifier.zIndex(-abs(page - pager.currentPage - pager.currentPageOffsetFraction)).requiredHeight(cardHeight), contentAlignment = Alignment.Center) { item(page) }
            }
        } else {
            HorizontalPager(
                state = pager, modifier = Modifier.fillMaxSize(), flingBehavior = fling, pageSize = PageSize.Fixed(cardWidth * 0.62f),
                contentPadding = PaddingValues(horizontal = (maxWidth - cardWidth * 0.62f) / 2), beyondViewportPageCount = 3,
                key = { index -> if (index in places.indices) keyOf(places[index]) else (-2L - index) },
            ) { page ->
                Box(Modifier.zIndex(-abs(page - pager.currentPage - pager.currentPageOffsetFraction)).requiredWidth(cardWidth), contentAlignment = Alignment.Center) { item(page) }
            }
        }
    }
}

@Composable
private fun Header(
    count: Int, canCloseAll: Boolean, layout: Int, onLayout: (Int) -> Unit,
    onNew: () -> Unit, onCloseAll: () -> Unit, onWeb: () -> Unit, onWorkspaces: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // the workspace menu, as in the tab overview: SSH is the one in use, Web and the workspaces lead back
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).clickable { menu = true }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SshIcons.Terminal, null, tint = scheme.primary)
                Text(
                    stringResource(R.string.ssh_title) + "  ·  " + count, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Icon(Sym.ArrowDropDown, null)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.ssh_web)) }, leadingIcon = { Icon(SshIcons.Web, null) }, onClick = { menu = false; onWeb() })
                DropdownMenuItem(text = { Text(stringResource(R.string.workspaces)) }, leadingIcon = { Icon(painterResource(ch.opumlabs.opumbrowser.main.ImageUtil.iconResFor(74, 0)), null) }, onClick = { menu = false; onWorkspaces() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ssh_title)) }, leadingIcon = { Icon(SshIcons.Terminal, null) },
                    trailingIcon = { Icon(Sym.Check, null) }, onClick = { menu = false },
                )
            }
        }
        // the view type, as the tab overview's button: the icon shows the current one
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
        if (canCloseAll) {
            val closeAll = stringResource(R.string.delete_all_tab)
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onCloseAll).semantics { contentDescription = closeAll }, contentAlignment = Alignment.Center) {
                Icon(Sym.Delete, null)
            }
        }
        val newLabel = stringResource(R.string.ssh_new_session)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onNew).semantics { contentDescription = newLabel }, contentAlignment = Alignment.Center) {
            Icon(Sym.Add, null)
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

private fun serverColour(c: SshConnection): Color = if (c.host.color != 0) Color(c.host.color or (0xFF shl 24)) else Color(0xFF1E66C8)

/**
 * A session's card, as the tab overview's: its screen's picture with a small X on it, then a strip with the server's
 * colour, name and address; the current one outlined and glowing in the app's highlight colour. [pictureAspect]: the
 * picture's shape in a grid; null fills the card's given height (stack, carousel). [c] null: the start screen's card
 * (its picture, the house sign, its name); [onClose] null: no X.
 */
@Composable
private fun Card(c: SshConnection?, current: Boolean, modifier: Modifier, pictureAspect: Float?, onClose: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val picture = if (c == null) SshSessions.startPicture.value else SshSessions.pictures[c.id]
    val shape = RoundedCornerShape(14.dp)
    val accent = accent()
    Column(
        modifier.halo(current, accent, 14.dp).clip(shape)
            .border(if (current) BorderStroke(2.5.dp, accent) else BorderStroke(1.dp, scheme.outlineVariant), shape)
            .background(scheme.surfaceContainer),
    ) {
        val pictureBox = if (pictureAspect != null) Modifier.fillMaxWidth().aspectRatio(pictureAspect) else Modifier.fillMaxWidth().weight(1f)
        Box(pictureBox.background(scheme.surface)) {
            if (picture != null) {
                Image(
                    picture.asImageBitmap(), null, contentScale = ContentScale.Crop, alignment = Alignment.TopStart,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(if (c == null) Sym.Home else SshIcons.Terminal, null, tint = scheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
            // a small close button on the picture, as on the tab overview's cards
            val closeLabel = stringResource(if (c == null) R.string.close else R.string.ssh_close_session)
            if (onClose != null) Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClose).semantics { contentDescription = closeLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Row(Modifier.fillMaxWidth().height(CARD_STRIP).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                Text(c.host.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (state == SshConnection.State.CLOSED) stringResource(R.string.ssh_closed) else c.host.target.label(),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
