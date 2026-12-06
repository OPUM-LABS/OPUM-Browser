package ch.opumlabs.opumbrowser.ssh

import com.jcraft.jsch.KeyPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class SshKeysTest {
    @Test
    fun fingerprintAsSshShowsIt() {
        // the SHA-256 of an empty blob, Base64 without padding
        assertEquals("SHA256:47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU", SshFingerprint.sha256(ByteArray(0)))
        val blob = byteArrayOf(0, 0, 0, 11) + "ssh-ed25519".toByteArray() + ByteArray(36)
        assertEquals("ssh-ed25519", SshFingerprint.typeOf(blob))
        assertEquals("?", SshFingerprint.typeOf(byteArrayOf(0, 0, 0, 99, 1)))
    }

    @Test
    fun newKeyReadsBack() {
        val m = SshKeys.generate("phone key")
        assertEquals("ssh-ed25519", m.type)
        assertTrue(m.privateText.contains("BEGIN OPENSSH PRIVATE KEY"))
        assertTrue(m.publicText.startsWith("ssh-ed25519 "))
        assertTrue(m.publicText.endsWith(" phone_key"))
        assertEquals(m.fingerprint, SshKeys.fingerprintOfPublic(m.publicText))
        val back = SshKeys.import(m.privateText, null, "x") as SshKeys.ImportResult.Ok
        assertEquals(m.fingerprint, back.key.fingerprint)
    }

    @Test
    fun encryptedKeyNeedsItsPassphrase() {
        val pair = KeyPair.genKeyPair(SshJsch.create(), KeyPair.RSA, 2048)
        val out = ByteArrayOutputStream()
        pair.writePrivateKey(out, "secret".toByteArray())
        val text = out.toString("UTF-8")
        val need = SshKeys.import(text, null, "rsa")
        assertTrue(need is SshKeys.ImportResult.NeedsPassphrase)
        assertFalse((need as SshKeys.ImportResult.NeedsPassphrase).wrong)
        val wrong = SshKeys.import(text, "nope", "rsa") as SshKeys.ImportResult.NeedsPassphrase
        assertTrue(wrong.wrong)
        val ok = SshKeys.import(text, "secret", "rsa") as SshKeys.ImportResult.Ok
        assertEquals("ssh-rsa", ok.key.type)
        assertEquals(SshFingerprint.sha256(pair.publicKeyBlob), ok.key.fingerprint)
    }

    @Test
    fun notAKey() {
        assertTrue(SshKeys.import("hello", null, "x") is SshKeys.ImportResult.NotAKey)
        assertTrue(SshKeys.import("", null, "x") is SshKeys.ImportResult.NotAKey)
    }
}
