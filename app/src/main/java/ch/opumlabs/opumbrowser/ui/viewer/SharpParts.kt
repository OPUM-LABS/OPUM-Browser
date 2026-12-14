package ch.opumlabs.opumbrowser.ui.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt

/**
 * The part of a page that is on screen, drawn again in as many pixels as it takes there: a page is kept at the screen's
 * size, so it got blurry when zoomed. [part] is the place in the page (0 to 1 each way).
 */
class SharpPart(val part: Rect, val bitmap: Bitmap)

object SharpParts {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Where a picture of [width] × [height] stands when it fits into [space]. */
    fun fitted(width: Int, height: Int, space: Size): Rect {
        val scale = minOf(space.width / width, space.height / height)
        val size = Size(width * scale, height * scale)
        return Rect(Offset((space.width - size.width) / 2, (space.height - size.height) / 2), size)
    }

    /** The part of [page] inside [window] (same coordinates), as shares of the page; null when none of it is. */
    fun inside(page: Rect, window: Rect): Rect? {
        if (page.width <= 0f || page.height <= 0f || !page.overlaps(window)) return null
        val seen = page.intersect(window)
        return Rect(
            ((seen.left - page.left) / page.width).coerceIn(0f, 1f), ((seen.top - page.top) / page.height).coerceIn(0f, 1f),
            ((seen.right - page.left) / page.width).coerceIn(0f, 1f), ((seen.bottom - page.top) / page.height).coerceIn(0f, 1f),
        ).takeIf { it.width > 0.001f && it.height > 0.001f }
    }

    /** [part] of the picture in [bytes], at least [wide] pixels wide when the picture has them. */
    fun ofPicture(bytes: ByteArray, part: Rect, wide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val area = android.graphics.Rect(
            (part.left * bounds.outWidth).toInt(), (part.top * bounds.outHeight).toInt(),
            (part.right * bounds.outWidth).roundToInt(), (part.bottom * bounds.outHeight).roundToInt(),
        )
        if (area.width() < 2 || area.height() < 2) return null
        var sample = 1
        while (area.width() / (sample * 2) >= wide) sample *= 2
        val decoder = BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
        return try {
            decoder.decodeRegion(area, BitmapFactory.Options().also { it.inSampleSize = sample })
        } finally {
            decoder.recycle()
        }
    }

    /** Draws [sharp] over the page at [page]. */
    fun DrawScope.drawSharp(sharp: SharpPart, page: Rect) {
        val to = RectF(
            page.left + sharp.part.left * page.width, page.top + sharp.part.top * page.height,
            page.left + sharp.part.right * page.width, page.top + sharp.part.bottom * page.height,
        )
        drawIntoCanvas { it.nativeCanvas.drawBitmap(sharp.bitmap, null, to, paint) }
    }
}
