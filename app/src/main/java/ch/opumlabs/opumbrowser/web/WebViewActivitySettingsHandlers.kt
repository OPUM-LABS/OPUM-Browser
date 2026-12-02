package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.clearAll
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
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearAll
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.trimOld
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.clearAll
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfBtnListener
import ch.opumlabs.opumbrowser.dialog.DialogConfirm.DialogConfListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock
import ch.opumlabs.opumbrowser.dialog.DialogSetAdblock.DialogAdsListener
import ch.opumlabs.opumbrowser.dialog.DialogSetDark.SetDarkListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.dialog.DialogSetTmem
import ch.opumlabs.opumbrowser.dialog.DialogUpdateScript
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.main.AppIntents.openPlayStore
import ch.opumlabs.opumbrowser.main.AppIntents.restartActivity
import ch.opumlabs.opumbrowser.main.AppIntents.restartTask
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames.backupDirPath2
import ch.opumlabs.opumbrowser.main.ImageUtil.backupBitmap
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainFilterSvc
import ch.opumlabs.opumbrowser.main.MainScriptSvc
import ch.opumlabs.opumbrowser.main.MainUtil.cancelToast
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.evalPageJs
import ch.opumlabs.opumbrowser.main.ScreenUtil.applyBarAppearance
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.WebData.applyNightMode
import ch.opumlabs.opumbrowser.main.WebData.chromeVersion
import ch.opumlabs.opumbrowser.main.WebData.flushCookies
import ch.opumlabs.opumbrowser.main.WebData.freeMemory
import ch.opumlabs.opumbrowser.main.WebData.lockAppData
import ch.opumlabs.opumbrowser.main.WebData.setUserAgent
import ch.opumlabs.opumbrowser.main.stopAll
import ch.opumlabs.opumbrowser.pref.PrefPdf
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.saveIndexes
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.view.MyWebCoord.MyCaptureListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.newTabUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.PrevBackListener
import ch.opumlabs.opumbrowser.web.WebViewActivity.TabAddListener
import java.io.File
import java.lang.Exception

class ShowSetTmemDialog(val wa: WebViewActivity) : DialogSeekListener {

    internal inner class NewTabAdded : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.onTabAdded(isAdded)
        }
    }

    internal inner class PlainTabAdded : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.onTabAdded(isAdded)
        }
    }

    internal inner class OpenedTabAdded : WebViewActivity.TabAddListener {
        override fun onTabAdded(isAdded: Boolean) {
            val webViewActivity = wa
            webViewActivity.pageTabs.onTabAdded(isAdded)
        }
    }

    override fun onValue(newValue: Int) {
        val webViewActivity = wa
        webViewActivity.closeTabMenuDialog()
        if (newValue == 8) {
            ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.show(webViewActivity)
            return
        }
        if (newValue == 0) {
            webViewActivity.showDeleteTabsDialog(0, 0, 0)
            return
        }
        if (newValue == 1) {
            webViewActivity.showDeleteTabsDialog(0, webViewActivity.currentTabIndex, 1)
            return
        }
        if (newValue == 2) {
            webViewActivity.pageTabs.previewPrevTab()
            return
        }
        if (newValue == 3) {
            webViewActivity.addTabPlain(null, WebViewActivity.newTabUrl(), true, NewTabAdded())
            return
        }
        if (newValue == 4) {
            webViewActivity.addTabPlain(
                null,
                webViewActivity.currentPageUrl(false),
                true,
                PlainTabAdded()
            )
            return
        }
        if (newValue == 5) {
            webViewActivity.openInNewTab(WebViewActivity.newTabUrl(), OpenedTabAdded())
            return
        }
        if (newValue == 6) {
            webViewActivity.pageTabs.createBackTab(WebViewActivity.newTabUrl())
            return
        }
        if (newValue != 7 || webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
            return
        }
        webViewActivity.dialogsState.setTmemDialog?.let { dialogSetTmem ->
            dialogSetTmem.dismiss()
            webViewActivity.dialogsState.setTmemDialog = null
        }
        val setTmemDialog = DialogSetTmem(webViewActivity, webViewActivity.currentPageUrl(false))
        webViewActivity.dialogsState.setTmemDialog = setTmemDialog
        setTmemDialog.setOnDismissListener(SetTmemDialogDismissed(webViewActivity))
    }
}

/** The screenshot-mode sheet's choice (old `SettingListAdapter.SettingListener`; [a] gets the row index). */
class BrowserSettingListener(val wa: WebViewActivity) {

    private fun applySettingStep(): Runnable {
        fun showCoverStep(): Runnable {
            fun capturePageStep(): Runnable {
                fun captureDoneListener(): MyCaptureListener {
                    return object : MyCaptureListener {
                        override fun onCapture() {
                            val webViewActivity = wa
                            webViewActivity.finishCoverView()
                        }
                    }
                }
                return Runnable {
                    val webViewActivity = wa
                    val currentPage = webViewActivity.currentPage
                    if (currentPage == null) {
                        return@Runnable
                    }
                    webViewActivity.pageState.coverScrollY = currentPage.scrollY
                    val activity = wa
                    activity.webCoord?.startCapture(activity.currentPage, activity.pageState.coverTime, captureDoneListener())
                }
            }
            return Runnable {
                var memoryHeight: Int = 0
                val webViewActivity = wa
                val coverTime = webViewActivity.pageState.coverTime
                if (webViewActivity.pageState.coverView == null) {
                    val webBody = webViewActivity.pageState.webBody
                    var bitmap: Bitmap? = null
                    if (webBody != null) {
                        try {
                            val width = webBody.width
                            var height = webBody.height
                            if (width != 0 && height != 0) {
                                val memoryHeight = if (coverTime > 0) (coverTime / ((width.toLong()) shl 5)).toInt() else 0
                                if (coverTime > 0 && height > memoryHeight) {
                                    height = memoryHeight
                                }
                                val thumbWidth = Math.round(width * 0.2f)
                                val thumbHeight = Math.round(height * 0.2f)
                                if (thumbWidth != 0 && thumbHeight != 0) {
                                    val bitmapCreateBitmap = Bitmap.createBitmap(
                                        thumbWidth,
                                        thumbHeight,
                                        Bitmap.Config.RGB_565
                                    )
                                    val canvas = Canvas(bitmapCreateBitmap)
                                    canvas.scale(0.2f, 0.2f)
                                    webBody.draw(canvas)
                                    canvas.drawColor(0xA1000000)
                                    bitmap = bitmapCreateBitmap
                                }
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogsHandlers.onCapture", e)
                        } catch (_: OutOfMemoryError) {
                        }
                    }
                    webViewActivity.pageState.coverView =
                        LoadCover(webViewActivity, MainConst.TEXT_LIGHT, MainApp.dp3, MainApp.dp24)
                    val bitmapOk = isBitmapOk(bitmap)
                    val coverView = webViewActivity.pageState.coverView
                    if (bitmapOk) {
                        coverView?.setBackground(
                            BitmapDrawable(
                                webViewActivity.resources,
                                bitmap
                            )
                        )
                    } else {
                        coverView?.setBackgroundColor(0xA1000000.toInt())
                    }
                    webViewActivity.pageState.coverView?.setOnClickListener(noOpClick())
                    wa.floatingState.overlays?.addView(webViewActivity.pageState.coverView, -1, -1)
                }
                val handler = wa.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(capturePageStep())
            }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.pageState.coverTime = WebData.freeMemory(webViewActivity.appContext)
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(showCoverStep())
        }
    }

    fun onSetting(viewHolder: Any?, index: Int, checked: Boolean, intValue: Int) {
        val webViewActivity = wa
        if (index == 0) {
            webViewActivity.runInBackground(showCaptureDialog(webViewActivity))
            return
        }
        if (webViewActivity.onStartPage) {
            showToast(webViewActivity, AppR.string.not_supported_page)
        } else {
            if (webViewActivity.mainHandler == null) {
                return
            }
            webViewActivity.runInBackground(applySettingStep())
        }
    }
}

internal fun setDeskDialogListener(webViewActivity: WebViewActivity): ResultListener {
    return object : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            if (webViewActivity.currentPage == null) {
                return
            }
            webViewActivity.currentPage?.applyDeskMode(deskMode)
            webViewActivity.tabItemAt(webViewActivity.currentTabIndex)?.let { tab ->
                val url = webViewActivity.currentPage?.url
                tab.tabUrl = url
                tab.tabTitle = webViewActivity.pageTitleOf(webViewActivity.currentPage, url)
                tab.deskMode = deskMode
                webViewActivity.pageTabs.loadTabItemAsync(tab)
            }
            val currentPage = webViewActivity.currentPage
            if (deskMode) {
                currentPage?.let { setUserAgent(it.settings, chromeVersion(webViewActivity.appContext)) }
            } else {
                currentPage?.applyUserAgent(webViewActivity.appContext, ZtwoSettings.agentType.value, null)
            }
            if (webViewActivity.dialogsState.deskModeBefore != webViewActivity.currentPage?.isDesktopAgent()) {
                evalPageJs(webViewActivity.currentPage, webViewActivity.pageState.pageUrl, webViewActivity.pageState.pageHost)
            }
            webViewActivity.reloadPage()
        }
    }
}

internal fun restartWithUrlTask(webViewActivity: WebViewActivity) {
    restartTask(webViewActivity, "web_restart_url", webViewActivity.onStartPage)
    webViewActivity.dialogsState.secretModeSwitching = false
}

internal fun seekBrightDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.seekBrightDialog?.let { dialogSeekBright ->
            dialogSeekBright.dismiss()
            webViewActivity.dialogsState.seekBrightDialog = null
        }
    }
}

internal fun seekWebTextDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.seekWebTextDialog?.let { dialogSeekWebText ->
            dialogSeekWebText.dismiss()
            webViewActivity.dialogsState.seekWebTextDialog = null
        }
    }
}

internal fun setFullDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setFullDialog?.let { dialogSetFull ->
            dialogSetFull.dismiss()
            webViewActivity.dialogsState.setFullDialog = null
        }
    }
}

internal fun setDarkListener(webViewActivity: WebViewActivity): SetDarkListener {
    fun applyDarkSettings() {
        val darkSettingsChanged = webViewActivity.miscState.darkSettingsChanged
        webViewActivity.miscState.darkSettingsChanged = false
        if (darkSettingsChanged) {
            WebData.applyNightMode()
        }
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post { applyDarkSettingTask(webViewActivity) }
    }
    return object : SetDarkListener {
        override fun onChanged(changed: Boolean) {
            webViewActivity.miscState.darkSettingsChanged = changed
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { applyDarkSettings() }
        }
    }
}

internal fun setDarkDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setDarkDialog?.let { dialogSetDark ->
            dialogSetDark.dismiss()
            webViewActivity.dialogsState.setDarkDialog = null
        }
    }
}

internal fun setAdblockDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setAdblockDialog?.let { dialogSetAdblock ->
            dialogSetAdblock.dismiss()
            webViewActivity.dialogsState.setAdblockDialog = null
        }
    }
}

internal fun setJavaDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setJavaDialog?.let { dialogSetJava ->
            dialogSetJava.dismiss()
            webViewActivity.dialogsState.setJavaDialog = null
        }
    }
}

class SetTmemDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        val webViewActivity = wa
        val dialogSetTmem = webViewActivity.dialogsState.setTmemDialog ?: return
        dialogSetTmem.dismiss()
        webViewActivity.dialogsState.setTmemDialog = null
    }
}

internal fun setPrivacyDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setPrivacyDialog?.let { dialogSetPrivacy ->
            dialogSetPrivacy.dismiss()
            webViewActivity.dialogsState.setPrivacyDialog = null
        }
    }
}

internal fun setCookieDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setCookieDialog?.let { dialogSetCookie ->
            dialogSetCookie.dismiss()
            webViewActivity.dialogsState.setCookieDialog = null
        }
    }
}

internal fun applySettingsChangeTask(webViewActivity: WebViewActivity): Runnable {
    fun applyTts() {
        webViewActivity.applyTtsSettings()
    }
    return Runnable {
        webViewActivity.applyBodyColors(webViewActivity.pageThemeColor(), webViewActivity.navBarColorNow())
        webViewActivity.updateSecureFlag(false)
        if (SyncSettings.secretMode.value) {
            lockAppData(webViewActivity.appContext)
        }
        if (webViewActivity.dialogsState.setUseTtsDialog == null) {
            if (TtsSettings.ttsMode.value) {
                webViewActivity.runInBackground(Runnable { applyTts() })
            } else {
                webViewActivity.shutdownTts()
            }
        }
    }
}

internal fun setScrFilDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.setScrFilDialog?.let { dialogSetScrFil ->
            dialogSetScrFil.dismiss()
            webViewActivity.dialogsState.setScrFilDialog = null
        }
    }
}

internal fun exitOnBackListener(webViewActivity: WebViewActivity): WebViewActivity.PrevBackListener {
    return object : WebViewActivity.PrevBackListener {
        override fun onBack(isLong: Boolean) {
            if (isLong) {
                webViewActivity.miscState.exitOnBackArmed = false
                return
            }
            val exitOnBackArmed = webViewActivity.miscState.exitOnBackArmed
            webViewActivity.miscState.exitOnBackArmed = false
            if (webViewActivity.webCoord == null) {
                return
            }
            if (MainSettings.doubleBack.value) {
                val now = System.currentTimeMillis()
                if (now - webViewActivity.lastBackTime > 2000) {
                    webViewActivity.lastBackTime = now
                    showToast(webViewActivity, AppR.string.press_again)
                    return
                }
                cancelToast()
            }
            if (exitOnBackArmed) {
                webViewActivity.startExitApp()
            } else {
                webViewActivity.finish()
            }
        }
    }
}

internal fun applyBodyColorsTask(webViewActivity: WebViewActivity, isDark: Boolean, isWebDark: Boolean) {
    // status icons light on a dark top-bar colour (the status bar takes it when the top bar is at the top)
    // (white or black, whichever reads better on the strip, as on the bars: AppColor.barInk)
    val fromBar = webViewActivity.statusColorFromTopBar()
    val dark = if (fromBar != 0) ch.opumlabs.opumbrowser.ui.theme.AppColor.barInk(fromBar) != 0 else isDark
    // navigation bar icons on a coloured navigation strip (bars in the theme colour)
    val fromBottom = webViewActivity.naviColorFromBottomBar()
    val webDark = if (fromBottom != 0) ch.opumlabs.opumbrowser.ui.theme.AppColor.barInk(fromBottom) != 0 else isWebDark
    applyBarAppearance(
        webViewActivity.window,
        webViewActivity.decorViewCached(),
        webViewActivity.insetsControllerCompat(),
        dark,
        webDark
    )
}

internal fun restartGuideDialogListener(webViewActivity: WebViewActivity): DialogConfListener {
    fun closeRestartGuide() {
        webViewActivity.dialogsState.restartGuideDialog?.let { dialogConfirm ->
            dialogConfirm.dismiss()
            webViewActivity.dialogsState.restartGuideDialog = null
        }
        webViewActivity.pageTabs.restartWithTab()
    }
    return object : DialogConfListener {
        override fun onResult(confirmed: Boolean) {
            if (confirmed) {
                ZtriSettings.edit(webViewActivity.appContext) { set(ZtriSettings.guideRest, false) }
            }
            val handler = webViewActivity.mainHandler ?: return
            handler.post { closeRestartGuide() }
        }
    }
}

internal fun restartGuideDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.restartGuideDialog?.let { dialogConfirm ->
            dialogConfirm.dismiss()
            webViewActivity.dialogsState.restartGuideDialog = null
        }
    }
}

internal fun restartNoticeDialogListener(wa: WebViewActivity): DialogApplyListener {
    fun closeRestartNoticeStep(): Runnable {
        fun clearPageHistoryStep(): Runnable {
            fun closeNoticeDialog() {
                val webViewActivity = wa
                webViewActivity.dialogsState.restartNoticeDialog?.let { dialogSetMsg ->
                    dialogSetMsg.dismiss()
                    webViewActivity.dialogsState.restartNoticeDialog = null
                }
                wa.pageTabs.restartWithTab()
            }
            return Runnable {
                wa.currentPage?.let { currentPage ->
                    try {
                        currentPage.clearHistory()
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivitySettingsHandlers.closeNoticeDialog", e)
                    }
                }
                val handler = wa.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { closeNoticeDialog() }
            }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.currentPage?.let { currentPage ->
                try {
                    currentPage.clearCache(true)
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivitySettingsHandlers.closeNoticeDialog", e)
                }
            }
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(clearPageHistoryStep())
        }
    }
    return object : DialogApplyListener {
        override fun onApply() {
            val webViewActivity = wa
            val dialogSetMsg = webViewActivity.dialogsState.restartNoticeDialog ?: return
            dialogSetMsg.startBusy()
            val handler = webViewActivity.mainHandler ?: return
            handler.post(closeRestartNoticeStep())
        }
    }
}

internal suspend fun applyWindowBackground(webViewActivity: WebViewActivity) {
    val windowBgColor = webViewActivity.barsState.windowBgColor
    if (windowBgColor != 1234) {
        try {
            webViewActivity.window.setBackgroundDrawable(ColorDrawable(windowBgColor))
            webViewActivity.barsState.windowBgMode = 3
            webViewActivity.barsState.windowBgKey = windowBgColor
        } catch (_: Exception) {
            webViewActivity.barsState.windowBgMode = 0
            webViewActivity.barsState.windowBgKey = 1234
        }
        kotlinx.coroutines.delay(100L)
        windowBackgroundCheck(webViewActivity)
        return
    }
    webViewActivity.currentPage?.setBackgroundColor(0)
    val landscape = webViewActivity.isLandscapeScreen()
    val bitmap = backupBitmap(webViewActivity.appContext, landscape)
    if (isBitmapOk(bitmap)) {
        webViewActivity.setWindowBackground(bitmap, landscape)
    } else {
        webViewActivity.runInBackground(setWindowBackgroundTask(webViewActivity))
    }
}

internal fun restartNoticeDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.restartNoticeDialog?.let { dialogSetMsg ->
            dialogSetMsg.dismiss()
            webViewActivity.dialogsState.restartNoticeDialog = null
        }
    }
}

internal fun restartNow(webViewActivity: WebViewActivity) {
    PrefSync.saveIndexes(webViewActivity.appContext)
    flushCookies(webViewActivity.appContext, false)
    val mainApp = MainApp.from(webViewActivity.applicationContext)
    val mainDownSvc: MainDownSvc? = if (mainApp != null && mainApp.downBinding) mainApp.downService else null
    if (mainApp != null && mainApp.downBinding && mainDownSvc != null) {
        mainDownSvc.stopAll(false, false)
    }
    restartActivity(webViewActivity, "web_restart_url", webViewActivity.onStartPage)
}

/**
 * Opens the Web Filter dialog for the current page ([DialogSetAdblock]: what the filter did on the page, the ad-block
 * switches and the settings icon); used by the menu's shield and the "Ad blocker" action. False when it could not open.
 */
internal fun WebViewActivity.openAdblockDialog(): Boolean {
    if (currentPage == null) return false
    closeMenuDialogs()
    if (isClosing || isAnyDialogOpen()) return false
    dialogsState.setAdblockDialog?.let {
        it.dismiss()
        dialogsState.setAdblockDialog = null
    }
    val dialog = DialogSetAdblock(this, currentPageUrl(false), adsDialogListener(this), currentPage)
    dialogsState.setAdblockDialog = dialog
    dialog.setOnDismissListener(setAdblockDialogDismissed(this))
    return true
}

fun WebViewActivity.onAdsDialogResult(jsChanged: kotlin.Boolean, listChanged: kotlin.Boolean, userChanged: kotlin.Boolean, refreshPage: kotlin.Boolean) {
    pageState.adsDialogUrl = null
    if ((jsChanged == true) && !refreshPage && BrowserSettings.adsBlock.value) {
        runInBackground(Runnable { onAdsDialogResult(this) })
    }
    if ((refreshPage == true)) {
        reloadPage()
    }
    if ((listChanged == true)) {
        runInBackground(webCleanRun(this, userChanged))
    }
}

class LoadFilterList(val wa: WebViewActivity) : Runnable {

    internal inner class FilterServiceDone : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            val webViewActivity = wa
            val mainFilterSvc = webViewActivity.miscState.filterService ?: return
            mainFilterSvc.release()
            webViewActivity.miscState.filterService = null
        }
    }

    override fun run() {
        val webViewActivity = wa
        if (webViewActivity.pageState.webBody != null) {
            val context = webViewActivity.appContext
            val dbBookFilter = DbBookFilter.cached
            var found = false
            if (context != null) {
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbBookFilter.get(context).writableDatabase,
                        "DbBookFilter_table",
                        arrayOf<String?>("_path"),
                        "_use=?",
                        arrayOf<String?>("1"),
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex("_path")
                        do {
                            if (!cursor.getString(columnIndex).isNullOrEmpty()) {
                                found = true
                                break
                            }
                        } while (cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivitySettingsHandlers.run", e)
                }
                cursor?.close()
            }
            if (found) {
                webViewActivity.miscState.filterService =
                    MainFilterSvc(webViewActivity.appContext, FilterServiceDone())
            }
        }
    }
}

class LoadScriptUrls(val wa: WebViewActivity) : Runnable {

    internal inner class ScriptServiceDone : ResultListener {
        override fun onChanged(deskMode: Boolean) {
            val webViewActivity = wa
            val mainScriptSvc = webViewActivity.miscState.scriptService ?: return
            mainScriptSvc.release()
            webViewActivity.miscState.scriptService = null
        }
    }

    override fun run() {
        val webViewActivity = wa
        if (webViewActivity.pageState.webBody != null) {
            val context = webViewActivity.appContext
            val dbBookScript = DbBookScript.cached
            var found = false
            if (context != null) {
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbBookScript.get(context).writableDatabase,
                        "DbBookScript_table",
                        arrayOf<String?>("_downurl"),
                        "_enabled=?",
                        arrayOf<String?>("1"),
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        val columnIndex = cursor.getColumnIndex("_downurl")
                        do {
                            if (!cursor.getString(columnIndex).isNullOrEmpty()) {
                                found = true
                                break
                            }
                        } while (cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivitySettingsHandlers.run", e)
                }
                cursor?.close()
            }
            if (found) {
                webViewActivity.miscState.scriptService =
                    MainScriptSvc(webViewActivity.appContext, ScriptServiceDone())
            }
        }
    }
}

internal fun resumeScriptCacheTask(webViewActivity: WebViewActivity) {
    webViewActivity.loadScriptCache()
    if (webViewActivity.pageState.webBody == null || webViewActivity.miscState.scriptService != null || webViewActivity.miscState.scriptCacheTime == 0L || !PdfSettings.userScript.value || PdfSettings.scriptTime.value == 0L || PdfSettings.scriptDay.value == 0) {
        return
    }
    val now = System.currentTimeMillis()
    if (now >= ((PdfSettings.scriptDay.value.toLong()) * 86400000) + PdfSettings.scriptTime.value) {
        PdfSettings.editLocal { set(PdfSettings.scriptTime, now) }
        val prefPdf = PrefPdf.get(webViewActivity.appContext, false)
        prefPdf.putLong(PdfSettings.scriptTime.value, "mScriptTime")
        prefPdf.saveAsync()
        webViewActivity.runInBackground(LoadScriptUrls(webViewActivity))
    }
}

internal fun adsDialogListener(webViewActivity: WebViewActivity): DialogAdsListener {
    return object : DialogAdsListener {
        override fun onApply(
            changed: Boolean,
            jsChanged: Boolean,
            listChanged: Boolean,
            userChanged: Boolean,
            refreshPage: Boolean,
            pageUrl: String?
        ) {
            webViewActivity.onAdsDialogResult(jsChanged, listChanged, userChanged, refreshPage)
        }
    }
}

internal fun barsSettingApply(webViewActivity: WebViewActivity): DialogApplyListener {
    return object : DialogApplyListener {
        override fun onApply() {
            val showStatus = BrowserSettings.showStatus.value
            if (showStatus != webViewActivity.barsState.showStatusBar || BrowserSettings.showNavi.value != webViewActivity.barsState.showNavBar) {
                if (!MainConst.isApi30 && (BrowserSettings.showStatus.value || BrowserSettings.showNavi.value)) {
                    webViewActivity.barsState.barsRelayoutPending = true
                }
                webViewActivity.setSystemBarsHidden(BrowserSettings.showStatus.value, BrowserSettings.showNavi.value, false)
            }
            if (BrowserSettings.fixTop.value == webViewActivity.savedSettings.savedFixTop && BrowserSettings.fixBot.value == webViewActivity.savedSettings.savedFixBot) {
                return
            }
            webViewActivity.applyChangedPrefs(webViewActivity.pageThemeColor(), webViewActivity.pageThemeLight())
        }
    }
}

internal fun darkConfirmButtons(webViewActivity: WebViewActivity): DialogConfBtnListener {
    return object : DialogConfBtnListener {
        override fun onConfirm(confirmed: Boolean) {
            if (confirmed) {
                ZtriSettings.edit(webViewActivity.appContext) { set(ZtriSettings.guideDark, false) }
            }
            webViewActivity.closeDarkConfirmDialog()
        }

        override fun onButton() {
            webViewActivity.closeDarkConfirmDialog()
            openPlayStore(webViewActivity, "com.google.android.webview")
        }

        override fun onCancel() {
            webViewActivity.closeDarkConfirmDialog()
        }
    }
}

internal fun showDarkConfirmDialogDismiss(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.closeDarkConfirmDialog()
    }
}

internal fun ttsSettingApply(webViewActivity: WebViewActivity): DialogApplyListener {
    fun applyTtsSettings() {
        webViewActivity.applyTtsSettings()
    }
    return object : DialogApplyListener {
        override fun onApply() {
            val ttsMode = TtsSettings.ttsMode.value
            if (ttsMode) {
                webViewActivity.runInBackground(Runnable { applyTtsSettings() })
            } else {
                webViewActivity.shutdownTts()
            }
        }
    }
}

internal fun webCleanRun(webViewActivity: WebViewActivity, reload: Boolean): Runnable {
    return Runnable {
        val webClean = webViewActivity.miscState.webClean
        if (webClean == null) {
            return@Runnable
        }
        webClean.load(webViewActivity.appContext, reload, false)
    }
}

internal fun resumeSettingsTask(webViewActivity: WebViewActivity): Runnable {
    fun applySettingsChange() {
        webViewActivity.applySettingsChange(false)
    }
    return Runnable {
        val context = webViewActivity.appContext
        val resources = webViewActivity.resources
        MainApp.loadEarlySettings(context)
        MainApp.loadMediaSettings(context)
        MainApp.loadLateSettings(context, resources)
        AppState.settingsLoaded = true
        webViewActivity.webCoord?.let { webCoord ->
            webCoord.post { applySettingsChange() }
            if (ch.opumlabs.opumbrowser.ui.viewer.ImagePreviewActivity.backgroundChanged) {
                ch.opumlabs.opumbrowser.ui.viewer.ImagePreviewActivity.backgroundChanged = false
                val copyPath = backupDirPath2(webViewActivity.appContext, SyncSettings.secretMode.value, false)
                val coord: MyWebCoord? = if (!copyPath.isNullOrEmpty() && File(copyPath).exists()) webViewActivity.webCoord else null
                if (!copyPath.isNullOrEmpty() && File(copyPath).exists() && coord != null) {
                    coord.post { applyTheme(webViewActivity) }
                }
            }
            if (BrowserSettings.checkDown.value) {
                webViewActivity.checkPendingDownloads()
            }
        }
    }
}

internal fun applyRecentLimit(webViewActivity: WebViewActivity) {
    val recentLimit = ZtwoSettings.recentLimit.value
    val context = webViewActivity.appContext
    if (recentLimit == 0) {
        DbBookRecent.clearAll(context)
        return
    }
    trimOld(context, false)
    val recentSecret = ZtwoSettings.recentSecret.value
    val appContext = webViewActivity.appContext
    if (recentSecret) {
        trimOld(appContext, true)
    } else {
        clearSecret(appContext, true)
    }
}

internal fun showUpdateScriptDialog(webViewActivity: WebViewActivity): DialogApplyListener {
    return object : DialogApplyListener {
        override fun onApply() {
            val scriptInstallUrl = webViewActivity.dialogsState.scriptInstallUrl
            webViewActivity.dialogsState.scriptInstallUrl = null
            webViewActivity.dialogsState.scriptInstallDialog?.let { dialogSetMsg ->
                dialogSetMsg.dismiss()
                webViewActivity.dialogsState.scriptInstallDialog = null
            }
            val dialogUpdateScript: DialogUpdateScript? = if (webViewActivity.isClosing) null else webViewActivity.dialogsState.updateScriptDialog
            if (webViewActivity.isClosing || dialogUpdateScript != null) {
                return
            }
            val updateScriptDialog = DialogUpdateScript(
                webViewActivity,
                null,
                null,
                scriptInstallUrl,
                editUrlListener(webViewActivity)
            )
            webViewActivity.dialogsState.updateScriptDialog = updateScriptDialog
            updateScriptDialog.setOnDismissListener(updateScriptDialogDismissed(webViewActivity))
        }
    }
}

internal fun scriptInstallDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.scriptInstallDialog?.let { dialogSetMsg ->
            dialogSetMsg.dismiss()
            webViewActivity.dialogsState.scriptInstallDialog = null
        }
        webViewActivity.dialogsState.scriptInstallUrl = null
    }
}

internal fun updateScriptDialogDismissed(webViewActivity: WebViewActivity): DialogInterface.OnDismissListener {
    return DialogInterface.OnDismissListener { dialogInterface ->
        webViewActivity.dialogsState.updateScriptDialog?.let { dialogUpdateScript ->
            dialogUpdateScript.dismiss()
            webViewActivity.dialogsState.updateScriptDialog = null
        }
    }
}
