package ch.opumlabs.opumbrowser.editor

import androidx.compose.ui.geometry.Rect
import ch.opumlabs.opumbrowser.ui.viewer.CropGrip
import ch.opumlabs.opumbrowser.ui.viewer.ImageSource
import ch.opumlabs.opumbrowser.ui.viewer.cropFor
import ch.opumlabs.opumbrowser.ui.viewer.cropGripAt
import ch.opumlabs.opumbrowser.ui.viewer.dragCrop
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The image editor's arithmetic: turning, cutting, undo, effects, the crop frame. */
class PhotoEditorTest {
    private val first = PhotoState(Geometry(400, 300))
    private val text = StickerMark(1, "Hi", false, -1, 100f, 50f, 20f)
    private val line = LineMark(LineKind.LINE, floatArrayOf(10f, 20f, 30f, 40f), -1, 5f)
    private val area = HideArea(10f, 20f, 110f, 60f, HideStyle.PIXELATE, 10f)
    private val full = first.copy(geometry = first.geometry.copy(hidden = listOf(area)), marks = listOf(line, text))

    @Test fun fourQuarterTurnsAreTheSamePicture() {
        val turned = full.turned()
        assertEquals(300, turned.width)
        assertEquals(400, turned.height)
        assertEquals(250f, turned.sticker(1)!!.x, 0.01f)
        assertEquals(100f, turned.sticker(1)!!.y, 0.01f)
        assertEquals(90f, turned.sticker(1)!!.angle, 0.01f)
        assertEquals(area.copy(left = 240f, top = 10f, right = 280f, bottom = 110f), turned.geometry.hidden[0])
        val round = turned.turned().turned().turned()
        assertEquals(full.geometry, round.geometry)
        assertEquals(text, round.sticker(1))
        assertArrayEquals(line.points, (round.marks[0] as LineMark).points, 0.01f)
    }

    @Test fun mirroredTextStaysReadable() {
        val mirrored = first.copy(marks = listOf(text.copy(angle = 30f))).flipped(true)
        assertEquals(300f, mirrored.sticker(1)!!.x, 0.01f)
        assertEquals(-30f, mirrored.sticker(1)!!.angle, 0.01f)
        assertEquals(first.geometry, first.flipped(false).flipped(false).geometry)
    }

    @Test fun cuttingMovesEverythingAlong() {
        val cut = full.cropped(20, 10, 220, 160)
        assertEquals(200, cut.width)
        assertEquals(150, cut.height)
        assertEquals(80f, cut.sticker(1)!!.x, 0.01f)
        assertEquals(40f, cut.sticker(1)!!.y, 0.01f)
        // the opened picture's pixel (20, 10) is now the first one
        assertEquals(0f, cut.geometry.matrix.x(20f, 10f), 0.01f)
        assertEquals(0f, cut.geometry.matrix.y(20f, 10f), 0.01f)
        assertSame(full, full.cropped(-5, -5, 999, 999))
        assertEquals(1, full.cropped(500, 0, 600, 300).width)
    }

    @Test fun turnedAfterACutKeepsThePixelsTogether() {
        val state = first.cropped(100, 0, 400, 200).turned()
        // pixel (100, 199) of the opened picture is the bottom left one, after the turn the top left one
        assertEquals(1f, state.geometry.matrix.x(100f, 199f), 0.01f)
        assertEquals(0f, state.geometry.matrix.y(100f, 199f), 0.01f)
    }

    @Test fun undoCoversEffectsAndReset() {
        val history = PhotoHistory(first)
        history.push(first.copy(look = PhotoLook.SEPIA, strength = 100), "look")
        history.push(first.copy(look = PhotoLook.GRAY, strength = 100), "look")
        assertEquals(PhotoLook.GRAY, history.current.look)
        history.undo()
        assertSame(first, history.current)
        assertFalse(history.canUndo)
        history.redo()
        history.push(first) // reset
        assertFalse(history.unsaved)
        history.undo()
        assertEquals(PhotoLook.GRAY, history.current.look)
        assertTrue(history.unsaved)
        history.markSaved()
        assertFalse(history.unsaved)
    }

    @Test fun twoDragsOfOneTextAreTwoSteps() {
        val start = first.withSticker(text)
        val history = PhotoHistory(start)
        fun drag(to: Float) {
            for (x in listOf(to - 1, to)) history.push(start.withSticker(text.copy(x = x)), "move:1")
            history.push(history.current)
        }
        drag(200f)
        drag(300f)
        history.undo()
        assertEquals(200f, history.current.sticker(1)!!.x, 0f)
        history.undo()
        assertEquals(100f, history.current.sticker(1)!!.x, 0f)
        assertFalse(history.canUndo)
    }

    @Test fun historyForgetsTheOldestSteps() {
        val history = PhotoHistory(first)
        for (i in 1..300) history.push(first.copy(strength = i))
        var steps = 0
        while (history.canUndo) { history.undo(); steps++ }
        assertEquals(199, steps)
        assertEquals(101, history.current.strength)
    }

    @Test fun effectsKeepSeeThroughAndStayInRange() {
        val colors = intArrayOf(0x80102030.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0x00FF8000, 0xFF123456.toInt(), 0xFFFE01AA.toInt())
        val histogram = IntArray(256) { if (it in 60..200) 10 else 0 }
        for (look in PhotoLook.entries) for (strength in listOf(look.start, 100, if (look.both) -100 else 1)) {
            val plan = LookPlan.of(look, strength, histogram) ?: continue
            val pixels = colors.copyOf()
            plan.apply(pixels, 0, 3, 0, 2, 2)
            for (i in colors.indices) assertEquals("$look $strength", colors[i] ushr 24, pixels[i] ushr 24)
        }
    }

    @Test fun strengthZeroChangesNothing() {
        val colors = IntArray(256) { 0xFF000000.toInt() or (it shl 16) or (255 - it shl 8) or (it / 2) }
        for (look in PhotoLook.entries - setOf(PhotoLook.POSTERIZE)) {
            val plan = LookPlan.of(look, 0, null) ?: continue
            val pixels = colors.copyOf()
            plan.apply(pixels, 0, 16, 0, 16, 16)
            for (i in colors.indices) for (shift in listOf(16, 8, 0)) {
                assertEquals("$look", (colors[i] shr shift and 255).toFloat(), (pixels[i] shr shift and 255).toFloat(), 1f)
            }
        }
    }

    @Test fun effectsDoWhatTheirNameSays() {
        fun one(look: PhotoLook, strength: Int, color: Int) =
            intArrayOf(color).also { LookPlan.of(look, strength, null)!!.apply(it, 0, 1, 0, 1, 1) }[0]
        val mid = 0xFF405060.toInt()
        assertTrue((one(PhotoLook.BRIGHTNESS, 50, mid) and 255) > 0x60)
        assertTrue((one(PhotoLook.BRIGHTNESS, -50, mid) and 255) < 0x60)
        val gray = one(PhotoLook.GRAY, 100, mid)
        assertEquals(gray shr 16 and 255, gray and 255)
        assertEquals(0xFFBFAF9F.toInt(), one(PhotoLook.NEGATIVE, 100, mid))
    }

    @Test fun stripsGiveTheSameAsTheWholePicture() {
        val plan = LookPlan.of(PhotoLook.DOCUMENTARY, 100, null)!!
        val whole = IntArray(40 * 30) { 0xFF000000.toInt() or it * 37 }
        val parts = whole.copyOf()
        plan.apply(whole, 0, 40, 0, 30, 30)
        for (row in 0 until 30 step 7) plan.apply(parts, row * 40, 40, row, minOf(7, 30 - row), 30)
        assertArrayEquals(whole, parts)
    }

    @Test fun sharpenLeavesFlatColoursAlone() {
        val flat = IntArray(5 * 6) { 0xFF336699.toInt() }
        val out = IntArray(5 * 4)
        LookPlan.sharpen(flat, out, 5, 4, 1, 1f)
        assertTrue(out.all { it == 0xFF336699.toInt() })
    }

    @Test fun autoIgnoresAFlatPicture() {
        assertEquals(0f to 1f, LookPlan.range(IntArray(256).also { it[128] = 1000 }))
        assertEquals(0f to 1f, LookPlan.range(null))
        val (low, high) = LookPlan.range(IntArray(256) { if (it in 50..180) 100 else 0 })
        assertEquals(50 / 255f, low, 0.01f)
        assertEquals(180 / 255f, high, 0.01f)
    }

    @Test fun anArrowHeadPointsBack() {
        val head = arrowHead(0f, 0f, 100f, 0f, 5f)
        assertTrue(head[0] < 100f && head[2] < 100f)
        assertEquals(head[1], -head[3], 0.01f)
        assertEquals(0, arrowHead(5f, 5f, 5f, 5f, 5f).size)
    }

    @Test fun cropFrameStaysInThePicture() {
        for (grip in CropGrip.entries) for (ratio in listOf(0f, 1f, 16 / 9f, 9 / 16f)) {
            if (ratio > 0 && grip in listOf(CropGrip.LEFT, CropGrip.TOP, CropGrip.RIGHT, CropGrip.BOTTOM)) continue // not offered
            // also a long, narrow screenshot, where the shortest side allowed is wider than the picture
            for ((w, h) in listOf(400f to 300f, 100f to 1400f)) {
                var crop = cropFor(w, h, ratio)
                for ((dx, dy) in listOf(-900f to -900f, 50f to -20f, 900f to 900f, -30f to 10f)) {
                    crop = dragCrop(crop, grip, dx, dy, w, h, 130f, ratio)
                    assertTrue("$grip $ratio $crop", crop.left >= -0.01f && crop.top >= -0.01f && crop.right <= w + 0.01f && crop.bottom <= h + 0.01f)
                    assertTrue("$grip $ratio $crop", crop.width > 0 && crop.height > 0)
                    if (ratio > 0) assertEquals(ratio, crop.width / crop.height, 0.01f)
                }
            }
        }
    }

    @Test fun theNearerSideOfANarrowFrameIsHeld() {
        val box = Rect(100f, 100f, 130f, 900f)
        assertEquals(CropGrip.LEFT, cropGripAt(box, 105f, 500f, 40f, true))
        assertEquals(CropGrip.RIGHT, cropGripAt(box, 128f, 500f, 40f, true))
        assertEquals(CropGrip.BR, cropGripAt(box, 128f, 890f, 40f, true))
        assertEquals(CropGrip.MOVE, cropGripAt(box, 115f, 500f, 10f, false))
        assertEquals(CropGrip.NONE, cropGripAt(box, 300f, 500f, 40f, true))
    }

    @Test fun bigPicturesLoseOnlyWhatTheyMust() {
        assertEquals(1 to 1f, ImageSource.sampling(4000, 3000, 24_000_000))
        // a long screenshot: 43 million pixels become 24 million, not 11
        val (sample, scale) = ImageSource.sampling(1080, 40_000, 24_000_000)
        assertEquals(1, sample)
        assertEquals(24_000_000.0, 1080.0 * 40_000 * scale * scale, 100_000.0)
        val (step, rest) = ImageSource.sampling(16_000, 12_000, 24_000_000)
        assertEquals(2, step)
        assertTrue(rest > 0.5f && rest <= 1f)
    }
}
