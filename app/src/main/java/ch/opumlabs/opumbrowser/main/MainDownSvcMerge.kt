package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.list.FileType
import java.util.ArrayList
import android.app.NotificationManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.setSize
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.insertItem
import ch.opumlabs.opumbrowser.db.book.DbBookSub.Companion.putSub
import ch.opumlabs.opumbrowser.down.DownParseDzen
import ch.opumlabs.opumbrowser.down.DownParseDzen.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseKakao
import ch.opumlabs.opumbrowser.down.DownParseKakao.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseM3u8
import ch.opumlabs.opumbrowser.down.DownParseM3u8.Companion.queryOf
import ch.opumlabs.opumbrowser.down.DownParseM3u8.DownParseListener
import ch.opumlabs.opumbrowser.down.DownParseReddit
import ch.opumlabs.opumbrowser.down.DownParseVimeo.vimeoSegments
import ch.opumlabs.opumbrowser.down.DownSaveAudio.saveAudio
import ch.opumlabs.opumbrowser.down.DownSavePath.savePathPart
import ch.opumlabs.opumbrowser.down.DownSaveSplit.encItemAt
import ch.opumlabs.opumbrowser.down.DownSaveSplit.fetchBytes
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.pref.PrefPath
import java.io.File
import ch.opumlabs.opumbrowser.down.DownHls
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.Collections
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.MainDownSvc.SegmentsDoneStep
import ch.opumlabs.opumbrowser.main.MainDownSvc.StartedTask
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownSaveListener
import ch.opumlabs.opumbrowser.main.MainDownSvc.EncItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.MainDownSvc.ParseItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.SortDown

internal fun MainDownSvc.savePartStep(downItem: DownItem?, url: String?, part: Int, digits: Int, listener: DownSaveListener, run: Int) {
    savePathPart(appCtx, downItem, url, part, digits, 0, 0, false, listener, run)
}

internal fun MainDownSvc.saveAudioTask(downItem: DownItem?, url: String?, listener: DownSaveListener, run: Int) {
    saveAudio(appCtx, downItem, url, 0, 0, false, listener, run)
}

internal fun MainDownSvc.resolveKeysStep(outer: MainDownSvc, downParseM3u8: DownParseM3u8, downItem: DownItem, m3u8Item: M3u8Item, query: String): DownParseListener {
    return object : DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            val downParseM3u = downParseM3u8
            val masterFound = downParseM3u.masterFound
            if (masterFound) {
                val isApi = MainConst.isApi28
                downItem.referer = null
            }
            val encKeys = downParseM3u.encKeys
            if (!encKeys.isNullOrEmpty()) {
                downItem.videoKeys = downParseM3u.resolveKeys(m3u8Item.url, downItem.referer, query)
                downItem.videoSegments = downParseM3u.segmentList
            }
            val live = downParseM3u.liveList && !list.isNullOrEmpty()
            downParseM3u.release()
            if (live) {
                outer.failLive(downItem)
                return
            }
            outer.startM3u8(downItem, m3u8Item, null, list)
        }
    }
}

internal fun MainDownSvc.startSegmentsStep(parser: DownParseM3u8, downItem: DownItem, items: MutableList<String?>): DownParseListener {
    return object : DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            parser.release()
            startSegments(downItem, items, list)
        }
    }
}

internal fun MainDownSvc.checkKeysStep(downParseM3u8: DownParseM3u8, downItem: DownItem, m3u8Item: M3u8Item, query: String, items: MutableList<String?>): DownParseListener {
    return object : DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            val downParseM3u = downParseM3u8
            val encKeys = downParseM3u.encKeys
            if (!encKeys.isNullOrEmpty()) {
                downItem.audioKeys = downParseM3u.resolveKeys(m3u8Item.url, downItem.referer, query)
                downItem.audioSegments = downParseM3u.segmentList
            }
            downParseM3u.release()
            startSegments(downItem, items, list)
        }
    }
}

/**
 * Second stage of a stream download: `segments` is the media playlist's segment list.
 * Some sources have a separate audio playlist, which is parsed first (async) or derived here;
 * everything ends in [.C] with the video segments and the optional audio segments.
 */
internal fun MainDownSvc.startM3u8(item: DownItem?, m3u: M3u8Item?, parse: ParseItem?, segments: MutableList<String?>?) {
    if (item == null) {
        return
    }
    if (item.url.isNullOrEmpty() || item.path.isNullOrEmpty() || appCtx == null) {
        return
    }
    if (segments.isNullOrEmpty()) {
        item.status = DownStatus.INVALID
        finishItem(item)
        return
    }
    item.audioStart = segments.size
    var audio: MutableList<String?>? = null
    when (item.urlType) {
        1 -> {
            val base = if (parse != null) parse.base else null
            val altAudio = parse != null && parse.altAudio
            val hdAudio = parse != null && parse.hdAudio
            if (altAudio) {
                var audioUrl = "${base}a1"
                var found = UrlUtil.isImageUrl(appCtx, audioUrl, item.referer)
                if (!found) {
                    audioUrl = "${base}a2"
                    found = UrlUtil.isImageUrl(appCtx, audioUrl, item.referer)
                }
                if (found) {
                    val key = queryOf(audioUrl)
                    val parser = DownParseM3u8(appCtx)
                    parser.parseMaster(
                        audioUrl,
                        item.referer,
                        key,
                        startSegmentsStep(parser, item, segments)
                    )
                    return
                }
            } else if (hdAudio && segments.size == 1) {
                // The "hd" playlist we were given is the audio track; download the video next to it.
                val first = segments[0]
                if (!first.isNullOrEmpty() && first.endsWith("_mp4_hd.audio.mp4")) {
                    segments.set(0, first.replace("_mp4_hd.audio.mp4", "_mp4_hd.mp4"))
                    audio = ArrayList()
                    audio.add(first)
                }
            }
        }

        2 -> if (m3u != null && !m3u.audioUrl.isNullOrEmpty()) {
            val key = queryOf(m3u.url)
            val parser = DownParseM3u8(appCtx)
            parser.parseSegments(
                null,
                m3u.url,
                item.referer,
                key,
                m3u.audioUrl,
                checkKeysStep(parser, item, m3u, key ?: "", segments)
            )
            return
        }

        4 -> if (m3u != null) {
            audio = DownParseReddit.redditSegments(m3u.audioUrl)
        }

        6 -> if (m3u != null) {
            audio = DownParseKakao.segmentUrls(appCtx, m3u.url, item.referer, m3u.audioTemplate, m3u.audioUrl, item, null)
        }

        8 -> if (m3u != null) {
            audio = DownParseDzen.segmentUrls(appCtx, m3u.url, item.referer, m3u.audioTemplate, m3u.audioUrl, item, null)
        }

        10 -> if (m3u != null) {
            audio = vimeoSegments(m3u.vimeoJson, m3u.base, null, true)
        }

        else -> {}
    }
    startSegments(item, segments, audio)
}

/** A segment's size: its byte range (#EXT-X-BYTERANGE), else asked from the server. */
internal fun MainDownSvc.segmentLength(url: String?, referer: String?): Long {
    val ranged = DownHls.rangeLength(url)
    return if (ranged > 0) ranged else StreamUtil.contentLengthOf(appCtx, DownHls.split(url).first, referer)
}

/** A live stream (playlist without an end marker) cannot be downloaded: fail with a clear reason (2026-11-20). */
internal fun MainDownSvc.failLive(downItem: DownItem): Boolean {
    downItem.isLiveStream = true
    downItem.status = DownStatus.FAILED
    finishItem(downItem)
    return true
}

internal fun MainDownSvc.startSegments(downItem: DownItem, list: MutableList<String?>?, segments: MutableList<String?>?) {
    val type: String?
    if (downItem.url.isNullOrEmpty() || downItem.path.isNullOrEmpty() || appCtx == null || list == null) {
        return
    }
    val readSizeNow = downItem.readSize
    val oldParts = downItem.oldParts
    val size = if (segments != null) segments.size else 0
    downItem.segmentCount = size
    if (segments != null && size > 0) {
        list.addAll(segments)
    }
    val partCount = list.size
    downItem.partCount = partCount
    var oldPartsNow = downItem.oldParts
    if (oldPartsNow < 2) {
        downItem.oldParts = 1
        oldPartsNow = 1
    }
    if (oldPartsNow > partCount) {
        downItem.oldParts = partCount
        oldPartsNow = partCount
    }
    var perTask = partCount / oldPartsNow
    val rest = partCount % oldPartsNow
    if (rest != 0) {
        perTask++
    }
    if (perTask == 0 && rest == 0) {
        downItem.status = DownStatus.FAILED
        finishItem(downItem)
        return
    }
    val dir = ensureDir(downItem.path)
    downItem.segmentDir = dir
    if (dir.isNullOrEmpty()) {
        downItem.status = DownStatus.FAILED
        finishItem(downItem)
        return
    }
    var doneSize = downItem.readSize
    if (doneSize == 0L) {
        doneSize = segmentLength(list[downItem.audioStart / 2], downItem.referer) * (downItem.audioStart.toLong())
        downItem.readSize = doneSize
        val segmentCount = downItem.segmentCount
        if (segmentCount > 0 && segments != null) {
            val segmentSize = segmentLength(segments[segmentCount / 2], downItem.referer)
            downItem.audioOffset = segmentSize
            doneSize = (segmentSize * (downItem.segmentCount.toLong())) + downItem.readSize
            downItem.readSize = doneSize
        }
    } else {
    }
    val readSize = doneSize
    if (readSize != readSizeNow || downItem.oldParts != oldParts) {
        setSize(appCtx, downItem.id, readSize, downItem.oldParts)
    }
    downItem.partsDone = 0
    downItem.audioDone = 0
    downItem.videoRead = 0L
    downItem.audioRead = 0L
    downItem.totalSize = 0L
    downItem.startTime = System.currentTimeMillis()
    downItem.lastTime = 0L
    onItemProgress(downItem)
    downItem.isRunning = false
    if (downItem.status == DownStatus.RUNNING) {
        var sign = TextFormat.signOf(downItem.partCount)
        val segmentsDoneStep: SegmentsDoneStep = SegmentsDoneStep()
        val context = appCtx
        val videoKeys = downItem.videoKeys
        val firstKey: EncItem? = if (videoKeys.isNullOrEmpty()) null else encItemAt(0, videoKeys)
        val keyBytes: ByteArray? = if (firstKey == null) null else fetchBytes(context, firstKey.keyUri, downItem.referer)
        if (firstKey == null || keyBytes == null) {
            type = null
        } else {
            firstKey.fetched = keyBytes
            type = firstKey.keyUri
        }
        val audioKeys = downItem.audioKeys
        val encItem: EncItem? = if (!audioKeys.isNullOrEmpty()) encItemAt(0, downItem.audioKeys) else null
        if (!audioKeys.isNullOrEmpty() && encItem != null) {
            if (MainUtil.sameObject(encItem.keyUri, type)) {
                encItem.fetched = keyBytes
            } else {
                fetchBytes(context, encItem.keyUri, downItem.referer)?.let { fetched ->
                    encItem.fetched = fetched
                }
            }
        }
        val oldPartCount = downItem.oldParts
        var index = 0
        while (index < oldPartCount && downItem.status == DownStatus.RUNNING) {
            val nextIndex = sign
            ch.opumlabs.opumbrowser.down.DownPool.execute(StartedTask(downItem, list, perTask, index, nextIndex, segmentsDoneStep))
            index++
            sign = nextIndex
        }
        uiHandler?.postDelayed({ downloadProgressTask(downItem) }, 1000L)
    }
}

internal fun MainDownSvc.finishMerge() {
    if (appCtx != null) {
        merge.merging = false
        merge.mergeQueue = null
        merge.mergeTotal = 0
        merge.mergeDone = 0
        merge.mergeFail = 0
        merge.mergeDoneBase = 0
        merge.mergeFailBase = 0
        val mergeDir = merge.mergeDir
        merge.mergeDir = null
        MainUtil.noOp(mergeDir)
        if (merge.mergeNoti != null) {
            merge.mergeNoti = null
            val notifications: NotificationManager? = MainApp.notifications(appCtx)
            notifications?.cancel(2147483644)
        }
    }
}

/**
 * Muxes a separately downloaded video and audio file into one mp4 and saves it to the item's
 * destination. If muxing fails the video is saved alone and the audio is kept as a separate
 * .aac download.
 */
internal fun MainDownSvc.muxAudio(item: DownItem?, video: String?, audio: String?): Boolean {
    if (item == null) {
        return false
    }
    var out: String? = null
    var ok = false
    try {
        out = FileNames.downFilePath(appCtx, item.path) + ".mp4"
        if (video != null && audio != null) {
            ok = mux(item, out, video, audio)
        }
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvc.muxAudio", e)
    } catch (err: OutOfMemoryError) {
        AppLog.skipped("MainDownSvc.muxAudio", err)
    }
    if (ok) {
        if (!video.isNullOrEmpty()) {
            File(video).delete()
        }
        if (!audio.isNullOrEmpty()) {
            File(audio).delete()
        }
        return copyFile(item, out, item.path, true)
    }
    if (!out.isNullOrEmpty()) {
        File(out).delete()
    }
    val saved = copyFile(item, video, item.path, true)
    val audioSize = FileNames.fileSizeOf(appCtx, audio)
    (MainUri.createUri(appCtx, PrefPath.downFolder(appCtx), null, (FileNames.stripExtension(item.uriItem?.name) ?: "audio") + ".aac"))?.let { target ->
        StreamUtil.moveFileOrUri(appCtx, audio, target.uriString)
        insertItem(
            appCtx,
            DownStatus.DONE,
            FileType.AUDIO,
            item.url,
            item.referer,
            target,
            audioSize,
            audioSize,
            false,
            item.isSecret,
            SecretSettings.secretDown.value,
            false
        )
        putSub(appCtx, 0, item.path, target.uriString)
        item.hasSub = true
    }
    return saved
}

@Throws(Exception::class)
internal fun MainDownSvc.mux(item: DownItem, out: String, video: String, audio: String): Boolean {
    val muxer = MediaMuxer(out, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val videoIn = MediaExtractor()
    videoIn.setDataSource(video)
    videoIn.selectTrack(0)
    val videoFormat = videoIn.getTrackFormat(0)
    val videoTrack = muxer.addTrack(videoFormat)
    val audioIn = MediaExtractor()
    audioIn.setDataSource(audio)
    audioIn.selectTrack(0)
    val audioFormat = audioIn.getTrackFormat(0)
    val audioTrack = muxer.addTrack(audioFormat)
    var pixels = 0
    try {
        pixels = videoFormat.getInteger("width") * videoFormat.getInteger("height")
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvcMerge.mux", e)
    }
    var adts = false
    try {
        adts = audioFormat.getInteger("is-adts") == 1
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvcMerge.mux", e)
    }
    val buffer = ByteBuffer.allocate(max(230400, pixels))
    val info = MediaCodec.BufferInfo()
    item.cancelRequested = true
    item.startTime = System.currentTimeMillis()
    item.lastTime = 0
    item.firstSize = 0
    item.readSize = File(video).length() + File(audio).length()
    item.totalSize = 0
    muxer.start()
    videoIn.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
    val videoOk = copyTrack(item, videoIn, muxer, videoTrack, buffer, info, false)
    videoIn.release()
    var audioOk = false
    if (videoOk) {
        audioIn.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        audioOk = copyTrack(item, audioIn, muxer, audioTrack, buffer, info, adts)
    }
    audioIn.release()
    muxer.stop()
    muxer.release()
    return videoOk && audioOk
}

/** Copies all samples of one track; ADTS audio has its 7-byte header stripped.  */
internal fun MainDownSvc.copyTrack(
    item: DownItem, `in`: MediaExtractor, muxer: MediaMuxer, track: Int, buffer: ByteBuffer,
    info: MediaCodec.BufferInfo, adts: Boolean
): Boolean {
    var wrote = false
    while (true) {
        var size = `in`.readSampleData(buffer, 0)
        if (adts) {
            info.offset = 7
            size -= 7
        } else {
            info.offset = 0
        }
        info.size = size
        if (size < 0) {
            return wrote
        }
        info.presentationTimeUs = `in`.getSampleTime()
        info.flags = MediaCodec.BUFFER_FLAG_KEY_FRAME
        muxer.writeSampleData(track, buffer, info)
        if (!`in`.advance()) {
            return true
        }
        addProgress(item, info.size.toLong())
        wrote = true
    }
}

/**
 * Joins the downloaded part files ("...vf" for video, "...af" for audio) in the item's temp
 * folder into the first part, deleting the others. Returns the joined file, or null.
 */
internal fun MainDownSvc.segmentPath(item: DownItem?, audio: Boolean): String? {
    if (item == null) {
        return null
    }
    val files = item.segmentDir?.let { File(it).listFiles() }
    if (files == null || files.isEmpty()) {
        return null
    }
    val suffix = if (audio) "af" else "vf"
    val parts: ArrayList<ChildItem?> = ArrayList()
    for (file in files) {
        val name = file.name
        if (!name.isNullOrEmpty() && name.endsWith(suffix) && file.length() != 0L) {
            val part = ChildItem()
            part.path = file.path
            part.name = name
            parts.add(part)
        }
    }
    if (parts.isEmpty()) {
        return null
    }
    try {
        Collections.sort<ChildItem?>(parts, SortDown())
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvcMerge.segmentPath", e)
    }
    val first = (parts[0] as ChildItem).path ?: return null
    val firstSize = File(first).length()
    item.cancelRequested = true
    item.startTime = System.currentTimeMillis()
    item.lastTime = 0
    item.firstSize = firstSize
    item.readSize = item.totalSize
    item.totalSize = firstSize
    var out: OutputStream?
    try {
        out = StreamUtil.openOutput(appCtx, first, true)
    } catch (_: Exception) {
        out = null
    }
    if (out == null) {
        return null
    }
    for (index in 1..<parts.size) {
        val path = (parts[index] as ChildItem).path.orEmpty()
        val size = File(path).length()
        if (!appendFile(path, out)) {
            try {
                out.close()
            } catch (_: Exception) {
            }
            return null
        }
        item.totalSize += size
        if (item.readSize != 0L && item.readSize < item.totalSize) {
            item.readSize = item.totalSize
        }
        StreamUtil.deleteUri(appCtx, path)
        val now = System.currentTimeMillis()
        if (item.lastTime == 0L || now - item.lastTime > 800) {
            item.lastTime = now
            onItemProgress(item)
            notifyItemChanged(item)
        }
    }
    try {
        out.close()
    } catch (_: Exception) {
    }
    item.totalSize = File(first).length()
    if (item.readSize != 0L && item.readSize < item.totalSize) {
        item.readSize = item.totalSize
    }
    return first
}

internal fun MainDownSvc.appendFile(path: String?, out: OutputStream?): Boolean {
    if (path.isNullOrEmpty() || out == null) {
        return false
    }
    return try {
        val input = StreamUtil.openUriInput(appCtx, path) ?: return false
        input.use { it.copyTo(out, ch.opumlabs.opumbrowser.down.DownSavePath.BUFFER_SIZE) }
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * Opens the download's place for writing from its first byte. "wt": with a plain "w" the end of a longer file that was
 * there before (a broken one, downloaded again) can stay. Places that do not know "wt" get "w".
 */
private fun MainDownSvc.openToSave(dest: String): OutputStream? = try {
    contentResolver.openOutputStream(Uri.parse(dest), "wt")
} catch (e: Exception) {
    AppLog.skipped("MainDownSvc.openToSave", e)
    contentResolver.openOutputStream(Uri.parse(dest))
}

/**
 * Copies the finished temp file `src` to the destination content uri `dest`, then
 * deletes the temp file. With `track` the copy is shown as progress.
 */
internal fun MainDownSvc.copyFile(item: DownItem?, src: String?, dest: String?, track: Boolean): Boolean {
    if (appCtx == null || item == null || src.isNullOrEmpty() || dest.isNullOrEmpty()) {
        return false
    }
    var ok = false
    try {
        StreamUtil.openFileInput(src)?.use { input ->
            openToSave(dest)?.use { out ->
                val length = File(src).length()
                val buf = MainUri.bufferFor(length)
                if (track) {
                    item.cancelRequested = true
                    item.startTime = System.currentTimeMillis()
                    item.lastTime = 0
                    item.firstSize = 0
                    item.readSize = length
                    item.totalSize = 0
                }
                while (true) {
                    val count = input.read(buf, 0, buf.size)
                    if (count == -1) {
                        break
                    }
                    out.write(buf, 0, count)
                    item.checksums?.update(buf, count)
                    addProgress(item, count.toLong())
                }
                ok = true
            }
        }
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvc.copyFile", e)
    }
    if (ok) {
        File(src).delete()
    }
    return ok
}

/**
 * The joined segments of an HLS video: an MPEG-TS stream saved under an ".mp4" name is rewritten as a real MP4
 * first (DownHls.remuxTsToMp4; 2026-11-20). When that fails, or the name is not .mp4, the stream is saved as it is.
 */
internal fun MainDownSvc.saveStream(item: DownItem, joined: String): Boolean {
    val name = item.uriItem?.name ?: ""
    if (name.endsWith(".mp4", true) && DownHls.isMpegTs(joined)) {
        val out = FileNames.downFilePath(appCtx, item.path) + ".remux.mp4"
        item.cancelRequested = true
        item.startTime = System.currentTimeMillis()
        item.lastTime = 0
        item.firstSize = 0
        item.readSize = File(joined).length() * 2
        item.totalSize = 0
        if (DownHls.remuxTsToMp4(joined, out) { addProgress(item, it) }) {
            File(joined).delete()
            return copyFile(item, out, item.path, true)
        }
    }
    return copyFile(item, joined, item.path, true)
}

/**
 * Writes the finished parts ("...vf") of a plain download one after the other into [dest] and deletes each part
 * once it is copied (2026-11-20). Replaces "join the parts into the first one, then copy that": one full write
 * less and less temporary space. Fails when the total does not match the size the server announced.
 */
internal fun MainDownSvc.copyParts(item: DownItem?, dest: String?): Boolean {
    val ctx = appCtx
    if (ctx == null || item == null || dest.isNullOrEmpty()) {
        return false
    }
    val files = File(item.segmentDir ?: return false).listFiles()?.filter { it.name.endsWith("vf") && it.length() > 0 }
        ?.sortedBy { it.name } ?: return false
    if (files.isEmpty()) {
        return false
    }
    val total = files.sumOf { it.length() }
    // the expected size: the server's length, or after a restart the saved total (videoLength is not saved;
    // without this a split download stopped half way was "finished" with only its first part)
    val expected = if (item.videoLength > 0) item.videoLength else item.readSize
    if ((expected > 0 && total != expected) || (item.partCount > 1 && files.size != item.partCount)) {
        item.sizeMismatch = true
        return false
    }
    var ok = false
    try {
        openToSave(dest)?.use { out ->
            item.cancelRequested = true
            item.startTime = System.currentTimeMillis()
            item.lastTime = 0
            item.firstSize = 0
            item.readSize = total
            item.totalSize = 0
            val buf = ByteArray(ch.opumlabs.opumbrowser.down.DownSavePath.BUFFER_SIZE)
            for (file in files) {
                val input = StreamUtil.openFileInput(file.path) ?: throw java.io.IOException("cannot read " + file.name)
                input.use {
                    while (true) {
                        val count = it.read(buf, 0, buf.size)
                        if (count == -1) {
                            break
                        }
                        out.write(buf, 0, count)
                        item.checksums?.update(buf, count)
                        addProgress(item, count.toLong())
                    }
                }
                file.delete()
            }
            ok = true
        }
    } catch (e: Exception) {
        AppLog.skipped("MainDownSvc.copyParts", e)
    }
    return ok
}
