package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookHistory : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookHistory {
            val mainApp = MainApp.from(context) ?: return DataBookHistory()
            val bookHistory = mainApp.bookHistory
            if (bookHistory != null) {
                return bookHistory
            }
            synchronized(DataBookHistory::class.java) {
                mainApp.bookHistory?.let { return it }
                val dataBookHistory = DataBookHistory()
                mainApp.bookHistory = dataBookHistory
                return dataBookHistory
            }
        }
    }
}
