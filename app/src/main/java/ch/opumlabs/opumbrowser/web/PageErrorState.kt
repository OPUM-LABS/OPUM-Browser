package ch.opumlabs.opumbrowser.web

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
import ch.opumlabs.opumbrowser.web.WebCrashView

/**
 * State of one page's error pages: the certificate error (pending, added and shown error with its handler, the host the user continued on) and the crash page, with their views. Held by [WebNestView.errors].
 */
class PageErrorState(private val view: WebNestView) {
    var sslErrorIn: SslError? = null
    var sslHandlerIn: SslErrorHandler? = null
    var sslHandlerAdd: SslErrorHandler? = null
    var sslErrorAdd: SslError? = null
    var sslHandlerShow: SslErrorHandler? = null
    var sslErrorShow: SslError? = null
    /** Host of the certificate error page now shown, and of the last one the user chose "Continue" on (the lock's
     *  security sheet then warns instead of saying "secure"; 2026-11-20). */
    var sslPendingHost: String? = null
    var sslBypassedHost: String? = null
    var crashUrlIn: String? = null
    var crashUrlAdd: String? = null
    var crashUrlShow: String? = null
    var sslView: WebSslView? = null
    var sslShown: Boolean = false
    var crashView: WebCrashView? = null
    var crashShown: Boolean = false


}
