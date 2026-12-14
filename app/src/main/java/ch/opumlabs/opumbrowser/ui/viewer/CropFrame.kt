package ch.opumlabs.opumbrowser.ui.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** The crop rectangle, shared by the crop screen and the image editor: which part is held, how it moves, how it looks. */
enum class CropGrip { NONE, MOVE, LEFT, TOP, RIGHT, BOTTOM, TL, TR, BL, BR }

/** The part of the frame [box] under ([x], [y]); [edges]: single sides can be held too (not with a fixed shape). */
fun cropGripAt(box: Rect, x: Float, y: Float, slop: Float, edges: Boolean): CropGrip {
    if (x < box.left - slop || x > box.right + slop || y < box.top - slop || y > box.bottom + slop) return CropGrip.NONE
    // on a narrow frame both sides are near: the closer one counts
    val left = abs(x - box.left) <= abs(x - box.right)
    val top = abs(y - box.top) <= abs(y - box.bottom)
    val nearX = abs(x - if (left) box.left else box.right) <= slop
    val nearY = abs(y - if (top) box.top else box.bottom) <= slop
    return when {
        nearX && nearY -> if (top) { if (left) CropGrip.TL else CropGrip.TR } else { if (left) CropGrip.BL else CropGrip.BR }
        edges && nearX -> if (left) CropGrip.LEFT else CropGrip.RIGHT
        edges && nearY -> if (top) CropGrip.TOP else CropGrip.BOTTOM
        box.contains(Offset(x, y)) -> CropGrip.MOVE
        else -> CropGrip.NONE
    }
}

/**
 * [crop] after [grip] moved by ([dx], [dy]), inside a picture of [width] × [height]. [ratio] (width / height, 0 = free) is
 * kept by the corners. No side gets shorter than [least], or than half the picture when that is smaller.
 */
fun dragCrop(crop: Rect, grip: CropGrip, dx: Float, dy: Float, width: Float, height: Float, least: Float, ratio: Float): Rect {
    val min = minOf(least, width / 2, height / 2)
    fun low(v: Float, end: Float) = v.coerceIn(0f, maxOf(0f, end - min))
    fun high(v: Float, start: Float, end: Float) = v.coerceIn(minOf(end, start + min), end)
    return when (grip) {
        CropGrip.NONE -> crop
        CropGrip.MOVE -> {
            val left = (crop.left + dx).coerceIn(0f, maxOf(0f, width - crop.width))
            val top = (crop.top + dy).coerceIn(0f, maxOf(0f, height - crop.height))
            Rect(left, top, left + crop.width, top + crop.height)
        }
        CropGrip.LEFT -> crop.copy(left = low(crop.left + dx, crop.right))
        CropGrip.RIGHT -> crop.copy(right = high(crop.right + dx, crop.left, width))
        CropGrip.TOP -> crop.copy(top = low(crop.top + dy, crop.bottom))
        CropGrip.BOTTOM -> crop.copy(bottom = high(crop.bottom + dy, crop.top, height))
        else -> {
            val left = grip == CropGrip.TL || grip == CropGrip.BL
            val top = grip == CropGrip.TL || grip == CropGrip.TR
            if (ratio <= 0f) {
                Rect(
                    if (left) low(crop.left + dx, crop.right) else crop.left,
                    if (top) low(crop.top + dy, crop.bottom) else crop.top,
                    if (left) crop.right else high(crop.right + dx, crop.left, width),
                    if (top) crop.bottom else high(crop.bottom + dy, crop.top, height),
                )
            } else {
                // the opposite corner stays; the larger movement counts
                val sideways = if (left) -dx else dx
                val upright = (if (top) -dy else dy) * ratio
                val grow = if (abs(sideways) > abs(upright)) sideways else upright
                val x = if (left) crop.right else crop.left
                val y = if (top) crop.bottom else crop.top
                val room = minOf(if (left) x else width - x, (if (top) y else height - y) * ratio)
                val w = (crop.width + grow).coerceAtLeast(min * maxOf(1f, ratio)).coerceAtMost(room)
                val h = w / ratio
                Rect(if (left) x - w else x, if (top) y - h else y, if (left) x else x + w, if (top) y else y + h)
            }
        }
    }
}

/** The largest frame of this [ratio] in the middle of the picture; all of it when [ratio] is 0. */
fun cropFor(width: Float, height: Float, ratio: Float): Rect {
    if (ratio <= 0f) return Rect(0f, 0f, width, height)
    val w = minOf(width, height * ratio)
    val h = w / ratio
    return Rect((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
}

/** The frame [box] on the picture [full] (both on the screen): darker around it, thirds, round corners to hold. */
fun DrawScope.drawCropFrame(box: Rect, full: Rect, accent: Color) {
    val dim = Color(0x99000000)
    drawRect(dim, full.topLeft, Size(full.width, box.top - full.top))
    drawRect(dim, Offset(full.left, box.bottom), Size(full.width, full.bottom - box.bottom))
    drawRect(dim, Offset(full.left, box.top), Size(box.left - full.left, box.height))
    drawRect(dim, Offset(box.right, box.top), Size(full.right - box.right, box.height))
    drawRect(Color.White, box.topLeft, box.size, style = Stroke(2.dp.toPx()))
    val third = Color(0x66FFFFFF)
    for (index in 1..2) {
        drawLine(third, Offset(box.left + box.width * index / 3, box.top), Offset(box.left + box.width * index / 3, box.bottom), 1.dp.toPx())
        drawLine(third, Offset(box.left, box.top + box.height * index / 3), Offset(box.right, box.top + box.height * index / 3), 1.dp.toPx())
    }
    for (corner in listOf(box.topLeft, box.topRight, box.bottomLeft, box.bottomRight)) {
        drawCircle(accent, 9.dp.toPx(), corner)
        drawCircle(Color.White, 9.dp.toPx(), corner, style = Stroke(2.dp.toPx()))
    }
}
