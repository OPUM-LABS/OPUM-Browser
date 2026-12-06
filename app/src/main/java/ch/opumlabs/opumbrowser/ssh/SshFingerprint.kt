package ch.opumlabs.opumbrowser.ssh

import java.security.MessageDigest
import java.util.Base64

/** Server and key fingerprints as `ssh` shows them: `SHA256:` + Base64 of the key blob's SHA-256, without `=`. */
object SshFingerprint {
    fun sha256(blob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(blob)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    /** The key type named at the start of an SSH key blob (`ssh-ed25519`, `rsa-sha2-512` ...), or "?" . */
    fun typeOf(blob: ByteArray): String {
        if (blob.size < 4) return "?"
        val len = ((blob[0].toInt() and 0xff) shl 24) or ((blob[1].toInt() and 0xff) shl 16) or
            ((blob[2].toInt() and 0xff) shl 8) or (blob[3].toInt() and 0xff)
        if (len <= 0 || len > 64 || 4 + len > blob.size) return "?"
        return String(blob, 4, len, Charsets.US_ASCII)
    }
}
