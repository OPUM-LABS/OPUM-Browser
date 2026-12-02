package ch.opumlabs.opumbrowser.data.book

import android.content.Context
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.main.MainApp

class DataBookDown : DataBookList() {
    fun updateState(status: Int, id: Long, size: Long, readSize: Long) {
        val childItem = itemFor(id) ?: return
        childItem.status = status
        childItem.size = size
        childItem.readSize = readSize
        childItem.subText = null
        if (status != DownStatus.PAUSED) {
            childItem.isSecret = false
        }
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataBookDown {
            val mainApp = MainApp.from(context) ?: return DataBookDown()
            val bookDown = mainApp.bookDown
            if (bookDown != null) {
                return bookDown
            }
            synchronized(DataBookDown::class.java) {
                mainApp.bookDown?.let { return it }
                val dataBookDown = DataBookDown()
                mainApp.bookDown = dataBookDown
                return dataBookDown
            }
        }
    }
}
