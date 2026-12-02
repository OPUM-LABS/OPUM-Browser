package ch.opumlabs.opumbrowser.script

import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackInputStream
import java.io.Reader

class UnicodeReader(inputStream: InputStream?, defaultEncoding: String?) : Reader() {
    val reader: InputStreamReader

    init {
        val charset: String?
        val i: Int
        val bytes = ByteArray(4)
        val pushbackInputStream = PushbackInputStream(inputStream, 4)
        val read = pushbackInputStream.read(bytes, 0, 4)
        val b = bytes[0]
        if (b.toInt() == -17 && bytes[1].toInt() == -69 && bytes[2].toInt() == -65) {
            i = read - 3
            charset = "UTF-8"
        } else if (b.toInt() == -2 && bytes[1].toInt() == -1) {
            i = read - 2
            charset = "UTF-16BE"
        } else if (b.toInt() == -1 && bytes[1].toInt() == -2) {
            i = read - 2
            charset = "UTF-16LE"
        } else if (b.toInt() == 0 && bytes[1].toInt() == 0 && bytes[2].toInt() == -2 && bytes[3].toInt() == -1) {
            i = read - 4
            charset = "UTF-32BE"
        } else if (b.toInt() == -1 && bytes[1].toInt() == -2 && bytes[2].toInt() == 0 && bytes[3].toInt() == 0) {
            i = read - 4
            charset = "UTF-32LE"
        } else {
            charset = defaultEncoding
            i = read
        }
        if (i > 0) {
            pushbackInputStream.unread(bytes, read - i, i)
        } else if (i < -1) {
            pushbackInputStream.unread(bytes, 0, 0)
        }
        if (charset == null) {
            this.reader = InputStreamReader(pushbackInputStream)
        } else {
            this.reader = InputStreamReader(pushbackInputStream, charset)
        }
    }

    @Throws(IOException::class)  // java.io.Reader, java.io.Closeable, java.lang.AutoCloseable
    override fun close() {
        reader.close()
    }

    @Throws(IOException::class)
    override fun read(buffer: CharArray?, offset: Int, length: Int): Int {
        return reader.read(buffer, offset, length)
    }
}
