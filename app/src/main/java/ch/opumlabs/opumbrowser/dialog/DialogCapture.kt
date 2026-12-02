package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.launch
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.graphics.RectF
import android.os.Handler
import android.view.MotionEvent
import android.view.View
import ch.opumlabs.opumbrowser.crop.CropImageView
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.image.ImageSizeListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUri.createIn
import ch.opumlabs.opumbrowser.main.ScreenUtil.setOverlayDark
import ch.opumlabs.opumbrowser.main.ScreenUtil.isSmallScreen
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.MainUtil.cancelToast
import ch.opumlabs.opumbrowser.main.AppIntents.openWithApp
import ch.opumlabs.opumbrowser.main.ScreenUtil.viewSnapshotScaled
import ch.opumlabs.opumbrowser.main.ImageUtil.saveBitmap
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.ui.components.AreaOverview
import ch.opumlabs.opumbrowser.view.MySizeImage
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.view.MySnackbar.SnackbarListener
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher
import ch.opumlabs.opumbrowser.zoom.ZoomImageAttacher.AttacherListener
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Screenshot crop / save (browser > screenshot; [bitmap] the capture, [fullModeParam] = full page capture, [pageUrl] the page title):
 * a full-screen black page with the picture (visible part: a crop frame in [CropImageView]; full page: a zoomable
 * [MySizeImage] with the [AreaOverview] and fit / fit-width buttons), Cancel and "Crop & save". Saving goes
 * through [DialogDownEdit] (name, folder) and a background save, then a snackbar. Full-page mode shows the
 * one-time pinch / scroll guide (`mGuideCap2`). System bars are hidden while it is open. Compose now (on
 * [ComposeFullDialog]); same constructor, shows itself; [onEditResult], [applyEditSize], [hideSystemBars], [imageHeight], [editShown] stay for the browser.
 */
class DialogCapture(mainActivity: MainActivity?, bitmap: Bitmap?, fullModeParam: Boolean, pageUrl: String?) : ComposeFullDialog(mainActivity) {
    /** Compose stand-in for old views that only changed visibility. */
    class UiPart(visible: Boolean) {
        var shown by mutableStateOf(visible)
        fun show(dialogWebBookDir: Boolean) { shown = true }
        fun hide(fade: Boolean) { shown = false }
    }

    val mainHandler: Handler? = Handler(android.os.Looper.getMainLooper())

    var pageUrl: String? = pageUrl
    /** Parent for the snackbar (the window's content frame). */
    var contentRoot: ViewGroup? = null
    var cropView: CropImageView? = null
    var sizeImage: MySizeImage? = null
    var zoomAttacher: ZoomImageAttacher? = null
    var topBar: UiPart? = UiPart(true)
    var loadCover: UiPart? = UiPart(false)
    var loadFailed: Boolean = false
    var saving: Boolean = false
    var editDialog: DialogDownEdit? = null
    var editShown: Boolean = false
    var editBitmap: Bitmap? = null
    var freeMem: Long = 0
    var snackbar: MySnackbar? = null
    var hostActivity: MainActivity? = mainActivity
    var appContext: Context? = context
    var fullMode: Boolean = fullModeParam
    var fullBitmap: Bitmap? = if (fullModeParam) bitmap else null
    var orientation: Int = 0
    var bitmapWidth: Int = 0
    var bitmapHeight: Int = 0

    private var guide by mutableStateOf(false)

    /** Overview of a zoomed full-page capture (was a `MyAreaView`): the image view's size and its displayed rect. */
    private var areaSize by mutableStateOf<Pair<Int, Int>?>(null)
    private var areaRect by mutableStateOf<RectF?>(null)

    init {
        val ctx = context
        if (fullMode) {
            val image = MySizeImage(ctx)
            image.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            sizeImage = image
            if (ImageUtil.isBitmapOk(bitmap)) {
                orientation = 0
                bitmapWidth = bitmap.width
                this.bitmapHeight = bitmap.height
                image.setListener(cancelFlingStep())
                image.setImageBitmap(bitmap)
                zoomAttacher = ZoomImageAttacher(image, areaZoomListener(), 0)
            } else {
                loadFailed = true
                image.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                image.setImageResource(AppR.drawable.outline_error_dark_web_48)
            }
        } else {
            val crop = CropImageView(ctx)
            val pad = MainApp.dp8
            crop.setPadding(0, pad, 0, pad)
            crop.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            crop.adjustViewBounds = true
            cropView = crop
            if (ImageUtil.isBitmapOk(bitmap)) {
                crop.setImageBitmap(bitmap)
            } else {
                loadFailed = true
                crop.scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                crop.setImageResource(AppR.drawable.outline_error_dark_web_48)
            }
        }
        val bar = topBar ?: UiPart(true).also { topBar = it }
        val cover = loadCover ?: UiPart(false).also { loadCover = it }
        setPage {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        (cropView ?: sizeImage)?.let { main ->
                            AndroidView(factory = { main.apply { layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT) } }, modifier = Modifier.fillMaxSize())
                        }
                        val area = areaSize
                        if (fullMode && area != null) {
                            val pad = with(LocalDensity.current) { 8.dp.roundToPx() }
                            AreaOverview(area.first, area.second, bitmapWidth, this@DialogCapture.bitmapHeight, areaRect, pad, Modifier.padding(8.dp))
                        }
                        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp)) {
                            val colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color(0xA0000000.toInt()), contentColor = Color.White)
                            if (fullMode) {
                                FilledTonalIconButton(onClick = { zoomAttacher?.resetIfZoomed() }, colors = colors) {
                                    Icon(painterResource(AppR.drawable.outline_fullscreen_exit_white_24), null)
                                }
                            }
                            FilledTonalIconButton(onClick = { fit() }, colors = colors, modifier = Modifier.padding(start = 8.dp)) {
                                Icon(painterResource(AppR.drawable.outline_fullscreen_white_24), null)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(56.dp).background(Color.Black)) {
                        if (bar.shown) {
                            TextButton(onClick = { dismiss() }, modifier = Modifier.weight(1f).fillMaxSize()) {
                                Text(stringResource(AppR.string.cancel), color = Color.White, fontSize = 16.sp)
                            }
                            TextButton(onClick = { save() }, modifier = Modifier.weight(1f).fillMaxSize()) {
                                Text(stringResource(AppR.string.crop_save), color = Color.White, fontSize = 16.sp)
                            }
                        }
                    }
                }
                if (cover.shown) {
                    Box(Modifier.fillMaxSize().background(Color(0xA0000000.toInt())).clickable(enabled = true) { }, contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                if (guide) Guide()
            }
        }
        contentRoot = window?.decorView?.findViewById(android.R.id.content)
        setCanceledOnTouchOutside(false)
        show()
        hostActivity?.swapScreenOnView(contentRoot, true)
        hideSystemBars()
        if (fullMode && ReadSettings.guideCap.value) guide = true
    }

    /** The one-time pinch / scroll guide of the full-page mode; any tap clears it. */
    @androidx.compose.runtime.Composable
    private fun Guide() {
        Box(Modifier.fillMaxSize().clickable { closeGuide() }.padding(8.dp)) {
            Column(
                Modifier.align(Alignment.Center).width(132.dp).background(Color(0xCC000000.toInt()), RoundedCornerShape(16.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(painterResource(AppR.drawable.outline_pinch), null, tint = Color.White, modifier = Modifier.size(84.dp))
                Text(stringResource(AppR.string.guide_pinch), color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000.toInt()), RoundedCornerShape(8.dp)).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(AppR.string.scroll_guide_1), color = Color.White, fontSize = 16.sp)
                Text(stringResource(AppR.string.scroll_guide_2), color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(top = 16.dp))
            }
        }
    }

    private fun closeGuide() {
        if (ReadSettings.guideCap.value) {
            ReadSettings.edit(appContext) { set(ReadSettings.guideCap, false) }
        }
        guide = false
    }

    /** Fit button. */
    private fun fit() {
        zoomAttacher?.let { attacher ->
            attacher.fitBounds()
            return
        }
        val crop = cropView ?: return
        val rect = crop.cropRect ?: return
        crop.resetCropRect(rect, true)
        crop.invalidate()
    }

    /** Crop & save. */
    private fun save() {
        if (loadFailed) {
            showToast(appContext, AppR.string.image_fail)
        } else {
            if (saving) return
            runInBackground(closeEditTask())
        }
    }


    private fun closeEditTask(): Runnable {
        fun closeEditNow() {
            val bitmap: Bitmap?
            if (hostActivity == null || editDialog != null) {
                return
            }
            closeEdit()
            if (cropView != null) {
                bitmap = editBitmap
            } else {
                val sizeImage = this.sizeImage
                bitmap = if (sizeImage != null) ScreenUtil.viewSnapshotScaled(
                    sizeImage,
                    0,
                    0.5f,
                    freeMem,
                    null
                ) else null
            }
            editBitmap = null
            topBar?.shown = false
            editShown = true
            val mainActivity = hostActivity
            AppState.setOverlayDark(true)
            val dialogDownEdit = DialogDownEdit(
                mainActivity,
                pageUrl,
                bitmap,
                saveImageListener()
            )
            editDialog = dialogDownEdit
            dialogDownEdit.setOnDismissListener(DownEditDialogDismiss())
        }
        return Runnable {
            val cropImageView = cropView
            if (cropImageView != null) {
                editBitmap = cropImageView.croppedImage
            } else if (this.sizeImage != null) {
                freeMem = WebData.freeMemory(appContext)
            }
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { closeEditNow() }
        }
    }
    private fun saveImageListener(): DownPageListener {
        return object : DownPageListener {
            override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                startSave(path, bitmap)
            }
        }
    }
    internal inner class DownEditDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            val linearLayout = topBar ?: return
            linearLayout.shown = true
            closeEdit()
        }
    }
    internal inner class SavedImageStep(val path: String?
    ) : Runnable {
        internal inner class SavedSnackbarListener : SnackbarListener {
            override fun onSecond() {
            }
            override fun onDismissed() {
            }
            override fun onFirst() {
            }
            override fun onDismiss() {
                this@DialogCapture.snackbar = null
            }
        }
        internal inner class OpenWithAppStep(val url: String?
        ) : SnackbarListener {
            override fun onSecond() {
            }
            override fun onDismissed() {
            }
            override fun onFirst() {
                openWithApp(hostActivity, url, "image/*", true, false)
            }
            override fun onDismiss() {
                this@DialogCapture.snackbar = null
            }
        }
        override fun run() {
            val host = hostActivity
            if (contentRoot == null || host == null) {
                return
            }
            cancelToast()
            val snackbar = this@DialogCapture.snackbar
            if (snackbar != null) {
                snackbar.hide(false)
                this@DialogCapture.snackbar = null
            }
            this@DialogCapture.snackbar = MySnackbar(host)
            val path = this.path
            if (path.isNullOrEmpty()) {
                AppState.setOverlayDark(true)
                this@DialogCapture.snackbar?.showSingle(
                    contentRoot,
                    AppR.string.save_fail,
                    SavedSnackbarListener()
                )
                setOverlayDark(hostActivity, false)
            } else {
                AppState.setOverlayDark(true)
                this@DialogCapture.snackbar?.showWithButton(
                    contentRoot,
                    AppR.string.save_success,
                    1,
                    OpenWithAppStep(path)
                )
                setOverlayDark(hostActivity, false)
            }
        }
    }


    private fun cancelFlingStep(): ImageSizeListener {
        return object : ImageSizeListener {
            override fun onSize(view: View?, width: Int, height: Int) {
                val zoomImageAttacher = zoomAttacher ?: return
                zoomImageAttacher.cancelFling()
                val orientation = if (width > height) 2 else 1
                if (this@DialogCapture.orientation != orientation) {
                    this@DialogCapture.orientation = orientation
                    zoomAttacher?.resetMatrix()
                }
                areaSize = if (bitmapWidth == 0 || bitmapHeight == 0) null else Pair(width, height)
            }
        }
    }

    /** Saves the capture to [path] (cropped to the chosen area, or the visible part in full-page mode), then the snackbar. */
    private fun startSave(path: String?, picked: Bitmap?) {
        saving = true
        loadCover?.show(true)
        var bitmap: Bitmap? = picked
        var imageHeight = 0
        var displayRect: RectF? = null
        if (!fullMode) {
            if (!ImageUtil.isBitmapOk(picked)) bitmap = cropView?.croppedImage
        } else {
            sizeImage?.let { sizeImage ->
                imageHeight = sizeImage.height
                zoomAttacher?.let { attacher ->
                    attacher.cancelFling()
                    attacher.checkMatrixBounds()
                    displayRect = attacher.displayRectOf(attacher.currentMatrix())
                }
            }
        }
        val rect = displayRect
        taskScope.launch {
            val saved = try {
                offMain(appContext, "DialogCapture.save") { saveCapture(path, bitmap, imageHeight, rect) }
            } finally {
                saving = false
                loadCover?.hide(true)
            }
            mainHandler?.post(SavedImageStep(if (saved) path else null))
        }
    }

    /** Background part of [startSave]: crops the full-page bitmap to [rect], writes it and lists the file. */
    private fun saveCapture(path: String?, picked: Bitmap?, imageHeight: Int, rect: RectF?): Boolean {
        var bitmap = picked
        val full = fullBitmap
        if (rect != null && rect.left > 0.0f && full != null && ImageUtil.isBitmapOk(full)) {
            val width = full.width
            val height = full.height
            val visibleHeight = rect.bottom - rect.top
            val offsetTop = -rect.top
            val offsetBottom = (visibleHeight - offsetTop) - imageHeight
            val scale = visibleHeight / height
            val cropTop = Math.round(offsetTop / scale)
            val cropBottom = Math.round(offsetBottom / scale)
            val cropHeight = if ((cropTop > 0 || cropBottom > 0) && cropTop >= 0) ((height - cropTop) - cropBottom) else 0
            val cropped = if ((cropTop > 0 || cropBottom > 0) && cropTop >= 0 && cropHeight > 0) {
                try {
                    Bitmap.createBitmap(full, 0, cropTop, width, cropHeight)
                } catch (_: Exception) {
                    null
                } catch (_: OutOfMemoryError) {
                    null
                }
            } else {
                null
            }
            bitmap = if (ImageUtil.isBitmapOk(cropped)) cropped else full
        }
        if (bitmap == null || !ImageUtil.isBitmapOk(bitmap)) return false
        val context = appContext
        val compressFormat = if (bitmap.hasAlpha()) CompressFormat.PNG else CompressFormat.JPEG
        val saved = saveBitmap(context, bitmap, path, compressFormat)
        val uriItem: UriItem? = if (saved) MainUri.createIn(context, path, MainUri.storageVolume()) else null
        if (saved && uriItem != null) {
            DbBookDown.addFile(context, path, null, uriItem)
        }
        return saved
    }

    private fun areaZoomListener(): AttacherListener {
        return object : AttacherListener {
            override fun onMatrixChanged(rectF: RectF?, isZoomed: Boolean) {
                // A copy: the attacher keeps changing the same RectF.
                areaRect = if (rectF == null) null else RectF(rectF)
            }

            override fun onTap(): Boolean {
                return false
            }

            override fun canScale(): Boolean {
                return false
            }

            override fun onDoubleTap() {
            }

            override fun onTouch(motionEvent: MotionEvent?, isDown: Boolean) {
            }
        }
    }

    /** The dialog is up. */
    fun isOpen(): Boolean = isShowing

    override fun dismiss() {
        if (appContext == null || saving) {
            if (appContext == null) super.dismiss()
            return
        }
        closeEdit()
        cropView?.let { crop ->
            crop.alive = false
            crop.borderPaint = null
            crop.cornerPaint = null
            crop.guidePaint = null
            crop.dimPaint = null
            crop.cropRect = null
            crop.touchOffset = null
            crop.activeHandle = null
            cropView = null
        }
        sizeImage?.sizeCallback = null
        sizeImage = null
        areaSize = null
        areaRect = null
        zoomAttacher?.detach()
        zoomAttacher = null
        snackbar?.hide(false)
        snackbar = null
        hostActivity?.swapScreenOnView(null, false)
        hostActivity = null
        appContext = null
        fullBitmap = null
        pageUrl = null
        contentRoot = null
        super.dismiss()
    }

    override fun backCloses(): Boolean = !saving

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (saving) return
        dismiss()
    }

    fun onEditResult(requestCode: Int, resultCode: Int, intent: Intent?): Boolean {
        val edit = editDialog
        return edit != null && edit.onPickResult(requestCode, resultCode, intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        hideSystemBars()
    }

    fun closeEdit() {
        val edit = editDialog ?: return
        edit.dismiss()
        editDialog = null
        editShown = false
        setOverlayDark(hostActivity, false)
    }

    fun applyEditSize(newZz: Boolean) {
        var zz = newZz
        if (zz) zz = hostActivity?.smallScreen ?: isSmallScreen(context)
        hideSystemBars()
        editDialog?.applyLandscape(zz)
    }

    /** Hides the system bars. */
    fun hideSystemBars() {
        if (hostActivity == null) return
        mainHandler?.post {
            val w = window ?: return@post
            val controller = WindowCompat.getInsetsController(w, w.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
    }
}
