package ch.opumlabs.opumbrowser.script

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.database.Cursor
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookScript

class ScriptCache {
    val scriptsByUrl: LinkedHashMap<String?, Array<Script?>?> = ScriptLruMap(64, 1.0f, true)
    var criteriaList: Array<ScriptCriteria>? = null

    internal class ScriptLruMap(initialCapacity: Int, loadFactor: Float, accessOrder: Boolean) :
        LinkedHashMap<String?, Array<Script?>?>(initialCapacity, loadFactor, accessOrder) {
        public override fun removeEldestEntry(entry: MutableMap.MutableEntry<String?, Array<Script?>?>?): Boolean {
            return size > 62
        }
    }

    /** Loads the url criteria (exclude/include/match per script id) of every enabled script into [criteriaList].  */
    fun loadCriteria(context: Context?) {
        var criteria: ArrayList<ScriptCriteria>? = null
        var cursor: Cursor? = null
        try {
            val args = ArrayList<String?>()
            args.add("1")
            val selectionArgs = args.toTypedArray<String?>()
            val excludes = DbBookScript.patterns(context, "DbBookScript_table_exclude", null, null)
            val includes = DbBookScript.patterns(context, "DbBookScript_table_include", null, null)
            val matches = DbBookScript.patterns(context, "DbBookScript_table_match", null, null)
            cursor = DbUtil.query(
                DbBookScript.get(context).writableDatabase, "DbBookScript_table",
                arrayOf<String?>("_name", "_namespace"), "_enabled = ?", selectionArgs, null
            ) ?: run {
                criteriaList = null
                return
            }
            criteria = ArrayList(cursor.count)
            if (cursor.moveToFirst()) {
                val nameColumn = cursor.getColumnIndex("_name")
                val namespaceColumn = cursor.getColumnIndex("_namespace")
                try {
                    do {
                        val name = cursor.getString(nameColumn)
                        val namespace = cursor.getString(namespaceColumn)
                        val id = ScriptId(name, namespace)
                        criteria.add(
                            ScriptCriteria(
                                name, namespace, toArray(excludes, id), toArray(includes, id),
                                toArray(matches, id)
                            )
                        )
                    } while (cursor.moveToNext())
                } catch (e: Exception) {
                    AppLog.skipped("ScriptCache.loadCriteria", e)
                }
            }
        } catch (_: Exception) {
            criteria = null
        }
        if (cursor != null) {
            try {
                cursor.close()
            } catch (_: Exception) {
            }
        }
        criteriaList = criteria?.toTypedArray()
    }

    companion object {
        private fun toArray(map: Map<ScriptId, List<String?>>?, id: ScriptId): Array<String?>? = map?.get(id)?.toTypedArray()
    }
}
