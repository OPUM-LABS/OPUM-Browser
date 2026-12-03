package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.quick.setNewsPrepared
import ch.opumlabs.opumbrowser.quick.setQuickEditMode
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.WebData.setUserAgent
import ch.opumlabs.opumbrowser.main.WebData.lacksAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.main.WebData.needsDesktopMode
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyDesktopMode
import ch.opumlabs.opumbrowser.main.WebData.initUserAgent
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.main.UrlUtil.isOfflineMht
import ch.opumlabs.opumbrowser.main.UrlUtil.offlineUrlFor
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
import ch.opumlabs.opumbrowser.web.WebNestView.WebHtmlListener
import android.webkit.WebSettings
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebQuickListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebBackListener
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import android.os.Build
import ch.opumlabs.opumbrowser.quick.QuickControl
import android.content.Context
import android.view.View
import java.lang.Exception
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.WebData

internal fun WebNestView.setValAnimPageTask(): Runnable = Runnable {
    anim.animRunning = false
    if (anim.pageAnimator == null) {
        return@Runnable
    }
    setValAnimPage(anim.animValue)
}

internal fun WebNestView.setValAnimPage(swipeOffset: Float) {
    this.swipeOffset = swipeOffset
    shade.updateShadeAlpha()
    if (inOnDraw || inDispatchDraw) {
        return
    }
    invalidate()
}

internal fun WebNestView.applyUserAgent(context: Context?, agentTypeState: Int, webSettings: WebSettings?): Boolean {
    var webSettings = webSettings
    this.applied.agentTypeState = agentTypeState
    if (deskMode) {
        return false
    }
    if (webSettings == null) {
        webSettings = getSettings()
    }
    if (agentTypeState == 1) {
        WebData.initUserAgent(context)
        val defaultAgent = MainApp.defaultUserAgent
        setUserAgent(
            webSettings,
            if (!defaultAgent.isNullOrEmpty()) defaultAgent.replace(
                "; wv",
                ""
            ) else "Mozilla/5.0 (Linux; Android 14; SM-S24 Build/PQ3A.190801.002) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
        )
        return true
    }
    if (agentTypeState == 2) {
        setUserAgent(
            webSettings,
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0.6778.154 Mobile/15E148 Safari/604.1"
        )
        return true
    }
    if (agentTypeState == 3) {
        setUserAgent(
            webSettings,
            "Mozilla/5.0 (iPad; CPU OS 17_7 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/131.0.6778.154 Mobile/15E148 Safari/604.1"
        )
        return true
    }
    if (agentTypeState <= 100) {
        setUserAgent(webSettings, WebData.defaultUserAgent(context))
        return true
    }
    if (ZtwoSettings.agentUser.value.isNullOrEmpty()) {
        setUserAgent(webSettings, WebData.defaultUserAgent(context))
        return true
    }
    setUserAgent(webSettings, ZtwoSettings.agentUser.value)
    return true
}

internal fun WebNestView.setFileUrl(fileUrl: String?, fileSourceUrl: String?) {
    this.fileUrl = fileUrl
    this.fileSourceUrl = fileSourceUrl
    if (fileUrl.isNullOrEmpty() && isOfflineMht(fileSourceUrl)) {
        this.fileUrl = offlineUrlFor(fileSourceUrl)
    }
}

internal fun WebNestView.setBarColors(barColor: Int, color: Int) {
    var color = color
    this.barColor = barColor
    if (barColor == 0) {
        color = 0
    }
    barColor2 = color
}

internal fun WebNestView.setAddPage(addPageState: Boolean) {
    if (this.applied.addPageState != addPageState) {
        this.applied.addPageState = addPageState
        if (addPageState) {
            clearHistory()
        }
    }
}

internal fun WebNestView.setAdsChanged(adsChanged: Boolean) {
    this.blocking.adsChanged = adsChanged
}

internal fun WebNestView.setBackListener(webBackListener: WebBackListener?) {
    backNav.backListener = webBackListener
}

internal fun WebNestView.setBackTab(backTab: Boolean) {
    this.backNav.backTab = backTab
}

internal fun WebNestView.setBlankPage(blankPageUrl: String?) {
    this.blank.blankPageUrl = blankPageUrl
}

internal fun WebNestView.setDarkUi(darkUiState: Boolean) {
    this.applied.darkUiState = darkUiState
    quickPanel?.setColor(true)
    errors.sslView?.applyDark()
    errors.crashView?.applyDark()
    netErrorView?.applyDark()
}

internal fun WebNestView.setDarkWeb(darkWebState: Boolean) {
    this.applied.darkWebState = darkWebState
    applied.themeImgState = BrowserSettings.themeImg.value
    applied.imgBrightState = BrowserSettings.imgBright.value
    val url = getUrl()
    val host = UrlUtil.hostOf(url, true)
    if (WebData.lacksAlgorithmicDark()) {
        WebData.applyDesktopMode(this, url, host, darkWebState)
    } else {
        setAlgorithmicDark(getSettings(), darkWebState)
        if (WebData.needsDesktopMode(url, host)) {
            WebData.applyDesktopMode(this, url, host, darkWebState)
        }
    }
    if (coversPage()) {
        barColor = 0
        barColor2 = 0
    }
    invalidate()
}

internal fun WebNestView.applyDeskMode(desktop: Boolean) {
    // desktop for all tabs makes every page desktop, unless this tab was switched back to mobile from the menu
    if (BrowserSettings.deskLock.value && !mobileChosen) {
        deskMode = true
    } else {
        deskMode = desktop
    }
}

internal fun WebNestView.setDetached(detached: Boolean) {
    this.detached = detached
    if (detached) {
        stopIfLoading()
    }
}

internal fun WebNestView.setDocChecked(url: String?) {
    checkedDocUrl = taggedUrl(url)
}

internal fun WebNestView.setErrorView(sslShown: Boolean) {
    errors.sslView?.let { webSslView ->
        this.errors.sslShown = sslShown
        webSslView.setVisibility(if (sslShown) View.VISIBLE else View.INVISIBLE)
    }
    errors.crashView?.let { webCrashView ->
        errors.crashShown = sslShown
        webCrashView.setVisibility(if (sslShown) View.VISIBLE else View.INVISIBLE)
    }
    netErrorView?.setVisibility(if (sslShown) View.VISIBLE else View.INVISIBLE)
}

internal fun WebNestView.setHasIcon(hasIcon: Boolean) {
    this.hasIcon = hasIcon
}

internal fun WebNestView.setHideImage(hideImageState: Boolean) {
    this.applied.hideImageState = hideImageState
    getSettings().setLoadsImagesAutomatically(!hideImageState)
}

internal fun WebNestView.setHtmlListener(webHtmlListener: WebHtmlListener?) {
    htmlListener = webHtmlListener
}

internal fun WebNestView.setListener(webViewListener: WebViewListener?) {
    viewListener = webViewListener
}

internal fun WebNestView.setNewsPrepared(list: MutableList<QuickItem?>?) {
    quickPanel?.setNewsPrepared(list)
    startHost?.news?.onTranslated(list)
}

internal fun WebNestView.setNewsProgress(newsProgress: Int) {
    quickPanel?.newsProgress = newsProgress
    startHost?.news?.onProgress(newsProgress)
}

internal fun WebNestView.setNoAutofill(noAutofill: Boolean) {
    try {
        setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS)
    } catch (e: Exception) {
        AppLog.skipped("WebNestViewFlags.setNoAutofill", e)
    }
}

internal fun WebNestView.setPreRaster(preRasterState: Boolean) {
    this.applied.preRasterState = preRasterState
    getSettings().setOffscreenPreRaster(preRasterState)
}

internal fun WebNestView.setQuickControl(quickControl: QuickControl?) {
    quickControl?.setQuickView(quickPanel)
    quickPanel?.setQuickControl(quickControl)
}

internal fun WebNestView.setQuickEditMode(dragIndex: Int) {
    quickPanel?.setQuickEditMode(dragIndex)
}

internal fun WebNestView.setQuickListener(webQuickListener: WebQuickListener?) {
    quickListener = webQuickListener
}

internal fun WebNestView.setQuickSearch(quickSearch: Boolean) {
    quickPanel?.setQuickSearch(quickSearch)
}

internal fun WebNestView.setScrollPos(scrollPosState: Int) {
    this.applied.scrollPosState = scrollPosState
    if (scrollPosState != 0) {
        setVerticalScrollBarEnabled(false)
    } else {
        setVerticalScrollBarEnabled(true)
    }
}

internal fun WebNestView.setTextSize(textSizeState: Int) {
    this.applied.textSizeState = textSizeState
    getSettings().setTextZoom(textSizeState)
}

internal fun WebNestView.setTransLoaded(isOk: Boolean) {
    quickPanel?.setTransLoaded(isOk)
    startHost?.news?.onTranslatedDone(isOk)
}

internal fun WebNestView.setUrlChanged(currentUrl: String?) {
    this.currentUrl = currentUrl
    removeSslView()
    removeCrashView(null)
    hasIcon = false
}

internal fun WebNestView.setViewCookie(context: Context?) {
    MainApp.applyCookieSetting(context)
    val cookiesOn = MainApp.cookiesAllowed(true)
    val cookieState = if (cookiesOn) 1 else 2
    if (this.applied.cookieState == cookieState) {
        return
    }
    this.applied.cookieState = cookieState
    MainApp.setThirdPartyCookies(context, this, cookiesOn)
}

internal fun WebNestView.setWebLoading(loading: Boolean) {
    this.loading = loading
}

internal fun WebNestView.setWebVisible(visibility: Int) {
    if (visibility != View.VISIBLE) {
        shade.clearBackdrop()
    }
}

internal fun WebNestView.isDesktopAgent(): Boolean {
    if (deskMode) {
        return true
    }
    val agent: String? = ZtwoSettings.agentUser.value
    val length = if (ZtwoSettings.agentType.value <= 100 || agent == null) 0 else agent.length
    if (ZtwoSettings.agentType.value <= 100 || agent == null || length == 0 || !agent.startsWith("Mozilla/5.0 (") || length <= 13) {
        return false
    }
    if (agent.startsWith("X11", 13)) {
        return length > 16 && agent.indexOf("Android", 16) == -1
    }
    return agent.startsWith("Windows NT", 13) && length > 23 && agent.indexOf(
        "Android",
        23
    ) == -1
}
