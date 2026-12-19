package ch.opumlabs.opumbrowser.ui.viewer

/**
 * A PDF of a web page in the picture-book reader ([ch.opumlabs.opumbrowser.web.WebPdf]): loaded into the cache first, not
 * listed among the PDF files and without a saved place. A class of its own, so no other app can start it with an address.
 */
class WebPdfActivity : ImageViewerActivity() {
    override val webPdf: Boolean = true
}
