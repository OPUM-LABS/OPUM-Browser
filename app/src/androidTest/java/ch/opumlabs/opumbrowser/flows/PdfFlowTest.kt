package ch.opumlabs.opumbrowser.flows

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.currentTitleIs
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** PDF links of pages (2026-12-19): shown in the app's viewer with the site's cookies, or first in the download window. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class PdfFlowTest {
    private lateinit var server: TestServer
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        server = TestServer(
            mapOf(
                "/doc.html" to link("Doc link", "/doc.pdf"),
                "/type.html" to link("Type link", "/show?id=7"),
                "/blank.html" to link("Blank link", "/doc.pdf", "target=_blank"),
                "/login.html" to link("Login link", "/login.pdf"),
                "/login.pdf" to TestServer.article("Please sign in"),
            ),
            mapOf("/doc.pdf" to pdf(), "/show" to pdf()),
        )
        Browser.start()
    }

    @After
    fun tearDown() = server.stop()

    /** A page that is one big link. */
    private fun link(title: String, to: String, more: String = "") =
        "<!doctype html><html><head><meta name=viewport content='width=device-width'><title>$title</title></head>" +
            "<body style='margin:0'><a href='$to' $more style='display:block;height:100vh;background:#cde'>open</a></body></html>"

    private fun pdf(): ByteArray {
        val document = PdfDocument()
        for (number in 1..3) {
            val page = document.startPage(PdfDocument.PageInfo.Builder(300, 400, number).create())
            page.canvas.drawText("Page $number", 40f, 80f, Paint())
            document.finishPage(page)
        }
        return ByteArrayOutputStream().also { document.writeTo(it); document.close() }.toByteArray()
    }

    private fun tapPage() {
        Browser.device.click(Browser.device.displayWidth / 2, Browser.device.displayHeight / 2)
    }

    private fun openLink(path: String, title: String) {
        Browser.open(server.url(path))
        assertTrue("$title loaded", currentTitleIs(title))
        tapPage()
    }

    private fun cached() = File(context.cacheDir, "web-pdf").listFiles()?.size ?: 0

    @Test
    fun aLinkOpensTheViewer() {
        openLink("/doc.html", "Doc link")
        assertTrue("viewer with the pages", has(By.text("1 / 3"), 15_000))
        assertTrue("its name", has(By.text("doc.pdf")))
        Browser.device.pressBack()
        assertTrue("back on the page", currentTitleIs("Doc link"))
        assertEquals("nothing stays in the cache", 0, cached())
    }

    @Test
    fun anAddressWithoutEndingOpensTheViewer() {
        openLink("/type.html", "Type link")
        assertTrue("viewer with the pages", has(By.text("1 / 3"), 15_000))
    }

    @Test
    fun aLinkForANewTabOpensTheViewer() {
        openLink("/blank.html", "Blank link")
        assertTrue("viewer with the pages", has(By.text("1 / 3"), 15_000))
        Browser.device.pressBack()
        assertTrue("no empty tab", Browser.hasTabCount(1))
    }

    @Test
    fun aWebPageAtAPdfAddressOpensAsPage() {
        openLink("/login.html", "Login link")
        // the viewer comes up for a moment and hands the address back, which closes an overview opened meanwhile
        has(By.text("Please sign in"), 15_000)
        assertTrue("shown as a page", currentTitleIs("Please sign in"))
    }

    @Test
    fun switchedOffTheDownloadWindowOffersOpen() {
        ZoneSettings.edit(context) { set(ZoneSettings.pdfOpen, false) }
        openLink("/doc.html", "Doc link")
        assertTrue("download window", has(By.text(str(R.string.download)), 15_000))
        Browser.tapText(str(R.string.open_url))
        Browser.find(By.text("1 / 3"), 15_000)
    }

    @Test
    fun theViewerSavesToDownloads() {
        openLink("/doc.html", "Doc link")
        assertTrue("viewer with the pages", has(By.text("1 / 3"), 15_000))
        Browser.tapDesc(str(R.string.more_options))
        Browser.tapText(str(R.string.download))
        Thread.sleep(2_000)
        Browser.device.pressBack()
        Browser.menu(str(R.string.down_list))
        assertTrue("in the downloads", has(By.textStartsWith("doc"), 10_000))
        // the saved copy goes again
        ch.opumlabs.opumbrowser.db.book.DbBookDown.get(context).readableDatabase
            .rawQuery("SELECT _path FROM DbBookDown_table", null).use { while (it.moveToNext()) ch.opumlabs.opumbrowser.main.StreamUtil.deleteUri(context, it.getString(0)) }
    }
}
