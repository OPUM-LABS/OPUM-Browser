package ch.opumlabs.opumbrowser.web

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.ui.geometry.Rect
import ch.opumlabs.opumbrowser.start.FavouritesOverlay
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.start.StartActions

// The favourites over the browser, asked for by the address bar's search panel (2026-12-03, start page rewrite,
// stage 6): the editor (a long press on a favourite) and a folder's pop-up. One at a time, in [WebQuickState.favourites].

/** What the overlay does: the start page's actions, but a site opens as from the search panel (the panel closes). */
private fun WebViewActivity.overlayActions(): StartActions = object : StartActions by BrowserStartActions(this) {
    override fun openUrl(url: String) {
        closeFavourites()
        if (currentPage == null) return
        pageState.addressEditStarted = false
        pageBars.setAddressEditing(false)
        if (url.isEmpty()) return
        if (hasZtwoFlag(8)) addTabPlain(null, url, true, null) else openInCurrentPage(url, null)
    }

    // delegation would send this to the start page's own openUrl, not the one above
    override fun openFavourite(favourite: ch.opumlabs.opumbrowser.start.Favourite) =
        openUrl(ch.opumlabs.opumbrowser.main.UrlExtract.normalizeUrl(null, favourite.path) ?: favourite.path)
}

private fun WebViewActivity.newFavourites(): FavouritesOverlay? {
    if (webCoord == null || quickState.favourites != null) return null
    val overlay = FavouritesOverlay(this, overlayActions()) { post { closeFavourites() } }
    quickState.favourites = overlay
    return overlay
}

/** The favourites in edit mode with [path] selected, over the whole browser. */
fun WebViewActivity.openFavouritesEditor(path: String) {
    val overlay = newFavourites() ?: return
    lockBarScroll(true)
    pageState.addressEditStarted = false
    pageBars.setAddressEditing(false)
    floatingState.overlays?.addCoordView(overlay, ch.opumlabs.opumbrowser.ui.browser.OverlayParams(MATCH_PARENT, MATCH_PARENT))
    overlay.edit(path)
}

/** The pop-up of the folder [path] next to its tile at [anchor] (in the window), over the search panel. */
fun WebViewActivity.openFavouritesFolder(path: String, anchor: Rect) {
    if (isClosing || isAnyDialogOpen()) return
    val overlay = newFavourites() ?: return
    floatingState.overlays?.addView(overlay, -1, -1)
    overlay.folder(path, anchor)
}

/** Closes the editor or the folder's pop-up ([onlyFolder]: only a folder's pop-up, the search panel went). */
fun WebViewActivity.closeFavourites(onlyFolder: Boolean = false) {
    val overlay = quickState.favourites ?: return
    if (onlyFolder && !overlay.isFolder) return
    quickState.favourites = null
    pageBars.setBarsDisabled(BarsLock.QUICK_EDIT, false)
    lockBarScroll(false)
    overlay.release()
    floatingState.overlays?.removeView(overlay)
}

/** The back key: true when the editor or the pop-up used it. */
fun WebViewActivity.favouritesBack(): Boolean = quickState.favourites?.handleBack() == true

private fun WebViewActivity.post(action: () -> Unit) {
    mainHandler?.post(action) ?: action()
}
