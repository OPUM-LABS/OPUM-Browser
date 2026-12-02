package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.data.book.DataBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetButtons
import ch.opumlabs.opumbrowser.ui.browser.SheetChoiceRow
import ch.opumlabs.opumbrowser.ui.browser.SheetNote

/**
 * History keeping time (history list > settings): "History time" with a pick menu ([timeValues] days: do not keep, 1 day,
 * 1 week, 1 month, 6 months, 1 year, forever) and its explanation; Apply stores it (`mHistoryTime`) and, unless it is
 * "forever", removes the history that is now too old in the background (the button turns into Cancel /
 * Canceling meanwhile), then calls [SetHistoryListener.onChanged]. Compose now (on [ComposeBottomDialog]); same constructor,
 * shows itself.
 */
class DialogSetHistory(mainActivity: MainActivity?, setHistoryListener: SetHistoryListener?) : ComposeBottomDialog(mainActivity) {
    val mainHandler: Handler? = Handler(Looper.getMainLooper())
    var appContext: Context? = context
    var historyListener: SetHistoryListener? = setHistoryListener
    private var deleteJob: Job? = null
    var mainBusy: Boolean = false
    var historyTime: Int = BrowserSettings.historyTime.value

    private var timeIndex by mutableIntStateOf(timeValues.indexOf(BrowserSettings.historyTime.value).coerceAtLeast(0))
    /** 0 = Apply, 1 = Cancel (running), 2 = Canceling. */
    private var stage by mutableIntStateOf(0)
    private var busy by mutableStateOf(false)

    init {
        setSheet {
            SheetChoiceRow(stringResource(AppR.string.history_time), timeLabels.toList(), timeIndex, { pick(it) }, enabled = stage == 0)
            SheetNote(stringResource(timeInfos[timeIndex]))
            if (busy) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            SheetButtons(
                { onButton() },
                mainLabel = when (stage) { 1 -> AppR.string.cancel; 2 -> AppR.string.canceling; else -> AppR.string.apply },
                mainEnabled = stage != 2,
            )
        }
        show()
    }

    override fun canCancelFromScrim(): Boolean = stage == 0

    /** Time picked. */
    private fun pick(index: Int) {
        val newTimeIndex = index % 7
        if (timeIndex != newTimeIndex) {
            timeIndex = newTimeIndex
            historyTime = timeValues[newTimeIndex]
        }
    }

    /** Apply / Cancel. */
    private fun onButton() {
        if (stage == 1) {
            cancelDelete()
            return
        }
        if (mainBusy) return
        mainBusy = true
        mainHandler?.post {
            historyListener?.let { listener ->
                val historyTimeNow = historyTime
                if (BrowserSettings.historyTime.value == historyTimeNow) {
                    listener.onChanged(false)
                } else {
                    BrowserSettings.edit(appContext) { set(BrowserSettings.historyTime, historyTimeNow) }
                    if (BrowserSettings.historyTime.value == -1) {
                        listener.onChanged(false)
                    } else {
                        setCanceledOnTouchOutside(false)
                        stage = 1
                        startDelete()
                    }
                }
            }
            mainBusy = false
        }
    }

    interface SetHistoryListener {
        fun onChanged(changed: Boolean)
    }

    /** Removes the history that is now too old (all of it for "do not keep"); the listener hears it even after Cancel. */
    private fun startDelete() {
        val context = appContext
        deleteJob?.cancel()
        busy = true
        deleteJob = taskScope.launch {
            try {
                offMain(context, "DialogSetHistory.delete") {
                    if (BrowserSettings.historyTime.value == 0) DbBookHistory.clearAll(context) else DbBookHistory.clearOld(context)
                    DataBookHistory.instance(context).clear()
                }
            } finally {
                busy = false
                historyListener?.onChanged(true)
            }
        }
    }

    /** Cancel while removing (or close). */
    fun cancelDelete() {
        if (!deleteJob.running) {
            dismiss()
            return
        }
        busy = true
        stage = 2
        deleteJob?.cancel()
    }

    override fun cancel() {
        cancelDelete()
    }

    override fun dismiss() {
        deleteJob?.cancel()
        appContext = null
        historyListener = null
        super.dismiss()
    }

    companion object {
        val timeValues: IntArray = intArrayOf(0, 1, 7, 30, 183, 365, -1)
        val timeLabels: IntArray = intArrayOf(
            AppR.string.history_zero,
            AppR.string.history_1day,
            AppR.string.history_1week,
            AppR.string.history_1mon,
            AppR.string.history_6mon,
            AppR.string.history_1year,
            AppR.string.history_none
        )
        val timeInfos: IntArray

        init {
            timeInfos = intArrayOf(AppR.string.history_info_zero, AppR.string.history_info_limit, AppR.string.history_info_limit, AppR.string.history_info_limit, AppR.string.history_info_limit, AppR.string.history_info_limit, AppR.string.history_info_none)
        }
    }
}
