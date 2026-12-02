package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.list.FileKind
import ch.opumlabs.opumbrowser.list.ListTaskFiles
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

class DataAlbum : DataList() {
    override fun makeChildItem(context: Context?, uriItem: UriItem?): ChildItem? {
        return ListTaskFiles.toChildItem(uriItem, FileKind.ALBUM)
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataAlbum {
            val mainApp = MainApp.from(context) ?: return DataAlbum()
            mainApp.dataAlbum?.let { dataAlbumNow ->
                return dataAlbumNow
            }
            synchronized(DataAlbum::class.java) {
                mainApp.dataAlbum?.let { return it }
                val dataAlbum = DataAlbum()
                mainApp.dataAlbum = dataAlbum
                return dataAlbum
            }
        }
    }
}
