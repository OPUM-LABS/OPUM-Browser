package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.list.ListKind
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateMapOf
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The model of the tab bar: the bar items [tabItems] (single tabs, and groups whose members are in
 * [WebTabItem.groupTabs]), built from the flat tab list [shownItems] by [applyList]; the selected tab ([selectedPos] flat
 * index, [shownIndex] bar position); and the look prefs. It replaces the RecyclerView adapter the bar had
 * (`WebTabBarAdapter` stays for the tab-list popup and the guide); the Compose [ComposeTabBar] draws it and watches
 * [version], which every change ([notifyAllTabs], [notifyChanged], [notifyInserted], [notifyMoved], [redrawAll]) bumps.
 * The tab bar's callbacks to the activity are [Listener]. Favicons are loaded with the list loader into [icons] (keyed by
 * tab id).
 */
class WebTabBar(
    context: Context?,
    list: MutableList<WebTabItem?>?,
    shownIndex: Int,
    onStartPage: Boolean,
    barColorParam: Int,
    tintColorParam: Int,
    tabBarListener: Listener?
) {
    var frozenCount: Int = 0
    var appContext: Context?
    /** The view that draws this model (for `post`, scrolling). */
    var composeBar: ComposeTabBar? = null
    var shownItems: MutableList<WebTabItem?>? = null
    var shownIndex: Int = 0
    var tabItems: ArrayList<WebTabItem?>? = null
    var selectedPos: Int = 0
    var darkPage: Boolean
    var barListener: Listener?
    var barColor: Int
    var tintColor: Int
    var tintMode: Int
    var customStyle: Boolean = false
    var customOutline: Boolean = false
    var customColor: Int = 0
    var customClose: Boolean = false
    var customWidth: Int = 0
    var listLoader: MainListLoader?
    var padStart: Int
    var padEnd: Int
    var padSmall: Int
    var changeListener: ChangeListener? = null

    /** Bumped on every change; the bar redraws from it. */
    var version by mutableIntStateOf(0)
    /** Favicons by tab id. */
    val icons: SnapshotStateMap<Long, Bitmap> = mutableStateMapOf()

    private fun bump() { version++ }
    fun notifyAllTabs() = bump()
    fun notifyChanged(position: Int) = bump()
    fun notifyInserted(position: Int) = bump()
    fun notifyMoved(from: Int, to: Int) = bump()
    fun notifyAllTabsNow() { if (appContext != null) notifyAllTabs() }

    interface ChangeListener {
        fun onChanged()
    }

    interface Listener {
        fun onListChanged()

        /** Close (or group menu) button of the tab with flat index [position]. */
        fun onCloseTab(position: Int, view: View?, isGroup: Boolean)

        /** Long press on a tab: [position] flat index, [i2] bar position. The bar starts the drag itself. */
        fun onTabLongPress(view: View?, position: Int, dragFrom: Int, isGroup: Boolean)

        /** Tap on a tab: [x] centre x, [i2] flat index, [i3] bar position. */
        fun onTabClick(x: Int, position: Int, width: Int, isGroup: Boolean)

        fun onTabsMerged(position: Int, tabs: ArrayList<WebTabItem?>?)
    }

    init {
        var barColor = barColorParam
        var tintColor = tintColorParam
        if (ColorUtil.isDarkBarIcons(barColor, onStartPage)) {
            barColor = 0
            tintColor = 0
        }
        this.appContext = context
        this.darkPage = ColorUtil.isDarkPage(onStartPage)
        this.barColor = barColor
        this.tintColor = if (barColor == 0) 0 else tintColor
        this.tintMode = ColorUtil.barTint(barColor, onStartPage)
        this.barListener = tabBarListener
        this.padStart = Math.round(ScreenUtil.dpToPx(this.appContext, 44.0f))
        this.padEnd = Math.round(ScreenUtil.dpToPx(this.appContext, 32.0f))
        this.padSmall = Math.round(ScreenUtil.dpToPx(this.appContext, 8.0f))
        try {
            applyList(shownIndex, list)
        } catch (_: Exception) {
            barListener?.onListChanged()
        }
        this.listLoader = MainListLoader(this.appContext, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {}

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (childItem == null || !ImageUtil.isBitmapOk(bitmap)) return
                icons[childItem.id] = bitmap
            }
        })
    }

    fun itemAt(pos: Int): WebTabItem? {
        try {
            val tabItems = this.tabItems
            if (tabItems == null || pos < 0 || pos >= tabItems.size) {
                return null
            }
            return tabItems[pos]
        } catch (_: Exception) {
            return null
        }
    }

    fun barPosOf(currentTabIndex: Int): Int {
        val tabItems = this.tabItems
        val size = if (tabItems == null) 0 else tabItems.size
        if (tabItems == null || size == 0) return -1
        val list = shownItems ?: return -1
        if (list.isEmpty()) return -1
        val shownIndex = this.shownIndex
        var selectedPos = this.selectedPos
        if (shownIndex == currentTabIndex) {
            return selectedPos
        }
        if (selectedPos < 0) {
            selectedPos = 0
        } else if (selectedPos >= size) {
            selectedPos = size - 1
        }
        if (shownIndex < currentTabIndex) {
            val forwardIndex: Int = findForward(currentTabIndex, tabItems, size, selectedPos)
            return if (forwardIndex != -1) forwardIndex else findBackward(tabItems, currentTabIndex, selectedPos - 1)
        }
        val backwardIndex: Int = findBackward(tabItems, currentTabIndex, selectedPos)
        return if (backwardIndex != -1) backwardIndex else findForward(currentTabIndex, tabItems, size, selectedPos + 1)
    }

    fun shownAt(position: Int): WebTabItem? {
        try {
            val list = shownItems
            if (list != null && position >= 0 && position < list.size) {
                return list[position]
            }
        } catch (e: Exception) {
            AppLog.skipped("WebTabBar.shownAt", e)
        }
        return null
    }

    /** Releases the loader and the references. */
    fun release() {
        frozenCount = count()
        listLoader?.let { mainListLoader ->
            mainListLoader.release()
            listLoader = null
        }
        appContext = null
        composeBar = null
        barListener = null
        shownItems = null
        tabItems = null
    }

    /** Moves bar item [from] to [i2]. */
    fun moveItem(from: Int, to: Int): Boolean {
        val tabItems = this.tabItems
        if (tabItems == null || from < 0 || to < 0 || from >= tabItems.size || to >= tabItems.size) {
            return false
        }
        val tab = tabItems.removeAt(from) ?: return false
        this.tabItems?.add(to, tab)
        notifyMoved(from, to)
        return true
    }

    /** Builds the bar items [notifyChanged] from the flat tab list: single tabs and groups (tabs sharing a group id in a row). */
    fun applyList(shownIndex: Int, list: MutableList<WebTabItem?>?) {
        val head: WebTabItem
        var shownTab: WebTabItem
        shownItems = list
        this.shownIndex = shownIndex
        var selectedPos = -1
        if (list.isNullOrEmpty()) {
            tabItems = null
            this.selectedPos = -1
            return
        }
        val tabs: ArrayList<WebTabItem?> = ArrayList()
        val it: MutableIterator<WebTabItem?> = list.iterator()
        var groupTabs: ArrayList<WebTabItem?>? = null
        var groupPos = 0
        var groupId: Long = 0
        while (it.hasNext()) {
            val tab = it.next() ?: continue
            val copy = WebTabItem()
            copy.parentId = tab.parentId
            copy.position = tab.position
            if (groupTabs != null) {
                val groupIdNow = tab.groupId
                if (groupIdNow == 0L || groupIdNow != groupId) {
                    if (groupTabs.size == 1) {
                        shownTab = groupTabs[0] as WebTabItem
                        shownTab.groupTabs = null
                    } else {
                        shownTab = WebTabItem()
                        shownTab.groupTabs = groupTabs
                    }
                    shownTab.groupPos = groupPos
                    tabs.add(shownTab)
                    groupPos++
                    groupTabs = null
                }
            }
            if (shownIndex == tab.position) {
                selectedPos = groupPos
            }
            if (tab.groupId != 0L) {
                if (groupTabs == null) {
                    groupTabs = ArrayList()
                }
                groupTabs.add(copy)
            } else {
                copy.groupPos = groupPos
                tabs.add(copy)
                groupPos++
            }
            groupId = tab.groupId
        }
        if (groupTabs != null) {
            if (groupTabs.size == 1) {
                head = groupTabs[0] as WebTabItem
                head.groupTabs = null
            } else {
                head = WebTabItem()
                head.groupTabs = groupTabs
            }
            tabs.add(head)
        }
        tabItems = tabs
        this.selectedPos = selectedPos
    }

    /** A new favicon bitmap for the tab with flat index [index] (the page reported its icon). */
    fun setIcon(webTabItem: WebTabItem?, index: Int, bitmap: Bitmap?) {
        if (webTabItem == null || !ImageUtil.isBitmapOk(bitmap)) return
        icons[webTabItem.uid] = bitmap
    }

    /** Asks the loader for the favicon of [webTabItem] (a web page) if it is not known yet. */
    fun loadIcon(webTabItem: WebTabItem, view: View?, pos: Int) {
        if (icons.containsKey(webTabItem.uid) || listLoader == null || view == null) return
        val url = webTabItem.tabUrl
        if (url.isNullOrEmpty() || url.startsWith("file:///") || url.startsWith("/data/")) return
        val child = ChildItem()
        child.listType = ListKind.TAB_BAR
        child.itemType = 11
        child.id = webTabItem.uid
        child.path = url
        child.position = pos
        val cached = MainListLoader.cachedIconFor(child)
        if (ImageUtil.isBitmapOk(cached)) { icons[webTabItem.uid] = cached; return }
        listLoader?.enqueue(child, view)
    }

    /** Re-reads the list after the tabs, the selection or the look changed. */
    fun applyTint(list: MutableList<WebTabItem?>?, shownIndex: Int, onStartPage: Boolean, barColor: Int, tintColor: Int, reset: Boolean) {
        var barColor = barColor
        var tintColor = tintColor
        if (ColorUtil.isDarkBarIcons(barColor, onStartPage)) {
            barColor = 0
            tintColor = 0
        }
        listLoader?.clearQueue()
        val shown: MutableList<WebTabItem?>? = if (reset) null else shownItems
        if (reset || shown.isNullOrEmpty()) {
            try {
                applyList(shownIndex, list)
            } catch (_: Exception) {
                barListener?.onListChanged()
            }
        } else {
            selectedPos = barPosOf(shownIndex)
            this.shownIndex = shownIndex
        }
        darkPage = ColorUtil.isDarkPage(onStartPage)
        this.barColor = barColor
        this.tintColor = if (barColor != 0) tintColor else 0
        tintMode = ColorUtil.barTint(barColor, onStartPage)
        notifyAllTabs()
    }

    /**
     * Rebuilds the flat tab order [.f] from the bar items [.h] (single tabs and groups
     * with children in [WebTabItem.groupTabs]): renumbers every tab, re-links it to the previous tab ([WebTabItem.parentId]),
     * saves tabs whose link changed, tracks the current tab, and with `notify` refreshes the
     * range of bar positions that changed.
     */
    fun rebuild(notify: Boolean) {
        val bar = tabItems
        if (bar.isNullOrEmpty()) {
            shownItems = null
            shownIndex = 0
            selectedPos = -1
            if (barListener != null) {
                barListener?.onTabsMerged(0, null)
            }
            return
        }
        val flat: ArrayList<WebTabItem?> = ArrayList()
        var changedTabs: ArrayList<WebTabItem?>? = null
        var prevUid: Long = -1
        var index = 0 // position in the flat tab list
        var barPos = 0 // position in the tab bar
        var current = 0
        var currentBar = -1
        var anyChanged = false
        for (entry in bar) {
            if (entry == null) {
                continue
            }
            val members: MutableList<WebTabItem?> = entry.groupTabs ?: mutableListOf(entry)
            var changed = false
            var any = false
            for (member in members) {
                if (member == null) {
                    continue
                }
                val real = shownAt(member.position) ?: continue
                any = true
                if (shownIndex == real.position) {
                    current = index
                    currentBar = barPos
                }
                real.parentId = prevUid
                real.position = index
                member.position = index
                if (member.inGroup || member.parentId != prevUid) {
                    member.parentId = prevUid
                    member.inGroup = false
                    if (changedTabs == null) {
                        changedTabs = ArrayList()
                    }
                    val save = WebTabItem()
                    save.uid = real.uid
                    save.parentId = real.parentId
                    save.groupId = real.groupId
                    save.groupName = real.groupName
                    save.groupColor = real.groupColor
                    save.position = real.position
                    changedTabs.add(save)
                    changed = notify
                }
                flat.add(real)
                prevUid = real.uid
                index++
            }
            if (entry.groupTabs == null && !any) {
                continue
            }
            if (changed || entry.groupPos != barPos) {
                entry.groupPos = barPos
                if (notify) anyChanged = true
            }
            barPos++
        }
        if (anyChanged) bump()
        if (!changedTabs.isNullOrEmpty()) {
            DbBookTab.updateTabs(appContext, (changedTabs))
        }
        shownItems = flat
        shownIndex = current
        selectedPos = currentBar
        if (barListener != null) {
            barListener?.onTabsMerged(current, flat)
        }
    }

    fun count(): Int {
        val frozenCount = this.frozenCount
        if (frozenCount != 0) {
            return frozenCount
        }
        val tabItems = this.tabItems ?: return 0
        return tabItems.size
    }

    /** The tab list changed (tab added / removed): rebuild, redraw, then tell [tabBarChangeListener]. */
    fun updateList(
        list: MutableList<WebTabItem?>?,
        groupSelected: Int,
        currentTabIndex: Int,
        animate: Boolean,
        tabBarChangeListener: ChangeListener?
    ) {
        if (changeListener == null) {
            changeListener = tabBarChangeListener
            val selectedPos = this.selectedPos
            val barPos = barPosOf(currentTabIndex)
            val items = this.tabItems
            val size = if (items != null) items.size else 0
            try {
                applyList(groupSelected, list)
            } catch (_: Exception) {
                barListener?.onListChanged()
            }
            val tabItems = this.tabItems
            val tabCount = if (tabItems != null) tabItems.size else 0
            val bar = composeBar ?: return
            notifyAllTabs()
            bar.post {
                val listener = changeListener
                if (appContext != null && listener != null) {
                    listener.onChanged()
                    changeListener = null
                }
            }
        }
    }

    /** Redraws every tab. */
    fun redrawAll() = bump()

    /** Redraws the tab at bar position [position]. */
    fun redrawAt(position: Int) = bump()

    companion object {
        @JvmStatic
        fun findForward(currentTabIndex: Int, tabs: ArrayList<WebTabItem?>?, end: Int, index: Int): Int {
            var index = index
            var indexNow = index
            while (index < end) {
                (tabs?.get(index))?.let { tabItem ->
                    val groupTabs = tabItem.groupTabs
                    if (groupTabs != null) {
                        for (tab in groupTabs) {
                            if (tab != null && tab.position == currentTabIndex) {
                                return indexNow
                            }
                        }
                        indexNow++
                    } else {
                        if (tabItem.position == currentTabIndex) {
                            return indexNow
                        }
                        indexNow++
                    }
                }
                index++
            }
            return -1
        }

        /** Flat index of the first tab of bar item [webTabItem]. */
        @JvmStatic
        fun groupColor(webTabItem: WebTabItem): Int {
            val groupTabs = webTabItem.groupTabs ?: return webTabItem.position
            return if (groupTabs.isEmpty()) webTabItem.position else (groupTabs[0] as WebTabItem).position
        }

        @JvmStatic
        fun colorIndex(color: Int, darkUi: Boolean): Int {
            var color = color
            if (color == 0) {
                color = -65536
            }
            val length = MainConst.iconColors.size
            for (index in 0..<length) {
                if (color == MainConst.iconColors[index]) {
                    return if (color == 0xFF000000.toInt() && darkUi) R.drawable.baseline_folder_2_black_24 else MainConst.folderIcons[index]
                }
            }
            return MainConst.folderIcons[0]
        }

        @JvmStatic
        fun findBackward(tabs: ArrayList<WebTabItem?>?, currentTabIndex: Int, selectedPos: Int): Int {
            var selectedPos = selectedPos
            var indexValue = selectedPos
            while (selectedPos > -1) {
                (tabs?.get(selectedPos))?.let { tabItem ->
                    val groupTabs = tabItem.groupTabs
                    if (groupTabs != null) {
                        for (tab in groupTabs) {
                            if (tab != null && tab.position == currentTabIndex) {
                                return indexValue
                            }
                        }
                        indexValue--
                    } else {
                        if (tabItem.position == currentTabIndex) {
                            return indexValue
                        }
                        indexValue--
                    }
                }
                selectedPos--
            }
            return -1
        }
    }
}
