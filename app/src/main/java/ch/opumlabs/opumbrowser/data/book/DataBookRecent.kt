package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookRecent {
    var items: ArrayList<ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem?>? = null
    var changed: Boolean = false
    var reloadNeeded: Boolean = false

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookRecent {
            val mainApp = MainApp.from(context) ?: return DataBookRecent()
            val bookRecent = mainApp.bookRecent
            if (bookRecent != null) {
                return bookRecent
            }
            synchronized(DataBookRecent::class.java) {
                mainApp.bookRecent?.let { return it }
                val dataBookRecent = DataBookRecent()
                mainApp.bookRecent = dataBookRecent
                return dataBookRecent
            }
        }
    }
}
