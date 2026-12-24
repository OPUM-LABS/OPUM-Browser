package ch.opumlabs.opumbrowser.ui.settings

import android.content.ActivityNotFoundException
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogSetDown
import ch.opumlabs.opumbrowser.dialog.DialogSetDown.SetDownListener
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.SettingSliderRow
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.settingsFooter
import ch.opumlabs.opumbrowser.ui.components.settingsHeader
import ch.opumlabs.opumbrowser.ui.components.ChoiceDialog
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.ui.components.SettingsScaffold
import ch.opumlabs.opumbrowser.ui.prefs.OnScreenResume
import ch.opumlabs.opumbrowser.ui.prefs.rememberPref
import ch.opumlabs.opumbrowser.main.MainUri.treeDocUri as uriToPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Settings › Download (2026-11-26 tidy-up): where files go (built-in manager or another app, the folder through the
 * storage access picker), while downloading (notification, connections, retries), several downloads (how many at once,
 * the background pause) and the report mail. The app picker takes a plain Activity and is shown directly.
 */
class DownSettingsActivity : OpumComposeActivity() {

    @Composable
    override fun Content() {
        val context: Context = this
        val path = intent.getStringExtra("EXTRA_PATH")
        val fastDown = rememberPref({ ZoneSettings.multiDown.value }) { ZoneSettings.edit(context) { set(ZoneSettings.multiDown, it) } }
        val retry = rememberPref({ ZoneSettings.retryDown.value }) { ZoneSettings.edit(context) { set(ZoneSettings.retryDown, it) } }
        val limit = rememberPref({ BrowserSettings.downLimit.value }) { BrowserSettings.edit(context) { set(BrowserSettings.downLimit, it) } }
        val backTime = rememberPref({ BrowserSettings.downBack.value }) { BrowserSettings.edit(context) { set(BrowserSettings.downBack, it) } }
        val noti = rememberPref({ ZoneSettings.notiDown.value }) { ZoneSettings.edit(context) { set(ZoneSettings.notiDown, it) } }
        val pdfOpen = rememberPref({ ZoneSettings.pdfOpen.value }) { ZoneSettings.edit(context) { set(ZoneSettings.pdfOpen, it) } }
        var tick by remember { mutableIntStateOf(0) }
        var folderName by remember { mutableStateOf<String?>(null) }
        var volumes by remember { mutableStateOf<List<String?>>(emptyList()) }
        var choosing by remember { mutableIntStateOf(0) } // 2 folder
        var resetting by remember { mutableStateOf(false) }

        // volumes and the display name of the folder come from storage queries: load them off the main thread
        LaunchedEffect(tick) {
            val loaded = withContext(Dispatchers.IO) {
                val list = MainUri.externalVolumes(context)
                if (tick == 0) PrefPath.picked = MainUri.findChild(context, PrefPath.picked, list)
                val current = MainUri.storageVolume()
                val name = if (current.isNullOrEmpty()) null else MainUri.displayPath(context, current)
                list to name
            }
            volumes = loaded.first ?: emptyList()
            folderName = loaded.second
        }
        OnScreenResume { tick++ }

        val folderResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode != RESULT_OK || data == null) return@rememberLauncherForActivityResult
            val uri = data.data
            val picked = if (uri == null) null else uriToPath(uri)
            if (uri == null || picked.isNullOrEmpty()) {
                MainUtil.showToast(context, R.string.invalid_path)
                return@rememberLauncherForActivityResult
            }
            if (picked != PrefPath.picked) {
                PrefPath.picked = picked
                PrefSet.putDownUri(context, MainUri.storageVolume())
                tick++
            }
            AppIntents.keepUriPermission(context, uri)
        }

        fun pickFolder() {
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                val initial = MainUri.storageVolume()
                if (!initial.isNullOrEmpty()) {
                    intent.putExtra("android.provider.extra.INITIAL_URI", Uri.parse(initial))
                }
                folderResult.launch(intent)
            } catch (_: ActivityNotFoundException) {
                MainUtil.showToast(context, R.string.apps_none)
            } catch (_: Exception) {
                MainUtil.showToast(context, R.string.not_supported)
            }
        }

        fun pickApp() {
            val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val dialog = DialogSetDown(this@DownSettingsActivity, "image/*", object : SetDownListener {
                override fun onPick(label: String?, packageName: String?, className: String?) {
                    if (label.isNullOrEmpty() || packageName.isNullOrEmpty() || className.isNullOrEmpty()) return
                    AlbumSettings.editLocal { set(AlbumSettings.dappName, label) }; AlbumSettings.editLocal { set(AlbumSettings.dappPkg, packageName) }; AlbumSettings.editLocal { set(AlbumSettings.dappCls, className) }
                    PrefAlbum.saveDefaultApp(context)
                    tick++
                }
            })
            dialog.setOnDismissListener { tick++ }
        }

        fun useBuiltIn() {
            if (!AlbumSettings.dappName.value.isNullOrEmpty() || !AlbumSettings.dappPkg.value.isNullOrEmpty() || !AlbumSettings.dappCls.value.isNullOrEmpty()) {
                AlbumSettings.editLocal { set(AlbumSettings.dappName, "") }; AlbumSettings.editLocal { set(AlbumSettings.dappPkg, "") }; AlbumSettings.editLocal { set(AlbumSettings.dappCls, "") }
                PrefAlbum.saveDefaultApp(context)
            }
            tick++
        }

        SettingsScaffold(
            title = stringResource(R.string.down_set),
            onBack = { finish() },
            onReset = { resetting = true },
        ) {
            settingsHeader(getString(R.string.hd_where_files))
            item {
                // read again after the app picker closes
                val other = "$tick".let { !AlbumSettings.dappName.value.isNullOrEmpty() }
                SettingSegmentedRow(
                    title = stringResource(R.string.down_manager),
                    options = listOf(stringResource(R.string.down_builtin), stringResource(R.string.down_other_app)),
                    selectedIndex = if (other) 1 else 0,
                    onSelect = { index -> if (index == 0) useBuiltIn() else if (!other) pickApp() },
                )
            }
            item {
                val other = "$tick".let { !AlbumSettings.dappName.value.isNullOrEmpty() }
                SettingRow(
                    title = stringResource(R.string.down_app),
                    summary = if (other) AlbumSettings.dappName.value else stringResource(R.string.down_app_only, stringResource(R.string.down_other_app)),
                    enabled = other,
                    onClick = { pickApp() },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.down_location),
                    summary = folderName ?: stringResource(R.string.folder_not_selected),
                    onClick = { if (volumes.isEmpty()) pickFolder() else choosing = 2 },
                )
            }
            item {
                SettingSwitchRow(
                    title = stringResource(R.string.pdf_open), summary = stringResource(R.string.pdf_open_info),
                    checked = pdfOpen.value, onCheckedChange = pdfOpen::set,
                )
            }
            settingsHeader(getString(R.string.hd_while_down))
            item {
                SettingSwitchRow(title = stringResource(R.string.down_noti_done), checked = noti.value, onCheckedChange = noti::set)
            }
            item {
                // 0 = Auto (4 on Wi-Fi, 2 on mobile data / Data Saver / low-RAM phones), 1 = never split, 2–8 fixed
                val auto = ch.opumlabs.opumbrowser.down.DownSpeed.autoConnections(context)
                SettingSliderRow(
                    title = stringResource(R.string.down_connections),
                    value = ch.opumlabs.opumbrowser.down.DownSpeed.normalized(fastDown.value),
                    range = 0..ch.opumlabs.opumbrowser.down.DownSpeed.MAX,
                    label = { if (it == 0) getString(R.string.down_auto, auto) else "$it" },
                    warnAbove = 6,
                    onValueChange = fastDown::set,
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.down_retries),
                    value = retry.value.coerceIn(0, 30),
                    range = 0..30,
                    onValueChange = retry::set,
                )
            }
            settingsFooter(getString(R.string.down_connections_info) + "\n" + getString(R.string.down_size_note))
            settingsHeader(getString(R.string.hd_several_down))
            // 1 = one at a time, 0 = unlimited, > 1 = how many
            item {
                SettingSegmentedRow(
                    title = stringResource(R.string.down_at_once),
                    options = listOf(stringResource(R.string.down_one_at_a_time), stringResource(R.string.history_none), stringResource(R.string.user_defined)),
                    selectedIndex = when { limit.value == 1 -> 0; limit.value <= 0 -> 1; else -> 2 },
                    onSelect = { index -> limit.set(when (index) { 0 -> 1; 1 -> 0; else -> 2 }) },
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.hd_count), value = limit.value.coerceIn(2, 100), range = 2..100,
                    onValueChange = limit::set, enabled = limit.value > 1,
                    summary = if (limit.value > 1) null else stringResource(R.string.only_custom, stringResource(R.string.user_defined)),
                )
            }
            item {
                SettingSliderRow(
                    title = stringResource(R.string.down_back_pause),
                    value = backTime.value,
                    range = 1..5,
                    label = { ch.opumlabs.opumbrowser.main.TextFormat.timeSpan(context, it, android.icu.util.MeasureUnit.HOUR) },
                    onValueChange = backTime::set,
                )
            }
            settingsFooter(getString(R.string.down_queue_note) + "\n" + getString(R.string.down_back_note))
            settingsHeader(getString(R.string.hd_report))
            item {
                SettingRow(
                    title = stringResource(R.string.report_down_site),
                    onClick = {
                        try {
                            val mail = Intent(Intent.ACTION_SENDTO)
                            mail.data = Uri.parse("mailto:")
                            mail.putExtra(Intent.EXTRA_EMAIL, arrayOf<String?>("app@opum.ch"))
                            mail.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.download))
                            mail.putExtra(Intent.EXTRA_TEXT, FileNames.feedbackText(context, path))
                            startActivity(mail)
                        } catch (_: Exception) {
                            MainUtil.showToast(context, R.string.apps_none)
                        }
                    },
                )
            }
            settingsFooter(getString(R.string.report_down) + "\n" + getString(R.string.video_down_guide_3))
        }

        when (choosing) {
            2 -> ChoiceDialog(
                title = stringResource(R.string.down_location),
                options = volumes.map { MainUri.volumeLabel(context, it) } + stringResource(R.string.direct_select),
                selectedIndex = volumes.indexOf(PrefPath.picked),
                onSelect = { index ->
                    if (index >= volumes.size) {
                        pickFolder()
                    } else {
                        val chosen = volumes[index]
                        if (!chosen.isNullOrEmpty() && chosen != PrefPath.picked) {
                            PrefPath.picked = chosen
                            PrefSet.putDownUri(context, MainUri.storageVolume())
                            tick++
                        }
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
                    fastDown.reload(ZoneSettings.multiDown.value); retry.reload(ZoneSettings.retryDown.value)
                    limit.reload(BrowserSettings.downLimit.value); backTime.reload(BrowserSettings.downBack.value); noti.reload(ZoneSettings.notiDown.value)
                    pdfOpen.reload(ZoneSettings.pdfOpen.value)
                    tick++
                },
                onDismiss = { resetting = false },
            )
        }
    }

    companion object {
        /** Restores the defaults of this page. */
        @JvmStatic
        fun resetToDefaults(context: Context) {
            if (!AlbumSettings.dappName.value.isNullOrEmpty() || !AlbumSettings.dappPkg.value.isNullOrEmpty() || !AlbumSettings.dappCls.value.isNullOrEmpty()) {
                AlbumSettings.editLocal { set(AlbumSettings.dappName, "") }; AlbumSettings.editLocal { set(AlbumSettings.dappPkg, "") }; AlbumSettings.editLocal { set(AlbumSettings.dappCls, "") }
                val p = PrefAlbum.get(context, false)
                p.removeKey("mDappName2"); p.removeKey("mDappPkg2"); p.removeKey("mDappCls2"); p.save()
            }
            if (ZoneSettings.multiDown.value != 0) ZoneSettings.reset(context, listOf(ZoneSettings.multiDown))
            if (ZoneSettings.retryDown.value != 10) ZoneSettings.reset(context, listOf(ZoneSettings.retryDown))
            if (BrowserSettings.downLimit.value != 2) BrowserSettings.reset(context, listOf(BrowserSettings.downLimit))
            if (BrowserSettings.downBack.value != 2) BrowserSettings.reset(context, listOf(BrowserSettings.downBack))
            if (!ZoneSettings.notiDown.value) ZoneSettings.reset(context, listOf(ZoneSettings.notiDown))
            if (!ZoneSettings.pdfOpen.value) ZoneSettings.reset(context, listOf(ZoneSettings.pdfOpen))
        }
    }
}
