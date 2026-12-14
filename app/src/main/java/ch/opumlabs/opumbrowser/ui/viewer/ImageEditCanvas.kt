package ch.opumlabs.opumbrowser.ui.viewer

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.editor.Geometry
import ch.opumlabs.opumbrowser.editor.LineKind
import ch.opumlabs.opumbrowser.editor.LineMark
import ch.opumlabs.opumbrowser.editor.PhotoRender
import ch.opumlabs.opumbrowser.editor.PhotoState
import ch.opumlabs.opumbrowser.editor.StickerMark
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** What a finger on the picture does. */
enum class EditTool { NONE, DRAW, HIDE, TEXT, EMOJI, EFFECTS, CROP }

/** A picture that is ready to show: [bitmap] (maybe smaller than the real one) for exactly this [geometry]. */
class EditFrame(val geometry: Geometry, val bitmap: Bitmap)

/** How the picture lies on the screen: [zoom] times the size that fits, with [centre] (picture pixels) in the middle. */
class PictureView {
    var zoom by mutableFloatStateOf(1f)
    var centre by mutableStateOf(Offset.Zero)
    var area by mutableStateOf(IntSize.Zero)
        private set
    private var width = 1f
    private var height = 1f
    private var inset by mutableFloatStateOf(0f)
    private var fresh = true

    /** The room on the screen. A picture seen closer keeps its size and its place when a tool's settings open below it. */
    fun room(size: IntSize) {
        val before = scale
        val corner = origin
        val close = zoom > 1.01f && area.width > 0
        area = size
        if (fresh && size.width > 0) begin()
        else if (close) {
            zoom = (before / fit).coerceIn(1f, most)
            centre = (Offset(area.width / 2f, area.height / 2f) - corner) / scale
            settle()
        }
    }

    /** The centre where the picture really is, so that the way back does not start with a dead stretch. */
    private fun settle() {
        centre = (Offset(area.width / 2f, area.height / 2f) - origin) / scale
    }

    /** A very tall picture (a long screenshot) starts at its full width, at the top: whole, nobody could read it. */
    private fun begin() {
        fresh = false
        val wide = (area.width - 2 * inset) / (width * fit)
        if (wide < 2.5f) return
        zoom = min(wide, most)
        centre = Offset(width / 2, 0f)
        settle()
    }

    /** The picture's size; a new one is shown whole, and so is every one that is being cropped. */
    fun picture(newWidth: Int, newHeight: Int, newInset: Float, whole: Boolean) {
        inset = newInset
        if (whole) { zoom = 1f; fresh = false }
        if (width == newWidth.toFloat() && height == newHeight.toFloat()) return
        width = newWidth.toFloat()
        height = newHeight.toFloat()
        zoom = 1f
        centre = Offset(width / 2, height / 2)
        if (!whole) { fresh = true; if (area.width > 0) begin() }
    }

    private val fit: Float
        get() = min(max(1f, area.width - 2 * inset) / width, max(1f, area.height - 2 * inset) / height)
    val scale: Float get() = fit * zoom
    private val most: Float get() = max(6f, 6f / fit)

    /** Where the picture's top left corner is; the picture never leaves an empty side when it is larger than the screen. */
    val origin: Offset
        get() {
            val s = scale
            return Offset(place(area.width.toFloat(), width * s, centre.x * s), place(area.height.toFloat(), height * s, centre.y * s))
        }

    private fun place(room: Float, size: Float, middle: Float): Float {
        val free = room - 2 * inset
        return if (size <= free) (room - size) / 2 else (room / 2 - middle).coerceIn(room - inset - size, inset)
    }

    fun toPicture(p: Offset) = (p - origin) / scale
    fun box(r: Rect) = origin.let { o -> Rect(o.x + r.left * scale, o.y + r.top * scale, o.x + r.right * scale, o.y + r.bottom * scale) }

    /** Zooms by [factor] around [at] and moves by [pan] (screen pixels). */
    fun change(factor: Float, at: Offset, pan: Offset) {
        val held = toPicture(at)
        zoom = (zoom * factor).coerceIn(1f, most)
        val s = scale
        val wanted = at + pan - held * s
        centre = (Offset(area.width / 2f, area.height / 2f) - wanted) / s
        settle()
    }

    /** Double tap: in to the full width of a tall picture (at least 2.5 times), and back. */
    fun toggle(at: Offset) {
        if (zoom > 1.05f) { zoom = 1f; return }
        val wide = area.width / (width * fit)
        change(max(2.5f, min(wide, most)), at, Offset.Zero)
    }
}

/**
 * The picture being edited, with everything on it. One finger uses the [tool] (or moves the picture), two fingers zoom,
 * move and turn: the chosen text or emoji when they start on it, otherwise the picture.
 */
@Composable
fun ImageEditCanvas(
    frame: EditFrame,
    state: PhotoState,
    view: PictureView,
    tool: EditTool,
    selected: Int,
    crop: Rect,
    ratio: Float,
    line: LineKind,
    newLine: (points: FloatArray, scale: Float) -> LineMark,
    onLine: (LineMark) -> Unit,
    onHide: (Rect, Float) -> Unit,
    onSelect: (Int) -> Unit,
    onEditText: (StickerMark) -> Unit,
    onSticker: (StickerMark, Boolean) -> Unit,
    onCrop: (Rect) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val now by rememberUpdatedState(state)
    val toolNow by rememberUpdatedState(tool)
    val selectedNow by rememberUpdatedState(selected)
    val cropNow by rememberUpdatedState(crop)
    val ratioNow by rememberUpdatedState(ratio)
    val lineNow by rememberUpdatedState(line)
    val makeLine by rememberUpdatedState(newLine)
    val lineDone by rememberUpdatedState(onLine)
    val hideDone by rememberUpdatedState(onHide)
    val select by rememberUpdatedState(onSelect)
    val editText by rememberUpdatedState(onEditText)
    val stickerMoved by rememberUpdatedState(onSticker)
    val cropMoved by rememberUpdatedState(onCrop)
    var drawing by remember { mutableStateOf<LineMark?>(null) }
    var hiding by remember { mutableStateOf<Rect?>(null) }
    val border = MaterialTheme.colorScheme.outlineVariant
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    // the crop corners stay away from the screen's edges, where Android's back gesture starts
    val inset = with(LocalDensity.current) { (if (tool == EditTool.CROP) 28.dp else 8.dp).toPx() }
    remember(state.width, state.height, inset) { view.picture(state.width, state.height, inset, tool == EditTool.CROP) }

    // a corner of the crop frame held near the edge is not the back gesture
    val corners = if (tool != EditTool.CROP) Modifier else listOf(Rect::topLeft, Rect::topRight, Rect::bottomLeft, Rect::bottomRight)
        .fold<_, Modifier>(Modifier) { m, corner -> m.systemGestureExclusion { _ -> Rect(corner(view.box(cropNow)), inset * 1.5f) } }

    Canvas(
        modifier.then(corners).clipToBounds().onSizeChanged { view.room(it) }.semantics { contentDescription = description }
            .pointerInput(frame.geometry) {
                var lastTap = 0L
                var lastPlace = Offset.Zero
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = down.position
                    val slop = viewConfiguration.touchSlop
                    val at = view.toPicture(start)
                    val reach = 8.dp.toPx() / view.scale
                    val mode = toolNow
                    val touched = if (mode == EditTool.DRAW || mode == EditTool.HIDE || mode == EditTool.CROP) null
                    else now.marks.filterIsInstance<StickerMark>().lastOrNull { PhotoRender.hits(it, at.x, at.y, reach) }
                    val grip = if (mode == EditTool.CROP) cropGripAt(view.box(cropNow), start.x, start.y, 28.dp.toPx(), ratioNow <= 0f) else CropGrip.NONE
                    val points = ArrayList<Float>().apply { add(at.x); add(at.y) }
                    var moved = false
                    var two = false
                    var sticker = touched
                    down.consume()

                    track { event ->
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 && !two) {
                            // the second finger ends what the first one had begun
                            two = true
                            drawing = null
                            hiding = null
                            if (sticker == null && mode != EditTool.DRAW && mode != EditTool.HIDE && mode != EditTool.CROP) {
                                // a small text is hard to hit with two fingers: the chosen one counts when they are close to it
                                val middle = view.toPicture(event.calculateCentroid())
                                sticker = now.sticker(selectedNow)?.takeIf { PhotoRender.hits(it, middle.x, middle.y, reach * 3) }
                            }
                        }
                        if (two) {
                            if (fingers < 2) return@track
                            moved = true
                            val held = sticker
                            if (held == null) {
                                view.change(event.calculateZoom(), event.calculateCentroid(useCurrent = false).takeIf { it != Offset.Unspecified } ?: start, event.calculatePan())
                            } else {
                                val pan = event.calculatePan() / view.scale
                                val size = (held.size * event.calculateZoom()).coerceIn(8f, 2f * max(now.width, now.height))
                                held.copy(x = held.x + pan.x, y = held.y + pan.y, size = size, angle = (held.angle + event.calculateRotation()) % 360f)
                                    .let { sticker = it; stickerMoved(it, false) }
                            }
                            return@track
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: return@track
                        if (!change.positionChanged()) return@track
                        if (!moved) {
                            if ((change.position - start).getDistance() < (if (mode == EditTool.DRAW) slop / 3 else slop)) return@track
                            moved = true
                        }
                        val here = view.toPicture(change.position)
                        val step = change.position - change.previousPosition
                        val held = sticker
                        when {
                            mode == EditTool.DRAW -> {
                                if (lineNow.isShape) {
                                    while (points.size > 2) points.removeAt(points.size - 1)
                                    points.add(here.x); points.add(here.y)
                                } else {
                                    // every point the screen reported in between too, so that quick curves stay round
                                    for (old in change.historical) add(points, view.toPicture(old.position), view.scale)
                                    add(points, here, view.scale)
                                }
                                drawing = makeLine(points.toFloatArray(), view.scale)
                            }
                            mode == EditTool.HIDE -> hiding = Rect(min(at.x, here.x), min(at.y, here.y), max(at.x, here.x), max(at.y, here.y))
                            mode == EditTool.CROP -> if (grip != CropGrip.NONE) cropMoved(
                                dragCrop(
                                    cropNow, grip, step.x / view.scale, step.y / view.scale, now.width.toFloat(), now.height.toFloat(),
                                    48.dp.toPx() / view.scale, ratioNow,
                                ),
                            ) else view.change(1f, change.position, step)
                            held != null -> {
                                if (selectedNow != held.id) select(held.id)
                                held.copy(
                                    x = (held.x + step.x / view.scale).coerceIn(0f, now.width.toFloat()),
                                    y = (held.y + step.y / view.scale).coerceIn(0f, now.height.toFloat()),
                                ).let { sticker = it; stickerMoved(it, false) }
                            }
                            else -> view.change(1f, change.position, step)
                        }
                    }

                    // all fingers are up
                    val drawn = drawing
                    val box = hiding
                    drawing = null
                    hiding = null
                    val held = sticker
                    when {
                        two -> if (held != null && held != touched) stickerMoved(held, true)
                        mode == EditTool.DRAW -> {
                            if (drawn != null) lineDone(drawn) else if (!lineNow.isShape) lineDone(makeLine(points.toFloatArray(), view.scale))
                        }
                        mode == EditTool.HIDE -> if (box != null) hideDone(box, view.scale)
                        mode == EditTool.CROP -> {}
                        held != null && moved -> stickerMoved(held, true)
                        held != null -> if (selectedNow == held.id && !held.emoji) editText(held) else select(held.id)
                        !moved -> {
                            val time = android.os.SystemClock.uptimeMillis()
                            if (time - lastTap < 300 && hypot(start.x - lastPlace.x, start.y - lastPlace.y) < 40.dp.toPx()) {
                                view.toggle(start)
                                lastTap = 0
                            } else {
                                lastTap = time
                                lastPlace = start
                                if (selectedNow != 0) select(0)
                            }
                        }
                    }
                }
            },
    ) {
        val scale = view.scale
        val origin = view.origin
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.translate(origin.x, origin.y)
            canvas.scale(scale, scale)
            // seen closer than 3 to 1, single pixels are shown as they are
            paint.isFilterBitmap = scale * state.width / frame.bitmap.width < 3f
            canvas.drawBitmap(frame.bitmap, null, RectF(0f, 0f, state.width.toFloat(), state.height.toFloat()), paint)
            PhotoRender.marks(canvas, state.marks, state.width, state.height, drawing)
            canvas.restore()
        }
        // where a picture as bright as the background ends
        view.box(Rect(0f, 0f, state.width.toFloat(), state.height.toFloat())).let { drawRect(border, it.topLeft, it.size, style = Stroke(1.dp.toPx())) }
        hiding?.let { area ->
            val box = view.box(area)
            drawRect(Color(0xAA000000), box.topLeft, box.size)
            drawRect(Color.White, box.topLeft, box.size, style = Stroke(2.dp.toPx()))
        }
        if (tool == EditTool.CROP) drawCropFrame(view.box(crop), view.box(Rect(0f, 0f, state.width.toFloat(), state.height.toFloat())), accent)
        state.sticker(selected)?.let { drawSelection(it, view, accent) }
    }
}

/** Calls [each] for every event until the last finger is up. */
private suspend fun AwaitPointerEventScope.track(each: (PointerEvent) -> Unit) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Main)
        if (event.changes.none { it.pressed }) { event.changes.forEach { it.consume() }; return }
        each(event)
        event.changes.forEach { it.consume() }
    }
}

/** Adds a point that is at least a screen pixel and a half away from the last one. */
private fun add(points: ArrayList<Float>, p: Offset, scale: Float) {
    if (hypot(p.x - points[points.size - 2], p.y - points[points.size - 1]) * scale < 1.5f) return
    points.add(p.x)
    points.add(p.y)
}

private fun DrawScope.drawSelection(sticker: StickerMark, view: PictureView, accent: Color) {
    val (w, h) = PhotoRender.stickerSize(sticker)
    val pad = 8.dp.toPx()
    val size = Size(w * view.scale + 2 * pad, h * view.scale + 2 * pad)
    val middle = view.origin + Offset(sticker.x, sticker.y) * view.scale
    rotate(sticker.angle, middle) {
        val corner = Offset(middle.x - size.width / 2, middle.y - size.height / 2)
        drawRoundRect(Color(0x99000000), corner, size, CornerRadius(8.dp.toPx()), Stroke(4.dp.toPx()))
        drawRoundRect(accent, corner, size, CornerRadius(8.dp.toPx()), Stroke(2.dp.toPx()))
    }
}
