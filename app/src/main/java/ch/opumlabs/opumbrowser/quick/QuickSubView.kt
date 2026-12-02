package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.Background
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import android.graphics.Color
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.appcompat.widget.AppCompatTextView
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.countInFolder
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.itemsInFolder
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.folderCount
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.orderOf
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.deletePath
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.dpToPx
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickListener
import ch.opumlabs.opumbrowser.quick.QuickDragListener
import ch.opumlabs.opumbrowser.ui.components.LoadCover
import ch.opumlabs.opumbrowser.view.MyFadeListener
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ColorUtil

class QuickSubView(context: Context) : FrameLayout(context) {
    var columnCount: Int = 0
    var cover: LoadCover? = null
    var closing: Boolean = false
    var ghostShown: Boolean = false
    var dragStarted: Boolean = false
    var dragView: View? = null
    var dragIndex: Int = 0
    var dragRect: Rect? = null
    var ghostImage: BitmapDrawable? = null
    var ghostVisible: Boolean = false
    var touchFree: Boolean = false
    var dropPos: Int = 0
    var boundLeft: Int = 0
    var boundTop: Int = 0
    var boundRight: Int = 0
    var boundBottom: Int = 0
    var dragWidth: Int = 0
    var dragHeight: Int = 0
    var downX: Int = 0
    var downY: Int = 0
    var offsetX: Int = 0
    var offsetY: Int = 0
    var loadedItems: ArrayList<QuickAdapter.QuickItem?>? = null
    var appContext: Context? = null
    var subListener: QuickSubListener? = null
    var originX: Int = 0
    var originY: Int = 0
    var cellSize: Int = 0
    var rowCount: Int = 0
    var folderPath: String? = null
    var darkPage: Boolean = false
    var headerBar: RelativeLayout? = null
    var countText: AppCompatTextView? = null
    var checkAll: ch.opumlabs.opumbrowser.ui.components.CheckIcon? = null
    var edgeView: View? = null
    var cornerTop1: View? = null
    var cornerTop2: View? = null
    var cornerBottomLeft: View? = null
    var cornerBottomRight: View? = null
    var actionBar: LinearLayout? = null
    var deleteButton: AppCompatTextView? = null
    var editButton: AppCompatTextView? = null
    var subGrid: QuickGridView? = null
    /** The dragged tile's picture (from the grid; drawn as the ghost that can leave the folder). */
    private var ghostBitmap: android.graphics.Bitmap? = null
    var subAdapter: QuickAdapter? = null
    var clickBusy: Boolean = false
    var itemCount: Int = 0

    private fun closeClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                closeView()
            }
        }
    }

    internal inner class RoundOutline : ViewOutlineProvider() {
        override fun getOutline(view: View?, outline: Outline?) {
            if (view == null || outline == null) {
                return
            }
            val width = view.width
            val height = view.height
            val dp8Px = MainApp.dp8
            outline.setRoundRect(0, 0, width, height + dp8Px, dp8Px.toFloat())
        }
    }

    private fun showLoadedItemsTask(): Runnable {
        fun showLoadedItems() {
            val loadedItems = this.loadedItems
            this.loadedItems = null
            if (subGrid == null) return
            val quickAdapter = subAdapter ?: return
            quickAdapter.applyList(loadedItems, false)
            subGrid?.startFade(originX, originY, true, null)
        }
        return Runnable {
            this.loadedItems = itemsInFolder(appContext, folderPath)
            if (subGrid == null || subAdapter == null) {
                return@Runnable
            }
            post { showLoadedItems() }
        }
    }

    internal inner class SubGridFade : MyFadeListener {
        override fun onFadeEnd(shown: Boolean) {
            if (shown) return
            val quickSubListener = subListener ?: return
            quickSubListener.close()
        }

        override fun onFadeStart(shown: Boolean, animate: Boolean) {
        }
    }

    private fun coverClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun hideHeader() {
        val relativeLayout = headerBar ?: return
        relativeLayout.setVisibility(View.GONE)
        actionBar?.setVisibility(View.GONE)
        edgeView?.setVisibility(View.GONE)
        cornerTop1?.setVisibility(View.GONE)
        cornerTop2?.setVisibility(View.GONE)
        cornerBottomLeft?.setVisibility(View.GONE)
        cornerBottomRight?.setVisibility(View.GONE)
    }

    internal inner class CloseDeleteDialogTask : Runnable {

        private fun closeDeleteDialogStep(outer: CloseDeleteDialogTask?, deleted: Boolean): Runnable {
            return Runnable {
                val subListener = this@QuickSubView.subListener
                subListener?.closeDeleteDialog()
                if (this@QuickSubView.subAdapter != null) {
                    if (deleted) {
                        closing = true
                        showToast(appContext, AppR.string.deleted)
                    }
                    val quickAdapter: QuickAdapter? = if (!leaveEditMode()) this@QuickSubView.subAdapter else null
                    if (!leaveEditMode() && quickAdapter != null) {
                        quickAdapter.notifyDataSetChanged()
                    }
                    val subAdapter = this@QuickSubView.subAdapter
                    if (subAdapter == null || subAdapter.bookCount() != 0) return@Runnable
                    val quickSubListener = this@QuickSubView.subListener ?: return@Runnable
                    closing = true
                    quickSubListener.close()
                }
            }
        }

        override fun run() {
            val quickAdapter = this@QuickSubView.subAdapter ?: return
            val deleted = quickAdapter.deleteChecked(folderPath)
            if (subGrid == null) {
                return
            }
            post(closeDeleteDialogStep(this, deleted))
        }
    }

    private fun bookCountTask(): Runnable {
        fun bookCount() {
            val quickSubListener = subListener ?: return
            closing = true
            quickSubListener.close()
        }
        return Runnable {
            val quickAdapter = subAdapter
            if (quickAdapter == null) {
                return@Runnable
            }
            val folderPath = this.folderPath
            val quickItem = quickAdapter.itemAt(dropPos)
            if (quickItem != null && !quickItem.path.isNullOrEmpty()) {
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), quickItem.path)
                val folders = folderCount(quickAdapter.appContext)
                val contentValues = android.content.ContentValues().also { cv -> cv.put("_rsv1", "") }
                contentValues.put("_order", folders)
                val writableDatabase = get(quickAdapter.appContext).writableDatabase
                updateWhere(
                    writableDatabase,
                    "DbBookQuick_table",
                    contentValues,
                    "_secret=? AND _path=?",
                    args
                )
                if (quickAdapter.bookCount() <= 2) {
                    quickAdapter.items?.remove(quickItem)
                    val itemAt = quickAdapter.itemAt(0)
                    if (itemAt == null || itemAt.path.isNullOrEmpty()) {
                        deletePath(quickAdapter.appContext, folderPath, false)
                    } else {
                        val order = orderOf(quickAdapter.appContext, folderPath)
                        if (order != -1) {
                            val secretArgs: Array<String?>? =
                                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), itemAt.path)
                            val values = android.content.ContentValues().also { cv -> cv.put("_rsv1", "") }
                            values.put("_order", order)
                            updateWhere(
                                writableDatabase,
                                "DbBookQuick_table",
                                values,
                                "_secret=? AND _path=?",
                                secretArgs
                            )
                            deletePath(quickAdapter.appContext, folderPath, false)
                        }
                    }
                }
            }
            post { bookCount() }
        }
    }

    private fun headerBarClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun subGridClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
            }
        }
    }

    private fun allCheckedClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val quickAdapter = subAdapter ?: return
                quickAdapter.setAllChecked(!quickAdapter.allChecked(), true)
                updateCount(quickAdapter.checkedCount(), quickAdapter.bookCount(), true)
            }
        }
    }

    private fun checkedCountClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val quickAdapter = subAdapter
                val checkedCount = if (quickAdapter == null || subListener == null) 0 else quickAdapter.checkedCount()
                if (quickAdapter == null || subListener == null || checkedCount == 0) {
                    return
                }
                val quickSubListener = subListener
                if (checkedCount == 1) {
                    quickSubListener?.showDeleteDialog(quickAdapter.firstChecked(), checkedCount)
                } else {
                    quickSubListener?.showDeleteDialog(null, checkedCount)
                }
            }
        }
    }

    private fun showEditDialogClick(): OnClickListener {
        return object : OnClickListener {
            override fun onClick(view: View?) {
                val quickAdapter = subAdapter
                if (quickAdapter == null) return
                val quickSubListener = subListener ?: return
                quickSubListener.showEditDialog(quickAdapter.firstChecked())
            }
        }
    }

    private fun normalizeUrlStep(): QuickListener {
        return object : QuickListener {
            override fun isLandscape(): Boolean {
                val quickSubListener = subListener
                return if (quickSubListener == null) isLandscape(appContext) else quickSubListener.isLandscape()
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
                if (clickBusy) return
                val quickAdapter = subAdapter ?: return
                if (subListener == null) return
                if (!quickAdapter.editMode) {
                    quickAdapter.itemAt(position)?.let { quickItem ->
                        subListener?.openUrl(UrlExtract.normalizeUrl(null, quickItem.path))
                        return
                    }
                    return
                }
                val quickItem = quickAdapter.itemAt(position)
                if (quickItem != null && quickItem.itemKind == 0) {
                    quickItem.isChecked = !quickItem.isChecked
                    quickAdapter.applyEditAlpha(position, true)
                }
                updateCount(quickAdapter.checkedCount(), quickAdapter.bookCount(), true)
            }

            override fun onEditMode(enabled: Boolean) {
            }

            override fun onItemLongClick(quickHolder: QuickHolder?, position: Int) {
                if (clickBusy) return
                val quickAdapter = subAdapter ?: return
                if (subListener == null) return
                if (!quickAdapter.editMode) {
                    quickAdapter.applyEditMode(position, true)
                    setEditView(true)
                }
                if (quickAdapter.itemAt(position) == null) return
                val grid = subGrid ?: return
                grid.startDrag(quickHolder)
            }
        }
    }

    private fun saveOrderStep(): QuickDragListener {
        fun saveOrderUiStep(): Runnable {
            return Runnable {
                val quickAdapter = subAdapter
                if (quickAdapter != null && cover == null && quickAdapter.saveOrder(subGrid)) {
                    closing = true
                }
            }
        }
        return object : QuickDragListener {
            override fun onDragState(state: Int) {
                clickBusy = false
                if (state == 2) {
                    clickBusy = true
                } else if (state == 0 && subAdapter != null && cover == null) {
                    post(saveOrderUiStep())
                }
            }

            override fun onMove(from: Int, to: Int): Boolean {
                val quickAdapter = subAdapter
                if (quickAdapter == null || cover != null) {
                    return false
                }
                return quickAdapter.moveItem(from, to)
            }

            override fun onMerge(from: Int, to: Int) {
            }
        }
    }

    private fun placeSubGrid() {
        val fits: Boolean
        val originX: Int
        var newOriginX: Int
        var boundTop: Int
        if (subListener == null || subGrid == null) {
            return
        }
        val itemCount = this.itemCount
        val columnCount = this.columnCount
        var rows = itemCount / columnCount
        if (itemCount % columnCount != 0) {
            rows++
        }
        if (rows > 4) {
            rows = 4
        }
        var gridWidth = (min(cellSize, MainApp.dp16 * 5) * this.columnCount) + MainApp.dp16
        var originY = (rowCount * rows) + MainApp.dp8
        val width = this.width
        val height = this.height - paddingBottom
        val dp48Px = MainApp.dp48
        var index = (height - dp48Px) - dp48Px
        if (index < rowCount + dp48Px) {
            fits = true
            index = height
        } else {
            fits = false
        }
        if (gridWidth > width) {
            gridWidth = width
        }
        if (originY > index) {
            originY = index
        }
        val rtl = isRtl(appContext)
        var originXNow = this.originX
        if (rtl) {
            if (TtsSettings.webLand2.value != 0) {
                val quickSubListener = subListener
                if (quickSubListener?.isLandscape() ?: isLandscape(appContext)) {
                    originX = TtsSettings.webLand2.value
                    originXNow += originX
                }
            }
        } else if (TtsSettings.webLand.value != 0) {
            val quickSubListener = subListener
            if (quickSubListener?.isLandscape() ?: isLandscape(appContext)) {
                originX = TtsSettings.webLand.value
                originXNow += originX
            }
        }
        if (originXNow < 0) {
            this.originX = 0
            originXNow = 0
            newOriginX = 0
        } else {
            val maxOriginX = width - gridWidth
            if (originXNow > maxOriginX) {
                val shiftedOriginX = this.originX - maxOriginX
                this.originX = shiftedOriginX
                newOriginX = shiftedOriginX
                originXNow = maxOriginX
            } else {
                this.originX = 0
                newOriginX = 0
            }
        }
        if (rtl) {
            newOriginX = gridWidth - newOriginX
            this.originX = newOriginX
        }
        if (newOriginX < 0) {
            this.originX = 0
        } else if (newOriginX > gridWidth) {
            this.originX = gridWidth
        }
        if (fits) {
            boundTop = 0
        } else {
            boundTop = this.originY - originY
            val minTop = MainApp.dp48
            if (boundTop < minTop) {
                boundTop = minTop
            } else {
                val maxTop = (height - minTop) - originY
                if (boundTop > maxTop) {
                    boundTop = maxTop
                }
            }
        }
        val newOriginY = this.originY - boundTop
        this.originY = newOriginY
        if (newOriginY < 0) {
            this.originY = 0
        } else if (newOriginY > originY) {
            this.originY = originY
        }
        if (rtl) {
            val boundLeft = (width - originXNow) - gridWidth
            this.boundLeft = boundLeft
            this.boundTop = boundTop
            boundRight = boundLeft + gridWidth
            boundBottom = boundTop + originY
        } else {
            this.boundLeft = originXNow
            this.boundTop = boundTop
            boundRight = originXNow + gridWidth
            boundBottom = boundTop + originY
        }
        val gridParams = subGrid?.layoutParams as LayoutParams?
        if (gridParams != null) {
            if (rtl) {
                gridParams.rightMargin = originXNow
            } else {
                gridParams.leftMargin = originXNow
            }
            gridParams.topMargin = boundTop
            gridParams.width = gridWidth
            gridParams.height = originY
        }
        val relativeLayout = headerBar
        val layoutParams: LayoutParams? = if (relativeLayout != null) (relativeLayout.layoutParams as LayoutParams?) else null
        if (relativeLayout != null && layoutParams != null) {
            if (rtl) {
                layoutParams.rightMargin = originXNow
            } else {
                layoutParams.leftMargin = originXNow
            }
            layoutParams.topMargin = boundTop - layoutParams.height
            layoutParams.width = gridWidth
            val edgeParams = edgeView?.layoutParams as LayoutParams?
            if (edgeParams != null) {
                if (rtl) {
                    edgeParams.rightMargin = originXNow
                } else {
                    edgeParams.leftMargin = originXNow
                }
                edgeParams.topMargin = boundTop
                edgeParams.width = gridWidth
                val cornerTop1Params = cornerTop1?.layoutParams as LayoutParams?
                if (cornerTop1Params != null) {
                    if (rtl) {
                        cornerTop1Params.rightMargin = originXNow
                    } else {
                        cornerTop1Params.leftMargin = originXNow
                    }
                    cornerTop1Params.topMargin = boundTop
                    val cornerTop2Params = cornerTop2?.layoutParams as LayoutParams?
                    if (cornerTop2Params != null) {
                        val rightMargin = originXNow + gridWidth
                        if (rtl) {
                            cornerTop2Params.rightMargin = rightMargin - MainApp.dp16
                        } else {
                            cornerTop2Params.leftMargin = rightMargin - MainApp.dp16
                        }
                        cornerTop2Params.topMargin = boundTop
                    }
                }
            }
        }
        if (subGrid == null || subAdapter == null) {
            return
        }
        Background.run(appContext, showLoadedItemsTask())
    }

    interface QuickSubListener {
        fun isLandscape(): Boolean

        fun setBarsDisabled(disabled: Boolean)

        fun closeDeleteDialog()

        fun showEditDialog(quickItem: QuickItem?)

        fun showDeleteDialog(quickItem: QuickItem?, position: Int)

        fun openUrl(url: String?)

        fun close()
    }

    fun setEditView(disabled: Boolean) {
        val quickAdapter = subAdapter ?: return
        if (disabled) {
            updateCount(quickAdapter.checkedCount(), quickAdapter.bookCount(), false)
            headerBar?.setVisibility(View.VISIBLE)
            actionBar?.setVisibility(View.VISIBLE)
            edgeView?.setVisibility(View.VISIBLE)
            cornerTop1?.setVisibility(View.VISIBLE)
            cornerTop2?.setVisibility(View.VISIBLE)
            cornerBottomLeft?.setVisibility(View.VISIBLE)
            cornerBottomRight?.setVisibility(View.VISIBLE)
        } else {
            post(Runnable { hideHeader() })
        }
        subListener?.setBarsDisabled(disabled)
    }

    fun reloadItems(): Boolean {
        if (subAdapter == null) {
            return false
        }
        Background.run(appContext, CloseDeleteDialogTask())
        return true
    }

    fun closeView() {
        val quickAdapter: QuickAdapter? = if (subGrid != null) subAdapter else null
        if (subGrid != null && quickAdapter != null) {
            if (quickAdapter.editMode) {
                setEditView(false)
            }
            subGrid?.startFade(originX, originY, false, SubGridFade())
        } else {
            subListener?.close()
        }
    }

    fun buildViews() {
        val spanCount: Int
        val context = appContext ?: return
        val recyclerView = QuickGridView(context)
        val top = MainApp.dp4
        recyclerView.setPadding(0, top, 0, top)
        recyclerView.screenLayout = false
        recyclerView.mergeEnabled = false
        recyclerView.dragHooks = object : QuickGridView.DragHooks {
            override fun started(holder: QuickHolder, pos: Int) {
                // the old helper's start of a drag: remember the tile, the drag-out code takes it from here
                endDrag()
                ghostBitmap = null
                dragView = holder.itemView
                dragIndex = pos
                dragStarted = true
                ScreenUtil.hapticTap(this@QuickSubView)
            }

            override fun ghost(bitmap: android.graphics.Bitmap) {
                ghostBitmap = bitmap
            }

            override fun moved(pos: Int) = setDragPos(pos)

            override fun ended() {
                ghostVisible = false
                endDrag()
                invalidate()
            }
        }
        recyclerView.applyRound(true, true)
        recyclerView.setVisibility(View.INVISIBLE)
        addView(recyclerView, -2, -2)
        val relativeLayout = RelativeLayout(context)
        relativeLayout.setVisibility(View.GONE)
        addView(relativeLayout, -1, MainApp.dp48)
        val textView = AppCompatTextView(context, null)
        val left = MainApp.dp8
        textView.setPadding(left, 0, left, 0)
        textView.gravity = Gravity.CENTER_VERTICAL
        textView.textDirection = 3
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
        val layoutParams = RelativeLayout.LayoutParams(WRAP_CONTENT, MainApp.dp48)
        layoutParams.addRule(RelativeLayout.ALIGN_PARENT_END)
        layoutParams.marginEnd = dpToPx(context, 52.0f).toInt()
        relativeLayout.addView(textView, layoutParams)
        val checkAll = ch.opumlabs.opumbrowser.ui.components.CheckIcon(context)
        val checkParams = RelativeLayout.LayoutParams(MainApp.dp48, MainApp.dp48)
        checkParams.addRule(RelativeLayout.ALIGN_PARENT_END)
        relativeLayout.addView(checkAll, checkParams)
        val view = View(context)
        view.setBackgroundResource(AppR.drawable.shadow_list_up)
        view.setVisibility(View.GONE)
        val edgeParams = LayoutParams(MATCH_PARENT, MainApp.dp16)
        edgeParams.topMargin = MainApp.dp48
        addView(view, edgeParams)
        val cornerTop1 = View(context)
        cornerTop1.setVisibility(View.GONE)
        val dp16Px = MainApp.dp16
        val cornerTop1Params = LayoutParams(dp16Px, dp16Px)
        cornerTop1Params.topMargin = MainApp.dp48
        addView(cornerTop1, cornerTop1Params)
        val cornerView = View(context)
        cornerView.setVisibility(View.GONE)
        val cornerSize = MainApp.dp16
        val cornerTop2Params = LayoutParams(cornerSize, cornerSize)
        cornerTop2Params.topMargin = MainApp.dp48
        addView(cornerView, cornerTop2Params)
        val cornerBottomLeft = View(context)
        cornerBottomLeft.setVisibility(View.GONE)
        val bottomCornerSize = MainApp.dp16
        val bottomLeftParams = LayoutParams(bottomCornerSize, bottomCornerSize)
        bottomLeftParams.bottomMargin = MainApp.dp48
        bottomLeftParams.gravity = Gravity.BOTTOM or Gravity.START
        addView(cornerBottomLeft, bottomLeftParams)
        val cornerBottomRight = View(context)
        cornerBottomRight.setVisibility(View.GONE)
        val rightCornerSize = MainApp.dp16
        val bottomRightParams = LayoutParams(rightCornerSize, rightCornerSize)
        bottomRightParams.bottomMargin = MainApp.dp48
        bottomRightParams.gravity = Gravity.BOTTOM or Gravity.END
        addView(cornerBottomRight, bottomRightParams)
        val linearLayout = LinearLayout(context)
        linearLayout.setBaselineAligned(false)
        linearLayout.orientation = LinearLayout.HORIZONTAL
        linearLayout.setVisibility(View.GONE)
        val bottomBarParams = LayoutParams(MATCH_PARENT, MainApp.dp48)
        bottomBarParams.gravity = Gravity.BOTTOM or Gravity.START
        addView(linearLayout, bottomBarParams)
        val lineText = AppCompatTextView(context, null)
        lineText.gravity = Gravity.CENTER
        lineText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
        val deleteLp = ch.opumlabs.opumbrowser.outline.LegacyViews.setTextLinearParams(lineText, AppR.string.delete, 0, -1)
        deleteLp.weight = 1.0f
        linearLayout.addView(lineText, deleteLp)
        // the thin divider the old MyLineText drew at its edge
        val divider = View(context)
        divider.setBackgroundColor(0xFF757575.toInt())
        linearLayout.addView(divider, LinearLayout.LayoutParams(1, MATCH_PARENT))
        val editButton = AppCompatTextView(context, null)
        editButton.gravity = Gravity.CENTER
        editButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16.0f)
        val editLp = ch.opumlabs.opumbrowser.outline.LegacyViews.setTextLinearParams(editButton, AppR.string.edit, 0, -1)
        editLp.weight = 1.0f
        linearLayout.addView(editButton, editLp)
        this.headerBar = relativeLayout
        countText = textView
        this.checkAll = checkAll
        edgeView = view
        this.cornerTop1 = cornerTop1
        cornerTop2 = cornerView
        this.cornerBottomLeft = cornerBottomLeft
        this.cornerBottomRight = cornerBottomRight
        actionBar = linearLayout
        deleteButton = lineText
        this.editButton = editButton
        subGrid = recyclerView
        setColor(false)
        val headerBar = this.headerBar
        if (headerBar != null) {
            headerBar.outlineProvider = RoundOutline()
            this.headerBar?.clipToOutline = true
        }
        this.headerBar?.elevation = MainApp.dp16.toFloat()
        edgeView?.elevation = MainApp.dp16.toFloat()
        this.cornerTop1?.elevation = MainApp.dp16.toFloat()
        cornerTop2?.elevation = MainApp.dp16.toFloat()
        subGrid?.setRoundSize(MainApp.dp8)
        subGrid?.elevation = MainApp.dp16.toFloat()
        setOnClickListener(closeClick())
        this.headerBar?.setOnClickListener(headerBarClick())
        subGrid?.setOnClickListener(subGridClick())
        this.checkAll?.setOnClickListener(allCheckedClick())
        deleteButton?.setOnClickListener(checkedCountClick())
        this.editButton?.setOnClickListener(showEditDialogClick())
        val itemCount = countInFolder(appContext, folderPath)
        this.itemCount = itemCount
        if (itemCount == 0) {
            columnCount = 1
            spanCount = 1
        } else if (itemCount < 4) {
            columnCount = itemCount
            spanCount = itemCount
        } else {
            columnCount = 4
            spanCount = 4
        }
        val grid = subGrid ?: return
        grid.spanCount = spanCount
        subAdapter = QuickAdapter(appContext, 1, darkPage, normalizeUrlStep())
        val dragListener = saveOrderStep()
        grid.setDragListener(dragListener)
        grid.setAdapter(subAdapter)
    }

    public override fun dispatchDraw(canvas: Canvas) {
        if (ghostShown) {
            super.dispatchDraw(canvas)
            ghostImage?.draw(canvas)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        val grid: QuickGridView?
        if (!ghostShown) {
            return false
        }
        if (event == null) {
            return false
        }
        downX = event.x.toInt()
        downY = event.y.toInt()
        val actionMasked = event.actionMasked
        if (actionMasked == MotionEvent.ACTION_UP) {
            if (touchFree) {
                touchFree = false
                dropPos = dragIndex
                grid = subGrid
                if (grid != null && subAdapter != null) {
                    grid.cancelFade()
                    if (this.cover == null) {
                        val cover = LoadCover(
                            appContext ?: context,
                            MainConst.TEXT_LIGHT,
                            Math.round(MainApp.dp16 / 8.0f),
                            MainApp.dp16 shl 1
                        )
                        this.cover = cover
                        cover.setVisibility(View.GONE)
                        this.cover?.setBackColor(0xA1000000.toInt())
                        this.cover?.setOnClickListener(coverClick())
                        addView(this.cover, -1, -1)
                        this.cover?.showCover(true, 1.0f, 200L)
                    }
                    Background.run(appContext, bookCountTask())
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_MOVE) {
            val dragStarted = this.dragStarted
            val view: View? = if (dragStarted) dragView else null
            // the ghost starts once the grid handed over the tile's picture (the grid hides the tile itself)
            val ghost = ghostBitmap
            if (dragStarted && view != null && ghost != null) {
                this.dragStarted = false
                dragWidth = view.width
                val height = view.height
                dragHeight = height
                ghostImage = BitmapDrawable(getResources(), ghost)
                val left = view.left + boundLeft
                val top = view.top + boundTop
                offsetX = left - downX
                offsetY = top - downY
                val rect = Rect(left, top, dragWidth + left, dragHeight + top)
                dragRect = rect
                ghostImage?.bounds = rect
                invalidate()
                ghostVisible = true
            }
            val rect: Rect? = if (ghostVisible) dragRect else null
            if (ghostVisible && rect != null) {
                val leftValue = downX + offsetX
                val topValue = downY + offsetY
                val index = dragWidth + leftValue
                val bottomValue = dragHeight + topValue
                rect.set(leftValue, topValue, index, bottomValue)
                ghostImage?.bounds = rect
                invalidate()
                if (!touchFree && (index < boundLeft || leftValue > boundRight || bottomValue < boundTop || topValue > boundBottom)) {
                    touchFree = true
                    if (subGrid != null) {
                        setEditView(false)
                        subGrid?.startFade(originX, originY, false, null)
                    }
                }
            }
        } else if (actionMasked == MotionEvent.ACTION_CANCEL) {
            if (touchFree) {
                touchFree = false
                dropPos = dragIndex
                grid = subGrid
                if (grid != null) {
                    grid.cancelFade()
                    if (this.cover == null) {
                        val cover = LoadCover(
                            appContext ?: context,
                            MainConst.TEXT_LIGHT,
                            Math.round(MainApp.dp16 / 8.0f),
                            MainApp.dp16 shl 1
                        )
                        this.cover = cover
                        cover.setVisibility(View.GONE)
                        this.cover?.setBackColor(0xA1000000.toInt())
                        this.cover?.setOnClickListener(coverClick())
                        addView(this.cover, -1, -1)
                        this.cover?.showCover(true, 1.0f, 200L)
                    }
                    Background.run(appContext, bookCountTask())
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    fun endDrag() {
        dragView?.let { view ->
            view.setVisibility(View.VISIBLE)
            dragView = null
        }
        dragStarted = false
        dragRect = null
        ghostImage = null
    }

    fun updateCount(done: Int, on: Int, animated: Boolean) {
        val textColor: Int
        val deleteColor: Int
        if (countText == null) {
            return
        }
        val dark = ColorUtil.isDarkPage(darkPage)
        val checkAll = this.checkAll ?: return
        if (dark) {
            checkAll.applyIcons(
                AppR.drawable.baseline_check_circle_dark_24,
                AppR.drawable.outline_radio_button_unchecked_dark_24
            )
            textColor = MainConst.TEXT_LIGHT
            deleteColor = 0xFF808080.toInt()
        } else {
            checkAll.applyIcons(
                AppR.drawable.baseline_check_circle_black_24,
                AppR.drawable.outline_radio_button_unchecked_black_24
            )
            textColor = 0xFF1E66C8.toInt()
            deleteColor = 0xFFDADADA.toInt()
        }
        countText?.setText(TextFormat.countLabel(done, on))
        this.checkAll?.applyChecked(done >= on, animated)
        val deleteButton = this.deleteButton ?: return
        if (done > 0) {
            deleteButton.setEnabled(true)
            this.deleteButton?.setTextColor(textColor)
        } else {
            deleteButton.setEnabled(false)
            this.deleteButton?.setTextColor(deleteColor)
        }
        val editButton = this.editButton ?: return
        if (done == 1) {
            editButton.setEnabled(true)
            this.editButton?.setTextColor(textColor)
        } else {
            editButton.setEnabled(false)
            this.editButton?.setTextColor(deleteColor)
        }
    }

    fun postRefresh() {
        if (subGrid == null) {
            return
        }
        post(Runnable { placeSubGrid() })
    }

    fun leaveEditMode(): Boolean {
        val quickAdapter = subAdapter
        if (quickAdapter == null || !quickAdapter.editMode) {
            return false
        }
        quickAdapter.applyEditMode(-1, false)
        setEditView(false)
        return true
    }

    fun setColor(night: Boolean) {
        if (subGrid != null) {
            val dark = ColorUtil.isDarkPage(darkPage)
            val relativeLayout = headerBar ?: return
            if (dark) {
                relativeLayout.setBackgroundColor(0xFF000000.toInt())
                actionBar?.setBackgroundColor(0xFF000000.toInt())
                subGrid?.setBackgroundColor(0xFF212121.toInt())
                countText?.setTextColor(MainConst.TEXT_LIGHT)
                cornerTop1?.setBackgroundResource(AppR.drawable.round_top_left_b)
                cornerTop2?.setBackgroundResource(AppR.drawable.round_top_right_b)
                cornerBottomLeft?.setBackgroundResource(AppR.drawable.round_bot_left_b)
                cornerBottomRight?.setBackgroundResource(AppR.drawable.round_bot_right_b)
                deleteButton?.setBackgroundResource(AppR.drawable.selector_normal_dark)
                deleteButton?.setTextColor(MainConst.TEXT_LIGHT)
                editButton?.setBackgroundResource(AppR.drawable.selector_normal_dark)
                editButton?.setTextColor(MainConst.TEXT_LIGHT)
            } else {
                relativeLayout.setBackgroundColor(MainConst.ICON_LIGHT)
                actionBar?.setBackgroundColor(MainConst.ICON_LIGHT)
                subGrid?.setBackgroundColor(Color.WHITE)
                countText?.setTextColor(0xFF000000.toInt())
                cornerTop1?.setBackgroundResource(AppR.drawable.round_top_left_g)
                cornerTop2?.setBackgroundResource(AppR.drawable.round_top_right_g)
                cornerBottomLeft?.setBackgroundResource(AppR.drawable.round_bot_left_g)
                cornerBottomRight?.setBackgroundResource(AppR.drawable.round_bot_right_g)
                deleteButton?.setBackgroundResource(AppR.drawable.selector_normal)
                deleteButton?.setTextColor(0xFF1E66C8.toInt())
                editButton?.setBackgroundResource(AppR.drawable.selector_normal)
                editButton?.setTextColor(0xFF1E66C8.toInt())
            }
            if (!night) return
            val quickAdapter = subAdapter ?: return
            quickAdapter.notifyDataSetChanged()
        }
    }

    fun setDragPos(dragIndex: Int) {
        this.dragIndex = dragIndex
    }

    companion object {
    }
}
