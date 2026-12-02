package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.quick.QuickView.Companion.topics
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import java.util.ArrayList
import android.view.View
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.countInFolder
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.itemsInFolder
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.subItems
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.deletePath
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.moveToFolder
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl
import ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickHolder
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickListener
import ch.opumlabs.opumbrowser.quick.QuickDragListener
import ch.opumlabs.opumbrowser.ui.components.LoadCover

// Edit mode of [QuickView]: leaving edit mode and saving the dragged order.

internal fun QuickView.exitEditModeStep(): QuickListener {
    return object : QuickListener {
        override fun isLandscape(): Boolean {
            val topicList: Array<String?>? = topics
            val quickViewListener = quickListener
            return if (quickViewListener == null) isLandscape(ctx) else quickViewListener.isLandscape()
        }

        override fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean) {
            if (quickListener == null || editing) {
                return
            }
            exitEditMode()
            quickListener?.showLinkDialog(quickItem, isFolder)
        }

        override fun hasTransNews(): Boolean {
            val quickViewListener = quickListener ?: return false
            return quickViewListener.hasTransNews()
        }

        override fun openNewsItem(quickItem: QuickItem?) {
            if (quickListener == null || editing) {
                return
            }
            exitEditMode()
            quickListener?.openNewsItem(quickItem)
        }

        override fun newsListType(): Int {
            return newsProgress
        }

        override fun openNewsSettings() {
            if (quickListener == null || editing) {
                return
            }
            exitEditMode()
            quickListener?.runQuickAction2()
        }

        override fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?) {
            val quickViewListener = quickListener ?: return
            quickViewListener.translateNews(list)
        }

        override fun onItemClick(quickHolder: QuickHolder?, position: Int) {
            var width: Int
            val height: Int
            val widthValue: Int
            val heightValue: Int
            if (loading) return
            val quickAdapter = itemAdapter ?: return
            if (quickListener == null || editing) return
            if (quickAdapter.editMode) {
                val quickItem = quickAdapter.itemAt(position)
                if (quickItem != null && quickItem.itemKind == 0) {
                    quickItem.isChecked = !quickItem.isChecked
                    quickAdapter.applyEditAlpha(position, true)
                }
                controlPanel?.let { quickControl ->
                    quickControl.setCount(quickAdapter.checkedCount(), quickAdapter.bookCount())
                    return
                }
                return
            }
            val quickItem = quickAdapter.itemAt(position) ?: return
            if (!quickItem.isFolder) {
                val itemKind = quickItem.itemKind
                if (itemKind == 0) {
                    quickListener?.openSearchSource(itemKind, UrlExtract.normalizeUrl(null, quickItem.path))
                    return
                }
                if (itemKind == 1) {
                    quickListener?.openSearchSource(itemKind, null)
                    return
                }
                if (itemKind != 3 || !SyncSettings.secretMode.value || gridView == null || secretShown) {
                    return
                }
                secretShown = true
                editPending = true
                runInBackground(scrollToNewsItemTask())
                return
            }
            val webBody = quickListener?.webBody() ?: return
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
                width = this@exitEditModeStep.width / 2
                height = this@exitEditModeStep.height / 2
                widthValue = minSize
                heightValue = widthValue
            } else {
                val viewWidth = view.width
                val viewHeight = view.height
                view.getLocationOnScreen(location)
                width = (viewWidth / 2) + (location[0] - screenX)
                height = ((viewHeight / 2) + (location[1] - screenY)) - MainApp.dp8
                if (isRtl(ctx)) {
                    width = this@exitEditModeStep.width - width
                }
                widthValue = viewWidth
                heightValue = viewHeight
            }
            quickListener?.openFolder(
                (screenX - paddingStart) + width,
                (screenY - paddingTop) + height,
                widthValue,
                quickItem.path,
                heightValue
            )
        }

        override fun onEditMode(enabled: Boolean) {
            val quickView = this@exitEditModeStep
            if (quickView.quickListener == null || !ZtwoSettings.newsAllow.value) {
                return
            }
            ZtwoSettings.edit(quickView.ctx) { set(ZtwoSettings.newsAllow, false) }
            if (ZtwoSettings.newsUse.value != enabled) {
                ZtwoSettings.edit(quickView.ctx) { set(ZtwoSettings.newsUse, enabled) }
            }
            quickView.applyNewsChange(true)
            if (ZtwoSettings.newsUse.value) {
                quickView.quickListener?.addRssButton()
            }
        }

        override fun onItemLongClick(quickHolder: QuickHolder?, position: Int) {
            if (loading) return
            val quickAdapter = itemAdapter ?: return
            if (quickListener == null || editing) return
            if (!quickAdapter.editMode) {
                quickAdapter.applyEditMode(position, true)
                setButtonView(false)
                quickListener?.setQuickMode(true)
            }
            val quickItem = itemAdapter?.itemAt(position)
            if (quickItem == null || quickItem.itemKind != 0) return
            val grid = gridView ?: return
            grid.startDrag(quickHolder)
        }
    }
}

internal fun QuickView.saveOrderStep(): QuickDragListener {
    fun saveOrderUiStep(): Runnable {
        return Runnable {
            val quickAdapter = itemAdapter
            if (quickAdapter == null || this.loadCover != null || !quickAdapter.saveOrder(gridView)) return@Runnable
            val quickViewListener = quickListener ?: return@Runnable
            quickViewListener.loadSearchItems()
        }
    }
    fun saveOrderTask(): Runnable {
        fun rescroll() {
            if (itemAdapter == null) {
                return
            }
            if (this.scrolledOnce) {
                scheduleScroll()
                itemAdapter?.notifyDataSetChanged()
                quickListener?.loadSearchItems()
            }
            exitEditMode()
            this.loadCover?.let { loadCover ->
                loadCover.release()
                removeView(this.loadCover)
                this.loadCover = null
            }
            itemPending = false
        }
        return Runnable {
            var scrolledOnce: Boolean
            val quickAdapter = itemAdapter
            if (quickAdapter == null) {
                return@Runnable
            }
            val scrollPos = this.scrollPos
            val scrollOffset = this.scrollOffset
            val items = quickAdapter.items
            val footerStart = if (quickAdapter.hasHeader) 1 else 0
            val size = if (items == null) 0 else items.size - quickAdapter.footerCount
            val inRange = items != null && scrollPos >= footerStart && scrollOffset >= footerStart && scrollPos < size && scrollOffset < size
            val firstItem = if (inRange) quickAdapter.itemAt(scrollPos) else null
            val target = if (firstItem != null) quickAdapter.itemAt(scrollOffset) else null
            if (firstItem == null || target == null || quickAdapter.orderBusy) {
                scrolledOnce = false
            } else {
                quickAdapter.orderBusy = true
                val isFolder = firstItem.isFolder
                val isFolderNow = target.isFolder
                val context = quickAdapter.appContext
                if (!isFolder) {
                    if (isFolderNow) {
                        val folderCount = countInFolder(context, target.path)
                        if (folderCount == 0) {
                            quickAdapter.orderBusy = false
                            scrolledOnce = false
                        } else {
                            moveToFolder(quickAdapter.appContext, folderCount, target.path, firstItem.path)
                            target.subItems = subItems(quickAdapter.appContext, target.path)
                            quickAdapter.items?.remove(firstItem)
                            quickAdapter.orderBusy = false
                        }
                    } else {
                        DbBookQuick.addToFolder(context, firstItem.path, target, null, 0)
                        target.subItems = subItems(quickAdapter.appContext, target.path)
                        quickAdapter.items?.remove(firstItem)
                        quickAdapter.orderBusy = false
                    }
                    scrolledOnce = true
                } else if (isFolderNow) {
                    var folderCount = countInFolder(context, target.path)
                    val quickItems: ArrayList<QuickAdapter.QuickItem?>? = if (folderCount == 0) null else itemsInFolder(quickAdapter.appContext, firstItem.path)
                    if (folderCount == 0 || quickItems.isNullOrEmpty()) {
                        quickAdapter.orderBusy = false
                        scrolledOnce = false
                    } else {
                        val itemCount = quickItems.size
                        var index = 0
                        while (index < itemCount) {
                            val item = quickItems[index]
                            index++
                            if (item == null) {
                                continue
                            }
                            moveToFolder(quickAdapter.appContext, folderCount, target.path, item.path)
                            folderCount++
                        }
                        deletePath(quickAdapter.appContext, firstItem.path, false)
                        target.subItems = subItems(quickAdapter.appContext, target.path)
                        quickAdapter.items?.remove(firstItem)
                        quickAdapter.orderBusy = false
                        scrolledOnce = true
                    }
                } else {
                    val quickItems: ArrayList<QuickAdapter.QuickItem?>? = itemsInFolder(context, firstItem.path)
                    if (quickItems.isNullOrEmpty()) {
                        quickAdapter.orderBusy = false
                        scrolledOnce = false
                    } else {
                        val itemCount = quickItems.size
                        var folderCount = 0
                        var index = 0
                        var first = true
                        while (index < itemCount) {
                            val quickItem = quickItems[index] as QuickItem
                            index++
                            val appContext = quickAdapter.appContext
                            if (first) {
                                DbBookQuick.addToFolder(
                                    appContext,
                                    quickItem.path,
                                    target,
                                    firstItem.label,
                                    firstItem.color
                                )
                                first = false
                            } else {
                                moveToFolder(appContext, folderCount, target.path, quickItem.path)
                            }
                            folderCount++
                        }
                        deletePath(quickAdapter.appContext, firstItem.path, false)
                        target.subItems = subItems(quickAdapter.appContext, target.path)
                        quickAdapter.items?.remove(firstItem)
                        quickAdapter.orderBusy = false
                        scrolledOnce = true
                    }
                }
            }
            this.scrolledOnce = scrolledOnce
            this.scrolledOnce = quickAdapter.saveOrder(null) || this.scrolledOnce
            post { rescroll() }
        }
    }
    return object : QuickDragListener {
        override fun onDragState(state: Int) {
            loading = false
            if (state == 2) {
                loading = true
            } else if (state == 0 && itemAdapter != null && this@saveOrderStep.loadCover == null) {
                post(saveOrderUiStep())
            }
        }

        override fun onMove(from: Int, to: Int): Boolean {
            val quickAdapter = itemAdapter
            if (quickAdapter == null || this@saveOrderStep.loadCover != null) {
                return false
            }
            return quickAdapter.moveItem(from, to)
        }

        override fun onMerge(from: Int, to: Int) {
            if (itemAdapter == null) {
                return
            }
            itemPending = true
            if (this@saveOrderStep.loadCover == null) {
                val loadCover = LoadCover(
                    ctx ?: return,
                    MainConst.TEXT_LIGHT,
                    Math.round(MainApp.dp16 / 8.0f),
                    MainApp.dp16 shl 1
                )
                this@saveOrderStep.loadCover = loadCover
                loadCover.setVisibility(View.GONE)
                this@saveOrderStep.loadCover?.setBackColor(0xA1000000.toInt())
                this@saveOrderStep.loadCover?.setOnClickListener(consumeCoverClick())
                addView(this@saveOrderStep.loadCover, -1, -1)
                this@saveOrderStep.loadCover?.showCover(true, 1.0f, 200L)
            }
            scrollPos = from
            scrollOffset = to
            runInBackground(saveOrderTask())
        }
    }
}

fun QuickView.exitEditMode(): Boolean {
    val quickAdapter = itemAdapter
    if (quickAdapter == null || quickListener == null || !quickAdapter.editMode) {
        return false
    }
    quickAdapter.applyEditMode(-1, false)
    setButtonView(false)
    quickListener?.setQuickMode(false)
    return true
}

fun QuickView.setQuickEditMode(dragIndex: Int) {
    val quickAdapter = itemAdapter
    if (quickAdapter == null || quickListener == null || gridView == null) {
        return
    }
    if (!quickAdapter.editMode) {
        quickAdapter.editMode = true
        val quickItem = quickAdapter.itemAt(dragIndex)
        if (quickItem != null && quickItem.itemKind == 0) {
            quickItem.isChecked = true
        }
        quickAdapter.notifyDataSetChanged()
    }
    setButtonView(false)
    quickListener?.setQuickMode(true)
    this.dragIndex = dragIndex
    gridView?.postDelayed(Runnable { dragScroll() }, 200L)
}
