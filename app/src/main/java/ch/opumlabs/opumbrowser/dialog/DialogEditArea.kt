package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.content.Context
import android.database.Cursor
import ch.opumlabs.opumbrowser.db.DbUtil.existsById
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.queryById
import ch.opumlabs.opumbrowser.db.DbUtil.updateById
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.updateById
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainAreaAdapter.AreaItem
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.UrlUtil.stripHostPrefix
import ch.opumlabs.opumbrowser.web.WebClean
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Block area editor ([pageUrl] page URL, [hostUrl] host, [savedText] the picked element selector, "!@!"-separated with the
 * attribute hints; [confirmFirst] = preview in the reader): the selector built from the checked parts, the parts as a list (each
 * level a group: the TAG row and its [attr] rows, a check to use / skip each, tap the text to edit it in
 * [DialogEditCmd]), Help (the area guide), Reset (back to the picked selector, after a confirm), Preview (the page in
 * [DialogWebView] with the rule applied) and Remove (saves the rule as a user filter, then [EditAreaListener]).
 * Parsing, the selector string and the save are the old code. Compose now (on [ComposeBottomDialog]); same constructor,
 * shows itself.
 */
class DialogEditArea(
    mainActivity: android.app.Activity?,
    pageUrl: String?,
    hostUrl: String?,
    savedText: String?,
    confirmFirst: Boolean,
    editAreaListener: EditAreaListener?,
) : ComposeBottomDialog(mainActivity) {
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    val mainHandler: android.os.Handler? = ui

    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var areaListener: EditAreaListener? = editAreaListener
    var guideDialog: DialogGuideArea? = null
    var previewDialog: DialogWebView? = null
    var confirmFirst: Boolean = confirmFirst
    var msgDialog: DialogSetMsg? = null
    var cmdDialog: DialogEditCmd? = null
    var pageUrl: String? = pageUrl
    var hostUrl: String? = hostUrl
    var hostText: String? = null
    var firstPart: String? = null
    var cssText: String? = null
    var cssJs: String? = null
    var areaSelText: String? = null
    var restParts: MutableList<String?>? = null
    var sectionList: ArrayList<ArrayList<AreaItem?>?>? = null
    var resultItems: ArrayList<AreaItem?>? = null
    var hintItems: ArrayList<AreaItem?>? = null
    /** Help hint dot (one-time `mNotiArea`). */
    var notiShown: Boolean = false
    var building: Boolean = false
    var savedText: String? = savedText

    private var selText by mutableStateOf<String?>(null)
    private var version by mutableIntStateOf(0)
    private var busy by mutableStateOf(false)
    /** Item index that carries the one-time "tap to edit" dot (`mNotiAre3`), -1 = none. */
    private var hintIndex by mutableIntStateOf(-1)

    /** Background work. */

    init {
        runInBackground(Runnable { restoreText() })
    }

    private fun hintOf(list: ArrayList<AreaItem?>?): Int {
        if (!ReadSettings.notiAre3.value || list == null) return -1
        for (o in list) { val it = o as AreaItem; if (it.level == 1) return it.cmdId }
        for (o in list) { val it = o as AreaItem; if (it.level == 0) return it.cmdId }
        return -1
    }

    private fun build() {
        if (appContext == null) return
        selText = areaSelText
        if (ReadSettings.notiArea.value) notiShown = true
        hintIndex = hintOf(hintItems)
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    IconButton(onClick = { help() }) {
                        Icon(painterResource(AppR.drawable.outline_help_black_24), null)
                    }
                    if (notiShown && version >= 0) {
                        Box(
                            Modifier.padding(start = 30.dp, top = 10.dp).size(8.dp)
                                .background(MaterialTheme.colorScheme.error, CircleShape),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { reset() }) {
                    Icon(painterResource(AppR.drawable.outline_replay_black_20), stringResource(AppR.string.reset))
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(
                    selText ?: "", style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(horizontal = 24.dp, vertical = 16.dp),
                )
                val versionNow = version
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        hintItems?.forEach { any ->
                            val item = any as AreaItem
                            if (item.level == 2) {
                                Spacer(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerLow))
                            } else {
                                AreaRow(item, versionNow)
                            }
                        }
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { preview() }, enabled = !busy) { Text(stringResource(AppR.string.preview)) }
                TextButton(onClick = { remove() }, enabled = !busy) { Text(stringResource(AppR.string.remove_title)) }
            }
        }
        show()
    }

    @androidx.compose.runtime.Composable
    private fun AreaRow(item: AreaItem, checkedIndex: Int) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable { edit(item) }
                    .padding(start = if (item.level == 0) 12.dp else 24.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hintIndex == item.cmdId) {
                    Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                    Spacer(Modifier.size(6.dp))
                }
                if (item.level == 0) {
                    Text(
                        "TAG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.size(12.dp))
                }
                Text(
                    item.sel ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Checkbox(checked = checkedIndex >= 0 && item.isChecked, onCheckedChange = { toggle(item) })
        }
    }

    private fun toggle(item: AreaItem) {
        if (building) return
        item.isChecked = !item.isChecked
        version++
        rebuild()
    }

    /** Tap a part's text: edit it . */
    private fun edit(item: AreaItem) {
        if (building) return
        if (ReadSettings.notiAre3.value && hintIndex == item.cmdId) {
            ReadSettings.edit(appContext) { set(ReadSettings.notiAre3, false) }
            hintIndex = -1
        }
        if (hostActivity == null || anyDialogOpen()) return
        cmdDialog?.dismiss()
        val dialogEditCmd = DialogEditCmd(hostActivity, item.cmdId.toLong(), item.sel, true, object : EditUrlListener {
            override fun onSaved(id: Long, path: String?, extra: String?) {
                (hintItems?.getOrNull(id.toInt()))?.let { it ->
                    it.sel = path
                    version++
                }
                rebuild()
            }
        })
        cmdDialog = dialogEditCmd
        dialogEditCmd.setOnDismissListener {
            cmdDialog?.dismiss()
            cmdDialog = null
            if (notiShown && !ReadSettings.notiArea.value) {
                notiShown = false
                version++
            }
        }
    }

    private fun help() {
        if (ReadSettings.notiArea.value) {
            ReadSettings.edit(appContext) { set(ReadSettings.notiArea, false) }
        }
        if (notiShown) {
            notiShown = false
            version++
        }
        if (hostActivity == null || anyDialogOpen()) return
        guideDialog?.dismiss()
        val dialogGuideArea = DialogGuideArea(hostActivity, 2, null)
        guideDialog = dialogGuideArea
        dialogGuideArea.setOnDismissListener { guideDialog?.dismiss(); guideDialog = null }
    }

    private fun reset() {
        if (building || hostActivity == null || anyDialogOpen()) return
        msgDialog?.dismiss()
        val dialogSetMsg = DialogSetMsg(hostActivity, AppR.string.reset_confirm, AppR.string.reset, object : DialogApplyListener {
            override fun onApply() {
                msgDialog?.dismiss()
                msgDialog = null
                val list = resultItems
                if (list.isNullOrEmpty()) return
                hintItems = filterItems(list)
                if (ReadSettings.notiAre3.value) hintIndex = hintOf(hintItems)
                version++
                rebuild()
            }
        })
        msgDialog = dialogSetMsg
        dialogSetMsg.setOnDismissListener { msgDialog?.dismiss(); msgDialog = null }
    }

    private fun remove() {
        if (building || busy) return
        if (areaSelText.isNullOrEmpty()) {
            showToast(appContext, AppR.string.backup_target)
            return
        }
        busy = true
        runInBackground(ApplyTask())
    }

    private fun preview() {
        if (building || hostActivity == null || anyDialogOpen()) return
        val url = pageUrl
        val areaText = hostText
        previewDialog?.dismiss()
        val dialogWebView = DialogWebView(hostActivity, url, url, false, 4, null)
        previewDialog = dialogWebView
        dialogWebView.setOnDismissListener { previewDialog?.dismiss(); previewDialog = null }
        if (confirmFirst) dialogWebView.confirmPending = true
        if (!areaText.isNullOrEmpty()) {
            dialogWebView.area.areaText = areaText
            dialogWebView.area.areaPreviewJs = buildCssJs(cssText, true)
        }
    }

    private fun restoreText() {
        val d = this@DialogEditArea
        if (d.appContext == null) {
            return
        }
        val saved = d.savedText
        d.savedText = null
        var parts: MutableList<String?>? = null
        if (!saved.isNullOrEmpty()) {
            val split: Array<String?> =
                saved.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            for (s in split) {
                if (!s.isNullOrEmpty()) {
                    if (parts == null) {
                        parts = ArrayList<String?>()
                    }
                    parts.add(s)
                }
            }
        }
        if (!parts.isNullOrEmpty()) {
            val count = parts.size
            d.hostText = UrlUtil.stripHostPrefix(d.hostUrl)
            d.firstPart = parts[0]
            if (count > 1) {
                d.restParts = parts.subList(1, count)
            }
            d.cssText = d.firstPart
            d.areaSelText = d.hostText + "##" + d.cssText
        }
        val firstPart = d.firstPart
        if (d.appContext != null && !firstPart.isNullOrEmpty()) {
            val secs: Array<String?> =
                firstPart.split(">".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            if (secs.isNotEmpty()) {
                run {
                    var secIndex = 0
                    while (secIndex < secs.size && d.appContext != null) {
                        val sec: ArrayList<AreaItem?>? = parseItems(secIndex, secs[secIndex])
                        if (sec.isNullOrEmpty()) {
                            break
                        }
                        if (d.sectionList == null) {
                            d.sectionList = ArrayList()
                        }
                        d.sectionList?.add(sec)
                        secIndex++
                    }
                }
            } else {
                val sec: ArrayList<AreaItem?>? = parseItems(0, d.firstPart)
                if (!sec.isNullOrEmpty()) {
                    d.sectionList = ArrayList()
                    d.sectionList?.add(sec)
                }
            }
        }
        val sections = d.sectionList
        if (d.appContext != null && !sections.isNullOrEmpty()) {
            val count = sections.size
            var result: ArrayList<AreaItem?>? = null
            var aborted = false
            for (secIndex in 0..<count) {
                if (d.appContext == null) {
                    aborted = true
                    break
                }
                val list = sections[secIndex]
                var tag: String? = null
                val restParts = d.restParts
                if (restParts != null && secIndex < restParts.size) {
                    tag = restParts[secIndex]
                    if (tag.isNullOrEmpty() || "null" == tag) {
                        tag = null
                    }
                }
                if (list.isNullOrEmpty()) {
                    break
                }
                addTagged(list, tag, secIndex)
                val first = list[0]
                first?.topPad = MainApp.dp8
                val last = list[list.size - 1]
                last?.botPad = MainApp.dp8
                if (count >= 2) {
                    if (secIndex == 0) {
                        last?.corner = 2
                    } else {
                        if (secIndex == count - 1) {
                            first?.corner = 1
                        } else if (list.size == 1) {
                            first?.corner = 3
                        } else {
                            first?.corner = 1
                            last?.corner = 2
                        }
                        val header = AreaItem()
                        header.level = 2
                        header.section = secIndex
                        list.add(0, header)
                    }
                }
                if (result == null) {
                    result = ArrayList<AreaItem?>()
                }
                result.addAll(list)
            }
            if (!aborted && !result.isNullOrEmpty()) {
                val size = result.size
                for (secIndex in 0..<size) {
                    (result[secIndex] as AreaItem).cmdId = secIndex
                }
                d.resultItems = result
                d.hintItems = filterItems(result)
            }
        }
        val handler = d.mainHandler ?: return
        handler.post { build() }
    }
        private fun addTagged(list: MutableList<AreaItem?>?, tag: String?, section: Int) {
            if (list == null || tag.isNullOrEmpty()) {
                return
            }
            var start = tag.indexOf('[')
            while (start != -1) {
                var end = tag.indexOf(']', start + 1)
                if (end == -1) {
                    return
                }
                end++
                val sel = tag.substring(start, end)
                if (sel.isNullOrEmpty()) {
                    return
                }
                val key: String? = ruleKey(sel)
                if (!key.isNullOrEmpty()) {
                    var exists = false
                    for (o in list) {
                        if (key == (o as AreaItem).key) {
                            exists = true
                            break
                        }
                    }
                    if (!exists) {
                        val item = AreaItem()
                        item.level = 1
                        item.section = section
                        item.key = key
                        item.sel = sel
                        list.add(item)
                    }
                }
                start = tag.indexOf('[', end)
            }
        }

    internal inner class ApplyTask : Runnable {
        private fun dismissStep(): Runnable {
            return Runnable {
                dismiss()
            }
        }
        private fun notifyApplyStep() {
            val editAreaListener = areaListener
            if (editAreaListener == null) {
                return
            }
            editAreaListener.onApply(this@DialogEditArea.hostText, cssText, cssJs)
            dismiss()
        }

        /**
         * Saves the user filter text for the picked selector as a new DbBookUser row; when that worked, (re)adds the user-filter
         * entry to the filter list. Then continues on the UI thread: DismissStep for a normal filter, or
         * NotifyApplyStep after preparing the CSS when the selector is a special case `WebClean.isValidSelector` detects.
         */
        override fun run() {
            val context = appContext ?: return
            val hostText = this@DialogEditArea.hostText
            val path = areaSelText
            var id: Long = 0
            if (!path.isNullOrEmpty()) {
                val db = DbBookUser.get(context).writableDatabase
                val state = existsById(db, "DbBookUser_table", 0L)
                var row: Long = 0
                if (state != 0) {
                    val values = android.content.ContentValues().also { cv -> cv.put("_rsv1", hostText); cv.put("_path", path) }
                    if (state == 1) {
                        updateById(db, "DbBookUser_table", values, 0L)
                    } else {
                        values.put("_time", System.currentTimeMillis())
                        values.put("_use", 1)
                        row = insert(db, "DbBookUser_table", values)
                    }
                }
                if (row != 0L) {
                    var cursor: Cursor? = null
                    try {
                        cursor = queryById(db, "DbBookUser_table", null, row)
                        if (cursor != null && cursor.moveToFirst()) {
                            id = cursor.getLong(cursor.getColumnIndex("_id"))
                        }
                    } catch (_: Exception) {
                        id = 0
                    }
                    cursor?.close()
                }
            }
            if (id > 0) {
                DbBookFilter.addPathItem(context, "sb_user_filter_path", "sb_user_filter_path")
            }
            if (!WebClean.isValidSelector(areaSelText)) {
                mainHandler?.post(dismissStep())
                return
            }
            cssJs = buildCssJs(cssText, false)
            mainHandler?.post { notifyApplyStep() }
        }
    }

    private fun loadSelectionTask(): Runnable {
        fun applySelection() {
            if (appContext == null) {
                return
            }
            selText = areaSelText
            building = false
        }
        return Runnable {
            if (appContext != null) {
                var sb: StringBuilder? = null
                cssText = null
                areaSelText = null
                val hintItems = this.hintItems
                if (!hintItems.isNullOrEmpty()) {
                    var lastSection = -1
                    for (rawAreaItem in hintItems) {
                        val areaItem = rawAreaItem as AreaItem
                        if (areaItem.level != 2 && areaItem.isChecked && !areaItem.sel.isNullOrEmpty()) {
                            val section = areaItem.section
                            if (lastSection == -1) {
                                lastSection = section
                            } else if (lastSection != section) {
                                sb?.append(">")
                                lastSection = section
                            }
                            if (sb == null) {
                                sb = StringBuilder()
                            }
                            sb.append(areaItem.sel)
                        }
                    }
                    if (sb != null) {
                        cssText = sb.toString()
                        areaSelText = hostText + "##" + cssText
                    }
                }
            }
            val handler = mainHandler
            if (handler == null) {
                return@Runnable
            }
            handler.post { applySelection() }
        }
    }

    interface EditAreaListener {
        fun onApply(host: String?, cmd: String?, script: String?)
    }

    fun anyDialogOpen(): Boolean = !(guideDialog == null && previewDialog == null && msgDialog == null && cmdDialog == null)

    /** Rebuild the selector from the checked parts (background), then show it. */
    fun rebuild() {
        if (appContext == null || building) return
        building = true
        runInBackground(loadSelectionTask())
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        guideDialog?.dismiss(); guideDialog = null
        previewDialog?.dismiss(); previewDialog = null
        msgDialog?.dismiss(); msgDialog = null
        cmdDialog?.dismiss(); cmdDialog = null
        hostActivity = null
        appContext = null
        areaListener = null
        restParts = null
        sectionList = null
        resultItems = null
        hintItems = null
        super.dismiss()
    }

    companion object {
        @JvmStatic
        fun filterItems(items: ArrayList<AreaItem?>?): ArrayList<AreaItem?>? {
            if (items.isNullOrEmpty()) {
                return null
            }
            val filtered: ArrayList<AreaItem?> = ArrayList<AreaItem?>()
            for (rawAreaItem in items) {
                val areaItem = rawAreaItem as AreaItem
                val copy = AreaItem()
                copy.level = areaItem.level
                copy.section = areaItem.section
                copy.corner = areaItem.corner
                copy.topPad = areaItem.topPad
                copy.botPad = areaItem.botPad
                copy.cmdId = areaItem.cmdId
                copy.key = areaItem.key
                copy.sel = areaItem.sel
                copy.isChecked = areaItem.isChecked
                filtered.add(copy)
            }
            return filtered
        }

        @JvmStatic
        fun buildCssJs(cssText: String?, withCss: Boolean): String? {
            if (cssText.isNullOrEmpty()) {
                return null
            }
            val sb = StringBuilder("(function(){")
            if (!withCss) {
                sb.append("myClr();")
            }
            sb.append("if(document.head){var ele=document.createElement('style');ele.innerText='").append(cssText).append("{display:none !important;}';document.head.appendChild(ele);}{var eles=document.querySelectorAll('").append(cssText)
            sb.append("');if(eles&&(eles.length!=0)){for(var i=0;i<eles.length;i++){var ele=eles[i];var par=ele.parentNode;if(par){par.removeChild(ele);}else{ele.style.display='none';}}}}})();")
            return sb.toString()
        }

        @JvmStatic
        fun ruleKey(sel: String?): String? {
            var equalsIndex = if (sel.isNullOrEmpty()) 0 else sel.indexOf('=')
            if (sel.isNullOrEmpty() || equalsIndex == -1) {
                return null
            }
            val bracketEnd = equalsIndex - 1
            if (sel.startsWith("^", bracketEnd) || sel.startsWith("$", bracketEnd) || sel.startsWith("*", bracketEnd)) {
                equalsIndex--
            }
            return sel.substring(1, equalsIndex)
        }

        @JvmStatic
        fun parseItems(section: Int, text: String?): ArrayList<AreaItem?>? {
            var areaItem: AreaItem?
            if (text.isNullOrEmpty()) {
                return null
            }
            val rootItems: ArrayList<AreaItem?> = ArrayList<AreaItem?>()
            var openIndex = text.indexOf('[')
            if (openIndex == -1) {
                val rootItem = AreaItem()
                rootItem.level = 0
                rootItem.section = section
                rootItem.key = "tag"
                rootItem.sel = text
                rootItem.isChecked = true
                rootItems.add(rootItem)
                return rootItems
            }
            if (openIndex > 0) {
                val secondRoot = AreaItem()
                secondRoot.level = 0
                secondRoot.section = section
                secondRoot.key = "tag"
                secondRoot.sel = text.substring(0, openIndex)
                secondRoot.isChecked = true
                rootItems.add(secondRoot)
            }
            while (openIndex != -1) {
                val closeIndex = text.indexOf(']', openIndex + 1)
                if (closeIndex == -1) {
                    break
                }
                val itemStart = closeIndex + 1
                val item = text.substring(openIndex, itemStart)
                if (item.isNullOrEmpty()) {
                    break
                }
                val key: String? = ruleKey(item)
                if (key.isNullOrEmpty()) {
                    areaItem = null
                } else {
                    areaItem = AreaItem()
                    areaItem.level = 1
                    areaItem.section = section
                    areaItem.key = key
                    areaItem.sel = item
                    areaItem.isChecked = true
                }
                if (areaItem != null) {
                    rootItems.add(areaItem)
                }
                openIndex = text.indexOf('[', itemStart)
            }
            return rootItems
        }
    }
}
