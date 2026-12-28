package ch.opumlabs.opumbrowser.down

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which answers of a server are about the same file, and what published checksums say about the saved one. */
class DownCheckTest {
    private val sha = "a".repeat(64)
    private val other = "b".repeat(64)
    private val md5 = "c".repeat(32)
    private val hour = 3_600_000L

    private fun mark(tag: String?, modified: Long = 0, host: String = "a.org") = ServerMark.of(host, tag, modified, 100 * hour)
    private fun sum(hex: String, sure: Boolean = true, published: Boolean = true) = Checksum(ChecksumText.algorithmOf(hex)!!, hex, sure, published)

    @Test
    fun anotherTagOrDateIsAnotherVersion() {
        assertTrue(mark("\"1\"").differs(mark("\"2\"")))
        assertFalse(mark("\"1\"").differs(mark("W/\"1\"")))
        assertTrue(mark(null, hour).differs(mark(null, 2 * hour)))
        assertFalse("servers behind one name with tags of their own", mark("\"1\"", hour).differs(mark("\"2\"", hour)))
        assertFalse("another mirror", mark("\"1\"").differs(mark("\"2\"", host = "b.org")))
        assertFalse("nothing to compare", mark("\"1\"").differs(mark(null, hour)))
    }

    @Test
    fun aDateOfJustNowSaysNothing() {
        assertFalse(mark(null, 100 * hour - 5_000).differs(mark(null, 100 * hour - 1_000)))
    }

    @Test
    fun contentRanges() {
        assertEquals(ContentRange(100, 199, 1000), ContentRange.parse("bytes 100-199/1000"))
        assertEquals(ContentRange(0, 0, -1), ContentRange.parse("bytes 0-0/*"))
        assertNull(ContentRange.parse("bytes */1000"))
        assertEquals(1000, ContentRange.sizeOnly("bytes */1000"))
        assertEquals(-1, ContentRange.sizeOnly("bytes 0-1/1000"))
        assertEquals(-1, ContentRange.sizeOnly(null))
    }

    @Test
    fun surePublishedChecksumsDecideFirst() {
        val made = mapOf("SHA-256" to sha, "MD5" to md5)
        assertEquals(DownCheck.NONE, DownCheck.judge(emptyList(), made))
        assertEquals(DownCheck.MATCHES, DownCheck.judge(listOf(sum(sha)), made))
        assertEquals(DownCheck.DIFFERS, DownCheck.judge(listOf(sum(other)), made))
        assertEquals("arrived whole, but not the published file", DownCheck.DIFFERS, DownCheck.judge(listOf(sum(other), sum(md5, published = false)), made))
        assertEquals(DownCheck.DIFFERS, DownCheck.judge(listOf(sum(other, published = false)), made))
    }

    @Test
    fun unsureChecksumsOnlyConfirm() {
        val made = mapOf("SHA-256" to sha)
        assertEquals(DownCheck.NONE, DownCheck.judge(listOf(sum(other, sure = false)), made))
        assertEquals(DownCheck.MATCHES, DownCheck.judge(listOf(sum(other, sure = false), sum(sha, sure = false)), made))
        assertEquals("two for one file", DownCheck.NONE, DownCheck.judge(listOf(sum(other), sum("d".repeat(64))), made))
        assertEquals("kind not calculated", DownCheck.NONE, DownCheck.judge(listOf(sum(md5)), made))
    }

    @Test
    fun savedAndReadBack() {
        val check = DownCheck()
        assertTrue(check.accept(mark("\"1\"", hour)) {})
        check.add(listOf(sum(sha), sum(md5, sure = false, published = false)))
        check.names = listOf("a b.zip")
        check.files = listOf("https://a.org/SHA256SUMS")
        val again = DownCheck.decode(check.encode())
        assertFalse(again.accept(mark("\"2\"", 2 * hour)) {})
        assertEquals(setOf("SHA-256", "MD5"), again.algorithms())
        assertEquals(check.names, again.names)
        assertEquals(check.files, again.files)
        again.finish(mapOf("SHA-256" to sha, "MD5" to md5))
        val done = DownCheck.decode(again.encode())
        assertEquals(DownCheck.MATCHES, done.result)
        assertEquals(sha, done.sha256)
    }

    @Test
    fun aNewStartForgetsTheServerButNotThePage() {
        val check = DownCheck()
        check.accept(mark("\"1\"")) {}
        check.add(listOf(sum(sha), sum(md5, published = false)))
        check.restart()
        assertTrue(check.accept(mark("\"2\"")) {})
        assertEquals(setOf("SHA-256"), check.algorithms())
        assertTrue(check.hasPublished())
    }

    @Test
    fun brokenOrOldRowsAreEmpty() {
        assertEquals(DownCheck.NONE, DownCheck.decode(null).result)
        assertEquals(DownCheck.NONE, DownCheck.decode("{oops").result)
    }

    @Test
    fun calculatesSeveralAtOnce() {
        val maker = ChecksumMaker(listOf("SHA-256", "MD5"))
        maker.update("abcxx".toByteArray(), 3)
        val made = maker.finish()
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", made["SHA-256"])
        assertEquals("900150983cd24fb0d6963f7d28e17f72", made["MD5"])
    }
}
