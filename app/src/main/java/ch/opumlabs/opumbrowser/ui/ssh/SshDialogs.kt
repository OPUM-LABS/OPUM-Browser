package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ssh.SshFolder
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshLogin
import ch.opumlabs.opumbrowser.ssh.SshPrompt
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.ui.browser.WORKSPACE_COLORS
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.components.AppPasswordField
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The question of [prompt]: the server's key on the first connection, a changed key (Cancel is the main button; trust
 * needs a second confirm), a password or a key's passphrase. [onSavePassword]: the user ticked "Save password".
 */
@Composable
fun SshPromptDialog(prompt: SshPrompt, onSavePassword: (String) -> Unit) {
    val where = prompt.connection.host.target.label()
    when (prompt) {
        is SshPrompt.NewHostKey -> AlertDialog(
            onDismissRequest = {},
            icon = { Icon(Sym.Info, null) },
            title = { Text(stringResource(R.string.ssh_new_key_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.ssh_new_key_text, where))
                    Fingerprint(prompt.type, prompt.fingerprint)
                }
            },
            confirmButton = { TextButton(onClick = { prompt.answer(SshPrompt.YES) }) { Text(stringResource(R.string.ssh_trust)) } },
            dismissButton = { TextButton(onClick = { prompt.answer(null) }) { Text(stringResource(R.string.cancel)) } },
        )

        is SshPrompt.ChangedHostKey -> {
            var sure by remember(prompt) { mutableStateOf(false) }
            val scheme = MaterialTheme.colorScheme
            AlertDialog(
                onDismissRequest = {},
                icon = { Icon(Sym.Warning, null, tint = scheme.error) },
                title = { Text(stringResource(R.string.ssh_changed_title), color = scheme.error) },
                text = {
                    Column {
                        Text(stringResource(if (sure) R.string.ssh_trust_new_confirm else R.string.ssh_changed_text, where))
                        Text(stringResource(R.string.ssh_old_key), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                        Fingerprint(prompt.type, prompt.oldFingerprint, top = 2.dp)
                        Text(stringResource(R.string.ssh_new_key), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                        Fingerprint(prompt.type, prompt.fingerprint, top = 2.dp)
                    }
                },
                confirmButton = {
                    Button(onClick = { prompt.answer(null) }) { Text(stringResource(R.string.cancel)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = { if (sure) prompt.answer(SshPrompt.YES) else sure = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                    ) { Text(stringResource(R.string.ssh_trust_new)) }
                },
            )
        }

        is SshPrompt.Password -> {
            val host = prompt.connection.host
            val canSave = !prompt.echo && host.id != 0L && host.auth != SshHost.AUTH_KEY &&
                (prompt.message == null || prompt.message.contains("password", ignoreCase = true))
            SecretDialog(
                title = prompt.message?.takeIf { it.isNotBlank() && !it.contains("password", true) }
                    ?: stringResource(R.string.ssh_password_for, where),
                wrong = if (prompt.wrong) stringResource(R.string.ssh_password_wrong) else null,
                label = stringResource(R.string.password),
                shown = prompt.echo,
                canSave = canSave,
                onDone = { value, save -> if (save) onSavePassword(value); prompt.answer(value) },
                onCancel = { prompt.answer(null) },
            )
        }

        is SshPrompt.Passphrase -> SecretDialog(
            title = stringResource(R.string.ssh_passphrase_for, prompt.keyName),
            wrong = if (prompt.wrong) stringResource(R.string.ssh_passphrase_wrong) else null,
            label = stringResource(R.string.ssh_passphrase),
            shown = false,
            canSave = false,
            onDone = { value, _ -> prompt.answer(value) },
            onCancel = { prompt.answer(null) },
        )
    }
}

@Composable
private fun Fingerprint(type: String, fingerprint: String, top: androidx.compose.ui.unit.Dp = 12.dp) {
    Text(
        "$type\n$fingerprint",
        fontFamily = FontFamily.Monospace,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = top),
    )
}

@Composable
private fun SecretDialog(
    title: String, wrong: String?, label: String, shown: Boolean, canSave: Boolean,
    onDone: (String, Boolean) -> Unit, onCancel: () -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var save by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = {
            Column {
                if (wrong != null) Text(wrong, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
                AppPasswordField(
                    value = value, onValueChange = { value = it }, visible = shown, label = { Text(label) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (shown) KeyboardType.Text else KeyboardType.Password, imeAction = ImeAction.Done,
                    ),
                    onDone = { onDone(value, save) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canSave) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(save, role = Role.Checkbox) { save = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = save, onCheckedChange = null)
                        Text(stringResource(R.string.ssh_save_password), modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(value, save) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Add or change a server: name, address, port, user, how to sign in (password asked each time, a saved password, or
 * one of the [keys]) and a colour. [onSave] gets the host with the password still plain in [SshHost.sealedPass] (the
 * caller seals it); null there keeps the saved one.
 */
@Composable
fun SshHostForm(
    initial: SshHost?,
    keys: List<SshKey>,
    logins: List<SshLogin>,
    onManageKeys: () -> Unit,
    onManageLogins: () -> Unit,
    onSave: (SshHost, newPassword: String?, connect: Boolean) -> Unit,
    onDismiss: () -> Unit,
    connectFirst: Boolean = false,
    onDuplicate: (() -> Unit)? = null,
    /** Opens the server's files (SFTP), connecting first when needed. */
    onFiles: (() -> Unit)? = null,
    onCopyCommand: (() -> Unit)? = null,
) {
    // a new server is only saved, unless "Connect after saving" is ticked (owner, 2026-12-06)
    var connect by remember { mutableStateOf(connectFirst) }
    val isNew = initial == null || initial.id == 0L
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var address by remember { mutableStateOf(initial?.host ?: "") }
    var port by remember { mutableStateOf((initial?.port ?: 22).toString()) }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var auth by remember { mutableIntStateOf(initial?.auth ?: SshHost.AUTH_ASK) }
    var keyId by remember(keys) { mutableLongStateOf(initial?.keyId?.takeIf { id -> keys.any { it.id == id } } ?: keys.firstOrNull()?.id ?: 0L) }
    var loginId by remember(logins) {
        mutableLongStateOf(initial?.loginId?.takeIf { id -> logins.any { it.id == id } } ?: logins.firstOrNull()?.id ?: 0L)
    }
    var password by remember { mutableStateOf("") }
    var color by remember { mutableIntStateOf(initial?.color ?: WORKSPACE_COLORS[1]) }
    var icon by remember { mutableStateOf(initial?.icon ?: ch.opumlabs.opumbrowser.ssh.ServerIcon.AUTO) }
    val hasSavedPassword = initial?.sealedPass != null

    // "user@host:port" (or ssh://...) in the address is read when saving: user and port from it win over empty fields
    val typed = address.trim()
    val parsed = if (typed.contains('@') || SshUri.isSsh(typed) || typed.count { it == ':' } == 1) SshUri.parse(typed, plainToo = true) else null
    val effHost = parsed?.host ?: typed
    val login = logins.firstOrNull { it.id == loginId }
    val effUser = if (auth == SshHost.AUTH_LOGIN) login?.user ?: "" else user.trim().ifEmpty { parsed?.user ?: "" }
    val portNumber = if (parsed != null && typed.substringAfterLast(']').substringAfter('@').contains(':')) parsed.port else port.toIntOrNull()
    // the system found for the server belongs to its address: a copy given another address (or a changed address) shows
    // Automatic's letter until it is found again (owner, 2026-12-07: a copied Proxmox server kept Proxmox's logo as Debian)
    val foundOs = initial?.os?.takeIf { effHost.equals(initial.host, ignoreCase = true) && (portNumber ?: 22) == initial.port } ?: ""
    val valid = effHost.isNotBlank() && effUser.isNotBlank() && portNumber != null && portNumber in 1..65535 &&
        (typed.isEmpty() || parsed != null || typed.none { it == '@' || it.isWhitespace() }) &&
        (auth != SshHost.AUTH_KEY || keys.any { it.id == keyId }) &&
        (auth != SshHost.AUTH_LOGIN || login != null) &&
        (auth != SshHost.AUTH_PASSWORD || password.isNotEmpty() || hasSavedPassword)

    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(if (isNew) R.string.ssh_add_host else R.string.ssh_edit_host),
    ) {
        val field = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(60) }, singleLine = true,
            label = { Text(stringResource(R.string.name)) }, placeholder = { Text(effHost) }, modifier = field,
        )
        OutlinedTextField(
            value = address, onValueChange = { address = it.take(300) }, singleLine = true,
            label = { Text(stringResource(R.string.ssh_host_address)) },
            placeholder = { Text("example.com, user@192.168.1.10:22") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = field,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // with a saved login the user name is the login's
            OutlinedTextField(
                value = if (auth == SshHost.AUTH_LOGIN) effUser else user, onValueChange = { user = it.trim().take(64) }, singleLine = true,
                label = { Text(stringResource(R.string.ssh_host_user)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                enabled = auth != SshHost.AUTH_LOGIN,
                modifier = Modifier.weight(2f),
            )
            OutlinedTextField(
                value = port, onValueChange = { port = it.filter(Char::isDigit).take(5) }, singleLine = true,
                label = { Text(stringResource(R.string.ssh_host_port)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = port.toIntOrNull()?.let { it !in 1..65535 } ?: true,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            stringResource(R.string.ssh_auth_title), style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
        )
        AuthChoice(stringResource(R.string.ssh_auth_ask), auth == SshHost.AUTH_ASK) { auth = SshHost.AUTH_ASK }
        AuthChoice(stringResource(R.string.ssh_auth_password), auth == SshHost.AUTH_PASSWORD) { auth = SshHost.AUTH_PASSWORD }
        if (auth == SshHost.AUTH_PASSWORD) {
            AppPasswordField(
                value = password, onValueChange = { password = it },
                label = { Text(stringResource(R.string.password)) },
                placeholder = { if (hasSavedPassword) Text(stringResource(R.string.ssh_password_kept)) },
                modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 24.dp, bottom = 4.dp),
            )
        }
        AuthChoice(stringResource(R.string.ssh_auth_key), auth == SshHost.AUTH_KEY) { auth = SshHost.AUTH_KEY }
        if (auth == SshHost.AUTH_KEY) {
            Column(Modifier.padding(start = 40.dp)) {
                for (k in keys) {
                    Row(
                        Modifier.fillMaxWidth().selectable(k.id == keyId, role = Role.RadioButton) { keyId = k.id }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = k.id == keyId, onClick = null)
                        Icon(SshIcons.Key, null, Modifier.padding(start = 12.dp))
                        Text("${k.name}  ·  ${k.type}", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                TextButton(onClick = onManageKeys, modifier = Modifier.padding(start = 4.dp)) {
                    Text(stringResource(if (keys.isEmpty()) R.string.ssh_key_add_first else R.string.ssh_keys))
                }
            }
        }
        AuthChoice(stringResource(R.string.ssh_auth_login), auth == SshHost.AUTH_LOGIN) { auth = SshHost.AUTH_LOGIN }
        if (auth == SshHost.AUTH_LOGIN) {
            Column(Modifier.padding(start = 40.dp)) {
                for (l in logins) {
                    Row(
                        Modifier.fillMaxWidth().selectable(l.id == loginId, role = Role.RadioButton) { loginId = l.id }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = l.id == loginId, onClick = null)
                        Icon(SshIcons.Login, null, Modifier.padding(start = 12.dp))
                        Text(if (l.name.isBlank()) l.user else "${l.name}  ·  ${l.user}", modifier = Modifier.padding(start = 8.dp))
                    }
                }
                TextButton(onClick = onManageLogins, modifier = Modifier.padding(start = 4.dp)) {
                    Text(stringResource(if (logins.isEmpty()) R.string.ssh_login_add_first else R.string.ssh_logins))
                }
            }
        }
        Text(
            stringResource(R.string.color_title), style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in WORKSPACE_COLORS) {
                androidx.compose.foundation.layout.Box(
                    Modifier.padding(3.dp).clickable { color = c },
                    contentAlignment = Alignment.Center,
                ) {
                    WorkspaceDot(c, 26.dp)
                    if (c == color) Icon(Sym.Check, null, tint = if (c == 0) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        ServerIconPicker(icon, foundOs, color) { icon = it }
        if (isNew) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).toggleable(connect, role = Role.Checkbox) { connect = it }
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = connect, onCheckedChange = null)
                Text(stringResource(R.string.ssh_connect_after_save), modifier = Modifier.padding(start = 16.dp))
            }
        } else if (onDuplicate != null || onCopyCommand != null || onFiles != null) {
            // what the server's long-press sheet had before long press started editing as on the start page
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp)) {
                if (onFiles != null) TextButton(onClick = onFiles) { Text(stringResource(R.string.sftp_files)) }
                if (onDuplicate != null) TextButton(onClick = onDuplicate) { Text(stringResource(R.string.ssh_duplicate)) }
                if (onCopyCommand != null) TextButton(onClick = onCopyCommand) { Text(stringResource(R.string.ssh_copy_command)) }
            }
        }
        DialogButtonRow(Modifier.padding(top = 12.dp)) {
            DialogButton(stringResource(R.string.cancel), onDismiss, filled = false)
            DialogButton(
                stringResource(R.string.save),
                {
                    val host = SshHost(
                        id = initial?.id ?: 0L, name = name.trim(), host = effHost, port = portNumber ?: 22,
                        user = effUser, auth = auth, keyId = if (auth == SshHost.AUTH_KEY) keyId else 0L,
                        loginId = if (auth == SshHost.AUTH_LOGIN) loginId else 0L,
                        sealedPass = if (auth == SshHost.AUTH_PASSWORD) initial?.sealedPass else null,
                        color = color, sort = initial?.sort ?: 0, last = initial?.last ?: 0L, folder = initial?.folder ?: 0L,
                        icon = icon, os = foundOs,
                    )
                    onSave(host, if (auth == SshHost.AUTH_PASSWORD && password.isNotEmpty()) password else null, isNew && connect)
                },
                enabled = valid,
            )
        }
    }
}

@Composable
private fun AuthChoice(label: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onClick).padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = chosen, onClick = null)
        Text(label, modifier = Modifier.padding(start = 16.dp))
    }
}

/** A folder of servers on the start screen: its name and colour (as a favourites folder's). */
@Composable
fun SshFolderForm(initial: SshFolder, onSave: (SshFolder) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var color by remember { mutableIntStateOf(initial.color) }
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.edit)) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(60) }, singleLine = true,
            label = { Text(stringResource(R.string.name)) }, placeholder = { Text(stringResource(R.string.group_title)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
        )
        Text(
            stringResource(R.string.color_title), style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in WORKSPACE_COLORS) {
                androidx.compose.foundation.layout.Box(Modifier.padding(3.dp).clickable { color = c }, contentAlignment = Alignment.Center) {
                    WorkspaceDot(c, 26.dp)
                    if (c == color) Icon(Sym.Check, null, tint = if (c == 0) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        DialogButtonRow(Modifier.padding(top = 12.dp)) {
            DialogButton(stringResource(R.string.cancel), onDismiss, filled = false)
            DialogButton(stringResource(R.string.save), { onSave(initial.copy(name = name.trim(), color = color)) })
        }
    }
}
