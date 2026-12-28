package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.web.PageChecksums
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Finding a file's checksum in headers, on pages and in checksum files, without taking another file's. */
class ChecksumTextTest {
    private val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val other = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    private val md5 = "900150983cd24fb0d6963f7d28e17f72"
    private val sha1 = "a9993e364706816aba3e25717850c26c9cd0d89d"
    private val names = listOf("app-1.0.zip")

    private fun headers(whole: Boolean, vararg pairs: Pair<String, String>) = ChecksumText.fromHeaders(whole) { name -> pairs.firstOrNull { it.first.equals(name, true) }?.second }

    @Test
    fun serverHeaders() {
        val base = "ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0="
        assertEquals(listOf(Checksum("SHA-256", sha, true, false)), headers(false, "Repr-Digest" to "sha-256=:$base:, foo=:YQ==:"))
        assertEquals(listOf(Checksum("SHA-256", sha, true, false)), headers(false, "Digest" to "SHA-256=$base"))
        assertEquals(listOf(Checksum("SHA-256", sha, true, false)), headers(false, "x-amz-checksum-sha256" to base))
        assertEquals("of a file in pieces", emptyList<Checksum>(), headers(false, "x-amz-checksum-sha256" to "$base-3"))
        assertEquals(listOf(Checksum("MD5", md5, true, false)), headers(true, "Content-MD5" to "kAFQmDzST7DWlj99KOF/cg=="))
        assertEquals("of the part sent", emptyList<Checksum>(), headers(false, "Content-MD5" to "kAFQmDzST7DWlj99KOF/cg=="))
        assertEquals(listOf(Checksum("MD5", md5, true, false)), headers(false, "x-goog-hash" to "crc32c=n03x6A==, md5=kAFQmDzST7DWlj99KOF/cg=="))
        assertEquals("of the packed file", emptyList<Checksum>(), headers(false, "x-goog-hash" to "md5=kAFQmDzST7DWlj99KOF/cg==", "x-goog-stored-content-encoding" to "gzip"))
        assertEquals(listOf(Checksum("SHA-1", sha1, true, false)), headers(false, "X-Checksum-Sha1" to sha1))
        assertEquals("a tag is only a hint", listOf(Checksum("MD5", md5, false, false)), headers(false, "ETag" to "\"$md5\""))
        assertEquals(emptyList<Checksum>(), headers(false, "ETag" to "\"5f3-61a\""))
        assertEquals(emptyList<Checksum>(), headers(true, "Content-MD5" to "kAFQmDzST7DWlj99KOF/cg==", "Content-Encoding" to "gzip"))
        assertEquals(emptyList<Checksum>(), headers(true, "Content-MD5" to "not base64!"))
    }

    @Test
    fun fileNames() {
        assertEquals(listOf("My File.zip"), ChecksumText.namesOf("https://a.org/x/My%20File.zip?token=1", null))
        assertEquals(listOf("app-1.0.zip"), ChecksumText.namesOf("https://a.org/files/app-1.0.zip/download", null))
        assertEquals(listOf("app-1.0.zip"), ChecksumText.namesOf("https://cdn.a.org/8472?sig=x", "app-1.0.zip"))
        assertEquals(emptyList<String>(), ChecksumText.namesOf("https://a.org/", null))
    }

    @Test
    fun onAPage() {
        fun sure(vararg near: String) = ChecksumText.fromPage(sha, near.toList(), names)?.sure
        assertEquals(true, sure("$sha  app-1.0.zip"))
        assertEquals(true, sure("$sha *app-1.0.zip"))
        assertEquals(true, sure("SHA256 (app-1.0.zip) = $sha"))
        assertEquals("table row", true, sure("", "app-1.0.zip 12 MB SHA-256: $sha \n app-1.0.zip"))
        assertEquals("GitHub", true, sure("", "app-1.0.zip sha256:$sha 3 days ago"))
        assertEquals("signature next to it", false, sure("app-1.0.zip.sig sha256 $sha"))
        assertEquals("longer name", false, sure("my-app-1.0.zip sha256 $sha"))
        assertEquals("whose is it", false, sure("", "app-1.0.zip app-1.1.zip sha256 $sha"))
        assertEquals("two checksums", false, sure("app-1.0.zip sha256 $sha $other"))
        assertEquals("no name", false, sure("sha256 $sha"))
        assertNull("another kind", ChecksumText.fromPage(sha, listOf("SHA3-256 $sha app-1.0.zip"), names))
        assertNull("a commit", ChecksumText.fromPage(sha1, listOf("commit $sha1"), names))
        assertEquals(true, ChecksumText.fromPage(sha1, listOf("SHA1: $sha1 app-1.0.zip"), names)?.sure)
    }

    @Test
    fun inAChecksumFile() {
        val list = "$other  other.zip\n$sha *./dir/app-1.0.zip\n$other  app-1.0.zip.sig\n"
        assertEquals(listOf(Checksum("SHA-256", sha, true, true)), ChecksumText.fromFile("SHA256SUMS", list, names))
        assertEquals(listOf(Checksum("SHA-256", sha, true, true)), ChecksumText.fromFile("X-CHECKSUM", "-----BEGIN PGP SIGNED MESSAGE-----\n# app\nSHA256 (app-1.0.zip) = $sha\n", names))
        assertEquals(listOf(Checksum("SHA-256", sha, true, true)), ChecksumText.fromFile("app-1.0.zip.sha256", "$sha\n", names))
        assertEquals("another file's", emptyList<Checksum>(), ChecksumText.fromFile("other.zip.sha256", "$sha\n", names))
        assertEquals("a page", emptyList<Checksum>(), ChecksumText.fromFile("SHA256SUMS", "<html>$sha  app-1.0.zip", names))
    }

    @Test
    fun whichChecksumFiles() {
        val page = "https://www.a.org/download.html"
        val file = "https://dl.b.org/app-1.0.zip"
        fun files(vararg links: String) = ChecksumText.files(links.toList(), names, listOf(page, file))
        assertEquals(
            listOf("https://dl.b.org/app-1.0.zip.sha256", "https://a.org/SHA256SUMS"),
            files("https://a.org/MD5SUMS", "https://a.org/SHA256SUMS", "https://dl.b.org/app-1.0.zip.sha256", "https://a.org/SHA512SUMS"),
        )
        assertEquals(listOf("https://a.org/app_1.0_checksums.txt"), files("https://a.org/app_1.0_checksums.txt"))
        assertEquals("another site", emptyList<String>(), files("https://evil.org/SHA256SUMS"))
        assertEquals("not encrypted", emptyList<String>(), files("http://a.org/SHA256SUMS"))
        assertEquals("other files", emptyList<String>(), files("https://a.org/other.zip.sha256", "https://a.org/SHA256SUMS.gpg", "https://a.org/what-is-sha256.html"))
    }

    @Test
    fun typedByHand() {
        assertEquals("SHA-256" to sha, ChecksumText.typed(" ${sha.uppercase()} "))
        assertEquals("SHA-256" to sha, ChecksumText.typed("sha256:$sha"))
        assertEquals("MD5" to md5, ChecksumText.typed("$md5  app.zip"))
        assertEquals("in groups", "SHA-256" to sha, ChecksumText.typed(sha.chunked(8).joinToString(" ")))
        assertNull(ChecksumText.typed("abc"))
        assertNull(ChecksumText.typed("$sha $other"))
    }

    @Test
    fun whatThePageScriptFinds() {
        fun answer(json: String) = JSONObject.quote(json)
        val url = "https://a.org/app-1.0.zip"
        val check = PageChecksums.read(answer("""{"sums":[["$sha","$sha  app-1.0.zip",""]],"files":[]}"""), names, "https://a.org/", url)
        assertTrue(check!!.hasPublished())
        assertNull(PageChecksums.read(answer("""{"sums":[],"files":[]}"""), names, "https://a.org/", url))
        assertNull(PageChecksums.read("null", names, "https://a.org/", url))
        val linked = PageChecksums.read(answer("""{"sums":[],"files":["https://a.org/SHA256SUMS"]}"""), names, "https://a.org/", url)
        assertFalse(linked!!.hasPublished())
        assertEquals(listOf("https://a.org/SHA256SUMS"), linked.files)
    }
}
