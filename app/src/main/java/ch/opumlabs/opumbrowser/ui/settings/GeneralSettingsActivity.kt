package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.OutsideMark
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * General settings (tidied 2026-11-26): default browser (says when OPUM already is), notifications, language, the
 * keyboard at start, double back to exit, and the tips. The PDF home-screen shortcut was removed on 2026-11-26.
 */
class GeneralSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val keypad = rememberPref({ TtsSettings.appKeypad.value }) { TtsSettings.edit(context) { set(TtsSettings.appKeypad, it) } }
        val doubleBack = rememberPref({ MainSettings.doubleBack.value }) { MainSettings.edit(context) { set(MainSettings.doubleBack, it) } }
        val tipsOn = rememberPref({ ch.opumlabs.opumbrowser.pref.store.ReadSettings.tipsOn.value }) {
            ch.opumlabs.opumbrowser.pref.store.ReadSettings.edit(context) { set(ch.opumlabs.opumbrowser.pref.store.ReadSettings.tipsOn, it) }
        }
        val sshOn = rememberPref({ MainSettings.sshOn.value }) { MainSettings.edit(context) { set(MainSettings.sshOn, it) } }
        val sshAwake = rememberPref({ MainSettings.sshKeepAwake.value }) { MainSettings.edit(context) { set(MainSettings.sshKeepAwake, it) } }
        val sshColors = rememberPref({ MainSettings.sshColors.value }) { MainSettings.edit(context) { set(MainSettings.sshColors, it) } }
        var choosingColors by remember { mutableStateOf(false) }
        var locale by remember { mutableIntStateOf(currentLocaleIndex()) }
        var choosingLocale by remember { mutableStateOf(false) }
        var resetting by remember { mutableStateOf(false) }
        var isDefault by remember { mutableStateOf(isDefaultBrowser()) }
        OnScreenResume { isDefault = isDefaultBrowser() }

        SettingsScaffold(
            title = stringResource(R.string.general),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            settingsHeader(getString(R.string.set_group_system))
            item {
                SettingRow(
                    title = stringResource(R.string.default_browser),
                    summary = stringResource(if (isDefault) R.string.default_is_opum else R.string.default_open),
                    onClick = {
                        try { startActivity(Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")) } catch (e: Exception) { AppLog.skipped("GeneralSettingsActivity.Content", e) }
                    },
                    mark = { OutsideMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.notifications),
                    summary = stringResource(R.string.notif_open),
                    onClick = {
                        try {
                            startActivity(
                                Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                                    .putExtra("android.provider.extra.APP_PACKAGE", packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            AppLog.skipped("GeneralSettingsActivity.Content", e)
                        }
                    },
                    mark = { OutsideMark() },
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.locale),
                    value = if (locale == 0) stringResource(R.string.locale_system) else localeName(locale),
                    onClick = { choosingLocale = true },
                )
            }
            settingsHeader(getString(R.string.hd_start_exit))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.keypad_start),
                    checked = keypad.value,
                    onCheckedChange = keypad::set,
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.back_twice),
                    checked = doubleBack.value,
                    onCheckedChange = doubleBack::set,
                )
            }
            // the SSH client (ssh/, 2026-12-06): off until turned on
            settingsHeader(getString(R.string.ssh_title))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.ssh_setting),
                    summary = stringResource(R.string.ssh_setting_summary),
                    checked = sshOn.value,
                    onCheckedChange = sshOn::set,
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.ssh_keep_awake),
                    checked = sshAwake.value,
                    onCheckedChange = sshAwake::set,
                    enabled = sshOn.value,
                )
            }
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.ssh_colors),
                    value = ch.opumlabs.opumbrowser.ui.ssh.terminalColorsName(sshColors.value ?: ""),
                    onClick = { choosingColors = true },
                )
            }
            // tips while browsing (ui/tips)
            settingsHeader(getString(R.string.hd_tips))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.tips_show),
                    summary = stringResource(R.string.tips_show_sum),
                    checked = tipsOn.value,
                    onCheckedChange = tipsOn::set,
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.tips_reset),
                    onClick = {
                        ch.opumlabs.opumbrowser.ui.tips.TipManager.reset(context)
                        tipsOn.reload(true)
                        ch.opumlabs.opumbrowser.main.MainUtil.showToast(context, R.string.tips_reset_done)
                    },
                )
            }
        }

        if (choosingLocale) {
            ChoiceDialog(
                title = stringResource(R.string.locale),
                options = MainConst.localeList.indices.map { localeName(it) },
                details = MainConst.localeList.indices.map { localeNameHere(it) },
                selectedIndex = locale,
                onSelect = { index ->
                    if (index != locale) {
                        locale = index
                        applyLocale(index)
                    }
                },
                onDismiss = { choosingLocale = false },
            )
        }
        if (choosingColors) {
            ch.opumlabs.opumbrowser.ui.ssh.TerminalColorsSheet(sshColors.value ?: "", { sshColors.set(it) }) { choosingColors = false }
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    if (TtsSettings.appKeypad.value) TtsSettings.reset(context, listOf(TtsSettings.appKeypad))
                    if (!MainSettings.doubleBack.isDefault) MainSettings.reset(context, listOf(MainSettings.doubleBack))
                    MainSettings.reset(context, listOf(MainSettings.sshOn, MainSettings.sshKeepAwake, MainSettings.sshFont, MainSettings.sshColors))
                    if (!ch.opumlabs.opumbrowser.pref.store.ReadSettings.tipsOn.isDefault) {
                        ch.opumlabs.opumbrowser.pref.store.ReadSettings.reset(context, listOf(ch.opumlabs.opumbrowser.pref.store.ReadSettings.tipsOn))
                    }
                    keypad.reload(TtsSettings.appKeypad.value)
                    doubleBack.reload(MainSettings.doubleBack.value)
                    tipsOn.reload(ch.opumlabs.opumbrowser.pref.store.ReadSettings.tipsOn.value)
                    sshOn.reload(MainSettings.sshOn.value)
                    sshAwake.reload(MainSettings.sshKeepAwake.value)
                    sshColors.reload(MainSettings.sshColors.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** Whether OPUM holds the phone's browser role (the default browser). */
    private fun isDefaultBrowser(): Boolean = try {
        getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER) == true
    } catch (_: Exception) {
        false
    }

    private fun localeName(index: Int): String {
        if (index > 0 && index < MainConst.localeList.size) return MainConst.localeList[index][2]
        return getString(R.string.system_name)
    }

    /**
     * The language's name in the language the app shows now ("Deutsch" -> "German" in English), or null when that is the
     * same as its own name (2026-11-27: names, not flags; a flag stands for a country, not a language).
     */
    private fun localeNameHere(index: Int): String? {
        if (index <= 0 || index >= MainConst.localeList.size) return null
        val entry = MainConst.localeList[index]
        val language = entry[0]
        val tag = when {
            language == "in" -> "id"
            language == "zh" -> if (entry[1] == "TW") "zh-Hant" else "zh-Hans"
            language == "pt" -> "pt-" + entry[1]
            else -> language
        }
        // Android's own names, with dialects ("Simplified Chinese", "Brazilian Portuguese"), capitalised for a list
        val names = android.icu.text.LocaleDisplayNames.getInstance(
            android.icu.util.ULocale.forLocale(resources.configuration.locales[0]),
            android.icu.text.DisplayContext.DIALECT_NAMES, android.icu.text.DisplayContext.CAPITALIZATION_FOR_UI_LIST_OR_MENU,
        )
        val name = names.localeDisplayName(java.util.Locale.forLanguageTag(tag))
        return if (name.isEmpty() || name.equals(entry[2], ignoreCase = true)) null else name
    }

    /** Index into [MainConst.localeList] of the language the app currently uses (0 = follow the system). */
    private fun currentLocaleIndex(): Int {
        val list = AppCompatDelegate.getApplicationLocales()
        val current = if (!list.isEmpty()) list[0] else null
        if (current == null) return 0
        val language = current.language ?: ""
        val country = current.country ?: ""
        val table = MainConst.localeList
        for (index in table.indices) if (table[index][0] == language && table[index][1] == country) return index
        for (index in table.indices) if (table[index][0] == language) return index
        return 0
    }

    private fun applyLocale(index: Int) {
        if (index == 0) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        } else {
            val entry = MainConst.localeList[index]
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(entry[0] + "-" + entry[1]))
        }
    }
}
