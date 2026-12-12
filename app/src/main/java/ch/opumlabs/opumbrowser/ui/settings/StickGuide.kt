package ch.opumlabs.opumbrowser.ui.settings

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.ButtonTint
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
import ch.opumlabs.opumbrowser.ui.browser.stick
import ch.opumlabs.opumbrowser.ui.discover.SketchTime
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import kotlinx.coroutines.delay

/** What the scroll stick can do: the gesture and what it does (a tap does what the setting says: no text here). */
private enum class StickMove(val gesture: Int, val does: Int) {
    PUSH(R.string.stick_push, R.string.stick_push_does),
    SIDEWAYS(R.string.stick_sideways, R.string.stick_sideways_does),
    TAP(R.string.stick_tap_once, 0),
    ZOOM(R.string.stick_tap_push, R.string.stick_tap_push_does),
    TWICE(R.string.stick_two_taps, R.string.stick_two_taps_does),
    HOLD(R.string.stick_hold_drag, R.string.stick_hold_drag_does),
    TABS(R.string.stick_in_tabs, R.string.stick_in_tabs_does),
}

private const val MOVE_MS = 3_600
private const val REST_MS = 700L

/**
 * The stick's gestures on its settings page (owner, 2026-12-12): one small phone plays them in turn, the list beside it
 * marks the one playing; a tap on a line plays that one. [tapAction] is the action set for a tap. With animations turned
 * off in Android the phone stands still in the middle of the chosen gesture.
 */
@Composable
internal fun StickGuide(tapAction: Int) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    // another round, also when the line playing is tapped again
    var round by remember { mutableIntStateOf(0) }
    var moving by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    OnScreenResume { moving = ValueAnimator.areAnimatorsEnabled() }
    val time = remember { Animatable(0f) }
    LaunchedEffect(round, moving) {
        if (!moving) { time.snapTo(0.5f); return@LaunchedEffect }
        while (true) {
            time.snapTo(0f)
            time.animateTo(1f, tween(MOVE_MS, easing = LinearEasing))
            delay(REST_MS)
            time.snapTo(0f)
            at = (at + 1) % StickMove.entries.size
        }
    }
    val colors = MaterialTheme.colorScheme
    val accent = Color(ButtonTint.accent or (0xFF shl 24))
    val ring = ButtonTint.ringFor(ButtonTint.accent, false)
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(112.dp).aspectRatio(StickPhone.W / StickPhone.H)) {
            StickPhone(this, colors, accent, ring, SketchTime(time.value)).draw(StickMove.entries[at], tapAction)
        }
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            StickMove.entries.forEachIndexed { index, move ->
                val back by animateColorAsState(if (index == at) colors.secondaryContainer else colors.secondaryContainer.copy(alpha = 0f), label = "line")
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(back)
                        .clickable { at = index; round++ }.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    val text = if (index == at) colors.onSecondaryContainer else colors.onSurface
                    Text(stringResource(move.gesture), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = text)
                    Text(
                        stringResource(if (move.does != 0) move.does else MenuCatalog.labelRes(tapAction)),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (index == at) colors.onSecondaryContainer else colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Draws the phone of [StickGuide] in units of a phone [W] wide and [H] high. */
private class StickPhone(private val scope: DrawScope, private val c: ColorScheme, private val accent: Color, private val ring: Int, private val time: SketchTime) {
    private val u = scope.size.width / W
    private val ink = c.onSurface.copy(alpha = 0.22f)

    private fun box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float) =
        scope.drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))

    /** A page wider than the phone, moved by [x]: tiles, so the way sideways shows. */
    private fun widePage(x: Float) {
        val shades = listOf(c.tertiaryContainer, c.secondaryContainer, c.primaryContainer)
        for (row in 0 until 5) for (column in 0 until 5) {
            val left = 8f + column * 33f - x
            box(left, 12f + row * 38f, 28f, 24f, shades[(row + column) % 3], 4f)
            box(left, 39f + row * 38f, if (column % 2 == 0) 24f else 16f, 4f, ink, 2f)
        }
    }

    /** A page: moved by [y] and drawn [zoom] times as large. */
    private fun page(y: Float = 0f, zoom: Float = 1f) {
        scope.withTransform({ scale(zoom, zoom, Offset(W / 2 * u, H / 2 * u)); translate(0f, -y * u) }) {
            // the top: a title and a picture, then lines of text
            box(8f, 12f, W * 0.6f, 7f, c.onSurface.copy(alpha = 0.5f), 2f)
            box(8f, 25f, W - 16f, 36f, c.tertiaryContainer, 5f)
            for (line in 0 until 34) {
                val picture = line % 12
                val top = 68f + line * 9f
                if (picture == 9) box(8f, top, W - 16f, 24f, c.secondaryContainer, 5f)
                if (picture < 9) box(8f, top, (W - 16f) * (if (line % 4 == 3) 0.6f else 1f), 4f, ink, 2f)
            }
        }
    }

    /** The stick at [x], [y] with its knob at [knob] (-1 to 1); [finger]: how much a finger on it shows. */
    private fun stickAt(x: Float, y: Float, knob: Offset, finger: Float, zooming: Boolean = false, sides: Boolean = false, size: Float = 1f) {
        val r = STICK * size
        scope.inset((x - r) * u, (y - r) * u, scope.size.width - (x + r) * u, scope.size.height - (y + r) * u) {
            stick(knob, accent, ring, zooming, pushing = knob != Offset.Zero, sides = sides)
        }
        if (finger <= 0f) return
        val tip = Offset(x * u, y * u) + knob * (r * 0.48f * u)
        val wide = (9f + 4f * (1f - finger)) * u
        scope.drawCircle(c.inverseSurface.copy(alpha = 0.5f * finger), wide, tip)
        scope.drawCircle(c.surface.copy(alpha = 0.9f * finger), wide, tip, style = Stroke(2f * u))
    }

    /** A short touch around [at]. */
    private fun tap(at: Float) = time.hump(at - 0.05f, at, at + 0.03f, at + 0.09f)

    fun draw(move: StickMove, tapAction: Int) {
        val body = Path().apply { addRoundRect(RoundRect(u, u, (W - 1) * u, (H - 1) * u, CornerRadius(12 * u))) }
        scope.drawPath(body, c.surface)
        scope.clipPath(body) { play(move, tapAction) }
        scope.drawPath(body, c.outline, style = Stroke(2 * u))
    }

    private fun play(move: StickMove, tapAction: Int) {
        when (move) {
            StickMove.PUSH -> {
                // a little, then far (faster), then up again
                val down = 0.45f * time.hump(0.08f, 0.14f, 0.5f, 0.56f) + 0.55f * time.hump(0.28f, 0.34f, 0.5f, 0.56f)
                val up = time.hump(0.62f, 0.68f, 0.88f, 0.94f)
                page(y = 18f * time.part(0.1f, 0.34f) + 112f * time.part(0.28f, 0.55f) - 130f * time.part(0.63f, 0.92f))
                stickAt(X, Y, Offset(0f, down - up), time.hump(0.02f, 0.08f, 0.92f, 0.98f))
            }
            StickMove.SIDEWAYS -> {
                val right = time.hump(0.1f, 0.18f, 0.42f, 0.5f)
                val left = time.hump(0.56f, 0.64f, 0.86f, 0.94f)
                widePage(WIDER * (time.part(0.12f, 0.48f) - time.part(0.58f, 0.92f)))
                stickAt(X, Y, Offset(right - left, 0f), time.hump(0.02f, 0.1f, 0.92f, 0.98f), sides = true)
            }
            StickMove.TAP -> {
                // the page goes up only when that is what a tap is set to
                page(y = 130f * (1f - if (tapAction == FloatSettings.STICK_ACTION) time.part(0.35f, 0.65f) else 0f))
                stickAt(X, Y, Offset.Zero, tap(0.3f))
            }
            StickMove.ZOOM -> {
                val up = time.hump(0.26f, 0.32f, 0.5f, 0.56f)
                val down = time.hump(0.62f, 0.68f, 0.86f, 0.92f)
                page(zoom = 1f + 0.8f * (time.part(0.28f, 0.54f) - time.part(0.64f, 0.9f)))
                stickAt(X, Y, Offset(0f, down - up), maxOf(tap(0.12f), time.hump(0.21f, 0.25f, 0.92f, 0.98f)), zooming = time.part(0.2f, 0.21f) > 0f && time.part(0.94f, 0.95f) < 1f)
            }
            StickMove.TWICE -> {
                page(zoom = 1.8f - 0.8f * time.part(0.42f, 0.66f))
                stickAt(X, Y, Offset.Zero, maxOf(tap(0.2f), tap(0.35f)))
            }
            StickMove.HOLD -> {
                val way = time.part(0.36f, 0.7f)
                page()
                stickAt(X - 42f * way, Y - 62f * way, Offset.Zero, time.hump(0.06f, 0.12f, 0.78f, 0.84f), size = 1f + 0.14f * time.hump(0.26f, 0.34f, 0.78f, 0.84f))
            }
            StickMove.TABS -> tabs()
        }
    }

    /** The tab overview: one nudge to the right, one down, then a tap opens the marked tab. */
    private fun tabs() {
        val right = time.hump(0.1f, 0.15f, 0.18f, 0.24f)
        val down = time.hump(0.34f, 0.39f, 0.42f, 0.48f)
        val x = time.part(0.14f, 0.22f)
        val y = time.part(0.38f, 0.46f)
        val open = time.part(0.7f, 0.88f)
        val shades = listOf(c.tertiaryContainer, c.secondaryContainer, c.surfaceContainerHighest, c.primaryContainer, c.secondaryContainer, c.tertiaryContainer)
        shades.forEachIndexed { i, shade -> card(CARD_X + i % 2 * STEP_X, CARD_Y + i / 2 * STEP_Y, CARD_W, CARD_H, shade) }
        val left = CARD_X + STEP_X * x
        val top = CARD_Y + STEP_Y * y
        scope.drawRoundRect(
            accent, Offset((left - 2f) * u, (top - 2f) * u), Size((CARD_W + 4f) * u, (CARD_H + 4f) * u), CornerRadius(8f * u), style = Stroke(2.6f * u),
        )
        if (open > 0f) {
            // the marked card grows over the screen
            card(left * (1f - open), top * (1f - open), CARD_W + (W - CARD_W) * open, CARD_H + (H - CARD_H) * open, shades[3])
        }
        stickAt(X, Y, Offset(right, down), maxOf(time.hump(0.04f, 0.1f, 0.5f, 0.56f), tap(0.66f)), sides = true)
    }

    private fun card(x: Float, y: Float, w: Float, h: Float, shade: Color) {
        box(x, y, w, h, shade, 6f)
        box(x + w * 0.12f, y + h * 0.12f, w * 0.5f, 3f, ink, 1.5f)
        box(x + w * 0.12f, y + h * 0.24f, w * 0.76f, 3f, ink, 1.5f)
    }

    companion object {
        const val W = 100f
        const val H = 200f
        /** Where the stick stands, and its radius. */
        private const val X = 73f
        private const val Y = 160f
        private const val STICK = 20f
        /** How much wider than the phone the wide page is. */
        private const val WIDER = 70f
        private const val CARD_X = 8f
        private const val CARD_Y = 12f
        private const val CARD_W = 39f
        private const val CARD_H = 54f
        private const val STEP_X = 45f
        private const val STEP_Y = 61f
    }
}
