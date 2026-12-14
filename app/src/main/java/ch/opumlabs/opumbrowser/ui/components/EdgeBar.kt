package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A viewer's bar that comes from the edge it belongs to ([top] or bottom) and goes back there. AnimatedVisibility's own
 * default grows out of a corner, which looks as if the bar flew in from the side.
 */
@Composable
fun EdgeBar(visible: Boolean, top: Boolean, modifier: Modifier = Modifier, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    AnimatedVisibility(
        visible, modifier,
        enter = fadeIn() + slideInVertically { if (top) -it else it },
        exit = fadeOut() + slideOutVertically { if (top) -it else it },
        content = content,
    )
}
