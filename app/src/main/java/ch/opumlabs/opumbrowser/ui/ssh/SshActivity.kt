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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.Dp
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
import ch.opumlabs.opumbrowser.ssh.SftpTransfers
import ch.opumlabs.opumbrowser.ssh.DbSsh
import ch.opumlabs.opumbrowser.ssh.SshBarActions
import ch.opumlabs.opumbrowser.ssh.SshBarActions.Action
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshFavouriteStore
import ch.opumlabs.opumbrowser.ssh.SshFolder
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshLogin
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.start.StartPageModel
import ch.opumlabs.opumbrowser.start.StartPicture
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.browser.SwipeTrail
import ch.opumlabs.opumbrowser.ui.browser.WORKSPACE_COLORS
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.view.MyBarView
import ch.opumlabs.opumbrowser.web.BarSwipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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

    /** Files shared to "Upload with SFTP" ([SftpUploadShare]), waiting for a server and a folder. */
    private var sharedUploads by mutableStateOf<List<android.net.Uri>>(emptyList())

    private fun takeUploads(intent: Intent?) {
        if (intent?.action != ACTION_UPLOAD) return
        val uris = androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, EXTRA_UPLOADS, android.net.Uri::class.java)
        if (!uris.isNullOrEmpty()) { sharedUploads = uris; uploadsShared++ }
    }

    /** Counts shares, so that each one closes an open Files screen and asks for the server again. */
    private var uploadsShared by mutableIntStateOf(0)

    /** Bumped when the screen comes back: the bars read the browser's layout settings again. */
    private var resumed by mutableIntStateOf(0)

    /** The two bars, for button swipes. */
    private var topBar: MyBarView? = null
    private var bottomBar: MyBarView? = null

    /** What a bar button or swipe runs (set by the screen). */
    private var runAction: ((Int, View?) -> Unit)? = null

    /** Kept over the start screen's ⋮ button: its menu opens next to it. */
    private val menuAnchor by lazy { View(this) }

    /** The SSH menu or the text-size sheet while one is open (closed with the screen). */
    private var sheet: android.app.Dialog? = null

    /** The start screen's actions (set by the screen). */
    private var startActions: SshStartActions? = null

    /** The own picture for the start page's background was picked and saved. */
    private val pictureResult = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) startActions?.ownPictureSet()
    }

    private val barSwipe = BarSwipe(object : BarSwipe.Host {
        override val context: Context get() = this@SshActivity
        override fun bars(): List<MyBarView?> = listOf(topBar, bottomBar)
        override fun screenHeight(): Int? = window?.decorView?.height
        override fun addTrail(trail: SwipeTrail) {
            val parent = window?.decorView as? android.view.ViewGroup ?: return
            if (trail.parent == null) parent.addView(trail, android.view.ViewGroup.LayoutParams(-1, -1))
        }
        override fun allowed(action: Int): Boolean = SshBarActions.swipeAllowed(action, SshSessions.canBack(), SshSessions.canForward())
        override fun run(bar: MyBarView, action: Int) { window?.decorView?.post { runAction?.invoke(action, bar) } }
        override fun hapticView(): View? = window?.decorView
    })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) { pendingUri = intent?.getStringExtra(EXTRA_URI); takeUploads(intent) }
        (window?.decorView as? android.view.ViewGroup)?.addView(menuAnchor, android.view.ViewGroup.LayoutParams(0, 0))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_URI)?.let { pendingUri = it }
        takeUploads(intent)
    }

    /** Leaves SSH for the browser, which opens workspace [number]. */
    private fun openSpace(number: Int) {
        SshSessions.leaveWebSpace(number)
        finish()
    }

    override fun onDestroy() {
        sheet?.dismiss()
        sheet = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        // something to try in the browser, chosen on the Discover page in Settings
        if (ch.opumlabs.opumbrowser.web.TryIt.pending()) { finish(); return }
        // the browser's workspace was deleted in Settings: the browser does it
        if (ch.opumlabs.opumbrowser.web.WorkspaceSwitch.deletePending()) { finish(); return }
        resumed++
        // the divider's accent and the overview's outline may follow a theme changed in Settings
        ch.opumlabs.opumbrowser.pref.ButtonTint.refresh(this)
        topBar?.refreshSwipes(); bottomBar?.refreshSwipes()
        // the picture of the day, a new one when due (as the browser does when it comes back)
        startActions?.refreshDaily()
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
        val splits by SshSessions.splits.collectAsState()
        // the tabs: a split's two sessions are one tab
        val tabs = remember(sessions, splits) { SshSessions.tabs(sessions, splits) }
        val prompts by SshSessions.prompts.collectAsState()
        // titles and states of the sessions (the bars and tabs show them)
        SshSessions.tick.collectAsState().value
        val version by DbSsh.version.collectAsState()
        val fontSp by MainSettings.sshFont.flow.collectAsState()
        val keepAwake by MainSettings.sshKeepAwake.flow.collectAsState()
        val glassOn by ch.opumlabs.opumbrowser.pref.store.BrowserSettings.glass.flow.collectAsState()
        // the start page's picture switched on or off (its ⋮ menu): the bars' colours follow
        ch.opumlabs.opumbrowser.pref.store.BrowserSettings.quickBack.flow.collectAsState().value
        ch.opumlabs.opumbrowser.pref.store.BrowserSettings.quickBackSecret.flow.collectAsState().value
        var hosts by remember { mutableStateOf<List<SshHost>>(emptyList()) }
        var keys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
        var logins by remember { mutableStateOf<List<SshLogin>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<SshHost?>(null) }
        var editSaved by remember { mutableStateOf<(() -> Unit)?>(null) }
        var connectFirst by remember { mutableStateOf(false) }
        var folderEditing by remember { mutableStateOf<SshFolder?>(null) }
        var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        var overview by remember { mutableStateOf(false) }
        var pickingColors by remember { mutableStateOf(false) }
        // the SFTP file browser over a session (2026-12-07), and a server whose Files waits for its connection
        var files by remember { mutableStateOf<SshConnection?>(null) }
        var filesFor by remember { mutableStateOf<Long?>(null) }
        LaunchedEffect(uploadsShared) { if (uploadsShared > 0) { files = null; filesFor = null } }
        var focusQuick by remember { mutableIntStateOf(0) }
        val sticky = remember { StickyKeys() }
        var liveSp by remember { androidx.compose.runtime.mutableFloatStateOf(fontSp.toFloat()) }
        // the size two taps on the scroll stick go back to: the one found here, or picked in the Text size sheet
        var normalSp by remember { androidx.compose.runtime.mutableFloatStateOf(fontSp.toFloat()) }
        val stickOn by ch.opumlabs.opumbrowser.pref.store.FloatSettings.stickOn.flow.collectAsState()
        var stick by remember { mutableStateOf<ch.opumlabs.opumbrowser.ui.browser.StickView?>(null) }
        var terminalArea by remember { mutableStateOf(androidx.compose.ui.unit.IntRect.Zero) }
        val stickArea = remember {
            Modifier.onGloballyPositioned { at ->
                val from = at.positionInWindow()
                terminalArea = androidx.compose.ui.unit.IntRect(androidx.compose.ui.unit.IntOffset(from.x.roundToInt(), from.y.roundToInt()), at.size)
            }
        }
        fun setTextSize(sp: Float) {
            liveSp = sp
            MainSettings.edit(context) { set(MainSettings.sshFont, sp.toInt()) }
        }
        // each session's terminal has its own view client (a split shows two terminals at once)
        val clients = remember { HashMap<Long, SshViewClient>() }
        fun clientOf(c: SshConnection): SshViewClient = clients.getOrPut(c.id) { SshViewClient(this, sticky, { liveSp }) { sp -> setTextSize(sp) } }
        LaunchedEffect(sessions) { val ids = sessions.map { it.id }.toSet(); clients.keys.retainAll(ids) }
        val layout = remember(resumed) { SshBarLayout() }

        // the servers as the start page's favourites (moved, put into folders) through the start page's own model
        val startModel = remember { StartPageModel(SshFavouriteStore(context), scope, Dispatchers.IO) }
        LaunchedEffect(version) {
            withContext(Dispatchers.IO) {
                hosts = DbSsh.hosts(context); keys = DbSsh.keys(context); logins = DbSsh.logins(context)
            }
            loaded = true
            startModel.reload()
        }

        // the terminal takes the app theme's colours, now and on every theme change, or the scheme picked in the settings
        val scheme = MaterialTheme.colorScheme
        val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState().value
        val terminalColors by MainSettings.sshColors.flow.collectAsState()
        SshColors.apply(terminalColors ?: "", scheme, dark)

        val front = sessions.firstOrNull { it.id == frontId }
        val onStart = front == null
        // the split in front, and the tab that stands for it (or for the session) in the tab bar and the overview
        val frontSplit = splits.firstOrNull { it.has(frontId) }
        val frontTab = if (frontSplit == null) front else tabs.firstOrNull { frontSplit.has(it.id) }

        // the bars' heights over and under the start screen in pixels (set below), to leave them out of its picture
        val barsPx = remember { IntArray(2) }

        /** A picture of the session in front, or of the start screen without the bars, for its card in the overview. */
        fun snapshot() {
            // the start screen, or a split (both halves): the window between the bars
            if (front == null || frontSplit != null) {
                val root = window?.decorView ?: return
                if (root.width <= 0 || root.height <= 0) return
                try {
                    // the picture is of the terminals: without the stick
                    val shown = stick?.alpha ?: 1f
                    stick?.alpha = 0f
                    val full = try { root.drawToBitmap() } finally { stick?.alpha = shown }
                    val top = barsPx[0].coerceIn(0, full.height - 1)
                    val height = (full.height - top - barsPx[1]).coerceAtLeast(1)
                    val page = android.graphics.Bitmap.createBitmap(full, 0, top, full.width, height)
                    val small = page.scale(page.width / 2, page.height / 2)
                    if (frontTab == null) SshSessions.startPicture.value = small else SshSessions.pictures[frontTab.id] = small
                    // each half's own, for its card once the split is taken apart
                    frontSplit?.let { pair ->
                        for (half in sessions.filter { pair.has(it.id) }) {
                            val v = clientOf(half).view?.takeIf { it.width > 0 && it.height > 0 && it.isAttachedToWindow } ?: continue
                            val own = v.drawToBitmap()
                            SshSessions.halfPictures[half.id] = own.scale(own.width / 2, own.height / 2)
                            own.recycle()
                        }
                    }
                    if (page !== full) page.recycle()
                    full.recycle()
                } catch (e: Exception) {
                    AppLog.skipped("SshActivity.snapshot", e)
                }
                return
            }
            val c = front
            val v = clientOf(c).view ?: return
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
            if (c?.id == frontId || (c != null && frontSplit?.has(c.id) == true)) return
            snapshot()
            SshSessions.show(c?.id)
        }

        // Back and Forward go through the places visited; the session left keeps running
        val historyTick by SshSessions.historyTick.collectAsState()
        val canBack = remember(historyTick, frontId, sessions) { SshSessions.canBack() }
        val canForward = remember(historyTick, frontId, sessions) { SshSessions.canForward() }
        fun back() { snapshot(); SshSessions.back() }
        fun forward() { snapshot(); SshSessions.forward() }

        fun connect(host: SshHost) {
            snapshot()
            askNotifications()
            SshSessions.open(context, host)
        }

        fun newServer(t: ch.opumlabs.opumbrowser.ssh.SshTarget? = null, connectNow: Boolean = false) {
            connectFirst = connectNow
            editSaved = null
            editing = SshHost(id = -1, name = "", host = t?.host ?: "", port = t?.port ?: 22, user = t?.user ?: "", color = WORKSPACE_COLORS[1])
        }

        fun saveHost(host: SshHost, password: String?, thenConnect: Boolean) {
            scope.launch(Dispatchers.IO) {
                val sealed = if (password != null) PassCrypt.seal(password) else host.sealedPass
                val saved = host.copy(sealedPass = sealed)
                val id = DbSsh.saveHost(context, saved)
                if (thenConnect) withContext(Dispatchers.Main) { connect(saved.copy(id = id)) }
            }
        }

        val actions = remember {
            SshStartActions(this@SshActivity, scope, object : SshStartActions.Host {
                override fun connect(hostId: Long) {
                    scope.launch {
                        val h = withContext(Dispatchers.IO) { DbSsh.host(context, hostId) } ?: return@launch
                        connect(h)
                    }
                }
                override fun addServer() = newServer()
                override fun editServer(hostId: Long, saved: () -> Unit) {
                    scope.launch {
                        val h = withContext(Dispatchers.IO) { DbSsh.host(context, hostId) } ?: return@launch
                        connectFirst = false; editSaved = saved; editing = h
                    }
                }
                override fun editFolder(folderId: Long, saved: () -> Unit) {
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { DbSsh.folders(context).firstOrNull { it.id == folderId } } ?: return@launch
                        editSaved = saved; folderEditing = f
                    }
                }
                override fun confirmDelete(count: Int, single: ch.opumlabs.opumbrowser.start.Favourite?, yes: () -> Unit) {
                    val message = if (single != null && !single.folder) getString(R.string.ssh_delete_host_confirm, single.label)
                        else resources.getQuantityString(R.plurals.ssh_delete_items_confirm, count, count)
                    confirm = message to yes
                }
                override fun openSpace(number: Int) = this@SshActivity.openSpace(number)
                override fun newSpace() = ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.showInSsh(this@SshActivity, adding = true) { openSpace(it) }
                override fun pickPicture(intent: Intent) {
                    try { pictureResult.launch(intent) } catch (e: Exception) { AppLog.skipped("SshActivity.pickPicture", e) }
                }
            })
        }
        startActions = actions

        fun close(c: SshConnection?) {
            if (c == null) {
                // the start screen's tab: back to the last session
                tabs.lastOrNull()?.let { show(it) }
                return
            }
            // files still moving: ask first, closing stops them
            if (SftpTransfers.running(c)) confirm = getString(R.string.sftp_close_running) to { SshSessions.close(context, c) }
            else SshSessions.close(context, c)
        }

        /** The tab bar's title of [c]'s tab: a split's is its focused half's. */
        fun titleOf(c: SshConnection): String {
            val pair = splits.firstOrNull { it.has(c.id) } ?: return c.host.title
            return sessions.firstOrNull { it.id == pair.focused }?.host?.title ?: c.host.title
        }

        /** A tab closed (its X, a swipe): a split closes with both its sessions, as the browser's split tab. */
        fun closeTab(c: SshConnection?) {
            val pair = SshSessions.splitOf(c?.id)
            if (c == null || pair == null) { close(c); return }
            val both = sessions.filter { pair.has(it.id) }
            val stop = { both.forEach { SshSessions.close(context, it) } }
            if (both.any { SftpTransfers.running(it) }) confirm = getString(R.string.sftp_close_running) to stop else stop()
        }

        fun closeAll() {
            if (sessions.any { SftpTransfers.running(it) }) confirm = getString(R.string.sftp_close_running) to { SshSessions.closeAll(context) }
            else SshSessions.closeAll(context)
        }

        /** Files of [host]: over its open session, else once a new one has connected. */
        fun openFiles(host: SshHost) {
            val open = sessions.firstOrNull { it.host.id == host.id && it.state.value == SshConnection.State.CONNECTED }
            if (open != null) { show(open); files = open; return }
            filesFor = host.id
            connect(host)
        }

        fun step(by: Int) {
            if (tabs.isEmpty()) return
            // the start screen counts as the place after the last session; a split is one place
            val count = tabs.size + (if (onStart) 1 else 0)
            val here = tabs.indexOfFirst { it.id == frontTab?.id }.let { if (it < 0) tabs.size else it }
            show(tabs.getOrNull((here + by + count) % count))
        }

        /** Scroll-back: 0 to the top, 1 to the bottom, 2 a page up, 3 a page down. */
        fun scroll(to: Int) {
            val v = front?.let { clientOf(it).view } ?: return
            val emulator = front.terminal.getEmulator() ?: return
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

        /** Split screen from the menu or a bar button, as in the browser ([SshSplitSheet]). */
        fun splitSheet() {
            val c = front ?: return
            val pair = SshSessions.splitOf(c.id)
            sheet?.dismiss()
            sheet = SshSplitSheet(
                this, pair != null,
                sessions = tabs.filter { it.id != c.id && SshSessions.splitOf(it.id) == null },
                hosts = hosts,
                onSession = { other -> SshSessions.split(c.id, other.id) },
                onHost = { h ->
                    snapshot()
                    askNotifications()
                    // the server connects in the other half, which gets the keys
                    val fresh = SshSessions.open(context, h)
                    SshSessions.split(c.id, fresh.id, focusSecond = true)
                },
                onSeparate = { SshSessions.unsplit(c.id) },
                onCloseSide = { close(c) },
                onSwap = { SshSessions.changeSplit(c.id) { it.copy(first = it.second, second = it.first, ratio = 1f - it.ratio) } },
            )
        }

        fun textSizeSheet() {
            sheet?.dismiss()
            sheet = SshTextSizeSheet(this, liveSp) { normalSp = it; setTextSize(it) }
        }

        fun act(id: Int) {
            when (SshBarActions.of(id)) {
                Action.QUICK -> { show(null); focusQuick++ }
                Action.MENU -> {
                    sheet?.dismiss()
                    sheet = SshMenu(this, object : SshMenu.Host {
                        override val inSession: Boolean get() = front != null
                        override val hasSessions: Boolean get() = sessions.isNotEmpty()
                        override fun newSession() = show(null)
                        override fun reconnect() { front?.let { reconnect(context, it) } }
                        override fun closeSession() = close(front)
                        override fun closeAll() = closeAll()
                        override fun files() { front?.let { if (it.state.value == SshConnection.State.CONNECTED) files = it } }
                        override fun copyCommand() = act(43)
                        override fun split() = act(84)
                        override fun textSize() = textSizeSheet()
                        override fun colors() { pickingColors = true }
                        override fun keys() = startActivity(Intent(this@SshActivity, SshKeysActivity::class.java))
                        override fun logins() = startActivity(Intent(this@SshActivity, SshLoginsActivity::class.java))
                        override fun workspaces() = act(74)
                        override fun web() = finish()
                        override fun settings() = act(65)
                    })
                }
                Action.FONT_SIZE -> textSizeSheet()
                Action.SPLIT -> splitSheet()
                Action.START -> show(null)
                Action.OVERVIEW -> { snapshot(); overview = true }
                Action.RECONNECT -> front?.let { reconnect(context, it) }
                Action.CLOSE -> close(front)
                Action.CLOSE_ALL -> closeAll()
                Action.CLOSE_OTHERS -> front?.let { SshSessions.closeOthers(context, it) }
                Action.BACK -> back()
                Action.FORWARD -> forward()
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
                // the workspace list over the SSH screen; a picked workspace opens in the browser (2026-12-10)
                Action.WORKSPACES -> ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.showInSsh(this) { openSpace(it) }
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
            // an address to connect to: the form for it, with "Connect after saving" ticked
            else newServer(t, connectNow = true)
        }

        // back: the overview closes; then back through the places visited, as the Back button; with none left, back to
        // the browser
        // (Back in the overview: its own handler zooms into the current card first)
        BackHandler(enabled = overview) { overview = false }
        BackHandler(enabled = !overview) { if (canBack) back() else finish() }
        // the start page's editing and folder pop-up go first, as on the browser's start page
        BackHandler(enabled = !overview && onStart && (startModel.editing || startModel.openFolder != null)) { startModel.back() }

        val density = LocalDensity.current
        fun px(v: Int): Dp = with(density) { v.toDp() }
        val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navigation = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val imeShown = WindowInsets.isImeVisible
        val ime = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        // a phone on its side (not in split screen): the top bar at the bottom and the bottom bar share one row, as in
        // the browser with "Bars side by side in landscape"
        val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val bottomParts = layout.bottomParts(layout.sideBySide(landscape && !isInMultiWindowMode))
        val topFrame = status + px(layout.topParts.sumOf { layout.partHeight(it) })
        // the bottom bars step aside for the keyboard (the key row then sits on it)
        val bottomFrame = navigation + px(bottomParts.sumOf { layout.partHeight(it) })
        val below = if (imeShown) ime else bottomFrame
        barsPx[0] = with(density) { topFrame.roundToPx() }
        barsPx[1] = with(density) { bottomFrame.roundToPx() }
        // the tab count as the tab bar shows it: the sessions, and the start screen as one more tab while it is open (so
        // never 0, as the browser's start page counts as a tab)
        val count = tabs.size + (if (front == null) 1 else 0)
        val index = tabs.indexOfFirst { it.id == frontTab?.id }.let { if (it < 0) tabs.size else it }
        // the address pill: the session's user@host, or on the start screen what it does there (quick connect)
        val pill = front?.host?.target?.label() ?: stringResource(R.string.ssh_quick_hint)

        @Composable
        fun Part(part: String, bottom: Boolean) {
            when (part) {
                SshBarLayout.TOP -> SshBarView(1, layout.topIds, layout.topHeight, pill, count, index, onStart, bottom, { id, _, _ -> act(id) }, { v, alive -> if (alive) topBar = v else if (topBar === v) topBar = null }, canBack = canBack, canForward = canForward)
                SshBarLayout.BOTTOM -> SshBarView(2, layout.bottomIds, layout.bottomHeight, pill, count, index, onStart, true, { id, _, _ -> act(id) }, { v, alive -> if (alive) bottomBar = v else if (bottomBar === v) bottomBar = null }, canBack = canBack, canForward = canForward)
                // the two bars in one row: the top bar at the start, as wide as the browser gives it (MyBarView.splitWidth)
                SshBarLayout.BOTH -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val height = layout.partHeight(part)
                    val first = MyBarView.splitWidth(constraints.maxWidth, true).coerceAtLeast(0)
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
                        SshBarView(1, layout.topIds, height, pill, count, index, onStart, true, { id, _, _ -> act(id) }, { v, alive -> if (alive) topBar = v else if (topBar === v) topBar = null }, Modifier.width(px(first)), canBack, canForward)
                        SshBarView(2, layout.bottomIds, height, pill, count, index, onStart, true, { id, _, _ -> act(id) }, { v, alive -> if (alive) bottomBar = v else if (bottomBar === v) bottomBar = null }, Modifier.weight(1f), canBack, canForward)
                    }
                }
                else -> SshTabBarView(tabs, frontTab?.id, layout.tabHeight, onStart, bottom, { show(it) }, { closeTab(it) }, { titleOf(it) })
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (front == null) {
                SshStartScreen(
                    model = startModel, actions = actions, sessions = sessions,
                    topPad = topFrame, bottomPad = below,
                    focusQuick = focusQuick, menuAnchor = menuAnchor,
                    onQuick = { t ->
                        val match = hosts.firstOrNull { it.host.equals(t.host, true) && it.port == t.port && it.user == t.user }
                        connect(match ?: SshHost(name = "", host = t.host, port = t.port, user = t.user ?: ""))
                    },
                    onKeys = { startActivity(Intent(this@SshActivity, SshKeysActivity::class.java)) },
                    onLogins = { startActivity(Intent(this@SshActivity, SshLoginsActivity::class.java)) },
                )
            } else {
                val textPx = with(density) { liveSp.sp.toPx() }.toInt()
                val firstHalf = frontSplit?.let { p -> sessions.firstOrNull { it.id == p.first } }
                val secondHalf = frontSplit?.let { p -> sessions.firstOrNull { it.id == p.second } }
                Surface(color = scheme.surface, modifier = Modifier.fillMaxSize()) {
                    if (frontSplit != null && firstHalf != null && secondHalf != null) {
                        SshSplitPane(
                            split = frontSplit, first = firstHalf, second = secondHalf, clientOf = { clientOf(it) }, sticky = sticky,
                            textSizePx = textPx, keepAwake = keepAwake,
                            onReconnect = { reconnect(context, it) },
                            onFocus = { SshSessions.focus(it) },
                            onRatio = { r -> SshSessions.changeSplit(frontSplit.first) { it.copy(ratio = r) } },
                            onSwap = { SshSessions.changeSplit(frontSplit.first) { it.copy(first = it.second, second = it.first, ratio = 1f - it.ratio) } },
                            onOut = { SshSessions.moveOut(it); MainUtil.showToast(this@SshActivity, R.string.split_moved_out) },
                            onClose = { id -> sessions.firstOrNull { it.id == id }?.let { close(it) } },
                            onSeparate = { SshSessions.unsplit(frontSplit.first) },
                            modifier = Modifier.fillMaxSize().padding(top = topFrame, bottom = below),
                            screen = stickArea,
                        )
                    } else androidx.compose.runtime.key(front.id) {
                        SshTerminal(
                            connection = front, client = clientOf(front), sticky = sticky, textSizePx = textPx, keepAwake = keepAwake,
                            onReconnect = { reconnect(context, front) },
                            modifier = Modifier.fillMaxSize().padding(top = topFrame, bottom = below),
                            screen = stickArea,
                        )
                    }
                }
            }

            if (front != null && stickOn) {
                SshStick(
                    terminal = { clientOf(front).view }, textSize = { liveSp }, normalSize = { normalSp }, onTextSize = { setTextSize(it) },
                    area = { terminalArea }, onStick = { stick = it },
                )
            }

            // the bars, see-through over the start screen's picture (with Glass: the picture blurred behind them)
            val glassBehind = onStart && glassOn && ColorUtil.isDarkBars(true)
            BarFrame(sshFrameColor(false, onStart), glassBehind, Modifier.align(Alignment.TopCenter)) {
                Box(Modifier.fillMaxWidth().height(status))
                for (part in layout.topParts) Part(part, false)
            }
            if (!imeShown) {
                BarFrame(sshFrameColor(true, onStart), glassBehind, Modifier.align(Alignment.BottomCenter)) {
                    for (part in bottomParts) Part(part, true)
                    Box(Modifier.fillMaxWidth().height(navigation))
                }
            }

            // the start page's editing bars and folder pop-up, over the bars
            if (onStart) SshStartOverlays(startModel, actions, status, navigation, topFrame, below)

            // a server's Files: open once its new session has connected (dropped when it did not)
            val frontState = front?.state?.collectAsState()?.value
            LaunchedEffect(filesFor, frontId, frontState) {
                val want = filesFor ?: return@LaunchedEffect
                val f = front ?: return@LaunchedEffect
                if (f.host.id != want) return@LaunchedEffect
                when (frontState) {
                    SshConnection.State.CONNECTED -> { files = f; filesFor = null }
                    SshConnection.State.CLOSED -> filesFor = null
                    else -> Unit
                }
            }
            files?.let { f ->
                // shared files go along to the Files screen, which asks for their folder
                SftpScreen(f, incoming = sharedUploads, onIncomingDone = { sharedUploads = emptyList() }) { files = null }
            }
            // shared files and no Files screen yet: which server?
            if (sharedUploads.isNotEmpty() && files == null && filesFor == null) {
                SftpTargetSheet(
                    count = sharedUploads.size,
                    // followed, not read once: a session that connects or drops while the sheet is open
                    sessions = sessions.filter { s -> androidx.compose.runtime.key(s) { s.state.collectAsState().value } == SshConnection.State.CONNECTED },
                    hosts = hosts,
                    onSession = { show(it); files = it },
                    onHost = { openFiles(it) },
                    onDismiss = { sharedUploads = emptyList() },
                )
            }

            if (overview) {
                SshOverview(
                    sessions = tabs, front = frontTab?.id, addressAtBottom = layout.addressAtBottom(),
                    pageTop = barsPx[0], pageBottom = barsPx[1],
                    onPick = { show(it) },
                    onDismiss = { overview = false },
                    onClose = { closeTab(it) },
                    onNew = { overview = false; show(null) },
                    onNewServer = { overview = false; newServer() },
                    onCloseAll = { closeAll() },
                    onWeb = { overview = false; finish() },
                    onWorkspaces = { overview = false; ch.opumlabs.opumbrowser.ui.browser.WorkspaceSheet.showInSsh(this@SshActivity) { openSpace(it) } },
                    titleOf = { c -> splits.firstOrNull { it.has(c.id) }?.let { p -> listOf(p.first, p.second).mapNotNull { id -> sessions.firstOrNull { it.id == id }?.host?.title }.joinToString(" | ") } ?: c.host.title },
                    onSplit = { a, b -> SshSessions.split(a.id, b.id) },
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

        if (pickingColors) {
            // the terminal's colours, as in Settings › General (the sheet closes on a pick and the terminal follows)
            val current by MainSettings.sshColors.flow.collectAsState()
            TerminalColorsSheet(current ?: "", { MainSettings.edit(context) { set(MainSettings.sshColors, it) } }) { pickingColors = false }
        }
        editing?.let { host ->
            fun done() { editing = null; editSaved?.invoke(); editSaved = null }
            // its own fields for each server: Duplicate goes from the server's form to the copy's in one step, and the
            // form's remembered fields kept the server's name (the copy's " 2" was lost)
            androidx.compose.runtime.key(host) { SshHostForm(
                initial = host.takeIf { it.id != -1L } ?: host.copy(id = 0),
                keys = keys, logins = logins,
                onManageKeys = { startActivity(Intent(this, SshKeysActivity::class.java)) },
                onManageLogins = { startActivity(Intent(this, SshLoginsActivity::class.java)) },
                onSave = { h, password, connectNow ->
                    done()
                    saveHost(h, password, thenConnect = connectNow)
                },
                onDismiss = { editing = null; editSaved = null },
                connectFirst = connectFirst,
                onFiles = if (host.id > 0) ({ done(); openFiles(host) }) else null,
                onDuplicate = if (host.id > 0) ({
                    done()
                    newServer()
                    editing = host.copy(id = -1, name = host.name.takeIf { it.isNotBlank() }?.let { "$it 2" } ?: "", folder = 0, sort = 0)
                }) else null,
                onCopyCommand = if (host.id > 0) ({
                    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("SSH", host.target.command()))
                    MainUtil.showToast(this@SshActivity, R.string.copied_clipboard)
                }) else null,
            ) }
        }

        folderEditing?.let { folder ->
            SshFolderForm(
                folder,
                onSave = { f ->
                    folderEditing = null
                    val saved = editSaved; editSaved = null
                    scope.launch {
                        withContext(Dispatchers.IO) { DbSsh.saveFolder(context, f) }
                        saved?.invoke()
                    }
                },
                onDismiss = { folderEditing = null; editSaved = null },
            )
        }

        confirm?.let { (message, yes) ->
            ConfirmDialog(message = message, onConfirm = yes, onDismiss = { confirm = null })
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
        // a split's half reconnecting stays in its half
        SshSessions.changeSplit(old.id) { p ->
            fun swap(id: Long) = if (id == old.id) fresh.id else id
            p.copy(first = swap(p.first), second = swap(p.second), focused = fresh.id)
        }
        old.disconnect()
    }

    companion object {
        const val EXTRA_URI = "ch.opumlabs.opumbrowser.SSH_URI"
        const val ACTION_UPLOAD = "ch.opumlabs.opumbrowser.SFTP_UPLOAD"
        const val EXTRA_UPLOADS = "ch.opumlabs.opumbrowser.SFTP_UPLOADS"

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
