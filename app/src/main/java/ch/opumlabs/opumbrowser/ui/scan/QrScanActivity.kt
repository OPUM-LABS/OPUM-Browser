package ch.opumlabs.opumbrowser.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.viewer.ImageSource
import com.google.zxing.BarcodeFormat
import com.google.zxing.DecodeHintType
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

/**
 * The QR scanner (2026-12-14; it was the ZXing library's bare camera screen): the camera with a frame in the theme's
 * colour, the light, and a picture from the phone instead of the camera. A code is shown on a card first, for a link
 * with the site it leads to; Open or Search hands its text back as [EXTRA_TEXT]. Reading the camera stays ZXing's work
 * ([BarcodeView]). Without the camera permission, pictures can still be scanned.
 */
class QrScanActivity : OpumComposeActivity() {

    private var allowed by mutableStateOf(false)
    private var asked by mutableStateOf(false)
    private var light by mutableStateOf(false)
    private var found by mutableStateOf<String?>(null)
    private var reading by mutableStateOf(false)
    private var camera: BarcodeView? = null

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        asked = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        allowed = hasCamera()
        if (allowed) asked = true
        else if (savedInstanceState == null) permission.launch(Manifest.permission.CAMERA)
    }

    private fun hasCamera(): Boolean = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        // also back from Android's settings, where it may have been allowed
        allowed = hasCamera()
        camera?.resume()
    }

    override fun onPause() {
        light = false
        camera?.pause()
        super.onPause()
    }

    private fun give(text: String) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_TEXT, text))
        finish()
    }

    /** Looks for a code in a picture from the phone. */
    private fun readPicture(uri: Uri) {
        reading = true
        lifecycleScope.launchWork(applicationContext, "QrScan.picture", {
            ImageSource.load(applicationContext, null, uri, null)?.let { QrCodes.read(it) }
        }) { text ->
            reading = false
            if (text == null) MainUtil.showToast(this, R.string.qr_none) else found = text
        }
    }

    private fun openSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } catch (e: Exception) {
            AppLog.skipped("QrScanActivity.openSettings", e)
        }
    }

    @Composable
    override fun Content() {
        val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) readPicture(uri) }
        val touch = LocalHapticFeedback.current
        LaunchedEffect(found) { if (found != null) touch.performHapticFeedback(HapticFeedbackType.Confirm) }
        LaunchedEffect(light) { try { camera?.setTorch(light) } catch (e: Exception) { AppLog.skipped("QrScanActivity.light", e) } }
        BackHandler(found != null) { found = null }
        if (allowed) LaunchedEffect(Unit) { WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false }

        Surface(Modifier.fillMaxSize(), color = if (allowed) Color.Black else MaterialTheme.colorScheme.surface) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val side = (minOf(maxWidth, maxHeight) * 0.68f).coerceAtMost(320.dp)
                if (allowed) {
                    Camera()
                    Frame(with(LocalDensity.current) { side.toPx() })
                }
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        RoundButton(R.drawable.outline_close_black_24, stringResource(R.string.close)) { finish() }
                        Box(Modifier.weight(1f))
                        if (allowed && packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
                            RoundButton(if (light) R.drawable.outline_flash_on_24 else R.drawable.outline_flash_off_24, stringResource(R.string.qr_light)) { light = !light }
                        }
                    }
                    if (!allowed && asked) NoCamera(Modifier.align(Alignment.Center))
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val text = found
                        if (text != null) {
                            Result(text)
                        } else {
                            if (allowed) {
                                Text(
                                    stringResource(R.string.qr_scan_hint), Modifier.background(Color(0x99000000), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                                    color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                                )
                            }
                            FilledTonalButton(onClick = {
                                try {
                                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                } catch (_: Exception) {
                                    MainUtil.showToast(this@QrScanActivity, R.string.apps_none)
                                }
                            }, enabled = !reading) {
                                Icon(painterResource(R.drawable.outline_image_black_24), null)
                                Text(stringResource(R.string.qr_from_picture), Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    if (reading) Spinner(Modifier.align(Alignment.Center))
                }
            }
        }
    }

    @Composable
    private fun RoundButton(icon: Int, label: String, onClick: () -> Unit) {
        FilledTonalIconButton(onClick = onClick) { Icon(painterResource(icon), label) }
    }

    /** The camera's picture; it stops looking while a code is shown. */
    @Composable
    private fun Camera() {
        DisposableEffect(Unit) { onDispose { camera?.pause(); camera = null } }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                BarcodeView(context).apply {
                    // codes that are light on dark are read too (every second picture is looked at inverted)
                    decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE), mapOf(DecodeHintType.TRY_HARDER to true), null, MIXED)
                    marginFraction = 0.05
                    decodeContinuous(object : BarcodeCallback {
                        override fun barcodeResult(result: BarcodeResult?) {
                            val text = result?.text?.trim()
                            if (found == null && !text.isNullOrEmpty()) found = text
                        }
                    })
                    camera = this
                    resume()
                }
            },
        )
    }

    /** Darkens what is around the frame and draws its four corners. */
    @Composable
    private fun Frame(side: Float) {
        val accent = MaterialTheme.colorScheme.primaryContainer
        Canvas(Modifier.fillMaxSize()) {
            val box = Rect(Offset((size.width - side) / 2, (size.height - side) / 2), Size(side, side))
            val round = CornerRadius(28.dp.toPx())
            val hole = Path().apply { addRoundRect(RoundRect(box, round)) }
            clipPath(hole, ClipOp.Difference) { drawRect(Color(0x73000000)) }
            val corner = side * 0.22f
            for (right in listOf(false, true)) for (low in listOf(false, true)) {
                val x = if (right) box.right - corner else box.left
                val y = if (low) box.bottom - corner else box.top
                val edge = 4.dp.toPx()
                clipRect(x - edge, y - edge, x + corner + edge, y + corner + edge) {
                    drawPath(hole, accent, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }

    @Composable
    private fun NoCamera(modifier: Modifier) {
        Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(painterResource(R.drawable.outline_photo_camera_black_24), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.qr_no_camera), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            TextButton(onClick = { openSettings() }) { Text(stringResource(R.string.setting)) }
        }
    }

    /** What the code says, before anything is opened. */
    @Composable
    private fun Result(text: String) {
        val link = QrCodes.isLink(text)
        val site = QrCodes.host(text)
        Surface(Modifier.padding(horizontal = 12.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(top = 20.dp)) {
                SelectionContainer(Modifier.padding(horizontal = 24.dp)) {
                    Column {
                        if (site != null) Text(site, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text, style = MaterialTheme.typography.bodyLarge, maxLines = 6, overflow = TextOverflow.Ellipsis,
                            color = if (site != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Row(Modifier.padding(horizontal = 12.dp)) {
                    TextButton(onClick = { MainUtil.copyTextToast(this@QrScanActivity, R.string.copied_clipboard, "QR code", text) }) { Text(stringResource(R.string.copy_text)) }
                    TextButton(onClick = { found = null }) { Text(stringResource(R.string.qr_again)) }
                }
                DialogButtonRow {
                    DialogButton(stringResource(if (link) R.string.open_url else R.string.search_url), { give(text) })
                }
            }
        }
    }

    companion object {
        /** The result: the code's text. */
        const val EXTRA_TEXT = "EXTRA_TEXT"
        /** ZXing's scan type that looks at normal and inverted codes in turn. */
        private const val MIXED = 2
    }
}
