package ch.opumlabs.opumbrowser.ui.browser

import android.content.Context
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.math.roundToInt

/**
 * The trail of a button swipe (2026-12-06, web/BarSwipe): a glowing line from the button's icon to the finger, faint
 * at the icon and bright at the finger, and a chip with the action's icon and name. Dim until the swipe is far
 * enough, then in the theme colour; fades out when the finger lifts. Takes no touches.
 */
class SwipeTrail(context: Context) : ComposeOverlay(context) {
    // screen points; drawn relative to where the trail sits ([origin]), which is only known once it is laid out
    private var origin by mutableStateOf(Offset.Zero)
    private var startX by mutableFloatStateOf(0f)
    private var startY by mutableFloatStateOf(0f)
    private var fingerX by mutableFloatStateOf(0f)
    private var fingerY by mutableFloatStateOf(0f)
    private var progress by mutableFloatStateOf(0f)
    private var armed by mutableStateOf(false)
    private var shown by mutableStateOf(false)
    private var action by mutableIntStateOf(0)
    private var label by mutableStateOf("")
    /** +1 when the page is below the bar, -1 when above: the chip sits ahead of the finger. */
    private var direction by mutableIntStateOf(1)

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        visibility = View.GONE
        setPage({ AppState.darkUi }) { Trail() }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility") // gestures only (drag, swipe, area pick): there is no click to perform
    override fun onTouchEvent(event: android.view.MotionEvent?): Boolean = false
    override fun dispatchTouchEvent(event: android.view.MotionEvent?): Boolean = false

    /** Starts the trail at the button's icon (screen point) for [actionId], named [name]. */
    fun start(actionId: Int, name: String, iconX: Float, iconY: Float, pageDirection: Int) {
        action = actionId
        label = name
        direction = pageDirection
        startX = iconX
        startY = iconY
        fingerX = startX
        fingerY = startY
        progress = 0f
        armed = false
        shown = true
        visibility = View.VISIBLE
    }

    /** The finger moved to the screen point; [howFar] is 0 to 1, [ready] true once letting go runs the action. */
    fun move(x: Float, y: Float, howFar: Float, ready: Boolean) {
        fingerX = x
        fingerY = y
        progress = howFar
        armed = ready
    }

    /** The finger lifted (or the touch was cancelled): fade out, or with [now] go at once (an action runs and may take a picture of the page, such as the tab's thumbnail). */
    fun end(now: Boolean = false) {
        shown = false
        if (now) visibility = View.GONE
    }

    @androidx.compose.runtime.Composable
    private fun Trail() {
        val fade by animateFloatAsState(
            if (shown) 1f else 0f,
            animationSpec = tween(if (shown) 90 else 220),
            label = "trail",
            finishedListener = { if (!shown) visibility = View.GONE },
        )
        val scheme = MaterialTheme.colorScheme
        val armedColour = scheme.primary
        val colour = if (armed) armedColour else lerp(scheme.onSurface.copy(alpha = 0.55f), armedColour.copy(alpha = 0.8f), progress * 0.5f)
        Box(Modifier.fillMaxSize().alpha(fade).onGloballyPositioned { origin = it.positionOnScreen() }) {
            val fromX = startX - origin.x
            val fromY = startY - origin.y
            val toX = fingerX - origin.x
            val toY = fingerY - origin.y
            Canvas(Modifier.fillMaxSize()) {
                val from = Offset(fromX, fromY)
                val to = Offset(toX, toY)
                // the glow: wide, faint strokes under a thin bright core, all fading toward the icon
                fun stroke(widthDp: Float, alpha: Float) {
                    drawLine(
                        Brush.linearGradient(listOf(colour.copy(alpha = alpha * 0.15f), colour.copy(alpha = alpha)), from, to),
                        from, to, strokeWidth = widthDp.dp.toPx(), cap = StrokeCap.Round,
                    )
                }
                stroke(18f, 0.10f)
                stroke(10f, 0.22f)
                stroke(3f, if (armed) 1f else 0.75f)
                // where the swipe started, and the finger
                drawCircle(colour.copy(alpha = 0.45f), radius = 4.dp.toPx(), center = from)
                drawCircle(colour.copy(alpha = 0.18f), radius = (12f + 6f * progress).dp.toPx(), center = to)
                drawCircle(colour, radius = 6.dp.toPx(), center = to)
            }
            if (action != 0) {
                val dark = AppState.darkUi
                val chipBack = if (armed) armedColour else scheme.surfaceContainerHigh
                val chipInk = if (armed) scheme.onPrimary else scheme.onSurface
                val ahead = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
                Row(
                    Modifier
                        .offset { IntOffset(toX.roundToInt(), (toY + direction * ahead).roundToInt()) }
                        .graphicsLayer {
                            // centred on the point, kept on the screen
                            val half = size.width / 2f
                            val parentWidth = this@SwipeTrail.width.toFloat()
                            val left = (toX - half).coerceIn(8f, (parentWidth - size.width - 8f).coerceAtLeast(8f))
                            translationX = left - toX
                            translationY = -size.height / 2f
                        }
                        .background(chipBack, RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painterResource(ImageUtil.iconResFor(action, if (dark) 1 else 0)), null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(chipInk),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = chipInk, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
