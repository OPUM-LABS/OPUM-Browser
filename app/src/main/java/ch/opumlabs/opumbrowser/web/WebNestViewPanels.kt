package ch.opumlabs.opumbrowser.web

import androidx.core.net.toUri
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import android.webkit.SslErrorHandler
import android.net.http.SslError
import ch.opumlabs.opumbrowser.web.WebSslView
import android.net.http.SslCertificate
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.web.WebCrashView
import android.view.View
import java.lang.Exception
import ch.opumlabs.opumbrowser.web.WebNestView.SslViewCallbacks
import ch.opumlabs.opumbrowser.web.WebNestView.CrashViewCallbacks
import ch.opumlabs.opumbrowser.web.WebNestView.QuickPanelCallbacks

internal fun WebNestView.addSslView() {
    val sslErrorHandler = errors.sslHandlerAdd
    val sslError = errors.sslErrorAdd
    errors.sslHandlerAdd = null
    errors.sslErrorAdd = null
    if (!errors.sslShown) {
        removeSslView()
        return
    }
    val webSslView = errors.sslView ?: return
    addView(webSslView, -1, -1)
    errors.sslHandlerShow = sslErrorHandler
    errors.sslErrorShow = sslError
    errors.sslPendingHost = try { android.net.Uri.parse(sslError?.url ?: "").host } catch (_: Exception) { null }
    val handler = uiHandler ?: return
    handler.post { showSslView() }
}

internal fun WebNestView.showSslView() {
    val sslErrorHandler = errors.sslHandlerShow
    val sslError = errors.sslErrorShow
    errors.sslHandlerShow = null
    errors.sslErrorShow = null
    if (errors.sslShown) {
        showSslError(sslErrorHandler, sslError)
    } else {
        removeSslView()
    }
}

internal fun WebNestView.removeCrashViewTask() {
    val crashUrlIn = this.errors.crashUrlIn
    this.errors.crashUrlIn = null
    if (!errors.crashShown) {
        removeCrashView(null)
        return
    }
    if (errors.crashView == null) {
        val webCrashView = WebCrashView(context)
        errors.crashView = webCrashView
        webCrashView.setListener(CrashViewCallbacks())
        errors.crashUrlAdd = crashUrlIn
        val handler = uiHandler
        if (handler == null) {
            return
        }
        handler.post { addCrashView() }
    }
}

internal fun WebNestView.addCrashView() {
    val crashUrlAdd = this.errors.crashUrlAdd
    this.errors.crashUrlAdd = null
    if (!errors.crashShown) {
        removeCrashView(null)
        return
    }
    val webCrashView = errors.crashView ?: return
    addView(webCrashView, -1, -1)
    errors.crashUrlShow = crashUrlAdd
    val handler = uiHandler ?: return
    handler.post { showCrashView() }
}

internal fun WebNestView.showCrashView() {
    val crashUrlShow = this.errors.crashUrlShow
    this.errors.crashUrlShow = null
    if (!errors.crashShown) {
        removeCrashView(null)
        return
    }
    val webCrashView = errors.crashView ?: return
    webCrashView.crashUrl = crashUrlShow
    errors.crashView?.applyPadding()
    errors.crashView?.setVisibility(View.VISIBLE)
}

internal fun WebNestView.removeQuickPanelTask() {
    if (!startPage) {
        removeQuickPanel()
        return
    }
    if (startHost != null) return
    val activity = context as? WebViewActivity
    if (activity != null && ch.opumlabs.opumbrowser.start.StartPageHost.wanted(context)) {
        // the native start page (debug builds while the rewrite is under way)
        val host = ch.opumlabs.opumbrowser.start.StartPageHost(context, BrowserStartActions(activity))
        startHost = host
        addView(host, -1, -1)
        return
    }
    if (quickPanel == null && quickPanelNew == null) {
        quickPanelNew = QuickView(context)
        val handler = uiHandler
        if (handler == null) {
            return
        }
        handler.post { addQuickPanelTask() }
    }
}

internal fun WebNestView.addQuickPanelTask() {
    val quickView = quickPanelNew
    quickPanelNew = null
    if (!startPage) {
        removeQuickPanel()
        return
    }
    if (quickPanel != null || quickView == null) {
        return
    }
    quickPanel = quickView
    val quickCallbacks = QuickPanelCallbacks()
    quickView.onStartPage = true
    quickView.quickListener = quickCallbacks
    addView(quickView, -1, -1)
    val handler = uiHandler
    if (handler == null) {
        return
    }
    handler.post(quickPanelRefreshTask())
}

internal fun WebNestView.quickPanelRefreshTask(): Runnable {
    fun quickPanelRefreshStep(): Runnable {
        fun refreshQuickPanel() {
            if (!startPage) {
                removeQuickPanel()
                return
            }
            val quickView = quickPanel ?: return
            quickView.refresh()
        }
        return Runnable {
            if (!startPage) {
                removeQuickPanel()
                return@Runnable
            }
            quickPanel?.let { quickView ->
                quickView.setupView()
                val handler = uiHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post { refreshQuickPanel() }
            }
        }
    }
    return Runnable {
        if (!startPage) {
            removeQuickPanel()
            return@Runnable
        }
        quickPanel?.let { quickView ->
            quickView.createButton()
            val handler = uiHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post(quickPanelRefreshStep())
        }
    }
}

internal fun WebNestView.removeSslViewTask() {
    val sslErrorHandler = errors.sslHandlerIn
    val sslError = errors.sslErrorIn
    errors.sslHandlerIn = null
    errors.sslErrorIn = null
    if (!errors.sslShown) {
        removeSslView()
        return
    }
    if (errors.sslView == null) {
        val webSslView = WebSslView(context)
        errors.sslView = webSslView
        webSslView.setListener(SslViewCallbacks())
        errors.sslHandlerAdd = sslErrorHandler
        errors.sslErrorAdd = sslError
        val handler = uiHandler
        if (handler == null) {
            return
        }
        handler.post { addSslView() }
    }
}

internal fun WebNestView.removeCrashView(crashUrl: String?) {
    errors.crashShown = false
    val webCrashView = errors.crashView ?: return
    webCrashView.crashListener = null
    webCrashView.crashedUrl = null
    removeView(errors.crashView)
    errors.crashView = null
    viewListener?.onPageCommit(crashUrl)
}

internal fun WebNestView.removeQuickPanel() {
    startHost?.let { host ->
        host.release()
        removeView(host)
        startHost = null
    }
    val quickView = quickPanel ?: return
    quickView.releaseView()
    removeView(quickPanel)
    quickPanel = null
}

/** The main page failed for a network reason: shows the network error page with the likely cause. */
internal fun WebNestView.showNetError(pageUrl: String?, code: Int, description: String?) {
    if (!alive || startPage) return
    var view = netErrorView
    if (view == null) {
        view = WebNetErrorView(getContext())
        view.onRetry = { removeNetError(); reload() }
        netErrorView = view
        addView(view, -1, -1)
    }
    view.show(pageUrl, code, description)
    view.applyPadding()
    view.setVisibility(View.VISIBLE)
    invalidate()
}

internal fun WebNestView.removeNetError() {
    val view = netErrorView ?: return
    netErrorView = null
    removeView(view)
    invalidate()
}

internal fun WebNestView.removeSslView() {
    errors.sslShown = false
    val webSslView = errors.sslView ?: return
    webSslView.sslHandler?.let { sslErrorHandler ->
        sslErrorHandler.cancel()
        webSslView.sslHandler = null
    }
    webSslView.closeButton?.let { closeButton ->
        closeButton.release()
        webSslView.closeButton = null
    }
    webSslView.sslListener = null
    webSslView.pendingError = null
    removeView(errors.sslView)
    errors.sslView = null
    refreshBarSecurity()
    viewListener?.onScrollStop()
}

internal fun WebNestView.showSslError(sslErrorHandler: SslErrorHandler?, sslError: SslError?) {
    val webSslView = errors.sslView ?: return
    val sslHandler = webSslView.sslHandler
    sslHandler?.cancel()
    webSslView.sslHandler = sslErrorHandler
    webSslView.pendingError = sslError
    webSslView.showError()
    errors.sslView?.applyPadding()
    errors.sslView?.setVisibility(View.VISIBLE)
    refreshBarSecurity()
}

/**
 * The page has a certificate problem (2026-11-28): the warning page is showing, or the user continued past it on
 * this host. The address bar then shows a warning instead of the lock, and the lock sheet says so.
 */
internal fun WebNestView.certProblem(): Boolean {
    if (errors.sslView != null) return true
    val bypassed = errors.sslBypassedHost
    if (bypassed.isNullOrEmpty()) return false
    val host = try { (url ?: "").toUri().host } catch (_: Exception) { null }
    return bypassed == host
}

/** The certificate the warning page is about (null when no warning is showing). */
internal fun WebNestView.warnedCertificate(): android.net.http.SslCertificate? = errors.sslView?.pendingError?.certificate

/** Redraws the address bar's lock or warning after the certificate state changed. */
internal fun WebNestView.refreshBarSecurity() {
    val activity = context as? WebViewActivity ?: return
    if (activity.currentPage === this) activity.pageBars.setBarAddress(activity.pageState.pageUrl)
}

internal fun WebNestView.quickPanelOpen(): Boolean {
    val quickView = quickPanel
    return !(quickView == null || !startPage || quickView.controlPanel == null)
}
