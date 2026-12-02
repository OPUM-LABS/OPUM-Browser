package ch.opumlabs.opumbrowser.view

import android.content.Context
import android.view.MotionEvent
import android.widget.FrameLayout

class MyTouchFrame(context: Context) : FrameLayout(context) {
    var touchActive: Boolean = false

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        val handled = super.dispatchTouchEvent(event)
        touchActive = handled
        return handled
    }
}
