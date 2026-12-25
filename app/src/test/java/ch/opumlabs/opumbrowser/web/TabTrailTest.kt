package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.pref.store.MainSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** This tab's history: which titles are shown, and the hold presets of Back and Forward that moved to it. */
class TabTrailTest {
    @Test
    fun aTitleThatIsOnlyTheAddressIsNone() {
        assertEquals("Matterhorn", titleOf(" Matterhorn ", "https://example.org/m"))
        assertNull(titleOf("https://example.org/m", "https://example.org/m"))
        assertNull(titleOf("example.org/m", "https://example.org/m"))
        assertNull(titleOf("example.org", "https://example.org/"))
        assertNull(titleOf("", "https://example.org/"))
        assertNull(titleOf(null, "https://example.org/"))
    }

    @Test
    fun onlyTheOldPresetsMove() {
        assertEquals("86,86,44,45,70,65", MainSettings.movedLongs("3,3,44,45,70,65"))
        assertEquals("86,86,51,70,65", MainSettings.movedLongs("3,3,51,70,65"))
        // the user's own choice stays
        assertEquals("3,4,44,45,70,65", MainSettings.movedLongs("3,4,44,45,70,65"))
        assertEquals("", MainSettings.movedLongs(null))
    }
}
