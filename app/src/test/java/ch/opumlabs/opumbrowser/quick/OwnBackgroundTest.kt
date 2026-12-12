package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.pref.FeatureSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The picture of the day gives the user's own background back when it is turned off; and the tab bar's first place. */
class OwnBackgroundTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun files() = listOf(File(folder.root, "back.jpg"), File(folder.root, "nor_land.jpg"))

    @Test
    fun theOwnPictureComesBack() {
        val files = files()
        files.forEach { it.writeText("own " + it.name) }
        DailyPicture.keepOwnFiles(files, inUse = true)
        files.forEach { it.writeText("daily") }
        assertTrue(DailyPicture.restoreOwnFiles(files))
        files.forEach { assertEquals("own " + it.name, it.readText()) }
        assertFalse("only once", DailyPicture.restoreOwnFiles(files))
    }

    @Test
    fun anOlderPictureDoesNotComeBack() {
        val files = files()
        files.forEach { it.writeText("old") }
        DailyPicture.keepOwnFiles(files, inUse = true)
        // then "Not used" was chosen, later the picture of the day again
        DailyPicture.keepOwnFiles(files, inUse = false)
        assertFalse(DailyPicture.restoreOwnFiles(files))
    }

    @Test
    fun theTabBarStartsNextToTheAddress() {
        assertEquals(2, FeatureSwitch.firstTabBarPlace(noTopBar = false, topBarMovedDown = false))
        assertEquals(3, FeatureSwitch.firstTabBarPlace(noTopBar = true, topBarMovedDown = false))
        assertEquals(3, FeatureSwitch.firstTabBarPlace(noTopBar = false, topBarMovedDown = true))
    }
}
