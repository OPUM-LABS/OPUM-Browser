package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.MainDownSvc.EncItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Media playlists: one key / IV entry per segment, following RFC 8216. */
class HlsMediaTest {
    private fun parse(text: String) = HlsMedia.parse(text.trimIndent().lines())

    private fun keyUri(keys: ArrayList<EncItem?>, index: Int): String? = DownSaveSplit.encItemAt(index, keys)?.keyUri

    @Test
    fun clearPlaylistHasNoKeys() {
        val p = parse(
            """
            #EXTM3U
            #EXTINF:6.0,
            a.ts
            #EXTINF:6.0,
            b.ts
            """,
        )
        assertEquals(listOf("a.ts", "b.ts"), p.segments)
        assertNull(p.keys)
        assertNull(p.ivs)
    }

    @Test
    fun keysFollowTheSegments() {
        val p = parse(
            """
            #EXTM3U
            #EXT-X-MEDIA-SEQUENCE:7
            #EXTINF:6.0,
            intro.ts
            #EXT-X-KEY:METHOD=AES-128,URI="k1.key",IV=0x0000000000000000000000000000ABCD
            #EXTINF:6.0,
            a.ts
            #EXTINF:6.0,
            a.ts
            #EXT-X-KEY:METHOD=AES-128,URI="k2.key"
            #EXTINF:6.0,
            b.ts
            #EXT-X-KEY:METHOD=NONE
            #EXTINF:6.0,
            ad.ts
            #EXT-X-KEY:METHOD=AES-128,URI="k1.key"
            #EXTINF:6.0,
            c.ts
            """,
        )
        assertEquals(listOf("intro.ts", "a.ts", "b.ts", "ad.ts", "c.ts"), p.segments)
        val keys = p.keys!!
        val ivs = p.ivs!!
        assertEquals(p.segments.size, keys.size)
        assertEquals(p.segments.size, ivs.size)
        // clear before the first key and after METHOD=NONE
        assertNull(keys[0])
        assertNull(keys[3])
        assertEquals("k1.key", keyUri(keys, 1))
        assertEquals("k2.key", keyUri(keys, 2))
        // a key used again shares the entry that fetches it
        assertSame(DownSaveSplit.encItemAt(1, keys), DownSaveSplit.encItemAt(4, keys))
        // the given IV, padded at the front
        assertArrayEquals(HlsMedia.ivBytes("0xABCD"), ivs[1]!!.fetched)
        assertEquals(0xCD.toByte(), ivs[1]!!.fetched!![15])
        assertEquals(0xAB.toByte(), ivs[1]!!.fetched!![14])
        // no IV: the media sequence number (7 + place; the dropped duplicate still counts)
        assertArrayEquals(HlsMedia.sequenceIv(10), ivs[2]!!.fetched)
        assertArrayEquals(HlsMedia.sequenceIv(12), ivs[4]!!.fetched)
        assertArrayEquals(HlsMedia.sequenceIv(10), DownSaveSplit.ivFor(2, ivs))
    }

    @Test
    fun initSegmentTakesAPlace() {
        val p = parse(
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="/k.key",IV=0x01
            #EXT-X-MAP:URI="init.mp4",BYTERANGE="700@0"
            #EXTINF:6.0,
            s1.m4s
            """,
        )
        assertEquals(2, p.segments.size)
        assertEquals("s1.m4s", p.segments[1])
        assertEquals(2, p.keys!!.size)
        assertEquals("k.key", keyUri(p.keys!!, 1))
    }

    @Test
    fun ivValues() {
        val one = ByteArray(16).also { it[15] = 1 }
        assertArrayEquals(one, HlsMedia.sequenceIv(1))
        assertArrayEquals(one, HlsMedia.ivBytes("0x00000000000000000000000000000001"))
        assertArrayEquals(one, HlsMedia.ivBytes("0X1"))
        assertNull(HlsMedia.ivBytes("0xZZ"))
        assertNull(HlsMedia.ivBytes(null))
        assertEquals("a,b", HlsMedia.attr("#EXT-X-KEY:METHOD=AES-128,URI=\"a,b\",IV=0x1", "URI"))
        assertEquals("0x1", HlsMedia.attr("#EXT-X-KEY:METHOD=AES-128,URI=\"a,b\",IV=0x1", "IV"))
        assertNull(HlsMedia.attr("#EXT-X-KEY:METHOD=NONE", "URI"))
    }
}
