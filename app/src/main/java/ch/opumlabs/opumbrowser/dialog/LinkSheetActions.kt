package ch.opumlabs.opumbrowser.dialog

import android.os.Handler
import ch.opumlabs.opumbrowser.dialog.DialogPreview.PreviewListener
import ch.opumlabs.opumbrowser.dialog.DialogVideoList.VideoListListener
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem

/**
 * The link-details sheet's actions in the video and font lists ([DialogVideoList], [DialogDownFont]): its Download
 * button opens the file with an app, Share plays it, both through the list's [VideoListListener], after the sheet is
 * closed. The same code in both lists until the 2026-12-10 clean-up.
 */
internal class LinkSheetActions(private val host: Host) : PreviewListener {
    /** The list the sheet belongs to. */
    interface Host {
        val videoListener: VideoListListener?
        /** One action at a time. */
        var actionBusy: Boolean
        /** The row the sheet shows. */
        val linkItem: DownListItem?
        val mainHandler: Handler?
        fun closeDownLink()
    }

    private var pendingUrl: String? = null
    private var pendingItem: DownListItem? = null

    /** Runs [action] with the link and the row taken when the button was pressed (once the sheet is gone). */
    private fun later(url: String?, action: (VideoListListener, String?, DownListItem) -> Unit) {
        if (host.videoListener == null || host.actionBusy) return
        host.actionBusy = true
        pendingUrl = url
        pendingItem = host.linkItem
        host.closeDownLink()
        val handler = host.mainHandler ?: return
        handler.post {
            val pending = pendingUrl
            val item = pendingItem
            pendingUrl = null
            pendingItem = null
            val listener = if (item != null) host.videoListener else null
            if (item != null && listener != null) action(listener, pending, item)
            host.actionBusy = false
        }
    }

    override fun copyUrl(url: String?) {
    }

    override fun openFile(url: String?, size: Long, isVideo: Boolean) {
        val item = host.linkItem ?: return
        item.fileSize = size
    }

    override fun download(url: String?, mimeType: String?) =
        later(url) { listener, pending, item -> listener.openWith(pending, item.title, FileNames.mimeForExt(item.fmt)) }

    override fun share(url: String?) = later(url) { listener, pending, item -> listener.play(pending, item.title) }

    override fun openWith(url: String?, mimeType: String?) {
    }
}
