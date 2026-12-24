package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import androidx.core.app.ActivityCompat
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.existsWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogPassInfo
import ch.opumlabs.opumbrowser.dialog.DialogPassInfo.PassInfoListener
import ch.opumlabs.opumbrowser.dialog.DialogPermission
import ch.opumlabs.opumbrowser.main.AppIntents.lacksPermission
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.AppPermission
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainUtil.isLockEnabled
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import ch.opumlabs.opumbrowser.main.stopAll
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBool
import ch.opumlabs.opumbrowser.pref.PrefSet.putBoolNow
import ch.opumlabs.opumbrowser.pref.PrefSet.putInt
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.wview.WebFltView
import ch.opumlabs.opumbrowser.wview.WebFltView.FltViewListener
import java.lang.Exception
import java.util.ArrayList

internal fun promptDialogCancelled(webViewActivity: WebViewActivity): DialogInterface.OnCancelListener {
    return DialogInterface.OnCancelListener { dialogInterface ->
        webViewActivity.dialogsState.promptDialog?.let { dialogPrompt ->
            dialogPrompt.dismiss()
            webViewActivity.dialogsState.promptDialog = null
        }
    }
}

internal fun promptDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.promptDialog?.let { dialogPrompt ->
            dialogPrompt.dismiss()
            webViewActivity.dialogsState.promptDialog = null
        }
    }
}

internal fun editAuthDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.editAuthDialog?.let { dialogEditAuth ->
            dialogEditAuth.dismiss()
            webViewActivity.dialogsState.editAuthDialog = null
        }
    }
}

class HandlePermissionRequestTask(val activity: WebViewActivity,
                                     val request: PermissionRequest?,
                                     val geoCallback: GeolocationPermissions.Callback?,
                                     val origin: String?
) : Runnable {

    /** Answers a request that is dropped with "no": left unanswered, the page's call never ended (2026-12-17 review). */
    private fun denyRequest(permissionRequest: PermissionRequest?, callback: GeolocationPermissions.Callback?, permissionOrigin: String?) {
        activity.runOnUiThread { answerPermissionNo(permissionRequest, callback, permissionOrigin) }
    }

    private fun permissionRequestStep(pending: Boolean, busy: Boolean, permissionRequest: PermissionRequest?, allow: Boolean, callback: GeolocationPermissions.Callback?, origin: String?, allowed: Boolean): Runnable {
        return Runnable {
            val webViewActivity = activity
            val wantsCamera = webViewActivity.permissionState.requestsCamera
            val permissionOrigin = origin
            var found = false
            if (!wantsCamera && !webViewActivity.permissionState.requestsMic) {
                val wantsProtected = webViewActivity.permissionState.requestsProtectedMedia
                if (wantsProtected) {
                    if (!webViewActivity.permissionState.offerMidi) {
                        if (wantsProtected && allow) {
                            webViewActivity.permissionState.grantAllowed(permissionRequest)
                            return@Runnable
                        } else {
                            permissionRequest?.deny()
                            return@Runnable
                        }
                    }
                } else if (webViewActivity.permissionState.requestsLocation && !webViewActivity.permissionState.offerLocation) {
                    callback?.invoke(permissionOrigin, allowed, false)
                    return@Runnable
                }
            } else if (!webViewActivity.permissionState.offerCamera && !webViewActivity.permissionState.offerMic) {
                val wantsMic = webViewActivity.permissionState.requestsMic
                if (wantsCamera) {
                    if (!wantsMic) {
                        found = pending
                    } else if (pending && busy) {
                        found = true
                    }
                } else if (wantsMic) {
                    found = busy
                }
                if (found) {
                    webViewActivity.permissionState.grantAllowed(permissionRequest)
                    return@Runnable
                } else {
                    permissionRequest?.deny()
                    return@Runnable
                }
            }
            if (webViewActivity.currentPage == null || webViewActivity.dialogsState.permissionDialog != null || webViewActivity.isShowingStartPage()) {
                // the dialog can't show now: the page gets a "no" instead of waiting for ever
                denyRequest(permissionRequest, callback, permissionOrigin)
                return@Runnable
            }
            webViewActivity.closePermissionDialog()
            webViewActivity.pageState.permissionRequest = permissionRequest
            webViewActivity.pageState.permissionOrigin = permissionOrigin
            webViewActivity.pageState.dialogGeoCallback = callback
            webViewActivity.permissionState.permissionPageUrl = webViewActivity.currentPage?.url
            webViewActivity.runInBackground(ShowPermissionDialog(webViewActivity, permissionPageTitle = webViewActivity.currentPage?.title))
        }
    }

    /**
     * Site permissions for the current page: reads the saved allow/block bits wa.of the host (DbBookPms; 2 camera,
     * 4 microphone, 16 MIDI, 8 location), works out which requests still need asking (wa.im..om) and continues wa.on
     * the UI thread in PermissionRequestStep with the allowed bits, the web request and the geolocation callback.
     */
    override fun run() {
        val activity = this.activity
        val context = activity.appContext
        // the site that asked (in a split it may be the other half, or a frame), not the focused page
        val askedBy = request?.origin?.toString() ?: origin
        val url = ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl(askedBy, true)?.takeIf { it.isNotEmpty() } ?: activity.pageState.pageHost
        var allow = 0
        var block = 0
        if (context != null && !url.isNullOrEmpty()) {
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookPms.get(context).writableDatabase,
                    "DbBookPms_table",
                    arrayOf<String?>("_allow", "_block"),
                    "_path=?",
                    arrayOf<String?>(url),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    allow = cursor.getInt(cursor.getColumnIndexOrThrow("_allow"))
                    block = cursor.getInt(cursor.getColumnIndexOrThrow("_block"))
                }
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityDialogsHandlers.run", e)
            }
            cursor?.close()
        }
        activity.permissionState.permissionAllow = allow
        activity.pageState.permissionBlock = block
        val allowCamera = (allow and 2) == 2
        val allowMic = (allow and 4) == 4
        val allowMidi = (allow and 16) == 16
        val allowLocation = (allow and 8) == 8
        // Site settings: a permission switched off for all sites counts as blocked unless this site was allowed it
        // (not saved: the site's own row keeps only its own decisions)
        val effBlock = block or (ch.opumlabs.opumbrowser.pref.store.BrowserSettings.sitePermBlock.value and allow.inv())
        val blockCamera = (effBlock and 2) == 2
        val blockMic = (effBlock and 4) == 4
        val blockMidi = (effBlock and 16) == 16
        val blockLocation = (effBlock and 8) == 8
        activity.permissionState.blockedKinds = effBlock
        activity.permissionState.askingHost = url
        val savedCamera = allowCamera || blockCamera
        val savedMic = allowMic || blockMic
        val savedMidi = allowMidi || blockMidi
        val savedLocation = allowLocation || blockLocation
        activity.permissionState.grantCamera = activity.permissionState.requestsCamera && !blockCamera && lacksPermission(activity.appContext, AppPermission.CAMERA)
        activity.permissionState.grantMic = activity.permissionState.requestsMic && !blockMic && lacksPermission(activity.appContext, AppPermission.MICROPHONE)
        activity.permissionState.grantLocation = activity.permissionState.requestsLocation && !blockLocation && lacksPermission(activity.appContext, AppPermission.LOCATION)
        activity.permissionState.offerCamera = activity.permissionState.grantCamera || (activity.permissionState.requestsCamera && !savedCamera)
        activity.permissionState.offerMic = activity.permissionState.grantMic || (activity.permissionState.requestsMic && !savedMic)
        activity.permissionState.offerMidi = activity.permissionState.requestsProtectedMedia && !savedMidi
        activity.permissionState.offerLocation = activity.permissionState.grantLocation || (activity.permissionState.requestsLocation && !savedLocation)
        if (activity.currentPage == null || activity.pageState.webBody == null) {
            denyRequest(request, geoCallback, origin)
            return
        }
        activity.pageState.webBody?.post(
            permissionRequestStep(allowCamera,
                allowMic,
                request,
                allowMidi,
                geoCallback,
                origin,
                allowLocation
            )
        )
    }
}

class ShowPermissionDialog(val wa: WebViewActivity, val permissionPageTitle: String? = null) : Runnable {

    private fun showPermission() {
        val webViewActivity = wa
        val permissionPageTitle = this.permissionPageTitle
        val permissionPageUrl = webViewActivity.permissionState.permissionPageUrl
        val showPermissionDialogText = webViewActivity.permissionState.showPermissionDialogText
        webViewActivity.permissionState.permissionPageUrl = null
        webViewActivity.permissionState.showPermissionDialogText = null
        if (webViewActivity.dialogsState.permissionDialog != null) {
            return
        }
        // what the site asks for (the requests still to be answered; all requested ones if none is open)
        val ds = webViewActivity.dialogsState
        var kinds = (if (webViewActivity.permissionState.offerCamera) DialogPermission.CAMERA else 0) or (if (webViewActivity.permissionState.offerMic) DialogPermission.MIC else 0) or
            (if (webViewActivity.permissionState.offerMidi) DialogPermission.PROTECTED else 0) or (if (webViewActivity.permissionState.offerLocation) DialogPermission.LOCATION else 0)
        if (kinds == 0) {
            kinds = (if (webViewActivity.permissionState.requestsCamera) DialogPermission.CAMERA else 0) or
                (if (webViewActivity.permissionState.requestsMic) DialogPermission.MIC else 0) or
                (if (webViewActivity.permissionState.requestsProtectedMedia) DialogPermission.PROTECTED else 0) or
                (if (webViewActivity.permissionState.requestsLocation) DialogPermission.LOCATION else 0)
        }
        // the host the answer is saved for (the asking site), so the dialog names that site
        val host = webViewActivity.permissionState.askingHost ?: webViewActivity.pageState.pageHost ?: ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl(permissionPageUrl, true)
        val dialogPermission = DialogPermission(
            webViewActivity,
            host,
            kinds,
            desktopModeListener(webViewActivity),
            onOnce = { webViewActivity.pageState.permissionOnce = true },
            onSiteSettings = { ch.opumlabs.opumbrowser.ui.settings.SiteSettingsActivity.open(webViewActivity, host) },
        )
        webViewActivity.dialogsState.permissionDialog = dialogPermission
        dialogPermission.setOnDismissListener(permissionRequestDismissed(webViewActivity))
    }

    override fun run() {
        var message: String?
        val webViewActivity = wa
        var permissionPageUrl = webViewActivity.permissionState.permissionPageUrl
        val decodedUrl = urlDecode(permissionPageUrl)
        if (!decodedUrl.isNullOrEmpty()) {
            permissionPageUrl = decodedUrl
        }
        val wantsCamera = webViewActivity.permissionState.requestsCamera
        val wantsMic = webViewActivity.permissionState.requestsMic
        if (wantsCamera) {
            val camera = AppR.string.camera
            if (wantsMic) {
                message =
                    webViewActivity.getString(camera) + " ]  [ " + webViewActivity.getString(AppR.string.audio)
            } else {
                message = webViewActivity.getString(camera)
            }
        } else if (wantsMic) {
            message = webViewActivity.getString(AppR.string.audio)
        } else if (webViewActivity.permissionState.requestsProtectedMedia) {
            message = webViewActivity.getString(AppR.string.media)
        } else {
            message =
                if (webViewActivity.permissionState.requestsLocation) webViewActivity.getString(AppR.string.location) else null
        }
        if (!message.isNullOrEmpty()) {
            message = "[ $message ]"
        }
        webViewActivity.permissionState.permissionPageUrl = permissionPageUrl
        webViewActivity.permissionState.showPermissionDialogText = message
        val handler = webViewActivity.mainHandler ?: return
        handler.post { showPermission() }
    }
}

internal fun showPassInfoDialog(wa: WebViewActivity, savePassHost: String? = null, savePassUser: String? = null, savePassWord: String? = null, savePassUrl: String? = null): Runnable {
    fun showPassInfo() {
        val webViewActivity = wa
        val infoPassHost = webViewActivity.securityState.infoPassHost
        val infoPassUser = webViewActivity.securityState.infoPassUser
        val infoPassWord = webViewActivity.securityState.infoPassWord
        val infoPassUrl = webViewActivity.securityState.infoPassUrl
        webViewActivity.securityState.infoPassHost = null
        webViewActivity.securityState.infoPassUser = null
        webViewActivity.securityState.infoPassWord = null
        webViewActivity.securityState.infoPassUrl = null
        if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
            return
        }
        webViewActivity.dialogsState.passInfoDialog?.let { dialogPassInfo ->
            dialogPassInfo.dismiss()
            webViewActivity.dialogsState.passInfoDialog = null
        }
        if (infoPassHost.isNullOrEmpty() || infoPassUser.isNullOrEmpty() || infoPassWord.isNullOrEmpty()) {
            return
        }
        val passInfoDialog = DialogPassInfo(
            webViewActivity,
            0L,
            infoPassHost,
            infoPassUser,
            infoPassWord,
            infoPassUrl,
            BrowserPassInfoListener(webViewActivity)
        )
        passInfoDialog.updating = webViewActivity.securityState.infoPassUpdate
        webViewActivity.dialogsState.passInfoDialog = passInfoDialog
        passInfoDialog.setOnDismissListener(passInfoDialogDismissed(webViewActivity))
    }
    return object : Runnable {
        override fun run() {
            val webViewActivity = wa
            var cursor: Cursor? = null
            if (savePassHost.isNullOrEmpty() || savePassUser.isNullOrEmpty() || savePassWord.isNullOrEmpty() || savePassHost == webViewActivity.securityState.passInfoListenerText) {
                return
            }
            // the user chose "Never for this site"
            if (ch.opumlabs.opumbrowser.dialog.PassNever.contains(savePassHost)) return
            var otherPassword = false
            val context = webViewActivity.appContext
            val dbBookPass = DbBookPass.cached
            var found = false
            if (context != null && !savePassHost.isNullOrEmpty() && !savePassUser.isNullOrEmpty() && !savePassWord.isNullOrEmpty()
            ) {
                try {
                    cursor = DbUtil.query(
                        DbBookPass.get(context).writableDatabase,
                        "DbBookPass_table",
                        null,
                        "_secret=? AND _path=? AND _user_val=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), savePassHost, savePassUser),
                        null
                    )
                    // the same login with the same password is saved already (passwords are sealed: compare them opened)
                    if (cursor != null && cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex("_pass_val")
                        do {
                            if (ch.opumlabs.opumbrowser.db.book.PassCrypt.open(cursor.getString(col)) == savePassWord) { found = true; break }
                            otherPassword = true
                        } while (cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityDialogsHandlers.run", e)
                }
                cursor?.close()
            }
            if (found) {
                return
            }
            webViewActivity.securityState.infoPassHost = savePassHost
            webViewActivity.securityState.infoPassUser = savePassUser
            webViewActivity.securityState.infoPassWord = savePassWord
            webViewActivity.securityState.infoPassUrl = savePassUrl
            webViewActivity.securityState.infoPassUpdate = otherPassword
            if (webViewActivity.currentPage == null) return
            val webBody = webViewActivity.pageState.webBody ?: return
            webBody.post { showPassInfo() }
        }
    }
}

class BrowserPassInfoListener(val wa: WebViewActivity) : PassInfoListener {
    override fun onSaved(name: String?, password: String?) {
        val saveSuccess = AppR.string.save_success
        val webViewActivity = wa
        showToast(webViewActivity, saveSuccess)
        val dialogPassInfo = webViewActivity.dialogsState.passInfoDialog ?: return
        dialogPassInfo.dismiss()
        webViewActivity.dialogsState.passInfoDialog = null
    }

    override fun onDelete(name: String?) {
        wa.securityState.passInfoListenerText = name
    }

    override val icon: Bitmap?
        get() {
        val currentPage = wa.currentPage ?: return null
        return currentPage.favicon
    }
}

internal fun passInfoDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.passInfoDialog?.let { dialogPassInfo ->
            dialogPassInfo.dismiss()
            webViewActivity.dialogsState.passInfoDialog = null
        }
    }
}

internal fun lockButtonTask(webViewActivity: WebViewActivity): Runnable {
    fun lockButtonListener(): FltViewListener {
        return object : FltViewListener {
            override fun onTap(view: View?, button: Int) {
                var stars: String?
                if (webViewActivity.dialogsState.lockMenu == null) {
                    webViewActivity.closeLockMenu()
                    val siteLockList = webViewActivity.securityState.siteLockList
                    if (siteLockList.isNullOrEmpty()) {
                        showToast(webViewActivity, AppR.string.empty)
                        return
                    }
                    val items: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                    val size = siteLockList.size
                    var itemIndex = 0
                    for (index in 0..<size) {
                        val childItem = siteLockList[index]
                        if (childItem != null && childItem.subText != null) {
                            val itemId = itemIndex + 1
                            items.add(
                                PopMenuItem(
                                    itemIndex,
                                    if (AppState.darkUi) AppR.drawable.outline_account_circle_dark_24 else AppR.drawable.outline_account_circle_black_24,
                                    childItem.url
                                )
                            )
                            itemIndex += 2
                            val iconRes =
                                if (AppState.darkUi) AppR.drawable.outline_vpn_key_dark_24 else AppR.drawable.outline_vpn_key_black_24
                            val subText: String = childItem.subText ?: return
                            val length = subText.length
                            if (length < 2) {
                                stars = "*"
                            } else if (length == 2) {
                                stars = "**"
                            } else if (length == 3) {
                                stars = "***"
                            } else if (length == 4) {
                                stars = "****"
                            } else if (length == 5) {
                                stars = "*****"
                            } else if (length == 6) {
                                stars = "******"
                            } else if (length == 7) {
                                stars = "*******"
                            } else if (length == 8) {
                                stars = "********"
                            } else if (length == 9) {
                                stars = "*********"
                            } else if (length == 10) {
                                stars = "**********"
                            } else if (length == 11) {
                                stars = "***********"
                            } else if (length == 12) {
                                stars = "************"
                            } else if (length == 13) {
                                stars = "*************"
                            } else if (length == 14) {
                                stars = "**************"
                            } else if (length == 15) {
                                stars = "***************"
                            } else if (length == 16) {
                                stars = "****************"
                            } else if (length == 17) {
                                stars = "*****************"
                            } else if (length == 18) {
                                stars = "******************"
                            } else {
                                stars =
                                    if (length == 19) "*******************" else "********************"
                            }
                            items.add(PopMenuItem(itemId, iconRes, stars))
                        }
                    }
                    val lockMenu = MyPopupMenu(
                        webViewActivity,
                        webViewActivity.pageState.webBody,
                        view,
                        items,
                        AppState.darkUi,
                        webViewActivity.pageButtons.listFloatPopup()
                    )
                    webViewActivity.dialogsState.lockMenu = lockMenu
                    webViewActivity.popupMenu = lockMenu
                    val webCoord = webViewActivity.webCoord ?: return
                    webCoord.post { lockMenuClosed(webViewActivity) }
                }
            }

            override fun onGone() {
                webViewActivity.hideMoveHint()
            }

            override fun onLongPress(view: View?) {
                webViewActivity.showMoveHint(view)
            }
        }
    }
    return Runnable {
        if (webViewActivity.floatingState.lockButton != null || webViewActivity.pageState.webBody == null) {
            return@Runnable
        }
        try {
            val siteLockList = webViewActivity.securityState.siteLockList
            if (siteLockList.isNullOrEmpty()) {
                return@Runnable
            }
            val webFltView = WebFltView(webViewActivity, 2)
            webViewActivity.floatingState.lockButton = webFltView
            webFltView.refreshColors()
            webViewActivity.floatingState.lockButton?.applyHideBlocked(true)
            webViewActivity.floatingState.lockButton?.setFltListener(lockButtonListener())
            val webBody = webViewActivity.pageState.webBody
            val lockButton = webViewActivity.floatingState.lockButton
            val width = MainApp.dp48
            webViewActivity.floatingState.overlays?.addView(lockButton, width, width)
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.onLongPress", e)
        }
    }
}

internal fun switchSecretModeTask(webViewActivity: WebViewActivity): Runnable {
    fun switchSecretMode() {
        if (webViewActivity.webCoord != null) {
            webViewActivity.videoFrame?.let { webVideoFrame ->
                webVideoFrame.onPipEnded()
                webViewActivity.pageVideo.exitVideoFrame()
            }
            webViewActivity.hidePageOverlays(true)
            webViewActivity.hideKeyboard()
            webViewActivity.closeSnackbar(false)
            webViewActivity.pageFind.exit(false)
            if (!SyncSettings.secretMode.value && !SecretSettings.keepTab.value) {
                webViewActivity.restartBrowser()
                return
            }
            val page: WebNestView? = webViewActivity.currentPage
            if (webViewActivity.isExiting || page == null || page.blank.blankPending) {
                webViewActivity.restartBrowser()
                return
            }
            val tab = webViewActivity.tabItemAt(webViewActivity.currentTabIndex)
            if (tab == null) {
                webViewActivity.restartBrowser()
                return
            }
            val handler = webViewActivity.mainHandler ?: return
            handler.postDelayed({ restartBrowserTask(webViewActivity) }, 1000L)
            webViewActivity.currentPage?.save?.saveTabState(
                webViewActivity.tabsState.currentFrame,
                tab.uid,
                tab.tabUrl,
                restartBundleListener(webViewActivity)
            )
        }
    }
    return Runnable {
        val prefSync = PrefSync.get(webViewActivity.appContext, false)
        val normalIndex = PrefSync.normalIndex
        val newNormalIndex = SyncSettings.normalIndex.value
        if (normalIndex != newNormalIndex) {
            PrefSync.normalIndex = newNormalIndex
            prefSync.putInt(newNormalIndex, "mNormalIndex")
        }
        val savedIndex = PrefSync.savedIndex
        val currentSecretIndex = PrefSync.currentSecretIndex
        if (savedIndex != currentSecretIndex) {
            PrefSync.savedIndex = currentSecretIndex
            prefSync.putInt(currentSecretIndex, "mSecretIndex")
        }
        prefSync.putBool("mSecretMode", SyncSettings.secretMode.value)
        if (!SyncSettings.secretMode.value && !SecretSettings.keepTab.value) {
            DbBookTab.clearSecret(webViewActivity.appContext, true)
            if (PrefSync.currentSecretIndex != 0) {
                PrefSync.currentSecretIndex = 0
                val savedNormalIndex = PrefSync.normalIndex
                val normalIndex = SyncSettings.normalIndex.value
                if (savedNormalIndex != normalIndex) {
                    PrefSync.normalIndex = normalIndex
                    prefSync.putInt(normalIndex, "mNormalIndex")
                }
                val savedIndex = PrefSync.savedIndex
                val currentSecretIndex = PrefSync.currentSecretIndex
                if (savedIndex != currentSecretIndex) {
                    PrefSync.savedIndex = currentSecretIndex
                    prefSync.putInt(currentSecretIndex, "mSecretIndex")
                }
            }
        }
        prefSync.save()
        if (isLockEnabled() && !SecretSettings.lockSkip.value) {
            SecretSettings.editLocal { set(SecretSettings.lockSkip, true) }
            putBoolNow(9, webViewActivity.appContext, "mLockSkip", true)
        }
        if (TtsSettings.appKeypad.value && !TtsSettings.skipKeypad.value) {
            TtsSettings.editLocal { set(TtsSettings.skipKeypad, true) }
            putBoolNow(12, webViewActivity.appContext, "mSkipKeypad", true)
        }
        val mainApp = MainApp.from(webViewActivity.applicationContext)
        val mainDownSvc: MainDownSvc? = if (mainApp != null && mainApp.downBinding) mainApp.downService else null
        if (mainApp != null && mainApp.downBinding && mainDownSvc != null) {
            mainDownSvc.stopAll(false, false)
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { switchSecretMode() }
    }
}

internal fun certDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.certDialog?.let { dialogWebCerti ->
            dialogWebCerti.dismiss()
            webViewActivity.dialogsState.certDialog = null
        }
    }
}

internal fun pauseSecureFlag(webViewActivity: WebViewActivity) {
    webViewActivity.finishActionMode()
    if (!webViewActivity.isPaused || webViewActivity.isClosing) {
        return
    }
    webViewActivity.updateSecureFlag(true)
}

internal fun permissionRequestDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        // closed without a button (Back, a tap beside it): the buttons clear the request first, so one still here
        // was never answered and the page would wait for ever
        answerPermissionNo(webViewActivity.pageState.permissionRequest, webViewActivity.pageState.dialogGeoCallback, webViewActivity.pageState.permissionOrigin)
        webViewActivity.closePermissionDialog()
        webViewActivity.pageState.permissionRequest = null
        webViewActivity.pageState.permissionOrigin = null
        webViewActivity.pageState.dialogGeoCallback = null
    }
}

internal fun savePermissionTask(webViewActivity: WebViewActivity): Runnable {
    return object : Runnable {
        override fun run() {
            var args: Array<String?>? = null
            var writableDatabase: SQLiteDatabase? = null
            val permissionHost = webViewActivity.pageState.permissionHost
            val sitePermissionAllow = webViewActivity.pageState.sitePermissionAllow
            val permissionKind = webViewActivity.pageState.saveBlockMask
            webViewActivity.pageState.permissionHost = null
            // "Allow this time" in DialogPermission: nothing is remembered for the site
            if (webViewActivity.pageState.permissionOnce) {
                webViewActivity.pageState.permissionOnce = false
                return
            }
            val context = webViewActivity.appContext
            val dbBookPms = DbBookPms.cached
            val hostSaved = if (context == null || permissionHost.isNullOrEmpty()) 0 else DbUtil.existsWhere(
                    (DbBookPms.get(context).writableDatabase.also { writableDatabase = it }),
                    "DbBookPms_table",
                    null,
                    "_path=?",
                    (arrayOf<String?>(permissionHost).also { args = it })
                )
            if (context == null || permissionHost.isNullOrEmpty() || hostSaved == 0) {
                return
            }
            val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", permissionHost) }
            contentValues.put("_time", System.currentTimeMillis())
            contentValues.put("_allow", sitePermissionAllow)
            contentValues.put("_block", permissionKind)
            if (hostSaved == 1) {
                updateWhere(writableDatabase, "DbBookPms_table", contentValues, "_path=?", args)
            } else {
                insert(writableDatabase, "DbBookPms_table", contentValues)
            }
        }
    }
}

internal fun checkSiteLock(webViewActivity: WebViewActivity) {
    webViewActivity.checkSiteLock(true)
}

internal fun checkSiteLockLater(webViewActivity: WebViewActivity) {
    webViewActivity.checkSiteLock(false)
}

fun WebViewActivity.siteFixModeFor(pageHost: String?): Int {
    if (barsState.siteFixMode == 0 || onStartPage || pageHost.isNullOrEmpty()) {
        return 0
    }
    if (barsState.siteFixMode == 1) {
        if (pageHost.endsWith("reddit.com")) {
            return barsState.siteFixMode
        }
        return 0
    }
    if (pageHost.endsWith("github.com")) {
        return barsState.siteFixMode
    }
    return 0
}

/**
 * The block page's "Always allow this site": the site goes on the Web Filter's allowed sites (the same list as
 * Settings > Web Filter > Ads > allowed sites), then the page loads.
 */
fun WebViewActivity.allowBlockedSite() {
    val url = pageState.pageUrl ?: return
    val host = UrlUtil.hostOfUrl(url, false)
    if (host.isNullOrEmpty()) return
    val context = appContext ?: return
    runInBackground(Runnable {
        try {
            val list = ch.opumlabs.opumbrowser.data.book.DataBookAds.instance(context)
            if (!list.hasSiteOf(url, host)) {
                list.addSite(host)
                list.putItem(ch.opumlabs.opumbrowser.db.book.DbBookAds.addPath(context, host))
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivitySecurityHandlers.allowBlockedSite", e)
        }
        webCoord?.post { reloadPage() }
    })
}

fun WebViewActivity.switchSecretMode(secret: kotlin.Boolean) {
    if (dialogsState.secretModeSwitching) {
        return
    }
    dialogsState.secretModeSwitching = true
    pageState.browserRestartRequested = false
    SyncSettings.editLocal { set(SyncSettings.secretMode, (secret) == true) }
    runInBackground(switchSecretModeTask(this))
}

/** Says "no" to a page's camera, microphone or location request that is dropped without an answer. */
internal fun answerPermissionNo(permissionRequest: PermissionRequest?, callback: GeolocationPermissions.Callback?, origin: String?) {
    try {
        permissionRequest?.deny()
    } catch (e: IllegalStateException) {
        // answered already
        AppLog.skipped("answerPermissionNo", e)
    }
    if (callback != null && !origin.isNullOrEmpty()) callback.invoke(origin, false, false)
}

/** The system permission prompt was refused: the waiting page request gets its "no". */
fun WebViewActivity.denyPermissionRequest() {
    if (permissionState.promptGeoCallback != null) {
        permissionState.rememberGeoOnce(permissionState.geoOrigin, false, android.os.SystemClock.elapsedRealtime())
    }
    answerPermissionNo(permissionState.permissionRequest2, permissionState.promptGeoCallback, permissionState.geoOrigin)
}

fun WebViewActivity.clearPermissionRequest() {
    permissionState.permissionRequest2 = null
    permissionState.geoOrigin = null
    permissionState.promptGeoCallback = null
    pageState.pendingPermissionAllow = 0
    permissionState.promptBlockMask = 0
}

fun WebViewActivity.updateSecureFlag(secure: kotlin.Boolean) {
    var secure = secure
    val shotType = SecretSettings.shotType.value
    var secureOn = false
    if (shotType == 0 || (SecretSettings.shotSecret.value && !SyncSettings.secretMode.value)) {
        secure = secureOn
    } else {
        secureOn = true
        if (shotType == 1) {
            secure = secureOn
        }
    }
    if (secureFlagOn == secure) {
        return
    }
    secureFlagOn = (secure) == true
    getWindow().clearFlags(8192)
}

fun WebViewActivity.requestSitePermission(permission: Int): kotlin.Boolean {
    if (permission == 1) {
        ActivityCompat.requestPermissions(
            this,
            arrayOf<String?>("android.permission.CAMERA", "android.permission.RECORD_AUDIO"),
            21
        )
        return true
    }
    if (permission == 2) {
        ActivityCompat.requestPermissions(this, arrayOf<String?>("android.permission.CAMERA"), 22)
        return true
    }
    if (permission == 3) {
        ActivityCompat.requestPermissions(this, arrayOf<String?>("android.permission.RECORD_AUDIO"), 23)
        return true
    }
    if (permission != 4) {
        return false
    }
    // both together: some Android 12 versions ignore a request for the precise location alone
    ActivityCompat.requestPermissions(
        this,
        arrayOf<String?>("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"),
        24
    )
    return true
}
