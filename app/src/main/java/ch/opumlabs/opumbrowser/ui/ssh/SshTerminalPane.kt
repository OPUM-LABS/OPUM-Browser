package ch.opumlabs.opumbrowser.ui.ssh

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshKeyRowLayout
import ch.opumlabs.opumbrowser.ssh.term.TerminalSession
import ch.opumlabs.opumbrowser.ssh.term.view.TerminalView
import ch.opumlabs.opumbrowser.ssh.term.view.TerminalViewClient
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.components.Sym

/** Ctrl and Alt of the key row: pressed once they apply to the next key typed, then let go. */
class StickyKeys {
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)
}

/**
 * The connection between the terminal view and the app: tap shows the keyboard, pinch changes the text size
 * ([onTextSize]), the key row's Ctrl and Alt ([sticky]) apply to the next key.
 */
class SshViewClient(
    private val context: Context,
    private val sticky: StickyKeys,
    private val textSize: () -> Float,
    private val onTextSize: (Float) -> Unit,
) : TerminalViewClient {
    var view: TerminalView? = null

    override fun onScale(scale: Float): Float {
        if (scale < 0.9f || scale > 1.1f) {
            onTextSize((textSize() * scale).coerceIn(MIN_SP, MAX_SP))
            return 1.0f
        }
        return scale
    }

    override fun onSingleTapUp(e: MotionEvent?) {
        val v = view ?: return
        v.requestFocus()
        context.getSystemService(InputMethodManager::class.java)?.showSoftInput(v, 0)
    }

    override fun shouldBackButtonBeMappedToEscape(): Boolean = false
    override fun shouldEnforceCharBasedInput(): Boolean = true
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun isTerminalViewSelected(): Boolean = true
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false
    override fun onLongPress(event: MotionEvent?): Boolean = false

    override fun readControlKey(): Boolean = sticky.ctrl.also { if (it) sticky.ctrl = false }
    override fun readAltKey(): Boolean = sticky.alt.also { if (it) sticky.alt = false }
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean = false
    override fun onEmulatorSet() { view?.setTerminalCursorBlinkerState(true, true) }
    override fun logError(tag: String?, message: String?) = Unit
    override fun logWarn(tag: String?, message: String?) = Unit
    override fun logInfo(tag: String?, message: String?) = Unit
    override fun logDebug(tag: String?, message: String?) = Unit
    override fun logVerbose(tag: String?, message: String?) = Unit
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) = Unit
    override fun logStackTrace(tag: String?, e: Exception?) = Unit

    companion object {
        const val MIN_SP = 8f
        const val MAX_SP = 32f
    }
}

/**
 * The terminal of [connection], with the reconnect bar once it closed and the key row under it ([keyRow]; a split
 * screen shows one key row under both halves, [SshKeys]). [focused]: this terminal takes the keys (a split's other half
 * doesn't).
 */
@Composable
fun SshTerminal(
    connection: SshConnection,
    client: SshViewClient,
    sticky: StickyKeys,
    textSizePx: Int,
    keepAwake: Boolean,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
    keyRow: Boolean = true,
    focused: Boolean = true,
) {
    val state by connection.state.collectAsState()
    Column(modifier) {
        if (state == SshConnection.State.CLOSED) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        connection.closedReason ?: stringResource(R.string.ssh_closed),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    )
                    TextButton(onClick = onReconnect) { Text(stringResource(R.string.ssh_reconnect)) }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx, null).apply {
                        setTerminalViewClient(client)
                        client.view = this
                        isFocusable = true
                        isFocusableInTouchMode = true
                        // typing on a hardware keyboard leaves touch mode, and Android would lay its grey focus
                        // highlight over the whole terminal (it is the only thing that takes the keys anyway)
                        defaultFocusHighlightEnabled = false
                        setTextSize(textSizePx)
                        tag = textSizePx
                    }
                },
                update = { v ->
                    v.keepScreenOn = keepAwake
                    if (v.tag != textSizePx) { v.setTextSize(textSizePx); v.tag = textSizePx }
                    if (v.currentSession !== connection.terminal) {
                        v.attachSession(connection.terminal)
                        if (focused) v.requestFocus()
                    }
                    // a split's half tapped: the keys go to it
                    if (focused && !v.hasFocus()) v.requestFocus()
                    connection.client.view = v
                    v.onScreenUpdated()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        DisposableEffect(connection) {
            onDispose { if (connection.client.view === client.view) connection.client.view = null }
        }
        if (keyRow) SshKeyRow(connection, client, sticky)
    }
}

/** The key row on its own, for the focused half of a split screen. */
@Composable
fun SshKeys(connection: SshConnection, client: SshViewClient, sticky: StickyKeys) = SshKeyRow(connection, client, sticky)

/**
 * The keys a phone keyboard lacks (2026-12-06: set in Settings › Toolbars & controls › SSH key row): the rows of
 * [SshKeyRowLayout], the first one or two always, the others behind the arrow at the end of the last shown row. Each row
 * scrolls on its own. A long press on a key opens the settings.
 */
@Composable
private fun SshKeyRow(connection: SshConnection, client: SshViewClient, sticky: StickyKeys) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val rowsText by MainSettings.sshKeyRows.flow.collectAsState()
    val ownText by MainSettings.sshOwnKeys.flow.collectAsState()
    val shownSetting by MainSettings.sshKeyShown.flow.collectAsState()
    val own = remember(ownText) { SshKeyRowLayout.parseOwn(ownText) }
    val rows = remember(rowsText, own) { SshKeyRowLayout.parse(rowsText, own) }
    val shown = SshKeyRowLayout.shown(shownSetting, rows.size)
    var open by remember { mutableStateOf(false) }
    val more = rows.size > shown
    val paste = stringResource(R.string.ssh_paste)
    val openSettings = {
        context.startActivity(android.content.Intent(context, ch.opumlabs.opumbrowser.ui.settings.SshKeyRowSettingsActivity::class.java))
    }

    fun code(keyCode: Int) {
        if (connection.terminal.getEmulator() == null) return
        client.view?.handleKeyCode(keyCode, 0)
    }
    fun write(bytes: ByteArray) = connection.terminal.write(bytes, 0, bytes.size)
    fun press(id: Int) {
        own.firstOrNull { it.id == id }?.let { write(SshKeyRowLayout.bytesOf(it)); return }
        val key = SshKeyRowLayout.key(id) ?: return
        when (key.kind) {
            SshKeyRowLayout.Kind.ESC -> write(byteArrayOf(27))
            SshKeyRowLayout.Kind.CTRL -> sticky.ctrl = !sticky.ctrl
            SshKeyRowLayout.Kind.ALT -> sticky.alt = !sticky.alt
            SshKeyRowLayout.Kind.TAB -> write(byteArrayOf(9))
            SshKeyRowLayout.Kind.SHIFT_TAB -> write(byteArrayOf(27, '['.code.toByte(), 'Z'.code.toByte()))
            SshKeyRowLayout.Kind.ENTER -> write(byteArrayOf(13))
            SshKeyRowLayout.Kind.KEYBOARD -> {
                val v = client.view ?: return
                v.requestFocus()
                val imm = context.getSystemService(InputMethodManager::class.java) ?: return
                val shownNow = androidx.core.view.ViewCompat.getRootWindowInsets(v)?.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()) == true
                if (shownNow) imm.hideSoftInputFromWindow(v.windowToken, 0) else imm.showSoftInput(v, 0)
            }
            SshKeyRowLayout.Kind.PASTE -> connection.client.onPasteTextFromClipboard(connection.terminal)
            SshKeyRowLayout.Kind.KEY_CODE -> code(key.code)
            SshKeyRowLayout.Kind.CHAR -> client.view?.inputCodePoint(TerminalView.KEY_EVENT_SOURCE_VIRTUAL_KEYBOARD, key.code, false, false)
            SshKeyRowLayout.Kind.CTRL_LETTER -> write(byteArrayOf(key.code.toByte()))
        }
    }

    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(horizontal = 4.dp, vertical = 2.dp)) {
        val visible = if (open) rows.size else shown
        for (r in 0 until visible) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (id in rows[r]) {
                        val ownKey = own.firstOrNull { it.id == id }
                        val key = SshKeyRowLayout.key(id)
                        val label = ownKey?.label ?: if (key?.kind == SshKeyRowLayout.Kind.PASTE) paste else key?.label ?: continue
                        val on = (key?.kind == SshKeyRowLayout.Kind.CTRL && sticky.ctrl) || (key?.kind == SshKeyRowLayout.Kind.ALT && sticky.alt)
                        KeyButton(label, keyDescription(id, ownKey), on, onLongClick = openSettings) { press(id) }
                    }
                }
                // the arrow for the rows behind it, at the end of the last row shown
                if (more && r == visible - 1) {
                    // the extra rows open above the keyboard, so the row grows upward: up opens, down closes
                    KeyButton(
                        "", stringResource(if (open) R.string.ssh_key_less else R.string.ssh_key_more),
                        onLongClick = openSettings, modifier = Modifier.padding(start = 2.dp),
                        icon = if (open) Sym.KeyboardArrowDown else Sym.KeyboardArrowUp,
                    ) { open = !open }
                }
            }
        }
    }
}

/** What TalkBack says for a key whose label is a sign. */
@Composable
private fun keyDescription(id: Int, own: SshKeyRowLayout.OwnKey?): String? {
    if (own != null) return null
    return when (id) {
        10 -> stringResource(R.string.ssh_key_left)
        11 -> stringResource(R.string.ssh_key_up)
        12 -> stringResource(R.string.ssh_key_down)
        13 -> stringResource(R.string.ssh_key_right)
        6 -> stringResource(R.string.ssh_key_enter)
        7 -> stringResource(R.string.ssh_key_keyboard)
        else -> null
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun KeyButton(
    label: String,
    description: String? = null,
    on: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.clip(RoundedCornerShape(8.dp))
            .background(if (on) scheme.primary else scheme.surfaceContainerHighest)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .height(44.dp).widthIn(min = 44.dp).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (on) scheme.onPrimary else scheme.onSurface)
        } else {
            Text(
                label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge,
                color = if (on) scheme.onPrimary else scheme.onSurface, maxLines = 1,
            )
        }
    }
}
