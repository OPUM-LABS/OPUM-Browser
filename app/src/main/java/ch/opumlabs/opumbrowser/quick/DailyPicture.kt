package ch.opumlabs.opumbrowser.quick

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * A picture of the day as the start page's background (2026-12-02, owner's wish), set per mode like the own
 * background picture. It comes from Wikipedia's featured picture (mostly wide: phones held upright show its middle) or,
 * if the user chooses, from Bing's picture of the day, which comes in an upright size as well (Microsoft sees the IP
 * address; the settings say so). Once a day, when the browser comes back, the day's picture is fetched in a size that fills the
 * screen (Wikimedia's thumbnails, without their tracking parameters), cropped to the middle for portrait and landscape and
 * written where the own background picture lives (`FileNames.backupDirPath2`), so everything that shows that picture
 * shows this one. Choosing an own picture or "Not used" turns it off.
 */
object DailyPicture {
    private const val AGENT = "OPUM Browser"

    /** Wikimedia's thumbnail widths (other widths are made on demand and may be refused). */
    private val WIDTHS = intArrayOf(960, 1280, 1920, 3840)

    const val WIKIPEDIA = 0
    const val BING = 1

    /** Added to the name of the user's own background while the picture of the day is in its place. */
    private const val KEPT = ".own"

    fun source(): Int = if (BrowserSettings.dailyPictureSource.value == BING) BING else WIKIPEDIA

    /** Changes the source; both modes fetch their picture again. */
    fun setSource(context: Context?, source: Int) {
        if (source == source()) return
        BrowserSettings.edit(context) {
            set(BrowserSettings.dailyPictureSource, source)
            set(BrowserSettings.dailyPictureDay, "")
            set(BrowserSettings.dailyPictureDaySecret, "")
        }
    }

    /** On in the mode in use. */
    fun enabled(): Boolean =
        if (SyncSettings.secretMode.value) BrowserSettings.dailyPictureSecret.value else BrowserSettings.dailyPicture.value

    fun setEnabled(context: Context?, on: Boolean) {
        val secret = SyncSettings.secretMode.value
        if (on && !enabled() && context != null) keepOwn(context, secret)
        BrowserSettings.edit(context) {
            set(if (secret) BrowserSettings.dailyPictureSecret else BrowserSettings.dailyPicture, on)
            // a new start fetches the picture again
            set(if (secret) BrowserSettings.dailyPictureDaySecret else BrowserSettings.dailyPictureDay, "")
        }
    }

    /** A fetch is under way (the browser came back twice). */
    @Volatile
    var busy = false

    /** The background was taken away outside the browser screen (settings): it redraws when it comes back. */
    @Volatile
    var themeStale = false

    private fun hasBackground(secret: Boolean) = if (secret) BrowserSettings.quickBackSecret.value else BrowserSettings.quickBack.value

    /** The background files of the mode in use, portrait and landscape. */
    private fun files(context: Context, secret: Boolean): List<File> =
        listOf(false, true).mapNotNull { land -> FileNames.backupDirPath2(context, secret, land)?.let { File(it) } }

    private fun forgetCached(file: File) = try {
        ch.opumlabs.opumbrowser.glide.ImageCache.remove(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, file.path))
    } catch (e: Exception) {
        AppLog.skipped("DailyPicture.forgetCached", e)
    }

    /** Before the first picture of the day: puts the user's own background aside, so trying this out does not cost it. */
    private fun keepOwn(context: Context, secret: Boolean) = keepOwnFiles(files(context, secret), hasBackground(secret))

    /** Copies [files] next to themselves; without a background in use, what an earlier time left goes. */
    internal fun keepOwnFiles(files: List<File>, inUse: Boolean) {
        for (file in files) try {
            val kept = File(file.path + KEPT)
            kept.delete()
            if (inUse && file.exists()) file.copyTo(kept, overwrite = true)
        } catch (e: Exception) {
            AppLog.skipped("DailyPicture.keepOwnFiles", e)
        }
    }

    /** Puts the pictures of [keepOwnFiles] back in their place; false when there are none. */
    internal fun restoreOwnFiles(files: List<File>): Boolean {
        var found = false
        for (file in files) try {
            val kept = File(file.path + KEPT)
            if (!kept.exists()) continue
            file.delete()
            if (kept.renameTo(file)) found = true
        } catch (e: Exception) {
            AppLog.skipped("DailyPicture.restoreOwnFiles", e)
        }
        return found
    }

    /** Turned off in the settings: the user's own background comes back, without one the picture goes ("Not used"). */
    fun clear(context: Context) {
        val secret = SyncSettings.secretMode.value
        if (!hasBackground(secret)) return
        val files = files(context, secret)
        if (restoreOwnFiles(files)) {
            files.forEach { forgetCached(it) }
            themeStale = true
            return
        }
        ch.opumlabs.opumbrowser.pref.PrefWeb.saveQuickBack(context, false)
        themeStale = true
        ch.opumlabs.opumbrowser.main.Background.run(context) {
            for (file in files) {
                forgetCached(file)
                file.delete()
            }
        }
    }

    /** True when the mode in use wants a picture it does not have yet today. */
    fun due(): Boolean {
        if (!enabled()) return false
        val day = if (SyncSettings.secretMode.value) BrowserSettings.dailyPictureDaySecret.value else BrowserSettings.dailyPictureDay.value
        return day != LocalDate.now().toString()
    }

    /**
     * Blocking: fetches today's picture and writes the background files; true when they changed. [width] × [height] is
     * the screen in portrait.
     */
    fun refresh(context: Context, width: Int, height: Int): Boolean {
        if (!due()) return false
        val secret = SyncSettings.secretMode.value
        val today = LocalDate.now()
        // on a metered network a smaller picture will do (it is stretched a little)
        val metered = try {
            (context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
        } catch (_: Exception) {
            true
        }
        val long = max(width, height)
        // the pictures the portrait and the landscape crop are made from (often the same one)
        val (upright, wide) = (if (source() == BING) bing(long, metered) else wikipedia(today, long, metered)) ?: return false
        try {
            val portrait = FileNames.backupDirPath2(context, secret, false) ?: return false
            val landscape = FileNames.backupDirPath2(context, secret, true) ?: return false
            if (!write(crop(upright, min(width, height), long), portrait)) return false
            write(crop(wide, long, min(width, height)), landscape)
            files(context, secret).forEach { forgetCached(it) }
        } finally {
            upright.recycle()
            wide.recycle()
        }
        BrowserSettings.edit(context) {
            set(if (secret) BrowserSettings.dailyPictureDaySecret else BrowserSettings.dailyPictureDay, today.toString())
        }
        return true
    }

    /** Wikipedia's featured picture, once for both crops. */
    private fun wikipedia(today: LocalDate, long: Int, metered: Boolean): Pair<Bitmap, Bitmap>? {
        val feed = get("https://en.wikipedia.org/api/rest_v1/feed/featured/%d/%02d/%02d".format(Locale.ROOT, today.year, today.monthValue, today.dayOfMonth), 2 * 1024 * 1024)
            ?: return null
        val url = pictureUrl(String(feed, Charsets.UTF_8), long, if (metered) 1920 else WIDTHS.last()) ?: return null
        val picture = decode(get(url, 12 * 1024 * 1024) ?: return null, long) ?: return null
        return picture to picture
    }

    /** Bing's picture of the day: its upright size for portrait, the wide one for landscape (UHD on a free network). */
    private fun bing(long: Int, metered: Boolean): Pair<Bitmap, Bitmap>? {
        val market = Locale.getDefault().toLanguageTag().takeIf { it.contains('-') } ?: "en-US"
        val archive = get("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=" + java.net.URLEncoder.encode(market, "UTF-8"), 256 * 1024)
            ?: return null
        val base = bingBase(String(archive, Charsets.UTF_8)) ?: return null
        val wide = decode(get(base + (if (metered || long <= 1920) "_1920x1080.jpg" else "_UHD.jpg"), 12 * 1024 * 1024) ?: return null, long)
            ?: return null
        // without the upright picture the wide one is cropped, as with Wikipedia
        val upright = get(base + "_1080x1920.jpg", 4 * 1024 * 1024)?.let { decode(it, long) } ?: wide
        return upright to wide
    }

    /** "https://www.bing.com/th?id=OHR.Name_ROW123" from Bing's picture archive (the sizes are added to it); null if none. */
    internal fun bingBase(archive: String): String? = try {
        val base = JSONObject(archive).optJSONArray("images")?.optJSONObject(0)?.optString("urlbase").orEmpty()
        if (base.startsWith("/") && !base.startsWith("//")) "https://www.bing.com$base" else null
    } catch (e: Exception) {
        AppLog.skipped("DailyPicture.bingBase", e)
        null
    }

    /**
     * The address of the day's picture in the smallest thumbnail that still covers a screen with a [long] side in both
     * orientations (at most [widest] wide; the original when it is smaller), without tracking parameters; null when the
     * day has no picture.
     */
    internal fun pictureUrl(feed: String, long: Int, widest: Int): String? = try {
        val image = JSONObject(feed).optJSONObject("image")
        val original = image?.optJSONObject("image")
        val thumb = image?.optJSONObject("thumbnail")?.optString("source").orEmpty().substringBefore('?')
        val source = original?.optString("source").orEmpty().substringBefore('?')
        val w = original?.optInt("width") ?: 0
        val h = original?.optInt("height") ?: 0
        if (source.isEmpty() || w <= 0 || h <= 0) {
            null
        } else {
            // wide enough to cover the screen's height in portrait and its width in landscape
            val needed = max(long.toLong() * w / h, long.toLong()).toInt()
            val pick = WIDTHS.filter { it <= widest }.let { fit -> fit.firstOrNull { it >= needed } ?: fit.lastOrNull() ?: WIDTHS.first() }
            val sized = Regex("/\\d+px-").find(thumb)
            if (pick >= w || sized == null) source else thumb.replaceRange(sized.range, "/${pick}px-")
        }
    } catch (e: Exception) {
        AppLog.skipped("DailyPicture.pictureUrl", e)
        null
    }

    private fun get(url: String, maxBytes: Int): ByteArray? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", AGENT)
            if (conn.responseCode != 200) return null
            if (conn.contentLengthLong > maxBytes) return null
            conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) return null
                }
                out.toByteArray()
            }
        } catch (e: Exception) {
            AppLog.skipped("DailyPicture.get", e)
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** Decodes the picture, halved while its short side stays at least [long] (enough for both crops). */
    private fun decode(bytes: ByteArray, long: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= long) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (e: Throwable) {
        AppLog.skipped("DailyPicture.decode", e)
        null
    }

    /** The middle of [source] filling [width] × [height]. */
    private fun crop(source: Bitmap, width: Int, height: Int): Bitmap {
        val scale = max(width.toFloat() / source.width, height.toFloat() / source.height)
        val w = (width / scale).toInt().coerceIn(1, source.width)
        val h = (height / scale).toInt().coerceIn(1, source.height)
        val left = (source.width - w) / 2
        val top = (source.height - h) / 2
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(source, Rect(left, top, left + w, top + h), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    private fun write(bitmap: Bitmap, path: String): Boolean = try {
        val file = File(path)
        file.parentFile?.mkdirs()
        val temp = File("$path.part")
        FileOutputStream(temp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        temp.renameTo(file)
    } catch (e: Exception) {
        AppLog.skipped("DailyPicture.write", e)
        false
    } finally {
        bitmap.recycle()
    }
}
