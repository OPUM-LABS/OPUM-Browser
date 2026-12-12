package ch.opumlabs.opumbrowser.dialog

import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownSize
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.TextFormat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The sizes a download window shows by itself: one per quality in its list, and the one under the file name. Streams
 * are estimated ([MainDownSize]), so their size is only shown, never handed to the download. Main thread only.
 */
internal class DownSizes(private val dialog: DialogDownUrl) {
    /** By address; 0 = the server did not say. */
    private val found = HashMap<String, Long>()
    private val waiting = HashMap<String, MainDownSize>()
    private val workers = Dispatchers.IO.limitedParallelism(3)

    /** "≈ 433.9 MB" for a stream, "12.0 MB" for a file; null while unknown. */
    fun text(address: String?): String? {
        val size = found[address ?: return null] ?: return null
        if (size <= 0) return null
        return (if (MainDownSvc.urlType(address) in FILES) "" else "≈ ") + TextFormat.sizeTextShort(size)
    }

    /** Starts looking; true while the answer is still to come. */
    fun lookUp(address: String?): Boolean {
        if (address.isNullOrEmpty() || address in found || dialog.dismissed) return false
        if (address in waiting) return true
        val type = MainDownSvc.urlType(address)
        if (type !in KINDS || (type == 0 && !URLUtil.isNetworkUrl(address))) return false
        val context = dialog.context.applicationContext
        val referer = dialog.referer
        val task = MainDownSize()
        waiting[address] = task
        dialog.sizeScope.launch(workers) {
            // streams answer later, from another thread
            val answer = CompletableDeferred<Long>()
            if (dialog.dismissed) return@launch
            task.start(context, address, referer, object : DialogDownSize.DownSizeListener {
                override fun onSize(size: Long) { answer.complete(size) }
            })
            val size = withTimeoutOrNull(WAIT_MS) { answer.await() } ?: 0L
            withContext(Dispatchers.Main) { arrived(address, size) }
        }
        return true
    }

    private fun arrived(address: String, size: Long) {
        waiting.remove(address)
        found[address] = size
        if (dialog.dismissed) return
        for (row in dialog.downItems) if (addressOf(row) == address) show(row, address)
        if (dialog.downUrl == address) dialog.updateSize()
    }

    /** The list is shown: "480p" instead of "854x480", and the size of each entry. */
    fun fillRows() {
        for (row in dialog.downItems.take(MAX_ROWS)) {
            shortName(row.title)?.let { row.label = it }
            val address = addressOf(row) ?: continue
            if (row.fileSize > 0) row.detail = TextFormat.sizeTextShort(row.fileSize)
            else if (!lookUp(address)) show(row, address)
        }
    }

    private fun show(row: DownListItem, address: String) {
        text(address)?.let { row.detail = it }
    }

    private fun addressOf(row: DownListItem): String? {
        if (!row.url.isNullOrEmpty()) return row.url
        dialog.m3u8Items?.getOrNull(row.index)?.let { return dialog.streamAddress(it) }
        return dialog.faceItems?.getOrNull(row.index)?.url
    }

    fun stop() {
        waiting.values.forEach { it.stop() }
        waiting.clear()
    }

    companion object {
        private const val MAX_ROWS = 12
        private const val WAIT_MS = 30_000L
        /** One file, or a picture and a sound file: the server names the exact size. */
        private val FILES = setOf(0, 15)
        /** The kinds looked up unasked; the others need many requests (numbered pieces) or have no size. */
        private val KINDS = setOf(0, 1, 2, 4, 6, 8, 10, 15)
        private val RESOLUTION = Regex("(\\d{2,5})x(\\d{2,5})", RegexOption.IGNORE_CASE)

        /** "1080p" for "1920x1080" and the portrait "1080x1920"; null for other names. */
        fun shortName(title: String?): String? {
            val sides = RESOLUTION.matchEntire(title?.trim() ?: return null)?.groupValues ?: return null
            return "${minOf(sides[1].toInt(), sides[2].toInt())}p"
        }
    }
}
