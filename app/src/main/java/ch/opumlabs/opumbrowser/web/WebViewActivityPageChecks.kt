package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import android.view.View
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.JsAssets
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
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.injectVideoObserver
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.trimTrailingSlash
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeUrl
import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.AppIntents.lockIntent
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.searchImageUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isXLoginPage
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.itemsForHost
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleHome
import ch.opumlabs.opumbrowser.main.UrlSites.isUserScriptUrl
import android.content.Intent
import ch.opumlabs.opumbrowser.dialog.DialogPreImage
import ch.opumlabs.opumbrowser.dialog.DialogBlockImage
import android.content.ActivityNotFoundException
import ch.opumlabs.opumbrowser.data.book.DataBookTrans
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.isVkVideoPage
import ch.opumlabs.opumbrowser.main.UrlUtil

fun WebViewActivity.shouldAutoTranslate(auto: kotlin.Boolean): kotlin.Boolean {
    var siteListed = false
    if ((AlbumSettings.transMode.value != 0 || translateState.transRequested) && !onStartPage && translateState.transState != TranslateState.BLOCKED) {
        if ((auto == true)) {
            val pageUrl = pageState.pageUrl
            val pageHost = pageState.pageHost
            if ((pageHost.isNullOrEmpty() || (pageHost != "x.com" && !pageHost.endsWith("onlyfans.com"))) && !isImagePath(
                    pageUrl
                )
            ) {
                val transMode = AlbumSettings.transMode.value
                if ((transMode == 1 || transMode == 2) && !translateState.transRequested) {
                    val dataBookTrans = DataBookTrans.instance(appContext)
                    try {
                        val sites: ArrayList<String?>? = dataBookTrans.sites
                        if (sites.isNullOrEmpty()) {
                            siteListed = false
                        } else {
                            val trimmedUrl = trimTrailingSlash(pageUrl)
                            if (trimmedUrl.isNullOrEmpty()) {
                                siteListed = false
                            } else if (dataBookTrans.sites?.contains(trimmedUrl) == true) {
                                siteListed = true
                            } else if (pageHost.isNullOrEmpty()) {
                                siteListed = false
                            } else {
                                siteListed = dataBookTrans.sites?.contains(pageHost) == true
                            }
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityDialogs.shouldAutoTranslate", e)
                    }
                }
            }
        }
        return true
    }
    return false
}

fun WebViewActivity.runLinkAction(imageUrl: String?, action: Int, type: Int, linkUrl: String?, isImage: kotlin.Boolean, dirName: String?) {
    when (action) {
        1 -> if ((isImage == true)) {
            showPreviewDialog(imageUrl, dirName, true)
            return
        } else if (!imageUrl.isNullOrEmpty() && imageUrl.startsWith("blob:")) {
            showPreviewDialog(imageUrl, "blob:", true)
            return
        } else if (!isClosing && dialogsState.preImageDialog == null) {
            closePreImageDialog()
            if (!imageUrl.isNullOrEmpty()) {
                pageState.linkActionUrl = linkUrl
                val dialogPreImage = DialogPreImage(this, imageUrl, pageState.pageUrl, urlLinkPreviewListener(this))
                dialogsState.preImageDialog = dialogPreImage
                dialogPreImage.setOnDismissListener(preImageDialogDismissed(this))
                // one layer: the link menu is hidden while the preview is open (2026-11-20)
                dialogsState.urlLinkDialog?.window?.decorView?.visibility = View.INVISIBLE
            } else {
                showToast(this, AppR.string.invalid_url)
            }
            return
        }

        2 -> {
            closeUrlLinkDialog()
            if (!isImage) {
                requestImagePreview(imageUrl, null, false)
            } else {
                playVideoInPlayer(imageUrl, imageUrl, false)
            }
        }

        3 -> {
            closeUrlLinkDialog()
            addTabInGroup(null, imageUrl, true, null)
        }

        4 -> {
            closeUrlLinkDialog()
            if (!isImage) {
                openDownloadDialog(imageUrl, null, dirName, 0L, 4, null)
            } else {
                openDownloadDialog(imageUrl, null, dirName, 0L, 5, null)
            }
        }

        5 -> if (!onStartPage) {
            closeUrlLinkDialog()
            this.currentPage?.let { currentPage ->
                openEmgGallery(currentPage.url, false)
            }
        } else {
            showToast(this, AppR.string.not_supported_page)
        }

        6 -> {
            closeUrlLinkDialog()
            val searchUrl = searchImageUrl(type, imageUrl)
            if (!searchUrl.isNullOrEmpty()) {
                addTabInGroup(null, searchUrl, true, null)
            } else {
                showToast(this, AppR.string.fail)
            }
        }

        7 -> {
            closeUrlLinkDialog()
            copyTextToast(this, AppR.string.copied_clipboard, "Copied URL", imageUrl)
        }

        8 -> {
            closeUrlLinkDialog()
            openIntentUrl(imageUrl, linkUrl)
        }

        10 -> {
            closeUrlLinkDialog()
            val isDefaultType = type == 0
            val checkedUrl: String? = WebViewActivity.checkedPageUrl(imageUrl)
            if (!isDefaultType) {
                val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.viewer.WallpaperActivity::class.java)
                intent.putExtra("EXTRA_PATH", checkedUrl)
                intent.putExtra("EXTRA_REFERER", pageState.pageUrl)
                startActivity(intent)
            } else {
                val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.viewer.BackgroundImageActivity::class.java)
                intent.putExtra("EXTRA_PATH", checkedUrl)
                intent.putExtra("EXTRA_REFERER", pageState.pageUrl)
                launchExternalForResult(intent, RequestCode.IMAGE_FILE)
            }
        }

        11 -> if (onStartPage) {
            showToast(this, AppR.string.not_supported_page)
            return
        } else {
            closeUrlLinkDialog()
            if (this.currentPage != null && !isClosing && !isAnyDialogOpen()) {
                dialogsState.blockImageDialog?.let { dialogBlockImage ->
                    dialogBlockImage.dismiss()
                    dialogsState.blockImageDialog = null
                }
                if (!imageUrl.isNullOrEmpty()) {
                    val blockImageDialog =
                        DialogBlockImage(this, pageState.pageUrl, imageUrl, runLinkActionListener(this))
                    dialogsState.blockImageDialog = blockImageDialog
                    blockImageDialog.setOnDismissListener(blockImageDialogDismissed(this))
                } else {
                    showToast(this, AppR.string.invalid_url)
                }
                return
            }
        }

        12 -> if (!onStartPage) {
            closeUrlLinkDialog()
            startAreaPicker(true)
        } else {
            showToast(this, AppR.string.not_supported_page)
        }
    }

}

fun WebViewActivity.onUrlLinkAction(action: Int, url: String?, label: String?) {
    when (action) {
        ch.opumlabs.opumbrowser.dialog.DialogUrlLink.SPLIT_ITEM -> {
            closeUrlLinkDialog()
            openInSplit(url)
        }

        1 -> {
            closeUrlLinkDialog()
            showWebViewDialog(url, 0, null, false)
        }

        2 -> {
            closeUrlLinkDialog()
            openInCurrentPage(url, pageState.pageUrl)
        }

        3 -> {
            closeUrlLinkDialog()
            addTabPlain(null, url, true, null)
        }

        4 -> {
            closeUrlLinkDialog()
            openInNewTab(url, null)
        }

        5 -> {
            closeUrlLinkDialog()
            pageTabs.createBackTab(url)
        }

        6 -> {
            closeUrlLinkDialog()
            runInBackground { restoreTabFromUrl(this, url = url) }
        }

        7 -> {
            closeUrlLinkDialog()
            copyTextToast(this, AppR.string.copied_clipboard, "Copied URL", url)
        }

        8 -> {
            closeUrlLinkDialog()
            openIntentUrl(url, label)
        }

        9 -> if (!label.isNullOrEmpty()) {
            closeUrlLinkDialog()
            copyTextToast(this, AppR.string.copied_clipboard, "Copied Title", label)
        } else {
            showToast(this, AppR.string.save_empty)
        }

        10 -> downloadLink(url)
        11 -> if (!onStartPage) {
            closeUrlLinkDialog()
            val lockType = SecretSettings.guardType(2)
            if (lockType != 0) {
                dialogsState.pendingLinkUrl = url
                val intent = lockIntent(appContext, lockType)
                intent.putExtra("EXTRA_PASS", SecretSettings.guardPass(2))
                intent.putExtra(Extras.KIND, LockComposeActivity.VERIFY)
                launchExternalForResult(intent, RequestCode.UNLOCK)
            } else {
                showBlockLinkDialog(url)
            }
        } else {
            showToast(this, AppR.string.not_supported_page)
        }

        12 -> if (!onStartPage) {
            closeUrlLinkDialog()
            startAreaPicker(true)
        } else {
            showToast(this, AppR.string.not_supported_page)
        }
    }
}

fun WebViewActivity.printPage(webView: WebView?, path: String?) {
    if (webView != null) {
        if (path.isNullOrEmpty()) {
            showToast(this, AppR.string.input_name)
            return
        }
        try {
            captureState.printAdapter = webView.createPrintDocumentAdapter(path)
            runInBackground(printPageTask(this, path))
        } catch (_: ActivityNotFoundException) {
            captureState.printJob = null
            showToast(this, AppR.string.apps_none)
        } catch (_: Exception) {
            captureState.printJob = null
            showToast(this, AppR.string.not_supported)
        }
    }
}

/**
 * Watches a page with a password field (assets/js/login_save_watch.js): when a login is sent (a click, Enter or the
 * form's submit) the page reads the name and password the user typed right then and hands them to the app
 * (`android.onPassResult`), which offers to save them; `android.onPassClick` keeps Android's autofill from offering the
 * same. Holds no saved data. Added once per page. (Before 2026-11-28 the app read the fields in a second step, often
 * after the page had already gone, so the offer was missed.)
 */
private val SAVE_WATCH_JS: String get() = JsAssets.text("login_save_watch")

fun WebViewActivity.checkSiteLock(enabled: kotlin.Boolean) {
    var found = false
    var childItems: ArrayList<ch.opumlabs.opumbrowser.main.MainItem.ChildItem?>? = null
    // another app handles logins (PassManager): OPUM's manager stays out of the page entirely
    if (!PassManager.builtIn) { offerLoginFill(null); return }
    if (!enabled || !SecretSettings.loginLock.value || SecretSettings.guardType(1) == 0 || securityState.siteLockCheckPending) {
        found = false
        childItems = null
    } else {
        childItems = itemsForHost(appContext, pageState.pageHost)
        if (!childItems.isNullOrEmpty()) {
            if (sameObject(securityState.lockCheckedHost, pageState.pageHost)) {
                return
            }
            securityState.lockCheckedHost = pageState.pageHost
            val intent = lockIntent(appContext, SecretSettings.guardType(1))
            intent.putExtra("EXTRA_PASS", SecretSettings.guardPass(1))
            intent.putExtra(Extras.KIND, LockComposeActivity.VERIFY)
            launchExternalForResult(intent, RequestCode.UNLOCK_SITE)
            return
        }
        securityState.siteLockCheckPending = true
        found = true
    }
    if (sameObject(securityState.lockCheckedUrl, pageState.pageUrl)) {
        return
    }
    securityState.lockCheckedUrl = pageState.pageUrl
    if (!found) {
        childItems = itemsForHost(appContext, pageState.pageHost)
    }
    securityState.siteLockList = childItems
    if (isXLoginPage(pageState.pageUrl, pageState.pageHost)) {
        if (!PassManager.button || childItems.isNullOrEmpty()) {
            return
        }
        pageButtons.addLockButton()
        return
    }
    // Saved passwords never go into the page (2026-11-28; before, every saved login of the site was put into the
    // page as script variables that any script there could read): they are filled only when the user picks one
    // (password button or the fill bar, fillLogin). The page only reports a submitted login, to offer saving it.
    evalJs(currentPage, SAVE_WATCH_JS, true)
    offerLoginFill(childItems)
    if (!PassManager.button || childItems.isNullOrEmpty()) {
        return
    }
    pageButtons.addLockButton()
}

fun WebViewActivity.appLinkKind(url: String?): Int {
    if (!url.isNullOrEmpty() && url.startsWith("market:")) {
        return 1
    }
    if (!url.isNullOrEmpty() && url.startsWith("https://play.google.com/store/apps/details")) {
        return 2
    }
    return if (!pageState.onYouTube || (!ZtwoSettings.addPage.value && (ZtwoSettings.tabOpen.value and 2) != 2)) 0 else if (isYouTubeUrl(url)) 3 else 0
}

fun WebViewActivity.checkPageLanguage(force: kotlin.Boolean) {
    if ((force == true)) {
        translateState.langCheckTries = 10
    }
    if (translateState.langCheckRunning) {
        return
    }
    translateState.langCheckRunning = true
    val langCheckTries = translateState.langCheckTries
    if (langCheckTries <= 0) {
        translateState.langCheckRunning = false
        return
    }
    translateState.langCheckTries = langCheckTries - 1
    if (!onStartPage && (TtsSettings.ttsMode.value || shouldAutoTranslate(false))) {
        val handler = mainHandler ?: return
        handler.postDelayed(languageCheckScript(this), 200L)
        return
    }
    speechState.ttsLang = null
    if (translateState.autoTransPending) {
        translateState.autoTransPending = false
        postTransIconUpdate()
    }
    translateState.langCheckTries = 0
    translateState.langCheckRunning = false
}

fun WebViewActivity.checkSavePassword() {
    if (PassManager.saving) {
        val savePassHostNow = securityState.savePassHost
        val savePassUserNow = securityState.savePassUser
        val savePassWordNow = securityState.savePassWord
        val savePassUrlNow = securityState.savePassUrl
        securityState.savePassHost = null
        securityState.savePassUser = null
        securityState.savePassWord = null
        securityState.savePassUrl = null
        if (videoState.isVideoPage || pageState.pageUrl.isNullOrEmpty() || START_URL == pageState.pageUrl || "about:blank" == pageState.pageUrl) {
            return
        }
        if (!savePassHostNow.isNullOrEmpty() && !savePassUserNow.isNullOrEmpty() && !savePassWordNow.isNullOrEmpty()) {
            runInBackground(showPassInfoDialog(this, savePassHost = savePassHostNow, savePassUser = savePassUserNow, savePassWord = savePassWordNow, savePassUrl = savePassUrlNow))
            return
        }
        if (isXLoginPage(pageState.pageUrl, pageState.pageHost)) {
            securityState.loginFormChecked = true
            if (ZtriSettings.passIcon.value) {
                runInBackground(Runnable { checkSiteLock(this) })
                return
            }
            return
        }
        if (currentPage == null) return
        val webBody = pageState.webBody ?: return
        webBody.postDelayed(Runnable { checkPasswordField(this) }, 400L)
    }
}

fun WebViewActivity.applySnsFixes() {
    var urlLength: Int = 0
    var sepIndex: Int = 0
    var audioIndex: Int = 0
    val pageChanged = !sameObject(bridgeState.snsFixUrl, pageState.pageUrl)
    val pageHost = pageState.pageHost
    bridgeState.snsFixUrl = null
    bridgeState.videoQualitiesFound = false
    bridgeState.snsFixApplied = false
    dialogsState.vkvListListenerList = null
    if (onStartPage || pageState.pageUrl.isNullOrEmpty() || "about:blank" == pageState.pageUrl || pageHost.isNullOrEmpty() || isYouTubeHost(pageHost)
    ) {
        return
    }
    if (pageHost.endsWith("facebook.com")) {
        bridgeState.snsFixApplied = true
        currentPage?.let { evalJs(it, JsAssets.text("site_facebook"), true) }
        val pageUrl = pageState.pageUrl
        if (!(if (pageUrl.isNullOrEmpty()) false else pageUrl.startsWith("https://m.facebook.com/reel"))) return
        val handler = mainHandler ?: return
        handler.post { facebookVideoScan(this) }
        return
    }
    if (pageHost.endsWith("instagram.com")) {
        val pageUrl = pageState.pageUrl
        val host = UrlUtil.hostOf(pageUrl, true)
        val length = if (host != null) host.length else 0
        val index = if (host != null && length != 0) (length + 1) else 0
        val urlLength = pageUrl?.length ?: 0
        val sepIndex = if (host != null && length != 0 && index < urlLength) pageUrl?.indexOf('/', index) ?: -1 else -1
        val audioIndex = length + 7
        if (sepIndex != -1 && sepIndex + 1 != urlLength && pageUrl?.startsWith("/reels/", length) == true && audioIndex < urlLength && !pageUrl.startsWith("audio/", audioIndex)) {
            mainHandler?.let { handler ->
                handler.post { instagramVideoScan(this) }
                return
            }
            return
        }
        bridgeState.snsFixApplied = true
        evalJs(this.currentPage ?: return, JsAssets.text("site_instagram"), true)
        return
    }
    if (pageHost == "x.com") {
        val pageUrl = pageState.pageUrl
        if (!pageUrl.isNullOrEmpty() && pageUrl.contains("/mediaViewer?currentTweet=")) {
            val handler = mainHandler
            if (handler == null) {
                return
            } else {
                handler.post { twitterVideoScan(this) }
            }
        }
        bridgeState.snsFixApplied = true
        val currentPage = this.currentPage
        val context = appContext
        if (currentPage != null && context != null) {
            val label = JsAssets.quoted(context.getString(AppR.string.download))
            evalJs(currentPage, JsAssets.fill("site_x", "download" to label), true)
        }
        mainHandler?.let { handler ->
            handler.postDelayed(Runnable { xcomSnsScript(this) }, 1000L)
            return
        }
        return
    }
    if (pageHost.endsWith("reddit.com")) {
        bridgeState.snsFixApplied = true
        evalJs(this.currentPage ?: return, JsAssets.text("site_reddit"), true)
        return
    }
    if (pageHost.endsWith("tiktok.com")) {
        bridgeState.snsFixApplied = true
        evalJs(this.currentPage ?: return, JsAssets.text("site_tiktok"), true)
        return
    }
    if (!pageHost.endsWith("onlyfans.com")) {
        if (!BrowserSettings.enableJs.value || this.currentPage == null) {
            return
        }
        if (dialogsState.nativeAppHostPage) {
            bridgeState.snsFixUrl = pageState.pageUrl
            injectVideoDetect(true, pageChanged)
            return
        }
        val isPornhub = pageHost.endsWith("pornhub.com")
        val pageUrl = pageState.pageUrl
        if (isPornhub) {
            bridgeState.snsFixUrl = pageUrl
            injectVideoObserver(
                this.currentPage,
                StringBuilder(JsAssets.text("video_detect_ph")),
                pageChanged
            )
            return
        }
        if (isVkVideoPage(pageHost, pageUrl)) {
            mainHandler?.let { handler ->
                handler.post { vkVideoScan(this) }
                return
            }
            return
        }
        if (isGoogleHome(pageHost) || pageHost.endsWith("vimeo.com") || pageHost.endsWith("dailymotion.com") || pageHost.endsWith(
                "nicovideo.jp"
            ) || pageHost.endsWith("dzen.ru") || pageHost.endsWith("giphy.com")
        ) {
            return
        }
        bridgeState.snsFixUrl = pageState.pageUrl
        injectVideoDetect(false, pageChanged)
        return
    }
    bridgeState.snsFixApplied = true
    val currentPage = this.currentPage
    val context = appContext
    if (currentPage == null || context == null) {
        return
    }
    val label = JsAssets.quoted(context.getString(AppR.string.download))
    evalJs(currentPage, JsAssets.fill("site_onlyfans", "download" to label), true)
}

fun WebViewActivity.offerScriptInstall(scriptInstallUrl: String?): kotlin.Boolean {
    if (!isUserScriptUrl(scriptInstallUrl)) {
        return false
    }
    if (dialogsState.scriptInstallDialog != null || dialogsState.updateScriptDialog != null || !dialogsState.scriptInstallUrl.isNullOrEmpty()) {
        return true
    }
    dialogsState.scriptInstallUrl = scriptInstallUrl
    runInBackground(showSetMsgDialog(this))
    return true
}

fun WebViewActivity.addBlockCount(popsBlocked: Int, show: kotlin.Boolean) {
    val page: WebNestView? = if ((BrowserSettings.adsBlock.value || BrowserSettings.popBlock.value != 0)) currentPage else null
    if ((BrowserSettings.adsBlock.value || BrowserSettings.popBlock.value != 0) && page != null) {
        if ((show == true)) {
            page.blocking.popsBlocked += popsBlocked
        } else {
            page.blocking.adsBlocked += popsBlocked
        }
        val blockedCount = page.blocking.adsBlocked + page.blocking.popsBlocked
        dialogsState.menuMainDialog?.let { dialogMenuMain ->
            dialogMenuMain.applyBlocked(blockedCount)
            return
        }
        dialogsState.menuListDialog?.applyBlocked(blockedCount)
    }
}

/**
 * Expires every cookie the cookie manager has for [url] (on [host] and its parent domains, and on every path that
 * leads to the page). As in SiteData.clearData: WebView refuses "__Secure-" / "__Host-" names without Secure, and
 * "__Host-" with a Domain; a cookie set for "/account" was not met by "Path=/" alone (2026-12-17 review).
 */
fun WebViewActivity.deleteSiteCookies(url: String, host: String) {
    val manager = WebProfiles.cookieManager() ?: return
    val cookies = manager.getCookie(url) ?: return
    val domains = ArrayList<String>()
    var d = host
    while (d.count { it == '.' } >= 1) { domains.add(d); d = d.substringAfter('.') }
    val paths = LinkedHashSet<String>().apply { add("/") }
    val path = try { android.net.Uri.parse(url).path } catch (_: Exception) { null } ?: ""
    var at = path.indexOf('/', 1)
    while (at > 0) { addCookiePath(paths, path.substring(0, at)); at = path.indexOf('/', at + 1) }
    if (path.length > 1) addCookiePath(paths, path)
    val secure = if (url.startsWith("https://", ignoreCase = true)) "; Secure" else ""
    for (part in cookies.split(';')) {
        val name = part.substringBefore('=').trim()
        if (name.isEmpty()) continue
        for (p in paths) {
            manager.setCookie(url, "$name=; Max-Age=0; Path=$p$secure")
            if (name.startsWith("__Host-")) continue
            for (dom in domains) manager.setCookie(url, "$name=; Max-Age=0; Path=$p; Domain=$dom$secure")
        }
    }
    manager.flush()
}

/** Adds [path] with and without its last "/" (a cookie's path may be stored either way). */
private fun addCookiePath(paths: MutableSet<String>, path: String) {
    paths.add(path.trimEnd('/').ifEmpty { "/" })
    paths.add(if (path.endsWith('/')) path else "$path/")
}

/**
 * Two WebView speed-ups (2026-11-21; prerendering is still experimental in androidx.webkit; no effect where the
 * WebView lacks them):
 * - the back/forward cache: a page left by a link inside the same web view stays frozen in memory for a while, so
 *   Back shows it at once without reloading; Chromium drops such pages by itself after a few minutes and when memory
 *   is short;
 * - prerendering of the pages a site marks as likely next (speculation rules), when the memory mode allows it
 *   ([ch.opumlabs.opumbrowser.pref.store.MemoryPlan.prerender]).
 */
@androidx.annotation.OptIn(androidx.webkit.WebSettingsCompat.ExperimentalSpeculativeLoading::class)
fun enableEngineCaches(settings: android.webkit.WebSettings) {
    try {
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.BACK_FORWARD_CACHE)) {
            androidx.webkit.WebSettingsCompat.setBackForwardCacheEnabled(settings, true)
        }
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityDialogs.enableEngineCaches", e)
    }
    try {
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.SPECULATIVE_LOADING)) {
            androidx.webkit.WebSettingsCompat.setSpeculativeLoadingStatus(
                settings,
                if (ch.opumlabs.opumbrowser.pref.store.MemoryPlan.prerender()) androidx.webkit.WebSettingsCompat.SPECULATIVE_LOADING_PRERENDER_ENABLED
                else androidx.webkit.WebSettingsCompat.SPECULATIVE_LOADING_DISABLED,
            )
        }
    } catch (e: Exception) {
        AppLog.skipped("WebViewActivityDialogs.enableEngineCaches", e)
    }
}
