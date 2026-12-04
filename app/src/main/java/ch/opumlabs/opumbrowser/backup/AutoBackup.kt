package ch.opumlabs.opumbrowser.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.dialog.BackupParts
import ch.opumlabs.opumbrowser.dialog.BackupWriter
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.ui.settings.BackupSettingsActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Automatic backups (owner, 2026-12-04): a full backup (everything the save dialog can hold) daily or weekly into a
 * folder picked once, with a password given once; the last [keep] files stay, older ones are deleted. Runs in
 * [AutoBackupJob]. The choices live in their own preferences file, not in the `.pref` folder, so they are not part of
 * a backup themselves: the folder access and the sealed password ([PassCrypt]) only work on this phone.
 * Every call touches files: call them off the main thread, except [version].
 */
object AutoBackup {
    const val JOB = 0x0B70
    private const val PREFS = "AutoBackup"
    private const val CHANNEL = "AutoBackup"
    private const val NOTE_ID = 0x0B71
    /** Automatic backup files start with this, so only they are counted and deleted. */
    const val PREFIX = "OPUM_auto_"

    val DAYS = intArrayOf(1, 7)
    val KEEPS = intArrayOf(3, 5, 10)

    const val OK = 0
    /** The folder is gone or the app may no longer write there. */
    const val ERROR_FOLDER = 1
    /** The password could not be opened (the phone's key is gone). */
    const val ERROR_PASSWORD = 2
    const val ERROR_FAILED = 3

    /** Goes up on every change (Compose state for the settings page). */
    var version by mutableIntStateOf(0)
        private set

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** What the settings page shows. */
    class State(
        val on: Boolean, val tree: String?, val days: Int, val keep: Int, val hasPassword: Boolean,
        val last: Long, val lastTry: Long, val error: Int,
    )

    fun state(context: Context): State {
        val p = prefs(context)
        return State(
            on = p.getBoolean("on", false), tree = p.getString("tree", null),
            days = p.getInt("days", 7).takeIf { it in DAYS } ?: 7, keep = p.getInt("keep", 5).takeIf { it in KEEPS } ?: 5,
            hasPassword = !p.getString("pass", null).isNullOrEmpty(),
            last = p.getLong("last", 0L), lastTry = p.getLong("lastTry", 0L), error = p.getInt("error", OK),
        )
    }

    private fun edit(context: Context, block: SharedPreferences.Editor.() -> Unit) {
        prefs(context).edit().apply(block).apply()
        main.post { version++ }
    }

    /**
     * Turns it on with [tree] (a picked folder's tree address, access kept) and [password]; without any backup yet, the
     * first one is written right away. Blocking.
     */
    fun start(context: Context, tree: String, password: String, days: Int, keep: Int) {
        val sealed = try { PassCrypt.seal(password) } catch (e: Exception) { AppLog.skipped("AutoBackup.start", e); null } ?: return
        edit(context) {
            putBoolean("on", true); putString("tree", tree); putString("pass", sealed)
            putInt("days", days); putInt("keep", keep); putInt("error", OK)
        }
        schedule(context)
        if (state(context).last <= 0L) run(context)
    }

    fun stop(context: Context) {
        edit(context) { putBoolean("on", false); remove("pass") }
        schedule(context)
    }

    fun setDays(context: Context, days: Int) {
        edit(context) { putInt("days", days) }
        schedule(context)
    }

    fun setKeep(context: Context, keep: Int) = edit(context) { putInt("keep", keep) }

    /** Another folder (access kept); the password stays. */
    fun setTree(context: Context, tree: String) = edit(context) { putString("tree", tree); putInt("error", OK) }

    /** The periodic job while it is on (every [State.days] days). */
    fun schedule(context: Context) {
        val app = context.applicationContext
        Background.run(app) {
            try {
                val scheduler = app.getSystemService(JobScheduler::class.java) ?: return@run
                val s = state(app)
                if (!s.on) {
                    scheduler.cancel(JOB)
                    return@run
                }
                val period = s.days * 24L * 60 * 60_000L
                val pending = scheduler.getPendingJob(JOB)
                if (pending == null || pending.intervalMillis != period) {
                    scheduler.schedule(
                        JobInfo.Builder(JOB, ComponentName(app, AutoBackupJob::class.java))
                            .setPeriodic(period)
                            .setRequiresBatteryNotLow(true)
                            .setPersisted(true)
                            .build(),
                    )
                }
            } catch (e: Exception) {
                AppLog.skipped("AutoBackup.schedule", e)
            }
        }
    }

    /** One backup now (the job, or "Back up now"); [OK] or an error. Blocking. */
    @Synchronized
    fun run(context: Context, cancelled: () -> Boolean = { false }): Int {
        val app = context.applicationContext
        val s = state(app)
        val tree = s.tree
        if (!s.on || tree.isNullOrEmpty()) return ERROR_FAILED
        val password = PassCrypt.open(prefs(app).getString("pass", null))
        val result = when {
            password.isNullOrEmpty() -> ERROR_PASSWORD
            !writable(app, tree) -> ERROR_FOLDER
            else -> {
                val name = PREFIX + SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date()) + ".dat"
                val secret = password.toCharArray()
                val writer = BackupWriter(app, BackupParts.ALL, secret, cancelled = cancelled)
                val ok = try { writer.write(MainUri.treeDocUri(Uri.parse(tree)), name) } finally { secret.fill(' ') }
                if (ok) {
                    prune(app, tree, s.keep)
                    OK
                } else if (cancelled()) {
                    return s.error
                } else {
                    ERROR_FAILED
                }
            }
        }
        val now = System.currentTimeMillis()
        edit(app) {
            putLong("lastTry", now); putInt("error", result)
            if (result == OK) putLong("last", now)
        }
        if (result == OK) cancelNote(app) else notifyFailed(app, result)
        return result
    }

    private fun writable(context: Context, tree: String): Boolean = try {
        DocumentFile.fromTreeUri(context, Uri.parse(tree))?.let { it.exists() && it.canWrite() } == true
    } catch (_: Exception) {
        false
    }

    /** Deletes the oldest automatic backups beyond [keep] (only files named [PREFIX]…`.dat`). */
    private fun prune(context: Context, tree: String, keep: Int) {
        try {
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(tree)) ?: return
            val files = folder.listFiles().filter { f ->
                val n = f.name
                f.isFile && n != null && n.startsWith(PREFIX) && n.endsWith(".dat")
            }
            files.sortedWith(compareByDescending<DocumentFile> { it.name }).drop(keep).forEach { it.delete() }
        } catch (e: Exception) {
            AppLog.skipped("AutoBackup.prune", e)
        }
    }

    /** How many automatic backups the folder holds (for the settings page). */
    fun count(context: Context): Int = try {
        val tree = state(context).tree
        if (tree.isNullOrEmpty()) 0 else DocumentFile.fromTreeUri(context, Uri.parse(tree))?.listFiles()
            ?.count { f -> f.name?.let { it.startsWith(PREFIX) && it.endsWith(".dat") } == true } ?: 0
    } catch (_: Exception) {
        0
    }

    /** The words for an error. */
    fun errorText(error: Int): Int = when (error) {
        ERROR_FOLDER -> R.string.auto_backup_err_folder
        ERROR_PASSWORD -> R.string.auto_backup_err_password
        else -> R.string.auto_backup_err_failed
    }

    /** A failed backup tells it (it should not fail unseen); a tap opens the backup settings. */
    private fun notifyFailed(context: Context, error: Int) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.auto_backup), NotificationManager.IMPORTANCE_DEFAULT)
            )
            val open = PendingIntent.getActivity(
                context, NOTE_ID, Intent(context, BackupSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val text = context.getString(errorText(error))
            manager.notify(
                NOTE_ID,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.outline_file_save_black_24)
                    .setContentTitle(context.getString(R.string.auto_backup_failed))
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setCategory(NotificationCompat.CATEGORY_ERROR)
                    .setAutoCancel(true)
                    .setContentIntent(open)
                    .build(),
            )
        } catch (e: Exception) {
            AppLog.skipped("AutoBackup.notifyFailed", e)
        }
    }

    private fun cancelNote(context: Context) {
        try {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTE_ID)
        } catch (_: Exception) {
        }
    }
}
