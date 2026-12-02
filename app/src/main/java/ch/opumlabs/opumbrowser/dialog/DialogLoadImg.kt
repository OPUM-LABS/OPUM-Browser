package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Extras
import android.content.Context
import ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity
import android.os.Handler
import android.os.Looper
import android.webkit.URLUtil
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.web.WebLoadTask.WebLoadTaskListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlinx.coroutines.delay
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * "Save all images" loader for a normal page ([pageUrlParam] = page URL): drives the shared hidden page of [WebLoadTask]
 * (loads the page if needed, waits for progress, asks the task for the picture list), shows "Loading" / "Server delay"
 * with a progress bar (determinate while the page loads; indeterminate in mode [loadModeParam] = 2), then opens the image viewer
 * (or hands the list to [LoadImgListener.onImages]); without pictures: "No image" / server error / check network with Retry
 * and, with [showNewUrl], "New URL". The state machine (`loadMode` page state, `loadState` task state, `retryStep` retry counter, 5 s delay text,
 * progress polling in [showCount]) is the old one 1:1; only the views became Compose state. Compose now (on
 * [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogLoadImg(
    webViewActivity: WebViewActivity?,
    pageUrlParam: String?,
    canNewUrl: Boolean,
    showNewUrl: Boolean,
    loadModeParam: Int,
    loadImgListener: LoadImgListener?,
) : ComposeBottomDialog(webViewActivity) {
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    var loadListener: LoadImgListener? = loadImgListener
    var loadMode: Int = loadModeParam
    var loadState: Int = 0
    var fromList: Boolean = loadModeParam == 2
    var opening: Boolean = false
    var pageUrl: String? = pageUrlParam
    var canNewUrl: Boolean = canNewUrl
    var showNewUrl: Boolean = showNewUrl
    var newUrlMode: Boolean = false
    var lastTick: Long = 0
    var pageProgress: Int = 0
    var lastCount: Int = 0
    var waitStart: Long = 0
    var mainBusy: Boolean = false
    var retryStep: Int = 0
    var loadFailed: Boolean = false
    var tickCount: Int = 0

    private val ui = Handler(Looper.getMainLooper())
    private val tick = Runnable { showCount(tickCount, false) }
    private var alive = true

    private var titleRes by mutableIntStateOf(AppR.string.loading)
    private var loadingVisible by mutableStateOf(false)
    private var progress by mutableFloatStateOf(0f)
    private var indeterminate by mutableStateOf(false)
    private var messageRes by mutableIntStateOf(0)
    private var rowVisible by mutableStateOf(false)
    private var mainCloses by mutableStateOf(true)
    private var mainRes by mutableIntStateOf(AppR.string.retry)
    private var newUrlVisible by mutableStateOf(false)

    interface LoadImgListener {
        fun openNewUrl(url: String?)
        fun onImages(images: ArrayList<String?>?, title: String?): Boolean
        fun onClose(isDone: Boolean)
    }

    init {
        setSheet {
            Box(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 24.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                if (loadingVisible) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(stringResource(titleRes), style = MaterialTheme.typography.bodyLarge)
                        if (indeterminate) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 14.dp))
                        } else {
                            LinearProgressIndicator(
                                progress = { (progress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            )
                        }
                    }
                } else if (messageRes != 0) {
                    Text(stringResource(messageRes), style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (rowVisible) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (newUrlVisible) {
                        TextButton(onClick = { loadListener?.openNewUrl(pageUrl) }) { Text(stringResource(AppR.string.new_url)) }
                    }
                    TextButton(onClick = { onMain() }) { Text(stringResource(mainRes)) }
                }
            }
            // indeterminate mode, asks the listener each frame whether to go on
            LaunchedEffect(indeterminate) {
                while (indeterminate) {
                    val step = retryStep
                    if (step in 1..2) retryStep = step + 1
                    if (loadState == 2) {
                        indeterminate = false
                        fromList = false
                        break
                    }
                    delay(16)
                }
            }
        }
        ui.post { start() }
        show()
    }

    private fun start() {
        if (appContext == null) return
        // like the old sheet: no button row while the first load runs
        rowVisible = false
        mainCloses = true
        mainRes = AppR.string.retry
        if (URLUtil.isNetworkUrl(pageUrl)) {
            WebLoadTask.instance().taskListener = taskListener
            var loadModeNow = loadMode
            if (loadModeNow == 0) {
                loadModeNow = WebLoadTask.instance().loadState
                loadMode = loadModeNow
            }
            newUrlMode = (showNewUrl || canNewUrl) && loadModeNow == 1
            onProgress(-1)
            if (fromList) {
                loadingVisible = true
                indeterminate = true
            } else {
                showCount(0, true)
            }
        } else {
            loadMode = 2
            loadState = 2
            showResult(true, false, false)
        }
    }

    private fun onMain() {
        if (mainCloses) {
            dismiss()
            return
        }
        loadFailed = false
        loadState = 0
        waitStart = 0L
        mainBusy = false
        onProgress(-1)
        val webView = WebLoadTask.instance().loadWeb
        showCount(webView?.getProgress() ?: 0, true)
    }

    private val taskListener = object : WebLoadTaskListener {
        override fun onFailed() {
            loadMode = 2
            loadState = 2
            showResult(false, false, false)
        }

        override fun onLoading() {
            if (loadState == 2) return
            loadState = 1
        }

        override fun onResult(title: String?, urls: ArrayList<String?>?, imgCntItem: ImgCntItem?) {
            var pageTitle = title
            if (appContext == null || loadState == 2) return
            loadState = 0
            if (urls.isNullOrEmpty()) {
                loadFailed = false
                if (retryStep != 4) {
                    val webView = WebLoadTask.instance().loadWeb
                    val progress = webView?.getProgress() ?: 0
                    this@DialogLoadImg.onProgress(progress)
                    val retryStepNow = retryStep
                    if (retryStepNow == 0) {
                        if (progress == 100) retryStep = 1
                    } else if (retryStepNow == 3) {
                        retryStep = 4
                    }
                    return
                }
            }
            loadState = 2
            if (urls.isNullOrEmpty()) {
                when {
                    WebLoadTask.instance().netError -> showResult(false, true, false)
                    loadFailed -> showResult(false, false, true)
                    else -> showResult(false, false, false)
                }
                return
            }
            if (opening || hostActivity == null) return
            opening = true
            if (pageTitle.isNullOrEmpty()) {
                pageTitle = appContext?.getString(AppR.string.no_title) ?: "No title"
            }
            val listener = loadListener
            if (listener == null || !listener.onImages(urls, pageTitle)) {
                val data = DataUrl.instance(appContext)
                @Suppress("UNCHECKED_CAST")
                data.urls = urls as ArrayList<String?>?
                val intent = AppIntents.imageViewerIntent(appContext)
                intent.putExtra(Extras.KIND, ImageViewerActivity.WEB_IMAGES)
                intent.putExtra("EXTRA_NAME", pageTitle)
                intent.putExtra("EXTRA_INDEX", 0)
                intent.putExtra("EXTRA_REFERER", pageUrl)
                intent.putExtra("EXTRA_PRELOAD", true)
                hostActivity?.startActivity(intent)
                loadListener?.onClose(false)
            }
        }

        override fun onProgress(progress: Int) {
            if (appContext == null) return
            pageProgress = progress
            loadMode = 1
            showCount(progress, false)
        }

        override fun onStopped() {
            if (appContext == null) return
            loadMode = 2
            if (loadState == 2) return
            loadState = 0
            this@DialogLoadImg.onProgress(-1)
        }
    }

    /** Finished: [done] = not a network URL (Close), else error kind: [serverError] server error, [networkError] network, otherwise no image. */
    fun showResult(done: Boolean, serverError: Boolean, networkError: Boolean) {
        if (appContext == null) return
        loadState = 2
        loadingVisible = false
        indeterminate = false
        rowVisible = true
        if (done) {
            messageRes = AppR.string.no_image
            mainCloses = true
            mainRes = AppR.string.close
            return
        }
        messageRes = when {
            serverError -> AppR.string.server_error
            networkError -> AppR.string.check_network
            else -> AppR.string.no_image
        }
        mainCloses = false
        mainRes = AppR.string.retry
        if (showNewUrl) newUrlVisible = true
    }

    /** Progress tick of the page ([newCount] = page progress, -1 = (re)start). */
    fun onProgress(newCount: Int) {
        if (appContext == null || loadState == 2) return
        if (newCount == -1) {
            val webView = WebLoadTask.instance().loadWeb
            pageProgress = webView?.getProgress() ?: 0
            lastCount = newCount
            retryStep = 0
        } else if (newCount != 100) {
            if (lastCount == newCount) {
                if (mainBusy) return
                val now = System.currentTimeMillis()
                if (waitStart == 0L) {
                    waitStart = now
                } else if (now - waitStart > 5000) {
                    mainBusy = true
                    titleRes = AppR.string.server_delay
                }
                return
            }
            lastCount = newCount
            waitStart = 0L
            if (newCount < 30) return
        }
        if (loadState != 0) return
        if (loadMode == 0) {
            val task = WebLoadTask.instance()
            task.netError = false
            val webView = task.loadWeb
            val url = pageUrl
            if (webView == null || url == null) {
                task.taskListener?.onFailed()
            } else {
                webView.loadUrl(url)
            }
        } else if (newUrlMode) {
            newUrlMode = false
        } else {
            loadState = 1
            ui.postDelayed({ if (appContext != null && loadState != 2) WebLoadTask.instance().onPageDone(pageUrl) }, 200L)
        }
        if (!mainBusy) titleRes = AppR.string.loading
        messageRes = 0
        mainCloses = true
        mainRes = AppR.string.cancel
        newUrlVisible = false
    }

    /** Determinate progress: [done] = reset and show; otherwise step toward [newTickCount] and keep polling while shown. */
    fun showCount(newTickCount: Int, done: Boolean) {
        tickCount = newTickCount
        if (opening || appContext == null) return
        if (done) {
            loadingVisible = true
            indeterminate = false
            progress = 0f
            showCount(max(newTickCount, 50), false)
            return
        }
        var current = Math.round(progress)
        val retry = if (current == 100) retryStep else 0
        if (current == 100 && retry > 0 && retry < 3) {
            retryStep = retry + 1
            current = -1
        }
        onProgress(pageProgress)
        if (current < newTickCount) {
            val now = System.currentTimeMillis()
            if (current == -1 || now - lastTick > 1) progress = (current + 1).toFloat()
            lastTick = now
        }
        if (!alive || !loadingVisible || indeterminate) return
        ui.removeCallbacks(tick)
        ui.post(tick)
    }

    override fun dismiss() {
        alive = false
        ui.removeCallbacksAndMessages(null)
        val task = WebLoadTask.instance()
        task.netError = false
        task.stopImages()
        task.started = false
        task.loadWeb = null
        task.taskListener = null
        task.loadState = 0
        task.netError = false
        hostActivity = null
        appContext = null
        loadListener = null
        pageUrl = null
        super.dismiss()
    }

    companion object {
    }
}
