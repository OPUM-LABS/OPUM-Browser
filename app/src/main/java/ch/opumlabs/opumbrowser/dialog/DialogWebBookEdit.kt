package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import android.content.DialogInterface
import android.database.Cursor
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.web.WebBookmarksDialog
import ch.opumlabs.opumbrowser.web.WebBookmarksDialog.BookListListener
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainItem
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.quick.QuickIcons
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Add or edit a bookmark ([childItem] = the bookmark to edit, null = new; [startUrlParam] = URL, [startTitleParam] = title): header with
 * the favicon (listener icon, cached favicon, the stored icon path via the image loader, or a letter) and the name
 * field, the URL field, the folder row (opens `WebBookmarksDialog` in folder-picker mode) and Save. A new bookmark is
 * checked for an existing one with the same URL in that folder ("Already added"); saving (`DbBookWeb`) runs in the
 * background, then [BookEditListener.onSaved] and close. `WebViewActivity` pushes a late page icon with [setIcon]. Compose
 * now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
@Suppress("deprecation")
class DialogWebBookEdit(
    mainActivity: MainActivity?,
    childItem: ChildItem?,
    startUrlParam: String?,
    startTitleParam: String?,
    bookEditListener: BookEditListener?,
) : ComposeBottomDialog(mainActivity) {
    var hostActivity: MainActivity? = mainActivity
    var appContext: android.content.Context? = context
    var editListener: BookEditListener? = bookEditListener
    var noListener: Boolean = startUrlParam.isNullOrEmpty()
    var editItem: ChildItem? = childItem
    var startUrl: String? = startUrlParam
    var startTitle: String? = startTitleParam
    var lastDir: String? = null
    private var folderPath: String? = null
    var iconPath: String? = childItem?.filePath
    var itemId: Long = childItem?.id ?: 0L
    var folderDialog: WebBookmarksDialog? = null
    var checking: Boolean = false
    var newItem: Boolean = childItem == null
    var saveUrl: String? = null
    var saveName: String? = null
    var saveIcon: Bitmap? = null
    var saveParentId: Long = 0
    var iconUrl: String? = null

    val mainHandler: Handler = Handler(Looper.getMainLooper())

    private var nameText by mutableStateOf(startTitleParam ?: "")
    private var urlText by mutableStateOf(startUrlParam ?: "")
    private var iconBmp by mutableStateOf<Bitmap?>(null)
    private var folderText by mutableStateOf("")
    private var saving by mutableStateOf(false)
    /** The refresh button is asking the site for its icon. */
    private var fetching by mutableStateOf(false)
    /** The icon the refresh button loaded from the site (2026-11-20): shown and saved with the bookmark. */
    private var refreshedIcon: Bitmap? = null

    /** Background work. */

    interface BookEditListener {
        fun onSaved(id: Long, folder: String?, url: String?)
        val icon: Bitmap?
    }

    init {
        var dir = if (childItem != null) childItem.dir else AlbumSettings.webBookDir.value
        if (dir.isNullOrEmpty()) dir = "/"
        lastDir = dir
        setFolderPath(dir)
        val listener = if (noListener) null else editListener
        if (listener == null) {
            loadIcon(iconPath, startTitle, null)
        } else {
            var bmp = listener.icon
            if (!ImageUtil.isBitmapOk(bmp)) bmp = ImageUtil.cachedIcon(UrlUtil.shortHostOf(startUrl))
            loadIcon(iconPath, startTitle, bmp)
        }
        // no page icon at hand: the site's saved favicon (the one saving would store anyway) instead of the letter
        val address = startUrl
        if (iconBmp == null && !address.isNullOrEmpty()) {
            val ctx = appContext
            runInBackground(Runnable {
                val found = ImageUtil.siteIcon(ctx, address)
                if (ImageUtil.isBitmapOk(found)) mainHandler.post { if (iconBmp == null) iconBmp = found }
            })
        }
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bmp = iconBmp
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp).clip(CircleShape))
                } else {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            nameText.trim().take(1).uppercase().ifEmpty { "?" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    enabled = !saving,
                    singleLine = true,
                    label = { Text(stringResource(AppR.string.name)) },
                    modifier = Modifier.weight(1f).padding(start = 16.dp),
                )
                // reloads the icon from the website
                Box(Modifier.padding(start = 4.dp).size(48.dp), contentAlignment = Alignment.Center) {
                    if (fetching) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else androidx.compose.material3.IconButton(onClick = { refreshIcon() }, enabled = !saving) {
                        androidx.compose.material3.Icon(
                            androidx.compose.ui.res.painterResource(AppR.drawable.outline_refresh_black_24),
                            contentDescription = stringResource(AppR.string.refresh),
                        )
                    }
                }
            }
            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                enabled = !saving,
                singleLine = true,
                label = { Text(stringResource(AppR.string.url)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            )
            ListItem(
                headlineContent = { Text(stringResource(AppR.string.save_location)) },
                supportingContent = { Text(folderText, maxLines = 2) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable(enabled = !saving) { pickFolder() },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { save() }, enabled = !saving) { Text(stringResource(AppR.string.save)) }
            }
        }
        show()
    }

    /** Refresh button: asks the site of the URL field for its icon; it is saved with the bookmark. */
    private fun refreshIcon() {
        if (fetching || saving) return
        val link = urlText.trim { it <= ' ' }
        if (link.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_url)
            return
        }
        val ctx = appContext ?: return
        fetching = true
        runInBackground(Runnable {
            val bitmap = QuickIcons.fromSite(ctx, link)
            mainHandler.post {
                fetching = false
                if (ImageUtil.isBitmapOk(bitmap)) {
                    refreshedIcon = bitmap
                    iconBmp = bitmap
                } else {
                    showToast(ctx, AppR.string.no_icon)
                }
            }
        })
    }

    /** A page icon that arrived after the sheet opened. */
    fun setIcon(bitmap: Bitmap?) {
        if (!ImageUtil.isBitmapOk(bitmap) || refreshedIcon != null) return
        iconBmp = bitmap
    }

    private fun save() {
        if (checking || saving) return
        checking = true
        startSave(itemId)
    }

    private fun pickFolder() {
        if (hostActivity == null || folderDialog != null) return
        val list: ArrayList<ChildItem?>? = editItem?.let { arrayListOf<ChildItem?>(it) }
        val dialog = WebBookmarksDialog(hostActivity, folderPath, list, 6, object : BookListListener {
            override fun onPick(path: String?) {
                folderDialog?.dismiss()
                folderDialog = null
                setFolderPath(path)
            }

            override fun onAction(action: Int, path: String?) {}
        })
        folderDialog = dialog
        dialog.setOnDismissListener(DialogInterface.OnDismissListener {
            folderDialog?.dismiss()
            folderDialog = null
        })
    }

    /** Checks name and URL, then (new bookmark) the duplicate check, then saving. */
    fun startSave(parentId: Long) {
        val name = nameText.trim { it <= ' ' }
        if (name.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_name)
            checking = false
            return
        }
        val url = urlText.trim { it <= ' ' }
        if (url.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_url)
            checking = false
            return
        }
        saveUrl = url
        saveName = name
        saveIcon = null
        saveParentId = parentId
        iconUrl = null
        if (newItem) runInBackground(Runnable { checkDuplicate() }) else saveBookmark()
    }

    private fun checkDuplicate() {
        val context = appContext
        val dir = folderPath
        val url = saveUrl
        var exists = false
        if (context != null && !url.isNullOrEmpty()) {
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookWeb.get(context).writableDatabase, "DbBookWeb_table", null,
                    "_secret=? AND _dir=? AND _path=?", arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), dir, url), null,
                )
                if (cursor != null && cursor.moveToFirst()) exists = true
            } catch (e: Exception) {
                AppLog.skipped("DialogWebBookEdit.checkDuplicate", e)
            }
            cursor?.close()
        }
        mainHandler.post {
            if (!exists) {
                saveBookmark()
            } else {
                showToast(appContext, AppR.string.already_added)
                checking = false
            }
        }
    }

    /** Saves in the background (new: `DbBookWeb.editItem`; edit: update the row), then listener + close. */
    fun saveBookmark() {
        saving = true
        val listener = if (!noListener) editListener else null
        if (listener != null) saveIcon = listener.icon
        runInBackground(Runnable {
            val url = saveUrl
            val title = saveName
            val refreshed = refreshedIcon
            var bitmap = refreshed ?: saveIcon
            val refreshedBytes = if (!ImageUtil.isBitmapOk(refreshed)) null else try {
                java.io.ByteArrayOutputStream().use { out -> refreshed.compress(Bitmap.CompressFormat.PNG, 100, out); out.toByteArray() }
            } catch (_: Exception) { null }
            saveUrl = null
            saveName = null
            saveIcon = null
            if (saveParentId == 0L) {
                if (!ImageUtil.isBitmapOk(bitmap)) bitmap = ImageUtil.siteIcon(appContext, url)
                if (noListener && !ImageUtil.isBitmapOk(bitmap)) iconUrl = url
                val context = appContext
                var dir = folderPath
                if (newItem) {
                    if (context != null && !url.isNullOrEmpty()) {
                        if (dir.isNullOrEmpty()) dir = "/"
                        val values = ContentValues()
                        values.put("_isdir", 0 as Int?)
                        values.put("_path", url)
                        values.put("_time", System.currentTimeMillis())
                        // a refreshed icon replaces the stored one (editItem keeps an existing icon otherwise)
                        if (refreshedBytes != null) values.put("_icon", refreshedBytes)
                        val rowId = DbBookWeb.editItem(
                            context, arrayOf<String?>("_icon", "_id"), arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), url),
                            values, dir, url, title, bitmap,
                        )
                        // the list marks and scrolls to the saved bookmark by this id
                        if (rowId > 0) saveParentId = rowId
                    }
                } else {
                    val item = DbBookWeb.addItem(context, dir ?: "/", url, title, bitmap)
                    if (item != null) saveParentId = item.id
                }
            } else {
                val values = ContentValues()
                values.put("_dir", folderPath)
                values.put("_path", url)
                values.put("_title", title)
                if (refreshedBytes != null) values.put("_icon", refreshedBytes)
                if (!MainUtil.sameObject(lastDir, folderPath)) {
                    val now = System.currentTimeMillis()
                    values.put("_time", now)
                    values.put("_rsv4", now)
                }
                DbUtil.updateById(DbBookWeb.get(appContext).writableDatabase, "DbBookWeb_table", values, saveParentId)
            }
            mainHandler.post {
                editListener?.onSaved(saveParentId, folderPath, iconUrl)
                dismiss()
            }
        })
    }

    /** Header icon: a bitmap, else the stored icon path through the image loader, else a letter. */
    fun loadIcon(url: String?, startTitle: String?, bitmap: Bitmap?) {
        if (ImageUtil.isBitmapOk(bitmap)) {
            iconBmp = bitmap
            return
        }
        if (url.isNullOrEmpty()) {
            return
        }
        val viewItem = ViewItem()
        viewItem.itemType = 1
        viewItem.url = url
        viewItem.filePath = url
        viewItem.cacheType = 2
        ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, ImageView(context), object : ViewItemListener {
                override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {
                }

                override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                    if (ImageUtil.isBitmapOk(bitmap)) iconBmp = bitmap
                }
            })
    }

    /** Folder row text ("Bookmark" + path). */
    fun setFolderPath(newFolderPath: String?) {
        folderPath = newFolderPath
        val base = context.getString(AppR.string.bookmark)
        folderText = if (newFolderPath.isNullOrEmpty() || newFolderPath == "/") base else base + newFolderPath
    }

    override fun canCancelFromScrim(): Boolean = !saving

    override fun dismiss() {
        val list = folderDialog
        folderDialog = null
        list?.dismiss()
        hostActivity = null
        editListener = null
        super.dismiss()
    }

    companion object {
    }
}
