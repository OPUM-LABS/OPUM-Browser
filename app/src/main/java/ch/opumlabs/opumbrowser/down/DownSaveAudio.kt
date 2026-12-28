package ch.opumlabs.opumbrowser.down

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import ch.opumlabs.opumbrowser.main.TextFormat

object DownSaveAudio {
    /** Downloads the separate audio stream of a type-15 item into `<temp>/<0>a`.  */
    @JvmStatic
    fun saveAudio(
        context: Context?, item: DownItem?, url: String?, wait: Int, retries: Int, resumed: Boolean,
        listener: DownSaveListener, run: Int
    ) {
        if (item == null || item.run != run) {
            return
        }
        if (url.isNullOrEmpty() || item.path.isNullOrEmpty()) {
            if (item.status == DownStatus.RUNNING) {
                listener.onStarted(item)
            }
            return
        }
        val path = StringBuilder().append(item.segmentDir).append("/").append(TextFormat.zeroPadded(0, 1)).append("a").toString()
        val attempt = DownSavePath.transfer(
            context,
            item,
            url,
            path,
            0,
            item.audioLength,
            true,
            wait,
            resumed,
            listener,
            run
        )
        if (attempt == null || item.run != run) {
            return
        }
        if (attempt.noConnection) {
            if (item.status == DownStatus.RUNNING) {
                fetchAudio(context, item, url, 0, retries, null, false, listener, 0, run)
            }
            return
        }
        if (item.status != DownStatus.RUNNING) {
            return
        }
        if (attempt.permanent) {
            listener.onStarted(item)
            return
        }
        if (attempt.retry) {
            fetchAudio(
                context,
                item,
                url,
                attempt.wait,
                if (attempt.progressed && !attempt.cutAgain) 0 else retries,
                attempt.location,
                attempt.progressed,
                listener,
                attempt.retryAfterMs,
                run,
            )
        } else {
            listener.onFailed(item)
        }
    }

    /** Retry scheduling for the audio stream; same rules as [DownSavePath.retryDelay].  */
    @JvmStatic
    fun fetchAudio(
        context: Context?,
        item: DownItem?,
        url: String?,
        wait: Int,
        retries: Int,
        location: String?,
        progressed: Boolean,
        listener: DownSaveListener,
        retryAfterMs: Long,
        run: Int,
    ) {
        var retries = retries
        if (item == null || item.run != run) {
            return
        }
        val delay: Long
        var next = url
        if (wait > 0) {
            if (wait >= DownSavePath.MAX_BUSY_TRIES) {
                listener.onPaused(item)
                return
            }
            delay = DownSavePath.busyDelay(wait, retryAfterMs)
        } else if (!location.isNullOrEmpty()) {
            delay = 0
            next = location
        } else if (!progressed && !item.referer.isNullOrEmpty()) {
            item.referer = null
            delay = 0
        } else if (retries >= ZoneSettings.retryDown.value) {
            listener.onStarted(item)
            return
        } else {
            retries++
            delay = DownSavePath.retryDelay(retries)
        }
        try {
            if (delay == 0L) {
                DownPool.execute(SaveStep(wait, retries, context, item, listener, next, run))
                return
            }
            val handler = listener.uiHandler()
            if (handler == null) {
                listener.onStarted(item)
                return
            }
            handler.postDelayed(
                StartedTask(wait, retries, context, item, listener, next, run),
                delay
            )
        } catch (_: OutOfMemoryError) {
            item.outOfMemory = true
            listener.onStarted(item)
        }
    }

    internal class StartedTask(val wait: Int,
                               val retries: Int,
                               val context: Context?,
                               val downItem: DownItem?,
                               val downSaveListener: DownSaveListener,
                               val sub: String?,
                               val run: Int
    ) : Runnable {
        override fun run() {
            val context = this.context
            val sub = this.sub
            val wait = this.wait
            val retries = this.retries
            val downSaveListener = this.downSaveListener
            val downItem = this.downItem ?: return
            try {
                DownPool.execute(SaveStep(wait, retries, context, downItem, downSaveListener, sub, run))
            } catch (_: OutOfMemoryError) {
                downItem.outOfMemory = true
                downSaveListener.onStarted(downItem)
            }
        }
    }

    internal class SaveStep(val wait: Int,
                            val retries: Int,
                            val context: Context?,
                            val downItem: DownItem,
                            val downSaveListener: DownSaveListener,
                            val sub: String?,
                            val run: Int
    ) : Runnable {
        override fun run() {
            val downSaveListener = this.downSaveListener
            val downItem = this.downItem
            if (downItem.status != DownStatus.RUNNING) {
                return
            }
            try {
                saveAudio(context, downItem, sub, wait, retries, true, downSaveListener, run)
            } catch (_: OutOfMemoryError) {
                downItem.outOfMemory = true
                downSaveListener.onStarted(downItem)
            }
        }
    }
}
