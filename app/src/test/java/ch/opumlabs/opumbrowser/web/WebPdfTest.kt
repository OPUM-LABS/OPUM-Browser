package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlUtil
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which files a page opens show in the PDF viewer right away (2026-12-19). */
class WebPdfTest {
    @Test
    fun pdfAnswersOpen() {
        assertTrue(WebPdf.opens("https://a.ch/doc?id=7", null, "application/pdf"))
        assertTrue(WebPdf.opens("https://a.ch/doc?id=7", "inline; filename=\"x.pdf\"", "Application/PDF; charset=binary"))
        assertTrue(WebPdf.opens("https://a.ch/a.PDF?v=2", null, "application/octet-stream"))
    }

    @Test
    fun attachmentsAndOtherFilesAreDownloaded() {
        assertFalse(WebPdf.opens("https://a.ch/a.pdf", "attachment; filename=a.pdf", "application/pdf"))
        assertFalse(WebPdf.opens("https://a.ch/a.zip", null, "application/octet-stream"))
        assertFalse(WebPdf.opens("https://a.ch/a.zip", null, null))
        assertFalse(WebPdf.opens("blob:https://a.ch/1", null, "application/pdf"))
        assertFalse(WebPdf.opens(null, null, "application/pdf"))
    }

    @Test
    fun theFileItselfTells() {
        val pdf = "%PDF-1.7 …".toByteArray()
        assertTrue(WebPdf.isPdf(pdf, pdf.size))
        val late = ("\n".repeat(20) + "%PDF-1.4").toByteArray()
        assertTrue(WebPdf.isPdf(late, late.size))
        val page = "<!doctype html><title>Sign in</title>".toByteArray()
        assertFalse(WebPdf.isPdf(page, page.size))
        assertFalse(WebPdf.isPdf(ByteArray(0), 0))
    }

    @Test
    fun pdfLinksGoByTheirPath() {
        assertTrue(UrlUtil.isPdfUrl("https://a.ch/a.pdf"))
        assertTrue(UrlUtil.isPdfUrl("https://a.ch/a.PDF?download=1#page=2"))
        assertFalse(UrlUtil.isPdfUrl("https://a.ch/viewer.html?file=a.pdf"))
        assertFalse(UrlUtil.isPdfUrl("https://a.ch/pdf"))
        assertFalse(UrlUtil.isPdfUrl("file:///sdcard/a.pdf"))
    }
}
