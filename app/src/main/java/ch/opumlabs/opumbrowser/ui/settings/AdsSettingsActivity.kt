package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.async.launchWork
import androidx.lifecycle.lifecycleScope
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.InfoDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import java.util.Locale

/**
 * Settings › Web filter › Ads and cookie banners (2026-11-25, was part of Web filter): the ad blocker, its filter
 * lists, the sites where ads are allowed, and blocking cookie banners (also filter lists); with its guide.
 */
class AdsSettingsActivity : WebFilterActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val adsBlock = rememberPref({ BrowserSettings.adsBlock.value }) { BrowserSettings.edit(context) { set(BrowserSettings.adsBlock, it) } }
        var cookieBlock by remember { mutableStateOf(false) }
        var cookieBusy by remember { mutableStateOf(false) }
        var guide by remember { mutableStateOf(false) }
        var resetting by remember { mutableStateOf(false) }

        fun refreshCookieBlock() {
            lifecycleScope.launchWork(context, "AdsSettings.cookieBlock", {
                ch.opumlabs.opumbrowser.dialog.DialogSetFilter.cookieBlockOn(context)
            }) { on -> cookieBlock = on }
        }
        LaunchedEffect(Unit) { refreshCookieBlock() }

        /** The "Block cookie banners" switch: turns the cookie-notice lists on (downloading missing ones) or off. */
        fun setCookieBlock(on: Boolean) {
            if (cookieBusy) return
            cookieBusy = true
            cookieBlock = on
            lifecycleScope.launchWork(context, "AdsSettings.setCookieBlock", {
                val missing = ch.opumlabs.opumbrowser.dialog.DialogSetFilter.setCookieBlock(context, on)
                markFilterChanged()
                missing
            }) { missing ->
                if (missing.isEmpty()) {
                    cookieBusy = false
                    refreshCookieBlock()
                    return@launchWork
                }
                ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(
                    this@AdsSettingsActivity,
                    onDismiss = { cookieBusy = false; refreshCookieBlock() },
                ) { host ->
                    var dialog: ch.opumlabs.opumbrowser.dialog.DialogUpdateFilter? = null
                    dialog = ch.opumlabs.opumbrowser.dialog.DialogUpdateFilter(
                        host, missing, null, null,
                        object : ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener {
                            override fun onApply() { dialog?.dismiss() }
                        },
                    )
                    dialog
                }
            }
        }

        SettingsScaffold(
            title = stringResource(R.string.wf_ads_page),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            settingsHeader(getString(R.string.hd_ads))
            item { SettingSwitchRow(title = stringResource(R.string.ads_block), checked = adsBlock.value, onCheckedChange = adsBlock::set) }
            item { SettingRow(title = stringResource(R.string.ads_filter), onClick = { openFilterList() }, mark = { SubpageMark() }) }
            settingsFooter(getString(R.string.ads_block_info))
            item { SettingRow(title = stringResource(R.string.ads_white), onClick = { openSiteList(19) }, mark = { SubpageMark() }) }
            item {
                SettingRow(title = stringResource(R.string.wf_help_ads), onClick = { guide = true })
            }
            settingsHeader(getString(R.string.hd_cookies))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.cookie_block), checked = cookieBlock,
                    onCheckedChange = { setCookieBlock(it) }, enabled = !cookieBusy,
                )
            }
            settingsFooter(getString(R.string.cookie_block_info))
        }

        if (guide) {
            InfoDialog(
                title = stringResource(R.string.wf_help_ads),
                message = listOf(R.string.filter_guide_1, R.string.filter_guide_2, R.string.filter_guide_3).joinToString("\n") { getString(it) } + "\n\n" +
                    String.format(Locale.US, getString(R.string.area_recom_1), getString(R.string.block_area)) + "\n" +
                    String.format(Locale.US, getString(R.string.area_recom_2), getString(R.string.block_area)),
                onDismiss = { guide = false },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = { resetToDefaults(context); adsBlock.reload(BrowserSettings.adsBlock.value) },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Restores the defaults of this page (the filter lists and cookie banners stay as they are). */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (!BrowserSettings.adsBlock.value) BrowserSettings.reset(context, listOf(BrowserSettings.adsBlock))
            if (PdfSettings.filterTime.value == 0L) { PdfSettings.editLocal { set(PdfSettings.filterTime, System.currentTimeMillis()) }; PrefSet.removeNow(context, 7, "mFilterTime") }
            if (PdfSettings.filterDay.value != 7) { PdfSettings.editLocal { set(PdfSettings.filterDay, 7) }; PrefSet.removeNow(context, 7, "mFilterDay") }
        }
    }
}
