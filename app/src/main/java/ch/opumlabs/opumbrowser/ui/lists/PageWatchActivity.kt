package ch.opumlabs.opumbrowser.ui.lists

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.quick.tiles.ago
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.watch.PageWatch
import ch.opumlabs.opumbrowser.watch.PageWatchCheck
import ch.opumlabs.opumbrowser.watch.PageWatchItem
import ch.opumlabs.opumbrowser.watch.PageWatchText
import ch.opumlabs.opumbrowser.web.PageWatchDraft
import ch.opumlabs.opumbrowser.web.PageWatchForm
import ch.opumlabs.opumbrowser.web.ReadLaterOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Watched pages (menu action 80, 2026-12-04): the pages of the workspace in use that are checked for changes, new
 * changes first. A tap opens the page (and counts the change as seen); a long press or ⋮ has check now, edit, pause /
 * resume, share and stop watching. The chosen page goes back to the browser through [ReadLaterOpen].
 * "What changed" ([PageWatchChangeSheet], 2026-12-04) shows the last change line by line, a tracked number its chart;
 * a notification's "What changed" opens this screen with it ([EXTRA_SHOW]).
 */
class PageWatchActivity : OpumComposeActivity() {

    /** The page whose changes to show (from a notification), -1 for none. */
    private var showRequest by androidx.compose.runtime.mutableLongStateOf(-1L)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        if (savedInstanceState == null) showRequest = intent.getLongExtra(EXTRA_SHOW, -1L)
        super.onCreate(savedInstanceState)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        showRequest = intent.getLongExtra(EXTRA_SHOW, -1L)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        var items by remember { mutableStateOf<List<PageWatchItem>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var menuFor by remember { mutableStateOf<PageWatchItem?>(null) }
        var editing by remember { mutableStateOf<PageWatchItem?>(null) }
        var checking by remember { mutableStateOf(emptySet<Long>()) }
        var showing by remember { mutableStateOf<PageWatchItem?>(null) }
        var charts by remember { mutableStateOf<Map<Long, List<Pair<Long, Double>>>>(emptyMap()) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(PageWatch.version) {
            withContext(Dispatchers.IO) {
                val list = PageWatch.list(context)
                charts = list.filter { it.number }.associate { it.id to PageWatch.values(context, it.id) }
                items = list
            }
            loaded = true
        }
        // a notification's "What changed": the page's changes, counted as seen
        LaunchedEffect(showRequest) {
            val id = showRequest
            if (id < 0) return@LaunchedEffect
            showing = withContext(Dispatchers.IO) {
                PageWatch.seen(context, id)
                PageWatch.item(context, id)
            }
            // cleared only now: a new key earlier would cancel this effect before the page is read
            showRequest = -1L
        }
        fun change(block: () -> Unit) {
            scope.launch(Dispatchers.IO) { block() }
        }
        fun open(item: PageWatchItem) {
            change { PageWatch.seen(context, item.id) }
            ReadLaterOpen.url = item.url
            finish()
        }
        fun checkNow(item: PageWatchItem) {
            checking = checking + item.id
            scope.launch {
                withContext(Dispatchers.IO) { synchronized(PageWatchCheck.lock) { PageWatchCheck.check(context, item) } }
                checking = checking - item.id
            }
        }

        Scaffold(
            topBar = { SettingsTopBar(title = stringResource(R.string.page_watch_list), onBack = { finish() }) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (loaded && items.isEmpty()) {
                    Text(
                        stringResource(R.string.page_watch_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
                    items(items, key = { it.id }) { item ->
                        PageWatchRow(
                            item,
                            chart = charts[item.id],
                            checking = item.id in checking,
                            modifier = Modifier.combinedClickable(onClick = { open(item) }, onLongClick = { menuFor = item }),
                            onMore = { menuFor = item },
                        )
                    }
                }
            }
        }

        menuFor?.let { item ->
            ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
                onDismissRequest = { menuFor = null },
                title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        if (item.changed > 0L || item.number) {
                            SheetAction(stringResource(R.string.page_watch_what_changed)) {
                                menuFor = null; showing = item; change { PageWatch.seen(context, item.id) }
                            }
                        }
                        SheetAction(stringResource(R.string.page_watch_check_now)) { menuFor = null; checkNow(item) }
                        SheetAction(stringResource(R.string.edit)) { menuFor = null; editing = item }
                        SheetAction(stringResource(if (item.paused) R.string.resume else R.string.pause)) {
                            menuFor = null; change { PageWatch.setPaused(context, item.id, !item.paused) }
                        }
                        SheetAction(stringResource(R.string.share)) {
                            menuFor = null; FileNames.shareText(this@PageWatchActivity, item.url, item.title)
                        }
                        SheetAction(stringResource(R.string.page_watch_stop)) {
                            menuFor = null; change { PageWatch.remove(context, item.id) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        editing?.let { item ->
            OpumSheet(onDismiss = { editing = null }) {
                PageWatchForm(
                    PageWatchDraft(
                        item.url, item.title, item.selector, item.interval, item.scripts, item.cookies, item.wifiOnly, item.id,
                        item.number, item.target,
                    ),
                    onPick = null,
                    onStop = { close() },
                    onSave = { close() },
                )
            }
        }
        showing?.let { item ->
            PageWatchChangeSheet(context, item, onOpen = { open(item) }, onDismiss = { showing = null })
        }
    }

    companion object {
        /** The id of the page whose "What changed" opens with the screen. */
        const val EXTRA_SHOW = "EXTRA_WATCH_SHOW"
    }
}

/** One page: its title and site, what changed last (new changes in bold), when it was checked and changed. */
@Composable
private fun PageWatchRow(item: PageWatchItem, chart: List<Pair<Long, Double>>?, checking: Boolean, modifier: Modifier, onMore: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AppListItem(
        modifier = modifier.alpha(if (item.paused) 0.6f else 1f),
        overlineContent = { Text(PageWatchText.site(item.url), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        headlineContent = {
            Text(
                item.title, maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontWeight = if (item.unseen) FontWeight.Bold else null,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val summary = item.summary
                when {
                    item.changed <= 0L -> {}
                    summary.isNullOrEmpty() -> Text(stringResource(R.string.page_watch_order), maxLines = 1)
                    else -> Text(summary, maxLines = 3, overflow = TextOverflow.Ellipsis, color = if (item.unseen) scheme.onSurface else scheme.onSurfaceVariant)
                }
                if (chart != null && chart.size >= 2) {
                    NumberChart(chart, Modifier.fillMaxWidth().height(36.dp).padding(vertical = 4.dp), compact = true, stroke = 1.5.dp)
                }
                errorText(item.error)?.let { Text(stringResource(it), color = scheme.error, style = MaterialTheme.typography.bodySmall) }
                Text(statusLine(item, checking), style = MaterialTheme.typography.labelMedium)
            }
        },
        trailingContent = {
            IconButton(onClick = onMore) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.read_later_options)) }
        },
    )
}

/** "Paused", "Checking…", or when it was checked and changed. */
@Composable
private fun statusLine(item: PageWatchItem, checking: Boolean): String {
    if (checking) return stringResource(R.string.page_watch_checking)
    if (item.paused) return stringResource(R.string.page_watch_paused)
    val checked = ago(item.checked)?.let { stringResource(R.string.page_watch_checked, it) } ?: stringResource(R.string.page_watch_never)
    val changed = ago(item.changed)?.let { stringResource(R.string.page_watch_changed_at, it) }
        ?: if (item.checked > 0L) stringResource(R.string.page_watch_no_change) else null
    return if (changed == null) checked else "$checked · $changed"
}

/** The words for a failed check, or null when it worked. */
internal fun errorText(error: Int): Int? = when (error) {
    PageWatchText.ERROR_NETWORK -> R.string.page_watch_error_network
    PageWatchText.ERROR_HTTP -> R.string.page_watch_error_http
    PageWatchText.ERROR_GONE -> R.string.page_watch_error_gone
    else -> null
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
