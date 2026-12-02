package ch.opumlabs.opumbrowser.quick.tiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTilesTest {
    private fun half(id: Int, type: TileType = TileType.WEATHER) = HomeTile(id, type, full = false)
    private fun full(id: Int, type: TileType = TileType.WEATHER) = HomeTile(id, type, full = true)
    private fun ids(rows: List<List<HomeTile>>) = rows.map { row -> row.map { it.id } }

    @Test
    fun twoHalvesShareARow() {
        assertEquals(listOf(listOf(1, 2), listOf(3)), ids(HomeTiles.rowsOf(listOf(half(1), half(2), half(3)))))
    }

    @Test
    fun aHalfBeforeAFullKeepsItsOwnRow() {
        // the order stays as the user set it: the half tile is not moved past the full one to find a partner
        assertEquals(
            listOf(listOf(1), listOf(2), listOf(3, 4)),
            ids(HomeTiles.rowsOf(listOf(half(1), full(2), half(3), half(4)))),
        )
    }

    @Test
    fun noTilesNoRows() {
        assertTrue(HomeTiles.rowsOf(emptyList()).isEmpty())
    }

    @Test
    fun formatAndParseKeepEverything() {
        val list = listOf(
            HomeTile(3, TileType.WEATHER, true, mapOf("name" to "Zürich", "lat" to "47.37", "lon" to "8.54", "unit" to "c")),
            HomeTile(5, TileType.TRACKERS, false),
            HomeTile(7, TileType.RATES, false, mapOf("base" to "CHF", "to" to "EUR,USD")),
            HomeTile(8, TileType.RECENT, true),
        )
        assertEquals(list, HomeTiles.parse(HomeTiles.format(list)))
    }

    @Test
    fun emptyListIsEmptyText() {
        assertEquals("", HomeTiles.format(emptyList()))
        assertTrue(HomeTiles.parse("").isEmpty())
    }

    @Test
    fun parseSkipsUnknownAndBrokenEntries() {
        // a tile kind from a newer version, and a damaged entry, are left out; the rest stays
        val raw = """[{"id":1,"type":"stocks"},5,{"id":2,"type":"trackers","full":true}]"""
        assertEquals(listOf(HomeTile(2, TileType.TRACKERS, true)), HomeTiles.parse(raw))
        assertTrue(HomeTiles.parse("not json").isEmpty())
    }

    @Test
    fun weatherAnswerIsRead() {
        val text = """{"current":{"temperature_2m":2.4,"weather_code":2},
            "daily":{"time":["2026-12-02","2026-12-03"],"weather_code":[2,45],
            "temperature_2m_max":[7.1,4.0],"temperature_2m_min":[2.0,-1.2]}}"""
        val w = TileData.parseWeather(text, false, 42L)
        assertNotNull(w)
        w!!
        assertEquals(2.4, w.now, 0.0)
        assertEquals(2, w.code)
        assertEquals(2, w.days.size)
        assertEquals("2026-12-03", w.days[1].date)
        assertEquals(45, w.days[1].code)
        assertEquals(-1.2, w.days[1].min, 0.0)
        assertEquals(42L, w.at)
        assertTrue(w.day) // answers cached before is_day was asked count as day
        val night = TileData.parseWeather(text.replace("\"weather_code\":2}", "\"weather_code\":2,\"is_day\":0}"), false, 0L)
        assertEquals(false, night!!.day)
        assertNull(TileData.parseWeather("{}", false, 0L))
    }

    @Test
    fun ratesAnswerIsRead() {
        val r = TileData.parseRates("""{"base":"CHF","date":"2026-12-02","rates":{"EUR":1.0842,"GBP":0.9041}}""", "CHF", 1L)
        assertNotNull(r)
        assertEquals("2026-12-02", r!!.date)
        assertEquals(listOf("EUR", "GBP"), r.rates.keys.toList())
        assertEquals(1.0842, r.rates.getValue("EUR"), 0.0)
        assertNull(TileData.parseRates("{}", "CHF", 1L))
    }

    @Test
    fun umlautsForSearch() {
        assertEquals("Zürich", TileData.umlautSpelling("Zuerich"))
        assertEquals("Köln", TileData.umlautSpelling("Koeln"))
        assertEquals("Ägypten", TileData.umlautSpelling("Aegypten"))
        assertEquals("Bern", TileData.umlautSpelling("Bern"))
    }

    @Test
    fun skyFollowsTheWeather() {
        assertEquals(TileData.Sky.SUN, TileData.sky(0, true))
        assertEquals(TileData.Sky.PARTLY, TileData.sky(2, true))
        assertEquals(TileData.Sky.CLOUD, TileData.sky(45, true))
        assertEquals(TileData.Sky.RAIN, TileData.sky(81, true))
        assertEquals(TileData.Sky.SNOW, TileData.sky(73, true))
        assertEquals(TileData.Sky.STORM, TileData.sky(95, true))
        // dry skies turn to night after sunset; rain, snow and storms keep their colour
        assertEquals(TileData.Sky.NIGHT, TileData.sky(0, false))
        assertEquals(TileData.Sky.NIGHT, TileData.sky(3, false))
        assertEquals(TileData.Sky.RAIN, TileData.sky(61, false))
    }
}
