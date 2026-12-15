package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import java.nio.charset.Charset

/** A zip read through zip4j: with a password, or larger than the other reader takes. */
class CompressUtilZip2 {
    /**
     * Never closed here: closing also ends the streams handed out, such as a cover picture that is read after the book is
     * released. The zip itself holds no open file, each stream has its own.
     */
    var openZip: ZipFile? = null

    fun extract(realFilePath: String?, charsetName: String?, password: String?): Boolean {
        if (realFilePath.isNullOrEmpty()) {
            return false
        }
        openZip = null
        try {
            val zip = ZipFile(realFilePath)
            if (!charsetName.isNullOrEmpty()) {
                zip.charset = Charset.forName(charsetName)
            }
            if (!password.isNullOrEmpty()) {
                zip.setPassword(password.toCharArray())
            }
            openZip = zip
            return true
        } catch (_: Exception) {
            return false
        }
    }

    companion object {
        @JvmStatic
        fun isValid(path: String?): Boolean {
            if (path.isNullOrEmpty()) {
                return false
            }
            return try {
                ZipFile(path).use { it.isValidZipFile }
            } catch (_: Exception) {
                false
            }
        }

        /** True when [password] opens the first entry of the zip at [zipPath] (or it has none). */
        @JvmStatic
        fun opensWith(zipPath: String?, password: String?): Boolean {
            if (zipPath.isNullOrEmpty()) return false
            return try {
                ZipFile(zipPath, password?.toCharArray()).use { zip ->
                    val first = zip.fileHeaders.firstOrNull() ?: return true
                    zip.getInputStream(first).use { it.read(ByteArray(512), 0, 512) }
                }
                true
            } catch (e: ZipException) {
                if (e.type != ZipException.Type.WRONG_PASSWORD) AppLog.skipped("CompressUtilZip2.opensWith", e)
                false
            } catch (e: Exception) {
                AppLog.skipped("CompressUtilZip2.opensWith", e)
                false
            }
        }
    }
}
