package ch.opumlabs.opumbrowser.lock

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * How the locks' PIN, pattern and password are kept (app lock, passwords, blocked links, video touch lock): a salted
 * PBKDF2 hash, `pb1:<rounds>:<salt>:<hash>`, not the secret as typed (2026-12-17). A copy of the settings file then
 * doesn't show the secret, and a pattern or password can't simply be read out of it. A 4-digit PIN stays easy to try
 * out from a copy (10,000 possibilities); the wait after wrong tries ([LockTries]) is what guards it on the phone.
 *
 * Values from before (stored as typed, also in older backups) still match, and [PrefSecret][ch.opumlabs.opumbrowser.pref.PrefSecret]
 * turns them into hashes at the next start.
 */
object LockSecret {
    private const val PREFIX = "pb1:"

    /** About 20 ms on a phone: checked once per try, on the main thread. */
    private const val ROUNDS = 20_000

    /** The value stored for a lock's new [secret]; empty stays empty (no secret, e.g. the fingerprint lock). */
    @JvmStatic
    fun stored(secret: String?): String {
        if (secret.isNullOrEmpty() || isHashed(secret)) return secret.orEmpty()
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val coder = Base64.getEncoder().withoutPadding()
        return PREFIX + ROUNDS + ":" + coder.encodeToString(salt) + ":" + coder.encodeToString(derive(secret, salt, ROUNDS))
    }

    /** The value was stored by [stored] (not as typed). */
    @JvmStatic
    fun isHashed(value: String?): Boolean = value != null && value.startsWith(PREFIX)

    /** [input] is the secret behind [stored]; a value from before (as typed) is compared as it is. */
    @JvmStatic
    fun matches(input: String?, stored: String?): Boolean {
        if (input.isNullOrEmpty() || stored.isNullOrEmpty()) return false
        if (!isHashed(stored)) return MessageDigest.isEqual(input.toByteArray(Charsets.UTF_8), stored.toByteArray(Charsets.UTF_8))
        val parts = stored.removePrefix(PREFIX).split(':')
        if (parts.size != 3) return false
        val rounds = parts[0].toIntOrNull()?.takeIf { it in 1..10_000_000 } ?: return false
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[1])
            val expected = decoder.decode(parts[2])
            MessageDigest.isEqual(derive(input, salt, rounds), expected)
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun derive(secret: String, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, rounds, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
