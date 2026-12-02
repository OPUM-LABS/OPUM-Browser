package ch.opumlabs.opumbrowser.db

import ch.opumlabs.opumbrowser.main.AppLog
import android.database.Cursor
import ch.opumlabs.opumbrowser.main.MainUtil
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import ch.opumlabs.opumbrowser.main.StreamUtil

/**
 * Shared table-export loop used by the backup code.
 * 
 * Every row is written with `rowWriter`; the file is kept only if all rows were written, otherwise it is deleted
 * and null is returned.
 */
object DbExport {
    @JvmStatic
    fun exportCsv(cursor: Cursor?, path: String?, append: Boolean, rowWriter: RowWriter): File? {
        if (path == null) {
            cursor?.close()
            return null
        }
        var writer: BufferedWriter? = null
        var stream: OutputStream? = null
        var success = false
        try {
            if (cursor != null && cursor.moveToFirst()) {
                stream = StreamUtil.openFileOutput(path, append)
                val rowOut = BufferedWriter(OutputStreamWriter(stream, StandardCharsets.UTF_8))
                writer = rowOut
                while (rowWriter.write(rowOut, cursor)) {
                    if (!cursor.moveToNext()) {
                        success = true
                        break
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DbExport.exportCsv", e)
        }
        cursor?.close()
        if (writer != null) {
            try {
                writer.close()
            } catch (_: Exception) {
            }
        }
        if (stream != null) {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
        if (success) {
            return File(path)
        }
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
        return null
    }

    @JvmStatic
    fun exportCsv(cursor: Cursor?, path: String?, rowWriter: RowWriter): File? {
        return exportCsv(cursor, path, false, rowWriter)
    }

    fun interface RowWriter {
        fun write(writer: BufferedWriter, cursor: Cursor): Boolean
    }
}
