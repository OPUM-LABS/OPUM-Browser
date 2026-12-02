package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookCmp : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookCmp {
            val mainApp = MainApp.from(context) ?: return DataBookCmp()
            val bookCmp = mainApp.bookCmp
            if (bookCmp != null) {
                return bookCmp
            }
            synchronized(DataBookCmp::class.java) {
                mainApp.bookCmp?.let { return it }
                val dataBookCmp = DataBookCmp()
                mainApp.bookCmp = dataBookCmp
                return dataBookCmp
            }
        }
    }
}
