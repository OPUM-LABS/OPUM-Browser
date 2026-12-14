package ch.opumlabs.opumbrowser.ui.browser

import android.content.Context
import android.view.MotionEvent
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.web.AreaMark
import ch.opumlabs.opumbrowser.web.AreaPicker

private const val MAX_WIDTH_DP = 720

/**
 * The bar of the [AreaPicker] at the bottom of the page: what to do, smaller / larger, the similar parts, details and the
 * main button. Dragging it moves it up or down ([onDrag], px), should it cover the part.
 */
class AreaBar(context: Context, private val picker: AreaPicker) : ComposeOverlay(context) {
    /** True while a finger is on it (the page's gestures wait). */
    var touched = false
    var onDrag: (Float) -> Unit = {}
    private var dark by mutableStateOf(AppState.darkUi)

    init {
        setOnClickListener { }
        setPage({ dark }) { Bar() }
    }

    fun applyDark() {
        dark = AppState.darkUi
    }

    /** No wider than it needs on a tablet, and the page beside it can still be touched. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val most = (MAX_WIDTH_DP * resources.displayMetrics.density).toInt()
        val width = minOf(MeasureSpec.getSize(widthMeasureSpec), most)
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightMeasureSpec)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> touched = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touched = false
        }
        return super.dispatchTouchEvent(ev)
    }

    @Composable
    private fun Bar() {
        val mark = picker.mark
        Surface(
            Modifier.fillMaxWidth().padding(8.dp).pointerInput(Unit) { detectVerticalDragGestures { _, dy -> onDrag(dy) } },
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp,
        ) {
            BoxWithConstraints(Modifier.padding(start = 16.dp, end = 8.dp, top = if (mark != null) 4.dp else 8.dp)) {
                if (mark != null && maxWidth >= 600.dp) {
                    // wide and often low (landscape): one line, the page needs the height
                    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Tools(mark, Modifier.weight(1f)) { Similar(mark) }
                        Undo()
                        Main(Modifier.padding(horizontal = 8.dp))
                        Close()
                    }
                } else Column(Modifier.padding(bottom = if (mark != null) 12.dp else 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            message(), style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Undo()
                        Close()
                    }
                    if (mark != null) {
                        Tools(mark, Modifier.fillMaxWidth().padding(end = 8.dp)) {}
                        Row(Modifier.fillMaxWidth().padding(end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Similar(mark, Modifier.weight(1f, fill = false).padding(end = 8.dp))
                            Main(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Undo() {
        if (picker.canUndo) TextButton(onClick = { picker.undo() }) { Text(stringResource(R.string.undo_action)) }
    }

    @Composable
    private fun Close() {
        IconButton(onClick = { picker.close() }) { Icon(painterResource(R.drawable.outline_close_black_24), stringResource(R.string.close)) }
    }

    @Composable
    private fun Tools(mark: AreaMark, modifier: Modifier, more: @Composable () -> Unit) {
        FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picker.smaller() }, enabled = mark.smaller) {
                Icon(painterResource(R.drawable.outline_remove_black_24), null, Modifier.size(18.dp))
                Text(stringResource(R.string.area_smaller), Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = { picker.larger() }, enabled = mark.larger) {
                Icon(painterResource(R.drawable.outline_add_black_24), null, Modifier.size(18.dp))
                Text(stringResource(R.string.area_larger), Modifier.padding(start = 6.dp))
            }
            if (!picker.watching) TextButton(onClick = { picker.openDetails() }) { Text(stringResource(R.string.details)) }
            more()
        }
    }

    @Composable
    private fun Similar(mark: AreaMark, modifier: Modifier = Modifier) {
        if (picker.watching || mark.alike <= 1) return
        FilterChip(
            selected = mark.similar, onClick = { picker.similar(!mark.similar) },
            label = { Text(stringResource(R.string.area_similar, mark.alike)) },
            leadingIcon = if (!mark.similar) null else {
                { Icon(painterResource(R.drawable.outline_check_black_24), null, Modifier.size(18.dp)) }
            },
            modifier = modifier,
        )
    }

    @Composable
    private fun Main(modifier: Modifier) {
        Button(onClick = { picker.apply() }, modifier = modifier.widthIn(min = 96.dp)) {
            Text(stringResource(if (picker.watching) R.string.apply else R.string.area_hide))
        }
    }

    @Composable
    private fun message(): String = when {
        picker.mark != null -> stringResource(R.string.area_marked)
        picker.watching -> stringResource(R.string.area_tap_watch)
        !picker.canUndo -> stringResource(R.string.area_tap)
        picker.filterOff -> stringResource(R.string.area_hidden_once)
        else -> stringResource(R.string.area_hidden, stringResource(R.string.user_filter))
    }
}
