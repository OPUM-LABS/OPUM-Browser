package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookOver : DataBookList() {
    var paths: ArrayList<String?>? = null

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookOver {
            val mainApp = MainApp.from(context) ?: return DataBookOver()
            val bookOver = mainApp.bookOver
            if (bookOver != null) {
                return bookOver
            }
            synchronized(DataBookOver::class.java) {
                mainApp.bookOver?.let { return it }
                val dataBookOver = DataBookOver()
                mainApp.bookOver = dataBookOver
                return dataBookOver
            }
        }
    }
}
