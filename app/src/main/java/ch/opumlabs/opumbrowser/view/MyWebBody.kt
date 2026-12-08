package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ScreenUtil.screenSize
import ch.opumlabs.opumbrowser.main.ImageUtil.loadDrawable
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.abs
import ch.opumlabs.opumbrowser.main.ColorUtil

class MyWebBody(context: Context?) : RelativeLayout(context) {
    var flipSides: Boolean = false
    var topBarColor: Int = 0
    var topPaint: Paint? = null
    var topHeight: Int = 0
    var topRect: Rect? = null
    var bottomColor: Int = 0
    var bottomPaint: Paint? = null
    var bottomHeight: Int = 0
    var bottomRect: Rect? = null
    var insetTop: Int = 0
    var themeColor: Int = 0
    var filterTint: Int = 0
    var editTint: Int = 0
    var editPaint: Paint? = null
    var editLeftRect: Rect? = null
    var editTopRect: Rect? = null
    var editRightRect: Rect? = null
    var editBottomRect: Rect? = null
    var sizeCallback: ImageSizeListener? = null
    var handCallback: HandListener? = null
    var handMoved: Boolean = false
    var downRawX: Float = 0f
    var downRawY: Float = 0f
    var handNotiIcon: Drawable? = null
    var handIconRes: Int = 0

    private fun notifyHand() {
        handCallback?.onHand()
    }

    interface HandListener {
        fun onHand()
    }

    private fun setHandNotiPos(activity: Activity?) {
        if (handNotiIcon == null) {
            return
        }
        val width = getWidth() / 2
        val handTop = handTopPos(activity) / 2
        val half = (MainApp.dp40 - MainApp.dp16) / 2
        handNotiIcon?.setBounds(width - half, handTop - half, width + half, handTop + half)
        invalidate()
    }

    fun addViewQuick(view: View?, layoutParams: LayoutParams?) {
        if (view == null) {
            return
        }
        try {
            addViewInLayout(view, 0, layoutParams, true)
        } catch (e: Exception) {
            AppLog.skipped("MyWebBody.addViewQuick", e)
        }
    }

    public override fun dispatchDraw(canvas: Canvas) {
        syncBottomStrip()
        syncTopStrip()
        val topRect: Rect? = if (topHeight != 0) this.topRect else null
        val topPaint: Paint? = if (topHeight != 0 && topRect != null) this.topPaint else null
        if (topHeight != 0 && topRect != null && topPaint != null) {
            canvas.drawRect(topRect, topPaint)
        }
        val bottomRect: Rect? = if (bottomHeight != 0) this.bottomRect else null
        val bottomPaint: Paint? = if (bottomHeight != 0 && bottomRect != null) this.bottomPaint else null
        // with the glass look the bottom bar covers the navigation bar and the page (or start-page picture) runs under it
        if (bottomHeight != 0 && bottomRect != null && bottomPaint != null && ch.opumlabs.opumbrowser.main.ScreenUtil.navUnderBar == 0) {
            canvas.drawRect(bottomRect, bottomPaint)
        }
        val themeColor = this.themeColor
        if (themeColor != 0) {
            canvas.drawColor(themeColor)
        }
        handNotiIcon?.draw(canvas)
        super.dispatchDraw(canvas)
        val paint = editPaint
        if (editTint != 0 && paint != null) {
            val editLeftRect: Rect? = if (getPaddingLeft() > 0) this.editLeftRect else null
            if (getPaddingLeft() > 0 && editLeftRect != null) {
                canvas.drawRect(editLeftRect, paint)
            }
            val editTopRect: Rect? = if (getPaddingTop() > 0) this.editTopRect else null
            if (getPaddingTop() > 0 && editTopRect != null) {
                canvas.drawRect(editTopRect, paint)
            }
            val editRightRect: Rect? = if (getPaddingRight() > 0) this.editRightRect else null
            if (getPaddingRight() > 0 && editRightRect != null) {
                canvas.drawRect(editRightRect, paint)
            }
            val editBottomRect: Rect? = if (getPaddingBottom() > 0) this.editBottomRect else null
            if (getPaddingBottom() > 0 && editBottomRect != null) {
                canvas.drawRect(editBottomRect, paint)
            }
        }
        val filterTint = this.filterTint
        if (filterTint != 0) {
            canvas.drawColor(filterTint)
        }
    }

    fun handTopPos(activity: Activity?): Int {
        var height = getHeight()
        if (height == 0) {
            val screen = screenSize(activity)
            height = if (screen == null) 0 else screen.height
        }
        var topPercent = TtsSettings.handTop.value
        var bottom = 50
        if (topPercent >= 50) {
            bottom = 90
            if (topPercent > 90) {
                TtsSettings.editLocal { set(TtsSettings.handTop, 90) }
            }
            return Math.round((1.0f - (topPercent / 100.0f)) * height)
        }
        TtsSettings.editLocal { set(TtsSettings.handTop, 50) }
        topPercent = bottom
        return Math.round((1.0f - (topPercent / 100.0f)) * height)
    }

    fun updateEditRects(width: Int, height: Int) {
        if (editTint == 0 || width == 0 || height == 0 || editTopRect == null) {
            return
        }
        val paddingLeft = getPaddingLeft()
        val paddingTop = getPaddingTop()
        val paddingRight = getPaddingRight()
        val paddingBottom = getPaddingBottom()
        editTopRect?.set(0, 0, width, paddingTop)
        val bottom = height - paddingBottom
        editBottomRect?.set(0, bottom, width, height)
        editLeftRect?.set(0, paddingTop, paddingLeft, bottom)
        editRightRect?.set(width - paddingRight, paddingTop, width, bottom)
    }

    fun updateHandIcon(webViewActivity: WebViewActivity?, onStartPage: Boolean, iconColor: Int) {
        val iconRes = if (ColorUtil.barTint(
                iconColor,
                onStartPage
            ) == 0
        ) R.drawable.outline_keyboard_arrow_up_black_24 else R.drawable.outline_keyboard_arrow_up_dark_24
        if (handIconRes == iconRes) {
            return
        }
        handIconRes = iconRes
        val drawable = loadDrawable(getContext(), handIconRes)
        handNotiIcon = drawable
        drawable?.setAlpha(178)
        setHandNotiPos(webViewActivity)
    }

    /**
     * The strip under the bars follows the current navigation-bar height at every draw. It used to be taken from the stored
     * height only when the colour was set, so a 0 from an inset pass while the theme switched left no strip (the page colour
     * showed, black in dark mode) until the app restarted.
     */
    /**
     * The same for the strip under the status bar: returning from another screen can set its height to 0 (the status-bar
     * inset is not measured yet), which left the window colour (black) above coloured bars until the colour changed.
     */
    private fun syncTopStrip() {
        if (topPaint == null) return
        val insets = getRootWindowInsets()
        var height = if (insets != null) insets.getInsets(android.view.WindowInsets.Type.statusBars()).top else MainSettings.statusHeight.value
        if (TtsSettings.handMode.value) height += insetTop
        if (topHeight != height) topHeight = height
        if (height == 0) return
        val rect = topRect ?: return
        val w = getWidth()
        if (w != 0 && (rect.left != 0 || rect.right != w || rect.top != 0 || rect.bottom != height)) rect.set(0, 0, w, height)
    }

    private fun syncBottomStrip() {
        if (bottomPaint == null) return
        // the window's current navigation-bar inset; the stored height can be left at 0 by an inset pass during a theme switch
        val insets = getRootWindowInsets()
        val height = if (insets != null) insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom else MainSettings.naviHeight.value
        if (bottomHeight != height) bottomHeight = height
        if (height == 0) return
        val rect = bottomRect ?: return
        val w = getWidth()
        val h = getHeight()
        if (w != 0 && h != 0 && (rect.left != 0 || rect.right != w || rect.bottom != h || rect.top != h - height)) rect.set(0, h - height, w, h)
    }

    var botColor: Int
        get() = this.bottomColor
        set(i) {
            if (this.bottomPaint != null) {
                val naviHeight = MainSettings.naviHeight.value
                var heightChanged = false
                var redraw = true
                if (this.bottomHeight != naviHeight) {
                    this.bottomHeight = naviHeight
                    if (naviHeight == 0) {
                        invalidate()
                        return
                    }
                    val width = getWidth()
                    val height = getHeight()
                    val barHeight = this.bottomHeight
                    val rect: Rect? = if (barHeight != 0 && width != 0 && height != 0) this.bottomRect else null
                    if (barHeight != 0 && width != 0 && height != 0 && rect != null) {
                        rect.set(0, height - barHeight, width, height)
                    }
                    heightChanged = true
                }
                if (this.bottomColor != i) {
                    this.bottomColor = i
                    this.bottomPaint?.setColor(i)
                } else {
                    redraw = heightChanged
                }
                if (redraw) {
                    invalidate()
                }
            }
        }

    val rectBottom: Int
        get() = getHeight() - getPaddingBottom()

    val rectEnd: Int
        get() = if (this.flipSides) getPaddingLeft() else getWidth() - getPaddingRight()

    val rectHeight: Int
        get() = (getHeight() - getPaddingTop()) - getPaddingBottom()

    val rectStart: Int
        get() = if (this.flipSides) getWidth() - getPaddingRight() else getPaddingLeft()

    val rectTop: Int
        get() = getPaddingTop()

    val rectWidth: Int
        get() = (getWidth() - getPaddingLeft()) - getPaddingRight()

    var topColor: Int
        get() = this.topBarColor
        set(i) {
            if (this.topPaint != null) {
                var statusHeight = MainSettings.statusHeight.value
                if (TtsSettings.handMode.value) {
                    statusHeight += this.insetTop
                }
                var heightChanged = false
                var redraw = true
                // the colour is kept even while the stored status-bar height is 0 (it is 0 for a moment after returning
                // from another screen): it returned before storing it, so a live switch to dark mode right after left
                // the strip light until a restart (2026-12-08). The drawing measures the height itself (syncTopStrip).
                if (statusHeight == 0) {
                    if (this.topBarColor != i) {
                        this.topBarColor = i
                        this.topPaint?.setColor(i)
                    }
                    invalidate()
                    return
                }
                if (this.topHeight != statusHeight) {
                    this.topHeight = statusHeight
                    val width = getWidth()
                    val height = getHeight()
                    val barHeight = this.topHeight
                    val rect: Rect? = if (barHeight != 0 && width != 0 && height != 0) this.topRect else null
                    if (barHeight != 0 && width != 0 && height != 0 && rect != null) {
                        rect.set(0, 0, width, barHeight)
                    }
                    heightChanged = true
                }
                if (this.topBarColor != i) {
                    this.topBarColor = i
                    this.topPaint?.setColor(i)
                } else {
                    redraw = heightChanged
                }
                if (redraw) {
                    invalidate()
                }
            }
        }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        if (MainConst.isApi30) {
            val topHeight = this.topHeight
            val topRect: Rect? = if (topHeight != 0 && width != 0 && height != 0) this.topRect else null
            if (topHeight != 0 && width != 0 && height != 0 && topRect != null) {
                topRect.set(0, 0, width, topHeight)
            }
            val bottomHeight = this.bottomHeight
            val bottomRect: Rect? = if (bottomHeight != 0 && width != 0 && height != 0) this.bottomRect else null
            if (bottomHeight != 0 && width != 0 && height != 0 && bottomRect != null) {
                bottomRect.set(0, height - bottomHeight, width, height)
            }
        }
        updateEditRects(width, height)
        if (handCallback != null) {
            setHandNotiPos(null)
        }
        sizeCallback?.onSize(this, width, height)
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        if (handCallback == null) {
            return super.onTouchEvent(event)
        } else {
            if (event == null) {
                return false
            }
            val rawX = event.rawX
            val rawY = event.rawY
            val actionMasked = event.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                handMoved = true
                downRawX = rawX
                downRawY = rawY
                return true
            } else {
                var movedUp = false
                if (actionMasked != MotionEvent.ACTION_UP) {
                    if (actionMasked == MotionEvent.ACTION_MOVE) {
                        val dx = abs(rawX - downRawX)
                        val dy = abs(rawY - downRawY)
                        val slop = MainApp.dp40.toFloat()
                        if (dx <= slop && dy <= slop) {
                            return true
                        }

                        if (dx < slop && dy > slop) {
                            if (rawY < downRawY) {
                                movedUp = true
                            }

                            handMoved = movedUp
                        } else if (dx > slop && dy < slop) {
                            handMoved = false
                        }

                        downRawX = rawX
                        downRawY = rawY
                        return true
                    }

                    if (actionMasked != MotionEvent.ACTION_CANCEL) {
                        return true
                    }
                } else if (handMoved && handCallback != null) {
                    post { notifyHand() }
                }

                handMoved = false
                return true
            }
        }
    }

    fun setEditColor(editTint: Int) {
        val paint = editPaint ?: return
        if (this.editTint != editTint) {
            this.editTint = editTint
            paint.setColor(editTint)
        }
        updateEditRects(getWidth(), getHeight())
        invalidate()
    }

    fun setFilterColor(filterTint: Int) {
        if (this.filterTint == filterTint) {
            return
        }
        this.filterTint = filterTint
        invalidate()
    }

    fun setHandListener(handListener: HandListener?) {
        handCallback = handListener
    }

    fun setOldTheme(themeColor: Int) {
        if (this.themeColor == themeColor) {
            return
        }
        this.themeColor = themeColor
        invalidate()
    }

    /** The browser's Compose overlay stack: its full-size slots are laid out inside this padding. */
    var overlays: ch.opumlabs.opumbrowser.ui.browser.OverlayStack? = null

    override fun setPadding(left: Int, top: Int, right: Int, bottom: Int) {
        super.setPadding(left, top, right, bottom)
        overlays?.setPadding(getPaddingLeft(), getPaddingTop(), getPaddingRight(), getPaddingBottom())
        if (editTint == 0) {
            return
        }
        updateEditRects(getWidth(), getHeight())
    }

    override fun setPaddingRelative(start: Int, top: Int, end: Int, bottom: Int) {
        super.setPaddingRelative(start, top, end, bottom)
        overlays?.setPadding(getPaddingLeft(), getPaddingTop(), getPaddingRight(), getPaddingBottom())
        if (editTint == 0) {
            return
        }
        updateEditRects(getWidth(), getHeight())
    }

    fun setSizeListener(imageSizeListener: ImageSizeListener?) {
        sizeCallback = imageSizeListener
    }

    companion object {
        @JvmStatic
        fun fillPaint(topBarColor: Int): Paint {
            val paint = Paint()
            paint.setAntiAlias(true)
            paint.style = Paint.Style.FILL
            if (topBarColor != 0) {
                paint.setColor(topBarColor)
            }
            return paint
        }
    }
}
