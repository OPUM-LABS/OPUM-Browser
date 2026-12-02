package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.ContentValues
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import android.content.Context
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.net.Uri
import android.view.View
import android.widget.ImageView.ScaleType
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import ch.opumlabs.opumbrowser.quick.QuickIcons
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.dialog.DialogQuickColor.QuickColorListener
import ch.opumlabs.opumbrowser.dialog.DialogQuickIcon.QuickLoadListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.AppIntents.requestCamera
import ch.opumlabs.opumbrowser.main.AppIntents.requestStoragePermission
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebViewActivity
import java.io.ByteArrayOutputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Add / edit a quick-access item ([editModeParam] = a folder of items [quickSubItems], [largeIconParam] = edit an existing one; URL [itemUrlParam], name
 * [itemLabelParam], page icon [bitmap], color [color]): round icon (stored / site icon, folder collage, color + letter; tap for Web
 * title (default title for folders) / Image / Camera / Color), Name field, URL field (not for folders), Apply with a
 * progress bar and Cancel. Checks and the save ([storeQuick], `DbBookQuick`) are the old code; [QuickEditListener]
 * hears the result. The icon is still drawn by an off-screen [MyRoundImage] ([iconImage]) and shown from its bitmap, so the
 * saved icon looks as before. Picked images come back through `WebViewActivity` ([cameraUri], [picturePath], [loadIcon]). Compose now (on
 * [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogQuickEdit(
    webViewActivity: WebViewActivity?,
    editModeParam: Boolean,
    itemUrlParam: String?,
    itemLabelParam: String?,
    bitmap: Bitmap?,
    color: Int,
    largeIconParam: Boolean,
    quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>?,
    quickEditListener: QuickEditListener?,
    /** The shortcut shows the letter the user chose (1-byte `_icon`), not the site's icon. */
    letterOnlyParam: Boolean = false,
) : ComposeBottomDialog(webViewActivity) {
    /** The letter is the user's choice (from the start, or picked as a colour here): saved as the 1-byte `_icon` marker. */
    var letterChosen: Boolean = letterOnlyParam
    /** The user picked or reloaded the icon here: a late site icon no longer replaces it. */
    private var iconTouched = false
    /** The refresh button is asking the site for its icon. */
    private var fetching by mutableStateOf(false)
    var iconDialog: DialogQuickIcon? = null
    var colorDialog: DialogQuickColor? = null
    var hostActivity: WebViewActivity? = webViewActivity
    var appContext: Context? = context
    var editListener: QuickEditListener? = quickEditListener
    /** Editing an existing item. */
    var largeIcon: Boolean = largeIconParam
    /** A folder. */
    var editMode: Boolean = editModeParam
    var itemUrl: String? = itemUrlParam
    var itemLabel: String? = itemLabelParam
    var startIcon: Bitmap? = bitmap
    /** Icon is an image ([iconBitmap]). */
    var iconLoading: Boolean = false
    var iconBitmap: Bitmap? = null
    /** The icon was changed by the user. */
    var iconChanged: Boolean = false
    var startColor: Int = color
    /** Icon color (0 = image). */
    var iconColor: Int = color
    var quickItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>? = quickSubItems
    /** Folder showed its collage at the start / shows it now. */
    var startCustomIcon: Boolean = false
    var customIcon: Boolean = false
    /** Off-screen icon view: draws the icon; [preview] and the saved icon come from it. */
    var iconImage: MyRoundImage? = null
    private var saveJob: Job? = null
    var applied: Boolean = false
    var listLoader: MainListLoader? = null
    var cameraUri: Uri? = null
    var picturePath: String? = null

    private var preview by mutableStateOf<Bitmap?>(null)
    private var name by mutableStateOf(TextFieldValue(itemLabelParam ?: "", TextRange(0, (itemLabelParam ?: "").length)))
    private var url by mutableStateOf(TextFieldValue(itemUrlParam ?: ""))
    private var menu by mutableStateOf(false)
    internal var busy by mutableStateOf(false)
    internal var mainRes by mutableIntStateOf(AppR.string.apply)
    private var mainEnabled by mutableStateOf(true)

    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    /** Background work. */

    interface QuickEditListener {
        fun onSaved(path: String?, color: Int, order: Int, title: String?)
        fun onSavedCustom(oldPath: String?, path: String?, title: String?, color: Int, quickSubItems: ArrayList<ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem?>?)
    }

    init {
        val size = MainApp.dp40
        val image = MyRoundImage(context)
        image.setScaleType(ScaleType.CENTER_CROP)
        image.setCircleRadius(size / 2.0f)
        image.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        image.layout(0, 0, size, size)
        iconImage = image
        val icon = startIcon
        startIcon = null
        val list = quickItems
        if (list.isNullOrEmpty()) {
            loadIcon(itemUrl, itemLabel, icon, startColor, if (largeIcon) 32 else 18)
            runInBackground(Runnable { quickItems = DbBookQuick.subItems(appContext, itemUrl) })
        } else {
            startCustomIcon = true
            customIcon = true
            drawCollage()
        }
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy) { openMenu() }) {
                        val bmp = preview
                        if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(48.dp))
                    }
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(if (editMode) AppR.string.default_title else AppR.string.web_title)) },
                            onClick = { menu = false; pick(0) },
                        )
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.image)) }, onClick = { menu = false; pick(1) })
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.camera)) }, onClick = { menu = false; pick(2) })
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.color_title)) }, onClick = { menu = false; pick(3) })
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (!editMode && !iconLoading) applyColorIcon(it.text.ifEmpty { null })
                    },
                    placeholder = { Text(stringResource(AppR.string.name)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(imeAction = if (editMode) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { apply() }),
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                )
                if (!editMode) {
                    // reloads the icon from the website (2026-11-20)
                    Box(Modifier.padding(start = 4.dp).size(48.dp), contentAlignment = Alignment.Center) {
                        if (fetching) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        else IconButton(onClick = { refreshIcon() }, enabled = !busy) {
                            Icon(painterResource(AppR.drawable.outline_refresh_black_24), contentDescription = stringResource(AppR.string.refresh))
                        }
                    }
                }
            }
            if (!editMode) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(AppR.string.url)) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { apply() }),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (saveJob.running) cancelSave() else apply() }, enabled = mainEnabled) { Text(stringResource(mainRes)) }
            }
        }
        show()
    }

    /** The name as typed. */
    fun nameText(): String = name.text.trim { it <= ' ' }

    private fun refresh() {
        preview = ScreenUtil.viewSnapshot(iconImage, 1.0f)
    }

    /** Refreshes now and a little later (the collage and letters may draw late). */
    private fun refreshSoon() {
        refresh()
        ui.postDelayed({ if (iconImage != null) refresh() }, 300)
        ui.postDelayed({ if (iconImage != null) refresh() }, 1000)
    }

    private fun drawCollage() {
        iconImage?.setFolder(1, quickItems, SyncSettings.secretMode.value, if (AppState.darkUi) 0xFF505050.toInt() else MainConst.ICON_LIGHT)
        refreshSoon()
    }

    /** Shows image [bitmap] as the icon. */
    fun setIcon(bitmap: Bitmap?) {
        val image = iconImage ?: return
        iconLoading = true
        iconBitmap = bitmap
        iconColor = 0
        image.setBackColor(0)
        image.setImageBitmap(bitmap)
        refresh()
    }

    /** Refresh button: asks the site of the address field for its icon and shows it (saved with Apply). */
    private fun refreshIcon() {
        if (fetching || busy) return
        val link = url.text.trim { it <= ' ' }
        if (link.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_url)
            return
        }
        val ctx = appContext ?: return
        fetching = true
        iconTouched = true
        runInBackground(Runnable {
            val bitmap = QuickIcons.fromSite(ctx, link)
            ui.post {
                fetching = false
                if (iconImage == null) return@post
                if (ImageUtil.isBitmapOk(bitmap)) {
                    customIcon = false
                    letterChosen = false
                    iconChanged = true
                    setIcon(bitmap)
                } else {
                    showToast(ctx, AppR.string.no_icon)
                }
            }
        })
    }

    private fun openMenu() {
        if (hostActivity == null) return
        cameraUri = null
        picturePath = null
        menu = true
    }

    /** Menu pick: 0 = web title icon (folders: default collage), 1 = image, 2 = camera, 3 = color. */
    private fun pick(color: Int) {
        val act = hostActivity ?: return
        iconTouched = true
        when (color) {
            1 -> requestStoragePermission(act, RequestCode.CAMERA_OR_FILE)
            2 -> if (!requestCamera(act, 30)) cameraUri = StreamUtil.newMediaUri(RequestCode.CAMERA_OR_FILE, act, false)
            3 -> {
                if (iconDialog != null || colorDialog != null) return
                val dialogQuickColor = DialogQuickColor(act, iconColor, object : QuickColorListener {
                    override fun onColor(color: Int) {
                        colorDialog?.dismiss()
                        colorDialog = null
                        if (iconImage == null) return
                        customIcon = false
                        letterChosen = true
                        iconLoading = false
                        iconBitmap = null
                        iconColor = color
                        applyColorIcon(nameText())
                    }
                })
                colorDialog = dialogQuickColor
                dialogQuickColor.setOnDismissListener(DialogInterface.OnDismissListener {
                    colorDialog?.dismiss()
                    colorDialog = null
                })
            }
            else -> {
                if (editMode) {
                    customIcon = true
                    iconLoading = false
                    iconBitmap = null
                    iconColor = 0
                    val list = quickItems
                    if (list.isNullOrEmpty()) {
                        runInBackground(Runnable {
                            quickItems = DbBookQuick.subItems(appContext, itemUrl)
                            ui.post { drawCollage() }
                        })
                    } else {
                        drawCollage()
                    }
                    return
                }
                if (iconDialog != null || colorDialog != null) return
                val link = url.text.trim { it <= ' ' }
                if (link.isNullOrEmpty()) {
                    showToast(appContext, AppR.string.input_url)
                    return
                }
                val dialogQuickColor = DialogQuickIcon(act, link, object : QuickLoadListener {
                    override fun onIcon(bitmap: Bitmap?) {
                        if (iconImage == null || !ImageUtil.isBitmapOk(bitmap)) return
                        iconChanged = true
                        setIcon(bitmap)
                    }
                })
                iconDialog = dialogQuickColor
                dialogQuickColor.setOnDismissListener(DialogInterface.OnDismissListener {
                    iconDialog?.dismiss()
                    iconDialog = null
                })
            }
        }
    }

    private fun apply() {
        if (applied || busy) return
        applied = true
        save()
        applied = false
    }

    /** Cancel: stops the save ("Canceling"), or closes. */
    fun cancelSave() {
        if (!saveJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        saveJob?.cancel()
    }

    /** Apply: checks name / URL / duplicates (unchanged edits just close), then saves. */
    fun save() {
        val label = nameText()
        val start = startColor
        if (editMode) {
            if (!iconChanged && iconColor == start && customIcon == startCustomIcon && label == itemLabel) {
                dismiss()
                return
            }
            startSave(itemUrl, itemUrl, label)
            return
        }
        if (label.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_name)
            return
        }
        val link = url.text.trim { it <= ' ' }
        if (link.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_url)
            return
        }
        if (largeIcon && link == itemUrl) {
            if (!iconChanged && iconColor == start && customIcon == startCustomIcon && label == itemLabel) {
                dismiss()
                return
            }
        } else if (DbBookQuick.hasPath(appContext, link)) {
            url = TextFieldValue(link, TextRange(0, link.length))
            showToast(appContext, AppR.string.already_added)
            return
        }
        startSave(itemUrl, link, label)
    }

    /** Color icon: folder color icon, or the color with the first letter of [str]. */
    fun applyColorIcon(title: String?) {
        val image = iconImage ?: return
        var color = iconColor
        if (editMode) {
            if (color == 0) {
                color = -65536
                iconColor = -65536
            }
            image.showIcon(0, DbBookQuick.iconRes(color))
            refresh()
            return
        }
        if (color == 0 && title.isNullOrEmpty()) {
            image.showIcon(0, AppR.drawable.outline_public_black_24)
            refresh()
            return
        }
        var iconColorNow = iconColor
        if (iconColorNow == 0) {
            iconColorNow = DbBookQuick.nextColor()
            iconColor = iconColorNow
        }
        image.showLetterNeutral(iconColorNow, title, null)
        refresh()
    }

    /** Icon for URL / image file [str] ([listType] list type, 0 = file), name [str2], bitmap, color [newIconColor]. */
    fun loadIcon(path: String?, itemLabel: String?, bitmap: Bitmap?, newIconColor: Int, listType: Int) {
        val image = iconImage ?: return
        customIcon = false
        if (path.isNullOrEmpty()) {
            iconLoading = false
            iconBitmap = null
            applyColorIcon(itemLabel)
            return
        }
        if (ImageUtil.isBitmapOk(bitmap)) {
            setIcon(bitmap)
            return
        }
        if (largeIcon && !editMode && !letterChosen && listType == ListKind.QUICK_ACCESS) {
            // an existing shortcut: the same picture as its tile (stored icon, saved favicon, the site's large icon);
            // its colour is only the colour of the letter shown until then or when there is none (2026-11-20)
            val secret = SyncSettings.secretMode.value
            QuickIcons.cached(path, secret)?.let { cached ->
                setIcon(cached)
                startColor = 0
                return
            }
            iconLoading = false
            iconBitmap = null
            iconColor = if (newIconColor != MainConst.ICON_LIGHT) newIconColor else 0
            applyColorIcon(itemLabel)
            startColor = iconColor
            val ctx = appContext ?: return
            runInBackground(Runnable {
                val loaded = QuickIcons.load(ctx, path, secret)
                ui.post {
                    if (iconImage == null || iconTouched || customIcon || !ImageUtil.isBitmapOk(loaded)) return@post
                    setIcon(loaded)
                    startColor = 0
                }
            })
            return
        }
        if (newIconColor != 0 && newIconColor != MainConst.ICON_LIGHT) {
            iconLoading = false
            iconBitmap = null
            iconColor = newIconColor
            applyColorIcon(itemLabel)
            return
        }
        val item = ChildItem()
        item.listType = listType
        item.path = path
        item.filePath = path
        val secret = SyncSettings.secretMode.value
        item.isSecret = secret
        item.itemType = if (listType == ListKind.FILES) 1 else 11
        val cached = if (listType == ListKind.QUICK_ACCESS) MainListLoader.cachedListIcon(path, secret) else MainListLoader.cachedIconFor(item)
        if (ImageUtil.isBitmapOk(cached)) {
            setIcon(cached)
            return
        }
        val ctx = appContext ?: return
        listLoader?.release()
        listLoader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
                if (customIcon || iconImage == null) return
                iconLoading = false
                iconBitmap = null
                applyColorIcon(nameText())
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (customIcon || iconImage == null) return
                if (!ImageUtil.isBitmapOk(bitmap)) {
                    iconLoading = false
                    iconBitmap = null
                    applyColorIcon(nameText())
                } else {
                    setIcon(bitmap)
                }
            }
        })
        if (editMode) image.showIcon(0, DbBookQuick.iconRes(-65536)) else image.showLetterNeutral(if (AppState.darkUi) 0xFF505050.toInt() else MainConst.ICON_LIGHT, itemLabel, null)
        refresh()
        val target = View(ctx)
        target.setTag(0)
        listLoader?.enqueue(item, target)
    }

    override fun cancel() {
        cancelSave()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        saveJob?.cancel()
        iconDialog?.dismiss()
        iconDialog = null
        colorDialog?.dismiss()
        colorDialog = null
        listLoader?.release()
        listLoader = null
        iconImage?.release()
        iconImage = null
        hostActivity = null
        appContext = null
        editListener = null
        cameraUri = null
        picturePath = null
        super.dismiss()
    }

    /** What [storeQuick] stored: the tile color (0 with an icon) and, for a new tile, the folder count. */
    private class Stored(val color: Int, val total: Int)

    /**
     * Stores the tile: an edit (large icon or folder) updates the row of [old], otherwise a new row is added at the end.
     * Null when nothing was stored.
     */
    private fun storeQuick(old: String?, path: String?, title: String?, startColor: Int): Stored? {
        val folder = editMode
        val icon = iconBitmap
        val context = appContext
        try {
            if (largeIcon || folder) {
                if (old.isNullOrEmpty()) return null
                if (!folder && (path.isNullOrEmpty() || title.isNullOrEmpty())) return null
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), old)
                val values = ContentValues()
                if (folder) values.put("_rsv6", if (!customIcon) 1 else 0) else values.put("_path", path)
                values.put("_title", title)
                val color = putIconOrColor(values, path, icon, startColor)
                // the 1-byte marker ("letter chosen") only when the user chose it; otherwise the tile keeps
                // looking for the site's icon (before 2026-11-20 every edit of a name turned it into a letter)
                if (!ImageUtil.isBitmapOk(icon) && (letterChosen || folder)) values.put("_icon", ByteArray(1))
                DbUtil.updateWhere(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", values, "_secret=? AND _path=?", args)
                return Stored(color, 0)
            }
            if (path.isNullOrEmpty() || title.isNullOrEmpty()) return null
            val total = DbBookQuick.folderCount(context)
            val values = ContentValues().also { cv -> cv.put("_path", path); cv.put("_title", title) }
            values.put("_order", total)
            values.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            val color = putIconOrColor(values, path, icon, startColor)
            DbUtil.insert(DbBookQuick.get(context).writableDatabase, "DbBookQuick_table", values)
            return Stored(color, total)
        } catch (e: Exception) {
            AppLog.skipped("DialogQuickEdit.storeQuick", e)
            return null
        }
    }

    /** Puts [icon] as PNG (color 0) or the tile color (the next one when [color] is 0); returns the color stored. */
    private fun putIconOrColor(values: ContentValues, path: String?, icon: Bitmap?, color: Int): Int {
        if (ImageUtil.isBitmapOk(icon)) {
            try {
                val out = ByteArrayOutputStream()
                icon.compress(CompressFormat.PNG, 100, out)
                values.put("_icon", out.toByteArray())
                out.close()
                values.put("_rsv4", 0 as Int?)
                MainListLoader.cacheListIcon(path, icon, SyncSettings.secretMode.value)
            } catch (e: Exception) {
                AppLog.skipped("DialogQuickEdit.putIconOrColor", e)
            }
            return 0
        }
        val newColor = if (color == 0) DbBookQuick.nextColor() else color
        values.put("_rsv4", newColor)
        return newColor
    }

    /** Saves in the background, then tells [editListener]; a failure keeps the sheet open, a cancel closes it. */
    private fun startSave(old: String?, path: String?, title: String?) {
        saveJob?.cancel()
        val startColor = iconColor
        setCanceledOnTouchOutside(false)
        busy = true
        mainRes = AppR.string.cancel
        saveJob = taskScope.launch {
            val stored = try {
                offMain(appContext, "DialogQuickEdit.save") { storeQuick(old, path, title, startColor) }
            } catch (e: CancellationException) {
                dismiss()
                throw e
            }
            if (stored == null) {
                if (appContext != null) {
                    setCanceledOnTouchOutside(true)
                    busy = false
                    mainRes = AppR.string.apply
                    showToast(appContext, AppR.string.update_fail)
                }
                return@launch
            }
            if (!largeIcon) {
                editListener?.onSaved(path, stored.color, stored.total, title)
                return@launch
            }
            editListener?.onSavedCustom(old, path, title, stored.color, if (customIcon) quickItems else null)
        }
    }

    companion object {
    }
}
