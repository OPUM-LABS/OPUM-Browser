package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.MainItem
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownZipListener
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

object DownSaveZip {
    /** Downloads one entry of a "save all images" job, with a busy count and a retry count. */
    @JvmStatic
    fun saveNext(
        context: Context?,
        childItems: ArrayList<ChildItem?>,
        index: Int,
        busyCount: Int,
        retriesLeft: Int,
        downZipListener: DownZipListener
    ) {
        if (index < 0 || index >= childItems.size) {
            return
        }
        val item = childItems[index]
        if (item == null) {
            return
        }
        if (item.status == DownStatus.DONE) {
            downZipListener.onSaved(childItems)
            return
        }
        if (item.url.isNullOrEmpty() || item.path.isNullOrEmpty()) {
            if (downZipListener.isRunning) {
                item.status = DownStatus.FAILED
                downZipListener.onSaved(childItems)
            }
            return
        }
        item.status = DownStatus.RUNNING
        val conn = StreamUtil.openHttpConnection(0, 0, context, item.url, item.referer, false)
        if (conn == null) {
            if (downZipListener.isRunning) {
                saveItem(context, childItems, index, 0, retriesLeft, item, null, false, downZipListener)
            }
            return
        }
        var busy = busyCount
        var retries = retriesLeft
        var redirect: String? = null
        var wrote = false
        var ok = false
        var `in`: InputStream? = null
        var out: OutputStream? = null
        try {
            if (File(item.path.orEmpty()).length() > 0) {
                item.path = FileNames.nextFileInFolder(item.path)
            }
            conn.doInput = true
            conn.connect()
            val state = StreamUtil.retryKind(conn.responseCode)
            if (state == 1) {
                busy = busyCount + 1
            } else if (state == 2) {
                busy = 0
                val location = conn.getHeaderField("Location")
                if (URLUtil.isNetworkUrl(location) && location != item.url) {
                    redirect = location
                }
            } else {
                busy = 0
                `in` = conn.inputStream
                out = StreamUtil.openFileOutput(item.path, false)
                val buf = ByteArray(DownSavePath.BUFFER_SIZE) // 64 KB (was 1 KB)
                try {
                    while (downZipListener.isRunning) {
                        val n = `in`.read(buf, 0, 1024)
                        if (n == -1) {
                            break
                        }
                        (out ?: throw java.io.IOException("no output stream")).write(buf, 0, n)
                        wrote = true
                        retries = 0
                    }
                } catch (_: EOFException) {
                }
                ok = downZipListener.isRunning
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
            ok = File(item.path.orEmpty()).length() > 0
        }
        if (!downZipListener.isRunning) {
            return
        }
        if (!ok) {
            saveItem(context, childItems, index, busy, retries, item, redirect, wrote, downZipListener)
            return
        }
        if (!Compress.isImageName(item.path.orEmpty(), true, true)) {
            // Saved without a usable extension: rename to .gif / .jpg by content.
            val path = item.path
            var target: String? = null
            if (!path.isNullOrEmpty()) {
                val gif = ImageUtil.isAnimatedImage(context, path)
                var name = FileNames.parentPathOf(context, path).orEmpty()
                val dot = name.lastIndexOf('.')
                if (dot > 0 && dot < name.length) {
                    name = name.substring(0, dot)
                }
                target = StreamUtil.uriDisplayName(context, path) + "/" + name + (if (gif) ".gif" else ".jpg")
                if (File(target).length() > 0) {
                    target = FileNames.nextFileInFolder(target)
                }
                StreamUtil.moveFileOrUri(context, path, target)
            }
            item.path = target
        }
        item.status = DownStatus.DONE
        downZipListener.onSaved(childItems)
    }

    @JvmStatic
    fun saveAll(
        context: Context?,
        childItems: ArrayList<ChildItem?>,
        type: Int,
        width: Int,
        height: Int,
        downZipListener: DownZipListener
    ) {
        var context = context
        var childItems = childItems
        var downZipListener = downZipListener
        val size = childItems.size
        var index = 0
        while (index < type && downZipListener.isRunning) {
            val itemIndex = (height * index) + width
            if (itemIndex >= size) {
                return
            }
            try {
                saveNext(context, childItems, itemIndex, 0, 0, downZipListener)
            } catch (_: OutOfMemoryError) {
                val childItem = childItems[itemIndex]
                if (childItem == null) {
                    return
                }
                childItem.status = DownStatus.FAILED
                downZipListener.onSaved(childItems)
            }
            index++
        }
    }

    /**
     * Schedules the next attempt for one entry. The busy count counts "server busy" answers (wait 10 s, give up at 360),
     * the retry count counts failed attempts (wait 2 s, give up at ZoneSettings.retryDown.value); a redirect or dropping the referer retries
     * at once.
     */
    @JvmStatic
    fun saveItem(
        context: Context?,
        childItems: ArrayList<ChildItem?>,
        index: Int,
        busy: Int,
        retriesLeft: Int,
        childItem: ChildItem,
        url: String?,
        wrote: Boolean,
        downZipListener: DownZipListener
    ) {
        val delay: Long
        var retries = retriesLeft
        if (busy > 0) {
            if (busy >= 360) {
                childItem.status = DownStatus.FAILED
                downZipListener.onSaved(childItems)
                return
            }
            delay = 10000
        } else if (!url.isNullOrEmpty()) {
            childItem.url = url
            delay = 0
        } else if (!wrote && !childItem.referer.isNullOrEmpty()) {
            childItem.referer = null
            delay = 0
        } else if (retries < ZoneSettings.retryDown.value) {
            retries++
            delay = 2000
        } else {
            childItem.status = DownStatus.FAILED
            downZipListener.onSaved(childItems)
            return
        }
        try {
            if (delay == 0L) {
                DownPool.execute(SaveZipStep(index, busy, retries, context, downZipListener, childItem, childItems)
                )
                return
            }
            val handler = downZipListener.uiHandler()
            if (handler == null) {
                childItem.status = DownStatus.FAILED
                downZipListener.onSaved(childItems)
                return
            }
            handler.postDelayed(
                SavedTask(
                    index,
                    busy,
                    retries,
                    context,
                    downZipListener,
                    childItem,
                    childItems
                ), delay
            )
        } catch (_: OutOfMemoryError) {
            childItem.status = DownStatus.FAILED
            downZipListener.onSaved(childItems)
        }
    }

    internal class SavedTask(val index: Int,
                             val sync: Int,
                             val retries: Int,
                             val context: Context?,
                             val downZipListener: DownZipListener,
                             val childItem: ChildItem,
                             val items: ArrayList<MainItem.ChildItem?>
    ) : Runnable {
        override fun run() {
            val context = this.context
            val items = this.items
            val index = this.index
            val sync = this.sync
            val retries = this.retries
            val childItem = this.childItem
            val downZipListener = this.downZipListener
            try {
                DownPool.execute(SaveZipStep(index, sync, retries, context, downZipListener, childItem, items)
                )
            } catch (_: OutOfMemoryError) {
                childItem.status = DownStatus.FAILED
                downZipListener.onSaved(items)
            }
        }
    }

    internal class SaveZipStep(val index: Int,
                               val sync: Int,
                               val retries: Int,
                               val context: Context?,
                               val downZipListener: DownZipListener,
                               val item: ChildItem,
                               val items: ArrayList<MainItem.ChildItem?>
    ) : Runnable {
        override fun run() {
            val items = this.items
            val downZipListener = this.downZipListener
            if (downZipListener.isRunning) {
                try {
                    saveNext(context, items, index, sync, retries, downZipListener)
                } catch (_: OutOfMemoryError) {
                    item.status = DownStatus.FAILED
                    downZipListener.onSaved(items)
                }
            }
        }
    }
}
