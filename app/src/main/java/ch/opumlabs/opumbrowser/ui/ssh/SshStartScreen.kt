package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.EditorSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.ssh.SshConnection
import ch.opumlabs.opumbrowser.ssh.SshHost
import ch.opumlabs.opumbrowser.ssh.SshTarget
import ch.opumlabs.opumbrowser.ssh.SshUri
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.start.FavouriteLook
import ch.opumlabs.opumbrowser.start.FavouriteTile
import ch.opumlabs.opumbrowser.start.StartPictureBox
import ch.opumlabs.opumbrowser.quick.FrostedGlass
import ch.opumlabs.opumbrowser.start.StartStyle
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The SSH start screen (2026-12-06), SSH mode's "new tab": the browser start page's look (its picture or the theme
 * colour, Glass or solid cards, the Favourites look and columns, at the bottom or the top as set) with the saved
 * servers as its tiles, an "add" tile, the quick-connect field (`user@host[:port]`) and the Keys and Logins chips.
 * A tile connects; a long press opens the server's sheet. [topPad] / [bottomPad] keep it clear of the bars.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SshStartScreen(
    hosts: List<SshHost>,
    sessions: List<SshConnection>,
    loaded: Boolean,
    topPad: Dp,
    bottomPad: Dp,
    focusQuick: Int,
    onConnect: (SshHost) -> Unit,
    onQuick: (SshTarget) -> Unit,
    onAdd: () -> Unit,
    onMenu: (SshHost) -> Unit,
    onKeys: () -> Unit,
    onLogins: () -> Unit,
) {
    val context = LocalContext.current
    val darkUi by ch.opumlabs.opumbrowser.ui.state.AppState.darkUiFlow.collectAsState()
    val darkHome by BrowserSettings.darkHome.flow.collectAsState()
    val quickBack by BrowserSettings.quickBack.flow.collectAsState()
    val quickBackSecret by BrowserSettings.quickBackSecret.flow.collectAsState()
    val secret by SyncSettings.secretMode.flow.collectAsState()
    val glass by BrowserSettings.glass.flow.collectAsState()
    val style = StartStyle.now(darkUi, darkHome, if (secret) quickBackSecret else quickBack, glass)
    val look = FavouriteLook.current()
    val landscape = ScreenUtil.isLandscape(context)
    val columns = (if (landscape) ZtriSettings.quickLand.value else ZtriSettings.quickPort.value).takeIf { it > 0 }
        ?: FavouriteLook.columns(look, landscape)
    val atBottom = ZtwoSettings.quickDown.value
    val openHosts = sessions.filter { it.state.value != SshConnection.State.CLOSED }.map { it.host.id }.toSet()
    val tiles: List<SshHost?> = hosts + null

    // the page's colour, also under the picture (dark or light as the page draws on it) so nothing old shows through
    val ground = if (!style.picture) Color(style.background) else if (style.dark) Color.Black else Color.White
    StartPictureBox(shown = style.picture, fallback = ground) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(top = topPad, bottom = bottomPad)) {
            val height = maxHeight
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            ) {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = height).padding(horizontal = 8.dp, vertical = 16.dp),
                    verticalArrangement = if (atBottom) Arrangement.Bottom else Arrangement.Top,
                ) {
                    val field: @Composable () -> Unit = {
                        QuickField(style, focusQuick, onQuick)
                        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip(style, stringResource(R.string.ssh_keys), onKeys) { Icon(SshIcons.Key, null, Modifier.size(18.dp), tint = it) }
                            Chip(style, stringResource(R.string.ssh_logins), onLogins) { Icon(SshIcons.Login, null, Modifier.size(18.dp), tint = it) }
                        }
                    }
                    if (!atBottom) field()
                    if (loaded && hosts.isEmpty()) {
                        Text(
                            stringResource(R.string.ssh_hosts_empty), color = Color(style.labelColor), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                            // on a card like the field and chips, so it can be read on a picture too
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(20.dp)).background(cardColor(style)).padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    val addLabel = stringResource(R.string.ssh_add_host)
                    for (row in tiles.chunked(columns)) {
                        Row(Modifier.fillMaxWidth()) {
                            for (host in row) {
                                Box(Modifier.weight(1f)) {
                                    val favourite = host?.let { favouriteOf(it) }
                                    FavouriteTile(
                                        favourite, style, look, editing = false, checked = false,
                                        modifier = if (host == null) Modifier.clickable(onClick = onAdd).semantics { contentDescription = addLabel }
                                        else Modifier.combinedClickable(onClick = { onConnect(host) }, onLongClick = { onMenu(host) }),
                                    )
                                    // a session to this server is open
                                    if (host != null && host.id in openHosts) {
                                        Box(
                                            Modifier.align(Alignment.TopCenter).offset(x = (FavouriteLook.discDp(look) / 2).dp, y = FavouriteLook.discTopDp(look).dp)
                                                .size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                                        )
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (atBottom) field()
                }
            }
        }
    }
}

/** A saved server as a start page tile: its first letter on its colour. */
private fun favouriteOf(host: SshHost): Favourite {
    val title = host.title
    return Favourite(
        path = "ssh:${host.id}", label = title, letter = TextFormat.stripPunctuation(title, null) ?: title,
        color = host.color, letterOnly = true, folder = false,
    )
}

/**
 * The card colour of the start screen's field, chips and note: the browser start page's chips (HomeStrip) — solid
 * in the theme's colour, or see-through glass on a picture with the glass look (following the transparency slider).
 */
@Composable
private fun cardColor(style: StartStyle): Color {
    val slider by EditorSettings.topAlpha.flow.collectAsState()
    return if (style.picture && style.glass) {
        (if (style.dark) Color(0xFF101317) else Color(0xFFF4F5F7)).copy(alpha = Glass.chipOpacity(slider))
    } else {
        FrostedGlass.solid(style.dark)
    }
}

/** "user@host[:port]" and go, without saving the server first; [focus] changes ask for the keyboard (the address pill). */
@Composable
private fun QuickField(style: StartStyle, focus: Int, onQuick: (SshTarget) -> Unit) {
    val state = rememberTextFieldState()
    val text = state.text.toString().trim()
    val target = SshUri.parse(text, plainToo = true)?.takeIf { !it.user.isNullOrEmpty() }
    val requester = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus > 0) try { requester.requestFocus() } catch (_: Exception) {} }
    fun go() { target?.let { onQuick(it); state.clearText() } }
    val ink = Color(style.labelColor)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(28.dp)).background(cardColor(style))
            .heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SshIcons.Terminal, null, tint = ink.copy(alpha = 0.8f))
        Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            if (text.isEmpty()) Text(stringResource(R.string.ssh_quick_hint), color = ink.copy(alpha = 0.6f), fontSize = 16.sp, maxLines = 1)
            BasicTextField(
                state = state, lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(color = ink, fontSize = 16.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                onKeyboardAction = { go() },
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
            )
        }
        if (target != null) {
            val label = stringResource(R.string.ssh_connect)
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable(onClickLabel = label) { go() },
                contentAlignment = Alignment.Center,
            ) { Icon(Sym.KeyboardArrowRight, label, tint = MaterialTheme.colorScheme.onPrimary) }
        }
    }
}

@Composable
private fun Chip(style: StartStyle, label: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val ink = Color(style.labelColor)
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(cardColor(style)).clickable(onClick = onClick)
            .heightIn(min = 40.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon(ink)
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}
