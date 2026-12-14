package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.list.ListKind
import android.content.Context
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.async.isCurrent
import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * "Block link" for one link ([path] = page, [link] = link; [linkUrl] = normalised link, [linkHost] = its host): header with the
 * link's favicon (or a letter) and address plus a settings icon (Web Filter settings, index 17 / 16). Without a lock
 * (`SecretSettings.guardType(2)` == 0: neither its own nor the app lock) the feature is unavailable and the sheet offers the lock type (M3 menu over
 * `MainConst.lockValues`; biometric (4) is set directly, the others open the lock-setup screen, request 3) and the explanation.
 * With a lock: "block links to this site" / "this link" switches (stored in the background, `DataBookLink` / `DbBookLink`) and
 * the blocked-link list (`SiteListActivity` type 22). `WebViewActivity` sets [listChanged] / [settingsKept] and calls [refresh] after
 * its screens; the dismiss callback is unchanged. Compose now (on [ComposeBottomDialog]); same constructor, shows
 * itself.
 */
@Suppress("deprecation")
class DialogBlockLink(
    webViewActivity: WebViewActivity?,
    path: String?,
    link: String?,
    dialogAdsListener: DialogAdsListener?,
) : ComposeBottomDialog(webViewActivity) {
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    var adsListener: DialogAdsListener? = dialogAdsListener
    var pageUrl: String? = TextFormat.trimTrailingSlash(path)
    var linkUrl: String? = TextFormat.trimTrailingSlash(link)
    var linkHost: String? = UrlUtil.hostOfUrl(linkUrl, true)
    private var blockJob: Job? = null
    private var listOpen = false
    var linkLockType: Int = 0
    var siteBlock: Boolean = false
    var pageBlock: Boolean = false
    var adsBlockStart: Boolean = BrowserSettings.adsBlock.value
    var listChanged: Boolean = false
    var settingsKept: Boolean = false
    var listLoader: MainListLoader? = null

    private var lockType by mutableIntStateOf(0)
    private var siteBlocked by mutableStateOf(false)
    private var pageBlocked by mutableStateOf(false)
    private var lockMenu by mutableStateOf(false)
    private var favicon by mutableStateOf<Bitmap?>(null)
    internal var busy by mutableStateOf(false)

    /** Adds or removes the switch for [path] (a host or a full address) in the list and the database. */
    private fun storeBlock(path: String?, isAdd: Boolean) {
        val context = appContext
        if (isAdd) {
            DataBookLink.instance(context).addLink(path)
            DbBookLink.addPath(context, path)
            return
        }
        try {
            val entries = DataBookLink.instance(context).links
            if (!entries.isNullOrEmpty() && !path.isNullOrEmpty()) {
                entries.remove(path)
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogBlockLink.storeBlock", e)
        }
        if (context == null || path.isNullOrEmpty()) {
            return
        }
        DbUtil.deleteWhere(
            DbBookLink.get(context).writableDatabase,
            "DbBookLink_table",
            "_path=?",
            arrayOf<String?>(path)
        )
    }

    init {
        refresh()
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bmp = favicon
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(32.dp).clip(CircleShape))
                } else {
                    Box(
                        Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (letterHost() ?: "?").take(1).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Text(
                    title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                )
                IconButton(onClick = { openSettings() }) {
                    Icon(painterResource(AppR.drawable.outline_settings_black_20), contentDescription = stringResource(AppR.string.setting))
                }
            }
            HorizontalDivider()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (lockType == 0) {
                    Box {
                        ListItem(
                            headlineContent = { Text(stringResource(AppR.string.lock_type)) },
                            supportingContent = { Text(stringResource(MainConst.lockNames[lockType])) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable { lockMenu = true }.padding(horizontal = 8.dp),
                        )
                        ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = lockMenu, onDismiss = { lockMenu = false }) {
                            MainConst.lockValues.forEach { v ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(MainConst.lockNames[v])) },
                                    trailingIcon = { RadioButton(selected = SecretSettings.linkLockType.value == v, onClick = null) },
                                    onClick = { lockMenu = false; chooseLock(v) },
                                )
                            }
                        }
                    }
                    Text(
                        stringResource(AppR.string.password_lock_1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                } else {
                    SwitchRow(stringResource(AppR.string.link_block_site), linkHost, siteBlocked, !busy) { setBlock(true, it) }
                    SwitchRow(stringResource(AppR.string.link_block_page), null, pageBlocked, !busy) { setBlock(false, it) }
                    ListItem(
                        headlineContent = { Text(stringResource(AppR.string.blocked_link)) },
                        trailingContent = { Icon(painterResource(AppR.drawable.outline_chevron_right_white_24), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        modifier = Modifier.clickable { openList() }.padding(horizontal = 8.dp),
                    )
                }
                Spacer(Modifier.padding(bottom = 16.dp))
            }
        }
        loadFavicon()
        show()
    }

    @Composable
    private fun SwitchRow(title: String, info: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
        ListItem(
            headlineContent = { Text(title) },
            supportingContent = info?.let { { Text(it) } },
            trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 8.dp),
        )
    }

    private val title: String = run {
        val decoded = UrlUtil.urlDecode(linkUrl)
        if (decoded.isNullOrEmpty()) linkUrl ?: "" else decoded
    }

    /** Host for the letter icon: without a leading "x." or "www.". */
    private fun letterHost(): String? {
        val page = linkUrl ?: return null
        var host = UrlUtil.hostOfUrl(page, true)
        if (host.isNullOrEmpty()) {
            host = page
        } else if (host.length > 2 && host.startsWith(".", 1)) {
            host = host.substring(2)
        } else if (host.length > 4 && host.startsWith("www.")) {
            host = host.substring(4)
        }
        return host
    }

    private fun loadFavicon() {
        val page = linkUrl
        if (page.isNullOrEmpty()) return
        val item = ChildItem()
        item.listType = ListKind.HISTORY
        item.itemType = 11
        item.path = page
        val cached = MainListLoader.cachedIconFor(item)
        if (ImageUtil.isBitmapOk(cached)) {
            favicon = cached
            return
        }
        val ctx = appContext ?: return
        val target = android.view.View(ctx)
        target.setTag(0)
        val loader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: android.view.View?) {}
            override fun onLoaded(childItem: ChildItem?, view: android.view.View?, bitmap: Bitmap?) {
                if (ImageUtil.isBitmapOk(bitmap)) favicon = bitmap
            }
        })
        listLoader = loader
        loader.enqueue(item, target)
    }

    /** Re-reads lock type and both switches (also called by `WebViewActivity` after the lock / settings screens). */
    fun refresh() {
        // the lock that guards the blocked links: their own or the app lock (2026-11-27)
        linkLockType = SecretSettings.guardType(2)
        lockType = linkLockType
        siteBlock = DataBookLink.instance(appContext).hasExact(linkHost)
        pageBlock = DataBookLink.instance(appContext).hasSite(linkUrl)
        siteBlocked = siteBlock
        pageBlocked = pageBlock
    }

    private fun setBlock(site: Boolean, on: Boolean) {
        if (site) {
            siteBlock = on
            siteBlocked = on
        } else {
            pageBlock = on
            pageBlocked = on
        }
        val path = if (site) linkHost else linkUrl
        blockJob?.cancel()
        busy = true
        blockJob = taskScope.launch {
            try {
                offMain(appContext, "DialogBlockLink.setBlock") { storeBlock(path, on) }
            } finally {
                if (isCurrent(blockJob)) busy = false
            }
        }
    }

    private fun chooseLock(type: Int) {
        if (type == 0) return
        if (type == 4) {
            if (SecretSettings.linkLockType.value != type && MainUtil.canUseBiometric(appContext, true)) {
                SecretSettings.editLocal { set(SecretSettings.linkLockType, type) }
                SecretSettings.editLocal { set(SecretSettings.linkLockCode, "") }
                PrefSecret.saveLinkLock(appContext)
                refresh()
            }
            return
        }
        val activity = hostActivity ?: return
        val intent = AppIntents.lockIntent(appContext, type)
        intent.putExtra("EXTRA_PASS", 2)
        intent.putExtra(Extras.KIND, LockComposeActivity.SET_CODE)
        activity.launchExternalForResult(intent, RequestCode.UNLOCK_SECRET)
    }

    private fun openSettings() {
        val activity = hostActivity ?: return
        val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.settings.BlockedSettingsActivity::class.java)
        intent.putExtra("EXTRA_POPUP", true)
        intent.putExtra("EXTRA_NOTI", true)
        intent.putExtra("EXTRA_INDEX", if (SecretSettings.guardType(2) == 0) 17 else 16)
        intent.putExtra("EXTRA_PATH", pageUrl)
        activity.launchExternalForResult(intent, RequestCode.DIALOG_SETTINGS)
    }

    /** The list now opens as a Compose screen, [listOpen] guards double opens. */
    private fun openList() {
        val host = hostActivity ?: return
        if (hostActivity == null || listOpen) return
        listOpen = true
        ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.open(host, 22, pageUrl) {
            listOpen = false
            if (hostActivity != null) refreshBlock(false)
        }
    }

    /** Refresh after a sub-list, and pass [refreshFlag] on to the open list. */
    fun refreshBlock(refreshFlag: Boolean) {
        refresh()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        blockJob?.cancel()
        val listener = adsListener
        adsListener = null
        listener?.onApply(false, adsBlockStart != BrowserSettings.adsBlock.value, listChanged, !settingsKept, false, null)
        listLoader?.release()
        listLoader = null
        hostActivity = null
        super.dismiss()
    }

    companion object {
    }
}
