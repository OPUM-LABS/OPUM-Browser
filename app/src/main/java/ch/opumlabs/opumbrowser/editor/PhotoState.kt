package ch.opumlabs.opumbrowser.editor

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** x' = a·x + b·y + tx, y' = c·x + d·y + ty. Only quarter turns, mirroring and moving are used here. */
data class Affine(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
    fun x(px: Float, py: Float) = a * px + b * py + tx
    fun y(px: Float, py: Float) = c * px + d * py + ty

    /** First this one, then [next]. */
    fun then(next: Affine) = Affine(
        // + 0f: no negative zeros, so that four turns compare equal to none
        next.a * a + next.b * c + 0f, next.a * b + next.b * d + 0f,
        next.c * a + next.d * c + 0f, next.c * b + next.d * d + 0f,
        next.x(tx, ty), next.y(tx, ty),
    )

    companion object {
        val IDENTITY = Affine(1f, 0f, 0f, 1f, 0f, 0f)
    }
}

enum class HideStyle { PIXELATE, BLUR, COVER }

/** A rectangle nobody should be able to read; [block] is the side of one mosaic square, in picture pixels. */
data class HideArea(val left: Float, val top: Float, val right: Float, val bottom: Float, val style: HideStyle, val block: Float) {
    fun mapped(m: Affine): HideArea {
        val x1 = m.x(left, top); val y1 = m.y(left, top)
        val x2 = m.x(right, bottom); val y2 = m.y(right, bottom)
        return copy(left = minOf(x1, x2), top = minOf(y1, y2), right = maxOf(x1, x2), bottom = maxOf(y1, y2))
    }
}

/** What turns the opened picture into the one being edited: [matrix] (opened → now), the size now and the hidden parts. */
data class Geometry(val width: Int, val height: Int, val matrix: Affine = Affine.IDENTITY, val hidden: List<HideArea> = emptyList())

/** Something drawn on the picture, in the pixels of the picture as it is now. */
sealed interface Mark

enum class LineKind(val isShape: Boolean = false) { PEN, MARKER, ERASER, ARROW(true), LINE(true), BOX(true) }

/** A stroke ([points] = x, y, x, y, ...) or a shape (two points: start and end, or two opposite corners of the box). */
class LineMark(val kind: LineKind, val points: FloatArray, val color: Int, val width: Float) : Mark {
    /** Kept by the renderer, so that a long stroke is not built again for every frame. */
    var cache: Any? = null

    fun mapped(m: Affine): LineMark {
        val out = FloatArray(points.size)
        for (i in 0 until points.size / 2) {
            out[2 * i] = m.x(points[2 * i], points[2 * i + 1])
            out[2 * i + 1] = m.y(points[2 * i], points[2 * i + 1])
        }
        return LineMark(kind, out, color, width)
    }
}

/** Text or an emoji: centre, text [size] in picture pixels, [angle] in degrees clockwise. */
data class StickerMark(
    val id: Int, val text: String, val emoji: Boolean, val color: Int,
    val x: Float, val y: Float, val size: Float, val angle: Float = 0f,
) : Mark

/** One step of the edit. Immutable; undo goes back to an earlier one. */
data class PhotoState(
    val geometry: Geometry,
    val look: PhotoLook = PhotoLook.NONE,
    val strength: Int = 0,
    val marks: List<Mark> = emptyList(),
) {
    val width get() = geometry.width
    val height get() = geometry.height

    private fun moved(width: Int, height: Int, m: Affine, angle: (Float) -> Float) = copy(
        geometry = Geometry(width, height, geometry.matrix.then(m), geometry.hidden.map { it.mapped(m) }),
        marks = marks.map {
            when (it) {
                is LineMark -> it.mapped(m)
                is StickerMark -> it.copy(x = m.x(it.x, it.y), y = m.y(it.x, it.y), angle = angle(it.angle))
            }
        },
    )

    /** A quarter turn clockwise; text turns along. */
    fun turned() = moved(height, width, Affine(0f, -1f, 1f, 0f, height.toFloat(), 0f)) { (it + 90f) % 360f }

    /** Mirrored; text moves to its new place but stays readable. */
    fun flipped(horizontal: Boolean) =
        if (horizontal) moved(width, height, Affine(-1f, 0f, 0f, 1f, width.toFloat(), 0f)) { -it }
        else moved(width, height, Affine(1f, 0f, 0f, -1f, 0f, height.toFloat())) { -it }

    /** Cut to these pixels (kept inside the picture, at least one pixel each way). */
    fun cropped(left: Int, top: Int, right: Int, bottom: Int): PhotoState {
        val l = left.coerceIn(0, width - 1)
        val t = top.coerceIn(0, height - 1)
        val r = right.coerceIn(l + 1, width)
        val b = bottom.coerceIn(t + 1, height)
        if (l == 0 && t == 0 && r == width && b == height) return this
        return moved(r - l, b - t, Affine(1f, 0f, 0f, 1f, -l.toFloat(), -t.toFloat())) { it }
    }

    fun sticker(id: Int): StickerMark? = marks.firstOrNull { it is StickerMark && it.id == id } as StickerMark?

    fun withSticker(sticker: StickerMark): PhotoState =
        if (sticker(sticker.id) == null) copy(marks = marks + sticker)
        else copy(marks = marks.map { if (it is StickerMark && it.id == sticker.id) sticker else it })

    fun withoutSticker(id: Int) = copy(marks = marks.filterNot { it is StickerMark && it.id == id })
}

/**
 * Undo and redo over whole states. Steps pushed with the same tag right after each other count as one (dragging a slider,
 * trying one effect after the other); pushing the same state again without a tag ends such a step.
 */
class PhotoHistory(first: PhotoState) {
    private val states = arrayListOf(first)
    private val tags = arrayListOf<String?>(null)
    private var index = 0
    private var saved = first

    val current get() = states[index]
    val canUndo get() = index > 0
    val canRedo get() = index < states.size - 1

    /** Changes that are not in a saved file yet. */
    val unsaved get() = current != saved

    fun push(state: PhotoState, tag: String? = null) {
        if (state == current) {
            if (tag == null) tags[index] = null
            return
        }
        while (canRedo) { states.removeAt(states.size - 1); tags.removeAt(tags.size - 1) }
        if (tag != null && index > 0 && tags[index] == tag) {
            states[index] = state
            return
        }
        states.add(state)
        tags.add(tag)
        if (states.size > LIMIT) { states.removeAt(0); tags.removeAt(0) } else index++
    }

    fun undo() { if (canUndo) index-- }
    fun redo() { if (canRedo) index++ }
    fun markSaved() { saved = current }

    private companion object { const val LIMIT = 200 }
}

/** The two ends of an arrow's head for the line (x0, y0) → (x1, y1): x, y, x, y; empty for a dot. */
fun arrowHead(x0: Float, y0: Float, x1: Float, y1: Float, width: Float): FloatArray {
    val length = hypot(x1 - x0, y1 - y0)
    if (length < 1f) return FloatArray(0)
    val side = (width * 5f).coerceAtMost(length * 0.6f)
    val back = kotlin.math.atan2(y0 - y1, x0 - x1)
    val spread = Math.toRadians(32.0).toFloat()
    return floatArrayOf(
        x1 + side * cos(back - spread), y1 + side * sin(back - spread),
        x1 + side * cos(back + spread), y1 + side * sin(back + spread),
    )
}
