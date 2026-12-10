package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.view.View
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.updateById
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.updateById
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.TextFormat.datePattern
import ch.opumlabs.opumbrowser.main.TextFormat.trimTrailingSlash
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.StreamUtil.uriDisplayName
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.main.StreamUtil.uriFileName
import ch.opumlabs.opumbrowser.main.TextFormat.formatDate

import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Bookmark list actions on one or more items ([list]) in folder [targetFolderParam]: [moveTypeParam] = 2 delete (header with icon and name or
 * "n items", Delete), 3 move (starts at once), 4 rename a folder (name field, Rename). While working: Total n / m with
 * a progress bar and Cancel / Canceling. The work ([BookMove]: collects the items and folder contents, deletes /
 * moves / renames in `DbBookWeb`) and [BookMoveListener] are the old code. Compose now (on [ComposeBottomDialog]);
 * same constructor, shows itself.
 */
class DialogWebBookMove(
    activity: Activity?,
    list: MutableList<ChildItem?>?,
    targetFolderParam: String?,
    moveTypeParam: Int,
    bookMoveListener: BookMoveListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var moveListener: BookMoveListener? = bookMoveListener
    var targetFolder: String? = targetFolderParam
    var moveItems: MutableList<ChildItem?>? = list
    var moveType: Int = moveTypeParam
    private var moveJob: Job? = null
    internal val ui = android.os.Handler(android.os.Looper.getMainLooper())
    var listLoader: MainListLoader? = null
    var moving: Boolean = false
    var datePattern: String? = null

    private var headIcon by mutableIntStateOf(0)
    private var headBitmap by mutableStateOf<Bitmap?>(null)
    private var headName by mutableStateOf("")
    private var field by mutableStateOf(TextFieldValue(""))
    private var running by mutableStateOf(false)
    internal var countText by mutableStateOf("")
    internal var progress by mutableFloatStateOf(0f)
    internal var progressMax by mutableIntStateOf(1)
    private var mainRes by mutableIntStateOf(AppR.string.delete)
    private var mainEnabled by mutableStateOf(true)

    interface BookMoveListener {
        fun onCancelled()

        fun onMoved(ids: ArrayList<Long>?, folder: String?)
    }

    /**
     * The work of one start ([mode] 2 = delete, 3 = move to another folder, 4 = rename a folder; [from] / [to] the old and
     * new folder prefixes): collects the items and everything nested under selected folders, then deletes or updates
     * their rows one by one, reporting progress. [ids] are the rows that were moved.
     */
    private class BookMove(
        private val d: DialogWebBookMove,
        private val items: List<ChildItem?>,
        private val from: String?,
        private val to: String?,
        private val mode: Int,
    ) {
        var size: Int = 0
        var done: Int = 0
        var ids: ArrayList<Long>? = null

        fun run(scope: CoroutineScope) {
            val list = items
            if (d.appContext == null || list.isEmpty()) {
                return
            }
            val ids: ArrayList<Long> = ArrayList()
            for (entry in list) {
                ids.add((entry as ChildItem).id)
            }
            if (ids.isEmpty()) {
                return
            }
            if (d.datePattern == null) {
                d.datePattern = datePattern("yyyy.MM.dd")
            }
            val all: ArrayList<ChildItem?> = ArrayList<ChildItem?>()
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookWeb.get(d.appContext).writableDatabase, "DbBookWeb_table", null, "_secret=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()), null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val idCol = cursor.getColumnIndex("_id")
                    val dirFlagCol = cursor.getColumnIndex("_isdir")
                    val dirCol = cursor.getColumnIndex("_dir")
                    val pathCol = cursor.getColumnIndex("_path")
                    val titleCol = cursor.getColumnIndex("_title")
                    val timeCol = cursor.getColumnIndex("_time")
                    do {
                        val item = ChildItem()
                        item.dir = cursor.getString(dirCol)
                        if (!item.dir.isNullOrEmpty()) {
                            item.isDir = cursor.getInt(dirFlagCol) == 1
                            item.name = cursor.getString(titleCol)
                            var keep = true
                            if (item.isDir) {
                                item.path = if ("/" == item.dir) "/" + item.name else item.dir + "/" + item.name
                            } else {
                                item.path = cursor.getString(pathCol)
                                keep = !item.path.isNullOrEmpty()
                            }
                            if (keep) {
                                item.id = cursor.getLong(idCol)
                                item.time = cursor.getLong(timeCol)
                                item.dateText = TextFormat.formatDate(item.time, d.datePattern, "yyyy.MM.dd")
                                all.add(item)
                            }
                        }
                    } while (scope.isActive && cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogWebBookMove.BookMove", e)
            }
            cursor?.close()
            if (!scope.isActive || all.isEmpty()) {
                return
            }
            // Selected entries plus everything nested under a selected folder.
            val targets: ArrayList<ChildItem?> = ArrayList<ChildItem?>()
            val size = all.size
            for (n in 0..<size) {
                val item = all[n]
                if (!scope.isActive) {
                    return
                }
                if (item == null || !ids.contains(item.id)) {
                    continue
                }
                targets.add(item)
                if (item.isDir) {
                    val prefix = item.path + "/"
                    for (m in 0..<size) {
                        val sub = all[m] as ChildItem
                        if ((sub.dir + "/").startsWith(prefix) && !targets.contains(sub)) {
                            targets.add(sub)
                        }
                    }
                }
            }
            if (targets.isEmpty()) {
                return
            }
            this.size = targets.size
            this.ids = ArrayList()
            if (mode == 2) {
                for (entry in targets) {
                    if (!scope.isActive) {
                        return
                    }
                    entry?.let { item ->
                        DbBookWeb.deleteById(d.appContext, item.id)
                        step()
                    }
                }
                return
            }
            val from = this.from ?: return
            val cut = from.length
            for (entry in targets) {
                if (!scope.isActive) {
                    return
                }
                val item = entry
                if (item == null) {
                    continue
                }
                val cv = ContentValues()
                if (mode != 3 && item.isDir) {
                    val path = slash(item.path)
                    item.path = path
                    if (!path.startsWith(from)) {
                        step()
                        continue
                    }
                    item.path = trimTrailingSlash(to + path.substring(cut))
                    item.name = StreamUtil.uriFileName(d.appContext, item.path)
                    item.dir = StreamUtil.uriDisplayName(d.appContext, item.path)
                    cv.put("_dir", item.dir)
                    cv.put("_title", item.name)
                } else {
                    val dir = slash(item.dir)
                    item.dir = dir
                    if (!dir.startsWith(from)) {
                        step()
                        continue
                    }
                    item.dir = trimTrailingSlash(to + dir.substring(cut))
                    if (mode == 3 && item.dir.isNullOrEmpty()) {
                        item.dir = "/"
                    }
                    if (mode == 3) {
                        if (item.isDir && DbBookWeb.hasFolder(d.appContext, item.dir, item.name)) {
                            // Target already has a folder of that name: drop this one.
                            DbBookWeb.deleteById(d.appContext, item.id)
                            step()
                            continue
                        }
                        val now = System.currentTimeMillis()
                        cv.put("_dir", item.dir)
                        cv.put("_time", now)
                        cv.put("_rsv4", now)
                    } else {
                        cv.put("_dir", item.dir)
                    }
                }
                DbBookWeb.updateById(d.appContext, item.id, cv)
                this.ids?.add(item.id)
                step()
            }
        }

        fun step() {
            done++
            val doneNow = done.coerceAtMost(size)
            val total = size
            d.ui.post { d.showProgress(doneNow, total) }
        }

        companion object {
            private fun slash(path: String?): String {
                return if (path.isNullOrEmpty() || "/" == path) "/" else path + "/"
            }
        }
    }

    init {
        val first = list?.firstOrNull()
        val name = first?.name
        when (moveType) {
            2 -> {
                val count = list?.size ?: 0
                headName = if (count == 1) name ?: "" else context.resources.getQuantityString(AppR.plurals.item_count, count, count)
                setupHead(list)
                mainRes = AppR.string.delete
            }
            4 -> {
                headName = name ?: ""
                setupHead(list)
                mainRes = AppR.string.rename
                field = TextFieldValue(name ?: "", TextRange(0, (name ?: "").length))
            }
        }
        setSheet {
            val focus = androidx.compose.runtime.remember { FocusRequester() }
            if (moveType == 2 || moveType == 4) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bmp = headBitmap
                    val mod = Modifier.size(40.dp).clip(CircleShape)
                    if (bmp != null) {
                        Image(bmp.asImageBitmap(), contentDescription = null, modifier = mod)
                    } else if (headIcon != 0) {
                        Box(mod.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                            Icon(painterResource(headIcon), contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                    Text(
                        headName, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
            if (running) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
                    Text(stringResource(AppR.string.total), modifier = Modifier.weight(1f))
                    Text(countText)
                }
                LinearProgressIndicator(
                    progress = { (progress / progressMax.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                )
            } else if (moveType == 4) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { go() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).focusRequester(focus),
                )
                androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            }
            DialogButtonRow {
                DialogButton(
                    stringResource(mainRes), { if (running) cancelMove() else go() }, enabled = mainEnabled,
                    filled = !isStopLabel(mainRes), danger = mainRes == AppR.string.delete,
                )
            }
        }
        show()
        if (moveType == 3 && first != null) moveItemsTo(list, targetFolder, 3, name)
    }

    private fun go() {
        if (moving || running) return
        moving = true
        val list = moveItems
        if (list != null) moveItemsTo(list, targetFolder, moveType, (list[0] as ChildItem).name)
        moving = false
    }

    /** Cancel: stops the running work ("Canceling"), or closes. */
    fun cancelMove() {
        if (!moveJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        moveJob?.cancel()
    }

    internal fun showProgress(done: Int, size: Int) {
        if (!moveJob.running) return
        countText = TextFormat.countLabel(done, size)
        progressMax = size
        progress = done.toFloat()
    }

    /** Starts the work for mode [moveType] (rename: checks the new name first). */
    fun moveItemsTo(list: MutableList<ChildItem?>?, targetDir: String?, moveType: Int, targetName: String?) {
        if (list.isNullOrEmpty()) return
        val from: String?
        val to: String?
        if (moveType == 3) {
            val dir = (list[0] as ChildItem).dir
            from = if (dir.isNullOrEmpty() || dir == "/") "/" else "$dir/"
            to = if (targetDir.isNullOrEmpty() || targetDir == "/") "/" else "$targetDir/"
        } else if (moveType == 4) {
            val name = field.text.trim { it <= ' ' }
            if (name.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_name)
                return
            }
            if (name == targetName) {
                showToast(appContext, AppR.string.same_name)
                return
            }
            val clean = name.replace("/", "")
            if (clean.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_name)
                return
            }
            val path = (list[0] as ChildItem).path
            val dir = (list[0] as ChildItem).dir
            from = if (path.isNullOrEmpty() || path == "/") "/" else "$path/"
            to = if (dir.isNullOrEmpty() || dir == "/") "/$clean/" else "$dir/$clean/"
        } else {
            from = null
            to = targetDir
        }
        moveListener?.onCancelled()
        setCanceledOnTouchOutside(false)
        running = true
        mainRes = AppR.string.cancel
        mainEnabled = true
        val work = BookMove(this, ArrayList(list), from, to, moveType)
        moveJob?.cancel()
        moveJob = taskScope.launch {
            try {
                offMain(appContext, "DialogWebBookMove.move") { work.run(this) }
            } finally {
                // the listener hears what was moved, also after Cancel
                moveListener?.onMoved(work.ids, targetFolder)
            }
        }
    }

    /** Header icon: one bookmark's favicon (list loader) or type icon; several items: a globe. */
    fun setupHead(list: MutableList<ChildItem?>?) {
        if (list.isNullOrEmpty()) return
        if (list.size != 1) {
            headIcon = AppR.drawable.outline_public_black_24
            return
        }
        val item = list[0] ?: return
        headIcon = item.iconRes
        if (item.itemType != 11) return
        val copy = ChildItem()
        copy.listType = ListKind.BOOKMARKS
        copy.itemType = item.itemType
        copy.path = item.filePath
        copy.filePath = item.filePath
        copy.id = item.id
        copy.position = item.position
        copy.iconColor = item.iconColor
        copy.iconRes = item.iconRes
        copy.name = item.name
        if (copy.path.isNullOrEmpty()) return
        val cached = MainListLoader.cachedIconFor(copy)
        if (ImageUtil.isBitmapOk(cached)) {
            headBitmap = cached
            return
        }
        val ctx = appContext ?: return
        val target = View(ctx)
        target.setTag(copy.position)
        val loader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {}
            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (ImageUtil.isBitmapOk(bitmap)) headBitmap = bitmap
            }
        })
        listLoader = loader
        loader.enqueue(copy, target)
    }

    override fun cancel() {
        cancelMove()
    }

    override fun canCancelFromScrim(): Boolean = !moveJob.running

    override fun dismiss() {
        moveJob?.cancel()
        listLoader?.release()
        listLoader = null
        moveListener = null
        super.dismiss()
    }

    companion object {
    }
}
