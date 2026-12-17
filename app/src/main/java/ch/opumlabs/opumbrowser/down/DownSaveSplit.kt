package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.util.Base64
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.EncItem
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

object DownSaveSplit {
    /**
     * Downloads one stream segment into `<temp>/<index>v` (or `...a` for audio segments),
     * decrypting AES-128 segments on the fly, and renames it to "...f" when complete. Segment byte
     * counts feed the size estimate [.f]. On errors [.g] schedules a retry.
     *
     * @param index   segment index (audio segments follow the video ones)
     * @param audio   segment belongs to the separate audio playlist
     * @param inline  `url` is base64 data (Vimeo init segments), not a url
     * @param wait    "server busy" retries so far, `retries` other failures so far
     * @param resumed true for retries (bytes already on disk were counted on the first attempt)
     */
    @JvmStatic
    fun saveSegment(
        context: Context?, item: DownItem, url: String?, index: Int, digits: Int, audio: Boolean,
        inline: Boolean, wait: Int, retries: Int, resumed: Boolean, listener: DownSaveListener
    ) {
        if (url.isNullOrEmpty() || item.path.isNullOrEmpty()) {
            if (item.status == DownStatus.RUNNING) {
                listener.onStarted(item)
            }
            return
        }
        val path = if (audio)
            StringBuilder().append(item.segmentDir).append("/").append(TextFormat.zeroPadded(index, digits)).append("a").toString()
        else
            MainDownSvc.segmentName(index, digits, item.segmentDir)
        val donePath = path + "f"
        val done = File(donePath).length()
        if (done > 0) {
            if (!resumed) {
                item.totalSize += done
            }
            countSegment(item, audio, done)
            return
        }
        val keyIndex = if (audio) index - item.audioStart else index
        val keys = if (audio) item.audioKeys else item.videoKeys
        val encrypted = !inline && encItemAt(keyIndex, keys) != null
        if (encrypted) {
            // a CBC stream cannot go on from decrypted bytes on disk: an encrypted segment always starts from zero
            File(path).delete()
        }
        val have = FileNames.fileSizeOf(context, path)
        if (!resumed) {
            item.totalSize += have
        }
        if (item.readSize != 0L && item.readSize < item.totalSize) {
            item.readSize = item.totalSize
        }
        // a segment cut out of a larger file (#EXT-X-BYTERANGE): its own URL and byte range (2026-11-20)
        val (plainUrl, rangeStart, rangeLength) = DownHls.split(url)
        var remote: Long = 0
        if (!inline && rangeLength > 0) {
            remote = rangeLength
            if (have >= remote) {
                File(path).renameTo(File(donePath))
                countSegment(item, audio, have)
                return
            }
        } else if (!inline && have > 0) {
            remote = StreamUtil.contentLengthOf(context, url, item.referer)
            if (remote > 0 && have >= remote) {
                File(path).renameTo(File(donePath))
                countSegment(item, audio, have)
                return
            }
        }
        if (inline) {
            var ok = false
            var out: OutputStream? = null
            try {
                out = StreamUtil.openFileOutput(path, false)
                val data = Base64.decode(url, Base64.NO_WRAP)
                item.totalSize += data.size.toLong()
                if (item.readSize != 0L && item.readSize < item.totalSize) {
                    item.readSize = item.totalSize
                }
                (out ?: throw java.io.IOException("no output stream")).write(data, 0, data.size)
                ok = true
            } catch (e: Exception) {
                AppLog.skipped("DownSaveSplit.saveSegment", e)
            }
            if (out != null) {
                try {
                    out.close()
                } catch (_: Exception) {
                }
            }
            if (ok) {
                File(path).renameTo(File(donePath))
            } else if (item.status == DownStatus.RUNNING) {
                saveSegmentRetry(
                    context,
                    item,
                    url,
                    index,
                    digits,
                    audio,
                    inline,
                    wait,
                    retries,
                    null,
                    false,
                    listener
                )
            }
            return
        }
        val cipher = if (encrypted)
            cipherFor(context, item, keyIndex, keys, if (audio) item.audioSegments else item.videoSegments)
        else
            null
        if (encrypted && cipher == null) {
            // no key: never store the segment still encrypted; try again, the download fails after the retries
            if (item.status == DownStatus.RUNNING) {
                saveSegmentRetry(context, item, url, index, digits, audio, inline, 0, retries, null, false, listener)
            }
            return
        }
        val conn = StreamUtil.openHttpConnection(DownSavePath.CONNECT_TIMEOUT, DownSavePath.READ_TIMEOUT, context, plainUrl, item.referer, false)
        if (conn == null) {
            if (item.status == DownStatus.RUNNING) {
                saveSegmentRetry(
                    context,
                    item,
                    url,
                    index,
                    digits,
                    audio,
                    inline,
                    0,
                    retries,
                    null,
                    false,
                    listener
                )
            }
            return
        }
        var retry = true
        var finished = false
        var progressed = false
        var nextWait = 0
        var location: String? = null
        var `in`: InputStream? = null
        var out: OutputStream? = null
        var permanent = false
        var retryAfter = 0L
        var decryptFailed = false
        try {
            val ranged = rangeLength > 0
            if (ranged) {
                conn.setRequestProperty("Range", "bytes=" + (rangeStart + have) + "-" + (rangeStart + rangeLength - 1))
            } else if (have > 0) {
                val range = StringBuilder("bytes=").append(have).append("-")
                if (remote > 0) {
                    range.append(remote - 1)
                }
                conn.setRequestProperty("Accept-Ranges", "bytes")
                conn.setRequestProperty("Range", range.toString())
            }
            conn.doInput = true
            conn.connect()
            val status = conn.responseCode
            val code = StreamUtil.retryKind(status)
            if (status in DownSavePath.PERMANENT) item.httpStatus = status
            if (status in DownSavePath.PERMANENT || (ranged && status == 200)) {
                // retrying cannot help (403 / 404 …, or a byte-range segment from a server without ranges)
                permanent = true
                retry = false
            } else if (code == 1) {
                nextWait = wait + 1
                retryAfter = DownSavePath.retryAfterMs(conn.getHeaderField("Retry-After"))
                if (status == 429) {
                    item.httpStatus = 429
                    listener.onFinished(item)
                }
            } else if (code == 2) {
                val target = conn.getHeaderField("Location")
                if (URLUtil.isNetworkUrl(target) && target != url) {
                    location = target
                }
            } else {
                `in` = conn.inputStream
                if (item.httpStatus == 429) item.httpStatus = 0 // data flows again
                var from = have
                if (have > 0 && status == 200) {
                    // the server ignored the Range header and sends the whole segment: write it from the start
                    item.totalSize -= have
                    from = 0
                }
                out = StreamUtil.openOutput(context, path, from > 0)
                val buf = ByteArray(DownSavePath.BUFFER_SIZE) // 64 KB (was 1 KB)
                var segmentBytes = from
                try {
                    while (true) {
                        if (item.status != DownStatus.RUNNING) break
                        val read = `in`.read(buf, 0, buf.size)
                        if (read == -1) break
                        segmentBytes += read.toLong()
                        item.totalSize += read.toLong()
                        if (item.readSize != 0L && item.readSize < item.totalSize) {
                            item.readSize = item.totalSize
                        }
                        if (cipher != null) {
                            // null while less than a block has come; a failure ends this attempt (never ciphertext)
                            val plain: ByteArray? = cipher.update(buf, 0, read)
                            if (plain != null) {
                                (out ?: throw java.io.IOException("no output stream")).write(plain, 0, plain.size)
                            }
                        } else {
                            (out ?: throw java.io.IOException("no output stream")).write(buf, 0, read)
                        }
                        progressed = true
                        val now = System.currentTimeMillis()
                        if (item.lastTime == 0L || now - item.lastTime > 800) {
                            item.lastTime = now
                            if (item.status == DownStatus.RUNNING) {
                                listener.onFinished(item)
                            }
                        }
                    }
                } catch (_: EOFException) {
                }
                if (cipher != null && item.status == DownStatus.RUNNING) {
                    try {
                        val tail = cipher.doFinal()
                        (out ?: throw java.io.IOException("no output stream")).write(tail, 0, tail.size)
                    } catch (e: Exception) {
                        // cut-off data or a wrong key: try again, and fetch the key again in case it was bad
                        AppLog.skipped("DownSaveSplit.saveSegment", e)
                        decryptFailed = true
                        encItemAt(keyIndex, keys)?.fetched = null
                    }
                }
                retry = decryptFailed
                if (item.status == DownStatus.RUNNING && !decryptFailed) {
                    countSegment(item, audio, segmentBytes)
                    finished = true
                }
            }
        } catch (_: Exception) {
            retry = true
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
        if (finished) {
            File(path).renameTo(File(donePath))
        }
        if (permanent && item.status == DownStatus.RUNNING) {
            listener.onStarted(item)
            return
        }
        // an encrypted segment keeps nothing of a failed attempt, so its progress does not reset the retries
        val kept = progressed && cipher == null
        if (retry && item.status == DownStatus.RUNNING) {
            saveSegmentRetry(
                context,
                item,
                url,
                index,
                digits,
                audio,
                inline,
                nextWait,
                if (kept) 0 else retries,
                location,
                progressed,
                listener,
                retryAfter,
            )
        }
    }

    /** Adds a finished segment to the video (C/y) or audio (D/z) totals and re-estimates the size.  */
    private fun countSegment(item: DownItem, audio: Boolean, bytes: Long) {
        if (audio) {
            item.audioRead += bytes
            item.audioDone++
        } else {
            item.videoRead += bytes
            item.partsDone++
        }
        item.readSize = totalSize(item)
    }

    /** AES cipher for segment `index`, fetching (and caching) its key; null if unencrypted or no key.  */
    private fun cipherFor(
        context: Context?,
        item: DownItem,
        index: Int,
        keys: MutableList<MainDownSvc.EncItem?>?,
        ivs: ArrayList<MainDownSvc.EncItem?>?
    ): Cipher? {
        if (keys.isNullOrEmpty()) {
            return null
        }
        val key = encItemAt(index, keys)
        var keyBytes: ByteArray? = null
        if (key != null) {
            if (key.fetched == null) {
                fetchBytes(context, key.keyUri, item.referer)?.let { fetched ->
                    key.fetched = fetched
                }
            }
            keyBytes = key.fetched
        }
        val cipher = makeCipher(keyBytes, ivFor(index, ivs))
        if (cipher == null) {
            // an unusable key is not kept, the next attempt fetches it again
            key?.fetched = null
        }
        return cipher
    }

    @JvmStatic
    fun makeCipher(key: ByteArray?, iv: ByteArray?): Cipher? {
        var iv = iv
        if (key == null) {
            return null
        }
        if (iv == null) {
            iv = ByteArray(16)
        }
        try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(2, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return cipher
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun encItemAt(index: Int, list: MutableList<EncItem?>?): EncItem? {
        if (list == null || index < 0 || index >= list.size) return null
        val encItem = (list[index]) ?: return null
        val lastKeyIndex = encItem.lastKeyIndex
        if (!encItem.keyUri.isNullOrEmpty() || index == lastKeyIndex) {
            return encItem
        }
        if (lastKeyIndex >= 0 && lastKeyIndex < list.size) {
            return list[lastKeyIndex]
        }
        return null
    }

    /** Downloads an AES key from `url`, zero-padded to a multiple of 16 bytes; null on failure.  */
    @JvmStatic
    fun fetchBytes(context: Context?, url: String?, referer: String?): ByteArray? {
        val conn = StreamUtil.openHttpConnection(DownSavePath.CONNECT_TIMEOUT, DownSavePath.READ_TIMEOUT, context, url, referer, false) ?: return null
        var data: ByteArray? = null
        var `in`: InputStream? = null
        var out: ByteArrayOutputStream? = null
        try {
            conn.doInput = true
            conn.connect()
            `in` = conn.inputStream
            out = ByteArrayOutputStream()
            val buf = ByteArray(DownSavePath.BUFFER_SIZE) // 64 KB (was 1 KB)
            try {
                while (true) {
                    val read = `in`.read(buf, 0, buf.size)
                    if (read == -1) break
                    out.write(buf, 0, read)
                }
            } catch (_: EOFException) {
            }
            data = out.toByteArray()
        } catch (e: Exception) {
            AppLog.skipped("DownSaveSplit.fetchBytes", e)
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
        return pad16(data)
    }

    private fun pad16(data: ByteArray?): ByteArray? {
        if (data == null || data.isEmpty()) {
            return null
        }
        val rest = data.size % 16
        if (rest == 0) {
            return data
        }
        val padded = ByteArray(data.size + 16 - rest)
        System.arraycopy(data, 0, padded, 0, data.size)
        return padded
    }

    /** IV bytes of segment `index`, set per segment by [HlsMedia.parse].  */
    @JvmStatic
    fun ivFor(index: Int, ivs: ArrayList<MainDownSvc.EncItem?>?): ByteArray? = ivs?.getOrNull(index)?.fetched

    @JvmStatic
    fun totalSize(downItem: DownItem): Long {
        val audioSize: Long
        val audioPart: Long
        var partsDone = downItem.partsDone
        var audioStart = 1
        audioStart = downItem.audioStart
        if (partsDone < 1 || partsDone > audioStart) {
            partsDone = audioStart
        }
        val videoSize = (downItem.videoRead / partsDone) * (downItem.audioStart.toLong())
        val segmentCount = downItem.segmentCount
        if (segmentCount > 0) {
            var audioDone = downItem.audioDone
            if (audioDone > 0) {
                if (audioDone > segmentCount) {
                    audioDone = segmentCount
                }
                audioPart = (downItem.audioRead / audioDone)
            } else {
                audioPart = downItem.audioOffset
            }
            audioSize = audioPart * (segmentCount.toLong())
        } else {
            audioSize = 0
        }
        val readSize = downItem.readSize
        return if (readSize == 0L) videoSize + audioSize else (((readSize + videoSize) + audioSize) / 2.0f).toLong()
    }

    /** Schedules the next attempt of a segment; same rules as [DownSavePath.retryDelay].  */
    @JvmStatic
    fun saveSegmentRetry(
        context: Context?, item: DownItem, url: String?, index: Int, digits: Int, audio: Boolean,
        inline: Boolean, wait: Int, retries: Int, location: String?, progressed: Boolean,
        listener: DownSaveListener, retryAfterMs: Long = 0,
    ) {
        var retries = retries
        val delay: Long
        var next = url
        // the same rules as plain downloads (DownSavePath): Retry-After / growing waits, backoff 2 … 60 s
        if (wait > 0) {
            if (wait >= DownSavePath.MAX_BUSY_TRIES) {
                listener.onPaused(item)
                return
            }
            delay = DownSavePath.busyDelay(wait, retryAfterMs)
        } else if (!location.isNullOrEmpty()) {
            delay = 0
            // keep a segment's byte range on the redirected address
            val r = DownHls.split(url)
            next = if (r.third > 0) DownHls.withRange(location, r.second, r.third) else location
        } else if (!progressed && !item.referer.isNullOrEmpty()) {
            item.referer = null
            delay = 0
        } else if (retries >= ZoneSettings.retryDown.value) {
            listener.onStarted(item)
            return
        } else {
            retries++
            delay = DownSavePath.retryDelay(retries)
        }
        try {
            if (delay == 0L) {
                DownPool.execute(FailedTask(
                        index,
                        digits,
                        wait,
                        retries,
                        context,
                        item,
                        listener,
                        next,
                        audio,
                        inline
                    )
                )
                return
            }
            val handler = listener.uiHandler()
            if (handler == null) {
                listener.onStarted(item)
                return
            }
            handler.postDelayed(
                StartedTask(
                    index,
                    digits,
                    wait,
                    retries,
                    context,
                    item,
                    listener,
                    next,
                    audio,
                    inline
                ), delay
            )
        } catch (_: OutOfMemoryError) {
            item.outOfMemory = true
            listener.onStarted(item)
        }
    }

    internal class StartedTask(val index: Int,
                               val digits: Int,
                               val wait: Int,
                               val number2x: Int,
                               val context: Context?,
                               val downItem: DownItem,
                               val downSaveListener: DownSaveListener,
                               val path: String?,
                               val isSecret: Boolean,
                               val resumed: Boolean
    ) : Runnable {
        override fun run() {
            val context = this.context
            val downItem = this.downItem
            val path = this.path
            val index = this.index
            val digits = this.digits
            val isSecret = this.isSecret
            val resumed = this.resumed
            val wait = this.wait
            val number2x = this.number2x
            val downSaveListener = this.downSaveListener
            try {
                DownPool.execute(FailedTask(index, digits, wait, number2x, context, downItem, downSaveListener, path, isSecret, resumed)
                )
            } catch (_: OutOfMemoryError) {
                downItem.outOfMemory = true
                downSaveListener.onStarted(downItem)
            }
        }
    }

    internal class FailedTask(val index: Int,
                              val digits: Int,
                              val wait: Int,
                              val retries: Int,
                              val context: Context?,
                              val downItem: DownItem,
                              val downSaveListener: DownSaveListener,
                              val url: String?,
                              val audio: Boolean,
                              val inline: Boolean
    ) : Runnable {
        override fun run() {
            val downSaveListener = this.downSaveListener
            val downItem = this.downItem
            if (downItem.status == DownStatus.RUNNING) {
                try {
                    saveSegment(
                        context,
                        downItem,
                        url,
                        index,
                        digits,
                        audio,
                        inline,
                        wait,
                        retries,
                        true,
                        downSaveListener
                    )
                    if (downItem.status == DownStatus.RUNNING) {
                        downSaveListener.onFailed(downItem)
                    }
                } catch (_: OutOfMemoryError) {
                    downItem.outOfMemory = true
                    downSaveListener.onStarted(downItem)
                }
            }
        }
    }
}
