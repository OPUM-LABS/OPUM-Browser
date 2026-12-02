package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookPdf : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookPdf {
            val mainApp = MainApp.from(context) ?: return DataBookPdf()
            val bookPdf = mainApp.bookPdf
            if (bookPdf != null) {
                return bookPdf
            }
            synchronized(DataBookPdf::class.java) {
                mainApp.bookPdf?.let { return it }
                val dataBookPdf = DataBookPdf()
                mainApp.bookPdf = dataBookPdf
                return dataBookPdf
            }
        }
    }
}
