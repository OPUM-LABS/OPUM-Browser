package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.components.centredAtMost
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import ch.opumlabs.opumbrowser.ui.browser.SelectTick
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * What the shared "Image list" screen needs from its dialog ([WebGridDialog] and the gallery-site pickers). State is read
 * through Compose state inside the dialog, so reading these properties from the composition subscribes to changes.
 */
internal interface PictureHost {
    val adapter: WebGridAdapter
    /** Bumped whenever the model changes (selection, list, resolved addresses). */
    val version: Int
    val loaded: Boolean
    val barVisible: Boolean
    /** 0..1, or a negative value for an indeterminate bar. */
    val progress: Float
    val filtering: Boolean
    /** The one-line status above the buttons (gallery sites: "n / m" resolved), or null. */
    val statusText: String?
    val thumbs: SnapshotStateMap<Int, Bitmap>
    val failed: SnapshotStateMap<Int, Boolean>
    /** "Hide small pictures" is on; null = not offered here. */
    val hideSmall: Boolean? get() = null
    fun onHideSmall() {}
    /** Width and height of the picture at [url] in its file, when known. */
    fun sizeOf(url: String?): Pair<Int, Int>?
    fun requestThumb(position: Int)
    /** The file type shown on a tile ("JPG"), or "" when the address does not tell. */
    fun badge(url: String?): String
    fun onBack()
    fun onFilter()
    fun onRefresh()
    /** Select mode with nothing ticked yet. */
    fun onStartSelect()
    fun onSelectAll()
    fun onTileTap(position: Int)
    fun onTileLong(position: Int)
    fun onAction(which: Int)
    fun onStatusClick()
}

@Composable
internal fun PictureListScreen(host: PictureHost) {
    host.version
    val adapter = host.adapter
    val loaded = host.loaded
    val select = adapter.selectMode
    val total = adapter.itemCount()
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { host.onBack() }) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                Text(
                    if (select) TextFormat.countLabel(adapter.checkedCount, total) else stringResource(R.string.image_list),
                    style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1,
                )
                if (select) {
                    TextButton(onClick = { host.onSelectAll() }, enabled = loaded) { Text(stringResource(R.string.all)) }
                } else {
                    TextButton(onClick = { host.onStartSelect() }, enabled = loaded && total > 0) { Text(stringResource(R.string.tab_select)) }
                    IconButton(onClick = { host.onFilter() }) { Icon(painterResource(R.drawable.outline_filter_list_black_24), contentDescription = stringResource(R.string.a11y_filter)) }
                    IconButton(onClick = { host.onRefresh() }) { Icon(Sym.Refresh, contentDescription = stringResource(R.string.refresh)) }
                }
            }
            if (host.barVisible) {
                if (host.progress < 0f) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { host.progress }, modifier = Modifier.fillMaxWidth())
            }
            val small = host.hideSmall
            if (small != null) {
                FilterChip(
                    selected = small, onClick = { host.onHideSmall() }, enabled = loaded && !select,
                    label = { Text(stringResource(R.string.images_no_small)) },
                    leadingIcon = if (!small) null else {
                        { Icon(Sym.Check, null, Modifier.size(18.dp)) }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().background(colors.surfaceContainer)) {
                if (loaded && total == 0) {
                    Text(stringResource(R.string.no_image), modifier = Modifier.align(Alignment.Center), color = colors.onSurfaceVariant)
                }
                PictureGrid(host, total, select, loaded)
                if (host.filtering) {
                    Box(Modifier.fillMaxSize().background(colors.scrim.copy(alpha = 0.2f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                        Spinner()
                    }
                }
            }
            host.statusText?.let {
                Text(
                    it, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth().clickable { host.onStatusClick() }.padding(vertical = 12.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().centredAtMost(600.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                val count = if (select) adapter.checkedCount else total
                val enabled = loaded && count > 0
                Button(onClick = { host.onAction(0) }, enabled = enabled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.download) + if (enabled) " ($count)" else "", maxLines = 1)
                }
                OutlinedButton(onClick = { host.onAction(1) }, enabled = enabled) { Text(stringResource(R.string.zip), maxLines = 1) }
                OutlinedButton(onClick = { host.onAction(2) }, enabled = enabled) { Text(stringResource(R.string.album), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun PictureGrid(host: PictureHost, total: Int, select: Boolean, loaded: Boolean) {
    val density = LocalDensity.current
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val gap = MainApp.dp4.toFloat()
        var cols = 3
        var tile = (widthPx - gap * 4) / 3
        while (tile > MainApp.dp140) {
            cols++
            tile = (widthPx - gap * (cols + 1)) / cols
        }
        val tileDp = with(density) { tile.toDp() }
        val gapDp = with(density) { gap.toDp() }
        LazyVerticalGrid(
            state = gridState, columns = GridCells.Fixed(cols), modifier = Modifier.fillMaxSize(),
            userScrollEnabled = loaded,
            horizontalArrangement = Arrangement.spacedBy(gapDp), verticalArrangement = Arrangement.spacedBy(gapDp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(gapDp),
        ) {
            items(total) { position -> PictureTile(host, position, tileDp, select) }
            if (total > 20) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier.fillMaxWidth().height(64.dp).clickable { scope.launch { gridState.scrollToItem(0) } },
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(R.drawable.outline_list_footer_black_24), contentDescription = null) }
                }
            }
        }
    }
}

@Composable
private fun PictureTile(host: PictureHost, position: Int, size: Dp, select: Boolean) {
    host.version
    val adapter = host.adapter
    val colors = MaterialTheme.colorScheme
    val address = if (adapter.validIndex(position)) adapter.imageUrls?.get(position) else null
    // keyed on "missing" too: a refresh (showList) clears the thumbnails for the same items, which must load again
    val missing = host.thumbs[position] == null && host.failed[position] != true
    LaunchedEffect(position, address, missing) { if (missing) host.requestThumb(position) }
    val selected = select && adapter.checked?.getOrNull(position) == true
    val bitmap = host.thumbs[position]
    val badge = host.badge(address)
    val pixels = host.sizeOf(address)?.let { "${it.first} × ${it.second}" }.orEmpty()
    val name = listOf(stringResource(R.string.image) + " ${position + 1}", badge, pixels).filter { it.isNotEmpty() }.joinToString(", ")
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(if (selected) colors.primaryContainer else colors.surface)
            .combinedClickable(onClick = { host.onTileTap(position) }, onLongClick = { host.onTileLong(position) })
            .semantics { contentDescription = name; if (select) this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(if (selected) 12.dp else 4.dp))
        } else if (address.isNullOrEmpty() || host.failed[position] == true) {
            Icon(painterResource(R.drawable.outline_error_black_web_24), contentDescription = null, tint = colors.onSurfaceVariant)
        } else {
            Icon(painterResource(R.drawable.outline_image_black_web_24), contentDescription = null, tint = colors.onSurfaceVariant)
        }
        val label = listOf(badge, pixels).filter { it.isNotEmpty() }.joinToString("  ")
        if (label.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(6.dp), color = colors.surfaceContainerHighest.copy(alpha = 0.9f), contentColor = colors.onSurface,
                modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp),
            ) { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) }
        }
        if (select) SelectTick(selected, Modifier.align(Alignment.TopStart).padding(6.dp))
    }
}
