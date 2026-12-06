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
    val front = MutableStateFlow<Long?>(null)
    val prompts = MutableStateFlow<List<SshPrompt>>(emptyList())

    /** Changes whenever a session connects, closes or gets a new title (for the tab row and counts). */
    val tick = MutableStateFlow(0)

    fun open(context: Context, host: SshHost): SshConnection {
        val c = SshConnection(context.applicationContext, host)
        list.update { it + c }
        front.value = c.id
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
        if (front.value == c.id) front.value = list.value.getOrNull((i - 1).coerceAtLeast(0))?.id
        SshService.update(context)
    }

    fun closeAll(context: Context) {
        list.value.forEach { it.disconnect() }
        list.value = emptyList()
        front.value = null
        SshService.update(context)
    }

    /** Sessions still connected or connecting (for counts and the notification). */
    fun liveCount(): Int = list.value.count { it.state.value != SshConnection.State.CLOSED }

    internal fun addPrompt(p: SshPrompt) = prompts.update { it + p }
    internal fun removePrompt(p: SshPrompt) = prompts.update { it - p }

    internal fun changed() { tick.value++ }
}
