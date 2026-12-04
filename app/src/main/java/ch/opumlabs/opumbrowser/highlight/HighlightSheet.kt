package ch.opumlabs.opumbrowser.highlight

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetTitle
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow

/** The marks' colours, as the page shows them ([HighlightJs]), for the sheet and the list. */
internal val highlightColors = listOf(Color(0x73FFD600), Color(0x614CAF50), Color(0x6142A5F5), Color(0x54EC407A))

/** The colours' names, for TalkBack. */
internal val highlightColorNames = intArrayOf(AppR.string.highlight_yellow, AppR.string.highlight_green, AppR.string.highlight_blue, AppR.string.highlight_pink)

/** A tapped mark (browser page or reader): the passage, its colour and note; save or delete. [onChanged] marks again. */
class HighlightSheet(context: Context, item: Highlight, onChanged: () -> Unit) : ComposeBottomDialog(context) {
    init {
        setSheet {
            HighlightForm(item, onDone = { changed -> dismiss(); if (changed) onChanged() })
        }
        show()
    }
}

/** The passage with its colour and note; [onDone] closes (true: something was saved or deleted). */
@Composable
fun HighlightForm(item: Highlight, onDone: (Boolean) -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var color by remember { mutableIntStateOf(item.color.coerceIn(0, HighlightText.COLORS - 1)) }
    var note by remember { mutableStateOf(item.note.orEmpty()) }
    SheetTitle(stringResource(AppR.string.highlight), item.title)
    Text(
        item.quote,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
            .background(highlightColors[color], RoundedCornerShape(6.dp))
            .heightIn(max = 180.dp).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
    )
    ColorChoice(color, onSelect = { color = it }, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
    OutlinedTextField(
        value = note,
        onValueChange = { note = it.take(4000) },
        label = { Text(stringResource(AppR.string.highlight_note)) },
        minLines = 2,
        maxLines = 6,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
    )
    Spacer(Modifier.padding(top = 8.dp))
    DialogButtonRow {
        DialogButton(stringResource(AppR.string.highlight_delete), filled = false, onClick = {
            Background.run(app) { Highlights.remove(app, item.id) }
            showToast(app, AppR.string.highlight_deleted)
            onDone(true)
        })
        DialogButton(stringResource(AppR.string.save), onClick = {
            val changed = color != item.color || note.trim() != item.note.orEmpty().trim()
            if (changed) {
                HighlightPage.lastColor = color
                Background.run(app) { Highlights.update(app, item.id, color, note) }
            }
            onDone(changed)
        })
    }
}

/** The four colours as round buttons, the chosen one ringed. */
@Composable
internal fun ColorChoice(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ring = MaterialTheme.colorScheme.onSurface
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        highlightColors.forEachIndexed { index, c ->
            val name = stringResource(highlightColorNames[index])
            Box(
                Modifier.size(40.dp)
                    .then(if (index == selected) Modifier.border(2.dp, ring, CircleShape) else Modifier)
                    .padding(4.dp)
                    .background(c.copy(alpha = 0.9f), CircleShape)
                    .clickable(role = Role.RadioButton) { onSelect(index) }
                    .semantics { contentDescription = name; this.selected = index == selected },
            )
        }
    }
}
