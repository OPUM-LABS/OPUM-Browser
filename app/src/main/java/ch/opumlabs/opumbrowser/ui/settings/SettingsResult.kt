package ch.opumlabs.opumbrowser.ui.settings

import android.content.Intent
import ch.opumlabs.opumbrowser.main.Extras

/** What a settings screen hands back to the browser ([Extras.KIND]), telling it what to reload. */
object SettingsResult {
    /** The result a settings screen handed back in [data], or 0 when none. */
    fun of(data: Intent?): Int = data?.getIntExtra(Extras.KIND, 0) ?: 0

    /** Site data was cleared. */
    const val CLEAR_DATA = 40
    /** Reading aloud was switched. */
    const val READ_ALOUD = 60
    /** The web filter changed (opened from the browser's filter dialog). */
    const val WEB_FILTER = 62
}
