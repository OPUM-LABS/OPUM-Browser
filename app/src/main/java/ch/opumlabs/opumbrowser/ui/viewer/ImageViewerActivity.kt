package ch.opumlabs.opumbrowser.ui.viewer

import ch.opumlabs.opumbrowser.main.Extras
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.list.FileKind
import ch.opumlabs.opumbrowser.list.ListTaskFiles
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.ImageSettings
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import ch.opumlabs.opumbrowser.compress.CompressUtilPdf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import ch.opumlabs.opumbrowser.ui.components.EdgeBar
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import ch.opumlabs.opumbrowser.ui.components.TickSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.CompressUtil
import ch.opumlabs.opumbrowser.compress.CompressUtilAlbum
import ch.opumlabs.opumbrowser.compress.CompressUtilZip
import ch.opumlabs.opumbrowser.compress.CompressUtilZip2
import ch.opumlabs.opumbrowser.data.DataAlbum
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.data.book.DataBookAlbum
import ch.opumlabs.opumbrowser.data.book.DataBookCmp
import ch.opumlabs.opumbrowser.data.book.DataBookPdf
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum
import ch.opumlabs.opumbrowser.db.book.DbBookCmp
import ch.opumlabs.opumbrowser.db.book.DbBookPdf
import ch.opumlabs.opumbrowser.list.RecentFiles
import ch.opumlabs.opumbrowser.dialog.DialogSetImage
import ch.opumlabs.opumbrowser.dialog.DialogSetImage.ChangedListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.settings.ImageSettingsActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.web.WebPdf

/**
 * Reader for picture books: image albums (`EXTRA_TYPE` 1), PDF files (2), ZIP / TAR archives (3) and the pictures of a
 * web page (12), opened with `EXTRA_INDEX` (the book in its list, or the first page for web pictures) and the other
 * extras of the old viewer; a ZIP / PDF opened from another app (VIEW intent) is read straight from its address.
 * Pages are read through [Compress] like before, so the same files, passwords-free archives, sorting and saved reading
 * positions keep working. Swipe or tap the edge areas to turn pages (direction, view mode per orientation, tap areas,
 * volume keys and thumbnail strip follow the existing image settings), pinch / double-tap to zoom, tap the middle for
 * the page slider and tools, tap the page number to go to a page. The continuous modes share one vertical list, which
 * zooms as a whole. What is on screen of a zoomed page is drawn again in full sharpness ([SharpPart], 2026-12-14).
 */
open class ImageViewerActivity : OpumComposeActivity() {

    /** True for the PDF entry point. */
    protected open val pdfEntry: Boolean = false

    /** True for a PDF of a web page ([WebPdf]). */
    protected open val webPdf: Boolean = false
    private var webUrl: String? = null
    /** The loaded file; deleted with the viewer, unless it was shared; a copy still being saved deletes it at its end. */
    @Volatile private var webFile: File? = null
    @Volatile private var webFileShared = false
    @Volatile private var webFileSaving = false
    @Volatile private var closed = false
    private var loadedText by mutableStateOf("")

    /** The book kind (`EXTRA_TYPE`: [ListKind.ALBUM], [ListKind.PDF], [ListKind.ARCHIVE]) or [WEB_IMAGES]. */
    private var type = 0
    private var bookIndex = -1
    private var path: String? = null
    private var title: String? = null
    /** The file's own name, read while the book opens. */
    @Volatile private var shownName: String? = null
    private var referer: String? = null
    private var loadType = 0
    private var startPage = 0
    private var compress: Compress? = null
    private var zip: java.util.zip.ZipFile? = null
    private var zipNames: List<String> = emptyList()
    private var opened by mutableStateOf(false)
    private var failed by mutableStateOf(false)
    private var count by mutableIntStateOf(0)
    private var needPassword by mutableStateOf(false)
    private var currentPage by mutableIntStateOf(0)
    private var prefTick by mutableIntStateOf(0)
    private var keyTurn: ((Boolean) -> Boolean)? = null

    private val cache = object : LruCache<Int, Bitmap>(((Runtime.getRuntime().maxMemory() / 6).coerceAtMost(256L * 1024 * 1024)).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val thumbs = LruCache<Int, Bitmap>(80)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        // from another app: only its file, never one of the app's own (OutsideIntents)
        if (!ch.opumlabs.opumbrowser.main.OutsideIntents.screen(this)) { super.onCreate(savedInstanceState); finish(); return }
        parseIntent()
        super.onCreate(savedInstanceState)
        ScreenUtil.applyViewerOrientation(this)
        openBook()
    }

    override fun onResume() {
        super.onResume()
        ScreenUtil.applyWindowBrightness(window, ImageSettings.brightness.value, ImageSettings.userBrightness.value)
        prefTick++
    }

    override fun onPause() {
        super.onPause()
        savePosition()
    }

    override fun finish() {
        if (type in ListKind.ALBUM..ListKind.ARCHIVE && bookIndex >= 0) setResult(RESULT_OK, Intent().putExtra("EXTRA_INDEX", bookIndex))
        super.finish()
    }

    override fun onDestroy() {
        closed = true
        if (!webFileShared && !webFileSaving) webFile?.let { WebPdf.delete(it) }
        try { compress?.release() } catch (_: Throwable) {}
        compress = null
        try { zip?.close() } catch (_: Throwable) {}
        zip = null
        cache.evictAll()
        thumbs.evictAll()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (ImageSettings.volumeTurn.value && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            if (keyTurn?.invoke(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) == true) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (ImageSettings.volumeTurn.value && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) return true
        return super.onKeyUp(keyCode, event)
    }

    // ---- book ----

    private fun parseIntent() {
        if (webPdf) {
            type = ListKind.PDF
            webUrl = intent.getStringExtra(WebPdf.EXTRA_URL)
            referer = intent.getStringExtra(WebPdf.EXTRA_REFERER)
            title = intent.getStringExtra(WebPdf.EXTRA_NAME)
            return
        }
        intent.data?.let { data ->
            type = if (pdfEntry) ListKind.PDF else ListKind.ARCHIVE
            path = data.toString()
            bookIndex = 0
            ListTaskFiles(applicationContext, null, if (pdfEntry) FileKind.PDF else FileKind.ZIP).load(false, false, true)
            return
        }
        type = intent.getIntExtra(Extras.KIND, 0)
        val index = intent.getIntExtra("EXTRA_INDEX", -1)
        val resume = intent.getBooleanExtra("EXTRA_BOOK", false) || ListSettings.albumContinue.value
        val context = applicationContext
        when (type) {
            ListKind.ALBUM, ListKind.PDF, ListKind.ARCHIVE -> {
                path = intent.getStringExtra("EXTRA_PATH")
                title = intent.getStringExtra("EXTRA_NAME")
                startPage = intent.getIntExtra(EXTRA_START, 0)
                bookIndex = index
                if (path.isNullOrEmpty()) {
                    val item = when (type) {
                        1 -> DataAlbum.instance(context).itemAt(index)
                        2 -> DataPdf.instance(context).itemAt(index)
                        else -> DataCmp.instance(context).itemAt(index)
                    }
                    if (item != null) {
                        path = item.path
                        title = item.name
                        if (resume) startPage = item.index
                    }
                }
            }
            WEB_IMAGES -> {
                title = intent.getStringExtra("EXTRA_NAME")
                referer = intent.getStringExtra("EXTRA_REFERER")
                loadType = intent.getIntExtra("EXTRA_LOAD_TYPE", 0)
                startPage = index.coerceAtLeast(0)
            }
        }
    }

    private fun openBook() {
        if (type != ListKind.ALBUM && type != ListKind.PDF && type != ListKind.ARCHIVE && type != WEB_IMAGES) {
            MainUtil.showToast(this, R.string.invalid_path)
            failed = true
            return
        }
        val context = applicationContext
        lifecycleScope.launchWork(context, "ImageViewer.openBook", {
            var book: Compress? = null
            // a file from another app goes on where it was left, like one from the list
            if (intent.data != null && ListSettings.albumContinue.value) {
                startPage = RecentFiles.opened(context, FileKind.of(type), 200).firstOrNull { it.path == path }?.page ?: 0
            }
            if (webPdf && !loadWebFile(context)) return@launchWork null
            try {
                book = Compress.create(context, type, path, referer)
                if (book.javaClass == Compress::class.java && (type == ListKind.ALBUM || type == ListKind.ARCHIVE) && CompressUtilZip.canOpen(context, path)) {
                    // plain file / content addresses (from a file manager) are not document addresses; read them as ZIP anyway
                    book = if (type == ListKind.ALBUM) CompressUtilAlbum(context, path, null) else CompressUtilZip(context, path, null)
                }
                book.loadType = loadType
                book.charsetName = if (book.archiveType() == 3) MainConst.defaultCharset else "UTF-8"
                book.load()
            } catch (e: Throwable) {
                AppLog.skipped("ImageViewerActivity.openBook", e)
            }
            if (title.isNullOrEmpty()) shownName = FileNames.shownName(context, path)
            val noPages = book == null || max(book.entryCount(), book.pathNames?.size ?: 0) == 0
            if (noPages && (type == ListKind.ALBUM || type == ListKind.ARCHIVE) && !path.isNullOrEmpty()) openWithPlatformZip(context)
            book
        }) { book -> bookOpened(book) }
    }

    /** Loads the page's PDF into the cache (background); false when that failed or the viewer was closed. */
    private fun loadWebFile(context: Context): Boolean {
        val url = webUrl ?: return false
        var shownAt = 0L
        val loaded = WebPdf.load(context, url, referer, title, { closed }) { done, total ->
            val now = android.os.SystemClock.uptimeMillis()
            if (now - shownAt > 200) {
                shownAt = now
                val size = android.text.format.Formatter.formatShortFileSize(context, done)
                loadedText = if (total > 0) size + " / " + android.text.format.Formatter.formatShortFileSize(context, total) else size
            }
        }
        if (loaded.page && callingActivity != null && !closed) {
            // a login or another page at the address: the browser shows it
            runOnUiThread {
                setResult(RESULT_OK, Intent().putExtra(WebPdf.EXTRA_URL, webUrl).putExtra(WebPdf.EXTRA_PAGE, true))
                finish()
            }
        }
        val file = loaded.file ?: return false
        webFile = file
        path = file.path
        if (closed) { WebPdf.delete(file); return false }
        return true
    }

    /** The loading is tried again. */
    private fun retryWebFile() {
        webFile?.let { WebPdf.delete(it) }
        webFile = null
        loadedText = ""
        failed = false
        openBook()
    }

    /** Back to the browser, which opens its download window for the address. */
    private fun downloadInstead() {
        setResult(RESULT_OK, Intent().putExtra(WebPdf.EXTRA_URL, webUrl))
        finish()
    }

    /** Copies the loaded PDF to the download folder and lists it there like any download. */
    private fun saveWebFile() {
        val file = webFile ?: return
        if (webFileSaving) return
        webFileSaving = true
        val context = applicationContext
        val from = referer
        val url = webUrl
        lifecycleScope.launchWork(context, "ImageViewer.savePdf", {
            val target = MainUri.createUri(context, MainUri.storageVolume(), null, file.name)
            val ok = target != null && StreamUtil.copyFileOrUri(context, file.path, target.uriString)
            if (target != null && ok) {
                target.size = file.length()
                DbBookDown.addFile(context, url, from, target)
            } else if (target != null) {
                StreamUtil.deleteUri(context, target.uriString)
            }
            webFileSaving = false
            // the viewer was closed meanwhile
            if (closed && !webFileShared) WebPdf.delete(file)
            ok
        }) { ok -> MainUtil.showToast(this, if (ok) R.string.down_complete else R.string.down_fail) }
    }

    private fun shareWebFile() {
        val file = webFile ?: return
        // the other app may read it after the viewer closed
        webFileShared = true
        if (!AppIntents.shareFile(0, this, file.path, file.name, "application/pdf")) MainUtil.showToast(this, R.string.image_fail)
    }

    /** Reads the picture entries with the platform ZIP support when the bundled ZIP library cannot open the file. */
    private fun openWithPlatformZip(context: Context) {
        try {
            val local = CompressUtil.realPath(context, path) ?: return
            val file = java.util.zip.ZipFile(File(local))
            val names = file.entries().asSequence()
                .filter { !it.isDirectory && !it.name.contains("__MACOSX") && imageName(it.name) }
                .map { it.name }.toList()
                .sortedWith { a, b -> naturalCompare(a, b) }
            if (names.isEmpty()) { file.close(); return }
            zip = file
            zipNames = names
        } catch (e: Throwable) {
            AppLog.skipped("ImageViewerActivity.openWithPlatformZip", e)
        }
    }

    private fun imageName(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "avif", "heic", "heif")
    }

    private fun naturalCompare(first: String, second: String): Int {
        var index = 0
        var secondPos = 0
        while (index < first.length && secondPos < second.length) {
            if (first[index].isDigit() && second[secondPos].isDigit()) {
                var x = index; while (x < first.length && first[x].isDigit()) x++
                var y = secondPos; while (y < second.length && second[y].isDigit()) y++
                val n1 = first.substring(index, x).trimStart('0')
                val n2 = second.substring(secondPos, y).trimStart('0')
                if (n1.length != n2.length) return n1.length - n2.length
                val c = n1.compareTo(n2)
                if (c != 0) return c
                index = x; secondPos = y
            } else {
                val c = first[index].lowercaseChar().compareTo(second[secondPos].lowercaseChar())
                if (c != 0) return c
                index++; secondPos++
            }
        }
        return (first.length - index) - (second.length - secondPos)
    }

    private fun zipBytes(index: Int): ByteArray? {
        val file = zip ?: return null
        val name = zipNames.getOrNull(index) ?: return null
        return try { file.getInputStream(file.getEntry(name)).use { it.readBytes() } } catch (_: Throwable) { null }
    }

    private fun bookOpened(book: Compress?) {
        compress = book
        val total = if (zip != null) zipNames.size else if (book == null) 0 else max(book.entryCount(), book.pathNames?.size ?: 0)
        count = total
        if (title.isNullOrEmpty()) title = shownName
        if (total == 0) {
            if (book != null && (type == ListKind.ALBUM || type == ListKind.ARCHIVE) && CompressUtilZip2.isValid(book.realPath())) needPassword = true else failed = true
        } else {
            opened = true
            startPage = startPage.coerceIn(0, total - 1)
            currentPage = startPage
        }
    }

    private fun tryPassword(password: String) {
        val book = compress ?: return
        needPassword = false
        val context = applicationContext
        lifecycleScope.launchWork(applicationContext, "ImageViewer.unlock", {
            try {
                book.password = password
                book.load()
            } catch (e: Throwable) {
                AppLog.skipped("ImageViewerActivity.tryPassword", e)
            }
        }) { bookOpened(book).also { if (count == 0) { failed = true } } }
    }

    private fun savePosition() {
        val book = compress ?: return
        val file = path
        if (!opened || type !in ListKind.ALBUM..ListKind.ARCHIVE || file.isNullOrEmpty() || bookIndex < 0) return
        val page = currentPage
        val name = title
        val total = count
        val context = applicationContext
        lifecycleScope.launchWork(context, "ImageViewer.savePosition", {
            try {
                var thumb: Bitmap? = null
                try {
                    (if (zip != null) null else book.bitmapAt(page))?.let { source ->
                        val shortSide = max(1, minOf(source.width, source.height) / MainApp.dp48)
                        thumb = ImageUtil.scaleBitmap(source.width / shortSide, source.height / shortSide, source) ?: source
                    }
                } catch (e: Throwable) {
                    AppLog.skipped("ImageViewerActivity.savePosition", e)
                }
                when (type) {
                    ListKind.ALBUM -> { val item = DbBookAlbum.addItem(context, file, name, total, page, 0, thumb); DataBookAlbum.instance(context).putItem(item) }
                    ListKind.PDF -> { val item = DbBookPdf.addItem(context, file, name, total, page, 0, thumb); DataBookPdf.instance(context).putItem(item) }
                    else -> { val item = DbBookCmp.addItem(context, file, name, total, page, 0, thumb); DataBookCmp.instance(context).putItem(item) }
                }
            } catch (e: Throwable) {
                AppLog.skipped("ImageViewerActivity.savePosition", e)
            }
        })
    }

    // ---- pages ----

    private fun decodePage(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val limit = 2 * max(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
            var sample = 1
            while (bounds.outWidth / sample > limit || bounds.outHeight / sample > limit) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().also { it.inSampleSize = sample })
        } catch (_: Throwable) {
            null
        }
    }

    private fun pageName(index: Int): String? = try { compress?.nameAt(index) } catch (_: Throwable) { null }

    private suspend fun page(index: Int): Bitmap? {
        cache[index]?.let { if (!it.isRecycled) return it }
        if (zip != null) {
            val decoded = withContext(Dispatchers.IO) { zipBytes(index)?.let { decodePage(it) } }
            if (decoded != null) cache.put(index, decoded)
            return decoded
        }
        val book = compress ?: return null
        val result = withContext(Dispatchers.IO) {
            try {
                val name = book.nameAt(index)
                if (type == WEB_IMAGES) {
                    ImageSource.load(applicationContext, name, null, referer)
                } else {
                    val bytes = book.streamFor(name)?.use { it.readBytes() }
                    if (bytes == null || bytes.isEmpty()) null else decodePage(bytes)
                }
            } catch (_: Throwable) {
                null
            }
        }
        if (result != null) cache.put(index, result)
        return result
    }

    /** [part] of page [index] in [wide] pixels, for a zoomed page; null when there is nothing sharper. */
    private suspend fun sharpPart(index: Int, part: Rect, wide: Int): SharpPart? = withContext(Dispatchers.IO) {
        val book = compress
        val width = wide.coerceIn(1, 2 * max(resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels))
        val bitmap = try {
            if (zip == null && book is CompressUtilPdf) {
                book.renderPart(index, part.left, part.top, part.right, part.bottom, width)
            } else if (type == WEB_IMAGES) {
                null
            } else {
                val bytes = if (zip != null) zipBytes(index) else book?.streamFor(book.nameAt(index))?.use { it.readBytes() }
                bytes?.let { SharpParts.ofPicture(it, part, width) }
            }
        } catch (e: Throwable) {
            AppLog.skipped("ImageViewerActivity.sharpPart", e)
            null
        }
        bitmap?.let { SharpPart(part, it) }
    }

    private suspend fun thumb(index: Int): Bitmap? {
        thumbs[index]?.let { return it }
        if (zip != null) {
            val small = withContext(Dispatchers.IO) {
                zipBytes(index)?.let { bytes ->
                    val bounds = BitmapFactory.Options().also { it.inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().also { it.inSampleSize = sample })
                }
            }
            if (small != null) thumbs.put(index, small)
            return small
        }
        val book = compress ?: return null
        val result = withContext(Dispatchers.IO) { try { book.bitmapAt(index) } catch (_: Throwable) { null } }
        if (result != null) thumbs.put(index, result)
        return result
    }

    private fun sharePage(index: Int) {
        val book = compress ?: return
        val name = (if (zip != null) zipNames.getOrNull(index) else pageName(index)) ?: return
        if (type == WEB_IMAGES) { FileNames.shareText(this, name, null); return }
        val context = applicationContext
        lifecycleScope.launchWork(context, "ImageViewer.sharePage", {
            var shared: String? = null
            try {
                (if (zip != null) zipBytes(index) else book.streamFor(name)?.use { it.readBytes() })?.let { bytes ->
                    val ext = FileNames.dataUriExt(name).takeIf { it.length in 2..4 } ?: (if (type == ListKind.PDF) "png" else "jpg")
                    val file = File(context.cacheDir, "page_${System.currentTimeMillis()}.$ext")
                    file.writeBytes(bytes)
                    shared = file.path
                }
            } catch (e: Throwable) {
                AppLog.skipped("ImageViewerActivity.sharePage", e)
            }
            shared
        }) { shared -> if (shared == null || !AppIntents.shareFile(4, this, shared, null, "image/*")) MainUtil.showToast(this, R.string.image_fail) }
    }

    // ---- screen ----

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val scope = rememberCoroutineScope()
        var bars by remember { mutableStateOf(true) }
        var menu by remember { mutableStateOf(false) }
        var brightnessSheet by remember { mutableStateOf(false) }
        var goToPage by remember { mutableStateOf(false) }
        val rtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
        val background = Color(ImageSettings.backColor.value)

        Surface(Modifier.fillMaxSize(), color = background) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val landscape = maxWidth > maxHeight
                val mode = remember(prefTick, landscape) { if (landscape) ImageSettings.viewLand.value else ImageSettings.viewPort.value }
                val reverse = remember(prefTick) { ImageSettings.reverse.value != rtlLayout }
                val tapLeft = remember(prefTick, landscape) { if (landscape) ImageSettings.landAreaLeft.value else ImageSettings.portAreaLeft.value }
                val tapRight = remember(prefTick, landscape) { if (landscape) ImageSettings.landAreaRight.value else ImageSettings.portAreaRight.value }
                val density = androidx.compose.ui.platform.LocalDensity.current

                when {
                    opened && count > 0 -> {
                        val pager = rememberPagerState(initialPage = startPage.coerceIn(0, count - 1)) { count }
                        val list = rememberLazyListState(initialFirstVisibleItemIndex = startPage.coerceIn(0, count - 1))
                        val vertical = mode == 3
                        val current = if (vertical) list.firstVisibleItemIndex else pager.currentPage
                        SideEffect { currentPage = current }

                        fun goTo(index: Int) {
                            val target = index.coerceIn(0, count - 1)
                            scope.launch { if (vertical) list.animateScrollToItem(target) else pager.animateScrollToPage(target) }
                        }
                        keyTurn = { forward ->
                            val delta = if (forward) 1 else -1
                            if (vertical) goTo(list.firstVisibleItemIndex + delta) else goTo(pager.currentPage + delta)
                            true
                        }

                        if (vertical) {
                            ScrollBook(list) { bars = !bars }
                        } else {
                            HorizontalPager(state = pager, reverseLayout = reverse, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { index ->
                                val state by pageState(index)
                                ZoomPage(
                                    index = index,
                                    bitmap = state.bitmap,
                                    done = state.done,
                                    onTap = { x, width ->
                                        val leftZone = tapLeft.toFloat()
                                        val rightZone = width - tapRight.toFloat()
                                        val leftAction = ImageSettings.tapLeft.value == 0
                                        val rightAction = ImageSettings.tapRight.value == 0
                                        // the left area goes back unless the direction is reversed
                                        when {
                                            x < leftZone && leftAction -> goTo(pager.currentPage + if (reverse) 1 else -1)
                                            x > rightZone && rightAction -> goTo(pager.currentPage + if (reverse) -1 else 1)
                                            else -> bars = !bars
                                        }
                                    },
                                )
                            }
                        }

                        // another page view (chosen, or the one for the turned phone) goes on at the same page
                        LaunchedEffect(vertical) { if (vertical) list.scrollToItem(pager.currentPage) else pager.scrollToPage(list.firstVisibleItemIndex) }

                        LaunchedEffect(Unit) {
                            snapshotFlow { currentPage }.collect { c -> for (index in intArrayOf(c + 1, c - 1)) if (index in 0 until count) page(index) }
                        }

                        Overlay(bars, current, count, ::goTo, { if (webPdf) shareWebFile() else sharePage(current) }, onPageNumber = { goToPage = true }, onMenu = { menu = true }, menuOpen = menu,
                            onMenuDismiss = { menu = false }, onBrightness = { brightnessSheet = true })
                        if (goToPage) PageDialog(count, onGo = { goToPage = false; goTo(it - 1) }, onCancel = { goToPage = false })
                    }
                    needPassword -> PasswordDialog(onOk = { tryPassword(it) }, onCancel = { finish() })
                    failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(if (webPdf) R.string.pdf_load_fail else R.string.image_fail), color = Color.White)
                        if (webPdf) {
                            TextButton(onClick = { retryWebFile() }) { Text(stringResource(R.string.retry), color = Color.White) }
                            // only the browser has the download window
                            if (callingActivity != null) TextButton(onClick = { downloadInstead() }) { Text(stringResource(R.string.download), color = Color.White) }
                        }
                        TextButton(onClick = { finish() }) { Text(stringResource(R.string.cancel), color = Color.White) }
                    }
                    else -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spinner()
                        if (webPdf) Text(loadedText, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }

        if (brightnessSheet) {
            ModalBottomSheet(onDismissRequest = { brightnessSheet = false }) {
                Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) { BrightnessControls() }
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.Overlay(
        visible: Boolean, current: Int, total: Int, goTo: (Int) -> Unit, onShare: () -> Unit, onPageNumber: () -> Unit,
        onMenu: () -> Unit, menuOpen: Boolean, onMenuDismiss: () -> Unit, onBrightness: () -> Unit,
    ) {
        EdgeBar(visible, top = true, Modifier.align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { finish() }) { Icon(Sym.ArrowBack, stringResource(R.string.navigate_up)) }
                Column(Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.go_to_page), enabled = total > 1, onClick = onPageNumber).padding(vertical = 6.dp)) {
                    Text(title ?: "", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    Text("${current + 1} / $total", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Box {
                    IconButton(onClick = onMenu) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menuOpen, onDismiss = onMenuDismiss) {
                        if (total > 1) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.go_to_page)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_find_in_page_black_24) }, onClick = { onMenuDismiss(); onPageNumber() })
                        }
                        if (webPdf) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.download)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_download_black_24) }, onClick = { onMenuDismiss(); saveWebFile() })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.brightness)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_brightness_6_black_24) }, onClick = { onMenuDismiss(); onBrightness() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_share_black_24) }, onClick = { onMenuDismiss(); onShare() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.page_view)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_fullscreen_black_24) }, onClick = {
                            onMenuDismiss()
                            ch.opumlabs.opumbrowser.ui.prefs.DialogShow.direct(this@ImageViewerActivity as android.app.Activity, onDismiss = { prefTick++ }) { host ->
                                DialogSetImage(host, object : ChangedListener { override fun onChanged() { prefTick++ } })
                            }
                        })
                        DropdownMenuItem(text = { Text(stringResource(R.string.setting)) }, leadingIcon = { ch.opumlabs.opumbrowser.ui.components.MenuIcon(R.drawable.outline_settings_black_20) }, onClick = {
                            onMenuDismiss()
                            startActivity(Intent(this@ImageViewerActivity, ImageSettingsActivity::class.java))
                        })
                    }
                }
            }
        }
        EdgeBar(visible, top = false, Modifier.align(Alignment.BottomCenter)) {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding()) {
                // follows the setting live (the settings page is opened on top of the viewer)
                val showThumb by ImageSettings.showThumb.flow.collectAsState()
                if (showThumb) {
                    val row = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
                    LaunchedEffect(current) { row.animateScrollToItem((current - 2).coerceAtLeast(0)) }
                    LazyRow(state = row, modifier = Modifier.fillMaxWidth().height(88.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(List(total) { it }) { _, index ->
                            val bmp by produceState<Bitmap?>(thumbs[index], index) { if (value == null) value = thumb(index) }
                            Box(
                                Modifier.width(64.dp).height(88.dp).padding(2.dp)
                                    .then(if (index == current) Modifier.border(2.dp, MaterialTheme.colorScheme.primary) else Modifier)
                                    .clickable { goTo(index) },
                                contentAlignment = Alignment.Center,
                            ) {
                                val bitmap = bmp
                                if (bitmap != null) Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                else Text("${index + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (total > 1) {
                    var value by remember(current) { mutableFloatStateOf(current.toFloat()) }
                    AppSlider(
                        value = value, onValueChange = { value = it }, onValueChangeFinished = { goTo(value.roundToInt()) },
                        valueRange = 0f..(total - 1).toFloat(), modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }

    /** All pages below each other; two fingers (or a double tap) zoom the whole strip, which then also moves sideways. */
    @Composable
    private fun ScrollBook(list: LazyListState, onTap: () -> Unit) {
        var zoom by remember { mutableFloatStateOf(1f) }
        var left by remember { mutableFloatStateOf(0f) } // how far the strip is moved, 0 or less
        var size by remember { mutableStateOf(IntSize.Zero) }
        val sharp = remember { mutableStateMapOf<Int, SharpPart>() }

        fun zoomAt(point: Offset, by: Float) {
            val next = (zoom * by).coerceIn(1f, 6f)
            val factor = next / zoom
            left = (point.x - (point.x - left) * factor).coerceIn(-size.width * (next - 1f), 0f)
            list.dispatchRawDelta(point.y / zoom - point.y / next)
            zoom = next
        }

        // the pages on screen once nothing moves any more
        LaunchedEffect(list) {
            snapshotFlow { listOf(zoom, left, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, size, list.layoutInfo.visibleItemsInfo.size) }.collectLatest {
                if (size.width == 0) return@collectLatest
                delay(200)
                val window = Rect(-left / zoom, 0f, (size.width - left) / zoom, size.height / zoom)
                val seen = list.layoutInfo.visibleItemsInfo.toList()
                sharp.keys.filter { key -> seen.none { it.index == key } }.forEach { sharp.remove(it) }
                for (item in seen) {
                    val shown = size.width * zoom
                    val bitmap = cache[item.index]
                    val part = SharpParts.inside(Rect(0f, item.offset.toFloat(), size.width.toFloat(), (item.offset + item.size).toFloat()), window)
                    if (bitmap == null || part == null || shown <= bitmap.width * 1.1f) { sharp.remove(item.index); continue }
                    sharpPart(item.index, part, (part.width * shown).roundToInt())?.let { sharp[item.index] = it }
                }
            }
        }

        Box(
            Modifier.fillMaxSize().clipToBounds().onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { zoomAt(it, if (zoom > 1.01f) 1f / zoom else 2.5f) },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pan = event.calculatePan()
                            if (event.changes.count { it.pressed } >= 2) {
                                zoomAt(event.calculateCentroid(), event.calculateZoom())
                                list.dispatchRawDelta(-pan.y / zoom)
                                event.changes.forEach { it.consume() }
                            }
                            // one finger scrolls the list as usual; sideways is done here
                            if (zoom > 1f && pan.x != 0f) left = (left + pan.x).coerceIn(-size.width * (zoom - 1f), 0f)
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            LazyColumn(
                state = list,
                // laid out in as much height as the zoomed strip shows, so its end can be reached
                modifier = Modifier.layout { measurable, limits ->
                    val placed = measurable.measure(limits.copy(minHeight = 0, maxHeight = (limits.maxHeight / zoom).roundToInt()))
                    layout(limits.maxWidth, limits.maxHeight) { placed.place(0, 0) }
                }.graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = zoom
                    scaleY = zoom
                    translationX = left
                },
            ) {
                itemsIndexed(List(count) { it }) { _, index ->
                    val state by pageState(index)
                    val loaded = state.bitmap
                    if (loaded != null) {
                        Image(
                            loaded.asImageBitmap(), null, contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth().drawWithContent {
                                drawContent()
                                sharp[index]?.let { with(SharpParts) { drawSharp(it, Rect(Offset.Zero, this@drawWithContent.size)) } }
                            },
                        )
                    } else {
                        Box(Modifier.fillMaxWidth().aspectRatio(0.7f), contentAlignment = Alignment.Center) { PageFailedOrLoading(state.done) }
                    }
                }
            }
        }
    }

    @Composable
    private fun ZoomPage(index: Int, bitmap: Bitmap?, done: Boolean, onTap: (Float, Int) -> Unit) {
        var zoom by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var size by remember { mutableStateOf(IntSize.Zero) }
        var sharp by remember(bitmap) { mutableStateOf<SharpPart?>(null) }

        fun zoomAt(point: Offset, by: Float, pan: Offset = Offset.Zero) {
            val next = (zoom * by).coerceIn(1f, 8f)
            val centre = point - Offset(size.width / 2f, size.height / 2f)
            val moved = centre - (centre - offset) * (next / zoom) + pan
            val limitX = size.width * (next - 1f) / 2f
            val limitY = size.height * (next - 1f) / 2f
            offset = Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY))
            zoom = next
        }

        LaunchedEffect(zoom, offset, size, bitmap) {
            if (bitmap == null || size.width == 0) return@LaunchedEffect
            delay(200)
            val space = Size(size.width.toFloat(), size.height.toFloat())
            val page = SharpParts.fitted(bitmap.width, bitmap.height, space)
            val shown = page.width * zoom
            // the window in the page's own (unzoomed) coordinates
            val middle = Offset(space.width / 2, space.height / 2)
            val window = Rect(middle - (middle + offset) / zoom, space / zoom)
            val part = SharpParts.inside(page, window)
            sharp = if (part == null || shown <= bitmap.width * 1.1f) null else sharpPart(index, part, (part.width * shown).roundToInt())
        }

        Box(
            Modifier.fillMaxSize().onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTap(it.x, size.width) },
                        onDoubleTap = { zoomAt(it, if (zoom > 1.01f) 1f / zoom else 2.5f) },
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed >= 2 || (pressed == 1 && zoom > 1.01f)) {
                                val by = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (by != 1f || pan != Offset.Zero) {
                                    zoomAt(event.calculateCentroid(), by, pan)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoom <= 1.01f) { zoom = 1f; offset = Offset.Zero }
                    }
                }
                .graphicsLayer {
                    scaleX = zoom; scaleY = zoom
                    translationX = offset.x
                    translationY = offset.y
                },
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(), null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        sharp?.let { with(SharpParts) { drawSharp(it, fitted(bitmap.width, bitmap.height, this@drawWithContent.size)) } }
                    },
                )
            } else {
                PageFailedOrLoading(done)
            }
        }
    }

    /** Asks for a page number. */
    @Composable
    private fun PageDialog(total: Int, onGo: (Int) -> Unit, onCancel: () -> Unit) {
        var text by remember { mutableStateOf("") }
        val number = text.toIntOrNull()?.takeIf { it in 1..total }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
            onDismissRequest = onCancel,
            title = { Text(stringResource(R.string.go_to_page)) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it.filter(Char::isDigit).take(6) }, singleLine = true,
                    placeholder = { Text("1 – $total") }, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { number?.let(onGo) }),
                )
            },
            confirmButton = { TextButton(onClick = { number?.let(onGo) }, enabled = number != null) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        )
    }

    /** One page's picture; [done] tells "could not be decoded" (e.g. an SVG) apart from "still loading". */
    private class PageState(val bitmap: Bitmap?, val done: Boolean)

    @Composable
    private fun pageState(index: Int) = produceState(cache[index].let { PageState(it, it != null) }, index) {
        if (value.bitmap == null) value = PageState(page(index), true)
    }

    @Composable
    private fun PageFailedOrLoading(done: Boolean) {
        if (done) Text(stringResource(R.string.image_fail), color = Color.White.copy(alpha = 0.7f))
        else Spinner()
    }

    @Composable
    private fun PasswordDialog(onOk: (String) -> Unit, onCancel: () -> Unit) {
        var password by remember { mutableStateOf("") }
        ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
            onDismissRequest = onCancel,
            title = { Text(stringResource(R.string.password)) },
            text = { ch.opumlabs.opumbrowser.ui.components.AppPasswordField(value = password, onValueChange = { password = it }) },
            confirmButton = { TextButton(onClick = { onOk(password) }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
        )
    }

    @Composable
    private fun BrightnessControls() {
        var user by remember { mutableStateOf(ImageSettings.userBrightness.value) }
        var value by remember { mutableFloatStateOf(ImageSettings.brightness.value.toFloat()) }
        fun store() {
            ImageSettings.edit(applicationContext) {
                set(ImageSettings.userBrightness, user)
                set(ImageSettings.brightness, value.roundToInt())
            }
            ScreenUtil.applyWindowBrightness(window, ImageSettings.brightness.value, ImageSettings.userBrightness.value)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.user_defined), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = user, onCheckedChange = { user = it; store() })
        }
        Text(stringResource(R.string.brightness) + ": ${value.roundToInt()}%", Modifier.padding(top = 8.dp))
        AppSlider(value = value, onValueChange = { value = it; if (user) store() }, valueRange = 0f..100f, enabled = user, modifier = Modifier.alpha(if (user) 1f else 0.5f))
        Text(stringResource(R.string.bright_info), style = MaterialTheme.typography.bodySmall)
    }

    companion object {
        /** The page a book given by its address starts at. */
        const val EXTRA_START = "EXTRA_START"

        /** `EXTRA_TYPE` for the pictures of a web page (the book kinds are [ListKind.ALBUM], [ListKind.PDF] and [ListKind.ARCHIVE]). */
        const val WEB_IMAGES = 12
    }
}
