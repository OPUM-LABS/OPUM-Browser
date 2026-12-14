package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.Extras
import kotlinx.coroutines.CoroutineScope
import ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity
import kotlinx.coroutines.isActive
import ch.opumlabs.opumbrowser.async.isCurrent
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ImageSettings
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import ch.opumlabs.opumbrowser.dialog.DialogConfirm
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfListener
import ch.opumlabs.opumbrowser.dialog.DialogCreateAlbum
import ch.opumlabs.opumbrowser.dialog.DialogDownList
import ch.opumlabs.opumbrowser.dialog.DialogDownZip
import ch.opumlabs.opumbrowser.dialog.DialogImageType
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogSetImage.ChangedListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.glide.ThumbLoader
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.web.WebLoadTask.WebLoadTaskListener

import java.util.Locale
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The "Image list" screen (main menu > Save all images): the pictures of the current page (loaded through [WebLoadTask]
 * and a hidden WebView), a type filter ([DialogImageType]), tap = picture viewer, long press = select, and the three
 * actions Download / ZIP / Album on the whole list or the selection. Compose now (on [ComposeFullDialog]); the
 * constructor, the members `WebViewActivity` calls and the companion [viewerPage] are kept. [WebGridAdapter] is used only as the data model here (list, selection, per-picture flags).
 */
class WebGridDialog(
    webViewActivity: WebViewActivity?,
    url: String?,
    bigPage: Boolean,
    smallPage: Boolean,
    kindParam: Int,
    webImgListener: WebImgListener?,
) : ComposeFullDialog(webViewActivity), PictureHost {
    var downListDialog: DialogDownList? = null
    var downZipDialog: DialogDownZip? = null
    var albumDialog: DialogCreateAlbum? = null

    private val act: WebViewActivity? = webViewActivity
    private val ctx: Context = context
    private val listener: WebImgListener? = webImgListener
    private val url: String? = url
    private val bigPage = bigPage
    private val smallPage = smallPage
    private var title: String? = null
    private var list: ArrayList<String?>? = null
    private var count: ImgCntItem? = null
    private var loadMode: Int = kindParam
    private var firstShow = true
    private var viewerBusy = false
    private var viewerIndex = 0
    private var skipLoad = false
    private var progressNow = 0
    private var progressLast = 0
    private var progressSince = 0L
    private var delayWarned = false
    private var retry = 0
    private var progressStep = 0
    private var noList = false
    private var filteredCount = 0
    private var lastType = 0

    override val adapter = WebGridAdapter(webViewActivity, url, 0)
    private var confirm: DialogConfirm? = null
    private var typeDialog: DialogImageType? = null
    private var typeJob: Job? = null
    private var loadView: WebLoadView? = null
    private var host: FrameLayout? = null
    private val ui = Handler(Looper.getMainLooper())

    // state the screen draws
    override var version by mutableIntStateOf(0)
        private set
    private var loadState by mutableIntStateOf(0) // 0 idle, 1 loading, 2 done
    override var filtering by mutableStateOf(false)
        private set
    override var barVisible by mutableStateOf(true)
        private set
    override var progress by mutableFloatStateOf(0f)
        private set
    private var progressRun by mutableIntStateOf(0)
    private var progressActive = false
    override val thumbs: SnapshotStateMap<Int, Bitmap> = mutableStateMapOf()
    override val failed: SnapshotStateMap<Int, Boolean> = mutableStateMapOf()
    override val loaded: Boolean get() = isLoaded()
    override val statusText: String? get() = null
    override var hideSmall by mutableStateOf(AlbumSettings.imageNoSmall.value)
        private set
    /** Sizes the open page gives for its pictures: known before they are loaded here. */
    private val pageSizes = HashMap<String, Pair<Int, Int>>()
    private var sizesAsked = false
    private val dropSmall = Runnable { if (hideSmall && !adapter.selectMode && isLoaded()) showList(AlbumSettings.imageType.value, list, quiet = true) }

    private fun bump() { version++ }
    private fun isLoaded(): Boolean = loadState == 2 && !typeJob.running

    private val loadListener = object : WebLoadTaskListener {
        override fun onFailed() {
            loadMode = 2
            loadState = 2
            progressNow = 100
            showList(AlbumSettings.imageType.value, list)
        }

        override fun onLoading() {
            if (loadState == 2) return
            loadState = 1
        }

        override fun onResult(title: String?, urls: ArrayList<String?>?, imgCntItem: ImgCntItem?) {
            var name = title
            if (loadState == 2) return
            loadState = 0
            if (urls.isNullOrEmpty()) {
                noList = false
                if (retry != 4) {
                    val webView: WebView? = WebLoadTask.instance().loadWeb
                    val p = if (webView != null) webView.getProgress() else 0
                    tick(p)
                    if (retry == 0) {
                        if (p == 100) { retry = 1; return }
                        return
                    } else {
                        if (retry == 3) { retry = 4; return }
                        return
                    }
                }
            }
            loadState = 2
            if (urls.isNullOrEmpty()) {
                if (WebLoadTask.instance().netError) {
                    MainUtil.showToast(ctx, R.string.server_error)
                } else if (noList) {
                    MainUtil.showToast(ctx, R.string.check_network)
                }
            } else {
                if (name.isNullOrEmpty()) name = ctx.getString(R.string.no_title)
                this@WebGridDialog.title = name
                list = urls
                count = imgCntItem
            }
            showList(AlbumSettings.imageType.value, list)
        }

        override fun onProgress(progress: Int) {
            progressNow = progress
            loadMode = 1
            if (loadState == 2) return
            tick(progress)
        }

        override fun onStopped() {
            loadMode = 2
            if (loadState == 2) return
            loadState = 0
            tick(-1)
        }
    }

    init {
        setPage {
            LaunchedEffect(progressRun) { if (progressRun > 0) runProgress() }
            PictureListScreen(this)
        }
        show()
        startLoad()
    }

    // ------------------------------------------------------------------ load state machine (as before)

    private fun startLoad() {
        val box = FrameLayout(ctx)
        host = box
        addContentView(box, ViewGroup.LayoutParams(1, 1))
        if (URLUtil.isNetworkUrl(url)) {
            if (smallPage || bigPage) loadView = WebLoadView(act, box, url)
            WebLoadTask.instance().taskListener = loadListener
            var state = loadMode
            if (state == 0) {
                state = WebLoadTask.instance().loadState
                loadMode = state
            }
            skipLoad = (smallPage || bigPage) && state == 1
            tick(-1)
        } else {
            loadMode = 2
            loadState = 2
            progressNow = 100
            showList(AlbumSettings.imageType.value, list)
        }
        onShowAgain()
    }

    /** -1 starts a (re)load, other values are the page progress; starts the real load once it is far enough. */
    private fun tick(newProgress: Int) {
        if (loadState == 2) return
        if (newProgress == -1) {
            val webView: WebView? = WebLoadTask.instance().loadWeb
            progressNow = if (webView == null) 0 else webView.getProgress()
            progressLast = newProgress
            retry = 0
        } else if (newProgress != 100) {
            if (progressLast == newProgress) {
                if (delayWarned) return
                val now = System.currentTimeMillis()
                if (progressSince == 0L) {
                    progressSince = now
                    return
                } else {
                    if (now - progressSince > 5000) {
                        delayWarned = true
                        MainUtil.showToast(ctx, R.string.server_delay)
                        return
                    }
                    return
                }
            }
            progressLast = newProgress
            progressSince = 0L
            if (newProgress < 30) return
        }
        if (loadState != 0) return
        if (loadMode == 0) {
            val task = WebLoadTask.instance()
            task.netError = false
            val webView = task.loadWeb
            if (webView == null) {
                task.taskListener?.onFailed()
            } else {
                url?.let { webView.loadUrl(it) }
            }
        } else if (skipLoad) {
            skipLoad = false
        } else {
            loadState = 1
            ui.postDelayed({
                if (loadState != 2) WebLoadTask.instance().onPageDone(url)
            }, 200L)
        }
        startProgress()
    }

    /** Old progress bar: runs until the list is loaded, polling [tick] so the real load gets started and retried. */
    private fun startProgress() {
        if (progressActive) return
        progressActive = true
        barVisible = true
        progress = 0f
        progressRun++
        bump()
    }

    private suspend fun runProgress() {
        var steps = 0
        var shown = 0
        while (loadState != 2) {
            val target = if (adapter.itemCount() != 0) 0 else {
                tick(progressNow)
                when {
                    progressNow == 100 -> 0
                    progressStep == 0 -> { progressStep++; progressStep }
                    progressStep == 100 -> progressStep
                    progressStep < max(progressNow, 50) -> { progressStep++; progressStep }
                    else -> progressStep
                }
            }
            shown = max(shown, target)
            progress = (shown / 100f).coerceIn(0.03f, 1f)
            kotlinx.coroutines.delay(100)
            steps++
            if (steps % 20 == 0 && retry in 1..2) retry++
        }
        progressActive = false
        barVisible = false
        bump()
    }

    /** Filters [items] by picture [type] in the background, then shows the rest (with a toast for the hidden ones). */
    private fun filterByType(items: ArrayList<String?>, type: Int, quiet: Boolean) {
        filtering = true
        typeJob = taskScope.launch {
            try {
                val images = offMain(ctx, "WebGridDialog.filter") { imagesOfType(items, type) } ?: return@launch
                if (hideSmall) images.removeAll { isSmall(it) }
                val before = items.size
                val after = images.size
                if (before > after && !quiet) {
                    filteredCount = before - after
                    FileNames.showToastText(ctx, String.format(Locale.US, ctx.getString(R.string.filtered_image), filteredCount))
                }
                adapter.setImages(images)
                thumbs.clear()
                failed.clear()
            } finally {
                if (isCurrent(typeJob)) {
                    filtering = false
                    bump()
                }
            }
        }
    }

    private fun showList(type: Int, items: ArrayList<String?>?, quiet: Boolean = false) {
        typeJob?.cancel()
        askSizes()
        filteredCount = 0
        val have = items != null && items.isNotEmpty()
        val none = !have || type == 0
        if (have && type == 0) {
            filteredCount = items.size
            FileNames.showToastText(ctx, String.format(Locale.US, ctx.getString(R.string.filtered_image), filteredCount))
        }
        if (!none && (type != 126 || hideSmall)) {
            filterByType(items, type, quiet)
            return
        }
        adapter.setImages(if (none) null else items)
        thumbs.clear()
        failed.clear()
        filtering = false
        bump()
    }

    override fun onHideSmall() {
        if (adapter.selectMode || !isLoaded()) return
        hideSmall = !hideSmall
        AlbumSettings.edit(ctx) { set(AlbumSettings.imageNoSmall, hideSmall) }
        showList(AlbumSettings.imageType.value, list, quiet = true)
    }

    override fun sizeOf(url: String?): Pair<Int, Int>? = url?.let { ThumbLoader.sizeOf(it) ?: pageSizes[it] }

    private fun isSmall(url: String?): Boolean = sizeOf(url)?.let { (w, h) -> w < SMALL && h < SMALL } == true

    /** Asks the open page once how large its pictures are. */
    private fun askSizes() {
        val page = act?.currentPage
        if (sizesAsked || page == null) return
        sizesAsked = true
        page.evaluateJavascript(SIZES_JS) { value ->
            try {
                val sizes = org.json.JSONArray(org.json.JSONTokener(value).nextValue() as String)
                for (i in 0 until sizes.length()) {
                    val one = sizes.getJSONArray(i)
                    pageSizes[one.getString(0)] = Pair(one.getInt(1), one.getInt(2))
                }
            } catch (e: Exception) {
                ch.opumlabs.opumbrowser.main.AppLog.skipped("WebGridDialog.askSizes", e)
            }
            if (hideSmall) dropSmall.run() else bump()
        }
    }

    // ------------------------------------------------------------------ selection and actions

    override fun onStartSelect() {
        if (isLoaded() && adapter.itemCount() > 0) enterSelect(-1, true)
    }

    private fun selecting(): Boolean { version; return adapter.selectMode }

    private fun enterSelect(index: Int, on: Boolean) {
        if (on == adapter.selectMode) return
        adapter.setSelectMode(index, on)
        bump()
    }

    private fun toggle(index: Int) {
        adapter.toggleChecked(index)
        bump()
    }

    override fun onSelectAll() {
        if (!isLoaded() || !adapter.selectMode) return
        adapter.setAllChecked(!adapter.allChecked(), true)
        bump()
    }

    override fun onTileLong(position: Int) {
        if (!isLoaded() || position < 0 || position >= adapter.itemCount()) return
        if (!adapter.selectMode) enterSelect(position, true) else toggle(position)
    }

    override fun onTileTap(position: Int) {
        if (!isLoaded() || position < 0 || position >= adapter.itemCount()) return
        if (adapter.selectMode) { toggle(position); return }
        if (viewerBusy) return
        viewerBusy = true
        viewerIndex = position
        ui.post { openViewer(); viewerBusy = false }
    }

    private fun openViewer() {
        val items = list
        val index = viewerIndex
        if (act != null && listener != null) {
            if (items.isNullOrEmpty()) {
                MainUtil.showToast(ctx, R.string.invalid_path)
            } else {
                val data = DataUrl.instance(ctx)
                // what is on screen, not the unfiltered list: [index] counts in it
                data.urls = ArrayList(adapter.imageUrls ?: items)
                val intent = AppIntents.imageViewerIntent(ctx)
                intent.putExtra(Extras.KIND, ImageViewerActivity.WEB_IMAGES)
                intent.putExtra("EXTRA_NAME", title)
                intent.putExtra("EXTRA_INDEX", index)
                intent.putExtra("EXTRA_PAGE", viewerPage(act, adapter, index))
                intent.putExtra("EXTRA_REFERER", url)
                intent.putExtra("EXTRA_PRELOAD", true)
                act.startActivity(intent)
            }
        }
    }

    private fun busyOtherDialog(): Boolean =
        confirm != null || typeDialog != null || downListDialog != null || downZipDialog != null || albumDialog != null

    private fun chosen(): ArrayList<String?>? = if (adapter.selectMode) adapter.checkedUrls() else adapter.imageUrls

    override fun onAction(which: Int) {
        if (!isLoaded()) return
        if (AlbumSettings.guideDown.value) { askConfirm(which); return }
        runAction(which)
    }

    private fun runAction(which: Int) {
        when (which) {
            0 -> openDown(url, title, chosen())
            1 -> openZip(url, title, chosen())
            else -> openAlbum(url, title, chosen())
        }
    }

    private fun checkItems(url: String?, title: String?, items: ArrayList<String?>?): Boolean {
        if (act == null || busyOtherDialog()) return false
        if (url.isNullOrEmpty() || title.isNullOrEmpty()) { MainUtil.showToast(ctx, R.string.invalid_url); return false }
        if (items.isNullOrEmpty()) { MainUtil.showToast(ctx, R.string.no_image); return false }
        return true
    }

    private fun openAlbum(pageUrl: String?, title: String?, items: ArrayList<String?>?) {
        albumDialog?.dismiss(); albumDialog = null
        if (!checkItems(pageUrl, title, items)) return
        val dialogCreateAlbum = DialogCreateAlbum(act, title, items, url, object : DialogApplyListener {
            override fun onApply() { enterSelect(-1, false) }
        })
        albumDialog = dialogCreateAlbum
        dialogCreateAlbum.setOnDismissListener { albumDialog?.dismiss(); albumDialog = null }
    }

    private fun openDown(pageUrl: String?, title: String?, items: ArrayList<String?>?) {
        downListDialog?.dismiss(); downListDialog = null
        if (!checkItems(pageUrl, title, items)) return
        val dialogDownList = DialogDownList(act, title, items, url, object : DialogApplyListener {
            override fun onApply() { enterSelect(-1, false) }
        })
        downListDialog = dialogDownList
        dialogDownList.setOnDismissListener { downListDialog?.dismiss(); downListDialog = null }
    }

    private fun openZip(pageUrl: String?, title: String?, items: ArrayList<String?>?) {
        downZipDialog?.dismiss(); downZipDialog = null
        if (!checkItems(pageUrl, title, items)) return
        val dialogDownZip = DialogDownZip(act, title, items, url, object : DialogApplyListener {
            override fun onApply() { enterSelect(-1, false) }
        })
        downZipDialog = dialogDownZip
        dialogDownZip.setOnDismissListener { downZipDialog?.dismiss(); downZipDialog = null }
    }

    private fun askConfirm(which: Int) {
        if (!AlbumSettings.guideDown.value || act == null || busyOtherDialog()) return
        confirm?.dismiss()
        val dialogConfirm = DialogConfirm(act, object : DialogConfListener {
            override fun onResult(confirmed: Boolean) {
                if (confirmed) {
                    AlbumSettings.edit(ctx) { set(AlbumSettings.guideDown, false) }
                }
                confirm?.dismiss()
                confirm = null
            }
        })
        confirm = dialogConfirm
        dialogConfirm.setOnDismissListener {
            confirm?.dismiss()
            confirm = null
            runAction(which)
        }
    }

    override fun onFilter() {
        if (act == null || busyOtherDialog()) return
        typeDialog?.dismiss()
        val dialogImageType = DialogImageType(act, count, object : ChangedListener {
            override fun onChanged() { showList(AlbumSettings.imageType.value, list) }
        })
        typeDialog = dialogImageType
        dialogImageType.setOnDismissListener { typeDialog?.dismiss(); typeDialog = null }
    }

    override fun onRefresh() {
        if (progressActive || WebLoadTask.instance().loadWeb == null) return
        if (!URLUtil.isNetworkUrl(url)) { return }
        noList = false
        loadState = 0
        progressSince = 0L
        delayWarned = false
        progressStep = 0
        tick(-1)
    }

    // ------------------------------------------------------------------ thumbnails

    override fun requestThumb(position: Int) {
        val adapterNow = adapter
        val url = if (adapterNow.validIndex(position)) adapterNow.imageUrls?.get(position) else null
        if (url == null) return
        if (url.isEmpty()) { failed[position] = true; return }
        val cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url))
        if (ImageUtil.isBitmapOk(cached)) { thumbs[position] = cached; return }
        val noRefererFlags = adapterNow.noRefererFlags
        val referer = if (noRefererFlags != null && position < noRefererFlags.size && noRefererFlags[position]) null else adapterNow.pageUrl
        val item = ViewItem()
        item.itemType = 7
        item.url = url
        item.referer = referer
        item.position = position
        item.cacheType = 2
        ThumbLoader.loadAlone(item, object : ViewItemListener {
            override fun onFailed(item: ViewItem?, view: View?, reason: Exception?) {
                ui.post { thumbFailed(item, reason) }
            }

            override fun onComplete(item: ViewItem?, view: View?, bitmap: Bitmap?) {
                ui.post { thumbDone(item, bitmap) }
            }
        })
    }

    private fun thumbFailed(item: ViewItem?, reason: Exception?) {
        if (item == null) return
        val position = item.position
        val adapterNow = adapter
        val lowerCase = if (adapterNow.validIndex(position)) adapterNow.imageUrls?.get(position) else null
        if (lowerCase == null) return
        val failedFlags = adapterNow.failedFlags
        if (failedFlags != null && position < failedFlags.size && !failedFlags[position]) {
            failedFlags[position] = true
            val alt = UrlExtract.extractRedirect(lowerCase)
            if (!alt.isNullOrEmpty() && alt != lowerCase) {
                adapterNow.imageUrls?.set(position, alt)
                DataUrl.instance(ctx).addUrl(lowerCase, alt)
                bump()
                requestThumb(position)
                return
            }
        }
        val noRefererFlags = adapterNow.noRefererFlags
        if (noRefererFlags != null && position < noRefererFlags.size && !noRefererFlags[position]) {
            noRefererFlags[position] = true
            requestThumb(position)
            return
        }
        failed[position] = true
    }

    private fun thumbDone(item: ViewItem?, bitmap: Bitmap?) {
        if (item == null) return
        val position = item.position
        if (ImageUtil.isBitmapOk(bitmap)) {
            val shown: Bitmap = bitmap // checked by isBitmapOk
            val imageSizes = adapter.imageSizes
            if (imageSizes != null && position >= 0 && position < imageSizes.size) imageSizes[position] = if (shown.width > shown.height) 2 else 1
            thumbs[position] = shown
            if (hideSmall && isSmall(item.url)) {
                ui.removeCallbacks(dropSmall)
                ui.postDelayed(dropSmall, 400L)
            }
        } else {
            failed[position] = true
        }
    }

    override fun badge(url: String?): String {
        if (url.isNullOrEmpty()) return ""
        val ext = FileNames.fileExtFromName(url, true)
        return if (ext.isNullOrEmpty()) "" else ext.uppercase()
    }

    // ------------------------------------------------------------------ members WebViewActivity calls

    override fun onBack() { tryClose() }
    override fun onStatusClick() {}

    /** Back: leaves select mode first, then closes. */
    override fun backCloses(): Boolean = !adapter.selectMode

    fun tryClose() {
        if (!adapter.selectMode) dismiss() else enterSelect(-1, false)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { tryClose() }

    /** The old "back is being handled by an animation" check; there is none now. */
    fun hasPopup(): Boolean = false

    /** Configuration or theme change. */
    fun refresh() { bump() }

    /** onResume: re-apply the album filter when it changed in the settings while away. */
    fun onShowAgain() {
        if (!firstShow) {
            if (isLoaded() && lastType != AlbumSettings.imageType.value && ImageUtil.imageCountChanged(count, lastType, AlbumSettings.imageType.value)) {
                showList(AlbumSettings.imageType.value, list)
            }
            lastType = AlbumSettings.imageType.value
        } else {
            lastType = AlbumSettings.imageType.value
        }
        firstShow = false
    }

    /** `false` remembers the album filter, `true` (closing) cancels everything that is still running. */
    fun closeChildren(isClosing: Boolean) {
        if (!isClosing) { lastType = AlbumSettings.imageType.value; return }
        confirm?.dismiss(); confirm = null
        typeDialog?.dismiss(); typeDialog = null
        downListDialog?.dismiss(); downListDialog = null
        downZipDialog?.dismiss(); downZipDialog = null
        albumDialog?.dismiss(); albumDialog = null
        typeJob?.cancel()
        ui.removeCallbacks(dropSmall)
        val task = WebLoadTask.instance()
        task.netError = false
        task.stopImages()
        task.started = false
        task.loadWeb = null
        task.taskListener = null
        task.loadState = 0
        task.netError = false
        loadView?.release()
        loadView = null
    }

    override fun dismiss() {
        closeChildren(true)
        loadState = 2
        host?.let { (it.parent as? ViewGroup)?.removeView(it) }
        host = null
        super.dismiss()
    }

    interface WebImgListener

    companion object {
        /** Pictures under this many pixels both ways are icons, buttons and counters. */
        private const val SMALL = 200
        private const val SIZES_JS = "(function(){var o=[];document.querySelectorAll('img').forEach(function(i){" +
            "if(i.naturalWidth){if(i.src)o.push([i.src,i.naturalWidth,i.naturalHeight]);" +
            "if(i.currentSrc&&i.currentSrc!=i.src)o.push([i.currentSrc,i.naturalWidth,i.naturalHeight]);}});return JSON.stringify(o);})()"

        /** Viewer page mode for the image at index: 1 = single, 2 = type 1, 3/4 = type 2 (4 when ImageSettings.reverse.value).  */
        @JvmStatic
        fun viewerPage(activity: MainActivity?, adapter: WebGridAdapter?, index: Int): Int {
            if (!AppIntents.imageViewerDualPage(activity) || adapter == null) {
                return 1
            }
            val types = adapter.imageSizes
            val type = if (types != null && index >= 0 && index < types.size) types[index] else 0
            if (type == 2) {
                return if (ImageSettings.reverse.value) 4 else 3
            }
            return if (type == 1) 2 else 1
        }
    }
}

/**
 * The pictures of [source] whose type is in the [type] bits (2 JPG, 4 PNG, 8 GIF, 16 WebP, 32 other, 64 no extension;
 * 126 = all); null when cancelled meanwhile.
 */
internal fun CoroutineScope.imagesOfType(source: List<String?>, type: Int): ArrayList<String?>? {
    if (type == 126) return ArrayList(source)
    val list = ArrayList<String?>()
    for (url in ArrayList(source)) {
        if (!isActive) return null
        val ext = FileNames.fileExtFromName(url, true)
        val bit = when {
            ext.isNullOrEmpty() -> 64
            ext == "jpg" -> 2
            ext == "png" -> 4
            ext == "gif" -> 8
            ext == "webp" -> 16
            else -> 32
        }
        if ((type and bit) == bit) list.add(url)
    }
    return list
}
