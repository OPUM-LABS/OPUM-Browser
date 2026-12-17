package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.MainUtil.LoopCancelListener
import java.util.ArrayList
import android.content.Context
import ch.opumlabs.opumbrowser.dialog.DialogSetFilter
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.nio.charset.StandardCharsets
import kotlin.math.max

class MainFilterDown(loopCancelListener: LoopCancelListener?) {
    var outStream: OutputStream? = null
    var cancelListener: LoopCancelListener?

    fun cancelRequested(): Boolean {
        val loopCancelListener: LoopCancelListener = cancelListener ?: return false
        return (loopCancelListener as MainFilterSvc.FilterDownCancel).isCancelled
    }

    /** Optional hooks for a caller that shows progress and can cancel (the update dialog).  */
    interface Hooks {
        val isCancelled: Boolean

        /** A download started; the caller keeps the streams so a cancel can close them.  */
        fun onStreams(
            connection: HttpURLConnection?,
            `in`: InputStream?,
            out: OutputStream?,
            total: Long
        )

        fun onProgress(done: Long, total: Long)

        /** Downloads end; `keepOutput` while included parts are appended to one file.  */
        fun onStreamsDone(keepOutput: Boolean)
    }

    private var hooks: Hooks? = null

    init {
        this.cancelListener = loopCancelListener
    }

    private fun cancelled(): Boolean {
        return hooks?.isCancelled ?: cancelRequested()
    }

    /** Downloads filter list `str` and installs it as the local copy of list `str2`.  */
    fun download(context: Context?, url: String?, key: String?): Boolean {
        return downloadWith(context, url, key, null)
    }

    /**
     * Downloads `url` to a temp file and moves it to the local file of list `key`.
     * List-KR lists ([DialogSetFilter.adguardIdOf] gives their base path) are
     * assembled first: "!#if" blocks not meant for Android are dropped and every "!#include" part
     * is downloaded and appended.
     */
    fun downloadWith(context: Context?, url: String?, key: String?, hooks: Hooks?): Boolean {
        this.hooks = hooks
        if (cancelled() || context == null) {
            return false
        }
        val connection = AppIntents.openBrowserConnection(context, url) ?: return false
        val temp = FileNames.newCacheFilePath(context)
        if (temp.isNullOrEmpty()) {
            return false
        }
        StreamUtil.deleteUri(context, temp)
        var ok = fetch(connection, temp, false) && looksLikeList(temp)
        hooks?.onStreamsDone(false)
        if (ok) {
            val dest = FileNames.filterFilePath(context, key)
            val base = DialogSetFilter.adguardIdOf(key)
            if (base.isNullOrEmpty()) {
                // a cancel during the includes must not fall through to installing the list as downloaded
                ok = assembleGeneric(context, temp, dest, url) || (!cancelled() && StreamUtil.copyFileOrUri(context, temp, dest))
            } else {
                ok = !cancelled() && assemble(
                    context,
                    temp,
                    dest,
                    base,
                    key?.startsWith("https://cdn.jsdelivr.net/gh/") == true
                )
            }
        }
        StreamUtil.deleteUri(context, temp)
        return ok
    }

    /** Streams `connection` into `path` (or into the shared output [.a] when appending).  */
    private fun fetch(connection: HttpURLConnection?, path: String?, append: Boolean): Boolean {
        if (connection == null) {
            return false
        }
        var `in`: InputStream? = null
        var out: OutputStream? = null
        var ok: Boolean
        try {
            connection.doInput = true
            connection.connect()
            if (connection.responseCode !in 200..299) throw java.io.IOException("HTTP " + connection.responseCode)
            val total = max(0L, connection.contentLengthLong)
            `in` = connection.inputStream
            if (append) {
                if (outStream == null) {
                    outStream = StreamUtil.openFileOutput(path, false)
                }
                out = outStream
            } else {
                out = StreamUtil.openFileOutput(path, false)
            }
            hooks?.onStreams(connection, `in`, out, total)
            val buffer = ByteArray(1024)
            var done: Long = 0
            while (!cancelled()) {
                val read = `in`.read(buffer, 0, 1024)
                if (read == -1 || cancelled()) break
                (out ?: throw java.io.IOException("cannot write " + path)).write(buffer, 0, read)
                done += read.toLong()
                hooks?.onProgress(done, total)
            }
            // a cancelled read is a cut file: it must not be installed
            ok = !cancelled()
        } catch (_: Exception) {
            ok = false
        }
        if (!append && out != null) {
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
        connection.disconnect()
        return ok
    }

    /**
     * False for an empty body or one that starts with "<": a Wi-Fi login or error page, not a filter list
     * (lists start with "[Adblock", "!", "#" or rules).
     */
    private fun looksLikeList(path: String?): Boolean {
        if (path.isNullOrEmpty()) return false
        return try {
            val head = StreamUtil.openFileInput(path)?.use { input ->
                val buffer = ByteArray(512)
                val read = input.read(buffer)
                if (read <= 0) "" else String(buffer, 0, read, StandardCharsets.UTF_8)
            } ?: return false
            val start = head.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            start.isNotEmpty() && !start.startsWith("<")
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Any other list with uBlock Origin pre-parsing directives (e.g. uBlock filters: `!#include filters-2025.txt`,
     * `!#if env_mobile`): writes the evaluated list with every allowed include (same folder as the list) downloaded
     * and appended in place ([ch.opumlabs.opumbrowser.web.filter.FilterListPreprocessor]). False when the list has no
     * directives or something failed (the caller then copies the list as downloaded).
     */
    private fun assembleGeneric(context: Context?, temp: String?, dest: String?, url: String?): Boolean {
        if (cancelled() || context == null || temp.isNullOrEmpty() || dest.isNullOrEmpty()) return false
        val text = try {
            StreamUtil.openFileInput(temp)?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        } catch (_: Exception) {
            null
        } ?: return false
        if (!text.contains("!#include ") && !text.contains("!#if")) return false
        val assembled = ch.opumlabs.opumbrowser.web.filter.FilterListPreprocessor.assemble(text, url, { partUrl ->
            if (cancelled()) null else readText(AppIntents.openBrowserConnection(context, partUrl))
        })
        if (cancelled()) return false
        return try {
            StreamUtil.openFileOutput(dest, false)?.use { it.write(assembled.toByteArray(StandardCharsets.UTF_8)) }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Body of a small included part (no progress hooks), or null. */
    private fun readText(connection: HttpURLConnection?): String? {
        if (connection == null) return null
        return try {
            connection.doInput = true
            connection.connect()
            if (connection.responseCode !in 200..299) null
            else connection.inputStream.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /** Builds a List-KR list: own rules plus all "!#include" parts.  */
    private fun assemble(
        context: Context?,
        temp: String?,
        dest: String?,
        base: String?,
        cdn: Boolean
    ): Boolean {
        val lines = readListKr(temp)
        if (lines.isNullOrEmpty()) {
            return StreamUtil.copyFileOrUri(context, temp, dest)
        }
        val own = temp + "kr1"
        val parts = temp + "kr2"
        StreamUtil.deleteUri(context, own)
        StreamUtil.deleteUri(context, parts)
        var wroteOwn = writeOwnRules(own, lines)
        var fetched = false
        hooks?.onStreamsDone(true)
        for (line in lines) {
            if (cancelled() || line.isNullOrEmpty() || !line.startsWith("!#include ")) {
                continue
            }
            val part = line.substring(10).trim { it <= ' ' }
            if (part.isEmpty()) {
                continue
            }
            val partUrl =
                (if (cdn) "https://cdn.jsdelivr.net/gh/List-KR/List-KR@" else "https://raw.githubusercontent.com/List-KR/List-KR/") + base + part
            val connection = AppIntents.openBrowserConnection(context, partUrl)
            if (connection != null && fetch(connection, parts, true)) {
                fetched = true
            }
        }
        if (outStream != null) {
            try {
                outStream?.close()
            } catch (_: Exception) {
            }
            outStream = null
        }
        hooks?.onStreamsDone(false)
        val ok: Boolean
        if (fetched) {
            if (wroteOwn) {
                wroteOwn = StreamUtil.copyUriToFile(context, own, parts)
            }
            ok = if (wroteOwn) StreamUtil.copyFileOrUri(context, own, dest) else StreamUtil.copyFileOrUri(context, parts, dest)
        } else {
            ok = StreamUtil.copyFileOrUri(context, temp, dest)
        }
        StreamUtil.deleteUri(context, own)
        StreamUtil.deleteUri(context, parts)
        return ok
    }

    /** Trimmed lines outside non-Android "!#if" blocks, or null when the list has no includes.  */
    private fun readListKr(path: String?): ArrayList<String?>? {
        if (cancelled() || path.isNullOrEmpty()) {
            return null
        }
        var lines: ArrayList<String?>? = null
        var hasInclude = false
        var `in`: InputStream? = null
        var reader: BufferedReader? = null
        try {
            `in` = StreamUtil.openFileInput(path)
            reader = BufferedReader(InputStreamReader(`in`, StandardCharsets.UTF_8))
            var skipping = false
            for (line in reader.lineSequence()) {
                if (cancelled()) {
                    break
                }
                val trimmed = line.trim { it <= ' ' }
                if (trimmed.isEmpty()) {
                    continue
                }
                if (trimmed.startsWith("!#if")) {
                    skipping = !trimmed.contains("android")
                } else if (trimmed.startsWith("!#endif")) {
                    skipping = false
                } else if (!skipping) {
                    if (trimmed.startsWith("!#include ")) {
                        hasInclude = true
                    }
                    if (lines == null) {
                        lines = ArrayList<String?>()
                    }
                    lines.add(trimmed)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("MainFilterDown.readListKr", e)
        }
        try {
            reader?.close()
            if (`in` != null) {
                `in`.close()
            }
        } catch (e: Exception) {
            AppLog.skipped("MainFilterDown.readListKr", e)
        }
        return if (hasInclude) lines else null
    }

    private fun writeOwnRules(path: String?, lines: ArrayList<String?>?): Boolean {
        if (cancelled() || lines == null) {
            return false
        }
        var wrote = false
        var out: OutputStream? = null
        var writer: BufferedWriter? = null
        try {
            out = StreamUtil.openFileOutput(path, false)
            writer = BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8))
            for (line in lines) {
                if (cancelled()) {
                    break
                }
                if (!line.isNullOrEmpty() && !line.startsWith("!#include ")) {
                    writer.write(line)
                    writer.write("\n")
                    wrote = true
                }
            }
        } catch (_: Exception) {
            wrote = false
        }
        try {
            writer?.close()
            out?.close()
        } catch (e: Exception) {
            AppLog.skipped("MainFilterDown.writeOwnRules", e)
        }
        return wrote
    }
}
