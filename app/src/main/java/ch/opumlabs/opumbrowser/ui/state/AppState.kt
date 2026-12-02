package ch.opumlabs.opumbrowser.ui.state

import java.util.Locale
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * App-wide run-time state. Each value reads and assigns like a plain field, and the
 * values a screen may want to follow (the themes) also come as [StateFlow]s. Nothing here is stored: the stored
 * theme choices are in `pref/store/BrowserSettings` (`themeUi`, `themeWeb`); these hold what is in effect now.
 */
object AppState {
    private val darkUiState = MutableStateFlow(false)
    private val darkWebState = MutableStateFlow(false)

    /** The theme's answer (theme choice or system night mode), set by [setThemeDark]. */
    @Volatile private var themeDark = false
    /** A full-screen overlay (video, capture editor) is open and keeps the app's screens dark, set by [setOverlayDark]. */
    @Volatile private var overlayDark = false

    /** The app's own screens are dark now: the theme says so, or a full-screen overlay is open. */
    @JvmStatic val darkUi: Boolean get() = darkUiState.value
    val darkUiFlow: StateFlow<Boolean> = darkUiState.asStateFlow()

    /** The theme's answer changed (theme setting, system night mode, configuration). */
    @JvmStatic
    fun setThemeDark(dark: Boolean) {
        themeDark = dark
        darkUiState.value = themeDark || overlayDark
    }

    /** A full-screen overlay opened ([on]) or closed. */
    @JvmStatic
    fun setOverlayDark(on: Boolean) {
        overlayDark = on
        darkUiState.value = themeDark || overlayDark
    }

    /** Old `AppState.darkWeb`: web pages are shown dark now. */
    @JvmStatic var darkWeb: Boolean
        get() = darkWebState.value
        set(value) { darkWebState.value = value }

    /** Old `AppState.settingsLoaded`: the settings have been loaded into `pref/store` in this process. */
    @Volatile @JvmStatic var settingsLoaded = false


    /** Old `AppState.startupPending`: set when the process starts; the browser's start-up work clears it after its one-time checks. */
    @Volatile @JvmStatic var startupPending = false

    /** Old `AppState.exiting`: the app is shutting its process down (guards a second `System.exit`). */
    @Volatile @JvmStatic var exiting = false

    /** Old `AppState.webViewHint`: hint about the system WebView version (see `DialogSetDark`). */
    @Volatile @JvmStatic var webViewHint: Int = 0

    /** Old `AppState.appLocale`: the app language chosen in the app (null = system). */
    @Volatile @JvmStatic var appLocale: Locale? = null

    /** Old `AppState.localeCache`: the locale last worked out by `MainApp.currentLocale()` (cache of [appLocale] / the system one). */
    @Volatile @JvmStatic var localeCache: Locale? = null
}
