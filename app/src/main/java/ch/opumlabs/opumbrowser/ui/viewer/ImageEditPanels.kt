package ch.opumlabs.opumbrowser.ui.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.editor.EditorEmoji
import ch.opumlabs.opumbrowser.editor.HideStyle
import ch.opumlabs.opumbrowser.editor.LineKind
import ch.opumlabs.opumbrowser.editor.PhotoLook
import ch.opumlabs.opumbrowser.editor.StickerMark
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.components.AppSlider
import ch.opumlabs.opumbrowser.ui.components.ChoiceButtons
import ch.opumlabs.opumbrowser.ui.components.ColorWheelPicker
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.OpumSheetDialog
import kotlin.math.roundToInt

/** The image editor's tools and what each of them can be set to; everything works at once, without an Apply button. */

private class ToolEntry(val tool: EditTool, val icon: Int, val label: Int)

private val TOOLS = listOf(
    ToolEntry(EditTool.CROP, R.drawable.outline_crop_white_24, R.string.crop_save),
    ToolEntry(EditTool.DRAW, R.drawable.outline_edit_white_24, R.string.a11y_draw),
    ToolEntry(EditTool.HIDE, R.drawable.outline_visibility_off_black_24, R.string.photo_hide),
    ToolEntry(EditTool.TEXT, R.drawable.outline_text_format_white_24, R.string.a11y_text),
    ToolEntry(EditTool.EMOJI, R.drawable.outline_sentiment_satisfied_white_24, R.string.a11y_emoji),
    ToolEntry(EditTool.EFFECTS, R.drawable.outline_photo_filter_white_24, R.string.a11y_effects),
)

@Composable
internal fun ToolRow(tool: EditTool, enabled: Boolean, onTool: (EditTool) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        for (entry in TOOLS) {
            val active = entry.tool == tool
            val tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    .selectable(active, enabled = enabled, role = Role.Tab) { onTool(if (active) EditTool.NONE else entry.tool) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(52.dp, 32.dp).clip(CircleShape).background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(entry.icon), null, tint = if (enabled) tint else tint.copy(alpha = 0.38f)) }
                Text(
                    stringResource(entry.label), Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.38f),
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private val LINES = listOf(
    Triple(LineKind.PEN, R.drawable.outline_edit_white_24, R.string.photo_pen),
    Triple(LineKind.MARKER, R.drawable.outline_marker_black_24, R.string.photo_marker),
    Triple(LineKind.ARROW, R.drawable.outline_call_made_black_24, R.string.photo_arrow),
    Triple(LineKind.LINE, R.drawable.outline_line_black_24, R.string.photo_line),
    Triple(LineKind.BOX, R.drawable.outline_crop_square_black_24, R.string.photo_box),
    Triple(LineKind.ERASER, R.drawable.baseline_erase_white_24, R.string.a11y_eraser),
)

/** [onSize] and [onColor] run while a slider or the colour wheel moves, [onDone] when the finger is up. */
@Composable
internal fun DrawPanel(
    kind: LineKind, onKind: (LineKind) -> Unit,
    size: Int, onSize: (Int) -> Unit,
    color: Int, onColor: (Int) -> Unit,
    alpha: Int, onAlpha: (Int) -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((line, icon, label) in LINES) {
                IconToggleButton(
                    checked = line == kind, onCheckedChange = { onKind(line) },
                    colors = IconToggleButtonColors(
                        Color.Transparent, MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, MaterialTheme.colorScheme.onSurfaceVariant,
                        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Icon(painterResource(icon), stringResource(label)) }
            }
        }
        SliderRow(stringResource(R.string.color_size), size, 1..40, onSize, onDone) {
            // the dot is as thick as the line will be
            val shown = if (kind == LineKind.ERASER) MaterialTheme.colorScheme.outline else Color(color).copy(alpha = if (kind == LineKind.MARKER) 0.4f else (100 - alpha) / 100f)
            Box(Modifier.size(size.coerceAtLeast(2).dp).clip(CircleShape).background(shown))
        }
        if (kind != LineKind.ERASER) ColorRow(color, onColor, onDone, if (kind == LineKind.MARKER) null else alpha, onAlpha)
    }
}

@Composable
private fun SliderRow(
    label: String, value: Int, range: IntRange, onValue: (Int) -> Unit, onDone: () -> Unit, preview: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        AppSlider(
            value = value.toFloat(), onValueChange = { onValue(it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
            onValueChangeFinished = onDone, modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        Box(Modifier.padding(start = 12.dp).size(44.dp), contentAlignment = Alignment.Center) {
            if (preview != null) preview() else Text("$value", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ColorRow(color: Int, onColor: (Int) -> Unit, onDone: () -> Unit, alpha: Int?, onAlpha: (Int) -> Unit) {
    var wheel by remember { mutableStateOf(false) }
    val preset = MainConst.presetColors.contains(color)
    val more = stringResource(R.string.photo_more_colors)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (value in MainConst.presetColors) ColorDot(value == color, "#%06X".format(value and 0xFFFFFF), Brush.linearGradient(listOf(Color(value), Color(value))), Color(value)) {
            onColor(value)
            onDone()
        }
        ColorDot(
            !preset, more,
            Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)), Color.Gray,
        ) { wheel = true }
    }
    if (wheel) {
        OpumSheet(onDismiss = { wheel = false }, title = more) {
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                ColorWheelPicker(
                    color, onChange = onColor, onCommit = { onColor(it); onDone() },
                    wheelDescription = more, brightnessLabel = stringResource(R.string.brightness),
                )
                if (alpha != null) {
                    Text(stringResource(R.string.color_alpha), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyMedium)
                    AppSlider(value = alpha.toFloat(), onValueChange = { onAlpha(it.roundToInt()) }, valueRange = 0f..90f, onValueChangeFinished = onDone)
                }
            }
        }
    }
}

@Composable
private fun ColorDot(chosen: Boolean, name: String, fill: Brush, middle: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp, 48.dp).selectable(chosen, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(fill).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
            if (chosen) Icon(painterResource(R.drawable.outline_check_black_24), null, Modifier.size(18.dp), tint = if (middle.luminance() > 0.4f) Color.Black else Color.White)
        }
    }
}

@Composable
internal fun HidePanel(style: HideStyle, onStyle: (HideStyle) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        val labels = listOf(R.string.photo_pixelate, R.string.photo_blur, R.string.photo_cover)
        ChoiceButtons(HideStyle.entries.size, style.ordinal, { onStyle(HideStyle.entries[it]) }, Modifier.fillMaxWidth()) {
            Text(stringResource(labels[it]), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        Text(
            stringResource(R.string.photo_hide_hint), Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Text or emoji: add one, and change the chosen one. [size] is its height in percent of the picture's shorter side. */
@Composable
internal fun StickerPanel(
    emoji: Boolean, chosen: StickerMark?, size: Int,
    onAdd: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onSize: (Int) -> Unit, onColor: (Int) -> Unit, onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(onClick = onAdd) {
                Icon(painterResource(R.drawable.outline_add_black_24), null, Modifier.size(18.dp))
                Text(stringResource(if (emoji) R.string.photo_add_emoji else R.string.photo_add_text), Modifier.padding(start = 8.dp))
            }
            Spacer(Modifier.weight(1f))
            if (chosen != null) {
                if (!chosen.emoji) IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.outline_edit_black_24), stringResource(R.string.edit)) }
                IconButton(onClick = onDelete) { Icon(painterResource(R.drawable.outline_delete_black_24), stringResource(R.string.delete)) }
            }
        }
        if (chosen != null) {
            SliderRow(stringResource(R.string.size), size, 2..60, onSize, onDone)
            if (!chosen.emoji) ColorRow(chosen.color, onColor, onDone, null) {}
        }
    }
}

@Composable
internal fun EffectPanel(
    look: PhotoLook, strength: Int, thumbs: List<Bitmap>,
    onLook: (PhotoLook) -> Unit, onStrength: (Int) -> Unit, onDone: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (look != PhotoLook.NONE) SliderRow(stringResource(R.string.photo_strength), strength, (if (look.both) -100 else 0)..100, onStrength, onDone)
        LazyRow(
            state = rememberLazyListState(initialFirstVisibleItemIndex = (look.ordinal - 1).coerceAtLeast(0)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(PhotoLook.entries) { index, entry ->
                val chosen = entry == look
                Column(
                    Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).selectable(chosen, role = Role.RadioButton) { onLook(entry) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.size(76.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
                    ) {
                        thumbs.getOrNull(index)?.let { Image(remember(it) { it.asImageBitmap() }, null, Modifier.fillMaxSize().then(if (chosen) Modifier.padding(3.dp).clip(RoundedCornerShape(9.dp)) else Modifier), contentScale = ContentScale.Crop) }
                    }
                    Text(
                        stringResource(entry.title), Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.labelSmall,
                        color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, minLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The shapes of the crop frame: width to height, as they read for a tall or a wide picture. */
internal fun cropRatios(width: Int, height: Int): List<Pair<String, Float>> {
    val tall = height > width
    return listOf(1 to 1, 4 to 3, 3 to 2, 16 to 9).map { (a, b) ->
        if (tall) "$b:$a" to b.toFloat() / a else "$a:$b" to a.toFloat() / b
    }
}

@Composable
internal fun CropPanel(
    width: Int, height: Int, ratio: Float, changed: Boolean,
    onRatio: (Float) -> Unit, onTurn: () -> Unit, onFlip: (Boolean) -> Unit, onCrop: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(ratio == 0f, { onRatio(0f) }, { Text(stringResource(R.string.photo_free)) })
            for ((label, value) in cropRatios(width, height)) FilterChip(kotlin.math.abs(ratio - value) < 0.001f, { onRatio(value) }, { Text(label) })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTurn) { Icon(painterResource(R.drawable.outline_rotate_right_black_24), stringResource(R.string.photo_rotate)) }
            IconButton(onClick = { onFlip(true) }) { Icon(painterResource(R.drawable.outline_flip_black_24), stringResource(R.string.photo_flip_h)) }
            IconButton(onClick = { onFlip(false) }) { Icon(painterResource(R.drawable.outline_flip_black_24), stringResource(R.string.photo_flip_v), Modifier.rotate(90f)) }
            Spacer(Modifier.weight(1f))
            Button(onClick = onCrop, enabled = changed) { Text(stringResource(R.string.crop_save)) }
        }
    }
}

@Composable
internal fun EmojiSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    OpumSheetDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        title = { Text(stringResource(R.string.photo_add_emoji)) },
        text = {
            LazyVerticalGrid(columns = GridCells.Adaptive(52.dp), modifier = Modifier.height(320.dp)) {
                items(EditorEmoji.emojis.filterNotNull()) { emoji ->
                    Box(Modifier.size(52.dp).clickable { onPick(emoji) }, contentAlignment = Alignment.Center) {
                        Text(emoji, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        },
    )
}

/** Writes a new text or changes one ([old]). */
@Composable
internal fun TextSheet(old: String, onText: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(old) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OpumSheetDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.a11y_text)) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth().focusRequester(focus), maxLines = 5)
        },
        confirmButton = { TextButton(onClick = { onText(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
