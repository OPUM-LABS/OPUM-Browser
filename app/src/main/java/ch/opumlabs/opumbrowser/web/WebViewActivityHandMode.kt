package ch.opumlabs.opumbrowser.web

import android.animation.Animator
import android.animation.ValueAnimator
import android.animation.ValueAnimator.AnimatorUpdateListener
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.RelativeLayout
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
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.barTint
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.ui.browser.BarFace
import ch.opumlabs.opumbrowser.view.MyWebBody.HandListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.Zn

fun WebViewActivity.addHandModeBar() {
    if (!TtsSettings.handMode.value) return
    val body = pageState.webBody ?: return
    if (!TtsSettings.handNoti.value) {
        val onStartPage = this.onStartPage
        val themeColor = pageThemeColor()
        if (body.handNotiIcon == null) {
            body.updateHandIcon(this, onStartPage, themeColor)
            return
        }
        return
    }
    if (barsState.handModeBar != null) {
        return
    }
    // Compose since 2026-11-17 (ui/browser/BrowserGuides.kt)
    barsState.handModeBar = ch.opumlabs.opumbrowser.ui.browser.HandModeBar(this)
    val webBody = pageState.webBody
    val handTop = if (webBody == null) 0 else webBody.handTopPos(this)
    Zn = handTop
    if (MainConst.isApi30) {
        val webBodyNow = pageState.webBody
        pageThemeColor()
        if (webBodyNow != null) {
            webBodyNow.insetTop = handTop
            webBodyNow.topColor = webBodyNow.topBarColor
        }
    }
    tintHandModeBar(pageThemeColor())
    pageState.webBody?.addView(barsState.handModeBar, 0, ViewGroup.LayoutParams(MATCH_PARENT, handTop))
}

fun WebViewActivity.enterHandMode() {
    if (webCoord == null || handState.handEnterAnim != null || handState.handExitAnim != null || TtsSettings.handMode.value) {
        return
    }
    TtsSettings.edit(appContext) { set(TtsSettings.handMode, true) }
    updateHandListener()
    addHandModeBar()
    val body = pageState.webBody
    val handTop = if (body == null) 0 else body.handTopPos(this)
    Zn = handTop
    val isApi = MainConst.isApi30
    val webBody = pageState.webBody
    if (isApi) {
        pageThemeColor()
        if (webBody != null) {
            webBody.insetTop = handTop
            webBody.topColor = webBody.topBarColor
        }
    } else {
        webBody?.setOldTheme(pageThemeColor())
    }
    val layoutParams = webCoord?.layoutParams as RelativeLayout.LayoutParams?
    if (layoutParams == null || layoutParams.topMargin == handTop) {
        return
    }
    handState.handEnterOffset = 0
    handState.handEnterApplyPending = false
    val handEnterAnim = ValueAnimator.ofInt(0, handTop)
    handState.handEnterAnim = handEnterAnim
    handEnterAnim.duration = 200L
    handState.handEnterAnim?.interpolator = android.view.animation.DecelerateInterpolator()
    handState.handEnterAnim?.addUpdateListener(handModeEnterAnim(this))
    handState.handEnterAnim?.addListener(handModeEnterAnimListener(this))
    handState.handEnterAnim?.start()
}

fun WebViewActivity.exitHandMode() {
    if (webCoord != null && handState.handEnterAnim == null && handState.handExitAnim == null && TtsSettings.handMode.value) {
        TtsSettings.edit(appContext) { set(TtsSettings.handMode, false) }
        updateHandListener()
        val layoutParams = webCoord?.layoutParams as RelativeLayout.LayoutParams?
        val handModeOffset = if (layoutParams == null) 0 else layoutParams.topMargin
        if (layoutParams == null || handModeOffset == 0) {
            return
        }
        handState.handModeOffset = handModeOffset
        handState.handExitApplyPending = false
        val handExitAnim = ValueAnimator.ofInt(0, -handModeOffset)
        handState.handExitAnim = handExitAnim
        handExitAnim.duration = 200L
        handState.handExitAnim?.interpolator = android.view.animation.AccelerateInterpolator()
        handState.handExitAnim?.addUpdateListener(handModeExitAnim(this))
        handState.handExitAnim?.addListener(handModeExitAnimListener(this))
        handState.handExitAnim?.start()
    }
}

fun WebViewActivity.updateHandListener() {
    val webBody = pageState.webBody ?: return
    if (TtsSettings.handMode.value) {
        webBody.setHandListener(handListener(this))
    } else {
        webBody.setHandListener(null)
    }
}

fun WebViewActivity.tintHandModeBar(color: Int) {
    val webBody = pageState.webBody ?: return
    val onStartPage = this.onStartPage
    if (webBody.handNotiIcon != null) {
        webBody.updateHandIcon(this, onStartPage, color)
    }
    val bar = barsState.handModeBar ?: return
    val tint = ColorUtil.barTint(color, this.onStartPage)
    bar.tint(tint != 0, BarFace.pressColorFor(tint, false))
}

internal fun handModeLayout(webViewActivity: WebViewActivity) {
    if (TtsSettings.handMode.value) {
        if (webViewActivity.videoFrame != null || webViewActivity.pageState.webBody == null) {
            return
        }
        val portraitSingle = webViewActivity.isPortraitSingleWindow()
        webViewActivity.applyTopInset(portraitSingle)
        webViewActivity.barsState.handModeBar?.setVisibility(if (portraitSingle) View.VISIBLE else View.GONE)
    }
}

internal fun handListener(webViewActivity: WebViewActivity): HandListener {
    return object : HandListener {
        override fun onHand() {
            if (webViewActivity.isPortraitSingleWindow()) {
                if (TtsSettings.handNoti.value) {
                    TtsSettings.edit(webViewActivity.appContext) { set(TtsSettings.handNoti, false) }
                }
                if (TtsSettings.handMode.value) {
                    webViewActivity.exitHandMode()
                }
            }
        }
    }
}

internal fun handModeEnterAnim(webViewActivity: WebViewActivity): AnimatorUpdateListener {
    return object : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (webViewActivity.handState.handEnterAnim == null || webViewActivity.webCoord == null) {
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Int)
            if (webViewActivity.handState.handEnterAnim == null || webViewActivity.webCoord == null) {
                return
            }
            webViewActivity.handState.handEnterOffset = animatedValue
            if (webViewActivity.handState.handEnterApplyPending) {
                return
            }
            webViewActivity.handState.handEnterApplyPending = true
            MainApp.postToMain(webViewActivity.appContext, webViewActivity.`in`)
        }
    }
}

internal fun handModeEnterAnimListener(webViewActivity: WebViewActivity): Animator.AnimatorListener {
    fun handEnterEnd() {
        if (webViewActivity.handState.handEnterAnim == null) {
            return
        }
        MainApp.postToMain(webViewActivity.appContext, handModeEnterEndTask(webViewActivity))
    }
    return object : Animator.AnimatorListener {
        override fun onAnimationCancel(animator: Animator) {
            if (webViewActivity.handState.handEnterAnim == null) {
                return
            }
            webViewActivity.handState.handEnterAnim = null
            webViewActivity.applyTopInset(TtsSettings.handMode.value)
        }

        override fun onAnimationEnd(animator: Animator) {
            if (webViewActivity.handState.handEnterAnim == null) return
            val handler = webViewActivity.mainHandler ?: return
            handler.post { handEnterEnd() }
        }

        override fun onAnimationRepeat(animator: Animator) {
        }

        override fun onAnimationStart(animator: Animator) {
        }
    }
}

internal fun handModeEnterApply(webViewActivity: WebViewActivity) {
    webViewActivity.handState.handEnterApplyPending = false
    if (webViewActivity.handState.handEnterAnim != null) {
        val handEnterOffset = webViewActivity.handState.handEnterOffset
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.translationY = handEnterOffset.toFloat()
    }
}

internal fun handModeEnterEndTask(webViewActivity: WebViewActivity): Runnable = Runnable {
    if (webViewActivity.handState.handEnterAnim != null) {
        webViewActivity.handState.handEnterAnim = null
        webViewActivity.applyTopInset(TtsSettings.handMode.value)
    }
}

internal fun handModeExitAnim(webViewActivity: WebViewActivity): AnimatorUpdateListener {
    return object : AnimatorUpdateListener {
        override fun onAnimationUpdate(valueAnimator: ValueAnimator) {
            if (webViewActivity.handState.handExitAnim == null || webViewActivity.webCoord == null) {
                return
            }
            val animatedValue = (valueAnimator.animatedValue as Int)
            if (webViewActivity.handState.handExitAnim == null || webViewActivity.webCoord == null) {
                return
            }
            webViewActivity.handState.handModeOffset = animatedValue
            if (webViewActivity.handState.handExitApplyPending) {
                return
            }
            webViewActivity.handState.handExitApplyPending = true
            MainApp.postToMain(webViewActivity.appContext, webViewActivity.handExitTask)
        }
    }
}

internal fun handModeExitAnimListener(webViewActivity: WebViewActivity): Animator.AnimatorListener {
    fun handExitEnd() {
        if (webViewActivity.handState.handExitAnim == null) {
            return
        }
        MainApp.postToMain(webViewActivity.appContext, handModeExitEndTask(webViewActivity))
    }
    return object : Animator.AnimatorListener {
        override fun onAnimationCancel(animator: Animator) {
            if (webViewActivity.handState.handExitAnim == null) {
                return
            }
            webViewActivity.handState.handExitAnim = null
            webViewActivity.applyTopInset(TtsSettings.handMode.value)
        }

        override fun onAnimationEnd(animator: Animator) {
            if (webViewActivity.handState.handExitAnim == null) return
            val handler = webViewActivity.mainHandler ?: return
            handler.post { handExitEnd() }
        }

        override fun onAnimationRepeat(animator: Animator) {
        }

        override fun onAnimationStart(animator: Animator) {
        }
    }
}

internal fun handModeExitApply(webViewActivity: WebViewActivity) {
    webViewActivity.handState.handExitApplyPending = false
    if (webViewActivity.handState.handExitAnim != null) {
        val handModeOffset = webViewActivity.handState.handModeOffset
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.translationY = handModeOffset.toFloat()
    }
}

internal fun handModeExitEndTask(webViewActivity: WebViewActivity): Runnable = Runnable {
    if (webViewActivity.handState.handExitAnim != null) {
        webViewActivity.handState.handExitAnim = null
        webViewActivity.applyTopInset(TtsSettings.handMode.value)
        webViewActivity.removeHandModeBar()
    }
}

fun WebViewActivity.removeHandModeBar() {
    val webBody = pageState.webBody ?: return
    webBody.handIconRes = 0
    if (webBody.handNotiIcon != null) {
        webBody.handNotiIcon = null
        webBody.invalidate()
    }
    val relativeLayout = barsState.handModeBar ?: return
    pageState.webBody?.removeView(relativeLayout)
    barsState.handModeBar = null
}
