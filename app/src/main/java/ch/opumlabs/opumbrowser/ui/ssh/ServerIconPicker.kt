package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ssh.ServerIcon
import ch.opumlabs.opumbrowser.start.TileBadge
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The server form's icon choice (2026-12-06): a row with the icon in use and its name; tapped, it opens the choices —
 * Automatic, the systems' logos and the devices. [detected] is what [ch.opumlabs.opumbrowser.ssh.OsDetect] found.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerIconPicker(icon: String, detected: String, color: Int, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shown = if (icon.isNotEmpty()) icon else detected.takeIf { it.isNotEmpty() }?.let { ServerIcon.os(it) }
    val autoLabel = stringResource(R.string.ssh_icon_auto)
    val title = when {
        icon.isEmpty() -> ServerIcon.systemName(shown)?.let { stringResource(R.string.ssh_icon_auto_found, it) } ?: autoLabel
        else -> nameOf(icon)
    }
    Text(
        stringResource(R.string.ssh_icon), style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
    )
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Choice(shown, color, dark, 36.dp, selected = false, description = null)
        Text(title, Modifier.weight(1f).padding(start = 16.dp))
        Icon(if (open) Sym.KeyboardArrowUp else Sym.KeyboardArrowDown, null)
    }
    if (!open) return
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(
            stringResource(R.string.ssh_icon_auto_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { onPick(ServerIcon.AUTO) }.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Choice(detected.takeIf { it.isNotEmpty() }?.let { ServerIcon.os(it) }, color, dark, 40.dp, selected = icon.isEmpty(), description = null)
            Text(autoLabel, Modifier.padding(start = 12.dp))
        }
        Heading(stringResource(R.string.ssh_icon_systems))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((slug, name, _) in ServerIcon.SYSTEMS) {
                val key = ServerIcon.os(slug)
                Choice(key, color, dark, 40.dp, selected = key == icon, description = name, onClick = { onPick(key) })
            }
        }
        Heading(stringResource(R.string.ssh_icon_devices))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((name, label, _) in ServerIcon.DEVICES) {
                val key = ServerIcon.device(name)
                Choice(key, color, dark, 40.dp, selected = key == icon, description = stringResource(label), onClick = { onPick(key) })
            }
        }
    }
}

@Composable
private fun nameOf(key: String): String =
    ServerIcon.systemName(key) ?: ServerIcon.deviceName(key).takeIf { it != 0 }?.let { stringResource(it) } ?: ""

@Composable
private fun Heading(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
    )
}

/** One icon on its disc ([key] null: a letter-less grey disc with the terminal sign, as Automatic without a find). */
@Composable
private fun Choice(key: String?, color: Int, dark: Boolean, size: Dp, selected: Boolean, description: String?, onClick: (() -> Unit)? = null) {
    val res = ServerIcon.drawable(key).takeIf { it != 0 } ?: R.drawable.ic_server_terminal
    val logo = ServerIcon.isLogo(key)
    var modifier = Modifier.size(size + 8.dp)
    if (onClick != null) {
        modifier = modifier.clickable(role = Role.RadioButton, onClick = onClick).semantics {
            this.selected = selected
            if (description != null) contentDescription = description
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (selected) Box(Modifier.size(size + 6.dp).border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary), CircleShape))
        TileBadge.Icon(res, logo, if (key == null) 0 else color, dark, Modifier.size(size))
    }
}
