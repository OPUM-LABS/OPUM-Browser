package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.MainConst
import androidx.compose.ui.Alignment
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.quick.QuickView

/**
 * The page / tile loading bar. State and API as before (progress `progressValue` of `maxValue`, colours via [applyColors], indeterminate mode via
 * [applyMode], fake progress via [increaseTo], header mode with a gradient backdrop, right-to-left via [rtl]); drawn with Compose: an M3
 * `LinearProgressIndicator` (its own animation for the indeterminate mode, which replaces the old hand-run animators).
 */
class MyProgressBar : ComposeOverlay {
    var quickTarget: Int = 0
    var stepRunnable: Runnable?
    var increaseRunnable: Runnable?
    var loopOn: Boolean = false
    var rtl: Boolean = false
    var active: Boolean = false
    var fixedColor: Boolean = false
    var showTrack: Boolean = false
    var barColor: Int = 0
    var trackTint: Int = 0
    var barHeightPx: Int = 0
    /** Placed above the bar (the address bar is at the bottom): the line hugs the slot's lower edge and the track fades upwards. */
    var alongTopEdge: Boolean = false
    var barPaint: Paint? = null
    var trackPaint: Paint? = null
    var viewWidth: Int = 0
    var maxValue: Int = 0
    var increaseTarget: Int = 0
    var progressValue: Float = 0f
    var indeterminate: Boolean = false
    var loopFlag: Boolean = false
    var drawSkipped: Boolean = false
    var progressListener: MyProgressListener? = null
    var pendingQuick: QuickView? = null

    private fun stepQuickNow() {
        val quickView = pendingQuick
        pendingQuick = null
        if (quickView == null || !quickView.isDragging()) {
            return
        }
        stepQuick(quickView, quickTarget)
    }

    private fun increaseToNow() {
        increaseTo(false, increaseTarget, null)
    }

    interface MyProgressListener {
        fun onFinished()

        fun targetProgress(): Int

        fun isLoading(): Boolean
    }

    private var tick by mutableIntStateOf(0)

    constructor(context: Context) : super(context) {
        stepRunnable = Runnable { stepQuickNow() }
        increaseRunnable = Runnable { increaseToNow() }
        setupBar(context, false)
        setPage({ false }) { Bar() }
    }

    @androidx.compose.runtime.Composable
    private fun Bar() {
        val bar = this@MyProgressBar
        @Suppress("UNUSED_VARIABLE") val tickNow = tick
        if (!bar.active || bar.drawSkipped) return
        val density = LocalDensity.current
        val barHeight = with(density) { bar.barHeightPx.toDp() }
        val fill = bar.barPaint?.color ?: 0
        val track = bar.trackPaint
        Box(Modifier.fillMaxSize()) {
            if (bar.showTrack && bar.trackTint != 0 && track != null && !bar.indeterminate) {
                val trackTint = bar.trackTint
                val gradientHeight = MainApp.dp4.toFloat()
                Canvas(Modifier.fillMaxSize()) {
                    if (bar.alongTopEdge) {
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color(trackTint), 1f to Color(trackTint), startY = size.height - gradientHeight, endY = size.height),
                            Offset.Zero, Size(size.width, size.height),
                        )
                    } else {
                        drawRect(
                            Brush.verticalGradient(0f to Color(trackTint), 0.5f to Color(trackTint), 1f to Color.Transparent, startY = 0f, endY = gradientHeight),
                            Offset.Zero, Size(size.width, size.height),
                        )
                    }
                }
            }
            val trackColor = if (track != null && !bar.showTrack) Color(track.color) else Color.Transparent
            val direction = if (bar.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                val lineAt = if (bar.alongTopEdge) Modifier.align(Alignment.BottomCenter) else Modifier
                if (bar.indeterminate) {
                    LinearProgressIndicator(
                        modifier = lineAt.fillMaxWidth().height(barHeight),
                        color = Color(fill), trackColor = trackColor, strokeCap = StrokeCap.Butt, gapSize = 0.dp,
                    )
                } else {
                    val max = if (bar.maxValue <= 0) 1 else bar.maxValue
                    val value = (bar.progressValue / max).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { value },
                        modifier = lineAt.fillMaxWidth().height(barHeight),
                        color = Color(fill), trackColor = trackColor, strokeCap = StrokeCap.Butt, gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }

    private fun setProgress2(progressValue: Float) {
        var progressValue = progressValue
        this.progressValue = progressValue
        if (progressValue < 0.0f) {
            this.progressValue = 0.0f
            progressValue = 0.0f
        } else {
            val maxValue = this.maxValue
            if (progressValue > maxValue) {
                progressValue = maxValue.toFloat()
                this.progressValue = progressValue
            }
        }
        invalidate()
    }


    fun setupBar(context: Context?, fixedColor: Boolean) {
        rtl = isRtl(context)
        active = true
        if (fixedColor) {
            this.fixedColor = true
            showTrack = true
            drawSkipped = true
            barHeightPx = MainApp.dp4 / 2
        } else {
            barColor = 0
            barHeightPx = MainApp.dp4
        }
        trackTint = 0
        maxValue = 100
        val paint = Paint()
        this.barPaint = paint
        paint.setAntiAlias(true)
        val barPaint = this.barPaint
        val style = Paint.Style.FILL
        barPaint?.style = style
        if (this.fixedColor) {
            if (!AppState.darkUi) {
                this.barPaint?.setColor(barColor)
                return
            } else {
                barColor = 0xC8FFFFFF.toInt()
                this.barPaint?.setColor(0xC8FFFFFF.toInt())
                return
            }
        }
        val trackPaint = Paint()
        this.trackPaint = trackPaint
        trackPaint.setAntiAlias(true)
        this.trackPaint?.style = style
        if (AppState.darkUi) {
            barColor = MainConst.TEXT_LIGHT
            trackTint = 0xFF3F3F3F.toInt()
            this.barPaint?.setColor(MainConst.TEXT_LIGHT)
            this.barPaint?.setAlpha(200)
            this.trackPaint?.setColor(trackTint)
            return
        }
        barColor = 0xFF3949AB.toInt()
        trackTint = 0xFFECECEC.toInt()
        this.barPaint?.setColor(0xFF3949AB.toInt())
        this.barPaint?.setAlpha(200)
        this.trackPaint?.setColor(trackTint)
    }

    fun startBar() {
        drawSkipped = false
        progressListener = null
        progressValue = 0.0f
        super.setVisibility(View.VISIBLE)
    }

    fun release() {
        active = false
        barPaint = null
        trackPaint = null
        progressListener = null
    }

    fun applyColors(barColor: Int, trackTint: Int) {
        var barColor = barColor
        val found: Boolean
        if (!fixedColor && AppState.darkUi && barColor == 0xFF3949AB.toInt()) {
            barColor = MainConst.TEXT_LIGHT
        }
        var tinted = true
        if (this.barColor != barColor) {
            this.barColor = barColor
            if (barPaint == null) {
                val paint = Paint()
                barPaint = paint
                paint.setAntiAlias(true)
                barPaint?.style = Paint.Style.FILL
            }
            barPaint?.setColor(this.barColor)
            if (!fixedColor) {
                barPaint?.setAlpha(200)
            }
            found = true
        } else {
            found = false
        }
        if (!fixedColor || this.trackTint == trackTint) {
            tinted = found
        } else {
            this.trackTint = trackTint
            if (trackPaint == null) {
                val paint = Paint()
                trackPaint = paint
                paint.setAntiAlias(true)
                trackPaint?.style = Paint.Style.FILL
            }
            if (showTrack) {
                val trackTintNow = this.trackTint
                val paint: Paint? = if (trackTintNow != 0) trackPaint else null
                if (trackTintNow != 0 && paint != null) {
                    paint.setShader(
                        LinearGradient(
                            0.0f,
                            0.0f,
                            0.0f,
                            MainApp.dp4.toFloat(),
                            intArrayOf(trackTintNow, trackTintNow, 0),
                            floatArrayOf(0.0f, 0.5f, 1.0f),
                            Shader.TileMode.REPEAT
                        )
                    )
                }
            } else {
                trackPaint?.setColor(this.trackTint)
            }
        }
        if (tinted) {
            invalidate()
        }
    }

    var max: Int
        get() = this.maxValue
        set(i) {
            if (this.maxValue == i) {
                return
            }
            this.maxValue = if (i == 0) 1 else i
            invalidate()
        }

    var progress: Float
        get() = this.progressValue
        set(f) {
            this.progressListener = null
            setProgress2(f)
        }

    fun applyMode(indeterminate: Boolean, loopFlag: Boolean) {
        if (this.indeterminate == indeterminate && this.loopFlag == loopFlag) {
            return
        }
        this.indeterminate = indeterminate
        this.loopFlag = loopFlag
        if (loopFlag) {
            applyLoop(true)
        } else {
        }
        invalidate()
    }

    fun stepQuick(quickView: QuickView?, quickTarget: Int) {
        if (!active || quickTarget == 0) {
            return
        }
        this.quickTarget = quickTarget
        val progress = Math.round(progressValue)
        if (progress < quickTarget) {
            this.progress = (progress + 1).toFloat()
            stepRunnable?.let { runnable ->
                pendingQuick = quickView
                removeCallbacks(runnable)
                post(runnable)
            }
        }
    }

    override fun invalidate() {
        if (active) {
            super.invalidate()
            tick++
        }
    }

    fun applyLoop(loopOn: Boolean) {
        // the indeterminate mode is drawn by the M3 indicator
        this.loopOn = loopOn
        invalidate()
    }

    fun increaseTo(fixedColor: Boolean, increaseTarget: Int, myProgressListener: MyProgressListener?) {
        this.increaseTarget = increaseTarget
        if (fixedColor) {
            if (this.progressListener != null) {
                return
            }
            this.progressListener = myProgressListener
            progressValue = 0.0f
        }
        val progressListener = this.progressListener ?: return
        if (progressValue >= 100.0f) {
            if (!progressListener.isLoading()) {
                this.progressListener?.let { progressListenerNow ->
                    progressListenerNow.onFinished()
                    setSkipDraw(true)
                    return
                }
                return
            }
            progressValue = 0.0f
        }
        val target = progressListener.targetProgress()
        if (target != 0) {
            setProgress2(target.toFloat())
        } else {
            setProgress2(progressValue + this.increaseTarget)
        }
        setSkipDraw(false)
        val runnable = increaseRunnable ?: return
        removeCallbacks(runnable)
        post(runnable)
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        viewWidth = width
        if (maxValue == 0) {
            maxValue = 1
        }
        if (loopFlag) {
            applyLoop(true)
        }
    }

    fun setHeader(fixedColor: Boolean) {
        this.fixedColor = fixedColor
        if (fixedColor) {
            if (!AppState.darkUi) {
                barPaint?.setColor(barColor)
            } else {
                barColor = 0xC8FFFFFF.toInt()
                barPaint?.setColor(0xC8FFFFFF.toInt())
            }
        }
    }

    fun setSkipDraw(drawSkipped: Boolean) {
        if (this.drawSkipped == drawSkipped) {
            return
        }
        this.drawSkipped = drawSkipped
        if (drawSkipped) {
            progressListener = null
        }
        if (showTrack) {
            super.setVisibility(if (this.drawSkipped) View.GONE else View.VISIBLE)
        }
        invalidate()
    }

    override fun setVisibility(visibility: Int) {
        if (visibility != View.VISIBLE) {
            progressListener = null
        }
        super.setVisibility(visibility)
    }

    constructor(context: Context, i: Int) : super(context) {
        this.stepRunnable = Runnable { stepQuickNow() }
        this.increaseRunnable = Runnable { increaseToNow() }
        setupBar(context, true)
        setPage({ false }) { Bar() }
    }

    companion object {
    }
}
