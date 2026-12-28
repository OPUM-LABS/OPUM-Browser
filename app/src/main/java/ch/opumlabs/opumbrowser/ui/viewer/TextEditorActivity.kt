package ch.opumlabs.opumbrowser.ui.viewer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.URLUtil
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.dialog.DialogSaveConfirm
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.OutsideIntents
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import ch.opumlabs.opumbrowser.ui.components.BubbleMenu
import ch.opumlabs.opumbrowser.ui.components.BubbleMenuItem
import ch.opumlabs.opumbrowser.ui.components.EmptyState
import ch.opumlabs.opumbrowser.ui.components.OpumMessage
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.io.File
import kotlin.math.roundToInt

/**
 * The text editor (2026-12-17, grown out of the text viewer as the photo editor out of the picture viewer): opens a file
 * path or content address (`EXTRA_PATH`, or the intent's data from another app's "Edit with"), a page address (read
 * only: saved as a copy), a file on a server over an open SSH session ([EXTRA_SSH] with the server's path), or nothing
 * for a new text. Undo and redo, find and replace, line numbers and colours for source files, wrap on or off. The file
 * is saved as it was stored (line ends, character set); a file that can't be written is saved as a copy. Leaving with
 * changes asks first. Hands back [RESULT_OK] once it saved, so the viewer reads the file again.
 */
class TextEditorActivity : OpumComposeActivity() {

    companion object {
        const val EXTRA_PATH = TextViewerActivity.EXTRA_PATH
        const val EXTRA_NAME = TextViewerActivity.EXTRA_NAME
        const val EXTRA_REFERER = TextViewerActivity.EXTRA_REFERER
        /** The id of the open SSH session ([SshSessions]) whose server holds the file at `EXTRA_PATH`. */
        const val EXTRA_SSH = "EXTRA_SSH"

        private const val DRAFT_KEY = "draft_key"
        private const val DRAFT_SAME = "draft_same"
        private const val DRAFT_NAME = "draft_name"
        private const val DRAFT_LEAVE = "draft_leave"
        private const val DRAFT_CRLF = "draft_crlf"
        private const val DRAFT_CHARSET = "draft_charset"
        private const val DRAFT_BOM = "draft_bom"
        private const val DRAFT_PLACE = "draft_place"

        /** The longest text that is edited, in bytes (a bigger one opens in the viewer only). */
        private const val LIMIT = 2 * 1024 * 1024
        /** Colours stop above this many characters, so typing stays quick. */
        private const val INK_LIMIT = 150_000
        private const val BASE_SP = 16f
        private const val SOURCE_SP = 13f
        private const val TEXT_MIN = 50
        private const val TEXT_MAX = 300

        /** Opens [path] (a file path, content address or page address) in the editor. */
        fun intent(context: Context, path: String?, name: String? = null, referer: String? = null): Intent =
            Intent(context, TextEditorActivity::class.java).putExtra(EXTRA_PATH, path).putExtra(EXTRA_NAME, name).putExtra(EXTRA_REFERER, referer)

        /** Opens the file at [remotePath] on the server of SSH session [session]. */
        fun forServer(context: Context, session: Long, remotePath: String, name: String): Intent =
            Intent(context, TextEditorActivity::class.java).putExtra(EXTRA_SSH, session).putExtra(EXTRA_PATH, remotePath).putExtra(EXTRA_NAME, name)
    }

    /** Where the text comes from and goes to. */
    private sealed class Place {
        /** A file path or content address on the phone. */
        data class Local(val address: String) : Place()
        /** A web address: read only. */
        data class Web(val address: String, val referer: String?) : Place()
        /** A file on the server of SSH session [session]. */
        data class Server(val session: Long, val path: String, val host: String) : Place()
        /** A new text, not saved yet. */
        data object New : Place()
    }

    private class Loaded(val text: String?, val format: TextEdits.Format?, val name: String?, val tooBig: Boolean, val failed: String?)

    private var place: Place by mutableStateOf(Place.New)
    private var name by mutableStateOf<String?>(null)
    private var doc by mutableStateOf<TextFieldState?>(null)
    private var format: TextEdits.Format = TextEdits.Format(false, Charsets.UTF_8, false)
    /** The text as last saved or opened; the dot in the title shows while the text differs. */
    private var savedText by mutableStateOf("")
    private var loading by mutableStateOf(false)
    private var message by mutableStateOf<String?>(null)
    private var textPercent by mutableIntStateOf(ReadSettings.textSize.value)
    private var loadToken = 0
    /** Leave once the copy asked for on the way out was saved. */
    private var finishAfterSave = false
    private var createLauncher: androidx.activity.result.ActivityResultLauncher<String>? = null
    /** Where finding goes on after a replace (the places are found again then). */
    private var findFrom = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        if (!OutsideIntents.screen(this)) { super.onCreate(savedInstanceState); finish(); return }
        textPercent = ReadSettings.textSize.value.coerceIn(TEXT_MIN, TEXT_MAX)
        val restored = savedInstanceState != null && restoreDraft(savedInstanceState)
        if (!restored) readIntent(intent)
        super.onCreate(savedInstanceState)
        ScreenUtil.applyScreenOrientation(this)
        if (!restored) {
            dropOldDrafts()
            load()
        }
    }

    // ---- the draft: kept when Android ends the app in the background ----

    /** The name of this screen's draft files in the cache; the text can be 2 MB, too big for the Bundle. */
    private var draftKey: String? = null

    private fun draftDir() = File(cacheDir, "editor-drafts")

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val state = doc ?: return
        try {
            val key = draftKey ?: java.util.UUID.randomUUID().toString().also { draftKey = it }
            val dir = draftDir().apply { mkdirs() }
            val text = state.text.toString()
            File(dir, "$key.text").writeText(text)
            val same = text == savedText
            File(dir, "$key.saved").let { if (same) it.delete() else it.writeText(savedText) }
            outState.putString(DRAFT_KEY, key)
            outState.putBoolean(DRAFT_SAME, same)
            outState.putString(DRAFT_NAME, name)
            outState.putBoolean(DRAFT_LEAVE, finishAfterSave)
            outState.putBoolean(DRAFT_CRLF, format.crlf)
            outState.putString(DRAFT_CHARSET, format.charset.name())
            outState.putBoolean(DRAFT_BOM, format.bom)
            when (val at = place) {
                is Place.Local -> outState.putStringArray(DRAFT_PLACE, arrayOf("local", at.address))
                is Place.Web -> outState.putStringArray(DRAFT_PLACE, arrayOf("web", at.address, at.referer.orEmpty()))
                is Place.Server -> outState.putStringArray(DRAFT_PLACE, arrayOf("server", at.session.toString(), at.path, at.host))
                Place.New -> outState.putStringArray(DRAFT_PLACE, arrayOf("new"))
            }
        } catch (e: Exception) {
            AppLog.skipped("TextEditorActivity.saveDraft", e)
        }
    }

    /** Puts back the text, its file and a pending "Save as" from the draft; false when there is none. */
    private fun restoreDraft(state: Bundle): Boolean {
        val key = state.getString(DRAFT_KEY) ?: return false
        val dir = draftDir()
        return try {
            val text = File(dir, "$key.text").readText()
            val saved = if (state.getBoolean(DRAFT_SAME)) text else File(dir, "$key.saved").readText()
            val where = state.getStringArray(DRAFT_PLACE) ?: return false
            place = when (where.firstOrNull()) {
                "local" -> Place.Local(where[1])
                "web" -> Place.Web(where[1], where[2].ifEmpty { null })
                "server" -> Place.Server(where[1].toLong(), where[2], where[3])
                else -> Place.New
            }
            name = state.getString(DRAFT_NAME)
            finishAfterSave = state.getBoolean(DRAFT_LEAVE)
            format = TextEdits.Format(
                state.getBoolean(DRAFT_CRLF),
                runCatching { java.nio.charset.Charset.forName(state.getString(DRAFT_CHARSET)) }.getOrDefault(Charsets.UTF_8),
                state.getBoolean(DRAFT_BOM),
            )
            savedText = saved
            doc = TextFieldState(text)
            draftKey = key
            true
        } catch (e: Exception) {
            AppLog.skipped("TextEditorActivity.restoreDraft", e)
            false
        } finally {
            File(dir, "$key.text").delete()
            File(dir, "$key.saved").delete()
        }
    }

    /** Drafts of screens that never came back (the user swiped the app away): gone after a day. */
    private fun dropOldDrafts() {
        val old = System.currentTimeMillis() - 24 * 3600_000L
        draftDir().listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
    }

    private fun readIntent(intent: Intent) {
        val data = intent.data
        val path = data?.toString() ?: intent.getStringExtra(EXTRA_PATH)
        val session = intent.getLongExtra(EXTRA_SSH, -1L)
        name = if (data != null) null else intent.getStringExtra(EXTRA_NAME)
        place = when {
            path.isNullOrEmpty() -> Place.New
            session >= 0 -> Place.Server(session, path, SshSessions.get(session)?.host?.title.orEmpty())
            URLUtil.isNetworkUrl(path) -> Place.Web(path, intent.getStringExtra(EXTRA_REFERER))
            else -> Place.Local(path)
        }
    }

    override fun onPause() {
        super.onPause()
        ReadSettings.edit(applicationContext) { set(ReadSettings.textSize, textPercent) }
    }

    override fun onDestroy() {
        loadToken++
        if (isFinishing) draftKey?.let { key -> File(draftDir(), "$key.text").delete(); File(draftDir(), "$key.saved").delete() }
        super.onDestroy()
    }

    private val dirty: Boolean get() = doc?.text?.let { !it.contentEquals(savedText) } ?: false

    // ---- reading and writing ----

    private fun load() {
        val at = place
        val token = ++loadToken
        message = null
        if (at is Place.New) {
            if (name == null) name = getString(R.string.text_new_name) + ".txt"
            format = TextEdits.Format(false, Charsets.UTF_8, false)
            savedText = ""
            doc = TextFieldState("")
            return
        }
        doc = null
        loading = true
        val context = applicationContext
        val given = name
        lifecycleScope.launchWork(context, "TextEditor.load", {
            try {
                val shown = given?.takeIf { it.isNotBlank() } ?: when (at) {
                    is Place.Server -> at.path.substringAfterLast('/')
                    is Place.Local -> FileNames.shownName(context, at.address)
                    is Place.Web -> FileNames.shownName(context, at.address)
                    Place.New -> null
                }
                val bytes = when (at) {
                    is Place.Local -> StreamUtil.openUriInput(context, at.address)?.use { StreamUtil.readUpTo(it, LIMIT + 1) }
                    is Place.Web -> StreamUtil.download(context, at.address, at.referer, LIMIT + 1)
                    is Place.Server -> readServer(at)
                    Place.New -> ByteArray(0)
                } ?: throw java.io.IOException("nothing read") // a failed download is no empty text
                if (bytes.size > LIMIT) Loaded(null, null, shown, true, null)
                else TextEdits.open(bytes, StreamUtil::guessCharset).let { (text, f) -> Loaded(text, f, shown, false, null) }
            } catch (e: Exception) {
                AppLog.skipped("TextEditorActivity.load", e)
                Loaded(null, null, given, false, reason(e))
            } catch (_: OutOfMemoryError) {
                Loaded(null, null, given, true, null)
            }
        }) { result ->
            if (token != loadToken) return@launchWork
            loading = false
            name = result.name ?: name
            when {
                result.tooBig -> message = getString(R.string.text_too_big)
                result.text == null -> message = result.failed ?: getString(R.string.text_open_failed)
                else -> {
                    format = result.format ?: format
                    savedText = result.text
                    doc = TextFieldState(result.text)
                    // bytes that are no text in its character set would change on saving: the file stays as it is
                    if (!format.exact) OpumMessage.show(this, getString(R.string.text_not_exact))
                }
            }
        }
    }

    private fun readServer(at: Place.Server): ByteArray {
        val connection = SshSessions.get(at.session) ?: throw ServerGone()
        val channel = connection.openSftp() ?: throw ServerGone()
        try {
            return channel.get(at.path).use { StreamUtil.readUpTo(it, LIMIT + 1) }
        } finally {
            Thread { try { channel.disconnect() } catch (_: Exception) {} }.start()
        }
    }

    private class ServerGone : java.io.IOException("session closed")
    private class ReadOnly : java.io.IOException("read only")

    private fun reason(e: Exception): String = when (e) {
        is ServerGone -> getString(R.string.text_server_gone)
        is com.jcraft.jsch.SftpException -> ch.opumlabs.opumbrowser.ssh.SftpTransfers.reasonOf(this, e)
        else -> getString(R.string.text_open_failed)
    }

    /** Saves to where the text came from; a new text, a page or a file that can't be written is saved as a copy. */
    /** A save is running: another one waits for it (two could write the same temp file, the older text last). */
    private var saving = false

    private fun save(andLeave: Boolean = false) {
        val state = doc ?: return
        if (saving) return
        val at = place
        if (at is Place.New || at is Place.Web || !format.exact) { saveAs(andLeave); return }
        val text = state.text.toString()
        val bytes = encode(text)
        val context = applicationContext
        saving = true
        lifecycleScope.launchWork(context, "TextEditor.save", {
            try {
                when (at) {
                    is Place.Local -> {
                        writeLocal(context, at.address, bytes)
                        ch.opumlabs.opumbrowser.db.book.DbBookDown.forgetCheck(context, at.address)
                    }
                    is Place.Server -> writeServer(at, bytes)
                    else -> Unit
                }
                null
            } catch (e: Exception) {
                AppLog.skipped("TextEditorActivity.save", e)
                e
            }
        }) { failure ->
            saving = false
            when {
                failure == null -> saved(text, andLeave)
                failure is ReadOnly || failure is SecurityException -> {
                    OpumMessage.show(this, getString(R.string.text_read_only))
                    saveAs(andLeave)
                }
                else -> OpumMessage.show(this, if (failure is ServerGone) getString(R.string.text_server_gone) else getString(R.string.save_fail))
            }
        }
    }

    /**
     * [text] as the file stores it. Characters its character set can't hold (an emoji in a windows-1252 file) would be
     * saved as "?": then the file becomes UTF-8, and the user is told.
     */
    private fun encode(text: String): ByteArray {
        if (!format.charset.newEncoder().canEncode(text)) {
            OpumMessage.show(this, getString(R.string.text_saved_utf8, format.charset.displayName()))
            format = TextEdits.Format(format.crlf, Charsets.UTF_8, false)
        }
        return TextEdits.save(text, format)
    }

    private fun saved(text: String, andLeave: Boolean) {
        savedText = text
        setResult(RESULT_OK)
        if (andLeave) finish() else OpumMessage.show(this, getString(R.string.text_saved))
    }

    private fun writeLocal(context: Context, address: String, bytes: ByteArray) {
        if (MainUri.isContentUri(address)) {
            val uri = Uri.parse(address)
            val out = try {
                context.contentResolver.openOutputStream(uri, "wt")
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: UnsupportedOperationException) {
                null
            } catch (_: java.io.FileNotFoundException) {
                throw ReadOnly()
            }
            if (out != null) { out.use { it.write(bytes) }; return }
            // no "wt" here: "w" need not cut the file, so a shorter text could keep the old end; cut it after writing
            val descriptor = try {
                context.contentResolver.openFileDescriptor(uri, "w")
            } catch (_: java.io.FileNotFoundException) {
                throw ReadOnly()
            } ?: throw ReadOnly()
            descriptor.use {
                java.io.FileOutputStream(it.fileDescriptor).use { stream ->
                    stream.write(bytes)
                    try { stream.channel.truncate(bytes.size.toLong()) } catch (e: java.io.IOException) { AppLog.skipped("TextEditorActivity.truncate", e) }
                }
            }
            return
        }
        val file = File(if (address.startsWith("file:")) Uri.parse(address).path.orEmpty() else address)
        if (!file.canWrite()) throw ReadOnly()
        // written beside it first, so a full disk can't leave half a file
        // a folder that can't take a new file (but the file can be written): in place then
        if (file.parentFile?.canWrite() == false) { file.writeBytes(bytes); return }
        val temp = File(file.parentFile, ".${file.name}.saving")
        try {
            temp.writeBytes(bytes)
            // the file's own permissions, not the new file's defaults
            try {
                java.nio.file.Files.setPosixFilePermissions(temp.toPath(), java.nio.file.Files.getPosixFilePermissions(file.toPath()))
            } catch (e: Exception) {
                AppLog.skipped("TextEditorActivity.permissions", e)
            }
            if (!temp.renameTo(file)) { file.writeBytes(bytes); temp.delete() }
        } catch (e: java.io.IOException) {
            temp.delete()
            if (!file.canWrite()) throw ReadOnly() else throw e
        }
    }

    /**
     * Written beside the file first and then renamed over it, so a dropped connection can't leave half a file on the
     * server. Written in place when that would change the file: a link, a file owned by someone else, a folder that
     * can't be written.
     */
    private fun writeServer(at: Place.Server, bytes: ByteArray) {
        val connection = SshSessions.get(at.session) ?: throw ServerGone()
        val channel = connection.openSftp() ?: throw ServerGone()
        val overwrite = com.jcraft.jsch.ChannelSftp.OVERWRITE
        fun inPlace() = channel.put(java.io.ByteArrayInputStream(bytes), at.path, overwrite)
        try {
            val old = try { channel.lstat(at.path) } catch (_: com.jcraft.jsch.SftpException) { null }
            if (old == null || old.isLink) { inPlace(); return }
            val slash = at.path.lastIndexOf('/')
            val temp = at.path.substring(0, slash + 1) + "." + at.path.substring(slash + 1) + ".opum-saving"
            try {
                channel.put(java.io.ByteArrayInputStream(bytes), temp, overwrite)
            } catch (_: com.jcraft.jsch.SftpException) {
                try { channel.rm(temp) } catch (_: com.jcraft.jsch.SftpException) {}
                inPlace()
                return
            }
            if (channel.lstat(temp).uId != old.uId) {
                channel.rm(temp)
                inPlace()
                return
            }
            try { channel.chmod(old.permissions and 0xFFF, temp) } catch (_: com.jcraft.jsch.SftpException) {}
            try {
                channel.rename(temp, at.path) // posix-rename where the server has it: replaces the file at once
            } catch (_: com.jcraft.jsch.SftpException) {
                // older servers refuse to rename over a file; the new text is safe in the temp file meanwhile
                channel.rm(at.path)
                channel.rename(temp, at.path)
            }
        } finally {
            Thread { try { channel.disconnect() } catch (_: Exception) {} }.start()
        }
    }

    /** Asks for a place for a copy (the system's file picker), then saves there and goes on with that file. */
    private fun saveAs(andLeave: Boolean = false) {
        if (doc == null) return
        finishAfterSave = andLeave
        val suggested = name?.takeIf { it.isNotBlank() }?.let { if (it.contains('.')) it else "$it.txt" } ?: (getString(R.string.text_new_name) + ".txt")
        try {
            createLauncher?.launch(suggested)
        } catch (e: Exception) {
            AppLog.skipped("TextEditorActivity.saveAs", e)
            OpumMessage.show(this, getString(R.string.save_fail))
        }
    }

    private fun savedAs(uri: Uri?) {
        val state = doc ?: return
        if (uri == null || saving) { finishAfterSave = false; return }
        AppIntents.keepUriPermission(applicationContext, uri)
        val text = state.text.toString()
        val bytes = encode(text)
        val context = applicationContext
        val leave = finishAfterSave
        finishAfterSave = false
        saving = true
        lifecycleScope.launchWork(context, "TextEditor.saveAs", {
            try { writeLocal(context, uri.toString(), bytes); true } catch (e: Exception) { AppLog.skipped("TextEditorActivity.savedAs", e); false }
        }) { ok ->
            saving = false
            if (!ok) { OpumMessage.show(this, getString(R.string.save_fail)); return@launchWork }
            place = Place.Local(uri.toString())
            name = FileNames.shownName(applicationContext, uri.toString()) ?: name
            saved(text, leave)
        }
    }

    private fun leave() {
        if (!dirty) { finish(); return }
        DialogSaveConfirm(this, object : DialogSeekListener {
            override fun onValue(newValue: Int) { if (newValue == 0) save(andLeave = true) else finish() }
        })
    }

    private fun share() {
        val text = doc?.text?.toString() ?: return
        val file = name?.takeIf { it.contains('.') } ?: "${name ?: "text"}.txt"
        lifecycleScope.launchWork(applicationContext, "TextEditor.share", {
            FileNames.shareCopy(applicationContext, file, text)
        }) { path -> if (path != null) AppIntents.shareFile(0, this, path, null, "text/plain") }
    }

    /** Starts over with [next] (a picked file, or a new text), after asking about unsaved changes. */
    private fun open(next: Place, nextName: String?) {
        fun go() {
            place = next
            name = nextName
            load()
        }
        if (!dirty) { go(); return }
        DialogSaveConfirm(this, object : DialogSeekListener {
            override fun onValue(newValue: Int) { if (newValue == 0) save() else go() }
        })
    }

    // ---- screen ----

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val state = doc
        val at = place
        val code = remember(name) { TextEdits.codeOf(name) }
        val source = code != TextEdits.Code.PLAIN && code != TextEdits.Code.MARKDOWN
        var wrap by remember { mutableStateOf(ReadSettings.textWrap.value) }
        var numbers by remember(source) { mutableStateOf(source) }
        var menu by remember { mutableStateOf(false) }
        var sizeSheet by remember { mutableStateOf(false) }
        val finder = remember { TextFinder() }
        var replaceWith by remember { mutableStateOf("") }
        val scroll = rememberScrollState()
        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
        createLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { savedAs(it) }
        val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                AppIntents.keepUriPermission(applicationContext, uri)
                open(Place.Local(uri.toString()), null)
            }
        }

        BackHandler { if (finder.open) finder.close() else leave() }

        // the places found, again whenever the text or the word changes
        LaunchedEffect(state, finder.query) {
            if (state == null) return@LaunchedEffect
            snapshotFlow { state.text }.collectLatest { text ->
                val query = finder.query
                if (query.isEmpty()) {
                    if (finder.places.isNotEmpty()) finder.places = IntArray(0)
                    finder.current = -1
                    return@collectLatest
                }
                delay(150)
                // up to 2 MB: not on the main thread
                val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { TextRows.find(text.toString(), query) }
                val before = if (finder.at >= 0) finder.at else findFrom
                finder.places = found
                finder.current = if (found.isEmpty()) -1 else found.indexOfFirst { it >= before }.let { if (it < 0) 0 else it }
            }
        }
        // the current place in view
        LaunchedEffect(finder.at, layout) {
            val place = finder.at
            val l = layout ?: return@LaunchedEffect
            if (place < 0 || place > l.layoutInput.text.length) return@LaunchedEffect
            val top = l.getLineTop(l.getLineForOffset(place)).roundToInt()
            val bottom = l.getLineBottom(l.getLineForOffset(place)).roundToInt()
            if (top < scroll.value || bottom > scroll.value + scroll.viewportSize) scroll.animateScrollTo((top - scroll.viewportSize / 4).coerceAtLeast(0))
        }

        val scheme = MaterialTheme.colorScheme
        val ink = remember(scheme) { InkSet(scheme.primary, scheme.tertiary, scheme.secondary, scheme.outline, scheme.tertiaryContainer, scheme.primary, scheme.onPrimary) }
        // one transformation for good: a new one makes the field restart the keyboard, which then loses letters; the
        // find marks are read inside (the field follows what it reads)
        val colours = remember(code, ink) {
            OutputTransformation {
                val places = finder.places
                val current = finder.current
                val length = finder.query.length
                if (code != TextEdits.Code.PLAIN && this.length <= INK_LIMIT) {
                    for (piece in TextEdits.inks(asCharSequence(), code)) {
                        val colour = when (piece.kind) {
                            InkKind.TAG -> ink.tag
                            InkKind.NAME -> ink.name
                            InkKind.VALUE -> ink.value
                            InkKind.COMMENT -> ink.comment
                        }
                        if (piece.end > piece.start && piece.end <= this.length) addStyle(SpanStyle(color = colour), piece.start, piece.end)
                    }
                }
                for ((k, p) in places.withIndex()) {
                    if (p + length > this.length) break
                    val now = k == current
                    addStyle(SpanStyle(background = if (now) ink.current else ink.place, color = if (now) ink.onCurrent else Color.Unspecified), p, p + length)
                }
            }
        }

        Surface(Modifier.fillMaxSize(), color = scheme.surface) {
            Column(Modifier.fillMaxSize().imePadding()) {
                // top bar: back, name, undo, redo, save, more
                Surface(color = scheme.surfaceContainer) {
                    Box(Modifier.statusBarsPadding().displayCutoutPadding().heightIn(min = 64.dp), contentAlignment = Alignment.Center) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { leave() }) { Icon(Sym.ArrowBack, contentDescription = stringResource(R.string.navigate_up)) }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    (if (dirty) "• " else "") + (name ?: stringResource(R.string.text_editor)),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium,
                                )
                                if (at is Place.Server && at.host.isNotEmpty()) {
                                    Text(at.host, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                            }
                            val undo = state?.undoState
                            IconButton(onClick = { undo?.undo() }, enabled = undo?.canUndo == true) {
                                Icon(painterResource(R.drawable.outline_undo_white_24), stringResource(R.string.a11y_undo))
                            }
                            IconButton(onClick = { undo?.redo() }, enabled = undo?.canRedo == true) {
                                Icon(painterResource(R.drawable.outline_redo_white_24), stringResource(R.string.a11y_redo))
                            }
                            IconButton(onClick = { save() }, enabled = state != null && (dirty || at is Place.New || at is Place.Web)) {
                                Icon(painterResource(R.drawable.outline_file_save_black_24), stringResource(R.string.save))
                            }
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.more_options)) }
                                BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                                    BubbleMenuItem(stringResource(R.string.text_find_replace), { menu = false; finder.open = true }, R.drawable.outline_find_in_page_black_24, enabled = state != null)
                                    BubbleMenuItem(stringResource(R.string.text_save_as), { menu = false; saveAs() }, R.drawable.outline_file_save_black_24, enabled = state != null)
                                    BubbleMenuItem(stringResource(R.string.share), { menu = false; share() }, R.drawable.outline_share_black_24, enabled = state != null)
                                    BubbleMenuItem(stringResource(R.string.open_file), {
                                        menu = false
                                        try { openDoc.launch(arrayOf("text/*", "application/json", "application/xml", "application/javascript")) } catch (e: Exception) { AppLog.skipped("TextEditorActivity.open", e) }
                                    }, R.drawable.outline_folder_open_black_24)
                                    BubbleMenuItem(stringResource(R.string.text_new), { menu = false; open(Place.New, null) }, R.drawable.outline_description_black_24)
                                    BubbleMenuItem(stringResource(R.string.text_wrap), {
                                        menu = false
                                        wrap = !wrap
                                        ReadSettings.edit(applicationContext) { set(ReadSettings.textWrap, wrap) }
                                    }, R.drawable.outline_wrap_text_black_24, checked = wrap)
                                    BubbleMenuItem(stringResource(R.string.text_line_numbers), { menu = false; numbers = !numbers }, R.drawable.outline_view_headline_black_24, checked = numbers)
                                    BubbleMenuItem(stringResource(R.string.text_size), { menu = false; sizeSheet = true }, R.drawable.outline_text_fields_black_24)
                                }
                            }
                        }
                    }
                }
                if (finder.open && state != null) ReplaceBar(finder, replaceWith, { replaceWith = it }, state)

                Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
                    when {
                        state != null -> {
                            val size = (if (source) SOURCE_SP else BASE_SP) * textPercent / 100f
                            val style = TextStyle(
                                fontSize = size.sp, lineHeight = (size * 1.4f).sp, color = scheme.onSurface,
                                fontFamily = if (source) FontFamily.Monospace else FontFamily.Default,
                            )
                            Row(Modifier.fillMaxSize()) {
                                if (numbers) Gutter(layout, scroll, style.copy(color = scheme.outline, fontSize = (size * 0.85f).sp))
                                Editor(state, style, wrap, source, scroll, colours) { layout = it }
                            }
                        }
                        loading -> Spinner(Modifier.align(Alignment.Center))
                        else -> EmptyState(
                            R.drawable.outline_description_black_24, message ?: stringResource(R.string.text_editor), modifier = Modifier.align(Alignment.Center).padding(24.dp),
                            action = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (at is Place.Local || at is Place.Web) OutlinedButton(onClick = {
                                        startActivity(Intent(this@TextEditorActivity, TextViewerActivity::class.java).putExtra(TextViewerActivity.EXTRA_PATH, (at as? Place.Local)?.address ?: (at as Place.Web).address))
                                        finish()
                                    }) { Text(stringResource(R.string.txt_viewer)) }
                                    Button(onClick = { load() }) { Text(stringResource(R.string.refresh)) }
                                }
                            },
                        )
                    }
                }
            }
        }

        if (sizeSheet) {
            ModalBottomSheet(onDismissRequest = { sizeSheet = false }) {
                Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
                    Text(stringResource(R.string.text_size) + ": $textPercent%", style = MaterialTheme.typography.titleMedium)
                    AppSlider(
                        value = textPercent.toFloat(),
                        onValueChange = { textPercent = it.roundToInt().coerceIn(TEXT_MIN, TEXT_MAX) },
                        valueRange = TEXT_MIN.toFloat()..TEXT_MAX.toFloat(),
                    )
                    TextButton(onClick = { textPercent = 100 }) { Text(stringResource(R.string.reset)) }
                }
            }
        }
    }

    private class InkSet(val tag: Color, val name: Color, val value: Color, val comment: Color, val place: Color, val current: Color, val onCurrent: Color)

    @Composable
    private fun Editor(
        state: TextFieldState, style: TextStyle, wrap: Boolean, source: Boolean, scroll: ScrollState,
        colours: OutputTransformation, onLayout: (TextLayoutResult?) -> Unit,
    ) {
        val field: @Composable (Modifier) -> Unit = { modifier ->
            BasicTextField(
                state = state,
                modifier = modifier,
                textStyle = style,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    capitalization = if (source) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
                    autoCorrectEnabled = !source,
                ),
                outputTransformation = colours,
                scrollState = scroll,
                onTextLayout = { result -> onLayout(result()) },
                decorator = TextFieldDecorator { inner -> Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) { inner() } },
            )
        }
        if (wrap) {
            field(Modifier.fillMaxSize())
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = maxWidth
                Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                    field(Modifier.widthIn(min = width).fillMaxHeight())
                }
            }
        }
    }

    /**
     * The line numbers beside the text, at the first row of each line (a wrapped line has one number). Drawn from the
     * text's layout alone.
     */
    @Composable
    private fun Gutter(layout: TextLayoutResult?, scroll: ScrollState, style: TextStyle) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val lines = layout?.layoutInput?.text?.text?.let { remember(it) { Lines(it) } }
        val digits = ((lines?.breaks?.size ?: 0) + 1).toString().length.coerceAtLeast(2)
        val width = with(density) { (measurer.measure("0".repeat(digits), style).size.width + 12.dp.roundToPx()).toDp() }
        Canvas(Modifier.width(width).fillMaxHeight()) {
            val l = layout ?: return@Canvas
            val shown = lines ?: return@Canvas
            val top = 8.dp.toPx()
            val first = l.getLineForVerticalPosition(scroll.value.toFloat())
            val last = l.getLineForVerticalPosition(scroll.value + size.height)
            for (row in first..last) {
                val start = l.getLineStart(row)
                if (start != 0 && (start > shown.text.length || shown.text[start - 1] != '\n')) continue
                val measured = measurer.measure(TextEdits.lineAt(shown.breaks, start).toString(), style)
                val y = top + l.getLineBaseline(row) - scroll.value - measured.firstBaseline
                if (y > size.height) break
                drawText(measured, topLeft = Offset(size.width - measured.size.width - 6.dp.toPx(), y))
            }
        }
    }

    private class Lines(val text: String) {
        val breaks = TextEdits.breaks(text)
    }

    /** Find (word, places, up / down) and replace (with, this one, all). */
    @Composable
    private fun ReplaceBar(finder: TextFinder, with: String, onWith: (String) -> Unit, state: TextFieldState) {
        val scheme = MaterialTheme.colorScheme
        val clear = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        )
        Surface(color = scheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                FindBar(finder)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = with, onValueChange = onWith, singleLine = true,
                        placeholder = { Text(stringResource(R.string.text_replace_with)) },
                        modifier = Modifier.weight(1f).padding(start = 48.dp), colors = clear,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { replaceOne(finder, with, state) }),
                    )
                    TextButton(onClick = { replaceOne(finder, with, state) }, enabled = finder.at >= 0) { Text(stringResource(R.string.text_replace)) }
                    TextButton(onClick = { replaceAll(finder, with, state) }, enabled = finder.places.isNotEmpty()) { Text(stringResource(R.string.text_replace_all)) }
                }
            }
        }
    }

    private fun replaceOne(finder: TextFinder, with: String, state: TextFieldState) {
        val at = finder.at
        val length = finder.query.length
        if (at < 0 || at + length > state.text.length) return
        if (!state.text.subSequence(at, at + length).toString().equals(finder.query, ignoreCase = true)) return
        state.edit { replace(at, at + length, with) }
        // the next place, once the places were found again
        findFrom = at + with.length
        finder.places = IntArray(0)
        finder.current = -1
    }

    private fun replaceAll(finder: TextFinder, with: String, state: TextFieldState) {
        // found again in the text as it is now (the list can be from before the last edit, and stops at 10,000)
        val places = TextRows.find(state.text.toString(), finder.query, Int.MAX_VALUE)
        val length = finder.query.length
        if (places.isEmpty()) return
        state.edit {
            for (k in places.indices.reversed()) {
                val p = places[k]
                if (p + length <= this.length) replace(p, p + length, with)
            }
        }
        OpumMessage.show(this, resources.getQuantityString(R.plurals.text_replaced, places.size, places.size))
    }
}
