package ch.opumlabs.opumbrowser.ui.lists

import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.list.ListKind
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogExtract
import ch.opumlabs.opumbrowser.dialog.DialogFileDelete
import ch.opumlabs.opumbrowser.dialog.DialogFileDelete.FileDeleteListener
import ch.opumlabs.opumbrowser.dialog.DialogFileRename
import ch.opumlabs.opumbrowser.dialog.DialogFileRename.FileRenameListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.list.ListTask
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskConfig
import ch.opumlabs.opumbrowser.list.ListTask.ListTaskSimpleListener
import ch.opumlabs.opumbrowser.list.FileKind
import ch.opumlabs.opumbrowser.list.ListTaskFiles
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.main.MainItem
import ch.opumlabs.opumbrowser.glide.ThumbLoader
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.produceState
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.InfoDialog
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Albums, PDFs and ZIP archives found in a folder you pick (`EXTRA_TYPE` 1 album = image archives, 2 PDF, 3 ZIP;
 * `EXTRA_SHORT` comes from home-screen shortcuts pinned before 2026-11-26 and opens the last type). The list and the folder scan are [ListTaskFiles], so the stored entries, sorting, the viewer's cache and "files added" counts are
 * unchanged. Tap opens the file in the viewer; long-press selects; the menu has extract (albums), rename, share,
 * details and delete file. Replaces `MainListAlbum`.
 */
class AlbumListActivity : OpumComposeActivity() {

    private var type = ListKind.ALBUM
    private var task: ListTask? = null
    private var itemsState by mutableStateOf<List<ChildItem>>(emptyList())
    private var loading by mutableStateOf(true)
    private var loadedOnce by mutableStateOf(false)
    private var reloadTick by mutableIntStateOf(0)
    private var announceAdded = false

    private val listener = object : ListTaskSimpleListener() {
        override fun onDone() { runOnUiThread { loading = true } }

        override fun onStart() { runOnUiThread { loading = false } }

        override fun onConfig(listTaskConfig: ListTaskConfig?) {
            val config = listTaskConfig ?: return
            val list = config.items?.filterNotNull() ?: emptyList()
            runOnUiThread {
                itemsState = list
                loading = false
                loadedOnce = true
                if (config.addedCount > 0) {
                    announceAdded = false
                    FileNames.showToastText(this@AlbumListActivity, resources.getQuantityString(R.plurals.file_added, config.addedCount, config.addedCount))
                } else if (announceAdded && list.isEmpty().not()) {
                    announceAdded = false
                    MainUtil.showToast(this@AlbumListActivity, R.string.no_added)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        val short = intent.getBooleanExtra("EXTRA_SHORT", false)
        type = if (short) ListSettings.viewType.value.takeIf { it in ListKind.ALBUM..ListKind.ARCHIVE } ?: ListKind.ALBUM else intent.getIntExtra(Extras.KIND, ListKind.ALBUM)
        if (type !in ListKind.ALBUM..ListKind.ARCHIVE) type = ListKind.ALBUM
        if (ListSettings.viewType.value != type) {
            ListSettings.edit(applicationContext) { set(ListSettings.viewType, type) }
        }
        super.onCreate(savedInstanceState)
        task = ListTaskFiles(applicationContext, listener, FileKind.of(type))
        task?.load(true, true, false)
    }

    override fun onDestroy() {
        super.onDestroy()
        task?.cancel()
        task = null
    }

    private fun scanPath(): String? = when (type) {
        ListKind.PDF -> PathSettings.scanPdf.value
        ListKind.ARCHIVE -> PathSettings.scanZip.value
        else -> PathSettings.scanAlbum.value
    }

    private fun scanKey(): String = when (type) {
        ListKind.PDF -> "mScanPdf"
        ListKind.ARCHIVE -> "mScanZip"
        else -> "mScanAlbum"
    }

    private fun rescan() {
        announceAdded = true
        task?.refresh(false)
    }

    @OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val context: Context = this
        val selected = remember { mutableStateListOf<String>() }
        var query by remember { mutableStateOf("") }
        var searching by remember { mutableStateOf(false) }
        var menuFor by remember { mutableStateOf<ChildItem?>(null) }
        var details by remember { mutableStateOf<ChildItem?>(null) }
        var extractTarget by remember { mutableStateOf<List<ChildItem>?>(null) }
        var more by remember { mutableStateOf(false) }

        val items = itemsState
        val shown = if (query.isBlank()) items else items.filter { it.name?.lowercase()?.contains(query.trim().lowercase()) == true }
        fun keyOf(item: ChildItem) = item.path ?: ""
        fun chosen() = items.filter { keyOf(it) in selected }
        // the selection survives a reload: rows still there stay chosen, rows that are gone drop out
        LaunchedEffect(items) {
            val keys = items.mapTo(HashSet()) { keyOf(it) }
            selected.retainAll(keys)
        }

        val folderPick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data?.data ?: return@rememberLauncherForActivityResult
            if (result.resultCode != RESULT_OK) return@rememberLauncherForActivityResult
            val path = MainUri.treeDocUri(data)
            if (path.isNullOrEmpty()) {
                MainUtil.showToast(context, R.string.invalid_path)
                return@rememberLauncherForActivityResult
            }
            // extracting: this folder is where the files go; otherwise it is the folder to scan
            extractTarget?.let { extract ->
                extractTarget = null
                if (extract.isNotEmpty()) {
                    DialogExtract(this, type, ArrayList(extract), path, object : DialogApplyListener {
                        override fun onApply() { reloadTick++ }
                    })
                }
                return@rememberLauncherForActivityResult
            }
            when (type) {
                ListKind.PDF -> if (path != PathSettings.scanPdf.value) { PathSettings.editLocal { set(PathSettings.scanPdf, path) }; PrefSet.putString(context, 6, scanKey(), path) }
                ListKind.ARCHIVE -> if (path != PathSettings.scanZip.value) { PathSettings.editLocal { set(PathSettings.scanZip, path) }; PrefSet.putString(context, 6, scanKey(), path) }
                else -> if (path != PathSettings.scanAlbum.value) { PathSettings.editLocal { set(PathSettings.scanAlbum, path) }; PrefSet.putString(context, 6, scanKey(), path) }
            }
            AppIntents.keepUriPermission(context, data)
            MainUtil.showToast(context, R.string.dir_scanning)
            rescan()
        }

        fun pickFolder() {
            try {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                val initial = scanPath()
                if (!initial.isNullOrEmpty()) {
                    intent.putExtra("android.provider.extra.INITIAL_URI", Uri.parse(initial))
                }
                folderPick.launch(intent)
            } catch (_: Exception) {
                MainUtil.showToast(context, R.string.not_supported)
            }
        }

        LaunchedEffect(reloadTick) {
            if (reloadTick > 0) task?.load(false, false, false)
        }

        fun open(item: ChildItem) {
            if (!MainUri.isFile(context, item.path)) {
                MainUtil.showToast(context, R.string.invalid_path)
                return
            }
            startActivity(
                Intent(context, ch.opumlabs.opumbrowser.ui.viewer.ImageViewerActivity::class.java)
                    .putExtra(Extras.KIND, type)
                    .putExtra("EXTRA_BOOK", false)
                    .putExtra("EXTRA_INDEX", item.position)
            )
        }

        fun deleteFiles(list: List<ChildItem>) {
            var dialog: DialogFileDelete? = null
            dialog = DialogFileDelete(this, type, ArrayList(list), object : FileDeleteListener {
                override fun onCancelled() { reloadTick++ }
                override fun onDeleted(isOk: Boolean) {
                    reloadTick++
                    dialog?.dismiss()
                }
            })
        }

        fun rename(item: ChildItem) {
            DialogFileRename(this, type, item, object : FileRenameListener {
                override fun onRenamed(id: Long, newPath: String?, listType: Int) { reloadTick++ }
            })
        }

        fun extract(list: List<ChildItem>) {
            if (list.isEmpty()) return
            extractTarget = list
            pickFolder()
        }

        BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }

        Scaffold(
            topBar = {
                if (selected.isNotEmpty()) {
                    SettingsTopBar(
                        title = "${selected.size}",
                        onBack = { selected.clear() },
                        actions = {
                            IconButton(onClick = { selected.clear(); selected.addAll(items.map { keyOf(it) }) }) {
                                Icon(Sym.Check, contentDescription = stringResource(R.string.all))
                            }
                            if (type == ListKind.ALBUM) {
                                TextButton(onClick = { val list = chosen(); selected.clear(); extract(list) }) {
                                    Text(stringResource(R.string.extract))
                                }
                            }
                            IconButton(onClick = { val list = chosen(); selected.clear(); deleteFiles(list) }) {
                                Icon(Sym.Delete, contentDescription = stringResource(R.string.delete_file))
                            }
                        },
                    )
                } else {
                    SettingsTopBar(
                        title = stringResource(when (type) { ListKind.PDF -> R.string.pdf; ListKind.ARCHIVE -> R.string.zip; else -> R.string.album }),
                        onBack = { finish() },
                        actions = {
                            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                                Icon(if (searching) Sym.Close else Sym.Search, contentDescription = stringResource(if (searching) R.string.close else R.string.search_action))
                            }
                            IconButton(onClick = { rescan() }) {
                                Icon(Sym.Refresh, contentDescription = stringResource(R.string.scan_dir))
                            }
                            Box {
                                IconButton(onClick = { more = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                                ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = more, onDismiss = { more = false }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.select_dir)) },
                                        onClick = { more = false; pickFolder() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.sort)) },
                                        onClick = {
                                            more = false
                                            ch.opumlabs.opumbrowser.dialog.DialogSetSort(this@AlbumListActivity, type, object : DialogApplyListener {
                                                override fun onApply() { reloadTick++ }
                                            })
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (searching) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.search_url)) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Box(Modifier.fillMaxSize()) {
                    if (shown.isEmpty()) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (loading) {
                                Spinner()
                            } else if (loadedOnce) {
                                ch.opumlabs.opumbrowser.ui.components.EmptyState(icon = when (type) { ListKind.PDF -> R.drawable.outline_picture_as_pdf_black_24; ListKind.ARCHIVE -> R.drawable.outline_folder_zip_black_24; else -> R.drawable.outline_photo_library_black_24 }, title = stringResource(R.string.no_found)) {
                                    Button(onClick = { pickFolder() }) { Text(stringResource(R.string.scan_dir)) }
                                }
                            }
                        }
                    } else {
                        // group headers (Sort → Group by): the folder, or for ZIP files the file type
                        val fold by ListSettings.foldOf(FileKind.of(type)).flow.collectAsState()
                        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp + padding.calculateBottomPadding())) {
                            var lastGroup: String? = null
                            var groupCount = 0
                            shown.forEach { item ->
                                val group = when {
                                    searching -> null
                                    fold == 1 -> item.dirName
                                    fold == 4 && type == ListKind.ARCHIVE -> item.badge ?: FileNames.upperExtOf(item.name)
                                    else -> null
                                }
                                if (!group.isNullOrEmpty() && group != lastGroup) {
                                    lastGroup = group
                                    groupCount++
                                    item(key = "group:$groupCount") {
                                        Text(
                                            group, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                        )
                                    }
                                }
                                item(key = keyOf(item)) {
                                    val key = keyOf(item)
                                    AppListItem(
                                        leadingContent = {
                                            if (selected.isNotEmpty()) {
                                                Checkbox(checked = key in selected, onCheckedChange = {
                                                    if (key in selected) selected.remove(key) else selected.add(key)
                                                })
                                            } else {
                                                val res = if (item.iconRes != 0) item.iconRes else R.drawable.outline_public_black_24
                                                if (type == ListKind.ALBUM || type == ListKind.PDF) AlbumCover(item, res, type == ListKind.PDF) else Icon(painterResource(res), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(32.dp))
                                            }
                                        },
                                        headlineContent = { Text(item.name ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                        supportingContent = {
                                            val date = if (item.time > 0) TextFormat.formatDate(item.time, null, "yyyy.MM.dd") else null
                                            val size = if (item.size > 0) TextFormat.sizeLabel(item.size) else null
                                            Text(listOfNotNull(date, size).joinToString("   "))
                                        },
                                        trailingContent = if (selected.isNotEmpty()) null else {
                                            { IconButton(onClick = { menuFor = item }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) } }
                                        },
                                        modifier = Modifier.combinedClickable(
                                            onClick = {
                                                if (selected.isNotEmpty()) { if (key in selected) selected.remove(key) else selected.add(key) }
                                                else open(item)
                                            },
                                            onLongClick = { if (key in selected) selected.remove(key) else selected.add(key) },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        menuFor?.let { item ->
            ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
                onDismissRequest = { menuFor = null },
                title = { Text(item.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        if (type == ListKind.ALBUM) MenuText(stringResource(R.string.extract)) { menuFor = null; extract(listOf(item)) }
                        MenuText(stringResource(R.string.delete_file)) { menuFor = null; deleteFiles(listOf(item)) }
                        MenuText(stringResource(R.string.rename)) { menuFor = null; rename(item) }
                        MenuText(stringResource(R.string.share)) {
                            menuFor = null
                            AppIntents.shareFile(type, context as android.app.Activity, item.path, item.name, UrlUtil.mimeForUrl(item.name))
                        }
                        MenuText(stringResource(R.string.details)) { menuFor = null; details = item }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        details?.let { item ->
            val labelText = buildString {
                append(item.path ?: "")
                if (item.size > 0) append("\n\n").append(TextFormat.sizeLabel(item.size))
                if (item.time > 0) append("\n").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.time)))
            }
            InfoDialog(item.name ?: stringResource(R.string.details), labelText) { details = null }
        }
    }

}

@Composable
private fun MenuText(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

/**
 * A file's cover, loaded through [ThumbLoader]: an album's own icon (its first entry, `icon_album`) in a circle, or a
 * PDF's first page ([pdf]) as a small page; [fallback] until then or without one.
 */
@Composable
private fun AlbumCover(item: ChildItem, fallback: Int, pdf: Boolean) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, item.path, pdf) {
        val path = item.path ?: return@produceState
        value = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            val viewItem = MainItem.ViewItem()
            viewItem.itemType = if (pdf) 5 else 4
            viewItem.url = path
            ThumbLoader.loadAlone(viewItem, object : ViewItemListener {
                override fun onComplete(item: MainItem.ViewItem?, view: android.view.View?, bitmap: android.graphics.Bitmap?) {
                    if (cont.isActive) cont.resume(if (ImageUtil.isBitmapOk(bitmap)) bitmap else null) { _, _, _ -> }
                }

                override fun onFailed(item: MainItem.ViewItem?, view: android.view.View?, reason: Exception?) {
                    if (cont.isActive) cont.resume(null) { _, _, _ -> }
                }
            })
        }
    }
    val cover = bitmap
    if (cover != null) {
        androidx.compose.foundation.Image(
            cover.asImageBitmap(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = if (pdf) Modifier.size(30.dp, 40.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
            else Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape),
        )
    } else {
        Icon(painterResource(fallback), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(32.dp))
    }
}
