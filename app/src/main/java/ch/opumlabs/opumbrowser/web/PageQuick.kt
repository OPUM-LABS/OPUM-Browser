package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.quick.exitEditMode
import ch.opumlabs.opumbrowser.quick.loadNews
import ch.opumlabs.opumbrowser.quick.applyNewsList
import ch.opumlabs.opumbrowser.quick.insertItem
import ch.opumlabs.opumbrowser.quick.refreshNewsRange
import ch.opumlabs.opumbrowser.quick.updateItem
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
import ch.opumlabs.opumbrowser.quick.QuickAdapter
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickControl
import ch.opumlabs.opumbrowser.quick.QuickNews.NewsListListener
import ch.opumlabs.opumbrowser.quick.QuickSearch
import ch.opumlabs.opumbrowser.quick.QuickSubView
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyEditAuto.KeyBackListener
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebSearchAdapter
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.lang.StringBuilder
import java.util.ArrayList

/** The quick-access panel of the start page and the address bar: its search, edit / delete / add dialogs, sub-views and the news list. */
class PageQuick(val wa: WebViewActivity) {
    fun showQuickDeleteDialog(quickItem: QuickItem?, position: Int) {
        with(wa) {
            if (isClosing) {
                return
            }
            if (quickState.quickSubView == null && isAnyDialogOpen()) {
                return
            }
            closeQuickDeleteDialog()
            if (position == 0) {
                return
            }
            val dialogDeleteItem = DialogDeleteItem(this, this.pageQuick.quickDeleteListener(showQuickDeleteDialogQuickItem = quickItem, position = position))
            dialogsState.quickDeleteDialog = dialogDeleteItem
            dialogDeleteItem.setOnDismissListener(this.pageQuick.quickDeleteDialogDismiss())

        }
    }

    fun showQuickEditDialog(quickItem: QuickItem?) {
        with(wa) {
            var quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>? = null
            val isFolder: kotlin.Boolean
            val editable: kotlin.Boolean
            val path: String?
            val label: String?
            val favicon: Bitmap?
            val color: Int
            if (isClosing) {
                return
            }
            if (quickState.quickSubView == null && isAnyDialogOpen()) {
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
            quickSearch.recentAll = true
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

    fun closeQuickSubView() {
        with(wa) {
            val quickSubView = quickState.quickSubView
            quickState.quickSubView = null
            if (quickSubView != null) {
                if (tabsState.barsLock == BarsLock.QUICK_FOLDER) {
                    pageBars.setBarsDisabled(BarsLock.QUICK_FOLDER, false)
                }
                if (quickSubView.closing) {
                    val currentPage = this.currentPage
                    val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                    if (currentPage != null && quickView != null) {
                        quickView.notifyShown(true)
                    }
                    quickState.quickSearch?.loadItems()
                }
                quickSubView.ghostShown = false
                quickSubView.endDrag()
                quickSubView.checkAll = null
                quickSubView.deleteButton = null
                quickSubView.subGrid?.let { subGrid ->
                    subGrid.release()
                    quickSubView.subGrid = null
                }
                quickSubView.subAdapter?.let { quickAdapter ->
                    quickAdapter.release()
                    quickSubView.subAdapter = null
                }
                quickSubView.cover?.let { cover ->
                    cover.release()
                    quickSubView.cover = null
                }
                quickSubView.appContext = null
                quickSubView.subListener = null
                quickSubView.folderPath = null
                quickSubView.headerBar = null
                quickSubView.countText = null
                quickSubView.edgeView = null
                quickSubView.cornerTop1 = null
                quickSubView.cornerTop2 = null
                quickSubView.cornerBottomLeft = null
                quickSubView.cornerBottomRight = null
                quickSubView.actionBar = null
                quickSubView.editButton = null
                pageState.webBody?.let { webBody ->
                    floatingState.overlays?.removeView(quickSubView)
                }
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
                val quickView = currentPage?.quickPanel
                quickView?.loadNews(true)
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
            val quickView: QuickView? = page?.quickPanel
            if (webViewActivity.isPaused || page == null || quickView == null || !ZtwoSettings.newsUse.value || !quickView.onStartPage || quickView.newsTime == 0L || quickView.loading) return
            val quickAdapter = quickView.itemAdapter ?: return
            if (quickView.quickListener == null || quickAdapter.editMode || quickView.visibility != View.VISIBLE || System.currentTimeMillis() <= quickView.newsTime + 1800000) return
            quickView.loadNews(true)
        }
        return object : NewsListListener {
            override fun onTranslated(list: MutableList<QuickAdapter.QuickItem?>?) {
                if (webViewActivity.newsState.quickNews == null) return
                val page = webViewActivity.currentPage ?: return
                page.setNewsPrepared(list)
            }

            override fun onList(list: MutableList<QuickAdapter.QuickItem?>?, isOk: Boolean) {
                val quickNews = webViewActivity.newsState.quickNews ?: return
                quickNews.release()
                webViewActivity.newsState.quickNews = null
                webViewActivity.newsState.newsListType = 0
                webViewActivity.pageButtons.setRssLoading(false)
                val currentPage = webViewActivity.currentPage
                currentPage?.startHost?.news?.onList(list, isOk)
                val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                if (currentPage != null && quickView != null) {
                    quickView.newsTime = DataNews.instance(quickView.ctx).loadedAt
                    quickView.itemAdapter?.let { quickAdapter ->
                        if (isOk) {
                            quickAdapter.refreshNewsRange()
                        } else {
                            quickAdapter.applyNewsList(list, true)
                        }
                        quickAdapter.newsLoading = false
                    }
                    quickView.newsChanged = true
                    quickView.scheduleScroll()
                }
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

    suspend fun enterQuickMode() {
        val webViewActivity = wa
        if (webViewActivity.currentPage == null) {
            return
        }
        webViewActivity.pageBars.setBarsDisabled(BarsLock.QUICK_EDIT, true)
        val quickControl = webViewActivity.quickState.quickControl
        if (quickControl != null) {
            quickControl.setQuickMode(webViewActivity.onStartPage)
            webViewActivity.currentPage?.setQuickControl(webViewActivity.quickState.quickControl)
            return
        }
        val newQuickControl = QuickControl(webViewActivity)
        webViewActivity.quickState.quickControl = newQuickControl
        newQuickControl.applyMode(webViewActivity.onStartPage)
        webViewActivity.nextTurn()
        webViewActivity.pageQuick.showQuickControl()
    }

    fun showQuickControl() {
        val webViewActivity = wa
        val webCoord = webViewActivity.webCoord
        val quickControl: QuickControl? = if (webCoord != null) webViewActivity.quickState.quickControl else null
        if (webCoord != null && quickControl != null && webViewActivity.currentPage != null) {
            webViewActivity.floatingState.overlays?.addCoordView(quickControl, ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, MATCH_PARENT))
            webViewActivity.currentPage?.setQuickControl(webViewActivity.quickState.quickControl)
        }
    }

    fun quickDeleteListener(showQuickDeleteDialogQuickItem: ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem? = null, position: Int = 0): DelItemListener {
        return object : DelItemListener {
            override fun onDelete() {
                val reloaded: Boolean
                val webViewActivity = wa
                if (webViewActivity.dialogsState.quickDeleteDialog != null) {
                    val quickSubView = webViewActivity.quickState.quickSubView
                    if (quickSubView != null) {
                        reloaded = quickSubView.reloadItems()
                    } else {
                        val quickSchEdit = webViewActivity.quickState.quickSchEdit
                        if (quickSchEdit != null) {
                            val quickView = quickSchEdit.shownView
                            if (quickView != null) {
                                reloaded = quickView.loadItems()
                            } else {
                                reloaded = false
                            }
                        } else {
                            val currentPage = webViewActivity.currentPage
                            val quickView: QuickView? = currentPage?.quickPanel
                            if (currentPage == null || quickView == null) {
                                reloaded = false
                            } else {
                                reloaded = quickView.loadItems()
                            }
                        }
                    }
                    if (reloaded) {
                        return
                    }
                    webViewActivity.closeQuickDeleteDialog()
                }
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
                if (webViewActivity.quickState.quickSubView == null) {
                    val currentPage = webViewActivity.currentPage
                    val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                    if (currentPage != null && quickView != null) {
                        quickView.addItem(path, color, order, title)
                    }
                    val quickSearch = webViewActivity.quickState.quickSearch
                    if (quickSearch == null) return
                    val quickAdapter = quickSearch.gridAdapter ?: return
                    quickAdapter.insertItem(path, color, order, title)
                }
            }

            override fun onSavedCustom(
                oldPath: String?,
                path: String?,
                title: String?,
                color: Int,
                quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>?
            ) {
                var subItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>? = null
                webViewActivity.closeQuickEditDialog()
                showToast(webViewActivity, AppR.string.changed)
                webViewActivity.quickState.quickSubView?.let { quickSubView ->
                    val quickAdapter = quickSubView.subAdapter
                    if (quickAdapter != null) {
                        quickAdapter.updateItem(oldPath, path, title, color, null)
                        quickSubView.closing = true
                        quickSubView.leaveEditMode()
                        return
                    }
                    return
                }
                val quickSchEdit = webViewActivity.quickState.quickSchEdit
                val shownView: QuickView? = quickSchEdit?.shownView
                val editAdapter: QuickAdapter? = shownView?.itemAdapter
                if (quickSchEdit == null || shownView == null || editAdapter == null) {
                    subItems = quickSubItems
                } else {
                    subItems = quickSubItems
                    editAdapter.updateItem(oldPath, path, title, color, subItems)
                    shownView.exitEditMode()
                }
                val currentPage = webViewActivity.currentPage
                val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                val itemAdapter: QuickAdapter? = if (currentPage != null && quickView != null) quickView.itemAdapter else null
                if (currentPage != null && quickView != null && itemAdapter != null) {
                    itemAdapter.updateItem(oldPath, path, title, color, subItems)
                    quickView.exitEditMode()
                }
                val quickSearch = webViewActivity.quickState.quickSearch
                if (quickSearch == null) return
                val quickAdapter = quickSearch.gridAdapter ?: return
                quickAdapter.updateItem(oldPath, path, title, color, subItems)
            }
        }
    }

    fun createQuickSubView(folderPath: String? = null, originX: Int = 0, originY: Int = 0, cellSize: Int = 0, rowCount: Int = 0): Runnable {
        return Runnable {
            val webViewActivity = wa
            if (webViewActivity.quickState.quickSubView == null) {
                val quickSubView = QuickSubView(webViewActivity)
                quickSubView.ghostShown = true
                quickSubView.appContext = webViewActivity
                webViewActivity.quickState.quickSubView = quickSubView
                val onStartPage = webViewActivity.onStartPage
                quickSubView.subListener = quickSubListener(webViewActivity)
                quickSubView.originX = originX
                quickSubView.originY = originY
                quickSubView.cellSize = cellSize
                quickSubView.rowCount = rowCount
                quickSubView.folderPath = folderPath
                quickSubView.darkPage = onStartPage
                quickSubView.buildViews()
                val handler = webViewActivity.mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { webViewActivity.pageQuick.showQuickSubView() }
            }
        }
    }

    fun showQuickSubView() {
        val webViewActivity = wa
        val quickSubView = webViewActivity.quickState.quickSubView ?: return
        if (webViewActivity.quickState.editingAddress) {
            webViewActivity.quickState.quickSearch?.let { quickSearch -> quickSubView.setPadding(0, 0, 0, quickSearch.outPadBottom) }
        }
        webViewActivity.floatingState.overlays?.addView(webViewActivity.quickState.quickSubView, -1, -1)
        webViewActivity.quickState.quickSubView?.postRefresh()
    }

    fun quickBackListener(): KeyBackListener {
        val webViewActivity = wa
        return object : KeyBackListener {
            override fun onBackKey(isShown: Boolean, isEditing: Boolean): Boolean {
                if (!webViewActivity.dismissPopups()) {
                    val quickSubView = webViewActivity.quickState.quickSubView
                    if (quickSubView != null) {
                        if ((isEditing || isShown) && !quickSubView.leaveEditMode()) {
                            quickSubView.closeView()
                            return true
                        }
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
