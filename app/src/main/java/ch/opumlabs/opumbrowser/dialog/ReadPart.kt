package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.JsAssets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.ArrayList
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
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import kotlin.Boolean
import kotlin.Int
import kotlin.String
import kotlin.math.max
import kotlin.math.min

/**
 * Reading part of the page aloud: the selected range (start and end paragraph and offset) and the script that marks it. Held by [DialogViewRead.partRead].
 */
class ReadPart(private val reader: DialogViewRead) {
    var partPlay: Boolean = false
    var partStart: Int = 0
    var partStartPos: Int = 0
    var partEnd: Int = 0
    var partEndPos: Int = 0
    var partPlayResult: String? = null

    /** Read aloud from the selection: where it starts and ends (assets/js/read_selection*.js). */
    val partJs: String
        get() = JsAssets.text(if (reader.translation.autoTrans) "read_selection_trans" else "read_selection")

    val partList: MutableList<ReadItem?>?
        get() {
            val startPart = this.partStart
            val startPos = this.partStartPos
            val endPart = this.partEnd
            val endPos = this.partEndPos
            val partCount = (endPart - startPart) + 1
            var readItems: ArrayList<ReadItem?>? = null
            for (offset in 0..<partCount) {
                val paragraph = offset + startPart
                val paragraphList = reader.paragraphList
                val readItem =
                    if (paragraphList == null || paragraph < 0 || paragraph >= paragraphList.size) null else paragraphList[paragraph]
                if (readItem != null) {
                    var partText = if (reader.translation.autoTrans) readItem.transText else readItem.articleTitle
                    val length = if (partText != null) partText.length else 0
                    if (partText != null && length != 0) {
                        val cutStart = if (paragraph == startPart) max(0, startPos) else 0
                        val cutEnd = if (paragraph == endPart) min(length, endPos) else length
                        if (cutStart < cutEnd) {
                            if (cutStart != 0 || cutEnd != length) {
                                partText = partText.substring(cutStart, cutEnd)
                            }
                            val readItem2 = ReadItem()
                            readItem2.index = readItem.index
                            readItem2.end = cutStart
                            if (reader.translation.autoTrans) {
                                readItem2.transText = partText
                            } else {
                                readItem2.articleTitle = partText
                            }
                            if (readItems == null) {
                                readItems = ArrayList()
                            }
                            readItems.add(readItem2)
                        }
                    }
                }
            }
            return readItems
        }
}
