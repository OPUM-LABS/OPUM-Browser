package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.list.FileType
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.ui.browser.SheetTitle
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.main.MainItem
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.view.View
import android.widget.ImageView.ScaleType
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookAlbum
import ch.opumlabs.opumbrowser.data.book.DataBookBlock
import ch.opumlabs.opumbrowser.data.book.DataBookCmp
import ch.opumlabs.opumbrowser.data.book.DataBookDown
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookHistory
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver
import ch.opumlabs.opumbrowser.data.book.DataBookPdf
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.data.book.DataBookTmem
import ch.opumlabs.opumbrowser.data.book.DataBookTrans
import ch.opumlabs.opumbrowser.data.book.DataBookUser
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.DbUtil.deleteById
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookAds
import ch.opumlabs.opumbrowser.db.book.DbBookAgent
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum
import ch.opumlabs.opumbrowser.db.book.DbBookBlock
import ch.opumlabs.opumbrowser.db.book.DbBookCmp
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.deleteFile
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.clearSecret
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookMemo
import ch.opumlabs.opumbrowser.db.book.DbBookOver
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.db.book.DbBookPdf
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.deleteScript
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.deleteById
import ch.opumlabs.opumbrowser.db.book.DbBookTmem
import ch.opumlabs.opumbrowser.db.book.DbBookTrans
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.deleteById
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.StreamUtil.deleteUri
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.pref.PrefSet.remove
import ch.opumlabs.opumbrowser.view.MyRoundImage
import ch.opumlabs.opumbrowser.web.WebClean

import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.removeRunning
import ch.opumlabs.opumbrowser.main.stopIfIdle
import ch.opumlabs.opumbrowser.main.removeItem

/**
 * Delete items of a list ([listType] = list type: album, PDF, archive, bookmarks, history, site lists, blocked images,
 * filters, scripts, downloads, search engines, user agents, memos, tabs…; [list] items, [headText] a folder name, [withFiles] all of
 * them, [withData] also delete the files): header with the item icon (favicon, thumbnail, type icon or letter) and its name
 * or "n items", Delete (downloads: Delete file / Delete record / Stop); while deleting Total n / m with a progress bar
 * and Cancel / Canceling. The icon is still drawn by an off-screen `MyRoundImage` ([iconImage]) with the old per-list rules;
 * the delete work ([BookDelete]) and [DeleteBookListener] are the old code. Compose now (on [ComposeBottomDialog]); same
 * constructor, shows itself.
 */
class DialogDeleteBook(
    activity: Activity?,
    listType: Int,
    list: MutableList<ChildItem?>?,
    headText: String?,
    withFiles: Boolean,
    withData: Boolean,
    deleteBookListener: DeleteBookListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = null
    var deleteListener: DeleteBookListener? = null
    /** Downloads list: show the "Keep the file" choice (set by [askKeepFile] right after construction). */
    private var askKeep by androidx.compose.runtime.mutableStateOf(false)
    private var keepFile by androidx.compose.runtime.mutableStateOf(false)

    /** One Delete for downloads, with a "Keep the file" checkbox (unchecked = file and record go). */
    fun askKeepFile() { askKeep = true }
    var listType: Int = 0
    var deleteItems: MutableList<ChildItem?>? = null
    var headText: String? = null
    var withFiles: Boolean = false
    var withData: Boolean = false
    /** Off-screen icon view (old header icon): the per-list icon rules draw into it, [icon] shows its bitmap. */
    var iconImage: MyRoundImage? = null
    private var deleteJob: Job? = null
    var listLoader: MainListLoader? = null
    var deleting: Boolean = false
    /** One running download: the button stops it. */
    var hasDownloads: Boolean = false
    var webClean: WebClean? = null

    private var head by mutableStateOf("")
    private var icon by mutableStateOf<Bitmap?>(null)
    private var running by mutableStateOf(false)
    internal var countText by mutableStateOf("")
    internal var progress by mutableFloatStateOf(0f)
    internal var progressMax by mutableIntStateOf(1)
    private var mainRes by mutableIntStateOf(AppR.string.delete)
    private var mainEnabled by mutableStateOf(true)

    internal val ui = android.os.Handler(android.os.Looper.getMainLooper())

    internal fun setHead(name: CharSequence?) {
        head = name?.toString() ?: ""
    }

    internal fun setMain(res: Int) {
        mainRes = res
    }

    internal fun refreshIcon() {
        icon = ScreenUtil.viewSnapshot(iconImage, 1.0f)
        ui.postDelayed({ if (iconImage != null) icon = ScreenUtil.viewSnapshot(iconImage, 1.0f) }, 300)
    }

    private fun loadFor() {
        val matchType: Int
        val itemType: Int
        var childItem: ChildItem?
        val icon: Bitmap?
        val listType = this.listType
        val appContext = appContext ?: return
        if (headText.isNullOrEmpty()) {
            val items = deleteItems ?: return
            if (items.size == 1) {
                val firstItem = deleteItems?.get(0)
                if (firstItem == null) {
                    setHead("1" + appContext.getString(AppR.string.items))
                } else if (listType == ListKind.SCRIPTS) {
                    val noBadge = firstItem.badge.isNullOrEmpty()
                    if (noBadge) {
                        setHead(firstItem.name)
                    } else {
                        setHead(firstItem.badge)
                    }
                } else {
                    setHead(firstItem.name)
                }
            } else {
                setHead(
                    items.size.toString() + appContext.getString(
                        AppR.string.items
                    )
                )
            }
            if (listType == ListKind.BLOCKED_SITES || listType == ListKind.SCRIPTS) {
                val list: MutableList<ChildItem?>? = if (iconImage != null) deleteItems else null
                if (iconImage != null && !list.isNullOrEmpty()) {
                    val listIcon =
                        if (listType == ListKind.SCRIPTS) AppR.drawable.outline_extension_black_24 else AppR.drawable.outline_image_black_24
                    if (items.size != 1) {
                        iconImage?.showIcon(MainConst.ICON_LIGHT, listIcon)
                    } else {
                        val firstItem = deleteItems?.get(0)
                        if (firstItem != null) {
                            val url = if (listType == ListKind.SCRIPTS) firstItem.dir else firstItem.name
                            if (url.isNullOrEmpty()) {
                                iconImage?.showIcon(MainConst.ICON_LIGHT, listIcon)
                            } else {
                                val cached = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url))
                                if (ImageUtil.isBitmapOk(cached)) {
                                    if (listType == ListKind.SCRIPTS) {
                                        iconImage?.setIconSmall(true)
                                    }
                                    iconImage?.setImageBitmap(cached)
                                } else {
                                    iconImage?.showIcon(MainConst.ICON_LIGHT, listIcon)
                                    val viewItem = ViewItem()
                                    viewItem.itemType = 7
                                    viewItem.url = url
                                    viewItem.referer = url
                                    viewItem.position = firstItem.position
                                    viewItem.cacheType = 2
                                    ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, iconImage, thumbListener())
                                }
                            }
                        }
                    }
                }
            } else if (iconImage != null && !deleteItems.isNullOrEmpty()) {
                if (listType == ListKind.AD_SITES || listType == ListKind.OVERLAY_SITES || listType == ListKind.POPUP_SITES || listType == ListKind.LINK_SITES || listType == ListKind.JAVASCRIPT_SITES || listType == ListKind.TEMP_MEMORY_SITES || listType == ListKind.TRANSLATE_SITES) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24)
                } else if (items.size == 1) {
                    val firstItem = deleteItems?.get(0)
                    if (firstItem != null) {
                        if (listType == ListKind.DOWNLOADS) {
                            if (firstItem.status != DownStatus.DONE) {
                                iconImage?.showIcon(firstItem.iconColor, firstItem.iconRes)
                            } else {
                                itemType = firstItem.itemType
                                if (itemType != 1 || itemType == 2 || itemType == 3 || itemType == 4 || itemType == 5 || itemType == 6 || itemType == 11) {
                                    childItem = ChildItem()
                                    if (itemType == 11) {
                                        if (listType == ListKind.OPEN_TABS) {
                                            childItem.listType = ListKind.TAB_BAR
                                            childItem.path = firstItem.path
                                            childItem.id = firstItem.uid
                                        } else {
                                            childItem.listType = listType
                                            childItem.path = firstItem.filePath
                                            childItem.id = firstItem.id
                                        }
                                        childItem.itemType = itemType
                                        childItem.filePath = firstItem.filePath
                                        childItem.position = firstItem.position
                                        childItem.iconColor = firstItem.iconColor
                                        childItem.iconRes = firstItem.iconRes
                                    } else {
                                        childItem = firstItem
                                    }
                                    if (!childItem.path.isNullOrEmpty()) {
                                        icon = MainListLoader.cachedIconFor(childItem)
                                        if (ImageUtil.isBitmapOk(icon)) {
                                            if (childItem.itemType == 4) {
                                                iconImage?.setBackColor(MainConst.ICON_LIGHT)
                                            }
                                            applyIconSize()
                                            iconImage?.setImageBitmap(icon)
                                        } else {
                                            listLoader = MainListLoader(
                                                appContext,
                                                false,
                                                iconLoadListener()
                                            )
                                            if (listType != ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.USER_AGENTS) {
                                                iconImage?.showLetterIcon(
                                                    firstItem.iconColor,
                                                    firstItem.iconRes,
                                                    firstItem.name,
                                                    null
                                                )
                                            } else {
                                                iconImage?.showIcon(
                                                    childItem.iconColor,
                                                    childItem.iconRes
                                                )
                                            }
                                            iconImage?.setTag(childItem.position)
                                            listLoader?.enqueue(
                                                childItem,
                                                iconImage
                                            )
                                        }
                                    } else if (listType != ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.USER_AGENTS) {
                                        iconImage?.showLetterIcon(
                                            firstItem.iconColor,
                                            firstItem.iconRes,
                                            firstItem.name,
                                            null
                                        )
                                    } else {
                                        iconImage?.showIcon(childItem.iconColor, childItem.iconRes)
                                    }
                                } else if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.USER_AGENTS) {
                                    iconImage?.showLetterIcon(
                                        firstItem.iconColor,
                                        firstItem.iconRes,
                                        firstItem.name,
                                        null
                                    )
                                } else {
                                    iconImage?.showIcon(firstItem.iconColor, firstItem.iconRes)
                                }
                            }
                        } else if (listType == ListKind.HISTORY && firstItem.iconRes == AppR.drawable.outline_offline_pin_black_24) {
                            iconImage?.showIcon(firstItem.iconColor, firstItem.iconRes)
                        } else {
                            itemType = firstItem.itemType
                            if (itemType != 1) {
                                childItem = ChildItem()
                                if (itemType == 11) {
                                    if (listType == ListKind.OPEN_TABS) {
                                        childItem.listType = ListKind.TAB_BAR
                                        childItem.path = firstItem.path
                                        childItem.id = firstItem.uid
                                    } else {
                                        childItem.listType = listType
                                        childItem.path = firstItem.filePath
                                        childItem.id = firstItem.id
                                    }
                                    childItem.itemType = itemType
                                    childItem.filePath = firstItem.filePath
                                    childItem.position = firstItem.position
                                    childItem.iconColor = firstItem.iconColor
                                    childItem.iconRes = firstItem.iconRes
                                } else {
                                    childItem = firstItem
                                }
                                if (!childItem.path.isNullOrEmpty()) {
                                    icon = MainListLoader.cachedIconFor(childItem)
                                    if (ImageUtil.isBitmapOk(icon)) {
                                        if (childItem.itemType == 4) {
                                            iconImage?.setBackColor(MainConst.ICON_LIGHT)
                                        }
                                        applyIconSize()
                                        iconImage?.setImageBitmap(icon)
                                    } else {
                                        listLoader = MainListLoader(
                                            appContext,
                                            false,
                                            iconLoadListener()
                                        )
                                        if (listType != ListKind.BOOKMARKS) {
                                            iconImage?.showLetterIcon(
                                                firstItem.iconColor,
                                                firstItem.iconRes,
                                                firstItem.name,
                                                null
                                            )
                                        } else {
                                            iconImage?.showLetterIcon(
                                                firstItem.iconColor,
                                                firstItem.iconRes,
                                                firstItem.name,
                                                null
                                            )
                                        }
                                        iconImage?.setTag(childItem.position)
                                        listLoader?.enqueue(childItem, iconImage)
                                    }
                                } else if (listType != ListKind.BOOKMARKS) {
                                    iconImage?.showLetterIcon(
                                        firstItem.iconColor,
                                        firstItem.iconRes,
                                        firstItem.name,
                                        null
                                    )
                                } else {
                                    iconImage?.showLetterIcon(
                                        firstItem.iconColor,
                                        firstItem.iconRes,
                                        firstItem.name,
                                        null
                                    )
                                }
                            } else {
                                childItem = ChildItem()
                                if (itemType == 11) {
                                    if (listType == ListKind.OPEN_TABS) {
                                        childItem.listType = ListKind.TAB_BAR
                                        childItem.path = firstItem.path
                                        childItem.id = firstItem.uid
                                    } else {
                                        childItem.listType = listType
                                        childItem.path = firstItem.filePath
                                        childItem.id = firstItem.id
                                    }
                                    childItem.itemType = itemType
                                    childItem.filePath = firstItem.filePath
                                    childItem.position = firstItem.position
                                    childItem.iconColor = firstItem.iconColor
                                    childItem.iconRes = firstItem.iconRes
                                } else {
                                    childItem = firstItem
                                }
                                if (!childItem.path.isNullOrEmpty()) {
                                    icon = MainListLoader.cachedIconFor(childItem)
                                    if (ImageUtil.isBitmapOk(icon)) {
                                        if (childItem.itemType == 4) {
                                            iconImage?.setBackColor(MainConst.ICON_LIGHT)
                                        }
                                        applyIconSize()
                                        iconImage?.setImageBitmap(icon)
                                    } else {
                                        listLoader = MainListLoader(
                                            appContext,
                                            false,
                                            iconLoadListener()
                                        )
                                        if (listType != ListKind.BOOKMARKS) {
                                            iconImage?.showLetterIcon(
                                                firstItem.iconColor,
                                                firstItem.iconRes,
                                                firstItem.name,
                                                null
                                            )
                                        } else {
                                            iconImage?.showLetterIcon(
                                                firstItem.iconColor,
                                                firstItem.iconRes,
                                                firstItem.name,
                                                null
                                            )
                                        }
                                        iconImage?.setTag(childItem.position)
                                        listLoader?.enqueue(childItem, iconImage)
                                    }
                                } else if (listType != ListKind.BOOKMARKS) {
                                    iconImage?.showLetterIcon(
                                        firstItem.iconColor,
                                        firstItem.iconRes,
                                        firstItem.name,
                                        null
                                    )
                                } else {
                                    iconImage?.showLetterIcon(
                                        firstItem.iconColor,
                                        firstItem.iconRes,
                                        firstItem.name,
                                        null
                                    )
                                }
                            }
                        }
                    }
                } else if (listType == ListKind.ALBUM_RECORDS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_local_library_black_24)
                } else if (listType == ListKind.PDF_RECORDS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_picture_as_pdf_black_24)
                } else if (listType == ListKind.ARCHIVE_RECORDS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_folder_zip_black_24)
                } else if (listType == ListKind.FILTERS || listType == ListKind.USER_FILTERS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_verified_user_black_24)
                } else if (listType == ListKind.SEARCH_HISTORY) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_search_black_24)
                } else if (listType == ListKind.MEMOS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_text_snippet_black_24)
                } else if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.USER_AGENTS || listType == ListKind.OPEN_TABS) {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_public_black_24)
                } else {
                    iconImage?.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_draft_black_24)
                }
            }
            matchType = 31
        } else {
            setHead(headText)
            iconImage?.showIcon(0, AppR.drawable.outline_folder_black_24)
            matchType = 31
        }
        if (listType == matchType) {
            val items = deleteItems ?: return
            val onlyItem: ChildItem? = if (items.size == 1) (items[0]) else null
            if (items.size == 1 && onlyItem != null && onlyItem.listType != FileType.SAVED_PAGE && (onlyItem.status == DownStatus.RUNNING || onlyItem.status == DownStatus.PAUSED)) {
                val hasDownloads = onlyItem.size == 0L && onlyItem.readSize > 0
                this.hasDownloads = hasDownloads
                if (hasDownloads) {
                    setMain(AppR.string.stop)
                }
            }
            if (!this.hasDownloads) {
                val withData = this.withData
                if (withData) {
                    setMain(AppR.string.delete_file)
                } else {
                    setMain(AppR.string.delete_record)
                }
            }
        } else {
            setMain(AppR.string.delete)
        }
        refreshIcon()
    }

    private fun iconLoadListener(): ListLoadListener {
        return object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {
            }

            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (childItem == null) {
                    return
                }
                val itemType = childItem.itemType
                if (itemType == 4) {
                    iconImage?.setBackColor(MainConst.ICON_LIGHT)
                }
                iconImage?.usePath(null, true)
                applyIconSize()
                iconImage?.setImageBitmap(bitmap)
                refreshIcon()
            }
        }
    }

    private fun thumbListener(): ViewItemListener {
        return object : ViewItemListener {
            override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                var dialogDeleteBook: DialogDeleteBook? = null
                val roundImage: MyRoundImage? = if (!ImageUtil.isBitmapOk(bitmap)) null else (this@DialogDeleteBook.also {
                        dialogDeleteBook = it
                    }).iconImage
                if (!ImageUtil.isBitmapOk(bitmap) || roundImage == null) {
                    return
                }
                if ((dialogDeleteBook ?: return).listType == ListKind.SCRIPTS) {
                    roundImage.setIconSmall(true)
                }
                dialogDeleteBook.iconImage?.usePath(null, true)
                dialogDeleteBook.iconImage?.setImageBitmap(bitmap)
                dialogDeleteBook.refreshIcon()
            }
        }
    }

    interface DeleteBookListener {
        fun onCancelled()

        fun onDeleted()
    }

    /**
     * The delete work of one start: the selected items (or the whole list, [withFiles]) for [listType], with progress
     * per item ([total] / [done]).
     */
    private class BookDelete(
        private val d: DialogDeleteBook,
        private val listType: Int,
        private val items: List<ChildItem?>,
        private val withFiles: Boolean,
        private val withData: Boolean,
    ) {
        var total: Int = 0
        var done: Int = 0

        /** Deletes the selected items (or the whole list) for [listType], publishing progress per item.  */
        fun run(scope: CoroutineScope) {
            val dialog = d
            val context = dialog.appContext
            val list = items
            if (context == null || list.isEmpty()) {
                return
            }
            total = list.size
            if (withFiles) {
                deleteAll(dialog, context)
                if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY) {
                    return
                }
                for (entry in list) {
                    if (!scope.isActive) {
                        return
                    }
                    val item = entry
                    if (item == null) {
                        continue
                    }
                    if (listType == ListKind.DOWNLOADS && withData && !item.path.isNullOrEmpty()) {
                        deleteUri(context, item.path)
                    }
                    if (!item.filePath.isNullOrEmpty()) {
                        ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(item.filePath)
                    }
                    done++
                    step()
                }
                return
            }
            for (entry in list) {
                if (!scope.isActive) {
                    return
                }
                val item = entry
                if (item == null) {
                    continue
                }
                deleteOne(dialog, context, item)
                done++
                step()
            }
            if (listType == ListKind.USER_FILTERS) {
                refreshUserFilter(context)
            }
        }

        fun deleteAll(dialog: DialogDeleteBook?, context: Context?) {
            when (listType) {
                ListKind.ALBUM_RECORDS -> {
                    DataBookAlbum.instance(context).clear()
                    deleteWhere(DbBookAlbum.get(context).writableDatabase, "DbBookAlbum_table", null, null)
                }

                ListKind.PDF_RECORDS -> {
                    DataBookPdf.instance(context).clear()
                    deleteWhere(DbBookPdf.get(context).writableDatabase, "DbBookPdf_table", null, null)
                }

                ListKind.ARCHIVE_RECORDS -> {
                    DataBookCmp.instance(context).clear()
                    deleteWhere(DbBookCmp.get(context).writableDatabase, "DbBookCmp_table", null, null)
                }

                ListKind.BOOKMARKS -> DbUtil.deleteWhere(
                    DbBookWeb.get(context).writableDatabase,
                    "DbBookWeb_table",
                    "_secret=?",
                    arrayOf<String?>(
                        secretArg()
                    )
                )

                ListKind.HISTORY -> {
                    DataBookHistory.instance(context).clear()
                    clearSecret(context, SyncSettings.secretMode.value)
                }

                ListKind.AD_SITES -> {
                    DataBookAds.instance(context).sites = null
                    DataBookAds.instance(context).clear()
                    deleteWhere(DbBookAds.get(context).writableDatabase, "DbBookAds_table", null, null)
                }

                ListKind.OVERLAY_SITES -> {
                    DataBookOver.instance(context).paths = null
                    DataBookOver.instance(context).clear()
                    deleteWhere(DbBookOver.get(context).writableDatabase, "DbBookOver_table", null, null)
                }

                ListKind.POPUP_SITES -> {
                    DataBookPop.instance(context).sites = null
                    DataBookPop.instance(context).clear()
                    deleteWhere(DbBookPop.get(context).writableDatabase, "DbBookPop_table", null, null)
                }

                ListKind.LINK_SITES -> {
                    DataBookLink.instance(context).links = null
                    DataBookLink.instance(context).clear()
                    deleteWhere(DbBookLink.get(context).writableDatabase, "DbBookLink_table", null, null)
                }

                ListKind.BLOCKED_SITES -> {
                    if (dialog == null) {
                        return
                    }
                    if (dialog.webClean != null) {
                        dialog.webClean?.userBlocks = null
                        dialog.webClean?.userBlocksCopy = null
                    }
                    DataBookBlock.instance(context).clear()
                    deleteWhere(DbBookBlock.get(context).writableDatabase, "DbBookBlock_table", null, null)
                }

                ListKind.FILTERS -> {
                    DataBookFilter.instance(context).clear()
                    deleteWhere(
                        DbBookFilter.get(context).writableDatabase,
                        "DbBookFilter_table",
                        null,
                        null
                    )
                    for (item in items.orEmpty()) {
                        try {
                            val filePath = item?.filePath
                            if (!filePath.isNullOrEmpty()) {
                                File(filePath).delete()
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DialogDeleteBook.deleteAll", e)
                        }
                    }
                    deleteWhere(DbBookUser.get(context).writableDatabase, "DbBookUser_table", null, null)
                }

                ListKind.USER_FILTERS -> {
                    DataBookUser.instance(context).clear()
                    deleteWhere(DbBookUser.get(context).writableDatabase, "DbBookUser_table", null, null)
                    DataBookFilter.instance(context).removeUserFilter()
                    DbUtil.deleteWhere(
                        DbBookFilter.get(context).writableDatabase,
                        "DbBookFilter_table",
                        "_path=?",
                        arrayOf<String?>("sb_user_filter_path")
                    )
                }

                ListKind.SCRIPTS -> {
                    DataBookScript.instance(context).clear()
                    deleteWhere(
                        DbBookScript.get(context).writableDatabase,
                        "DbBookScript_table",
                        null,
                        null
                    )
                }

                ListKind.JAVASCRIPT_SITES -> {
                    DataBookJava.instance(context).sites = null
                    DataBookJava.instance(context).clear()
                    deleteWhere(DbBookJava.get(context).writableDatabase, "DbBookJava_table", null, null)
                }

                ListKind.TEMP_MEMORY_SITES -> {
                    DataBookTmem.instance(context).sites = null
                    DataBookTmem.instance(context).clear()
                    deleteWhere(DbBookTmem.get(context).writableDatabase, "DbBookTmem_table", null, null)
                }

                ListKind.TRANSLATE_SITES -> {
                    DataBookTrans.instance(context).sites = null
                    DataBookTrans.instance(context).clear()
                    deleteWhere(DbBookTrans.get(context).writableDatabase, "DbBookTrans_table", null, null)
                }

                ListKind.DOWNLOADS -> deleteAllDownloads(dialog, context)
                ListKind.SEARCH_HISTORY -> deleteWhere(
                    DbBookSearch.get(context).writableDatabase,
                    "DbBookSearch_table",
                    null,
                    null
                )

                ListKind.USER_AGENTS -> deleteWhere(
                    DbBookAgent.get(context).writableDatabase,
                    "DbBookAgent_table",
                    null,
                    null
                )

                ListKind.MEMOS -> deleteWhere(DbBookMemo.get(context).writableDatabase, "DbBookMemo_table", null, null)
                else -> {}
            }
        }

        fun deleteAllDownloads(dialog: DialogDeleteBook?, context: Context?) {
            if (dialog == null) {
                return
            }
            if (dialog.hasDownloads && items.size == 1) {
                val item = items[0]
                if (item != null) {
                    cancelDownload(context, item)
                    return
                }
            }
            DataBookDown.instance(context).clear()
            DbUtil.deleteWhere(
                DbBookPage.get(context).writableDatabase,
                "DbBookPage_table",
                "_secret=?",
                arrayOf<String?>(
                    secretArg()
                )
            )
            DbUtil.deleteWhere(
                DbBookDown.get(context).writableDatabase,
                "DbBookDown_table",
                "_secret=?",
                arrayOf<String?>(
                    secretArg()
                )
            )
            val app = MainApp.from(context)
            if (app == null || !app.downBinding) {
                return
            }
            val svc = app.downService
            if (svc == null || svc.appCtx == null) {
                return
            }
            val queued = svc.queue.takeAll()
            if (queued.isEmpty()) {
                return
            }
            try {
                for (downItem in queued) {
                    downItem.status = DownStatus.CANCELLED
                    svc.removeRunning(downItem)
                }
                svc.stopIfIdle(false)
            } catch (e: Exception) {
                AppLog.skipped("DialogDeleteBook.deleteAllDownloads", e)
            }
        }

        fun deleteOne(dialog: DialogDeleteBook?, context: Context?, item: ChildItem?) {
            if (item == null) {
                return
            }
            val id = item.id
            when (listType) {
                ListKind.ALBUM_RECORDS -> {
                    DataBookAlbum.instance(context).removeId(id)
                    deleteRow(
                        DbBookAlbum.get(context).writableDatabase,
                        "DbBookAlbum_table",
                        id,
                        item.filePath
                    )
                }

                ListKind.PDF_RECORDS -> {
                    DataBookPdf.instance(context).removeId(id)
                    deleteRow(
                        DbBookPdf.get(context).writableDatabase,
                        "DbBookPdf_table",
                        id,
                        item.filePath
                    )
                }

                ListKind.ARCHIVE_RECORDS -> {
                    DataBookCmp.instance(context).removeId(id)
                    deleteRow(
                        DbBookCmp.get(context).writableDatabase,
                        "DbBookCmp_table",
                        id,
                        item.filePath
                    )
                }

                ListKind.BOOKMARKS -> DbBookWeb.deleteById(context, id)
                ListKind.HISTORY -> {
                    DataBookHistory.instance(context).removeId(id)
                    deleteRow(
                        DbBookHistory.get(context).writableDatabase,
                        "DbBookHistory_table",
                        id,
                        null
                    )
                }

                ListKind.AD_SITES -> {
                    removePath(DataBookAds.instance(context).sites, item.path)
                    DataBookAds.instance(context).removeId(id)
                    deleteRow(
                        DbBookAds.get(context).writableDatabase,
                        "DbBookAds_table",
                        id,
                        null
                    )
                }

                ListKind.OVERLAY_SITES -> {
                    removePath(DataBookOver.instance(context).paths, item.path)
                    DataBookOver.instance(context).removeId(id)
                    deleteRow(
                        DbBookOver.get(context).writableDatabase,
                        "DbBookOver_table",
                        id,
                        null
                    )
                }

                ListKind.POPUP_SITES -> {
                    removePath(DataBookPop.instance(context).sites, item.path)
                    DataBookPop.instance(context).removeId(id)
                    val db = DbBookPop.get(context).writableDatabase
                    if (id > 0) {
                        deleteById(db, "DbBookPop_table", id)
                    } else if (!item.path.isNullOrEmpty()) {
                        deleteWhere(db, "DbBookPop_table", "_path=?", arrayOf<String?>(item.path))
                    }
                }

                ListKind.LINK_SITES -> {
                    removePath(DataBookLink.instance(context).links, item.path)
                    DataBookLink.instance(context).removeId(id)
                    deleteRow(
                        DbBookLink.get(context).writableDatabase,
                        "DbBookLink_table",
                        id,
                        null
                    )
                }

                ListKind.BLOCKED_SITES -> {
                    if (dialog?.webClean != null) {
                        dialog.webClean?.removeUserBlock(item.path, item.name)
                    }
                    DataBookBlock.instance(context).removeId(id)
                    val db = DbBookBlock.get(context).writableDatabase
                    if (id > 0) {
                        deleteById(db, "DbBookBlock_table", id)
                    } else if (!item.path.isNullOrEmpty() && !item.name.isNullOrEmpty()) {
                        deleteWhere(
                            db,
                            "DbBookBlock_table",
                            "_path=? AND _image=?",
                            arrayOf<String?>(item.path, item.name)
                        )
                    }
                }

                ListKind.FILTERS -> {
                    DataBookFilter.instance(context).removeId(id)
                    if (id > 0) {
                        val filePath = item.filePath
                        if (!filePath.isNullOrEmpty()) {
                            try {
                                File(filePath).delete()
                            } catch (e: Exception) {
                                AppLog.skipped("DialogDeleteBook.deleteOne", e)
                            }
                        }
                        deleteById(DbBookFilter.get(context).writableDatabase, "DbBookFilter_table", id)
                    }
                    if ("sb_user_filter_path" == item.path) {
                        deleteWhere(
                            DbBookUser.get(context).writableDatabase,
                            "DbBookUser_table",
                            null,
                            null
                        )
                    }
                }

                ListKind.USER_FILTERS -> {
                    DataBookUser.instance(context).removeId(id)
                    deleteRow(
                        DbBookUser.get(context).writableDatabase,
                        "DbBookUser_table",
                        id,
                        null
                    )
                }

                ListKind.SCRIPTS -> {
                    DataBookScript.instance(context).removeId(id)
                    deleteScript(context, item.name, item.namespace)
                }

                ListKind.JAVASCRIPT_SITES -> {
                    removePath(DataBookJava.instance(context).sites, item.path)
                    DataBookJava.instance(context).removeId(id)
                    deleteRow(
                        DbBookJava.get(context).writableDatabase,
                        "DbBookJava_table",
                        id,
                        null
                    )
                }

                ListKind.TEMP_MEMORY_SITES -> {
                    removePath(DataBookTmem.instance(context).sites, item.path)
                    DataBookTmem.instance(context).removeId(id)
                    deleteRow(
                        DbBookTmem.get(context).writableDatabase,
                        "DbBookTmem_table",
                        id,
                        null
                    )
                }

                ListKind.TRANSLATE_SITES -> {
                    removePath(DataBookTrans.instance(context).sites, item.path)
                    DataBookTrans.instance(context).removeId(id)
                    deleteRow(
                        DbBookTrans.get(context).writableDatabase,
                        "DbBookTrans_table",
                        id,
                        null
                    )
                }

                ListKind.DOWNLOADS -> if (item.listType == FileType.SAVED_PAGE) {
                    // saved page
                    DataBookDown.instance(context).removeId(-id)
                    if (id > 0) {
                        if (withData && !item.path.isNullOrEmpty()) {
                            deleteUri(context, item.path)
                        }
                        deleteById(DbBookPage.get(context).writableDatabase, "DbBookPage_table", id)
                    }
                } else if (dialog?.hasDownloads == true) {
                    cancelDownload(context, item)
                } else {
                    DataBookDown.instance(context).removeId(id)
                    DbBookDown.deleteFile(id, context, item.path, item.filePath, withData)
                    val app = MainApp.from(context)
                    if (app != null && app.downBinding && app.downService != null) {
                        app.downService?.removeItem(id, false)
                    }
                }

                ListKind.SEARCH_HISTORY -> deleteRow(
                    DbBookSearch.get(context).writableDatabase,
                    "DbBookSearch_table",
                    id,
                    null
                )

                ListKind.USER_AGENTS -> deleteRow(
                    DbBookAgent.get(context).writableDatabase,
                    "DbBookAgent_table",
                    id,
                    null
                )

                ListKind.MEMOS -> deleteRow(
                    DbBookMemo.get(context).writableDatabase,
                    "DbBookMemo_table",
                    id,
                    null
                )

                ListKind.OPEN_TABS -> DbBookTab.deleteById(context, item.uid)
                else -> {}
            }
        }

        private fun step() {
            done++
            val doneNow = done.coerceAtMost(total)
            val count = total
            d.ui.post { d.showProgress(doneNow, count) }
        }

        companion object {
            private fun removePath(paths: ArrayList<String?>?, path: String?) {
                try {
                    if (!paths.isNullOrEmpty() && !path.isNullOrEmpty()) {
                        paths.remove(path)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DialogDeleteBook.removePath", e)
                }
            }

            private fun deleteRow(
                db: SQLiteDatabase?,
                table: String?,
                id: Long,
                imagePath: String?
            ) {
                if (id <= 0) {
                    return
                }
                if (!imagePath.isNullOrEmpty()) {
                    ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(imagePath)
                }
                deleteById(db, table, id)
            }

            private fun secretArg(): String {
                return ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey()
            }

            /** Stops a running download and marks its record as cancelled (state 3) instead of deleting it.  */
            private fun cancelDownload(context: Context?, item: ChildItem) {
                DataBookDown.instance(context).itemFor(item.id)?.let { cached ->
                    cached.status = DownStatus.DONE
                    cached.isSecret = false
                }
                DbBookDown.deleteById(context, item.id)
                val app = MainApp.from(context)
                if (app != null && app.downBinding && app.downService != null) {
                    app.downService?.removeItem(item.id, true)
                }
            }

            /** After deleting user filters, keep the "user filter" entry only while some user rule remains.  */
            private fun refreshUserFilter(context: Context?) {
                var hasRule = false
                var cursor: Cursor? = null
                try {
                    cursor = query(
                        DbBookUser.get(context).writableDatabase,
                        "DbBookUser_table",
                        null,
                        null,
                        null,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex("_path")
                        do {
                            if (!cursor.getString(col).isNullOrEmpty()) {
                                hasRule = true
                                break
                            }
                        } while (cursor.moveToNext())
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DialogDeleteBook.refreshUserFilter", e)
                }
                cursor?.close()
                if (hasRule) {
                    DataBookFilter.instance(context)
                        .putItem(DbBookFilter.addPathItem(context, "sb_user_filter_path", "sb_user_filter_path"))
                } else {
                    DataBookFilter.instance(context).removeUserFilter()
                    DbUtil.deleteWhere(
                        DbBookFilter.get(context).writableDatabase,
                        "DbBookFilter_table",
                        "_path=?",
                        arrayOf<String?>("sb_user_filter_path")
                    )
                }
            }
        }
    }
    init {
        if (!list.isNullOrEmpty()) {
            appContext = context
            deleteListener = deleteBookListener
            this.listType = listType
            deleteItems = list
            this.headText = headText
            this.withFiles = withFiles
            this.withData = withData
            if (listType == ListKind.BLOCKED_SITES) webClean = MainApp.webClean(context, false)
            val size = MainApp.dp40
            val image = MyRoundImage(context)
            image.setScaleType(ScaleType.CENTER_CROP)
            image.setCircleRadius(size / 2.0f)
            image.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
            image.layout(0, 0, size, size)
            iconImage = image
            Runnable { loadFor() }.run()
            // 2026-11-20: a short destructive question, so a centred card with a title ("Delete all" /
            // "Delete"), the items below it, Cancel and a red Delete; was a bottom sheet with only "48 items" and Delete
            setCard {
                SheetTitle(stringResource(if (withFiles) AppR.string.delete_all else AppR.string.delete))
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bmp = icon
                    if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp))
                    Text(
                        head, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp),
                    )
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
                }
                if (askKeep && !running) {
                    // downloads: one Delete; the file goes too unless this is on (was two entries, "Delete file" /
                    // "Delete record", 2026-11-20)
                    Row(
                        Modifier.fillMaxWidth().clickable { keepFile = !keepFile }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = keepFile, onCheckedChange = { keepFile = it })
                        Text(stringResource(AppR.string.down_keep_file), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    if (!running) TextButton(onClick = { cancel() }) { Text(stringResource(AppR.string.cancel)) }
                    TextButton(
                        onClick = {
                            if (running) cancelDelete() else {
                                if (askKeep) this@DialogDeleteBook.withData = !keepFile
                                startDelete()
                            }
                        },
                        enabled = mainEnabled,
                        colors = if (running) androidx.compose.material3.ButtonDefaults.textButtonColors()
                        else androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(if (askKeep && !running) AppR.string.delete else mainRes)) }
                }
            }
            show()
        }
    }

    private fun startDelete() {
        if (deleting) return
        deleting = true
        val list = deleteItems
        val listener = if (!list.isNullOrEmpty()) deleteListener else null
        if (!list.isNullOrEmpty() && listener != null) {
            listener.onCancelled()
            val size = list.size
            countText = TextFormat.countLabel(0, size)
            progressMax = size
            progress = 0f
            setCanceledOnTouchOutside(false)
            running = true
            mainRes = AppR.string.cancel
            val work = BookDelete(this, listType, ArrayList(list), withFiles, withData)
            deleteJob?.cancel()
            deleteJob = taskScope.launch {
                try {
                    offMain(appContext, "DialogDeleteBook.delete") { work.run(this) }
                } finally {
                    // the list reloads after a delete, also a cancelled one
                    deleteListener?.onDeleted()
                }
            }
        }
        deleting = false
    }

    /** Cancel: stops the delete ("Canceling"), or closes. */
    fun cancelDelete() {
        if (!deleteJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        deleteJob?.cancel()
    }

    internal fun showProgress(done: Int, total: Int) {
        if (!deleteJob.running) return
        countText = TextFormat.countLabel(done, total)
        progressMax = total
        progress = done.toFloat()
    }

    fun applyIconSize() {
        val iconImage = this.iconImage ?: return
        val listType = this.listType
        if (listType == ListKind.BOOKMARKS || listType == ListKind.HISTORY || listType == ListKind.AD_SITES || listType == ListKind.OVERLAY_SITES || listType == ListKind.POPUP_SITES || listType == ListKind.LINK_SITES || listType == ListKind.BLOCKED_SITES || listType == ListKind.JAVASCRIPT_SITES || listType == ListKind.TEMP_MEMORY_SITES || listType == ListKind.TRANSLATE_SITES || listType == ListKind.SEARCH_HISTORY || listType == ListKind.USER_AGENTS) {
            iconImage.setIconSmall(true)
            return
        }
        val list: MutableList<ChildItem?>? = if (listType != ListKind.DOWNLOADS) null else deleteItems
        if (listType != ListKind.DOWNLOADS || list.isNullOrEmpty()) return
        val childItem = (list[0]) ?: return
        if (childItem.listType != FileType.SAVED_PAGE) return
        this.iconImage?.setIconSmall(true)
    }

    override fun cancel() {
        cancelDelete()
    }

    override fun canCancelFromScrim(): Boolean = !deleteJob.running

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        deleteJob?.cancel()
        listLoader?.release()
        listLoader = null
        iconImage?.release()
        iconImage = null
        appContext = null
        deleteListener = null
        deleteItems = null
        headText = null
        webClean = null
        super.dismiss()
    }

    companion object {
    }
}
