package ch.opumlabs.opumbrowser.data.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class DataBookLink : DataBookList() {
    var links: ArrayList<String?>? = null

    fun addLink(path: String?) {
        if (path.isNullOrEmpty()) {
            return
        }
        try {
            val links = this.links
            if (links == null) {
                this.links = ArrayList()
            } else if (links.contains(path)) {
                return
            }
            this.links?.add(path)
        } catch (e: Exception) {
            AppLog.skipped("DataBookLink.addLink", e)
        }
    }

    fun hasPage(pageUrl: String?): Boolean {
        try {
            val links = this.links
            if (!links.isNullOrEmpty()) {
                val trimmedUrl = TextFormat.trimTrailingSlash(pageUrl)
                if (!trimmedUrl.isNullOrEmpty()) {
                    if (links.contains(trimmedUrl)) {
                        return true
                    }
                    val urlHost = UrlUtil.hostOfUrl(trimmedUrl, false)
                    if (!urlHost.isNullOrEmpty()) {
                        return links.contains(urlHost)
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DataBookLink.hasPage", e)
        }
        return false
    }

    fun hasExact(linkHost: String?): Boolean {
        try {
            val links = this.links
            if (links.isNullOrEmpty() || linkHost.isNullOrEmpty()) {
                return false
            }
            return links.contains(linkHost)
        } catch (_: Exception) {
            return false
        }
    }

    fun hasSite(pageUrl: String?): Boolean {
        try {
            val links = this.links
            if (links.isNullOrEmpty()) {
                return false
            }
            val trimmedUrl = TextFormat.trimTrailingSlash(pageUrl)
            if (trimmedUrl.isNullOrEmpty()) {
                return false
            }
            return links.contains(trimmedUrl)
        } catch (_: Exception) {
            return false
        }
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookLink {
            val mainApp = MainApp.from(context) ?: return DataBookLink()
            val bookLink = mainApp.bookLink
            if (bookLink != null) {
                return bookLink
            }
            synchronized(DataBookLink::class.java) {
                mainApp.bookLink?.let { return it }
                val dataBookLink = DataBookLink()
                mainApp.bookLink = dataBookLink
                return dataBookLink
            }
        }
    }
}
