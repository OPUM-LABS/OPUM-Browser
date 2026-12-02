package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.Background
import java.util.ArrayList
import java.util.Comparator
import android.content.Context
import android.os.Handler
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import java.text.SimpleDateFormat
import java.time.format.DateTimeFormatter

open class QuickNews(rfcDates: Boolean) {
    var appContext: Context? = null
    var newsListener: NewsListListener? = null
    var mainHandler: Handler? = null
    var feedUrl: String? = null
    var datePattern: String?
    var dateFormat: SimpleDateFormat? = null
    var dateFormatter: DateTimeFormatter? = null
    var prevDate: String? = null

    interface NewsListListener {
        fun onTranslated(list: MutableList<QuickAdapter.QuickItem?>?)

        fun onList(list: MutableList<QuickAdapter.QuickItem?>?, isOk: Boolean)

        fun onProgress(progress: Int)
    }

    class SortNews : Comparator<QuickItem?> {
        override fun compare(first: QuickItem?, second: QuickItem?): Int {
            val quickItem = first
            val other = second
            if (quickItem == null) {
                return if (other == null) 0 else 1
            }
            if (other == null) {
                return -1
            }
            val time = quickItem.time
            val timeNow = other.time
            if (time == timeNow) {
                return 0
            }
            return if (time > timeNow) -1 else 1
        }
    }

    class SortPos : Comparator<QuickItem?> {
        override fun compare(first: QuickItem?, second: QuickItem?): Int {
            val quickItem = first
            val other = second
            if (quickItem == null) {
                return if (other == null) 0 else -1
            }
            if (other == null) {
                return 1
            }
            val blockStart = quickItem.blockStart
            val blockStartNow = other.blockStart
            if (blockStart < 0) {
                return if (blockStartNow < 0) 0 else -1
            }
            return if (blockStartNow < 0 || blockStart >= blockStartNow) 1 else -1
        }
    }

    init {
        this.datePattern = if (rfcDates) "EEE, dd MMM yyyy HH:mm:ss" else "yyyy.MM.dd HH:mm:ss"
    }

    open fun start(
        context: Context?,
        handler: Handler?,
        url: String?,
        newsListListener: NewsListListener?
    ) {
        appContext = context
        newsListener = newsListListener
        mainHandler = handler
        feedUrl = url
    }

    open fun release() {
        appContext = null
        newsListener = null
        mainHandler = null
        feedUrl = null
        datePattern = null
        dateFormat = null
        dateFormatter = null
        prevDate = null
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(appContext, runnable)
    }

    companion object {
        @JvmStatic
        fun withHeader(quickItems: ArrayList<QuickItem?>?): MutableList<QuickAdapter.QuickItem?> {
            var newsIndex = 0
            if (quickItems.isNullOrEmpty()) {
                val items: ArrayList<QuickAdapter.QuickItem?> = ArrayList()
                val quickItem = QuickItem()
                quickItem.itemKind = 5
                quickItem.newsIndex = 0
                items.add(quickItem)
                val headerItem = QuickItem()
                headerItem.itemKind = 6
                headerItem.newsIndex = 1
                items.add(headerItem)
                val gapItem = QuickItem()
                gapItem.itemKind = 8
                headerItem.newsIndex = 2
                items.add(gapItem)
                return items
            }
            val moreItem = QuickItem()
            moreItem.itemKind = 5
            quickItems.add(0, moreItem)
            val endGap = QuickItem()
            endGap.itemKind = 8
            quickItems.add(endGap)
            val size = quickItems.size
            var index = 0
            while (index < size) {
                val quickItem = quickItems[index]
                index++
                if (quickItem != null) {
                    quickItem.newsIndex = newsIndex
                    newsIndex++
                }
            }
            return quickItems
        }
    }
}
