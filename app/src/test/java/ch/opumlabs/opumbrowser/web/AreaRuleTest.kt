package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The parts of a "Block area" rule, and what the page script reports ([AreaMark]). */
class AreaRuleTest {
    private val css = "div:nth-of-type(2)>p[class=\"ad big\"]"
    private val rule = AreaRule.of(css, listOf("[id=\"main\"]", "[id=\"x\"][class=\"ad big\"]"))

    @Test
    fun keepsTheRuleAndOffersTheOtherAttributes() {
        assertEquals(css, rule.css())
        assertEquals(listOf("div:nth-of-type(2)", "p"), rule.levels.map { it.tag.text })
        assertEquals(listOf("[class=\"ad big\"]" to true, "[id=\"x\"]" to false), rule.levels[1].attrs.map { it.text to it.on })
    }

    @Test
    fun partsCanBeSwitchedAndChanged() {
        val noTag = rule.with(0, -1) { it.copy(on = false) }
        assertEquals("p[class=\"ad big\"]", noTag.css())
        val withId = noTag.with(1, 1) { it.copy(on = true) }.with(1, 0) { it.copy(text = "[class^=\"ad\"]") }
        assertEquals("p[class^=\"ad\"][id=\"x\"]", withId.css())
    }

    @Test
    fun readsTheMarkOfThePage() {
        val json = """{"css":"div>p","attrs":["null","[id=\"x\"]"],"count":3,"alike":4,"similar":false,"smaller":true,"larger":false}"""
        val mark = AreaMark.of(org.json.JSONObject.quote(json))!!
        assertEquals("div>p", mark.css)
        assertEquals(4, mark.alike)
        assertEquals(true, mark.smaller)
        assertNull(AreaMark.of("null"))
        assertNull(AreaMark.of(null))
    }
}
