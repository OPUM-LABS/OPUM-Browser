package ch.opumlabs.opumbrowser.view

import android.view.Gravity
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarSize
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasBottomTitle
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomBarHeightPref
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomInsetTotal
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefEditor.Companion.withAlpha
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass

class MyBarFrame(webViewActivity: WebViewActivity) : FrameLayout(webViewActivity) {
    var isTop: Boolean = false
    var lineColor: Int = 0
    var lineHalf: Float
    var linePaint: Paint?
    var lineAlpha: Int = 0
    var touchOff: Boolean = false
    var roundOn: Boolean = false
    var roundBottom: Boolean = false
    var lastTabBar: Int = 0
    var mainBar: View? = null
    var secondBar: View? = null
    var tabBarView: View? = null

    /** The rounded bar's shape (round bars): the clip and, with the glass look, its light edge. */
    private fun roundRect(): android.graphics.Rect {
        val width = width
        val height = height
        val dp4Px = MainApp.dp4
        if (!isTop || !hasBottomTitle()) return android.graphics.Rect(dp4Px, 0, width - dp4Px, height)
        return when (BrowserSettings.tabBar.value) {
            1 -> android.graphics.Rect(dp4Px, 0, width - dp4Px, height - dp4Px)
            2 -> android.graphics.Rect(dp4Px, dp4Px, width - dp4Px, height)
            else -> android.graphics.Rect(dp4Px, MainApp.dp8, width - dp4Px, height - MainApp.dp8)
        }
    }

    internal inner class BarOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (outline != null && this@MyBarFrame.roundOn) outline.setRoundRect(roundRect(), MainApp.dp16.toFloat())
        }
    }

    /** On the start page (its picture shows behind the bar with the glass look). */
    private var onStartPage = false
    private val glassPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val glassSpot = IntArray(2)
    private val glassFrom = android.graphics.Rect()
    private val glassTo = android.graphics.RectF()
    private val edgeRect = android.graphics.RectF()

    /**
     * The glass look on the start page: the blurred picture under the bar's tint, placed where the picture is on the
     * screen (it fills the screen, see `PageShade.drawDarkBackdrop`). False when there is nothing to draw.
     */
    private fun drawGlassBackdrop(canvas: Canvas): Boolean {
        if (!Glass.on() || !ColorUtil.isDarkBars(onStartPage)) return false
        val screenW = MainActivity.screenWidth
        val screenH = MainActivity.screenHeight
        if (screenW == 0 || screenH == 0) return false
        val blurred = Glass.blurredOf(ch.opumlabs.opumbrowser.main.ImageUtil.backupBitmap(context, screenW > screenH)) ?: return false
        getLocationInWindow(glassSpot)
        glassFrom.set(0, 0, blurred.width, blurred.height)
        glassTo.set(-glassSpot[0].toFloat(), -glassSpot[1].toFloat(), (screenW - glassSpot[0]).toFloat(), (screenH - glassSpot[1]).toFloat())
        canvas.drawBitmap(blurred, glassFrom, glassTo, glassPaint)
        return true
    }

    /** With the glass look the bar casts no shadow: it would show through the see-through bar as a dark band. */
    private fun applyGlassShadow() {
        val elevation = if (Glass.on()) 0f else MainApp.dp4 * 0.75f
        if (getElevation() != elevation) setElevation(elevation)
    }

    private fun updateLayoutNow() {
        updateLayout()
    }

    init {
        setOutlineProvider(ViewOutlineProvider.BOUNDS)
        setElevation(MainApp.dp4 * 0.75f)
        val f = MainApp.dp1.toFloat()
        this.lineHalf = f / 2.0f
        val paint = Paint()
        this.linePaint = paint
        paint.setAntiAlias(true)
        this.linePaint?.style = Paint.Style.STROKE
        this.linePaint?.strokeWidth = f
    }

    private val barMgnBot: Int
        get() {
            val i = if (BrowserSettings.tabBar.value == 3) PdfSettings.tabHeight.value else 0
            return if (!PdfSettings.topToBottom.value || MainActivity.splitLand) i else topBarSize() + i
        }

    private val barMgnTab: Int
        get() {
            val i = BrowserSettings.tabBar.value
            if (i == 2) {
                if (PdfSettings.topToBottom.value) {
                    return 0
                }
                return topBarSize()
            }
            if (i != 4) {
                return 0
            }
            if (!PdfSettings.topToBottom.value) {
                return ScreenUtil.bottomBarHeightPref()
            }
            if (MainActivity.splitLand) {
                return max(topBarSize(), ScreenUtil.bottomBarHeightPref())
            }
            return ScreenUtil.bottomBarHeightPref() + topBarSize()
        }

    private val barMgnTop: Int
        get() {
            val atBottom = PdfSettings.topToBottom.value
            val i = BrowserSettings.tabBar.value
            if (atBottom) {
                if (i == 3) {
                    return PdfSettings.tabHeight.value
                }
                return 0
            }
            if (i == 1) {
                return PdfSettings.tabHeight.value
            }
            return 0
        }

    private fun setChildAlpha(alpha: Float) {
        val childCount = getChildCount()
        if (childCount != 0) {
            for (index in 0..<childCount) {
                val childAt = getChildAt(index)
                childAt?.setAlpha(alpha)
            }
        }
    }

    private fun setChildVisible(visibility: Int) {
        val childCount = getChildCount()
        if (childCount != 0) {
            for (index in 0..<childCount) {
                val childAt = getChildAt(index)
                childAt?.setVisibility(visibility)
            }
        }
    }

    /** Sets the bar's shape; true when it changed (the bar then needs a redraw: its edge line follows the shape). */
    private fun setRoundClip(roundOn: Boolean): Boolean {
        if (isTop) {
            val bottomTitle = hasBottomTitle()
            if (this.roundOn == roundOn && roundBottom == bottomTitle && lastTabBar == BrowserSettings.tabBar.value) {
                return false
            }
            this.roundOn = roundOn
            roundBottom = bottomTitle
            lastTabBar = BrowserSettings.tabBar.value
        } else if (this.roundOn == roundOn) {
            return false
        } else {
            this.roundOn = roundOn
        }
        if (!roundOn) {
            setClipToOutline(false)
            // a soft shadow on the bar's edges (seen where the page scrolls under the bar)
            setOutlineProvider(ViewOutlineProvider.BOUNDS)
        } else {
            setOutlineProvider(BarOutline())
            setClipToOutline(true)
        }
        return true
    }

    fun setChild(view: View?, index: Int) {
        val barMgnTab: Int
        if (index == 0) {
            mainBar = view
        } else if (index == 1) {
            secondBar = view
        } else if (index == 2) {
            tabBarView = view
        }
        updateVisibility()
        val width = childWidth(index)
        val height = childHeight(index)
        if (index == 0) {
            barMgnTab = barMgnTop
        } else if (index == 1) {
            barMgnTab = barMgnBot
        } else {
            barMgnTab = if (index == 2) this.barMgnTab else 0
        }
        val layoutParams = LayoutParams(width, height)
        layoutParams.topMargin = barMgnTab
        if (index == 1) {
            layoutParams.gravity = Gravity.END
        } else {
            layoutParams.gravity = Gravity.START
        }
        if (index == 3) {
            setChildVisible(8)
        }
        addView(view, layoutParams)
    }

    fun updateLayout() {
        updateVisibility()
        val mainChanged = layoutChild(mainBar, 0)
        val secondChanged = layoutChild(secondBar, 1)
        val tabBarChanged = layoutChild(tabBarView, 2)
        if (mainChanged || secondChanged || tabBarChanged) {
            requestLayout()
        }
    }

    fun layoutChild(view: View?, index: Int): Boolean {
        val barMgnTab: Int
        val layoutParams: LayoutParams? = if (view != null) (view.layoutParams as LayoutParams?) else null
        if (view != null && layoutParams != null) {
            val width = childWidth(index)
            val height = childHeight(index)
            if (index == 0) {
                barMgnTab = barMgnTop
            } else if (index == 1) {
                barMgnTab = barMgnBot
            } else {
                barMgnTab = if (index == 2) this.barMgnTab else 0
            }
            if (layoutParams.width != width || layoutParams.height != height || layoutParams.topMargin != barMgnTab) {
                layoutParams.width = width
                layoutParams.height = height
                layoutParams.topMargin = barMgnTab
                return true
            }
        }
        return false
    }

    fun reapplyRound() {
        if (setRoundClip(roundOn)) invalidate()
    }

    public override fun dispatchDraw(canvas: Canvas) {
        val target: Canvas
        val height = getHeight()
        if (height == 0) {
            return
        }
        val lineColor = this.lineColor
        drawGlassBackdrop(canvas)
        if (lineColor != 0) {
            canvas.drawColor(lineColor)
        }
        target = canvas
        super.dispatchDraw(target)
        // the hairline on the edge that faces the page, drawn over the bars so nothing covers it; a round glass bar
        // gets its light edge all the way round
        val paint = linePaint
        if (lineAlpha != 0 && paint != null && roundOn) {
            edgeRect.set(roundRect())
            edgeRect.inset(lineHalf, lineHalf)
            val corner = MainApp.dp16.toFloat() - lineHalf
            target.drawRoundRect(edgeRect, corner, corner, paint)
        } else if (lineAlpha != 0 && paint != null) {
            val lineHalf = this.lineHalf
            if (isTop) {
                val bottom = height.toFloat()
                target.drawLine(0.0f, bottom - lineHalf, getWidth().toFloat(), bottom - lineHalf, paint)
            } else {
                target.drawLine(0.0f, lineHalf, getWidth().toFloat(), lineHalf, paint)
            }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (touchOff) {
            return true
        }
        // A touch on the bar never reaches the page behind it (the page runs under the bars). A button that does not
        // take the touch (the tab button while it is being set up for a new page, the gaps between buttons) used to
        // leave it unconsumed, and the link right behind the bar was tapped (owner, 2026-11-20: "About Google" on
        // google.com behind the tab button).
        super.dispatchTouchEvent(event)
        return true
    }

    fun updateVisibility() {
        if ((if (isTop) topBarHeight() else ScreenUtil.bottomInsetTotal()) != 0) {
            setVisibility(View.VISIBLE)
        } else if (isTop) {
            setVisibility(View.INVISIBLE)
        } else {
            setVisibility(View.GONE)
        }
    }

    fun childHeight(index: Int): Int {
        if (index == 0) {
            return if (PdfSettings.topToBottom.value && MainActivity.splitLand) max(topBarSize(), ScreenUtil.bottomBarHeightPref()) else topBarSize()
        }
        if (index == 1) {
            return if (PdfSettings.topToBottom.value && MainActivity.splitLand) max(topBarSize(), ScreenUtil.bottomBarHeightPref()) else ScreenUtil.bottomBarHeightPref()
        }
        if (index == 2) {
            return PdfSettings.tabHeight.value
        }
        val barSize = if (isTop) topBarSize() else ScreenUtil.bottomBarHeightPref()
        val dp48Px = MainApp.dp48
        return if (barSize < dp48Px) dp48Px else barSize
    }

    fun childWidth(index: Int): Int {
        if (index == 0) {
            if (PdfSettings.topToBottom.value && MainActivity.splitLand) {
                return MyBarView.splitWidth(getWidth(), true)
            }
            return -1
        }
        if (index == 1 && PdfSettings.topToBottom.value && MainActivity.splitLand) {
            return MyBarView.splitWidth(getWidth(), false)
        }
        return -1
    }

    fun removeChild(view: View?) {
        removeView(view)
        setChildVisible(0)
    }

    fun applyTint(roundOn: Boolean, onStartPage: Boolean) {
        val tint = ColorUtil.barTint(ColorUtil.bottomBarColor(), onStartPage)
        // a step off pure white / black, so the bar stands apart from a white / black page (2026-11-19); the theme
        // colour when the bars take it
        setTone(if (tint == 0) BAR_LIGHT else if (tint == 1) BAR_DARK else tint, EditorSettings.botAlpha.value, roundOn, onStartPage)
    }

    fun applyTintFor(themeColor: Int, roundOn: Boolean, onStartPage: Boolean) {
        val tint = ColorUtil.barTint(themeColor, onStartPage)
        // the top bar's transparency (layout editor, 2026-11-19), like the bottom bar's in [applyTint]
        setTone(if (tint == 0) BAR_LIGHT else if (tint == 1) BAR_DARK else tint, EditorSettings.topAlpha.value, roundOn, onStartPage)
    }

    /** The bar's colour [base] at the transparency slider's [alpha] ([Glass.barAlpha]), its edge line and its shape. */
    private fun setTone(base: Int, alpha: Int, roundOn: Boolean, startPage: Boolean) {
        // the glass look redraws on the start page (its picture may be new)
        var changed = glassRedraw(startPage)
        val color = PrefEditor.withAlpha(base, Glass.barAlpha(alpha))
        if (lineColor != color) {
            lineColor = color
            changed = true
        }
        val paint = linePaint
        val edge = edgeColor(color, roundOn)
        if (paint != null && lineAlpha != edge) {
            lineAlpha = edge
            paint.setColor(edge)
            changed = true
        }
        // with the glass look the edge colour is the same round or square, so a new shape alone must redraw too: else
        // the round edge from the start page stayed on a web page until the screen was rebuilt (owner, 2026-12-03)
        if (setRoundClip(roundOn)) changed = true
        if (changed) invalidate()
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (PdfSettings.topToBottom.value) {
            post(Runnable { updateLayoutNow() })
        }
    }

    fun setDisabled(touchOff: Boolean) {
        if (this.touchOff == touchOff) {
            return
        }
        this.touchOff = touchOff
        setChildAlpha(if (touchOff) 0.4f else 1.0f)
        invalidate()
    }

    fun setIsTop(isTop: Boolean) {
        this.isTop = isTop
    }

    /** Redraw needed for the glass look on the start page; also sets the shadow and remembers [startPage]. */
    private fun glassRedraw(startPage: Boolean): Boolean {
        onStartPage = startPage
        applyGlassShadow()
        return Glass.on() && ColorUtil.isDarkBars(startPage)
    }

    /** The line on the bar: the light glass edge (round bars too), else the divider (square bars only). */
    private fun edgeColor(barColor: Int, roundOn: Boolean): Int =
        if (Glass.on()) Glass.edgeFor(barColor) else if (roundOn) 0 else dividerFor(barColor)

    companion object {
        /** Bar tones: a step off pure white / black so the bars do not melt into a white / black page. */
        const val BAR_LIGHT: Int = 0xFFF1F2F5.toInt()
        const val BAR_DARK: Int = 0xFF1C1D22.toInt()

        /** The hairline between bar and page: dark on light bars, light on dark ones, about 12 %. */
        @JvmStatic
        fun dividerFor(barColor: Int): Int {
            val r = (barColor shr 16) and 0xFF
            val g = (barColor shr 8) and 0xFF
            val b = barColor and 0xFF
            val light = (0.299 * r + 0.587 * g + 0.114 * b) > 140
            return if (light) 0x1F000000 else 0x24FFFFFF
        }
    }
}
