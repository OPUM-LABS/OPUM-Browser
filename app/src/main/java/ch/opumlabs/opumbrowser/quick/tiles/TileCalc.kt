package ch.opumlabs.opumbrowser.quick.tiles

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import java.math.BigDecimal
import java.text.DecimalFormatSymbols

// The calculator tile (owner, 2026-12-03): the tile shows the last result, a tap opens the keypad. Everything is worked
// out on the phone ([Calc]); the last sums are kept in the tile's settings (and so in backups).

/** The last result and its sum, or a hint to tap. */
@Composable
internal fun CalcTile(tile: HomeTile, colors: TileColors) {
    val history = remember(tile.config) { Calc.history(tile.cfg("history")) }
    val last = history.firstOrNull()
    Row {
        Column(Modifier.weight(1f)) {
            Label(stringResource(R.string.tile_calc), colors, TileType.CALC)
            Spacer(Modifier.height(2.dp))
            if (last == null) {
                Big("0", colors)
                Small(stringResource(R.string.tile_calc_tap), colors)
                return@Column
            }
            Big(resultText(last.result), colors)
            Small(Calc.display(last.input), colors)
        }
        // a full tile also shows the sums before (owner, 2026-12-04: use the room)
        if (tile.full && history.size > 1) {
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (earlier in history.drop(1).take(3)) Small(Calc.display(earlier.input) + " = " + resultText(earlier.result), colors)
            }
        }
    }
}

/** A stored result as it is shown. */
private fun resultText(result: String): String =
    try { Calc.format(BigDecimal(result.removePrefix("("))) } catch (_: NumberFormatException) { result }

/** The keypad: the last sums (a tap takes one up again), the sum and its result as it is typed, and the keys. */
@Composable
internal fun CalcSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    val context = LocalContext.current
    var history by remember { mutableStateOf(config["history"]) }
    var input by remember { mutableStateOf("") }
    // after "=" the result stands; a digit then starts a new sum, an operator goes on with the result
    var done by remember { mutableStateOf(false) }
    val preview = if (Calc.hasOperation(input)) Calc.evaluate(input) else null

    fun press(key: Char) {
        input = if (done && (key.isDigit() || key == '.')) Calc.type("", key) else Calc.type(input, key)
        done = false
    }
    fun equals() {
        val value = Calc.evaluate(input) ?: return
        if (!Calc.hasOperation(input)) return
        val result = Calc.asInput(value)
        history = Calc.addToHistory(history, Calc.Entry(input, result))
        onSave(config + ("history" to history.orEmpty()))
        input = result
        done = true
    }

    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.tile_calc)) {
        val scheme = MaterialTheme.colorScheme
        // the last sums above the display, newest at the bottom like a paper roll: the sheet grows upwards, so the
        // keys stay where they are after the first "=" (a list under them moved them under the finger)
        val list = remember(history) { Calc.history(history).reversed() }
        if (list.isNotEmpty()) {
            val roll = rememberScrollState()
            LaunchedEffect(list) { roll.scrollTo(roll.maxValue) }
            Column(Modifier.fillMaxWidth().heightIn(max = 120.dp).verticalScroll(roll)) {
                for (entry in list) {
                    Row(
                        Modifier.fillMaxWidth().clickable { input = entry.result; done = true }.padding(horizontal = 24.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(Calc.display(entry.input) + " =", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                        Spacer(Modifier.width(8.dp))
                        Text(resultText(entry.result), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        // the display
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (input.isEmpty()) "0" else Calc.display(input),
                    Modifier.weight(1f),
                    style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.End),
                    color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                BackspaceKey(enabled = input.isNotEmpty(), onClick = { input = Calc.backspace(input); done = false }, onLongClick = { input = ""; done = false })
            }
            // the result so far; a tap copies it
            val shown = preview?.let { Calc.format(it) } ?: ""
            Text(
                shown,
                Modifier.fillMaxWidth().heightIn(min = 28.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = shown.isNotEmpty()) { copy(context, shown) }.padding(end = 48.dp),
                style = TextStyle(fontSize = 20.sp, textAlign = TextAlign.End),
                color = scheme.onSurfaceVariant, maxLines = 1,
            )
        }
        Spacer(Modifier.height(12.dp))
        val point = DecimalFormatSymbols.getInstance().decimalSeparator.toString()
        val rows = listOf(
            listOf("C", "( )", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("±", "0", point, "="),
        )
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (label in row) {
                        val kind = when (label) {
                            "=" -> KeyKind.EQUALS
                            "÷", "×", "−", "+" -> KeyKind.OPERATOR
                            "C", "( )", "%", "±" -> KeyKind.FUNCTION
                            else -> KeyKind.DIGIT
                        }
                        Key(label, kind, Modifier.weight(1f)) {
                            when (label) {
                                "C" -> { input = ""; done = false }
                                "( )" -> { input = Calc.bracket(input); done = false }
                                "±" -> { input = Calc.negate(input); done = false }
                                "=" -> equals()
                                "÷" -> press('/')
                                "×" -> press('*')
                                "−" -> press('-')
                                point -> press('.')
                                else -> press(label[0])
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

private enum class KeyKind { DIGIT, FUNCTION, OPERATOR, EQUALS }

@Composable
private fun Key(label: String, kind: KeyKind, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val (back, text) = when (kind) {
        KeyKind.DIGIT -> scheme.surfaceContainerHighest to scheme.onSurface
        KeyKind.FUNCTION -> scheme.secondaryContainer to scheme.onSecondaryContainer
        KeyKind.OPERATOR -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        KeyKind.EQUALS -> scheme.primary to scheme.onPrimary
    }
    Box(
        modifier.height(56.dp).clip(RoundedCornerShape(16.dp)).background(back).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium), color = text)
    }
}

/** Deletes the last key; a long press clears the sum. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BackspaceKey(enabled: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f)
    Box(
        Modifier.size(40.dp).clip(CircleShape).combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.outline_backspace_black_24), stringResource(R.string.delete), colorFilter = ColorFilter.tint(tint))
    }
}

/** Copies [text]; Android 13 and later confirm it themselves. */
private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.tile_calc), text.replace('−', '-')))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.copied_clipboard, Toast.LENGTH_SHORT).show()
}
