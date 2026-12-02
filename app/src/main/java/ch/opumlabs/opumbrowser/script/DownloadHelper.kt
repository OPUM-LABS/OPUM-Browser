package ch.opumlabs.opumbrowser.script

import ch.opumlabs.opumbrowser.main.AppLog
import android.webkit.URLUtil
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object DownloadHelper {
    /**
     * GETs url (5 s read timeout); returns the body and the Content-Encoding header (used as the charset), or null.
     * On an I/O error the error stream is drained and null returned.
     */
    @JvmStatic
    fun download(url: String?): DownloadData? {
        if (url.isNullOrEmpty()) {
            return null
        }
        var conn: HttpURLConnection? = null
        try {
            val opened = URL(url).openConnection() as HttpURLConnection
            conn = opened
            opened.requestMethod = "GET"
            conn.doOutput = false
            conn.doInput = true
            conn.useCaches = false
            conn.readTimeout = 5000
            conn.connect()
            if (conn.responseCode != 200) {
                throw Exception("HTTP Response: " + conn.responseCode)
            }
            val `in` = conn.inputStream
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            val encoding = conn.contentEncoding
            while (true) {
                val read = `in`.read(buffer)
                if (read == -1) break
                out.write(buffer, 0, read)
            }
            val bytes = out.toByteArray()
            `in`.close()
            val data = DownloadData()
            data.bytes = bytes
            data.encoding = encoding
            try {
                conn.disconnect()
            } catch (_: Exception) {
            }
            return data
        } catch (exception: Exception) {
            if (exception is IOException && conn != null) {
                var reader: UnicodeReader? = null
                try {
                    val err = conn.errorStream
                    if (err != null) {
                        reader = UnicodeReader(err, null)
                        val chars = CharArray(4096)
                        val ignored = StringBuilder()
                        while (true) {
                            val count = reader.reader.read(chars, 0, 4096)
                            if (count == -1) break
                            if (count > 0) {
                                ignored.append(chars, 0, count)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DownloadHelper.download", e)
                }
                if (reader != null) {
                    try {
                        reader.close()
                    } catch (_: Exception) {
                    }
                }
            }
            if (conn != null) {
                try {
                    conn.disconnect()
                } catch (_: Exception) {
                }
            }
            return null
        }
    }

    @JvmStatic
    fun resolveUrl(relative: String?, url: String?): String? {
        if (relative.isNullOrEmpty()) {
            return null
        }
        try {
            return URL(if (URLUtil.isNetworkUrl(url)) URL(url) else null, relative).toURI().toString()
        } catch (_: Exception) {
            return null
        }
    }

    class DownloadData {
        var bytes: ByteArray? = null
        var encoding: String? = null
    }
}
