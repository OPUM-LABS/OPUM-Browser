package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.view.anyListener
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.main.MainItem
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.ComponentName
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.graphics.drawable.PictureDrawable
import android.os.Handler
import android.view.View
import android.webkit.URLUtil
import android.widget.FrameLayout
import android.widget.ImageView.ScaleType
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.transition.Transition
import com.bumptech.glide.util.Executors
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import ch.opumlabs.opumbrowser.main.PageScripts.googleLensJs
import ch.opumlabs.opumbrowser.main.ImageUtil.drawableToBitmap
import ch.opumlabs.opumbrowser.main.AppIntents.fileProviderUri
import ch.opumlabs.opumbrowser.main.FileNames.imageTypeOf
import ch.opumlabs.opumbrowser.main.FileNames.dataUriExt
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.AppIntents.shareFile
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.ImageUtil.zoneIconList
import ch.opumlabs.opumbrowser.main.FileNames.cacheFilePath
import ch.opumlabs.opumbrowser.main.ImageUtil.saveBitmapPng
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.main.TextFormat.stripPunctuation
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.view.MyGlideTarget
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebViewActivity

import java.io.File
import android.os.Looper
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Long-press menu for a link / image in the browser: a header (site icon or image thumbnail, title, a settings button
 * that picks which actions are listed), Link / Image tabs when both apply, and the action rows. Actions go back to
 * [UrlLinkListener] (open, copy, share, download, search by image ...); a few open a choice menu first. Mode 4 / 9
 * (direct image download / share) shows only a busy sheet while the image is fetched (in the background, [cacheImage]).
 * Compose now (on [ComposeBottomDialog]); same constructor ([theme] the old style, unused), shows itself.
 */
class DialogUrlLink(
    webViewActivity: WebViewActivity?,
    theme: Int,
    linkUrl: String?,
    imageUrl: String?,
    linkFlag: Boolean,
    extraUrl: String?,
    referer: String?,
    linkType: Int,
    urlLinkListener: UrlLinkListener?
) : ComposeBottomDialog(webViewActivity) {
    /** Stand-in for the old sheet view: alive while non-null, [itemType] shows / hides the busy state. */
    inner class LinkBox {
        var isLoading: Boolean = false
            private set
        fun setLoading(newIsLoading: Boolean) {
            isLoading = newIsLoading
            loading = newIsLoading
        }
    }

    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var listLoader: MainListLoader? = null
    var glide: GlideRequests? = null
    var imageFailed: Boolean = false
    private var shareJob: Job? = null
    var popupDialog: DialogSetPopup? = null
    var dataState: Int = 0
    var openAfterLoad: Boolean = false
    var mimeType: String? = null
    var lensPending: Boolean = false
    var iconRequestListener: RequestListener<Any?>? = null
    var imageRequestListener: RequestListener<Any?>? = null
    var imageTarget: MyGlideTarget<PictureDrawable>? = null
    var lensJsPage: String? = null
    var hostActivity: WebViewActivity? = null
    var lensJsImage: String? = null
    var appContext: Context? = null
    var linkUrl: String? = null
    var linkTitle: String? = null
    var linkHost: String? = null
    var imageUrl: String? = null
    var imageTitle: String? = null
    var iconUrl: String? = null
    var extraUrl: String? = null
    var referer: String? = null
    var hasLink: Boolean = false
    var hasImage: Boolean = false
    var linkFlag: Boolean = false
    var videoLabelSet: Boolean = false
    var showImage: Boolean = false
    var linkType: Int = 0
    var linkListener: UrlLinkListener? = null
    var linkBox: LinkBox? = null
    var iconView: MyRoundImage? = null
    var imageView: MyRoundImage? = null

    private var loading by mutableStateOf(false)
    /** 0 = waiting, 1 = menu, 2 = busy only (mode 4 / 9). */
    private var stage by mutableIntStateOf(0)
    private var title by mutableStateOf<String?>(null)
    private var page by mutableIntStateOf(0)
    private var tabs by mutableStateOf(false)
    private var linkItems by mutableStateOf<List<MainLinkItem>>(emptyList())
    private var imageItems by mutableStateOf<List<MainLinkItem>>(emptyList())
    private var iconHost by mutableStateOf<FrameLayout?>(null)
    /** Item id whose choice menu is open (-1 none) and its options. */
    private var popupId by mutableIntStateOf(-1)
    private var popupOptions by mutableStateOf<List<Int>>(emptyList())

    init {
        this.iconRequestListener = LoadImageLoadListener()
        this.imageRequestListener = ImageRequestListener()
        this.imageTarget = SetLoadingStep()
        this.hostActivity = webViewActivity
        this.appContext = context
        this.linkUrl = linkUrl
        this.imageUrl = imageUrl
        this.linkFlag = linkFlag
        this.extraUrl = extraUrl
        this.referer = referer
        this.linkListener = urlLinkListener
        this.showImage = ZoneSettings.linkImage.value
        this.linkType = linkType
        this.linkBox = LinkBox()
        setSheet { Sheet() }
        if (linkType != 4 && linkType != 9) {
            runInBackground(Runnable { prepareLink() })
        } else {
            stage = 2
            loading = true
            mainHandler?.post { showReady() }
        }
    }

    @Composable
    private fun ColumnScope.Sheet() {
        when (stage) {
            0 -> {}
            2 -> {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { dismiss() }) { Text(stringResource(AppR.string.close)) }
                }
            }
            else -> Menu()
        }
    }

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    @Composable
    private fun ColumnScope.Menu() {
        Row(Modifier.fillMaxWidth().height(72.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            iconHost?.let { host ->
                AndroidView(factory = { host }, modifier = Modifier.size(with(androidx.compose.ui.platform.LocalDensity.current) { MainApp.dp40.toDp() }))
            }
            Spacer(Modifier.width(16.dp))
            Text(
                title ?: "", style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { buildItemsClick().onClick(null) }) {
                Icon(painterResource(AppR.drawable.outline_settings_black_20), stringResource(AppR.string.setting))
            }
        }
        if (tabs) {
            PrimaryTabRow(selectedTabIndex = page) {
                Tab(selected = page == 0, onClick = { selectPage(0) }, text = { Text(stringResource(AppR.string.link)) })
                Tab(selected = page == 1, onClick = { selectPage(1) }, text = { Text(stringResource(AppR.string.image)) })
            }
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val image = page == 1
        val items = if (image) imageItems else linkItems
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 8.dp).alpha(if (loading) 0.5f else 1f)) {
            for (item in items) {
                androidx.compose.runtime.key(item.itemId, image) {
                    Box {
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).clickable(enabled = !loading) { onItemClick(item.itemId, null, image) }
                                .padding(start = 24.dp, end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.iconRes > 0) ResIcon(item.iconRes)
                            Spacer(Modifier.width(24.dp))
                            Text(
                                if (item.textRes > 0) stringResource(item.textRes) else (item.label ?: ""),
                                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = popupId == item.itemId, onDismiss = { popupId = -1 }) {
                            popupOptions.forEachIndexed { index, label ->
                                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { popupId = -1; onPopupPick(item.itemId, index) })
                            }
                        }
                    }
                }
            }
        }
    }

    /** Item icon (any drawable, drawn as the old row did). */
    @Composable
    private fun ResIcon(res: Int) {
        val ctx = LocalContext.current
        val loaded = remember(res) { try { ContextCompat.getDrawable(ctx, res) } catch (_: Exception) { null } }
        Canvas(Modifier.size(20.dp)) {
            val dr = loaded ?: return@Canvas
            dr.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            drawIntoCanvas { dr.draw(it.nativeCanvas) }
        }
    }


    /** Tab change. */
    private fun selectPage(pageValue: Int) {
        if (page == pageValue) return
        page = pageValue
        showImage = pageValue != 0
        showImageMode(showImage)
    }

    /** Builds the header icons and the lists, then shows the menu (old `BuildIconTask` / `3` / `8`). */
    private fun buildIconTask() {
        val context = appContext ?: return
        val host = FrameLayout(context)
        val round = MyRoundImage(context)
        round.setScaleType(ScaleType.CENTER_CROP)
        round.setCircleRadius(MainApp.dp40 / 2.0f)
        round.setVisibility(View.GONE)
        host.addView(round, -1, -1)
        val roundImage = MyRoundImage(context)
        roundImage.setScaleType(ScaleType.CENTER_CROP)
        roundImage.setCircleRadius(MainApp.dp40 / 2.0f)
        roundImage.setVisibility(View.GONE)
        host.addView(roundImage, -1, -1)
        iconView = round
        imageView = roundImage
        iconHost = host
        // the remembered tab (saved on dismiss) only changes when the user switches tabs
        if (!hasLink) {
            imageItems = listOfItems(buildItems(true))
            page = 1
            showImageMode(true)
        } else if (!hasImage) {
            linkItems = listOfItems(buildItems(false))
            page = 0
            showImageMode(false)
        } else {
            linkItems = listOfItems(buildItems(false))
            imageItems = listOfItems(buildItems(true))
            tabs = true
            page = if (showImage) 1 else 0
            showImageMode(showImage)
        }
        stage = 1
        showReady()
    }

    @Suppress("UNCHECKED_CAST")
    private fun listOfItems(list: ArrayList<MainLinkItem?>): List<MainLinkItem> = list.filterIsInstance<MainLinkItem>()

    /** Choice menu for items 4 (image / video), 6 (search engines) and 10 (home). */
    fun showPopup(view: View?, newPopupId: Int) {
        if (hostActivity == null) return
        popupOptions = when (newPopupId) {
            4 -> listOf(AppR.string.image, AppR.string.video)
            6 -> listOf(AppR.string.google, AppR.string.bing, AppR.string.yandex)
            10 -> listOf(AppR.string.opum_home, AppR.string.phone_home)
            else -> return
        }
        popupId = newPopupId
    }

    private fun onPopupPick(itemId: Int, index: Int) {
        val urlLinkListener = linkListener ?: return
        if (itemId == 4) {
            if (index == 1) {
                urlLinkListener.runAction(urlLinkListener.linkUrl(), itemId, index, extraUrl, true, null)
                return
            }
            loadImageData(true)
            return
        }
        if (itemId == 6 && index == 0) {
            lensPending = true
            searchImage()
            return
        }
        urlLinkListener.runAction(imageUrl, itemId, index, extraUrl, linkFlag, null)
    }

    /** Lists changed in the settings popup (old `ImageModeApply`). */
    internal inner class ImageModeApply(value: Int) : DialogApplyListener {
        val isOn: Boolean = value != 0

        override fun onApply() {
            if (isOn) {
                if (hasLink) imageItems = listOfItems(buildItems(true))
            } else {
                if (hasImage) linkItems = listOfItems(buildItems(false))
            }
        }
    }

    /** The video entry's label once the page reports a video. */
    fun updateVideoLabel() {
        if (videoLabelSet || !hasLink) return
        mainHandler?.post {
            val label = videoLabel(4)
            if (label.isNullOrEmpty()) return@post
            imageItems = imageItems.map {
                if (it.itemId == 4) MainLinkItem().also { n -> n.itemId = it.itemId; n.iconRes = it.iconRes; n.textRes = 0; n.label = label } else it
            }
        }
    }

    fun showReady() {
        if (linkBox != null) {
            show()
            val linkType = this.linkType
            if (linkType == 4) {
                loadImageData(true)
            } else if (linkType == 9) {
                searchImage()
            } else if (hasImage) {
                loadImageData(false)
            }
        }
    }

    /** Header: site icon + title, or the image thumbnail + its title. */
    fun showImageMode(showImage: Boolean) {
        val iconView = this.iconView
        if (iconView == null || imageView == null) {
            return
        }
        if (showImage) {
            iconView.setVisibility(View.GONE)
            imageView?.setVisibility(View.VISIBLE)
            title = imageTitle
        } else {
            iconView.setVisibility(View.VISIBLE)
            imageView?.setVisibility(View.GONE)
            title = linkTitle
        }
        mainHandler?.post(loadImageTask())
    }

    private fun prepareLink() {
        val unusedZero: Int = Y0
        if (!linkUrl.isNullOrEmpty()) {
            hasLink = true
            var linkText = linkUrl
            val decodedLink = urlDecode(linkText)
            if (!decodedLink.isNullOrEmpty()) {
                linkText = decodedLink
            }
            if (linkText != null && linkText.length > 100) {
                linkText = linkText.substring(0, 100)
            }
            linkTitle = linkText
            var linkHostText = linkUrl
            val linkHost = UrlUtil.hostOfUrl(linkHostText, true)
            if (!linkHost.isNullOrEmpty()) {
                if (linkHost.length <= 2 || !linkHost.startsWith(".", 1)) {
                    linkHostText =
                        if (linkHost.length <= 4 || !linkHost.startsWith("www.")) linkHost else linkHost.substring(
                            4
                        )
                } else {
                    linkHostText = linkHost.substring(2)
                }
            }
            this.linkHost = TextFormat.stripPunctuation(linkHostText, null)
        }
        if (!imageUrl.isNullOrEmpty()) {
            hasImage = true
            var imageText = imageUrl
            val decodedImage = urlDecode(imageText)
            if (!decodedImage.isNullOrEmpty()) {
                imageText = decodedImage
            }
            if (imageText != null && imageText.length > 100) {
                imageText = imageText.substring(0, 100)
            }
            imageTitle = imageText
        }
        val handler = mainHandler ?: return
        handler.post { buildIconTask() }
    }

    private fun loadImageTask(): Runnable {
        return Runnable {
            if (this.iconView == null || this.imageView == null) {
                return@Runnable
            }
            val noIcon = iconUrl.isNullOrEmpty()
            val imageView = this.imageView ?: return@Runnable
            if (noIcon) {
                if (imageView.visibility == View.VISIBLE) {
                    loadImage()
                    return@Runnable
                }
                this.iconView?.let { iconView ->
                    iconView.setIconSmall(false)
                    if (linkUrl.isNullOrEmpty()) {
                        this.iconView?.showLetterIcon(
                            MainConst.ICON_LIGHT,
                            AppR.drawable.outline_public_black_24,
                            linkHost,
                            null
                        )
                        return@Runnable
                    }
                    val childItem = ChildItem()
                    childItem.listType = ListKind.HISTORY
                    childItem.itemType = 11
                    childItem.path = linkUrl
                    val icon = MainListLoader.cachedIconFor(childItem)
                    if (ImageUtil.isBitmapOk(icon)) {
                        this.iconView?.setIconSmall(true)
                        this.iconView?.setImageBitmap(icon)
                        return@Runnable
                    } else {
                        listLoader = MainListLoader(
                            appContext,
                            false,
                            iconLoadListener()
                        )
                        this.iconView?.setTag(0)
                        listLoader?.enqueue(childItem, this.iconView)
                        return@Runnable
                    }
                }
                return@Runnable
            }
            if (imageView.visibility != View.VISIBLE) {
                if (this.iconView != null) {
                    if (iconUrl.isNullOrEmpty()) {
                        applyIcon(null)
                        return@Runnable
                    }
                    val cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, iconUrl))
                    if (ImageUtil.isBitmapOk(cached)) {
                        applyIcon(cached)
                        return@Runnable
                    }
                    val viewItem = ViewItem()
                    viewItem.itemType = 7
                    viewItem.url = iconUrl
                    viewItem.cacheType = 2
                    ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, this.iconView, iconItemListener())
                    return@Runnable
                }
                return@Runnable
            }
            if (this.imageView != null) {
                if (imageUrl.isNullOrEmpty()) {
                    applyImage(null)
                    return@Runnable
                }
                val cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, imageUrl))
                if (ImageUtil.isBitmapOk(cached)) {
                    applyImage(cached)
                    return@Runnable
                }
                val viewItem = ViewItem()
                viewItem.itemType = 7
                viewItem.url = imageUrl
                viewItem.referer = referer
                viewItem.cacheType = 2
                applyImage(null)
                ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, this.imageView, imageItemListener())
            }
        }
    }

    private fun iconLoadListener(): ListLoadListener {
        return object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
                val iconView = this@DialogUrlLink.iconView ?: return
                iconView.showLetterIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24, linkHost, null)
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (this@DialogUrlLink.iconView == null) {
                    return
                }
                val bitmapOk = ImageUtil.isBitmapOk(bitmap)
                val iconView = this@DialogUrlLink.iconView
                if (!bitmapOk) {
                    iconView?.showLetterIcon(
                        MainConst.ICON_LIGHT,
                        AppR.drawable.outline_public_black_24,
                        linkHost,
                        null
                    )
                } else {
                    iconView?.setIconSmall(true)
                    this@DialogUrlLink.iconView?.setImageBitmap(bitmap)
                }
            }
        }
    }

    internal inner class AnyListenerTask : Runnable {

        private fun loadImageStep(): Runnable {
            return Runnable {
                val glide = glide
                val imageView = imageView
                if (glide == null || imageView == null || imageUrl.isNullOrEmpty()) {
                    return@Runnable
                }
                val isNetworkImage = URLUtil.isNetworkUrl(imageUrl)
                val diskCacheStrategy = DiskCacheStrategy.NONE
                if (!isNetworkImage) {
                    (glide.load(imageUrl)
                        .diskCacheStrategy(diskCacheStrategy)).anyListener(iconRequestListener)
                        .into(imageView)
                    return@Runnable
                }
                var referer = this@DialogUrlLink.referer
                if (imageFailed) {
                    val isApi = MainConst.isApi28
                    referer = null
                }
                (glide.load(UrlHeaders.glideUrlFor(appContext, imageUrl, referer))
                    .diskCacheStrategy(diskCacheStrategy)).anyListener(iconRequestListener)
                    .into(imageView)
            }
        }

        override fun run() {
            val dialogUrlLink = this@DialogUrlLink
            val webViewActivity = dialogUrlLink.hostActivity ?: return
            if (dialogUrlLink.glide == null) {
                dialogUrlLink.glide = GlideApp.with(webViewActivity)
            }
            val handler = dialogUrlLink.mainHandler ?: return
            handler.post(loadImageStep())
        }
    }

    internal inner class LoadImageLoadListener : RequestListener<Any?> {

        private fun reloadImage() {
            val unusedZero: Int = Y0
            loadImage()
        }

        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (imageView != null) {
                if (!URLUtil.isNetworkUrl(imageUrl) || imageFailed) {
                    imageView?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_image_black_24)
                    return true
                }
                imageFailed = true
                mainHandler?.let { handler ->
                    handler.post { reloadImage() }
                    return true
                }
            }
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            return false
        }
    }

    internal inner class LoadLinkImageTask : Runnable {

        private fun loadLinkImageStep() {
            val dialogUrlLink = this@DialogUrlLink
            val glide = dialogUrlLink.glide
            val imageView = dialogUrlLink.imageView
            if (glide == null || imageView == null || dialogUrlLink.imageUrl.isNullOrEmpty()) {
                return
            }
            if (!URLUtil.isNetworkUrl(dialogUrlLink.imageUrl)) {
                ((glide.`as`(PictureDrawable::class.java)).load(
                    dialogUrlLink.imageUrl
                )).anyListener(dialogUrlLink.imageRequestListener).into(imageView)
                return
            }
            var referer = dialogUrlLink.referer
            if (dialogUrlLink.imageFailed) {
                val isApi = MainConst.isApi28
                referer = null
            }
            ((glide.`as`(PictureDrawable::class.java)).load(
                UrlHeaders.glideUrlFor(
                    dialogUrlLink.appContext,
                    dialogUrlLink.imageUrl,
                    referer
                )
            )).anyListener(dialogUrlLink.imageRequestListener).into(imageView)
        }

        override fun run() {
            val dialogUrlLink = this@DialogUrlLink
            val webViewActivity = dialogUrlLink.hostActivity ?: return
            if (dialogUrlLink.glide == null) {
                dialogUrlLink.glide = GlideApp.with(webViewActivity)
            }
            val handler = dialogUrlLink.mainHandler ?: return
            handler.post { loadLinkImageStep() }
        }
    }

    internal inner class ImageRequestListener : RequestListener<Any?> {

        private fun showImage() {
            val unusedZero: Int = Y0
            if (this@DialogUrlLink.imageView == null || imageUrl.isNullOrEmpty()) {
                return
            }
            runInBackground(LoadLinkImageTask())
        }

        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            if (this@DialogUrlLink.imageView != null) {
                if (!URLUtil.isNetworkUrl(imageUrl) || imageFailed) {
                    this@DialogUrlLink.imageView?.setLayerType(View.LAYER_TYPE_NONE, null)
                    this@DialogUrlLink.imageView?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_image_black_24)
                    return true
                }
                imageFailed = true
                mainHandler?.let { handler ->
                    handler.post { showImage() }
                    return true
                }
            }
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            val imageView = this@DialogUrlLink.imageView
            imageView?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            return false
        }
    }

    private fun iconItemListener(): ViewItemListener {
        return object : ViewItemListener {
            override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {
                val unusedZero: Int = Y0
                applyIcon(null)
            }

            override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                val unusedZero: Int = Y0
                applyIcon(bitmap)
            }
        }
    }

    private fun imageItemListener(): ViewItemListener {
        return object : ViewItemListener {
            override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {
            }

            override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                val unusedZero: Int = Y0
                applyImage(bitmap)
            }
        }
    }

    internal inner class RunActionTask : Runnable {

        private fun openAfterLoad() {
            if (this@DialogUrlLink.openAfterLoad) {
                this@DialogUrlLink.openAfterLoad = false
                if (linkBox == null) return
                val urlLinkListener = linkListener ?: return
                urlLinkListener.runAction(
                    imageUrl,
                    4,
                    0,
                    extraUrl,
                    linkFlag,
                    mimeType
                )
            }
        }

        override fun run() {
            if (guessDownloadName(imageUrl, null, null, true)?.let { Compress.isImageName(it, true, true) } == true) {
                mimeType = null
            } else {
                val dataExt = dataUriExt(imageUrl)
                if (!dataExt.isNullOrEmpty() && dataExt.startsWith("svg")) {
                    imageUrl = "data:image/" + dataExt
                }
                mimeType = "image/" + dataExt
            }
            dataState = 2
            if (!this@DialogUrlLink.openAfterLoad) return
            val handler = mainHandler ?: return
            handler.post { openAfterLoad() }
        }
    }

    internal inner class LoadImageFileTask : Runnable {

        internal inner class LoadImageFileStep : Runnable {

            internal inner class FileTarget : MyGlideTarget<File>() {
                override fun onResourceReady(resource: File, transition: Transition<in File>?) {
                    val file = resource as File?
                    val dialogUrlLink = this@DialogUrlLink
                    if (dialogUrlLink.linkBox != null) {
                        val imageUrl = dialogUrlLink.imageUrl
                        dialogUrlLink.shareJob?.cancel()
                        val handler = dialogUrlLink.mainHandler ?: return
                        handler.post(
                            shareStep(
                                dialogUrlLink,
                                imageUrl,
                                file,
                                null,
                                null
                            )
                        )
                    }
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    val loadImageFileTask = this@LoadImageFileTask
                    val linkBox = this@DialogUrlLink.linkBox ?: return
                    linkBox.setLoading(false)
                    showToast(this@DialogUrlLink.appContext, AppR.string.image_fail)
                }
            }

            internal inner class BitmapTarget : MyGlideTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    val bitmap = resource as Bitmap?
                    val dialogUrlLink = this@DialogUrlLink
                    if (dialogUrlLink.linkBox != null) {
                        val imageUrl = dialogUrlLink.imageUrl
                        dialogUrlLink.shareJob?.cancel()
                        val handler = dialogUrlLink.mainHandler ?: return
                        handler.post(
                            shareStep(
                                dialogUrlLink,
                                imageUrl,
                                null,
                                bitmap,
                                null
                            )
                        )
                    }
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    val loadImageFileTask = this@LoadImageFileTask
                    val linkBox = this@DialogUrlLink.linkBox ?: return
                    linkBox.setLoading(false)
                    showToast(this@DialogUrlLink.appContext, AppR.string.image_fail)
                }
            }

            override fun run() {
                val glide = glide
                if (glide == null || this@DialogUrlLink.imageUrl.isNullOrEmpty()) {
                    return
                }
                val isNetworkImage = URLUtil.isNetworkUrl(this@DialogUrlLink.imageUrl)
                val executor = Executors.mainThreadExecutor()
                if (!isNetworkImage) {
                    val glideRequest =
                        (glide.asBitmap()).load(this@DialogUrlLink.imageUrl)
                    glideRequest.into(BitmapTarget())
                    return
                }
                var referer = this@DialogUrlLink.referer
                if (imageFailed) {
                    val isApi = MainConst.isApi28
                    referer = null
                }
                val glideRequest = (glide.downloadOnly()).load(
                    UrlHeaders.glideUrlFor(
                        appContext,
                        this@DialogUrlLink.imageUrl,
                        referer
                    )
                )
                glideRequest.into(FileTarget())
            }
        }

        override fun run() {
            val dialogUrlLink = this@DialogUrlLink
            val webViewActivity = dialogUrlLink.hostActivity ?: return
            if (dialogUrlLink.glide == null) {
                dialogUrlLink.glide = GlideApp.with(webViewActivity)
            }
            val handler = dialogUrlLink.mainHandler ?: return
            handler.post(LoadImageFileStep())
        }
    }

    internal inner class LoadImageAgainTask : Runnable {

        private fun loadImageAgainStep() {
            val dialogUrlLink = this@DialogUrlLink
            val glide = dialogUrlLink.glide
            val imageTarget = dialogUrlLink.imageTarget
            if (glide == null || imageTarget == null || dialogUrlLink.imageUrl.isNullOrEmpty()) {
                return
            }
            if (!URLUtil.isNetworkUrl(dialogUrlLink.imageUrl)) {
                ((glide.`as`(PictureDrawable::class.java)).load(
                    dialogUrlLink.imageUrl
                )).into(imageTarget)
                return
            }
            var referer = dialogUrlLink.referer
            if (dialogUrlLink.imageFailed) {
                val isApi = MainConst.isApi28
                referer = null
            }
            ((glide.`as`(PictureDrawable::class.java)).load(
                UrlHeaders.glideUrlFor(
                    dialogUrlLink.appContext,
                    dialogUrlLink.imageUrl,
                    referer
                )
            )).into(imageTarget)
        }

        override fun run() {
            val dialogUrlLink = this@DialogUrlLink
            val webViewActivity = dialogUrlLink.hostActivity ?: return
            if (dialogUrlLink.glide == null) {
                dialogUrlLink.glide = GlideApp.with(webViewActivity)
            }
            val handler = dialogUrlLink.mainHandler ?: return
            handler.post { loadImageAgainStep() }
        }
    }

    internal inner class SetLoadingStep : MyGlideTarget<PictureDrawable>() {
        override fun onResourceReady(resource: PictureDrawable, transition: Transition<in PictureDrawable>?) {
            val pictureDrawable = resource as PictureDrawable?
            val dialogUrlLink = this@DialogUrlLink
            if (dialogUrlLink.linkBox != null) {
                val imageUrl = dialogUrlLink.imageUrl
                dialogUrlLink.shareJob?.cancel()
                val handler = dialogUrlLink.mainHandler ?: return
                handler.post(
                    shareStep(
                        dialogUrlLink,
                        imageUrl,
                        null,
                        null,
                        pictureDrawable
                    )
                )
            }
        }

        override fun onLoadFailed(errorDrawable: Drawable?) {
            val dialogUrlLink = this@DialogUrlLink
            val linkBox = dialogUrlLink.linkBox ?: return
            linkBox.setLoading(false)
            showToast(dialogUrlLink.appContext, AppR.string.image_fail)
        }
    }

    private fun shareStep(outer: DialogUrlLink, shareText: String?, file: File?, bitmap: Bitmap?, picture: PictureDrawable?): Runnable {
        return Runnable {
            val dialogUrlLink = outer
            if (dialogUrlLink.appContext == null) {
                return@Runnable
            }
            dialogUrlLink.shareJob?.cancel()
            dialogUrlLink.shareJob = taskScope.launch {
                val cachePath = try {
                    offMain(appContext, "DialogUrlLink.share") { cacheImage(shareText, file, bitmap, picture) }
                } finally {
                    linkBox?.setLoading(false)
                }
                shareCached(cachePath)
            }
        }
    }

    internal inner class PopupDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val unusedZero: Int = Y0
            val dialogSetPopup = popupDialog ?: return
            dialogSetPopup.dismiss()
            popupDialog = null
        }
    }

    private fun buildItemsClick(): View.OnClickListener {
        return View.OnClickListener { view ->
            val unusedZero: Int = Y0
            val dialogSetPopup: DialogSetPopup? = if (hostActivity == null) null else this.popupDialog
            if (hostActivity == null || dialogSetPopup != null) {
                return@OnClickListener
            }
            var imageMode = 1
            if (if (!hasLink || !hasImage) !hasImage else !showImage) {
                imageMode = 0
            }
            val webViewActivity = hostActivity
            val imageModeApply: ImageModeApply =
                ImageModeApply(imageMode)
            val popupDialog = DialogSetPopup(webViewActivity)
            popupDialog.hostActivity = webViewActivity
            popupDialog.appContext = popupDialog.context
            popupDialog.applyListener = imageModeApply
            popupDialog.imageMode = imageMode != 0
            if (imageMode == 0) {
                popupDialog.usedMask = ZoneSettings.useLink.value
                popupDialog.itemOrder = ZoneSettings.linkOrder.value
            } else {
                popupDialog.usedMask = ZoneSettings.useImg.value
                popupDialog.itemOrder = ZoneSettings.imgOrder.value
            }
            popupDialog.dragItems = popupDialog.buildItems(false)
            popupDialog.start()
            this.popupDialog = popupDialog
            popupDialog.setOnDismissListener(PopupDialogDismiss())
        }
    }

    /**
     * Copies the image ([picture] / [bitmap] as PNG, else [file]) into the cache under a name guessed from [url]; its
     * path, or null when it could not be saved. For Google Lens it also reads the Lens activity names.
     */
    private fun cacheImage(url: String?, file: File?, bitmap: Bitmap?, picture: PictureDrawable?): String? {
        if (url.isNullOrEmpty()) return null
        val context = appContext ?: return null
        var fileName = guessDownloadName(url, null, null, true)
        val image = if (picture != null) drawableToBitmap(0, picture) else bitmap
        val cachePath: String?
        val saved: Boolean
        if (ImageUtil.isBitmapOk(image)) {
            if (fileName?.let { Compress.isImageName(it, true, true) } != true) {
                fileName = guessDownloadName(url, null, if (image.hasAlpha()) "image/png" else "image/jpg", true)
            }
            cachePath = FileNames.cacheFilePath(context, fileName)
            saved = ImageUtil.saveBitmapPng(context, image, cachePath)
        } else {
            if (file == null || file.length() <= 0) return null
            val path = file.path
            if (fileName?.let { Compress.isImageName(it, true, true) } != true) {
                fileName = guessDownloadName(url, null, "image/" + imageTypeOf(path), true)
            }
            cachePath = FileNames.cacheFilePath(context, fileName)
            saved = FileNames.copyFile(path, cachePath)
        }
        if (!saved) return null
        if (lensPending) {
            lensJsPage = googleLensJs(0)
            lensJsImage = googleLensJs(1)
        }
        return cachePath
    }

    /** Sends the cached image to Google Lens (or the listener's Lens action) or the share sheet, then closes. */
    private fun shareCached(cachePath: String?) {
        if (cachePath == null) {
            showToast(appContext, AppR.string.image_fail)
            return
        }
        val webViewActivity = hostActivity
        if (lensPending) {
            val page = lensJsPage
            val image = lensJsImage
            var sent = false
            if (webViewActivity != null && !page.isNullOrEmpty() && !image.isNullOrEmpty()) {
                try {
                    val intent = Intent(Intent.ACTION_SEND)
                    intent.component = ComponentName(page, image)
                    intent.type = "image/*"
                    intent.putExtra(Intent.EXTRA_STREAM, fileProviderUri(webViewActivity, cachePath))
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    webViewActivity.startActivity(intent)
                    sent = true
                } catch (e: Exception) {
                    AppLog.skipped("DialogUrlLink.shareCached", e)
                }
            }
            if (!sent) linkListener?.runAction(imageUrl, 6, 0, extraUrl, linkFlag, null)
        } else {
            shareFile(4, webViewActivity, cachePath, null, null)
        }
        dismiss()
    }

    interface UrlLinkListener {
        fun onAction(action: Int, url: String?, label: String?)

        fun barHeight(): Int

        fun runAction(url: String?, action: Int, type: Int, referer: String?, isImage: Boolean, title: String?)

        fun linkUrl(): String?
    }

    fun loadImageData(openAfterLoad: Boolean) {
        if (imageUrl.isNullOrEmpty()) {
            return
        }
        this.openAfterLoad = openAfterLoad
        val linkFlag = this.linkFlag
        if (linkFlag) {
            this.dataState = 2
        }
        val dataState = this.dataState
        if (dataState == 0) {
            this.dataState = 1
            val dialogLink: LinkBox? = if (openAfterLoad) this.linkBox else null
            if (openAfterLoad && dialogLink != null) {
                dialogLink.setLoading(true)
            }
            runInBackground(RunActionTask())
            return
        }
        if (openAfterLoad) {
            if (dataState == 1) {
                this.linkBox?.let { linkBox ->
                    linkBox.setLoading(true)
                    return
                }
                return
            }
            if (dataState == 2) {
                this.openAfterLoad = false
                if (this.linkBox == null) return
                val urlLinkListener = linkListener ?: return
                urlLinkListener.runAction(imageUrl, 4, 0, extraUrl, linkFlag, mimeType)
            }
        }
    }

    fun buildItems(articleA: Boolean): ArrayList<MainLinkItem?> {
        var index = 0
        val zoneIcons = ImageUtil.zoneIconList(if (articleA) 1 else 0, false)
        val mainLinkItems: ArrayList<MainLinkItem?> = ArrayList<MainLinkItem?>()
        if (!articleA) {
            while (index < 12) {
                val valueIndex = zoneIcons[index]
                val useLink = ZoneSettings.useLink.value
                val intValue: Int = DialogSetPopup.popupValues[valueIndex]
                if ((useLink and intValue) == intValue) {
                    if (SyncSettings.secretMode.value && valueIndex == 6) {
                        mainLinkItems.add(
                            MainLinkItem(
                                valueIndex,
                                if (AppState.darkUi) AppR.drawable.outline_mood_dark_24 else AppR.drawable.outline_mood_black_24,
                                AppR.string.normal_tab
                            )
                        )
                    } else {
                        mainLinkItems.add(
                            MainLinkItem(
                                valueIndex,
                                if (AppState.darkUi) MainConst.linkMenuIconsDark[valueIndex] else MainConst.linkMenuIconsBlack[valueIndex],
                                MainConst.linkMenuNames[valueIndex]
                            )
                        )
                    }
                }
                index++
            }
            // a fixed row after the configurable ones (their order setting keeps its 12 places)
            if (URLUtil.isNetworkUrl(linkUrl)) {
                mainLinkItems.add(
                    MainLinkItem(
                        READ_LATER_ITEM,
                        if (AppState.darkUi) AppR.drawable.outline_read_later_dark_24 else AppR.drawable.outline_read_later_black_24,
                        AppR.string.read_later
                    )
                )
                mainLinkItems.add(
                    MainLinkItem(
                        SPLIT_ITEM,
                        if (AppState.darkUi) AppR.drawable.outline_split_screen_dark_24 else AppR.drawable.outline_split_screen_black_24,
                        AppR.string.split_open_link
                    )
                )
            }
            return mainLinkItems
        }
        while (index < 12) {
            val itemId = zoneIcons[index]
            val useImg = ZoneSettings.useImg.value
            val label: Int = DialogSetPopup.popupLabels[itemId]
            if ((useImg and label) == label) {
                val iconRes = if (AppState.darkUi) MainConst.imageMenuIconsDark[itemId] else MainConst.imageMenuIconsBlack[itemId]
                if (itemId != 4 || (!linkFlag && linkListener?.linkUrl().isNullOrEmpty())) {
                    mainLinkItems.add(MainLinkItem(itemId, iconRes, MainConst.imageMenuNames[itemId]))
                } else {
                    val videoLabelText = videoLabel(itemId)
                    val mainLinkItem = MainLinkItem()
                    mainLinkItem.itemId = itemId
                    mainLinkItem.iconRes = iconRes
                    mainLinkItem.label = videoLabelText
                    mainLinkItems.add(mainLinkItem)
                }
            }
            index++
        }
        return mainLinkItems
    }

    fun videoLabel(itemId: Int): String? {
        val appContext = appContext ?: return null
        videoLabelSet = true
        val sb = StringBuilder()
        sb.append(appContext.getString(MainConst.imageMenuNames[itemId])).append(" (")
        sb.append(appContext.getString(AppR.string.video))
        sb.append(")")
        return sb.toString()
    }

    fun onItemClick(which: Int, view: View?, image: Boolean) {
        val urlLinkListener = linkListener
        if (urlLinkListener == null) return
        val dialogLink = linkBox ?: return
        if (dialogLink.isLoading) {
            return
        }
        if (!image && which == READ_LATER_ITEM) {
            val url = linkUrl
            val context = appContext
            if (url != null && context != null) {
                // the address is kept at once, the article's text is fetched in the background
                ch.opumlabs.opumbrowser.readlater.ReadLaterFetch.save(context, url, null)
                showToast(context, AppR.string.read_later_saved)
            }
            dismiss()
            return
        }
        if (!image) {
            urlLinkListener.onAction(which, linkUrl, extraUrl)
            return
        }
        if (which == 4) {
            if (linkFlag || urlLinkListener.linkUrl().isNullOrEmpty()) {
                loadImageData(true)
                return
            } else {
                showPopup(view, which)
                return
            }
        }
        if (which != 6) {
            if (which == 9) {
                searchImage()
                return
            } else if (which != 10) {
                urlLinkListener.runAction(imageUrl, which, 0, extraUrl, linkFlag, null)
                return
            }
        }
        showPopup(view, which)
    }

    fun loadImage() {
        val imageView = this.imageView ?: return
        imageView.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_image_black_24)
        if (imageUrl.isNullOrEmpty()) {
            return
        }
        if (!isSvgName(guessDownloadName(imageUrl, null, null, true))) {
            runInBackground(AnyListenerTask())
        } else {
            if (this.imageView == null || imageUrl.isNullOrEmpty()) {
                return
            }
            runInBackground(LoadLinkImageTask())
        }
    }

    fun applyImage(bitmap: Bitmap?) {
        if (imageView == null) {
            return
        }
        if (ImageUtil.isBitmapOk(bitmap)) {
            imageView?.setImageBitmap(bitmap)
        } else {
            imageView?.showIcon(
                MainConst.ICON_LIGHT,
                if (AppState.darkUi) AppR.drawable.outline_newspaper_dark_24 else AppR.drawable.outline_newspaper_black_24
            )
        }
    }

    fun applyIcon(bitmap: Bitmap?) {
        if (this.iconView == null) {
            return
        }
        val bitmapOk = ImageUtil.isBitmapOk(bitmap)
        val iconView = this.iconView
        if (bitmapOk) {
            iconView?.setIconSmall(true)
            this.iconView?.setImageBitmap(bitmap)
        } else {
            iconView?.setIconSmall(false)
            this.iconView?.showLetterIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24, linkHost, null)
        }
    }

    fun searchImage() {
        if (imageUrl.isNullOrEmpty()) {
            return
        }
        linkBox?.setLoading(true)
        if (isSvgName(guessDownloadName(imageUrl, null, null, true))) {
            runInBackground(LoadImageAgainTask())
        } else {
            runInBackground(LoadImageFileTask())
        }
    }

    override fun dismiss() {
        appContext?.let { context ->
            val showImage = this.showImage
            if (ZoneSettings.linkImage.value != showImage) {
                ZoneSettings.edit(context) { set(ZoneSettings.linkImage, showImage) }
            }
        }
        popupDialog?.dismiss()
        popupDialog = null
        shareJob?.cancel()
        listLoader?.release()
        listLoader = null
        glide?.let { glideRequests ->
            imageView?.let { glideRequests.clear(it) }
            glide = null
        }
        linkBox = null
        iconView?.release()
        iconView = null
        imageView?.release()
        imageView = null
        hostActivity = null
        appContext = null
        linkUrl = null
        linkTitle = null
        linkHost = null
        imageUrl = null
        imageTitle = null
        iconUrl = null
        extraUrl = null
        referer = null
        linkListener = null
        super.dismiss()
    }

    companion object {
        const val Y0: Int = 0
        /** The link row "Read later" (after the 12 configurable rows, which use 0–11). */
        const val READ_LATER_ITEM: Int = 100
        /** The link row "Open in split screen" (the link opens in the other half; a split is made when there is none). */
        const val SPLIT_ITEM: Int = 101
    }
}

/** One link or image row of [DialogUrlLink] (was nested in `view/MyLinkView`). */
class MainLinkItem {
    constructor() : super()

    var itemId: Int = 0
    var iconRes: Int = 0
    var textRes: Int = 0
    var label: String? = null

    constructor(itemId: Int, iconRes: Int, textRes: Int) {
        this.itemId = itemId
        this.iconRes = iconRes
        this.textRes = textRes
    }
}
