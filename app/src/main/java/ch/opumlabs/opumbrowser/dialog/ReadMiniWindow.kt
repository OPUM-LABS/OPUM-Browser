package ch.opumlabs.opumbrowser.dialog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.RectF
import android.widget.RelativeLayout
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
import kotlin.Int

/**
 * The reader's mini window: its place and size, the drag limits and offsets, how it is drawn, and its open / close animation. Held by [DialogViewRead.miniWin].
 */
class ReadMiniWindow(private val reader: DialogViewRead) {
    var miniLayoutParams: RelativeLayout.LayoutParams? = null
    var miniRect: RectF? = null
    var miniColor: Int = 0
    var miniPaint: Paint? = null
    var miniX: Int = 0
    var miniY: Int = 0
    var minX: Int = 0
    var minY: Int = 0
    var maxX: Int = 0
    var maxY: Int = 0
    var dragOffsetX: Int = 0
    var dragOffsetY: Int = 0
    var miniAnimValue: Float = 0f
    var miniAnimPosted: Boolean = false
    var miniAnimEnd: Runnable? = Runnable { reader.setValAnimMiniNow() }
    var miniBarShown: Boolean = false
    var miniAnim: ValueAnimator? = null
    var miniMode: Boolean = false
    var miniAnimating: Boolean = false
    var showFromMini: Boolean = false


}
