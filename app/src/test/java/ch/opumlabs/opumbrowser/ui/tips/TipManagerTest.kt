package ch.opumlabs.opumbrowser.ui.tips

import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The rules of when tips come (settings changed in memory only: no context). */
class TipManagerTest {

    @Before
    fun setUp() {
        ReadSettings.editLocal { set(ReadSettings.tipsOn, true); set(ReadSettings.tipsSeen, ""); set(ReadSettings.tipSessions, 0) }
        SyncSettings.editLocal { set(SyncSettings.splash, false) }
        TipManager.newProcessForTest()
        TipManager.sessionStarted(null)
    }

    private fun load(n: Int, tabs: Int = 1): Tip? {
        var tip: Tip? = null
        repeat(n) { tip = TipManager.onPageLoaded("https://example.com/$it/${System.nanoTime()}", tabs) }
        return tip
    }

    @Test
    fun firstTipAfterThreePagesThenNoMoreThisStart() {
        assertNull(load(2))
        val tip = load(1)
        assertEquals(Tip.HOLD_BUTTONS, tip)
        TipManager.shown(null, tip!!)
        assertNull(load(5, tabs = 3))
    }

    @Test
    fun tabsTipWhenTwoTabsAreOpen() {
        assertEquals(Tip.TABS, load(3, tabs = 2))
    }

    @Test
    fun laterTipsWaitForLaterStarts() {
        TipManager.shown(null, Tip.HOLD_BUTTONS)
        TipManager.shown(null, Tip.TABS)
        TipManager.newProcessForTest(); TipManager.sessionStarted(null) // 2nd start
        assertEquals(Tip.CUSTOMIZE, load(3))
        TipManager.shown(null, Tip.CUSTOMIZE)
        TipManager.newProcessForTest(); TipManager.sessionStarted(null) // 3rd start
        assertEquals(Tip.INCOGNITO, load(3))
    }

    @Test
    fun sameUrlCountsOnceAndOffMeansNever() {
        repeat(5) { TipManager.onPageLoaded("https://same.example/", 1) }
        assertNull(TipManager.onPageLoaded("https://same.example/", 1))
        ReadSettings.editLocal { set(ReadSettings.tipsOn, false) }
        assertNull(load(5))
        assertNull(TipManager.forEvent(Tip.EDGE_SWIPE))
    }

    @Test
    fun eventTipOnceAndSettingsTipOnSecondVisit() {
        assertEquals(Tip.EDGE_SWIPE, TipManager.forEvent(Tip.EDGE_SWIPE))
        TipManager.shown(null, Tip.EDGE_SWIPE)
        assertNull(TipManager.forEvent(Tip.EDGE_SWIPE))
        assertNull(TipManager.onSettingsOpened(null))
        assertEquals(Tip.SETTINGS_SEARCH, TipManager.onSettingsOpened(null))
        TipManager.shown(null, Tip.SETTINGS_SEARCH)
        assertNull(TipManager.onSettingsOpened(null))
        TipManager.reset(null)
        assertEquals(Tip.EDGE_SWIPE, TipManager.forEvent(Tip.EDGE_SWIPE))
    }

    @Test
    fun nothingDuringTheSetupWizard() {
        SyncSettings.editLocal { set(SyncSettings.splash, true) }
        assertNull(load(5))
    }

    @Test
    fun pendingEventTipHoldsBackAmbientTips() {
        assertEquals(Tip.EDGE_SWIPE, TipManager.forEvent(Tip.EDGE_SWIPE))
        assertNull(load(5))
        TipManager.shown(null, Tip.EDGE_SWIPE)
        assertEquals(Tip.HOLD_BUTTONS, load(1))
    }

    @Test
    fun rateTipWaitsForTwoWeeksAndFiveStarts() {
        for (t in listOf(Tip.HOLD_BUTTONS, Tip.TABS, Tip.CUSTOMIZE, Tip.INCOGNITO, Tip.DISCOVER)) TipManager.shown(null, t)
        repeat(3) { TipManager.newProcessForTest(); TipManager.sessionStarted(null) } // 4th start
        assertNull(rateLoad(3, days = 30))
        TipManager.newProcessForTest(); TipManager.sessionStarted(null) // 5th start
        assertNull(rateLoad(3, days = TipManager.RATE_DAYS - 1L))
        TipManager.newProcessForTest(); TipManager.sessionStarted(null)
        assertEquals(Tip.RATE, rateLoad(3, days = TipManager.RATE_DAYS.toLong()))
        TipManager.shown(null, Tip.RATE)
        TipManager.newProcessForTest(); TipManager.sessionStarted(null)
        assertNull(rateLoad(5, days = 100))
    }

    @Test
    fun discoverTipWaitsForThreeDaysAndFourStarts() {
        for (t in listOf(Tip.HOLD_BUTTONS, Tip.TABS, Tip.CUSTOMIZE, Tip.INCOGNITO)) TipManager.shown(null, t)
        repeat(2) { TipManager.newProcessForTest(); TipManager.sessionStarted(null) } // 3rd start
        assertNull(rateLoad(3, days = 30))
        TipManager.newProcessForTest(); TipManager.sessionStarted(null) // 4th start
        assertNull(rateLoad(3, days = TipManager.DISCOVER_DAYS - 1L))
        assertEquals(Tip.DISCOVER, rateLoad(3, days = TipManager.DISCOVER_DAYS.toLong()))
        // the page was opened without the tip
        TipManager.markSeen(null, Tip.DISCOVER)
        assertNull(rateLoad(3, days = TipManager.DISCOVER_DAYS.toLong()))
    }

    private fun rateLoad(n: Int, days: Long): Tip? {
        var tip: Tip? = null
        repeat(n) { tip = TipManager.onPageLoaded("https://example.com/r$it/${System.nanoTime()}", 1, days) }
        return tip
    }
}
