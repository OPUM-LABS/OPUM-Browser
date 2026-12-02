package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.util.AttributeSet
import android.view.ViewStructure
import android.webkit.WebView

open class MyWebView : WebView {
    // subclasses and callers hold the context in nullable fields; a null one is a programming error
    constructor(context: Context?) : super(context!!)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    init {
        // the space's cookies and site data, before anything is loaded
        ch.opumlabs.opumbrowser.web.WebProfiles.apply(this)
    }

    override fun onProvideAutofillVirtualStructure(viewStructure: ViewStructure?, flags: Int) {
        if (viewStructure == null) {
            return
        }
        try {
            super.onProvideAutofillVirtualStructure(viewStructure, flags)
        } catch (e: Throwable) {
            AppLog.skipped("MyWebView.onProvideAutofillVirtualStructure", e)
        }
    }

    override fun onProvideVirtualStructure(viewStructure: ViewStructure?) {
        if (viewStructure == null) {
            return
        }
        try {
            super.onProvideVirtualStructure(viewStructure)
        } catch (e: Throwable) {
            AppLog.skipped("MyWebView.onProvideVirtualStructure", e)
        }
    }
}
