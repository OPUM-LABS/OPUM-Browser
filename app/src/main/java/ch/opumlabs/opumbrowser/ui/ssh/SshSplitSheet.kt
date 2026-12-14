package ch.opumlabs.opumbrowser.ui.ssh

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetTitle

/**
 * The SSH menu's Split screen (2026-12-08), as the browser's: a session alone — what goes in the other half, one of
 * the other open sessions or a saved server (it connects there); a split — separate the halves, close the focused one,
 * or swap them.
 */
class SshSplitSheet(
    context: Context,
    split: Boolean,
    sessions: List<SshConnection>,
    hosts: List<SshHost>,
    private val onSession: (SshConnection) -> Unit,
    private val onHost: (SshHost) -> Unit,
    private val onSeparate: () -> Unit,
    private val onCloseSide: () -> Unit,
    private val onSwap: () -> Unit,
) : ComposeBottomDialog(context) {
    init {
        setSheet {
            if (split) {
                SheetTitle(stringResource(R.string.split_screen))
                ActionRow(R.drawable.outline_split_screen_black_24, stringResource(R.string.split_separate)) { dismiss(); onSeparate() }
                ActionRow(R.drawable.outline_close_black_24, stringResource(R.string.split_close_side)) { dismiss(); onCloseSide() }
                ActionRow(R.drawable.outline_swap_horiz_black_24, stringResource(R.string.split_swap)) { dismiss(); onSwap() }
            } else {
                SheetTitle(stringResource(R.string.split_screen), stringResource(R.string.split_pick))
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    if (sessions.isNotEmpty()) {
                        Heading(stringResource(R.string.ssh_split_sessions))
                        for (c in sessions) ServerRow(c.host, c.host.target.label()) { dismiss(); onSession(c) }
                    }
                    if (hosts.isNotEmpty()) {
                        Heading(stringResource(R.string.ssh_split_servers))
                        for (h in hosts) ServerRow(h, h.target.label()) { dismiss(); onHost(h) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        show()
    }
}

@Composable
private fun Heading(text: String) = Text(
    text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
)

@Composable
private fun ActionRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(icon), contentDescription = null, modifier = Modifier.padding(horizontal = 4.dp).size(24.dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
        )
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
    }
}

/** A server (of an open session or a saved one): its icon, name and address. */
@Composable
private fun ServerRow(host: SshHost, address: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val key = ch.opumlabs.opumbrowser.ssh.ServerIcon.shown(host)
        val res = ch.opumlabs.opumbrowser.ssh.ServerIcon.drawable(key)
        if (res != 0) {
            ch.opumlabs.opumbrowser.start.TileBadge.Icon(res, ch.opumlabs.opumbrowser.ssh.ServerIcon.isLogo(key), host.color, false, Modifier.size(32.dp))
        } else {
            Box(
                Modifier.size(32.dp).background(if (host.color != 0) Color(host.color or (0xFF shl 24)) else Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false)), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(SshIcons.Terminal, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
        Column(Modifier.padding(start = 16.dp)) {
            Text(host.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (address != host.title) Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
