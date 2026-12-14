package ch.opumlabs.opumbrowser.editor

import ch.opumlabs.opumbrowser.R
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** The effects of the image editor; [both]: the strength goes from -100 to 100, otherwise from 0 to 100. */
enum class PhotoLook(val title: Int, val start: Int, val both: Boolean = false) {
    NONE(R.string.original, 0),
    AUTO(R.string.look_auto, 100),
    BRIGHTNESS(R.string.brightness, 40, true),
    CONTRAST(R.string.look_contrast, 40, true),
    SATURATION(R.string.look_saturation, 50, true),
    TEMPERATURE(R.string.look_temperature, 50, true),
    FILL_LIGHT(R.string.look_fill_light, 60),
    SHARPEN(R.string.look_sharpen, 50),
    GRAY(R.string.look_gray, 100),
    SEPIA(R.string.look_sepia, 100),
    DUOTONE(R.string.look_duotone, 100),
    CROSS(R.string.look_cross, 100),
    LOMO(R.string.look_lomo, 100),
    DOCUMENTARY(R.string.look_documentary, 100),
    NEGATIVE(R.string.look_negative, 100),
    POSTERIZE(R.string.look_posterize, 60),
    TINT(R.string.look_tint, 50),
    GRAIN(R.string.look_grain, 50),
    VIGNETTE(R.string.look_vignette, 60),
    FISH_EYE(R.string.look_fish_eye, 50),
}

/**
 * How one pixel changes: [matrix] (3 rows of r, g, b, offset), then [curves], [grain] and [vignette]; [mix] blends the
 * result with the picture. Plain arithmetic, so it works for every picture size and can be tested without a phone.
 */
class LookPlan(
    val matrix: FloatArray? = null,
    val curves: Array<IntArray>? = null,
    val grain: Float = 0f,
    val vignette: Float = 0f,
    val mix: Float = 1f,
) {
    private val shade = if (vignette > 0f) IntArray(1025) {
        // squared distance from the centre, 1024 = the corner
        val t = ((it / 1024f - 0.12f) / 0.88f).coerceIn(0f, 1f)
        (256 * (1f - vignette * 0.9f * t * t * (3 - 2 * t))).roundToInt()
    } else null

    /**
     * Changes [pixels]: [rows] rows of [width] pixels, the first one being row [firstRow] of a picture [height] high. [offset]
     * is where they start in the array.
     */
    fun apply(pixels: IntArray, offset: Int, width: Int, firstRow: Int, rows: Int, height: Int) {
        val blend = (mix * 256).roundToInt()
        val cell = maxOf(1, minOf(width, height) / 900)
        val m = matrix
        val c = curves
        var i = offset
        for (row in firstRow until firstRow + rows) {
            val dy = if (height < 2) 0f else (2f * row / (height - 1) - 1f)
            val dy2 = dy * dy
            for (col in 0 until width) {
                val p = pixels[i]
                val r0 = p shr 16 and 255
                val g0 = p shr 8 and 255
                val b0 = p and 255
                var r = r0
                var g = g0
                var b = b0
                if (m != null) {
                    r = limit((m[0] * r0 + m[1] * g0 + m[2] * b0 + m[3]).toInt())
                    g = limit((m[4] * r0 + m[5] * g0 + m[6] * b0 + m[7]).toInt())
                    b = limit((m[8] * r0 + m[9] * g0 + m[10] * b0 + m[11]).toInt())
                }
                if (c != null) { r = c[0][r]; g = c[1][g]; b = c[2][b] }
                if (grain > 0f) {
                    val n = (noise(col / cell, row / cell) * grain).toInt()
                    r = limit(r + n); g = limit(g + n); b = limit(b + n)
                }
                if (shade != null) {
                    val dx = if (width < 2) 0f else (2f * col / (width - 1) - 1f)
                    val s = shade[((dx * dx + dy2) * 512f).toInt().coerceAtMost(1024)]
                    r = r * s shr 8; g = g * s shr 8; b = b * s shr 8
                }
                if (blend != 256) {
                    r = r0 + ((r - r0) * blend shr 8)
                    g = g0 + ((g - g0) * blend shr 8)
                    b = b0 + ((b - b0) * blend shr 8)
                }
                pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
                i++
            }
        }
    }

    companion object {
        private fun limit(v: Int) = if (v < 0) 0 else if (v > 255) 255 else v

        /** Same value for the same place, -64..64. */
        private fun noise(x: Int, y: Int): Float {
            var h = x * 374761393 + y * 668265263
            h = (h xor (h ushr 13)) * 1274126177
            return ((h ushr 16) and 0xFFFF) / 512f - 64f
        }

        private fun curve(f: (Float) -> Float) = IntArray(256) { (f(it / 255f) * 255f).roundToInt().coerceIn(0, 255) }
        private fun same(curve: IntArray) = arrayOf(curve, curve, curve)
        private fun bend(v: Float) = v * v * (3 - 2 * v)
        private fun saturate(s: Float): FloatArray {
            val r = 0.299f * (1 - s)
            val g = 0.587f * (1 - s)
            val b = 0.114f * (1 - s)
            return floatArrayOf(r + s, g, b, 0f, r, g + s, b, 0f, r, g, b + s, 0f)
        }

        /** From [dark] to [light] by how bright a pixel is. */
        private fun tones(dark: Int, light: Int) = FloatArray(12).also { m ->
            for (row in 0..2) {
                val shift = 16 - 8 * row
                val from = dark shr shift and 255
                val span = ((light shr shift and 255) - from) / 255f
                m[row * 4] = 0.299f * span
                m[row * 4 + 1] = 0.587f * span
                m[row * 4 + 2] = 0.114f * span
                m[row * 4 + 3] = from.toFloat()
            }
        }

        /** The plan for [look] at [strength]; null for the looks that move pixels (sharpen, fish eye) and for none. */
        fun of(look: PhotoLook, strength: Int, histogram: IntArray?): LookPlan? {
            val s = abs(strength) / 100f
            val up = strength >= 0
            return when (look) {
                PhotoLook.NONE, PhotoLook.SHARPEN, PhotoLook.FISH_EYE -> null
                PhotoLook.AUTO -> {
                    val (low, high) = range(histogram)
                    LookPlan(curves = same(curve { (it - low) / (high - low) }), mix = s)
                }
                PhotoLook.BRIGHTNESS -> {
                    val power = if (up) 1f / (1 + 1.5f * s) else 1 + 1.5f * s
                    LookPlan(curves = same(curve { it.pow(power) }))
                }
                PhotoLook.CONTRAST -> {
                    val k = if (up) 1 + s else 1 - 0.7f * s
                    LookPlan(curves = same(curve { (it - 0.5f) * k + 0.5f }))
                }
                PhotoLook.SATURATION -> LookPlan(matrix = saturate(if (up) 1 + s else 1 - s))
                PhotoLook.TEMPERATURE -> {
                    val t = if (up) s else -s
                    LookPlan(matrix = floatArrayOf(1 + 0.28f * t, 0f, 0f, 0f, 0f, 1 + 0.04f * t, 0f, 0f, 0f, 0f, 1 - 0.32f * t, 0f))
                }
                PhotoLook.FILL_LIGHT -> LookPlan(curves = same(curve { it + 2f * s * it * (1 - it) * (1 - it) }))
                PhotoLook.GRAY -> LookPlan(matrix = saturate(0f), mix = s)
                PhotoLook.SEPIA -> LookPlan(
                    matrix = floatArrayOf(0.393f, 0.769f, 0.189f, 0f, 0.349f, 0.686f, 0.168f, 0f, 0.272f, 0.534f, 0.131f, 0f), mix = s,
                )
                PhotoLook.DUOTONE -> LookPlan(matrix = tones(0x1B2A49, 0xFFE08A), mix = s)
                PhotoLook.CROSS -> LookPlan(
                    curves = arrayOf(curve { 0.2f * it + 0.8f * bend(it) }, curve { 0.5f * it + 0.5f * bend(it) }, curve { 0.2f + 0.6f * it }), mix = s,
                )
                PhotoLook.LOMO -> LookPlan(matrix = saturate(1.25f), curves = same(curve { 0.4f * it + 0.6f * bend(it) }), vignette = 0.7f, mix = s)
                PhotoLook.DOCUMENTARY -> LookPlan(
                    matrix = saturate(0f), curves = same(curve { (it - 0.5f) * 1.2f + 0.52f }), grain = 0.35f, vignette = 0.5f, mix = s,
                )
                PhotoLook.NEGATIVE -> LookPlan(curves = same(curve { 1 - it }), mix = s)
                PhotoLook.POSTERIZE -> {
                    val steps = (16 - 13 * s).roundToInt() - 1
                    LookPlan(curves = same(curve { (it * steps).roundToInt() / steps.toFloat() }))
                }
                PhotoLook.TINT -> LookPlan(matrix = tones(0x200020, 0xFF7AE8), mix = s)
                PhotoLook.GRAIN -> LookPlan(grain = s)
                PhotoLook.VIGNETTE -> LookPlan(vignette = s)
            }
        }

        /** The darkest and brightest level that count (half a percent is ignored at both ends), 0..1. */
        internal fun range(histogram: IntArray?): Pair<Float, Float> {
            val total = histogram?.sum() ?: 0
            if (histogram == null || total == 0) return 0f to 1f
            val skip = total / 200
            var low = 0
            var sum = histogram[0]
            while (low < 255 && sum <= skip) sum += histogram[++low]
            var high = 255
            sum = histogram[255]
            while (high > 0 && sum <= skip) sum += histogram[--high]
            // an almost empty range (one flat colour) is left alone
            return if (high - low < 24) 0f to 1f else low / 255f to high / 255f
        }

        /**
         * Sharpens [rows] rows. [source] holds them with [reach] more rows above and below; the result goes to [out].
         * [amount] 0..1; neighbours are [reach] pixels away, so big pictures get sharper as visibly as small ones.
         */
        fun sharpen(source: IntArray, out: IntArray, width: Int, rows: Int, reach: Int, amount: Float) {
            val k = (amount * 1.5f * 64).roundToInt()
            for (row in 0 until rows) {
                val line = (row + reach) * width
                for (col in 0 until width) {
                    val p = source[line + col]
                    val a = source[line + maxOf(0, col - reach)]
                    val b = source[line + minOf(width - 1, col + reach)]
                    val c = source[line + col - reach * width]
                    val d = source[line + col + reach * width]
                    var result = p and 0xFF000000.toInt()
                    var shift = 16
                    while (shift >= 0) {
                        val v = p shr shift and 255
                        val around = (a shr shift and 255) + (b shr shift and 255) + (c shr shift and 255) + (d shr shift and 255)
                        result = result or (limit(v + ((4 * v - around) * k shr 8)) shl shift)
                        shift -= 8
                    }
                    out[row * width + col] = result
                }
            }
        }
    }
}
