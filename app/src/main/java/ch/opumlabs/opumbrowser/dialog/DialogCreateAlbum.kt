package ch.opumlabs.opumbrowser.dialog

import android.content.pm.PackageManager
import ch.opumlabs.opumbrowser.list.ListKind
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbAlbum
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import ch.opumlabs.opumbrowser.web.WebViewActivity
import net.lingala.zip4j.model.ZipParameters
import java.io.File
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Saves the selected gallery images as an album: an encrypted zip whose first entry is the album icon. The icon is the
 * first image, or one the user picks (image or camera, then cropped). The flow is [ImagePackDialog]'s; the host activity
 * passes on [onActivityResultCode] and [onPermissionResult] for the picker, crop and camera.
 */
class DialogCreateAlbum(
    webViewActivity: WebViewActivity?,
    pageTitle: String?,
    imageUrls: ArrayList<String?>?,
    referer: String?,
    applyListener: DialogApplyListener?,
) : ImagePackDialog(webViewActivity, pageTitle, imageUrls, referer, applyListener) {
    override val packExt = ".album"
    override val createRes = AppR.string.create_album
    override val fallbackName = "Album"
    override val nameLimit = 184
    override val listType = ListKind.ALBUM

    private var iconMenu by mutableStateOf(false)
    /** Camera output, while the camera runs. */
    var cameraUri: Uri? = null
    /** Crop output, while the crop screen runs. */
    private var cropPath: String? = null
    /** The default icon (first image) and the picked icon file. */
    private var defaultIcon: String? = null
    private var iconFile: String? = null

    override fun rememberListPath(path: String?) {
        PathSettings.edit(appCtx) { set(PathSettings.albumPath, path) }
    }

    override fun addToList(context: Context?, uriItem: UriItem) = DbAlbum.addItem(context, uriItem)

    override fun removeFromList(context: Context?, uri: String?) = DbAlbum.removePath(context, uri)

    override fun configure(parameters: ZipParameters) {
        parameters.isEncryptFiles = true
        parameters.encryptionMethod = 0
        parameters.password = "debug_logger_tag".toCharArray()
    }

    /** The album icon: the picked file, or the first image scaled down to icon size. */
    override fun extraEntry(files: List<String?>): String? {
        val iconPath = "$cacheDir/icon_album"
        val picked = iconFile
        if (!picked.isNullOrEmpty() && File(picked).exists() && FileNames.copyFile(picked, iconPath)) {
            return iconPath
        }
        val bitmap = BitmapUtil.decodeFile(files.firstOrNull())
        if (bitmap == null || !ImageUtil.isBitmapOk(bitmap)) return null
        val scale = min(bitmap.width, bitmap.height).toFloat() / MainApp.dp40
        val icon = ImageUtil.scaleBitmap(Math.round(bitmap.width / scale), Math.round(bitmap.height / scale), bitmap)
        return if (ImageUtil.saveBitmapPng(appCtx, icon, iconPath)) iconPath else null
    }

    @Composable
    override fun HeaderIcon() {
        Box {
            HeaderImage(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = formShown.shown) { openIconMenu() })
            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = iconMenu, onDismiss = { iconMenu = false }) {
                DropdownMenuItem(text = { Text(stringResource(AppR.string.default_image)) }, onClick = { iconMenu = false; iconPick(0) })
                DropdownMenuItem(text = { Text(stringResource(AppR.string.image)) }, onClick = { iconMenu = false; iconPick(1) })
                DropdownMenuItem(text = { Text(stringResource(AppR.string.camera)) }, onClick = { iconMenu = false; iconPick(2) })
            }
        }
    }

    override fun onHeaderReady() {
        val first = imageUrls?.firstOrNull() ?: return
        setIcon(first, true)
    }

    private fun openIconMenu() {
        if (hostActivity == null) return
        cameraUri = null
        cropPath = null
        iconMenu = true
    }

    /** Album icon menu: 0 default (first image), 1 pick image, 2 camera. */
    private fun iconPick(iconType: Int) {
        when (iconType) {
            1 -> AppIntents.requestStoragePermission(hostActivity, RequestCode.CAMERA_OR_FILE)
            2 -> if (!AppIntents.requestCamera(hostActivity, 30)) {
                cameraUri = StreamUtil.newMediaUri(RequestCode.CAMERA_OR_FILE, hostActivity, false)
            }
            else -> if (!iconFile.isNullOrEmpty()) setIcon(defaultIcon, true)
        }
    }

    /** Shows [path] as the icon: the default ([isDefault]) or a picked, cropped file. */
    private fun setIcon(path: String?, isDefault: Boolean) {
        if (headerImage == null) return
        if (isDefault) {
            defaultIcon = path
            iconFile = null
        } else {
            iconFile = path
        }
        loadHeaderImage(path)
    }

    override fun onActivityResultCode(requestCode: Int, resultCode: Int, intent: Intent?): Boolean {
        when (requestCode) {
            RequestCode.CAMERA_OR_FILE -> {
                var uri = cameraUri
                cameraUri = null
                if (resultCode != Activity.RESULT_OK) return true
                intent?.data?.let { uri = it }
                AppIntents.keepUriPermission(appCtx, uri)
                if (hostActivity == null) return true
                if (uri == null) {
                    MainUtil.showToast(appCtx, AppR.string.invalid_path)
                    return true
                }
                val cachePath = FileNames.newCacheFilePath(appCtx)
                cropPath = cachePath
                if (cachePath.isNullOrEmpty()) {
                    MainUtil.showToast(appCtx, AppR.string.invalid_path)
                    return true
                }
                val cropIntent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.viewer.ImageCropActivity::class.java)
                cropIntent.data = uri
                cropIntent.putExtra("EXTRA_DST", cachePath)
                cropIntent.putExtra("EXTRA_ICON", true)
                hostActivity?.launchExternalForResult(cropIntent, RequestCode.IMAGE_FILE)
                return true
            }
            RequestCode.IMAGE_FILE -> {
                val path = cropPath
                cropPath = null
                if (resultCode == Activity.RESULT_OK) {
                    if (path.isNullOrEmpty() || !File(path).exists()) {
                        MainUtil.showToast(appCtx, AppR.string.invalid_path)
                        return true
                    }
                    setIcon(path, false)
                }
                return true
            }
        }
        return super.onActivityResultCode(requestCode, resultCode, intent)
    }

    /** Camera permission answer (request 30): opens the camera when granted. */
    fun onPermissionResult(requestCode: Int, grantResults: IntArray?): Boolean {
        if (requestCode != 30) return false
        if (grantResults == null || grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) return true
        cameraUri = StreamUtil.newMediaUri(RequestCode.CAMERA_OR_FILE, hostActivity, false)
        return true
    }

    init {
        start()
    }
}
