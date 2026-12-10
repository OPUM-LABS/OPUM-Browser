@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package ch.opumlabs.opumbrowser.ui.browser

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.web.pagePictureShape
import ch.opumlabs.opumbrowser.ui.state.AppState
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.web.TabSnapshot
import ch.opumlabs.opumbrowser.web.WebTabItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The tab overview's page pictures and site icons (2026-12-10: taken out of [ComposeTabOverview], which had grown past
 * 3,400 lines): the caches, the loads on a small background pool and the composables that show them on the cards
 * ([Thumb], [CardPicture], [Favicon]).
 */
internal class TabPictures(private val activity: WebViewActivity) {
    /**
     * Snapshots taken while the overview is open (the current tab is captured as the overview opens): they replace
     * what a card loaded. Everything else lives only as long as its card is composed (plus the memory cache), so
     * scrolling through many tabs does not keep every bitmap alive.
     */
    val fresh: SnapshotStateMap<Long, Bitmap> = mutableStateMapOf()

    // Loaded straight from the database on a small background pool. (They used to go through MainListLoader, which
    // drops every request whose view is not a tagged list row; the overview's Compose view has no tag, so no
    // snapshot or favicon was ever shown.) A card that scrolls away cancels its load.

    // saved pages and the start page get snapshots too (the start page's with a house over it, [StartMark], since
    // 2026-12-03; before, a plain house that looked like a placeholder); favicons only for web pages
    fun hasPicture(url: String?) = !url.isNullOrEmpty()

    private fun hasFavicon(url: String?) = !(url.isNullOrEmpty() || url.startsWith("file:///") || url.startsWith("/data/"))

    private fun snapshotKey(tab: WebTabItem, secret: Boolean) =
        TabSnapshot.memoryKey(tab.uid, ch.opumlabs.opumbrowser.glide.ImageCache.key(2, tab.tabUrl + tab.deskMode + secret))

    fun cachedSnapshot(tab: WebTabItem, secret: Boolean): Bitmap? =
        if (!hasPicture(tab.tabUrl)) null
        else ch.opumlabs.opumbrowser.glide.ImageCache.get(snapshotKey(tab, secret))?.takeIf { ImageUtil.isBitmapOk(it) }

    private suspend fun loadSnapshot(tab: WebTabItem, secret: Boolean): Bitmap? {
        if (!hasPicture(tab.tabUrl)) return null
        val key = snapshotKey(tab, secret)
        val context = activity.applicationContext
        return withContext(pictureLoads) {
            val row = ch.opumlabs.opumbrowser.db.book.DbTabThumb.thumbBytes(context, tab.uid)
            // a snapshot of the site the tab showed before is misleading: none instead
            val bitmap = if (row != null && TabSnapshot.sameSite(row.second, tab.tabUrl)) TabSnapshot.decode(row.first) else null
            if (ImageUtil.isBitmapOk(bitmap)) ch.opumlabs.opumbrowser.glide.ImageCache.put(key, bitmap)
            bitmap?.takeIf { ImageUtil.isBitmapOk(it) }
        }
    }

    fun cachedFavicon(tab: WebTabItem): Bitmap? =
        if (!hasFavicon(tab.tabUrl)) null else ImageUtil.cachedIcon(UrlUtil.shortHostOf(tab.tabUrl))?.takeIf { ImageUtil.isBitmapOk(it) }

    suspend fun loadFavicon(tab: WebTabItem): Bitmap? {
        val url = tab.tabUrl
        if (!hasFavicon(url)) return null
        val context = activity.applicationContext
        return withContext(pictureLoads) {
            val bitmap = try { ImageUtil.loadAlbumThumb(39, tab.uid, context, url) } catch (_: Exception) { null }
            if (ImageUtil.isBitmapOk(bitmap)) { ImageUtil.cacheIcon(UrlUtil.shortHostOf(url), bitmap); bitmap } else null
        }
    }

    /** A tab's favicon; without one a symbol (house for the start page, globe) in white, or in [fallbackTint] on a card's strip. */
    @Composable
    fun Favicon(tab: WebTabItem, token: View, fallbackTint: Color = Color.Unspecified) {
        var loadedIcon by remember(tab.uid, tab.tabUrl) { mutableStateOf(cachedFavicon(tab)) }
        LaunchedEffect(tab.uid, tab.tabUrl) { if (loadedIcon == null) loadedIcon = loadFavicon(tab) }
        val bitmap = loadedIcon
        val url = tab.tabUrl
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                ch.opumlabs.opumbrowser.ui.components.SiteFavicon(bitmap, Modifier.fillMaxSize(), Color.White.copy(alpha = 0.16f))
            } else {
                val res = when {
                    url.isNullOrEmpty() -> R.drawable.outline_public_white_24
                    START_URL == url -> R.drawable.outline_home_white_24
                    url.startsWith("file:///") || url.startsWith("/data/") -> R.drawable.outline_offline_pin_white_24
                    else -> R.drawable.outline_public_white_24
                }
                Image(
                    painterResource(res), contentDescription = null, modifier = Modifier.fillMaxSize(),
                    colorFilter = if (fallbackTint == Color.Unspecified) null else androidx.compose.ui.graphics.ColorFilter.tint(fallbackTint),
                )
            }
        }
    }

    /**
     * The shape (width / height) of a picture of the page as it is now (2026-11-28): the page down to the bottom bar.
     * Wider than tall on a tablet or a phone on its side; read again when the screen turns.
     */
    @Composable
    fun pageShape(): Float {
        val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
        return remember(window) {
            activity.pageTabs.pagePictureShape().takeIf { it > 0f }
                // the page not laid out yet: the window's shape
                ?: if (window.height > 0) window.width.toFloat() / window.height else 0f
        }
    }

    /**
     * A card's picture: the tab's, or for a split tab both halves' pictures as they sit on screen (side by side on a
     * wide screen, else one above the other), sized by the divider and parted by a thin line.
     */
    @Composable
    fun CardPicture(tab: WebTabItem, token: View, secret: Boolean, side: WebTabItem? = tab.splitTab) {
        if (side == null) { Thumb(tab, token, secret); return }
        val first = if (tab.splitHeadFirst) tab else side
        val second = if (tab.splitHeadFirst) side else tab
        val share = tab.splitRatio.coerceIn(0.12f, 0.88f)
        val line = MaterialTheme.colorScheme.outline
        if (pageShape() > 1f) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(share).fillMaxHeight()) { Thumb(first, token, secret) }
                Box(Modifier.width(2.dp).fillMaxHeight().background(line))
                Box(Modifier.weight(1f - share).fillMaxHeight()) { Thumb(second, token, secret) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(share).fillMaxWidth()) { Thumb(first, token, secret) }
                Box(Modifier.height(2.dp).fillMaxWidth().background(line))
                Box(Modifier.weight(1f - share).fillMaxWidth()) { Thumb(second, token, secret) }
            }
        }
    }

    @Composable
    fun Thumb(tab: WebTabItem, token: View, secret: Boolean) {
        var loaded by remember(tab.uid, tab.tabUrl, secret) { mutableStateOf(cachedSnapshot(tab, secret)) }
        LaunchedEffect(tab.uid, tab.tabUrl, secret) { if (loaded == null) loaded = loadSnapshot(tab, secret) }
        val bitmap = if (hasPicture(tab.tabUrl)) fresh[tab.uid] ?: loaded else null
        val dark = AppState.darkUi
        if (bitmap != null) {
            Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Color.White)) {
                // the page at its full width, as far down as the card reaches (never cut at the sides; 2026-11-27)
                Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
                if (tab.tabUrl == START_URL) StartMark(Modifier.align(Alignment.Center))
            }
            return
        }
        // no snapshot yet (the page has not been shown since the app started): the site's icon and name on its own colour
        val url = tab.tabUrl
        val host = hostOf(url)
        Column(
            Modifier.fillMaxSize().background(siteColor(host, dark)).padding(8.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            var icon by remember(tab.uid, tab.tabUrl) { mutableStateOf(cachedFavicon(tab)) }
            LaunchedEffect(tab.uid, tab.tabUrl) { if (icon == null) icon = loadFavicon(tab) }
            val bitmapIcon = icon
            if (bitmapIcon != null) {
                Image(
                    bitmapIcon.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color.White),
                )
            } else {
                val res = when {
                    START_URL == url -> R.drawable.outline_home_white_24
                    !url.isNullOrEmpty() && (url.startsWith("file:///") || url.startsWith("/data/")) -> R.drawable.outline_offline_pin_white_24
                    else -> R.drawable.outline_public_white_24
                }
                Icon(painterResource(res), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
            }
            if (host != null) {
                Text(
                    host, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    private companion object {
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val pictureLoads = Dispatchers.IO.limitedParallelism(2)
    }
}
