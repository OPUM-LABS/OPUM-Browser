package ch.opumlabs.opumbrowser.ssh

import ch.opumlabs.opumbrowser.ssh.SshKeyRowLayout.OwnKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshKeyRowLayoutTest {
    private val own = listOf(OwnKey(1000, "ls", "ls -la", true), OwnKey(1001, "cd", "cd ~", false))

    @Test
    fun emptyTextGivesTheDefault() {
        assertEquals(SshKeyRowLayout.DEFAULT, SshKeyRowLayout.parse("", own))
        assertEquals(SshKeyRowLayout.DEFAULT, SshKeyRowLayout.parse(null, own))
        // every default key is a built-in one, each once
        val all = SshKeyRowLayout.DEFAULT.flatten()
        assertEquals(all.size, all.toSet().size)
        all.forEach { assertNotNull(SshKeyRowLayout.key(it)) }
    }

    @Test
    fun parseAndFormatRoundTrip() {
        val rows = listOf(listOf(1, 2, 1000), listOf(21, 22))
        val text = SshKeyRowLayout.format(rows)
        assertEquals("1,2,1000;21,22", text)
        assertEquals(rows, SshKeyRowLayout.parse(text, own))
    }

    @Test
    fun unknownTwiceAndEmptyAreDropped() {
        // 999 and 1005 are unknown, 2 comes twice, the middle row ends up empty
        assertEquals(listOf(listOf(1, 2), listOf(3)), SshKeyRowLayout.parse("1,2,999;2,1005;3,x", own))
        // an own key that was deleted drops out of its row
        assertEquals(listOf(listOf(4)), SshKeyRowLayout.parse("1001;4", own.take(1)))
    }

    @Test
    fun atMostFiveRows() {
        val text = (1..7).joinToString(";") { "${it}" }
        assertEquals(SshKeyRowLayout.MAX_ROWS, SshKeyRowLayout.parse(text, own).size)
    }

    @Test
    fun shownRowsStayInRange() {
        assertEquals(1, SshKeyRowLayout.shown(0, 3))
        assertEquals(2, SshKeyRowLayout.shown(2, 3))
        assertEquals(2, SshKeyRowLayout.shown(5, 3))
        assertEquals(1, SshKeyRowLayout.shown(2, 1))
        assertEquals(1, SshKeyRowLayout.shown(2, 0))
    }

    @Test
    fun ownKeysRoundTrip() {
        val keys = own + OwnKey(1002, "multi", "line one\nline two\ttab", false)
        assertEquals(keys, SshKeyRowLayout.parseOwn(SshKeyRowLayout.formatOwn(keys)))
        // the separators can't get into a field
        val odd = OwnKey(1003, "a\u001Eb", "c\u001Fd", true)
        val back = SshKeyRowLayout.parseOwn(SshKeyRowLayout.formatOwn(listOf(odd))).single()
        assertEquals("ab", back.label)
        assertEquals("cd", back.text)
        assertTrue(back.enter)
        assertEquals(emptyList<OwnKey>(), SshKeyRowLayout.parseOwn("junk"))
    }

    @Test
    fun ownKeyIdsAndBytes() {
        assertEquals(SshKeyRowLayout.OWN_FIRST, SshKeyRowLayout.nextOwnId(emptyList()))
        assertEquals(1002, SshKeyRowLayout.nextOwnId(own))
        assertArrayEquals("ls -la\r".toByteArray(), SshKeyRowLayout.bytesOf(own[0]))
        assertArrayEquals("a\rb".toByteArray(), SshKeyRowLayout.bytesOf(OwnKey(1000, "x", "a\nb", false)))
        assertTrue(SshKeyRowLayout.canAddOwn(own))
        assertFalse(SshKeyRowLayout.canAddOwn((0 until 40).map { OwnKey(1000 + it, "k", "t", false) }))
    }

    @Test
    fun builtInKeysSendWhatTheySay() {
        val f1 = SshKeyRowLayout.key(21)!!
        assertEquals("F1", f1.label)
        assertEquals(131, f1.code)
        val ctrlC = SshKeyRowLayout.key(80)!!
        assertEquals("^C", ctrlC.label)
        assertEquals(3, ctrlC.code)
        val pipe = SshKeyRowLayout.key(40)!!
        assertEquals('|'.code, pipe.code)
        assertEquals(SshKeyRowLayout.BUILT_IN.size, SshKeyRowLayout.BUILT_IN.map { it.id }.toSet().size)
    }
}
