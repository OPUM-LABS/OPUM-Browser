package ch.opumlabs.opumbrowser.data.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class DataBookPop : DataBookList() {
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
            AppLog.skipped("DataBookPop.addSite", e)
        }
    }

    fun hasPage(pageUrl: String?): Boolean {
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

    fun hasSiteOf(pageUrl: String?, pageHost: String?): Boolean {
        try {
            val sites = this.sites
            if (sites.isNullOrEmpty()) {
                return false
            }
            val trimmedUrl = TextFormat.trimTrailingSlash(pageUrl)
            if (trimmedUrl.isNullOrEmpty()) {
                return false
            }
            if (sites.contains(trimmedUrl)) {
                return true
            }
            if (pageHost.isNullOrEmpty()) {
                return false
            }
            return sites.contains(pageHost)
        } catch (_: Exception) {
            return false
        }
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookPop {
            val mainApp = MainApp.from(context) ?: return DataBookPop()
            val bookPop = mainApp.bookPop
            if (bookPop != null) {
                return bookPop
            }
            synchronized(DataBookPop::class.java) {
                mainApp.bookPop?.let { return it }
                val dataBookPop = DataBookPop()
                mainApp.bookPop = dataBookPop
                return dataBookPop
            }
        }
    }
}
