package ch.opumlabs.opumbrowser.ssh

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The open SSH sessions of the app (2026-12-06), kept while the SSH screen is closed; [front] is the one shown when the
 * screen opens again. Lives as long as the process (the SSH notification service keeps it alive in the background).
 */
object SshSessions {
    val list = MutableStateFlow<List<SshConnection>>(emptyList())
    /** The session shown; null = the start screen (SSH mode's "new tab"). */
    val front = MutableStateFlow<Long?>(null)

    /** Back and Forward through the places visited (sessions and the start screen). */
    val history = SshHistory { id -> list.value.any { it.id == id } }

    /** Changes when Back or Forward may have become possible or not (for dimming their buttons). */
    val historyTick = MutableStateFlow(0)

    /**
     * Two sessions shown at once as one tab (2026-12-08, split screen as in the browser): [first] at the start (left, or
     * on top), [second] after it, [ratio] the first one's share; [focused] the half that has the keys and the bars.
     */
    data class Split(val first: Long, val second: Long, val ratio: Float = 0.5f, val focused: Long = first) {
        fun has(id: Long?): Boolean = id == first || id == second
        fun other(id: Long): Long = if (id == first) second else first
    }

    /** The splits; a session is in one at most. */
    val splits = MutableStateFlow<List<Split>>(emptyList())

    fun splitOf(id: Long?): Split? = if (id == null) null else splits.value.firstOrNull { it.has(id) }

    /**
     * The tabs of the tab bar and the overview: the sessions in order, a split as one (the half further down the list is
     * left out, the tab stands where the split's earlier half is).
     */
    fun tabs(all: List<SshConnection>, pairs: List<Split>): List<SshConnection> {
        if (pairs.isEmpty()) return all
        val hidden = HashSet<Long>()
        for (p in pairs) {
            val a = all.indexOfFirst { it.id == p.first }
            val b = all.indexOfFirst { it.id == p.second }
            if (a < 0 || b < 0) continue
            hidden.add(if (a < b) p.second else p.first)
        }
        return all.filter { it.id !in hidden }
    }

    /**
     * Shows [first] and [second] side by side as one tab: [second] moves right after [first] in the list, both leave any
     * split they were in; [focusSecond] gives the keys to [second].
     */
    fun split(first: Long, second: Long, focusSecond: Boolean = false) {
        if (first == second || get(first) == null || get(second) == null) return
        halfPictures.remove(first)
        halfPictures.remove(second)
        splits.update { all -> all.filter { !it.has(first) && !it.has(second) } + Split(first, second, focused = if (focusSecond) second else first) }
        val now = list.value.toMutableList()
        val b = now.indexOfFirst { it.id == second }
        val moved = now.removeAt(b)
        now.add(now.indexOfFirst { it.id == first } + 1, moved)
        list.value = now
        show(if (focusSecond) second else first)
        changed()
    }

    /** Each half's own picture, taken with the split's: its card's once the split is taken apart. */
    val halfPictures = HashMap<Long, android.graphics.Bitmap>()

    /** The split's picture is on one half's card: both halves get their own instead. */
    private fun ownPictures(s: Split) {
        for (half in listOf(s.first, s.second)) halfPictures.remove(half)?.let { pictures[half] = it }
    }

    /** The split of [id] becomes two tabs again (nothing is closed). */
    fun unsplit(id: Long) {
        splitOf(id)?.let { ownPictures(it) }
        splits.update { all -> all.filter { !it.has(id) } }
        changed()
    }

    /**
     * The divider dragged to an edge: [id] (the half pushed off) becomes a tab of its own right after the other half,
     * which keeps the screen and the keys.
     */
    fun moveOut(id: Long) {
        val s = splitOf(id) ?: return
        val stay = s.other(id)
        ownPictures(s)
        splits.update { all -> all - s }
        val now = list.value.toMutableList()
        val i = now.indexOfFirst { it.id == id }
        if (i >= 0) {
            val moved = now.removeAt(i)
            now.add(now.indexOfFirst { it.id == stay } + 1, moved)
            list.value = now
        }
        if (front.value == id) front.value = stay
        historyTick.value++
        changed()
    }

    /** Changes the split of [id] by [change] (the divider's share, the sides swapped). */
    fun changeSplit(id: Long, change: (Split) -> Split) {
        splits.update { all -> all.map { if (it.has(id)) change(it) else it } }
    }

    /** Gives the keys and the bars to the half [id] of its split (a tap on it); no step for Back. */
    fun focus(id: Long) {
        val s = splitOf(id) ?: return
        if (front.value == id) return
        changeSplit(id) { it.copy(focused = id) }
        front.value = id
        historyTick.value++
    }

    /** A session leaving: its split is undone; the other half if [c] was in front, else null. */
    private fun leaveSplit(c: SshConnection): Long? {
        val s = splitOf(c.id) ?: return null
        splits.update { all -> all - s }
        return s.other(c.id)
    }

    /** Brings session [id] (null = the start screen) to the front as the user's own move: Back can return from it. */
    fun show(id: Long?) {
        // a split opens with the half that had the keys last
        val target = splitOf(id)?.focused ?: id
        if (target != id) return show(target)
        val from = front.value
        if (from == id) return
        history.moved(SshHistory.placeOf(from), SshHistory.placeOf(id))
        front.value = id
        historyTick.value++
    }

    /** Back: the place before this one, true if there was one. The session left keeps running. */
    fun back(): Boolean {
        val to = history.back(SshHistory.placeOf(front.value)) ?: return false
        front.value = SshHistory.sessionOf(to)
        historyTick.value++
        return true
    }

    /** Forward: where Back came from, true if there was one. */
    fun forward(): Boolean {
        val to = history.forward(SshHistory.placeOf(front.value)) ?: return false
        front.value = SshHistory.sessionOf(to)
        historyTick.value++
        return true
    }

    fun canBack(): Boolean = history.canBack(SshHistory.placeOf(front.value))
    fun canForward(): Boolean = history.canForward(SshHistory.placeOf(front.value))

    /** A picture of each session's screen, taken when it is left (the cards of the session overview). */
    val pictures = androidx.compose.runtime.mutableStateMapOf<Long, android.graphics.Bitmap>()

    /** A picture of the start screen, taken when the overview opens over it (its card in the overview). */
    val startPicture = androidx.compose.runtime.mutableStateOf<android.graphics.Bitmap?>(null)
    val prompts = MutableStateFlow<List<SshPrompt>>(emptyList())

    /** Changes whenever a session connects, closes or gets a new title (for the tab row and counts). */
    val tick = MutableStateFlow(0)

    fun open(context: Context, host: SshHost): SshConnection {
        val c = SshConnection(context.applicationContext, host)
        list.update { it + c }
        show(c.id)
        c.connect()
        if (host.id != 0L) Thread { try { DbSsh.touchHost(context, host.id) } catch (_: Exception) {} }.start()
        SshService.update(context)
        return c
    }

    fun get(id: Long?): SshConnection? = list.value.firstOrNull { it.id == id }

    /** Closes and removes [c]; the session to its left (or right) comes to the front. */
    fun close(context: Context, c: SshConnection) {
        c.disconnect()
        val old = list.value
        val i = old.indexOf(c)
        val partner = leaveSplit(c)
        list.update { it - c }
        pictures.remove(c.id)
        halfPictures.remove(c.id)
        // a split's half closing: the other half stays in front
        if (front.value == c.id) front.value = partner ?: list.value.getOrNull((i - 1).coerceAtLeast(0))?.id
        historyTick.value++
        SshService.update(context)
    }

    /**
     * The shell of [c] ended by itself (`exit`, Ctrl+D): the session goes as a closed tab would, and the screen goes back
     * to where the user was before it (the start screen, or the session before), as the browser does when a tab closes.
     * A connection that broke stays as a closed tab with Reconnect instead. Called on the main thread.
     */
    fun exited(context: Context, c: SshConnection) {
        if (c !in list.value) return
        val wasFront = front.value == c.id
        val partner = leaveSplit(c)
        list.update { it - c }
        pictures.remove(c.id)
        halfPictures.remove(c.id)
        if (wasFront) front.value = partner ?: SshHistory.sessionOf(history.back(SshHistory.placeOf(c.id)) ?: SshHistory.START)
        historyTick.value++
        SshService.update(context)
    }

    /** Moves the session at [from] to [to] (dragging a tab). */
    fun move(from: Int, to: Int): Boolean {
        val now = list.value
        if (from !in now.indices || to !in now.indices || from == to) return false
        list.value = now.toMutableList().apply { add(to, removeAt(from)) }
        return true
    }

    /** Closes every session but [keep] (and the other half of its split). */
    fun closeOthers(context: Context, keep: SshConnection) {
        val pair = splitOf(keep.id)
        val stay = list.value.filter { it === keep || pair?.has(it.id) == true }
        list.value.filter { it !in stay }.forEach { it.disconnect(); pictures.remove(it.id); halfPictures.remove(it.id) }
        list.value = stay
        splits.value = listOfNotNull(pair)
        if (front.value !in stay.map { it.id }) front.value = keep.id
        historyTick.value++
        SshService.update(context)
    }

    fun closeAll(context: Context) {
        list.value.forEach { it.disconnect() }
        pictures.clear()
        halfPictures.clear()
        startPicture.value = null
        list.value = emptyList()
        splits.value = emptyList()
        front.value = null
        history.clear()
        historyTick.value++
        SshService.update(context)
    }

    /** An action for the browser to run when it is back in front (e.g. 74, Workspaces, from SSH mode); 0 = none. */
    @Volatile private var webAction = 0

    fun leaveWebAction(action: Int) { webAction = action }

    fun takeWebAction(): Int = webAction.also { webAction = 0 }

    /** A workspace picked in SSH mode's Workspaces sheet, for the browser to open when it is back in front; -1 = none. */
    @Volatile private var webSpace = -1

    fun leaveWebSpace(number: Int) { webSpace = number }

    fun takeWebSpace(): Int = webSpace.also { webSpace = -1 }

    /** Sessions still connected or connecting (for counts and the notification). */
    fun liveCount(): Int = list.value.count { it.state.value != SshConnection.State.CLOSED }

    internal fun addPrompt(p: SshPrompt) = prompts.update { it + p }
    internal fun removePrompt(p: SshPrompt) = prompts.update { it - p }

    internal fun changed() { tick.value++ }
}
