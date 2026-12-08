package ch.opumlabs.opumbrowser.pref

import android.content.Context
import android.os.Build
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.ui.theme.AppColor

/**
 * The colour of the page's buttons (floating buttons, read aloud, text zoom, translate, passwords, news, video manager)
 * and of the tab overview's glow (2026-12-08, owner): until one is picked, each follows the app theme's colour
 * ([THEME] is stored, or nothing at all), so a theme change recolours them; a picked colour stays through theme changes,
 * and Reset goes back to the theme's colour.
 */
object ButtonTint {
    /** Stored instead of a colour: follow the theme. No palette colour is 0 (they are all opaque). */
    const val THEME = 0

    /** For the wallpaper's colours; kept from [refresh]. */
    @Volatile
    private var app: Context? = null

    /** The theme's colour now (worked out each time, the schemes are cached: a theme changed in Settings shows at once). */
    val accent: Int get() = themeAccent(app)

    /** [color] as drawn: the theme's colour for [THEME], else itself. */
    @JvmStatic
    fun of(color: Int): Int = if (color == THEME) accent else color

    /** [color] ([THEME] or a colour) with the transparency [alpha] (0–90 %), as the buttons are drawn. */
    @JvmStatic
    fun argb(color: Int, alpha: Int): Int = PrefEditor.withAlpha(of(color), alpha)

    /**
     * Works out the theme's colour — the theme's own colour, the wallpaper's (System colours, Android 12+) or the
     * neutral blue grey — as the light scheme's primary (so white icons read on it), and redraws every button colour
     * from it. At start and whenever the browser comes back (the theme may have changed in Settings).
     */
    @JvmStatic
    fun refresh(context: Context?) {
        if (context != null) app = context.applicationContext
        PrefEditor.iconArgb = argb(EditorSettings.iconColor.value, EditorSettings.iconAlpha.value)
        PrefEditor.color = argb(EditorSettings.ttsColor.value, EditorSettings.ttsAlpha.value)
        PrefEditor.zoomArgb = argb(EditorSettings.zoomColor.value, EditorSettings.zoomAlpha.value)
        PrefEditor.gridArgb = argb(EditorSettings.gridColor.value, EditorSettings.gridAlpha.value)
        PrefEditor.newsArgb = argb(EditorSettings.newsColor.value, EditorSettings.newsAlpha.value)
        PrefEditor.passArgb = argb(EditorSettings.passColor.value, EditorSettings.passAlpha.value)
        PrefEditor.trnsArgb = argb(EditorSettings.trnsColor.value, EditorSettings.trnsAlpha.value)
        PrefFloat.flt1Argb = argb(FloatSettings.flt1Color.value, FloatSettings.flt1Alpha.value)
        PrefFloat.flt2Argb = argb(FloatSettings.flt2Color.value, FloatSettings.flt2Alpha.value)
        PrefFloat.flt3Argb = argb(FloatSettings.flt3Color.value, FloatSettings.flt3Alpha.value)
    }

    private fun themeAccent(context: Context?): Int {
        val choice = AppColor.choiceFor(BrowserSettings.colorTheme.value, BrowserSettings.themeColor.value, BrowserSettings.systemColors())
        if (choice == null && context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android's own light scheme from the wallpaper: its primary
            try { return context.getColor(android.R.color.system_accent1_600) } catch (_: Exception) {}
        }
        val roles = AppColor.roles(choice?.seed ?: AppColor.NEUTRAL_SEED, false, choice?.style ?: AppColor.Style.NEUTRAL)
        return roles[AppColor.Role.PRIMARY]
    }
}
