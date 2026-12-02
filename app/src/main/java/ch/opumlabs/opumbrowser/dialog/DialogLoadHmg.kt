package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg.LoadImgListener
import ch.opumlabs.opumbrowser.main.AppIntents.imageViewerIntent
import ch.opumlabs.opumbrowser.main.UrlUtil.hostLabelUpper
import ch.opumlabs.opumbrowser.web.WebHmgTask
import ch.opumlabs.opumbrowser.web.WebHmgTask.HmgTaskListener
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Loader for the gallery site handled by [WebHmgTask] (opened by `WebViewActivity` when "Save all images" runs on that
 * site): runs the task on a hidden page, then opens the image viewer with the found pictures
 * (`EXTRA_LOAD_TYPE` 2). The sheet and its state machine are in [SiteLoadDialog]; this class owns the task and
 * keeps the old task listener. Compose now; same constructor, shows itself.
 */
class DialogLoadHmg(
    webViewActivity: WebViewActivity?,
    webNestView: WebNestView?,
    url: String?,
    forceLoad: Boolean,
    loadImgListener: LoadImgListener?,
) : SiteLoadDialog(webViewActivity, webNestView, url, forceLoad, loadImgListener) {
    var hmgTask: WebHmgTask? = null

    override fun createTask() {
        hmgTask = WebHmgTask(appContext, webNest, showResultStep())
    }

    override fun taskProgress(): Int? = hmgTask?.loadProgress()

    override fun taskStep() {
        hmgTask?.readPage()
    }

    override fun taskStop() {
        hmgTask?.release()
        hmgTask = null
    }

    private fun showResultStep(): HmgTaskListener {
        return object : HmgTaskListener {
            override fun onFailed() {
                loadState = 2
                showResult(false, false, false)
            }

            override fun onLoading() {
                if (loadState == 2) {
                    return
                }
                loadState = 1
            }

            override fun onResult(urls: ArrayList<String?>?, thumbs: ArrayList<String?>?, position: Int) {
                var siteName: String?
                val task = hmgTask
                if (task == null || loadState == 2) {
                    return
                }
                val isDone = false
                loadState = 0
                if (urls.isNullOrEmpty()) {
                    this@DialogLoadHmg.loadFailed = false
                    val progress = task.loadProgress()
                    if (progress < 100) {
                        onProgress(progress)
                        return
                    } else if (progressMode) {
                        progressMode = false
                        onProgress(progress)
                        return
                    }
                }
                if (hmgTask != null) {
                    loadState = 2
                    if (urls.isNullOrEmpty()) {
                        var loadFailed = this@DialogLoadHmg.loadFailed
                        if (!loadFailed) {
                            this@DialogLoadHmg.loadFailed = false
                            loadFailed = false
                        }
                        if (task.netError) {
                            showResult(false, true, false)
                            return
                        } else if (loadFailed) {
                            showResult(false, false, true)
                            return
                        } else {
                            showResult(false, false, false)
                            return
                        }
                    }
                    if (opening || hostActivity == null) {
                        return
                    }
                    opening = true
                    val imgCntItem = ImgCntItem()
                    imgCntItem.webpCount = urls.size
                    val dataUrl = DataUrl.instance(appContext)
                    dataUrl.urls = urls
                    dataUrl.thumbUrls = thumbs
                    val intent = imageViewerIntent(appContext)
                    intent.putExtra(Extras.KIND, ImageViewerActivity.WEB_IMAGES)
                    val pageUrl = this@DialogLoadHmg.pageUrl
                    val webNest = this@DialogLoadHmg.webNest
                    if (webNest != null) {
                        siteName = UrlUtil.siteNameOf(webNest.title, true)
                        if (siteName.isNullOrEmpty()) {
                            siteName = UrlUtil.hostLabelUpper(UrlUtil.hostNameOf(pageUrl, true))
                        }
                    } else {
                        siteName = UrlUtil.hostLabelUpper(UrlUtil.hostNameOf(pageUrl, true))
                    }
                    intent.putExtra("EXTRA_NAME", siteName)
                    intent.putExtra("EXTRA_INDEX", position)
                    intent.putExtra("EXTRA_PAGE", 1)
                    intent.putExtra("EXTRA_REFERER", this@DialogLoadHmg.pageUrl)
                    intent.putExtra("EXTRA_PRELOAD", true)
                    intent.putExtra("EXTRA_LOAD_TYPE", 2)
                    hostActivity?.startActivity(intent)
                    loadListener?.onClose(isDone)
                }
            }
        }
    }
    companion object {
    }
}
