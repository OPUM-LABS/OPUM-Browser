package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.UrlSites
import android.app.Activity
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Intent
import android.view.View
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.treeDocUri
import ch.opumlabs.opumbrowser.main.MainUri.storageVolume
import ch.opumlabs.opumbrowser.main.MainUri.findChild
import ch.opumlabs.opumbrowser.main.MainUri.externalVolumes
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.AppIntents.pickTreeFolder
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.FileNames.archiveKindOf
import ch.opumlabs.opumbrowser.main.FileNames.fileExtOf
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.ScreenUtil.closeKeyboard
import ch.opumlabs.opumbrowser.main.FileNames.lowerExtOf
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import ch.opumlabs.opumbrowser.main.FileNames.safeTitleFileName
import ch.opumlabs.opumbrowser.main.FileNames.safeFileName
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.main.AppIntents.keepUriPermission
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.subtitle.Subtitle
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebSnsLoad.SnsLoadListener
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.PlayActionClick
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.IconClick
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.BuildNodesTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.SetProgressTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.LoadIconTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownloadTask
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownSizeChanged
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownSizeDialogDismiss
import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.DownPosterListener

/** Name field changed. */
internal fun DialogDownUrl.onNameChanged(res: String) {
    nameField.setText(res)
    if (nameTyped || MainUtil.sameObject(fileName, res)) return
    nameTyped = true
}

/** Done on the keyboard. */
internal fun DialogDownUrl.onNameDone() {
    if (!nodesBuilt || actionBusy) return
    actionBusy = true
    mainHandler?.post {
        checkFileName(fastAllowed || msgActive)
        actionBusy = false
    }
}

/** Folder row (old `LocationNodeClick`): clears the one-time dot, then the folder menu or the system picker. */
internal fun DialogDownUrl.locationNodeClick(): View.OnClickListener {
    return View.OnClickListener { view ->
        if (actionBusy) return@OnClickListener
        actionBusy = true
        mainHandler?.post {
            if (ReadSettings.notiPath.value) {
                ReadSettings.edit(appCtx) { set(ReadSettings.notiPath, false) }
                locationNode.setNoti(false)
            }
            val list = nameList
            if (list.isNullOrEmpty()) {
                pickTreeFolder(hostActivity, MainUri.storageVolume())
            } else if (hostActivity != null && nodesBuilt) {
                appCtx?.let { ctx ->
                    folderItems = list.map { MainUri.volumeLabel(ctx, it) }
                    folderMenu = true
                }
            }
            actionBusy = false
        }
    }
}

internal fun DialogDownUrl.updateSizeNow() {
    val listState = this.listState
    val pendingMessage = this.pendingMessage
    val iconRes = this.iconRes
    val hasDownloadedCopy = this.hasDownloadedCopy
    val canOpen = this.canOpen
    this.pendingMessage = null
    if (!nodesBuilt || appCtx == null) {
        return
    }
    val downType = this.downType
    val faces = this.faceItems
    if (downType == 1 || downType == 3 || downType == 5 || downType == 7 || downType == 9 || downType == 13 || listState != 0 || (!faces.isNullOrEmpty()) || loadState != 0) {
        if (!faces.isNullOrEmpty()) {
            coverTall = false
        }
        lineNode.visibility = View.GONE
        formNode.visibility = View.GONE
        loadCover.visibility = View.VISIBLE
        coverShown = true
    }
    moveAction.visibility = View.VISIBLE
    shareAction.visibility = View.VISIBLE
    if (canOpen) {
        playActive = true
        playNode.visibility = View.VISIBLE
    }
    val mediaState = if (!skipCheck) this.mediaState else 0
    if (!skipCheck && mediaState != 3 && this.downType != 13 && (mediaState != 1 || URLUtil.isNetworkUrl(downUrl))) {
        fastAllowed = true
    }
    if (listState != 0) {
        baseName = pendingMessage
    } else {
        setFileName(pendingMessage)
    }
    if (ReadSettings.notiPath.value) {
        locationNode.setNoti(true)
    }
    locationNode.setOnClickListener(locationNodeClick())
    val faceItems = this.faceItems
    if (this.downType != 13 && listState == 0 && (faceItems.isNullOrEmpty()) && loadState == 0) {
        updateSize()
    }
    sizeLabel.setOnClickListener(sizeLabelClick())
    settingsNode.visibility = View.VISIBLE
    settingsNode.setOnClickListener(settingsNodeClick())
    moveAction.setOnClickListener(moveActionClick())
    shareAction.setOnClickListener(openAppClick())
    playAction?.setOnClickListener(PlayActionClick())
    mainButton.setOnClickListener(mainButtonClick())
    msgText?.setOnClickListener(msgTextClick())
    updateLayout(isLandscapeLayout())
    val startState = this.startState
    if (startState == 1) {
        startSnsLoad(0, 0, downUrl)
    } else if (startState == 2) {
        startSnsLoad(0, 1, downUrl)
    }
    nameText.setText(pendingMessage)
    parseDone = hasDownloadedCopy
    iconIndex = iconRes
    built = true
    tick++
    IconClick().onClick(null)
}

internal fun DialogDownUrl.applyIconNow() {
    val iconIndex = this.iconIndex
    val downPosterListener: DownPosterListener? = if (openMode == 5) posterListener else null
    if (openMode == 5 && downPosterListener != null) {
        val posterUrl = downPosterListener.posterUrl(downUrl)
        if (!posterUrl.isNullOrEmpty()) {
            posterSrc = posterUrl
            iconTinted = true
        }
    }
    applyIcon(iconIndex)
}

internal fun DialogDownUrl.setWaitingStep(): SnsLoadListener {
    return object : SnsLoadListener {
        override fun onStart() {
            val loadCover = this@setWaitingStep.loadCover
            if (listState == 2 && statusActive && nodesBuilt && waitingText.visibility == View.VISIBLE && loadCover.visibility == View.VISIBLE) {
                waitingText.setText(AppR.string.insta_down)
            }
        }

        override fun onResult(pickIndex: Int, downListItems: ArrayList<DownListItem?>?) {
            if (snsLoad != null) {
                downItemList = downListItems
                this@setWaitingStep.pickIndex = pickIndex
                val handler = mainHandler ?: return
                handler.post { pickFirstNow() }
            }
        }

        override fun onError(errorType: Int) {
            val webSnsLoad = snsLoad ?: return
            this@setWaitingStep.errorType = errorType
            webSnsLoad.webSafe?.let { webSafe ->
                webSnsLoad.loading = false
                webSnsLoad.retryPosted = false
                webSnsLoad.retryCount = 0
                webSnsLoad.pageLoading = false
                webSafe.stopLoading()
            }
            this@setWaitingStep.loadCover.visibility = View.GONE
            setWaiting(false)
            this@setWaitingStep.statusText?.setText("Error code : 1")
            this@setWaitingStep.statusText?.visibility = View.VISIBLE
            formNode.visibility = View.VISIBLE
            val faceItems = this@setWaitingStep.faceItems
            if (faceItems.isNullOrEmpty()) {
                val msgText = this@setWaitingStep.msgText
                msgText?.visibility = View.GONE
                mainButton.setText(AppR.string.retry)
            } else {
                val msgText = this@setWaitingStep.msgText
                if (msgActive) {
                    fastButton.visibility = View.VISIBLE
                    this@setWaitingStep.msgText?.setText(AppR.string.retry)
                }
                mainButton.setText(AppR.string.list)
            }
            val reportButton = this@setWaitingStep.reportButton
            if (!this@setWaitingStep.reportReady) {
                this@setWaitingStep.reportReady = true
                val errorReport = reportButton
                if (AppState.darkUi) {
                    errorReport.setTextColor(MainConst.TEXT_LIGHT)
                } else {
                    errorReport.setTextColor(0xFF000000.toInt())
                }
                this@setWaitingStep.errorReport?.setOnClickListener(errorReportClick())
            }
            this@setWaitingStep.errorReport?.visibility = View.VISIBLE
        }
    }
}

internal fun DialogDownUrl.setFileNameTask(): Runnable {
    fun clearFileName() {
        setFileName(null)
    }
    return Runnable {
        if (appCtx != null) {
            val volume = MainUri.storageVolume()
            PrefSet.putDownUri(appCtx, volume)
            savedPath = MainUri.displayPath(appCtx, volume)
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { clearFileName() }
        }
    }
}

internal fun DialogDownUrl.sizeLabelClick(): View.OnClickListener {
    return View.OnClickListener { view ->
        val dialogDownSize: DialogDownSize? = if (hostActivity != null) this.sizeDialog else null
        if (hostActivity != null && dialogDownSize == null && linkDialog == null) {
            val sizeDialog = DialogDownSize(
                hostActivity,
                downUrl,
                referer,
                fileSize,
                DownSizeChanged()
            )
            this.sizeDialog = sizeDialog
            sizeDialog.setOnDismissListener(DownSizeDialogDismiss())
        }
    }
}

internal fun DialogDownUrl.onFolderResult(requestCode: Int, resultCode: Int, intent: Intent?): Boolean {
    if (requestCode != RequestCode.SAVE_LOCATION) {
        return false
    }
    if (resultCode == Activity.RESULT_OK && intent != null) {
        val data = intent.data
        if (data == null) {
            showToast(appCtx, AppR.string.invalid_path)
            return true
        }
        val treeUri = treeDocUri(data)
        if (treeUri.isNullOrEmpty()) {
            showToast(appCtx, AppR.string.invalid_path)
            return true
        }
        if (!treeUri.isNullOrEmpty() && treeUri != PrefPath.picked) {
            PrefPath.picked = treeUri
            runInBackground(setFileNameTask())
        }
        AppIntents.keepUriPermission(appCtx, data)
    }
    return true
}

internal fun DialogDownUrl.checkFileName(nameEdited: Boolean) {
    var nameEdited = nameEdited
    val isCoomer: Boolean
    if (nameEdited) {
        if (checkName) {
            isCoomer = false
        } else {
            val host = UrlUtil.hostOf(referer, true)
            isCoomer = host != null && host.endsWith("coomer.party")
        }
        if (isCoomer) {
            nameEdited = false
        }
    }
    val listState = this.listState
    if (listState != 0 && downItemList.isNullOrEmpty()) {
        val typedName = nameField.str()
        if (typedName.isNullOrEmpty()) {
            showToast(appCtx, AppR.string.input_url)
            return
        }
        if (!URLUtil.isNetworkUrl(typedName)) {
            showToast(appCtx, AppR.string.invalid_url)
            return
        }
        if (listState == 1) {
            startSnsLoad(0, 0, typedName)
            return
        } else if (listState == 2) {
            startSnsLoad(0, 1, typedName)
            return
        } else {
            startSnsLoad(0, 2, typedName)
            return
        }
    }
    if (appCtx == null || !nodesBuilt) {
        return
    }
    if (MainUri.storageVolume().isNullOrEmpty()) {
        showToast(appCtx, AppR.string.select_dir)
        return
    }
    val currentName = nameField.str()
    if (currentName.isNullOrEmpty()) {
        showToast(appCtx, AppR.string.input_name)
        return
    }
    if (currentName.toByteArray().size > 200) {
        showToast(appCtx, AppR.string.long_name)
        return
    }
    val safeName = FileNames.safeFileName(currentName)
    MainUri.storageVolume()
    closeKeyboard(appCtx, window?.decorView)
    pendingName = safeName
    targetUri = null
    this.nameEdited = nameEdited
    runInBackground(DownloadTask())
}

/**
 * Works out the download's type, mime type and default file name (runs off the UI thread), then
 * posts [BuildNodesTask] to build the dialog views.
 */
internal fun DialogDownUrl.applyInfo() {
    var name = headerName
    val disposition = dispositionHeader
    headerName = null
    dispositionHeader = null
    if (appCtx == null) {
        return
    }
    if (downUrl.isNullOrEmpty()) {
        downUrl = ""
    }
    if (contentType.isNullOrEmpty()) {
        contentType = if (apkType) "image/*" else FileNames.mimeForExt(fileExtOf(downUrl, false))
    }
    if (name.isNullOrEmpty()) {
        name = guessDownloadName(downUrl, disposition, contentType, true)
        if (!name.isNullOrEmpty() && name.endsWith(".m3u8")) {
            name = name.substring(0, name.length - 4) + "mp4"
        }
    }
    if ("application/pdf" == contentType && !name.isNullOrEmpty() && !name.endsWith(".pdf")) {
        val dot = name.lastIndexOf('.')
        if (dot == -1) {
            name = name + ".pdf"
        } else if (dot > 0) {
            name = name.substring(0, dot) + ".pdf"
        }
    }
    var icon = archiveKindOf(name)
    var type: Int
    if (icon == AppR.drawable.outline_image_black_24) {
        apkType = true
        contentType = "image/*"
        type = 4
    } else {
        type = mimeType
        if (icon == AppR.drawable.outline_draft_black_24) {
            icon = AppR.drawable.outline_public_black_24
        }
    }
    if (contentType.isNullOrEmpty()) {
        contentType = FileNames.mimeForExt(lowerExtOf(name))
    }
    if (!apkType && this.downType != 13) {
        if ("application/pdf" == contentType) {
            iconFixed = true
        }
    }
    mediaState = 0
    if (downUrl?.startsWith("blob:") == true) {
        apkType = false
        mediaState = 3
        this.downType = 14
    } else if (downUrl?.startsWith("mix:") == true) {
        apkType = false
        this.downType = 15
    } else if (apkType) {
        mediaState = if (UrlSites.isPhnGif(downUrl)) 2 else 1
    } else if (this.downType == 0) {
        this.downType = MainDownSvc.urlType(downUrl)
    }
    skipCheck = UrlSites.isGoogleUserContent(downUrl)
    // Whether the "open after download" style option applies to this file.
    var openable: Boolean
    if (this.downType != 0) {
        openable = this.downType != 13 && this.downType != 14
        val downType = this.downType
        if (type == 6 && !name.isNullOrEmpty() && name.endsWith(".aac")
            && (downType == 1 || downType == 2 || downType == 4 || downType == 6 || downType == 8 || downType == 10)
        ) {
            // Stream parsers deliver muxed video: save as mp4 instead of the audio track name.
            val dot = name.lastIndexOf('.')
            if (dot > 0 && dot < name.length) {
                name = name.substring(0, dot) + ".mp4"
                contentType = "video/*"
                icon = AppR.drawable.baseline_play_arrow_black_24
                type = 5
            }
        }
    } else if (type == 4 || type == 5 || type == 6) {
        openable = true
    } else if (iconFixed) {
        sizeLoaded = true
        openable = true
    } else {
        openable = false
        if (!name.isNullOrEmpty()) {
            for (index in 0..9) {
                if (name.endsWith(Subtitle.DOT_EXTENSIONS[index])) {
                    openable = true
                    break
                }
            }
        }
    }
    openMode = type
    if (!name.isNullOrEmpty()) {
        val dot = name.lastIndexOf('.')
        var max = 190
        var ext: String? = null
        if (dot != -1) {
            ext = name.substring(dot)
            max = 190 - ext.length
            name = name.substring(0, dot)
        }
        name = FileNames.safeTitleFileName(max, name, "Download")
        if (ext != null) {
            name = name + ext
        }
    }
    nameList = MainUri.externalVolumes(appCtx)
    PrefPath.picked = MainUri.findChild(appCtx, PrefPath.picked, nameList)
    savedPath = MainUri.displayPath(appCtx, MainUri.storageVolume())
    pendingMessage = name
    iconRes = icon
    hasDownloadedCopy = hasDownloaded
    canOpen = openable
    if (mainHandler != null) {
        mainHandler.post(BuildNodesTask())
    }
}

internal fun DialogDownUrl.applyIcon(iconColor: Int) {
    iconImage?.let { roundImage ->
        this.iconColor = iconColor
        roundImage.showIcon(MainConst.ICON_LIGHT, iconColor)
        if (!iconTinted) {
            if (skipCheck || iconFixed || mediaState == 3 || downType != 0) {
                return
            }
            if (!apkType && iconColor != AppR.drawable.outline_public_black_24) {
                return
            }
        }
        var referer: String? = null
        if (isSvgName(guessDownloadName(posterSrc, null, null, true))) {
            loadPreview()
            return
        }
        previewImage?.setVisibility(View.INVISIBLE)
    tick++
        if (URLUtil.isNetworkUrl(posterSrc)) {
            val refererNow = this.referer
            if (previewFailed) {
                val isApi = MainConst.isApi28
            } else {
                referer = refererNow
            }
            previewGlideUrl = UrlHeaders.glideUrlFor(appCtx, posterSrc, referer)
        } else {
            previewGlideUrl = null
        }
        runInBackground(LoadIconTask())
    }
}

internal fun DialogDownUrl.setProgress(progressValue: Int) {
    var progressValue = progressValue
    if (!nodesBuilt || !coverShown) {
        return
    }
    if (progressValue < 0) {
        progressValue = 0
    }
    this.progressValue = progressValue
    if (progressValue != 0) {
        loadCover.setCount(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt(), MainApp.dp48, progressValue.toString())
        loadCover.visibility = View.VISIBLE
        coverRoot?.postDelayed(SetProgressTask(), 1400L)
        return
    }
    val webSnsLoad = snsLoad
    val webSafe: MyWebSafe? = if (webSnsLoad != null) webSnsLoad.webSafe else null
    if (webSnsLoad != null && webSafe != null) {
        webSnsLoad.loading = false
        webSnsLoad.retryPosted = false
        webSnsLoad.retryCount = 0
        webSnsLoad.pageLoading = false
        webSafe.stopLoading()
    }
    showLoadError()
}

internal fun DialogDownUrl.setExtension(title: String?) {
    val fileName = this.fileName
    if (fileName.isNullOrEmpty()) {
        setFileName(title + ".mp4")
        return
    }
    val dotIndex = fileName.lastIndexOf('.')
    if (dotIndex <= 0 || dotIndex >= fileName.length) {
        return
    }
    setFileName(fileName.substring(0, dotIndex) + "_" + title + fileName.substring(dotIndex))
}

internal fun DialogDownUrl.setFileName(baseName: String?) {
    if (nodesBuilt) {
        if (!baseName.isNullOrEmpty()) {
            this.baseName = baseName
        }
        val safeName = FileNames.safeFileName(if (nameTyped) nameField.str() else this.baseName)
        if (MainUri.storageVolume().isNullOrEmpty()) {
            fileName = safeName
            nameField.setText(safeName)
            pathNode.setText(AppR.string.folder_not_selected)
            pathNode.setTextColor(MainConst.WARN_RED)
            existsText.visibility = View.GONE
            return
        }
        pathNode.setText(savedPath)
        pathNode.setTextColor(if (AppState.darkUi) MainConst.TEXT_LIGHT else 0xFF000000.toInt())
        if (safeName.isNullOrEmpty()) {
            fileName = safeName
            nameField.setText(safeName)
            existsText.visibility = View.GONE
            return
        }
        fileName = safeName
        nameField.setText(safeName)
        showIfExists(safeName)
    }
}

/** Shows the "file exists" note when the download folder already holds [name] (checked off the main thread). */
internal fun DialogDownUrl.showIfExists(name: String) {
    val context = appCtx ?: return
    val folder = PrefPath.downFolder(context) ?: MainUri.storageVolume()
    existsText.visibility = View.GONE
    runInBackground {
        val exists = MainUri.nameExists(context, folder, name)
        mainHandler?.post {
            if (!dismissed && fileName == name) {
                existsText.visibility = if (exists) View.VISIBLE else View.GONE
            }
        }
    }
}

internal fun DialogDownUrl.updateLine() {
    if (!nodesBuilt) return
    val line = lineFrame
    if (smallLayout || lineHidden) {
        line.visibility = View.GONE
    } else {
        line.visibility = View.VISIBLE
    }
}

/** Loading cover text: "waiting" while loading, "no video" (taller) after. */
internal fun DialogDownUrl.setWaiting(waiting: Boolean) {
    if (coverShown) {
        statusActive = true
        if (waiting) {
            statusText?.setText(AppR.string.waiting)
        } else {
            statusText?.setText(AppR.string.no_down_video)
        }
        errorReport?.visibility = View.GONE
    }
}

/** Size line under the name: the known size, or the size button when there is none. */
internal fun DialogDownUrl.updateSize() {
    if (!nodesBuilt) return
    val size = sizeText
    val fileSize = this.fileSize
    if (fileSize > 0) {
        size.setText(TextFormat.sizeLabel(fileSize))
        size.visibility = View.VISIBLE
        sizeLabel.visibility = View.GONE
    } else {
        // looked up by itself; the button (ask again) only when the server did not say
        val found = sizes.text(downUrl)
        size.setText(found)
        size.visibility = if (found != null) View.VISIBLE else View.GONE
        sizeLabel.visibility = if (found != null || sizes.lookUp(downUrl)) View.GONE else View.VISIBLE
    }
}
