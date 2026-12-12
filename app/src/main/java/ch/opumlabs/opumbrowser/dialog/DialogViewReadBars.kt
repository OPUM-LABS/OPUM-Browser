package ch.opumlabs.opumbrowser.dialog

/*
 * Bars while reading (owner, 2026-12-05): the browser's bars (address bar and buttons) are hidden for as long as the
 * reader is open in full, since its own top bar names the site and has the buttons that work there. Scrolling down
 * through the article hides the reader's bars; a tap on the page brings them back. While read aloud runs its controls
 * stay. The mini window and leaving the reader show the browser's bars again.
 */

/** Scroll distance (px) a step must move down before the bars go, so a small jitter leaves them. */
private const val HIDE_STEP = 8

/** The page scrolled from [oldY] to [newY]: scrolling down hides the reader's bars. */
internal fun DialogViewRead.barsOnScroll(oldY: Int, newY: Int) {
    if (newY - oldY < HIDE_STEP) return
    if (miniWin.miniMode || aloud.speaking || speakBarShown) return
    val bar = speakBar ?: return
    if (bar.isShowingNow()) bar.hide(true)
}

/** Shows ([shown]) or hides the browser's bars under the reader (also when the user keeps them fixed). */
internal fun DialogViewRead.browserBars(shown: Boolean) {
    val browser = activity as? ch.opumlabs.opumbrowser.web.WebViewActivity ?: return
    // the scroll stick keeps clear of the reader's bars while it is open
    browser.floatingState.stick?.let { it.post(it.onMoved) }
    val bars = browser.barsState.barScroll ?: return
    if ((bars.getTop() == 0) == shown) return
    bars.setExpanded(shown)
    // the reader's own bars sit next to the browser's: place them again once the slide (250 ms) is over
    speakBar?.postDelayed({ fitToBrowserBars() }, 300L)
}

/** "Back to top" and its like (also the volume keys) while the reader is open: to the end with [full], else a screen. */
internal fun DialogViewRead.scrollArticle(up: Boolean, full: Boolean) {
    val page = this.page ?: return
    if (ch.opumlabs.opumbrowser.pref.store.ZtwoSettings.scrollAnim.value) {
        if (up) page.pageUp(full) else page.pageDown(full)
        return
    }
    val step = if (full) page.computeVerticalScrollRange() else page.height * 9 / 10
    page.stickScroll(0, if (up) -step else step)
}
