package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.list.ListKind
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.content.Intent
import android.database.Cursor
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import java.io.File
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * What the Web filter pages share: the browser opens them for a result and reloads its filters when they changed
 * (`EXTRA_FILTER`; `EXTRA_TYPE` [SettingsResult.WEB_FILTER] when opened from the browser's filter dialog, `EXTRA_POPUP`). A page that changes
 * the filters calls [markFilterChanged]; one that opens the ad filter list calls [openFilterList], and when the list
 * is closed the filter files no list uses any more are removed. A page that opens another Web filter page passes the
 * other page's result on with [takeResult].
 */
abstract class WebFilterActivity : OpumComposeActivity() {
    private var fromPopup = false
    private var filterCountAtStart = 0L
    private var filterCountSeen = 0L
    private var filterChanged = false
    private var filterOpened = false
    private var filterPending = false
    private var filterProcessed = false

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        fromPopup = intent.getBooleanExtra("EXTRA_POPUP", false)
        super.onCreate(savedInstanceState)
        lifecycleScope.launchWork(this, "WebFilter.count", { DbBookFilter.totalCount(this) }) { count ->
            filterCountAtStart = count
            filterCountSeen = count
        }
    }

    override fun onResume() {
        super.onResume()
        if (filterPending) {
            filterPending = false
            onFilterListClosed(this)
        }
    }

    override fun finish() {
        if (filterChanged) {
            setResult(RESULT_OK, filterResult())
        } else if (filterOpened && !filterProcessed && filterCountAtStart != DbBookFilter.totalCount(this)) {
            setResult(RESULT_OK, filterResult())
        }
        super.finish()
    }

    /** The filters changed: the browser reloads them when this page closes. */
    fun markFilterChanged() { filterChanged = true }

    /** Passes on the result of another Web filter page this one opened. */
    fun takeResult(data: Intent?) {
        if (data?.getBooleanExtra("EXTRA_FILTER", false) == true) filterChanged = true
    }

    /** Opens the ad filter list ([ch.opumlabs.opumbrowser.ui.lists.FilterScriptListActivity]). */
    fun openFilterList() {
        filterOpened = true
        filterPending = true
        startActivity(
            Intent(this, ch.opumlabs.opumbrowser.ui.lists.FilterScriptListActivity::class.java)
                .putExtra(Extras.KIND, ListKind.FILTERS)
        )
    }

    /** Opens a site list of the Web filter ([ch.opumlabs.opumbrowser.ui.lists.SiteListActivity] or the saved sites). */
    fun openSiteList(code: Int) {
        if (ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.supports(code)) {
            ch.opumlabs.opumbrowser.ui.lists.SiteListActivity.open(this, code)
            return
        }
        if (code == 23) {
            startActivity(
                Intent(this, ch.opumlabs.opumbrowser.ui.lists.SavedSitesActivity::class.java)
                    .putExtra(Extras.KIND, ListKind.BLOCKED_SITES)
            )
        }
    }

    /** The intent that opens another Web filter page, passing on where the browser opened this one from. */
    fun pageIntent(page: Class<*>): Intent {
        val intent = Intent(this, page).putExtra("EXTRA_POPUP", fromPopup)
        this.intent.getStringExtra("EXTRA_PATH")?.let { intent.putExtra("EXTRA_PATH", it) }
        return intent
    }

    private fun filterResult(): Intent {
        val data = Intent().putExtra("EXTRA_FILTER", true)
        if (fromPopup) data.putExtra(Extras.KIND, SettingsResult.WEB_FILTER)
        return data
    }

    /** Runs after the ad filter list was closed: remembers that the filters changed and removes unused filter files. */
    private fun onFilterListClosed(context: Context) {
        lifecycleScope.launchWork(context, "WebFilter.filterListClosed", {
            val count = DbBookFilter.totalCount(context)
            if (filterCountAtStart != count) filterChanged = true
            filterProcessed = true
            if (filterCountSeen == count) return@launchWork
            filterCountSeen = count
            if (PdfSettings.filterInit.value) return@launchWork
            val keep = ArrayList<String>()
            var cursor: Cursor? = null
            // only a fully read list of rows may decide what is deleted
            var listRead = false
            try {
                cursor = DbUtil.query(
                    DbBookFilter.get(context).writableDatabase, "DbBookFilter_table",
                    arrayOf<String?>("_path"), null, null, null,
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex("_path")
                    do {
                        val path = FileNames.filterFilePath(context, cursor.getString(index))
                        if (!path.isNullOrEmpty()) keep.add(path)
                    } while (cursor.moveToNext())
                }
                // a null cursor means the query failed (DbUtil.query swallows the error)
                listRead = cursor != null
            } catch (e: Exception) {
                AppLog.skipped("WebFilterActivity.onFilterListClosed", e)
            }
            cursor?.close()
            // the database could not be read: keep every downloaded list rather than delete them all
            if (!listRead) return@launchWork
            val dir = FileNames.filesSubdir(context, ".filter")
            if (dir.isNullOrEmpty()) return@launchWork
            deleteUnused(File(dir), true, keep)
        })
    }

    private fun deleteUnused(file: File, keepSelf: Boolean, keep: List<String>) {
        try {
            val children = if (file.isDirectory) file.listFiles() else null
            if (file.isDirectory && children != null) {
                for (child in children) {
                    if (child.isDirectory) deleteUnused(child, false, keep)
                    else if (!keep.contains(child.path)) child.delete()
                }
            }
            if (!keepSelf) file.delete()
        } catch (e: Exception) {
            AppLog.skipped("WebFilterActivity.deleteUnused", e)
        }
    }
}
