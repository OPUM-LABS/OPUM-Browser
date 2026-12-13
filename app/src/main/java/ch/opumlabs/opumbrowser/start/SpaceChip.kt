package ch.opumlabs.opumbrowser.start

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.ui.browser.SpaceMenu
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.ssh.SshIcons

/**
 * The space in use at the top left of the start pages, opposite the ⋮ button (owner, 2026-12-13): its colour and name,
 * or SSH ([inSsh]); a tap lists the others. Only with something to switch to, a workspace or SSH, and never in
 * incognito, where a switch would end it and its tabs.
 */
@Composable
internal fun SpaceChip(style: StartStyle, actions: StartActions, modifier: Modifier, inSsh: Boolean = false) {
    val list by WorkspaceSettings.list.flow.collectAsState()
    val sshOn by MainSettings.sshOn.flow.collectAsState()
    val secret by SyncSettings.secretMode.flow.collectAsState()
    val spaces = remember(list) { Workspaces.all() }
    if (secret || (spaces.isEmpty() && !sshOn)) return
    val number = Workspaces.currentNumber()
    val dark = if (style.picture) style.dark else style.darkUi
    val text = if (dark) Color(0xFFF0F0F0) else Color(0xFF1B1B1B)
    var open by remember { mutableStateOf(false) }
    // as tall as the ⋮ button's row: the page itself starts below it
    Box(modifier.height(40.dp).padding(start = 12.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(chipBack(style, dark))
                .clickable(role = Role.Button) { open = true }.padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (inSsh) {
                Icon(SshIcons.Terminal, contentDescription = null, modifier = Modifier.size(16.dp), tint = text)
            } else {
                // Main has no colour: a ring in the text's colour, which shows on any picture too
                val color = spaces.firstOrNull { it.number == number }?.color ?: 0
                if (color != 0) WorkspaceDot(color, 12.dp) else Box(Modifier.size(12.dp).border(2.dp, text, CircleShape))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (inSsh) stringResource(R.string.ssh_title) else Workspaces.nameOf(number, stringResource(R.string.space_main)),
                style = TextStyle(color = text, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp),
            )
            Icon(Sym.ArrowDropDown, contentDescription = stringResource(R.string.workspaces), modifier = Modifier.size(20.dp), tint = text)
        }
        SpaceMenu(
            expanded = open,
            current = if (inSsh) -1 else number,
            onDismiss = { open = false },
            onSpace = { actions.openSpace(it) },
            onSsh = { actions.openSsh() },
            onNew = { actions.newSpace() },
            inSsh = inSsh,
        )
    }
}
