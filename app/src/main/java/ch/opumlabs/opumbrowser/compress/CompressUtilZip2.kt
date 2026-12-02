package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import net.lingala.zip4j.core.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.io.ZipInputStream
import net.lingala.zip4j.model.FileHeader
import java.io.IOException

class CompressUtilZip2 {
    var openZip: ZipFile? = null

    @Throws(Throwable::class)
    fun extract(realFilePath: String?, charsetName: String?, password: String?): Boolean {
        if (realFilePath.isNullOrEmpty()) {
            return false
        }
        try {
            val zip = ZipFile(realFilePath)
            openZip = zip
            if (!charsetName.isNullOrEmpty()) {
                zip.setFileNameCharset(charsetName)
            }
            if (password.isNullOrEmpty()) {
                return true
            }
            zip.setPassword(password)
            return true
        } catch (_: Exception) {
            openZip = null
            return false
        }
    }

    companion object {
        @JvmStatic
        fun isValid(path: String?): Boolean {
            if (path.isNullOrEmpty()) {
                return false
            }
            try {
                return ZipFile(path).isValidZipFile()
            } catch (_: Exception) {
                return false
            }
        }

        @Throws(Throwable::class)
        @JvmStatic
        fun extractStream(zipPath: String?, entryName: String?): Boolean {
            if (!zipPath.isNullOrEmpty()) {
                var zipInputStream: ZipInputStream? = null
                try {
                    try {
                        try {
                            val zipFile = ZipFile(zipPath)
                            zipFile.setPassword(entryName)
                            if (false) {
                                throw ZipException("")
                            }
                            if (false) {
                                throw IOException()
                            }
                            val fileHeaders = zipFile.fileHeaders
                            if (fileHeaders.isNullOrEmpty()) {
                                return true
                            }
                            zipInputStream =
                                zipFile.getInputStream(zipFile.getFileHeader((fileHeaders[0] as FileHeader).fileName))
                            zipInputStream.read(
                                ByteArray(512),
                                0,
                                512
                            )
                            if (zipInputStream == null) {
                                return true
                            }
                            try {
                                zipInputStream.close()
                                return true
                            } catch (_: Exception) {
                                return true
                            }
                        } catch (zipException: ZipException) {
                            if (zipException.code == 5) {
                                zipInputStream?.close()
                                return false
                            }
                        }
                    } catch (iOException: IOException) {
                        val message = iOException.message
                        if (!message.isNullOrEmpty() && message.contains(" - Wrong Password?")) {
                            zipInputStream?.close()
                            return false
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("CompressUtilZip2.extractStream", e)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("CompressUtilZip2.extractStream", e)
                }
            }
            return false
        }
    }
}
