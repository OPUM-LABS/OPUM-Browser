package ch.opumlabs.opumbrowser.main

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.annotation.RequiresApi
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.window.OnBackInvokedDispatcher
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.ActivityResultLauncher
import ch.opumlabs.opumbrowser.view.MyEditAuto.KeyBackListener
import android.window.OnBackInvokedCallback
import ch.opumlabs.opumbrowser.view.MyPopupWrap
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Insets
import android.graphics.Point
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowInsetsControllerCompat
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbRecentLang.Companion.get
import kotlin.math.abs

open class MainActivity : AppCompatActivity(), ActivityHost {
    /** One result launcher per request code ([RequestCode]), registered in onCreate through launchForResult(null, code). */
    private val launchers = HashMap<Int, ActivityResultLauncher<Intent>>()
    var imeInBottomInset: Boolean = false
    var insetView: View? = null
    var insetListener: MainInsetListener? = null
    var viewerListener: MainViewerListener? = null
    var insetsListenerSet: Boolean = false
    var imeHeight: Int = 0
    var insetTop: Int = 0
    var insetBottom: Int = 0
    var insetLeft: Int = 0
    var insetRight: Int = 0
    var mainHandler: Handler? = null
    var screenOnView: View? = null
    var savedScreenOnView: View? = null
    var heldScreenOnView: View? = null
    /** Turns "keep screen on" off when the screen-off time is up (restarted by each touch). */
    private var screenOffJob: Job? = null
    var screenOnFresh: Boolean = false
    var screenOffTimeout: Int = 0
    var ownBackHandling: Boolean = false
    var backCallback: OnBackInvokedCallback? = null
    var backKeyListener: KeyBackListener? = null
    var popupMenu: MyPopupWrap? = null
    var decorViewCache: View? = null
    var insetsControllerCache: WindowInsetsControllerCompat? = null
    var isBrowserScreen: Boolean = false
    var insetsDeferred: Boolean = false
    var pagePaused: Boolean = false
    var resumeRefresh: Boolean = false
    var sideGesturesKnown: Boolean = false
    var sideGestures: Boolean = false
    var screenSize: Point? = null
    var orientationCache: Int = 0
    var smallScreen: Boolean = false
    var heightListener: MainHeightListener? = null

    private fun currentLocale() {
        val resumeRefresh = this.resumeRefresh
        this.resumeRefresh = false
        val dp600Px: Int = MainApp.dp600
        val localeListCompatH = AppCompatDelegate.getApplicationLocales()
        val locale =
            if (localeListCompatH.isEmpty()) null else localeListCompatH[0]
        AppState.appLocale = locale
        AppState.localeCache = locale
        MainApp.currentLocale()
        ScreenUtil.screenPoint(this)?.let { size ->
            screenSize = size
            if (isBrowserScreen) {
                screenWidth = size.x
                screenHeight = size.y
            }
        }
        val point = screenSize
        if (point == null || point.x <= point.y) {
            orientationCache = 1
        } else {
            orientationCache = 2
        }
        if (point != null) {
            var smallScreen = point.x
            val screenY = point.y
            if (smallScreen != 0 && screenY != 0) {
                if (smallScreen > screenY) {
                    smallScreen = screenY
                }
                this.smallScreen = smallScreen < MainApp.dp600
            }
        }
        if (!resumeRefresh || insetsListenerSet) {
            return
        }
        if (!MainConst.isApi30 && isBrowserScreen) {
            if (BrowserSettings.showStatus.value) {
                MainSettings.editLocal { set(MainSettings.statusConfirmed, false) }
            }
            if (BrowserSettings.showNavi.value) {
                MainSettings.editLocal { set(MainSettings.naviConfirmed, false) }
                MainSettings.editLocal { set(MainSettings.naviHeight, 0) }
            }
        }
        if (!MainSettings.statusConfirmed.value || MainSettings.statusHeight.value <= 0 || !MainSettings.naviConfirmed.value || MainSettings.naviHeight.value <= 0) {
            if ((!BrowserSettings.showStatus.value && !BrowserSettings.showNavi.value) || isLandscapeScreen()) return
            val handler = mainHandler ?: return
            handler.post { updateCutoutInsets() }
        }
    }

    private fun updateCutoutInsets() {
        if (!MainSettings.statusConfirmed.value || MainSettings.statusHeight.value <= 0 || !MainSettings.naviConfirmed.value || MainSettings.naviHeight.value <= 0) {
            if (BrowserSettings.showStatus.value || BrowserSettings.showNavi.value) {
                if (isLandscapeScreen()) {
                    return
                }
                val statusHeight = MainSettings.statusHeight.value
                val naviHeight = MainSettings.naviHeight.value
                ScreenUtil.updateCutoutInsets(this, window, decorViewCached())
                if ((statusHeight == MainSettings.statusHeight.value && naviHeight == MainSettings.naviHeight.value)) return
                val mainHeightListener = heightListener ?: return
                mainHeightListener.onHeightChanged()
            }
        }
    }

    private fun applyInsetsStep(): View.OnApplyWindowInsetsListener {
        return object : View.OnApplyWindowInsetsListener {
            override fun onApplyWindowInsets(view: View, windowInsets: WindowInsets): WindowInsets {
                val widthNow: Int = screenWidth
                applyInsets(windowInsets)
                return windowInsets
            }
        }
    }

    /** The navigation bar's height at the bottom (px), from the last insets. */
    var navBottomInset = 0

    /** The part of the navigation bar's height the page runs under (the browser's glass bottom bar covers it). */
    open fun glassNavCut(nav: Int, keyboard: Boolean): Int = 0

    /** The page body's bottom padding: the navigation bar's height without the part the glass bottom bar covers. */
    private fun bodyBottomPad(): Int = insetBottom - glassNavCut(navBottomInset, insetBottom != navBottomInset).coerceIn(0, insetBottom)

    /** Applies the paddings again (the glass look was switched). */
    fun reapplyInsetPadding() = insetPaddingChangedNow()

    private fun insetPaddingChangedNow() {
        val widthNow: Int = screenWidth
        if (insetPaddingChanged()) {
            insetView?.setPadding(
                insetLeft,
                insetTop,
                insetRight,
                bodyBottomPad()
            )
            insetListener?.onImeHidden()
        }
    }

    private fun inset() {
        viewerListener?.onInset(insetBottom)
    }

    private fun scheduleScreenOffTask(): Runnable {
        fun scheduleScreenOffNow() {
            val widthNow: Int = screenWidth
            scheduleScreenOff()
        }
        return Runnable {
            screenOffTimeout = ScreenUtil.screenOffTimeout(applicationContext)
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { scheduleScreenOffNow() }
        }
    }

    private fun keepScreenOn() {
        val view = screenOnView
        if (view == null || view.keepScreenOn) {
            return
        }
        screenOnView?.keepScreenOn = true
    }

    private fun releaseScreenOn() {
        val view = screenOnView
        if (view == null || !view.keepScreenOn) {
            return
        }
        screenOnView?.keepScreenOn = false
    }

    /** The system back gesture drawn as liquid (browser screen, Android 14 and later; set by the browser). */
    var backLiquid: ch.opumlabs.opumbrowser.web.BackLiquid? = null

    @RequiresApi(33)
    private fun backKeyStep(): OnBackInvokedCallback {
        // Android 14 and later: the same callback, also told how the gesture moves (for [backLiquid])
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return object : android.window.OnBackAnimationCallback {
            override fun onBackStarted(backEvent: android.window.BackEvent) { backLiquid?.started(backEvent.swipeEdge, backEvent.touchY) }
            override fun onBackProgressed(backEvent: android.window.BackEvent) { backLiquid?.moved(backEvent.progress, backEvent.touchY) }
            override fun onBackCancelled() { backLiquid?.ended() }
            override fun onBackInvoked() {
                backLiquid?.ended()
                backInvoked()
            }
        }
        return object : OnBackInvokedCallback {
            override fun onBackInvoked() = backInvoked()
        }
    }

    private fun backInvoked() {
        val keyBackListener: KeyBackListener? = backKeyListener
        if (keyBackListener != null) {
            if (keyBackListener.onBackKey(true, true)) return
        } else if (dismissPopups()) {
            return
        }
        onBackRequested()
    }

    private fun dismissNowTask() {
        val widthNow: Int = screenWidth
        val popupMenu: MyPopupWrap? = this.popupMenu
        this.popupMenu = null
        if (popupMenu == null) {
            return
        }
        popupMenu.dismissNow()
    }

    interface MainHeightListener {
        fun onHeightChanged()
    }

    interface MainInsetListener {
        fun onInsetChanged(bottom: Int)

        fun onImeHidden()
    }

    interface MainViewerListener {
        fun onInset(bottom: Int)
    }

    fun dismissPopups(): Boolean {
        val popupMenu: MyPopupWrap? = this.popupMenu
        this.popupMenu = null
        if (popupMenu == null) {
            return false
        }
        popupMenu.dismiss()
        return true
    }

    fun updateSplitLand(split: Boolean) {
        var splitNow = false
        if (split && PdfSettings.barsSide.value && !isInMultiWindowMode()) {
            var widthNow: Int = screenWidth
            var heightNow: Int = screenHeight
            if (widthNow != 0 && heightNow != 0) {
                if (widthNow < heightNow) {
                    // The cached sizes can still be the portrait ones right after turning
                    val swap = widthNow
                    widthNow = heightNow
                    heightNow = swap
                }
                val index = TtsSettings.webLand.value + TtsSettings.webLand2.value
                if (index <= widthNow / 3 && widthNow - index > heightNow) {
                    splitNow = true
                }
            }
        }
        splitLand = splitNow
    }

    fun decorViewCached(): View? {
        decorViewCache?.let { view ->
            return view
        }
        try {
            val window = getWindow() ?: return decorViewCache
            decorViewCache = window.decorView
            return decorViewCache
        } catch (e: Exception) {
            AppLog.skipped("MainActivity.decorViewCached", e)
        }
        return null
    }

    fun insetsControllerCompat(): WindowInsetsControllerCompat? {
        insetsControllerCache?.let { windowInsetsControllerCompat ->
            return windowInsetsControllerCompat
        }
        val controller = ScreenUtil.insetsController(getWindow(), decorViewCached())
        insetsControllerCache = controller
        return controller
    }

    fun installInsetsListener() {
        if (!MainConst.isApi30Insets || insetsListenerSet) return
        val view = decorViewCached() ?: return
        insetsListenerSet = true
        view.setOnApplyWindowInsetsListener(applyInsetsStep())
        // edge to edge on every Android version, as from Android 15 on it always is (2026-11-29, Google Play's
        // edge-to-edge check): transparent bars, the browser draws its own colours behind them. The bar icons keep the
        // light / dark look the browser chose (ScreenUtil.applyBarAppearance), whatever the styles below would set.
        val controller = insetsControllerCompat()
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNavi = controller?.isAppearanceLightNavigationBars
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(transparent),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(transparent),
        )
        if (controller != null && lightStatus != null && lightNavi != null) {
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNavi
        }
    }

    fun registerBackCallback(keyBackListener: KeyBackListener?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && MainConst.isApi33 && backCallback == null) {
            backKeyListener = keyBackListener
            val callback = backKeyStep()
            backCallback = callback
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                if (keyBackListener != null) OnBackInvokedDispatcher.PRIORITY_OVERLAY else 0,
                callback
            )
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent?): Boolean {
        if (event == null) {
            return false
        }
        if (screenOnView != null && (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL)) {
            updateScreenOn(true)
        }
        return super.dispatchTouchEvent(event)
    }

    fun insetPaddingChanged(): Boolean {
        val view = insetView ?: return false
        return !(view.paddingTop == insetTop && view.paddingBottom == bodyBottomPad() && view.paddingLeft == insetLeft && view.paddingRight == insetRight)
    }

    fun isLandscapeScreen(): Boolean {
        var orientationCache = this.orientationCache
        if (orientationCache == 0) {
            ScreenUtil.screenPoint(this)?.let { size ->
                screenSize = size
                if (isBrowserScreen) {
                    screenWidth = size.x
                    screenHeight = size.y
                }
            }
            val point = screenSize
            if (point == null || point.x <= point.y) {
                this.orientationCache = 1
                orientationCache = 1
            } else {
                this.orientationCache = 2
                orientationCache = 2
            }
        }
        return orientationCache == 2
    }

    fun hasSideGestures(): Boolean {
        if (sideGesturesKnown) {
            return sideGestures
        }
        if (!MainConst.isApi30) {
            return false
        }
        try {
            decorViewCached()?.let { view ->
                return readSideGestures(view.rootWindowInsets)
            }
            return false
        } catch (_: Exception) {
            return false
        }
    }

    fun readSideGestures(windowInsets: WindowInsets?): Boolean {
        if (MainConst.isApi30 && windowInsets != null) {
            try {
                val insets = windowInsets.getInsets(WindowInsets.Type.systemGestures())
                val sideGestures = insets.left > 0 || insets.right > 0
                sideGesturesKnown = true
                this.sideGestures = sideGestures
                return sideGestures
            } catch (e: Exception) {
                AppLog.skipped("MainActivity.readSideGestures", e)
            }
        }
        return false
    }

    fun initMainScreenOn(view: View?) {
        screenOnView = view
    }

    open fun onLauncherResult(requestCode: Int, resultCode: Int, intent: Intent?) {
    }

    open fun onBackRequested() {
        if (dismissPopups()) {
            return
        }
        finish()
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(applicationContext, runnable)
    }

    fun swapScreenOnView(view: View?, keepOn: Boolean) {
        if (keepOn) {
            savedScreenOnView = screenOnView
            screenOnView = view
        } else {
            screenOnView = savedScreenOnView
            savedScreenOnView = null
        }
        screenOnFresh = true
        updateScreenOn(true)
    }

    fun applyInsets(windowInsets: WindowInsets?) {
        var leftPad: Int
        val insetBottom: Int
        var insetRight: Int
        var bottomPad: Int
        var insetTop: Int
        if (!MainConst.isApi30Insets || windowInsets == null) {
            return
        }
        try {
            val statusInsets = windowInsets.getInsets(WindowInsets.Type.statusBars())
            val insets: Insets? = windowInsets.getInsets(WindowInsets.Type.navigationBars())
            if (insets == null) return
            val barInsets = windowInsets.getInsets(WindowInsets.Type.ime())
            if (isBrowserScreen && !sideGesturesKnown) {
                readSideGestures(windowInsets)
            }
            val top = statusInsets.top
            var topPad = 0
            if (top > 0) {
                insetBottom = top
                insetTop = insetBottom
                leftPad = 0
                bottomPad = 0
                insetRight = 0
            } else {
                val bottom = statusInsets.bottom
                if (bottom > 0) {
                    insetBottom = bottom
                    bottomPad = insetBottom
                    leftPad = 0
                    insetTop = 0
                } else {
                    leftPad = statusInsets.left
                    if (leftPad > 0) {
                        insetBottom = 0
                    } else {
                        val right = statusInsets.right
                        if (right > 0) {
                            insetRight = right
                            leftPad = 0
                            insetBottom = 0
                            bottomPad = 0
                            insetTop = 0
                        } else {
                            leftPad = 0
                            insetBottom = 0
                        }
                    }
                    bottomPad = insetBottom
                    insetTop = bottomPad
                }
                insetRight = insetTop
            }
            val topNow = insets.top
            if (topNow > 0) {
                topPad = topNow
                insetTop = topPad
            } else {
                val bottom = insets.bottom
                if (bottom > 0) {
                    topPad = bottom
                    bottomPad = topPad
                } else {
                    val left = insets.left
                    if (left > 0) {
                        leftPad = left
                    } else {
                        val right = insets.right
                        if (right > 0) {
                            insetRight = right
                        }
                    }
                }
            }
            navBottomInset = insets.bottom
            val imeSize = abs(barInsets.bottom - barInsets.top)
            if (imeHeight != imeSize) {
                imeHeight = imeSize
                insetListener?.onInsetChanged(imeSize)
            }
            MainSettings.editLocal { set(MainSettings.statusHeight, insetBottom) }
            MainSettings.editLocal { set(MainSettings.naviHeight, topPad) }
            MainSettings.editLocal { set(MainSettings.statusConfirmed, true) }
            MainSettings.editLocal { set(MainSettings.naviConfirmed, true) }
            if (isBrowserScreen) {
                leftInset = leftPad
            } else if (imeInBottomInset && imeSize > bottomPad) {
                bottomPad = imeSize
            }
            this.insetTop = insetTop
            this.insetBottom = bottomPad
            insetLeft = leftPad
            this.insetRight = insetRight
            if (insetsDeferred) {
                mainHandler?.let { handler ->
                    handler.post { inset() }
                    return
                }
                return
            }
            if (!insetPaddingChanged()) return
            val handler = mainHandler ?: return
            handler.post { insetPaddingChangedNow() }
        } catch (e: Exception) {
            AppLog.skipped("MainActivity.applyInsets", e)
        }
    }

    override fun launchForResult(intent: Intent?, requestCode: Int) {
        if (requestCode !in 0..RequestCode.LAST_LAUNCHER) {
            if (intent != null) {
                startActivity(intent)
            }
            return
        }
        if (intent == null) {
            // registration: before the activity starts (onCreate); the result comes back with the same code
            launchers[requestCode] = registerForActivityResult(StartActivityForResult()) { result ->
                onLauncherResult(requestCode, result.resultCode, result.data)
            }
            return
        }
        // a code nobody registered does nothing, as before
        launchers[requestCode]?.launch(intent, null)
    }

    /**
     * Android 12L only (minSdk 32): from Android 13 on, back goes through [BackKeyStep] instead. No `super` call on
     * purpose: it would close the activity, while back here first closes popups and steps back in the page / tabs.
     */
    @Deprecated("Deprecated in Java")
    @android.annotation.SuppressLint("MissingSuperCall")
    override fun onBackPressed() {
        if (dismissPopups()) {
            return
        }
        onBackRequested()
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)
        if (configuration.orientation == 2) {
            orientationCache = 2
        } else {
            orientationCache = 1
        }
        runInBackground(Runnable { currentLocale() })
        if (popupMenu == null) return
        val handler = mainHandler ?: return
        handler.post { dismissNowTask() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mainHandler = Handler(Looper.getMainLooper())
        runInBackground(Runnable { currentLocale() })
        if (ownBackHandling) {
            return
        }
        registerBackCallback(null)
    }

    override fun onDestroy() {
        super.onDestroy()
        screenOnView = null
        savedScreenOnView = null
        heldScreenOnView = null
        WebData.clearHandler(mainHandler)
        mainHandler = null
        decorViewCache = null
        insetsControllerCache = null
        screenSize = null
        insetView = null
        insetListener = null
        heightListener = null
        backCallback = null
        backKeyListener = null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        updateScreenOn(true)
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        updateScreenOn(false)
        val handler: Handler? = if (popupMenu != null) mainHandler else null
        if (popupMenu != null && handler != null) {
            handler.post { dismissNowTask() }
        }
        val mainApp: MainApp? = MainApp.from(getApplicationContext())
        if (mainApp == null || !mainApp.downBinding) return
        val mainDownSvc = mainApp.downService ?: return
        mainDownSvc.setTimer(true)
    }

    override fun onResume() {
        super.onResume()
        resumeRefresh = true
        sideGesturesKnown = false
        runInBackground(Runnable { currentLocale() })
        screenOnFresh = true
        updateScreenOn(true)
        val mainApp: MainApp? = MainApp.from(getApplicationContext())
        if (mainApp == null || !mainApp.downBinding) return
        val mainDownSvc = mainApp.downService ?: return
        mainDownSvc.setTimer(false)
    }

    fun scheduleScreenOff() {
        val view = this.screenOnView ?: return
        val index = 3600000 - screenOffTimeout
        if (index <= 0) {
            if (!view.keepScreenOn) return
            val handler = mainHandler ?: return
            handler.post { releaseScreenOn() }
            return
        }
        screenOffJob?.cancel()
        screenOffJob = lifecycleScope.launch {
            delay(index.toLong())
            updateScreenOn(false)
        }
        val screenOnView = this.screenOnView
        if (screenOnView == null || screenOnView.keepScreenOn) return
        val handler = mainHandler ?: return
        handler.post { keepScreenOn() }
    }

    fun updateScreenOn(keepOn: Boolean) {
        if (screenOnView != null) {
            screenOffJob?.cancel()
            val screenOff = PdfSettings.screenOff.value
            if (screenOff == 2) {
                val view = screenOnView
                if (view == null || view.keepScreenOn) return
                val handler = mainHandler ?: return
                handler.post { keepScreenOn() }
                return
            }
            if (keepOn && screenOff != 0) {
                if (!screenOnFresh) {
                    scheduleScreenOff()
                    return
                } else {
                    screenOnFresh = false
                    runInBackground(scheduleScreenOffTask())
                    return
                }
            }
            val view = screenOnView
            if (view == null || !view.keepScreenOn) return
            val handler = mainHandler ?: return
            handler.post { releaseScreenOn() }
        }
    }

    fun holdScreenOn(view: View?, keepOn: Boolean) {
        screenOffJob?.cancel()
        if (keepOn) {
            heldScreenOnView = screenOnView
            screenOnView = null
            view?.keepScreenOn = true
        } else {
            view?.keepScreenOn = false
            screenOnView = heldScreenOnView
            heldScreenOnView = null
            screenOnFresh = true
            updateScreenOn(true)
        }
    }

    override fun launchExternalForResult(intent: Intent?, requestCode: Int) {
        launchForResult(intent, requestCode)
    }

    companion object {
        var screenWidth: Int = 0
        var screenHeight: Int = 0
        var leftInset: Int = 0
        var splitLand: Boolean = false
    }
}
