package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.Extras
import android.content.Context
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogSetLock
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * Security settings: the passwords page, the app lock (type, what is locked, what the lock reset deletes), the
 * private keyboard and the screenshot policy (Do Not Track and Global Privacy Control moved to Privacy › Cookies,
 * JavaScript and HTTPS on 2026-11-25). Rows that only matter with a lock or blocked screenshots stay, greyed. [DialogSetLock] takes a plain Activity and is shown directly.
 */
class SecureSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        if (!settingsLockGate(SettingsLock.Kind.SECURITY, this)) return
        val context: Context = this
        val keyboard = rememberPref({ SecretSettings.secureKey.value }) { SecretSettings.edit(context) { set(SecretSettings.secureKey, it) } }
        val lockSpacesOnly = rememberPref({ SecretSettings.lockSecret.value }) { SecretSettings.edit(context) { set(SecretSettings.lockSecret, it) } }
        val shotType = rememberPref({ SecretSettings.shotType.value }) { SecretSettings.edit(context) { set(SecretSettings.shotType, it) } }
        val shotSecretOnly = rememberPref({ SecretSettings.shotSecret.value }) { SecretSettings.edit(context) { set(SecretSettings.shotSecret, it) } }
        val widgetOpen = rememberPref({ SecretSettings.widgetOpen.value }) { SecretSettings.edit(context) { set(SecretSettings.widgetOpen, it) } }
        var lockType by remember { mutableIntStateOf(SecretSettings.lockType.value) }
        var tick by remember { mutableIntStateOf(0) }
        var choosing by remember { mutableIntStateOf(0) } // 6 lock type
        var resetting by remember { mutableStateOf(false) }

        OnScreenResume { lockType = SecretSettings.lockType.value; lockSpacesOnly.reload(SecretSettings.lockSecret.value); tick++ }

        val lockResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) { lockType = SecretSettings.lockType.value; tick++ }
        }
        // the password page has its own lock (as it had when it was opened from the settings start page); the saved
        // addresses sit behind the same lock (2026-11-28)
        var unlockTarget by remember { mutableStateOf<Class<*>>(PasswordSettingsActivity::class.java) }
        val passwordUnlock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) {
                SettingsLock.passed(SettingsLock.Kind.PASSWORDS)
                startActivity(android.content.Intent(context, unlockTarget))
            }
        }
        fun openLocked(target: Class<*>) {
            val passLock = SecretSettings.guardType(1)
            if (passLock == 0) {
                startActivity(android.content.Intent(context, target))
            } else {
                unlockTarget = target
                val lock = AppIntents.lockIntent(context, passLock)
                lock.putExtra("EXTRA_PASS", SecretSettings.guardPass(1))
                lock.putExtra(Extras.KIND, LockComposeActivity.VERIFY)
                passwordUnlock.launch(lock)
            }
        }
        val lockEnabled = lockType != 0
        val shotEnabled = shotType.value != 0

        SettingsScaffold(
            title = stringResource(R.string.set_security_pass),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            item {
                SettingRow(
                    title = stringResource(R.string.password),
                    onClick = { openLocked(PasswordSettingsActivity::class.java) },
                    mark = { SubpageMark() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.addresses),
                    onClick = { openLocked(AddressSettingsActivity::class.java) },
                    mark = { SubpageMark() },
                )
            }
            settingsHeader(getString(R.string.app_lock))
            item {
                SettingChoiceRow(
                    title = stringResource(R.string.app_lock),
                    value = stringResource(MainConst.lockNames[lockType]),
                    onClick = { choosing = 6 },
                )
            }
            // the rows below only matter with a lock; they stay, greyed, so the search finds them
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.lock_scope),
                    summary = if (lockEnabled) null else stringResource(R.string.lock_needed),
                    options = listOf(stringResource(R.string.lock_scope_app), stringResource(R.string.lock_scope_spaces)),
                    selectedIndex = if (lockSpacesOnly.value) 1 else 0,
                    enabled = lockEnabled,
                    onSelect = { lockSpacesOnly.set(it == 1); tick++ },
                )
            }
            // with only locked workspaces, a reset clears those workspaces (no choice of what)
            item {
                val free = lockEnabled && !lockSpacesOnly.value
                SettingRow(
                    title = stringResource(R.string.lock_reset_target),
                    summary = when {
                        !lockEnabled -> stringResource(R.string.lock_needed)
                        lockSpacesOnly.value -> stringResource(R.string.lock_spaces_guide)
                        else -> "$tick".let { lockResetSummary(context) } ?: stringResource(R.string.not_used)
                    },
                    enabled = free,
                    onClick = {
                        val before = SecretSettings.lockReset.value
                        val dialog = DialogSetLock(this@SecureSettingsActivity)
                        dialog.setOnDismissListener { if (before != SecretSettings.lockReset.value) tick++ }
                    },
                )
            }
            if (lockEnabled && !lockSpacesOnly.value) settingsFooter(getString(R.string.lock_reset_info))
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.widget_show),
                    summary = stringResource(if (lockEnabled) R.string.widget_show_sum else R.string.lock_needed),
                    checked = widgetOpen.value,
                    enabled = lockEnabled,
                    onCheckedChange = widgetOpen::set,
                )
            }
            settingsHeader(getString(R.string.hd_keyboard))
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.keyboard_secure),
                    options = MainConst.secretUseValues.map { stringResource(MainConst.secretUseNames[it]) },
                    selectedIndex = MainConst.secretUseValues.indexOf(keyboard.value),
                    onSelect = { keyboard.set(MainConst.secretUseValues[it]) },
                )
            }
            settingsFooter(getString(R.string.keyboard_secure_info_1))
            settingsFooter(getString(R.string.keyboard_secure_info_2))
            settingsHeader(getString(R.string.hd_screenshots))
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.android_shot),
                    options = MainConst.shotValues.map { stringResource(MainConst.shotNames[it]) },
                    selectedIndex = MainConst.shotValues.indexOf(shotType.value),
                    onSelect = { shotType.set(MainConst.shotValues[it]) },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.only_secret),
                    summary = if (shotEnabled) null else stringResource(R.string.shot_needed),
                    checked = shotSecretOnly.value,
                    enabled = shotEnabled,
                    onCheckedChange = shotSecretOnly::set,
                )
            }
        }

        if (choosing == 6) {
            ChoiceDialog(
                title = stringResource(R.string.app_lock),
                options = MainConst.lockValues.map { stringResource(MainConst.lockNames[it]) },
                selectedIndex = MainConst.lockValues.indexOf(lockType),
                onSelect = { index ->
                    val type = MainConst.lockValues[index]
                    if (type != 4 && type != 0) {
                        // password / pattern / PIN are set up on their own screen
                        lockResult.launch(AppIntents.lockIntent(context, type).putExtra(Extras.KIND, LockComposeActivity.SET_CODE))
                    } else if (SecretSettings.lockType.value != type && (type != 4 || MainUtil.canUseBiometric(context, true))) {
                        SecretSettings.editLocal { set(SecretSettings.lockType, type) }
                        SecretSettings.editLocal { set(SecretSettings.lockCode, "") }
                        PrefSecret.saveLock(context)
                        lockType = type
                        tick++
                    }
                },
                onDismiss = { choosing = 0 },
            )
        }
        if (resetting) {
            ConfirmDialog(
                message = stringResource(R.string.reset_setting),
                onConfirm = {
                    resetToDefaults(context)
                    keyboard.reload(SecretSettings.secureKey.value)
                    shotType.reload(SecretSettings.shotType.value); shotSecretOnly.reload(SecretSettings.shotSecret.value)
                    widgetOpen.reload(SecretSettings.widgetOpen.value)
                },
                onDismiss = { resetting = false },
            )
        }
    }

    /** What the lock covers, as a comma separated list (null when nothing). */
    private fun lockResetSummary(context: Context): String? {
        val flags = SecretSettings.lockReset.value
        if (flags == 0) return null
        if (flags == 126) {
            return listOf(R.string.quick_access, R.string.bookmark, R.string.down_list, R.string.history, R.string.tab_item)
                .joinToString(", ") { context.getString(it) }
        }
        val labels = listOf(
            2 to R.string.quick_access, 4 to R.string.bookmark, 8 to R.string.down_list,
            16 to R.string.recent_search, 32 to R.string.history, 64 to R.string.tab_item,
        )
        val parts = labels.filter { (flags and it.first) == it.first }.map { context.getString(it.second) }
        return if (parts.isEmpty()) null else parts.joinToString(", ")
    }

    companion object {
        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (SecretSettings.secureKey.value != 2) SecretSettings.reset(context, listOf(SecretSettings.secureKey))
            if (!SecretSettings.shotType.isDefault) SecretSettings.reset(context, listOf(SecretSettings.shotType))
            if (!SecretSettings.shotSecret.isDefault) SecretSettings.reset(context, listOf(SecretSettings.shotSecret))
            if (!SecretSettings.widgetOpen.isDefault) SecretSettings.reset(context, listOf(SecretSettings.widgetOpen))
        }

    }
}
