package ch.opumlabs.opumbrowser.flows

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.device
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The image editor end to end (2026-12-14): the file it makes has the size of the opened picture, hidden parts are gone
 * from it, two fingers zoom, every step can be undone. Share writes the file to the app's cache, where it is read here.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ImageEditFlowTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val source by lazy { File(context.filesDir, "edit-test.png") }
    private val result by lazy { File(context.cacheDir, "edit-test.jpg") }
    private val canvas get() = find(By.desc(str(R.string.photo_editor)))

    @Before
    fun setUp() {
        // black and white stripes, two pixels each: any averaging shows as grey
        val bitmap = Bitmap.createBitmap(3000, 2400, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = Color.WHITE }
        Canvas(bitmap).apply { drawColor(Color.BLACK); for (x in 0 until 3000 step 4) drawRect(x.toFloat(), 0f, x + 2f, 2400f, paint) }
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        result.delete()
        context.startActivity(
            Intent().setClassName(Browser.pkg, "ch.opumlabs.opumbrowser.ui.viewer.ImageEditActivity").putExtra("EXTRA_PATH", source.path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        assertTrue("picture opened", has(By.desc(str(R.string.photo_editor)), 15_000))
        Thread.sleep(1_000) // the window is still sliding in: a tap now would be lost
    }

    @After
    fun tearDown() {
        source.delete()
        result.delete()
    }

    private fun share(): Bitmap {
        find(By.desc(str(R.string.share))).click()
        val end = System.currentTimeMillis() + 15_000
        var size = -1L
        while (System.currentTimeMillis() < end) {
            Thread.sleep(500)
            if (result.length() > 0 && result.length() == size) break
            size = result.length()
        }
        device.pressBack()
        return BitmapFactory.decodeFile(result.path)
    }

    /** The screen may be drawn again between finding something and reading it: then it is read once more. */
    private fun <T> read(what: () -> T): T = try { what() } catch (_: StaleObjectException) { Thread.sleep(300); what() }

    private fun canUndo() = read { find(By.desc(str(R.string.a11y_undo))).parent.isEnabled }

    @Test
    fun theHiddenPartIsGoneAndTheSizeStays() {
        Browser.tapText(str(R.string.photo_hide))
        find(By.text(str(R.string.photo_pixelate)))
        val box = canvas.visibleBounds
        device.swipe(box.centerX() - 200, box.centerY() - 100, box.centerX() + 200, box.centerY() + 100, 40)
        Thread.sleep(800)
        assertTrue(canUndo())
        val picture = share()
        assertEquals(3000, picture.width)
        assertEquals(2400, picture.height)
        val middle = IntArray(64).also { picture.getPixels(it, 0, 64, 1500, 1200, 64, 1) }.map { Color.red(it) }
        assertTrue("hidden: $middle", middle.all { it in 110..145 })
        val edge = IntArray(64).also { picture.getPixels(it, 0, 64, 20, 20, 64, 1) }.map { Color.red(it) }
        assertTrue("untouched: $edge", edge.min() < 60 && edge.max() > 195)
    }

    @Test
    fun twoFingersZoomAndEveryStepCanBeUndone() {
        canvas.pinchOpen(0.6f, 1500)
        Thread.sleep(300)
        assertFalse("zooming is no step", canUndo())
        Browser.tapText(str(R.string.a11y_draw))
        // zoomed in, a short line; two fingers while drawing zoom and leave no line
        canvas.pinchOpen(0.3f, 1500)
        Thread.sleep(300)
        assertFalse("no line from two fingers", canUndo())
        val box = canvas.visibleBounds
        device.swipe(box.centerX() - 200, box.centerY(), box.centerX() + 200, box.centerY(), 30)
        Browser.tapText(str(R.string.a11y_effects))
        Browser.tapText(str(R.string.look_auto))
        Thread.sleep(500)
        val undo = By.desc(str(R.string.a11y_undo))
        find(undo).click() // the effect
        Thread.sleep(300)
        assertTrue(canUndo())
        find(undo).click() // the line
        Thread.sleep(300)
        assertFalse(canUndo())
        Browser.tapText(str(R.string.crop_save))
        find(By.desc(str(R.string.photo_rotate))).click()
        Thread.sleep(500)
        val picture = share()
        assertEquals(2400, picture.width)
        assertEquals(3000, picture.height)
    }

    @Test
    fun twoFingersResizeTheText() {
        Browser.tapText(str(R.string.a11y_text))
        find(By.clazz("android.widget.EditText")).text = "Hello"
        Browser.tapText(str(R.string.apply))
        val size = { read { device.findObjects(By.pkg(Browser.pkg)).mapNotNull { it.text?.toIntOrNull() }.first() } }
        assertTrue(has(By.desc(str(R.string.delete))))
        Thread.sleep(500)
        val before = size()
        val box = canvas.visibleBounds
        canvas.apply { setGestureMargins(box.width() / 3, box.height() / 3, box.width() / 3, box.height() / 3) }.pinchOpen(0.8f, 800)
        Thread.sleep(500)
        assertTrue("$before -> ${size()}", size() > before)
        Browser.tapDesc(str(R.string.delete))
        Thread.sleep(300)
        assertFalse(device.hasObject(By.desc(str(R.string.delete))))
    }

    @Test
    fun theCropScreenCutsAndOffersAJpeg() {
        context.startActivity(
            Intent().setClassName(Browser.pkg, "ch.opumlabs.opumbrowser.ui.viewer.ImageCropActivity").putExtra("EXTRA_PATH", source.path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        find(By.text(str(R.string.crop_save)), 15_000)
        Thread.sleep(1_500)
        val w = device.displayWidth
        // a corner pulled far past the opposite one must not break anything
        device.swipe(w / 10, device.displayHeight / 3, w - 5, device.displayHeight - 300, 40)
        device.swipe(w / 2, device.displayHeight / 2, w / 2 + 100, device.displayHeight / 2, 20)
        Browser.tapText(str(R.string.crop_save))
        assertTrue("a small file, no PNG", has(By.text("edit-test.jpg"), 10_000))
    }
}
