package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.list.ListKind
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Gravity
import androidx.compose.material3.TextButton
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RelativeLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay
import ch.opumlabs.opumbrowser.web.WebNestFrame

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.coordinatorlayout.widget.CoordinatorLayout
import kotlin.math.abs
import kotlin.math.max
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * The browser's bottom notice bar (save result, "undelete", "pop-up blocked", "open in app"). Compose now: this view is
 * a thin shell (it keeps the old constructor, members and the nested [SnackItem] / [SnackbarListener], and still sits in
 * the page layout with the app-bar following behaviour) around one Compose bar. Kinds ([snackType]): 0 text + icon buttons,
 * 1 text, 2 text + text button, 3 "open in app" (app icon and name), 4 pop-up blocked (site icon and name), 5 text +
 * two text buttons (a longer hint, e.g. a page whose scrolling is locked by a hidden dialog). A bar
 * hides itself after 3 s (kinds 1, 2) or 5 s, stays while touched, and is swiped away sideways or downwards; the first
 * one ever shown carries a short guide ([ZoneSettings.snkGuide.value]).
 */
class MySnackbar(context: Context) : ComposeOverlay(context) {
    class SnackItem {
        var siteUrl: String? = null
        var url: String? = null
        var intent: Intent? = null
        var pkg: String? = null
        var pendingUrl: String? = null
        var frame: WebNestFrame? = null
    }

    interface SnackbarListener {
        fun onSecond()
        fun onDismissed()
        fun onFirst()
        fun onDismiss()
    }

    /** The bar kind, see the class comment. */
    var snackType: Int = 0
    /** Address for kinds 3 and 4. */
    var siteUrl: String? = null
    /** Shows a dot on the second button. */
    var secondActive: Boolean = false
    /** Bottom margin the app-bar behaviour measures from. */
    var bottomShift: Int = 0
    /** True while a finger is on the bar (the activity checks it, and clears it when it takes over touches). */
    var hintShown: Boolean = false

    private var activity: MainActivity? = null
    private var appBar: ch.opumlabs.opumbrowser.ui.browser.BarScroll? = null
    /** Moves the bar down with the bottom bar while the page scrolls (was MyBehaviorSnack on the AppBarLayout). */
    private var follow: ch.opumlabs.opumbrowser.ui.browser.BarScroll.OffsetListener? = null
    /** Set while the bar lives in the browser's Compose overlay stack instead of its host view. */
    private var overlays: ch.opumlabs.opumbrowser.ui.browser.OverlayStack? = null
    private var host: ViewGroup? = null
    private var listener: SnackbarListener? = null
    private var messageRes = 0
    private var buttonOne = 0
    private var buttonTwo = 0
    private var item: SnackItem? = null
    private var host2: String? = null
    private var loader: MainListLoader? = null
    private var alive = true
    private var pendingFrame: WebNestFrame? = null

    // state the bar draws
    private var iconBitmap by mutableStateOf<Bitmap?>(null)
    private var nameText by mutableStateOf("")
    private var guide by mutableStateOf(false)
    private var hideRequest by mutableIntStateOf(0)
    // kind 2 after closing a tab (2026-12-08): the closed tab's title and favicon in front of the button
    private var closedTitle by mutableStateOf<String?>(null)
    private var closedIcon by mutableStateOf<Bitmap?>(null)
    private var closedStart by mutableStateOf(false)

    var snackItem: SnackItem?
        get() { val value = item; item = null; return value }
        set(value) { item = value }

    private val botMargin: Int
        get() = if (appBar == null) MainApp.dp48 else max(MainApp.dp48, ScreenUtil.bottomInsetTotal())

    init {
        setPage({ AppState.darkUi }) { Bar() }
    }

    fun setActivity(mainActivity: MainActivity?) { activity = mainActivity }

    /** Kind 2 for a closed tab: shows [title] with [icon] (a house for the start page or a globe without one) before the button. */
    fun setClosedTab(title: String, icon: Bitmap?, startPage: Boolean) {
        closedTitle = title
        closedIcon = icon?.takeIf { ImageUtil.isBitmapOk(it) }
        closedStart = startPage
    }

    fun setAppBarView(appBarLayout: ch.opumlabs.opumbrowser.ui.browser.BarScroll?) { appBar = appBarLayout }

    /** Closes the bar: [animated] slides it down, otherwise it is gone at once. */
    fun hide(animated: Boolean) {
        listener = null
        if (animated) hideRequest++ else finish()
    }

    fun showSingle(viewGroup: ViewGroup?, saveFail: Int, snackbarListener: SnackbarListener?) {
        snackType = 1
        show(viewGroup, saveFail, 0, 0, snackbarListener)
    }

    fun showWithButton(viewGroup: ViewGroup?, saveSuccess: Int, onApply: Int, snackbarListener: SnackbarListener?) {
        snackType = 0
        show(viewGroup, saveSuccess, onApply, 0, snackbarListener)
    }

    fun show(viewGroup: ViewGroup?, newMessage: Int, newButtonOne: Int, newButtonTwo: Int, snackbarListener: SnackbarListener?) {
        if (viewGroup == null || host != null) return
        host = viewGroup
        listener = snackbarListener
        messageRes = newMessage
        buttonOne = newButtonOne
        buttonTwo = newButtonTwo
        if (snackType == 3 || snackType == 4) prepareSite()
        viewGroup.post { attach() }
    }

    /** First-use guide done: it is not shown again. */
    private fun guideDone() {
        if (ZoneSettings.snkGuide.value) {
            ZoneSettings.edit(context) { set(ZoneSettings.snkGuide, false) }
        }
    }

    private fun attach() {
        val parent = host ?: return
        try {
            val margin = botMargin
            bottomShift = margin
            val below = if (snackType == 3 || snackType == 4) margin else margin + MainApp.dp8
            val stack = (parent as? MyWebCoord)?.let { (context as? ch.opumlabs.opumbrowser.web.WebViewActivity)?.floatingState?.overlays }
            // elsewhere the views below still get the touches on the empty part
            if (stack == null) setPaddingRelative(0, 0, 0, below)
            if (stack != null) {
                // On the browser screen the bar is a slot of the Compose overlay stack (coordinator band). It ends above
                // the bottom bars (a margin, not padding): a slot over them takes their taps (fixed 2026-12-30).
                val params = ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, WRAP_CONTENT)
                params.gravity = Gravity.BOTTOM
                params.bottomMargin = below
                overlays = stack
                stack.addCoordView(this, params)
                val bars = appBar
                if (bars != null && !BrowserSettings.fixBot.value) {
                    val shift = bottomShift
                    val listener = ch.opumlabs.opumbrowser.ui.browser.BarScroll.OffsetListener { top ->
                        val range = bars.getHeight()
                        params.shiftY = if (range > 0) (top.toFloat() / range) * -shift else 0f
                        stack.relayout(this)
                    }
                    follow = listener
                    bars.offsetListeners.add(listener)
                    listener.onOffsetChanged(bars.getTop())
                }
            } else if (parent is CoordinatorLayout) {
                val params = CoordinatorLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                params.gravity = Gravity.BOTTOM
                parent.addView(this, params)
                val bars = appBar
                if (bars != null && !BrowserSettings.fixBot.value) {
                    val shift = bottomShift
                    val listener = ch.opumlabs.opumbrowser.ui.browser.BarScroll.OffsetListener { top ->
                        val range = bars.getHeight()
                        translationY = if (range > 0) (top.toFloat() / range) * -shift else 0f
                    }
                    follow = listener
                    bars.offsetListeners.add(listener)
                    listener.onOffsetChanged(bars.getTop())
                }
            } else if (parent is FrameLayout) {
                val params = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                params.gravity = Gravity.BOTTOM
                parent.addView(this, params)
            } else if (parent is RelativeLayout) {
                val params = RelativeLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                params.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                parent.addView(this, params)
            }
        } catch (e: Exception) {
            AppLog.skipped("MySnackbar.attach", e)
        }
    }

    /** Everything is over: tell the listener, give back a pending page frame and leave the layout. */
    private fun finish() {
        if (!alive) return
        alive = false
        item?.let { pending ->
            item = null
            val frame = pending.frame
            if (frame != null && frame.alive) {
                val postHost = host
                if (postHost == null) {
                    frame.destroyFrame(null)
                } else {
                    frame.setValid(false)
                    pendingFrame = frame
                    postHost.post {
                        val pendingFrameNow = pendingFrame
                        pendingFrame = null
                        pendingFrameNow?.destroyFrame(null)
                    }
                }
            }
        }
        listener?.onDismiss()
        listener = null
        loader?.release()
        loader = null
        activity = null
        follow?.let { appBar?.offsetListeners?.remove(it) }
        follow = null
        appBar = null
        overlays?.removeView(this)
        overlays = null
        try { host?.removeView(this) } catch (e: Exception) { AppLog.skipped("MySnackbar.finish", e) }
        host = null
    }

    // --- site / app name and icon for kinds 3 and 4 ---

    private fun prepareSite() {
        val address = UrlExtract.googleRedirectTarget(siteUrl)
        siteUrl = address
        var name = UrlUtil.stripHostPrefix(UrlUtil.hostOfUrl(address, true))
        host2 = name
        if (name.isNullOrEmpty()) name = address
        nameText = name ?: ""
        if (snackType == 3) {
            // the app that would open the link: its name and icon arrive from a worker
            activity?.runInBackground { findApp() }
        } else if (!address.isNullOrEmpty()) {
            val cached = ImageUtil.cachedIcon(host2)
            if (ImageUtil.isBitmapOk(cached)) {
                iconBitmap = cached
            } else {
                val child = ChildItem()
                child.listType = ListKind.HISTORY
                child.itemType = 11
                child.path = address
                val target = ImageView(context)
                target.setTag(0)
                val mainListLoader = MainListLoader(context, false, object : ListLoadListener {
                    override fun onFailed(childItem: ChildItem?, view: View?) {}
                    override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                        if (ImageUtil.isBitmapOk(bitmap)) iconBitmap = bitmap
                    }
                })
                loader = mainListLoader
                mainListLoader.enqueue(child, target)
            }
        }
    }

    /** Finds the app that would open the link: its name and icon for the "open in app" bar. */
    private fun findApp() {
        val act = activity ?: return
        val pm = act.packageManager ?: return
        val url = siteUrl
        var pkg: String? = null
        if (!url.isNullOrEmpty()) {
            pkg = playStorePackage(url)
            if (pkg.isNullOrEmpty()) {
                val flags = 268436992
                try {
                    val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                    intent.addCategory(Intent.CATEGORY_BROWSABLE)
                    intent.flags = flags
                    intent.component = null
                    intent.selector = null
                    pkg = defaultPackage(pm, intent)
                } catch (_: Exception) {
                    pkg = null
                }
                if (pkg.isNullOrEmpty()) {
                    try {
                        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        view.addCategory(Intent.CATEGORY_BROWSABLE)
                        view.flags = flags
                        pkg = defaultPackage(pm, view)
                    } catch (_: Exception) {
                        pkg = null
                    }
                    if (pkg.isNullOrEmpty()) pkg = null
                }
            }
        }
        var label: CharSequence? = null
        var icon: Bitmap? = null
        if (!pkg.isNullOrEmpty()) {
            try {
                label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 128))
            } catch (_: Exception) {
                label = null
            }
            val key = ch.opumlabs.opumbrowser.glide.ImageCache.key(2, pkg)
            var cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(key)
            if (ImageUtil.isBitmapOk(cached)) {
                icon = cached
            } else {
                try {
                    cached = ImageUtil.drawableToBitmap(MainApp.dp40 / 2, pm.getApplicationIcon(pkg))
                } catch (e: Exception) {
                    AppLog.skipped("MySnackbar.findApp", e)
                }
                if (ImageUtil.isBitmapOk(cached)) {
                    ch.opumlabs.opumbrowser.glide.ImageCache.put(key, cached)
                    icon = cached
                }
            }
        }
        if (!ImageUtil.isBitmapOk(icon)) icon = ImageUtil.cachedIcon(host2)
        val labelFinal = label
        val iconFinal = icon
        host?.post {
            if (!alive) return@post
            if (ImageUtil.isBitmapOk(iconFinal)) iconBitmap = iconFinal
            if (!labelFinal.isNullOrEmpty()) nameText = labelFinal.toString()
        }
    }

    /** A Play Store page opens in the Play Store, also when its app is installed. */
    private fun playStorePackage(url: String): String? {
        if (!url.startsWith("https://play.google.com/store/apps/details?id=")) return null
        try {
            val amp = url.indexOf('&', 46)
            if (amp <= 46 || amp >= url.length) return null
            val id = url.substring(46, amp)
            if (id.isNullOrEmpty()) return null
            return "com.android.vending"
        } catch (_: Exception) {
            return null
        }
    }

    // --- the bar ---

    private fun drawableBitmap(res: Int, sizePx: Int): ImageBitmap? {
        if (res == 0) return null
        return try {
            ContextCompat.getDrawable(context, res)?.toBitmap(sizePx, sizePx)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    @Composable
    private fun Bar() {
        val density = LocalDensity.current
        val scope = rememberCoroutineScope()
        val dark = AppState.darkUi
        val slide = remember { Animatable(MainApp.dp48.toFloat()) }
        val dragX = remember { Animatable(0f) }
        val dragY = remember { Animatable(0f) }
        var shown by remember { mutableStateOf(false) }
        var leaving by remember { mutableStateOf(false) }
        var pressed by remember { mutableStateOf(false) }
        var dragging by remember { mutableStateOf(false) }
        var restart by remember { mutableIntStateOf(0) }
        var barHeight by remember { mutableIntStateOf(0) }
        val type = snackType
        val reach = MainApp.dp64.toFloat().coerceAtLeast(1f)

        LaunchedEffect(Unit) {
            slide.animateTo(0f, tween(180))
            shown = true
            if (ZoneSettings.snkGuide.value) guide = true
        }
        // hide itself after a while, but not while touched
        LaunchedEffect(shown, pressed, dragging, guide, restart) {
            if (!shown || pressed || dragging || leaving) return@LaunchedEffect
            delay(if (ZoneSettings.snkGuide.value || guide) 15000L else if (type == 1 || type == 2) 3000L else if (type == 5) 8000L else 5000L)
            if (leaving) return@LaunchedEffect
            leaving = true
            slide.animateTo(MainApp.dp48.toFloat(), tween(180))
            finish()
        }
        // closed from outside (animated)
        val hiding = hideRequest > 0
        LaunchedEffect(hiding) {
            if (!hiding || leaving) return@LaunchedEffect
            leaving = true
            guide = false
            slide.animateTo(MainApp.dp48.toFloat(), tween(180))
            finish()
        }

        fun press(second: Boolean) {
            if (dragging || leaving) return
            if (second) listener?.onSecond() else listener?.onFirst()
            guideDone()
            hideRequest++
        }

        // the bar in the theme's colours like the overview's Undo bar and the menus (2026-12-09; was fixed white / dark grey)
        val scheme = MaterialTheme.colorScheme
        val surfaceColor = scheme.surfaceContainerHigh
        val textColor = scheme.onSurface
        // the first-use hint in the tip look (theme colours, like the tip and guide cards)
        val guideColor = scheme.primaryContainer
        val guideInk = scheme.onPrimaryContainer
        val corner = 16.dp

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Column(
                // not across a whole tablet
                Modifier.widthIn(max = 560.dp).fillMaxWidth(if (type == 2) (if (closedTitle != null) 0.9f else 0.7f) else 0.75f)
                    .graphicsLayer {
                        translationX = dragX.value
                        translationY = slide.value + dragY.value
                        alpha = (1f - (abs(dragX.value) + abs(dragY.value)) / reach).coerceIn(0f, 1f)
                    }
                    .onSizeChanged { barHeight = it.height }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            pressed = true
                            hintShown = true
                            var axis = 0 // 1 vertical, 2 horizontal
                            val slop = MainApp.dp4.toFloat()
                            var last = Offset.Zero
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val delta = change.position - down.position
                                if (axis == 0) {
                                    if (abs(delta.x) > abs(delta.y)) { if (abs(delta.x) >= slop) axis = 2 } else if (abs(delta.y) >= slop) axis = 1
                                }
                                if (axis != 0 && !leaving) {
                                    change.consume()
                                    dragging = true
                                    last = delta
                                    scope.launch { if (axis == 2) dragX.snapTo(delta.x) else dragY.snapTo(delta.y) }
                                }
                            }
                            pressed = false
                            hintShown = false
                            if (axis != 0 && !leaving) {
                                val far = if (axis == 2) abs(last.x) >= MainApp.dp48 else abs(last.y) >= barHeight / 2f
                                scope.launch {
                                    if (far) {
                                        leaving = true
                                        guide = false
                                        listener?.onDismissed()
                                        val toX = if (axis == 2) (if (last.x < 0) -size.width.toFloat() else size.width.toFloat()) else 0f
                                        val toY = if (axis == 1) (if (last.y < 0) -barHeight.toFloat() else barHeight.toFloat()) else 0f
                                        if (axis == 2) dragX.animateTo(toX, tween(180)) else dragY.animateTo(toY, tween(180))
                                        finish()
                                    } else {
                                        if (axis == 2) dragX.animateTo(0f, tween(180)) else dragY.animateTo(0f, tween(180))
                                        dragging = false
                                    }
                                }
                            } else {
                                dragging = false
                            }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (guide) {
                    Guide(guideColor, guideInk, corner) { guideDone(); guide = false; restart++ }
                }
                Surface(
                    shape = RoundedCornerShape(corner), color = surfaceColor,
                    border = BorderStroke(if (guide) 2.dp else 1.dp, if (guide) scheme.primary else scheme.outlineVariant), shadowElevation = 6.dp,
                ) {
                    when (type) {
                        1 -> Text(
                            stringResource(messageRes), color = textColor, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().heightIn(min = with(density) { MainApp.dp48.toDp() }).padding(with(density) { MainApp.dp8.toDp() }),
                        )
                        2 -> if (closedTitle != null) ClosedTabBar(textColor, dark, density) { press(false) } else Box(
                            Modifier.fillMaxWidth().height(with(density) { MainApp.dp48.toDp() }).clickable { press(false) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(stringResource(buttonOne), color = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(dark)), fontSize = 14.sp)
                        }
                        3, 4 -> SiteBar(textColor, dark, density, ::press)
                        5 -> Column(Modifier.fillMaxWidth().padding(start = with(density) { MainApp.dp16.toDp() }, top = with(density) { MainApp.dp8.toDp() }, end = with(density) { MainApp.dp8.toDp() })) {
                            Text(stringResource(messageRes), color = textColor, fontSize = 14.sp, modifier = Modifier.padding(top = with(density) { MainApp.dp8.toDp() }, end = with(density) { MainApp.dp8.toDp() }))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                val accent = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(dark))
                                if (buttonTwo != 0) TextButton(onClick = { press(true) }) { Text(stringResource(buttonTwo), color = accent, fontSize = 14.sp) }
                                if (buttonOne != 0) TextButton(onClick = { press(false) }) { Text(stringResource(buttonOne), color = accent, fontSize = 14.sp) }
                            }
                        }
                        else -> Row(Modifier.fillMaxWidth().padding(horizontal = with(density) { MainApp.dp8.toDp() }), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(messageRes), color = textColor, fontSize = 14.sp,
                                modifier = Modifier.weight(1f).heightIn(min = with(density) { MainApp.dp48.toDp() })
                                    .padding(start = with(density) { MainApp.dp16.toDp() }, top = with(density) { MainApp.dp8.toDp() }, end = with(density) { MainApp.dp8.toDp() }, bottom = with(density) { MainApp.dp8.toDp() }),
                            )
                            if (buttonOne != 0) IconBtn(buttonOne, dark, false, density) { press(false) }
                            if (buttonTwo != 0) IconBtn(buttonTwo, dark, secondActive, density) { press(true) }
                        }
                    }
                }
            }
        }
    }

    /** Kind 2 after closing a tab: favicon, the tab's title and the Undelete button. */
    @Composable
    private fun ClosedTabBar(textColor: Color, dark: Boolean, density: androidx.compose.ui.unit.Density, onUndo: () -> Unit) {
        val icon = closedIcon
        val fallback = remember(dark, closedStart) {
            drawableBitmap(
                if (closedStart) { if (dark) AppR.drawable.outline_home_dark_24 else AppR.drawable.outline_home_black_24 }
                else { if (dark) AppR.drawable.outline_public_dark_24 else AppR.drawable.outline_public_black_24 },
                MainApp.dp24,
            )
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = with(density) { MainApp.dp48.toDp() }).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)))
            } else if (fallback != null) {
                Image(fallback, contentDescription = null, modifier = Modifier.size(20.dp), alpha = 0.7f)
            }
            Text(
                closedTitle.orEmpty(), color = textColor, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
            )
            TextButton(onClick = onUndo) {
                Text(stringResource(buttonOne), color = Color(ch.opumlabs.opumbrowser.pref.ButtonTint.accentFor(dark)), fontSize = 14.sp)
            }
        }
    }

    @Composable
    private fun IconBtn(kindIcon: Int, dark: Boolean, dot: Boolean, density: androidx.compose.ui.unit.Density, onClick: () -> Unit) {
        val side = with(density) { MainApp.dp48.toDp() }
        val bitmap = remember(kindIcon, dark) { drawableBitmap(iconFor(kindIcon), MainApp.dp48 / 2) }
        Box(Modifier.size(side).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.size(side / 2))
            if (dot) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(8.dp).clip(CircleShape).background(Color(-65536)))
        }
    }

    @Composable
    private fun SiteBar(textColor: Color, dark: Boolean, density: androidx.compose.ui.unit.Density, press: (Boolean) -> Unit) {
        val avatar = with(density) { MainApp.dp40.toDp() }
        val blockIcon = remember(dark) { drawableBitmap(if (dark) AppR.drawable.outline_block_dark_24 else AppR.drawable.outline_block_black_24, MainApp.dp16 + MainApp.dp4) }
        val fallback = remember(dark) { drawableBitmap(if (snackType == 3) { if (dark) AppR.drawable.outline_android_dark_24 else AppR.drawable.outline_android_black_24 } else { if (dark) AppR.drawable.outline_public_dark_24 else AppR.drawable.outline_public_black_24 }, MainApp.dp40) }
        Column {
            Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (blockIcon != null) Image(blockIcon, contentDescription = null, modifier = Modifier.size(24.dp))
                Text(stringResource(messageRes), color = textColor, fontSize = 14.sp, modifier = Modifier.padding(start = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF757575).copy(alpha = 0.5f)))
            Row(Modifier.fillMaxWidth().padding(horizontal = with(density) { MainApp.dp8.toDp() }), verticalAlignment = Alignment.CenterVertically) {
                val shownIcon = iconBitmap?.asImageBitmap() ?: fallback
                if (shownIcon != null) {
                    Image(shownIcon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(avatar).clip(CircleShape))
                } else {
                    Box(Modifier.size(avatar))
                }
                Text(
                    nameText, color = textColor, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).heightIn(min = with(density) { MainApp.dp48.toDp() }).padding(with(density) { MainApp.dp8.toDp() }),
                )
                if (buttonOne != 0) IconBtn(buttonOne, dark, false, density) { press(false) }
                if (buttonTwo != 0) IconBtn(buttonTwo, dark, secondActive, density) { press(true) }
            }
        }
    }

    /** The first-use hint above the bar: swipe to remove, with a pointer down to the bar. */
    @Composable
    private fun Guide(color: Color, ink: Color, corner: androidx.compose.ui.unit.Dp, onClose: () -> Unit) {
        val swipeH = remember { drawableBitmap(AppR.drawable.outline_swipe_white_24, 96) }
        val swipeV = remember { drawableBitmap(AppR.drawable.outline_swipe_vertical_white_24, 96) }
        val pointer = remember { Path() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(shape = RoundedCornerShape(corner), color = color) {
                Box {
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            if (swipeH != null) Image(swipeH, contentDescription = null, modifier = Modifier.size(36.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink))
                            if (swipeV != null) Image(swipeV, contentDescription = null, modifier = Modifier.size(36.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink))
                        }
                        Text(
                            stringResource(AppR.string.swipe_remove) + "\n\n" + stringResource(AppR.string.snack_guide),
                            color = ink, fontSize = 14.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                    Icon(
                        Sym.Close, contentDescription = null, tint = ink,
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).clip(CircleShape).clickable(onClick = onClose).padding(8.dp),
                    )
                }
            }
            Canvas(Modifier.size(width = 14.dp, height = 8.dp)) {
                drawPath(pointer.apply { rewind(); moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2f, size.height); close() }, color)
            }
        }
    }

    companion object {

        @JvmStatic
        fun iconFor(type: Int): Int {
            if (AppState.darkUi) {
                return when (type) {
                    1 -> AppR.drawable.outline_open_in_new_dark_24
                    2 -> AppR.drawable.outline_folder_dark_24
                    3 -> AppR.drawable.outline_menu_dark_24
                    4 -> AppR.drawable.outline_add_box_dark_24
                    5 -> AppR.drawable.outline_refresh_dark_24
                    else -> 0
                }
            }
            return when (type) {
                1 -> AppR.drawable.outline_open_in_new_black_24
                2 -> AppR.drawable.outline_folder_black_24
                3 -> AppR.drawable.outline_menu_black_24
                4 -> AppR.drawable.outline_add_box_black_24
                5 -> AppR.drawable.outline_refresh_black_24
                else -> 0
            }
        }

        @JvmStatic
        fun packageOf(resolveInfo: ResolveInfo?): String? {
            if (resolveInfo == null) return null
            val activityInfo = resolveInfo.activityInfo ?: return null
            val packageName = activityInfo.packageName
            if (packageName.isNullOrEmpty() || packageName == "android" || packageName == "ch.opumlabs.opumbrowser") return null
            return packageName
        }

        @JvmStatic
        fun defaultPackage(packageManager: PackageManager, intent: Intent): String? {
            try {
                val found: String? = packageOf(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) packageManager.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
                    else packageManager.resolveActivity(intent, 0),
                )
                if (!found.isNullOrEmpty()) return found
            } catch (e: Exception) {
                AppLog.skipped("MySnackbar.defaultPackage", e)
            }
            try {
                val list = packageManager.queryIntentActivities(intent, 0)
                if (list.isNotEmpty()) {
                    for (info in list) {
                        val name: String? = packageOf(info)
                        if (!name.isNullOrEmpty()) return name
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("MySnackbar.defaultPackage", e)
            }
            if (intent.getPackage().isNullOrEmpty()) return null
            return "com.android.vending"
        }
    }
}
