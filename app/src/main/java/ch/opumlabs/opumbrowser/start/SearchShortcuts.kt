package ch.opumlabs.opumbrowser.start

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem

/**
 * The favourites or the recent searches in the address bar's search panel (2026-12-03, start page rewrite, stage 6:
 * replaces the old grid and its adapter). The panel sets what to show; taps go to [listener].
 */
class SearchShortcuts(context: Context) : ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay(context) {
    /** What the panel does with a tap. */
    interface Listener {
        /** A favourite site ([path], as stored). */
        fun openSite(path: String)

        /** The "add" tile. */
        fun addFavourite()

        /** A folder; [anchor] is its tile in the window. */
        fun openFolder(path: String, anchor: Rect)

        /** A long press on a favourite: the favourites editor with it selected. */
        fun edit(path: String)

        /** A recent search tapped. */
        fun openRecent(item: SearchItem)

        /** A long press on a recent search: its text is copied. */
        fun copyRecent(item: SearchItem)

        /** The × of a recent search. */
        fun deleteRecent(item: SearchItem)

        /** The arrow of a recent search: its text goes into the search field. */
        fun fillRecent(item: SearchItem)
    }

    var listener: Listener? = null

    /** The favourites shown (null: the recent searches). */
    var favourites by mutableStateOf<List<Favourite>?>(null)

    /** The recent searches shown, newest first. */
    var recent by mutableStateOf<List<SearchItem>>(emptyList())

    /** The "add" tile after the favourites. */
    var plus by mutableStateOf(false)
    var columns by mutableIntStateOf(5)

    /** The panel draws dark. */
    var dark by mutableStateOf(false)

    /** The panel sits at the bottom: the newest search is at the bottom, next to the address bar. */
    var reversed by mutableStateOf(false)

    /** Rounds the corners (the favourites' panel), or not (the recent searches' rows). */
    fun applyRound(round: Boolean) {
        if (!round) {
            clipToOutline = false
            return
        }
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, ch.opumlabs.opumbrowser.main.MainApp.dp16.toFloat())
            }
        }
        clipToOutline = true
    }

    init {
        setPage({ dark }) {
            val list = favourites
            if (list != null) ShortcutFavourites(list, plus, columns, dark, listener) else ShortcutRecent(recent, reversed, dark, listener)
        }
    }
}

/** The favourites as tiles in rows of [columns], the "add" tile after them when [plus]. */
@Composable
internal fun ShortcutFavourites(list: List<Favourite>, plus: Boolean, columns: Int, dark: Boolean, listener: SearchShortcuts.Listener?) {
    val style = StartStyle(picture = false, dark = dark, darkUi = dark, glass = Glass.on())
    val compact = PdfSettings.quickSmall.value
    val cells: List<Favourite?> = if (plus) list + listOf(null) else list
    val bounds = remember { HashMap<String, Rect>() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        for (row in cells.chunked(columns.coerceAtLeast(1))) {
            Row(Modifier.fillMaxWidth()) {
                for (cell in row) {
                    val tile = Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    if (cell == null) {
                        FavouriteTile(null, style, compact, false, false, tile.combinedClickable { listener?.addFavourite() })
                    } else {
                        FavouriteTile(
                            cell, style, compact, false, false,
                            tile.onGloballyPositioned { bounds[cell.path] = it.boundsInWindow() }.combinedClickable(
                                onLongClick = { listener?.edit(cell.path) },
                            ) {
                                val now = listener ?: return@combinedClickable
                                if (cell.folder) now.openFolder(cell.path, bounds[cell.path] ?: Rect.Zero) else now.openSite(cell.path)
                            },
                        )
                    }
                }
                // the last row keeps the columns' width
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** The recent searches as rows, the newest next to the bar ([reversed]: the bar is below). */
@Composable
internal fun ShortcutRecent(recent: List<SearchItem>, reversed: Boolean, dark: Boolean, listener: SearchShortcuts.Listener?) {
    val night = ColorUtil.isDarkPage(dark)
    val text = if (night) Color(0xFFC1C1C1) else Color.Black
    val press = if (night) Color(0xFF3F3F3F) else Color(0xFFE0E0E0)
    val history = if (night) R.drawable.outline_history_dark_24 else R.drawable.outline_history_black_24
    val delete = if (night) R.drawable.outline_close_dark_18 else R.drawable.outline_close_black_18
    // the arrow points down-left when the panel sits at the bottom
    val fill = when {
        reversed -> if (night) R.drawable.outline_south_west_dark_20 else R.drawable.outline_south_west_black_20
        else -> if (night) R.drawable.outline_north_west_dark_20 else R.drawable.outline_north_west_black_20
    }
    val items = if (reversed) recent.asReversed() else recent
    Column(Modifier.fillMaxWidth()) {
        for (item in items) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).combinedClickable(
                    onLongClick = { listener?.copyRecent(item) },
                ) { listener?.openRecent(item) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(history), null, Modifier.padding(start = 12.dp).size(24.dp))
                Text(
                    item.title.orEmpty(),
                    style = TextStyle(color = text, fontSize = 16.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                )
                RowButton(delete, R.string.delete, press) { listener?.deleteRecent(item) }
                RowButton(fill, R.string.edit, press) { listener?.fillRecent(item) }
            }
        }
    }
}

@Composable
private fun RowButton(icon: Int, label: Int, press: Color, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.width(48.dp),
        colors = IconButtonDefaults.iconButtonColors(contentColor = press),
    ) {
        Image(painterResource(icon), stringResource(label))
    }
}
