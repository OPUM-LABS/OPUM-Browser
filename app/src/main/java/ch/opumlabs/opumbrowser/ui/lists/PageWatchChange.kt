package ch.opumlabs.opumbrowser.ui.lists

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.drawText
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.quick.tiles.ago
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.watch.DiffLine
import ch.opumlabs.opumbrowser.watch.PageWatch
import ch.opumlabs.opumbrowser.watch.PageWatchItem
import ch.opumlabs.opumbrowser.watch.PageWatchText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * "What changed" (2026-12-04): the page's text before and after its last change, as one list with the removed lines
 * marked − and the added ones +, unchanged runs folded; a tracked number shows its chart above.
 */

/** Lines shown at most (a page that changed all over). */
private const val MAX_LINES = 400

/** The "What changed" sheet of [item]; [onOpen] opens the page. */
@Composable
internal fun PageWatchChangeSheet(context: Context, item: PageWatchItem, onOpen: () -> Unit, onDismiss: () -> Unit) {
    var lines by remember { mutableStateOf<List<DiffLine>?>(null) }
    var points by remember { mutableStateOf<List<Pair<Long, Double>>>(emptyList()) }
    LaunchedEffect(item.id) {
        withContext(Dispatchers.IO) {
            val state = PageWatch.state(context, item.id)
            val prev = state?.prev
            val now = state?.text
            lines = if (prev != null && now != null) PageWatchText.diff(prev, now).take(MAX_LINES) else emptyList()
            points = if (item.number) PageWatch.values(context, item.id) else emptyList()
        }
    }
    val subtitle = ago(item.changed)?.let { stringResource(R.string.page_watch_changed_at, it) }
    OpumSheet(onDismiss = onDismiss, title = item.title, subtitle = subtitle) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            if (points.size >= 2) {
                NumberChart(points, Modifier.fillMaxWidth().height(140.dp).padding(vertical = 8.dp))
                NumberFacts(points, item.target)
            } else if (points.size == 1) {
                NumberFacts(points, item.target)
            }
            val shown = lines
            when {
                shown == null -> {}
                shown.isEmpty() -> Text(
                    stringResource(if (item.changed > 0L) R.string.page_watch_no_before else R.string.page_watch_order),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
                else -> DiffList(shown, Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(vertical = 8.dp))
            }
        }
        DialogButtonRow {
            DialogButton(stringResource(R.string.page_watch_open), onClick = { close(); onOpen() })
        }
    }
}

@Composable
private fun DiffList(lines: List<DiffLine>, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    val addedBack = if (dark) Color(0x332E7D32) else Color(0x1F2E7D32)
    val removedBack = if (dark) Color(0x33C62828) else Color(0x1FC62828)
    val addedText = if (dark) Color(0xFF81C784) else Color(0xFF1B5E20)
    val removedText = if (dark) Color(0xFFE57373) else Color(0xFFB71C1C)
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (line in lines) {
            when (line.kind) {
                DiffLine.GAP -> Text(
                    stringResource(R.string.page_watch_same_lines, line.text.toIntOrNull() ?: 0),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                else -> {
                    val added = line.kind == DiffLine.ADDED
                    val removed = line.kind == DiffLine.REMOVED
                    val back = if (added) addedBack else if (removed) removedBack else Color.Transparent
                    val mark = if (added) "+" else if (removed) "−" else " "
                    val label = if (added) stringResource(R.string.page_watch_added) else if (removed) stringResource(R.string.page_watch_removed) else null
                    Row(
                        Modifier.fillMaxWidth().background(back, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 3.dp)
                            .then(if (label != null) Modifier.semantics { contentDescription = label + ": " + line.text } else Modifier),
                    ) {
                        Text(
                            mark, fontFamily = FontFamily.Monospace,
                            color = if (added) addedText else if (removed) removedText else scheme.onSurfaceVariant,
                            modifier = Modifier.width(16.dp),
                        )
                        Text(
                            line.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (added) addedText else if (removed) removedText else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Now, lowest and highest of the tracked number, and the target when there is one. */
@Composable
private fun NumberFacts(points: List<Pair<Long, Double>>, target: Double?) {
    val values = points.map { it.second }
    val parts = ArrayList<String>()
    parts.add(stringResource(R.string.page_watch_now, PageWatchText.formatNumber(values.last())))
    if (values.size >= 2) {
        parts.add(stringResource(R.string.page_watch_lowest, PageWatchText.formatNumber(values.min())))
        parts.add(stringResource(R.string.page_watch_highest, PageWatchText.formatNumber(values.max())))
    }
    if (target != null) parts.add(stringResource(R.string.page_watch_target_short, PageWatchText.formatNumber(target)))
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

/**
 * The tracked number over time: a line through its points (steps, as a price stays until it changes), the lowest and
 * highest written at the left. [compact]: a small line for the list, without words.
 */
@Composable
internal fun NumberChart(points: List<Pair<Long, Double>>, modifier: Modifier, compact: Boolean = false, stroke: Dp = 2.dp) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val values = points.map { it.second }
    val low = values.min()
    val high = values.max()
    val first = points.first().first
    val last = points.last().first
    val description = stringResource(R.string.page_watch_chart_desc, PageWatchText.formatNumber(low), PageWatchText.formatNumber(high))
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = label)
    val path = remember { Path() }
    Canvas(modifier.semantics { contentDescription = description }) {
        val left = if (compact) 0f else 44.dp.toPx()
        // room after the last point, so its value shows as a short line, not just a step at the edge
        val w = (size.width - left) * 0.88f
        val h = size.height
        val pad = if (compact) stroke.toPx() else 8.dp.toPx()
        val span = (high - low).takeIf { it > 0 } ?: 1.0
        val time = (last - first).takeIf { it > 0 } ?: 1L
        fun x(t: Long): Float = left + if (last == first) w / 2 else (t - first).toFloat() / time * w
        fun y(v: Double): Float = if (high == low) h / 2 else (pad + (1 - (v - low) / span) * (h - 2 * pad)).toFloat()
        if (!compact) {
            drawLine(grid, Offset(left, y(high)), Offset(size.width, y(high)), 1.dp.toPx())
            drawLine(grid, Offset(left, y(low)), Offset(size.width, y(low)), 1.dp.toPx())
            val top = textMeasurer.measure(PageWatchText.formatNumber(high), labelStyle)
            drawText(top, topLeft = Offset(0f, (y(high) - top.size.height / 2f).coerceAtLeast(0f)))
            if (high != low) {
                val bottom = textMeasurer.measure(PageWatchText.formatNumber(low), labelStyle)
                drawText(bottom, topLeft = Offset(0f, (y(low) - bottom.size.height / 2f).coerceAtMost(h - bottom.size.height)))
            }
        }
        path.rewind()
        points.forEachIndexed { index, (t, v) ->
            if (index == 0) {
                path.moveTo(x(t), y(v))
            } else {
                path.lineTo(x(t), y(points[index - 1].second))
                path.lineTo(x(t), y(v))
            }
        }
        // the last value runs on to the right edge (it is still the price now)
        path.lineTo(size.width, y(values.last()))
        drawPath(path, line, style = Stroke(width = stroke.toPx()))
        if (!compact) {
            for ((t, v) in points) drawCircle(line, radius = 3.dp.toPx(), center = Offset(x(t), y(v)))
        }
    }
}
