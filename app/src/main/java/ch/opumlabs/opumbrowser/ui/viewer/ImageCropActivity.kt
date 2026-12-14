package ch.opumlabs.opumbrowser.ui.viewer

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownEdit
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Crops a picture. Source: `EXTRA_PATH` (file, content URI or web address with `EXTRA_REFERER` / `EXTRA_TYPE`) or the
 * intent's data. With `EXTRA_ICON` the crop is square, scaled to the icon size and written to `EXTRA_DST`, and the
 * result is returned as `EXTRA_PATH`; otherwise the old "save as" dialog picks name and folder, the file is added to the
 * download list and a snackbar offers to open it. The frame can be free or have a fixed shape ([CropShapes]). Replaces `MainImageCropper` (vector images are not supported here).
 */
class ImageCropActivity : OpumComposeActivity() {

    private var path: String? = null
    private var referer: String? = null
    private var uri: Uri? = null
    private var dst: String? = null
    private var icon = false
    private var iconSize = 0

    private var bitmap by mutableStateOf<Bitmap?>(null)
    private var loading by mutableStateOf(true)
    private var failed by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var pendingMessage by mutableStateOf<Pair<Boolean, String?>?>(null)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        path = intent.getStringExtra("EXTRA_PATH")
        referer = intent.getStringExtra("EXTRA_REFERER")
        if (path.isNullOrEmpty()) {
            uri = intent.data
            if (uri == null) {
                MainUtil.showToast(this, R.string.invalid_path)
                finish()
                return
            }
            dst = intent.getStringExtra("EXTRA_DST")
            icon = intent.getBooleanExtra("EXTRA_ICON", false)
            if (icon) iconSize = MainApp.dp40
        }
        super.onCreate(savedInstanceState)
        ScreenUtil.applyScreenOrientation(this)
        load()
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
    }

    override fun finish() {
        if (saving) return
        super.finish()
    }

    private fun load() {
        lifecycleScope.launchWork(applicationContext, "ImageCrop.load", {
            ImageSource.load(applicationContext, path, uri, referer)?.also { ImageSource.dropUnusedAlpha(it) }
        }) { result ->
            bitmap = result
            failed = result == null
            loading = false
        }
    }

    /** Writes [cropped] to [target] (scaled for icons), adds it to the download list, and reports back. */
    private fun save(target: String?, cropped: Bitmap) {
        saving = true
        val context: Context = applicationContext
        lifecycleScope.launchWork(context, "ImageCrop.save", {
            var ok = false
            try {
                var out = cropped
                if (icon && iconSize > 0 && out.width > iconSize) {
                    ImageUtil.scaleBitmap(iconSize, iconSize, out)?.let { out = it }
                }
                val format = if (out.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                ok = ImageUtil.saveBitmap(context, out, target, format, if (icon) 100 else ImageUtil.PHOTO_QUALITY)
                if (ok && !icon) {
                    val item = MainUri.createIn(context, target, MainUri.storageVolume())
                    if (item != null) DbBookDown.addFile(context, target, null, item)
                }
            } catch (e: Throwable) {
                AppLog.skipped("ImageCropActivity.save", e)
            }
            ok
        }) { ok ->
            saving = false
            if (!ok) {
                pendingMessage = Pair(false, null)
            } else if (icon) {
                setResult(RESULT_OK, Intent().putExtra("EXTRA_PATH", target))
                finish()
            } else {
                pendingMessage = Pair(true, target)
            }
        }
    }

    private fun askName(cropped: Bitmap) {
        lifecycleScope.launchWork(applicationContext, "ImageCrop.name", { FileNames.copyName(applicationContext, path, cropped.hasAlpha()) }) { name ->
            askName(cropped, name)
        }
    }

    private fun askName(cropped: Bitmap, suggestion: String?) {
        var dialog: DialogDownEdit? = null
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(this as android.app.Activity, requestCodes = intArrayOf(19), onResult = { c, r, intent -> dialog?.onPickResult(c, r, intent) }) { host ->
            DialogDownEdit(host, suggestion, cropped, ext = if (cropped.hasAlpha()) ".png" else ".jpg", downPageListener = object : DownPageListener {
                override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                    dialog?.dismiss()
                    runOnUiThread { save(path, bitmap ?: cropped) }
                }
            }).also { dialog = it }
        }
    }

    @Composable
    override fun Content() {
        val snack = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        val bmp = bitmap
        // crop rectangle in bitmap pixels
        var crop by remember(bmp) { mutableStateOf(bmp?.let { initialCrop(it, icon) } ?: Rect.Zero) }
        // the frame's shape, width to height; 0 = free
        var ratio by remember(bmp) { mutableFloatStateOf(0f) }
        val message = pendingMessage
        val savedText = stringResource(R.string.save_success)
        val failText = stringResource(R.string.save_fail)
        val openText = stringResource(R.string.open_with)
        if (message != null) {
            androidx.compose.runtime.LaunchedEffect(message) {
                if (!message.first) {
                    snack.showSnackbar(failText)
                } else if (snack.showSnackbar(savedText, openText) == SnackbarResult.ActionPerformed) {
                    AppIntents.openWithApp(this@ImageCropActivity, message.second, "image/*", true, false)
                }
                pendingMessage = null
            }
        }

        fun cropNow() {
            val source = bitmap ?: return
            if (failed || saving) return
            val cropped = cutOut(source, crop)
            if (cropped == null) scope.launch { snack.showSnackbar(failText) }
            else if (path.isNullOrEmpty()) save(dst, cropped) else askName(cropped)
        }

        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    CropTopBar(stringResource(R.string.crop_save), ready = bmp != null && !saving, onClose = { finish() }, onDone = { cropNow() })
                    Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceDim), contentAlignment = Alignment.Center) {
                        when {
                            bmp != null -> CropCanvas(bmp, crop, if (icon) 1f else ratio, onCrop = { crop = it }, modifier = Modifier.fillMaxSize().padding(16.dp))
                            loading -> Spinner()
                            else -> Text(stringResource(R.string.image_fail))
                        }
                    }
                    if (bmp != null && !icon) {
                        CropShapes(bmp.width, bmp.height, ratio, Modifier.padding(vertical = 8.dp)) { ratio = it; crop = cropFor(bmp.width.toFloat(), bmp.height.toFloat(), it) }
                    }
                }
                SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
            }
            if (saving) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { detectTapGestures { } }) {
                    Spinner(Modifier.align(Alignment.Center))
                }
            }
        }
    }

    private fun initialCrop(bitmap: Bitmap, square: Boolean): Rect {
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        if (!square) return Rect(width * 0.1f, height * 0.1f, width * 0.9f, height * 0.9f)
        val side = minOf(width, height) * 0.8f
        return Rect((width - side) / 2, (height - side) / 2, (width + side) / 2, (height + side) / 2)
    }
}
