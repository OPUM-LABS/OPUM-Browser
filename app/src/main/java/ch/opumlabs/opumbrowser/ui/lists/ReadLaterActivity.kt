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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.readlater.ReadLater
import ch.opumlabs.opumbrowser.readlater.ReadLaterItem
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.AppListItem
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.web.ReadLaterOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Read later: articles saved to read later (menu, reader, link menu, share sheet), unread ones first. A tap opens the
 * article in the reader (from its stored text, offline too); a long press or ⋮ has mark read / unread, open as page,
 * share and remove; the bar's button removes the read ones. The chosen entry goes back to the browser through
 * [ReadLaterOpen].
 */
class ReadLaterActivity : OpumComposeActivity() {

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        var items by remember { mutableStateOf<List<ReadLaterItem>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var menuFor by remember { mutableStateOf<ReadLaterItem?>(null) }
        var removingRead by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        suspend fun reload() {
            items = withContext(Dispatchers.IO) { ReadLater.list(context) }
            loaded = true
        }
        LaunchedEffect(ReadLater.version) { reload() }
        fun change(block: () -> Unit) {
            scope.launch(Dispatchers.IO) { block() }
        }
        fun open(item: ReadLaterItem, asPage: Boolean) {
            if (asPage) ReadLaterOpen.url = item.url else ReadLaterOpen.id = item.id
            finish()
        }

        Scaffold(
            topBar = {
                SettingsTopBar(
                    title = stringResource(R.string.read_later_list),
                    onBack = { finish() },
                    actions = {
                        if (items.any { it.isRead }) {
                            IconButton(onClick = { removingRead = true }) {
                                Icon(Sym.Delete, contentDescription = stringResource(R.string.read_later_remove_read))
                            }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (loaded && items.isEmpty()) {
                    Text(
                        stringResource(R.string.read_later_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
                    items(items, key = { it.id }) { item ->
                        ReadLaterRow(
                            item,
                            modifier = Modifier.combinedClickable(
                                onClick = { open(item, false) },
                                onLongClick = { menuFor = item },
                            ),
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
                        SheetAction(stringResource(if (item.isRead) R.string.read_later_mark_unread else R.string.read_later_mark_read)) {
                            menuFor = null; change { ReadLater.setRead(context, item.id, !item.isRead) }
                        }
                        SheetAction(stringResource(R.string.read_later_open_page)) { menuFor = null; open(item, true) }
                        SheetAction(stringResource(R.string.share)) {
                            menuFor = null; FileNames.shareText(this@ReadLaterActivity, item.url, item.title)
                        }
                        SheetAction(stringResource(R.string.read_later_remove)) {
                            menuFor = null; change { ReadLater.remove(context, item.id) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        if (removingRead) {
            ConfirmDialog(
                message = stringResource(R.string.read_later_remove_read_confirm),
                title = stringResource(R.string.read_later_remove_read),
                onConfirm = { change { ReadLater.removeRead(context) } },
                onDismiss = { removingRead = false },
            )
        }
    }
}

/** One entry: site, title, a line of the text, how far it was read; read ones are dimmed. */
@Composable
private fun ReadLaterRow(item: ReadLaterItem, modifier: Modifier, onMore: () -> Unit) {
    AppListItem(
        modifier = modifier.alpha(if (item.isRead) 0.6f else 1f),
        overlineContent = { Text(item.site, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        headlineContent = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val excerpt = item.excerpt
                if (!excerpt.isNullOrBlank()) Text(excerpt, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!item.isRead && item.progress in 1..99) {
                    val label = stringResource(R.string.read_later_progress, item.progress)
                    LinearProgressIndicator(
                        progress = { item.progress / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp).clearAndSetSemantics { contentDescription = label },
                    )
                }
                if (item.isRead) Text(stringResource(R.string.read_later_is_read), style = MaterialTheme.typography.labelMedium)
            }
        },
        trailingContent = {
            IconButton(onClick = onMore) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.read_later_options)) }
        },
    )
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
