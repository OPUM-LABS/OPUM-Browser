package ch.opumlabs.opumbrowser.web

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.window.BackEvent
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.ui.browser.LiquidEdge

/**
 * The system back gesture in the browser as a drop of thick liquid (2026-12-10, owner: "more eye candy" than the plain
 * arrow). Android draws its own arrow, which apps cannot change; on Android 14 and later the browser follows the
 * gesture (predictive back) and draws a liquid bulge under that arrow: it comes out of the edge at the finger, trails
 * it up and down, swells into a drop once letting go goes back, and flows back into the edge when let go or cancelled.
 * Back itself is unchanged: the browser's own back callback (MainActivity.backKeyStep) feeds this and still does the back.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@android.annotation.SuppressLint("ViewConstructor") // made in code only, never from a layout file
class BackLiquid private constructor(activity: android.app.Activity) : ComposeOverlay(activity) {
    private var progress by mutableFloatStateOf(0f)
    /** Where Android's arrow is (view y): the liquid stays under it. */
    private var fingerY by mutableFloatStateOf(-1f)
    private var startY = 0f
    private var left by mutableStateOf(true)
    private var held by mutableStateOf(false)
    private var started by mutableIntStateOf(0)

    init {
        isClickable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        setPage({ true }) {
            val out by animateFloatAsState(
                // Android's progress reaches 1 only far out: the liquid is fully out at about half of it
                if (held) (progress * 2f).coerceAtMost(1f) else 0f,
                if (held) spring(dampingRatio = 0.55f, stiffness = 900f) else tween(260),
                label = "out",
            )
            val pop by animateFloatAsState(if (held && progress > 0.45f) 1f else 0f, spring(dampingRatio = 0.35f, stiffness = 500f), label = "pop")
            // starts at the finger, then trails it like something thick
            val follow = remember { Animatable(fingerY) }
            var lastStart by remember { mutableIntStateOf(-1) }
            LaunchedEffect(fingerY, started) {
                if (started != lastStart) { lastStart = started; follow.snapTo(fingerY) }
                else follow.animateTo(fingerY, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
            }
            // the liquid comes out where Android's arrow is ([arrowAt]), the arrow at its tip
            LiquidEdge(out, pop, follow.value, left, null, drop = false)
        }
    }

    /** A back gesture started at [edge] (BackEvent.EDGE_*), finger at window height [y]. */
    fun started(edge: Int, y: Float) {
        if (edge != BackEvent.EDGE_LEFT && edge != BackEvent.EDGE_RIGHT) return
        left = edge == BackEvent.EDGE_LEFT
        startY = toView(y)
        startArrow = arrowStart(startY)
        fingerY = startArrow
        progress = 0f
        started++
        held = true
    }

    /** The gesture moved: [value] 0..1 how far, finger at window height [y]. */
    fun moved(value: Float, y: Float) {
        if (!held) return
        progress = value
        fingerY = arrowAt(toView(y))
    }

    /** Let go or cancelled: the liquid flows back into the edge. */
    fun ended() {
        held = false
    }

    /**
     * Android's arrow does not follow the finger up and down: from where it starts ([arrowStart]) it moves only about 15 %
     * of the finger's way (measured 2026-12-10; a liquid that followed the finger ran away from the arrow).
     */
    private fun arrowAt(viewY: Float): Float = startArrow + (viewY - startY) * 0.15f

    /**
     * Where the arrow appears: 64 dp above the finger, but never closer than about 134 dp to the top or bottom of the
     * screen (measured 2026-12-10: a swipe that starts near an edge has its arrow held there; the liquid came out
     * too high / too low before, or in the middle at the very top). On a phone with a camera cutout the arrow's window
     * stays clear of the cutout, so the limit counts from below it (owner's phone, 2026-12-10).
     */
    private fun arrowStart(viewY: Float): Float {
        val dp = resources.displayMetrics.density
        val margin = 134f * dp
        val cutout = rootWindowInsets?.getInsets(android.view.WindowInsets.Type.displayCutout())
        val top = margin + (cutout?.top ?: 0)
        val bottom = height - margin - (cutout?.bottom ?: 0)
        val wanted = viewY - 64f * dp
        return if (bottom > top) wanted.coerceIn(top, bottom) else height / 2f
    }

    private var startArrow = 0f

    private fun toView(windowY: Float): Float {
        val at = IntArray(2)
        getLocationInWindow(at)
        return windowY - at[1]
    }

    companion object {
        /** Adds the liquid over [activity]'s screen (Android 14 and later); its back callback feeds it. */
        fun install(activity: android.app.Activity): BackLiquid? {
            val decor = activity.window?.decorView as? ViewGroup ?: return null
            val liquid = BackLiquid(activity)
            decor.addView(liquid, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return liquid
        }
    }
}
