package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.web.VideoSource
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.view.WindowInsetsControllerCompat
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.AppIntents.showPermissionNote
import ch.opumlabs.opumbrowser.main.EditTextFocusChange
import ch.opumlabs.opumbrowser.main.HideKeyboardLaterTask
import ch.opumlabs.opumbrowser.main.HideKeyboardTask
import ch.opumlabs.opumbrowser.main.InputMethodsTask
import ch.opumlabs.opumbrowser.main.MainUtil.RequestFocusTask
import ch.opumlabs.opumbrowser.main.ShowKeyboardTask
import ch.opumlabs.opumbrowser.main.MainUtil.SizeItem
import ch.opumlabs.opumbrowser.main.MainUtil.TopRound16Outline
import ch.opumlabs.opumbrowser.main.MainUtil.isSecretLocked
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putInt
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ImageSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.VideoSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.IntArray
import kotlin.Long
import kotlin.String
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.plus
import kotlin.times
import kotlin.toString

object ScreenUtil {
    /** Last result of [isTapInside] for the current gesture. */
    private var lastTapInside: Boolean = false

    @JvmStatic
    fun screenBrightnessPercent(context: Context?): Int {
        var brightness: Int
        if (context == null) {
            return 90
        }
        try {
            brightness = Settings.System.getInt(context.contentResolver, "screen_brightness", -1)
        } catch (_: Exception) {
            brightness = -1
        }
        if (brightness == -1) {
            return 90
        }
        return Math.round((brightness / 255.0f) * 100.0f)
    }

    @JvmStatic
    fun applyDisplayCutout(window: Window?, showStatusBar: Boolean, cutoutOn: Boolean) {
        val index = Build.VERSION.SDK_INT
        if (index >= 35 || index < 28 || window == null) return
        val attributes = window.attributes ?: return
        // into the cutout: ALWAYS, as Android 15 and later always do (SHORT_EDGES is deprecated there)
        val layoutInDisplayCutoutMode =
            if (cutoutOn) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else 0
        if (attributes.layoutInDisplayCutoutMode == layoutInDisplayCutoutMode) {
            return
        }
        attributes.layoutInDisplayCutoutMode = layoutInDisplayCutoutMode
        window.attributes = attributes
    }

    @JvmStatic
    fun screenOffTimeout(context: Context?): Int {
        if (context == null) {
            return 0
        }
        try {
            return Settings.System.getInt(context.contentResolver, "screen_off_timeout", 0)
        } catch (_: Exception) {
            return 0
        }
    }

    @JvmStatic
    fun screenSize(activity: Activity?): SizeItem? {
        if (activity == null) {
            return null
        }
        val systemBarTypes = WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
        val currentWindowMetrics = activity.windowManager.currentWindowMetrics
        val insetsIgnoringVisibility =
            currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(systemBarTypes)
        val bounds = currentWindowMetrics.bounds
        return SizeItem(
            (bounds.width() - insetsIgnoringVisibility.left) - insetsIgnoringVisibility.right,
            (bounds.height() - insetsIgnoringVisibility.top) - insetsIgnoringVisibility.bottom
        )
    }


    @JvmStatic
    fun topBarSize(): Int {
        if (MainSettings.topItems.value.isNullOrEmpty()) {
            return 0
        }
        return PdfSettings.topHeight.value
    }

    @JvmStatic
    fun toggleSystemBars(
        window: Window?,
        view: View?,
        windowInsetsControllerCompat: WindowInsetsControllerCompat?,
        showStatusBar: Boolean,
        showNavBar: Boolean
    ) {
        if (window == null) {
            return
        }
        val controller = windowInsetsControllerCompat ?: insetsController(window, view) ?: return
        if (showStatusBar) {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        } else {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
        if (showNavBar) {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }

    @JvmStatic
    fun topBarHeight(): Int {
        if (!PdfSettings.topToBottom.value) {
            val barSize = topBarSize()
            val tabBar = BrowserSettings.tabBar.value
            return (if (tabBar == 1 || tabBar == 2) PdfSettings.tabHeight.value else 0) + barSize
        }
        val tabBar = BrowserSettings.tabBar.value
        if (tabBar == 1 || tabBar == 2) {
            return PdfSettings.tabHeight.value
        }
        return 0
    }

    @JvmStatic
    fun applySystemBarsMode(
        window: Window?,
        view: View?,
        windowInsetsControllerCompat: WindowInsetsControllerCompat?,
        showStatusBar: Boolean,
        showNavBar: Boolean
    ) {
        if (window == null) {
            return
        }
        val controller = windowInsetsControllerCompat ?: insetsController(window, view) ?: return
        if (showStatusBar && showNavBar) {
            return
        }
        controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    @JvmStatic
    fun pxToDp(context: Context?, px: Float): Float {
        if (context == null) {
            return 0.0f
        }
        val resources = context.resources.displayMetrics.density
        return if ((resources).compareTo(0.0f) == 0) px else px / resources
    }

    /**
     * The app's screens go dark while a full-screen [overlay] (video, capture editor) is open, else follow the theme
     * (taken again from [activity]'s resources, which may have changed while the overlay was up).
     */
    @JvmStatic
    fun setOverlayDark(activity: Activity?, overlay: Boolean) {
        if (activity != null) AppState.setThemeDark(ColorUtil.isDarkResources(activity.resources, true))
        AppState.setOverlayDark(overlay)
    }

    @JvmStatic
    fun dpToPx(context: Context?, penSize: kotlin.Float): kotlin.Float {
        if (context == null) {
            return 0.0f
        }
        return penSize * context.resources.displayMetrics.density
    }

    @JvmStatic
    fun isInsideView(rawX: Int, rawY: Int, slop: Int, view: View?): Boolean {
        if (view != null) {
            var location: IntArray? = MainApp.locationBuffer
            if (location == null) {
                location = IntArray(2)
                MainApp.locationBuffer = location
            }
            view.getLocationOnScreen(location)
            var index = location[0]
            var top = location[1]
            var width = view.width + index
            var height = view.height + top
            if (slop != 0) {
                index -= slop
                width += slop
                top -= slop
                height += slop
            }
            if (index < width && top < height && rawX >= index && rawX < width && rawY >= top && rawY < height) {
                return true
            }
        }
        return false
    }

    @JvmStatic
    fun pointDistance(touchX: kotlin.Float, rawX: kotlin.Float, touchY: kotlin.Float, rawY: kotlin.Float): kotlin.Float {
        val dx = touchX - rawX
        val dy = touchY - rawY
        return sqrt(((dy * dy) + (dx * dx)).toDouble()).toFloat()
    }

    @JvmStatic
    fun applyRotationLock(exitedVideoType: VideoSource, mainActivity: MainActivity?, videoWasImage: Boolean) {
        if (mainActivity != null) {
            var orientation = 6
            if (!videoWasImage || exitedVideoType == VideoSource.READER) {
                val rotation = MainSettings.appRotation.value
                if (rotation == 1) {
                    orientation = 1
                } else if (rotation != 2) {
                    orientation = -1
                }
                try {
                    if (orientation == mainActivity.requestedOrientation) {
                        return
                    }
                } catch (e: Exception) {
                    AppLog.skipped("ScreenUtil.applyRotationLock", e)
                }
                setActivityOrientation(mainActivity, orientation)
            }
        }
    }

    @JvmStatic
    fun isLandscape(context: Context?): Boolean {
        val point = screenPoint(context)
        return point != null && point.x > point.y
    }

    @JvmStatic
    fun isRtl(context: Context?): Boolean {
        return context != null && context.resources.configuration
            .getLayoutDirection() == 1
    }

    @JvmStatic
    fun navBarInset(context: Context?, window: Window?, view: View?): Int {
        var view = view
        val naviHeight = if (MainSettings.naviConfirmed.value) MainSettings.naviHeight.value else 0
        if (MainSettings.naviConfirmed.value && naviHeight > 0) {
            return naviHeight
        }
        if (window != null) {
            if (view == null) {
                view = window.decorView
            }
            val rect = Rect()
            view.getWindowVisibleDisplayFrame(rect)
            if (rect.bottom > 0) {
                val point = screenPoint(context)
                val index = (if (point == null) 0 else point.y) - rect.bottom
                if (index > 0 && index < (dpToPx(context, 140.0f).toInt())) {
                    val savedHeight = MainSettings.naviHeight.value
                    val sameHeight = savedHeight == index
                    if (savedHeight == index && MainSettings.naviConfirmed.value == sameHeight) {
                        return savedHeight
                    }
                    MainSettings.editLocal { set(MainSettings.naviConfirmed, sameHeight) }
                    MainSettings.editLocal { set(MainSettings.naviHeight, index) }
                    val prefs = get(context, false)
                    prefs.putInt(MainSettings.naviHeight.value, "mNaviHeight2")
                    prefs.putBool("mNaviConfirm", MainSettings.naviConfirmed.value)
                    prefs.saveAsync()
                    return MainSettings.naviHeight.value
                }
            }
        }
        return 0
    }

    @JvmStatic
    fun applyVideoRotation(activity: Activity?) {
        if (activity == null) {
            return
        }
        val rotation = VideoSettings.rotation.value
        if (rotation == 1) {
            showPermissionNote(activity, 7)
        } else if (rotation == 2) {
            showPermissionNote(activity, 6)
        } else {
            showPermissionNote(activity, 4)
        }
    }

    @JvmStatic
    fun hasTopTitle(): Boolean {
        if (!PdfSettings.topToBottom.value || MainSettings.topItems.value.isNullOrEmpty()) {
            return !MainSettings.botItems.value.isNullOrEmpty()
        }
        return true
    }

    @JvmStatic
    fun editTextValue(editText: EditText?, trim: Boolean): String? {
        if (editText == null) return null
        val editable = editText.text ?: return null
        val valueText = editable.toString()
        return if (!trim || valueText.isNullOrEmpty()) valueText else valueText.trim { it <= ' ' }
    }

    @JvmStatic
    fun hasTopTabBar(): Boolean {
        val tabBar = BrowserSettings.tabBar.value
        return tabBar == 3 || tabBar == 4
    }

    @JvmStatic
    fun detachFromParent(view: View?) {
        if (view != null) {
            try {
                val parent = view.parent
                if (parent == null || parent !is ViewGroup) {
                    return
                }
                parent.removeViewInLayout(view)
            } catch (e: Exception) {
                AppLog.skipped("ScreenUtil.detachFromParent", e)
            }
        }
    }

    @JvmStatic
    fun removeFromParent(view: View?) {
        if (view != null) {
            try {
                val parent = view.parent
                if (parent == null || parent !is ViewGroup) {
                    return
                }
                parent.removeView(view)
            } catch (e: Exception) {
                AppLog.skipped("ScreenUtil.removeFromParent", e)
            }
        }
    }

    @JvmStatic
    fun hasBottomTitle(): Boolean {
        if (PdfSettings.topToBottom.value) {
            return false
        }
        return !MainSettings.topItems.value.isNullOrEmpty()
    }

    @JvmStatic
    fun isSmallScreen(context: Context?): Boolean {
        val point = screenPoint(context)
        return point != null && min(point.x, point.y) < MainApp.dp600
    }

    @JvmStatic
    fun closeKeyboard(context: Context?, view: View?) {
        if (context == null || view == null) {
            return
        }
        val mainApp: MainApp? = MainApp.from(context)
        if (mainApp == null || mainApp.inputMethodCache == null) {
            Background.run(context, HideKeyboardLaterTask(context, view))
        } else {
            MainApp.postToMain(context, HideKeyboardTask(context, view))
        }
    }

    @JvmStatic
    fun postRequestLayout(view: View?) {
        if (view == null) {
            return
        }
        view.post(RequestFocusTask(view))
    }

    @JvmStatic
    fun openKeyboard(context: Context?, view: View?) {
        if (context == null || view == null) {
            return
        }
        val mainApp: MainApp? = MainApp.from(context)
        if (mainApp == null || mainApp.inputMethodCache == null) {
            Background.run(context, InputMethodsTask(context, view))
        } else {
            MainApp.postToMain(context, ShowKeyboardTask(context, view))
        }
    }

    @JvmStatic
    fun disablePersonalizedIme(editText: EditText?) {
        if (!isSecretLocked() || editText == null) {
            return
        }
        try {
            editText.imeOptions = editText.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        } catch (e: Exception) {
            AppLog.skipped("ScreenUtil.disablePersonalizedIme", e)
        }
    }

    @JvmStatic
    fun pipAspectRatio(pipWidth: Int, pipHeight: Int): Rational {
        if (pipWidth == 1280 && pipHeight == 720) {
            return Rational(pipWidth, pipHeight)
        }
        val rational = Rational(pipWidth, pipHeight)
        val ratio = rational.toFloat()
        if (ratio < 0.41841f) {
            return Rational(Math.round(pipHeight * 0.42f), pipHeight)
        }
        return if (ratio > 2.39f) Rational(pipWidth, Math.round(pipWidth / 2.38f)) else rational
    }

    @JvmStatic
    fun applyWindowBrightness(window: Window?, index: Int, user: Boolean) {
        var index = index
        val screenBrightness: kotlin.Float
        if (window != null) {
            if (user) {
                if (index < 0) {
                    index = 0
                } else if (index > 100) {
                    index = 100
                }
                screenBrightness = index / 100.0f
            } else {
                screenBrightness = -1.0f
            }
            val attributes = window.attributes
            if ((attributes.screenBrightness).compareTo(screenBrightness) != 0) {
                attributes.screenBrightness = screenBrightness
                window.attributes = attributes
                window.addFlags(4)
            }
        }
    }

    @JvmStatic
    fun viewSnapshotScaled(view: View?, backColor: Int, scale: kotlin.Float, freeMem: Long, config: Bitmap.Config?): Bitmap? {
        var config = config
        var maxHeight: Int = 0
        if (view == null) {
            return null
        }
        try {
            val width = view.width
            var height = view.height
            if (width != 0 && height != 0) {
                val maxHeight = if (freeMem > 0) (freeMem / ((width.toLong()) shl 5)).toInt() else 0
                if (freeMem > 0 && height > maxHeight) {
                    height = maxHeight
                }
                val scaledWidth = Math.round(width * scale)
                val scaledHeight = Math.round(height * scale)
                if (scaledWidth != 0 && scaledHeight != 0) {
                    view.invalidate()
                    if (config == null) {
                        config = Bitmap.Config.ARGB_8888
                    }
                    val bitmapCreateBitmap = Bitmap.createBitmap(scaledWidth, scaledHeight, config)
                    val canvas = Canvas(bitmapCreateBitmap)
                    if (backColor != 0) {
                        canvas.drawColor(backColor)
                    }
                    canvas.scale(scale, scale)
                    view.draw(canvas)
                    return bitmapCreateBitmap
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ScreenUtil.viewSnapshotScaled", e)
        } catch (_: OutOfMemoryError) {
        }
        return null
    }

    @JvmStatic
    fun viewScreenX(view: View?): Int {
        if (view == null) {
            return 0
        }
        var location: IntArray? = MainApp.locationBuffer
        if (location == null) {
            location = IntArray(2)
            MainApp.locationBuffer = location
        }
        view.getLocationOnScreen(location)
        return location[0]
    }

    @JvmStatic
    fun viewScreenY(view: View?): Int {
        if (view == null) {
            return 0
        }
        var location: IntArray? = MainApp.locationBuffer
        if (location == null) {
            location = IntArray(2)
            MainApp.locationBuffer = location
        }
        view.getLocationOnScreen(location)
        return location[1]
    }

    @JvmStatic
    fun selectAllOnFocus(editText: EditText?, focusAll: Boolean) {
        if (editText == null) {
            return
        }
        editText.setSelectAllOnFocus(focusAll)
        if (focusAll) {
            editText.onFocusChangeListener = null
        } else {
            editText.onFocusChangeListener = EditTextFocusChange(editText)
        }
    }

    @JvmStatic
    fun isTapInside(point: Point?, motionEvent: MotionEvent?, withStatus: Boolean): Boolean {
        val top: Int
        var bottom = 0
        if (motionEvent == null) {
            return false
        }
        if (motionEvent.actionMasked != MotionEvent.ACTION_DOWN) {
            return lastTapInside
        }
        lastTapInside = false
        val y = motionEvent.y
        val dp20Px: Int = MainApp.dp20
        if (y < dp20Px) {
            lastTapInside = !withStatus
            return lastTapInside
        }
        if (point != null) {
            bottom = point.x
            top = point.y
        } else {
            top = 0
        }
        if (bottom > top) {
            val x = motionEvent.x
            val edge: Int = MainApp.dp20
            if (x < edge || x > bottom - edge) {
                lastTapInside = true
            }
        } else if (y > top - dp20Px) {
            lastTapInside = !withStatus
        }
        return lastTapInside
    }

    @JvmStatic
    fun viewSnapshot(view: View?, scale: kotlin.Float): Bitmap? {
        if (view == null) {
            return null
        }
        try {
            val width = view.width
            val height = view.height
            if (width != 0 && height != 0) {
                val scaledWidth = Math.round(width * scale)
                val scaledHeight = Math.round(height * scale)
                if (scaledWidth != 0 && scaledHeight != 0) {
                    val bitmapCreateBitmap =
                        Bitmap.createBitmap(scaledWidth, scaledHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmapCreateBitmap)
                    val rect = RectF()
                    rect.set(0.0f, 0.0f, scaledWidth.toFloat(), scaledHeight.toFloat())
                    val radius: kotlin.Float = MainApp.dp8 * scale
                    val path = Path()
                    path.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
                    path.close()
                    canvas.clipPath(path)
                    canvas.scale(scale, scale)
                    view.draw(canvas)
                    return bitmapCreateBitmap
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("ScreenUtil.viewSnapshot", e)
        } catch (_: OutOfMemoryError) {
        }
        return null
    }

    @JvmStatic
    fun hapticTap(view: View?) {
        if (view == null) {
            return
        }
        view.performHapticFeedback(1, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 1 else 3)
    }

    @JvmStatic
    fun updateCutoutInsets(context: Context?, window: Window?, view: View?) {
        var view = view
        if (window != null) {
            if (view == null) {
                try {
                    view = window.decorView
                } catch (_: Exception) {
                    return
                }
            }
            val rect = Rect()
            view.getWindowVisibleDisplayFrame(rect)
            var statusHeight = MainSettings.statusHeight.value
            var statusOk = MainSettings.statusConfirmed.value
            var naviHeight = MainSettings.naviHeight.value
            var naviOk = MainSettings.naviConfirmed.value
            if (BrowserSettings.showStatus.value && rect.top > 0) {
                val adHeight = dpToPx(context, 70.0f).toInt()
                val top = rect.top
                if (top < adHeight) {
                    statusOk = statusHeight == top
                    statusHeight = top
                }
            }
            if (BrowserSettings.showNavi.value && rect.bottom > 0) {
                val point = screenPoint(context)
                val index = (if (point == null) 0 else point.y) - rect.bottom
                if (index > 0 && index < (dpToPx(context, 140.0f).toInt())) {
                    naviOk = naviHeight == index
                    naviHeight = index
                }
            }
            if (MainSettings.statusHeight.value == statusHeight && MainSettings.statusConfirmed.value == statusOk && MainSettings.naviHeight.value == naviHeight && MainSettings.naviConfirmed.value == naviOk) {
                return
            }
            MainSettings.editLocal { set(MainSettings.statusConfirmed, statusOk) }
            MainSettings.editLocal { set(MainSettings.statusHeight, statusHeight) }
            MainSettings.editLocal { set(MainSettings.naviConfirmed, naviOk) }
            MainSettings.editLocal { set(MainSettings.naviHeight, naviHeight) }
            val prefs = get(context, false)
            prefs.putInt(MainSettings.statusHeight.value, "mStatusHeight")
            prefs.putBool("mStatusConfirm", MainSettings.statusConfirmed.value)
            prefs.putInt(MainSettings.naviHeight.value, "mNaviHeight2")
            prefs.putBool("mNaviConfirm", MainSettings.naviConfirmed.value)
            prefs.saveAsync()
        }
    }

    @JvmStatic
    fun bottomBarHeightPref(): Int {
        if (MainSettings.botItems.value.isNullOrEmpty()) {
            return 0
        }
        return PdfSettings.botHeight.value
    }

    /**
     * Glass look (owner, 2026-12-03): the page runs under Android's navigation bar and the bottom bar grows down over
     * it by this much (px), so bar and navigation strip are one piece of glass; 0 when not (glass off, no bar at the
     * bottom, keyboard open, landscape, video). Set by `WebViewActivity.updateNavUnderBar`.
     */
    @JvmStatic
    var navUnderBar: Int = 0

    /** The bars at the bottom of the screen and the part of the navigation bar they cover ([navUnderBar]). */
    @JvmStatic
    fun bottomInsetTotal(): Int {
        val bars = bottomBarsHeight()
        return if (bars > 0) bars + navUnderBar else 0
    }

    /** The height of the bars at the bottom of the screen (bottom bar, tab bar, and the top bar when it sits there). */
    @JvmStatic
    fun bottomBarsHeight(): Int {
        val barHeight: Int
        var bottom = 0
        if (!PdfSettings.topToBottom.value) {
            barHeight = bottomBarHeightPref()
            if (hasTopTabBar()) {
                bottom = PdfSettings.tabHeight.value
            }
        } else {
            if (!MainActivity.splitLand) {
                return (if (hasTopTabBar()) PdfSettings.tabHeight.value else 0) + bottomBarHeightPref() + topBarSize()
            }
            barHeight = max(topBarSize(), bottomBarHeightPref())
            if (hasTopTabBar()) {
                bottom = PdfSettings.tabHeight.value
            }
        }
        return bottom + barHeight
    }

    @JvmStatic
    fun applyViewerOrientation(activity: Activity?) {
        if (activity == null) {
            return
        }
        val rotation = ImageSettings.rotation.value
        if (rotation == 1) {
            showPermissionNote(activity, 7)
        } else if (rotation == 2) {
            showPermissionNote(activity, 6)
        } else {
            showPermissionNote(activity, 4)
        }
    }

    @JvmStatic
    fun applyIncognitoIme(editText: EditText?) {
        if (editText == null) {
            return
        }
        try {
            val imeOptions = editText.imeOptions
            editText.imeOptions = if (isSecretLocked()) imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING.inv()
        } catch (e: Exception) {
            AppLog.skipped("ScreenUtil.applyIncognitoIme", e)
        }
    }

    @JvmStatic
    fun clipRound3(view: View?) {
        if (view == null) {
            return
        }
        view.outlineProvider = TopRound16Outline()
        view.clipToOutline = true
    }

    @JvmStatic
    fun maxTextureSize(): Int {
        val maxSize = PdfSettings.maxTexSize.value
        if (maxSize > 0) {
            return maxSize
        }
        return 2048
    }

    @JvmStatic
    fun initMaxTextureSize(context: Context?) {
        val maximumBitmapWidth = if (PdfSettings.maxTexSize.value <= 0) (Canvas().maximumBitmapWidth / 2) else 0
        if (PdfSettings.maxTexSize.value <= 0 && maximumBitmapWidth > 0) {
            PdfSettings.edit(context) { set(PdfSettings.maxTexSize, maximumBitmapWidth) }
        }
    }

    @JvmStatic
    fun insetsController(window: Window?, view: View?): WindowInsetsControllerCompat? {
        var view = view
        if (window == null) {
            return null
        }
        if (view == null) {
            try {
                view = window.decorView
            } catch (_: Exception) {
                return null
            }
        }
        return WindowInsetsControllerCompat(window, view)
    }

    @JvmStatic
    fun screenPoint(context: Context?): Point? {
        if (context == null) {
            return null
        }
        val point = Point()
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val currentWindowMetrics = windowManager.currentWindowMetrics
        val insetsIgnoringVisibility =
            currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(0)
        val bounds = currentWindowMetrics.bounds
        point.x = (bounds.width() - insetsIgnoringVisibility.left) - insetsIgnoringVisibility.right
        point.y = (bounds.height() - insetsIgnoringVisibility.top) - insetsIgnoringVisibility.bottom
        return point
    }

    @JvmStatic
    fun applyScreenOrientation(activity: Activity?) {
        if (activity != null) {
            val rotation = MainSettings.appRotation.value
            if (rotation == 1) {
                showPermissionNote(activity, 1)
            } else if (rotation == 2) {
                showPermissionNote(activity, 6)
            }
        }
    }

    @JvmStatic
    fun applyImageOrientation(activity: Activity?) {
        val rotation = MainSettings.appRotation.value
        if (rotation == 1) {
            showPermissionNote(activity, 1)
        } else if (rotation == 2) {
            showPermissionNote(activity, 6)
        } else {
            showPermissionNote(activity, -1)
        }
    }

    @JvmStatic
    fun statusBarInsetPx(context: Context?, window: Window?, view: View?): Int {
        var view = view
        val statusHeight = if (MainSettings.statusConfirmed.value) MainSettings.statusHeight.value else 0
        if (MainSettings.statusConfirmed.value && statusHeight > 0) {
            return statusHeight
        }
        if (window == null) {
            return 0
        }
        if (view == null) {
            view = window.decorView
        }
        val rect = Rect()
        view.getWindowVisibleDisplayFrame(rect)
        if (rect.top <= 0) {
            return 0
        }
        val fallbackHeight = dpToPx(context, 70.0f).toInt()
        val top = rect.top
        if (top >= fallbackHeight) {
            return 0
        }
        val savedHeight = MainSettings.statusHeight.value
        val sameTop = savedHeight == top
        if (savedHeight == top && MainSettings.statusConfirmed.value == sameTop) {
            return savedHeight
        }
        MainSettings.editLocal { set(MainSettings.statusConfirmed, sameTop) }
        MainSettings.editLocal { set(MainSettings.statusHeight, top) }
        val prefs = get(context, false)
        prefs.putInt(MainSettings.statusHeight.value, "mStatusHeight")
        prefs.putBool("mStatusConfirm", MainSettings.statusConfirmed.value)
        prefs.saveAsync()
        return MainSettings.statusHeight.value
    }

    /**
     * A tablet or an opened foldable: the display's shorter side is at least 600 dp (the whole display, not the app's
     * window, so split screen does not count). From Android 16 on, Android ignores an app's orientation lock there;
     * the app sets none there on any Android version, so all behave alike (2026-11-30, Google Play's large-screen check).
     */
    @JvmStatic
    fun isLargeDevice(context: Context?): Boolean {
        if (context == null) return false
        return try {
            val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
            min(bounds.width(), bounds.height()) / context.resources.displayMetrics.density >= 600f
        } catch (_: Throwable) {
            false
        }
    }

    /** Every orientation the browser asks for comes here: on large devices ([isLargeDevice]) it stays free. */
    @JvmStatic
    fun setActivityOrientation(activity: Activity?, orientation: Int) {
        if (activity != null) {
            try {
                activity.requestedOrientation = if (isLargeDevice(activity)) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else orientation
            } catch (e: Exception) {
                AppLog.skipped("ScreenUtil.setActivityOrientation", e)
            }
        }
    }

    @JvmStatic
    fun isFullScreenOff(): Boolean {
        if (MainConst.isApi30Insets) {
            return !BrowserSettings.showStatus.value
        }
        return false
    }

    @JvmStatic
    fun isInRect(rectF: RectF?, x: Int, y: Int): Boolean {
        if (rectF == null) {
            return false
        }
        val xF = x.toFloat()
        if (xF < rectF.left || xF >= rectF.right) {
            return false
        }
        val yF = y.toFloat()
        return yF >= rectF.top && yF < rectF.bottom
    }

    @JvmStatic
    fun applyBarAppearance(
        window: Window?,
        view: View?,
        windowInsetsControllerCompat: WindowInsetsControllerCompat?,
        isDark: Boolean,
        isWebDark: Boolean
    ) {
        var view = view
        if (window != null) {
            val lightStatus = !isDark
            val lightNavi = !isWebDark
            val controller = windowInsetsControllerCompat ?: insetsController(window, view) ?: return
            if (controller.isAppearanceLightStatusBars() != lightStatus) {
                controller.setAppearanceLightStatusBars(lightStatus)
            }
            if (controller.isAppearanceLightNavigationBars() != lightNavi) {
                controller.setAppearanceLightNavigationBars(lightNavi)
            }
        }
    }
}
