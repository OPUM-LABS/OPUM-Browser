package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.list.FileKind
import ch.opumlabs.opumbrowser.list.ListTaskFiles
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

class DataPdf : DataList() {
    override fun makeChildItem(context: Context?, uriItem: UriItem?): ChildItem? {
        return ListTaskFiles.toChildItem(uriItem, FileKind.PDF)
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataPdf {
            val mainApp = MainApp.from(context) ?: return DataPdf()
            mainApp.dataPdf?.let { dataPdfNow ->
                return dataPdfNow
            }
            synchronized(DataPdf::class.java) {
                mainApp.dataPdf?.let { return it }
                val dataPdf = DataPdf()
                mainApp.dataPdf = dataPdf
                return dataPdf
            }
        }
    }
}
