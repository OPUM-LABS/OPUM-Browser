package ch.opumlabs.opumbrowser.ui.viewer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A text ready to show: its [rows], the widest line in letters, and for HTML and XML its coloured pieces. */
class ShownText(val text: String, html: Boolean) {
    val rows: List<TextRow> = TextRows.split(text)
    val inks: List<Ink> = if (html) HtmlInk.of(text) else emptyList()
    val lines: Int = rows.lastOrNull()?.number ?: 0

    /** The longest row in widths of a "0" (East Asian letters count double), for scrolling sideways. */
    val widest: Int = rows.maxOfOrNull { row ->
        var width = 0
        for (i in row.start until row.end) width += if (text[i] == '\t') 4 else if (text[i].code >= 0x1100) 2 else 1
        width
    } ?: 0
}

/** Finding in a text: what is looked for, where it stands, and which place is the current one. */
class TextFinder {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var places by mutableStateOf(IntArray(0))
    var current by mutableIntStateOf(-1)

    /** The current place's first character, -1 without one. */
    val at: Int get() = places.getOrElse(current) { -1 }

    fun step(by: Int) {
        if (places.isNotEmpty()) current = Math.floorMod(current + by, places.size)
    }

    fun close() {
        open = false
        query = ""
        places = IntArray(0)
        current = -1
    }
}

/** Looks for what [finder] asks and moves the list to the current place. [from] = the first character on screen. */
@Composable
fun FindInText(finder: TextFinder, sheet: ShownText?, state: LazyListState, from: () -> Int) {
    LaunchedEffect(finder.query, sheet) {
        val query = finder.query
        if (sheet == null || query.isEmpty()) {
            finder.places = IntArray(0)
            finder.current = -1
            return@LaunchedEffect
        }
        delay(150)
        val start = from()
        val found = withContext(Dispatchers.Default) { TextRows.find(sheet.text, query) }
        finder.places = found
        finder.current = if (found.isEmpty()) -1 else found.indexOfFirst { it >= start }.coerceAtLeast(0)
    }
    LaunchedEffect(finder.at) {
        val at = finder.at
        if (at < 0 || sheet == null) return@LaunchedEffect
        val row = TextRows.rowAt(sheet.rows, at)
        val seen = state.layoutInfo.visibleItemsInfo
        val top = state.layoutInfo.viewportStartOffset + state.layoutInfo.beforeContentPadding
        val bottom = state.layoutInfo.viewportEndOffset - state.layoutInfo.afterContentPadding
        val there = seen.firstOrNull { it.index == row }
        if (there == null || there.offset < 0 || there.offset + there.size > bottom - top) state.scrollToItem(row, -(bottom - top) / 4)
    }
}

/**
 * The text itself: scrolls, two fingers change the size ([onZoom]), a long press selects. [wrap] breaks lines at the
 * screen's edge, else the text scrolls sideways; [numbers] shows line numbers. [spoken] is the piece read aloud now.
 * [onTap] gets the row that was tapped.
 */
@Composable
fun TextPane(
    sheet: ShownText,
    state: LazyListState,
    family: FontFamily,
    size: Float,
    wrap: Boolean,
    numbers: Boolean,
    finder: TextFinder,
    padding: PaddingValues,
    onZoom: (Float) -> Unit,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
    spoken: IntRange? = null,
) {
    val colors = MaterialTheme.colorScheme
    val style = TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = 1.4.em, color = colors.onSurface)
    val letter = with(LocalDensity.current) { rememberTextMeasurer().measure("0", style).size.width.toDp() }
    val gutter = if (numbers) letter * sheet.lines.toString().length + 12.dp else 0.dp
    val ink = InkColors(colors.primary, colors.tertiary, colors.secondary, colors.outline)
    val marks = MarkColors(colors.secondaryContainer, colors.onSecondaryContainer, colors.primary, colors.onPrimary, colors.primaryContainer)
    BoxWithConstraints(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) {
                        val zoom = event.calculateZoom()
                        if (zoom != 1f) onZoom(zoom)
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        val side = maxWidth
        SelectionContainer {
            Box(if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                LazyColumn(
                    state = state, contentPadding = padding,
                    modifier = if (wrap) Modifier.fillMaxSize() else Modifier.fillMaxHeight().width(maxOf(side, letter * (sheet.widest + 2) + gutter + 32.dp)),
                ) {
                    itemsIndexed(sheet.rows) { index, row ->
                        Row(Modifier.fillMaxWidth().tapped { onTap(index) }) {
                            if (numbers) {
                                DisableSelection {
                                    Text(
                                        if (row.first) row.number.toString() else "", Modifier.width(gutter).padding(end = 12.dp),
                                        style = style.copy(color = colors.outline, textAlign = TextAlign.End), maxLines = 1, softWrap = false,
                                    )
                                }
                            }
                            Text(
                                rowText(sheet, row, ink, marks, finder, spoken), Modifier.weight(1f), style = style, softWrap = wrap,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A short tap that nothing else used (a long press selects text, and a finger that moves scrolls). */
private fun Modifier.tapped(onTap: () -> Unit): Modifier = pointerInput(onTap) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var moved = false
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (event.changes.size > 1 || change.isConsumed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
            if (!change.pressed) {
                if (!moved && change.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis) onTap()
                break
            }
        }
    }
}

private class InkColors(val tag: Color, val name: Color, val value: Color, val comment: Color)
private class MarkColors(val place: Color, val onPlace: Color, val current: Color, val onCurrent: Color, val spoken: Color)

private fun rowText(sheet: ShownText, row: TextRow, ink: InkColors, marks: MarkColors, finder: TextFinder, spoken: IntRange?): AnnotatedString {
    if (row.end == row.start) return AnnotatedString(" ")
    val places = finder.places
    val length = finder.query.length
    val inks = if (sheet.inks.isEmpty()) emptyList() else HtmlInk.inside(sheet.inks, row.start, row.end)
    val plain = sheet.text.substring(row.start, row.end)
    val speaks = spoken != null && spoken.first < row.end && spoken.last >= row.start
    if (inks.isEmpty() && places.isEmpty() && !speaks) return AnnotatedString(plain)
    return buildAnnotatedString {
        append(plain)
        fun mark(style: SpanStyle, from: Int, to: Int) {
            val start = (from - row.start).coerceAtLeast(0)
            val end = (to - row.start).coerceAtMost(plain.length)
            if (start < end) addStyle(style, start, end)
        }
        for (piece in inks) {
            mark(
                SpanStyle(
                    when (piece.kind) {
                        InkKind.TAG -> ink.tag
                        InkKind.NAME -> ink.name
                        InkKind.VALUE -> ink.value
                        InkKind.COMMENT -> ink.comment
                    },
                ),
                piece.start, piece.end,
            )
        }
        if (spoken != null && speaks) mark(SpanStyle(background = marks.spoken), spoken.first, spoken.last + 1)
        if (places.isNotEmpty()) {
            var at = places.binarySearch(row.start - length + 1).let { if (it < 0) -it - 1 else it }
            while (at < places.size && places[at] < row.end) {
                val now = at == finder.current
                mark(SpanStyle(color = if (now) marks.onCurrent else marks.onPlace, background = if (now) marks.current else marks.place), places[at], places[at] + length)
                at++
            }
        }
    }
}

/** The find row in place of a top bar: the field, "3 / 17", back, forward, close. */
@Composable
fun FindBar(finder: TextFinder, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { finder.close() }) { Icon(Sym.ArrowBack, stringResource(R.string.close)) }
        TextField(
            value = finder.query, onValueChange = { finder.query = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.find_word)) },
            modifier = Modifier.weight(1f).focusRequester(focus),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { finder.step(1); keyboard?.hide() }),
        )
        if (finder.query.isNotEmpty()) {
            Text("${finder.current + 1} / ${finder.places.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { finder.step(-1); keyboard?.hide() }, enabled = finder.places.isNotEmpty()) { Icon(Sym.KeyboardArrowUp, stringResource(R.string.move_up)) }
        IconButton(onClick = { finder.step(1); keyboard?.hide() }, enabled = finder.places.isNotEmpty()) { Icon(Sym.KeyboardArrowDown, stringResource(R.string.move_down)) }
    }
}
