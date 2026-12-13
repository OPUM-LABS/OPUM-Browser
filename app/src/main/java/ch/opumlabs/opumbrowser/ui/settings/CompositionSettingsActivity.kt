package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.PrefTts
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.main.ScreenUtil

/**
 * Toolbars & controls (was "Composition"; 2026-11-19 it lost the search rows to Start page & search and gained links to
 * the bar and menu editors and the gestures): toolbar, address bar, gestures. Only links: every
 * row opens a page of its own (2026-11-25: full screen, the address bar buttons and the back to top button were dialogs;
 * the one-handed mode button left for the floating buttons, which can do the same). The bars, scrolling and the
 * floating buttons are on [FullScreenSettingsActivity] with the preview, the address bar on [AddressBarSettingsActivity].
 * Reset restores all of them.
 */
class CompositionSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val path = intent.getStringExtra("EXTRA_PATH")
        var tick by remember { mutableIntStateOf(0) }
        var resetting by remember { mutableStateOf(false) }

        OnScreenResume { tick++ }

        SettingsScaffold(
            title = stringResource(R.string.set_toolbars),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            settingsHeader(getString(R.string.hd_bars))
            // the bar and menu editors, which had their own entries on the settings start page
            screenLinkRow(R.string.layout_title) { it.startActivity(Intent(it, LayoutSettingsActivity::class.java)) }
            screenLinkRow(R.string.list_menu) { it.startActivity(Intent(it, MenuSettingsActivity::class.java)) }
            screenLinkRow(R.string.address_bar) { it.startActivity(Intent(it, AddressBarSettingsActivity::class.java)) }
            // the SSH terminal's key row (2026-12-06): its keys, rows and own keys, drag and drop like the menu
            screenLinkRow(R.string.ssh_keyrow, getString(R.string.ssh_keyrow_sum)) { it.startActivity(Intent(it, SshKeyRowSettingsActivity::class.java)) }
            item {
                SettingRow(
                    title = stringResource(R.string.land_mode),
                    summary = stringResource(R.string.land_mode_sum),
                    onClick = {
                        startActivity(Intent(context, ch.opumlabs.opumbrowser.ui.settings.LandSettingsActivity::class.java).putExtra("EXTRA_PATH", path))
                    },
                    mark = { SubpageMark() },
                )
            }
            // moving through a page (2026-11-27: Screen and scrolling moved here from Bars and menus)
            settingsHeader(getString(R.string.hd_scroll_gestures))
            screenLinkRow(R.string.full_tool) { it.startActivity(Intent(it, FullScreenSettingsActivity::class.java)) }
            screenLinkRow(R.string.page_buttons, getString(R.string.page_buttons_sum)) { it.startActivity(Intent(it, ButtonsSettingsActivity::class.java)) }
            screenLinkRow(R.string.gesture) { it.startActivity(Intent(it, GestureSettingsActivity::class.java)) }
        }

        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    tick++
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Restores the defaults of this page, including every button on the page ([ButtonsSettingsActivity]) (suggestions and recent searches: [SearchSettingsActivity]). */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (!BrowserSettings.showStatus.value || !BrowserSettings.showNavi.value || BrowserSettings.fixTop.value || BrowserSettings.fixBot.value) {
                BrowserSettings.editLocal { set(BrowserSettings.showStatus, true) }; BrowserSettings.editLocal { set(BrowserSettings.showNavi, true) }; BrowserSettings.editLocal { set(BrowserSettings.fixTop, false) }; BrowserSettings.editLocal { set(BrowserSettings.fixBot, false) }
                val p = PrefWeb.get(context, false)
                p.removeKey("mShowStatus"); p.removeKey("mShowNavi"); p.removeKey("mFixTop"); p.removeKey("mFixBot"); p.save()
            }
            if (TtsSettings.webLand.value != 0 || TtsSettings.webLand2.value != 0) {
                TtsSettings.editLocal { set(TtsSettings.webLand, 0) }; TtsSettings.editLocal { set(TtsSettings.webLand2, 0) }
                val p = PrefTts.get(context, false)
                p.removeKey("mWebLand1"); p.removeKey("mWebLand2"); p.save()
            }
            AddressBarSettingsActivity.resetToDefaults(context)
            if (!ZoneSettings.pullRefresh.value) ZoneSettings.reset(context, listOf(ZoneSettings.pullRefresh))
            if (ZoneSettings.showUpPos.value != 2) ZoneSettings.reset(context, listOf(ZoneSettings.showUpPos))
            if (EditorSettings.upAlpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) EditorSettings.reset(context, listOf(EditorSettings.upAlpha))
            val scroll = if (ScreenUtil.isRtl(context)) 1 else 3
            if (ZoneSettings.scrollPos.value != scroll) { ZoneSettings.editLocal { set(ZoneSettings.scrollPos, scroll) }; PrefSet.removeNow(context, 15, "mScrollPos") }
            if (ZoneSettings.volScroll.value) ZoneSettings.reset(context, listOf(ZoneSettings.volScroll))
            if (ZtwoSettings.scrollAnim.value) ZtwoSettings.reset(context, listOf(ZtwoSettings.scrollAnim))
            ButtonsSettingsActivity.resetToDefaults(context)
            // the SSH key row's keys and rows (own keys stay, in the editor's list)
            MainSettings.reset(context, listOf(MainSettings.sshKeyRows, MainSettings.sshKeyShown))
        }
    }
}
