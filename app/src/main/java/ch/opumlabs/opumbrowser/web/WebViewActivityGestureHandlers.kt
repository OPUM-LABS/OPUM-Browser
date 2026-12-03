package ch.opumlabs.opumbrowser.web

import android.os.Handler
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.releaseVideo
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.absoluteUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pull.MyPullView
import ch.opumlabs.opumbrowser.view.MyGesNoti
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.Xn
import ch.opumlabs.opumbrowser.wview.WebAreaText
import ch.opumlabs.opumbrowser.wview.WebMoveText
import java.lang.Exception
import java.net.URLDecoder
import kotlin.math.abs
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.select.Elements

/* The browser's touch gestures: swipe zones, gesture end, long press (follow-up, page inspection, link title pill) and the move hint. */

/** Shows the move hint at the button being moved (a new hint is placed one turn later, once it is measured). */
internal suspend fun WebViewActivity.addMoveHint() {
    val body = pageState.webBody ?: return
    if (videoFrame != null) return
    val webMoveText = floatingState.moveHint
    if (webMoveText == null) {
        try {
            val moveText = WebMoveText(this)
            floatingState.moveHint = moveText
            moveText.setVisibility(View.INVISIBLE)
            body.addView(moveText, moveText.getViewWidth(), moveText.getViewHeight())
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityGestureHandlers.addMoveHint", e)
            return
        }
        nextTurn()
        placeMoveHint(this)
        return
    }
    webMoveText.show(body, floatingState.moveHintX, floatingState.moveHintY)
}

/** Shows the link title pill at the touch point (a new pill is placed one turn later, once it is measured). */
internal suspend fun WebViewActivity.showLinkTitlePill(linkPillText: String?) {
    val bodyView = pageState.webBody ?: return
    if (videoFrame != null || linkPillText.isNullOrEmpty()) {
        return
    }
    longPressState.linkPillX = tabsState.touchDownX.toInt()
    longPressState.linkPillY = gestureState.touchDownY.toInt()
    val webAreaText = longPressState.linkTitlePill
    if (webAreaText == null) {
        try {
            val linkPill = WebAreaText(this)
            longPressState.linkTitlePill = linkPill
            linkPill.setLinkText(linkPillText)
            longPressState.linkTitlePill?.setVisibility(View.INVISIBLE)
            bodyView.addView(linkPill, linkPill.getViewWidth(), linkPill.getViewHeight())
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityGestureHandlers.showLinkTitlePill", e)
            return
        }
        nextTurn()
        placeLinkTitlePill(this)
        return
    }
    webAreaText.setLinkText(linkPillText)
    longPressState.linkTitlePill?.show(pageState.webBody, longPressState.linkPillX, longPressState.linkPillY)
}

internal fun longPressFollowUp(webViewActivity: WebViewActivity) {
    val imageUrl: String?
    val linkFlag: Boolean
    if (webViewActivity.videoFrame == null) {
        val longPressLinkUrl = webViewActivity.longPressState.longPressLinkUrl
        if (webViewActivity.longPressState.longPressSrcUrl.isNullOrEmpty()) {
            imageUrl = webViewActivity.longPressState.longPressImage
            linkFlag = webViewActivity.longPressState.longPressIsVideo
            if (linkFlag) {
                webViewActivity.longPressState.longPressVideo = null
            }
        } else {
            imageUrl = webViewActivity.longPressState.longPressSrcUrl
            linkFlag = false
        }
        if (longPressLinkUrl.isNullOrEmpty() && imageUrl.isNullOrEmpty()) {
            val longPressTitle = webViewActivity.longPressState.longPressTitle
            if (longPressTitle.isNullOrEmpty()) {
                if (!BrowserSettings.areaBlock.value || webViewActivity.longPressState.longPressPending) return
                val handler = webViewActivity.mainHandler ?: return
                handler.postDelayed({ offerAreaMenuTask(webViewActivity) }, 400L)
                return
            }
            if (webViewActivity.longPressState.longPressPending) {
                return
            }
            webViewActivity.mainHandler?.let { handler ->
                handler.postDelayed({ offerLinkTitle(webViewActivity, linkTitleText = longPressTitle) }, 400L)
                return
            }
            return
        }
        val longPressTitle = webViewActivity.longPressState.longPressTitle
        webViewActivity.longPressState.longPressLinkUrl = null
        webViewActivity.longPressState.longPressSrcUrl = null
        webViewActivity.longPressState.longPressTitle = null
        webViewActivity.longPressState.longPressMessageSeen = false
        webViewActivity.longPressState.longPressImage = null
        webViewActivity.longPressState.longPressInspected = false
        webViewActivity.longPressState.longPressIsVideo = false
        if (webViewActivity.longPressState.longPressHandled) {
            return
        }
        webViewActivity.longPressState.longPressHandled = true
        if (webViewActivity.longPressState.longPressFollowUpBusy) {
            return
        }
        val longPressFollowUpTask = longPressFollowUpTask(webViewActivity, linkFlag = linkFlag, fromFollowUp = true, linkUrl = longPressLinkUrl, imageUrl = imageUrl, title = longPressTitle)
        webViewActivity.longPressState.longPressFollowUpJob = webViewActivity.startJob {
            webViewActivity.nextTurn()
            longPressFollowUpTask.run()
        }
    }
}

class GestureZoneListener(val wa: WebViewActivity) : SimpleOnGestureListener() {
    fun sense(): Int {
        val gestureZone = wa.gestureState.gestureZone
        if (gestureZone == 1) {
            return ZtwoSettings.senseTop.value
        }
        if (gestureZone == 2) {
            return ZtwoSettings.senseBot.value
        }
        if (gestureZone == 3) {
            return ZtwoSettings.senseLeft.value
        }
        return if (gestureZone == 4) ZtwoSettings.senseRight.value else ZtwoSettings.senseCenter.value
    }

    fun senseSlop(): Int {
        val slop: Int = sense()
        if (slop == 200) {
            return 10
        }
        if (slop >= 100) {
            return Math.round((5.0f * (200 - slop)) + 10.0f)
        }
        return Math.round(((2.1f - (slop / 100.0f)) * 5.0f * (200 - slop)) + 10.0f)
    }

    override fun onFling(down: MotionEvent?, move: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
        val activity = wa
        if (activity.tabsState.currentFrame == null || activity.currentPage == null) {
            return false
        }
        if (activity.pageState.pullMode == 2) {
            activity.pageState.pullView?.resetSpinner()
        }

        val direction = activity.gestureState.gestureDirection
        if (direction == 3) {
            // pulled down on the tab: a fast fling shows the previous tab, a slow one settles back
            val swipeTabFrame = activity.tabsState.swipeTabFrame
            if (velocityY > 1800.0f) {
                if (swipeTabFrame != null) activity.pageTabs.revealPrevTab(swipeTabFrame.tabY, true)
            } else {
                activity.pageTabs.settleTabSwipe(direction)
            }
            return super.onFling(down, move, velocityX, velocityY)
        }

        if (activity.gestureState.gestureMode != 0) {
            flingTabGesture(activity, direction, move, velocityX, velocityY)
        } else if (!flingEdgeBack(activity, direction, velocityX, velocityY)) {
            flingPageSwipe(activity, direction, velocityX, velocityY)
        }

        activity.tabsState.touchOnTabBar = false
        activity.tabsState.touchTabIndex = -1
        activity.tabsState.touchBarView = null
        activity.tabsState.touchBarItem = -1
        return super.onFling(down, move, velocityX, velocityY)
    }

    /** The tab being swiped in from the side is on screen. */
    private fun tabSwipeShown(activity: WebViewActivity): Boolean {
        val swipeTabFrame = activity.tabsState.swipeTabFrame
        if (swipeTabFrame != null) return swipeTabFrame.pageX > 0.0f
        val nextTabFrame = activity.tabsState.swipeNextTabFrame
        return nextTabFrame != null && nextTabFrame.swipeOffset > 0.0f
    }

    /** A fling while a tab gesture runs: finish the tab swipe, or run the tab bar's swipe action. */
    private fun flingTabGesture(activity: WebViewActivity, direction: Int, move: MotionEvent, velocityX: Float, velocityY: Float) {
        val tabs = activity.tabsState
        when (direction) {
            1 -> when {
                tabSwipeShown(activity) && velocityX > senseSlop() -> when {
                    tabs.layoutRtl -> activity.pageTabs.animateTabSwipe(4, false)
                    tabs.tabSwipeActive -> activity.pageTabs.animateTabSwipe(2, true)
                    else -> activity.pageTabs.animateTabSwipe(4, true)
                }
                activity.gestureState.edgeTouchActive && tabs.tabSwipeActive && velocityX > senseSlop() ->
                    activity.goBackFromBackKey(null)
                else -> activity.pageTabs.settleTabSwipe(activity.gestureState.gestureDirection)
            }
            2 -> when {
                tabSwipeShown(activity) && velocityX < -senseSlop() -> when {
                    !tabs.layoutRtl -> activity.pageTabs.animateTabSwipe(4, false)
                    tabs.tabSwipeActive -> activity.pageTabs.animateTabSwipe(2, true)
                    else -> activity.pageTabs.animateTabSwipe(4, true)
                }
                activity.gestureState.edgeTouchActive && tabs.tabSwipeActive && velocityX < -senseSlop() ->
                    activity.goBackFromBackKey(null)
                else -> activity.pageTabs.settleTabSwipe(activity.gestureState.gestureDirection)
            }
            else -> if (tabs.touchOnTabBar) {
                // up / down on the tab bar runs the action chosen for that swipe
                if (abs(velocityY) > abs(velocityX)) {
                    val setting = when {
                        velocityY < -400.0f -> BrowserSettings.tabSwipeUp
                        velocityY > 400.0f -> BrowserSettings.tabSwipeDown
                        else -> null
                    }
                    if (setting != null) runTabSwipeAction(activity, setting.value, move)
                }
            } else {
                // an upward fling from a bar button runs that button's long action
                tabs.touchBarView?.let { touchBarView ->
                    val item = tabs.touchBarItem
                    tabs.touchBarView = null
                    tabs.touchBarItem = -1
                    if (velocityY < -400.0f) {
                        activity.runMenuItem(touchBarView, item)
                    }
                }
            }
        }
    }

    private fun runTabSwipeAction(activity: WebViewActivity, action: Int, move: MotionEvent) {
        val tabs = activity.tabsState
        if (action <= 0 || action >= ch.opumlabs.opumbrowser.main.MainConst.mainMenuNames.size) return
        val straight = abs(move.x - tabs.touchDownX) < Xn ||
            abs(move.y - activity.gestureState.touchDownY) > MainApp.dp80 shl 1
        if (!straight) return
        if (action == 38) {
            activity.pageTabs.onTabBarItemClick(tabs.touchTabIndex, tabs.dragTabIndex)
        } else {
            activity.runMenuItem(null, action)
        }
    }

    /** A sideways fling that started at the screen edge goes back. True when it did. */
    private fun flingEdgeBack(activity: WebViewActivity, direction: Int, velocityX: Float, velocityY: Float): Boolean {
        if (!activity.gestureState.edgeTouchActive) return false
        val sideways = sense() >= 100 || abs(velocityX) > abs(velocityY)
        val back = when (direction) {
            1 -> sideways && velocityX > senseSlop()
            2 -> sideways && velocityX < -senseSlop()
            else -> false
        }
        if (back) activity.goBackFromBackKey(null)
        return back
    }

    /**
     * A fling while swiping between pages: finish the page swipe when there is no page to go to,
     * otherwise go back / forward when the side arrow is out.
     */
    private fun flingPageSwipe(activity: WebViewActivity, direction: Int, velocityX: Float, velocityY: Float) {
        val tabs = activity.tabsState
        val rtl = tabs.layoutRtl
        // the swipe is already handled on this side (there is no page to go to)
        var backDone = false
        var forwardDone = false
        if (ZtwoSettings.addPage.value) {
            val canGoBack = activity.pageCanGoBack()
            val canGoForward = activity.pageCanGoForward()
            backDone = !canGoBack
            forwardDone = !canGoForward
            val towardForward = (direction == 1) == rtl
            val noTarget = if (towardForward) !canGoForward else !canGoBack
            val fast = if (direction == 1) velocityX > senseSlop() else velocityX < -senseSlop()
            if ((direction == 1 || direction == 2) && noTarget) {
                if (activity.pageTabs.isSwipeMoving() && fast) {
                    activity.pageTabs.animatePageSwipe(4, !towardForward)
                } else {
                    activity.pageTabs.finishPageSwipe(activity.gestureState.gestureDirection)
                }
            }
        }

        if (sense() < 100 && abs(velocityX) <= abs(velocityY)) return
        when (activity.gestureState.gestureDirection) {
            1 -> if (activity.floatingState.leftScrollNavi?.isOut() == true) {
                if (rtl) {
                    if (!forwardDone && velocityX > senseSlop()) activity.startGoForward()
                } else if (!backDone && velocityX > senseSlop()) {
                    activity.goBackFromBackKey(null)
                }
            }
            2 -> if (activity.floatingState.rightScrollNavi?.isOut() == true) {
                if (rtl) {
                    if (!backDone && velocityX < -senseSlop()) activity.goBackFromBackKey(null)
                } else if (!forwardDone && velocityX < -senseSlop()) {
                    activity.startGoForward()
                }
            }
        }
    }
}

internal fun gestureEnd(webViewActivity: WebViewActivity) {
    if (webViewActivity.currentPage != null) {
        val gestureDirection = webViewActivity.gestureState.gestureDirection
        var handled = true
        if (gestureDirection != 0 || webViewActivity.gestureState.edgeHint == 0) {
            if (gestureDirection == 3) {
                webViewActivity.pageTabs.settleTabSwipe(gestureDirection)
            } else {
                val gestureMode = webViewActivity.gestureState.gestureMode
                if (gestureMode == 0) {
                    if (gestureDirection == 1) {
                        if (webViewActivity.swipeBackOpensTab()) {
                            webViewActivity.pageTabs.finishPageSwipe(webViewActivity.gestureState.gestureDirection)
                        } else {
                            val leftScrollNavi = webViewActivity.floatingState.leftScrollNavi
                            if (!(if (leftScrollNavi == null) false else leftScrollNavi.isOut())) {
                                webViewActivity.pageButtons.resetScrollNavis(false, false)
                            } else if (!webViewActivity.gestureState.edgeTouchActive && webViewActivity.tabsState.layoutRtl) {
                                webViewActivity.startGoForward()
                            } else {
                                webViewActivity.goBackFromBackKey(null)
                            }
                        }
                    } else if (gestureDirection == 2) {
                        if (webViewActivity.swipeForwardOpensTab()) {
                            webViewActivity.pageTabs.finishPageSwipe(webViewActivity.gestureState.gestureDirection)
                        } else {
                            val rightScrollNavi = webViewActivity.floatingState.rightScrollNavi
                            if (!(if (rightScrollNavi == null) false else rightScrollNavi.isOut())) {
                                webViewActivity.pageButtons.resetScrollNavis(false, false)
                            } else if (webViewActivity.gestureState.edgeTouchActive || webViewActivity.tabsState.layoutRtl) {
                                webViewActivity.goBackFromBackKey(null)
                            } else {
                                webViewActivity.startGoForward()
                            }
                        }
                    }
                } else if (gestureMode != 1) {
                    webViewActivity.pageTabs.finishTabSwipe(gestureDirection)
                } else if (gestureDirection == 1) {
                    if (webViewActivity.gestureState.edgeTouchActive && webViewActivity.tabsState.tabSwipeActive) {
                        val leftScrollNavi = webViewActivity.floatingState.leftScrollNavi
                        if (leftScrollNavi != null && leftScrollNavi.isOut()) {
                            webViewActivity.goBackFromBackKey(null)
                        } else {
                            webViewActivity.pageTabs.finishTabSwipe(webViewActivity.gestureState.gestureDirection)
                        }
                    } else {
                        webViewActivity.pageTabs.finishTabSwipe(webViewActivity.gestureState.gestureDirection)
                    }
                } else if (gestureDirection != 2) {
                    webViewActivity.pageTabs.finishTabSwipe(gestureDirection)
                } else if (webViewActivity.gestureState.edgeTouchActive && webViewActivity.tabsState.tabSwipeActive) {
                    val rightScrollNavi = webViewActivity.floatingState.rightScrollNavi
                    if (rightScrollNavi != null && rightScrollNavi.isOut()) {
                        webViewActivity.goBackFromBackKey(null)
                    } else {
                        webViewActivity.pageTabs.finishTabSwipe(webViewActivity.gestureState.gestureDirection)
                    }
                } else {
                    webViewActivity.pageTabs.finishTabSwipe(webViewActivity.gestureState.gestureDirection)
                }
            }
            handled = false
        } else {
            webViewActivity.floatingState.gestureHint?.hideLater()
            val edgeHint = webViewActivity.gestureState.edgeHint
            if (edgeHint == 1) {
                webViewActivity.runMenuItem(null, ZoneSettings.gesUpLeft.value)
            } else if (edgeHint == 2) {
                webViewActivity.runMenuItem(null, ZoneSettings.gesUpRight.value)
            } else if (edgeHint == 3) {
                webViewActivity.runMenuItem(null, ZoneSettings.gesDownLeft.value)
            } else if (edgeHint == 4) {
                webViewActivity.runMenuItem(null, ZoneSettings.gesDownRight.value)
            }
        }
        if (webViewActivity.isZoneGestureOff()) {
            webViewActivity.floatingState.leftScrollNavi?.hide()
            webViewActivity.floatingState.rightScrollNavi?.hide()
        }
        val gesNoti: MyGesNoti? = if (!handled) webViewActivity.floatingState.gestureHint else null
        if (!handled && gesNoti != null) {
            gesNoti.fadeOutNow()
        }
        val scrollBar: MyScrollBar? = if (ZoneSettings.scrollPos.value != 0) webViewActivity.floatingState.scrollBar else null
        if (ZoneSettings.scrollPos.value != 0 && scrollBar != null) {
            scrollBar.restartTimer()
        }
        val pullView: MyPullView? = if (ZoneSettings.pullRefresh.value) webViewActivity.pageState.pullView else null
        if (ZoneSettings.pullRefresh.value && pullView != null) {
            pullView.cancelTouch()
        }
        if (webViewActivity.floatingState.imageButton != null && webViewActivity.bridgeState.snsFixApplied && ZoneSettings.downPos.value == 3) {
            val pageUrl = webViewActivity.pageState.pageUrl
            val handler: Handler? = if ((if (pageUrl.isNullOrEmpty()) false else pageUrl.startsWith("https://m.facebook.com/reel"))) webViewActivity.mainHandler else null
            if ((if (pageUrl.isNullOrEmpty()) false else pageUrl.startsWith("https://m.facebook.com/reel")) && handler != null) {
                handler.post { downNotiPanelRefresh(webViewActivity) }
            }
        }
    }
    webViewActivity.gestureState.gestureMode = 2
    webViewActivity.gestureState.gestureZone = 0
    webViewActivity.gestureState.gestureDirection = 0
    webViewActivity.gestureState.edgeDirection = 0
    webViewActivity.gestureState.edgeHint = 0
    webViewActivity.tabsState.tabSwipeActive = false
}

class LongPressInspect(val wa: WebViewActivity, val html: String? = null) : Runnable {
    /**
     * Finds the page's preview media from its html (Hn) when none is known yet (In): on Facebook the last
     * attribute holding wa.an http .jpg url; elsewhere the reader-mode cover image, else the first real <video> or
     * <source type=video/ *></source> url (blob: and YouTube skipped, relative urls resolved). wa.Nn marks a video; a video
     * url is also kept in wa.On and shown via WvaLongPressInspect2. Always ends with wa.Jn = true and wa.handleLinkLongPress().
    </video> */
    override fun run() {
        val activity = wa
        val html = this@LongPressInspect.html
        val page = activity.pageState.pageUrl
        val host = activity.pageState.pageHost
        if (activity.longPressState.longPressImage.isNullOrEmpty() && !host.isNullOrEmpty() && !html.isNullOrEmpty()
        ) {
            var doc: Document?
            try {
                doc = page?.let { Jsoup.parse(html, it) }
            } catch (_: Exception) {
                doc = null
            }
            if (doc != null) {
                if (host.endsWith("facebook.com")) {
                    val image = facebookImage(doc)
                    if (!image.isNullOrEmpty()) {
                        activity.longPressState.longPressImage = image
                        activity.longPressState.longPressIsVideo = false
                    }
                } else {
                    var image: String? = ReadHtml.firstImage(doc)
                    if (image.isNullOrEmpty()) {
                        image = ReadHtml.figureImage(doc)
                    }
                    if (image.isNullOrEmpty()) {
                        image = ReadHtml.pictureImage(doc)
                    }
                    if (image.isNullOrEmpty()) {
                        image = ReadHtml.ampImage(doc)
                    }
                    val base = UrlUtil.hostOf(page, true)
                    var video: String? = null
                    try {
                        video = firstVideo(doc.select("video"), base, false)
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityGestureHandlers.run", e)
                    }
                    if (video == null) {
                        try {
                            video = firstVideo(doc.select("source"), base, true)
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityGestureHandlers.run", e)
                        }
                    }
                    if (!image.isNullOrEmpty()) {
                        activity.longPressState.longPressImage = image
                        activity.longPressState.longPressIsVideo = false
                    } else if (!video.isNullOrEmpty()) {
                        activity.longPressState.longPressImage = video
                        activity.longPressState.longPressIsVideo = true
                    }
                    activity.longPressState.longPressVideo = video
                    if (!video.isNullOrEmpty() && activity.webCoord != null) {
                        activity.webCoord?.postDelayed({ longPressInspect2Task(activity) }, 300L)
                    }
                }
            }
        }
        activity.longPressState.longPressInspected = true
        activity.handleLinkLongPress()
    }

    private fun firstVideo(elements: Elements?, base: String?, typed: Boolean): String? {
        if (elements == null) {
            return null
        }
        for (element in elements) {
            if (typed) {
                val type = element.attr("type")
                if (type.isNullOrEmpty() || !type.startsWith("video")) {
                    continue
                }
            }
            var src = element.attr("src")
            if (src.isNullOrEmpty() || src.startsWith("blob:") || src.contains("youtube.com")) {
                continue
            }
            if (!URLUtil.isNetworkUrl(src)) {
                src = absoluteUrl(src, base) ?: continue
                if (!URLUtil.isNetworkUrl(src)) {
                    continue
                }
            }
            return src
        }
        return null
    }

    /** The last attribute value with wa.an http .jpg url, unquoted, unescaped and decoded.  */
    private fun facebookImage(doc: Document): String? {
        var value: String? = null
        try {
            val all = doc.allElements
            for (element in all) {
                for (attribute in element.attributes()) {
                    val attrValue = attribute.value
                    if (!attrValue.isNullOrEmpty() && attrValue.contains("http") && attrValue.contains(".jpg")) {
                        value = attrValue
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityGestureHandlers.facebookImage", e)
        }
        if (value.isNullOrEmpty()) {
            return null
        }
        if (!value.startsWith("http")) {
            val len = value.length
            var quote = '"'
            var at = value.indexOf("\"http")
            if (at == -1) {
                quote = '\''
                at = value.indexOf("'http")
            }
            if (at != -1) {
                if (at + 5 >= len) {
                    return null
                }
                val end = value.indexOf(quote, at + 5)
                val start = at + 1
                if (end <= start || end > len) {
                    return null
                }
                value = value.substring(start, end)
            }
            if (value.isNullOrEmpty() || !value.startsWith("http")) {
                return null
            }
        }
        value = value.replace("\\/", "/").replace('\\', '%').replace(" ", "")
        var decoded: String?
        try {
            decoded = URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            decoded = value
        }
        return if (decoded.isNullOrEmpty()) null else decoded.replace("amp;", "")
    }
}

fun WebViewActivity.handleLinkLongPress() {
    var handler: Handler?
    if (longPressState.longPressHandled || videoFrame != null) {
        return
    }
    var delayMs: Long = 400
    if (!longPressState.longPressMessageSeen || !longPressState.longPressInspected) {
        if (!longPressState.longPressSrcUrl.isNullOrEmpty()) {
        }
        handler = this.mainHandler
        if (handler == null) {
            return
        }
        handler.postDelayed(Runnable { longPressFollowUp(this) }, delayMs)
    }
    val longPressLinkUrl = longPressState.longPressLinkUrl
    val srcUrl = if (!longPressState.longPressSrcUrl.isNullOrEmpty()) longPressState.longPressSrcUrl else longPressState.longPressImage
    if (longPressLinkUrl.isNullOrEmpty() && srcUrl.isNullOrEmpty()) {
        val longPressTitle = longPressState.longPressTitle
        if (longPressTitle.isNullOrEmpty()) {
            if (!BrowserSettings.areaBlock.value || longPressState.longPressPending) return
            val menuHandler = this.mainHandler ?: return
            menuHandler.postDelayed({ offerAreaMenuTask(this) }, 400L)
            return
        }
        if (longPressState.longPressPending) {
            return
        }
        this.mainHandler?.let { mainHandler ->
            mainHandler.postDelayed({ offerLinkTitle(this, linkTitleText = longPressTitle) }, 400L)
            return
        }
        return
    }
    delayMs = 0
    handler = this.mainHandler
    if (handler == null) {
        return
    }
    handler.postDelayed(Runnable { longPressFollowUp(this) }, delayMs)
}

fun WebViewActivity.resetGestureState(alert: kotlin.Boolean, resetIcons: kotlin.Boolean) {
    if ((alert == true)) {
        gestureState.gestureMode = 2
        gestureState.gestureZone = 0
        gestureState.gestureDirection = 0
        gestureState.edgeDirection = 0
        gestureState.edgeHint = 0
        tabsState.tabSwipeActive = false
    }
    barsState.resetIcons = (resetIcons) == true
    barsState.barTouchDown = false
    barsState.overScrollMoves = 0
    barsState.scrolledMoves = 0
    barsState.barTouchDecided = false
    floatingState.floatingShown = false
}

fun WebViewActivity.edgeSwipeDirection(touchX: kotlin.Float, touchY: kotlin.Float): Int {
    if (gestureState.touchDownEdge != 0 && abs(touchX - barsState.touchStartX) > abs(touchY - barsState.touchStartY)) {
        return if (touchX > barsState.touchStartX) 1 else 2
    }
    return 0
}

fun WebViewActivity.startEdgeGesture() {
    val edgeTouchSide = gestureState.edgeTouchSide
    val rightBack = ZoneSettings.gesRight.value != 2 && (if (!tabsState.layoutRtl) edgeTouchSide != 2 else edgeTouchSide != 1)
    resetEdgeTouch()
    gestureState.gestureMode = 2
    gestureState.gestureZone = 0
    if (pageBars.isBarUpdatePending()) {
        if (tabsState.goBackPageBusy) {
            return
        }
        if (gestureState.blockedTouchDownTime == 0L) {
            gestureState.blockedTouchDownTime = System.currentTimeMillis()
            return
        } else {
            if (System.currentTimeMillis() - gestureState.blockedTouchDownTime > 500) {
                releaseStuckWaits()
                return
            }
            return
        }
    }
    gestureState.blockedTouchDownTime = 0L
    if (SyncSettings.splash.value || this.currentPage == null) {
        finish()
        return
    }
    if (isReaderOpen()) {
        val dialogViewRead = dialogsState.viewReadDialog ?: return
        if (dialogViewRead.videoImage != null) {
            dialogViewRead.releaseVideo()
            return
        } else {
            dialogViewRead.handleBack()
            return
        }
    }
    if (dialogsState.menuListDialog != null) {
        closeMenuDialogs()
        return
    }
    if (dialogsState.videoMenuDialog != null) {
        closeVideoMenuDialog()
        return
    }
    if (dialogsState.newsMenuDialog != null) {
        pageQuick.closeNewsMenuDialog()
        return
    }
    quickState.quickSubView?.let { quickSubView ->
        if (quickSubView.leaveEditMode()) {
            return
        }
        quickSubView.closeView()
        return
    }
    if (tabsState.tabBarSubView != null) {
        pageTabs.closeTabBarSubView()
        return
    }
    if (translateBar.isOpen) {
        translateBar.hide()
        return
    }
    if (pageState.coverView != null) {
        removeCoverView()
        return
    }
    if (pageState.popupPage != null) {
        destroyPopupPage()
        return
    }
    if (areaState.areaToolbar != null) {
        hidePageOverlays(true)
        return
    }
    if (!rightBack) {
        val currentPage = this.currentPage ?: return
        if (currentPage.errors.crashShown) {
            currentPage.removeCrashView(null)
        }
        if (currentPage.errors.sslShown) {
            currentPage.removeSslView()
            return
        }
    }
    if (this.currentPage?.startHost?.handleBack() == true) {
        return
    }
    val quickView = this.currentPage?.quickPanel
    if (quickView != null && quickView.handleBack()) {
        return
    }
    quickState.quickSchEdit?.let { quickSchEdit ->
        if (quickSchEdit.opening || quickSchEdit.edgeStarted) {
            return
        }
        val shownView = quickSchEdit.shownView
        if (shownView != null && shownView.handleBack()) {
            quickSchEdit.edgeStarted = true
            return
        }
    }
    if (videoFrame != null) {
        pageVideo.exitVideoFrame()
        return
    }
    if (pageFind.isOpen) {
        pageFind.exit(true)
        return
    }
    if (ReadSettings.guideGesture.value && edgeTouchSide != 0) {
        // a tip now, and the back swipe still goes back
        showGestureGuide()
    }
    if (!rightBack) {
        miscState.exitOnBackArmed = false
        gestureState.edgeGestureStarted = edgeTouchSide != 0
        goBackFromBackKey(exitOnBackListener(this))
    } else if (ZoneSettings.gesRight.value == 1) {
        goToNextTab()
    } else {
        startGoForward()
    }
}

internal fun swipeToPrevTab(webViewActivity: WebViewActivity): Runnable {
    fun swipePrev() {
        webViewActivity.pageTabs.animateTabSwipe(4, true)
    }
    return Runnable {
        webViewActivity.pageTabs.dragPrevTab(0.5f, 4)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { swipePrev() }
    }
}

internal fun swipeToNextTab(webViewActivity: WebViewActivity): Runnable {
    fun swipeNext() {
        webViewActivity.pageTabs.animateTabSwipe(4, false)
    }
    return Runnable {
        webViewActivity.pageTabs.dragNextTab(webViewActivity.pageAreaWidth() - 0.5f, false)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { swipeNext() }
    }
}

internal fun longPressFollowUpTask(wa: WebViewActivity, linkFlag: Boolean = false, fromFollowUp: Boolean = false, linkUrl: String? = null, imageUrl: String? = null, title: String? = null): Runnable {
    return Runnable {
        val webViewActivity = wa
        webViewActivity.showUrlLinkDialog(linkUrl, imageUrl, linkFlag, title, fromFollowUp)
    }
}

internal fun placeMoveHint(webViewActivity: WebViewActivity) {
    webViewActivity.floatingState.moveHint?.let { webMoveText ->
        webMoveText.place(webViewActivity.pageState.webBody, webViewActivity.floatingState.moveHintX, webViewActivity.floatingState.moveHintY)
        webViewActivity.floatingState.moveHint?.setVisibility(View.VISIBLE)
    }
}

internal fun placeLinkTitlePill(webViewActivity: WebViewActivity) {
    webViewActivity.longPressState.linkTitlePill?.let { webAreaText ->
        webAreaText.place(webViewActivity.pageState.webBody, webViewActivity.longPressState.linkPillX, webViewActivity.longPressState.linkPillY)
        webViewActivity.longPressState.linkTitlePill?.setVisibility(View.VISIBLE)
    }
}

fun WebViewActivity.resetEdgeTouch() {
    gestureState.touchDownEdge = 0
    gestureState.edgeTouchSide = 0
    gestureState.edgeTouchActive = false
}

fun WebViewActivity.twoFingerDx(motionEvent: MotionEvent?): kotlin.Float {
    val startX = gestureState.pinchStartX
    if (startX != null) {
        try {
            if (motionEvent != null && motionEvent.pointerCount >= 2) {
                val dx = motionEvent.getX(0) - startX[0]
                if ((motionEvent.getX(1) - startX[1]) * dx >= 0.0f) {
                    return dx
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityGestureHandlers.twoFingerDx", e)
        }
    }
    return 0.0f
}

fun WebViewActivity.twoFingerDy(motionEvent: MotionEvent?): kotlin.Float {
    val startY = gestureState.pinchStartY
    if (startY != null) {
        try {
            if (motionEvent != null && motionEvent.pointerCount >= 2) {
                val dy = motionEvent.getY(0) - startY[0]
                if ((motionEvent.getY(1) - startY[1]) * dy >= 0.0f) {
                    return dy
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityGestureHandlers.twoFingerDy", e)
        }
    }
    return 0.0f
}

fun WebViewActivity.edgeAt(touchX: kotlin.Float): Int {
    val webBody = pageState.webBody
    if (webBody == null || !hasSideGestures()) {
        return 0
    }
    if (touchX < MainApp.dp24) {
        return 1
    }
    return if (touchX > ((webBody.width - MainApp.dp24).toFloat())) 2 else 0
}

fun WebViewActivity.isZoneGestureOff(): kotlin.Boolean {
    val rightGesture = if (ZoneSettings.gesTop.value == 0 || ZoneSettings.gesBot.value == 0) 0 else ZoneSettings.gesLeft.value
    val leftGesture = if (ZoneSettings.gesTop.value == 0 || ZoneSettings.gesBot.value == 0 || rightGesture == 0) 0 else ZoneSettings.gesRight.value
    if (ZoneSettings.gesTop.value == 0 || ZoneSettings.gesBot.value == 0 || rightGesture == 0 || leftGesture == 0 || ZoneSettings.gesCenter.value == 0) {
        return true
    }
    if (BrowserSettings.showNavi.value) {
        return false
    }
    return (rightGesture == 2 || leftGesture == 2) && hasSideGestures()
}

fun WebViewActivity.swipeForwardOpensTab(): kotlin.Boolean {
    if (gestureState.touchDownEdge != 0) {
        return false
    }
    val layoutRtl = tabsState.layoutRtl
    val addPage = ZtwoSettings.addPage.value
    if (layoutRtl) {
        return addPage && !pageCanGoBack()
    }
    return addPage && !pageCanGoForward()
}

fun WebViewActivity.swipeBackOpensTab(): kotlin.Boolean {
    if (gestureState.touchDownEdge != 0) {
        return false
    }
    val layoutRtl = tabsState.layoutRtl
    val addPage = ZtwoSettings.addPage.value
    if (layoutRtl) {
        return addPage && !pageCanGoForward()
    }
    return addPage && !pageCanGoBack()
}

internal fun offerLinkTitle(wa: WebViewActivity, linkTitleText: String? = null) {
    val webViewActivity = wa
    if (linkTitleText.isNullOrEmpty() || webViewActivity.longPressState.longPressPending || webViewActivity.longPressState.longPressHandled || webViewActivity.dialogsState.urlLinkDialog != null || webViewActivity.dialogsState.actionMode != null) return
    val page = webViewActivity.currentPage ?: return
    page.swipeTouch = true
    if (webViewActivity.isClosing || webViewActivity.longPressState.linkPillBusy) {
        return
    }
    webViewActivity.longPressState.linkPillJob = webViewActivity.startJob {
        webViewActivity.nextTurn()
        webViewActivity.showLinkTitlePill(linkTitleText)
    }
}

internal fun longPressInspect2Task(webViewActivity: WebViewActivity) {
    webViewActivity.dialogsState.urlLinkDialog?.updateVideoLabel()
}
