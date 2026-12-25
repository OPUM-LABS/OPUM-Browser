package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.core.view.isVisible
import android.animation.Animator
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabState.Companion.saveState
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.WebData.destroyWebView
import ch.opumlabs.opumbrowser.main.AppIntents.restartActivity
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.WebNestView
import android.widget.FrameLayout
import android.animation.ValueAnimator
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.main.MainWebDestroy
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.os.Looper
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.web.WebNestFrame.WebFrameListener
import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.view.View
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import kotlin.math.abs
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.ColorUtil

class WebNestFrame(context: Context) : FrameLayout(context) {
    /** The picture of this tab shown while its page loads again, and the drawable showing it ([ReloadCover]). */
    var coverShot: ReloadCover.Shot? = null
    var coverDrawable: android.graphics.drawable.Drawable? = null
    /** The picture while it fades out, over the page that has loaded. */
    var coverFading: android.graphics.drawable.Drawable? = null

    /** Forgets the picture ([ReloadCover] keeps only the last few). */
    fun dropCover() {
        ReloadCover.hide(this, false)
        coverShot = null
    }

    var swipeOffset: Float = 0f
    var animState: Int = 0
    var tabYAnim: ValueAnimator? = null
    var backShadeX: Float = 0f
    var backAnim: ValueAnimator? = null
    var keepVisible: Boolean = false
    var drawingPages: Boolean = false
    /** Swipe shade and backdrop. */
    val shade = FrameShade(this)
    var darkBars: Boolean = false
        private set
    var backColorState: Int = 0
    var addPageState: Boolean
    var webDestroy: MainWebDestroy? = null
    var visibilityChanged: Boolean = false
    var addAnimValue: Float = 0f
    var addAnimRunning: Boolean = false
    var addAnimEnd: Runnable?
    var alive: Boolean = true
    var tabXState: Int = 0
    var uiHandler: Handler?
    var tabXForward: Boolean = false
    var swipeReverse: Boolean
    var fakeAnimValue: Float = 0f
    var frameListener: WebFrameListener? = null
    var fakeAnimRunning: Boolean = false
    var tabUid: Long = 0
        private set
    /** This frame is the other half of the current split tab (WebNestLayout.split): its page runs, the bars ignore it. */
    var splitSide: Boolean = false
    /**
     * The frame of the other half while this frame's tab is a split (set by PageSplit.layoutSplit, on the list half's
     * frame only): destroying this frame (the tab closed for good) destroys it too.
     */
    var splitPartner: WebNestFrame? = null
    var fakeAnimEnd: Runnable?
    var visibleOnce: Boolean = false
    var swipeState: Int = 0
    private var detached: Boolean = false
    var swipeForward: Boolean = false
    var destroyNotified: Boolean = false
    var tabXAnimValue: Float = 0f
    var backItem: WebTabItem? = null
    var tabXAnimRunning: Boolean = false
    var blankTimes: MutableList<Long>? = null
    var tabXAnimEnd: Runnable?
    var pageItems: MutableList<PageItem?>? = null
    var tabYState: Int = 0
    var currentPageIndex: Int = 0
    var tabYAnimValue: Float = 0f
    var addNeeded: Boolean = false
    var tabYAnimRunning: Boolean = false
    var addPending: Boolean = false
    var tabYAnimEnd: Runnable?
    var addHidden: Boolean = false
    var backAnimValue: Int = 0
    var inserting: Boolean = false
    var backAnimRunning: Boolean = false
    var touchBlocked: Boolean = false
    var backAnimEnd: Runnable?
    var addAnim: ValueAnimator? = null
    var animFromUser: Boolean = false
    var fakeX: Float = 0f
    var tabAnimStart: Float = 0f
    var tabXAnim: ValueAnimator? = null
    var pageX: Float = 0f
    var pageY: Float = 0f
    var animStartX: Float = 0f
    var animStartY: Float = 0f

    private fun pausePageTask(view: WebNestView) {
        view.onPause()
    }

    internal inner class AddAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (addAnim == null) {
                setTranslationX(0.0f)
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Float)
            if (addAnim != null) {
                addAnimValue = animatedValue
                if (isDrawingPages() || addAnimRunning) {
                    return
                }
                addAnimRunning = true
                MainApp.postToMain(context, addAnimEnd)
            }
        }
    }

    private fun notifySwipeEndAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (addAnim == null) {
                    return
                }
                addAnim = null
                setTranslationX(0.0f)
                notifySwipeEnd(1, false)
            }

            override fun onAnimationEnd(animator: Animator) {
                if (addAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { addAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun showFrameNow() {
        showFrame()
        val addAnim = this.addAnim
        if (addAnim != null) {
            addAnim.start()
        } else {
            setTranslationX(0.0f)
            notifySwipeEnd(1, false)
        }
    }

    private fun setValAnimAddNow() {
        addAnimRunning = false
        if (addAnim == null) {
            return
        }
        setValAnimAdd(addAnimValue)
    }

    private fun addAnimEnd() {
        if (addAnim == null) {
            return
        }
        addAnim = null
        setTranslationX(0.0f)
        notifySwipeEnd(1, false)
    }

    internal inner class TabXAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (tabXAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (tabXAnim != null) {
                    fakeAnimValue = animatedValue
                    if (isDrawingPages() || fakeAnimRunning) {
                        return
                    }
                    fakeAnimRunning = true
                    MainApp.postToMain(context, fakeAnimEnd)
                }
            }
        }
    }

    private fun notifyTabAnimEndAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (tabXAnim == null) {
                    return
                }
                tabXAnim = null
                animState = 0
                notifyTabAnimEnd(tabXState, tabXForward)
            }

            override fun onAnimationEnd(animator: Animator) {
                animState = 0
                if (tabXAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { tabXAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValAnimFakeNow() {
        fakeAnimRunning = false
        if (tabXAnim == null) {
            return
        }
        setValAnimFake(fakeAnimValue)
    }

    private fun tabXAnimEnd() {
        if (tabXAnim == null) {
            return
        }
        tabXAnim = null
        val tabAnimStart = this.tabAnimStart
        fakeX = tabAnimStart
        shade.drawShade(tabAnimStart, 0)
        invalidate()
        notifyTabAnimEnd(tabXState, tabXForward)
    }

    internal inner class PageSwipeUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (tabYAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (tabYAnim != null) {
                    tabXAnimValue = animatedValue
                    if (isDrawingPages() || tabXAnimRunning) {
                        return
                    }
                    tabXAnimRunning = true
                    MainApp.postToMain(context, tabXAnimEnd)
                }
            }
        }
    }

    fun forceRelayoutTask() {
        if (alive) {
            if (paddingBottom == 0) {
                setPadding(0, 0, 0, 1)
            } else {
                setPadding(0, 0, 0, 0)
            }
            visibilityChanged = false
        }
    }

    fun tabYAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (tabYAnim == null) {
                    return
                }
                tabYAnim = null
                animState = 0
                notifySwipeEnd(swipeState, swipeForward)
            }

            override fun onAnimationEnd(animator: Animator) {
                animState = 0
                if (tabYAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { pageSwipeEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun pageSwipeStep() {
        tabXAnimRunning = false
        if (tabYAnim == null) {
            return
        }
        setValAnimTabX(tabXAnimValue)
    }

    private fun pageSwipeEnd() {
        if (tabYAnim == null) {
            return
        }
        tabYAnim = null
        val animStartX = this.animStartX
        pageX = animStartX
        shade.drawShade(animStartX, 1)
        invalidate()
        notifySwipeEnd(swipeState, swipeForward)
    }

    internal inner class VerticalSwipeUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (tabYAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Float)
                if (tabYAnim != null) {
                    tabYAnimValue = animatedValue
                    if (isDrawingPages() || tabYAnimRunning) {
                        return
                    }
                    tabYAnimRunning = true
                    MainApp.postToMain(context, tabYAnimEnd)
                }
            }
        }
    }

    private fun verticalSwipeListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (tabYAnim == null) {
                    return
                }
                tabYAnim = null
                animState = 0
                notifySwipeEnd(tabYState, false)
            }

            override fun onAnimationEnd(animator: Animator) {
                animState = 0
                if (tabYAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { verticalSwipeEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValAnimTabYNow() {
        tabYAnimRunning = false
        if (tabYAnim == null) {
            return
        }
        setValAnimTabY(tabYAnimValue)
    }

    private fun verticalSwipeEnd() {
        if (tabYAnim == null) {
            return
        }
        tabYAnim = null
        val animStartY = this.animStartY
        pageY = animStartY
        shade.drawShade(animStartY, 2)
        invalidate()
        notifySwipeEnd(tabYState, false)
    }

    internal inner class BackAnimUpdate : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (backAnim != null) {
                val animatedValue = (valueAnimator.animatedValue as Int)
                if (backAnim != null) {
                    backAnimValue = animatedValue
                    if (isDrawingPages() || backAnimRunning) {
                        return
                    }
                    backAnimRunning = true
                    MainApp.postToMain(context, backAnimEnd)
                }
            }
        }
    }

    fun drawShadeAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (backAnim == null) {
                    return
                }
                backAnim = null
                backShadeX = 0.0f
                shade.drawShade(0.0f, 3)
            }

            override fun onAnimationEnd(animator: Animator) {
                if (backAnim == null) {
                    return
                }
                MainApp.postToMain(context, Runnable { backAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun setValAnimBackNow() {
        backAnimRunning = false
        if (backAnim == null) {
            return
        }
        setValAnimBack(backAnimValue)
    }

    private fun markBlankOldTask(blankTime: Long) {
        setBlankOld(blankTime)
    }

    private fun backAnimEnd() {
        if (backAnim == null) {
            return
        }
        backAnim = null
        backShadeX = 0.0f
        shade.drawShade(0.0f, 3)
        invalidate()
    }



    private fun collectDroppedPagesTask(pageIndex: Int) {
        try {
            val currentPageIndex = pageIndex + 1
            var urls = pageUrlsFrom(currentPageIndex)
            val saved = saveState()
            if (urls == null) {
                urls = saved
            } else if (saved != null) {
                urls.addAll(saved)
            }
            setDelList(urls)
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.collectDroppedPagesTask", e)
        }
        inserting = false
    }

    private fun setDetachedTask(items: MutableList<PageItem?>?) {
        if (items == null) {
            return
        }
        try {
            var detached: ArrayList<WebView?>? = null
            for (pageItem in items) {
                val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
                if (pageItem != null && page != null) {
                    page.setDetached(true)
                    if (detached == null) {
                        detached = ArrayList()
                    }
                    detached.add(page)
                }
            }
            setDelList(detached)
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.setDetachedTask", e)
        }
    }

    private fun frameAnimEndTask(byteValueParam: Int, forward: Boolean): Runnable {
        val byteValue: Int
        byteValue = byteValueParam
    
        return Runnable {
            frameListener?.onFrameAnimEnd(byteValue, forward, animFromUser)
        }
    }

    private fun notifyFrameAnimTask(byteValueParam: Int, forward: Boolean): Runnable {
        val byteValue: Int
        byteValue = byteValueParam
    
        return Runnable {
            frameListener?.onFrameAnim(byteValue, forward)
        }
    }

    private fun restartActivityTask() {
        restartActivity(getContext(), null, false)
    }

    private fun pageItemAtNow() {
        val tabUid = this.tabUid
        val pageItem: PageItem? = if (tabUid > 0) pageItemAt(currentPageIndex) else null
        val page: WebNestView? = if (tabUid > 0 && pageItem != null) pageItem.webNestView else null
        if (tabUid > 0 && pageItem != null && page != null) {
            saveState(
                context, tabUid, page.validPageUrl, null,
                listToStr
            )
        }
        addHidden = false
    }

    class PageItem {
        var time: Long = 0
        var blankPending: Boolean = false
        var blankId: Long = 0
        var pageUrl: String? = null
        var url: String? = null
        /** The page's title while it is released, for the tab's history (web/TabTrail.kt). */
        var title: String? = null
        var deskMode: Boolean = false
        var themeColor: Int = 0
        var themeLight: Int = 0
        /** Where the page was scrolled when it was released; it scrolls back there when it loads again (2026-11-21). */
        var scrollX: Int = 0
        var scrollY: Int = 0
        var webNestView: WebNestView? = null
    }

    interface WebFrameListener {
        fun onFrameAnim(direction: Int, forward: Boolean)

        fun onWebRemoved(webNestView: WebNestView?, pageIndex: Int)

        fun onFrameClosed(reason: Int, toPrevious: Boolean)

        fun onFrameShown()

        fun onFrameAnimEnd(direction: Int, forward: Boolean, fromUser: Boolean)
    }

    init {
        this.addAnimEnd = Runnable { setValAnimAddNow() }
        this.fakeAnimEnd = Runnable { setValAnimFakeNow() }
        this.tabXAnimEnd = Runnable { pageSwipeStep() }
        this.tabYAnimEnd = Runnable { setValAnimTabYNow() }
        this.backAnimEnd = Runnable { setValAnimBackNow() }
        this.uiHandler = Handler(Looper.getMainLooper())
        this.swipeReverse = isRtl(context)
        this.addPageState = ZtwoSettings.addPage.value
    }

    private val backColor: Int
        get() {
            if (ColorUtil.isDarkBars(this.darkBars)) {
                return 16777216
            }
            return if (AppState.darkWeb) 0xFF000000.toInt() else -1
        }

    private val blankTime: Long
        get() {
            if (ZtwoSettings.pageMemory.value < 3) return 0L
            val list = this.pageItems ?: return 0L
            if (list.size <= ZtwoSettings.pageMemory.value) return 0L
            try {
                val times = this.blankTimes
                if (!times.isNullOrEmpty()) {
                    return times[0]
                }
            } catch (e: Exception) {
                AppLog.skipped("WebNestFrame.onFrameAnimEnd", e)
            }
            return 0L
        }


    fun setBlankOld(time: Long) {
        if (time == 0L) return
        val list = pageItems ?: return
        try {
            val currentPageIndex = this.currentPageIndex
            val keepFrom = currentPageIndex - 2
            val keepTo = currentPageIndex + 2
            val size = list.size
            var webViews: MutableList<WebView?>? = null
            for (index in 0..<size) {
                val pageItem: PageItem? = if ((index <= keepFrom || index >= keepTo)) (list[index]) else null
                val page: WebNestView? = if ((index <= keepFrom || index >= keepTo) && pageItem != null && pageItem.time < time) pageItem.webNestView else null
                if ((index <= keepFrom || index >= keepTo) && pageItem != null && pageItem.time < time && page != null) {
                    savePageItem(pageItem, page)
                    page.setDetached(true)
                    if (webViews == null) {
                        webViews = ArrayList<WebView?>()
                    }
                    webViews.add(page)
                }
            }
            setDelList(webViews)
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.setBlankOld", e)
        }
    }

    /**
     * Memory pressure (web/WebViewActivityMemory): releases the pages more than one step behind or ahead of the shown
     * one (the address is kept, the page loads again when opened); returns how many were released.
     */
    fun releaseFarPages(): Int {
        val list = pageItems ?: return 0
        val current = currentPageIndex
        var views: MutableList<WebView?>? = null
        try {
            for (index in list.indices) {
                if (index >= current - 1 && index <= current + 1) continue
                val item = list[index] ?: continue
                val view = item.webNestView ?: continue
                savePageItem(item, view)
                view.setDetached(true)
                (views ?: ArrayList<WebView?>().also { views = it }).add(view)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.releaseFarPages", e)
        }
        setDelList(views)
        return views?.size ?: 0
    }

    private fun setBlankTime(newSize: Int) {
        val pageItem = pageItemAt(newSize)
        if (pageItem == null) {
            blankTimes = null
            return
        }
        try {
            if (ZtwoSettings.pageMemory.value < 3) {
                pageItem.time = System.currentTimeMillis()
                blankTimes = null
                return
            }
            val list = blankTimes
            if (list == null) {
                blankTimes = ArrayList()
            } else {
                val time = pageItem.time
                if (time != 0L) {
                    list.remove(time)
                }
            }
            val now = System.currentTimeMillis()
            pageItem.time = now
            blankTimes?.add(now)
            val limit = min(ZtwoSettings.pageMemory.value, pageItems?.size ?: 0)
            val size = blankTimes?.size ?: 0
            if (size > limit) {
                blankTimes = blankTimes?.subList(size - limit, size)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.setBlankTime", e)
        }
    }

    fun setDelList(list: MutableList<WebView?>?) {
        if (list.isNullOrEmpty()) {
            return
        }
        var mainWebDestroy = webDestroy
        if (mainWebDestroy == null) {
            mainWebDestroy = MainApp.webDestroy(getContext())
            webDestroy = mainWebDestroy
        }
        mainWebDestroy?.addAll(list)
    }

    private fun setDelView(webView: WebView?) {
        if (webView != null) {
            var mainWebDestroy = webDestroy
            if (mainWebDestroy == null) {
                mainWebDestroy = MainApp.webDestroy(getContext())
                webDestroy = mainWebDestroy
            }
            mainWebDestroy?.add(webView)
        }
    }

    fun setDetached(detached: Boolean) {
        if (this.detached != detached) {
            this.detached = detached
            val list = pageItems
            if (list.isNullOrEmpty()) {
                return
            }
            for (pageItem in list) {
                val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
                if (pageItem != null && page != null) {
                    page.setDetached(detached)
                }
            }
        }
    }

    fun setValAnimAdd(addAnimValue: Float) {
        if (isDrawingPages()) {
            return
        }
        setTranslationX(addAnimValue)
    }

    fun setValAnimBack(backAnimValue: Int) {
        val dp48Px = MainApp.dp48
        val fade = (if (backAnimValue < dp48Px) -backAnimValue else -((dp48Px shl 1) - backAnimValue)).toFloat()
        backShadeX = fade
        shade.drawShade(fade, 3)
        if (isDrawingPages()) {
            return
        }
        invalidate()
    }

    fun setValAnimFake(fakeX: Float) {
        this.fakeX = fakeX
        shade.drawShade(fakeX, 0)
        if (isDrawingPages()) {
            return
        }
        invalidate()
    }

    fun setValAnimTabX(pageX: Float) {
        this.pageX = pageX
        shade.drawShade(pageX, 1)
        if (isDrawingPages()) {
            return
        }
        invalidate()
    }

    fun setValAnimTabY(pageY: Float) {
        this.pageY = pageY
        shade.drawShade(pageY, 2)
        if (isDrawingPages()) {
            return
        }
        invalidate()
    }


    fun releasePage(pageItem: PageItem?, webNestView: WebNestView?, keepCurrent: Boolean) {
        if (pageItem == null) {
            return
        }
        val page: WebNestView? = if (keepCurrent) pageItem.webNestView else null
        if (keepCurrent && page != null && (webNestView == null || webNestView != page)) {
            page.setDetached(true)
            setDelView(page)
        }
        pageItem.blankPending = false
        pageItem.blankId = 0L
        pageItem.pageUrl = null
        pageItem.url = null
        pageItem.deskMode = false
        pageItem.themeColor = 0
        pageItem.themeLight = 0
        pageItem.scrollX = 0
        pageItem.scrollY = 0
        pageItem.webNestView = webNestView
    }

    fun resetOffsets() {
        shade.clearBackdrop()
        if (java.lang.Float.compare(fakeX, 0.0f) == 0 && java.lang.Float.compare(
                pageX,
                0.0f
            ) == 0 && java.lang.Float.compare(pageY, 0.0f) == 0 && java.lang.Float.compare(
                backShadeX,
                0.0f
            ) == 0
        ) {
            return
        }
        fakeX = 0.0f
        pageX = 0.0f
        pageY = 0.0f
        backShadeX = 0.0f
        shade.shadeAlpha = 0
        invalidate()
    }

    fun setDarkBars(darkBars: Boolean) {
        this.darkBars = darkBars
        backColorState = backColor
    }

    fun isDrawingPages(): Boolean {
        if (drawingPages) {
            return true
        }
        val list: MutableList<PageItem?>? = pageItems
        if (list.isNullOrEmpty()) {
            return false
        }
        for (pageItem in list) {
            val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
            if (pageItem != null && page != null && (page.inOnDraw || page.inDispatchDraw)) {
                return true
            }
        }
        return false
    }

    fun saveState(): ArrayList<WebView?>? {
        val list: MutableList<PageItem?>? = if (ZtwoSettings.pageMemory.value >= 3) pageItems else null
        if (ZtwoSettings.pageMemory.value >= 3 && list != null) {
            try {
                val size = list.size
                if (size > 100) {
                    var index = currentPageIndex - 50
                    if (index < 0) {
                        index = 0
                    }
                    var key = index + 99
                    if (key >= size) {
                        key = size - 1
                        index = size - 100
                    }
                    val firstAfter = key + 1
                    var webViews: ArrayList<WebView?>? = null
                    if (index > 0) {
                        for (i in 0..<index) {
                            val pageItem = list[i]
                            val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
                            if (pageItem != null && page != null) {
                                page.setDetached(true)
                                if (webViews == null) {
                                    webViews = ArrayList<WebView?>()
                                }
                                webViews.add(page)
                            }
                        }
                    }
                    if (firstAfter < size) {
                        for (i in firstAfter..<size) {
                            val item = list[i]
                            val page: WebNestView? = if (item != null) item.webNestView else null
                            if (item != null && page != null) {
                                page.setDetached(true)
                                if (webViews == null) {
                                    webViews = ArrayList<WebView?>()
                                }
                                webViews.add(page)
                            }
                        }
                    }
                    pageItems = list.subList(index, firstAfter)
                    currentPageIndex -= index
                    addPending = addNeeded
                    return webViews
                }
            } catch (e: Exception) {
                AppLog.skipped("WebNestFrame.saveState", e)
            }
        }
        return null
    }


    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(context, runnable)
    }

    fun startAddAnim() {
        if (this.addAnim == null) {
            var width = getWidth()
            if (width == 0) {
                getParent()?.let { parent ->
                    width = (parent as View).width
                }
                if (width == 0) {
                    showFrame()
                    setTranslationX(0.0f)
                    notifySwipeEnd(1, false)
                    return
                }
            }
            if (swipeReverse) {
                width = -width
            }
            val startX = width.toFloat()
            addAnimValue = startX
            addAnimRunning = false
            val addAnim = ValueAnimator.ofFloat(startX, 0.0f)
            this.addAnim = addAnim
            addAnim.duration = 300L
            this.addAnim?.addUpdateListener(AddAnimUpdate())
            this.addAnim?.addListener(notifySwipeEndAnimListener())
            setTranslationX(startX)
            val handler = uiHandler ?: return
            handler.post { showFrameNow() }
        }
    }

    fun showFrame() {
        touchBlocked = false
        if (getVisibility() == View.INVISIBLE) {
            keepVisible = true
            super.setVisibility(View.VISIBLE)
        }
    }

    fun removePagesOfTab(olderThan: Long, keepCurrent: Boolean) {
        if (olderThan == 0L) return
        val list = pageItems ?: return
        try {
            val size = list.size
            var webViews: MutableList<WebView?>? = null
            for (index in 0..<size) {
                val pageItem: PageItem? = if ((!keepCurrent || index != currentPageIndex)) (list[index]) else null
                val page: WebNestView? = if ((!keepCurrent || index != currentPageIndex) && pageItem != null && pageItem.time < olderThan) pageItem.webNestView else null
                if ((!keepCurrent || index != currentPageIndex) && pageItem != null && pageItem.time < olderThan && page != null) {
                    savePageItem(pageItem, page)
                    page.setDetached(true)
                    if (webViews == null) {
                        webViews = ArrayList<WebView?>()
                    }
                    webViews.add(page)
                }
            }
            setDelList(webViews)
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.removePagesOfTab", e)
        }
    }

    fun animateTabY(target: Int): Boolean {
        if ((target == 2 || target == 3) && this.tabYAnim == null) {
            cancelAddAnim()
            var height = getHeight()
            if (height == 0) {
                height = (getParent() as? View)?.height ?: 0
            }
            if (height != 0) {
                shade.ensureShadePaints()
                val targetY = (if (target == 3) 0 else height).toFloat()
                if (java.lang.Float.compare(this.pageY, targetY) == 0) {
                    animState = 0
                    notifySwipeEnd(target, false)
                    return false
                }
                animState = target
                animStartY = targetY
                tabYState = target
                val pageY = this.pageY
                tabYAnimValue = pageY
                tabYAnimRunning = false
                val tabYAnim = ValueAnimator.ofFloat(pageY, targetY)
                this.tabYAnim = tabYAnim
                tabYAnim.duration = ((abs(targetY - this.pageY) / height) * 300.0f).toLong()
                this.tabYAnim?.addUpdateListener(VerticalSwipeUpdate())
                this.tabYAnim?.addListener(verticalSwipeListener())
                this.tabYAnim?.start()
                return true
            }
        }
        return false
    }

    fun animateTabX(target: Int, forward: Boolean): Boolean {
        val startX: Float
        if (target != 0 && this.tabXAnim == null) {
            cancelAddAnim()
            var width = getWidth()
            if (width == 0) {
                width = (getParent() as? View)?.width ?: 0
            }
            if (width != 0) {
                shade.ensureShadePaints()
                val swipeReverse = this.swipeReverse
                if (target == 1) {
                    if (swipeReverse) {
                        startX = 0.0f
                        this.fakeX = 0.0f
                    } else {
                        startX = width.toFloat()
                        this.fakeX = startX
                    }
                    shade.drawShade(startX, 0)
                }
                val targetX =
                    (if ((target == 3) == (forward != swipeReverse)) 0 else width).toFloat()
                if (java.lang.Float.compare(this.fakeX, targetX) == 0) {
                    animState = 0
                    notifyTabAnimEnd(target, forward)
                    return false
                }
                animState = target
                tabAnimStart = targetX
                tabXState = target
                tabXForward = forward
                val fakeX = this.fakeX
                fakeAnimValue = fakeX
                fakeAnimRunning = false
                val tabXAnim = ValueAnimator.ofFloat(fakeX, targetX)
                this.tabXAnim = tabXAnim
                tabXAnim.duration = ((abs(targetX - this.fakeX) / width) * 300.0f).toLong()
                this.tabXAnim?.addUpdateListener(TabXAnimUpdate())
                this.tabXAnim?.addListener(notifyTabAnimEndAnimListener())
                this.tabXAnim?.start()
                return true
            }
        }
        return false
    }

    fun setSwipeOffset(pageX: Float, animFromUser: Boolean) {
        var pageX = pageX
        val shaded: Boolean
        this.animFromUser = animFromUser
        if (keepVisible) {
            shaded = false
        } else {
            shaded = true
            keepVisible = true
        }
        if (swipeReverse) {
            if (pageX <= 0.0f) {
                pageX = 0.1f
            } else if (pageX >= getWidth()) {
                pageX = getWidth() - 0.1f
            }
        }
        if (java.lang.Float.compare(fakeX, pageX) == 0) {
            if (shaded && ColorUtil.isDarkBars(darkBars)) {
                invalidate()
                return
            }
            return
        }
        fakeX = pageX
        shade.ensureShadePaints()
        shade.drawShade(fakeX, 0)
        invalidate()
    }

    fun onPageDestroyed(webNestView: WebNestView?, swiped: Boolean) {
        if (swiped) {
            destroyWebView(webNestView, false)
            val webFrameListener = frameListener
            if (webFrameListener != null) {
                webFrameListener.onFrameShown()
            } else if (!destroyNotified) {
                destroyNotified = true
                runInBackground { restartActivityTask() }
            }
            return
        }
        val list: MutableList<PageItem?>? = pageItems
        var pageItem: PageItem? = null
        if (!list.isNullOrEmpty()) {
            for (entry in list) {
                val page: WebNestView? = if (entry != null) entry.webNestView else null
                if (entry != null && page != null && page == webNestView) {
                    pageItem = entry
                    break
                }
            }
        }
        savePageItem(pageItem, webNestView)
        val childIndex = indexOfChild(webNestView)
        destroyWebView(webNestView, false)
        frameListener?.onWebRemoved(webNestView, childIndex)
    }


    fun restorePage(webNestView: WebNestView?, pageItems: ArrayList<PageItem?>) {
        if (pageItems.isEmpty()) return
        val pageItemX = pageItemAt(currentPageIndex) ?: return
        if ((webNestView != pageItemX.webNestView)) return
        for (size in pageItems.size - 1 downTo -1 + 1) {
            val pageItem = pageItems[size]
            if (pageItem != null && "sb_curr_page" == pageItem.url) {
                releasePage(pageItem, webNestView, true)
                this.pageItems = pageItems
                currentPageIndex = size
                addNeeded = true
                setBlankTime(size)
                return
            }
        }
    }

    public override fun dispatchDraw(canvas: Canvas) {
        val shadePaint = shade.shadePaint
        val edgePaint = shade.edgePaint
        if (!alive || detached) {
            return
        }
        // the page loads again under the picture of how it looked ([ReloadCover]); it shows once it has loaded
        (coverDrawable ?: coverFading)?.let { cover ->
            // while it fades out, the page shows through
            if (coverDrawable == null) super.dispatchDraw(canvas)
            cover.draw(canvas)
            return
        }
        drawingPages = true
        if (shadePaint == null || edgePaint == null) {
            val backColorState = this.backColorState
            if (backColorState != 0) {
                canvas.drawColor(backColorState)
            }
            if (keepVisible) {
                shade.drawBackdrop(canvas)
            } else {
                shade.clearBackdrop()
            }
            super.dispatchDraw(canvas)
            drawingPages = false
            return
        }
        val fakeX = this.fakeX
        val swipeReverse = this.swipeReverse
        if (fakeX > 0.0f) {
            val stateColor = this.backColorState
            if (stateColor != 0) {
                canvas.drawColor(stateColor)
            }
            super.dispatchDraw(canvas)
            if (shade.shadeAlpha == 0) {
                drawingPages = false
                return
            }
            val width = getWidth()
            if (width != 0) {
                val right = width.toFloat()
                if (this.fakeX < right) {
                    val height = getHeight()
                    val edgeX = this.fakeX
                    val paint = edgePaint
                    if (swipeReverse) {
                        val bottom = height.toFloat()
                        canvas.drawRect(edgeX, 0.0f, right, bottom, paint)
                        if (shade.shadeColor != 0) {
                            canvas.drawRect(0.0f, 0.0f, this.fakeX, bottom, shadePaint)
                        }
                    } else {
                        val fullBottom = height.toFloat()
                        canvas.drawRect(0.0f, 0.0f, edgeX, fullBottom, paint)
                        if (shade.shadeColor != 0) {
                            canvas.drawRect(this.fakeX, 0.0f, right, fullBottom, shadePaint)
                        }
                    }
                    shade.drawBackdrop(canvas)
                    drawingPages = false
                    return
                }
            }
            drawingPages = false
            return
        }
        if (this.pageX > 0.0f) {
            if (animState == 1) {
                val stateColor = this.backColorState
                if (stateColor != 0) {
                    canvas.drawColor(stateColor)
                }
                super.dispatchDraw(canvas)
                if (shade.shadeAlpha == 0) {
                    drawingPages = false
                    return
                }
                val pageWidth = getWidth()
                if (pageWidth != 0) {
                    val pageRight = pageWidth.toFloat()
                    if (this.pageX < pageRight) {
                        val pageHeight = getHeight()
                        val pageX = this.pageX
                        if (swipeReverse) {
                            val pageBottom = pageHeight.toFloat()
                            canvas.drawRect(pageX, 0.0f, pageRight, pageBottom, edgePaint)
                            if (shade.shadeColor != 0) {
                                canvas.drawRect(0.0f, 0.0f, this.pageX, pageBottom, shadePaint)
                            }
                        } else {
                            val pageBottom = pageHeight.toFloat()
                            canvas.drawRect(0.0f, 0.0f, pageX, pageBottom, edgePaint)
                            if (shade.shadeColor != 0) {
                                canvas.drawRect(this.pageX, 0.0f, pageRight, pageBottom, shadePaint)
                            }
                        }
                        shade.drawBackdrop(canvas)
                        drawingPages = false
                        return
                    }
                }
                drawingPages = false
                return
            }
            if (shade.shadeAlpha == 0) {
                drawingPages = false
                return
            }
            val pageWidth = getWidth()
            if (pageWidth != 0) {
                val pageRight = pageWidth.toFloat()
                if (this.pageX < pageRight) {
                    val pageHeight = getHeight()
                    val shadeColor = shade.shadeColor
                    if (swipeReverse) {
                        if (shadeColor != 0) {
                            canvas.drawRect(0.0f, 0.0f, this.pageX, pageHeight.toFloat(), shadePaint)
                        }
                        shade.drawBackdrop(canvas)
                        val dx = this.pageX - pageRight
                        canvas.translate(dx, 0.0f)
                        super.dispatchDraw(canvas)
                        canvas.translate(-dx, 0.0f)
                        canvas.drawRect(this.pageX, 0.0f, pageRight, pageHeight.toFloat(), edgePaint)
                    } else {
                        if (shadeColor != 0) {
                            canvas.drawRect(this.pageX, 0.0f, pageRight, pageHeight.toFloat(), shadePaint)
                        }
                        shade.drawBackdrop(canvas)
                        val shiftX = this.pageX
                        canvas.translate(shiftX, 0.0f)
                        super.dispatchDraw(canvas)
                        canvas.translate(-shiftX, 0.0f)
                        canvas.drawRect(0.0f, 0.0f, this.pageX, pageHeight.toFloat(), edgePaint)
                    }
                }
            }
            drawingPages = false
            return
        }
        if (this.pageY > 0.0f) {
            if (shade.shadeAlpha == 0) {
                drawingPages = false
                return
            }
            val frameHeight = getHeight()
            if (frameHeight != 0) {
                val frameBottom = frameHeight.toFloat()
                if (this.pageY < frameBottom) {
                    val frameWidth = getWidth()
                    if (shade.shadeColor != 0) {
                        canvas.drawRect(0.0f, this.pageY, frameWidth.toFloat(), frameBottom, shadePaint)
                    }
                    shade.drawBackdrop(canvas)
                    val pageY = this.pageY
                    canvas.translate(0.0f, pageY)
                    super.dispatchDraw(canvas)
                    canvas.translate(0.0f, -pageY)
                    canvas.drawRect(0.0f, 0.0f, frameWidth.toFloat(), this.pageY, edgePaint)
                    drawingPages = false
                    return
                }
            }
            drawingPages = false
            return
        }
        val backShadeX = this.backShadeX
        if (backShadeX <= 0.0f && backShadeX >= 0.0f) {
            val stateColor = this.backColorState
            if (stateColor != 0) {
                canvas.drawColor(stateColor)
            }
            if (keepVisible) {
                shade.drawBackdrop(canvas)
            } else {
                shade.clearBackdrop()
            }
            super.dispatchDraw(canvas)
            drawingPages = false
            return
        }
        if (shade.shadeAlpha == 0) {
            drawingPages = false
            return
        }
        val fadeWidth = getWidth()
        if (fadeWidth != 0) {
            val fade = this.backShadeX
            val fadeRight = fadeWidth.toFloat()
            if (fade < fadeRight && fade > (-fadeWidth)) {
                shade.drawBackdrop(canvas)
                var shift = this.backShadeX
                if (swipeReverse) {
                    shift = -shift
                }
                canvas.translate(shift, 0.0f)
                val fadeShade = shade.shadeColor
                if (fadeShade != 0) {
                    canvas.drawColor(fadeShade)
                }
                super.dispatchDraw(canvas)
                canvas.translate(-shift, 0.0f)
                if (shift > 0.0f) {
                    canvas.drawRect(0.0f, 0.0f, shift, getHeight().toFloat(), edgePaint)
                } else {
                    canvas.drawRect(shift + fadeRight, 0.0f, fadeRight, getHeight().toFloat(), edgePaint)
                }
                drawingPages = false
                return
            }
        }
        drawingPages = false
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        // a touch on the reload picture: show the real page at once
        if (coverDrawable != null && event?.actionMasked == MotionEvent.ACTION_DOWN) ReloadCover.hide(this, false)
        if (event == null) {
            return false
        }
        if (keepVisible && event.actionMasked == MotionEvent.ACTION_DOWN) {
            keepVisible = false
            shade.clearBackdrop()
            if (ColorUtil.isDarkBars(darkBars)) {
                invalidate()
            }
        }
        if (touchBlocked || addAnim != null || fakeX > 0.0f || pageX > 0.0f || pageY > 0.0f) {
            return true
        }
        val backShadeX = this.backShadeX
        if (backShadeX > 0.0f || backShadeX < 0.0f) {
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    override fun draw(canvas: Canvas) {
        if (!alive || detached) {
            return
        }
        super.draw(canvas)
    }

    val listToStr: String?
        get() {
            var validPageUrl: String?
            var entry: String?
            if (ZtwoSettings.addPage.value) {
                try {
                    val list = this.pageItems
                    val size = if (list != null) list.size else 0
                    val loadEnd = if (list != null && size != 0) min(
                            this.currentPageIndex + 3,
                            size
                        ) else 0
                    if (list != null && size != 0 && loadEnd > 0) {
                        var i = loadEnd - 10
                        var count = 0
                        if (i < 0) {
                            i = 0
                        }
                        var sb: StringBuilder? = null
                        var currentSeen = false
                        while (true) {
                            var seenNow = true
                            if (i >= loadEnd) {
                                break
                            }
                            (list[i])?.let { pageItem ->
                                val view = pageItem.webNestView
                                if (i == this.currentPageIndex) {
                                    entry = "sb_curr_page"
                                } else {
                                    if (view != null) {
                                        validPageUrl = view.validPageUrl
                                    } else {
                                        validPageUrl = if (pageItem.blankPending) pageItem.pageUrl else pageItem.url
                                    }
                                    val pageUrlText = validPageUrl
                                    seenNow = currentSeen
                                    entry = pageUrlText
                                }
                                if (!entry.isNullOrEmpty()) {
                                    if (sb == null) {
                                        sb = StringBuilder()
                                    } else {
                                        sb.append("!@!")
                                    }
                                    sb.append(entry)
                                    count++
                                }
                                currentSeen = seenNow
                            }
                            i++
                        }
                        if (sb != null && (count != 1 || !currentSeen)) {
                            return sb.toString()
                        }
                    }
                } catch (_: Exception) {
                }
            }
            return null
        }

    /**
     * The current page, made ready to show: attached when it is detached, or created again (under a picture of how it
     * looked) when it was released. Null when there is no page item at the current index.
     */
    fun ensureCurrentPage(): WebNestView? {
            val i = currentPageIndex
            val pageItemX = pageItemAt(i)
            var found: WebNestView? = null
            val view: WebNestView? = if (pageItemX != null) pageItemX.webNestView else null
            if (pageItemX != null && view != null) {
                if (view.parent == null) {
                    attachPage(view, childIndexFor(i))
                }
                found = view
            }
            if (found != null) return found
            // the page was released: it loads again, under the picture of how it looked
            // read before the page is created: creating it clears the saved address
            val coverUrl = if (pageItemX == null) null else if (pageItemX.blankPending) pageItemX.pageUrl else pageItemX.url
            val coverScroll = pageItemX?.scrollY ?: 0
            val created = createPageAt(i)
            if (created != null) ReloadCover.show(this, coverUrl, coverScroll)
            return created
    }

    var pageIndex: Int
        get() = this.currentPageIndex
        set(i) {
            if (this.currentPageIndex == i) {
                return
            }
            this.currentPageIndex = i
            this.addPending = this.addNeeded
            setBlankTime(i)
        }

    val pageValid: WebNestView?
        get() {
            val i = this.currentPageIndex
            val pageItemX = pageItemAt(i)
            if (pageItemX == null) return null
            val view = pageItemX.webNestView ?: return null
            if (view.parent == null) {
                attachPage(view, childIndexFor(i))
            }
            return view
        }

    var tabX: Float
        get() = this.pageX
        set(f) {
            var f = f
            val firstShow: Boolean
            if (this.keepVisible) {
                firstShow = false
            } else {
                this.keepVisible = true
                firstShow = true
            }
            if (this.swipeReverse) {
                if (f <= 0.0f) {
                    f = 0.1f
                } else if (f >= getWidth()) {
                    f = getWidth() - 0.1f
                }
            }
            if (java.lang.Float.compare(this.pageX, f) == 0) {
                if (firstShow && ColorUtil.isDarkBars(this.darkBars)) {
                    invalidate()
                    return
                }
                return
            }
            this.pageX = f
            shade.ensureShadePaints()
            shade.drawShade(this.pageX, 1)
            invalidate()
        }

    var tabY: Float
        get() = this.pageY
        set(f) {
            val firstShow: Boolean
            if (this.keepVisible) {
                firstShow = false
            } else {
                firstShow = true
                this.keepVisible = true
            }
            if (java.lang.Float.compare(this.pageY, f) == 0) {
                if (firstShow && ColorUtil.isDarkBars(this.darkBars)) {
                    invalidate()
                    return
                }
                return
            }
            this.pageY = f
            shade.ensureShadePaints()
            shade.drawShade(this.pageY, 2)
            invalidate()
        }

    fun attachPage(view: View?, pageFrameListenerValue: Int) {
        var pageFrameListenerValue = pageFrameListenerValue
        if (view != null) {
            try {
                detachFromParent(view)
                if (pageFrameListenerValue < 0) {
                    pageFrameListenerValue = 0
                } else if (pageFrameListenerValue > getChildCount()) {
                    pageFrameListenerValue = getChildCount()
                }
                addViewInLayout(view, pageFrameListenerValue, LayoutParams(MATCH_PARENT, MATCH_PARENT), true)
            } catch (e: Exception) {
                AppLog.skipped("WebNestFrame.attachPage", e)
            }
        }
    }

    fun addPage(webNestView: WebNestView?, currentPageIndex: Int, childIndex: Int) {
        if (webNestView == null || inserting) {
            return
        }
        inserting = true
        attachPage(webNestView, childIndex)
        var pageItems = this.pageItems
        if (pageItems == null) {
            pageItems = ArrayList()
        }
        var pageItem = pageItemAt(currentPageIndex)
        if (pageItem == null) {
            pageItem = PageItem()
            pageItems.add(pageItem)
        }
        releasePage(pageItem, webNestView, true)
        this.pageItems = pageItems
        this.currentPageIndex = currentPageIndex
        val size = pageItems.size
        if (size > 1) {
            addNeeded = true
        }
        addPending = addNeeded
        setBlankTime(this.currentPageIndex)
        if (size < 2) {
            inserting = false
            return
        }
        val handler = uiHandler
        if (handler == null) {
            inserting = false
        } else {
            handler.post { collectDroppedPagesTask(currentPageIndex) }
        }
    }

    fun cancelAddAnim() {
        this.addAnim?.let { addAnim ->
            addAnim.cancel()
            this.addAnim = null
            showFrame()
            setTranslationX(0.0f)
        }
        touchBlocked = false
    }

    fun cancelAnims() {
        cancelAddAnim()
        this.tabXAnim?.let { tabXAnim ->
            tabXAnim.cancel()
            this.tabXAnim = null
        }
        this.tabYAnim?.let { tabYAnim ->
            tabYAnim.cancel()
            this.tabYAnim = null
        }
        this.backAnim?.let { backAnim ->
            backAnim.cancel()
            this.backAnim = null
        }
        animState = 0
    }

    fun postBlankTime() {
        val blankTime = this.blankTime
        if (blankTime == 0L) return
        val handler = uiHandler ?: return
        handler.post { markBlankOldTask(blankTime) }
    }

    fun trimBefore() {
        val list = pageItems
        var size = if (list == null) 0 else list.size
        if (list == null || size == 0) {
            return
        }
        val currentPageIndex = this.currentPageIndex
        var index = currentPageIndex - 4
        val windowEnd = currentPageIndex + 4
        if (index < 0) {
            index = 0
        }
        if (windowEnd <= size) {
            size = windowEnd
        }
        val keepFrom = currentPageIndex - 1
        val keepTo = currentPageIndex + 1
        while (index < size) {
            val pageItem = list[index]
            val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
            if (pageItem != null && page != null) {
                if (index == this.currentPageIndex) {
                    if (page.visibility != View.VISIBLE) {
                        page.setVisibility(View.VISIBLE)
                    }
                    page.onResume()
                } else {
                    val visibility = page.visibility != View.GONE
                    if (!visibility && (index < keepFrom || index > keepTo)) {
                        page.stopIfLoading()
                    }
                    if (visibility) {
                        page.setVisibility(View.GONE)
                    }
                    page.onPause()
                }
            }
            index++
        }
    }

    fun trimAfter(visibility: Boolean) {
        val list = pageItems
        var size = if (list == null) 0 else list.size
        if (list == null || size == 0) {
            return
        }
        val currentPageIndex = this.currentPageIndex
        var index = currentPageIndex - 1
        val windowEnd = currentPageIndex + 2
        if (index < 0) {
            index = 0
        }
        if (windowEnd <= size) {
            size = windowEnd
        }
        while (index < size) {
            val pageItem: PageItem? = if ((!visibility || index != this.currentPageIndex)) (list[index]) else null
            val page: WebNestView? = if ((!visibility || index != this.currentPageIndex) && pageItem != null) pageItem.webNestView else null
            if ((!visibility || index != this.currentPageIndex) && pageItem != null && page != null) {
                page.stopIfLoading()
            }
            index++
        }
    }

    fun pageUrlsFrom(startIndex: Int): ArrayList<WebView?>? {
        var startIndex = startIndex
        val list = pageItems
        var webViews: ArrayList<WebView?>? = null
        val size = if (list == null) 0 else list.size
        if (list == null || size <= startIndex) {
            return null
        }
        pageItems = list.subList(0, startIndex)
        if (currentPageIndex >= startIndex) {
            currentPageIndex = startIndex - 1
        }
        addPending = addNeeded
        while (startIndex < size) {
            val pageItem = list[startIndex]
            val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
            if (pageItem != null && page != null) {
                page.setDetached(true)
                if (webViews == null) {
                    webViews = ArrayList<WebView?>()
                }
                webViews.add(page)
            }
            startIndex++
        }
        return webViews
    }

    public override fun onAttachedToWindow() {
        setDetached(false)
        super.onAttachedToWindow()
    }

    public override fun onDetachedFromWindow() {
        cancelAnims()
        setDetached(true)
        super.onDetachedFromWindow()
    }

    public override fun onDraw(canvas: Canvas) {
        if (!alive || detached) {
            return
        }
        super.onDraw(canvas)
    }


    fun notifySwipeEnd(direction: Int, swipeForward: Boolean) {
        if (frameListener == null) return
        val handler = uiHandler ?: return
        handler.post(notifyFrameAnimTask(direction, swipeForward))
    }

    fun notifyTabAnimEnd(reason: Int, tabXForward: Boolean) {
        val webFrameListener = frameListener ?: return
        if (animFromUser) {
            webFrameListener.onFrameClosed(reason, tabXForward)
        }
        val handler = uiHandler ?: return
        handler.post(frameAnimEndTask(reason, tabXForward))
    }

    fun destroyFrame(webNestView: WebNestView?): Boolean {
        var webNestView = webNestView
        splitPartner?.let { partner ->
            splitPartner = null
            if (partner !== this && partner.alive) partner.destroyFrame(null)
        }
        alive = false
        detachFromParent(this)
        val list: MutableList<PageItem?>? = pageItems
        clearHandler(uiHandler)
        uiHandler = null
        cancelAnims()
        shade.clearBackdrop()
        shade.shadePaint = null
        shade.edgePaint = null
        backItem = null
        pageItems = null
        blankTimes = null
        frameListener = null
        if (list.isNullOrEmpty()) {
            webDestroy = null
            return false
        }
        var found = false
        var webViews: MutableList<WebView?>? = null
        for (pageItem in list) {
            val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
            if (pageItem != null && page != null) {
                if (webNestView != null && webNestView == page) {
                    webNestView = null
                    found = true
                }
                releasePage(pageItem, null, false)
                page.setDetached(true)
                if (webViews == null) {
                    webViews = ArrayList<WebView?>()
                }
                webViews.add(page)
            }
        }
        setDelList(webViews)
        webDestroy = null
        return found
    }

    fun setAddNeed(touchBlocked: Boolean) {
        this.touchBlocked = touchBlocked
        if (touchBlocked) {
            super.setVisibility(View.INVISIBLE)
        }
    }

    fun setAddPage(addPageState: Boolean) {
        var index: Int = 0
        if (this.addPageState != addPageState) {
            this.addPageState = addPageState
            val list: MutableList<PageItem?>? = if (addPageState) null else this.pageItems
            val pageItem: PageItem? = if (addPageState || list == null || list.size < 2) null else pageItemAt((currentPageIndex.also {
                    index = it
                }))
            if (addPageState || list == null || list.size < 2 || pageItem == null) {
                return
            }
            val pageItems: ArrayList<PageItem?> = ArrayList()
            pageItems.add(pageItem)
            this.pageItems = pageItems
            currentPageIndex = 0
            addPending = addNeeded
            setBlankTime(0)
            list.removeAt(index)
            if (list.isEmpty()) {
                return
            }
            removeAllViewsInLayout()
            attachPage(pageItem.webNestView, 0)
            val handler = uiHandler ?: return
            handler.post { setDetachedTask(list) }
        }
    }

    fun setBlankView(blank: Boolean) {
        val list: MutableList<PageItem?>? = pageItems
        if (list.isNullOrEmpty()) {
            return
        }
        var webViews: MutableList<WebView?>? = null
        try {
            if (!blank) {
                if (getChildCount() != 0) {
                    for (pageItem in list) {
                        val page: WebNestView? = if (pageItem != null) pageItem.webNestView else null
                        if (pageItem != null && page != null) {
                            savePageItem(pageItem, page)
                            page.setDetached(true)
                            if (webViews == null) {
                                webViews = ArrayList<WebView?>()
                            }
                            webViews.add(page)
                        }
                    }
                    setDelList(webViews)
                    return
                }
                return
            }
            if (getChildCount() >= 2) {
                val size = list.size
                for (index in 0..<size) {
                    val pageItem: PageItem? = if (index != currentPageIndex) list[index] else null
                    val page: WebNestView? = if (index != currentPageIndex && pageItem != null) pageItem.webNestView else null
                    if (index != currentPageIndex && pageItem != null && page != null) {
                        savePageItem(pageItem, page)
                        page.setDetached(true)
                        if (webViews == null) {
                            webViews = ArrayList<WebView?>()
                        }
                        webViews.add(page)
                    }
                }
                setDelList(webViews)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.setBlankView", e)
        }
    }

    fun setDarkMode(darkBars: Boolean) {
        this.darkBars = darkBars
        val backColor = this.backColor
        if (backColorState == backColor) {
            return
        }
        backColorState = backColor
        invalidate()
    }

    fun setListener(webFrameListener: WebFrameListener?) {
        frameListener = webFrameListener
    }

    fun setTabUid(tabUid: Long) {
        this.tabUid = tabUid
    }

    fun setValid(alive: Boolean) {
        this.alive = alive
    }

    override fun setVisibility(visibility: Int) {
        if (visibility != View.VISIBLE && isVisible) {
            // the tab is left: keep how it looks, for when its page has to load again
            ReloadCover.hide(this, false)
            ReloadCover.take(this)
        }
        if (visibility != View.VISIBLE) {
            if (!visibleOnce) {
                visibleOnce = true
                if (addPending && !addHidden && alive && ZtwoSettings.addPage.value && tabUid > 0) {
                    addPending = false
                    addHidden = true
                    runInBackground(Runnable { pageItemAtNow() })
                }
            }
            shade.clearBackdrop()
        }
        val pageValid = this.pageValid
        if (pageValid != null && !pageValid.visibilityChanged && visibility == View.VISIBLE && getVisibility() != View.VISIBLE && !visibilityChanged) {
            visibilityChanged = true
            uiHandler?.post { forceRelayoutTask() }
        }
        super.setVisibility(visibility)
        if (pageValid == null) {
            return
        }
        if (visibility == View.VISIBLE && pageValid.visibility != View.VISIBLE) {
            pageValid.setVisibility(View.VISIBLE)
        }
    }

    fun refreshPage() {
        val pageValid = this.pageValid
        if (pageValid == null || !pageValid.alive || pageValid.lifeState == 2) return
        val handler = uiHandler ?: return
        handler.post { pausePageTask(pageValid) }
    }

    fun releaseFrame() {
        alive = false
        clearHandler(uiHandler)
        uiHandler = null
        cancelAnims()
        shade.clearBackdrop()
        shade.shadePaint = null
        shade.edgePaint = null
        backItem = null
        pageItems = null
        blankTimes = null
        frameListener = null
        webDestroy = null
    }

    fun syncAddPage(blank: Boolean) {
        val addPageState = this.addPageState
        val addPage = ZtwoSettings.addPage.value
        if (addPageState != addPage) {
            setAddPage(addPage)
        }
        val page = ensureCurrentPage() ?: return
        visibleOnce = false
        page.onResume()
    }

    fun createPageAt(pageIndex: Int): WebNestView? {
        val pageItem = pageItemAt(pageIndex) ?: return null
        var startUrl = if (pageItem.blankPending) pageItem.pageUrl else pageItem.url
        if (startUrl.isNullOrEmpty()) {
            startUrl = "about:blank"
        }
        try {
            val newPage = WebNestView(getContext())
            if (pageItem.blankPending) {
                val blankId = pageItem.blankId
                newPage.blank.blankPending = true
                newPage.blank.blankUrl = startUrl
            } else {
                newPage.setBlankPage(startUrl)
            }
            newPage.applyDeskMode(pageItem.deskMode)
            newPage.setBarColors(pageItem.themeColor, pageItem.themeLight)
            newPage.restoreScrollX = pageItem.scrollX
            newPage.restoreScrollY = pageItem.scrollY
            newPage.setScrollPos(ZoneSettings.scrollPos.value)
            newPage.setVisibility(View.GONE)
            newPage.ensureWebViewClient()
            attachPage(newPage, childIndexFor(pageIndex))
            releasePage(pageItem, newPage, true)
            return newPage
        } catch (_: Exception) {
            return null
        }
    }

    fun pageItemAt(currentPageIndex: Int): PageItem? {
        val list = pageItems
        if (currentPageIndex < 0 || list == null || currentPageIndex >= list.size) {
            return null
        }
        return list[currentPageIndex]
    }

    fun childIndexFor(pageIndex: Int): Int {
        if (pageIndex == currentPageIndex) {
            return getChildCount()
        }
        val pageValid = this.pageValid ?: return getChildCount()
        val childIndex = indexOfChild(pageValid)
        if (childIndex == -1) {
            return getChildCount()
        }
        return if (pageIndex > currentPageIndex) childIndex + 1 else childIndex
    }

    fun resetFakeX() {
        shade.clearBackdrop()
        if (java.lang.Float.compare(fakeX, 0.0f) == 0) {
            return
        }
        fakeX = 0.0f
        invalidate()
    }

    companion object {
        @JvmStatic
        fun savePageItem(pageItem: PageItem?, webNestView: WebNestView?) {
            if (pageItem == null || webNestView == null) {
                return
            }
            val pageUrl = webNestView.pageUrl
            webNestView.title?.takeIf { it.isNotBlank() }?.let { pageItem.title = it }
            pageItem.blankPending = webNestView.blank.blankPending
            pageItem.deskMode = webNestView.deskMode
            pageItem.themeColor = webNestView.themeColor
            pageItem.themeLight = webNestView.themeLight
            pageItem.scrollX = webNestView.scrollX
            pageItem.scrollY = webNestView.scrollY
            pageItem.webNestView = null
            if (pageItem.blankPending) {
                pageItem.blankId = webNestView.blank.blankId
                pageItem.pageUrl = pageUrl
                pageItem.url = null
            } else {
                pageItem.blankId = 0L
                pageItem.pageUrl = null
                pageItem.url = pageUrl
            }
        }
    }
}
