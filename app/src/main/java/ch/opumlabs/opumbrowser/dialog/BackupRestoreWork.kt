package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.dialog.DialogBackupLoad.DbItem
import ch.opumlabs.opumbrowser.dialog.DialogBackupLoad.Companion.fillValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.script.Script
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.compress.CompressUtilZip.Companion.canOpen
import ch.opumlabs.opumbrowser.compress.CompressUtilZip2
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.saveScript
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbTabThumb
import ch.opumlabs.opumbrowser.main.MainUtil.legacyBackupKey
import ch.opumlabs.opumbrowser.main.StreamUtil.openFileInput
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.newCacheFilePath
import ch.opumlabs.opumbrowser.main.StreamUtil.copyFileOrUri
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.script.Script.Companion.parse
import ch.opumlabs.opumbrowser.main.Md5FileNameGenerator
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.BackupCrypto
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

// Backup restore: the background work that reads a backup and puts its databases, settings and files back, for [DialogBackupLoad].

/** The restore work of one start ([path]: the chosen backup, [secret]: the typed password) and its result. */
internal class RestoreWork(private val dialog: DialogBackupLoad, val path: String?, val secret: CharArray?) {
    var isValid: Boolean = false
    var done: Boolean = false
    /** A database of a format 2 backup could not be copied (its old data stays). */
    private var copyFailed: Boolean = false
    /** 1 = the backup needs a password, 2 = the password is wrong. */
    var passIssue: Int = 0

    /**
     * Restores a backup. Gets the zip ([zipPath], else copies it from the chosen document, which can be on Google Drive through the system picker),
     * checks it, then extracts with the first matching format (2, 3, then 0) into [unpackDir].
     * Format 2: database files are copied over the app databases. Format 3: each table file is a row dump
     * ("//|#_line_#|//" between rows, three lines per column) replayed into the table, scripts are re-parsed.
     * Format 0 (oldest): a single "db_file" with "||name" sections replayed row by row. Preferences are
     * restored last. The result reports a bad zip or the outcome.
     */
    fun run(scope: CoroutineScope) {
        if (!fetchZip(dialog) || !scope.isActive) {
            return
        }
        if (!dialog.plainZip && BackupCrypto.isPasswordBackup(dialog.zipPath)) {
            val secret = this.secret
            if (secret == null) {
                passIssue = 1
                return
            }
            val zipPath = dialog.zipPath ?: return
            val plain = zipPath + "d"
            val result = BackupCrypto.decrypt(zipPath, plain, secret)
            if (result != BackupCrypto.OK) {
                passIssue = if (result == BackupCrypto.WRONG_PASSWORD) 2 else 0
                isValid = result != BackupCrypto.WRONG_PASSWORD
                return
            }
            dialog.zipPath?.let { File(it).delete() }
            dialog.zipPath = plain
            dialog.plainZip = true
        }
        val valid = canOpen(dialog.appContext, dialog.zipPath)
        isValid = !valid
        if (!valid || !scope.isActive) {
            return
        }
        val mode: Int
        try {
            if (dialog.unzipLegacy(2)) {
                mode = 2
            } else {
                if (!scope.isActive) {
                    return
                }
                if (dialog.unzipLegacy(3)) {
                    mode = 3
                } else {
                    if (!scope.isActive) {
                        return
                    }
                    if (dialog.unzipLegacy(0)) {
                        mode = 0
                    } else {
                        if (!scope.isActive) {
                            return
                        }
                        isValid = !CompressUtilZip2.opensWith(dialog.zipPath, legacyBackupKey(0))
                        return
                    }
                }
            }
        } catch (_: Throwable) {
            return
        }
        val unpackDir = dialog.unpackDir
        if (!scope.isActive || unpackDir.isNullOrEmpty() || !File(unpackDir).isDirectory()) {
            return
        }
        val files = File(unpackDir).listFiles()
        if (files == null || files.isEmpty()) {
            return
        }
        var names: ArrayList<PrefName>? = null
        if (mode != 0) {
            names = ArrayList<PrefName>()
            for (db in DialogBackupSave.dbNames) {
                names.add(prefName(db))
            }
            for (db in DialogBackupSave.prefNames) {
                names.add(prefName(db))
            }
            if (mode == 3) {
                var total = files.size + 1
                for (file in files) {
                    val db: String? = dbName(names, file.name)
                    if (!db.isNullOrEmpty()) {
                        total += Companion.currentRows(dialog.appContext, db)
                    }
                }
                dialog.totalFiles = total
                if (dialog.mainHandler != null) {
                    dialog.mainHandler.post { dialog.applyBusyTask() }
                }
            }
        }
        dialog.copyBackupFiles(dialog.appContext, files, true)
        dialog.copyBackupFiles(dialog.appContext, files, false)
        val done: Boolean
        if (mode == 0) {
            done = restoreLegacy(dialog)
        } else if (mode == 2) {
            done = restoreFiles(dialog, files, names)
            copyFailed = !done
        } else {
            for (file in files) {
                val db: String? = dbName(names, file.name)
                if (db.isNullOrEmpty()) {
                    continue
                }
                if ("DbBookScript.db" == db) {
                    replayScripts(dialog, file, db)
                } else {
                    replayRows(dialog, file, db)
                }
                dialog.stepProgress()
            }
            done = true
        }
        this.done = done
        if (done || dialog.dataChanged) {
            dialog.clearTemp(true)
        }
        dialog.stepProgress()
    }

    /** Makes the backup zip available as [zipPath]; returns false when it cannot be fetched.  */
    fun fetchZip(dialog: DialogBackupLoad): Boolean {
        val context = dialog.appContext ?: return false
        val zipPath = dialog.zipPath
        if (!zipPath.isNullOrEmpty() && File(zipPath).exists()) {
            return true
        }
        val temp = FileNames.newCacheFilePath(context)
        if (temp.isNullOrEmpty()) {
            return false
        }
        val ok = StreamUtil.copyFileOrUri(context, path, temp)
        if (ok) {
            dialog.zipPath = temp
        }
        return ok
    }

    /** Restart note + OK, after something was restored. */
    private fun restored(dialogBackupLoad: DialogBackupLoad) {
        // workspaces made after the backup are gone; the next start deletes what is left of them in other tables
        ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings.editNow(dialogBackupLoad.appContext) {
            set(ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings.restored, true)
        }
        dialogBackupLoad.showMessage(AppR.string.app_restart)
        val ctx = dialogBackupLoad.appContext
        if (ctx != null && (dialogBackupLoad.lockTurnedOff || copyFailed)) {
            val sb = StringBuilder(ctx.getString(AppR.string.app_restart))
            if (dialogBackupLoad.lockTurnedOff) sb.append("\n\n").append(ctx.getString(AppR.string.lock_finger_off))
            // some parts were restored, others not: say so instead of a plain success
            if (copyFailed) sb.append("\n\n").append(ctx.getString(AppR.string.fail))
            dialogBackupLoad.messageText = sb.toString()
        }
        dialogBackupLoad.applyListener?.onApply()
        dialogBackupLoad.applyBusy(false)
        dialogBackupLoad.applyMainOn(true)
        dialogBackupLoad.mainLabel = AppR.string.ok
        dialogBackupLoad.setCanceledOnTouchOutside(true)
    }

    /** After a cancel (or failure): restored parts still count, otherwise "Cancelled" and close. */
    fun showCancelled() {
        val d = dialog
        if (d.appContext == null) {
            return
        }
        if (!d.dataChanged) {
            showToast(d.appContext, AppR.string.cancelled)
            d.dismiss()
            return
        }
        restored(d)
    }

    fun showResult() {
        val d = dialog
        if (d.appContext == null) {
            return
        }
        if (d.dataChanged) {
            restored(d)
            return
        }
        if (passIssue != 0) {
            d.passError = passIssue
            d.applyBusy(false)
            d.stage = 0
            d.mainLabel = AppR.string.backup_import
            d.applyMainOn(true)
            d.setCanceledOnTouchOutside(true)
            return
        }
        if (!isValid) {
            d.applyBusy(false)
            if (!done) {
                d.showMessage(AppR.string.fail)
                d.mainLabel = AppR.string.retry
            } else {
                d.finished = true
                d.showMessage(AppR.string.not_changed)
                d.mainLabel = AppR.string.ok
            }
            d.applyMainOn(true)
            d.setCanceledOnTouchOutside(true)
            return
        }
        d.finished = true
        val ctx = d.appContext ?: return
        val sb = StringBuilder()
        sb.append(ctx.getString(AppR.string.backup_changed_1)).append("\n")
        sb.append(ctx.getString(AppR.string.backup_changed_2)).append("\n")
        sb.append(ctx.getString(AppR.string.backup_changed_3))
        d.applyBusy(false)
        d.messageText = sb.toString()
        d.stage = 2
        d.applyMainOn(true)
        d.mainLabel = AppR.string.ok
        d.setCanceledOnTouchOutside(true)
    }

    companion object {
        private fun prefName(db: String): PrefName {
            val name = PrefName()
            name.db = db
            name.fileName = Md5FileNameGenerator().generate(db)
            return name
        }

        /** Database name for an extracted file (stored under the md5 of the name), or null.  */
        private fun dbName(names: ArrayList<PrefName>?, fileName: String?): String? {
            if (fileName.isNullOrEmpty() || names == null) {
                return null
            }
            for (name in names) {
                if (fileName == name.fileName) {
                    return name.db
                }
            }
            return null
        }

        /** Row count of the app's own table for the progress total (only the row-by-row tables count).  */
        private fun currentRows(context: Context?, db: String?): Int {
            if (context == null) {
                return 0
            }
            val helper: SQLiteOpenHelper?
            val table: String?
            when (db) {
                "DbBookScript.db" -> {
                    helper = DbBookScript.get(context)
                    table = "DbBookScript_table"
                }

                "DbBookIcon.db" -> {
                    helper = DbBookIcon.get(context)
                    table = "DbBookIcon_table"
                }

                "DbBookPass.db" -> {
                    helper = DbBookPass.get(context)
                    table = "DbBookPass_table"
                }

                "DbBookQuick.db" -> {
                    helper = DbBookQuick.get(context)
                    table = "DbBookQuick_table"
                }

                "DbBookSearch.db" -> {
                    helper = DbBookSearch.get(context)
                    table = "DbBookSearch_table"
                }

                "DbBookWeb.db" -> {
                    helper = DbBookWeb.get(context)
                    table = "DbBookWeb_table"
                }

                "DbTabThumb.db" -> {
                    helper = DbTabThumb.get(context)
                    table = "DbTabThumb_table"
                }

                else -> return 0
            }
            var cursor: Cursor? = null
            var count = 0
            try {
                cursor = DbUtil.query(helper.writableDatabase, table, null, null, null, null)
                if (cursor != null) {
                    count = cursor.count
                }
            } catch (_: Exception) {
                count = 0
            }
            cursor?.close()
            return count
        }

        /** Oldest format: one "db_file" with "||name" section headers.  */
        private fun restoreLegacy(dialog: DialogBackupLoad): Boolean {
            var `in`: InputStream? = null
            var reader: BufferedReader? = null
            var ok = false
            try {
                `in` = openFileInput(dialog.unpackDir + "/" + Md5FileNameGenerator().generate("db_file"))
                reader = BufferedReader(InputStreamReader(`in`))
                var lines: ArrayList<String?> = ArrayList<String?>()
                var section: String? = null
                for (line in reader.lineSequence()) {
                    if (dialog.isCancelled()) {
                        break
                    }
                    if (line.startsWith("||")) {
                        dialog.importLines(dialog.appContext, section, lines)
                        section = line.substring(2)
                        lines = ArrayList<String?>()
                    } else {
                        lines.add(line)
                    }
                }
                if (!dialog.isCancelled()) {
                    dialog.importLines(dialog.appContext, section, lines)
                }
                ok = true
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.restoreLegacy", e)
            }
            try {
                reader?.close()
            } catch (_: Exception) {
            }
            try {
                if (`in` != null) {
                    `in`.close()
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.restoreLegacy", e)
            }
            return ok
        }

        /** Format 2: copies each database file over the app's database; false when a copy failed.  */
        private fun restoreFiles(
            dialog: DialogBackupLoad,
            files: Array<File>,
            names: ArrayList<PrefName>?
        ): Boolean {
            val context = dialog.appContext ?: return false
            var allCopied = true
            for (file in files) {
                val db: String? = dbName(names, file.name)
                if (db.isNullOrEmpty()) {
                    continue
                }
                // only what is ticked (2026-11-28: every database in the backup was copied over, whatever was ticked)
                if (!dialog.wanted(db)) {
                    continue
                }
                val target = context.getDatabasePath(db)
                if (target == null) {
                    continue
                }
                // copy beside the target first: a failed copy (storage full) keeps the old database
                val temp = File(target.path + ".restore")
                if (!FileNames.copyFile(file.path, temp.path) || !temp.renameTo(target)) {
                    temp.delete()
                    allCopied = false
                    continue
                }
                // side files of the replaced database would be replayed into the new one at the next start
                for (suffix in arrayOf("-journal", "-wal", "-shm")) {
                    File(target.path + suffix).delete()
                }
                // restored bookmarks are new rows: the bookmark sync starts afresh and joins both sides
                if ("DbBookWeb.db" == db) ch.opumlabs.opumbrowser.sync.BookmarkSyncStore.forgetStates(context)
                dialog.dataChanged = true
            }
            return allCopied
        }

        /**
         * Format 3 scripts: blocks between separators are name, second line, then the script body; each parsed
         * script is saved. The table is cleared before the first one.
         */
        private fun replayScripts(dialog: DialogBackupLoad, file: File, db: String?) {
            val context = dialog.appContext ?: return
            val item = dialog.openDbItem(context, db) ?: return
            var `in`: InputStream? = null
            var reader: BufferedReader? = null
            try {
                `in` = openFileInput(file.path)
                reader = BufferedReader(InputStreamReader(`in`))
                var first = true
                var name: String? = null
                var second: String? = null
                var body: StringBuilder? = null
                while (!dialog.isCancelled()) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith(ROW_SEPARATOR)) {
                        if (body != null) {
                            first =
                                saveScript(dialog, item, first, name, second, body.toString())
                            body = null
                        }
                        name = null
                        second = null
                    } else if (name.isNullOrEmpty()) {
                        name = line
                    } else if (second.isNullOrEmpty()) {
                        second = line
                    } else {
                        if (body == null) {
                            body = StringBuilder()
                        } else {
                            body.append("\n")
                        }
                        body.append(line)
                    }
                }
                if (body != null) {
                    saveScript(dialog, item, first, name, second, body.toString())
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.replayScripts", e)
            }
            try {
                reader?.close()
            } catch (_: Exception) {
            }
            try {
                if (`in` != null) {
                    `in`.close()
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.replayScripts", e)
            }
        }

        private fun saveScript(
            dialog: DialogBackupLoad,
            item: DbItem,
            first: Boolean,
            name: String?,
            second: String?,
            body: String?
        ): Boolean {
            if (first) {
                deleteWhere(item.db, item.table, null, null)
            }
            dialog.ensureScriptLocale()
            val script = Script.parse(dialog.appContext, name, second, body, dialog.scriptLang, dialog.scriptLocale, false)
            if (script != null && DbBookScript.saveScript(dialog.appContext, script, null, dialog.scriptLang, dialog.scriptLocale) != null) {
                dialog.dataChanged = true
            }
            dialog.stepProgress()
            return false
        }

        /** Format 3 tables: rows of (column, type, value) line triples, inserted after clearing the table.  */
        private fun replayRows(dialog: DialogBackupLoad, file: File, db: String?) {
            val context = dialog.appContext ?: return
            val item = dialog.openDbItem(context, db) ?: return
            val perRow =
                "DbBookIcon.db" == db || "DbBookPass.db" == db || "DbBookQuick.db" == db
                        || "DbBookSearch.db" == db || "DbBookWeb.db" == db || "DbTabThumb.db" == db
            var `in`: InputStream? = null
            var reader: BufferedReader? = null
            try {
                `in` = openFileInput(file.path)
                reader = BufferedReader(InputStreamReader(`in`))
                var first = true
                var values: ContentValues? = null
                while (!dialog.isCancelled()) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith(ROW_SEPARATOR)) {
                        if (values != null) {
                            first = insertRow(dialog, item, first, values, perRow)
                            values = null
                        }
                        continue
                    }
                    val type = reader.readLine()
                    if (type == null) {
                        break
                    }
                    val value = reader.readLine()
                    if (value == null) {
                        break
                    }
                    values = fillValues(values, context, line, type, value)
                }
                if (values != null) {
                    insertRow(dialog, item, first, values, perRow)
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.replayRows", e)
            }
            try {
                reader?.close()
            } catch (_: Exception) {
            }
            try {
                if (`in` != null) {
                    `in`.close()
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.replayRows", e)
            }
            // backups carry the passwords opened (any phone can restore them): seal them with this phone's key
            if ("DbBookPass.db" == db) DbBookPass.sealPlain(context)
            if (ch.opumlabs.opumbrowser.ssh.DbSsh.NAME == db) ch.opumlabs.opumbrowser.ssh.DbSsh.sealPlain(context)
        }

        private fun insertRow(
            dialog: DialogBackupLoad?,
            item: DbItem,
            first: Boolean,
            values: ContentValues?,
            perRow: Boolean
        ): Boolean {
            if (first) {
                deleteWhere(item.db, item.table, null, null)
                // restored bookmarks are new rows: the bookmark sync starts afresh and joins both sides
                val context = dialog?.appContext
                if (context != null && item.table == "DbBookWeb_table") ch.opumlabs.opumbrowser.sync.BookmarkSyncStore.forgetStates(context)
            }
            insert(item.db, item.table, values)
            if (dialog == null) {
                return false
            }
            dialog.dataChanged = true
            if (perRow) {
                dialog.stepProgress()
            }
            return false
        }

        private const val ROW_SEPARATOR = "//|#_line_#|//"
    }
}

internal class PrefName {
    var db: String? = null
    var fileName: String? = null
}
