package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity
import ch.opumlabs.opumbrowser.data.DataUrl.ImgCntItem
import ch.opumlabs.opumbrowser.dialog.DialogLoadImg.LoadImgListener
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.AppIntents.imageViewerIntent
import ch.opumlabs.opumbrowser.main.UrlUtil.hostLabelUpper
import ch.opumlabs.opumbrowser.web.WebEmgTask
import ch.opumlabs.opumbrowser.web.WebEmgTask.EmgTaskListener
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Loader for the gallery site handled by [WebEmgTask] (opened by `WebViewActivity` when "Save all images" runs on that
 * site): runs the task on a hidden page, then opens the image viewer with the found pictures
 * (`EXTRA_LOAD_TYPE` 1). The sheet and its state machine are in [SiteLoadDialog]; this class owns the task and
 * keeps the old task listener. Compose now; same constructor, shows itself.
 */
class DialogLoadEmg(
    webViewActivity: WebViewActivity?,
    webNestView: WebNestView?,
    url: String?,
    forceLoad: Boolean,
    loadImgListener: LoadImgListener?,
) : SiteLoadDialog(webViewActivity, webNestView, url, forceLoad, loadImgListener) {
    var emgTask: WebEmgTask? = null

    override fun createTask() {
        emgTask = WebEmgTask(appContext, webNest, showResultStep())
    }

    override fun taskProgress(): Int? = emgTask?.loadProgress()

    override fun taskStep() {
        emgTask?.readPage()
    }

    override fun taskStop() {
        emgTask?.release()
        emgTask = null
    }

    private fun showResultStep(): EmgTaskListener {
        return object : EmgTaskListener {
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

            override fun onResult(links: ArrayList<String?>?, position: Int, count: Int, title: String?) {
                var siteName: String?
                val task = emgTask
                if (task == null || loadState == 2) {
                    return
                }
                val isDone = false
                loadState = 0
                if (links.isNullOrEmpty() || count == 0 || title.isNullOrEmpty()) {
                    this@DialogLoadEmg.loadFailed = false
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
                if (emgTask != null) {
                    loadState = 2
                    if (links.isNullOrEmpty() || count == 0 || title.isNullOrEmpty()) {
                        var loadFailed = this@DialogLoadEmg.loadFailed
                        if (!loadFailed) {
                            this@DialogLoadEmg.loadFailed = false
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
                    val urls: ArrayList<String?> = ArrayList()
                    val thumbUrls: ArrayList<String?> = ArrayList()
                    for (index in 0..<count) {
                        val label = index.toString() + ".jpg"
                        if (index == position) {
                            urls.add(title)
                        } else {
                            urls.add(label)
                        }
                        thumbUrls.add(label)
                    }
                    val size = links.size
                    var index = 0
                    while (index < size) {
                        val url = links[index]
                        index++
                        val dashIndex = if (!url.isNullOrEmpty()) url.lastIndexOf('-') else 0
                        val pageStart = if (!url.isNullOrEmpty() && dashIndex != -1) (dashIndex + 1) else 0
                        val pageNumber = if (!url.isNullOrEmpty() && dashIndex != -1 && pageStart < url.length) (parseIntSafe(url.substring(pageStart)) - 1) else 0
                        if (!url.isNullOrEmpty() && dashIndex != -1 && pageStart < url.length && pageNumber != position && pageNumber >= 0 && pageNumber < urls.size) {
                            thumbUrls.set(pageNumber, url)
                        }
                    }
                    val imgCntItem = ImgCntItem()
                    imgCntItem.jpgCount = count
                    val dataUrl = DataUrl.instance(appContext)
                    dataUrl.urls = urls
                    dataUrl.thumbUrls = thumbUrls
                    val intent = imageViewerIntent(appContext)
                    intent.putExtra(Extras.KIND, ImageViewerActivity.WEB_IMAGES)
                    val pageUrl = this@DialogLoadEmg.pageUrl
                    val webNest = this@DialogLoadEmg.webNest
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
                    intent.putExtra("EXTRA_REFERER", this@DialogLoadEmg.pageUrl)
                    intent.putExtra("EXTRA_PRELOAD", true)
                    intent.putExtra("EXTRA_LOAD_TYPE", 1)
                    hostActivity?.startActivity(intent)
                    loadListener?.onClose(isDone)
                }
            }
        }
    }
    companion object {
    }
}
