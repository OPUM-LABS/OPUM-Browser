package ch.opumlabs.opumbrowser.flows

import android.os.Handler
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import ch.opumlabs.opumbrowser.down.DownCheck
import ch.opumlabs.opumbrowser.down.DownSavePath
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** One connection of a download against servers that break off, answer with other bytes or have another file by now. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DownloadSafetyTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    private val answers = LinkedBlockingQueue<Pair<String, ByteArray>>()
    private val requests = java.util.Collections.synchronizedList(ArrayList<String>())
    private lateinit var dir: File
    private val data = ByteArray(200_000) { (it * 31 % 251).toByte() }

    private object Quiet : DownSaveListener {
        override fun uiHandler(): Handler? = null
        override fun onStarted(downItem: DownItem?) {}
        override fun onPaused(downItem: DownItem?) {}
        override fun onFinished(downItem: DownItem?) {}
        override fun onFailed(downItem: DownItem?) {}
    }

    @Before
    fun setUp() {
        dir = File(context.cacheDir, "safety").apply { deleteRecursively(); mkdirs() }
        thread(isDaemon = true) {
            while (true) {
                val client = try { socket.accept() } catch (_: Exception) { break }
                client.use {
                    val reader = it.getInputStream().bufferedReader()
                    val lines = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }.toList()
                    requests.add(lines.firstOrNull { line -> line.startsWith("Range:", true) }.orEmpty())
                    val (head, body) = answers.poll() ?: return@use
                    it.getOutputStream().apply { write((head + "\r\nConnection: close\r\n\r\n").toByteArray()); write(body); flush() }
                }
            }
        }
    }

    @After
    fun tearDown() {
        socket.close()
        dir.deleteRecursively()
    }

    private fun answer(head: String, body: ByteArray) = answers.add(head.trimIndent().replace("\n", "\r\n") to body)
    private fun item(size: Long = 0) = DownItem().apply { status = DownStatus.RUNNING; run = 1; url = address; path = "x"; videoLength = size }
    private val address get() = "http://127.0.0.1:${socket.localPort}/file.bin"
    private val part get() = File(dir, "0v")
    private val done get() = File(dir, "0vf")

    private fun load(item: DownItem, start: Long = 0, length: Long = item.videoLength, single: Boolean = true) =
        DownSavePath.transfer(context, item, address, part.path, start, length, single, 0, false, Quiet, 1)!!

    private fun chunk(bytes: ByteArray) = "${Integer.toHexString(bytes.size)}\r\n".toByteArray() + bytes + "\r\n".toByteArray()

    @Test
    fun aWholeFileWithItsServersChecksum() {
        val md5 = ch.opumlabs.opumbrowser.down.ChecksumMaker(listOf("MD5")).run { update(data, data.size); finish().getValue("MD5") }
        answer("HTTP/1.1 200 OK\nContent-Length: ${data.size}\nX-Checksum-Md5: $md5\nETag: \"1\"", data)
        val item = item()
        assertFalse(load(item).retry)
        assertArrayEquals(data, done.readBytes())
        assertEquals("the size is the answer's", data.size.toLong(), item.videoLength)
        assertEquals(setOf("SHA-256", "MD5"), item.check.algorithms())
    }

    @Test
    fun brokenOffWithoutALengthIsNotDone() {
        answer("HTTP/1.1 200 OK\nTransfer-Encoding: chunked", chunk(data.copyOf(50_000)))
        val item = item()
        assertTrue("tried again", load(item).retry)
        assertFalse(done.exists())
        // goes on where it broke off
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 50000-199999/200000\nContent-Length: 150000", data.copyOfRange(50_000, 200_000))
        assertFalse(load(item).retry)
        assertEquals("Range: bytes=50000-", requests.last())
        assertArrayEquals(data, done.readBytes())
    }

    @Test
    fun brokenOffWithALengthIsNotDone() {
        answer("HTTP/1.1 200 OK\nContent-Length: ${data.size}", data.copyOf(70_000))
        assertTrue(load(item()).retry)
        assertFalse(done.exists())
        assertEquals(70_000L, part.length())
    }

    @Test
    fun allThereButTheEndMarkIsMissing() {
        answer("HTTP/1.1 200 OK\nTransfer-Encoding: chunked", chunk(data))
        val item = item()
        assertTrue(load(item).retry)
        answer("HTTP/1.1 416 Range Not Satisfiable\nContent-Range: bytes */${data.size}\nContent-Length: 0", ByteArray(0))
        assertFalse(load(item).startOver)
        assertArrayEquals(data, done.readBytes())
    }

    @Test
    fun anotherVersionIsNotJoined() {
        part.writeBytes(data.copyOf(50_000))
        val item = item(data.size.toLong())
        item.check = DownCheck().apply { accept(ch.opumlabs.opumbrowser.down.ServerMark("127.0.0.1:${socket.localPort}", "\"1\"", 0)) {} }
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 50000-199999/200000\nContent-Length: 150000\nETag: \"2\"", data.copyOfRange(50_000, 200_000))
        assertTrue(load(item).startOver)
        assertFalse(done.exists())
        assertEquals("nothing written", 50_000L, part.length())
    }

    @Test
    fun anotherSizeIsAnotherVersion() {
        part.writeBytes(data.copyOf(50_000))
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 50000-199999/200001\nContent-Length: 150000", data.copyOfRange(50_000, 200_000))
        assertTrue(load(item(data.size.toLong())).startOver)
    }

    @Test
    fun otherBytesThanAskedForAreRefused() {
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 0-99999/200000\nContent-Length: 100000", data.copyOf(100_000))
        assertTrue(load(item(data.size.toLong()), start = 100_000, length = 100_000, single = false).startOver)
        assertFalse(part.exists())
    }

    @Test
    fun aPartThatEndsEarlyGoesOn() {
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 100000-139999/200000\nContent-Length: 40000", data.copyOfRange(100_000, 140_000))
        val item = item(data.size.toLong())
        assertTrue(load(item, start = 100_000, length = 100_000, single = false).retry)
        answer("HTTP/1.1 206 Partial Content\nContent-Range: bytes 140000-199999/200000\nContent-Length: 60000", data.copyOfRange(140_000, 200_000))
        assertFalse(load(item, start = 100_000, length = 100_000, single = false).retry)
        assertArrayEquals(data.copyOfRange(100_000, 200_000), done.readBytes())
    }

    @Test
    fun aWorkerOfAnEarlierStartWritesNothing() {
        answer("HTTP/1.1 200 OK\nContent-Length: ${data.size}", data)
        val item = item()
        item.run = 2
        load(item)
        assertFalse(part.exists())
        assertFalse(done.exists())
    }
}
