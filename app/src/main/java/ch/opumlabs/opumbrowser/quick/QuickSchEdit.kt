package ch.opumlabs.opumbrowser.quick

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.isLandscape
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickView.QuickViewListener
import ch.opumlabs.opumbrowser.view.MyWebBody
import ch.opumlabs.opumbrowser.web.WebViewActivity

class QuickSchEdit(
    webViewActivity: WebViewActivity,
    context: Context?,
    editModeParam: Int,
    quickViewListener: QuickViewListener?
) : FrameLayout(webViewActivity) {
    var hostActivity: WebViewActivity?
    var appContext: Context?
    var mainHandler: Handler?
    var viewListener: QuickViewListener?
    var shownView: QuickView? = null
    var shownControl: QuickControl? = null
    var edgeStarted: Boolean = false
    var opening: Boolean
    var editMode: Int
    var newQuickView: QuickView? = null
    var newQuickControl: QuickControl? = null

    private fun createViewsNow() {
        createViews()
    }

    private fun applyEditMode() {
        val editMode = this.editMode
        val quickView = newQuickView
        val quickControl = newQuickControl
        newQuickView = null
        newQuickControl = null
        opening = false
        if (quickView == null || quickControl == null) {
            return
        }
        this.shownView = quickView
        shownControl = quickControl
        val viewActions = quickViewActions()
        quickView.onStartPage = false
        quickView.quickListener = viewActions
        val layoutParams = LayoutParams(MATCH_PARENT, MATCH_PARENT)
        layoutParams.topMargin = MainApp.dp48
        addView(this.shownView, layoutParams)
        addView(shownControl, -1, -1)
        shownControl?.setQuickView(this.shownView)
        quickView.editControl = quickControl
        quickView.editIndex = editMode
        mainHandler?.post(refreshViewTask())
    }

    private fun refreshViewTask(): Runnable {
        fun refreshViewStep(): Runnable {
            fun refreshNow() {
                val quickView = shownView ?: return
                quickView.refresh()
            }
            return Runnable {
                shownView?.let { quickView ->
                    quickView.setupView()
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post { refreshNow() }
                }
            }
        }
        return Runnable {
            shownView?.let { quickView ->
                quickView.createButton()
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(refreshViewStep())
            }
        }
    }

    init {
        this.hostActivity = webViewActivity
        this.appContext = context
        this.viewListener = quickViewListener
        this.opening = true
        this.editMode = editModeParam
        val handler = Handler(Looper.getMainLooper())
        this.mainHandler = handler
        handler.post { createViewsNow() }
    }

    private val uiContext: Context?
        get() {
            val webViewActivity = this.hostActivity
            return if (webViewActivity != null) webViewActivity else this.appContext
        }

    fun createViews() {
        val uiContext = this.uiContext ?: return
        newQuickView = QuickView(uiContext)
        val quickControl = QuickControl(uiContext)
        quickControl.applyMode(false)
        newQuickControl = quickControl
        val handler = mainHandler ?: return
        handler.post { applyEditMode() }
    }

    fun isLandscapeNow(): Boolean {
        val quickViewListener = viewListener
        return if (quickViewListener == null) isLandscape(uiContext) else quickViewListener.isLandscape()
    }

    private fun quickViewActions(): QuickViewListener {
        return object : QuickViewListener {
            override fun isBarUpdatePending(): Boolean {
                return false
            }

            override fun isLandscape(): Boolean {
                return isLandscapeNow()
            }

            override fun showLinkDialog(quickItem: QuickItem?, isFolder: Boolean) {
            }

            override fun hasTransNews(): Boolean {
                return false
            }

            override fun openNewsItem(quickItem: QuickItem?) {
            }

            override fun webBody(): MyWebBody? {
                val quickViewListener = viewListener ?: return null
                return quickViewListener.webBody()
            }

            override fun onPull(x: Float, y: Float, action: Int): Boolean {
                return false
            }

            override fun newsListType(): Int {
                return 0
            }

            override fun setQuickMode(enabled: Boolean) {
                viewListener?.setQuickMode(enabled)
            }

            override fun closeDeleteDialog() {
                viewListener?.closeDeleteDialog()
            }

            override fun runQuickAction2() {
            }

            override fun showEditDialog(quickItem: QuickItem?) {
                viewListener?.showEditDialog(quickItem)
            }

            override fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem?>?) {
            }

            override fun showDeleteDialog(quickItem: QuickItem?, position: Int) {
                viewListener?.showDeleteDialog(quickItem, position)
            }

            override fun isAddingTab(): Boolean {
                return false
            }

            override fun addRssButton() {
            }

            override fun showSettingsMenu(view: View?) {
            }

            override fun openSearchSource(type: Int, url: String?) {
            }

            override fun refreshUpButton() {
            }

            override fun loadSearchItems() {
                viewListener?.loadSearchItems()
            }

            override fun scrollPage() {
            }

            override fun hasNews(): Boolean {
                return false
            }

            override fun loadNews() {
            }

            override fun openFolder(type: Int, left: Int, top: Int, path: String?, color: Int) {
            }
        }
    }

    companion object {
    }
}
