package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ColorWheelPicker
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsJump
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.ui.theme.ThemeChoice
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.WebData

/**
 * Settings › Appearance › Theme and colours (2026-11-25, was part of Appearance): the colours (System, Neutral or an
 * own colour from the wheel), light / dark, whether the bars take the own colour, and the site's colour in the address
 * bar. The phone preview of the other pages ([PhonePreview]) shows the bars in the theme; a tap on a bar jumps to the
 * colour. The Glass switch and the bars' transparency (one value for both bars) sit together. Rows that do nothing in the current state stay, greyed, with a line saying why (so the search finds them).
 */
class ThemeSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        var tick by remember { mutableIntStateOf(0) }
        var flash by remember { mutableStateOf(false) }
        LaunchedEffect(flash) { if (flash) { kotlinx.coroutines.delay(1800); flash = false } }
        var jump by remember { mutableStateOf<SettingsJump?>(null) }
        var resetting by remember { mutableStateOf(false) }
        val own = "$tick".let { BrowserSettings.colorTheme.value }
        // the bars' transparency while the slider is dragged (written when the finger lifts)
        var liveAlpha by remember(tick) { mutableIntStateOf(EditorSettings.botAlpha.value.coerceIn(0, 90)) }

        SettingsScaffold(
            title = stringResource(R.string.appear_theme_page),
            onBack = { finish() },
            onReset = { resetting = true },
            jumpTo = jump,
            above = {
                val bars = "$tick".let {
                    PreviewBars(
                        BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, BrowserSettings.fixTop.value, BrowserSettings.fixBot.value,
                        PdfSettings.topToBottom.value,
                        TextFormat.parseIntList(MainSettings.topItems.value)?.toList().orEmpty(),
                        TextFormat.parseIntList(MainSettings.botItems.value)?.toList().orEmpty(),
                        liveAlpha, liveAlpha,
                        BrowserSettings.tabBar.value, currentPreviewTabs(),
                    )
                }
                val density = LocalDensity.current
                PhonePreview(
                    bars,
                    onTap = { at, places, _ ->
                        val bar = with(density) { places.barAt(at, 6.dp.toPx(), PreviewSize.sys.toPx()) }
                        if (bar == PreviewBar.TOP || bar == PreviewBar.BOTTOM || bar == PreviewBar.TABS) {
                            flash = true
                            jump = SettingsJump(getString(R.string.color_title))
                        }
                    },
                    over = { places, _ ->
                        if (flash) {
                            BarOutline(PreviewBar.TOP, bars, places)
                            BarOutline(PreviewBar.BOTTOM, bars, places)
                        }
                    },
                    scrolling = false,
                )
                Text(
                    stringResource(R.string.look_tap_guide), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                )
            },
        ) {
            // two independent choices ([ThemeChoice], shared with the first-start wizard): the colours, and light / dark
            // (the menu's Day / Night switch changes only the mode)
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.color_title),
                    options = listOf(
                        stringResource(R.string.system_name), stringResource(R.string.theme_neutral),
                        stringResource(R.string.theme_own_color),
                    ),
                    selectedIndex = "$tick".let { ThemeChoice.currentColor() },
                    onSelect = { choice -> ThemeChoice.chooseColor(this@ThemeSettingsActivity, choice); tick++ },
                )
            }
            if (own) {
                item {
                    ColorWheelPicker(
                        color = "$tick".let { BrowserSettings.themeColor.value },
                        // live: the page and the preview re-colour while dragging; written to the file when the drag ends
                        onChange = { BrowserSettings.editLocal { set(BrowserSettings.themeColor, it) }; WebData.resetTextSizePref(); tick++ },
                        onCommit = { BrowserSettings.edit(context) { set(BrowserSettings.themeColor, it) }; WebData.resetTextSizePref(); tick++ },
                        wheelDescription = stringResource(R.string.theme_color_wheel),
                        brightnessLabel = stringResource(R.string.brightness),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.theme_mode),
                    options = listOf(
                        stringResource(R.string.system_name), stringResource(R.string.theme_light),
                        stringResource(R.string.theme_dark),
                    ),
                    selectedIndex = "$tick".let { ThemeChoice.currentMode() },
                    onSelect = { choice -> ThemeChoice.chooseMode(this@ThemeSettingsActivity, choice); tick++ },
                )
            }
            // the glass look (2026-12-02): see-through bars and menus, the page blurred behind menus and dialogs
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.glass_look),
                    summary = stringResource(R.string.glass_look_summary),
                    checked = "$tick".let { BrowserSettings.glass.value },
                    onCheckedChange = { on -> BrowserSettings.edit(context) { set(BrowserSettings.glass, on) }; tick++ },
                )
            }
            // one transparency for both bars (2026-12-03, moved here from the layout editor's per-bar sliders); apart
            // from Glass on purpose: see-through bars without the blur stay possible
            item {
                SettingSliderRow(
                    title = stringResource(R.string.color_alpha), value = "$tick".let { EditorSettings.botAlpha.value.coerceIn(0, 90) },
                    // with Glass it also sets the frosted start-page cards and the menus (owner, 2026-12-06)
                    summary = stringResource(R.string.transparency_summary),
                    range = 0..90, label = { "$it%" },
                    onValueChange = { v -> EditorSettings.edit(context) { set(EditorSettings.botAlpha, v); set(EditorSettings.topAlpha, v) }; tick++ },
                    below = { v -> LaunchedEffect(v) { liveAlpha = v } },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.theme_color_bars),
                    summary = if (own) null else stringResource(R.string.theme_bars_own_only),
                    checked = "$tick".let { own && BrowserSettings.colorBars.value },
                    enabled = own,
                    onCheckedChange = { on ->
                        BrowserSettings.edit(context) { set(BrowserSettings.colorBars, on) }
                        WebData.resetTextSizePref()
                        tick++
                    },
                )
            }
            // the site's colour in the address bar; not while the bars take the theme colour
            item {
                val free = "$tick".let { BrowserSettings.headMode() != 2 }
                SettingSwitchRow(
                    title = stringResource(R.string.theme_site_color),
                    summary = if (free) null else stringResource(R.string.site_color_off),
                    checked = "$tick".let { free && BrowserSettings.themeHead.value == 1 },
                    enabled = free,
                    onCheckedChange = { on -> BrowserSettings.edit(context) { set(BrowserSettings.themeHead, if (on) 1 else 0) }; tick++ },
                )
            }
            settingsFooter(getString(R.string.site_theme_info))
        }

        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    tick++
                    refreshTheme()
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Restores the defaults of this page (the theme follows the system again, in its colours). */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (!BrowserSettings.themeSys.isDefault) BrowserSettings.reset(context, listOf(BrowserSettings.themeSys))
            if (BrowserSettings.themeUi.value != 0) { BrowserSettings.editLocal { set(BrowserSettings.themeUi, 0) }; AppState.setThemeDark(false); PrefSet.removeNow(context, 14, "mThemeUi") }
            if (BrowserSettings.themeHead.value != 1) BrowserSettings.reset(context, listOf(BrowserSettings.themeHead))
            if (BrowserSettings.colorTheme.value || !BrowserSettings.themeColor.isDefault || BrowserSettings.colorBars.value) BrowserSettings.reset(context, listOf(BrowserSettings.colorTheme, BrowserSettings.themeColor, BrowserSettings.colorBars))
            if (!BrowserSettings.glass.value) BrowserSettings.reset(context, listOf(BrowserSettings.glass))
            if (EditorSettings.botAlpha.value != 0 || EditorSettings.topAlpha.value != 0) EditorSettings.reset(context, listOf(EditorSettings.botAlpha, EditorSettings.topAlpha))
            if (BrowserSettings.wallColors.value != 1) BrowserSettings.edit(context) { set(BrowserSettings.wallColors, 1) } // System colours, as on a new install
            if (BrowserSettings.headIndex.value != 16) { BrowserSettings.editLocal { set(BrowserSettings.headIndex, 16) }; WebData.resetTextSizePref(); PrefSet.removeNow(context, 14, "mHeadIndex") }
            WebData.applyNightMode()
        }
    }
}
