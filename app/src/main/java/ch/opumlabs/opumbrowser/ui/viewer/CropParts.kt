package ch.opumlabs.opumbrowser.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlin.math.abs

// What the crop screen, the screenshot screen and the image editor share.

/** The bar above a picture being cut: close on the left, the action on the right (as in the image editor). */
@Composable
internal fun CropTopBar(action: String, ready: Boolean, onClose: () -> Unit, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Sym.Close, stringResource(R.string.close)) }
        Spacer(Modifier.weight(1f))
        FilledTonalButton(onClick = onDone, enabled = ready, modifier = Modifier.padding(end = 8.dp)) { Text(action) }
    }
}

/** The shapes of the frame: free, 1:1, 4:3, ... for a picture of [width] x [height]. */
@Composable
internal fun CropShapes(width: Int, height: Int, ratio: Float, modifier: Modifier = Modifier, onRatio: (Float) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(ratio == 0f, { onRatio(0f) }, { Text(stringResource(R.string.photo_free)) })
        for ((label, value) in cropRatios(width, height)) FilterChip(abs(ratio - value) < 0.001f, { onRatio(value) }, { Text(label) })
    }
}

/** The part of [bitmap] inside [crop], null when there is no memory for it. */
internal fun cutOut(bitmap: Bitmap, crop: Rect): Bitmap? = try {
    val left = crop.left.toInt().coerceIn(0, bitmap.width - 1)
    val top = crop.top.toInt().coerceIn(0, bitmap.height - 1)
    Bitmap.createBitmap(bitmap, left, top, crop.width.toInt().coerceIn(1, bitmap.width - left), crop.height.toInt().coerceIn(1, bitmap.height - top))
} catch (_: Throwable) {
    null
}

/** The picture with a dimmed surround, a rectangle to drag (corners, inside to move, edges while [ratio] is 0) and thirds guides. */
@Composable
internal fun CropCanvas(bitmap: Bitmap, crop: Rect, ratio: Float, onCrop: (Rect) -> Unit, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var grip by remember { mutableStateOf(CropGrip.NONE) }
    val accent = MaterialTheme.colorScheme.primary
    // fit-center of the bitmap in the canvas
    val scale = if (size.width == 0) 1f else minOf(size.width / bitmap.width.toFloat(), size.height / bitmap.height.toFloat())
    val originX = (size.width - bitmap.width * scale) / 2f
    val originY = (size.height - bitmap.height * scale) / 2f
    var current by remember(bitmap) { mutableStateOf(crop) }
    current = crop

    // a corner at the edge of the screen is pulled, not the back gesture
    val near = with(LocalDensity.current) { 28.dp.toPx() }
    val corners = listOf<(Rect) -> Offset>({ it.topLeft }, { it.topRight }, { it.bottomLeft }, { it.bottomRight })
        .fold<_, Modifier>(Modifier) { all, corner ->
            all.systemGestureExclusion { _ -> Rect(corner(Rect(Offset(originX, originY) + crop.topLeft * scale, crop.size * scale)), near) }
        }

    Canvas(
        modifier.then(corners).onSizeChanged { size = it }.pointerInput(bitmap, size, ratio) {
            val slop = 28.dp.toPx()
            val minSide = 48.dp.toPx() / scale
            detectDragGestures(
                onDragStart = { start ->
                    val box = Rect(originX + current.left * scale, originY + current.top * scale, originX + current.right * scale, originY + current.bottom * scale)
                    grip = cropGripAt(box, start.x, start.y, slop, ratio <= 0f)
                },
                onDragEnd = { grip = CropGrip.NONE },
                onDragCancel = { grip = CropGrip.NONE },
            ) { change, drag ->
                if (grip == CropGrip.NONE) return@detectDragGestures
                change.consume()
                current = dragCrop(
                    current, grip, drag.x / scale, drag.y / scale, bitmap.width.toFloat(), bitmap.height.toFloat(), minSide, ratio,
                )
                onCrop(current)
            }
        },
    ) {
        drawImage(
            image,
            dstOffset = IntOffset(originX.toInt(), originY.toInt()),
            dstSize = IntSize((bitmap.width * scale).toInt(), (bitmap.height * scale).toInt()),
        )
        val box = Rect(originX + crop.left * scale, originY + crop.top * scale, originX + crop.right * scale, originY + crop.bottom * scale)
        drawCropFrame(box, Rect(originX, originY, originX + bitmap.width * scale, originY + bitmap.height * scale), accent)
    }
}
