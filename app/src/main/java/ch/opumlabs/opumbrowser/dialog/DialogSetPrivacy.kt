package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.main.RequestCode
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Intent
import android.os.Handler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import android.os.Looper
import android.webkit.WebViewDatabase
import com.bumptech.glide.Glide
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearSecret
import ch.opumlabs.opumbrowser.main.WebData.clearCookies
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.WebData

/**
 * Clear browsing data. Six check boxes (mask [deleteMask]: 2 recent searches, 4 history, 8 cookies / site data, 16 cache,
 * 32 normal tabs, 64 secret tabs). With [exitMode] = true it edits "delete on exit" (`BrowserSettings.exitDelete.value`, Apply); otherwise it
 * deletes now (`BrowserSettings.dataDelete.value` remembered; Delete disabled with nothing ticked; the deletion itself, [DeletedTask],
 * is unchanged and runs in the background; [TabDeletedListener] hears when the current tabs were deleted). With [fromMenu]
 * a settings icon opens the privacy settings (request 35; `WebViewActivity` then sets [settingsOpened] and calls [loadMask]). Compose now
 * (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogSetPrivacy(
    mainActivity: android.app.Activity?,
    exitModeParam: Boolean,
    fromMenuParam: Boolean,
    tabDeletedListener: TabDeletedListener?,
) : ComposeBottomDialog(mainActivity) {
    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var deletedListener: TabDeletedListener? = tabDeletedListener
    var exitMode: Boolean = exitModeParam
    var fromMenu: Boolean = fromMenuParam
    var deleteMask: Int = 0
    var settingsOpened: Boolean = false
    var applying: Boolean = false
    var tabsDeleted: Boolean = false

    internal val ui = Handler(android.os.Looper.getMainLooper())
    private var mask by mutableIntStateOf(0)
    private var deleting by mutableStateOf(false)

    private class Row6(val bit: Int, val title: Int, val info: Int)

    private val rows = listOf(
        Row6(2, AppR.string.recent_search, 0),
        Row6(4, AppR.string.history, 0),
        Row6(8, AppR.string.cookie, AppR.string.cookie_info),
        Row6(16, AppR.string.cache, AppR.string.cache_info),
        Row6(32, AppR.string.normal_tab, 0),
        Row6(64, AppR.string.secret_tab, 0),
    )

    private fun deletedTask(): Runnable {
        fun deletedDone() {
            if (appContext == null) {
                return
            }
            if (tabsDeleted) {
                settingsOpened = false
                deletedListener?.onDeleted()
            }
            if (deleteMask != 0) {
                showToast(appContext, AppR.string.deleted)
            }
            dismiss()
        }
        return object : Runnable {
            override fun run() {
                val dialog = this@DialogSetPrivacy
                val context = dialog.appContext ?: return
                val flags = dialog.deleteMask
                if ((flags and 2) == 2) {
                    DbBookRecent.clearAll(context)
                }
                var history = false
                if ((flags and 4) == 4) {
                    DbBookHistory.clearAll(dialog.appContext)
                    history = true
                }
                if ((flags and 8) == 8) {
                    WebData.ensureWebViewDir(dialog.appContext)
                }
                if ((flags and 16) == 16) {
                    val ctx = dialog.appContext
                    ch.opumlabs.opumbrowser.glide.ImageCache.clearMemory()
                    if (ctx != null) try {
                        val glide = Glide.get(ctx)
                        require(Looper.myLooper() != Looper.getMainLooper()) { "You must call this method on a background thread" }
                        glide.clearDiskCache()
                    } catch (e: Exception) {
                        AppLog.skipped("DialogSetPrivacy.run", e)
                    }
                    WebData.clearCacheDirs(dialog.appContext)
                    DbBookDown.clearDone(dialog.appContext)
                }
                val normalTabs = (flags and 32) == 32
                val secretTabs = (flags and 64) == 64
                val currentDeleted = (normalTabs && !SyncSettings.secretMode.value) || (secretTabs && SyncSettings.secretMode.value)
                if (normalTabs) {
                    if (secretTabs) {
                        DbBookTab.clearAll(dialog.appContext)
                    } else {
                        clearSecret(dialog.appContext, false)
                    }
                } else if (secretTabs) {
                    clearSecret(dialog.appContext, true)
                }
                if (history && normalTabs && secretTabs && dialog.appContext != null) {
                    deleteWhere(DbBookIcon.get(dialog.appContext).writableDatabase, "DbBookIcon_table", null, null)
                }
                dialog.tabsDeleted = currentDeleted
                dialog.ui.post { deletedDone() }
            }
        }
    }

    interface TabDeletedListener {
        fun onDeleted()
    }

    init {
        loadMask()
        setSheet {
            if (fromMenu) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, top = 8.dp)) {
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { openSettings() }) {
                        Icon(painterResource(AppR.drawable.outline_settings_black_20), contentDescription = null)
                    }
                }
            } else {
                Spacer(Modifier.padding(top = 12.dp))
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                rows.forEach { r ->
                    val on = (mask and r.bit) == r.bit
                    AppListItem(
                        headlineContent = { Text(stringResource(r.title)) },
                        supportingContent = if (r.info != 0) ({ Text(stringResource(r.info)) }) else null,
                        trailingContent = { Checkbox(checked = on, onCheckedChange = { set(r.bit, it) }, enabled = !deleting) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable(enabled = !deleting) { set(r.bit, !on) },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { apply() }, enabled = !deleting && (exitMode || mask != 0)) {
                    Text(stringResource(if (exitMode) AppR.string.apply else AppR.string.delete))
                }
            }
        }
        show()
    }

    private fun set(bit: Int, on: Boolean) {
        deleteMask = if (on) deleteMask or bit else deleteMask and bit.inv()
        mask = deleteMask
    }

    /** (Re)reads the mask from the prefs; the rows follow. */
    fun loadMask() {
        deleteMask = if (exitMode) BrowserSettings.exitDelete.value else BrowserSettings.dataDelete.value
        mask = deleteMask
    }

    private fun openSettings() {
        val activity = hostActivity ?: return
        val intent = Intent(appContext, ch.opumlabs.opumbrowser.ui.settings.ClearDataSettingsActivity::class.java)
        intent.putExtra("EXTRA_POPUP", true)
        (activity as? ch.opumlabs.opumbrowser.main.ActivityHost)?.launchExternalForResult(intent, RequestCode.DIALOG_SETTINGS)
    }

    private fun apply() {
        val context = appContext ?: return
        if (applying) return
        applying = true
        if (exitMode) {
            if (BrowserSettings.exitDelete.value != deleteMask) {
                BrowserSettings.edit(context) { set(BrowserSettings.exitDelete, deleteMask) }
            }
            dismiss()
            return
        }
        deleting = true
        if (BrowserSettings.dataDelete.value != deleteMask) {
            BrowserSettings.edit(context) { set(BrowserSettings.dataDelete, deleteMask) }
        }
        val work = deletedTask()
        if ((deleteMask and 8) != 8) {
            runInBackground(work)
        } else {
            // site data: WebView storage (callback on the main thread), then HTTP auth, then cookies, then the rest
            WebData.clearBrowsingData(ui, Runnable {
                ui.post {
                    val ctx = appContext ?: return@post
                    try {
                        android.webkit.WebViewDatabase.getInstance(ctx).clearHttpAuthUsernamePassword()
                    } catch (e: Exception) {
                        AppLog.skipped("DialogSetPrivacy.apply", e)
                    } catch (_: NoSuchMethodError) {
                    }
                    ui.post {
                        val appCtx = appContext ?: return@post
                        WebData.clearCookies(appCtx)
                        runInBackground(work)
                    }
                }
            })
        }
    }


    override fun canCancelFromScrim(): Boolean = !deleting

    override fun dismiss() {
        if (settingsOpened) {
            settingsOpened = false
            deletedListener?.onDeleted()
        }
        hostActivity = null
        appContext = null
        deletedListener = null
        super.dismiss()
    }

    companion object {
    }
}
