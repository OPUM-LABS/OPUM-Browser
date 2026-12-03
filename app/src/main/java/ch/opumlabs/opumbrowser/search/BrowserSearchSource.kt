package ch.opumlabs.opumbrowser.search

import android.content.Context
import ch.opumlabs.opumbrowser.data.book.DataBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.StreamUtil.openHttpConnection
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.start.DbFavouriteStore
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.web.SuggestEngines
import java.net.HttpURLConnection

/** The search panel's data in the browser's stores (2026-12-03, search panel rewrite; the rules of the old panel). */
class BrowserSearchSource(context: Context) : SearchSource {
    private val context: Context = context.applicationContext

    /** The engine request under way (closed when newer text comes). */
    @Volatile
    private var connection: HttpURLConnection? = null

    override fun favourites(): List<Favourite> = DbFavouriteStore(context).load()

    override fun recent(): List<SearchItem> {
        if (!DbBookRecent.isEnabled()) return emptyList()
        val recent = DataBookRecent.instance(context)
        var items = if (recent.changed) null else recent.items
        if (items.isNullOrEmpty()) {
            items = DbBookRecent.loadItems(context)
            recent.items = items
            recent.changed = false
        }
        return items?.filterNotNull().orEmpty()
    }

    override fun recentForSuggestions(): List<SearchItem>? {
        if (!DbBookRecent.isEnabled() || (BrowserSettings.sugType.value and 2) != 2) return null
        return DataBookRecent.instance(context).items?.filterNotNull()
    }

    override fun deleteRecent(item: SearchItem) {
        val recent = DataBookRecent.instance(context)
        recent.items?.removeAll { it?.id == item.id }
        recent.changed = true
        DbBookRecent.deleteById(context, item.id)
    }

    override fun engine(query: String): List<SuggestEngines.Suggestion> {
        if (BrowserSettings.sugEngine.value == 0) return emptyList()
        val url = SuggestEngines.url(ZtwoSettings.searchType.value, query, MainUtil.appLocaleTag()) ?: return emptyList()
        stopEngine()
        // 3 s each: 1 s was too short on mobile data, and answers to old text are dropped anyway
        val request = openHttpConnection(3000, 3000, context, url, null, false) ?: return emptyList()
        connection = request
        val response = try {
            FileNames.readTextFile(null, request.inputStream, false)
        } catch (_: Exception) {
            null
        } finally {
            if (connection === request) connection = null
            request.disconnect()
        }
        return SuggestEngines.parse(response, query)
    }

    override fun stopEngine() {
        val request = connection ?: return
        connection = null
        request.disconnect()
    }

    override fun saveType(type: Int) {
        ZtriSettings.edit(context) { set(ZtriSettings.qckSchType, type) }
    }
}
