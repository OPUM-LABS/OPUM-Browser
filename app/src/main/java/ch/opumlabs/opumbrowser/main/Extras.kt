package ch.opumlabs.opumbrowser.main

/**
 * Intent extras whose key is shared by several meanings. They all travel under the key `EXTRA_TYPE` (kept, so intents
 * already handed out to widgets, notifications and the system still work); the names say what it holds at each place.
 */
object Extras {
    /** An int telling the screen what to show or do: a list kind, a book kind, a lock purpose, a start-page choice or a settings result. */
    const val KIND = "EXTRA_TYPE"

    /** A file's MIME type (text). */
    const val MIME = "EXTRA_TYPE"

    /** The widget row is a folder (boolean). */
    const val IS_FOLDER = "EXTRA_TYPE"
}
