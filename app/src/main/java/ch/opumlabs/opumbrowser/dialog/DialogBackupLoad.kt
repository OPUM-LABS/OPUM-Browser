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
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R as AppR
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap.CompressFormat
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.StreamUtil.decodeDataUri
import ch.opumlabs.opumbrowser.main.MainUtil.noOp
import ch.opumlabs.opumbrowser.pref.PrefZone.Companion.load
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import ch.opumlabs.opumbrowser.main.BackupCrypto
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Backup import (Settings > Backup > import, [backupPath] the picked file): pick what to restore (settings, quick access,
 * bookmarks, history, tabs, passwords), then [RestoreWork] unzips the backup and restores the chosen parts.
 * Loading / progress while it runs, Cancel / Canceling; afterwards "restart the app" (and [dialogApplyListener]),
 * "not changed", the "backup changed" note or Fail + Retry. Cancelled closes it.
 * Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogBackupLoad(
    settingBackup: android.app.Activity?,
    backupPath: String?,
    dialogApplyListener: DialogApplyListener?
) : ComposeBottomDialog(settingBackup) {
    /** Stand-in for the old check buttons: [checked] is what the task reads. */
    inner class Check {
        var checked by mutableStateOf(true)
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    private var loadJob: Job? = null
    var mainBusy: Boolean = false
    var backupPath: String? = null
    var zipPath: String? = null
    var unpackDir: String? = null
    var dataChanged: Boolean = false
    var finished: Boolean = false
    var scriptLang: String? = null
    var scriptLocale: String? = null
    var backImageSet: Boolean = false
    var secretImageSet: Boolean = false
    var totalFiles: Int = 0
    var progressRunnable: Runnable? = null
    var appContext: Context? = null
    var applyListener: DialogApplyListener? = null
    val checkSetting: Check = Check()
    val checkQuick: Check = Check()
    val checkBookmark: Check = Check()
    val checkHistory: Check = Check()
    val checkTabs: Check = Check()
    val checkPassword: Check = Check()
    val checkAddress: Check = Check()
    val checkReadLater: Check = Check()
    val checkPageWatch: Check = Check()
    val checkHighlight: Check = Check()
    val checkSsh: Check = Check()
    var progressMax: Int = 0
    var progressCount: Int = 0
    var lastProgressTime: Long = 0

    /** 0 = choices, 1 = progress, 2 = message. */
    internal var stage by mutableIntStateOf(0)
    private var progress by mutableFloatStateOf(0f)
    private var message by mutableIntStateOf(AppR.string.loading)
    internal var messageText by mutableStateOf<String?>(null)

    /** A restored fingerprint lock was turned off: this phone could not open it (see copyBackupFiles). */
    @Volatile
    internal var lockTurnedOff = false
    internal var mainLabel by mutableIntStateOf(AppR.string.backup_import)
    private var mainOn by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var targetError by mutableStateOf(false)
    /** Password for backups saved with one (BackupCrypto); 1 = missing, 2 = wrong. */
    private var password by mutableStateOf("")
    internal var passError by mutableIntStateOf(0)
    /** True once [zipPath] holds a decrypted password backup: its zip has no archive password. */
    var plainZip: Boolean = false
    private var outside = true

    init {
        this.progressRunnable = Runnable {
            val max = progressMax
            if (progressCount > max) progressCount = max
            progress = if (max <= 0) 0f else progressCount.toFloat() / max
        }
        this.appContext = context
        this.applyListener = dialogApplyListener
        this.backupPath = backupPath
        setSheet { Sheet() }
        show()
    }

    @Composable
    private fun ColumnScope.Sheet() {
        when (stage) {
            0 -> Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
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
                CheckRow(AppR.string.highlights, checkHighlight)
                CheckRow(AppR.string.ssh_backup_part, checkSsh)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; passError = 0 },
                    label = { Text(stringResource(AppR.string.backup_password)) },
                    singleLine = true,
                    isError = passError != 0,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (mainOn) onMain() }),
                    supportingText = {
                        Text(stringResource(when (passError) {
                            1 -> AppR.string.backup_password_needed
                            2 -> AppR.string.backup_password_wrong
                            else -> AppR.string.backup_password_load_note
                        }))
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            1 -> Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(stringResource(AppR.string.loading), style = MaterialTheme.typography.bodyLarge)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            else -> Box(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).heightIn(min = 88.dp).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(messageText ?: stringResource(message), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
        }
        DialogButtonRow {
            DialogButton(stringResource(mainLabel), { onMain() }, enabled = mainOn, filled = !isStopLabel(mainLabel))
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

    override fun setCanceledOnTouchOutside(cancel: Boolean) {
        outside = cancel
        super.setCanceledOnTouchOutside(cancel)
    }

    override fun canCancelFromScrim(): Boolean = outside


    /** Import / Cancel / Retry / OK. */
    private fun onMain() {
        if (mainBusy) return
        mainBusy = true
        mainHandler?.post {
            run step@{
                if (dataChanged || finished) {
                    dismiss()
                    return@step
                }
                if (loadJob.running) {
                    cancelLoad()
                    return@step
                }
                val c = checkSetting
                if (!c.checked && !checkQuick.checked && !checkBookmark.checked && !checkHistory.checked && !checkTabs.checked && !checkPassword.checked && !checkAddress.checked && !checkReadLater.checked && !checkPageWatch.checked && !checkHighlight.checked && !checkSsh.checked) {
                    targetError = true
                    showToast(appContext, AppR.string.backup_target)
                    return@step
                }
                startLoad()
            }
            mainBusy = false
        }
    }

    private fun deleteTask(tempPath: String?, segmentDir: String?) {
        if (!tempPath.isNullOrEmpty()) {
            File(tempPath).delete()
        }
        MainUtil.noOp(segmentDir)
    }

    /** Progress view for the row-by-row format (old `ApplyBusyTask`). */
    internal fun applyBusyTask() {
        if (appContext == null) return
        progressCount = 0
        progressMax = totalFiles
        lastProgressTime = 0L
        progress = 0f
        applyBusy(false)
        messageText = null
        stage = 1
    }

    class DbItem {
        var db: SQLiteDatabase? = null
        var table: String? = null
        var cleared: Boolean = false
    }

    fun clearTemp(all: Boolean) {
        if (this.zipPath.isNullOrEmpty() && this.unpackDir.isNullOrEmpty()) {
            return
        }
        val zipPath = this.zipPath
        val unpackDir = this.unpackDir
        this.zipPath = null
        this.unpackDir = null
        if (!all) {
            runInBackground { deleteTask(zipPath, unpackDir) }
            return
        }
        if (!zipPath.isNullOrEmpty()) {
            File(zipPath).delete()
        }
        MainUtil.noOp(unpackDir)
    }

    /** True once the running restore was cancelled (read by the restore work). */
    fun isCancelled(): Boolean = loadJob?.isCancelled == true

    /** Restores the chosen parts of the backup in the background. */
    private fun startLoad() {
        val work = RestoreWork(this, backupPath, if (password.isEmpty()) null else password.toCharArray())
        dataChanged = false
        finished = false
        applyBusy(true)
        showMessage(AppR.string.loading)
        applyMainOn(true)
        mainLabel = AppR.string.cancel
        setCanceledOnTouchOutside(false)
        loadJob?.cancel()
        loadJob = taskScope.launch {
            try {
                offMain(appContext, "DialogBackupLoad.load") { work.run(this) }
            } catch (e: CancellationException) {
                work.showCancelled()
                throw e
            } finally {
                // the typed password does not stay in memory
                work.secret?.fill(' ')
            }
            work.showResult()
        }
    }

    /** Cancel while importing (or close). */
    fun cancelLoad() {
        if (!loadJob.running) {
            dismiss()
            return
        }
        applyBusy(true)
        showMessage(AppR.string.canceling)
        applyMainOn(false)
        loadJob?.cancel()
    }

    fun ensureScriptLocale() {
        if (!scriptLang.isNullOrEmpty()) return
        val localeI = MainApp.currentLocale()
        val language = localeI.language
        if (language.isNullOrEmpty()) {
            return
        }
        val locale = Locale.US
        val lowerCase = language.lowercase(locale)
        val country = localeI.country
        val localeTag = if (!country.isNullOrEmpty()) "$lowerCase-${country.lowercase(locale)}" else null
        scriptLang = lowerCase
        scriptLocale = localeTag
    }

    /** Main button on / off. */
    fun applyMainOn(newMainOn: Boolean) {
        mainOn = newMainOn
    }

    /** Busy bar on / off. */
    fun applyBusy(newBusy: Boolean) {
        busy = newBusy
    }

    fun showMessage(newMessage: Int) {
        message = newMessage
        messageText = null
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
            val runnable = progressRunnable ?: return
            handler.removeCallbacks(runnable)
            mainHandler.post(runnable)
        }
    }

    override fun cancel() {
        cancelLoad()
    }

    override fun dismiss() {
        if (appContext != null) {
            loadJob?.cancel()
            clearTemp(false)
        }
        progressRunnable?.let { mainHandler?.removeCallbacks(it) }
        appContext = null
        applyListener = null
        backupPath = null
        scriptLang = null
        scriptLocale = null
        super.dismiss()
    }

    companion object {
        @JvmStatic
        fun fillValues(
            contentValues: ContentValues?,
            context: Context?,
            line: String?,
            type: String?,
            part: String?
        ): ContentValues? {
            var contentValues = contentValues
            var longNumber: Long
            if (context != null && !line.isNullOrEmpty() && !type.isNullOrEmpty() && !part.isNullOrEmpty()
            ) {
                try {
                    if ("s" == type) {
                        if (part != "null") {
                            if (contentValues == null) {
                                contentValues = ContentValues()
                            }
                            contentValues.put(line, part)
                        }
                    } else if ("b" == type) {
                        if (part != "null") {
                            val bitmap = StreamUtil.decodeDataUri(context, part)
                            if (ImageUtil.isBitmapOk(bitmap)) {
                                val byteArrayOutputStream = ByteArrayOutputStream()
                                bitmap.compress(CompressFormat.PNG, 100, byteArrayOutputStream)
                                if (contentValues == null) {
                                    contentValues = ContentValues()
                                }
                                contentValues.put(line, byteArrayOutputStream.toByteArray())
                                byteArrayOutputStream.close()
                            }
                        }
                    } else if ("i" == type) {
                        val color = parseColorSafe(part)
                        if (color != -1) {
                            if (contentValues == null) {
                                contentValues = ContentValues()
                            }
                            contentValues.put(line, color)
                        }
                    } else if ("l" == type) {
                        if (part.isNullOrEmpty()) {
                            longNumber = -1
                        } else {
                            try {
                                longNumber = part.toLong()
                            } catch (_: Exception) {
                                longNumber = -1
                            }
                        }
                        if (longNumber != -1L) {
                            if (contentValues == null) {
                                contentValues = ContentValues()
                            }
                            contentValues.put(line, longNumber)
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DialogBackupLoad.fillValues", e)
                }
            }
            return contentValues
        }
    }
}
