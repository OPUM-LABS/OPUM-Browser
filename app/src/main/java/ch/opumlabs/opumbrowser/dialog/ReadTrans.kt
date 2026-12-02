package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.TranslateState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAgent.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookMemo.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.get
import ch.opumlabs.opumbrowser.main.MainTransText
import ch.opumlabs.opumbrowser.main.PageScripts.translateJs
import ch.opumlabs.opumbrowser.web.WebTransControl
import kotlin.Boolean
import kotlin.String

/**
 * Translation in the reader: the state of the translate script and its cached results, the chosen language, the language dialog and the translate controls. Held by [DialogViewRead.translation].
 */
class ReadTrans(private val reader: DialogViewRead) {
    var transFromSpeak: Boolean = false
    var transListJson: String? = null
    var transClassResult: String? = null
    var transControl: WebTransControl? = null
    var transDialog: DialogViewTrans? = null
    var transApplied: Boolean = false
    var transJsPending: Boolean = false
    var transJsCache: String? = null
    var transState: TranslateState = TranslateState.IDLE
    var transLang: String? = null
    var transPickLast: String? = null
    var transBannerClass: String? = null
    var transRunning: Boolean = false
    var transLangDialog: DialogTransLang? = null
    var transDone: Boolean = false
    var transText: MainTransText? = null
    var sheetTransControl: WebTransControl? = null
    var autoTrans: Boolean = false
    var actionTransResult: String? = null

    val transJs: String?
        get() {
            if (!transJsCache.isNullOrEmpty()) {
                return transJsCache
            }
            return translateJs(transBannerClass)
        }
}
