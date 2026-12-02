package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.quick.insertItem
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.loadItems
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.dialog.DialogCreateAlbum
import ch.opumlabs.opumbrowser.dialog.DialogSaveSource
import ch.opumlabs.opumbrowser.dialog.onFolderResult
import ch.opumlabs.opumbrowser.main.AppIntents.keepUriPermission
import ch.opumlabs.opumbrowser.main.ColorUtil.isDarkMode
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.FileNames.newCacheFilePath
import ch.opumlabs.opumbrowser.main.MainUri.isContentUri
import ch.opumlabs.opumbrowser.main.MainUri.treeDocUri
import ch.opumlabs.opumbrowser.main.MainUtil.hasZtwoFlag
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.main.StreamUtil.newMediaUri
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.UrlUtil.pathOfUrl
import ch.opumlabs.opumbrowser.main.UrlExtract.searchUrlFor
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.saveQuickBack
import ch.opumlabs.opumbrowser.quick.QuickView
import ch.opumlabs.opumbrowser.ui.settings.SettingsResult
import ch.opumlabs.opumbrowser.view.MyWebCoord
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.io.File
import java.util.ArrayList

/* Results the browser gets back: other screens it opened (activity results), runtime permission answers and pages asking for camera, microphone or other permissions. */

fun WebViewActivity.handlePermissionRequest(permissionRequest: PermissionRequest?, origin: String?, callback: GeolocationPermissions.Callback?): kotlin.Boolean {
    if (currentPage != null && dialogsState.permissionDialog == null && !isShowingStartPage()) {
        closePermissionDialog()
        clearPermissionRequest()
        permissionState.requestsCamera = false
        permissionState.requestsMic = false
        permissionState.requestsProtectedMedia = false
        permissionState.requestsLocation = false
        permissionState.grantCamera = false
        permissionState.grantMic = false
        permissionState.grantLocation = false
        permissionState.offerCamera = false
        permissionState.offerMic = false
        permissionState.offerMidi = false
        permissionState.offerLocation = false
        permissionState.permissionAllow = 0
        pageState.permissionBlock = 0
        pageState.permissionOnce = false
        if (permissionRequest != null) {
            val resources = permissionRequest.resources
            if (resources != null && resources.isNotEmpty()) {
                for (resource in resources) {
                    if ("android.webkit.resource.VIDEO_CAPTURE" == resource) {
                        permissionState.requestsCamera = true
                    } else if ("android.webkit.resource.AUDIO_CAPTURE" == resource) {
                        permissionState.requestsMic = true
                    } else if ("android.webkit.resource.PROTECTED_MEDIA_ID" == resource) {
                        permissionState.requestsProtectedMedia = true
                    }
                }
            }
        } else if (callback != null && !origin.isNullOrEmpty()) {
            permissionState.requestsLocation = true
        }
        if (permissionState.requestsCamera || permissionState.requestsMic || permissionState.requestsProtectedMedia || permissionState.requestsLocation) {
            runInBackground(HandlePermissionRequestTask(this, permissionRequest, callback, origin))
            return true
        }
    }
    return false
}

fun WebViewActivity.handleActivityResult(requestCode: Int, resultCode: Int, intent: Intent?) {
    if (requestCode == RequestCode.UNLOCK_SPACE) {
        WorkspaceSwitch.onUnlockResult(this, resultCode)
        return
    }
    val uri: Uri?
    val uriArr: Array<Uri>?
    val dialogQuickEdit = dialogsState.quickEditDialog
    var pickedUris: Array<Uri>? = null
    if (dialogQuickEdit != null) {
        if (requestCode == RequestCode.CAMERA_OR_FILE) {
            var cameraUri = dialogQuickEdit.cameraUri
            dialogQuickEdit.cameraUri = null
            if (resultCode == Activity.RESULT_OK) {
                val data = if (intent != null) intent.data else null
                if (data != null) {
                    cameraUri = data
                }
                keepUriPermission(dialogQuickEdit.appContext, cameraUri)
                if (dialogQuickEdit.hostActivity != null) {
                    val context = dialogQuickEdit.appContext
                    if (cameraUri == null) {
                        showToast(context, AppR.string.invalid_path)
                    }
                    val cachePath = newCacheFilePath(context)
                    dialogQuickEdit.picturePath = cachePath
                    if (cachePath.isNullOrEmpty()) {
                        showToast(dialogQuickEdit.appContext, AppR.string.invalid_path)
                        return
                    }
                    val cropIntent =
                        Intent(dialogQuickEdit.appContext, ch.opumlabs.opumbrowser.ui.viewer.ImageCropActivity::class.java)
                    cropIntent.data = cameraUri
                    cropIntent.putExtra("EXTRA_DST", dialogQuickEdit.picturePath)
                    cropIntent.putExtra("EXTRA_ICON", true)
                    dialogQuickEdit.hostActivity?.launchExternalForResult(cropIntent, RequestCode.IMAGE_FILE)
                    return
                }
                return
            }
            return
        }
        if (requestCode == RequestCode.IMAGE_FILE) {
            val picturePath = dialogQuickEdit.picturePath
            dialogQuickEdit.picturePath = null
            if (resultCode == Activity.RESULT_OK) {
                if (picturePath.isNullOrEmpty() || !File(picturePath).exists()) {
                    showToast(dialogQuickEdit.appContext, AppR.string.invalid_path)
                    return
                } else {
                    dialogQuickEdit.iconChanged = true
                    dialogQuickEdit.loadIcon(picturePath, dialogQuickEdit.nameText(), null, 0, 0)
                    return
                }
            }
            return
        }
    }
    val dialogWebBookList = dialogsState.bookmarksDialog
    if (dialogWebBookList == null || !dialogWebBookList.onPickResult(requestCode, resultCode, intent)) {
        val dialogEditShort = dialogsState.editShortDialog
        if (dialogEditShort == null || !dialogEditShort.onPickResult(requestCode, resultCode, intent)) {
            val dialogDownUrl = dialogsState.downUrlDialog
            if (dialogDownUrl == null || !dialogDownUrl.onFolderResult(requestCode, resultCode, intent)) {
                val dialogCapture = dialogsState.captureDialog
                if (dialogCapture == null || !dialogCapture.onEditResult(requestCode, resultCode, intent)) {
                    val dialogDownPage = dialogsState.downPageDialog
                    if (dialogDownPage != null && requestCode == RequestCode.SAVE_LOCATION) {
                        if (resultCode != Activity.RESULT_OK || intent == null) {
                            return
                        }
                        val treeData = intent.data
                        if (treeData == null) {
                            showToast(dialogDownPage.appContext, AppR.string.invalid_path)
                            return
                        }
                        val treeUri = treeDocUri(treeData)
                        if (treeUri.isNullOrEmpty()) {
                            showToast(dialogDownPage.appContext, AppR.string.invalid_path)
                            return
                        } else {
                            dialogDownPage.setFolderPath(treeUri)
                            keepUriPermission(dialogDownPage.appContext, treeData)
                            return
                        }
                    }
                    run {
                        run {
                            dialogsState.gridDialog?.let { webGridDialog ->
                                val dialogDownList = webGridDialog.downListDialog
                                if (dialogDownList != null && dialogDownList.onFolderResult(requestCode, resultCode, intent)) {
                                    return
                                }
                                val dialogDownZip = webGridDialog.downZipDialog
                                if (dialogDownZip != null && dialogDownZip.onActivityResultCode(requestCode, resultCode, intent)) {
                                    return
                                }
                                val dialogCreateAlbum = webGridDialog.albumDialog
                                if (dialogCreateAlbum != null && dialogCreateAlbum.onActivityResultCode(
                                        requestCode,
                                        resultCode,
                                        intent
                                    )
                                ) {
                                    return
                                }
                            }
                            dialogsState.siteDialog?.let { siteDlg ->
                                val siteDown = siteDlg.downListDialog
                                if (siteDown != null && siteDown.onFolderResult(requestCode, resultCode, intent)) {
                                    return
                                }
                                val siteZip = siteDlg.downZipDialog
                                if (siteZip != null && siteZip.onActivityResultCode(requestCode, resultCode, intent)) {
                                    return
                                }
                                val siteAlbum = siteDlg.albumDialog
                                if (siteAlbum != null && siteAlbum.onActivityResultCode(requestCode, resultCode, intent)) {
                                    return
                                }
                            }
                            val dialogSetUseTts = dialogsState.setUseTtsDialog
                            if (dialogSetUseTts != null && requestCode == RequestCode.DIALOG_SETTINGS && SettingsResult.of(intent) == SettingsResult.READ_ALOUD
                            ) {
                                if (resultCode != Activity.RESULT_OK) {
                                    return
                                }
                                dialogSetUseTts.refreshMode()
                                return
                            }
                            val dialogAllowPopup = dialogsState.allowPopupDialog
                            if (dialogAllowPopup != null && requestCode == RequestCode.DIALOG_SETTINGS && SettingsResult.of(intent) == SettingsResult.WEB_FILTER
                            ) {
                                if (resultCode == Activity.RESULT_OK) {
                                    dialogAllowPopup.listChanged = true
                                    if (dialogAllowPopup.settingsKept) {
                                        return
                                    }
                                    dialogAllowPopup.settingsKept =
                                        intent?.getBooleanExtra("EXTRA_FILTER", true) ?: true
                                    return
                                }
                                return
                            }
                            dialogsState.blockLinkDialog?.let { dialogBlockLink ->
                                if (requestCode == RequestCode.DIALOG_SETTINGS) {
                                    if (intent != null) {
                                        if (intent.getIntExtra(Extras.KIND, 0) == SettingsResult.WEB_FILTER) {
                                            if (resultCode == Activity.RESULT_OK) {
                                                dialogBlockLink.listChanged = true
                                                if (dialogBlockLink.settingsKept) {
                                                    return
                                                }
                                                dialogBlockLink.settingsKept =
                                                    intent.getBooleanExtra("EXTRA_FILTER", true)
                                                return
                                            }
                                            return
                                        }
                                    }
                                } else if (requestCode == RequestCode.UNLOCK_SECRET) {
                                    if (resultCode != Activity.RESULT_OK) {
                                        return
                                    }
                                    dialogBlockLink.refresh()
                                    return
                                }
                            }
                            val dialogBlockImage = dialogsState.blockImageDialog
                            if (dialogBlockImage != null && requestCode == RequestCode.DIALOG_SETTINGS && SettingsResult.of(intent) == SettingsResult.WEB_FILTER
                            ) {
                                if (resultCode == Activity.RESULT_OK) {
                                    dialogBlockImage.listChanged = true
                                    if (dialogBlockImage.settingsKept) {
                                        return
                                    }
                                    dialogBlockImage.settingsKept =
                                        intent?.getBooleanExtra("EXTRA_FILTER", true) ?: true
                                    return
                                }
                                return
                            }
                            val dialogSetAdblock = dialogsState.setAdblockDialog
                            if (dialogSetAdblock != null && requestCode == RequestCode.DIALOG_SETTINGS && SettingsResult.of(intent) == SettingsResult.WEB_FILTER
                            ) {
                                if (resultCode == Activity.RESULT_OK) {
                                    dialogSetAdblock.listChanged = true
                                    if (dialogSetAdblock.settingsKept) {
                                        return
                                    }
                                    dialogSetAdblock.settingsKept =
                                        intent?.getBooleanExtra("EXTRA_FILTER", true) ?: true
                                    return
                                }
                                return
                            }
                            val dialogViewRead = dialogsState.viewReadDialog
                            val saveSource: DialogSaveSource? = dialogViewRead?.saveSourceDialog
                            if (dialogViewRead == null || saveSource == null || !saveSource.onPickResult(requestCode, resultCode, intent)) {
                                val dialogViewSrc = dialogsState.viewSrcDialog
                                val dialogSaveSource: DialogSaveSource? = dialogViewSrc?.saveDialog
                                if (dialogViewSrc == null || dialogSaveSource == null || !dialogSaveSource.onPickResult(requestCode, resultCode, intent)) {
                                    val dialogSetPrivacy = dialogsState.setPrivacyDialog
                                    if (dialogSetPrivacy != null && requestCode == RequestCode.DIALOG_SETTINGS && SettingsResult.of(intent) == SettingsResult.CLEAR_DATA
                                    ) {
                                        if (resultCode == Activity.RESULT_OK) {
                                            if (intent?.getBooleanExtra("EXTRA_STATUS", false) == true) {
                                                dialogSetPrivacy.settingsOpened = true
                                            }
                                            dialogSetPrivacy.loadMask()
                                            return
                                        }
                                        return
                                    }
                                    val webVideoFrame = videoFrame
                                    if (webVideoFrame == null || !webVideoFrame.onPermissionResult(requestCode, resultCode)) {
                                        if (requestCode == RequestCode.QUICK_ADD) {
                                            if (resultCode != Activity.RESULT_OK || intent == null) {
                                                return
                                            }
                                            val stringExtra =
                                                intent.getStringExtra("EXTRA_PATH")
                                            if (stringExtra.isNullOrEmpty()) {
                                                showToast(this, AppR.string.invalid_url)
                                                return
                                            }
                                            var name =
                                                intent.getStringExtra("EXTRA_NAME")
                                            if (name.isNullOrEmpty()) {
                                                name = UrlUtil.pathOfUrl(stringExtra, false)
                                            }
                                            val intExtra = intent.getIntExtra("EXTRA_ICON", 0)
                                            val itemIndex = intent.getIntExtra("EXTRA_INDEX", 0)
                                            showToast(this, AppR.string.added)
                                            val currentPage = this.currentPage
                                            val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                                            if (currentPage != null && quickView != null) {
                                                quickView.addItem(
                                                    stringExtra,
                                                    intExtra,
                                                    itemIndex,
                                                    name
                                                )
                                            }
                                            val quickSearch = this.quickState.quickSearch
                                            if (quickSearch == null) return
                                            val quickAdapter = quickSearch.gridAdapter ?: return
                                            quickAdapter.insertItem(
                                                stringExtra,
                                                intExtra,
                                                itemIndex,
                                                name
                                            )
                                            return
                                        }
                                        if (requestCode == RequestCode.MAIN_SETTINGS) {
                                            if (resultCode != Activity.RESULT_OK || intent == null || this.currentPage == null) {
                                                return
                                            }
                                            if (intent.getBooleanExtra(
                                                    "EXTRA_PRELOAD",
                                                    false
                                                )
                                            ) {
                                                runInBackground(
                                                    webCleanRun(
                                                        this,
                                                        !intent.getBooleanExtra(
                                                            "EXTRA_FILTER",
                                                            true
                                                        )
                                                    )
                                                )
                                            }
                                            if (intent.getBooleanExtra("EXTRA_STATUS", false)) {
                                                rebuildTabs(false)
                                                return
                                            }
                                            return
                                        }
                                        if (requestCode == RequestCode.UNLOCK) {
                                            val pendingLinkUrl = dialogsState.pendingLinkUrl
                                            dialogsState.pendingLinkUrl = null
                                            if (resultCode != Activity.RESULT_OK || pendingLinkUrl.isNullOrEmpty()) {
                                                return
                                            }
                                            showBlockLinkDialog(pendingLinkUrl)
                                            return
                                        }
                                        if (requestCode == RequestCode.UNLOCK_SECRET) {
                                            if (resultCode == Activity.RESULT_OK) {
                                                switchSecretMode(true)
                                                return
                                            }
                                            return
                                        }
                                        if (requestCode == RequestCode.VOICE_SEARCH) {
                                            if (resultCode != Activity.RESULT_OK || intent == null) {
                                                return
                                            }
                                            val stringArrayListExtra =
                                                intent.getStringArrayListExtra("android.speech.extra.RESULTS")
                                            if (!stringArrayListExtra.isNullOrEmpty()) {
                                                val spoken = stringArrayListExtra[0]
                                                if (!spoken.isNullOrEmpty()) {
                                                    val searchUrl = UrlExtract.searchUrlFor(spoken)
                                                    if (hasZtwoFlag(4)) {
                                                        addTabPlain(null, searchUrl, true, null)
                                                        return
                                                    } else {
                                                        openInCurrentPage(searchUrl, null)
                                                        return
                                                    }
                                                }
                                            }
                                            showToast(this, AppR.string.fail)
                                            return
                                        }
                                        if (requestCode == RequestCode.CLEAN_SETTINGS) {
                                            if (resultCode != Activity.RESULT_OK || intent == null || this.currentPage == null) {
                                                return
                                            }
                                            runInBackground(
                                                webCleanRun(
                                                    this,
                                                    !intent.getBooleanExtra(
                                                        "EXTRA_FILTER",
                                                        true
                                                    )
                                                )
                                            )
                                            return
                                        }
                                        if (requestCode == RequestCode.QUICK_SETTINGS) {
                                            if (resultCode != Activity.RESULT_OK || intent == null) {
                                                return
                                            }
                                            val page: WebNestView? = if (intent.getBooleanExtra(
                                                    "change",
                                                    false
                                                )) this.currentPage else null
                                            val quickPanel: QuickView? = if (intent.getBooleanExtra(
                                                    "change",
                                                    false
                                                ) && page != null) page.quickPanel else null
                                            if (intent.getBooleanExtra(
                                                    "change",
                                                    false
                                                ) && page != null && quickPanel != null) {
                                                quickPanel.applyLayout()
                                            }
                                            if (intent.getBooleanExtra("reload", false)) {
                                                val currentPage = this.currentPage
                                                val quickView: QuickView? = if (currentPage != null) currentPage.quickPanel else null
                                                if (currentPage != null && quickView != null) {
                                                    quickView.notifyShown(true)
                                                }
                                                this.quickState.quickSearch?.let { quickSearch ->
                                                    quickSearch.loadItems()
                                                    return
                                                }
                                                return
                                            }
                                            return
                                        }
                                        if (requestCode == RequestCode.UNLOCK_SITE) {
                                            if (resultCode == Activity.RESULT_OK) {
                                                securityState.siteLockCheckPending = true
                                                runInBackground(Runnable { checkSiteLockLater(this) })
                                                return
                                            }
                                            return
                                        }
                                        if (requestCode == RequestCode.UNLOCK_LAUNCH) {
                                            if (resultCode == Activity.RESULT_OK) {
                                                launchUrl = null
                                                return
                                            }
                                            return
                                        }
                                        run sw12@{
when (requestCode) {
                                            RequestCode.DOWNLOAD_LIST -> if (resultCode == Activity.RESULT_OK && intent != null && this.currentPage != null) {
                                                val path =
                                                    intent.getStringExtra("EXTRA_PATH")
                                                if (path.isNullOrEmpty()) {
                                                    showToast(this, AppR.string.invalid_url)
                                                } else {
                                                    val stringExtra =
                                                        intent.getStringExtra("EXTRA_URL")
                                                    if (!stringExtra.isNullOrEmpty() && stringExtra.startsWith(
                                                            "file://"
                                                        )) {
                                                        openInCurrentPage(stringExtra, null)
                                                        this.currentPage?.setFileUrl(null, stringExtra)
                                                    } else if (isContentUri(path)) {
                                                        runInBackground(
                                                            OpenSavedPage(
                                                                this,
                                                                path,
                                                                stringExtra
                                                            )
                                                        )
                                                    } else {
                                                        val fileSourceUrl = "file://" + path
                                                        openInCurrentPage(fileSourceUrl, null)
                                                        this.currentPage?.setFileUrl(stringExtra, fileSourceUrl)
                                                    }
                                                }
                                                return@sw12
                                            }

                                            RequestCode.CAMERA_OR_FILE, RequestCode.PICK_IMAGES, RequestCode.PICK_FILES -> if (resultCode != Activity.RESULT_OK) {
                                                val valueCallback =
                                                    if (requestCode == RequestCode.PICK_IMAGES) pageState.fileChooserCallback2 else if (requestCode == RequestCode.PICK_FILES) pageState.fileChooserCallback3 else pageState.fileChooserCallback
                                                if (valueCallback != null) {
                                                    valueCallback.onReceiveValue(null)
                                                    pageState.fileChooserCallback = null
                                                    pageState.fileChooserCallback2 = null
                                                    pageState.fileChooserCallback3 = null
                                                    this.pageState.cameraUri = null
                                                }
                                                return@sw12
                                            } else {
                                                if (intent == null) {
                                                    uri = this.pageState.cameraUri
                                                    if (uri != null) {
                                                        pickedUris = arrayOf(uri)
                                                    }
                                                } else {
                                                    val clipData = intent.clipData
                                                    val itemCount = if (clipData == null) 0 else clipData.itemCount
                                                    if (clipData == null || itemCount == 0) {
                                                        uriArr = null
                                                    } else {
                                                        var pickedList: ArrayList<Uri>? = null
                                                        run {
                                                            var index = 0
                                                            while (index < itemCount) {
                                                                val itemAt =
                                                                    clipData.getItemAt(index)
                                                                val clipUri: Uri? = if (itemAt != null) itemAt.uri else null
                                                                if (itemAt != null && clipUri != null) {
                                                                    if (pickedList == null) {
                                                                        pickedList = ArrayList()
                                                                    }
                                                                    pickedList.add(clipUri)
                                                                }
                                                                index++
                                                            }
                                                        }
                                                        if (pickedList.isNullOrEmpty()) {
                                                            uriArr = null
                                                        } else {
                                                            uriArr = pickedList.toTypedArray()
                                                        }
                                                    }
                                                    if (uriArr != null) {
                                                        pickedUris = uriArr
                                                    } else {
                                                        val singleData = intent.data
                                                        if (singleData != null) {
                                                            pickedUris = arrayOf(singleData)
                                                        } else {
                                                            uri = this.pageState.cameraUri
                                                            if (uri != null) {
                                                                pickedUris = arrayOf(uri)
                                                            }
                                                        }
                                                    }
                                                }
                                                deliverFileChooserResult(pickedUris)
                                                val webCoord: MyWebCoord? = if (pickedUris == null) this.webCoord else null
                                                if (pickedUris == null && webCoord != null) {
                                                    webCoord.post { invalidPathToast(this) }
                                                    return@sw12
                                                }
                                            }

                                            RequestCode.IMAGE_FILE -> if (resultCode == Activity.RESULT_OK && intent != null && this.currentPage != null) {
                                                val stringExtra =
                                                    intent.getStringExtra("EXTRA_PATH")
                                                if (stringExtra.isNullOrEmpty() || !File(
                                                        stringExtra
                                                    ).exists()
                                                ) {
                                                    showToast(this, AppR.string.invalid_path)
                                                } else if (isDarkMode()) {
                                                    // an own picture replaces the picture of the day
                                                    ch.opumlabs.opumbrowser.quick.DailyPicture.setEnabled(appContext, false)
                                                    onThemeChanged(false)
                                                } else {
                                                    ch.opumlabs.opumbrowser.quick.DailyPicture.setEnabled(appContext, false)
                                                    saveQuickBack(appContext, true)
                                                    onThemeChanged(true)
                                                }
                                                return@sw12
                                            }

                                            RequestCode.EDIT_IMAGE -> if (resultCode == Activity.RESULT_OK && intent != null) {
                                                requestOpenTypeDialog(
                                                    0L,
                                                    3,
                                                    intent.getStringExtra("EXTRA_PATH"),
                                                    "image/*",
                                                    1
                                                )
                                                return@sw12
                                            }
                                        }
}
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

fun WebViewActivity.lifecycleOnRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray, superOnRequestPermissionsResult: (Int, Array<out String>, IntArray) -> Unit) {
    superOnRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode == ch.opumlabs.opumbrowser.net.LocalNet.REQUEST_CODE) {
        // asked from the network error page: allowed, so the local page can load now
        val page = currentPage
        if (page != null && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            page.removeNetError()
            page.reload()
        } else {
            page?.netErrorView?.diagnose()
        }
        return
    }
    val dialogQuickEdit = dialogsState.quickEditDialog
    if (dialogQuickEdit != null && requestCode == 30) {
        if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            return
        }
        dialogQuickEdit.cameraUri = newMediaUri(RequestCode.CAMERA_OR_FILE, dialogQuickEdit.hostActivity, false)
    }
    val dialogEditShort = dialogsState.editShortDialog
    if (dialogEditShort != null && requestCode == 30) {
        if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            return
        }
        dialogEditShort.cameraUri = newMediaUri(RequestCode.CAMERA_OR_FILE, dialogEditShort.hostActivity, false)
        return
    }
    val webGridDialog = dialogsState.gridDialog
    val dialogCreateAlbum: DialogCreateAlbum? = webGridDialog?.albumDialog
    if (webGridDialog == null || dialogCreateAlbum == null || !dialogCreateAlbum.onPermissionResult(requestCode, grantResults)) {
        val siteDlg = dialogsState.siteDialog
        val siteAlbum: DialogCreateAlbum? = if (siteDlg == null) null else siteDlg.albumDialog
        if (siteDlg != null && siteAlbum != null && siteAlbum.onPermissionResult(requestCode, grantResults)) {
            return
        }
        run {
            run {
                if (requestCode == 28) {
                    if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                        deliverFileChooserResult(null)
                        return
                    }
                    val uri = newMediaUri(RequestCode.CAMERA_OR_FILE, this, false)
                    pageState.cameraUri = uri
                    if (uri != null) {
                        miscState.leavingByIntent = true
                        return
                    } else {
                        deliverFileChooserResult(null)
                        return
                    }
                }
                if (requestCode == 29) {
                    if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                        deliverFileChooserResult(null)
                        return
                    }
                    val uri = newMediaUri(RequestCode.CAMERA_OR_FILE, this, true)
                    pageState.cameraUri = uri
                    if (uri != null) {
                        miscState.leavingByIntent = true
                        return
                    } else {
                        deliverFileChooserResult(null)
                        return
                    }
                }
                when (requestCode) {
                    21 -> {
                        if (grantResults.size <= 1 || grantResults[0] != PackageManager.PERMISSION_GRANTED || grantResults[1] != PackageManager.PERMISSION_GRANTED) {
                            showToast(this, AppR.string.permission_denied)
                        } else {
                            grantSitePermission(requestCode)
                            showToast(this, AppR.string.permission_granted)
                        }
                        clearPermissionRequest()
                    }

                    22, 23, 24 -> {
                        if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                            showToast(this, AppR.string.permission_denied)
                        } else {
                            grantSitePermission(requestCode)
                            showToast(this, AppR.string.permission_granted)
                        }
                        clearPermissionRequest()
                    }
                }
            }
        }
    }
}

fun WebViewActivity.deliverFileChooserResult(uriArr: Array<Uri>?) {
    val valueCallback = pageState.fileChooserCallback
    if (valueCallback != null) {
        valueCallback.onReceiveValue(uriArr)
    } else {
        val imageCallback = pageState.fileChooserCallback2
        if (imageCallback != null) {
            imageCallback.onReceiveValue(uriArr)
        } else {
            pageState.fileChooserCallback3?.onReceiveValue(uriArr)
        }
    }
    pageState.fileChooserCallback = null
    pageState.fileChooserCallback2 = null
    pageState.fileChooserCallback3 = null
    pageState.cameraUri = null
}
