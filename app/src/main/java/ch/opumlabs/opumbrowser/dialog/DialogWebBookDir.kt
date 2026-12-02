package ch.opumlabs.opumbrowser.dialog

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.dialog.DialogWebBookMove.BookMoveListener
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog

/**
 * "Create folder" in the bookmarks list: a name field (focused, keyboard up) and the create button. The caller sets
 * [appContext] (context), [parentFolder] (parent folder path) and [moveListener] (list listener), then calls [build], which shows the sheet. The folder is
 * created in the background (button turns into Cancel / Canceling), unchanged. Compose now (on
 * [ComposeBottomDialog]).
 */
class DialogWebBookDir(context: Context?) : ComposeBottomDialog(context) {
    var appContext: Context? = null
    var moveListener: BookMoveListener? = null
    var parentFolder: String? = null
    private var createJob: Job? = null
    var creating: Boolean = false

    private var field by mutableStateOf(TextFieldValue(""))
    private var busy by mutableStateOf(false)
    private var canceling by mutableStateOf(false)
    private var shown = false

    /** Builds and shows the sheet (old: built the views, then showed). */
    fun build() {
        if (shown || appContext == null) return
        shown = true
        field = TextFieldValue("")
        setSheet {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            Text(
                stringResource(R.string.create_folder),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
            )
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                enabled = !busy,
                singleLine = true,
                label = { Text(stringResource(R.string.input_name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { createFolder() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { if (busy) cancelCreate() else createFolder() }, enabled = !canceling) {
                    Text(
                        stringResource(
                            when {
                                canceling -> R.string.canceling
                                busy -> R.string.cancel
                                else -> R.string.create_folder
                            }
                        )
                    )
                }
            }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
        }
        show()
    }

    private fun createFolder() {
        if (creating || busy) return
        creating = true
        startCreate()
        creating = false
    }

    /** Checks the name and creates the folder in the background. */
    fun startCreate() {
        val name = field.text.trim()
        val context = appContext
        if (name.isNullOrEmpty()) {
            showToast(context, AppR.string.input_name)
            return
        }
        if (DbBookWeb.hasFolder(context, parentFolder, name)) {
            showToast(appContext, AppR.string.exist_name)
            return
        }
        val parent = parentFolder
        createJob?.cancel()
        applyBusy(true)
        createJob = taskScope.launch {
            try {
                val id = offMain(context, "DialogWebBookDir.create") {
                    DbBookWeb.addFolder(-1L, context, parent, name, true)?.id
                }
                if (id == null) {
                    showToast(context, AppR.string.fail)
                    applyBusy(false)
                    return@launch
                }
                showToast(context, AppR.string.success)
                moveListener?.onMoved(arrayListOf(id), parent)
            } catch (e: CancellationException) {
                // Cancel (or a failure) while creating closes the sheet
                dismiss()
                throw e
            }
        }
    }

    /** Cancel: stops a running task (button shows "Canceling"), or closes. */
    fun cancelCreate() {
        if (!createJob.running) {
            dismiss()
            return
        }
        canceling = true
        createJob?.cancel()
    }

    /** Busy state while the task runs. */
    fun applyBusy(newBusy: Boolean) {
        busy = newBusy
        if (!newBusy) canceling = false
        setCanceledOnTouchOutside(!newBusy)
    }

    override fun cancel() {
        cancelCreate()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        createJob?.cancel()
        appContext = null
        moveListener = null
        parentFolder = null
        super.dismiss()
    }

    companion object {
    }
}
