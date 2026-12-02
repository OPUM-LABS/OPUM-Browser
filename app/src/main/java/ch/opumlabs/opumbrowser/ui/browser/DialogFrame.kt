package ch.opumlabs.opumbrowser.ui.browser

import android.content.Context
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.graphics.Canvas
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * Container of a dialog's web page (DialogWebView, and the hidden translation page of DialogNewsLocale), replacing
 * `view/MyDialogRelative` (2026-11-17): the app's light / dark background, all corners rounded by `MainApp.dp16`, focusable,
 * and the screen-filter colour (ColorUtil.editorTextColor) drawn over the content as before. The old loading spinner and
 * border were never used by these hosts. After [release] (release) it ignores touches.
 */
class DialogFrame(context: Context?) : RelativeLayout(context) {
    private var alive = true

    init {
        setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
        val radius = MainApp.dp16.toFloat()
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
        }
        clipToOutline = true
        isFocusable = true
        isFocusableInTouchMode = true
    }

    /** Release. */
    fun release() {
        alive = false
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val filter = ColorUtil.editorTextColor()
        if (filter != 0) canvas.drawColor(filter)
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (!alive) return false
        return super.dispatchTouchEvent(ev)
    }
}
