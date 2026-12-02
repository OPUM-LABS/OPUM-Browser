package ch.opumlabs.opumbrowser.main

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.InputStream

object BitmapUtil {
    @JvmStatic
    fun decodeBytes(bytes: ByteArray?, size: Int): Bitmap? {
        try {
            return BitmapFactory.decodeByteArray(bytes, 0, size)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun decodeBytesWith(bytes: ByteArray?, size: Int, options: BitmapFactory.Options?): Bitmap? {
        try {
            return BitmapFactory.decodeByteArray(bytes, 0, size, options)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun decodeFile(path: String?): Bitmap? {
        try {
            return BitmapFactory.decodeFile(path)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun decodeResource(resources: Resources?, baselineSearchYoutube: Int): Bitmap? {
        try {
            return BitmapFactory.decodeResource(resources, baselineSearchYoutube)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }

    @JvmStatic
    fun decodeStream(inputStream: InputStream?, options: BitmapFactory.Options?): Bitmap? {
        try {
            return BitmapFactory.decodeStream(inputStream, null, options)
        } catch (_: Exception) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
    }
}
