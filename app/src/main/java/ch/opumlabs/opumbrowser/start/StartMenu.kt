package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.content.Intent
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.DailyPicture
import ch.opumlabs.opumbrowser.view.PopMenuItem

/**
 * The start page's ⋮ menu (Start page settings, Background, Add, At the bottom) and its Background choice (Not used, Own
 * picture…, Picture of the day), shared by the browser's start page and the SSH start screen (2026-12-06), so both
 * look and work the same.
 */
object StartMenu {
    const val SETTINGS = 0
    const val BACKGROUND = 2
    const val ADD = 3
    const val AT_BOTTOM = 4

    const val BACK_OWN = 0
    const val BACK_NONE = 1
    const val BACK_DAILY = 2

    /** The menu's rows; [withAdd]: the Add row is shown (the browser: only while favourites are shown). */
    fun rows(dark: Boolean, withAdd: Boolean): ArrayList<PopMenuItem> {
        fun icon(item: PopMenuItem, black: Int, darkIcon: Int) = item.also { it.iconRes = if (dark) darkIcon else black }
        return arrayListOf<PopMenuItem>().apply {
            add(icon(PopMenuItem(SETTINGS, R.string.start_page), R.drawable.outline_settings_black_24, R.drawable.outline_settings_dark_24))
            add(icon(PopMenuItem(BACKGROUND, R.string.background), R.drawable.outline_wallpaper_black_24, R.drawable.outline_wallpaper_dark_24))
            if (withAdd) add(icon(PopMenuItem(ADD, R.string.add), R.drawable.outline_add_black_24, R.drawable.outline_add_dark_24))
            add(
                icon(
                    PopMenuItem(AT_BOTTOM, R.string.at_bottom, ZtwoSettings.quickDown.value).apply { isShown = true },
                    R.drawable.outline_vertical_align_bottom_black_24, R.drawable.outline_vertical_align_bottom_dark_24,
                )
            )
        }
    }

    /** The browser shows Add only while the favourites are shown. */
    fun browserAdd(): Boolean = ZtriSettings.quickUse.value

    /** The Background choice, as radio buttons: one of three. */
    fun backgroundRows(): ArrayList<PopMenuItem> {
        val daily = DailyPicture.enabled()
        val picture = ColorUtil.isDarkMode()
        return arrayListOf(
            PopMenuItem(BACK_NONE, R.string.not_used, !picture).apply { isRadio = true },
            PopMenuItem(BACK_OWN, R.string.own_picture, picture && !daily).apply { isRadio = true },
            PopMenuItem(BACK_DAILY, R.string.daily_picture, daily).apply { isRadio = true },
        )
    }

    /** "At the bottom" switched. */
    fun toggleAtBottom(context: Context?) {
        val down = !ZtwoSettings.quickDown.value
        ZtwoSettings.edit(context) { set(ZtwoSettings.quickDown, down) }
    }

    /** The screen that picks and crops an own picture; it answers with `EXTRA_PATH` (then [ownPictureSet]). */
    fun ownPictureIntent(context: Context): Intent = Intent(context, ch.opumlabs.opumbrowser.ui.viewer.BackgroundImageActivity::class.java)

    /** An own picture was set: it replaces the picture of the day and is used from now on. */
    fun ownPictureSet(context: Context?) {
        DailyPicture.setEnabled(context, false)
        if (!ColorUtil.isDarkMode()) PrefWeb.saveQuickBack(context, true)
    }

    /** "Not used": no picture behind the start page, the picture of the day ends too. */
    fun noPicture(context: Context?) {
        DailyPicture.setEnabled(context, false)
        if (ColorUtil.isDarkMode()) PrefWeb.saveQuickBack(context, false)
    }

    /** Blocking: deletes the picture's files and forgets them (after [noPicture]). */
    fun deletePictureFiles(context: Context?) {
        val secret = SyncSettings.secretMode.value
        for (path in listOf(FileNames.backupDirPath(context, secret, false), FileNames.backupDirPath(context, secret, true))) {
            if (path.isNullOrEmpty()) continue
            try {
                ch.opumlabs.opumbrowser.glide.ImageCache.remove(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, path))
            } catch (e: Exception) {
                AppLog.skipped("StartMenu.deletePictureFiles", e)
            }
            try {
                StreamUtil.deleteUri(context, path)
            } catch (e: Exception) {
                AppLog.skipped("StartMenu.deletePictureFiles", e)
            }
        }
    }

    /**
     * Blocking: Wikipedia's (or Bing's) picture of the day, fetched when due; true when the picture changed (it is then
     * used: the page's picture setting is switched on). [width] × [height]: the screen.
     */
    fun refreshDaily(context: Context, width: Int, height: Int): Boolean {
        if (!DailyPicture.due() || DailyPicture.busy) return false
        DailyPicture.busy = true
        val changed = try { DailyPicture.refresh(context, width, height) } finally { DailyPicture.busy = false }
        if (changed && !ColorUtil.isDarkMode()) PrefWeb.saveQuickBack(context, true)
        return changed
    }
}
