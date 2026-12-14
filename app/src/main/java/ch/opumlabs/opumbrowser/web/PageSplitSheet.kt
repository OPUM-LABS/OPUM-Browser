package ch.opumlabs.opumbrowser.web

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetTitle

/**
 * Main menu › Split screen (2026-12-07). A normal tab: what goes in the other half — a new tab or one of the open tabs
 * of this mode (a split is not offered, it already has two halves). A split: separate the halves, close the focused
 * one, or swap them.
 */
fun WebViewActivity.showSplitSheet() {
    SplitSheet(this)
}

/** The sheet of [showSplitSheet]. */
private class SplitSheet(private val wa: WebViewActivity) : ComposeBottomDialog(wa) {
    init {
        val split = wa.currentSplit()
        if (split != null) {
            setSheet {
                SheetTitle(stringResource(R.string.split_screen))
                ActionRow(R.drawable.outline_split_screen_black_24, stringResource(R.string.split_separate)) { dismiss(); wa.separateSplit() }
                ActionRow(R.drawable.outline_close_black_24, stringResource(R.string.split_close_side)) { dismiss(); wa.closeSplitHalf(focused = true) }
                ActionRow(R.drawable.outline_swap_horiz_black_24, stringResource(R.string.split_swap)) { dismiss(); wa.swapSplitSides() }
                Spacer(Modifier.height(12.dp))
            }
        } else {
            val current = wa.tabItemAt(wa.currentTabIndex)
            val others = wa.tabsState.tabItems.orEmpty().filterNotNull().filter { it !== current && it.splitTab == null }
            setSheet {
                SheetTitle(stringResource(R.string.split_screen), stringResource(R.string.split_pick))
                ActionRow(R.drawable.outline_add_black_24, stringResource(R.string.split_new_tab)) { dismiss(); wa.startSplit(null, null, focusNew = true) }
                if (others.isNotEmpty()) {
                    Text(
                        stringResource(R.string.split_open_tabs), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
                    )
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        for (tab in others) TabRow(tab) { dismiss(); wa.startSplit(tab, null, focusNew = false) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        show()
    }
}

@Composable
private fun ActionRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(icon), contentDescription = null, modifier = Modifier.padding(horizontal = 4.dp).size(24.dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
        )
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun TabRow(tab: WebTabItem, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val url = tab.tabUrl.orEmpty()
    val start = url == START_URL
    val host = if (start) "" else UrlUtil.hostNameOf(url, false).orEmpty()
    val title = if (start) stringResource(R.string.start_page) else tab.tabTitle?.takeIf { it.isNotBlank() } ?: host
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).background(scheme.surfaceContainerHighest, CircleShape), contentAlignment = Alignment.Center) {
            if (start) {
                Icon(painterResource(R.drawable.outline_home_black_24), null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
            } else {
                Text((host.firstOrNull() ?: '•').uppercase(), style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
            }
        }
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (host.isNotEmpty() && host != title) {
                Text(host, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
