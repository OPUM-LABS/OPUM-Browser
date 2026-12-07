package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.theme.OpumDimens

/**
 * The one guide / hint card (2026-11-20; in the theme's colours since 2026-12-07, like the tip cards): a rounded card
 * in the primary container colour with a shadow, the [icon] and [text] in its own text colour,
 * and a close button in the corner when [onClose] is set. Used by the full-page capture's note on its two
 * capture ways and the full-screen video guide (the one-time pinch guides were removed on 2026-12-07: everyone knows pinch).
 */
@Composable
fun GuideCard(text: String, modifier: Modifier = Modifier, icon: Int? = null, iconSize: Dp = 48.dp, onClose: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val tone = scheme.primaryContainer
    val ink = scheme.onPrimaryContainer
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(OpumDimens.popupCorner),
        // solid also with Glass: it sits over the text it explains, and a see-through card showed its own shadow
        color = tone,
        contentColor = ink,
        shadowElevation = 6.dp,
    ) {
        Box {
            Column(
                Modifier.widthIn(max = 320.dp).padding(horizontal = 24.dp, vertical = 20.dp).padding(top = if (onClose != null) 16.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (icon != null) Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(iconSize).padding(bottom = 8.dp))
                Text(text, color = ink, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            if (onClose != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp)
                        .clickable(remember { MutableInteractionSource() }, ripple(bounded = false, radius = 20.dp, color = ink)) { onClose() }
                        .background(ink.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(R.drawable.outline_close_white_24), null, tint = ink, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}
