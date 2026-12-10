package ch.opumlabs.opumbrowser.ui.browser

import androidx.compose.runtime.collectAsState
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.sign
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import kotlin.math.roundToInt
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.web.WebTabItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.ImageUtil

// Parts of the tab overview that need nothing of the overview itself (2026-12-10: taken out of ComposeTabOverview.kt,
// which had grown past 3,400 lines): the fast-scroll handles, the zoom picture, card sizing, swipe-to-close, the start
// page mark and backdrop, the site colours, the selection tick.

/** Keeps the Android back gesture off this element (the screen edge is otherwise the system's), so edge controls can be dragged. */
@androidx.compose.runtime.Composable
internal fun Modifier.gestureExclusion(): Modifier {
    val view = androidx.compose.ui.platform.LocalView.current
    var rect by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<android.graphics.Rect?>(null) }
    androidx.compose.runtime.DisposableEffect(rect) {
        val mine = rect
        if (mine != null) view.systemGestureExclusionRects = view.systemGestureExclusionRects + mine
        onDispose { if (mine != null) view.systemGestureExclusionRects = view.systemGestureExclusionRects - mine }
    }
    return onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        rect = android.graphics.Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
    }
}

/**
 * Two fingers spread or pinched over the cards: [onScale] gets how far, once both are lifted (2026-12-03). The fingers'
 * moves are taken before the cards and the scrolling see them, so a pinch neither moves a card nor scrolls.
 */
internal fun Modifier.pinchColumns(enabled: Boolean, active: () -> Boolean, onScale: (Float) -> Unit): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // not while a card is held: [active] is read here instead of the modifier coming and going, since taking it off
        // the grid in the middle of a touch cut the held card off from the finger (swipe delete never closed a card)
        if (!active()) return@awaitEachGesture
        var scale = 1f
        var pinching = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.count { it.pressed }
            if (pressed == 0) break
            if (pressed >= 2) {
                pinching = true
                scale *= event.calculateZoom()
            }
            if (pinching) event.changes.forEach { it.consume() }
        }
        if (pinching) onScale(scale)
    }
}

/** The touch length of the fast-scroll handles (the bar inside is 32 dp, like the page scrollbar). */
private val THUMB_TOUCH = 48.dp

/**
 * The handle itself, drawn like the web page's scrollbar ([ch.opumlabs.opumbrowser.view.MyScrollBar]): a 12 dp wide, 32 dp
 * long rounded bar in the page bar's colours (lavender on light, near-white on dark, at its alpha); the accent while held.
 */
@Composable
internal fun ThumbBar(held: Boolean, modifier: Modifier, vertical: Boolean) {
    val color = if (held) MaterialTheme.colorScheme.primary else (if (AppState.darkUi) Color(0xFFFAFAFA) else Color(ch.opumlabs.opumbrowser.pref.ButtonTint.soft())).copy(alpha = 161f / 255f)
    val thick = if (held) 14.dp else 12.dp
    Box(
        modifier.size(width = if (vertical) thick else 32.dp, height = if (vertical) 32.dp else thick)
            .clip(RoundedCornerShape(8.dp)).background(color),
    )
}

/** [ScrollThumb] lying along the bottom edge, for the horizontal carousel: drag it sideways to jump. */
@Composable
internal fun ScrollThumbHorizontal(first: () -> Float, count: Int, modifier: Modifier, label: (Int) -> String, min: Int = 12, onRelease: () -> Unit = {}, onJump: (Float) -> Unit) {
    if (count < min) return
    var held by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().height(36.dp).padding(horizontal = 24.dp)) {
        val density = LocalDensity.current
        val trackPx = with(density) { maxWidth.toPx() }
        val thumbPx = with(density) { THUMB_TOUCH.toPx() }
        val at = first()
        val fraction = (at / (count - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        val thumbX = with(density) { (fraction * (trackPx - thumbPx)).toDp() }
        Box(
            Modifier.fillMaxSize().pointerInput(count) {
                detectHorizontalDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { held = false; onRelease() },
                    onDragCancel = { held = false },
                ) { change, _ ->
                    change.consume()
                    val fractionValue = ((change.position.x - thumbPx / 2f) / (trackPx - thumbPx)).coerceIn(0f, 1f)
                    // a position between cards (not a card number): the cards glide with the finger like a scroll
                    onJump(fractionValue * (count - 1))
                }
            },
        ) {
            Box(Modifier.align(Alignment.CenterStart).offset(x = thumbX).size(width = THUMB_TOUCH, height = 36.dp)) {
                ThumbBar(held, Modifier.align(Alignment.Center), vertical = false)
            }
        }
        if (held) {
            Surface(
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 4.dp,
                // above the handle
                modifier = Modifier.align(Alignment.BottomStart).offset(x = thumbX - 12.dp, y = (-40).dp).wrapContentWidth(Alignment.Start, unbounded = true),
            ) {
                Text(
                    label(at.roundToInt()), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * A fast-scroll handle at the right edge: shows where the visible part is, drag it to jump ([count] rows, [first] the first
 * visible one). While it is dragged a bubble beside it shows where the jump goes ([label] of the row). [overGroup]: a
 * group's page is open over the overview (the screen edge is then left to the back gesture).
 */
@Composable
internal fun ScrollThumb(
    first: () -> Float, count: Int, modifier: Modifier, label: (Int) -> String, min: Int = 12, overGroup: Boolean = false,
    onRelease: () -> Unit = {}, onJump: (Float) -> Unit,
) {
    if (count < min) return
    var held by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxHeight().width(36.dp)) {
        val density = LocalDensity.current
        val trackPx = with(density) { maxHeight.toPx() }
        val thumbPx = with(density) { THUMB_TOUCH.toPx() }
        val at = first()
        val fraction = (at / (count - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        val thumbY = with(density) { (fraction * (trackPx - thumbPx)).toDp() }
        // where the handle sits on the track now; its touch positions are its own, so the track position adds this
        val thumbTop by rememberUpdatedState(fraction * (trackPx - thumbPx))
        Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().width(36.dp)) {
            // the strip at the screen edge belongs to the system back gesture unless it is excluded. Only the handle
            // takes touches (2026-12-09): a strip over the whole height covered the close circles of the right-hand
            // cards and rows once there were enough tabs for the handle to show.
            Box(
                Modifier.align(Alignment.TopEnd).offset(y = thumbY).size(width = 36.dp, height = THUMB_TOUCH).then(if (overGroup) Modifier else Modifier.gestureExclusion())
                    .pointerInput(count, trackPx) {
                        detectVerticalDragGestures(
                            onDragStart = { held = true },
                            onDragEnd = { held = false; onRelease() },
                            onDragCancel = { held = false },
                        ) { change, _ ->
                            change.consume()
                            val onTrack = thumbTop + change.position.y
                            val fractionValue = ((onTrack - thumbPx / 2f) / (trackPx - thumbPx)).coerceIn(0f, 1f)
                            // a position between cards (not a card number): the cards glide with the finger like a scroll
                            onJump(fractionValue * (count - 1))
                        }
                    },
            ) {
                ThumbBar(held, Modifier.align(Alignment.Center), vertical = true)
            }
        }
        if (held) {
            Surface(
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer, shadowElevation = 4.dp,
                // drawn outside the narrow strip, to the left of the handle
                modifier = Modifier.align(Alignment.TopEnd).offset(x = (-42).dp, y = thumbY + 6.dp).wrapContentWidth(Alignment.End, unbounded = true),
            ) {
                Text(
                    label(at.roundToInt()), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * The picture inside a zoom: full width, top aligned, the way both the page and the card ([Thumb]) show it, so
 * neither end of the zoom jumps.
 */
@Composable
internal fun ZoomPicture(bitmap: Bitmap) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val bw = image.width.toFloat()
        val bh = image.height.toFloat()
        if (bw <= 0f || bh <= 0f || size.width <= 0f) return@Canvas
        val w = size.width
        val h = w * bh / bw
        drawImage(
            image,
            dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2f).roundToInt(), 0),
            dstSize = androidx.compose.ui.unit.IntSize(w.roundToInt(), h.roundToInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        )
    }
}

/**
 * A card's size (2026-11-28): [aspect] (width / height) of the whole card, or on a wide screen ([wide], the page's
 * shape from [pageShape]; null otherwise) the picture in the
 * page's own shape plus the title strip under it, so a picture of the page fills its part of the card instead of
 * leaving the lower part empty (pictures taken on a narrower screen fill the width and lose some of their bottom).
 * [strip]: the title strip's height in pixels.
 */
internal fun Modifier.cardSize(aspect: Float, wide: Float?, strip: Int): Modifier {
    if (wide == null) return aspectRatio(aspect)
    return layout { measurable, constraints ->
        val w = constraints.maxWidth
        val h = (w / wide).roundToInt() + strip
        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
        layout(w, h) { placeable.place(0, 0) }
    }
}

/**
 * Swipe a card sideways to close it, as on the overview's main page (owner, 2026-12-08: the group page had none): past
 * 40 % of the card's width or thrown, it flies off and [onClose] runs; otherwise it slides back. Only with the "Swipe to
 * delete" setting on; a vertical move leaves the touch to the scrolling, a second finger to the pinch.
 */
@Composable
internal fun Modifier.swipeToClose(key: Any, onClose: () -> Unit): Modifier {
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = rememberCoroutineScope()
    val offset = remember(key) { mutableFloatStateOf(0f) }
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    return this
        .pointerInput(key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (!ZoneSettings.swipeDelete.value) return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } > 1) return@awaitEachGesture
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if (!change.pressed || change.isConsumed) return@awaitEachGesture
                    val d = change.position - down.position
                    if (abs(d.y) > slop && abs(d.y) >= abs(d.x)) return@awaitEachGesture
                    if (abs(d.x) > slop && abs(d.x) > abs(d.y)) break
                }
                val width = size.width.toFloat()
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                var past = false
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) { change.consume(); break }
                    offset.floatValue = change.position.x - down.position.x
                    tracker.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(offset.floatValue, 0f))
                    change.consume()
                    val nowPast = abs(offset.floatValue) > width * 0.4f
                    if (nowPast != past) ch.opumlabs.opumbrowser.ui.components.Haptics.tick(view)
                    past = nowPast
                }
                val v = tracker.calculateVelocity().x
                val dx = offset.floatValue
                val commit = abs(dx) > width * 0.4f || (abs(v) > 900.dp.toPx() && sign(v) == sign(dx))
                scope.launch {
                    val target = if (commit) (if (dx < 0f) -1f else 1f) * width * 1.3f else 0f
                    androidx.compose.animation.core.animate(dx, target, v, androidx.compose.animation.core.tween(160)) { value, _ -> offset.floatValue = value }
                    // back in place in case the tab stays (closing refused); a closed card leaves the list in the same frame
                    if (commit) { close(); offset.floatValue = 0f }
                }
            }
        }
        // after the touch handling, so the finger is measured against the card's place, not the moved card
        .graphicsLayer { translationX = offset.floatValue; alpha = (1f - abs(offset.floatValue) / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f) }
}

/**
 * The house over a start page's picture (2026-12-03): a watermark that tells the start page apart from a site,
 * light on any picture (a soft dark halo around it). [alpha] fades it with the card during a zoom. Also on SSH mode's
 * start screen card (2026-12-08).
 */
@Composable
internal fun StartMark(modifier: Modifier, alpha: Float = 1f) {
    if (alpha <= 0f) return
    // a soft halo, strongest behind the house and gone at the edge, so the house shows on any picture: a white house
    // on a dark halo for a dark start page, a dark house on a light halo for a light one (the white house was hard
    // to see in the light theme, owner 2026-12-03)
    val dark = ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(true)
    val glow = if (dark) Color.Black else Color.White
    val halo = androidx.compose.ui.graphics.Brush.radialGradient(
        0f to glow.copy(alpha = if (dark) 0.5f else 0.75f), 0.6f to glow.copy(alpha = if (dark) 0.35f else 0.55f), 1f to Color.Transparent,
    )
    Box(modifier.size(120.dp).graphicsLayer { this.alpha = alpha }.background(halo, CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.outline_home_white_24), contentDescription = null,
            tint = if (dark) Color.White.copy(alpha = 0.75f) else Color(0xFF202124).copy(alpha = 0.8f),
            modifier = Modifier.size(80.dp),
        )
    }
}

/**
 * The start page's background picture behind a tab overview (ZoneSettings.tabPicture, 2026-12-04), dimmed towards the
 * theme's colour so the cards and the buttons stay readable; [share] fades it (on the way to Incognito). Only when the
 * start page has a picture (the mode in use: secret mode keeps its own). The browser's overview and SSH mode's
 * session overview (2026-12-08) both draw it.
 */
@Composable
internal fun StartPictureBackdrop(share: () -> Float = { 1f }) {
    val context = LocalContext.current
    val on by ZoneSettings.tabPicture.flow.collectAsState()
    val quickBack by BrowserSettings.quickBack.flow.collectAsState()
    val quickBackSecret by BrowserSettings.quickBackSecret.flow.collectAsState()
    val secret by SyncSettings.secretMode.flow.collectAsState()
    if (!on || !(if (secret) quickBackSecret else quickBack)) return
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val landscape = window.width > window.height
    var picture by remember(landscape, secret) {
        mutableStateOf(ImageUtil.backupBitmap(context, landscape)?.takeIf { ImageUtil.isBitmapOk(it) })
    }
    LaunchedEffect(landscape, secret) {
        if (picture == null) {
            val app = context.applicationContext
            picture = withContext(Dispatchers.IO) { ImageUtil.backupBitmapCopy(app, landscape) }?.takeIf { ImageUtil.isBitmapOk(it) }
        }
    }
    val bitmap = picture ?: return
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val scrim = if (AppState.darkUi) Color.Black.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.6f)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = share() }) {
        Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(scrim))
    }
}

/** The host of [url] without "www.", or null (blank page, files, the start page). */
internal fun hostOf(url: String?): String? {
    if (url.isNullOrEmpty() || !(url.startsWith("http://") || url.startsWith("https://"))) return null
    return try { android.net.Uri.parse(url).host?.removePrefix("www.")?.takeIf { it.isNotEmpty() } } catch (_: Exception) { null }
}

/** A soft colour of its own for each site, behind cards that have no snapshot yet. */
internal fun siteColor(host: String?, dark: Boolean): Color {
    if (host == null) return if (dark) Color(0xFF1E1F24) else Color(0xFFEDEEF2)
    val hue = ((host.hashCode() and 0x7fffffff) % 360).toFloat()
    return Color.hsl(hue, if (dark) 0.28f else 0.45f, if (dark) 0.20f else 0.88f)
}

/** Same address, ignoring the scheme, "www.", a trailing slash and the #fragment (for "close duplicate tabs"). */
internal fun sameAddressKey(url: String?): String? {
    if (url.isNullOrEmpty()) return null
    var key = url.substringBefore('#').removePrefix("https://").removePrefix("http://").removePrefix("www.")
    while (key.endsWith("/")) key = key.dropLast(1)
    return key.ifEmpty { null }
}

/**
 * A soft halo around the current card: rings of [color] fading outwards, breathing slowly (the card is opaque, so only the
 * part outside it shows). [corner] is the card's corner radius.
 */
@Composable
internal fun Modifier.halo(on: Boolean, color: Color, corner: androidx.compose.ui.unit.Dp): Modifier {
    if (!on) return this
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "halo").animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "pulse",
    )
    return drawBehind {
        val p = pulse.value
        val reach = 10.dp.toPx() * (0.55f + 0.45f * p)
        val radius = corner.toPx()
        val rings = 7
        for (i in rings downTo 1) {
            val spread = reach * i / rings
            val alpha = (0.10f + 0.16f * p) * (1f - (i - 1f) / rings)
            drawRoundRect(
                color.copy(alpha = alpha),
                topLeft = androidx.compose.ui.geometry.Offset(-spread, -spread),
                size = androidx.compose.ui.geometry.Size(size.width + 2 * spread, size.height + 2 * spread),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius + spread),
            )
        }
    }
}

/** A tab's link and group fields as loaded, to write back only tabs whose fields changed. */
internal data class GroupFields(val parentId: Long, val groupId: Long, val groupName: String?, val groupColor: Int) {
    companion object {
        fun of(tab: WebTabItem) = GroupFields(tab.parentId, tab.groupId, tab.groupName, tab.groupColor)
    }
}

/**
 * The tick of a selected card or row (2026-12-08, owner liked it over the square checkbox): a round mark, filled with
 * the theme's colour and a check when ticked, a see-through ring that shows on any picture when not. Tab overview and
 * SSH mode's session overview alike.
 */
@Composable
internal fun SelectTick(ticked: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.size(24.dp).clip(CircleShape)
            .background(if (ticked) scheme.primary else Color.Black.copy(alpha = 0.25f))
            .border(2.dp, if (ticked) scheme.primary else Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (ticked) Icon(Sym.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp)) }
}
