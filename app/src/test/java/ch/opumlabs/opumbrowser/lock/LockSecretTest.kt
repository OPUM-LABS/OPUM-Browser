package ch.opumlabs.opumbrowser.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockSecretTest {
    @Test
    fun storedValueIsAHashThatMatchesOnlyTheSecret() {
        val stored = LockSecret.stored("1234")
        assertTrue(LockSecret.isHashed(stored))
        assertFalse(stored.contains("1234"))
        assertTrue(LockSecret.matches("1234", stored))
        assertFalse(LockSecret.matches("1235", stored))
        assertFalse(LockSecret.matches("", stored))
        assertFalse(LockSecret.matches(null, stored))
    }

    @Test
    fun sameSecretGetsADifferentSaltEachTime() {
        assertNotEquals(LockSecret.stored("pässwörd 1"), LockSecret.stored("pässwörd 1"))
        assertTrue(LockSecret.matches("pässwörd 1", LockSecret.stored("pässwörd 1")))
    }

    @Test
    fun valuesStoredAsTypedStillMatch() {
        assertTrue(LockSecret.matches("0147", "0147"))
        assertFalse(LockSecret.matches("0148", "0147"))
        assertFalse(LockSecret.isHashed("0147"))
    }

    @Test
    fun emptyAndDamagedValues() {
        assertEquals("", LockSecret.stored(""))
        assertEquals("", LockSecret.stored(null))
        assertFalse(LockSecret.matches("1234", ""))
        assertFalse(LockSecret.matches("1234", "pb1:broken"))
        assertFalse(LockSecret.matches("1234", "pb1:20000:!!:!!"))
        val stored = LockSecret.stored("1234")
        assertEquals(stored, LockSecret.stored(stored))
    }
}
