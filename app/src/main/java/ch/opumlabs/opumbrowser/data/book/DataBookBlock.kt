package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookBlock : DataBookList() {
    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookBlock {
            val mainApp = MainApp.from(context) ?: return DataBookBlock()
            val bookBlock = mainApp.bookBlock
            if (bookBlock != null) {
                return bookBlock
            }
            synchronized(DataBookBlock::class.java) {
                mainApp.bookBlock?.let { return it }
                val dataBookBlock = DataBookBlock()
                mainApp.bookBlock = dataBookBlock
                return dataBookBlock
            }
        }
    }
}
