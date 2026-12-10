package ch.opumlabs.opumbrowser.ui.ssh

import ch.opumlabs.opumbrowser.main.readUpTo
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ssh.DbSsh
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshKeys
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
 * The SSH keys (2026-12-06): make a new Ed25519 key, import one (file or clipboard; OpenSSH, PEM or PuTTY, with its
 * passphrase), copy or share the public key for the server's `authorized_keys`, rename, delete. Private keys are sealed
 * with the phone's keystore ([PassCrypt]).
 */
class SshKeysActivity : OpumComposeActivity() {

    /** A key being added: from "New key" ([text] null) or an import. */
    private class Adding(val text: String?, val name: String, val needsPassphrase: Boolean = false, val wrong: Boolean = false)

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        val scope = rememberCoroutineScope()
        val version by DbSsh.version.collectAsState()
        var keys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var adding by remember { mutableStateOf<Adding?>(null) }
        var menuFor by remember { mutableStateOf<SshKey?>(null) }
        var renaming by remember { mutableStateOf<SshKey?>(null) }
        var deleting by remember { mutableStateOf<SshKey?>(null) }
        var addMenu by remember { mutableStateOf(false) }
        val defaultName = stringResource(R.string.ssh_key_default_name)

        LaunchedEffect(version) {
            keys = withContext(Dispatchers.IO) { DbSsh.keys(context) }
            loaded = true
        }

        fun startImport(text: String?, name: String) {
            if (text.isNullOrBlank()) { MainUtil.showToast(this, R.string.ssh_key_import_failed); return }
            scope.launch {
                val result = withContext(Dispatchers.Default) { SshKeys.import(text, null, name) }
                when (result) {
                    is SshKeys.ImportResult.NotAKey -> MainUtil.showToast(this@SshKeysActivity, R.string.ssh_key_import_failed)
                    is SshKeys.ImportResult.NeedsPassphrase -> adding = Adding(text, name, needsPassphrase = true)
                    is SshKeys.ImportResult.Ok -> adding = Adding(text, name)
                }
            }
        }

        val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    try {
                        contentResolver.openInputStream(uri)?.use { s -> String(s.readUpTo(64 * 1024), Charsets.UTF_8) }
                    } catch (e: Exception) {
                        AppLog.skipped("SshKeysActivity.pickFile", e); null
                    }
                }
                val name = displayName(uri)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: defaultName
                startImport(text, name)
            }
        }

        fun save(add: Adding, name: String, passphrase: String) {
            scope.launch {
                val ok = withContext(Dispatchers.Default) {
                    val text = add.text
                    if (text == null) {
                        val m = SshKeys.generate(name)
                        DbSsh.saveKey(context, SshKey(name = name, type = m.type, publicText = m.publicText, sealedPrivate = PassCrypt.seal(m.privateText)))
                        true
                    } else when (val r = SshKeys.import(text, passphrase.ifEmpty { null }, name)) {
                        is SshKeys.ImportResult.Ok -> {
                            DbSsh.saveKey(
                                context,
                                SshKey(
                                    name = name, type = r.key.type, publicText = r.key.publicText,
                                    sealedPrivate = PassCrypt.seal(r.key.privateText),
                                    sealedPhrase = if (passphrase.isEmpty()) null else PassCrypt.seal(passphrase),
                                ),
                            )
                            true
                        }
                        is SshKeys.ImportResult.NeedsPassphrase -> { adding = Adding(text, name, true, wrong = true); false }
                        else -> false
                    }
                }
                if (ok) adding = null
            }
        }

        val fab = ch.opumlabs.opumbrowser.ui.components.rememberFabScroll()
        Scaffold(
            modifier = Modifier.nestedScroll(fab.connection),
            topBar = { SettingsTopBar(title = stringResource(R.string.ssh_keys), onBack = { finish() }) },
            floatingActionButton = {
                Box {
                    ch.opumlabs.opumbrowser.ui.components.ListFab(onClick = { addMenu = true }, label = stringResource(R.string.ssh_key_add), expanded = fab.expanded)
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = addMenu, onDismiss = { addMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.ssh_key_new)) }, onClick = { addMenu = false; adding = Adding(null, defaultName) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.ssh_key_from_file)) }, onClick = { addMenu = false; pickFile.launch(arrayOf("*/*")) })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ssh_key_from_clipboard)) },
                            onClick = {
                                addMenu = false
                                val clip = getSystemService(ClipboardManager::class.java)?.primaryClip
                                val text = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(this@SshKeysActivity)?.toString() else null
                                startImport(text, defaultName)
                            },
                        )
                    }
                }
            },
        ) { padding ->
            LazyColumn(
                Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                contentPadding = PaddingValues(bottom = 96.dp + padding.calculateBottomPadding()),
            ) {
                items(keys, key = { it.id }) { k ->
                    AppListItem(
                        headlineContent = { Text(k.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column {
                                Text(k.type)
                                Text(
                                    SshKeys.fingerprintOfPublic(k.publicText) ?: "", fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        },
                        leadingContent = { Icon(SshIcons.Key, null) },
                        trailingContent = { IconButton(onClick = { menuFor = k }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) } },
                        modifier = Modifier.combinedClickable(onClick = { menuFor = k }, onLongClick = { menuFor = k }),
                    )
                }
                if (loaded && keys.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.ssh_keys_empty), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                        )
                    }
                }
            }
        }

        adding?.let { add ->
            var name by remember(add) { mutableStateOf(add.name) }
            var phrase by remember(add) { mutableStateOf("") }
            OpumSheet(
                onDismiss = { adding = null },
                title = stringResource(if (add.text == null) R.string.ssh_key_new else R.string.ssh_key_import),
                subtitle = if (add.text == null) stringResource(R.string.ssh_key_new_summary) else null,
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.name)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                )
                if (add.needsPassphrase) {
                    if (add.wrong) {
                        Text(stringResource(R.string.ssh_passphrase_wrong), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                    }
                    Text(
                        stringResource(R.string.ssh_key_passphrase_needed), style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                    AppPasswordField(
                        value = phrase, onValueChange = { phrase = it },
                        label = { Text(stringResource(R.string.ssh_passphrase)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
                DialogButtonRow(Modifier.padding(top = 8.dp)) {
                    DialogButton(stringResource(R.string.cancel), { adding = null }, filled = false)
                    DialogButton(
                        stringResource(R.string.save), { save(add, name.trim().ifEmpty { defaultName }, phrase) },
                        enabled = !add.needsPassphrase || phrase.isNotEmpty(),
                    )
                }
            }
        }

        menuFor?.let { k ->
            OpumSheet(onDismiss = { menuFor = null }, title = k.name, subtitle = k.type) {
                Text(
                    k.publicText, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 4,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                KeyAction(stringResource(R.string.ssh_key_copy_public)) {
                    menuFor = null
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SSH", k.publicText))
                    MainUtil.showToast(this@SshKeysActivity, R.string.copied_clipboard)
                }
                KeyAction(stringResource(R.string.share)) { menuFor = null; FileNames.shareText(this@SshKeysActivity, k.publicText, k.name) }
                KeyAction(stringResource(R.string.rename)) { menuFor = null; renaming = k }
                KeyAction(stringResource(R.string.delete)) { menuFor = null; deleting = k }
            }
        }

        renaming?.let { k ->
            var name by remember(k) { mutableStateOf(k.name) }
            OpumSheet(onDismiss = { renaming = null }, title = stringResource(R.string.rename)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(60) }, singleLine = true, label = { Text(stringResource(R.string.name)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                )
                DialogButtonRow(Modifier.padding(top = 8.dp)) {
                    DialogButton(stringResource(R.string.cancel), { renaming = null }, filled = false)
                    DialogButton(stringResource(R.string.save), {
                        val n = name.trim()
                        renaming = null
                        scope.launch(Dispatchers.IO) { DbSsh.renameKey(context, k.id, n) }
                    }, enabled = name.isNotBlank())
                }
            }
        }

        deleting?.let { k ->
            ConfirmDialog(
                message = stringResource(R.string.ssh_key_delete_confirm, k.name),
                onConfirm = { scope.launch(Dispatchers.IO) { DbSsh.deleteKey(context, k.id) } },
                onDismiss = { deleting = null },
            )
        }
    }
}

/** The picked file's name, for the key's name. */
private fun SshKeysActivity.displayName(uri: Uri): String? = try {
    contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
} catch (_: Exception) {
    null
}

@Composable
private fun KeyAction(label: String, onClick: () -> Unit) {
    Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}
