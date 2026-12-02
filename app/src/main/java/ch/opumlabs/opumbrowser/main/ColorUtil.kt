package ch.opumlabs.opumbrowser.main

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.ColorUtils
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.hasTopTabBar
import ch.opumlabs.opumbrowser.main.WebData.resetTextSizePref
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.plus
import kotlin.times

object ColorUtil {
    @JvmStatic
    fun parseColorSafe(part: String?): Int {
        if (part.isNullOrEmpty()) {
            return -1
        }
        try {
            return part.toInt()
        } catch (_: Exception) {
            return -1
        }
    }

    @JvmStatic
    fun themeColorAt(id: Int, extraTint: Int): Int {
        if (extraTint == 0) {
            if (id >= 0) {
                val blackIcons = MainConst.moreIconsBlack
                if (id < blackIcons.size) {
                    return blackIcons[id]
                }
            }
            return MainConst.mainMenuIconsBlack[0]
        }
        if (id >= 0) {
            val darkIcons = MainConst.moreIconsDark
            if (id < darkIcons.size) {
                return darkIcons[id]
            }
        }
        return MainConst.mainMenuIconsDark[0]
    }

    @JvmStatic
    fun isLightColor(color: Int): Boolean {
        return color == 0 || ColorUtils.calculateLuminance(color) > 0.5
    }

    @JvmStatic
    fun themeIconColor(barColor: Int, tintColor: Int): Int {
        if (barColor == 0) {
            return 0xFFE0E0E0.toInt()
        }
        if (barColor == 1) {
            return 0xFF3F3F3F.toInt()
        }
        return tintColor
    }

    @JvmStatic
    fun isDarkMode(): Boolean {
        return if (SyncSettings.secretMode.value) BrowserSettings.quickBackSecret.value else BrowserSettings.quickBack.value
    }

    @JvmStatic
    fun alphaFromPercent(penAlpha: Int): Int {
        var penAlpha = penAlpha
        if (penAlpha < 0) {
            penAlpha = 0
        } else if (penAlpha > 90) {
            penAlpha = 90
        }
        return Math.round(((100 - penAlpha) * 255) / 100.0f)
    }

    @JvmStatic
    fun isDarkResources(resources: Resources?, night: Boolean): Boolean = isDarkFor(night, resources?.configuration?.uiMode)

    @JvmStatic
    fun isDarkTheme(night: Boolean, configuration: Configuration): Boolean = isDarkFor(night, configuration.uiMode)

    /**
     * The one theme rule: with "follow the system" the system's night mode ([uiMode], null = unknown = light), else the
     * app's own choice ([night]: the app's screens, `themeUi`; otherwise web pages, `themeWeb`).
     */
    private fun isDarkFor(night: Boolean, uiMode: Int?): Boolean = if (BrowserSettings.themeSys.value) {
        uiMode != null && (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    } else {
        (if (night) BrowserSettings.themeUi.value else BrowserSettings.themeWeb.value) == 1
    }

    @JvmStatic
    fun isDarkPage(onStartPage: Boolean): Boolean {
        return AppState.darkUi || isDarkWebPage(onStartPage)
    }

    @JvmStatic
    fun isDarkBarIcons(barColor: Int, onStartPage: Boolean): Boolean {
        if (barColor == 0 || hasTopTabBar() || isDarkWebPage(onStartPage)) {
            return true
        }
        return onStartPage && BrowserSettings.headMode() != 2
    }

    @JvmStatic
    fun editorTextColor(): Int {
        val filterUse = EditorSettings.scrFilUse.value
        if (filterUse == 1) {
            return PrefEditor.scrFilArgb
        }
        if (filterUse == 2 && AppState.darkUi && AppState.darkWeb) {
            return PrefEditor.scrFilArgb
        }
        return 0
    }

    @JvmStatic
    fun lighterColor(headColor: Int): Int {
        if (headColor == 0) {
            return 0
        }
        if (headColor == 0xFF000000.toInt()) {
            return 0xFF333333.toInt()
        }
        return ColorUtils.blendARGB(headColor, -1, 0.2f)
    }

    @JvmStatic
    fun alphaColor(color: Int, sizeValue: Int): Int {
        var sizeValue = sizeValue
        if (sizeValue < 20) {
            sizeValue = 20
        } else if (sizeValue > 100) {
            sizeValue = 100
        }
        return (Math.round(((100 - sizeValue) * 255) / 100.0f) shl 24) or (color and 16777215)
    }

    @JvmStatic
    fun blendColors(statusColor: Int, filterTint: Int): Int {
        val bitmapCreateBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmapCreateBitmap)
        canvas.drawColor(statusColor)
        canvas.drawColor(filterTint)
        val pixel = bitmapCreateBitmap.getPixel(0, 0)
        bitmapCreateBitmap.recycle()
        return pixel
    }

    @JvmStatic
    fun isDarkWebPage(onStartPage: Boolean): Boolean {
        return onStartPage && isDarkMode() && BrowserSettings.darkHome.value
    }

    /** The bottom bar's colour: the theme colour while the bars take it ([BrowserSettings.headMode] 2), else 0. */
    @JvmStatic
    fun bottomBarColor(): Int {
        if (BrowserSettings.headMode() != 2) return 0
        if (PrefWeb.headColor == 0) resetTextSizePref()
        return PrefWeb.headColor
    }

    /** The bottom bar's lighter tint (address pill, presses) to go with [bottomBarColor]. */
    @JvmStatic
    fun bottomBarLight(): Int {
        if (BrowserSettings.headMode() != 2) return 0
        if (PrefWeb.iconColor == 0) resetTextSizePref()
        return PrefWeb.iconColor
    }

    /**
     * The icon and text kind for a bar colour: 0 (dark icons) for the light bar and for light custom colours, which
     * would otherwise get white icons; else the colour unchanged (1 = dark bar, other = white icons).
     */
    @JvmStatic
    fun barInk(colour: Int): Int = ch.opumlabs.opumbrowser.ui.theme.AppColor.barInk(colour)

    @JvmStatic
    fun barTint(tintColor: Int, onStartPage: Boolean): Int {
        if (isDarkWebPage(onStartPage)) {
            return 1
        }
        if (BrowserSettings.headMode() == 0 || tintColor == 0 || tintColor == 1) {
            return if (AppState.darkUi) 1 else 0
        }
        return tintColor
    }

    @JvmStatic
    fun isDarkBars(onStartPage: Boolean): Boolean {
        return onStartPage && isDarkMode()
    }
}
