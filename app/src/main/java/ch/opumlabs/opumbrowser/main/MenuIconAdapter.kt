package ch.opumlabs.opumbrowser.main

import android.view.View

/**
 * Holder for the types other code still uses. The rest of the class (a legacy View-based adapter / dialog) was unreachable
 * after the Compose port and was removed in T5 (2026-11-16).
 */
class MenuIconAdapter {
    class MainMenuItem {
        var id: Int = 0
    }
}
