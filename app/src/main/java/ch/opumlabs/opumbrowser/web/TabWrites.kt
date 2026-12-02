package ch.opumlabs.opumbrowser.web

import android.content.Context
import ch.opumlabs.opumbrowser.main.AppLog
import java.util.concurrent.Executors

/**
 * The tab rows (DbBookTab) are written here: on one thread, one write after another, in the order the tab list changed.
 * The tab list itself changes only on the main thread (2026-12-01; before, list changes and row writes ran on several
 * threads and shared a lock).
 */
internal object TabWrites {
    private val writer = Executors.newSingleThreadExecutor { work -> Thread(work, "tab-writes").apply { isDaemon = true } }

    /** Queues [write] after the writes queued before it; [tag] names it in the log when it fails. */
    fun run(context: Context?, tag: String, write: (Context) -> Unit) {
        val app = context?.applicationContext ?: return
        writer.execute {
            try {
                write(app)
            } catch (e: Exception) {
                AppLog.skipped(tag, e)
            }
        }
    }

    /** A copy of the fields `DbBookTab.insertTab` stores, taken now (the tab keeps changing on the main thread). */
    fun rowOf(tab: WebTabItem): WebTabItem {
        val row = WebTabItem()
        row.uid = tab.uid
        row.parentId = tab.parentId
        row.groupId = tab.groupId
        row.groupName = tab.groupName
        row.groupColor = tab.groupColor
        row.tabUrl = tab.tabUrl
        row.tabTitle = tab.tabTitle
        row.deskMode = tab.deskMode
        return row
    }
}
