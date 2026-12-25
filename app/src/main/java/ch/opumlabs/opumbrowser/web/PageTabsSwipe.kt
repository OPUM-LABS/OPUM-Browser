package ch.opumlabs.opumbrowser.web

import android.animation.ValueAnimator
import android.view.View
import android.view.ViewGroup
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
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestFrame.PageSwipeUpdate
import java.lang.Exception
import java.util.ArrayList
import kotlin.math.abs

// Swiping between pages and tabs: dragging the next or previous page or tab, the slide animations, and finishing a swipe.

fun PageTabs.previewPrevTabTask(): Runnable {
    val webViewActivity = wa
    fun revealPrevTab() {
        val webNestFrame = webViewActivity.tabsState.swipeTabFrame ?: return
        webViewActivity.pageTabs.revealPrevTab(webNestFrame.tabY, true)
    }
    return Runnable {
        webViewActivity.pageTabs.revealPrevTab(0.0f, false)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post { revealPrevTab() }
    }
}

/** Ends the page animation; [toPage] is the kept page to go to (-1: the one before or after, by [pageSwipeForward]). */
fun PageTabs.finishPageAnim(direction: Int, pageSwipeForward: kotlin.Boolean, toPage: Int = -1) {
    with(wa) {
        if (tabsState.currentFrame == null || this.currentPage == null) {
            return
        }
        this.tabsState.animPage?.let { animPage ->
            val pageAnimator = animPage.anim.pageAnimator
            if (pageAnimator != null) {
                pageAnimator.cancel()
                animPage.anim.pageAnimator = null
            }
            this.tabsState.animPage = null
        }
        animFrame?.let { webNestFrame ->
            webNestFrame.cancelAnims()
            animFrame = null
        }
        tabsState.pageSwipeState = 0
        this.tabsState.pageSwipeForward = false
        dialogsState.swipePage = null
        tabsState.swipeFrame = null
        this.currentPage?.resetSwipeShade()
        tabsState.currentFrame?.resetFakeX()
        val currentFrame = tabsState.currentFrame
        if (direction != 4) {
            currentFrame?.trimBefore()
            return
        }
        if (currentFrame == null) {
            return
        }
        val pageIndex =
            if (toPage >= 0) toPage else if ((pageSwipeForward == true)) currentFrame.pageIndex - 1 else currentFrame.pageIndex + 1
        val pageItem = tabsState.currentFrame?.pageItemAt(pageIndex)
        if (pageItem == null) {
            tabsState.currentFrame?.trimBefore()
            tabsState.lastPageNoticeShown = false
            val currentPage = this.currentPage
            if ((pageSwipeForward == true)) {
                currentPage?.goBack()
                return
            } else {
                currentPage?.goForward()
                return
            }
        }
        finishProgress()
        pageFind.exit(true)
        hidePageOverlays(true)
        val nextPage = pageItem.webNestView
        if (nextPage != null && nextPage.visibility != View.VISIBLE) {
            if (!nextPage.blank.blankPageUrl.isNullOrEmpty()) {
                nextPage.setBackgroundColor(0)
            }
            nextPage.setVisibility(View.VISIBLE)
        }
        this.currentPage?.setWebViewClient(MainUtil.quietWebClient)
        this.currentPage?.webChromeClient = null
        this.currentPage?.setDownloadListener(null)
        this.currentPage?.setVisibility(View.GONE)
        barsState.pageItem = pageItem
        barsState.animPageIndex = pageIndex

    }
}

fun PageTabs.revealPrevTab(tabY: kotlin.Float, animate: kotlin.Boolean) {
    with(wa) {
        if ((animate == true)) {
            tabsState.swipeTabFrame?.let { webNestFrame ->
                if (webNestFrame.animateTabY(2)) {
                    tabsState.tabSwipeState = 2
                    tabsState.swipePrevFrame = tabsState.swipeTabFrame
                    tabsState.tabSwipeForward = false
                }
                tabsState.swipeTabFrame = null
                return
            }
            return
        }
        var size = currentTabIndex - 1
        val tabItems = tabsState.tabItems ?: return
        if (size < 0) {
            size = tabItems.size - 1
        }
        if (tabsState.currentFrame == null) return
        val tabs = tabsState.tabItems ?: return
        if (size < 0 || size >= tabs.size) return
        try {
            if (size != currentTabIndex) {
                val tab = tabs[size] ?: return
                tab.webFrame?.let { webFrame ->
                    val pageValid = webFrame.pageValid
                    if (pageValid != null && pageValid.blank.blankPending) {
                        pageValid.setBarColors(pageThemeColor(), pageThemeLight())
                    }
                    if (webFrame.visibility != View.VISIBLE) {
                        val targetIndex = (pageLayout?.indexOfChild(tab.webFrame) ?: -1)
                        val currentIndex = (pageLayout?.indexOfChild(tabsState.currentFrame) ?: -1)
                        if (targetIndex == -1 || targetIndex > currentIndex) {
                            pageLayout?.moveFrameTo(tab.webFrame, currentIndex)
                        }
                        tab.webFrame?.setVisibility(View.VISIBLE)
                    }
                }
            }
            val currentFrame = tabsState.currentFrame
            tabsState.swipeTabFrame = currentFrame
            currentFrame?.tabY = tabY
        } catch (e: Exception) {
            AppLog.skipped("PageTabs.revealPrevTab", e)
        }

    }
}

fun PageTabs.dragNextPage(pageX: kotlin.Float) {
    with(wa) {
        var pageX = pageX
        val webNestFrame = tabsState.currentFrame
        if (webNestFrame == null || currentPage == null) {
            return
        }
        var started = true
        try {
            (tabsState.currentFrame?.pageItemAt(webNestFrame.pageIndex + 1))?.let { pageItem ->
                val page = pageItem.webNestView
                if (page == null) {
                    if (tabsState.swipeFrame == null && tabsState.layoutRtl) {
                        pageX = 0.0f
                    }
                    val currentFrame = tabsState.currentFrame
                    tabsState.swipeFrame = currentFrame
                    currentFrame?.setSwipeOffset(pageX, true)
                    return
                }
                var attached = false
                if (page.visibility != View.VISIBLE) {
                    if (tabsState.layoutRtl) {
                        page.pageX = 0.0f
                    } else {
                        started = false
                    }
                    if (!page.blank.blankPageUrl.isNullOrEmpty()) {
                        page.setBackgroundColor(0)
                    }
                    page.setVisibility(View.VISIBLE)
                    attachAnimListener(page)
                    attached = started
                }
                dialogsState.swipePage = page
                if (attached) {
                    return
                }
                page.pageX = pageX
            }
        } catch (e: Exception) {
            AppLog.skipped("PageTabs.dragNextPage", e)
        }

    }
}

fun PageTabs.finishTabAnim(direction: Int, tabSwipeForward: kotlin.Boolean) {
    with(wa) {
        tabsState.swipePrevFrame?.let { webNestFrame ->
            webNestFrame.cancelAnims()
            tabsState.swipePrevFrame = null
        }
        tabsState.swipeNextFrame?.let { swipeNextFrame ->
            swipeNextFrame.cancelAnims()
            tabsState.swipeNextFrame = null
        }
        this.webCoord?.clearCloseHint()
        var size = 0
        tabsState.tabSwipeState = 0
        tabsState.tabSwipeForward = false
        tabsState.swipeTabFrame = null
        tabsState.swipeNextTabFrame = null
        barsState.addressEditAfterAdd = false
        if (direction == 2) {
            if (currentPage == null || tabsState.finishTabAnimBusy) {
                return
            }
            val currentTab = tabItemAt(this.currentTabIndex) ?: return
            finishProgress()
            pageFind.exit(true)
            hidePageOverlays(true)
            tabsState.finishTabAnimJob = startJob { finishTabCloseSteps(currentTab) }
            return
        }
        if (direction == 3) {
            selectTab(this.currentTabIndex, false)
            return
        }
        if (direction == 4) {
            val currentTabIndex = this.currentTabIndex
            val neighbor = if ((tabSwipeForward == true)) currentTabIndex - 1 else currentTabIndex + 1
            if (!ZtwoSettings.tabLoop.value) {
                size = neighbor
            } else if (!tabSwipeForward) {
                val tabItems = tabsState.tabItems ?: return
                if (neighbor < tabItems.size) {
                    size = neighbor
                } else if (this.currentTabIndex == 0) {
                    return
                }
            } else if (neighbor < 0) {
                val tabItems = tabsState.tabItems
                val size = if (tabItems == null) 0 else (tabItems.size - 1)
                if (tabItems == null || size == this.currentTabIndex) {
                    return
                }
            } else {
                size = neighbor
            }
            selectTab(size, true)
        }

    }
}

fun PageTabs.dragNextTab(tabX: kotlin.Float, animate: kotlin.Boolean) {
    with(wa) {
        var tabX = tabX
        val found: kotlin.Boolean
        var attached = false
        if ((animate == true)) {
            animateTabSwipe(4, false)
            return
        }
        var index = currentTabIndex + 1
        if (ZtwoSettings.tabLoop.value) {
            val tabItems = tabsState.tabItems ?: return
            if (index >= tabItems.size) {
                if (currentTabIndex == 0) {
                    return
                } else {
                    index = 0
                }
            }
        }
        if (tabsState.currentFrame == null) return
        val tabs = tabsState.tabItems ?: return
        if (index < 0 || index >= tabs.size) return
        try {
            (tabsState.tabItems?.get(index))?.let { tab ->
                val webNestFrame = tab.webFrame
                if (webNestFrame == null) {
                    if (tabsState.swipeNextTabFrame == null && tabsState.layoutRtl) {
                        tabX = 0.0f
                    }
                    val currentFrame = tabsState.currentFrame
                    tabsState.swipeNextTabFrame = currentFrame
                    currentFrame?.setSwipeOffset(tabX, false)
                    return
                }
                val pageValid = webNestFrame.pageValid
                if (pageValid != null && pageValid.blank.blankPending) {
                    pageValid.setBarColors(pageThemeColor(), pageThemeLight())
                }
                if (webNestFrame.visibility != View.VISIBLE) {
                    if (tabsState.layoutRtl) {
                        tab.webFrame?.tabX = 0.0f
                        found = true
                    } else {
                        found = false
                    }
                    val targetIndex = (pageLayout?.indexOfChild(tab.webFrame) ?: -1)
                    val currentIndex = (pageLayout?.indexOfChild(tabsState.currentFrame) ?: -1)
                    if (targetIndex == -1) {
                        pageLayout?.moveFrameTo(tab.webFrame, currentIndex + 1)
                    } else if (targetIndex < currentIndex) {
                        pageLayout?.moveFrameTo(tab.webFrame, currentIndex)
                    }
                    tab.webFrame?.setVisibility(View.VISIBLE)
                    attached = found
                }
                val webFrame = tab.webFrame
                tabsState.swipeTabFrame = webFrame
                if (attached) {
                    return
                }
                webFrame?.tabX = tabX
            }
        } catch (e: Exception) {
            AppLog.skipped("PageTabs.dragNextTab", e)
        }

    }
}

fun PageTabs.dragPrevTab(tabX: kotlin.Float, direction: Int) {
    with(wa) {
        // a close by touch (not by Back) offers Undo, whatever an earlier Back left in the flag
        if (direction == 4) tabsState.noTabUndo = false
        var size = currentTabIndex - 1
        if (ZtwoSettings.tabLoop.value) {
            val tabItems = tabsState.tabItems ?: return
            val size = if (size < 0) (tabItems.size - 1) else 0
            if (size < 0 && size == currentTabIndex) {
                return
            }
        }
        if (tabsState.currentFrame == null) return
        val tabs = tabsState.tabItems ?: return
        if (size < 0 || size >= tabs.size) return
        try {
            (tabsState.tabItems?.get(size))?.let { tab ->
                val webNestFrame = tab.webFrame
                if (webNestFrame != null) {
                    val pageValid = webNestFrame.pageValid
                    if (pageValid != null && pageValid.blank.blankPending) {
                        pageValid.setBarColors(pageThemeColor(), pageThemeLight())
                    }
                    if (webNestFrame.visibility != View.VISIBLE) {
                        val targetIndex = (pageLayout?.indexOfChild(tab.webFrame) ?: -1)
                        val currentIndex = (pageLayout?.indexOfChild(tabsState.currentFrame) ?: -1)
                        if (targetIndex == -1 || targetIndex > currentIndex) {
                            pageLayout?.moveFrameTo(tab.webFrame, currentIndex)
                        }
                        tab.webFrame?.setVisibility(View.VISIBLE)
                    }
                }
                val currentFrame = tabsState.currentFrame
                tabsState.swipeTabFrame = currentFrame
                currentFrame?.tabX = tabX
                if (tabsState.tabSwipeActive) {
                    webCoord?.updateCloseHint(tabX, tabsState.layoutRtl)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("PageTabs.dragPrevTab", e)
        }

    }
}

fun PageTabs.finishPageSwipe(direction: Int) {
    with(wa) {
        if (direction != 0) {
            if (dialogsState.swipePage == null && tabsState.swipeFrame == null) {
                return
            }
            var pageSwipeForward = direction == 1
            if (tabsState.layoutRtl) {
                if (pageSwipeForward) {
                    if (pageSwipeX() > pageAreaWidth() / 2) {
                        animatePageSwipe(4, false)
                        return
                    }
                } else if (pageSwipeX() < pageAreaWidth() / 2) {
                    animatePageSwipe(4, true)
                    return
                }
                pageSwipeForward = !pageSwipeForward
            } else if (pageSwipeForward) {
                if (pageSwipeX() > pageAreaWidth() / 2) {
                    animatePageSwipe(4, true)
                    return
                }
            } else if (pageSwipeX() < pageAreaWidth() / 2) {
                animatePageSwipe(4, false)
                return
            }
            animatePageSwipe(3, pageSwipeForward)
        }

    }
}

fun PageTabs.settleTabSwipe(direction: Int) {
    with(wa) {
        if (direction == 0) return
        val webNestFrame = tabsState.swipeTabFrame ?: return
        if (direction == 3) {
            val tabY = webNestFrame.tabY
            if (tabY > ((pageState.webBody ?: return).rectBottom / 2) - MainApp.dp48) {
                revealPrevTab(tabY, true)
                return
            }
            if (webNestFrame.animateTabY(3)) {
                tabsState.tabSwipeState = 3
                tabsState.swipePrevFrame = tabsState.swipeTabFrame
                tabsState.tabSwipeForward = false
            }
            tabsState.swipeTabFrame = null
            return
        }
        var forward = direction == 1
        if (tabsState.layoutRtl) {
            if (forward) {
                if (tabSwipeX() > pageAreaWidth() / 2) {
                    animateTabSwipe(4, false)
                    return
                }
            } else if (tabSwipeX() < pageAreaWidth() / 2) {
                if (tabsState.tabSwipeActive) {
                    animateTabSwipe(2, true)
                    return
                } else {
                    animateTabSwipe(4, true)
                    return
                }
            }
            forward = !forward
        } else if (forward) {
            if (tabSwipeX() > pageAreaWidth() / 2) {
                if (tabsState.tabSwipeActive) {
                    animateTabSwipe(2, true)
                    return
                } else {
                    animateTabSwipe(4, true)
                    return
                }
            }
        } else if (tabSwipeX() < pageAreaWidth() / 2) {
            animateTabSwipe(4, false)
            return
        }
        animateTabSwipe(3, forward)

    }
}

fun PageTabs.animatePageSwipe(direction: Int, pageSwipeForward: kotlin.Boolean) {
    with(wa) {
        var width: Int = 0
        val page = dialogsState.swipePage
        if (page == null) {
            tabsState.swipeFrame?.let { webNestFrame ->
                if (webNestFrame.animateTabX(direction, pageSwipeForward)) {
                    tabsState.pageSwipeState = direction
                    animFrame = tabsState.swipeFrame
                    this.tabsState.pageSwipeForward = pageSwipeForward
                }
                tabsState.swipeFrame = null
                return
            }
            return
        }
        attachAnimListener(page)
        val swipePage = dialogsState.swipePage
        if (direction != 0 && swipePage != null && swipePage.anim.pageAnimator == null) {
            width = swipePage.width
            if (width == 0) {
                width = (swipePage.parent as? View)?.width ?: 0
            }
        }
        if (direction != 0 && swipePage != null && swipePage.anim.pageAnimator == null && width != 0) {
            swipePage.shade.ensureShadePaints()
            val targetX =
                if ((direction == 3) == (pageSwipeForward != swipePage.layoutRtl)) 0 else width
            val float = targetX.toFloat()
            if ((swipePage.swipeOffset).compareTo(float) == 0) {
                swipePage.anim.notifyAnimEnd(direction, pageSwipeForward)
            } else {
                swipePage.anim.animTargetX = targetX
                swipePage.anim.animIndex = direction
                swipePage.anim.animForward = (pageSwipeForward) == true
                val swipeOffset = swipePage.swipeOffset
                swipePage.anim.animValue = swipeOffset
                swipePage.anim.animRunning = false
                val pageAnimator = ValueAnimator.ofFloat(swipeOffset, float)
                swipePage.anim.pageAnimator = pageAnimator
                pageAnimator.duration = ((abs(float - swipePage.swipeOffset) / width) * 300.0f).toLong()
                swipePage.anim.pageAnimator?.addUpdateListener(swipePage.PageAnimUpdate())
                swipePage.anim.pageAnimator?.addListener(swipePage.anim.notifyAnimEndAnimListener())
                swipePage.anim.pageAnimator?.start()
                tabsState.pageSwipeState = direction
                tabsState.animPage = dialogsState.swipePage
                this.tabsState.pageSwipeForward = (pageSwipeForward) == true
            }
        }
        dialogsState.swipePage = null

    }
}

fun PageTabs.pageSwipeX(): kotlin.Float {
    with(wa) {
        dialogsState.swipePage?.let { swipePage ->
            return swipePage.pageX
        }
        tabsState.swipeFrame?.let { webNestFrame ->
            return webNestFrame.fakeX
        }
        return 0.0f

    }
}

fun PageTabs.isFrameIdle(): kotlin.Boolean {
    with(wa) {
        tabsState.currentFrame?.let { webNestFrame ->
            return !(!webNestFrame.inserting && webNestFrame.addAnim == null && webNestFrame.backAnim == null && tabsState.tabSwipeState == 0 && tabsState.pageSwipeState == 0)
        }
        return false

    }
}

fun PageTabs.isSwipeMoving(): kotlin.Boolean {
    with(wa) {
        val swipePage = dialogsState.swipePage
        if (swipePage == null) {
            val webNestFrame = tabsState.swipeFrame
            if (webNestFrame != null && webNestFrame.swipeOffset > 0.0f) {
                return true
            }
        } else if (swipePage.swipeOffset > 0.0f) {
            return true
        }
        return false

    }
}

fun PageTabs.tabSwipeX(): kotlin.Float {
    with(wa) {
        tabsState.swipeTabFrame?.let { webNestFrame ->
            return webNestFrame.tabX
        }
        this.tabsState.swipeNextTabFrame?.let { swipeNextTabFrame ->
            return swipeNextTabFrame.fakeX
        }
        return 0.0f

    }
}

fun PageTabs.animateTabSwipe(direction: Int, tabSwipeForward: kotlin.Boolean) {
    with(wa) {
        val shadeX: kotlin.Float
        val webNestFrame = tabsState.swipeTabFrame
        if (webNestFrame == null) {
            this.tabsState.swipeNextTabFrame?.let { swipeNextTabFrame ->
                if (swipeNextTabFrame.animateTabX(direction, tabSwipeForward)) {
                    tabsState.tabSwipeState = direction
                    tabsState.swipeNextFrame = this.tabsState.swipeNextTabFrame
                    tabsState.tabSwipeForward = tabSwipeForward
                }
                this.tabsState.swipeNextTabFrame = null
                val webCoord = this.webCoord
                if (webCoord != null) {
                    webCoord.clearCloseHint()
                    return
                }
                return
            }
            return
        }
        if (direction != 0 && webNestFrame.tabYAnim == null) {
            webNestFrame.cancelAddAnim()
            var width = webNestFrame.width
            if (width == 0) {
                width = (webNestFrame.parent as? View)?.width ?: 0
            }
            if (width != 0) {
                webNestFrame.shade.ensureShadePaints()
                if (direction == 1) {
                    if (webNestFrame.swipeReverse) {
                        shadeX = 0.0f
                        webNestFrame.pageX = 0.0f
                    } else {
                        shadeX = width.toFloat()
                        webNestFrame.pageX = shadeX
                    }
                    webNestFrame.shade.drawShade(shadeX, 1)
                }
                val startX =
                    (if ((direction == 3) == (tabSwipeForward != webNestFrame.swipeReverse)) 0 else width).toFloat()
                if ((webNestFrame.pageX).compareTo(startX) == 0) {
                    webNestFrame.animState = 0
                    webNestFrame.notifySwipeEnd(direction, tabSwipeForward)
                } else {
                    webNestFrame.animState = direction
                    webNestFrame.animStartX = startX
                    webNestFrame.swipeState = direction
                    webNestFrame.swipeForward = (tabSwipeForward) == true
                    val pageX = webNestFrame.pageX
                    webNestFrame.tabXAnimValue = pageX
                    webNestFrame.tabXAnimRunning = false
                    val tabYAnim = ValueAnimator.ofFloat(pageX, startX)
                    webNestFrame.tabYAnim = tabYAnim
                    tabYAnim.duration = ((abs(startX - webNestFrame.pageX) / width) * 300.0f).toLong()
                    webNestFrame.tabYAnim?.addUpdateListener(webNestFrame.PageSwipeUpdate())
                    webNestFrame.tabYAnim?.addListener(webNestFrame.tabYAnimListener())
                    webNestFrame.tabYAnim?.start()
                    tabsState.tabSwipeState = direction
                    tabsState.swipePrevFrame = tabsState.swipeTabFrame
                    tabsState.tabSwipeForward = (tabSwipeForward) == true
                }
            }
        }
        tabsState.swipeTabFrame = null
        this.webCoord?.clearCloseHint()

    }
}

/**
 * End of a tab hand-over: hide every other page frame that is still VISIBLE in the container (INVISIBLE ones are
 * left as they are). The loop in [finishTabFrameAnim] only covers the
 * tabs within 4 of the current index ([currentTabIndex]); when a second add starts before the first hand-over is done, the frame
 * that was on screen can sit outside that range (or no longer be in the tab list at that index) and stayed visible on top
 * of the new tab, taking its touches. Same handling as the loop: pause its pages, hide it, let it save its state.
 */
fun PageTabs.hideStrayFrames(current: WebNestFrame) {
    with(wa) {
        // Only once the new frame shows, so the screen never goes blank in between.
        if (current.visibility != View.VISIBLE) return
        val parent = current.parent as? android.view.ViewGroup ?: return
        var hidden = 0
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index) as? WebNestFrame ?: continue
            if (child === current || child.visibility != View.VISIBLE) continue
            // the current split's other half shows next to it
            if (child.splitSide && tabItemAt(currentTabIndex)?.splitTab?.webFrame === child) continue
            try {
                child.trimAfter(true)
                child.visibility = View.GONE
                child.refreshPage()
                hidden++
            } catch (e: Exception) {
                AppLog.skipped("PageTabs.hideStrayFrames", e)
            }
        }
        if (hidden != 0) TabFrameLog.step(this, "finishTabFrameAnim hid $hidden stray frame(s)", current)

    }
}

fun PageTabs.finishTabFrameAnim() {
    with(wa) {
        val currentFrame = tabsState.currentFrame ?: return
        if (currentFrame.touchBlocked || currentFrame.addAnim != null) {
            TabFrameLog.step(this, "finishTabFrameAnim still animating", currentFrame)
            currentFrame.startAddAnim()
            return
        }
        TabFrameLog.step(this, "finishTabFrameAnim", currentFrame, "addTabAnim=${this.tabsState.addTabAnim} currentTabIndex=${this.currentTabIndex}")
        val nextPageAnim = this.tabsState.nextPageAnim
        val addTabAnim = this.tabsState.addTabAnim
        val animFromStartPage = this.tabsState.animFromStartPage
        this.tabsState.nextPageAnim = false
        this.tabsState.addTabAnim = false
        this.tabsState.animFromStartPage = false
        if (ZtwoSettings.addPage.value) {
            currentFrame.trimBefore()
        }
        val tabItems = tabsState.tabItems
        var size = if (tabItems != null) tabItems.size else 0
        if (tabItems != null && size != 0) {
            val currentTabIndex = this.currentTabIndex
            var index = currentTabIndex - 4
            val windowEnd = currentTabIndex + 4
            if (index < 0) {
                index = 0
            }
            if (windowEnd <= size) {
                size = windowEnd
            }
            val prevIndex = currentTabIndex - 1
            val nextIndex = currentTabIndex + 1
            while (index < size) {
                try {
                    val tab: WebTabItem? = if (index != this.currentTabIndex) (tabItems[index]) else null
                    val webNestFrame: WebNestFrame? = if (index != this.currentTabIndex && tab != null) tab.webFrame else null
                    if (index != this.currentTabIndex && tab != null && webNestFrame != null) {
                        val visibility = webNestFrame.visibility != View.GONE
                        tab.webFrame?.trimAfter(visibility || index == prevIndex || index == nextIndex)
                        if (visibility) {
                            tab.webFrame?.setVisibility(View.GONE)
                        }
                        tab.webFrame?.refreshPage()
                    }
                } catch (e: Exception) {
                    AppLog.skipped("PageTabs.finishTabFrameAnim", e)
                }
                // Outside the try: a failing tab used to skip the increment and loop forever.
                index++
            }
        }
        hideStrayFrames(currentFrame)
        tabsState.currentFrame?.setDarkMode(onStartPage)
        if (nextPageAnim) {
            tabsState.currentFrame?.postBlankTime()
        }
        if (addTabAnim) {
            trimOldTabs()
        }
        if (!animFromStartPage) return
        val webCoord = this.webCoord ?: return
        webCoord.post { applyPageColors(this) }

    }
}

fun PageTabs.previewPrevTab() {
    with(wa) {
        // Close tab (menu, action, a page's window.close): offers Undo, whatever an earlier Back left in the flag
        tabsState.noTabUndo = false
        val tabs: ArrayList<WebTabItem?>? = tabsState.tabItems
        if (currentPage == null || tabsState.swipeTabFrame != null || tabsState.swipeNextTabFrame != null || tabs == null || tabs.isEmpty()) return
        val coord = webCoord ?: return
        coord.post(this.pageTabs.previewPrevTabTask())

    }
}

fun PageTabs.finishTabSwipe(direction: Int) {
    with(wa) {
        settleTabSwipe(direction)
        if (isSwipeMoving() && direction == 0) {
            tabsState.currentFrame?.let { webNestFrame ->
                webNestFrame.trimBefore()
                tabsState.currentFrame?.resetFakeX()
            }
            currentPage?.resetSwipeShade()
        }

    }
}
