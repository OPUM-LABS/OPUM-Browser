package ch.opumlabs.opumbrowser.ui.browser

import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.settings.WorkspaceSettingsActivity

/**
 * The small workspace list under a button that names the space in use (the tab overview's switch, the start pages'
 * chip): Main, the workspaces, SSH when it is on, a new workspace and their settings. [current] is ticked (-1: none of
 * them), or SSH with [inSsh]; tapping the ticked one only closes the list.
 */
@Composable
fun SpaceMenu(
    expanded: Boolean,
    current: Int,
    onDismiss: () -> Unit,
    onSpace: (Int) -> Unit,
    onSsh: () -> Unit,
    onNew: () -> Unit,
    inSsh: Boolean = false,
) {
    val context = LocalContext.current
    val list by WorkspaceSettings.list.flow.collectAsState()
    val sshOn by MainSettings.sshOn.flow.collectAsState()
    BubbleMenu(expanded = expanded, onDismiss = onDismiss) {
        @Composable
        fun item(label: String, dotColor: Int, locked: Boolean, target: Int) {
            DropdownMenuItem(
                text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { WorkspaceDot(dotColor, 14.dp) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (locked) Icon(Sym.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        if (target == current) Icon(Sym.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                },
                onClick = {
                    onDismiss()
                    if (target != current) onSpace(target)
                },
            )
        }
        item(stringResource(R.string.space_main), 0, false, Workspaces.MAIN)
        for (space in list.let { Workspaces.all() }) item(space.name, space.color, space.locked, space.number)
        // the SSH client sits with the workspaces: one tap from the web to the terminal (2026-12-06)
        if (sshOn) SshMenuRow(chosen = inSsh) { onDismiss(); if (!inSsh) onSsh() }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.space_new)) },
            leadingIcon = { Icon(Sym.Add, contentDescription = null) },
            onClick = { onDismiss(); onNew() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.space_manage)) },
            leadingIcon = { Icon(Sym.Settings, contentDescription = null) },
            onClick = {
                onDismiss()
                context.startActivity(Intent(context, WorkspaceSettingsActivity::class.java))
            },
        )
    }
}
