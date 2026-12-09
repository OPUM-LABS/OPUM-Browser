package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.AppIntents.browserIntent
import ch.opumlabs.opumbrowser.main.FileNames.fileNumberSuffix
import ch.opumlabs.opumbrowser.main.UrlSites.comicSiteKind
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil
import android.webkit.WebView
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.content.Intent
import ch.opumlabs.opumbrowser.web.WebLoadTask
import android.webkit.WebChromeClient
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebVideoFrame
import android.webkit.WebChromeClient.CustomViewCallback
import ch.opumlabs.opumbrowser.web.WebVideoFull
import ch.opumlabs.opumbrowser.web.WebVideoImage
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.JsResult
import ch.opumlabs.opumbrowser.dialog.DialogPrompt
import android.webkit.PermissionRequest
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.graphics.Bitmap
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.ConsoleMessage
import ch.opumlabs.opumbrowser.main.UrlUtil

class BrowserChromeClient(val wa: WebViewActivity) : WebChromeClient() {

    private fun redrawTabLater() {
        val webViewActivity = wa
        val webTabBarAdapter = webViewActivity.tabsState.tabBar ?: return
        webTabBarAdapter.redrawAt(webTabBarAdapter.barPosOf(webViewActivity.currentTabIndex))
    }

    private fun checkPageHostTask(): Runnable {
        fun checkPageHostLaterStep(): Runnable {
            fun checkXHost() {
                val pageHost = wa.pageState.pageHost
                if (pageHost.isNullOrEmpty() || pageHost != "x.com") {
                    return
                }
                evalJs(wa.currentPage, "(function(){mySns(document);})();", false)
            }
            return Runnable {
                val webViewActivity = wa
                if (webViewActivity.bridgeState.snsFixApplied) {
                    evalJs(webViewActivity.currentPage, "(function(){mySns(document);})();", false)
                    val pageHost = wa.pageState.pageHost
                    if (pageHost.isNullOrEmpty() || (pageHost != "x.com")) return@Runnable
                    val handler = wa.mainHandler ?: return@Runnable
                    handler.postDelayed(Runnable { checkXHost() }, 1000L)
                }
            }
        }
        return Runnable {
            val adsChanged: Boolean
            val webViewActivity = wa
            val pageTitle = webViewActivity.pageState.pageTitle
            webViewActivity.pageState.pageTitle = null
            if (webViewActivity.dialogsState.nativeAppHostPage) {
                adsChanged = false
            } else {
                val pageHost = webViewActivity.pageState.pageHost
                if (pageHost.isNullOrEmpty() || pageHost.endsWith("pornoanne.com") || pageTitle.isNullOrEmpty() || !pageTitle.lowercase().contains("xhamster")
                ) {
                    adsChanged = false
                } else {
                    adsChanged = true
                    webViewActivity.dialogsState.nativeAppHostPage = true
                    webViewActivity.bridgeState.lastHamTag = null
                    val nativeHost = webViewActivity.pageState.pageHost
                    MainUtil.nativeHost = nativeHost
                    MainUtil.nativeHostBare = UrlUtil.stripHostPrefix(nativeHost)
                    webViewActivity.applySnsFixes()
                }
            }
            if (webViewActivity.bridgeState.snsFixApplied && !adsChanged) {
                val handler = webViewActivity.mainHandler
                if (handler == null) {
                    return@Runnable
                } else {
                    handler.postDelayed(checkPageHostLaterStep(), 1000L)
                }
            }
            webViewActivity.currentPage?.let { currentPage ->
                if ((adsChanged || !currentPage.blocking.adsRunning) && !webViewActivity.onStartPage && BrowserSettings.adsBlock.value) {
                    if (!adsChanged) {
                        currentPage.blocking.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, false)
                        return@Runnable
                    }
                    currentPage.setAdsChanged(adsChanged)
                    webViewActivity.currentPage?.blocking?.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, false)
                    webViewActivity.currentPage?.setAdsChanged(false)
                }
            }
        }
    }

    override fun onCloseWindow(webView: WebView?) {
        val webViewActivity = wa
        if (webView != null && webView == webViewActivity.pageState.popupPage) {
            webViewActivity.destroyPopupPage()
            return
        }
        val currentPage = webViewActivity.currentPage
        if (currentPage == null || currentPage.windowClosed || (currentPage != webView)) {
            return
        }
        webViewActivity.pageTabs.previewPrevTab()
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        var canTranslate = false
        var message: String? = null
        var refusedAt = 0
        var offset = 0
        var webBody: MyWebBody? = null
        var transState: TranslateState = TranslateState.IDLE
        val webViewActivity = wa
        if (webViewActivity.areaState.areaToolbar == null || consoleMessage == null) {
            transState = if (webViewActivity.isTranslateActive()) TranslateState.IDLE else webViewActivity.translateState.transState
            if (webViewActivity.isTranslateActive() || transState == TranslateState.DETECTING || transState == TranslateState.DETECTED) {
                canTranslate = false
            } else {
                canTranslate = !webViewActivity.translateState.transRequested
            }
            if (canTranslate && consoleMessage != null) {
                message = consoleMessage.message()
                refusedAt = message?.indexOf("Refused to load the s") ?: -1
                if (!message.isNullOrEmpty() && refusedAt != -1) {
                    offset = refusedAt + 21
                    if ((message.startsWith("cript", offset) || message.startsWith(
                            "tylesheet",
                            offset
                        )) && message.indexOf("translate", refusedAt + 27) != -1
                    ) {
                        webViewActivity.translateState.blocked()
                        webViewActivity.translateState.transLangCode = null
                        webViewActivity.translateState.transText = null
                        if (webViewActivity.currentPage != null) {
                            webViewActivity.pageState.webBody?.post(CheckTransTask(webViewActivity))
                        }
                    }
                }
            }
        } else {
            val consoleText = consoleMessage.message()
            if (consoleText.isNullOrEmpty() || !consoleText.startsWith("Uncaught") || consoleText.indexOf(
                    "borderRadius",
                    8
                ) == -1
            ) {
                if (webViewActivity.isTranslateActive()) {
                    canTranslate = false
                } else {
                    canTranslate = false
                }
                if (canTranslate) {
                    message = consoleMessage.message()
                    if (!message.isNullOrEmpty()) {
                        offset = refusedAt + 21
                        if (message.startsWith("cript", offset)) {
                            webViewActivity.translateState.blocked()
                            webViewActivity.translateState.transLangCode = null
                            webViewActivity.translateState.transText = null
                            if (webViewActivity.currentPage != null) {
                                webBody?.post(CheckTransTask(webViewActivity))
                            }
                        } else {
                            webViewActivity.translateState.blocked()
                            webViewActivity.translateState.transLangCode = null
                            webViewActivity.translateState.transText = null
                            if (webViewActivity.currentPage != null) {
                                webBody?.post(CheckTransTask(webViewActivity))
                            }
                        }
                    }
                }
            } else if (webViewActivity.areaState.areaToolbar != null && !webViewActivity.areaState.areaSelectBusy) {
                webViewActivity.startAreaSelect()
            }
        }
        return super.onConsoleMessage(consoleMessage)
    }

    override fun onCreateWindow(
        webView: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        message: Message?
    ): Boolean {
        val webViewActivity = wa
        if (webViewActivity.areaState.areaToolbar == null && !webViewActivity.isPaused && webViewActivity.dialogsState.loadDialogKind == 0 && webViewActivity.videoFrame == null && webViewActivity.dialogsState.popupBlockSnackbar == null && webViewActivity.dialogsState.popupMenuDialog == null && webViewActivity.pageState.pendingPage == null && !webViewActivity.pageState.popupWindowPending) {
            webViewActivity.pageState.popupWindowPending = true
            webViewActivity.pageState.popupLoadState = 0
            webViewActivity.pageState.popupUrl = null
            webViewActivity.pageState.popupHost = null
            webViewActivity.pageState.popupPending = false
            webViewActivity.webCoord?.let { webCoord ->
                webCoord.post { localChromeClientTask(webViewActivity, popupMessage = message) }
                return true
            }
        }
        return false
    }

    override fun onGeolocationPermissionsHidePrompt() {
        wa.closePermissionDialog()
        super.onGeolocationPermissionsHidePrompt()
    }

    override fun onGeolocationPermissionsShowPrompt(
        origin: String?,
        callback: GeolocationPermissions.Callback?
    ) {
        if (wa.handlePermissionRequest(null, origin, callback)) {
            return
        }
        super.onGeolocationPermissionsShowPrompt(origin, callback)
    }

    override fun onHideCustomView() {
        val webViewActivity = wa
        val webVideoFrame = webViewActivity.videoFrame
        val isInPip = webVideoFrame != null && webVideoFrame.isInPip()
        webViewActivity.pageVideo.exitVideoFrame()
        if (!isInPip || webViewActivity.pageState.onYouTube) return
        val context = webViewActivity.appContext ?: return
        val intent = browserIntent(context)
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        webViewActivity.startActivity(intent)
    }

    override fun onJsAlert(
        webView: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) {
            return false
        }
        val webViewActivity = wa
        if (webViewActivity.areaState.areaToolbar != null) {
            result.cancel()
            return true
        }
        if (message.isNullOrEmpty()) {
            result.confirm()
            return true
        }
        if (!message.isNullOrEmpty() && message.startsWith("sb:")) {
            if (message == "sb:ads_preview") {
                webViewActivity.showWebViewDialog(webViewActivity.pageState.pageUrl, 0, null, true)
            } else if (message == "sb:ads_open") {
                webViewActivity.pageState.adsDialogUrl = webViewActivity.pageState.pageUrl
                webViewActivity.pageState.adsAllowed = true
                webViewActivity.reloadPage()
            } else if (message == "sb:go_back") {
                webViewActivity.blockPageBack()
            } else if (message == "sb:ads_allow") {
                webViewActivity.allowBlockedSite()
            } else if (message == "sb:filter_settings") {
                ch.opumlabs.opumbrowser.ui.settings.settingsPageIntent(webViewActivity, ch.opumlabs.opumbrowser.ui.settings.SettingsPage.ADS, false, 0, null)?.let { webViewActivity.startActivity(it) }
            } else if (message == "sb:link_setting") {
                webViewActivity.onUrlLinkAction(11, webViewActivity.pageState.pageUrl, null)
            } else if (message.startsWith("sb:lang=")) {
                val alertText = if (message.length > 8) message.substring(8) else null
                if ("0" == alertText) {
                    webViewActivity.translateState.langCheckRunning = false
                    webViewActivity.checkPageLanguage(false)
                } else {
                    webViewActivity.runInBackground { autoTranslateCheck(webViewActivity, title = alertText) }
                }
            }
            result.confirm()
            return true
        }
        webViewActivity.showJsAlert(message, result)
        return true
    }

    override fun onJsConfirm(
        webView: WebView?,
        url: String?,
        message: String?,
        result: JsResult?
    ): Boolean {
        if (result == null) {
            return false
        }
        val webViewActivity = wa
        if (webViewActivity.areaState.areaToolbar != null) {
            result.cancel()
            return true
        }
        if (message.isNullOrEmpty()) {
            result.confirm()
            return true
        }
        webViewActivity.showJsAlert(message, result)
        return true
    }

    override fun onJsPrompt(
        webView: WebView?,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult?
    ): Boolean {
        if (result == null) {
            return false
        }
        val webViewActivity = wa
        if (webViewActivity.areaState.areaToolbar != null) {
            result.cancel()
            return true
        }
        if (message.isNullOrEmpty()) {
            result.confirm()
            return true
        }
        if (webViewActivity.isClosing) {
            return true
        }
        webViewActivity.dialogsState.promptDialog?.let { dialogPrompt ->
            dialogPrompt.dismiss()
            webViewActivity.dialogsState.promptDialog = null
        }
        val promptDialog = DialogPrompt(webViewActivity, message, defaultValue, result)
        webViewActivity.dialogsState.promptDialog = promptDialog
        promptDialog.setOnCancelListener(promptDialogCancelled(webViewActivity))
        webViewActivity.dialogsState.promptDialog?.setOnDismissListener(promptDialogDismissed(webViewActivity))
        return true
    }

    override fun onPermissionRequest(permissionRequest: PermissionRequest?) {
        if (wa.handlePermissionRequest(permissionRequest, null, null)) {
            return
        }
        super.onPermissionRequest(permissionRequest)
    }

    override fun onPermissionRequestCanceled(permissionRequest: PermissionRequest?) {
        wa.closePermissionDialog()
        super.onPermissionRequestCanceled(permissionRequest)
    }

    override fun onProgressChanged(webView: WebView?, done: Int) {
        var done = done
        val webViewActivity = wa
        if (webViewActivity.isSplitSidePage(webView)) return
        val currentPage = webViewActivity.currentPage ?: return
        if (currentPage.googleSearch && isGoogleSearch(webViewActivity.pageState.pageUrl)) {
            done = 100
        }
        webViewActivity.updatePageProgress(done)
        val loadDialogKind = webViewActivity.dialogsState.loadDialogKind
        if (loadDialogKind == 1 || loadDialogKind == 2) {
            WebLoadTask.instance().onProgress(done)
        }
    }

    override fun onReceivedIcon(webView: WebView?, bitmap: Bitmap?) {
        val webViewActivity = wa
        if (webViewActivity.isSplitSidePage(webView)) return
        webViewActivity.onPageIcon(webView, bitmap, webViewActivity.currentTabIndex, false)
    }

    override fun onReceivedTitle(webView: WebView?, title: String?) {
        val webViewActivity = wa
        if (webViewActivity.isSplitSidePage(webView)) { webViewActivity.noteSplitSidePage(webView); return }
        if (webViewActivity.currentPage == null || webView == null) {
            return
        }
        val url = webView.url
        if (url.isNullOrEmpty()) {
            return
        }
        val pageTitle = webViewActivity.pageTitleOf(webView, url)
        val webVideoFrame = webViewActivity.videoFrame
        if (webVideoFrame != null && webViewActivity.pageState.onYouTube) {
            webVideoFrame.setTitle(pageTitle)
        }
        if (!webViewActivity.onStartPage && PdfSettings.addrType.value == 2) {
            webViewActivity.pageBars.setBarAddress(pageTitle)
        }
        webViewActivity.tabItemAt(webViewActivity.currentTabIndex)?.let { tab ->
            tab.tabUrl = url
            tab.tabTitle = pageTitle
            tab.deskMode = webViewActivity.currentPage?.deskMode ?: tab.deskMode
            webViewActivity.pageTabs.loadTabItemAsync(tab)
            if (webViewActivity.tabsState.tabBar != null) {
                val webBody = webViewActivity.pageState.webBody
                if (webBody == null) {
                    return
                } else {
                    webBody.post { redrawTabLater() }
                }
            }
        }
        if (BrowserSettings.historyTime.value != 0 && (!SyncSettings.secretMode.value || SecretSettings.secretHist.value != 0L)) {
            if (START_URL == url) {
                return
            } else {
                webViewActivity.saveBookIcon(url, pageTitle, null, true, false)
            }
        }
        webViewActivity.pageState.pageTitle = pageTitle
        webViewActivity.runInBackground(checkPageHostTask())
    }

    override fun onShowCustomView(view: View?, customViewCallback: CustomViewCallback?) {
        val webVideoImage: WebVideoFrame?
        if (view != null) {
            val webViewActivity = wa
            if (webViewActivity.videoFrame != null) {
                if (customViewCallback != null) {
                    customViewCallback.onCustomViewHidden()
                    return
                }
                return
            }
            if (webViewActivity.currentPage != null) {
                // the job is the "entering video" state from here; its steps wait until the video view is shown
                val videoShown = kotlinx.coroutines.CompletableDeferred<Unit>()
                webViewActivity.videoState.videoEnterJob = webViewActivity.startJob { webViewActivity.pageVideo.enterVideoSteps(videoShown) }
                webViewActivity.videoState.videoExitDark = AppState.darkUi
                webViewActivity.videoState.videoMode = VideoSource.PAGE
                val pageHost = webViewActivity.pageState.pageHost
                if (pageHost.isNullOrEmpty()) {
                    webViewActivity.videoState.videoMode = VideoSource.LOCAL
                } else {
                    val lowerCase = pageHost.lowercase()
                    if (lowerCase.contains("youtube")) {
                        webViewActivity.videoState.videoMode = VideoSource.YOUTUBE
                    } else if (lowerCase.endsWith("instagram.com")) {
                        webViewActivity.videoState.videoMode = VideoSource.INSTAGRAM
                    } else {
                        val numberSuffix = fileNumberSuffix(lowerCase)
                        if (!numberSuffix.isNullOrEmpty() && (comicSiteKind(numberSuffix) != 0 || numberSuffix.endsWith("atmegame.com"))) {
                            webViewActivity.videoState.videoMode = VideoSource.IMAGE_SITE
                        }
                    }
                }
                val videoMode = webViewActivity.videoState.videoMode
                if (videoMode == VideoSource.IMAGE_SITE || videoMode == VideoSource.INSTAGRAM) {
                    webVideoImage = WebVideoImage(webViewActivity)
                    webViewActivity.videoFrame = webVideoImage
                } else {
                    webVideoImage = WebVideoFull(webViewActivity)
                    webViewActivity.videoFrame = webVideoImage
                }
                webVideoImage.showVideo(
                    webViewActivity,
                    webViewActivity.pageState.webBody,
                    webViewActivity.currentPage,
                    webViewActivity.pageState.pageUrl,
                    webViewActivity.videoState.videoMode,
                    view,
                    customViewCallback
                )
                if (webViewActivity.videoState.pipOnFull && webVideoImage is WebVideoFull) {
                    webViewActivity.videoState.pipOnFull = false
                    webVideoImage.pipOnReady = true
                }
                videoShown.complete(Unit)
            }
        }
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
    ): Boolean {
        val webViewActivity = wa
        webViewActivity.pageState.valueCallback = filePathCallback
        webViewActivity.pageState.fileChooserParams = fileChooserParams
        val webCoord = webViewActivity.webCoord ?: return true
        webCoord.post { fileChooserStart(webViewActivity) }
        return true
    }
}
