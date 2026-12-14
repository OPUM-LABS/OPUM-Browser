package ch.opumlabs.opumbrowser.dialog

import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.main.PageScripts.evalConfirmJs
import ch.opumlabs.opumbrowser.web.AreaPicker

/** Block area in the web sheet: the [AreaPicker] on the sheet's page, its bar at the bottom. Held by [DialogWebView.area]. */
class WebSheetArea(private val sheet: DialogWebView) {
    var picker: AreaPicker? = null
        private set

    fun start() {
        val activity = sheet.hostActivity ?: return
        val frame = sheet.webFrameView ?: return
        if (picker != null || sheet.page == null) return
        val started = AreaPicker(activity, { sheet.page }, { Pair(sheet.pageUrl, sheet.pageHost) }, onWatch = null, onClose = { stop() })
        picker = started
        val bar = started.bar
        bar.onDrag = { bar.translationY = (bar.translationY + it).coerceIn(minOf(0f, (bar.height - frame.height).toFloat()), 0f) }
        frame.addView(bar, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        started.start(false)
    }

    fun stop() {
        val old = picker ?: return
        picker = null
        old.stop()
        sheet.webFrameView?.removeView(old.bar)
    }

    /** From any thread: ends picking (another page loads). */
    fun clearArea() {
        if (picker != null) sheet.dialogFrame?.post { stop() }
    }

    fun confirmArea(confirm: Boolean) {
        sheet.confirmPending = !confirm
        evalConfirmJs(sheet.page, if (confirm) "restore" else "confirm")
    }
}
