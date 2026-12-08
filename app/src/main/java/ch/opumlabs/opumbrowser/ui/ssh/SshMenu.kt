package ch.opumlabs.opumbrowser.ui.ssh

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.MenuActionIcon
import ch.opumlabs.opumbrowser.ui.browser.MenuLabel
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import ch.opumlabs.opumbrowser.ui.components.CapFontScale
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.state.AppState
import kotlin.math.roundToInt

/**
 * The SSH menu (2026-12-07, owner: "follow the web-mode menu"): the browser's main menu sheet with SSH's own actions —
 * the header row (Keys, Saved logins, Workspaces, Settings) and the tiles under it in the web menu's grid (its columns),
 * with the web menu's icons where an action has one (new tab = New session, reload = Reconnect…). Actions that need a
 * session are dimmed on the start screen. Keep screen on is a switch tile, filled while on (as Desktop site in the web
 * menu). Text size opens [SshTextSizeSheet], as the web menu's Text size opens its slider; Terminal colours opens
 * [TerminalColorsSheet] (the setting of Settings › General).
 */
class SshMenu(context: Context, private val host: Host) : ComposeBottomDialog(context) {

    interface Host {
        /** A session is in front (not the start screen). */
        val inSession: Boolean
        val hasSessions: Boolean
        fun newSession()
        fun reconnect()
        fun closeSession()
        fun closeAll()
        /** The session's files (SFTP), [SftpScreen]. */
        fun files()
        /** Split screen: two sessions at once ([SshSplitSheet]). */
        fun split()
        fun copyCommand()
        fun textSize()
        /** The terminal's colours ([TerminalColorsSheet]). */
        fun colors()
        fun keys()
        fun logins()
        fun workspaces()
        fun web()
        fun settings()
    }

    init {
        setSheet {
            CapFontScale {
                val dark = AppState.darkUi
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Head(stringResource(R.string.ssh_keys), { VectorIcon(SshIcons.Key, 22.dp) }) { pick { host.keys() } }
                    Head(stringResource(R.string.ssh_logins), { VectorIcon(SshIcons.Login, 22.dp) }) { pick { host.logins() } }
                    Head(stringResource(R.string.workspaces), { MenuActionIcon(74, 22.dp) }) { pick { host.workspaces() } }
                    Head(stringResource(R.string.setting), {
                        Image(painterResource(if (dark) R.drawable.outline_settings_dark_20 else R.drawable.outline_settings_black_20), null, Modifier.size(22.dp))
                    }) { pick { host.settings() } }
                }
                HorizontalDivider()
                val keepAwake by MainSettings.sshKeepAwake.flow.collectAsState()
                val tiles = listOf<@Composable (Modifier) -> Unit>(
                    { Tile(it, stringResource(R.string.ssh_new_session), { MenuActionIcon(5, 28.dp) }) { pick { host.newSession() } } },
                    { Tile(it, stringResource(R.string.ssh_reconnect), { MenuActionIcon(35, 28.dp) }, host.inSession) { pick { host.reconnect() } } },
                    { Tile(it, stringResource(R.string.ssh_close_session), { MenuActionIcon(38, 28.dp) }, host.inSession) { pick { host.closeSession() } } },
                    { Tile(it, stringResource(R.string.ssh_copy_command), { MenuActionIcon(43, 28.dp) }, host.inSession) { pick { host.copyCommand() } } },
                    { Tile(it, stringResource(R.string.split_screen), { MenuActionIcon(84, 28.dp) }, host.inSession) { pick { host.split() } } },
                    { Tile(it, stringResource(R.string.sftp_files), { Drawn(R.drawable.outline_folder_black_24, R.drawable.outline_folder_dark_24) }, host.inSession) { pick { host.files() } } },
                    { Tile(it, stringResource(R.string.ssh_text_size), { MenuActionIcon(19, 28.dp) }) { pick { host.textSize() } } },
                    { Tile(it, stringResource(R.string.ssh_colors), { Drawn(R.drawable.outline_palette_black_24, R.drawable.outline_palette_dark_24) }) { pick { host.colors() } } },
                    { modifier ->
                        // a switch: the menu stays open, the icon filled while it is on
                        Tile(modifier, stringResource(R.string.ssh_screen_on), { Switched(keepAwake, R.drawable.outline_brightness_6_black_24, R.drawable.outline_brightness_6_dark_24) }, role = Role.Switch) {
                            MainSettings.edit(context) { set(MainSettings.sshKeepAwake, !keepAwake) }
                        }
                    },
                    { Tile(it, stringResource(R.string.ssh_close_all), { MenuActionIcon(39, 28.dp) }, host.hasSessions) { pick { host.closeAll() } } },
                    { Tile(it, stringResource(R.string.ssh_web), { VectorIcon(SshIcons.Web, 28.dp) }) { pick { host.web() } } },
                )
                // the web menu's columns and row height
                val columns = MainSettings.menuColumns.value.let { if (it <= 0) 5 else it }
                val rowHeight = 84 + ((ch.opumlabs.opumbrowser.ui.components.cappedFontScale() - 1f) * 48).toInt().coerceAtLeast(0)
                Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)) {
                    for (row in tiles.chunked(columns)) {
                        Row(Modifier.fillMaxWidth().height(rowHeight.dp)) {
                            for (tile in row) tile(Modifier.weight(1f))
                            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        show()
    }

    /** Closes the menu, then runs [action] (as the web menu does with its items). */
    private fun pick(action: () -> Unit) {
        dismiss()
        action()
    }
}

/** The icons' colour in the menus: that of the web menu's drawables (black / dark variants). */
@Composable
private fun ink(): Color = if (AppState.darkUi) Color(0xFFF1F1F1) else Color(0xFF212121)

@Composable
private fun VectorIcon(icon: ImageVector, size: Dp) = Icon(icon, null, tint = ink(), modifier = Modifier.size(size))

/** A drawable of the web menu's kind (black / dark variants). */
@Composable
private fun Drawn(black: Int, dark: Int) = Image(painterResource(if (AppState.darkUi) dark else black), null, Modifier.size(28.dp))

/** A switch tile's icon: filled with the main colour while [on], as the web menu's Desktop site. */
@Composable
private fun Switched(on: Boolean, black: Int, dark: Int) {
    if (on) {
        Box(Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(black), null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
        }
    } else {
        Image(painterResource(if (AppState.darkUi) dark else black), null, Modifier.size(28.dp))
    }
}

/** One button of the header row, as the web menu's. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.Head(label: String, icon: @Composable () -> Unit, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        MenuLabel(label, MaterialTheme.typography.labelSmall, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp))
    }
}

/** One tile of the grid, as the web menu's: icon and a label of up to two lines; dimmed and inactive unless [enabled]. */
@Composable
private fun Tile(
    modifier: Modifier, label: String, icon: @Composable () -> Unit, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit,
) {
    Column(
        modifier.clickable(enabled = enabled, role = role, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp).alpha(if (enabled) 1f else 0.38f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        MenuLabel(
            label, MaterialTheme.typography.labelMedium.copy(lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph),
            Color.Unspecified, Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * The terminal's text size (2026-12-07), as the web menu's Text size sheet: − slider + with the size, Reset and OK. The
 * terminal follows at once behind the sheet ([setSize]); pinching the terminal still works too.
 */
class SshTextSizeSheet(context: Context, start: Float, private val setSize: (Float) -> Unit) : ComposeBottomDialog(context) {
    private var size by mutableFloatStateOf(start)

    private fun change(sp: Float) {
        val next = sp.coerceIn(SshViewClient.MIN_SP, SshViewClient.MAX_SP).roundToInt().toFloat()
        if (next == size) return
        size = next
        setSize(next)
    }

    init {
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp, start = 24.dp, end = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.ssh_text_size), style = MaterialTheme.typography.titleMedium)
                Text(size.roundToInt().toString(), style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { change(size - 1) }) {
                    Icon(painterResource(R.drawable.outline_remove_black_24), contentDescription = stringResource(R.string.ssh_text_smaller))
                }
                AppSlider(
                    value = size, onValueChange = { change(it) },
                    valueRange = SshViewClient.MIN_SP..SshViewClient.MAX_SP, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { change(size + 1) }) {
                    Icon(painterResource(R.drawable.outline_add_black_24), contentDescription = stringResource(R.string.ssh_text_bigger))
                }
            }
            DialogButtonRow {
                DialogButton(stringResource(R.string.reset), { change(DEFAULT_SP) }, filled = false)
                DialogButton(stringResource(R.string.ok), { dismiss() })
            }
        }
        show()
    }

    companion object {
        /** The size a new install starts with (`MainSettings.sshFont`). */
        const val DEFAULT_SP = 13f
    }
}
