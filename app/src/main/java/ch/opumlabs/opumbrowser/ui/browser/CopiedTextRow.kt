package ch.opumlabs.opumbrowser.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp

/**
 * The "Copied text" row: the copy icon, [text] (the label or the preview), the eye ([preview] shown or not) and the
 * fill arrow (down-left when [reversed], the bar below). Used by the search panel (the old `ClipRow` view went with the old panel, 2026-12-03).
 */
@androidx.compose.runtime.Composable
internal fun CopiedTextRow(
    text: String,
    preview: Boolean,
    reversed: Boolean,
    onOpen: () -> Unit,
    onTogglePreview: () -> Unit,
    onFill: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowHeight = with(LocalDensity.current) { MainApp.dp48.toDp() }
    Row(
        modifier.clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(rowHeight).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.outline_content_copy_black_20), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            text = text,
            fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        IconButton(onClick = onTogglePreview) {
            Icon(
                painterResource(if (preview) R.drawable.outline_visibility_off_black_20 else R.drawable.outline_visibility_black_20),
                stringResource(R.string.preview), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onFill) {
            Icon(
                painterResource(if (reversed) R.drawable.outline_south_west_black_20 else R.drawable.outline_north_west_black_20),
                stringResource(android.R.string.paste), tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
