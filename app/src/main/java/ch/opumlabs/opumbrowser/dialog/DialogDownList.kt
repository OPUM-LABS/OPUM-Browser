package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.app.Activity
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.Intent
import android.graphics.drawable.PictureDrawable
import android.webkit.URLUtil
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.load.engine.DiskCacheStrategy
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSvgName
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.treeDocUri
import ch.opumlabs.opumbrowser.main.MainUri.displayPath
import ch.opumlabs.opumbrowser.main.MainUri.findChild
import ch.opumlabs.opumbrowser.main.MainUri.externalVolumes
import ch.opumlabs.opumbrowser.main.MainUri.isContentUri
import ch.opumlabs.opumbrowser.main.MainUriDoc
import ch.opumlabs.opumbrowser.main.TextFormat.datePattern
import ch.opumlabs.opumbrowser.main.TextFormat.timestampName
import ch.opumlabs.opumbrowser.main.AppIntents.pickTreeFolder
import ch.opumlabs.opumbrowser.main.FileNames.uniqueName
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.main.FileNames.fileExtFromName
import ch.opumlabs.opumbrowser.main.TextFormat.trimSpaceDash
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.AppIntents.keepUriPermission
import ch.opumlabs.opumbrowser.main.TextFormat.zeroPadFormat
import ch.opumlabs.opumbrowser.main.TextFormat.signOf
import ch.opumlabs.opumbrowser.pref.PrefPath
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.pref.PrefSet.putDownUri
import ch.opumlabs.opumbrowser.view.GlideApp
import ch.opumlabs.opumbrowser.view.GlideRequest
import ch.opumlabs.opumbrowser.view.GlideRequests
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.net.URLDecoder
import java.util.Locale
import java.util.regex.Pattern
import android.widget.ImageView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import androidx.webkit.URLUtilCompat
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Download the selected images of a page gallery ([urls] URLs, page title [pageTitleParam], referer [referer]): header with the
 * first image and the title, the image count, an optional "Subdirectory" (empty = not used; "Title" fills in the page
 * title), an optional file-name prefix (empty = real names; "Prefix" fills in the title's first word), the save
 * location (recent folders / Direct select, request 19 via [onFolderResult]) and Download (Cancel / Canceling). Naming and the
 * queueing ([queueDownloads] → `MainApp.startDownloads`) are the old code. Compose now (on [ComposeBottomDialog]); same constructor,
 * shows itself.
 */
@Suppress("deprecation")
class DialogDownList(
    webViewActivity: WebViewActivity?,
    pageTitleParam: String?,
    urls: ArrayList<String?>?,
    referer: String?,
    dialogApplyListener: DialogApplyListener?,
) : ComposeBottomDialog(webViewActivity) {
    var dateText: String? = null
    var timeText: String? = null
    var cleanPattern: Pattern? = null
    var namePattern1: Pattern? = null
    var namePattern2: Pattern? = null
    var namePattern3: Pattern? = null
    var namePattern4: Pattern? = null
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    var applyListener: DialogApplyListener? = dialogApplyListener
    var referer: String? = referer
    var pageTitle: String? = pageTitleParam
    var downItems: ArrayList<String?>? = urls
    var firstImage: ImageView? = null
    private var downJob: Job? = null
    /** Cleaned page title (suggestion for the sub-folder). */
    var titleDir: String? = null
    var started: Boolean = false
    var glideRequests: GlideRequests? = null
    var folderList: ArrayList<String?>? = null

    private var subDir by mutableStateOf("")
    private var prefix by mutableStateOf("")
    private var folderLabel by mutableStateOf<String?>(null)
    private var folderMenu by mutableStateOf(false)
    internal var busy by mutableStateOf(false)
    private var mainRes by mutableIntStateOf(AppR.string.download)
    private var mainEnabled by mutableStateOf(true)
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    /** Background work. */

    init {
        runInBackground(Runnable {
            val ctx = appContext ?: return@Runnable
            val title = fileTitle(pageTitle)
            val list = MainUri.externalVolumes(ctx)
            PrefPath.picked = MainUri.findChild(ctx, PrefPath.picked, list)
            val label = MainUri.displayPath(ctx, MainUri.storageVolume())
            ui.post {
                if (appContext == null) return@post
                titleDir = title
                folderList = list
                folderLabel = if (MainUri.storageVolume().isNullOrEmpty()) null else label
                build()
            }
        })
    }

    private fun build() {
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).also {
                            it.setScaleType(ImageView.ScaleType.CENTER_CROP)
                            it.setImageResource(AppR.drawable.outline_image_black_24)
                            firstImage = it
                            ui.post { loadFirst() }
                        }
                    },
                    modifier = Modifier.size(40.dp).clip(CircleShape),
                )
                Text(
                    pageTitle ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                    Text(stringResource(AppR.string.image), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text((downItems?.size ?: 0).toString(), style = MaterialTheme.typography.bodyLarge)
                }
                Field(stringResource(AppR.string.sub_dir), stringResource(AppR.string.not_used), subDir, { subDir = it }, stringResource(AppR.string.title)) {
                    subDir = titleDir ?: ""
                }
                Field(stringResource(AppR.string.file_name), stringResource(AppR.string.real_name), prefix, { prefix = it }, stringResource(AppR.string.prefix)) {
                    var first = titleDir ?: ""
                    val space = first.indexOf(' ')
                    if (space > 0) first = first.substring(0, space).trim { it <= ' ' }
                    prefix = first
                }
                Box {
                    ListItem(
                        headlineContent = { Text(stringResource(AppR.string.down_location)) },
                        supportingContent = { Text(folderLabel ?: stringResource(AppR.string.folder_not_selected), maxLines = 2) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable(enabled = !busy) { openFolders() }.padding(horizontal = 8.dp),
                    )
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = folderMenu, onDismiss = { folderMenu = false }) {
                        val ctx = appContext
                        folderList?.forEach { any ->
                            val path = any
                            DropdownMenuItem(
                                text = { Text(if (ctx == null) "" else MainUri.volumeLabel(ctx, path)) },
                                onClick = { folderMenu = false; setFolder(path) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(AppR.string.direct_select)) },
                            onClick = { folderMenu = false; pickTreeFolder(hostActivity, MainUri.storageVolume()) },
                        )
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            DialogButtonRow {
                DialogButton(
                    stringResource(mainRes), { if (downJob.running) cancelDown() else start() }, enabled = mainEnabled,
                    filled = !isStopLabel(mainRes), icon = if (mainRes == AppR.string.download) AppR.drawable.outline_download_black_24 else 0,
                )
            }
        }
        show()
    }

    @androidx.compose.runtime.Composable
    private fun Field(label: String, hint: String, value: String, onChange: (String) -> Unit, chip: String, onChip: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                placeholder = { Text(hint) },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier.weight(1f),
            )
            if (value.isEmpty()) {
                AssistChip(onClick = onChip, label = { Text(chip) }, enabled = !busy, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    private fun openFolders() {
        val list = folderList
        if (list.isNullOrEmpty()) {
            pickTreeFolder(hostActivity, MainUri.storageVolume())
            return
        }
        folderMenu = true
    }

    private fun setFolder(picked: String?) {
        if (picked.isNullOrEmpty() || picked == PrefPath.picked) return
        PrefPath.picked = picked
        runInBackground(Runnable {
            val ctx = appContext ?: return@Runnable
            val dir = MainUri.storageVolume()
            PrefSet.putDownUri(ctx, dir)
            val label = MainUri.displayPath(ctx, dir)
            ui.post {
                folderLabel = label
            }
        })
    }

    /** First image as the header (SVG through `PictureDrawable`). */
    private fun loadFirst() {
        val list = downItems
        if (list.isNullOrEmpty()) return
        val url = list[0]
        val svg = isSvgName(guessDownloadName(url, null, null, true))
        runInBackground(Runnable {
            val act = hostActivity ?: return@Runnable
            if (glideRequests == null) glideRequests = GlideApp.with(act)
            ui.post {
                val requests = glideRequests ?: return@post
                val view = firstImage ?: return@post
                if (svg) {
                    val src: Any? = if (URLUtil.isNetworkUrl(url)) UrlHeaders.glideUrlFor(appContext, url, referer) else url
                    ((requests.`as`(PictureDrawable::class.java) as GlideRequest<*>).load(src)).into(view)
                } else if (URLUtil.isNetworkUrl(url)) {
                    (requests.load(UrlHeaders.glideUrlFor(appContext, url, referer)).diskCacheStrategy(DiskCacheStrategy.NONE) as RequestBuilder<*>).into(view)
                } else {
                    (requests.load(url).diskCacheStrategy(DiskCacheStrategy.NONE) as RequestBuilder<*>).into(view)
                }
            }
        })
    }

    /**
     * Names the images and queues them with `MainApp.startDownloads`: into sub-folder [dir] of the save folder, named
     * [prefix]_number.ext, or (no prefix) by their own names made unique (a date-time name when none can be guessed).
     * Images that are not stills (GIF etc.) are saved as JPG.
     */
    private fun CoroutineScope.queueDownloads(dir: String?, prefix: String?, urls: ArrayList<String?>) {
        var volume = MainUri.storageVolume()
        var dirName = dir
        if (MainUri.isContentUri(volume)) {
            val childUri = if (!dirName.isNullOrEmpty()) MainUriDoc.findChild(appContext, volume, dirName) else null
            if (!childUri.isNullOrEmpty()) {
                volume = childUri
            }
            dirName = MainUri.treeDisplayPath(appContext, volume)
        } else if (dirName.isNullOrEmpty()) {
            dirName = null
        }
        val numbered = !prefix.isNullOrEmpty()
        val numberFormat = if (numbered) TextFormat.zeroPadFormat(TextFormat.signOf(urls.size)) else null
        val imageItems = ArrayList<ImageItem?>()
        var number = 1
        var usedNames: ArrayList<String?>? = null
        for (url in urls) {
            if (!isActive) return
            var fileName: String
            if (numbered) {
                val nameBuilder = StringBuilder().append(prefix).append("_")
                if (numberFormat.isNullOrEmpty()) {
                    nameBuilder.append(number)
                } else {
                    nameBuilder.append(String.format(Locale.US, numberFormat, number))
                }
                val ext = fileExtFromName(url, true)
                if (!ext.isNullOrEmpty()) {
                    nameBuilder.append(".").append(ext)
                }
                fileName = nameBuilder.toString()
                number++
            } else {
                fileName = titleFor(url) ?: datedName()
            }
            val imageItem = ImageItem()
            imageItem.url = url
            imageItem.referer = referer
            imageItem.dirPath = volume
            imageItem.dirName = dirName
            if (!Compress.isImageName(fileName, true, true)) {
                imageItem.isGif = true
                val gifDot = fileName.lastIndexOf('.')
                fileName = (if (gifDot <= 0) fileName else fileName.substring(0, gifDot)) + ".jpg"
            }
            if (!numbered) {
                val nameDot = fileName.lastIndexOf('.')
                val extPart = if (nameDot != -1) fileName.substring(nameDot) else null
                if (nameDot != -1) fileName = fileName.substring(0, nameDot)
                val uniqueBase = uniqueName(usedNames, fileName) ?: fileName
                if (usedNames == null) usedNames = ArrayList()
                usedNames.add(uniqueBase)
                fileName = if (!extPart.isNullOrEmpty()) "$uniqueBase$extPart" else uniqueBase
            }
            imageItem.fileName = fileName
            imageItems.add(imageItem)
        }
        if (imageItems.isEmpty()) return
        MainApp.from(appContext)?.startDownloads(imageItems)
    }

    /** The file name guessed from [url] (title cleaned, extension kept), or null. */
    private fun titleFor(url: String?): String? {
        if (url.isNullOrEmpty()) return null
        var guessed = cleanTitle(URLUtilCompat.guessFileName(url, null, "image/*"))
        if (guessed.isNullOrEmpty()) guessed = timestampName(null, null)
        if (guessed.isEmpty()) return null
        val dotIndex = guessed.lastIndexOf('.')
        // the title is built from the name without its extension, which is appended again here
        // (keeping it gave "logo.png.png")
        val title = fileTitle(baseName(guessed))
        if (title.isEmpty()) return null
        return if (dotIndex > 0 && dotIndex < guessed.length - 1) title + guessed.substring(dotIndex) else title
    }

    /** A date-time file name (the date and time are taken once per dialog). */
    private fun datedName(): String {
        if (dateText == null) {
            dateText = datePattern("yyyyMMdd")
        }
        var time = timeText
        if (time == null) {
            time = datePattern("kkmmss")
            timeText = time
        }
        return timestampName(dateText, time)
    }

    fun fileTitle(name: String?): String {
        if (!name.isNullOrEmpty()) {
            val cleaned = cleanTitle(name)
            var noPictographs: String? = null
            if (!cleaned.isNullOrEmpty()) {
                var patternCompile = namePattern1
                if (patternCompile == null) {
                    patternCompile = Pattern.compile("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]&&[^()-]+")
                    namePattern1 = patternCompile
                }
                val noEmoji = patternCompile.matcher(cleaned).replaceAll("")
                if (!noEmoji.isNullOrEmpty()) {
                    var emoticonPattern = namePattern2
                    if (emoticonPattern == null) {
                        emoticonPattern = Pattern.compile("\\p{InEmoticons}&&[^()-]+")
                        namePattern2 = emoticonPattern
                    }
                    val noEmoticons = emoticonPattern.matcher(noEmoji).replaceAll("")
                    if (!noEmoticons.isNullOrEmpty()) {
                        var symbolPattern = namePattern3
                        if (symbolPattern == null) {
                            symbolPattern = Pattern.compile("\\p{So}&&[^()-]+")
                            namePattern3 = symbolPattern
                        }
                        val noSymbols = symbolPattern.matcher(noEmoticons).replaceAll("")
                        if (!noSymbols.isNullOrEmpty()) {
                            var pictographPattern = namePattern4
                            if (pictographPattern == null) {
                                pictographPattern =
                                    Pattern.compile("\\p{InMiscellaneousSymbolsAndPictographs}&&[^()-]+")
                                namePattern4 = pictographPattern
                            }
                            noPictographs = pictographPattern.matcher(noSymbols).replaceAll("")
                        }
                    }
                }
            }
            val truncated = FileNames.truncateUtf8(170, noPictographs)
            if (!truncated.isNullOrEmpty()) {
                return truncated
            }
        }
        return "Image"
    }

    fun cleanTitle(dir: String?): String? {
        var dir = dir
        if (dir.isNullOrEmpty()) {
            return dir
        }
        try {
            var patternCompile = cleanPattern
            if (patternCompile == null) {
                patternCompile = Pattern.compile("[\\\\/:*?\"<>|]")
                cleanPattern = patternCompile
            }
            dir = URLDecoder.decode(patternCompile.matcher(dir).replaceAll("-"), "UTF-8")
            return trimSpaceDash(dir)
        } catch (_: Exception) {
            return dir
        }
    }

    /** Folder picker result (request code 19). */
    fun onFolderResult(requestCode: Int, resultCode: Int, intent: Intent?): Boolean {
        if (requestCode != RequestCode.SAVE_LOCATION) return false
        if (resultCode == Activity.RESULT_OK && intent != null) {
            val data = intent.data
            if (data == null) {
                showToast(appContext, AppR.string.invalid_path)
                return true
            }
            val path = treeDocUri(data)
            if (path.isNullOrEmpty()) {
                showToast(appContext, AppR.string.invalid_path)
                return true
            }
            setFolder(path)
            AppIntents.keepUriPermission(appContext, data)
        }
        return true
    }

    /** Cancel: stops the queueing ("Canceling"), or closes. */
    fun cancelDown() {
        if (!downJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        downJob?.cancel()
    }

    /** Download: checks the names and queues the images. */
    fun startDown() {
        val list = downItems
        if (list.isNullOrEmpty() || appContext == null) return
        if (MainUri.storageVolume().isNullOrEmpty()) {
            showToast(appContext, AppR.string.select_dir)
            return
        }
        var dir: String? = subDir.trim { it <= ' ' }
        if (!dir.isNullOrEmpty()) {
            if (dir.toByteArray().size > 200) {
                showToast(appContext, AppR.string.long_name)
                return
            }
            dir = cleanTitle(dir)
        }
        var pre: String? = prefix.trim { it <= ' ' }
        if (!pre.isNullOrEmpty()) {
            if (pre.toByteArray().size > 200) {
                showToast(appContext, AppR.string.long_name)
                return
            }
            pre = cleanTitle(pre)
        }
        applyListener?.onApply()
        setCanceledOnTouchOutside(false)
        mainRes = AppR.string.cancel
        downJob?.cancel()
        ui.post {
            busy = true
            downJob = taskScope.launch {
                try {
                    offMain(appContext, "DialogDownList.queue") { queueDownloads(dir, pre, list) }
                } finally {
                    // queued (or cancelled): the list closes either way
                    dismiss()
                }
            }
        }
    }

    private fun start() {
        if (started) return
        started = true
        startDown()
        started = false
    }

    override fun cancel() {
        cancelDown()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        downJob?.cancel()
        val view = firstImage
        if (view != null) glideRequests?.clear(view)
        glideRequests = null
        firstImage = null
        hostActivity = null
        appContext = null
        applyListener = null
        downItems = null
        folderList = null
        super.dismiss()
    }

    companion object {

        /** [fileName] without its extension; the whole name when it has none (no dot, or only a leading dot). */
        @JvmStatic
        fun baseName(fileName: String): String {
            val dot = fileName.lastIndexOf('.')
            return if (dot > 0) fileName.substring(0, dot) else fileName
        }
    }
}
