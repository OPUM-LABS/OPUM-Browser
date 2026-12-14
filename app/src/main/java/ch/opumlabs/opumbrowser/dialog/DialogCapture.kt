package ch.opumlabs.opumbrowser.dialog

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.ui.components.AreaOverview
import ch.opumlabs.opumbrowser.ui.components.GuideCard
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.viewer.CropCanvas
import ch.opumlabs.opumbrowser.ui.viewer.CropShapes
import ch.opumlabs.opumbrowser.ui.viewer.CropTopBar
import ch.opumlabs.opumbrowser.ui.viewer.cropFor
import ch.opumlabs.opumbrowser.ui.viewer.cutOut
import ch.opumlabs.opumbrowser.view.MySizeImage
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher.AttacherListener
import kotlinx.coroutines.launch

/**
 * The long screenshot (browser > screenshot > long screenshot; [picture] the whole page, [pageTitle] for the file's
 * name), in the image editor's look. The picture can be zoomed ([MySizeImage] with an [AreaOverview]) and what is on
 * screen is what gets saved; "Crop" puts a frame on it instead, free or in a fixed shape. Saving goes through
 * [DialogDownEdit] (name, folder). A one-time note tells the two ways of capturing (`mGuideCap2`). Shows itself.
 */
class DialogCapture(mainActivity: MainActivity?, picture: Bitmap?, private val pageTitle: String?) : ComposeFullDialog(mainActivity) {
    private var host: MainActivity? = mainActivity
    private var picture: Bitmap? by mutableStateOf(picture?.takeIf { ImageUtil.isBitmapOk(it) })
    private var saving by mutableStateOf(false)
    private var guide by mutableStateOf(false)
    private var nameDialog: DialogDownEdit? = null
    private val snack = SnackbarHostState()

    /** The frame while cropping (picture pixels) and its shape (width to height, 0 = free). */
    private var cropping by mutableStateOf(false)
    private var crop by mutableStateOf(Rect.Zero)
    private var ratio by mutableFloatStateOf(0f)

    /** The zoomable picture, its size on screen and where the whole picture is in it. */
    private val zoomView = MySizeImage(context)
    private var zoomer: ZoomImageAttacher? = null
    private var wide = false
    private var viewSize by mutableStateOf<Pair<Int, Int>?>(null)
    private var shownRect by mutableStateOf<RectF?>(null)

    init {
        this.picture?.let { bitmap ->
            zoomView.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            zoomView.setListener(sizeListener())
            zoomView.setImageBitmap(bitmap)
            zoomer = ZoomImageAttacher(zoomView, zoomListener(), 0)
        }
        setPage { Page() }
        setCanceledOnTouchOutside(false)
        show()
        host?.swapScreenOnView(window?.decorView?.findViewById(android.R.id.content), true)
        guide = ReadSettings.guideCap.value
    }

    @Composable
    private fun Page() {
        val bitmap = picture
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(Modifier.fillMaxSize()) {
                    CropTopBar(stringResource(R.string.save), ready = bitmap != null && !saving, onClose = { if (cropping) cropping = false else dismiss() }, onDone = { askName() })
                    Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceDim).clipToBounds(), contentAlignment = Alignment.Center) {
                        when {
                            bitmap == null -> Text(stringResource(R.string.image_fail))
                            cropping -> CropCanvas(bitmap, crop, ratio, onCrop = { crop = it }, modifier = Modifier.fillMaxSize().padding(16.dp))
                            else -> Zoomed(bitmap)
                        }
                    }
                    if (bitmap != null && cropping) {
                        CropShapes(bitmap.width, bitmap.height, ratio, Modifier.padding(vertical = 8.dp)) {
                            ratio = it
                            crop = cropFor(bitmap.width.toFloat(), bitmap.height.toFloat(), it)
                        }
                    }
                }
                SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
            }
            if (saving) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable { }, contentAlignment = Alignment.Center) { Spinner() }
            }
            if (guide) {
                Box(Modifier.fillMaxSize().clickable { closeGuide() }.safeDrawingPadding().padding(8.dp)) {
                    GuideCard(
                        stringResource(R.string.scroll_guide_1) + "\n\n" + stringResource(R.string.scroll_guide_2),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    @Composable
    private fun BoxScope.Zoomed(bitmap: Bitmap) {
        AndroidView(
            factory = { zoomView.apply { (parent as? ViewGroup)?.removeView(this); layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT) } },
            modifier = Modifier.fillMaxSize(),
        )
        viewSize?.let { size ->
            val pad = with(LocalDensity.current) { 8.dp.roundToPx() }
            AreaOverview(size.first, size.second, bitmap.width, bitmap.height, shownRect, pad, Modifier.align(Alignment.TopStart).padding(8.dp))
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tool(R.drawable.outline_fullscreen_exit_white_24, R.string.capture_whole) { zoomer?.resetIfZoomed() }
            Tool(R.drawable.outline_fullscreen_white_24, R.string.capture_width) { zoomer?.fitBounds() }
            Tool(R.drawable.outline_crop_white_24, R.string.crop_save) {
                // the frame starts on what is on screen
                val seen = onScreen(bitmap)
                crop = Rect(seen.left, seen.top, seen.right, seen.bottom)
                ratio = 0f
                cropping = true
            }
        }
    }

    @Composable
    private fun Tool(icon: Int, label: Int, onClick: () -> Unit) {
        FilledTonalIconButton(onClick = onClick) { Icon(painterResource(icon), stringResource(label)) }
    }

    private fun closeGuide() {
        ReadSettings.edit(context) { set(ReadSettings.guideCap, false) }
        guide = false
    }

    /** The part of [bitmap] that is on screen, in its own pixels; all of it while nothing is cut off. */
    private fun onScreen(bitmap: Bitmap): RectF {
        val whole = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        val place = shownRect ?: return whole
        val (width, height) = viewSize ?: return whole
        val scale = place.width() / bitmap.width
        if (scale <= 0f) return whole
        val seen = RectF(-place.left / scale, -place.top / scale, (width - place.left) / scale, (height - place.top) / scale)
        return if (seen.intersect(whole)) seen else whole
    }

    private fun askName() {
        val bitmap = picture ?: return
        if (saving || nameDialog != null) return
        val part = if (cropping) crop else onScreen(bitmap).let { Rect(it.left, it.top, it.right, it.bottom) }
        val cut = cutOut(bitmap, part)
        if (cut == null) {
            taskScope.launch { snack.showSnackbar(context.getString(R.string.save_fail)) }
            return
        }
        val dialog = DialogDownEdit(host, pageTitle, cut, object : DownPageListener {
            override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                nameDialog?.dismiss()
                save(path, cut)
            }
        })
        nameDialog = dialog
        dialog.setOnDismissListener { nameDialog = null }
    }

    /** Writes [bitmap] to [path] and lists the file with the downloads. */
    private fun save(path: String?, bitmap: Bitmap) {
        saving = true
        val context = context.applicationContext
        taskScope.launch {
            val saved = try {
                offMain(context, "DialogCapture.save") {
                    val item = if (ImageUtil.saveBitmap(context, bitmap, path, if (bitmap.hasAlpha()) CompressFormat.PNG else CompressFormat.JPEG)) {
                        MainUri.createIn(context, path, MainUri.storageVolume())
                    } else {
                        null
                    }
                    if (item != null) DbBookDown.addFile(context, path, null, item)
                    item != null
                }
            } finally {
                saving = false
            }
            if (!saved) {
                snack.showSnackbar(context.getString(R.string.save_fail))
            } else if (snack.showSnackbar(context.getString(R.string.save_success), context.getString(R.string.open_with)) == SnackbarResult.ActionPerformed) {
                AppIntents.openWithApp(host, path, "image/*", true, false)
            }
        }
    }

    private fun sizeListener() = object : ImageSizeListener {
        override fun onSize(view: View?, width: Int, height: Int) {
            zoomer?.cancelFling()
            if (wide != width > height) {
                wide = width > height
                zoomer?.resetMatrix()
            }
            viewSize = Pair(width, height)
        }
    }

    private fun zoomListener() = object : AttacherListener {
        override fun onMatrixChanged(rectF: RectF?, isZoomed: Boolean) {
            // a copy: the zoomer keeps changing the same RectF
            shownRect = rectF?.let { RectF(it) }
        }

        override fun onTap(): Boolean = false
        override fun canScale(): Boolean = false
        override fun onDoubleTap() {}
        override fun onTouch(motionEvent: MotionEvent?, isDown: Boolean) {}
    }

    /** The dialog is up. */
    fun isOpen(): Boolean = isShowing

    override fun backCloses(): Boolean = !saving && !cropping

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (saving) return
        if (cropping) cropping = false else dismiss()
    }

    override fun dismiss() {
        if (saving) return
        nameDialog?.dismiss()
        zoomView.sizeCallback = null
        zoomer?.detach()
        zoomer = null
        host?.swapScreenOnView(null, false)
        host = null
        picture = null
        super.dismiss()
    }

    /** The folder picker's answer for the name dialog. */
    fun onEditResult(requestCode: Int, resultCode: Int, intent: Intent?): Boolean =
        nameDialog?.onPickResult(requestCode, resultCode, intent) == true

    fun applyEditSize(landscape: Boolean) {
        nameDialog?.applyLandscape(landscape && (host?.smallScreen ?: ScreenUtil.isSmallScreen(context)))
    }
}
