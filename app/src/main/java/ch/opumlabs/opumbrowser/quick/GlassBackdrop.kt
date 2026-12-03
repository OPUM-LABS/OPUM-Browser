package ch.opumlabs.opumbrowser.quick

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainActivity

/**
 * The glass look on the start page's picture (home tiles, favourites): the blurred picture behind the element, placed
 * where the picture is on the screen (it fills the screen), so the element looks like frosted glass over it
 * ([Glass]). Nothing while [on] is false; drawn again when the picture has finished loading ([Glass.pictureVersion]).
 */
@Composable
fun Modifier.glassBackdrop(on: Boolean): Modifier {
    if (!on) return this
    val context = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val loaded = Glass.pictureVersion.intValue
    val screenW = MainActivity.screenWidth
    val screenH = MainActivity.screenHeight
    if (screenW == 0 || screenH == 0) return this
    val blurred = Glass.blurredOf(ImageUtil.backupBitmap(context, screenW > screenH)) ?: return this
    val image = remember(blurred) { blurred.asImageBitmap() }
    var spot by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { spot = it.positionInWindow() }
        .drawBehind {
            drawImage(
                image,
                dstOffset = IntOffset(-spot.x.toInt(), -spot.y.toInt()),
                dstSize = IntSize(screenW, screenH),
                filterQuality = FilterQuality.Low,
            )
        }
}

/**
 * The glass look behind the news page (owner, 2026-12-03): the start page's picture blurred and a little darkened, so
 * the page's title, tabs and articles read on any picture. Placed where the picture is on the screen, like the bars'
 * frosted backdrop; drawn again when the picture has finished loading.
 */
class GlassPictureDrawable(private val view: android.view.View) : android.graphics.drawable.Drawable() {
    /** The page draws dark: the picture is darkened, else lightened (the light theme, 2026-12-03). */
    var dark = true
    private val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val spot = IntArray(2)
    private val from = android.graphics.Rect()
    private val to = android.graphics.RectF()

    override fun draw(canvas: android.graphics.Canvas) {
        val screenW = MainActivity.screenWidth
        val screenH = MainActivity.screenHeight
        val blurred = if (screenW > 0 && screenH > 0) Glass.blurredOf(ImageUtil.backupBitmap(view.context, screenW > screenH)) else null
        if (blurred == null) {
            Glass.redrawOnPicture(view)
            return
        }
        view.getLocationInWindow(spot)
        from.set(0, 0, blurred.width, blurred.height)
        to.set(-spot[0].toFloat(), -spot[1].toFloat(), (screenW - spot[0]).toFloat(), (screenH - spot[1]).toFloat())
        canvas.drawBitmap(blurred, from, to, paint)
        canvas.drawColor(if (dark) SHADE else LIGHT)
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT

    private companion object {
        /** Darkens the blurred picture a little: white text on a bright sky stayed hard to read. */
        const val SHADE = 0x4D000000
        /** Lightens it for dark text in the light theme. */
        const val LIGHT = 0x80FFFFFF.toInt()
    }
}
