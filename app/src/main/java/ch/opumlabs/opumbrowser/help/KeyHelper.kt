package ch.opumlabs.opumbrowser.help

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.graphics.Rect
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver.OnGlobalLayoutListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil

class KeyHelper(
    context: Context?,
    view: View?,
    statusBarShown: Boolean,
    navBarShown: Boolean,
    keyHelperListener: KeyHelperListener?
) {
    var minKeyboard: Int = 0
    var keyListener: KeyHelperListener? = null
    var decorRoot: View? = null
    var padView: View? = null
    var statusBarShown: Boolean = false
    var navBarShown: Boolean = false
    var lastHeight: Int = 0
    var keyHeight: Int = 0
    var shown: Boolean = false

    private fun keyboardShownStep(): OnGlobalLayoutListener {
        fun keyboardShown() {
            val padView = this.padView ?: return
            if (decorRoot == null) {
                decorRoot = padView.rootView
                if (decorRoot == null) {
                    return
                }
            }
            val root = decorRoot ?: return
            val rect = Rect()
            root.getWindowVisibleDisplayFrame(rect)
            val height = root.height - rect.bottom
            if (keyHeight != height) {
                keyHeight = height
                val minKeyboard = this.minKeyboard
                val shown = this.shown
                if (height <= minKeyboard) {
                    if (shown) {
                        this.shown = false
                        keyListener?.onKeyboardShown(false)
                    } else {
                        keyListener?.onKeyboard()
                    }
                    if (!usesInsets() || padView.paddingBottom == 0) {
                        return
                    }
                    this.padView?.setPadding(0, 0, 0, 0)
                    return
                }
                if (shown) {
                    keyListener?.onKeyboard()
                } else {
                    this.shown = true
                    keyListener?.onKeyboardShown(true)
                }
                if (usesInsets()) {
                    val view: View? = this.padView
                    val padding = keyHeight - (if (!navBarShown || view == null || view.width >= view.height) 0 else MainSettings.naviHeight.value)
                    if (view?.paddingBottom != padding) {
                        this.padView?.setPadding(0, 0, 0, padding)
                    }
                }
            }
        }
        return object : OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                val view = padView ?: return
                if (statusBarShown && navBarShown) {
                    val height = view.height
                    if (lastHeight == height) {
                        return
                    } else {
                        lastHeight = height
                    }
                }
                padView?.postDelayed(Runnable { keyboardShown() }, 400L)
            }
        }
    }

    interface KeyHelperListener {
        fun onKeyboard()

        fun onKeyboardShown(shown: Boolean)
    }

    init {
        if (view != null) {
            this.padView = view
            this.statusBarShown = statusBarShown
            this.navBarShown = navBarShown
            this.keyListener = keyHelperListener
            this.lastHeight = view.height
            this.minKeyboard = ScreenUtil.dpToPx(context, 100.0f).toInt()
            view.viewTreeObserver.addOnGlobalLayoutListener(keyboardShownStep())
        }
    }

    fun usesInsets(): Boolean {
        val index = Build.VERSION.SDK_INT
        val statusBarShown = this.statusBarShown
        if (index < 30) {
            return !(statusBarShown && navBarShown)
        }
        return !statusBarShown
    }

    fun applyMode(statusBarShown: Boolean, navBarShown: Boolean) {
        if (this.statusBarShown == statusBarShown && this.navBarShown == navBarShown) {
            return
        }
        this.statusBarShown = statusBarShown
        this.navBarShown = navBarShown
        val pad = padView
        if (pad == null || usesInsets() || pad.paddingBottom == 0) {
            return
        }
        padView?.setPadding(0, 0, 0, 0)
    }
}
