package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.Extras
import android.content.Context
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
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
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.InfoDialog
import ch.opumlabs.opumbrowser.ui.components.SettingChoiceRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.components.SubpageMark
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * Settings › Web filter › Blocked links and images (2026-11-25, was part of Web filter): the list of blocked links,
 * which opens behind its own lock screen, that lock, and the list of blocked images. No reset: the lock is changed
 * only by confirming it.
 */
class BlockedSettingsActivity : WebFilterActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        var linkLock by remember { mutableIntStateOf(SecretSettings.linkLockType.value) }
        // the blocked links are guarded by the app lock or a lock of their own (SecretSettings.guardType, 2026-11-27)
        var ownLock by remember { mutableStateOf(SecretSettings.ownLock(2)) }
        var launchPurpose by remember { mutableIntStateOf(0) } // 1 open blocked links, 2 set lock, 3 clear lock
        var pendingType by remember { mutableIntStateOf(0) } // the type picked while the current lock is confirmed
        var choosing by remember { mutableStateOf(false) }
        var lockGuide by remember { mutableStateOf(false) }

        val lockResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode != RESULT_OK) { launchPurpose = 0; return@rememberLauncherForActivityResult }
            when (launchPurpose) {
                1 -> if (SecretSettings.guardType(2) != 0) openSiteList(22)
                3 -> {
                    SecretSettings.editLocal { set(SecretSettings.linkLockType, 0) }
                    SecretSettings.editLocal { set(SecretSettings.linkLockCode, "") }
                    val prefs = PrefSecret.get(context, false)
                    prefs.removeKey("mLinkLockType")
                    prefs.removeKey("mLinkLockCode")
                    prefs.saveAsync()
                }
            }
            launchPurpose = 0
            linkLock = SecretSettings.linkLockType.value
        }

        // sets [type]; the current lock, if any, was given before
        fun applyType(type: Int) {
            if (type == 4) {
                if (SecretSettings.linkLockType.value != type && MainUtil.canUseBiometric(context, true)) {
                    SecretSettings.editLocal { set(SecretSettings.linkLockType, type) }
                    SecretSettings.editLocal { set(SecretSettings.linkLockCode, "") }
                    PrefSecret.saveLinkLock(context)
                    linkLock = type
                }
            } else {
                launchPurpose = 2
                lockResult.launch(AppIntents.lockIntent(context, type).putExtra("EXTRA_PASS", 2).putExtra(Extras.KIND, LockComposeActivity.SET_CODE))
            }
        }

        // the current lock was given for a change of type: now set the new one
        val confirmResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK && pendingType != 0) applyType(pendingType)
            pendingType = 0
        }

        SettingsScaffold(
            title = stringResource(R.string.wf_blocked_page),
            onBack = { finish() },
        ) {
            item {
                SettingRow(
                    title = stringResource(R.string.blocked_link),
                    onClick = {
                        if (SecretSettings.guardType(2) != 0) {
                            launchPurpose = 1
                            lockResult.launch(
                                AppIntents.lockIntent(context, SecretSettings.guardType(2)).putExtra("EXTRA_PASS", SecretSettings.guardPass(2)).putExtra(Extras.KIND, LockComposeActivity.VERIFY)
                            )
                        } else {
                            lockGuide = true
                        }
                    },
                    mark = { SubpageMark() },
                )
            }
            item { LockWithRow(ownLock) { own -> setOwnLock(context, 2, own); ownLock = SecretSettings.ownLock(2) } }
            if (ownLock) {
                item {
                    SettingChoiceRow(
                        title = stringResource(R.string.lock_type),
                        value = stringResource(MainConst.lockNames[linkLock]),
                        onClick = { choosing = true },
                    )
                }
            } else {
                item { AppLockRow() }
            }
            settingsFooter(getString(R.string.wf_lock_info))
            item { SettingRow(title = stringResource(R.string.blocked_image), onClick = { openSiteList(23) }, mark = { SubpageMark() }) }
        }

        if (choosing) {
            ChoiceDialog(
                title = stringResource(R.string.lock_type),
                options = MainConst.lockValues.map { stringResource(MainConst.lockNames[it]) },
                selectedIndex = MainConst.lockValues.indexOf(linkLock),
                onSelect = { index ->
                    val type = MainConst.lockValues[index]
                    val current = SecretSettings.linkLockType.value
                    if (type != 0 && current != 0 && !(type == 4 && current == 4)) {
                        // changing a set lock asks for it first, else anyone could replace it (2026-12-17)
                        pendingType = type
                        confirmResult.launch(
                            AppIntents.lockIntent(context, current).putExtra("EXTRA_PASS", 2).putExtra(Extras.KIND, LockComposeActivity.VERIFY)
                        )
                    } else if (type != 0) {
                        applyType(type)
                    } else if (SecretSettings.linkLockType.value != type) {
                        launchPurpose = 3 // the current lock must be confirmed before it is removed
                        lockResult.launch(
                            AppIntents.lockIntent(context, SecretSettings.linkLockType.value).putExtra("EXTRA_PASS", 2).putExtra(Extras.KIND, LockComposeActivity.VERIFY)
                        )
                    }
                },
                onDismiss = { choosing = false },
            )
        }
        if (lockGuide) {
            InfoDialog(
                title = stringResource(R.string.blocked_link),
                message = stringResource(R.string.password_lock_1),
                onDismiss = { lockGuide = false },
            )
        }
    }
}
