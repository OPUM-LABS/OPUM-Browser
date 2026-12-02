package ch.opumlabs.opumbrowser.ui.state

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [AppState]: dark UI = theme dark or an open full-screen overlay; the flow follows; dark web is separate. */
class AppStateTest {
    @After
    fun tearDown() {
        AppState.setThemeDark(false)
        AppState.setOverlayDark(false)
        AppState.darkWeb = false
    }

    @Test
    fun themeDarkReachesTheFlow() {
        AppState.setThemeDark(true)
        assertTrue(AppState.darkUi)
        assertTrue(AppState.darkUiFlow.value)
        AppState.setThemeDark(false)
        assertFalse(AppState.darkUiFlow.value)
    }

    @Test
    fun overlayKeepsDarkUntilClosedWhateverTheTheme() {
        AppState.setOverlayDark(true)
        assertTrue(AppState.darkUi)
        // a theme change while the overlay is open does not end its dark mode
        AppState.setThemeDark(false)
        assertTrue(AppState.darkUi)
        AppState.setOverlayDark(false)
        assertFalse(AppState.darkUi)
    }

    @Test
    fun closingTheOverlayKeepsADarkTheme() {
        AppState.setThemeDark(true)
        AppState.setOverlayDark(true)
        AppState.setOverlayDark(false)
        assertTrue(AppState.darkUi)
    }

    @Test
    fun darkWebIsSeparateFromDarkUi() {
        AppState.darkWeb = true
        assertFalse(AppState.darkUi)
        assertTrue(AppState.darkWeb)
    }
}
