package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import android.content.Context
import android.content.DialogInterface
import android.graphics.Bitmap
import android.os.Handler
import android.view.GestureDetector
import android.view.GestureDetector.SimpleOnGestureListener
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainUtil.cancelToast
import ch.opumlabs.opumbrowser.main.AppIntents.openWithApp
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.view.MyFadeFrame
import ch.opumlabs.opumbrowser.view.MyFindView
import ch.opumlabs.opumbrowser.ui.components.GuideState
import ch.opumlabs.opumbrowser.ui.components.PinchGuideCard
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebSrcView
import org.jsoup.Jsoup
import kotlin.math.max
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Full-screen page source viewer ([pageUrl] the page URL, [pageTitle] its title): loads "view-source:" in a [WebSrcView]
 * (progress bar, dark filter in dark mode, pinch guide once), with controls that fade in on a tap: back, save
 * (the page HTML from [WebNestView], or Jsoup for plain-text pages, into [DialogSaveSource] + a snackbar),
 * brightness ([DialogSeekBright]) and find ([MyFindView]). Compose now (on [ComposeFullDialog]); same constructor,
 * shows itself.
 */
@Suppress("deprecation")
class DialogViewSrc(
    mainActivity: MainActivity?,
    webNestView: WebNestView?,
    pageUrl: String?,
    pageTitle: String?
) : ComposeFullDialog(mainActivity) {
    /** Compose stand-in for the old fading control layer (auto-hides after 3 s like `MyFadeFrame`). */
    class Fade(private val ui: Handler) {
        var shown by mutableStateOf(false)
        private val hide = Runnable { shown = false }
        fun hideNow(animate: Boolean) { ui.removeCallbacks(hide); shown = false }
        fun showNow(animate: Boolean) { ui.removeCallbacks(hide); shown = true; ui.postDelayed(hide, 3000) }
        fun toggle(show: Boolean) { if (show) showNow(true) else hideNow(true) }
        fun isShown(): Boolean = shown
        fun restartHide() { ui.removeCallbacks(hide); if (shown) ui.postDelayed(hide, 3000) }
        fun hold() { ui.removeCallbacks(hide) }
        fun cancelHide() { ui.removeCallbacks(hide) }
    }

    /** Compose stand-in for the old loading cover. */
    class Cover {
        var shown by mutableStateOf(false)
        fun show(dialogWebBookDir: Boolean) { shown = true }
        fun hide(fade: Boolean) { shown = false }
    }

    /** Compose stand-in for the old top progress bar ([x] = hidden). */
    class Bar(private val ui: Handler) {
        private var value by mutableFloatStateOf(0f)
        /** 0..100, clamped like the old bar (the "page done" check waits for exactly 100). */
        var progress: Float
            get() = value
            set(f) { value = f.coerceIn(0f, 100f) }
        var skipping by mutableStateOf(true)
        fun setSkipDraw(newSkipping: Boolean) { skipping = newSkipping }
        fun removeCallbacks(runnable: Runnable) { ui.removeCallbacks(runnable) }
        fun post(runnable: Runnable) { ui.post(runnable) }
    }

    private val ui = Handler(android.os.Looper.getMainLooper())
    val mainHandler: Handler? = ui

    var hostActivity: MainActivity? = mainActivity
    var appContext: Context? = context
    var webNest: WebNestView? = webNestView
    /** Parent for the snackbar and the pinch guide (the window's content frame). */
    var contentRoot: ViewGroup? = null
    var srcView: WebSrcView? = null
    var pageLoading: Boolean = false
    var loadBar: Bar? = null
    var fadeFrame: Fade? = null
    var loadCover: Cover? = null
    /** The one-time pinch guide (old `MyFadeFrame` added to the window), drawn by the page. */
    var guideHelper: GuideState? = null
    private var guide by mutableStateOf<GuideState?>(null)
    var findView: MyFindView? = null
    var gestureDetector: GestureDetector? = null
    var pageUrl: String? = pageUrl
    var bodyOnly: Boolean = false
    var pageTitle: String? = pageTitle
    var guideChecked: Boolean = false
    var sourceText: String? = null
    var saveDialog: DialogSaveSource? = null
    var brightDialog: DialogSeekBright? = null
    var darkShown: Boolean = AppState.darkUi
    var jsValue: String? = null
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var progressTarget: Int = 0
    var progressRunnable: Runnable? = null
    var snackbar: MySnackbar? = null

    private var web by mutableStateOf<WebSrcView?>(null)
    private var find by mutableStateOf<MyFindView?>(null)
    private var dark by mutableStateOf(AppState.darkUi)
    private var contentTop = 0f
    private var contentBottom = 0f

    init {
        progressRunnable = Runnable { setLoadProgressNow() }
        val bar = Bar(ui)
        val fade = Fade(ui)
        val cover = Cover()
        loadBar = bar
        fadeFrame = fade
        loadCover = cover
        setPage {
            val dark = this.dark
            Box(
                Modifier.fillMaxSize().background(if (dark) Color.Black else Color(0xFFF8F8F8.toInt())).pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Press && guideHelper?.shown == true) guideTouched()
                        }
                    }
                }
            ) {
                Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                    Box(
                        Modifier.weight(1f).fillMaxWidth().background(if (dark) Color(0xFF212121.toInt()) else Color.White)
                            .onGloballyPositioned { val r = it.boundsInWindow(); contentTop = r.top; contentBottom = r.bottom }
                    ) {
                        web?.let { view ->
                            AndroidView(
                                factory = { view.apply { layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT) } },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (!bar.skipping) {
                            LinearProgressIndicator(
                                progress = { bar.progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopCenter),
                            )
                        }
                        androidx.compose.animation.AnimatedVisibility(visible = fade.shown, modifier = Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
                            Box(Modifier.fillMaxSize()) {
                                Row(Modifier.fillMaxWidth().padding(8.dp).align(Alignment.TopCenter)) {
                                    FilledTonalIconButton(onClick = { dismiss() }) {
                                        Icon(painterResource(AppR.drawable.outline_chevron_left_black_24), null)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    FilledTonalIconButton(onClick = { openSaveDialogClick().onClick(null) }) {
                                        Icon(painterResource(AppR.drawable.outline_download_black_20), stringResource(AppR.string.save))
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth().height(80.dp).align(Alignment.BottomCenter),
                                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalIconButton(onClick = { hideNowClick().onClick(null) }) {
                                        Icon(painterResource(AppR.drawable.outline_brightness_6_black_24), null)
                                    }
                                    FilledTonalIconButton(onClick = { findClick().onClick(null) }) {
                                        Icon(painterResource(AppR.drawable.outline_search_black_24), null)
                                    }
                                }
                            }
                        }
                        if (cover.shown) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        }
                        guide?.let { g -> PinchGuideCard(g, onGone = { if (guideHelper === g) guideGone() }, modifier = Modifier.matchParentSize()) }
                    }
                    find?.let { view ->
                        AndroidView(
                            factory = { view.apply { layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MainApp.dp48) } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        contentRoot = window?.decorView?.findViewById(android.R.id.content)
        window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setCanceledOnTouchOutside(false)
        show()
        hostActivity?.swapScreenOnView(contentRoot, true)
        gestureDetector = GestureDetector(appContext, ToggleGestures())
        ui.post { start() }
    }


    /** the source view, then its setup ([LoadUrlTask]). */
    private fun start() {
        if (appContext == null || hostActivity == null) return
        val webSrcView = WebSrcView(hostActivity)
        webSrcView.setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
        srcView = webSrcView
        web = webSrcView
        ui.post(loadUrlTask())
    }

    /** Old `SrcViewListener` (only drew a scroll shadow and moved the old scroll bar). */
    private fun srcViewListener(): ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener {
        return object : ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener {
            override fun onCrashAction(action: Int) {}

            override fun openAdvanced() {}

            override fun onProgress(progress: Int) {}

            override fun canPull(): Boolean = false

            override fun onScrollStop() {}

            override fun onBlockCount(count: Int) {}

            override fun onPull(x: Float, y: Float, action: Int): Boolean = false

            override fun onPageCommit(pageUrl: String?) {}
        }
    }

    /** Old `ToggleGestures`: a single tap on the page (below the top-bar strip) shows / hides the controls. */
    internal inner class ToggleGestures : SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val finder = findView
            if (finder != null && finder.visibility == View.VISIBLE) return false
            val y = e.y
            if (y >= contentTop + MainApp.dp56 && y < contentBottom) {
                val fade = fadeFrame ?: return false
                fade.toggle(!fade.isShown())
                return true
            }
            return false
        }
    }

    private fun loadUrlTask(): Runnable {
        fun loadUrlStep(): Runnable {
            fun setSrcClientStep(): Runnable {
                fun loadSourceStep(): Runnable {
                    fun buildFindView() {
                        if (appContext != null) {
                            val finder = MyFindView(hostActivity ?: return)
                            this.findView = finder
                            finder.setVisibility(View.GONE)
                            val findView = finder
                            val webSrcView = srcView
                            val closeFindApply = CloseFindApply()
                            findView.findWeb = webSrcView
                            findView.startText = null
                            findView.tintBar = false
                            findView.closeListener = closeFindApply
                            find = findView
                            val handler = mainHandler ?: return
                            handler.post { buildFindViewNow() }
                        }
                    }
                    return Runnable {
                        srcView?.let { webSrcView ->
                            webSrcView.loadUrl("view-source:" + pageUrl)
                            setLoadProgress(0)
                            val handler = mainHandler
                            if (handler == null) {
                                return@Runnable
                            }
                            handler.post { buildFindView() }
                        }
                    }
                }
                return Runnable {
                    srcView?.let { webSrcView ->
                        webSrcView.setWebViewClient(LocalWebViewClient())
                        webSrcView.webChromeClient = LocalChromeClient()
                        webSrcView.setListener(srcViewListener())
                        val handler = mainHandler
                        if (handler == null) {
                            return@Runnable
                        }
                        handler.post(loadSourceStep())
                    }
                }
            }
            return Runnable {
                srcView?.let { webSrcView ->
                    setAlgorithmicDark(webSrcView.settings, AppState.darkUi)
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post(setSrcClientStep())
                }
            }
        }
        return Runnable {
            srcView?.let { webSrcView ->
                val settings = webSrcView.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                webSrcView.overScrollMode = 2
                webSrcView.setVerticalScrollBarEnabled(false)
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadUrlStep())
            }
        }
    }
    internal inner class CloseFindApply : DialogApplyListener {
        override fun onApply() {
            val findView = this@DialogViewSrc.findView
            findView?.close()
        }
    }
    private fun buildFindViewNow() {
        val findView = this.findView ?: return
        findView.build(0, 0, false)
    }


    /** Shows the pinch guide (once, while `mGuideSrc` is on). */
    private fun showGuideTask(): Runnable {
        return Runnable {
            if (!ReadSettings.guideSrc.value || guideHelper != null || contentRoot == null) return@Runnable
            val state = GuideState()
            guideHelper = state
            guide = state
        }
    }

    /** First touch while the guide shows: never show it again, fade it out (old listener 18). */
    private fun guideTouched() {
        if (ReadSettings.guideSrc.value) ReadSettings.edit(appContext) { set(ReadSettings.guideSrc, false) }
        guideHelper?.hideNow(true)
    }

    /** The guide has faded out: drop it and show the controls (old listener 17). */
    private fun guideGone() {
        guideHelper?.reset()
        guideHelper = null
        guide = null
        fadeFrame?.showNow(true)
    }

    private fun sourceHtmlCallback(): ValueCallback<String> {
        fun parseSource() {
            val jsValue = this.jsValue
            var source: String? = null
            this.jsValue = null
            if (webNest != null) {
                if ("null" == jsValue) {
                    val pageUrl = this.pageUrl
                    if (pageUrl != null && URLUtil.isNetworkUrl(pageUrl)) {
                        try {
                            val document = Jsoup.connect(pageUrl).referrer(pageUrl)
                                .userAgent(WebData.defaultUserAgent(appContext)).get()
                            source =
                                if (bodyOnly) document.body().html() else document.html()
                        } catch (e: Exception) {
                            AppLog.skipped("DialogViewSrc.parseSource", e)
                        } catch (_: LinkageError) {
                        } catch (e: OutOfMemoryError) {
                            AppLog.skipped("DialogViewSrc.parseSource", e)
                        }
                    }
                } else {
                    source = FileNames.unescapeJavaText(stripQuotes(jsValue))
                }
                sourceText = source
                mainHandler?.post { showSource() }
            }
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                jsValue = value
                runInBackground(Runnable { parseSource() })
            }
        }
    }


    private fun showSource() {
        val loadCover = this.loadCover ?: return
        loadCover.hide(true)
        if (sourceText.isNullOrEmpty()) {
            showToast(appContext, AppR.string.save_empty)
        } else {
            openSaveDialog()
        }
    }


    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(srcView)
            finishHandled = false
        }
    }
    private fun dismissTask(): Runnable {
        return Runnable {
            dismiss()
        }
    }
    private fun setLoadProgressNow() {
        setLoadProgress(progressTarget)
    }


    private fun saveSourceListener(): DownPageListener {
        return object : DownPageListener {
            override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                val handler = mainHandler ?: return
                handler.post(SavedSourceStep(path))
            }
        }
    }
    internal inner class SaveSourceDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val dialogSaveSource = saveDialog ?: return
            dialogSaveSource.dismiss()
            saveDialog = null
        }
    }
    internal inner class BrightDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            brightDialog?.let { dialogSeekBright ->
                dialogSeekBright.dismiss()
                brightDialog = null
            }
            val fadeFrame = this@DialogViewSrc.fadeFrame
            fadeFrame?.showNow(true)
        }
    }
    internal inner class SavedSourceStep(val path: String?
    ) : Runnable {
        private fun savedSnackbarListener(): SnackbarListener {
            return object : SnackbarListener {
                override fun onSecond() {
                }

                override fun onDismissed() {
                }

                override fun onFirst() {
                }

                override fun onDismiss() {
                    this@DialogViewSrc.snackbar = null
                }
            }
        }
        private fun openWithAppStep(url: String?): SnackbarListener {
            return object : SnackbarListener {
                override fun onSecond() {
                }

                override fun onDismissed() {
                }

                override fun onFirst() {
                    openWithApp(hostActivity, url, "text/plain", true, false)
                }

                override fun onDismiss() {
                    this@DialogViewSrc.snackbar = null
                }
            }
        }
        override fun run() {
            val host = hostActivity
            if (contentRoot == null || host == null) {
                return
            }
            cancelToast()
            (this@DialogViewSrc.snackbar)?.let { toastBar ->
                toastBar.hide(false)
                this@DialogViewSrc.snackbar = null
            }
            this@DialogViewSrc.snackbar = MySnackbar(host)
            val path = this.path
            val pathEmpty = path.isNullOrEmpty()
            val snackbar = this@DialogViewSrc.snackbar
            if (pathEmpty) {
                snackbar?.showSingle(
                    contentRoot,
                    AppR.string.save_fail,
                    savedSnackbarListener()
                )
            } else {
                snackbar?.showWithButton(
                    contentRoot,
                    AppR.string.save_success,
                    1,
                    openWithAppStep(path)
                )
            }
        }
    }


    private fun openSaveDialogClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            if (!guideChecked) {
                showToast(appContext, AppR.string.wait_retry)
                return@OnClickListener
            }
            if (loadCover != null) {
                if (!sourceText.isNullOrEmpty()) {
                    openSaveDialog()
                    return@OnClickListener
                }
                loadCover?.show(true)
                bodyOnly = UrlSites.isUserScriptUrl(pageUrl)
                if (webNest == null) {
                    return@OnClickListener
                }
                val sb = StringBuilder("(function(){")
                if (bodyOnly) {
                    sb.append("if(document.body&&document.body.hasChildNodes()){for(var i=0;i<document.body.childNodes.length;i++){if(document.body.childNodes[i].tagName=='PRE'){var txt=document.body.childNodes[i].innerText;if(txt){return txt;}}}}")
                }
                sb.append("return document.documentElement.innerHTML;})();")
                webNest?.evaluateJavascript(
                    sb.toString(),
                    sourceHtmlCallback()
                )
            }
        }
    }
    private fun hideNowClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val dialogSeekBright: DialogSeekBright? = if (hostActivity != null && saveDialog == null) this.brightDialog else null
            if (hostActivity != null && saveDialog == null && dialogSeekBright == null) {
                val brightDialog =
                    DialogSeekBright(hostActivity, window, 0, null)
                this.brightDialog = brightDialog
                brightDialog.setOnDismissListener(BrightDialogDismiss())
            }
            fadeFrame?.hideNow(true)
        }
    }
    private fun findClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            fadeFrame?.hideNow(true)
            val findView = this.findView
            if (findView == null || !findView.isReady || findView.visibility == View.VISIBLE) {
                return@OnClickListener
            }
            findView.setVisibility(View.VISIBLE)
            findView.resetCount()
            findView.focusEdit()
        }
    }


    private inner class LocalChromeClient : WebChromeClient() {
        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            this@DialogViewSrc.setLoadProgress(newProgress)
        }
    }


    fun applyDarkCss(darkUi: Boolean) {
        val webSrcView = srcView ?: return
        if (darkUi) {
            evalJsNow(
                webSrcView,
                "if(document.head){if(!document.getElementById('sb_dark_style')){var ele=document.createElement('style');ele.id='sb_dark_style';ele.innerText='body{-webkit-filter:invert(1)hue-rotate(180deg);}';document.head.appendChild(ele);}}",
                false
            )
        } else {
            evalJsNow(
                webSrcView,
                "var edk=document.getElementById('sb_dark_style');if(edk){document.head.removeChild(edk);}",
                false
            )
        }
    }

    fun showGuide() {
        if (guideChecked) {
            return
        }
        guideChecked = true
        val guideSrc = ReadSettings.guideSrc.value
        val handler: Handler? = if (guideSrc && guideSrc && guideHelper == null && contentRoot != null) mainHandler else null
        if (guideSrc && guideSrc && guideHelper == null && contentRoot != null && handler != null) {
            handler.post(showGuideTask())
        }
    }

    fun setLoadProgress(progressTarget: Int) {
        this.progressTarget = progressTarget
        val progressBar = this.loadBar ?: return
        val progressValue = Math.round(progressBar.progress)
        if (progressTarget == 100 && progressValue == 100) {
            this.loadBar?.setSkipDraw(true)
            showGuide()
            return
        }
        val loadBar = progressBar
        if (loadBar.skipping) {
            loadBar.progress = 0.0f
            this.loadBar?.setSkipDraw(false)
            setLoadProgress(max(progressTarget, 50))
        } else if (progressValue < progressTarget) {
            loadBar.progress = (progressValue + 3).toFloat()
            progressRunnable?.let { runnable ->
                this.loadBar?.removeCallbacks(runnable)
                this.loadBar?.post(runnable)
            }
        }
    }

    fun openSaveDialog() {
        val dialogSaveSource: DialogSaveSource? = if (hostActivity != null) this.saveDialog else null
        if (hostActivity != null && dialogSaveSource == null && brightDialog == null) {
            val saveDialog =
                DialogSaveSource(hostActivity, pageTitle, sourceText, null, saveSourceListener())
            this.saveDialog = saveDialog
            saveDialog.setOnDismissListener(SaveSourceDialogDismiss())
        }
    }


    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val dialogViewSrc = this@DialogViewSrc
            if (dialogViewSrc.srcView == null) {
                return
            }
            dialogViewSrc.pageLoading = false
            if (!dialogViewSrc.finishHandled && !url.isNullOrEmpty() && (url != dialogViewSrc.lastFinishedUrl)) {
                dialogViewSrc.finishHandled = true
                dialogViewSrc.lastFinishedUrl = url
                dialogViewSrc.mainHandler?.post(dialogViewSrc.clearCacheTask())
            }
            if (AppState.darkUi && WebData.lacksAlgorithmicDark()) {
                dialogViewSrc.applyDarkCss(true)
            }
            dialogViewSrc.showGuide()
        }
        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val dialogViewSrc = this@DialogViewSrc
            if (dialogViewSrc.srcView != null) {
                dialogViewSrc.pageLoading = true
                if (AppState.darkUi && WebData.lacksAlgorithmicDark()) {
                    dialogViewSrc.applyDarkCss(true)
                }
            }
        }
        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val dialogViewSrc = this@DialogViewSrc
            dialogViewSrc.srcView = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = dialogViewSrc.mainHandler ?: return true
            handler.post(dialogViewSrc.dismissTask())
            return true
        }
        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            return false
        }
    }


    /** Theme switched while open (called by the browser after `darkShown` changed). */
    fun applyTheme() {
        dark = AppState.darkUi
        srcView?.setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
        findView?.applyColors(0, 0, false)
    }

    /** The dialog is up. */
    fun isOpen(): Boolean = isShowing

    /** Back first closes find, then steps back in the source view: no preview. */
    override fun backCloses(): Boolean = false

    fun tryClose() {
        val finder = findView
        if (finder != null && finder.visibility == View.VISIBLE) {
            finder.close()
            return
        }
        val webSrcView = srcView
        if (webSrcView == null || !webSrcView.canGoBack()) {
            dismiss()
        } else {
            webSrcView.goBack()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        tryClose()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            fadeFrame?.hold()
        } else if (actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) {
            fadeFrame?.restartHide()
        }
        gestureDetector?.onTouchEvent(event)
        return super.dispatchTouchEvent(event)
    }

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        saveDialog?.dismiss()
        saveDialog = null
        brightDialog?.dismiss()
        brightDialog = null
        findView?.release()
        findView = null
        srcView?.let { webSrcView ->
            if (pageLoading) {
                pageLoading = false
                webSrcView.stopLoading()
            }
            destroyWebViewNow(srcView)
            srcView = null
        }
        fadeFrame?.cancelHide()
        progressRunnable?.let { ui.removeCallbacks(it) }
        guideHelper?.reset()
        guideHelper = null
        snackbar?.hide(false)
        snackbar = null
        hostActivity?.swapScreenOnView(null, false)
        hostActivity = null
        appContext = null
        webNest = null
        contentRoot = null
        gestureDetector = null
        pageUrl = null
        pageTitle = null
        sourceText = null
        super.dismiss()
    }

    companion object {
    }
}
