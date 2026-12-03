package ch.opumlabs.opumbrowser.quick.tiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class CalcTest {
    private fun typed(keys: String): String = keys.fold("") { input, key -> Calc.type(input, key) }
    private fun result(input: String): String? = Calc.evaluate(input)?.let { Calc.format(it, Locale.US) }

    @Test
    fun sumsUseDecimals() {
        assertEquals("0.3", result("0.1+0.2"))
        assertEquals("14", result("2+3*4"))
        assertEquals("20", result("(2+3)*4"))
        assertEquals("0.333333333333", result("1/3"))
    }

    @Test
    fun percentWorksLikeAPocketCalculator() {
        assertEquals("220", result("200+10%"))
        assertEquals("180", result("200-10%"))
        assertEquals("20", result("200*10%"))
        assertEquals("0.5", result("50%"))
    }

    @Test
    fun unfinishedInputStillHasAValue() {
        assertEquals("5", result("5+"))
        assertEquals("6", result("2*(1+2"))
        assertNull(result(""))
        assertNull(result("1/0"))
    }

    @Test
    fun typingKeepsTheInputSensible() {
        assertEquals("5*", typed("5+*"))
        assertEquals("1.5", typed("1.5."))
        assertEquals("0.5", typed(".5"))
        assertEquals("5", typed("05"))
        assertEquals("-3", typed("-3"))
        assertEquals("2*(3", typed("2(3"))
        assertEquals("", typed(")"))
    }

    @Test
    fun bracketKeyOpensAndCloses() {
        var input = Calc.bracket("2*")
        input = Calc.type(input, '3')
        input = Calc.bracket(input)
        assertEquals("2*(3)", input)
    }

    @Test
    fun negateWrapsTheLastNumber() {
        assertEquals("5+(-3", Calc.negate("5+3"))
        assertEquals("5+3", Calc.negate("5+(-3"))
        assertEquals("2", result(Calc.negate("5+3")))
    }

    @Test
    fun displayUsesTheLanguagesDecimalMark() {
        assertEquals("1,5 × −2", Calc.display("1.5*-2", Locale.GERMANY))
        assertEquals("1,5", Calc.format(BigDecimal("1.50"), Locale.GERMANY))
        assertEquals("−4", Calc.format(BigDecimal("-4"), Locale.US))
        assertEquals("1E20", Calc.format(BigDecimal("1E20"), Locale.US))
        assertEquals("(-4", Calc.asInput(BigDecimal("-4.0")))
    }

    @Test
    fun historyKeepsTheNewestTen() {
        var raw: String? = null
        for (i in 1..12) raw = Calc.addToHistory(raw, Calc.Entry("$i+1", "${i + 1}"))
        val list = Calc.history(raw)
        assertEquals(10, list.size)
        assertEquals("12+1", list[0].input)
        assertEquals("13", list[0].result)
    }
}
