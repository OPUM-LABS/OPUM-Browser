package ch.opumlabs.opumbrowser.ui.scan

import ch.opumlabs.opumbrowser.main.UrlUtil
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reading codes from pictures, and telling links from other texts. */
class QrCodesTest {
    private fun picture(text: String, dark: Int, light: Int): IntArray {
        val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 300, 300)
        return IntArray(300 * 300) { if (code.get(it % 300, it / 300)) dark else light }
    }

    @Test fun readsACodeAlsoLightOnDark() {
        val black = 0xFF000000.toInt()
        assertEquals("https://example.org/a", QrCodes.read(picture("https://example.org/a", black, -1), 300, 300))
        assertEquals("hello", QrCodes.read(picture("hello", -1, black), 300, 300))
        assertNull(QrCodes.read(IntArray(300 * 300) { -1 }, 300, 300))
    }

    @Test fun links() {
        for (link in listOf("https://a.b/c", "HTTP://x", "example.org", "example.org/a?b=c", "bücher.example:8080/x")) assertTrue(link, QrCodes.isLink(link))
        for (text in listOf("hello", "two words.com here", "WIFI:S:x;P:y;;", "3.50", "mailto:a@b.c", "a@example.org")) assertFalse(text, QrCodes.isLink(text))
    }

    @Test fun theSiteIsNotTheUserName() {
        assertEquals("other.site", QrCodes.host("https://bank.example@other.site/login"))
        assertEquals("example.org", QrCodes.host("Example.org/a@b"))
        assertNull(QrCodes.host("hello"))
        // a backslash ends the site for the web engine: no title that could name the wrong one
        assertNull(QrCodes.host("https://evil.example\\@bank.example"))
        assertEquals("example.org", QrCodes.host("https://example.org/a\\b"))
        assertEquals("other.site", UrlUtil.hostOfUrl("https://bank.example:x@other.site/login", true))
        assertEquals("other.site", UrlUtil.hostOfUrl("https://other.site?a=b@bank.example", true))
        assertEquals("example.org:8080", UrlUtil.hostOfUrl("http://example.org:8080/a@b", true))
    }
}
