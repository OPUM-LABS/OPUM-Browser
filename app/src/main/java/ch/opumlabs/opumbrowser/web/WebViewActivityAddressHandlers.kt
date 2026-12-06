package ch.opumlabs.opumbrowser.web

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.view.View
import android.webkit.URLUtil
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
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.hasPath
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.help.KeyHelper.KeyHelperListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.FileNames.pageTitleForFile
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.main.MainUtil.languageTag
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.ScreenUtil.closeKeyboard
import ch.opumlabs.opumbrowser.main.ScreenUtil.insetsController
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.saveSearch
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.script.CriterionMatcher.matches
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyEngineMenu
import ch.opumlabs.opumbrowser.view.MyEngineMenu.MyEngineListener
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.search.SearchItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.Exception

/* The address editor: starting and submitting an edit, its menus (address, search engine), the key helper row, the keyboard and the shown file address. */

internal fun startAddressEdit(webViewActivity: WebViewActivity) {
    webViewActivity.pageBars.setAddressEditing(true)
}

internal fun keyHelperListener(webViewActivity: WebViewActivity): KeyHelperListener {
    fun applyKeyboardInset() {
        if (webViewActivity.barsState.keyboardOpen && webViewActivity.isAnyDialogOpen()) {
            return
        }
        if (TtsSettings.handMode.value) {
            webViewActivity.applyTopInset(!webViewActivity.barsState.keyboardOpen)
        }
        webViewActivity.updateBottomBarForKeyboard()
        if (webViewActivity.barsState.keyboardOpen) {
            if (!webViewActivity.quickState.editingAddress && !webViewActivity.securityState.loginFormChecked) {
                webViewActivity.securityState.loginFormChecked = true
                webViewActivity.checkSavePassword()
            }
            webViewActivity.hideFloatingButtons()
        } else {
            webViewActivity.pageFind.closeIfEmpty()
        }
        val webCoord = webViewActivity.webCoord ?: return
        webCoord.post { keyboardClosedTask(webViewActivity) }
    }
    return object : KeyHelperListener {
        override fun onKeyboard() {
            // Nothing to do on API 30+ (minSdk 32): the old pre-30 keyboard relayout is gone.
        }

        override fun onKeyboardShown(shown: Boolean) {
            webViewActivity.barsState.keyboardOpen = shown
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { applyKeyboardInset() }
        }
    }
}

internal fun keyboardClosedTask(webViewActivity: WebViewActivity) {
    webViewActivity.restorePageBottomMargin()
    val sdkInt = if (!BrowserSettings.showNavi.value) Build.VERSION.SDK_INT else 0
    if (!BrowserSettings.showNavi.value && sdkInt >= 30) {
        val window = webViewActivity.window
        val view = webViewActivity.decorViewCached()
        var windowInsetsControllerCompat = webViewActivity.insetsControllerCompat()
        val keyboardOpen = webViewActivity.barsState.keyboardOpen
        if (windowInsetsControllerCompat == null && window != null) {
            windowInsetsControllerCompat = insetsController(window, view)
        }
        if (window != null && windowInsetsControllerCompat != null) {
            if (keyboardOpen) {
                windowInsetsControllerCompat.show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            } else {
                windowInsetsControllerCompat.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
    if (webViewActivity.barsState.keyboardOpen) {
        return
    }
}

internal fun editUrlListener(webViewActivity: WebViewActivity): EditUrlListener {
    fun loadScriptCache() {
        webViewActivity.loadScriptCache()
    }
    return object : EditUrlListener {
        override fun onSaved(id: Long, path: String?, extra: String?) {
            webViewActivity.runInBackground(Runnable { loadScriptCache() })
        }
    }
}

internal fun addressSubmit(wa: WebViewActivity, input: String? = null) {
    val webViewActivity = wa
    var isScript = false
    val trimmedInput: String? = if (input != null) input.trim { it <= ' ' } else null
    if (input != null && trimmedInput != null && trimmedInput.length >= 12) {
        isScript = trimmedInput.startsWith("javascript:")
    }
    if (isScript) {
        webViewActivity.runInBackground { runJavascriptUrl(webViewActivity, bookListListenerText = input) }
        return
    }
    // ssh://user@host opens the SSH client while it is on (2026-12-06)
    if (webViewActivity.takeSshAddress(trimmedInput)) return
    val normalizedUrl = normalizeUrl(webViewActivity.appContext, input)
    if (hasZtwoFlag(4)) {
        webViewActivity.addTabPlain(null, normalizedUrl, true, null)
    } else {
        webViewActivity.openInCurrentPage(normalizedUrl, null)
    }
}

internal fun refreshFileUrl(webViewActivity: WebViewActivity) {
    webViewActivity.updateFileUrl(webViewActivity.pageState.pageUrl)
    webViewActivity.pageState.lastLoadUrl = null
}

internal fun addressEditUnlock(webViewActivity: WebViewActivity) {
    webViewActivity.pageState.addressEditStarted = false
}

internal fun addressMenuListener(webViewActivity: WebViewActivity): MyPopupListener {
    return object : MyPopupListener {
        override fun onClose() {
            webViewActivity.closeAddressMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            webViewActivity.onAddressMenuItem(id)
            return true
        }
    }
}

internal fun engineMenuListener(webViewActivity: WebViewActivity): MyEngineListener {
    return object : MyEngineListener {
        override fun onClose() {
            webViewActivity.closeEngineMenu()
        }

        override fun onPick(engine: Int, color: Int, url: String?) {
            if (webViewActivity.barsState.engineIcon == null || ZtwoSettings.searchType.value == engine) {
                return
            }
            ZtwoSettings.editLocal { set(ZtwoSettings.searchType, engine) }
            ZtwoSettings.editLocal { set(ZtwoSettings.searchUser, url) }
            ZtwoSettings.editLocal { set(ZtwoSettings.searchColor, color) }
            PrefZtwo.saveSearch(webViewActivity.appContext)
            webViewActivity.barsState.engineIcon?.updateEngineIcon()
        }
    }
}

internal fun engineMenuClosed(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.engineMenu != null) {
        webViewActivity.holdMenuReopen()
    }
}

internal fun updateFileUrlTask(wa: WebViewActivity, addressChanged: Boolean = false, tintChanged: Boolean = false) {
    val webViewActivity = wa
    if (addressChanged) {
        webViewActivity.pageBars.setBarAddress(webViewActivity.pageBars.barAddressText())
    }
    if (tintChanged) {
        webViewActivity.pageBars.tintBars(webViewActivity.pageState.barsTinted)
    }
}

internal fun engineMenuClick(webViewActivity: WebViewActivity): View.OnClickListener {
    return View.OnClickListener { view ->
        if (webViewActivity.isAnyDialogOpen() || webViewActivity.dialogsState.engineMenu != null) {
            return@OnClickListener
        }
        webViewActivity.closeEngineMenu()
        if (view != null) {
            val engineMenu = MyEngineMenu(
                webViewActivity,
                webViewActivity.pageState.webBody,
                view,
                ColorUtil.isDarkPage(webViewActivity.onStartPage),
                engineMenuListener(webViewActivity)
            )
            webViewActivity.dialogsState.engineMenu = engineMenu
            webViewActivity.popupMenu = engineMenu
            val webCoord = webViewActivity.webCoord
            if (webCoord == null) {
                return@OnClickListener
            }
            webCoord.post { engineMenuClosed(webViewActivity) }
        }
    }
}

internal fun editorBarColors(webViewActivity: WebViewActivity) {
    if (webViewActivity.dialogsState.setupStarted) {
        webViewActivity.applyThemeColors(webViewActivity.barsState.themeColor, webViewActivity.miscState.themeLight, webViewActivity.navBarColorNow())
    }
    if (webViewActivity.onStartPage) {
        webViewActivity.refreshStartPage()
    }
}

fun WebViewActivity.hideKeyboard() {
    if (!barsState.keyboardOpen) return
    val webCoord = this.webCoord ?: return
    if (barsState.keyboardHiding) return
    barsState.keyboardHiding = true
    closeKeyboard(appContext, webCoord)
    this.webCoord?.postDelayed(Runnable { barsState.keyboardHiding = false }, 100L)
}

/** Opens the QR scanner (the address bar's QR button), asking for the camera first when needed. */
fun WebViewActivity.startQrScan() {
    if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
        launchQrScanner()
    } else {
        try { qrCamera.launch(android.Manifest.permission.CAMERA) } catch (e: Exception) { AppLog.skipped("WebViewActivityAddressHandlers.startQrScan", e) }
    }
}

/** The scanner itself, once the camera may be used. */
fun WebViewActivity.launchQrScanner() {
    val options = com.journeyapps.barcodescanner.ScanOptions()
        .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
        .setPrompt(getString(AppR.string.qr_scan_hint))
        .setBeepEnabled(false)
        .setOrientationLocked(false)
    try { qrScanner.launch(options) } catch (e: Exception) { AppLog.skipped("WebViewActivityAddressHandlers.launchQrScanner", e) }
}

/**
 * A scanned QR code: a web link opens in the current tab; anything else (a word, a search, a phone number) goes into
 * the address bar to check before it is sent. Nothing when the scan was cancelled.
 */
fun WebViewActivity.onQrScanned(contents: String?) {
    val text = contents?.trim().orEmpty()
    if (text.isEmpty() || isClosing) return
    val link = text.startsWith("http://", true) || text.startsWith("https://", true) ||
        (!text.contains(' ') && android.util.Patterns.WEB_URL.matcher(text).matches())
    if (link) {
        finishAddressEdit(text)
        return
    }
    pageBars.setAddressEditing(true)
    val edit = dialogsState.editAuto ?: return
    edit.post {
        edit.setText(text)
        edit.setSelection(edit.length())
    }
}

fun WebViewActivity.finishAddressEdit(input: String?) {
    pageState.addressEditStarted = false
    pageBars.setAddressEditing(false)
    if (input.isNullOrEmpty()) {
        return
    }
    val webCoord = this.webCoord ?: return
    webCoord.post { addressSubmit(this, input = input) }
}

/** Voice search from the menu or the address bar, one at a time. */
internal fun WebViewActivity.startVoiceSearch() {
    val activity = this
    dialogsState.menuItemJob = startJob {
        nextTurn()
        voiceSearch(activity)
    }
}

internal fun voiceSearch(webViewActivity: WebViewActivity) {
    try {
        val intent = Intent("android.speech.action.RECOGNIZE_SPEECH")
        intent.putExtra("android.speech.extra.LANGUAGE_MODEL", "web_search")
        val localeTag = languageTag(AppState.appLocale)
        if (!localeTag.isNullOrEmpty()) {
            intent.putExtra("android.speech.extra.LANGUAGE", localeTag)
        }
        webViewActivity.launchExternalForResult(intent, RequestCode.VOICE_SEARCH)
        webViewActivity.pageState.addressEditStarted = false
        webViewActivity.pageBars.setAddressEditing(false)
    } catch (_: ActivityNotFoundException) {
        showToast(webViewActivity, AppR.string.apps_none)
    } catch (_: Exception) {
        showToast(webViewActivity, AppR.string.not_supported)
    }
}

fun WebViewActivity.addressPathText(): String? {
    var shownUrl: String?
    var length: Int = 0
    var pathStart: Int = 0
    var path: String? = null
    val onStart: Boolean = if (PdfSettings.addrType.value != 1) false else onStartPage
    if (PdfSettings.addrType.value != 1 || (onStart == true)) {
        return null
    }
    if ((onStart == true)) {
        shownUrl = null
    } else {
        shownUrl = pageState.pageUrl
        this.currentPage?.let { currentPage ->
            shownUrl = currentPage.displayUrl(shownUrl)
        }
    }
    if (sameObject(shownUrl, pageState.addressPathSource)) {
        return pageState.addressPathCached
    }
    pageState.addressPathSource = shownUrl
    val schemeEnd = if (!shownUrl.isNullOrEmpty()) shownUrl.indexOf("://") else 0
    var index = if (!shownUrl.isNullOrEmpty() && schemeEnd != -1) (schemeEnd + 3) else 0
    if (!shownUrl.isNullOrEmpty() && schemeEnd != -1) {
        val length = shownUrl.length
        var pathStart = if (index < length) shownUrl.indexOf('/', index) else -1
        if (pathStart == index) {
            // "scheme:///…": look past the third slash
            index = schemeEnd + 4
            pathStart = if (index < length) shownUrl.indexOf('/', index) else -1
        }
        if (pathStart > index && pathStart + 1 < length) {
            path = shownUrl.substring(pathStart)
        }
    }
    pageState.addressPathCached = path
    return path
}

fun WebViewActivity.updateFileUrl(fileSourceUrl: String?) {
    var shownUrl: String?
    val addressChanged: kotlin.Boolean
    val webPage = this.currentPage ?: return
    val fileUrl = webPage.fileUrl
    val currentPage = this.currentPage
    if (currentPage == null) {
        shownUrl = null
    } else {
        val context = appContext
        if (fileSourceUrl.isNullOrEmpty() || fileSourceUrl.startsWith("http://")) {
            currentPage.barColor = 0
            currentPage.barColor2 = 0
            currentPage.fileShownUrl = null
        } else {
            if (fileSourceUrl.startsWith("file:///")) {
                currentPage.barColor = 0
                currentPage.barColor2 = 0
                if (START_URL == fileSourceUrl) {
                    currentPage.fileShownUrl = START_URL
                } else if (currentPage.fileShownUrl.isNullOrEmpty() || fileSourceUrl != currentPage.fileSourceUrl) {
                    currentPage.fileShownUrl = pageTitleForFile(context, fileSourceUrl)
                }
                shownUrl = currentPage.fileShownUrl
            } else {
                currentPage.fileShownUrl = null
            }
            currentPage.fileSourceUrl = fileSourceUrl
        }
        shownUrl = fileSourceUrl
        currentPage.fileSourceUrl = fileSourceUrl
    }
    if (fileSourceUrl.isNullOrEmpty() || !fileSourceUrl.startsWith("file:///") || shownUrl.isNullOrEmpty() || shownUrl.startsWith(
            "file:///"
        )
    ) {
        val page = this.currentPage
        if (sameObject(fileUrl, if (page != null) page.fileUrl else null)) {
            addressChanged = false
        } else {
            addressChanged = true
        }
    } else {
        addressChanged = true
    }
    val tinted = hasPath(appContext, shownUrl)
    val tintChanged = pageState.barsTinted != tinted
    pageState.barsTinted = tinted
    if (addressChanged || tintChanged) {
        val webCoord = this.webCoord ?: return
        webCoord.post { updateFileUrlTask(this, addressChanged = addressChanged, tintChanged = tintChanged) }
    }
}

fun WebViewActivity.onSearchItemClick(searchItem: SearchItem?) {
    if (currentPage == null || quickState.searchPanel == null || searchItem == null) {
        return
    }
    val itemKind = searchItem.itemKind
    if (itemKind == 3) {
        pageBars.setAddressEditing(false)
        return
    }
    if (itemKind == 1) {
        return
    }
    if (itemKind == 2) {
        pageState.addressEditStarted = false
        pageBars.setAddressEditing(false)
        pageFind.open(searchItem.title)
        return
    }
    var targetUrl = searchItem.path
    if (targetUrl.isNullOrEmpty()) {
        targetUrl = null
    } else if (targetUrl == "about:blank") {
        targetUrl = "about:blank"
    } else if (!URLUtil.isValidUrl(targetUrl)) {
        targetUrl = "http://" + targetUrl
    }
    if (targetUrl.isNullOrEmpty()) {
        finishAddressEdit(searchItem.title)
        return
    }
    if (hasZtwoFlag(4)) {
        addTabPlain(null, targetUrl, true, null)
    } else {
        openInCurrentPage(targetUrl, null)
    }
    pageState.addressEditStarted = false
    pageBars.setAddressEditing(false)
}
