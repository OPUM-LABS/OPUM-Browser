package ch.opumlabs.opumbrowser.ui.ssh

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.core.view.drawToBitmap
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.DbSsh
import ch.opumlabs.opumbrowser.ssh.SshBarActions
import ch.opumlabs.opumbrowser.ssh.SshBarActions.Action
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshLogin
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.start.StartPicture
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.browser.SwipeTrail
import ch.opumlabs.opumbrowser.ui.browser.WORKSPACE_COLORS
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.web.BarSwipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The SSH client in SSH mode (2026-12-06): it looks and works like the browser, as another workspace would. The
 * browser's own bars (same buttons and places, colours, Glass, button swipes; buttons without an SSH meaning dimmed,
 * see [SshBarActions]) and its tab bar, always on here, with a tab per session. The start screen ([SshStartScreen])
 * is SSH mode's new tab; the tab-count button opens the session overview ([SshOverview]). Web, the SSH action and
 * back from the start screen return to the browser where it was left; the sessions stay open in the background
 * ([ch.opumlabs.opumbrowser.ssh.SshService]). The app lock covers this screen as any other.
 */
class SshActivity : OpumComposeActivity() {

    /** An `ssh://` address to open (from the address bar, a link, or the intent). */
    private var pendingUri by mutableStateOf<String?>(null)

    /** Bumped when the screen comes back: the bars read the browser's layout settings again. */
    private var resumed by mutableIntStateOf(0)

    /** The two bars, for button swipes. */
    private var topBar: MyBarView? = null
    private var bottomBar: MyBarView? = null

    /** What a bar button or swipe runs (set by the screen). */
    private var runAction: ((Int, View?) -> Unit)? = null

    private val barSwipe = BarSwipe(object : BarSwipe.Host {
        override val context: Context get() = this@SshActivity
        override fun bars(): List<MyBarView?> = listOf(topBar, bottomBar)
        override fun screenHeight(): Int? = window?.decorView?.height
        override fun addTrail(trail: SwipeTrail) {
            val parent = window?.decorView as? android.view.ViewGroup ?: return
            if (trail.parent == null) parent.addView(trail, android.view.ViewGroup.LayoutParams(-1, -1))
        }
        override fun allowed(action: Int): Boolean = SshBarActions.of(action) != null
        override fun run(bar: MyBarView, action: Int) { window?.decorView?.post { runAction?.invoke(action, bar) } }
        override fun hapticView(): View? = window?.decorView
    })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pendingUri = intent?.getStringExtra(EXTRA_URI)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_URI)?.let { pendingUri = it }
    }

    override fun onResume() {
        super.onResume()
        resumed++
        topBar?.refreshSwipes(); bottomBar?.refreshSwipes()
        // posts the notification again, e.g. once it was allowed in the dialog of [askNotifications]
        if (SshSessions.liveCount() > 0) ch.opumlabs.opumbrowser.ssh.SshService.update(this)
    }

    /** Button swipes are seen before the screen gets the touch, as in the browser. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!MainSettings.barSwipes.value.isNullOrEmpty()) {
            when (barSwipe.onEvent(ev)) {
                BarSwipe.Result.TAKE -> {
                    val cancel = MotionEvent.obtain(ev).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
                BarSwipe.Result.OWN -> return true
                BarSwipe.Result.PASS -> Unit
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Asked when a session opens, from Android 13 on: without it the sessions still stay open, but the
     *  "SSH: n sessions open" notification with Disconnect all isn't shown. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        val scope = rememberCoroutineScope()
        val sessions by SshSessions.list.collectAsState()
        val frontId by SshSessions.front.collectAsState()
        val prompts by SshSessions.prompts.collectAsState()
        // titles and states of the sessions (the bars and tabs show them)
        SshSessions.tick.collectAsState().value
        val version by DbSsh.version.collectAsState()
        val fontSp by MainSettings.sshFont.flow.collectAsState()
        val keepAwake by MainSettings.sshKeepAwake.flow.collectAsState()
        val glassOn by ch.opumlabs.opumbrowser.pref.store.BrowserSettings.glass.flow.collectAsState()
        var hosts by remember { mutableStateOf<List<SshHost>>(emptyList()) }
        var keys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
        var logins by remember { mutableStateOf<List<SshLogin>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<SshHost?>(null) }
        var menuFor by remember { mutableStateOf<SshHost?>(null) }
        var deleting by remember { mutableStateOf<SshHost?>(null) }
        var overview by remember { mutableStateOf(false) }
        var sshMenu by remember { mutableStateOf(false) }
        var focusQuick by remember { mutableIntStateOf(0) }
        val sticky = remember { StickyKeys() }
        var liveSp by remember { mutableStateOf(fontSp.toFloat()) }
        val client = remember {
            SshViewClient(this, sticky, { liveSp }) { sp ->
                liveSp = sp
                MainSettings.edit(context) { set(MainSettings.sshFont, sp.toInt()) }
            }
        }
        val layout = remember(resumed) { SshBarLayout() }

        LaunchedEffect(version) {
            withContext(Dispatchers.IO) {
                hosts = DbSsh.hosts(context); keys = DbSsh.keys(context); logins = DbSsh.logins(context)
            }
            loaded = true
        }

        // the terminal takes the app theme's colours, now and on every theme change
        val scheme = MaterialTheme.colorScheme
        val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState().value
        SshColors.apply(scheme, dark)

        val front = sessions.firstOrNull { it.id == frontId }
        val onStart = front == null

        /** A picture of the session in front, for its card in the overview. */
        fun snapshot() {
            val c = front ?: return
            val v = client.view ?: return
            if (v.width <= 0 || v.height <= 0 || !v.isAttachedToWindow) return
            try {
                val full = v.drawToBitmap()
                SshSessions.pictures[c.id] = full.scale(full.width / 2, full.height / 2)
                full.recycle()
            } catch (e: Exception) {
                AppLog.skipped("SshActivity.snapshot", e)
            }
        }

        fun show(c: SshConnection?) {
            if (c?.id == frontId) return
            snapshot()
            SshSessions.front.value = c?.id
        }

        fun connect(host: SshHost) {
            snapshot()
            askNotifications()
            SshSessions.open(context, host)
        }

        fun saveHost(host: SshHost, password: String?, thenConnect: Boolean) {
            scope.launch(Dispatchers.IO) {
                val sealed = if (password != null) PassCrypt.seal(password) else host.sealedPass
                val saved = host.copy(sealedPass = sealed)
                val id = DbSsh.saveHost(context, saved)
                if (thenConnect) withContext(Dispatchers.Main) { connect(saved.copy(id = id)) }
            }
        }

        fun close(c: SshConnection?) {
            if (c == null) {
                // the start screen's tab: back to the last session
                sessions.lastOrNull()?.let { show(it) }
                return
            }
            SshSessions.close(context, c)
        }

        fun step(by: Int) {
            if (sessions.isEmpty()) return
            // the start screen counts as the place after the last session
            val count = sessions.size + (if (onStart) 1 else 0)
            val here = sessions.indexOfFirst { it.id == frontId }.let { if (it < 0) sessions.size else it }
            show(sessions.getOrNull((here + by + count) % count))
        }

        /** Scroll-back: 0 to the top, 1 to the bottom, 2 a page up, 3 a page down. */
        fun scroll(to: Int) {
            val v = client.view ?: return
            val emulator = front?.terminal?.getEmulator() ?: return
            val top = -emulator.screen.activeTranscriptRows
            val page = emulator.mRows
            val row = when (to) {
                0 -> top
                1 -> 0
                2 -> (v.topRow - page).coerceAtLeast(top)
                else -> (v.topRow + page).coerceAtMost(0)
            }
            v.setTopRow(row)
            v.invalidate()
        }

        fun act(id: Int) {
            when (SshBarActions.of(id)) {
                Action.QUICK -> { show(null); focusQuick++ }
                Action.MENU, Action.FONT_SIZE -> sshMenu = true
                Action.START -> show(null)
                Action.OVERVIEW -> { snapshot(); overview = true }
                Action.RECONNECT -> front?.let { reconnect(context, it) }
                Action.CLOSE -> close(front)
                Action.CLOSE_ALL -> SshSessions.closeAll(context)
                Action.CLOSE_OTHERS -> front?.let { SshSessions.closeOthers(context, it) }
                Action.PREVIOUS -> step(-1)
                Action.NEXT -> step(1)
                Action.COPY_ADDRESS -> front?.let {
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SSH", it.host.target.command()))
                    MainUtil.showToast(this, R.string.copied_clipboard)
                }
                Action.SCROLL_TOP -> scroll(0)
                Action.SCROLL_BOTTOM -> scroll(1)
                Action.PAGE_UP -> scroll(2)
                Action.PAGE_DOWN -> scroll(3)
                Action.WORKSPACES -> { SshSessions.leaveWebAction(74); finish() }
                Action.WEB -> finish()
                Action.SETTINGS -> startActivity(Intent(this, ch.opumlabs.opumbrowser.ui.settings.MainSettingsActivity::class.java))
                Action.EXIT -> { SshSessions.leaveWebAction(25); finish() }
                null -> Unit
            }
        }
        runAction = { id, _ -> act(id) }

        // an ssh:// address: a matching saved server connects, otherwise the form opens filled in
        LaunchedEffect(pendingUri, loaded) {
            val uri = pendingUri ?: return@LaunchedEffect
            if (!loaded) return@LaunchedEffect
            pendingUri = null
            val t = SshUri.parse(uri, plainToo = true) ?: return@LaunchedEffect
            val match = hosts.firstOrNull { it.host.equals(t.host, true) && it.port == t.port && (t.user == null || it.user == t.user) }
            if (match != null) connect(match)
            else editing = SshHost(id = -1, name = "", host = t.host, port = t.port, user = t.user ?: "", color = WORKSPACE_COLORS[1])
        }

        // back: the overview closes; a session goes to the start screen; the start screen goes back to the browser
        BackHandler(enabled = overview) { overview = false }
        BackHandler(enabled = !overview && !onStart) { show(null) }
        BackHandler(enabled = !overview && onStart) { finish() }

        val density = LocalDensity.current
        fun px(v: Int): Dp = with(density) { v.toDp() }
        val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val imeShown = WindowInsets.isImeVisible
        val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        fun partHeight(part: String): Int = when (part) {
            SshBarLayout.TOP -> layout.topHeight
            SshBarLayout.BOTTOM -> layout.bottomHeight
            else -> layout.tabHeight
        }
        val topFrame = status + px(layout.topParts.sumOf { partHeight(it) })
        // the bottom bars step aside for the keyboard (the key row then sits on it)
        val bottomFrame = navigation + px(layout.bottomParts.sumOf { partHeight(it) })
        val below = if (imeShown) ime else bottomFrame
        val count = sessions.size
        val index = sessions.indexOfFirst { it.id == frontId }.coerceAtLeast(0)
        // the address pill: the session's user@host, or on the start screen what it does there (quick connect)
        val pill = front?.host?.target?.label() ?: stringResource(R.string.ssh_quick_hint)

        @Composable
        fun Part(part: String, bottom: Boolean) {
            when (part) {
                SshBarLayout.TOP -> SshBarView(1, layout.topIds, layout.topHeight, pill, count, index, onStart, bottom, { id, _, _ -> act(id) }) { topBar = it }
                SshBarLayout.BOTTOM -> SshBarView(2, layout.bottomIds, layout.bottomHeight, pill, count, index, onStart, true, { id, _, _ -> act(id) }) { bottomBar = it }
                else -> SshTabBarView(sessions, frontId, layout.tabHeight, onStart, bottom, { show(it) }, { close(it) })
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (front == null) {
                SshStartScreen(
                    hosts = hosts, sessions = sessions, loaded = loaded,
                    topPad = topFrame, bottomPad = below,
                    focusQuick = focusQuick,
                    onConnect = { connect(it) },
                    onQuick = { t ->
                        val match = hosts.firstOrNull { it.host.equals(t.host, true) && it.port == t.port && it.user == t.user }
                        connect(match ?: SshHost(name = "", host = t.host, port = t.port, user = t.user ?: ""))
                    },
                    onAdd = { editing = SshHost(id = -1, name = "", host = "", user = "", color = WORKSPACE_COLORS[1]) },
                    onMenu = { menuFor = it },
                    onKeys = { startActivity(Intent(this@SshActivity, SshKeysActivity::class.java)) },
                    onLogins = { startActivity(Intent(this@SshActivity, SshLoginsActivity::class.java)) },
                )
            } else {
                val textPx = with(density) { liveSp.sp.toPx() }.toInt()
                Surface(color = scheme.surface, modifier = Modifier.fillMaxSize()) {
                    SshTerminal(
                        connection = front, client = client, sticky = sticky, textSizePx = textPx, keepAwake = keepAwake,
                        onReconnect = { reconnect(context, front) },
                        modifier = Modifier.fillMaxSize().padding(top = topFrame, bottom = below),
                    )
                }
            }

            // the bars, see-through over the start screen's picture (with Glass: the picture blurred behind them)
            val glassBehind = onStart && glassOn && ColorUtil.isDarkBars(true)
            BarFrame(sshFrameColor(false, onStart), glassBehind, Modifier.align(Alignment.TopCenter)) {
                Box(Modifier.fillMaxWidth().height(status))
                for (part in layout.topParts) Part(part, false)
            }
            if (!imeShown) {
                BarFrame(sshFrameColor(true, onStart), glassBehind, Modifier.align(Alignment.BottomCenter)) {
                    for (part in layout.bottomParts) Part(part, true)
                    Box(Modifier.fillMaxWidth().height(navigation))
                }
            }

            if (overview) {
                SshOverview(
                    sessions = sessions, front = frontId, atBottom = layout.tabAtBottom,
                    topPad = status, bottomPad = navigation,
                    onPick = { overview = false; show(it) },
                    onClose = { SshSessions.close(context, it) },
                    onNew = { overview = false; show(null) },
                    onCloseAll = { SshSessions.closeAll(context) },
                    onWeb = { overview = false; finish() },
                    onWorkspaces = { overview = false; SshSessions.leaveWebAction(74); finish() },
                )
            }
        }

        prompts.firstOrNull()?.let { prompt ->
            SshPromptDialog(prompt) { password ->
                val host = prompt.connection.host
                scope.launch(Dispatchers.IO) {
                    val sealed = PassCrypt.seal(password)
                    // a server that signs in with a saved login: the login keeps the password (all its servers use it)
                    if (host.auth == SshHost.AUTH_LOGIN) {
                        DbSsh.login(context, host.loginId)?.let { DbSsh.saveLogin(context, it.copy(sealedPass = sealed)) }
                    } else {
                        DbSsh.host(context, host.id)?.let {
                            DbSsh.saveHost(context, it.copy(auth = SshHost.AUTH_PASSWORD, sealedPass = sealed))
                        }
                    }
                }
            }
        }

        editing?.let { host ->
            SshHostForm(
                initial = host.takeIf { it.id != -1L } ?: host.copy(id = 0),
                keys = keys, logins = logins,
                onManageKeys = { startActivity(Intent(this, SshKeysActivity::class.java)) },
                onManageLogins = { startActivity(Intent(this, SshLoginsActivity::class.java)) },
                onSave = { h, password ->
                    val isNew = host.id == -1L || host.id == 0L
                    editing = null
                    saveHost(h, password, thenConnect = isNew)
                },
                onDismiss = { editing = null },
            )
        }

        menuFor?.let { host ->
            OpumSheet(onDismiss = { menuFor = null }, title = host.title, subtitle = host.target.label()) {
                SheetAction(stringResource(R.string.ssh_connect)) { menuFor = null; connect(host) }
                SheetAction(stringResource(R.string.edit)) { menuFor = null; editing = host }
                SheetAction(stringResource(R.string.ssh_duplicate)) {
                    menuFor = null
                    editing = host.copy(id = -1, name = host.name.takeIf { it.isNotBlank() }?.let { "$it 2" } ?: "")
                }
                SheetAction(stringResource(R.string.ssh_copy_command)) {
                    menuFor = null
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SSH", host.target.command()))
                    MainUtil.showToast(this@SshActivity, R.string.copied_clipboard)
                }
                SheetAction(stringResource(R.string.delete)) { menuFor = null; deleting = host }
            }
        }

        if (sshMenu) {
            OpumSheet(onDismiss = { sshMenu = false }, title = stringResource(R.string.ssh_title)) {
                SheetAction(stringResource(R.string.ssh_new_session)) { sshMenu = false; show(null) }
                SheetAction(stringResource(R.string.ssh_keys)) { sshMenu = false; startActivity(Intent(this@SshActivity, SshKeysActivity::class.java)) }
                SheetAction(stringResource(R.string.ssh_logins)) { sshMenu = false; startActivity(Intent(this@SshActivity, SshLoginsActivity::class.java)) }
                // the terminal's text size, as pinching does
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ssh_text_size), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    val smaller = stringResource(R.string.ssh_text_smaller)
                    val bigger = stringResource(R.string.ssh_text_bigger)
                    IconButton(onClick = { client.onScale(0.85f) }) { Text("A−", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semanticsLabel(smaller)) }
                    Text(liveSp.toInt().toString(), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { client.onScale(1.18f) }) { Text("A+", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semanticsLabel(bigger)) }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { MainSettings.edit(context) { set(MainSettings.sshKeepAwake, !keepAwake) } }
                        .padding(start = 24.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.ssh_keep_awake), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(checked = keepAwake, onCheckedChange = null)
                }
                SheetAction(stringResource(R.string.ssh_web)) { sshMenu = false; finish() }
                SheetAction(stringResource(R.string.setting)) {
                    sshMenu = false
                    startActivity(Intent(this@SshActivity, ch.opumlabs.opumbrowser.ui.settings.MainSettingsActivity::class.java))
                }
            }
        }

        deleting?.let { host ->
            ConfirmDialog(
                message = stringResource(R.string.ssh_delete_host_confirm, host.title),
                onConfirm = { scope.launch(Dispatchers.IO) { DbSsh.deleteHost(context, host.id) } },
                onDismiss = { deleting = null },
            )
        }
    }

    /** A closed session connects again in its place. */
    private fun reconnect(context: Context, old: SshConnection) {
        val list = SshSessions.list.value
        val i = list.indexOf(old)
        if (i < 0) return
        val fresh = SshSessions.open(context, old.host)
        // keep the tab where it was
        SshSessions.list.value = SshSessions.list.value.filter { it !== old && it !== fresh }.toMutableList().apply { add(i.coerceAtMost(size), fresh) }
        SshSessions.pictures.remove(old.id)
        old.disconnect()
    }

    companion object {
        const val EXTRA_URI = "ch.opumlabs.opumbrowser.SSH_URI"

        /** Opens the SSH screen, at [uri] (`ssh://...`) when given. */
        fun open(context: Context, uri: String? = null) {
            try {
                context.startActivity(
                    Intent(context, SshActivity::class.java).putExtra(EXTRA_URI, uri)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                )
            } catch (e: Exception) {
                AppLog.skipped("SshActivity.open", e)
            }
        }
    }
}

/**
 * The bars' frame: their colour, and with Glass on the start screen's picture, that picture blurred behind them, placed
 * where it is on the screen (as the browser's bars on its start page).
 */
@Composable
private fun BarFrame(color: androidx.compose.ui.graphics.Color, glass: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val root = androidx.compose.ui.platform.LocalView.current.rootView
    val at = remember { floatArrayOf(0f, 0f) }
    Box(
        modifier.fillMaxWidth()
            .onGloballyPositioned { val p = it.positionInWindow(); at[0] = p.x; at[1] = p.y }
            // the blurred picture is drawn as the whole screen's: only this frame's part may show
            .clipToBounds()
            .drawBehind {
                if (glass) {
                    @Suppress("UNUSED_VARIABLE") val version = Glass.pictureVersion.intValue
                    drawIntoCanvas { StartPicture.drawBlurred(it.nativeCanvas, context, at[0], at[1], root.width, root.height) }
                }
                drawRect(color)
            },
    ) { Column { content() } }
}

private fun Modifier.semanticsLabel(label: String): Modifier = this.semantics { contentDescription = label }

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}
