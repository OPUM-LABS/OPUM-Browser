package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.async.launchWork
import androidx.lifecycle.lifecycleScope
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.sync.SyncConfig
import ch.opumlabs.opumbrowser.data.sync.SyncError
import ch.opumlabs.opumbrowser.data.sync.SyncMerge
import ch.opumlabs.opumbrowser.net.LocalNet
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.sync.BookmarkSync
import ch.opumlabs.opumbrowser.sync.BookmarkSyncStore
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader

/**
 * Bookmark sync (2026-11-28): where the workspace in use keeps its bookmarks together with the floccus extension of
 * the desktop browsers (a WebDAV folder or an S3 bucket, the file, an optional passphrase), "Sync now" and the result
 * of the last sync. Each workspace has its own setting; this page shows the one in use. Saved passwords are never
 * shown again: their field stays empty, and an empty field keeps them.
 */
class BookmarkSyncSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val number = remember { Workspaces.currentNumber() }
        var config by remember { mutableStateOf(BookmarkSyncStore.config(context, number)) }
        val done by BookmarkSync.done.collectAsState()
        val busySet by BookmarkSync.busy.collectAsState()
        val busy = number in busySet
        val status = remember(done) { BookmarkSyncStore.state(context, number).status }
        var editing by remember { mutableIntStateOf(0) }
        var trusting by remember { mutableStateOf<String?>(null) }
        var choosingKind by remember { mutableStateOf(false) }
        var once by remember { mutableIntStateOf(0) }

        fun store(changed: SyncConfig, syncNow: Boolean) {
            config = changed
            lifecycleScope.launchWork(context, "BookmarkSyncSettings.store", {
                BookmarkSyncStore.save(context, number, changed)
                BookmarkSync.schedule(context)
                if (syncNow && changed.enabled && changed.isSet) BookmarkSync.sync(context, number)
            })
        }

        SettingsScaffold(title = stringResource(R.string.bsync_title), onBack = { finish() }) {
            settingsFooter(getString(R.string.bsync_space, Workspaces.nameOf(number, getString(R.string.space_main))))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.bsync_on),
                    summary = stringResource(R.string.bsync_on_sum),
                    checked = config.enabled && config.isSet,
                    enabled = config.isSet,
                    onCheckedChange = { store(config.copy(enabled = it), it) },
                )
            }
            settingsHeader(getString(R.string.bsync_hd_server))
            item {
                SettingRow(
                    title = stringResource(R.string.bsync_kind),
                    summary = kindName(config.kind),
                    onClick = { choosingKind = true },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.bsync_server),
                    summary = serverSummary(config),
                    onClick = { editing = 1 },
                )
            }
            if (config.isFile) item {
                SettingRow(
                    title = stringResource(R.string.bsync_file),
                    summary = config.file,
                    onClick = { editing = 2 },
                )
            }
            // floccus encrypts only for WebDAV and S3
            if (config.usesPassphrase) item {
                SettingRow(
                    title = stringResource(R.string.bsync_pass),
                    summary = stringResource(if (config.passphrase.isEmpty()) R.string.btn_off else R.string.btn_on),
                    onClick = { editing = 3 },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.bsync_background),
                    summary = stringResource(R.string.bsync_background_sum),
                    checked = config.background,
                    onCheckedChange = { store(config.copy(background = it), false) },
                )
            }
            settingsHeader(getString(R.string.bsync_hd_status))
            item {
                SettingRow(
                    title = stringResource(R.string.bsync_now),
                    summary = if (busy) stringResource(R.string.bsync_busy) else statusText(context, status, config),
                    enabled = config.isSet && !busy,
                    onClick = { BookmarkSync.syncAsync(context, number) },
                )
            }
            val fp = status?.fingerprint
            if (status?.error == SyncError.CERT && fp != null && fp != config.pin) {
                item {
                    SettingRow(
                        title = stringResource(R.string.bsync_trust),
                        summary = stringResource(R.string.bsync_trust_sum),
                        onClick = { trusting = fp },
                    )
                }
            }
            if (status?.error == SyncError.LOCAL_NET) {
                item {
                    SettingRow(
                        title = stringResource(R.string.net_local_perm),
                        summary = stringResource(R.string.bsync_local_sum),
                        onClick = { if (!LocalNet.request(this@BookmarkSyncSettingsActivity)) LocalNet.openAppSettings(context) },
                    )
                }
            }
            settingsHeader(getString(R.string.bsync_hd_once))
            item {
                SettingRow(
                    title = stringResource(R.string.bsync_pull),
                    summary = stringResource(R.string.bsync_pull_sum),
                    enabled = config.isSet && !busy,
                    onClick = { once = SyncMerge.PULL },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.bsync_push),
                    summary = stringResource(R.string.bsync_push_sum),
                    enabled = config.isSet && !busy,
                    onClick = { once = SyncMerge.PUSH },
                )
            }
            settingsFooter(getString(R.string.bsync_info))
        }

        if (choosingKind) {
            KindDialog(
                selected = config.kind,
                names = (0..3).map { kindName(it) },
                onPick = { kind ->
                    choosingKind = false
                    if (kind != config.kind) store(config.copy(kind = kind, pin = ""), false)
                },
                onDismiss = { choosingKind = false },
            )
        }
        if (once != 0) {
            val mode = once
            ConfirmDialog(
                title = stringResource(if (mode == SyncMerge.PULL) R.string.bsync_pull else R.string.bsync_push),
                message = stringResource(if (mode == SyncMerge.PULL) R.string.bsync_pull_ask else R.string.bsync_push_ask),
                onConfirm = { once = 0; BookmarkSync.syncAsync(context, number, mode) },
                onDismiss = { once = 0 },
            )
        }

        when (editing) {
            1 -> if (config.kind == SyncConfig.GIT) {
                FieldsDialog(
                    title = stringResource(R.string.bsync_server),
                    fields = listOf(
                        Field(stringResource(R.string.bsync_repo), config.url, KeyboardType.Uri, hint = "https://github.com/…/bookmarks.git"),
                        Field(stringResource(R.string.bsync_branch), config.branch, KeyboardType.Ascii, hint = SyncConfig.DEFAULT_BRANCH),
                        Field(stringResource(R.string.bsync_user), config.user, KeyboardType.Email),
                        Field(stringResource(R.string.bsync_token), "", KeyboardType.Password, secret = true, saved = config.password.isNotEmpty()),
                    ),
                    info = stringResource(R.string.bsync_git_info),
                    onSave = { v ->
                        editing = 0
                        store(config.copy(url = v[0], branch = v[1].ifEmpty { SyncConfig.DEFAULT_BRANCH }, user = v[2],
                            password = v[3].ifEmpty { config.password }, pin = "", enabled = true), true)
                    },
                    onDismiss = { editing = 0 },
                )
            } else if (config.kind == SyncConfig.NEXTCLOUD) {
                FieldsDialog(
                    title = stringResource(R.string.bsync_server),
                    fields = listOf(
                        Field(stringResource(R.string.bsync_nc_url), config.url, KeyboardType.Uri, hint = "https://cloud.example.com"),
                        Field(stringResource(R.string.bsync_user), config.user, KeyboardType.Email),
                        Field(stringResource(R.string.password), "", KeyboardType.Password, secret = true, saved = config.password.isNotEmpty()),
                        Field(stringResource(R.string.bsync_nc_folder), config.ncFolder, KeyboardType.Uri, hint = "/"),
                    ),
                    info = stringResource(R.string.bsync_nc_info),
                    onSave = { v ->
                        editing = 0
                        store(config.copy(url = v[0], user = v[1], password = v[2].ifEmpty { config.password },
                            ncFolder = v[3].trim().trim('/').let { if (it.isEmpty()) "" else "/$it" }, pin = "", enabled = true), true)
                    },
                    onDismiss = { editing = 0 },
                )
            } else if (config.kind == SyncConfig.S3) {
                FieldsDialog(
                    title = stringResource(R.string.bsync_server),
                    fields = listOf(
                        Field(stringResource(R.string.bsync_endpoint), config.endpoint, KeyboardType.Uri, hint = "https://s3.eu-central-1.amazonaws.com"),
                        Field(stringResource(R.string.bsync_region), config.region, KeyboardType.Ascii, hint = "us-east-1"),
                        Field(stringResource(R.string.bsync_bucket), config.bucket, KeyboardType.Ascii),
                        Field(stringResource(R.string.bsync_access), config.accessKey, KeyboardType.Ascii),
                        Field(stringResource(R.string.bsync_secret), "", KeyboardType.Password, secret = true, saved = config.secretKey.isNotEmpty()),
                    ),
                    info = stringResource(R.string.bsync_s3_info),
                    onSave = { v ->
                        editing = 0
                        store(config.copy(endpoint = v[0], region = v[1], bucket = v[2], accessKey = v[3],
                            secretKey = v[4].ifEmpty { config.secretKey }, pin = "", enabled = true), true)
                    },
                    onDismiss = { editing = 0 },
                )
            } else {
                FieldsDialog(
                    title = stringResource(R.string.bsync_server),
                    fields = listOf(
                        Field(stringResource(R.string.bsync_url), config.url, KeyboardType.Uri, hint = "https://cloud.example.com/remote.php/dav/files/…/"),
                        Field(stringResource(R.string.bsync_user), config.user, KeyboardType.Email),
                        Field(stringResource(R.string.password), "", KeyboardType.Password, secret = true, saved = config.password.isNotEmpty()),
                    ),
                    info = stringResource(R.string.bsync_url_info),
                    onSave = { v ->
                        editing = 0
                        store(config.copy(url = v[0], user = v[1], password = v[2].ifEmpty { config.password }, pin = "", enabled = true), true)
                    },
                    onDismiss = { editing = 0 },
                )
            }
            2 -> FieldsDialog(
                title = stringResource(R.string.bsync_file),
                fields = listOf(Field(stringResource(R.string.bsync_file), config.file, KeyboardType.Uri, hint = SyncConfig.DEFAULT_FILE)),
                info = stringResource(R.string.bsync_file_info),
                onSave = { v ->
                    editing = 0
                    store(config.copy(file = v[0].trim('/').ifEmpty { SyncConfig.DEFAULT_FILE }), true)
                },
                onDismiss = { editing = 0 },
            )
            3 -> FieldsDialog(
                title = stringResource(R.string.bsync_pass),
                fields = listOf(Field(stringResource(R.string.bsync_pass), "", KeyboardType.Password, secret = true, saved = config.passphrase.isNotEmpty())),
                info = stringResource(R.string.bsync_pass_info),
                onSave = { v ->
                    editing = 0
                    if (v[0].isNotEmpty()) store(config.copy(passphrase = v[0]), true)
                },
                extra = if (config.passphrase.isNotEmpty()) (stringResource(R.string.bsync_pass_off) to {
                    editing = 0
                    store(config.copy(passphrase = ""), true)
                }) else null,
                onDismiss = { editing = 0 },
            )
        }
        trusting?.let { fp ->
            ConfirmDialog(
                title = stringResource(R.string.bsync_trust),
                message = getString(R.string.bsync_trust_ask, config.host ?: "", fp.chunked(2).joinToString(":").uppercase()),
                onConfirm = { trusting = null; store(config.copy(pin = fp), true) },
                onDismiss = { trusting = null },
            )
        }
    }

    private fun serverSummary(c: SyncConfig): String {
        if (!c.isSet) return getString(R.string.bsync_not_set)
        return when (c.kind) {
            SyncConfig.S3 -> "${c.bucket} · ${c.host ?: c.endpoint}"
            SyncConfig.GIT -> (c.host ?: c.url) + " · " + c.branch
            else -> (c.user.takeIf { it.isNotEmpty() }?.let { "$it · " } ?: "") + (c.host ?: c.url) + c.ncFolder.takeIf { c.kind == SyncConfig.NEXTCLOUD }.orEmpty()
        }
    }

    private fun kindName(kind: Int): String = getString(
        when (kind) {
            SyncConfig.S3 -> R.string.bsync_s3
            SyncConfig.GIT -> R.string.bsync_git
            SyncConfig.NEXTCLOUD -> R.string.bsync_nc
            else -> R.string.bsync_webdav
        },
    )

    companion object {
        fun statusText(context: Context, s: BookmarkSyncStore.Status?, config: SyncConfig): String {
            if (!config.isSet) return context.getString(R.string.bsync_not_set)
            if (s == null) return context.getString(R.string.bsync_never)
            val time = DateUtils.formatDateTime(context, s.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)
            if (s.error == 0) {
                val counts = if (s.added + s.changed + s.removed > 0) "\n" + context.getString(R.string.bsync_counts, s.added, s.changed, s.removed) else ""
                return context.getString(R.string.bsync_ok, time) + counts
            }
            val why = context.getString(
                when (s.error) {
                    SyncError.NETWORK -> R.string.bsync_e_network
                    SyncError.AUTH -> R.string.bsync_e_auth
                    SyncError.FOLDER -> R.string.bsync_e_folder
                    SyncError.LOCKED -> R.string.bsync_e_locked
                    SyncError.CERT -> R.string.bsync_e_cert
                    SyncError.PASSPHRASE -> R.string.bsync_e_pass
                    SyncError.NEED_PASSPHRASE -> R.string.bsync_e_need_pass
                    SyncError.BAD_FILE -> R.string.bsync_e_file
                    SyncError.LOCAL_NET -> R.string.bsync_e_local
                    SyncError.NOT_SET -> R.string.bsync_not_set
                    SyncError.EMPTY -> R.string.bsync_e_empty
                    else -> R.string.bsync_e_server
                },
            )
            val detail = s.detail?.takeIf { s.error == SyncError.SERVER || s.error == SyncError.NETWORK }?.let { " ($it)" } ?: ""
            return context.getString(R.string.bsync_failed, time, why + detail)
        }
    }
}

/** The storage: one of four, as a list of choices. */
@Composable
private fun KindDialog(selected: Int, names: List<String>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bsync_kind)) },
        text = {
            Column {
                names.forEachIndexed { i, name ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = i == selected, role = Role.RadioButton, onClick = { onPick(i) })
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = i == selected, onClick = null)
                        Text(name, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private class Field(
    val label: String,
    val value: String,
    val type: KeyboardType,
    val hint: String? = null,
    val secret: Boolean = false,
    /** A secret is saved already: an empty field keeps it. */
    val saved: Boolean = false,
)

/** A few fields in one dialog: Next moves on, Done on the last one saves. */
@Composable
private fun FieldsDialog(
    title: String,
    fields: List<Field>,
    info: String?,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    extra: Pair<String, () -> Unit>? = null,
) {
    val values = remember { mutableStateListOf<String>().apply { fields.forEach { add(it.value) } } }
    // secret fields keep their text in a TextFieldState (the secure field's own state)
    val secrets = remember { fields.map { androidx.compose.foundation.text.input.TextFieldState(if (it.secret) it.value else "") } }
    // one focus target per field: Next moves to the following one (moving focus by direction does not work in this dialog)
    val targets = remember { fields.map { FocusRequester() } }
    fun result() = values.mapIndexed { i, v -> if (fields[i].secret) secrets[i].text.toString() else v.trim() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                fields.forEachIndexed { i, f ->
                    val last = i == fields.lastIndex
                    // a saved secret says so in its label; the empty field keeps it
                    val label: @Composable () -> Unit = { Text(if (f.saved) stringResource(R.string.bsync_saved_label, f.label) else f.label) }
                    val placeholder = (if (f.saved) stringResource(R.string.bsync_keep) else f.hint)?.let { text -> @Composable { Text(text) } }
                    val keyboard = KeyboardOptions(keyboardType = f.type, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Done else ImeAction.Next)
                    val modifier = Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 4.dp).focusRequester(targets[i])
                    if (f.secret) {
                        androidx.compose.material3.OutlinedSecureTextField(
                            state = secrets[i],
                            label = { label() },
                            placeholder = placeholder,
                            keyboardOptions = keyboard,
                            onKeyboardAction = { if (last) onSave(result()) else targets.getOrNull(i + 1)?.requestFocus() },
                            modifier = modifier,
                        )
                    } else {
                        OutlinedTextField(
                            value = values[i],
                            onValueChange = { values[i] = it },
                            singleLine = true,
                            label = label,
                            placeholder = placeholder,
                            keyboardOptions = keyboard,
                            keyboardActions = KeyboardActions(onNext = { targets.getOrNull(i + 1)?.requestFocus() }, onDone = { onSave(result()) }),
                            modifier = modifier,
                        )
                    }
                }
                if (!info.isNullOrEmpty()) Text(info, modifier = Modifier.padding(top = 12.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(result()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            Row {
                if (extra != null) TextButton(onClick = extra.second) { Text(extra.first) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
