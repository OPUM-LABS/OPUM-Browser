package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookScript : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookScript {
            val mainApp = MainApp.from(context) ?: return DataBookScript()
            val bookScript = mainApp.bookScript
            if (bookScript != null) {
                return bookScript
            }
            synchronized(DataBookScript::class.java) {
                mainApp.bookScript?.let { return it }
                val dataBookScript = DataBookScript()
                mainApp.bookScript = dataBookScript
                return dataBookScript
            }
        }
    }
}
