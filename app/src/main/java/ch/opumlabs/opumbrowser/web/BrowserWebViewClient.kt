package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.TextFormat.indexOfWord
import ch.opumlabs.opumbrowser.main.UrlSites.isFilmizle
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.FileNames.extOf
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeUrl
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomi
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeIdOf
import ch.opumlabs.opumbrowser.main.FileNames.parentPathOf
import ch.opumlabs.opumbrowser.main.MainUtil.instaAid
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeShorts
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlSites.isPhnGif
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
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleHome
import ch.opumlabs.opumbrowser.main.StreamUtil.userFontResponse
import ch.opumlabs.opumbrowser.main.MainUrl.isMediaUrl
import ch.opumlabs.opumbrowser.main.MainUrl.isSubtitleUrl
import ch.opumlabs.opumbrowser.main.FileNames.mimeForPath
import ch.opumlabs.opumbrowser.main.MainUrl.streamKeyIndex
import ch.opumlabs.opumbrowser.main.MainUrl.mediaExts
import ch.opumlabs.opumbrowser.main.MainUrl.innerHttpUrl
import ch.opumlabs.opumbrowser.main.MainUrl.findHttpUrl
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.net.http.SslError
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.dialog.DialogEditAuth
import ch.opumlabs.opumbrowser.main.MainUrl
import android.graphics.Bitmap
import android.webkit.HttpAuthHandler
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.MainUrl.MedItem
import java.lang.Exception
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.isSegmentUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.isVkVideoPage

class BrowserWebViewClient(val wa: WebViewActivity) : WebViewClient() {

    private fun pageStartedStep() {
        val webViewActivity = wa
        webViewActivity.applyPageStyle()
        val page: WebNestView? = if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value) webViewActivity.currentPage else null
        if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value && page != null) {
            page.blocking.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost)
        }
        flushCookies(webViewActivity.appContext, false)
        webViewActivity.hidePageOverlays(false)
        webViewActivity.injectUserScripts(false)
    }

    private fun applyPageStyleTask() {
        val webViewActivity = wa
        webViewActivity.applyPageStyle()
        val page: WebNestView? = if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value) webViewActivity.currentPage else null
        if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value && page != null) {
            page.blocking.startAdsClean(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost)
        }
        flushCookies(webViewActivity.appContext, false)
        webViewActivity.injectUserScripts(true)
    }

    private fun pageFinishedStep(): Runnable {
        fun checkSavePasswordStep() {
            val webViewActivity = wa
            webViewActivity.checkSavePassword()
            val activity = wa
            activity.mainHandler?.post { localWebViewClientTask(activity) }
            val act = wa
            val pageUrl = act.pageState.pageUrl
            if (act.pageState.videoCheckStarted || pageUrl.isNullOrEmpty() || pageUrl == act.pageState.lastVideoCheckPage) {
                return
            }
            act.pageState.videoCheckStarted = true
            act.pageState.lastVideoCheckPage = pageUrl
            act.mainHandler?.post { clearPageCacheTask(act) }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.pageTabs.finishTabFrameAnim()
            // saved addresses: watch the page's forms, offer the fill bar on an address form (AddressFill)
            webViewActivity.checkAddressForm()
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { checkSavePasswordStep() }
        }
    }

    private fun applyPageStyleAgain() {
        val webViewActivity = wa
        webViewActivity.applyPageStyle()
    }

    private fun sslErrorTask(sslErrorHandler: SslErrorHandler?, sslError: SslError?, view: WebView?): Runnable {
        return Runnable {
            val webViewActivity = wa
            var sslErrorHandler = sslErrorHandler
            // The page that hit the error (the other half of a split too), not whichever page has the focus
            // (2026-12-17 review: the warning covered the focused half and its Continue let the other half's load through).
            val page = view as? WebNestView ?: webViewActivity.currentPage
            // a picture or script of another host: it just fails, no full warning over the page (only the page itself,
            // or where it is going, may ask for Continue)
            val errorHost = hostOf(sslError?.url, false)
            val pageHosts = listOf(view?.url, page?.blocking?.mainRequestUrl, page?.blocking?.ownUrl).map { hostOf(it, false) }
            if (!errorHost.isNullOrEmpty() && pageHosts.none { it == errorHost }) {
                sslErrorHandler?.cancel()
                return@Runnable
            }
            // "Block sites with certificate errors": the site is not opened, but the warning still says why (no Continue)
            if (sslErrorHandler != null && PdfSettings.blockSsl.value) {
                sslErrorHandler.cancel()
                sslErrorHandler = null
            }
            if (sslErrorHandler != null) {
                // errors other than date/expiry/untrusted/invalid (a host mismatch): https pages are not opened
                val dateOrTrustError = sslError != null && sslError.primaryError in intArrayOf(
                    SslError.SSL_NOTYETVALID, SslError.SSL_EXPIRED, SslError.SSL_UNTRUSTED, SslError.SSL_DATE_INVALID, SslError.SSL_INVALID
                )
                if (!dateOrTrustError) {
                    val url = view?.url
                    if (!url.isNullOrEmpty() && url.startsWith("https://")) {
                        sslErrorHandler.cancel()
                        // the page itself: the warning says why, without Continue (a blank page with a lock before,
                        // 2026-12-10); a picture or script of another site already failed above
                        sslErrorHandler = null
                    }
                }
            }
            val currentPage = page ?: return@Runnable
            if (currentPage === webViewActivity.currentPage) {
                webViewActivity.finishProgress()
                webViewActivity.barsState.barScroll?.setExpanded(true)
            }
            currentPage.removeCrashView(null)
            currentPage.errors.sslShown = true
            if (currentPage.errors.sslView != null) {
                currentPage.showSslError(sslErrorHandler, sslError)
            } else {
                currentPage.errors.sslHandlerIn = sslErrorHandler
                currentPage.errors.sslErrorIn = sslError
                currentPage.uiHandler?.post { currentPage.removeSslViewTask() }
            }
            webViewActivity.pageBars.updateBarBehavior()
        }
    }

    private fun restoreScale() {
        val webViewActivity = wa
        webViewActivity.pageState.lastScale = webViewActivity.pageState.pageScale
        evalJs(
            webViewActivity.currentPage,
            "document.body.style.width=(window.visualViewport!=undefined?window.visualViewport.width:window.innerWidth)+'px';",
            false
        )
    }

    private fun finishTabFrameAnim() {
        val webViewActivity = wa
        webViewActivity.pageTabs.finishTabFrameAnim()
    }

    override fun doUpdateVisitedHistory(webView: WebView?, url: String?, isReload: Boolean) {
        (webView as? WebNestView)?.let { page -> page.historyVisited(); page.blocking.ownUrl = url }
        if (wa.isSplitSidePage(webView)) { wa.noteSplitSidePage(webView); return }
        val newVideo: kotlin.Boolean
        val webViewActivity = wa
        if (webViewActivity.currentPage != null) {
            val samePage = sameObject(webViewActivity.pageState.pageUrl, url)
            if (samePage) {
                newVideo = false
            } else {
                var youTubeId: String? = null
                if (isYouTubeUrl(url) && isYouTubeWatch(url) && !isYouTubeShorts(url)) {
                    youTubeId = youTubeIdOf(url)
                }
                newVideo =
                    !(youTubeId.isNullOrEmpty() || youTubeId == webViewActivity.pageState.videoPageUrl)
                webViewActivity.pageState.videoPageUrl = youTubeId
            }
            webViewActivity.loadPageUrl(url, true, false)
            if (webViewActivity.pageState.onYouTube) {
                if (newVideo) {
                    webViewActivity.pauseWebDestroy()
                    webViewActivity.currentPage?.let { currentPage ->
                        currentPage.reload()
                        return
                    }
                    return
                }
                if (webViewActivity.videoFrame == null) {
                    webViewActivity.pageVideo.retryVideoRate()
                }
                if (samePage) {
                    return
                }
            }
            webViewActivity.runInBackground(Runnable { applyPageStyleAgain() })
            if (webViewActivity.pageState.passwordCheckDone) {
                return
            }
            webViewActivity.pageState.passwordCheckDone = true
            webViewActivity.checkSavePassword()
        }
    }

    override fun onPageCommitVisible(webView: WebView?, url: String?) {
        super.onPageCommitVisible(webView, url)
        if (wa.isSplitSidePage(webView)) return
        val handler = wa.mainHandler ?: return
        handler.post { finishTabFrameAnim() }
    }

    override fun onPageFinished(webView: WebView?, url: String?) {
        var url = url
        val webViewActivity = wa
        // a page released to save memory scrolls back to where it was
        (webView as? WebNestView)?.restoreScrollIfPending()
        // the other half of a split: its tab notes the page, the bars stay with the focused half
        if (webViewActivity.isSplitSidePage(webView)) {
            (webView as? WebNestView)?.loading = false
            webViewActivity.noteSplitSidePage(webView)
            return
        }
        ReloadCover.pageFinished(webView)
        if (webViewActivity.currentPage == null) {
            webViewActivity.resumeWebDestroy()
            return
        }
        webViewActivity.syncJsBridge(webView, url)
        val overrideUrl = webViewActivity.miscState.overrideUrl
        webViewActivity.miscState.overrideUrl = null
        if (!overrideUrl.isNullOrEmpty() && overrideUrl == url && webViewActivity.isFreshPage()) {
            webViewActivity.goBackPage(null)
            webViewActivity.resumeWebDestroy()
            return
        }
        webViewActivity.pauseWebDestroy()
        if (webViewActivity.pageState.hasRealPage && "about:blank" == url) {
            url = webViewActivity.pageState.pageUrl
            val progress = webViewActivity.currentPage?.progress ?: 0
            if (progress > 0) {
                webViewActivity.updatePageProgress(max(progress, 50))
            }
        } else {
            webViewActivity.pageState.hasRealPage = false
        }
        webViewActivity.loadPageUrl(url, true, false)
        TabSnapshot.afterLoad(webViewActivity)
        val currentPage = webViewActivity.currentPage ?: return
        currentPage.googleSearch = isGoogleSearch(url)
        currentPage.loading = false
        webViewActivity.currentPage?.blocking?.resetBlockCounts(webViewActivity.pageState.pageUrl)
        val page: WebNestView? = if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value) webViewActivity.currentPage else null
        if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value && page != null) {
            page.blocking.setAdsRunning(true)
        }
        webViewActivity.runInBackground { applyPageStyleTask() }
        if (webViewActivity.videoFrame == null && BrowserSettings.enableJs.value) {
            webViewActivity.currentPage?.applyJsBlock(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, true)
        }
        val loadDialogKind = webViewActivity.dialogsState.loadDialogKind
        if (loadDialogKind == 1 || loadDialogKind == 2) {
            val webLoadTask: WebLoadTask = WebLoadTask.instance()
            if (webLoadTask.loadWeb != null) {
                webLoadTask.loadState = 2
                webLoadTask.taskListener?.onStopped()
            }
        }
        val handler = webViewActivity.mainHandler ?: return
        handler.post(pageFinishedStep())
        webViewActivity.showHighlights()
        if (!webViewActivity.pageState.siteFixMainFrame) return
        val webPage = webViewActivity.currentPage ?: return
        evalJs(
            webPage,
            "(function(){var tag='onCheckReddit';var val=0;var ele=document.querySelector(\"shreddit-player,shreddit-embed\");if(ele){val=1;}android.onJsResult(tag,val);})();",
            false
        )
    }

    override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
        var url = url
        val webViewActivity = wa
        // a new load: the network error page of the one before goes (it comes back if this one fails too)
        (webView as? WebNestView)?.let { page -> page.removeNetError(); page.blocking.ownUrl = url }
        webViewActivity.videoState.videoCheckUrl = null
        // a new page: the fill bar of the page before goes
        // a new page: the fill bar of the page before goes, and the login check runs again (a reload of the same
        // address is a new page too, with its own form)
        if (webView === webViewActivity.currentPage) {
            webViewActivity.closeLoginFillBar(pageStart = true)
            webViewActivity.securityState.lockCheckedUrl = null
            webViewActivity.floatingState.addrOfferedUrl = null
        }
        // Android's autofill in this page or not, as the password manager choice says
        PassManager.applyAutofill(webView)
        if (webViewActivity.isSplitSidePage(webView)) {
            // the other half of a split: its own page state only, the bars stay with the focused half
            webViewActivity.syncJsBridge(webView, url)
            (webView as? WebNestView)?.let { page ->
                page.googleSearch = false
                page.loading = true
                page.blocking.blockUrl = null
                page.blocking.adsBlocked = 0
                page.blocking.popsBlocked = 0
            }
            webViewActivity.noteSplitSidePage(webView)
            return
        }
        if (webViewActivity.currentPage != null) {
            webViewActivity.syncJsBridge(webView, url)
            webViewActivity.miscState.overrideUrl = null
            webViewActivity.pauseWebDestroy()
            if (webViewActivity.pageState.hasRealPage && "about:blank" == url) {
                url = webViewActivity.pageState.pageUrl
                val progress = webViewActivity.currentPage?.progress ?: 0
                if (progress > 0) {
                    webViewActivity.updatePageProgress(max(progress, 50))
                }
            } else {
                webViewActivity.pageState.hasRealPage = false
            }
            webViewActivity.loadPageUrl(url, false, true)
            val currentPage = webViewActivity.currentPage ?: return
            currentPage.googleSearch = false
            currentPage.loading = true
            currentPage.blocking.blockUrl = null
            currentPage.blocking.adsBlocked = 0
            currentPage.blocking.popsBlocked = 0
            if (!webViewActivity.onStartPage && BrowserSettings.adsBlock.value) {
                currentPage.blocking.setAdsRunning(true)
            }
            webViewActivity.runInBackground { pageStartedStep() }
            if (webViewActivity.videoFrame == null && BrowserSettings.enableJs.value) {
                webViewActivity.currentPage?.applyJsBlock(webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost, false)
            }
            val loadDialogKind = webViewActivity.dialogsState.loadDialogKind
            if (loadDialogKind == 1 || loadDialogKind == 2) {
                WebLoadTask.instance().onProgress(0)
            }
        }
    }

    override fun onReceivedError(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?,
        webResourceError: WebResourceError?
    ) {
        super.onReceivedError(webView, webResourceRequest, webResourceError)
        if (wa.currentPage == null || webResourceError == null) {
            return
        }
        WebLoadTask.instance().checkNetError(webResourceError.errorCode)
        if (webResourceRequest?.isForMainFrame == true) {
            ch.opumlabs.opumbrowser.ui.game.IbexOffer.onMainFrameError(wa, webView as? WebNestView, webResourceError.errorCode)
            // our own page with the likely cause (local network permission, mobile data, DNS ...) over WebView's
            val pageUrl = webResourceRequest.url?.toString()
            val description = webResourceError.description?.toString()
            if (pageUrl != null && (pageUrl.startsWith("http://") || pageUrl.startsWith("https://")) &&
                ch.opumlabs.opumbrowser.net.NetDiag.isNetworkError(webResourceError.errorCode, description)
            ) {
                (webView as? WebNestView)?.showNetError(pageUrl, webResourceError.errorCode, description)
            }
        }
    }

    override fun onReceivedHttpAuthRequest(
        webView: WebView?,
        httpAuthHandler: HttpAuthHandler?,
        host: String?,
        realm: String?
    ) {
        val webViewActivity = wa
        if (webViewActivity.isClosing) {
            return
        }
        webViewActivity.dialogsState.editAuthDialog?.let { dialogEditAuth ->
            dialogEditAuth.dismiss()
            webViewActivity.dialogsState.editAuthDialog = null
        }
        val editAuthDialog = DialogEditAuth(webViewActivity, httpAuthHandler, host, realm)
        webViewActivity.dialogsState.editAuthDialog = editAuthDialog
        editAuthDialog.setOnDismissListener(editAuthDialogDismissed(webViewActivity))
    }

    override fun onReceivedSslError(
        webView: WebView?,
        sslErrorHandler: SslErrorHandler?,
        sslError: SslError?
    ) {
        val handler = wa.mainHandler ?: return
        handler.post(
            sslErrorTask(
                sslErrorHandler,
                sslError,
                webView
            )
        )
    }

    override fun onRenderProcessGone(
        webView: WebView?,
        renderProcessGoneDetail: RenderProcessGoneDetail?
    ): kotlin.Boolean {
        onPageRenderGone(webView, renderProcessGoneDetail)
        return true
    }

    override fun onScaleChanged(webView: WebView?, oldScale: Float, newScale: Float) {
        val webViewActivity = wa
        if (webViewActivity.isSplitSidePage(webView)) return
        webViewActivity.pageState.pinchActive = false
        if (ZtwoSettings.webScale.value != 2 || webViewActivity.pageState.pageClientBusy) {
            return
        }
        webViewActivity.pageState.pageScale = newScale
        if (abs(newScale - webViewActivity.pageState.lastScale) <= 0.01f || webViewActivity.currentPage == null) return
        val webBody = webViewActivity.pageState.webBody ?: return
        webViewActivity.pageState.pageClientJob = webViewActivity.startJob {
            kotlinx.coroutines.delay(100L)
            restoreScale()
        }
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val activity = wa
        if (activity.currentPage != null && request != null && request.url != null) {
            val requestUrl = request.url.toString()
            // the other half of a split: its own address decides what is blocked, not the focused half's
            val side = (view as? WebNestView)?.takeIf { it !== activity.currentPage && activity.isSplitSidePage(it) }
            if (side != null && request.isForMainFrame) side.blocking.ownUrl = requestUrl
            ch.opumlabs.opumbrowser.web.filter.UboFilter.notePage(if (side != null) side.blocking.ownUrl else activity.pageState.pageUrl)
            if (request.isForMainFrame() && view is WebNestView) {
                view.uboCosmetic?.topUrl = requestUrl
                view.blocking.mainRequestUrl = requestUrl
            }
            // the bridge follows the page itself, not each picture or script it loads (an http:// picture on an
            // https:// page took the bridge away until the next request put it back, all off the main thread)
            if (request.isForMainFrame) activity.syncJsBridge(view, requestUrl)
            activity.currentPage?.let { currentPage ->
                currentPage.blocking.resetBlockCounts(activity.pageState.pageUrl)
                if (ZoneSettings.userFont.value) {
                    val fontResponse = userFontResponse(activity.appContext, requestUrl)
                    if (fontResponse != null) {
                        return fontResponse
                    }
                }

                if (side != null) {
                    filterSidePage(activity, side, request, requestUrl)?.let { return it }
                } else {
                    val sameAdsPage = sameObject(activity.pageState.adsDialogUrl, activity.pageState.pageUrl)
                    if (!sameAdsPage) {
                        val pageUrl = activity.pageState.pageUrl
                        activity.pageState.adsDialogUrl = pageUrl
                        if (BrowserSettings.adsBlock.value) {
                            if (START_URL == pageUrl) {
                                activity.pageState.adsAllowed = true
                            } else {
                                activity.pageState.adsAllowed = DataBookAds.instance(activity.appContext).hasSiteOf(activity.pageState.pageUrl, activity.pageState.pageHost)
                            }
                        } else {
                            activity.pageState.adsAllowed = true
                        }

                        activity.pageState.siteFixModeNow = activity.siteFixModeFor(activity.pageState.pageHost)
                    }

                    if (activity.pageState.siteFixModeNow == 1 && request.isForMainFrame()) {
                        activity.pageState.siteFixMainFrame = true
                    }

                    if (!activity.pageState.adsAllowed) {
                        val pageUrl = activity.pageState.pageUrl
                        val pageHost = activity.pageState.pageHost
                        val siteFixModeNow = activity.pageState.siteFixModeNow
                        val webClean = activity.miscState.webClean
                        val blockResponse: WebResourceResponse?
                        if (webClean == null) {
                            blockResponse = null
                        } else {
                            blockResponse = webClean.intercept(activity.appContext, view, request, pageUrl, pageHost, requestUrl, siteFixModeNow)
                        }

                        if (blockResponse != null) {
                            activity.addBlockCount(1, false)
                            return blockResponse
                        }
                    } else {
                        val siteFixModeNow = activity.pageState.siteFixModeNow
                        if (siteFixModeNow != 0) {
                            return WebClean.blockPageResponse(activity.appContext, request, requestUrl, siteFixModeNow)
                        }
                    }
                }

                val mediaUrl = detectMediaUrl(activity, request, requestUrl)
                if (!mediaUrl.isNullOrEmpty()) {
                    activity.pageVideo.findPageVideos(mediaUrl, activity.refererForRequest(mediaUrl, request), null, null)
                }
            }
        }

        return null
    }

    /**
     * The Web Filter for a request of the other half of a split ([side]): its own site's allow-list entry, rules and block
     * count. It used to be judged as a part of the focused half's page: beside the start page or an allowed site nothing
     * was blocked in it (2026-12-13).
     */
    private fun filterSidePage(activity: WebViewActivity, side: WebNestView, request: WebResourceRequest, requestUrl: String): WebResourceResponse? {
        val url = side.blocking.ownUrl
        val host = hostOfUrl(url, true)
        side.blocking.resetBlockCounts(url)
        val siteFixMode = activity.siteFixModeFor(host)
        val allowed = !BrowserSettings.adsBlock.value || START_URL == url || DataBookAds.instance(activity.appContext).hasSiteOf(url, host)
        if (allowed) return if (siteFixMode != 0) WebClean.blockPageResponse(activity.appContext, request, requestUrl, siteFixMode) else null
        val response = activity.miscState.webClean?.intercept(activity.appContext, side, request, url, host, requestUrl, siteFixMode) ?: return null
        side.blocking.adsBlocked++
        return response
    }

    /**
     * Looks for a video (or a subtitle) in a request the page makes. Returns the address to offer for download, with a
     * prefix that says how to read it (m3fake:, tsfake:, kakao1:, …), or null. Some kinds are handed on directly.
     */
    private fun detectMediaUrl(activity: WebViewActivity, request: WebResourceRequest, requestUrl: String): String? {
        if (activity.videoFrame != null) return null
        val currentPage = activity.currentPage ?: return null
        if (currentPage.media.hasM3u8 && currentPage.media.videoState > 9) return null

        val pageHost = activity.pageState.pageHost
        if (pageHost.isNullOrEmpty()
            || isYouTubeHost(pageHost)
            || pageHost.endsWith("facebook.com")
            || pageHost == "x.com"
            || pageHost.endsWith("reddit.com")
            || pageHost.endsWith("tiktok.com")
            || pageHost.endsWith("giphy.com")
            || pageHost.endsWith("yandex.ru")
        ) {
            return null
        }

        if (pageHost.endsWith("instagram.com")) {
            loadInstaAppId(activity, request, requestUrl)
            return null
        }
        if (WebViewActivity.isVkVideoPage(pageHost, activity.pageState.pageUrl)) return null
        if (pageHost == "fonts.google.com" && requestUrl.startsWith("https://fonts.google.com/download/list?family=")) {
            activity.webCoord?.post { wa.pageVideo.showVideoDownDialog(pageUrl = requestUrl) }
            return null
        }
        if (isGoogleHome(pageHost) || !URLUtil.isNetworkUrl(requestUrl)) return null
        val requestHost = hostOf(requestUrl, false)
        if (requestHost.isNullOrEmpty() || isYouTubeHost(requestHost)) return null

        // sites with their own way of serving video
        when {
            pageHost.endsWith("pornhub.com") -> {
                if (activity.bridgeState.videoQualitiesFound) return null
                return if (isMediaUrl(requestUrl, true) || isPhnGif(requestUrl)) requestUrl else null
            }
            pageHost.endsWith("pinterest.com") -> {
                if (requestUrl.endsWith("_audio.m3u8")) return null
                return if (isMediaUrl(requestUrl, true) || isSubtitleUrl(requestUrl)) requestUrl else null
            }
            pageHost.endsWith("kakao.com") -> {
                if (requestUrl.contains(".mpd") && !requestUrl.contains("/cenc/")) return "kakao1:$requestUrl"
                if (requestUrl.contains("/seeking.mp4")) return null
            }
            pageHost.endsWith("dzen.ru") ->
                return if (requestUrl.contains(".mpd") && !requestUrl.contains("&json_preview")) "dzen1:$requestUrl" else null
            // Vimeo's player loads one HLS master list (playlist.m3u8; its media.m3u8 parts are left out), older
            // players a master.json. DRM videos come as playlist.mpd under /drm/: neither our player nor a download can
            // open those, so they get no video button.
            pageHost.endsWith("vimeo.com") -> return when {
                requestUrl.contains("/master.json") -> "vimeo1:$requestUrl"
                requestUrl.contains("/playlist.m3u8") -> requestUrl
                else -> null
            }
            pageHost.contains("tvwiki") || pageHost.contains("tvmon") -> {
                if (requestUrl.contains(".html")) return "m3fake:$requestUrl"
                if (!activity.pageState.segmentsFound && activity.videoFrame == null) {
                    val split = activity.urlSplitIndex(pageHost, requestUrl)
                    if (split > 0 && WebViewActivity.isSegmentUrl(split, requestUrl)) {
                        return if (activity.pageState.segmentsFound) null else startSegments(activity, "tsfake:$requestUrl")
                    }
                }
            }
            isFilmizle(pageHost) -> filmizleUrl(requestUrl, requestHost)?.let { return it }
        }

        if (requestUrl.endsWith(".aaa")) {
            return if (activity.pageState.segmentsFound) null else startSegments(activity, "tsfake:$requestUrl")
        }

        if (requestUrl.endsWith(".ts") || requestUrl.contains(".ts?")) {
            // a plain transport stream
            if (activity.pageState.segmentsFound) return null
            startSegments(activity, null)
            val page = activity.currentPage
            return if (page != null && !page.media.hasM3u8) "tsfile:$requestUrl" else null
        }

        // numbered segments: the same address with only the number changing
        var splitPos = 0
        var segment = 0
        if (!activity.pageState.segmentsFound && activity.videoFrame == null) {
            splitPos = activity.urlSplitIndex(pageHost, requestUrl)
            if (splitPos > 0) {
                segment = segmentKind(activity, splitPos, requestUrl)
                if (segment == 2) {
                    startSegments(activity, null)
                    val referer = activity.refererForRequest(requestUrl, request)
                    activity.runInBackground { fakeTsCheck(wa, url = requestUrl, page = referer) }
                    return null
                }
            }
        }

        queryMediaItem(requestUrl, requestHost)?.let { medItem ->
            val first = medItem.first
            if (!first.isNullOrEmpty()) {
                activity.pageVideo.findPageVideos(first, activity.refererForRequest(first, request), medItem.second, null)
            }
            return null
        }

        if (isSubtitleUrl(requestUrl)) return requestUrl
        val headers = try {
            request.requestHeaders
        } catch (_: Exception) {
            null
        }
        if (headers != null && rangeRequestIsMedia(headers, pageHost, requestUrl, requestHost)) {
            return "m3fake:$requestUrl"
        }
        // a numbered page ("…/12.html"): a playlist split into pages
        if (segment == 1) {
            val nameStart = requestUrl.lastIndexOf('/', splitPos) + 1
            if (nameStart > 1 && splitPos - nameStart in 1..4) return "m3fake:$requestUrl"
        }
        return null
    }

    /** Segments were found on this page: start a new list. Returns [mediaUrl] for the caller to pass on. */
    private fun startSegments(activity: WebViewActivity, mediaUrl: String?): String? {
        val state = activity.dialogsState
        activity.pageState.segmentsFound = true
        activity.pageState.segmentLengths = null
        activity.pageState.segmentSplits = null
        activity.pageState.segmentExts = null
        return mediaUrl
    }

    /** Filmizle players load the video from an extension-less path on an "m…" subdomain. */
    private fun filmizleUrl(requestUrl: String, requestHost: String): String? {
        if (requestUrl.isEmpty() || requestUrl.endsWith("a1") || requestUrl.endsWith("a2")) return null
        val hostLength = requestHost.length
        val pathStart = hostLength + 3
        if (pathStart >= requestUrl.length || !requestUrl.startsWith("m", hostLength + 1)
            || !requestUrl.startsWith("/", pathStart) || requestHost.contains("google")
        ) {
            return null
        }
        val parentPath = parentPathOf(null, requestUrl)
        if (parentPath == null || parentPath.length < 10) return null
        return if (extOf(requestUrl) == null || mimeForPath(requestUrl).isNullOrEmpty()) "izle:$requestUrl" else null
    }

    /** Instagram's API needs the app id the page sends: remember it once it is seen. */
    private fun loadInstaAppId(activity: WebViewActivity, request: WebResourceRequest, requestUrl: String) {
        val state = activity.dialogsState
        if (activity.bridgeState.instaIdLoaded) return
        if (activity.bridgeState.instaAppId.isNullOrEmpty()) {
            activity.bridgeState.instaAppId = instaAid
        }
        val headerName = activity.bridgeState.instaAppId
        var found = false
        if (!headerName.isNullOrEmpty() && requestUrl.startsWith("https://www.instagram.com/api")) {
            try {
                val appId = request.requestHeaders?.get(headerName)
                if (!appId.isNullOrEmpty()) {
                    MainApp.from(activity.appContext)?.instaAppId = appId
                    found = true
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityDialogsHandlers.loadInstaAppId", e)
            }
        }
        activity.bridgeState.instaIdLoaded = found
    }

    /**
     * What the request at [split] (the end of its number) is: 2 = a segment of a list already seen,
     * 1 = a numbered page, 0 = anything else. A new segment pattern is remembered.
     */
    private fun segmentKind(activity: WebViewActivity, split: Int, requestUrl: String): Int {
        val extStart = split + 1
        if (requestUrl.startsWith("m4s", extStart) || requestUrl.startsWith("m4a", extStart)) return 0
        fun digit(at: Int) = requestUrl.getOrNull(at)?.let { it in '0'..'9' } == true

        val kind: Int
        if (requestUrl.startsWith("html", extStart)) {
            if (!digit(split - 3) || !digit(split - 2) || !digit(split - 1)) return 1
            kind = 1
        } else {
            val segmentUrl = try {
                WebViewActivity.isSegmentUrl(split, requestUrl)
            } catch (_: Exception) {
                return 0
            }
            if (!segmentUrl && (requestUrl.getOrNull(split - 3) != '0' || requestUrl.getOrNull(split - 2) != '0' || !digit(split - 1))) {
                return 0
            }
            kind = 0
        }

        // the extension (letters only, at most 5) tells the lists apart
        val scanEnd = min(split + 6, requestUrl.length)
        var extLength = 0
        for (pos in extStart until scanEnd) {
            if (requestUrl[pos] !in 'a'..'z') break
            extLength++
        }
        if (extLength == 0) return kind
        val ext = requestUrl.substring(extStart, extStart + extLength)

        val state = activity.dialogsState
        val lengths = activity.pageState.segmentLengths
        val splits = activity.pageState.segmentSplits
        val exts = activity.pageState.segmentExts
        if (lengths != null) {
            for (slot in lengths.indices) {
                try {
                    if (lengths[slot] == requestUrl.length && splits?.get(slot) == split && exts?.get(slot) == ext) return 2
                } catch (_: Exception) {
                    break
                }
            }
        }
        try {
            if (lengths == null) {
                activity.pageState.segmentLengths = arrayListOf(requestUrl.length)
                activity.pageState.segmentSplits = arrayListOf(split)
                activity.pageState.segmentExts = arrayListOf(ext)
            } else {
                lengths.add(requestUrl.length)
                splits?.add(split)
                exts?.add(ext)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.digit", e)
        }
        return kind
    }

    /** A video named in the request's address: the address itself, or one passed in its query. */
    private fun queryMediaItem(requestUrl: String, requestHost: String): MedItem? = try {
        val length = requestUrl.length
        val query = requestUrl.indexOf('?')
        when {
            length == 0 -> null
            query < 0 -> if (isMediaUrl(requestUrl, true)) MedItem(requestUrl, null) else null
            else -> {
                val queryStart = query + 1
                if (requestUrl.indexOf("http", queryStart) < queryStart) {
                    // no address in the query
                    when {
                        isMediaUrl(requestUrl, true) -> MedItem(requestUrl, null)
                        streamKeyIndex(queryStart, requestUrl) >= queryStart -> MedItem("m3fake:$requestUrl", null)
                        else -> null
                    }
                } else {
                    val inner = innerMediaUrl(requestUrl, queryStart)
                    if (!inner.isNullOrEmpty()) {
                        MedItem(inner, findHttpUrl(length, queryStart, requestUrl))
                    } else {
                        val streamUrl = streamUrlInQuery(requestUrl, queryStart)
                        if (streamUrl.isNullOrEmpty()) null
                        else MedItem("m3fake:$streamUrl", findHttpUrl(length, queryStart, requestUrl))
                    }
                }
            }
        }
    } catch (_: Exception) {
        null
    }

    /**
     * The first address in the query that names a video file. An m3u8 "rendition" or "chunk" is a part of a list,
     * not the list: then there is none.
     */
    private fun innerMediaUrl(requestUrl: String, queryStart: Int): String? {
        val length = requestUrl.length
        var paramEnd = queryStart
        while (paramEnd < length) {
            val start = requestUrl.indexOf("http", paramEnd)
            if (start < paramEnd) break
            val afterHttp = start + 4
            val amp = requestUrl.indexOf('&', afterHttp)
            paramEnd = if (amp < afterHttp) length else amp
            for (i in 0 until 5) {
                val ext = MainUrl.mediaExts[i]
                val at = indexOfWord(requestUrl, afterHttp, paramEnd, ext)
                if (at == -1) continue
                if (ext == ".m3u8") {
                    val slash = requestUrl.lastIndexOf('/', at)
                    if (slash >= 0 && (indexOfWord(requestUrl, slash, at, "rendition") != -1 ||
                            indexOfWord(requestUrl, slash, at, "chunk") != -1)
                    ) {
                        return null
                    }
                }
                return innerHttpUrl(requestUrl.substring(start, paramEnd))
            }
            paramEnd++
        }
        return null
    }

    /** The stream address a player passes after its stream key ("…?key=…&src=http…"), or the request itself. */
    private fun streamUrlInQuery(requestUrl: String, queryStart: Int): String? {
        val length = requestUrl.length
        var index = streamKeyIndex(queryStart, requestUrl)
        if (index < queryStart) return null
        val after = requestUrl.indexOf("=http", index)
        if (after > index && after + 5 < length) {
            index = after + 1
        } else {
            val before = requestUrl.lastIndexOf("=http", index)
            if (before > 0 && before + 5 < index) {
                index = before + 1
            } else {
                val plain = requestUrl.indexOf("http", index)
                index = if (plain > index && plain + 4 < length) plain else -1
            }
        }
        if (index < queryStart) return requestUrl
        val amp = requestUrl.indexOf('&', index)
        val value = if (amp > index && amp < length) requestUrl.substring(index, amp) else requestUrl.substring(index)
        return innerHttpUrl(value)
    }

    /**
     * A ranged request ("Range: bytes…") loads a media file, except Hitomi's index files and dcinside's dccon
     * pages, which are loaded the same way.
     */
    private fun rangeRequestIsMedia(headers: Map<String, String>, pageHost: String, requestUrl: String, requestHost: String): Boolean = try {
        val range = headers["Range"]
        when {
            range.isNullOrEmpty() || !range.startsWith("bytes") -> false
            isHitomi(pageHost) -> {
                val slash = if (requestUrl.length < 11) -1 else requestUrl.indexOf('/', 10)
                if (slash < 10) {
                    true
                } else {
                    val name = slash + 1
                    !requestUrl.startsWith("index-all.nozomi", name) && !requestUrl.startsWith("languagesindex/languages.", name)
                }
            }
            !pageHost.endsWith("dcinside.com") && !pageHost.endsWith("dcinside.co.kr") -> true
            !requestHost.endsWith("dcinside.com") && !requestHost.endsWith("dcinside.co.kr") -> true
            !requestUrl.startsWith("dccon", requestHost.length + 1) -> true
            else -> requestUrl.indexOf(".php", requestHost.length + 6) == -1
        }
    } catch (_: Exception) {
        false
    }

    override fun shouldOverrideUrlLoading(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): kotlin.Boolean {
        val webViewActivity = wa
        if (webResourceRequest != null && webResourceRequest.isForMainFrame) {
            (webView as? WebNestView)?.blocking?.mainRequestUrl = webResourceRequest.url?.toString()
        }
        // link clicks / redirects: load the address without tracking parameters ($removeparam rules) instead
        if (webView != null && webViewActivity.currentPage != null) {
            ch.opumlabs.opumbrowser.web.filter.UboFilter.cleanNavigation(webViewActivity.appContext, webResourceRequest)?.let { clean ->
                webView.loadUrl(clean)
                return true
            }
        }
        // A server redirect (computerbase.de -> www.computerbase.de, Google's /url?q= link -> the site) is no new page:
        // load it in place. Handled like a tap, the different host got a page of its own, and Back then landed on the
        // redirect step, which never draws anything (a white page). Other schemes (intent:, market:) still go below.
        if (webResourceRequest != null && webResourceRequest.isRedirect && webResourceRequest.isForMainFrame) {
            val scheme = webResourceRequest.url?.scheme
            if (scheme.equals("http", true) || scheme.equals("https", true)) return false
        }
        // the other half of a split (a script, a refresh: a tap would have focused it first): web pages load in place
        if (webViewActivity.isSplitSidePage(webView)) {
            val scheme = webResourceRequest?.url?.scheme
            return !(scheme.equals("http", true) || scheme.equals("https", true))
        }
        // split screen with "Links open in the other half": a tapped web link loads there, the focus stays here
        if (webResourceRequest != null && webResourceRequest.isForMainFrame && webResourceRequest.hasGesture() &&
            ch.opumlabs.opumbrowser.pref.store.TtsSettings.splitLinks.value && webView === webViewActivity.currentPage &&
            webViewActivity.currentSplit() != null
        ) {
            val scheme = webResourceRequest.url?.scheme
            if (scheme.equals("http", true) || scheme.equals("https", true)) {
                webViewActivity.openInSplit(webResourceRequest.url.toString())
                return true
            }
        }
        if (webViewActivity.currentPage != null && webResourceRequest != null && webResourceRequest.url != null) {
            val source = webResourceRequest.url.toString()
            webViewActivity.syncJsBridge(webView, source)
            flushCookies(webViewActivity.appContext, true)
            if (!webViewActivity.isPaused && webViewActivity.dialogsState.loadDialogKind == 0) {
                if (webViewActivity.videoFrame == null) {
                    return webViewActivity.handleUrlOverride(source)
                }
                val videoMode = webViewActivity.videoState.videoMode
                if (videoMode == VideoSource.YOUTUBE) {
                    return false
                }
                if (videoMode == VideoSource.YOUTUBE_EMBED || videoMode == VideoSource.IMAGE_SITE) {
                    return webViewActivity.handleUrlOverride(source)
                }
            }
        }
        return true
    }
}
