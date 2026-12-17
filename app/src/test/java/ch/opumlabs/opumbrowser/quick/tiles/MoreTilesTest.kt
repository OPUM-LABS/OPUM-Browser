package ch.opumlabs.opumbrowser.quick.tiles

import ch.opumlabs.opumbrowser.web.filter.WeekCounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

class MoreTilesTest {
    @Test
    fun todoKeepsTasksAndTheirTicks() {
        var list = Todo.add(Todo.add(emptyList(), "Milk"), "  Bread ")
        list = Todo.toggle(list, 0)
        val again = Todo.parse(Todo.format(list))
        assertEquals(listOf("Milk", "Bread"), again.map { it.text })
        assertEquals(listOf(true, false), again.map { it.done })
        assertEquals(listOf("Bread"), Todo.removeDone(again).map { it.text })
        assertEquals(2, Todo.add(again, "   ").size)
    }

    @Test
    fun convertsTime() {
        assertEquals(90.0, Convert.convert(Convert.Kind.TIME, 1.5, "h", "min")!!, 1e-9)
        assertEquals(168.0, Convert.convert(Convert.Kind.TIME, 1.0, "wk", "h")!!, 1e-9)
        assertEquals(365.2425, Convert.convert(Convert.Kind.TIME, 1.0, "yr", "d")!!, 1e-9)
        assertEquals(12.0, Convert.convert(Convert.Kind.TIME, 1.0, "yr", "mo")!!, 1e-9)
        assertEquals(1500.0, Convert.convert(Convert.Kind.TIME, 1.5, "s", "ms")!!, 1e-9)
        assertEquals("h" to "min", Convert.defaults(Convert.Kind.TIME))
        assertEquals(Convert.Kind.TIME, Convert.Kind.of("time"))
        // a large tile picks units whose numbers read well: 3 days as hours / days / weeks, not as milliseconds
        val others = Convert.others(Convert.Kind.TIME, 72.0, "h", "min").map { it.first }
        assertTrue("ms" !in others && "d" in others)
    }

    @Test
    fun convertsUnits() {
        assertEquals(1.609344, Convert.convert(Convert.Kind.LENGTH, 1.0, "mi", "km")!!, 1e-9)
        assertEquals(212.0, Convert.convert(Convert.Kind.TEMPERATURE, 100.0, "°C", "°F")!!, 1e-9)
        assertEquals(0.0, Convert.convert(Convert.Kind.TEMPERATURE, 273.15, "K", "°C")!!, 1e-9)
        assertEquals(100.0, Convert.convert(Convert.Kind.SPEED, 27.777777777777, "m/s", "km/h")!!, 1e-6)
        val rates = mapOf("USD" to 1.1, "CHF" to 0.95)
        assertEquals(1.1, Convert.convert(Convert.Kind.CURRENCY, 1.0, "EUR", "USD", rates)!!, 1e-9)
        assertEquals(1.1 / 0.95, Convert.convert(Convert.Kind.CURRENCY, 1.0, "CHF", "USD", rates)!!, 1e-9)
        assertNull(Convert.convert(Convert.Kind.CURRENCY, 1.0, "EUR", "JPY", rates))
        assertEquals(1.5, Convert.parse("1,5")!!, 0.0)
        assertEquals("1.60934", Convert.format(1.609344, locale = Locale.US))
        assertEquals("1,234.50", Convert.format(1234.5, money = true, locale = Locale.US))
    }

    private fun utc(ms: Long): LocalTime = java.time.Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalTime()

    @Test
    fun sunriseAndSunsetInZurich() {
        // 21 June: about 03:29 and 19:26 UTC
        val day = Sun.day(LocalDate.of(2026, 6, 21), 47.37, 8.54) as Sun.Day.Normal
        assertTrue(utc(day.rise).toString(), Math.abs(utc(day.rise).toSecondOfDay() - LocalTime.of(3, 29).toSecondOfDay()) < 4 * 60)
        assertTrue(utc(day.set).toString(), Math.abs(utc(day.set).toSecondOfDay() - LocalTime.of(19, 26).toSecondOfDay()) < 4 * 60)
    }

    @Test
    fun midnightSunAndPolarNight() {
        assertTrue(Sun.day(LocalDate.of(2026, 6, 21), 69.65, 18.96) is Sun.Day.Up)
        assertTrue(Sun.day(LocalDate.of(2026, 12, 21), 69.65, 18.96) is Sun.Day.Down)
        assertEquals("8:46", daylight((8 * 60 + 46) * 60_000L + 30_000L))
    }

    @Test
    fun weekCountsKeepTheLastDays() {
        val week = WeekCounts.parse("")
        for (d in 1L..10L) week.add(d, blocked = d)
        week.add(10L, cleaned = 3L)
        val again = WeekCounts.parse(week.format())
        val last = again.last(7, 10L)
        assertEquals((4L..10L).toList(), last.map { it.blocked })
        assertEquals(3L, last.last().cleaned)
        assertEquals(0L, again.last(7, 12L).last().blocked)
    }

    @Test
    fun samePageUnderAnotherAddressCountsOnce() {
        val a = TileData.visitKeys("https://en.m.wikipedia.org/wiki/Sony_Interactive_Entertainment", "Sony Interactive Entertainment")
        val b = TileData.visitKeys("https://en.wikipedia.org/wiki/Sony_Interactive_Entertainment#History", null)
        val c = TileData.visitKeys("https://en.wikipedia.org/wiki/SIE", "Sony Interactive Entertainment")
        val other = TileData.visitKeys("https://de.wikipedia.org/wiki/Sony_Interactive_Entertainment", "Sony Interactive Entertainment")
        assertTrue(a.intersect(b.toSet()).isNotEmpty())
        assertTrue(a.intersect(c.toSet()).isNotEmpty())
        assertTrue(a.intersect(other.toSet()).isEmpty())
        assertEquals(TileData.visitKeys("http://www.example.com/", null), TileData.visitKeys("https://example.com", null))
    }

    @Test
    fun timerTimes() {
        assertEquals("4:05", TimerState.format(245_000L))
        assertEquals("1:02:03", TimerState.format(3_723_000L))
        val running = TimerState(mapOf("length" to "60000", "end" to "100000"))
        assertEquals(40_000L, running.remaining(60_000L))
        assertTrue(running.up(100_000L))
        val watch = TimerState(mapOf("since" to "1000", "ran" to "500"))
        assertEquals(2_500L, watch.elapsed(3_000L))
    }
}
