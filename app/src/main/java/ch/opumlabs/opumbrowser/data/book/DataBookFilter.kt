package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookFilter : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookFilter {
            val mainApp = MainApp.from(context) ?: return DataBookFilter()
            val bookFilter = mainApp.bookFilter
            if (bookFilter != null) {
                return bookFilter
            }
            synchronized(DataBookFilter::class.java) {
                mainApp.bookFilter?.let { return it }
                val dataBookFilter = DataBookFilter()
                mainApp.bookFilter = dataBookFilter
                return dataBookFilter
            }
        }
    }
}
