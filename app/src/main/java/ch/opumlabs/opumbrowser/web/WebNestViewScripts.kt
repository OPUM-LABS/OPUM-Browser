package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.main.TextFormat.trimTrailingSlash
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.PageScripts.evalPageJs
import ch.opumlabs.opumbrowser.main.UrlSites.isGoogleSearch
import ch.opumlabs.opumbrowser.main.PageScripts.appendAmpJs
import ch.opumlabs.opumbrowser.main.PageScripts.youTubeNoAdsJs
import ch.opumlabs.opumbrowser.main.PageScripts.youTubeNewTabJs
import ch.opumlabs.opumbrowser.main.PageScripts.viewportJs
import ch.opumlabs.opumbrowser.main.FileNames.isImagePath
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.main.PageScripts.injectOverlayJs
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.insert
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
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.web.WebNestView.WebStyleListener
import ch.opumlabs.opumbrowser.data.book.DataBookOver
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.PageScripts
import ch.opumlabs.opumbrowser.main.SiteDarkStyles

internal fun WebNestView.injectAmpJsTask() {
    if (!alive) return
    val sb = appendAmpJs(null)
    sb.insert(0, "(function(){")
    sb.append("})();")
    evalJs(this, sb.toString(), true)
}

internal fun WebNestView.applyStyleTask(): Runnable {
    fun styleResultCallback(): ValueCallback<String> {
        fun applyStyleStep() {
            val page = this
            val styleStateDone = page.styling.styleStateDone
            val styleUrl = page.styling.styleUrl
            page.styling.styleUrl = null
            val host = UrlUtil.hostOfUrl(styleUrl, true)
            var hasStyle = false
            if (START_URL != styleUrl) {
                val isYouTube = UrlSites.isYouTubeHost(host)
                val js = StringBuilder().append("(function(){")
                var sb: StringBuilder? = js
                val pageState = page.pageState
                if (pageState == 0 || pageState == 2) {
                    js.append("function myPageLong(){var cl=")
                    js.append(page.longHeight)
                    js.append(";return (cl>0)&&(document.documentElement.scrollHeight>cl);}function myPageComp(){return document.readyState=='complete';}function myPageState(){if(!android||!android.onPageState){return false;}var be=document.body;if(be&&be.hasChildNodes()){android.onPageState(myPageLong()?4:myPageComp()?3:2);return true;}if(myPageComp()){android.onPageState(1);return true;}return false;}if(!myPageState()){document.addEventListener('readystatechange',myPageState);}")
                }
                if (isYouTube) {
                    if (BrowserSettings.adsBlock.value) {
                        val jsPart = PageScripts.youTubeNoAdsJs()
                        if (!jsPart.isNullOrEmpty()) {
                            sb?.append(jsPart)
                        }
                    }
                    if (ZtwoSettings.addPage.value || (ZtwoSettings.tabOpen.value and 2) == 2) {
                        val jsPart = PageScripts.youTubeNewTabJs()
                        if (!jsPart.isNullOrEmpty()) {
                            sb?.append(jsPart)
                        }
                    }
                } else if (PdfSettings.blockAmp.value && UrlSites.isGoogleSearch(styleUrl)) {
                    sb = appendAmpJs(sb)
                }
                val darkStyle = SiteDarkStyles.forPage(styleUrl, host, AppState.darkWeb, false)
                if (!darkStyle.isNullOrEmpty()) {
                    sb?.append(darkStyle)
                }
                val viewportJs = PageScripts.viewportJs(sb, page, styleUrl, host)
                val userFont = ZoneSettings.userFont.value
                if (userFont || ZoneSettings.fontBold.value) {
                    val bold = ZoneSettings.fontBold.value
                    if (userFont || bold) {
                        viewportJs.append("if(document.head&&!document.getElementById('sb_font_style')){var ele=document.createElement('style');ele.id='sb_font_style';ele.innerText='")
                        if (userFont) {
                            viewportJs.append("@font-face{font-family:opum_user_font;src:url(\"opum_user_font.ttf\")}")
                        }
                        if (host.isNullOrEmpty() || !host.endsWith("facebook.com")) {
                            viewportJs.append("*:not([class*=\"icon\"],[class^=\"fa\"],ion-icon){")
                        } else {
                            viewportJs.append("*:not([class*=\"icon\"],[class^=\"fa\"],ion-icon,span[class=\"f3\"],span[class=\"f5\"]){")
                        }
                        if (userFont) {
                            viewportJs.append("font-family:opum_user_font !important;")
                        }
                        if (bold) {
                            viewportJs.append("font-weight:bold !important;")
                        }
                        viewportJs.append("}';document.head.appendChild(ele);}")
                    }
                }
                if (BrowserSettings.headMode() == 1 && styleStateDone != -1) {
                    viewportJs.append("if(android&&android.onThemeDet){")
                    if (isYouTube || isImagePath(styleUrl)) {
                        viewportJs.append("android.onThemeDet('")
                        viewportJs.append(styleStateDone)
                        viewportJs.append("','btc');}")
                    } else {
                        // a site may give one theme colour per light / dark mode (media="(prefers-color-scheme: ...)"): the one that
                        // applies now, not simply the first (heise.de: the dark one made the bar dark in light mode, 2026-12-11)
                        viewportJs.append("if(document.head){var tema=null;document.querySelectorAll(\"meta[name=theme-color]\").forEach(function(m){try{if(!tema&&(!m.media||window.matchMedia(m.media).matches))tema=m;}catch(e){}});if(tema){android.onThemeDet('")
                        viewportJs.append(styleStateDone)
                        viewportJs.append("',tema.content);}else{android.onThemeDet('")
                        viewportJs.append(styleStateDone)
                        viewportJs.append("',null);}}}")
                    }
                }
                if (!host.isNullOrEmpty()) {
                    viewportJs.append("document.addEventListener(\"contextmenu\",function(evt){window.sblong=evt.target||evt.srcElement;android.onLongParse();});")
                    if (host.endsWith("meeco.kr")) {
                        viewportJs.append("if(document.head){var mece=document.createElement('style');mece.innerText='").append("div[style*=\"position:absolute;z-index:\"]{display:none !important;}div[class*=\"xe_content\"]{opacity:1 !important;}").append("';document.head.appendChild(mece);}")
                    }
                }
                if (ZoneSettings.gesCenter.value != 2) {
                    viewportJs.append("var elw=document.querySelectorAll(\"*[style*='translate']\");").append("if(elw&&(elw.length>0)){for(var i=0;i<elw.length;i++){").append("elw[i].addEventListener(\"touchstart\",function(){android.onSlideDet();});}}")
                }
                viewportJs.append("})();")
                evalJs(page, viewportJs.toString(), true)
            }
            if (host.isNullOrEmpty()) {
                return
            }
            if (TtsSettings.checkOver.value != 0) {
                val dataBookOver = DataBookOver.instance(page.context)
                try {
                    val paths: ArrayList<String?>? = dataBookOver.paths
                    if (!paths.isNullOrEmpty()) {
                        val trimmedUrl = trimTrailingSlash(styleUrl)
                        if (!trimmedUrl.isNullOrEmpty()) {
                            if (paths.contains(trimmedUrl)) {
                                hasStyle = true
                            } else if (!host.isNullOrEmpty()) {
                                hasStyle = paths.contains(host)
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebNestView.applyStyleStep", e)
                }
                if (!hasStyle) {
                    if (TtsSettings.checkOver.value == 1) {
                        page.injectOverlay(styleUrl, true)
                    } else {
                        PageScripts.injectOverlayJs(page)
                    }
                }
            } else {
                page.styling.overlayUrl = null
            }
            if (!host.endsWith("namu.wiki")) return
            val handler = page.uiHandler ?: return
            handler.postDelayed(page.namuFixTask(), 800L)
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                styling.styleRunning = false
                val state = styling.styleState
                val listener = styling.styleListener
                if ("0" == value) {
                    // Style not applied yet: try again.
                    this@applyStyleTask.applyPageStyle(false, state, listener)
                    return
                }
                styling.styleJs = null
                if (pageState != 4) {
                    if ("4" == value) {
                        setPageState(4)
                    } else if ("2" == value) {
                        setPageState(2)
                    }
                }
                if (!alive) {
                    return
                }
                listener?.onStyleApplied()
                styling.styleStateDone = state
                styling.styleUrl = getUrl()
                runInBackground { applyStyleStep() }
            }
        }
    }
    return Runnable {
        if (!alive) {
            styling.styleRetries = 0
            styling.styleRunning = false
            return@Runnable
        }
        if (styling.styleJs.isNullOrEmpty()) {
            styling.styleJs =
                "function myPageLong(){var cl=" + longHeight + ";return (cl>0)&&(document.documentElement.scrollHeight>cl);}(function(){if(!document.head)return 0;var be=document.body;if(be&&be.hasChildNodes()){return myPageLong()?4:2;}return 1;})();"
        }
        evaluateJavascript(styling.styleJs ?: "", styleResultCallback())
    }
}

internal fun WebNestView.namuFixTask(): Runnable {
    fun namuFix() {
        val namuUrl = this.namuUrl
        this.namuUrl = null
        val host = UrlUtil.hostOf(namuUrl, true)
        if (host.isNullOrEmpty() || !host.endsWith("namu.wiki")) {
            return
        }
        evalPageJs(this, namuUrl, host)
    }
    return Runnable {
        if (alive) {
            this.namuUrl = getUrl()
            runInBackground(Runnable { namuFix() })
        }
    }
}

internal fun WebNestView.injectOverlayTask(): Runnable = Runnable {
    injectOverlay(styling.overlayUrl, false)
}

internal fun WebNestView.hideYouTubeAds() {
    if (!alive) {
        return
    }
    val selectors = "ad-slot-renderer,ytm-companion-ad-renderer,ytm-promoted-sparkles-text-search-renderer,ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer"
    if (selectors.isNullOrEmpty()) {
        return
    }
    evalJs(
        this,
        "(function(){{var eles=document.querySelectorAll('" + selectors + "');if(eles&&(eles.length>0)){for(var i=0;i<eles.length;i++){var ele=eles[i];var par=ele.parentNode;if(par){par.removeChild(ele);}else{ele.style.display='none';}}}}})();",
        false
    )
}

internal fun WebNestView.docCheck() {
    val docCheckUrl = this.docCheckUrl
    this.docCheckUrl = null
    val host = UrlUtil.hostOfUrl(docCheckUrl, true)
    val shortHost = UrlUtil.stripHostPrefix(host)
    if (shortHost.isNullOrEmpty()) {
        return
    }
    // no page scan any more: the uBlock Origin-compatible engine does it in the page (UboCosmetic)
    setDocChecked(docCheckUrl)
}

internal fun WebNestView.evalJsRawTask(script: String, callback: ValueCallback<String>?) {
    evalJsRaw(script, callback)
}

internal fun WebNestView.applyDarkImageStyle(pageUrl: String?, pageHost: String?) {
    applied.themeImgState = BrowserSettings.themeImg.value
    applied.imgBrightState = BrowserSettings.imgBright.value
    if (!AppState.darkWeb || START_URL == pageUrl) {
        return
    }
    val sb =
        StringBuilder("(function(){{var edk=document.getElementById('sb_dark_style');if(edk){document.head.removeChild(edk);}}")
    val darkStyle = SiteDarkStyles.forPage(pageUrl, pageHost, true, true)
    if (!darkStyle.isNullOrEmpty()) {
        sb.append(darkStyle)
    }
    sb.append("})();")
    evalJs(this, sb.toString(), true)
}

internal fun WebNestView.injectOverlay(overlayUrl: String?, show: Boolean) {
    if (alive) {
        if (!MainUtil.sameObject(this.styling.overlayUrl, overlayUrl)) {
            this.styling.overlayUrl = overlayUrl
            PageScripts.injectOverlayJs(this)
            return
        }
        if (show) {
            styling.overlayRetries = 0
        } else {
            val retries = styling.overlayRetries + 1
            styling.overlayRetries = retries
            if (retries > 3) {
                return
            }
        }
        PageScripts.injectOverlayJs(this)
        val handler = uiHandler ?: return
        val runnable = styling.overlayRunnable
        handler.removeCallbacks(runnable)
        uiHandler?.postDelayed(runnable, 400L)
    }
}

internal fun WebNestView.applyJsBlock(pageUrl: String?, pageHost: String?, enabled: Boolean) {
    if (applied.enableJsState) {
        if (DataBookJava.instance(getContext()).hasSiteOf(pageUrl, pageHost)) {
            setEnableJs(false)
            if (enabled) {
                reload()
                return
            }
            return
        }
        return
    }
    if (DataBookJava.instance(getContext()).hasSiteOf(pageUrl, pageHost)) {
        return
    }
    setEnableJs(true)
    if (enabled) {
        reload()
    }
}

internal fun WebNestView.applyPageStyle(enabled: Boolean, styleState: Int, webStyleListener: WebStyleListener?) {
    if (enabled) {
        this.styling.styleRetries = 10
    }
    this.styling.styleState = styleState
    styling.styleListener = webStyleListener
    if (styling.styleRunning) {
        return
    }
    styling.styleRunning = true
    val styleRetries = this.styling.styleRetries
    if (styleRetries <= 0) {
        styling.styleRunning = false
        return
    }
    this.styling.styleRetries = styleRetries - 1
    if (!alive) {
        this.styling.styleRetries = 0
        styling.styleRunning = false
    } else {
        val handler = uiHandler ?: return
        handler.post(applyStyleTask())
    }
}

internal fun WebNestView.setEnableJs(enableJsState: Boolean) {
    this.applied.enableJsState = enableJsState
    getSettings().setJavaScriptEnabled(enableJsState)
}
