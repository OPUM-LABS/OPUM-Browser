package ch.opumlabs.opumbrowser.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref

/**
 * Settings › Privacy › Cookies, JavaScript and HTTPS (2026-11-25, was part of Privacy): which cookies are accepted
 * (choices on the page, dialogs before), the Do Not Track and Global Privacy Control signals, JavaScript and the sites where it is blocked, HTTPS only and SSL error
 * blocking.
 */
class SiteSafetySettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val cookie = rememberPref({ BrowserSettings.cookieType.value }) {
            BrowserSettings.edit(context) { set(BrowserSettings.cookieType, it) }; MainApp.applyCookieSetting(context)
        }
        val third = rememberPref({ BrowserSettings.thirdType.value }) { BrowserSettings.edit(context) { set(BrowserSettings.thirdType, it) } }
        val js = rememberPref({ BrowserSettings.enableJs.value }) { BrowserSettings.edit(context) { set(BrowserSettings.enableJs, it) } }
        val https = rememberPref({ PdfSettings.onlyHttps.value }) { PdfSettings.edit(context) { set(PdfSettings.onlyHttps, it) } }
        val ssl = rememberPref({ PdfSettings.blockSsl.value }) { PdfSettings.edit(context) { set(PdfSettings.blockSsl, it) } }
        // tracking signals sent to websites (moved here from Security & passwords, 2026-11-25)
        val dnt = rememberPref({ SecretSettings.secureDnt.value }) { SecretSettings.edit(context) { set(SecretSettings.secureDnt, it) } }
        val gpc = rememberPref({ SecretSettings.secureGpc.value }) { SecretSettings.edit(context) { set(SecretSettings.secureGpc, it) } }
        var resetting by remember { mutableStateOf(false) }

        SettingsScaffold(
            title = stringResource(R.string.priv_web_page),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            settingsHeader(getString(R.string.cookie))
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.accept_cookie),
                    options = MainConst.cookieValues.map { stringResource(MainConst.cookieNames[it]) },
                    selectedIndex = MainConst.cookieValues.indexOf(cookie.value),
                    onSelect = { cookie.set(MainConst.cookieValues[it]) },
                )
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.third_cookie),
                    options = MainConst.cookieValues.map { stringResource(MainConst.cookieNames[it]) },
                    selectedIndex = MainConst.cookieValues.indexOf(third.value),
                    onSelect = { third.set(MainConst.cookieValues[it]) },
                )
            }
            settingsHeader(getString(R.string.hd_tracking))
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.dnt_title),
                    options = MainConst.secretUseValues.map { stringResource(MainConst.secretUseNames[it]) },
                    selectedIndex = MainConst.secretUseValues.indexOf(dnt.value),
                    onSelect = { dnt.set(MainConst.secretUseValues[it]) },
                )
            }
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.gpc_title),
                    options = MainConst.secretUseValues.map { stringResource(MainConst.secretUseNames[it]) },
                    selectedIndex = MainConst.secretUseValues.indexOf(gpc.value),
                    onSelect = { gpc.set(MainConst.secretUseValues[it]) },
                )
            }
            settingsFooter(getString(R.string.tracking_info))
            settingsHeader("JavaScript")
            item { SettingSwitchRow(title = stringResource(R.string.java_script), checked = js.value, onCheckedChange = js::set) }
            settingsFooter(getString(R.string.java_script_info))
            item {
                SettingRow(
                    title = stringResource(R.string.js_black),
                    onClick = { ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.open(context, 27) },
                    mark = { SubpageMark() },
                )
            }
            settingsHeader(getString(R.string.hd_connection))
            item { SettingSwitchRow(title = stringResource(R.string.only_https), checked = https.value, onCheckedChange = https::set) }
            settingsFooter(getString(R.string.only_https_info))
            item { SettingSwitchRow(title = stringResource(R.string.block_ssl), checked = ssl.value, onCheckedChange = ssl::set) }
            settingsFooter(getString(R.string.block_ssl_info))
        }

        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    cookie.reload(BrowserSettings.cookieType.value); third.reload(BrowserSettings.thirdType.value)
                    dnt.reload(SecretSettings.secureDnt.value); gpc.reload(SecretSettings.secureGpc.value)
                    js.reload(BrowserSettings.enableJs.value); https.reload(PdfSettings.onlyHttps.value); ssl.reload(PdfSettings.blockSsl.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (BrowserSettings.cookieType.value != 0) {
                BrowserSettings.editLocal { set(BrowserSettings.cookieType, 0) }; PrefSet.removeNow(context, 14, "mCookieType"); MainApp.applyCookieSetting(context)
            }
            if (!BrowserSettings.thirdType.isDefault) BrowserSettings.reset(context, listOf(BrowserSettings.thirdType))
            if (!BrowserSettings.enableJs.value) BrowserSettings.reset(context, listOf(BrowserSettings.enableJs))
            if (!PdfSettings.onlyHttps.isDefault) PdfSettings.reset(context, listOf(PdfSettings.onlyHttps))
            if (PdfSettings.blockSsl.value) PdfSettings.reset(context, listOf(PdfSettings.blockSsl))
            if (SecretSettings.secureDnt.value != 0) SecretSettings.reset(context, listOf(SecretSettings.secureDnt))
            if (SecretSettings.secureGpc.value != 0) SecretSettings.reset(context, listOf(SecretSettings.secureGpc))
        }
    }
}
