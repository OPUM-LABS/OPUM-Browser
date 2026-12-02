package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.web.WebLoadWrap
import ch.opumlabs.opumbrowser.web.WebLoadWrap.EmgLoadListener
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebEmgLoad
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.web.WebHmgLoad

open class WebLoadWrap {
    interface EmgLoadListener {
        fun onDone()

        fun onImage(index: Int, url: String?)

        fun onFailed()
    }

    open fun release() {
    }

    open fun loadImage(index: Int) {
    }

    open fun onViewHtml(position: Int, url: String?) {
    }

    companion object {
        @JvmStatic
        fun create(
            type: Int,
            mainActivity: MainActivity?,
            viewGroup: ViewGroup?,
            first: String?,
            firstAt: Int,
            single: Boolean,
            emgLoadListener: EmgLoadListener?
        ): WebLoadWrap {
            if (type == 1) {
                return WebEmgLoad(mainActivity, viewGroup, first, firstAt, single, emgLoadListener)
            }
            return if (type == 2) WebHmgLoad(
                mainActivity,
                viewGroup,
                first,
                firstAt,
                single,
                emgLoadListener
            ) else WebLoadWrap()
        }
    }
}
