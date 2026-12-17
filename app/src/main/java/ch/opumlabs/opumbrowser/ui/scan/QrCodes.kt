package ch.opumlabs.opumbrowser.ui.scan

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Reading QR codes from pictures, and what a code's text is. */
object QrCodes {

    /** The text of the QR code in [bitmap], null when there is none. Tried whole, then smaller (big photos are noisy). */
    fun read(bitmap: Bitmap): String? {
        var side = maxOf(bitmap.width, bitmap.height).coerceAtMost(2400)
        while (side >= 300) {
            val scale = side / maxOf(bitmap.width, bitmap.height).toFloat()
            val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val small = if (scale >= 1f) bitmap else Bitmap.createScaledBitmap(bitmap, width, height, true)
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            read(pixels, small.width, small.height)?.let { return it }
            side /= 2
        }
        return null
    }

    /** The text of the QR code in these [pixels] (also a light code on a dark ground). */
    fun read(pixels: IntArray, width: Int, height: Int): String? {
        val plain = RGBLuminanceSource(width, height, pixels)
        val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE))
        for (source in listOf(plain, plain.invert())) {
            for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
                val text = try { QRCodeReader().decode(BinaryBitmap(binarizer), hints).text } catch (_: Exception) { null }
                if (!text.isNullOrBlank()) return text.trim()
            }
        }
        return null
    }

    /** Whether [text] is a web address ("example.org" too); anything else is searched for. */
    fun isLink(text: String): Boolean =
        text.startsWith("http://", true) || text.startsWith("https://", true) || (!text.contains(' ') && WEB.matches(text))

    /** The site of a link as it is opened, for the result card. */
    fun host(link: String): String? {
        if (!isLink(link)) return null
        val rest = link.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        // the web engine reads "\" like "/", other address readers do not: which site opens is unclear, so no title
        if (rest.contains('\\')) return null
        // what stands before an @ only looks like the site
        return rest.substringAfterLast('@').lowercase().ifEmpty { null }
    }

    private val WEB = Regex("""[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?(\.[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?)*\.\p{L}{2,}(:\d{1,5})?([/?#]\S*)?""")
}
