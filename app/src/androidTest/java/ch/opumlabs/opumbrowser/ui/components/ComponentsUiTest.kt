package ch.opumlabs.opumbrowser.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ch.opumlabs.opumbrowser.ui.theme.OpumTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI tests of shared components (2026-11-17), run on a device / emulator:
 * `./gradlew connectedDebugAndroidTest`. They render the components alone, without the app's activities or data.
 */
@RunWith(AndroidJUnit4::class)
class ComponentsUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun guideCardShowsTextAndCloses() {
        var closed = false
        compose.setContent { OpumTheme(darkTheme = false) { GuideCard("Test guide", onClose = { closed = true }) } }
        compose.onNodeWithText("Test guide").assertExists()
        compose.onNode(androidx.compose.ui.test.hasClickAction()).performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun settingSwitchRowToggles() {
        compose.setContent {
            OpumTheme(darkTheme = false) {
                var on by remember { mutableStateOf(false) }
                SettingSwitchRow(title = "Test switch", checked = on, onCheckedChange = { on = it })
            }
        }
        val row = compose.onNodeWithText("Test switch")
        row.assertExists()
        compose.onNode(androidx.compose.ui.test.isToggleable()).assertIsOff().performClick().assertIsOn()
    }

    /** At most that wide and centred, from the room it gets (not the window's width), also when the room changes. */
    @Test
    fun centredAtMostFollowsItsRoom() {
        var room by mutableStateOf(300.dp)
        compose.setContent {
            Box(Modifier.width(room).testTag("room")) { Box(Modifier.centredAtMost(200.dp).height(10.dp).testTag("card")) }
        }
        compose.onNodeWithTag("card").assertWidthIsEqualTo(200.dp).assertLeftPositionInRootIsEqualTo(50.dp)
        compose.runOnIdle { room = 120.dp }
        compose.onNodeWithTag("card").assertWidthIsEqualTo(120.dp).assertLeftPositionInRootIsEqualTo(0.dp)
    }
}
