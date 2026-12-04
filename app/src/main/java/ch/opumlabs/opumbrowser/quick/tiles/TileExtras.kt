package ch.opumlabs.opumbrowser.quick.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// More start-page tiles (owner, 2026-12-03): to-do list, countdown, saved pages; the trackers tile's week bars.

// ---- to-do list ----

/** The open tasks (ticked off right on the tile), or "all done", or a hint to tap. */
@Composable
internal fun TodoTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val tasks = remember(tile.config) { Todo.parse(tile.cfg("items")) }
    Column {
        Label(stringResource(R.string.tile_todo), colors, TileType.TODO)
        Spacer(Modifier.height(6.dp))
        if (tasks.isEmpty()) {
            Small(stringResource(R.string.tile_todo_empty), colors)
            return@Column
        }
        val open = tasks.withIndex().filter { !it.value.done }
        if (open.isEmpty()) {
            Small(stringResource(R.string.tile_todo_all_done), colors)
            return@Column
        }
        ListLines(tile, open) { (at, task) ->
            Row(
                Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(6.dp))
                    .clickable { HomeTiles.setConfig(context, tile.id, tile.config + ("items" to Todo.format(Todo.toggle(tasks, at)))) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.outline_radio_button_unchecked_black_24), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(colors.soft))
                Spacer(Modifier.width(6.dp))
                Text(task.text, style = TextStyle(color = colors.text, fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** All tasks: tick off, delete, add; done ones can be removed together. */
@Composable
internal fun TodoSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var tasks by remember { mutableStateOf(Todo.parse(config["items"])) }
    var text by remember { mutableStateOf("") }
    fun set(list: List<Todo.Task>) {
        tasks = list
        onSave(config + ("items" to Todo.format(list)))
    }
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_todo),
        actions = if (tasks.any { it.done }) ({ TextButton(onClick = { set(Todo.removeDone(tasks)) }) { Text(stringResource(R.string.tile_todo_clear)) } }) else null,
    ) {
        val scheme = MaterialTheme.colorScheme
        tasks.forEachIndexed { at, task ->
            Row(
                Modifier.fillMaxWidth().clickable { set(Todo.toggle(tasks, at)) }.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painterResource(if (task.done) R.drawable.baseline_check_circle_black_24 else R.drawable.outline_radio_button_unchecked_black_24),
                    null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(if (task.done) scheme.primary else scheme.onSurfaceVariant),
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    task.text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyLarge,
                    color = if (task.done) scheme.onSurfaceVariant else scheme.onSurface,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                )
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { set(Todo.remove(tasks, at)) }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.outline_close_black_24), stringResource(R.string.delete), Modifier.size(20.dp), colorFilter = ColorFilter.tint(scheme.onSurfaceVariant))
                }
            }
        }
        fun addTyped() {
            if (text.isBlank()) return
            set(Todo.add(tasks, text))
            text = ""
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_todo_add)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addTyped() }),
            trailingIcon = {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = text.isNotBlank()) { addTyped() }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.outline_add_black_24), stringResource(R.string.add), colorFilter = ColorFilter.tint(scheme.primary.copy(alpha = if (text.isBlank()) 0.38f else 1f)))
                }
            },
        )
    }
}

// ---- countdown ----

/** "In 12 days" (or "Today") to the tile's date, its name above. */
@Composable
internal fun CountdownTile(tile: HomeTile, colors: TileColors) {
    val date = tile.cfg("date")?.let { try { LocalDate.parse(it) } catch (_: Exception) { null } }
    // a new day changes the count
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            today = LocalDate.now()
        }
    }
    Column {
        Label(tile.cfg("title") ?: stringResource(R.string.tile_countdown), colors, TileType.COUNTDOWN)
        Spacer(Modifier.height(4.dp))
        if (date == null) {
            Small(stringResource(R.string.tile_countdown_choose), colors)
            return@Column
        }
        Big(countdownText(date, today) ?: stringResource(R.string.tile_countdown_today), colors, 22.sp)
        Small(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), colors)
    }
}

/** "In 21 days", "Tomorrow", "3 days ago" in the phone's language (with its plurals); null on the day itself. */
internal fun countdownText(date: LocalDate, today: LocalDate): String? {
    val days = date.toEpochDay() - today.toEpochDay()
    if (days == 0L) return null
    val format = android.icu.text.RelativeDateTimeFormatter.getInstance()
    val text = when (days) {
        1L -> format.format(android.icu.text.RelativeDateTimeFormatter.Direction.NEXT, android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit.DAY)
        -1L -> format.format(android.icu.text.RelativeDateTimeFormatter.Direction.LAST, android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit.DAY)
        else -> format.format(
            Math.abs(days).toDouble(),
            if (days > 0) android.icu.text.RelativeDateTimeFormatter.Direction.NEXT else android.icu.text.RelativeDateTimeFormatter.Direction.LAST,
            android.icu.text.RelativeDateTimeFormatter.RelativeUnit.DAYS,
        )
    }
    return text.replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }
}

/** The countdown's name and date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CountdownSheet(config: Map<String, String>, onDismiss: () -> Unit, onSave: (Map<String, String>) -> Unit) {
    var title by remember { mutableStateOf(config["title"].orEmpty()) }
    val start = config["date"]?.let { try { LocalDate.parse(it) } catch (_: Exception) { null } }
    val picker = rememberDatePickerState(initialSelectedDateMillis = start?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
    OpumSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.tile_countdown),
        actions = {
            val millis = picker.selectedDateMillis
            TextButton(enabled = millis != null, onClick = {
                if (millis != null) {
                    val date = java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onSave(mapOf("title" to title.trim(), "date" to date.toString()))
                    close()
                }
            }) { Text(stringResource(R.string.ok)) }
        },
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            singleLine = true,
            label = { Text(stringResource(R.string.tile_countdown_what)) },
        )
        // in the sheet's own colour, not see-through: the year list is drawn over the days and needs a background
        // (owner, 2026-12-04)
        DatePicker(
            state = picker, title = null, headline = null, showModeToggle = false,
            colors = androidx.compose.material3.DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        )
    }
}

// ---- saved pages ----

/** The last pages saved for reading offline; a tap on one opens it in the downloads list. */
@Composable
internal fun SavedTile(tile: HomeTile, colors: TileColors) {
    val context = LocalContext.current
    val count = listCount(tile)
    var list by remember(count) { mutableStateOf<List<TileData.Download>?>(null) }
    LaunchedEffect(count) {
        while (true) {
            list = withContext(Dispatchers.IO) { TileData.latestDownloads(context, count, pages = true) }
            delay(30_000L)
        }
    }
    Column {
        Label(stringResource(R.string.tile_saved), colors, TileType.SAVED)
        Spacer(Modifier.height(6.dp))
        val pages = list ?: return@Column
        if (pages.isEmpty()) {
            Small(stringResource(R.string.tile_no_saved), colors)
            return@Column
        }
        ListLines(tile, pages) { page -> ListLine(TileData.pageTitle(page.name), colors, onClick = { openDownloads(context, page.id) }) }
    }
}

// ---- the week's bars (trackers tile) ----

/** One bar per day, today at the right. */
@Composable
internal fun WeekBars(values: List<Long>, color: Color, empty: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val most = values.max().coerceAtLeast(1L).toFloat()
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (values.size - 1)) / values.size
        values.forEachIndexed { i, v ->
            val h = if (v == 0L) 2.dp.toPx() else (size.height * v / most).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                if (v == 0L) empty else color,
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
        }
    }
}

// ---- read later ----

/** The next articles on the read-later list (unread, newest first) and how many are waiting; a tap on one opens it in the reader. */
@Composable
internal fun ReadLaterTile(tile: HomeTile, colors: TileColors, host: TileHost) {
    val context = LocalContext.current
    var unread by remember { mutableStateOf<List<ch.opumlabs.opumbrowser.readlater.ReadLaterItem>?>(null) }
    LaunchedEffect(ch.opumlabs.opumbrowser.readlater.ReadLater.version) {
        unread = withContext(Dispatchers.IO) { ch.opumlabs.opumbrowser.readlater.ReadLater.list(context).filter { !it.isRead } }
    }
    Column {
        val list = unread
        val title = stringResource(R.string.tile_read_later)
        Label(if (list.isNullOrEmpty()) title else "$title · ${list.size}", colors, TileType.READ_LATER)
        Spacer(Modifier.height(6.dp))
        if (list == null) return@Column
        if (list.isEmpty()) {
            Small(stringResource(R.string.tile_no_read_later), colors)
            return@Column
        }
        ListLines(tile, list.take(listCount(tile))) { item ->
            ListLine(item.title, colors, onClick = { if (!host.inert()) host.readLater(item.id) })
        }
    }
}

// ---- page changes ----

/** The watched pages that changed, new changes first, then the latest. */
internal fun pageWatchChanges(context: android.content.Context): List<ch.opumlabs.opumbrowser.watch.PageWatchItem> =
    ch.opumlabs.opumbrowser.watch.PageWatch.list(context).filter { it.changed > 0L }
        .sortedWith(compareByDescending<ch.opumlabs.opumbrowser.watch.PageWatchItem> { it.unseen }.thenByDescending { it.changed })

/** Opens a watched page and counts its change as seen. */
internal fun openWatched(context: android.content.Context, item: ch.opumlabs.opumbrowser.watch.PageWatchItem, host: TileHost) {
    val app = context.applicationContext
    ch.opumlabs.opumbrowser.main.Background.run(app) { ch.opumlabs.opumbrowser.watch.PageWatch.seen(app, item.id) }
    host.open(item.url)
}

/** The pages that changed (new ones in bold) and how many are new; a tap on one opens it. */
@Composable
internal fun PageWatchTile(tile: HomeTile, colors: TileColors, host: TileHost) {
    val context = LocalContext.current
    var changes by remember { mutableStateOf<List<ch.opumlabs.opumbrowser.watch.PageWatchItem>?>(null) }
    LaunchedEffect(ch.opumlabs.opumbrowser.watch.PageWatch.version) {
        changes = withContext(Dispatchers.IO) { pageWatchChanges(context) }
    }
    Column {
        val list = changes
        val title = stringResource(R.string.tile_page_watch)
        val fresh = list?.count { it.unseen } ?: 0
        Label(if (fresh == 0) title else "$title · ${stringResource(R.string.tile_page_watch_new, fresh)}", colors, TileType.PAGE_WATCH)
        Spacer(Modifier.height(6.dp))
        if (list == null) return@Column
        if (list.isEmpty()) {
            Small(stringResource(R.string.tile_no_page_watch), colors)
            return@Column
        }
        ListLines(tile, list.take(listCount(tile))) { item ->
            ListLine(if (item.unseen) "● ${item.title}" else item.title, colors, onClick = { if (!host.inert()) openWatched(context, item, host) })
        }
    }
}
