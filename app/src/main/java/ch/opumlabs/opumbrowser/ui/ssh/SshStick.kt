package ch.opumlabs.opumbrowser.ui.ssh

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntRect
import ch.opumlabs.opumbrowser.ssh.term.view.TerminalView
import ch.opumlabs.opumbrowser.ui.browser.StickLayer
import ch.opumlabs.opumbrowser.ui.browser.StickView
import kotlin.math.roundToInt

/**
 * The scroll stick over a terminal (2026-12-12): a push goes through the output, or through the program that fills the
 * screen (less, vim); a tap goes to the newest line; a tap and then a push changes the text size, two taps bring back
 * [normalSize]. [terminal] is the session in front, in a split the half that has the keys. [area]: the terminal's place
 * in the window, so the stick stays off the bars, the key row and the keyboard. [onStick] gets the view, null when gone.
 */
@Composable
fun SshStick(
    terminal: () -> TerminalView?, textSize: () -> Float, normalSize: () -> Float, onTextSize: (Float) -> Unit,
    area: () -> IntRect, onStick: (StickView?) -> Unit,
) {
    val context = LocalContext.current
    val view by rememberUpdatedState(terminal)
    val size by rememberUpdatedState(textSize)
    val normal by rememberUpdatedState(normalSize)
    val setSize by rememberUpdatedState(onTextSize)
    val stick = remember {
        StickView(context, object : StickView.Target {
            private var rest = 0f
            private var lastRow = 0L
            private var exact = 0f

            override fun scroll(dx: Int, dy: Int) {
                val v = view() ?: return
                rest += dy.toFloat() / v.rowHeight.coerceAtLeast(1)
                val rows = rest.toInt()
                if (rows == 0) return
                if (!v.programScrolls()) { rest -= rows; v.scrollRows(rows); return }
                // each row is a key or a wheel step sent to the server: not more than it can follow
                rest = 0f
                val now = SystemClock.uptimeMillis()
                if (now - lastRow < ROW_MS) return
                lastRow = now
                v.scrollRows(if (rows < 0) -1 else 1)
            }

            override fun settle() { rest = 0f }

            override fun tap() { view()?.scrollToNewest() }

            override fun page(): Int = (view()?.height ?: super.page()) * 3 / 4

            override fun zooms() = true

            override fun zoom(factor: Float) {
                // the size goes in whole steps, the push in small ones
                if (exact.roundToInt() != size().roundToInt()) exact = size()
                exact = (exact * factor).coerceIn(SshViewClient.MIN_SP, SshViewClient.MAX_SP)
                val next = exact.roundToInt().toFloat()
                if (next != size()) setSize(next)
            }

            override fun zoomBack() { if (size() != normal()) setSize(normal()) }
        })
    }
    androidx.compose.runtime.DisposableEffect(stick) {
        onStick(stick)
        onDispose { onStick(null) }
    }
    StickLayer(stick, area)
}

/** The shortest time between two rows sent to a program, in ms. */
private const val ROW_MS = 25L
