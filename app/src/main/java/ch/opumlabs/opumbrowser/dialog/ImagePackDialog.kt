package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.drawable.PictureDrawable
import android.view.View
import android.webkit.URLUtil
import android.widget.ImageView.ScaleType
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R as AppR
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.down.DownSaveZip.saveAll
import ch.opumlabs.opumbrowser.main.JarBridge
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownZipListener
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.view.anyListener
import ch.opumlabs.opumbrowser.web.WebViewActivity
import net.lingala.zip4j.core.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.progress.ProgressMonitor
import java.io.File
import java.util.Locale
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Packs the selected gallery images into one archive ([imageUrls], page title [pageTitle], [referer]): header with an
 * icon and the title, the image count, the file name (title + [packExt]) and the save location. Create first downloads
 * every image ("Verify image": Total n / m, a bar, the not-loaded count), then shows Total / Fail / Success (Retry for
 * the failed ones, or Create anyway), then packs them (zip4j, with progress) and shows the result; List opens the
 * archive list. "No image" when nothing could be loaded.
 *
 * [DialogDownZip] saves a plain zip, [DialogCreateAlbum] an album (an encrypted zip with its icon as the first entry);
 * they supply what differs through the members below.
 */
@Suppress("deprecation")
abstract class ImagePackDialog(
    webViewActivity: WebViewActivity?,
    pageTitle: String?,
    imageUrls: ArrayList<String?>?,
    referer: String?,
    applyListener: DialogApplyListener?,
) : ComposeBottomDialog(webViewActivity) {

    // ---- what the two kinds supply

    /** File extension, with the dot. */
    protected abstract val packExt: String

    /** "Create zip" / "Create album": the main button and the pack step's title. */
    protected abstract val createRes: Int

    /** Name used when the page has no title, and the title length kept. */
    protected abstract val fallbackName: String
    protected abstract val nameLimit: Int

    /** The archive list ([ch.opumlabs.opumbrowser.ui.lists.AlbumListActivity] type) and where it starts. */
    protected abstract val listType: Int
    protected abstract fun rememberListPath(path: String?)

    /** The app's list of saved archives. */
    protected abstract fun addToList(context: Context?, uriItem: UriItem)
    protected abstract fun removeFromList(context: Context?, uri: String?)

    /** Extra zip settings (the album encrypts). */
    protected open fun configure(parameters: ZipParameters) {}

    /** A file packed first but not counted as an image (the album icon); null for none. Runs in the background. */
    protected open fun extraEntry(files: List<String?>): String? = null

    /** The header icon; the default shows the first image. */
    @Composable
    protected open fun HeaderIcon() {
        HeaderImage(Modifier.size(40.dp))
    }

    /** Called once the header image view exists. */
    protected open fun onHeaderReady() {
        loadHeaderImage(imageUrls?.firstOrNull())
    }

    // ---- state

    /** Stand-in for one line of the sheet: text (string or resource), colour, visibility, activated / enabled. */
    inner class UiNode(visible: Boolean = true) {
        var shown by mutableStateOf(visible)
        var textValue by mutableStateOf<String?>(null)
        var textRes by mutableIntStateOf(0)
        var color by mutableIntStateOf(0)
        var active by mutableStateOf(false)
        var enabledState by mutableStateOf(true)
        var cover by mutableStateOf(false)
        fun setText(text: CharSequence?) { textValue = text?.toString(); textRes = 0 }
        fun setText(res: Int) { textRes = res; textValue = null }
        fun setTextColor(newColor: Int) { color = newColor }
        fun post(r: Runnable): Boolean = ui.post(r)

        @Composable
        fun str(): String = if (textRes != 0) stringResource(textRes) else textValue ?: ""
    }

    class UiBar {
        var max by mutableIntStateOf(1)
        var progress by mutableFloatStateOf(0f)
    }

    protected val ui = android.os.Handler(android.os.Looper.getMainLooper())

    var hostActivity: WebViewActivity? = webViewActivity
    var appCtx: Context? = context
    var applyListener: DialogApplyListener? = applyListener
    var pageTitle: String? = pageTitle
    var imageUrls: ArrayList<String?>? = imageUrls
    var referer: String? = referer

    /** Form (count, name, location). */
    val formShown: UiNode = UiNode()
    /** Progress / result area. */
    val scrollNode: UiNode = UiNode(false)
    /** Progress of the running step (verify / pack). */
    val resultNode: UiNode = UiNode(false)
    val sectionNode: UiNode = UiNode()
    val totalText: UiNode = UiNode()
    val progressBar: UiBar = UiBar()
    val statusText: UiNode = UiNode()
    /** Verify result. */
    val progressNode: UiNode = UiNode(false)
    val checkTotalText: UiNode = UiNode()
    val checkFailText: UiNode = UiNode()
    val checkSuccessText: UiNode = UiNode()
    /** "No image". */
    val checkNode: UiNode = UiNode(false)
    /** Pack result. */
    val actionsNode: UiNode = UiNode(false)
    val zipTotalText: UiNode = UiNode()
    val zipFailText: UiNode = UiNode()
    val zipSuccessText: UiNode = UiNode()
    /** Main button (activated = cancel / close). */
    val messageText: UiNode = UiNode()
    /** Second button (Retry). */
    val retryButton: UiNode = UiNode(false)
    /** Busy cover while cancelling. */
    val rootNode: UiNode = UiNode()

    private var name by mutableStateOf("")
    private var folderLabel by mutableStateOf<String?>(null)
    private var folderMenu by mutableStateOf(false)
    private var baseName: String? = null
    private var cleanName: String? = null
    private var nameEdited = false
    private var folderList: ArrayList<String?>? = null
    private var folderText: String? = null

    /** File name of the archive without the extension. */
    var packName: String? = null
    var tempUri: String? = null
    var lastImage: String? = null
    var cacheDir: String? = null
    var checking = false
    var creating = false
    private var checkStopped = false
    var validImages: ArrayList<ChildItem?>? = null
    var zipFiles: ArrayList<String?>? = null
    var imageTotal = 0
    var imageDone = 0
    var failCount = 0
    /** The packed extra entry (see [extraEntry]); kept for a retry. */
    private var extraPath: String? = null
    /** The first progress report belongs to [extraPath]: not counted. */
    private var skipFirstDone = false
    private var zipJob: Job? = null
    var zipMonitor: ProgressMonitor? = null
    var zipRemaining = 0
    var zipDone = 0
    var zipCount = 0
    var zipFailed = false

    var headerImage: MyRoundImage? = null
    var glide: GlideRequests? = null
    private val headerListener: RequestListener<Any?> = HeaderLoadListener()
    private val svgListener: RequestListener<Any?> = SvgLoadListener()
    private val zipListener: CompressListener = PackProgress()



    /** Subclasses call this at the end of their init (after their own fields are set). */
    protected fun start() {
        messageText.setText(createRes)
        retryButton.setText(AppR.string.retry)
        runInBackground {
            val ctx = appCtx ?: return@runInBackground
            val suggested = FileNames.safeTitleFileName(nameLimit, pageTitle, fallbackName)
            val list = MainUri.externalVolumes(ctx)
            PrefPath.picked = MainUri.findChild(ctx, PrefPath.picked, list)
            val label = MainUri.displayPath(ctx, MainUri.storageVolume())
            ui.post {
                if (appCtx == null) return@post
                folderList = list
                folderText = label
                applyName(suggested)
                build()
            }
        }
    }

    // ---- colours

    protected val normalColor: Int get() = if (AppState.darkUi) 0xFFFAFAFA.toInt() else 0xFF000000.toInt()
    protected val accentColor: Int get() = if (AppState.darkUi) 0xFFFAFAFA.toInt() else 0xFF1E66C8.toInt()
    protected val failColor: Int = 0xFFF44336.toInt()

    // ---- sheet

    private fun build() {
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderIcon()
                Text(
                    pageTitle ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (formShown.shown) Form()
                if (scrollNode.shown) {
                    if (progressNode.shown) {
                        Section(stringResource(AppR.string.verify_image))
                        Line(stringResource(AppR.string.total), checkTotalText.str())
                        Line(stringResource(AppR.string.fail), checkFailText.str(), red = checkFailText.color == failColor)
                        Line(stringResource(AppR.string.success), checkSuccessText.str())
                    }
                    if (checkNode.shown) {
                        Text(
                            stringResource(AppR.string.no_image), color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                    if (actionsNode.shown) {
                        Section(stringResource(createRes))
                        Line(stringResource(AppR.string.total), zipTotalText.str())
                        Line(stringResource(AppR.string.fail), zipFailText.str(), red = zipFailText.color == failColor)
                        Line(stringResource(AppR.string.success), zipSuccessText.str())
                    }
                    if (resultNode.shown) {
                        Section(sectionNode.str())
                        Line(stringResource(AppR.string.total), totalText.str())
                        val bar = progressBar
                        LinearProgressIndicator(
                            progress = { (bar.progress / bar.max.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        )
                        Line(stringResource(AppR.string.fail), statusText.str(), red = statusText.color == failColor)
                    }
                }
            }
            if (rootNode.cover) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                if (retryButton.shown) {
                    TextButton(onClick = { onRetry() }) { Text(retryButton.str()) }
                }
                TextButton(onClick = { onMainButton() }, enabled = messageText.enabledState) { Text(messageText.str()) }
            }
        }
        show()
    }

    /** The round header image (shared by the plain and the album header). */
    @Composable
    protected fun HeaderImage(modifier: Modifier) {
        AndroidView(
            factory = { ctx ->
                MyRoundImage(ctx).also {
                    it.setScaleType(ScaleType.CENTER_CROP)
                    it.setCircleRadius(MainApp.dp40 / 2.0f)
                    headerImage = it
                    ui.post { onHeaderReady() }
                }
            },
            modifier = modifier,
        )
    }

    @Composable
    private fun Form() {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(AppR.string.image), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text((imageUrls?.size ?: 0).toString(), style = MaterialTheme.typography.bodyLarge)
        }
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                if (!nameEdited && !MainUtil.sameObject(cleanName, it)) nameEdited = true
            },
            label = { Text(stringResource(AppR.string.name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!creating) createPack() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Box {
            ListItem(
                headlineContent = { Text(stringResource(AppR.string.down_location)) },
                supportingContent = {
                    val label = folderLabel
                    if (label == null) {
                        Text(stringResource(AppR.string.folder_not_selected), color = MaterialTheme.colorScheme.error)
                    } else {
                        Text(label, maxLines = 2)
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable { openFolders() }.padding(horizontal = 8.dp),
            )
            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = folderMenu, onDismiss = { folderMenu = false }) {
                val ctx = appCtx
                folderList?.forEach { any ->
                    val path = any
                    DropdownMenuItem(
                        text = { Text(if (ctx == null) "" else MainUri.volumeLabel(ctx, path)) },
                        onClick = { folderMenu = false; setFolder(path) },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(AppR.string.direct_select)) },
                    onClick = { folderMenu = false; AppIntents.pickTreeFolder(hostActivity, MainUri.storageVolume()) },
                )
            }
        }
    }

    @Composable
    private fun Section(title: String) {
        Text(
            title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp),
        )
    }

    @Composable
    private fun Line(label: String, value: String, red: Boolean = false) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                value, style = MaterialTheme.typography.bodyLarge,
                color = if (red) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    // ---- name and location

    private fun openFolders() {
        if (folderList.isNullOrEmpty()) {
            AppIntents.pickTreeFolder(hostActivity, MainUri.storageVolume())
            return
        }
        folderMenu = true
    }

    private fun setFolder(picked: String?) {
        if (picked.isNullOrEmpty() || picked == PrefPath.picked) return
        PrefPath.picked = picked
        runInBackground { refreshFolder() }
    }

    /** Stores the chosen folder and refreshes the location label and the name (background). */
    private fun refreshFolder() {
        val ctx = appCtx ?: return
        val volume = MainUri.storageVolume()
        PrefSet.putDownUri(ctx, volume)
        folderText = MainUri.displayPath(ctx, volume)
        ui.post { applyName(null) }
    }

    /** Suggested file name (shown without [packExt] while a folder is chosen); the location label. */
    fun applyName(newBaseName: String?) {
        if (appCtx == null) return
        if (!newBaseName.isNullOrEmpty()) baseName = newBaseName
        val cleaned = FileNames.safeFileName(if (nameEdited) name.trim() else baseName)
        if (MainUri.storageVolume().isNullOrEmpty()) {
            cleanName = cleaned
            name = cleaned ?: ""
            folderLabel = null
            return
        }
        folderLabel = folderText
        if (cleaned.isNullOrEmpty()) {
            cleanName = cleaned
            name = cleaned ?: ""
            return
        }
        val withoutExt = FileNames.stripExtension(FileNames.replaceExt(cleaned, packExt))
        cleanName = withoutExt
        name = withoutExt ?: ""
    }

    /** Create: checks the name, then starts verifying the images. */
    fun createPack() {
        val ctx = appCtx ?: return
        if (MainUri.storageVolume().isNullOrEmpty()) {
            MainUtil.showToast(ctx, AppR.string.select_dir)
            return
        }
        val cleaned = name.trim { it <= ' ' }
        if (cleaned.isEmpty()) {
            MainUtil.showToast(ctx, AppR.string.input_name)
            return
        }
        if (cleaned.toByteArray().size > 200) {
            MainUtil.showToast(ctx, AppR.string.long_name)
            return
        }
        val full = FileNames.replaceExt(cleaned, packExt)
        if (full.isNullOrEmpty()) {
            MainUtil.showToast(ctx, AppR.string.input_name)
            return
        }
        currentFocus?.let { ScreenUtil.closeKeyboard(ctx, it) }
        packName = FileNames.stripExtension(FileNames.safeFileName(full))
        ui.post { verify(false) }
        applyListener?.onApply()
    }

    // ---- buttons

    private fun onMainButton() {
        if (messageText.active) {
            finishCheck()
            return
        }
        if (creating) return
        creating = true
        messageText.post {
            if (hostActivity != null) {
                when {
                    zipFailed -> openList()
                    zipFiles.isNullOrEmpty() -> if (validImages.isNullOrEmpty()) createPack() else verify(false)
                    else -> {
                        cancelZip()
                        startZip()
                    }
                }
            }
            creating = false
        }
    }

    /** Retry: the failed images again, or the pack step again. */
    private fun onRetry() {
        if (!validImages.isNullOrEmpty()) {
            messageText.post { verify(true) }
            return
        }
        if (zipFiles.isNullOrEmpty()) return
        cancelZip()
        messageText.post { startZip() }
    }

    /** The archive list, opened at the archive just made. */
    private fun openList() {
        rememberListPath(lastImage)
        val intent = Intent(appCtx, ch.opumlabs.opumbrowser.ui.lists.AlbumListActivity::class.java)
        intent.putExtra(Extras.KIND, listType)
        hostActivity?.startActivity(intent)
        dismiss()
    }

    fun finishCheck() {
        checking = false
        if (!zipJob.running) {
            dismiss()
            return
        }
        rootNode.cover = true
        messageText.enabledState = false
        messageText.active = true
        messageText.setText(AppR.string.canceling)
        messageText.setTextColor(if (AppState.darkUi) 0xFF808080.toInt() else 0xFFDADADA.toInt())
        cancelZip()
    }

    /** Resets the sheet to its plain state (no progress, Cancel button). */
    fun showForm() {
        setCanceledOnTouchOutside(true)
        formShown.shown = false
        scrollNode.shown = false
        progressNode.shown = false
        actionsNode.shown = false
        resultNode.shown = false
        retryButton.shown = false
        messageText.active = true
        messageText.setText(AppR.string.cancel)
        messageText.setTextColor(normalColor)
    }

    // ---- verify: download every image into the cache

    /** Starts (or, with [retryFailed], repeats for the failed ones) the image download. */
    private fun verify(retryFailed: Boolean) {
        val known = validImages
        imageTotal = if (known.isNullOrEmpty()) imageUrls?.size ?: imageTotal else known.size
        checking = true
        imageDone = 0
        failCount = 0
        zipFiles = null
        showForm()
        setCanceledOnTouchOutside(false)
        scrollNode.shown = true
        resultNode.shown = true
        sectionNode.setText(AppR.string.verify_image)
        totalText.setText(TextFormat.countLabel(0, imageTotal))
        progressBar.max = imageTotal
        progressBar.progress = 0.0f
        statusText.setText("0")
        statusText.setTextColor(normalColor)
        if (known.isNullOrEmpty()) {
            runInBackground {
                buildDownloadList()
                startCheck(validImages, retryFailed)
            }
        } else {
            startCheck(known, retryFailed)
        }
    }

    /** One download item per image: cache file `<name>_<n>.<ext>` (background). */
    private fun buildDownloadList() {
        val urls = imageUrls ?: return
        val cachePath = FileNames.newCacheFilePath(appCtx)
        cacheDir = cachePath
        if (cachePath.isNullOrEmpty()) return
        val namePrefix = "$cachePath/${packName}_"
        val paddedSign = TextFormat.zeroPadFormat(TextFormat.signOf(urls.size))
        val items = ArrayList<ChildItem?>()
        for ((i, url) in urls.withIndex()) {
            if (imageUrls == null) return
            val number = i + 1
            val fileName = StringBuilder(namePrefix)
            if (paddedSign.isNullOrEmpty()) fileName.append(number) else fileName.append(String.format(Locale.US, paddedSign, number))
            val fileExt = FileNames.fileExtOf(url, false)
            if (!fileExt.isNullOrEmpty()) fileName.append(".").append(fileExt)
            val childItem = ChildItem()
            childItem.url = url
            childItem.referer = referer
            childItem.path = fileName.toString()
            items.add(childItem)
        }
        validImages = items
        File(cachePath).mkdir()
    }

    private fun startCheck(items: ArrayList<ChildItem?>?, retryFailed: Boolean) {
        if (items.isNullOrEmpty()) return
        val size = items.size
        val batchSize = if (retryFailed) 1 else 10
        val batchEnd = if (batchSize > size) size else batchSize
        var batches = size / batchEnd
        if (size % batchEnd != 0) batches++
        val listener = VerifyProgress()
        if (retryFailed) {
            for (any in items) {
                if (!checking) return
                val childItem = any
                if (childItem != null && childItem.status != DownStatus.DONE) childItem.status = DownStatus.RUNNING
            }
        }
        var index = 0
        while (index < batchEnd && checking) {
            val start = index
            runInBackground { saveAll(appCtx, items, batches, start, batchEnd, listener) }
            index++
        }
    }

    /** Download progress of [startCheck]: counts done / failed, then shows the verify result. */
    private inner class VerifyProgress : DownZipListener {
        override fun uiHandler(): android.os.Handler = ui

        override val isRunning: Boolean
            get() = checking

        override fun onSaved(saved: ArrayList<ChildItem?>?) {
            val items = saved ?: return
            var done = 0
            var failed = 0
            for (childItem in items) {
                if (!checking) return
                if (childItem == null || childItem.status == DownStatus.FAILED) {
                    done++
                    failed++
                } else if (childItem.status == DownStatus.DONE) {
                    done++
                }
            }
            imageDone = done
            failCount = failed
            if (imageTotal < 0) imageTotal = 0
            if (done > imageTotal) imageDone = imageTotal
            if (failed > imageTotal) failCount = imageTotal
            if (done < items.size) {
                if (checkStopped) return
                checkStopped = true
                totalText.post { showVerifyProgress() }
                return
            }
            if (!checking) return
            checking = false
            if (imageTotal > failCount) {
                val files = ArrayList<String?>()
                for (childItem in items) {
                    if (childItem != null && childItem.status == DownStatus.DONE) files.add(childItem.path)
                }
                if (files.isNotEmpty()) {
                    if (extraPath.isNullOrEmpty()) extraPath = extraEntry(files)
                    extraPath?.let { files.add(0, it) }
                }
                zipFiles = files
            }
            totalText.post { showVerifyResult() }
        }
    }

    private fun showVerifyProgress() {
        if (checking) {
            totalText.setText(TextFormat.countLabel(imageDone, imageTotal))
            progressBar.progress = imageDone.toFloat()
            showFailCount(statusText, failCount)
        }
        checkStopped = false
    }

    /** "Not loaded  n" in red, or a plain 0. */
    private fun showFailCount(node: UiNode, count: Int) {
        if (count > 0) {
            val ctx = appCtx ?: return
            node.setText(ctx.getString(AppR.string.not_loaded) + "    " + count)
            node.setTextColor(failColor)
        } else {
            node.setText("0")
            node.setTextColor(normalColor)
        }
    }

    private fun showVerifyResult() {
        showForm()
        scrollNode.shown = true
        progressNode.shown = true
        val packed = zipFiles?.size ?: 0
        val loaded = if (extraPath != null && packed > 0) packed - 1 else packed
        checkTotalText.setText(imageTotal.toString())
        checkSuccessText.setText(loaded.toString())
        showFailCount(checkFailText, failCount)
        if (failCount > 0) {
            messageText.active = false
            messageText.setTextColor(accentColor)
            if (loaded == 0) {
                messageText.setText(AppR.string.retry)
            } else {
                messageText.setText(createRes)
                retryButton.shown = true
            }
            return
        }
        if (loaded == 0) {
            messageText.active = true
            messageText.setText(AppR.string.close)
            messageText.setTextColor(normalColor)
            checkNode.shown = true
            return
        }
        if (zipFiles.isNullOrEmpty()) return
        cancelZip()
        messageText.post { startZip() }
    }

    // ---- pack

    /** Packs [zipFiles] in the background, then shows the result; a cancel or failure closes the dialog. */
    private fun startZip() {
        val items = zipFiles
        if (!items.isNullOrEmpty()) beginPack(items.size)
        zipJob = taskScope.launch {
            val ok = try {
                if (items.isNullOrEmpty()) false else offMain(appCtx, "ImagePackDialog.pack") { pack(items) }
            } catch (e: CancellationException) {
                zipMonitor = null
                if (isShowing) dismiss()
                throw e
            }
            showPackResult(ok)
        }
    }

    fun cancelZip() {
        zipMonitor?.cancelAllTasks()
        zipJob?.cancel()
    }

    /** Called before packing starts: resets the counters and shows the pack progress. */
    private fun beginPack(count: Int) {
        zipRemaining = count
        skipFirstDone = !extraPath.isNullOrEmpty()
        if (skipFirstDone) zipRemaining--
        zipFailed = false
        zipDone = 0
        zipCount = 0
        zipMonitor = null
        validImages = null
        showForm()
        setCanceledOnTouchOutside(false)
        scrollNode.shown = true
        progressNode.shown = true
        resultNode.shown = true
        sectionNode.setText(createRes)
        totalText.setText(TextFormat.countLabel(0, zipRemaining))
        progressBar.max = zipRemaining
        progressBar.progress = 0.0f
        statusText.setText("0")
        statusText.setTextColor(normalColor)
    }

    /** Packs [items] into a cache file, then moves it to the chosen folder and lists it (background). */
    private fun pack(items: ArrayList<String?>): Boolean {
        val ctx = appCtx
        if (!tempUri.isNullOrEmpty()) {
            StreamUtil.deleteUri(ctx, tempUri)
            removeFromList(ctx, tempUri)
        }
        val files = ArrayList<File>()
        for (pathText in items) {
            if (!zipJob.running || pathText == null) return false
            files.add(File(pathText))
        }
        val path = cacheDir + "/" + System.currentTimeMillis()
        StreamUtil.deleteUri(ctx, path)
        try {
            val zipFile = ZipFile(path)
            zipFile.setFileNameCharset(MainConst.defaultCharset)
            zipMonitor = zipFile.progressMonitor
            val parameters = ZipParameters()
            JarBridge.zipListener(parameters, zipListener)
            parameters.compressionMethod = 8
            parameters.compressionLevel = 5
            configure(parameters)
            zipFile.addFiles(files, parameters)
        } catch (e: Exception) {
            AppLog.skipped("ImagePackDialog.pack", e)
        }
        val monitor = zipMonitor
        zipListener.onDone(null, monitor != null && monitor.result != 2)
        tempUri = null
        val uriItem = MainUri.createUri(ctx, MainUri.storageVolume(), null, packName + packExt) ?: return false
        tempUri = uriItem.uriString
        val moved = StreamUtil.moveFileOrUri(ctx, path, uriItem.uriString)
        if (moved) {
            addToList(ctx, uriItem)
            lastImage = uriItem.uriString
        }
        return moved
    }

    /** Shows the pack result: Total / Fail / Success, then List or Retry. */
    private fun showPackResult(ok: Boolean) {
        if (!ok) zipCount = zipRemaining
        zipMonitor = null
        if (actionsNode.shown) return
        showForm()
        scrollNode.shown = true
        progressNode.shown = true
        actionsNode.shown = true
        val success = (zipRemaining - zipCount).coerceAtLeast(0)
        zipTotalText.setText(zipRemaining.toString())
        zipFailText.setText(zipCount.toString())
        zipSuccessText.setText(success.toString())
        messageText.active = false
        messageText.setTextColor(accentColor)
        if (zipCount <= 0) {
            zipFailed = true
            zipFailText.setTextColor(normalColor)
            messageText.setText(AppR.string.list)
            return
        }
        zipFailText.setTextColor(failColor)
        if (success == 0) {
            messageText.setText(AppR.string.retry)
            return
        }
        zipFailed = true
        messageText.setText(AppR.string.list)
        retryButton.shown = true
    }

    /** zip4j progress: one call per packed file. */
    private inner class PackProgress : CompressListener {
        override fun onDone(path: String?, isOk: Boolean) {
            if (skipFirstDone) {
                skipFirstDone = false
                return
            }
            zipDone = (zipDone + 1).coerceAtMost(zipRemaining)
            if (!isOk) zipCount = (zipCount + 1).coerceAtMost(zipRemaining)
            totalText.post {
                if (!zipJob.running) return@post
                totalText.setText(TextFormat.countLabel(zipDone, zipRemaining))
                progressBar.progress = zipDone.toFloat()
                if (zipCount > 0) {
                    statusText.setText(zipCount.toString())
                    statusText.setTextColor(failColor)
                } else {
                    statusText.setText("0")
                    statusText.setTextColor(normalColor)
                }
            }
        }

        override fun onProgress(entryName: String?, total: Long, done: Long) {}

        override val isCancelled: Boolean
            get() = !zipJob.running

        override fun onEntry(entryName: String?) {}
    }

    // ---- header image

    /** Loads [path] (a page image or a file) into the header image; SVGs through the picture decoder. */
    protected fun loadHeaderImage(path: String?) {
        val image = headerImage ?: return
        if (path.isNullOrEmpty()) return
        image.showIcon(0xFFF8F8F8.toInt(), AppR.drawable.outline_image_black_24)
        val svg = isSvgName(FileNames.guessDownloadName(path, null, null, true))
        runInBackground {
            val activity = hostActivity ?: return@runInBackground
            if (glide == null) glide = GlideApp.with(activity)
            ui.post {
                val requests = glide ?: return@post
                val target = headerImage ?: return@post
                val model: Any? = if (URLUtil.isNetworkUrl(path)) UrlHeaders.glideUrlFor(appCtx, path, referer) else path
                if (svg) {
                    requests.`as`(PictureDrawable::class.java).load(model).anyListener(svgListener).into(target)
                } else {
                    requests.load(model).diskCacheStrategy(DiskCacheStrategy.NONE).anyListener(headerListener).into(target)
                }
            }
        }
    }

    private inner class HeaderLoadListener : RequestListener<Any?> {
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            headerImage?.showIcon(0xFFF8F8F8.toInt(), AppR.drawable.outline_image_black_24)
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean = false
    }

    /** SVGs draw in software. */
    private inner class SvgLoadListener : RequestListener<Any?> {
        override fun onLoadFailed(glideException: GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<Any?>, isFirstResource: Boolean): Boolean {
            val image = headerImage ?: return true
            image.setLayerType(View.LAYER_TYPE_NONE, null)
            image.showIcon(0xFFF8F8F8.toInt(), AppR.drawable.outline_image_black_24)
            return true
        }

        override fun onResourceReady(resource: Any?, model: Any, target: com.bumptech.glide.request.target.Target<Any?>?, dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean): Boolean {
            headerImage?.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            return false
        }
    }

    // ---- results from the host activity

    /** The folder picker result; true when handled. Subclasses add their own requests. */
    open fun onActivityResultCode(requestCode: Int, resultCode: Int, intent: Intent?): Boolean {
        if (requestCode != RequestCode.SAVE_LOCATION) return false
        if (resultCode == Activity.RESULT_OK && intent != null) {
            val data = intent.data
            val treeUri = if (data == null) null else MainUri.treeDocUri(data)
            if (treeUri.isNullOrEmpty()) {
                MainUtil.showToast(appCtx, AppR.string.invalid_path)
                return true
            }
            if (treeUri != PrefPath.picked) {
                PrefPath.picked = treeUri
                runInBackground { refreshFolder() }
            }
            AppIntents.keepUriPermission(appCtx, data)
        }
        return true
    }

    // ---- closing

    override fun cancel() {
        finishCheck()
    }

    override fun canCancelFromScrim(): Boolean = !checking && !zipJob.running

    override fun dismiss() {
        if (appCtx == null) {
            super.dismiss()
            return
        }
        checking = false
        cancelZip()
        cacheDir = null
        val image = headerImage
        if (image != null) glide?.clear(image)
        glide = null
        headerImage?.release()
        headerImage = null
        hostActivity = null
        appCtx = null
        applyListener = null
        imageUrls = null
        validImages = null
        zipFiles = null
        zipMonitor = null
        folderList = null
        super.dismiss()
    }
}
