package ch.opumlabs.opumbrowser.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Draws a [PhotoState]: [base] (turned, cropped, hidden parts), [look] (the effect), [marks] (drawings, text, emoji). The
 * screen and the saved file use the same code, the file just at the picture's own size.
 */
object PhotoRender {

    private const val MARKER_ALPHA = 102

    /** [source] turned and cropped, with the hidden parts unreadable; [source] itself when nothing changed. */
    suspend fun base(source: Bitmap, geometry: Geometry): Bitmap = withContext(Dispatchers.Default) {
        if (geometry == Geometry(source.width, source.height)) return@withContext source
        val out = Bitmap.createBitmap(geometry.width, geometry.height, Bitmap.Config.ARGB_8888, source.hasAlpha())
        val canvas = Canvas(out)
        val m = geometry.matrix
        val matrix = Matrix().apply { setValues(floatArrayOf(m.a, m.b, m.tx, m.c, m.d, m.ty, 0f, 0f, 1f)) }
        canvas.drawBitmap(source, matrix, null)
        for (area in geometry.hidden) { ensureActive(); hide(out, canvas, area) }
        out
    }

    private fun hide(bitmap: Bitmap, canvas: Canvas, area: HideArea) {
        val rect = Rect(area.left.toInt(), area.top.toInt(), ceil(area.right).toInt(), ceil(area.bottom).toInt())
        if (!rect.intersect(0, 0, bitmap.width, bitmap.height)) return
        if (area.style == HideStyle.COVER) {
            canvas.drawRect(rect, Paint().apply { color = Color.BLACK })
            return
        }
        val block = area.block.roundToInt().coerceAtLeast(4)
        val columns = (rect.width() + block - 1) / block
        val rows = (rect.height() + block - 1) / block
        val small = IntArray(columns * rows)
        val line = IntArray(rect.width() * block)
        for (row in 0 until rows) {
            val top = rect.top + row * block
            val high = minOf(block, rect.bottom - top)
            bitmap.getPixels(line, 0, rect.width(), rect.left, top, rect.width(), high)
            for (column in 0 until columns) {
                small[row * columns + column] =
                    average(line, rect.width(), column * block, minOf(rect.width(), (column + 1) * block), high)
            }
        }
        val soft = area.style == HideStyle.BLUR
        val tiles = Bitmap.createBitmap(if (soft) softened(small, columns, rows) else small, columns, rows, Bitmap.Config.ARGB_8888)
        canvas.save()
        canvas.clipRect(rect)
        val target = RectF(rect.left.toFloat(), rect.top.toFloat(), (rect.left + columns * block).toFloat(), (rect.top + rows * block).toFloat())
        canvas.drawBitmap(tiles, null, target, Paint().apply { isFilterBitmap = soft; xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) })
        canvas.restore()
    }

    private fun average(pixels: IntArray, width: Int, from: Int, to: Int, rows: Int): Int {
        var a = 0L; var r = 0L; var g = 0L; var b = 0L
        for (row in 0 until rows) for (i in row * width + from until row * width + to) {
            val p = pixels[i]
            a += p ushr 24; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
        }
        val n = (rows * (to - from)).coerceAtLeast(1)
        return ((a / n).toInt() shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /** Each tile mixed with the ones around it, so that a blur shows no squares. */
    private fun softened(tiles: IntArray, columns: Int, rows: Int) = IntArray(tiles.size) { i ->
        val x = i % columns
        val y = i / columns
        var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
        for (yy in maxOf(0, y - 1)..minOf(rows - 1, y + 1)) for (xx in maxOf(0, x - 1)..minOf(columns - 1, x + 1)) {
            val p = tiles[yy * columns + xx]
            a += p ushr 24; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255; n++
        }
        (a / n shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
    }

    /** How often each brightness occurs (a sample of the rows), for the automatic correction. */
    private fun histogram(bitmap: Bitmap): IntArray {
        val counts = IntArray(256)
        val line = IntArray(bitmap.width)
        for (y in 0 until bitmap.height step maxOf(1, bitmap.height / 400)) {
            bitmap.getPixels(line, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (p in line) counts[((p shr 16 and 255) * 77 + (p shr 8 and 255) * 151 + (p and 255) * 28) shr 8]++
        }
        return counts
    }

    /** A new picture with the effect; [bitmap] itself without one. */
    suspend fun look(bitmap: Bitmap, look: PhotoLook, strength: Int): Bitmap = withContext(Dispatchers.Default) {
        if (look == PhotoLook.NONE || strength == 0) return@withContext bitmap
        if (look == PhotoLook.FISH_EYE) return@withContext fishEye(bitmap, strength / 100f)
        val width = bitmap.width
        val height = bitmap.height
        val plan = LookPlan.of(look, strength, if (look == PhotoLook.AUTO) histogram(bitmap) else null)
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, bitmap.hasAlpha())
        val rows = (65536 / width).coerceIn(1, 64)
        val next = AtomicInteger()
        coroutineScope {
            repeat(Runtime.getRuntime().availableProcessors().coerceIn(1, 4)) {
                launch {
                    val reach = if (plan == null) maxOf(1, minOf(width, height) / 1000) else 0
                    val pixels = IntArray(width * (rows + 2 * reach))
                    val result = if (plan == null) IntArray(width * rows) else pixels
                    while (true) {
                        ensureActive()
                        val top = next.getAndIncrement() * rows
                        if (top >= height) break
                        val count = minOf(rows, height - top)
                        if (plan != null) {
                            bitmap.getPixels(pixels, 0, width, 0, top, width, count)
                            plan.apply(pixels, 0, width, top, count, height)
                        } else {
                            // the rows above and below too; beyond the edge the last row counts
                            for (i in -reach until count + reach) {
                                bitmap.getPixels(pixels, (i + reach) * width, width, 0, (top + i).coerceIn(0, height - 1), width, 1)
                            }
                            LookPlan.sharpen(pixels, result, width, count, reach, strength / 100f)
                        }
                        out.setPixels(result, 0, width, 0, top, width, count)
                    }
                }
            }
        }
        out
    }

    /** The middle comes closer, the edges stay where they are. */
    private fun fishEye(bitmap: Bitmap, amount: Float): Bitmap {
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888, bitmap.hasAlpha())
        val cells = 64
        val mesh = FloatArray((cells + 1) * (cells + 1) * 2)
        for (row in 0..cells) for (column in 0..cells) {
            val x = 2f * column / cells - 1
            val y = 2f * row / cells - 1
            val inside = (1 - x * x) * (1 - y * y)
            val grow = 1 + amount * 0.8f * inside
            val i = (row * (cells + 1) + column) * 2
            mesh[i] = (x * grow + 1) / 2 * bitmap.width
            mesh[i + 1] = (y * grow + 1) / 2 * bitmap.height
        }
        Canvas(out).drawBitmapMesh(bitmap, cells, cells, mesh, 0, null, 0, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Draws [marks] on a picture of this size; the canvas is already in picture pixels. */
    fun marks(canvas: Canvas, marks: List<Mark>, width: Int, height: Int, drawing: LineMark? = null) {
        if (marks.isEmpty() && drawing == null) return
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        val erases = drawing?.kind == LineKind.ERASER || marks.any { it is LineMark && it.kind == LineKind.ERASER }
        // the eraser takes away what was drawn, not the picture: that needs a layer of its own
        if (erases) canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        for (mark in marks) if (mark is LineMark) line(canvas, mark)
        if (drawing != null) line(canvas, drawing)
        if (erases) canvas.restore()
        for (mark in marks) if (mark is StickerMark) sticker(canvas, mark)
        canvas.restore()
    }

    private class Drawn(val path: Path, val paint: Paint)

    private fun line(canvas: Canvas, mark: LineMark) {
        val drawn = mark.cache as Drawn? ?: Drawn(path(mark), paint(mark)).also { mark.cache = it }
        canvas.drawPath(drawn.path, drawn.paint)
    }

    private fun paint(mark: LineMark) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = mark.width
        color = mark.color
        if (mark.kind == LineKind.MARKER) alpha = MARKER_ALPHA
        if (mark.kind == LineKind.BOX) strokeJoin = Paint.Join.MITER
        if (mark.kind == LineKind.ERASER) { color = Color.BLACK; xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    }

    private fun path(mark: LineMark): Path = Path().apply {
        val p = mark.points
        if (p.size < 2) return@apply
        val lastX = p[p.size - 2]
        val lastY = p[p.size - 1]
        moveTo(p[0], p[1])
        when (mark.kind) {
            LineKind.BOX -> { reset(); addRect(minOf(p[0], lastX), minOf(p[1], lastY), maxOf(p[0], lastX), maxOf(p[1], lastY), Path.Direction.CW) }
            LineKind.LINE -> lineTo(lastX, lastY)
            LineKind.ARROW -> {
                lineTo(lastX, lastY)
                val head = arrowHead(p[0], p[1], lastX, lastY, mark.width)
                if (head.isNotEmpty()) { moveTo(head[0], head[1]); lineTo(lastX, lastY); lineTo(head[2], head[3]) }
            }
            else -> {
                // through the middle between two points each time: a smooth line instead of corners
                for (i in 2 until p.size step 2) quadTo(p[i - 2], p[i - 1], (p[i - 2] + p[i]) / 2, (p[i - 1] + p[i + 1]) / 2)
                lineTo(lastX, lastY)
            }
        }
    }

    private fun textPaint(sticker: StickerMark) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sticker.size
        color = if (sticker.emoji) Color.BLACK else sticker.color
        textAlign = Paint.Align.CENTER
        typeface = if (sticker.emoji) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
        // a soft edge, dark around light letters and the other way round: readable on every picture
        if (!sticker.emoji) setShadowLayer(sticker.size * 0.09f, 0f, 0f, if (Color.luminance(sticker.color) > 0.18f) 0xCC000000.toInt() else 0xCCFFFFFF.toInt())
    }

    /** Width and height of a sticker, not turned. */
    fun stickerSize(sticker: StickerMark): Pair<Float, Float> {
        val paint = textPaint(sticker)
        val lines = sticker.text.split('\n')
        return lines.maxOf { paint.measureText(it) } to lines.size * (paint.descent() - paint.ascent())
    }

    private fun sticker(canvas: Canvas, sticker: StickerMark) {
        val paint = textPaint(sticker)
        val lines = sticker.text.split('\n')
        val step = paint.descent() - paint.ascent()
        canvas.save()
        canvas.translate(sticker.x, sticker.y)
        canvas.rotate(sticker.angle)
        var y = -step * lines.size / 2 - paint.ascent()
        for (text in lines) { canvas.drawText(text, 0f, y, paint); y += step }
        canvas.restore()
    }

    /** The finished picture at its own size. */
    suspend fun export(source: Bitmap, state: PhotoState): Bitmap = withContext(Dispatchers.Default) {
        val picture = look(base(source, state.geometry), state.look, state.strength)
        if (state.marks.isEmpty()) return@withContext picture
        val out = if (picture !== source && picture.isMutable) picture
        else Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888, source.hasAlpha())
            .also { Canvas(it).drawBitmap(source, 0f, 0f, null) }
        marks(Canvas(out), state.marks, state.width, state.height)
        out
    }

    /** The middle square of [bitmap], [side] pixels wide, for the pictures in the effect list. */
    fun thumb(bitmap: Bitmap, side: Int): Bitmap {
        val cut = minOf(bitmap.width, bitmap.height)
        val left = (bitmap.width - cut) / 2
        val top = (bitmap.height - cut) / 2
        // in two steps, so that big pictures do not flicker when scaled down a lot
        val middle = Bitmap.createBitmap(side * 2, side * 2, Bitmap.Config.ARGB_8888)
        Canvas(middle).drawBitmap(bitmap, Rect(left, top, left + cut, top + cut), Rect(0, 0, side * 2, side * 2), Paint(Paint.FILTER_BITMAP_FLAG))
        return Bitmap.createScaledBitmap(middle, side, side, true)
    }

    /** [bitmap] with at most [pixels] pixels; itself when it is small enough. */
    fun reduced(bitmap: Bitmap, pixels: Int): Bitmap {
        val scale = kotlin.math.sqrt(pixels / (bitmap.width.toFloat() * bitmap.height))
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
    }

    /** Whether the point (picture pixels) is on [sticker], with [slop] around it. */
    fun hits(sticker: StickerMark, x: Float, y: Float, slop: Float): Boolean {
        val (w, h) = stickerSize(sticker)
        val angle = Math.toRadians(-sticker.angle.toDouble())
        val dx = x - sticker.x
        val dy = y - sticker.y
        if (hypot(dx, dy) > hypot(w, h) / 2 + slop * 2) return false
        val rx = (dx * Math.cos(angle) - dy * Math.sin(angle)).toFloat()
        val ry = (dx * Math.sin(angle) + dy * Math.cos(angle)).toFloat()
        return kotlin.math.abs(rx) <= w / 2 + slop && kotlin.math.abs(ry) <= h / 2 + slop
    }
}
