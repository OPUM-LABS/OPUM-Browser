package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.state.AppState
import android.graphics.Paint
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * Drawing of one page's swipe shade: the shade, wall and edge paints with their colours and alpha. [drawBackdrop] marks
 * a page being swiped, [drawBackdropOnce] a start page with a picture just paused or resumed. The start page draws its
 * picture itself (`StartPageHost`, 2026-12-03). Held by [WebNestView.shade].
 */
class PageShade(private val view: WebNestView) {
    var drawBackdrop: Boolean = false
    var shadeAlpha: Int = 0
    var shadePaint: Paint? = null
    var wallPaint: Paint? = null
    var edgePaint: Paint? = null
    var shadeColor: Int = 0
    var lastWallColor: Int = 0
    var edgeColor: Int = 0
    var drawBackdropOnce: Boolean = false

    private val wallColor: Int
        get() {
            if (ColorUtil.isDarkBars(view.startPage)) {
                return 0
            }
            return if (AppState.darkWeb) 0xFF000000.toInt() else -1
        }

    fun clearBackdropTask(): Runnable {
        return Runnable {
            if (drawBackdrop || drawBackdropOnce) {
                drawBackdrop = false
                drawBackdropOnce = false
                view.invalidate()
            }
        }
    }

    fun updateShadeAlpha() {
        if (shadePaint == null || wallPaint == null || edgePaint == null) {
            return
        }
        val width = view.getWidth()
        if (width == 0) {
            shadeAlpha = 0
            return
        }
        var swipeOffset = view.swipeOffset
        if (!view.layoutRtl) {
            swipeOffset = width - swipeOffset
        }
        val alpha = ((swipeOffset / width) * 161.0f).toInt()
        shadeAlpha = alpha
        if (alpha != 0) {
            val color = if (AppState.darkWeb) 0xFF000000.toInt() else -1
            val wallColor = this.wallColor
            val edgeColor = shadeAlpha shl 24
            if (shadeColor != color) {
                shadeColor = color
                shadePaint?.setColor(color)
            }
            if (lastWallColor != wallColor) {
                lastWallColor = wallColor
                if (wallColor != 0) {
                    wallPaint?.setColor(wallColor)
                }
            }
            if (this.edgeColor != edgeColor) {
                this.edgeColor = edgeColor
                edgePaint?.setColor(edgeColor)
            }
        }
    }

    fun ensureShadePaints() {
        if (this.shadePaint == null) {
            val paint = Paint()
            this.shadePaint = paint
            paint.style = Paint.Style.FILL
        }
        if (wallPaint == null) {
            val shadePaint = Paint()
            wallPaint = shadePaint
            shadePaint.style = Paint.Style.FILL
        }
        if (this.edgePaint == null) {
            val edgePaint = Paint()
            this.edgePaint = edgePaint
            edgePaint.style = Paint.Style.FILL
        }
    }
}
