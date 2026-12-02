package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookAlbum : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookAlbum {
            val mainApp = MainApp.from(context) ?: return DataBookAlbum()
            val bookAlbum = mainApp.bookAlbum
            if (bookAlbum != null) {
                return bookAlbum
            }
            synchronized(DataBookAlbum::class.java) {
                mainApp.bookAlbum?.let { return it }
                val dataBookAlbum = DataBookAlbum()
                mainApp.bookAlbum = dataBookAlbum
                return dataBookAlbum
            }
        }
    }
}
