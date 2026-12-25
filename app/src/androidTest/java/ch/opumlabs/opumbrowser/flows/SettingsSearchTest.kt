package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Settings search end to end (2026-11-21): every setting must be findable; a search result opens its page. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SettingsSearchTest {
    @Test
    fun searchFindsAndOpensASetting() {
        Browser.start()
        Browser.menu(str(R.string.setting))
        find(By.desc(str(R.string.search_action))).click()
        val field = find(By.clazz("android.widget.EditText"))
        field.text = "archive"
        val result = find(By.text(str(R.string.tab_archive)))
        result.click()
        // the result opens its settings page with the setting on screen (the search field is gone)
        assertTrue("search closed", Browser.device.wait(Until.gone(By.clazz("android.widget.EditText")), 5_000) == true)
        assertTrue("setting shown", has(By.text(str(R.string.tab_archive))))
    }

    /** A setting inside an editor (2026-12-25): "tap & hold" finds it, and the editor says how to get to it. */
    @Test
    fun searchFindsWhatHoldingABarButtonDoes() {
        Browser.start()
        Browser.menu(str(R.string.setting))
        find(By.desc(str(R.string.search_action))).click()
        find(By.clazz("android.widget.EditText")).text = "tap & hold"
        find(By.text(str(R.string.bar_hold))).click()
        assertTrue("Layout opened", has(By.text(str(R.string.layout_title))))
        assertTrue("the way to it shown", has(By.text(str(R.string.bar_button_sum))))
    }
}
