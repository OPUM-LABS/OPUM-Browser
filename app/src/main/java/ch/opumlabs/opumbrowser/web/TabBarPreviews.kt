package ch.opumlabs.opumbrowser.web

import android.annotation.SuppressLint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.ui.browser.ComposeTabBar
import ch.opumlabs.opumbrowser.ui.browser.TabPictures
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.MyBarFrame
import kotlinx.coroutines.delay

/**
 * Tab previews (owner 2026-12-11): the tab bar opens into a row of cards, each tab's page picture above its usual chip,
 * right next to the tab bar (under it when the tab bar is at the top, above it when at the bottom). Opened by spreading
 * two fingers on the tab bar or with the "Tab previews" action (a button, a swipe, the menu). It is a second, larger
 * [ComposeTabBar] on the tab bar's own model, so everything works as on the tab bar: tap a tab to open it (the previews
 * close), flick a tab up or down for the tab swipe (close tab), hold a tab to drag it to another place or onto another
 * tab to group them, tap a group for its tabs. Pinching, Back or a tap beside the cards closes it.
 */
@SuppressLint("ViewConstructor") // made in code only
class TabBarPreviews private constructor(private val wa: WebViewActivity) : ComposeOverlay(wa) {
    private val pictures = TabPictures(wa)
    private val bar = ComposeTabBar(wa)
    private var shown by mutableStateOf(false)
    private var frameY by mutableIntStateOf(0)
    private var frameHeight = 0
    private var background = 0
    private var border = 0
    private var closing = false

    init {
        val model = wa.tabsState.tabBar
        bar.adapter = model
        bar.dragListener = wa.tabsState.tabBarView?.dragListener
        bar.onTapped = { dismiss() }
        bar.onPinch = { dismiss() }
        setPage({ AppState.darkUi }) { Panel() }
    }

    /** Sizes the cards to the page's shape and puts the row next to the tab bar. */
    private fun place(): Boolean {
        val tabBar = wa.tabsState.tabBarView ?: return false
        if (!tabBar.isShown || tabBar.height == 0) return false
        val screen = wa.resources.displayMetrics
        val shape = wa.pageTabs.pagePictureShape().takeIf { it > 0f } ?: (screen.widthPixels.toFloat() / screen.heightPixels)
        // about three cards across a phone held upright, more on a wide screen; never taller than 40 % of the screen
        val width = (screen.widthPixels / 3.3f).toInt().coerceIn((104 * screen.density).toInt(), (220 * screen.density).toInt())
        var picture = (width / shape).toInt()
        val chip = PdfSettings.tabHeight.value
        val most = (screen.heightPixels * 0.4f).toInt() - chip
        if (picture > most) picture = most
        val cardWidth = if (picture < (width / shape).toInt()) (picture * shape).toInt() else width
        bar.previewWidth = cardWidth
        frameHeight = picture + chip + MainApp.dp4 + MainApp.dp8 * 2
        val at = IntArray(2)
        val mine = IntArray(2)
        tabBar.getLocationInWindow(at)
        getLocationInWindow(mine)
        val top = BrowserSettings.tabBar.value == 1 || BrowserSettings.tabBar.value == 2
        frameY = if (top) at[1] - mine[1] + tabBar.height else at[1] - mine[1] - frameHeight
        // the bar's own colour, as the group popup (in the theme, see-through left out)
        val holder = if (top) wa.barsState.topBarFrame else wa.barsState.bottomBarFrame
        val tone = holder?.solidTone() ?: 0
        background = if (tone != 0) tone or 0xFF000000.toInt() else if (AppState.darkUi) MyBarFrame.BAR_DARK else MyBarFrame.BAR_LIGHT
        border = MyBarFrame.dividerFor(background)
        return true
    }

    @Composable
    private fun Panel() {
        val density = LocalDensity.current
        val alpha by animateFloatAsState(if (shown) 1f else 0f, label = "previews")
        val rise by animateFloatAsState(if (shown) 0f else 1f, label = "previewsRise")
        val top = BrowserSettings.tabBar.value == 1 || BrowserSettings.tabBar.value == 2
        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { dismiss() } }) {
            Surface(
                modifier = Modifier
                    .offset { IntOffset(0, frameY) }
                    .graphicsLayer {
                        this.alpha = alpha
                        // opens out of the tab bar
                        translationY = (if (top) -1 else 1) * rise * MainApp.dp24
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (top) 0f else 1f)
                        scaleY = 1f - rise * 0.15f
                    }
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth().height(with(density) { frameHeight.toDp() })
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = RoundedCornerShape(16.dp), color = Color(background), shadowElevation = 12.dp,
                border = BorderStroke(1.dp, Color(border)),
            ) {
                Box(Modifier.padding(vertical = 8.dp, horizontal = 4.dp)) {
                    AndroidView(factory = { bar }, modifier = Modifier.fillMaxSize())
                }
            }
        }
        LaunchedEffect(Unit) { delay(16); shown = true }
    }

    @Composable
    private fun Picture(tab: WebTabItem) {
        val secret = SyncSettings.secretMode.value
        Box(Modifier.fillMaxSize()) { pictures.CardPicture(tab, this@TabBarPreviews, secret) }
    }

    /** Fades out and takes itself away. */
    fun dismiss() {
        if (closing) return
        closing = true
        shown = false
        postDelayed({ removeNow() }, 220)
    }

    private fun removeNow() {
        wa.floatingState.overlays?.removeView(this)
        if (wa.tabsState.tabBarPreviews === this) wa.tabsState.tabBarPreviews = null
        wa.tabsState.tabBar?.composeBar?.let { main -> wa.tabsState.tabBar?.let { main.scrollTo(it.barPosOf(wa.currentTabIndex)) } }
    }

    companion object {
        /**
         * Opens the previews (closes them when they are open). Without a tab bar on screen the tab overview opens
         * instead: there is no tab bar to open out of.
         */
        fun toggle(wa: WebViewActivity) {
            wa.tabsState.tabBarPreviews?.let { it.dismiss(); return }
            if (wa.isClosing) return
            wa.pageTabs.closeTabBarSubView()
            if (wa.tabsState.tabBar == null || wa.tabsState.tabBarView?.isShown != true) {
                wa.runMenuItem(null, 30)
                return
            }
            wa.barsState.barScroll?.setExpandedNow(true)
            val previews = TabBarPreviews(wa)
            previews.bar.previewPicture = { tab -> previews.Picture(tab) }
            wa.tabsState.tabBarPreviews = previews
            wa.floatingState.overlays?.addView(previews, -1, -1)
            // the current page as it is now (its stored picture may be older)
            val page = wa.currentPage
            val current = wa.tabItemAt(wa.currentTabIndex)
            if (page != null && current != null && !page.blank.blankPending) {
                TabSnapshot.copyFromScreen(wa, page, wa.pageTabs.pageVisibleBottom()) { picture ->
                    if (picture != null && ImageUtil.isBitmapOk(picture)) {
                        previews.pictures.fresh[current.uid] = picture
                        wa.pageTabs.storeTabPicture(current, picture)
                    }
                }
            }
            previews.post {
                if (!previews.place()) { previews.removeNow(); wa.runMenuItem(null, 30); return@post }
                wa.tabsState.tabBar?.let { model -> previews.bar.scrollTo(model.barPosOf(wa.currentTabIndex)) }
                previews.invalidate()
            }
        }

        /** Closes the previews; true when they were open (Back). */
        fun close(wa: WebViewActivity): Boolean {
            val previews = wa.tabsState.tabBarPreviews ?: return false
            previews.dismiss()
            return true
        }
    }
}
