package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem

class DataSearch {
    var items: ArrayList<ChildItem?>? = null
    var paths: ArrayList<String?>? = null

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataSearch {
            val mainApp = MainApp.from(context) ?: return DataSearch()
            mainApp.dataSearch?.let { dataSearchNow ->
                return dataSearchNow
            }
            synchronized(DataSearch::class.java) {
                mainApp.dataSearch?.let { return it }
                val dataSearch = DataSearch()
                mainApp.dataSearch = dataSearch
                return dataSearch
            }
        }
    }
}
