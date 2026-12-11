package ch.opumlabs.opumbrowser.behavior

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.util.AttributeSet
import android.view.View

/**
 * Places the top bar for the bar scroll offset. Was a coordinator behaviour depending on the old
 * `AppBarLayout`; now the activity calls [apply] from the `BarScroll` offset listener. [locked] keeps the bar shown (error /
 * SSL page); `BrowserSettings.fixTop.value` = top bar fixed.
 */
class MyBehaviorTop(context: Context?, attributeSet: AttributeSet?) {
    var locked: Boolean = false

    /**
     * [top] 0 … -[range]: how far the bar moves (px) for that offset, the same fraction of its own height. With
     * [withFinger] (the page follows the top bar) the bar moves as far as the offset instead, until it is out of sight:
     * a top bar lower than the bars' range (only the tab bar at the top, both bars at the bottom) slid slower than the
     * finger and took the page along, and the WebView, which corrects for its own move on screen a moment later,
     * then scrolled the content too little: the page fell behind the finger while the bars slid (owner 2026-12-11).
     * Moving with the finger, the page holds still under the finger and the WebView never has to make up the rest.
     */
    fun shift(view: View, top: Int, range: Int, withFinger: Boolean = false): Float {
        val height = view.height
        if (BrowserSettings.fixTop.value || locked || view.visibility == View.GONE || height == 0 || range <= 0) return 0f
        if (withFinger) return top.coerceIn(-height, 0).toFloat()
        return (top.toFloat() / range) * height
    }

    /** Moves [view] itself (used while the bar was a coordinator child). */
    fun apply(view: View, top: Int, range: Int) {
        view.translationY = shift(view, top, range)
    }
}
