package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
import ch.opumlabs.opumbrowser.ui.components.ActionPickerSheet
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref

/**
 * Settings › Toolbars & controls › Buttons on the page › Scroll stick (2026-12-12): on or off, also in the tab overview,
 * its speed and what a tap on it does ([ch.opumlabs.opumbrowser.ui.browser.StickView]).
 */
class StickSettingsActivity : OpumComposeActivity() {
    @Composable
    override fun Content() {
        val context: Context = this
        val on = rememberPref({ FloatSettings.stickOn.value }) { FloatSettings.edit(context) { set(FloatSettings.stickOn, it) } }
        val tabs = rememberPref({ FloatSettings.stickTabs.value }) { FloatSettings.edit(context) { set(FloatSettings.stickTabs, it) } }
        val speed = rememberPref({ FloatSettings.stickSpeed.value }) { FloatSettings.edit(context) { set(FloatSettings.stickSpeed, it) } }
        val tap = rememberPref({ FloatSettings.stickAction.value }) { FloatSettings.edit(context) { set(FloatSettings.stickAction, it) } }
        var picking by remember { mutableStateOf(false) }
        var resetting by remember { mutableStateOf(false) }

        SettingsScaffold(
            title = stringResource(R.string.scroll_stick),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.scroll_stick),
                    summary = stringResource(R.string.stick_sum),
                    checked = on.value, onCheckedChange = on::set,
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.stick_tabs),
                    checked = tabs.value, onCheckedChange = tabs::set, enabled = on.value,
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.stick_speed), value = speed.value,
                    range = FloatSettings.STICK_SPEED_MIN..FloatSettings.STICK_SPEED_MAX, label = { "$it%" },
                    onValueChange = speed::set, enabled = on.value,
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.stick_tap),
                    summary = stringResource(MenuCatalog.labelRes(tap.value)),
                    onClick = { picking = true }, enabled = on.value,
                )
            }
            settingsFooter(getString(R.string.stick_guide))
        }

        if (picking) {
            ActionPickerSheet(
                selectedId = tap.value,
                onSelect = { id -> if (id in 1 until MainConst.mainMenuNames.size) tap.set(id) },
                onDismiss = { picking = false },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    on.reload(FloatSettings.stickOn.value); tabs.reload(FloatSettings.stickTabs.value)
                    speed.reload(FloatSettings.stickSpeed.value); tap.reload(FloatSettings.stickAction.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        fun resetToDefaults(context: Context) {
            FloatSettings.reset(
                context,
                listOf(FloatSettings.stickOn, FloatSettings.stickTabs, FloatSettings.stickSpeed, FloatSettings.stickAction, FloatSettings.stickX, FloatSettings.stickY),
            )
        }
    }
}
