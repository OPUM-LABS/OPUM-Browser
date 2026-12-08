package ch.opumlabs.opumbrowser.ui.ssh

import android.view.View
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.quick.TabDragListener
import ch.opumlabs.opumbrowser.ssh.SshBarActions
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import ch.opumlabs.opumbrowser.view.MyBarFrame
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.web.SSH_START_TAB
import ch.opumlabs.opumbrowser.web.SSH_TAB_PREFIX
import ch.opumlabs.opumbrowser.web.WebTabBar
import ch.opumlabs.opumbrowser.web.WebTabItem

/**
 * Where the browser's bars and tab bar sit, read from the browser's own settings (2026-12-06, SSH mode): the SSH
 * screen lays out the same bars in the same order. The tab bar follows the same setting as in the browser (owner,
 * 2026-12-06): shown at its place when it is on, hidden when it is off (the overview and the bar buttons still lead
 * between the sessions).
 */
class SshBarLayout {
    val topIds: IntArray = TextFormat.parseIntList(MainSettings.topItems.value) ?: IntArray(0)
    val bottomIds: IntArray = TextFormat.parseIntList(MainSettings.botItems.value) ?: IntArray(0)
    /** The top bar sits at the bottom, above the bottom bar ("Address bar at the bottom"). */
    val topAtBottom: Boolean = PdfSettings.topToBottom.value
    val topHeight: Int = PdfSettings.topHeight.value
    val bottomHeight: Int = PdfSettings.botHeight.value
    val tabHeight: Int = PdfSettings.tabHeight.value

    /** 1 above the top bar, 2 below it, 3 above the bottom bars, 4 below them, 0 off (Settings › Tab bar). */
    val tabPlace: Int = BrowserSettings.tabBar.value.takeIf { it in 1..4 } ?: 0

    /** The address bar is at the bottom (in the bottom bar, or in the top bar shown at the bottom). */
    fun addressAtBottom(): Boolean {
        val inTop = topIds.contains(1)
        return (inTop && topAtBottom) || (!inTop && bottomIds.contains(1))
    }

    /**
     * The overview's cards start at the bottom, as the browser's tab overview's ("Tabs start",
     * `ZtwoSettings.tabCurrentPos`: 0 follow the address bar, 1 top, 2 bottom).
     */
    val cardsAtBottom: Boolean get() = when (ch.opumlabs.opumbrowser.pref.store.ZtwoSettings.tabCurrentPos.value) { 1 -> false; 2 -> true; else -> addressAtBottom() }

    /** Things in the top frame, top to bottom: "bar", "tabs". */
    val topParts: List<String> = buildList {
        if (tabPlace == 1) add(TABS)
        if (!topAtBottom && topIds.isNotEmpty()) add(TOP)
        if (tabPlace == 2) add(TABS)
    }

    /** "Bars side by side in landscape" (Settings › Layout), as the browser's (`MainActivity.updateSplitLand`). */
    private val barsSide: Boolean = PdfSettings.barsSide.value

    /**
     * The top bar shown at the bottom and the bottom bar share one row ([BOTH]) on a phone on its side, as in the
     * browser ([MyBarFrame] with `MainActivity.splitLand`): [landscape] is the screen held sideways, not in split screen.
     */
    fun sideBySide(landscape: Boolean): Boolean = landscape && barsSide && topAtBottom && topIds.isNotEmpty() && bottomIds.isNotEmpty()

    /** Things in the bottom frame, top to bottom; [side]: the two bars in one row ([sideBySide]). */
    fun bottomParts(side: Boolean): List<String> = buildList {
        if (tabPlace == 3) add(TABS)
        if (side) add(BOTH) else {
            if (topAtBottom && topIds.isNotEmpty()) add(TOP)
            if (bottomIds.isNotEmpty()) add(BOTTOM)
        }
        if (tabPlace == 4) add(TABS)
    }

    /** Height of a part in pixels; the shared row is as high as the higher of its two bars. */
    fun partHeight(part: String): Int = when (part) {
        TOP -> topHeight
        BOTTOM -> bottomHeight
        BOTH -> maxOf(topHeight, bottomHeight)
        else -> tabHeight
    }

    companion object {
        const val TOP = "top"
        const val BOTTOM = "bottom"
        const val TABS = "tabs"
        /** The top bar and the bottom bar side by side in one row ([sideBySide]). */
        const val BOTH = "both"
    }
}

/** The colour kind ([ColorUtil.barTint]) of the top or the bottom frame, as the browser's on its start page. */
fun sshBarTint(bottomFrame: Boolean, onStart: Boolean): Int =
    ColorUtil.barTint(if (bottomFrame || PdfSettings.topToBottom.value) ColorUtil.bottomBarColor() else 0, onStart)

/** The lighter tint that goes with [sshBarTint]. */
fun sshBarLight(bottomFrame: Boolean): Int =
    if (bottomFrame || PdfSettings.topToBottom.value) ColorUtil.bottomBarLight() else 0

/**
 * The frame's colour: the browser's bar tones; see-through (the transparency slider and Glass) only on the start
 * screen, where the picture or the page is behind the bars. Over a terminal the bars are solid: the terminal is not
 * drawn behind them.
 */
fun sshFrameColor(bottomFrame: Boolean, onStart: Boolean): Color {
    val tint = sshBarTint(bottomFrame, onStart)
    val base = if (tint == 0) MyBarFrame.BAR_LIGHT else if (tint == 1) MyBarFrame.BAR_DARK else tint
    if (!onStart) return Color(base or 0xFF000000.toInt())
    val coloured = base != MyBarFrame.BAR_LIGHT && base != MyBarFrame.BAR_DARK
    val slider = if (bottomFrame) EditorSettings.botAlpha.value else EditorSettings.topAlpha.value
    return Color(PrefEditor.withAlpha(base, Glass.barAlpha(slider, blurredPage = !ColorUtil.isDarkBars(true), coloured = coloured)))
}

/**
 * One of the browser's bars ([MyBarView], kind 1 address bar / 2 bottom bar) with the button ids of Settings › Layout;
 * buttons without an SSH meaning are dimmed ([SshBarActions.dimmed]). [onItem] gets the action id like the browser's
 * listener; [onView] the bar (for button swipes) with true, and with false when it is gone.
 */
@Composable
fun SshBarView(
    kind: Int,
    ids: IntArray,
    heightPx: Int,
    pillText: String?,
    count: Int,
    index: Int,
    onStart: Boolean,
    bottomFrame: Boolean,
    onItem: (id: Int, view: View?, long: Boolean) -> Unit,
    onView: (MyBarView, Boolean) -> Unit,
    canBack: Boolean = false,
    canForward: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    val context = LocalContext.current
    val handler by rememberUpdatedState(onItem)
    val tint = sshBarTint(bottomFrame, onStart)
    val light = sshBarLight(bottomFrame)
    val density = LocalDensity.current
    // swipes follow their own action: only those that run in SSH get their mark and TalkBack action
    val swipeFilter = remember(canBack, canForward) { { action: Int -> SshBarActions.swipeAllowed(action, canBack, canForward) } }
    // the bar made here; when it goes, only it is let go (a new bar may already have taken its place)
    val made = remember { arrayOfNulls<MyBarView>(1) }
    DisposableEffect(Unit) { onDispose { made[0]?.let { onView(it, false) } } }
    AndroidView(
        factory = { c ->
            MyBarView(c).apply {
                setListener(object : MyBarView.BarListener {
                    override fun onItemClick(id: Int, view: View?, isLong: Boolean) {
                        if (SshBarActions.of(id) != null) handler(id, view, isLong)
                    }
                })
                made[0] = this
                onView(this, true)
            }
        },
        update = { bar ->
            bar.setupBar(context, ids, pillText, pillText, 0, false, index, count, onStart, tint, light, 0, kind)
            // the tab-count button's corner says "SSH" (a workspace's colour dot never shows here)
            bar.tabFace?.sshMode = true
            bar.dim { id -> SshBarActions.dimmed(id, canBack, canForward) }
            bar.swipeAllowed = swipeFilter
        },
        modifier = modifier.height(with(density) { heightPx.toDp() }),
    )
}

/**
 * The browser's tab bar ([ComposeTabBar] over a [WebTabBar] model) showing the SSH sessions, and the start screen as
 * the last tab while it is open. Tap switches, the X closes, a tab dragged sideways moves, a flick closes when the
 * browser's tab swipe does (as in the browser). Tabs don't group here.
 */
@Composable
fun SshTabBarView(
    sessions: List<SshConnection>,
    front: Long?,
    heightPx: Int,
    onStart: Boolean,
    bottomFrame: Boolean,
    onPick: (SshConnection?) -> Unit,
    onClose: (SshConnection?) -> Unit,
    titleOf: (SshConnection) -> String = { it.host.title },
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val startTitle = context.getString(R.string.ssh_new_session)
    // a split's tab shows the title of its focused half
    val titles = sessions.map(titleOf)
    val items = remember(sessions, front, startTitle, titles) {
        ArrayList<WebTabItem?>().apply {
            sessions.forEachIndexed { i, c ->
                add(WebTabItem().apply {
                    uid = c.id; position = i; tabUrl = SSH_TAB_PREFIX + c.host.target.label(); tabTitle = titles[i]
                })
            }
            if (front == null) add(WebTabItem().apply { uid = -1; position = sessions.size; tabUrl = SSH_START_TAB; tabTitle = startTitle })
        }
    }
    val shown = sessions.indexOfFirst { it.id == front }.let { if (it < 0) sessions.size else it }
    val pick by rememberUpdatedState(onPick)
    val close by rememberUpdatedState(onClose)
    val listNow by rememberUpdatedState(sessions)
    fun sessionAt(i: Int): SshConnection? = listNow.getOrNull(i)
    val tint = sshBarTint(bottomFrame, onStart)
    val colour = if (bottomFrame || PdfSettings.topToBottom.value) ColorUtil.bottomBarColor() else 0
    val light = sshBarLight(bottomFrame)
    val bar = remember { ComposeTabBar(context) }
    val model = remember(onStart, tint) {
        WebTabBar(context, items, shown, onStart, colour, light, object : WebTabBar.Listener {
            override fun onListChanged() = Unit
            override fun onCloseTab(position: Int, view: View?, isGroup: Boolean) { close(sessionAt(position)) }
            override fun onTabLongPress(view: View?, position: Int, dragFrom: Int, isGroup: Boolean) = Unit
            override fun onTabClick(x: Int, position: Int, width: Int, isGroup: Boolean) { pick(sessionAt(position)) }
            override fun onTabsMerged(position: Int, tabs: ArrayList<WebTabItem?>?) = Unit
        }).also { it.composeBar = bar }
    }
    DisposableEffect(model) { onDispose { model.release() } }
    // each session's server icon (as on the start screen), read again when a server changes or its system is found
    val saved by ch.opumlabs.opumbrowser.ssh.DbSsh.version.collectAsState()
    LaunchedEffect(model, sessions, saved) {
        val px = with(density) { 48.dp.roundToPx() }
        val hosts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            sessions.map { c -> c.id to (ch.opumlabs.opumbrowser.ssh.DbSsh.host(context, c.host.id) ?: c.host) }
        }
        for ((id, h) in hosts) {
            val key = ch.opumlabs.opumbrowser.ssh.ServerIcon.shown(h)
            val res = ch.opumlabs.opumbrowser.ssh.ServerIcon.drawable(key)
            val bmp = if (res == 0) null else ch.opumlabs.opumbrowser.start.TileBadge.bitmap(context, res, ch.opumlabs.opumbrowser.ssh.ServerIcon.isLogo(key), h.color, false, px)
            if (bmp == null) model.icons.remove(id) else model.icons[id] = bmp
        }
    }
    LaunchedEffect(model, items, shown) {
        model.applyList(shown, items)
        model.notifyAllTabs()
        bar.adapter = model
        if (shown >= 0) bar.smoothScrollTo(shown)
    }
    AndroidView(
        factory = {
            bar.apply {
                allowMerge = false
                dragListener = object : TabDragListener {
                    override fun onDragState(state: Int) = Unit
                    // the start screen's tab stays last
                    override fun onMove(from: Int, to: Int): Boolean =
                        from < listNow.size && to < listNow.size && ch.opumlabs.opumbrowser.ssh.SshSessions.move(from, to)
                    override fun onMerge(from: Int, to: Int) = Unit
                    override fun onSwiped(position: Int) { close(sessionAt(position)) }
                    override fun onSwipePos(state: Int) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxWidth().height(with(density) { heightPx.toDp() }),
    )
}
