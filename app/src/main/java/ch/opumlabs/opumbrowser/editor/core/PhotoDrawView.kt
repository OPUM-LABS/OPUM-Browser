package ch.opumlabs.opumbrowser.editor.core

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import ch.opumlabs.opumbrowser.main.MainUtil
import java.util.Stack
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil

class PhotoDrawView(context: Context?, attrs: AttributeSet?) : View(context, attrs) {
    var hostContext: Context? = null
    var drawListener: PhotoDrawListener? = null
    var penSize: Float = 0f
    var penColor: Int = 0
    var penAlpha: Int = 0
    var erasing: Boolean = false
    var eraseWidth: Float = 0f
    var drawPaint: Paint? = null
    var drawPath: Path? = null
    var drawnLines: Stack<SaveLine>? = null
    var redoLines: Stack<SaveLine>? = null
    var moved: Boolean = false
    var touchX: Float = 0f
    var touchY: Float = 0f
    var drawEnabled: Boolean = false

    private fun drawing() {
        drawListener?.onDrawing(false)
    }

    interface PhotoDrawListener {
        fun onDrawing(isDrawing: Boolean)

        fun isDrawMode(): Boolean

        fun canDraw(): Boolean
    }

    class SaveLine {
        var path: Path? = null
        var paint: Paint? = null
    }

    fun setup(editorActivity: Context?) {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        hostContext = editorActivity
        penSize = ReadSettings.penSize.value.toFloat()
        penColor = ReadSettings.penColor.value
        penAlpha = ReadSettings.penAlpha.value
        eraseWidth = ReadSettings.eraseSize.value.toFloat()
        drawPath = Path()
        val paint = Paint()
        drawPaint = paint
        paint.setAntiAlias(true)
        drawPaint?.style = Paint.Style.STROKE
        drawPaint?.strokeCap = Paint.Cap.ROUND
        drawPaint?.strokeJoin = Paint.Join.ROUND
        drawPaint?.strokeWidth = ScreenUtil.dpToPx(hostContext, penSize)
        drawPaint?.setColor(penColor)
        drawPaint?.setAlpha(ColorUtil.alphaFromPercent(penAlpha))
        drawPaint?.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
        drawnLines = Stack()
        redoLines = Stack()
    }

    public override fun onDraw(canvas: Canvas) {
        val stack: Stack<SaveLine> = drawnLines ?: return
        for (saveLine in stack) {
            val linePath = saveLine.path ?: continue
            val linePaint = saveLine.paint ?: continue
            canvas.drawPath(linePath, linePaint)
        }
        val path = drawPath ?: return
        val paint = drawPaint ?: return
        canvas.drawPath(path, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val path = drawPath ?: return false
        val action = event.action
        val masked = event.actionMasked and action
        if (masked == 0) {
            val listener = drawListener
            if (listener != null && !listener.canDraw()) {
                moved = true
                this.touchX = event.x
                this.touchY = event.y
                val isDrawMode = listener.isDrawMode()
                drawEnabled = isDrawMode
                if (!isDrawMode) {
                    redoLines?.clear()
                    path.reset()
                    path.moveTo(this.touchX, this.touchY)
                    invalidate()
                }
                listener.onDrawing(true)
                return true
            }
            return false
        }
        if (masked == 2) {
            if (!moved) {
                return true
            }
            val touchX = event.x
            val touchY = event.y
            val dist = ScreenUtil.pointDistance(this.touchX, touchX, this.touchY, touchY)
            if (drawEnabled) {
                if (dist > 8.0f) {
                    drawEnabled = false
                    redoLines?.clear()
                    path.reset()
                    path.moveTo(this.touchX, this.touchY)
                } else {
                    return true
                }
            } else if (dist <= 4.0f) {
                return true
            }
            val px = this.touchX
            val py = this.touchY
            path.quadTo(px, py, (touchX + px) / 2.0f, (touchY + py) / 2.0f)
            this.touchX = touchX
            this.touchY = touchY
            invalidate()
            return true
        }
        if (masked != 1 && masked != 3) {
            if (masked == 6 && ((action and 0xFF00) shr 8) == 0) {
                moved = false
            }
            return true
        }
        moved = false
        if (!drawEnabled) {
            path.lineTo(this.touchX, this.touchY)
            val saveLine = SaveLine()
            saveLine.path = Path(path)
            saveLine.paint = Paint(drawPaint)
            drawnLines?.push(saveLine)
            path.reset()
            invalidate()
        }
        drawEnabled = false
        if (drawListener != null) {
            post { drawing() }
        }
        return true
    }

    fun setEraseMode(erasing: Boolean) {
        if (this.erasing == erasing) {
            return
        }
        this.erasing = erasing
        val paint = drawPaint ?: return
        val editorActivity = hostContext
        if (erasing) {
            paint.strokeWidth = ScreenUtil.dpToPx(editorActivity, eraseWidth)
            drawPaint?.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        } else {
            paint.strokeWidth = ScreenUtil.dpToPx(editorActivity, penSize)
            drawPaint?.setColor(penColor)
            drawPaint?.setAlpha(ColorUtil.alphaFromPercent(penAlpha))
            drawPaint?.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_OVER)
        }
    }

    fun setEraseSize(size: Int) {
        val paint = drawPaint ?: return
        val eraseWidth = size.toFloat()
        if (this.eraseWidth == eraseWidth) {
            return
        }
        this.eraseWidth = eraseWidth
        paint.strokeWidth = ScreenUtil.dpToPx(hostContext, eraseWidth)
    }

    fun setListener(photoDrawListener: PhotoDrawListener?) {
        drawListener = photoDrawListener
    }
}
