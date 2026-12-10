package ch.opumlabs.opumbrowser.main

/**
 * Holder for the listener type other code still uses. The rest of the class (a legacy View-based adapter / dialog) was unreachable
 * after the Compose port and was removed in T5 (2026-11-16).
 */
class MainSelectAdapter {
    interface MainSelectListener {
        fun onPick(id: Int)
    }
}
