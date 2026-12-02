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
 * exchange rates from Frankfurter (the European Central Bank's daily rates). Answers are kept in memory and in a small
 * file in the cache folder, so the start page shows the last values at once and asks again only when they are old
 * ([WEATHER_MAX_AGE], [RATES_MAX_AGE]). The other tiles read the app's own data. Blocking: call off the main thread.
 */
object TileData {
    const val WEATHER_MAX_AGE = 30 * 60 * 1000L
    const val RATES_MAX_AGE = 6 * 60 * 60 * 1000L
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

    /** A place from the place search; [label] adds region and country. */
    class Place(val name: String, val label: String, val lat: Double, val lon: Double)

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
                out.add(Place(name, parts.joinToString(", "), r.optDouble("latitude"), r.optDouble("longitude")))
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.searchPlaces", e)
        }
        return out
    }

    /** Whether temperatures should be in °F where the user did not choose (the few countries that use them). */
    fun fahrenheitByDefault(): Boolean = Locale.getDefault().country in setOf("US", "LR", "MM", "BS", "BZ", "KY", "PW")

    /** The forecast for the place already in memory, even when old; null before the first answer (or before the cache file was read). */
    fun cachedWeather(lat: String, lon: String, fahrenheit: Boolean): Weather? =
        peek(weatherKey(lat, lon, fahrenheit))?.let { parseWeather(it.text, fahrenheit, it.at) }

    /** The forecast for the place: the cached one while it is fresh, else asked anew (the cached one when offline). */
    fun weather(context: Context, lat: String, lon: String, fahrenheit: Boolean, force: Boolean = false): Weather? {
        val key = weatherKey(lat, lon, fahrenheit)
        val old = cached(context, key)
        if (!force && old != null && System.currentTimeMillis() - old.at < WEATHER_MAX_AGE) return parseWeather(old.text, fahrenheit, old.at)
        val unit = if (fahrenheit) "&temperature_unit=fahrenheit" else ""
        val text = get(
            "https://api.open-meteo.com/v1/forecast?latitude=${enc(lat)}&longitude=${enc(lon)}" +
                "&current=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=4$unit"
        )
        val weather = text?.let { parseWeather(it, fahrenheit, System.currentTimeMillis()) }
        if (weather != null) store(context, key, text)
        return weather ?: old?.let { parseWeather(it.text, fahrenheit, it.at) }
    }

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
        3 -> "☁️"
        45, 48 -> "🌫️"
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

    // ---- the app's own data ----

    class Visit(val title: String, val url: String, val icon: Bitmap?)

    /**
     * The last pages visited in the space in use (one per address), with the rules of the history setting: nothing
     * when history is off, in incognito only what this incognito session saved, nothing older than the history keeps.
     */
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
                DbBookHistory.get(context).writableDatabase, "DbBookHistory_table", arrayOf("_path", "_title"),
                "_secret=? AND _time>?", arrayOf(Workspaces.dataKey(), since.toString()), "_time DESC",
            )?.use {
                val path = it.getColumnIndex("_path")
                val title = it.getColumnIndex("_title")
                while (it.moveToNext() && out.size < count) {
                    val url = it.getString(path)
                    if (!android.webkit.URLUtil.isNetworkUrl(url) || !seen.add(url)) continue
                    val host = UrlUtil.shortHostOf(url)
                    val icon = if (host.isNullOrEmpty()) null else try { DbBookIcon.iconOf(context, host) } catch (_: Exception) { null }
                    out.add(Visit(it.getString(title)?.takeIf { t -> t.isNotBlank() } ?: host ?: url, url, icon))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("TileData.recentVisits", e)
        }
        return out
    }

    /** Requests the web filter blocked today and since install. */
    fun blocked(context: Context): Pair<Long, Long> = PageStats.blockedToday(context) to PageStats.totalBlocked(context)

    // ---- network and cache ----

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

    private fun get(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", AGENT)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode != 200) return null
            conn.inputStream.use { input -> input.readBytes().takeIf { it.size < 256 * 1024 }?.toString(Charsets.UTF_8) }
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
