package ch.opumlabs.opumbrowser.web

import android.animation.Animator
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import ch.opumlabs.opumbrowser.web.WebNestView
import android.animation.ValueAnimator
import ch.opumlabs.opumbrowser.web.WebNestView.WebAnimListener

/**
 * The page's slide animation when swiping between pages: the animator, its progress and target, and who hears when it ends. Held by [WebNestView.anim].
 */
class PageAnim(private val view: WebNestView) {
    var animTargetX: Int = 0
    var pageAnimator: ValueAnimator? = null
    var animListener: WebAnimListener? = null
        private set
    var animIndex: Int = 0
    var animForward: Boolean = false
    var animValue: Float = 0f
    var animRunning: Boolean = false
    var animRunnable: Runnable? = view.setValAnimPageTask()

    private fun animEndTask(byteValueParam: Int, forward: Boolean): Runnable {
        val byteValue: Int
        byteValue = byteValueParam
    
        return Runnable {
            animListener?.onAnimEnd(byteValue, forward)
        }
    }

    fun notifyAnimEndAnimListener(): Animator.AnimatorListener {
        return object : Animator.AnimatorListener {
            override fun onAnimationCancel(animator: Animator) {
                if (pageAnimator == null) {
                    return
                }
                pageAnimator = null
                notifyAnimEnd(animIndex, animForward)
            }

            override fun onAnimationEnd(animator: Animator) {
                if (pageAnimator == null) {
                    return
                }
                MainApp.postToMain(view.context, Runnable { pageAnimEnd() })
            }

            override fun onAnimationRepeat(animator: Animator) {
            }

            override fun onAnimationStart(animator: Animator) {
            }
        }
    }

    private fun pageAnimEnd() {
        if (pageAnimator == null) {
            return
        }
        pageAnimator = null
        view.swipeOffset = animTargetX.toFloat()
        view.shade.updateShadeAlpha()
        view.invalidate()
        notifyAnimEnd(animIndex, animForward)
    }

    fun notifyAnimEnd(direction: Int, animForward: Boolean) {
        if (animListener == null) return
        val handler = view.uiHandler ?: return
        handler.post(animEndTask(direction, animForward))
    }

    fun setAnimListener(webAnimListener: WebAnimListener?) {
        animListener = webAnimListener
    }
}
