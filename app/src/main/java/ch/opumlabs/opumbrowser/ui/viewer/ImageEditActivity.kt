package ch.opumlabs.opumbrowser.ui.viewer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownEdit
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.dialog.DialogSaveConfirm
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.editor.Geometry
import ch.opumlabs.opumbrowser.editor.HideArea
import ch.opumlabs.opumbrowser.editor.HideStyle
import ch.opumlabs.opumbrowser.editor.LineKind
import ch.opumlabs.opumbrowser.editor.LineMark
import ch.opumlabs.opumbrowser.editor.PhotoHistory
import ch.opumlabs.opumbrowser.editor.PhotoLook
import ch.opumlabs.opumbrowser.editor.PhotoRender
import ch.opumlabs.opumbrowser.editor.PhotoState
import ch.opumlabs.opumbrowser.editor.StickerMark
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Image editor: crop, turn and mirror; draw, highlight, arrows, lines, boxes, erase; hide parts (mosaic, blur, black);
 * text and emoji; effects with a strength. Two fingers zoom. Every step can be undone ([PhotoHistory]), and the saved
 * picture has the size of the opened one: the screen only shows it ([PhotoRender]).
 * Source: the intent's data (`EDIT` action) or `EXTRA_PATH` (+ `EXTRA_REFERER`); without one you pick a picture or take
 * one. On exit with changes it asks to save and returns `EXTRA_PATH` of the saved file.
 */
class ImageEditActivity : OpumComposeActivity() {

    private var source: String? = null
    private var referer: String? = null
    private var cameraUri: Uri? = null

    private companion object {
        /** The camera's photo address in the saved state. */
        const val KEY_CAMERA = "camera_uri"
    }

    private var picture by mutableStateOf<Bitmap?>(null)
    private var history: PhotoHistory? = null
    private var state by mutableStateOf<PhotoState?>(null)
    private var canUndo by mutableStateOf(false)
    private var canRedo by mutableStateOf(false)

    /** What the screen shows: the bitmap, and the last state that belongs to it. */
    private var frame by mutableStateOf<EditFrame?>(null)
    private var settled: PhotoState? = null
    private var baseOf: Geometry? = null
    private var base: Bitmap? = null
    private var small: Bitmap? = null
    private var thumbs by mutableStateOf<List<Bitmap>>(emptyList())

    private var tool by mutableStateOf(EditTool.NONE)
    private var line by mutableStateOf(LineKind.PEN)
    private var hideStyle by mutableStateOf(HideStyle.PIXELATE)
    private var selected by mutableIntStateOf(0)
    private var nextId = 1
    private var crop by mutableStateOf(Rect.Zero)
    private var ratio by mutableFloatStateOf(0f)
    private var textOf by mutableStateOf<Int?>(null) // 0: a new text, otherwise the sticker to change
    private var emojiSheet by mutableStateOf(false)
    private var loading by mutableStateOf(false)
    private var busy by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // from another app: only its file, never one of the app's own (OutsideIntents)
        val allowed = ch.opumlabs.opumbrowser.main.OutsideIntents.screen(this)
        super.onCreate(savedInstanceState)
        // Android may close the app while the camera is open: the photo's address must survive that
        cameraUri = savedInstanceState?.getString(KEY_CAMERA)?.let { Uri.parse(it) }
        // the photo replaces the picture anyway, so it is not loaded first (the two loads would race)
        if (!allowed) finish() else if (cameraUri == null) open()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cameraUri?.let { outState.putString(KEY_CAMERA, it.toString()) }
    }

    /** Another picture while the editor is open: it replaces the one here, unless that has changes nobody saved. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (busy || history?.unsaved == true) return
        setIntent(intent)
        if (ch.opumlabs.opumbrowser.main.OutsideIntents.screen(this)) open()
    }

    private fun open() {
        val data = intent.data
        val path = data?.toString() ?: intent.getStringExtra("EXTRA_PATH")
        referer = if (data == null) intent.getStringExtra("EXTRA_REFERER") else null
        if (!path.isNullOrEmpty()) loadPicture(path, null, referer)
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
    }

    override fun finish() {
        if (busy) return
        super.finish()
    }

    private fun loadPicture(path: String?, uri: Uri?, ref: String?) {
        loading = true
        val context = applicationContext
        lifecycleScope.launchWork(context, "ImageEdit.load", {
            ImageSource.load(context, path, uri, ref, ImageSource.editorPixels(context))?.also { ImageSource.dropUnusedAlpha(it) }
        }) { bitmap ->
            loading = false
            if (bitmap == null) {
                MainUtil.showToast(this, R.string.image_fail)
                return@launchWork
            }
            if (!path.isNullOrEmpty()) source = path else if (uri != null) source = uri.toString()
            val first = PhotoState(Geometry(bitmap.width, bitmap.height))
            frame = null
            settled = null
            baseOf = null
            base = null
            small = null
            thumbs = emptyList()
            pick(EditTool.NONE)
            history = PhotoHistory(first)
            picture = bitmap
            sync()
        }
    }

    // ---- steps ----

    private fun sync() {
        val steps = history ?: return
        val before = state?.geometry
        state = steps.current
        canUndo = steps.canUndo
        canRedo = steps.canRedo
        if (selected != 0 && steps.current.sticker(selected) == null) selected = 0
        if (before?.width != steps.current.width || before.height != steps.current.height) wholeFrame()
    }

    private fun push(next: PhotoState?, tag: String? = null) {
        if (next == null) return
        history?.push(next, tag)
        sync()
    }

    private fun wholeFrame() {
        val now = state ?: return
        ratio = 0f
        crop = cropFor(now.width.toFloat(), now.height.toFloat(), 0f)
    }

    private fun cropChanged(): Boolean {
        val now = state ?: return false
        return crop.left.roundToInt() > 0 || crop.top.roundToInt() > 0 || crop.right.roundToInt() < now.width || crop.bottom.roundToInt() < now.height
    }

    private fun applyCrop() {
        if (tool != EditTool.CROP || !cropChanged()) return
        push(state?.cropped(crop.left.roundToInt(), crop.top.roundToInt(), crop.right.roundToInt(), crop.bottom.roundToInt()))
        wholeFrame()
    }

    /** Turns the picture; the crop frame turns along. */
    private fun turn() {
        val before = state ?: return
        val old = crop
        val shape = ratio
        push(before.turned())
        crop = Rect(before.height - old.bottom, old.left, before.height - old.top, old.right)
        ratio = if (shape > 0f) 1 / shape else 0f
    }

    private fun flip(horizontal: Boolean) {
        val before = state ?: return
        val old = crop
        push(before.flipped(horizontal))
        crop = if (horizontal) Rect(before.width - old.right, old.top, before.width - old.left, old.bottom)
        else Rect(old.left, before.height - old.bottom, old.right, before.height - old.top)
    }

    private fun pick(next: EditTool) {
        tool = next
        if (next == EditTool.CROP) wholeFrame()
        val chosen = state?.sticker(selected)
        if (chosen != null && next != (if (chosen.emoji) EditTool.EMOJI else EditTool.TEXT)) selected = 0
    }

    /** A tool of the row was tapped: what the frame showed is cut first, so nothing the person set up is lost. */
    private fun choose(next: EditTool) {
        applyCrop()
        pick(next)
        val now = state ?: return
        if (next == EditTool.TEXT && now.marks.none { it is StickerMark && !it.emoji }) textOf = 0
        if (next == EditTool.EMOJI && now.marks.none { it is StickerMark && it.emoji }) emojiSheet = true
    }

    private fun select(id: Int) {
        selected = id
        val chosen = state?.sticker(id) ?: return
        tool = if (chosen.emoji) EditTool.EMOJI else EditTool.TEXT
    }

    private fun addSticker(text: String, emoji: Boolean, view: PictureView) {
        val now = state ?: return
        // in the middle of what is visible, and large enough to read there
        val middle = view.toPicture(androidx.compose.ui.geometry.Offset(view.area.width / 2f, view.area.height / 2f))
        val size = resources.displayMetrics.density * (if (emoji) 64f else 32f) / view.scale
        val sticker = StickerMark(
            nextId++, text, emoji, ReadSettings.textColor.value,
            middle.x.coerceIn(0f, now.width.toFloat()), middle.y.coerceIn(0f, now.height.toFloat()), size,
        )
        push(now.withSticker(sticker))
        select(sticker.id)
    }

    /** The chosen text or emoji, changed by a slider or a colour; one step in the history per [what]. */
    private fun changeSticker(what: String, change: (StickerMark) -> StickerMark) {
        val now = state ?: return
        val sticker = now.sticker(selected) ?: return
        push(now.withSticker(change(sticker)), "$what:$selected")
    }

    private fun lineMark(points: FloatArray, scale: Float): LineMark {
        val size = when (line) {
            LineKind.ERASER -> ReadSettings.eraseSize.value
            LineKind.MARKER -> ReadSettings.markerSize.value
            else -> ReadSettings.penSize.value
        }.coerceIn(1, 40)
        val color = if (line == LineKind.MARKER) ReadSettings.markerColor.value
        else (ColorUtil.alphaFromPercent(ReadSettings.penAlpha.value.coerceIn(0, 90)) shl 24) or (ReadSettings.penColor.value and 0xFFFFFF)
        return LineMark(line, points, color, size * resources.displayMetrics.density / scale)
    }

    private fun hide(area: Rect, scale: Float) {
        val now = state ?: return
        // smaller than a fingertip: a slip, not an area
        val least = 6 * resources.displayMetrics.density / scale
        val inside = area.intersect(Rect(0f, 0f, now.width.toFloat(), now.height.toFloat()))
        if (inside.width < least || inside.height < least) return
        val block = (minOf(now.width, now.height) / 28f).coerceIn(12f, 160f)
        val geometry = now.geometry.copy(
            hidden = now.geometry.hidden + HideArea(inside.left, inside.top, inside.right, inside.bottom, hideStyle, block),
        )
        push(now.copy(geometry = geometry))
    }

    /**
     * Brings the [frame] up to [now]: the parts of the picture that take time, off the main thread. With an effect a
     * smaller picture comes first, the sharp one when nothing changed for a moment.
     */
    private suspend fun refresh(now: PhotoState) {
        val source = picture ?: return
        try {
            if (baseOf != now.geometry || base == null) {
                val next = PhotoRender.base(source, now.geometry)
                base = next
                small = withContext(Dispatchers.Default) { PhotoRender.reduced(next, 1_500_000) }
                baseOf = now.geometry
            }
            val full = base ?: return
            if (now.look == PhotoLook.NONE || now.strength == 0) {
                show(now, full)
                return
            }
            val quick = small ?: full
            show(now, PhotoRender.look(quick, now.look, now.strength))
            if (quick === full) return
            delay(150)
            show(now, PhotoRender.look(full, now.look, now.strength))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.skipped("ImageEditActivity.refresh", e)
            if (frame?.geometry != now.geometry) {
                // not enough memory for this step: back to the one before
                MainUtil.showToast(this, R.string.fail)
                history?.undo()
                sync()
            }
        }
    }

    private fun show(now: PhotoState, bitmap: Bitmap) {
        settled = now
        frame = EditFrame(now.geometry, bitmap)
    }

    // ---- saving ----

    private fun capture(share: Boolean, thenReturn: Boolean) {
        val original = picture ?: return
        applyCrop()
        val now = state ?: return
        busy = true
        lifecycleScope.launch {
            val bitmap = try {
                PhotoRender.export(original, now)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                AppLog.skipped("ImageEditActivity.capture", e)
                null
            }
            busy = false
            if (bitmap == null) {
                MainUtil.showToast(this@ImageEditActivity, R.string.image_fail)
                return@launch
            }
            val ext = if (bitmap.hasAlpha()) ".png" else ".jpg"
            val name = withContext(Dispatchers.IO) { FileNames.copyName(applicationContext, source, bitmap.hasAlpha()) }
            if (share) {
                writeFile(FileNames.cacheFilePath(applicationContext, (FileNames.safeFileName(name) ?: "picture") + ext), bitmap, now, share = true, thenReturn = false)
            } else {
                askName(name, ext, bitmap, now, thenReturn)
            }
        }
    }

    private fun askName(name: String?, ext: String, bitmap: Bitmap, now: PhotoState, thenReturn: Boolean) {
        var dialog: DialogDownEdit? = null
        ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(
            this as android.app.Activity, requestCodes = intArrayOf(19), onResult = { c, r, intent -> dialog?.onPickResult(c, r, intent) },
        ) { host ->
            DialogDownEdit(host, name, bitmap, ext = ext, downPageListener = object : DownPageListener {
                override fun onSave(url: String?, path: String?, bitmap: Bitmap?) {
                    dialog?.dismiss()
                    if (bitmap != null) runOnUiThread { writeFile(path, bitmap, now, share = false, thenReturn) }
                }
            }).also { dialog = it }
        }
    }

    private fun writeFile(path: String?, bitmap: Bitmap, now: PhotoState, share: Boolean, thenReturn: Boolean) {
        busy = true
        val context = applicationContext
        lifecycleScope.launchWork(context, "ImageEdit.writeFile", {
            var ok = false
            try {
                val format = if (bitmap.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                ok = ImageUtil.saveBitmap(context, bitmap, path, format, ImageUtil.PHOTO_QUALITY)
                val item = if (ok && !share) MainUri.createIn(context, path, MainUri.storageVolume()) else null
                if (item != null) DbBookDown.addFile(context, path, null, item)
            } catch (e: Throwable) {
                AppLog.skipped("ImageEditActivity.writeFile", e)
            }
            ok
        }) { ok ->
            busy = false
            if (!ok) {
                MainUtil.showToast(this, R.string.fail)
            } else if (share) {
                AppIntents.shareFile(4, this, path, null, null)
            } else if (thenReturn) {
                setResult(RESULT_OK, Intent().putExtra("EXTRA_PATH", path))
                finish()
            } else {
                if (history?.current === now) history?.markSaved()
                MainUtil.showToast(this, R.string.save_success)
            }
        }
    }

    private fun leave() {
        if (busy) return
        if (tool != EditTool.NONE) { pick(EditTool.NONE); return }
        if (history?.unsaved != true) { finish(); return }
        DialogSaveConfirm(this, object : DialogSeekListener {
            override fun onValue(newValue: Int) { if (newValue == 0) capture(share = false, thenReturn = true) else finish() }
        })
    }

    /** Runs [go] (another picture replaces this one), after asking about unsaved changes as [leave] does. */
    private fun replaceAfterAsking(go: () -> Unit) {
        if (busy) return
        if (history?.unsaved != true) { go(); return }
        DialogSaveConfirm(this, object : DialogSeekListener {
            override fun onValue(newValue: Int) { if (newValue == 0) capture(share = false, thenReturn = false) else go() }
        })
    }

    // ---- screen ----

    @Composable
    override fun Content() {
        val view = remember { PictureView() }
        val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AppIntents.keepUriPermission(applicationContext, uri)
                loadPicture(null, uri, null)
            }
        }
        val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val uri = cameraUri
            cameraUri = null
            if (ok && uri != null) loadPicture(null, uri, null) else if (picture == null && !loading) open()
        }
        fun takePhoto() {
            val name = FileNames.newCacheFilePath(applicationContext)
            val uri = if (name.isNullOrEmpty()) null else AppIntents.fileProviderUri(applicationContext, "$name.jpg")
            if (uri == null) { MainUtil.showToast(this, R.string.not_supported); return }
            cameraUri = uri
            try { camera.launch(uri) } catch (_: Exception) { MainUtil.showToast(this, R.string.not_supported) }
        }
        val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) takePhoto() }
        fun openCamera() {
            if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) takePhoto()
            else cameraPermission.launch(Manifest.permission.CAMERA)
        }
        fun openFile() { try { pickFile.launch(arrayOf("image/*")) } catch (_: Exception) { MainUtil.showToast(this, R.string.apps_none) } }

        BackHandler { leave() }

        val now = state
        LaunchedEffect(picture, now?.geometry, now?.look, now?.strength) { if (now != null) refresh(now) }

        val side = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE && it.screenHeightDp < 600 }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (side) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            TopRow(::openFile, ::openCamera)
                            Picture(view, ::openFile, ::openCamera, Modifier.weight(1f).fillMaxWidth())
                        }
                        Column(Modifier.width(340.dp).fillMaxHeight()) {
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Bottom) { Panel(view) }
                            ToolRow(tool, picture != null && !busy, ::choose)
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        TopRow(::openFile, ::openCamera)
                        Picture(view, ::openFile, ::openCamera, Modifier.weight(1f).fillMaxWidth())
                        Panel(view)
                        ToolRow(tool, picture != null && !busy, ::choose)
                    }
                }
                if (busy) {
                    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(enabled = true, onClick = {}), contentAlignment = Alignment.Center) { Spinner() }
                }
            }
        }

        textOf?.let { id ->
            TextSheet(
                old = now?.sticker(id)?.text ?: "",
                onText = { text ->
                    textOf = null
                    val sticker = state?.sticker(id)
                    if (sticker == null) addSticker(text, false, view) else push(state?.withSticker(sticker.copy(text = text)))
                },
                onDismiss = { textOf = null },
            )
        }
        if (emojiSheet) EmojiSheet(onPick = { emojiSheet = false; addSticker(it, true, view) }, onDismiss = { emojiSheet = false })
    }

    @Composable
    private fun TopRow(openFile: () -> Unit, openCamera: () -> Unit) {
        var menu by remember { mutableStateOf(false) }
        val ready = picture != null && !busy
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { pick(EditTool.NONE); leave() }) { Icon(Sym.Close, stringResource(R.string.close)) }
            IconButton(onClick = { history?.undo(); sync() }, enabled = canUndo) { Icon(painterResource(R.drawable.outline_undo_white_24), stringResource(R.string.a11y_undo)) }
            IconButton(onClick = { history?.redo(); sync() }, enabled = canRedo) { Icon(painterResource(R.drawable.outline_redo_white_24), stringResource(R.string.a11y_redo)) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { capture(share = true, thenReturn = false) }, enabled = ready) { Icon(Sym.Share, stringResource(R.string.share)) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reset)) }, enabled = ready && canUndo,
                        leadingIcon = { Icon(painterResource(R.drawable.outline_restart_alt_black_24), null) },
                        onClick = { menu = false; picture?.let { push(PhotoState(Geometry(it.width, it.height))) } },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.image)) },
                        leadingIcon = { Icon(painterResource(R.drawable.outline_image_black_24), null) },
                        onClick = { menu = false; replaceAfterAsking(openFile) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.camera)) },
                        leadingIcon = { Icon(painterResource(R.drawable.outline_photo_camera_black_24), null) },
                        onClick = { menu = false; replaceAfterAsking(openCamera) },
                    )
                }
            }
            FilledTonalButton(onClick = { capture(share = false, thenReturn = false) }, enabled = ready, modifier = Modifier.padding(start = 4.dp, end = 8.dp)) {
                Text(stringResource(R.string.save))
            }
        }
    }

    @Composable
    private fun Picture(view: PictureView, openFile: () -> Unit, openCamera: () -> Unit, modifier: Modifier) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceDim), contentAlignment = Alignment.Center) {
            val current = state
            val ready = frame
            // the drawings always match the picture under them: while a turned or cut one is on its way, the old ones stay
            val shown = if (current != null && ready?.geometry == current.geometry) current.also { settled = it } else settled
            when {
                ready != null && shown != null -> ImageEditCanvas(
                    frame = ready, state = shown, view = view, tool = tool, selected = selected, crop = crop, ratio = ratio, line = line,
                    newLine = ::lineMark,
                    onLine = { push(state?.let { s -> s.copy(marks = s.marks + it) }) },
                    onHide = ::hide,
                    onSelect = ::select,
                    onEditText = { textOf = it.id },
                    onSticker = { sticker, done -> push(state?.withSticker(sticker), if (done) null else "move:${sticker.id}") },
                    onCrop = { crop = it },
                    description = stringResource(R.string.photo_editor),
                    modifier = Modifier.fillMaxSize(),
                )
                loading || picture != null -> Spinner()
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextButton(onClick = openFile) {
                        Icon(painterResource(R.drawable.outline_image_black_24), null)
                        Text(stringResource(R.string.image), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = openCamera) {
                        Icon(painterResource(R.drawable.outline_photo_camera_black_24), null)
                        Text(stringResource(R.string.camera), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    /** What the chosen tool can be set to. */
    @Composable
    private fun Panel(view: PictureView) {
        val now = state ?: return
        when (tool) {
            EditTool.NONE -> {}
            EditTool.DRAW -> DrawSettings()
            EditTool.HIDE -> HidePanel(hideStyle) { hideStyle = it }
            EditTool.TEXT, EditTool.EMOJI -> {
                val emoji = tool == EditTool.EMOJI
                val chosen = now.sticker(selected)
                val part = minOf(now.width, now.height) / 100f
                StickerPanel(
                    emoji = emoji, chosen = chosen, size = ((chosen?.size ?: 0f) / part).roundToInt().coerceIn(2, 60),
                    onAdd = { if (emoji) emojiSheet = true else textOf = 0 },
                    onEdit = { textOf = selected },
                    onDelete = { push(now.withoutSticker(selected)) },
                    onSize = { size -> changeSticker("size") { it.copy(size = size * part) } },
                    onColor = { color ->
                        ReadSettings.editLocal { set(ReadSettings.textColor, color) }
                        changeSticker("color") { it.copy(color = color) }
                    },
                    onDone = { push(state); ReadSettings.save(applicationContext, listOf(ReadSettings.textColor)) },
                )
            }
            EditTool.EFFECTS -> {
                val side = with(LocalDensity.current) { 76.dp.roundToPx() }
                LaunchedEffect(frame?.geometry) {
                    val from = small ?: return@LaunchedEffect
                    thumbs = withContext(Dispatchers.Default) {
                        val middle = PhotoRender.thumb(from, side)
                        PhotoLook.entries.map { PhotoRender.look(middle, it, it.start) }
                    }
                }
                EffectPanel(
                    look = now.look, strength = now.strength, thumbs = thumbs,
                    onLook = { if (it != now.look) push(now.copy(look = it, strength = it.start), "look") },
                    onStrength = { push(now.copy(strength = it), "look") },
                    onDone = {},
                )
            }
            EditTool.CROP -> CropPanel(
                width = now.width, height = now.height, ratio = ratio, changed = cropChanged(),
                onRatio = { ratio = it; crop = cropFor(now.width.toFloat(), now.height.toFloat(), it) },
                onTurn = ::turn,
                onFlip = ::flip,
                onCrop = ::applyCrop,
            )
        }
    }

    @Composable
    private fun DrawSettings() {
        // the settings are plain values: read again after each change
        var changes by remember { mutableIntStateOf(0) }
        val sizeOf = when (line) { LineKind.ERASER -> ReadSettings.eraseSize; LineKind.MARKER -> ReadSettings.markerSize; else -> ReadSettings.penSize }
        val colorOf = if (line == LineKind.MARKER) ReadSettings.markerColor else ReadSettings.penColor
        androidx.compose.runtime.key(line) {
            val size = remember(changes) { sizeOf.value.coerceIn(1, 40) }
            val color = remember(changes) { colorOf.value or 0xFF000000.toInt() }
            val alpha = remember(changes) { ReadSettings.penAlpha.value.coerceIn(0, 90) }
            DrawPanel(
                kind = line, onKind = { line = it },
                size = size, onSize = { ReadSettings.editLocal { set(sizeOf, it) }; changes++ },
                color = color, onColor = { ReadSettings.editLocal { set(colorOf, it) }; changes++ },
                alpha = alpha, onAlpha = { ReadSettings.editLocal { set(ReadSettings.penAlpha, it) }; changes++ },
                onDone = { ReadSettings.save(applicationContext, listOf(sizeOf, colorOf, ReadSettings.penAlpha)) },
            )
        }
    }
}
