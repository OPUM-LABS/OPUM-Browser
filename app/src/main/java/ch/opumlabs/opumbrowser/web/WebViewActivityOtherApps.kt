package ch.opumlabs.opumbrowser.web

import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogOpenType
import ch.opumlabs.opumbrowser.main.AppIntents.openInExternalApp
import ch.opumlabs.opumbrowser.main.AppIntents.openWithApp
import ch.opumlabs.opumbrowser.main.FileNames.shareText
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.Exception

/* Opening files and links in other apps: the open-with sheet, intent addresses and the snackbars about apps the page wants to open. */

internal fun invalidPathToast(webViewActivity: WebViewActivity) {
    showToast(webViewActivity, AppR.string.invalid_path)
}

internal fun openIntentUrlTask(wa: WebViewActivity, path: String? = null, name: String? = null): Runnable {
    return Runnable {
        val webViewActivity = wa
        shareText(webViewActivity, path, name)
    }
}

internal fun openTypeDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.openTypeDialog?.let { dialogOpenType ->
            dialogOpenType.dismiss()
            webViewActivity.dialogsState.openTypeDialog = null
        }
    }
}

internal fun showAppBlockedSnackbarListener(webViewActivity: WebViewActivity): SnackbarListener {
    return object : SnackbarListener {
        override fun onSecond() {
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val appBlockSnackbar = webViewActivity.barsState.appBlockSnackbar
            if (appBlockSnackbar == null) return
            val snackItem = appBlockSnackbar.snackItem ?: return
            val handler = webViewActivity.mainHandler ?: return
            handler.post { openInOtherAppPost(webViewActivity, showAppBlockedSnackbarListenerText = snackItem.siteUrl) }
        }

        override fun onDismiss() {
            webViewActivity.barsState.appBlockSnackbar = null
        }
    }
}

internal fun appBlockedSnackbarTask(webViewActivity: WebViewActivity): SnackbarListener {
    return object : SnackbarListener {
        override fun onSecond() {
            val appBlockSnackbar = webViewActivity.barsState.appBlockSnackbar
            if (appBlockSnackbar == null) return
            val snackItem = appBlockSnackbar.snackItem ?: return
            val handler = webViewActivity.mainHandler ?: return
            handler.post { openInOtherAppPost(webViewActivity, showAppBlockedSnackbarListenerText = snackItem.siteUrl) }
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val appBlockSnackbar = webViewActivity.barsState.appBlockSnackbar
            if (appBlockSnackbar == null) return
            val snackItem = appBlockSnackbar.snackItem ?: return
            webViewActivity.addTabInGroup(null, snackItem.url, true, null)
        }

        override fun onDismiss() {
            webViewActivity.barsState.appBlockSnackbar = null
        }
    }
}

internal fun openInOtherAppTask(webViewActivity: WebViewActivity): Runnable {
    fun noAppToast() {
        showToast(webViewActivity, AppR.string.apps_none)
    }
    return Runnable {
        val openInOtherAppPostText = webViewActivity.dialogsState.openInOtherAppPostText
        webViewActivity.dialogsState.openInOtherAppPostText = null
        val openedExternal = openInExternalApp(webViewActivity, openInOtherAppPostText)
        if (openedExternal) return@Runnable
        val handler = webViewActivity.mainHandler ?: return@Runnable
        handler.post { noAppToast() }
    }
}

internal fun showIntentSnackbarListener(webViewActivity: WebViewActivity): SnackbarListener {
    return object : SnackbarListener {
        override fun onSecond() {
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val appBlockSnackbar = webViewActivity.barsState.appBlockSnackbar
            if (appBlockSnackbar == null) return
            val snackItem = appBlockSnackbar.snackItem ?: return
            try {
                webViewActivity.startExternalActivity(snackItem.intent)
            } catch (_: ActivityNotFoundException) {
                showToast(webViewActivity, AppR.string.apps_none)
            } catch (_: Exception) {
                showToast(webViewActivity, AppR.string.not_supported)
            }
        }

        override fun onDismiss() {
            webViewActivity.barsState.appBlockSnackbar = null
        }
    }
}

class ShowOpenTypeDialog(val wa: WebViewActivity, val openTypeId: Long = 0, val openKind: Int = 0, val withoutFile: Boolean = false, val path: String? = null, val mime: String? = null) : Runnable {

    private fun clearSnackbarListener(): SnackbarListener {
        return object : SnackbarListener {
            override fun onSecond() {
            }

            override fun onDismissed() {
            }

            override fun onFirst() {
            }

            override fun onDismiss() {
                wa.dialogsState.snackbar = null
            }
        }
    }

    internal inner class InvalidUrlSnackbar : SnackbarListener {
        override fun onSecond() {
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
        }

        override fun onDismiss() {
            wa.dialogsState.snackbar = null
        }
    }

    internal inner class LiveFailSnackbar : SnackbarListener {

        private fun retryOpenType() {
            val webViewActivity = wa
            val openTypeId = webViewActivity.dialogsState.openTypeId
            val mainApp = MainApp.from(webViewActivity.appContext)
            mainApp?.sendDownAction(openTypeId)
        }

        override fun onSecond() {
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val webViewActivity = wa
            if (webViewActivity.dialogsState.openTypeId == -1L) {
                return
            }
            webViewActivity.runInBackground(Runnable { retryOpenType() })
        }

        override fun onDismiss() {
            wa.dialogsState.snackbar = null
        }
    }

    internal inner class OpenWithSnackbar : SnackbarListener {
        override fun onSecond() {
            val webViewActivity = wa
            val openTypeUrl = webViewActivity.dialogsState.openTypeUrl
            val showOpenTypeDialogText = webViewActivity.dialogsState.showOpenTypeDialogText
            webViewActivity.dialogsState.openTypeUrl = null
            webViewActivity.dialogsState.showOpenTypeDialogText = null
            if (openWithApp(webViewActivity, openTypeUrl, showOpenTypeDialogText, false, false)) {
                webViewActivity.miscState.leavingByIntent = true
                return
            }
            if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
                return
            }
            webViewActivity.dialogsState.openTypeDialog?.let { dialogOpenType ->
                dialogOpenType.dismiss()
                webViewActivity.dialogsState.openTypeDialog = null
            }
            var theme = AppR.style.DialogExpandTheme
            if (webViewActivity.isLandscapeScreen()) {
                theme = 0
            }
            val openTypeDialog = DialogOpenType(webViewActivity, theme, openTypeUrl, false)
            webViewActivity.dialogsState.openTypeDialog = openTypeDialog
            openTypeDialog.setOnDismissListener(openTypeDialogDismissed(webViewActivity))
        }

        override fun onDismissed() {
        }

        override fun onFirst() {
            val webViewActivity = wa
            val openTypeId = webViewActivity.dialogsState.openTypeId
            val openTypeUrl = webViewActivity.dialogsState.openTypeUrl
            webViewActivity.dialogsState.openTypeUrl = null
            val context = webViewActivity.appContext ?: return
            val intent = Intent(context, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
            if (openTypeId > 0) {
                intent.putExtra("EXTRA_ID", openTypeId)
            } else {
                intent.putExtra("EXTRA_PATH", openTypeUrl)
            }
            webViewActivity.launchExternalForResult(intent, RequestCode.DOWNLOAD_LIST)
        }

        override fun onDismiss() {
            val webViewActivity = wa
            webViewActivity.dialogsState.snackbar = null
            webViewActivity.dialogsState.openTypeUrl = null
            webViewActivity.dialogsState.showOpenTypeDialogText = null
        }
    }

    override fun run() {
        val webViewActivity = wa
        val openTypeId = this@ShowOpenTypeDialog.openTypeId
        val openKind = this@ShowOpenTypeDialog.openKind
        val path = this@ShowOpenTypeDialog.path
        val mime = this@ShowOpenTypeDialog.mime
        val withoutFile = this@ShowOpenTypeDialog.withoutFile
        if (webViewActivity.webCoord != null) {
            webViewActivity.pageButtons.updateUpButton(false)
            webViewActivity.closeAllSnackbars()
            val toastBar = MySnackbar(webViewActivity)
            webViewActivity.dialogsState.snackbar = toastBar
            toastBar.setAppBarView(webViewActivity.barsState.barScroll)
            if (path.isNullOrEmpty()) {
                val saveFail = if (withoutFile) AppR.string.save_fail else AppR.string.server_error
                if (webViewActivity.videoFrame != null) {
                    AppState.setOverlayDark(true)
                }
                webViewActivity.dialogsState.snackbar?.showSingle(
                    webViewActivity.webCoord,
                    saveFail,
                    clearSnackbarListener()
                )
                if (webViewActivity.videoFrame != null) {
                    setOverlayDark(webViewActivity, false)
                    return
                }
                return
            }
            if (openKind == 5) {
                webViewActivity.currentPage?.addFailedImage(path)
                if (webViewActivity.videoFrame != null) {
                    AppState.setOverlayDark(true)
                }
                webViewActivity.dialogsState.snackbar?.showSingle(
                    webViewActivity.webCoord,
                    AppR.string.invalid_url,
                    InvalidUrlSnackbar()
                )
                if (webViewActivity.videoFrame != null) {
                    setOverlayDark(webViewActivity, false)
                    return
                }
                return
            }
            if (openKind == 4) {
                webViewActivity.currentPage?.addFailedImage(path)
                val saveSuccess = if ("live" == path) AppR.string.live_fail else AppR.string.server_error
                if (webViewActivity.videoFrame != null) {
                    AppState.setOverlayDark(true)
                }
                webViewActivity.dialogsState.openTypeId = openTypeId
                webViewActivity.dialogsState.snackbar?.showWithButton(
                    webViewActivity.webCoord,
                    saveSuccess,
                    5,
                    LiveFailSnackbar()
                )
                if (webViewActivity.videoFrame != null) {
                    setOverlayDark(webViewActivity, false)
                    return
                }
                return
            }
            val moveHintX = if (withoutFile) AppR.string.save_success else AppR.string.down_complete
            if (webViewActivity.videoFrame != null) {
                AppState.setOverlayDark(true)
            }
            webViewActivity.dialogsState.openTypeId = openTypeId
            webViewActivity.dialogsState.openTypeUrl = path
            webViewActivity.dialogsState.showOpenTypeDialogText = mime
            val snackbar = webViewActivity.dialogsState.snackbar
            val webCoord = webViewActivity.webCoord
            val downloadDoneSnackbar: OpenWithSnackbar = OpenWithSnackbar()
            if (snackbar != null) {
                snackbar.snackType = 0
                snackbar.show(webCoord, moveHintX, 2, 1, downloadDoneSnackbar)
            }
            if (webViewActivity.videoFrame != null) {
                setOverlayDark(webViewActivity, false)
            }
        }
    }
}
