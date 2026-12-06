package ch.opumlabs.opumbrowser.ui.ssh

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import ch.opumlabs.opumbrowser.ssh.SshConnection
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

/** The tabs of the open sessions, a + for another one, and the way back to the web. */
@Composable
fun SshTabRow(
    sessions: List<SshConnection>,
    front: Long?,
    onPick: (SshConnection) -> Unit,
    onClose: (SshConnection) -> Unit,
    onNew: () -> Unit,
    onWeb: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // icons and the Web button take the theme's text colour (the row has no Surface around it)
    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
    Row(
        Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (c in sessions) {
                val chosen = c.id == front
                val state by c.state.collectAsState()
                val closed = state == SshConnection.State.CLOSED
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (chosen) scheme.secondaryContainer else scheme.surfaceContainerHigh)
                        .clickable { onPick(c) }
                        .semantics { selected = chosen; role = Role.Tab }
                        .heightIn(min = 40.dp)
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WorkspaceDot(c.host.color, 10.dp)
                    Text(
                        c.host.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (closed) scheme.onSurfaceVariant else if (chosen) scheme.onSecondaryContainer else scheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp).widthIn(max = 160.dp),
                    )
                    val closeLabel = stringResource(R.string.ssh_close_session)
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(50)).clickable { onClose(c) }
                            .semantics { contentDescription = closeLabel },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Sym.Close, null, Modifier.size(16.dp)) }
                }
            }
        }
        val newLabel = stringResource(R.string.ssh_new_session)
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(50)).clickable(onClick = onNew).semantics { contentDescription = newLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(Sym.Add, null) }
        WebButton(onWeb)
    }
    }
}

/** The globe that goes back to the browser, where it was left. */
@Composable
fun WebButton(onWeb: () -> Unit) {
    val label = stringResource(R.string.ssh_web_back)
    Row(
        Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onWeb).semantics { contentDescription = label }
            .heightIn(min = 44.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SshIcons.Web, null, Modifier.size(22.dp))
        Text(stringResource(R.string.ssh_web), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
    }
}

/** The terminal of [connection], with the reconnect bar once it closed and the key row under it. */
@Composable
fun SshTerminal(
    connection: SshConnection,
    client: SshViewClient,
    sticky: StickyKeys,
    textSizePx: Int,
    keepAwake: Boolean,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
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
                        setTextSize(textSizePx)
                        tag = textSizePx
                    }
                },
                update = { v ->
                    v.keepScreenOn = keepAwake
                    if (v.tag != textSizePx) { v.setTextSize(textSizePx); v.tag = textSizePx }
                    if (v.currentSession !== connection.terminal) {
                        v.attachSession(connection.terminal)
                        v.requestFocus()
                    }
                    connection.client.view = v
                    v.onScreenUpdated()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        DisposableEffect(connection) {
            onDispose { if (connection.client.view === client.view) connection.client.view = null }
        }
        SshKeyRow(connection, client, sticky)
    }
}

/** The keys a phone keyboard lacks: Esc, Ctrl, Alt, Tab, arrows, a few signs, page up / down, paste. */
@Composable
private fun SshKeyRow(connection: SshConnection, client: SshViewClient, sticky: StickyKeys) {
    val scheme = MaterialTheme.colorScheme
    fun code(keyCode: Int) {
        if (connection.terminal.getEmulator() == null) return
        client.view?.handleKeyCode(keyCode, 0)
    }
    fun char(c: Char) {
        client.view?.inputCodePoint(TerminalView.KEY_EVENT_SOURCE_VIRTUAL_KEYBOARD, c.code, false, false)
    }
    Row(
        Modifier.fillMaxWidth().background(scheme.surfaceContainer).horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        KeyButton("Esc") { connection.terminal.write(byteArrayOf(27), 0, 1) }
        KeyButton("Ctrl", on = sticky.ctrl) { sticky.ctrl = !sticky.ctrl }
        KeyButton("Alt", on = sticky.alt) { sticky.alt = !sticky.alt }
        KeyButton("Tab") { connection.terminal.write(byteArrayOf(9), 0, 1) }
        KeyButton("←", stringResource(R.string.ssh_key_left)) { code(KeyEvent.KEYCODE_DPAD_LEFT) }
        KeyButton("↑", stringResource(R.string.ssh_key_up)) { code(KeyEvent.KEYCODE_DPAD_UP) }
        KeyButton("↓", stringResource(R.string.ssh_key_down)) { code(KeyEvent.KEYCODE_DPAD_DOWN) }
        KeyButton("→", stringResource(R.string.ssh_key_right)) { code(KeyEvent.KEYCODE_DPAD_RIGHT) }
        for (c in "|~/-") KeyButton(c.toString()) { char(c) }
        KeyButton("Home") { code(KeyEvent.KEYCODE_MOVE_HOME) }
        KeyButton("End") { code(KeyEvent.KEYCODE_MOVE_END) }
        KeyButton("PgUp") { code(KeyEvent.KEYCODE_PAGE_UP) }
        KeyButton("PgDn") { code(KeyEvent.KEYCODE_PAGE_DOWN) }
        KeyButton(stringResource(R.string.ssh_paste)) { connection.client.onPasteTextFromClipboard(connection.terminal) }
    }
}

@Composable
private fun KeyButton(label: String, description: String? = null, on: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (on) scheme.primary else scheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .height(44.dp).widthIn(min = 44.dp).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelLarge,
            color = if (on) scheme.onPrimary else scheme.onSurface, maxLines = 1,
        )
    }
}
