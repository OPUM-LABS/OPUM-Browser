package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.start.StartPageHost
import ch.opumlabs.opumbrowser.start.StartTrail.Step

// The native start page of a tab (2026-12-03, start page rewrite): the WebView holds only the sites, the tab's
// [WebNestView.trail] keeps where the start pages sit between them. Loading [START_URL] shows the start page;
// back and forward step over it; while it shows, the page's address is [START_URL] for the rest of the browser.

/** The start page's address: what tabs, history and backups keep for it. No page is loaded for it. */
const val START_URL = "file:///android_asset/shortcut.html"

/** The tab bar's address of an SSH session (`ssh:<host>`) in SSH mode (2026-12-06); [SSH_START_TAB] is its start screen. */
const val SSH_TAB_PREFIX = "ssh:"
const val SSH_START_TAB = "ssh:start"

/** The bundle key of the start page record in a tab's saved history. */
internal const val START_TRAIL_KEY = "opum_start_trail"

/** The WebView's current history entry (-1 when it has none) and the number of entries. */
internal fun WebNestView.history(): Pair<Int, Int> {
    val list = try { copyBackForwardList() } catch (_: Exception) { null } ?: return -1 to 0
    val size = list.size
    return (if (size == 0) -1 else list.currentIndex) to size
}

/** Home (a new tab, the home button, a saved start page): the start page after the page shown. */
internal fun WebNestView.showHome() {
    val (index, size) = history()
    runStep(trail.home(index, size))
}

/** An address is about to load: from the start page it may have to go back in the history first. False: wait. */
internal fun WebNestView.openFromStart(url: String?, referer: String?): Boolean {
    if (!trail.shown) return true
    val (index, _) = history()
    if (trail.open(index) != Step.WEB_BACK) return true
    openAfterBack = url
    openAfterBackReferer = referer
    webGoBack()
    return false
}

/** Does what a back or forward step of the trail says. */
internal fun WebNestView.runStep(step: Step) {
    when (step) {
        Step.SHOW -> startShown(true)
        Step.HIDE -> startHidden(true)
        Step.WEB_BACK -> webGoBack()
        Step.WEB_FORWARD -> webGoForward()
        Step.WEB_JUMP -> webJump(trail.jumpBy)
        else -> Unit
    }
}

/** The WebView arrived at a history entry (its client's `doUpdateVisitedHistory`). */
fun WebNestView.historyVisited() {
    val byUs = historyByUs
    historyByUs = false
    val (index, size) = history()
    when (trail.visited(index, size, realUrl == START_URL, byUs)) {
        // an old start page entry of a saved tab: the WebView's own callbacks for it run
        Step.SHOW -> startShown(false)
        Step.HIDE -> startHidden(false)
        Step.HIDE_AND_CLEAR -> {
            startHidden(false)
            post { if (alive) clearHistory() }
        }
        Step.LOAD -> {
            val url = openAfterBack
            val referer = openAfterBackReferer
            openAfterBack = null
            openAfterBackReferer = null
            if (url != null) openUrl(url, referer)
        }
        else -> Unit
    }
}

/** The start page shows; [replay] tells the browser as a page load would (none ran). */
private fun WebNestView.startShown(replay: Boolean) {
    applyStartPage(true)
    // the site under the start page stays where it was, silent
    if (!realUrl.isNullOrEmpty()) evalJsRaw("document.querySelectorAll('video,audio').forEach(function(m){m.pause();});", null)
    invalidate()
    if (replay) replayLoad(START_URL)
}

/** The site shows again; [replay] tells the browser as a page load would (the WebView did not load anything). */
private fun WebNestView.startHidden(replay: Boolean) {
    applyStartPage(false)
    invalidate()
    if (replay) replayLoad(realUrl)
}

/** Runs the clients' page callbacks for [url] as if it had loaded: the bars, the tab and the title follow. */
private fun WebNestView.replayLoad(url: String?) {
    if (!alive || url.isNullOrEmpty()) return
    val client = webViewClient
    val chrome = webChromeClient
    client.onPageStarted(this, url, null)
    chrome?.onReceivedTitle(this, title)
    chrome?.onProgressChanged(this, 100)
    client.onPageFinished(this, url)
}

/** Puts the start page on the page (made when it first shows), over the part of the site in view. */
internal fun WebNestView.addStartHost() {
    if (startHost == null) {
        val activity = context as? WebViewActivity ?: return
        val host = StartPageHost(context, BrowserStartActions(activity))
        startHost = host
        addView(host, -1, -1)
    }
    placeStartHost()
}

/** The start page stays in view whatever the site under it is scrolled to. */
internal fun WebNestView.placeStartHost() {
    val host = startHost ?: return
    host.translationX = scrollX.toFloat()
    host.translationY = scrollY.toFloat()
}
