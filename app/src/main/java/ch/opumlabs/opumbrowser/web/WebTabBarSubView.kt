package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.view.MyBarFrame

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.quick.TabDragListener
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import ch.opumlabs.opumbrowser.view.MyFadeListener
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.BrowserTabBarSubListener
import java.util.ArrayList
import kotlin.math.max
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.main.ColorUtil

/**
 * The popup under a tab group in the tab bar: the group's tabs in a row, in Compose. It covers the page (a tap outside
 * closes it) and holds a [ComposeTabBar] bound to its own [WebTabBar] model of the group. Tap a tab: switch to it and
 * close the popup; the close button or a vertical flick closes the tab (kept for undo); a long press drags the tab:
 * moving it in the row reorders the group, and dragging it out of the popup (the popup fades away and a floating copy
 * follows the finger) and letting go there takes it out of the group, next to it in the tab bar.
 * The fields the activity reads keep their old names; [popupFrame] is the popup frame (open / fade state).
 */
class WebTabBarSubView(context: Context) : ComposeOverlay(context) {
    var dragMoved: Boolean = false
    var dragFrom: Int = 0
    var dragTo: Int = 0
    var swipeArmed: Boolean = false
    var dropPos: Int = 0
    var hostContext: Context? = null
    var subListener: TabBarSubListener? = null
    var anchorPos: Int = 0
    var frameSize: Int = 0
    var onStartPage: Boolean = false
    var tintColor: Int = 0
    var tintColor2: Int = 0
    var allTabs: ArrayList<WebTabItem?>? = null
    var selectedTab: Int = 0
    var groupStart: Int = 0
    var groupOffset: Int = 0
    /** The popup frame: [PopupFrame.isClosed] is true while it is hidden. */
    var popupFrame: PopupFrame? = null
    var tabBar: ComposeTabBar? = null
    var tabAdapter: WebTabBar? = null
    var closeBusy: Boolean = false
    var groupTabs: MutableList<WebTabItem?>? = null
    var groupSelected: Int = 0
    var closedPos: Int = 0
    var closedItem: WebTabItem? = null
    var dropLeft: Int = 0
    var dropTop: Int = 0
    var dropRight: Int = 0
    var dropBottom: Int = 0

    private var shown by mutableStateOf(false)
    private var outside by mutableStateOf(false)
    private var plusAtEnd = false
    private var showPlus = false
    private var frameY = 0
    private var frameHeight = 0
    private var background = 0
    /** The popup is light (dark icons and text on it). */
    private var lightFrame = true
    private var border = 0
    private var barOffsetStart = 0
    private var barOffsetEnd = 0
    private var chipTitle by mutableStateOf<String?>(null)
    private var chipX by mutableFloatStateOf(0f)
    private var chipY by mutableFloatStateOf(0f)
    private var dropOutside = false
    private val handler = Handler(Looper.getMainLooper())

    /** Open / fade state of the popup, as the old `MyTabFrame` had it: [j] shows or hides it, then calls the listener. */
    inner class PopupFrame {
        var isClosed: Boolean = true

        fun setOpen(anchorPos: Int, frameSize: Int, newShown: Boolean, myFadeListener: MyFadeListener?) {
            isClosed = !newShown
            shown = newShown
            handler.postDelayed({ myFadeListener?.onFadeEnd(newShown) }, 160)
        }

    }

    fun setOpenTask() {
        popupFrame?.let { frame ->
            frame.setOpen(anchorPos, frameSize, true, null)
            val groupSelected = this.groupSelected
            if (groupSelected > 1) {
                tabBar?.scrollTo(groupSelected)
            }
        }
    }

    fun removeTabBarSubViewStep(): MyFadeListener {
        return object : MyFadeListener {
            override fun onFadeEnd(shown: Boolean) {
                val listener = subListener
                if (!shown && listener != null) {
                    listener.activity().pageTabs.removeTabBarSubView()
                }
            }

            override fun onFadeStart(shown: Boolean, animate: Boolean) {}
        }
    }

    internal inner class TabListChange : WebTabBar.ChangeListener {
        override fun onChanged() {
            val bar = tabBar ?: return
            bar.postDelayed({ closeBusy = false }, 300L)
        }
    }

    fun scrollToGroup() {
        tabBar?.smoothScrollTo(groupSelected)
    }

    /** Implemented by BrowserTabBarSubListener; gives access to the owning activity.  */
    interface TabBarSubListener {
        fun activity(): WebViewActivity
    }

    /** The group's tabs, as copies indexed from 0; also finds the selected one ([groupSelected]). */
    private var subRealList: MutableList<WebTabItem?>?
        get() {
            val allTabs = this.allTabs
            var groupTabs: ArrayList<WebTabItem?>? = null
            val i = if (allTabs != null) groupStart else 0
            val tabItem: WebTabItem? = if (allTabs != null && i >= 0 && i < allTabs.size) allTabs[groupStart] else null
            if (allTabs != null && i >= 0 && i < allTabs.size && tabItem != null) {
                val groupId = tabItem.groupId
                if (groupId != 0L) {
                    val size = allTabs.size
                    for (pos in groupStart..<size) {
                        val tab = this.allTabs?.get(pos) ?: continue
                        if (tab.groupId != groupId) {
                            break
                        }
                        val copy = WebTabItem()
                        copy.uid = tab.uid
                        val groupPos = pos - groupStart
                        copy.position = groupPos
                        copy.tabUrl = tab.tabUrl
                        copy.tabTitle = tab.tabTitle
                        if (selectedTab == tab.position) {
                            groupSelected = groupPos
                        }
                        if (groupTabs == null) {
                            groupTabs = ArrayList()
                        }
                        groupTabs.add(copy)
                    }
                }
            }
            return groupTabs as MutableList<WebTabItem?>?
        }
        set(list) {
            if (list.isNullOrEmpty()) {
                return
            }
            val group: ArrayList<WebTabItem?> = ArrayList()
            var i = 0
            var selected = -1
            for (webTabItem in list) {
                if (webTabItem != null) {
                    val position = webTabItem.position
                    val groupTabs = this.groupTabs
                    val member =
                        if (groupTabs == null || position < 0 || position >= groupTabs.size) null else groupTabs[position]
                    if (member != null) {
                        if (this.groupSelected == member.position) {
                            selected = i
                        }
                        member.position = i
                        group.add(member)
                        i++
                    }
                }
            }
            this.groupTabs = group
            this.groupSelected = selected
            this.tabAdapter?.applyTint(group, selected, this.onStartPage, this.tintColor, this.tintColor2, true)
        }

    /** Writes the group's new child order (offset by this popup's position) back into the tab bar.  */
    fun setDrawList(list: MutableList<WebTabItem?>?) {
        if (list.isNullOrEmpty()) {
            return
        }
        var copy: ArrayList<WebTabItem?>? = null
        for (item in list) {
            if (item == null) {
                continue
            }
            val moved = WebTabItem()
            moved.position = item.position + groupStart
            moved.groupPos = item.groupPos + groupOffset
            if (copy == null) {
                copy = ArrayList()
            }
            copy.add(moved)
        }
        val listener = subListener ?: return
        val adapter = listener.activity().tabsState.tabBar ?: return
        val group: WebTabItem? = if (copy != null) adapter.itemAt(groupOffset) else null
        if (copy != null && group != null && group.groupTabs != null) {
            group.groupTabs = copy
        }
        adapter.rebuild(true)
    }

    /** Closes the tab at [i] in the group (kept in [closedItem] for undo when tab restore is on). */
    fun closeTab(closedPos: Int) {
        if (closeBusy || subListener == null || tabAdapter == null) return
        val list = this.groupTabs ?: return
        closeBusy = true
        try {
            if (BrowserSettings.tabRestore.value) {
                this.closedPos = closedPos
                closedItem = list[closedPos]
            }
            this.groupTabs?.removeAt(closedPos)
            val groupTabs = this.groupTabs
            val last = groupTabs == null || groupTabs.size < 2
            if (last) {
                (subListener as BrowserTabBarSubListener).onTabChecked(groupStart + closedPos, last)
                return
            }
            val groupSelected = this.groupSelected
            if (groupSelected >= 0 && closedPos <= groupSelected) {
                this.groupSelected = groupSelected - 1
            }
            renumberTabs()
            (subListener as BrowserTabBarSubListener).onTabChecked(groupStart + closedPos, last)
            tabAdapter?.updateList(this.groupTabs, this.groupSelected, closedPos, false, TabListChange())
        } catch (_: Exception) {
            closeBusy = false
        }
    }

    /** Frame position, background and border for the tab bar position preference. */
    private fun layoutFrame(body: MyWebBody) {
        val frame = PdfSettings.tabHeight.value + MainApp.dp16
        var top = 0
        var color = 0
        var stroke = 0
        when (BrowserSettings.tabBar.value) {
            1 -> {
                top = PdfSettings.tabHeight.value + MainApp.dp4
                val barTone = ColorUtil.barTint(tintColor, onStartPage)
                color = if (barTone == 0) -1 else if (barTone == 1) 0xFF000000.toInt() else barTone
                stroke = if (barTone == 0) 0xFF000000.toInt() else 0xFFB0B0B0.toInt()
                frameSize = 0
            }
            2 -> {
                top = PdfSettings.tabHeight.value + MainApp.dp4 + PdfSettings.topHeight.value
                val barTone = ColorUtil.barTint(tintColor, onStartPage)
                color = if (barTone == 0) -1 else if (barTone == 1) 0xFF000000.toInt() else barTone
                stroke = if (barTone == 0) 0xFF000000.toInt() else 0xFFB0B0B0.toInt()
                frameSize = 0
            }
            3, 4 -> {
                val extra = if (BrowserSettings.tabBar.value == 3) PdfSettings.tabHeight.value + PdfSettings.botHeight.value else PdfSettings.tabHeight.value
                top = (((body.rectBottom - body.rectTop) - frame) - max(MainApp.dp48, extra)) - MainApp.dp4
                val barTone = ColorUtil.barTint(0, onStartPage)
                color = if (barTone == 0) PrefEditor.withAlpha(-1, 0) else if (barTone == 1) PrefEditor.withAlpha(0xFF000000.toInt(), 0) else PrefEditor.withAlpha(0xFF000000.toInt(), 30)
                stroke = if (barTone == 0) 0xFF000000.toInt() else 0xFFB0B0B0.toInt()
                frameSize = frame
            }
        }
        // the bar the tab bar sits in decides the look, as in the theme (owner 2026-12-11: the popup was black on dark
        // pages and in the dark theme, white otherwise, whatever the bars looked like)
        val holder = (hostContext as? WebViewActivity)?.barsState?.let { if (BrowserSettings.tabBar.value == 1 || BrowserSettings.tabBar.value == 2) it.topBarFrame else it.bottomBarFrame }
        val tone = holder?.solidTone() ?: 0
        if (tone != 0) {
            color = tone or 0xFF000000.toInt()
            stroke = MyBarFrame.dividerFor(color)
        }
        lightFrame = if (tone != 0) ColorUtil.isLightColor(color) else ColorUtil.barTint(tintColor, onStartPage) == 0
        frameY = top
        frameHeight = frame
        background = color
        border = stroke
        val side = PdfSettings.tabAdd.value
        var left = 0
        var right = 0
        if (side == 3) right = MainApp.dp48 else if (side != 0) left = MainApp.dp48
        barOffsetStart = left
        barOffsetEnd = right
        val rectTop = top + MainApp.dp8
        dropLeft = left
        dropTop = rectTop
        dropRight = left + (body.rectEnd - right)
        dropBottom = rectTop + PdfSettings.tabHeight.value
    }

    /** Builds the popup for the group at bar position [groupOffset]: [anchorPos] centre x of the tapped tab, [allTabs] all tabs, [selectedTab] the current one, [groupStart] the first tab of the group. */
    fun open(
        myWebBody: MyWebBody?,
        anchorPos: Int,
        allTabs: ArrayList<WebTabItem?>?,
        selectedTab: Int,
        groupStart: Int,
        groupOffset: Int,
        tintFlag: Boolean,
        tintColor: Int,
        newTintColor: Int,
        tabBarSubListener: TabBarSubListener?
    ) {
        if (myWebBody == null) {
            return
        }
        subListener = tabBarSubListener
        this.allTabs = allTabs
        this.selectedTab = selectedTab
        this.groupStart = groupStart
        this.groupOffset = groupOffset
        onStartPage = tintFlag
        this.tintColor = tintColor
        tintColor2 = newTintColor
        groupSelected = -1
        groupTabs = subRealList
        this.anchorPos = anchorPos
        layoutFrame(myWebBody)
        tabAdapter = WebTabBar(hostContext, groupTabs, groupSelected, tintFlag, tintColor, newTintColor, applyListStep())
        val bar = ComposeTabBar(hostContext ?: context)
        tabBar = bar
        bar.allowMerge = false
        bar.swipeAny = true
        bar.adapter = tabAdapter
        tabAdapter?.composeBar = bar
        bar.dragListener = redrawAllStep()
        bar.dragReport = { phase, x, y, pos -> onDragReport(phase, x, y, pos) }
        bar.dragDrop = { pos -> onDragDrop(pos) }
        showPlus = PdfSettings.tabAdd.value != 0
        plusAtEnd = PdfSettings.tabAdd.value == 3
        popupFrame = PopupFrame()
        setPage({ AppState.darkUi }) { Popup() }
    }

    @androidx.compose.runtime.Composable
    private fun Popup() {
        val bar = tabBar ?: return
        val density = LocalDensity.current
        val corner = with(density) { MainApp.dp16.toDp() }
        val plus = with(density) { MainApp.dp48.toDp() }
        Box(
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { dismissAnimated() } },
        ) {
            // stays composed while faded out: the dragged tab's gesture lives in it
            val alpha by androidx.compose.animation.core.animateFloatAsState(if (shown && !outside) 1f else 0f, label = "popup")
            run {
                Surface(
                    modifier = Modifier
                        .offset { IntOffset(0, frameY) }
                        .graphicsLayer { this.alpha = alpha }
                        .fillMaxWidth().height(with(density) { frameHeight.toDp() })
                        .pointerInput(Unit) { detectTapGestures { } },
                    shape = RoundedCornerShape(corner), color = Color(background), shadowElevation = with(density) { MainApp.dp16.toDp() },
                    border = if (border != 0) BorderStroke(with(density) { MainApp.dp1.toDp() }, Color(border)) else null,
                ) {
                    Box(Modifier.padding(vertical = with(density) { MainApp.dp8.toDp() })) {
                        Box(
                            Modifier.fillMaxSize().padding(
                                start = with(density) { barOffsetStart.toDp() }, end = with(density) { barOffsetEnd.toDp() },
                            ),
                        ) { AndroidView(factory = { bar }, modifier = Modifier.fillMaxSize()) }
                        if (showPlus) {
                            Box(
                                Modifier.align(if (plusAtEnd) Alignment.CenterEnd else Alignment.CenterStart).width(plus).fillMaxSize()
                                    .pointerInput(Unit) { detectTapGestures { onPlus() } },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.foundation.Image(
                                    painterResource(if (lightFrame) ch.opumlabs.opumbrowser.R.drawable.outline_add_black_24 else ch.opumlabs.opumbrowser.R.drawable.outline_add_dark_24),
                                    contentDescription = null,
                                )
                            }
                        }
                    }
                }
            }
            chipTitle?.let { title ->
                Surface(
                    modifier = Modifier.offset { IntOffset(chipX.roundToInt(), chipY.roundToInt()) }
                        .width(with(density) { PdfSettings.tabWidth.value.toDp() }).height(with(density) { PdfSettings.tabHeight.value.toDp() }),
                    shape = RoundedCornerShape(corner), color = Color(background), shadowElevation = 8.dp,
                    border = BorderStroke(with(density) { MainApp.dp1.toDp() }, Color(if (border != 0) border else 0xFFB0B0B0.toInt())),
                ) {
                    Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        Text(title, maxLines = 1, color = Color(if (lightFrame) 0xFF000000.toInt() else -1))
                    }
                }
            }
        }
    }

    private fun onPlus() {
        val listener = subListener ?: return
        val groupSelected = this.groupSelected
        if (groupSelected >= 0) {
            (listener as BrowserTabBarSubListener).onTabPicked(groupStart + groupSelected, false)
            return
        }
        val list = groupTabs
        if (list.isNullOrEmpty()) {
            return
        }
        (listener as BrowserTabBarSubListener).onTabPicked((list.size + groupStart) - 1, true)
    }

    /** The tab being dragged: while it is out of the popup a floating copy follows the finger and the popup fades away. */
    private fun onDragReport(phase: Int, rawX: Float, rawY: Float, pos: Int) {
        val bar = tabBar ?: return
        when (phase) {
            0 -> {
                val real = tabAdapter?.shownAt(tabAdapter?.itemAt(pos)?.position ?: -1)
                chipTitle = null
                dropOutside = false
                subListener?.activity()?.pageButtons?.closeFloatingPopupMenu()
                if (real != null) chipTitle = WebViewActivity.tabTitleFor(hostContext, real) ?: ""
                chipTitle = null
            }
            1 -> {
                val where = IntArray(2)
                val mine = IntArray(2)
                bar.getLocationOnScreen(where)
                getLocationOnScreen(mine)
                val px = rawX + where[0] - mine[0]
                val py = rawY + where[1] - mine[1]
                val tabWidth = PdfSettings.tabWidth.value.toFloat()
                val tabHeight = PdfSettings.tabHeight.value.toFloat()
                val left = px - tabWidth / 2f
                val top = py - tabHeight / 2f
                val out = left + tabWidth < dropLeft || left > dropRight || top + tabHeight < dropTop || top > dropBottom
                if (out != outside) {
                    outside = out
                    bar.hideDragged = out
                }
                if (out) {
                    if (chipTitle == null) {
                        val real = tabAdapter?.shownAt(tabAdapter?.itemAt(pos)?.position ?: -1)
                        chipTitle = (if (real != null) WebViewActivity.tabTitleFor(hostContext, real) else null) ?: ""
                    }
                    chipX = left
                    chipY = top
                } else {
                    chipTitle = null
                }
            }
            2 -> {
                dropOutside = outside
                chipTitle = null
                bar.hideDragged = false
                if (!dropOutside) outside = false
            }
        }
    }

    /** A drag ended: outside the popup the tab leaves the group; true = handled. */
    private fun onDragDrop(pos: Int): Boolean {
        if (!dropOutside) return false
        dropOutside = false
        dropPos = pos
        pullOut()
        return true
    }

    /** A tab was dragged out of the group: move it next to the group in the tab bar.  */
    private fun pullOut() {
        val listener = subListener ?: return
        val activity = listener.activity()
        val groupPos = groupOffset
        val childPos = dropPos
        val adapter = activity.tabsState.tabBar ?: return
        val bar = adapter.tabItems
        val group: WebTabItem? = if (bar != null && groupPos >= 0 && groupPos < bar.size) adapter.itemAt(groupPos) else null
        val members = group?.groupTabs
        val child: WebTabItem? = if (!members.isNullOrEmpty() && childPos >= 0 && childPos < members.size) (members[childPos]) else null
        val real: WebTabItem? = if (child != null) adapter.shownAt(child.position) else null
        if (bar != null && group != null && members != null && child != null && real != null) {
            members.removeAt(childPos)
            ungroup(real, child)
            adapter.tabItems?.add(groupPos + 1, child)
            if (members.isEmpty()) {
                adapter.tabItems?.remove(group)
            } else if (members.size == 1) {
                // A group of one is dissolved into a plain tab.
                adapter.tabItems?.remove(group)
                val last = members[0]
                val lastReal: WebTabItem? = if (last != null) adapter.shownAt(last.position) else null
                if (last != null && lastReal != null) {
                    members.removeAt(0)
                    ungroup(lastReal, last)
                    adapter.tabItems?.add(groupPos, last)
                }
            }
            adapter.notifyChanged(groupPos)
            adapter.notifyInserted(groupPos + 1)
            adapter.rebuild(true)
        }
        if (activity.tabsState.tabBarSubView != null) {
            activity.tabsState.tabBarSubView?.post(CloseSubViewTask(activity))
        }
    }

    private class CloseSubViewTask(val activity: WebViewActivity) : Runnable {
        override fun run() {
            activity.pageTabs.closeTabBarSubView()
        }
    }

    private fun ungroup(real: WebTabItem, barItem: WebTabItem?) {
        real.groupId = 0L
        real.groupName = null
        real.groupColor = 0
        barItem?.inGroup = true
    }

    /** Fades the popup away and then asks the activity to remove it. */
    fun dismissAnimated() {
        val frame = popupFrame
        if (frame == null) {
            release()
        } else {
            frame.setOpen(anchorPos, frameSize, false, removeTabBarSubViewStep())
        }
    }

    /** Whether the popup is open (not hidden or fading). */
    fun isOpen(): Boolean = this.popupFrame?.isClosed == false

    /** Releases everything; the activity removes the view. */
    fun release() {
        handler.removeCallbacksAndMessages(null)
        tabAdapter?.let { adapter ->
            adapter.release()
            tabAdapter = null
        }
        tabBar = null
        popupFrame = null
        hostContext = null
        subListener = null
        groupTabs = null
        closedItem = null
    }

    /** Renumbers the group's tabs from 0. */
    fun renumberTabs() {
        val list: MutableList<WebTabItem?>? = (groupTabs)
        if (list.isNullOrEmpty()) {
            return
        }
        var position = 0
        for (webTabItem in list) {
            if (webTabItem != null) {
                webTabItem.position = position
                position++
            }
        }
    }

    private fun applyListStep(): WebTabBar.Listener {
        return object : WebTabBar.Listener {
            override fun onListChanged() {
                val adapter = tabAdapter ?: return
                try {
                    adapter.applyList(groupSelected, groupTabs)
                } catch (e: Exception) {
                    AppLog.skipped("WebTabBarSubView.onListChanged", e)
                }
            }

            override fun onCloseTab(position: Int, view: View?, isGroup: Boolean) {
                closeTab(position)
            }

            override fun onTabLongPress(view: View?, position: Int, dragFrom: Int, isGroup: Boolean) {
                val listener = subListener ?: return
                // Long press: show the tab's preview and start dragging it.
                listener.activity().pageTabs.showTabMenu(view, groupStart, position + groupStart, false)
                this@WebTabBarSubView.dragFrom = dragFrom
                dragTo = dragFrom
            }

            override fun onTabClick(x: Int, position: Int, width: Int, isGroup: Boolean) {
                val listener = subListener ?: return
                // Tab tapped: close the group popup and switch to it.
                val activity = listener.activity()
                activity.pageTabs.closeTabBarSubView()
                activity.selectTab(groupStart + position, true)
            }

            override fun onTabsMerged(position: Int, tabs: ArrayList<WebTabItem?>?) {}
        }
    }

    private fun redrawAllStep(): TabDragListener {
        fun redrawAll() {
            if (dragMoved) {
                dragMoved = false
                val adapter = tabAdapter ?: return
                if (dragFrom == dragTo) {
                    adapter.redrawAll()
                    return
                }
                val list = adapter.tabItems
                subRealList = list as MutableList<WebTabItem?>?
                setDrawList(list)
            }
        }
        return object : TabDragListener {
            override fun onDragState(state: Int) {
                if (state == 1) {
                    dragMoved = false
                    swipeArmed = true
                } else if (state == 2) {
                    dragMoved = true
                    swipeArmed = false
                } else if (state == 0 && dragMoved) {
                    post { redrawAll() }
                }
            }

            override fun onMove(from: Int, to: Int): Boolean {
                val adapter = tabAdapter ?: return false
                dragTo = to
                return adapter.moveItem(from, to)
            }

            override fun onMerge(from: Int, to: Int) {}

            override fun onSwiped(position: Int) {
                if (swipeArmed) {
                    swipeArmed = false
                    closeTab(position)
                }
            }

            override fun onSwipePos(state: Int) {
            }
        }
    }
}
