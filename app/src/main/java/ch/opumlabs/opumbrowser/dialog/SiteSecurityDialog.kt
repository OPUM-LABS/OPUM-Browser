package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.launchWork
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.IconButton
import ch.opumlabs.opumbrowser.main.AppLog
import android.net.http.SslCertificate
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.web.deleteSiteCookies
import ch.opumlabs.opumbrowser.web.reloadPage
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.text.DateFormat
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.web.warnedCertificate

/**
 * Tap on the lock in the address bar (2026-11-20, owner's request): a short answer to "is this site secure?" (secure,
 * or a certificate error the user chose to continue past), who the certificate was issued to and by and until when,
 * and a button to the full certificate ([DialogWebCerti]). Below that, like Chrome's page info: the site's saved
 * permissions as switches (`DbBookPms`) with "Reset permissions", "Clear site data" (cookies and storage, after a confirmation)
 * and "Site settings" (the saved site permissions). Ads and pop-ups per site are in the Web Filter dialog (shield). The page reloads on close when something changed. Shows itself.
 */
class SiteSecurityDialog(
    activity: WebViewActivity,
    webView: WebView?,
    /** View certificate: with the certificate of a warning page, or null for the page's own. */
    private val onDetails: (SslCertificate?) -> Unit,
) : ComposeBottomDialog(activity) {
    private val wa: WebViewActivity = activity
    private val pageUrl: String = webView?.url ?: ""
    /** Key the browser stores permissions under (the page host); [listHost] = the host without "www." for messages. */
    private val pmsHost: String? = activity.pageState.pageHost
    private val listHost: String? = ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl(pageUrl, true)
    private var allow by mutableIntStateOf(0)
    private var block by mutableIntStateOf(0)
    private var confirmClear by mutableStateOf(false)
    private var changed = false

    init {
        // three states (2026-11-28): secure; the certificate warning page is showing (the site is not opened); the
        // user continued past a certificate error. Before, a warning page was called secure, with no certificate.
        val nest = webView as? WebNestView
        val warned: SslCertificate? = nest?.warnedCertificate()
        val warning = nest?.errors?.sslView != null
        val cert: SslCertificate? = warned ?: try { webView?.certificate } catch (_: Exception) { null }
        val host = try { android.net.Uri.parse(webView?.url ?: "").host } catch (_: Exception) { null } ?: ""
        val bypassed = warning || nest?.errors?.sslBypassedHost?.let { it.isNotEmpty() && it == host } == true
        // "http://": nothing is encrypted (until 2026-12-14 it was called secure too)
        val plain = !bypassed && webView?.url?.startsWith("http://", ignoreCase = true) == true
        val issuedTo = cert?.issuedTo?.cName?.takeIf { it.isNotBlank() }
        val issuedBy = (cert?.issuedBy?.oName?.takeIf { it.isNotBlank() } ?: cert?.issuedBy?.cName)?.takeIf { it.isNotBlank() }
        val validUntil = cert?.validNotAfterDate?.let { DateFormat.getDateInstance(DateFormat.LONG).format(it) }
        setSheet {
            val warn = MaterialTheme.colorScheme.error
            val ok = if (MaterialTheme.colorScheme.background.luminanceIsDark()) Color(0xFF81C995) else Color(0xFF188038)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (bypassed || plain) Sym.Warning else Sym.Lock, null,
                        tint = if (bypassed) warn else if (plain) MaterialTheme.colorScheme.onSurfaceVariant else ok, modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(if (bypassed) R.string.sec_bypassed else if (plain) R.string.sec_plain else R.string.sec_secure),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                if (host.isNotEmpty()) {
                    Text(
                        host, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 36.dp, top = 2.dp),
                    )
                }
                Text(
                    stringResource(if (warning) R.string.sec_warning_info else if (bypassed) R.string.sec_bypassed_info else if (plain) R.string.sec_plain_info else R.string.sec_secure_info),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
                if (!plain) Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (cert == null) {
                            Text(stringResource(R.string.no_info), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Fact(R.string.sec_issued_to, issuedTo)
                            Fact(R.string.sec_issued_by, issuedBy)
                            Fact(R.string.sec_valid_until, validUntil)
                        }
                    }
                    // the whole certificate: an icon next to its facts (owner, 2026-12-11; was a "View Certificate"
                    // button at the bottom), the shield the menus show for it
                    if (cert != null) {
                        IconButton(onClick = { dismiss(); onDetails(warned) }) {
                            Icon(
                                painterResource(R.drawable.outline_verified_user_black_24), stringResource(R.string.view_certi),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            if (host.isNotEmpty()) SiteControls()
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { dismiss() }) { Text(stringResource(R.string.close)) }
            }
        }
        if (host.isNotEmpty()) load()
        show()
    }

    /** Reads the site's saved permissions. */
    private fun load() {
        val ctx = wa.applicationContext
        taskScope.launchWork(ctx, "SiteSecurityDialog.load", {
            var a = 0
            var b = 0
            val key = pmsHost
            if (!key.isNullOrEmpty()) {
                var cursor: android.database.Cursor? = null
                try {
                    cursor = ch.opumlabs.opumbrowser.db.DbUtil.query(
                        ch.opumlabs.opumbrowser.db.book.DbBookPms.get(ctx).writableDatabase, "DbBookPms_table",
                        arrayOf("_allow", "_block"), "_path=?", arrayOf(key), null,
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        a = cursor.getInt(0)
                        b = cursor.getInt(1)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("SiteSecurityDialog.load", e)
                }
                cursor?.close()
            }
            Pair(a, b)
        }) { (a, b) ->
            allow = a
            block = b
        }
    }

    @Composable
    private fun SiteControls() {
        val perms = allow or block
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (perms != 0) {
                Header(R.string.site_info_permissions)
                for ((bit, label) in listOf(
                    DialogPermission.CAMERA to R.string.camera, DialogPermission.MIC to R.string.perm_mic,
                    DialogPermission.LOCATION to R.string.location, DialogPermission.PROTECTED to R.string.perm_protected,
                )) {
                    if ((perms and bit) == 0) continue
                    SwitchLine(stringResource(label), (allow and bit) != 0) { setPermission(bit, it) }
                }
                TextButton(onClick = { resetPermissions() }, modifier = Modifier.padding(start = 12.dp)) {
                    Text(stringResource(R.string.site_info_reset_perms))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                TextButton(onClick = { confirmClear = true }) { Text(stringResource(R.string.site_info_clear)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { openSiteSettings() }) { Text(stringResource(R.string.pms_site_settings)) }
            }
        }
        if (confirmClear) {
            AlertDialog(
                onDismissRequest = { confirmClear = false },
                title = { Text(stringResource(R.string.site_info_clear)) },
                text = { Text(stringResource(R.string.site_info_clear_info, listHost ?: "")) },
                confirmButton = { TextButton(onClick = { confirmClear = false; clearSiteData() }) { Text(stringResource(R.string.site_info_clear_ok)) } },
                dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }

    @Composable
    private fun Header(title: Int) {
        Text(
            stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 4.dp),
        )
    }

    @Composable
    private fun SwitchLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 24.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }

    /** Allows ([on]) or blocks one saved permission of the site. */
    private fun setPermission(bit: Int, on: Boolean) {
        allow = if (on) allow or bit else allow and bit.inv()
        block = if (on) block and bit.inv() else block or bit
        changed = true
        val key = pmsHost ?: return
        val a = allow
        val b = block
        val ctx = wa.applicationContext
        taskScope.launchWork(ctx, "SiteSecurityDialog.save", {
            val values = android.content.ContentValues()
            values.put("_allow", a)
            values.put("_block", b)
            values.put("_time", System.currentTimeMillis())
            ch.opumlabs.opumbrowser.db.DbUtil.updateWhere(
                ch.opumlabs.opumbrowser.db.book.DbBookPms.get(ctx).writableDatabase, "DbBookPms_table", values, "_path=?", arrayOf(key),
            )
        })
    }

    /** Forgets the site's permission decisions: it asks again next time. */
    private fun resetPermissions() {
        allow = 0
        block = 0
        changed = true
        val key = pmsHost ?: return
        val ctx = wa.applicationContext
        taskScope.launchWork(ctx, "SiteSecurityDialog.delete", {
            ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere(
                ch.opumlabs.opumbrowser.db.book.DbBookPms.get(ctx).writableDatabase, "DbBookPms_table", "_path=?", arrayOf(key),
            )
        })
    }

    /** Cookies and web storage (local storage, IndexedDB, caches) of the site; the page reloads on close. */
    private fun clearSiteData() {
        val uri = try { android.net.Uri.parse(pageUrl) } catch (_: Exception) { null } ?: return
        val host = uri.host ?: return
        try { wa.deleteSiteCookies(pageUrl, host) } catch (e: Exception) { AppLog.skipped("SiteSecurityDialog.clearSiteData", e) }
        val origin = uri.scheme + "://" + host + if (uri.port > 0) ":" + uri.port else ""
        try { ch.opumlabs.opumbrowser.web.WebProfiles.webStorage()?.deleteOrigin(origin) } catch (e: Exception) { AppLog.skipped("SiteSecurityDialog.clearSiteData", e) }
        changed = true
        ch.opumlabs.opumbrowser.main.MainUtil.showToast(wa, R.string.site_info_cleared)
    }

    private fun openSiteSettings() {
        ch.opumlabs.opumbrowser.ui.settings.SiteSettingsActivity.open(wa, pmsHost ?: listHost)
    }

    override fun dismiss() {
        val reload = changed
        changed = false
        super.dismiss()
        if (reload) wa.reloadPage()
    }

    @Composable
    private fun Fact(label: Int, value: String?) {
        if (value.isNullOrBlank()) return
        Row {
            Text(
                stringResource(label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                modifier = Modifier.width(112.dp),
            )
            Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }

    private fun Color.luminanceIsDark(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f
}
