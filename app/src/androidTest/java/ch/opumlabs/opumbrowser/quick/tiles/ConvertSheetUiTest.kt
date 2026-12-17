package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.theme.OpumTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The unit converter's sheet alone (2026-12-17): picking Time starts at hours to minutes, the unit chips convert, and
 * every change is handed back to be kept in the tile.
 */
@RunWith(AndroidJUnit4::class)
class ConvertSheetUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun timeConvertsAndIsKept() {
        var kept: Map<String, String> = emptyMap()
        compose.setContent { OpumTheme(darkTheme = false) { ConvertSheet(emptyMap(), onDismiss = {}, onSave = { kept = it }) } }
        compose.onNodeWithText(str(R.string.tile_convert_time)).performClick()
        compose.onNodeWithText(Convert.format(60.0) + " min").assertExists()
        compose.runOnIdle { assertEquals(mapOf("kind" to "time", "from" to "h", "to" to "min", "value" to "1"), kept) }

        // "to" row: the second chip with the day's label; one hour is a 24th of a day
        val day = str(R.string.tile_unit_day)
        compose.onAllNodes(androidx.compose.ui.test.hasText(day, substring = false))[1].performClick()
        compose.onNodeWithText(Convert.format(1.0 / 24) + " " + day).assertExists()
        compose.runOnIdle { assertEquals("d", kept["to"]) }
    }
}
