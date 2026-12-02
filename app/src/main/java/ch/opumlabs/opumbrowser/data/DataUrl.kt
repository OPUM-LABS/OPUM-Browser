package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataUrl {
    var urls: ArrayList<String?>? = null
    var thumbUrls: ArrayList<String?>? = null

    class ImgCntItem {
        var jpgCount: Int = 0
        var pngCount: Int = 0
        var gifCount: Int = 0
        var webpCount: Int = 0
        var otherCount: Int = 0
        var noExtCount: Int = 0
    }

    fun addUrl(url: String?, alt: String?) {
        if (url.isNullOrEmpty()) {
            return
        }
        val urls = this.urls
        if (urls.isNullOrEmpty()) {
            return
        }
        val index = urls.indexOf(url)
        if (index < 0 || index >= urls.size) {
            return
        }
        urls[index] = alt
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataUrl {
            val mainApp = MainApp.from(context) ?: return DataUrl()
            mainApp.dataUrl?.let { dataUrlNow ->
                return dataUrlNow
            }
            synchronized(DataUrl::class.java) {
                mainApp.dataUrl?.let { return it }
                val dataUrl = DataUrl()
                mainApp.dataUrl = dataUrl
                return dataUrl
            }
        }
    }
}
