package ch.opumlabs.opumbrowser.subtitle

import org.junit.Assert.assertEquals
import org.junit.Test

/** SubRip SRT: gaps in the numbering, a last cue without a closing empty line. */
class FormatSRTTest {
    private fun parse(text: String): List<Pair<Long, String?>> =
        Subtitle.parse(4, text.byteInputStream(), "UTF-8") { false }?.firstOrNull().orEmpty().map { it.start to it.text }

    @Test
    fun cuesAfterANumberingGapAreRead() {
        val file = "1\n00:00:01,000 --> 00:00:02,000\nOne\n\n" +
            "2\n00:00:03,000 --> 00:00:04,000\nTwo\n\n" +
            "4\n00:00:05,000 --> 00:00:06,000\nFour\n\n" +
            "4\n00:00:07,000 --> 00:00:08,000\nFour again\n\n"
        assertEquals(
            listOf(
                1000L to "One", 2000L to null,
                3000L to "Two", 4000L to null,
                5000L to "Four", 6000L to null,
                7000L to "Four again", 8000L to null,
            ),
            parse(file),
        )
    }

    @Test
    fun lastCueWithoutClosingEmptyLineIsKept() {
        val file = "1\r\n00:00:01,000 --> 00:00:02,500\r\nFirst\r\n\r\n2\r\n00:00:03,000 --> 00:00:04,000\r\nLast\r\nline"
        assertEquals(
            listOf(1000L to "First", 2500L to null, 3000L to "Last<br />line", 4000L to null),
            parse(file),
        )
    }

    @Test
    fun lastVttCueWithoutClosingEmptyLineIsKept() {
        val file = "WEBVTT\n\n00:01.000 --> 00:02.000\nOnly"
        assertEquals(
            listOf(1000L to "Only", 2000L to null),
            Subtitle.parse(9, file.byteInputStream(), "UTF-8") { false }?.firstOrNull().orEmpty().map { it.start to it.text },
        )
    }
}
