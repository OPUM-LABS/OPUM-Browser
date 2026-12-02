package ch.opumlabs.opumbrowser.web

import android.view.View
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings

/**
 * The translate bar of the browser: the small panel with the page's language, the translate button and the menu,
 * opened from the translate button and placed next to it over the page. Only this class holds the bar.
 */
class TranslateBar(private val wa: WebViewActivity) {
    /** Made by [open], placed on the next frames. */
    private var pending: WebTransControl? = null
    private var control: WebTransControl? = null
    /** The full-page frame around the bar; a tap outside the bar hides it. */
    private var frame: FrameLayout? = null

    val isOpen: Boolean get() = control != null

    /** Opens the bar next to [anchor] (the translate button that was tapped). */
    fun open(anchor: View?) {
        if (wa.isClosing || wa.isAnyDialogOpen() || anchor == null || wa.pageState.webBody == null) return
        close()
        if (pending != null) return
        val made = WebTransControl(wa)
        pending = made
        wa.mainHandler?.post {
            made.applyMode(0)
            wa.mainHandler?.post { place(anchor) }
        }
    }

    /** Removes the bar and lets the floating translate button hide again. */
    fun close() {
        val oldFrame = frame
        val oldControl = control
        frame = null
        control = null
        if (oldFrame != null) {
            try {
                if (wa.pageState.webBody != null) wa.floatingState.overlays?.removeView(oldFrame)
                oldControl?.release()
            } catch (e: Exception) {
                AppLog.skipped("TranslateBar.close", e)
            }
        } else {
            oldControl?.release()
        }
        if (!AlbumSettings.transPage.value) return
        wa.floatingState.translateButton?.applyHideBlocked(false)
    }

    /** Slides the bar out (it stays open until [close]). */
    fun hide() {
        control?.animateShow(false)
    }

    /** Shows the current translation state in the bar. */
    fun refresh() {
        val bar = control ?: return
        val state = wa.translateState
        bar.showState(state.transLangCode, state.transReady, state.transState)
    }

    private fun place(anchor: View) {
        val bar = pending
        pending = null
        if (bar == null || control != null) return
        control = bar
        if (AlbumSettings.transPage.value) wa.floatingState.translateButton?.applyHideBlocked(true)
        try {
            val above = AlbumSettings.transPage.value || !wa.isSingleBarMode()
            val pos = IntArray(2)
            val webBody = wa.pageState.webBody ?: return
            webBody.getLocationOnScreen(pos)
            val bodyLeft = pos[0] + webBody.paddingLeft
            val bodyTopPx = pos[1] + webBody.paddingTop
            val rectWidth = webBody.rectWidth
            var rectHeight = webBody.rectHeight
            anchor.getLocationOnScreen(pos)
            val anchorX = pos[0] - bodyLeft
            val anchorTop = pos[1] - bodyTopPx
            val dp48 = MainApp.dp48
            var arrowX = (anchorX + anchor.width - dp48 / 2).coerceIn(0, rectWidth.coerceAtLeast(0))
            var leftMargin: Int
            var width = dp48 * 7
            if (rectWidth <= rectHeight || rectWidth <= width) {
                leftMargin = 0
                width = -1
            } else {
                leftMargin = (arrowX - width / 2).coerceAtMost(rectWidth - width).coerceAtLeast(0)
                arrowX = (arrowX - leftMargin).coerceAtMost(rectWidth - leftMargin).coerceAtLeast(0)
            }
            val popupHeight = MainApp.dp8 * 9
            var topMargin: Int
            val pivotY: Int
            if (above) {
                topMargin = anchorTop - popupHeight
                pivotY = popupHeight
            } else {
                topMargin = dp48 + anchorTop
                pivotY = 0
            }
            topMargin = topMargin.coerceAtMost(rectHeight - popupHeight)
            var newPivotY = 0
            if (topMargin < 0) {
                val belowTop = (anchorTop + anchor.height / 2).coerceAtMost(popupHeight)
                if (belowTop <= rectHeight) rectHeight = belowTop
                topMargin = 0
                if (rectHeight >= 0) newPivotY = rectHeight
            } else {
                newPivotY = pivotY
            }
            bar.pivotXPx = arrowX
            bar.pivotYPx = newPivotY
            bar.setVisibility(View.INVISIBLE)
            bar.setListener(transCtrlListener(wa))
            val layoutParams = FrameLayout.LayoutParams(width, popupHeight)
            if (width != -1) {
                if (wa.tabsState.layoutRtl) {
                    layoutParams.rightMargin = rectWidth - (leftMargin + width)
                } else {
                    layoutParams.leftMargin = leftMargin
                }
            }
            layoutParams.topMargin = topMargin
            val outer = FrameLayout(wa)
            frame = outer
            outer.addView(bar, layoutParams)
            outer.setOnClickListener { hide() }
            wa.floatingState.overlays?.addView(outer, -1, -1)
            webBody.post {
                if (control != null) {
                    refresh()
                    control?.animateShow(true)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("TranslateBar.place", e)
        }
    }
}
