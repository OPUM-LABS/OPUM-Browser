package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.down.MediaArrange.Entry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The media list: what a playlist says, which entries are parts of another, and the order. */
class MediaArrangeTest {
    private val base = "https://v.example.org/hls/"
    private val master = StreamInfo.parse(
        """
        #EXTM3U
        #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="English, stereo",URI="sound.m3u8"
        #EXT-X-STREAM-INF:BANDWIDTH=1143754,CODECS="avc1.64001f,mp4a.40.2",RESOLUTION=854x480
        x-480.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=3128998,RESOLUTION=1920x1080,FRAME-RATE=30
        x-1080.m3u8
        """, base + "master.m3u8",
    )!!

    private fun stream(file: String, seconds: Int, end: Boolean = true) = StreamInfo.parse(
        "#EXTM3U\n#EXT-X-MAP:URI=\"$file\",BYTERANGE=\"700@0\"\n#EXTINF:$seconds.0,\n$file\n" + if (end) "#EXT-X-ENDLIST" else "", base + "s.m3u8",
    )!!

    @Test
    fun readsPlaylists() {
        assertEquals(listOf(480, 1080), master.variants.map { it.height })
        assertEquals(base + "x-480.m3u8", master.variants[0].url)
        assertEquals(listOf(base + "sound.m3u8"), master.audio)
        assertFalse(master.live)
        val one = stream("x-480.mp4", 90)
        assertEquals(90.0, one.seconds, 0.01)
        assertEquals(setOf(base + "x-480.mp4"), one.files)
        assertFalse(one.live)
        assertTrue(stream("x.mp4", 6, end = false).live)
        assertNull(StreamInfo.parse("<html></html>", base))
        assertNull(StreamInfo.parse("#EXTM3U", base))
    }

    @Test
    fun oneVideoIsOneRow() {
        val rows = MediaArrange.arrange(
            listOf(
                Entry(base + "x-480-frag.mp4", StreamInfo(size = 400_000_000)),
                Entry(base + "x-480.m3u8?ticket=1", stream("x-480-frag.mp4", 2700)),
                Entry(base + "master.m3u8", master),
                Entry(base + "x-1080.m3u8", stream("x-1080-frag.mp4", 2700)),
            ),
        )
        val shown = rows.filter { !it.part }
        assertEquals(listOf(2), shown.map { it.from })
        assertTrue(shown[0].allQualities)
        assertEquals(1080, shown[0].height)
        assertEquals(2700, shown[0].seconds)
        assertEquals(setOf(480, 1080), rows.filter { it.part }.map { it.height }.toSet())
    }

    @Test
    fun theLongestComesFirst() {
        val rows = MediaArrange.arrange(
            listOf(
                Entry(base + "ad.m3u8", stream("ad.ts", 15)),
                Entry(base + "unknown.mp4", null),
                Entry(base + "film.m3u8", stream("film.ts", 5400)),
                Entry(base + "trailer_720p.mp4", StreamInfo(size = 30_000_000)),
                Entry(base + "de.vtt", null, other = true),
                Entry(base + "song.mp3", StreamInfo(size = 900_000_000), audio = true),
            ),
        )
        assertEquals(listOf(2, 3, 1, 0, 5, 4), rows.map { it.from })
        assertTrue(rows.none { it.part })
        assertEquals(720, rows[1].height)
    }

    @Test
    fun theSameAddressTwiceIsShownOnce() {
        val rows = MediaArrange.arrange(
            listOf(
                Entry(base + "a.m3u8?t=1", stream("a.ts", 60)), Entry(base + "a.m3u8?t=2", stream("a.ts", 60)),
                // the same path, another video
                Entry(base + "get.mp4?id=1", StreamInfo(size = 5_000)), Entry(base + "get.mp4?id=2", StreamInfo(size = 6_000)),
            ),
        )
        assertEquals(listOf(1), rows.filter { it.part }.map { it.from })
    }

    @Test
    fun aWrongGuessIsFolded() {
        val rows = MediaArrange.arrange(listOf(Entry("m3fake:https://example.org/one.html", StreamInfo(nothing = true)), Entry(base + "a.m3u8", stream("a.ts", 60))))
        assertEquals(listOf(1), rows.filter { !it.part }.map { it.from })
    }

    @Test
    fun somethingIsAlwaysShown() {
        // two playlists that name each other
        val a = StreamInfo(files = setOf(base + "b.m3u8")); val b = StreamInfo(files = setOf(base + "a.m3u8"))
        assertTrue(MediaArrange.arrange(listOf(Entry(base + "a.m3u8", a), Entry(base + "b.m3u8", b))).none { it.part })
    }

    @Test
    fun numbersInNamesAreNotAlwaysAQuality() {
        fun height(name: String) = MediaArrange.arrange(listOf(Entry(base + name, null)))[0].height
        assertEquals(1080, height("clip-1080.mp4"))
        assertEquals(720, height("clip_720p_x.mp4"))
        assertEquals(0, height("8de7-640749da8555.mp4"))
        assertEquals(0, height("21480.mp4"))
        assertEquals(0, height("480abc.mp4"))
    }
}
