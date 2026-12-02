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
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.main.MainConst
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import java.lang.Exception
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Drawing of one page's swipe shade and backdrop: the shade, wall and edge paints with their colours and alpha, and the backdrop picture (dark backdrop while a page is swiped or loading). Held by [WebNestView.shade].
 */
class PageShade(private val view: WebNestView) {
    var drawBackdrop: Boolean = false
    var shadeAlpha: Int = 0
    var shadePaint: Paint? = null
    var wallPaint: Paint? = null
    var edgePaint: Paint? = null
    var shadeColor: Int = 0
    var lastWallColor: Int = 0
    var edgeColor: Int = 0
    var backdropBitmap: Bitmap? = null
    var backdropPaint: Paint? = null
    var backdropLandscape: Boolean = false
    var drawBackdropOnce: Boolean = false

    private val wallColor: Int
        get() {
            if (ColorUtil.isDarkBars(view.startPage)) {
                return 0
            }
            return if (AppState.darkWeb) 0xFF000000.toInt() else -1
        }

    fun clearBackdropTask(): Runnable {
        return Runnable {
            if (drawBackdrop || drawBackdropOnce) {
                drawBackdrop = false
                drawBackdropOnce = false
                clearBackdrop()
                view.invalidate()
            }
        }
    }

    fun clearBackdrop() {
        backdropBitmap = null
        backdropPaint = null
    }

    fun updateShadeAlpha() {
        if (shadePaint == null || wallPaint == null || edgePaint == null) {
            return
        }
        val width = view.getWidth()
        if (width == 0) {
            shadeAlpha = 0
            return
        }
        var swipeOffset = view.swipeOffset
        if (!view.layoutRtl) {
            swipeOffset = width - swipeOffset
        }
        val alpha = ((swipeOffset / width) * 161.0f).toInt()
        shadeAlpha = alpha
        if (alpha != 0) {
            val color = if (AppState.darkWeb) 0xFF000000.toInt() else -1
            val wallColor = this.wallColor
            val edgeColor = shadeAlpha shl 24
            if (shadeColor != color) {
                shadeColor = color
                shadePaint?.setColor(color)
            }
            if (lastWallColor != wallColor) {
                lastWallColor = wallColor
                if (wallColor != 0) {
                    wallPaint?.setColor(wallColor)
                }
            }
            if (this.edgeColor != edgeColor) {
                this.edgeColor = edgeColor
                edgePaint?.setColor(edgeColor)
            }
        }
    }

    fun drawDarkBackdrop(canvas: Canvas?) {
        if (!ColorUtil.isDarkBars(view.startPage) || canvas == null) {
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
            backdropBitmap = ImageUtil.backupBitmap(view.getContext(), backdropLandscape)
            this.backdropBitmap = backdropBitmap
            if (!ImageUtil.isBitmapOk(backdropBitmap)) {
                view.runInBackground(backupBitmapCopyTask())
                return
            }
        }
        val parentView = view.getParent()
        if (parentView == null) return
        val parent = parentView.parent ?: return
        var width = view.swipeOffset
        if (width <= 0.0f) {
            width = 0.0f
        } else if (view.layoutRtl) {
            width -= view.getWidth().toFloat()
        }
        val scaleX = screenWidth.toFloat() / backdropBitmap.width
        val height = screenHeight.toFloat() / backdropBitmap.height
        canvas.save()
        if (width > 0.0f) {
            canvas.clipRect(width, 0.0f, view.getWidth().toFloat(), view.getHeight().toFloat())
        }
        val webLand = TtsSettings.webLand.value
        if (webLand != 0 && screenWidth > screenHeight) {
            width -= webLand.toFloat()
        }
        if (MainConst.isApi30) {
            width -= MainActivity.leftInset.toFloat()
        }
        var translationY = 0.0f - (parent as View).translationY
        if (BrowserSettings.showStatus.value) {
            translationY -= MainSettings.statusHeight.value.toFloat()
        }
        if (BrowserSettings.fixTop.value) {
            translationY -= topBarHeight().toFloat()
        }
        if (TtsSettings.handMode.value) {
            translationY -= WebViewActivity.Zn.toFloat()
        }
        canvas.translate(width, translationY)
        canvas.scale(scaleX, height)
        try {
            canvas.drawBitmap(backdropBitmap, 0.0f, 0.0f, paint)
        } catch (e: Exception) {
            AppLog.skipped("WebNestView.drawDarkBackdrop", e)
        }
        canvas.restore()
    }

    fun ensureShadePaints() {
        if (this.shadePaint == null) {
            val paint = Paint()
            this.shadePaint = paint
            paint.style = Paint.Style.FILL
        }
        if (wallPaint == null) {
            val shadePaint = Paint()
            wallPaint = shadePaint
            shadePaint.style = Paint.Style.FILL
        }
        if (this.edgePaint == null) {
            val edgePaint = Paint()
            this.edgePaint = edgePaint
            edgePaint.style = Paint.Style.FILL
        }
    }

    private fun backupBitmapCopyTask(): Runnable {
        return Runnable {
            backdropBitmap = ImageUtil.backupBitmapCopy(view.context, backdropLandscape)
        }
    }
}
