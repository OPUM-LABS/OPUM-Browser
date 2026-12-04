package ch.opumlabs.opumbrowser.ui.settings

import android.app.Activity
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.PrefZtri
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ColumnCountDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsDivider
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref

/** The start page's settings (opened from its ⋮ menu): favourites, tiles, picture of the day and more. */
class QuickSettingsActivity : OpumComposeActivity() {
    private var startSmall = false
    private var startPlus = false
    private var startPort = 0
    private var startLand = 0
    private var startUse = false
    private var startTiles = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        startUse = ZtriSettings.quickUse.value
        startTiles = ZtwoSettings.tilesUse.value
        startSmall = PdfSettings.quickSmall.value
        startPlus = ZtriSettings.quickPlus.value
        startPort = ZtriSettings.quickPort.value
        startLand = ZtriSettings.quickLand.value
        super.onCreate(savedInstanceState)
    }

    override fun finish() {
        val changed = !(startSmall == PdfSettings.quickSmall.value && startPlus == ZtriSettings.quickPlus.value && startPort == ZtriSettings.quickPort.value && startLand == ZtriSettings.quickLand.value)
        val reload = startUse != ZtriSettings.quickUse.value || startTiles != ZtwoSettings.tilesUse.value
        if (changed || reload) {
            val result = Intent()
            if (changed) result.putExtra("change", true)
            if (reload) result.putExtra("reload", true)
            setResult(Activity.RESULT_OK, result)
        }
        super.finish()
    }

    @Composable
    override fun Content() {
        val context: Context = this
        val use = rememberPref({ ZtriSettings.quickUse.value }) { ZtriSettings.edit(context) { set(ZtriSettings.quickUse, it) } }
        // The switch shows "big icon", the stored preference is the opposite ("small").
        val bigIcon = rememberPref({ !PdfSettings.quickSmall.value }) { PdfSettings.edit(context) { set(PdfSettings.quickSmall, !it) } }
        val plus = rememberPref({ ZtriSettings.quickPlus.value }) { ZtriSettings.edit(context) { set(ZtriSettings.quickPlus, it) } }
        val tiles = rememberPref({ ZtwoSettings.tilesUse.value }) { ZtwoSettings.edit(context) { set(ZtwoSettings.tilesUse, it) } }
        // off here takes the picture away too (the start page is redrawn when the browser comes back)
        val daily = rememberPref({ ch.opumlabs.opumbrowser.quick.DailyPicture.enabled() }) {
            ch.opumlabs.opumbrowser.quick.DailyPicture.setEnabled(context, it)
            if (!it) ch.opumlabs.opumbrowser.quick.DailyPicture.clear(applicationContext)
        }
        val dailySource = rememberPref({ ch.opumlabs.opumbrowser.quick.DailyPicture.source() }) {
            ch.opumlabs.opumbrowser.quick.DailyPicture.setSource(context, it)
        }
        var showColumns by remember { mutableStateOf(false) }
        var resetting by remember { mutableStateOf(false) }

        // named after the page it sets up (owner, 2026-12-04): favourites, tiles, picture of the day and more
        SettingsScaffold(
            title = stringResource(R.string.start_page),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            item { SettingSwitchRow(stringResource(R.string.quick_home), use.value, use::set) }
            settingsDivider()
            item { SettingSwitchRow(stringResource(R.string.big_icon), bigIcon.value, bigIcon::set) }
            item { SettingSwitchRow(stringResource(R.string.add_icon), plus.value, plus::set) }
            item { SettingRow(title = stringResource(R.string.column_count), onClick = { showColumns = true }) }
            settingsFooter(getString(R.string.quick_guide_1) + "\n" + getString(R.string.quick_guide_2))
            settingsDivider()
            item { SettingSwitchRow(stringResource(R.string.home_tiles), tiles.value, tiles::set, summary = stringResource(R.string.home_tiles_summary)) }
            item { SettingSwitchRow(stringResource(R.string.daily_picture), daily.value, daily::set, summary = stringResource(R.string.daily_picture_summary)) }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.daily_picture_source),
                    // names of the services, the same in every language
                    options = listOf("Wikipedia", "Bing"),
                    selectedIndex = dailySource.value,
                    onSelect = dailySource::set,
                )
            }
            settingsFooter(getString(R.string.daily_picture_source_info))
        }

        if (showColumns) {
            ColumnCountDialog(
                title = stringResource(R.string.column_count),
                labels = listOf(stringResource(R.string.view_port), stringResource(R.string.view_land)),
                values = listOf(ZtriSettings.quickPort.value, ZtriSettings.quickLand.value),
                options = listOf(2, 3, 4, 5, 6, 7),
                onApply = { (port, land) ->
                    if (ZtriSettings.quickPort.value != port || ZtriSettings.quickLand.value != land) {
                        ZtriSettings.editLocal { set(ZtriSettings.quickPort, port) }
                        ZtriSettings.editLocal { set(ZtriSettings.quickLand, land) }
                        val prefs = PrefZtri.get(context)
                        prefs.putInt(ZtriSettings.quickPort.value, "mQuickPort")
                        prefs.putInt(ZtriSettings.quickLand.value, "mQuickLand")
                        prefs.saveAsync()
                    }
                },
                onDismiss = { showColumns = false },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    use.reload(ZtriSettings.quickUse.value)
                    bigIcon.reload(!PdfSettings.quickSmall.value)
                    plus.reload(ZtriSettings.quickPlus.value)
                    tiles.reload(ZtwoSettings.tilesUse.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** Restores the defaults of this page. */
    private fun resetToDefaults(context: Context) {
        if (!ZtriSettings.quickUse.value) ZtriSettings.reset(context, listOf(ZtriSettings.quickUse))
        if (!PdfSettings.quickSmall.value) PdfSettings.reset(context, listOf(PdfSettings.quickSmall))
        if (!ZtriSettings.quickPlus.value) ZtriSettings.reset(context, listOf(ZtriSettings.quickPlus))
        if (!ZtwoSettings.tilesUse.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.tilesUse))
        if (ZtriSettings.quickPort.value != 5 || ZtriSettings.quickLand.value != 5) {
            ZtriSettings.editLocal { set(ZtriSettings.quickPort, 5) }
            ZtriSettings.editLocal { set(ZtriSettings.quickLand, 5) }
            val prefs = PrefZtri.get(context)
            prefs.removeKey("mQuickPort")
            prefs.removeKey("mQuickLand")
            prefs.save()
        }
    }
}
