package ch.opumlabs.opumbrowser.start

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.tiles.AddTileSheet
import ch.opumlabs.opumbrowser.quick.tiles.HomeTiles
import ch.opumlabs.opumbrowser.quick.tiles.HomeTilesBlock
import ch.opumlabs.opumbrowser.quick.tiles.TileHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val KEY_HEAD = "\u0000head"
private const val KEY_ADD = "\u0000add"
private const val KEY_TILES = "\u0000tiles"

/**
 * The start page (2026-12-03, start page rewrite): a native screen instead of the panel over an empty web page. It
 * shows the favourites (at the bottom in thumb reach, or at the top), the home strip and the tiles, the ⋮ menu, and
 * the news page; everything it shows comes from [model].
 */
@Composable
fun StartPageScreen(
    model: StartPageModel,
    news: StartNews,
    actions: StartActions,
    modifier: Modifier = Modifier,
    plain: Boolean = false,
    menuAnchor: android.view.View? = null,
) {
    // the theme and the "dark start page" setting are watched: switching either redraws the page at once
    val darkUi by ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState()
    val darkHome by BrowserSettings.darkHome.flow.collectAsState()
    // the background picture of the mode in use: switching it off (picture of the day, "Not used") redraws the page
    // plain at once; the page kept the picture look until it was opened again (owner, 2026-12-03)
    val quickBack by BrowserSettings.quickBack.flow.collectAsState()
    val quickBackSecret by BrowserSettings.quickBackSecret.flow.collectAsState()
    val secret by ch.opumlabs.opumbrowser.pref.store.SyncSettings.secretMode.flow.collectAsState()
    // the glass look: frosted or solid cards, redrawn at once when it is switched (2026-12-05)
    val glass by BrowserSettings.glass.flow.collectAsState()
    val style = if (plain) StartStyle.plain(darkUi, glass) else StartStyle.now(darkUi, darkHome, if (secret) quickBackSecret else quickBack, glass)
    // the tiles changed (added, removed, resized, moved)
    var tilesVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val listener: () -> Unit = { tilesVersion++ }
        HomeTiles.listeners.add(listener)
        onDispose { HomeTiles.listeners.remove(listener) }
    }
    LaunchedEffect(model.newsOpen) { if (model.newsOpen && !plain) news.open() else news.close() }
    LaunchedEffect(model.editing || model.folderEditing) { actions.editing(model.editing || model.folderEditing) }
    // where each favourite sits on the page (a folder's pop-up opens next to it)
    val bounds = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    val barsConnection = remember(actions) { BarsConnection(actions) }
    Box(modifier.fillMaxSize().background(Color(style.background)).nestedScroll(barsConnection)) {
        if (model.newsOpen && !plain) {
            NewsPage(model, news, actions, style)
        } else {
            Home(model, actions, style, tilesVersion, bounds, plain)
        }
        // the news page has its own settings button
        if (!model.editing && !model.newsOpen && !plain) MenuButton(style, actions, menuAnchor, Modifier.align(Alignment.TopEnd))
        if (model.editing) EditBars(model, actions)
        val folder = model.openFolder
        if (folder != null) FolderPopup(model, actions, style, bounds[folder], FavouriteLook.current())
    }
}

/**
 * Hands the page's scrolling to the browser's bars (as a web page does through `WebNestView`): they slide away while
 * the favourites or the news scroll down and come back on the way up. Android's sign is the other way round. They hide
 * only as far as the page really scrolled (after it, in [onPostScroll]): a page that fits on the screen keeps its bars
 * (owner, 2026-12-03; they slid away on any drag before).
 */
private class BarsConnection(private val actions: StartActions) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < 0f) return Offset.Zero
        val bars = actions.barScroll() ?: return Offset.Zero
        return Offset(0f, -bars.preScroll(-available.y.roundToInt()).toFloat())
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val bars = actions.barScroll() ?: return Offset.Zero
        // the page scrolled down: the bars go by as much (as they would before a web page scrolls)
        if (consumed.y < 0f) bars.preScroll(-consumed.y.roundToInt())
        bars.postScroll(-consumed.y.roundToInt(), -available.y.roundToInt())
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        actions.barScroll()?.stop()
        return Velocity.Zero
    }
}

/** The ⋮ button in the top right corner: on a picture it sits on a round glass so it stays visible on any photo. */
@Composable
private fun MenuButton(style: StartStyle, actions: StartActions, anchor: android.view.View?, modifier: Modifier) {
    val view = LocalView.current
    val dark = if (style.picture) style.dark else style.darkUi
    val icon = if (dark) R.drawable.outline_more_vert_dark_24 else R.drawable.outline_more_vert_black_24
    val disc = when {
        !style.picture -> Color.Transparent
        dark -> Color(0x99101317)
        else -> Color(0xB3FFFFFF)
    }
    Box(
        modifier.size(48.dp, 40.dp).onGloballyPositioned {
            // the anchor view covers the button, so the menu opens under it
            val now = anchor ?: return@onGloballyPositioned
            val at = it.positionInWindow()
            val own = IntArray(2).also { xy -> view.getLocationInWindow(xy) }
            val params = now.layoutParams
            if (params.width != it.size.width || params.height != it.size.height) {
                params.width = it.size.width
                params.height = it.size.height
                now.layoutParams = params
            }
            now.translationX = at.x - own[0]
            now.translationY = at.y - own[1]
        }.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = false, radius = 20.dp),
        ) { actions.showMenu(anchor ?: view) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(disc), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(
                painterResource(icon), stringResource(R.string.more_options),
                Modifier.graphicsLayer { alpha = if (style.picture || dark) 0.7f else 1f },
            )
        }
    }
}

/** The favourites, the home strip and the tiles; [plain]: the favourites alone (the editor over the search panel). */
@Composable
private fun Home(
    model: StartPageModel,
    actions: StartActions,
    style: StartStyle,
    tilesVersion: Int,
    bounds: MutableMap<String, androidx.compose.ui.geometry.Rect>,
    plain: Boolean,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val landscape = ScreenUtil.isLandscape(context)
    val columns = (if (landscape) ZtriSettings.quickLand.value else ZtriSettings.quickPort.value).takeIf { it > 0 } ?: FavouriteLook.columns(FavouriteLook.current(), landscape)
    val atBottom = !plain && ZtwoSettings.quickDown.value
    val showFavourites = plain || ZtriSettings.quickUse.value
    val look = FavouriteLook.current()
    val plus = ZtriSettings.quickPlus.value
    val favourites = if (showFavourites) model.favourites else emptyList()
    @Suppress("UNUSED_VARIABLE") val tilesNow = tilesVersion
    HomeTiles.sync()
    val tiles = if (plain) emptyList() else HomeTiles.visible()
    var adding by remember { mutableStateOf(false) }
    // the most recent bookmarks for the strip, read again each time the start page is shown
    var books by remember { mutableStateOf<List<HomeBook>>(emptyList()) }
    LaunchedEffect(model.version) {
        books = withContext(Dispatchers.IO) { readHomeBooks(context.applicationContext) }
    }
    val showNews = ZtwoSettings.newsButton.value
    val stripShown = !plain && (showNews || books.isNotEmpty() || HomeTiles.enabled())
    val tileHost = remember(model) { TileHost(
        open = { if (!model.editing) actions.openUrl(it) },
        inert = { model.editing },
        readLater = { if (!model.editing) actions.openReadLater(it) },
        readLaterList = { if (!model.editing) actions.openReadLaterList() },
        pageWatchList = { if (!model.editing) actions.openPageWatchList() },
    ) }
    val strip: @Composable (Modifier) -> Unit = { mod ->
        HomeStrip(
            style = style,
            showNews = showNews,
            books = books,
            showAddTile = HomeTiles.enabled(),
            onNews = { model.openNews() },
            onBook = { if (!model.editing) actions.openUrl(UrlExtract.normalizeUrl(null, it.path) ?: it.path) },
            onAllBooks = { if (!model.editing) actions.openAllBooks() },
            onAddTile = { if (!model.editing) adding = true },
            modifier = mod,
        )
    }
    val state = rememberLazyGridState()
    LaunchedEffect(state) { snapshotFlow { state.canScrollBackward }.collect { model.atTop = !it } }
    LaunchedEffect(state) {
        model.pageScrolls.collect { up ->
            if (up) {
                state.animateScrollToItem(0)
            } else {
                state.animateScrollBy(state.layoutInfo.viewportSize.height * 0.9f)
            }
        }
    }
    // the browser's up button shows once the page is well down
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex >= 3 * columns }.collect { far ->
            model.farDown = far
            actions.scrolled()
        }
    }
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
    val tileCount = favourites.size + (if (showFavourites && plus) 1 else 0)
    val rows = if (tileCount == 0) 0 else (tileCount + columns - 1) / columns
    // the bars over the page when they are not fixed: the favourites at the bottom sit above them
    val topBars = with(density) { (if (BrowserSettings.fixTop.value) 0 else ScreenUtil.topBarHeight()).toDp() }
    val bottomBars = with(density) { (if (BrowserSettings.fixBot.value) 0 else ScreenUtil.bottomInsetTotal()).toDp() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = 40.dp).padding(horizontal = 8.dp)) {
        val head: Dp = if (atBottom) {
            // the free space above the favourites holds the tiles and the strip at its bottom; when they need more,
            // the page scrolls
            val free = maxHeight - topBars - bottomBars - (FavouriteLook.cellDp(look) * rows).dp
            val needed = with(density) { (if (tiles.isEmpty()) 0 else HomeTiles.heightPx(context)).toDp() } + (if (stripShown) STRIP_DP.dp else 0.dp)
            maxOf(free, needed, 1.dp)
        } else if (stripShown) {
            STRIP_DP.dp
        } else {
            1.dp
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = state,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = true,
        ) {
            item(key = KEY_HEAD, span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(head)) {
                    if (atBottom) {
                        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                            if (tiles.isNotEmpty()) HomeTilesBlock(tiles, style.dark, tileHost, picture = style.picture)
                            if (stripShown) strip(Modifier)
                        }
                    } else if (stripShown) {
                        strip(Modifier.align(Alignment.TopStart))
                    }
                }
            }
            for (favourite in favourites) {
                item(key = favourite.path) {
                    Cell(favourite.path, drag) { press ->
                        FavouriteTile(
                            favourite, style, look, model.editing, favourite.path in model.checked,
                            Modifier.onGloballyPositioned { bounds[favourite.path] = it.boundsInRoot() }.clip(RoundedCornerShape(8.dp)).indication(press, ripple())
                                .pointerInput(favourite.path) { tileGestures(press, drag, favourite.path, { tap(model, actions, favourite) }) }
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    onClick { tap(model, actions, favourite); true }
                                    onLongClick { model.startEditing(favourite.path); true }
                                },
                        )
                    }
                }
            }
            if (showFavourites && plus) {
                item(key = KEY_ADD) {
                    val press = remember { MutableInteractionSource() }
                    FavouriteTile(
                        null, style, look, model.editing, false,
                        Modifier.graphicsLayer { alpha = if (model.editing) 0.4f else 1f }.clip(RoundedCornerShape(8.dp))
                            .indication(press, ripple())
                            .pointerInput(Unit) { tileGestures(press, null, null) { if (!model.editing) actions.addFavourite() } }
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                onClick { if (!model.editing) actions.addFavourite(); true }
                            },
                    )
                }
            }
            if (!atBottom && tiles.isNotEmpty()) {
                item(key = KEY_TILES, span = { GridItemSpan(maxLineSpan) }) {
                    HomeTilesBlock(tiles, style.dark, tileHost, picture = style.picture)
                }
            }
            // room under the bars, so the last row can be scrolled above them
            item(key = "\u0000foot", span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(bottomBars)) }
        }
        val scrolled = state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0
        if (scrolled) {
            // the old shadow_list_up: 15 % black fading out downwards
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(16.dp)
                    .background(Brush.verticalGradient(listOf(Color(0x26000000), Color.Transparent))),
            )
        }
        drag.AutoScroll()
    }
    if (adding) AddTileSheet(style.dark) { adding = false }
}

/** A tap on [favourite]: selects it while editing, opens its folder, or opens the site. */
private fun tap(model: StartPageModel, actions: StartActions, favourite: Favourite) {
    if (model.saving) return
    if (model.editing) {
        model.toggle(favourite.path)
        return
    }
    if (favourite.folder) {
        model.openFolder(favourite.path)
        return
    }
    actions.openUrl(UrlExtract.normalizeUrl(null, favourite.path) ?: favourite.path)
}

/** While editing: the header (back, count, select all) and the action bar (Delete, Edit) of the old editor. */
@Composable
private fun EditBars(model: StartPageModel, actions: StartActions) {
    EditBarsContent(
        night = ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(true),
        selected = model.checked.size,
        total = model.favourites.size,
        headHeight = with(LocalDensity.current) {
            val bar = BrowserSettings.tabBar.value
            (if (!ScreenUtil.hasBottomTitle() && bar != 1 && bar != 2) MainApp.dp40 else MainApp.dp48).toDp()
        },
        onBack = { model.stopEditing() },
        onToggleAll = { model.toggleAll() },
        onDelete = {
            val count = model.checked.size
            if (count > 0) actions.confirmDelete(count, model.singleChecked()) { model.deleteChecked() }
        },
        onEdit = { model.singleChecked()?.let { fav -> actions.editFavourite(fav) { model.stopEditing(); model.reload() } } },
    )
}
