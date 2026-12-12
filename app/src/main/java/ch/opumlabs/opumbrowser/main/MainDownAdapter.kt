package ch.opumlabs.opumbrowser.main

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Holder for the download-list row model ([DownListItem]) and its click callbacks ([MainDownListener]: a = row,
 * play, info). The RecyclerView adapter itself is gone: the lists draw their rows with
 * `ui.browser.DownRow` (DialogVideoList, and DialogDownUrl since 2026-11-17).
 */
class MainDownAdapter private constructor() {
    class DownListItem {
        constructor() : super()

        var index: Int = 0
        var url: String? = null
        var title: String? = null
        var fmt: String? = null
        var checkState: Int = 0
        var thumb: String? = null
        var isLive: Boolean = false
        var isHidden: Boolean = false
        var audioUrl: String? = null
        var quality: Int = 0
        var fileSize: Long = 0
        var group: Int = 0
        /** What the entry is ("All qualities, up to 1080p"), when the app could find out; else the [title] is shown. */
        var label: String? = null
        /** Second line: length, size, and the name when [label] took its place. */
        var detail by mutableStateOf<String?>(null)
        /** Only a part of another entry (one of its qualities, its files), or no video: folded away. */
        var part: Boolean = false

        constructor(index: Int, title: String?, fmt: String?) {
            this.index = index
            this.title = title
            this.fmt = fmt
        }
    }

    interface MainDownListener {
        fun onDownload(position: Int)

        fun onPlay(position: Int)

        fun onInfo(position: Int)
    }
}
