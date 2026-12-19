package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.dialog.DialogDownUrl.Node
import ch.opumlabs.opumbrowser.R as AppR
import android.view.View
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import ch.opumlabs.opumbrowser.ui.components.Spinner
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

// Download sheet parts: header, body, form and action buttons of [DialogDownUrl].

@Composable
internal fun DialogDownUrl.Header() {
    @Suppress("UNUSED_VARIABLE") val tickNow = tick
    if (!on(lineFrame)) return
    val img = headerImage
    val big = thumbImage
    if (img != null && big != null && big.visibility == View.VISIBLE) {
        val w = with(LocalDensity.current) { headerImageW.toDp() }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { img },
                modifier = (if (headerImageW > 0) Modifier.width(w) else Modifier.fillMaxWidth()).height(140.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = iconImage
        if (icon != null && icon.visibility == View.VISIBLE) {
            AndroidView(factory = { icon }, modifier = Modifier.size(40.dp).clip(CircleShape))
            Spacer(Modifier.width(16.dp))
        }
        if (on(nameText)) {
            Text(nameText.shown(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun DialogDownUrl.Body() {
    @Suppress("UNUSED_VARIABLE") val tickNow = tick
    val preview = previewImage
    if (on(lineNode)) Form()
    if (preview != null && preview.visibility != View.GONE) {
        AndroidView(
            factory = { preview },
            modifier = Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 16.dp).alpha(if (preview.visibility == View.VISIBLE) 1f else 0f),
        )
    }
    val cover = loadCover
    if (on(cover)) {
        Box(Modifier.fillMaxWidth().height(if (coverTall) 224.dp else 96.dp), contentAlignment = Alignment.Center) {
            Spinner(Modifier.size(48.dp))
            val count = cover.count
            if (!count.isNullOrEmpty()) Text(count, style = MaterialTheme.typography.titleMedium)
        }
    }
    val note = statusText
    if (note != null && on(note)) {
        Text(
            note.shown(), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
    val report = errorReport
    if (report != null && on(report)) {
        OutlinedButton(onClick = { report.click?.onClick(null) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(report.shown())
        }
    }
}

@Composable
internal fun DialogDownUrl.Form() {
    if (on(existsText)) {
        Text(
            existsText.shown(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
    val ed = nameField
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = ed.shown(),
            onValueChange = { onNameChanged(it) },
            label = { Text(nameLabel.shown()) },
            singleLine = true,
            supportingText = sizeText.let { size -> if (on(size)) { { Text(size.shown()) } } else null },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onNameDone() }),
            modifier = Modifier.weight(1f),
        )
        val size = sizeLabel
        if (on(size)) {
            IconButton(onClick = { size.click?.onClick(null) }) {
                Icon(painterResource(AppR.drawable.outline_contact_support_black_20), stringResource(AppR.string.size))
            }
        }
        val set = settingsNode
        if (on(set)) {
            IconButton(onClick = { set.click?.onClick(null) }) {
                Icon(painterResource(AppR.drawable.outline_settings_black_20), stringResource(AppR.string.setting))
            }
        }
    }
    val loc = locationNode
    if (on(loc)) {
        Box {
            Row(
                Modifier.fillMaxWidth().clickable { loc.click?.onClick(null) }.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    BadgedBox(badge = { if (loc.dot) Badge() }) {
                        Text(locationLabel.shown(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val path = pathNode
                    Text(
                        path.shown(), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (path.color == MainConst.WARN_RED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = folderMenu, onDismiss = { folderMenu = false }) {
                folderItems.forEachIndexed { id, label ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { folderMenu = false; dismissNowStep().onItem(null, id) })
                }
                DropdownMenuItem(
                    text = { Text(stringResource(AppR.string.direct_select)) },
                    onClick = { folderMenu = false; dismissNowStep().onItem(null, folderItems.size) },
                )
            }
        }
        // the file's actions with labels (they were four unlabelled round icons next to the location)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
        ) {
            Action(moveAction, AppR.drawable.outline_apps_black_24, AppR.string.open_with)
            Action(shareAction, AppR.drawable.outline_share_black_24, AppR.string.share)
            val media = contentType.orEmpty().let { it.startsWith("video") || it.startsWith("audio") || it.contains("mpegurl", ignoreCase = true) }
            if (media) Action(playAction, AppR.drawable.baseline_play_arrow_black_24, AppR.string.play)
            // a PDF opens in the app's own viewer
            else Action(playAction, AppR.drawable.outline_visibility_black_24, if (sizeLoaded) AppR.string.open_url else AppR.string.preview)
        }
    }
}

@Composable
internal fun DialogDownUrl.Action(node: Node?, icon: Int, label: Int) {
    if (node == null || !on(node)) return
    // the label is part of the button: a tap on the word counts too
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button) { node.click?.onClick(null) }
            .widthIn(min = 64.dp).padding(4.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
