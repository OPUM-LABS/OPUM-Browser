package ch.opumlabs.opumbrowser.ui.browser

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.SiteFavicon
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.components.siteLetter
import ch.opumlabs.opumbrowser.web.TrailStop
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.jumpInTab
import ch.opumlabs.opumbrowser.web.tabTrail
import ch.opumlabs.opumbrowser.web.titlesFromHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "This tab's history" (action [MenuCatalog.TAB_TRAIL], by default also behind holding Back or Forward, 2026-12-25): the
 * pages this tab went through on one line, the newest on top, the page shown marked and those one went back from above it
 * a little paler. A tap goes straight there; holding a page opens it in a new tab or copies its address. "History" at
 * the bottom opens the whole history.
 */
class TabTrailSheet private constructor(
    private val wa: WebViewActivity,
    stops: List<TrailStop>,
    private val openHistory: () -> Unit,
) : ComposeBottomDialog(wa) {
    private val rows = stops.asReversed()
    private val now = rows.indexOfFirst { it.current }
    private val icons = mutableStateMapOf<String, Bitmap>()
    private val titles = mutableStateMapOf<String, String>()

    init {
        setSheet {
            SheetTitle(stringResource(R.string.tab_trail), stringResource(if (rows.size > 1) R.string.tab_trail_info else R.string.tab_trail_empty))
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { titlesFromHistory(wa, rows.filter { !it.isStart && it.title == null }.map { it.url }) }
                    .let { titles.putAll(it) }
                for (url in rows.filter { !it.isStart }.map { it.url }.distinct()) {
                    val icon = withContext(Dispatchers.IO) { ImageUtil.siteIcon(wa, url) }
                    if (icon != null && ImageUtil.isBitmapOk(icon)) icons[url] = icon
                }
            }
            val list = rememberLazyListState(initialFirstVisibleItemIndex = (now - 2).coerceAtLeast(0))
            var menuFor by remember { mutableIntStateOf(-1) }
            LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                itemsIndexed(rows) { i, stop ->
                    Box {
                        StopRow(stop, first = i == 0, last = i == rows.lastIndex, ahead = i < now, onHold = { menuFor = i }) {
                            dismiss()
                            wa.jumpInTab(stop)
                        }
                        if (!stop.isStart) {
                            BubbleMenu(expanded = menuFor == i, onDismiss = { menuFor = -1 }) {
                                BubbleMenuItem(stringResource(R.string.new_url), {
                                    menuFor = -1; dismiss(); wa.addTabPlain(null, stop.url, true, null)
                                }, icon = R.drawable.outline_add_box_black_24)
                                BubbleMenuItem(stringResource(R.string.copy_url), {
                                    menuFor = -1; MainUtil.copyTextToast(wa, R.string.copied_clipboard, "Copied URL", stop.url)
                                }, icon = R.drawable.outline_content_copy_black_24)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TextButton(onClick = { dismiss(); openHistory() }) { Text(stringResource(R.string.tab_trail_all)) }
            }
        }
        show()
    }

    /** One page; its icon sits on the line that joins the stops. */
    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun StopRow(stop: TrailStop, first: Boolean, last: Boolean, ahead: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
        val line = MaterialTheme.colorScheme.outlineVariant
        val mark = if (stop.current) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier
        Row(
            Modifier.fillMaxWidth().then(mark)
                .combinedClickable(
                    onLongClickLabel = stringResource(R.string.more_options), onLongClick = if (stop.isStart) null else onHold, onClick = onClick,
                )
                .semantics { selected = stop.current }
                .drawBehind {
                    val x = 44.dp.toPx().let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                    drawLine(line, Offset(x, if (first) size.height / 2 else 0f), Offset(x, if (last) size.height / 2 else size.height), 2.dp.toPx())
                }
                .heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StopIcon(stop)
            val name = if (stop.isStart) stringResource(R.string.start_page) else stop.title ?: titles[stop.url]
            Column(Modifier.weight(1f).padding(start = 16.dp).alpha(if (ahead) 0.65f else 1f)) {
                Text(
                    name ?: stop.url, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (stop.current) FontWeight.Bold else null,
                )
                if (!stop.isStart && name != null) {
                    Text(
                        // an address reads left to right in every language (its last "/" jumped to the front in Arabic)
                        stop.url, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        textAlign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (stop.current) Icon(Sym.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
        }
    }

    @Composable
    private fun StopIcon(stop: TrailStop) {
        val back = MaterialTheme.colorScheme.surfaceContainerHighest
        val icon = icons[stop.url]
        if (icon != null) {
            SiteFavicon(icon, Modifier.size(40.dp), back)
            return
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(back), contentAlignment = Alignment.Center) {
            val letter = if (stop.isStart) null else siteLetter(android.net.Uri.parse(stop.url).host ?: stop.title)
            if (letter != null) Text(letter, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            else Icon(
                painterResource(if (stop.isStart) R.drawable.outline_home_black_24 else R.drawable.outline_public_black_24), null,
                modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    companion object {
        /** Opens over the browser; [openHistory] shows the whole history. */
        fun show(wa: WebViewActivity, openHistory: () -> Unit) {
            val stops = wa.tabTrail()
            if (stops.isNotEmpty()) TabTrailSheet(wa, stops, openHistory)
        }
    }
}
