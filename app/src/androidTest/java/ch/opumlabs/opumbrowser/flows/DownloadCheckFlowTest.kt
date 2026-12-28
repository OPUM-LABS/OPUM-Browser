package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.down.ChecksumMaker
import ch.opumlabs.opumbrowser.flows.Browser.currentTitleIs
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import ch.opumlabs.opumbrowser.main.StreamUtil
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A download is compared with the checksum its page or a linked checksum file publishes (2026-12-28). */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DownloadCheckFlowTest {
    private lateinit var server: TestServer
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val data = ByteArray(300_000) { (it % 97).toByte() }
    private val sha = ChecksumMaker(listOf("SHA-256")).run { update(data, data.size); finish().getValue("SHA-256") }

    @Before
    fun setUp() {
        server = TestServer(
            mapOf(
                "/good.html" to page("Good page", "sumtest-1.dat", "<table><tr><td>sumtest-1.dat</td><td>SHA-256</td><td>$sha</td></tr><tr><td>b.dat</td><td>SHA-256</td><td>${"b".repeat(64)}</td></tr></table>"),
                "/bad.html" to page("Bad page", "sumtest-2.dat", "<pre>${"a".repeat(64)}  sumtest-2.dat\n$sha  other.dat</pre>"),
                "/file.html" to page("File page", "sumtest-3.dat", "<a href='/SHA256SUMS'>Checksums</a>"),
                "/none.html" to page("None page", "sumtest-4.dat", ""),
            ),
            files = mapOf(
                "/sumtest-1.dat" to data, "/sumtest-2.dat" to data, "/sumtest-3.dat" to data, "/sumtest-4.dat" to data,
                "/SHA256SUMS" to "${"c".repeat(64)}  x.dat\n$sha *sumtest-3.dat\n".toByteArray(),
            ),
        )
        Browser.start()
    }

    @After
    fun tearDown() {
        server.stop()
        DbBookDown.get(context).readableDatabase.rawQuery("SELECT _path FROM DbBookDown_table", null)
            .use { while (it.moveToNext()) StreamUtil.deleteUri(context, it.getString(0)) }
    }

    private fun page(title: String, file: String, sums: String) =
        "<!doctype html><html><head><meta name=viewport content='width=device-width'><title>$title</title></head>" +
            "<body style='margin:0'><a href='/$file' style='display:block;height:80vh;background:#cde'>get</a>$sums</body></html>"

    /** Downloads the page's file and opens the downloads list. */
    private fun download(path: String, title: String, file: String) {
        Browser.open(server.url(path))
        assertTrue("$title loaded", currentTitleIs(title))
        Browser.device.click(Browser.device.displayWidth / 2, Browser.device.displayHeight / 2)
        Browser.find(By.text(str(R.string.download)), 15_000).click()
        Thread.sleep(2_000)
        // not through the menu: the message about the download lies over the bar
        context.startActivity(android.content.Intent(context, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue("in the list", has(By.textStartsWith(file.substringBefore('.')), 10_000))
    }

    @Test
    fun theRightFileIsMarked() {
        download("/good.html", "Good page", "sumtest-1.dat")
        assertTrue("verified", has(By.text(str(R.string.down_verified)), 10_000))
    }

    @Test
    fun anotherFileIsWarnedOf() {
        download("/bad.html", "Bad page", "sumtest-2.dat")
        assertTrue("warning in the row", has(By.text(str(R.string.down_sum_differs)), 10_000))
        Browser.find(By.textStartsWith("sumtest-2")).click()
        assertTrue("asks before it opens", has(By.text(str(R.string.down_sum_warn))))
        // loaded once more into the same place: still another file
        val before = server.requests.count { it == "/sumtest-2.dat" }
        Browser.tapText(str(R.string.down_again))
        assertTrue("sheet closed", gone(str(R.string.down_sum_warn)))
        val end = System.currentTimeMillis() + 10_000
        while (server.requests.count { it == "/sumtest-2.dat" } == before && System.currentTimeMillis() < end) Thread.sleep(200)
        assertTrue("loaded again", server.requests.count { it == "/sumtest-2.dat" } > before)
        Thread.sleep(2_000) // saved and compared
        assertTrue("warned of again", has(By.text(str(R.string.down_sum_differs)), 10_000))
        Browser.find(By.textStartsWith("sumtest-2")).click()
        Browser.tapText(str(R.string.down_sum_keep))
        // the closing sheet has the same words as the row
        assertTrue("kept: the row says nothing more", gone(str(R.string.down_sum_differs)))
        assertTrue("still in the list", has(By.textStartsWith("sumtest-2")))
        Thread.sleep(1_500)
        assertFalse("and it stays so", has(By.text(str(R.string.down_sum_differs)), 500))
    }

    private fun gone(text: String): Boolean = Browser.device.wait(androidx.test.uiautomator.Until.gone(By.text(text)), 5_000) == true

    @Test
    fun aLinkedChecksumFileIsUsed() {
        download("/file.html", "File page", "sumtest-3.dat")
        assertTrue("verified", has(By.text(str(R.string.down_verified)), 10_000))
        assertTrue("asked for once", server.requests.count { it == "/SHA256SUMS" } == 1)
    }

    @Test
    fun withoutAChecksumNothingIsSaid() {
        download("/none.html", "None page", "sumtest-4.dat")
        assertFalse(has(By.text(str(R.string.down_verified)), 2_000))
        assertFalse(has(By.text(str(R.string.down_sum_differs)), 500))
    }
}
