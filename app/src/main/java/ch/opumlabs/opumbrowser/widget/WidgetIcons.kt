package ch.opumlabs.opumbrowser.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.glide.ImageCache
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.quick.QuickIcons
import ch.opumlabs.opumbrowser.start.Favourite

/**
 * The pictures in the widgets. They are drawn at the size they are shown: the launcher gets all of them in one message
 * of limited size. Only what the app has stored: a widget never goes online. Off the main thread.
 */
internal object WidgetIcons {
    private const val ROW_DP = 24
    private const val TILE_DP = 32
    /** Letters and folder cells without a colour: readable on the light and on the dark widget. */
    private val GREY = Color.rgb(0x5F, 0x63, 0x68)

    private fun px(context: Context, dp: Int) = (dp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    /** The icon of bookmark [id], or null. */
    fun bookmark(context: Context, id: Long, address: String): Bitmap? {
        val key = ImageCache.key(2, address)
        val icon = ok(ImageCache.get(key)) ?: ok(ImageUtil.cachedIcon(UrlUtil.shortHostOf(address)))
            ?: ok(ImageUtil.loadAlbumThumb(ListKind.BOOKMARKS, id, context, address))?.also { ImageCache.put(key, it) }
            ?: return site(context, address)
        return fit(icon, px(context, ROW_DP))
    }

    /** The icon the browser keeps for the site of [address], or null. */
    fun site(context: Context, address: String): Bitmap? {
        val host = UrlUtil.shortHostOf(address)
        val icon = ok(ImageUtil.cachedIcon(host)) ?: ok(DbBookIcon.iconOf(context, host)) ?: return null
        return fit(icon, px(context, ROW_DP))
    }

    /** A favourite's icon as on the start page: the site's, its letter, or a folder's first four sites. */
    fun favourite(context: Context, favourite: Favourite): Bitmap {
        val size = px(context, TILE_DP)
        if (!favourite.folder) {
            return (if (favourite.letterOnly) null else stored(context, favourite.path))?.let { fit(it, size) } ?: letter(favourite.letter, favourite.color, size)
        }
        val picture = createBitmap(size, size)
        val canvas = Canvas(picture)
        val cell = size * 7 / 16
        favourite.folderIcons.take(4).forEachIndexed { index, icon ->
            val part = (if (icon.letterOnly) null else stored(context, icon.path))?.let { fit(it, cell) } ?: letter(icon.letter.orEmpty(), icon.color, cell)
            canvas.drawBitmap(part, (if (index % 2 == 0) 0 else size - cell).toFloat(), (if (index < 2) 0 else size - cell).toFloat(), null)
        }
        return picture
    }

    private fun stored(context: Context, path: String?): Bitmap? = ok(QuickIcons.load(context, path, SyncSettings.secretMode.value, online = false))

    private fun ok(bitmap: Bitmap?): Bitmap? = bitmap?.takeIf { ImageUtil.isBitmapOk(it) }

    /** [icon] scaled into a square of [size], with rounded corners. */
    private fun fit(icon: Bitmap, size: Int): Bitmap {
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val scale = size.toFloat() / maxOf(icon.width, icon.height)
        val w = icon.width * scale
        val h = icon.height * scale
        val box = RectF((size - w) / 2f, (size - h) / 2f, (size + w) / 2f, (size + h) / 2f)
        // a hardware bitmap can't be drawn on a software canvas
        val source = if (icon.config == Bitmap.Config.HARDWARE) icon.copy(Bitmap.Config.ARGB_8888, false) else icon
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = android.graphics.BitmapShader(source, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
            setLocalMatrix(android.graphics.Matrix().apply { setScale(scale, scale); postTranslate(box.left, box.top) })
        }
        canvas.drawRoundRect(box, size / 6f, size / 6f, paint)
        return out
    }

    /** The first letter of [text] on a disc of [color] (0 or the "light" tile colour: grey). */
    private fun letter(text: String, color: Int, size: Int): Bitmap {
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val half = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = if (color == 0 || color == MainConst.ICON_LIGHT) GREY else color
        canvas.drawCircle(half, half, half, paint)
        if (text.isEmpty()) return out
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = half
        paint.typeface = Typeface.DEFAULT_BOLD
        val glyph = text.substring(0, text.offsetByCodePoints(0, 1))
        canvas.drawText(glyph, half, half - (paint.descent() + paint.ascent()) / 2f, paint)
        return out
    }
}
