package ch.opumlabs.opumbrowser.flows

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiObject2
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.device
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The text editor end to end (2026-12-17): letters typed fast all arrive (a rebuilt colour transformation once restarted
 * the keyboard connection and lost some), saving keeps Windows line ends, undo/redo, find and replace, and leaving with
 * changes asks first. The file sits in the app's own folder and is opened by path, like the text viewer's Edit button does.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class TextEditFlowTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val file by lazy { File(context.filesDir, "editor-test.conf") }
    private val title = "editor-test.conf"
    private val unsaved = "• $title"

    private fun open(content: String) {
        file.writeText(content)
        context.startActivity(
            Intent().setClassName(Browser.pkg, "ch.opumlabs.opumbrowser.ui.viewer.TextEditorActivity").putExtra("EXTRA_PATH", file.path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        assertTrue("file opened", has(By.text(title), 15_000))
        find(By.clazz("android.widget.EditText"), 10_000)
        Thread.sleep(1_000) // the window is still sliding in: a tap now would be lost
    }

    @After
    fun tearDown() {
        file.delete()
        File(context.filesDir, ".$title.saving").delete()
    }

    /** The screen may be drawn again between finding something and reading it: then it is read once more. */
    private fun <T> read(what: () -> T): T = try { what() } catch (_: StaleObjectException) { Thread.sleep(300); what() }

    /** The text fields from top to bottom: the find bar's two (when open) come before the editor's. */
    private fun fields(): List<UiObject2> = read { device.findObjects(By.clazz("android.widget.EditText")).sortedBy { it.visibleBounds.top } }

    private fun editor(): UiObject2 = fields().last()

    private fun editorText(): String = read { editor().text.orEmpty() }

    /** Waits until the editor shows [expected]; returns what it shows then. */
    private fun waitForText(expected: String, timeout: Long = 5_000): String {
        val end = System.currentTimeMillis() + timeout
        var shown = editorText()
        while (shown != expected && System.currentTimeMillis() < end) { Thread.sleep(200); shown = editorText() }
        return shown
    }

    /** Puts the cursor at the end (a tap below the last line) and types [text] through the input system, like a keyboard. */
    private fun typeAtEnd(text: String) {
        val box = editor().visibleBounds
        device.click(box.centerX(), box.bottom - 40)
        Thread.sleep(800)
        device.executeShellCommand("input text $text")
    }

    @Test
    fun typedLettersArriveAndSavingKeepsWindowsLineEnds() {
        open("server {\r\n  listen 80;\r\n}\r\n")
        typeAtEnd("abcdefghijklmnopqrstuvwxyz0123456789")
        assertEquals("server {\n  listen 80;\n}\nabcdefghijklmnopqrstuvwxyz0123456789", waitForText("server {\n  listen 80;\n}\nabcdefghijklmnopqrstuvwxyz0123456789"))
        assertTrue("marked unsaved", has(By.text(unsaved)))
        Browser.tapDesc(str(R.string.save))
        assertTrue("saved", has(By.text(title), 10_000))
        assertEquals("server {\r\n  listen 80;\r\n}\r\nabcdefghijklmnopqrstuvwxyz0123456789", file.readText())
    }

    @Test
    fun undoAndRedo() {
        open("one\n")
        typeAtEnd("two")
        assertEquals("one\ntwo", waitForText("one\ntwo"))
        device.pressBack() // the keyboard
        Thread.sleep(500)
        Browser.tapDesc(str(R.string.a11y_undo))
        assertEquals("one\n", waitForText("one\n"))
        Browser.tapDesc(str(R.string.a11y_redo))
        assertEquals("one\ntwo", waitForText("one\ntwo"))
    }

    @Test
    fun findAndReplaceAll() {
        open("cat dog cat\nsmall cat\n")
        Browser.tapDesc(str(R.string.more_options))
        Browser.tapText(str(R.string.text_find_replace))
        val end = System.currentTimeMillis() + 5_000
        while (fields().size < 3 && System.currentTimeMillis() < end) Thread.sleep(200)
        val (find, replace) = fields()
        find.text = "cat"
        replace.text = "fox"
        Thread.sleep(500)
        Browser.tapText(str(R.string.text_replace_all))
        assertEquals("fox dog fox\nsmall fox\n", waitForText("fox dog fox\nsmall fox\n"))
        Browser.tapDesc(str(R.string.save))
        assertTrue("saved", has(By.text(title), 10_000))
        assertEquals("fox dog fox\nsmall fox\n", file.readText())
    }

    @Test
    fun leavingWithChangesAsksFirst() {
        open("keep me\n")
        typeAtEnd("gone")
        assertTrue("marked unsaved", has(By.text(unsaved)))
        device.pressBack() // the keyboard
        Thread.sleep(500)
        Browser.tapDesc(str(R.string.navigate_up))
        Browser.tapText(str(R.string.exit_without_save))
        assertTrue("editor closed", device.wait(androidx.test.uiautomator.Until.gone(By.text(unsaved)), 5_000) == true)
        assertEquals("keep me\n", file.readText())
    }
}
