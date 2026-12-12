package ch.opumlabs.opumbrowser.ui.discover

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.RoundRect

/**
 * The small drawing on a Discover card: a phone that shows the feature, drawn in the theme's colours (no picture files,
 * nothing to translate). The tab overview uses the setup's sketch.
 */
@Composable
internal fun FeatureSketch(feature: Feature) {
    if (feature == Feature.OVERVIEW) {
        OverviewSketch(0)
        return
    }
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.width(68.dp).aspectRatio(0.55f)) { SketchPen(this, colors).phone { draw(feature) } }
}

/** Draws in units of a phone [W] wide and [H] high, whatever the size on the screen. */
private class SketchPen(private val scope: DrawScope, private val c: ColorScheme) {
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
                lines(8f, 14f, 52f, 11)
                dot(47f, 94f, 15f, c.primaryContainer)
                ring(47f, 94f, 15f, c.primary)
                dot(47f, 90f, 6f, c.primary)
                arrow(20f, 94f, 20f, 72f)
            }
            Feature.BUTTON_SWIPES -> {
                lines(8f, 14f, 52f, 5)
                buttons()
                dot(34f, 115f, 5f, c.primary)
                arrow(34f, 106f, 34f, 70f)
            }
            Feature.GESTURES -> {
                lines(8f, 14f, 52f, 3)
                lines(8f, 88f, 52f, 3)
                box(0f, 44f, 5f, 36f, c.primary, 0f)
                box(W - 5f, 44f, 5f, 36f, c.primary, 0f)
                arrow(10f, 54f, 30f, 54f)
                arrow(58f, 70f, 38f, 70f)
            }
            Feature.BARS -> {
                edge(6f, 8f, 56f, 13f, c.outline, 4f, dashed = true)
                lines(8f, 32f, 52f, 3)
                arrow(34f, 60f, 34f, 84f)
                box(0f, 96f, W, 28f, c.secondaryContainer, 0f)
                box(19f, 103f, 30f, 12f, c.surface, 6f)
                for (x in listOf(8f, 14f, 54f, 60f)) dot(x, 109f, 2f, ink)
            }
            Feature.SPLIT -> {
                lines(8f, 12f, 52f, 5)
                box(0f, 62f, W, 62f, c.primaryContainer, 0f)
                box(0f, 59f, W, 4f, c.primary, 0f)
                box(26f, 57f, 16f, 8f, c.primary, 4f)
                box(8f, 74f, 20f, 18f, c.onPrimaryContainer.copy(alpha = 0.35f))
                lines(33f, 75f, 27f, 2, c.onPrimaryContainer.copy(alpha = 0.35f))
                lines(8f, 99f, 52f, 2, c.onPrimaryContainer.copy(alpha = 0.35f))
            }
            Feature.TAB_BAR -> {
                lines(8f, 14f, 52f, 5)
                box(0f, 62f, W, 46f, c.secondaryContainer, 0f)
                for (i in 0 until 3) {
                    val x = 5f + i * 20f
                    box(x, 67f, 18f, 34f, c.surface)
                    lines(x + 3f, 72f, 12f, 3, gap = 6f, thick = 2.5f)
                }
                edge(25f, 67f, 18f, 34f, c.primary, width = 2f)
                buttons()
            }
            Feature.WORKSPACES -> {
                val colors = listOf(c.tertiaryContainer to c.tertiary, c.secondaryContainer to c.secondary, c.primaryContainer to c.primary)
                colors.forEachIndexed { i, (card, mark) ->
                    val y = 12f + i * 35f
                    box(8f, y, 52f, 30f, card, 6f)
                    dot(20f, y + 15f, 6f, mark)
                    lines(31f, y + 9f, 23f, 2, mark.copy(alpha = 0.5f))
                }
            }
            Feature.OVERVIEW -> {}
            Feature.READER -> {
                box(8f, 14f, 40f, 6f, c.primary, 3f)
                box(8f, 24f, 26f, 6f, c.primary, 3f)
                lines(8f, 40f, 52f, 9, c.onSurface.copy(alpha = 0.5f))
            }
            Feature.READ_LATER -> for (i in 0 until 3) {
                val y = 12f + i * 35f
                box(8f, y, 52f, 30f, c.surfaceContainerHighest, 5f)
                box(13f, y + 6f, 12f, 12f, c.primaryContainer)
                lines(29f, y + 7f, 26f, 2, gap = 7f)
                box(13f, y + 23f, 42f, 3f, c.outlineVariant, 1.5f)
                box(13f, y + 23f, listOf(30f, 14f, 42f)[i], 3f, c.primary, 1.5f)
            }
            Feature.HIGHLIGHTS -> {
                box(6f, 28f, 54f, 8f, c.tertiaryContainer, 2f)
                box(6f, 36f, 36f, 8f, c.tertiaryContainer, 2f)
                box(6f, 84f, 50f, 8f, c.primaryContainer, 2f)
                lines(8f, 14f, 52f, 12, c.onSurface.copy(alpha = 0.35f))
                box(42f, 48f, 20f, 16f, c.tertiary, 4f)
                shape(c.tertiary, 0f, 45f, 62f, 53f, 62f, 45f, 69f)
                lines(46f, 53f, 12f, 2, c.onTertiary, gap = 4f, thick = 2f)
            }
            Feature.WATCH -> {
                lines(8f, 14f, 52f, 3)
                box(8f, 42f, 52f, 44f, c.primaryContainer, 5f)
                shape(c.primary, 3f, 14f, 54f, 24f, 60f, 34f, 56f, 44f, 70f, 54f, 76f)
                dot(54f, 76f, 3.5f, c.primary)
                lines(8f, 95f, 52f, 2)
                dot(55f, 42f, 7f, c.error)
                line(55f, 38.5f, 55f, 42f, c.onError, 2f)
                dot(55f, 45.3f, 1.1f, c.onError)
            }
            Feature.WEB_FILTER -> {
                lines(8f, 14f, 52f, 3)
                for (y in listOf(42f, 88f)) {
                    edge(9f, y, 50f, 20f, c.outline, 4f, dashed = true)
                    line(29f, y + 5f, 39f, y + 15f, c.error)
                    line(39f, y + 5f, 29f, y + 15f, c.error)
                }
                lines(8f, 69f, 52f, 2)
            }
            Feature.APP_LOCK -> {
                box(0f, 0f, W, H, c.primaryContainer, 0f)
                ring(34f, 53f, 10f, c.primary, 4f)
                box(19f, 55f, 30f, 25f, c.primary, 5f)
                dot(34f, 65f, 3.2f, c.onPrimary)
                line(34f, 66f, 34f, 72f, c.onPrimary, 2.5f)
            }
            Feature.BACKUPS -> {
                for (i in 0 until 3) {
                    val y = 18f + i * 13f
                    box(13f + i * 3f, y, 36f, 26f, listOf(c.surfaceContainerHighest, c.secondaryContainer, c.primaryContainer)[i], 4f)
                }
                arrow(37f, 50f, 37f, 88f)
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
                box(18f, 18f, 26f, 3.5f, letters, 1.7f)
                lines(9f, 32f, 46f, 5, dim)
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
                for ((i, h) in listOf(6f, 12f, 8f, 13f, 5f, 10f, 7f).withIndex()) line(14f + i * 6.7f, 56f, 14f + i * 6.7f, 57f - h, c.primary)
            }
            Feature.LONG_SHOT -> {
                box(13f, 10f, 42f, 104f, c.surfaceContainerHighest, 2f)
                box(18f, 17f, 32f, 18f, c.primaryContainer)
                lines(18f, 41f, 32f, 8)
                shape(c.primary, 3f, 8f, 18f, 8f, 7f, 19f, 7f)
                shape(c.primary, 3f, 49f, 7f, 60f, 7f, 60f, 18f)
                shape(c.primary, 3f, 8f, 106f, 8f, 117f, 19f, 117f)
                shape(c.primary, 3f, 49f, 117f, 60f, 117f, 60f, 106f)
            }
            Feature.START_PAGE -> {
                box(8f, 12f, 52f, 12f, c.surfaceContainerHighest, 6f)
                box(8f, 31f, 24f, 24f, c.primaryContainer, 5f)
                dot(20f, 43f, 6f, c.primary)
                box(36f, 31f, 24f, 24f, c.secondaryContainer, 5f)
                lines(40f, 37f, 16f, 2, ink.copy(alpha = 0.5f))
                box(8f, 59f, 52f, 26f, c.tertiaryContainer, 5f)
                lines(13f, 66f, 42f, 2, c.onTertiaryContainer.copy(alpha = 0.45f))
                for (i in 0 until 4) dot(14f + i * 13.3f, 99f, 5f, c.surfaceContainerHighest)
            }
            Feature.DAILY_PICTURE -> {
                box(0f, 0f, W, H, c.primaryContainer, 0f)
                dot(48f, 30f, 8f, c.tertiary)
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
