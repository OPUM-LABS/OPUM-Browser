package ch.opumlabs.opumbrowser.web

import android.content.DialogInterface
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.appcompat.widget.AppCompatTextView
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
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
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.isEnabled
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem
import ch.opumlabs.opumbrowser.dialog.DialogDeleteItem.DelItemListener
import ch.opumlabs.opumbrowser.dialog.DialogQuickEdit
import ch.opumlabs.opumbrowser.dialog.DialogQuickEdit.QuickEditListener
import ch.opumlabs.opumbrowser.dialog.closeReader
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainUtil.hasClipboard
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickNews.NewsListListener
import ch.opumlabs.opumbrowser.quick.QuickSearch
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyEditAuto.KeyBackListener
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebSearchAdapter
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.StringBuilder
import java.util.ArrayList

/** The address bar's search panel, the favourites' edit / delete / add dialogs and the news loader's listener. */
class PageQuick(val wa: WebViewActivity) {
    fun showQuickEditDialog(quickItem: QuickItem?) {
        with(wa) {
            var quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickSubItem?>? = null
            val isFolder: kotlin.Boolean
            val editable: kotlin.Boolean
            val path: String?
            val label: String?
            val favicon: Bitmap?
            val color: Int
            if (isClosing) {
                return
            }
            if (quickState.favourites == null && isAnyDialogOpen()) {
                return
            }
            closeQuickEditDialog()
            if (quickItem != null) {
                val isFolderNow = quickItem.isFolder
                val pathNow = quickItem.path
                val labelNow = quickItem.label
                val colorNow = quickItem.color
                if (isFolderNow) {
                    editable = true
                    isFolder = isFolderNow
                    label = labelNow
                    color = colorNow
                    favicon = null
                    path = pathNow
                    quickSubItems = quickItem.subItems
                } else {
                    editable = true
                    isFolder = isFolderNow
                    label = labelNow
                    color = colorNow
                    quickSubItems = null
                    path = pathNow
                    favicon = null
                }
            } else {
                val currentUrl = currentPageUrl(true)
                if (currentUrl.isNullOrEmpty()) {
                    return
                }
                isFolder = false
                editable = false
                quickSubItems = null
                path = currentUrl
                label = pageTitleOf(currentPage, currentUrl)
                favicon = currentPage?.favicon
                color = 0
            }
            val dialogQuickEdit =
                DialogQuickEdit(this, isFolder, path, label, favicon, color, editable, quickSubItems, this.pageQuick.quickAdded(), quickItem?.letterOnly == true)
            dialogsState.quickEditDialog = dialogQuickEdit
            dialogQuickEdit.setOnDismissListener(quickEditDialogDismissed(this))

        }
    }

    fun addQuickSearch() {
        with(wa) {
            if (this.quickState.quickSearch != null || webCoord == null) {
                return
            }
            val quickSearch = QuickSearch(this)
            quickSearch.dataActivity = this
            this.quickState.quickSearch = quickSearch
            quickSearch.setVisibility(View.GONE)
            val quickSearchNow = quickSearch
            val onStartPage = this.onStartPage
            val reversed = !isSingleBarMode()
            val wvaQuickSearchEditListener = quickSearchEditListener(this)
            quickSearchNow.ownerActivity = this
            quickSearchNow.dataActivity = this
            quickSearchNow.searchListener = wvaQuickSearchEditListener
            val columns = QuickSearch.columnsFor(quickSearchNow.isLandscapeNow())
            quickSearchNow.darkState = onStartPage
            quickSearchNow.darkModeState = isDarkMode()
            quickSearchNow.darkHomeState = BrowserSettings.darkHome.value
            quickSearchNow.darkUiState = AppState.darkUi
            quickSearchNow.reversed = reversed
            quickSearchNow.columns = columns
            quickSearchNow.quickSmallState = PdfSettings.quickSmall.value
            quickSearchNow.quickPlusState = ZtriSettings.quickPlus.value
            quickSearchNow.clipShownState = quickSearchNow.clipShown
            floatingState.overlays?.addCoordView(this.quickState.quickSearch, ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, MATCH_PARENT))
            webCoord?.post { this.pageQuick.quickSearchRefresh() }

        }
    }

    fun showQuickAddDialog(url: String?, quickItem: QuickItem?, fromHtml: kotlin.Boolean) {
        with(wa) {
            var url = url
            val label: String?
            val found: kotlin.Boolean
            if (currentPage == null || isClosing || isAnyDialogOpen() || pageState.readDialogOpen || quickState.quickAddDialogOpen) {
                return
            }
            val fromHtmlFlag = false
            if (quickItem != null) {
                url = quickItem.path
                if (url.isNullOrEmpty()) {
                    url = quickItem.link
                }
                label = quickItem.label
                found = true
            } else {
                label = pageTitleOf(currentPage, url)
                found = false
            }
            val dialogViewRead = dialogsState.viewReadDialog
            if (dialogViewRead == null || !dialogViewRead.isSamePage(url, found, fromHtml)) {
                val viewReadDialog = dialogsState.viewReadDialog
                dialogsState.viewReadDialog = null
                viewReadDialog?.closeReader(null)
                pageState.readDialogOpen = false
                quickState.quickAddDialogOpen = true
                stopTts()
                finishActionMode()
                val page: WebNestView? = if (!fromHtml) currentPage else null
                if (!fromHtml && page != null) {
                    page.pauseOnce()
                }
                translateState.lastTransLang = translateState.transLangCode
                val handler = mainHandler ?: return
                handler.post { showViewReadDialog(this, url = url, title = label, showQuickAddDialogQuickItem = quickItem, fromHtml = (fromHtml) == true, transOn = fromHtmlFlag) }
            }

        }
    }

    fun stopNews() {
        with(wa) {
            if (currentPage != null) {
                newsState.quickNews?.let { quickNews ->
                    quickNews.release()
                    newsState.quickNews = null
                }
                newsState.newsListType = 0
                currentPage?.startHost?.news?.stopped()
            }

        }
    }

    fun closeNewsMenuDialog() {
        with(wa) {
            dialogsState.newsMenuDialog?.let { dialogNewsMenu ->
                if (!newsState.newsMenuOpen) {
                    newsState.newsMenuOpen = dialogNewsMenu.startClose()
                }
                dialogsState.newsMenuDialog = null
            }
            val webFltView = floatingState.rssButton
            if (webFltView == null || newsState.quickNews != null) {
                return
            }
            webFltView.applyHideBlocked(false)

        }
    }

    fun quickSearchRefresh() {
        val webViewActivity = wa
        webViewActivity.quickState.quickSearch?.setupViews()
    }

    fun newsListListener(): NewsListListener {
        val webViewActivity = wa
        fun newsRefresh() {
            val page: WebNestView? = webViewActivity.currentPage
            if (!webViewActivity.isPaused && ZtwoSettings.newsUse.value) page?.startHost?.news?.resume()
        }
        return object : NewsListListener {
            override fun onTranslated(list: MutableList<QuickItem?>?) {
                if (webViewActivity.newsState.quickNews == null) return
                val page = webViewActivity.currentPage ?: return
                page.setNewsPrepared(list)
            }

            override fun onList(list: MutableList<QuickItem?>?, isOk: Boolean) {
                val quickNews = webViewActivity.newsState.quickNews ?: return
                quickNews.release()
                webViewActivity.newsState.quickNews = null
                webViewActivity.newsState.newsListType = 0
                webViewActivity.pageButtons.setRssLoading(false)
                val currentPage = webViewActivity.currentPage
                currentPage?.startHost?.news?.onList(list, isOk)
                val webBody = webViewActivity.pageState.webBody ?: return
                val runnable = webViewActivity.newsState.newsRefreshTask
                if (runnable == null) {
                    webViewActivity.newsState.newsRefreshTask = Runnable { newsRefresh() }
                } else {
                    webBody.removeCallbacks(runnable)
                }
                webViewActivity.pageState.webBody?.postDelayed(webViewActivity.newsState.newsRefreshTask, 3600000L)
            }

            override fun onProgress(progress: Int) {
                webViewActivity.newsState.newsListType = progress
                webViewActivity.currentPage?.setNewsProgress(progress)
            }
        }
    }

    fun quickRecentRefresh() {
        val webViewActivity = wa
        if (webViewActivity.quickState.editingAddress) {
            val quickSearch = webViewActivity.quickState.quickSearch
            if (quickSearch != null) {
                quickSearch.clipShown = hasClipboard(quickSearch.dataActivity)
            }
            val recent = DataBookRecent.instance(webViewActivity.appContext).items
            if (if (recent == null || recent.isEmpty()) !(!DbBookRecent.isEnabled() || (ZtriSettings.qckSchType.value != 2 && (BrowserSettings.sugType.value and 2) != 2)) else !(ZtriSettings.qckSchType.value != 2 || !DataBookRecent.instance(
                    webViewActivity.appContext
                ).changed)
            ) {
                val items: ArrayList<ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem?>? = DbBookRecent.loadItems(webViewActivity.appContext)
                val dataBookRecent = DataBookRecent.instance(webViewActivity.appContext)
                dataBookRecent.items = items
                dataBookRecent.changed = false
                webViewActivity.quickState.quickSearch?.loadRecent()
            }
            if (!webViewActivity.quickState.editingAddress) return
            val webBody = webViewActivity.pageState.webBody ?: return
            webBody.post(webViewActivity.pageQuick.quickSearchStart())
        }
    }

    fun quickSearchStart(): Runnable {
        val webViewActivity = wa
        fun startQuickSearch() {
            if (webViewActivity.quickState.editingAddress) {
                if (BrowserSettings.sugEngine.value == 0 && BrowserSettings.sugType.value == 0) {
                    return
                }
                webViewActivity.cancelSuggestions()
                if (!webViewActivity.quickState.editingAddress || webViewActivity.currentPage == null) {
                    return
                }
                val load = WebViewActivity.SuggestionLoad(webViewActivity)
                webViewActivity.quickState.searchJob = webViewActivity.startJob {
                    offMain(webViewActivity.appContext, "WebViewActivity.suggestions") { load.run(this) }
                    load.deliver()
                }
            }
        }
        return Runnable {
            if (webViewActivity.quickState.editingAddress) {
                webViewActivity.applyEditColor(true)
                webViewActivity.quickState.quickSearch?.applyState(true, webViewActivity.onStartPage, !webViewActivity.isSingleBarMode())
                val handler = webViewActivity.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { startQuickSearch() }
            }
        }
    }

    fun quickDeleteListener(showQuickDeleteDialogQuickItem: ch.opumlabs.opumbrowser.quick.QuickItem? = null, position: Int = 0): DelItemListener {
        return object : DelItemListener {
            override fun onDelete() {
                wa.closeQuickDeleteDialog()
            }

            override fun bindHead(myRoundImage: MyRoundImage?, appCompatTextView: AppCompatTextView?) {
                val webViewActivity = wa
                val quickItem = showQuickDeleteDialogQuickItem
                if (webViewActivity.dialogsState.quickDeleteDialog == null) {
                    return
                }
                if (quickItem == null) {
                    val sb = StringBuilder()
                    sb.append(position)
                    sb.append(webViewActivity.getString(if (position > 1) AppR.string.items else AppR.string.item))
                    myRoundImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24)
                    appCompatTextView?.setText(sb.toString())
                    return
                }
                val subItems = if (quickItem.isFolder) quickItem.subItems else null
                if (subItems.isNullOrEmpty()) {
                    val color = quickItem.color
                    if (color == 0 || color == MainConst.ICON_LIGHT) {
                        val bitmap = MainListLoader.cachedListIcon(quickItem.path, SyncSettings.secretMode.value)
                        if (isBitmapOk(bitmap)) {
                            myRoundImage?.setIconSmall(true)
                            myRoundImage?.setImageBitmap(bitmap)
                        } else {
                            myRoundImage?.showLetterIcon(
                                MainConst.ICON_LIGHT,
                                AppR.drawable.outline_public_black_24,
                                quickItem.title,
                                null
                            )
                        }
                    } else if (quickItem.isFolder) {
                        myRoundImage?.showIcon(0, iconRes(color))
                    } else {
                        myRoundImage?.setCircleRadius((MainApp.dp4 * 3).toFloat())
                        myRoundImage?.showLetterNeutral(quickItem.color, quickItem.title, null)
                    }
                } else {
                    myRoundImage?.setFolder(1, subItems, SyncSettings.secretMode.value, if (AppState.darkUi) 0xFF505050.toInt() else MainConst.ICON_LIGHT)
                }
                if (!quickItem.label.isNullOrEmpty()) {
                    appCompatTextView?.setText(quickItem.label)
                    return
                }
                appCompatTextView?.setText(position.toString() + webViewActivity.getString(AppR.string.item))
            }
        }
    }

    fun quickDeleteDialogDismiss(): DialogInterface.OnDismissListener {
        val webViewActivity = wa
        return DialogInterface.OnDismissListener { dialogInterface ->
            webViewActivity.closeQuickDeleteDialog()
        }
    }

    fun quickAdded(): QuickEditListener {
        val webViewActivity = wa
        return object : QuickEditListener {
            override fun onSaved(path: String?, color: Int, order: Int, title: String?) {
                webViewActivity.closeQuickEditDialog()
                showToast(webViewActivity, AppR.string.added)
                refreshFavourites()
            }

            override fun onSavedCustom(
                oldPath: String?,
                path: String?,
                title: String?,
                color: Int,
                quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickSubItem?>?
            ) {
                webViewActivity.closeQuickEditDialog()
                showToast(webViewActivity, AppR.string.changed)
                refreshFavourites()
            }
        }
    }

    /** The favourites changed in a dialog: the start page, the overlay and the search panel read them again. */
    fun refreshFavourites() {
        wa.currentPage?.startHost?.refresh()
        wa.quickState.favourites?.model?.reload()
        wa.quickState.quickSearch?.loadItems()
    }

    fun quickBackListener(): KeyBackListener {
        val webViewActivity = wa
        return object : KeyBackListener {
            override fun onBackKey(isShown: Boolean, isEditing: Boolean): Boolean {
                if (!webViewActivity.dismissPopups()) {
                    if (webViewActivity.quickState.favourites != null) {
                        if (isEditing || isShown) webViewActivity.favouritesBack()
                    } else {
                        if (!webViewActivity.quickState.editingAddress) {
                            if (!isEditing || !webViewActivity.barsState.keyboardOpen) {
                                return false
                            }
                            webViewActivity.hideKeyboard()
                            return true
                        }
                        if (!webViewActivity.pageState.addressEditStarted) {
                            webViewActivity.pageBars.setAddressEditing(false)
                            return true
                        }
                        webViewActivity.mainHandler?.let { handler ->
                            handler.postDelayed(Runnable { addressEditUnlock(webViewActivity) }, 200L)
                            return true
                        }
                    }
                }
                return true
            }
        }
    }
}
