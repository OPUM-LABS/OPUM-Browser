package ch.opumlabs.opumbrowser.main

import android.content.Context
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbRecentLang
import kotlin.math.min

/**
 * List model of the translation-language picker ([ch.opumlabs.opumbrowser.dialog.DialogTransLang], drawn in Compose):
 * recent languages (from DbRecentLang) followed by all languages, or only the matches while searching;
 * [sel] is the selected language (recent rows are +1000). The old RecyclerView adapter part
 * (view holders built from `MyLineRelative`) was no longer attached to any list and was removed on 2026-11-17.
 */
class MainLangAdapter(
    var ctx: Context?,
    recentTypeParam: Int,
    var recent: MutableList<MainLangItem?>?,
    var items: ArrayList<MainLangItem?>?,
    var sel: Int,
    var listener: MainLangListener?
) {
    var recentType: Int
    var selectedCode: String? = null
    var filtered: Boolean = false
    var showTranslated: Boolean = false
    var removing: Boolean = false
    var mainHandler: Handler? = null
    var lastCount: Int = 0

    class MainLangItem {
        var rowType: Int = 0
        var id: Long = 0
        var code: Int = 0
        var lang: String? = null
        var tag: String? = null
        var match: String? = null
        var translated: String? = null
        var paraText: String? = null
        var lowerTrans: String? = null
        var corner: Int = 0
    }

    interface MainLangListener {
        fun onPick(position: Int, lang: String?)

        fun onRemoved()
    }

    init {
        this.recentType = recentTypeParam
    }

    fun getItemCount(): Int {
        val lastCount = this.lastCount
        if (lastCount != 0) {
            return lastCount
        }
        if (filtered) {
            this.items?.let { items ->
                return items.size
            }
            return 0
        }
        val list = recent
        val size = if (list != null) list.size else 0
        val items = this.items
        return size + (if (items != null) items.size else 0)
    }

    /**
     * The "x" on a recent language: removes [item] from the recent block and from DbRecentLang (in the background),
     * moves the selection off it, then tells the listener ([MainLangListener.onRemoved]) on the main thread. Ignored while a
     * removal is running ([removing]).
     */
    fun removeRecent(item: MainLangItem) {
        if (removing) return
        removing = true
        Background.run(this.ctx) {
            val list = if (item.rowType == 1) recent else null
            if (!list.isNullOrEmpty()) {
                try {
                    list.remove(item)
                    if (list.size <= 1) recent = null
                    if (item.code == sel) sel -= 1000
                    val ctx = this.ctx
                    if (ctx != null && item.id > 0) {
                        DbUtil.deleteById(DbRecentLang.get(ctx).writableDatabase, "DbRecentLang_table", item.id)
                    }
                    val handler = mainHandler ?: Handler(Looper.getMainLooper()).also { mainHandler = it }
                    handler.post {
                        listener?.onRemoved()
                        removing = false
                    }
                    return@run
                } catch (e: Exception) {
                    AppLog.skipped("MainLangAdapter.removeRecent", e)
                }
            }
            removing = false
        }
    }

    fun clearRecent() {
        val list = recent
        if (list.isNullOrEmpty()) {
            return
        }
        recent = null
        val sel = this.sel
        if (sel >= 1000) {
            this.sel = sel - 1000
        }
        DbRecentLang.trimType(ctx, recentType)
    }

    fun itemAt(pos: Int): MainLangItem? {
        if (filtered) {
            val items = this.items
            if (items == null || pos < 0 || pos >= items.size) {
                return null
            }
            return items[pos]
        }
        val list = this.recent
        val size = if (list != null) list.size else 0
        if (pos < size) {
            val recent = this.recent
            if (recent == null || pos < 0 || pos >= recent.size) {
                return null
            }
            return recent[pos]
        }
        val index = pos - size
        val items = this.items
        if (items == null || index < 0 || index >= items.size) {
            return null
        }
        return items[index]
    }

    fun trimRecent(): Boolean {
        // Trims the recent-languages block to the current limit; [sel] is the selected index (recent ones are +1000).
        val recent = this.recent
        if (recent.isNullOrEmpty()) {
            return false
        }
        val type = recentType
        var limit: Int = DbRecentLang.limitOf(type)
        if (limit != 0) {
            if (limit == -1) {
                limit = Int.MAX_VALUE
            }
            var count = 0
            if (ctx != null) {
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        DbRecentLang.get(ctx).writableDatabase,
                        "DbRecentLang_table",
                        null,
                        "_type=?",
                        arrayOf<String?>(type.toString()),
                        null
                    )
                    if (cursor != null) {
                        count = cursor.count
                    }
                } catch (_: Exception) {
                    count = 0
                }
                cursor?.close()
            }
            limit = min(limit, count)
        }
        if (limit == 0) {
            dropRecent()
            return true
        }
        try {
            val kept: ArrayList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?> = ArrayList()
            val list = this.recent ?: return false
            val size = list.size
            for (k in 0..<size) {
                val item = list[k]
                if (item == null || item.rowType != 1) {
                    continue
                }
                if (k < limit) {
                    kept.add(item)
                } else if (item.code == sel) {
                    sel -= 1000
                }
            }
            if (kept.isEmpty()) {
                dropRecent()
                return true
            }
            val sep = MainLangItem()
            sep.rowType = 2
            sep.code = -1
            kept.add(sep)
            this.recent = kept
            return true
        } catch (_: Exception) {
            return false
        }
    }

    private fun dropRecent() {
        recent = null
        if (sel >= 1000) {
            sel -= 1000
        }
    }
}
