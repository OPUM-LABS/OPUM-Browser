package ch.opumlabs.opumbrowser.view

import ch.opumlabs.opumbrowser.main.AppLog
import android.view.View

import android.content.Context
import android.webkit.ValueCallback
import android.webkit.WebView
import ch.opumlabs.opumbrowser.web.PageSecret

// callers and subclasses hold the context in nullable fields; a null one is a programming error
open class MyWebSafe(context: Context?) : WebView(context!!) {
    init {
        // the space's cookies and site data, before anything is loaded
        ch.opumlabs.opumbrowser.web.WebProfiles.apply(this)
        // pages loaded in the background look like Chrome too; callers that need another agent set it afterwards
        ch.opumlabs.opumbrowser.main.WebData.useChromeAgent(this)
        try {
            setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS)
        } catch (e: Throwable) {
            AppLog.skipped("MyWebSafe.init", e)
        }
        // these load real sites (translation, news, pages read in the background): their bridge is hidden the same
        // way as the page's (secret name, not in frames)
        ch.opumlabs.opumbrowser.web.PageSecret.attachFrameGuard(this)
    }

    @android.annotation.SuppressLint("JavascriptInterface")
    override fun addJavascriptInterface(obj: Any, name: String) {
        super.addJavascriptInterface(obj, PageSecret.bridgeName(name))
    }

    override fun removeJavascriptInterface(name: String) {
        super.removeJavascriptInterface(PageSecret.bridgeName(name))
    }

    override fun evaluateJavascript(script: String, resultCallback: ValueCallback<String>?) {
        super.evaluateJavascript(PageSecret.rewrite(script), resultCallback)
    }
}
