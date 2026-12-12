package ch.opumlabs.opumbrowser.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [VideoType.opensInPlayer]: known videos and streams open in the video player, the rest keeps the preview window. */
class VideoTypeTest {
    private fun opens(url: String?, mime: String? = null, addressType: String? = null) = VideoType.opensInPlayer(url, mime, addressType)

    @Test
    fun videosAndStreamsDo() {
        assertTrue(opens("https://example.org/a.mp4", null, "video/mp4"))
        assertTrue(opens("https://example.org/master.m3u8?token=1"))
        assertTrue(opens("https://example.org/list.mpd"))
        assertTrue(opens("https://example.org/watch", "video/mp4"))
        assertTrue(opens("https://example.org/watch", "application/vnd.apple.mpegurl"))
        assertTrue(opens("m3fake:https://example.org/12.html"))
    }

    @Test
    fun aTypeThatSaysNothingLeavesItToTheAddress() {
        assertTrue(opens("https://example.org/a.mp4", "application/octet-stream", "video/mp4"))
        assertFalse(opens("https://example.org/a.zip", "application/octet-stream"))
    }

    @Test
    fun picturesAudioBlobsAndUnknownDoNot() {
        assertFalse(opens("https://example.org/a.jpg", null, "image/jpeg"))
        assertFalse(opens("https://example.org/a.mp3", "audio/mpeg", "audio/mpeg"))
        assertFalse(opens("https://example.org/a.mp4", "image/webp", "video/mp4"))
        assertFalse(opens("blob:https://example.org/1", "video/mp4"))
        assertFalse(opens("blob:https://example.org/1", "blob:"))
        assertFalse(opens("https://example.org/watch"))
        assertFalse(opens(null))
    }
}
