package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.PrefEditor
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ui.browser.TabOverviewSizes
import ch.opumlabs.opumbrowser.ui.browser.WorkspaceDot
import ch.opumlabs.opumbrowser.ui.browser.halo
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.ui.components.Sym

/** Height of the title strip under a card's picture (as the tab overview's). */
private val CARD_STRIP = 46.dp

/**
 * The session overview of SSH mode (2026-12-06), opened from the tab-count button like the browser's tab overview:
 * a card per session (a picture of its screen taken when it was left, the server's colour, name and address, an X),
 * the current one outlined; the cards start at the bottom when the address bar is at the bottom; pinch for bigger or
 * smaller cards (kept). Its header has the workspace menu with Web and Workspaces (the way back to the browser), a +
 * for the start screen and Close all.
 */
@Composable
fun SshOverview(
    sessions: List<SshConnection>,
    front: Long?,
    atBottom: Boolean,
    topPad: Dp,
    bottomPad: Dp,
    onPick: (SshConnection) -> Unit,
    onClose: (SshConnection) -> Unit,
    onNew: () -> Unit,
    onCloseAll: () -> Unit,
    onWeb: () -> Unit,
    onWorkspaces: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var zoom by remember { mutableIntStateOf(MainSettings.sshZoom.value.coerceIn(TabOverviewSizes.ZOOM_MIN, TabOverviewSizes.ZOOM_MAX)) }
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    // the tab overview's own ground: black in the dark theme, a light grey otherwise
    val ground = if (AppState.darkUi) Color.Black else Color(0xFFF8F8F8)
    Surface(color = ground, contentColor = scheme.onSurface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
            if (!atBottom) Header(sessions.size, onNew, onCloseAll, onWeb, onWorkspaces)
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var scale = 1f
                        var pinching = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.count { it.pressed }
                            if (pressed == 0) break
                            if (pressed >= 2) { pinching = true; scale *= event.calculateZoom() }
                            if (pinching) event.changes.forEach { it.consume() }
                        }
                        if (pinching) {
                            val next = TabOverviewSizes.pinched(zoom, scale)
                            if (next != zoom) {
                                zoom = next
                                MainSettings.edit(context) { set(MainSettings.sshZoom, next) }
                            }
                        }
                    }
                },
            ) {
                val columns = TabOverviewSizes.cardColumns(maxWidth.value, tablet, zoom)
                if (sessions.isEmpty()) {
                    Text(
                        stringResource(R.string.ssh_no_sessions), color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    reverseLayout = atBottom,
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, if (atBottom) Alignment.Bottom else Alignment.Top),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(sessions, key = { it.id }) { c -> Card(c, c.id == front, { onPick(c) }, { onClose(c) }) }
                }
            }
            if (atBottom) Header(sessions.size, onNew, onCloseAll, onWeb, onWorkspaces)
        }
    }
}

@Composable
private fun Header(count: Int, onNew: () -> Unit, onCloseAll: () -> Unit, onWeb: () -> Unit, onWorkspaces: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // the workspace menu, as in the tab overview: SSH is the one in use, Web and the workspaces lead back
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).clickable { menu = true }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SshIcons.Terminal, null, tint = scheme.primary)
                Text(
                    stringResource(R.string.ssh_title) + "  ·  " + count, style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Icon(Sym.ArrowDropDown, null)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.ssh_web)) }, leadingIcon = { Icon(SshIcons.Web, null) }, onClick = { menu = false; onWeb() })
                DropdownMenuItem(text = { Text(stringResource(R.string.workspaces)) }, leadingIcon = { Icon(androidx.compose.ui.res.painterResource(ch.opumlabs.opumbrowser.main.ImageUtil.iconResFor(74, 0)), null) }, onClick = { menu = false; onWorkspaces() })
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.ssh_title)) }, leadingIcon = { Icon(SshIcons.Terminal, null) },
                    trailingIcon = { Icon(Sym.Check, null) }, onClick = { menu = false },
                )
            }
        }
        if (count > 0) {
            val closeAll = stringResource(R.string.delete_all_tab)
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onCloseAll).semantics { contentDescription = closeAll }, contentAlignment = Alignment.Center) {
                Icon(Sym.Delete, null)
            }
        }
        val newLabel = stringResource(R.string.ssh_new_session)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onNew).semantics { contentDescription = newLabel }, contentAlignment = Alignment.Center) {
            Icon(Sym.Add, null)
        }
    }
}

/**
 * A session's card, as the tab overview's: its screen's picture with a small X on it, then a strip with the server's
 * colour, name and address; the current one outlined and glowing in the app's highlight colour.
 */
@Composable
private fun Card(c: SshConnection, current: Boolean, onPick: () -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val state by c.state.collectAsState()
    val picture = SshSessions.pictures[c.id]
    val shape = RoundedCornerShape(14.dp)
    val accent = Color(PrefEditor.gridArgb or (0xFF shl 24))
    Column(
        Modifier.fillMaxWidth().halo(current, accent, 14.dp).clip(shape)
            .border(if (current) BorderStroke(2.5.dp, accent) else BorderStroke(1.dp, scheme.outlineVariant), shape)
            .background(scheme.surfaceContainer).clickable(onClick = onPick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.85f).background(scheme.surface)) {
            if (picture != null) {
                Image(
                    picture.asImageBitmap(), null, contentScale = ContentScale.Crop, alignment = Alignment.TopStart,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(SshIcons.Terminal, null, tint = scheme.onSurface.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).size(40.dp))
            }
            // a small close button on the picture, as on the tab overview's cards
            val closeLabel = stringResource(R.string.ssh_close_session)
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClose).semantics { contentDescription = closeLabel },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.Close, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Row(Modifier.fillMaxWidth().height(CARD_STRIP).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkspaceDot(c.host.color, 10.dp)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(c.host.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (state == SshConnection.State.CLOSED) stringResource(R.string.ssh_closed) else c.host.target.label(),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
