package ch.opumlabs.opumbrowser.web

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.DownloadListener
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebView.WebViewTransport
import android.webkit.WebViewClient
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isAudioExt
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageName
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isVideoExt
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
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
import ch.opumlabs.opumbrowser.main.AppIntents.openInExternalApp
import ch.opumlabs.opumbrowser.main.AppIntents.openIntentUri
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.UrlExtract.hasKnownScheme
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.UrlExtract.intentToUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomi
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomiReader
import ch.opumlabs.opumbrowser.main.UrlUtil.isPdfUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.sameSite
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.WebData.onPageRenderGone
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackItem
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.applyDarkSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.tabTitleFor
import ch.opumlabs.opumbrowser.web.WebViewActivity.PopItem
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevPageListener
import java.lang.Exception
import java.net.URLConnection
import java.net.URLDecoder

internal fun destroyOldPage(webViewActivity: WebViewActivity, page: WebNestView?) {
    webViewActivity.attachWebDestroy(webViewActivity.currentPage)
    webViewActivity.webDestroy?.add(page)
}

internal fun createPopupPage(webViewActivity: WebViewActivity, localChromeClientTaskMessage: android.os.Message? = null) {
    val themeColor: Int
    val themeLight: Int
    val message = localChromeClientTaskMessage
    var deskMode = false
    if (message == null) {
        webViewActivity.pageState.popupWindowPending = false
        return
    }
    val currentPage = webViewActivity.currentPage
    if (currentPage != null) {
        deskMode = currentPage.deskMode
        themeColor = webViewActivity.pageThemeColor()
        themeLight = webViewActivity.pageThemeLight()
    } else {
        themeColor = 0
        themeLight = 0
    }
    webViewActivity.pauseWebDestroy()
    val popupPage = WebNestView(webViewActivity)
    webViewActivity.pageState.popupPage = popupPage
    webViewActivity.attachWebDestroy(popupPage)
    webViewActivity.pageState.popupPage?.applyDeskMode(deskMode)
    webViewActivity.pageState.popupPage?.setBarColors(themeColor, themeLight)
    val webCoord = webViewActivity.webCoord
    if (webCoord == null) {
        return
    }
    webCoord.post { createPopupPage2(webViewActivity, createPopupPageMessage = message) }
}

internal fun createPopupPage2(wa: WebViewActivity, createPopupPageMessage: android.os.Message? = null) {
    val webViewActivity = wa
    val message = createPopupPageMessage
    val page: WebNestView? = webViewActivity.pageState.popupPage
    if (message == null || page == null) {
        webViewActivity.pageState.popupWindowPending = false
        return
    }
    page.setVisibility(View.INVISIBLE)
    webViewActivity.pageState.webBody?.addViewQuick(webViewActivity.pageState.popupPage, RelativeLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    val webCoord = webViewActivity.webCoord
    if (webCoord == null) {
        return
    }
    webCoord.post { createPopupPage3(webViewActivity, createPopupPage2Message = message) }
}

internal fun createPopupPage3(wa: WebViewActivity, createPopupPage2Message: android.os.Message? = null) {
    val webViewActivity = wa
    val message = createPopupPage2Message
    val page: WebNestView? = webViewActivity.pageState.popupPage
    if (message == null || page == null) {
        webViewActivity.pageState.popupWindowPending = false
        return
    }
    webViewActivity.applyWebSettings(page, 2)
    val webCoord = webViewActivity.webCoord
    if (webCoord == null) {
        return
    }
    webCoord.post(popupTransport(webViewActivity, createPopupPage3Message = message))
}

internal fun popupTransport(wa: WebViewActivity, createPopupPage3Message: android.os.Message? = null): Runnable {
    fun createPopupStep(): Runnable {
        fun attachPopupStep(): Runnable {
            fun sendPopupMessage() {
                val webViewActivity = wa
                val message = createPopupPage3Message
                val page: WebNestView? = webViewActivity.pageState.popupPage
                if (message == null || page == null) {
                    webViewActivity.pageState.popupWindowPending = false
                    return
                }
                try {
                    val webViewTransport = message.obj as WebViewTransport?
                    if (webViewTransport != null) {
                        webViewTransport.webView = page
                        message.sendToTarget()
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityPageHandlers.sendPopupMessage", e)
                }
                webViewActivity.pageState.popupWindowPending = false
            }
            return Runnable {
                val webViewActivity = wa
                webViewActivity.attachPageListeners(null, webViewActivity.pageState.popupPage, 2)
                try {
                    val activity = wa
                    activity.pageState.popupPage?.let { popupPage ->
                        popupPage.setWebViewClient(PopupTransport2(activity))
                        activity.pageState.popupPage?.webChromeClient = PopupTransport3(activity)
                        activity.pageState.popupPage?.setDownloadListener(popupDownloadListener(activity))
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityPageHandlers.sendPopupMessage", e)
                }
                val webCoord = wa.webCoord
                if (webCoord == null) {
                    return@Runnable
                }
                webCoord.post { sendPopupMessage() }
            }
        }
        return Runnable {
            val webViewActivity = wa
            WebViewActivity.applyDarkSettings(webViewActivity.pageState.popupPage)
            val webCoord = webViewActivity.webCoord
            if (webCoord == null) {
                return@Runnable
            }
            webCoord.post(attachPopupStep())
        }
    }
    return Runnable {
        val webViewActivity = wa
        webViewActivity.addJsBridge(webViewActivity.pageState.popupPage)
        val webCoord = webViewActivity.webCoord
        if (webCoord == null) {
            return@Runnable
        }
        webCoord.post(createPopupStep())
    }
}

class PopupTransport3(val wa: WebViewActivity) : WebChromeClient() {
    override fun onCloseWindow(webView: WebView?) {
        if (webView != null) {
            val webViewActivity = wa
            if (webView == webViewActivity.pageState.popupPage) {
                webViewActivity.destroyPopupPage()
            }
        }
    }

    override fun onProgressChanged(webView: WebView?, newProgress: Int) {
        val webViewActivity = wa
        if (webViewActivity.pageState.popupPage == null) {
            return
        }
        webViewActivity.updatePageProgress(newProgress)
    }
}

internal fun tabPopupListener(webViewActivity: WebViewActivity, start: Int, count: Int, isGroup: Boolean): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            webViewActivity.pageButtons.closeFloatingPopupMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            webViewActivity.closeMenuDialogs()
            if (id == 0) {
                webViewActivity.pageTabs.closeTabBarSubView()
                webViewActivity.showDeleteTabsDialog(start, count, 3)
                return true
            }
            if (id == 1) {
                webViewActivity.pageTabs.closeTabBarSubView()
                if (isGroup) {
                    webViewActivity.showDeleteTabsDialog(0, count, 2)
                    return true
                }
                webViewActivity.showDeleteTabsDialog(0, count, 1)
                return true
            }
            if (id == 2) {
                webViewActivity.pageTabs.closeTabBarSubView()
                webViewActivity.showDeleteTabsDialog(0, 0, 0)
                return true
            }
            if (id == 3) {
                if (webViewActivity.tabsState.tabBar != null) {
                    webViewActivity.pageTabs.closeTabBarSubView()
                    webViewActivity.currentTabIndex = count
                    val tab = webViewActivity.tabsState.tabBar?.shownAt(count)
                    webViewActivity.addTabPlain(
                        null,
                        if (tab == null) null else tab.tabUrl,
                        true,
                        null
                    )
                    return true
                }
            } else if (id == 4) {
                if (webViewActivity.tabsState.tabBar != null) {
                    webViewActivity.pageTabs.closeTabBarSubView()
                    webViewActivity.currentTabIndex = count
                    val tab = webViewActivity.tabsState.tabBar?.shownAt(count)
                    webViewActivity.openInNewTab(if (tab == null) null else tab.tabUrl, null)
                    return true
                }
            } else if (id == 5) {
                if (webViewActivity.tabsState.tabBar != null) {
                    webViewActivity.pageTabs.closeTabBarSubView()
                    val tab = webViewActivity.tabsState.tabBar?.shownAt(count)
                    webViewActivity.pageTabs.createBackTab(if (tab != null) tab.tabUrl else null)
                    return true
                }
            } else if (id == 6) {
                webViewActivity.tabsState.tabBar?.let { webTabBarAdapter ->
                    val tab = webTabBarAdapter.shownAt(count)
                    copyTextToast(
                        webViewActivity,
                        AppR.string.copied_clipboard,
                        "Copied URL",
                        if (tab != null) tab.tabUrl else null
                    )
                    return true
                }
            } else if (id == 7) {
                val webTabBarAdapter = webViewActivity.tabsState.tabBar
                val tab: WebTabItem? = if (webTabBarAdapter != null) webTabBarAdapter.shownAt(count) else null
                if (webTabBarAdapter != null && tab != null) {
                    webViewActivity.pageTabs.closeTabBarSubView()
                    webViewActivity.openIntentUrl(tab.tabUrl, WebViewActivity.tabTitleFor(webViewActivity.appContext, tab))
                    return true
                }
            } else if (id == 9) {
                val uid = webViewActivity.tabsState.tabBar?.shownAt(count)?.uid ?: return true
                val tab = webViewActivity.tabsState.tabItems?.firstOrNull { it?.uid == uid } ?: return true
                webViewActivity.pageTabs.closeTabBarSubView()
                webViewActivity.startSplit(tab, null, focusNew = false)
            } else if (id == 10) {
                webViewActivity.pageTabs.closeTabBarSubView()
                webViewActivity.showSplitSheet()
            } else if (id == 8 && webViewActivity.tabsState.tabBar != null) {
                webViewActivity.pageTabs.closeTabBarSubView()
                val tab = webViewActivity.tabsState.tabBar?.shownAt(count)
                var tabUrl = if (tab != null) tab.tabUrl else null
                webViewActivity.currentPage?.let { currentPage ->
                    tabUrl = currentPage.displayUrl(tabUrl)
                }
                webViewActivity.downloadLink(tabUrl)
            }
            return true
        }
    }
}

class PopupTransport2(val wa: WebViewActivity) : WebViewClient() {
    override fun onPageFinished(webView: WebView?, url: String?) {
        val webViewActivity = wa
        webViewActivity.syncJsBridge(webView, url)
        flushCookies(webViewActivity.appContext, true)
        if (webView is WebNestView) {
            (webView).setWebLoading(false)
        }
        if (webViewActivity.pageState.popupLoadState != 2) {
            webViewActivity.onPopupPageResult(0, url, null)
        }
    }

    override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
        val webViewActivity = wa
        webViewActivity.syncJsBridge(webView, url)
        flushCookies(webViewActivity.appContext, true)
        if (webView is WebNestView) {
            (webView).setWebLoading(true)
        }
        if (webViewActivity.pageState.popupLoadState == 0) {
            webViewActivity.onPopupPageResult(0, url, null)
        } else {
            webViewActivity.pageState.popupUrl = url
            webViewActivity.pageState.popupHost = hostOfUrl(url, true)
        }
    }

    override fun onRenderProcessGone(
        webView: WebView?,
        renderProcessGoneDetail: RenderProcessGoneDetail?
    ): kotlin.Boolean {
        val webViewActivity = wa
        webViewActivity.pageState.popupPage = null
        webViewActivity.pageState.pendingPage = null
        onPageRenderGone(webView, renderProcessGoneDetail)
        return true
    }

    override fun shouldInterceptRequest(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): WebResourceResponse? {
        if (webResourceRequest != null && webResourceRequest.url != null) {
            val url = webResourceRequest.url.toString()
            val webViewActivity = wa
            webViewActivity.syncJsBridge(webView, url)
            if (webViewActivity.pageState.popupLoadState == 1 && (webResourceRequest.isForMainFrame() || sameObject(
                    url,
                    webViewActivity.pageState.popupUrl
                ))
            ) {
                val referer = webViewActivity.refererForRequest(null, webResourceRequest)
                webViewActivity.pageState.popupLoadState = 2
                webViewActivity.onPopupPageResult(0, url, referer)
                return null
            }
            val popupUrl = webViewActivity.pageState.popupUrl
            val popupHost = webViewActivity.pageState.popupHost
            val webClean = webViewActivity.miscState.webClean
            val webResourceResponse = if (webClean == null) null else webClean.intercept(
                webViewActivity.appContext,
                webView,
                webResourceRequest,
                popupUrl,
                popupHost,
                url,
                0
            )
            if (webResourceResponse != null) {
                return webResourceResponse
            }
        }
        return null
    }

    override fun shouldOverrideUrlLoading(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): kotlin.Boolean {
        val webViewActivity = wa
        if (webViewActivity.pageState.popupPage != null && webResourceRequest != null && webResourceRequest.url != null) {
            val popupUrl = webResourceRequest.url.toString()
            if (!popupUrl.isNullOrEmpty()) {
                webViewActivity.syncJsBridge(webView, popupUrl)
                flushCookies(webViewActivity.appContext, true)
                val linkKind = webViewActivity.appLinkKind(popupUrl)
                if (linkKind != 0) {
                    webViewActivity.onPopupPageResult(linkKind, popupUrl, null)
                    return false
                }
                webViewActivity.pageState.popupLoadState = 1
                webViewActivity.pageState.popupUrl = popupUrl
                webViewActivity.pageState.popupHost = hostOfUrl(popupUrl, true)
            }
        }
        return false
    }
}

class PopupUrlTask(val wa: WebViewActivity, val url: String? = null, val referer: String? = null) : Runnable {

    private fun openPopItemStep() {
        val webViewActivity = wa
        val popItem = webViewActivity.longPressState.popItem
        webViewActivity.longPressState.popItem = null
        if (popItem == null) {
            webViewActivity.destroyPendingPage()
            return
        }
        val type = popItem.type
        val offlineUrl = popItem.url
        var referer = popItem.referer
        val intentUrl = popItem.intentUrl
        if (referer.isNullOrEmpty()) {
            referer = webViewActivity.pageState.pageUrl
        }
        webViewActivity.finishProgress()
        if (type == 4) {
            webViewActivity.tabsState.pendingTabUrl = referer
            webViewActivity.addTabInGroup(null, offlineUrl, true, tabAddFailedReset(webViewActivity))
            return
        }
        if (type == 9) {
            webViewActivity.tabsState.pendingTabUrl = referer
            webViewActivity.pageState.pendingPage?.let { pendingPage ->
                pendingPage.offlineUrl = offlineUrl
                pendingPage.runInBackground(pendingPage.loadHtmlTask())
            }
            webViewActivity.addTabInGroup(null, offlineUrl, true, tabAddFailedReset(webViewActivity))
            return
        }
        webViewActivity.destroyPendingPage()
        if (type == 2) {
            webViewActivity.openInCurrentPage(offlineUrl, referer)
            return
        }
        if (type == 5) {
            webViewActivity.showPopupBlockedSnackbar(offlineUrl, referer)
            return
        }
        if (type == 6) {
            webViewActivity.pageState.popupTitle = referer
            webViewActivity.openDownloadDialog(offlineUrl, null, "application/pdf", 0L, 2, null)
            return
        }
        if (type == 8) {
            webViewActivity.addBlockCount(1, true)
            return
        }
        if (type != 10) {
            if (type == 12) {
                webViewActivity.requestImagePreview(offlineUrl, referer, true)
            }
        } else {
            if (PdfSettings.appBlock.value != 0) {
                webViewActivity.showAppBlockedSnackbar(offlineUrl, intentUrl)
                return
            }
            webViewActivity.mainHandler?.post { popupOpenIntentTask(webViewActivity, url = offlineUrl) }
        }
    }

    /**
     * Decides what to do with a url a page opened in a new window (wa.Wi, from page wa.Xi) and hands the WebViewActivity.PopItem to
     * OpenPopItemStep: 10 = app/intent link (with its fallback), 9 = registered link handler, 4 = open as a
     * new tab (media, allowed popups), 2/8 = special-page links, 12 = data image, 6 = pdf, 5 = blocked popup.
     * A null item (empty url, Google favicon) just closes the popup state.
     */
    override fun run() {
        val activity = wa
        val url = this@PopupUrlTask.url
        val referer = this@PopupUrlTask.referer
        val item = if (url.isNullOrEmpty()) null else classify(activity, url)
        item?.referer = referer
        activity.longPressState.popItem = item
        if (activity.mainHandler != null) {
            activity.mainHandler?.post { openPopItemStep() }
        }
    }

    private fun pop(type: Int, url: String?): WebViewActivity.PopItem {
        val item = WebViewActivity.PopItem()
        item.type = type
        item.url = url
        return item
    }

    private fun classify(activity: WebViewActivity, url: String?): WebViewActivity.PopItem? {
        var url = url ?: return null
        if (!hasKnownScheme(url)) {
            var target = if (url.contains("yahoo.co.jp")) intentToUrl(url, true) else null
            if (PdfSettings.appBlock.value == 1 && target.isNullOrEmpty()) {
                target = intentToUrl(url, false)
            }
            if (target.isNullOrEmpty()) {
                val item = pop(10, url)
                item.intentUrl = intentToUrl(url, false)
                return item
            }
            url = target
        }
        if (url.startsWith("http") && !url.startsWith("s://", 4) && !url.startsWith("://", 4)) {
            try {
                url = URLDecoder.decode(url, "UTF-8")
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityPopupHandlers.classify", e)
            }
        }
        if (DataBookLink.instance(activity.appContext).hasPage(url)) {
            return pop(9, url)
        }
        val host = hostOf(url, false)
        if (isHitomiReader(url, host)) {
            return pop(4, url)
        }
        if (isHitomi(activity.pageState.pageHost)) {
            return pop(if (isHitomi(host)) 2 else 8, url)
        }
        if (url.startsWith("data:image/")) {
            return pop(12, url)
        }
        if (isPdfUrl(url)) {
            return pop(6, url)
        }
        val media = mediaKind(url, host)
        if (media == 4) {
            return if ("https://www.google.com/favicon.ico" == url) null else pop(4, url)
        }
        if (media != 0 || BrowserSettings.popBlock.value == 0 || DataBookPop.instance(activity.appContext)
                .hasSiteOf(activity.pageState.pageUrl, activity.pageState.pageHost)
            || exempt(activity.pageState.pageHost) || exempt(host)
        ) {
            return pop(4, url)
        }
        var block = BrowserSettings.popBlock.value == 3 || (BrowserSettings.popBlock.value == 2 && !sameSite(activity.pageState.pageHost, host))
        if (!block) {
            // uBlock Origin-compatible engine: the lists' $popup rules, blocked addresses, ad-like third-party targets
            block = ch.opumlabs.opumbrowser.web.filter.UboFilter.checkPopup(url, activity.pageState.pageUrl) == true
        }
        return pop(if (block) 5 else 4, url)
    }

    /** x.com and the hosts in `MainConst.knownSites` never have their popups blocked.  */
    private fun exempt(host: String?): Boolean {
        if (host.isNullOrEmpty()) {
            return false
        }
        if (host == "x.com") {
            return true
        }
        for (part in MainConst.knownSites) {
            if (part != null && host.contains(part)) {
                return true
            }
        }
        return false
    }

    /** 4 image, 5 video, 6 audio or other playable file, 0 none (from the url's file type).  */
    private fun mediaKind(url: String?, host: String?): Int {
        try {
            if (url.isNullOrEmpty() || (!host.isNullOrEmpty() && host.endsWith("facebook.com"))) {
                return 0
            }
            val lower = url.lowercase()
            if (lower.contains("view_img.php?") || lower.contains("view_image.php?")) {
                return 4
            }
            var mime = URLConnection.getFileNameMap().getContentTypeFor(lower)
            if (!mime.isNullOrEmpty()) {
                mime = mime.lowercase()
                if (mime.startsWith("image")) {
                    return 4
                }
                if (mime.startsWith("video")) {
                    return 5
                }
                return if (mime.startsWith("audio")) 6 else 0
            }
            val at = lower.lastIndexOf("&subject=")
            if (at == -1) {
                return 0
            }
            val file = lower.substring(0, at)
            if (file.isNullOrEmpty()) {
                return 0
            }
            if (isImageName(file, false, false)) {
                return 4
            }
            val dot = file.lastIndexOf('.')
            val ext = if (dot == -1) null else file.substring(dot + 1)
            if (ext != null && isVideoExt(ext)) {
                return 5
            }
            return if (ext != null && isAudioExt(ext)) 6 else 0
        } catch (_: Exception) {
            return 0
        }
    }
}

fun WebViewActivity.showPopupBlockedSnackbar(pkg: String?, pendingUrl: String?) {
    var pendingUrl = pendingUrl
    val webVideoFrame = videoFrame
    if ((webVideoFrame != null && webVideoFrame.isReloadPending()) || pkg.isNullOrEmpty() || "about:blank" == pkg) {
        return
    }
    if (pendingUrl.isNullOrEmpty()) {
        pendingUrl = pageState.pageUrl
    }
    val snackItem = SnackItem()
    snackItem.pkg = pkg
    snackItem.pendingUrl = pendingUrl
    pageButtons.updateUpButton(false)
    closeAllSnackbars()
    addBlockCount(1, true)
    val toastBar = MySnackbar(this)
    dialogsState.popupBlockSnackbar = toastBar
    toastBar.setAppBarView(barsState.barScroll)
    toastBar.snackItem = snackItem
    toastBar.setActivity(this)
    val popupBlockSnackbar = toastBar
    val webCoord = this.webCoord
    val popBlocked = AppR.string.pop_blocked
    val secondActive = ZoneSettings.popNoti.value
    val wvaShowPopupMenuDialog = showPopupMenuDialog(this)
    popupBlockSnackbar.snackType = 4
    popupBlockSnackbar.siteUrl = pkg
    popupBlockSnackbar.secondActive = secondActive
    popupBlockSnackbar.show(webCoord, popBlocked, 4, 3, wvaShowPopupMenuDialog)
}

fun WebViewActivity.showAppBlockedSnackbar(siteUrl: String?, url: String?) {
    val snackItem = SnackItem()
    snackItem.siteUrl = siteUrl
    snackItem.url = url
    pageButtons.updateUpButton(false)
    closeAllSnackbars()
    val toastBar = MySnackbar(this)
    barsState.appBlockSnackbar = toastBar
    toastBar.setAppBarView(barsState.barScroll)
    toastBar.snackItem = snackItem
    toastBar.setActivity(this)
    val urlEmpty = url.isNullOrEmpty()
    val appBlockSnackbar = toastBar
    val webCoord = this.webCoord
    if (urlEmpty) {
        val appBlockNoti = AppR.string.app_block_noti
        val wvaShowAppBlockedSnackbarListener = showAppBlockedSnackbarListener(this)
        appBlockSnackbar.snackType = 3
        appBlockSnackbar.siteUrl = siteUrl
        appBlockSnackbar.show(webCoord, appBlockNoti, 1, 0, wvaShowAppBlockedSnackbarListener)
        return
    }
    val messageRes = AppR.string.app_block_noti
    val wvaAppBlockedSnackbarTask = appBlockedSnackbarTask(this)
    appBlockSnackbar.snackType = 3
    appBlockSnackbar.siteUrl = siteUrl
    appBlockSnackbar.show(webCoord, messageRes, 4, 1, wvaAppBlockedSnackbarTask)
}

internal fun urlOverrideTask(webViewActivity: WebViewActivity, url: String?) {
    if (url.isNullOrEmpty()) {
        return
    }
    webViewActivity.finishProgress()
    // an ssh:// link opens the SSH client while it is on (2026-12-06)
    if (webViewActivity.takeSshAddress(url)) return
    if (url.startsWith("tel:") || url.startsWith("mailto:") || url.startsWith("sms:")) {
        val opened = openIntentUri(webViewActivity, url)
        if (opened && webViewActivity.isFreshPage()) {
            webViewActivity.miscState.overrideUrl = url
            return
        }
        return
    }
    if (url.startsWith("intent://search.app.goo.gl") && url.contains("googleapp://lens")) {
        val opened = openIntentUri(webViewActivity, url)
        if (opened) {
            if (webViewActivity.isFreshPage()) {
                webViewActivity.miscState.overrideUrl = url
                return
            }
            return
        }
    }
    if (url.startsWith("cid:frame-") && url.endsWith("@mhtml.blink")) {
        return
    }
    var fallbackUrl = if (url.contains("yahoo.co.jp")) intentToUrl(url, true) else null
    if (PdfSettings.appBlock.value == 1 && fallbackUrl.isNullOrEmpty()) {
        fallbackUrl = intentToUrl(url, false)
    }
    if (!fallbackUrl.isNullOrEmpty()) {
        if (webViewActivity.isFreshPage()) {
            webViewActivity.goBackPage(urlOverrideNewTabTask(webViewActivity, fallbackUrl))
            return
        } else {
            webViewActivity.addTabInGroup(null, fallbackUrl, true, null)
            return
        }
    }
    if (PdfSettings.appBlock.value != 0) {
        if (webViewActivity.isFreshPage()) {
            webViewActivity.miscState.overrideUrl = url
        }
        webViewActivity.showAppBlockedSnackbar(url, intentToUrl(url, false))
        return
    }
    val opened = openIntentUri(webViewActivity, url)
    if (opened) {
        if (webViewActivity.isFreshPage()) {
            webViewActivity.miscState.overrideUrl = url
        }
    } else if (webViewActivity.isFreshPage()) {
        webViewActivity.goBackPage(urlOverrideNewTabTask(webViewActivity, url))
    } else {
        webViewActivity.addTabInGroup(null, url, true, null)
    }
}

internal fun popupBlockedOnBack(outer: WebViewActivity, url: String?): WebViewActivity.PrevPageListener {
    return object : WebViewActivity.PrevPageListener {
        override fun onDone() {
            outer.showPopupBlockedSnackbar(url, null)
        }
    }
}

internal fun urlOverrideNewTabTask(outer: WebViewActivity, url: String): WebViewActivity.PrevPageListener {
    return object : WebViewActivity.PrevPageListener {
        override fun onDone() {
            outer.addTabInGroup(null, url, true, null)
        }
    }
}

internal fun popupDownloadListener(webViewActivity: WebViewActivity): DownloadListener {
    return object : DownloadListener {
        override fun onDownloadStart(
            url: String?,
            userAgent: String?,
            contentDisposition: String?,
            mimeType: String?,
            contentLength: Long
        ) {
            webViewActivity.onPageDownload(url, contentDisposition, mimeType, contentLength, false)
        }
    }
}

internal fun onPopupPageResult(webViewActivity: WebViewActivity) {
    val popupResultUrl = webViewActivity.pageState.popupResultUrl
    webViewActivity.pageState.popupResultUrl = null
    webViewActivity.destroyPopupPage()
    if (PdfSettings.appBlock.value != 0) {
        webViewActivity.showAppBlockedSnackbar(popupResultUrl, null)
        return
    }
    val handler = webViewActivity.mainHandler ?: return
    handler.post { popupOpenIntentTask(webViewActivity, url = popupResultUrl) }
}

internal fun popupInGroup(webViewActivity: WebViewActivity) {
    val popupResultUrl = webViewActivity.pageState.popupResultUrl
    webViewActivity.pageState.popupResultUrl = null
    webViewActivity.destroyPopupPage()
    val appBlock = PdfSettings.appBlock.value
    if (appBlock == 2) {
        webViewActivity.showAppBlockedSnackbar(popupResultUrl, popupResultUrl)
        return
    }
    if (appBlock == 1) {
        webViewActivity.addTabInGroup(null, popupResultUrl, true, null)
        return
    }
    val handler = webViewActivity.mainHandler ?: return
    handler.post(popupExternalAppTask(webViewActivity, url = popupResultUrl))
}

internal fun popupOpenTask(wa: WebViewActivity, kind: Int = 0, popupLoaded: Boolean = false, url: String? = null, referer: String? = null) {
    val webViewActivity = wa
    if (kind == 3) {
        if ((ZtwoSettings.tabOpen.value and 2) == 2) {
            webViewActivity.addTabInGroup(null, url, true, tabAddFailed(webViewActivity))
            return
        } else {
            webViewActivity.openInNextPage(url, webViewActivity.pageState.pageUrl, false)
            return
        }
    }
    if (!popupLoaded) {
        webViewActivity.finishProgress()
        webViewActivity.addTabInGroup(null, url, true, tabAddFailed(webViewActivity))
    } else {
        if (url.isNullOrEmpty()) {
            webViewActivity.destroyPendingPage()
            return
        }
        webViewActivity.runInBackground(PopupUrlTask(webViewActivity, url = url, referer = referer))
    }
}

internal fun popupOpenIntentTask(wa: WebViewActivity, url: String? = null) {
    val webViewActivity = wa
    openIntentUri(webViewActivity, url)
}

internal fun popupExternalAppTask(wa: WebViewActivity, url: String? = null): Runnable {
    fun openPopupTab() {
        val webViewActivity = wa
        val popupTabUrl = webViewActivity.pageState.popupTabUrl
        webViewActivity.pageState.popupTabUrl = null
        webViewActivity.addTabInGroup(null, popupTabUrl, true, null)
    }
    return Runnable {
        val webViewActivity = wa
        val openedExternal = openInExternalApp(webViewActivity, url)
        if (openedExternal) {
            return@Runnable
        }
        webViewActivity.pageState.popupTabUrl = url
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { openPopupTab() }
    }
}

internal fun openInOtherAppPost(wa: WebViewActivity, showAppBlockedSnackbarListenerText: String? = null) {
    val webViewActivity = wa
    val opened = openIntentUri(webViewActivity, showAppBlockedSnackbarListenerText)
    if (opened) {
        return
    }
    webViewActivity.dialogsState.openInOtherAppPostText = showAppBlockedSnackbarListenerText
    val handler = webViewActivity.mainHandler
    if (handler == null) {
        return
    }
    handler.post(openInOtherAppTask(webViewActivity))
}

fun WebViewActivity.destroyPendingPage() {
    val pendingPage = pageState.pendingPage ?: return
    pageState.pendingPage = null
    finishProgress()
    pauseWebDestroy()
    val webCoord = this.webCoord ?: return
    webCoord.post { destroyOldPage(this, pendingPage) }
}

fun WebViewActivity.destroyPopupPage() {
    val popupPage = pageState.popupPage ?: return
    pageState.popupPage = null
    finishProgress()
    pauseWebDestroy()
    val webCoord = this.webCoord ?: return
    webCoord.post { destroyOldPage(this, popupPage) }
}

fun WebViewActivity.onPopupPageResult(kind: Int, url: String?, referer: String?) {
    pageState.popupUrl = null
    pageState.popupHost = null
    if (!pageState.popupPending) {
        if (kind == 1) {
            pageState.popupPending = true
            pageState.popupLoadState = 0
            pageState.popupResultUrl = url
            this.webCoord?.let { webCoord ->
                webCoord.post { onPopupPageResult(this) }
                return
            }
            return
        }
        if (kind == 2) {
            pageState.popupPending = true
            pageState.popupLoadState = 0
            pageState.popupResultUrl = url
            this.webCoord?.let { webCoord ->
                webCoord.post { popupInGroup(this) }
                return
            }
            return
        }
    }
    val popupPage = pageState.popupPage ?: return
    pageState.pendingPage = popupPage
    pageState.popupPage = null
    val popupLoaded = pageState.popupLoadState != 0
    pageState.popupLoadState = 0
    val coord = this.webCoord ?: return
    coord.post { popupOpenTask(this, kind = kind, popupLoaded = popupLoaded, url = url, referer = referer) }
}
