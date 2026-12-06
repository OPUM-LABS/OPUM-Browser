package ch.opumlabs.opumbrowser.ssh

import java.util.concurrent.CountDownLatch

/**
 * A question the connection thread asks the user and waits for ([await]); the SSH screen shows the first open one of
 * [SshSessions.prompts] and calls [answer]. Null answers "cancel".
 */
sealed class SshPrompt(val connection: SshConnection) {
    private val latch = CountDownLatch(1)
    @Volatile private var result: String? = null

    fun answer(value: String?) {
        result = value
        latch.countDown()
        SshSessions.removePrompt(this)
    }

    /** Waits for [answer] (the connection thread); null when cancelled or the connection is closed meanwhile. */
    fun await(): String? {
        SshSessions.addPrompt(this)
        latch.await()
        return result
    }

    /** First connection to this server: is [fingerprint] the server's key? Answer [YES] to trust it. */
    class NewHostKey(connection: SshConnection, val type: String, val fingerprint: String) : SshPrompt(connection)

    /** The server's key is not the one trusted before. Answer [YES] only after the user confirmed twice. */
    class ChangedHostKey(connection: SshConnection, val type: String, val oldFingerprint: String, val fingerprint: String) :
        SshPrompt(connection)

    /** The password (or a keyboard-interactive answer: [message], [echo]); [wrong] after a refused try. */
    class Password(connection: SshConnection, val message: String?, val echo: Boolean, val wrong: Boolean) : SshPrompt(connection)

    /** The passphrase of key [keyName]; [wrong] after a refused try. */
    class Passphrase(connection: SshConnection, val keyName: String, val wrong: Boolean) : SshPrompt(connection)

    companion object {
        const val YES = "yes"
    }
}
