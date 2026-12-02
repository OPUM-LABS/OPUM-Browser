package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem

class DataBookSearch {
    var items: MutableList<ChildItem?>? = null
    var itemIds: MutableList<Long>? = null

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookSearch {
            val mainApp = MainApp.from(context) ?: return DataBookSearch()
            val bookSearch = mainApp.bookSearch
            if (bookSearch != null) {
                return bookSearch
            }
            synchronized(DataBookSearch::class.java) {
                mainApp.bookSearch?.let { return it }
                val dataBookSearch = DataBookSearch()
                mainApp.bookSearch = dataBookSearch
                return dataBookSearch
            }
        }
    }
}
