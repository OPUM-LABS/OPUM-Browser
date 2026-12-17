package ch.opumlabs.opumbrowser.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** WebVTT timing lines: cue settings after the end time, times without hours, named cues. */
class FormatVTTTest {
    private fun parse(text: String): List<Pair<Long, String?>> =
        Subtitle.parse(9, text.byteInputStream(), "UTF-8") { false }?.firstOrNull().orEmpty().map { it.start to it.text }

    @Test
    fun timesWithAndWithoutHours() {
        assertEquals(3_723_004, FormatVTT.time("01:02:03.004")?.ms)
        assertEquals(63_004, FormatVTT.time("01:03.004")?.ms)
        assertNull(FormatVTT.time("01:03"))
        assertNull(FormatVTT.time("intro"))
    }

    @Test
    fun settingsAfterTheEndTimeAreIgnored() {
        val caption = FormatVTT.timing("00:00:01.000 --> 00:00:04.500 align:start position:0%")
        assertEquals(1000, caption?.start?.ms)
        assertEquals(4500, caption?.end?.ms)
        assertNull(FormatVTT.timing("NOTE a comment"))
    }

    @Test
    fun cuesOfEveryKindAreRead() {
        val file = "WEBVTT\n\n" +
            "1\n00:00:01.000 --> 00:00:02.000\nNumbered\n\n" +
            "intro\n00:03.000 --> 00:04.000 line:90%\nNamed\n\n" +
            "NOTE skipped\n\n" +
            "00:05.000 --> 00:06.000\nPlain\nSecond line\n\n"
        assertEquals(
            listOf(
                1000L to "Numbered", 2000L to null,
                3000L to "Named", 4000L to null,
                5000L to "Plain<br />Second line", 6000L to null,
            ),
            parse(file),
        )
    }
}
