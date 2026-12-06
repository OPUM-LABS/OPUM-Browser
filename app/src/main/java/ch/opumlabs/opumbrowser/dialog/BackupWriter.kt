package ch.opumlabs.opumbrowser.dialog

import android.content.Context
import ch.opumlabs.opumbrowser.db.book.DbBookAddr
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave.Companion.compactCopy
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave.Companion.copyBackImage
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave.Companion.copyHashed
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave.Companion.dbNames
import ch.opumlabs.opumbrowser.dialog.DialogBackupSave.Companion.secretTables
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.BackupCrypto
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.pref.PrefBookSync
import ch.opumlabs.opumbrowser.readlater.DbReadLater
import ch.opumlabs.opumbrowser.sync.BookmarkSyncStore
import ch.opumlabs.opumbrowser.watch.DbPageWatch
import net.lingala.zip4j.core.ZipFile
import net.lingala.zip4j.model.ZipParameters
import java.io.File

/** What goes into a backup (the save dialog's boxes; an automatic backup takes [ALL]). */
class BackupParts(
    val setting: Boolean,
    val quick: Boolean,
    val bookmark: Boolean,
    val history: Boolean,
    val tabs: Boolean,
    val password: Boolean,
    val address: Boolean,
    val readLater: Boolean,
    val pageWatch: Boolean,
    val highlight: Boolean,
    /** SSH servers, keys and known server keys (ssh/DbSsh, 2026-12-06). */
    val ssh: Boolean = false,
) {
    fun any(): Boolean = setting || quick || bookmark || history || tabs || password || address || readLater || pageWatch || highlight || ssh

    /** The boxes other than settings (each one can be "nothing to save"). */
    fun dataCount(): Int = listOf(quick, bookmark, history, tabs, password, address, readLater, pageWatch, highlight, ssh).count { it }

    /** The progress steps of a backup with these parts. */
    fun steps(): Int {
        var steps = if (setting) 18 else 0
        if (quick) steps++
        if (bookmark) steps++
        if (history) steps++
        if (tabs) steps += 3
        if (history || tabs) steps++
        if (password) steps++
        if (address) steps++
        if (readLater) steps++
        if (pageWatch) steps++
        if (highlight) steps++
        if (ssh) steps++
        return steps + 5
    }

    companion object {
        val ALL = BackupParts(
            setting = true, quick = true, bookmark = true, history = true, tabs = true, password = true, address = true,
            readLater = true, pageWatch = true, highlight = true, ssh = true,
        )
    }
}

/**
 * Writes one backup file (2026-12-04, taken out of the save dialog so the automatic backup can use it too): copies the
 * chosen databases and preference files into a temp folder, zips them, encrypts the zip with [password]
 * ([BackupCrypto]) and writes it as [write]'s name into a folder (a storage volume or a picked folder's address, see
 * [MainUri.createUri]). [cancelled] is asked between the steps, [step] is called after each one. Blocking: call it off
 * the main thread.
 */
class BackupWriter(
    private val context: Context,
    private val parts: BackupParts,
    private val password: CharArray,
    private val cancelled: () -> Boolean = { false },
    private val step: () -> Unit = {},
) {
    /** Boxes that had nothing to save (no database yet). */
    var missing: Int = 0
        private set

    /** The address of the written file, or null. */
    var written: String? = null
        private set

    /** Saves the backup into [folder] as [name]; true when it was written. */
    fun write(folder: String?, name: String): Boolean {
        if (folder.isNullOrEmpty()) return false
        val dir = FileNames.newCacheFilePath(context)
        if (dir.isNullOrEmpty()) return false
        val tempDir = File(dir)
        FileNames.deleteRecursive(tempDir)
        if (!tempDir.mkdirs()) return false
        var zipPath: String? = null
        var saved = false
        try {
            saved = collectAndWrite(dir, folder, name) { zipPath = it }
        } catch (e: Throwable) {
            AppLog.skipped("BackupWriter.write", e)
        }
        FileNames.deleteRecursive(tempDir)
        zipPath?.let { File(it).delete() }
        step()
        return saved
    }

    private fun collectAndWrite(dir: String, folder: String, name: String, zipAt: (String) -> Unit): Boolean {
        val list = ArrayList<File>()
        if (parts.setting) {
            for (index in 0..17) {
                exportDb(context, dir, dbNames[index])?.let { list.add(it) }
                if (cancelled()) return false
                step()
            }
        }
        if (parts.quick && !addCounted(dir, "DbBookQuick.db", list)) return false
        if (parts.bookmark && !addCounted(dir, "DbBookWeb.db", list)) return false
        var withIcons = false
        if (parts.history) {
            val file = exportDb(context, dir, "DbBookHistory.db")
            if (file != null) {
                list.add(file)
                withIcons = true
            } else {
                missing++
            }
            if (cancelled()) return false
            step()
        }
        if (parts.tabs) {
            val file = exportDb(context, dir, "DbBookTab3.db")
            if (file != null) {
                list.add(file)
                withIcons = true
            } else {
                missing++
            }
            if (cancelled()) return false
            step()
            if (file != null) {
                exportDb(context, dir, "DbTabState.db")?.let { list.add(it) }
                if (cancelled()) return false
                step()
            }
        }
        if (withIcons) {
            exportDb(context, dir, "DbBookIcon.db")?.let { list.add(it) }
            if (cancelled()) return false
            step()
        }
        if (parts.password && !addCounted(dir, "DbBookPass.db", list)) return false
        if (parts.address && !addCounted(dir, DbBookAddr.NAME, list)) return false
        if (parts.readLater && !addCounted(dir, DbReadLater.NAME, list)) return false
        if (parts.pageWatch && !addCounted(dir, DbPageWatch.NAME, list)) return false
        if (parts.highlight && !addCounted(dir, ch.opumlabs.opumbrowser.highlight.DbHighlight.NAME, list)) return false
        if (parts.ssh && !addCounted(dir, ch.opumlabs.opumbrowser.ssh.DbSsh.NAME, list)) return false
        if (list.isEmpty()) return false
        // the settings files only with "Settings" (2026-11-25: they were always saved); the workspace list always,
        // it belongs to the data (which rows are which workspace's)
        val prefDir = File(context.filesDir, ".pref")
        val prefs = if (prefDir.isDirectory) prefDir.listFiles() else null
        if (prefs != null) {
            for (pref in prefs) {
                val prefName = pref.name
                if (prefName.isNullOrEmpty()) continue
                if (!parts.setting && prefName != "PrefSpace") continue
                if (prefName !in secretTables) continue
                var copy: File? = copyHashed(pref, dir, prefName)
                // the sync passwords go into the backup opened, so it restores on any phone (see PassCrypt)
                if (copy != null && prefName == PrefBookSync.NAME) {
                    try { BookmarkSyncStore.openAllIn(copy) } catch (_: Exception) { copy.delete(); copy = null }
                }
                if (copy != null) list.add(copy)
                if (cancelled()) return false
            }
        }
        step()
        // the start page's background pictures are settings too
        if (parts.setting) {
            for (secret in booleanArrayOf(false, true)) {
                for (withName in booleanArrayOf(false, true)) {
                    copyBackImage(context, dir, secret, withName)?.let { list.add(it) }
                    if (cancelled()) return false
                }
            }
        }
        step()
        val zipPath = dir + "2"
        zipAt(zipPath)
        File(zipPath).delete()
        if (!zipFiles(list, zipPath)) return false
        val outPath = zipPath + "e"
        try {
            if (!BackupCrypto.encrypt(zipPath, outPath, password)) return false
            step()
            val item = MainUri.createUri(context, folder, null, name) ?: return false
            val saved = MainUri.moveUri(context, outPath, item.uriString, false, true)
            if (saved) written = item.uriString
            step()
            return saved
        } catch (_: Exception) {
            return false
        } finally {
            File(outPath).delete()
        }
    }

    /** Adds one database copy (counting a missing one); false when cancelled. */
    private fun addCounted(dir: String, db: String, list: ArrayList<File>): Boolean {
        val file = exportDb(context, dir, db)
        if (file != null) list.add(file) else missing++
        if (cancelled()) return false
        step()
        return true
    }

    companion object {
        /** A compact copy of database [name] in [dir] (saved passwords and addresses opened, see PassCrypt), or null. */
        fun exportDb(context: Context, dir: String, name: String?): File? {
            if (name.isNullOrEmpty()) return null
            val dbFile = context.getDatabasePath(name)
            if (dbFile == null || !dbFile.exists()) return null
            val copy = compactCopy(dbFile, dir) ?: copyHashed(dbFile, dir, dbFile.name) ?: return null
            // saved passwords and addresses go into the backup opened, so it restores on any phone (see PassCrypt)
            try {
                if (name == "DbBookPass.db") DbBookPass.openAllIn(copy)
                if (name == DbBookAddr.NAME) DbBookAddr.openAllIn(copy)
                // SSH passwords, private keys and passphrases likewise (ssh/DbSsh)
                if (name == ch.opumlabs.opumbrowser.ssh.DbSsh.NAME) ch.opumlabs.opumbrowser.ssh.DbSsh.openAllIn(copy)
            } catch (_: Exception) {
                copy.delete()
                return null
            }
            return copy
        }

        private fun zipFiles(files: List<File>, zipPath: String): Boolean {
            if (files.isEmpty()) return false
            return try {
                val zipFile = ZipFile(zipPath)
                zipFile.setFileNameCharset(MainConst.defaultCharset)
                val parameters = ZipParameters()
                parameters.compressionMethod = 8
                parameters.compressionLevel = 9
                // the archive is encrypted as a whole afterwards with the user's password (BackupCrypto)
                parameters.isEncryptFiles = false
                zipFile.addFiles(ArrayList(files), parameters)
                zipFile.progressMonitor.result != 2
            } catch (e: Exception) {
                AppLog.skipped("BackupWriter.zipFiles", e)
                false
            }
        }
    }
}
