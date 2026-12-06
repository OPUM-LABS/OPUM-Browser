package ch.opumlabs.opumbrowser.start

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.UrlExtract
import kotlin.math.roundToInt

/**
 * The open folder's sites in a pop-up next to its tile ([anchor], in the start page's coordinates). A tap opens a
 * site, a long press edits the folder (select, move, delete, edit one) and drags; a site dragged out of the pop-up
 * leaves the folder. A tap beside the pop-up closes it.
 */
@Composable
fun FolderPopup(model: StartPageModel, actions: StartActions, style: StartStyle, anchor: Rect?, look: Int) {
    val density = LocalDensity.current
    val dark = ColorUtil.isDarkPage(true)
    val panel = if (dark) Color(0xFF212121) else Color.White
    val bar = if (dark) Color.Black else Color(MainConst.ICON_LIGHT)
    val text = if (dark) Color(MainConst.TEXT_LIGHT) else Color.Black
    val sites = model.folderSites
    val state = rememberLazyGridState()
    var gridAt by remember { mutableStateOf(Offset.Zero) }
    val drag = remember(model) {
        GridDrag(
            state = state,
            items = { model.folderSites },
            canStart = { !model.saving },
            started = { if (!model.folderEditing) model.startFolderEditing(it) },
            move = { from, to -> model.moveInFolder(from, to) },
            merge = null,
            ended = { model.folderDragEnded() },
            outside = { model.moveOutOfFolder(it) },
        )
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {
            if (!model.stopFolderEditing()) model.closeFolder()
        },
    ) {
        val columns = sites.size.coerceIn(1, 4)
        val rows = ((sites.size + columns - 1) / columns).coerceIn(1, 4)
        val cell = minOf(maxWidth / 5, 80.dp)
        val width = minOf(cell * columns + 16.dp, maxWidth)
        val height = (FavouriteLook.cellDp(look) * rows).dp + 8.dp
        val head = if (model.folderEditing) 48.dp else 0.dp
        // next to the folder: centred on it, its bottom at the folder's top, kept inside the page
        val (left, top) = with(density) {
            val a = anchor ?: Rect(maxWidth.toPx() / 2, maxHeight.toPx() / 2, maxWidth.toPx() / 2, maxHeight.toPx() / 2)
            val l = (a.center.x - width.toPx() / 2).coerceIn(0f, (maxWidth - width).toPx().coerceAtLeast(0f))
            val margin = 48.dp.toPx()
            val t = (a.top - height.toPx()).coerceIn(margin + head.toPx(), (maxHeight.toPx() - margin - height.toPx()).coerceAtLeast(margin + head.toPx()))
            l to t
        }
        Column(
            Modifier.offset { IntOffset(left.roundToInt(), (top - with(density) { head.toPx() }).roundToInt()) }.width(width)
                .alpha(if (drag.out) 0.3f else 1f)
                // taps on the pop-up stay in it
                .clickable(remember { MutableInteractionSource() }, null) { },
        ) {
            if (model.folderEditing) {
                Row(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(bar), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f))
                    Text(TextFormat.countLabel(model.folderChecked.size, sites.size), color = text, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    val all = sites.isNotEmpty() && model.folderChecked.size >= sites.size
                    Box(Modifier.size(48.dp).clickable { model.toggleAllInFolder() }, contentAlignment = Alignment.Center) {
                        Image(
                            painterResource(
                                if (all) (if (dark) R.drawable.baseline_check_circle_dark_24 else R.drawable.baseline_check_circle_black_24)
                                else (if (dark) R.drawable.outline_radio_button_unchecked_dark_24 else R.drawable.outline_radio_button_unchecked_black_24),
                            ),
                            null,
                        )
                    }
                }
            }
            val shape = if (model.folderEditing) RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp) else RoundedCornerShape(16.dp)
            LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                state = state,
                modifier = Modifier.fillMaxWidth().height(height).clip(shape).background(panel).padding(4.dp)
                    .onGloballyPositioned { gridAt = it.boundsInRoot().topLeft },
            ) {
                for (site in sites) {
                    item(key = site.path) {
                        Cell(site.path, drag) { press ->
                            val dragged = drag.key == site.path && drag.out
                            FavouriteTile(
                                site, style, look, model.folderEditing, site.path in model.folderChecked,
                                Modifier.alpha(if (dragged) 0f else 1f).clip(RoundedCornerShape(8.dp)).indication(press, ripple())
                                    .pointerInput(site.path) { tileGestures(press, drag, site.path) { tapInFolder(model, actions, site) } }
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Button
                                        onClick { tapInFolder(model, actions, site); true }
                                        onLongClick { model.startFolderEditing(site.path); true }
                                    },
                            )
                        }
                    }
                }
            }
            drag.AutoScroll()
        }
        // the site dragged out of the pop-up follows the finger over the page
        val ghost = drag.dragged()
        if (ghost != null && drag.out) {
            val at = gridAt + drag.start + drag.delta
            Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.width(cell)) {
                FavouriteTile(ghost, style, look, editing = false, checked = false)
            }
        }
        if (model.folderEditing) {
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(48.dp).background(bar)) {
                val action = if (dark) Color(MainConst.TEXT_LIGHT) else Color(0xFF1E66C8)
                val off = if (dark) Color(0xFF808080) else Color(0xFFDADADA)
                val count = model.folderChecked.size
                ActionText(stringResource(R.string.delete), if (count > 0) action else off, Modifier.weight(1f)) {
                    if (count > 0) actions.confirmDelete(count, model.singleCheckedInFolder()) { model.deleteCheckedInFolder() }
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF757575)))
                ActionText(stringResource(R.string.edit), if (count == 1) action else off, Modifier.weight(1f)) {
                    model.singleCheckedInFolder()?.let { site -> actions.editFavourite(site) { model.folderChanged() } }
                }
            }
        }
    }
}

@Composable
private fun ActionText(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxHeight().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = color, fontSize = 16.sp)
    }
}

/** A tap on a site of the open folder: selects it while editing, else opens it. */
private fun tapInFolder(model: StartPageModel, actions: StartActions, site: Favourite) {
    if (model.saving) return
    if (model.folderEditing) {
        model.toggleInFolder(site.path)
        return
    }
    model.closeFolder()
    actions.openUrl(UrlExtract.normalizeUrl(null, site.path) ?: site.path)
}
