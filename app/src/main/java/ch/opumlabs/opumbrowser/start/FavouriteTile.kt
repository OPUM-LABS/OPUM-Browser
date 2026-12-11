package ch.opumlabs.opumbrowser.start

import ch.opumlabs.opumbrowser.quick.QuickSubItem
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.quick.QuickIcons
import ch.opumlabs.opumbrowser.quick.FrostedGlass
import ch.opumlabs.opumbrowser.quick.glassBackdrop
import ch.opumlabs.opumbrowser.view.FolderCells
import kotlinx.coroutines.withContext

/**
 * One favourite (or the "add" tile when [favourite] is null) in the start page's grid: the icon on a disc, the name,
 * the card (frosted with the glass look) and the selection check while editing. [look] ([FavouriteLook]) sets the
 * sizes and whether there is a card. Taps are handled by the grid around it.
 */
@Composable
fun FavouriteTile(
    favourite: Favourite?,
    style: StartStyle,
    look: Int,
    editing: Boolean,
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val label = when {
        favourite == null -> stringResource(R.string.add)
        favourite.label.isEmpty() -> stringResource(R.string.group_title)
        else -> favourite.label
    }
    val labelShown = favourite != null
    val discDp = FavouriteLook.discDp(look)
    val iconDp = FavouriteLook.iconDp(look)
    val discTop = FavouriteLook.discTopDp(look)
    Box(modifier.fillMaxWidth().height(FavouriteLook.cellDp(look).dp)) {
        if (labelShown && FavouriteLook.card(look)) FrostedCard(style, FavouriteLook.cardDp(look))
        // the add button on a picture, and every icon of the Icons look there (no card behind it): a frosted disc
        // like the cards (owner, 2026-12-03)
        val frostedDisc = style.glass && style.picture && (favourite == null || !FavouriteLook.card(look))
        val disc = Modifier.align(Alignment.TopCenter).padding(top = discTop.dp).size(discDp.dp)
        // on a card the card is the ground, so the icon has no disc there (owner, 2026-12-06: the dark disc behind
        // every icon looked like a black patch)
        val hasDisc = favourite == null || !FavouriteLook.card(look)
        if (frostedDisc) FrostedDisc(style, disc) else if (hasDisc) Canvas(disc) { drawCircle(Color(style.tileBack)) }
        // the icon sits on the disc or the card, so it has no ground of its own
        Box(
            Modifier.align(Alignment.TopCenter).padding(top = (discTop + (discDp - iconDp) / 2).dp).size(iconDp.dp)
                .clip(RoundedCornerShape(4.dp)),
        ) {
            if (favourite == null) {
                AddIcon(style)
            } else {
                TileIcon(favourite, 0, style)
            }
        }
        Text(
            label,
            style = TextStyle(
                color = Color(style.labelColor),
                fontSize = FavouriteLook.labelSp(look).sp,
                // on a picture a soft glow of the opposite colour keeps the name readable
                shadow = if (!style.picture) null else if (style.dark) Shadow(Color(0xE6000000), Offset(0f, 1f), 6f) else Shadow(Color(0xCCFFFFFF), Offset(0f, 0f), 6f),
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = FavouriteLook.labelTopDp(look).dp).padding(horizontal = 6.dp)
                .alpha(if (labelShown) 1f else 0f),
        )
        if (editing && favourite != null) {
            val half = with(LocalDensity.current) { (MainApp.dp16 / 2).toDp() }
            Check(checked, style.darkCheck, Modifier.align(Alignment.TopCenter).offset(x = -half))
        }
    }
}

/**
 * The card behind a favourite: with the glass look on a picture the frosted card of the home tiles ([FrostedGlass],
 * owner 2026-12-03); otherwise a solid card in the theme's colour, like the tiles (owner 2026-12-05: with Glass off,
 * or a plain page, the favourites had no card).
 */
@Composable
private fun BoxScope.FrostedCard(style: StartStyle, heightDp: Int) {
    val dark = lightLabels(style)
    val frosted = style.picture && style.glass
    val card = if (frosted) FrostedGlass.card(dark) else FrostedGlass.solid(dark)
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 3.dp).fillMaxWidth().height(heightDp.dp).padding(horizontal = 4.dp)
            .clip(shape).glassBackdrop(frosted, frost = FrostedGlass.FROST).background(card)
            .then(if (frosted) Modifier.border(1.dp, FrostedGlass.edge(dark), shape) else Modifier),
    )
}

/** Light names: the cards behind them are dark. */
private fun lightLabels(style: StartStyle) = Color(style.labelColor).luminance() > 0.5f

/** A round [FrostedGlass] card, behind the add button on a picture. */
@Composable
private fun FrostedDisc(style: StartStyle, modifier: Modifier) {
    val dark = lightLabels(style)
    Box(
        modifier.clip(CircleShape).glassBackdrop(true, frost = FrostedGlass.FROST).background(FrostedGlass.card(dark))
            .border(1.dp, FrostedGlass.edge(dark), CircleShape),
    )
}

@Composable
private fun BoxScope.AddIcon(style: StartStyle) {
    Image(
        painterResource(if (style.darkIcons) R.drawable.outline_add_dark_24 else R.drawable.outline_add_black_24),
        stringResource(R.string.add), Modifier.align(Alignment.Center),
    )
}

/** A favourite's icon: the folder mosaic or image, the favicon, or the first letter on the favourite's colour. */
@Composable
private fun TileIcon(favourite: Favourite, back: Int, style: StartStyle) {
    val context = LocalContext.current
    val secret = SyncSettings.secretMode.value
    val colored = favourite.color != 0 && favourite.color != MainConst.ICON_LIGHT
    if (favourite.folder) {
        if (favourite.folderIcons.isEmpty()) {
            Image(painterResource(DbBookQuick.iconRes(if (colored) favourite.color else -65536)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            return
        }
        var version by remember { mutableIntStateOf(0) }
        val cells = remember { FolderCells(context) { version++ } }
        DisposableEffect(cells) { onDispose { cells.release() } }
        LaunchedEffect(favourite.folderIcons, secret) {
            val list = favourite.folderIcons.map { icon ->
                QuickSubItem().also {
                    it.iconUrl = icon.path
                    it.letterText = icon.letter
                    it.color = icon.color
                    it.letterOnly = icon.letterOnly
                }
            }
            cells.set(favourite.path.hashCode(), list, secret)
            // drawn icons (SSH servers) take their cells' places
            val px = (MainApp.dp4 * 12).coerceAtLeast(48)
            favourite.folderIcons.take(4).forEachIndexed { cell, icon ->
                if (icon.badge == 0) return@forEachIndexed
                TileBadge.bitmap(context, icon.badge, icon.badgeLogo, icon.color, style.darkIcons, px)?.let {
                    cells.clearText(cell)
                    cells.setBitmap(cell, it)
                }
            }
            version++
        }
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION") version
            if (back != 0) drawRect(Color(back))
            drawCells(cells)
        }
        return
    }
    val letterBack = if (colored) favourite.color else back
    if (favourite.badge != 0) {
        TileBadge.Icon(favourite.badge, favourite.badgeLogo, if (colored) favourite.color else 0, style.darkIcons, Modifier.fillMaxSize())
        return
    }
    if (favourite.letterOnly) {
        Letter(favourite.letter, letterBack, style)
        return
    }
    var icon by remember(favourite.path, secret) { mutableStateOf(QuickIcons.cached(favourite.path, secret)) }
    LaunchedEffect(favourite.path, secret) {
        if (icon != null) return@LaunchedEffect
        icon = withContext(QuickIcons.loads) { QuickIcons.load(context.applicationContext, favourite.path, secret) }
    }
    val bmp = icon
    if (bmp != null && ImageUtil.isBitmapOk(bmp)) {
        ch.opumlabs.opumbrowser.ui.components.SiteFavicon(bmp, Modifier.fillMaxSize(), Color.Gray.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
    } else {
        Letter(favourite.letter, letterBack, style)
    }
}

/** The first letter of [text] on a disc of [color] (0 = grey). */
@Composable
private fun Letter(text: String, color: Int, style: StartStyle) {
    val dark = style.darkIcons
    val circle = when {
        color == 0 -> if (dark) 0xFF212121.toInt() else MainConst.ICON_LIGHT
        dark && color == MainConst.ICON_LIGHT -> 0xFF212121.toInt()
        else -> color
    }
    val textColor = if (circle == MainConst.ICON_LIGHT || circle == 0xFF505050.toInt() || circle == 0xFF212121.toInt()) {
        if (dark) 0xFFB0B0B0.toInt() else 0xFF000000.toInt()
    } else {
        -1
    }
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Color(circle))
        if (text.isNotEmpty()) drawLetter(text, size.width / 2f, textColor, center)
    }
}

private val letterPaint = Paint().apply {
    isAntiAlias = true
    textAlign = Paint.Align.CENTER
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
}

/** Bold centred [glyph], [px] high. */
private fun DrawScope.drawLetter(glyph: String, px: Float, color: Int, at: Offset) {
    letterPaint.textSize = px
    letterPaint.color = color
    val baseline = at.y - (letterPaint.descent() + letterPaint.ascent()) / 2f
    drawIntoCanvas { it.nativeCanvas.drawText(glyph, at.x, baseline, letterPaint) }
}

/** A folder's four cells in the corners (0 top-left, 1 top-right, 2 bottom-left, 3 bottom-right). */
private fun DrawScope.drawCells(cells: FolderCells) {
    val gap = MainApp.dp4 / 4
    val tileW = size.width.toInt()
    val tileH = size.height.toInt()
    val cw = tileW / 2 - gap * 3
    val ch = tileH / 2 - gap * 3
    val pad = gap shl 1
    if (cw <= 0 || ch <= 0) return
    for (cell in 0..3) {
        val left = if (cell == 1 || cell == 3) tileW - cw - pad else pad
        val top = if (cell >= 2) tileH - ch - pad else pad
        val bmp: Bitmap? = cells.bitmap[cell]
        if (bmp != null) {
            if (!ImageUtil.isBitmapOk(bmp)) continue
            drawImage(bmp.asImageBitmap(), srcSize = IntSize(bmp.width, bmp.height), dstOffset = IntOffset(left, top), dstSize = IntSize(cw, ch))
            continue
        }
        val glyph = cells.letters[cell]
        if (glyph.isNullOrEmpty()) continue
        val half = cw / 2f
        drawRoundRect(Color(cells.color[cell]), Offset(left.toFloat(), top.toFloat()), Size(cw.toFloat(), ch.toFloat()), CornerRadius(half, ch / 2f))
        drawLetter(glyph, half, -1, Offset(left + half, top + half))
    }
}

/** The selection check: a disc with the ticked icon growing in over the open circle. */
@Composable
private fun Check(checked: Boolean, dark: Boolean, modifier: Modifier) {
    val on by animateFloatAsState(if (checked) 1f else 0f, tween(200), label = "check")
    val bg = if (dark) 0xFF000000.toInt() else -1
    val onRes = if (dark) R.drawable.baseline_check_circle_dark_24 else R.drawable.baseline_check_circle_black_24
    val offRes = if (dark) R.drawable.outline_radio_button_unchecked_dark_24 else R.drawable.outline_radio_button_unchecked_black_24
    Box(modifier.size(32.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) { drawCircle(Color(bg)) }
        if (on < 1f) Image(painterResource(offRes), null, Modifier.alpha(1f - on))
        if (on > 0f) Image(painterResource(onRes), null, Modifier.scale(on).alpha(on))
    }
}
