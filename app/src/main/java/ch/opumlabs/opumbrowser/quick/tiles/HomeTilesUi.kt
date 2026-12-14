package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import ch.opumlabs.opumbrowser.quick.glassBackdrop
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.layout.onGloballyPositioned
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.theme.OpumTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle as DateStyle
import java.util.Locale

/**
 * What the tiles need from the start page: open an address, whether taps are off (shortcuts being edited), and open a
 * read-later article in the reader or the read-later list.
 */
class TileHost(
    val open: (String) -> Unit,
    val inert: () -> Boolean,
    val readLater: (Long) -> Unit = {},
    val readLaterList: () -> Unit = {},
    val pageWatchList: () -> Unit = {},
)

/**
 * Colours of the tiles. With the glass look on a background picture ([picture], [glass]) the cards are frosted glass
 * ([frosted]); otherwise they are solid ([solid], owner 2026-12-05: they stayed see-through with Glass off). Both are
 * in the theme's colour, dark ([dark]) or light, so their text stays readable on any photo.
 */
internal class TileColors(
    private val dark: Boolean,
    picture: Boolean = false,
    val glass: Boolean = false,
    solid: Color = if (dark) Color(0xFF2B2D31) else Color(0xFFECEEF1),
    frosted: Color = solid,
) {
    val text = if (dark) Color(0xFFF0F0F0) else Color(0xFF1B1B1B)
    val soft = text.copy(alpha = if (picture) 0.85f else 0.62f)
    val card = if (glass) frosted else solid

    /** Each kind's own colour (owner, 2026-12-02): a light tint of the card and its icon, so a tile is known at a glance. */
    fun accent(type: TileType): Color = when (type) {
        TileType.WEATHER -> if (dark) Color(0xFF7FB2F0) else Color(0xFF1E6FD0)
        TileType.TRACKERS -> if (dark) Color(0xFF6FCF8A) else Color(0xFF1E8E3E)
        TileType.RATES -> if (dark) Color(0xFFF2C14E) else Color(0xFFB07800)
        TileType.RECENT -> if (dark) Color(0xFFB39DFA) else Color(0xFF6A4FD8)
        TileType.NOTE -> if (dark) Color(0xFFF48FB1) else Color(0xFFC2185B)
        TileType.DOWNLOADS -> if (dark) Color(0xFF80CBC4) else Color(0xFF00796B)
        TileType.CLOCK -> if (dark) Color(0xFFFF8A80) else Color(0xFFD32F2F)
        TileType.TRANSLATE -> if (dark) Color(0xFF9FA8DA) else Color(0xFF3949AB)
        TileType.ON_THIS_DAY -> if (dark) Color(0xFFBCAAA4) else Color(0xFF795548)
        TileType.FEED -> if (dark) Color(0xFFFF8A65) else Color(0xFFE64A19)
        TileType.CRYPTO -> if (dark) Color(0xFFFFB74D) else Color(0xFFEF6C00)
        TileType.CALC -> if (dark) Color(0xFF4DD0E1) else Color(0xFF00838F)
        TileType.TODO -> if (dark) Color(0xFFAED581) else Color(0xFF558B2F)
        TileType.COUNTDOWN -> if (dark) Color(0xFFCE93D8) else Color(0xFF8E24AA)
        TileType.CONVERT -> if (dark) Color(0xFF90CAF9) else Color(0xFF1565C0)
        TileType.TIMER -> if (dark) Color(0xFFFFAB91) else Color(0xFFD84315)
        TileType.SUN -> if (dark) Color(0xFFFFD54F) else Color(0xFFF57F17)
        TileType.SAVED -> if (dark) Color(0xFFB0BEC5) else Color(0xFF546E7A)
        TileType.DLTIME -> if (dark) Color(0xFF81D4FA) else Color(0xFF0277BD)
        TileType.READ_LATER -> if (dark) Color(0xFFDCE775) else Color(0xFF827717)
        TileType.PAGE_WATCH -> if (dark) Color(0xFFF08AD8) else Color(0xFFA1007A)
    }

    /** A price going up or down. */
    val up = if (dark) Color(0xFF6FCF8A) else Color(0xFF1E8E3E)
    val down = if (dark) Color(0xFFFF8A80) else Color(0xFFD32F2F)

    /** The weather tile's colour follows the sky at the place (owner, 2026-12-02). */
    fun sky(sky: TileData.Sky): Color = when (sky) {
        TileData.Sky.SUN -> if (dark) Color(0xFFFFB35C) else Color(0xFFD97800)
        TileData.Sky.PARTLY -> accent(TileType.WEATHER)
        TileData.Sky.CLOUD -> if (dark) Color(0xFFAEB8C2) else Color(0xFF66727F)
        TileData.Sky.RAIN -> if (dark) Color(0xFF5FB8CC) else Color(0xFF1B7A90)
        TileData.Sky.SNOW -> if (dark) Color(0xFFC6E2F7) else Color(0xFF4F86B3)
        TileData.Sky.STORM -> if (dark) Color(0xFFA696E0) else Color(0xFF5A4AA6)
        TileData.Sky.NIGHT -> if (dark) Color(0xFF8C9BF5) else Color(0xFF3446A8)
    }

    /** The light rim of a frosted card; null without the glass look. */
    val edge: Color? = if (glass) ch.opumlabs.opumbrowser.quick.FrostedGlass.edge(dark) else null

    /** How strongly a tile's colour tints its card. */
    val tintAlpha = if (dark) 0.13f else 0.10f
}

/** The colour of the tile being drawn (the weather tile's follows the sky); null outside a tile. */
private val LocalTileAccent = compositionLocalOf<Color?> { null }

/** The corner icon of the tile being drawn when it differs from its kind's (the weather tile's follows the sky). */
private val LocalTileIcon = compositionLocalOf<Int?> { null }

private fun TileData.Sky.icon(): Int = when (this) {
    TileData.Sky.SUN, TileData.Sky.PARTLY -> R.drawable.outline_sunny_black_24
    TileData.Sky.CLOUD -> R.drawable.ic_tile_cloud
    TileData.Sky.RAIN -> R.drawable.ic_tile_rain
    TileData.Sky.SNOW -> R.drawable.ic_tile_snow
    TileData.Sky.STORM -> R.drawable.outline_electric_bolt_black_24
    TileData.Sky.NIGHT -> R.drawable.outline_dark_mode_black_24
}

/** The icon in the tile's upper corner. */
private fun TileType.icon(): Int = when (this) {
    TileType.WEATHER -> R.drawable.outline_sunny_black_24
    TileType.TRACKERS -> R.drawable.ic_tile_shield
    TileType.RATES -> R.drawable.ic_tile_currency
    TileType.RECENT -> R.drawable.outline_history_black_24
    TileType.NOTE -> R.drawable.outline_sticky_note_black_24
    TileType.DOWNLOADS -> R.drawable.outline_download_black_24
    TileType.CLOCK -> R.drawable.ic_tile_clock
    TileType.TRANSLATE -> R.drawable.outline_translate_black_24
    TileType.ON_THIS_DAY -> R.drawable.ic_tile_calendar
    TileType.FEED -> R.drawable.outline_rss_feed_white_24
    TileType.CRYPTO -> R.drawable.ic_tile_crypto
    TileType.CALC -> R.drawable.ic_tile_calc
    TileType.TODO -> R.drawable.ic_tile_todo
    TileType.COUNTDOWN -> R.drawable.ic_tile_countdown
    TileType.CONVERT -> R.drawable.ic_tile_convert
    TileType.TIMER -> R.drawable.ic_tile_timer
    TileType.SUN -> R.drawable.ic_tile_sun
    TileType.SAVED -> R.drawable.outline_offline_pin_black_24
    TileType.DLTIME -> R.drawable.ic_tile_speed
    TileType.READ_LATER -> R.drawable.outline_read_later_black_24
    TileType.PAGE_WATCH -> R.drawable.outline_page_watch_black_24
}

/** Kinds with a settings sheet (in the tile's menu). */
private val TileType.hasSettings: Boolean
    get() = this != TileType.TRACKERS && this != TileType.RECENT && this != TileType.DOWNLOADS && this != TileType.ON_THIS_DAY &&
        this != TileType.CALC && this != TileType.TODO && this != TileType.TIMER && this != TileType.SAVED &&
        this != TileType.READ_LATER && this != TileType.PAGE_WATCH

/**
 * The block of start-page tiles (2026-12-02): rows of [HomeTiles.ROW_DP] with [HomeTiles.GAP_DP] between and around
 * them, so it is exactly [HomeTiles.heightPx] tall. A tap does the tile's action, a long press opens its menu.
 * [picture]: the start page has a background picture.
 */
@Composable
fun HomeTilesBlock(tiles: List<HomeTile>, dark: Boolean, host: TileHost, modifier: Modifier = Modifier, picture: Boolean = false) {
    if (tiles.isEmpty()) return
    // watched, so switching the glass look in the settings shows when the start page comes back
    val glassOn by ch.opumlabs.opumbrowser.pref.store.BrowserSettings.glass.flow.collectAsState()
    val glass = picture && glassOn
    val solid = ch.opumlabs.opumbrowser.quick.FrostedGlass.solid(dark)
    val frosted = ch.opumlabs.opumbrowser.quick.FrostedGlass.card(dark)
    val colors = remember(dark, picture, glass, solid, frosted) { TileColors(dark, picture, glass, solid, frosted) }
    val context = LocalContext.current
    val drag = remember { TileDrag { list -> HomeTiles.setOrder(context, list.map { it.id }) } }
    val shown = drag.order ?: tiles
    // the configuration's width on purpose: the same count as HomeTiles.columns(context), which the rest of the app uses
    @android.annotation.SuppressLint("ConfigurationScreenWidthHeight")
    val columns = HomeTiles.columns(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp)
    // one layout for all tiles (not rows of them): a tile moved into another row keeps its place in the tree, so the
    // finger that moves it is not lost on the way
    Layout(
        content = {
            for (tile in shown) key(tile.id) { TileCard(tile, shown, dark, colors, host, drag) }
        },
        modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = HomeTiles.GAP_DP.dp),
    ) { measurables, constraints ->
        val gap = HomeTiles.GAP_DP.dp.roundToPx()
        val rowHeight = HomeTiles.ROW_DP.dp.roundToPx()
        val width = constraints.maxWidth
        val half = (width - gap * (columns - 1)) / columns
        val rows = HomeTiles.rowsOf(shown, columns)
        val places = HashMap<Int, IntOffset>()
        val widths = HashMap<Int, Int>()
        rows.forEachIndexed { r, row ->
            var c = 0
            for (tile in row) {
                val span = HomeTiles.span(tile, columns)
                places[tile.id] = IntOffset(c * (half + gap), r * (rowHeight + gap))
                widths[tile.id] = if (c + span == columns) width - c * (half + gap) else span * half + (span - 1) * gap
                c += span
            }
        }
        val placeables = measurables.mapIndexed { i, m ->
            val w = widths[shown[i].id] ?: half
            m.measure(Constraints.fixed(w, rowHeight))
        }
        val height = (rows.size * rowHeight + (rows.size - 1).coerceAtLeast(0) * gap).coerceAtLeast(0)
        layout(width, height) {
            placeables.forEachIndexed { i, p -> p.placeRelative(places[shown[i].id] ?: IntOffset.Zero) }
        }
    }
}

@Composable
private fun TileCard(tile: HomeTile, all: List<HomeTile>, dark: Boolean, colors: TileColors, host: TileHost, drag: TileDrag) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    // the weather tile tells its sky once it knows it; the colour then fades over
    var sky by remember(tile.id) { mutableStateOf<TileData.Sky?>(null) }
    var details by remember { mutableStateOf(false) }
    val accent by animateColorAsState(sky?.let { colors.sky(it) } ?: colors.accent(tile.type), tween(600), label = "tileAccent")
    val at = all.indexOfFirst { it.id == tile.id }
    val press = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    val latest by rememberUpdatedState(all)
    val held = drag.id == tile.id
    // The long press shows (owner, 2026-12-12: only a buzz told that it took effect): the tile sinks in while the finger
    // waits, then springs up with a ring in its colour, which stays while it is dragged or its menu is open.
    var picked by remember { mutableStateOf(false) }
    val pressed by press.collectIsPressedAsState()
    val up = picked || held || menu
    val lift by animateFloatAsState(
        if (up) 1.05f else if (pressed) 0.96f else 1f,
        // not at once: a tap or a scroll should not make it move
        if (pressed && !up) tween(260, delayMillis = 120) else spring(0.5f, 500f), label = "tileLift",
    )
    val ring by animateFloatAsState(if (up) 1f else 0f, tween(if (up) 90 else 200), label = "tileRing")
    // tiles are moved by dragging (owner, 2026-12-04: no move items in the menu); a screen reader gets the moves as actions
    val earlier = stringResource(R.string.tile_move_earlier)
    val later = stringResource(R.string.tile_move_later)
    val moves = buildList {
        if (at > 0) add(CustomAccessibilityAction(earlier) { HomeTiles.move(context, tile.id, -1); true })
        if (at in 0 until all.size - 1) add(CustomAccessibilityAction(later) { HomeTiles.move(context, tile.id, 1); true })
    }
    Box(
        Modifier.onGloballyPositioned { drag.bounds[tile.id] = it.boundsInRoot() }
            .semantics { customActions = moves }
            .zIndex(if (up) 1f else 0f)
            .graphicsLayer {
                val shift = drag.shift(tile.id)
                translationX = shift.x
                translationY = shift.y
                scaleX = lift
                scaleY = lift
            }
            .fillMaxHeight().clip(RoundedCornerShape(16.dp)).glassBackdrop(colors.glass, frost = ch.opumlabs.opumbrowser.quick.FrostedGlass.FROST).background(colors.card).background(accent.copy(alpha = colors.tintAlpha))
            .then(colors.edge?.let { Modifier.border(1.dp, it, RoundedCornerShape(16.dp)) } ?: Modifier)
            .drawWithContent {
                drawContent()
                if (ring > 0f) {
                    val wide = 3.dp.toPx()
                    drawRoundRect(
                        accent.copy(alpha = ring), Offset(wide / 2, wide / 2), Size(this.size.width - wide, this.size.height - wide),
                        CornerRadius(16.dp.toPx() - wide / 2), style = Stroke(wide),
                    )
                }
            }
            .indication(press, LocalIndication.current)
            .pointerInput(tile.id) {
                tileTouch(
                    tile.id, drag, { latest }, press, enabled = { !host.inert() },
                    onPicked = { on -> picked = on; if (on) haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onTap = { tap(context, tile, host, { details = true }) { settings = true } },
                    onMenu = { menu = true },
                )
            }
            .padding(12.dp),
    ) {
        CompositionLocalProvider(LocalTileAccent provides accent, LocalTileIcon provides sky?.icon()) {
            when (tile.type) {
                TileType.WEATHER -> WeatherTile(tile, colors) { sky = it }
                TileType.TRACKERS -> TrackersTile(tile, colors)
                TileType.RATES -> RatesTile(tile, colors)
                TileType.RECENT -> RecentTile(tile, colors, host)
                TileType.NOTE -> NoteTile(tile, colors)
                TileType.DOWNLOADS -> DownloadsTile(tile, colors, host)
                TileType.CLOCK -> ClockTile(tile, colors)
                TileType.TRANSLATE -> TranslateTile(tile, colors)
                TileType.ON_THIS_DAY -> OnThisDayTile(colors)
                TileType.FEED -> FeedTile(tile, colors, host)
                TileType.CRYPTO -> CryptoTile(tile, colors)
                TileType.CALC -> CalcTile(tile, colors)
                TileType.TODO -> TodoTile(tile, colors)
                TileType.COUNTDOWN -> CountdownTile(tile, colors)
                TileType.CONVERT -> ConvertTile(tile, colors)
                TileType.TIMER -> TimerTile(tile, colors)
                TileType.SUN -> SunTile(tile, colors)
                TileType.SAVED -> SavedTile(tile, colors)
                TileType.DLTIME -> DownloadTimeTile(tile, colors)
                TileType.READ_LATER -> ReadLaterTile(tile, colors, host)
                TileType.PAGE_WATCH -> PageWatchTile(tile, colors, host)
            }
        }
        OpumTheme(darkTheme = dark) {
            BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                if (tile.type.hasSettings) {
                    BubbleMenuItem(stringResource(R.string.tile_settings), { menu = false; settings = true }, icon = R.drawable.outline_settings_black_24)
                }
                BubbleMenuItem(stringResource(R.string.tile_large), { menu = false; HomeTiles.setFull(context, tile.id, !tile.full) }, checked = tile.full)
                BubbleMenuItem(stringResource(R.string.tile_remove), { menu = false; HomeTiles.remove(context, tile.id) }, icon = R.drawable.outline_delete_black_20, destructive = true)
            }
            if (details) TileDetails(tile, host) { details = false }
            if (settings) TileSettings(tile.type, tile.config, host, onDismiss = { settings = false }) { HomeTiles.setConfig(context, tile.id, it) }
        }
    }
}

/** A kind's settings sheet; [host] is null while the tile is being added. */
@Composable
private fun TileSettings(type: TileType, config: Map<String, String>, host: TileHost?, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    when (type) {
        TileType.WEATHER -> CitySheet(config, onDismiss, onSave)
        TileType.RATES -> RatesSheet(config, onDismiss, onSave)
        TileType.NOTE -> NoteSheet(config, onDismiss, onSave)
        TileType.CLOCK -> ClockSheet(config, onDismiss, onSave)
        TileType.TRANSLATE -> TranslateSheet(config, host, onDismiss, onSave)
        TileType.FEED -> FeedSheet(config, onDismiss, onSave)
        TileType.CRYPTO -> CryptoSheet(config, onDismiss, onSave)
        TileType.CALC -> CalcSheet(config, onDismiss, onSave)
        TileType.TODO -> TodoSheet(config, onDismiss, onSave)
        TileType.COUNTDOWN -> CountdownSheet(config, onDismiss, onSave)
        TileType.CONVERT -> ConvertSheet(config, onDismiss, onSave)
        TileType.TIMER -> TimerSheet(config, onDismiss, onSave)
        TileType.SUN -> CitySheet(config, onDismiss, onSave, units = false)
        TileType.DLTIME -> DownloadTimeSheet(config, onDismiss, onSave)
        else -> Unit
    }
}

internal fun openDownloads(context: Context, id: Long = -1L) {
    try {
        val intent = Intent(context, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
        if (id >= 0) intent.putExtra("EXTRA_ID", id)
        context.startActivity(intent)
    } catch (e: Exception) {
        ch.opumlabs.opumbrowser.main.AppLog.skipped("HomeTilesUi.openDownloads", e)
    }
}

/**
 * The tile's tap: weather searches the forecast, trackers open the filter settings, the list tiles their big view
 * ([TileDetails], a feed once it has a site); the others open their settings sheet.
 */
private fun tap(context: Context, tile: HomeTile, host: TileHost, openDetails: () -> Unit, openSettings: () -> Unit) {
    when (tile.type) {
        TileType.WEATHER -> {
            val city = tile.cfg("name")
            if (city == null) openSettings() else UrlExtract.searchUrlFor(context.getString(R.string.tile_weather) + " " + city)?.let(host.open)
        }
        TileType.RATES, TileType.NOTE, TileType.CLOCK, TileType.TRANSLATE, TileType.CRYPTO, TileType.CALC,
        TileType.TODO, TileType.COUNTDOWN, TileType.CONVERT, TileType.TIMER, TileType.SUN, TileType.DLTIME -> openSettings()

        TileType.TRACKERS, TileType.RECENT, TileType.DOWNLOADS, TileType.ON_THIS_DAY, TileType.SAVED, TileType.READ_LATER, TileType.PAGE_WATCH -> openDetails()
        TileType.FEED -> if (tile.cfg("url") == null) openSettings() else openDetails()
    }
}

// ---- the tiles ----

/** The kind's icon in its colour on a round tint: in the tile's corner and in the list of tiles to add. */
@Composable
internal fun TileBadge(type: TileType, colors: TileColors, size: Dp, alpha: Float = 1f, accent: Color = colors.accent(type), icon: Int = type.icon()) {
    Box(Modifier.size(size).alpha(alpha).clip(CircleShape).background(accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Image(painterResource(icon), null, Modifier.size(size * 0.65f), colorFilter = ColorFilter.tint(accent))
    }
}

@Composable
internal fun Label(text: String, colors: TileColors, type: TileType) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TileBadge(type, colors, 20.dp, accent = LocalTileAccent.current ?: colors.accent(type), icon = LocalTileIcon.current ?: type.icon())
        Spacer(Modifier.width(6.dp))
        Text(text, style = TextStyle(color = colors.soft, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun Big(text: String, colors: TileColors, size: TextUnit = 28.sp) {
    Text(text, style = TextStyle(color = colors.text, fontSize = size, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Small(text: String, colors: TileColors, modifier: Modifier = Modifier) {
    Text(text, modifier, style = TextStyle(color = colors.soft, fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun deg(value: Double): String = "${Math.round(value)}°"

@Composable
private fun WeatherTile(tile: HomeTile, colors: TileColors, onSky: (TileData.Sky?) -> Unit) {
    val context = LocalContext.current
    val city = tile.cfg("name")
    val lat = tile.cfg("lat")
    val lon = tile.cfg("lon")
    if (city == null || lat == null || lon == null) {
        Column {
            Label(stringResource(R.string.tile_weather), colors, TileType.WEATHER)
            Spacer(Modifier.height(8.dp))
            Big("🌤️", colors)
            Small(stringResource(R.string.tile_choose_city), colors)
        }
        return
    }
    val fahrenheit = tile.cfg("unit")?.let { it == "f" } ?: TileData.fahrenheitByDefault()
    var weather by remember(lat, lon, fahrenheit) { mutableStateOf(TileData.cachedWeather(lat, lon, fahrenheit)) }
    var failed by remember(lat, lon, fahrenheit) { mutableStateOf(false) }
    LaunchedEffect(lat, lon, fahrenheit) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { TileData.weather(context, lat, lon, fahrenheit) }
            if (fresh != null) weather = fresh
            failed = fresh == null
            delay(TileData.WEATHER_MAX_AGE)
        }
    }
    val w = weather
    LaunchedEffect(w?.code, w?.day) { onSky(w?.let { TileData.sky(it.code, it.day) }) }
    // a full tile shows as many next days as fit beside today (owner, 2026-12-04)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val nextDays = if (tile.full && w != null) {
            ((maxWidth - WEATHER_TODAY_DP.dp) / WEATHER_DAY_DP.dp).toInt().coerceAtMost(w.days.size - 1).coerceAtLeast(0)
        } else 0
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                Label(city, colors, TileType.WEATHER)
                Spacer(Modifier.height(4.dp))
                if (w == null) {
                    Big("–", colors)
                    Small(stringResource(if (failed) R.string.tile_offline else R.string.tile_weather), colors)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(TileData.weatherSymbol(w.code, w.day), fontSize = 22.sp)
                        Spacer(Modifier.width(6.dp))
                        Big(deg(w.now), colors)
                    }
                    val today = w.days.firstOrNull()
                    Small(
                        stringResource(TileData.weatherText(w.code)) + (if (today != null) "  ↑${deg(today.max)} ↓${deg(today.min)}" else ""),
                        colors,
                    )
                }
            }
            if (w != null) {
                for (day in w.days.drop(1).take(nextDays)) {
                    Column(Modifier.width(WEATHER_DAY_DP.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Small(weekday(day.date), colors)
                        Text(TileData.weatherSymbol(day.code), fontSize = 18.sp)
                        Small("${deg(day.max)} ${deg(day.min)}", colors)
                    }
                }
            }
        }
    }
}

/** Room for today's part of a full weather tile, and for each next day beside it (dp). */
private const val WEATHER_TODAY_DP = 120
private const val WEATHER_DAY_DP = 48

private fun weekday(date: String): String = try {
    LocalDate.parse(date).dayOfWeek.getDisplayName(DateStyle.SHORT, Locale.getDefault())
} catch (_: Exception) {
    date
}

@Composable
private fun TrackersTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    var counts by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var week by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (true) {
            counts = withContext(Dispatchers.IO) { TileData.blocked(context) }
            week = withContext(Dispatchers.IO) { ch.opumlabs.opumbrowser.web.filter.PageStats.lastDays(context, 7).map { it.blocked } }
            delay(5000L)
        }
    }
    val format = remember { NumberFormat.getIntegerInstance() }
    Column {
        Label(stringResource(R.string.tile_trackers), colors, TileType.TRACKERS)
        Spacer(Modifier.height(4.dp))
        val c = counts
        // today, and a bar for each of the last 7 days (owner, 2026-12-03); a tap opens the week ([TileDetails])
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Big(if (c == null) "–" else format.format(c.first), colors)
                Small(
                    stringResource(R.string.tile_blocked_today) + if (c != null && tile.full) " · " + stringResource(R.string.tile_blocked_total, format.format(c.second)) else "",
                    colors,
                )
            }
            if (week.isNotEmpty()) WeekBars(week, colors.accent(TileType.TRACKERS), colors.soft.copy(alpha = 0.25f), Modifier.width(if (tile.full) 112.dp else 56.dp).height(36.dp))
        }
    }
}

@Composable
private fun RatesTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val base = tile.cfg("base") ?: TileData.defaultBase()
    val targets = tile.cfg("to")?.split(',')?.filter { it.isNotBlank() } ?: TileData.defaultTargets(base)
    var rates by remember(base, targets) { mutableStateOf(TileData.cachedRates(base, targets)) }
    var failed by remember(base, targets) { mutableStateOf(false) }
    LaunchedEffect(base, targets) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { TileData.rates(context, base, targets) }
            if (fresh != null) rates = fresh
            failed = fresh == null
            delay(TileData.RATES_MAX_AGE)
        }
    }
    val number = remember { NumberFormat.getNumberInstance().apply { minimumFractionDigits = 2; maximumFractionDigits = 4 } }
    Column {
        Label("1 $base =", colors, TileType.RATES)
        // three lines must fit under the label in a half tile
        Spacer(Modifier.height(2.dp))
        val r = rates
        if (r == null) {
            Big("–", colors)
            Small(stringResource(if (failed) R.string.tile_offline else R.string.tile_rates), colors)
            return@Column
        }
        val shown = targets.filter { r.rates[it] != null }
        if (tile.full) {
            FullItems(
                shown, bigWidth = 80.dp, lineWidth = 120.dp, perColumn = HALF_ITEMS,
                big = { code -> Big(number.format(r.rates.getValue(code)), colors, 20.sp); Small(code, colors) },
                line = { code -> ValueLine(number.format(r.rates.getValue(code)), code, colors) },
            )
        } else {
            for (code in shown.take(HALF_ITEMS)) ValueLine(number.format(r.rates.getValue(code)), code, colors)
        }
    }
}

@Composable
private fun RecentTile(tile: HomeTile, colors: TileColors, host: TileHost) {
    val context = LocalContext.current
    val count = listCount(tile)
    var visits by remember(count) { mutableStateOf<List<TileData.Visit>?>(null) }
    LaunchedEffect(count) {
        visits = withContext(Dispatchers.IO) { TileData.recentVisits(context, count) }
    }
    Column {
        Label(stringResource(R.string.tile_recent), colors, TileType.RECENT)
        Spacer(Modifier.height(6.dp))
        val list = visits ?: return@Column
        if (list.isEmpty()) {
            Small(stringResource(R.string.tile_no_recent), colors)
            return@Column
        }
        ListLines(tile, list) { visit ->
            Row(
                Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp))
                    // a long press on a line is the tile's (it takes the finger, see tileTouch)
                    .clickable { if (!host.inert()) host.open(visit.url) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = visit.icon
                if (icon != null && !icon.isRecycled) {
                    Image(icon.asImageBitmap(), null, Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)), contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(colors.soft.copy(alpha = 0.25f)))
                }
                Spacer(Modifier.width(6.dp))
                Text(visit.title, style = TextStyle(color = colors.text, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A line of a list tile (continue reading, downloads, a feed): a tap opens it, a long press is still the tile's. */
@Composable
internal fun ListLine(text: String, colors: TileColors, onClick: () -> Unit, end: String? = null) {
    Row(
        Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f, fill = false), style = TextStyle(color = colors.text, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end != null) {
            Spacer(Modifier.width(6.dp))
            Small(end, colors)
        }
    }
}

@Composable
private fun NoteTile(tile: HomeTile, colors: TileColors) {
    Column {
        Label(stringResource(R.string.tile_note), colors, TileType.NOTE)
        Spacer(Modifier.height(4.dp))
        val text = tile.cfg("text")
        if (text == null) {
            Small(stringResource(R.string.tile_note_empty), colors)
        } else {
            Text(text, style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 16.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DownloadsTile(tile: HomeTile, colors: TileColors, host: TileHost) {
    val context = LocalContext.current
    val count = listCount(tile)
    var list by remember(count) { mutableStateOf<List<TileData.Download>?>(null) }
    LaunchedEffect(count) {
        while (true) {
            list = withContext(Dispatchers.IO) { TileData.latestDownloads(context, count) }
            delay(10_000L)
        }
    }
    Column {
        Label(stringResource(R.string.tile_downloads), colors, TileType.DOWNLOADS)
        Spacer(Modifier.height(6.dp))
        val downloads = list ?: return@Column
        if (downloads.isEmpty()) {
            Small(stringResource(R.string.tile_no_downloads), colors)
            return@Column
        }
        ListLines(tile, downloads) { d ->
            ListLine(
                d.name, colors,
                onClick = { if (!host.inert()) openDownloads(context, d.id) },
                end = if (d.size > 0) android.text.format.Formatter.formatShortFileSize(context, d.size) else null,
            )
        }
    }
}

@Composable
private fun ClockTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val cities = remember(tile.config) { TileData.cities(tile.cfg("cities")) }
    var now by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        // on the minute
        while (true) {
            now = System.currentTimeMillis()
            delay(60_000L - now % 60_000L)
        }
    }
    fun time(zone: String?): String {
        val format = android.text.format.DateFormat.getTimeFormat(context)
        if (zone != null) format.timeZone = java.util.TimeZone.getTimeZone(zone)
        return format.format(java.util.Date(now))
    }
    // "+1" when it is already tomorrow there, "−1" while it is still yesterday
    fun dayOffset(zone: String): String {
        val here = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val there = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.of(zone)).toLocalDate()
        val days = java.time.temporal.ChronoUnit.DAYS.between(here, there)
        return when {
            days > 0 -> " +$days"
            days < 0 -> " −${-days}"
            else -> ""
        }
    }
    Column {
        Label(stringResource(R.string.tile_clock), colors, TileType.CLOCK)
        Spacer(Modifier.height(2.dp))
        if (cities.isEmpty()) {
            Big(time(null), colors)
            Small(stringResource(R.string.tile_clock_choose), colors)
            return@Column
        }
        if (tile.full) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (city in cities) {
                    Column {
                        Big(time(city.zone), colors, 20.sp)
                        Small(city.name + dayOffset(city.zone), colors)
                    }
                }
            }
        } else {
            for (city in cities) {
                Row(Modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(time(city.zone), style = TextStyle(color = colors.text, fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.width(6.dp))
                    Small(city.name + dayOffset(city.zone), colors)
                }
            }
        }
    }
}

private fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable
private fun TranslateTile(tile: HomeTile, colors: TileColors) {
    val to = tile.cfg("to") ?: TileData.defaultTranslateTo()
    Column {
        Label(stringResource(R.string.tile_translate), colors, TileType.TRANSLATE)
        Spacer(Modifier.height(4.dp))
        Big("→ " + languageName(to), colors, 20.sp)
        Small(stringResource(R.string.tile_translate_tap), colors)
    }
}

@Composable
private fun OnThisDayTile(colors: TileColors) {
    val context = LocalContext.current
    var events by remember { mutableStateOf(TileData.cachedOnThisDay()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { TileData.onThisDay(context) }
            if (fresh != null) events = fresh
            failed = fresh == null
            // a new day brings new events
            delay(60 * 60 * 1000L)
        }
    }
    // another event each time the start page is built
    val event = remember(events) { events?.randomOrNull() }
    Column {
        Label(stringResource(R.string.tile_on_this_day), colors, TileType.ON_THIS_DAY)
        Spacer(Modifier.height(4.dp))
        if (event == null) {
            Small(stringResource(if (failed) R.string.tile_offline else R.string.tile_on_this_day), colors)
            return@Column
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(event.year.toString()) }
                append("  ")
                append(event.text)
            },
            style = TextStyle(color = colors.text, fontSize = 13.sp, lineHeight = 16.sp),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FeedTile(tile: HomeTile, colors: TileColors, host: TileHost) {
    val context = LocalContext.current
    val feed = tile.cfg("url")
    if (feed == null) {
        Column {
            Label(stringResource(R.string.tile_feed), colors, TileType.FEED)
            Spacer(Modifier.height(4.dp))
            Small(stringResource(R.string.tile_feed_choose), colors)
        }
        return
    }
    var list by remember(feed) { mutableStateOf(TileData.cachedHeadlines(feed)) }
    var failed by remember(feed) { mutableStateOf(false) }
    LaunchedEffect(feed) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { TileData.headlines(context, feed) }
            if (fresh != null) list = fresh
            failed = fresh == null
            delay(TileData.FEED_MAX_AGE)
        }
    }
    Column {
        // the feed's name once it has been read (the headlines below make this redraw), its site before
        Label(TileData.feedName(feed) ?: ch.opumlabs.opumbrowser.quick.RssFeeds.titleOf(feed), colors, TileType.FEED)
        Spacer(Modifier.height(6.dp))
        val headlines = list
        if (headlines.isNullOrEmpty()) {
            Small(stringResource(if (failed) R.string.tile_offline else R.string.tile_feed), colors)
            return@Column
        }
        ListLines(tile, headlines.take(listCount(tile))) { h ->
            ListLine(h.title, colors, onClick = { if (!host.inert()) host.open(h.url) })
        }
    }
}

/**
 * A large tile's values (owner, 2026-12-04: use the room): in one row of big values while they all fit
 * ([bigWidth] each), else in columns of [perColumn] lines, as many columns as fit ([lineWidth] each).
 */
@Composable
internal fun <T> FullItems(items: List<T>, bigWidth: Dp, lineWidth: Dp, perColumn: Int, big: @Composable (T) -> Unit, line: @Composable (T) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 16.dp
        if (bigWidth * items.size + gap * (items.size - 1) <= maxWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (item in items) Column { big(item) }
            }
        } else {
            ItemColumns(items, lineWidth, perColumn, line)
        }
    }
}

/** [items] in columns of [perColumn] lines, as many columns as fit ([lineWidth] each); the rest are left out. */
@Composable
internal fun <T> ItemColumns(items: List<T>, lineWidth: Dp, perColumn: Int, line: @Composable (T) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 16.dp
        val columns = ((maxWidth + gap) / (lineWidth + gap)).toInt().coerceAtLeast(1)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (chunk in items.chunked(perColumn).take(columns)) Column(Modifier.weight(1f)) { for (item in chunk) line(item) }
        }
    }
}

/** Lines a list tile reads: two in a half tile, enough for the columns of the widest full one. */
internal fun listCount(tile: HomeTile): Int = if (tile.full) 8 else 2

/** A list tile's lines: one column in a half tile, side by side columns of two in a full one. */
@Composable
internal fun <T> ListLines(tile: HomeTile, items: List<T>, line: @Composable (T) -> Unit) {
    if (tile.full) ItemColumns(items, 150.dp, 2, line) else for (item in items.take(2)) line(item)
}

/** A value and its name on one line of a half tile (rates, coins). */
@Composable
private fun ValueLine(value: String, name: String, colors: TileColors, change: Double? = null) {
    Row(Modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(value, style = TextStyle(color = colors.text, fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold), maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Small(name, colors)
        change?.let { Text(" " + changeText(it), style = TextStyle(color = if (it >= 0) colors.up else colors.down, fontSize = 12.sp), maxLines = 1) }
    }
}

/** How many coins or currencies a tile can show (owner, 2026-12-04: a full tile has room for more); a half tile shows the first [HALF_ITEMS]. */
internal const val MAX_ITEMS = 6
private const val HALF_ITEMS = 3

/** A coin price in a few digits: no cents on big prices, more digits on small ones. */
private fun priceText(value: Double): String = NumberFormat.getNumberInstance().apply {
    maximumFractionDigits = when {
        value >= 1000 -> 0
        value >= 1 -> 2
        else -> 4
    }
    minimumFractionDigits = if (value in 1.0..999.99) 2 else 0
}.format(value)

private fun changeText(change: Double): String = (if (change >= 0) "+" else "−") + String.format(Locale.getDefault(), "%.1f%%", Math.abs(change))

@Composable
private fun CryptoTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val currency = tile.cfg("cur") ?: TileData.defaultCoinCurrency()
    val coins = tile.cfg("coins")?.split(',')?.filter { it.isNotBlank() } ?: listOf("bitcoin", "ethereum", "solana")
    var prices by remember(coins, currency) { mutableStateOf(TileData.cachedCrypto(coins, currency)) }
    var failed by remember(coins, currency) { mutableStateOf(false) }
    LaunchedEffect(coins, currency) {
        while (true) {
            val fresh = withContext(Dispatchers.IO) { TileData.crypto(context, coins, currency) }
            if (fresh != null) prices = fresh
            failed = fresh == null
            delay(if (fresh == null) TileData.CRYPTO_RETRY else TileData.CRYPTO_MAX_AGE)
        }
    }
    Column {
        Label(stringResource(R.string.tile_crypto) + " · " + currency, colors, TileType.CRYPTO)
        Spacer(Modifier.height(2.dp))
        val list = prices
        if (list.isNullOrEmpty()) {
            Big("–", colors)
            Small(stringResource(if (failed) R.string.tile_offline else R.string.tile_crypto), colors)
            return@Column
        }
        if (tile.full) {
            FullItems(
                list, bigWidth = 88.dp, lineWidth = 150.dp, perColumn = HALF_ITEMS,
                big = { p ->
                    Big(priceText(p.value), colors, 20.sp)
                    Row {
                        Small(p.coin.symbol, colors)
                        p.change?.let { Text(" " + changeText(it), style = TextStyle(color = if (it >= 0) colors.up else colors.down, fontSize = 12.sp)) }
                    }
                },
                line = { p -> ValueLine(priceText(p.value), p.coin.symbol, colors, p.change) },
            )
        } else {
            for (p in list.take(HALF_ITEMS)) ValueLine(priceText(p.value), p.coin.symbol, colors, p.change)
        }
    }
}

// ---- adding and setting up ----

/**
 * The "Add a tile" sheet: the kinds with a line each; one that can only be added once is greyed out while it is
 * there. Weather asks for its city first ([CitySheet]) and is added with it.
 */
@Composable
fun AddTileSheet(dark: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // kinds that are set up before they are added
    var setUp by remember { mutableStateOf<TileType?>(null) }
    OpumTheme(darkTheme = dark) {
        setUp?.let { type ->
            TileSettings(type, emptyMap(), null, onDismiss = { setUp = null; onDismiss() }) { HomeTiles.add(context, type, it) }
            return@OpumTheme
        }
        OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.tile_add_title)) {
            val colors = remember(dark) { TileColors(dark) }
            for (type in TileType.entries) {
                val enabled = HomeTiles.canAdd(type)
                val alpha = if (enabled) 1f else 0.38f
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = enabled) {
                        when (type) {
                            TileType.WEATHER, TileType.NOTE, TileType.CLOCK, TileType.FEED, TileType.COUNTDOWN, TileType.SUN -> setUp = type
                            else -> { HomeTiles.add(context, type); close() }
                        }
                    }.padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TileBadge(type, colors, 40.dp, alpha)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(stringResource(type.title), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
                        Text(stringResource(description(type)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun description(type: TileType): Int = when (type) {
    TileType.WEATHER -> R.string.tile_weather_desc
    TileType.TRACKERS -> R.string.tile_trackers_desc
    TileType.RATES -> R.string.tile_rates_desc
    TileType.RECENT -> R.string.tile_recent_desc
    TileType.NOTE -> R.string.tile_note_desc
    TileType.DOWNLOADS -> R.string.tile_downloads_desc
    TileType.CLOCK -> R.string.tile_clock_desc
    TileType.TRANSLATE -> R.string.tile_translate_desc
    TileType.ON_THIS_DAY -> R.string.tile_on_this_day_desc
    TileType.FEED -> R.string.tile_feed_desc
    TileType.CRYPTO -> R.string.tile_crypto_desc
    TileType.CALC -> R.string.tile_calc_desc
    TileType.TODO -> R.string.tile_todo_desc
    TileType.COUNTDOWN -> R.string.tile_countdown_desc
    TileType.CONVERT -> R.string.tile_convert_desc
    TileType.TIMER -> R.string.tile_timer_desc
    TileType.SUN -> R.string.tile_sun_desc
    TileType.SAVED -> R.string.tile_saved_desc
    TileType.DLTIME -> R.string.tile_dltime_desc
    TileType.READ_LATER -> R.string.tile_read_later_desc
    TileType.PAGE_WATCH -> R.string.tile_page_watch_desc
}

/** City search for the weather tile (Open-Meteo's place search, no location permission) and °C / °F. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CitySheet(config: Map<String, String>, onDismiss: () -> Unit, onPick: (Map<String, String>) -> Unit, units: Boolean = true) {
    // starts empty (the current city shows as the placeholder), so changing only the unit needs no search
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    var places by remember { mutableStateOf<List<TileData.Place>?>(null) }
    var fahrenheit by remember { mutableStateOf(config["unit"]?.let { it == "f" } ?: TileData.fahrenheitByDefault()) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { places = null; return@LaunchedEffect }
        delay(350L)
        places = withContext(Dispatchers.IO) { TileData.searchPlaces(query) }
    }
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.tile_choose_city)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_city_hint)) },
            placeholder = config["name"]?.let { { Text(it) } },
        )
        // [units] false: a city alone (the sunrise tile)
        if (units) FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !fahrenheit, onClick = { fahrenheit = false }, label = { Text("°C") })
            FilterChip(selected = fahrenheit, onClick = { fahrenheit = true }, label = { Text("°F") })
        }
        val list = places
        if (list != null && list.isEmpty()) {
            Text(stringResource(R.string.tile_no_city), Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (place in list.orEmpty()) {
            Text(
                place.label,
                Modifier.fillMaxWidth().clickable {
                    onPick(mapOf("name" to place.name, "lat" to place.lat.toString(), "lon" to place.lon.toString(), "zone" to place.zone, "unit" to if (fahrenheit) "f" else "c"))
                    close()
                }.padding(horizontal = 24.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        // the unit alone can change without searching again
        if (units && config["name"] != null && list == null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onPick(config + ("unit" to if (fahrenheit) "f" else "c")); close() }) { Text(stringResource(R.string.ok)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The rates tile's currencies: one to start from, up to [MAX_ITEMS] to show (a half tile shows the first three). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatesSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var base by remember { mutableStateOf(config["base"] ?: TileData.defaultBase()) }
    var targets by remember { mutableStateOf(config["to"]?.split(',')?.filter { it.isNotBlank() } ?: TileData.defaultTargets(base)) }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_rates),
        actions = {
            TextButton(enabled = targets.isNotEmpty(), onClick = { onSave(mapOf("base" to base, "to" to targets.joinToString(","))); close() }) {
                Text(stringResource(R.string.ok))
            }
        },
    ) {
        Text(stringResource(R.string.tile_rates_from), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (code in TileData.CURRENCIES) {
                FilterChip(selected = code == base, onClick = { base = code; targets = targets.filter { it != code } }, label = { Text(code) })
            }
        }
        Text(stringResource(R.string.tile_rates_show), Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (code in TileData.CURRENCIES) {
                if (code == base) continue
                val on = code in targets
                FilterChip(
                    selected = on,
                    enabled = on || targets.size < MAX_ITEMS,
                    onClick = { targets = if (on) targets - code else targets + code },
                    label = { Text(code) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The note's text. */
@Composable
private fun NoteSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var text by remember { mutableStateOf(config["text"].orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_note),
        actions = { TextButton(onClick = { onSave(mapOf("text" to text.trim())); close() }) { Text(stringResource(R.string.ok)) } },
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            minLines = 4,
            maxLines = 10,
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** The world clock's cities (up to three), found with the place search, which tells their time zones. */
@Composable
private fun ClockSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var cities by remember { mutableStateOf(TileData.cities(config["cities"])) }
    var query by remember { mutableStateOf("") }
    var places by remember { mutableStateOf<List<TileData.Place>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (cities.isEmpty()) focus.requestFocus() }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { places = null; return@LaunchedEffect }
        delay(350L)
        places = withContext(Dispatchers.IO) { TileData.searchPlaces(query) }.filter { it.zone.isNotEmpty() }
    }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_clock),
        actions = { TextButton(onClick = { onSave(mapOf("cities" to TileData.formatCities(cities))); close() }) { Text(stringResource(R.string.ok)) } },
    ) {
        for (city in cities) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(city.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = { cities = cities - city }) { Text(stringResource(R.string.delete)) }
            }
        }
        if (cities.size < 3) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp).focusRequester(focus),
                singleLine = true,
                label = { Text(stringResource(R.string.tile_clock_add)) },
            )
            val list = places
            if (list != null && list.isEmpty()) {
                Text(stringResource(R.string.tile_no_city), Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            for (place in list.orEmpty()) {
                Text(
                    place.label,
                    Modifier.fillMaxWidth().clickable {
                        cities = cities + TileData.City(place.name, place.zone)
                        query = ""
                    }.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Text to translate and the language to translate it into; DeepL opens with both. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslateSheet(config: Map<String, String>, host: TileHost?, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    var to by remember { mutableStateOf(config["to"] ?: TileData.defaultTranslateTo()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_translate),
        actions = {
            TextButton(onClick = {
                onSave(config + ("to" to to))
                if (text.isNotBlank()) host?.open?.invoke(TileData.translateUrl(text, to))
                close()
            }) { Text(stringResource(if (text.isBlank()) R.string.ok else R.string.translate)) }
        },
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            label = { Text(stringResource(R.string.tile_translate_hint)) },
            minLines = 2,
            maxLines = 6,
        )
        Text(stringResource(R.string.tile_translate_to), Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (code in TileData.DEEPL_LANGUAGES.sortedBy { languageName(it) }) {
                FilterChip(selected = code == to, onClick = { to = code }, label = { Text(languageName(code)) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The feed of a feed tile: a site or feed address (the site's announced feed is found), or one of the RSS reader's. */
@Composable
private fun FeedSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    var address by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }
    var lookFor by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(lookFor) {
        val input = lookFor ?: return@LaunchedEffect
        looking = true
        val feed = withContext(Dispatchers.IO) { ch.opumlabs.opumbrowser.quick.RssFeeds.resolve(context, input) }
        looking = false
        lookFor = null
        if (feed == null) notFound = true else done = feed
    }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_feed),
        actions = {
            TextButton(enabled = address.isNotBlank() && !looking, onClick = { notFound = false; lookFor = address }) { Text(stringResource(R.string.ok)) }
        },
    ) {
        // a found feed closes the sheet (close() is only reachable in here)
        done?.let { feed ->
            LaunchedEffect(feed) { onSave(config + ("url" to feed)); close() }
        }
        OutlinedTextField(
            value = address,
            onValueChange = { address = it; notFound = false },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_feed_hint)) },
            placeholder = config["url"]?.let { { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            supportingText = when {
                looking -> { { Text(stringResource(R.string.tile_feed_looking)) } }
                notFound -> { { Text(stringResource(R.string.tile_feed_none), color = MaterialTheme.colorScheme.error) } }
                else -> null
            },
        )
        val yours = remember { ch.opumlabs.opumbrowser.quick.RssFeeds.feeds() }
        if (yours.isNotEmpty()) {
            Text(stringResource(R.string.tile_feed_yours), Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
            for (feed in yours) {
                Text(
                    ch.opumlabs.opumbrowser.quick.RssFeeds.titleOf(feed),
                    Modifier.fillMaxWidth().clickable { done = feed }.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The crypto tile's coins (up to [MAX_ITEMS]) and the currency of their prices. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CryptoSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var currency by remember { mutableStateOf(config["cur"] ?: TileData.defaultCoinCurrency()) }
    var coins by remember { mutableStateOf(config["coins"]?.split(',')?.filter { it.isNotBlank() } ?: listOf("bitcoin", "ethereum", "solana")) }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_crypto),
        actions = {
            TextButton(enabled = coins.isNotEmpty(), onClick = { onSave(mapOf("cur" to currency, "coins" to coins.joinToString(","))); close() }) {
                Text(stringResource(R.string.ok))
            }
        },
    ) {
        Text(stringResource(R.string.tile_rates_show), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (coin in TileData.COINS) {
                val on = coin.id in coins
                FilterChip(selected = on, enabled = on || coins.size < MAX_ITEMS, onClick = { coins = if (on) coins - coin.id else coins + coin.id }, label = { Text(coin.symbol) })
            }
        }
        Text(stringResource(R.string.tile_crypto_in), Modifier.padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (code in TileData.COIN_CURRENCIES) {
                FilterChip(selected = code == currency, onClick = { currency = code }, label = { Text(code) })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
