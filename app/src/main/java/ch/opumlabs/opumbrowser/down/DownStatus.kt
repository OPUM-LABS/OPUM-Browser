package ch.opumlabs.opumbrowser.down

/** A download's state, as kept on the row and in the downloads database (`_status`); the numbers never change. */
object DownStatus {
    const val RUNNING = 1
    const val PAUSED = 2
    const val DONE = 3
    const val FAILED = 4
    /** The address (or the parts list of a split video) could not be used. */
    const val INVALID = 5
    /** Stopped for good: deleted, restarted or taken off the queue. */
    const val CANCELLED = 6
    /** Waiting in line to join its parts into one file. */
    const val JOINING = 7
}
