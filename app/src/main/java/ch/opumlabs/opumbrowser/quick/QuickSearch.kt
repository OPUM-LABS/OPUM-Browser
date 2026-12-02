package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.Background
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.widget.NestedScrollView
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.loadItems
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.MainUtil.hasClipboard
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkBars
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickListener
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickRcntListener
import ch.opumlabs.opumbrowser.ui.browser.IconButton
import ch.opumlabs.opumbrowser.ui.browser.ClipRow
import ch.opumlabs.opumbrowser.ui.browser.ClipRow.MyClipListener
import ch.opumlabs.opumbrowser.view.MyManagerLinear
import ch.opumlabs.opumbrowser.view.PopMenuItem
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import ch.opumlabs.opumbrowser.view.MyPopupMenu.MyPopupListener
import ch.opumlabs.opumbrowser.view.MyRecyclerView
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebSearchAdapter
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import kotlin.math.abs
import ch.opumlabs.opumbrowser.main.ColorUtil

class QuickSearch(context: Context) : FrameLayout(context) {
    var padKeyboard: Int = 0
    var outlineTop: Boolean = false
    var outlineBottom: Boolean = false
    var autoList: MyRecyclerView? = null
    private var autoAdapter: WebSearchAdapter? = null
    var autoManager: MyManagerLinear? = null
    var padLeft: Int = 0
    var padRight: Int = 0
    var padBottom: Int = 0
    var padTop: Int = 0
    var outPadBottom: Int = 0
    var recentAll: Boolean = false
    var loading: Boolean = false
    var recentLoaded: Boolean = false
    var busy: Boolean = false
    var layoutPending: Boolean = false
    var busyShown: Boolean = false
    var busyFade: Boolean = false
    var refreshPending: Boolean = false
    var searchMenu: MyPopupMenu? = null
    var touchMoved: Boolean = false
    var touchX: Float = 0f
    var touchY: Float = 0f
    var shortcutList: ArrayList<QuickAdapter.QuickItem?>? = null
    var ownerActivity: WebViewActivity? = null
    var recentList: MutableList<SearchItem?>? = null
    var dataActivity: WebViewActivity? = null
    var clipShown: Boolean = false
    var gridShown: Boolean = false
    var darkState: Boolean = false
    var darkModeState: Boolean = false
    var darkHomeState: Boolean = false
    var darkUiState: Boolean = false
    var reversed: Boolean = false
    var columns: Int = 0
    var quickSmallState: Boolean = false
    var quickPlusState: Boolean = false
    var clipShownState: Boolean = false
    var landscapeState: Boolean = false
    var searchListener: QuickSearchListener? = null
    var scrollView: NestedScrollView? = null
    var body: LinearLayout? = null
    var editButton: IconButton? = null
    var clipHolder: LinearLayout? = null
    var clipView: ClipRow? = null
    var shortcutGrid: QuickGridView? = null
    var gridAdapter: QuickAdapter? = null
    var recentGrid: QuickGridView? = null
    var scrollTop: Boolean = false
    var scrollBottom: Boolean = false

    private fun closeSearchClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val quickSearchListener = this@QuickSearch.searchListener
                quickSearchListener?.onClose()
            }
        }
    }

    internal inner class PanelOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            val dp16Px = MainApp.dp16
            val quickSearch = this@QuickSearch
            val outlineTop = quickSearch.outlineTop
            if (outlineTop && quickSearch.outlineBottom) {
                outline.setRoundRect(0, 0, view.width, view.height, dp16Px.toFloat())
            } else if (outlineTop) {
                outline.setRoundRect(0, 0, view.width, view.height + dp16Px, dp16Px.toFloat())
            } else if (quickSearch.outlineBottom) {
                outline.setRoundRect(0, -dp16Px, view.width, view.height, dp16Px.toFloat())
            }
        }
    }

    private fun updatePlusItemTask(): Runnable {
        fun updatePlusItemStep(): Runnable {
            fun gridHeightStep(): Runnable {
                fun colorsStep(): Runnable {
                    fun paddingStep(): Runnable {
                        fun columnsStep(): Runnable {
                            fun plusItem() {
                                gridAdapter?.let { quickAdapter ->
                                    quickAdapter.darkState = darkState
                                    quickAdapter.reversed = reversed
                                    quickAdapter.updatePlusItem()
                                    gridAdapter?.notifyDataSetChanged()
                                }
                                val autoList = this.autoList
                                val webSearchAdapter: WebSearchAdapter? = if (autoList != null && autoList.visibility == View.VISIBLE) autoAdapter else null
                                if (autoList != null && autoList.visibility == View.VISIBLE && webSearchAdapter != null) {
                                    webSearchAdapter.notifyDataSetChanged()
                                }
                                refreshPending = true
                                refreshLater()
                            }
                            return Runnable {
                                val columns: Int = columnsFor(isLandscapeNow())
                                this.columns = columns
                                val grid: QuickGridView? = if (ZtriSettings.qckSchType.value == 1) recentGrid else null
                                if (grid != null && grid.spanCount != columns) grid.spanCount = columns
                                post { plusItem() }
                            }
                        }
                        return Runnable {
                            updateBodyPadding()
                            post(columnsStep())
                        }
                    }
                    return Runnable {
                        applyColors()
                        post(paddingStep())
                    }
                }
                return Runnable {
                    updateGridHeight()
                    post(colorsStep())
                }
            }
            return Runnable {
                placeClip()
                post(gridHeightStep())
            }
        }
        return Runnable {
            placeEditButton()
            post(updatePlusItemStep())
        }
    }

    private fun updateBodyPaddingNow() {
        if (body == null) {
            return
        }
        updateBodyPadding()
        refreshPending = true
        refreshLater()
    }

    private fun scrollShortcutsTask(): Runnable {
        fun showShortcutsStep(): Runnable {
            fun focusShortcuts() {
                val shortcutGrid = this.shortcutGrid ?: return
                shortcutGrid.setFocusable(true)
                this.shortcutGrid?.requestLayout()
            }
            return Runnable {
                val linearLayout = body
                if (linearLayout == null) {
                    return@Runnable
                }
                linearLayout.setVisibility(View.VISIBLE)
                post { focusShortcuts() }
            }
        }
        return Runnable {
            val reload: Boolean
            if (gridAdapter != null) {
                if (ZtriSettings.qckSchType.value != 2) {
                    reload = false
                } else {
                    reload = if (!recentLoaded) true else DataBookRecent.instance(dataActivity).reloadNeeded
                }
                if (reload) {
                    DataBookRecent.instance(dataActivity).reloadNeeded = false
                    if ((gridAdapter?.itemCount ?: 0) >= 2) {
                        this.shortcutGrid?.setFocusable(false)
                        scrollView?.fullScroll(if (reversed) 130 else 33)
                    }
                }
            }
            post(showShortcutsStep())
        }
    }

    private fun relayoutNow() {
        itemList
        layoutPending = true
        relayout()
    }

    private fun updateHeaderFooterTask(): Runnable {
        return Runnable {
            val shortcutList = this.shortcutList
            val list = recentList
            this.shortcutList = null
            recentList = null
            if (shortcutGrid == null) {
                return@Runnable
            }
            gridAdapter?.let { quickAdapter ->
                quickAdapter.darkState = darkState
                quickAdapter.reversed = reversed
                if (ZtriSettings.qckSchType.value == 2) {
                    quickAdapter.recentMode = true
                    quickAdapter.listLoader?.clearQueue()
                    quickAdapter.updateHeaderFooter()
                    quickAdapter.recentItems = list
                    quickAdapter.items = null
                    quickAdapter.notifyDataSetChanged()
                } else {
                    quickAdapter.applyList(shortcutList, false)
                }
            }
            post(updateBodyPaddingLaterTask())
        }
    }

    private fun checkClipboard() {
        val hasClip = hasClipboard(dataActivity)
        if (clipShown == hasClip) {
            return
        }
        clipShown = hasClip
        post(updateBodyPaddingLaterTask())
    }

    private fun updateBodyPaddingLaterTask(): Runnable {
        fun updateBodyPaddingStep(): Runnable {
            fun bodyGridHeightStep(): Runnable {
                fun bodyColorsStep(): Runnable {
                    fun bodyPadding() {
                        updateBodyPadding()
                        post(scrollShortcutsTask())
                        loading = false
                        recentLoaded = true
                    }
                    return Runnable {
                        applyColors()
                        post { bodyPadding() }
                    }
                }
                return Runnable {
                    updateGridHeight()
                    post(bodyColorsStep())
                }
            }
            return Runnable {
                placeClip()
                post(bodyGridHeightStep())
            }
        }
        return Runnable {
            placeEditButton()
            post(updateBodyPaddingStep())
        }
    }

    internal inner class GridTypePopup : MyPopupListener {

        private fun applyGridTypeLaterStep(): Runnable {
            fun applyGridTypeNow() {
                applyGridType()
                loadItems()
            }
            return Runnable {
                gridAdapter?.let { quickAdapter ->
                    quickAdapter.listLoader?.clearQueue()
                    quickAdapter.items = null
                    quickAdapter.newsItems = null
                    quickAdapter.recentItems = null
                    quickAdapter.notifyDataSetChanged()
                    gridAdapter = null
                }
                post { applyGridTypeNow() }
            }
        }

        override fun onClose() {
            dismissMenu()
        }

        override fun onItem(view: View?, id: Int): Boolean {
            val searchType: Int
            val quickSearch = this@QuickSearch
            if (quickSearch.body != null) {
                if (id == 0) {
                    searchType = 1
                } else {
                    searchType = if (id == 1) 2 else 0
                }
                if (ZtriSettings.qckSchType.value != searchType) {
                    ZtriSettings.edit(quickSearch.dataActivity) { set(ZtriSettings.qckSchType, searchType) }
                    quickSearch.body?.setVisibility(View.INVISIBLE)
                    quickSearch.postDelayed(applyGridTypeLaterStep(), 300L)
                    return true
                }
            }
            return true
        }
    }

    private fun scrollShortcutsLaterTask(): Runnable {
        fun scrollShortcutsLaterStep(): Runnable {
            fun relayoutShortcuts() {
                val shortcutGrid = this.shortcutGrid ?: return
                shortcutGrid.requestLayout()
            }
            return Runnable {
                if (this.shortcutGrid == null) {
                    return@Runnable
                }
                val columns: Int = columnsFor(isLandscapeNow())
                this.columns = columns
                val grid: QuickGridView? = if (ZtriSettings.qckSchType.value == 1) recentGrid else null
                if (grid != null && grid.spanCount != columns) grid.spanCount = columns
                post { relayoutShortcuts() }
            }
        }
        return Runnable {
            updateBodyPadding()
            if (this.shortcutGrid == null) {
                return@Runnable
            }
            post(scrollShortcutsLaterStep())
        }
    }

    internal inner class ScrollViewTouch : OnTouchListener {
        override fun onTouch(view: View?, event: MotionEvent?): Boolean {
            setScrollTouch(event)
            return false
        }
    }

    private fun dismissMenuClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                if (ownerActivity == null || this@QuickSearch.searchMenu != null) {
                    return
                }
                dismissMenu()
                if (view != null) {
                    val popMenuItems: ArrayList<PopMenuItem> = ArrayList<PopMenuItem>()
                    popMenuItems.add(PopMenuItem(0, AppR.string.quick_access, ZtriSettings.qckSchType.value == 1))
                    popMenuItems.add(PopMenuItem(1, AppR.string.recent_search, ZtriSettings.qckSchType.value == 2))
                    popMenuItems.add(PopMenuItem(2, AppR.string.not_used, ZtriSettings.qckSchType.value == 0))
                    val searchMenu = MyPopupMenu(
                        ownerActivity,
                        clipHolder,
                        view,
                        popMenuItems,
                        ColorUtil.isDarkPage(darkState),
                        GridTypePopup()
                    )
                    this@QuickSearch.searchMenu = searchMenu
                    ownerActivity?.popupMenu = searchMenu
                }
            }
        }
    }

    private fun setupClipTask(): Runnable {
        fun applyGridTypeStep(): Runnable {
            fun buildAutoList() {
                if (ownerActivity == null || this.autoManager != null || autoList == null) {
                    return
                }
                val autoManager = MyManagerLinear(1)
                this.autoManager = autoManager
                autoList?.layoutManager = autoManager
                autoList?.setSizeListener(autoListSizeListener())
            }
            return Runnable {
                if (ownerActivity == null) {
                    return@Runnable
                }
                applyGridType()
                post { buildAutoList() }
            }
        }
        return Runnable {
            if (ownerActivity == null) {
                return@Runnable
            }
            this.clipView?.let { clipView ->
                val webViewActivity = dataActivity
                val darkState = this.darkState
                val reversed = this.reversed
                val clipListener = clipListener()
                clipView.appContext = webViewActivity
                clipView.darkColor = darkState
                clipView.roundOn = true
                clipView.reversedOrder = reversed
                clipView.clipListener = clipListener
                this.clipView?.build()
            }
            post(applyGridTypeStep())
        }
    }

    private fun clipListener(): MyClipListener {
        return object : MyClipListener {
            override fun onOpenText(clipText: String?) {
                searchListener?.openText(clipText)
            }

            override fun onFillText(clipText: String?) {
                searchListener?.fillText(clipText)
            }
        }
    }

    private fun normalizeUrlStep(): QuickListener {
        return object : QuickListener {
            override fun isLandscape(): Boolean {
                return isLandscapeNow()
            }

            override fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean) {
            }

            override fun hasTransNews(): Boolean {
                return false
            }

            override fun openNewsItem(quickItem: QuickItem?) {
            }

            override fun newsListType(): Int {
                return 0
            }

            override fun openNewsSettings() {
            }

            override fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?) {
            }

            override fun onItemClick(quickHolder: QuickHolder?, position: Int) {
                var width: Int
                val height: Int
                val widthValue: Int
                val heightValue: Int
                val quickAdapter = gridAdapter
                if (quickAdapter == null || searchListener == null) return
                val quickItem = quickAdapter.itemAt(position) ?: return
                if (!quickItem.isFolder) {
                    val itemKind = quickItem.itemKind
                    if (itemKind == 0) {
                        searchListener?.openUrl(itemKind, UrlExtract.normalizeUrl(null, quickItem.path))
                        return
                    } else {
                        if (itemKind == 1) {
                            searchListener?.openUrl(itemKind, null)
                            return
                        }
                        return
                    }
                }
                val webBody = searchListener?.webBody() ?: return
                val location = IntArray(2)
                webBody.getLocationOnScreen(location)
                val paddingStart = webBody.paddingStart + location[0]
                val paddingTop = webBody.paddingTop + location[1]
                getLocationOnScreen(location)
                val screenX = location[0]
                val screenY = location[1]
                val view: View? = quickHolder?.itemView
                if (quickHolder == null || view == null) {
                    val minSize = MainApp.dp16 * 5
                    width = this@QuickSearch.width / 2
                    height = this@QuickSearch.height / 2
                    widthValue = minSize
                    heightValue = widthValue
                } else {
                    val viewWidth = view.width
                    val viewHeight = view.height
                    view.getLocationOnScreen(location)
                    width = (viewWidth / 2) + (location[0] - screenX)
                    height = ((viewHeight / 2) + (location[1] - screenY)) - MainApp.dp8
                    if (isRtl(dataActivity)) {
                        width = this@QuickSearch.width - width
                    }
                    widthValue = viewWidth
                    heightValue = viewHeight
                }
                searchListener?.openFolder(
                    (screenX - paddingStart) + width,
                    (screenY - paddingTop) + height,
                    widthValue,
                    quickItem.path,
                    heightValue
                )
            }

            override fun onEditMode(enabled: Boolean) {
            }

            override fun onItemLongClick(quickHolder: QuickHolder?, position: Int) {
                val quickAdapter = gridAdapter
                if (quickAdapter == null || searchListener == null) return
                val quickItem = quickAdapter.itemAt(position) ?: return
                if (quickItem.itemKind != 0) return
                searchListener?.openEngine(position + 1)
            }
        }
    }

    internal inner class SetQueryStep : QuickRcntListener {
        override fun owner(): QuickSearch {
            return this@QuickSearch
        }

        override fun onRecentPick(cursor: Int, query: String?) {
            searchListener?.setQuery(cursor, query)
        }
    }

    private fun autoListSizeListener(): ImageSizeListener {
        fun resizeAutoList() {
            val autoList = this.autoList
            if (autoList == null || autoList.visibility != View.VISIBLE) return
            val webSearchAdapter = autoAdapter ?: return
            webSearchAdapter.notifyDataSetChanged()
        }
        return object : ImageSizeListener {
            override fun onSize(view: View?, width: Int, height: Int) {
                val autoList = this@QuickSearch.autoList
                if (autoList == null || autoList.visibility != View.VISIBLE) {
                    return
                }
                post { resizeAutoList() }
            }
        }
    }

    internal inner class ScrollEdgesOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            val dp16Px = MainApp.dp16
            val quickSearch = this@QuickSearch
            val scrollTop = quickSearch.scrollTop
            val scrollBottom = quickSearch.scrollBottom
            if (!scrollTop) {
                if (scrollBottom) {
                    outline.setRoundRect(0, -dp16Px, view.width, view.height, dp16Px.toFloat())
                }
            } else if (scrollBottom) {
                outline.setRoundRect(0, 0, view.width, view.height, dp16Px.toFloat())
            } else {
                outline.setRoundRect(0, 0, view.width, view.height + dp16Px, dp16Px.toFloat())
            }
        }
    }

    interface QuickSearchListener {
        fun webBody(): MyWebBody?

        fun setQuery(cursor: Int, query: String?)

        fun onItemClick(searchItem: SearchItem?)

        fun openText(input: String?)

        fun fillText(input: String?)

        fun onClose()

        fun openUrl(type: Int, url: String?)

        fun openEngine(engine: Int)

        fun openFolder(type: Int, left: Int, top: Int, path: String?, color: Int)
    }

    private val bodyPadding: Int
        get() {
            val height: Int
            if (!this.reversed) {
                return 0
            }
            var barsHeight = MainApp.dp48
            if (ZtriSettings.qckSchType.value == 1) {
                if (this.gridShown) {
                    barsHeight += MainApp.dp90
                }
                if (this.clipShown) {
                    barsHeight += MainApp.dp56
                }
            } else if (this.gridShown || this.clipShown) {
                barsHeight += MainApp.dp56
            }
            if (MainConst.isApi30) {
                val parent: Any = getParent() ?: return 0
                height = (parent as View).height
            } else {
                height = getHeight()
            }
            val paddingTop = ((height - getPaddingTop()) - getPaddingBottom()) - barsHeight
            if (paddingTop <= 0) {
                return 0
            }
            return paddingTop
        }

    val itemList: Unit

        get() {
            this.shortcutList = null
            this.recentList = null
            var shown = false
            this.gridShown = false
            val i = ZtriSettings.qckSchType.value
            if (i != 0) {
                if (i == 1) {
                    val shortcutList: ArrayList<QuickAdapter.QuickItem?>? =
                        loadItems(this.dataActivity, false, false, this.recentAll)
                    this.recentAll = false
                    if (!shortcutList.isNullOrEmpty()) {
                        shown = true
                    }
                    this.gridShown = shown
                    this.shortcutList = shortcutList
                    return
                }
                if (DbBookRecent.isEnabled()) {
                    var items =
                        if (DataBookRecent.instance(this.dataActivity).changed) null else DataBookRecent.instance(this.dataActivity).items
                    if (items.isNullOrEmpty()) {
                        items = loadItems(this.dataActivity)
                        val recent = DataBookRecent.instance(this.dataActivity)
                        recent.items = items
                        recent.changed = false
                    }
                    if (!items.isNullOrEmpty()) {
                        shown = true
                    }
                    this.gridShown = shown
                    this.recentList = items
                }
            }
        }

    fun setScrollTouch(motionEvent: MotionEvent?) {
        if (scrollView != null) {
            if (motionEvent == null) {
                return
            }
            val actionMasked = motionEvent.actionMasked
            if (actionMasked == MotionEvent.ACTION_DOWN) {
                touchMoved = true
                touchX = motionEvent.x
                touchY = motionEvent.y
                return
            }
            if (actionMasked != MotionEvent.ACTION_UP) {
                if (actionMasked == MotionEvent.ACTION_MOVE) {
                    if (touchMoved) {
                        if (abs(touchX - motionEvent.x) > MainApp.dp16 || abs(touchY - motionEvent.y) > MainApp.dp16) {
                            touchMoved = false
                            return
                        }
                        return
                    }
                    return
                }
                if (actionMasked != MotionEvent.ACTION_CANCEL) {
                    return
                }
            }
            if (touchMoved) {
                touchMoved = false
                searchListener?.onClose()
            }
        }
    }

    fun dismissMenu() {
        val searchMenu = this.searchMenu ?: return
        ownerActivity?.popupMenu = null
        searchMenu.dismissNow()
        this.searchMenu = null
    }

    fun applyGridType() {
        if (ZtriSettings.qckSchType.value == 0 || shortcutGrid == null) {
            return
        }
        val gridColumns: Int = columnsFor(isLandscapeNow())
        columns = gridColumns
        val grid = shortcutGrid ?: return
        // shortcuts as tiles in columns (type 1), or recent searches as full-width rows (type 2)
        recentGrid = if (ZtriSettings.qckSchType.value == 1) grid else null
        grid.spanCount = if (ZtriSettings.qckSchType.value == 1) gridColumns else 1
        val quickAdapter = QuickAdapter(dataActivity, 2, darkState, normalizeUrlStep())
        gridAdapter = quickAdapter
        quickAdapter.recentListener = SetQueryStep()
        quickAdapter.reversed = reversed
        grid.setAdapter(gridAdapter)
    }

    fun setupViews() {
        if (scrollView != null) return
        val webViewActivity = dataActivity ?: return
        val nestedScrollView = NestedScrollView(webViewActivity)
        nestedScrollView.overScrollMode = 2
        addView(nestedScrollView, -1, -1)
        val linearLayout = LinearLayout(webViewActivity)
        linearLayout.orientation = LinearLayout.VERTICAL
        linearLayout.setVisibility(View.GONE)
        nestedScrollView.addView(linearLayout, -1, -1)
        val clipHolder = LinearLayout(webViewActivity)
        clipHolder.orientation = LinearLayout.VERTICAL
        linearLayout.addView(clipHolder, -1, -2)
        // all rows at once: the list sits in the scroll view above
        val recyclerView = QuickGridView(webViewActivity)
        recyclerView.wrapContent = true
        recyclerView.setRoundSize(MainApp.dp16)
        recyclerView.setVisibility(View.GONE)
        clipHolder.addView(recyclerView, -1, -2)
        // the copied text sits next to the address bar: below the list when the bar is at the bottom
        val width = if (reversed) 1 else 0
        val clipView = ClipRow(dataActivity ?: return)
        clipView.setVisibility(View.GONE)
        clipHolder.addView(clipView, width, LinearLayout.LayoutParams(MATCH_PARENT, MainApp.dp56))
        val insertAt = if (!reversed) 1 else 0
        val editButton = IconButton(webViewActivity)
        editButton.applyRadii(MainApp.dp8.toFloat(), MainApp.dp16.toFloat())
        val dp48Px = MainApp.dp48
        val layoutParams = LinearLayout.LayoutParams(dp48Px, dp48Px)
        layoutParams.gravity = Gravity.END
        linearLayout.addView(editButton, insertAt, layoutParams)
        val autoList = MyRecyclerView(webViewActivity)
        autoList.setRoundSize(MainApp.dp16)
        autoList.setVerticalScrollBarEnabled(false)
        autoList.setHorizontalScrollBarEnabled(false)
        autoList.setVisibility(View.INVISIBLE)
        addView(autoList, -1, -2)
        scrollView = nestedScrollView
        body = linearLayout
        this.editButton = editButton
        this.clipHolder = clipHolder
        this.clipView = clipView
        shortcutGrid = recyclerView
        this.autoList = autoList
        setOnClickListener(closeSearchClick())
        scrollView?.setOnTouchListener(ScrollViewTouch())
        this.editButton?.setOnClickListener(dismissMenuClick())
        post(setupClipTask())
    }

    fun isLandscapeNow(): Boolean {
        val webViewActivity = ownerActivity
        return if (webViewActivity == null) isLandscape(dataActivity) else webViewActivity.isLandscapeScreen()
    }

    val outPadHeight: Int
        get() = (getHeight() - this.padTop) - this.outPadBottom

    fun updateBodyPadding() {
        var bodyPadding: Int = 0
        val linearLayout = body
        if (linearLayout == null || linearLayout.paddingTop == (this.bodyPadding.also {
                bodyPadding = it
            })) {
            return
        }
        linearLayout.setPadding(0, bodyPadding, 0, 0)
    }

    fun placeClip() {
        val clipView: ClipRow? = this.clipView
        if (!clipShown || clipView == null) return
        val linearLayout = clipHolder ?: return
        val width = if (reversed) 1 else 0
        if (linearLayout.indexOfChild(clipView) == width) {
            return
        }
        detachFromParent(clipView)
        linearLayout.addView(clipView, width, LinearLayout.LayoutParams(MATCH_PARENT, MainApp.dp56))
    }

    fun updateGridHeight() {
        val recyclerView: QuickGridView? = shortcutGrid
        if (!gridShown || recyclerView == null) return
        val layoutParams = (recyclerView.layoutParams as LinearLayout.LayoutParams?) ?: return
        // the gap between the favourites and the copied text, on the side the copied text is on
        val gap = if (ZtriSettings.qckSchType.value == 1 && clipShown) MainApp.dp8 else 0
        val topMargin = if (reversed) 0 else gap
        val bottomMargin = if (reversed) gap else 0
        if (layoutParams.topMargin == topMargin && layoutParams.bottomMargin == bottomMargin) {
            return
        }
        layoutParams.topMargin = topMargin
        layoutParams.bottomMargin = bottomMargin
    }

    fun placeEditButton() {
        var width: Int = 0
        val view: View? = editButton
        val linearLayout: LinearLayout? = body
        width = if (view == null || linearLayout == null) 0 else (if (!reversed) 1 else 0)
        if (view == null || linearLayout == null || linearLayout.indexOfChild(view) == width) {
            return
        }
        detachFromParent(view)
        val dp48Px = MainApp.dp48
        val layoutParams = LinearLayout.LayoutParams(dp48Px, dp48Px)
        layoutParams.gravity = Gravity.END
        linearLayout.addView(view, width, layoutParams)
    }

    fun relayout() {
        if (!layoutPending || busy) {
            return
        }
        layoutPending = false
        if (shortcutGrid != null) {
            post(updateHeaderFooterTask())
        }
    }

    fun loadItems() {
        if (shortcutGrid != null) {
            if (ZtriSettings.qckSchType.value != 0) {
                if (loading) {
                    return
                }
                loading = true
                Background.run(dataActivity, Runnable { relayoutNow() })
                return
            }
            shortcutList = null
            recentList = null
            gridShown = false
            layoutPending = true
            relayout()
        }
    }

    fun setScrollEdges(scrollTop: Boolean, scrollBottom: Boolean) {
        val nestedScrollView = scrollView ?: return
        if (this.scrollTop == scrollTop && this.scrollBottom == scrollBottom) {
            return
        }
        this.scrollTop = scrollTop
        this.scrollBottom = scrollBottom
        if (!scrollTop && !scrollBottom) {
            nestedScrollView.clipToOutline = false
        } else {
            nestedScrollView.outlineProvider = ScrollEdgesOutline()
            nestedScrollView.clipToOutline = true
        }
    }

    fun showAuto(pos: Int, isEmpty: Boolean) {
        val nestedScrollView = scrollView ?: return
        if (!isEmpty) {
            if (nestedScrollView.visibility == View.INVISIBLE) {
                scrollView?.setVisibility(View.VISIBLE)
            }
            if (autoList?.visibility == View.VISIBLE) {
                autoList?.setVisibility(View.INVISIBLE)
                return
            }
            return
        }
        if (nestedScrollView.visibility == View.VISIBLE) {
            scrollView?.setVisibility(View.INVISIBLE)
        }
        clipView?.hidePreview()
        if (autoList?.visibility != View.VISIBLE) {
            autoList?.setVisibility(View.VISIBLE)
        }
        if (pos < 0) return
        val managerLinear = autoManager ?: return
        managerLinear.scrollToPosition(pos)
    }

    public override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        post(scrollShortcutsLaterTask())
    }

    fun refreshLater() {
        if (!refreshPending || busy) {
            return
        }
        refreshPending = false
        post(scrollShortcutsTask())
    }

    fun applyColors() {
        val left: Int
        val darkState = this.darkState
        if (this.shortcutGrid == null) {
            return
        }
        this.darkState = darkState
        darkModeState = isDarkMode()
        darkHomeState = BrowserSettings.darkHome.value
        darkUiState = AppState.darkUi
        val darkBars = ColorUtil.isDarkBars(this.darkState)
        val darkPage = ColorUtil.isDarkPage(this.darkState)
        if (AppState.darkUi || this.darkState) {
            setBackgroundColor(0x81000000.toInt())
        } else {
            setBackgroundColor(553648128)
        }
        val padLeft = if (ZtriSettings.qckSchType.value == 2 || !darkBars) 0 else MainApp.dp4
        val padBottom = if (this.reversed) 0 else MainApp.dp16
        if (this.padLeft != padLeft || padRight != padLeft || this.padBottom != padBottom) {
            this.padLeft = padLeft
            padRight = padLeft
            this.padBottom = padBottom
            setPadding(padLeft, padTop, padLeft, padBottom + outPadBottom)
            updateBodyPadding()
        }
        if (clipShown || gridShown) {
            if (darkBars) {
                setScrollEdges(true, true)
            } else if (this.reversed) {
                setScrollEdges(true, false)
            } else {
                setScrollEdges(false, true)
            }
            val portColumns = ZtriSettings.qckSchType.value
            val linearLayout = this.clipHolder ?: return
            if (portColumns == 1) {
                linearLayout.setBackgroundColor(if (darkPage) 0xFF000000.toInt() else MainConst.ICON_LIGHT)
            } else {
                linearLayout.setBackgroundColor(if (darkPage) 0xFF212121.toInt() else -1)
            }
            val reversed = this.reversed
            val outlineBottom = !reversed
            val clipHolder = this.clipHolder
            if (clipHolder != null && (outlineTop != reversed || this.outlineBottom != outlineBottom)) {
                outlineTop = reversed
                this.outlineBottom = outlineBottom
                if (reversed || !reversed) {
                    clipHolder.outlineProvider = PanelOutline()
                    clipHolder.clipToOutline = true
                } else {
                    clipHolder.clipToOutline = false
                }
            }
        } else {
            this.clipHolder?.setBackground(null)
        }
        clipView?.applyState(clipShown, this.darkState, this.reversed)
        val editButton = this.editButton ?: return
        if (darkPage) {
            editButton.setImageResource(AppR.drawable.outline_arrow_drop_down_dark_24)
            this.editButton?.applyColors(0xFF000000.toInt(), 0xFF3F3F3F.toInt())
        } else {
            editButton.setImageResource(AppR.drawable.outline_arrow_drop_down_black_24)
            this.editButton?.applyColors(-1, 0xFFE0E0E0.toInt())
        }
        if (!gridShown) {
            this.shortcutGrid?.setVisibility(View.GONE)
            return
        }
        if (ZtriSettings.qckSchType.value != 2) {
            left = if (darkBars) MainApp.dp4 else MainApp.dp8
        } else {
            left = 0
        }
        if (this.shortcutGrid?.paddingLeft != left) {
            this.shortcutGrid?.setPadding(left, 0, left, 0)
        }
        val landColumns = ZtriSettings.qckSchType.value
        val shortcutGrid = this.shortcutGrid
        if (landColumns == 1) {
            shortcutGrid?.applyRound(true, true)
            this.shortcutGrid?.setBackgroundColor(if (darkPage) 0xFF212121.toInt() else -1)
        } else {
            shortcutGrid?.applyRound(false, false)
            this.shortcutGrid?.setBackground(null)
        }
        this.shortcutGrid?.setVisibility(View.VISIBLE)
    }

    fun applyState(clipShown: Boolean, darkState: Boolean, reversed: Boolean) {
        val found: Boolean
        val hidden: Boolean
        val clipView = this.clipView ?: return
        clipView.clipText = null
        clipView.subText = null
        if (!clipShown) {
            loading = false
            recentLoaded = true
            layoutPending = false
            busyShown = false
            busyFade = false
            refreshPending = false
            landscapeState = isLandscapeNow()
            dismissMenu()
            setVisibility(View.GONE)
            this.clipView?.hidePreview()
            return
        }
        val columns: Int = columnsFor(isLandscapeNow())
        if (this.darkState == darkState && darkModeState == isDarkMode() && darkHomeState == BrowserSettings.darkHome.value && darkUiState == AppState.darkUi && this.reversed == reversed && this.columns == columns && quickSmallState == PdfSettings.quickSmall.value && quickPlusState == ZtriSettings.quickPlus.value && clipShownState == this.clipShown) {
            found = false
        } else {
            this.darkState = darkState
            darkModeState = isDarkMode()
            darkHomeState = BrowserSettings.darkHome.value
            darkUiState = AppState.darkUi
            this.reversed = reversed
            this.columns = columns
            quickSmallState = PdfSettings.quickSmall.value
            quickPlusState = ZtriSettings.quickPlus.value
            clipShownState = this.clipShown
            found = true
        }
        if (!recentLoaded || (ZtriSettings.qckSchType.value == 2 && DataBookRecent.instance(dataActivity).changed)) {
            this.body?.setVisibility(View.INVISIBLE)
            loadItems()
        } else {
            val body = this.body
            if (found) {
                body?.setVisibility(View.INVISIBLE)
                busyShown = true
                if (!busy) {
                    busyShown = false
                    post(updatePlusItemTask())
                }
            } else if (body == null || body.paddingTop == bodyPadding) {
                val landscape = isLandscapeNow()
                var hide = true
                if (landscapeState != landscape) {
                    landscapeState = landscape
                } else {
                    if (ZtriSettings.qckSchType.value != 2) {
                        hidden = false
                    } else {
                        hidden = if (!recentLoaded) true else DataBookRecent.instance(dataActivity).reloadNeeded
                    }
                    hide = hidden || this.body.let { it != null && it.visibility != View.VISIBLE }
                }
                if (hide) {
                    this.body?.setVisibility(View.INVISIBLE)
                    refreshPending = true
                    refreshLater()
                }
            } else {
                this.body?.setVisibility(View.INVISIBLE)
                busyFade = true
                if (!busy) {
                    busyFade = false
                    post(Runnable { updateBodyPaddingNow() })
                }
            }
        }
        if (AppState.darkUi || this.darkState) {
            setBackgroundColor(0x81000000.toInt())
        } else {
            setBackgroundColor(553648128)
        }
        showAuto(-1, false)
        setVisibility(View.VISIBLE)
    }

    fun loadRecent() {
        if (ZtriSettings.qckSchType.value == 2 && !loading && recentLoaded) {
            val recentList = DataBookRecent.instance(dataActivity).items
            var gridShown = false
            DataBookRecent.instance(dataActivity).changed = false
            if (!recentList.isNullOrEmpty()) {
                gridShown = true
            }
            this.gridShown = gridShown
            this.recentList = recentList
            layoutPending = true
            relayout()
        }
    }

    fun setAutoAdapter(webSearchAdapter: WebSearchAdapter?) {
        val autoList = this.autoList ?: return
        autoAdapter = webSearchAdapter
        webSearchAdapter?.listView = autoList
        autoList.setAdapter(webSearchAdapter)
    }

    fun setBusyMode(busy: Boolean) {
        this.busy = busy
        if (busy) {
            return
        }
        if (layoutPending) {
            relayout()
            return
        }
        val busyShown = this.busyShown
        if (busyShown) {
            if (!busyShown || busy) {
                return
            }
            this.busyShown = false
            post(updatePlusItemTask())
            return
        }
        val busyFade = this.busyFade
        if (!busyFade) {
            if (refreshPending) {
                refreshLater()
            }
        } else {
            if (!busyFade || busy) {
                return
            }
            this.busyFade = false
            post(Runnable { updateBodyPaddingNow() })
        }
    }

    fun setLoadClip(clipText: String?) {
        clipView?.fillText(clipText)
        if (clipShown) {
            return
        }
        if (clipText.isNullOrEmpty()) {
            if (loading) {
                return
            }
            Background.run(dataActivity, Runnable { checkClipboard() })
        } else {
            clipShown = true
            if (loading) {
                return
            }
            post(updateBodyPaddingLaterTask())
        }
    }

    companion object {
        @JvmStatic
        fun columnsFor(landscape: Boolean): Int {
            val searchType = ZtriSettings.qckSchType.value
            if (searchType == 0) {
                return 0
            }
            if (searchType == 2) {
                return 1
            }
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
            if (landscape) {
                portColumns = landColumns
            }
            if (portColumns == 0) {
                return 5
            }
            return portColumns
        }
    }
}
