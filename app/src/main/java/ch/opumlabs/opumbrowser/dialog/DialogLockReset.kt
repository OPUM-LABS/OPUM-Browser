package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.settings.CleanSettingsActivity
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.Context
import android.webkit.WebViewDatabase
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.WebData.clearBrowsingData
import ch.opumlabs.opumbrowser.main.WebData.clearCookies
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefEditor.Companion.withAlpha
import ch.opumlabs.opumbrowser.pref.PrefEditor.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefZtri
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetButtons

/**
 * "Forgot the lock?" reset ([resetTypeParam]: 0 = app lock (with the secret-mode note when it is on), 1 = saved passwords' lock,
 * 2 = link lock): the explanation and Reset, which clears that lock and the data it protected in the background
 * (old `SameObjectTask` / `7` / `8`, unchanged: lock prefs, secret quick access / bookmarks / downloads / recent /
 * history / tabs, saved passwords and their pass-icon / editor prefs, link list, HTTP auth), then says "Reset" and
 * calls [DialogApplyListener.onApply]. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogLockReset(activity: Activity?, resetTypeParam: Int, dialogApplyListener: DialogApplyListener?) : ComposeBottomDialog(activity) {
    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var appContext: Context? = context
    var applyListener: DialogApplyListener? = dialogApplyListener
    var resetType: Int = resetTypeParam
    var resetting: Boolean = false
    /** The app lock reset cleared the locked workspace in use: the browser opens Main now ([WorkspaceData.clearLocked]). */
    @Volatile var leftSpace: Boolean = false

    private var busy by mutableStateOf(false)

    init {
        setSheet {
            val text = when {
                resetType == 2 -> stringResource(AppR.string.link_reset_guide)
                resetType != 0 -> stringResource(AppR.string.password_reset_guide)
                SecretSettings.lockSecret.value -> stringResource(AppR.string.lock_reset_guide) + "\n" + stringResource(AppR.string.lock_spaces_guide)
                else -> stringResource(AppR.string.lock_reset_guide)
            }
            Text(
                text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).fillMaxWidth()
                    .heightIn(min = 72.dp).padding(24.dp),
            )
            if (busy) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            SheetButtons({ reset() }, mainLabel = AppR.string.reset, mainEnabled = !busy)
        }
        show()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    /** Reset. */
    private fun reset() {
        if (resetting) return
        resetting = true
        busy = true
        setCanceledOnTouchOutside(false)
        runInBackground(sameObjectTask())
    }


    private fun sameObjectTask(): Runnable {
        return Runnable {
            val found: Boolean
            val resetType = this.resetType
            var notFound = true
            if (resetType != 0) {
                val context = appContext
                if (resetType == 2) {
                    val labels = CleanSettingsActivity.overLabels
                    if (context != null) {
                        if (SecretSettings.linkLockType.value != 0 || !MainUtil.sameObject(SecretSettings.linkLockCode.value, "")) {
                            SecretSettings.editLocal { set(SecretSettings.linkLockType, 0) }
                            SecretSettings.editLocal { set(SecretSettings.linkLockCode, "") }
                            val prefSecret = PrefSecret.get(context, false)
                            prefSecret.removeKey("mLinkLockType")
                            prefSecret.removeKey("mLinkLockCode")
                            prefSecret.save()
                        }
                        DataBookLink.instance(context).links = null
                        DataBookLink.instance(context).clear()
                        deleteWhere(
                            DbBookLink.get(context).writableDatabase,
                            "DbBookLink_table",
                            null,
                            null
                        )
                    }
                    postDone()
                    return@Runnable
                }
                if (context != null) {
                    if (SecretSettings.savePass.value || SecretSettings.loginLock.value || SecretSettings.passLockType.value != 0 || !MainUtil.sameObject(
                            SecretSettings.passLockCode.value,
                            ""
                        )
                    ) {
                        SecretSettings.editLocal { set(SecretSettings.savePass, false) }
                        SecretSettings.editLocal { set(SecretSettings.loginLock, false) }
                        SecretSettings.editLocal { set(SecretSettings.passLockType, 0) }
                        SecretSettings.editLocal { set(SecretSettings.passLockCode, "") }
                        val prefSecret = PrefSecret.get(context, false)
                        prefSecret.putBool("mSavePass2", false) // written: an absent key would read as on (new default)
                        prefSecret.removeKey("mLoginLock")
                        prefSecret.removeKey("mPassLockType2")
                        prefSecret.removeKey("mPassLockCode2")
                        prefSecret.save()
                    }
                    if (!ZtriSettings.passIcon.value || (-1.0f).compareTo(ZtriSettings.passLtX.value) != 0 || (-1.0f).compareTo(ZtriSettings.passRtX.value) != 0 || (-1.0f).compareTo(ZtriSettings.passUpY.value) != 0 || (-1.0f).compareTo(ZtriSettings.passDnY.value) != 0
                    ) {
                        ZtriSettings.editLocal { set(ZtriSettings.passIcon, true) }
                        ZtriSettings.editLocal { set(ZtriSettings.passLtX, -1.0f) }
                        ZtriSettings.editLocal { set(ZtriSettings.passRtX, -1.0f) }
                        ZtriSettings.editLocal { set(ZtriSettings.passUpY, -1.0f) }
                        ZtriSettings.editLocal { set(ZtriSettings.passDnY, -1.0f) }
                        val prefZtri = PrefZtri.get(context)
                        prefZtri.removeKey("mPassIcon")
                        prefZtri.removeKey("mPassLtX")
                        prefZtri.removeKey("mPassRtX")
                        prefZtri.removeKey("mPassUpY")
                        prefZtri.removeKey("mPassDnY")
                        prefZtri.save()
                    }
                    val color = ch.opumlabs.opumbrowser.pref.ButtonTint.THEME
                    val passPos = MainConst.presetPositions[5]
                    if (EditorSettings.passAlpha.value != ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME || EditorSettings.passColor.value != color || (EditorSettings.passPos.value).compareTo(passPos) != 0
                    ) {
                        EditorSettings.editLocal { set(EditorSettings.passAlpha, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME) }
                        EditorSettings.editLocal { set(EditorSettings.passColor, color) }
                        EditorSettings.editLocal { set(EditorSettings.passPos, passPos) }
                        PrefEditor.passArgb = ch.opumlabs.opumbrowser.pref.ButtonTint.argb(color, ch.opumlabs.opumbrowser.pref.ButtonTint.ALPHA_THEME)
                        val prefEditor = PrefEditor.get(context)
                        prefEditor.removeKey("mPassAlpha")
                        prefEditor.removeKey("mPassColor")
                        prefEditor.removeKey("mPassPos")
                        prefEditor.save()
                    }
                    deleteWhere(DbBookPass.get(context).writableDatabase, "DbBookPass_table", null, null)
                }
                postDone()
                return@Runnable
            }
            appContext?.let { context ->
                SecretSettings.editLocal { set(SecretSettings.lockType, 0) }
                SecretSettings.editLocal { set(SecretSettings.lockCode, "") }
                val prefSecret = PrefSecret.get(context, false)
                prefSecret.removeKey("mLockType2")
                prefSecret.removeKey("mLockCode2")
                prefSecret.save()
                // only locked workspaces: just those are cleared (what "Initialization target" lists is for the whole app)
                if (SecretSettings.lockSecret.value) {
                    leftSpace = ch.opumlabs.opumbrowser.web.WorkspaceData.clearLocked(context)
                    postDone()
                    return@Runnable
                }
                val lockReset = SecretSettings.lockReset.value
                if (lockReset != 0) {
                    val resetBit = lockReset and 2
                    if (resetBit == 2) {
                        deleteWhere(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", null, null)
                    }
                    if ((SecretSettings.lockReset.value and 4) == 4) {
                        deleteWhere(
                            DbBookWeb.get(context).writableDatabase,
                            "DbBookWeb_table",
                            null,
                            null
                        )
                    }
                    if ((SecretSettings.lockReset.value and 8) == 8) {
                        deleteWhere(
                            DbBookDown.get(context).writableDatabase,
                            "DbBookDown_table",
                            null,
                            null
                        )
                    }
                    if ((SecretSettings.lockReset.value and 16) == 16) {
                        DbBookRecent.clearAll(context)
                    }
                    if ((SecretSettings.lockReset.value and 32) == 32) {
                        DbBookHistory.clearAll(context)
                        found = true
                    } else {
                        found = false
                    }
                    if ((SecretSettings.lockReset.value and 64) == 64) {
                        if (SyncSettings.normalIndex.value != 0 || PrefSync.currentSecretIndex != 0) {
                            SyncSettings.editLocal { set(SyncSettings.normalIndex, 0) }
                            PrefSync.currentSecretIndex = 0
                            PrefSync.normalIndex = 0
                            PrefSync.savedIndex = 0
                            val prefSync = PrefSync.get(context, false)
                            prefSync.removeKey("mNormalIndex")
                            prefSync.removeKey("mSecretIndex")
                            prefSync.save()
                        }
                        DbBookTab.clearAll(context)
                    } else {
                        notFound = false
                    }
                    if (found && notFound) {
                        deleteWhere(
                            DbBookIcon.get(context).writableDatabase,
                            "DbBookIcon_table",
                            null,
                            null
                        )
                    }
                }
                val lockResetValue = SecretSettings.lockReset.value
                if (lockResetValue == 0) {
                    postDone()
                    return@Runnable
                }
                if ((lockResetValue and 32) != 32) {
                    postDone()
                    return@Runnable
                }
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { clearBrowsingData() }
            }
        }
    }
    private fun applyTask() {
        showToast(appContext, AppR.string.reset_noti)
        applyListener?.onApply()
    }
    private fun clearBrowsingData() {
        val context = appContext ?: return
        clearBrowsingData(mainHandler, clearCookiesTask())
    }
    private fun clearCookiesTask(): Runnable {
        fun postDoneTask(): Runnable {
            fun clearCookiesDone() {
                val context = appContext ?: return
                clearCookies(context)
                postDone()
            }
            return Runnable {
                appContext?.let { context ->
                    try {
                        WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
                    } catch (e: Exception) {
                        AppLog.skipped("DialogLockReset.clearCookiesDone", e)
                    } catch (_: NoSuchMethodError) {
                    }
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post { clearCookiesDone() }
                }
            }
        }
        return Runnable {
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(postDoneTask())
        }
    }


    fun postDone() {
        mainHandler?.post { applyTask() }
    }

    override fun dismiss() {
        appContext = null
        applyListener = null
        super.dismiss()
    }

    companion object {
    }
}
