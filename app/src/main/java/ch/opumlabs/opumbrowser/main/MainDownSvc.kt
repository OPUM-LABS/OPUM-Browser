package ch.opumlabs.opumbrowser.main

import android.content.pm.ServiceInfo
import ch.opumlabs.opumbrowser.down.DownStatus

import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import java.util.ArrayList
import java.util.Comparator
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.gson.JsonObject
import ch.opumlabs.opumbrowser.data.DataUtil.addUri
import ch.opumlabs.opumbrowser.data.DataUtil.fileKind
import ch.opumlabs.opumbrowser.db.DbUtil.queryById
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.setSize
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.insertItem
import ch.opumlabs.opumbrowser.down.DownParseDzen
import ch.opumlabs.opumbrowser.down.DownParseDzen.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseKakao
import ch.opumlabs.opumbrowser.down.DownParseKakao.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseM3u8
import ch.opumlabs.opumbrowser.down.DownParseM3u8.Companion.queryOf
import ch.opumlabs.opumbrowser.down.DownParseM3u8.DownParseListener
import ch.opumlabs.opumbrowser.down.DownParseReddit
import ch.opumlabs.opumbrowser.down.DownParseTsfile.findSegments
import ch.opumlabs.opumbrowser.down.DownParseVimeo.vimeoItem
import ch.opumlabs.opumbrowser.down.DownParseVimeo.vimeoSegments
import ch.opumlabs.opumbrowser.down.DownSaveSplit.saveSegment
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri.NumItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.pref.PrefPath
import java.io.File
import ch.opumlabs.opumbrowser.down.DownState
import ch.opumlabs.opumbrowser.down.DownTransferJob
import java.util.Locale
import kotlin.math.max

class MainDownSvc : Service() {
    /** Image merge. */
    val merge = DownMerge(this)
    var eventReceiver: EventReceiver? = null
    var hourText: String? = null
    var minuteText: String? = null
    var secondText: String? = null
    var downloadTitle: String? = null
    var restartPending: Boolean = false
    var appCtx: Context? = null
    var started: Boolean = false
    var keepAlive: Boolean = false
    var stopping: Boolean = false
    var stopPending: Boolean = false
    var uiHandler: Handler? = null
    var timerTime: Long = 0
    var busyListener: DownBusyListener? = null
    var listListener: DownListListener? = null
    /** The queued downloads and their notification / join lists (each behind its own lock). */
    internal val queue = DownQueue()
    var waitingNoti: Boolean = false
    var busyState: Int = 0
    /** Last pause / resume / cancel taken (one every 500 ms). */
    var lastProgressTime: Long = 0
    var inForeground: Boolean = false
    val foregroundLock: Any = Any()
    val timerRunnable: Runnable = Runnable { timerTick() }
    val progressRunnable: Runnable = UpdateNotiTask()

    private fun createSetup() {
        if (uiHandler == null) {
            uiHandler = Handler(Looper.getMainLooper())
        }
        updateForeground()
        val context = appCtx
        val notifications: NotificationManager? = if (context != null) MainApp.notifications(context) else null
        if (context != null && notifications != null) {
            notifications.cancel(2147483643)
        }
        if (eventReceiver == null) {
            try {
                eventReceiver = EventReceiver()
                val intentFilter = IntentFilter()
                intentFilter.addAction(AppActions.DOWN_PAUSE)
                intentFilter.addAction(AppActions.DOWN_RETRY)
                intentFilter.addAction(AppActions.DOWN_CANCEL)
                intentFilter.addAction(AppActions.DOWN_EXIT)
                intentFilter.addAction(AppActions.IMAGE_CANCEL)
                intentFilter.addAction(Intent.ACTION_SCREEN_ON)
                intentFilter.addAction(Intent.ACTION_SCREEN_OFF)
                ContextCompat.registerReceiver(this, eventReceiver, intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.createSetup", e)
            }
        }
        keepAlive = false
    }

    internal inner class StartDownloadTask(val downItem: DownItem
    ) : Runnable {

        override fun run() {
            var m3u8Item: M3u8Item?
            var lines: ArrayList<String?>?
            val downItem: DownItem
            var downItemNow = this.downItem
            val urlType = downItemNow.urlType
            if (urlType == 0 || urlType == 15) {
                startDownload(downItemNow)
                return
            }
            if (urlType == 13) {
                return
            }
            if (urlType == 14) {
                if (downItemNow.url.isNullOrEmpty() || downItemNow.path.isNullOrEmpty() || appCtx == null || uiHandler == null) {
                    return
                }
                showProgressNoti(downItemNow)
                downItemNow.status = DownStatus.FAILED
                finishItem(downItemNow)
                return
            }
            if (downItemNow.url.isNullOrEmpty() || downItemNow.path.isNullOrEmpty() || appCtx == null || uiHandler == null) {
                return
            }
            downItemNow.isRunning = true
            showProgressNoti(downItemNow)
            val urlTypeNow = downItemNow.urlType
            if (urlTypeNow == 1) {
                val parseItem = ParseItem()
                val itemUrl = UrlExtract.urlFromText(downItemNow.url)
                if (downItemNow.url.orEmpty().startsWith("izle:")) {
                    parseItem.base = itemUrl
                    parseItem.altAudio = true
                } else if (downItemNow.url.orEmpty().endsWith("_mp4_hd.audio.m3u8")) {
                    parseItem.hdAudio = true
                }
                var isFake = false
                val itemQuery = queryOf(itemUrl)
                val downParseM3u = DownParseM3u8(appCtx)
                val url = downItemNow.url
                if (!url.isNullOrEmpty()) {
                    isFake = url.startsWith("m3fake:")
                }
                downParseM3u.fakeM3u8 = isFake
                downParseM3u.parseMaster(
                    itemUrl,
                    downItemNow.referer,
                    itemQuery,
                    ReleaseStep(downParseM3u,
                        downItemNow,
                        itemUrl,
                        itemQuery ?: "", // no query in the address
                        parseItem)
                )
                return
            }
            if (urlTypeNow == 2) {
                val m3u8Item = DownParseM3u8.parseItemText(downItemNow.url)
                if (m3u8Item == null) {
                    startM3u8(downItemNow, m3u8Item, null, null)
                    return
                }
                val m3u8Query = queryOf(m3u8Item.url)
                val downParseM3u = DownParseM3u8(appCtx)
                downParseM3u.parseSegments(
                    null,
                    m3u8Item.url,
                    downItemNow.referer,
                    m3u8Query ?: "",
                    m3u8Item.src,
                    resolveKeysStep(
                        this@MainDownSvc,
                        downParseM3u,
                        downItemNow,
                        m3u8Item,
                        m3u8Query ?: ""
                    )
                )
                return
            }
            if (urlTypeNow == 4) {
                m3u8Item = DownParseReddit.parseRedditItem(downItemNow.url)
                if (m3u8Item != null) {
                    lines = DownParseReddit.redditSegments(m3u8Item.src)
                } else {
                    lines = null
                }
            } else if (urlTypeNow == 6) {
                m3u8Item = DownParseKakao.parseItemText(downItemNow.url)
                if (m3u8Item != null) {
                    downItem = downItemNow
                    lines = DownParseKakao.segmentUrls(
                        appCtx,
                        m3u8Item.url,
                        downItemNow.referer,
                        m3u8Item.template,
                        m3u8Item.src,
                        downItem,
                        null
                    )
                    downItemNow = downItem
                } else {
                    lines = null
                }
            } else {
                if (urlTypeNow == 8) {
                    m3u8Item = DownParseDzen.parseItemText(downItemNow.url)
                    if (m3u8Item != null) {
                        downItem = downItemNow
                        lines = DownParseDzen.segmentUrls(
                            appCtx,
                            m3u8Item.url,
                            downItemNow.referer,
                            m3u8Item.template,
                            m3u8Item.src,
                            downItem,
                            null
                        )
                        downItemNow = downItem
                    }
                } else if (urlTypeNow == 10) {
                    val vimeoM3u8 = vimeoItem(appCtx, downItemNow.url, downItemNow.referer)
                    if (vimeoM3u8 != null) {
                        lines = vimeoSegments(vimeoM3u8.vimeoJson, vimeoM3u8.base, vimeoM3u8.src, false)
                        m3u8Item = vimeoM3u8
                    } else {
                        m3u8Item = vimeoM3u8
                    }
                } else {
                    if (urlTypeNow == 11) {
                        lines =
                            findSegments(appCtx, downItemNow.url, downItemNow.referer, downItemNow, false, null)
                    } else if (urlTypeNow == 12) {
                        lines =
                            findSegments(appCtx, downItemNow.url, downItemNow.referer, downItemNow, true, null)
                    } else {
                        m3u8Item = null
                        lines = null
                    }
                    m3u8Item = null
                }
                lines = null
            }
            startM3u8(downItemNow, m3u8Item, null, lines)
        }
    }




    internal inner class ReleaseStep(val downParseM3u8: DownParseM3u8,
                                     val downItem: DownItem,
                                     val playlistUrl: String?,
                                     val query: String,
                                     val parseItem: ParseItem?
    ) : DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            val downParseM3u = downParseM3u8
            val downItem = this.downItem
            if ((list.isNullOrEmpty()) && downParseM3u.fakeM3u8) {
                downParseM3u.release()
                downItem.url = UrlExtract.urlFromText(downItem.url)
                downItem.urlType = 0
                downItem.status = DownStatus.RUNNING
                startDownload(downItem)
                return
            }
            if (downParseM3u.masterFound) {
                val isApi = MainConst.isApi28
                downItem.referer = null
            }
            val encKeys = downParseM3u.encKeys
            if (!encKeys.isNullOrEmpty()) {
                downItem.videoKeys = downParseM3u.resolveKeys(playlistUrl, downItem.referer, query)
                downItem.videoSegments = downParseM3u.segmentList
            }
            val live = downParseM3u.liveList && !list.isNullOrEmpty()
            downParseM3u.release()
            if (live) {
                failLive(downItem)
                return
            }
            startM3u8(downItem, null, parseItem, list)
        }
    }




    internal inner class SegmentsDoneStep : DownSaveListener {
        override fun uiHandler(): Handler? {
            return this@MainDownSvc.uiHandler
        }

        override fun onStarted(downItem: DownItem?) {
            if (downItem == null || downItem.status == DownStatus.FAILED) {
                return
            }
            downItem.status = DownStatus.FAILED
            finishItem(downItem)
        }

        override fun onPaused(downItem: DownItem?) {
            if (downItem == null || downItem.status == DownStatus.PAUSED) {
                return
            }
            downItem.status = DownStatus.PAUSED
            finishItem(downItem)
        }

        override fun onFinished(downItem: DownItem?) {
            if (downItem == null || downItem.status != DownStatus.RUNNING) {
                return
            }
            onItemProgress(downItem)
            notifyItemChanged(downItem)
        }

        override fun onFailed(downItem: DownItem?) {
            val handler = this@MainDownSvc.uiHandler
            if (downItem == null || downItem.status != DownStatus.RUNNING || handler == null) {
                return
            }
            handler.postDelayed(this@MainDownSvc.ItemDoneTask(downItem), 200L)
        }
    }

    internal inner class StartedTask(val downItem: DownItem,
                                     val items: MutableList<String?>,
                                     val width: Int,
                                     val height: Int,
                                     val digits: Int,
                                     val listener: DownSaveListener
    ) : Runnable {
        override fun run() {
            var downItem: DownItem
            var downSaveListener: DownSaveListener
            val context = this@MainDownSvc.appCtx
            val digits = this.digits
            val list = items
            val size = list.size
            var step = 0
            while (true) {
                downItem = this.downItem
                val width = this.width
                downSaveListener = listener
                val index = if (step >= width || downItem.status != DownStatus.RUNNING) 0 else ((downItem.oldParts * step) + height)
                if (step >= width || downItem.status != DownStatus.RUNNING || index >= size) {
                    break
                }
                val audioStart = downItem.audioStart
                try {
                    saveSegment(
                        context,
                        downItem,
                        list[index],
                        index,
                        digits,
                        index >= audioStart,
                        downItem.urlType == 10 && (index == 0 || index == audioStart),
                        0,
                        0,
                        false,
                        downSaveListener
                    )
                    step++
                } catch (_: OutOfMemoryError) {
                    downItem.outOfMemory = true
                    (downSaveListener as SegmentsDoneStep).onStarted(downItem)
                    return
                }
            }
            if (downItem.status == DownStatus.RUNNING) {
                (downSaveListener as SegmentsDoneStep).onFailed(downItem)
            }
        }
    }


    internal inner class ItemDoneTask(val downItem: DownItem
    ) : Runnable {

        private fun completeItemStep(downItem: DownItem): Runnable {
            return Runnable {
                val wasResumed: Boolean
                if (downItem.status != DownStatus.RUNNING) return@Runnable
                val fileArrListFiles = downItem.segmentDir?.let { File(it).listFiles() } ?: return@Runnable
                if (fileArrListFiles.isEmpty()) return@Runnable
                var partCount = downItem.partCount
                if (downItem.urlType == 15) {
                    partCount++
                }
                var path: String? = null
                var index = 0
                for (file in fileArrListFiles) {
                    val name = file.name
                    if (!name.isNullOrEmpty() && name.endsWith("f")) {
                        if (downItem.urlType == 15 && name.endsWith("af") && file.length() != 0L) {
                            path = file.path
                        }
                        index++
                    }
                }
                if (index < partCount || appCtx == null) {
                    return@Runnable
                }
                if (partCount == 1) {
                    val firstFile: File? = fileArrListFiles[0]
                    val firstPath = if (firstFile != null) firstFile.path else null
                    wasResumed = true
                    path = firstPath
                } else {
                    wasResumed = false
                }
                val downItemNow = downItem
                try {
                    val firstInLine = queue.addJoin(downItemNow) { item ->
                        if (item.status != DownStatus.RUNNING) {
                            false
                        } else {
                            item.status = DownStatus.JOINING
                            item.isMerging = false
                            item.wasResumed = wasResumed
                            item.tempPath = path
                            true
                        }
                    }
                    if (firstInLine) {
                        onItemDone(downItem)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainDownSvc.completeItemStep", e)
                }
            }
        }

        override fun run() {
            val downItem = this.downItem
            if (downItem.status != DownStatus.RUNNING) {
                return
            }
            val completeItemStep: Runnable = completeItemStep(downItem)
            this@MainDownSvc.runInBackground(completeItemStep)
        }
    }


    internal inner class ItemProgressTask(val downItem: DownItem
    ) : Runnable {

        private fun progressStep(downItem: DownItem, type: String?) {
            if (appCtx != null) {
                onItemProgress(downItem)
                notifyComplete(downItem, type)
                if (downItem.hasSub) {
                    downItem.hasSub = false
                    notifyBusy(true)
                }
                val status = downItem.status
                if (status == DownStatus.PAUSED || status == DownStatus.FAILED) {
                    return
                }
                updateItem(downItem)
            }
        }

        override fun run() {
            val mime: String?
            val context = appCtx ?: return
            val downItem = this.downItem
            val status = downItem.status
            if (status == DownStatus.PAUSED) {
                mime = null
            } else {
                if (status == DownStatus.DONE) {
                    if (downItem.check.result == ch.opumlabs.opumbrowser.down.DownCheck.DIFFERS) {
                        MainUtil.showToast(context, AppR.string.down_sum_differs)
                    } else if (!ZoneSettings.notiDown.value) {
                        MainUtil.showToast(context, AppR.string.down_complete)
                    }
                } else if (status == DownStatus.FAILED) {
                    MainUtil.showToast(appCtx, errorText(downItem))
                } else if (status == DownStatus.INVALID) {
                    MainUtil.showToast(context, AppR.string.invalid_url)
                }
                val uriItem: UriItem? = downItem.uriItem
                if (downItem.status != DownStatus.DONE || uriItem == null) {
                    mime = null
                } else {
                    mime = UrlUtil.mimeForUrl(uriItem.name)
                }
            }
            runInBackground { progressStep(downItem, mime) }
        }
    }



    private fun timerTick() {
        val runnable = timerRunnable
        val handler = uiHandler ?: return
        handler.removeCallbacks(runnable)
        val timerTime = this.timerTime
        if (timerTime == 0L) {
            return
        }
        if (timerTime != 0L) {
            var index = BrowserSettings.downBack.value
            if (index < 1) {
                index = 1
            } else if (index > 5) {
                index = 5
            }
            if (System.currentTimeMillis() - timerTime >= (index.toLong()) * 3600000) {
                try {
                    val downItems = queue.snapshot()
                    if (downItems.isNotEmpty()) {
                        var active = false
                        for (downItem in downItems) {
                            if (downItem.cancelRequested) {
                                active = true
                                break
                            }
                        }
                        if (!active) {
                            stopAll(false, true)
                            return
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainDownSvc.timerTick", e)
                }
            }
        }
        handler.postDelayed(runnable, 600000L)
    }

    internal fun downloadProgressTask(downItem: DownItem?) {
        if (downItem == null || downItem.totalSize == 0L || downItem.lastTime != 0L || downItem.status != DownStatus.RUNNING) {
            return
        }
        downItem.lastTime = System.currentTimeMillis()
        onItemProgress(downItem)
        notifyItemChanged(downItem)
    }

    internal inner class UpdateNotiTask : Runnable {

        internal inner class UpdateNotiStep : Runnable {

            override fun run() {
                val busy =
                    busyState == 2 || (busyListener?.hasFocus() == true)
                if (busy) {
                    return
                }
                val wait = waitingNoti || (busyListener?.isWaiting() == true)
                if (wait) {
                    val handler = uiHandler ?: return
                    handler.removeCallbacks(progressRunnable)
                    handler.postDelayed(progressRunnable, 400L)
                    return
                }
                val item = queue.nextProgress() ?: return
                if (item.status == DownStatus.RUNNING || item.status == DownStatus.JOINING) {
                    updateNoti(item)
                }
                flushFinished(true)
            }
        }

        override fun run() {
            val updateNotiStep: UpdateNotiStep = UpdateNotiStep()
            this@MainDownSvc.runInBackground(updateNotiStep)
        }
    }




    internal fun stopService() {
        val restartPending = this.restartPending
        if (keepAlive) {
            stopPending = false
            return
        }
        releaseService()
        if (restartPending) {
            showDoneNoti()
        }
        // nothing left: end the download job (Android 14+)
        DownTransferJob.finish()
        try {
            stopSelf()
        } catch (_: Exception) {
        }
        stopPending = false
    }




    interface DownBusyListener {
        fun hasFocus(): Boolean

        fun isWaiting(): Boolean
    }

    interface DownImageListener {
        fun uiHandler(): Handler?

        fun onImagesSaved(imageItems: ArrayList<ImageItem?>?, isOk: Boolean)

        val isRunning: Boolean
    }

    class DownItem {
        var videoLength: Long = 0
        var audioLength: Long = 0
        var videoRead: Long = 0
        var audioRead: Long = 0
        var audioOffset: Long = 0
        var partSize: Long = 0
        var notifyId: Int = 0
        var pauseRequested: Boolean = false
        var urlType: Int = 0
        var cancelRequested: Boolean = false
        var isReserved: Boolean = false
        var isRunning: Boolean = false
        var isIndeterminate: Boolean = false
        var outOfMemory: Boolean = false
        /** Why a download failed, for the list (2026-11-20): too little free space, the finished size did not match
         *  the server's, or the server ignored the ranges of a split download. */
        var noSpace: Boolean = false
        var sizeMismatch: Boolean = false
        var rangeIgnored: Boolean = false
        /** The file on the server kept changing while it was downloaded. */
        var fileChanged: Boolean = false
        /** How often this download began anew by itself, since the file had changed. */
        var startedOver: Int = 0
        /** Counts the starts (also after a pause): the workers of an earlier one stop, two never write the same part. */
        @Volatile var run: Int = 0
        /** Version and checksums of the file. */
        var check: ch.opumlabs.opumbrowser.down.DownCheck = ch.opumlabs.opumbrowser.down.DownCheck()
        /** Calculates the checksums while a plain file is saved. */
        var checksums: ch.opumlabs.opumbrowser.down.ChecksumMaker? = null
        /** The playlist is a live stream (no end marker). */
        var isLiveStream: Boolean = false
        /** The server's answer when it refused the download for good (403 …), 0 = none. */
        var httpStatus: Int = 0
        /** The server answered 200 with "Content-Length: 0": the file really is empty, which is no failure. */
        var emptyAnswer: Boolean = false
        var hasSub: Boolean = false
        var noteFlag: Boolean = false
        var isMerging: Boolean = false
        var wasResumed: Boolean = false
        var tempPath: String? = null
        var builder: NotificationCompat.Builder? = null
        var isSecret: Boolean = false
        var id: Long = 0
        var status: Int = 0
        var prevStatus: Int = 0
        var fileType: Int = 0
        var url: String? = null
        var referer: String? = null
        var videoKeys: MutableList<EncItem?>? = null
        /** The per-segment IV items of the video playlist (`DownParseM3u8.segmentList`). */
        var videoSegments: ArrayList<EncItem?>? = null
        var audioKeys: MutableList<EncItem?>? = null
        /** The per-segment IV items of the audio playlist. */
        var audioSegments: ArrayList<EncItem?>? = null
        var path: String? = null
        var segmentDir: String? = null
        var uriItem: UriItem? = null
        var readSize: Long = 0
        var totalSize: Long = 0
        var lastSize: Long = 0
        var startTime: Long = 0
        var firstSize: Long = 0
        var lastTime: Long = 0
        var oldParts: Int = 0
        var partCount: Int = 0
        var audioStart: Int = 0
        var segmentCount: Int = 0
        var partsDone: Int = 0
        var audioDone: Int = 0
    }

    interface DownListListener {
        fun onProgress(progress: Int, id: Long)

        fun onAdded(downItem: DownItem?)

        fun onDisconnected()

        fun onChanged(downItem: DownItem?)

        fun onListChanged(isAdded: Boolean)

        fun onConnected()
    }

    interface DownSaveListener {
        fun uiHandler(): Handler?

        fun onStarted(downItem: DownItem?)

        fun onPaused(downItem: DownItem?)

        fun onFinished(downItem: DownItem?)

        fun onFailed(downItem: DownItem?)

        /** The parts here and the file on the server no longer fit: the download [run] begins anew. */
        fun onStartOver(downItem: DownItem, run: Int) {}
    }

    interface DownZipListener {
        fun uiHandler(): Handler?

        fun onSaved(saved: ArrayList<ChildItem?>?)

        val isRunning: Boolean
    }

    class EncItem {
        var lastKeyIndex: Int = 0
        var keyUri: String? = null
        var fetched: ByteArray? = null
    }

    inner class EventReceiver : BroadcastReceiver() {

        private fun pauseItemTask(itemId: Long, pause: Boolean): Runnable {
            return Runnable {
                val mainDownSvc = this@MainDownSvc
                mainDownSvc.pauseItem(itemId, pause)
            }
        }

        private fun cancelItemTask(itemId: Long): Runnable {
            return Runnable {
                val mainDownSvc = this@MainDownSvc
                mainDownSvc.cancelItem(itemId)
            }
        }

        private fun deleteItemTask(withFile: Boolean, itemId: Long, path: String?): Runnable {
            return Runnable {
                val mainDownSvc = this@MainDownSvc
                val context = mainDownSvc.appCtx
                if (context == null) {
                    return@Runnable
                }
                val id = itemId
                if (withFile) {
                    DbBookDown.deleteById(context, id)
                    mainDownSvc.notifyProgress(3, id)
                } else {
                    DbBookDown.deleteFile(id, context, path, UrlUtil.pageUrlOrNull(path), true)
                    mainDownSvc.notifyProgress(-1234, id)
                }
                mainDownSvc.removeItem(id, withFile)
            }
        }

        private fun stopAllNow() {
            this@MainDownSvc.stopAll(true, false)
        }

        private fun cancelMergeTask(): Runnable {
            return Runnable {
                val mainDownSvc = this@MainDownSvc
                mainDownSvc.merge.cancelMerge()
            }
        }

        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) {
                val action = intent.action
                val mainDownSvc = this@MainDownSvc
                when (action) {
                    Intent.ACTION_SCREEN_OFF -> mainDownSvc.busyState = 2
                    Intent.ACTION_SCREEN_ON -> {
                        mainDownSvc.busyState = 1
                        val downBusyListener = mainDownSvc.busyListener
                        if (!(if (downBusyListener != null) downBusyListener.hasFocus() else false)) {
                            mainDownSvc.flushFinished(true)
                            return
                        }
                    }

                    AppActions.DOWN_CANCEL -> {
                        val longExtra = intent.getLongExtra("EXTRA_ID", -1L)
                        if (longExtra != -1L) {
                            val deleteItemTask: Runnable = deleteItemTask(
                                intent.getBooleanExtra("EXTRA_STOP", false),
                                longExtra,
                                intent.getStringExtra("EXTRA_PATH")
                            )
                            mainDownSvc.runInBackground(deleteItemTask)
                        }
                    }

                    AppActions.IMAGE_CANCEL -> {
                        val cancelMergeTask: Runnable = cancelMergeTask()
                        mainDownSvc.runInBackground(cancelMergeTask)
                    }

                    AppActions.DOWN_PAUSE -> {
                        val longExtra = intent.getLongExtra("EXTRA_ID", -1L)
                        if (longExtra != -1L) {
                            val pauseItemTask: Runnable = pauseItemTask(
                                longExtra,
                                intent.getBooleanExtra("pause", false)
                            )
                            mainDownSvc.runInBackground(pauseItemTask)
                        }
                    }

                    AppActions.DOWN_RETRY -> {
                        val longExtra = intent.getLongExtra("EXTRA_ID", -1L)
                        if (longExtra != -1L) {
                            val cancelItemTask: Runnable =
                                cancelItemTask(longExtra)
                            mainDownSvc.runInBackground(cancelItemTask)
                        }
                    }

                    AppActions.DOWN_EXIT -> if (!mainDownSvc.stopping) {
                        mainDownSvc.runInBackground(Runnable { stopAllNow() })
                    }
                }
            }
        }
    }

    class ImageItem {
        var url: String? = null
        var referer: String? = null
        var dirPath: String? = null
        var dirName: String? = null
        var fileName: String? = null
        var isGif: Boolean = false
        var state: Int = 0
    }

    class M3u8Item {
        var url: String? = null
        var src: String? = null
        var audioUrl: String? = null
        var label: String? = null
        var size: Int = 0
        var base: String? = null
        var template: String? = null
        var audioTemplate: String? = null
        var fileSize: Long = 0
        var vimeoJson: JsonObject? = null
    }

    class ParseItem {
        var base: String? = null
        var altAudio: Boolean = false
        var hdAudio: Boolean = false
    }

    internal class SortDown : Comparator<ChildItem?> {
        override fun compare(first: ChildItem?, second: ChildItem?): Int {
            val childItem = first
            val other = second
            if (childItem == null) {
                return if (other == null) 0 else 1
            }
            if (other == null) {
                return -1
            }
            return TextFormat.compareStringsIgnoreCase(childItem.name, other.name, false)
        }
    }

    /**
     * Starts (or resumes) a plain HTTP download: works out how many parallel range parts to use,
     * checks whether the server still accepts the saved resume offset, then starts one worker per
     * part (plus one for the separate audio stream of type 15 items).
     */
    fun startDownload(item: DownItem?) {
        if (item == null || item.url.isNullOrEmpty() || item.path.isNullOrEmpty() || appCtx == null || uiHandler == null) {
            return
        }
        // from here on the workers of an earlier start (one still waiting for data after a pause) write nothing any more
        val run = synchronized(item) { ++item.run }
        var url = item.url
        var audioUrl: String? = null
        if (item.urlType == 15) {
            url = UrlExtract.urlFromText(item.url)
            audioUrl = UrlUtil.mixUrlOf(item.url)
        }
        val oldTotal = item.readSize
        val oldParts = item.oldParts
        // nothing on disk yet for this download (the size can already be known from the download sheet, so
        // readSize says nothing about that)
        val fresh = FileNames.downFilePath(appCtx, item.path)?.let { dir ->
            File(dir).listFiles()?.none { it.length() > 0 } ?: true
        } ?: true
        if (fresh) item.check.restart()
        if (item.readSize > 0L && item.videoLength <= 0L && audioUrl.isNullOrEmpty()) {
            // the size came with the download (sheet): it is the file's length, which splitting needs (it stayed 0,
            // so such downloads were never split)
            item.videoLength = item.readSize
        }
        if (item.readSize == 0L) {
            item.videoLength = StreamUtil.contentLengthOf(appCtx, url, item.referer)
            item.readSize = item.videoLength
            if (!audioUrl.isNullOrEmpty()) {
                item.audioLength = StreamUtil.contentLengthOf(appCtx, audioUrl, item.referer)
                item.readSize += item.audioLength
            }
        }
        if (item.oldParts < 2) {
            item.oldParts = 1
        }
        // a new split download: only when the server really answers ranges (206 + Content-Range); otherwise one
        // connection (2026-11-20; servers that ignore ranges used to give a broken file)
        if (fresh && item.oldParts >= 2 && !StreamUtil.supportsRanges(appCtx, url, item.referer)) {
            item.oldParts = 1
        }
        val partSize: Long = if (item.oldParts >= 2) partSize(item, url) else 0
        item.partSize = partSize
        if (item.oldParts < 2 || partSize == 0L) {
            item.oldParts = 1
        }
        item.partCount = item.oldParts
        val digits = TextFormat.signOf(item.partCount)
        if (!url.isNullOrEmpty() && !item.path.isNullOrEmpty() && rangeRejected(
                item,
                url,
                digits
            )
        ) {
            // The server no longer accepts our resume offset: throw the parts away and start over.
            for (index in 0..<item.partCount) {
                StreamUtil.deleteUri(appCtx, segmentName(index, digits, item.segmentDir))
            }
            item.partSize = 0
            item.oldParts = 1
            item.partCount = 1
        }
        item.segmentDir = ensureDir(item.path)
        if (item.segmentDir.isNullOrEmpty()) {
            item.status = DownStatus.FAILED
            finishItem(item)
            return
        }
        // enough free space for the rest of the file (the parts go to the temp folder and then, one by one, to the
        // download location on the same storage): fail now with a clear reason rather than half way through
        if (fresh && item.readSize > 0) {
            val free = try { android.os.StatFs(item.segmentDir).availableBytes } catch (_: Exception) { Long.MAX_VALUE }
            if (free < item.readSize + MIN_FREE_BYTES) {
                item.noSpace = true
                item.status = DownStatus.FAILED
                finishItem(item)
                return
            }
        }
        // always for a new download: the part count must survive a restart (it was only saved when the size or the
        // count changed here, so a download whose size came from the sheet resumed as one connection and took a
        // finished first part for the whole file)
        if (fresh || item.readSize != oldTotal || item.oldParts != oldParts) {
            setSize(appCtx, item.id, item.readSize, item.oldParts)
        }
        item.totalSize = 0
        item.startTime = System.currentTimeMillis()
        item.lastTime = 0
        if (item.lastSize > 0 && item.builder != null) {
            onItemProgress(item)
        } else {
            showProgressNoti(item)
        }
        val partDigits = TextFormat.signOf(item.partCount)
        val listener: DownSaveListener = finishItemStep()
        // the download connections' own bounded pool (was the app's unbounded one)
        for (index in 0..<item.partCount) {
            ch.opumlabs.opumbrowser.down.DownPool.execute { savePartStep(item, url, index, partDigits, listener, run) }
        }
        if (item.urlType == 15) {
            ch.opumlabs.opumbrowser.down.DownPool.execute { saveAudioTask(item, audioUrl, listener, run) }
        }
        uiHandler?.postDelayed({ downloadProgressTask(item) }, 1000L)
    }

    /** True when a range request for the last part's resume offset gets HTTP 416.  */
    private fun rangeRejected(item: DownItem, url: String?, digits: Int): Boolean {
        val last = item.partCount - 1
        val single = item.partCount == 1
        val start: Long
        val length: Long
        if (single) {
            start = 0
            length = item.videoLength
        } else {
            start = last * item.partSize
            length = item.videoLength - start
        }
        val have = FileNames.fileSizeOf(appCtx, segmentName(last, digits, item.segmentDir))
        if (single && have <= 0) {
            return false
        }
        val conn = StreamUtil.openHeadConnection(appCtx, url, item.referer, 0, 0, false, WebData.userAgentPref(), true) ?: return false
        var rejected = false
        try {
            val range = StringBuilder("bytes=").append(start + have).append("-")
            if (length > 0) {
                range.append(start + length - 1)
            }
            conn.setRequestProperty("Accept-Ranges", "bytes")
            conn.setRequestProperty("Range", range.toString())
            conn.doInput = true
            conn.connect()
            rejected = conn.responseCode == 416
        } catch (e: Exception) {
            AppLog.skipped("MainDownSvc.rangeRejected", e)
        }
        conn.disconnect()
        return rejected
    }









    /**
     * Queues download row `id` from the database. `action` 2 resumes it (Q), anything
     * else starts it (N). Does nothing if the item is already queued.
     */
    fun handleAction(action: Int, id: Long) {
        val context = appCtx
        if (id == 0L || action == 0 || context == null) {
            return
        }
        var item: DownItem? = null
        if (id > 0) {
            var cursor: Cursor? = null
            try {
                cursor = queryById(get(context).writableDatabase, "DbBookDown_table", null, id)
                if (cursor != null && cursor.moveToFirst()) {
                    val uri = UriItem()
                    uri.dirPath = cursor.getString(cursor.getColumnIndex("_dir"))
                    uri.dirName = cursor.getString(cursor.getColumnIndex("_dname"))
                    uri.uriString = cursor.getString(cursor.getColumnIndex("_path"))
                    uri.name = cursor.getString(cursor.getColumnIndex("_name"))
                    uri.size = cursor.getLong(cursor.getColumnIndex("_size"))
                    val row = DownItem()
                    row.uriItem = uri
                    row.isSecret = cursor.getInt(cursor.getColumnIndex("_secret")) == 1
                    row.id = cursor.getLong(cursor.getColumnIndex("_id"))
                    row.notifyId = ((row.id % 2147483635).toInt()) + 1
                    row.status = cursor.getInt(cursor.getColumnIndex("_status"))
                    row.fileType = cursor.getInt(cursor.getColumnIndex("_type"))
                    row.url = cursor.getString(cursor.getColumnIndex("_url"))
                    row.referer = cursor.getString(cursor.getColumnIndex("_rsv1"))
                    row.path = uri.uriString
                    row.readSize = uri.size
                    row.totalSize = cursor.getLong(cursor.getColumnIndex("_read"))
                    row.urlType = urlType(row.url)
                    row.oldParts = cursor.getInt(cursor.getColumnIndex("_fast"))
                    row.isReserved = false
                    row.check = ch.opumlabs.opumbrowser.down.DownCheck.decode(cursor.getString(cursor.getColumnIndex("_rsv2")))
                    item = row
                }
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.handleAction", e)
            }
            if (cursor != null) {
                try {
                    cursor.close()
                } catch (_: Exception) {
                }
            }
        }
        if (item == null) {
            return
        }
        if (!queue.add(item)) {
            return
        }
        lastProgressTime = 0L
        if (action == 2) {
            cancelItem(id)
        } else {
            pauseItem(id, false)
        }
        showProgressNoti(item)
        if (item.builder == null) {
            return
        }
        val notification = (item.builder ?: return).build()
        setNotiFlags(notification, item.status)
        addRunning(item)
        val manager: NotificationManager? = MainApp.notifications(appCtx)
        manager?.notify(item.notifyId, notification)
        notifyBusy(false)
    }


    fun releaseService() {
        if (!started) {
            return
        }
        started = false
        if (eventReceiver != null) {
            try {
                unregisterReceiver(eventReceiver)
                eventReceiver = null
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.releaseService", e)
            }
        }
        val wasForeground: Boolean
        synchronized(foregroundLock) {
            wasForeground = inForeground
            inForeground = false
        }
        if (wasForeground) {
            val nm: NotificationManager? = MainApp.notifications(appCtx)
            nm?.cancel(2147483646)
        }
        if (appCtx != null) {
            var nm: NotificationManager? = null
            try {
                // Running items: re-post their notification so it stays after the service stops.
                val running = queue.takeRunning()
                if (running.isNotEmpty()) {
                    nm = MainApp.notifications(appCtx)
                    nm?.let { manager ->
                        for (item in running) {
                            val builder = item.builder ?: continue
                            manager.notify(item.notifyId, builder.build())
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.releaseService", e)
            }
            try {
                // Waiting items: drop their notification.
                val waiting = queue.takeWaiting()
                if (waiting.isNotEmpty()) {
                    if (nm == null) {
                        nm = MainApp.notifications(appCtx)
                    }
                    nm?.let { manager -> waiting.forEach { manager.cancel(it.notifyId) } }
                }
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.releaseService", e)
            }
        }
        MainApp.from(appCtx)?.let { app ->
            app.downBinding = false
            app.downService = null
            app.downStarting = false
            app.downListListener?.onDisconnected()
        }
        WebData.clearHandler(uiHandler)
        uiHandler = null
        busyListener = null
        listListener = null
        queue.clear()
        hourText = null
        minuteText = null
        secondText = null
        downloadTitle = null
    }








    fun setTimer(enabled: Boolean) {
        val timerTime = this.timerTime
        val runnable = timerRunnable
        val handler: Handler? = if (timerTime != 0L) this.uiHandler else null
        if (timerTime != 0L && handler != null) {
            handler.removeCallbacks(runnable)
        }
        if (!enabled) {
            this.timerTime = 0L
            return
        }
        this.timerTime = System.currentTimeMillis()
        var uiHandler = this.uiHandler
        if (uiHandler == null) {
            uiHandler = Handler(Looper.getMainLooper())
            this.uiHandler = uiHandler
        }
        uiHandler.postDelayed(runnable, 600000L)
    }

    fun updateForeground() {
        val context = appCtx
        if (context == null) return
        val notifications = MainApp.notifications(context) ?: return
        synchronized(foregroundLock) {
            if (inForeground) {
                return
            }
            inForeground = true
            val intent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val activity = PendingIntent.getActivity(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val exitIntent = Intent(AppActions.DOWN_EXIT)
            exitIntent.setPackage(getPackageName())
            val action = NotificationCompat.Action(
                AppR.drawable.outline_close_black_24,
                getString(AppR.string.down_exit),
                PendingIntent.getBroadcast(appCtx, nextNotiId(), exitIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val builder = NotificationCompat.Builder(this, "Download")
            builder.setSmallIcon(AppR.drawable.baseline_file_download_white_24)
            builder.setContentTitle(getString(AppR.string.down_manager))
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
            builder.addAction(action)
            val notification = builder.build()
            val sdkInt = Build.VERSION.SDK_INT
            if (sdkInt >= 26) {
                notifications.createNotificationChannel(
                    NotificationChannel(
                        "Download", getString(
                            AppR.string.download
                        ), NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            // run by the download job (Android 14+): its notification instead of a foreground service
            if (DownTransferJob.isActive()) {
                DownTransferJob.setNotification(notification)
                return
            }
            try {
                if (sdkInt >= 29) {
                    startForeground(2147483646, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(2147483646, notification)
                }
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.updateForeground", e)
            }
        }
    }

    fun showFailNoti(downItem: DownItem?) {
        val context = appCtx
        if (context == null) return
        val notifications = MainApp.notifications(context) ?: return
        var title = downItem?.uriItem?.name
        if (title.isNullOrEmpty()) {
            title = getString(AppR.string.down_fail)
        }
        val errorRes: Int = errorText(downItem)
        val intent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
        intent.putExtra("EXTRA_ID", downItem?.id ?: 0L)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = PendingIntent.getActivity(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val builder = NotificationCompat.Builder(this, "Download")
        builder.setSmallIcon(AppR.drawable.outline_error_white_24)
        builder.setContentTitle(title)
        builder.setContentText(getString(errorRes))
        builder.setContentIntent(activity)
        builder.priority = NotificationCompat.PRIORITY_HIGH
        builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
        val bitmap = ImageUtil.resourceBitmap(appCtx, AppR.drawable.baseline_error_gray_20)
        if (ImageUtil.isBitmapOk(bitmap)) {
            builder.setLargeIcon(bitmap)
        }
        val notification = builder.build()
        setNotiFlags(notification, downItem?.status ?: 4)
        notifications.createNotificationChannel(
            NotificationChannel(
                "Download", getString(
                    AppR.string.download
                ), NotificationManager.IMPORTANCE_LOW
            )
        )
        notifications.notify(2147483645, notification)
    }

    fun showProgressNoti(downItem: DownItem?) {
        if (appCtx == null || downItem == null || downItem.uriItem == null || downItem.notifyId <= 0 || downItem.path.isNullOrEmpty()) return
        val notifications = MainApp.notifications(appCtx) ?: return
        val intent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
        intent.putExtra("EXTRA_ID", downItem.id)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = PendingIntent.getActivity(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val status = downItem.status
        downItem.prevStatus = status
        if (status == DownStatus.PAUSED) {
            val builder = NotificationCompat.Builder(this, "Download")
            builder.setSmallIcon(AppR.drawable.baseline_file_download_white_24)
            builder.setContentTitle(downItem.uriItem?.name)
            builder.setContentText(
                getString(if (downItem.isReserved) AppR.string.reserved else AppR.string.paused))
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
            builder.addAction(cancelAction(downItem))
            builder.addAction(pauseAction(downItem))
            downItem.builder = builder
        } else if (status == DownStatus.FAILED || status == DownStatus.INVALID) {
            val errorRes: Int = errorText(downItem)
            val builder = NotificationCompat.Builder(this, "Download")
            builder.setSmallIcon(AppR.drawable.outline_error_white_24)
            builder.setContentTitle(downItem.uriItem?.name)
            builder.setContentText(getString(errorRes))
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
            builder.addAction(cancelAction(downItem))
            builder.addAction(retryAction(downItem))
            downItem.builder = builder
            val bitmap = ImageUtil.resourceBitmap(appCtx, AppR.drawable.baseline_error_gray_20)
            if (ImageUtil.isBitmapOk(bitmap)) {
                builder.setLargeIcon(bitmap)
            }
        } else {
            var isIndeterminate = false
            if (downItem.isRunning) {
                val builder = NotificationCompat.Builder(this, "Download")
                builder.setSmallIcon(AppR.drawable.ic_download)
                builder.setContentTitle(downItem.uriItem?.name)
                builder.setContentText("")
                builder.setProgress(100, 0, true)
                builder.setContentIntent(activity)
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                builder.addAction(cancelAction(downItem))
                builder.addAction(pauseAction(downItem))
                downItem.builder = builder
            } else {
                val readSize = downItem.readSize
                if (readSize == 0L && downItem.totalSize > 0) {
                    isIndeterminate = true
                }
                downItem.isIndeterminate = isIndeterminate
                val name = downItem.uriItem?.name
                val percent = if (!isIndeterminate) (downItem.totalSize * 100.0f) / readSize else 0.0f
                val builder = NotificationCompat.Builder(this, "Download")
                builder.setSmallIcon(AppR.drawable.ic_download)
                builder.setContentTitle(name)
                builder.setContentText("")
                builder.setProgress(100, Math.round(percent), downItem.isIndeterminate)
                builder.setContentIntent(activity)
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                builder.addAction(cancelAction(downItem))
                builder.addAction(pauseAction(downItem))
                downItem.builder = builder
            }
        }
        val notification = (downItem.builder ?: return).build()
        setNotiFlags(notification, downItem.status)
        notifications.createNotificationChannel(
            NotificationChannel(
                "Download", getString(
                    AppR.string.download
                ), NotificationManager.IMPORTANCE_LOW
            )
        )
        addRunning(downItem)
        notifications.notify(downItem.notifyId, notification)
    }




    fun updateNoti(downItem: DownItem?) {
        val percent: Float
        val intent: Intent?
        try {
            if (appCtx == null || downItem == null || downItem.uriItem == null || downItem.builder == null) {
                if (downItem == null || downItem.status != DownStatus.INVALID) {
                    return
                }
                showFailNoti(downItem)
                return
            }
            val status = downItem.status
            if (status == DownStatus.CANCELLED) {
                downItem.prevStatus = status
                removeRunning(downItem)
                return
            }
            val totalSize = max(downItem.totalSize, downItem.lastSize)
            val readSize = downItem.readSize
            val isIndeterminate = readSize == 0L && totalSize > 0
            val idle = !(!downItem.isRunning && downItem.prevStatus == downItem.status && downItem.isIndeterminate == isIndeterminate)
            val prevStatus = downItem.status
            downItem.prevStatus = prevStatus
            downItem.isIndeterminate = isIndeterminate
            downItem.isRunning = false
            if (prevStatus == DownStatus.RUNNING || prevStatus == DownStatus.JOINING) {
                var name = downItem.uriItem?.name
                val indeterminate = isIndeterminate
                val idleFlag = idle
                val firstSize = downItem.firstSize
                if (indeterminate) {
                    percent = 0.0f
                    if (totalSize - firstSize > 0) {
                        val sb = StringBuilder()
                        appendSize(sb, totalSize)
                        sb.append("  ")
                        sb.append(name)
                        name = sb.toString()
                    }
                } else {
                    percent = (totalSize * 100.0f) / readSize
                    if (totalSize - firstSize > 0) {
                        val now = System.currentTimeMillis() - downItem.startTime
                        val readSizeNow = downItem.readSize
                        val firstSizeNow = downItem.firstSize
                        val remaining = (((readSizeNow - firstSizeNow) * now) / (totalSize - firstSizeNow))
                        val sb = StringBuilder()
                        if (downItem.cancelRequested) {
                            if (downloadTitle.isNullOrEmpty()) {
                                downloadTitle = getString(AppR.string.finishing)
                            }
                            sb.append(downloadTitle)
                        } else {
                            appendSize(sb, totalSize)
                            sb.append(" / ")
                            appendSize(sb, downItem.readSize)
                        }
                        sb.append(" (")
                        appendTime(sb, remaining - now)
                        sb.append(")  ")
                        sb.append(name)
                        name = sb.toString()
                    }
                }
                if (idleFlag) {
                    val idleIntent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
                    idleIntent.putExtra("EXTRA_ID", downItem.id)
                    idleIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val activity = PendingIntent.getActivity(appCtx, nextNotiId(), idleIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    val builder = NotificationCompat.Builder(this, "Download")
                    builder.setSmallIcon(AppR.drawable.ic_download)
                    builder.setContentTitle(name)
                    builder.setContentText("")
                    builder.setProgress(100, Math.round(percent), downItem.isIndeterminate)
                    builder.setContentIntent(activity)
                    builder.priority = NotificationCompat.PRIORITY_HIGH
                    builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                    builder.addAction(cancelAction(downItem))
                    builder.addAction(pauseAction(downItem))
                    downItem.builder = builder
                } else {
                    val builder = downItem.builder ?: return
                    builder.setContentTitle(name)
                    builder.setContentText("")
                    builder.setProgress(100, Math.round(percent), downItem.isIndeterminate)
                }
            } else if (prevStatus == DownStatus.PAUSED) {
                if (!idle) {
                    return
                }
                var name = downItem.uriItem?.name
                val firstSize = downItem.firstSize
                if (isIndeterminate) {
                    if (totalSize - firstSize > 0) {
                        val sb = StringBuilder()
                        appendSize(sb, totalSize)
                        sb.append("  ")
                        sb.append(name)
                        name = sb.toString()
                    }
                } else if (totalSize - firstSize > 0) {
                    val sb = StringBuilder()
                    appendSize(sb, totalSize)
                    sb.append(" / ")
                    appendSize(sb, downItem.readSize)
                    sb.append("  ")
                    sb.append(name)
                    name = sb.toString()
                }
                val progressIntent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
                progressIntent.putExtra("EXTRA_ID", downItem.id)
                progressIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val activity = PendingIntent.getActivity(appCtx, nextNotiId(), progressIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val builder = NotificationCompat.Builder(this, "Download")
                builder.setSmallIcon(AppR.drawable.baseline_file_download_white_24)
                builder.setContentTitle(name)
                builder.setContentText(getString(AppR.string.paused))
                builder.setProgress(0, 0, false)
                builder.setContentIntent(activity)
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                builder.addAction(cancelAction(downItem))
                builder.addAction(pauseAction(downItem))
                downItem.builder = builder
            } else if (prevStatus == DownStatus.DONE) {
                if (!idle) {
                    return
                }
                var name = downItem.uriItem?.name
                if (readSize > 0) {
                    val sb = StringBuilder()
                    appendSize(sb, downItem.readSize)
                    sb.append("  ")
                    sb.append(name)
                    name = sb.toString()
                }
                val differs = downItem.check.result == ch.opumlabs.opumbrowser.down.DownCheck.DIFFERS
                if (downItem.noteFlag || differs) { // the list explains it
                    intent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
                    intent.putExtra("EXTRA_ID", downItem.id)
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else {
                    intent = Intent(appCtx, MainLauncher::class.java)
                    intent.putExtra("EXTRA_NOTI", downItem.path)
                    val mime = UrlUtil.mimeForUrl(downItem.uriItem?.name)
                    if (!mime.isNullOrEmpty()) {
                        intent.putExtra(Extras.MIME, mime)
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val activity = PendingIntent.getActivity(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val builder = NotificationCompat.Builder(this, "Download")
                builder.setSmallIcon(AppR.drawable.outline_download_done_white_24)
                builder.setContentTitle(name)
                builder.setContentText(getString(if (differs) AppR.string.down_sum_differs else AppR.string.down_complete))
                builder.setProgress(0, 0, false)
                builder.setContentIntent(activity)
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                downItem.builder = builder
                val bitmap = ImageUtil.resourceBitmap(appCtx, AppR.drawable.baseline_offline_pin_gray_20)
                if (ImageUtil.isBitmapOk(bitmap)) {
                    builder.setLargeIcon(bitmap)
                }
            } else if (prevStatus == DownStatus.FAILED || prevStatus == DownStatus.INVALID) {
                if (!idle) {
                    return
                }
                val errorRes: Int = errorText(downItem)
                val endIntent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
                endIntent.putExtra("EXTRA_ID", downItem.id)
                endIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val activity = PendingIntent.getActivity(appCtx, nextNotiId(), endIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val builder = NotificationCompat.Builder(this, "Download")
                builder.setSmallIcon(AppR.drawable.outline_error_white_24)
                builder.setContentTitle(downItem.uriItem?.name)
                builder.setContentText(getString(errorRes))
                builder.setProgress(0, 0, false)
                builder.setContentIntent(activity)
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                builder.addAction(cancelAction(downItem))
                builder.addAction(retryAction(downItem))
                downItem.builder = builder
                val bitmap = ImageUtil.resourceBitmap(appCtx, AppR.drawable.baseline_error_gray_20)
                if (ImageUtil.isBitmapOk(bitmap)) {
                    builder.setLargeIcon(bitmap)
                }
            }
            val notification = (downItem.builder ?: return).build()
            setNotiFlags(notification, downItem.status)
            addRunning(downItem)
            val notifications: NotificationManager? = MainApp.notifications(appCtx)
            notifications?.notify(downItem.notifyId, notification)
        } catch (e: Exception) {
            AppLog.skipped("MainDownSvc.updateNoti", e)
        }
    }




    fun addDownload(url: String?, referer: String?, uriItem: UriItem?, oldParts: Int, isSecret: Boolean, sync: Boolean) {
        val newUriItem: UriItem?
        val isReserved: Boolean
        if (url.isNullOrEmpty() || uriItem == null || uriItem.uriString.isNullOrEmpty() || appCtx == null) {
            return
        }
        if (sync || !isDownloading(uriItem.uriString, isSecret)) {
            newUriItem = uriItem
        } else {
            val name = uriItem.name
            var targetItem: UriItem? = null
            val numItem: NumItem? = if (!name.isNullOrEmpty()) MainUri.splitNumber(name) else null
            if (!name.isNullOrEmpty() && numItem != null) {
                val target = MainUri.createUri(
                    appCtx,
                    PrefPath.downFolder(appCtx),
                    null,
                    numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                )
                if (target != null && !isDownloading(target.uriString, isSecret)) {
                    targetItem = target
                }
            }
            if (targetItem == null) {
                uiHandler?.let { handler ->
                    handler.post(existFileToastTask())
                    return
                }
                return
            }
            newUriItem = targetItem
        }
        val archiveIcon = FileNames.archiveIconFor(newUriItem.name)
        val isGif = archiveIcon == 4
        var status = DownStatus.PAUSED
        if (BrowserSettings.downLimit.value <= 0 || runningCount(isGif) < BrowserSettings.downLimit.value) {
            isReserved = false
            status = DownStatus.RUNNING
        } else {
            isReserved = true
        }
        val itemId = insertItem(appCtx, status, archiveIcon, url, referer, newUriItem, newUriItem.size, 0L, isReserved, isSecret, SecretSettings.secretDown.value, true)
        if (itemId > 0) {
            var parts = oldParts
            if (parts < 2) {
                parts = 1
            }
            val downItem = DownItem()
            downItem.isSecret = isSecret
            downItem.id = itemId
            downItem.notifyId = ((itemId % 2147483635).toInt()) + 1
            downItem.status = status
            downItem.fileType = archiveIcon
            downItem.url = url
            downItem.referer = referer
            downItem.path = newUriItem.uriString
            downItem.readSize = newUriItem.size
            downItem.lastSize = 0L
            downItem.uriItem = newUriItem
            downItem.oldParts = parts
            downItem.urlType = urlType(url)
            downItem.isReserved = isReserved
            if (sync) {
                downItem.check = ch.opumlabs.opumbrowser.down.DownCheck.decode(DbBookDown.checkOf(appCtx, itemId))
            } else {
                // the checksums the page showed for this file; also clears those of an earlier file in this place
                ch.opumlabs.opumbrowser.web.PageChecksums.take(url)?.let { downItem.check = it }
                DbBookDown.setCheck(appCtx, itemId, downItem.check.encode())
            }
            queue.add(downItem)
            if (isReserved) {
                showProgressNoti(downItem)
                if (sync) return
                val handler = uiHandler ?: return
                handler.post { registeredToast() }
                return
            }
            if (!sync) {
                val handler = uiHandler
                if (handler == null) {
                    return
                } else {
                    handler.post { downStartToast() }
                }
            }
            retryLater(downItem)
        }
    }


    fun cancelAction(downItem: DownItem?): NotificationCompat.Action? {
        if (appCtx == null || downItem == null) {
            return null
        }
        downItem.isIndeterminate = downItem.readSize == 0L && max(downItem.totalSize, downItem.lastSize) > 0
        val intent = Intent(AppActions.DOWN_CANCEL)
        intent.putExtra("EXTRA_ID", downItem.id)
        intent.putExtra("EXTRA_PATH", downItem.path)
        intent.putExtra("EXTRA_STOP", downItem.isIndeterminate)
        intent.setPackage(getPackageName())
        return NotificationCompat.Action(
            AppR.drawable.outline_close_black_24,
            getString(if (downItem.isIndeterminate) AppR.string.stop else AppR.string.cancel),
            PendingIntent.getBroadcast(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )
    }

    fun ensureDir(path: String?): String? {
        val filePath = FileNames.downFilePath(appCtx, path)
        if (filePath.isNullOrEmpty()) {
            return null
        }
        val file = File(filePath)
        if (file.isDirectory() || file.mkdir()) {
            return filePath
        }
        return null
    }

    fun pauseAction(downItem: DownItem?): NotificationCompat.Action? {
        if (appCtx == null || downItem == null) {
            return null
        }
        if (downItem.status != DownStatus.PAUSED) {
            val intent = Intent(AppActions.DOWN_PAUSE)
            intent.putExtra("EXTRA_ID", downItem.id)
            intent.putExtra("pause", true)
            intent.setPackage(getPackageName())
            return NotificationCompat.Action(
                AppR.drawable.baseline_pause_black_24,
                getString(AppR.string.pause),
                PendingIntent.getBroadcast(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        }
        val labelRes = if (downItem.isReserved) AppR.string.start else AppR.string.resume
        val intent = Intent(AppActions.DOWN_PAUSE)
        intent.putExtra("EXTRA_ID", downItem.id)
        intent.putExtra("pause", false)
        intent.setPackage(getPackageName())
        return NotificationCompat.Action(
            AppR.drawable.baseline_play_arrow_black_24,
            getString(labelRes),
            PendingIntent.getBroadcast(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )
    }

    fun retryAction(downItem: DownItem?): NotificationCompat.Action? {
        if (appCtx == null || downItem == null) {
            return null
        }
        val intent = Intent(AppActions.DOWN_RETRY)
        intent.putExtra("EXTRA_ID", downItem.id)
        intent.setPackage(getPackageName())
        return NotificationCompat.Action(
            AppR.drawable.baseline_play_arrow_black_24,
            getString(AppR.string.retry),
            PendingIntent.getBroadcast(appCtx, nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        )
    }



    /** Bound by the download job (Android 14+): register with MainApp and take the pending downloads, like
     *  onStartCommand does for the foreground-service start. */
    override fun onBind(intent: Intent?): IBinder? {
        appCtx = getApplicationContext()
        setTimer(false)
        runInBackground(Runnable { startSetup() })
        return android.os.Binder()
    }

    override fun onCreate() {
        super.onCreate()
        started = true
        appCtx = getApplicationContext()
        setTimer(false)
        if (keepAlive) {
            return
        }
        keepAlive = true
        if (BrowserSettings.checkDown.value) {
            BrowserSettings.edit(appCtx) { set(BrowserSettings.checkDown, false) }
        }
        runInBackground(Runnable { createSetup() })
    }

    override fun onDestroy() {
        releaseService()
        super.onDestroy()
    }

    /**
     * Android 15+: the daily time for data-sync services (6 h) is used up. The service has to stop within seconds or
     * Android ends the app; the downloads are paused like the background timeout does it (they continue when OPUM
     * is opened again), and a notification says why (2026-11-20).
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        try {
            stopAll(false, true)
        } catch (e: Exception) {
            AppLog.skipped("MainDownSvc.onTimeout", e)
        }
        try {
            val ctx = appCtx ?: getApplicationContext()
            MainApp.notifications(ctx)?.let { nm ->
                val open = Intent(ctx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val builder = NotificationCompat.Builder(ctx, "Download")
                    .setSmallIcon(AppR.drawable.outline_error_white_24)
                    .setContentTitle(getString(AppR.string.down_paused_title))
                    .setContentText(getString(AppR.string.down_paused_limit))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(getString(AppR.string.down_paused_limit)))
                    .setContentIntent(PendingIntent.getActivity(ctx, nextNotiId(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    .setAutoCancel(true)
                    .setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                nm.createNotificationChannel(NotificationChannel("Download", getString(AppR.string.download), NotificationManager.IMPORTANCE_LOW))
                nm.notify(2147483644, builder.build())
            }
        } catch (e: Exception) {
            AppLog.skipped("MainDownSvc.onTimeout", e)
        }
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        appCtx = getApplicationContext()
        setTimer(false)
        runInBackground(Runnable { startSetup() })
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(intent: Intent?) {
        stopAll(false, false)
        super.onTaskRemoved(intent)
    }













    fun finishItem(downItem: DownItem?) {
        var downType: Int = 0
        if (downItem != null) {
            downItem.isRunning = false
            val context = this.appCtx
            if (context == null) return
            val handler = uiHandler ?: return
            val status = downItem.status
            if (status == DownStatus.CANCELLED) {
                removeRunning(downItem)
                return
            }
            if (status == DownStatus.DONE || status == DownStatus.INVALID) {
                val fileSize = FileNames.fileSizeOf(context, downItem.path)
                downItem.readSize = fileSize
                downItem.totalSize = fileSize
                if (fileSize == 0L && downItem.emptyAnswer && downItem.status == DownStatus.DONE) {
                    // a really empty file (".gitkeep", an empty export): kept as it is, not retried over https
                } else if (fileSize == 0L) {
                    val plainUrl = downItem.url
                    if (downItem.urlType == 0 && plainUrl != null && plainUrl.startsWith("http://") && plainUrl.length > 7) {
                        downItem.url = "https://" + plainUrl.substring(7)
                        downItem.status = DownStatus.RUNNING
                        startDownload(downItem)
                        return
                    } else {
                        if (downItem.status == DownStatus.DONE) {
                            downItem.status = DownStatus.FAILED
                        }
                        StreamUtil.deleteUri(this.appCtx, downItem.path)
                    }
                } else if (downItem.status == DownStatus.INVALID) {
                    downItem.status = DownStatus.DONE
                }
            }
            val gifUri: UriItem? = if (downItem.fileType == 4 && downItem.status == DownStatus.DONE) ImageUtil.gifUriFor(this.appCtx, downItem) else null
            if (downItem.fileType == 4 && downItem.status == DownStatus.DONE && gifUri != null) {
                val appCtx = this.appCtx
                val id = downItem.id
                val path = downItem.path
                DbBookDown.deleteFile(id, appCtx, path, UrlUtil.pageUrlOrNull(path), true)
                downItem.uriItem = gifUri
                downItem.path = gifUri.uriString
                downItem.hasSub = true
            }
            insertItem(
                this.appCtx,
                downItem.status,
                downItem.fileType,
                downItem.url,
                downItem.referer,
                downItem.uriItem,
                downItem.readSize,
                downItem.totalSize,
                false,
                downItem.isSecret,
                SecretSettings.secretDown.value,
                false
            )
            if (downItem.status == DownStatus.DONE) DbBookDown.setCheck(this.appCtx, downItem.id, downItem.check.encode())
            val uriItem: UriItem? = if (downItem.status == DownStatus.DONE) downItem.uriItem else null
            val fileType = if (downItem.status == DownStatus.DONE && uriItem != null) downItem.fileType else 0
            if (downItem.status == DownStatus.DONE && uriItem != null && fileType != 4 && fileType != 5 && fileType != 6) {
                val downType = fileKind(uriItem.name)
                if (downType == 1 || downType == 2 || downType == 3) {
                    addUri(this.appCtx, downType, uriItem)
                }
            }
            // for the downloads list and the Downloads button (2026-11-20)
            if (downItem.status == DownStatus.DONE) {
                DownState.clearFailReason(this.appCtx, downItem.id)
                DownState.markFinished(this.appCtx)
            } else if (downItem.status == DownStatus.FAILED || downItem.status == DownStatus.INVALID) {
                DownState.setFailReason(this.appCtx, downItem.id, errorText(downItem))
            }
            handler.postDelayed(ItemProgressTask(downItem), 200L)
        }
    }



    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(appCtx, runnable)
    }

    companion object {
        var lastNotifyId: Int = 0
        @JvmStatic
        fun setNotiFlags(notification: Notification?, status: Int) {
            if (notification == null) {
                return
            }
            val flags = notification.flags
            if (status == DownStatus.RUNNING) {
                notification.flags = (flags or Notification.FLAG_NO_CLEAR) and Notification.FLAG_AUTO_CANCEL.inv()
            } else if (status == DownStatus.PAUSED) {
                notification.flags = flags and (Notification.FLAG_NO_CLEAR or Notification.FLAG_AUTO_CANCEL).inv()
            } else {
                notification.flags = (flags and Notification.FLAG_NO_CLEAR.inv()) or Notification.FLAG_AUTO_CANCEL
            }
        }

        /** The "Download manager" notification for the download job's first moment (before the engine is up). */
        @JvmStatic
        fun placeholderNotification(context: Context): android.app.Notification? = try {
            MainApp.notifications(context)?.createNotificationChannel(
                NotificationChannel("Download", context.getString(AppR.string.download), NotificationManager.IMPORTANCE_LOW)
            )
            val open = Intent(context, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            NotificationCompat.Builder(context, "Download")
                .setSmallIcon(AppR.drawable.baseline_file_download_white_24)
                .setContentTitle(context.getString(AppR.string.down_manager))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                .build()
        } catch (_: Exception) { null }

        /** Free space kept besides the download itself. */
        const val MIN_FREE_BYTES = 32L * 1024 * 1024

        @JvmStatic
        fun errorText(downItem: DownItem?): Int {
            if (downItem == null) {
                return AppR.string.server_error
            }
            if (downItem.status == DownStatus.INVALID) {
                return AppR.string.invalid_url
            }
            if (downItem.outOfMemory) {
                return AppR.string.out_of_memory
            }
            if (downItem.noSpace) {
                return AppR.string.down_no_space
            }
            if (downItem.sizeMismatch) {
                return AppR.string.down_size_mismatch
            }
            if (downItem.fileChanged) {
                return AppR.string.down_changed
            }
            if (downItem.rangeIgnored) {
                return AppR.string.down_no_ranges
            }
            // 401 / 403: the site refuses the download (it needs a login, a cookie or the page it came from)
            if (downItem.httpStatus == 401 || downItem.httpStatus == 403) {
                return AppR.string.down_forbidden
            }
            // 429: the site limits how many downloads / requests it accepts
            if (downItem.httpStatus == 429) {
                return AppR.string.down_rate_limited
            }
            // 404 / 410: the file is no longer at that address (moved or deleted on the site)
            if (downItem.httpStatus == 404 || downItem.httpStatus == 410) {
                return AppR.string.down_not_found
            }
            return if (downItem.isLiveStream || Companion.isLiveUrl(downItem.url)) AppR.string.live_fail else AppR.string.server_error
        }

        @JvmStatic
        fun appendSize(sb: StringBuilder, readSize: Long) {
            if (readSize / 1024L == 0L) {
                sb.append(readSize)
                sb.append(".0 B")
            } else if (readSize / 1048576L == 0L) {
                sb.append(String.format(Locale.US, "%.1f", readSize / 1024.0f))
                sb.append(" KB")
            } else if (readSize / 1073741824 == 0L) {
                sb.append(String.format(Locale.US, "%.1f", readSize / 1048576.0f))
                sb.append(" MB")
            } else {
                sb.append(String.format(Locale.US, "%.1f", readSize / 1.0737418E9f))
                sb.append(" GB")
            }
        }

        @JvmStatic
        fun urlType(downUrl: String?): Int {
            if (downUrl.isNullOrEmpty()) {
                return 0
            }
            if (downUrl.startsWith("m3u8:")) {
                return 2
            }
            if (downUrl.startsWith("reddit:")) {
                return 4
            }
            if ((downUrl.startsWith("https://v.redd.it/") && downUrl.contains("DASHPlaylist.mpd")) || downUrl.startsWith(
                    "https://www.redditmedia.com/mediaembed/"
                ) || downUrl.startsWith("https://cdn.embedly.com/widgets/media.html")
            ) {
                return 3
            }
            if (downUrl.startsWith("kakao1:")) {
                return 5
            }
            if (downUrl.startsWith("kakao2:")) {
                return 6
            }
            if (downUrl.startsWith("dzen1:")) {
                return 7
            }
            if (downUrl.startsWith("dzen2:")) {
                return 8
            }
            if (downUrl.startsWith("vimeo1:")) {
                return 9
            }
            if (downUrl.startsWith("vimeo2:")) {
                return 10
            }
            if (downUrl.startsWith("tsfile:")) {
                return 11
            }
            if (downUrl.startsWith("tsfake:")) {
                return 12
            }
            if (downUrl.startsWith("m3fake:") || downUrl.startsWith("izle:")) {
                return 1
            }
            if (downUrl.startsWith("torrent:")) {
                return 13
            }
            if (downUrl.startsWith("blob:")) {
                return 14
            }
            if (downUrl.startsWith("mix:")) {
                return 15
            }
            return if (downUrl.endsWith(".m3u8") || "m3u8".equals(
                    FileNames.fileExtOf(downUrl, false),
                    ignoreCase = true
                )
            ) 1 else 0
        }

        @JvmStatic
        fun nextNotiId(): Int {
            val nextId: Int = (lastNotifyId + 1) % 2147483636
            lastNotifyId = nextId
            if (nextId >= 13) {
                return nextId
            }
            lastNotifyId = 13
            return 13
        }

        @JvmStatic
        fun segmentName(index: Int, digits: Int, segmentDir: String?): String {
            val sb = StringBuilder().append(segmentDir).append("/")
            sb.append(TextFormat.zeroPadded(index, digits))
            sb.append("v")
            return sb.toString()
        }

        @JvmStatic
        fun isLiveUrl(url: String?): Boolean {
            val host = UrlUtil.hostOf(url, true)
            return url != null && !host.isNullOrEmpty() && host.length + 1 < url.length && url.indexOf("live", host.length + 1) != -1
        }

        /**
         * Size of each range part (a multiple of 1 KB), lowering the part count until every part but the
         * last gets at least one unit (4 MB, 8 MB for fbcdn.net). Returns 0 when splitting is not worth it.
         */
        private fun partSize(item: DownItem, url: String?): Long {
            val host = UrlUtil.hostOf(url, true)
            // at least 4 MB per part (8 MB for fbcdn.net; was 1 / 4 MB): files under 8 MB use one connection
            val unit =
                if (!host.isNullOrEmpty() && host.endsWith("fbcdn.net")) 0x800000L else 0x400000L
            val rest = item.videoLength - unit
            if (rest <= 0) {
                return 0
            }
            while (true) {
                val parts = item.oldParts
                if (rest < (parts - 1) * unit) {
                    item.oldParts = parts - 1
                    if (item.oldParts < 2) {
                        return 0
                    }
                    continue
                }
                if (parts < 2) {
                    return 0
                }
                var size = item.videoLength / parts
                if (size % 1024 != 0L) {
                    size += 1024 - size % 1024
                }
                while (rest < (item.oldParts - 1) * size) {
                    size -= 1024
                    if (size < 0) {
                        return 0
                    }
                }
                return max(size, 0)
            }
        }
    }
}
