package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The unit converter tile (owner, 2026-12-03): the tile shows the last conversion, a tap opens the converter.

private fun Convert.Kind.title(): Int = when (this) {
    Convert.Kind.LENGTH -> R.string.tile_convert_length
    Convert.Kind.WEIGHT -> R.string.tile_convert_weight
    Convert.Kind.TEMPERATURE -> R.string.tile_convert_temperature
    Convert.Kind.VOLUME -> R.string.tile_convert_volume
    Convert.Kind.SPEED -> R.string.tile_convert_speed
    Convert.Kind.TIME -> R.string.tile_convert_time
    Convert.Kind.DATA -> R.string.tile_convert_data
    Convert.Kind.CURRENCY -> R.string.tile_convert_currency
}

/** How a unit is shown: its symbol, but days, weeks, months and years in the user's language ("d" is "T" in German). */
@Composable
private fun unitLabel(unit: String): String = when (unit) {
    "d" -> stringResource(R.string.tile_unit_day)
    "wk" -> stringResource(R.string.tile_unit_week)
    "mo" -> stringResource(R.string.tile_unit_month)
    "yr" -> stringResource(R.string.tile_unit_year)
    else -> unit
}

/** What the converter is set to: kind, units and the number typed. */
private class Setting(val kind: Convert.Kind, val from: String, val to: String, val value: String) {
    fun save(config: Map<String, String>) = config + mapOf("kind" to kind.key, "from" to from, "to" to to, "value" to value)

    companion object {
        fun of(config: Map<String, String>): Setting {
            val kind = Convert.Kind.of(config["kind"])
            val units = Convert.units(kind)
            val (a, b) = Convert.defaults(kind)
            val from = config["from"]?.takeIf { it in units } ?: a
            val to = config["to"]?.takeIf { it in units } ?: b
            return Setting(kind, from, to, config["value"]?.takeIf { Convert.parse(it) != null } ?: "1")
        }
    }
}

/** The rates for currencies (one euro in each), cached ones at once, fresh ones when they come; null before. */
@Composable
private fun rememberRates(needed: Boolean): Map<String, Double>? {
    val context = LocalContext.current
    val targets = remember { TileData.CURRENCIES.filter { it != "EUR" } }
    var rates by remember { mutableStateOf(TileData.cachedRates("EUR", targets)?.rates) }
    LaunchedEffect(needed) {
        if (!needed) return@LaunchedEffect
        withContext(Dispatchers.IO) { TileData.rates(context, "EUR", targets) }?.let { rates = it.rates }
    }
    return rates
}

@Composable
private fun result(setting: Setting, rates: Map<String, Double>?): String? {
    val value = Convert.parse(setting.value) ?: return null
    val out = Convert.convert(setting.kind, value, setting.from, setting.to, rates) ?: return null
    return Convert.format(out, money = setting.kind == Convert.Kind.CURRENCY) + " " + unitLabel(setting.to)
}

@Composable
internal fun ConvertTile(tile: HomeTile, colors: TileColors) {
    val setting = remember(tile.config) { Setting.of(tile.config) }
    val rates = rememberRates(setting.kind == Convert.Kind.CURRENCY)
    Row {
        Column(Modifier.weight(1f)) {
            Label(stringResource(setting.kind.title()), colors, TileType.CONVERT)
            Spacer(Modifier.height(4.dp))
            Small(setting.value.replace('.', java.text.DecimalFormatSymbols.getInstance().decimalSeparator) + " " + unitLabel(setting.from) + " =", colors)
            Big(result(setting, rates) ?: stringResource(R.string.tile_offline), colors, 22.sp)
        }
        // a full tile also shows the number in other units of the kind (owner, 2026-12-04: use the room)
        if (tile.full) {
            val value = Convert.parse(setting.value)
            val others = if (value == null) emptyList() else Convert.others(setting.kind, value, setting.from, setting.to, rates)
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 22.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for ((unit, out) in others) Small("= " + Convert.format(out, money = setting.kind == Convert.Kind.CURRENCY) + " " + unitLabel(unit), colors)
            }
        }
    }
}

/** The converter: kind, the number, from and to (swapped with the arrows), the result. Every change is kept. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConvertSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var setting by remember { mutableStateOf(Setting.of(config)) }
    var typed by remember { mutableStateOf(setting.value) }
    val rates = rememberRates(setting.kind == Convert.Kind.CURRENCY)
    fun set(next: Setting) {
        setting = next
        onSave(next.save(config))
    }
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.tile_convert)) {
        val scheme = MaterialTheme.colorScheme
        FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in Convert.Kind.entries) {
                FilterChip(selected = kind == setting.kind, onClick = {
                    if (kind != setting.kind) {
                        val (a, b) = Convert.defaults(kind)
                        set(Setting(kind, a, b, setting.value))
                    }
                }, label = { Text(stringResource(kind.title())) })
            }
        }
        OutlinedTextField(
            value = typed,
            onValueChange = { text ->
                typed = text
                if (Convert.parse(text) != null) set(Setting(setting.kind, setting.from, setting.to, text.trim().replace(',', '.')))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            singleLine = true,
            suffix = { Text(unitLabel(setting.from)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        UnitChips(setting.kind, setting.from) { set(Setting(setting.kind, it, setting.to, setting.value)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                result(setting, rates) ?: stringResource(R.string.tile_offline), Modifier.weight(1f),
                style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold), color = scheme.onSurface,
            )
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable { set(Setting(setting.kind, setting.to, setting.from, setting.value)) },
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.outline_swap_vert_black_24), null, colorFilter = ColorFilter.tint(scheme.primary))
            }
        }
        UnitChips(setting.kind, setting.to) { set(Setting(setting.kind, setting.from, it, setting.value)) }
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitChips(kind: Convert.Kind, selected: String, onPick: (String) -> Unit) {
    FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (unit in Convert.units(kind)) FilterChip(selected = unit == selected, onClick = { onPick(unit) }, label = { Text(unitLabel(unit)) })
    }
}
