package ch.opumlabs.opumbrowser.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshUriTest {
    @Test
    fun readsFullAddress() {
        assertEquals(SshTarget("root", "example.com", 2222), SshUri.parse("ssh://root@example.com:2222"))
        assertEquals(SshTarget("root", "example.com", 22), SshUri.parse("  SSH://root@example.com/  "))
        assertEquals(SshTarget(null, "10.0.0.5", 22), SshUri.parse("ssh://10.0.0.5"))
    }

    @Test
    fun readsIpv6AndFingerprintPart() {
        assertEquals(SshTarget("me", "fe80::1", 22), SshUri.parse("ssh://me@[fe80::1]"))
        assertEquals(SshTarget("me", "::1", 2200), SshUri.parse("ssh://me@[::1]:2200"))
        assertEquals(SshTarget("me", "host", 22), SshUri.parse("ssh://me;fingerprint=ssh-ed25519-AAAA@host"))
        assertEquals(SshTarget("a@b", "host", 22), SshUri.parse("ssh://a%40b@host"))
    }

    @Test
    fun plainOnlyWhenAsked() {
        assertNull(SshUri.parse("pi@raspberry"))
        assertEquals(SshTarget("pi", "raspberry", 22), SshUri.parse("pi@raspberry", plainToo = true))
        assertEquals(SshTarget("pi", "raspberry.local", 2022), SshUri.parse("pi@raspberry.local:2022", plainToo = true))
    }

    @Test
    fun refusesBadInput() {
        assertNull(SshUri.parse("ssh://"))
        assertNull(SshUri.parse("ssh://host:99999"))
        assertNull(SshUri.parse("ssh://host:abc"))
        assertNull(SshUri.parse("ssh://ho st"))
        assertNull(SshUri.parse("ssh://me@[::1"))
        assertNull(SshUri.parse("https://example.com"))
        assertTrue(SshUri.isSsh(" ssh://x"))
        assertFalse(SshUri.isSsh("sshx://x"))
    }

    @Test
    fun labelAndCommand() {
        assertEquals("root@example.com", SshTarget("root", "example.com").label())
        assertEquals("root@example.com:2222", SshTarget("root", "example.com", 2222).label())
        assertEquals("me@[::1]:2200", SshTarget("me", "::1", 2200).label())
        assertEquals("ssh root@example.com", SshTarget("root", "example.com").command())
        assertEquals("ssh -p 2222 root@example.com", SshTarget("root", "example.com", 2222).command())
    }
}
