package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.main.ScreenUtil.detachFromParent
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.web.WebNestFrame
import ch.opumlabs.opumbrowser.web.WebNestLayout
import android.content.Context
import java.lang.Exception

class WebNestLayout(context: Context) : FrameLayout(context) {
    fun moveFrameTo(webNestFrame: WebNestFrame?, position: Int) {
        var position = position
        if (webNestFrame != null) {
            try {
                detachFromParent(webNestFrame)
                if (position < 0) {
                    position = 0
                } else if (position > getChildCount()) {
                    position = getChildCount()
                }
                addViewInLayout(webNestFrame, position, LayoutParams(MATCH_PARENT, MATCH_PARENT), true)
            } catch (e: Exception) {
                AppLog.skipped("WebNestLayout.moveFrameTo", e)
            }
        }
    }
}
