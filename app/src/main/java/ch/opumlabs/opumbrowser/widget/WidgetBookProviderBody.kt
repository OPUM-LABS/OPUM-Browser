package ch.opumlabs.opumbrowser.widget

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainItem
import ch.opumlabs.opumbrowser.main.AppActions
import android.app.PendingIntent
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.widget.RemoteViews
import android.widget.RemoteViews.RemoteCollectionItems
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.hasFolder
import ch.opumlabs.opumbrowser.list.book.ListBookWeb
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.SortChildUser
import ch.opumlabs.opumbrowser.R

import java.util.Collections
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

@Suppress("deprecation")
open class WidgetBookProviderBody : AppWidgetProvider() {
    var darkTheme: Boolean = false
    var updateContext: Context? = null
    var widgetManager: AppWidgetManager? = null
    var widgetIds: IntArray? = null
    var widgetIndex: Int = 0
    var receiveContext: Context? = null
    var receiveId: Int = 0
    var openContext: Context? = null
    var openPath: String? = null

    private fun updateAllTask(): Runnable {
        return Runnable {
            val widgetBookProviderBody = this
            val context = widgetBookProviderBody.receiveContext
            widgetBookProviderBody.receiveContext = null
            if (context == null) return@Runnable
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return@Runnable
            widgetBookProviderBody.updateAll(
                context,
                appWidgetManager,
                appWidgetManager.getAppWidgetIds(
                    ComponentName(
                        context,
                        (if (widgetBookProviderBody.darkTheme) WidgetBookProviderDark::class.java else WidgetBookProviderLight::class.java) as Class<*>
                    )
                )
            )
        }
    }

    private fun updateWidgetNow() {
        val receiveId = this.receiveId
        val context = openContext
        val openPath = this.openPath
        openContext = null
        this.openPath = null
        if (context == null || receiveId == 0) {
            return
        }
        val appWidgetManager = AppWidgetManager.getInstance(context)
        updateWidget(context, appWidgetManager, receiveId, openPath)
    }

    private fun browserIntent() {
        val context = openContext
        val openPath = this.openPath
        openContext = null
        this.openPath = null
        if (context == null) {
            return
        }
        if (!MainUtil.isLockEnabled()) {
            val intent = AppIntents.browserIntent(context)
            intent.putExtra("EXTRA_PATH", openPath)
            if (TtsSettings.appKeypad.value) {
                intent.putExtra("EXTRA_KEYPAD", true)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return
        }
        val mainApp = MainApp.from(context)
        mainApp?.skipLockOnce = true
        val intent = AppIntents.lockIntent(context, SecretSettings.lockType.value)
        intent.putExtra(Extras.KIND, LockComposeActivity.UNLOCK_OPEN)
        intent.putExtra("EXTRA_PATH", openPath)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun updateNextTask(): Runnable {
        return Runnable {
            updateNext()
        }
    }

    private fun updateNextStep(): Runnable {
        return Runnable {
            updateNext()
        }
    }

    fun updateNext() {
        try {
            val widgetIndex = this.widgetIndex
            val ids = widgetIds
            val widgetId = if (widgetIndex < 0 || ids == null || widgetIndex >= ids.size) -1234 else ids[widgetIndex]
            if (widgetId == -1234) {
                updateContext = null
                widgetManager = null
                widgetIds = null
                return
            }
            updateWidget(updateContext, widgetManager, widgetId, WidgetBookData.instance().pathFor(widgetId))
            val newWidgetIndex = this.widgetIndex + 1
            this.widgetIndex = newWidgetIndex
            val nextIds = widgetIds
            if ((if (newWidgetIndex < 0 || nextIds == null || newWidgetIndex >= nextIds.size) -1234 else nextIds[newWidgetIndex]) != -1234) {
                Background.run(updateContext, updateNextStep())
                return
            }
            updateContext = null
            widgetManager = null
            widgetIds = null
        } catch (_: Exception) {
            updateContext = null
            widgetManager = null
            widgetIds = null
        }
    }

    fun updateAll(context: Context?, appWidgetManager: AppWidgetManager?, widgetIds: IntArray?) {
        if (context == null || widgetIds == null || widgetIds.isEmpty()) {
            updateContext = null
            widgetManager = null
            this.widgetIds = null
        } else {
            updateContext = context
            widgetManager = appWidgetManager
            this.widgetIds = widgetIds
            widgetIndex = 0
            Background.run(context, updateNextTask())
        }
    }

    fun updateWidget(context: Context?, appWidgetManager: AppWidgetManager?, id: Int, path: String?) {
        if (context == null || id == 0 || appWidgetManager == null) {
            return
        }
        val intent = Intent(
            context,
            (if (darkTheme) WidgetBookProviderDark::class.java else WidgetBookProviderLight::class.java) as Class<*>
        )
        intent.putExtra("appWidgetId", id)
        intent.action = AppActions.BOOKGET_SELECT
        intent.data = Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME))
        val sdkInt = Build.VERSION.SDK_INT
        val broadcast =
            PendingIntent.getBroadcast(context, 10, intent, if (sdkInt >= 31) PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_UPDATE_CURRENT)
        val remoteViews = RemoteViews(
            context.packageName,
            if (darkTheme) R.layout.widget_book_layout_dark else R.layout.widget_book_layout_light
        )
        remoteViews.setEmptyView(R.id.list_view, R.id.empty_view)
        remoteViews.setPendingIntentTemplate(R.id.list_view, broadcast)
        val items: ArrayList<MainItem.ChildItem?>? = loadItems(context, id, path)
        if (sdkInt >= 31) {
            val builder = RemoteCollectionItems.Builder()
            var position = 0
            if (!items.isNullOrEmpty()) {
                val size = items.size
                for (obj in items) {
                    builder.addItem(position.toLong(), itemViews(context, obj, darkTheme) ?: continue)
                    position++
                }
            }
            remoteViews.setRemoteAdapter(R.id.list_view, builder.build())
        } else {
            val openIntent = Intent(
                context,
                (if (darkTheme) WidgetBookServiceDark::class.java else WidgetBookServiceLight::class.java) as Class<*>
            )
            openIntent.putExtra("appWidgetId", id)
            openIntent.data = Uri.parse(openIntent.toUri(Intent.URI_INTENT_SCHEME))
            remoteViews.setRemoteAdapter(R.id.list_view, openIntent)
            appWidgetManager.notifyAppWidgetViewDataChanged(id, R.id.list_view)
        }
        appWidgetManager.updateAppWidget(id, remoteViews)
    }

    override fun onDeleted(context: Context?, appWidgetIds: IntArray?) {
        super.onDeleted(context, appWidgetIds)
        if (context == null || appWidgetIds == null || appWidgetIds.isEmpty()) {
            return
        }
        for (index in appWidgetIds) {
            val widgetBookData: WidgetBookData = WidgetBookData.instance()
            if (index == 0) {
            } else {
                widgetBookData.widgetPaths?.let { sparseArray ->
                    try {
                        sparseArray.remove(index)
                        widgetBookData.widgetItems?.remove(index)
                    } catch (e: Exception) {
                        AppLog.skipped("WidgetBookProviderBody.onDeleted", e)
                    }
                    widgetBookData.savePaths(context)
                }
            }
        }
    }

    override fun onReceive(context: Context?, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        if (action != AppActions.BOOKGET_SELECT) {
            if (action == AppActions.BOOKGET_UPDATE) {
                receiveContext = context
                Background.run(context, updateAllTask())
                return
            }
            return
        }
        val intExtra = intent.getIntExtra("appWidgetId", 0)
        val booleanExtra = intent.getBooleanExtra(Extras.IS_FOLDER, false)
        val stringExtra = intent.getStringExtra("EXTRA_PATH")
        receiveId = intExtra
        openContext = context
        openPath = stringExtra
        if (booleanExtra) {
            Background.run(context, Runnable { updateWidgetNow() })
        } else {
            Handler(Looper.getMainLooper()).post { browserIntent() }
        }
    }

    override fun onUpdate(context: Context?, appWidgetManager: AppWidgetManager?, appWidgetIds: IntArray?) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        @JvmStatic
        fun iconFor(url: String?): Bitmap? {
            if (url.isNullOrEmpty()) {
                return null
            }
            val bitmap = ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url))
            return if (ImageUtil.isBitmapOk(bitmap)) bitmap else ImageUtil.cachedIcon(UrlUtil.shortHostOf(url))
        }

        @JvmStatic
        fun itemViews(context: Context?, childItem: ChildItem?, darkTheme: Boolean): RemoteViews? {
            if (context == null || childItem == null) {
                return null
            }
            val remoteViews = RemoteViews(context.packageName, R.layout.widget_book_item)
            val iconView = R.id.icon_view
            if (childItem.isDir) {
                if (childItem.rowType == 1) {
                    if (darkTheme) {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_shift_2_dark_24)
                    } else {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_shift_2_black_24)
                    }
                } else if (darkTheme) {
                    remoteViews.setImageViewResource(iconView, R.drawable.outline_folder_dark_24)
                } else {
                    remoteViews.setImageViewResource(iconView, R.drawable.outline_folder_black_24)
                }
            } else if (!childItem.path.isNullOrEmpty()) {
                val path = childItem.path ?: ""
                val isLocal = path.startsWith("file:///")
                if (!isLocal) {
                    val bitmap: Bitmap? = iconFor(path)
                    if (ImageUtil.isBitmapOk(bitmap)) {
                        remoteViews.setImageViewBitmap(iconView, bitmap)
                    } else if (darkTheme) {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_public_dark_web_24)
                    } else {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_public_black_24)
                    }
                } else if (START_URL == path) {
                    if (darkTheme) {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_home_dark_web_24)
                    } else {
                        remoteViews.setImageViewResource(iconView, R.drawable.outline_home_black_24)
                    }
                } else if (darkTheme) {
                    remoteViews.setImageViewResource(iconView, R.drawable.outline_offline_pin_dark_web_24)
                } else {
                    remoteViews.setImageViewResource(iconView, R.drawable.outline_offline_pin_black_24)
                }
            } else if (darkTheme) {
                remoteViews.setImageViewResource(iconView, R.drawable.outline_public_dark_web_24)
            } else {
                remoteViews.setImageViewResource(iconView, R.drawable.outline_public_black_24)
            }
            remoteViews.setTextViewText(R.id.name_view, childItem.name)
            remoteViews.setTextColor(R.id.name_view, if (darkTheme) 0xFFB0B0B0.toInt() else 0xFF000000.toInt())
            val intent = Intent()
            intent.putExtra(Extras.IS_FOLDER, childItem.isDir)
            intent.putExtra("EXTRA_PATH", childItem.path)
            remoteViews.setOnClickFillInIntent(R.id.item_view, intent)
            return remoteViews
        }

        /**
         * Bookmarks of folder path (falls back to "/" when the folder no longer exists) for widget id: folders and
         * links, sorted by the bookmark list setting, with a ".." item outside the root. Remembers the widget's folder
         * (and on Android < 12 its items) in WidgetBookData.
         */
        @JvmStatic
        fun loadItems(context: Context?, id: Int, path: String?): ArrayList<MainItem.ChildItem?>? {
            if (context == null || id == 0) {
                return null
            }
            var dir = TextFormat.trimSlashes(path)
            if (!dir.isNullOrEmpty()) {
                dir = "/" + dir
                if (!hasFolder(context, StreamUtil.uriDisplayName(null, dir), FileNames.parentPathOf(null, dir))) {
                    dir = "/"
                }
            } else {
                dir = "/"
            }
            val list: ArrayList<ChildItem?> = ArrayList()
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    DbBookWeb.get(context).writableDatabase,
                    "DbBookWeb_table",
                    arrayOf<String?>("_id", "_isdir", "_path", "_title", "_time", "_rsv4"),
                    "_secret=? AND _dir=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), dir),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val idColumn = cursor.getColumnIndex("_id")
                    val dirColumn = cursor.getColumnIndex("_isdir")
                    val pathColumn = cursor.getColumnIndex("_path")
                    val titleColumn = cursor.getColumnIndex("_title")
                    val orderColumn = cursor.getColumnIndex("_rsv4")
                    do {
                        val item = ChildItem()
                        item.listType = ListKind.BOOKMARKS
                        item.id = cursor.getLong(idColumn)
                        item.isDir = cursor.getInt(dirColumn) == 1
                        item.dir = dir
                        item.name = cursor.getString(titleColumn)
                        if (item.isDir) {
                            item.path = if (dir == "/") "/" + item.name else dir + "/" + item.name
                        } else {
                            item.path = cursor.getString(pathColumn)
                            if (item.path.isNullOrEmpty()) {
                                continue
                            }
                        }
                        if (ListSettings.bookWebUser.value) {
                            item.order = cursor.getLong(orderColumn)
                        } else {
                            ListBookWeb.lowerTitle(item)
                        }
                        cacheThumb(context, item)
                        list.add(item)
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("WidgetBookProviderBody.loadItems", e)
            }
            cursor?.close()
            if (list.isNotEmpty()) {
                try {
                    Collections.sort<ChildItem?>(
                        list,
                        if (ListSettings.bookWebUser.value) SortChildUser() else (MainUtil.childComparator(0, ListSettings.bookWebItem.value, ListSettings.bookWebRvse.value))
                    )
                } catch (e: Exception) {
                    AppLog.skipped("WidgetBookProviderBody.loadItems", e)
                }
            }
            if ("/" != dir) {
                val up = ChildItem()
                up.rowType = 1
                up.isDir = true
                var name = ".."
                val slash = dir.lastIndexOf('/')
                if (slash >= 0 && slash + 1 < dir.length) {
                    name = dir.substring(slash + 1)
                }
                up.name = name
                up.path = StreamUtil.uriDisplayName(null, dir)
                list.add(0, up)
            }
            val data: WidgetBookData = WidgetBookData.instance()
            try {
                if (data.widgetPaths == null) {
                    data.widgetPaths = SparseArray()
                }
                data.widgetPaths?.put(id, dir)
            } catch (e: Exception) {
                AppLog.skipped("WidgetBookProviderBody.loadItems", e)
            }
            data.savePaths(context)
            return list
        }

        @JvmStatic
        fun cacheThumb(context: Context?, childItem: ChildItem) {
            if (childItem.isDir || childItem.path.isNullOrEmpty() || ImageUtil.isBitmapOk(iconFor(childItem.path))) {
                return
            }
            val bitmap = ImageUtil.loadAlbumThumb(childItem.listType, childItem.id, context, childItem.path)
            if (ImageUtil.isBitmapOk(bitmap)) {
                ch.opumlabs.opumbrowser.glide.ImageCache.put(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, childItem.path), bitmap)
            }
        }
    }
}
