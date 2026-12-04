package ch.opumlabs.opumbrowser.quick.tiles

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

/** The kinds of start-page tile; [key] is what the stored list keeps, [single] kinds can be added once. */
enum class TileType(val key: String, val title: Int, val single: Boolean) {
    WEATHER("weather", R.string.tile_weather, false),
    TRACKERS("trackers", R.string.tile_trackers, true),
    RATES("rates", R.string.tile_rates, false),
    RECENT("recent", R.string.tile_recent, true),
    NOTE("note", R.string.tile_note, false),
    DOWNLOADS("downloads", R.string.tile_downloads, true),
    CLOCK("clock", R.string.tile_clock, false),
    TRANSLATE("translate", R.string.tile_translate, true),
    ON_THIS_DAY("onthisday", R.string.tile_on_this_day, true),
    FEED("feed", R.string.tile_feed, false),
    CRYPTO("crypto", R.string.tile_crypto, false),
    CALC("calc", R.string.tile_calc, true),
    TODO("todo", R.string.tile_todo, false),
    COUNTDOWN("countdown", R.string.tile_countdown, false),
    CONVERT("convert", R.string.tile_convert, false),
    TIMER("timer", R.string.tile_timer, true),
    SUN("sun", R.string.tile_sun, false),
    SAVED("saved", R.string.tile_saved, true),
    DLTIME("dltime", R.string.tile_dltime, false),
    READ_LATER("readlater", R.string.tile_read_later, true),
    PAGE_WATCH("pagewatch", R.string.tile_page_watch, true);

    companion object {
        fun of(key: String?): TileType? = entries.firstOrNull { it.key == key }
    }
}

/**
 * One tile on the start page: [full] = a large tile, two columns wide (the whole width on an upright phone), else one
 * column; [config] holds the tile's own settings. The flag keeps its stored name "full" from before large tiles.
 */
data class HomeTile(val id: Int, val type: TileType, val full: Boolean, val config: Map<String, String> = emptyMap()) {
    fun cfg(key: String): String? = config[key]?.takeIf { it.isNotEmpty() }
}

/**
 * The start page's tiles (2026-12-02, owner's plan): which, in what order, how wide, and their settings, stored as JSON
 * in `ZtwoSettings.tiles` (part of backups with the other settings). They sit in the page's empty space: above the
 * home strip when the shortcuts are at the bottom, in a row of their own under the shortcuts when they are at the top
 * ([ch.opumlabs.opumbrowser.start.StartPageScreen]). Half tiles share a row ([columns]: 2, or 4 on wide screens). [tiles] is Compose state; changes go through the functions here, which tell [listeners]
 * (the start page sizes itself again).
 */
object HomeTiles {
    /** Height of one row of tiles (dp). */
    const val ROW_DP = 96
    /** Space between tiles and around the block (dp). */
    const val GAP_DP = 8

    var tiles by mutableStateOf<List<HomeTile>>(emptyList())
        private set

    /** The stored text [tiles] was read from (a restored backup brings a different one). */
    private var readFrom: String? = null

    /** Called on the main thread after the list changed. */
    val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** Tiles are on (the setting); the chip and the tiles show only then. */
    fun enabled(): Boolean = ZtwoSettings.tilesUse.value

    /** Reads the stored list again when it changed behind our back (backup restored); main thread. */
    fun sync() {
        val raw = ZtwoSettings.tiles.value.orEmpty()
        if (raw == readFrom) return
        readFrom = raw
        tiles = parse(raw)
    }

    /** The tiles that show: none while tiles are off. */
    fun shown(): List<HomeTile> {
        sync()
        return visible()
    }

    /** [shown] without reading the stored list again: for Compose, which must not change state while drawing. */
    fun visible(): List<HomeTile> = if (enabled()) tiles else emptyList()

    /** Screens at least this wide (dp) get [WIDE_COLUMNS] columns of tiles: landscape and tablets (2026-12-03, owner). */
    const val WIDE_DP = 600
    const val WIDE_COLUMNS = 4

    /**
     * Columns of tiles on a screen [widthDp] wide: 2 on a phone held upright, [WIDE_COLUMNS] from [WIDE_DP] on, so in
     * landscape a half tile is about as wide as on the upright phone and the tiles take fewer rows.
     */
    fun columns(widthDp: Int): Int = if (widthDp >= WIDE_DP) WIDE_COLUMNS else 2

    fun columns(context: Context): Int = columns(context.resources.configuration.screenWidthDp)

    /** Columns a large tile takes: two, so on a wide screen it is about as wide as on the upright phone (owner, 2026-12-04). */
    const val LARGE_SPAN = 2

    /** Columns [tile] takes out of [columns]. */
    fun span(tile: HomeTile, columns: Int): Int = if (tile.full) LARGE_SPAN.coerceAtMost(columns) else 1

    /**
     * The rows the tiles fill, in order, each row from the left without gaps: a tile takes [span] of [columns] places. A
     * tile that does not fit in what is left of a row starts the next one, so the order stays as the user set it (a
     * small tile before a large one on a phone keeps its row to itself).
     */
    fun rowsOf(list: List<HomeTile>, columns: Int = 2): List<List<HomeTile>> {
        val rows = ArrayList<List<HomeTile>>()
        var open = ArrayList<HomeTile>()
        var used = 0
        for (tile in list) {
            val span = span(tile, columns)
            if (used + span > columns) {
                rows.add(open)
                open = ArrayList()
                used = 0
            }
            open.add(tile)
            used += span
            if (used == columns) {
                rows.add(open)
                open = ArrayList()
                used = 0
            }
        }
        if (open.isNotEmpty()) rows.add(open)
        return rows
    }

    /** Height (px) of the tile block, gaps around it included; 0 without tiles. */
    fun heightPx(context: Context): Int {
        val rows = rowsOf(shown(), columns(context)).size
        if (rows == 0) return 0
        val density = context.resources.displayMetrics.density
        return Math.round((rows * ROW_DP + (rows + 1) * GAP_DP) * density)
    }

    fun canAdd(type: TileType): Boolean = !type.single || tiles.none { it.type == type }

    fun add(context: Context?, type: TileType, config: Map<String, String> = emptyMap()) {
        if (!canAdd(type)) return
        val id = (tiles.maxOfOrNull { it.id } ?: 0) + 1
        update(context, tiles + HomeTile(id, type, full = false, config = config))
    }

    fun remove(context: Context?, id: Int) = update(context, tiles.filter { it.id != id })

    fun setFull(context: Context?, id: Int, full: Boolean) =
        update(context, tiles.map { if (it.id == id) it.copy(full = full) else it })

    fun setConfig(context: Context?, id: Int, config: Map<String, String>) =
        update(context, tiles.map { if (it.id == id) it.copy(config = config) else it })

    /** Moves the tile one place earlier ([step] −1) or later (+1). */
    fun move(context: Context?, id: Int, step: Int) {
        val list = tiles.toMutableList()
        val at = list.indexOfFirst { it.id == id }
        val to = at + step
        if (at < 0 || to < 0 || to >= list.size) return
        list.add(to, list.removeAt(at))
        update(context, list)
    }

    /** Puts the tiles in the order of [ids] (a tile moved by hand); tiles not named keep their place at the end. */
    fun setOrder(context: Context?, ids: List<Int>) {
        val byId = tiles.associateBy { it.id }
        val list = ids.mapNotNull { byId[it] }
        update(context, list + tiles.filter { it.id !in ids })
    }

    private fun update(context: Context?, list: List<HomeTile>) {
        val raw = format(list)
        // without a context only the value changes (SettingStore.edit)
        ZtwoSettings.edit(context) { set(ZtwoSettings.tiles, raw) }
        readFrom = raw
        tiles = list
        for (listener in listeners) listener()
    }

    fun parse(raw: String): List<HomeTile> {
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<HomeTile>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val type = TileType.of(o.optString("type")) ?: continue
                val config = LinkedHashMap<String, String>()
                o.optJSONObject("cfg")?.let { c -> for (k in c.keys()) config[k] = c.optString(k) }
                out.add(HomeTile(o.optInt("id", i + 1), type, o.optBoolean("full"), config))
            }
        } catch (e: Exception) {
            AppLog.skipped("HomeTiles.parse", e)
        }
        return out
    }

    fun format(list: List<HomeTile>): String {
        if (list.isEmpty()) return ""
        val array = JSONArray()
        for (tile in list) {
            val o = JSONObject().put("id", tile.id).put("type", tile.type.key).put("full", tile.full)
            if (tile.config.isNotEmpty()) o.put("cfg", JSONObject(tile.config as Map<*, *>))
            array.put(o)
        }
        return array.toString()
    }
}
