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
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Backup & restore (tidied 2026-11-26): create a backup file or restore one; "Other browsers" imports and exports bookmarks (HTML) and passwords
 * (CSV) in the formats of Chrome and Firefox ([rememberBrowserTransfer]). Both dialogs ([DialogBackupLoad], [DialogBackupSave]) still do the real
 * work and are shown through `DialogShow.direct`; the export dialog's folder picker result (request code 19) is
 * forwarded to it. After a restore the app state is reloaded like the old screen did.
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
                    )
                }
            }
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
