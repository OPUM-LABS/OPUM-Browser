package ch.opumlabs.opumbrowser.highlight

/** One marked passage of a page. */
data class Highlight(
    val id: Long,
    val url: String,
    val title: String,
    /** The marked text, spaces folded. */
    val quote: String,
    /** Text just before and after it (to tell equal passages apart), spaces folded. */
    val prefix: String,
    val suffix: String,
    /** One of [HighlightText.COLORS]. */
    val color: Int,
    val note: String?,
    val added: Long,
    /** The page was open and the passage was not on it any more. */
    val missing: Boolean,
)

/** Where a passage is in a page's text: [start] until [end] (characters of the text the page script read). */
data class HighlightPlace(val id: Long, val start: Int, val end: Int, val color: Int, val note: Boolean)

/**
 * Highlights' plain parts, without the database or a page (unit-tested): folding spaces, keeping a new passage, finding
 * passages again in a page's text, and the Markdown export.
 *
 * The page script reads a page's text as all its text nodes one after the other (scripts and styles left out); the
 * same text is used to keep a passage and to find it again, so the two always agree on what is "before" and "after".
 */
object HighlightText {
    /** Colours, in the order of the sheet: yellow, green, blue, pink. */
    const val COLORS = 4

    /** Characters of text kept before and after a passage. */
    const val CONTEXT = 48

    /** The longest passage kept (characters, folded). */
    const val MAX_QUOTE = 5000

    /** The same spaces as JavaScript's `\s`, so the page script and this code fold alike. */
    fun isSpace(c: Char): Boolean = when (c) {
        ' ', '\t', '\n', '\r', '\u000B', '\u000C', ' ', ' ', ' ', ' ', ' ', ' ', '　', '﻿' -> true
        else -> c in ' '..' '
    }

    /** [text] with every run of spaces as one " ", trimmed. */
    fun fold(text: String): String = folded(text).text.trim()

    /** A page's text with spaces folded (not trimmed), and where each of its characters came from in [original]. */
    class Folded(val text: String, private val from: IntArray, private val length: Int) {
        /** The original index of folded character [i]; the original length for [i] at the end. */
        fun original(i: Int): Int = if (i >= from.size) length else from[i]
    }

    fun folded(original: String): Folded {
        val out = StringBuilder(original.length)
        val from = IntArray(original.length)
        var n = 0
        var inSpace = false
        for (i in original.indices) {
            val c = original[i]
            if (isSpace(c)) {
                if (inSpace) continue
                inSpace = true
                out.append(' ')
            } else {
                inSpace = false
                out.append(c)
            }
            from[n++] = i
        }
        return Folded(out.toString(), from.copyOf(n), original.length)
    }

    /** A new passage as kept: its text and the text around it, folded and cut; null when nothing is marked. */
    fun anchor(quote: String, before: String, after: String): Triple<String, String, String>? {
        val q = fold(quote).take(MAX_QUOTE)
        if (q.isEmpty()) return null
        return Triple(q, fold(before).takeLast(CONTEXT), fold(after).take(CONTEXT))
    }

    /** Text without spaces (context is compared without them: a line break may sit anywhere in a page). */
    private fun solid(text: String): String = buildString(text.length) { for (c in text) if (!isSpace(c)) append(c) }

    /** How many characters [a] and [b] share at their ends ([fromEnd]) or starts. */
    private fun shared(a: String, b: String, fromEnd: Boolean): Int {
        var n = 0
        val max = minOf(a.length, b.length)
        while (n < max) {
            val x = if (fromEnd) a[a.length - 1 - n] else a[n]
            val y = if (fromEnd) b[b.length - 1 - n] else b[n]
            if (x != y) break
            n++
        }
        return n
    }

    /**
     * Where [h] is in [page] (folded), as original indices; null when it is not there. An exact match wins over one that
     * differs in upper / lower case; among equal matches the one whose surroundings fit best.
     */
    fun find(page: Folded, h: Highlight): IntRange? {
        val quote = h.quote.trim()
        if (quote.isEmpty()) return null
        val text = page.text
        val prefix = solid(h.prefix)
        val suffix = solid(h.suffix)
        for (ignoreCase in booleanArrayOf(false, true)) {
            var best = -1
            var bestScore = -1
            var at = text.indexOf(quote, 0, ignoreCase)
            while (at >= 0) {
                val end = at + quote.length
                val before = solid(text.substring(maxOf(0, at - CONTEXT * 2), at))
                val after = solid(text.substring(end, minOf(text.length, end + CONTEXT * 2)))
                val score = shared(before, prefix, true) + shared(after, suffix, false)
                if (score > bestScore) {
                    best = at
                    bestScore = score
                    if (score >= prefix.length + suffix.length) break
                }
                at = text.indexOf(quote, at + 1, ignoreCase)
            }
            if (best >= 0) {
                val start = page.original(best)
                val end = page.original(best + quote.length - 1) + 1
                return start until end
            }
        }
        return null
    }

    /** Where each of [list] is in a page's [text]; overlapping ones after the first are left out. Also the ids not found. */
    fun place(text: String, list: List<Highlight>): Pair<List<HighlightPlace>, List<Long>> {
        val page = folded(text)
        val found = ArrayList<HighlightPlace>()
        val missing = ArrayList<Long>()
        for (h in list) {
            val range = find(page, h)
            if (range == null) {
                missing.add(h.id)
                continue
            }
            val start = range.first
            val end = range.last + 1
            if (found.any { start < it.end && it.start < end }) continue
            found.add(HighlightPlace(h.id, start, end, h.color.coerceIn(0, COLORS - 1), !h.note.isNullOrBlank()))
        }
        return found.sortedBy { it.start } to missing
    }

    /** The places as the page script's argument: `[[id,start,end,color,note],…]`. */
    fun placesJson(places: List<HighlightPlace>): String =
        places.joinToString(",", "[", "]") { "[${it.id},${it.start},${it.end},${it.color},${if (it.note) 1 else 0}]" }

    /** All [list] as Markdown: one section per page (title, address), each passage quoted, its note below. */
    fun markdown(list: List<Highlight>): String = buildString {
        for ((url, group) in list.groupBy { it.url }) {
            if (isNotEmpty()) append('\n')
            append("## ").append(group.first().title.ifBlank { url }).append('\n')
            append(url).append('\n')
            for (h in group) {
                append('\n')
                append("> ").append(h.quote.replace("\n", " ")).append('\n')
                h.note?.trim()?.takeIf { it.isNotEmpty() }?.let { append('\n').append(it).append('\n') }
            }
        }
    }
}
