package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * One choice of [count] side by side (2026-12-10): Material 3 Expressive connected buttons, as the tab overview's
 * Tabs | Incognito. The chosen one is filled and fully round, the pressed one widens a little and its corners morph.
 * All are as tall as the tallest, so a two-line label does not make its button stick out. [label] draws button i.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChoiceButtons(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: @Composable (Int) -> Unit,
) {
    ButtonGroup(
        overflowIndicator = {},
        modifier = modifier.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        for (i in 0 until count) {
            customItem(
                {
                    val source = remember { MutableInteractionSource() }
                    ToggleButton(
                        checked = i == selected,
                        onCheckedChange = { if (i != selected) onSelect(i) },
                        modifier = Modifier.weight(1f).fillMaxHeight().animateWidth(source),
                        enabled = enabled,
                        interactionSource = source,
                        shapes = when {
                            count == 1 -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            i == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    ) { label(i) }
                },
                {},
            )
        }
    }
}
