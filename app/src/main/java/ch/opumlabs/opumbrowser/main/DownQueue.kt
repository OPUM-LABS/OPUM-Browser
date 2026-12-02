package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem

/**
 * The download service's item lists, each behind its own lock (the service and its notification, merge and network
 * threads all touch them):
 * - [items]: every queued download (running, paused, reserved);
 * - running / waiting: items with a progress notification shown / whose notification is to be dropped;
 * - progress: items whose notification needs a refresh;
 * - join: finished downloads waiting for their parts to be joined (status 7), one at a time.
 * The merge state has its own lock in the service (mergeLock).
 */
internal class DownQueue {
    private val itemLock = Any()
    private val runningLock = Any()
    private val progressLock = Any()
    private val joinLock = Any()

    private var items: ArrayList<DownItem>? = null
    private var running: ArrayList<DownItem>? = null
    private var waiting: ArrayList<DownItem>? = null
    private val progress = ArrayList<DownItem>()
    private val join = ArrayList<DownItem>()

    // ---- all items

    /** True while any download is queued. */
    val hasItems: Boolean get() = synchronized(itemLock) { !items.isNullOrEmpty() }

    /** A copy of the queued items. */
    fun snapshot(): List<DownItem> = synchronized(itemLock) { items?.toList().orEmpty() }

    /** Adds [item] unless one with its id is queued; false when it was already there. */
    fun add(item: DownItem): Boolean = synchronized(itemLock) {
        val list = items ?: ArrayList<DownItem>().also { items = it }
        if (list.any { it.id == item.id }) false else list.add(item)
    }

    /** The queued item with [id], or null. */
    fun find(id: Long): DownItem? = synchronized(itemLock) { items?.firstOrNull { it.id == id } }

    /** Takes [item] (by id) out of the queue; true when the queue is now empty. */
    fun remove(item: DownItem): Boolean = synchronized(itemLock) {
        val list = items ?: return true
        list.removeAll { it.id == item.id }
        if (list.isEmpty()) {
            items = null
        }
        items == null
    }

    /** Empties the queue and hands back what was in it. */
    fun takeAll(): List<DownItem> = synchronized(itemLock) { items.orEmpty().also { items = null } }

    /**
     * Runs [block] with the queued items (a copy) while no other thread can change the queue; the queue's own
     * functions may be called inside.
     */
    fun <T> locked(block: (List<DownItem>) -> T): T = synchronized(itemLock) { block(items?.toList().orEmpty()) }

    fun clear() {
        synchronized(itemLock) { items = null }
    }

    // ---- notifications

    /** [item] shows a progress notification. */
    fun addRunning(item: DownItem) {
        synchronized(runningLock) {
            val list = running ?: ArrayList<DownItem>().also { running = it }
            if (item !in list) {
                list.add(item)
            }
        }
    }

    /** [item] stops running: its notification goes on the waiting list. */
    fun toWaiting(item: DownItem) {
        synchronized(runningLock) {
            running?.remove(item)
            val list = waiting ?: ArrayList<DownItem>().also { waiting = it }
            if (item !in list) {
                list.add(item)
            }
        }
    }

    fun takeRunning(): List<DownItem> = synchronized(runningLock) { running.orEmpty().also { running = null } }

    fun takeWaiting(): List<DownItem> = synchronized(runningLock) { waiting.orEmpty().also { waiting = null } }

    /** Marks [item] for a notification refresh; false when it already was. */
    fun markProgress(item: DownItem): Boolean = synchronized(progressLock) {
        if (item in progress) false else progress.add(item)
    }

    fun hasProgress(): Boolean = synchronized(progressLock) { progress.isNotEmpty() }

    fun nextProgress(): DownItem? = synchronized(progressLock) { progress.removeFirstOrNull() }

    // ---- joining parts

    /**
     * Queues [item] for joining when [take] accepts it ([take] runs under the join lock, so a status check and change
     * there happen once). True when [item] is first in line: nothing else is being joined, the caller starts it.
     */
    fun addJoin(item: DownItem, take: (DownItem) -> Boolean): Boolean = synchronized(joinLock) {
        if (item in join || !take(item)) {
            return false
        }
        join.add(item)
        join.size == 1
    }

    /** The item being joined (first in line), or null. */
    fun nextJoin(): DownItem? = synchronized(joinLock) { join.firstOrNull() }

    /** [item] is joined (or dropped): off the list; true when more are waiting. */
    fun joinDone(item: DownItem): Boolean = synchronized(joinLock) {
        join.remove(item)
        join.isNotEmpty()
    }
}
