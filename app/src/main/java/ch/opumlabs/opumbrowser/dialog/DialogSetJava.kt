package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * JavaScript settings for the current page ([path] = page URL; [pageUrl] = normalised URL, [pageHost] = its host): the global
 * JavaScript switch (`BrowserSettings.enableJs.value`), "block on this site" / "block on this page" (stored in the background in the
 * background, `DataBookJava` + `DbBookJava`), the exception list (`SiteListActivity` type 27), a settings icon
 * (Advanced settings, index 8) and Refresh. On dismiss the listener hears whether JavaScript is now effectively on
 * and whether it changed, as before. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogSetJava(
    mainActivity: MainActivity?,
    path: String?,
    dialogAdsListener: DialogAdsListener?,
) : ComposeBottomDialog(mainActivity) {
    var hostActivity: MainActivity? = mainActivity
    var appContext: android.content.Context? = context
    var adsListener: DialogAdsListener? = dialogAdsListener
    var pageUrl: String? = TextFormat.trimTrailingSlash(path)
    var pageHost: String? = UrlUtil.hostOfUrl(pageUrl, true)
    private var blockJob: Job? = null
    private var listOpen = false
    var jsStart: Boolean = false
    var refreshPage: Boolean = false
    var darkInfo: String? = null

    /** JavaScript on, blocked on this site, blocked on this page. */
    private var jsOn by mutableStateOf(BrowserSettings.enableJs.value)
    private var siteBlocked by mutableStateOf(false)
    private var pageBlocked by mutableStateOf(false)
    internal var busy by mutableStateOf(false)

    /** Adds or removes the JavaScript block for [path] (a host or a page) in the list and the database. */
    private fun storeBlock(path: String?, isAdd: Boolean) {
        val context = appContext
        if (isAdd) {
            DataBookJava.instance(context).addSite(path)
            DbBookJava.addPath(context, path)
            return
        }
        val dataBookJava = DataBookJava.instance(context)
        try {
            val sites: ArrayList<String?>? = dataBookJava.sites
            if (!sites.isNullOrEmpty() && !path.isNullOrEmpty()) {
                sites.remove(path)
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogSetJava.storeBlock", e)
        }
        if (context == null || path.isNullOrEmpty()) {
            return
        }
        DbUtil.deleteWhere(
            DbBookJava.get(context).writableDatabase,
            "DbBookJava_table",
            "_path=?",
            arrayOf<String?>(path)
        )
    }

    init {
        siteBlocked = readSiteBlocked()
        pageBlocked = DataBookJava.instance(appContext).hasPage(pageUrl)
        jsStart = BrowserSettings.enableJs.value && !siteBlocked && !pageBlocked
        val info = StringBuilder()
        info.append(context.getString(AppR.string.java_script_info)).append("\n")
        darkInfo = info.append(context.getString(AppR.string.dark_mode_info_2)).toString()
        val infoText = darkInfo
        setSheet {
            // like the old sheet: only the settings icon on top (the first row already names JavaScript)
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp)) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { openSettings() }) {
                    Icon(painterResource(AppR.drawable.outline_settings_black_20), contentDescription = stringResource(AppR.string.setting))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                SwitchRow(stringResource(AppR.string.java_script), infoText, jsOn, true) { setJs(it) }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                SwitchRow(stringResource(AppR.string.js_block_site), pageHost, siteBlocked, !busy) { setBlock(true, it) }
                SwitchRow(stringResource(AppR.string.js_block_page), null, pageBlocked, !busy) { setBlock(false, it) }
                AppListItem(
                    headlineContent = { Text(stringResource(AppR.string.js_black)) },
                    trailingContent = { Icon(painterResource(AppR.drawable.outline_chevron_right_white_24), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clickable { openList() },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { refreshPage = true; dismiss() }) { Text(stringResource(AppR.string.refresh)) }
            }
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

    private fun readSiteBlocked(): Boolean {
        val data = DataBookJava.instance(appContext)
        return try {
            val sites = data.sites
            !sites.isNullOrEmpty() && !pageHost.isNullOrEmpty() && sites.contains(pageHost)
        } catch (_: Exception) {
            false
        }
    }

    private fun setJs(on: Boolean) {
        jsOn = on
        BrowserSettings.edit(appContext) { set(BrowserSettings.enableJs, on) }
    }

    /** Site ([site] = true, key [pageHost]) or page ([pageUrl]) block switch: stored in the background. */
    private fun setBlock(site: Boolean, on: Boolean) {
        if (site) siteBlocked = on else pageBlocked = on
        val path = if (site) pageHost else pageUrl
        blockJob?.cancel()
        busy = true
        blockJob = taskScope.launch {
            try {
                offMain(appContext, "DialogSetJava.setBlock") { storeBlock(path, on) }
            } finally {
                if (isCurrent(blockJob)) busy = false
            }
        }
    }

    private fun openSettings() {
        val activity = hostActivity ?: return
        // JavaScript lives on the Privacy page since the settings were regrouped (2026-11-19)
        val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.settings.SiteSafetySettingsActivity::class.java)
        intent.putExtra("EXTRA_NOTI", true)
        intent.putExtra("EXTRA_INDEX", 8)
        intent.putExtra("EXTRA_PATH", pageUrl)
        activity.startActivity(intent)
    }

    /** The list now opens as a Compose screen, [listOpen] guards double opens. */
    private fun openList() {
        val host = hostActivity ?: return
        if (hostActivity == null || listOpen) return
        listOpen = true
        ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.open(host, 27, pageUrl) {
            listOpen = false
            if (hostActivity != null) refreshState(false)
        }
    }

    /** Re-reads the switches (after the exception list or the settings screen changed them). */
    fun refreshState(refresh: Boolean) {
        if (jsOn != BrowserSettings.enableJs.value) jsOn = BrowserSettings.enableJs.value
        val site = readSiteBlocked()
        if (siteBlocked != site) siteBlocked = site
        val page = DataBookJava.instance(appContext).hasPage(pageUrl)
        if (pageBlocked != page) pageBlocked = page
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        blockJob?.cancel()
        val listener = adsListener
        adsListener = null
        if (listener != null) {
            val jsOn = BrowserSettings.enableJs.value && !siteBlocked && !pageBlocked
            listener.onApply(jsStart != jsOn, jsOn, false, false, refreshPage, null)
        }
        hostActivity = null
        super.dismiss()
    }

    companion object {
    }
}
