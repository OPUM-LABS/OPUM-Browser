package ch.opumlabs.opumbrowser.main

import android.util.Log

/** Errors that are caught and skipped on purpose, logged so they can still be found in logcat. */
object AppLog {
    private const val TAG = "OpumSkipped"

    /** [e] was caught in [where] and the work went on (or stopped) without it. */
    @JvmStatic
    fun skipped(where: String, e: Throwable) {
        Log.w(TAG, where, e)
    }
}
