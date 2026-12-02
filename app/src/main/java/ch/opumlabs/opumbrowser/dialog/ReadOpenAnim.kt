package ch.opumlabs.opumbrowser.dialog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.animation.ValueAnimator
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
import kotlin.Boolean

/**
 * The reader sliding in and out: the two animators and their progress. Held by [DialogViewRead.openAnim].
 */
class ReadOpenAnim(private val reader: DialogViewRead) {
    var showAnim: ValueAnimator? = null
    var hideAnim: ValueAnimator? = null
    var showAnimValue: Float = 0f
    var showAnimPosted: Boolean = false
    var showAnimEnd: Runnable? = reader.setValAnimShowTask()
    var hideAnimValue: Float = 0f
    var hideAnimPosted: Boolean = false
    var hideAnimEnd: Runnable? = Runnable { reader.setValAnimHideNow() }


}
