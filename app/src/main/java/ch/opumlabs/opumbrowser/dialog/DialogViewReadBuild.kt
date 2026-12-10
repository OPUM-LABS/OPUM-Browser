package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import ch.opumlabs.opumbrowser.main.JsAssets
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R as AppR
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.view.GestureDetector
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.destroyWebView
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.PageScripts.evalLongPressJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.PageScripts.ttsMarkJs
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.ColorUtil.editorTextColor
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.StreamUtil.loadHtml
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.ColorUtil.blendColors
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyBarAppearance
import ch.opumlabs.opumbrowser.pref.PrefSet.putInt
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.view.GlideApp.with
import ch.opumlabs.opumbrowser.view.MyFadeFrame
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyScrollBar
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebReadTask
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.ShowAnimUpdate
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.PageGestures
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.SaveSourceDialogDismiss
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.ReleaseVideoImageTask
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.DialogReadListener
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.LocalChromeClient
import ch.opumlabs.opumbrowser.dialog.DialogViewRead.LocalWebViewClient
import ch.opumlabs.opumbrowser.web.setNoAutofill
import ch.opumlabs.opumbrowser.web.setListener

internal fun DialogViewRead.buildReader() {
    if (content != null) return
    val mainActivity = activity ?: return
    val roundItem = readerFrame(mainActivity)
    addView(roundItem, -1, -1)
    val progressBar = MyProgressBar(mainActivity, 0)
    progressBar.setVisibility(View.GONE)
    val layoutParams = RelativeLayout.LayoutParams(MATCH_PARENT, MainApp.dp4)
    if (!BrowserSettings.showStatus.value) {
        layoutParams.topMargin = MainApp.dp4 / 2
    }
    roundItem.addView(progressBar, layoutParams)
    val view = View(mainActivity)
    view.setBackgroundResource(AppR.drawable.shadow_list_up)
    view.setVisibility(View.GONE)
    roundItem.addView(view, -1, MainApp.dp16)
    val fullView = View(mainActivity)
    fullView.setVisibility(View.GONE)
    val ctrlParams = RelativeLayout.LayoutParams(
        dpToPx(mainActivity, 130.0f).toInt(),
        dpToPx(mainActivity, 24.0f).toInt()
    )
    ctrlParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
    ctrlParams.addRule(RelativeLayout.ALIGN_PARENT_END)
    roundItem.addView(fullView, ctrlParams)
    val scrollBar = MyScrollBar(mainActivity)
    scrollBar.useCompact()
    scrollBar.setVisibility(View.INVISIBLE)
    val sideParams = RelativeLayout.LayoutParams(dpToPx(mainActivity, 32.0f).toInt(), -1)
    if (ZoneSettings.scrollPos.value == 1) {
        sideParams.addRule(RelativeLayout.ALIGN_PARENT_LEFT)
        scrollBar.setPosLeft(true)
    } else {
        sideParams.addRule(RelativeLayout.ALIGN_PARENT_RIGHT)
    }
    roundItem.addView(scrollBar, sideParams)
    val fadeFrame = MyFadeFrame(mainActivity)
    fadeFrame.setTouchable(true)
    fadeFrame.setAutoHide(true)
    fadeFrame.setVisibility(View.GONE)
    roundItem.addView(fadeFrame, -1, -1)
    val loadCover = ch.opumlabs.opumbrowser.ui.components.LoadCover(mainActivity)
    roundItem.addView(loadCover, -1, -1)
    content = roundItem
    this.progressBar = progressBar
    customView = view
    this.fullView = fullView
    this.scrollBar = scrollBar
    speakBar = fadeFrame
    this.loadCover = loadCover
    setVisibility(View.INVISIBLE)
    setOnClickListener(rootClick())
    scrollBar.setListener(pageScrollBarListener())
    applyColors()
    gestureDetect = GestureDetector(ctx, PageGestures())
    val webReadTask = WebReadTask(
        activity,
        ctx,
        readFromHtml,
        true,
        quickOpened,
        articleLoadListener()
    )
    readTask = webReadTask
    val webBody = this.webBody
    val progressListener = readProgressListener()
    webReadTask.container = webBody
    webReadTask.readListener = progressListener
    val pageUrl = this.pageUrl
    val pageTitle = this.pageTitle
    val newsImage = this.newsImage
    webReadTask.pageUrl = pageUrl
    webReadTask.pageHost = UrlUtil.hostOfUrl(pageUrl, true)
    webReadTask.articleTitle = pageTitle
    webReadTask.subTitle = newsImage
    if (ReadSettings.autoTrans.value) {
        translation.transApplied = true
        translation.transState = TranslateState.DETECTING
    }
    translation.transPickLast = AlbumSettings.transPick.value
    val pageParams = RelativeLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
    if (!miniWin.showFromMini) {
        pageParams.addRule(RelativeLayout.ABOVE, AppR.id.web_cast_ctrl)
    }
    if (webBody == null) {
        return
    }
    webBody.addView(this, pageParams)
    if (miniWin.showFromMini) {
        val handler = uiHandler ?: return
        handler.post(enterMiniModeTask())
        return
    }
    if (alive && openAnim.showAnim == null && openAnim.hideAnim == null) {
        openAnim.showAnimValue = 0.0f
        openAnim.showAnimPosted = false
        val showAnim = ValueAnimator.ofFloat(0.0f, 1.0f)
        openAnim.showAnim = showAnim
        showAnim.duration = 300L
        showAnim.interpolator = android.view.animation.DecelerateInterpolator()
        showAnim.addUpdateListener(ShowAnimUpdate())
        showAnim.addListener(showAnimListener())
        showAnim.start()
    }
}

internal fun DialogViewRead.evalJsStep(): MenuItem.OnMenuItemClickListener {
    return object : MenuItem.OnMenuItemClickListener {
        override fun onMenuItemClick(menuItem: MenuItem): Boolean {
            if (page == null) {
                return true
            }
            if (translation.transState == TranslateState.DETECTING) {
                showToast(ctx, AppR.string.wait_retry)
                return true
            }
            val partJs = this@evalJsStep.partRead.partJs
            if (partJs.isNullOrEmpty()) {
                showToast(ctx, AppR.string.play_error)
                return true
            }
            evalJs(page, partJs, true)
            return true
        }
    }
}

internal fun DialogViewRead.jsResultStep(): MenuItem.OnMenuItemClickListener {
    return object : MenuItem.OnMenuItemClickListener {
        override fun onMenuItemClick(menuItem: MenuItem): Boolean {
            val page = this@jsResultStep.page ?: return true
            evalJs(
                page,
                "(function(){var tag='onActionTrans';var val=window.getSelection().toString();android.onJsResult(tag,val);})();",
                true
            )
            return true
        }
    }
}

internal fun DialogViewRead.applyBarAppearance() {
    val fullScreenSet = this.fullScreenSet
    val mainActivity = activity ?: return
    ScreenUtil.applyBarAppearance(mainActivity.window, mainActivity.decorViewCached(), mainActivity.insetsControllerCompat(), fullScreenSet, fullScreenSet)
}

internal fun DialogViewRead.createPageTask(): Runnable {
    fun createPageNow() {
        createPage()
    }
    return Runnable {
        buildTopBar()
        if (page != null) return@Runnable
        val handler = uiHandler ?: return@Runnable
        handler.post { createPageNow() }
    }
}

internal fun DialogViewRead.setValAnimShowTask(): Runnable {
    return Runnable {
        openAnim.showAnimPosted = false
        if (openAnim.showAnim == null) {
            return@Runnable
        }
        setValAnimShow(openAnim.showAnimValue)
    }
}

internal fun DialogViewRead.applyWindowNow() {
    val darkUi = AppState.darkUi
    val statusColor = if (darkUi) 0xFF000000.toInt() else -1
    applyWindow(statusColor, darkUi)
}

internal fun DialogViewRead.showAnimEndTask(): Runnable {
    fun showAnimEndStep(): Runnable {
        fun buildMiniBarStep(): Runnable {
            fun createPageLater() {
                createPage()
            }
            return Runnable {
                buildMiniBar()
                if (page != null) return@Runnable
                val handler = uiHandler ?: return@Runnable
                handler.post { createPageLater() }
            }
        }
        return Runnable {
            buildTopBar()
            if (miniBar != null) return@Runnable
            val handler = uiHandler ?: return@Runnable
            handler.post(buildMiniBarStep())
        }
    }
    return Runnable {
        if (openAnim.showAnim != null) {
            openAnim.showAnim = null
            if (alive) {
                setValAnimShow(1.0f)
                invalidate()
                val handler: Handler? = if ((topBar == null || miniBar == null || page == null)) uiHandler else null
                if ((topBar == null || miniBar == null || page == null) && handler != null) {
                    handler.post(showAnimEndStep())
                }
            }
        }
    }
}

internal fun DialogViewRead.setValAnimHideNow() {
    openAnim.hideAnimPosted = false
    if (openAnim.hideAnim == null) {
        return
    }
    setValAnimHide(openAnim.hideAnimValue)
}

internal fun DialogViewRead.closeReaderNow() {
    if (openAnim.hideAnim == null) {
        return
    }
    openAnim.hideAnim = null
    closeReader(readListener)
}

internal fun DialogViewRead.reloadTask(): Runnable {
    fun reloadPage() {
        val page = this.page ?: return
        page.reload()
    }
    return Runnable {
        val page = this.page
        if (page == null) {
            return@Runnable
        }
        page.clearCache(false)
        page.post { reloadPage() }
    }
}

internal fun DialogViewRead.articleHtmlCallback(): ValueCallback<String> {
    return object : ValueCallback<String> {
        override fun onReceiveValue(value: String?) {
            val valueText = value
            val dialogViewRead = this@articleHtmlCallback
            val dialogReadListener: DialogReadListener? = dialogViewRead.readListener
            if (dialogViewRead.readFromHtml || dialogReadListener == null) return
            val page = dialogReadListener.currentWeb() ?: return
            dialogViewRead.pageLang = stripQuotes(valueText)
            // the article is found inside the page (fast); the whole page goes to the app only when that finds none
            ch.opumlabs.opumbrowser.web.ReaderExtract.run(page, dialogViewRead.pageUrl) { found ->
                val task = dialogViewRead.readTask
                if (found != null && task != null) {
                    dialogViewRead.lastExtract = found
                    task.startLoadArticle(found)
                } else if (isHttpUrl(dialogViewRead.pageUrl)) {
                    page.evaluateJavascript(
                        "document.documentElement.innerHTML",
                        dialogViewRead.setReadHtmlCallback()
                    )
                } else {
                    evalJs(
                        page,
                        "(function(){android.onReadHtml(document.documentElement.innerHTML);})();",
                        true
                    )
                }
            }
        }
    }
}

internal fun DialogViewRead.setReadHtmlCallback(): ValueCallback<String> {
    fun applyReadHtml() {
        val pendingJs = this.pendingJs
        this.pendingJs = null
        if (readListener == null) {
            return
        }
        setReadHtml(FileNames.unescapeJavaText(stripQuotes(pendingJs)))
    }
    return object : ValueCallback<String> {
        override fun onReceiveValue(value: String?) {
            this@setReadHtmlCallback.pendingJs = value
            runInBackground(Runnable { applyReadHtml() })
        }
    }
}

internal fun DialogViewRead.injectPageJsTask(): Runnable {
    return Runnable {
        if (page != null) {
            val pageScript = ttsMarkJs()
            pageJs = pageScript
            if (pageScript.isNullOrEmpty()) {
                return@Runnable
            }
            evalJsNow(page, pageJs, true)
        }
    }
}

internal fun DialogViewRead.hideCoverProgressTask(): Runnable {
    fun showPendingList() {
        val list = pendingList
        pendingList = null
        hideCoverProgress()
        if (activity == null || hasDialog()) {
            return
        }
        this.saveSourceDialog?.let { dialogSaveSource ->
            dialogSaveSource.dismiss()
            this.saveSourceDialog = null
        }
        if (list.isNullOrEmpty()) {
            showToast(ctx, AppR.string.empty)
            return
        }
        val saveSourceDialog = DialogSaveSource(
            activity,
            pageTitle,
            null,
            list,
            savePageListener()
        )
        this.saveSourceDialog = saveSourceDialog
        saveSourceDialog.setOnDismissListener(SaveSourceDialogDismiss())
    }
    return Runnable {
        pendingList = textList
        val handler = uiHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { showPendingList() }
    }
}

internal fun DialogViewRead.showCoverProgressTask(): Runnable {
    fun showCoverProgressStep(): Runnable {
        fun pageSettingsStep(): Runnable {
            fun loadReadPage() {
                if (this.page != null) {
                    val readFromHtml = this.readFromHtml
                    if (readFromHtml) {
                        val readTask = this.readTask ?: return
                        showCoverProgress()
                        readTask.createWebView()
                        return
                    }
                    if (startStoredArticle()) return
                    val dialogReadListener: DialogReadListener? = readListener
                    if (readFromHtml || dialogReadListener == null) return
                    val page = dialogReadListener.currentWeb() ?: return
                    showCoverProgress()
                    page.evaluateJavascript(
                        "document.documentElement.lang",
                        articleHtmlCallback()
                    )
                }
            }
            return Runnable {
                this.page?.let { page ->
                    setWebSettin3(page)
                    val handler = uiHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post { loadReadPage() }
                }
            }
        }
        return Runnable {
            this.page?.let { page ->
                setWebSettin2(page)
                val handler = uiHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(pageSettingsStep())
            }
        }
    }
    return Runnable {
        this.page?.let { page ->
            setWebSetting(page)
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(showCoverProgressStep())
        }
    }
}

internal fun DialogViewRead.clearCacheTask(): Runnable {
    return Runnable {
        WebData.clearWebCache(page)
        finishHandled = false
    }
}

internal fun DialogViewRead.removeJsBridgeTask(): Runnable {
    return Runnable {
        val page = this.page
        if (page == null) {
            return@Runnable
        }
        loadPending = false
        page.removeJavascriptInterface("android")
    }
}

internal fun DialogViewRead.addJsBridgeTask(): Runnable {
    return Runnable {
        val page = this.page
        if (page == null) {
            return@Runnable
        }
        loadPending = true
        page.addJavascriptInterface(ReadJsInterface(this@addJsBridgeTask), "android")
    }
}

internal fun DialogViewRead.setProgressBarNow() {
    setProgressBar(progressValue)
}

internal fun DialogViewRead.setupVideoFrameTask(): Runnable {
    fun setupFrameStep(): Runnable {
        fun setupFrameTask(): Runnable {
            fun setupImageFrame() {
                val webVideoImage = videoImage
                if (webVideoImage == null || !alive) {
                    return
                }
                webVideoImage.setupFrame(null, false, videoDownloadListener())
            }
            return Runnable {
                if (videoImage == null || !alive) {
                    return@Runnable
                }
                applyWindow(0xFF000000.toInt(), false)
                val handler = uiHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { setupImageFrame() }
            }
        }
        return Runnable {
            if (videoImage == null || !alive) {
                return@Runnable
            }
            if (!AppState.darkUi) {
                applyWindowColor(0xFF000000.toInt())
            }
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(setupFrameTask())
        }
    }
    return Runnable {
        if (videoImage == null || !alive) {
            return@Runnable
        }
        stopTts()
        val handler = uiHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post(setupFrameStep())
    }
}

internal fun DialogViewRead.evalLongPressJsTask(outer: DialogViewRead, script: String?): Runnable {
    return Runnable {
        evalLongPressJs(outer.page, script)
    }
}

internal fun DialogViewRead.setProgressBar(newProgressValue: Int) {
    this.progressValue = newProgressValue
    val loadBar = this.progressBar ?: return
    val progressValue = Math.round(loadBar.progress)
    if (newProgressValue == 100 && progressValue == 100) {
        loadBar.setSkipDraw(true)
        if (coverLoading) {
            coverLoading = false
            this.loadCover?.let { loadCover ->
                loadCover.showNow(true)
                return
            }
            return
        }
        return
    }
    this.loadCover?.hideCover(false)
    val progressBar = loadBar
    if (progressBar.drawSkipped) {
        progressBar.progress = 0.0f
        loadBar.setSkipDraw(false)
        setProgressBar(max(newProgressValue, 50))
    } else if (progressValue < newProgressValue) {
        progressBar.progress = (progressValue + 3).toFloat()
        progressRunnable?.let { runnable ->
            loadBar.removeCallbacks(runnable)
            loadBar.post(runnable)
        }
    }
}

internal fun DialogViewRead.setTextSize(size: Int) {
    val page = this.page
    if (page == null || ReadSettings.textSize.value == size) {
        return
    }
    ReadSettings.editLocal { set(ReadSettings.textSize, size) }
    page.settings.textZoom = ReadSettings.textSize.value
}

internal fun DialogViewRead.setValAnimHide(hideAnimValue: kotlin.Float) {
    if (!alive) return
    val webBody = this.webBody ?: return
    setTranslationY((1.0f - hideAnimValue) * webBody.height * 0.1f)
    setAlpha(hideAnimValue)
}

internal fun DialogViewRead.setValAnimShow(progress: kotlin.Float) {
    if (!alive) return
    val webBody = this.webBody ?: return
    setTranslationY((1.0f - progress) * webBody.height * 0.1f)
    setAlpha(progress)
    if (getVisibility() != View.VISIBLE) {
        setVisibility(View.VISIBLE)
    }
    if ((progress).compareTo(1.0f) != 0) return
    val handler = uiHandler ?: return
    handler.post { applyWindowNow() }
}

internal fun DialogViewRead.setWebHtml(html: String?) {
    if (alive) {
        // no article (a shop or start page): say so and leave the page as it was, instead of an empty reader
        if (html.isNullOrEmpty()) {
            hideCoverProgress()
            showToast(ctx, AppR.string.reader_empty)
            handleBack()
            return
        }
        articleHtml = html
        this.page?.let { page ->
            val translateUrl = UrlUtil.translateUrlFor(pageUrl)
            webHtml = translateUrl
            applyPictures(page)
            StreamUtil.loadHtml(page, translateUrl, withPictureStyle(html))
            page.setVisibility(View.VISIBLE)
            runInBackground(Runnable { setTransJsNow() })
            applyTtsSettings()
            if (!htmlLoading) return
            val handler = uiHandler ?: return
            handler.post { showSpeakBarNow() }
        }
    }
}

internal fun DialogViewRead.setWebSettin2(webView: WebView?) {
    if (webView == null) {
        return
    }
    webView.setWebViewClient(LocalWebViewClient())
    webView.webChromeClient = LocalChromeClient()
}

internal fun DialogViewRead.setWebSettin3(webView: WebView?) {
    if (webView == null) {
        return
    }
    loadPending = true
    webView.addJavascriptInterface(ReadJsInterface(this@setWebSettin3), "android")
}

/** Pictures on or off for the reader page: off, they are not even downloaded. */
internal fun DialogViewRead.applyPictures(webView: WebView?) {
    webView?.settings?.blockNetworkImage = !ReadSettings.readImages.value
}

/** The article with a style that hides pictures (and the frames around them) while Pictures is off. */
internal fun DialogViewRead.withPictureStyle(html: String?): String? {
    if (html == null || ReadSettings.readImages.value) return html
    val style = "<style>img,picture,figure,svg,video,amp-img{display:none!important}</style>"
    val head = html.indexOf("</head>")
    return if (head >= 0) html.substring(0, head) + style + html.substring(head) else style + html
}

/** Pictures switched in the menu: the article loads again with or without them. */
internal fun DialogViewRead.togglePictures() {
    val on = !ReadSettings.readImages.value
    ReadSettings.edit(ctx) { set(ReadSettings.readImages, on) }
    val html = articleHtml
    val page = this.page
    if (html != null && page != null && webHtml != null) {
        applyPictures(page)
        StreamUtil.loadHtml(page, webHtml, withPictureStyle(html))
    }
}

internal fun DialogViewRead.setWebSetting(webView: WebView?) {
    if (webView == null) {
        return
    }
    val settings = webView.settings
    settings.textZoom = ReadSettings.textSize.value
    settings.setSupportZoom(true)
    settings.builtInZoomControls = true
    settings.displayZoomControls = false
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.setSupportMultipleWindows(false)
    settings.mediaPlaybackRequiresUserGesture = false
    @android.annotation.SuppressLint("SetJavaScriptEnabled") // the reader page runs its own scripts (scroll, speech, highlights)
    settings.javaScriptEnabled = true
    settings.blockNetworkImage = !ReadSettings.readImages.value
    webView.overScrollMode = 2
    webView.setVerticalScrollBarEnabled(false)
    webView.setHorizontalScrollBarEnabled(false)
}

internal fun DialogViewRead.applyWindowColor(windowColor: Int) {
    if (AppState.darkUi) return
    val mainActivity = activity ?: return
    if (this.windowColor == windowColor) return
    this.windowColor = windowColor
    mainActivity.window.setBackgroundDrawable(ColorDrawable(windowColor))
}

internal fun DialogViewRead.hideCoverProgress() {
    val loadCover = this.loadCover ?: return
    coverLoading = false
    loadCover.hideCover(false)
}

internal fun DialogViewRead.releaseVideo() {
    val webVideoImage = videoImage
    videoImage = null
    if (webVideoImage != null) {
        videoImageOut = webVideoImage
        videoTypeOut = webVideoImage.videoType
        videoRestore = true
        webVideoImage.exitCustomView()
        val handler = uiHandler ?: return
        handler.post(ReleaseVideoImageTask())
    }
}

internal fun DialogViewRead.openReader(
    mainActivity: MainActivity?,
    myWebBody: MyWebBody?,
    pageUrl: String?,
    pageTitle: String?,
    quickItem: QuickItem?,
    showFromMini: Boolean,
    statusColor: Int,
    naviColor: Int,
    windowColor: Int,
    quickOpened: Boolean,
    dialogReadListener: DialogReadListener?
) {
    activity = mainActivity
    readListener = dialogReadListener
    webBody = myWebBody
    this.pageUrl = pageUrl
    this.pageTitle = pageTitle
    readerSite = pageUrl?.let { ch.opumlabs.opumbrowser.readlater.ReadLaterText.site(it) }.orEmpty()
    val darkUi = AppState.darkUi
    configChanged = darkUi
    textSizeState = ReadSettings.textSize.value
    fontPathState = ReadSettings.fontPath.value
    fontBoldState = ReadSettings.fontBold.value
    miniWin.showFromMini = showFromMini
    this.quickOpened = quickOpened
    barsHidden = darkUi
    this.statusColor = statusColor
    this.naviColor = naviColor
    this.windowColor = windowColor
    savedStatusColor = statusColor
    savedNaviColor = naviColor
    savedWindowColor = windowColor
    var htmlLoading = true
    if (quickItem != null) {
        readFromHtml = true
        quickUrl = quickItem.label
        newsIndex = quickItem.newsIndex
        var imageUrl = quickItem.imageUrl
        if (imageUrl.isNullOrEmpty() || (imageUrl.startsWith("https://encrypted-tbn") && imageUrl.contains(
                "/faviconV2?"
            ))
        ) {
            imageUrl = null
        }
        newsImage = imageUrl
        if (!quickUrl.isNullOrEmpty()) {
            this.pageTitle = quickUrl
        }
    }
    val index = ReadSettings.textSize.value
    if (index < 50) {
        ReadSettings.editLocal { set(ReadSettings.textSize, 50) }
    } else if (index > 500) {
        ReadSettings.editLocal { set(ReadSettings.textSize, 500) }
    }
    translation.transRunning = true
    if (!ReadSettings.autoSpeak.value && !miniWin.showFromMini) {
        htmlLoading = false
    }
    this.htmlLoading = htmlLoading
    ch.opumlabs.opumbrowser.ui.state.ReaderState.label = ctx?.getString(AppR.string.reader_mode) ?: ""
    ch.opumlabs.opumbrowser.ui.state.ReaderState.on = true
    if (!miniWin.showFromMini) browserBars(false)
    checkReadLater()
    val handler = uiHandler ?: return
    handler.post { buildReader() }
}

internal fun DialogViewRead.fitToBrowserBars() {
    val mainActivity = activity ?: return
    val frame = speakBar ?: return
    if (miniWin.miniMode || frame.height == 0) return
    val loc = IntArray(2)
    frame.getLocationOnScreen(loc)
    val frameTop = loc[1]
    val frameBottom = frameTop + frame.height
    var topCover = 0
    var bottomCover = 0
    val browserTop: View? = mainActivity.findViewById(AppR.id.web_top_view)
    if (browserTop != null && browserTop.isShown && browserTop.height > 0) {
        browserTop.getLocationOnScreen(loc)
        if (loc[1] <= frameTop + 1) topCover = (loc[1] + browserTop.height - frameTop).coerceIn(0, frame.height / 3)
    }
    val browserBottom: View? = mainActivity.findViewById(AppR.id.web_bot_view)
    if (browserBottom != null && browserBottom.isShown && browserBottom.height > 0) {
        browserBottom.getLocationOnScreen(loc)
        if (loc[1] + browserBottom.height >= frameBottom - 1) bottomCover = (frameBottom - loc[1]).coerceIn(0, frame.height / 3)
    }
    val top = topBar
    if (top != null && top.translationY != topCover.toFloat()) top.translationY = topCover.toFloat()
    for (row in listOf(toolsRow, speakRow)) {
        if (row != null && row.translationY != -bottomCover.toFloat()) row.translationY = -bottomCover.toFloat()
    }
    // the "translated by Google" badge sits in the bottom corner: above the browser's bottom bar too (its
    // translationY is the scroll fade, so the margin moves it)
    val badge = fullView
    val badgeParams = badge?.layoutParams as? RelativeLayout.LayoutParams
    if (badge != null && badgeParams != null && badgeParams.bottomMargin != bottomCover) {
        badgeParams.bottomMargin = bottomCover
        badge.layoutParams = badgeParams
    }
}

internal fun DialogViewRead.createPage() {
    val content = this.content
    if (this.page != null || content == null) {
        return
    }
    val page = WebNestView(activity)
    this.page = page
    page.setNoAutofill(false)
    page.setBackgroundColor(if (AppState.darkUi) 0xFF212121.toInt() else -1)
    page.setFocusableInTouchMode(false)
    page.setVisibility(View.GONE)
    page.setOnLongClickListener(pageLongClick())
    page.setListener(pageListener())
    content.addView(page, 0, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    uiHandler?.post(showCoverProgressTask())
}

/**
 * The reader's content frame (was `view/MyRoundItem`): all four corners rounded by `MainApp.dp16`; its light / dark
 * background is set in [applyColors].
 */
internal fun DialogViewRead.readerFrame(context: Context): RelativeLayout {
    val radius = MainApp.dp16.toFloat()
    val frame = RelativeLayout(context)
    frame.outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(view: View, outline: android.graphics.Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
    }
    frame.clipToOutline = true
    return frame
}

internal fun DialogViewRead.closeReader(dialogReadListener: DialogReadListener?) {
    if (alive) {
        saveReadLaterPosition()
        alive = false
        getViewTreeObserver().removeOnPreDrawListener(barsFit)
        ch.opumlabs.opumbrowser.ui.state.ReaderState.on = false
        browserBars(true)
        val textSizeState = this.textSizeState
        val textSize = ReadSettings.textSize.value
        if (textSizeState != textSize) {
            this.textSizeState = textSize
            putInt(ctx, 8, textSize, "mTextSize")
        }
        readTask?.let { webReadTask ->
            webReadTask.release()
            readTask = null
        }
        translation.transText?.let { mainTransText ->
            mainTransText.release()
            translation.transText = null
        }
        resetTts()
        this.webBody?.let { webBody ->
            webBody.removeView(this)
            this.webBody = null
        }
        readListener = null
        dialogReadListener?.onSpeak()
        this.backBtn?.let { backBtn ->
            backBtn.clearClick()
            this.backBtn = null
        }
        this.miniBtn?.let { miniBtn ->
            miniBtn.clearClick()
            this.miniBtn = null
        }
        this.openBtn?.let { openBtn ->
            openBtn.clearClick()
            this.openBtn = null
        }
        this.saveBtn?.let { saveBtn ->
            saveBtn.clearClick()
            this.saveBtn = null
        }
        this.reloadBtn?.let { reloadBtn ->
            reloadBtn.clearClick()
            this.reloadBtn = null
        }
        this.moreBtn?.let { moreBtn ->
            moreBtn.clearClick()
            this.moreBtn = null
        }
        content = null
        this.page?.let { page ->
            destroyWebView(page, true)
            this.page = null
        }
        this.progressBar?.let { progressBar ->
            progressBar.release()
            this.progressBar = null
        }
        this.scrollBar?.let { scrollBar ->
            scrollBar.releaseAll()
            this.scrollBar = null
        }
        this.speakBar?.let { speakBar ->
            speakBar.release()
            this.speakBar = null
        }
        this.brightBtn?.let { brightBtn ->
            brightBtn.clearClick()
            this.brightBtn = null
        }
        this.textSizeBtn?.let { textSizeBtn ->
            textSizeBtn.clearClick()
            this.textSizeBtn = null
        }
        this.audioBtn?.let { audioBtn ->
            audioBtn.clearClick()
            this.audioBtn = null
        }
        this.speakBtn?.let { speakBtn ->
            speakBtn.clearClick()
            this.speakBtn = null
        }
        this.translateBtn?.let { translateBtn ->
            translateBtn.clearClick()
            this.translateBtn = null
        }
        this.prevBtn?.let { prevBtn ->
            prevBtn.clearClick()
            this.prevBtn = null
        }
        this.pauseBtn?.let { pauseBtn ->
            pauseBtn.clearClick()
            this.pauseBtn = null
        }
        this.stopBtn?.let { stopBtn ->
            stopBtn.clearClick()
            this.stopBtn = null
        }
        this.currentBtn?.let { currentBtn ->
            currentBtn.clearClick()
            this.currentBtn = null
        }
        this.nextBtn?.let { nextBtn ->
            nextBtn.clearClick()
            this.nextBtn = null
        }
        loadCover = null
        videoImage?.let { webVideoImage ->
            webVideoImage.exitCustomView()
            videoImage = null
        }
        this.fullBtn?.let { fullBtn ->
            fullBtn.clearClick()
            this.fullBtn = null
        }
        this.closeBtn?.let { closeBtn ->
            closeBtn.clearClick()
            this.closeBtn = null
        }
        this.rewindBtn?.let { rewindBtn ->
            rewindBtn.clearClick()
            this.rewindBtn = null
        }
        this.playBtn?.let { playBtn ->
            playBtn.clearClick()
            this.playBtn = null
        }
        this.forwardBtn?.let { forwardBtn ->
            forwardBtn.clearClick()
            this.forwardBtn = null
        }
        translation.sheetTransControl?.let { webTransControl ->
            webTransControl.release()
            translation.sheetTransControl = null
        }
        activity = null
        ctx = null
        clearHandler(uiHandler)
        uiHandler = null
        customView = null
        topBar = null
        toolsRow = null
        speakRow = null
        gestureDetect = null
        scaleDetector = null
        pageUrl = null
        pageTitle = null
        pageLang = null
        pageJs = null
        fontPathState = null
        quickUrl = null
        newsImage = null
        paragraphList = null
        miniBar = null
        miniWin.miniLayoutParams = null
        miniWin.miniRect = null
        miniWin.miniPaint = null
        fullView = null
        translation.transJsCache = null
        translation.transLang = null
        translation.transPickLast = null
        translation.transBannerClass = null
        webHtml = null
        selRect = null
        selRects = null
    }
}

internal fun DialogViewRead.applyTextStyle() {
    val page = this.page ?: return
    if (textSizeState != ReadSettings.textSize.value) {
        page.settings.textZoom = ReadSettings.textSize.value
    }
    if (fontBoldState == ReadSettings.fontBold.value && MainUtil.sameObject(fontPathState, ReadSettings.fontPath.value)) {
        return
    }
    fontPathState = ReadSettings.fontPath.value
    fontBoldState = ReadSettings.fontBold.value
    page.post(reloadTask())
}

internal fun DialogViewRead.applyColors() {
    val content = this.content
    if (!alive || content == null) {
        return
    }
    val dark = AppState.darkUi
    setBackgroundColor(if (dark) 0xFF000000.toInt() else -1)
    content.setBackgroundColor(if (dark) 0xFF212121.toInt() else -1)
    if (dark) {
        progressBar?.applyColors(0xC8FFFFFF.toInt(), 0xFF000000.toInt())
    } else {
        progressBar?.applyColors(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false), MainConst.ICON_LIGHT)
    }
    scrollBar?.setPreColor(if (dark) 0xFF3F3F3F.toInt() else 0xFFDADADA.toInt())
    loadCover?.setBackColor(if (dark) 0xA1000000.toInt() else 0xA1FFFFFF.toInt())
    page?.setBackgroundColor(if (dark) 0xFF212121.toInt() else -1)
    fullView?.setBackgroundResource(if (dark) AppR.drawable.trans_logo_short_back_dark else AppR.drawable.trans_logo_short_back_color)
    applyMiniBarColors()
    updateMiniShape()
    applyTopBarColors()
}

internal fun DialogViewRead.applyTopBarColors() {
    readerDark = AppState.darkUi
    if (!alive) return
    val topBar = this.topBar ?: return
    val dark = AppState.darkUi
    val barColor = if (dark) 0xFF212121.toInt() else -1
    topBar.setBackgroundColor(barColor)
    toolsRow?.setBackgroundColor(barColor)
    speakRow?.setBackgroundColor(barColor)
    val icons = listOf(
        backBtn to (AppR.drawable.outline_chevron_left_dark_24 to AppR.drawable.outline_chevron_left_black_24),
        miniBtn to (AppR.drawable.outline_picture_in_picture_alt_dark_24 to AppR.drawable.outline_picture_in_picture_alt_black_24),
        saveBtn to (AppR.drawable.outline_download_dark_20 to AppR.drawable.outline_download_black_20),
        reloadBtn to (AppR.drawable.outline_refresh_dark_20 to AppR.drawable.outline_refresh_black_20),
        moreBtn to (AppR.drawable.outline_more_vert_dark_20 to AppR.drawable.outline_more_vert_black_20),
        brightBtn to (AppR.drawable.outline_brightness_6_dark_24 to AppR.drawable.outline_brightness_6_black_24),
        textSizeBtn to (AppR.drawable.outline_text_fields_dark_24 to AppR.drawable.outline_text_fields_black_24),
        audioBtn to (AppR.drawable.outline_volume_up_dark_24 to AppR.drawable.outline_volume_up_black_24),
        speakBtn to (AppR.drawable.outline_campaign_dark_24 to AppR.drawable.outline_campaign_black_24),
        translateBtn to (AppR.drawable.outline_g_translate_dark_24 to AppR.drawable.outline_g_translate_black_24),
        pauseBtn to (AppR.drawable.baseline_pause_dark_24 to AppR.drawable.baseline_pause_black_24),
        stopBtn to (AppR.drawable.baseline_stop_dark_24 to AppR.drawable.baseline_stop_black_24),
        currentBtn to (AppR.drawable.outline_search_dark_24 to AppR.drawable.outline_search_black_24),
    )
    for ((btn, res) in icons) {
        btn?.setImageResource(if (dark) res.first else res.second)
    }
    val rowButtons = listOf(brightBtn, textSizeBtn, audioBtn, speakBtn, translateBtn, prevBtn, pauseBtn, stopBtn, currentBtn, nextBtn)
    for (btn in listOf(backBtn, miniBtn, saveBtn, reloadBtn, moreBtn) + rowButtons) {
    }
    for (btn in rowButtons) {
    }
    if (readFromHtml) {
        openBtn?.setImageResource(if (dark) AppR.drawable.outline_open_in_new_dark_20 else AppR.drawable.outline_open_in_new_black_20)
    }
    applyTtsIcons()
}

internal fun DialogViewRead.updateBottomRows() {
    val linearLayout = toolsRow ?: return
    if (aloud.speaking) {
        linearLayout.setVisibility(View.GONE)
        speakRow?.setVisibility(View.VISIBLE)
    } else {
        linearLayout.setVisibility(View.VISIBLE)
        speakRow?.setVisibility(View.GONE)
    }
}

internal fun DialogViewRead.applyBold() {
    if (page == null) {
        return
    }
    if (fontBoldState) {
        val sb = StringBuilder()
        sb.append(JsAssets.text("bold_text"))
        sb.insert(0, "(function(){")
        sb.append("})();")
        evalJs(page, sb.toString(), true)
        return
    }
    val sb = StringBuilder()
    sb.append("var ele=document.getElementById('sb_bold_style');if(ele){document.head.removeChild(ele);}")
    sb.insert(0, "(function(){")
    sb.append("})();")
    evalJs(page, sb.toString(), true)
}

internal fun DialogViewRead.applyWindow(statusColor: Int, fullScreenSet: Boolean) {
    var statusColor = statusColor
    var found: Boolean
    val mainActivity = activity
    if (mainActivity == null) return
    val window = mainActivity.window ?: return
    val barsHidden = this.barsHidden
    val darkUi = AppState.darkUi
    var changed = true
    if (barsHidden != darkUi) {
        this.barsHidden = darkUi
        found = true
    } else {
        found = false
    }
    val textColor = ColorUtil.editorTextColor()
    if (textColor != 0) {
        statusColor = ColorUtil.blendColors(statusColor, textColor)
    }
    // edge to edge on every supported Android version: the strips behind the bars are the body's own colours
    if (this.statusColor != statusColor) {
        this.statusColor = statusColor
        webBody?.topColor = statusColor
        found = true
    }
    if (naviColor != statusColor) {
        naviColor = statusColor
        webBody?.botColor = statusColor
    } else {
        changed = found
    }
    if (changed) {
        this.fullScreenSet = fullScreenSet
        post(Runnable { applyBarAppearance() })
    }
}

/**
 * The reader's own top bar (back, site name, buttons) lies over the top of the reading view, so the page's own 20 px
 * top padding left the title hidden behind it (2026-11-21: on Wikipedia only a "-" of "Switzerland - Wikipedia"
 * showed). Moves the content down by the part of the reader the bar covers. The browser's bars are hidden while
 * reading (2026-12-05), so only the reader's bar counts.
 */
internal fun DialogViewRead.fitUnderTopBar(attempt: Int = 0) {
    val web = page ?: return
    val bar = topBar ?: return
    web.postDelayed({
        // the reader fades in after loading: wait until it is on screen (up to ~2 s)
        if (!web.isShown || web.height <= 0) {
            if (attempt < 12 && page === web) fitUnderTopBar(attempt + 1)
            return@postDelayed
        }
        if (bar.height <= 0) return@postDelayed
        val w = IntArray(2)
        val b = IntArray(2)
        web.getLocationOnScreen(w)
        bar.getLocationOnScreen(b)
        // only a bar along the top edge of the reader
        if (b[1] > w[1] + bar.height) return@postDelayed
        val covered = (b[1] + bar.height - w[1]).coerceIn(0, web.height / 3)
        if (covered <= 0) return@postDelayed
        val css = Math.round(covered / web.resources.displayMetrics.density) + 20
        evalJsNow(web, "(function(){if(document.body)document.body.style.paddingTop='" + css + "px';})();", true)
    }, if (attempt == 0) 0L else 160L)
}

internal fun DialogViewRead.setReadHtml(innerHTML: String?) {
    val webReadTask = readTask ?: return
    webReadTask.startLoad(innerHTML)
}

internal fun DialogViewRead.loadPage(pageUrl: String?) {
    if (this.page != null) {
        val isHttp = isHttpUrl(pageUrl)
        val loadPending = this.loadPending
        if (isHttp) {
            if (loadPending) {
                this.loadPending = false
                this.page?.let { page ->
                    page.post(removeJsBridgeTask())
                    return
                }
                return
            }
            return
        }
        if (loadPending) {
            return
        }
        this.loadPending = true
        val page = this.page ?: return
        page.post(addJsBridgeTask())
    }
}

internal fun DialogViewRead.showCoverProgress() {
    val loadCover = this.loadCover ?: return
    coverLoading = false
    loadCover.showNow(true)
}
