package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataNews {
    var items: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>? = null
    var newsPick: String? = null
    var loadedAt: Long = 0

    fun setItems(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?): Long {
        items = list
        newsPick = null
        if (list.isNullOrEmpty()) {
            loadedAt = 0L
            return 0L
        }
        val now = System.currentTimeMillis()
        loadedAt = now
        return now
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataNews {
            val mainApp = MainApp.from(context) ?: return DataNews()
            mainApp.dataNews?.let { dataNewsNow ->
                return dataNewsNow
            }
            synchronized(DataNews::class.java) {
                mainApp.dataNews?.let { return it }
                val dataNews = DataNews()
                mainApp.dataNews = dataNews
                return dataNews
            }
        }
    }
}
