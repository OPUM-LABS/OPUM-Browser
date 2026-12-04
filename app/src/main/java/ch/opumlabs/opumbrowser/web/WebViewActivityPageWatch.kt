package ch.opumlabs.opumbrowser.web

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.URLUtil
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.ui.browser.SheetTitle
import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.SettingRow
import ch.opumlabs.opumbrowser.ui.components.SettingSegmentedRow
import ch.opumlabs.opumbrowser.ui.components.SettingSwitchRow
import ch.opumlabs.opumbrowser.watch.PageWatch
import ch.opumlabs.opumbrowser.watch.PageWatchText

/*
 * Watch this page (menu action 79, 2026-12-04): a sheet with how often, which part, scripts, cookies and Wi-Fi only.
 * "Pick a part" closes the sheet and starts the area picker in watch mode ([WebAreaState.watchPick]); its tick hands
 * the picked part's CSS selector back ([watchPartPicked]) and the sheet opens again with it.
 */

/** The sheet's choices, kept while the area picker is open. */
class PageWatchDraft(
    val url: String,
    val title: String?,
    val selector: String?,
    val interval: Int,
    val scripts: Boolean,
    val cookies: Boolean,
    val wifiOnly: Boolean,
    /** The page is watched already (the sheet offers "Stop watching"). */
    val id: Long,
    /** Track the first number of the part; [target]: tell only at or below it. */
    val number: Boolean = false,
    val target: Double? = null,
)

/** Menu action 79: the watch sheet for the open page (with its current choices when it is watched already). */
fun WebViewActivity.openPageWatch() {
    val page = currentPage ?: return
    val url = page.url
    val context = appContext ?: return
    if (onStartPage || url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) {
        showToast(context, AppR.string.not_supported_page)
        return
    }
    val title = page.title
    Background.run(context) {
        val item = PageWatch.find(context, url)
        val draft = if (item != null) {
            PageWatchDraft(url, item.title, item.selector, item.interval, item.scripts, item.cookies, item.wifiOnly, item.id, item.number, item.target)
        } else {
            PageWatchDraft(url, title, null, PageWatchText.DEFAULT_INTERVAL, scripts = false, cookies = false, wifiOnly = false, id = -1L)
        }
        mainHandler?.post { if (!isClosing) PageWatchSheet(this, draft) }
    }
}

/** Opens the watched-pages list screen. */
fun WebViewActivity.openPageWatchList() {
    val context = appContext ?: return
    startActivity(Intent(context, ch.opumlabs.opumbrowser.ui.lists.PageWatchActivity::class.java))
}

/** Starts the area picker for the part to watch; the sheet's other choices wait in [draft]. */
internal fun WebViewActivity.pickWatchPart(draft: PageWatchDraft) {
    val context = appContext ?: return
    closeAllSnackbars()
    areaState.watchPick = draft
    addAreaToolbar(false)
    showToast(context, AppR.string.page_watch_pick_hint)
}

/** The area picker's tick in watch mode: reads the picked part's selector, closes the picker, opens the sheet again. */
internal fun WebViewActivity.watchPartPicked() {
    val draft = areaState.watchPick ?: return
    val page = currentPage ?: return
    page.evaluateJavascript("(function(){return window.sbcmd||null;})();") { value ->
        val selector = value?.takeIf { it != "null" && it.length > 2 }?.let {
            try { org.json.JSONArray("[$it]").getString(0) } catch (_: Exception) { null }
        }
        webCoord?.post {
            if (selector == null) {
                appContext?.let { showToast(it, AppR.string.backup_target) }
                return@post
            }
            areaState.watchPick = null
            hidePageOverlays(true)
            evalJs(currentPage, "window.sbcmd=null;window.sbattr=null;", true)
            if (!isClosing) PageWatchSheet(this, draft.copyWith(selector = selector))
        }
    }
}

/** The area picker was closed in watch mode without a pick: the sheet comes back as it was. */
internal fun WebViewActivity.watchPickClosed() {
    val draft = areaState.watchPick ?: return
    areaState.watchPick = null
    webCoord?.post { if (!isClosing) PageWatchSheet(this, draft) }
}

private fun PageWatchDraft.copyWith(selector: String?) =
    PageWatchDraft(url, title, selector, interval, scripts, cookies, wifiOnly, id, number, target)

/** Asked when the first page is watched, from Android 13 on: without it the changes show only in the list. */
private fun WebViewActivity.askNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), PageWatch.NOTIFY_REQUEST)
}

/** The answer to [askNotifications]. */
internal fun WebViewActivity.pageWatchNotifyAnswer(grantResults: IntArray) {
    if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
        appContext?.let { showToast(it, AppR.string.page_watch_no_notify) }
    }
}

/** The watch sheet for one page. */
private class PageWatchSheet(private val wa: WebViewActivity, draft: PageWatchDraft) : ComposeBottomDialog(wa) {
    init {
        setSheet {
            PageWatchForm(
                draft,
                onPick = { dismiss(); wa.pickWatchPart(it) },
                onStop = { dismiss() },
                // asked once, for a new watch: an edit does not ask again
                onSave = { dismiss(); if (draft.id < 0) wa.askNotifications() },
            )
        }
        show()
    }
}

/**
 * The watch choices (the browser's sheet and the list's edit sheet): title, how often, which part ([onPick] null: the
 * part can only go back to the whole page), scripts, cookies, Wi-Fi only, and the buttons. Saving and stopping are done
 * here; [onSave] / [onStop] close the sheet.
 */
@androidx.compose.runtime.Composable
fun PageWatchForm(draft: PageWatchDraft, onPick: ((PageWatchDraft) -> Unit)?, onStop: () -> Unit, onSave: () -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var interval by remember { mutableIntStateOf(draft.interval) }
    var selector by remember { mutableStateOf(draft.selector) }
    var scripts by remember { mutableStateOf(draft.scripts) }
    var cookies by remember { mutableStateOf(draft.cookies) }
    var wifiOnly by remember { mutableStateOf(draft.wifiOnly) }
    var number by remember { mutableStateOf(draft.number) }
    var targetText by remember { mutableStateOf(draft.target?.let { PageWatchText.formatNumber(it) }.orEmpty()) }
    fun target(): Double? = PageWatchText.number(targetText)
    fun current() = PageWatchDraft(draft.url, draft.title, selector, interval, scripts, cookies, wifiOnly, draft.id, number, target())

    SheetTitle(stringResource(AppR.string.page_watch), draft.title?.takeIf { it.isNotBlank() } ?: PageWatchText.site(draft.url))
    val intervals = PageWatchText.INTERVALS
    SettingSegmentedRow(
        title = stringResource(AppR.string.page_watch_how_often),
        options = listOf(
            stringResource(AppR.string.page_watch_hourly), stringResource(AppR.string.page_watch_6h),
            stringResource(AppR.string.page_watch_daily),
        ),
        selectedIndex = intervals.indexOf(interval).coerceAtLeast(0),
        onSelect = { interval = intervals[it] },
    )
    SettingRow(
        title = stringResource(AppR.string.page_watch_part),
        summary = stringResource(if (selector == null) AppR.string.page_watch_whole else AppR.string.page_watch_picked),
        onClick = onPick?.let { pick -> { pick(current()) } },
        trailing = {
            if (selector != null) {
                TextButton(onClick = { selector = null }) { Text(stringResource(AppR.string.page_watch_whole)) }
            } else if (onPick != null) {
                TextButton(onClick = { onPick(current()) }) { Text(stringResource(AppR.string.page_watch_pick)) }
            }
        },
    )
    SettingSwitchRow(
        title = stringResource(AppR.string.page_watch_scripts),
        summary = stringResource(AppR.string.page_watch_scripts_note),
        checked = scripts,
        onCheckedChange = { scripts = it },
    )
    // a hidden page always has the workspace's cookies
    SettingSwitchRow(
        title = stringResource(AppR.string.page_watch_cookies),
        summary = stringResource(AppR.string.page_watch_cookies_note),
        checked = cookies || scripts,
        enabled = !scripts,
        onCheckedChange = { cookies = it },
    )
    SettingSwitchRow(
        title = stringResource(AppR.string.page_watch_number),
        summary = stringResource(AppR.string.page_watch_number_note),
        checked = number,
        onCheckedChange = { number = it },
    )
    if (number) {
        androidx.compose.material3.OutlinedTextField(
            value = targetText,
            onValueChange = { targetText = it.take(20) },
            label = { Text(stringResource(AppR.string.page_watch_target)) },
            supportingText = { Text(stringResource(AppR.string.page_watch_target_note)) },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    SettingSwitchRow(
        title = stringResource(AppR.string.page_watch_wifi),
        checked = wifiOnly,
        onCheckedChange = { wifiOnly = it },
    )
    Spacer(Modifier.padding(top = 4.dp))
    DialogButtonRow {
        if (draft.id >= 0) {
            DialogButton(stringResource(AppR.string.page_watch_stop), filled = false, onClick = {
                Background.run(app) { PageWatch.remove(app, draft.id) }
                showToast(app, AppR.string.page_watch_stopped)
                onStop()
            })
        }
        DialogButton(stringResource(if (draft.id >= 0) AppR.string.save else AppR.string.page_watch_save), onClick = {
            val d = current()
            Background.run(app) { PageWatch.save(app, d.url, d.title, d.selector, d.interval, d.scripts, d.cookies, d.wifiOnly, d.number, d.target) }
            if (draft.id < 0) showToast(app, AppR.string.page_watch_started)
            onSave()
        })
    }
}
