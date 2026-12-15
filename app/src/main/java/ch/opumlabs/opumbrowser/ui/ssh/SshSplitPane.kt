package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.web.SplitMath

/** The divider's touch width; the line drawn in it is thin. */
private val DIVIDER = 24.dp

/**
 * Two sessions at once (2026-12-08), as the browser's split screen: side by side on a wide screen, else one above the
 * other, with the browser's divider rules ([SplitMath]: snaps at ⅓, ½, ⅔; dragged to an edge, the half pushed off
 * moves out into a tab of its own; a tap opens a small menu, double tap swaps the halves). A tap on a half gives it the keys and the bars
 * ([onFocus]); the key row under both halves types into the focused one. [clientOf] gives each session its own view
 * client. [onOut]: the session dragged off; [onClose]: TalkBack's "close the first / second side".
 */
@Composable
fun SshSplitPane(
    split: SshSessions.Split,
    first: SshConnection,
    second: SshConnection,
    clientOf: (SshConnection) -> SshViewClient,
    sticky: StickyKeys,
    textSizePx: Int,
    keepAwake: Boolean,
    onReconnect: (SshConnection) -> Unit,
    onFocus: (Long) -> Unit,
    onRatio: (Float) -> Unit,
    onSwap: () -> Unit,
    onOut: (Long) -> Unit,
    onClose: (Long) -> Unit,
    onSeparate: () -> Unit,
    modifier: Modifier = Modifier,
    /** On the two terminals, without the key row. */
    screen: Modifier = Modifier,
) {
    val focusedConnection = if (split.focused == second.id) second else first
    Column(modifier) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(screen)) {
            val side = maxWidth > maxHeight
            val length = if (side) maxWidth else maxHeight
            // the divider follows the finger; the split's own ratio is written when it is let go
            var dragging by remember { mutableStateOf(false) }
            var live by remember { mutableFloatStateOf(split.ratio) }
            val ratio = if (dragging) live else split.ratio
            val shown = ratio.coerceIn(SplitMath.MIN_RATIO, SplitMath.MAX_RATIO)
            val firstLen: Dp = (length - DIVIDER) * shown
            val half: @Composable (SshConnection, Modifier) -> Unit = { c, m ->
                val focusNow by rememberUpdatedState(onFocus)
                Box(
                    m.pointerInput(c.id) {
                        // a touch on the other half gives it the keys; the touch itself still reaches the terminal
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            focusNow(c.id)
                        }
                    },
                ) {
                    androidx.compose.runtime.key(c.id) {
                        SshTerminal(
                            connection = c, client = clientOf(c), sticky = sticky, textSizePx = textSizePx, keepAwake = keepAwake,
                            onReconnect = { onReconnect(c) }, modifier = Modifier.fillMaxSize(),
                            keyRow = false, focused = c.id == split.focused,
                        )
                    }
                }
            }
            val divider: @Composable (Modifier) -> Unit = { m ->
                Divider(
                    m, side, split.focused == first.id, length,
                    { start -> dragging = true; live = split.ratio; start },
                    { delta -> live += delta },
                    {
                        dragging = false
                        when (SplitMath.closes(live)) {
                            1 -> onOut(first.id)
                            2 -> onOut(second.id)
                            else -> onRatio(SplitMath.snapped(live))
                        }
                    },
                    onSwap, onRatio, { onClose(first.id) }, { onClose(second.id) },
                    onSeparate, { onClose(split.focused) },
                    { live },
                )
            }
            if (side) {
                Row(Modifier.fillMaxSize()) {
                    half(first, Modifier.width(firstLen).fillMaxHeight())
                    divider(Modifier.width(DIVIDER).fillMaxHeight())
                    half(second, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    half(first, Modifier.height(firstLen).fillMaxWidth())
                    divider(Modifier.height(DIVIDER).fillMaxWidth())
                    half(second, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        SshKeys(focusedConnection, clientOf(focusedConnection), sticky)
    }
}

/**
 * The divider: a thin line with a grip, the accent on the focused half's side. Drag to resize (a light tick at each
 * snap point), tap for a menu (separate, swap, close the focused side), double tap to swap; TalkBack offers equal halves, smaller, larger, swap, separate and closing a side.
 */
@Composable
private fun Divider(
    modifier: Modifier, side: Boolean, firstFocused: Boolean, length: Dp,
    onStart: (Float) -> Float, onDrag: (Float) -> Unit, onEnd: () -> Unit,
    onSwap: () -> Unit, onRatio: (Float) -> Unit, onCloseFirst: () -> Unit, onCloseSecond: () -> Unit,
    onSeparate: () -> Unit, onCloseFocused: () -> Unit,
    live: () -> Float,
) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val accent = Color(PrefEditor.gridArgb or (0xFF shl 24))
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    // the gesture handlers outlive a recomposition: they call the latest callbacks (the ratio changes with each drag)
    val swap by rememberUpdatedState(onSwap)
    val end by rememberUpdatedState(onEnd)
    val begin by rememberUpdatedState(onStart)
    val move by rememberUpdatedState(onDrag)
    val now by rememberUpdatedState(live)
    val dividerText = androidx.compose.ui.res.stringResource(R.string.split_divider)
    val evenText = androidx.compose.ui.res.stringResource(R.string.split_even)
    val smallerText = androidx.compose.ui.res.stringResource(R.string.split_first_smaller)
    val largerText = androidx.compose.ui.res.stringResource(R.string.split_first_larger)
    val swapText = androidx.compose.ui.res.stringResource(R.string.split_swap)
    val closeFirstText = androidx.compose.ui.res.stringResource(R.string.split_close_first)
    val closeSecondText = androidx.compose.ui.res.stringResource(R.string.split_close_second)
    val separateText = androidx.compose.ui.res.stringResource(R.string.split_separate)
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
    // the menu opens centred on the grip (as on the browser's divider): its anchor is wider than the menu
    Box(Modifier.align(androidx.compose.ui.Alignment.Center).requiredSize(340.dp, if (side) 36.dp else 12.dp)) {
        BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
            BubbleMenuItem(separateText, { menu = false; onSeparate() }, icon = R.drawable.outline_split_screen_black_24)
            BubbleMenuItem(swapText, { menu = false; onSwap() }, icon = R.drawable.outline_swap_horiz_black_24)
            BubbleMenuItem(androidx.compose.ui.res.stringResource(R.string.split_close_side), { menu = false; onCloseFocused() }, icon = R.drawable.outline_close_black_24)
        }
    }
    Canvas(
        Modifier.fillMaxSize()
            .pointerInput(side) {
                detectTapGestures(onTap = { menu = true }, onDoubleTap = { swap() })
            }
            .pointerInput(side, rtl, length) {
                val span = length.toPx()
                var lastSnap = -1
                detectDragGestures(
                    onDragStart = { val _ = begin(0f); lastSnap = -1 },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                ) { change, amount ->
                    change.consume()
                    val along = if (side) (if (rtl) -amount.x else amount.x) else amount.y
                    move(along / span)
                    val snap = SplitMath.snapIndex(SplitMath.snapped(now()))
                    if (snap >= 0 && snap != lastSnap) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    lastSnap = snap
                }
            }
            .semantics {
                contentDescription = dividerText
                customActions = listOf(
                    CustomAccessibilityAction(evenText) { onRatio(0.5f); true },
                    CustomAccessibilityAction(smallerText) { onRatio(SplitMath.snapped(live() - 1f / 6f)); true },
                    CustomAccessibilityAction(largerText) { onRatio(SplitMath.snapped(live() + 1f / 6f)); true },
                    CustomAccessibilityAction(swapText) { onSwap(); true },
                    CustomAccessibilityAction(separateText) { onSeparate(); true },
                    CustomAccessibilityAction(closeFirstText) { onCloseFirst(); true },
                    CustomAccessibilityAction(closeSecondText) { onCloseSecond(); true },
                )
            },
    ) {
        val line = 1.dp.toPx()
        val mark = 3.dp.toPx()
        if (side) {
            val x = size.width / 2
            drawRect(scheme.outlineVariant, Offset(x - line / 2, 0f), Size(line, size.height))
            // the accent along the focused half's edge (the first half is on the left, on the right in RTL)
            val towardFirst = if (rtl) !firstFocused else firstFocused
            drawRect(accent, Offset(if (towardFirst) x - line / 2 - mark else x + line / 2, 0f), Size(mark, size.height))
            val grip = Size(4.dp.toPx(), 36.dp.toPx())
            drawRoundRect(scheme.onSurfaceVariant, Offset(x - grip.width / 2, size.height / 2 - grip.height / 2), grip, CornerRadius(grip.width / 2))
        } else {
            val y = size.height / 2
            drawRect(scheme.outlineVariant, Offset(0f, y - line / 2), Size(size.width, line))
            drawRect(accent, Offset(0f, if (firstFocused) y - line / 2 - mark else y + line / 2), Size(size.width, mark))
            val grip = Size(36.dp.toPx(), 4.dp.toPx())
            drawRoundRect(scheme.onSurfaceVariant, Offset(size.width / 2 - grip.width / 2, y - grip.height / 2), grip, CornerRadius(grip.height / 2))
        }
    }
    }
}
