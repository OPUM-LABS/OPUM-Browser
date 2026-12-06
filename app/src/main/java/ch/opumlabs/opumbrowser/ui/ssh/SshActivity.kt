package ch.opumlabs.opumbrowser.ui.ssh

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.DbSsh
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ssh.SshKey
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.browser.WORKSPACE_COLORS
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The SSH client (2026-12-06): the saved servers and, once one is open, its terminal with a tab per session. The Web
 * button (and back from the server list) returns to the browser where it was left; the sessions stay open in the
 * background ([ch.opumlabs.opumbrowser.ssh.SshService]). The app lock covers this screen as any other: it asks when
 * the app comes to the front.
 */
class SshActivity : OpumComposeActivity() {

    /** An `ssh://` address to open (from the address bar, a link, or the intent). */
    private var pendingUri by mutableStateOf<String?>(null)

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
        // posts the notification again, e.g. once it was allowed in the dialog of [askNotifications]
        if (SshSessions.liveCount() > 0) ch.opumlabs.opumbrowser.ssh.SshService.update(this)
    }

    /** Asked when a session opens, from Android 13 on: without it the sessions still stay open, but the
     *  "SSH: n sessions open" notification with Disconnect all isn't shown. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        val scope = rememberCoroutineScope()
        val sessions by SshSessions.list.collectAsState()
        val frontId by SshSessions.front.collectAsState()
        val prompts by SshSessions.prompts.collectAsState()
        val version by DbSsh.version.collectAsState()
        val fontSp by MainSettings.sshFont.flow.collectAsState()
        val keepAwake by MainSettings.sshKeepAwake.flow.collectAsState()
        var hosts by remember { mutableStateOf<List<SshHost>>(emptyList()) }
        var keys by remember { mutableStateOf<List<SshKey>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var picking by remember { mutableStateOf(false) }
        var editing by remember { mutableStateOf<SshHost?>(null) }
        var menuFor by remember { mutableStateOf<SshHost?>(null) }
        var deleting by remember { mutableStateOf<SshHost?>(null) }
        val sticky = remember { StickyKeys() }
        var liveSp by remember { mutableStateOf(fontSp.toFloat()) }
        val client = remember {
            SshViewClient(this, sticky, { liveSp }) { sp ->
                liveSp = sp
                MainSettings.edit(context) { set(MainSettings.sshFont, sp.toInt()) }
            }
        }

        LaunchedEffect(version) {
            val (h, k) = withContext(Dispatchers.IO) { DbSsh.hosts(context) to DbSsh.keys(context) }
            hosts = h; keys = k; loaded = true
        }

        // the terminal takes the app theme's colours, now and on every theme change
        val scheme = MaterialTheme.colorScheme
        val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState().value
        SshColors.apply(scheme, dark)

        fun connect(host: SshHost) {
            picking = false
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

        val front = sessions.firstOrNull { it.id == frontId }
        val showList = front == null || picking

        BackHandler(enabled = !showList || (picking && sessions.isNotEmpty())) {
            if (picking) picking = false else picking = true
        }

        if (showList) {
            HostList(
                hosts = hosts, sessions = sessions, loaded = loaded,
                onConnect = { connect(it) },
                onQuick = { t ->
                    val match = hosts.firstOrNull { it.host.equals(t.host, true) && it.port == t.port && it.user == t.user }
                    connect(match ?: SshHost(name = "", host = t.host, port = t.port, user = t.user ?: ""))
                },
                onSession = { SshSessions.front.value = it.id; picking = false },
                onAdd = { editing = SshHost(id = -1, name = "", host = "", user = "", color = WORKSPACE_COLORS[1]) },
                onMenu = { menuFor = it },
                onKeys = { startActivity(Intent(this, SshKeysActivity::class.java)) },
                onWeb = { finish() },
                onBack = { if (picking && sessions.isNotEmpty()) picking = false else finish() },
            )
        } else {
            val density = LocalDensity.current
            val px = with(density) { liveSp.sp.toPx() }.toInt()
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                SshTabRow(
                    sessions = sessions, front = frontId,
                    onPick = { SshSessions.front.value = it.id },
                    onClose = { SshSessions.close(context, it) },
                    onNew = { picking = true },
                    onWeb = { finish() },
                )
                SshTerminal(
                    connection = front, client = client, sticky = sticky, textSizePx = px, keepAwake = keepAwake,
                    onReconnect = { reconnect(context, front) },
                    modifier = Modifier.weight(1f).imePadding(),
                )
            }
        }

        prompts.firstOrNull()?.let { prompt ->
            SshPromptDialog(prompt) { password ->
                val host = prompt.connection.host
                scope.launch(Dispatchers.IO) {
                    DbSsh.host(context, host.id)?.let {
                        DbSsh.saveHost(context, it.copy(auth = SshHost.AUTH_PASSWORD, sealedPass = PassCrypt.seal(password)))
                    }
                }
            }
        }

        editing?.let { host ->
            SshHostForm(
                initial = host.takeIf { it.id != -1L } ?: host.copy(id = 0),
                keys = keys,
                onManageKeys = { startActivity(Intent(this, SshKeysActivity::class.java)) },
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

/** The server list with quick connect and the open sessions on top. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostList(
    hosts: List<SshHost>,
    sessions: List<SshConnection>,
    loaded: Boolean,
    onConnect: (SshHost) -> Unit,
    onQuick: (ch.opumlabs.opumbrowser.ssh.SshTarget) -> Unit,
    onSession: (SshConnection) -> Unit,
    onAdd: () -> Unit,
    onMenu: (SshHost) -> Unit,
    onKeys: () -> Unit,
    onWeb: () -> Unit,
    onBack: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            SettingsTopBar(
                title = stringResource(R.string.ssh_title),
                onBack = onBack,
                actions = {
                    WebButton(onWeb)
                    Box {
                        IconButton(onClick = { more = true }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.ssh_keys)) },
                                leadingIcon = { Icon(SshIcons.Key, null) },
                                onClick = { more = false; onKeys() },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Sym.Add, null) },
                text = { Text(stringResource(R.string.ssh_add_host)) },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()).imePadding(),
            contentPadding = PaddingValues(bottom = 96.dp + padding.calculateBottomPadding()),
        ) {
            item { QuickConnect(onQuick) }
            if (sessions.isNotEmpty()) {
                item { Heading(stringResource(R.string.ssh_open_sessions)) }
                items(sessions, key = { "s" + it.id }) { c ->
                    val state by c.state.collectAsState()
                    AppListItem(
                        headlineContent = { Text(c.host.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Text(
                                when (state) {
                                    SshConnection.State.CONNECTING -> stringResource(R.string.ssh_state_connecting)
                                    SshConnection.State.CONNECTED -> stringResource(R.string.ssh_state_connected)
                                    SshConnection.State.CLOSED -> c.closedReason ?: stringResource(R.string.ssh_closed)
                                },
                            )
                        },
                        leadingContent = { Icon(SshIcons.Terminal, null, tint = if (state == SshConnection.State.CONNECTED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                        modifier = Modifier.clickable { onSession(c) },
                    )
                }
            }
            if (hosts.isNotEmpty()) item { Heading(stringResource(R.string.ssh_saved_hosts)) }
            items(hosts, key = { "h" + it.id }) { h ->
                AppListItem(
                    headlineContent = { Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(h.target.label(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { WorkspaceDot(h.color) },
                    trailingContent = { IconButton(onClick = { onMenu(h) }) { Icon(Sym.MoreVert, stringResource(R.string.more_options)) } },
                    modifier = Modifier.combinedClickable(onClick = { onConnect(h) }, onLongClick = { onMenu(h) }),
                )
            }
            if (loaded && hosts.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.ssh_hosts_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
        }
    }
}

/** "user@host:port" and go, without saving the server first. */
@Composable
private fun QuickConnect(onQuick: (ch.opumlabs.opumbrowser.ssh.SshTarget) -> Unit) {
    var text by remember { mutableStateOf("") }
    val target = SshUri.parse(text, plainToo = true)?.takeIf { !it.user.isNullOrEmpty() }
    fun go() { target?.let { onQuick(it); text = "" } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text, onValueChange = { text = it.trim() }, singleLine = true,
            placeholder = { Text(stringResource(R.string.ssh_quick_hint)) },
            leadingIcon = { Icon(SshIcons.Terminal, null) },
            trailingIcon = {
                if (target != null) {
                    IconButton(onClick = { go() }) { Icon(Sym.KeyboardArrowRight, stringResource(R.string.ssh_connect)) }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
    }
}
