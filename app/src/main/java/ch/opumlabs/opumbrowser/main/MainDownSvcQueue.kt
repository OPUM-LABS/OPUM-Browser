package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.down.DownStatus
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.NotificationManager
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.hasPath
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.setStatus
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.StartDownloadTask
import ch.opumlabs.opumbrowser.main.MainDownSvc.ItemDoneTask
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import ch.opumlabs.opumbrowser.down.ChecksumMaker
import ch.opumlabs.opumbrowser.down.ChecksumText

internal fun MainDownSvc.finishItemStep(): DownSaveListener {
    return object : DownSaveListener {
        override fun uiHandler(): Handler? {
            return this@finishItemStep.uiHandler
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
            val handler = this@finishItemStep.uiHandler
            if (downItem == null || downItem.status != DownStatus.RUNNING || handler == null) {
                return
            }
            handler.postDelayed(this@finishItemStep.ItemDoneTask(downItem), 200L)
        }

        override fun onStartOver(downItem: DownItem, run: Int) = startOver(downItem, run)
    }
}

internal fun MainDownSvc.startSetup() {
    if (uiHandler == null) {
        uiHandler = Handler(Looper.getMainLooper())
    }
    updateForeground()
    val mainApp: MainApp = MainApp.from(appCtx) ?: return
    if (!mainApp.downBinding) {
        mainApp.downBinding = true
        mainApp.downStarting = true
        mainApp.pendingRefresh = true
        mainApp.pendingActionId = 0L
        mainApp.pendingAction = 0
        mainApp.pendingDownUrl = null
        mainApp.pendingDownName = null
        mainApp.pendingDownItem = null
        mainApp.pendingDownMulti = 0
        mainApp.pendingDownList = null
    }
    mainApp.downService = this
    val downBusyListener = mainApp.downBusyListener
    val downListListener = mainApp.downListListener
    busyListener = downBusyListener
    listListener = downListListener
    mainApp.execute(Runnable { mainApp.loadSaved() })
}

/** Joins the next finished download waiting in line (in the background). */
internal fun MainDownSvc.runNextPendingTask(): Runnable = Runnable {
    runInBackground(Runnable { onItemDone(queue.nextJoin()) })
}

internal fun MainDownSvc.stopIfIdleNow() {
    stopIfIdle(false)
}

internal fun MainDownSvc.removeItem(id: Long, withFile: Boolean) {
    if (appCtx == null) {
        return
    }
    queue.locked {
        val downItem = queue.find(id) ?: return@locked
        downItem.status = if (withFile) 3 else 6
        removeRunning(downItem)
        if (queue.remove(downItem)) {
            stopIfIdle(false)
        } else {
            startNext()
        }
    }
}

internal fun MainDownSvc.retryLater(downItem: DownItem) {
    downItem.outOfMemory = false
    downItem.noSpace = false; downItem.sizeMismatch = false; downItem.rangeIgnored = false; downItem.httpStatus = 0
    downItem.fileChanged = false; downItem.startedOver = 0
    runInBackground(StartDownloadTask(downItem))
}

/**
 * The parts of start [run] no longer fit the file on the server (it was replaced, or the server sends other parts than
 * asked): deletes them and loads the file from its first byte over one connection. Gives up when it keeps happening.
 */
internal fun MainDownSvc.startOver(downItem: DownItem, run: Int) {
    synchronized(downItem) {
        if (downItem.run != run || downItem.status != DownStatus.RUNNING) return
        downItem.run++ // the other workers stop
    }
    if (++downItem.startedOver > MAX_START_OVER) {
        downItem.fileChanged = true
        downItem.status = DownStatus.FAILED
        finishItem(downItem)
        return
    }
    downItem.segmentDir?.let { java.io.File(it).listFiles() }?.forEach { it.delete() }
    downItem.oldParts = 1
    downItem.videoLength = 0
    downItem.readSize = 0
    downItem.lastSize = 0
    runInBackground { if (downItem.status == DownStatus.RUNNING) startDownload(downItem) }
}

/** A file that changes this often while it is downloaded never arrives whole. */
private const val MAX_START_OVER = 3

internal fun MainDownSvc.stopAll(restart: Boolean, restartPending: Boolean) {
    if (stopping) {
        return
    }
    val downItems = queue.takeAll()
    if (downItems.isEmpty() && !merge.merging) {
        stopIfIdle(false)
        return
    }
    val context = this.appCtx ?: return
    stopping = true
    if (restartPending && !BrowserSettings.checkDown.value) {
        BrowserSettings.edit(context) { set(BrowserSettings.checkDown, true) }
    }
    synchronized(merge.mergeLock) {
        try {
            finishMerge()
            for (downItem in downItems) {
                val status = downItem.status
                if (status == DownStatus.RUNNING) {
                    downItem.pauseRequested = true
                    if (restart) {
                        downItem.status = DownStatus.CANCELLED
                        val path = downItem.path
                        DbBookDown.deleteFile(downItem.id, context, path, UrlUtil.pageUrlOrNull(path), true)
                        MainUtil.noOp(downItem.segmentDir)
                    } else {
                        downItem.status = DownStatus.PAUSED
                        setStatus(context, downItem.id, downItem.readSize, downItem.totalSize, true)
                    }
                } else if (status == DownStatus.PAUSED && downItem.isReserved) {
                    downItem.pauseRequested = true
                    setStatus(context, downItem.id, 0L, 0L, true)
                }
                removeRunning(downItem)
                downItem.pauseRequested = false
            }
            notifyBusy(true)
            stopIfIdle(restartPending)
        } catch (e: Exception) {
            AppLog.skipped("MainDownSvc.stopAll", e)
        }
    }
    stopping = false
}

/** Pauses or resumes the download [id]; one not queued (resume) is started again through [handleAction]. */
internal fun MainDownSvc.pauseItem(id: Long, pause: Boolean) {
    queue.locked { items ->
        if (items.isEmpty() || !clickAllowed()) {
            return@locked
        }
        val downItem = queue.find(id)
        if (downItem == null) {
            if (!pause) {
                handleAction(1, id)
            }
            return@locked
        }
        if (downItem.pauseRequested || downItem.cancelRequested) {
            uiHandler?.post { pauseBusyToast() }
            return@locked
        }
        if (!pause) {
            if (downItem.status == DownStatus.PAUSED) {
                downItem.pauseRequested = true
                downItem.status = DownStatus.RUNNING
                downItem.isReserved = false
                setStatus(appCtx, id, downItem.readSize, downItem.totalSize, pause)
                notifyProgress(downItem.status, id)
                retryLater(downItem)
            }
        } else if (downItem.status == DownStatus.RUNNING) {
            downItem.pauseRequested = true
            downItem.status = DownStatus.PAUSED
            setStatus(appCtx, id, downItem.readSize, downItem.totalSize, pause)
            notifyProgress(downItem.status, id)
            onItemProgress(downItem)
        }
        downItem.pauseRequested = false
    }
}

/** At most one pause / resume / cancel every 500 ms. */
private fun MainDownSvc.clickAllowed(): Boolean {
    val now = System.currentTimeMillis()
    if (now - lastProgressTime < 500) {
        return false
    }
    lastProgressTime = now
    return true
}

internal fun MainDownSvc.onItemDone(downItem: DownItem?) {
    if (downItem == null) {
        return
    }
    if (downItem.status != DownStatus.JOINING || downItem.isMerging) {
        joinNextLater(downItem)
        return
    }
    downItem.isMerging = true
    val tempPath = downItem.tempPath
    val copied: Boolean = if (downItem.wasResumed) {
        if (downItem.urlType == 0) prepareChecksums(downItem)
        copyFile(downItem, tempPath, downItem.path, true)
    } else if (downItem.urlType == 0) {
        prepareChecksums(downItem)
        // plain HTTP download (urlType 0; HLS / video types keep the old join, their sizes are estimates):
        // the parts go straight into the download location (no joined temp copy)
        copyParts(downItem, downItem.path)
    } else {
        val segmentDir = segmentPath(downItem, false)
        if (segmentDir.isNullOrEmpty()) {
            false
        } else if (downItem.urlType == 15) {
            if (!tempPath.isNullOrEmpty()) muxAudio(downItem, segmentDir, tempPath) else copyFile(downItem, segmentDir, downItem.path, true)
        } else if (downItem.segmentCount > 0) {
            val segmentFile = segmentPath(downItem, true)
            if (segmentFile.isNullOrEmpty()) false else muxAudio(downItem, segmentDir, segmentFile)
        } else {
            saveStream(downItem, segmentDir)
        }
    }
    downItem.checksums?.let { if (copied) downItem.check.finish(it.finish()) }
    downItem.checksums = null
    downItem.status = if (copied) 3 else 4
    finishItem(downItem)
    if (copied) {
        MainUtil.noOp(downItem.segmentDir)
    }
    joinNextLater(downItem)
}

/** Loads the checksum files the page linked to, then sets up the calculation for the copy that follows. */
private fun MainDownSvc.prepareChecksums(downItem: DownItem) {
    val check = downItem.check
    if (!check.hasPublished()) {
        for (address in check.files) {
            val text = ch.opumlabs.opumbrowser.web.PageChecksums.load(appCtx, address, downItem.referer) ?: continue
            check.add(ChecksumText.fromFile(ChecksumText.lastPart(address).orEmpty(), text, check.names))
            if (check.hasPublished()) break
        }
    }
    downItem.checksums = ChecksumMaker(check.algorithms())
}

/** [downItem] leaves the join line; the next one in line is joined shortly after. */
private fun MainDownSvc.joinNextLater(downItem: DownItem) {
    downItem.isMerging = false
    downItem.wasResumed = false
    downItem.tempPath = null
    if (queue.joinDone(downItem)) {
        uiHandler?.postDelayed(runNextPendingTask(), 200L)
    }
}

internal fun MainDownSvc.loadSaved() {
    var cursor: Cursor?
    var mainDownSvc = this
    val context = mainDownSvc.appCtx ?: return
    var downItems: ArrayList<DownItem?>? = null
    try {
        cursor = DbUtil.query(
            get(context).writableDatabase,
            "DbBookDown_table",
            null,
            "_status!=?",
            arrayOf<String?>(DownStatus.DONE.toString()),
            null
        )
        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_secret")
                    val statusCol = cursor.getColumnIndex("_status")
                    val urlCol = cursor.getColumnIndex("_url")
                    val rsv1Col = cursor.getColumnIndex("_rsv1")
                    val dirCol = cursor.getColumnIndex("_dir")
                    val dnameCol = cursor.getColumnIndex("_dname")
                    val pathCol = cursor.getColumnIndex("_path")
                    val nameCol = cursor.getColumnIndex("_name")
                    val sizeCol = cursor.getColumnIndex("_size")
                    val fastCol = cursor.getColumnIndex("_fast")
                    do {
                        val sdkInt = cursor.getInt(statusCol)
                        if (sdkInt == 3 || sdkInt == 4 || sdkInt == 5) {
                            downItems = downItems
                        } else {
                            val uriItem = UriItem()
                            uriItem.dirPath = cursor.getString(dirCol)
                            uriItem.dirName = cursor.getString(dnameCol)
                            uriItem.uriString = cursor.getString(pathCol)
                            uriItem.name = cursor.getString(nameCol)
                            val loaded = downItems
                            try {
                                uriItem.size = cursor.getLong(sizeCol)
                                val downItem = DownItem()
                                downItem.uriItem = uriItem
                                downItem.isSecret = cursor.getInt(columnIndex) == 1
                                downItem.url = cursor.getString(urlCol)
                                downItem.referer = cursor.getString(rsv1Col)
                                downItem.oldParts = cursor.getInt(fastCol)
                                downItems =
                                    if (loaded == null) ArrayList<DownItem?>() else loaded
                                downItems.add(downItem)
                            } catch (_: Exception) {
                                downItems = loaded
                            }
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("MainDownSvc.loadSaved", e)
            }
        }
    } catch (_: Exception) {
        cursor = null
    }
    val items = downItems
    if (cursor != null) {
        try {
            cursor.close()
        } catch (_: Exception) {
        }
    }
    if (items.isNullOrEmpty()) {
        return
    }
    val size = items.size
    var index = 0
    while (index < size) {
        val nextIndex = index + 1
        (items[index])?.let { downItem ->
            mainDownSvc.addDownload(
                downItem.url,
                downItem.referer,
                downItem.uriItem,
                downItem.oldParts,
                downItem.isSecret,
                true
            )
            mainDownSvc = this
        }
        index = nextIndex
    }
}

/** Restarts the download [id] (cancel of a stopped one); one not queued is started again through [handleAction]. */
internal fun MainDownSvc.cancelItem(id: Long) {
    queue.locked {
        if (!clickAllowed()) {
            return@locked
        }
        val downItem = queue.find(id)
        if (downItem == null) {
            handleAction(2, id)
            return@locked
        }
        if (downItem.pauseRequested) {
            uiHandler?.post { cancelBusyToast() }
            return@locked
        }
        if (downItem.status != DownStatus.RUNNING) {
            downItem.pauseRequested = true
            downItem.status = DownStatus.RUNNING
            downItem.isReserved = false
            setStatus(appCtx, id, downItem.readSize, downItem.totalSize, false)
            notifyProgress(downItem.status, id)
            retryLater(downItem)
        }
        downItem.pauseRequested = false
    }
}

internal fun MainDownSvc.stopIfIdle(restartPending: Boolean) {
    if (queue.hasItems || merge.merging) {
        return
    }
    if (keepAlive) {
        stopPending = false
    } else {
        if (stopPending) {
            return
        }
        stopPending = true
        this.restartPending = restartPending
        runInBackground(Runnable { stopService() })
    }
}

internal fun MainDownSvc.addRunning(downItem: DownItem?) {
    downItem?.let { queue.addRunning(it) }
}

internal fun MainDownSvc.onItemProgress(downItem: DownItem?) {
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
    if (status != DownStatus.RUNNING && status != DownStatus.JOINING) {
        waitingNoti = true
        updateNoti(downItem)
        waitingNoti = false
        return
    }
    if (!queue.markProgress(downItem)) {
        return
    }
    val listenerFocused = busyState == 2 || busyListener?.hasFocus() == true
    if (listenerFocused) {
        return
    }
    uiHandler?.let { handler ->
        handler.removeCallbacks(progressRunnable)
        handler.postDelayed(progressRunnable, 400L)
    }
}

/** Refreshes the next notification waiting for it ([sync]: after the usual 400 ms, else at once). */
internal fun MainDownSvc.flushFinished(sync: Boolean) {
    if (!queue.hasProgress()) {
        return
    }
    uiHandler?.let { handler ->
        handler.removeCallbacks(progressRunnable)
        if (sync) {
            handler.postDelayed(progressRunnable, 400L)
        } else {
            handler.post(progressRunnable)
        }
    }
}

/** With a download limit: starts the first reserved download when a place is free. */
internal fun MainDownSvc.startNext() {
    if (BrowserSettings.downLimit.value <= 0) {
        return
    }
    queue.locked { items ->
        if (items.isEmpty() || appCtx == null || runningCount(false) >= BrowserSettings.downLimit.value) {
            return@locked
        }
        val downItem = items.firstOrNull { it.status == DownStatus.PAUSED && it.isReserved } ?: return@locked
        downItem.status = DownStatus.RUNNING
        downItem.isReserved = false
        setStatus(appCtx, downItem.id, downItem.readSize, downItem.totalSize, false)
        notifyProgress(downItem.status, downItem.id)
        retryLater(downItem)
    }
}

/** Downloads running now ([gifOnly]: GIF downloads only). */
internal fun MainDownSvc.runningCount(gifOnly: Boolean): Int =
    queue.snapshot().count { it.status == DownStatus.RUNNING && (!gifOnly || it.fileType == 4) }

internal fun MainDownSvc.appendTime(sb: StringBuilder, millis: Long) {
    if (millis <= 0) {
        if (secondText.isNullOrEmpty()) {
            secondText = getString(AppR.string.time_s)
        }
        sb.append("0")
        sb.append(secondText)
        return
    }
    val seconds = millis / 1000
    if (seconds == 0L) {
        if (secondText.isNullOrEmpty()) {
            secondText = getString(AppR.string.time_s)
        }
        sb.append("1")
        sb.append(secondText)
        return
    }
    val minutes = millis / 60000
    if (minutes == 0L) {
        if (secondText.isNullOrEmpty()) {
            secondText = getString(AppR.string.time_s)
        }
        sb.append(seconds)
        sb.append(secondText)
        return
    }
    var hours = millis / 3600000
    if (hours == 0L) {
        if (minuteText.isNullOrEmpty()) {
            minuteText = getString(AppR.string.time_m)
        }
        if (secondText.isNullOrEmpty()) {
            secondText = getString(AppR.string.time_s)
        }
        sb.append(minutes)
        sb.append(minuteText)
        sb.append(" ")
        sb.append((millis % 60000) / 1000)
        sb.append(secondText)
        return
    }
    val days = millis / 86400000
    val hourText = this.hourText
    if (days != 0L) {
        if (hourText.isNullOrEmpty()) {
            this.hourText = getString(AppR.string.time_h)
        }
        if (hours > 999) {
            hours = 999
        }
        sb.append(hours)
        sb.append(this.hourText)
        return
    }
    if (hourText.isNullOrEmpty()) {
        this.hourText = getString(AppR.string.time_h)
    }
    if (minuteText.isNullOrEmpty()) {
        minuteText = getString(AppR.string.time_m)
    }
    sb.append(hours)
    sb.append(this.hourText)
    sb.append(" ")
    sb.append((millis % 3600000) / 60000)
    sb.append(minuteText)
}

internal fun MainDownSvc.removeRunning(downItem: DownItem?) {
    if (appCtx == null || downItem == null || downItem.builder == null) {
        return
    }
    downItem.builder = null
    queue.toWaiting(downItem)
    val notifications: NotificationManager? = MainApp.notifications(appCtx)
    notifications?.cancel(downItem.notifyId)
}

/** True when [uriString] is being downloaded now or is a saved download. */
internal fun MainDownSvc.isDownloading(uriString: String?, isSecret: Boolean): Boolean {
    if (uriString.isNullOrEmpty()) {
        return false
    }
    return queue.snapshot().any { it.path == uriString } || hasPath(appCtx, uriString, isSecret)
}

/** Adds `bytes` to the item's progress and refreshes the notification at most every 800 ms.  */
internal fun MainDownSvc.addProgress(item: DownItem, bytes: Long) {
    item.totalSize += bytes
    if (item.readSize != 0L && item.readSize < item.totalSize) {
        item.readSize = item.totalSize
    }
    val now = System.currentTimeMillis()
    if (item.lastTime == 0L || now - item.lastTime > 800) {
        item.lastTime = now
        onItemProgress(item)
        notifyItemChanged(item)
    }
}

/** [downItem] is done: out of the queue, then the next reserved one starts or the service stops when idle. */
internal fun MainDownSvc.updateItem(downItem: DownItem?) {
    if (downItem == null) {
        return
    }
    queue.locked { items ->
        if (items.isEmpty()) {
            return@locked
        }
        if (queue.remove(downItem)) {
            stopIfIdle(false)
        } else {
            startNext()
        }
    }
}
