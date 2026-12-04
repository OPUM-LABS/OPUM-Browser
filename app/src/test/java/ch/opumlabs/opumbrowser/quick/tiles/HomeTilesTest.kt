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
    fun fourColumnsOnWideScreens() {
        assertEquals(2, HomeTiles.columns(411))
        assertEquals(4, HomeTiles.columns(891))
        // a large tile takes two of the four columns: it shares its row with small tiles around it
        assertEquals(
            listOf(listOf(1, 2, 3, 4), listOf(5, 6, 7), listOf(8)),
            ids(HomeTiles.rowsOf(listOf(half(1), half(2), half(3), half(4), half(5), full(6), half(7), half(8)), 4)),
        )
    }

    @Test
    fun largeTilesOnWideScreens() {
        // two large tiles fill a row; a large tile that does not fit after three small ones starts the next row
        assertEquals(listOf(listOf(1, 2), listOf(3)), ids(HomeTiles.rowsOf(listOf(full(1), full(2), half(3)), 4)))
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5)),
            ids(HomeTiles.rowsOf(listOf(half(1), half(2), half(3), full(4), full(5)), 4)),
        )
        assertEquals(2, HomeTiles.span(full(1), 4))
        assertEquals(2, HomeTiles.span(full(1), 2))
        assertEquals(1, HomeTiles.span(half(1), 4))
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
    fun placesWithTheSameLabelAreListedOnce() {
        val town = TileData.Place("Zermatt", "Zermatt, Valais, Switzerland", 46.02, 7.75)
        val heliport = TileData.Place("Zermatt", "Zermatt, Valais, Switzerland", 46.03, 7.75)
        val other = TileData.Place("Zermatt", "Zermatt, Bern, Switzerland", 46.9, 7.4)
        assertEquals(listOf(town, other), TileData.distinctPlaces(listOf(town, heliport, other)))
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

    @Test
    fun cryptoPricesKeepTheChosenOrder() {
        val text = """{"ethereum":{"chf":1407.23,"chf_24h_change":-1.02},"bitcoin":{"chf":50225,"chf_24h_change":1.6},"solana":{"usd":1}}"""
        val prices = TileData.parseCrypto(text, listOf("bitcoin", "ethereum", "solana"), "CHF")!!
        assertEquals(listOf("BTC", "ETH"), prices.map { it.coin.symbol })
        assertEquals(50225.0, prices[0].value, 0.001)
        assertEquals(-1.02, prices[1].change!!, 0.001)
        assertNull(TileData.parseCrypto("not json", listOf("bitcoin"), "CHF"))
    }

    @Test
    fun onThisDayReadsYearTextAndArticle() {
        val text = """{"selected":[{"text":"Ein Selbst­mord","year":2001,"pages":[{"content_urls":{"mobile":{"page":"https://de.wikipedia.org/wiki/X"}}}]},{"text":"","year":1}]}"""
        val events = TileData.parseWikipedia(text)
        assertEquals(1, events.size)
        assertEquals(2001, events[0].year)
        assertEquals("Ein Selbstmord", events[0].text)
        assertEquals("https://de.wikipedia.org/wiki/X", events[0].url)
        assertTrue(TileData.parseWikipedia("{}").isEmpty())
        // the main page's photo is not on the tile
        val pictured = """{"selected":[{"text":"Benazir Bhutto (pictured) took office","year":1988}]}"""
        assertEquals("Benazir Bhutto took office", TileData.parseWikipedia(pictured)[0].text)
    }

    @Test
    fun clockCitiesRoundTrip() {
        val cities = listOf(TileData.City("Tokyo", "Asia/Tokyo"), TileData.City("New|York", "America/New_York"))
        val back = TileData.cities(TileData.formatCities(cities))
        assertEquals(listOf("Tokyo", "New York"), back.map { it.name })
        assertEquals(listOf("Asia/Tokyo", "America/New_York"), back.map { it.zone })
        // an unknown zone and broken lines are left out
        assertTrue(TileData.cities("Nowhere|Mars/Base\nno zone\n").isEmpty())
        assertTrue(TileData.cities(null).isEmpty())
    }

    @Test
    fun translateLinkCarriesTheText() {
        assertEquals("https://www.deepl.com/translator#en/de/a%20b%20%5C%2F%20c", TileData.translateUrl(" a b / c ", "de"))
        // the source named differs from the target (DeepL detects the real one)
        assertTrue(TileData.translateUrl("x", "en").startsWith("https://www.deepl.com/translator#de/en/"))
    }

    @Test
    fun dailyPictureInAScreenSizeWithoutTracking() {
        val feed = """{"image":{"thumbnail":{"source":"https://thumb.wikimedia.org/c/thumb/4/47/F.jpg/960px-F.jpg?utm_source=x"},"image":{"source":"https://upload.wikimedia.org/c/4/47/F.jpg?utm_source=x","width":5221,"height":3480}}}"""
        // a 3:2 picture must be 3600 wide to fill a 2400 high portrait screen
        assertEquals("https://thumb.wikimedia.org/c/thumb/4/47/F.jpg/3840px-F.jpg", ch.opumlabs.opumbrowser.quick.DailyPicture.pictureUrl(feed, 2400, 3840))
        assertEquals("https://thumb.wikimedia.org/c/thumb/4/47/F.jpg/1920px-F.jpg", ch.opumlabs.opumbrowser.quick.DailyPicture.pictureUrl(feed, 2400, 1920))
        val small = feed.replace("5221", "1500").replace("3480", "1000")
        assertEquals("https://upload.wikimedia.org/c/4/47/F.jpg", ch.opumlabs.opumbrowser.quick.DailyPicture.pictureUrl(small, 2400, 3840))
        assertNull(ch.opumlabs.opumbrowser.quick.DailyPicture.pictureUrl("{}", 2400, 3840))
    }

    @Test
    fun bingPictureAddress() {
        val archive = """{"images":[{"url":"/th?id=OHR.Cliffs_ROW90_1920x1080.jpg&rf=x&pid=hp","urlbase":"/th?id=OHR.Cliffs_ROW90"}]}"""
        assertEquals("https://www.bing.com/th?id=OHR.Cliffs_ROW90", ch.opumlabs.opumbrowser.quick.DailyPicture.bingBase(archive))
        // only a path on Bing itself, never another host
        assertNull(ch.opumlabs.opumbrowser.quick.DailyPicture.bingBase("""{"images":[{"urlbase":"//evil.example/x"}]}"""))
        assertNull(ch.opumlabs.opumbrowser.quick.DailyPicture.bingBase("{}"))
        assertNull(ch.opumlabs.opumbrowser.quick.DailyPicture.bingBase("not json"))
    }
}
