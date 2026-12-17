@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.RemoteEntry
import ch.opumlabs.opumbrowser.ssh.SftpFiles
import ch.opumlabs.opumbrowser.ssh.SftpTransfers
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.OpumMessage
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog
import ch.opumlabs.opumbrowser.ui.components.Sym
import com.jcraft.jsch.ChannelSftp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The file browser's own SFTP channel on the session, opened when first needed, one call at a time. */
private class Browser(val connection: SshConnection) {
    private var channel: ChannelSftp? = null
    private val lock = Mutex()

    suspend fun <T> use(block: (ChannelSftp) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            val ch = channel?.takeIf { it.isConnected } ?: connection.openSftp()?.also { channel = it }
                ?: throw java.io.IOException("not connected")
            block(ch)
        }
    }

    fun close() {
        val ch = channel ?: return
        channel = null
        Thread { try { ch.disconnect() } catch (_: Exception) {} }.start()
    }
}

/** A picked file waiting to go up, with what is known of it. */
private class Pending(val uri: Uri, val name: String, val size: Long)

/**
 * The SFTP file browser of a session (2026-12-07; owner: a screen over the session, downloads to the app's download
 * folder): the server's folders from the home folder, the path as steps to tap, folders first. Tap a folder to open
 * it, a file to download it; long press for Download, Edit (text files, 2026-12-17), Rename, Delete, Copy path. ⋮: New folder, Upload, Show hidden
 * files, Sort by. Upload (also the button at the bottom) takes several files from Android's picker; a name that is
 * there already asks Replace / Keep both / Skip. The transfers of this session show at the bottom with their progress.
 * Back goes up a folder, from the start folder back to the terminal.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SftpScreen(
    connection: SshConnection,
    /** Files shared to the app, to go into a folder the user opens here ("Upload here"). */
    incoming: List<Uri> = emptyList(),
    onIncomingDone: () -> Unit = {},
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val browser = remember(connection) { Browser(connection) }
    DisposableEffect(browser) { onDispose { browser.close() } }

    var start by remember(connection) { mutableStateOf<String?>(null) }
    var path by remember(connection) { mutableStateOf<String?>(null) }
    var all by remember { mutableStateOf<List<RemoteEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val showHidden by MainSettings.sftpHidden.flow.collectAsState()
    val sort by MainSettings.sftpSort.flow.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var actions by remember { mutableStateOf<RemoteEntry?>(null) }
    var renaming by remember { mutableStateOf<RemoteEntry?>(null) }
    var makingFolder by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RemoteEntry?>(null) }
    var clashes by remember { mutableStateOf<List<Pending>>(emptyList()) }

    fun say(text: String) = OpumMessage.show(context, text)
    fun failed(e: Exception) = say(SftpTransfers.reasonOf(context, e))

    // the home folder first, then the folder shown
    LaunchedEffect(connection, path, reload) {
        loading = true
        try {
            val at = path ?: browser.use { it.home }.also { start = it; path = it }
            all = browser.use { ch ->
                ch.ls(at).map { e ->
                    val full = SftpFiles.join(at, e.filename)
                    val a = e.attrs
                    // a link to a folder opens as a folder
                    val dir = a.isDir || (a.isLink && try { ch.stat(full).isDir } catch (_: Exception) { false })
                    RemoteEntry(e.filename, full, a.size, a.mTime.toLong(), dir, a.isLink, a.permissionsString ?: "")
                }
            }
            error = null
        } catch (e: Exception) {
            error = SftpTransfers.reasonOf(context, e)
            all = emptyList()
        }
        loading = false
    }
    // an upload into the folder shown: show it
    val changed by SftpTransfers.changedFolder.collectAsState()
    LaunchedEffect(changed) { if (changed != null && changed?.second == path) reload++ }
    // the session ended: back to its terminal (with its Reconnect bar)
    val state by connection.state.collectAsState()
    LaunchedEffect(state) { if (state == SshConnection.State.CLOSED) onClose() }

    val shown = remember(all, showHidden, sort) { SftpFiles.arrange(all, showHidden == true, sort) }
    val upTo = path?.let { SftpFiles.parent(it) }
    BackHandler { if (path != null && path != start && upTo != null) path = upTo else onClose() }

    /** Uploads [uris] into the folder shown; names that are there already are asked about one by one. */
    fun startUploads(uris: List<Uri>) {
        val folder = path ?: return
        val names = all.map { it.name }.toSet()
        val picked = uris.mapNotNull { uri ->
            val doc = DocumentFile.fromSingleUri(context, uri) ?: return@mapNotNull null
            // only the last part of another app's name: "../x" must not leave the folder shown
            val name = SftpFiles.uploadName(doc.name) ?: return@mapNotNull null
            Pending(uri, name, doc.length())
        }
        // a file without a usable name is left out: said once for the whole batch
        val skipped = uris.size - picked.size
        if (skipped > 0) say(context.resources.getQuantityString(R.plurals.sftp_upload_skipped, skipped, skipped))
        val (clash, free) = picked.partition { it.name in names }
        for (p in free) SftpTransfers.upload(context, connection, p.uri, folder, p.name, p.size)
        clashes = clash
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { startUploads(it) }

    Column(Modifier.fillMaxSize().background(scheme.surface).systemBarsPadding()) {
        // top bar: back, the path as steps, ⋮
        Surface(color = scheme.surfaceContainer) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Sym.ArrowBack, stringResource(R.string.sftp_back)) }
                // the path's end (the folder shown) in sight
                val crumbScroll = rememberScrollState()
                LaunchedEffect(path, crumbScroll.maxValue) { crumbScroll.scrollTo(crumbScroll.maxValue) }
                Row(
                    Modifier.weight(1f).horizontalScroll(crumbScroll),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val steps = path?.let { SftpFiles.crumbs(it) } ?: emptyList()
                    steps.forEachIndexed { i, (label, to) ->
                        if (i > 1) Icon(Sym.KeyboardArrowRight, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (i == steps.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (i == steps.lastIndex) scheme.onSurface else scheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.clickable { path = to }.padding(horizontal = 6.dp, vertical = 12.dp),
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                    BubbleMenu(menu, { menu = false }) {
                        BubbleMenuItem(stringResource(R.string.new_folder), { menu = false; makingFolder = true }, R.drawable.outline_create_new_folder_black_20)
                        BubbleMenuItem(stringResource(R.string.sftp_upload), { menu = false; picker.launch(arrayOf("*/*")) }, R.drawable.outline_upload_black_24)
                        BubbleMenuItem(stringResource(R.string.sftp_show_hidden), {
                            menu = false
                            MainSettings.edit(context) { set(MainSettings.sftpHidden, showHidden != true) }
                        }, checked = showHidden == true)
                        BubbleMenuItem(stringResource(R.string.sort_by), { menu = false; sorting = true }, R.drawable.outline_sort_black_24)
                    }
                }
            }
        }
        HorizontalDivider()
        if (incoming.isNotEmpty()) {
            // shared files: open the folder they go to, then Upload here
            Surface(color = scheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        androidx.compose.ui.res.pluralStringResource(R.plurals.sftp_shared_here, incoming.size, incoming.size),
                        color = scheme.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onIncomingDone) { Text(stringResource(R.string.cancel)) }
                    androidx.compose.material3.Button(
                        onClick = { startUploads(incoming); onIncomingDone() },
                        enabled = path != null && error == null,
                    ) { Text(stringResource(R.string.sftp_upload_here)) }
                }
            }
        }

        val fab = ch.opumlabs.opumbrowser.ui.components.rememberFabScroll()
        Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(fab.connection)) {
            PullToRefreshBox(isRefreshing = loading && all.isNotEmpty(), onRefresh = { reload++ }, modifier = Modifier.fillMaxSize()) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = ch.opumlabs.opumbrowser.ui.components.listPadding(0.dp)) {
                    if (upTo != null && path != "/") {
                        item(key = "..") {
                            EntryRow(
                                icon = R.drawable.outline_folder_open_black_24, name = "..",
                                detail = stringResource(R.string.sftp_up), onClick = { path = upTo }, onLongClick = null,
                            )
                        }
                    }
                    items(shown, key = { it.path }) { e ->
                        EntryRow(
                            icon = when {
                                e.isDir -> R.drawable.outline_folder_black_24
                                e.isLink -> R.drawable.outline_link_black_24
                                else -> FileNames.archiveKindOf(e.name)
                            },
                            name = e.name,
                            detail = listOfNotNull(
                                if (e.isDir) null else Formatter.formatShortFileSize(context, e.size),
                                if (e.mtime > 0) DateUtils.formatDateTime(
                                    context, e.mtime * 1000, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_NUMERIC_DATE,
                                ) else null,
                            ).joinToString(" · "),
                            dim = e.hidden,
                            onClick = { if (e.isDir) path = e.path else SftpTransfers.download(context, connection, e) },
                            onLongClick = { actions = e },
                        )
                    }
                    item(key = "end") { Spacer(Modifier.height(88.dp)) }
                }
            }
            when {
                loading && all.isEmpty() -> Spinner(Modifier.align(Alignment.Center))
                error != null -> Text(
                    error ?: "", color = scheme.error, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                shown.isEmpty() -> Text(
                    stringResource(R.string.sftp_empty), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
            if (incoming.isEmpty()) ch.opumlabs.opumbrowser.ui.components.ListFab(
                onClick = { picker.launch(arrayOf("*/*")) },
                icon = { Icon(painterResource(R.drawable.outline_upload_black_24), null) },
                label = stringResource(R.string.sftp_upload), expanded = fab.expanded,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
        TransferRows(connection)
    }

    actions?.let { e ->
        val copiedText = stringResource(R.string.copied_clipboard)
        val notEmptyText = stringResource(R.string.sftp_delete_full, e.name)
        OpumSheet(onDismiss = { actions = null }, title = e.name, subtitle = e.path) {
            if (!e.isDir) SheetRow(stringResource(R.string.download), R.drawable.outline_download_black_24) {
                close(); SftpTransfers.download(context, connection, e)
            }
            // text files open in the text editor, which saves them back to the server (2026-12-17)
            if (!e.isDir && e.size <= 2L * 1024 * 1024 && ch.opumlabs.opumbrowser.ui.viewer.TextEdits.looksLikeText(e.name)) {
                SheetRow(stringResource(R.string.edit), R.drawable.outline_description_black_24) {
                    close()
                    context.startActivity(ch.opumlabs.opumbrowser.ui.viewer.TextEditorActivity.forServer(context, connection.id, e.path, e.name))
                }
            }
            SheetRow(stringResource(R.string.rename), null, Sym.Edit) { close(); renaming = e }
            SheetRow(stringResource(R.string.sftp_copy_path), R.drawable.outline_link_black_24) {
                close()
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("path", e.path))
                say(copiedText)
            }
            SheetRow(stringResource(R.string.delete), null, Sym.Delete, destructive = true) {
                close()
                if (!e.isDir) { deleting = e; return@SheetRow }
                // only empty folders: a whole tree is too much to undo by mistake
                scope.launch {
                    try {
                        val inside = browser.use { ch -> ch.ls(e.path).count { it.filename != "." && it.filename != ".." } }
                        if (inside > 0) say(notEmptyText) else deleting = e
                    } catch (x: Exception) { failed(x) }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    deleting?.let { e ->
        ConfirmDialog(
            message = stringResource(R.string.sftp_delete_q, e.name),
            onConfirm = {
                scope.launch {
                    try {
                        browser.use { ch -> if (e.isDir && !e.isLink) ch.rmdir(e.path) else ch.rm(e.path) }
                        reload++
                    } catch (x: Exception) { failed(x) }
                }
            },
            onDismiss = { deleting = null },
        )
    }

    if (makingFolder || renaming != null) {
        val old = renaming
        NameDialog(
            title = stringResource(if (old == null) R.string.new_folder else R.string.rename),
            start = old?.name ?: "",
            taken = all.map { it.name }.toSet() - setOfNotNull(old?.name),
            onDone = { name ->
                val folder = path ?: return@NameDialog
                scope.launch {
                    try {
                        browser.use { ch ->
                            if (old == null) ch.mkdir(SftpFiles.join(folder, name)) else ch.rename(old.path, SftpFiles.join(folder, name))
                        }
                        reload++
                    } catch (x: Exception) { failed(x) }
                }
            },
            onDismiss = { makingFolder = false; renaming = null },
        )
    }

    if (sorting) {
        ch.opumlabs.opumbrowser.ui.components.ChoiceDialog(
            title = stringResource(R.string.sort_by),
            options = listOf(stringResource(R.string.sort_name), stringResource(R.string.sort_size), stringResource(R.string.sort_time)),
            selectedIndex = sort,
            onSelect = { MainSettings.edit(context) { set(MainSettings.sftpSort, it) } },
            onDismiss = { sorting = false },
        )
    }

    clashes.firstOrNull()?.let { p ->
        val folder = path
        val next = { clashes = clashes.drop(1) }
        OpumSheetDialog(
            onDismissRequest = { next() },
            title = { Text(stringResource(R.string.sftp_exists, p.name)) },
            confirmButton = {
                TextButton(onClick = {
                    if (folder != null) SftpTransfers.upload(context, connection, p.uri, folder, p.name, p.size)
                    next()
                }) { Text(stringResource(R.string.sftp_replace)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { next() }) { Text(stringResource(R.string.sftp_skip)) }
                    TextButton(onClick = {
                        if (folder != null) {
                            val name = SftpFiles.freeName(p.name, all.map { it.name }.toSet() + clashes.map { it.name })
                            SftpTransfers.upload(context, connection, p.uri, folder, name, p.size)
                        }
                        next()
                    }) { Text(stringResource(R.string.sftp_keep_both)) }
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(icon: Int, name: String, detail: String, onClick: () -> Unit, onLongClick: (() -> Unit)?, dim: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, tint = if (dim) scheme.onSurfaceVariant.copy(alpha = 0.6f) else scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
                name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                color = if (dim) scheme.onSurface.copy(alpha = 0.6f) else scheme.onSurface,
            )
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun SheetRow(
    text: String, icon: Int?, vector: androidx.compose.ui.graphics.vector.ImageVector? = null,
    destructive: Boolean = false, onClick: () -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            icon != null -> Icon(painterResource(icon), null, tint = color, modifier = Modifier.size(24.dp))
            vector != null -> Icon(vector, null, tint = color, modifier = Modifier.size(24.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 20.dp))
    }
}

/** A name for a new folder or a rename: not empty, no "/", not one that is there already. */
@Composable
private fun NameDialog(title: String, start: String, taken: Set<String>, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    // the name ready to type over: a rename selects it up to its extension
    val stem = start.lastIndexOf('.').takeIf { it > 0 } ?: start.length
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(start, androidx.compose.ui.text.TextRange(0, stem))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val text = field.text
    val name = text.trim()
    val exists = name in taken
    val ok = SftpFiles.validName(name) && !exists && name != start
    OpumSheetDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field, onValueChange = { field = if (it.text.length > 255) it.copy(text = it.text.take(255)) else it }, singleLine = true,
                label = { Text(stringResource(R.string.name)) },
                isError = exists,
                supportingText = if (exists) ({ Text(stringResource(R.string.sftp_exists, name)) }) else null,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (ok) { onDone(name); onDismiss() } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(name); onDismiss() }, enabled = ok) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** This session's transfers: name, progress, Cancel; finished ones with Open (downloads) or what went wrong. */
@Composable
private fun TransferRows(connection: SshConnection) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val cancelText = stringResource(R.string.cancel)
    val all by SftpTransfers.list.collectAsState()
    val mine = all.filter { it.connection === connection }
    if (mine.isEmpty()) return
    Surface(color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) {
            for (t in mine.takeLast(4)) {
                val state by t.state.collectAsState()
                val done by t.done.collectAsState()
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(if (t.upload) R.drawable.outline_upload_black_24 else R.drawable.outline_download_black_24), null,
                        tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp),
                    )
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(t.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                        when (state) {
                            SftpTransfers.State.RUNNING -> {
                                val total = t.total
                                if (total > 0) androidx.compose.material3.LinearWavyProgressIndicator(
                                    progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                ) else androidx.compose.material3.LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp))
                            }
                            SftpTransfers.State.DONE -> Text(
                                stringResource(if (t.upload) R.string.sftp_uploaded else R.string.sftp_downloaded),
                                style = MaterialTheme.typography.bodySmall, color = scheme.primary,
                            )
                            SftpTransfers.State.FAILED -> Text(t.error ?: stringResource(R.string.sftp_failed), style = MaterialTheme.typography.bodySmall, color = scheme.error)
                            SftpTransfers.State.CANCELLED -> Text(stringResource(R.string.sftp_cancelled), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    when {
                        state == SftpTransfers.State.RUNNING -> IconButton(onClick = { t.cancel() }, Modifier.semantics { contentDescription = cancelText }) {
                            Icon(Sym.Close, stringResource(R.string.close))
                        }
                        state == SftpTransfers.State.DONE && t.result != null -> Row {
                            TextButton(onClick = { SftpTransfers.openDownloadFolder(context) }) { Text(stringResource(R.string.sftp_folder)) }
                            TextButton(onClick = {
                                val activity = context as? android.app.Activity
                                ch.opumlabs.opumbrowser.main.AppIntents.openWithApp(
                                    activity, t.result.toString(), FileNames.mimeForExt(FileNames.extOf(t.name)), false, false,
                                )
                            }) { Text(stringResource(R.string.sftp_open)) }
                        }
                    }
                }
            }
            // followed, not read once: the Clear button shows as soon as the last transfer ends (also one not listed above)
            val states = mine.map { t -> androidx.compose.runtime.key(t) { t.state.collectAsState().value } }
            if (states.none { it == SftpTransfers.State.RUNNING }) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { SftpTransfers.clearFinished() }) { Text(stringResource(R.string.sftp_clear)) }
                }
            }
        }
    }
}

/**
 * Where shared files go (2026-12-07): an open session, or a saved server (connects first); then its Files screen
 * asks for the folder.
 */
@Composable
fun SftpTargetSheet(
    count: Int,
    sessions: List<SshConnection>,
    hosts: List<ch.opumlabs.opumbrowser.ssh.SshHost>,
    onSession: (SshConnection) -> Unit,
    onHost: (ch.opumlabs.opumbrowser.ssh.SshHost) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // the sheet calls onDismiss when it has closed, also after a pick: only a plain close drops the shared files
    var picked by remember { mutableStateOf(false) }
    OpumSheet(onDismiss = { if (!picked) onDismiss() }, title = androidx.compose.ui.res.pluralStringResource(R.plurals.sftp_upload_to, count, count)) {
        @Composable
        fun Heading(text: String) = Text(
            text, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
        )
        @Composable
        fun Server(title: String, line: String, color: Int, onClick: () -> Unit) = Row(
            Modifier.fillMaxWidth().clickable { picked = true; close(); onClick() }.padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(32.dp).background(
                    if (color == 0) scheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color(color),
                    androidx.compose.foundation.shape.CircleShape,
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(SshIcons.Terminal, null, tint = if (color == 0) scheme.onSurface else androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp)) }
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (sessions.isNotEmpty()) {
            Heading(stringResource(R.string.sftp_open_sessions))
            for (c in sessions) Server(c.host.title, c.host.target.label(), c.host.color) { onSession(c) }
        }
        if (hosts.isNotEmpty()) {
            Heading(stringResource(R.string.sftp_saved_servers))
            for (h in hosts) Server(h.title, h.target.label(), h.color) { onHost(h) }
        }
        if (sessions.isEmpty() && hosts.isEmpty()) {
            Text(
                stringResource(R.string.sftp_no_servers), color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}
