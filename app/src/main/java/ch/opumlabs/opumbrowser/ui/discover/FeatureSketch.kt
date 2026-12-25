package ch.opumlabs.opumbrowser.ui.discover

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.RoundRect
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * The small drawing on a Discover card: a phone that shows the feature, drawn in the theme's colours (no picture files,
 * nothing to translate). [moving]: it plays a short loop, with a rest after each; every loop starts and ends as the still
 * drawing. The tab overview uses the setup's sketch and shows its layouts in turn.
 */
@Composable
internal fun FeatureSketch(feature: Feature, moving: Boolean = false) {
    if (feature == Feature.OVERVIEW) {
        var layout by remember { mutableIntStateOf(0) }
        LaunchedEffect(moving) {
            layout = 0
            while (moving) { delay(LAYOUT_MS); layout = (layout + 1) % OVERVIEW_LAYOUTS }
        }
        Crossfade(layout, label = "layout") { OverviewSketch(it) }
        return
    }
    val time = remember { Animatable(0f) }
    LaunchedEffect(moving) {
        time.snapTo(0f)
        // neighbours do not move in step
        if (moving) delay(FIRST_MS + feature.ordinal % 3 * STAGGER_MS)
        while (moving) {
            time.animateTo(1f, tween(LOOP_MS, easing = LinearEasing))
            time.snapTo(0f)
            delay(REST_MS)
        }
    }
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.width(68.dp).aspectRatio(0.55f)) { SketchPen(this, colors, time.value).phone { draw(feature) } }
}

private const val LOOP_MS = 3_200
private const val REST_MS = 1_800L
private const val FIRST_MS = 600L
private const val STAGGER_MS = 700L
private const val LAYOUT_MS = 1_600L
private const val OVERVIEW_LAYOUTS = 5

/** The steps of a loop; [t] runs from 0 to 1, and both ends are the still drawing. */
internal class SketchTime(private val t: Float) {
    /** From 0 to 1 between [a] and [b], gently. */
    fun part(a: Float, b: Float): Float {
        val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
        return x * x * (3 - 2 * x)
    }

    /** Up from 0 to 1 between [a] and [b], and back between [c] and [d]. */
    fun hump(a: Float, b: Float, c: Float, d: Float) = part(a, b) - part(c, d)

    /** There at first, gone at once, and back between [a] and [b]. */
    fun again(a: Float, b: Float) = 1f - part(0f, 0.1f) + part(a, b)

    /** Swings [times] times from -1 to 1, starting and ending at 0. */
    fun swing(times: Int = 1) = sin(2 * PI.toFloat() * times * t)
}

/** Draws in units of a phone [W] wide and [H] high, whatever the size on the screen. */
private class SketchPen(private val scope: DrawScope, private val c: ColorScheme, t: Float) {
    private val time = SketchTime(t)
    private val u = scope.size.width / W
    private val ink = c.onSecondaryContainer
    private val text = c.onSurface.copy(alpha = 0.22f)

    private fun at(x: Float, y: Float) = Offset(x * u, y * u)

    fun phone(content: SketchPen.() -> Unit) {
        val body = Path().apply { addRoundRect(RoundRect(u, u, (W - 1) * u, (H - 1) * u, CornerRadius(11 * u))) }
        scope.drawPath(body, c.surface)
        scope.clipPath(body) { content() }
        scope.drawPath(body, c.outline, style = Stroke(2 * u))
    }

    private fun box(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 3f) =
        scope.drawRoundRect(color, at(x, y), Size(w * u, h * u), CornerRadius(r * u))

    private fun edge(x: Float, y: Float, w: Float, h: Float, color: Color, r: Float = 3f, width: Float = 1.5f, dashed: Boolean = false) =
        scope.drawRoundRect(
            color, at(x, y), Size(w * u, h * u), CornerRadius(r * u),
            style = Stroke(width * u, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(3 * u, 2.5f * u)) else null),
        )

    private fun dot(x: Float, y: Float, r: Float, color: Color) = scope.drawCircle(color, r * u, at(x, y))

    private fun ring(x: Float, y: Float, r: Float, color: Color, width: Float = 2f) =
        scope.drawCircle(color, r * u, at(x, y), style = Stroke(width * u))

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Color, width: Float = 2.5f) =
        scope.drawLine(color, at(x1, y1), at(x2, y2), width * u, StrokeCap.Round)

    private fun shape(color: Color, width: Float = 0f, vararg points: Float) {
        val path = Path()
        for (i in points.indices step 2) if (i == 0) path.moveTo(points[0] * u, points[1] * u) else path.lineTo(points[i] * u, points[i + 1] * u)
        if (width > 0f) scope.drawPath(path, color, style = Stroke(width * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        else { path.close(); scope.drawPath(path, color) }
    }

    /** An arrow from one point to another, straight across or straight up and down. */
    private fun arrow(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = c.primary, width: Float = 3f, head: Float = 5f) {
        line(x1, y1, x2, y2, color, width)
        val dx = if (x2 > x1) -head else if (x2 < x1) head else 0f
        val dy = if (y2 > y1) -head else if (y2 < y1) head else 0f
        if (dy == 0f) shape(color, width, x2 + dx, y2 - head, x2, y2, x2 + dx, y2 + head)
        else shape(color, width, x2 - head, y2 + dy, x2, y2, x2 + head, y2 + dy)
    }

    /** Draws the first [shown] (0 to 1) of a line through [points]; the spot where it ends. */
    private fun curve(shown: Float, vararg points: Float): Pair<Float, Float> {
        val way = shown.coerceIn(0f, 1f) * (points.size / 2 - 1)
        var x = points[0]
        var y = points[1]
        for (i in 0 until points.size / 2 - 1) {
            val part = (way - i).coerceIn(0f, 1f)
            if (part <= 0f) break
            val nextX = x + (points[i * 2 + 2] - x) * part
            val nextY = y + (points[i * 2 + 3] - y) * part
            line(x, y, nextX, nextY, c.primary, 3f)
            x = nextX; y = nextY
        }
        return x to y
    }

    /** An arrow that goes away and is drawn again between [a] and [b], as a finger would go. */
    private fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, a: Float, b: Float) {
        val way = time.part(a, b)
        if (way <= 0f) arrow(x1, y1, x2, y2, c.primary.copy(alpha = 1f - time.part(0f, 0.1f)))
        else arrow(x1, y1, x1 + (x2 - x1) * way, y1 + (y2 - y1) * way)
    }

    /** [content] at [size] times its size, around the spot [x], [y]. */
    private fun grown(size: Float, x: Float, y: Float, content: () -> Unit) {
        if (size > 0.01f) scope.withTransform({ scale(size, size, at(x, y)) }) { content() }
    }

    /** [lines] that scroll up by [by]: they fade at the top and at the bottom. */
    private fun flow(x: Float, y: Float, w: Float, count: Int, by: Float) {
        for (i in 0 until count + (by / 8f).toInt() + 1) {
            val at = y + i * 8f - by
            val shown = min((at - y) / 8f + 1f, y + count * 8f - at).coerceIn(0f, 1f)
            if (shown > 0f) box(x, at, if (i % 3 == 2) w * 0.6f else w, 3.5f, text.copy(alpha = text.alpha * shown), 1.75f)
        }
    }

    /** Lines of text, the last of each three shorter. */
    private fun lines(x: Float, y: Float, w: Float, count: Int, color: Color = text, gap: Float = 8f, thick: Float = 3.5f) {
        for (i in 0 until count) box(x, y + i * gap, if (i % 3 == 2) w * 0.6f else w, thick, color, thick / 2)
    }

    /** A bar of five buttons with its top edge at [y]. */
    private fun buttons(y: Float = 108f) {
        box(0f, y, W, H - y, c.secondaryContainer, 0f)
        for (i in 0 until 5) dot(10f + i * 12f, y + 7f, 2f, ink)
    }

    fun draw(feature: Feature) {
        when (feature) {
            Feature.STICK -> {
                val push = time.hump(0.05f, 0.2f, 0.75f, 0.9f)
                // pushed up: the page goes up, its text comes down (72 = nine lines, so it ends as it began)
                flow(8f, 14f, 52f, 11, 72f * (1f - time.part(0.1f, 0.85f)))
                dot(47f, 94f, 15f, c.primaryContainer)
                ring(47f, 94f, 15f, c.primary)
                dot(47f, 90f - 4f * push, 6f, c.primary)
                arrow(20f, 94f - 5f * push, 20f, 72f - 5f * push)
            }
            Feature.BUTTON_SWIPES -> {
                lines(8f, 14f, 52f, 5)
                buttons()
                dot(34f, 115f, 5f + 2f * time.hump(0.1f, 0.2f, 0.5f, 0.65f), c.primary)
                swipe(34f, 106f, 34f, 70f, 0.2f, 0.55f)
            }
            Feature.GESTURES -> {
                lines(8f, 14f, 52f, 3)
                lines(8f, 88f, 52f, 3)
                box(0f, 44f, 5f, 36f, c.primary, 0f)
                box(W - 5f, 44f, 5f, 36f, c.primary, 0f)
                swipe(10f, 54f, 30f, 54f, 0.15f, 0.45f)
                swipe(58f, 70f, 38f, 70f, 0.5f, 0.8f)
            }
            Feature.BARS -> {
                val up = time.hump(0f, 0.35f, 0.55f, 0.95f)
                val bar = 96f - 96f * up
                edge(6f, 8f, 56f, 13f, c.outline.copy(alpha = 1f - up), 4f, dashed = true)
                lines(8f, 32f, 52f, 3)
                arrow(34f, 60f, 34f, 84f, c.primary.copy(alpha = 1f - time.hump(0f, 0.1f, 0.85f, 1f)))
                box(0f, bar, W, 28f, c.secondaryContainer, 0f)
                box(19f, bar + 7f, 30f, 12f, c.surface, 6f)
                for (x in listOf(8f, 14f, 54f, 60f)) dot(x, bar + 13f, 2f, ink)
            }
            Feature.SPLIT -> {
                val move = 16f * time.swing()
                lines(8f, 12f, 52f, 7)
                box(0f, 62f + move, W, 82f, c.primaryContainer, 0f)
                box(0f, 59f + move, W, 4f, c.primary, 0f)
                box(26f, 57f + move, 16f, 8f, c.primary, 4f)
                box(8f, 74f + move, 20f, 18f, c.onPrimaryContainer.copy(alpha = 0.35f))
                lines(33f, 75f + move, 27f, 2, c.onPrimaryContainer.copy(alpha = 0.35f))
                lines(8f, 99f + move, 52f, 5, c.onPrimaryContainer.copy(alpha = 0.35f))
            }
            Feature.TAB_BAR -> {
                lines(8f, 14f, 52f, 5)
                box(0f, 62f, W, 46f, c.secondaryContainer, 0f)
                for (i in 0 until 3) {
                    val x = 5f + i * 20f
                    box(x, 67f, 18f, 34f, c.surface)
                    lines(x + 3f, 72f, 12f, 3, gap = 6f, thick = 2.5f)
                }
                // to the right tab, the left one and back
                val tab = time.part(0.1f, 0.22f) - 2 * time.part(0.4f, 0.55f) + time.part(0.78f, 0.9f)
                edge(25f + 20f * tab, 67f, 18f, 34f, c.primary, width = 2f)
                buttons()
            }
            Feature.WORKSPACES -> {
                val colors = listOf(c.tertiaryContainer to c.tertiary, c.secondaryContainer to c.secondary, c.primaryContainer to c.primary)
                colors.forEachIndexed { i, (card, mark) ->
                    val y = 12f + i * 35f
                    val chosen = time.hump(0.05f + i * 0.27f, 0.15f + i * 0.27f, 0.28f + i * 0.27f, 0.4f + i * 0.27f)
                    grown(1f + 0.08f * chosen, 34f, y + 15f) {
                        box(8f, y, 52f, 30f, card, 6f)
                        if (chosen > 0f) edge(8f, y, 52f, 30f, mark.copy(alpha = chosen), 6f)
                        dot(20f, y + 15f, 6f, mark)
                        lines(31f, y + 9f, 23f, 2, mark.copy(alpha = 0.5f))
                    }
                }
            }
            Feature.OVERVIEW -> {}
            Feature.TAB_TRAIL -> {
                // the stops of a tab on their line; the mark jumps from the newest to the first and back
                val back = time.part(0.15f, 0.4f) - time.part(0.65f, 0.9f)
                box(15f, 20f, 2f, 84f, c.outlineVariant, 1f)
                box(5f, 9f + 84f * back, 58f, 22f, c.primaryContainer, 5f)
                for (i in 0 until 4) {
                    val y = 20f + i * 28f
                    dot(16f, y, 6f, if (i == 0 || i == 3) c.primary else c.outline)
                    lines(28f, y - 5f, 30f, 2, gap = 6f, thick = 3f)
                }
            }
            Feature.READER -> {
                // now and then the page as it was, with all around the text
                val before = time.hump(0f, 0.15f, 0.5f, 0.7f)
                val after = 1f - before
                box(8f, 14f, 40f, 6f, c.primary.copy(alpha = after), 3f)
                box(8f, 24f, 26f, 6f, c.primary.copy(alpha = after), 3f)
                lines(8f, 40f, 52f, 9, c.onSurface.copy(alpha = 0.5f * after))
                if (before > 0f) {
                    box(0f, 0f, W, 17f, c.secondaryContainer.copy(alpha = before), 0f)
                    box(8f, 23f, 52f, 20f, c.tertiaryContainer.copy(alpha = before))
                    lines(8f, 49f, 30f, 5, text.copy(alpha = text.alpha * before))
                    box(42f, 49f, 18f, 38f, c.errorContainer.copy(alpha = before))
                    box(8f, 93f, 52f, 22f, c.tertiaryContainer.copy(alpha = before))
                }
            }
            Feature.READ_LATER -> for (i in 0 until 3) {
                val y = 12f + i * 35f
                box(8f, y, 52f, 30f, c.surfaceContainerHighest, 5f)
                box(13f, y + 6f, 12f, 12f, c.primaryContainer)
                lines(29f, y + 7f, 26f, 2, gap = 7f)
                box(13f, y + 23f, 42f, 3f, c.outlineVariant, 1.5f)
                box(13f, y + 23f, listOf(30f, 14f, 42f)[i] * time.again(0.15f + i * 0.2f, 0.45f + i * 0.2f), 3f, c.primary, 1.5f)
            }
            Feature.HIGHLIGHTS -> {
                box(6f, 28f, 54f * time.again(0.12f, 0.32f), 8f, c.tertiaryContainer, 2f)
                box(6f, 36f, 36f * time.again(0.32f, 0.45f), 8f, c.tertiaryContainer, 2f)
                box(6f, 84f, 50f * time.again(0.65f, 0.85f), 8f, c.primaryContainer, 2f)
                lines(8f, 14f, 52f, 12, c.onSurface.copy(alpha = 0.35f))
                grown(time.again(0.47f, 0.6f), 45f, 66f) {
                    box(42f, 48f, 20f, 16f, c.tertiary, 4f)
                    shape(c.tertiary, 0f, 45f, 62f, 53f, 62f, 45f, 69f)
                    lines(46f, 53f, 12f, 2, c.onTertiary, gap = 4f, thick = 2f)
                }
            }
            Feature.WATCH -> {
                lines(8f, 14f, 52f, 3)
                box(8f, 42f, 52f, 44f, c.primaryContainer, 5f)
                val (x, y) = curve(time.again(0.12f, 0.65f), 14f, 54f, 24f, 60f, 34f, 56f, 44f, 70f, 54f, 76f)
                dot(x, y, 3.5f, c.primary)
                lines(8f, 95f, 52f, 2)
                grown(time.again(0.68f, 0.8f), 55f, 42f) {
                    dot(55f, 42f, 7f, c.error)
                    line(55f, 38.5f, 55f, 42f, c.onError, 2f)
                    dot(55f, 45.3f, 1.1f, c.onError)
                }
            }
            Feature.WEB_FILTER -> {
                lines(8f, 14f, 52f, 3)
                for ((i, y) in listOf(42f, 88f).withIndex()) {
                    // an ad comes up and is crossed out
                    val late = i * 0.15f
                    box(9f, y, 50f, 20f, c.tertiaryContainer.copy(alpha = time.hump(0f, 0.15f, 0.4f + late, 0.6f + late)), 4f)
                    edge(9f, y, 50f, 20f, c.outline, 4f, dashed = true)
                    grown(time.again(0.3f + late, 0.42f + late), 34f, y + 10f) {
                        line(29f, y + 5f, 39f, y + 15f, c.error)
                        line(39f, y + 5f, 29f, y + 15f, c.error)
                    }
                }
                lines(8f, 69f, 52f, 2)
            }
            Feature.APP_LOCK -> {
                box(0f, 0f, W, H, c.primaryContainer, 0f)
                // open, and shut again
                val up = 7f * time.hump(0.05f, 0.25f, 0.55f, 0.68f)
                scope.drawArc(c.primary, 180f, 180f, false, at(24f, 43f - up), Size(20f * u, 20f * u), style = Stroke(4f * u))
                line(24f, 53f - up, 24f, 58f, c.primary, 4f)
                line(44f, 53f - up, 44f, 58f - 1.3f * up, c.primary, 4f)
                box(19f, 55f, 30f, 25f, c.primary, 5f)
                dot(34f, 65f, 3.2f, c.onPrimary)
                line(34f, 66f, 34f, 72f, c.onPrimary, 2.5f)
            }
            Feature.BACKUPS -> {
                for (i in 0 until 3) {
                    val y = 18f + i * 13f
                    box(13f + i * 3f, y, 36f, 26f, listOf(c.surfaceContainerHighest, c.secondaryContainer, c.primaryContainer)[i], 4f)
                }
                swipe(37f, 50f, 37f, 88f, 0.2f, 0.6f)
                shape(c.primary, 3f, 16f, 84f, 16f, 100f, 56f, 100f, 56f, 84f)
            }
            Feature.SSH -> {
                // a terminal is dark in both themes
                val darkTheme = c.surface.luminance() < 0.5f
                val paper = if (darkTheme) c.surfaceContainerHighest else c.inverseSurface
                val letters = if (darkTheme) c.onSurface else c.inverseOnSurface
                box(0f, 0f, W, H, paper, 0f)
                val bright = if (darkTheme) c.primary else c.inversePrimary
                val dim = letters.copy(alpha = 0.45f)
                shape(bright, 2.5f, 9f, 16f, 14f, 20f, 9f, 24f)
                // the command is typed, the answer comes line by line
                box(18f, 18f, 26f * time.again(0.12f, 0.4f), 3.5f, letters, 1.7f)
                for (i in 0 until 5) box(9f, 32f + i * 8f, if (i % 3 == 2) 27.6f else 46f, 3.5f, dim.copy(alpha = dim.alpha * time.again(0.48f + i * 0.07f, 0.5f + i * 0.07f)), 1.75f)
                shape(bright, 2.5f, 9f, 78f, 14f, 82f, 9f, 86f)
                box(18f, 76f, 6f, 11f, bright, 1f)
                box(0f, 100f, W, 24f, letters.copy(alpha = 0.16f), 0f)
                for (i in 0 until 4) box(7f + i * 14f, 105f, 11f, 8f, dim, 2f)
            }
            Feature.BACK_PLAY -> {
                // the phone's own screen with a player on it
                for (row in 0 until 2) for (i in 0 until 3) box(11f + i * 17f, 76f + row * 17f, 12f, 12f, c.surfaceContainerHighest, 4f)
                box(7f, 16f, 54f, 46f, c.primaryContainer, 7f)
                shape(c.primary, 0f, 14f, 24f, 14f, 38f, 26f, 31f)
                lines(32f, 25f, 24f, 2, c.onPrimaryContainer.copy(alpha = 0.4f))
                for ((i, h) in listOf(6f, 12f, 8f, 13f, 5f, 10f, 7f).withIndex()) {
                    val beat = 4f * time.swing(3 + i % 3)
                    line(14f + i * 6.7f, 56f, 14f + i * 6.7f, 57f - (h + beat).coerceIn(2f, 15f), c.primary)
                }
            }
            Feature.TEXT_EDITOR -> {
                // line numbers, and a new line typed with the cursor at its end
                box(0f, 0f, 13f, H, c.surfaceContainerHighest, 0f)
                for (i in 0 until 9) box(4f, 13f + i * 10f, 5f, 3f, c.outline.copy(alpha = 0.6f), 1.5f)
                for (i in 0 until 9) {
                    if (i == 4) continue
                    box(17f + (if (i in 1..3 || i in 6..7) 6f else 0f), 13f + i * 10f, if (i % 3 == 2) 22f else 36f, 3.5f, if (i == 2 || i == 7) c.tertiary.copy(alpha = 0.7f) else text, 1.75f)
                }
                val typed = 36f * time.again(0.15f, 0.7f)
                box(23f, 53f, typed, 3.5f, c.primary, 1.75f)
                if (time.part(0.7f, 0.75f) <= 0f || time.swing(4) > 0f) box(24f + typed, 50f, 1.5f, 9f, c.primary, 0.5f)
            }
            Feature.LONG_SHOT -> {
                box(13f, 10f, 42f, 104f, c.surfaceContainerHighest, 2f)
                box(18f, 17f, 32f, 18f, c.primaryContainer)
                lines(18f, 41f, 32f, 8)
                // from top to bottom
                val down = 10f + 104f * time.part(0.1f, 0.75f)
                val seen = time.hump(0.03f, 0.1f, 0.75f, 0.9f)
                box(13f, 10f, 42f, down - 10f, c.primary.copy(alpha = 0.14f * seen), 2f)
                line(11f, down, 57f, down, c.primary.copy(alpha = seen))
                shape(c.primary, 3f, 8f, 18f, 8f, 7f, 19f, 7f)
                shape(c.primary, 3f, 49f, 7f, 60f, 7f, 60f, 18f)
                shape(c.primary, 3f, 8f, 106f, 8f, 117f, 19f, 117f)
                shape(c.primary, 3f, 49f, 117f, 60f, 117f, 60f, 106f)
            }
            Feature.START_PAGE -> {
                box(8f, 12f, 52f, 12f, c.surfaceContainerHighest, 6f)
                grown(time.again(0.15f, 0.3f), 20f, 43f) {
                    box(8f, 31f, 24f, 24f, c.primaryContainer, 5f)
                    dot(20f, 43f, 6f, c.primary)
                }
                grown(time.again(0.35f, 0.5f), 48f, 43f) {
                    box(36f, 31f, 24f, 24f, c.secondaryContainer, 5f)
                    lines(40f, 37f, 16f, 2, ink.copy(alpha = 0.5f))
                }
                grown(time.again(0.55f, 0.7f), 34f, 72f) {
                    box(8f, 59f, 52f, 26f, c.tertiaryContainer, 5f)
                    lines(13f, 66f, 42f, 2, c.onTertiaryContainer.copy(alpha = 0.45f))
                }
                for (i in 0 until 4) dot(14f + i * 13.3f, 99f, 5f, c.surfaceContainerHighest)
            }
            Feature.DAILY_PICTURE -> {
                box(0f, 0f, W, H, c.primaryContainer, 0f)
                // the sun sets on the right, and the next day's comes up on the left
                box(0f, 0f, W, H, c.tertiaryContainer.copy(alpha = time.hump(0.05f, 0.4f, 0.55f, 0.95f)), 0f)
                val set = time.part(0.05f, 0.45f)
                val rise = time.part(0.55f, 0.95f)
                if (rise <= 0f) dot(48f + 16f * set, 30f + 105f * set, 8f, c.tertiary) else dot(48f * rise, 135f - 105f * rise, 8f, c.tertiary)
                shape(c.primary.copy(alpha = 0.45f), 0f, 0f, 92f, 22f, 52f, 46f, 92f, 46f, 124f, 0f, 124f)
                shape(c.primary, 0f, 18f, 124f, 46f, 72f, 70f, 110f, 70f, 124f)
                box(8f, 12f, 30f, 10f, c.surface.copy(alpha = 0.8f), 5f)
            }
        }
    }

    private companion object {
        const val W = 68f
        const val H = 123.6f
    }
}
