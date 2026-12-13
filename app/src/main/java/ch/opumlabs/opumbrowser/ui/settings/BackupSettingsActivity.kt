package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogBackupLoad
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.OutsideMark
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.backup.AutoBackup
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.BackupCrypto
import ch.opumlabs.opumbrowser.quick.tiles.ago
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Backup & restore (tidied 2026-11-26): create a backup file or restore one; "Other browsers" imports and exports bookmarks (HTML) and passwords
 * (CSV) in the formats of Chrome and Firefox ([rememberBrowserTransfer]). Both dialogs ([DialogBackupLoad], [DialogBackupSave]) still do the real
 * work and are shown through `DialogShow.direct`; the export dialog's folder picker result (request code 19) is
 * forwarded to it. After a restore the app state is reloaded like the old screen did.
 * Automatic backup (2026-12-04, [AutoBackup]): on / off, how often, how many to keep, the folder, the password and
 * "Back up now" with the last result.
 */
class BackupSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode != RESULT_OK || data == null) return@rememberLauncherForActivityResult
            val uri = data.data
            val uriText = uri?.toString()
            if (uri == null || uriText.isNullOrEmpty()) {
                MainUtil.showToast(this, R.string.invalid_file)
            } else if ("dat" != FileNames.lowerExtOf(MainUri.treeDisplayPath(this, uriText))) {
                MainUtil.showToast(this, R.string.invalid_file)
            } else {
                AppIntents.keepUriPermission(this, uri)
                showImport(uriText)
            }
        }

        val transfer = rememberBrowserTransfer()

        // automatic backup: its state, read off the main thread whenever it changes
        val app = applicationContext
        val scope = rememberCoroutineScope()
        var auto by remember { mutableStateOf<AutoBackup.State?>(null) }
        var autoFiles by remember { mutableIntStateOf(0) }
        var autoFolder by remember { mutableStateOf<String?>(null) }
        var autoRunning by remember { mutableStateOf(false) }
        // the picked folder that waits for a password (turning it on, or "Change password")
        var askPassword by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(AutoBackup.version) {
            withContext(Dispatchers.IO) {
                val s = AutoBackup.state(app)
                autoFiles = if (s.on) AutoBackup.count(app) else 0
                autoFolder = s.tree?.let { MainUri.displayPath(app, MainUri.treeDocUri(android.net.Uri.parse(it))) }
                auto = s
            }
        }
        val pickAutoFolder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data
            if (result.resultCode != RESULT_OK || uri == null) return@rememberLauncherForActivityResult
            AppIntents.keepUriPermission(app, uri)
            val s = auto
            if (s != null && s.on && s.hasPassword) {
                Background.run(app) { AutoBackup.setTree(app, uri.toString()) }
            } else {
                askPassword = uri.toString()
            }
        }
        fun pickFolder() {
            try {
                pickAutoFolder.launch(
                    Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    )
                )
            } catch (e: Exception) {
                AppLog.skipped("BackupSettingsActivity.pickFolder", e)
                MainUtil.showToast(app, R.string.not_supported)
            }
        }
        fun backupNow() {
            if (autoRunning) return
            autoRunning = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { AutoBackup.run(app) }
                autoRunning = false
                MainUtil.showToast(app, if (result == AutoBackup.OK) R.string.auto_backup_done else AutoBackup.errorText(result))
            }
        }

        // a lock that opens with a fingerprint, and whether this phone has none set up yet (2026-11-28): read again
        // when the page comes back (from Android's fingerprint setup, for example)
        var fingerLock by remember { mutableStateOf(false) }
        var noFinger by remember { mutableStateOf(false) }
        androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
            fingerLock = ch.opumlabs.opumbrowser.lock.FingerActivity.anyFingerLock()
            noFinger = ch.opumlabs.opumbrowser.lock.FingerActivity.noneSetUp(this@BackupSettingsActivity)
            onPauseOrDispose {}
        }

        SettingsScaffold(title = stringResource(R.string.set_backup), onBack = { finish() }) {
            settingsHeader(getString(R.string.hd_backup))
            item {
                SettingRow(
                    title = stringResource(R.string.backup_create),
                    summary = stringResource(R.string.backup_create_sum),
                    onClick = { showExport() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.backup_restore),
                    summary = stringResource(R.string.backup_restore_sum),
                    onClick = {
                        try {
                            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension("dat")
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
                            intent.addCategory(Intent.CATEGORY_OPENABLE)
                            intent.type = if (mime.isNullOrEmpty()) "*/*" else mime
                            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            pickBackup.launch(intent)
                        } catch (e: Exception) {
                            AppLog.skipped("BackupSettingsActivity.Content", e)
                        }
                    },
                )
            }
            settingsFooter(getString(R.string.backup_pw_page) + if (fingerLock) "\n" + getString(R.string.backup_finger_note) else "")
            // no fingerprint on this phone: a restored fingerprint lock would ask for the screen lock instead (or be
            // turned off); setting one up first keeps it working as before
            if (noFinger) {
                item {
                    SettingRow(
                        title = stringResource(R.string.finger_setup),
                        summary = stringResource(R.string.finger_setup_sum),
                        onClick = {
                            try { startActivity(ch.opumlabs.opumbrowser.lock.FingerActivity.enrollIntent()) } catch (_: Exception) {
                                try { startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) } catch (e: Exception) { AppLog.skipped("BackupSettingsActivity.Content", e) }
                            }
                        },
                        mark = { OutsideMark() },
                    )
                }
            }
            settingsHeader(getString(R.string.auto_backup))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.auto_backup),
                    summary = stringResource(R.string.auto_backup_sum),
                    checked = auto?.on == true,
                    onCheckedChange = { on ->
                        if (on) pickFolder() else Background.run(app) { AutoBackup.stop(app) }
                    },
                )
            }
            auto?.takeIf { it.on }?.let { s ->
                item {
                    SettingSegmentedRow(
                        title = stringResource(R.string.auto_backup_every),
                        options = listOf(stringResource(R.string.auto_backup_daily), stringResource(R.string.auto_backup_weekly)),
                        selectedIndex = AutoBackup.DAYS.indexOf(s.days).coerceAtLeast(0),
                        onSelect = { i -> Background.run(app) { AutoBackup.setDays(app, AutoBackup.DAYS[i]) } },
                    )
                }
                item {
                    SettingSegmentedRow(
                        title = stringResource(R.string.auto_backup_keep),
                        summary = stringResource(R.string.auto_backup_keep_sum),
                        options = AutoBackup.KEEPS.map { it.toString() },
                        selectedIndex = AutoBackup.KEEPS.indexOf(s.keep).coerceAtLeast(0),
                        onSelect = { i -> Background.run(app) { AutoBackup.setKeep(app, AutoBackup.KEEPS[i]) } },
                    )
                }
                item {
                    SettingRow(
                        title = stringResource(R.string.auto_backup_folder),
                        summary = autoFolder ?: stringResource(R.string.folder_not_selected),
                        onClick = { pickFolder() },
                    )
                }
                item {
                    SettingRow(
                        title = stringResource(R.string.auto_backup_password_change),
                        onClick = { askPassword = s.tree },
                    )
                }
                item {
                    val status = when {
                        autoRunning -> stringResource(R.string.auto_backup_running)
                        s.error != AutoBackup.OK && s.lastTry > s.last ->
                            stringResource(R.string.auto_backup_last_failed, stringResource(AutoBackup.errorText(s.error)))
                        s.last > 0L -> stringResource(R.string.auto_backup_last, ago(s.last).orEmpty(), autoFiles)
                        else -> stringResource(R.string.auto_backup_never)
                    }
                    SettingRow(
                        title = stringResource(R.string.auto_backup_now),
                        summary = status,
                        enabled = !autoRunning,
                        onClick = { backupNow() },
                    )
                }
            }
            settingsFooter(getString(R.string.auto_backup_note))
            settingsHeader(getString(R.string.bsync_hd))
            screenLinkRow(R.string.bsync_title, getString(R.string.bsync_link_sum)) { it.startActivity(Intent(it, BookmarkSyncSettingsActivity::class.java)) }
            settingsHeader(getString(R.string.hd_from_browsers))
            item {
                SettingRow(
                    title = stringResource(R.string.transfer_import_bookmarks),
                    summary = stringResource(R.string.transfer_import_bookmarks_summary),
                    onClick = transfer.importBookmarks,
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.transfer_import_passwords),
                    summary = stringResource(R.string.transfer_import_passwords_summary),
                    onClick = transfer.importPasswords,
                )
            }
            settingsHeader(getString(R.string.hd_to_browsers))
            item {
                SettingRow(
                    title = stringResource(R.string.transfer_export_bookmarks),
                    summary = stringResource(R.string.transfer_export_bookmarks_summary),
                    onClick = transfer.exportBookmarks,
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.transfer_export_passwords),
                    summary = stringResource(R.string.transfer_export_passwords_summary),
                    onClick = transfer.exportPasswords,
                )
            }
        }
        askPassword?.let { tree -> AutoBackupPassword(tree, auto) { askPassword = null } }
    }

    /** The automatic backup's password, asked when it is turned on for [tree] and for "Change password". */
    // the same password fields as the save dialog (PasswordVisualTransformation, as there)
    @Suppress("DEPRECATION")
    @Composable
    private fun AutoBackupPassword(tree: String, state: AutoBackup.State?, onDone: () -> Unit) {
        var password by remember { mutableStateOf("") }
        var password2 by remember { mutableStateOf("") }
        var error by remember { mutableIntStateOf(0) }
        val app = applicationContext
        OpumSheet(onDismiss = onDone, title = stringResource(R.string.auto_backup_password_title)) {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = 0 },
                label = { Text(stringResource(R.string.backup_password)) },
                singleLine = true,
                isError = error == 1,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                supportingText = {
                    Text(stringResource(if (error == 1) R.string.backup_password_short else R.string.auto_backup_password_note))
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = password2,
                onValueChange = { password2 = it; error = 0 },
                label = { Text(stringResource(R.string.backup_password_confirm)) },
                singleLine = true,
                isError = error == 2,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                supportingText = if (error == 2) ({ Text(stringResource(R.string.backup_password_mismatch)) }) else null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
            DialogButtonRow {
                DialogButton(stringResource(if (state?.on == true) R.string.save else R.string.auto_backup_turn_on), onClick = {
                    when {
                        password.length < BackupCrypto.MIN_PASSWORD -> error = 1
                        password != password2 -> error = 2
                        else -> {
                            val days = state?.days ?: 7
                            val keep = state?.keep ?: 5
                            val chosen = password
                            Background.run(app) { AutoBackup.start(app, tree, chosen, days, keep) }
                            close()
                        }
                    }
                })
            }
            Text(
                stringResource(R.string.auto_backup_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }

    private fun showImport(uri: String) {
        var applied = false
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(
            this as android.app.Activity,
            onDismiss = { if (applied) AppIntents.restartActivity(this, null, false) },
        ) { host ->
            DialogBackupLoad(host, uri, object : DialogApplyListener { override fun onApply() { applied = true } })
        }
    }

    private fun showExport() {
        var dialog: DialogBackupSave? = null
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(
            this as android.app.Activity,
            requestCodes = intArrayOf(19),
            onResult = { code, result, data ->
                val save = dialog
                if (save != null && code == 19 && result == RESULT_OK && data != null && save.appContext != null) {
                    val uri = data.data
                    if (uri == null) {
                        MainUtil.showToast(save.appContext, R.string.invalid_path)
                    } else {
                        val path = MainUri.treeDocUri(uri)
                        if (path.isNullOrEmpty()) {
                            MainUtil.showToast(save.appContext, R.string.invalid_path)
                        } else {
                            save.saveFolder(path)
                            AppIntents.keepUriPermission(save.appContext, uri)
                        }
                    }
                }
            },
        ) { host -> DialogBackupSave(host).also { dialog = it } }
    }
}
