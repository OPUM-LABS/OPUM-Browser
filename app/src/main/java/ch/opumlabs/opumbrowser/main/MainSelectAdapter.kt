package ch.opumlabs.opumbrowser.main

import android.view.View

/**
 * Holder for the types other code still uses. The rest of the class (a legacy View-based adapter / dialog) was unreachable
 * after the Compose port and was removed in T5 (2026-11-16).
 */
class MainSelectAdapter {
    interface MainSelectListener {
        fun onPick(id: Int)
    }

    class MainSelectItem {
        constructor() : super()

        var id: Int = 0
        var iconRes: Int = 0
        var matchText: String? = null
        var lowerName: String? = null
        var isChecked: Boolean = false
        var isDisabled: Boolean = false

    }
}
