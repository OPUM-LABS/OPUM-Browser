package ch.opumlabs.opumbrowser.data.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class DataBookTmem : DataBookList() {
    var sites: ArrayList<String?>? = null

    fun addSite(path: String?) {
        if (path.isNullOrEmpty()) {
            return
        }
        try {
            val sites = this.sites
            if (sites == null) {
                this.sites = ArrayList()
            } else if (sites.contains(path)) {
                return
            }
            this.sites?.add(path)
        } catch (e: Exception) {
            AppLog.skipped("DataBookTmem.addSite", e)
        }
    }

    fun hasSite(pageUrl: String?): Boolean {
        try {
            val sites = this.sites
            if (sites.isNullOrEmpty()) {
                return false
            }
            val trimmedUrl = TextFormat.trimTrailingSlash(pageUrl)
            if (trimmedUrl.isNullOrEmpty()) {
                return false
            }
            return sites.contains(trimmedUrl)
        } catch (_: Exception) {
            return false
        }
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookTmem {
            val mainApp = MainApp.from(context) ?: return DataBookTmem()
            val bookTmem = mainApp.bookTmem
            if (bookTmem != null) {
                return bookTmem
            }
            synchronized(DataBookTmem::class.java) {
                mainApp.bookTmem?.let { return it }
                val dataBookTmem = DataBookTmem()
                mainApp.bookTmem = dataBookTmem
                return dataBookTmem
            }
        }
    }
}
