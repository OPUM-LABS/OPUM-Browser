package ch.opumlabs.opumbrowser.web

import android.view.View
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.view.MyFindView

/**
 * Find in page: the find bar of the browser. In single-bar mode it takes the top bar's place, otherwise it sits in the
 * bottom bar (and, with a fixed bottom bar, keeps the page above it). Only this class holds the bar.
 */
class PageFind(private val wa: WebViewActivity) {
    private var view: MyFindView? = null

    val isOpen: Boolean get() = view != null

    /** The bar is in the top bar (single-bar mode). */
    val inTopBar: Boolean get() = view?.tintBar == true

    /** What the bar takes from the space above the keyboard: its height when it sits at the bottom, else 0. */
    val heightAboveKeyboard: Int get() = view?.let { if (it.tintBar) 0 else it.height } ?: 0

    /** The search field has the focus. */
    val typing: Boolean get() = view?.editField?.isFocused == true

    /** Opens the bar (once) with [startText] to search for. */
    fun open(startText: String?) {
        if (view != null) return
        val finder = MyFindView(wa)
        view = finder
        finder.findWeb = wa.currentPage
        finder.startText = startText
        finder.tintBar = wa.isSingleBarMode()
        finder.closeListener = ExitFindOnApply(wa)
        val bars = wa.barsState
        if (finder.tintBar) {
            bars.topBarFrame?.setChild(finder, 3)
            bars.topBarFrame?.setVisibility(View.VISIBLE)
            bars.bottomBarFrame?.setVisibility(View.GONE)
            val barHeight = ScreenUtil.topBarSize().coerceAtLeast(MainApp.dp48)
            val scroll = bars.barScroll
            if (scroll != null) {
                scroll.setRange(barHeight)
                wa.pageLayout?.translationY =
                    (if (BrowserSettings.fixTop.value) barHeight - ScreenUtil.topBarHeight() else barHeight).toFloat()
            }
        } else {
            bars.bottomBarFrame?.setChild(finder, 3)
            bars.topBarFrame?.setVisibility(View.VISIBLE)
            bars.bottomBarFrame?.setVisibility(View.VISIBLE)
            val barHeight = ScreenUtil.bottomBarHeightPref().coerceAtLeast(MainApp.dp48)
            if (BrowserSettings.fixBot.value) {
                bars.findBarMargin = barHeight
                wa.setPageBottomMargin(barHeight)
            }
        }
        wa.mainHandler?.post { refresh() }
    }

    /** Removes the bar and gives its place back to the bars. */
    fun close() {
        val finder = view ?: return
        val bars = wa.barsState
        finder.release()
        view = null
        if (finder.tintBar) {
            bars.topBarFrame?.removeChild(finder)
            bars.topBarFrame?.setVisibility(View.VISIBLE)
            bars.bottomBarFrame?.setVisibility(View.VISIBLE)
            wa.pageBars.applyBarScrollRange()
        } else {
            bars.bottomBarFrame?.removeChild(finder)
            bars.topBarFrame?.setVisibility(View.VISIBLE)
            bars.bottomBarFrame?.setVisibility(View.VISIBLE)
            if (BrowserSettings.fixBot.value) {
                wa.setPageBottomMargin(bars.findBarMargin)
                bars.findBarMargin = 0
            }
        }
        bars.barScroll?.setExpanded(true)
    }

    /** Closes the bar, first the keyboard when [hideKeyboard]. */
    fun exit(hideKeyboard: Boolean) {
        if (view == null) return
        if (hideKeyboard && wa.barsState.keyboardOpen) ScreenUtil.closeKeyboard(wa.appContext, wa.webCoord)
        close()
    }

    /** Closes the bar when nothing was typed into it. */
    fun closeIfEmpty() {
        val finder = view ?: return
        if (finder.findText.isNullOrEmpty()) close()
    }

    /** Redraws the bar in the page's colours. */
    fun refresh() {
        view?.build(wa.pageThemeColor(), wa.pageThemeLight(), wa.onStartPage)
    }

    fun applyColors(themeColor: Int, themeLight: Int) {
        view?.applyColors(themeColor, themeLight, wa.onStartPage)
    }

    /** Applies the secret-mode keyboard setting to the search field. */
    fun applyIncognitoIme() {
        view?.let { ScreenUtil.applyIncognitoIme(it.editField) }
    }
}
