package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.database.Cursor
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbExport.exportCsv
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd
import ch.opumlabs.opumbrowser.db.book.DbBookAds
import ch.opumlabs.opumbrowser.db.book.DbBookAgent
import ch.opumlabs.opumbrowser.db.book.DbBookBlock
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookLocale
import ch.opumlabs.opumbrowser.db.book.DbBookMemo
import ch.opumlabs.opumbrowser.db.book.DbBookOver
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTmem
import ch.opumlabs.opumbrowser.db.book.DbBookTrans
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbRecentLang
import ch.opumlabs.opumbrowser.db.book.DbTabState
import ch.opumlabs.opumbrowser.db.book.DbTabThumb
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.createUri
import ch.opumlabs.opumbrowser.main.MainUri.findChild
import ch.opumlabs.opumbrowser.main.MainUri.externalVolumes
import ch.opumlabs.opumbrowser.main.AppIntents.pickTreeFolder
import ch.opumlabs.opumbrowser.main.FileNames.backupDirPath
import ch.opumlabs.opumbrowser.main.ScreenUtil.closeKeyboard
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.fileTimeStamp
import ch.opumlabs.opumbrowser.main.FileNames.newCacheFilePath
import ch.opumlabs.opumbrowser.main.FileNames.safeFileName
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.main.FileNames.deleteRecursive
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.main.Md5FileNameGenerator
import net.lingala.zip4j.core.ZipFile
import net.lingala.zip4j.model.ZipParameters
import java.io.BufferedWriter
import java.io.File
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import ch.opumlabs.opumbrowser.main.BackupCrypto
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Backup export (Settings > Backup > export): pick what to save (settings, quick access, bookmarks, history, tabs,
 * passwords), a file name and a folder, then [BackupWork] copies the databases / prefs, zips them with the
 * backup password and writes "<name>.dat" into the folder. Progress while saving, Cancel / Canceling, a message with
 * Retry when it failed or there was nothing to save; Success / Cancelled close it.
 * Compose now (on [ComposeBottomDialog]); same constructor, shows itself. [saveFolder] is still called with the folder the
 * system picker returned (request 19).
 */
@Suppress("deprecation")
class DialogBackupSave(settingBackup: android.app.Activity?) : ComposeBottomDialog(settingBackup) {
    /** Stand-in for the old check buttons: [checked] is what the task reads. */
    inner class Check {
        var checked by mutableStateOf(true)
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var progressMax: Int = 0
    var progressCount: Int = 0
    var lastProgressTime: Long = 0
    private var saveJob: Job? = null
    var mainBusy: Boolean = false
    var itemCount: Int = 0
    var folderList: ArrayList<String?>? = null
    var folderPath: String? = null
    var progressRunnable: Runnable
    var saveMode: Int
    var hostActivity: android.app.Activity?
    var appContext: Context?
    val checkSetting: Check = Check()
    val checkQuick: Check = Check()
    val checkBookmark: Check = Check()
    val checkHistory: Check = Check()
    val checkTabs: Check = Check()
    val checkPassword: Check = Check()
    val checkAddress: Check = Check()
    val checkReadLater: Check = Check()
    val checkPageWatch: Check = Check()

    /** 0 = choices, 1 = saving (progress), 2 = message. */
    private var stage by mutableIntStateOf(0)
    private var progress by mutableFloatStateOf(0f)
    private var message by mutableIntStateOf(AppR.string.fail)
    private var mainLabel by mutableIntStateOf(AppR.string.save)
    private var mainOn by mutableStateOf(true)
    private var veil by mutableStateOf(false)
    private var name by mutableStateOf("")
    private var nameError by mutableStateOf(false)
    private var folder by mutableStateOf<String?>(null)
    private var folderError by mutableStateOf(false)
    private var targetError by mutableStateOf(false)
    private var password by mutableStateOf("")
    private var password2 by mutableStateOf("")
    private var passError by mutableIntStateOf(0)
    /** The password the running task encrypts with (cleared when the task ends). */
    var pendingPassword: CharArray? = null
    private var menuOpen by mutableStateOf(false)
    private var menuItems by mutableStateOf<List<String>>(emptyList())

    init {
        this.progressRunnable = Runnable {
            val max = progressMax
            if (progressCount > max) progressCount = max
            progress = if (max <= 0) 0f else progressCount.toFloat() / max
        }
        this.saveMode = 2
        this.hostActivity = settingBackup
        this.appContext = context
        var stamp: String? = FileNames.fileTimeStamp(System.currentTimeMillis())
        if (!stamp.isNullOrEmpty() && stamp.endsWith(".")) {
            stamp = stamp.let { s -> s.substring(0, s.length - 1) }
        }
        name = if (stamp.isNullOrEmpty()) "OPUM_backup" else "OPUM_backup_$stamp"
        setSheet { Sheet() }
        show()
        runInBackground(Runnable {
            val ctx = appContext ?: return@Runnable
            val list = MainUri.externalVolumes(ctx)
            folderList = list
            PrefPath.picked = MainUri.findChild(appContext, PrefPath.picked, list)
            folderPath = MainUri.displayPath(ctx, MainUri.storageVolume())
            mainHandler?.post { showFolder() }
        })
    }

    private fun showFolder() {
        if (MainUri.storageVolume().isNullOrEmpty()) {
            folder = null
        } else {
            folder = folderPath
            folderError = false
        }
    }

    @Composable
    private fun ColumnScope.Sheet() {
        when (stage) {
            0 -> Choices(Modifier.weight(1f, fill = false))
            1 -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(stringResource(AppR.string.saving), style = MaterialTheme.typography.bodyLarge)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            else -> Box(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(16.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(message), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
        if (veil) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
        }
        DialogButtonRow {
            DialogButton(stringResource(mainLabel), { onMain() }, enabled = mainOn, filled = !isStopLabel(mainLabel))
        }
    }

    @Composable
    private fun Choices(modifier: Modifier) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            if (targetError) {
                Text(
                    stringResource(AppR.string.backup_target), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
            }
            CheckRow(AppR.string.setting, checkSetting)
            CheckRow(AppR.string.quick_access, checkQuick)
            CheckRow(AppR.string.bookmark, checkBookmark)
            CheckRow(AppR.string.history, checkHistory)
            CheckRow(AppR.string.tab_item, checkTabs)
            CheckRow(AppR.string.password, checkPassword)
            CheckRow(AppR.string.addresses, checkAddress)
            CheckRow(AppR.string.read_later_list, checkReadLater)
            CheckRow(AppR.string.page_watch_list, checkPageWatch)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; nameError = false },
                label = { Text(stringResource(AppR.string.name)) },
                singleLine = true,
                isError = nameError,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onEditorDone() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; passError = 0 },
                label = { Text(stringResource(AppR.string.backup_password)) },
                singleLine = true,
                isError = passError != 0,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                supportingText = {
                    Text(stringResource(if (passError == 1) AppR.string.backup_password_short else AppR.string.backup_password_note))
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
            OutlinedTextField(
                value = password2,
                onValueChange = { password2 = it; passError = 0 },
                label = { Text(stringResource(AppR.string.backup_password_confirm)) },
                singleLine = true,
                isError = passError == 2,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onEditorDone() }),
                supportingText = if (passError == 2) ({ Text(stringResource(AppR.string.backup_password_mismatch)) }) else null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Box {
                Column(Modifier.fillMaxWidth().clickable { openFolders() }.padding(horizontal = 24.dp, vertical = 12.dp)) {
                    Text(stringResource(AppR.string.save_location), style = MaterialTheme.typography.bodyLarge)
                    val folderNow = folder
                    Text(
                        if (folderNow == null) stringResource(AppR.string.folder_not_selected) else folderNow,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (folderNow == null || folderError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
                ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menuOpen, onDismiss = { menuOpen = false }) {
                    val items = menuItems
                    items.forEachIndexed { position, label ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menuOpen = false; pickFolder(position) })
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(AppR.string.direct_select)) },
                        onClick = { menuOpen = false; pickFolder(items.size) },
                    )
                }
            }
        }
    }

    @Composable
    private fun CheckRow(title: Int, check: Check?) {
        val c = check ?: return
        Row(
            Modifier.fillMaxWidth().clickable { c.checked = !c.checked; targetError = false }.padding(start = 24.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Checkbox(c.checked, { c.checked = it; targetError = false })
        }
    }

    private var outside = true

    override fun setCanceledOnTouchOutside(cancel: Boolean) {
        outside = cancel
        super.setCanceledOnTouchOutside(cancel)
    }

    override fun canCancelFromScrim(): Boolean = outside


    /** Folder row: the known folders plus "direct select", or straight to the picker. */
    private fun openFolders() {
        val list = folderList
        val ctx = appContext ?: return
        if (list.isNullOrEmpty()) {
            pickTreeFolder(hostActivity, MainUri.storageVolume())
            return
        }
        menuItems = list.map { MainUri.volumeLabel(ctx, it) }
        menuOpen = true
    }

    private fun pickFolder(size: Int) {
        val list = folderList
        if (list == null || size >= list.size) {
            pickTreeFolder(hostActivity, MainUri.storageVolume())
            return
        }
        saveFolder(list[size])
    }

    /** Save / Cancel / Retry. */
    private fun onMain() {
        if (mainBusy) return
        mainBusy = true
        mainHandler?.post {
            if (saveJob.running) cancelSave() else startSave()
            mainBusy = false
        }
    }

    /** Done on the keyboard. */
    private fun onEditorDone() {
        if (mainBusy || stage != 0) return
        mainBusy = true
        mainHandler?.post {
            startSave()
            mainBusy = false
        }
    }

    /** Resets the counters and shows the progress for the checked parts (the step count of a full backup). */
    private fun beginSave() {
        itemCount = 0
        stage = 1
        applyMainOn(true)
        mainLabel = AppR.string.cancel
        setCanceledOnTouchOutside(false)
        progressCount = 0
        var historyOn: Boolean
        var historyOrTabs = true
        var steps = if (checkSetting.checked) 18 else 0
        steps = if (checkQuick.checked) steps + 1 else steps
        steps = if (checkBookmark.checked) steps + 1 else steps
        if (checkHistory.checked) {
            steps++
            historyOn = true
        } else {
            historyOn = false
        }
        if (checkTabs.checked) {
            steps += 3
        } else {
            historyOrTabs = historyOn
        }
        steps = if (historyOrTabs) steps + 1 else steps
        val total = (if (checkPassword.checked) steps + 1 else steps) + (if (checkAddress.checked) 1 else 0) + (if (checkReadLater.checked) 1 else 0) + (if (checkPageWatch.checked) 1 else 0) + 5
        progressMax = total
        lastProgressTime = 0L
        progress = 0f
        applyVeil(false)
    }

    /** The backup work of one start; [saved] is the result. */
    private class BackupWork(private val dialog: DialogBackupSave, private val name: String?) {
        var saved: Boolean = false

        /**
         * Saves a backup: copies the selected databases and preference files into a temp folder, adds the exports,
         * zips the folder, encrypts it with the backup password and writes it into the chosen folder through MainUri
         * (any document-tree folder, Google Drive included, via the system picker). Cancel stops at the next step.
         */
        fun run() {
            val name = this.name ?: return
            val context = dialog.appContext
            var saved = false
            val dir = FileNames.newCacheFilePath(context)
            if (dir.isNullOrEmpty()) {
                this.saved = false
                return
            }
            val tempDir = File(dir)
            FileNames.deleteRecursive(tempDir)
            if (!tempDir.mkdirs()) {
                this.saved = false
                return
            }
            var zipPath: String? = null
            try {
                val list = ArrayList<File>()
                if (dialog.checkSetting.checked) {
                    for (index in 0..17) {
                        dialog.exportDb(context, dir, dbNames[index])?.let { file ->
                            list.add(file)
                        }
                        if (dialog.isCancelled()) {
                            this.saved = false
                            return
                        }
                        dialog.stepProgress()
                    }
                }
                if (dialog.checkQuick.checked) {
                    if (!addCounted(dialog, context, dir, "DbBookQuick.db", list)) {
                        return
                    }
                }
                if (dialog.checkBookmark.checked) {
                    if (!addCounted(dialog, context, dir, "DbBookWeb.db", list)) {
                        return
                    }
                }
                var withIcons = false
                if (dialog.checkHistory.checked) {
                    val file = dialog.exportDb(context, dir, "DbBookHistory.db")
                    if (file != null) {
                        list.add(file)
                        withIcons = true
                    } else {
                        dialog.itemCount++
                    }
                    if (dialog.isCancelled()) {
                        this.saved = false
                        return
                    }
                    dialog.stepProgress()
                }
                if (dialog.checkTabs.checked) {
                    val file = dialog.exportDb(context, dir, "DbBookTab3.db")
                    val tabs = file != null
                    if (tabs) {
                        list.add(file)
                        withIcons = true
                    } else {
                        dialog.itemCount++
                    }
                    if (dialog.isCancelled()) {
                        this.saved = false
                        return
                    }
                    dialog.stepProgress()
                    if (tabs) {
                        for (extra in arrayOf<String?>("DbTabState.db")) {
                            dialog.exportDb(context, dir, extra)?.let { fileValue ->
                                list.add(fileValue)
                            }
                            if (dialog.isCancelled()) {
                                this.saved = false
                                return
                            }
                            dialog.stepProgress()
                        }
                    }
                }
                if (withIcons) {
                    dialog.exportDb(context, dir, "DbBookIcon.db")?.let { file ->
                        list.add(file)
                    }
                    if (dialog.isCancelled()) {
                        this.saved = false
                        return
                    }
                    dialog.stepProgress()
                }
                if (dialog.checkPassword.checked) {
                    if (!addCounted(dialog, context, dir, "DbBookPass.db", list)) {
                        return
                    }
                }
                if (dialog.checkAddress.checked) {
                    if (!addCounted(dialog, context, dir, ch.opumlabs.opumbrowser.db.book.DbBookAddr.NAME, list)) {
                        return
                    }
                }
                if (dialog.checkReadLater.checked) {
                    if (!addCounted(dialog, context, dir, ch.opumlabs.opumbrowser.readlater.DbReadLater.NAME, list)) {
                        return
                    }
                }
                if (dialog.checkPageWatch.checked) {
                    if (!addCounted(dialog, context, dir, ch.opumlabs.opumbrowser.watch.DbPageWatch.NAME, list)) {
                        return
                    }
                }
                if (list.isEmpty()) {
                    this.saved = false
                    return
                }
                var prefs: Array<File>? = null
                if (context != null) {
                    val prefDir = File(context.filesDir, ".pref")
                    if (prefDir.isDirectory()) {
                        prefs = prefDir.listFiles()
                    }
                }
                // the settings files only with "Settings" (2026-11-25: they were always saved); the workspace list always,
                // it belongs to the data (which rows are which workspace's)
                val withSettings = dialog.checkSetting.checked
                if (prefs != null) {
                    for (pref in prefs) {
                        val prefName = pref.getName()
                        if (prefName.isNullOrEmpty()) {
                            continue
                        }
                        if (!withSettings && prefName != "PrefSpace") {
                            continue
                        }
                        for (index in secretTables.indices) {
                            if (prefName == secretTables[index]) {
                                var copy: File? = copyHashed(pref, dir, prefName)
                                // the sync passwords go into the backup opened, so it restores on any phone (see PassCrypt)
                                if (copy != null && prefName == ch.opumlabs.opumbrowser.pref.PrefBookSync.NAME) {
                                    try { ch.opumlabs.opumbrowser.sync.BookmarkSyncStore.openAllIn(copy) } catch (_: Exception) { copy.delete(); copy = null }
                                }
                                if (copy != null) {
                                    list.add(copy)
                                }
                                if (dialog.isCancelled()) {
                                    this.saved = false
                                    return
                                }
                                break
                            }
                        }
                    }
                }
                dialog.stepProgress()
                if (list.isEmpty()) {
                    this.saved = false
                    return
                }
                val exports = arrayOf<BooleanArray>(
                    booleanArrayOf(false, false),
                    booleanArrayOf(false, true),
                    booleanArrayOf(true, false),
                    booleanArrayOf(true, true)
                )
                for (export in exports) {
                    // the start page's background pictures are settings too
                    if (!withSettings) break
                    copyBackImage(context, dir, export[0], export[1])?.let { file ->
                        list.add(file)
                    }
                    if (dialog.isCancelled()) {
                        this.saved = false
                        return
                    }
                }
                dialog.stepProgress()
                zipPath = dir + "2"
                val zip = File(zipPath)
                if (zip.exists()) {
                    zip.delete()
                }
                val zipped = dialog.zipFiles(list, zipPath)
                val secret = dialog.pendingPassword
                var outPath: String? = zipPath
                if (zipped && secret != null) {
                    outPath = zipPath + "e"
                    if (!BackupCrypto.encrypt(zipPath, outPath, secret)) {
                        this.saved = false
                        return
                    }
                }
                try {
                    dialog.stepProgress()
                    val item = MainUri.createUri(context, MainUri.storageVolume(), null, name)
                    if (item != null && zipped) {
                        saved = MainUri.moveUri(context, outPath, item.uriString, false, true)
                    }
                } catch (_: Exception) {
                    saved = false
                }
                if (outPath != zipPath) {
                    File(outPath).delete()
                }
                dialog.stepProgress()
            } catch (e: Throwable) {
                AppLog.skipped("DialogBackupSave.doInBackground", e)
            }
            FileNames.deleteRecursive(tempDir)
            if (!zipPath.isNullOrEmpty()) {
                File(zipPath).delete()
            }
            dialog.stepProgress()
            this.saved = saved
        }

        /** Adds one database copy (counting a failure); returns false when cancelled.  */
        fun addCounted(
            dialog: DialogBackupSave,
            context: Context?,
            dir: String?,
            db: String?,
            list: ArrayList<File>?
        ): Boolean {
            val file = dialog.exportDb(context, dir, db)
            if (file != null) {
                list?.add(file)
            } else {
                dialog.itemCount++
            }
            if (dialog.isCancelled()) {
                saved = false
                return false
            }
            dialog.stepProgress()
            return true
        }

    }

    /** Saved: closes with "Success"; otherwise "Fail" (or "Nothing to save") and Retry. */
    private fun showSaveResult(saved: Boolean) {
        if (saved) {
            showToast(appContext, AppR.string.success)
            dismiss()
            return
        }
        if (appContext == null) {
            return
        }
        applyVeil(false)
        if (checkSetting.checked) {
            showMessage(AppR.string.fail)
        } else {
            val skipped = (if (checkQuick.checked) 1 else 0) + (if (checkBookmark.checked) 1 else 0) + (if (checkHistory.checked) 1 else 0) +
                (if (checkTabs.checked) 1 else 0) + (if (checkPassword.checked) 1 else 0) + (if (checkAddress.checked) 1 else 0) +
                (if (checkReadLater.checked) 1 else 0) + (if (checkPageWatch.checked) 1 else 0)
            showMessage(if (skipped == itemCount) AppR.string.save_empty else AppR.string.fail)
        }
        mainLabel = AppR.string.retry
        applyMainOn(true)
        setCanceledOnTouchOutside(true)
    }

    fun exportDb(context: Context?, dir: String?, extra: String?): File? {
        if (saveMode == 2) {
            if (context == null) {
                return null
            }
            val dbFile = context.getDatabasePath(extra)
            if (dbFile == null || !dbFile.exists()) {
                return null
            }
            val copy = compactCopy(dbFile, dir) ?: copyHashed(dbFile, dir, dbFile.getName())
            // saved passwords go into the backup opened, so it restores on any phone (see PassCrypt)
            if (copy != null && "DbBookPass.db" == extra) {
                try { DbBookPass.openAllIn(copy) } catch (_: Exception) { copy.delete(); return null }
            }
            if (copy != null && ch.opumlabs.opumbrowser.db.book.DbBookAddr.NAME == extra) {
                try { ch.opumlabs.opumbrowser.db.book.DbBookAddr.openAllIn(copy) } catch (_: Exception) { copy.delete(); return null }
            }
            return copy
        }
        if (context == null) {
            return null
        }
        val dbPath = context.getDatabasePath(extra)
        if (dbPath == null || dbPath.getName().isNullOrEmpty()) {
            return null
        }
        val md5FileNameGenerator = dir + "/" + Md5FileNameGenerator().generate(dbPath.getName())
        if ("DbAdsCmd.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbAdsCmd.get(context).writableDatabase,
                    "DbAdsCmd_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_host", record.getString(record.getColumnIndex("_host")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_ele", record.getString(record.getColumnIndex("_ele")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_doc", record.getString(record.getColumnIndex("_doc")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_rsv1", record.getString(record.getColumnIndex("_rsv1")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_rsv2", record.getString(record.getColumnIndex("_rsv2")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookAds.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookAds.get(context).writableDatabase,
                    "DbBookAds_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookAgent.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookAgent.get(context).writableDatabase,
                    "DbBookAgent_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_text", record.getString(record.getColumnIndex("_text")))
            })
        } else if ("DbBookBlock.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookBlock.get(context).writableDatabase,
                    "DbBookBlock_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeIntEntry(bufferedWriter, "_type", record.getInt(record.getColumnIndex("_type")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_image", record.getString(record.getColumnIndex("_image")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookFilter.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookFilter.get(context).writableDatabase,
                    "DbBookFilter_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_use", record.getInt(record.getColumnIndex("_use")))
            })
        } else if ("DbBookJava.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookJava.get(context).writableDatabase,
                    "DbBookJava_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookLink.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookLink.get(context).writableDatabase,
                    "DbBookLink_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookLocale.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookLocale.get(context).writableDatabase,
                    "DbBookLocale_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_code", record.getString(record.getColumnIndex("_code")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_index", record.getInt(record.getColumnIndex("_index")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_name", record.getString(record.getColumnIndex("_name")))
            })
        } else if ("DbBookMemo.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookMemo.get(context).writableDatabase,
                    "DbBookMemo_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_text", record.getString(record.getColumnIndex("_text")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_order", record.getInt(record.getColumnIndex("_order")))
            })
        } else if ("DbBookOver.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookOver.get(context).writableDatabase,
                    "DbBookOver_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookPop.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookPop.get(context).writableDatabase,
                    "DbBookPop_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookRecent.db" == extra) {
            if (md5FileNameGenerator.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = query(
                    DbBookRecent.get(context).writableDatabase,
                    "DbBookRecent_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return exportCsv(cursor, md5FileNameGenerator, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeIntEntry(bufferedWriter, "_secret", record.getInt(record.getColumnIndex("_secret")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
            })
        } else if ("DbBookScript.db" == extra) {
            return DbBookScript.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookSearch.db" == extra) {
            return DbBookSearch.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookTmem.db" == extra) {
            return DbBookTmem.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookTrans.db" == extra) {
            return DbBookTrans.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookUser.db" == extra) {
            return DbBookUser.exportFile(context, md5FileNameGenerator)
        } else if ("DbRecentLang.db" == extra) {
            return DbRecentLang.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookHistory.db" == extra) {
            return DbBookHistory.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookIcon.db" == extra) {
            return DbBookIcon.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookPass.db" == extra) {
            return DbBookPass.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookQuick.db" == extra) {
            return DbBookQuick.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookTab3.db" == extra) {
            return DbBookTab.exportFile(context, md5FileNameGenerator)
        } else if ("DbBookWeb.db" == extra) {
            return DbBookWeb.exportFile(context, md5FileNameGenerator)
        } else if ("DbTabState.db" == extra) {
            return DbTabState.exportFile(context, md5FileNameGenerator)
        } else if ("DbTabThumb.db" == extra) {
            return DbTabThumb.exportFile(context, md5FileNameGenerator)
        }
        return null
    }

    /** True once the running save was cancelled (read by the backup work). */
    fun isCancelled(): Boolean = saveJob?.isCancelled == true

    /** Cancel while saving (or close). */
    fun cancelSave() {
        if (!saveJob.running) {
            dismiss()
            return
        }
        applyVeil(true)
        showMessage(AppR.string.canceling)
        applyMainOn(false)
        saveJob?.cancel()
    }

    /** Checks the folder, name and targets, then starts the task. */
    fun startSave() {
        if (appContext == null) {
            return
        }
        if (MainUri.storageVolume().isNullOrEmpty()) {
            folderError = true
            showToast(appContext, AppR.string.select_dir)
            return
        }
        val trimmedName = name.trim { it <= ' ' }
        if (trimmedName.isNullOrEmpty()) {
            nameError = true
            showToast(appContext, AppR.string.input_name)
            return
        }
        if (trimmedName.toByteArray().size > 200) {
            nameError = true
            showToast(appContext, AppR.string.long_name)
            return
        }
        if (!checkSetting.checked && !checkQuick.checked && !checkBookmark.checked && !checkHistory.checked && !checkTabs.checked && !checkPassword.checked && !checkAddress.checked && !checkReadLater.checked && !checkPageWatch.checked) {
            targetError = true
            showToast(appContext, AppR.string.backup_target)
            return
        }
        if (password.length < BackupCrypto.MIN_PASSWORD) {
            passError = 1
            showToast(appContext, AppR.string.backup_password_short)
            return
        }
        if (password != password2) {
            passError = 2
            showToast(appContext, AppR.string.backup_password_mismatch)
            return
        }
        pendingPassword = password.toCharArray()
        val fileName = FileNames.safeFileName(trimmedName + ".dat")
        closeKeyboard(appContext, window?.decorView)
        saveJob?.cancel()
        beginSave()
        val work = BackupWork(this, fileName)
        saveJob = taskScope.launch {
            try {
                offMain(appContext, "DialogBackupSave.save") { work.run() }
            } catch (e: CancellationException) {
                showToast(appContext, AppR.string.cancelled)
                dismiss()
                throw e
            }
            showSaveResult(work.saved)
        }
    }

    /** Main button on / off. */
    fun applyMainOn(newMainOn: Boolean) {
        mainOn = newMainOn
    }

    /** Busy bar on / off. */
    fun applyVeil(newVeil: Boolean) {
        veil = newVeil
    }

    fun showMessage(newMessage: Int) {
        message = newMessage
        stage = 2
    }

    fun stepProgress() {
        val progressMax = this.progressMax
        if (progressMax != 0) {
            val progressCount = this.progressCount + 1
            this.progressCount = progressCount
            if (progressCount < progressMax) {
                val now = System.currentTimeMillis()
                if (now - lastProgressTime < 200) {
                    return
                } else {
                    lastProgressTime = now
                }
            }
            val handler = mainHandler ?: return
            val runnable = progressRunnable
            handler.removeCallbacks(runnable)
            handler.post(runnable)
        }
    }

    /** Folder chosen (from the menu or the system picker). */
    fun saveFolder(picked: String?) {
        if (picked.isNullOrEmpty() || picked == PrefPath.picked) {
            return
        }
        PrefPath.picked = picked
        runInBackground(Runnable {
            val ctx = appContext ?: return@Runnable
            val volume = MainUri.storageVolume()
            PrefSet.putDownUri(ctx, volume)
            folderPath = MainUri.displayPath(ctx, volume)
            mainHandler?.post { showFolder() }
        })
    }

    @Throws(Throwable::class)
    fun zipFiles(files: ArrayList<File>?, zipPath: String?): Boolean {
        if (!files.isNullOrEmpty()) {
            try {
                val zipFile = ZipFile(zipPath)
                zipFile.setFileNameCharset(MainConst.defaultCharset)
                val progressMonitor = zipFile.progressMonitor
                val zipParameters = ZipParameters()
                zipParameters.compressionMethod = 8
                zipParameters.compressionLevel = 9
                // The archive is encrypted as a whole afterwards with the user's password (BackupCrypto).
                zipParameters.isEncryptFiles = false
                zipFile.addFiles(files, zipParameters)
                if (progressMonitor.result != 2) {
                    return true
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupSave.zipFiles", e)
            }
        }
        return false
    }

    override fun cancel() {
        cancelSave()
    }

    override fun dismiss() {
        pendingPassword?.fill(' ')
        pendingPassword = null
        saveJob?.cancel()
        mainHandler?.removeCallbacks(progressRunnable)
        hostActivity = null
        appContext = null
        folderList = null
        folderPath = null
        super.dismiss()
    }

    companion object {
        val secretTables: Array<String> = arrayOf(
            "PrefAlbum",
            "PrefEditor",
            "PrefFloat",
            "PrefImage",
            "PrefList",
            "PrefMain",
            "PrefPdf",
            "PrefRead",
            "PrefSecret",
            "PrefSync",
            "PrefTts",
            "PrefVideo",
            "PrefWeb",
            "PrefZone",
            "PrefZtwo",
            "PrefZtri",
            // the workspaces (2026-11-24): they stay until the user deletes them, so backups carry them
            "PrefSpace",
            // where the workspaces sync their bookmarks (2026-11-28), with the settings
            ch.opumlabs.opumbrowser.pref.PrefBookSync.NAME
        )
        val secretTablesAll: Array<String> =
            arrayOf("back.jpg", "nor_land.jpg", "sec_port.jpg", "sec_land.jpg")
        val dbNames: Array<String> = arrayOf(
            "DbAdsCmd.db",
            "DbBookAds.db",
            "DbBookAgent.db",
            "DbBookBlock.db",
            "DbBookFilter.db",
            "DbBookJava.db",
            "DbBookLink.db",
            "DbBookLocale.db",
            "DbBookMemo.db",
            "DbBookOver.db",
            "DbBookPop.db",
            "DbBookRecent.db",
            "DbBookScript.db",
            "DbBookSearch.db",
            "DbBookTmem.db",
            "DbBookTrans.db",
            "DbBookUser.db",
            "DbRecentLang.db"
        )
        val prefNames: Array<String> = arrayOf(
            "DbBookHistory.db",
            "DbBookIcon.db",
            "DbBookPass.db",
            "DbBookAddr.db",
            "DbReadLater.db",
            "DbPageWatch.db",
            "DbBookQuick.db",
            "DbBookTab3.db",
            "DbBookWeb.db",
            "DbTabState.db",
            "DbTabThumb.db"
        )

        /** Copies a database with VACUUM INTO, which drops free pages and rebuilds indexes compactly. */
        @JvmStatic
        fun compactCopy(dbFile: File, dir: String?): File? {
            val dest = File(dir + "/" + Md5FileNameGenerator().generate(dbFile.getName()))
            dest.delete()
            return try {
                val db = android.database.sqlite.SQLiteDatabase.openDatabase(
                    dbFile.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE,
                )
                try {
                    db.execSQL("VACUUM INTO ?", arrayOf<Any>(dest.path))
                } finally {
                    db.close()
                }
                if (dest.length() > 0) dest else null
            } catch (_: Exception) {
                dest.delete()
                null
            }
        }

        @JvmStatic
        fun copyHashed(file: File, dir: String?, prefName: String?): File? {
            if (prefName.isNullOrEmpty()) {
                return null
            }
            val sb = StringBuilder().append(dir).append("/")
            sb.append(Md5FileNameGenerator().generate(prefName))
            val path = sb.toString()
            if (FileNames.copyFile(file.path, path)) {
                return File(path)
            }
            return null
        }

        @JvmStatic
        fun copyBackImage(context: Context?, dir: String?, secret: Boolean, withName: Boolean): File? {
            if (secret) {
                if (!BrowserSettings.quickBackSecret.value) {
                    return null
                }
            } else if (!BrowserSettings.quickBack.value) {
                return null
            }
            try {
                val backDir = backupDirPath(context, secret, withName)
                if (backDir.isNullOrEmpty()) {
                    return null
                }
                val file = File(backDir)
                if (file.exists()) {
                    return copyHashed(file, dir, file.getName())
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }
    }
}
