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

    /** Brings session [id] (null = the start screen) to the front as the user's own move: Back can return from it. */
    fun show(id: Long?) {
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
        list.update { it - c }
        pictures.remove(c.id)
        if (front.value == c.id) front.value = list.value.getOrNull((i - 1).coerceAtLeast(0))?.id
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
        list.update { it - c }
        pictures.remove(c.id)
        if (wasFront) front.value = SshHistory.sessionOf(history.back(SshHistory.placeOf(c.id)) ?: SshHistory.START)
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

    /** Closes every session but [keep]. */
    fun closeOthers(context: Context, keep: SshConnection) {
        list.value.filter { it !== keep }.forEach { it.disconnect(); pictures.remove(it.id) }
        list.value = listOf(keep)
        front.value = keep.id
        historyTick.value++
        SshService.update(context)
    }

    fun closeAll(context: Context) {
        list.value.forEach { it.disconnect() }
        pictures.clear()
        startPicture.value = null
        list.value = emptyList()
        front.value = null
        history.clear()
        historyTick.value++
        SshService.update(context)
    }

    /** An action for the browser to run when it is back in front (e.g. 74, Workspaces, from SSH mode); 0 = none. */
    @Volatile private var webAction = 0

    fun leaveWebAction(action: Int) { webAction = action }

    fun takeWebAction(): Int = webAction.also { webAction = 0 }

    /** Sessions still connected or connecting (for counts and the notification). */
    fun liveCount(): Int = list.value.count { it.state.value != SshConnection.State.CLOSED }

    internal fun addPrompt(p: SshPrompt) = prompts.update { it + p }
    internal fun removePrompt(p: SshPrompt) = prompts.update { it - p }

    internal fun changed() { tick.value++ }
}
