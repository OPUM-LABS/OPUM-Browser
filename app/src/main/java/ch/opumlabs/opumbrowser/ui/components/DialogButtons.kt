package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// A sheet's main action (2026-12-03, dialog redesign, owner's choice in the download dialog): a big full-width button
// under the content instead of a small text button in the corner. Several buttons share the line equally.

/** The line under a sheet's content that holds its [DialogButton]s. */
@Composable
fun DialogButtonRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/**
 * One button in a [DialogButtonRow]: filled for the action itself; outlined ([filled] false) for a second choice or
 * for stopping work under way (cancel), so a filled button always means "do it". [danger]: the action removes something
 * (delete): filled in the error colour. [icon]: a drawable before the text.
 */
@Composable
fun RowScope.DialogButton(
    text: String, onClick: () -> Unit, enabled: Boolean = true, filled: Boolean = true, danger: Boolean = false, icon: Int = 0,
) {
    val modifier = Modifier.weight(1f).height(48.dp)
    val label: @Composable RowScope.() -> Unit = {
        if (icon != 0) {
            Icon(painterResource(icon), null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, maxLines = 1)
    }
    if (filled && danger) {
        val scheme = MaterialTheme.colorScheme
        Button(
            onClick = onClick, modifier = modifier, enabled = enabled, content = label,
            colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
        )
    } else if (filled) Button(onClick = onClick, modifier = modifier, enabled = enabled, content = label)
    else OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, content = label)
}

/** True for labels that stop work under way: their button is outlined. */
fun isStopLabel(res: Int): Boolean =
    res == ch.opumlabs.opumbrowser.R.string.cancel || res == ch.opumlabs.opumbrowser.R.string.canceling
