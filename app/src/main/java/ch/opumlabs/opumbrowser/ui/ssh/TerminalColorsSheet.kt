package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ssh.TerminalThemes
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.state.AppState

/** The shown name of the terminal colours [id] ("" = follow the app theme). */
@Composable
fun terminalColorsName(id: String): String {
    val theme = TerminalThemes.of(id) ?: return stringResource(R.string.ssh_colors_app)
    return theme.name ?: stringResource(R.string.ssh_colors_classic)
}

/**
 * Picks the terminal's colours (2026-12-07): Follow app theme, or one of [TerminalThemes], each with a small terminal
 * drawn in its colours (a prompt, a listing, red / green / yellow words), so the choice is seen before it is made.
 */
@Composable
fun TerminalColorsSheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val dark = AppState.darkUiFlow.collectAsState().value
    val scheme = MaterialTheme.colorScheme
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.ssh_colors)) {
        for (id in listOf(TerminalThemes.FOLLOW_APP) + TerminalThemes.ALL.map { it.id }) {
            val pick = { onSelect(id); close() }
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = pick).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = id == selected, onClick = pick)
                    Text(terminalColorsName(id), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                }
                Preview(SshColors.of(id, scheme, dark))
            }
        }
        Spacer(Modifier.padding(bottom = 12.dp))
    }
}

@Composable
private fun Preview(c: SshColors.Colors) {
    fun col(i: Int) = Color(c.ansi[i])
    val fg = Color(c.foreground)
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = col(10))) { append("me@server") }
        withStyle(SpanStyle(color = fg)) { append(":") }
        withStyle(SpanStyle(color = col(12))) { append("~") }
        withStyle(SpanStyle(color = fg)) { append("$ ls\n") }
        withStyle(SpanStyle(color = col(4))) { append("docs  ") }
        withStyle(SpanStyle(color = col(2))) { append("run.sh  ") }
        withStyle(SpanStyle(color = col(6))) { append("link  ") }
        withStyle(SpanStyle(color = fg)) { append("notes.txt\n") }
        withStyle(SpanStyle(color = col(1))) { append("error ") }
        withStyle(SpanStyle(color = col(3))) { append("warning ") }
        withStyle(SpanStyle(color = col(5))) { append("info ") }
        withStyle(SpanStyle(color = Color(c.background), background = Color(c.cursor))) { append(" ") }
    }
    Text(
        text, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 3, softWrap = false,
        modifier = Modifier.padding(start = 52.dp, end = 12.dp, bottom = 6.dp).fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .background(Color(c.background), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
