package ch.opumlabs.opumbrowser.main

import android.view.View

import java.util.ArrayList
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.WebViewActivity

class MainWebDestroy(var outer: WebViewActivity?, var handler: Handler?, var webBusyListener: WebBusyListener?) {
    val lock: Any = Any()
    var running: Boolean = false
    var jsBlocked: Boolean = false
    var busyChecked: Boolean = false
    var paused: Boolean = false
    var stopRequested: Boolean = false
    var webIndex: Int = 0
    var delItems: ArrayList<DelItem?>? = null
    var nextItem: DelItem? = null
    var currentItem: DelItem? = null

    private fun takeNextTask(): Runnable {
        fun takeNextStep() {
            stopRequested = false
            var delItem = nextItem
            nextItem = null
            if (delItem == null) {
                synchronized(lock) {
                    delItem = takeNext()
                }
            }
            if (stopRequested) {
                stopRequested = false
                running = false
                jsBlocked = false
                start(false)
                return
            }
            if (delItem == null) {
                running = false
                return
            }
            currentItem = delItem
            val handler = this.handler
            if (handler == null) {
                return
            }
            handler.post(destroyNextTask())
        }
        return Runnable {
            val webViewActivity = outer
            if (webViewActivity == null) {
                return@Runnable
            }
            webViewActivity.runInBackground { takeNextStep() }
        }
    }

    private fun destroyNextTask(): Runnable {
        return Runnable {
            val delItem = currentItem
            currentItem = null
            if (delItem == null) {
                running = false
                return@Runnable
            }
            delItem.webView?.let { webView ->
                if (paused) {
                    val nextItem = DelItem()
                    nextItem.webView = webView
                    this.nextItem = nextItem
                    return@Runnable
                }
                if (checkBusy()) {
                    val nextItem = DelItem()
                    nextItem.webView = webView
                    this.nextItem = nextItem
                    running = false
                    jsBlocked = false
                    start(false)
                    return@Runnable
                }
                jsBlocked = true
                WebData.detachWebView(webView)
                try {
                    webView.destroy()
                } catch (_: Exception) {
                }
                val handler = this.handler
                if (handler != null) {
                    handler.postDelayed(Runnable { restart() }, 200L)
                    return@Runnable
                }
                return@Runnable
            }
            // Only web views are queued now (the ad views are gone).
            running = false
        }
    }

    private fun restart() {
        running = false
        jsBlocked = false
        start(false)
    }

    class DelItem {
        var list: MutableList<WebView?>? = null
        var webView: WebView? = null
    }

    interface WebBusyListener {
        fun isBusy(): Boolean
    }

    init {
        if (handler == null) {
            handler = Handler(Looper.getMainLooper())
        }
    }

    fun addAll(list: MutableList<WebView?>?) {
        if (list.isNullOrEmpty()) {
            return
        }
        synchronized(lock) {
            var delItems = this.delItems
            if (delItems == null) {
                delItems = ArrayList()
                this.delItems = delItems
            }
            val delItem = DelItem()
            delItem.list = list
            delItems.add(delItem)
        }
        if (paused) {
            return
        }
        start(false)
    }

    fun add(webView: WebView?) {
        if (webView != null) {
            webView.onPause()
            webView.setVisibility(View.GONE)
            synchronized(lock) {
                var delItems = this.delItems
                if (delItems == null) {
                    delItems = ArrayList()
                    this.delItems = delItems
                }
                val delItem = DelItem()
                delItem.webView = webView
                delItems.add(delItem)
            }
            if (paused) {
                return
            }
            start(false)
        }
    }

    fun start(quick: Boolean) {
        val delayMs: Long
        if (running) {
            return
        }
        running = true
        if (quick) {
            delayMs = 1200
        } else {
            delayMs = if (checkBusy()) 800L else 500L
        }
        val handler = this.handler ?: return
        handler.postDelayed(takeNextTask(), delayMs)
    }

    fun currentWeb(): DelItem? {
        try {
            delItems?.get(0)?.let { delItem ->
                val list = delItem.list
                if (list != null && webIndex < list.size) {
                    val webView = list[webIndex]
                    webIndex++
                    val pending = DelItem()
                    pending.webView = webView
                    return pending
                }
                val webView = delItem.webView
                if (webView != null) {
                    delItem.webView = null
                    val queued = DelItem()
                    queued.webView = webView
                    return queued
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("MainWebDestroy.currentWeb", e)
        }
        return null
    }

    fun takeNext(): DelItem? {
        try {
            val delItems = this.delItems
            if (delItems.isNullOrEmpty() || webIndex < 0) {
                reset()
                return null
            }
            if (paused) {
                return null
            }
            if (checkBusy()) {
                stopRequested = true
                return null
            }
            currentWeb()?.let { delItem ->
                return delItem
            }
            delItems.removeAt(0)
            webIndex = 0
            if (delItems.isNotEmpty()) {
                return currentWeb()
            }
            reset()
            return null
        } catch (_: Exception) {
            reset()
            return null
        }
    }

    fun checkBusy(): Boolean {
        if (busyChecked) {
            busyChecked = false
            return true
        }
        val webBusyListener = this.webBusyListener ?: return false
        return webBusyListener.isBusy()
    }

    fun reset() {
        running = false
        jsBlocked = false
        busyChecked = false
        paused = false
        stopRequested = false
        webIndex = 0
        delItems = null
    }
}
