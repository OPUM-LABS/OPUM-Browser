package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.Workspaces

/** Height of the home strip (dp). */
const val STRIP_DP = 52

/** Bookmarks shown before "All bookmarks". */
const val BOOK_COUNT = 5

/** A recent bookmark on the home strip. */
class HomeBook(val id: Long, val path: String, val title: String, val icon: Bitmap?)

/** The most recent bookmarks of the workspace in use, with their favicons. Blocking. */
fun readHomeBooks(context: Context): List<HomeBook> {
    val out = ArrayList<HomeBook>()
    var cursor: android.database.Cursor? = null
    try {
        cursor = DbUtil.query(
            DbBookWeb.get(context).writableDatabase, "DbBookWeb_table",
            arrayOf<String?>("_id", "_path", "_title"),
            "_secret=? AND (_isdir IS NULL OR _isdir=0) AND _path IS NOT NULL AND _path<>''",
            arrayOf<String?>(Workspaces.sharedKey()), "_time DESC LIMIT $BOOK_COUNT",
        )
        if (cursor != null && cursor.moveToFirst()) {
            do {
                val id = cursor.getLong(0)
                val path = cursor.getString(1) ?: continue
                var title = cursor.getString(2)
                if (title.isNullOrEmpty()) title = UrlUtil.shortHostOf(path) ?: path
                var icon: Bitmap? = try { ImageUtil.loadAlbumThumb(17, id, context, path) } catch (_: Exception) { null }
                if (!ImageUtil.isBitmapOk(icon)) {
                    val host = UrlUtil.shortHostOf(path)
                    icon = if (host.isNullOrEmpty()) null else try { DbBookIcon.iconOf(context, host) } catch (_: Exception) { null }
                }
                out.add(HomeBook(id, path, title, icon?.takeIf { ImageUtil.isBitmapOk(it) }))
            } while (cursor.moveToNext())
        }
    } catch (e: Exception) {
        AppLog.skipped("HomeStrip.readHomeBooks", e)
    } finally {
        cursor?.close()
    }
    return out
}

/**
 * The start page's strip of chips: News, the recent bookmarks with "All bookmarks", and "+ Tile". Centred while it
 * fits; scrolls sideways when the bookmarks make it wider than the screen.
 */
@Composable
fun HomeStrip(
    style: StartStyle,
    showNews: Boolean,
    books: List<HomeBook>,
    showAddTile: Boolean,
    onNews: () -> Unit,
    onBook: (HomeBook) -> Unit,
    onAllBooks: () -> Unit,
    onAddTile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = style.dark
    val text = if (dark) Color(0xFFF0F0F0) else Color(0xFF1B1B1B)
    val chip = chipBack(style, dark)
    BoxWithConstraints(modifier.fillMaxWidth().height(STRIP_DP.dp)) {
        val full = maxWidth
        Row(
            Modifier.fillMaxHeight().horizontalScroll(rememberScrollState()).widthIn(min = full).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            if (showNews) {
                Chip(stringResource(R.string.news_title), chip, text, bold = true, onClick = onNews) {
                    Image(painterResource(if (dark) R.drawable.outline_newspaper_dark_24 else R.drawable.outline_newspaper_black_24), null, Modifier.size(18.dp))
                }
            }
            if (showNews && books.isNotEmpty()) Canvas(Modifier.size(1.dp, 20.dp)) { drawRect(text.copy(alpha = 0.2f)) }
            for (book in books) {
                Chip(book.title, chip, text, onClick = { onBook(book) }) { BookIcon(book, text) }
            }
            if (books.isNotEmpty()) {
                Chip(stringResource(R.string.home_all_bookmarks), chip, text, onClick = onAllBooks) {
                    Image(painterResource(if (dark) R.drawable.outline_kid_star_dark_24 else R.drawable.outline_kid_star_black_24), null, Modifier.size(18.dp))
                }
            }
            if (showAddTile) {
                // "+ Tile" always (owner, 2026-12-04: a bare plus did not say what it adds); read out as "Add tile"
                val addIcon = if (dark) R.drawable.outline_add_dark_24 else R.drawable.outline_add_black_24
                Chip(stringResource(R.string.tile_short), chip, text, description = stringResource(R.string.tile_add), onClick = onAddTile) {
                    Image(painterResource(addIcon), null, Modifier.size(18.dp))
                }
            }
        }
    }
}

/** The colour behind the start page's chips (the strip's and the workspace's). */
@Composable
internal fun chipBack(style: StartStyle, dark: Boolean): Color {
    // with the glass look on a picture the chips are see-through like the tiles' glass (dark or light with the theme),
    // so their text reads on any photo; otherwise solid in the theme's colour, like the tiles and favourites (2026-12-05)
    // how see-through follows the transparency slider a little (owner, 2026-12-06)
    val slider by ch.opumlabs.opumbrowser.pref.store.EditorSettings.topAlpha.flow.collectAsState()
    return if (style.picture && style.glass) {
        (if (dark) Color(0xFF101317) else Color(0xFFF4F5F7)).copy(alpha = ch.opumlabs.opumbrowser.main.Glass.chipOpacity(slider))
    } else {
        ch.opumlabs.opumbrowser.quick.FrostedGlass.solid(dark)
    }
}

@Composable
private fun Chip(
    label: String,
    back: Color,
    text: Color,
    bold: Boolean = false,
    description: String? = null,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(back).clickable(onClick = onClick)
            .then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description; role = Role.Button } else Modifier)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.size(8.dp))
        Text(
            label,
            style = TextStyle(color = text, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Medium else FontWeight.Normal),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
    }
}

@Composable
private fun BookIcon(book: HomeBook, text: Color) {
    val icon = book.icon
    if (icon != null && !icon.isRecycled) {
        Image(icon.asImageBitmap(), null, Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)), contentScale = ContentScale.Crop)
    } else {
        val letter = book.title.trim().firstOrNull()?.uppercase() ?: "•"
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).background(text.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Text(letter, style = TextStyle(color = text, fontSize = 11.sp, fontWeight = FontWeight.Medium))
        }
    }
}
