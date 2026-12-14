package ch.opumlabs.opumbrowser.ui.viewer

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * One row of a text on screen: the characters [start] until [end]. A row is a whole line ([number], from 1), or a part
 * of a very long one; only the line's first part has [first] (it shows the number).
 */
class TextRow(val number: Int, val start: Int, val end: Int, val first: Boolean)

/**
 * A text cut into the rows the text viewer and the page source show ([TextPane]): a line stays in one piece (it was cut
 * after about 80 characters before 2026-12-14, which broke paragraphs in the middle); only a line longer than
 * [ROW_MAX], such as a page's whole script on one line, is shown in parts so that scrolling stays smooth.
 */
object TextRows {
    const val ROW_MAX = 1500

    /** Pieces read aloud at once are about this long at most. */
    const val SPEECH_MAX = 240

    fun split(text: String): List<TextRow> {
        val rows = ArrayList<TextRow>()
        var start = 0
        var number = 1
        while (start <= text.length) {
            var end = start
            while (end < text.length && text[end] != '\n' && text[end] != '\r') end++
            var from = start
            do {
                val to = if (end - from <= ROW_MAX) end else cutAt(text, from, from + ROW_MAX)
                rows.add(TextRow(number, from, to, from == start))
                from = to
            } while (from < end)
            number++
            start = end + if (end + 1 < text.length && text[end] == '\r' && text[end + 1] == '\n') 2 else 1
            // the line break at the very end starts no further line
            if (start == text.length) break
        }
        return rows
    }

    /** The best place up to [limit] to cut: after a sentence, else after a space, else right there (never in a pair). */
    private fun cutAt(text: String, from: Int, limit: Int): Int {
        val half = from + (limit - from) / 2
        for (i in limit - 1 downTo half) if (text[i] == ' ' && text[i - 1] in SENTENCE_ENDS) return i + 1
        for (i in limit - 1 downTo half) if (text[i] == ' ') return i + 1
        return if (text[limit - 1].isHighSurrogate()) limit - 1 else limit
    }

    /** The row that holds character [offset]. */
    fun rowAt(rows: List<TextRow>, offset: Int): Int {
        var low = 0
        var high = rows.size - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (rows[middle].start <= offset) low = middle else high = middle - 1
        }
        return low
    }

    /** Where [query] stands in [text] (upper and lower case alike), at most [limit] places. */
    fun find(text: String, query: String, limit: Int = 10_000): IntArray {
        if (query.isEmpty()) return IntArray(0)
        val found = ArrayList<Int>()
        var at = text.indexOf(query, 0, ignoreCase = true)
        while (at >= 0 && found.size < limit) {
            found.add(at)
            at = text.indexOf(query, at + query.length, ignoreCase = true)
        }
        return found.toIntArray()
    }

    /** The next piece to read aloud from [from] on: a sentence, or a part of a long one; null at the end. */
    fun speech(text: String, from: Int): IntRange? {
        var start = from
        while (start < text.length && text[start].isWhitespace()) start++
        if (start >= text.length) return null
        var end = start
        while (end < text.length && text[end] != '\n' && text[end] != '\r') {
            if (text[end] in FULL_STOPS) { end++; return start until end }
            if (text[end] in SENTENCE_ENDS && end + 1 < text.length && text[end + 1].isWhitespace()) { end++; return start until end }
            if (end - start >= SPEECH_MAX) return start until cutAt(text, start, end)
            end++
        }
        return start until end
    }

    /** The start of the piece read before the one at [from]. */
    fun speechBefore(text: String, from: Int): Int {
        // from a little earlier, at a line's start, piece by piece until the one before
        var start = (from - 2 * SPEECH_MAX).coerceAtLeast(0)
        while (start > 0 && text[start - 1] != '\n' && from - start < 4 * ROW_MAX) start--
        var last = start
        var next = speech(text, start)
        while (next != null && next.first < from) {
            last = next.first
            next = speech(text, next.last + 1)
        }
        return last
    }

    /**
     * [bytes] as text: by its byte order mark, as UTF-8 when it is valid, else as [guess] says (its detector's name for
     * the character set), else as Western European.
     */
    fun decode(bytes: ByteArray, guess: (ByteArray) -> String?): String {
        val marked = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> Pair(StandardCharsets.UTF_8, 3)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Pair(StandardCharsets.UTF_16LE, 2)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Pair(StandardCharsets.UTF_16BE, 2)
            else -> null
        }
        if (marked != null) return String(bytes, marked.second, bytes.size - marked.second, marked.first)
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            // another character set
        }
        val name = guess(bytes)
        val charset = try { if (name.isNullOrEmpty()) null else Charset.forName(name) } catch (_: Exception) { null }
        return String(bytes, charset ?: Charset.forName("windows-1252"))
    }

    private const val SENTENCE_ENDS = ".!?…:;"
    private const val FULL_STOPS = "。！？"
}

/** What a piece of a page's source is, for its colour. */
enum class InkKind { TAG, NAME, VALUE, COMMENT }

/** A coloured piece of source: the characters [start] until [end]. */
class Ink(val start: Int, val end: Int, val kind: InkKind)

/** Finds the tags, attribute names, values and comments of HTML and XML, in order; scripts and styles stay plain. */
object HtmlInk {

    fun of(text: String): List<Ink> {
        val inks = ArrayList<Ink>()
        var i = 0
        while (i < text.length) {
            val open = text.indexOf('<', i)
            if (open < 0 || open + 1 >= text.length) break
            if (text.startsWith("<!--", open)) {
                val close = text.indexOf("-->", open + 4).let { if (it < 0) text.length else it + 3 }
                inks.add(Ink(open, close, InkKind.COMMENT))
                i = close
                continue
            }
            val next = text[open + 1]
            if (!next.isLetter() && next != '/' && next != '!' && next != '?') { i = open + 1; continue }
            var at = open + 1
            while (at < text.length && !text[at].isWhitespace() && text[at] != '>' && !(text[at] == '/' && at > open + 1)) at++
            inks.add(Ink(open, at, InkKind.TAG))
            val name = text.substring(open + 1, at).lowercase()
            while (at < text.length && text[at] != '>') {
                val c = text[at]
                if (c == '"' || c == '\'') {
                    val close = text.indexOf(c, at + 1).let { if (it < 0) text.length else it + 1 }
                    inks.add(Ink(at, close, InkKind.VALUE))
                    at = close
                } else if (c == '=') {
                    at++
                    while (at < text.length && text[at].isWhitespace()) at++
                    if (at < text.length && text[at] != '"' && text[at] != '\'' && text[at] != '>') {
                        val from = at
                        while (at < text.length && !text[at].isWhitespace() && text[at] != '>') at++
                        inks.add(Ink(from, at, InkKind.VALUE))
                    }
                } else if (c.isWhitespace() || c == '/' || c == '?') {
                    at++
                } else {
                    val from = at
                    while (at < text.length && !text[at].isWhitespace() && text[at] != '=' && text[at] != '>' && text[at] != '/') at++
                    inks.add(Ink(from, at, InkKind.NAME))
                }
            }
            // a piece from the end of the tag's name on: "/>" or ">"
            if (at < text.length) {
                val from = if (text[at - 1] == '/' && at - 1 > open) at - 1 else at
                at++
                inks.add(Ink(from, at, InkKind.TAG))
            }
            i = at
            if (name == "script" || name == "style") {
                val close = text.indexOf("</$name", i, ignoreCase = true)
                i = if (close < 0) text.length else close
            }
        }
        return inks
    }

    /** The pieces of [inks] (in order) that touch the characters [start] until [end]. */
    fun inside(inks: List<Ink>, start: Int, end: Int): List<Ink> {
        var low = 0
        var high = inks.size
        while (low < high) {
            val middle = (low + high) / 2
            if (inks[middle].end <= start) low = middle + 1 else high = middle
        }
        var to = low
        while (to < inks.size && inks[to].start < end) to++
        return inks.subList(low, to)
    }
}
