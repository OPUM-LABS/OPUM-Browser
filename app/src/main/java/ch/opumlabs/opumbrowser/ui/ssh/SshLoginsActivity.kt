package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.ssh.DbSsh
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshLogin
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.AppPasswordField
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The saved logins of the SSH client (2026-12-06): a user name with a password and / or one of the keys, which any
 * number of servers can sign in with ("Saved login" in the server form). Changing one changes every server that uses
 * it; deleting one makes those servers ask for the password. Passwords are sealed with the phone's keystore
 * ([PassCrypt]) like the servers' own.
 */
class SshLoginsActivity : OpumComposeActivity() {

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        val scope = rememberCoroutineScope()
        val version by DbSsh.version.collectAsState()
        var logins by remember { mutableStateOf<List<Pair<SshLogin, Int>>>(emptyList()) }
        var keys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<SshLogin?>(null) }
        var menuFor by remember { mutableStateOf<SshLogin?>(null) }
        var deleting by remember { mutableStateOf<SshLogin?>(null) }

        LaunchedEffect(version) {
            withContext(Dispatchers.IO) {
                logins = DbSsh.logins(context).map { it to DbSsh.loginUsers(context, it.id) }
                keys = DbSsh.keys(context)
            }
            loaded = true
        }

        val fab = ch.opumlabs.opumbrowser.ui.components.rememberFabScroll()
        Scaffold(
            modifier = Modifier.nestedScroll(fab.connection),
            topBar = { SettingsTopBar(title = stringResource(R.string.ssh_logins), onBack = { finish() }) },
            floatingActionButton = {
                ch.opumlabs.opumbrowser.ui.components.ListFab(onClick = { editing = SshLogin(name = "", user = "") }, label = stringResource(R.string.ssh_login_add), expanded = fab.expanded)
            },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = 96.dp + padding.calculateBottomPadding()),
            ) {
                items(logins, key = { it.first.id }) { (login, users) ->
                    val key = keys.firstOrNull { it.id == login.keyId }
                    AppListItem(
                        headlineContent = { Text(login.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(loginSummary(login, key, users), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        leadingContent = { Icon(SshIcons.Login, null) },
                        trailingContent = { IconButton(onClick = { menuFor = login }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) } },
                        modifier = Modifier.combinedClickable(onClick = { editing = login }, onLongClick = { menuFor = login }),
                    )
                }
                if (loaded && logins.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.ssh_logins_empty), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                }
            }
        }

        editing?.let { login ->
            SshLoginForm(
                initial = login, keys = keys,
                onManageKeys = { startActivity(Intent(this, SshKeysActivity::class.java)) },
                onSave = { saved, password ->
                    editing = null
                    scope.launch(Dispatchers.IO) {
                        val sealed = if (password != null) PassCrypt.seal(password) else saved.sealedPass
                        DbSsh.saveLogin(context, saved.copy(sealedPass = sealed))
                    }
                },
                onDismiss = { editing = null },
            )
        }

        menuFor?.let { login ->
            OpumSheet(onDismiss = { menuFor = null }, title = login.title, subtitle = login.user) {
                LoginAction(stringResource(R.string.edit)) { menuFor = null; editing = login }
                LoginAction(stringResource(R.string.ssh_duplicate)) {
                    menuFor = null
                    scope.launch(Dispatchers.IO) { DbSsh.saveLogin(context, login.copy(id = 0, name = login.name.ifBlank { login.user } + " 2")) }
                }
                LoginAction(stringResource(R.string.delete)) { menuFor = null; deleting = login }
            }
        }

        deleting?.let { login ->
            ConfirmDialog(
                message = stringResource(R.string.ssh_login_delete_confirm, login.title),
                onConfirm = { scope.launch(Dispatchers.IO) { DbSsh.deleteLogin(context, login.id) } },
                onDismiss = { deleting = null },
            )
        }
    }
}

/** "user · password · key name · servers: 2" */
@Composable
private fun loginSummary(login: SshLogin, key: SshKey?, users: Int): String = buildList {
    add(login.user)
    if (login.sealedPass != null) add(stringResource(R.string.password))
    if (key != null) add(key.name)
    add(stringResource(R.string.ssh_login_servers, users))
}.joinToString("  ·  ")

/** The form of a saved login: name, user name, password (kept when left empty) and a key (or none). */
@Composable
fun SshLoginForm(
    initial: SshLogin,
    keys: List<SshKey>,
    onManageKeys: () -> Unit,
    onSave: (SshLogin, newPassword: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var user by remember { mutableStateOf(initial.user) }
    var password by remember { mutableStateOf("") }
    var keepPassword by remember { mutableStateOf(initial.sealedPass != null) }
    var keyId by remember(keys) { mutableLongStateOf(initial.keyId.takeIf { id -> keys.any { it.id == id } } ?: 0L) }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(if (initial.id == 0L) R.string.ssh_login_add else R.string.ssh_login_edit),
        subtitle = stringResource(R.string.ssh_login_summary),
    ) {
        val field = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(60) }, singleLine = true,
            label = { Text(stringResource(R.string.name)) }, placeholder = { Text(user) }, modifier = field,
        )
        OutlinedTextField(
            value = user, onValueChange = { user = it.trim().take(64) }, singleLine = true,
            label = { Text(stringResource(R.string.ssh_host_user)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = field,
        )
        AppPasswordField(
            value = password, onValueChange = { password = it; if (it.isNotEmpty()) keepPassword = false },
            label = { Text(stringResource(R.string.password)) },
            placeholder = { if (keepPassword) Text(stringResource(R.string.ssh_password_kept)) },
            modifier = field,
        )
        if (keepPassword) {
            TextButton(onClick = { keepPassword = false }, modifier = Modifier.padding(start = 16.dp)) {
                Text(stringResource(R.string.ssh_login_forget_password))
            }
        }
        Text(
            stringResource(R.string.ssh_auth_key), style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
        )
        Column(Modifier.padding(start = 16.dp)) {
            KeyChoice(stringResource(R.string.ssh_login_no_key), keyId == 0L) { keyId = 0L }
            for (k in keys) KeyChoice("${k.name}  ·  ${k.type}", k.id == keyId, key = true) { keyId = k.id }
            TextButton(onClick = onManageKeys, modifier = Modifier.padding(start = 4.dp)) {
                Text(stringResource(if (keys.isEmpty()) R.string.ssh_key_add_first else R.string.ssh_keys))
            }
        }
        DialogButtonRow(Modifier.padding(top = 12.dp)) {
            DialogButton(stringResource(R.string.cancel), onDismiss, filled = false)
            DialogButton(
                stringResource(R.string.save),
                {
                    onSave(
                        initial.copy(name = name.trim(), user = user.trim(), keyId = keyId, sealedPass = if (keepPassword) initial.sealedPass else null),
                        password.ifEmpty { null },
                    )
                },
                enabled = user.isNotBlank(),
            )
        }
    }
}

@Composable
private fun KeyChoice(label: String, chosen: Boolean, key: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = chosen, onClick = null)
        if (key) Icon(SshIcons.Key, null, Modifier.padding(start = 12.dp))
        Text(label, modifier = Modifier.padding(start = if (key) 8.dp else 12.dp))
    }
}

@Composable
private fun LoginAction(label: String, onClick: () -> Unit) {
    Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}
