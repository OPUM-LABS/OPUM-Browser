package ch.opumlabs.opumbrowser.quick.tiles

import android.content.Context
import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.web.filter.PageStats
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * What the start-page tiles show, and where it comes from (2026-12-02). Online sources need no key or account and
 * get no more than the request itself (a neutral client name, no cookies): weather and place search from Open-Meteo,
 * exchange rates from Frankfurter (the European Central Bank's daily rates), "on this day" from Wikipedia, coin prices
 * from CoinGecko, headlines from the feed the user picked. Answers are kept in memory and in a small
 * file in the cache folder, so the start page shows the last values at once and asks again only when they are old
 * ([WEATHER_MAX_AGE], [RATES_MAX_AGE]). The other tiles read the app's own data. Blocking: call off the main thread.
 */
object TileData {
    const val WEATHER_MAX_AGE = 30 * 60 * 1000L
    const val RATES_MAX_AGE = 6 * 60 * 60 * 1000L
    const val CRYPTO_MAX_AGE = 10 * 60 * 1000L
    const val FEED_MAX_AGE = 30 * 60 * 1000L
    private const val DAY_MAX_AGE = 12 * 60 * 60 * 1000L
    private const val AGENT = "OPUM Browser"
    private const val CACHE_FILE = "home_tiles.json"

    private class Entry(val at: Long, val text: String)

    private val cache = HashMap<String, Entry>()
    private var cacheRead = false

    // ---- weather ----

    class Day(val date: String, val code: Int, val max: Double, val min: Double)
    /** [day] = the sun is up at the place (Open-Meteo's is_day; true for answers cached before it was asked). */
    class Weather(val now: Double, val code: Int, val days: List<Day>, val fahrenheit: Boolean, val at: Long, val day: Boolean = true)

    /** The sky in a few moods, for the weather tile's colour. */
    enum class Sky { SUN, PARTLY, CLOUD, RAIN, SNOW, STORM, NIGHT }

    /** The mood of a WMO weather code; a dry sky after sunset is [Sky.NIGHT]. */
    fun sky(code: Int, day: Boolean): Sky = when (code) {
        in 51..67, in 80..82 -> Sky.RAIN
        in 71..77, 85, 86 -> Sky.SNOW
        in 95..99 -> Sky.STORM
        else -> when {
            !day -> Sky.NIGHT
            code == 0 -> Sky.SUN
            code == 3 || code == 45 || code == 48 -> Sky.CLOUD
            else -> Sky.PARTLY
        }
    }

    /** A place from the place search; [label] adds region and country, [zone] is its time zone ("Europe/Zurich"). */
    class Place(val name: String, val label: String, val lat: Double, val lon: Double, val zone: String = "")

    /** Places matching [query] (at most 8), named in the app's language; empty when offline or nothing matches. */
    fun searchPlaces(query: String): List<Place> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val found = findPlaces(q)
        if (found.isNotEmpty()) return found
        // "Zuerich", "Koeln": the search knows only the umlaut spelling
        val umlauts = umlautSpelling(q)
        return if (umlauts != q) findPlaces(umlauts) else found
    }

    /** "ae", "oe", "ue" written for "ä", "ö", "ü" (keyboards without umlauts), keeping the case of the first letter. */
    internal fun umlautSpelling(text: String): String =
        text.replace("ae", "ä").replace("oe", "ö").replace("ue", "ü")
            .replace("Ae", "Ä").replace("Oe", "Ö").replace("Ue", "Ü")

    private fun findPlaces(q: String): List<Place> {
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        val text = get(
            "https://geocoding-api.open-meteo.com/v1/search?name=${enc(q)}&count=8&language=${enc(lang)}&format=json"
        ) ?: return emptyList()
        val out = ArrayList<Place>()
        try {
            val results = JSONObject(text).optJSONArray("results") ?: return emptyList()
            for (i in 0 until results.length()) {
                val r = results.optJSONObject(i) ?: continue
                val name = r.optString("name").ifEmpty { continue }
                val parts = listOf(name, r.optString("admin1"), r.optString("country")).filter { it.isNotEmpty() }.distinct()
                out.add(Place(name, parts.joinToString(", "), r.optDouble("latitude"), r.optDouble("longitude"), r.optString("timezone")))
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.searchPlaces", e)
        }
        return distinctPlaces(out)
    }

    /**
     * One place per label, the first (the search ranks the town first): "Zermatt" also brought its heliport, listed as
     * "Zermatt, Valais, Switzerland" a second time (2026-12-03).
     */
    internal fun distinctPlaces(list: List<Place>): List<Place> = list.distinctBy { it.label }

    /** Whether temperatures should be in °F where the user did not choose (the few countries that use them). */
    fun fahrenheitByDefault(): Boolean = Locale.getDefault().country in setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")

    /** The forecast for the place already in memory, even when old; null before the first answer (or before the cache file was read). */
    fun cachedWeather(lat: String, lon: String, fahrenheit: Boolean): Weather? =
        peek(weatherKey(lat, lon, fahrenheit))?.let { parseWeather(it.text, fahrenheit, it.at) }

    /** The forecast for the place: the cached one while it is fresh, else asked anew (the cached one when offline). */
    fun weather(context: Context, lat: String, lon: String, fahrenheit: Boolean, force: Boolean = false): Weather? {
        val key = weatherKey(lat, lon, fahrenheit)
        val old = cached(context, key)
        if (!force && old != null && System.currentTimeMillis() - old.at < WEATHER_MAX_AGE) {
            // a forecast stored before the tile asked for more days is read again at once
            val kept = parseWeather(old.text, fahrenheit, old.at)
            if (kept != null && kept.days.size >= FORECAST_DAYS) return kept
        }
        val unit = if (fahrenheit) "&temperature_unit=fahrenheit" else ""
        val text = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${enc(lat)}&longitude=${enc(lon)}" +
                "&current=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=$FORECAST_DAYS$unit"
        )
        val weather = text?.let { parseWeather(it, fahrenheit, System.currentTimeMillis()) }
        if (weather != null) store(context, key, text)
        return weather ?: old?.let { parseWeather(it.text, fahrenheit, it.at) }
    }

    /** Today and the next days a large tile can show (owner, 2026-12-04: as many as fit). */
    const val FORECAST_DAYS = 8

    private fun weatherKey(lat: String, lon: String, fahrenheit: Boolean) = "w:$lat,$lon,${if (fahrenheit) "f" else "c"}"

    internal fun parseWeather(text: String, fahrenheit: Boolean, at: Long): Weather? = try {
        val o = JSONObject(text)
        val current = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        val times = daily.getJSONArray("time")
        val codes = daily.getJSONArray("weather_code")
        val max = daily.getJSONArray("temperature_2m_max")
        val min = daily.getJSONArray("temperature_2m_min")
        val days = (0 until times.length()).map { Day(times.getString(it), codes.optInt(it), max.optDouble(it), min.optDouble(it)) }
        Weather(current.getDouble("temperature_2m"), current.optInt("weather_code"), days, fahrenheit, at, current.optInt("is_day", 1) != 0)
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseWeather", e)
        null
    }

    /** A picture for a WMO weather code (as used by Open-Meteo). */
    fun weatherSymbol(code: Int, day: Boolean = true): String = when (code) {
        // a clear or nearly clear night shows the moon
        0 -> if (day) "☀️" else "🌙"
        1 -> if (day) "⛅" else "🌙"
        2 -> "⛅"
        // fog too: Android's fog emoji is drawn on a pale square that looks like a white box on the tile
        3, 45, 48 -> "☁️"
        in 51..57, in 80..82 -> "🌦️"
        in 61..67 -> "🌧️"
        in 71..77, 85, 86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌡️"
    }

    /** A short name for a WMO weather code. */
    fun weatherText(code: Int): Int = when (code) {
        0 -> ch.opumlabs.opumbrowser.R.string.weather_clear
        1, 2 -> ch.opumlabs.opumbrowser.R.string.weather_partly
        3 -> ch.opumlabs.opumbrowser.R.string.weather_cloudy
        45, 48 -> ch.opumlabs.opumbrowser.R.string.weather_fog
        in 51..57 -> ch.opumlabs.opumbrowser.R.string.weather_drizzle
        in 61..67, in 80..82 -> ch.opumlabs.opumbrowser.R.string.weather_rain
        in 71..77, 85, 86 -> ch.opumlabs.opumbrowser.R.string.weather_snow
        in 95..99 -> ch.opumlabs.opumbrowser.R.string.weather_storm
        else -> ch.opumlabs.opumbrowser.R.string.tile_weather
    }

    // ---- exchange rates ----

    class Rates(val base: String, val date: String, val rates: Map<String, Double>, val at: Long)

    /** Currencies the European Central Bank publishes rates for (Frankfurter's list), used when offline. */
    val CURRENCIES = listOf(
        "AUD", "BRL", "CAD", "CHF", "CNY", "CZK", "DKK", "EUR", "GBP", "HKD", "HUF", "IDR", "ILS", "INR", "ISK",
        "JPY", "KRW", "MXN", "MYR", "NOK", "NZD", "PHP", "PLN", "RON", "SEK", "SGD", "THB", "TRY", "USD", "ZAR",
    )

    /** The base currency for a new rates tile: the one of the phone's region when it has rates, else the euro. */
    fun defaultBase(): String {
        val code = try { java.util.Currency.getInstance(Locale.getDefault()).currencyCode } catch (_: Exception) { null }
        return if (code != null && code in CURRENCIES) code else "EUR"
    }

    /** Up to three currencies to show next to [base]. */
    fun defaultTargets(base: String): List<String> = listOf("EUR", "USD", "GBP", "CHF").filter { it != base }.take(3)

    fun cachedRates(base: String, targets: List<String>): Rates? =
        peek(ratesKey(base, targets))?.let { parseRates(it.text, base, it.at) }

    fun rates(context: Context, base: String, targets: List<String>, force: Boolean = false): Rates? {
        if (targets.isEmpty()) return null
        val key = ratesKey(base, targets)
        val old = cached(context, key)
        if (!force && old != null && System.currentTimeMillis() - old.at < RATES_MAX_AGE) return parseRates(old.text, base, old.at)
        val text = get("https://api.frankfurter.dev/v1/latest?base=${enc(base)}&symbols=${enc(targets.joinToString(","))}")
        val rates = text?.let { parseRates(it, base, System.currentTimeMillis()) }
        if (rates != null) store(context, key, text)
        return rates ?: old?.let { parseRates(it.text, base, it.at) }
    }

    private fun ratesKey(base: String, targets: List<String>) = "r:$base:${targets.joinToString(",")}"

    internal fun parseRates(text: String, base: String, at: Long): Rates? = try {
        val o = JSONObject(text)
        val r = o.getJSONObject("rates")
        val map = LinkedHashMap<String, Double>()
        for (k in r.keys()) map[k] = r.getDouble(k)
        Rates(base, o.optString("date"), map, at)
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseRates", e)
        null
    }

    // ---- coin prices ----

    /** A coin CoinGecko knows by [id], shown as [symbol]. */
    class Coin(val id: String, val symbol: String)

    val COINS = listOf(
        Coin("bitcoin", "BTC"), Coin("ethereum", "ETH"), Coin("solana", "SOL"), Coin("ripple", "XRP"),
        Coin("cardano", "ADA"), Coin("dogecoin", "DOGE"), Coin("litecoin", "LTC"), Coin("polkadot", "DOT"),
        Coin("monero", "XMR"), Coin("tron", "TRX"),
    )

    /** Currencies coin prices can be shown in (CoinGecko's names, upper case here). */
    val COIN_CURRENCIES = listOf("USD", "EUR", "CHF", "GBP", "JPY", "CAD", "AUD", "SEK", "NOK", "DKK", "PLN", "CZK", "BRL", "INR", "KRW", "CNY")

    fun defaultCoinCurrency(): String = defaultBase().takeIf { it in COIN_CURRENCIES } ?: "USD"

    /** A coin's price and its change over the last day in percent (null when unknown). */
    class Price(val coin: Coin, val value: Double, val change: Double?)

    fun cachedCrypto(coins: List<String>, currency: String): List<Price>? =
        peek(cryptoKey(currency))?.let { parseCrypto(it.text, coins, currency) }?.takeIf { it.isNotEmpty() }

    /**
     * Prices of [coins] in [currency]. One request asks for all [COINS] at once (2026-12-05): CoinGecko's free API
     * allows only a few requests a minute and answered "too many" while the coins of a tile were being changed, each
     * choice being a request of its own; now a change is served from the answer already there.
     */
    fun crypto(context: Context, coins: List<String>, currency: String): List<Price>? {
        if (coins.isEmpty()) return null
        val key = cryptoKey(currency)
        val old = cached(context, key)
        val oldPrices = old?.let { parseCrypto(it.text, coins, currency) }?.takeIf { it.size == coins.size }
        if (oldPrices != null && System.currentTimeMillis() - old.at < CRYPTO_MAX_AGE) return oldPrices
        val cur = currency.lowercase(Locale.ROOT)
        val ids = (COINS.map { it.id } + coins).distinct()
        val text = get("https://api.coingecko.com/api/v3/simple/price?ids=${enc(ids.joinToString(","))}&vs_currencies=${enc(cur)}&include_24hr_change=true")
        val prices = text?.let { parseCrypto(it, coins, currency) }?.takeIf { it.isNotEmpty() }
        if (prices != null) store(context, key, text)
        return prices ?: old?.let { parseCrypto(it.text, coins, currency) }?.takeIf { it.isNotEmpty() }
    }

    /** Waits before trying again after a failed request (CoinGecko lets a minute pass after "too many"). */
    const val CRYPTO_RETRY = 70 * 1000L

    private fun cryptoKey(currency: String) = "c:$currency"

    internal fun parseCrypto(text: String, coins: List<String>, currency: String): List<Price>? = try {
        val o = JSONObject(text)
        val cur = currency.lowercase(Locale.ROOT)
        coins.mapNotNull { id ->
            val c = o.optJSONObject(id) ?: return@mapNotNull null
            if (!c.has(cur)) return@mapNotNull null
            val coin = COINS.firstOrNull { it.id == id } ?: Coin(id, id.uppercase(Locale.ROOT))
            Price(coin, c.getDouble(cur), if (c.has("${cur}_24h_change")) c.optDouble("${cur}_24h_change") else null)
        }
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseCrypto", e)
        null
    }

    // ---- on this day ----

    /** Something that happened on this day in [year]; [url] is its article. */
    class Event(val year: Int, val text: String, val url: String?)

    /** Today's events in the app's language (English where that Wikipedia has none); null when offline. */
    fun onThisDay(context: Context): List<Event>? {
        val today = java.time.LocalDate.now()
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        for (l in listOf(lang, "en").distinct()) {
            val key = "d:$l:$today"
            val old = cached(context, key)
            if (old != null && System.currentTimeMillis() - old.at < DAY_MAX_AGE) return parseEvents(old.text)
            val url = "https://$l.wikipedia.org/api/rest_v1/feed/onthisday/selected/%02d/%02d".format(Locale.ROOT, today.monthValue, today.dayOfMonth)
            val text = get(url, 1024 * 1024) ?: continue
            val events = parseWikipedia(text)
            if (events.isEmpty()) continue
            // only what the tile needs goes into the cache
            store(context, key, formatEvents(events))
            return events
        }
        return null
    }

    /** Today's events already in memory. */
    fun cachedOnThisDay(): List<Event>? {
        val today = java.time.LocalDate.now()
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        return listOf(lang, "en").firstNotNullOfOrNull { peek("d:$it:$today") }?.let { parseEvents(it.text) }
    }

    internal fun parseWikipedia(text: String): List<Event> = try {
        val list = JSONObject(text).optJSONArray("selected") ?: JSONArray()
        (0 until list.length()).mapNotNull { i ->
            val e = list.optJSONObject(i) ?: return@mapNotNull null
            // soft hyphens and the like make the line break oddly in a small tile
            val t = e.optString("text").replace("\u00AD", "").replace(PICTURED, "").trim().ifEmpty { return@mapNotNull null }
            val page = e.optJSONArray("pages")?.optJSONObject(0)
            val url = page?.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")?.takeIf { it.startsWith("https://") }
            Event(e.optInt("year"), t, url)
        }
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseWikipedia", e)
        emptyList()
    }

    /** "(pictured)" and its translations point at Wikipedia's main-page photo, which the tile does not show. */
    private val PICTURED = Regex(
        "\\s*\\((?:pictured|im Bild|abgebildet|sur la photo|en photo|illustration|nella foto|in foto|en la imagen|en la foto|" +
            "na foto|na imagem|на фото|на снимке|на изображении|на світлині|resimde|na zdjęciu|képen)[^)]*\\)",
    )

    private fun formatEvents(events: List<Event>): String {
        val array = JSONArray()
        for (e in events) array.put(JSONObject().put("y", e.year).put("t", e.text).put("u", e.url ?: ""))
        return array.toString()
    }

    private fun parseEvents(text: String): List<Event>? = try {
        val array = JSONArray(text)
        (0 until array.length()).map { i -> array.getJSONObject(i).let { Event(it.getInt("y"), it.getString("t").replace(PICTURED, ""), it.optString("u").ifEmpty { null }) } }
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseEvents", e)
        null
    }

    // ---- a feed's headlines ----

    /** [time]: when it was published (0 = unknown or read before 2026-12-03). */
    class Headline(val title: String, val url: String, val time: Long = 0L)

    /** Headlines kept per feed: the tile shows 2 or 3, its big view all of them. */
    const val FEED_KEPT = 15

    fun cachedHeadlines(feed: String): List<Headline>? = peek("f:$feed")?.let { parseHeadlines(it.text) }

    /** The feed's own name from its last reading (kept with the headlines), null before. */
    fun feedName(feed: String): String? = peek("fn:$feed")?.text

    /** The newest articles of [feed] (read with the RSS reader), the cached ones while fresh or when offline. */
    fun headlines(context: Context, feed: String): List<Headline>? {
        val key = "f:$feed"
        val old = cached(context, key)
        if (old != null && System.currentTimeMillis() - old.at < FEED_MAX_AGE) return parseHeadlines(old.text)
        val items = ch.opumlabs.opumbrowser.quick.RssFeeds.readOne(context, feed)
        val fresh = items?.mapNotNull { item -> item.path?.let { Headline(item.label ?: return@mapNotNull null, it, item.time) } }?.take(FEED_KEPT)
        if (fresh != null) {
            val array = JSONArray()
            for (h in fresh) array.put(JSONObject().put("t", h.title).put("u", h.url).put("d", h.time))
            store(context, key, array.toString())
            // the reader knows the feed's name now
            val name = ch.opumlabs.opumbrowser.quick.RssFeeds.titleOf(feed)
            if (name != feedName(feed)) store(context, "fn:$feed", name)
            return fresh
        }
        return old?.let { parseHeadlines(it.text) }
    }

    private fun parseHeadlines(text: String): List<Headline>? = try {
        val array = JSONArray(text)
        (0 until array.length()).map { i -> array.getJSONObject(i).let { Headline(it.getString("t"), it.getString("u"), it.optLong("d")) } }
    } catch (e: Exception) {
        AppLog.skipped("TileData.parseHeadlines", e)
        null
    }

    // ---- translate ----

    /** Languages DeepL translates into. */
    val DEEPL_LANGUAGES = listOf(
        "ar", "bg", "cs", "da", "de", "el", "en", "es", "et", "fi", "fr", "hu", "id", "it", "ja", "ko", "lt", "lv",
        "nb", "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sv", "tr", "uk", "zh",
    )

    /** The app's language when DeepL has it, else English. */
    fun defaultTranslateTo(): String {
        val lang = Locale.getDefault().language.let { if (it == "no") "nb" else it }
        return if (lang in DEEPL_LANGUAGES) lang else "en"
    }

    /**
     * DeepL's page with [text] to translate into [to] (it reads the text after the "#", which is not sent to the server).
     * DeepL no longer takes "auto" as the source there (the text stays empty, 2026-12-02); with any source language it
     * fills the text and still detects the real one, so the link names one that differs from the target.
     */
    internal fun translateUrl(text: String, to: String): String =
        "https://www.deepl.com/translator#${if (to == "en") "de" else "en"}/$to/" +
            URLEncoder.encode(text.trim().replace("/", "\\/"), "UTF-8").replace("+", "%20")

    // ---- world clock ----

    /** A city of the world clock: its name and time zone. */
    class City(val name: String, val zone: String)

    /** The clock's cities from its setting: a line "name|zone" each; unknown zones are left out. */
    internal fun cities(raw: String?): List<City> = raw.orEmpty().split('\n').mapNotNull { line ->
        val name = line.substringBeforeLast('|', "").trim()
        val zone = line.substringAfterLast('|').trim()
        if (name.isEmpty() || zone.isEmpty() || !zoneKnown(zone)) null else City(name, zone)
    }

    internal fun formatCities(list: List<City>): String = list.joinToString("\n") { "${it.name.replace('|', ' ')}|${it.zone}" }

    private fun zoneKnown(zone: String): Boolean = try { java.time.ZoneId.of(zone); true } catch (_: Exception) { false }

    // ---- the app's own data ----

    class Visit(val title: String, val url: String, val icon: Bitmap?, val time: Long = 0L)

    /**
     * The last pages visited in the space in use (one per address), with the rules of the history setting: nothing
     * when history is off, in incognito only what this incognito session saved, nothing older than the history keeps.
     */
    /**
     * What makes two history rows the same page for "Continue reading": the address without scheme, "www."/"m.",
     * the #part and a closing "/", and the title on that site (a redirect keeps the title, not the address).
     */
    internal fun visitKeys(url: String, title: String?): List<String> {
        val bare = url.substringBefore('#').substringAfter("://").trimEnd('/')
        val host = bare.substringBefore('/').lowercase().removePrefix("www.").removePrefix("m.").replace(".m.", ".")
        val page = host + bare.drop(bare.substringBefore('/').length)
        return if (title.isNullOrBlank()) listOf(page) else listOf(page, host + "\u0000" + title.trim())
    }

    fun recentVisits(context: Context, count: Int): List<Visit> {
        if (BrowserSettings.historyTime.value == 0) return emptyList()
        if (SyncSettings.secretMode.value && SecretSettings.secretHist.value == 0L) return emptyList()
        var since = 0L
        if (BrowserSettings.historyTime.value != -1) {
            since = System.currentTimeMillis() - BrowserSettings.historyTime.value * 86400000L
            if (SyncSettings.secretMode.value && SecretSettings.secretHist.value > since) since = SecretSettings.secretHist.value
        }
        val out = ArrayList<Visit>()
        val seen = HashSet<String>()
        try {
            DbUtil.query(
                DbBookHistory.get(context).writableDatabase, "DbBookHistory_table", arrayOf("_path", "_title", "_time"),
                "_secret=? AND _time>?", arrayOf(Workspaces.dataKey(), since.toString()), "_time DESC",
            )?.use {
                val path = it.getColumnIndex("_path")
                val title = it.getColumnIndex("_title")
                val time = it.getColumnIndex("_time")
                while (it.moveToNext() && out.size < count) {
                    val url = it.getString(path)
                    if (!android.webkit.URLUtil.isNetworkUrl(url)) continue
                    val name = it.getString(title)?.takeIf { t -> t.isNotBlank() }
                    // one page once, also under another address of it (mobile host, #section, a redirect: same title)
                    val keys = visitKeys(url, name)
                    if (keys.any { k -> k in seen }) continue
                    seen.addAll(keys)
                    val host = UrlUtil.shortHostOf(url)
                    val icon = if (host.isNullOrEmpty()) null else try { DbBookIcon.iconOf(context, host) } catch (_: Exception) { null }
                    out.add(Visit(name ?: host ?: url, url, icon, it.getLong(time)))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.recentVisits", e)
        }
        return out
    }

    /** A finished download: [id] is its row, for the downloads list to show it. */
    class Download(val id: Long, val name: String, val size: Long, val time: Long)

    /**
     * The last finished downloads of the space in use, with the rules of the downloads list (incognito sees only its
     * own). [pages]: only web pages saved for reading offline (".mht", the "Saved pages" tile, 2026-12-03).
     */
    fun latestDownloads(context: Context, count: Int, pages: Boolean = false): List<Download> {
        val secret = SyncSettings.secretMode.value
        if (secret && SecretSettings.secretDown.value == 0L) return emptyList()
        val since = if (secret) SecretSettings.secretDown.value else 0L
        val out = ArrayList<Download>()
        try {
            DbUtil.query(
                ch.opumlabs.opumbrowser.db.book.DbBookDown.get(context).writableDatabase, "DbBookDown_table",
                arrayOf("_id", "_name", "_path", "_size", "_time"),
                "_secret=? AND _time>? AND _status=?", arrayOf(Workspaces.dataKey(), since.toString(), ch.opumlabs.opumbrowser.down.DownStatus.DONE.toString()),
                "_time DESC",
            )?.use {
                while (it.moveToNext() && out.size < count) {
                    val path = it.getString(2)
                    val name = it.getString(1)?.takeIf { n -> n.isNotBlank() } ?: path?.substringAfterLast('/')?.takeIf { n -> n.isNotBlank() } ?: continue
                    if (pages && !isSavedPage(name, path)) continue
                    out.add(Download(it.getLong(0), name, it.getLong(3), it.getLong(4)))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.latestDownloads", e)
        }
        return out
    }

    /** A web page saved for reading offline (OPUM saves them as MHTML). */
    internal fun isSavedPage(name: String?, path: String?): Boolean =
        name.orEmpty().endsWith(".mht", ignoreCase = true) || path.orEmpty().endsWith(".mht", ignoreCase = true)

    /** A saved page's name without ".mht". */
    fun pageTitle(name: String): String = name.removeSuffix(".mht").removeSuffix(".MHT")

    /** Requests the web filter blocked today and since install. */
    fun blocked(context: Context): Pair<Long, Long> = PageStats.blockedToday(context) to PageStats.totalBlocked(context)

    // ---- network and cache ----

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

    private fun get(url: String, max: Int = 256 * 1024): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", AGENT)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != 200) return null
            conn.inputStream.use { input -> input.readBytes().takeIf { it.size < max }?.toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            AppLog.skipped("TileData.get", e)
            null
        } finally {
            conn?.disconnect()
        }
    }

    /** What is already in memory, without reading the file: for drawing on the main thread (StrictMode). */
    private fun peek(key: String): Entry? = synchronized(cache) { cache[key] }

    private fun cached(context: Context, key: String): Entry? = synchronized(cache) {
        readCache(context)
        cache[key]
    }

    private fun store(context: Context, key: String, text: String) {
        synchronized(cache) {
            readCache(context)
            cache[key] = Entry(System.currentTimeMillis(), text)
            try {
                val array = JSONArray()
                for ((k, e) in cache) array.put(JSONObject().put("k", k).put("at", e.at).put("t", e.text))
                File(context.cacheDir, CACHE_FILE).writeText(array.toString())
            } catch (e: Exception) {
                AppLog.skipped("TileData.store", e)
            }
        }
    }

    private fun readCache(context: Context) {
        if (cacheRead) return
        cacheRead = true
        try {
            val file = File(context.cacheDir, CACHE_FILE)
            if (!file.isFile) return
            val array = JSONArray(file.readText())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                cache[o.getString("k")] = Entry(o.getLong("at"), o.getString("t"))
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.readCache", e)
        }
    }
}
