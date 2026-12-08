package ch.opumlabs.opumbrowser.ui.settings

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.ColorUtil

/** Sizes of the phone preview ([PhonePreview]), the same on every page that shows it. */
internal object PreviewSize {
    val screenW = 168.dp
    val screenH = 300.dp
    val frameW = screenW + 16.dp
    val frameH = screenH + 24.dp
    val sys = 14.dp
    val bar = 24.dp
    /** The status and navigation bar pictures at their own proportions (640 x 72 px) and [sys] tall. */
    val sysPictureW = sys * (640f / 72f)
    /** A tab of the default height (40 dp in the browser, a 56 dp bar there). */
    val tab = bar * (40f / 56f)
    /** Browser dp to preview dp. */
    const val SCALE = 24f / 56f

    /** The phone's frame, upright or on its side ([landscape]). */
    fun frameWidth(landscape: Boolean) = if (landscape) frameH else frameW
    fun frameHeight(landscape: Boolean) = if (landscape) frameW else frameH
}

/** True while the preview phone lies on its side; [PhonePreview] sets it for everything drawn in and beside it. */
internal val LocalPreviewLandscape = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Which way the preview phone is held: the way the device is held, until the rotate button beside the phone turns it.
 * Turning the device starts over from the device's way.
 */
@Composable
internal fun rememberPreviewTurn(): androidx.compose.runtime.MutableState<Boolean> {
    val device = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    return remember(device) { mutableStateOf(device) }
}

/** How the tab bar looks: outline or filled, its colour, the add button's side (0 none, 1 left, 3 right), close buttons, size in % of the default. */
internal class PreviewTabs(
    val outline: Boolean, val color: Int, val add: Int, val close: Boolean, val widthPct: Int, val heightPct: Int,
)

/** The tab bar's look as the settings have it now (sizes as % of the default, as on the Tab bar page). */
internal fun currentPreviewTabs(): PreviewTabs = PreviewTabs(
    ch.opumlabs.opumbrowser.pref.store.BrowserSettings.tabAccent.value,
    ch.opumlabs.opumbrowser.pref.store.BrowserSettings.tabColor.value,
    ch.opumlabs.opumbrowser.pref.store.PdfSettings.tabAdd.value,
    ch.opumlabs.opumbrowser.pref.store.PdfSettings.tabClose.value,
    Math.round(ch.opumlabs.opumbrowser.pref.store.PdfSettings.tabWidth.value * 100f / ch.opumlabs.opumbrowser.main.MainApp.dp144).coerceIn(50, 200),
    Math.round(ch.opumlabs.opumbrowser.pref.store.PdfSettings.tabHeight.value * 100f / ch.opumlabs.opumbrowser.main.MainApp.dp40).coerceIn(50, 200),
)

/**
 * What the phone shows, from the settings: status and navigation bar, which bars scroll, the top bar at the top or
 * at the bottom (as the bar editor keeps it), the buttons of both bars, their transparency, and the tab bar
 * ([tabBar]: 0 none, 1 above / 2 below the top bar, 3 above / 4 below the bottom bar) drawn as [tabs] says.
 * [tabLabel] is what the tab button shows; [barColor] / [pillColor] the theme colour of the bars and the address
 * pill when the bars take it (0: the plain bar colours).
 */
internal class PreviewBars(
    val showStatus: Boolean, val showNavi: Boolean, val fixTop: Boolean, val fixBot: Boolean,
    val toBottom: Boolean, val topIds: List<Int>, val botIds: List<Int>, val topAlpha: Int, val botAlpha: Int,
    val tabBar: Int = 0, val tabs: PreviewTabs? = null, val tabLabel: String = "3",
    val barColor: Int = ColorUtil.bottomBarColor(), val pillColor: Int = ColorUtil.bottomBarLight(),
    val barsSide: Boolean = ch.opumlabs.opumbrowser.pref.store.PdfSettings.barsSide.value,
) {
    val hasTop get() = topIds.isNotEmpty()
    val hasBot get() = botIds.isNotEmpty()
    val hasTabs get() = tabBar in 1..4 && tabs != null
}

/** A part of the phone a tap can hit (the parts every preview has). */
internal enum class PreviewBar { STATUS, NAVI, TOP, BOTTOM, TABS }

/**
 * Where the parts rest in a screen [height] px tall ([sys] status / navigation bar, [bar] a browser bar, [tab] the
 * tab bar), as the browser lays them out: the top frame holds the top bar (unless it was moved down) and the tab bar
 * when it is above or below the top bar; the bottom frame holds the bottom bar, the top bar when moved down, and the
 * tab bar when it is above or below the bottom bar. Each frame scrolls as a whole: the top one up unless the top
 * bar is fixed, the bottom one down unless the bottom bar is fixed.
 */
internal class PreviewPlaces(
    private val look: PreviewBars, height: Float, sys: Float, private val bar: Float, private val tab: Float, landscape: Boolean = false,
) {
    val above = if (look.showStatus) sys else 0f
    val below = height - if (look.showNavi) sys else 0f
    val topAtBottom = look.hasTop && look.toBottom

    /**
     * On its side with both bars at the bottom, the phone shows them in one row, as the browser does (when the bars
     * may stand side by side): the top bar on the left.
     */
    val sideBySide = landscape && look.barsSide && topAtBottom && look.hasBot

    /** The top bar's part of that row's width (the address bar counts as four buttons, as in MyBarView.splitWidth). */
    val topShare: Float = if (!sideBySide) 1f else {
        val t = look.topIds.size + (if (ADDRESS_BAR in look.topIds) 3 else 0)
        val b = look.botIds.size + (if (ADDRESS_BAR !in look.topIds && ADDRESS_BAR in look.botIds) 3 else 0)
        t.toFloat() / (t + b)
    }
    private val tabsTop = look.hasTabs && look.tabBar <= 2
    private val tabsBot = look.hasTabs && look.tabBar >= 3

    /** Height of the top frame and of the bottom frame. */
    private val topFrameH = (if (look.hasTop && !topAtBottom) bar else 0f) + (if (tabsTop) tab else 0f)
    private val botFrameH = (if (look.hasBot) bar else 0f) + (if (topAtBottom && !sideBySide) bar else 0f) + (if (tabsBot) tab else 0f)

    /** Top of the bottom frame, or null when it is empty. */
    val frameY: Float? = if (botFrameH > 0f) below - botFrameH else null

    /** Top of the bottom frame; [below] when it is empty. */
    private val frameTop: Float = below - botFrameH

    val tabY: Float? = when {
        tabsTop -> if (look.tabBar == 1 || !look.hasTop || topAtBottom) above else above + bar
        tabsBot -> if (look.tabBar == 3) frameY else below - tab
        else -> null
    }
    val topY: Float? = when {
        !look.hasTop -> null
        topAtBottom -> frameTop + (if (tabsBot && look.tabBar == 3) tab else 0f)
        else -> above + (if (tabsTop && look.tabBar == 1) tab else 0f)
    }
    val botY: Float? = if (!look.hasBot) null else (frameTop + (if (tabsBot && look.tabBar == 3) tab else 0f) + (if (topAtBottom && !sideBySide) bar else 0f))

    /** How far the top frame moves at full scroll ([phase] 0..1): up out of sight unless fixed. */
    private fun topFrameShift(phase: Float): Float = if (look.fixTop) 0f else -phase * (above + topFrameH)

    /** How far the bottom frame moves at [phase]: down out of sight unless fixed. */
    fun frameShift(phase: Float): Float {
        val y = frameY ?: return 0f
        return if (look.fixBot) 0f else phase * (below - y)
    }

    fun topShift(phase: Float): Float = if (topAtBottom) frameShift(phase) else topFrameShift(phase)
    fun botShift(phase: Float): Float = frameShift(phase)
    fun tabShift(phase: Float): Float = if (tabsBot) frameShift(phase) else topFrameShift(phase)

    /** The page between the frames at rest: where the scroll bar runs. */
    val pageTop: Float = above + topFrameH
    val pageBottom: Float = frameY ?: below

    /** The top of the bottom frame at rest: the back to top button sits just above it (anchored to it). */
    val anchor: Float = frameY ?: below

    /** How far that anchor moves at [phase]. */
    fun anchorShift(phase: Float): Float = frameShift(phase)

    /** Height of the bottom frame (the outline of "the bars at the bottom"). */
    val bottomFrameHeight: Float get() = botFrameH

    /** The bar at [at] (px; with [slack] px around each), or null. */
    fun barAt(at: Offset, slack: Float, sys: Float): PreviewBar? {
        val y = at.y
        return when {
            look.showStatus && y < sys -> PreviewBar.STATUS
            look.showNavi && y > below -> PreviewBar.NAVI
            tabY != null && y in tabY..(tabY + tab) -> PreviewBar.TABS
            topY != null && y in (topY - slack)..(topY + bar + slack) -> if (topAtBottom) PreviewBar.BOTTOM else PreviewBar.TOP
            botY != null && y in (botY - slack)..(botY + bar + slack) -> PreviewBar.BOTTOM
            else -> null
        }
    }
}

/**
 * The phone preview of the settings pages (Screen and scrolling, Tab bar): a page scrolls down and back, the bars and
 * the tab bar follow it unless fixed, status and navigation bar are shown or not. [under] draws on the page below
 * the bars, [over] above everything on the screen (outlines), [beside] next to the phone (its side keys). A tap on
 * the screen reports where ([onTap]: the point, the places, the screen width). Without [scrolling] the page stands still.
 *
 * The phone is held the way [turn] says (by default the way the device is held); the button beside it turns it.
 * Everything drawn in and beside it can read the way from [LocalPreviewLandscape].
 */
@Composable
internal fun PhonePreview(
    look: PreviewBars,
    onTap: (Offset, PreviewPlaces, Float) -> Unit,
    under: @Composable BoxScope.(PreviewPlaces, () -> Float) -> Unit = { _, _ -> },
    over: @Composable BoxScope.(PreviewPlaces, () -> Float) -> Unit = { _, _ -> },
    beside: @Composable BoxScope.(() -> Float) -> Unit = {},
    scrolling: Boolean = true,
    turn: androidx.compose.runtime.MutableState<Boolean> = rememberPreviewTurn(),
) {
    val density = LocalDensity.current
    val dark = AppState.darkUi
    val landscape = turn.value
    // 0: at rest, 1: scrolled so far that every bar that can hide is out of sight
    val moving by rememberInfiniteTransition(label = "scroll").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "phase",
    )
    val phase = if (scrolling) moving else 0f
    var box by remember { mutableStateOf(IntSize.Zero) }
    val sysPx = with(density) { PreviewSize.sys.toPx() }
    val barPx = with(density) { PreviewSize.bar.toPx() }
    val tabH = PreviewSize.tab * ((look.tabs?.heightPct ?: 100) / 100f)
    val tabPx = with(density) { tabH.toPx() }
    val places = PreviewPlaces(look, box.height.toFloat(), sysPx, barPx, tabPx, landscape)
    val barH = PreviewSize.bar
    val frameW = PreviewSize.frameWidth(landscape)
    val frameH = PreviewSize.frameHeight(landscape)
    // the screen's short side: the page picture is as tall as the screen plus the scrolling room
    val screenTall = if (landscape) PreviewSize.screenW else PreviewSize.screenH
    androidx.compose.runtime.CompositionLocalProvider(LocalPreviewLandscape provides landscape) {
        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier.width(frameW).height(frameH)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
                    .padding(horizontal = if (landscape) 12.dp else 8.dp, vertical = if (landscape) 8.dp else 12.dp)
            ) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp))
                        .background(if (dark) Color(0xFF3F3F3F.toInt()) else Color(0xFFDADADA.toInt()))
                        .pointerInput(look, landscape) {
                            detectTapGestures { at ->
                                onTap(at, PreviewPlaces(look, size.height.toFloat(), sysPx, barPx, tabPx, landscape), size.width.toFloat())
                            }
                        },
                ) {
                    Box(Modifier.fillMaxSize().onSizeChanged { box = it }) {
                        // the page is taller than the screen and scrolls up, so no empty band shows at either end
                        Image(
                            painterResource(R.drawable.preview_matterhorn), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(screenTall + barH * 3)
                                .graphicsLayer { translationY = places.above - phase * barPx * 2f },
                        )
                        under(places) { phase }
                        // the bars: fixed ones stay, the others slide out of sight with the page (up at the top, down at the
                        // bottom; everything in the bottom frame moves as one). Side by side, the top bar takes the left part
                        // of the bottom row and the bottom bar the rest.
                        val rowW = with(density) { box.width.toDp() }
                        places.topY?.let { y ->
                            LayoutBarPicture(
                                look.topIds, barH, look.topAlpha, pageEdgeTop = places.topAtBottom,
                                (if (places.sideBySide) Modifier.width(rowW * places.topShare) else Modifier)
                                    .graphicsLayer { translationY = y + places.topShift(phase) },
                                look.tabLabel, look.barColor, look.pillColor,
                            )
                        }
                        places.botY?.let { y ->
                            LayoutBarPicture(
                                look.botIds, barH, look.botAlpha, pageEdgeTop = true,
                                (if (places.sideBySide) Modifier.offset(x = rowW * places.topShare).width(rowW * (1f - places.topShare)) else Modifier)
                                    .graphicsLayer { translationY = y + places.botShift(phase) },
                                look.tabLabel, look.barColor, look.pillColor,
                            )
                        }
                        val tabs = look.tabs
                        places.tabY?.let { y ->
                            if (tabs != null) TabStripPicture(tabs, tabH, Modifier.graphicsLayer { translationY = y + places.tabShift(phase) })
                        }
                        val statusRes = if (dark) R.drawable.sample_status_bar_b else R.drawable.sample_status_bar_w
                        if (look.showStatus) {
                            StatusBarPicture(statusRes, dark)
                        }
                        val naviRes = if (dark) R.drawable.sample_navi_bar_b else R.drawable.sample_navi_bar_w
                        if (look.showNavi) NaviBarPicture(naviRes, dark, Modifier.graphicsLayer { translationY = box.height - sysPx })
                        over(places) { phase }
                    }
                }
            }
            beside { phase }
            // turns the phone; next to its top right corner
            androidx.compose.material3.IconButton(
                onClick = { turn.value = !turn.value },
                modifier = Modifier.align(Alignment.Center).offset(x = frameW / 2 + 24.dp, y = -frameH / 2 + 20.dp).size(40.dp),
            ) {
                Icon(
                    painterResource(R.drawable.outline_preview_turn_24),
                    contentDescription = androidx.compose.ui.res.stringResource(R.string.preview_turn),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** An outline around a band of the screen [height] tall whose top is at [y] px. */
@Composable
internal fun BandOutline(y: Float, height: Dp) {
    Box(
        Modifier.offset { IntOffset(0, y.roundToInt()) }.fillMaxWidth().height(height)
            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
    )
}

/** Outline of a bar of the phone ([bar]) where it rests, as every preview marks it. */
@Composable
internal fun BoxScope.BarOutline(bar: PreviewBar, look: PreviewBars, places: PreviewPlaces) {
    val density = LocalDensity.current
    val barH = PreviewSize.bar
    when (bar) {
        PreviewBar.STATUS -> if (look.showStatus) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(PreviewSize.sys).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
        PreviewBar.NAVI -> if (look.showNavi) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(PreviewSize.sys).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)))
        PreviewBar.TOP -> places.topY?.takeIf { !places.topAtBottom }?.let { BandOutline(it, barH) }
        // the bars at the bottom move as one frame, so the outline takes all of it
        PreviewBar.BOTTOM -> places.frameY?.let { BandOutline(it, with(density) { places.bottomFrameHeight.toDp() }) }
        PreviewBar.TABS -> places.tabY?.let { BandOutline(it, PreviewSize.tab * ((look.tabs?.heightPct ?: 100) / 100f)) }
    }
}

/**
 * The status bar: the time at the left end and the icons at the right end, each at the picture's own proportions
 * (each end shows its part of it, so nothing is stretched however wide the screen), the bar colour between.
 */
@Composable
private fun StatusBarPicture(res: Int, dark: Boolean) {
    val part = PreviewSize.sysPictureW * 0.45f
    Row(Modifier.fillMaxWidth().height(PreviewSize.sys).background(if (dark) Color.Black else Color.White)) {
        for (start in listOf(true, false)) {
            if (!start) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Box(Modifier.width(part).fillMaxHeight().clip(androidx.compose.ui.graphics.RectangleShape)) {
                Image(
                    painterResource(res), null, contentScale = ContentScale.FillBounds,
                    modifier = Modifier.wrapContentWidth(if (start) Alignment.Start else Alignment.End, unbounded = true)
                        .width(PreviewSize.sysPictureW).fillMaxHeight(),
                )
            }
        }
    }
}

/**
 * The navigation bar along the bottom: the buttons in the middle, the picture at its own proportions, the bar colour
 * on both sides.
 */
@Composable
private fun NaviBarPicture(res: Int, dark: Boolean, modifier: Modifier) {
    Box(modifier.fillMaxWidth().height(PreviewSize.sys).background(if (dark) Color.Black else Color.White), contentAlignment = Alignment.Center) {
        Image(painterResource(res), null, contentScale = ContentScale.FillBounds, modifier = Modifier.width(PreviewSize.sysPictureW).fillMaxHeight())
    }
}

/**
 * The tab bar as the browser draws it, scaled down: three tabs (the second one open: outlined in the tab colour, or
 * filled with it), close buttons when on, the add button at its side, [height] tall.
 */
@Composable
internal fun TabStripPicture(tabs: PreviewTabs, height: Dp, modifier: Modifier = Modifier) {
    val dark = AppState.darkUi
    val base = if (dark) MyBarFrameColors.dark else MyBarFrameColors.light
    val accent = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.tabAccent(tabs.color, !tabs.outline, dark))
    val tabW = 144.dp * PreviewSize.SCALE * (tabs.widthPct / 100f)
    val ink = MaterialTheme.colorScheme.onSurface
    val addW = 40.dp * PreviewSize.SCALE
    Box(modifier.fillMaxWidth().height(height).background(base)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            if (tabs.add == 1) AddButton(addW, ink)
            Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(0.dp))) {
                for (i in 0 until 3) {
                    val open = i == 1
                    Box(Modifier.width(tabW).fillMaxHeight()) {
                        val fill = when {
                            !open -> if (dark) Color(0xFF212121.toInt()) else Color(0xFFF8F8F8.toInt())
                            tabs.outline -> if (dark) Color.Black else Color.White
                            else -> accent
                        }
                        Canvas(Modifier.fillMaxSize()) {
                            val inset = 2.dp.toPx()
                            val r = 4.dp.toPx()
                            drawRoundRect(fill, Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(r, r))
                            if (open && tabs.outline) {
                                drawRoundRect(accent, Offset(inset / 2, inset / 2), Size(size.width - inset, size.height - inset), CornerRadius(r, r), style = Stroke(1.dp.toPx()))
                            }
                        }
                        val onFill = open && !tabs.outline
                        val text = if (onFill) Color.White else ink.copy(alpha = 0.55f)
                        // favicon and a line for the title
                        Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(7.dp).background(text, CircleShape))
                        Box(
                            Modifier.align(Alignment.CenterStart).padding(start = 16.dp, end = if (tabs.close) 14.dp else 6.dp)
                                .fillMaxWidth().height(2.dp).background(text, RoundedCornerShape(1.dp))
                        )
                        if (tabs.close) {
                            Icon(
                                painterResource(if (dark || onFill) R.drawable.outline_close_white_18 else R.drawable.outline_close_black_18), null,
                                tint = text, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 3.dp).size(9.dp),
                            )
                        }
                    }
                }
            }
            if (tabs.add == 3) AddButton(addW, ink)
        }
    }
}

@Composable
private fun AddButton(width: Dp, ink: Color) {
    Box(Modifier.width(width).fillMaxHeight(), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.outline_add_black_24), null, tint = ink, modifier = Modifier.size(12.dp))
    }
}

/** A round button of the browser on the phone, its top left at [x], [y] px, [size] wide, in [argb] with [icon]; ringed while [flash]. */
@Composable
internal fun PreviewRoundButton(x: Float, y: Float, size: Dp, argb: Int, icon: Int, flash: Boolean) {
    Box(
        Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.size(size)
            .background(Color(argb), CircleShape).border(1.dp, Color(0x33000000), CircleShape)
            .then(if (flash) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), null, tint = Color.White, modifier = Modifier.size(size * 0.6f)) }
}

/**
 * A floating button's transparency row ([title], the settings search finds it by it; [stored]: 0–90 % or [ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME]): until one
 * is set it follows the theme's transparency slider (said under the title, [base] at the slider's 0); Reset goes back
 * to it (2026-12-08). [onLive] follows the finger for the previews.
 */
@Composable
internal fun ButtonAlphaRow(
    title: String, stored: Int, enabled: Boolean, onSet: (Int) -> Unit, onLive: (Int) -> Unit,
    base: Int = MainConst.BUTTON_ALPHA,
) {
    val follows = stored < 0
    ch.opumlabs.opumbrowser.ui.components.SettingSliderRow(
        title = title,
        value = ch.opumlabs.opumbrowser.pref.ButtonTint.alphaOf(stored, base), range = 0..90, label = { "$it%" },
        summary = if (follows && enabled) androidx.compose.ui.res.stringResource(ch.opumlabs.opumbrowser.R.string.button_alpha_theme) else null,
        onValueChange = onSet, enabled = enabled,
        below = { v -> androidx.compose.runtime.LaunchedEffect(v) { onLive(v) } },
        onReset = { onSet(ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }, resetEnabled = !follows,
    )
}

/**
 * A floating button's colour as circles (the preset colours) at its [transparency], the chosen one ticked; greyed
 * with [reason] while not [enabled]. Until a colour is picked the button follows the theme's colour
 * ([ch.opumlabs.opumbrowser.pref.ButtonTint.THEME], said under the title); Reset goes back to it (2026-12-08).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ButtonColorCircles(title: String, enabled: Boolean, reason: String?, selected: Int, transparency: Int, onPick: (Int) -> Unit) {
    val theme = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(
                    title, style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                )
                if (enabled && selected == theme) androidx.compose.material3.Text(
                    androidx.compose.ui.res.stringResource(ch.opumlabs.opumbrowser.R.string.button_color_theme),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.material3.TextButton(onClick = { onPick(theme) }, enabled = enabled && selected != theme) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(ch.opumlabs.opumbrowser.R.string.reset))
            }
        }
        if (!enabled && reason != null) {
            androidx.compose.material3.Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(top = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            MainConst.gradientColors.forEach { argb ->
                Box(
                    Modifier.size(34.dp)
                        .background(Color(argb).copy(alpha = (100 - transparency) / 100f * (if (enabled) 1f else 0.38f)), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable(enabled = enabled) { onPick(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (argb == selected) Icon(ch.opumlabs.opumbrowser.ui.components.Sym.Check, contentDescription = null, tint = Color.White)
                }
            }
        }
    }
}

