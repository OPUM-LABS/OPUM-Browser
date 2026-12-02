package ch.opumlabs.opumbrowser.dialog

import android.content.Context
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbCmp
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity

/** Saves the selected gallery images as one zip; the flow is [ImagePackDialog]'s. */
class DialogDownZip(
    webViewActivity: WebViewActivity?,
    pageTitle: String?,
    imageUrls: ArrayList<String?>?,
    referer: String?,
    applyListener: DialogApplyListener?,
) : ImagePackDialog(webViewActivity, pageTitle, imageUrls, referer, applyListener) {
    override val packExt = ".zip"
    override val createRes = AppR.string.create_zip
    override val fallbackName = "Zip"
    override val nameLimit = 186
    override val listType = ListKind.ARCHIVE

    override fun rememberListPath(path: String?) {
        PathSettings.edit(appCtx) { set(PathSettings.cmpPath, path) }
    }

    override fun addToList(context: Context?, uriItem: UriItem) = DbCmp.addItem(context, uriItem)

    override fun removeFromList(context: Context?, uri: String?) = DbCmp.removePath(context, uri)

    init {
        start()
    }
}
