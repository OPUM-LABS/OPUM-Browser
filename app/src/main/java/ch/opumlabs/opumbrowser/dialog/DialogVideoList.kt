package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.ArrayList
import java.util.Comparator
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.DialogInterface
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.UrlSites.isFilmizle
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.FileNames.uniqueName
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
import ch.opumlabs.opumbrowser.main.UrlUtil.isFakeStream
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefFloat.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefImage.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefList.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefRead.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSecret.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefTts.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefVideo.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZone.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtri.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.get
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebSnsLoad.SnsLoadListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import ch.opumlabs.opumbrowser.web.WebVkvLoad
import java.util.Collections
import kotlin.math.min
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.rotate
import ch.opumlabs.opumbrowser.down.MediaArrange
import ch.opumlabs.opumbrowser.down.StreamProbe
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.ui.components.Sym
import java.util.Locale
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.DownRow
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Video list of the current page for download / full screen / PiP ([modeParam]: [MODE_DOWNLOAD], [MODE_FULL_SCREEN] or [MODE_PIP]):
 * reads the page's found media in the background ([parseResults], per-site rules for soundcloud, onlyfans, pornhub, giphy,
 * dcinside, izle; or a vkv list through [startVkv]), then shows the rows ([DownRow]: tap = [VideoListListener.download], info =
 * the link details in [DialogDownLink] (download / preview), play = [VideoListListener.showInfo]). A single item is used
 * at once (to play, also one whose other entries are all parts of it, see [arranged]); none says "no video" and asks the page for more ([VideoListListener.onScanEmpty]). Callers set the page kind
 * ([startScan], [startVkv], [scanState] / [foundItems]) right after the constructor; the sheet shows on the next main-loop turn and reads it
 * then, like the old one. Compose now (on [ComposeBottomDialog]); same constructor.
 */
class DialogVideoList(
    webViewActivity: WebViewActivity?,
    webNestView: WebNestView?,
    pageUrlParam: String?,
    modeParam: Int,
    videoListListener: VideoListListener?
) : ComposeBottomDialog(webViewActivity), LinkSheetActions.Host {
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    override val mainHandler: android.os.Handler? = ui

    override var actionBusy: Boolean = false
    var dismissed: Boolean = false
    var downItem: DownListItem? = null
    var infoItem: DownListItem? = null
    var playItem: DownListItem? = null
    override var linkItem: DownListItem? = null
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    override var videoListener: VideoListListener? = videoListListener
    var webNest: WebNestView? = webNestView
    var pageUrl: String? = pageUrlParam
    var mode: Int = modeParam
    var scanState: Int = 0
    var scanStarted: Boolean = false
    var vkvListener: VkvListListener? = null
    var vkvLoad: WebVkvLoad? = null
    var shownItems: ArrayList<DownListItem?>? = null
    private var parseJob: Job? = null
    var foundItems: ArrayList<DownListItem?>? = null
    var foundState: Int = 0
    var downLinkDialog: DialogDownLink? = null

    /** The sheet is up and not dismissed. */
    @Volatile private var live = false
    /** Non-null while the sheet is up (the page's video callbacks check it, like the old view field). */
    val liveOrNull: Any? get() = if (live) this else null
    private var busy by mutableStateOf(false)
    private var items by mutableStateOf<List<DownListItem>>(emptyList())
    private var listMode by mutableIntStateOf(0)
    private var emptyText by mutableIntStateOf(0)
    /** The folded entries (only parts of another one, or no video) are shown too. */
    private var partsOpen by mutableStateOf(false)
    private var lookJob: Job? = null

    init {
        run init@{
        if (webNestView != null && webNestView.media.hasDummyVideo) {
                this.scanState = 1
                if (!this.scanStarted) {
                    this.scanStarted = true
                    evalJs(
                        webNestView,
                        JsAssets.text("video_list_find"),
                        true
                    )
                }
            }
        }
        setSheet {
            if (items.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(
                            when (mode) {
                                MODE_PIP -> AppR.drawable.outline_picture_in_picture_alt_black_24
                                MODE_FULL_SCREEN -> AppR.drawable.outline_fullscreen_black_24
                                else -> AppR.drawable.outline_download_black_24
                            }
                        ), null,
                    )
                    Text(
                        stringResource(
                            when (mode) {
                                MODE_PIP -> AppR.string.pip_mode
                                MODE_FULL_SCREEN -> AppR.string.full_screen
                                else -> AppR.string.download
                            }
                        ),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
            if (busy) {
                Box(Modifier.fillMaxWidth().heightIn(min = 112.dp), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                }
            }
            if (emptyText != 0) {
                Box(Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(emptyText), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                val parts = items.count { it.part }
                items.forEachIndexed { pos, item ->
                    if (!item.part) EntryRow(item, pos)
                }
                if (parts > 0) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { partsOpen = !partsOpen }.padding(start = 24.dp, end = 24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Sym.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(if (partsOpen) 180f else 0f),
                        )
                        Text(
                            stringResource(AppR.string.media_parts, parts), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp),
                        )
                    }
                    if (partsOpen) items.forEachIndexed { pos, item ->
                        if (item.part) EntryRow(item, pos)
                    }
                }
            }
        }
        ui.post { start() }
    }

    @Composable
    private fun EntryRow(item: DownListItem, pos: Int) {
        DownRow(
            hostActivity, item, pos, listMode, pageUrl,
            onClick = { download(item.index) }, onInfo = { info(item.index) }, onPlay = { play(item.index) },
        )
    }

    /** show, then load by page kind. */
    private fun start() {
        if (appContext == null || dismissed) return
        live = true
        busy = true
        show()
        val stateNow = scanState
        if (stateNow == 0) {
            startParse()
            return
        }
        if (stateNow != 5) {
            applyBusy(true)
            return
        }
        val items = foundItems
        if (items.isNullOrEmpty()) {
            applyBusy(true)
        } else {
            markDownloaded()
            applyFound()
        }
    }

    private fun item(index: Int): DownListItem? {
        val list = if (videoListener == null) null else shownItems
        if (list == null || index < 0 || index >= list.size) return null
        return list[index]
    }

    /** Row tap. */
    private fun download(type: Int) {
        val it = item(type) ?: return
        if (actionBusy) return
        actionBusy = true
        downItem = it
        ui.post(DownloadTask())
    }

    /** Info button. */
    private fun info(type: Int) {
        val it = item(type) ?: return
        if (it.url.isNullOrEmpty() || actionBusy) return
        actionBusy = true
        infoItem = it
        ui.post(closeDownLinkTask())
    }

    /** Play button. */
    private fun play(type: Int) {
        val it = item(type) ?: return
        if (actionBusy) return
        actionBusy = true
        playItem = it
        ui.post { showInfoNow() }
    }

    internal inner class DownloadTask : Runnable {
        override fun run() {
            val downListItem = downItem
            downItem = null
            val videoListListener: VideoListListener? = if (downListItem != null) videoListener else null
            if (downListItem != null && videoListListener != null) {
                videoListListener.download(
                    downListItem.url,
                    mode,
                    null,
                    downListItem.isLive
                )
            }
            actionBusy = false
        }
    }
    private fun closeDownLinkTask(): Runnable {
        return Runnable {
            val downListItem = infoItem
            infoItem = null
            if (downListItem != null) {
                val firstUrl = firstUrlIn(downListItem.url)
                if (hostActivity != null && downLinkDialog == null) {
                    closeDownLink()
                    linkItem = downListItem
                    val dialogDownLink = DialogDownLink(
                        hostActivity,
                        firstUrl,
                        pageUrl,
                        downListItem.fileSize,
                        LinkSheetActions(this)
                    )
                    downLinkDialog = dialogDownLink
                    dialogDownLink.setOnDismissListener(DownLinkDialogDismiss())
                }
            }
            actionBusy = false
        }
    }
    private fun showInfoNow() {
        val downListItem = playItem
        playItem = null
        if (downListItem != null) {
            val fmt = downListItem.fmt
            var title = downListItem.title
            if (!fmt.isNullOrEmpty()) {
                val sb = StringBuilder().append(title).append(".")
                sb.append(fmt.lowercase())
                title = sb.toString()
            }
            videoListener?.showInfo(downListItem.url, title, downListItem.isLive)
        }
        actionBusy = false
    }
    internal inner class DownLinkDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            closeDownLink()
        }
    }

    internal inner class VkvLoadListener : SnsLoadListener {
        override fun onStart() {
        }
        override fun onResult(pickIndex: Int, downListItems: ArrayList<DownListItem?>?) {
            if (vkvLoad == null) {
                return
            }
            vkvListener?.onList(downListItems)
            stopVkv()
            foundItems = downListItems
            foundState = 0
            markDownloaded()
            applyFound()
        }
        override fun onError(errorType: Int) {
            if (!live) {
                return
            }
            applyBusy(false)
            showEmpty()
        }
    }

    /** Parses the found videos in the background, then shows them; a failure closes the list. */
    private fun startParse() {
        if (parseJob.running) return
        parseJob = taskScope.launch {
            applyBusy(true)
            try {
                offMain(appContext, "DialogVideoList.parse") {
                    try {
                        parseResults()
                    } catch (e: Exception) {
                        AppLog.skipped("DialogVideoList.startParse", e)
                    }
                }
            } catch (e: CancellationException) {
                if (appContext != null) dismiss()
                throw e
            }
            applyFound()
        }
    }

    private class SortSub : Comparator<DownListItem?> {
        override fun compare(downListItem: DownListItem?, other: DownListItem?): Int {
            val left = downListItem
            val right = other
            if (left == null) {
                return if (right == null) 0 else 1
            }
            if (right == null) {
                return -1
            }
            val isLive = left.isLive
            val isLiveNow = right.isLive
            if (isLive) {
                return if (!isLiveNow) 1 else 0
            }
            return if (isLiveNow) -1 else 0
        }
    }

    interface VideoListListener {
        fun download(url: String?, type: Int, referer: String?, isLive: Boolean)

        fun play(url: String?, referer: String?)

        fun openWith(url: String?, mimeType: String?, referer: String?)

        fun onScanEmpty()

        fun showInfo(url: String?, info: String?, isLive: Boolean)
    }

    interface VkvListListener {
        fun onList(downListItems: ArrayList<DownListItem?>?)
    }

    override fun closeDownLink() {
        downLinkDialog?.let { dialogDownLink ->
            dialogDownLink.dismiss()
            downLinkDialog = null
        }
        linkItem = null
    }

    fun checkScan() {
        if (!live) {
            scanState = 0
            return
        }
        if (scanState == 1) {
            scanState = 0
        }
        startParse()
    }

    fun stopVkv() {
        vkvLoad?.let { webVkvLoad ->
            val webSafe = webVkvLoad.webSafe
            if (webSafe != null) {
                if (webVkvLoad.pageLoading) {
                    webVkvLoad.pageLoading = false
                    webSafe.stopLoading()
                }
                destroyWebViewNow(webVkvLoad.webSafe)
                webVkvLoad.webSafe = null
            }
            webVkvLoad.hostActivity = null
            webVkvLoad.appContext = null
            webVkvLoad.loadListener = null
            webVkvLoad.parentView = null
            webVkvLoad.pageUrl = null
            vkvLoad = null
        }
        vkvListener = null
    }
    fun startScan(scanKind: Int) {
        scanState = scanKind
        if (scanKind == 1) {
            if (scanStarted) {
                return
            }
            scanStarted = true
            evalJs(
                webNest,
                JsAssets.text("video_list_find"),
                true
            )
            return
        }
        if (scanKind == 2) {
            evalJs(
                webNest,
                JsAssets.text("video_list_ph"),
                true
            )
        } else if (scanKind == 3) {
            evalJs(
                webNest,
                JsAssets.text("video_list_gif"),
                true
            )
        } else if (scanKind == 4) {
            evalJs(
                webNest,
                "(function(){var htm=null;var ele=document.querySelector(\"script[id='initials-script']\");if(ele){htm=ele.innerHTML;}android.onVidDe3(htm,3);})();",
                true
            )
        }
    }
    fun parseResults() {
        var audioCount: Int
        val foundState: Int
        var found: Boolean
        var fileBase: String?
        var hasAudio: Boolean
        var format: String?
        var allVideo: Boolean
        var isFake: Boolean
        var chosenFormat: String?
        var urls: ArrayList<String?>?
        var formatLabel: String?
        var notFound: Boolean
        this.foundItems = null
        this.foundState = 0
        val webNest = this.webNest ?: return
        val foundItems: ArrayList<DownListItem?> = ArrayList()
        var soundCount = 1
        val host = UrlUtil.hostOf(webNest.media.downUrl, true)
        var downList = webNest.media.downList
        val size = if (downList != null) downList.size else 0
        val downPoster = webNest.media.downPoster
        val hasPosters = !(downPoster == null || downPoster.isEmpty())
        val downloaded = webNest.media.downloaded
        val hasDownloaded = !(downloaded == null || downloaded.isEmpty())
        val downFail = webNest.media.downFail
        val hasFailed = !(downFail == null || downFail.isEmpty())
        val pubList = webNest.pubList
        var prefix = "izle:"
        if (host.isNullOrEmpty()) {
            audioCount = 0
            foundState = 0
            found = false
        } else {
            if (host.endsWith("soundcloud.com")) {
                var soundNo = 1
                var index = 0
                while (index < size) {
                    if (!live) {
                        return
                    }
                    val url = downList?.get(index)
                    if (!isDummyUrl(url)) {
                        val soundLabel = if (soundNo > soundCount) "Sound ($soundNo)" else "Sound"
                        soundNo++
                        val downListItem = DownListItem(index, soundLabel, "MP3")
                        if (hasFailed && downFail.contains(url)) {
                            downListItem.checkState = 2
                        } else if (hasDownloaded && downloaded.contains(url)) {
                            downListItem.checkState = 1
                        }
                        if (hasPosters && index < downPoster.size) {
                            downListItem.thumb = downPoster[index]
                        }
                        downListItem.url = url
                        foundItems.add(downListItem)
                    }
                    index++
                    soundCount = 1
                }
                this.foundItems = foundItems
                this.foundState = 0
                return
            }
            if (host.endsWith("onlyfans.com")) {
                audioCount = 0
                foundState = 0
                found = true
            } else {
                if (host.endsWith("pornhub.com")) {
                    audioCount = 0
                    foundState = 1
                } else if (host.endsWith("giphy.com")) {
                    audioCount = 0
                    foundState = 2
                } else if (host.isNullOrEmpty() || !(host.endsWith("dcinside.com") || host.endsWith(
                        "dcinside.co.kr"
                    ))
                ) {
                    if (isFilmizle(host)) {
                        var length = 0
                        for (index in 0..<size) {
                            if (!live) {
                                return
                            }
                            val item = downList?.get(index)
                            if (item != null && item.startsWith("izle:")) {
                                length =
                                    if (length == 0) item.length else min(length, item.length)
                            }
                        }
                        audioCount = length - 8
                    } else {
                        audioCount = 0
                    }
                    foundState = 0
                } else {
                    audioCount = 0
                    foundState = 3
                }
                found = false
            }
        }
        var usedNames: ArrayList<String?>? = null
        var itemIndex = 0
        var anyAdded = false
        while (itemIndex < size) {
            val isVideo = found
            if (!live) {
                return
            }
            val url = downList?.get(itemIndex)
            if (isDummyUrl(url)) {
                prefix = prefix
                audioCount = audioCount
                downList = downList
            } else {
                if (audioCount <= 0 || url?.startsWith(prefix) != true) {
                    fileBase = guessDownloadName(url, null, "video/*", true)
                    hasAudio = false
                } else {
                    fileBase = url.substring(audioCount)
                    hasAudio = true
                }
                if (fileBase.isNullOrEmpty()) {
                    continue
                } else {
                    if (fileBase.endsWith(".mp4") || fileBase.endsWith(".m3u8") || hasAudio || UrlUtil.isFakeStream(url)) {
                        format = "MP4"
                        allVideo = true
                    } else {
                        allVideo = false
                        format = null
                    }
                    var baseName = FileNames.stripExtension(fileBase)
                    if (baseName.isNullOrEmpty()) {
                        continue
                    } else {
                        var videoOnly = allVideo
                        if (foundState != 1) {
                            isFake = false
                        } else {
                            if (pubList == null) {
                                baseName = baseName
                                notFound = false
                                break
                            }
                            var it: MutableIterator<FaceItem?> = pubList.iterator()
                            while (true) {
                                if (!it.hasNext()) {
                                    baseName = baseName
                                    notFound = false
                                    break
                                }
                                val pending = it
                                val next = it.next()
                                val nextUrl = baseName
                                if (!live) {
                                    return
                                }
                                if (next != null && url == next.url) {
                                    baseName = next.label
                                    format = "MP4"
                                    notFound = true
                                    videoOnly = true
                                    break
                                }
                                baseName = nextUrl
                                it = pending
                            }
                            if (!notFound) {
                                if (!url.isNullOrEmpty() && ("gif".equals(
                                        fileExtOf(
                                            url,
                                            false
                                        ), ignoreCase = true
                                    ))) {
                                    val currentName = baseName ?: ""
                                    val parenIndex = currentName.lastIndexOf(')')
                                    val index = if (parenIndex >= 0) (parenIndex + 1) else 0
                                    if (parenIndex >= 0 && index < currentName.length) {
                                        baseName = currentName.substring(index)
                                    }
                                    format = "GIF"
                                    isFake = true
                                    videoOnly = true
                                }
                            }
                            format = format
                            isFake = false
                        }
                        val fake = isFake
                        if (isVideo) {
                            if (baseName == null) {
                                chosenFormat = format
                            } else {
                                val length = baseName.length
                                chosenFormat = format
                                if (length != 0) {
                                    val underscoreIndex = baseName.lastIndexOf('_')
                                    val index = if (underscoreIndex > 0) (underscoreIndex + 1) else 0
                                    if (underscoreIndex > 0 && index < length) {
                                        baseName = baseName.substring(index)
                                    }
                                }
                            }
                            baseName = null
                        } else {
                            chosenFormat = format
                            baseName = uniqueName(usedNames, baseName)
                        }
                        val mediaFormat = if (chosenFormat.isNullOrEmpty()) fileExtOf(url, true) else chosenFormat
                        if (mediaFormat.isNullOrEmpty() || "PHP" == mediaFormat) {
                            urls = usedNames
                            formatLabel = "MP4"
                            videoOnly = true
                        } else {
                            urls = usedNames
                            formatLabel =
                                if (mediaFormat.length > 4) mediaFormat.substring(0, 4) else mediaFormat
                        }
                        val newItem = DownListItem(itemIndex, baseName, formatLabel)
                        if (hasFailed && downFail.contains(url)) {
                            newItem.checkState = 2
                        } else if (hasDownloaded && downloaded.contains(url)) {
                            newItem.checkState = 1
                        }
                        if (fake) {
                            if (hasPosters && itemIndex < downPoster.size) {
                                newItem.thumb = downPoster[itemIndex]
                            }
                            if (newItem.thumb.isNullOrEmpty()) {
                                newItem.thumb = url
                            }
                        } else if (foundState == 2) {
                            newItem.thumb = url
                        } else if (foundState == 3 && UrlSites.isDcinsideImage(url)) {
                            newItem.thumb = url
                        } else if (hasPosters && itemIndex < downPoster.size) {
                            newItem.thumb = downPoster[itemIndex]
                        }
                        if (!videoOnly && !formatLabel.isNullOrEmpty()) {
                            val isSubtitle = isSubtitleExt(formatLabel.lowercase())
                            newItem.isLive = isSubtitle
                            if (isSubtitle) {
                                anyAdded = true
                            }
                        }
                        newItem.url = url
                        foundItems.add(newItem)
                        if (isVideo) {
                            usedNames = urls
                        } else {
                            usedNames = if (urls == null) ArrayList() else urls
                            usedNames.add(baseName)
                        }
                    }
                }
            }
            itemIndex++
            downList = downList
            found = isVideo
            prefix = prefix
            audioCount = audioCount
        }
        if (anyAdded) {
            try {
                Collections.sort<DownListItem?>(foundItems, SortSub())
            } catch (e: Exception) {
                AppLog.skipped("DialogVideoList.parseResults", e)
            }
            val foundItemsSize = foundItems.size
            var newIndex = 0
            var index = 0
            while (index < foundItemsSize) {
                val entry = foundItems[index]
                index++
                val downItem = entry as DownListItem
                if (!live) {
                    return
                }
                downItem.index = newIndex
                newIndex++
            }
        }
        this.foundItems = foundItems
        this.foundState = foundState
    }

    fun markDownloaded() {
        val foundItems = this.foundItems
        if (foundItems.isNullOrEmpty()) return
        val page = webNest ?: return
        val downloaded = page.media.downloaded
        val hasDownloaded = !(downloaded == null || downloaded.isEmpty())
        val downFail = page.media.downFail
        val hasFailed = !(downFail == null || downFail.isEmpty())
        for (entry in foundItems) {
            val downListItem = entry as DownListItem
            if (!live) {
                return
            }
            val url = downListItem.url ?: continue
            if (hasFailed && downFail.contains(url)) {
                downListItem.checkState = 2
            } else if (hasDownloaded && downloaded.contains(url)) {
                downListItem.checkState = 1
            } else {
                downListItem.checkState = 0
            }
        }
    }

    fun startVkv(viewGroup: ViewGroup?, vkvListListener: VkvListListener?) {
        scanState = 5
        vkvListener = vkvListListener
        if (vkvLoad != null || viewGroup == null) {
            return
        }
        vkvLoad = WebVkvLoad(hostActivity, viewGroup, pageUrl, VkvLoadListener())
    }

    fun applyFound() {
        if (!live) return
        val foundList = foundItems
        val stateNow = foundState
        foundItems = null
        lookJob?.cancel()
        // several entries of a page's player: look at them first, so the list can say which is which
        if (foundList != null && foundList.size > 1 && scanState != 5 && (stateNow == 0 || stateNow == 1) && hasVideo(foundList)) {
            applyBusy(true)
            lookJob = taskScope.launch {
                val list = arranged(foundList.filterNotNull())
                applyList(ArrayList(list), stateNow)
            }
            return
        }
        applyList(foundList, stateNow)
    }

    private fun hasVideo(list: List<DownListItem?>): Boolean = list.any { it != null && !it.isLive && !isAudio(it) }

    private fun isAudio(item: DownListItem): Boolean =
        FileNames.mimeForExt(item.fmt)?.startsWith("audio") == true

    /** The entries with what they are (quality, length, size), the most likely first, parts of others marked and last. */
    private suspend fun arranged(list: List<DownListItem>): List<DownListItem> {
        val app = appContext?.applicationContext ?: return list
        val infos = StreamProbe.look(app, taskScope, list.filter { !it.isLive }.mapNotNull { it.url }, pageUrl)
        if (infos.isEmpty()) return list
        val rows = MediaArrange.arrange(list.map { MediaArrange.Entry(it.url.orEmpty(), infos[it.url], isAudio(it), it.isLive) }, infos)
        val sorted = rows.sortedBy { it.part }.map { row ->
            val item = list[row.from]
            item.part = row.part
            item.label = when {
                row.allQualities && row.height > 0 -> app.getString(AppR.string.media_all_to, "${row.height}p")
                row.allQualities -> app.getString(AppR.string.media_all)
                row.height > 0 -> "${row.height}p"
                else -> null
            }
            item.detail = listOfNotNull(
                if (row.live) app.getString(AppR.string.media_live) else if (row.seconds > 0) length(row.seconds) else null,
                if (row.size > 0) TextFormat.sizeTextShort(row.size) else null,
                if (item.label != null) item.title else null,
            ).joinToString(" · ").ifEmpty { null }
            item
        }
        sorted.forEachIndexed { index, item -> item.index = index }
        return sorted
    }

    private fun length(seconds: Int): String =
        if (seconds >= 3600) String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)

    private fun applyList(foundList: ArrayList<DownListItem?>?, stateNow: Int) {
        if (!live) return
        applyBusy(false)
        if (foundList.isNullOrEmpty()) {
            if (scanState == 0) videoListener?.onScanEmpty()
            showEmpty()
            return
        }
        // playing: everything else is only a part of the first entry, so there is nothing to choose
        val onlyOne = mode != MODE_DOWNLOAD && foundList.drop(1).all { it?.part == true }
        if (foundList.size != 1 && !onlyOne) {
            shownItems = foundList
            listMode = stateNow
            items = foundList.map { it as DownListItem }
            return
        }
        if (videoListener != null) {
            val downListItem = foundList[0]
            if (downListItem == null) {
                showEmpty()
                return
            }
            if (actionBusy) return
            actionBusy = true
            downItem = downListItem
            ui.post(DownloadTask())
        }
    }

    /** Loading on / off (old progress overlay). */
    fun applyBusy(newBusy: Boolean) {
        if (!live) return
        busy = newBusy
    }

    /** "No video" message (once). */
    fun showEmpty() {
        if (emptyText != 0 || !live) return
        items = emptyList()
        emptyText = if (mode == MODE_DOWNLOAD) AppR.string.no_down_video else AppR.string.video_link_1
    }

    fun close() {
        live = false
        if (appContext == null) {
            super.dismiss()
            return
        }
        closeDownLink()
        parseJob?.cancel()
        lookJob?.cancel()
        stopVkv()
        hostActivity = null
        appContext = null
        videoListener = null
        webNest = null
        pageUrl = null
        shownItems = null
        super.dismiss()
    }

    override fun dismiss() {
        if (dismissed) return
        dismissed = true
        close()
    }

    companion object {
        /** What the list is for: download a video, play it full screen, or in picture-in-picture. */
        const val MODE_DOWNLOAD = 0
        const val MODE_FULL_SCREEN = 1
        const val MODE_PIP = 2

        @JvmStatic
        fun isDummyUrl(url: String?): Boolean {
            return url == null || url == "vid_dummy" || url == "pub_dummy" || url == "pgf_dummy" || url == "vkv_dummy"
        }
    }
}
