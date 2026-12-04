package ch.opumlabs.opumbrowser.ui.lists

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.highlight.Highlight
import ch.opumlabs.opumbrowser.highlight.HighlightForm
import ch.opumlabs.opumbrowser.highlight.HighlightText
import ch.opumlabs.opumbrowser.highlight.Highlights
import ch.opumlabs.opumbrowser.highlight.highlightColors
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.readlater.ReadLaterText
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.components.ConfirmDialog
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.SettingsTopBar
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.web.HighlightOpen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Highlights (menu action 81, 2026-12-04): the passages of the workspace in use, grouped by page, newest page first,
 * with a search over passages, notes and titles. A tap opens the page scrolled to the passage ([HighlightOpen]); a
 * long press or ⋮ has edit (colour, note), share and delete; a page's ⋮ deletes all its passages. The bar's button
 * shares everything (or what the search found) as Markdown.
 */
class HighlightsActivity : OpumComposeActivity() {

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val context: Context = applicationContext
        var items by remember { mutableStateOf<List<Highlight>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var menuFor by remember { mutableStateOf<Highlight?>(null) }
        var editing by remember { mutableStateOf<Highlight?>(null) }
        var removingPage by remember { mutableStateOf<Highlight?>(null) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(Highlights.version) {
            items = withContext(Dispatchers.IO) { Highlights.list(context) }
            loaded = true
        }
        fun change(block: () -> Unit) {
            scope.launch(Dispatchers.IO) { block() }
        }
        fun open(item: Highlight) {
            HighlightOpen.id = item.id
            HighlightOpen.url = item.url
            finish()
        }
        val shown = remember(items, query) {
            val q = query.trim()
            if (q.isEmpty()) items else items.filter {
                it.quote.contains(q, true) || it.note?.contains(q, true) == true || it.title.contains(q, true)
            }
        }
        // pages in the order of their newest passage, passages of a page in page order of adding
        val pages = remember(shown) { shown.groupBy { ReadLaterText.key(it.url) }.values.map { it.sortedBy { h -> h.added } } }

        Scaffold(
            topBar = {
                SettingsTopBar(
                    title = stringResource(R.string.highlights),
                    onBack = { finish() },
                    actions = {
                        if (shown.isNotEmpty()) {
                            IconButton(onClick = {
                                FileNames.shareText(this@HighlightsActivity, HighlightText.markdown(pages.flatten()), getString(R.string.highlights))
                            }) { Icon(Sym.Share, contentDescription = stringResource(R.string.highlight_export)) }
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
                if (loaded && items.isEmpty()) {
                    Text(
                        stringResource(R.string.highlight_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
                    if (items.size > 3) {
                        item(key = "search") {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text(stringResource(R.string.highlight_search)) },
                                leadingIcon = { Icon(Sym.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                    for (group in pages) {
                        val first = group.first()
                        item(key = "page_" + first.id) {
                            PageHeader(first, onMore = { removingPage = first })
                        }
                        items(group, key = { it.id }) { item ->
                            HighlightRow(
                                item,
                                modifier = Modifier.combinedClickable(onClick = { open(item) }, onLongClick = { menuFor = item }),
                                onMore = { menuFor = item },
                            )
                        }
                    }
                }
            }
        }

        menuFor?.let { item ->
            ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog(
                onDismissRequest = { menuFor = null },
                title = { Text(item.quote, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        SheetAction(stringResource(R.string.highlight_open)) { menuFor = null; open(item) }
                        SheetAction(stringResource(R.string.edit)) { menuFor = null; editing = item }
                        SheetAction(stringResource(R.string.share)) {
                            menuFor = null; FileNames.shareText(this@HighlightsActivity, HighlightText.markdown(listOf(item)), item.title)
                        }
                        SheetAction(stringResource(R.string.highlight_delete)) {
                            menuFor = null; change { Highlights.remove(context, item.id) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { menuFor = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        editing?.let { item ->
            OpumSheet(onDismiss = { editing = null }) {
                HighlightForm(item, onDone = { close() })
            }
        }
        removingPage?.let { item ->
            ConfirmDialog(
                message = stringResource(R.string.highlight_delete_page_confirm),
                title = item.title,
                onConfirm = { change { Highlights.removePage(context, item.url) } },
                onDismiss = { removingPage = null },
            )
        }
    }
}

/** A page's title and site, with ⋮ (delete the page's passages). */
@Composable
private fun PageHeader(item: Highlight, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics { heading() }) {
            Text(ReadLaterText.site(item.url), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onMore) { Icon(Sym.Delete, contentDescription = stringResource(R.string.highlight_delete_page)) }
    }
}

/** One passage: a bar in its colour, the text, its note; "not on the page any more" when it was not found. */
@Composable
private fun HighlightRow(item: Highlight, modifier: Modifier, onMore: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(5.dp).height(48.dp)
                .background(highlightColors[item.color.coerceIn(0, HighlightText.COLORS - 1)].copy(alpha = 0.9f), RoundedCornerShape(3.dp))
        )
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(item.quote, style = MaterialTheme.typography.bodyLarge, maxLines = 5, overflow = TextOverflow.Ellipsis)
            item.note?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = scheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            if (item.missing) Text(stringResource(R.string.highlight_missing), style = MaterialTheme.typography.labelMedium, color = scheme.error)
        }
        IconButton(onClick = onMore) { Icon(Sym.MoreVert, contentDescription = stringResource(R.string.highlight_options)) }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}
