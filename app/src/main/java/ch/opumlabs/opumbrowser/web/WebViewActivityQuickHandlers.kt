package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.content.Intent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.TextView
import android.widget.TextView.OnEditorActionListener
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsAnimationCompat.BoundsCompat
import androidx.core.view.WindowInsetsCompat
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil.query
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
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogMenuMain.DownMenuListener
import ch.opumlabs.opumbrowser.dialog.DialogNewsLocale
import ch.opumlabs.opumbrowser.dialog.DialogNewsSearch
import ch.opumlabs.opumbrowser.dialog.EditTextListener
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.FileNames.backupDirPath
import ch.opumlabs.opumbrowser.main.FileNames.copyText
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainSelectAdapter.MainSelectListener
import ch.opumlabs.opumbrowser.main.MainTransNews
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.StreamUtil.deleteUri
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.saveQuickBack
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.saveNews
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickNews
import ch.opumlabs.opumbrowser.quick.QuickNewsCustom
import ch.opumlabs.opumbrowser.quick.QuickNewsGoogle
import ch.opumlabs.opumbrowser.quick.QuickSearch.QuickSearchListener
import ch.opumlabs.opumbrowser.quick.NewsSource
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.WebSearchListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.checkedPageUrl
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList

/* Listeners of the quick-access panel, its search field, suggestions and the news list. */

internal fun refreshStartPage(webViewActivity: WebViewActivity) {
    val webNestFrame: WebNestFrame? = if (webViewActivity.onStartPage && ZtwoSettings.addPage.value) webViewActivity.tabsState.currentFrame else null
    if (webViewActivity.onStartPage && ZtwoSettings.addPage.value && webNestFrame != null) {
        webNestFrame.trimBefore()
    }
    webViewActivity.currentPage?.applyStartPage(webViewActivity.onStartPage)
    webViewActivity.pageButtons.updateRssButton(webViewActivity.onStartPage && !ZtwoSettings.quickDown.value)
}

class NewsLocalePicked(val wa: WebViewActivity) : MainSelectListener {
    override fun onPick(id: Int) {
        val webViewActivity = wa
        webViewActivity.dialogsState.newsLocaleDialog?.let { dialogNewsLocale ->
            dialogNewsLocale.dismiss()
            webViewActivity.dialogsState.newsLocaleDialog = null
        }
        if (webViewActivity.floatingState.rssButton == null || ZtwoSettings.newsLang.value == id) {
            return
        }
        ZtwoSettings.edit(webViewActivity.appContext) { set(ZtwoSettings.newsLang, id) }
        webViewActivity.currentPage?.startHost?.news?.sourceChanged()
    }
}

class NewsSearchEntered(val wa: WebViewActivity) : EditTextListener {
    override fun onText(input: String?) {
        val webViewActivity = wa
        webViewActivity.dialogsState.newsSearchDialog?.let { dialogNewsSearch ->
            dialogNewsSearch.dismiss()
            webViewActivity.dialogsState.newsSearchDialog = null
        }
        if (webViewActivity.floatingState.rssButton == null) {
            return
        }
        if (ZtwoSettings.newsTopic.value != 9 || !sameObject(ZtwoSettings.newsSearch.value, input)) {
            ZtwoSettings.editLocal { set(ZtwoSettings.newsTopic, 9) }
            ZtwoSettings.editLocal { set(ZtwoSettings.newsSearch, input) }
            PrefZtwo.saveNews(webViewActivity.appContext)
        }
        webViewActivity.pageQuick.stopNews()
    }

    override fun onCleared() {
    }
}

class QuickSearchImeAnimation(val wa: WebViewActivity) : WindowInsetsAnimationCompat.Callback(WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {

    private fun imeAnimationDone() {
        val webViewActivity = wa
        webViewActivity.barsState.imeAnimating = false
        webViewActivity.quickState.quickSearch?.setBusyMode(false)
    }

    override fun onEnd(windowInsetsAnimationCompat: WindowInsetsAnimationCompat) {
        val handler = wa.mainHandler ?: return
        handler.post { imeAnimationDone() }
    }

    override fun onPrepare(windowInsetsAnimationCompat: WindowInsetsAnimationCompat) {
        val webViewActivity = wa
        webViewActivity.barsState.imeAnimating = true
        webViewActivity.quickState.quickSearch?.setBusyMode(true)
    }

    override fun onProgress(windowInsetsCompat: WindowInsetsCompat, list: MutableList<WindowInsetsAnimationCompat>): WindowInsetsCompat {
        return windowInsetsCompat
    }

    override fun onStart(windowInsetsAnimationCompat: WindowInsetsAnimationCompat, boundsCompat: BoundsCompat): BoundsCompat {
        return boundsCompat
    }
}

/** What the start page asks of the browser (its menu, news, links); used by [BrowserStartActions]. */
class BrowserStartCommands(val wa: WebViewActivity) {

    fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean) {
        val webViewActivity = wa
        if (webViewActivity.isBusy()) {
            return
        }
        if (quickItem == null) {
            return
        }
        var path = quickItem.path
        if (path.isNullOrEmpty()) {
            path = quickItem.link
        }
        webViewActivity.dialogsState.quickItemIsLink = !isFolder
        webViewActivity.showUrlLinkDialog(path, quickItem.imageUrl, false, quickItem.label, false)
        webViewActivity.dialogsState.urlLinkDialog?.iconUrl = quickItem.thumbUrl
        webViewActivity.dialogsState.quickItemIsLink = false
    }

    fun hasTransNews(): Boolean {
        return wa.newsState.transNews != null
    }

    fun openNewsItem(quickItem: QuickItem?) {
        val webViewActivity = wa
        if (webViewActivity.isBusy()) {
            return
        }
        val newsOpen = ZtwoSettings.newsOpen.value
        if (newsOpen == 0) {
            webViewActivity.pageQuick.showQuickAddDialog(null, quickItem, false)
            return
        }
        var linkAction = 1
        if (newsOpen != 1) {
            linkAction = 2
            if (newsOpen != 2) {
                var nextAction = 3
                if (newsOpen != 3) {
                    nextAction = 4
                    if (newsOpen != 4) {
                        nextAction = 5
                        if (newsOpen == 5) {
                            linkAction = nextAction
                        } else if (!SyncSettings.secretMode.value) {
                            linkAction = 6
                        }
                    } else {
                        linkAction = nextAction
                    }
                } else {
                    linkAction = nextAction
                }
            }
        }
        var path = (quickItem ?: return).path
        if (path.isNullOrEmpty()) {
            path = quickItem.link
        }
        webViewActivity.onUrlLinkAction(linkAction, path, quickItem.label)
    }

    fun newsListType(): Int {
        return wa.newsState.newsListType
    }

    fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickItem?>?) {
        val webViewActivity = wa
        if (webViewActivity.newsState.transNews != null) {
            return
        }
        webViewActivity.newsState.transNews = MainTransNews(
            webViewActivity,
            webViewActivity.appContext,
            webViewActivity.webCoord,
            list,
            newsTranslateListener(webViewActivity)
        )
    }

    /** Opens the news settings. */
    fun openNewsSettings() {
        val webViewActivity = wa
        if (webViewActivity.isBusy() || webViewActivity.quickState.quickActionBusy) {
            return
        }
        webViewActivity.quickState.quickActionJob = webViewActivity.startJob {
            webViewActivity.nextTurn()
            webViewActivity.startActivity(Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.settings.NewsSettingsActivity::class.java))
        }
    }

    fun addRssButton() {
        if (ZtwoSettings.newsUse.value && ZtriSettings.newsIcon.value && !NewsSource.isCustomNewsUrl()) {
            wa.pageButtons.addRssButton()
        }
    }

    fun showSettingsMenu(view: View?) {
        val webViewActivity = wa
        if (webViewActivity.isBusy() || webViewActivity.dialogsState.quickSettingsMenu != null) {
            return
        }
        webViewActivity.closeQuickSettingsMenu()
        if (view != null) {
            val menuRows = ArrayList<PopMenuItem>()
            // with icons (owner's request, 2026-11-19); "Shortcuts" is now called "Favourites"
            val darkMenu = ColorUtil.isDarkPage(webViewActivity.onStartPage)
            fun icon(item: PopMenuItem, black: Int, dark: Int) = item.also { it.iconRes = if (darkMenu) dark else black }
            menuRows.add(icon(PopMenuItem(0, AppR.string.quick_access), AppR.drawable.outline_favorite_black_24, AppR.drawable.outline_favorite_dark_24))
            val isApi = MainConst.isApi28
            // "News" (its settings) left out: the news page has its own settings button (2026-11-19)
            menuRows.add(icon(PopMenuItem(2, AppR.string.background), AppR.drawable.outline_wallpaper_black_24, AppR.drawable.outline_wallpaper_dark_24))
            if (ZtriSettings.quickUse.value) {
                menuRows.add(icon(PopMenuItem(3, AppR.string.add), AppR.drawable.outline_add_black_24, AppR.drawable.outline_add_dark_24))
            }
            menuRows.add(icon(PopMenuItem(4, AppR.string.at_bottom, ZtwoSettings.quickDown.value).apply { isShown = true }, AppR.drawable.outline_vertical_align_bottom_black_24, AppR.drawable.outline_vertical_align_bottom_dark_24))
            val quickSettingsMenu = MyPopupMenu(
                webViewActivity,
                webViewActivity.pageState.webBody,
                view,
                menuRows,
                ColorUtil.isDarkPage(webViewActivity.onStartPage),
                quickMenuListener(webViewActivity)
            )
            webViewActivity.dialogsState.quickSettingsMenu = quickSettingsMenu
            webViewActivity.popupMenu = quickSettingsMenu
            val webCoord = webViewActivity.webCoord ?: return
            webCoord.post { quickSettingsMenuClosed(webViewActivity) }
        }
    }

    fun openSearchSource(type: Int, url: String?) {
        val webViewActivity = wa
        if (webViewActivity.isBusy() || webViewActivity.currentPage == null) {
            return
        }
        webViewActivity.pageState.addressEditStarted = false
        webViewActivity.pageBars.setAddressEditing(false)
        if (type != 0) {
            if (type == 1) {
                webViewActivity.launchExternalForResult(
                    Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.lists.QuickAddActivity::class.java),
                    RequestCode.QUICK_ADD
                )
            }
        } else {
            if (url.isNullOrEmpty()) {
                return
            }
            if (hasZtwoFlag(8)) {
                webViewActivity.addTabPlain(null, url, true, null)
            } else {
                webViewActivity.openInCurrentPage(url, null)
            }
        }
    }

    fun loadNews() {
        val newsUrl: String?
        val quickNewsCustom: QuickNews?
        val webViewActivity = wa
        webViewActivity.floatingState.rssButton?.let { webFltView ->
            webFltView.setLoad(true)
            webViewActivity.floatingState.rssButton?.applyHideBlocked(true)
        }
        if (webViewActivity.newsState.quickNews == null) {
            val mainTransNews = webViewActivity.newsState.transNews
            var builtUrl: String? = null
            if (mainTransNews != null) {
                mainTransNews.release()
                webViewActivity.newsState.transNews = null
            }
            webViewActivity.newsState.newsListType = 0
            if (NewsSource.isCustomNewsUrl()) {
                newsUrl = ZtwoSettings.newsUrl.value
                quickNewsCustom = QuickNewsCustom(true)
                webViewActivity.newsState.quickNews = quickNewsCustom
            } else {
                webViewActivity.appContext?.let { context ->
                    val sb = StringBuilder("https://news.google.com")
                    if (ZtwoSettings.newsTopic.value == 9) {
                        sb.append("/search?q=")
                        sb.append(ZtwoSettings.newsSearch.value)
                    } else {
                        sb.append("/headlines/section/topic/")
                        sb.append(NewsSource.topics[ZtwoSettings.newsTopic.value])
                    }
                    if (ZtwoSettings.newsTopic.value == 9) {
                        sb.append("&hl=")
                    } else {
                        sb.append("?hl=")
                    }
                    sb.append(
                        NewsSource.newsLocale(
                            context,
                            context.resources.getStringArray(AppR.array.news_code)
                        )
                    )
                    builtUrl = sb.toString()
                }
                val webCoord = webViewActivity.webCoord
                val quickNewsGoogle = QuickNewsGoogle(false)
                quickNewsGoogle.hostActivity = webViewActivity
                quickNewsGoogle.parentView = webCoord
                webViewActivity.newsState.quickNews = quickNewsGoogle
                newsUrl = builtUrl
                quickNewsCustom = quickNewsGoogle
            }
            quickNewsCustom.start(
                webViewActivity.appContext,
                webViewActivity.mainHandler,
                newsUrl,
                webViewActivity.pageQuick.newsListListener()
            )
            // no second news load for 200 ms
            webViewActivity.newsState.newsLoadPauseJob = webViewActivity.startJob { kotlinx.coroutines.delay(200L) }
        }
    }
}

class BrowserQuickSearchListener(val wa: WebViewActivity) : WebSearchListener {
    override fun onItemsShown(count: Int, isEmpty: Boolean) {
        val webViewActivity = wa
        if (!webViewActivity.quickState.editingAddress) return
        val quickSearch = webViewActivity.quickState.quickSearch ?: return
        quickSearch.showAuto(count, isEmpty)
    }

    override fun headerCount(): Int {
        val quickSearch = wa.quickState.quickSearch ?: return 0
        return quickSearch.outPadHeight
    }

    override fun loadRecent() {
        wa.quickState.quickSearch?.loadRecent()
    }

    override fun showClip(): Boolean {
        return START_URL != wa.pageState.pageUrl
    }

    override fun setClipText(clipText: String?) {
        wa.quickState.quickSearch?.setLoadClip(clipText)
    }

    override fun setQuery(cursor: Int, query: String?) {
        val editAuto = wa.dialogsState.editAuto ?: return
        editAuto.setTextAt(cursor, query)
    }

    override fun onItemClick(searchItem: SearchItem?) {
        wa.onSearchItemClick(searchItem)
    }
}

internal fun editorCopyUrlClick(webViewActivity: WebViewActivity): View.OnClickListener {
    fun copyUrlTask(path: String?) {
        val copiedClipboard = AppR.string.copied_clipboard
        copyText(webViewActivity, copiedClipboard, "Copied URL", path)
        webViewActivity.quickState.quickSearch?.setLoadClip(path)
    }
    return View.OnClickListener { view ->
        if (webViewActivity.dialogsState.editAuto == null || webViewActivity.isAnyDialogOpen()) {
            return@OnClickListener
        }
        val autoText = webViewActivity.dialogsState.editAuto?.autoText
        if (autoText.isNullOrEmpty()) {
            showToast(webViewActivity, AppR.string.empty)
        } else {
            webViewActivity.runInBackground { copyUrlTask(autoText) }
        }
    }
}

class EditorAction(val wa: WebViewActivity) : OnEditorActionListener {

    private fun editorAction() {
        val webViewActivity = wa
        val editAuto = webViewActivity.dialogsState.editAuto ?: return
        webViewActivity.finishAddressEdit(editAuto.autoText)
    }

    override fun onEditorAction(textView: TextView?, actionId: Int, keyEvent: KeyEvent?): Boolean {
        val editAuto = wa.dialogsState.editAuto ?: return true
        editAuto.post { editorAction() }
        return true
    }
}

fun WebViewActivity.cancelSuggestions() {
    quickState.searchJob?.cancel()
    quickState.searchJob = null
    quickState.searchAdapter?.let { webSearchAdapter ->
        webSearchAdapter.lastCount = webSearchAdapter.itemCount
        webSearchAdapter.closeConnection(false)
        val mainListLoader = webSearchAdapter.listLoader
        if (mainListLoader != null) {
            mainListLoader.release()
            webSearchAdapter.listLoader = null
        }
        webSearchAdapter.webSearchListener = null
        webSearchAdapter.historyItems = null
        webSearchAdapter.bookItems = null
        webSearchAdapter.suggestItems = null
        webSearchAdapter.query = null
        clearHandler(webSearchAdapter.mainHandler)
        webSearchAdapter.mainHandler = null
        webSearchAdapter.listView = null
        quickState.searchAdapter = null
    }
    if (!ZtwoSettings.autoComp.value) return
    val editAuto = this.dialogsState.editAuto ?: return
    editAuto.clearSuggestions()
}

fun WebViewActivity.resumeAddressEditAfterAdd() {
    val editAfterAdd = barsState.addressEditAfterAdd && BrowserSettings.tabKeypad.value
    barsState.addressEditAfterAdd = false
    if (!editAfterAdd) return
    val editAuto = this.dialogsState.editAuto ?: return
    editAuto.postDelayed(Runnable { startAddressEdit(this) }, 200L)
}

class QuickSubMenuListener(val wa: WebViewActivity) : MyPopupListener {

    private fun launchExternalStep(): Runnable {
        fun openBackupPickerStep() {
            val wvaQuickSubMenuListener = this
            if (wa.appContext == null) {
                return
            }
            wa.launchExternalForResult(
                Intent(
                    wa.appContext,
                    ch.opumlabs.opumbrowser.ui.viewer.BackgroundImageActivity::class.java
                ), RequestCode.IMAGE_FILE
            )
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.closeQuickSettingsMenu()
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { openBackupPickerStep() }
        }
    }

    private fun backupDirStep(): Runnable {
        fun backupDirResultStep(): Runnable {
            fun applyBackupDir() {
                val context = wa.appContext
                val portraitPath = backupDirPath(context, SyncSettings.secretMode.value, false)
                val landscapePath = backupDirPath(context, SyncSettings.secretMode.value, true)
                if (!portraitPath.isNullOrEmpty()) {
                    try {
                        ch.opumlabs.opumbrowser.glide.ImageCache.remove(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, portraitPath))
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityQuickHandlers.applyBackupDir", e)
                    }
                }
                if (!landscapePath.isNullOrEmpty()) {
                    try {
                        ch.opumlabs.opumbrowser.glide.ImageCache.remove(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, landscapePath))
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityQuickHandlers.applyBackupDir", e)
                    }
                }
                if (!portraitPath.isNullOrEmpty()) {
                    try {
                        StreamUtil.deleteUri(context, portraitPath)
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityQuickHandlers.applyBackupDir", e)
                    }
                }
                if (landscapePath.isNullOrEmpty()) {
                    return
                }
                try {
                    StreamUtil.deleteUri(context, landscapePath)
                } catch (e: Exception) {
                    AppLog.skipped("WebViewActivityQuickHandlers.applyBackupDir", e)
                }
            }
            return Runnable {
                val context = wa.appContext
                if (context == null) {
                    return@Runnable
                }
                saveQuickBack(context, false)
                wa.onThemeChanged(true)
                wa.runInBackground(Runnable { applyBackupDir() })
            }
        }
        return Runnable {
            val webViewActivity = wa
            webViewActivity.closeQuickSettingsMenu()
            val handler = webViewActivity.mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(backupDirResultStep())
        }
    }

    override fun onClose() {
        wa.closeSubMenu()
    }

    override fun onItem(view: View?, id: Int): Boolean {
        val webViewActivity = wa
        if (id == 0) {
            webViewActivity.closeSubMenu()
            val handler = webViewActivity.mainHandler ?: return true
            handler.post(launchExternalStep())
            return false
        }
        if (id == 2) {
            webViewActivity.closeSubMenu()
            val dp = ch.opumlabs.opumbrowser.quick.DailyPicture
            val on = !dp.enabled()
            dp.setEnabled(webViewActivity.appContext, on)
            if (on) {
                webViewActivity.closeQuickSettingsMenu()
                webViewActivity.refreshDailyPicture()
            } else {
                // off: the picture goes as with "Not used"
                val handler = webViewActivity.mainHandler ?: return true
                if (isDarkMode()) handler.post(backupDirStep())
            }
            return false
        }
        // "Not used" ends the picture of the day too
        ch.opumlabs.opumbrowser.quick.DailyPicture.setEnabled(webViewActivity.appContext, false)
        if (!isDarkMode()) {
            return true
        }
        webViewActivity.closeSubMenu()
        val handler = webViewActivity.mainHandler ?: return true
        handler.post(backupDirStep())
        return false
    }
}

internal fun quickSearchEditListener(webViewActivity: WebViewActivity): QuickSearchListener {
    return object : QuickSearchListener {
        override fun webBody(): MyWebBody? {
            return webViewActivity.pageState.webBody
        }

        override fun setQuery(cursor: Int, query: String?) {
            val editAuto = webViewActivity.dialogsState.editAuto ?: return
            editAuto.setTextAt(cursor, query)
        }

        override fun onItemClick(searchItem: SearchItem?) {
            webViewActivity.onSearchItemClick(searchItem)
        }

        override fun openText(input: String?) {
            webViewActivity.finishAddressEdit(input)
        }

        override fun fillText(input: String?) {
            if (input.isNullOrEmpty()) return
            val field = webViewActivity.dialogsState.editAuto ?: return
            field.setTextAt(input.length, input)
        }

        override fun onClose() {
            webViewActivity.pageState.addressEditStarted = false
            webViewActivity.pageBars.setAddressEditing(false)
        }

        override fun openUrl(type: Int, url: String?) {
            if (webViewActivity.currentPage != null) {
                webViewActivity.pageState.addressEditStarted = false
                webViewActivity.pageBars.setAddressEditing(false)
                if (type == 0) {
                    if (url.isNullOrEmpty()) {
                        return
                    }
                    if (hasZtwoFlag(8)) {
                        webViewActivity.addTabPlain(null, url, true, null)
                        return
                    } else {
                        webViewActivity.openInCurrentPage(url, null)
                        return
                    }
                }
                if (type == 1) {
                    val intent = Intent(webViewActivity.appContext, ch.opumlabs.opumbrowser.ui.lists.QuickAddActivity::class.java)
                    if (!webViewActivity.onStartPage) {
                        val checkedUrl: String? = WebViewActivity.checkedPageUrl(webViewActivity.currentPageUrl(false))
                        intent.putExtra("EXTRA_PATH", checkedUrl)
                        intent.putExtra("EXTRA_NAME", webViewActivity.pageTitleOf(webViewActivity.currentPage, checkedUrl))
                    }
                    webViewActivity.launchExternalForResult(intent, RequestCode.QUICK_ADD)
                }
            }
        }

        override fun openEditor(path: String) {
            if (webViewActivity.currentPage == null) {
                return
            }
            webViewActivity.openFavouritesEditor(path)
        }

        override fun openFolder(path: String, anchor: androidx.compose.ui.geometry.Rect) {
            if (webViewActivity.currentPage == null) {
                return
            }
            webViewActivity.openFavouritesFolder(path, anchor)
        }
    }
}

internal fun showQuickSearch(webViewActivity: WebViewActivity) {
    if (!webViewActivity.quickState.editingAddress) return
    if (webViewActivity.currentPage == null) return
    webViewActivity.runInBackground(Runnable { webViewActivity.pageQuick.quickRecentRefresh() })
}

internal fun showNewsSearchDialog(wa: WebViewActivity): DownMenuListener {
    return object : DownMenuListener {
        override fun onClose() {
            val webViewActivity = wa
            webViewActivity.newsState.newsMenuOpen = false
            webViewActivity.pageQuick.closeNewsMenuDialog()
        }

        override fun onItem(view: View?, id: Int) {
            val webViewActivity = wa
            if (webViewActivity.floatingState.rssButton == null || id < 0) {
                return
            }
            val topic = id % 10
            webViewActivity.pageQuick.closeNewsMenuDialog()
            if (topic != 9) {
                if (ZtwoSettings.newsTopic.value != topic) {
                    ZtwoSettings.edit(webViewActivity.appContext) { set(ZtwoSettings.newsTopic, topic) }
                }
                webViewActivity.pageQuick.stopNews()
                return
            }
            if (webViewActivity.isClosing || webViewActivity.isAnyDialogOpen()) {
                return
            }
            webViewActivity.dialogsState.newsSearchDialog?.let { dialogNewsSearch ->
                dialogNewsSearch.dismiss()
                webViewActivity.dialogsState.newsSearchDialog = null
            }
            webViewActivity.pageButtons.updateRssButton(false)
            val newsSearchDialog = DialogNewsSearch(
                webViewActivity,
                webViewActivity.webCoord,
                NewsSearchEntered(webViewActivity)
            )
            webViewActivity.dialogsState.newsSearchDialog = newsSearchDialog
            newsSearchDialog.setOnDismissListener(NewsSearchDialogDismissed(webViewActivity))
        }

        override fun onDownloads() {
        }

        override fun onHistory() {
        }

        override fun onLongPress() {
        }

        override fun onSettings() {
            val webViewActivity = wa
            if (webViewActivity.floatingState.rssButton != null) {
                webViewActivity.pageQuick.closeNewsMenuDialog()
                if (webViewActivity.isAnyDialogOpen()) {
                    return
                }
                webViewActivity.dialogsState.newsLocaleDialog?.let { dialogNewsLocale ->
                    dialogNewsLocale.dismiss()
                    webViewActivity.dialogsState.newsLocaleDialog = null
                }
                val newsLocaleDialog =
                    DialogNewsLocale(webViewActivity, null, NewsLocalePicked(webViewActivity))
                webViewActivity.dialogsState.newsLocaleDialog = newsLocaleDialog
                newsLocaleDialog.setOnDismissListener(NewsLocaleDialogDismissed(webViewActivity))
            }
        }

        override fun onEdit() {
        }

        override fun onExtra() {
        }
    }
}

class NewsLocaleDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        val webViewActivity = wa
        val dialogNewsLocale = webViewActivity.dialogsState.newsLocaleDialog ?: return
        dialogNewsLocale.dismiss()
        webViewActivity.dialogsState.newsLocaleDialog = null
    }
}

class NewsSearchDialogDismissed(val wa: WebViewActivity) : DialogInterface.OnDismissListener {
    override fun onDismiss(dialogInterface: DialogInterface?) {
        val webViewActivity = wa
        webViewActivity.dialogsState.newsSearchDialog?.let { dialogNewsSearch ->
            dialogNewsSearch.dismiss()
            webViewActivity.dialogsState.newsSearchDialog = null
        }
        webViewActivity.pageButtons.updateRssButton(true)
    }
}
