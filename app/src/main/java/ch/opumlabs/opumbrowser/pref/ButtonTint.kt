package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainConst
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
@android.annotation.SuppressLint("StaticFieldLeak") // only the application context is kept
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

    /**
     * Stored instead of a transparency: follow the theme's transparency slider (Settings › Appearance › Theme, the one of
     * the bars), 2026-12-08 (owner). Transparencies are 0–90 %, so -1 is free.
     */
    const val ALPHA_THEME = -1

    /**
     * How see-through (%) a button is for its stored [alpha]: itself, or for [ALPHA_THEME] the theme's slider (0–90)
     * mapped onto [base] (the button's old default, at the slider's 0) up to [base] + 45, so a button never gets
     * harder to see than it was and gets clearer with the bars.
     */
    @JvmStatic
    @JvmOverloads
    fun alphaOf(alpha: Int, base: Int = MainConst.BUTTON_ALPHA): Int =
        if (alpha >= 0) alpha else (base + EditorSettings.topAlpha.value.coerceIn(0, 90) / 2).coerceAtMost(90)

    /** The back to top button's transparency at the slider's 0 (its old default). */
    const val UP_BASE = 25

    /** [color] ([THEME] or a colour) with the transparency [alpha] (0–90 % or [ALPHA_THEME]), as the buttons are drawn. */
    @JvmStatic
    fun argb(color: Int, alpha: Int): Int = PrefEditor.withAlpha(of(color), alphaOf(alpha))

    /**
     * The outline of a floating button: the grey ring of a see-through ("clear") colour, else with Glass on its light
     * glass edge ([ch.opumlabs.opumbrowser.main.Glass.edgeFor] of the opaque colour), else none.
     */
    @JvmStatic
    fun ringFor(bg: Int, clear: Boolean): Int = when {
        clear -> 0xC0757575.toInt()
        ch.opumlabs.opumbrowser.main.Glass.on() -> ch.opumlabs.opumbrowser.main.Glass.edgeFor(bg or (0xFF shl 24))
        else -> 0
    }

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

    private fun themeAccent(context: Context?): Int = primary(context, false)

    /**
     * The theme's colour for things drawn in the app's own chrome (loading bars, the text cursor, snackbar and dialog
     * actions, the download button…): the primary of the light or [dark] scheme, so it reads on that background — a
     * pale theme colour gets its darker shade by day, every colour its light shade at night.
     */
    @JvmStatic
    fun accentFor(dark: Boolean): Int = primary(app, dark)

    /** Text and icons on [accentFor]: white or black, whichever reads better. */
    @JvmStatic
    fun onAccentFor(dark: Boolean): Int {
        val bg = accentFor(dark)
        return if (AppColor.contrast(-1, bg) >= AppColor.contrast(0xFF000000.toInt(), bg)) -1 else 0xFF000000.toInt()
    }

    /**
     * A soft tone of the theme's colour (HCT tone 72, chroma up to 48) for the light theme's scroll handles, where the
     * old fixed lavender was: visible on a page without shouting.
     */
    @JvmStatic
    fun soft(): Int {
        val hct = com.google.android.material.color.utilities.Hct.fromInt(primary(app, false))
        return com.google.android.material.color.utilities.Hct.from(hct.hue, minOf(hct.chroma, 48.0), 72.0).toInt()
    }

    private fun primary(context: Context?, dark: Boolean): Int {
        val choice = AppColor.choiceFor(BrowserSettings.colorTheme.value, BrowserSettings.themeColor.value, BrowserSettings.systemColors())
        if (choice == null && context != null) {
            // Android's own scheme from the wallpaper: its primary
            try { return context.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600) } catch (_: Exception) {}
        }
        val roles = AppColor.roles(choice?.seed ?: AppColor.NEUTRAL_SEED, dark, choice?.style ?: AppColor.Style.NEUTRAL)
        return roles[AppColor.Role.PRIMARY]
    }

    /** The tab bar's "Tab color" while none is picked (Settings › Tabs › Tab bar): the theme's colour (2026-12-08). */
    const val TAB_THEME = -1

    /**
     * The current tab's colour in the tab bar for the picked [style] (an index of [MainConst.tabColors]) or [TAB_THEME]:
     * the filled tab ([fill], white text on it) or its outline, on a [darkBar] or a light one.
     */
    @JvmStatic
    fun tabAccent(style: Int, fill: Boolean, darkBar: Boolean): Int = when {
        style in ch.opumlabs.opumbrowser.main.MainConst.tabColors.indices ->
            if (fill) ch.opumlabs.opumbrowser.main.MainConst.tabColorsFill[style] else ch.opumlabs.opumbrowser.main.MainConst.tabColors[style]
        fill -> accentFor(false)
        else -> accentFor(darkBar)
    }

    /**
     * The text cursor and the selection of a typing field on a bar (2026-12-08; was a fixed light blue): the theme's
     * colour on a light ([bar] 0) or dark (1) bar; on a coloured bar, which may be the theme's colour itself, the
     * field's [text] colour.
     */
    @JvmStatic
    fun tintCursor(edit: android.widget.TextView, bar: Int, text: Int) {
        val colour = when (bar) { 0 -> accentFor(false); 1 -> accentFor(true); else -> text } or 0xFF000000.toInt()
        val cursor = android.graphics.drawable.GradientDrawable()
        cursor.setColor(colour)
        cursor.setSize(Math.round(2 * edit.resources.displayMetrics.density), -1)
        edit.setTextCursorDrawable(cursor)
        edit.highlightColor = (colour and 0x00FFFFFF) or 0x66000000
    }

    /** Remembers the app's context for the wallpaper colours (for code that runs before [refresh]). */
    @JvmStatic
    fun attach(context: Context?) {
        if (context != null && app == null) app = context.applicationContext
    }
}
