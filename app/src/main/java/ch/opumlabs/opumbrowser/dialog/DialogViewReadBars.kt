package ch.opumlabs.opumbrowser.dialog

/*
 * Bars while reading (owner, 2026-12-05): scrolling down through the article hides the reader's bars and the
 * browser's bars (address bar and buttons), as on a web page; a tap on the page brings both back. While read aloud
 * runs its controls stay. Leaving the reader shows the browser's bars again.
 */

/** Scroll distance (px) a step must move down before the bars go, so a small jitter leaves them. */
private const val HIDE_STEP = 8

/** The page scrolled from [oldY] to [newY]: scrolling down hides the bars. */
internal fun DialogViewRead.barsOnScroll(oldY: Int, newY: Int) {
    if (newY - oldY < HIDE_STEP) return
    if (miniWin.miniMode || aloud.speaking || speakBarShown) return
    val bar = speakBar ?: return
    if (bar.isShowingNow()) bar.hide(true)
    browserBars(false)
}

/** Shows ([shown]) or hides the browser's bars under the reader, unless the user keeps them fixed. */
internal fun DialogViewRead.browserBars(shown: Boolean) {
    val browser = activity as? ch.opumlabs.opumbrowser.web.WebViewActivity ?: return
    val bars = browser.barsState.barScroll ?: return
    if (!bars.enabled && !shown) return
    if ((bars.getTop() == 0) == shown) return
    bars.setExpanded(shown)
    // the reader's own bars sit next to the browser's: place them again once the slide (250 ms) is over
    speakBar?.postDelayed({ fitToBrowserBars() }, 300L)
}
