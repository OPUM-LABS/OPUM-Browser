package ch.opumlabs.opumbrowser.watch

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.pref.store.Workspaces

/**
 * Watch pages for changes (owner, 2026-12-04): pages checked in the background every hour, 6 hours or day; a change
 * shows a notification. The checks run in [PageWatchJob] ([schedule]); [PageWatchCheck] does one page. All calls here
 * touch the database: call them off the main thread. Changes bump [version] (Compose state).
 */
object PageWatch {
    private const val T = DbPageWatch.TABLE
    private const val COLUMNS =
        "_id, _url, _title, _selector, _interval, _scripts, _cookies, _wifi, _paused, _checked, _changed, _unseen, _summary, _error, _added, _secret, _number, _target"

    const val JOB_PERIODIC = 0x0B60
    const val JOB_SOON = 0x0B61
    /** The browser's request code for the notification permission. */
    const val NOTIFY_REQUEST = 0x0B62

    /** Goes up on every change; the tile and the list read it to redraw. */
    var version by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    internal fun changed() {
        main.post { version++ }
    }

    private fun db(context: Context): android.database.sqlite.SQLiteDatabase = DbPageWatch.get(context).writableDatabase

    /** What the checker needs beyond [PageWatchItem]: the workspace, the last text and server answers, the text before. */
    class State(
        val secret: String, val hash: String?, val text: String?, val etag: String?, val modified: String?, val prev: String? = null,
    )

    /** Watches [url] in the workspace in use, or changes how it is watched. The entry's id, or -1. Checks it soon after. */
    fun save(
        context: Context, url: String, title: String?, selector: String?, interval: Int, scripts: Boolean, cookies: Boolean, wifiOnly: Boolean,
        number: Boolean = false, target: Double? = null,
    ): Long = try {
        val secret = Workspaces.sharedKey()
        val db = db(context)
        val old = db.rawQuery("SELECT _id, _selector FROM $T WHERE _secret=? AND _url=?", arrayOf(secret, url)).use {
            if (it.moveToFirst()) it.getLong(0) to it.getString(1) else null
        }
        val values = ContentValues()
        values.put("_title", title?.trim()?.takeIf { it.isNotEmpty() } ?: PageWatchText.site(url))
        values.put("_selector", selector?.takeIf { it.isNotBlank() })
        values.put("_interval", interval)
        values.put("_scripts", if (scripts) 1 else 0)
        values.put("_cookies", if (cookies || scripts) 1 else 0)
        values.put("_wifi", if (wifiOnly) 1 else 0)
        values.put("_paused", 0)
        values.put("_number", if (number) 1 else 0)
        if (number && target != null) values.put("_target", target) else values.putNull("_target")
        val id = if (old != null) {
            // another part: the next check starts again from it, without telling of a change
            if (old.second != selector?.takeIf { it.isNotBlank() }) {
                values.putNull("_hash"); values.putNull("_text"); values.putNull("_etag"); values.putNull("_modified")
                values.putNull("_prev"); values.put("_checked", 0); values.put("_error", 0)
                // the numbers of the old part are not this part's
                db.delete(DbPageWatch.VALUES, "_watch=?", arrayOf(old.first.toString()))
            }
            db.update(T, values, "_id=?", arrayOf(old.first.toString()))
            old.first
        } else {
            values.put("_secret", secret)
            values.put("_url", url)
            values.put("_added", System.currentTimeMillis())
            values.put("_checked", 0)
            values.put("_changed", 0)
            values.put("_unseen", 0)
            values.put("_error", 0)
            db.insert(T, null, values)
        }
        changed()
        schedule(context, soon = true)
        id
    } catch (e: Exception) {
        AppLog.skipped("PageWatch.save", e)
        -1L
    }

    /** The entry for [url] in the workspace in use. */
    fun find(context: Context, url: String?): PageWatchItem? {
        if (url.isNullOrEmpty()) return null
        return query(context, "_secret=? AND _url=?", arrayOf(Workspaces.sharedKey(), url)).firstOrNull()
    }

    fun item(context: Context, id: Long): PageWatchItem? = query(context, "_id=?", arrayOf(id.toString())).firstOrNull()

    /** The workspace in use's watched pages: changed and not looked at first, then the latest changes. */
    fun list(context: Context): List<PageWatchItem> =
        query(context, "_secret=?", arrayOf(Workspaces.sharedKey())).sortedWith(
            compareByDescending<PageWatchItem> { it.unseen }.thenByDescending { it.changed }.thenByDescending { it.added }
        )

    /** Every workspace's pages (for the background checks); with the workspace each belongs to. */
    internal fun all(context: Context): List<PageWatchItem> = query(context, "1=1", emptyArray())

    fun state(context: Context, id: Long): State? = try {
        db(context).rawQuery("SELECT _secret, _hash, _text, _etag, _modified, _prev FROM $T WHERE _id=?", arrayOf(id.toString())).use {
            if (it.moveToFirst()) {
                State(it.getString(0).orEmpty(), it.getString(1), it.getString(2), it.getString(3), it.getString(4), it.getString(5))
            } else {
                null
            }
        }
    } catch (e: Exception) {
        AppLog.skipped("PageWatch.state", e)
        null
    }

    fun remove(context: Context, id: Long) {
        write("remove") {
            db(context).delete(T, "_id=?", arrayOf(id.toString()))
            db(context).delete(DbPageWatch.VALUES, "_watch=?", arrayOf(id.toString()))
        }
        schedule(context)
    }

    fun setPaused(context: Context, id: Long, paused: Boolean) {
        write("setPaused") {
            val values = ContentValues()
            values.put("_paused", if (paused) 1 else 0)
            db(context).update(T, values, "_id=?", arrayOf(id.toString()))
        }
        schedule(context)
    }

    /** The change of [id] was looked at. */
    fun seen(context: Context, id: Long) = write("seen") {
        val values = ContentValues()
        values.put("_unseen", 0)
        db(context).update(T, values, "_id=? AND _unseen=1", arrayOf(id.toString()))
        PageWatchNotify.cancel(context, id)
    }

    /**
     * The result of one check ([PageWatchCheck]). [text] / [hash] null: unchanged or failed; [summary] non-null: it
     * changed, from [prev] (kept for "What changed"); [tell]: the change counts as new (a tracked number above its
     * target is kept, not told).
     */
    internal fun record(
        context: Context, id: Long, error: Int, hash: String?, text: String?, etag: String?, modified: String?, summary: String?,
        prev: String? = null, tell: Boolean = true,
    ) = write("record") {
        val values = ContentValues()
        val now = System.currentTimeMillis()
        values.put("_checked", now)
        values.put("_error", error)
        if (hash != null) values.put("_hash", hash)
        if (text != null) values.put("_text", text)
        if (error == 0) {
            values.put("_etag", etag)
            values.put("_modified", modified)
        }
        if (summary != null) {
            values.put("_changed", now)
            if (tell) values.put("_unseen", 1)
            values.put("_summary", summary)
            if (prev != null) values.put("_prev", prev)
        }
        db(context).update(T, values, "_id=?", arrayOf(id.toString()))
    }

    /** Keeps the tracked number of [id] now (the chart's points). */
    internal fun addValue(context: Context, id: Long, value: Double) = write("addValue") {
        val values = ContentValues()
        values.put("_watch", id)
        values.put("_time", System.currentTimeMillis())
        values.put("_value", value)
        db(context).insert(DbPageWatch.VALUES, null, values)
        // a long-watched price keeps its last 500 points
        db(context).execSQL(
            "DELETE FROM ${DbPageWatch.VALUES} WHERE _watch=? AND _time < (SELECT _time FROM ${DbPageWatch.VALUES} " +
                "WHERE _watch=? ORDER BY _time DESC LIMIT 1 OFFSET 499)",
            arrayOf<Any>(id, id),
        )
    }

    /** The tracked number of [id] over time (time, value), oldest first. */
    fun values(context: Context, id: Long): List<Pair<Long, Double>> = try {
        db(context).rawQuery(
            "SELECT _time, _value FROM ${DbPageWatch.VALUES} WHERE _watch=? ORDER BY _time", arrayOf(id.toString()),
        ).use { c ->
            val out = ArrayList<Pair<Long, Double>>()
            while (c.moveToNext()) out.add(c.getLong(0) to c.getDouble(1))
            out
        }
    } catch (e: Exception) {
        AppLog.skipped("PageWatch.values", e)
        emptyList()
    }

    /** The last kept number of [id], or null. */
    internal fun lastValue(context: Context, id: Long): Double? = try {
        db(context).rawQuery(
            "SELECT _value FROM ${DbPageWatch.VALUES} WHERE _watch=? ORDER BY _time DESC LIMIT 1", arrayOf(id.toString()),
        ).use { if (it.moveToFirst()) it.getDouble(0) else null }
    } catch (_: Exception) {
        null
    }

    private inline fun write(name: String, block: () -> Unit) {
        try {
            block()
            changed()
        } catch (e: Exception) {
            AppLog.skipped("PageWatch.$name", e)
        }
    }

    private fun query(context: Context, where: String, args: Array<String>): List<PageWatchItem> = try {
        db(context).rawQuery("SELECT $COLUMNS FROM $T WHERE $where", args).use { c ->
            val out = ArrayList<PageWatchItem>()
            while (c.moveToNext()) {
                out.add(
                    PageWatchItem(
                        id = c.getLong(0), url = c.getString(1).orEmpty(), title = c.getString(2).orEmpty(), selector = c.getString(3),
                        interval = c.getInt(4).takeIf { it > 0 } ?: PageWatchText.DEFAULT_INTERVAL, scripts = c.getInt(5) != 0,
                        cookies = c.getInt(6) != 0, wifiOnly = c.getInt(7) != 0, paused = c.getInt(8) != 0, checked = c.getLong(9),
                        changed = c.getLong(10), unseen = c.getInt(11) != 0, summary = c.getString(12), error = c.getInt(13),
                        added = c.getLong(14), secret = c.getString(15).orEmpty(), number = c.getInt(16) != 0,
                        target = if (c.isNull(17)) null else c.getDouble(17),
                    )
                )
            }
            out
        }
    } catch (e: Exception) {
        AppLog.skipped("PageWatch.query", e)
        emptyList()
    }

    /**
     * The background job: periodic while any page is watched (as often as the most frequent page, at least hourly),
     * kept over a restart of the phone; [soon]: a check right away too (a page just added or changed).
     */
    fun schedule(context: Context, soon: Boolean = false) {
        val app = context.applicationContext
        Background.run(app) {
            try {
                // numbers of pages that are gone (a deleted workspace takes its rows, not their numbers)
                db(app).execSQL("DELETE FROM ${DbPageWatch.VALUES} WHERE _watch NOT IN (SELECT _id FROM $T)")
                val scheduler = app.getSystemService(JobScheduler::class.java) ?: return@run
                val active = all(app).filter { !it.paused }
                if (active.isEmpty()) {
                    scheduler.cancel(JOB_PERIODIC)
                    scheduler.cancel(JOB_SOON)
                    return@run
                }
                val period = active.minOf { it.interval }.coerceAtLeast(60) * 60_000L
                val service = ComponentName(app, PageWatchJob::class.java)
                val pending = scheduler.getPendingJob(JOB_PERIODIC)
                if (pending == null || pending.service.className != PageWatchJob::class.java.name || pending.intervalMillis != period) {
                    scheduler.schedule(
                        JobInfo.Builder(JOB_PERIODIC, service)
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                            .setPeriodic(period)
                            .setPersisted(true)
                            .build(),
                    )
                }
                if (soon) {
                    scheduler.schedule(
                        JobInfo.Builder(JOB_SOON, service)
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                            .build(),
                    )
                }
            } catch (e: Exception) {
                AppLog.skipped("PageWatch.schedule", e)
            }
        }
    }
}
