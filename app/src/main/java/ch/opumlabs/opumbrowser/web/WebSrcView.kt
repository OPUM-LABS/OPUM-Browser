package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebNestView.WebViewListener
import android.content.Context

class WebSrcView(context: Context?) : MyWebSafe(context) {
    var webListener: WebViewListener? = null

    public override fun computeVerticalScrollExtent(): Int {
        val extent = super.computeVerticalScrollExtent()
        return extent
    }

    public override fun computeVerticalScrollOffset(): Int {
        return super.computeVerticalScrollOffset()
    }

    public override fun computeVerticalScrollRange(): Int {
        val range = super.computeVerticalScrollRange()
        return range
    }

    override fun destroy() {
        super.destroy()
        webListener = null
    }

    public override fun onScrollChanged(scrollX: Int, scrollY: Int, oldScrollX: Int, oldScrollY: Int) {
        super.onScrollChanged(scrollX, scrollY, oldScrollX, oldScrollY)
        webListener?.onProgress(scrollY)
    }

    fun setListener(webViewListener: WebViewListener?) {
        webListener = webViewListener
    }
}
