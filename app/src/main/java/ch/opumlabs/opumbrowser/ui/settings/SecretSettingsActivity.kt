package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.AppPermission
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.LinkMark
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.PrefState
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.WebData

/**
 * Secret (incognito) mode: lock type, what is kept, notification, and "reset secret data". The notification switch
 * is off while the system notification permission is missing; see [syncNotification].
 */
class SecretSettingsActivity : OpumComposeActivity() {
    private var waitingForNotificationSettings = false

    /** The sync service shows or hides the secret notification according to the current setting. */
    private fun syncNotification(context: Context, enabled: Boolean) {
        if (!SyncSettings.secretMode.value) return
        if (enabled) WebData.lockAppData(context) else WebData.clearAppData(context)
    }

    /** Opens another settings page at the row titled [row], which flashes. */
    private fun openAt(page: Class<*>, row: Int) {
        startActivity(Intent(this, page).putExtra(ch.opumlabs.opumbrowser.ui.components.EXTRA_FOCUS, getString(row)))
    }

    @Composable
    override fun Content() {
        val context: Context = this
        val noti = rememberPref({ if (AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS)) false else SecretSettings.secretNoti.value }) { on ->
            SecretSettings.edit(context) { set(SecretSettings.secretNoti, on) }
            var effective = SecretSettings.secretNoti.value
            if (effective && AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS)) {
                // notifications are blocked for the app: send the user to the system settings
                waitingForNotificationSettings = openNotificationSettings(context)
                if (!waitingForNotificationSettings) effective = false
            }
            if (waitingForNotificationSettings.not()) syncNotification(context, effective)
        }
        var resetting by remember { mutableStateOf(false) }
        var tick by remember { androidx.compose.runtime.mutableIntStateOf(0) }

        OnScreenResume {
            tick++
            if (waitingForNotificationSettings) {
                waitingForNotificationSettings = false
                val blocked = AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS)
                noti.reload(if (blocked) false else SecretSettings.secretNoti.value)
                if (!blocked) syncNotification(context, SecretSettings.secretNoti.value)
            }
        }

        fun reloadAll(vararg states: Pair<PrefState<Boolean>, Boolean>) = states.forEach { (s, newValue) -> s.reload(newValue) }

        SettingsScaffold(
            title = stringResource(R.string.secret_mode),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.secret_noti_title),
                    summary = if ("$tick".let { AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS) }) stringResource(R.string.secret_noti_blocked) else null,
                    checked = noti.value,
                    onCheckedChange = noti::set,
                )
            }
            // incognito keeps nothing since 2026-11-24 (its keep options are gone): what happens is said here
            settingsHeader(getString(R.string.hd_secret_keeps))
            settingsFooter(getString(R.string.secret_temp_info))
            // the incognito-only choices of other pages: links that open the page at the row (they live there once)
            settingsHeader(getString(R.string.hd_secret_more))
            item {
                SettingRow(
                    title = stringResource(R.string.priv_web_page), summary = stringResource(R.string.secret_link_cookies),
                    onClick = { openAt(SiteSafetySettingsActivity::class.java, R.string.accept_cookie) },
                    mark = { LinkMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.set_security_pass), summary = stringResource(R.string.secret_link_security),
                    onClick = { openAt(SecureSettingsActivity::class.java, R.string.keyboard_secure) },
                    mark = { LinkMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.clear_data), summary = stringResource(R.string.secret_link_clear),
                    onClick = { openAt(ClearDataSettingsActivity::class.java, R.string.secret_tab) },
                    mark = { LinkMark() },
                )
            }
        }

        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    val notiBefore = SecretSettings.secretNoti.value
                    resetToDefaults(context)
                    reloadAll(noti to (if (AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS)) false else SecretSettings.secretNoti.value))
                    if (notiBefore != SecretSettings.secretNoti.value) {
                        syncNotification(context, SecretSettings.secretNoti.value && !AppIntents.lacksPermission(context, AppPermission.NOTIFICATIONS))
                    }
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** Opens the system notification settings of the app. Returns true when the screen could be opened. */
    private fun openNotificationSettings(context: Context): Boolean = try {
        startActivity(
            Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                .putExtra("android.provider.extra.APP_PACKAGE", context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (_: Exception) {
        false
    }

    companion object {
        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (!SecretSettings.secretNoti.value) SecretSettings.reset(context, listOf(SecretSettings.secretNoti))
        }
    }
}
