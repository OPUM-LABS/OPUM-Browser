package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.R as AppR
import android.view.View
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.down.DownParseList
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownAdapter.MainDownListener
import ch.opumlabs.opumbrowser.main.UrlExtract.urlFromText
import ch.opumlabs.opumbrowser.main.UrlExtract.firstUrlIn
import ch.opumlabs.opumbrowser.main.MainUtil.faceUrl
import ch.opumlabs.opumbrowser.web.WebViewActivity.FaceItem
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.ShowLoadErrorTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.CheckFileNameClick

internal fun DialogDownUrl.pickFirstNow() {
    pickFirst()
}

internal fun DialogDownUrl.loadDownloadsTask() {
    val downloaded: MutableList<String?>?
    val hasFailed: Boolean
    val downFail: MutableList<String?>?
    urlListener?.let { downUrlListener ->
        val page = downUrlListener.currentWeb()
        var index = 0
        if (page != null) {
            downloaded = page.media.downloaded
            alreadyDownloaded = !(downloaded == null || downloaded.isEmpty())
            downFail = page.media.downFail
            hasFailed = !(downFail == null || downFail.isEmpty())
        } else {
            downloaded = null
            alreadyDownloaded = false
            hasFailed = false
            downFail = null
        }
        if (alreadyDownloaded || hasFailed) {
            val downItemList = this.downItemList
            val size = downItemList?.size ?: 0
            while (index < size) {
                val entry = downItemList?.get(index)
                index++
                val downListItem = entry
                if (downListItem != null) {
                    val url = downListItem.url
                    if (hasFailed && downFail?.contains(url) == true) {
                        downListItem.checkState = 2
                    } else if (alreadyDownloaded && downloaded?.contains(url) == true) {
                        downListItem.checkState = 1
                    }
                }
            }
        }
        val handler = mainHandler
        if (handler == null) {
            return
        }
        handler.post { showDownloads() }
    }
}

internal fun DialogDownUrl.showDownloads() {
    val mainActivity = hostActivity ?: return
    downListener = downItemListener()
    downItems = downItemList?.filterIsInstance<DownListItem>() ?: emptyList()
    val handler = mainHandler ?: return
    handler.post { refreshList() }
}

internal fun DialogDownUrl.downItemListener(): MainDownListener {
    fun downItem() {
        val progressMax = this.progressMax
        downItemIn = null
        m3u8In = null
        faceIn = null
        var downUrl = this.downUrl
        downItemAt(progressMax)?.let { downListItem ->
            downUrl = downListItem.url
            downItemIn = downListItem
        }
        val typedName = nameField.str()
        urlListener?.preview(downUrl, typedName, contentType, false)
        actionBusy = false
    }
    return object : MainDownListener {
        override fun onDownload(position: Int) {
            val downListItem = downItemAt(position)
            if (downListItem == null) {
                updateList(false)
                return
            }
            val url = downListItem.url
            m3u8Url = url
            this@downItemListener.downUrl = url
            posterUrl = downListItem.audioUrl
            fileSize = downListItem.fileSize
            setExtension(downListItem.title)
            openExternal()
        }

        override fun onPlay(position: Int) {
            if (urlListener == null || actionBusy) {
                return
            }
            actionBusy = true
            this@downItemListener.progressMax = position
            val handler = mainHandler ?: return
            handler.post { downItem() }
        }

        override fun onInfo(position: Int) {
            var downUrl = this@downItemListener.downUrl
            val downListItem = downItemAt(position)
            if (downListItem != null) {
                downUrl = downListItem.url
            }
            pickedM3u8 = null
            pickedFace = null
            pickedItem = downListItem
            openLinkDialog(downUrl)
        }
    }
}

internal fun DialogDownUrl.refreshList() {
    updateList(true)
}

internal fun DialogDownUrl.pickItemTask() {
    if ((nodesBuilt && !dismissed)) {
        val downItemList = this.downItemList
        if (downItemList != null && downItemList.size >= 2) {
            downListener = m3u8ItemListener()
            downItems = downItemList.filterIsInstance<DownListItem>()
            mainHandler?.let { handler ->
                handler.post { reloadList() }
                return
            }
            return
        }
        val downType = this.downType
        if ((downType != 3 && downType != 5 && downType != 7 && downType != 9) || !this.downItemList.isNullOrEmpty()) {
            pickItem(0)
            return
        }
        val loadCover = this.loadCover
        if (!nodesBuilt) {
            return
        }
        loadCover.visibility = View.GONE
        setWaiting(false)
        val embedLoaded = this.embedLoaded
        val statusText = this.statusText
        if (embedLoaded) {
            statusText?.setText(AppR.string.video_down_guide_3)
        } else {
            statusText?.setText(AppR.string.no_down_video)
        }
        this.statusText?.visibility = View.VISIBLE
        formNode.visibility = View.GONE
    }
}

internal fun DialogDownUrl.m3u8ItemListener(): MainDownListener {
    fun m3u8Item() {
        val progressNow = this.progressNow
        downItemIn = null
        m3u8In = null
        faceIn = null
        val m3u8Url = m3u8UrlAt(progressNow)
        val typedName = nameField.str()
        urlListener?.preview(m3u8Url, typedName, contentType, false)
        actionBusy = false
    }
    return object : MainDownListener {
        override fun onDownload(position: Int) {
            pickItem(position)
        }

        override fun onPlay(position: Int) {
            if (urlListener == null || actionBusy) {
                return
            }
            actionBusy = true
            this@m3u8ItemListener.progressNow = position
            val handler = mainHandler ?: return
            handler.post { m3u8Item() }
        }

        override fun onInfo(position: Int) {
            val m3u8Url = m3u8UrlAt(position)
            pickedItem = null
            pickedM3u8 = m3u8In
            pickedFace = faceIn
            m3u8In = null
            faceIn = null
            openLinkDialog(m3u8Url)
        }
    }
}

internal fun DialogDownUrl.reloadList() {
    updateList(true)
}

internal fun DialogDownUrl.pickFirstItemTask() {
    pickFirst()
}

internal fun DialogDownUrl.downItemAt(index: Int): DownListItem? {
    val items = downItemList
    return items?.getOrNull(index)
}

internal fun DialogDownUrl.faceAt(index: Int): FaceItem? {
    val faces = faceItems
    return faces?.getOrNull(index)
}

internal fun DialogDownUrl.m3u8UrlAt(index: Int): String? {
    val downUrl = this.downUrl
    val downType = this.downType
    if (downType == 1 || downType == 3 || downType == 5 || downType == 7 || downType == 9) {
        val items = m3u8Items
        (items?.getOrNull(index))?.let { m3u8Item ->
            val url = if (this.downType == 3) m3u8Item.src else firstUrlIn(this.downUrl)
            m3u8In = m3u8Item
            return url
        }
    } else {
        faceAt(index)?.let { faceItem ->
            val url = faceItem.url
            faceIn = faceItem
            return url
        }
    }
    return downUrl
}

internal fun DialogDownUrl.showItems(index: Int, snsType: Int, url: String?) {
    if (!coverShown || (!nodesBuilt || dismissed)) {
        return
    }
    bodyNode.visibility = View.VISIBLE
    listNode.visibility = View.GONE
    val sb = StringBuilder()
    val referer = faceUrl
    startSnsLoad(index, snsType, sb.append(referer).append(url).toString())
}

internal fun DialogDownUrl.updateList(refresh: Boolean) {
    if (!coverShown) return
    val recyclerView = listNode
    if (refresh) {
        val listState = this.listState
        if (listState == 1 || listState == 2) {
            recyclerView.color = if (AppState.darkUi) 0xFF000000.toInt() else MainConst.ICON_LIGHT
        }
        lineHidden = true
        updateLine()
        bodyToggle.visibility = View.GONE
        lineNode.visibility = View.GONE
        formNode.visibility = View.GONE
        listNode.visibility = View.VISIBLE
    } else {
        if (appCode != 0) {
            if (urlListener != null) {
                urlListener?.openInApp(appCode, firstUrlIn(downUrl))
                return
            }
            return
        }
        lineHidden = false
        updateLine()
        bodyToggle.visibility = View.VISIBLE
        lineNode.visibility = View.VISIBLE
        formNode.visibility = View.VISIBLE
        listNode.visibility = View.GONE
        msgText?.let { lineText ->
            lineText.visibility = View.VISIBLE
            msgText?.setText(AppR.string.fast_down)
        }
        mainButton.setText(AppR.string.download)
        updateSize()
        if (downType == 13) {
            if (!pendingTitle.isNullOrEmpty()) {
                nameField.setText(pendingTitle)
            }
            if (!refUrl.isNullOrEmpty()) {
                checkName = true
                msgActive = true
                if (AppState.darkUi) {
                    msgText?.setTextColor(MainConst.TEXT_LIGHT)
                } else {
                    msgText?.setTextColor(0xFF1E66C8.toInt())
                }
                msgText?.visibility = View.VISIBLE
                msgText?.setText(AppR.string.download)
                mainButton.setText(AppR.string.link)
                msgText?.setOnClickListener(CheckFileNameClick())
            }
        }
    }
    loadCover.visibility = View.GONE
    statusText?.visibility = View.GONE
    errorReport?.visibility = View.GONE
}

internal fun DialogDownUrl.parseM3u8List() {
    val downParseList = DownParseList()
    parseList = downParseList
    try {
        m3u8Items = downParseList.parseUrl(appCtx, downUrl, referer)
        if (downParseList.cancelled) {
            downUrl = urlFromText(downUrl)
        }
        if (downParseList.masterFound) {
            val isApi = MainConst.isApi28
            referer = null
        }
        downParseList.parsing = false
    } catch (e: Exception) {
        AppLog.skipped("DialogDownUrl.parseM3u8List", e)
    }
    parseList = null
}

internal fun DialogDownUrl.pickFirst() {
    val pickIndex = this.pickIndex
    if ((nodesBuilt && !dismissed)) {
        val downListItem = downItemAt(0)
        if (downListItem == null) {
            showLoadError()
            return
        }
        val faceItem = faceAt(pickIndex)
        faceItem?.url = downListItem.url
        cancelSnsLoad()
        downItemOut = downListItem
        faceOut = faceItem
        val handler = mainHandler ?: return
        handler.post(ShowLoadErrorTask())
    }
}
