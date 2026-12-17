package ch.opumlabs.opumbrowser.ssh

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ssh.term.TerminalSession
import ch.opumlabs.opumbrowser.ssh.term.TerminalSessionClient
import ch.opumlabs.opumbrowser.ssh.term.view.TerminalView
import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * One SSH session (2026-12-06): a JSch connection with a shell channel (`xterm-256color`) feeding a [TerminalSession].
 * Connecting runs on its own thread; a reader thread passes the server's bytes to the terminal and a writer thread
 * sends what is typed. Questions (server key, password, passphrase) go to the SSH screen as [SshPrompt]s.
 */
class SshConnection(private val context: Context, val host: SshHost) {
    enum class State { CONNECTING, CONNECTED, CLOSED }

    val id: Long = nextId.incrementAndGet()
    val state = MutableStateFlow(State.CONNECTING)
    val client = Client()
    val terminal = TerminalSession(TRANSCRIPT_ROWS, client).also { it.mSessionName = host.title }

    /** Why it closed, shown in the reconnect bar; null while open or after a normal logout. */
    @Volatile var closedReason: String? = null
        private set

    @Volatile private var session: Session? = null
    @Volatile private var channel: ChannelShell? = null
    @Volatile private var closing = false
    private val sizeExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var size = intArrayOf(80, 24, 0, 0)

    val hostPort: String get() = "${host.host}:${host.port}"

    fun connect() {
        terminal.setSizeListener { columns, rows, w, h ->
            size = intArrayOf(columns, rows, columns * w, rows * h)
            val ch = channel ?: return@setSizeListener
            // once ended there is no one to tell (the "closed" bar above the terminal makes it smaller right then)
            if (ended) return@setSizeListener
            try {
                sizeExecutor.execute { try { ch.setPtySize(columns, rows, columns * w, rows * h) } catch (_: Exception) {} }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                // ended meanwhile
            }
        }
        Thread({ run() }, "ssh-$id").start()
    }

    /**
     * A new SFTP channel on this connection (2026-12-07, the file browser and each transfer have their own): no new
     * sign-in, the server key was checked when connecting. Null while not connected. Call off the main thread.
     */
    fun openSftp(): com.jcraft.jsch.ChannelSftp? {
        val s = session ?: return null
        if (ended || !s.isConnected) return null
        val ch = s.openChannel("sftp") as com.jcraft.jsch.ChannelSftp
        ch.connect(15_000)
        return ch
    }

    fun disconnect() {
        closing = true
        SshSessions.prompts.value.filter { it.connection === this }.forEach { it.answer(null) }
        Thread {
            try { channel?.disconnect() } catch (_: Exception) {}
            try { session?.disconnect() } catch (_: Exception) {}
        }.start()
        end(null)
    }

    private fun run() {
        val ctx = context
        terminal.showLocal(ctx.getString(R.string.ssh_connecting, host.target.label()) + "\r\n")
        try {
            val jsch = SshJsch.create()
            jsch.hostKeyRepository = KnownHosts()
            // a saved login gives the user name, the password and / or the key
            val login = if (host.auth == SshHost.AUTH_LOGIN) DbSsh.login(ctx, host.loginId) else null
            val auth = Auth(jsch, login)
            val s = jsch.getSession(login?.user?.ifBlank { null } ?: host.user, host.host, host.port)
            s.setConfig("StrictHostKeyChecking", "yes")
            s.setConfig("PreferredAuthentications", "publickey,keyboard-interactive,password")
            DbSsh.known(ctx, hostPort)?.first?.let { preferHostKeyType(s, it) }
            s.userInfo = auth
            s.serverAliveInterval = 30_000
            s.serverAliveCountMax = 3
            session = s
            if (closing) return
            s.connect(15_000)
            if (closing) { s.disconnect(); return }

            val ch = s.openChannel("shell") as ChannelShell
            val (columns, rows, w, h) = size
            ch.setPtyType("xterm-256color", columns, rows, w, h)
            ch.setEnv("LANG", "en_US.UTF-8")
            val input = ch.inputStream
            val output = ch.outputStream
            ch.connect(15_000)
            channel = ch
            // the size may have changed while connecting
            size.let { (c2, r2, w2, h2) -> if (c2 != columns || r2 != rows) ch.setPtySize(c2, r2, w2, h2) }
            state.value = State.CONNECTED
            SshSessions.changed()
            SshService.update(ctx)
            detectOs(s)

            Thread({
                val buf = ByteArray(4096)
                try {
                    while (true) {
                        val n = terminal.readInput(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        output.flush()
                    }
                } catch (_: Exception) {
                }
            }, "ssh-$id-out").start()

            val buf = ByteArray(8192)
            while (true) {
                val n = try { input.read(buf) } catch (_: Exception) { -1 }
                if (n < 0) break
                terminal.receive(buf, 0, n)
            }
            // the server sends the shell's exit status just after the end of its output: wait for it (a moment at most)
            val until = System.currentTimeMillis() + EXIT_WAIT_MS
            while (!ch.isClosed && System.currentTimeMillis() < until) Thread.sleep(20)
            val status = ch.exitStatus
            try { s.disconnect() } catch (_: Exception) {}
            // the server sent the shell's exit status: it ended by itself (`exit`, Ctrl+D), not a broken connection
            if (!closing && status >= 0) exited = true
            end(if (closing || status == 0) null else ctx.getString(R.string.ssh_closed))
        } catch (e: JSchException) {
            end(if (closing) null else reasonOf(e))
        } catch (e: Exception) {
            AppLog.skipped("SshConnection.run", e)
            end(if (closing) null else (e.message ?: e.javaClass.simpleName))
        }
    }

    private fun reasonOf(e: JSchException): String {
        val msg = e.message ?: ""
        val ctx = context
        return when {
            rejectedKey -> ctx.getString(R.string.ssh_key_rejected)
            msg.contains("Auth fail", true) || msg.contains("Auth cancel", true) -> ctx.getString(R.string.ssh_auth_failed)
            msg.contains("UnknownHost", true) || e.cause is java.net.UnknownHostException -> ctx.getString(R.string.ssh_unknown_host, host.host)
            msg.contains("timeout", true) || e.cause is java.net.SocketTimeoutException -> ctx.getString(R.string.ssh_timeout)
            e.cause is java.net.ConnectException -> ctx.getString(R.string.ssh_refused)
            else -> msg.ifBlank { e.javaClass.simpleName }
        }
    }

    @Volatile private var ended = false

    private fun end(reason: String?) {
        if (ended) return
        ended = true
        closedReason = reason
        val line = if (reason == null) context.getString(R.string.ssh_closed) else reason
        terminal.finished("\r\n[$line]\r\n")
        state.value = State.CLOSED
        sizeExecutor.shutdown()
        SftpTransfers.cancelAll(this)
        SshSessions.changed()
        SshService.update(context)
        // a shell that ended by itself closes its tab, as closing it would (a broken one stays, with Reconnect)
        if (exited) android.os.Handler(android.os.Looper.getMainLooper()).post { SshSessions.exited(context, this) }
    }

    /** The shell ended by itself (`exit`), see [end]. */
    @Volatile private var exited = false

    /**
     * Finds the server's system for its icon at each connect while the icon is on Automatic (so a copied server, or one
     * that was set up again with another system, gets its own; owner, 2026-12-07): from the greeting, then from [OsDetect.PROBE] on a hidden channel of its own (read-only, at most 8 KB and 5 s; the
     * session's shell is not touched). Only saved servers.
     */
    private fun detectOs(s: Session) {
        if (host.id == 0L || host.icon.isNotEmpty()) return
        Thread({
            try {
                val greeting = OsDetect.fromBanner(s.serverVersion)
                val found = if (OsDetect.bannerIsFinal(greeting)) greeting else probe(s) ?: greeting
                if (found != null && found != host.os && !closing) DbSsh.setOs(context, host.id, found)
            } catch (e: Exception) {
                AppLog.skipped("SshConnection.detectOs", e)
            }
        }, "ssh-$id-os").start()
    }

    private fun probe(s: Session): String? {
        val ch = s.openChannel("exec") as ChannelExec
        try {
            ch.setCommand(OsDetect.PROBE)
            ch.setInputStream(null)
            val input = ch.inputStream
            ch.connect(PROBE_MS.toInt())
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(1024)
            val until = System.currentTimeMillis() + PROBE_MS
            while (System.currentTimeMillis() < until && out.size() < PROBE_MAX) {
                if (input.available() > 0) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                } else if (ch.isClosed) {
                    break
                } else {
                    Thread.sleep(50)
                }
            }
            return OsDetect.fromProbe(out.toString(Charsets.UTF_8.name()))
        } finally {
            ch.disconnect()
        }
    }

    /** Puts the key type already trusted for this server first, so the server shows that one (as `ssh` does). */
    private fun preferHostKeyType(s: Session, type: String) {
        val list = (JSch.getConfig("server_host_key") ?: return).split(',')
        // an RSA key names itself `ssh-rsa`, but is asked for by its signature names (JSch has no plain `ssh-rsa`)
        val wanted = (if (type == "ssh-rsa") listOf("rsa-sha2-512", "rsa-sha2-256", "ssh-rsa") else listOf(type))
            .filter { it in list }
        if (wanted.isEmpty()) return
        s.setConfig("server_host_key", (wanted + (list - wanted.toSet())).joinToString(","))
    }

    @Volatile private var rejectedKey = false

    /** The app's known_hosts: asks on a new or changed server key. */
    private inner class KnownHosts : HostKeyRepository {
        override fun check(hostName: String?, key: ByteArray): Int {
            val type = SshFingerprint.typeOf(key)
            val blob = Base64.getEncoder().encodeToString(key)
            val known = DbSsh.known(context, hostPort)
            if (known != null && known.second == blob) return HostKeyRepository.OK
            val fingerprint = SshFingerprint.sha256(key)
            val answer = if (known == null) {
                SshPrompt.NewHostKey(this@SshConnection, type, fingerprint).await()
            } else {
                val old = try { SshFingerprint.sha256(Base64.getDecoder().decode(known.second)) } catch (_: Exception) { "?" }
                SshPrompt.ChangedHostKey(this@SshConnection, type, old, fingerprint).await()
            }
            if (answer != SshPrompt.YES) {
                rejectedKey = !closing
                return if (known == null) HostKeyRepository.NOT_INCLUDED else HostKeyRepository.CHANGED
            }
            DbSsh.setKnown(context, hostPort, type, blob)
            return HostKeyRepository.OK
        }

        override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
        override fun remove(host: String?, type: String?) = Unit
        override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
        override fun getKnownHostsRepositoryID(): String = "OPUM Browser"
        override fun getHostKey(): Array<HostKey> = emptyArray()
        override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
    }

    /** Password, keyboard-interactive and key passphrase, from what is saved first and then by asking. */
    private inner class Auth(jsch: JSch, login: SshLogin?) : UserInfo, UIKeyboardInteractive {
        private var password: String? = when {
            login != null -> PassCrypt.open(login.sealedPass)
            host.auth == SshHost.AUTH_PASSWORD -> PassCrypt.open(host.sealedPass)
            else -> null
        }
        private var passwordTries = 0
        private var passphrase: String? = null
        private var passphraseTries = 0
        private val keyName: String

        init {
            var name = ""
            val keyId = when {
                login != null -> login.keyId
                host.auth == SshHost.AUTH_KEY -> host.keyId
                else -> 0L
            }
            if (keyId != 0L) {
                DbSsh.key(context, keyId)?.let { key ->
                    name = key.name
                    val private = PassCrypt.open(key.sealedPrivate)
                    if (private != null) {
                        passphrase = PassCrypt.open(key.sealedPhrase)
                        jsch.addIdentity(key.name, private.toByteArray(Charsets.UTF_8), null, null)
                    }
                }
            }
            keyName = name
        }

        override fun getPassword(): String? = password

        override fun promptPassword(message: String?): Boolean {
            if (closing) return false
            if (password != null && passwordTries == 0) { passwordTries++; return true }
            val answer = SshPrompt.Password(this@SshConnection, null, false, passwordTries > 0).await() ?: return false
            passwordTries++
            password = answer
            return true
        }

        override fun getPassphrase(): String? = passphrase

        override fun promptPassphrase(message: String?): Boolean {
            if (closing) return false
            if (passphrase != null && passphraseTries == 0) { passphraseTries++; return true }
            val answer = SshPrompt.Passphrase(this@SshConnection, keyName, passphraseTries > 0).await() ?: return false
            passphraseTries++
            passphrase = answer
            return true
        }

        override fun promptYesNo(message: String?): Boolean = false

        override fun showMessage(message: String?) {
            // JSch's own English warning for a changed key: our dialog has said it already, in the app's language
            if (message?.contains("REMOTE HOST IDENTIFICATION HAS CHANGED") == true) return
            if (!message.isNullOrBlank()) terminal.showLocal(message.replace("\n", "\r\n") + "\r\n")
        }

        override fun promptKeyboardInteractive(
            destination: String?, name: String?, instruction: String?, prompt: Array<out String>?, echo: BooleanArray?,
        ): Array<String>? {
            if (closing || prompt == null) return null
            if (!instruction.isNullOrBlank()) terminal.showLocal(instruction.replace("\n", "\r\n") + "\r\n")
            return Array(prompt.size) { i ->
                val shown = echo?.getOrNull(i) == true
                val isPassword = !shown && prompt[i].contains("password", ignoreCase = true)
                val saved = password
                if (isPassword && saved != null && passwordTries == 0) {
                    passwordTries++
                    return@Array saved
                }
                val answer = SshPrompt.Password(this@SshConnection, prompt[i].trim(), shown, isPassword && passwordTries > 0).await()
                    ?: return null
                if (isPassword) { passwordTries++; password = answer }
                answer
            }
        }
    }

    /** The terminal's link to the screen: redraws, clipboard. [view] is set while the session is shown. */
    inner class Client : TerminalSessionClient {
        @Volatile var view: TerminalView? = null

        override fun onTextChanged(changedSession: TerminalSession) { view?.onScreenUpdated() }
        override fun onTitleChanged(changedSession: TerminalSession) { SshSessions.changed() }
        override fun onSessionFinished(finishedSession: TerminalSession) { view?.invalidate() }

        override fun onCopyTextToClipboard(session: TerminalSession, text: String?) {
            if (text.isNullOrEmpty()) return
            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SSH", text))
        }

        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip ?: return
            val text = if (clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString() else null
            if (!text.isNullOrEmpty()) terminal.getEmulator()?.paste(text)
        }

        override fun onBell(session: TerminalSession) = Unit
        override fun onColorsChanged(session: TerminalSession) { view?.invalidate() }
        override fun onTerminalCursorStateChange(state: Boolean) = Unit
        override fun getTerminalCursorStyle(): Int? = null
        override fun logError(tag: String?, message: String?) = Unit
        override fun logWarn(tag: String?, message: String?) = Unit
        override fun logInfo(tag: String?, message: String?) = Unit
        override fun logDebug(tag: String?, message: String?) = Unit
        override fun logVerbose(tag: String?, message: String?) = Unit
        override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
        override fun logStackTrace(tag: String?, e: Exception?) = Unit
    }

    companion object {
        private val nextId = AtomicLong()
        const val TRANSCRIPT_ROWS = 3000
        private const val PROBE_MS = 5_000L
        private const val PROBE_MAX = 8192
        /** How long to wait for the exit status once the shell's output ended. */
        private const val EXIT_WAIT_MS = 1_000L
    }
}
