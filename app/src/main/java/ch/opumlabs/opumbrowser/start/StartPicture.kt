package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The start page's background picture (the picture of the day or the user's own), drawn as the screen's picture:
 * placed where the page sits on the screen, so it lines up with the status bar strip and the bars' glass. Used by the
 * browser's start page ([StartPageHost]) and the SSH start screen (2026-12-06).
 */
object StartPicture {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    /**
     * Draws the picture into [canvas] for a page whose top left corner is at ([x], [y]) in the window. False when it is
     * not read yet: [ImageUtil.backupBitmapCopy] reads it (see [load]).
     */
    fun draw(canvas: Canvas, context: Context, x: Float, y: Float): Boolean {
        val screenWidth = MainActivity.screenWidth
        val screenHeight = MainActivity.screenHeight
        if (screenWidth == 0 || screenHeight == 0) return true
        val picture = ImageUtil.backupBitmap(context, screenWidth > screenHeight)
        if (!ImageUtil.isBitmapOk(picture)) return false
        canvas.save()
        canvas.translate(-x, -y)
        canvas.scale(screenWidth.toFloat() / picture.width, screenHeight.toFloat() / picture.height)
        try {
            canvas.drawBitmap(picture, 0f, 0f, paint)
        } catch (e: Exception) {
            AppLog.skipped("StartPicture.draw", e)
        }
        canvas.restore()
        return true
    }

    /** As [draw], the picture blurred (the glass of the bars over the start page). */
    fun drawBlurred(canvas: Canvas, context: Context, x: Float, y: Float) {
        val screenWidth = MainActivity.screenWidth
        val screenHeight = MainActivity.screenHeight
        if (screenWidth == 0 || screenHeight == 0) return
        val blurred = Glass.blurredOf(ImageUtil.backupBitmap(context, screenWidth > screenHeight)) ?: return
        canvas.save()
        canvas.translate(-x, -y)
        canvas.scale(screenWidth.toFloat() / blurred.width, screenHeight.toFloat() / blurred.height)
        try {
            canvas.drawBitmap(blurred, 0f, 0f, paint)
        } catch (e: Exception) {
            AppLog.skipped("StartPicture.drawBlurred", e)
        }
        canvas.restore()
    }

    /** Reads the picture for the screen's current orientation (on a background thread). */
    fun load(context: Context) {
        val screenWidth = MainActivity.screenWidth
        val screenHeight = MainActivity.screenHeight
        ImageUtil.backupBitmapCopy(context.applicationContext, screenWidth > screenHeight)
    }
}

/**
 * The start page's picture behind [content] (Compose), when [shown]. It is read once if needed and drawn again when
 * a new one is read ([Glass.pictureVersion]).
 */
@Composable
fun StartPictureBox(shown: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val at = remember { floatArrayOf(0f, 0f) }
    LaunchedEffect(shown) {
        if (shown) withContext(Dispatchers.IO) {
            try { StartPicture.load(context) } catch (e: Exception) { AppLog.skipped("StartPictureBox.load", e) }
            Glass.pictureVersion.intValue++
        }
    }
    Box(
        modifier.fillMaxSize()
            .onGloballyPositioned { val p: Offset = it.positionInWindow(); at[0] = p.x; at[1] = p.y }
            .drawBehind {
                if (!shown) return@drawBehind
                @Suppress("UNUSED_VARIABLE") val version = Glass.pictureVersion.intValue
                drawIntoCanvas { StartPicture.draw(it.nativeCanvas, context, at[0], at[1]) }
            },
    ) { content() }
}
