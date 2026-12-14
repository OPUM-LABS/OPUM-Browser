package ch.opumlabs.opumbrowser.flows

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import org.junit.Assert.fail

/**
 * Drives the browser in the UI tests (2026-11-21). Runs in the `uitest` package with its data cleared before each test
 * (orchestrator), so every test starts on the onboarding of a fresh install. Finds things by their (translated) labels.
 */
object Browser {
    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    val pkg: String get() = context.packageName

    fun str(id: Int, vararg args: Any): String = context.getString(id, *args)

    /** Starts the browser (again), skips the onboarding on a first start and waits for the toolbar. */
    fun start() {
        device.pressHome()
        context.startActivity(
            Intent().setClassName(pkg, "ch.opumlabs.opumbrowser.web.WebViewActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        // the onboarding shows on the first start only: skip it if it comes, else go on once the toolbar is there
        val skip = By.text(str(R.string.ob_skip_setup))
        val menu = By.desc(str(R.string.list_menu))
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            device.findObject(skip)?.let { it.click(); break }
            if (device.hasObject(menu)) break
            Thread.sleep(200)
        }
        find(menu, 15_000)
    }

    fun find(selector: BySelector, timeout: Long = 5_000): UiObject2 =
        device.wait(Until.findObject(selector), timeout) ?: run {
            // the screen at the failure, for `adb pull /data/local/tmp/uitest-fail.png`
            device.executeShellCommand("screencap -p /data/local/tmp/uitest-fail.png")
            val shown = device.findObjects(By.pkg(pkg)).mapNotNull { it.text?.takeIf(String::isNotBlank) ?: it.contentDescription?.takeIf(String::isNotBlank) }
            fail("not found: $selector; on screen: ${shown.distinct().take(40)}")
            throw AssertionError()
        }

    fun has(selector: BySelector, timeout: Long = 5_000): Boolean = device.wait(Until.hasObject(selector), timeout) == true

    fun tapDesc(label: String) = tap(By.desc(label))
    fun tapText(label: String) = tap(By.text(label))

    /** A dialog still sliding in can redraw the button between finding and tapping it: then it is looked for once more. */
    private fun tap(selector: BySelector) = try { find(selector).click() } catch (_: StaleObjectException) { find(selector).click() }

    /** Main menu > [item]. */
    fun menu(item: String) {
        tapDesc(str(R.string.list_menu))
        tapText(item)
    }

    /** The tab button of the bottom toolbar; its label is "Tab list, N" with the number of tabs. */
    val tabButton: BySelector get() = By.descStartsWith(str(R.string.tab_list))

    /** The number of tabs, read from the tab button's label. */
    fun tabCount(): Int = find(tabButton).contentDescription.substringAfterLast(',').trim().toInt()

    /** Waits until the tab button shows [count] tabs. */
    fun hasTabCount(count: Int): Boolean = has(By.desc(str(R.string.tab_list) + ", " + count))

    /** Opens the tab overview from the tab button of the bottom toolbar. */
    fun overview() {
        find(tabButton).click()
        find(By.text(str(R.string.new_group)))
    }

    /** Types [url] into the address bar and opens it. */
    fun open(url: String) {
        find(By.descStartsWith(str(R.string.address_bar))).click()
        find(By.clazz("android.widget.EditText"))
        // typed through the input system like a keyboard (setting the text directly skips the field's listeners)
        device.executeShellCommand("input text $url")
        device.pressEnter()
        has(tabButton, 10_000)
    }

    /**
     * True when the current tab's card in the overview shows [title] (page text inside the WebView is not in the
     * accessibility tree here, the card title is). Opens the overview and closes it again. Patient: the first page after a
     * fresh install waits for the web engine and the filter lists, 12 seconds and more on a busy emulator.
     */
    fun currentTitleIs(title: String, timeout: Long = 40_000): Boolean {
        val end = System.currentTimeMillis() + timeout
        while (System.currentTimeMillis() < end) {
            overview()
            val shown = has(By.text(title), 1_000)
            device.pressBack()
            has(tabButton, 3_000)
            if (shown) return true
            Thread.sleep(1_000)
        }
        return false
    }
}
