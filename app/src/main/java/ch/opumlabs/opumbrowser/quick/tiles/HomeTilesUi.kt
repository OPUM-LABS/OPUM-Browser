package ch.opumlabs.opumbrowser.quick.tiles

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.TextStyle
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

/** What the tiles need from the start page: open an address, and whether taps are off (shortcuts being edited). */
class TileHost(val open: (String) -> Unit, val inert: () -> Boolean)

/** Colours of the tiles, matching the home strip's chips. */
private class TileColors(private val dark: Boolean) {
    val text = if (dark) Color(0xFFF0F0F0) else Color(0xFF1B1B1B)
    val soft = text.copy(alpha = 0.62f)
    val card = if (dark) Color(0x24FFFFFF) else Color(0x0F000000)

    /** Each kind's own colour (owner, 2026-12-02): a light tint of the card and its icon, so a tile is known at a glance. */
    fun accent(type: TileType): Color = when (type) {
        TileType.WEATHER -> if (dark) Color(0xFF7FB2F0) else Color(0xFF1E6FD0)
        TileType.TRACKERS -> if (dark) Color(0xFF6FCF8A) else Color(0xFF1E8E3E)
        TileType.RATES -> if (dark) Color(0xFFF2C14E) else Color(0xFFB07800)
        TileType.RECENT -> if (dark) Color(0xFFB39DFA) else Color(0xFF6A4FD8)
    }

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
}

/**
 * The block of start-page tiles (2026-12-02): rows of [HomeTiles.ROW_DP] with [HomeTiles.GAP_DP] between and around
 * them, so it is exactly [HomeTiles.heightPx] tall. A tap does the tile's action, a long press opens its menu.
 */
@Composable
fun HomeTilesBlock(tiles: List<HomeTile>, dark: Boolean, host: TileHost, modifier: Modifier = Modifier) {
    if (tiles.isEmpty()) return
    val colors = remember(dark) { TileColors(dark) }
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = HomeTiles.GAP_DP.dp),
        verticalArrangement = Arrangement.spacedBy(HomeTiles.GAP_DP.dp),
    ) {
        val rows = HomeTiles.rowsOf(tiles)
        for (row in rows) {
            Row(Modifier.fillMaxWidth().height(HomeTiles.ROW_DP.dp), horizontalArrangement = Arrangement.spacedBy(HomeTiles.GAP_DP.dp)) {
                for (tile in row) TileCard(tile, tiles, dark, colors, host, Modifier.weight(1f))
                if (row.size == 1 && !row[0].full) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TileCard(tile: HomeTile, all: List<HomeTile>, dark: Boolean, colors: TileColors, host: TileHost, modifier: Modifier) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    // the weather tile tells its sky once it knows it; the colour then fades over
    var sky by remember(tile.id) { mutableStateOf<TileData.Sky?>(null) }
    val accent by animateColorAsState(sky?.let { colors.sky(it) } ?: colors.accent(tile.type), tween(600), label = "tileAccent")
    val at = all.indexOfFirst { it.id == tile.id }
    Box(
        modifier.fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(colors.card).background(accent.copy(alpha = colors.tintAlpha))
            .combinedClickable(
                onClick = { if (!host.inert()) tap(context, tile, host) { settings = true } },
                onLongClick = { if (!host.inert()) menu = true },
            )
            .padding(12.dp),
    ) {
        CompositionLocalProvider(LocalTileAccent provides accent, LocalTileIcon provides sky?.icon()) {
            when (tile.type) {
                TileType.WEATHER -> WeatherTile(tile, colors) { sky = it }
                TileType.TRACKERS -> TrackersTile(tile, colors)
                TileType.RATES -> RatesTile(tile, colors)
                TileType.RECENT -> RecentTile(tile, colors, host) { if (!host.inert()) menu = true }
            }
        }
        OpumTheme(darkTheme = dark) {
            BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                if (tile.type == TileType.WEATHER || tile.type == TileType.RATES) {
                    BubbleMenuItem(stringResource(R.string.tile_settings), { menu = false; settings = true }, icon = R.drawable.outline_settings_black_24)
                }
                BubbleMenuItem(stringResource(R.string.tile_full_width), { menu = false; HomeTiles.setFull(context, tile.id, !tile.full) }, checked = tile.full)
                BubbleMenuItem(stringResource(R.string.tile_move_earlier), { menu = false; HomeTiles.move(context, tile.id, -1) }, enabled = at > 0)
                BubbleMenuItem(stringResource(R.string.tile_move_later), { menu = false; HomeTiles.move(context, tile.id, 1) }, enabled = at in 0 until all.size - 1)
                BubbleMenuItem(stringResource(R.string.tile_remove), { menu = false; HomeTiles.remove(context, tile.id) }, icon = R.drawable.outline_delete_black_20, destructive = true)
            }
            if (settings) {
                when (tile.type) {
                    TileType.WEATHER -> CitySheet(tile.config, onDismiss = { settings = false }) { HomeTiles.setConfig(context, tile.id, it) }
                    TileType.RATES -> RatesSheet(tile.config, onDismiss = { settings = false }) { HomeTiles.setConfig(context, tile.id, it) }
                    else -> Unit
                }
            }
        }
    }
}

/** The tile's tap: weather searches the forecast, trackers open the filter settings, rates open their settings. */
private fun tap(context: Context, tile: HomeTile, host: TileHost, openSettings: () -> Unit) {
    when (tile.type) {
        TileType.WEATHER -> {
            val city = tile.cfg("name")
            if (city == null) openSettings() else UrlExtract.searchUrlFor(context.getString(R.string.tile_weather) + " " + city)?.let(host.open)
        }
        TileType.TRACKERS -> try {
            context.startActivity(Intent(context, ch.opumlabs.opumbrowser.ui.settings.AdsSettingsActivity::class.java))
        } catch (e: Exception) {
            ch.opumlabs.opumbrowser.main.AppLog.skipped("HomeTilesUi.tap", e)
        }
        TileType.RATES -> openSettings()
        TileType.RECENT -> Unit
    }
}

// ---- the tiles ----

/** The kind's icon in its colour on a round tint: in the tile's corner and in the list of tiles to add. */
@Composable
private fun TileBadge(type: TileType, colors: TileColors, size: Dp, alpha: Float = 1f, accent: Color = colors.accent(type), icon: Int = type.icon()) {
    Box(Modifier.size(size).alpha(alpha).clip(CircleShape).background(accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Image(painterResource(icon), null, Modifier.size(size * 0.65f), colorFilter = ColorFilter.tint(accent))
    }
}

@Composable
private fun Label(text: String, colors: TileColors, type: TileType) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TileBadge(type, colors, 20.dp, accent = LocalTileAccent.current ?: colors.accent(type), icon = LocalTileIcon.current ?: type.icon())
        Spacer(Modifier.width(6.dp))
        Text(text, style = TextStyle(color = colors.soft, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Big(text: String, colors: TileColors, size: TextUnit = 28.sp) {
    Text(text, style = TextStyle(color = colors.text, fontSize = size, fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Small(text: String, colors: TileColors, modifier: Modifier = Modifier) {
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
        if (tile.full && w != null) {
            // the next days next to today
            for (day in w.days.drop(1).take(3)) {
                Column(Modifier.width(56.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Small(weekday(day.date), colors)
                    Text(TileData.weatherSymbol(day.code), fontSize = 18.sp)
                    Small("${deg(day.max)} ${deg(day.min)}", colors)
                }
            }
        }
    }
}

private fun weekday(date: String): String = try {
    LocalDate.parse(date).dayOfWeek.getDisplayName(DateStyle.SHORT, Locale.getDefault())
} catch (_: Exception) {
    date
}

@Composable
private fun TrackersTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    var counts by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            counts = withContext(Dispatchers.IO) { TileData.blocked(context) }
            delay(5000L)
        }
    }
    val format = remember { NumberFormat.getIntegerInstance() }
    Column {
        Label(stringResource(R.string.tile_trackers), colors, TileType.TRACKERS)
        Spacer(Modifier.height(4.dp))
        val c = counts
        Big(if (c == null) "–" else format.format(c.first), colors)
        Small(
            stringResource(R.string.tile_blocked_today) + if (c != null && tile.full) " · " + stringResource(R.string.tile_blocked_total, format.format(c.second)) else "",
            colors,
        )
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
        if (tile.full) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (code in targets) {
                    val value = r.rates[code] ?: continue
                    Column {
                        Big(number.format(value), colors, 20.sp)
                        Small(code, colors)
                    }
                }
            }
        } else {
            for (code in targets) {
                val value = r.rates[code] ?: continue
                Row(Modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(number.format(value), style = TextStyle(color = colors.text, fontSize = 15.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.width(6.dp))
                    Small(code, colors)
                }
            }
        }
    }
}

@Composable
private fun RecentTile(tile: HomeTile, colors: TileColors, host: TileHost, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val count = if (tile.full) 3 else 2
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
        for (visit in list) {
            Row(
                Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp))
                    // a long press on a line is still the tile's menu
                    .combinedClickable(onClick = { if (!host.inert()) host.open(visit.url) }, onLongClick = onLongClick),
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

// ---- adding and setting up ----

/**
 * The "Add a tile" sheet: the kinds with a line each; one that can only be added once is greyed out while it is
 * there. Weather asks for its city first ([CitySheet]) and is added with it.
 */
@Composable
fun AddTileSheet(dark: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var weather by remember { mutableStateOf(false) }
    OpumTheme(darkTheme = dark) {
        if (weather) {
            CitySheet(emptyMap(), onDismiss = { weather = false; onDismiss() }) { HomeTiles.add(context, TileType.WEATHER, it) }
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
                            TileType.WEATHER -> weather = true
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
}

/** City search for the weather tile (Open-Meteo's place search, no location permission) and °C / °F. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CitySheet(config: Map<String, String>, onDismiss: () -> Unit, onPick: (Map<String, String>) -> Unit) {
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
        FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    onPick(mapOf("name" to place.name, "lat" to place.lat.toString(), "lon" to place.lon.toString(), "unit" to if (fahrenheit) "f" else "c"))
                    close()
                }.padding(horizontal = 24.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        // the unit alone can change without searching again
        if (config["name"] != null && list == null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onPick(config + ("unit" to if (fahrenheit) "f" else "c")); close() }) { Text(stringResource(R.string.ok)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The rates tile's currencies: one to start from, up to three to show. */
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
                    enabled = on || targets.size < 3,
                    onClick = { targets = if (on) targets - code else targets + code },
                    label = { Text(code) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
