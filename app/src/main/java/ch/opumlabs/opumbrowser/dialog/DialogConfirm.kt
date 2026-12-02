package ch.opumlabs.opumbrowser.dialog

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.components.Sym

/**
 * The confirm / notice sheet used for the copyright notice (screen capture and site images), the dark-mode notice
 * (with "Check version"), storage notices (with Settings), filter and free-text warnings. Content as before, chosen by
 * the constructor: optional "Tip" header ([showIcon]), message ([messageRes] / [messageText]) and second message ([subText]), a title ([titleRes]) with
 * indented points ([point1Res] / [point1Text], [point2Res], [point3Res], [point4Res]), a centred note ([noteRes]), an extra button ([checkRes] → [DialogConfBtnListener.onButton]), a
 * "Do not show this message again" checkbox ([okFirst]) that must be ticked before OK works ([tickRequired]; not for the copyright notice), then OK ([okRes] → [DialogConfListener.onResult] or [DialogConfBtnListener.onConfirm]; the caller closes)
 * with an optional second button ([settingRes] → [DialogConfBtnListener.onCancel], else close). Compose now (on [ComposeBottomDialog]); same
 * constructors and listeners, shows itself.
 */
class DialogConfirm : ComposeBottomDialog {
    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var appContext: Context?
    var confListener: DialogConfListener? = null
    var btnListener: DialogConfBtnListener? = null
    var showIcon: Boolean = false
    var messageRes: Int = 0
    var messageText: String? = null
    var subText: String? = null
    var titleRes: Int = 0
    var point1Res: Int = 0
    var point1Text: String? = null
    var point2Res: Int = 0
    var point3Res: Int = 0
    var point4Res: Int = 0
    var noteRes: Int = 0
    var checkRes: Int = 0
    var okFirst: Boolean = false
    /** OK stays off until the box is ticked (the copyright notice can be acknowledged once without it). */
    var tickRequired: Boolean = true
    var okRes: Int
    var settingRes: Int = 0

    private var checked by mutableStateOf(false)

    interface DialogConfBtnListener {
        fun onConfirm(confirmed: Boolean)

        fun onButton()

        fun onCancel()
    }

    interface DialogConfListener {
        fun onResult(confirmed: Boolean)
    }

    /** Copyright notice. */
    constructor(mainActivity: MainActivity?, dialogConfListener: DialogConfListener?) : super(mainActivity) {
        this.appContext = context
        this.confListener = dialogConfListener
        this.titleRes = AppR.string.right_title
        this.noteRes = AppR.string.important_copyright
        this.okFirst = true
        this.tickRequired = false
        this.okRes = AppR.string.ok
        this.point1Text = context.getString(AppR.string.guide_right_1) + " " + context.getString(AppR.string.guide_right_2) + " " +
            context.getString(AppR.string.guide_right_3)
        mainHandler?.post { build() }
    }

    /** Tip with a free text, with or without the confirm checkbox. */
    constructor(activity: Activity?, message: String?, tickFirst: Boolean, dialogConfListener: DialogConfListener?) : super(activity) {
        this.appContext = context
        this.confListener = dialogConfListener
        this.showIcon = true
        this.messageText = message
        this.okFirst = tickFirst
        this.okRes = AppR.string.ok
        mainHandler?.post { build() }
    }

    /** Tip with a title and one point, with the confirm checkbox. */
    constructor(activity: Activity?, titleRes: Int, pointRes: Int, dialogConfListener: DialogConfListener?) : super(activity) {
        this.appContext = context
        this.confListener = dialogConfListener
        this.showIcon = true
        this.titleRes = titleRes
        this.point1Res = pointRes
        this.okFirst = true
        this.okRes = AppR.string.ok
        mainHandler?.post { build() }
    }

    /** Tip with one message. */
    constructor(activity: Activity?, messageRes: Int, dialogConfListener: DialogConfListener?) : super(activity) {
        this.appContext = context
        this.confListener = dialogConfListener
        this.showIcon = true
        this.messageRes = messageRes
        this.okFirst = false
        this.okRes = AppR.string.ok
        mainHandler?.post { build() }
    }

    /** Dark-mode notice with "Check version". */
    constructor(activity: Activity?, tickFirst: Boolean, dialogConfBtnListener: DialogConfBtnListener?) : super(activity) {
        this.appContext = context
        this.btnListener = dialogConfBtnListener
        this.showIcon = true
        this.messageRes = AppR.string.dark_guide_1
        this.checkRes = AppR.string.check_ver
        this.okFirst = tickFirst
        this.okRes = AppR.string.ok
        mainHandler?.post { build() }
    }

    /** Two messages, or (no [str]) the storage notice with Settings. */
    constructor(activity: Activity?, message: String?, subMessage: String?, dialogConfBtnListener: DialogConfBtnListener?) : super(activity) {
        this.appContext = context
        this.btnListener = dialogConfBtnListener
        this.showIcon = true
        this.okRes = AppR.string.ok
        if (!message.isNullOrEmpty()) {
            this.messageText = message
            this.subText = subMessage
        } else {
            this.titleRes = AppR.string.storage
            this.point1Res = AppR.string.storage_guide_1
            this.point2Res = AppR.string.storage_guide_2
            this.point3Res = AppR.string.storage_guide_3
            this.point4Res = AppR.string.storage_guide_4
            this.settingRes = AppR.string.setting
        }
        mainHandler?.post { build() }
    }

    /** Builds and shows the sheet (old `build()`: built the views, then showed). */
    fun build() {
        if (appContext == null) return
        val message = if (messageRes != 0) context.getString(messageRes) else messageText
        val point1 = if (point1Res != 0) context.getString(point1Res) else point1Text
        setSheet {
            if (showIcon) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ch.opumlabs.opumbrowser.ui.components.Sym.Info, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(AppR.string.tip), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp))
                }
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = 72.dp, max = 460.dp).verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                if (!message.isNullOrEmpty()) Text(message, style = MaterialTheme.typography.bodyMedium)
                val sub = subText
                if (!sub.isNullOrEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 18.dp))
                if (titleRes != 0) Text(stringResource(titleRes), style = MaterialTheme.typography.titleMedium)
                for (point in listOf(point1, point2Res.takeIf { it != 0 }?.let { stringResource(it) }, point3Res.takeIf { it != 0 }?.let { stringResource(it) }, point4Res.takeIf { it != 0 }?.let { stringResource(it) })) {
                    if (!point.isNullOrEmpty()) {
                        Text(point, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
                    }
                }
                if (noteRes != 0) {
                    Text(
                        stringResource(noteRes), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    )
                }
                if (checkRes != 0) {
                    FilledTonalButton(onClick = { btnListener?.onButton() }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        Text(stringResource(checkRes))
                    }
                }
            }
            if (okFirst) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { checked = !checked }.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked, { checked = it })
                    Text(stringResource(AppR.string.message_confirm), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                if (settingRes != 0) {
                    TextButton(onClick = { val l = btnListener; if (l != null) l.onCancel() else dismiss() }) { Text(stringResource(settingRes)) }
                }
                if (okRes != 0) {
                    TextButton(onClick = { ok() }, enabled = !okFirst || !tickRequired || checked) { Text(stringResource(okRes)) }
                }
            }
        }
        show()
    }

    /** OK: the listener gets whether the box was ticked; it closes the sheet itself. */
    private fun ok() {
        val confirmed = okFirst && checked
        confListener?.let { listener ->
            listener.onResult(confirmed)
            return
        }
        btnListener?.onConfirm(confirmed)
    }

    override fun dismiss() {
        appContext = null
        confListener = null
        btnListener = null
        messageText = null
        subText = null
        point1Text = null
        super.dismiss()
    }
}
