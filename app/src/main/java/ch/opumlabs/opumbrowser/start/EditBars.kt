package ch.opumlabs.opumbrowser.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * The favourites editor's bars, as before: a header with back, the count and "select all", the rounded page corners,
 * and an action bar with Delete (one or more selected) and Edit (exactly one).
 */
@Composable
fun EditBarsContent(
    night: Boolean,
    selected: Int,
    total: Int,
    headHeight: Dp,
    onBack: () -> Unit,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
) {
    val density = LocalDensity.current
    val barColor = if (night) Color.Black else Color(0xFFF8F8F8)
    val textColor = if (night) Color(0xFFFAFAFA) else Color.Black
    val action = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(night))
    val actionOff = if (night) Color(0xFF808080) else Color(0xFFDADADA)
    val barH = with(density) { MainApp.dp48.toDp() }
    val corner = with(density) { MainApp.dp16.toDp() }
    val edge = with(density) { MainApp.dp8.toDp() }
    val button = with(density) { MainApp.dp48.toDp() }
    Column(Modifier.fillMaxSize()) {
        // header; taps on it must not reach the grid
        Row(
            Modifier.fillMaxWidth().height(headHeight).background(barColor)
                .clickable(remember { MutableInteractionSource() }, null) { },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = edge).size(button)) {
                Icon(painterResource(R.drawable.outline_chevron_left_black_24), contentDescription = stringResource(R.string.navigate_up), tint = textColor)
            }
            Text(
                stringResource(R.string.quick_access), color = textColor, fontSize = 18.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = (with(density) { MainApp.dp64.toDp() } - button - edge).coerceAtLeast(0.dp)),
            )
            Text(TextFormat.countLabel(selected, total), color = textColor, fontSize = 16.sp, maxLines = 1, modifier = Modifier.padding(horizontal = edge))
            val all = total > 0 && selected >= total
            IconButton(onClick = onToggleAll, modifier = Modifier.size(button)) {
                Icon(
                    painterResource(if (all) R.drawable.baseline_check_circle_black_24 else R.drawable.outline_radio_button_unchecked_black_24),
                    contentDescription = stringResource(android.R.string.selectAll), tint = if (all) Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(night)) else textColor,
                )
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.fillMaxWidth().height(with(density) { MainApp.dp16.toDp() }).background(Brush.verticalGradient(listOf(Color(0x26000000), Color.Transparent))))
            Corner(if (night) R.drawable.round_top_left_b else R.drawable.round_top_left_g, corner, Alignment.TopStart)
            Corner(if (night) R.drawable.round_top_right_b else R.drawable.round_top_right_g, corner, Alignment.TopEnd)
            Corner(if (night) R.drawable.round_bot_left_b else R.drawable.round_bot_left_g, corner, Alignment.BottomStart)
            Corner(if (night) R.drawable.round_bot_right_b else R.drawable.round_bot_right_g, corner, Alignment.BottomEnd)
        }
        Row(Modifier.fillMaxWidth().height(barH).background(barColor)) {
            TextButton(
                onClick = onDelete, enabled = selected > 0, modifier = Modifier.weight(1f).fillMaxHeight(),
                colors = ButtonDefaults.textButtonColors(contentColor = action, disabledContentColor = actionOff),
            ) { Text(stringResource(R.string.delete), fontSize = 16.sp) }
            TextButton(
                onClick = onEdit, enabled = selected == 1, modifier = Modifier.weight(1f).fillMaxHeight(),
                colors = ButtonDefaults.textButtonColors(contentColor = action, disabledContentColor = actionOff),
            ) { Text(stringResource(R.string.edit), fontSize = 16.sp) }
        }
    }
}

@Composable
private fun BoxScope.Corner(res: Int, size: Dp, align: Alignment) {
    Icon(painterResource(res), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.align(align).size(size))
}
