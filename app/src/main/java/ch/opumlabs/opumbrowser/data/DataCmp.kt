package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.list.FileKind
import ch.opumlabs.opumbrowser.list.ListTaskFiles
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

class DataCmp : DataList() {
    override fun makeChildItem(context: Context?, uriItem: UriItem?): ChildItem? {
        return ListTaskFiles.toChildItem(uriItem, FileKind.ZIP)
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataCmp {
            val mainApp = MainApp.from(context) ?: return DataCmp()
            mainApp.dataCmp?.let { dataCmpNow ->
                return dataCmpNow
            }
            synchronized(DataCmp::class.java) {
                mainApp.dataCmp?.let { return it }
                val dataCmp = DataCmp()
                mainApp.dataCmp = dataCmp
                return dataCmp
            }
        }
    }
}
