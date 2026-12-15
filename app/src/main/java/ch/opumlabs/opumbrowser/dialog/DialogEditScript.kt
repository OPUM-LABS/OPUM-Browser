package ch.opumlabs.opumbrowser.dialog

import android.app.Activity
import android.widget.FrameLayout
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogSeekAudio.DialogSeekListener
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.script.ScriptSaver
import ch.opumlabs.opumbrowser.ui.browser.ComposeFullDialog
import ch.opumlabs.opumbrowser.ui.components.Spinner
import ch.opumlabs.opumbrowser.ui.components.Sym
import ch.opumlabs.opumbrowser.ui.viewer.CodeEdit
import ch.opumlabs.opumbrowser.ui.viewer.FindBar
import ch.opumlabs.opumbrowser.ui.viewer.TextFinder
import ch.opumlabs.opumbrowser.ui.viewer.TextRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Full-screen user script editor ([item] = the script to edit, null = a new one from the template): line numbers, undo,
 * search, and a row of the signs a phone keyboard hides ([CodeEdit]). Save stores it ([ScriptSaver]), tells
 * [listener] and closes; Back asks first when there are changes. Shows itself.
 */
class DialogEditScript(private val activity: Activity, item: ChildItem?, listener: EditUrlListener?) : ComposeFullDialog(activity) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val saver = ScriptSaver(context.applicationContext, item)
    private val edit = CodeEdit(context)
    private val finder = TextFinder()
    private var listener: EditUrlListener? = listener
    private var confirm: DialogSaveConfirm? = null
    private var original = ""
    private var busy by mutableStateOf(true)
    private var changed by mutableStateOf(item == null)
    private var changes by mutableIntStateOf(0)
    private val title = item?.name

    init {
        edit.isEnabled = false
        setPage { Page() }
        @Suppress("DEPRECATION") window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setCanceledOnTouchOutside(false)
        show()
        runInBackground {
            val text = saver.load() ?: saver.template()
            main.post {
                original = text
                edit.start(text)
                edit.onText = { changes++; changed = item == null || edit.length() != original.length || !edit.text.contentEquals(original) }
                edit.isEnabled = true
                busy = false
            }
        }
    }

    @Composable
    private fun Page() {
        val colors = MaterialTheme.colorScheme
        SideEffect { edit.setColors(colors.onSurface.toArgb(), colors.outline.toArgb(), colors.secondaryContainer.toArgb(), colors.primaryContainer.toArgb(), colors.primary.toArgb()) }
        Surface(Modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                if (finder.open) FindBar(finder) else Bar()
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        factory = { edit.apply { layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT) } },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (busy) Spinner(Modifier.align(Alignment.Center))
                }
                if (!finder.open) Signs()
            }
        }
        LaunchedEffect(finder.query, changes) {
            if (finder.query.isEmpty()) {
                finder.places = IntArray(0)
                finder.current = -1
            } else {
                delay(150)
                val from = edit.selectionStart
                val text = edit.text.toString()
                val found = withContext(Dispatchers.Default) { TextRows.find(text, finder.query) }
                finder.places = found
                finder.current = if (found.isEmpty()) -1 else found.indexOfFirst { it >= from }.coerceAtLeast(0)
            }
        }
        LaunchedEffect(finder.places, finder.current) { edit.showPlaces(finder.places, finder.query.length, finder.current) }
    }

    @Composable
    private fun Bar() {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { tryClose() }) { Icon(Sym.ArrowBack, stringResource(R.string.navigate_up)) }
            Text(
                title ?: stringResource(R.string.new_script), style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            IconButton(onClick = { edit.undo() }, enabled = !busy && changes > 0) {
                Icon(painterResource(R.drawable.outline_undo_white_24), stringResource(R.string.undo_action))
            }
            IconButton(onClick = { edit.redo() }, enabled = !busy && changes > 0) {
                Icon(painterResource(R.drawable.outline_redo_white_24), stringResource(R.string.a11y_redo))
            }
            IconButton(onClick = { finder.open = true }, enabled = !busy) { Icon(Sym.Search, stringResource(R.string.search_action)) }
            TextButton(onClick = { save() }, enabled = !busy && changed) { Text(stringResource(R.string.save)) }
        }
    }

    /** The signs scripts need all the time, typed at the cursor. */
    @Composable
    private fun Signs() {
        // left to right like the code, or a "{" would show mirrored in a right-to-left language
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
        ) { Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                for (sign in SIGNS) {
                    TextButton(onClick = { edit.type(if (sign == "Tab") "    " else sign) }, enabled = !busy, modifier = Modifier.widthIn(min = 44.dp)) {
                        Text(sign, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } }
    }

    private fun save() {
        if (busy) return
        val text = edit.text.toString()
        if (text.isBlank()) {
            MainUtil.showToast(context, R.string.empty)
            return
        }
        busy = true
        runInBackground {
            val result = saver.save(text)
            main.post {
                busy = false
                if (result.id > 0) {
                    val told = listener
                    listener = null
                    told?.onSaved(result.id, null, null)
                    dismiss()
                } else if (result.exists) {
                    MainUtil.showToast(context, R.string.exist_name)
                } else {
                    FileNames.showToastText(context, result.error?.takeIf { it.isNotEmpty() } ?: context.getString(R.string.check_format))
                }
            }
        }
    }

    /** Back may first ask to save the changes: no preview. */
    override fun backCloses(): Boolean = false

    private fun tryClose() {
        if (finder.open) {
            finder.close()
            return
        }
        // a new script that was not touched is not worth a question
        if (!changed || changes == 0) {
            dismiss()
            return
        }
        if (busy || confirm != null) return
        confirm = DialogSaveConfirm(activity, object : DialogSeekListener {
            override fun onValue(newValue: Int) {
                if (newValue == 0) save() else dismiss()
            }
        }).also { it.setOnDismissListener { confirm = null } }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = tryClose()

    override fun dismiss() {
        confirm?.dismiss()
        confirm = null
        listener = null
        super.dismiss()
    }

    private companion object {
        val SIGNS = listOf("Tab", "{", "}", "(", ")", "[", "]", ";", "=", "\"", "'", "`", "/", "*", "<", ">", "!", "&", "|", "$", "_", ":", "+", "-")
    }
}
