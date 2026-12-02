package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyDesktopMode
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
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.web.WebNestView.WebBackListener
import ch.opumlabs.opumbrowser.quick.QuickAdapter
import ch.opumlabs.opumbrowser.main.WebData

/**
 * What one page does when it resumes: the address, host and flags noted at pause (blank page, reload, dark fix, quick panel, UI change) and the task that applies them. Held by [WebNestView.resume].
 */
class PageResume(private val view: WebNestView) {
    var resumeUrl: String? = null
    var resumeHost: String? = null
    var resumeBlank: Boolean = false
    var resumeReload: Boolean = false
    var resumeDarkFix: Boolean = false
    var resumeQuick: Boolean = false
    var resumeUiChanged: Boolean = false

    fun resumePageTask(): Runnable {
        return Runnable {
            val found: Boolean
            val canCheck: Boolean
            val webBackListener: WebBackListener?
            val checkedUrl: String?
            val taggedUrl: String?
            val quickAdapter: QuickAdapter?
            val resumeUrl = this.resumeUrl
            val resumeHost = this.resumeHost
            val resumeBlank = this.resumeBlank
            val reloadOnResume = resumeReload
            val resumeDarkFix = this.resumeDarkFix
            val resumeQuick = this.resumeQuick
            val resumeUiChanged = this.resumeUiChanged
            this.resumeUrl = null
            this.resumeHost = null
            if (view.alive) {
                var sameDoc = true
                if (view.lifeState == 1) {
                    if (view.blank.blankPending) {
                        view.runInBackground(view.blank.restoreBlankTask())
                    } else if (resumeBlank) {
                        view.openUrl(resumeUrl, null)
                    } else {
                        if (!reloadOnResume) {
                            if (view.shade.drawBackdropOnce) {
                                view.reload()
                                found = true
                            } else {
                                if (resumeDarkFix) {
                                    WebData.applyDesktopMode(view, resumeUrl, resumeHost, AppState.darkWeb)
                                    view.invalidate()
                                }
                                found = false
                            }
                            val quickPanel: QuickView? = if (resumeQuick) view.quickPanel else null
                            if (resumeQuick && quickPanel != null) {
                                if (resumeUiChanged) {
                                    quickPanel.setColor(true)
                                }
                                quickAdapter = quickPanel.itemAdapter
                                if (quickAdapter != null && !quickAdapter.editMode) {
                                    quickPanel.notifyShown(quickPanel.onStartPage)
                                }
                            }
                            if (view.resumedFromPause || found) {
                                canCheck = false
                            } else {
                                canCheck = true
                            }
                            view.resumedFromPause = false
                            if (canCheck && BrowserSettings.adsBlock.value && TtsSettings.checkEle.value && !resumeUrl.isNullOrEmpty() && ("file:///android_asset/shortcut.html" != resumeUrl)) {
                                checkedUrl = view.checkedDocUrl
                                if (checkedUrl.isNullOrEmpty()) {
                                    sameDoc = false
                                } else {
                                    taggedUrl = view.taggedUrl(resumeUrl)
                                    if (!taggedUrl.isNullOrEmpty()) {
                                        sameDoc = checkedUrl == taggedUrl
                                    }
                                }
                                if (!sameDoc) {
                                    view.docCheckUrl = resumeUrl
                                    view.runInBackground(Runnable { view.docCheck() })
                                }
                            }
                            webBackListener = view.backNav.backListener
                            if (webBackListener != null) {
                                webBackListener.onBack()
                                view.backNav.backListener = null
                            }
                        } else {
                            // only when a setting that needs it changed (resumeReload); it used to run after every
                            // resume, so each return@Runnable from the bookmarks, a menu or another app reloaded the page and
                            // the home page (owner, 2026-11-20)
                            view.prepareReload()
                        }
                    }
                }
            }
        }
    }
}
