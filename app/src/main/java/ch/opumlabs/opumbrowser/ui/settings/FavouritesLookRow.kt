package ch.opumlabs.opumbrowser.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.start.FavouriteLook

/**
 * "Favourites look" on the start page's settings (2026-12-06): the three looks of [FavouriteLook] as small pictures of
 * the favourites grid, the chosen one framed in the theme colour.
 */
@Composable
fun FavouritesLookRow(title: String, selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val names = listOf(R.string.look_icons, R.string.look_cards, R.string.look_large)
            for (look in FavouriteLook.ICONS..FavouriteLook.LARGE) {
                val chosen = look == selected
                val name = stringResource(names[look])
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(look) }
                        .semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = chosen },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val frame = if (chosen) scheme.primary else scheme.outlineVariant
                    Canvas(
                        Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(14.dp))
                            .border(if (chosen) 2.dp else 1.dp, frame, RoundedCornerShape(14.dp)),
                    ) {
                        drawRect(scheme.surfaceContainer)
                        drawLook(look, scheme.surfaceContainerHighest, scheme.onSurfaceVariant.copy(alpha = 0.55f), if (chosen) scheme.primary else scheme.onSurfaceVariant)
                    }
                    Text(
                        name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                        color = if (chosen) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }
}

/** A sketch of the grid of [look]: cards, discs and name lines, two rows. */
private fun DrawScope.drawLook(look: Int, card: Color, line: Color, icon: Color) {
    val columns = if (look == FavouriteLook.LARGE) 3 else 4
    val rows = 2
    val pad = 8.dp.toPx()
    val gap = 4.dp.toPx()
    val cellW = (size.width - 2 * pad - (columns - 1) * gap) / columns
    val cellH = (size.height - 2 * pad - (rows - 1) * gap) / rows
    for (r in 0 until rows) for (c in 0 until columns) {
        val left = pad + c * (cellW + gap)
        val top = pad + r * (cellH + gap)
        if (FavouriteLook.card(look)) {
            drawRoundRect(card, Offset(left, top), Size(cellW, cellH), CornerRadius(5.dp.toPx()))
        }
        val disc = when (look) {
            FavouriteLook.ICONS -> cellW * 0.62f
            FavouriteLook.LARGE -> cellW * 0.48f
            else -> cellW * 0.42f
        }.coerceAtMost(cellH * 0.6f)
        val centre = Offset(left + cellW / 2f, top + cellH * 0.12f + disc / 2f)
        // a disc only without a card, like the start page
        if (FavouriteLook.card(look)) {
            drawCircle(icon, disc / 3f, centre)
        } else {
            drawCircle(icon.copy(alpha = 0.35f), disc / 2f, centre)
            drawCircle(icon, disc / 4.5f, centre)
        }
        val lineW = cellW * if (look == FavouriteLook.LARGE) 0.62f else 0.55f
        val lineH = (if (look == FavouriteLook.LARGE) 3.dp else 2.dp).toPx()
        drawRoundRect(
            line, Offset(left + (cellW - lineW) / 2f, centre.y + disc / 2f + cellH * 0.1f), Size(lineW, lineH),
            CornerRadius(lineH / 2f),
        )
    }
}
