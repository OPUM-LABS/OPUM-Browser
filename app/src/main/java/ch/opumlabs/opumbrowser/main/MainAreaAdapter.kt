package ch.opumlabs.opumbrowser.main

import android.view.View

/**
 * Holder for the types other code still uses. The rest of the class (a legacy View-based adapter / dialog) was unreachable
 * after the Compose port and was removed in T5 (2026-11-16).
 */
class MainAreaAdapter {
    class AreaItem {
        var level: Int = 0
        var section: Int = 0
        var corner: Int = 0
        var topPad: Int = 0
        var botPad: Int = 0
        var cmdId: Int = 0
        var key: String? = null
        var sel: String? = null
        var isChecked: Boolean = false
    }
}
