package ch.opumlabs.opumbrowser.quick.tiles

import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.quick.RssFeeds
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.OpumSheetScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The big view of a list tile (owner, 2026-12-03): three lines in a tile are a teaser, so a tap on the tile opens a sheet
// with the whole list. A tap on a line inside the small tile still opens that line; a long press is still the tile's menu.

/** Lines in the big view of "continue reading" and downloads. */
private const val DETAIL_COUNT = 20

/** The big view of [tile]: its whole list; a tap on a line opens it ([host]) and closes the sheet. */
@Composable
internal fun TileDetails(tile: HomeTile, host: TileHost, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val feed = tile.cfg("url")
    val title = when {
        tile.type == TileType.FEED && feed != null -> TileData.feedName(feed) ?: RssFeeds.titleOf(feed)
        tile.type == TileType.TRACKERS -> stringResource(R.string.tile_privacy)
        else -> stringResource(tile.type.title)
    }
    val subtitle = if (tile.type == TileType.ON_THIS_DAY) {
        DateUtils.formatDateTime(context, System.currentTimeMillis(), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR)
    } else null
    // the site of the feed, for the button that opens it
    val site = feed?.let { try { java.net.URI(it).let { u -> "${u.scheme}://${u.host}" } } catch (_: Exception) { null } }
    var resets by remember { mutableStateOf(0) }
    var resetting by remember { mutableStateOf(false) }
    OpumSheet(
        onDismiss = onDismiss,
        title = title,
        subtitle = subtitle,
        actions = when {
            tile.type == TileType.DOWNLOADS || tile.type == TileType.SAVED -> ({ TextButton(onClick = { close(); openDownloads(context) }) { Text(stringResource(R.string.tile_downloads)) } })
            tile.type == TileType.READ_LATER -> ({ TextButton(onClick = { close(); host.readLaterList() }) { Text(stringResource(R.string.read_later_list)) } })
            tile.type == TileType.PAGE_WATCH -> ({ TextButton(onClick = { close(); host.pageWatchList() }) { Text(stringResource(R.string.page_watch_list)) } })
            tile.type == TileType.TRACKERS -> ({
                TextButton(onClick = { resetting = true }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = {
                    close()
                    try {
                        context.startActivity(android.content.Intent(context, ch.opumlabs.opumbrowser.ui.settings.AdsSettingsActivity::class.java))
                    } catch (e: Exception) {
                        ch.opumlabs.opumbrowser.main.AppLog.skipped("TileDetails.filter", e)
                    }
                }) { Text(stringResource(R.string.clean_mode)) }
            })
            tile.type == TileType.FEED && site != null -> ({
                TextButton(onClick = { host.open(site); close() }) { Text(UrlUtil.shortHostOf(site) ?: site) }
            })
            else -> null
        },
    ) {
        when (tile.type) {
            TileType.TRACKERS -> WeekDetails(resets)
            TileType.RECENT -> RecentDetails(host)
            TileType.DOWNLOADS -> DownloadDetails(pages = false)
            TileType.SAVED -> DownloadDetails(pages = true)
            TileType.FEED -> if (feed != null) FeedDetails(feed, host)
            TileType.ON_THIS_DAY -> OnThisDayDetails(host)
            TileType.READ_LATER -> ReadLaterDetails(host)
            TileType.PAGE_WATCH -> PageWatchDetails(host)
            else -> Unit
        }
        Spacer(Modifier.padding(bottom = 8.dp))
    }
    if (resetting) {
        ch.opumlabs.opumbrowser.ui.components.ConfirmDialog(
            title = stringResource(R.string.blocked_reset), message = stringResource(R.string.blocked_reset_sum),
            onConfirm = { ch.opumlabs.opumbrowser.web.filter.PageStats.reset(context); resets++ }, onDismiss = { resetting = false },
        )
    }
}

@Composable
private fun OpumSheetScope.RecentDetails(host: TileHost) {
    val context = LocalContext.current
    var visits by remember { mutableStateOf<List<TileData.Visit>?>(null) }
    LaunchedEffect(Unit) { visits = withContext(Dispatchers.IO) { TileData.recentVisits(context, DETAIL_COUNT) } }
    val list = visits ?: return
    if (list.isEmpty()) return Empty(stringResource(R.string.tile_no_recent))
    for (visit in list) {
        val place = UrlUtil.shortHostOf(visit.url) ?: visit.url
        DetailLine(AnnotatedString(visit.title), listOfNotNull(place, ago(visit.time)).joinToString(" · "), icon = visit.icon, iconShown = true) {
            host.open(visit.url); close()
        }
    }
}

@Composable
private fun OpumSheetScope.DownloadDetails(pages: Boolean) {
    val context = LocalContext.current
    var downloads by remember { mutableStateOf<List<TileData.Download>?>(null) }
    LaunchedEffect(Unit) { downloads = withContext(Dispatchers.IO) { TileData.latestDownloads(context, DETAIL_COUNT, pages) } }
    val list = downloads ?: return
    if (list.isEmpty()) return Empty(stringResource(if (pages) R.string.tile_no_saved else R.string.tile_no_downloads))
    for (d in list) {
        val size = if (d.size > 0) android.text.format.Formatter.formatShortFileSize(context, d.size) else null
        DetailLine(AnnotatedString(if (pages) TileData.pageTitle(d.name) else d.name), listOfNotNull(size, ago(d.time)).joinToString(" · ")) {
            close(); openDownloads(context, d.id)
        }
    }
}

@Composable
private fun OpumSheetScope.ReadLaterDetails(host: TileHost) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<ch.opumlabs.opumbrowser.readlater.ReadLaterItem>?>(null) }
    LaunchedEffect(ch.opumlabs.opumbrowser.readlater.ReadLater.version) {
        items = withContext(Dispatchers.IO) { ch.opumlabs.opumbrowser.readlater.ReadLater.list(context).filter { !it.isRead }.take(DETAIL_COUNT) }
    }
    val list = items ?: return
    if (list.isEmpty()) return Empty(stringResource(R.string.tile_no_read_later))
    for (item in list) {
        val read = if (item.progress in 1..99) stringResource(R.string.read_later_progress, item.progress) else null
        DetailLine(AnnotatedString(item.title), listOfNotNull(item.site, read ?: ago(item.added)).joinToString(" · ")) {
            close(); host.readLater(item.id)
        }
    }
}

/** Every watched page with a change, new ones first: what changed and when; a tap opens the page. */
@Composable
private fun OpumSheetScope.PageWatchDetails(host: TileHost) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<ch.opumlabs.opumbrowser.watch.PageWatchItem>?>(null) }
    LaunchedEffect(ch.opumlabs.opumbrowser.watch.PageWatch.version) {
        items = withContext(Dispatchers.IO) { pageWatchChanges(context).take(DETAIL_COUNT) }
    }
    val list = items ?: return
    if (list.isEmpty()) return Empty(stringResource(R.string.tile_no_page_watch))
    for (item in list) {
        val what = item.summary?.takeIf { it.isNotEmpty() }?.replace('\n', ' ') ?: item.title
        val text = androidx.compose.ui.text.buildAnnotatedString {
            if (item.unseen) pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
            append(item.title)
            if (item.unseen) pop()
        }
        DetailLine(text, listOfNotNull(what.takeIf { it != item.title }, ago(item.changed)).joinToString(" · ")) {
            close(); openWatched(context, item, host)
        }
    }
}

@Composable
private fun OpumSheetScope.FeedDetails(feed: String, host: TileHost) {
    val context = LocalContext.current
    var headlines by remember(feed) { mutableStateOf(TileData.cachedHeadlines(feed)) }
    var failed by remember(feed) { mutableStateOf(false) }
    LaunchedEffect(feed) {
        val fresh = withContext(Dispatchers.IO) { TileData.headlines(context, feed) }
        if (fresh != null) headlines = fresh
        failed = fresh == null
    }
    val list = headlines
    if (list.isNullOrEmpty()) {
        if (failed) Empty(stringResource(R.string.tile_offline))
        return
    }
    for (h in list) {
        DetailLine(AnnotatedString(h.title), ago(h.time), maxLines = 3) { host.open(h.url); close() }
    }
}

@Composable
private fun OpumSheetScope.OnThisDayDetails(host: TileHost) {
    val context = LocalContext.current
    var events by remember { mutableStateOf(TileData.cachedOnThisDay()) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val fresh = withContext(Dispatchers.IO) { TileData.onThisDay(context) }
        if (fresh != null) events = fresh
        failed = fresh == null
    }
    val list = events
    if (list.isNullOrEmpty()) {
        if (failed) Empty(stringResource(R.string.tile_offline))
        return
    }
    // newest first, like Wikipedia's own page
    for (event in list.sortedByDescending { it.year }) {
        val text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(event.year.toString()) }
            append("  ")
            append(event.text)
        }
        val url = event.url
        DetailLine(text, null, maxLines = 6, enabled = url != null) { if (url != null) { host.open(url); close() } }
    }
}

/** The web filter's week: a bar per day with its number, then the totals. */
@Composable
private fun WeekDetails(resets: Int) {
    val context = LocalContext.current
    var days by remember { mutableStateOf<List<ch.opumlabs.opumbrowser.web.filter.WeekCounts.Day>?>(null) }
    var totals by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    // read again after a reset ([resets])
    LaunchedEffect(resets) {
        days = withContext(Dispatchers.IO) { ch.opumlabs.opumbrowser.web.filter.PageStats.lastDays(context, 7) }
        totals = withContext(Dispatchers.IO) { TileData.blocked(context) }
    }
    val list = days ?: return
    val scheme = MaterialTheme.colorScheme
    val format = remember { java.text.NumberFormat.getIntegerInstance() }
    val most = (list.maxOfOrNull { it.blocked } ?: 0L).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        for (day in list) {
            val today = day === list.last()
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(format.format(day.blocked), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                val share = day.blocked.toFloat() / most
                Box(
                    Modifier.width(22.dp).height(if (day.blocked == 0L) 3.dp else (120 * share).coerceAtLeast(4f).dp)
                        .clip(RoundedCornerShape(5.dp)).background(if (today) scheme.primary else scheme.primary.copy(alpha = 0.45f)),
                )
                Spacer(Modifier.height(6.dp))
                val name = java.time.LocalDate.ofEpochDay(day.day).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                Text(name, style = MaterialTheme.typography.labelMedium, color = if (today) scheme.primary else scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    WeekRow(stringResource(R.string.tile_week_blocked), format.format(list.sumOf { it.blocked }))
    WeekRow(stringResource(R.string.tile_countdown_today), format.format(list.last().blocked))
    WeekRow(stringResource(R.string.tile_week_cleaned), format.format(list.sumOf { it.cleaned }))
    totals?.let { WeekRow(ch.opumlabs.opumbrowser.web.filter.PageStats.totalLabel(context), format.format(it.second)) }
}

@Composable
private fun WeekRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** "5 minutes ago", "yesterday" …; null when the time is unknown. */
internal fun ago(time: Long): String? {
    if (time <= 0L) return null
    val now = System.currentTimeMillis()
    // under a minute DateUtils says "0 minutes ago"
    return DateUtils.getRelativeTimeSpanString(time.coerceAtMost(now - DateUtils.MINUTE_IN_MILLIS), now, DateUtils.MINUTE_IN_MILLIS).toString()
}

/** One line of a big view: [text] with a smaller [sub] line below, the site's [icon] before it when [iconShown]. */
@Composable
private fun DetailLine(
    text: AnnotatedString, sub: String?, icon: Bitmap? = null, iconShown: Boolean = false, maxLines: Int = 2,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconShown) {
            if (icon != null && !icon.isRecycled) {
                Image(icon.asImageBitmap(), null, Modifier.size(24.dp).clip(RoundedCornerShape(5.dp)), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(scheme.onSurfaceVariant.copy(alpha = 0.2f)))
            }
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrEmpty()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(
        text, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
