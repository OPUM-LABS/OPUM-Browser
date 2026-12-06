package ch.opumlabs.opumbrowser.main

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings

/**
 * The glass look (2026-12-02, owner's choice, Settings › Appearance › Theme): see-through bars with a light edge, a
 * blurred copy of the start page's picture behind the bars and tiles, and see-through pop-up menus. Off, everything
 * looks as before. Since 2026-12-03 (owner) a web page is blurred behind the bars too: the bar draws the page's part
 * under it again through a GPU blur (`MyBarFrame`), no copy. The window blur behind menus and dialogs was dropped the
 * same day: it made the menu open slowly on a Pixel 7.
 */
object Glass {
    /** The look is on (new installs: yes; installs from before keep the solid look). */
    fun on(): Boolean = BrowserSettings.glass.value

    /**
     * How see-through (%) a glass bar is at its transparency slider's 0 and 90 % (the tint never gets weaker than 60 %:
     * at 55 % a page's text showed through the address, 2026-12-03).
     */
    private const val LEAST = 15
    private const val MOST = 40

    /** The same over a blurred web page: the page's text is not readable through the blur, so more of it shows. */
    private const val BLURRED_LEAST = 35
    private const val BLURRED_MOST = 65

    /**
     * A bar in a colour (the colour theme on the bars): the same over a web page and over the start page's picture.
     * With the light / dark range a red bar was pale pink over a white page and deep red over the picture, and its
     * white icons were hard to read on the pink (owner, 2026-12-03), so it starts nearly solid (the slider's default, 0);
     * the slider's top end lets it go up to half see-through for those who want it (owner, 2026-12-05: 20 % at most was
     * too little).
     */
    private const val COLOURED_LEAST = 8
    private const val COLOURED_MOST = 50

    /**
     * The see-through percentage a bar uses for its slider value [alpha] (0–90): as set while glass is off; with glass
     * the slider spans [LEAST]..[MOST], so the bar is always a little see-through and stays readable on bright pages.
     * A [coloured] bar keeps its colour ([COLOURED_LEAST]..[COLOURED_MOST]) whatever is behind it.
     */
    fun barAlpha(alpha: Int, blurredPage: Boolean = false, coloured: Boolean = false): Int {
        val set = alpha.coerceIn(0, 90)
        if (!on()) return set
        if (coloured) return COLOURED_LEAST + set * (COLOURED_MOST - COLOURED_LEAST) / 90
        return if (blurredPage) BLURRED_LEAST + set * (BLURRED_MOST - BLURRED_LEAST) / 90 else LEAST + set * (MOST - LEAST) / 90
    }

    /**
     * How solid (0–1) the tint of a frosted card on the start page's picture (home tiles, favourites) is at the
     * transparency slider's [alpha] (0–90): the same slider as the bars (owner, 2026-12-06), from a nearly solid card at
     * 0 to clear glass at the top. The blurred picture behind it keeps the text readable.
     */
    fun cardTint(dark: Boolean, alpha: Int): Float {
        val solid = if (dark) 0.55f else 0.65f
        val clear = if (dark) 0.12f else 0.18f
        return solid - (solid - clear) * alpha.coerceIn(0, 90) / 90f
    }

    /**
     * How solid (0–1) a glass pop-up menu is at the transparency slider's [alpha] (0–90): only a little range, as there
     * is no blur behind a menu and the text under it shows through (owner, 2026-12-06; at 75 % the favourites' names
     * under the start page's menu were in the way). Dialogs, sheets and tips keep their fixed value for the same
     * reason.
     */
    fun menuOpacity(alpha: Int): Float = 0.92f - 0.08f * alpha.coerceIn(0, 90) / 90f

    /**
     * How solid (0–1) the start page's chips (News, bookmarks, + Tile) are on a picture at the transparency slider's
     * [alpha] (0–90): a small range like the menus, as they have no blur behind them and their text is on the photo.
     */
    fun chipOpacity(alpha: Int): Float = 0.6f - 0.15f * alpha.coerceIn(0, 90) / 90f

    /** The light edge of a glass bar or card: light on dark glass, a soft dark line on light glass. */
    fun edgeFor(barColor: Int): Int {
        val r = (barColor shr 16) and 0xFF
        val g = (barColor shr 8) and 0xFF
        val b = barColor and 0xFF
        val light = (0.299 * r + 0.587 * g + 0.114 * b) > 140
        return if (light) 0x1A000000 else 0x33FFFFFF
    }

    /** Blur radius (dp) of the page behind a bar on web pages: page text becomes a soft colour. */
    const val PAGE_BLUR_DP = 16f

    /** Width of the blurred copy (px): small, so blurring it costs nearly nothing and drawing it enlarged softens it more. */
    private const val SMALL = 120
    private const val RADIUS = 4

    /**
     * Bumped when the start page's picture has been read into the cache ([pictureLoaded]): Compose surfaces that read it
     * draw their frosted backdrop again. Main thread.
     */
    val pictureVersion = androidx.compose.runtime.mutableIntStateOf(0)

    /** Views that found no picture yet and are drawn again when it is there. Main thread. */
    private val waiting = ArrayList<java.lang.ref.WeakReference<android.view.View>>()

    /** [view] drew without the picture (still loading): it is drawn again once the picture is there. Main thread. */
    fun redrawOnPicture(view: android.view.View) {
        if (waiting.none { it.get() === view }) waiting.add(java.lang.ref.WeakReference(view))
    }

    /** The start page's picture is in the cache now (any thread): frosted surfaces drawn before it draw again. */
    fun pictureLoaded() {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            pictureVersion.intValue++
            val views = waiting.mapNotNull { it.get() }
            waiting.clear()
            views.forEach { it.invalidate() }
        }
    }

    private var blurredFrom: Bitmap? = null
    private var blurred: Bitmap? = null

    /**
     * A blurred copy of [source] (the start page's picture), made once per picture and kept; null while there is no
     * picture. Main thread (the bars and tiles draw with it).
     */
    fun blurredOf(source: Bitmap?): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) return null
        if (source === blurredFrom) blurred?.let { if (!it.isRecycled) return it }
        val made = try {
            blur(source)
        } catch (e: Throwable) {
            AppLog.skipped("Glass.blurredOf", e)
            null
        }
        blurredFrom = source
        blurred = made
        return made
    }

    /** Shrinks [source] to [SMALL] px wide and blurs it with three box passes (close to a Gaussian blur). */
    internal fun blur(source: Bitmap): Bitmap {
        val w = SMALL
        val h = (SMALL.toLong() * source.height / source.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(small).drawBitmap(source, Rect(0, 0, source.width, source.height), Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val temp = IntArray(w * h)
        repeat(3) {
            boxPass(pixels, temp, w, h, RADIUS, horizontal = true)
            boxPass(temp, pixels, w, h, RADIUS, horizontal = false)
        }
        small.setPixels(pixels, 0, w, 0, 0, w, h)
        return small
    }

    /** One box blur pass of [radius] along rows or columns, edges repeated. */
    internal fun boxPass(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val size = radius * 2 + 1
        for (line in 0 until lines) {
            fun at(i: Int): Int {
                val c = i.coerceIn(0, len - 1)
                return if (horizontal) line * w + c else c * w + line
            }
            var a = 0; var r = 0; var g = 0; var b = 0
            for (i in -radius..radius) {
                val p = src[at(i)]
                a += p ushr 24; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
            }
            for (i in 0 until len) {
                dst[at(i)] = ((a / size) shl 24) or ((r / size) shl 16) or ((g / size) shl 8) or (b / size)
                val out = src[at(i - radius)]
                val inn = src[at(i + radius + 1)]
                a += (inn ushr 24) - (out ushr 24)
                r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }
}
