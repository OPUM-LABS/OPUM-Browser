package ch.opumlabs.opumbrowser.flows

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * A tiny HTTP server inside the test process, so the flow tests load real pages without a network or a computer.
 * [pages] maps a path ("/article.html") to its HTML, [pdfs] a path to a PDF file; anything else is a 404. Every page sets
 * the cookie "seen=1"; a PDF is only given to who sends it back. [files] are downloads, open to all. Call [stop] in the test's @After.
 */
class TestServer(private val pages: Map<String, String>, private val pdfs: Map<String, ByteArray> = emptyMap(), private val files: Map<String, ByteArray> = emptyMap()) {
    private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    @Volatile private var running = true

    /** Paths requested so far, in order. */
    val requests: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())

    val port: Int get() = socket.localPort

    fun url(path: String) = "http://127.0.0.1:$port$path"

    init {
        thread(isDaemon = true, name = "TestServer") {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                thread(isDaemon = true) {
                    try {
                        serve(client)
                    } catch (_: java.io.IOException) {
                        // the browser has read enough: it asks for a file's size and hangs up
                    }
                }
            }
        }
    }

    private fun serve(client: Socket) {
        client.use {
            val reader = BufferedReader(InputStreamReader(it.getInputStream()))
            val path = reader.readLine()?.split(" ")?.getOrNull(1)?.substringBefore('?') ?: return
            requests.add(path)
            var seen = false
            while (true) {
                val header = reader.readLine() ?: break
                if (header.isEmpty()) break
                if (header.startsWith("cookie:", ignoreCase = true) && header.contains("seen=1")) seen = true
            }
            val body = pages[path]
            val pdf = pdfs[path].takeIf { seen }
            val file = files[path]
            val bytes = file ?: pdf ?: (body ?: "not found").toByteArray()
            val status = if (body == null && pdf == null && file == null) "404 Not Found" else "200 OK"
            val type = if (file != null) "application/octet-stream" else if (pdf != null) "application/pdf" else "text/html; charset=utf-8"
            val head = "HTTP/1.1 $status\r\nContent-Type: $type\r\nSet-Cookie: seen=1; Path=/\r\nCache-Control: no-store\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            it.getOutputStream().apply {
                write(head.toByteArray())
                write(bytes)
                flush()
            }
        }
    }

    fun stop() {
        running = false
        try {
            socket.close()
        } catch (_: Exception) {
        }
    }

    companion object {
        /** A page with a title, a heading and enough paragraphs for the reader to pick up. */
        fun article(title: String, paragraphs: Int = 12): String = buildString {
            append("<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width\"><title>")
            append(title).append("</title></head><body><article><h1>").append(title).append("</h1>")
            repeat(paragraphs) { i ->
                append("<p>Paragraph ").append(i + 1)
                append(": the quick brown fox jumps over the lazy dog while the test keeps writing enough text to read.</p>")
            }
            append("</article></body></html>")
        }
    }
}
