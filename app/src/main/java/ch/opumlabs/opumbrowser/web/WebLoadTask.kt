package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.content.Context
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.UrlHeaders.requestHeadersFor2
import ch.opumlabs.opumbrowser.main.FileNames.safeFileName
import ch.opumlabs.opumbrowser.main.UrlSites.stripHitomiTitle
import ch.opumlabs.opumbrowser.main.TextFormat.parseFontList
import ch.opumlabs.opumbrowser.main.UrlExtract.extractUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.imageUrlFor
import ch.opumlabs.opumbrowser.main.UrlExtract.urlInParens
import ch.opumlabs.opumbrowser.main.UrlSites.pinterestOriginal
import ch.opumlabs.opumbrowser.main.UrlUtil.siteNameOf
import ch.opumlabs.opumbrowser.main.UrlUtil.hostLabelUpper
import ch.opumlabs.opumbrowser.main.UrlUtil.hostNameOf
import ch.opumlabs.opumbrowser.main.FileNames.fileNumberSuffix
import ch.opumlabs.opumbrowser.main.UrlSites.comicSiteKind
import ch.opumlabs.opumbrowser.main.FileNames.fileExtFromName
import ch.opumlabs.opumbrowser.main.FileNames.extOf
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
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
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
import android.webkit.WebView
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.web.NetError
import android.webkit.ValueCallback
import ch.opumlabs.opumbrowser.web.WebLoadTask.WebLoadTaskListener
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import android.text.Html
import androidx.webkit.URLUtilCompat
import ch.opumlabs.opumbrowser.web.WebGridDialog
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

class WebLoadTask {
    var started: Boolean = false
    var loadWeb: WebView? = null
    var taskListener: WebLoadTaskListener? = null
    private var imageJob: Job? = null

    /** The loader lives as long as the app; each scan is cancelled on its own ([stopImages]). */
    private val scope = ownerScope()
    var loadState: Int = 0
    var netError: Boolean = false
    var jsValue: String? = null
    var pageHtml: String? = null

    internal inner class PageHtmlCallback : ValueCallback<String> {

        private fun readHtmlStep(): Runnable {
            return Runnable {
                val jsValue = this@WebLoadTask.jsValue
                this@WebLoadTask.jsValue = null
                if (this@WebLoadTask.loadWeb != null) {
                    this@WebLoadTask.pageHtml = FileNames.unescapeJavaText(stripQuotes(jsValue))
                    val webView = this@WebLoadTask.loadWeb
                    if (webView == null) {
                        return@Runnable
                    }
                    webView.post { extractImagesTask() }
                }
            }
        }

        override fun onReceiveValue(value: String?) {
            this@WebLoadTask.jsValue = value
            val webView = loadWeb ?: return
            Background.run(webView.context, readHtmlStep())
        }
    }

    private fun extractImagesTask() {
        val pageHtml = this.pageHtml
        this.pageHtml = null
        instance().extractImages(pageHtml)
    }

    /**
     * One image scan of a page: [prepare] (main thread) recognises the site, [scan] (background) collects the title and
     * image addresses from the page HTML (or the page fetched again), [deliver] hands them to the listener.
     */
    private class PageScan(private val webLoadTask: WebLoadTask, var baseUrl: String?, var html: String?) {
        var host: String? = null
        var rawTitle: String? = null
        var found: Boolean = false
        var title: String? = null
        var urls: ArrayList<String?>? = ArrayList()
        var keys: ArrayList<String?>? = ArrayList()
        var imgCount: ImgCntItem? = ImgCntItem()
        var mode: Int = 0
        var sourceKind: Int = 0
        var isPinterest: Boolean = false
        var isFacebook: Boolean = false
        var isInstagram: Boolean = false
        var useScript: Boolean = false

        fun scan(context: Context?) {
            if (!webLoadTask.started) {
                return
            }
            var index = 0
            for (pass in 0..1) {
                if (!webLoadTask.started) {
                    return
                }
                try {
                    val document: Document
                    if (pass == 0) {
                        document = Jsoup.parse(html ?: continue, this.baseUrl ?: continue)
                    } else {
                        val urls = this.urls
                        if (!urls.isNullOrEmpty()) {
                            break
                        }
                        val baseUrl = this.baseUrl
                        document =
                            Jsoup.connect(baseUrl ?: continue).headers(UrlHeaders.requestHeadersFor2(context, baseUrl, baseUrl)).get()
                    }
                    if (this.title.isNullOrEmpty()) {
                        val elementsSelect = document.select("meta[property='og:title']")
                        if (elementsSelect.isNotEmpty()) {
                            for (i in elementsSelect.indices) {
                                val element = elementsSelect[i]
                                if (!webLoadTask.started) {
                                    return
                                }
                                var metaContent = element.attr("content")
                                if (!metaContent.isNullOrEmpty()) {
                                    metaContent = metaContent.trim { it <= ' ' }
                                }
                                if (!metaContent.isNullOrEmpty()) {
                                    this.title = metaContent
                                }
                                break
                            }
                        }
                        if (this.title.isNullOrEmpty()) {
                            val titles = document.select("title")
                            if (titles.isNotEmpty()) {
                                for (index10 in titles.indices) {
                                    val element = titles[index10]
                                    if (!webLoadTask.started) {
                                        return
                                    }
                                    val elementText = element.text()
                                    if (elementText.isNullOrEmpty()) {
                                        continue
                                    }
                                    val spannedFromHtml = Html.fromHtml(elementText, 0)
                                    if (spannedFromHtml == null) {
                                        continue
                                    }
                                    var title = spannedFromHtml.toString()
                                    if (!title.isNullOrEmpty()) {
                                        title = title.trim { it <= ' ' }
                                    }
                                    if (!title.isNullOrEmpty()) {
                                        this.title = title
                                        break
                                    }
                                }
                            }
                        }
                        if (!this.title.isNullOrEmpty()) {
                            this.title = FileNames.safeFileName(UrlSites.stripHitomiTitle(rawTitle, this.title))
                        }
                    }
                    if (!webLoadTask.started) {
                        return
                    }
                    val images = document.select("img")
                    for (index11 in images.indices) {
                        val element = images[index11]
                        if (!webLoadTask.started) {
                            return
                        }
                        // one picture per <img>: the srcset entry (largest size), else a lazy-load attribute, else src
                        var best: Pair<String, String>? = null
                        var bestRank = Int.MAX_VALUE
                        for (attribute in element.attributes()) {
                            val value = attribute.value
                            if (value.isNullOrEmpty() || value.startsWith("data:image/")) {
                                continue
                            }
                            val parsedSrc = TextFormat.parseFontList(value) ?: continue
                            val fixedUrl = Companion.fixImageUrl(mode, sourceKind, parsedSrc) ?: continue
                            // relative addresses ("pic.jpg", "/img/pic.jpg", "//cdn/pic.jpg") are resolved like the browser
                            // does, against the page (or its <base href>); only src-like attributes or image file names count
                            val key = attribute.key.lowercase()
                            val srcLike = key.contains("src") || key.contains("original") ||
                                ch.opumlabs.opumbrowser.compress.Compress.isImageExt(FileNames.fileExtFromName(fixedUrl, false))
                            val imageUrlValue = if (URLUtil.isNetworkUrl(fixedUrl)) fixedUrl
                            else if (srcLike) Companion.absoluteUrl(element.baseUri().ifEmpty { this.baseUrl.orEmpty() }, fixedUrl)
                            else null
                            if (imageUrlValue == null) {
                                continue
                            }
                            val urlKey = UrlExtract.extractUrl(UrlUtil.imageUrlFor(imageUrlValue, found))
                            if (urlKey.isNullOrEmpty()) {
                                continue
                            }
                            val rank = when {
                                key.contains("srcset") -> 0
                                key.startsWith("data-") || key.contains("original") -> 1
                                key == "src" -> 2
                                else -> 3
                            }
                            if (rank < bestRank) {
                                best = imageUrlValue to urlKey
                                bestRank = rank
                            }
                        }
                        val (imageUrlValue, urlKey) = best ?: continue
                        val keyIndex = keys?.indexOf(urlKey) ?: -1
                        if (keyIndex == -1) {
                            this.urls?.add(imageUrlValue)
                            keys?.add(urlKey)
                            countImage(urlKey, imgCount)
                        } else if (useScript) {
                            this.urls?.set(keyIndex, imageUrlValue)
                        }
                    }
                    if (isFacebook) {
                        val elementsSelect = document.select("i")
                        for (index12 in elementsSelect.indices) {
                            val element = elementsSelect[index12]
                            if (!webLoadTask.started) {
                                return
                            }
                            for (attribute in element.attributes()) {
                                val parenUrl = urlInParens(attribute.value)
                                if (!parenUrl.isNullOrEmpty() && this.urls?.contains(parenUrl) == false) {
                                    this.urls?.add(parenUrl)
                                    countImage(parenUrl, imgCount)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebLoadTask.doInBackground", e)
                } catch (_: LinkageError) {
                } catch (e: OutOfMemoryError) {
                    AppLog.skipped("WebLoadTask.doInBackground", e)
                }
            }
            if (mode != 2) {
                if (isPinterest) {
                    var urls = this.urls
                    if (!urls.isNullOrEmpty()) {
                        val singleImage: ArrayList<String?> = ArrayList()
                        val size = urls.size
                        while (index < size) {
                            val rawImageUrl = urls[index]
                            index++
                            var imageUrl = rawImageUrl
                            if (!imageUrl.isNullOrEmpty()) {
                                val originalUrl = UrlSites.pinterestOriginal(imageUrl)
                                if (!originalUrl.isNullOrEmpty()) {
                                    imageUrl = originalUrl
                                }
                                singleImage.add(imageUrl)
                            }
                        }
                        if (singleImage.isNotEmpty()) {
                            urls = singleImage
                        }
                    }
                    this.urls = urls
                    return
                }
                return
            }
            var urls = this.urls
            if (!urls.isNullOrEmpty()) {
                val dirs: ArrayList<MimagDir?> = ArrayList()
                for (rawUrl in urls) {
                    val parentDir: String? = parentDirName(rawUrl)
                    if (!parentDir.isNullOrEmpty()) {
                        val size = dirs.size
                        var dirIndex = 0
                        while (true) {
                            if (dirIndex >= size) {
                                val mimagDir = MimagDir()
                                mimagDir.name = parentDir
                                mimagDir.count = 1
                                dirs.add(mimagDir)
                                break
                            }
                            val mimagDir: MimagDir? = dirs[dirIndex]
                            dirIndex++
                            if (mimagDir != null && parentDir == mimagDir.name) {
                                mimagDir.count++
                                break
                            }
                        }
                    }
                }
                if (dirs.isNotEmpty()) {
                    var bestCount = 0
                    var dirName: String? = null
                    for (mimagDir in dirs) {
                        val dirCount = if (mimagDir != null) mimagDir.count else 0
                        if (mimagDir != null && dirCount >= bestCount) {
                            dirName = mimagDir.name
                            bestCount = dirCount
                        }
                    }
                    if (!dirName.isNullOrEmpty()) {
                        val imagePaths: ArrayList<String?> = ArrayList()
                        for (imagePath in urls) {
                            val imageDirName: String? = parentDirName(imagePath)
                            if (!imageDirName.isNullOrEmpty() && dirName == imageDirName) {
                                imagePaths.add(imagePath)
                            }
                        }
                        if (imagePaths.isNotEmpty()) {
                            if (imagePaths.isEmpty()) {
                                urls = imagePaths
                            } else {
                                val seenNames: ArrayList<String?> = ArrayList()
                                var dupNames: ArrayList<String?>? = null
                                for (rawPath in imagePaths) {
                                    val fileName = URLUtilCompat.guessFileName(rawPath ?: continue, null, "image/*")
                                    if (!fileName.isNullOrEmpty()) {
                                        if (seenNames.contains(fileName)) {
                                            if (dupNames == null) {
                                                dupNames = ArrayList()
                                            }
                                            dupNames.add(fileName)
                                        } else {
                                            seenNames.add(fileName)
                                        }
                                    }
                                }
                                if (dupNames.isNullOrEmpty()) {
                                    urls = imagePaths
                                } else {
                                    val hostDirs: ArrayList<MimagDir?> = ArrayList()
                                    for (rawHostPath in imagePaths) {
                                        val entryHost = UrlUtil.hostOf(rawHostPath, true)
                                        if (!entryHost.isNullOrEmpty()) {
                                            val size = hostDirs.size
                                            var hostDirIndex = 0
                                            while (true) {
                                                if (hostDirIndex >= size) {
                                                    val mimagDir = MimagDir()
                                                    mimagDir.name = entryHost
                                                    mimagDir.count = 1
                                                    hostDirs.add(mimagDir)
                                                    break
                                                }
                                                val mimagDir: MimagDir? = hostDirs[hostDirIndex]
                                                hostDirIndex++
                                                if (mimagDir != null && entryHost == mimagDir.name) {
                                                    mimagDir.count++
                                                    break
                                                }
                                            }
                                        }
                                    }
                                    if (hostDirs.isEmpty()) {
                                        urls = imagePaths
                                    } else {
                                        var maxDirCount = 0
                                        var bestDirName: String? = null
                                        for (mimagDir in hostDirs) {
                                            val dirCount = if (mimagDir != null) mimagDir.count else 0
                                            if (mimagDir != null && dirCount >= maxDirCount) {
                                                bestDirName = mimagDir.name
                                                maxDirCount = dirCount
                                            }
                                        }
                                        if (bestDirName.isNullOrEmpty()) {
                                            urls = imagePaths
                                        } else {
                                            urls = ArrayList()
                                            val size = imagePaths.size
                                            while (index < size) {
                                                val imageUrl = imagePaths[index] as String
                                                index++
                                                val imageFileName = URLUtilCompat.guessFileName(imageUrl, null, "image/*")
                                                if (!imageFileName.isNullOrEmpty() && dupNames.contains(
                                                        imageFileName
                                                    )
                                                ) {
                                                    val imageHost = hostOf(imageUrl, true)
                                                    if (imageHost.isNullOrEmpty() || bestDirName != imageHost) {
                                                        continue
                                                    }
                                                }
                                                urls.add(imageUrl)
                                            }
                                            if (urls.isEmpty()) {
                                                urls = imagePaths
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            this.urls = urls
        }

        fun deliver() {
            var siteName: String?
            val urls = this.urls
            if (urls.isNullOrEmpty() || !webLoadTask.started) {
                webLoadTask.taskListener?.onResult(null, null, null)
                this.baseUrl = null
                html = null
                host = null
                this.rawTitle = null
                title = null
                this.urls = null
                keys = null
                imgCount = null
                return
            }
            if (title.isNullOrEmpty()) {
                val rawTitle = this.rawTitle
                val baseUrl = this.baseUrl
                val webView = webLoadTask.loadWeb
                if (webView != null) {
                    siteName = UrlUtil.siteNameOf(webView.title, true)
                    if (siteName.isNullOrEmpty()) {
                        siteName = UrlUtil.hostLabelUpper(UrlUtil.hostNameOf(baseUrl, true))
                    }
                } else {
                    siteName = UrlUtil.hostLabelUpper(UrlUtil.hostNameOf(baseUrl, true))
                }
                title = FileNames.safeFileName(UrlSites.stripHitomiTitle(rawTitle, siteName))
            }
            webLoadTask.taskListener?.onResult(title, this.urls, imgCount)
            this.baseUrl = null
            html = null
            host = null
            this.rawTitle = null
            title = null
            this.urls = null
            keys = null
            imgCount = null
        }

        fun prepare() {
            val sourceKind: Int
            if (!webLoadTask.started) {
                return
            }
            webLoadTask.taskListener?.onLoading()
            var useScript = true
            var baseHost = UrlUtil.hostOf(this.baseUrl, true)
            host = baseHost
            if (baseHost == null) {
                baseHost = ""
                host = ""
            }
            val hostSuffix = fileNumberSuffix(baseHost)
            rawTitle = hostSuffix
            found = true
            val comicKind = UrlSites.comicSiteKind(hostSuffix)
            mode = comicKind
            if (comicKind == 0) {
                val baseUrl = this.baseUrl
                if (baseUrl.isNullOrEmpty()) {
                    sourceKind = 0
                } else if (baseUrl.contains("m.comic.naver.com/webtoon/detail")) {
                    sourceKind = 1
                } else if (baseUrl.contains("comic.naver.com/webtoon/detail")) {
                    sourceKind = 2
                } else if (baseUrl.contains("m.webtoon.daum.net/m/webtoon/viewer/")) {
                    sourceKind = 3
                } else if (baseUrl.contains("webtoon.daum.net/webtoon/viewer/")) {
                    sourceKind = 4
                } else {
                    sourceKind = 0
                }
                this.sourceKind = sourceKind
                if (sourceKind != 0) {
                    found = false
                } else if (baseHost.endsWith("pinterest.com")) {
                    isPinterest = true
                } else if (baseHost.endsWith("facebook.com")) {
                    isFacebook = true
                } else if (baseHost.endsWith("instagram.com")) {
                    isInstagram = true
                }
            }
            if (!isInstagram && mode != 2) {
                useScript = false
            }
            this.useScript = useScript
        }
    }

    private class MimagDir {
        var name: String? = null
        var count: Int = 0
    }

    interface WebLoadTaskListener {
        fun onFailed()

        fun onLoading()

        fun onResult(title: String?, urls: ArrayList<String?>?, imgCntItem: ImgCntItem?)

        fun onProgress(progress: Int)

        fun onStopped()
    }

    fun onPageDone(url: String?) {
        netError = false
        if (loadWeb == null) {
            taskListener?.let { webLoadTaskListener ->
                webLoadTaskListener.onFailed()
                return
            }
            return
        }
        netError = false
        stopImages()
        val isHttp = isHttpUrl(url)
        val webView = loadWeb
        if (!isHttp) {
            evalJs(
                webView,
                "(function(){android.onLoadHtml(document.documentElement.innerHTML);})();",
                false
            )
        } else {
            if (webView == null) {
                return
            }
            webView.evaluateJavascript(
                "document.documentElement.innerHTML",
                PageHtmlCallback()
            )
        }
    }

    fun checkNetError(code: Int) {
        var netError = true
        when (code) {
            NetError.ERR_SOCKET_NOT_CONNECTED, NetError.ERR_UPLOAD_FILE_CHANGED, NetError.ERR_OUT_OF_MEMORY, NetError.ERR_INSUFFICIENT_RESOURCES, NetError.ERR_NOT_IMPLEMENTED, NetError.ERR_ACCESS_DENIED, NetError.ERR_UNEXPECTED, NetError.ERR_FILE_TOO_BIG, NetError.ERR_TIMED_OUT, -6, -5, -4, -3, -2, -1 -> {}
            else -> netError = false
        }
        this.netError = netError
    }

    fun extractImages(html: String?) {
        val webView = loadWeb
        if (webView == null) {
            taskListener?.let { webLoadTaskListener ->
                webLoadTaskListener.onFailed()
                return
            }
            return
        }
        val context = webView.context
        val url = webView.url
        if (loadWeb == null) {
            taskListener?.let { webLoadTaskListener ->
                webLoadTaskListener.onFailed()
                return
            }
            return
        }
        netError = false
        stopImages()
        if (URLUtil.isNetworkUrl(url)) {
            val scan = PageScan(this, url, html)
            imageJob = scope.launch {
                scan.prepare()
                offMain(context, "WebLoadTask.scan") { scan.scan(context) }
                scan.deliver()
            }
        } else {
            taskListener?.onFailed()
        }
    }

    /** Stops a running image scan (its result is dropped). */
    fun stopImages() {
        imageJob?.cancel()
        imageJob = null
    }

    fun onProgress(done: Int) {
        if (loadWeb != null) {
            loadState = 1
            taskListener?.onProgress(done)
        }
    }

    companion object {
        /** [ref] made absolute against [base] (relative, root-relative or protocol-relative); null unless it is http(s). */
        @JvmStatic
        fun absoluteUrl(base: String, ref: String): String? = try {
            java.net.URL(java.net.URL(base), ref).toString().takeIf { URLUtil.isNetworkUrl(it) }
        } catch (_: Exception) {
            null
        }

        /**
         * The one task of the picture loading screens. Its [loadWeb] is the current page only while one is open:
         * `WebGridDialog.closeChildren` (also run when the activity finishes) and `DialogLoadImg.dismiss` clear it.
         */
        @android.annotation.SuppressLint("StaticFieldLeak")
        var cached: WebLoadTask? = null
        @JvmStatic
        fun countImage(path: String?, imgCntItem: ImgCntItem?) {
            if (imgCntItem == null) {
                return
            }
            val ext = fileExtFromName(path, true)
            if (ext.isNullOrEmpty()) {
                imgCntItem.noExtCount++
                return
            }
            if (ext == "jpg") {
                imgCntItem.jpgCount++
                return
            }
            if (ext == "png") {
                imgCntItem.pngCount++
                return
            }
            if (ext == "gif") {
                imgCntItem.gifCount++
            } else if (ext == "webp") {
                imgCntItem.webpCount++
            } else {
                imgCntItem.otherCount++
            }
        }

        @JvmStatic
        fun instance(): WebLoadTask {
            cached?.let { existing ->
                return existing
            }
            synchronized(WebLoadTask::class.java) {
                return cached ?: WebLoadTask().also { cached = it }
            }
        }

        @JvmStatic
        fun parentDirName(path: String?): String? {
            val lastSlash = if (path.isNullOrEmpty()) 0 else path.lastIndexOf('/')
            val prevSlash = if (path.isNullOrEmpty() || lastSlash <= 0 || lastSlash + 1 >= path.length) 0 else path.lastIndexOf(
                    '/',
                    lastSlash - 1
                )
            val nameStart = if (path.isNullOrEmpty() || lastSlash <= 0 || lastSlash + 1 >= path.length || prevSlash == -1) 0 else (prevSlash + 1)
            if (path.isNullOrEmpty() || lastSlash <= 0 || lastSlash + 1 >= path.length || prevSlash == -1 || nameStart >= lastSlash) {
                return null
            }
            return path.substring(nameStart, lastSlash)
        }

        @JvmStatic
        fun fixImageUrl(mode: Int, site: Int, url: String?): String? {
            if (url != "https://www.gstatic.com/images/branding/product/1x/translate_24dp.png") {
                var isComic = false
                if (site == 0) {
                    if (mode != 2) {
                        return url
                    }
                    if (url.isNullOrEmpty()) {
                        return null
                    }
                    if (url.contains("viewimage.php") || url.contains(".blogspot.com/")) {
                        return url
                    }
                    if (!url.contains("/data/") || url.contains("/data/member/") || url.contains("/data/member_image/") || url.contains(
                            "/thumb_"
                        )
                    ) {
                        return null
                    }
                    if (url.contains("/thumb-") && !url.contains("/data/file/origin/")) {
                        return null
                    }
                    var ext = extOf(url)
                    if (ext.isNullOrEmpty()) {
                        return url
                    }
                    val queryIndex = ext.indexOf('?')
                    if (queryIndex != -1) {
                        ext = ext.substring(0, queryIndex)
                        if (ext.isNullOrEmpty()) {
                            return url
                        }
                    }
                    val lowerCase = ext.lowercase()
                    if (lowerCase.isNullOrEmpty() || lowerCase != "png") {
                        return url
                    }
                    val guessedName = URLUtilCompat.guessFileName(url, null, "image/*")
                    if (guessedName.isNullOrEmpty()) {
                        return url
                    }
                    if (guessedName.contains("logo_") || guessedName.contains("logo-") || guessedName.contains("sns_") || guessedName.contains(
                            "sns-"
                        )
                    ) {
                        return null
                    }
                    return url
                }
                if (!url.isNullOrEmpty()) {
                    isComic = true
                    if (site == 1) {
                        isComic = url.contains("image-comic.pstatic.net/mobilewebimg/")
                    } else if (site == 2) {
                        isComic = url.contains("image-comic.pstatic.net/webtoon/")
                    } else if (site == 3 || site == 4) {
                        isComic = url.contains("t1.daumcdn.net/webtoon_episode/")
                    }
                }
                if (isComic) {
                    return url
                }
            }
            return null
        }
    }
}
