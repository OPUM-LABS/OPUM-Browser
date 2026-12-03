package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

// The sunrise tile (owner, 2026-12-03): today's sunrise and sunset for a city, in the city's own time.

@Composable
internal fun SunTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val lat = tile.cfg("lat")?.toDoubleOrNull()
    val lon = tile.cfg("lon")?.toDoubleOrNull()
    val zone = tile.cfg("zone")?.let { try { ZoneId.of(it) } catch (_: Exception) { null } } ?: ZoneId.systemDefault()
    // the day changes at the city's midnight
    var today by remember(zone) { mutableStateOf(LocalDate.now(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            delay(60_000L)
            today = LocalDate.now(zone)
        }
    }
    Column {
        Label(tile.cfg("name") ?: stringResource(R.string.tile_sun), colors, TileType.SUN)
        Spacer(Modifier.height(4.dp))
        if (lat == null || lon == null) {
            Small(stringResource(R.string.tile_choose_city), colors)
            return@Column
        }
        when (val day = remember(today, lat, lon) { Sun.day(today, lat, lon) }) {
            is Sun.Day.Normal -> {
                val format = android.text.format.DateFormat.getTimeFormat(context).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Big("↑ " + format.format(java.util.Date(day.rise)), colors, 20.sp)
                    Big("↓ " + format.format(java.util.Date(day.set)), colors, 20.sp)
                }
                Small(stringResource(R.string.tile_sun_daylight, daylight(day.set - day.rise)), colors)
            }
            Sun.Day.Up -> Big(stringResource(R.string.tile_sun_up), colors, 18.sp)
            Sun.Day.Down -> Big(stringResource(R.string.tile_sun_down), colors, 18.sp)
        }
    }
}

/** "8:46": hours and minutes of daylight. */
internal fun daylight(ms: Long): String {
    val minutes = ms / 60_000L
    return String.format(java.util.Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60)
}
