package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.list.ListKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.main.RequestCode
import android.content.DialogInterface
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Bitmap.CompressFormat
import android.net.Uri
import android.view.View
import android.webkit.URLUtil
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.dialog.DialogQuickColor.QuickColorListener
import ch.opumlabs.opumbrowser.dialog.DialogQuickIcon.QuickLoadListener
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.AppIntents.requestCamera
import ch.opumlabs.opumbrowser.main.AppIntents.requestStoragePermission
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import java.io.ByteArrayOutputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Add / edit a user search engine (row [itemId], name [startLabel], search URL [startLinkParam], color [startColorParam]): round icon (stored icon, the
 * site's icon via the list loader, or the color with a search glyph; tap for Web title icon / Image / Camera / Color),
 * Name field (focused), URL field (several lines) and Save. Save checks name / network URL / duplicates, then
 * stores the row in `DbBookSearch` in the background and calls [EditUrlListener]. Picked images come back through the
 * caller (`cameraUri`, `picturePath`), as before. Compose now (on [ComposeBottomDialog]); same constructor, shows
 * itself.
 */
class DialogEditSearch(
    mainActivity: android.app.Activity?,
    itemId: Long,
    startLabel: String?,
    startLinkParam: String?,
    startColorParam: Int,
    editUrlListener: EditUrlListener?,
) : ComposeBottomDialog(mainActivity) {
    var hostActivity: android.app.Activity? = mainActivity
    var appContext: Context? = context
    var editListener: EditUrlListener? = editUrlListener
    var itemId: Long = itemId
    var startLabel: String? = startLabel
    var startLink: String? = startLinkParam
    var startColor: Int = startColorParam
    /** Icon color (0 = use [iconBitmap]). */
    var colorValue: Int = if (startColorParam == 0) -65536 else startColorParam
    /** Icon bitmap (stored, loaded, picked or web icon). */
    var iconBitmap: Bitmap? = null
    /** The icon was changed by the user. */
    var iconChanged: Boolean = false
    private var saveJob: Job? = null
    var saving: Boolean = false
    var listLoader: MainListLoader? = null
    var cameraUri: Uri? = null
    var picturePath: String? = null
    var iconDialog: DialogQuickIcon? = null
    var colorDialog: DialogQuickColor? = null

    private var iconBmp by mutableStateOf<Bitmap?>(null)
    private var iconColor by mutableIntStateOf(colorValue)
    private var name by mutableStateOf(TextFieldValue(startLabel ?: "", TextRange(0, (startLabel ?: "").length)))
    private var url by mutableStateOf(startLinkParam ?: "")
    private var menu by mutableStateOf(false)
    internal var busy by mutableStateOf(false)

    init {
        loadIcon(startColor, ListKind.SEARCH_HISTORY, startLink)
        setSheet {
            val focus = remember { FocusRequester() }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy) { openMenu() },
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = iconBmp
                        if (bmp != null) {
                            Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(48.dp))
                        } else {
                            Box(Modifier.size(48.dp).background(Color(iconColor)), contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(AppR.drawable.outline_search_white_24), contentDescription = null,
                                    tint = Color.White, modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    ch.opumlabs.opumbrowser.ui.components.BubbleMenu(expanded = menu, onDismiss = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.web_title)) }, onClick = { menu = false; pick(0) })
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.image)) }, onClick = { menu = false; pick(1) })
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.camera)) }, onClick = { menu = false; pick(2) })
                        DropdownMenuItem(text = { Text(stringResource(AppR.string.color_title)) }, onClick = { menu = false; pick(3) })
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(stringResource(AppR.string.name)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).padding(start = 16.dp).focusRequester(focus),
                )
            }
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = { Text("https://...") },
                minLines = 5,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
            }
            DialogButtonRow {
                DialogButton(stringResource(AppR.string.save), { save() }, enabled = !busy)
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        show()
    }

    private fun openMenu() {
        if (hostActivity == null) return
        cameraUri = null
        picturePath = null
        menu = true
    }

    /** Menu pick: 0 = web title icon, 1 = image, 2 = camera, 3 = color. */
    private fun pick(color: Int) {
        val act = hostActivity ?: return
        when (color) {
            1 -> requestStoragePermission(act, RequestCode.CAMERA_OR_FILE)
            2 -> if (!requestCamera(act, 30)) cameraUri = StreamUtil.newMediaUri(RequestCode.CAMERA_OR_FILE, act, false)
            3 -> {
                if (iconDialog != null || colorDialog != null) return
                val dialogQuickColor = DialogQuickColor(act, colorValue, object : QuickColorListener {
                    override fun onColor(color: Int) {
                        colorDialog?.dismiss()
                        colorDialog = null
                        iconBitmap = null
                        colorValue = color
                        resetIcon()
                    }
                })
                colorDialog = dialogQuickColor
                dialogQuickColor.setOnDismissListener(DialogInterface.OnDismissListener {
                    colorDialog?.dismiss()
                    colorDialog = null
                })
            }
            else -> {
                if (iconDialog != null || colorDialog != null) return
                val link = url.trim { it <= ' ' }
                if (link.isNullOrEmpty()) {
                    showToast(appContext, AppR.string.input_url)
                    return
                }
                val dialogQuickColor = DialogQuickIcon(act, link, object : QuickLoadListener {
                    override fun onIcon(bitmap: Bitmap?) {
                        if (!ImageUtil.isBitmapOk(bitmap)) return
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

    /** Starts with [bitmap] as the icon (a site's favicon for a new engine); the user can still change it. */
    fun useIcon(bitmap: Bitmap?) {
        if (ImageUtil.isBitmapOk(bitmap)) setIcon(bitmap)
    }

    private fun setIcon(bitmap: Bitmap?) {
        iconBitmap = bitmap
        colorValue = 0
        iconBmp = bitmap
    }

    private fun save() {
        if (saving || busy) return
        saving = true
        val label = name.text.trim { it <= ' ' }
        val link = url.trim { it <= ' ' }
        when {
            label.isNullOrEmpty() -> showToast(appContext, AppR.string.input_name)
            link.isNullOrEmpty() -> showToast(appContext, AppR.string.input_url)
            !URLUtil.isNetworkUrl(link) -> showToast(appContext, AppR.string.invalid_url)
            itemId > 0 && link == startLink && !iconChanged && colorValue == startColor && label == startLabel -> dismiss()
            !(itemId > 0 && link == startLink) && exists(appContext, link) -> showToast(appContext, AppR.string.already_added)
            else -> {
                val rowId = itemId
                val color = colorValue
                val icon = iconBitmap
                saveJob?.cancel()
                busy = true
                setCanceledOnTouchOutside(false)
                saveJob = taskScope.launch {
                    val savedId = offMain(appContext, "DialogEditSearch.save") { storeEngine(rowId, label, link, color, icon) }
                    if (savedId != null) {
                        editListener?.onSaved(savedId, null, null)
                        return@launch
                    }
                    if (appContext != null) {
                        busy = false
                        setCanceledOnTouchOutside(true)
                        showToast(appContext, AppR.string.update_fail)
                    }
                }
            }
        }
        saving = false
    }

    private fun exists(context: Context?, link: String?): Boolean {
        if (context == null || link.isNullOrEmpty()) return false
        var cursor: Cursor? = null
        var found = false
        try {
            cursor = DbUtil.query(
                DbBookSearch.get(context).writableDatabase,
                "DbBookSearch_table", null, "_text=?", arrayOf<String?>(link), null,
            )
            found = cursor != null && cursor.moveToFirst()
        } catch (e: Exception) {
            AppLog.skipped("DialogEditSearch.exists", e)
        }
        cursor?.close()
        return found
    }

    /**
     * Stores the engine ([rowId] > 0: updates that row) with its icon, or with [color] (a new one from the color cycle
     * when 0) when there is no icon; returns the row id, or null when nothing was stored.
     */
    private fun storeEngine(rowId: Long, title: String, url: String, color: Int, icon: Bitmap?): Long? {
        val values = android.content.ContentValues().also { cv -> cv.put("_title", title); cv.put("_text", url) }
        if (ImageUtil.isBitmapOk(icon)) {
            try {
                val out = ByteArrayOutputStream()
                icon.compress(CompressFormat.PNG, 100, out)
                values.put("_icon", out.toByteArray())
                out.close()
                values.put("_color", 0 as Int?)
                DbBookSearch.cacheEngineIcon(url, icon)
            } catch (e: Exception) {
                AppLog.skipped("DialogEditSearch.storeEngine", e)
            }
        } else {
            if (rowId > 0) values.put("_icon", ByteArray(1))
            var newColor = color
            if (newColor == 0) {
                val colors = MainConst.iconColors
                val index = (DbBookSearch.colorIndex % colors.size).let { if (it >= 0) it else 0 }
                newColor = colors[index]
                DbBookSearch.colorIndex = (index + 3) % colors.size
            }
            values.put("_color", newColor)
        }
        val db = DbBookSearch.get(appContext).writableDatabase
        if (rowId > 0) {
            DbUtil.updateById(db, "DbBookSearch_table", values, rowId)
            return rowId
        }
        return DbUtil.insert(db, "DbBookSearch_table", values)
    }

    /** Color icon: [colorValue] (red when 0) with the search glyph. */
    fun resetIcon() {
        if (colorValue == 0) colorValue = -65536
        iconColor = colorValue
        iconBmp = null
    }

    /** Icon for color [newColor] or the icon of [str] ([listType] list type; 0 = an image file path). */
    fun loadIcon(newColor: Int, listType: Int, path: String?) {
        if (path.isNullOrEmpty()) {
            iconBitmap = null
            resetIcon()
            return
        }
        if (newColor != 0 && newColor != MainConst.ICON_LIGHT) {
            iconBitmap = null
            colorValue = newColor
            resetIcon()
            return
        }
        val item = ChildItem()
        item.listType = listType
        item.path = path
        item.filePath = path
        item.itemType = if (listType == ListKind.FILES) 1 else 11
        val cached = DbBookSearch.cachedIcon(path)
        if (ImageUtil.isBitmapOk(cached)) {
            setIcon(cached)
            return
        }
        resetIcon()
        val ctx = appContext ?: return
        listLoader?.release()
        val target = View(ctx)
        target.setTag(0)
        val loader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
                iconBitmap = null
                resetIcon()
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (!ImageUtil.isBitmapOk(bitmap)) {
                    iconBitmap = null
                    resetIcon()
                } else {
                    setIcon(bitmap)
                }
            }
        })
        listLoader = loader
        loader.enqueue(item, target)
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
        hostActivity = null
        appContext = null
        editListener = null
        cameraUri = null
        picturePath = null
        super.dismiss()
    }

    companion object {
    }
}
