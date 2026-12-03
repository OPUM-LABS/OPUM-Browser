package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.TextFormat.indexOfWord
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.siteNameOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostLabelUpper
import ch.opumlabs.opumbrowser.main.UrlUtil.hostNameOf
import ch.opumlabs.opumbrowser.main.WebData.setAlgorithmicDark
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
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
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isImageExt
import ch.opumlabs.opumbrowser.main.UrlSites.isDcinsideImage
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.schemeKind
import ch.opumlabs.opumbrowser.main.UrlUtil.pathOfUrl
import ch.opumlabs.opumbrowser.main.TextFormat.compareStrings
import ch.opumlabs.opumbrowser.script.CriterionMatcher.matches
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainUrl.isMediaUrl
import ch.opumlabs.opumbrowser.web.WebClean.WebCleanListener
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.os.Bundle
import android.content.Intent
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.main.MainWebDestroy
import ch.opumlabs.opumbrowser.db.DbUtil
import android.os.Looper
import android.view.MotionEvent
import android.os.Build
import ch.opumlabs.opumbrowser.web.WebVideoFrame
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabLimitListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabViewListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevPageListener
import ch.opumlabs.opumbrowser.view.MyTouchFrame
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevBackListener
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.web.WebNestLayout
import ch.opumlabs.opumbrowser.web.WebSearchAdapter
import ch.opumlabs.opumbrowser.view.MyEditAuto.KeyBackListener
import ch.opumlabs.opumbrowser.script.ScriptCriteria
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import android.content.Context
import android.content.res.Configuration
import android.database.Cursor
import android.os.Handler
import android.os.Message
import android.view.ActionMode
import android.view.ContextMenu
import android.view.ContextMenu.ContextMenuInfo
import android.view.KeyEvent
import android.view.View
import android.webkit.URLUtil
import java.lang.Exception
import java.util.ArrayList
import java.util.Comparator
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.main.UrlUtil

@Suppress("deprecation")
class WebViewActivity : MainActivity() {
    /** The touch handling (was the 6,100-line dispatchTouchEvent; see WebTouchController). */
    val touch = WebTouchController(this)

    /** The activity's state, grouped by feature (see WebViewActivityState.kt). */
    /** The application context while the browser is alive (null after it is destroyed). */
    var appContext: Context? = null
    /** Find in page (the find bar). */
    val pageFind = PageFind(this)
    val pageBars = PageBars(this)
    val pageButtons = PageButtons(this)
    val pageQuick = PageQuick(this)
    val pageTabs = PageTabs(this)
    val pageVideo = PageVideo(this)
    val translateBar = TranslateBar(this)
    val videoState = WebVideoState()
    val translateState = WebTranslateState()
    val speechState = WebSpeechState()
    val tabsState = WebTabsState()
    val quickState = WebQuickState()
    val downloadsState = WebDownloadsState()
    val barsState = WebBarsState()
    val floatingState = WebFloatingState()
    val dialogsState = WebDialogsState()
    val pageState = WebPageState()
    val miscState = WebMiscState()
    val bridgeState = WebBridgeState()
    val savedSettings = WebSavedSettings()
    val securityState = WebSecurityState()
    val captureState = WebCaptureState()
    val gestureState = WebGestureState()
    val permissionState = WebPermissionState()
    val newsState = WebNewsState()
    val handState = WebHandModeState()
    val areaState = WebAreaState()
    val longPressState = WebLongPressState()
    /** The tab overview waits for the page's picture (one frame); a second tap meanwhile is ignored. */
    internal var overviewCapturing = false
    var newIntentPending: Boolean = false
    var isPaused: Boolean = false
    var isClosing: Boolean = false
    var hasWindowFocusNow: Boolean = false
    var focusPending: Boolean = false
    var currentPage: WebNestView? = null
    var secureFlagOn: Boolean = false
    var currentTabIndex: Int = 0
    /** The screenshot preview in the corner (takeScreenshot), while shown. */
    internal var screenshotPreview: ScreenshotPreview? = null
    /** The QR scanner of the address bar's QR button (2026-11-27): ZXing's camera screen; the result goes to [onQrScanned]. */
    internal val qrScanner = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result -> onQrScanned(result.contents) }
    /** Camera access for the scanner, asked by the app first (the scanner's own message for a missing camera is wrong). */
    internal val qrCamera = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchQrScanner() else ch.opumlabs.opumbrowser.main.MainUtil.showToast(this, AppR.string.permission_denied)
    }
    var isExiting: Boolean = false
    var launchedExternally: Boolean = false
    var videoFrame: WebVideoFrame? = null
    var launchUrl: String? = null
    /**
     * The start page is shown. The bars are round only there (with a background picture): a change reshapes them, or a
     * web page kept the start page's round bar (seen once the glass look drew its edge, 2026-12-03).
     */
    var onStartPage: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (webCoord != null) pageBars.tintBarFrames(barsState.themeColor)
        }
    var setupLock: Any? = null
    var webDestroy: MainWebDestroy? = null
    var webCoord: MyWebCoord? = null


    var pageLayout: WebNestLayout? = null

    var animFrame: WebNestFrame? = null
    var lastBackTime: Long = 0
    val insetTask: Runnable = keyboardRelayout(this@WebViewActivity)
    val keyBackListener: KeyBackListener = pageQuick.quickBackListener()
    val webCleanListener: WebCleanListener = webCleanListener(this@WebViewActivity)
    val videoRateRetry: Runnable = videoRateInject(this@WebViewActivity)
    val videoActionRetry: Runnable = videoRateInjectForce(this@WebViewActivity)
    val progressTask: Runnable = Runnable { updateProgress(this@WebViewActivity) }
    val pageViewTask: Runnable = Runnable { this@WebViewActivity.pageButtons.scrollStopped() }
    val `in`: Runnable = Runnable { handModeEnterApply(this@WebViewActivity) }
    val handExitTask: Runnable = Runnable { handModeExitApply(this@WebViewActivity) }
    val touchTask: Runnable = Runnable { this@WebViewActivity.pageButtons.showFloatingButtons() }
    val floatingRefreshTask: Runnable = Runnable { this@WebViewActivity.pageButtons.refreshFloatingButtons() }

    /** Receives the link / image under the finger from WebView.requestFocusNodeHref (a Message target, so a Handler). */
    internal class AnchorHandler(private val webViewActivity: WebViewActivity, var linkUrl: String?, var srcUrl: String?) :
        Handler(Looper.getMainLooper()) {
        var title: String? = null

        override fun handleMessage(message: Message) {
            val href: String?
            val imageSrc: String?
            if (webViewActivity.isDestroyed) {
                return
            }
            val data: Bundle? = message.data
            if (data == null) {
                href = null
                imageSrc = null
            } else {
                href = cleanUrl(Companion.bundleString("url", data))
                imageSrc = cleanUrl(Companion.bundleString("src", data))
                val bundleTitle = Companion.bundleString("title", data)
                title = bundleTitle
                if (!bundleTitle.isNullOrEmpty()) {
                    title = bundleTitle.trim { it <= ' ' }
                }
            }
            if (!linkUrl.isNullOrEmpty() || srcUrl.isNullOrEmpty()) {
                if (linkUrl.isNullOrEmpty() || !srcUrl.isNullOrEmpty()) {
                    if (isMediaUrl(imageSrc)) {
                        srcUrl = imageSrc
                    } else if (isMediaUrl(href)) {
                        srcUrl = href
                    }
                    if (URLUtil.isNetworkUrl(href) && href != srcUrl) {
                        linkUrl = href
                    } else if (URLUtil.isNetworkUrl(imageSrc) && imageSrc != srcUrl) {
                        linkUrl = imageSrc
                    }
                } else if (URLUtil.isNetworkUrl(href) && href != linkUrl) {
                    srcUrl = href
                } else if (URLUtil.isNetworkUrl(imageSrc) && imageSrc != linkUrl) {
                    srcUrl = imageSrc
                }
            } else if (URLUtil.isNetworkUrl(href) && href != srcUrl) {
                linkUrl = href
            } else if (URLUtil.isNetworkUrl(imageSrc) && imageSrc != srcUrl) {
                linkUrl = imageSrc
            }
            val src = srcUrl
            if (!src.isNullOrEmpty() && !src.startsWith("data:image/") && !src.startsWith(
                    "blob:"
                ) && WebClean.isPlainHostUrl(src)
            ) {
                if (linkUrl.isNullOrEmpty()) {
                    linkUrl = srcUrl
                }
                srcUrl = null
            }
            val link = linkUrl
            val source = srcUrl
            val titleText = title
            if (webViewActivity.longPressState.longPressHandled || webViewActivity.videoFrame != null) {
                return
            }
            if (webViewActivity.longPressState.longPressLinkUrl.isNullOrEmpty()) {
                webViewActivity.longPressState.longPressLinkUrl = link
            }
            if (webViewActivity.longPressState.longPressSrcUrl.isNullOrEmpty()) {
                webViewActivity.longPressState.longPressSrcUrl = source
            }
            if (webViewActivity.longPressState.longPressTitle.isNullOrEmpty()) {
                webViewActivity.longPressState.longPressTitle = titleText
            }
            webViewActivity.longPressState.longPressMessageSeen = true
            webViewActivity.handleLinkLongPress()
        }

        companion object {
            @JvmStatic
            fun bundleString(key: String?, bundle: Bundle): String? {
                try {
                    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) bundle.getString(
                        key,
                        null
                    ) else bundle[key] as String?
                } catch (_: Exception) {
                    return null
                }
            }

            @JvmStatic
            fun cleanUrl(url: String?): String? {
                val length = if (url == null) 0 else url.length
                if (url == null || length == 0) {
                    return url
                }
                try {
                    val httpStart = url.indexOf("http")
                    val start = if (httpStart < 0) 0 else (httpStart + 4)
                    if (httpStart < 0 || start >= length) {
                        return url
                    }
                    var urlEnd = url.indexOf('"', start)
                    if (urlEnd <= httpStart || urlEnd >= length) {
                        urlEnd = url.indexOf('\'', start)
                        if (urlEnd <= httpStart || urlEnd >= length) {
                            urlEnd = length
                        }
                    }
                    return if (httpStart > 0 || urlEnd < length) url.substring(
                        httpStart,
                        urlEnd
                    ) else url
                } catch (_: Exception) {
                    return url
                }
            }

            @JvmStatic
            fun isMediaUrl(url: String?): Boolean {
                if (!url.isNullOrEmpty()) {
                    if (url.startsWith("data:image/") || url.startsWith("blob:")) {
                        return true
                    }
                    if (URLUtil.isNetworkUrl(url)) {
                        if (isImageExt(fileExtOf(url, false))) {
                            return true
                        }
                        return UrlSites.isDcinsideImage(url)
                    }
                }
                return false
            }
        }
    }

    class FaceItem(var url: String?, var index: Int, var label: String?, var isHidden: Boolean) {
        var posterUrl: String? = null
        var fileSize: Long = 0
    }

    class PopItem {
        var type: Int = 0
        var url: String? = null
        var referer: String? = null
        var intentUrl: String? = null
    }

    interface PrevBackListener {
        fun onBack(isLong: Boolean)
    }

    interface PrevPageListener {
        fun onDone()
    }

    /** One load of the address-bar suggestions: [run] in the background, then [deliver] into the drop-down. */
    internal class SuggestionLoad(private val webViewActivity: WebViewActivity) {
        var withHistory: Boolean
        var withBooks: Boolean
        var withQuick: Boolean
        var historyItems: ArrayList<SearchItem?>? = null
        var bookItems: ArrayList<SearchItem?>? = null
        var quickItems: ArrayList<SearchItem?>? = null
        var domains: ArrayList<String?>? = null

        init {
            val sugType = BrowserSettings.sugType.value
            this.withHistory = (sugType and 4) == 4
            this.withBooks = (sugType and 8) == 8
            this.withQuick = (sugType and 16) == 16
        }

        /**
         * Loads the address-bar suggestion sources: recent history (`historyItems`, up to 100 urls within
         * BrowserSettings.historyTime.value days, -1 = all; in secret mode not older than the secret session), bookmarks
         * (`bookItems`, folders skipped) and quick links (`quickItems`), each only when enabled (`withHistory` /
         * `withBooks` / `withQuick`). With ZtwoSettings.autoComp.value the unique domains of all of them go to `domains`.
         */
        fun run(scope: CoroutineScope) {
            val secret = ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey()
            if ((withHistory || ZtwoSettings.autoComp.value) && BrowserSettings.historyTime.value != 0 && !(SyncSettings.secretMode.value && SecretSettings.secretHist.value == 0L)) {
                var since: Long = 0
                if (BrowserSettings.historyTime.value != -1) {
                    since = System.currentTimeMillis() - BrowserSettings.historyTime.value * 86400000L
                    if (SyncSettings.secretMode.value && SecretSettings.secretHist.value > since) {
                        since = SecretSettings.secretHist.value
                    }
                }
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbBookHistory.get(webViewActivity.appContext).writableDatabase,
                        "DbBookHistory_table",
                        arrayOf<String?>("_id", "_path", "_title"),
                        "_secret=? AND _time>?",
                        arrayOf<String?>(secret, since.toString()),
                        "_time DESC"
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        val idColumn = cursor.getColumnIndex("_id")
                        val pathColumn = cursor.getColumnIndex("_path")
                        val titleColumn = cursor.getColumnIndex("_title")
                        if (withHistory && historyItems == null) {
                            historyItems = ArrayList<SearchItem?>()
                        }
                        if (ZtwoSettings.autoComp.value && domains == null) {
                            domains = ArrayList()
                        }
                        var count = 0
                        do {
                            if (!scope.isActive) {
                                cursor.close()
                                return
                            }
                            val path = cursor.getString(pathColumn)
                            if (URLUtil.isNetworkUrl(path)) {
                                if (historyItems != null) {
                                    historyItems?.add(
                                        item(
                                            18,
                                            cursor.getLong(idColumn),
                                            path,
                                            cursor.getString(titleColumn)
                                        )
                                    )
                                }
                                addDomain(path)
                                count++
                            }
                        } while (count < 100 && cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivity.doInBackground", e)
                }
                cursor?.close()
                if (!scope.isActive) {
                    return
                }
            }
            if (withBooks || ZtwoSettings.autoComp.value) {
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbBookWeb.get(webViewActivity.appContext).writableDatabase,
                        "DbBookWeb_table",
                        arrayOf<String?>("_id", "_isdir", "_path", "_title"),
                        "_secret=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()),
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        val idColumn = cursor.getColumnIndex("_id")
                        val dirColumn = cursor.getColumnIndex("_isdir")
                        val pathColumn = cursor.getColumnIndex("_path")
                        val titleColumn = cursor.getColumnIndex("_title")
                        if (withBooks) {
                            bookItems = ArrayList<SearchItem?>()
                        }
                        if (ZtwoSettings.autoComp.value && domains == null) {
                            domains = ArrayList()
                        }
                        do {
                            if (!scope.isActive) {
                                cursor.close()
                                return
                            }
                            if (cursor.getInt(dirColumn) == 1) {
                                continue
                            }
                            val path = cursor.getString(pathColumn)
                            if (!URLUtil.isNetworkUrl(path)) {
                                continue
                            }
                            if (bookItems != null) {
                                bookItems?.add(
                                    item(
                                        17,
                                        cursor.getLong(idColumn),
                                        path,
                                        cursor.getString(titleColumn)
                                    )
                                )
                            }
                            addDomain(path)
                        } while (cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivity.doInBackground", e)
                }
                cursor?.close()
                if (!scope.isActive) {
                    return
                }
            }
            if (!withQuick && !ZtwoSettings.autoComp.value) {
                return
            }
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookQuick.get(webViewActivity.appContext).writableDatabase,
                    "DbBookQuick_table",
                    arrayOf<String?>("_id", "_path", "_title", "_rsv4"),
                    "_secret=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val idColumn = cursor.getColumnIndex("_id")
                    val pathColumn = cursor.getColumnIndex("_path")
                    val titleColumn = cursor.getColumnIndex("_title")
                    val iconColumn = cursor.getColumnIndex("_rsv4")
                    if (withQuick) {
                        quickItems = ArrayList<SearchItem?>()
                    }
                    if (ZtwoSettings.autoComp.value && domains == null) {
                        domains = ArrayList()
                    }
                    do {
                        if (!scope.isActive) {
                            cursor.close()
                            return
                        }
                        val path = cursor.getString(pathColumn)
                        if (!URLUtil.isNetworkUrl(path)) {
                            continue
                        }
                        if (quickItems != null) {
                            val item: SearchItem =
                                item(32, cursor.getLong(idColumn), path, cursor.getString(titleColumn))
                            item.letterColor = cursor.getInt(iconColumn)
                            quickItems?.add(item)
                        }
                        addDomain(path)
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivity.doInBackground", e)
            }
            cursor?.close()
        }

        fun addDomain(path: String?) {
            val domains = domains ?: return
            val domain = pathOfUrl(path, true)
            if (!domain.isNullOrEmpty() && !domains.contains(domain)) {
                domains.add(domain)
            }
        }

        fun deliver() {
            if (webViewActivity.quickState.editingAddress) {
                val history = historyItems
                val bookmarks = bookItems
                val quickLinks = quickItems
                val domainList = domains
                webViewActivity.dialogsState.editAuto?.let { editAuto ->
                    if (ZtwoSettings.autoComp.value) {
                        editAuto.setAutoList(domainList)
                    }
                    val webSearchAdapter = WebSearchAdapter(
                        webViewActivity,
                        history,
                        bookmarks,
                        quickLinks,
                        webViewActivity.onStartPage,
                        !webViewActivity.isSingleBarMode(),
                        BrowserQuickSearchListener(webViewActivity)
                    )
                    webViewActivity.quickState.searchAdapter = webSearchAdapter
                    webViewActivity.dialogsState.editAuto?.setDropDownFilter(webSearchAdapter.searchFilter)
                    webViewActivity.quickState.quickSearch?.setAutoAdapter(webViewActivity.quickState.searchAdapter)
                }
            }
        }

        companion object {
            private fun item(type: Int, id: Long, path: String?, title: String?): SearchItem {
                val item = SearchItem()
                item.type = type
                item.id = id
                item.path = path
                item.urlStart = schemeKind(path)
                item.title = title
                return item
            }
        }
    }

    internal class SortFace : Comparator<FaceItem?> {
        override fun compare(a: FaceItem?, b: FaceItem?): Int {
            val left = a
            val right = b
            if (left == null) {
                return if (right == null) 0 else 1
            }
            if (right == null) {
                return -1
            }
            val leftHidden = left.isHidden
            val rightHidden = right.isHidden
            if (leftHidden) {
                if (!rightHidden) {
                    return 1
                }
            } else if (rightHidden) {
                return -1
            }
            val leftIndex = left.index
            val rightIndex = right.index
            if (leftIndex < rightIndex) {
                return -1
            }
            return if (leftIndex > rightIndex) 1 else 0
        }
    }

    internal class SortName : Comparator<ChildItem?> {
        override fun compare(a: ChildItem?, b: ChildItem?): Int {
            val left = a
            val right = b
            if (left == null) {
                return if (right == null) 0 else 1
            }
            if (right == null) {
                return -1
            }
            val leftName = left.name
            if (leftName.isNullOrEmpty()) {
                return 1
            }
            val rightName = right.name
            if (rightName.isNullOrEmpty()) {
                return -1
            }
            return compareStrings(leftName, rightName, false)
        }
    }

    interface TabAddListener {
        fun onTabAdded(isAdded: Boolean)
    }

    interface TabLimitListener {
        fun onLimitApplied(isChanged: Boolean)
    }

    interface TabViewListener {
        fun onTabView()
    }

    fun addTabPlain(
        webNestFrame: WebNestFrame?,
        url: String?,
        isTop: kotlin.Boolean,
        tabAddListener: TabAddListener?
    ) {
        pageTabs.addTabImpl(webNestFrame, url, isTop, false, false, tabAddListener)
    }

    public override fun dispatchTouchEvent(event: MotionEvent?): kotlin.Boolean =
        touch.dispatch(event) { super.dispatchTouchEvent(it) }

    override fun finish() = lifecycleFinish()

    public override fun onLauncherResult(requestCode: Int, resultCode: Int, intent: Intent?) = handleActivityResult(requestCode, resultCode, intent)

    public override fun onBackRequested() = startEdgeGesture()

    override fun onActionModeFinished(actionMode: ActionMode?) {
        dialogsState.viewReadDialog?.actionModeRef = null
        dialogsState.actionMode = null
        super.onActionModeFinished(actionMode)
    }

    override fun onActionModeStarted(actionMode: ActionMode?) = lifecycleOnActionModeStarted(actionMode, { p0 -> super.onActionModeStarted(p0) })

    /**
     * Android 12L only (minSdk 32): from Android 13 on, back goes through [BackKeyStep] instead. No `super` call on
     * purpose: it would close the activity, while back here first closes popups and steps back in the page / tabs.
     */
    @Deprecated("Deprecated in Java")
    @android.annotation.SuppressLint("MissingSuperCall")
    public override fun onBackPressed() {
        if (dismissPopups()) {
            return
        }
        onBackRequested()
    }

    public override fun onConfigurationChanged(configuration: Configuration) = lifecycleOnConfigurationChanged(configuration, { p0 -> super.onConfigurationChanged(p0) })

    public override fun onCreate(savedInstanceState: Bundle?) = lifecycleOnCreate(savedInstanceState, { p0 -> super.onCreate(p0) })

    override fun glassNavCut(nav: Int, keyboard: Boolean): Int = updateNavUnderBar(nav, keyboard)

    override fun onCreateContextMenu(contextMenu: ContextMenu?, view: View?, contextMenuInfo: ContextMenuInfo?) = lifecycleOnCreateContextMenu(contextMenu, view, contextMenuInfo)

    public override fun onDestroy() = lifecycleOnDestroy({ super.onDestroy() })

    public override fun onKeyDown(keyCode: Int, event: KeyEvent?): kotlin.Boolean = lifecycleOnKeyDown(keyCode, event, { p0, p1 -> super.onKeyDown(p0, p1) })

    override fun onNewIntent(intent: Intent) = lifecycleOnNewIntent(intent, { p0 -> super.onNewIntent(p0) })

    public override fun onPause() = lifecycleOnPause({ super.onPause() })

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) = lifecycleOnRequestPermissionsResult(requestCode, permissions, grantResults, { p0, p1, p2 -> super.onRequestPermissionsResult(p0, p1, p2) })

    public override fun onResume() = lifecycleOnResume({ super.onResume() })

    override fun onStart() {
        super.onStart()
        newIntentPending = true
    }

    /** Android is short of memory: hidden pages are released (web/WebViewActivityMemory, 2026-11-21). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        releaseMemory(level)
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        releaseMemory(android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val webVideoFrame: WebVideoFrame? = if (!miscState.leavingByIntent) videoFrame else null
        if (!miscState.leavingByIntent && webVideoFrame != null) {
            webVideoFrame.enterPipMode(false)
        }
        miscState.leavingByIntent = false
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) = lifecycleOnWindowFocusChanged(hasFocus, { p0 -> super.onWindowFocusChanged(p0) })

    override fun startActivity(intent: Intent?) = lifecycleStartActivity(intent)

    /** Every launch from here leaves the browser on purpose (no picture-in-picture in [onUserLeaveHint]). */
    override fun startActivity(intent: Intent, options: Bundle?) {
        miscState.leavingByIntent = true
        super.startActivity(intent, options)
    }

    public override fun launchExternalForResult(intent: Intent?, requestCode: Int) {
        miscState.leavingByIntent = true
        launchForResult(intent, requestCode)
    }

    fun addTabInGroup(
        webNestFrame: WebNestFrame?,
        url: String?,
        isTop: kotlin.Boolean,
        tabAddListener: TabAddListener?
    ) {
        pageTabs.addTabImpl(webNestFrame, url, isTop, pageTabs.isInTabGroup(currentTabIndex), TtsSettings.autoGroup.value, tabAddListener)
    }

    fun startExternalActivity(intent: Intent?) {
        if (intent == null) {
            return
        }
        miscState.leavingByIntent = true
        super.startActivity(intent)
    }

    fun finishWithCleanup() = finishImpl({ super.finish() })

    companion object {
        /** How long a newly added tab may wait hidden for its page's first paint before it is shown anyway. */
        const val SHOW_ADDED_TAB_MS = 4000L

        /** Returns the first http URL of a `<source>` chunk whose type matches, or null.  */
        @JvmStatic
        fun extractSourceUrl(sources: Array<out String?>?, type: String): String? {
            for (src in sources ?: return null) {
                if (src.isNullOrEmpty() || !src.contains(type)) {
                    continue
                }
                val start = src.indexOf("http")
                if (start == -1) {
                    continue
                }
                val end = src.indexOf('"', start + 4)
                if (end == -1) {
                    continue
                }
                val url = src.substring(start, end)
                if (!url.isNullOrEmpty()) {
                    return url.replace("amp;", "")
                }
            }
            return null
        }

        val Wn: Int
        val Xn: Int
        val Yn: Int
        var Zn: Int = 0

        init {
            val dp = MainApp.dp40
            Wn = dp
            Xn = dp
            Yn = dp / 2
        }

        @JvmStatic
        fun pauseMedia(webView: WebView?) {
            if (webView == null) {
                return
            }
            evalJs(
                webView,
                "(function(){var vds=document.querySelectorAll(\"video,audio\");if(vds&&(vds.length>0)){for(var i=0;i<vds.length;i++){if(!vds[i].paused){vds[i].pause();}}}})();",
                false
            )
        }

        @JvmStatic
        fun pauseWebView(webView: WebView?) {
            webView?.onPause()
        }

        @JvmStatic
        fun barSizeFor(isTop: kotlin.Boolean): Int {
            val index = if ((isTop == true)) PdfSettings.topHeight.value else PdfSettings.botHeight.value
            val dp48Px = MainApp.dp48
            return if (index < dp48Px) dp48Px else index
        }

        @JvmStatic
        fun homePageUrl(): String? {
            val homeUrl = normalizeUrl(null, BrowserSettings.homePage.value)
            return if (!homeUrl.isNullOrEmpty()) homeUrl else "file:///android_asset/shortcut.html"
        }

        @JvmStatic
        fun applyDarkSettings(webNestView: WebNestView?) {
            if (webNestView == null) {
                return
            }
            setAlgorithmicDark(webNestView.settings, AppState.darkWeb)
        }

        @JvmStatic
        fun checkedPageUrl(url: String?): String? {
            if (url.isNullOrEmpty()) {
                return null
            }
            if (url.startsWith("http")) {
                if (url.length >= 10000) {
                    val host = UrlUtil.hostOf(url, true)
                    if (host.isNullOrEmpty() || !host.startsWith("http") || host.length >= 10000) {
                        return null
                    }
                    return host
                }
            } else if ("file:///android_asset/shortcut.html" != url) {
                return null
            }
            return url
        }

        @JvmStatic
        fun isTouchFrameActive(myTouchFrame: MyTouchFrame?): kotlin.Boolean {
            if (myTouchFrame == null) {
                return false
            }
            return myTouchFrame.touchActive
        }

        @JvmStatic
        fun newTabUrl(): String? {
            if ("..home_link" == BrowserSettings.tabPage.value) {
                return homePageUrl()
            }
            val newTabPage = normalizeUrl(null, BrowserSettings.tabPage.value)
            return if (!newTabPage.isNullOrEmpty()) newTabPage else "file:///android_asset/shortcut.html"
        }

        @JvmStatic
        fun tabTitleFor(context: Context?, webTabItem: WebTabItem?): String? {
            var groupName: String? = null
            if (context == null || webTabItem == null) {
                return null
            }
            webTabItem.groupTabs?.let { members ->
                val firstTab: WebTabItem? = if (members.isNotEmpty()) (members[0]) else null
                if (members.isNotEmpty() && firstTab != null) {
                    groupName = firstTab.groupName
                }
                return if (!groupName.isNullOrEmpty()) groupName else context.getString(AppR.string.group_title)
            }
            if (webTabItem.tabUrl.isNullOrEmpty()) {
                return context.getString(AppR.string.no_title)
            }
            if ("file:///android_asset/shortcut.html" == webTabItem.tabUrl) {
                return "OPUM"
            }
            if (!webTabItem.tabTitle.isNullOrEmpty()) {
                val siteName = siteNameOf(webTabItem.tabTitle, false)
                webTabItem.tabTitle = siteName
                if (!siteName.isNullOrEmpty()) {
                    return webTabItem.tabTitle
                }
            }
            val hostLabel = hostLabelUpper(hostNameOf(webTabItem.tabUrl, true))
            webTabItem.tabTitle = hostLabel
            return if (!hostLabel.isNullOrEmpty()) webTabItem.tabTitle else context.getString(AppR.string.no_title)
        }

        @JvmStatic
        fun isSegmentUrl(digitEnd: Int, url: String): kotlin.Boolean {
            val lastDigit = digitEnd - 1
            val lastChar = if (lastDigit < 0) ' ' else url[lastDigit]
            val slashIndex = if (lastDigit < 0 || lastChar < '0' || lastChar > '9') 0 else url.lastIndexOf(
                    '/',
                    lastDigit
                )
            if (lastDigit < 0 || lastChar < '0' || lastChar > '9' || slashIndex < 0) {
                return false
            }
            val digitStart = slashIndex + 1
            return if (indexOfWord(url, digitStart, lastDigit, "index") == -1 && indexOfWord(url, digitStart, lastDigit, "segment") == -1 && indexOfWord(
                    url,
                    digitStart,
                    lastDigit,
                    "seg-"
                ) == -1
            ) false else true
        }

        @JvmStatic
        fun isVkVideoPage(pageHost: String?, pageUrl: String?): kotlin.Boolean {
            if (pageHost.isNullOrEmpty()) {
                return false
            }
            if (pageHost.endsWith("vk.com")) {
                if (pageUrl.isNullOrEmpty()) {
                    return false
                }
                return pageUrl.startsWith("https://m.vk.com/video")
            }
            if (!pageHost.endsWith("vkvideo.ru") || pageUrl.isNullOrEmpty()) {
                return false
            }
            return pageUrl.startsWith("https://m.vkvideo.ru")
        }

        @JvmStatic
        fun hasCustomZones(): kotlin.Boolean {
            return !(ZoneSettings.gesUpLeft.value == 0 && ZoneSettings.gesUpRight.value == 0 && ZoneSettings.gesDownLeft.value == 0 && ZoneSettings.gesDownRight.value == 0)
        }

        /** Greasemonkey rules: no @exclude may match; then any @include or @match must match (none given: all urls).  */
        internal fun scriptMatches(criteria: ScriptCriteria, url: String?): kotlin.Boolean {
            if (criteria.excludes != null) {
                for (pattern in criteria.excludes) {
                    if (matches(pattern, url)) {
                        return false
                    }
                }
            }
            val includes = criteria.includes
            val matches = criteria.matches
            val hasIncludes = includes != null && includes.isNotEmpty()
            val hasMatches = matches != null && matches.isNotEmpty()
            if (!hasIncludes && !hasMatches) {
                return true
            }
            if (includes != null) {
                for (pattern in includes) {
                    if (matches(pattern, url)) {
                        return true
                    }
                }
            }
            if (matches != null) {
                for (pattern in matches) {
                    if (matches(pattern, url)) {
                        return true
                    }
                }
            }
            return false
        }
    }
}
