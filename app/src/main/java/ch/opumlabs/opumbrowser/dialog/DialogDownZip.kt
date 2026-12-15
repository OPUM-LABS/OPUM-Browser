package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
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

    init {
        start()
    }
}
