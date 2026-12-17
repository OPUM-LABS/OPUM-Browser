package ch.opumlabs.opumbrowser.ui.viewer

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.launchWork
import android.Manifest
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity

import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The browser's background pictures: one for portrait, one for landscape. Each card shows the current picture; tap an
 * empty card to choose a picture (gallery, camera or web address) or a filled card to move / zoom it again, then
 * "Crop and save" keeps what the frame shows. An empty side shows the other picture faded: Apply copies it there. The size
 * (reduced or original) is chosen on the page (2026-12-09; it was a second sheet). "Apply" writes the files the
 * browser reads (`FileNames.backupDirPath2`), copies one orientation to the other when only one was set, and returns `EXTRA_PATH`.
 * With `EXTRA_PATH` (a picture to use, with `EXTRA_REFERER`) it opens straight in the crop. Replaces `MainImageQuick`.
 */
class BackgroundImageActivity : OpumComposeActivity() {

    private var portrait by mutableStateOf<Bitmap?>(null)
    private var landscape by mutableStateOf<Bitmap?>(null)
    private var portraitChanged = false
    private var landscapeChanged = false
    private var loadingStored by mutableStateOf(true)
    private var working by mutableStateOf(false)
    private var editing by mutableStateOf<Pair<Boolean, Bitmap>?>(null) // (landscape, source)
    private var cameraUri: Uri? = null
    private var cameraTarget = false

    private companion object {
        /** The camera's photo address (and target) in the saved state. */
        const val KEY_CAMERA = "camera_uri"
        const val KEY_CAMERA_LAND = "camera_land"
    }
    private var pendingPickTarget = false

    private var startPath: String? = null
    private var startReferer: String? = null

    private val screenLong: Int get() = max(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
    private val screenShort: Int get() = minOf(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        startPath = intent.getStringExtra("EXTRA_PATH")
        startReferer = intent.getStringExtra("EXTRA_REFERER")
        super.onCreate(savedInstanceState)
        // Android may close the app while the camera is open: the photo's address must survive that
        cameraUri = savedInstanceState?.getString(KEY_CAMERA)?.let { Uri.parse(it) }
        cameraTarget = savedInstanceState?.getBoolean(KEY_CAMERA_LAND) ?: false
        val photoPending = cameraUri != null
        ScreenUtil.applyScreenOrientation(this)
        lifecycleScope.launchWork(applicationContext, "BackgroundImage.loadStored", {
            val context = applicationContext
            // the picture of the day is not the user's own: the cards start empty, so a portrait chosen alone also
            // becomes the landscape picture instead of leaving the day's one there (2026-12-04)
            if (ch.opumlabs.opumbrowser.quick.DailyPicture.enabled()) return@launchWork Pair(null, null)
            val portraitImage = decode(FileNames.backupDirPath2(context, SyncSettings.secretMode.value, false))
            val landscapeImage = decode(FileNames.backupDirPath2(context, SyncSettings.secretMode.value, true))
            Pair(portraitImage, landscapeImage)
        }) { (portraitImage, landscapeImage) ->
            portrait = portraitImage
            landscape = landscapeImage
            loadingStored = false
            // a photo taken before Android closed the app is opened instead (the camera's answer brings it)
            if (!photoPending && !startPath.isNullOrEmpty()) loadSource(startPath, null, startReferer, resources.displayMetrics.widthPixels > resources.displayMetrics.heightPixels)
        }
    }

    override fun onSaveInstanceState(outState: android.os.Bundle) {
        super.onSaveInstanceState(outState)
        cameraUri?.let { outState.putString(KEY_CAMERA, it.toString()) }
        outState.putBoolean(KEY_CAMERA_LAND, cameraTarget)
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
    }

    override fun finish() {
        if (working) return
        super.finish()
    }

    private fun decode(path: String?): Bitmap? {
        if (path.isNullOrEmpty() || !File(path).exists()) return null
        return try { BitmapFactory.decodeFile(path) } catch (_: Throwable) { null }
    }

    /** Loads a picture from a path / address / URI and opens it in the crop for the given orientation. */
    private fun loadSource(path: String?, uri: Uri?, referer: String?, land: Boolean) {
        working = true
        lifecycleScope.launchWork(applicationContext, "BackgroundImage.load", {
            ImageSource.load(applicationContext, path, uri, referer)
        }) { bitmap ->
            working = false
            if (bitmap == null) MainUtil.showToast(this, R.string.image_fail) else editing = Pair(land, bitmap)
        }
    }

    /** The part of [source] that a frame of the orientation shows, scaled to the screen's pixel size. */
    private fun cropToScreen(source: Bitmap, land: Boolean, left: Float, top: Float, scale: Float, frameW: Int, frameH: Int): Bitmap? {
        return try {
            val x = (-left / scale).roundToInt().coerceIn(0, source.width - 1)
            val y = (-top / scale).roundToInt().coerceIn(0, source.height - 1)
            val w = (frameW / scale).roundToInt().coerceIn(1, source.width - x)
            val h = (frameH / scale).roundToInt().coerceIn(1, source.height - y)
            val cropped = Bitmap.createBitmap(source, x, y, w, h)
            val targetW = if (land) screenLong else screenShort
            val targetH = if (land) screenShort else screenLong
            if (cropped.width == targetW && cropped.height == targetH) cropped else Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveFile(bitmap: Bitmap?, land: Boolean, reduced: Boolean): Boolean {
        val context = applicationContext
        if (bitmap == null) return false
        return try {
            var out: Bitmap = bitmap
            if (reduced) ImageUtil.scaleBitmap(bitmap.width / 2, bitmap.height / 2, bitmap)?.let { out = it }
            val path = FileNames.backupDirPath2(context, SyncSettings.secretMode.value, land)
            if (!ImageUtil.saveBitmap(context, out, path, if (out.hasAlpha()) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG)) return false
            val cached = BitmapUtil.decodeFile(path)
            if (!path.isNullOrEmpty() && ImageUtil.isBitmapOk(cached)) {
                ch.opumlabs.opumbrowser.glide.ImageCache.put(ch.opumlabs.opumbrowser.glide.ImageCache.key(0, path), cached)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun apply(reduced: Boolean) {
        working = true
        lifecycleScope.launchWork(applicationContext, "BackgroundImage.save", {
            val context = applicationContext
            val portraitPath = FileNames.backupDirPath2(context, SyncSettings.secretMode.value, false)
            val landscapePath = FileNames.backupDirPath2(context, SyncSettings.secretMode.value, true)
            val portraitNow = portrait
            val landscapeNow = landscape
            var okPortrait = portraitNow != null && (!portraitChanged || saveFile(portraitNow, false, reduced))
            var okLandscape = landscapeNow != null && (!landscapeChanged || saveFile(landscapeNow, true, reduced))
            if (okPortrait && !okLandscape && landscapeNow == null) {
                okLandscape = FileNames.copyFile(portraitPath, landscapePath)
            } else if (okLandscape && !okPortrait && portraitNow == null) {
                okPortrait = FileNames.copyFile(landscapePath, portraitPath)
            }
            val ok = okPortrait || okLandscape
            if (ok) {
                // a copied orientation is read again from its file; the start page and the frosted bars and tiles
                // draw the new picture (they kept the old one when a picture was already set, 2026-12-04)
                for (path in listOf(portraitPath, landscapePath)) {
                    val key = ch.opumlabs.opumbrowser.glide.ImageCache.key(0, path ?: continue)
                    if ((path == portraitPath && !portraitChanged) || (path == landscapePath && !landscapeChanged)) {
                        ch.opumlabs.opumbrowser.glide.ImageCache.remove(key)
                    }
                }
                ch.opumlabs.opumbrowser.main.Glass.pictureLoaded()
            }
            Pair(ok, portraitPath)
        }) { (ok, portraitPath) ->
            working = false
            if (!ok) {
                MainUtil.showToast(this, R.string.fail)
            } else {
                MainUtil.showToast(this, R.string.setted)
                setResult(RESULT_OK, android.content.Intent().putExtra("EXTRA_PATH", portraitPath))
                finish()
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context = this
        var sourceMenu by remember { mutableStateOf<Boolean?>(null) } // which card's source menu is open (landscape flag)
        var urlDialog by remember { mutableStateOf<Boolean?>(null) }
        var reduced by remember { mutableStateOf(true) }
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AppIntents.keepUriPermission(applicationContext, uri)
                loadSource(null, uri, null, pendingPickTarget)
            }
        }
        val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            val uri = cameraUri
            cameraUri = null
            if (ok && uri != null) loadSource(null, uri, null, cameraTarget) else MainUtil.showToast(this, R.string.invalid_path)
        }
        fun takePhoto(land: Boolean) {
            val name = FileNames.newCacheFilePath(applicationContext)
            val uri = if (name.isNullOrEmpty()) null else AppIntents.fileProviderUri(applicationContext, "$name.jpg")
            if (uri == null) { MainUtil.showToast(this, R.string.not_supported); return }
            cameraUri = uri
            cameraTarget = land
            try { camera.launch(uri) } catch (_: Exception) { MainUtil.showToast(this, R.string.not_supported) }
        }
        val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) takePhoto(cameraTarget)
        }

        val current = editing
        if (current != null) {
            FrameEditor(
                source = current.second,
                land = current.first,
                onCancel = { editing = null },
                onDone = { result ->
                    if (current.first) { landscape = result; landscapeChanged = true } else { portrait = result; portraitChanged = true }
                    editing = null
                },
            )
        } else {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxSize().statusBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                        Text(stringResource(R.string.background), style = MaterialTheme.typography.titleLarge)
                    }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(stringResource(R.string.bg_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        for (land in listOf(false, true)) {
                            val bitmap = if (land) landscape else portrait
                            // an empty side takes the other picture on Apply: shown faded, so it is clear what will happen
                            val borrowed = if (bitmap == null && !loadingStored) (if (land) portrait else landscape) else null
                            Text(stringResource(if (land) R.string.view_land else R.string.view_port), style = MaterialTheme.typography.titleMedium)
                            Box(
                                Modifier.fillMaxWidth(if (land) 1f else 0.5f).aspectRatio(if (land) screenLong / screenShort.toFloat() else screenShort / screenLong.toFloat())
                                    .align(Alignment.CenterHorizontally)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        if (bitmap == null) sourceMenu = land else editing = Pair(land, bitmap)
                                    },
                            ) {
                                if (bitmap != null) {
                                    Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    EditBadge(Modifier.align(Alignment.TopEnd)) { sourceMenu = land }
                                } else if (borrowed != null) {
                                    Image(borrowed.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), alpha = 0.35f)
                                    EditBadge(Modifier.align(Alignment.TopEnd)) { sourceMenu = land }
                                    Text(
                                        stringResource(if (land) R.string.bg_same_as_portrait else R.string.bg_same_as_landscape),
                                        Modifier.align(Alignment.Center).padding(12.dp)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                                    )
                                } else if (loadingStored) {
                                    Spinner(Modifier.align(Alignment.Center))
                                } else {
                                    Icon(Sym.Add, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                                }
                                ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = sourceMenu == land, onDismiss = { sourceMenu = null }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.image)) }, onClick = {
                                        sourceMenu = null
                                        pendingPickTarget = land
                                        try { pick.launch(arrayOf("image/*")) } catch (_: Exception) { MainUtil.showToast(context, R.string.apps_none) }
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.camera)) }, onClick = {
                                        sourceMenu = null
                                        cameraTarget = land
                                        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) takePhoto(land)
                                        else cameraPermission.launch(Manifest.permission.CAMERA)
                                    })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.url)) }, onClick = { sourceMenu = null; urlDialog = land })
                                    if (bitmap != null) {
                                        // the side then takes the other picture (or stays empty when there is none)
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.delete)) },
                                            leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_delete_black_20) },
                                            colors = ch.opumlabs.opumbrowser.ui.components.destructiveItemColors(),
                                            onClick = {
                                                sourceMenu = null
                                                if (land) { landscape = null; landscapeChanged = true } else { portrait = null; portraitChanged = true }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        // the size on the page itself (2026-12-09): it was a second sheet with its own Apply, easy to miss
                        Text(stringResource(R.string.size), style = MaterialTheme.typography.titleMedium)
                        Column {
                            Row(Modifier.fillMaxWidth().selectable(selected = reduced, onClick = { reduced = true }), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = reduced, onClick = null)
                                Text(stringResource(R.string.reduced_size), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
                            }
                            Row(Modifier.fillMaxWidth().selectable(selected = !reduced, onClick = { reduced = false }), verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = !reduced, onClick = null)
                                Column(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                                    Text(stringResource(R.string.original_size), style = MaterialTheme.typography.bodyLarge)
                                    Text(stringResource(R.string.memory_warning_1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    ch.opumlabs.opumbrowser.ui.components.DialogButtonRow(Modifier.navigationBarsPadding()) {
                        DialogButton(stringResource(R.string.cancel), onClick = { finish() }, filled = false)
                        DialogButton(
                            stringResource(R.string.apply), onClick = { apply(reduced) },
                            // with both deleted there is nothing to apply: "Not used" in the start page's menu removes the picture
                            enabled = (portrait != null || landscape != null) && !working,
                        )
                    }
                }
            }
        }

        urlDialog?.let { land ->
            var url by remember { mutableStateOf("") }
            ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
                onDismissRequest = { urlDialog = null },
                title = { Text(stringResource(R.string.url)) },
                text = { OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true, placeholder = { Text("https://...") }) },
                confirmButton = {
                    TextButton(onClick = {
                        urlDialog = null
                        if (url.isBlank()) MainUtil.showToast(context, R.string.invalid_path) else loadSource(url.trim(), null, null, land)
                    }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = { TextButton(onClick = { urlDialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }

        if (working) {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTransformGestures { _, _, _, _ -> } }) {
                Spinner(Modifier.align(Alignment.Center))
            }
        }
    }

    /** The pencil on a picture card, on a small dark round so it shows on light pictures too; opens the card's source menu. */
    @Composable
    private fun EditBadge(modifier: Modifier, onClick: () -> Unit) {
        IconButton(onClick = onClick, modifier = modifier.padding(4.dp)) {
            Box(Modifier.background(Color(0x66000000), androidx.compose.foundation.shape.CircleShape).padding(6.dp)) {
                Icon(Sym.Edit, contentDescription = stringResource(R.string.image), tint = Color.White)
            }
        }
    }

    /** Full screen: the picture moves and zooms under a frame with the screen's shape; "Crop and save" keeps it. */
    @Composable
    private fun FrameEditor(source: Bitmap, land: Boolean, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
        var area by remember { mutableStateOf(IntSize.Zero) }
        var zoom by remember(source) { mutableFloatStateOf(1f) }
        var offset by remember(source) { mutableStateOf(Offset.Zero) }
        val image = remember(source) { source.asImageBitmap() }
        val aspect = if (land) screenLong / screenShort.toFloat() else screenShort / screenLong.toFloat()

        Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
            Box(Modifier.fillMaxSize().onSizeChanged { area = it }) {
                if (area.width > 0 && area.height > 0) {
                    val margin = 24.dp
                    val marginPx = with(androidx.compose.ui.platform.LocalDensity.current) { margin.toPx() }
                    val barPx = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
                    val maxW = area.width - 2 * marginPx
                    val maxH = area.height - barPx - 2 * marginPx
                    val frameW = minOf(maxW, maxH * aspect)
                    val frameH = frameW / aspect
                    val frameLeft = (area.width - frameW) / 2f
                    val frameTop = (area.height - barPx - frameH) / 2f
                    val cover = max(frameW / source.width, frameH / source.height)
                    val scale = cover * zoom
                    val shownW = source.width * scale
                    val shownH = source.height * scale
                    val limitX = (shownW - frameW) / 2f
                    val limitY = (shownH - frameH) / 2f
                    val clamped = Offset(offset.x.coerceIn(-limitX, limitX), offset.y.coerceIn(-limitY, limitY))
                    val imgLeft = frameLeft + frameW / 2f - shownW / 2f + clamped.x
                    val imgTop = frameTop + frameH / 2f - shownH / 2f + clamped.y

                    Canvas(
                        Modifier.fillMaxSize().pointerInput(source) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, 8f)
                                offset += pan
                            }
                        },
                    ) {
                        // the whole picture dimmed, then the frame area at full brightness
                        drawImage(image, dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()), dstSize = IntSize(shownW.roundToInt(), shownH.roundToInt()), alpha = 0.4f)
                        clipRect(frameLeft, frameTop, frameLeft + frameW, frameTop + frameH) {
                            drawImage(image, dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()), dstSize = IntSize(shownW.roundToInt(), shownH.roundToInt()))
                        }
                        drawRect(Color.White, Offset(frameLeft, frameTop), androidx.compose.ui.geometry.Size(frameW, frameH), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    }
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black)) {
                        TextButton(onClick = onCancel, modifier = Modifier.weight(1f).height(56.dp)) { Text(stringResource(R.string.cancel), color = Color.White, textAlign = TextAlign.Center) }
                        TextButton(
                            onClick = {
                                val result = cropToScreen(source, land, imgLeft - frameLeft, imgTop - frameTop, scale, frameW.roundToInt(), frameH.roundToInt())
                                if (result == null) MainUtil.showToast(this@BackgroundImageActivity, R.string.fail) else onDone(result)
                            },
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) { Text(stringResource(R.string.crop_save), color = Color.White, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
    }
}
