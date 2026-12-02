package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeHost
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlSites.isHitomi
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
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Content blocking of one page: the ad and clean-up state (host, address, scan and recheck flags, the pending run), the blocked counts and the task that runs the clean-up scripts. Held by [WebNestView.blocking].
 */
class PageBlocking(private val view: WebNestView) {
    var adsRunning: Boolean = false
        private set
    internal var adsChanged: Boolean = false
    var cleanCheckJs: String? = null
    var adsRecheck: Boolean = false
    var cleanNewPageIn: Boolean = false
    var cleanUrlIn: String? = null
    var adsHost: String? = null
    var cleanBaseHostIn: String? = null
    var adsBareHost: String? = null
    var cleanHostIn: String? = null
    var cleanScanHtmlIn: Boolean = false
    var cleanAdsRecheckIn: Boolean = false
    var cleanNewPage: Boolean = false
    var cleanUrl: String? = null
    var cleanBaseHost: String? = null
    var cleanHost: String? = null
    var cleanScanHtml: Boolean = false
    var blockUrl: String? = null
    var cleanAdsRecheck: Boolean = false
    var adsBlocked: Int = 0
    var cleanDoneUrl: String? = null
    var popsBlocked: Int = 0

    private fun contentBlockTask(): Runnable {
        fun cleanCheckCallback(): ValueCallback<String> {
            fun injectBlockerStep(): Runnable {
                return Runnable {
                    val newPage = cleanNewPage
                    val url = cleanUrl
                    val baseHost = cleanBaseHost
                    val host = cleanHost
                    val scanHtml = cleanScanHtml
                    val scanFlag = cleanAdsRecheck
                    val doneUrl = cleanDoneUrl
                    cleanNewPage = false
                    cleanUrl = null
                    cleanBaseHost = null
                    cleanHost = null
                    cleanScanHtml = false
                    cleanAdsRecheck = false
                    cleanDoneUrl = null
                    if (url.isNullOrEmpty()) {
                        adsRunning = false
                        return@Runnable
                    }
                    // Filtering (network, cosmetic, scriptlets) is done by the uBlock Origin-compatible engine
                    // (UboFilter / UboCosmetic at document start). Left here: two site fixes of the app.
                    if (!newPage && !doneUrl.isNullOrEmpty() && doneUrl.contains(url)) {
                        if (UrlSites.isYouTubeHost(host) && view.uiHandler != null) {
                            view.uiHandler?.postDelayed(Runnable { view.hideYouTubeAds() }, 1000L)
                        }
                    } else if (UrlSites.isHitomi(host)) {
                        evalJs(
                            view,
                            "(function(){if(document.head&&!document.getElementById('sb_hmg_style')){var ele=document.createElement('style');ele.id='sb_hmg_style';ele.innerText='*{min-height:0px !important;}';document.head.appendChild(ele);}})();",
                            true
                        )
                    }
                    adsRunning = false
                }
            }
            return object : ValueCallback<String> {
                override fun onReceiveValue(value: String?) {
                    val doneUrl = value
                    if (view.scrollHelper == null) {
                        return
                    }
                    val cleanNewPageIn = this@PageBlocking.cleanNewPageIn
                    val cleanUrlIn = this@PageBlocking.cleanUrlIn
                    val cleanBaseHostIn = this@PageBlocking.cleanBaseHostIn
                    val cleanHostIn = this@PageBlocking.cleanHostIn
                    val cleanScanHtmlIn = this@PageBlocking.cleanScanHtmlIn
                    val cleanAdsRecheckIn = this@PageBlocking.cleanAdsRecheckIn
                    this@PageBlocking.cleanNewPageIn = false
                    this@PageBlocking.cleanUrlIn = null
                    this@PageBlocking.cleanBaseHostIn = null
                    this@PageBlocking.cleanHostIn = null
                    this@PageBlocking.cleanScanHtmlIn = false
                    this@PageBlocking.cleanAdsRecheckIn = false
                    if (cleanUrlIn.isNullOrEmpty()) {
                        adsRunning = false
                        return
                    }
                    cleanNewPage = cleanNewPageIn
                    cleanUrl = cleanUrlIn
                    cleanBaseHost = cleanBaseHostIn
                    cleanHost = cleanHostIn
                    cleanScanHtml = cleanScanHtmlIn
                    cleanAdsRecheck = cleanAdsRecheckIn
                    cleanDoneUrl = doneUrl
                    view.runInBackground(injectBlockerStep())
                }
            }
        }
        return Runnable {
            if (view.scrollHelper == null) {
                return@Runnable
            }
            val cleanCheckJs = this.cleanCheckJs
            this.cleanCheckJs = null
            view.evaluateJavascript(cleanCheckJs ?: "", cleanCheckCallback())
        }
    }

    fun startAdsClean(cleanUrlIn: String?, adsHost: String?, cleanScanHtmlIn: Boolean) {
        val adsRecheck = this.adsRecheck
        this.adsRecheck = false
        if (DataBookAds.instance(view.getContext()).hasSiteOf(cleanUrlIn, adsHost)) {
            adsRunning = false
            return
        }
        if (!MainUtil.sameObject(this.adsHost, adsHost)) {
            this.adsHost = adsHost
            this.adsBareHost = UrlUtil.stripHostPrefix(adsHost)
        }
        val adsBareHost = this.adsBareHost
        if (adsBareHost.isNullOrEmpty()) {
            adsRunning = false
            return
        }
        cleanCheckJs = "(function(){if(document.getElementById('sb_cln_style')){return '$cleanUrlIn';}else{return 0;}})();"
        val adsChanged = this.adsChanged
        this.adsChanged = false
        cleanNewPageIn = adsChanged
        this.cleanUrlIn = cleanUrlIn
        cleanBaseHostIn = adsHost
        cleanHostIn = adsBareHost
        this.cleanScanHtmlIn = cleanScanHtmlIn
        cleanAdsRecheckIn = adsRecheck
        val handler = view.uiHandler ?: return
        handler.post(contentBlockTask())
    }

    fun resetBlockCounts(newBlockUrl: String?) {
        if (!BrowserSettings.adsBlock.value && BrowserSettings.popBlock.value == 0) {
            this.blockUrl = null
            adsBlocked = 0
            popsBlocked = 0
            return
        }
        val blockUrl = this.blockUrl
        if (blockUrl.isNullOrEmpty() || !MainUtil.sameObject(blockUrl, newBlockUrl)) {
            adsBlocked = 0
            popsBlocked = 0
        } else {
            if (!BrowserSettings.adsBlock.value) {
                adsBlocked = 0
            }
            if (BrowserSettings.popBlock.value == 0) {
                popsBlocked = 0
            }
        }
        this.blockUrl = newBlockUrl
    }

    fun cleanEngine(): WebClean? {
        val webClean = view.webCleanCache
        if (webClean != null) {
            return webClean
        }
        val cleaner = MainApp.webClean(view.getContext(), false)
        view.webCleanCache = cleaner
        return cleaner
    }

    fun setAdsRunning(adsRunning: Boolean) {
        this.adsRunning = adsRunning
    }

    val blockedCount: Int
        get() {
            if (!view.coversPage()) {
                return this.adsBlocked + this.popsBlocked
            }
            this.blockUrl = null
            this.adsBlocked = 0
            this.popsBlocked = 0
            return 0
        }
}
