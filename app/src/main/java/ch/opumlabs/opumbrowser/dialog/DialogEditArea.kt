package ch.opumlabs.opumbrowser.dialog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.web.AreaRule

/**
 * Details of a picked part (Block area): the filter rule for [site] in its parts ([css], [attrs]: see [AreaRule]). A tick
 * takes a part into the rule, a tap on its text edits it ([DialogEditCmd]). [onChange] hears every change, so the page
 * behind marks what the rule fits; "Hide" hands the rule to [onHide]. Shows itself.
 */
class DialogEditArea(
    private val activity: android.app.Activity,
    private val site: String,
    css: String,
    attrs: List<String>,
    private val onChange: (String) -> Unit,
    private val onHide: (String) -> Unit,
) : ComposeBottomDialog(activity) {
    private val first = AreaRule.of(css, attrs)
    private var rule by mutableStateOf(first)
    private var child: ComposeBottomDialog? = null

    init {
        setSheet {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.details), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { change(first) }) {
                    Icon(painterResource(R.drawable.outline_replay_black_20), stringResource(R.string.reset))
                }
                IconButton(onClick = { open(DialogGuideArea(activity, 2)) }) {
                    Icon(painterResource(R.drawable.outline_help_black_24), stringResource(R.string.a11y_help))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SelectionContainer(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text("$site##${rule.css()}", style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                }
                rule.levels.forEachIndexed { i, level ->
                    Surface(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            PartRow(i, -1, level.tag)
                            level.attrs.forEachIndexed { j, part -> PartRow(i, j, part) }
                        }
                    }
                }
            }
            DialogButtonRow {
                DialogButton(stringResource(R.string.area_hide), { hideMarked() }, enabled = rule.css().isNotEmpty())
            }
        }
        show()
    }

    @Composable
    private fun PartRow(level: Int, index: Int, part: AreaRule.Part) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (index < 0) "<${part.text}>" else part.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f).clickable { edit(level, index, part) }.padding(start = if (index < 0) 16.dp else 32.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            )
            Checkbox(checked = part.on, onCheckedChange = { on -> change(rule.with(level, index) { it.copy(on = on) }) })
        }
    }

    private fun change(next: AreaRule) {
        rule = next
        onChange(next.css())
    }

    private fun edit(level: Int, index: Int, part: AreaRule.Part) {
        open(DialogEditCmd(activity, 0L, part.text, true, object : EditUrlListener {
            override fun onSaved(id: Long, path: String?, extra: String?) {
                change(rule.with(level, index) { AreaRule.Part(path.orEmpty(), !path.isNullOrEmpty()) })
            }
        }))
    }

    private fun open(dialog: ComposeBottomDialog) {
        child?.dismiss()
        child = dialog
        dialog.setOnDismissListener { child = null }
    }

    private fun hideMarked() {
        onHide(rule.css())
        dismiss()
    }

    override fun dismiss() {
        child?.dismiss()
        child = null
        super.dismiss()
    }
}
