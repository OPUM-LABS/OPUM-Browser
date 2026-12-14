package ch.opumlabs.opumbrowser.compress

import ch.opumlabs.opumbrowser.main.AppLog
import android.graphics.Color
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import java.io.File
import java.io.InputStream
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

class CompressUtilPdf(context: Context?, path: String?, referer: String?) : Compress(context, path, referer) {
    override fun load() {
        entryTotal = 0
        val pdfRendererY = openRenderer() ?: return
        try {
            entryTotal = pdfRendererY.pageCount
        } catch (e: Exception) {
            AppLog.skipped("CompressUtilPdf.load", e)
        }
        closeRenderer(pdfRendererY, null)
    }

    /** Draws page [index]: [thumb] small (48 dp, for strips and covers), else screen-sized (cropped to the content when the PDF setting says so). */
    fun renderPage(index: Int, entryTotal: Int, thumb: Boolean): Bitmap? {
        var pageOpenPage: PdfRenderer.Page?
        var bitmapCreateBitmap: Bitmap?
        val pdfRendererY: PdfRenderer? = if (index >= 0 && (entryTotal <= 0 || index < entryTotal)) openRenderer() else null
        if (pdfRendererY != null) {
            if (entryTotal == 0) {
                try {
                    if (index >= pdfRendererY.pageCount) {
                        Companion.closeRenderer(pdfRendererY, null)
                        return null
                    }
                } catch (_: Exception) {
                    Companion.closeRenderer(pdfRendererY, null)
                    return null
                }
            }
            try {
                pageOpenPage = pdfRendererY.openPage(index)
            } catch (_: Exception) {
                pageOpenPage = null
            }
            if (pageOpenPage == null) {
                Companion.closeRenderer(pdfRendererY, null)
                return null
            }
            val width = pageOpenPage.width
            val height = pageOpenPage.height
            if (width == 0 || height == 0) {
                Companion.closeRenderer(pdfRendererY, null)
                return null
            }
            var scale = 1.0f
            try {
                if (thumb) {
                    val dp48Px = MainApp.dp48
                    if (width > dp48Px || height > dp48Px) {
                        val thumbSize = dp48Px.toFloat()
                        scale = min(thumbSize / width, thumbSize / height)
                    }
                } else {
                    val point = ScreenUtil.screenPoint(context)
                    if (point != null) {
                        scale = min(point.x, point.y).toFloat() / min(width, height)
                    } else {
                        val maxTexture = ScreenUtil.maxTextureSize()
                        if (width > maxTexture || height > maxTexture) {
                            val maxSize = maxTexture.toFloat()
                            scale = min(maxSize / width, maxSize / height)
                        }
                    }
                }
                bitmapCreateBitmap = Bitmap.createBitmap(
                    (width * scale).toInt(),
                    (height * scale).toInt(),
                    Bitmap.Config.ARGB_8888
                )
            } catch (_: Exception) {
                bitmapCreateBitmap = null
            } catch (_: OutOfMemoryError) {
                bitmapCreateBitmap = null
            }
            if (!ImageUtil.isBitmapOk(bitmapCreateBitmap)) {
                Companion.closeRenderer(pdfRendererY, pageOpenPage)
                return null
            }
            try {
                bitmapCreateBitmap.eraseColor(Color.WHITE)
                pageOpenPage.render(bitmapCreateBitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            } catch (e: Exception) {
                AppLog.skipped("CompressUtilPdf.renderPage", e)
            }
            Companion.closeRenderer(pdfRendererY, pageOpenPage)
            var rectW: Rect? = if (thumb || !PdfSettings.crop.value) null else contentRect(bitmapCreateBitmap, 0, 0, 0, 0)
            if (thumb || !PdfSettings.crop.value || rectW == null) {
                return bitmapCreateBitmap
            }
            val contentBounds: Rect? =
                contentRect(bitmapCreateBitmap, rectW.left, rectW.top, rectW.right, rectW.bottom)
            if (contentBounds != null) {
                rectW = contentBounds
            }
            try {
                val bitmapWidth = bitmapCreateBitmap.width
                val bitmapHeight = bitmapCreateBitmap.height
                var cropWidth = bitmapWidth - (rectW.left + rectW.right)
                var cropHeight = bitmapHeight - (rectW.top + rectW.bottom)
                if (width > height) {
                    while (cropWidth <= cropHeight) {
                        var left = rectW.left
                        if (left > 0) {
                            left--
                            rectW.left = left
                        } else if (rectW.right <= 0) {
                            break
                        }
                        var right = rectW.right
                        if (right > 0) {
                            right--
                            rectW.right = right
                        }
                        cropWidth = bitmapWidth - (left + right)
                    }
                } else {
                    while (cropWidth > cropHeight) {
                        var top = rectW.top
                        if (top > 0) {
                            top--
                            rectW.top = top
                        } else if (rectW.bottom <= 0) {
                            break
                        }
                        var bottom = rectW.bottom
                        if (bottom > 0) {
                            bottom--
                            rectW.bottom = bottom
                        }
                        cropHeight = bitmapHeight - (top + bottom)
                    }
                }
                val cut = Bitmap.createBitmap(bitmapCreateBitmap, rectW.left, rectW.top, cropWidth, cropHeight)
                val shown = android.graphics.RectF(
                    rectW.left / bitmapWidth.toFloat(), rectW.top / bitmapHeight.toFloat(),
                    (rectW.left + cropWidth) / bitmapWidth.toFloat(), (rectW.top + cropHeight) / bitmapHeight.toFloat(),
                )
                cuts[index] = shown
                return cut
            } catch (e: Exception) {
                AppLog.skipped("CompressUtilPdf.renderPage", e)
            } catch (err: OutOfMemoryError) {
                AppLog.skipped("CompressUtilPdf.renderPage", err)
            }
        }
        return null
    }

    /** Which part of a page is shown when its margins are cut off (shares of the page); filled by [renderPage]. */
    private val cuts = java.util.concurrent.ConcurrentHashMap<Int, android.graphics.RectF>()

    /**
     * The part of page [index] between [left], [top], [right] and [bottom] (shares of the page as [renderPage] shows
     * it), [wide] pixels wide: what is on screen of a zoomed page, sharp.
     */
    fun renderPart(index: Int, left: Float, top: Float, right: Float, bottom: Float, wide: Int): Bitmap? {
        val renderer = openRenderer() ?: return null
        var page: PdfRenderer.Page? = null
        return try {
            page = renderer.openPage(index)
            val cut = (if (PdfSettings.crop.value) cuts[index] else null) ?: android.graphics.RectF(0f, 0f, 1f, 1f)
            val x = (cut.left + left * cut.width()) * page.width
            val y = (cut.top + top * cut.height()) * page.height
            val scale = wide / ((right - left) * cut.width() * page.width)
            val high = ((bottom - top) * cut.height() * page.height * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            val place = android.graphics.Matrix().apply { setTranslate(-x, -y); postScale(scale, scale) }
            page.render(bitmap, null, place, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        } catch (e: Exception) {
            AppLog.skipped("CompressUtilPdf.renderPart", e)
            null
        } catch (e: OutOfMemoryError) {
            AppLog.skipped("CompressUtilPdf.renderPart", e)
            null
        } finally {
            closeRenderer(renderer, page)
        }
    }

    fun openRenderer(): PdfRenderer? {
        if (path.isNullOrEmpty()) {
            return null
        }
        if (realFilePath.isNullOrEmpty()) {
            realFilePath = CompressUtil.realPath(context, path)
        }
        val real = realFilePath ?: return null
        try {
            return PdfRenderer(ParcelFileDescriptor.open(File(real), ParcelFileDescriptor.MODE_READ_ONLY))
        } catch (_: Exception) {
            return null
        }
    }

    override fun albumCount(): Int {
        val context = this.context ?: return 0
        return DataPdf.instance(context).pathCount()
    }

    override fun albumIndexOf(name: String?): Int {
        val context = this.context ?: return 0
        return DataPdf.instance(context).indexOfPath(name)
    }

    override fun albumItemAt(index: Int): ChildItem? {
        val context = this.context ?: return null
        return DataPdf.instance(context).itemAt(index)
    }

    override fun albumItems(): MutableList<ChildItem?>? {
        val context = this.context ?: return null
        return DataPdf.instance(context).items
    }

    override fun indexOfName(name: String?): Int {
        val length = if (name.isNullOrEmpty() || path.isNullOrEmpty()) 0 else ((path?.length ?: 0) + 1)
        if (name.isNullOrEmpty() || path.isNullOrEmpty() || length >= name.length) {
            return -1
        }
        return TextFormat.parseIntSafe(name.substring(length))
    }

    override fun nameAt(index: Int): String? {
        if (path.isNullOrEmpty()) {
            return null
        }
        return path + "/" + index
    }

    override fun streamFor(name: String?): InputStream? {
        return ImageUtil.bitmapToStream(renderPage(indexOfName(name), entryTotal, false))
    }

    override fun bitmapAt(index: Int): Bitmap? {
        return renderPage(index, entryTotal, true)
    }

    /** The first page as a small picture (list covers). */
    override fun coverStream(): InputStream? {
        return ImageUtil.bitmapToStream(renderPage(0, 0, true))
    }

    companion object {
        @JvmStatic
        fun closeRenderer(pdfRenderer: PdfRenderer, page: PdfRenderer.Page?) {
            if (page != null) {
                try {
                    page.close()
                } catch (_: Exception) {
                }
            }
            try {
                pdfRenderer.close()
            } catch (_: Exception) {
            }
        }

        @JvmStatic
        fun contentRect(bitmap: Bitmap?, left: Int, top: Int, right: Int, bottom: Int): Rect? {
            if (!ImageUtil.isBitmapOk(bitmap)) {
                return null
            }
            try {
                val width = bitmap.width
                val height = bitmap.height
                val pixel = bitmap.getPixel(left, top)
                var c = '\u0010'
                var index = left
                var leftMargin = index
                var stepY = 16
                loop0@ while (index < width / 2) {
                    var rowY = stepY + top
                    while (rowY < height - bottom) {
                        if (pixel != bitmap.getPixel(index, rowY)) {
                            break@loop0
                        }
                        rowY += 16
                    }
                    stepY = (stepY + 2) / 16
                    leftMargin++
                    index++
                }
                val topPixel = bitmap.getPixel(left, top)
                var topY = top
                var topMargin = topY
                var stepX = 16
                loop2@ while (topY < height / 2) {
                    var colX = stepX + left
                    while (colX < width - right) {
                        if (topPixel != bitmap.getPixel(colX, topY)) {
                            break@loop2
                        }
                        colX += 16
                    }
                    stepX = (stepX + 2) / 16
                    topMargin++
                    topY++
                }
                var rightValue = (width - 1) - right
                val rightPixel = bitmap.getPixel(rightValue, top)
                var rightMargin = right
                var rightStepY = 16
                loop4@ while (rightValue > width / 2) {
                    var rightRowY = rightStepY + top
                    while (rightRowY < height - bottom) {
                        if (rightPixel != bitmap.getPixel(rightValue, rightRowY)) {
                            break@loop4
                        }
                        rightRowY += 16
                    }
                    rightStepY = (rightStepY + 2) / 16
                    rightMargin++
                    rightValue--
                }
                var bottomValue = (height - 1) - bottom
                val bottomPixel = bitmap.getPixel(left, bottomValue)
                var bottomMargin = bottom
                var bottomStepX = 16
                loop6@ while (bottomValue > height / 2) {
                    val c2 = c
                    var bottomColX = bottomStepX + left
                    while (bottomColX < width - right) {
                        if (bottomPixel != bitmap.getPixel(bottomColX, bottomValue)) {
                            break@loop6
                        }
                        bottomColX += 16
                    }
                    bottomStepX = (bottomStepX + 2) / 16
                    bottomMargin++
                    bottomValue--
                    c = c2
                }
                if (leftMargin == left && topMargin == top && rightMargin == right && bottomMargin == bottom) {
                    return null
                }
                val cropHeight = height - (topMargin + bottomMargin)
                if ((width - (leftMargin + rightMargin)) + leftMargin > width || cropHeight + topMargin > height) {
                    return null
                }
                return Rect(leftMargin, topMargin, rightMargin, bottomMargin)
            } catch (_: Exception) {
                return null
            }
        }
    }
}
