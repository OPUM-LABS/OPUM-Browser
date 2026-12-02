package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import android.webkit.URLUtil
import java.lang.Exception
import java.util.ArrayList

internal fun WebNestView.noteVideoSource(match: String?, poster: String?, newPoster: String?) {
    var poster = poster
    try {
        if (!URLUtil.isNetworkUrl(poster)) {
            if (!URLUtil.isNetworkUrl(newPoster)) {
                return
            } else {
                poster = newPoster
            }
        }
        val urls = this.media.videoUrls
        if (urls.isNullOrEmpty()) {
            return
        }
        val videoUrls = urls
        val size = videoUrls.size
        var videoIndex = 0
        for (script in videoUrls) {
            if (match == null) {
                return
            }
            if (script != null && script.contains(match)) {
                if (media.videoPosters == null || videoIndex >= (this.media.videoUrls?.size ?: 0)) {
                    return
                } else {
                    media.videoPosters?.set(videoIndex, poster)
                }
            }
            videoIndex++
        }
    } catch (e: Exception) {
        AppLog.skipped("WebNestView.noteVideoSource", e)
    }
}

internal fun WebNestView.addFailedImage(url: String?) {
    try {
        if (media.videoUrls == null || url.isNullOrEmpty()) {
            return
        }
        val failedImages = this.media.failedImages
        if (failedImages == null) {
            val newList: ArrayList<String?> = ArrayList()
            this.media.failedImages = newList
            newList.add(url)
        } else {
            if (failedImages.contains(url)) {
                return
            }
            this.media.failedImages?.add(url)
        }
    } catch (e: Exception) {
        AppLog.skipped("WebNestView.addFailedImage", e)
    }
}

internal fun WebNestView.addDownloadedVideo(imageOpenUrl: String?, video: Boolean) {
    if (!video) {
        try {
            if (media.videoUrls == null) {
                return
            }
        } catch (_: Exception) {
            return
        }
    }
    if (imageOpenUrl.isNullOrEmpty()) {
        return
    }
    val downloadedVideos = this.media.downloadedVideos
    if (downloadedVideos == null) {
        val newList: ArrayList<String?> = ArrayList()
        this.media.downloadedVideos = newList
        newList.add(imageOpenUrl)
    } else {
        if (downloadedVideos.contains(imageOpenUrl)) {
            return
        }
        this.media.downloadedVideos?.add(imageOpenUrl)
    }
}

internal fun WebNestView.videoIndex(url: String?): Int {
    try {
        val videoUrls = this.media.videoUrls
        if (videoUrls.isNullOrEmpty()) {
            return -1
        }
        return videoUrls.indexOf(url)
    } catch (_: Exception) {
        return -1
    }
}

internal fun WebNestView.videoPoster(index: Int): String? {
    try {
        val videoPosters = this.media.videoPosters
        if (videoPosters.isNullOrEmpty() || index < 0 || index >= videoPosters.size) {
            return null
        }
        return videoPosters[index]
    } catch (_: Exception) {
        return null
    }
}

internal fun WebNestView.videoPageUrl(index: Int): String? {
    try {
        val videoPageUrls = this.media.videoPageUrls
        if (videoPageUrls.isNullOrEmpty() || index < 0 || index >= videoPageUrls.size) {
            return null
        }
        return videoPageUrls[index]
    } catch (_: Exception) {
        return null
    }
}
