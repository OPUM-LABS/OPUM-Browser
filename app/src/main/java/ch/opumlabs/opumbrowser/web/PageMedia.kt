package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.injectPhVideoJs
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.PageScripts

/**
 * The videos and downloads one page found: the video addresses with their pages and posters, which of them were
 * downloaded or failed, the face items, and whether the download notice was shown. Held by [WebNestView.media].
 */
class PageMedia(private val view: WebNestView) {
    var downUrl: String? = null
    var downVideo: String? = null
    var videoUrls: ArrayList<String?>? = null
    var videoPageUrls: ArrayList<String?>? = null
    var videoPosters: ArrayList<String?>? = null
    var downloadedVideos: ArrayList<String?>? = null
    var failedImages: ArrayList<String?>? = null
    var faceItems: ArrayList<WebViewActivity.FaceItem?>? = null
    var hasDummyVideo: Boolean = false
    var hasM3u8: Boolean = false
    var videoState: Int = 0
    var downNoti: Boolean = false
        private set
    var downNotiHidden: Boolean = false

    val downFail: MutableList<String?>?
        get() = this.failedImages

    val downList: MutableList<String?>?
        get() = this.videoUrls

    val downPoster: MutableList<String?>?
        get() = this.videoPosters

    val downloaded: MutableList<String?>?
        get() = this.downloadedVideos

    fun resetMedia(faceItems: ArrayList<WebViewActivity.FaceItem?>?) {
        downVideo = null
        videoUrls = null
        videoPageUrls = null
        videoPosters = null
        downloadedVideos = null
        failedImages = null
        this.faceItems = faceItems
        hasDummyVideo = false
        hasM3u8 = false
        videoState = 0
        downNoti = false
        downNotiHidden = false
    }

    fun addPageVideo(downUrl: String?, downVideo: String?, page: String?, poster: String?): Boolean {
        var page = page
        var poster = poster
        if (downVideo != null) {
            try {
                if (WebNestView.isOtherDownUrl(this.downUrl, downUrl)) {
                    this.videoUrls = null
                    videoPageUrls = null
                    videoPosters = null
                    downloadedVideos = null
                    failedImages = null
                    hasDummyVideo = false
                    hasM3u8 = false
                    videoState = 0
                }
                this.downUrl = downUrl
                this.downVideo = downVideo
                val host = hostOf(downUrl, true)
                if (host.isNullOrEmpty()) {
                    this.videoUrls = null
                    videoPageUrls = null
                    videoPosters = null
                    downloadedVideos = null
                    failedImages = null
                    hasDummyVideo = false
                    hasM3u8 = false
                    videoState = 0
                    return false
                }
                if ("vid_dummy" == downVideo) {
                    hasDummyVideo = true
                } else if (downVideo.contains(".m3u8")) {
                    hasM3u8 = true
                }
                if (host.endsWith("facebook.com")) {
                    val videoUrls: ArrayList<String?> = ArrayList()
                    this.videoUrls = videoUrls
                    videoUrls.add(downVideo)
                    videoPageUrls = null
                    videoPosters = null
                    downloadedVideos = null
                    failedImages = null
                    videoState = 1
                    return true
                }
                if (page == null) {
                    page = ""
                }
                if (poster == null) {
                    poster = ""
                }
                if (videoPageUrls == null) {
                    videoPageUrls = ArrayList()
                }
                if (videoPosters == null) {
                    videoPosters = ArrayList()
                }
                val videoUrls = this.videoUrls
                if (videoUrls == null) {
                    val urls: ArrayList<String?> = ArrayList()
                    this.videoUrls = urls
                    urls.add(downVideo)
                    videoPageUrls?.add(page)
                    videoPosters?.add(poster)
                    downloadedVideos = null
                    failedImages = null
                    videoState = 1
                    if (poster.isNullOrEmpty()) {
                        PageScripts.injectPhVideoJs(view, downVideo, host)
                        return true
                    }
                } else {
                    val size = videoUrls.size
                    val urls = videoUrls
                    if (size == 0) {
                        urls.add(downVideo)
                        videoPageUrls?.add(page)
                        videoPosters?.add(poster)
                        videoState = 1
                        if (poster.isNullOrEmpty()) {
                            PageScripts.injectPhVideoJs(view, downVideo, host)
                            return true
                        }
                    } else {
                        val videoIndex = urls.indexOf(downVideo)
                        if (videoIndex != -1) {
                            if (!page.isNullOrEmpty() && videoIndex < (videoPageUrls?.size ?: 0)) {
                                videoPageUrls?.set(videoIndex, page)
                            }
                            if (!poster.isNullOrEmpty() && videoIndex < (videoPosters?.size ?: 0)) {
                                videoPosters?.set(videoIndex, poster)
                                return false
                            }
                        } else {
                            val count = urls.size
                            if (count >= 50) {
                                this.videoUrls?.removeAt(0)
                                if ((videoPageUrls?.size ?: 0) > 0) {
                                    videoPageUrls?.removeAt(0)
                                }
                                if ((videoPosters?.size ?: 0) > 0) {
                                    videoPosters?.removeAt(0)
                                }
                            }
                            this.videoUrls?.add(downVideo)
                            videoPageUrls?.add(page)
                            videoPosters?.add(poster)
                            videoState = urls.size
                            if (poster.isNullOrEmpty() && (count < 5 || host.endsWith("pornhub.com"))) {
                                PageScripts.injectPhVideoJs(view, downVideo, host)
                            }
                        }
                    }
                }
                return true
            } catch (e: Exception) {
                AppLog.skipped("WebNestView.addPageVideo", e)
            }
        }
        return false
    }

    fun setDownNoti(downNoti: Boolean) {
        this.downNoti = downNoti
        downNotiHidden = !downNoti
    }
}
