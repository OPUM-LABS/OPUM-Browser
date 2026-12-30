package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tabs end to end: new tab from the menu, close a card and undo, a card opens its tab. The tab count is read from the
 * tab button's label ("Tab list, N"); the overview header shows the workspace name instead.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class TabFlowTest {
    @Test
    fun newTabAddsOne() {
        Browser.start()
        assertEquals("one tab on a fresh install", 1, Browser.tabCount())
        Browser.menu(str(R.string.new_url))
        assertTrue("two tabs after New tab", Browser.hasTabCount(2))
    }

    @Test
    fun closeTabAndUndo() {
        Browser.start()
        Browser.menu(str(R.string.new_url))
        assertTrue(Browser.hasTabCount(2))
        Browser.overview()

        find(By.desc(str(R.string.close))).click()
        find(By.text(str(R.string.undo_action))).click()
        Browser.device.pressBack()
        assertTrue("undo brings it back", Browser.hasTabCount(2))

        Browser.overview()
        find(By.desc(str(R.string.close))).click()
        assertTrue("undo offered", has(By.text(str(R.string.undo_action))))
        Browser.device.pressBack()
        assertTrue("closed without undo", Browser.hasTabCount(1))
    }

    /** The bottom bar still takes taps while "Undo" is shown over the page (it did not for 3 seconds, owner, 2026-12-30). */
    @Test
    fun theBarWorksWhileUndoIsShown() {
        Browser.start()
        Browser.menu(str(R.string.new_url))
        assertTrue(Browser.hasTabCount(2))
        val menu = find(By.desc(str(R.string.list_menu))).visibleCenter

        find(Browser.tabButton).longClick()
        Browser.tapText(str(R.string.delete_tab))
        assertTrue("undo offered", has(By.text(str(R.string.undo_action))))
        // at once, and by place: looking the button up first could take until the message is gone
        Browser.device.click(menu.x, menu.y)
        assertTrue("the menu opened", has(By.text(str(R.string.new_url)), 1_500))
    }

    @Test
    fun cardOpensTabAndClosesOverview() {
        Browser.start()
        Browser.menu(str(R.string.new_url))
        Browser.overview()
        // the cards: the big clickable nodes (each card is one node with its title; its close button is its own node)
        val minHeight = Browser.device.displayHeight / 8
        val cards = Browser.device.findObjects(By.clickable(true)).filter { it.visibleBounds.height() > minHeight }
        assertTrue("cards found: ${cards.size}", cards.isNotEmpty())
        cards[0].click()
        assertTrue("overview closed", Browser.device.wait(Until.gone(By.text(str(R.string.new_group))), 5_000) == true)
        assertTrue("browser toolbar back", has(Browser.tabButton))
    }

    /** The screen is rebuilt in place for another workspace: it must still react (it stood still, 2026-12-12). */
    @Test
    fun anotherWorkspaceReacts() {
        Browser.start()
        Browser.menu(str(R.string.workspaces))
        Browser.tapText(str(R.string.space_new))
        find(By.clazz("android.widget.EditText"))
        Browser.tapText(str(android.R.string.ok))
        Thread.sleep(3_000)
        Browser.overview()
        assertTrue("in the new workspace", has(By.textStartsWith(str(R.string.space_default_name))))
        Browser.device.pressBack()

        Browser.menu(str(R.string.workspaces))
        Browser.tapText(str(R.string.space_main))
        Thread.sleep(3_000)
        Browser.overview()
        assertTrue("back in Main", has(By.textStartsWith(str(R.string.space_main))))
    }

    /** A workspace can be deleted while it is open: the browser goes on in Main (owner, 2026-12-13). */
    @Test
    fun theWorkspaceInUseCanBeDeleted() {
        Browser.start()
        Browser.menu(str(R.string.workspaces))
        Browser.tapText(str(R.string.space_new))
        find(By.clazz("android.widget.EditText"))
        Browser.tapText(str(android.R.string.ok))
        Thread.sleep(3_000)

        Browser.menu(str(R.string.workspaces))
        Browser.tapText(str(R.string.space_manage))
        Browser.tapText(str(R.string.space_default_name))
        Browser.tapText(str(R.string.space_delete))
        Browser.tapText(str(android.R.string.ok))
        Thread.sleep(4_000)

        Browser.menu(str(R.string.workspaces))
        assertTrue("the list is open", has(By.text(str(R.string.space_new))))
        assertFalse("it is gone", has(By.text(str(R.string.space_default_name)), 1_000))
        Browser.tapText(str(R.string.space_main))
        Browser.overview()
    }

    /** The start page names the workspace in use once there is one, and switches from there (owner, 2026-12-13). */
    @Test
    fun theStartPageSwitchesWorkspaces() {
        Browser.start()
        assertFalse("only Main: nothing to switch to", has(By.desc(str(R.string.workspaces)), 2_000))
        Browser.menu(str(R.string.workspaces))
        Browser.tapText(str(R.string.space_new))
        find(By.clazz("android.widget.EditText"))
        Browser.tapText(str(android.R.string.ok))
        Thread.sleep(3_000)

        Browser.tapText(str(R.string.space_default_name))
        Browser.tapText(str(R.string.space_main))
        Thread.sleep(3_000)
        assertTrue("Main is named", has(By.text(str(R.string.space_main))))
        assertTrue("with its arrow", has(By.desc(str(R.string.workspaces))))
        Browser.overview()
    }
}
