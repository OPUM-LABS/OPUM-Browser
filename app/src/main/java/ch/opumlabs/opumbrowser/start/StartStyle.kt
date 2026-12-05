package ch.opumlabs.opumbrowser.start

import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.ui.state.AppState

/**
 * The start page's colours, worked out once per draw from the theme and the background picture (as the old adapter
 * did per row): [picture] is a background picture behind the page, [dark] the page draws in its dark colours.
 */
data class StartStyle(
    val picture: Boolean,
    val dark: Boolean,
    /** The app's own dark theme (not the start page's dark-on-a-picture choice). */
    val darkUi: Boolean,
    /** The glass look: frosted cards behind the favourites on a picture (solid cards without it). */
    val glass: Boolean,
) {
    /** The page's own colour behind everything (0 = the picture shows). */
    val background: Int
        get() = when {
            picture -> 0
            darkUi -> 0xFF000000.toInt()
            else -> 0xFFFFFFFF.toInt()
        }

    /** The colour of a favourite's disc and the folder mosaic's ground. */
    val tileBack: Int
        get() = when {
            picture -> if (dark) 0xFF000000.toInt() else -1
            darkUi -> 0xFF212121.toInt()
            else -> MainConst.HOME_BG_LIGHT
        }

    /** A favourite's name. */
    val labelColor: Int
        get() = when {
            !picture -> if (darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt()
            dark -> -1
            else -> 0xFF000000.toInt()
        }

    /** The selection checks are drawn for a dark page. */
    val darkCheck: Boolean get() = if (!picture) darkUi else dark

    /** Icons drawn for a dark page (the "add" plus, letters). */
    val darkIcons: Boolean get() = ColorUtil.isDarkPage(true)

    companion object {
        /** The favourites alone on the app's own colours, no picture (the editor opened from the search panel). */
        fun plain(darkUi: Boolean = AppState.darkUi, glass: Boolean = Glass.on()): StartStyle {
            return StartStyle(picture = false, dark = darkUi, darkUi = darkUi, glass = glass)
        }

        /**
         * The style now; a screen passes the theme ([darkUi]), [darkHome] and whether a [picture] is set as watched
         * state so a switch redraws it.
         */
        fun now(
            darkUi: Boolean = AppState.darkUi,
            darkHome: Boolean = BrowserSettings.darkHome.value,
            picture: Boolean = ColorUtil.isDarkBars(true),
            glass: Boolean = Glass.on(),
        ): StartStyle {
            return StartStyle(
                picture = picture,
                dark = if (!picture) darkUi else (darkUi || darkHome),
                darkUi = darkUi,
                glass = glass,
            )
        }
    }
}
