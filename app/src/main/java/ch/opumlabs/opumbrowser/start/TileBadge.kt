package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import androidx.appcompat.content.res.AppCompatResources
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.core.graphics.createBitmap
import ch.opumlabs.opumbrowser.main.MainConst

/**
 * A drawn icon on a disc instead of a favicon (2026-12-06, the SSH start screen's servers): a [logo] in its own colours
 * on a light disc, or any other icon white on the tile's colour (grey without one), like the first letter.
 */
object TileBadge {
    /** The light disc behind a logo. */
    const val LOGO_DISC = 0xFFF2F2F2.toInt()
    private const val SCALE = 0.6f

    /** How much of the disc [res] takes: a wide, flat logo (Cisco's bars) is drawn larger, so it is not a thin line
     *  in the middle (owner, 2026-12-07); its height stays well inside the disc. */
    private fun scale(res: Int): Float = if (res == ch.opumlabs.opumbrowser.R.drawable.ic_os_cisco) 0.82f else SCALE

    /** The disc's colour and the icon's tint (0 = the icon's own colours). */
    fun colours(color: Int, logo: Boolean, dark: Boolean): Pair<Int, Int> = when {
        logo -> LOGO_DISC to 0
        color == 0 || color == MainConst.ICON_LIGHT -> (if (dark) 0xFF424242.toInt() else 0xFF757575.toInt()) to -1
        else -> color to -1
    }

    /** The badge as a square bitmap of [size] px, for the folder mosaic. */
    fun bitmap(context: Context, res: Int, logo: Boolean, color: Int, dark: Boolean, size: Int): Bitmap? {
        val drawable = AppCompatResources.getDrawable(context, res)?.mutate() ?: return null
        val (disc, tint) = colours(color, logo, dark)
        val bmp = createBitmap(size, size)
        val canvas = AndroidCanvas(bmp)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = disc })
        val inset = (size * (1 - scale(res)) / 2).toInt()
        if (tint != 0) drawable.setTint(tint)
        drawable.setBounds(inset, inset, size - inset, size - inset)
        drawable.draw(canvas)
        return bmp
    }

    /** The badge filling its place. */
    @Composable
    fun Icon(res: Int, logo: Boolean, color: Int, dark: Boolean, modifier: Modifier = Modifier) {
        val (disc, tint) = colours(color, logo, dark)
        Box(modifier, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { drawCircle(Color(disc)) }
            Image(
                painterResource(res), null,
                Modifier.fillMaxSize(scale(res)),
                colorFilter = if (tint != 0) ColorFilter.tint(Color(tint)) else null,
            )
        }
    }
}
