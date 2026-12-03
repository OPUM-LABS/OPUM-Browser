package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabState.Companion.saveState
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.WebNestView
import android.os.Bundle
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestView.WebBundleListener
import java.lang.Exception

/**
 * Saving one page's tab state: the frame, tab id, address, WebView state bundle and listener of the save in progress, written in the background. Held by [WebNestView.save].
 */
class PageSave(private val view: WebNestView) {
    var savingState: Boolean = false
    var saveFrame: WebNestFrame? = null
    var saveTabId: Long = 0
    var saveUrl: String? = null
    var saveBundle: Bundle? = null
    var saveListener: WebBundleListener? = null

    private fun bundleTask() {
        val webNestFrame = saveFrame
        val saveTabId = this.saveTabId
        val saveUrl = this.saveUrl
        val bundle = saveBundle
        val webBundleListener = saveListener
        saveFrame = null
        this.saveTabId = 0L
        this.saveUrl = null
        saveBundle = null
        saveListener = null
        saveState(
            view.context,
            saveTabId,
            saveUrl,
            bundle,
            if (webNestFrame != null) webNestFrame.listToStr else null
        )
        webBundleListener?.onBundle()
        savingState = false
    }

    fun saveTabState(
        webNestFrame: WebNestFrame?,
        saveTabId: Long,
        saveUrl: String?,
        webBundleListener: WebBundleListener?
    ) {
        if (savingState) {
            if (webBundleListener != null) {
                webBundleListener.onBundle()
                return
            }
            return
        }
        savingState = true
        if (!view.alive || webNestFrame == null || !webNestFrame.alive) {
            webBundleListener?.onBundle()
            savingState = false
            return
        }
        val webBundle =
            if (saveUrl.isNullOrEmpty() || !saveUrl.startsWith("file:///")) this.webBundle else null
        saveFrame = webNestFrame
        this.saveTabId = saveTabId
        this.saveUrl = saveUrl
        saveBundle = webBundle
        saveListener = webBundleListener
        view.runInBackground { bundleTask() }
    }

    /** The WebView's own state (history, scroll) as a bundle, or null while a blank page is pending. */
    private val webBundle: Bundle?
        get() {
            if (view.blank.blankPending) {
                return null
            }
            try {
                val bundle = Bundle()
                if (view.saveState(bundle) != null) {
                    // where the start pages sit between the saved sites
                    bundle.putIntArray(START_TRAIL_KEY, view.trail.save())
                    return bundle
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }
}
