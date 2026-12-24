package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.list.FileType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.view.anyListener
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.PictureDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.View
import android.webkit.URLUtil
import android.widget.FrameLayout
import android.widget.ImageView.ScaleType
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.request.RequestListener
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import ch.opumlabs.opumbrowser.main.TextFormat.parseLongSafe
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ImageUtil.releaseRetriever
import ch.opumlabs.opumbrowser.main.TextFormat.stripMarker
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.MainUtil.SizeItem
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.TextFormat.underlined
import ch.opumlabs.opumbrowser.main.TextFormat.durationTextFull
import ch.opumlabs.opumbrowser.main.MainUtil.copyTextToast
import ch.opumlabs.opumbrowser.main.TextFormat.formatDate
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.view.MyRoundImage
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Item details for list screens ([listType] = list type, [childItem] the item): an icon / preview header (favicon, file
 * thumbnail, image or SVG preview through Glide / [MainListLoader], unchanged and still on the old image views) and
 * up to nine label / value rows (name, URL / domain, title, resolution, album / site, genre / link, duration,
 * size / file, modified; media details read in the background with `MediaMetadataRetriever`; site and link copy
 * the URL when tapped). The row logic is the old code running on small Compose-state stand-ins ([UiNode]). Compose
 * now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogInfo(mainActivity: android.app.Activity?, listType: Int, childItem: ChildItem?) : ComposeBottomDialog(mainActivity) {
    /** Compose stand-in for the old row layouts and their label / value text views. */
    inner class UiNode(visible: Boolean = true) {
        var shown by mutableStateOf(visible)
        var textValue by mutableStateOf<String?>(null)
        var textRes by mutableIntStateOf(0)
        var click by mutableStateOf<View.OnClickListener?>(null)
        fun setText(retry: CharSequence?) { textValue = retry?.toString(); textRes = 0 }
        fun setText(res: Int) { textRes = res; textValue = null }
        fun setOnClickListener(newClick: View.OnClickListener?) { click = newClick }
        @Composable
        fun str(): String = if (textRes != 0) stringResource(textRes) else textValue ?: ""
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())

    var listLoader: MainListLoader? = null
    var previewUrl: GlideUrl? = null
    var glide: GlideRequests? = null
    var previewFailed: Boolean = false
    var copyNamespace: String? = null
    var copyPath: String? = null
    var previewSizeListener: RequestListener<Any?>? = null
    var iconLoadListener: RequestListener<Any?>? = null
    var previewLoadListener: RequestListener<Any?>? = null
    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var listType: Int = listType
    var item: ChildItem? = childItem
    var isRemote: Boolean = false
    /** Non-null while open (old root view check). */
    var aliveToken: Any? = Any()
    /** Header frame with the icon [iconView]; the preview [previewView] moves in here once loaded (old [applyPreviewSize]). */
    var headerFrame: FrameLayout? = null
    var iconView: MyRoundImage? = null
    var iconAltView: MyRoundImage? = null
    var previewView: MyRoundImage? = null
    var loadCover: LoadCover? = null
    val row1: UiNode = UiNode(false)
    val row1Label: UiNode = UiNode()
    val row1Value: UiNode = UiNode()
    val row2: UiNode = UiNode(false)
    val row2Label: UiNode = UiNode()
    val row2Value: UiNode = UiNode()
    val row3: UiNode = UiNode(false)
    val row3Label: UiNode = UiNode()
    val row3Value: UiNode = UiNode()
    val row4: UiNode = UiNode(false)
    val row4Label: UiNode = UiNode()
    val row4Value: UiNode = UiNode()
    val row5: UiNode = UiNode(false)
    val row5Label: UiNode = UiNode()
    val row5Value: UiNode = UiNode()
    val row6: UiNode = UiNode(false)
    val row6Label: UiNode = UiNode()
    val row6Value: UiNode = UiNode()
    val row7: UiNode = UiNode(false)
    val row7Label: UiNode = UiNode()
    val row7Value: UiNode = UiNode()
    val row8: UiNode = UiNode(false)
    val row8Label: UiNode = UiNode()
    val row8Value: UiNode = UiNode()
    val row9: UiNode = UiNode(false)
    val row9Label: UiNode = UiNode()
    val row9Value: UiNode = UiNode()
    private val rows: List<Triple<UiNode, UiNode, UiNode>>
        get() = listOf(
            Triple(row1, row1Label, row1Value), Triple(row2, row2Label, row2Value), Triple(row3, row3Label, row3Value), Triple(row4, row4Label, row4Value),
            Triple(row5, row5Label, row5Value), Triple(row6, row6Label, row6Value), Triple(row7, row7Label, row7Value), Triple(row8, row8Label, row8Value),
            Triple(row9, row9Label, row9Value),
        )

    init {
        previewSizeListener = ApplyPreviewSizeLoadListener()
        iconLoadListener = LoadIconLoadListener()
        previewLoadListener = LoadPreviewLoadListener()
        if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.AD_SITES || listType == ListKind.OVERLAY_SITES || listType == ListKind.POPUP_SITES || listType == ListKind.LINK_SITES || listType == ListKind.BLOCKED_SITES || listType == ListKind.JAVASCRIPT_SITES || listType == ListKind.TEMP_MEMORY_SITES || listType == ListKind.TRANSLATE_SITES || listType == ListKind.SEARCH_HISTORY || listType == ListKind.USER_AGENTS) {
            isRemote = true
        } else if (listType == ListKind.FILTERS && URLUtil.isNetworkUrl(childItem?.path)) {
            isRemote = true
        }
        val ctx = context
        val header = FrameLayout(ctx)
        header.visibility = View.GONE
        val icon = MyRoundImage(ctx)
        icon.scaleType = ScaleType.CENTER_CROP
        icon.setCircleRadius(MainApp.dp40 / 2.0f)
        icon.visibility = View.GONE
        val lp = FrameLayout.LayoutParams(MainApp.dp40, MainApp.dp40)
        lp.gravity = Gravity.CENTER_HORIZONTAL
        lp.topMargin = MainApp.dp16
        lp.bottomMargin = MainApp.dp16
        header.addView(icon, lp)
        val previewHost = FrameLayout(ctx)
        val preview = MyRoundImage(ctx)
        preview.scaleType = ScaleType.FIT_CENTER
        preview.visibility = View.GONE
        val lp2 = FrameLayout.LayoutParams(MATCH_PARENT, dpToPx(ctx, 140.0f).toInt())
        lp2.marginStart = MainApp.dp16
        lp2.marginEnd = MainApp.dp16
        previewHost.addView(preview, lp2)
        val cover = LoadCover(ctx, if (AppState.darkUi) MainConst.TEXT_LIGHT else ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(false), dpToPx(ctx, 2.0f).toInt(), MainApp.dp24)
        cover.visibility = View.GONE
        val lp3 = FrameLayout.LayoutParams(MainApp.dp48, MainApp.dp48)
        lp3.gravity = Gravity.CENTER
        previewHost.addView(cover, lp3)
        headerFrame = header
        iconView = icon
        previewView = preview
        loadCover = cover
        setSheet {
            AndroidView(factory = { header }, modifier = Modifier.fillMaxWidth())
            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth().heightIn(min = 72.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    for ((row, label, value) in rows) {
                        if (!row.shown) continue
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(label.str(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val click = value.click
                            if (click != null) {
                                Text(
                                    value.str(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    modifier = Modifier.padding(top = 4.dp).clickable { click.onClick(null) },
                                )
                            } else {
                                Text(value.str(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                    }
                }
                AndroidView(factory = { previewHost }, modifier = Modifier.fillMaxWidth())
            }
        }
        mainHandler?.post { imageSize() }
    }


    private fun loadIconTask(): Runnable {
        fun loadIconStep(): Runnable {
            return Runnable {
                val glideRequests = glide ?: return@Runnable
                val iconView = this.iconView ?: return@Runnable
                glideRequests.load(previewUrl).diskCacheStrategy(DiskCacheStrategy.NONE).into(iconView)
            }
        }
        return Runnable {
            val dialogInfo = this@DialogInfo
            dialogInfo.hostActivity?.let { mainActivity ->
                if (dialogInfo.glide == null) {
                    dialogInfo.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogInfo.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadIconStep())
            }
        }
    }
    internal inner class LoadIconLoadListener : RequestListener<Any?> {
        private fun reloadIcon() {
            loadIcon()
        }
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            val roundImage: MyRoundImage? = if (previewUrl != null && !previewFailed) previewView else null
            if (previewUrl != null && !previewFailed && roundImage != null) {
                previewFailed = true
                roundImage.post { reloadIcon() }
            }
            return true
        }
        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val drawable = resource as Drawable
            val iconView = this@DialogInfo.iconView
            if (glide == null || iconView == null) {
                return false
            }
            applyPreviewSize(drawable)
            (this@DialogInfo.iconAltView)?.let { iconAltView ->
                iconView.setVisibility(View.GONE)
                iconAltView.setVisibility(View.VISIBLE)
            }
            return false
        }
    }
    private fun loadPreviewTask(): Runnable {
        fun loadPreviewStep(): Runnable {
            return Runnable {
                val dialogInfo = this
                val glideRequests = dialogInfo.glide ?: return@Runnable
                val previewView = dialogInfo.previewView ?: return@Runnable
                val previewUrl = dialogInfo.previewUrl
                if (previewUrl != null) {
                    glideRequests.`as`(PictureDrawable::class.java).load(previewUrl).anyListener(dialogInfo.previewLoadListener).into(previewView)
                } else {
                    val path = dialogInfo.item?.path ?: return@Runnable
                    glideRequests.`as`(PictureDrawable::class.java).load(path).anyListener(dialogInfo.previewLoadListener).into(previewView)
                }
            }
        }
        return Runnable {
            val dialogInfo = this@DialogInfo
            dialogInfo.hostActivity?.let { mainActivity ->
                if (dialogInfo.glide == null) {
                    dialogInfo.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogInfo.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadPreviewStep())
            }
        }
    }
    internal inner class LoadPreviewLoadListener : RequestListener<Any?> {
        private fun reloadPreview() {
            loadPreview()
        }
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            val roundImage: MyRoundImage? = if (previewUrl != null && !previewFailed) previewView else null
            if (previewUrl != null && !previewFailed && roundImage != null) {
                previewFailed = true
                roundImage.post { reloadPreview() }
            }
            return true
        }
        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val pictureDrawable = resource as PictureDrawable
            val iconView = this@DialogInfo.iconView
            if (glide == null || iconView == null) {
                return false
            }
            applyPreviewSize(pictureDrawable)
            (this@DialogInfo.iconAltView)?.let { iconAltView ->
                iconView.setVisibility(View.GONE)
                iconAltView.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                iconAltView.setVisibility(View.VISIBLE)
            }
            return false
        }
    }
    /** Shows the header with the icon. */
    fun showHeader() {
        iconView?.setVisibility(View.VISIBLE)
        headerFrame?.setVisibility(View.VISIBLE)
    }

    /** A retriever reading [path], or null when it cannot be read. */
    private fun openRetriever(path: String?): MediaMetadataRetriever? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, Uri.parse(path))
            retriever
        } catch (_: Exception) {
            ImageUtil.releaseRetriever(retriever)
            null
        }
    }

    private fun loadLangTask(): Runnable {
        fun showLangStep(lang: String?, row4Text: String?, row5Text: String?, row6Text: String?, time: Long) {
            if (aliveToken == null) return
            val coverView = loadCover ?: return
            coverView.setVisibility(View.GONE)
            if (!lang.isNullOrEmpty()) {
                row3.shown = true
                row3Label.setText(AppR.string.title)
                row3Value.setText(lang)
            }
            val res = row4Text
            if (!res.isNullOrEmpty()) {
                row4.shown = true
                row4Label.setText(AppR.string.artist)
                row4Value.setText(res)
            }
            if (!row5Text.isNullOrEmpty()) {
                row5.shown = true
                row5Label.setText(AppR.string.music_album)
                row5Value.setText(row5Text)
            }
            if (!row6Text.isNullOrEmpty()) {
                row6.shown = true
                row6Label.setText(AppR.string.genre)
                row6Value.setText(row6Text)
            }
            if (time > 0) {
                row7.shown = true
                row7Label.setText(AppR.string.duration)
                row7Value.setText(TextFormat.durationTextFull(time))
            }
        }
        return Runnable {
            val item = this.item
            if (loadCover == null || item == null) {
                return@Runnable
            }
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var genre: String? = null
            var duration = 0L
            openRetriever(item.path)?.let { retriever ->
                title = stripMarker(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
                artist = stripMarker(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
                album = stripMarker(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
                genre = stripMarker(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE))
                duration = parseLongSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
                releaseRetriever(retriever)
            }
            loadCover?.post { showLangStep(title, artist, album, genre, duration) }
        }
    }
    private fun loadCountTask(): Runnable {
        fun showCountStep(count: Int, index: Int, position: Int, time: Long) {
            this.loadCover?.let { loadCover ->
                loadCover.setVisibility(View.GONE)
                val position = if (count > 0) index else 0
                if (count > 0 && position > 0) {
                    if (position % 180 == 0) {
                        row4Value.setText("" + count + " x " + position)
                    } else {
                        row4Value.setText("" + position + " x " + count)
                    }
                }
                if (time > 0) {
                    row7Value.setText(TextFormat.durationTextFull(time))
                }
            }
        }
        return Runnable {
            val item = this.item
            if (this.loadCover == null || item == null) {
                return@Runnable
            }
            var width = 0
            var height = 0
            var rotation = 0
            var duration = 0L
            openRetriever(item.path)?.let { retriever ->
                width = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
                height = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
                rotation = parseIntSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
                duration = parseLongSafe(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))
                releaseRetriever(retriever)
            }
            this.loadCover?.post { showCountStep(width, height, rotation, duration) }
        }
    }


    private fun imageSize() {
        val childItem: ChildItem? = this.item
        val time: Long
        val marker: Char
        val listType = this.listType
        if (listType != ListKind.SCRIPTS) {
            val isRemote = this.isRemote
            val item = this.item
            val context = appContext
            if (aliveToken != null && context != null && item != null) {
                if (listType != ListKind.AD_SITES && listType != ListKind.OVERLAY_SITES && listType != ListKind.POPUP_SITES && listType != ListKind.LINK_SITES && listType != ListKind.JAVASCRIPT_SITES && listType != ListKind.TEMP_MEMORY_SITES && listType != ListKind.TRANSLATE_SITES && !item.name.isNullOrEmpty()
                ) {
                    val label = this.row1Label
                    if (listType == ListKind.BLOCKED_SITES) {
                        label.setText(AppR.string.domain_url)
                    } else if (listType == ListKind.MEMOS) {
                        label.setText(AppR.string.memo_title)
                    } else {
                        label.setText(AppR.string.name)
                    }
                    val row1Value = this.row1Value
                    if (listType == ListKind.BLOCKED_SITES) {
                        row1Value.setText(item.path)
                    } else {
                        row1Value.setText(item.name)
                    }
                    val darkUi = AppState.darkUi
                    val row1Label = this.row1Label
                    row1.shown = true
                }
                if (item.itemType == 3 && aliveToken != null) {
                    loadCover?.setVisibility(View.VISIBLE)
                    runInBackground(loadLangTask())
                }
                if (isRemote && !item.path.isNullOrEmpty()) {
                    if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY) {
                        row2Label.setText(AppR.string.url)
                        var decodedPath = urlDecode(item.path)
                        if (decodedPath.isNullOrEmpty()) {
                            decodedPath = item.path
                        }
                        if (decodedPath != null && decodedPath.length > 200) {
                            decodedPath = decodedPath.substring(0, 200)
                        }
                        row2Value.setText(decodedPath)
                    } else if (listType == ListKind.AD_SITES || listType == ListKind.OVERLAY_SITES || listType == ListKind.POPUP_SITES || listType == ListKind.LINK_SITES || listType == ListKind.JAVASCRIPT_SITES || listType == ListKind.TEMP_MEMORY_SITES || listType == ListKind.TRANSLATE_SITES) {
                        row2Label.setText(AppR.string.domain_url)
                        row2Value.setText(item.name)
                    } else if (listType == ListKind.BLOCKED_SITES) {
                        row2Label.setText(AppR.string.image)
                        row2Value.setText(item.name)
                    } else if (listType == ListKind.FILTERS || listType == ListKind.SEARCH_HISTORY) {
                        row2Label.setText(AppR.string.url)
                        row2Value.setText(item.path)
                    } else {
                        val label = row2Label
                        if (listType == ListKind.USER_AGENTS) {
                            label.setText(AppR.string.user_agent)
                            row2Value.setText(item.path)
                        } else {
                            label.setText(AppR.string.domain_name)
                            row2Value.setText(item.path)
                        }
                    }
                    val darkUi = AppState.darkUi
                    val label = row2Label
                    row2.shown = true
                }
                if (listType == ListKind.DOWNLOADS) {
                    if (item.listType == FileType.SAVED_PAGE && !item.url.isNullOrEmpty()) {
                        row3.shown = true
                        row3Label.setText(AppR.string.url)
                        val decodedUrl = urlDecode(item.url)
                        val noUrl = decodedUrl.isNullOrEmpty()
                        val row3Value = this.row3Value
                        if (noUrl) {
                            row3Value.setText(item.url)
                        } else {
                            row3Value.setText(decodedUrl)
                        }
                        val darkUi = AppState.darkUi
                        val label = row3Label
                    }
                    val itemType = item.itemType
                    if (itemType == 1) {
                        val sizeItem: SizeItem? = if (!item.path.isNullOrEmpty()) ImageUtil.imageSize(
                                context,
                                item.path
                            ) else null
                        if (!item.path.isNullOrEmpty() && sizeItem != null && sizeItem.width > 0 && sizeItem.height > 0) {
                            row4.shown = true
                            row4Label.setText(AppR.string.resolution)
                            row4Value.setText("" + sizeItem.width + " x " + sizeItem.height)
                            val darkUi = AppState.darkUi
                            val label = row4Label
                        }
                    } else if (itemType == 2 && aliveToken != null) {
                        val darkUi = AppState.darkUi
                        val label = row4Label
                        row4.shown = true
                        row7.shown = true
                        row4Label.setText(AppR.string.resolution)
                        row4Value.setText(".")
                        row7Label.setText(AppR.string.duration)
                        row7Value.setText(".")
                        loadCover?.setVisibility(View.VISIBLE)
                        runInBackground(loadCountTask())
                    }
                }
                if ((!isRemote || listType == ListKind.FILTERS) && !item.subText.isNullOrEmpty()) {
                    if (listType == ListKind.ALBUM_RECORDS || listType == ListKind.PDF_RECORDS || listType == ListKind.ARCHIVE_RECORDS) {
                        row8Label.setText(AppR.string.bookmark)
                    } else {
                        val isDir = item.isDir
                        val label = row8Label
                        if (isDir) {
                            label.setText(AppR.string.file)
                        } else {
                            label.setText(AppR.string.size)
                        }
                    }
                    row8.shown = true
                    row8Value.setText(item.subText)
                    val darkUi = AppState.darkUi
                    val label = row8Label
                }
                if (item.time > 0) {
                    row9.shown = true
                    row9Label.setText(AppR.string.modified)
                    row9Value.setText(
                        TextFormat.formatDate(
                            item.time,
                            null,
                            "yyyy.MM.dd  hh:mm:ss a"
                        )
                    )
                    val darkUi = AppState.darkUi
                    val label = row9Label
                }
            }
        } else if (aliveToken != null && appContext != null && childItem != null) {
            if (childItem.name.isNullOrEmpty() && childItem.badge.isNullOrEmpty()) {
                time = 0
            } else {
                row1.shown = true
                val darkUi = AppState.darkUi
                time = 0
                val label = this.row1Label
                val res =
                    if (!childItem.badge.isNullOrEmpty()) childItem.badge else childItem.name
                this.row1Label.setText(AppR.string.name)
                this.row1Value.setText(res)
            }
            if (!childItem.subText.isNullOrEmpty()) {
                row2.shown = true
                val darkUi = AppState.darkUi
                val label = row2Label
                var version: String = childItem.subText.orEmpty()
                if (version.length > 1 && version.startsWith("v")) {
                    version = version.substring(1)
                }
                row2Label.setText(AppR.string.version)
                row2Value.setText(version)
            }
            if (!childItem.dirName.isNullOrEmpty() || !childItem.mimeType.isNullOrEmpty()) {
                row3.shown = true
                val darkUi = AppState.darkUi
                val label = row3Label
                val res =
                    if (!childItem.mimeType.isNullOrEmpty()) childItem.mimeType else childItem.dirName
                row3Label.setText(AppR.string.info)
                this.row3Value.setText(res)
            }
            if (!childItem.author.isNullOrEmpty()) {
                row4.shown = true
                val darkUi = AppState.darkUi
                val label = row4Label
                row4Label.setText(AppR.string.author)
                row4Value.setText(childItem.author)
            }
            if (URLUtil.isNetworkUrl(childItem.namespace)) {
                row5.shown = true
                val dark = AppState.darkUi
                val row5Label = this.row5Label
                val darkUi = AppState.darkUi
                val value = row5Value
                var decodedNamespace = urlDecode(childItem.namespace)
                if (decodedNamespace.isNullOrEmpty()) {
                    decodedNamespace = childItem.namespace
                }
                this.row5Label.setText(AppR.string.site)
                row5Value.setText(TextFormat.underlined(decodedNamespace))
                copyNamespace = decodedNamespace
                row5Value.setOnClickListener(copyUrlAClick())
            }
            val path = childItem.path
            if (path.isNullOrEmpty()) {
                marker = '\u0000'
            } else if (URLUtil.isNetworkUrl(path)) {
                marker = '\u0001'
            } else {
                marker = if (path.startsWith("userscript://")) '\u0002' else '\u0003'
            }
            if (marker.code != 0) {
                row6.shown = true
                val dark = AppState.darkUi
                val row6Label = this.row6Label
                this.row6Label.setText(AppR.string.link)
                if (marker.code == 1) {
                    val darkUi = AppState.darkUi
                    val value = row6Value
                    var decodedItemPath = urlDecode(childItem.path)
                    if (decodedItemPath.isNullOrEmpty()) {
                        decodedItemPath = childItem.path
                    }
                    row6Value.setText(TextFormat.underlined(decodedItemPath))
                    copyPath = decodedItemPath
                    row6Value.setOnClickListener(copyUrlBClick())
                } else if (marker.code == 2) {
                    val darkUi = AppState.darkUi
                    val value = row6Value
                    row6Value.setText(AppR.string.user_defined)
                } else {
                    val darkUi = AppState.darkUi
                    val value = row6Value
                    row6Value.setText(AppR.string.local_file)
                }
            }
            if (childItem.time > time) {
                row7.shown = true
                val darkUi = AppState.darkUi
                val label = row7Label
                row7Label.setText(AppR.string.modified)
                row7Value.setText(TextFormat.formatDate(childItem.time, null, "yyyy.MM.dd  hh:mm:ss a"))
            }
        }
        if (aliveToken == null) {
            return
        }
        show()
        mainHandler?.post { showItem() }
    }
    private fun showItem() {
        val listType = this.listType
        if (listType == ListKind.SCRIPTS) {
            val childItem = item
            val iconView = this.iconView
            if (iconView == null || childItem == null) {
                return
            }
            iconView.showIcon(childItem.iconColor, childItem.iconRes)
            showHeader()
            val dir = childItem.dir
            if (URLUtil.isNetworkUrl(dir)) {
                previewUrl = UrlHeaders.glideUrlFor(appContext, dir, null)
                runInBackground(loadIconTask())
                return
            }
            return
        }
        if (listType == ListKind.BLOCKED_SITES) {
            loadIcon()
            return
        }
        val iconView = this.iconView
        var childItem: ChildItem? = if (iconView == null) null else item
        if (iconView == null || childItem == null || listType == ListKind.AD_SITES || listType == ListKind.OVERLAY_SITES || listType == ListKind.POPUP_SITES || listType == ListKind.LINK_SITES || listType == ListKind.FILTERS || listType == ListKind.JAVASCRIPT_SITES || listType == ListKind.TEMP_MEMORY_SITES || listType == ListKind.TRANSLATE_SITES) {
            return
        }
        if (listType == ListKind.DOWNLOADS) {
            if (childItem.status != DownStatus.DONE) {
                iconView.showIcon(childItem.iconColor, childItem.iconRes)
                showHeader()
                return
            }
        } else if (listType == ListKind.HISTORY) {
            val iconRes = childItem.iconRes
            if (iconRes == AppR.drawable.outline_offline_pin_black_24) {
                iconView.showIcon(childItem.iconColor, iconRes)
                showHeader()
                return
            }
        } else if (listType == ListKind.SEARCH_HISTORY) {
            val iconColor = childItem.iconColor
            if (iconColor != 0) {
                iconView.showIcon(iconColor, childItem.iconRes)
                showHeader()
                return
            }
        } else if (listType == ListKind.USER_AGENTS) {
            iconView.showLetterIcon(childItem.iconColor, childItem.iconRes, childItem.name, null)
            showHeader()
            return
        } else if (listType == ListKind.MEMOS) {
            return
        }
        val itemType = childItem.itemType
        if (itemType != 1 && itemType != 2 && itemType != 3 && itemType != 4 && itemType != 5 && itemType != 6 && itemType != 11) {
            iconView.showIcon(childItem.iconColor, childItem.iconRes)
            showHeader()
            return
        }
        val query = ChildItem()
        if (itemType == 11) {
            query.listType = listType
            query.itemType = itemType
            val filePath = childItem.filePath
            query.path = filePath
            query.name = childItem.name
            query.filePath = filePath
            query.id = childItem.id
            query.position = childItem.position
            query.iconColor = childItem.iconColor
            query.iconRes = childItem.iconRes
            childItem = query
        }
        if (childItem.path.isNullOrEmpty()) {
            if (isRemote) {
                iconView.showLetterIcon(childItem.iconColor, childItem.iconRes, childItem.name, null)
            } else {
                iconView.showIcon(childItem.iconColor, childItem.iconRes)
            }
            showHeader()
            return
        }
        if (childItem.itemType == 1) {
            iconView.showIcon(childItem.iconColor, childItem.iconRes)
            showHeader()
            if (isSvgName(childItem.name)) {
                loadPreview()
            } else {
                previewView?.setVisibility(View.INVISIBLE)
                runInBackground(loadThumbTask())
            }
            return
        }
        val cached = MainListLoader.cachedIconFor(childItem)
        if (ImageUtil.isBitmapOk(cached)) {
            applyIcon(cached)
            if (childItem.itemType == 4) {
                iconView.setBackColor(MainConst.ICON_LIGHT)
            }
            iconView.setImageBitmap(cached)
            showHeader()
            return
        }
        val context = appContext ?: return
        val loader = MainListLoader(context, false, iconLoadListener())
        listLoader = loader
        iconView.showIcon(childItem.iconColor, childItem.iconRes)
        iconView.setTag(childItem.position)
        showHeader()
        loader.enqueue(childItem, iconView)
    }
    private fun copyUrlAClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            MainUtil.copyTextToast(appContext, AppR.string.copied_clipboard, "Copied URL", copyNamespace)
        }
    }
    private fun copyUrlBClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            MainUtil.copyTextToast(appContext, AppR.string.copied_clipboard, "Copied URL", copyPath)
        }
    }
    private fun iconLoadListener(): ListLoadListener {
        return object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
                val iconView = this@DialogInfo.iconView
                if (iconView == null || !isRemote) {
                    return
                }
                iconView.usePath(null, true)
                if (childItem != null) {
                    iconView.showLetterIcon(childItem.iconColor, childItem.iconRes, childItem.name, null)
                }
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                val iconView = this@DialogInfo.iconView ?: return
                applyIcon(bitmap)
                if (childItem?.itemType == 4) {
                    iconView.setBackColor(MainConst.ICON_LIGHT)
                }
                iconView.usePath(null, true)
                iconView.setImageBitmap(bitmap)
            }
        }
    }
    private fun loadThumbTask(): Runnable {
        fun loadThumb() {
            val glideRequests = glide ?: return
            val previewView = this.previewView ?: return
            val path = item?.path ?: return
            glideRequests.load(path).diskCacheStrategy(DiskCacheStrategy.NONE).anyListener(previewSizeListener).into(previewView)
        }
        return Runnable {
            val dialogInfo = this@DialogInfo
            dialogInfo.hostActivity?.let { mainActivity ->
                if (dialogInfo.glide == null) {
                    dialogInfo.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogInfo.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { loadThumb() }
            }
        }
    }
    internal inner class ApplyPreviewSizeLoadListener : RequestListener<Any?> {
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            return true
        }
        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val drawable = resource as Drawable
            val iconView = this@DialogInfo.iconView
            if (glide == null || iconView == null) {
                return false
            }
            applyPreviewSize(drawable)
            (this@DialogInfo.iconAltView)?.let { iconAltView ->
                iconView.setVisibility(View.GONE)
                iconAltView.setVisibility(View.VISIBLE)
            }
            return false
        }
    }
    private fun loadImageTask(): Runnable {
        fun loadImageStep(): Runnable {
            return Runnable {
                val glideRequests = glide ?: return@Runnable
                val previewView = this.previewView ?: return@Runnable
                glideRequests.load(previewUrl).diskCacheStrategy(DiskCacheStrategy.NONE).anyListener(iconLoadListener).into(previewView)
            }
        }
        return Runnable {
            val dialogInfo = this@DialogInfo
            dialogInfo.hostActivity?.let { mainActivity ->
                if (dialogInfo.glide == null) {
                    dialogInfo.glide = GlideApp.with(mainActivity)
                }
                val handler = dialogInfo.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadImageStep())
            }
        }
    }

    fun loadIcon() {
        val iconView = this.iconView ?: return
        val childItem = item ?: return
        iconView.showIcon(childItem.iconColor, childItem.iconRes)
        showHeader()
        val name = childItem.name
        if (name.isNullOrEmpty()) {
            return
        }
        if (isSvgName(guessDownloadName(name, null, null, true))) {
            loadPreview()
            return
        }
        previewView?.setVisibility(View.INVISIBLE)
        previewUrl = UrlHeaders.glideUrlFor(appContext, name, if (previewFailed) null else name)
        runInBackground(loadImageTask())
    }

    fun applyIcon(bitmap: Bitmap?) {
        if (bitmap == null || !ImageUtil.isBitmapOk(bitmap)) {
            return
        }
        val iconView = this.iconView ?: return
        val layoutParams = iconView.layoutParams ?: return
        val isRemote = this.isRemote
        val listType = this.listType
        if (!isRemote && (listType != ListKind.DOWNLOADS || item?.listType != FileType.SAVED_PAGE)) {
            val iconSize = Math.round(dpToPx(appContext, 140.0f))
            layoutParams.height = iconSize
            layoutParams.width = Math.round(bitmap.width.toFloat() / bitmap.height * iconSize)
            return
        }
        if (listType == ListKind.SEARCH_HISTORY) {
            iconView.setScaleType(ScaleType.FIT_CENTER)
        } else {
            iconView.setIconSmall(true)
        }
        val height = MainApp.dp40
        layoutParams.height = height
        layoutParams.width = height
    }

    fun applyPreviewSize(drawable: Drawable?) {
        val headerFrame = this.headerFrame
        if (drawable == null || this.previewView == null || iconAltView != null || headerFrame == null) {
            return
        }
        try {
            val intrinsicWidth = drawable.intrinsicWidth
            val intrinsicHeight = drawable.intrinsicHeight
            var width = if (intrinsicWidth <= 0 || intrinsicHeight <= 0) 0 else (headerFrame.width - (MainApp.dp16 shl 1))
            if (intrinsicWidth <= 0 || intrinsicHeight <= 0 || width <= 0) {
                return
            }
            val aspect = intrinsicWidth.toFloat() / intrinsicHeight
            val previewHeight = dpToPx(appContext, 140.0f).toInt()
            val previewWidth = Math.round(previewHeight * aspect)
            if (previewWidth <= width) {
                width = previewWidth
            }
            val previewView = this.previewView
            this.previewView = null
            detachFromParent(previewView)
            val layoutParams = FrameLayout.LayoutParams(width, previewHeight)
            layoutParams.gravity = Gravity.CENTER_HORIZONTAL
            val dp16Px = MainApp.dp16
            layoutParams.setMargins(dp16Px, dp16Px, dp16Px, dp16Px)
            headerFrame.addView(previewView, layoutParams)
            iconAltView = previewView
        } catch (e: Exception) {
            AppLog.skipped("DialogInfo.applyPreviewSize", e)
        }
    }

    fun loadPreview() {
        previewView?.setVisibility(View.INVISIBLE)
        val name = item?.name ?: return
        previewUrl = UrlHeaders.glideUrlFor(appContext, name, if (previewFailed) null else name)
        runInBackground(loadPreviewTask())
    }
    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        glide?.let { requests ->
            previewView?.let { requests.clear(it) }
            iconAltView?.let { requests.clear(it) }
            glide = null
        }
        aliveToken = null
        iconView?.release()
        iconView = null
        iconAltView?.release()
        iconAltView = null
        previewView?.release()
        previewView = null
        loadCover?.release()
        loadCover = null
        listLoader?.release()
        listLoader = null
        hostActivity = null
        appContext = null
        item = null
        headerFrame = null
        previewUrl = null
        copyNamespace = null
        copyPath = null
        super.dismiss()
    }

    companion object {
    }
}
