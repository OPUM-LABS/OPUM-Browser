package ch.opumlabs.opumbrowser.ui.viewer

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which part of a zoomed page is drawn again. */
class SharpPartsTest {
    @Test fun aPageStandsInTheMiddle() {
        assertEquals(Rect(0f, 50f, 100f, 150f), SharpParts.fitted(10, 10, Size(100f, 200f)))
        assertEquals(Rect(50f, 0f, 150f, 100f), SharpParts.fitted(500, 500, Size(200f, 100f)))
    }

    @Test fun onlyWhatIsOnScreen() {
        val page = Rect(0f, 100f, 100f, 300f)
        assertEquals(Rect(0.25f, 0f, 0.75f, 0.5f), SharpParts.inside(page, Rect(25f, 0f, 75f, 200f)))
        assertEquals(Rect(0f, 0f, 1f, 1f), SharpParts.inside(page, Rect(-50f, 0f, 500f, 500f)))
        assertNull(SharpParts.inside(page, Rect(0f, 400f, 100f, 500f)))
    }
}
