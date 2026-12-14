package ch.opumlabs.opumbrowser.ui.viewer

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.webkit.URLUtil
import java.io.ByteArrayOutputStream
import java.io.InputStream
import ch.opumlabs.opumbrowser.main.StreamUtil

/**
 * Reads a picture for the Compose image screens: a file path, content URI or web address (`path`, with the page it came
 * from as `referer`) or an intent data [uri]. Large pictures are sampled down to about 16 megapixels and the EXIF
 * orientation is applied. Call it off the main thread; returns null when the source cannot be read or decoded.
 */
object ImageSource {

    fun load(context: Context, path: String?, uri: Uri?, referer: String?, maxPixels: Long = 0): Bitmap? {
        return try {
            val bytes = bytes(context, path, uri, referer) ?: return null
            if (maxPixels > 0) decodeLarge(bytes, maxPixels) ?: decode(bytes) else decode(bytes)
        } catch (_: Throwable) {
            null
        }
    }

    /** The raw bytes of the source, or null when it cannot be read. Call off the main thread. */
    fun bytes(context: Context, path: String?, uri: Uri?, referer: String?): ByteArray? {
        return try {
            val data = open(context, path, uri, referer)?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toByteArray()
            }
            if (data == null || data.isEmpty()) null else data
        } catch (_: Throwable) {
            null
        }
    }

    /** Decodes picture [bytes] (sampled to about 16 megapixels, EXIF orientation applied); null when not a picture. */
    fun decode(bytes: ByteArray): Bitmap? {
        try {
            val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while ((bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) > 16_000_000L) sample *= 2
            val options = BitmapFactory.Options().also { it.inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return decodeSvg(bytes)
            return upright(decoded, bytes)
        } catch (_: Throwable) {
            return null
        }
    }

    /**
     * Decodes as many pixels as [maxPixels] allows, not only a half or a quarter of them: for pictures that are saved
     * again. Null when that does not work (too little memory, or not a picture BitmapFactory reads).
     */
    private fun decodeLarge(bytes: ByteArray, maxPixels: Long): Bitmap? = try {
        val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val (sample, scale) = sampling(bounds.outWidth, bounds.outHeight, maxPixels)
        val options = BitmapFactory.Options().also {
            it.inSampleSize = sample
            if (scale < 1f) {
                it.inScaled = true
                it.inDensity = 10_000
                it.inTargetDensity = (10_000 * scale).toInt()
            }
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.let {
            it.density = Bitmap.DENSITY_NONE
            upright(it, bytes)
        }
    } catch (_: Throwable) {
        null
    }

    /** The whole step (1, 2, 4, ...) and the rest (at most 1) that bring a picture down to [maxPixels]. */
    internal fun sampling(width: Int, height: Int, maxPixels: Long): Pair<Int, Float> {
        val pixels = width.toLong() * height
        if (pixels <= maxPixels) return 1 to 1f
        var sample = 1
        while (pixels / (4L * sample * sample) >= maxPixels) sample *= 2
        return sample to kotlin.math.sqrt(maxPixels * sample.toDouble() * sample / pixels).toFloat().coerceAtMost(1f)
    }

    /** How many pixels the image editor may open on this phone; below the 100 MB Android draws at once. */
    fun editorPixels(context: Context): Long {
        val info = android.app.ActivityManager.MemoryInfo()
        context.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(info)
        return if (info.totalMem > 5_000_000_000L) 24_000_000L else 16_000_000L
    }

    /** Marks a picture without any see-through pixel as opaque, so that it can be saved as a small JPEG. */
    fun dropUnusedAlpha(bitmap: Bitmap) {
        if (!bitmap.hasAlpha()) return
        val rows = (65536 / bitmap.width).coerceIn(1, 64)
        val pixels = IntArray(bitmap.width * rows)
        for (top in 0 until bitmap.height step rows) {
            val count = minOf(rows, bitmap.height - top)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, top, bitmap.width, count)
            for (i in 0 until count * bitmap.width) if (pixels[i] ushr 24 != 255) return
        }
        bitmap.setHasAlpha(false)
    }

    /** [bitmap] turned the way its EXIF data says. */
    private fun upright(bitmap: Bitmap, bytes: ByteArray): Bitmap {
        var decoded = bitmap
        val matrix = Matrix()
        try {
            val exif = ExifInterface(bytes.inputStream())
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            }
        } catch (e: Exception) {
            AppLog.skipped("ImageSource.decode", e)
        }
        if (!matrix.isIdentity) {
            decoded = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        }
        return decoded
    }

    /**
     * Renders an SVG (which BitmapFactory cannot read) at its own size, scaled so the long side is at least 1024 px and
     * at most 4096 px; null when the bytes are not an SVG either.
     */
    private fun decodeSvg(bytes: ByteArray): Bitmap? {
        return try {
            val svg = com.caverock.androidsvg.SVG.getFromInputStream(bytes.inputStream())
            val box = svg.documentViewBox
            var w = if (svg.documentWidth > 0) svg.documentWidth else box?.width() ?: 0f
            var h = if (svg.documentHeight > 0) svg.documentHeight else box?.height() ?: 0f
            if (w <= 0f || h <= 0f) { w = 1024f; h = 1024f }
            val scale = (1024f / maxOf(w, h)).coerceAtLeast(1f).coerceAtMost(4096f / maxOf(w, h))
            val bw = (w * scale).toInt().coerceAtLeast(1)
            val bh = (h * scale).toInt().coerceAtLeast(1)
            svg.documentWidth = bw.toFloat()
            svg.documentHeight = bh.toFloat()
            if (box == null) svg.setDocumentViewBox(0f, 0f, w, h)
            val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            svg.renderToCanvas(android.graphics.Canvas(bitmap))
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    private fun open(context: Context, path: String?, uri: Uri?, referer: String?): InputStream? {
        if (!path.isNullOrEmpty()) {
            if (URLUtil.isNetworkUrl(path)) {
                val connection = StreamUtil.openHttpConnection(0, 0, context.applicationContext, path, referer, true)
                return if (connection != null && connection.responseCode == 200) connection.inputStream else null
            }
            return StreamUtil.openUriInput(context.applicationContext, path)
        }
        return uri?.let { context.contentResolver.openInputStream(it) }
    }
}
