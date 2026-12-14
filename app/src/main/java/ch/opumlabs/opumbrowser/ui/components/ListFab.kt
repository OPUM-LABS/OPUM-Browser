package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp

/**
 * Whether a list's [ListFab] shows its label: it shrinks to its icon while the list is scrolled down (the label would
 * cover rows) and grows back when scrolled up. Put [connection] on a parent of the list (`Modifier.nestedScroll`).
 */
class FabScroll {
    var expanded by mutableStateOf(true)
        private set
    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -1f) expanded = false else if (available.y > 1f) expanded = true
            return Offset.Zero
        }
    }
}

@Composable
fun rememberFabScroll(): FabScroll = remember { FabScroll() }

/**
 * A list's add button (2026-12-10, Material 3 Expressive): rounder, squishes when pressed and springs back, and shows
 * [label] next to its [icon] until the list is scrolled ([FabScroll]).
 */
@Composable
fun ListFab(
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    icon: @Composable () -> Unit = { Icon(Sym.Add, contentDescription = null) },
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "fab")
    ExtendedFloatingActionButton(
        text = { Text(label) }, icon = icon, onClick = onClick, expanded = expanded,
        shape = RoundedCornerShape(20.dp), interactionSource = source,
        // the button reads out neither its text nor the icon by itself
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }.semantics { contentDescription = label },
    )
}
