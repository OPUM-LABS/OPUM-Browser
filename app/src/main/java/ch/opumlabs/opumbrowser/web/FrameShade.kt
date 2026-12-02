package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.ImageUtil.backupBitmapCopy
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.ImageUtil.backupBitmap
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.main.MainConst
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import java.lang.Exception
import kotlin.math.abs
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The dark shade and edge line drawn over the frame while a page or tab slides, and the backdrop picture behind it. Held by [WebNestFrame.shade].
 */
class FrameShade(private val frame: WebNestFrame) {
    var shadeAlpha: Int = 0
    var shadePaint: Paint? = null
    var edgePaint: Paint? = null
    var shadeColor: Int = 0
    var edgeColor: Int = 0
    var backdropBitmap: Bitmap? = null
    var backdropPaint: Paint? = null
    var backdropLandscape: Boolean = false

    private fun backupBitmapCopyTask(): Runnable {
        return Runnable {
            backdropBitmap = ImageUtil.backupBitmapCopy(frame.context, backdropLandscape)
        }
    }

    fun clearBackdropTask(): Runnable {
        return Runnable {
            if (frame.keepVisible) {
                frame.keepVisible = false
                clearBackdrop()
                frame.invalidate()
            }
        }
    }

    private val wallColor: Int
        get() {
            if (ColorUtil.isDarkBars(frame.darkBars)) {
                return 0
            }
            return if (AppState.darkWeb) 0xFF000000.toInt() else -1
        }

    fun ensureShadePaints() {
        if (this.shadePaint == null) {
            val shadePaint = Paint()
            this.shadePaint = shadePaint
            shadePaint.style = Paint.Style.FILL
        }
        if (this.edgePaint == null) {
            val edgePaint = Paint()
            this.edgePaint = edgePaint
            edgePaint.style = Paint.Style.FILL
        }
    }

    fun drawShade(fakeX: Float, direction: Int) {
        val shadePaint = this.shadePaint ?: return
        val edgePaint = this.edgePaint ?: return
        val extent = if (direction == 2) frame.height else frame.width
        if (extent == 0) {
            shadeAlpha = 0
            return
        }

        // How much of the page is still covered: direction 3 measures from the far edge,
        // a reversed swipe measures the offset itself.
        val size = extent.toFloat()
        val shade = when {
            direction == 3 -> size - abs(fakeX)
            direction != 2 && frame.swipeReverse -> fakeX
            else -> size - fakeX
        }

        shadeAlpha = (shade / extent * 161.0f).toInt()
        if (shadeAlpha == 0) return

        val wall = wallColor
        if (shadeColor != wall) {
            shadeColor = wall
            if (wall != 0) shadePaint.color = wall
        }
        val edge = shadeAlpha shl 24
        if (edgeColor != edge) {
            edgeColor = edge
            edgePaint.color = edge
        }
    }

    fun clearBackdrop() {
        backdropBitmap = null
        backdropPaint = null
    }

    fun drawBackdrop(canvas: Canvas?) {
        var shiftY: Float
        val width: Int
        if (!ColorUtil.isDarkBars(frame.darkBars) || canvas == null) {
            return
        }
        val screenWidth = MainActivity.screenWidth
        val screenHeight = MainActivity.screenHeight
        if (screenWidth == 0 || screenHeight == 0) {
            return
        }
        var paint = backdropPaint
        if (paint == null) {
            paint = Paint()
            backdropPaint = paint
        }
        var backdropBitmap = this.backdropBitmap
        if (!ImageUtil.isBitmapOk(backdropBitmap)) {
            backdropLandscape = screenWidth > screenHeight
            backdropBitmap = ImageUtil.backupBitmap(frame.getContext(), backdropLandscape)
            this.backdropBitmap = backdropBitmap
            if (!ImageUtil.isBitmapOk(backdropBitmap)) {
                frame.runInBackground(backupBitmapCopyTask())
                return
            }
        }
        val parent: Any = frame.getParent() ?: return
        var fakeX = frame.fakeX
        val swipeReverse = frame.swipeReverse
        if (fakeX > 0.0f) {
            if (swipeReverse) {
                width = frame.getWidth()
                fakeX -= width.toFloat()
            }
            shiftY = 0.0f
        } else {
            fakeX = frame.pageX
            if (fakeX <= 0.0f) {
                val pageY = frame.pageY
                if (pageY > 0.0f) {
                    shiftY = pageY
                    fakeX = 0.0f
                } else {
                    fakeX = frame.backShadeX
                    if (fakeX <= 0.0f && fakeX >= 0.0f) {
                        fakeX = 0.0f
                        shiftY = 0.0f
                    } else if (swipeReverse) {
                        fakeX = -fakeX
                    }
                }
            } else if (swipeReverse) {
                width = frame.getWidth()
                fakeX -= width.toFloat()
            }
            shiftY = 0.0f
        }
        val scaleX = screenWidth.toFloat() / backdropBitmap.width
        val height = screenHeight.toFloat() / backdropBitmap.height
        canvas.save()
        if (fakeX > 0.0f || shiftY > 0.0f) {
            canvas.clipRect(
                max(fakeX, 0.0f),
                max(shiftY, 0.0f),
                frame.getWidth().toFloat(),
                frame.getHeight().toFloat()
            )
        }
        val webLand = TtsSettings.webLand.value
        if (webLand != 0 && screenWidth > screenHeight) {
            fakeX -= webLand.toFloat()
        }
        if (MainConst.isApi30) {
            fakeX -= MainActivity.leftInset.toFloat()
        }
        var translationY = shiftY - (parent as View).translationY
        if (BrowserSettings.showStatus.value) {
            translationY -= MainSettings.statusHeight.value.toFloat()
        }
        if (BrowserSettings.fixTop.value) {
            translationY -= topBarHeight().toFloat()
        }
        if (TtsSettings.handMode.value) {
            translationY -= WebViewActivity.Zn.toFloat()
        }
        canvas.translate(fakeX, translationY)
        canvas.scale(scaleX, height)
        try {
            canvas.drawBitmap(backdropBitmap, 0.0f, 0.0f, paint)
        } catch (e: Exception) {
            AppLog.skipped("WebNestFrame.drawBackdrop", e)
        }
        canvas.restore()
    }
}
