package ch.opumlabs.opumbrowser.compress

import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Packing and reading zips, and files written by zip4j 1.3.2 (albums and backups made before 2026-12-14). */
class ZipWriterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val password = "debug_logger_tag"
    private val big = (0 until 3000).joinToString("") { "line $it\n" }
    private val contents = linkedMapOf("icon_album" to "icon", "Zürich ä.txt" to "Grüezi", "empty.txt" to "", "big.txt" to big)

    private fun old(name: String): File {
        val file = File(folder.root, "$name.zip")
        javaClass.getResourceAsStream("/zip/$name.zip")!!.use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private fun readAll(file: File, password: String?): Map<String, String> {
        val zip = CompressUtilZip2()
        assertTrue(zip.extract(file.path, "UTF-8", password))
        val open = zip.openZip!!
        val result = LinkedHashMap<String, String>()
        open.headerList()!!.forEach { result[it!!.fileName] = open.getInputStream(it).use { s -> s.readBytes().toString(Charsets.UTF_8) } }
        return result
    }

    private fun sources(): List<File> {
        val dir = folder.newFolder()
        return contents.map { (name, text) -> File(dir, name).apply { writeText(text) } }
    }

    private class Progress(val cancelAfter: Int = Int.MAX_VALUE) : CompressUtil.CompressListener {
        var done = 0
        override fun onDone(path: String?, isOk: Boolean) { if (isOk) done++ }
        override fun onEntry(entryName: String?) = Unit
        override fun onProgress(entryName: String?, total: Long, done: Long) = Unit
        override val isCancelled: Boolean get() = done >= cancelAfter
    }

    @Test
    fun oldFilesStillOpen() {
        assertEquals(contents, readAll(old("plain"), null))
        assertEquals(contents, readAll(old("plain"), password))
        assertEquals(contents, readAll(old("standard"), password))
        assertEquals(contents, readAll(old("aes"), password))
    }

    @Test
    fun passwordCheck() {
        assertTrue(CompressUtilZip2.opensWith(old("plain").path, password))
        assertTrue(CompressUtilZip2.opensWith(old("standard").path, password))
        assertTrue(CompressUtilZip2.opensWith(old("aes").path, password))
        assertFalse(CompressUtilZip2.opensWith(old("standard").path, "wrong"))
        assertFalse(CompressUtilZip2.opensWith(old("aes").path, "wrong"))
        assertTrue(CompressUtilZip2.isValid(old("aes").path))
        assertFalse(CompressUtilZip2.isValid(File(folder.root, "text.zip").apply { writeText("no zip") }.path))
    }

    @Test
    fun plainZipReadsBackEverywhere() {
        val target = File(folder.root, "new.zip")
        ZipWriter.write(target.path, sources(), ZipParameters())
        assertEquals(contents, readAll(target, null))
        val java = java.util.zip.ZipFile(target).use { zip -> zip.entries().toList().associate { it.name to zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) } }
        assertEquals(contents, java)
        val apache = org.apache.commons.compress.archivers.zip.ZipFile.builder().setFile(target).get().use { zip -> zip.entries.toList().map { it.name } }
        assertEquals(contents.keys.toList(), apache)
    }

    @Test
    fun albumIsEncryptedAndCountsFiles() {
        val target = File(folder.root, "album.zip")
        val progress = Progress()
        val parameters = ZipParameters().apply { isEncryptFiles = true; encryptionMethod = EncryptionMethod.ZIP_STANDARD }
        ZipWriter.write(target.path, sources(), parameters, password.toCharArray(), progress)
        assertEquals(contents.size, progress.done)
        assertTrue(ZipFile(target).use { it.isEncrypted })
        assertEquals(contents, readAll(target, password))
        assertFalse(CompressUtilZip2.opensWith(target.path, "wrong"))
    }

    @Test
    fun cancelKeepsAValidZip() {
        val target = File(folder.root, "part.zip")
        ZipWriter.write(target.path, sources(), ZipParameters(), null, Progress(cancelAfter = 2))
        assertEquals(contents.keys.take(2), readAll(target, null).keys.toList())
    }

    @Test
    fun sameNameTwiceKeepsBoth() {
        val target = File(folder.root, "twice.zip")
        ZipWriter.write(target.path, sources() + sources(), ZipParameters())
        assertEquals(contents.size * 2, ZipFile(target).use { it.fileHeaders.size })
    }

    /** The album list reads the cover after it released the album. */
    @Test
    fun coverReadsAfterRelease() {
        val album = CompressUtilZip(null, old("standard").path, null)
        val cover = album.coverStream()!!
        album.release()
        assertEquals("icon", cover.use { it.readBytes().toString(Charsets.UTF_8) })
    }
}
