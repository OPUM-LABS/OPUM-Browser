package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookUser : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookUser {
            val mainApp = MainApp.from(context) ?: return DataBookUser()
            val bookUser = mainApp.bookUser
            if (bookUser != null) {
                return bookUser
            }
            synchronized(DataBookUser::class.java) {
                mainApp.bookUser?.let { return it }
                val dataBookUser = DataBookUser()
                mainApp.bookUser = dataBookUser
                return dataBookUser
            }
        }
    }
}
