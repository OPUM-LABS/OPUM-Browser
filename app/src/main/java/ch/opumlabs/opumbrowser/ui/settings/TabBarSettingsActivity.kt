package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ActionPickerSheet
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsJump
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Settings › Tabs › Tab bar and tab button (2026-11-25): the phone preview of Screen and scrolling ([PhonePreview])
 * with the tab bar where it goes and as it looks, and the tab button showing what it counts. Tapping the tab bar or
 * the tab button jumps to its options. Everything was on the Tabs page before, the position and the looks in two
 * dialogs.
 */
class TabBarSettingsActivity : OpumComposeActivity() {

    /** The parts of the preview that can be tapped, and the title of the row each one jumps to. */
    private enum class Part(val row: Int) { TABS(R.string.show_tab_bar), BUTTON(R.string.tab_indicator) }

    @Composable
    override fun Content() {
        val context: Context = this
        val tabBar = rememberPref({ BrowserSettings.tabBar.value }) { ch.opumlabs.opumbrowser.pref.FeatureSwitch.setTabBarPlace(context, it) }
        val outline = rememberPref({ BrowserSettings.tabAccent.value }) { BrowserSettings.edit(context) { set(BrowserSettings.tabAccent, it) } }
        val color = rememberPref({ BrowserSettings.tabColor.value.let { if (it in MainConst.tabColors.indices) it else ch.opumlabs.opumbrowser.pref.ButtonTint.TAB_THEME } }) {
            BrowserSettings.edit(context) { set(BrowserSettings.tabColor, it) }
        }
        val add = rememberPref({ PdfSettings.tabAdd.value }) { PdfSettings.edit(context) { set(PdfSettings.tabAdd, it) } }
        val close = rememberPref({ PdfSettings.tabClose.value }) { PdfSettings.edit(context) { set(PdfSettings.tabClose, it) } }
        // width and height in % of the default (stored in px, as the browser reads them)
        val width = rememberPref({ Math.round(PdfSettings.tabWidth.value * 100f / MainApp.dp144).coerceIn(50, 200) }) {
            PdfSettings.edit(context) { set(PdfSettings.tabWidth, Math.round(it * MainApp.dp144 / 100f)) }
        }
        val height = rememberPref({ Math.round(PdfSettings.tabHeight.value * 100f / MainApp.dp40).coerceIn(50, 200) }) {
            PdfSettings.edit(context) { set(PdfSettings.tabHeight, Math.round(it * MainApp.dp40 / 100f)) }
        }
        val swipeUp = rememberPref({ BrowserSettings.tabSwipeUp.value }) { BrowserSettings.edit(context) { set(BrowserSettings.tabSwipeUp, it) } }
        val swipeDown = rememberPref({ BrowserSettings.tabSwipeDown.value }) { BrowserSettings.edit(context) { set(BrowserSettings.tabSwipeDown, it) } }
        val indicator = rememberPref({ ZtwoSettings.tabIndi.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.tabIndi, it) } }
        val loop = rememberPref({ ZtwoSettings.tabLoop.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.tabLoop, it) } }
        val anim = rememberPref({ AlbumSettings.tabAnim.value }) { AlbumSettings.edit(context) { set(AlbumSettings.tabAnim, it) } }
        val railRight = rememberPref({ ZoneSettings.tabRailRight.value }) { ZoneSettings.edit(context) { set(ZoneSettings.tabRailRight, it) } }
        val picture = rememberPref({ ZoneSettings.tabPicture.value }) { ZoneSettings.edit(context) { set(ZoneSettings.tabPicture, it) } }
        // where the overview's tabs start (also in its ⋮ menu); searchable here too (2026-12-04)
        val tabsStart = rememberPref({ ZtwoSettings.tabCurrentPos.value.coerceIn(0, 2) }) { value ->
            ZtwoSettings.edit(context) {
                set(ZtwoSettings.tabCurrentPos, value)
                set(ZtwoSettings.tabDown, value == 2) // the old "At the bottom" switch, kept in step
            }
        }
        // read again when coming back from the bar editor
        var tick by remember { mutableIntStateOf(0) }
        OnScreenResume { tick++ }
        @Suppress("UNUSED_VARIABLE") val read = tick
        // the sizes while their sliders are dragged, so the preview follows the finger
        var liveWidth by remember { mutableIntStateOf(width.value) }
        var liveHeight by remember { mutableIntStateOf(height.value) }
        var choosing by remember { mutableIntStateOf(0) } // 1 tab bar place, 6 / 7 swipe up / down, 8 where the overview's tabs start
        var picker by remember { mutableIntStateOf(0) }   // 6 or 7: action picker
        var selected by remember { mutableStateOf<Part?>(null) }
        // the outline only marks the part for a moment
        LaunchedEffect(selected) { if (selected != null) { kotlinx.coroutines.delay(1800); selected = null } }
        var jump by remember { mutableStateOf<SettingsJump?>(null) }
        var resetting by remember { mutableStateOf(false) }

        SettingsScaffold(
            title = stringResource(R.string.tab_bar_page),
            onBack = { finish() },
            onReset = { resetting = true },
            jumpTo = jump,
            above = {
                val bars = PreviewBars(
                    BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, BrowserSettings.fixTop.value, BrowserSettings.fixBot.value,
                    PdfSettings.topToBottom.value,
                    TextFormat.parseIntList(MainSettings.topItems.value)?.toList().orEmpty(),
                    TextFormat.parseIntList(MainSettings.botItems.value)?.toList().orEmpty(),
                    EditorSettings.topAlpha.value.coerceIn(0, 90), EditorSettings.botAlpha.value.coerceIn(0, 90),
                    tabBar.value, PreviewTabs(outline.value, color.value, add.value, close.value, liveWidth, liveHeight),
                    // the second of three tabs is open
                    if (indicator.value) "2/3" else "3",
                )
                TabPreview(bars, selected) { part ->
                    selected = part
                    jump = SettingsJump(getString(part.row))
                }
                Text(
                    stringResource(R.string.look_tap_guide), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
            },
        ) {
            settingsHeader(getString(R.string.hd_tab_bar))
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.show_tab_bar),
                    value = stringResource(tabBarPlaceLabel(tabBar.value)),
                    onClick = { choosing = 1 },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.sub_line), checked = outline.value,
                    onCheckedChange = { selected = Part.TABS; outline.set(it) }, enabled = tabBar.value != 0,
                )
            }
            item {
                TabColorRow(
                    title = stringResource(R.string.color_title), selected = color.value, enabled = tabBar.value != 0,
                ) { selected = Part.TABS; color.set(it) }
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.add_icon),
                    options = MainConst.scrollPosValues.map { stringResource(MainConst.scrollPosNames[it]) },
                    selectedIndex = MainConst.scrollPosValues.indexOf(add.value).coerceAtLeast(0),
                    onSelect = { selected = Part.TABS; add.set(MainConst.scrollPosValues[it]) },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.close_icon), checked = close.value,
                    onCheckedChange = { selected = Part.TABS; close.set(it) }, enabled = tabBar.value != 0,
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.size_width), value = width.value, range = 50..200,
                    onValueChange = { width.set(it); liveWidth = it }, label = { "$it%" }, enabled = tabBar.value != 0,
                    below = { v -> LaunchedEffect(v) { liveWidth = v } },
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.size_height), value = height.value, range = 50..200,
                    onValueChange = { height.set(it); liveHeight = it }, label = { "$it%" }, enabled = tabBar.value != 0,
                    below = { v -> LaunchedEffect(v) { liveHeight = v } },
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.tab_swipe_up),
                    value = stringResource(ImageUtil.menuIconAt(swipeUp.value)),
                    onClick = { choosing = 6 },
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.tab_swipe_dn),
                    value = stringResource(ImageUtil.menuIconAt(swipeDown.value)),
                    onClick = { choosing = 7 },
                )
            }
            settingsHeader(getString(R.string.hd_tab_button))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.tab_indicator), checked = indicator.value,
                    onCheckedChange = { selected = Part.BUTTON; indicator.set(it) },
                )
            }
            item {
                SettingSwitchRow(title = stringResource(R.string.tab_loop), checked = loop.value, onCheckedChange = loop::set)
            }
            item {
                SettingSwitchRow(title = stringResource(R.string.use_tab_anim), checked = anim.value, onCheckedChange = anim::set)
            }
            settingsFooter(getString(R.string.tab_indi_info) + "\n" + getString(R.string.tab_loop_info))
            settingsHeader(getString(R.string.hd_tab_overview))
            item {
                // only a phone on its side puts the controls in a side rail; on a tablet it can never apply (2026-12-04)
                SettingSwitchRow(
                    title = stringResource(R.string.tab_rail_right), summary = stringResource(R.string.tab_rail_info),
                    checked = railRight.value, onCheckedChange = railRight::set,
                    enabled = ch.opumlabs.opumbrowser.ui.browser.TabOverviewSizes.railPossible(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp),
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.tab_picture), summary = stringResource(R.string.tab_picture_info),
                    checked = picture.value, onCheckedChange = picture::set,
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.tab_current_pos),
                    value = stringResource(tabsStartLabels[tabsStart.value]),
                    onClick = { choosing = 8 },
                )
            }
        }

        val places = remember(choosing) { tabBarPlaces() }
        when (choosing) {
            1 -> ChoiceDialog(
                title = stringResource(R.string.show_tab_bar),
                options = places.map { stringResource(it.second) },
                selectedIndex = placeIndex(places, tabBar.value),
                onSelect = { index -> selected = Part.TABS; tabBar.set(places[index].first) },
                onDismiss = { choosing = 0 },
            )
            8 -> ChoiceDialog(
                title = stringResource(R.string.tab_current_pos),
                options = tabsStartLabels.map { stringResource(it) },
                selectedIndex = tabsStart.value,
                onSelect = { tabsStart.set(it) },
                onDismiss = { choosing = 0 },
            )
            6, 7 -> {
                val which = choosing
                ChoiceDialog(
                    title = stringResource(if (which == 6) R.string.tab_swipe_up else R.string.tab_swipe_dn),
                    options = listOf(stringResource(R.string.do_change), stringResource(R.string.not_used)),
                    selectedIndex = -1,
                    onSelect = { index ->
                        if (index == 0) picker = which else (if (which == 6) swipeUp else swipeDown).set(0)
                    },
                    onDismiss = { choosing = 0 },
                )
            }
        }
        if (picker != 0) {
            val state = if (picker == 6) swipeUp else swipeDown
            ActionPickerSheet(
                selectedId = state.value,
                onSelect = { id -> if (id in 0 until MainConst.mainMenuNames.size) state.set(id) },
                onDismiss = { picker = 0 },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    tabBar.reload(BrowserSettings.tabBar.value); outline.reload(BrowserSettings.tabAccent.value); color.reload(BrowserSettings.tabColor.value)
                    add.reload(PdfSettings.tabAdd.value); close.reload(PdfSettings.tabClose.value)
                    width.reload(100); height.reload(100); liveWidth = 100; liveHeight = 100
                    swipeUp.reload(BrowserSettings.tabSwipeUp.value); swipeDown.reload(BrowserSettings.tabSwipeDown.value)
                    indicator.reload(ZtwoSettings.tabIndi.value); loop.reload(ZtwoSettings.tabLoop.value)
                    anim.reload(AlbumSettings.tabAnim.value); railRight.reload(ZoneSettings.tabRailRight.value)
                    picture.reload(ZoneSettings.tabPicture.value)
                    tabsStart.reload(ZtwoSettings.tabCurrentPos.value.coerceIn(0, 2))
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** The phone with the tab bar; a tap on the tab bar or on a bar with the tab button reports that part. */
    @Composable
    private fun TabPreview(bars: PreviewBars, selected: Part?, onTap: (Part) -> Unit) {
        val density = LocalDensity.current
        PhonePreview(
            bars,
            onTap = { at, places, _ ->
                val bar = with(density) { places.barAt(at, 6.dp.toPx(), PreviewSize.sys.toPx()) }
                val part = when (bar) {
                    PreviewBar.TABS -> Part.TABS
                    PreviewBar.TOP -> if (TAB_LIST in bars.topIds) Part.BUTTON else null
                    PreviewBar.BOTTOM -> if (TAB_LIST in bars.botIds || (places.topAtBottom && TAB_LIST in bars.topIds)) Part.BUTTON else null
                    else -> null
                }
                if (part != null) onTap(part)
            },
            over = { places, _ ->
                when (selected) {
                    Part.TABS -> BarOutline(PreviewBar.TABS, bars, places)
                    // the bar that holds the tab button
                    Part.BUTTON -> BarOutline(if (TAB_LIST in bars.topIds && !places.topAtBottom) PreviewBar.TOP else PreviewBar.BOTTOM, bars, places)
                    null -> Unit
                }
            },
            // the page does not need to move here: nothing on it depends on scrolling
            scrolling = false,
        )
    }

    /** The tab colours as circles, the chosen one ticked. */
    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun TabColorRow(title: String, selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
        val theme = ch.opumlabs.opumbrowser.pref.ButtonTint.TAB_THEME
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // until a colour is picked the current tab takes the theme's colour; Reset goes back to it (2026-12-08)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title, style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.38f),
                    )
                    if (enabled && selected == theme) Text(
                        stringResource(R.string.button_color_theme), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.TextButton(onClick = { onSelect(theme) }, enabled = enabled && selected != theme) {
                    Text(stringResource(R.string.reset))
                }
            }
            FlowRow(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MainConst.tabColors.forEachIndexed { index, argb ->
                    Box(
                        Modifier.size(34.dp).background(Color(argb).copy(alpha = if (enabled) 1f else 0.38f), CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable(enabled = enabled) { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (index == selected) Icon(Sym.Check, contentDescription = null, tint = Color.White)
                    }
                }
            }
        }
    }

    companion object {
        /** The tab button's id in the bars. */
        private const val TAB_LIST = 30

        /** Order of the tab bar places in the choice, and their labels (index = value: 0 none, 1 / 2 by the top bar, 3 / 4 by the bottom bar). */
        /**
         * The places the tab bar can go, named after the bars there are now (owner 2026-12-11: "Above top bar" made no
         * sense without a top bar): (stored value, label). Without a bar at the top, above and below it are the same
         * place (the screen's top); the same at the bottom; with the top bar moved down both bars are at the bottom.
         * The stored values stay 0 – 4 (`BrowserSettings.tabBar`), so nothing changes when the bars are moved later.
         */
        fun tabBarPlaces(
            topButtons: Boolean = !ch.opumlabs.opumbrowser.pref.store.MainSettings.topItems.value.isNullOrEmpty(),
            bottomButtons: Boolean = !ch.opumlabs.opumbrowser.pref.store.MainSettings.botItems.value.isNullOrEmpty(),
            moved: Boolean = PdfSettings.topToBottom.value,
        ): List<Pair<Int, Int>> {
            val places = ArrayList<Pair<Int, Int>>()
            if (topButtons && !moved) {
                places += 1 to R.string.above_top
                places += 2 to R.string.below_top
            } else {
                places += 1 to R.string.tab_bar_screen_top
            }
            when ((if (bottomButtons) 1 else 0) + (if (topButtons && moved) 1 else 0)) {
                0 -> places += 3 to R.string.tab_bar_screen_bottom
                1 -> { places += 3 to R.string.above_bot; places += 4 to R.string.below_bot }
                else -> { places += 3 to R.string.above_bots; places += 4 to R.string.below_bots }
            }
            places += 0 to R.string.not_show
            return places
        }

        /** Which of [places] the stored [value] is (a value whose place merged with its neighbour shows as that one). */
        fun placeIndex(places: List<Pair<Int, Int>>, value: Int): Int {
            places.indexOfFirst { it.first == value }.takeIf { it >= 0 }?.let { return it }
            val same = when (value) { 2 -> 1; 4 -> 3; else -> 0 }
            return places.indexOfFirst { it.first == same }.coerceAtLeast(0)
        }

        /** The label for the stored tab bar [value] with the bars as they are now. */
        fun tabBarPlaceLabel(value: Int, places: List<Pair<Int, Int>> = tabBarPlaces()): Int = places[placeIndex(places, value)].second
        /** "Tabs start" in the tab overview, by `ZtwoSettings.tabCurrentPos` (0 follow the address bar, 1 top, 2 bottom). */
        val tabsStartLabels: IntArray = intArrayOf(R.string.pos_like_address, R.string.at_top, R.string.at_bottom)

        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (BrowserSettings.tabBar.value != 0) BrowserSettings.reset(context, listOf(BrowserSettings.tabBar))
            if (!BrowserSettings.tabAccent.value) BrowserSettings.reset(context, listOf(BrowserSettings.tabAccent))
            if (!BrowserSettings.tabColor.isDefault) BrowserSettings.reset(context, listOf(BrowserSettings.tabColor))
            if (PdfSettings.tabAdd.value != 3 || !PdfSettings.tabClose.value || PdfSettings.tabWidth.value != MainApp.dp144 || PdfSettings.tabHeight.value != MainApp.dp40) {
                PdfSettings.reset(context, listOf(PdfSettings.tabAdd, PdfSettings.tabClose, PdfSettings.tabWidth, PdfSettings.tabHeight))
            }
            if (BrowserSettings.tabSwipeUp.value != 30) BrowserSettings.reset(context, listOf(BrowserSettings.tabSwipeUp))
            if (BrowserSettings.tabSwipeDown.value != 38) BrowserSettings.reset(context, listOf(BrowserSettings.tabSwipeDown))
            if (ZtwoSettings.tabIndi.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.tabIndi))
            if (!ZtwoSettings.tabLoop.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.tabLoop))
            if (!AlbumSettings.tabAnim.value) AlbumSettings.reset(context, listOf(AlbumSettings.tabAnim))
            if (ZoneSettings.tabRailRight.value) ZoneSettings.reset(context, listOf(ZoneSettings.tabRailRight))
            if (ZoneSettings.tabPicture.value) ZoneSettings.reset(context, listOf(ZoneSettings.tabPicture))
            if (ZtwoSettings.tabCurrentPos.value != 0 || ZtwoSettings.tabDown.value) {
                ZtwoSettings.reset(context, listOf(ZtwoSettings.tabCurrentPos, ZtwoSettings.tabDown))
            }
        }
    }
}
