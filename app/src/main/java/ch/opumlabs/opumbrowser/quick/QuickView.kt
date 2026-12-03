package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.Background
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.graphics.Color
import ch.opumlabs.opumbrowser.web.TabGridListener
import ch.opumlabs.opumbrowser.web.runMenuItem
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings

import ch.opumlabs.opumbrowser.main.MainUtil
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.widget.RelativeLayout
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.insertItem
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.topBarHeight
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.WebData.clearHandler
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ScreenUtil.bottomInsetTotal
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.view.MyProgressBar
import ch.opumlabs.opumbrowser.view.MyWebBody

import java.util.Locale
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil

class QuickView(var ctx: Context?) : RelativeLayout(ctx) {
    var firstLoad: Boolean = true
    var updatePending: Boolean = false
    var controlPending: Boolean = false
    var secretShown: Boolean = false
    var loadCover: LoadCover? = null
    var scrollPos: Int = 0
    var scrollOffset: Int = 0
    var scrolledOnce: Boolean = false
    var editing: Boolean = false
    var pullEnabled: Boolean = false
    var gridScrolled: Boolean = false
    var scrollState: Int = 0
    var newsUseState: Boolean = false
    var newsUrlState: String? = null
    var newsLangState: Int = 0
    var newsPickOn: Boolean = false
    var newsPickState: String? = null
    var newsTime: Long = 0
    var newsUseShown: Boolean = false
    var editControl: QuickControl? = null
    var editIndex: Int = 0
    var backPressTime: Long = 0
    var scrollPending: Boolean = false
    var uiHandler: Handler? = null
    var layoutPending: Boolean = false
    var onStartPage: Boolean = false
    var newsPending: Boolean = false
    var paused: Boolean = false
    var editPending: Boolean = false
    var quickListener: QuickViewListener? = null
    var itemPending: Boolean = false
    var settingsButton: IconButton? = null
    var loadPending: Boolean = false
    var gridView: QuickGridView? = null
    var itemAdapter: QuickAdapter? = null
    var gridManager: QuickGridView? = null
    var loading: Boolean = false
    var controlPanel: QuickControl? = null
    var quickUseState: Boolean = false
    var portColumns: Int = 0
    var landColumns: Int = 0
    var quickSmallState: Boolean = false
    var quickPlusState: Boolean = false
    var quickDown: Boolean = false
    var topOffset: Int = 0
    var scrollTopPending: Boolean = false
    var dragIndex: Int = 0
    var refreshPending: Boolean = false
    var refreshed: Boolean = false
    var newsChanged: Boolean = false

    private fun noOpClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun scrollToPositionTask(): Runnable {
        fun scrollToPositionStep(position: Int) {
            gridManager?.scrollToPosition(position)
        }
        return Runnable {
            if (gridView != null) {
                scrollToNews()
                val dragIndex = this.dragIndex
                this.dragIndex = -1
                if (dragIndex == -1) {
                    return@Runnable
                }
                gridView?.post { scrollToPositionStep(dragIndex) }
            }
        }
    }

    private fun scrollGridStep(scrollFirst: Boolean, toTop: Boolean) {
        val gridManager = this.gridManager
        if (gridManager == null) return
        val recyclerView = this.gridView ?: return
        if (scrollFirst) {
            this.gridManager?.scrollToPosition(if (toTop) 0 else gridManager.itemCount - 1)
            return
        }
        var height = recyclerView.height - MainApp.dp48
        if (toTop) {
            height = -height
        }
        val scrollAnim = ZtwoSettings.scrollAnim.value
        val gridView = this.gridView
        if (scrollAnim) {
            gridView?.smoothScrollBy(0, height)
        } else {
            gridView?.scrollBy(0, height)
        }
    }

    internal fun dragScroll() {
        val dragIndex = this.dragIndex
        this.dragIndex = -1
        if (dragIndex == -1) return
        val managerGrid = gridManager ?: return
        managerGrid.scrollToPosition(dragIndex)
    }

    private fun invalidateTask() {
        if (uiHandler == null) {
            return
        }
        invalidate()
    }

    private fun notifyShownNow() {
        notifyShown(onStartPage)
    }

    private fun scheduleScrollTask(): Runnable {
        fun applyListStep(items: ArrayList<QuickAdapter.QuickItem?>?): Runnable {
            return Runnable {
                if (itemAdapter == null) {
                    return@Runnable
                }
                scheduleScroll()
                itemAdapter?.applyList(items, true)
                newsChanged = true
                setButtonView(false)
                if (newsUseShown) {
                    newsUseShown = false
                    if (ZtwoSettings.newsUse.value) {
                        loadNews(false)
                    }
                }
                scrollToTopItem()
                layoutPending = false
            }
        }
        return Runnable {
            val quickItems: ArrayList<QuickAdapter.QuickItem?>? = loadItems(ctx, true, !ZtwoSettings.newsUse.value, firstLoad)
            firstLoad = false
            updatePending = false
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(applyListStep(quickItems))
        }
    }

    internal inner class CloseDeleteDialogTask : Runnable {

        private fun closeDeleteDialogStep(checked: Boolean): Runnable {
            return Runnable {
                val quickViewListener = this@QuickView.quickListener
                quickViewListener?.closeDeleteDialog()
                if (itemAdapter == null) {
                    return@Runnable
                }
                if (checked) {
                    showToast(ctx, AppR.string.deleted)
                    setButtonView(false)
                    val quickListener = this@QuickView.quickListener
                    quickListener?.loadSearchItems()
                }
                if (!exitEditMode() && itemAdapter != null) {
                    scheduleScroll()
                    itemAdapter?.notifyDataSetChanged()
                }
                loadPending = false
            }
        }

        override fun run() {
            val quickAdapter = itemAdapter ?: return
            val deleted = quickAdapter.deleteChecked(null)
            val handler = uiHandler ?: return
            handler.post(closeDeleteDialogStep(deleted))
        }
    }

    private fun reloadItemsTask(): Runnable {
        fun applyEditListStep(items2: ArrayList<QuickAdapter.QuickItem?>?) {
            val editIndex = this.editIndex
            if (itemAdapter == null || controlPanel == null) {
                return
            }
            scheduleScroll()
            itemAdapter?.applyList(items2, false)
            newsChanged = true
            setQuickEditMode(editIndex)
            itemAdapter?.let { adapter -> controlPanel?.setCount(adapter.checkedCount(), adapter.bookCount()) }
            newsPending = false
        }
        return Runnable {
            val quickItems: ArrayList<QuickAdapter.QuickItem?>? = loadItems(ctx, true, true, firstLoad)
            firstLoad = false
            controlPending = false
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { applyEditListStep(quickItems) }
        }
    }

    internal fun updateHeaderFooterTask(): Runnable {
        return Runnable {
            val adapter = itemAdapter
            if (adapter == null) {
                return@Runnable
            }
            var stamp = newsTime
            val cacheStamp = DataNews.instance(ctx).loadedAt
            if (adapter.appContext != null) {
                adapter.updateHeaderFooter()
                if (ZtwoSettings.newsUse.value || !ZtwoSettings.newsAllow.value) {
                    adapter.newsLoading = true
                    val shown = adapter.newsItems
                    if (shown == null || shown.size <= 2) {
                        val placeholders: ArrayList<QuickAdapter.QuickItem?> = ArrayList()
                        val types = intArrayOf(5, 6, 8)
                        for (newsIndex in types.indices) {
                            val item = QuickItem()
                            item.itemKind = types[newsIndex]
                            item.newsIndex = newsIndex
                            placeholders.add(item)
                        }
                        stamp = DataNews.instance(adapter.appContext).setItems(placeholders)
                        adapter.applyNewsList(placeholders, true)
                    } else {
                        if (stamp != cacheStamp) {
                            adapter.applyNewsList(DataNews.instance(adapter.appContext).items, true)
                        } else {
                            adapter.checkNewsHead(adapter.newsItems)
                            if (adapter.newsHeadOnly && adapter.newsDragPos != -1) {
                                val holder: QuickHolder? = adapter.rowAt(adapter.newsDragPos)
                                if (holder != null && holder.bar != null) {
                                    adapter.styleNotice(holder)
                                }
                            }
                        }
                        stamp = cacheStamp
                    }
                } else {
                    val placeholder: ArrayList<QuickAdapter.QuickItem?> = ArrayList()
                    val item = QuickItem()
                    item.itemKind = 4
                    item.newsIndex = 0
                    placeholder.add(item)
                    stamp = DataNews.instance(adapter.appContext).setItems(placeholder)
                    adapter.applyNewsList(placeholder, true)
                }
            }
            newsTime = stamp
        }
    }

    private fun quickMenuNotiClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (quickListener == null) {
                    return
                }
                quickListener?.showSettingsMenu(view)
            }
        }
    }

    private fun clearScrollPending() {
        scrollPending = false
    }

    internal inner class ScrollPageStep : TabGridListener {
        override fun onChanged() {
            quickListener?.scrollPage()
        }
    }

    private fun updateHeaderHeightStep(): ImageSizeListener {
        return object : ImageSizeListener {
            override fun onSize(view: View?, width: Int, height: Int) {
                val quickDown = this@QuickView.quickDown
                if (!quickDown) return
                val quickAdapter = itemAdapter ?: return
                quickAdapter.updateHeaderHeight(availableHeight(height), quickDown)
                if (quickAdapter.itemCount == 0) {
                    return
                }
                scheduleScroll()
                itemAdapter?.notifyDataSetChanged()
                scrollToTopItem()
            }
        }
    }

    /** The grid scrolled: remember whether it left its top, and tell the listener (news mode). */
    private fun onGridScrolled(scrolled: Boolean) {
        scrollState = if (scrolled) 1 else 0
        gridScrolled = scrolled
        val quickViewListener: QuickViewListener? = if (ZtwoSettings.newsUse.value && onStartPage) quickListener else null
        quickViewListener?.refreshUpButton()
    }

    internal fun consumeCoverClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    interface QuickViewListener {
        fun isBarUpdatePending(): Boolean

        fun isLandscape(): Boolean

        fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean)

        fun hasTransNews(): Boolean

        fun openNewsItem(quickItem: QuickItem?)

        fun webBody(): MyWebBody?

        fun onPull(x: Float, y: Float, action: Int): Boolean

        fun newsListType(): Int

        fun setQuickMode(enabled: Boolean)

        fun closeDeleteDialog()

        fun runQuickAction2()

        fun showEditDialog(quickItem: QuickItem?)

        fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?)

        fun showDeleteDialog(quickItem: QuickItem?, position: Int)

        fun openFolder(type: Int, left: Int, top: Int, path: String?, color: Int)

        fun isAddingTab(): Boolean

        fun addRssButton()

        fun showSettingsMenu(view: View?)

        fun openSearchSource(type: Int, url: String?)

        fun refreshUpButton()

        fun loadSearchItems()

        fun scrollPage()

        fun hasNews(): Boolean

        fun loadNews()
    }

    var newsProgress: Int

        get() {
            val quickViewListener = quickListener ?: return 0
            return quickViewListener.newsListType()
        }
        set(i) {
            if (this.itemAdapter == null || !isDragging()) {
                return
            }
            val quickAdapter = this.itemAdapter ?: return
            if (i == 0) {
                return
            }
            val bar: MyProgressBar = quickAdapter.rowAt(quickAdapter.newsDragPos)?.bar ?: return
            bar.stepQuick(this, i)
        }

    fun setButtonView(showEmpty: Boolean) {
        val quickAdapter = itemAdapter
        if (quickAdapter == null) return
        val buttonImage = settingsButton ?: return
        buttonImage.setVisibility(if (onStartPage) View.VISIBLE else View.GONE)
        if (quickAdapter.editMode) {
            settingsButton?.setEnabled(false)
            return
        }
        applyButtonColors()
        settingsButton?.setEnabled(true)
        if (SyncSettings.secretMode.value && showEmpty && quickAdapter.bookCount() == 0) {
            showToast(ctx, AppR.string.import_no_quick)
        }
    }

    fun scheduleScroll() {
        scrollPending = true
        postDelayed(Runnable { clearScrollPending() }, 200L)
    }

    fun applyButtonColors() {
        if (this.settingsButton == null) {
            return
        }
        if (!ColorUtil.isDarkBars(onStartPage)) {
            val darkUi = AppState.darkUi
            val settingsButton = this.settingsButton
            if (darkUi) {
                settingsButton?.setImageResource(AppR.drawable.outline_more_vert_dark_24)
                this.settingsButton?.setMaxAlpha(0.7f)
                this.settingsButton?.applyColors(0, 0xFF3F3F3F.toInt())
                return
            } else {
                settingsButton?.setImageResource(AppR.drawable.outline_more_vert_black_24)
                this.settingsButton?.setMaxAlpha(1.0f)
                this.settingsButton?.applyColors(0, 0xFFE0E0E0.toInt())
                return
            }
        }
        // on a background picture the button sits on a round glass so it stays visible on any photo; the same glass
        // as the start-page tiles (2026-12-02, was a solid black / white disc)
        if (AppState.darkUi || BrowserSettings.darkHome.value) {
            this.settingsButton?.setImageResource(AppR.drawable.outline_more_vert_dark_24)
            this.settingsButton?.setMaxAlpha(0.7f)
            this.settingsButton?.applyFillRadius(MainApp.dp8.toFloat(), true)
            this.settingsButton?.applyColors(0x99101317.toInt(), 0xA1757575.toInt())
            return
        }
        this.settingsButton?.setImageResource(AppR.drawable.outline_more_vert_black_24)
        this.settingsButton?.setMaxAlpha(0.7f)
        this.settingsButton?.applyFillRadius(MainApp.dp8.toFloat(), true)
        this.settingsButton?.applyColors(0xB3FFFFFF.toInt(), 0xA1757575.toInt())
    }

    fun refreshGrid(newsUse: Boolean, newsTitle: Boolean) {
        if (gridManager == null) return
        val recyclerView = gridView ?: return
        recyclerView.post { scrollGridStep(newsTitle, newsUse) }
    }

    fun applySettings() {
        if (gridView == null) {
            return
        }
        clearPending()
        val newsAllow = ZtwoSettings.newsAllow.value
        val context = ctx
        if (newsAllow && ZtwoSettings.newsUse.value && onStartPage) {
            ZtwoSettings.edit(context) { set(ZtwoSettings.newsAllow, false) }
        }
        if (portColumns != ZtriSettings.quickPort.value || landColumns != ZtriSettings.quickLand.value || quickSmallState != PdfSettings.quickSmall.value || quickPlusState != ZtriSettings.quickPlus.value || quickDown != isQuickDown() || topOffset != availableHeight(
                0
            )
        ) {
            applyLayout()
        }
        if (quickUseState != ZtriSettings.quickUse.value) {
            notifyShown(onStartPage)
        }
        val newsUse = ZtwoSettings.newsUse.value
        val newsTitle = newsUse && ZtwoSettings.newsTitle.value
        val pageUrl = if (newsTitle) ZtwoSettings.newsPick.value else ""
        if (newsUseState && !newsUse && onStartPage) {
            ch.opumlabs.opumbrowser.glide.ThumbLoader.stopAll()
        }
        if (newsUseState != ZtwoSettings.newsUse.value || newsLangState != ZtwoSettings.newsLang.value || newsPickOn != newsTitle || !MainUtil.sameObject(newsPickState, pageUrl) || !MainUtil.sameObject(
                newsUrlState,
                ZtwoSettings.newsUrl.value
            ) || newsTime != DataNews.instance(context).loadedAt
        ) {
            applyNewsChange(false)
        } else if (ZtwoSettings.newsUse.value && onStartPage && newsTime != 0L && System.currentTimeMillis() > newsTime + 1800000) {
            loadNews(true)
        }
        if (ZtwoSettings.newsUse.value && onStartPage && !newsUseShown) {
            val quickViewListener = quickListener
            if (!(if (quickViewListener == null) false else quickViewListener.hasNews()) && !hasNews(
                    DataNews.instance(
                        context
                    ).items
                )
            ) {
                loadNews(true)
            }
        }
        setVisibility(View.VISIBLE)
        editing = false
        onNewsResume()
    }

    fun addItem(path: String?, status: Int, type: Int, stringExtra: String?) {
        val quickAdapter = itemAdapter ?: return
        quickAdapter.insertItem(path, status, type, stringExtra)
        setButtonView(false)
    }

    fun updateQuickUse() {
        if (!isQuickDown()) return
        val quickAdapter = itemAdapter ?: return
        if (quickUseState == ZtriSettings.quickUse.value && newsUseState == ZtwoSettings.newsUse.value) {
            return
        }
        quickAdapter.updateHeaderHeight(availableHeight((gridView ?: return).height), true)
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        val pullEnabled: Boolean
        if (isBusy()) {
            if (event != null) {
                val actionMasked = event.actionMasked
                if (actionMasked == MotionEvent.ACTION_DOWN) {
                    if (backPressTime == 0L) {
                        backPressTime = System.currentTimeMillis()
                        return true
                    }
                } else if ((actionMasked == MotionEvent.ACTION_UP || actionMasked == MotionEvent.ACTION_CANCEL) && System.currentTimeMillis() - backPressTime > 500) {
                    clearPending()
                }
            }
            return true
        }
        backPressTime = 0L
        if (!ZoneSettings.pullRefresh.value || !onStartPage) {
            return super.dispatchTouchEvent(event)
        }
        if (loading || quickListener == null) return super.dispatchTouchEvent(event)
        val quickAdapter = itemAdapter ?: return super.dispatchTouchEvent(event)
        if (quickAdapter.editMode) return super.dispatchTouchEvent(event)
        if (event == null) {
            return false
        }
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_DOWN) {
            val quickDown = this.quickDown
            val gridScrolled = this.gridScrolled
            if (!quickDown) {
                pullEnabled = true xor gridScrolled
                this.pullEnabled = pullEnabled
            } else if (gridScrolled) {
                this.pullEnabled = false
                pullEnabled = false
            } else {
                pullEnabled = scrollState == 0
                this.pullEnabled = pullEnabled
            }
            if (pullEnabled && !BrowserSettings.showStatus.value && event.y < MainApp.dp16) {
                this.pullEnabled = false
            }
        } else if (actionMasked == MotionEvent.ACTION_UP) {
            if (canPullRefresh()) {
                quickListener?.onPull(event.x, event.y, actionMasked)
            }
            this.pullEnabled = false
        } else if (actionMasked != MotionEvent.ACTION_MOVE) {
            if (actionMasked == MotionEvent.ACTION_CANCEL) {
                if (canPullRefresh()) {
                    quickListener?.onPull(event.x, event.y, actionMasked)
                }
                this.pullEnabled = false
            } else if (actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                if (canPullRefresh()) {
                    quickListener?.onPull(0.0f, 0.0f, 3)
                }
                this.pullEnabled = false
            }
        } else if (this.gridScrolled) {
            if (canPullRefresh()) {
                quickListener?.onPull(0.0f, 0.0f, 3)
            }
            this.pullEnabled = false
        } else if (canPullRefresh() && quickListener?.onPull(event.x, event.y, actionMasked) == true) {
            gridView?.setPullDown(true)
        }
        return super.dispatchTouchEvent(event)
    }

    fun applyColumns(landscape: Boolean) {
        val gridManager = this.gridManager ?: return
        val spanCount = if (landscape) landColumns else portColumns
        if (spanCount == 0 || gridManager.spanCount == spanCount) {
            return
        }
        gridManager.spanCount = spanCount
    }

    fun applyLayout() {
        if (itemAdapter == null) {
            return
        }
        var portColumns = ZtriSettings.quickPort.value
        var landColumns = 5
        if (portColumns == 0) {
            ZtriSettings.editLocal { set(ZtriSettings.quickPort, 5) }
            portColumns = 5
        }
        val quickLand = ZtriSettings.quickLand.value
        if (quickLand == 0) {
            ZtriSettings.editLocal { set(ZtriSettings.quickLand, 5) }
        } else {
            landColumns = quickLand
        }
        this.portColumns = portColumns
        this.landColumns = landColumns
        quickSmallState = PdfSettings.quickSmall.value
        quickPlusState = ZtriSettings.quickPlus.value
        quickDown = isQuickDown()
        topOffset = availableHeight(0)
        val quickViewListener = quickListener
        applyColumns(if (quickViewListener == null) isLandscape(ctx) else quickViewListener.isLandscape())
        gridView?.let { grid -> itemAdapter?.updateHeaderHeight(availableHeight(grid.height), quickDown) }
        itemAdapter?.updatePlusItem()
        scheduleScroll()
        itemAdapter?.notifyDataSetChanged()
    }

    val transPos: Int
        get() {
            val quickAdapter = this.itemAdapter
            val rows = quickAdapter?.host ?: return 0
            return rows.firstVisible()
        }

    fun scrollToTopItem() {
        if (!scrollTopPending) return
        val quickAdapter = itemAdapter ?: return
        if (quickAdapter.itemCount == 0 || quickAdapter.headerSize() - 1 <= 0) return
        scrollTopPending = false
        gridView?.post(scrollToPositionTask())
    }

    fun loadItems(): Boolean {
        if (itemAdapter == null) {
            return false
        }
        loadPending = true
        runInBackground(CloseDeleteDialogTask())
        return true
    }

    fun availableHeight(height: Int): Int {
        var height = height
        if (!onStartPage) {
            return height
        }
        if (!BrowserSettings.fixTop.value) {
            height -= topBarHeight()
        }
        return if (!BrowserSettings.fixBot.value) height - ScreenUtil.bottomInsetTotal() else height
    }

    fun clearPending() {
        backPressTime = 0L
        scrollPending = false
        layoutPending = false
        newsPending = false
        editPending = false
        itemPending = false
        loadPending = false
    }

    fun setupView() {
        if (settingsButton == null || gridView == null) {
            return
        }
        uiHandler = Handler(Looper.getMainLooper())
        var portColumns = ZtriSettings.quickPort.value
        if (portColumns == 0) {
            ZtriSettings.editLocal { set(ZtriSettings.quickPort, 5) }
            portColumns = 5
        }
        var landColumns = ZtriSettings.quickLand.value
        if (landColumns == 0) {
            ZtriSettings.editLocal { set(ZtriSettings.quickLand, 5) }
            landColumns = 5
        }
        quickUseState = ZtriSettings.quickUse.value
        this.portColumns = portColumns
        this.landColumns = landColumns
        quickSmallState = PdfSettings.quickSmall.value
        quickPlusState = ZtriSettings.quickPlus.value
        quickDown = isQuickDown()
        topOffset = availableHeight(0)
        scrollTopPending = quickDown
        dragIndex = -1
        val newsUseState = ZtwoSettings.newsUse.value
        this.newsUseState = newsUseState
        newsUrlState = ZtwoSettings.newsUrl.value
        newsLangState = ZtwoSettings.newsLang.value
        val newsPickOn = newsUseState && ZtwoSettings.newsTitle.value
        this.newsPickOn = newsPickOn
        newsPickState = if (newsPickOn) ZtwoSettings.newsPick.value else ""
        setColor(false)
        setOnClickListener(noOpClick())
        settingsButton?.setOnClickListener(quickMenuNotiClick())
        val quickViewListener = quickListener
        val columns =
            if (quickViewListener?.isLandscape() ?: isLandscape(ctx)) this.landColumns else this.portColumns
        val grid = gridView ?: return
        gridManager = grid
        grid.spanCount = if (columns != 0) columns else 5
        scheduleScroll()
        val onStartPage = this.onStartPage
        val quickAdapter =
            QuickAdapter(ctx, if (onStartPage) 0 else 3, onStartPage, exitEditModeStep())
        itemAdapter = quickAdapter
        quickAdapter.tabListener = ScrollPageStep()
        quickAdapter.homeListener = homeListener
        val dragListener = saveOrderStep()
        grid.setDragListener(dragListener)
        itemAdapter?.updateHeaderHeight(availableHeight(grid.height), quickDown)
        grid.setSizeListener(updateHeaderHeightStep())
        grid.setAdapter(itemAdapter)
        grid.setOnScrolled { scrolled -> onGridScrolled(scrolled) }
    }

    fun refresh() {
        if (onStartPage) {
            itemAdapter?.refreshHomeBooks()
            newsUseShown = ZtwoSettings.newsUse.value
            applySettings()
            notifyShown(onStartPage)
            return
        }
        val quickControl = editControl
        editControl = null
        if (quickControl == null || itemAdapter == null) return
        val buttonImage = settingsButton ?: return
        controlPanel = quickControl
        buttonImage.setVisibility(View.GONE)
        if (controlPending) {
            return
        }
        controlPending = true
        newsPending = true
        runInBackground(reloadItemsTask())
    }

    fun createButton() {
        val context = ctx ?: return
        val settingsButton = IconButton(context)
        settingsButton.label = context.getString(AppR.string.more_options)
        val quickViewSet = AppR.id.quick_view_set
        settingsButton.id = quickViewSet
        // the start page's menu (⋮) in the top right corner (was a ▾ at the top left)
        val buttonParams = LayoutParams(MainApp.dp48, MainApp.dp40)
        buttonParams.addRule(ALIGN_PARENT_END)
        addView(settingsButton, buttonParams)
        val recyclerView = QuickGridView(context)
        val left = MainApp.dp8
        recyclerView.setPadding(left, 0, left, 0)
        recyclerView.applyRound(true, true)
        addView(recyclerView, ch.opumlabs.opumbrowser.outline.LegacyViews.relativeParams(MATCH_PARENT, MATCH_PARENT, RelativeLayout.BELOW, quickViewSet))
        this.settingsButton = settingsButton
        gridView = recyclerView
    }

    fun isBusy(): Boolean {
        return scrollPending || layoutPending || newsPending || editPending || itemPending || loadPending
    }

    fun isQuickDown(): Boolean {
        return ZtwoSettings.quickDown.value && onStartPage
    }

    /** The glass look's blurred picture behind the news page; made on first use. */
    private var newsGlass: GlassPictureDrawable? = null

    /** The news page is open on the start page's picture with the glass look: its background is the blurred picture. */
    private fun newsBackdropOn(): Boolean =
        onStartPage && isDarkMode() && ch.opumlabs.opumbrowser.main.Glass.on() && itemAdapter?.newsPage == true

    /** Draws or takes away the news page's blurred picture when the news page opens or closes. */
    fun applyNewsBackdrop() = invalidate()

    /**
     * The news page's blurred picture is drawn here, under the list, and never set as the background: swapping the
     * background left the start page black after the news page closed while a debugger slowed the app (2026-12-03).
     */
    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (newsBackdropOn() && width > 0 && height > 0) {
            val glass = newsGlass ?: GlassPictureDrawable(this).also { newsGlass = it }
            glass.setBounds(0, 0, width, height)
            glass.draw(canvas)
        }
        super.dispatchDraw(canvas)
    }

    fun setColor(night: Boolean) {
        if (gridView != null) {
            if (onStartPage) {
                if (isDarkMode()) {
                    setBackgroundColor(0)
                } else if (AppState.darkUi) {
                    setBackgroundColor(0xFF000000.toInt())
                } else {
                    setBackgroundColor(Color.WHITE)
                }
            } else if (AppState.darkUi) {
                setBackgroundColor(0xFF212121.toInt())
            } else {
                setBackgroundColor(Color.WHITE)
            }
            applyButtonColors()
            if (!night) return
            val quickAdapter = itemAdapter ?: return
            quickAdapter.darkState = onStartPage
            scheduleScroll()
            itemAdapter?.notifyDataSetChanged()
        }
    }

    fun setQuickControl(quickControl: QuickControl?) {
        controlPanel = quickControl
        val quickAdapter = itemAdapter
        if (quickAdapter == null || quickControl == null) {
            return
        }
        quickControl.setCount(quickAdapter.checkedCount(), quickAdapter.bookCount())
    }

    fun setQuickSearch(enabled: Boolean) {
        if (uiHandler == null || !enabled) {
            return
        }
        exitEditMode()
    }

    fun setTransLoaded(isOk: Boolean) {
        val quickAdapter = itemAdapter ?: return
        quickAdapter.refreshNewsRange()
        if (isOk || !quickAdapter.newsPending) {
            return
        }
        quickAdapter.newsPending = false
        quickAdapter.checkNewsChange(quickAdapter.newsItems)
    }

    fun notifyShown(onStartPage: Boolean) {
        if (paused || itemAdapter == null) return
        val quickViewListener = quickListener ?: return
        if (onStartPage) {
            if (refreshPending) {
                refreshPending = false
                refreshed = false
                uiHandler?.let { handler ->
                    handler.post { invalidateTask() }
                    return
                }
                return
            }
            if (quickViewListener.isAddingTab()) {
                refreshPending = false
                refreshed = true
                return
            }
        }
        refreshPending = false
        refreshed = false
        if (this.onStartPage && quickListener?.isBarUpdatePending() == true) {
            uiHandler?.let { handler ->
                handler.postDelayed(Runnable { notifyShownNow() }, 200L)
                return
            }
            return
        }
        updateQuickUse()
        val quickUseState = ZtriSettings.quickUse.value
        this.quickUseState = quickUseState
        if (quickUseState) {
            if (updatePending) {
                return
            }
            updatePending = true
            layoutPending = true
            runInBackground(scheduleScrollTask())
            return
        }
        updatePending = false
        if (itemAdapter != null) {
            scheduleScroll()
            itemAdapter?.applyList(null, true)
            newsChanged = true
            setButtonView(false)
            if (newsUseShown) {
                newsUseShown = false
                if (ZtwoSettings.newsUse.value) {
                    loadNews(false)
                }
            }
        }
    }

    fun isDragging(): Boolean {
        val quickAdapter = itemAdapter
        val listener = quickListener
        if (quickAdapter != null && listener != null && !isBusy() && !listener.isBarUpdatePending()) {
            if (quickAdapter.newsHeadOnly && quickAdapter.newsDragPos != -1) {
                return true
            }
        }
        return false
    }

    fun canPullRefresh(): Boolean {
        return pullEnabled && ZoneSettings.pullRefresh.value && quickListener != null
    }

    fun releaseView() {
        rssJob?.cancel()
        if (ZtwoSettings.newsUse.value && onStartPage) {
            ch.opumlabs.opumbrowser.glide.ThumbLoader.stopAll()
        }
        this.settingsButton?.let { settingsButton ->
            settingsButton.release()
            this.settingsButton = null
        }
        this.gridView?.let { gridView ->
            gridView.release()
            this.gridView = null
        }
        itemAdapter?.let { quickAdapter ->
            quickAdapter.release()
            itemAdapter = null
        }
        this.loadCover?.let { loadCover ->
            loadCover.release()
            this.loadCover = null
        }
        clearHandler(uiHandler)
        uiHandler = null
        quickListener = null
        gridManager = null
        controlPanel = null
        newsUrlState = null
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(ctx, runnable)
    }

    /** The strip's taps (news page, a bookmark, the bookmark list). */
    private val homeListener = object : QuickAdapter.HomeListener {
        override fun openNews() = openNewsPage()

        override fun closeNews() = closeNewsPage()

        override fun selectTab(index: Int) {
            val key = newsTabs().getOrNull(index)?.first ?: return
            showNewsTab(key)
        }

        override fun addFeed() {
            if (itemAdapter?.newsPage != true) return
            RssFeedsDialog(ctx) {
                // a new feed: show "My feeds" (or stay on the feed's own tab) and read again
                val adapter = itemAdapter ?: return@RssFeedsDialog
                // (a removed feed's tab falls back to the first tab; the changed list is read again: stale)
                showNewsTab(if (!adapter.rssPage) TAB_ALL else (adapter.rssFilter ?: TAB_ALL))
            }
        }

        override fun openBook(path: String) {
            if (loading || editing) return
            quickListener?.openSearchSource(0, UrlExtract.normalizeUrl(null, path))
        }

        override fun openAllBooks() {
            if (loading || editing) return
            webActivity()?.runMenuItem(null, 29)
        }
    }

    internal fun webActivity(): ch.opumlabs.opumbrowser.web.WebViewActivity? {
        var c: Context? = ctx
        while (c is android.content.ContextWrapper) {
            if (c is ch.opumlabs.opumbrowser.web.WebViewActivity) return c
            c = c.baseContext
        }
        return null
    }

    /** True while the news page is shown instead of the start page. */
    val newsPageOpen: Boolean get() = this.itemAdapter?.newsPage == true

    internal var rssJob: kotlinx.coroutines.Job? = null
    internal val rssScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())

    fun handleBack(): Boolean {
        if (gridView == null || getVisibility() != View.VISIBLE) {
            return false
        }
        if (itemAdapter?.newsPage == true && !isBusy()) {
            closeNewsPage()
            return true
        }
        if (!isBusy()) {
            backPressTime = 0L
            return exitEditMode()
        }
        if (backPressTime == 0L) {
            backPressTime = System.currentTimeMillis()
            return true
        }
        if (System.currentTimeMillis() - backPressTime <= 500) {
            return true
        }
        clearPending()
        return true
    }

    companion object {
        /** News page tab keys (a feed's tab is its address). */
        const val TAB_TOP = "top"
        const val TAB_ALL = "all"

        val topics: Array<String?> = arrayOf<String?>(
            "HEADLINE",
            "WORLD",
            "NATION",
            "BUSINESS",
            "TECHNOLOGY",
            "ENTERTAINMENT",
            "SPORTS",
            "SCIENCE",
            "HEALTH"
        )

        /**
         * Google News locale parameters ("hl=..&gl=..&ceid=..") from `locales`: the chosen one
         * (ZtwoSettings.newsLang.value), else the device language + country (saved as the choice), else English/US.
         */
        @JvmStatic
        fun newsLocale(context: Context?, locales: Array<String>?): String? {
            if (locales == null) {
                return "en-US&gl=US&ceid=US:en"
            }
            var index = ZtwoSettings.newsLang.value
            if (index < 0 || index >= locales.size) {
                index = -1
                val locale: Locale? = MainApp.currentLocale()
                if (locale != null) {
                    val language = locale.language
                    val country = locale.country
                    if (!language.isNullOrEmpty() && !country.isNullOrEmpty()) {
                        for (i in locales.indices) {
                            val entry = locales[i]
                            if (entry.startsWith(language) && entry.startsWith(
                                    country,
                                    entry.lastIndexOf('=') + 1
                                )
                            ) {
                                index = i
                                break
                            }
                        }
                    }
                }
                if (index == -1) {
                    index = 27
                }
                if (ZtwoSettings.newsLang.value != index) {
                    ZtwoSettings.edit(context) { set(ZtwoSettings.newsLang, index) }
                }
            }
            return if (index < locales.size) locales[index] else "en-US&gl=US&ceid=US:en"
        }

        @JvmStatic
        fun hasNews(list: List<QuickItem?>?): Boolean = list?.any { it != null && it.itemKind == 7 } == true

        @JvmStatic
        fun isCustomNewsUrl(): Boolean {
            if (ZtwoSettings.newsUrl.value.isNullOrEmpty()) {
                return false
            }
            return "https://news.google.com/rss" != ZtwoSettings.newsUrl.value
        }
    }
}
