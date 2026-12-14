package ch.opumlabs.opumbrowser.ui.viewer

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import android.app.WallpaperManager
import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.res.painterResource
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import kotlin.math.max
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.main.ScreenUtil

/**
 * Picks the part of a picture that becomes the wallpaper: the picture fills the screen, pinch to zoom and drag to
 * move, "Set as wallpaper" asks for the home screen, the lock screen or both and applies exactly what is on screen. Source: `EXTRA_PATH` (file, content URI or web address,
 * with `EXTRA_REFERER`). Replaces `MainImageWallpaper`.
 */
class WallpaperActivity : OpumComposeActivity() {

    private var path: String? = null
    private var referer: String? = null
    private var bitmap by mutableStateOf<Bitmap?>(null)
    private var loading by mutableStateOf(true)
    private var saving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        path = intent.getStringExtra("EXTRA_PATH")
        referer = intent.getStringExtra("EXTRA_REFERER")
        if (path.isNullOrEmpty()) {
            MainUtil.showToast(this, R.string.invalid_path)
            finish()
            return
        }
        super.onCreate(savedInstanceState)
        lifecycleScope.launchWork(applicationContext, "Wallpaper.load", {
            ImageSource.load(applicationContext, path, null, referer)
        }) { result ->
            bitmap = result
            loading = false
        }
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, PdfSettings.brightness.value, PdfSettings.userBrightness.value)
    }

    override fun finish() {
        if (saving) return
        super.finish()
    }

    /** Sets the part of [source] that is visible in a [width] x [height] view as the wallpaper of [where] (WallpaperManager's flags). */
    private fun apply(source: Bitmap, left: Float, top: Float, scale: Float, width: Int, height: Int, where: Int) {
        saving = true
        lifecycleScope.launchWork(applicationContext, "Wallpaper.apply", {
            var ok = false
            try {
                val x = (-left / scale).roundToInt().coerceIn(0, source.width - 1)
                val y = (-top / scale).roundToInt().coerceIn(0, source.height - 1)
                val w = (width / scale).roundToInt().coerceIn(1, source.width - x)
                val h = (height / scale).roundToInt().coerceIn(1, source.height - y)
                var crop = Bitmap.createBitmap(source, x, y, w, h)
                val limit = 2 * max(width, height)
                if (max(crop.width, crop.height) > limit) {
                    val factor = limit.toFloat() / max(crop.width, crop.height)
                    crop = Bitmap.createScaledBitmap(crop, (crop.width * factor).roundToInt(), (crop.height * factor).roundToInt(), true)
                }
                WallpaperManager.getInstance(applicationContext).setBitmap(crop, null, true, where)
                ok = true
            } catch (e: Throwable) {
                AppLog.skipped("WallpaperActivity.apply", e)
            }
            ok
        }) { ok ->
            saving = false
            MainUtil.showToast(this, if (ok) R.string.setted else R.string.fail)
            if (ok) {
                setResult(RESULT_OK)
                finish()
            }
        }
    }

    @Composable
    override fun Content() {
        val bmp = bitmap
        var view by remember { mutableStateOf(IntSize.Zero) }
        var zoom by remember(bmp) { mutableFloatStateOf(1f) } // relative to the fill-screen scale
        var offset by remember(bmp) { mutableStateOf(Offset.Zero) } // image centre relative to the view centre

        var choose by remember { mutableStateOf(false) }

        Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { view = it }) {
            if (bmp != null && view.width > 0) {
                val cover = max(view.width / bmp.width.toFloat(), view.height / bmp.height.toFloat())
                val scale = cover * zoom
                val shownW = bmp.width * scale
                val shownH = bmp.height * scale
                val maxX = (shownW - view.width) / 2f
                val maxY = (shownH - view.height) / 2f
                val clamped = Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
                val image = remember(bmp) { bmp.asImageBitmap() }
                val left = view.width / 2f - shownW / 2f + clamped.x
                val top = view.height / 2f - shownH / 2f + clamped.y

                Canvas(
                    Modifier.fillMaxSize().pointerInput(bmp) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(1f, 8f)
                            offset += pan
                        }
                    },
                ) {
                    drawImage(
                        image,
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(shownW.roundToInt(), shownH.roundToInt()),
                    )
                }

                Surface(
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).widthIn(max = 480.dp),
                    shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                ) {
                    Column(Modifier.padding(top = 8.dp)) {
                        DialogButtonRow {
                            DialogButton(stringResource(R.string.cancel), { finish() }, filled = false)
                            DialogButton(stringResource(R.string.set_wallpaper), { choose = true }, enabled = !saving)
                        }
                    }
                }
                if (choose) {
                    OpumSheet(onDismiss = { choose = false }, title = stringResource(R.string.set_wallpaper)) {
                        val both = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
                        for ((text, icon, where) in listOf(
                            Triple(R.string.wallpaper_home, R.drawable.outline_home_black_24, WallpaperManager.FLAG_SYSTEM),
                            Triple(R.string.wallpaper_lock, R.drawable.outline_lock_black_24, WallpaperManager.FLAG_LOCK),
                            Triple(R.string.wallpaper_both, R.drawable.outline_wallpaper_black_24, both),
                        )) {
                            ListItem(
                                headlineContent = { Text(stringResource(text)) },
                                leadingContent = { Icon(painterResource(icon), null) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable { choose = false; apply(bmp, left, top, scale, view.width, view.height, where) },
                            )
                        }
                    }
                }
            } else if (loading || bmp != null) {
                Spinner(Modifier.align(Alignment.Center))
            } else {
                Text(stringResource(R.string.image_fail), Modifier.align(Alignment.Center), color = Color.White)
            }
            if (saving) {
                Box(Modifier.fillMaxSize().background(Color(0x99000000)).pointerInput(Unit) { detectTransformGestures { _, _, _, _ -> } }) {
                    Spinner(Modifier.align(Alignment.Center))
                }
            }
        }
    }
}
