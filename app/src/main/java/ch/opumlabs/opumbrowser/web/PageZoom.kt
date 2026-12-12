package ch.opumlabs.opumbrowser.web

import android.view.Choreographer
import kotlin.math.pow

/**
 * Zooms a page without two fingers (2026-12-12): in small steps for the scroll stick ([PageStick]), and gliding to a spot
 * or back to the normal size ([PageDoubleTap]). The web engine keeps to the page's limits, which the page scripts widen on
 * pages that forbid zooming (Settings › Web content). Its "can zoom in" is not asked: on a page that stands still it
 * still tells the limits from before that.
 */
object PageZoom {
    const val INTO = 2f
    private const val INTO_FRAMES = 14
    /** A few frames more to put the spot right, once the engine knows the page's new size. */
    private const val SETTLE_FRAMES = 4
    private const val OUT_STEP = 0.86f
    private const val OUT_FRAMES = 40

    /** The glide that runs, so a new one ends it. */
    private var run = 0

    fun by(page: WebNestView, factor: Float) {
        run++
        step(page, factor)
    }

    /** Larger than the page's normal size. */
    @Suppress("DEPRECATION") // the engine tells it only here
    fun zoomed(page: WebNestView): Boolean = page.canZoomOut()

    /** Glides back to the page's normal size. */
    fun reset(page: WebNestView) = glide(page, OUT_FRAMES) {
        zoomed(page).also { if (it) step(page, OUT_STEP) }
    }

    /** Glides to [size] times the size, the spot [x], [y] (px in the page's view) staying where it is. */
    fun into(page: WebNestView, x: Float, y: Float, size: Float = INTO) {
        val startX = page.scrollX + x
        val startY = page.scrollY + y
        glide(page, INTO_FRAMES + SETTLE_FRAMES) { frame ->
            if (frame <= INTO_FRAMES) step(page, size.pow(1f / INTO_FRAMES))
            // the engine zooms around the middle: keep the spot under the finger
            val grown = size.pow(frame.coerceAtMost(INTO_FRAMES).toFloat() / INTO_FRAMES)
            page.scrollTo((startX * grown - x).toInt().coerceAtLeast(0), (startY * grown - y).toInt().coerceAtLeast(0))
            true
        }
    }

    private fun step(page: WebNestView, factor: Float) {
        if (page.isAttachedToWindow) page.zoomBy(factor.coerceIn(0.5f, 2f))
    }

    /** Runs [step] with the frame's number, from 1, for at most [frames] frames or until it says false. */
    private fun glide(page: WebNestView, frames: Int, step: (Int) -> Boolean) {
        val mine = ++run
        var frame = 0
        Choreographer.getInstance().postFrameCallback(object : Choreographer.FrameCallback {
            override fun doFrame(now: Long) {
                if (mine != run || !page.isAttachedToWindow || ++frame > frames || !step(frame)) return
                Choreographer.getInstance().postFrameCallback(this)
            }
        })
    }

    /** A finger is on the page: a glide must not go on under it. */
    fun stop() { run++ }
}
