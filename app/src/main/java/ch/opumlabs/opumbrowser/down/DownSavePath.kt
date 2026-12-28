package ch.opumlabs.opumbrowser.down

import android.content.Context
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

object DownSavePath {
    /**
     * Downloads one range part of a plain HTTP download into `<temp>/<part>v`, renaming it to
     * "...vf" when complete. Progress goes to `item.p`; on errors [.b] schedules a retry.
     *
     * @param part    part index, `digits` its zero-padded width
     * @param wait    number of "server busy" retries so far
     * @param retries number of other failed attempts so far
     * @param resumed true for retries (the bytes already on disk were counted on the first attempt)
     */
    @JvmStatic
    fun savePathPart(
        context: Context?,
        item: DownItem?,
        url: String?,
        part: Int,
        digits: Int,
        wait: Int,
        retries: Int,
        resumed: Boolean,
        listener: DownSaveListener,
        run: Int,
    ) {
        if (item == null || item.run != run) {
            return
        }
        if (url.isNullOrEmpty() || item.path.isNullOrEmpty()) {
            if (item.status == DownStatus.RUNNING) {
                listener.onStarted(item)
            }
            return
        }
        val start: Long
        val length: Long
        if (item.partCount == 1) {
            start = 0
            length = item.videoLength
        } else {
            start = part * item.partSize
            length = if (part == item.partCount - 1) item.videoLength - start else item.partSize
        }
        val path = MainDownSvc.segmentName(part, digits, item.segmentDir)
        val attempt =
            transfer(context, item, url, path, start, length, item.partCount == 1, wait, resumed, listener, run)
        if (attempt == null || item.run != run) {
            return
        }
        if (attempt.startOver) {
            listener.onStartOver(item, run)
            return
        }
        if (attempt.noConnection) {
            if (item.status == DownStatus.RUNNING) {
                fetchPathPart(context, item, url, part, digits, 0, retries, null, false, listener, 0, run)
            }
            return
        }
        if (item.status != DownStatus.RUNNING) {
            return
        }
        if (attempt.permanent) {
            // 403 / 404 / 410 …, or a server that ignores ranges for a split download: retrying cannot help
            listener.onStarted(item)
            return
        }
        if (attempt.retry) {
            fetchPathPart(
                context,
                item,
                url,
                part,
                digits,
                attempt.wait,
                if (attempt.progressed && !attempt.cutAgain) 0 else retries,
                attempt.location,
                attempt.progressed,
                listener,
                attempt.retryAfterMs,
                run,
            )
        } else {
            listener.onFailed(item)
        }
    }

    /**
     * Shared by video parts and the separate audio stream. Returns null when the part was already
     * complete (the listener has been told), otherwise what the caller should do next.
     *
     * @param single whether this is the only stream (a range header is then sent only to resume)
     * @param run    the start of the download this belongs to ([DownItem.run]); a later one ends it
     */
    @JvmStatic
    fun transfer(
        context: Context?, item: DownItem, url: String?, path: String, start: Long, length: Long,
        single: Boolean, wait: Int, resumed: Boolean, listener: DownSaveListener, run: Int
    ): Attempt? {
        fun going() = item.status == DownStatus.RUNNING && item.run == run
        /** A plain file (not the streams of a video): its versions and checksums are looked after. */
        val plain = item.urlType == 0
        val donePath = path + "f"
        val done = File(donePath).length()
        if (done > 0) {
            countExisting(item, done, resumed)
            if (item.status == DownStatus.RUNNING) {
                listener.onFailed(item)
            }
            return null
        }
        val have = FileNames.fileSizeOf(context, path)
        countExisting(item, have, resumed)
        if (length > 0 && have >= length) {
            File(path).renameTo(File(donePath))
            if (item.status == DownStatus.RUNNING) {
                listener.onFailed(item)
            }
            return null
        }
        val result = Attempt()
        // timeouts (they were none at all: a stalled server held the download, and its worker thread, forever)
        val conn = StreamUtil.openHttpConnection(CONNECT_TIMEOUT, READ_TIMEOUT, context, url, item.referer, false)
        if (conn == null) {
            result.noConnection = true
            return result
        }
        result.retry = true
        var `in`: InputStream? = null
        var out: OutputStream? = null
        var finished = false
        var doneBytes = have
        try {
            val rangeSent = !single || have > 0
            if (rangeSent) {
                val range = StringBuilder("bytes=").append(start + have).append("-")
                if (length > 0) {
                    range.append(start + length - 1)
                }
                conn.setRequestProperty("Accept-Ranges", "bytes")
                conn.setRequestProperty("Range", range.toString())
            }
            conn.doInput = true
            conn.connect()
            val status = conn.responseCode
            val code = StreamUtil.retryKind(status)
            if (rangeSent && status == 200) {
                // The server ignored the range and sends the whole file (2026-11-20: this used to be written into
                // every part, giving a broken file ~10× too large). A resumed single download starts over; a split
                // download cannot continue.
                if (single) {
                    countExisting(item, -doneBytes, false)
                    doneBytes = 0
                } else if (plain) {
                    result.startOver = true // with one connection
                    result.retry = false
                } else {
                    item.rangeIgnored = true
                    result.permanent = true
                    result.retry = false
                }
            }
            if (result.permanent || result.startOver) {
                // handled below (nothing is read)
            } else if (rangeSent && status == 416 && ContentRange.sizeOnly(conn.getHeaderField("Content-Range")) == start + doneBytes && doneBytes > 0) {
                // nothing is left to send: the file was complete, only its size had not been known
                finished = going()
                result.retry = false
            } else if (rangeSent && status == 416 && plain && doneBytes > 0) {
                result.startOver = true // the file is shorter than what is here: another version
                result.retry = false
            } else if (status in PERMANENT) {
                item.httpStatus = status
                result.permanent = true
                result.retry = false
            } else if (code == 1) {
                // Server busy / temporarily unavailable: retry later with a longer delay (or when it says).
                result.wait = wait + 1
                result.retryAfterMs = retryAfterMs(conn.getHeaderField("Retry-After"))
                // 429: the list says the site is limiting downloads while it waits
                if (status == 429) {
                    item.httpStatus = 429
                    listener.onFinished(item)
                }
            } else if (code == 2) {
                val location = conn.getHeaderField("Location")
                if (URLUtil.isNetworkUrl(location) && location != url) {
                    result.location = location
                }
            } else if (rangeSent && status == 206 && !rangeFits(conn, start + doneBytes)) {
                // other bytes than asked for: written here they would break the file
                if (plain) {
                    result.startOver = true
                } else if (single) {
                    countExisting(item, -doneBytes, false)
                    File(path).delete()
                    result.location = url
                } else {
                    item.rangeIgnored = true
                    result.permanent = true
                }
                result.retry = !result.startOver && !result.permanent
            } else if (plain && !sameVersion(context, item, conn, status)) {
                // the file changed on the server since the first byte: old and new pieces must not be joined
                result.startOver = true
                result.retry = false
            } else if (going()) {
                `in` = conn.inputStream
                // a file the server says is empty: kept as an empty download, not retried over https
                item.emptyAnswer = status == 200 && conn.getHeaderField("Content-Length") == "0"
                if (item.httpStatus == 429) item.httpStatus = 0 // data flows again
                out = StreamUtil.openOutput(context, path, doneBytes > 0)
                // 64 KB reads (was 1 KB: many more system calls at high speed)
                val buf = ByteArray(BUFFER_SIZE)
                val announced = conn.contentLengthLong
                var received = 0L
                var cut = false
                try {
                    while (going()) {
                        val read = `in`.read(buf, 0, buf.size)
                        if (read == -1) break
                        if (!going()) break // paused or started again while waiting for data
                        addBytes(item, read)
                        (out ?: throw java.io.IOException("no output stream")).write(buf, 0, read)
                        received += read
                        doneBytes += read
                        result.progressed = true
                        val now = System.currentTimeMillis()
                        if (item.lastTime == 0L || now - item.lastTime > 800) {
                            item.lastTime = now
                            if (item.status == DownStatus.RUNNING) {
                                listener.onFinished(item)
                            }
                        }
                    }
                } catch (_: EOFException) {
                    // the connection broke off in an answer without a length: complete only if the size is known and fits
                    cut = length <= 0 || doneBytes != length
                }
                if ((announced >= 0 && received < announced) || (!single && doneBytes < length)) cut = true
                finished = going() && !cut
                result.retry = cut
                // a server that always breaks off at the same place is not asked forever
                result.cutAgain = cut && doneBytes <= have
            }
        } catch (_: Exception) {
            result.retry = true
        }
        if (out != null) {
            try {
                out.close()
            } catch (_: Exception) {
            }
        }
        if (`in` != null) {
            try {
                `in`.close()
            } catch (_: Exception) {
            }
        }
        conn.disconnect()
        if (finished && item.run == run) {
            File(path).renameTo(File(donePath))
        }
        return result
    }

    /** The partial answer starts where it was asked to (a server that does not say so is believed). */
    private fun rangeFits(conn: java.net.HttpURLConnection, from: Long): Boolean {
        val range = ContentRange.parse(conn.getHeaderField("Content-Range")) ?: return true
        return range.start == from
    }

    /**
     * Compares the version and size of the file with the first answer's and notes the server's checksums. A whole file
     * sent anew (200) starts from its first byte, so it is the version from here on. False: another version.
     */
    private fun sameVersion(context: Context?, item: DownItem, conn: java.net.HttpURLConnection, status: Int): Boolean {
        val whole = status == 200
        if (whole) {
            item.check.restart()
            val size = conn.contentLengthLong
            if (size > 0 && size != item.videoLength) {
                item.videoLength = size
                item.readSize = size
                DbBookDown.setSize(context, item.id, size, 0)
            } else if (size < 0) {
                item.videoLength = 0
            }
        } else if (status == 206) {
            val total = ContentRange.parse(conn.getHeaderField("Content-Range"))?.total ?: -1L
            if (total > 0 && item.videoLength > 0 && total != item.videoLength) return false
        } else {
            return true
        }
        val same = item.check.accept(ServerMark.of(conn)) { DbBookDown.setCheck(context, item.id, item.check.encode()) }
        if (same) item.check.add(ChecksumText.fromHeaders(whole) { conn.getHeaderField(it) })
        return same
    }

    /** Counts bytes already on disk once (on the first attempt) and keeps totals consistent.  */
    private fun countExisting(item: DownItem, bytes: Long, resumed: Boolean) {
        if (!resumed) {
            item.totalSize += bytes
        }
        if (item.readSize != 0L && item.readSize < item.totalSize) {
            item.readSize = item.totalSize
        }
        if (item.totalSize > item.lastSize) {
            item.lastSize = 0
        }
    }

    private fun addBytes(item: DownItem, bytes: Int) {
        item.totalSize += bytes.toLong()
        if (item.readSize != 0L && item.readSize < item.totalSize) {
            item.readSize = item.totalSize
        }
        // the shown progress is smoothed while catching up after a resume.
        if (item.lastSize > 0) {
            item.lastSize += (bytes / 10).toLong()
            if (item.totalSize > item.lastSize) {
                item.lastSize = 0
            } else if (item.lastSize > item.readSize) {
                item.lastSize = item.readSize
            }
        }
    }

    /**
     * Schedules the next attempt of a part:
     *
     *  * server busy (`wait > 0`): after its Retry-After or 10 / 20 / 40 / 60 s, pausing after [MAX_BUSY_TRIES] tries;
     *  * redirected (`location`): immediately at the new url;
     *  * first failure without progress while a referer is set: immediately without it;
     *  * otherwise after 2, 4, 8 … 60 s ([retryDelay]), failing after [ZoneSettings.retryDown.value] retries.
     *  Permanent answers (403, 404, …) fail at once (see [Attempt.permanent]).
     *
     */
    @JvmStatic
    fun fetchPathPart(
        context: Context?,
        item: DownItem?,
        url: String?,
        part: Int,
        digits: Int,
        wait: Int,
        retries: Int,
        location: String?,
        progressed: Boolean,
        listener: DownSaveListener,
        retryAfterMs: Long,
        run: Int,
    ) {
        var retries = retries
        if (item == null || item.run != run) {
            return
        }
        val delay: Long
        var next = url
        if (wait > 0) {
            if (wait >= MAX_BUSY_TRIES) {
                listener.onPaused(item)
                return
            }
            delay = busyDelay(wait, retryAfterMs)
        } else if (!location.isNullOrEmpty()) {
            delay = 0
            next = location
        } else if (!progressed && !item.referer.isNullOrEmpty()) {
            item.referer = null
            delay = 0
        } else if (retries >= ZoneSettings.retryDown.value) {
            listener.onStarted(item)
            return
        } else {
            retries++
            delay = retryDelay(retries)
        }
        try {
            if (delay == 0L) {
                DownPool.execute(SaveStep(part, digits, wait, retries, context, item, listener, next, run))
                return
            }
            val handler = listener.uiHandler()
            if (handler == null) {
                listener.onStarted(item)
                return
            }
            handler.postDelayed(
                StartedTask(
                    part,
                    digits,
                    wait,
                    retries,
                    context,
                    item,
                    listener,
                    next,
                    run
                ), delay
            )
        } catch (_: OutOfMemoryError) {
            item.outOfMemory = true
            listener.onStarted(item)
        }
    }

    internal class StartedTask(val part: Int,
                               val digits: Int,
                               val wait: Int,
                               val retries: Int,
                               val context: Context?,
                               val downItem: DownItem?,
                               val downSaveListener: DownSaveListener,
                               val sub: String?,
                               val run: Int
    ) : Runnable {
        override fun run() {
            val context = this.context
            val sub = this.sub
            val part = this.part
            val digits = this.digits
            val wait = this.wait
            val retries = this.retries
            val downSaveListener = this.downSaveListener
            val downItem = this.downItem ?: return
            try {
                DownPool.execute(SaveStep(part, digits, wait, retries, context, downItem, downSaveListener, sub, run))
            } catch (_: OutOfMemoryError) {
                downItem.outOfMemory = true
                downSaveListener.onStarted(downItem)
            }
        }
    }

    internal class SaveStep(val part: Int,
                            val digits: Int,
                            val wait: Int,
                            val retries: Int,
                            val context: Context?,
                            val downItem: DownItem,
                            val downSaveListener: DownSaveListener,
                            val sub: String?,
                            val run: Int
    ) : Runnable {
        override fun run() {
            val downSaveListener = this.downSaveListener
            val downItem = this.downItem
            if (downItem.status != DownStatus.RUNNING) {
                return
            }
            try {
                savePathPart(context, downItem, sub, part, digits, wait, retries, true, downSaveListener, run)
            } catch (_: OutOfMemoryError) {
                downItem.outOfMemory = true
                downSaveListener.onStarted(downItem)
            }
        }
    }

    /** Outcome of one [.transfer] attempt.  */
    class Attempt {
        var noConnection: Boolean = false
        var retry: Boolean = false
        var wait: Int = 0
        var location: String? = null
        var progressed: Boolean = false
        /** Retrying cannot help (403, 404, 410, …, or a split download whose server ignores ranges). */
        var permanent: Boolean = false
        /** The server's Retry-After, in ms (0 = none). */
        var retryAfterMs: Long = 0
        /** The server has another version of the file by now, or sends other parts than asked: all from the start. */
        var startOver: Boolean = false
        /** Broken off without getting further than the attempt before. */
        var cutAgain: Boolean = false
    }

    // ---- 2026-11-20: timeouts, buffer, retry policy -------------------------------------------------------------

    const val CONNECT_TIMEOUT = 15_000
    const val READ_TIMEOUT = 60_000
    const val BUFFER_SIZE = 64 * 1024

    /** Answers that will not change on a retry. */
    val PERMANENT = setOf(400, 401, 403, 404, 405, 410, 411, 412, 414, 416, 451)

    /** "Server busy" attempts before the download is paused (with the backoff below, about an hour). */
    const val MAX_BUSY_TRIES = 60

    /** Delay before retry number [retries] (1, 2, …) after a failure: 2, 4, 8 … s up to 60 s, plus up to 1 s jitter. */
    @JvmStatic
    fun retryDelay(retries: Int): Long {
        val base = 2000L shl (retries - 1).coerceIn(0, 5)
        return minOf(base, 60_000L) + (Math.random() * 1000).toLong()
    }

    /** Delay after "server busy" number [wait]: the server's Retry-After (≤ 5 min), else 10, 20, 40, 60, 60 … s. */
    @JvmStatic
    fun busyDelay(wait: Int, retryAfterMs: Long): Long {
        if (retryAfterMs > 0) return minOf(retryAfterMs, 300_000L)
        return minOf(10_000L shl (wait - 1).coerceIn(0, 3), 60_000L) + (Math.random() * 1000).toLong()
    }

    /** Retry-After as seconds or an HTTP date, in ms (0 when missing or unreadable). */
    @JvmStatic
    fun retryAfterMs(value: String?): Long {
        val v = value?.trim() ?: return 0
        v.toLongOrNull()?.let { return (it * 1000).coerceAtLeast(0) }
        return try {
            val date = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US).parse(v)
            ((date?.time ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0)
        } catch (_: Exception) { 0 }
    }
}
