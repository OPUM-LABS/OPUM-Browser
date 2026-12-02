package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainDownSvc
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.os.Environment
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.addFileItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownImageListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

object DownSaveImage {

    /**
     * Downloads image `index` of the list into a temp file under `str`, moves it to its target folder and
     * records it in the download list. Failures go to [.b] which schedules a retry.
     */
    @JvmStatic
    fun saveImageAt(
        context: Context?,
        imageItems: ArrayList<ImageItem?>,
        tmpDir: String?,
        index: Int,
        isSecret: Boolean,
        sessionId: Long,
        retryCount: Int,
        triesLeft: Int,
        downImageListener: DownImageListener
    ) {
        if (index < 0 || index >= imageItems.size) {
            return
        }
        val item = imageItems[index]
        if (item == null) {
            return
        }
        if (item.url.isNullOrEmpty() || item.fileName.isNullOrEmpty()) {
            if (downImageListener.isRunning) {
                item.state = 4
                downImageListener.onImagesSaved(imageItems, isSecret)
            }
            return
        }
        item.state = 1
        val conn = StreamUtil.openHttpConnection(0, 0, context, item.url, item.referer, false)
        if (conn == null) {
            if (downImageListener.isRunning) {
                fetchImage(context, imageItems, tmpDir, index, isSecret, sessionId, 0, triesLeft, item, null, false, downImageListener)
            }
            return
        }
        var tmpPath: String? = null
        var retry = retryCount
        var tries = triesLeft
        var redirect: String? = null
        var wrote = false
        var ok = false
        var `in`: InputStream? = null
        var out: OutputStream? = null
        try {
            tmpPath = tmpDir + "/" + item.fileName + index
            conn.doInput = true
            conn.connect()
            val state = StreamUtil.retryKind(conn.responseCode)
            retry = 0
            if (state == 1) {
                // server busy: retry later
                retry = retryCount + 1
            } else if (state == 2) {
                val location = conn.getHeaderField("Location")
                if (URLUtil.isNetworkUrl(location) && location != item.url) {
                    redirect = location
                }
            } else {
                `in` = conn.inputStream
                out = StreamUtil.openFileOutput(tmpPath, false)
                val buffer = ByteArray(1024)
                try {
                    while (downImageListener.isRunning) {
                        val n = `in`.read(buffer, 0, 1024)
                        if (n == -1) {
                            break
                        }
                        (out ?: throw java.io.IOException("no output stream")).write(buffer, 0, n)
                        tries = 0
                        wrote = true
                    }
                } catch (_: EOFException) {
                }
                ok = downImageListener.isRunning
            }
        } catch (_: Exception) {
            ok = false
        }
        if (out != null) {
            try {
                out.close()
            } catch (_: Exception) {
            }
        }
        if (`in` != null) {
            try {
                `in`.close()
            } catch (_: Exception) {
            }
        }
        conn.disconnect()
        if (ok) {
            val saved = tmpPath
            ok = saved != null && DownSaveImage.saveFile(context, item, saved, isSecret, sessionId)
        }
        if (!downImageListener.isRunning) {
            return
        }
        if (ok) {
            item.state = 3
            downImageListener.onImagesSaved(imageItems, isSecret)
            return
        }
        fetchImage(context, imageItems, tmpDir, index, isSecret, sessionId, retry, tries, item, redirect, wrote, downImageListener)
    }

    /** Moves the downloaded temp file into place (renaming animated images to .gif) and records it.  */
    private fun saveFile(
        context: Context?,
        item: ImageItem,
        tmpPath: String,
        isSecret: Boolean,
        sessionId: Long
    ): Boolean {
        val length = File(tmpPath).length()
        if (length <= 0) {
            return false
        }
        val uri = MainUri.createUri(context, item.dirPath, item.dirName, item.fileName)
        if (uri == null || !StreamUtil.moveFileOrUri(context, tmpPath, uri.uriString)) {
            return false
        }
        var gifUri: UriItem? = null
        if (item.isGif) {
            var name = uri.name
            if (ImageUtil.isAnimatedImage(context, uri.uriString) && !name.isNullOrEmpty()) {
                val dot = name.lastIndexOf('.')
                if (dot > 0 && dot < name.length) {
                    name = name.substring(0, dot)
                }
                gifUri = MainUri.createUri(context, item.dirPath, item.dirName, name + ".gif")
                if (gifUri != null && !MainUri.moveUri(context, uri.uriString, gifUri.uriString, true, true)) {
                    gifUri = null
                }
            }
        }
        val dirPath: String?
        val dirName: String?
        if (MainUri.isContentUri(item.dirPath)) {
            dirPath = item.dirPath
            dirName = item.dirName
        } else {
            val sb = StringBuilder().append(item.dirPath).append("/")
            sb.append(Environment.DIRECTORY_DOWNLOADS)
            if (item.dirName.isNullOrEmpty()) {
                dirPath = sb.toString()
                dirName = Environment.DIRECTORY_DOWNLOADS
            } else {
                sb.append("/")
                sb.append(item.dirName)
                dirPath = sb.toString()
                dirName = item.dirName
            }
        }
        val target = if (gifUri != null) gifUri else uri
        target.dirPath = dirPath
        target.dirName = dirName
        target.size = length
        addFileItem(context, item.url, item.referer, target, isSecret, sessionId)
        return true
    }

    /**
     * Schedules the next attempt for an image that did not download: wait 10 s while the server is busy
     * (`retry` counts those, up to 360), follow a redirect, retry once without the referer, or retry
     * after 2 s up to ZoneSettings.retryDown.value times. Otherwise the image is marked failed.
     */
    @JvmStatic
    fun fetchImage(
        context: Context?,
        imageItems: ArrayList<ImageItem?>,
        tmpPath: String?,
        index: Int,
        isSecret: Boolean,
        sessionId: Long,
        retry: Int,
        triesLeft: Int,
        imageItem: ImageItem,
        url: String?,
        wrote: Boolean,
        downImageListener: DownImageListener
    ) {
        var tries = triesLeft
        val delay: Long
        if (retry > 0) {
            if (retry >= 360) {
                imageItem.state = 4
                downImageListener.onImagesSaved(imageItems, isSecret)
                return
            }
            delay = 10000
        } else if (!url.isNullOrEmpty()) {
            imageItem.url = url
            delay = 0
        } else if (!wrote && !imageItem.referer.isNullOrEmpty()) {
            imageItem.referer = null
            delay = 0
        } else if (tries < ZoneSettings.retryDown.value) {
            tries++
            delay = 2000
        } else {
            imageItem.state = 4
            downImageListener.onImagesSaved(imageItems, isSecret)
            return
        }
        try {
            if (delay == 0L) {
                Background.run(
                    context,
                    SaveImagesStep(
                        index,
                        retry,
                        tries,
                        sessionId,
                        context,
                        downImageListener,
                        imageItem,
                        tmpPath,
                        imageItems,
                        isSecret
                    )
                )
                return
            }
            val handler = downImageListener.uiHandler()
            if (handler == null) {
                imageItem.state = 4
                downImageListener.onImagesSaved(imageItems, isSecret)
                return
            }
            handler.postDelayed(
                ImagesSavedTask(
                    index,
                    retry,
                    tries,
                    sessionId,
                    context,
                    downImageListener,
                    imageItem,
                    tmpPath,
                    imageItems,
                    isSecret
                ), delay
            )
        } catch (_: OutOfMemoryError) {
            imageItem.state = 4
            downImageListener.onImagesSaved(imageItems, isSecret)
        }
    }

    internal class ImagesSavedTask(val index: Int,
                                   val retry: Int,
                                   val tries: Int,
                                   val sessionId: Long,
                                   val context: Context?,
                                   val downImageListener: DownImageListener,
                                   val imageItem: ImageItem,
                                   val path: String?,
                                   val items: ArrayList<MainDownSvc.ImageItem?>,
                                   val isSecret: Boolean
    ) : Runnable {
        override fun run() {
            val context = this.context
            val items = this.items
            val path = this.path
            val index = this.index
            val isSecret = this.isSecret
            val sessionId = this.sessionId
            val retry = this.retry
            val tries = this.tries
            val imageItem = this.imageItem
            val downImageListener = this.downImageListener
            try {
                Background.run(
                    context,
                    SaveImagesStep(
                        index,
                        retry,
                        tries,
                        sessionId,
                        context,
                        downImageListener,
                        imageItem,
                        path,
                        items,
                        isSecret
                    )
                )
            } catch (_: OutOfMemoryError) {
                imageItem.state = 4
                downImageListener.onImagesSaved(items, isSecret)
            }
        }
    }

    internal class SaveImagesStep(val index: Int,
                                  val retry: Int,
                                  val tries: Int,
                                  val sessionId: Long,
                                  val context: Context?,
                                  val downImageListener: DownImageListener,
                                  val imageItem: ImageItem,
                                  val tmpPath: String?,
                                  val items: ArrayList<MainDownSvc.ImageItem?>,
                                  val isOk: Boolean
    ) : Runnable {
        override fun run() {
            val items = this.items
            val downImageListener = this.downImageListener
            if (downImageListener.isRunning) {
                try {
                    saveImageAt(
                        context,
                        items,
                        tmpPath,
                        index,
                        isOk,
                        sessionId,
                        retry,
                        tries,
                        downImageListener
                    )
                } catch (_: OutOfMemoryError) {
                    imageItem.state = 4
                    downImageListener.onImagesSaved(items, isOk)
                }
            }
        }
    }
}
