package ch.opumlabs.opumbrowser.ssh

/** Where to connect: [user] (null = ask / the saved host's), [host] and [port]. */
data class SshTarget(val user: String?, val host: String, val port: Int = 22) {
    /** `user@host` or `user@host:port`, as shown in lists. */
    fun label(): String {
        val h = if (host.contains(':')) "[$host]" else host
        val base = if (user.isNullOrEmpty()) h else "$user@$h"
        return if (port == 22) base else "$base:$port"
    }

    /** The command to type elsewhere: `ssh user@host` or `ssh -p 2222 user@host`. */
    fun command(): String {
        val base = if (user.isNullOrEmpty()) host else "$user@$host"
        return if (port == 22) "ssh $base" else "ssh -p $port $base"
    }
}

/**
 * Reads `ssh://user@host:port` (as typed or as a link; also `ssh://[::1]:22`, `user;fingerprint=...@host` with the
 * part after `;` ignored, a trailing `/`) and, with [plainToo], `user@host[:port]` without the scheme.
 */
object SshUri {
    const val SCHEME = "ssh://"

    fun isSsh(text: String?): Boolean = text != null && text.trim().startsWith(SCHEME, ignoreCase = true)

    fun parse(text: String?, plainToo: Boolean = false): SshTarget? {
        var s = text?.trim() ?: return null
        if (s.startsWith(SCHEME, ignoreCase = true)) s = s.substring(SCHEME.length)
        else if (!plainToo) return null
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        val at = s.lastIndexOf('@')
        val user = if (at >= 0) decode(s.substring(0, at).substringBefore(';')).takeIf { it.isNotEmpty() } else null
        val hostPort = if (at >= 0) s.substring(at + 1) else s
        val host: String
        var port = 22
        if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end < 0) return null
            host = hostPort.substring(1, end)
            val rest = hostPort.substring(end + 1)
            if (rest.isNotEmpty()) {
                if (!rest.startsWith(":")) return null
                port = rest.substring(1).toIntOrNull() ?: return null
            }
        } else {
            val colon = hostPort.indexOf(':')
            if (colon >= 0 && hostPort.indexOf(':', colon + 1) < 0) {
                host = hostPort.substring(0, colon)
                port = hostPort.substring(colon + 1).toIntOrNull() ?: return null
            } else {
                host = hostPort
            }
        }
        if (host.isEmpty() || port !in 1..65535) return null
        if (!host.all { it.isLetterOrDigit() || it in ".-_:%" }) return null
        return SshTarget(user, host, port)
    }

    private fun decode(s: String): String = try {
        java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        s
    }
}
