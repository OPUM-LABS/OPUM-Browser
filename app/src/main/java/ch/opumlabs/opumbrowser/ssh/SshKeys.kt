package ch.opumlabs.opumbrowser.ssh

import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream

/** A key ready to save: the private key as OpenSSH text, the `authorized_keys` line, type and fingerprint. */
class SshKeyMaterial(val privateText: String, val publicText: String, val type: String, val fingerprint: String)

/**
 * Making and reading the user's keys (2026-12-06), with JSch: a new key is Ed25519; imported keys may be OpenSSH,
 * PEM (RSA, ECDSA) or PuTTY, with or without a passphrase. Plain JVM code, unit tested.
 */
object SshKeys {
    sealed class ImportResult {
        class Ok(val key: SshKeyMaterial) : ImportResult()
        /** The key has a passphrase: ask for it and try again (also when the one given was wrong: [wrong]). */
        class NeedsPassphrase(val wrong: Boolean) : ImportResult()
        object NotAKey : ImportResult()
    }

    /** A new Ed25519 key; [comment] ends the public line (usually the key's name). */
    fun generate(comment: String): SshKeyMaterial {
        val jsch = SshJsch.create()
        val pair = KeyPair.genKeyPair(jsch, KeyPair.ED25519)
        try {
            val out = ByteArrayOutputStream()
            pair.writeOpenSSHv1PrivateKey(out, null)
            return SshKeyMaterial(out.toString("UTF-8"), publicLine(pair, comment), pair.keyTypeString, SshFingerprint.sha256(pair.publicKeyBlob))
        } finally {
            pair.dispose()
        }
    }

    /**
     * Reads a private key from [text]; [passphrase] opens an encrypted one. The private text is kept as it is (still
     * encrypted when it was), so the passphrase is saved with it.
     */
    fun import(text: String, passphrase: String?, comment: String): ImportResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 64 * 1024) return ImportResult.NotAKey
        val pair = try {
            KeyPair.load(SshJsch.create(), trimmed.toByteArray(Charsets.UTF_8), null)
        } catch (_: Exception) {
            return ImportResult.NotAKey
        }
        try {
            if (pair.keyType == KeyPair.UNKNOWN || pair.keyType == KeyPair.ERROR) return ImportResult.NotAKey
            if (pair.isEncrypted) {
                if (passphrase.isNullOrEmpty()) return ImportResult.NeedsPassphrase(false)
                if (!pair.decrypt(passphrase.toByteArray(Charsets.UTF_8))) return ImportResult.NeedsPassphrase(true)
            }
            val blob = pair.publicKeyBlob ?: return ImportResult.NotAKey
            return ImportResult.Ok(SshKeyMaterial(trimmed + "\n", publicLine(pair, comment), pair.keyTypeString, SshFingerprint.sha256(blob)))
        } catch (_: Exception) {
            return ImportResult.NotAKey
        } finally {
            pair.dispose()
        }
    }

    /** The fingerprint of an `authorized_keys` line ("type base64 comment"); null when it is not one. */
    fun fingerprintOfPublic(line: String): String? {
        val parts = line.trim().split(Regex("\\s+"))
        if (parts.size < 2) return null
        return try { SshFingerprint.sha256(java.util.Base64.getDecoder().decode(parts[1])) } catch (_: Exception) { null }
    }

    private fun publicLine(pair: KeyPair, comment: String): String {
        val out = ByteArrayOutputStream()
        pair.writePublicKey(out, comment.replace(Regex("\\s+"), "_"))
        return out.toString("UTF-8").trim()
    }
}
