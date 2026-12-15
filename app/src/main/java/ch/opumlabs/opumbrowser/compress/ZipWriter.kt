package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressListener
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.CompressionMethod
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Packs files into a zip (zip4j), with a call per file for the progress. */
object ZipWriter {

    /**
     * Writes [files] into a new zip at [path], each under its own name, in their order. [parameters] says how they are
     * compressed and encrypted ([password]). When [listener] says cancelled, it stops after the current file and still
     * finishes the zip. Throws when a file can't be read or written.
     */
    @Throws(IOException::class)
    fun write(path: String, files: List<File>, parameters: ZipParameters, password: CharArray? = null, listener: CompressListener? = null) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(path)), password, Charsets.UTF_8).use { zip ->
            val buffer = ByteArray(16 * 1024)
            for (file in files) {
                if (listener?.isCancelled == true) break
                val entry = ZipParameters(parameters)
                entry.fileNameInZip = file.name
                entry.lastModifiedFileTime = file.lastModified()
                if (file.length() == 0L) {
                    entry.compressionMethod = CompressionMethod.STORE
                    entry.entrySize = 0
                }
                file.inputStream().use { input ->
                    listener?.onEntry(file.path)
                    zip.putNextEntry(entry)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        zip.write(buffer, 0, read)
                        done += read
                        listener?.onProgress(file.path, 0L, done)
                    }
                    zip.closeEntry()
                }
                listener?.onDone(null, true)
            }
        }
    }
}
