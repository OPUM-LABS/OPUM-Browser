package ch.opumlabs.opumbrowser.main

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** File names from pages and servers stay plain names (2026-12-10): no folder parts, no "..". */
class FileNameSafetyTest {
    @Test
    fun safeNameKeepsNoSlashes() {
        for (name in listOf("..%2F..%2Fshared_prefs%2Fx.xml", "../../x", "a\\..\\b", "%zz/../x", "..%5C..%5Cx")) {
            val safe = FileNames.safeFileName(name)!!
            assertFalse(name, safe.contains('/') || safe.contains('\\'))
        }
        assertEquals("-", FileNames.safeFileName(".."))
        assertEquals("Hello World", FileNames.safeFileName("Hello%20World"))
    }

    @Test
    fun dispositionNameDropsFolders() {
        assertEquals("evil.mp4", FileNames.dispositionFileName("attachment; filename=\"../../evil.mp4\""))
        assertEquals("evil.mp4", FileNames.dispositionFileName("attachment; filename=\"..%2F..%2Fevil.mp4\""))
        assertEquals("x.pdf", FileNames.dispositionFileName("attachment; filename=\"C:\\\\tmp\\\\x.pdf\""))
        assertEquals("report 1.pdf", FileNames.dispositionFileName("attachment; filename=\"report 1.pdf\""))
        assertNull(FileNames.dispositionFileName("attachment; filename=\"dir/\""))
    }

    @Test
    fun dispositionNameKeepsServerName() {
        // An unquoted name ends at the next parameter
        assertEquals("report.pdf", FileNames.dispositionFileName("attachment; filename=report.pdf; size=1234"))
        assertEquals("report.pdf", FileNames.dispositionFileName("attachment; FILENAME=report.pdf"))
        // A quote in a later parameter is not the name
        assertEquals("a.pdf", FileNames.dispositionFileName("attachment; filename=a.pdf; title=\"b\""))
        // A plus stays a plus, a quoted ";" stays in the name
        assertEquals("C++ Primer.pdf", FileNames.dispositionFileName("attachment; filename=\"C++ Primer.pdf\""))
        assertEquals("a; b.txt", FileNames.dispositionFileName("attachment; filename=\"a; b.txt\""))
        assertEquals("Hello World.txt", FileNames.dispositionFileName("attachment; filename=Hello%20World.txt"))
        assertNull(FileNames.dispositionFileName("attachment; filename=\"\""))
        assertEquals("C++ Primer", FileNames.safeFileName("C++ Primer"))
    }

    @Test
    fun insideFolderCheck() {
        val dir = Files.createTempDirectory("unpack").toFile()
        assertTrue(FileNames.isInside(dir, File(dir, "a/b.db")))
        assertFalse(FileNames.isInside(dir, File(dir, "../x")))
        assertFalse(FileNames.isInside(dir, File(dir, "a/../../x")))
        assertFalse(FileNames.isInside(dir, File(dir.path + "2", "x")))
        dir.deleteRecursively()
    }
}
