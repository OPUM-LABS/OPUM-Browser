package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The view that shows the native start page ([StartPageScreen]) in a tab (2026-12-03, start page rewrite). It reads
 * the favourites again whenever it comes back into view or the window gets the focus back (a dialog or the "add"
 * screen may have changed them).
 */
class StartPageHost(context: Context, actions: StartActions) : ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay(context) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    val model = StartPageModel(DbFavouriteStore(context), scope, Dispatchers.IO)
    private var actions: StartActions? = actions
    /** The news page's articles and tabs. */
    val news = StartNews(context, actions, scope)
    /** Kept over the ⋮ button: the menu opens next to it (the page view itself would place it top left). */
    private val menuAnchor = android.view.View(context)

    init {
        addView(menuAnchor, LayoutParams(0, 0))
        // the picture is drawn here (dispatchDraw), not by the page: a picture set or taken away redraws it
        scope.launch {
            combine(BrowserSettings.quickBack.flow, BrowserSettings.quickBackSecret.flow, SyncSettings.secretMode.flow) { normal, secret, inSecret ->
                if (inSecret) secret else normal
            }.distinctUntilChanged().collect { invalidate() }
        }
        // a new picture was read into the cache (the picture of the day changed, e.g. its source): the page draws it, not
        // only the frosted favourites over it; they showed the new picture's blur over the old one (owner, 2026-12-04)
        scope.launch {
            androidx.compose.runtime.snapshotFlow { Glass.pictureVersion.intValue }.collect { invalidate() }
        }
        setPage({ ColorUtil.isDarkPage(true) }) {
            val now = this.actions
            if (now != null) StartPageScreen(model, news, now, menuAnchor = menuAnchor)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(pictureMoved)
        model.reload()
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(pictureMoved)
        super.onDetachedFromWindow()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus || !isAttachedToWindow) return
        model.reload()
        news.resume()
    }

    /** A pull down at the top of the page is being followed. */
    private var pulling = false

    /** Feeds a pull down at the top of the page to the browser's refresh spinner (as the old panel did). */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val now = actions
        if (now != null) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> pulling = ZoneSettings.pullRefresh.value && model.canPull &&
                    (BrowserSettings.showStatus.value || event.y >= MainApp.dp16)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (pulling) now.pull(event.x, event.y, event.actionMasked)
                    pulling = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (pulling) now.pull(0f, 0f, MotionEvent.ACTION_CANCEL)
                    pulling = false
                }
                MotionEvent.ACTION_MOVE -> if (pulling) {
                    if (!model.canPull) {
                        now.pull(0f, 0f, MotionEvent.ACTION_CANCEL)
                        pulling = false
                    } else {
                        now.pull(event.x, event.y, event.actionMasked)
                    }
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private val picturePaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val pictureAt = IntArray(2)
    private val pictureDrawnAt = IntArray(2)
    @Volatile private var pictureLoading = false

    /** The page moved on screen (the bars slid, the landscape margins changed): the picture is placed again. */
    private val pictureMoved = android.view.ViewTreeObserver.OnPreDrawListener {
        if (ColorUtil.isDarkBars(true)) {
            getLocationInWindow(pictureAt)
            if (pictureAt[0] != pictureDrawnAt[0] || pictureAt[1] != pictureDrawnAt[1]) invalidate()
        }
        true
    }

    /**
     * The background picture behind the start page (2026-12-03, stage 5: the page draws it itself; the WebView's
     * backdrop is gone). It is the screen's picture, placed where this page sits on the screen, so it lines up with
     * the picture in the status bar strip and the landscape margins (the window's background).
     */
    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        if (ColorUtil.isDarkBars(true)) drawPicture(canvas)
        super.dispatchDraw(canvas)
    }

    private fun drawPicture(canvas: android.graphics.Canvas) {
        val screenWidth = MainActivity.screenWidth
        val screenHeight = MainActivity.screenHeight
        if (screenWidth == 0 || screenHeight == 0) return
        val landscape = screenWidth > screenHeight
        val picture = ImageUtil.backupBitmap(context, landscape)
        if (!ImageUtil.isBitmapOk(picture)) {
            // not read yet: read it once, the page draws again when it is there
            Glass.redrawOnPicture(this)
            if (!pictureLoading) {
                pictureLoading = true
                val app = context.applicationContext
                scope.launch(Dispatchers.IO) {
                    try { ImageUtil.backupBitmapCopy(app, landscape) } finally { pictureLoading = false }
                }
            }
            return
        }
        getLocationInWindow(pictureDrawnAt)
        canvas.save()
        canvas.translate(-pictureDrawnAt[0].toFloat(), -pictureDrawnAt[1].toFloat())
        canvas.scale(screenWidth.toFloat() / picture.width, screenHeight.toFloat() / picture.height)
        try {
            canvas.drawBitmap(picture, 0f, 0f, picturePaint)
        } catch (e: Exception) {
            AppLog.skipped("StartPageHost.drawPicture", e)
        }
        canvas.restore()
    }

    /** A pull down or the reload button: the favourites and the news are read again. */
    fun refresh() {
        model.reload()
        news.resume()
    }

    /** A pull down or the reload button: as [refresh], and the news are read again now, not only when stale. */
    fun reloadNow() {
        model.reload()
        news.reloadNow()
    }

    /** Touches on the start page stay here: the site under it never gets them. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    /** The back key: true when the start page used it. */
    fun handleBack(): Boolean = model.back()

    /** The tab is going away. */
    fun release() {
        actions = null
        news.close()
        scope.cancel()
    }
}
