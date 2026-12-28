package ch.opumlabs.opumbrowser.ui.lists

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.down.ChecksumMaker
import ch.opumlabs.opumbrowser.down.ChecksumText
import ch.opumlabs.opumbrowser.down.DownCheck
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.OpumSheet
import ch.opumlabs.opumbrowser.ui.components.Sym
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** The result under a finished download in the list; nothing when there was nothing to compare with. */
@Composable
internal fun DownloadCheckLine(check: String?) {
    when (remember(check) { DownCheck.decode(check).result }) {
        DownCheck.MATCHES -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Sym.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Text(
                stringResource(R.string.down_verified), Modifier.padding(start = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
        DownCheck.DIFFERS -> Text(
            stringResource(R.string.down_sum_differs),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error,
        )
    }
}

/** A tapped file that is not the published one: load it again, or keep it. */
@Composable
internal fun DownloadDiffersSheet(name: String, onAgain: () -> Unit, onKeep: () -> Unit, onDismiss: () -> Unit) {
    OpumSheet(onDismiss = onDismiss, title = stringResource(R.string.down_sum_differs), subtitle = name) {
        Text(
            stringResource(R.string.down_sum_warn), Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DialogButtonRow {
            DialogButton(stringResource(R.string.down_sum_keep), { onKeep(); close() }, filled = false)
            DialogButton(stringResource(R.string.down_again), { onAgain(); close() })
        }
    }
}

/**
 * A file's details: [lines] (place, address, size, date), its SHA-256 and a field to compare a checksum by hand. The
 * SHA-256 of a file that was saved without one is calculated on request. What the user enters is not a published checksum:
 * it changes nothing about the file's result.
 */
@Composable
internal fun DownloadDetailsSheet(item: ChildItem, lines: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val made = remember(item) { mutableStateMapOf<String, String>().apply { DownCheck.decode(item.check).sha256?.let { put(DownCheck.SHA256, it) } } }
    val result = remember(item) { DownCheck.decode(item.check).result }
    var wanted by remember(item) { mutableStateOf<String?>(null) } // the algorithm being calculated
    var failed by remember(item) { mutableStateOf(false) }
    var typed by remember(item) { mutableStateOf("") }
    val entered = remember(typed) { ChecksumText.typed(typed) }

    LaunchedEffect(entered) { entered?.first?.let { if (made[it] == null) wanted = it } }
    LaunchedEffect(wanted) {
        val algorithm = wanted ?: return@LaunchedEffect
        failed = false
        val hex = checksumOf(context, item.path, algorithm)
        if (hex == null) failed = true
        else {
            made[algorithm] = hex
            if (algorithm == DownCheck.SHA256) {
                item.check = DownCheck.decode(item.check).apply { sha256 = hex }.encode()
                DbBookDown.setCheck(context, item.id, item.check.orEmpty())
            }
        }
        wanted = null
    }
    val fits = entered?.let { (algorithm, hex) -> made[algorithm]?.let { it == hex } }

    OpumSheet(
        onDismiss = onDismiss, title = item.name ?: stringResource(R.string.details),
        actions = { TextButton(onClick = { close() }) { Text(stringResource(R.string.ok)) } },
    ) {
        val text = Modifier.padding(horizontal = 24.dp)
        Text(lines, text.padding(vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.sec_sha256), text.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall)
        val sha = made[DownCheck.SHA256]
        if (sha != null) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                SelectionContainer(Modifier.weight(1f)) {
                    Text(sha, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
                IconButton(onClick = { MainUtil.copyTextToast(context, R.string.copied_clipboard, "SHA-256", sha) }) {
                    Icon(painterResource(R.drawable.outline_content_copy_black_24), stringResource(R.string.copy_text), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            when (result) {
                DownCheck.MATCHES -> ResultLine(true, R.string.down_sum_match)
                DownCheck.DIFFERS, DownCheck.KEPT -> ResultLine(false, R.string.down_sum_differs)
            }
        } else if (wanted != DownCheck.SHA256) {
            TextButton(onClick = { wanted = DownCheck.SHA256 }, modifier = Modifier.padding(horizontal = 12.dp)) { Text(stringResource(R.string.down_sum_make)) }
        }
        OutlinedTextField(
            value = typed, onValueChange = { typed = it }, singleLine = true,
            label = { Text(stringResource(R.string.down_sum_paste)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            isError = fits == false,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        )
        when {
            wanted != null -> Row(text, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.down_sum_making), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            failed -> ResultLine(false, R.string.invalid_path)
            fits != null -> ResultLine(fits, if (fits) R.string.down_sum_same else R.string.down_sum_other)
        }
        Spacer(Modifier.size(8.dp))
    }
}

@Composable
private fun ResultLine(good: Boolean, text: Int) {
    val color = if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(Modifier.padding(horizontal = 24.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (good) Sym.Check else Sym.Warning, null, tint = color, modifier = Modifier.size(20.dp))
        Text(stringResource(text), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** The checksum of the file at [path], or null when it cannot be read. */
private suspend fun checksumOf(context: Context, path: String?, algorithm: String): String? = withContext(Dispatchers.IO) {
    try {
        StreamUtil.openUriInput(context, path)?.use { input ->
            val maker = ChecksumMaker(listOf(algorithm))
            val buffer = ByteArray(256 * 1024)
            while (true) {
                ensureActive() // the sheet was closed
                val count = input.read(buffer)
                if (count < 0) break
                maker.update(buffer, count)
            }
            maker.finish()[algorithm]
        }
    } catch (e: java.io.IOException) {
        AppLog.skipped("DownloadCheckSheets.checksumOf", e)
        null
    } catch (e: SecurityException) {
        AppLog.skipped("DownloadCheckSheets.checksumOf", e)
        null
    }
}
