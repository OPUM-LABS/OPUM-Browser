package ch.opumlabs.opumbrowser.pref

import android.content.Context
import android.content.Intent
import ch.opumlabs.opumbrowser.main.AppActions
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.quick.DailyPicture

/**
 * Features that need more than their setting written when they are turned on or off. Their settings page and their card
 * on the Discover page both come here, so the two always do the same (2026-12-12).
 */
object FeatureSwitch {
    /** Puts the tab bar at [place] (`BrowserSettings.tabBar`, 0 = not shown) and remembers it for [tabBar]. */
    fun setTabBarPlace(context: Context, place: Int) {
        // hidden: where it was until now
        val shown = if (place != 0) place else BrowserSettings.tabBar.value
        BrowserSettings.edit(context) {
            set(BrowserSettings.tabBar, place)
            if (shown != 0) set(BrowserSettings.tabBarLast, shown)
        }
    }

    /** Shows the tab bar where it was last, the first time next to the bar with the address; or hides it. */
    fun tabBar(context: Context, on: Boolean) {
        val place = when {
            !on -> 0
            BrowserSettings.tabBarLast.value != 0 -> BrowserSettings.tabBarLast.value
            else -> firstTabBarPlace(MainSettings.topItems.value.isNullOrEmpty(), PdfSettings.topToBottom.value)
        }
        setTabBarPlace(context, place)
    }

    /** Below the top bar, or above the bottom bar when there is none at the top. */
    fun firstTabBarPlace(noTopBar: Boolean, topBarMovedDown: Boolean): Int = if (noTopBar || topBarMovedDown) 3 else 2

    /** Off also stops what plays in the background and forgets it. */
    fun backPlay(context: Context, on: Boolean) {
        ZoneSettings.edit(context) { set(ZoneSettings.backPlay, on) }
        if (!on) {
            WebData.clearHistoryData(context)
            context.sendBroadcast(Intent(AppActions.BACK_STOP).setPackage(context.packageName))
        }
    }

    /** Off takes the picture away too, or brings back the own one it replaced (redrawn when the browser comes back). */
    fun dailyPicture(context: Context, on: Boolean) {
        DailyPicture.setEnabled(context, on)
        if (!on) DailyPicture.clear(context.applicationContext)
    }
}
