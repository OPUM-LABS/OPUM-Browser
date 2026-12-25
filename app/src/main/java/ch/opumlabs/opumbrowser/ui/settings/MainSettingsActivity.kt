package ch.opumlabs.opumbrowser.ui.settings

import ch.opumlabs.opumbrowser.ui.components.AppListItem
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.ui.discover.Feature
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextOverflow
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Settings start page: the settings pages in five colour-coded groups (2026-11-19) plus the settings search.
 * It also hands the results of its child pages back to the browser (preload / filter / status), as the old
 * `SettingMain` did.
 */
class MainSettingsActivity : OpumComposeActivity() {
    private val opener = PageOpener(this)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        opener.path = intent.getStringExtra(EXTRA_PATH)
        opener.onLeave = { finish() }
        super.onCreate(savedInstanceState)
    }

    override fun finish() {
        opener.result()?.let { setResult(Activity.RESULT_OK, it) }
        super.finish()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        var searching by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }

        // the settings-search tip, from the second visit on (ui/tips)
        var tip by remember { mutableStateOf(ch.opumlabs.opumbrowser.ui.tips.TipManager.onSettingsOpened(this)) }
        LaunchedEffect(tip) { tip?.let { ch.opumlabs.opumbrowser.ui.tips.TipManager.shown(this@MainSettingsActivity, it) } }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        if (searching) {
                            val focus = remember { FocusRequester() }
                            LaunchedEffect(Unit) { focus.requestFocus() }
                            TextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                placeholder = { Text(stringResource(R.string.search_action)) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                    unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        } else {
                            Text(stringResource(R.string.setting))
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { if (searching) { searching = false; query = "" } else finish() }) {
                            Icon(
                                Sym.ArrowBack,
                                contentDescription = stringResource(R.string.navigate_up),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            if (searching && query.isNotEmpty()) query = "" else searching = !searching
                            if (!searching) query = ""
                        }) {
                            Icon(
                                if (searching) Sym.Close else Sym.Search,
                                contentDescription = stringResource(R.string.search_action),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            val side = ch.opumlabs.opumbrowser.ui.components.readableSide()
            if (searching && query.isNotBlank()) {
                SearchResults(query = query, modifier = Modifier.padding(padding)) { page, option, title ->
                    openPage(page, fromSearch = true, option = option, focus = title)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding),
                    contentPadding = PaddingValues(start = 16.dp + side, end = 16.dp + side, bottom = 24.dp),
                ) {
                    tip?.let { shownTip ->
                        item(key = "tip") {
                            ch.opumlabs.opumbrowser.ui.tips.TipCard(shownTip, onDismiss = { tip = null }, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
                        }
                    }
                    item(key = "discover") { DiscoverRow { openPage(SettingsPage.DISCOVER, fromSearch = false, option = 0) } }
                    items(settingsPageGroups, key = { it.titleRes }) { group ->
                        PageGroup(group) { entry -> openPage(entry.id, fromSearch = false, option = 0) }
                    }
                }
            }
        }
    }

    /** The way to the Discover page, set apart from the groups: it leads to features, not to settings. */
    @Composable
    private fun DiscoverRow(onClick: () -> Unit) {
        val seen by ReadSettings.featuresSeen.flow.collectAsState()
        Surface(
            onClick = onClick, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.outline_lightbulb_24), contentDescription = null, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.discover), style = MaterialTheme.typography.titleMedium)
                        // an update brought cards the user has not seen
                        if (Feature.anyUnseen(seen)) {
                            val label = stringResource(R.string.discover_new)
                            Box(
                                Modifier.padding(start = 8.dp).size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error)
                                    .semantics { contentDescription = label },
                            )
                        }
                    }
                    Text(stringResource(R.string.discover_sum), style = MaterialTheme.typography.bodySmall)
                }
                Icon(Sym.KeyboardArrowRight, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(20.dp))
            }
        }
    }

    /** One group of the start page: a small header and its rows on a rounded card, icons in the group's colour. */
    @Composable
    private fun PageGroup(group: SettingsPageGroup, onOpen: (SettingsPageEntry) -> Unit) {
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        val tint = Color(if (dark) group.colorDark else group.color)
        Column {
            Text(
                text = stringResource(group.titleRes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp),
            )
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column {
                    group.entries.forEachIndexed { index, entry ->
                        if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        PageRow(entry, tint) { onOpen(entry) }
                    }
                }
            }
        }
    }

    @Composable
    private fun PageRow(entry: SettingsPageEntry, tint: Color, onClick: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(entry.iconRes), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(entry.titleRes), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                if (entry.summaryRes != 0) {
                    Text(
                        stringResource(entry.summaryRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        // two lines: at large text sizes or in longer languages one line kept only the first item
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Sym.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp).size(20.dp),
            )
        }
    }

    @Composable
    private fun SearchResults(query: String, modifier: Modifier, onOpen: (page: Int, option: Int, title: String?) -> Unit) {
        val index = remember { SettingSearchIndex.build(this) }
        val needle = query.trim().lowercase()
        val hits = remember(needle) {
            SettingSearchIndex.search(index.orEmpty(), needle)
        }
        val side = ch.opumlabs.opumbrowser.ui.components.readableSide()
        LazyColumn(modifier = modifier, contentPadding = PaddingValues(horizontal = side)) {
            if (hits.isEmpty() && needle.isNotEmpty()) item { ch.opumlabs.opumbrowser.ui.browser.NothingFound() }
            items(hits) { hit ->
                val item = hit.item
                // found by something that can be chosen on it: named behind the summary, so it is clear why it is here
                val about = (listOfNotNull(item.summaryText?.takeIf { it.isNotEmpty() }) + hit.by).joinToString(" · ")
                AppListItem(
                    modifier = Modifier.clickable { onOpen(item.itemId, item.optionId, item.titleText) },
                    headlineContent = { Text(item.titleText) },
                    supportingContent = about.takeIf { it.isNotEmpty() }?.let { { Text(it) } },
                )
            }
        }
    }

    /** Opens [page]; a few entries are no pages but actions. */
    private fun openPage(page: Int, fromSearch: Boolean, option: Int, focus: String? = null) {
        when (page) {
            SettingsPage.RATE -> AppIntents.openPlayStore(this, packageName)
            SettingsPage.SHARE -> FileNames.shareText(
                this,
                "https://play.google.com/store/apps/details?id=$packageName",
                getString(R.string.app_name),
            )
            SettingsPage.FEEDBACK -> sendFeedback()
            else -> opener.open(page, fromSearch, option, focus)
        }
    }

    private fun sendFeedback() {
        try {
            val intent = Intent(Intent.ACTION_SENDTO)
            intent.data = Uri.parse("mailto:")
            intent.putExtra(Intent.EXTRA_EMAIL, arrayOf("app@opum.ch"))
            intent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.feedback))
            intent.putExtra(Intent.EXTRA_TEXT, FileNames.feedbackText(this, opener.path))
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            MainUtil.showToast(this, R.string.apps_none)
        } catch (_: Exception) {
            MainUtil.showToast(this, R.string.apps_none)
        }
    }
}
