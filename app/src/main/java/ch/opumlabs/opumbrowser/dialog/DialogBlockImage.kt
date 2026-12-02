package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.async.isCurrent
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.view.View
import ch.opumlabs.opumbrowser.main.RequestCode

import ch.opumlabs.opumbrowser.view.anyListener
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import android.graphics.drawable.PictureDrawable
import android.webkit.URLUtil
import android.widget.ImageView
import android.widget.ImageView.ScaleType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R as AppR
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.request.RequestListener
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookBlock
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.TextFormat.trimTrailingSlash
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Block one image (image long-press > Block image): the image [imageUrlParam] (loaded with the page [url] as referer, retried
 * without it; SVG through `PictureDrawable`), switches "Block on this site" / "Block on this page" (saved at once in
 * the background in `DbBookBlock` and the ad blocker's image map), "Blocked images" (opens the list, [DialogListBook]),
 * the ad-blocker settings button and Refresh. On close [DialogAdsListener] hears what changed (as before). Compose now
 * (on [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogBlockImage(
    webViewActivity: WebViewActivity?,
    url: String?,
    imageUrlParam: String?,
    dialogAdsListener: DialogAdsListener?,
) : ComposeBottomDialog(webViewActivity) {
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    var adsListener: DialogAdsListener? = dialogAdsListener
    var pageUrl: String? = trimTrailingSlash(url)
    var pageHost: String? = UrlUtil.hostOfUrl(pageUrl, true)
    var imageUrl: String? = imageUrlParam
    var imageView: ImageView? = null
    var glideUrl: GlideUrl? = null
    var glideRequests: GlideRequests? = null
    /** Already retried without the referer. */
    var noReferer: Boolean = false
    private var blockJob: Job? = null
    private var listOpen = false
    /** Blocked on the site / on the page. */
    var siteBlocked: Boolean = false
    var pageBlocked: Boolean = false
    var adsBlockStart: Boolean = BrowserSettings.adsBlock.value
    /** Settings changed / filter result (set by `WebViewActivity` from the settings screen). */
    var listChanged: Boolean = false
    var settingsKept: Boolean = false
    var startBlocked: Boolean = false
    /** Refresh pressed. */
    var refreshPage: Boolean = false
    var webClean: WebClean? = MainApp.webClean(appContext, false)
    var imageListener: RequestListener<Any?>? = null
    var svgListener: RequestListener<Any?>? = null

    private var site by mutableStateOf(false)
    private var page by mutableStateOf(false)
    private var loaded by mutableStateOf(false)
    internal var working by mutableStateOf(false)

    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    /** Background work. */

    init {
        imageListener = object : RequestListener<Any?> {
            override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
                if (glideUrl != null && !noReferer && imageView != null) {
                    noReferer = true
                    ui.post { loadImage() }
                }
                return true
            }

            override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
                if (glideRequests != null) loaded = true
                return false
            }
        }
        svgListener = object : RequestListener<Any?> {
            override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
                if (glideUrl != null && !noReferer && imageView != null) {
                    noReferer = true
                    ui.post { loadSvg() }
                }
                return true
            }

            override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
                if (glideRequests == null) return false
                imageView?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                loaded = true
                return false
            }
        }
        webClean?.let { clean ->
            siteBlocked = clean.isUserBlockedSrc(pageHost, imageUrl)
            pageBlocked = clean.isUserBlockedUrl(pageUrl, imageUrl)
        }
        startBlocked = siteBlocked || pageBlocked
        site = siteBlocked
        page = pageBlocked
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).height(140.dp), contentAlignment = Alignment.CenterStart) {
                    AndroidView(
                        factory = { ctx ->
                            ImageView(ctx).also {
                                it.setScaleType(ScaleType.FIT_START)
                                imageView = it
                                ui.post { loadImage() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(140.dp).alpha(if (loaded) 1f else 0f),
                    )
                    if (!loaded) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                            Icon(painterResource(AppR.drawable.outline_image_black_24), contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                }
                IconButton(onClick = { openSettings() }) {
                    Icon(painterResource(AppR.drawable.outline_settings_black_20), contentDescription = null)
                }
            }
            SwitchRow(stringResource(AppR.string.item_block_site), site) { setBlock(1, it) }
            SwitchRow(stringResource(AppR.string.item_block_page), page) { setBlock(2, it) }
            ListItem(
                headlineContent = { Text(stringResource(AppR.string.blocked_image)) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable(enabled = !working) { openList() },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { refreshPage = true; dismiss() }) { Text(stringResource(AppR.string.refresh)) }
            }
        }
        show()
    }

    @Composable
    private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        ListItem(
            headlineContent = { Text(title) },
            trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = !working) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.clickable(enabled = !working) { onChange(!checked) },
        )
    }

    /** Switch 1 (site) or 2 (page) changed: saves at once. */
    private fun setBlock(mode: Int, newSiteBlocked: Boolean) {
        val path = if (mode == 1) {
            siteBlocked = newSiteBlocked
            site = newSiteBlocked
            pageHost
        } else {
            pageBlocked = newSiteBlocked
            page = newSiteBlocked
            pageUrl
        }
        val image = imageUrl
        blockJob?.cancel()
        setCanceledOnTouchOutside(false)
        working = true
        blockJob = taskScope.launch {
            try {
                offMain(appContext, "DialogBlockImage.setBlock") { storeBlock(path, image, newSiteBlocked) }
            } finally {
                if (isCurrent(blockJob) && appContext != null) {
                    setCanceledOnTouchOutside(true)
                    working = false
                }
            }
        }
    }

    /** The list now opens as a Compose screen, [listOpen] guards double opens. */
    private fun openList() {
        val host = hostActivity ?: return
        if (listOpen) return
        listOpen = true
        ch.opumlabs.opumbrowser.ui.lists.SavedSitesActivity.open(host, 23) {
            listOpen = false
            if (hostActivity != null) applyBlocked(false)
        }
    }

    private fun openSettings() {
        val act = hostActivity ?: return
        val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.settings.BlockedSettingsActivity::class.java)
        intent.putExtra("EXTRA_POPUP", true)
        intent.putExtra("EXTRA_NOTI", true)
        intent.putExtra("EXTRA_INDEX", 19)
        intent.putExtra("EXTRA_PATH", pageUrl)
        act.launchExternalForResult(intent, RequestCode.DIALOG_SETTINGS)
    }

    /** Re-reads the two block states (after the list or settings), [blocked] passes on to the open list. */
    fun applyBlocked(blocked: Boolean) {
        val clean = webClean
        val onSite = clean?.isUserBlockedSrc(pageHost, imageUrl) ?: false
        val onPage = clean?.isUserBlockedUrl(pageUrl, imageUrl) ?: false
        siteBlocked = onSite
        pageBlocked = onPage
        site = onSite
        page = onPage
    }

    /** Loads the image (SVG through [loadSvg]); the page is the referer until a failure. */
    fun loadImage() {
        if (imageView == null) return
        if (isSvgName(guessDownloadName(imageUrl, null, null, true))) {
            loadSvg()
            return
        }
        glideUrl = if (URLUtil.isNetworkUrl(imageUrl)) UrlHeaders.glideUrlFor(appContext, imageUrl, if (noReferer) null else pageUrl) else null
        runInBackground(Runnable {
            val act = hostActivity ?: return@Runnable
            if (glideRequests == null) glideRequests = GlideApp.with(act)
            ui.post {
                val requests = glideRequests ?: return@post
                val view = imageView ?: return@post
                val url = glideUrl
                val cache = DiskCacheStrategy.NONE
                if (url != null) {
                    (requests.load(url).diskCacheStrategy(cache)).anyListener(imageListener).into(view)
                } else {
                    (requests.load(imageUrl).diskCacheStrategy(cache)).anyListener(imageListener).into(view)
                }
            }
        })
    }

    fun loadSvg() {
        glideUrl = if (URLUtil.isNetworkUrl(imageUrl)) UrlHeaders.glideUrlFor(appContext, imageUrl, if (noReferer) null else pageUrl) else null
        runInBackground(Runnable {
            val act = hostActivity ?: return@Runnable
            if (glideRequests == null) glideRequests = GlideApp.with(act)
            ui.post {
                val requests = glideRequests ?: return@post
                val view = imageView ?: return@post
                val url = glideUrl
                if (url != null) {
                    ((requests.`as`(PictureDrawable::class.java)).load(url)).anyListener(svgListener).into(view)
                } else {
                    ((requests.`as`(PictureDrawable::class.java)).load(imageUrl)).anyListener(svgListener).into(view)
                }
            }
        })
    }

    override fun canCancelFromScrim(): Boolean = !working

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        blockJob?.cancel()
        adsListener?.let { listener ->
            val blocked = siteBlocked || pageBlocked
            val changed = startBlocked != blocked
            listener.onApply(changed, adsBlockStart != BrowserSettings.adsBlock.value, listChanged, !settingsKept, refreshPage, if (blocked && changed && !refreshPage) imageUrl else null)
            adsListener = null
        }
        val view = imageView
        if (view != null) glideRequests?.clear(view)
        glideRequests = null
        hostActivity = null
        appContext = null
        imageView = null
        super.dismiss()
    }

    /** Adds or removes the block of [image] on [path] (a host or a page) in the ad blocker and the database. */
    private fun storeBlock(path: String?, image: String?, isBlock: Boolean) {
        val clean = webClean
        val ctx = appContext
        if (isBlock) {
            clean?.addUserBlock(path, image)
            DbBookBlock.addPath(ctx, path, image)
            return
        }
        clean?.removeUserBlock(path, image)
        if (ctx == null || path.isNullOrEmpty() || image.isNullOrEmpty()) return
        DbUtil.deleteWhere(DbBookBlock.get(ctx).writableDatabase, "DbBookBlock_table", "_path=? AND _image=?", arrayOf<String?>(path, image))
    }

    companion object {
    }
}
