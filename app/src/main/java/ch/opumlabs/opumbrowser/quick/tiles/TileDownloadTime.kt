package ch.opumlabs.opumbrowser.quick.tiles

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import java.util.Locale

// The download time tile (owner, 2026-12-04): the tile shows the time for the size and speed set, a tap opens the sheet.

/** What the tile is set to: the size and the speed, each with its unit, as typed. */
private class Download(val size: String, val sizeUnit: String, val speed: String, val speedUnit: String) {
    fun save(config: Map<String, String>) = config + mapOf("size" to size, "sunit" to sizeUnit, "speed" to speed, "vunit" to speedUnit)

    fun seconds(speedNow: Double? = null, unitNow: String = speedUnit): Double? {
        val s = Convert.parse(size) ?: return null
        val v = speedNow ?: Convert.parse(speed) ?: return null
        return DownloadTime.seconds(s, sizeUnit, v, unitNow)
    }

    /** "1 GB · 100 Mbit/s" with the phone's decimal sign. */
    fun line(): String = local(size) + " " + sizeUnit + " · " + local(speed) + " " + speedUnit

    companion object {
        fun of(config: Map<String, String>) = Download(
            config["size"]?.takeIf { Convert.parse(it) != null } ?: DownloadTime.SIZE,
            config["sunit"]?.takeIf { it in DownloadTime.SIZE_UNITS } ?: DownloadTime.SIZE_UNIT,
            config["speed"]?.takeIf { Convert.parse(it) != null } ?: DownloadTime.SPEED,
            config["vunit"]?.takeIf { it in DownloadTime.SPEED_UNITS } ?: DownloadTime.SPEED_UNIT,
        )

        private fun local(number: String) = number.replace('.', java.text.DecimalFormatSymbols.getInstance().decimalSeparator)
    }
}

/** "1 h 5 min" in the phone's language; "–" for no time (a speed of 0). */
private fun durationText(seconds: Double?): String {
    if (seconds == null) return "–"
    val parts = DownloadTime.parts(seconds)
    val format = MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.SHORT)
    if (parts.isEmpty()) return "< " + format.format(Measure(1, MeasureUnit.SECOND))
    val measures = parts.map { (part, n) ->
        Measure(
            n,
            when (part) {
                DownloadTime.Part.DAY -> MeasureUnit.DAY
                DownloadTime.Part.HOUR -> MeasureUnit.HOUR
                DownloadTime.Part.MINUTE -> MeasureUnit.MINUTE
                DownloadTime.Part.SECOND -> MeasureUnit.SECOND
            },
        )
    }
    return format.formatMeasures(*measures.toTypedArray())
}

@Composable
internal fun DownloadTimeTile(tile: HomeTile, colors: TileColors) {
    val download = remember(tile.config) { Download.of(tile.config) }
    Row {
        Column(Modifier.weight(1f)) {
            Label(stringResource(R.string.tile_dltime), colors, TileType.DLTIME)
            Spacer(Modifier.height(4.dp))
            Small(download.line(), colors)
            Big(durationText(download.seconds()), colors, 22.sp)
        }
        // a full tile compares with common speeds (owner, 2026-12-04: use the room)
        if (tile.full) {
            val chosen = Convert.parse(download.speed)?.let { Convert.convert(Convert.Kind.DATA, it, download.speedUnit.removeSuffix("/s"), "Mbit") }
            val others = DownloadTime.COMMON_SPEEDS.filter { chosen == null || Math.abs(it - chosen) > 1e-6 }.take(3)
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (speed in others) {
                    Small(Convert.format(speed) + " Mbit/s: " + durationText(download.seconds(speed, "Mbit/s")), colors)
                }
            }
        }
    }
}

/** Size and speed with their units, and the time it takes. Every change is kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DownloadTimeSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var download by remember { mutableStateOf(Download.of(config)) }
    var size by remember { mutableStateOf(download.size) }
    var speed by remember { mutableStateOf(download.speed) }
    fun set(next: Download) {
        download = next
        onSave(next.save(config))
    }
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.tile_dltime)) {
        val scheme = MaterialTheme.colorScheme
        OutlinedTextField(
            value = size,
            onValueChange = { text ->
                size = text
                if (Convert.parse(text) != null) set(Download(text.trim().replace(',', '.'), download.sizeUnit, download.speed, download.speedUnit))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_dltime_size)) },
            suffix = { Text(download.sizeUnit) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Chips(DownloadTime.SIZE_UNITS, download.sizeUnit) { set(Download(download.size, it, download.speed, download.speedUnit)) }
        OutlinedTextField(
            value = speed,
            onValueChange = { text ->
                speed = text
                if (Convert.parse(text) != null) set(Download(download.size, download.sizeUnit, text.trim().replace(',', '.'), download.speedUnit))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 4.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_dltime_speed)) },
            suffix = { Text(download.speedUnit) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Chips(DownloadTime.SPEED_UNITS, download.speedUnit) { set(Download(download.size, download.sizeUnit, download.speed, it)) }
        Text(
            durationText(download.seconds()), Modifier.padding(horizontal = 24.dp).padding(top = 12.dp),
            style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold), color = scheme.onSurface,
        )
        Text(
            stringResource(R.string.tile_dltime_note), Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(units: List<String>, selected: String, onPick: (String) -> Unit) {
    FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (unit in units) FilterChip(selected = unit == selected, onClick = { onPick(unit) }, label = { Text(unit) })
    }
}
