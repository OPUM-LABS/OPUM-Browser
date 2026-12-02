package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainDownAdapter
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.content.DialogInterface
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.dialog.DialogPreview.PreviewListener
import ch.opumlabs.opumbrowser.dialog.DialogVideoList.VideoListListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.StreamUtil.openHttpConnection
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefFloat.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefImage.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefList.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefRead.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSecret.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefTts.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefVideo.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZone.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtri.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtwo.Companion.get
import java.io.BufferedReader
import java.io.InputStreamReader
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Font download list for a font page ([pageUrl] the font list URL, [referer] referer): reads the list in the background
 * (in the background; "filename" + "url" pairs, TTF / OTF), then shows "Download" and the fonts (number, name, TTF / OTF;
 * tap = download through [VideoListListener.download]; info = the link details in [DialogDownLink], which can download or
 * preview). A single font downloads at once; an empty list says "Invalid URL" and closes. Compose now (on
 * [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogDownFont(
    mainActivity: MainActivity?,
    pageUrl: String?,
    referer: String?,
    videoListListener: VideoListListener?,
) : ComposeBottomDialog(mainActivity) {
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    val mainHandler: android.os.Handler? = ui

    var hostActivity: MainActivity? = mainActivity
    var appContext: Context? = context
    var videoListener: VideoListListener? = videoListListener
    var pageUrl: String? = pageUrl
    var referer: String? = referer
    var fontItems: ArrayList<MainDownAdapter.DownListItem?>? = null
    private var loadJob: Job? = null
    var downLinkDialog: DialogDownLink? = null
    var actionBusy: Boolean = false
    var dismissed: Boolean = false
    var downItem: DownListItem? = null
    var infoItem: DownListItem? = null
    var linkItem: DownListItem? = null
    var pendingUrl: String? = null
    var pendingItem: DownListItem? = null

    private var busy by mutableStateOf(true)
    private var items by mutableStateOf<List<DownListItem>>(emptyList())

    init {
        setSheet {
            if (items.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(AppR.drawable.outline_download_black_24), null)
                    Text(
                        stringResource(AppR.string.download), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
            if (busy) {
                Box(Modifier.fillMaxWidth().heightIn(min = 112.dp), contentAlignment = Alignment.Center) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                items.forEachIndexed { i, item -> FontRow(i, item) }
            }
        }
        show()
        val listUrl = pageUrl
        val listReferer = referer
        loadJob = taskScope.launch {
            val fonts = try {
                offMain(appContext, "DialogDownFont.load") { readFontList(listUrl, listReferer) }
            } catch (e: CancellationException) {
                dismiss()
                throw e
            }
            showFonts(fonts)
        }
    }

    @androidx.compose.runtime.Composable
    private fun FontRow(position: Int, item: DownListItem) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { download(position) }.padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text((position + 1).toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(
                item.title ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            )
            val fmt = item.fmt
            if (!fmt.isNullOrEmpty()) {
                Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(fmt, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
            IconButton(onClick = { info(position) }) {
                Icon(painterResource(AppR.drawable.outline_info_black_24), stringResource(AppR.string.info))
            }
        }
    }

    /** Row tap. */
    private fun download(index: Int) {
        val list = fontItems
        if (videoListener == null || list == null || index < 0 || index >= list.size || actionBusy) return
        val item = list[index] ?: return
        actionBusy = true
        downItem = item
        ui.post(deliverItemTask())
    }

    /** Info button. */
    private fun info(index: Int) {
        val list = fontItems
        if (videoListener == null || list == null || index < 0 || index >= list.size || actionBusy) return
        val item = list[index] ?: return
        if (item.url.isNullOrEmpty()) return
        actionBusy = true
        infoItem = item
        ui.post(closeDownLinkTask())
    }

    private fun deliverItemTask(): Runnable {
        return Runnable {
            val downListItem = downItem
            downItem = null
            val videoListListener: VideoListListener? = if (downListItem != null) videoListener else null
            if (downListItem != null && videoListListener != null) {
                videoListListener.download(downListItem.url, 0, downListItem.title, false)
            }
            actionBusy = false
        }
    }
    private fun closeDownLinkTask(): Runnable {
        return Runnable {
            val downListItem = infoItem
            infoItem = null
            if (downListItem != null) {
                val url = downListItem.url
                if (hostActivity != null && downLinkDialog == null) {
                    closeDownLink()
                    linkItem = downListItem
                    val dialogDownLink = DialogDownLink(
                        hostActivity,
                        url,
                        referer,
                        downListItem.fileSize,
                        previewActions()
                    )
                    downLinkDialog = dialogDownLink
                    dialogDownLink.setOnDismissListener(DownLinkDialogDismiss())
                }
            }
            actionBusy = false
        }
    }
    private fun previewActions(): PreviewListener {
        fun openWithTask(): Runnable {
            return Runnable {
                val pendingUrl = this.pendingUrl
                val downListItem = pendingItem
                this.pendingUrl = null
                pendingItem = null
                val videoListListener: VideoListListener? = if (downListItem != null) videoListener else null
                if (downListItem != null && videoListListener != null) {
                    videoListListener.openWith(pendingUrl, downListItem.title, FileNames.mimeForExt(downListItem.fmt))
                }
                actionBusy = false
            }
        }
        fun openPendingTask(): Runnable {
            return Runnable {
                val pendingUrl = this.pendingUrl
                val downListItem = pendingItem
                this.pendingUrl = null
                pendingItem = null
                val videoListListener: VideoListListener? = if (downListItem != null) videoListener else null
                if (downListItem != null && videoListListener != null) {
                    videoListListener.play(pendingUrl, downListItem.title)
                }
                actionBusy = false
            }
        }
        return object : PreviewListener {
            override fun copyUrl(url: String?) {
            }

            override fun openFile(url: String?, size: Long, isVideo: Boolean) {
                val downListItem = linkItem ?: return
                downListItem.fileSize = size
            }

            override fun download(url: String?, mimeType: String?) {
                if (videoListener == null || actionBusy) {
                    return
                }
                actionBusy = true
                pendingUrl = url
                pendingItem = linkItem
                closeDownLink()
                val handler = mainHandler ?: return
                handler.post(openWithTask())
            }

            override fun share(url: String?) {
                if (videoListener == null || actionBusy) {
                    return
                }
                actionBusy = true
                pendingUrl = url
                pendingItem = linkItem
                closeDownLink()
                val handler = mainHandler ?: return
                handler.post(openPendingTask())
            }

            override fun openWith(url: String?, mimeType: String?) {
            }
        }
    }
    internal inner class DownLinkDialogDismiss : DialogInterface.OnDismissListener {
        override fun onDismiss(dialogInterface: DialogInterface?) {
            closeDownLink()
        }
    }

    fun closeDownLink() {
        downLinkDialog?.let { dialogDownLink ->
            dialogDownLink.dismiss()
            downLinkDialog = null
        }
        linkItem = null
    }
    /** Reads the font list at [listUrl] ("filename" + "url" pairs, the two may be on separate lines); null when empty or cancelled. */
    private fun CoroutineScope.readFontList(listUrl: String?, listReferer: String?): ArrayList<DownListItem?>? {
        if (listUrl.isNullOrEmpty()) return null
        val conn = openHttpConnection(0, 0, appContext, listUrl, listReferer, false) ?: return null
        var fonts: ArrayList<DownListItem?>? = null
        try {
            conn.doInput = true
            conn.connect()
            conn.inputStream.use { input ->
                BufferedReader(InputStreamReader(input)).use { lines ->
                    var index = 0
                    for (line in lines.lineSequence()) {
                        if (!isActive) return null
                        var name: String? = fileNameOf(line)
                        var url: String? = urlOf(line)
                        if (name.isNullOrEmpty() && url.isNullOrEmpty()) continue
                        while (name.isNullOrEmpty() || url.isNullOrEmpty()) {
                            val next = lines.readLine() ?: break
                            if (!isActive) return null
                            val nextName: String? = fileNameOf(next)
                            val nextUrl: String? = urlOf(next)
                            if (!nextName.isNullOrEmpty()) name = nextName
                            if (!nextUrl.isNullOrEmpty()) url = nextUrl
                        }
                        if (name.isNullOrEmpty() || url.isNullOrEmpty()) continue
                        val item = DownListItem(index, name, if (name.endsWith("otf")) "OTF" else "TTF")
                        item.url = url
                        if (fonts == null) fonts = ArrayList()
                        fonts.add(item)
                        index++
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogDownFont.readFontList", e)
        } finally {
            conn.disconnect()
        }
        return fonts
    }

    /** Shows the fonts; a single one goes straight to the listener, none closes the dialog. */
    private fun showFonts(fonts: ArrayList<DownListItem?>?) {
        if (appContext == null) return
        busy = false
        if (fonts.isNullOrEmpty()) {
            showToast(hostActivity, AppR.string.invalid_url)
            dismiss()
            return
        }
        if (fonts.size != 1) {
            fontItems = fonts
            items = fonts.map { it as DownListItem }
            return
        }
        if (videoListener == null) return
        val first = fonts[0]
        if (first == null) {
            showToast(hostActivity, AppR.string.invalid_url)
            dismiss()
            return
        }
        if (actionBusy) return
        actionBusy = true
        downItem = first
        ui.post(deliverItemTask())
    }

    override fun dismiss() {
        if (dismissed) return
        dismissed = true
        if (appContext == null) {
            super.dismiss()
            return
        }
        closeDownLink()
        loadJob?.cancel()
        hostActivity = null
        appContext = null
        videoListener = null
        pageUrl = null
        referer = null
        fontItems = null
        super.dismiss()
    }

    companion object {
        @JvmStatic
        fun fileNameOf(json: String?): String? {
            var nameStart: Int = 0
            if (json.isNullOrEmpty()) {
                return null
            }
            try {
                val keyIndex = json.indexOf("\"filename\"")
                val quoteStart = if (keyIndex == -1) 0 else json.indexOf('"', keyIndex + 11)
                val quoteEnd = if (keyIndex == -1 || quoteStart == -1) 0 else json.indexOf(
                        '"',
                        ((quoteStart + 1).also { nameStart = it })
                    )
                if (keyIndex == -1 || quoteStart == -1 || quoteEnd == -1) {
                    return null
                }
                val fileName = json.substring(nameStart, quoteEnd).trim { it <= ' ' }
                if (fileName.endsWith(".ttf") || fileName.endsWith(".otf")) {
                    return fileName.replace('/', '-')
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }

        @JvmStatic
        fun urlOf(json: String?): String? {
            var urlStart: Int = 0
            if (json.isNullOrEmpty()) {
                return null
            }
            try {
                val keyIndex = json.indexOf("\"url\"")
                val quoteStart = if (keyIndex == -1) 0 else json.indexOf('"', keyIndex + 6)
                val quoteEnd = if (keyIndex == -1 || quoteStart == -1) 0 else json.indexOf(
                        '"',
                        ((quoteStart + 1).also { urlStart = it })
                    )
                if (keyIndex == -1 || quoteStart == -1 || quoteEnd == -1) {
                    return null
                }
                val foundUrl = json.substring(urlStart, quoteEnd).trim { it <= ' ' }
                if (URLUtil.isNetworkUrl(foundUrl)) {
                    return foundUrl
                }
                return null
            } catch (_: Exception) {
                return null
            }
        }
    }
}
