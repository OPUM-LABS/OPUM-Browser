package ch.opumlabs.opumbrowser.lock

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import kotlinx.coroutines.delay

/**
 * Wrong unlock tries of the app lock (PIN, password, pattern; code review 2026-12-17), kept across restarts: after
 * [FREE_TRIES] wrong ones the next try waits, 30 s and doubling with each further wrong one, 15 min at most. A right
 * one clears it.
 */
internal object LockTries {
    private const val FILE = "lock_tries"
    private const val KEY_COUNT = "count"
    private const val KEY_UNTIL = "until"
    private const val FREE_TRIES = 5
    private const val FIRST_WAIT_MS = 30_000L
    private const val MAX_WAIT_MS = 15 * 60_000L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Milliseconds before the next try is taken, 0 when now (a clock set back never makes it longer than the most). */
    fun waitMs(context: Context): Long =
        (prefs(context).getLong(KEY_UNTIL, 0L) - System.currentTimeMillis()).coerceIn(0L, MAX_WAIT_MS)

    fun wrong(context: Context) {
        val prefs = prefs(context)
        val count = prefs.getInt(KEY_COUNT, 0) + 1
        // written at once: closing the app right after a wrong try must not forget it
        prefs.edit(commit = true) {
            putInt(KEY_COUNT, count)
            if (count >= FREE_TRIES) {
                val wait = (FIRST_WAIT_MS shl minOf(count - FREE_TRIES, 5)).coerceAtMost(MAX_WAIT_MS)
                putLong(KEY_UNTIL, System.currentTimeMillis() + wait)
            }
        }
    }

    fun right(context: Context) {
        prefs(context).edit { clear() }
    }
}

/** Seconds the lock screen still waits after wrong tries ([LockTries]), counting down; checked again when [key] changes. */
@Composable
internal fun lockWaitSeconds(key: Int): Int {
    val context = LocalContext.current
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(key) {
        while (true) {
            val ms = LockTries.waitMs(context)
            seconds = ((ms + 999) / 1000).toInt()
            if (ms <= 0) break
            delay(minOf(ms, 1000L))
        }
    }
    return seconds
}
