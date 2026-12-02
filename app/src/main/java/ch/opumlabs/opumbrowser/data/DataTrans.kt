package ch.opumlabs.opumbrowser.data

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class DataTrans {
    var languages: ArrayList<String?>? = null

    fun hasLanguages(): Boolean {
        try {
            val languages = this.languages
            return !(languages == null || languages.isEmpty())
        } catch (_: Exception) {
            return false
        }
    }

    companion object {
        @JvmStatic
        fun instance(context: Context?): DataTrans {
            val mainApp = MainApp.from(context) ?: return DataTrans()
            mainApp.dataTrans?.let { dataTransNow ->
                return dataTransNow
            }
            synchronized(DataTrans::class.java) {
                mainApp.dataTrans?.let { return it }
                val dataTrans = DataTrans()
                mainApp.dataTrans = dataTrans
                return dataTrans
            }
        }
    }
}
