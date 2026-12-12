package ch.opumlabs.opumbrowser.ui.discover

import ch.opumlabs.opumbrowser.ui.settings.SettingsPage
import ch.opumlabs.opumbrowser.web.TryIt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cards of the Discover page: complete, unique, and leading somewhere. */
class FeatureTest {
    private val pages = SettingsPage::class.java.fields.filter { it.type == Int::class.java }.map { it.getInt(null) }.toSet()

    @Test
    fun everyCardHasItsOwnTitleAndText() {
        val all = Feature.entries
        assertTrue(all.all { it.title != 0 && it.text != 0 })
        assertEquals(all.size, all.map { it.title }.toSet().size)
        assertEquals(all.size, all.map { it.text }.toSet().size)
    }

    @Test
    fun everyGroupHasCards() {
        assertEquals(FeatureGroup.entries.toSet(), Feature.entries.map { it.group }.toSet())
        // the page lists them group by group: the list is in that order too
        assertEquals(Feature.entries.toList(), Feature.entries.sortedBy { it.group })
    }

    @Test
    fun everyButtonLeadsSomewhere() {
        for (feature in Feature.entries) when (val control = feature.control) {
            is FeatureControl.OnOff -> assertTrue(feature.name, control.page in pages && control.page != SettingsPage.DISCOVER)
            is FeatureControl.SetUp -> assertTrue(feature.name, control.page in pages && control.page != SettingsPage.DISCOVER)
            is FeatureControl.Try -> assertTrue(feature.name, (control.action > 0 || control.action == TryIt.LONG_SHOT) && (control.page == 0 || control.page in pages))
            is FeatureControl.ItsList -> {}
        }
    }

    @Test
    fun newCardsAreToldOnlyToThoseWhoKnowTheOthers() {
        assertEquals(Feature.NEWEST, Feature.entries.maxOf { it.since })
        assertTrue(Feature.entries.all { it.since >= 1 })
        // an install from before the page: a dot, but not a label on every card
        assertTrue(Feature.anyUnseen(0))
        assertTrue(Feature.entries.none { it.isNew(0) })
        // up to date, as a new install is
        assertFalse(Feature.anyUnseen(Feature.NEWEST))
        assertTrue(Feature.entries.none { it.isNew(Feature.NEWEST) })
    }

    @Test
    fun theDrawingsLoopStartsAndEndsStill() {
        for (end in listOf(0f, 1f)) with(SketchTime(end)) {
            assertEquals(1f, again(0.2f, 0.9f), 0.001f)
            assertEquals(0f, hump(0f, 0.2f, 0.6f, 1f), 0.001f)
            assertEquals(0f, swing(3), 0.001f)
        }
        assertEquals(0f, SketchTime(0.15f).again(0.2f, 0.9f), 0.001f)
        assertEquals(1f, SketchTime(0.4f).hump(0f, 0.2f, 0.6f, 1f), 0.001f)
    }
}
