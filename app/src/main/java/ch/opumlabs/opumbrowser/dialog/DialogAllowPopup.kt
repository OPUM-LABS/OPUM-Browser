package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.async.isCurrent
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.ui.settings.CleanSettingsActivity
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.layout.Box
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * Popup settings for the current page ([path] = page URL; [pageUrl] = normalised URL, [pageHost] = its host): the blocking mode
 * (`BrowserSettings.popBlock.value`, one of `CleanSettingsActivity.popValues`, picked from a menu), "allow popups on this site" / "on this
 * page" (stored in the background, `DataBookPop` + `DbBookPop`), the allow list
 * (`SiteListActivity` type 21) and a settings icon (Web Filter settings, index 11, request 35). On dismiss the listener
 * hears `(false, ad-block changed, m0, !n0, false, null)` as before; [listChanged] / [settingsKept] are set by `WebViewActivity`. Compose
 * now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogAllowPopup(
    webViewActivity: WebViewActivity?,
    path: String?,
    dialogAdsListener: DialogAdsListener?,
) : ComposeBottomDialog(webViewActivity) {
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: android.content.Context? = context
    var adsListener: DialogAdsListener? = dialogAdsListener
    var pageUrl: String? = TextFormat.trimTrailingSlash(path)
    var pageHost: String? = UrlUtil.hostOfUrl(pageUrl, true)
    private var blockJob: Job? = null
    private var listOpen = false
    var adsBlockStart: Boolean = false
    var listChanged: Boolean = false
    var settingsKept: Boolean = false

    /** Blocking mode, popups allowed on this site, on this page. */
    private var mode by mutableIntStateOf(BrowserSettings.popBlock.value)
    private var modeMenu by mutableStateOf(false)
    private var siteAllowed by mutableStateOf(false)
    private var pageAllowed by mutableStateOf(false)
    internal var busy by mutableStateOf(false)

    /** Adds or removes the switch for [path] (a host or a full address) in the list and the database. */
    private fun storeBlock(path: String?, isAdd: Boolean) {
        val context = appContext
        if (isAdd) {
            DataBookPop.instance(context).addSite(path)
            DbBookPop.addPath(context, path)
            return
        }
        try {
            val entries = DataBookPop.instance(context).sites
            if (!entries.isNullOrEmpty() && !path.isNullOrEmpty()) {
                entries.remove(path)
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogAllowPopup.storeBlock", e)
        }
        if (context == null || path.isNullOrEmpty()) {
            return
        }
        DbUtil.deleteWhere(
            DbBookPop.get(context).writableDatabase,
            "DbBookPop_table",
            "_path=?",
            arrayOf<String?>(path)
        )
    }

    init {
        siteAllowed = readSiteAllowed()
        pageAllowed = DataBookPop.instance(appContext).hasPage(pageUrl)
        adsBlockStart = BrowserSettings.adsBlock.value
        setSheet {
            // like the old sheet: only the settings icon on top
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp)) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { openSettings() }) {
                    Icon(painterResource(AppR.drawable.outline_settings_black_20), contentDescription = stringResource(AppR.string.setting))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Box {
                    AppListItem(
                        headlineContent = { Text(stringResource(AppR.string.pop_block)) },
                        supportingContent = {
                            val info = CleanSettingsActivity.popInfos[mode]
                            Text(stringResource(CleanSettingsActivity.popLabels[mode]) + if (info != 0) "\n" + stringResource(info) else "")
                        },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable { modeMenu = true },
                    )
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = modeMenu, onDismiss = { modeMenu = false }) {
                        CleanSettingsActivity.popValues.forEach { v ->
                            DropdownMenuItem(
                                text = { Text(stringResource(CleanSettingsActivity.popLabels[v])) },
                                trailingIcon = { RadioButton(selected = mode == v, onClick = null) },
                                onClick = { modeMenu = false; changeMode(v) },
                            )
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                SwitchRow(stringResource(AppR.string.pop_allow_site), pageHost, siteAllowed, !busy) { setBlock(true, it) }
                SwitchRow(stringResource(AppR.string.pop_allow_page), null, pageAllowed, !busy) { setBlock(false, it) }
                AppListItem(
                    headlineContent = { Text(stringResource(AppR.string.pop_white)) },
                    trailingContent = { Icon(painterResource(AppR.drawable.outline_chevron_right_white_24), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clickable { openList() },
                )
            }
            Spacer(Modifier.padding(bottom = 16.dp))
        }
        show()
    }

    @Composable
    private fun SwitchRow(title: String, info: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
        AppListItem(
            headlineContent = { Text(title) },
            supportingContent = info?.let { { Text(it) } },
            trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        )
    }

    private fun readSiteAllowed(): Boolean = siteAllowed(this)


    private fun changeMode(newMode: Int) {
        if (mode == newMode) return
        mode = newMode
        BrowserSettings.edit(appContext) { set(BrowserSettings.popBlock, newMode) }
    }

    /** Site ([site] = true, key [pageHost]) or page ([pageUrl]) allow switch: stored in the background. */
    private fun setBlock(site: Boolean, on: Boolean) {
        if (site) siteAllowed = on else pageAllowed = on
        val path = if (site) pageHost else pageUrl
        blockJob?.cancel()
        busy = true
        blockJob = taskScope.launch {
            try {
                offMain(appContext, "DialogAllowPopup.setBlock") { storeBlock(path, on) }
            } finally {
                if (isCurrent(blockJob)) busy = false
            }
        }
    }

    private fun openSettings() {
        val activity = hostActivity ?: return
        val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.settings.PopupSettingsActivity::class.java)
        intent.putExtra("EXTRA_POPUP", true)
        intent.putExtra("EXTRA_NOTI", true)
        intent.putExtra("EXTRA_INDEX", 11)
        intent.putExtra("EXTRA_PATH", pageUrl)
        activity.launchExternalForResult(intent, RequestCode.DIALOG_SETTINGS)
    }

    /** The list now opens as a Compose screen, [listOpen] guards double opens. */
    private fun openList() {
        val host = hostActivity ?: return
        if (hostActivity == null || listOpen) return
        listOpen = true
        ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.open(host, 21, pageUrl) {
            listOpen = false
            if (hostActivity != null) refreshState(false)
        }
    }

    /** Re-reads the switches (after the exception list or the settings screen changed them). */
    fun refreshState(refresh: Boolean) {
        if (mode != BrowserSettings.popBlock.value) mode = BrowserSettings.popBlock.value
        val site = readSiteAllowed()
        if (siteAllowed != site) siteAllowed = site
        val page = DataBookPop.instance(appContext).hasPage(pageUrl)
        if (pageAllowed != page) pageAllowed = page
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        blockJob?.cancel()
        val listener = adsListener
        adsListener = null
        listener?.onApply(false, adsBlockStart != BrowserSettings.adsBlock.value, listChanged, !settingsKept, false, null)
        hostActivity = null
        super.dismiss()
    }

    companion object {

        /** Whether the site [pageHost] is on the allowed-popups list. */
        @JvmStatic
        fun siteAllowed(dialog: DialogAllowPopup): Boolean {
            return try {
                val pop = DataBookPop.instance(dialog.appContext)
                val sites = pop.sites
                val host = dialog.pageHost
                !sites.isNullOrEmpty() && !host.isNullOrEmpty() && sites.contains(host)
            } catch (_: Exception) {
                false
            }
        }
    }
}
