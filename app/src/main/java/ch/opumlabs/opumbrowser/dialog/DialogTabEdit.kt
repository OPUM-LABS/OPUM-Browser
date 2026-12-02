package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.launchWork
import ch.opumlabs.opumbrowser.main.AppLog
import android.app.Activity
import android.content.ContentValues
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.dialog.DialogQuickColor.QuickColorListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.web.WebTabItem

/**
 * Edit a tab group: its name and its colour. [allTabs] is the activity's full tab list, [groupTabs] the tabs of the
 * group being edited, [initName] / [initColor] the current name / colour. Apply writes the new name and colour into the group's tabs
 * (the items in both lists and the `DbBookTab3` rows) on a background thread, then calls the listener (which closes the
 * dialog, as before); while it runs the button turns into Cancel. The colour opens the colour picker (`DialogQuickColor`,
 * still a legacy dialog). Compose now (on [ComposeBottomDialog]); constructor as before, it shows itself.
 */
class DialogTabEdit(
    private val activity: Activity?,
    private val allTabs: ArrayList<ch.opumlabs.opumbrowser.web.WebTabItem?>?,
    private val groupTabs: ArrayList<ch.opumlabs.opumbrowser.web.WebTabItem?>?,
    private val initName: String?,
    private val initColor: Int,
    dialogApplyListener: DialogApplyListener?,
) : ComposeBottomDialog(activity) {
    private var listener: DialogApplyListener? = dialogApplyListener
    private var colour by mutableIntStateOf(initColor)
    private var working by mutableStateOf(false)
    private var picker: DialogQuickColor? = null
    private var cancelled = false

    private fun save(name: String) {
        val trimmed = name.trim()
        val tabs = groupTabs
        if (colour == initColor && MainUtil.sameObject(trimmed, initName)) { dismiss(); return }
        if (tabs.isNullOrEmpty()) { dismiss(); return }
        working = true
        cancelled = false
        val chosenColour = colour
        val app = context.applicationContext
        taskScope.launchWork(app, "DialogTabEdit.save", {
            var done = false
            try {
                val db = DbBookTab.get(app).writableDatabase
                for (entry in tabs.toList()) {
                    if (cancelled) break
                    val tab = entry ?: continue
                    val index = tab.position
                    (if (allTabs == null || index < 0 || index >= allTabs.size) null else allTabs[index])?.let { original ->
                        tab.groupName = trimmed; tab.groupColor = chosenColour
                        original.groupName = trimmed; original.groupColor = chosenColour
                        val values = ContentValues()
                        values.put("_gname", trimmed)
                        values.put("_color", chosenColour)
                        DbUtil.updateWhere(db, "DbBookTab3_table", values, "_uid=?", arrayOf(tab.uid.toString()))
                    }
                }
                done = !cancelled
            } catch (e: Exception) {
                AppLog.skipped("DialogTabEdit.save", e)
            }
            done
        }) { done ->
            if (cancelled) { dismiss(); return@launchWork }
            if (done) {
                working = false
                listener?.onApply()
            } else {
                working = false
                MainUtil.showToast(context, R.string.update_fail)
            }
        }
    }

    override fun canCancelFromScrim(): Boolean = !working

    init {
        setSheet {
            var name by remember { mutableStateOf(initName ?: "") }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { try { focus.requestFocus() } catch (e: Exception) {
                AppLog.skipped("DialogTabEdit.save", e)
            } }
            if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !working) {
                    if (picker != null || activity == null) return@clickable
                    val start = if (colour == 0) -65536 else colour
                    var chooser: DialogQuickColor? = null
                    chooser = DialogQuickColor(activity, start, object : QuickColorListener {
                        override fun onColor(color: Int) { colour = color; chooser?.dismiss(); picker = null }
                    })
                    chooser.setOnDismissListener { picker = null }
                    picker = chooser
                }.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp).background(androidx.compose.ui.graphics.Color(if (colour == 0) -65536 else colour), CircleShape))
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it }, singleLine = true, enabled = !working,
                label = { Text(stringResource(R.string.name)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).focusRequester(focus),
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (working) { cancelled = true } else save(name) }) {
                    Text(stringResource(if (working) R.string.cancel else R.string.apply))
                }
            }
        }
        show()
    }

    override fun dismiss() {
        cancelled = true
        picker?.dismiss()
        picker = null
        listener = null
        super.dismiss()
    }
}
