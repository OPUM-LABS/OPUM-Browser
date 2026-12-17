package ch.opumlabs.opumbrowser.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces

/** The home-screen widgets and their providers. A provider's class name is how a placed widget is found again: it stays. */
enum class WidgetKind(vararg val providers: Class<out WidgetProvider>) {
    SEARCH(WidgetSearchProviderLight::class.java, WidgetSearchProviderDark::class.java),
    BOOKMARKS(WidgetBookProviderLight::class.java, WidgetBookProviderDark::class.java),
    FAVOURITES(WidgetFavouritesProvider::class.java),
    READ_LATER(WidgetReadLaterProvider::class.java),
}

/**
 * Draws the home-screen widgets (2026-12-14). The launcher shows them, so their layouts take all colours from
 * resources (`widget_*` in values and values-night): they follow the phone's light or dark mode and its wallpaper
 * colours without an update.
 */
object Widgets {
    /** What the lists show ends here: a widget is a shortcut, and its rows travel to the launcher in one message. */
    const val MAX_ROWS = 200

    /**
     * Bytes of row pictures one list widget sends. Small pictures travel inside the launcher message (1 MB at most, for
     * everything); past this the rows show their glyph, so a long list still draws.
     */
    private const val PICTURE_BYTES = 400 * 1024

    /** Counts the row pictures of one widget against [PICTURE_BYTES]; [take] gives null (the glyph) once used up. */
    class PictureBudget {
        private var left = PICTURE_BYTES

        fun take(make: () -> android.graphics.Bitmap?): android.graphics.Bitmap? {
            if (left <= 0) return null
            val picture = make() ?: return null
            left -= picture.allocationByteCount
            return picture
        }
    }

    /** Redraws the placed widgets of [kinds] in the background. */
    fun refresh(context: Context?, vararg kinds: WidgetKind) {
        val app = context?.applicationContext ?: return
        Background.run(app) {
            val manager = AppWidgetManager.getInstance(app) ?: return@run
            for (kind in kinds) for (provider in kind.providers) {
                val ids = try { manager.getAppWidgetIds(ComponentName(app, provider)) } catch (_: Exception) { null }
                ids?.forEach { draw(app, manager, kind, it) }
            }
        }
    }

    /** The widgets that show the user's own content; they are redrawn when the app is left. */
    fun refreshContent(context: Context?) = refresh(context, WidgetKind.BOOKMARKS, WidgetKind.FAVOURITES, WidgetKind.READ_LATER)

    /** Draws widget [id]; [folder] is the folder a tap chose, null keeps the one it shows. Off the main thread. */
    fun draw(context: Context, manager: AppWidgetManager, kind: WidgetKind, id: Int, folder: String? = null) {
        try {
            val views = when {
                kind == WidgetKind.SEARCH -> SearchWidget.views(context)
                locked() -> lockedViews(context)
                kind == WidgetKind.BOOKMARKS -> BookmarksWidget.views(context, id, folder)
                kind == WidgetKind.FAVOURITES -> FavouritesWidget.views(context, id, folder)
                else -> ReadLaterWidget.views(context)
            }
            manager.updateAppWidget(id, views)
        } catch (e: Exception) {
            AppLog.skipped("Widgets.draw", e)
        }
    }

    /**
     * The app lock hides what the widgets show, unless the user chose otherwise. The widgets show the workspace's
     * bookmarks also in incognito, so its lock counts there too.
     */
    private fun locked(): Boolean = contentLocked(
        SecretSettings.lockType.value, SecretSettings.lockSecret.value,
        Workspaces.isLocked(Workspaces.sharedNumber(), Workspaces.all()), SecretSettings.widgetOpen.value,
    )

    internal fun contentLocked(lockType: Int, spacesOnly: Boolean, spaceLocked: Boolean, showAnyway: Boolean): Boolean =
        lockType != 0 && !showAnyway && (!spacesOnly || spaceLocked)

    private fun lockedViews(context: Context) = RemoteViews(context.packageName, R.layout.widget_locked).apply {
        setOnClickPendingIntent(android.R.id.background, WidgetOpenActivity.pending(context, 0))
    }

    /** The tap of a list's rows: each row adds its own address or folder ([row]). It must be mutable for that. */
    fun rowTemplate(context: Context, kind: WidgetKind, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 0, selectIntent(context, kind, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    /** A tap that opens [folder] inside the widget (outside its list). */
    fun folderTap(context: Context, kind: WidgetKind, id: Int, folder: String): PendingIntent = PendingIntent.getBroadcast(
        context, 1, selectIntent(context, kind, id).putExtra(EXTRA_FOLDER, folder),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** What a row adds to [rowTemplate]: a [folder] to open in the widget, or an [address] for the browser. */
    fun row(folder: String? = null, address: String? = null): Intent = Intent().apply {
        if (folder != null) putExtra(EXTRA_FOLDER, folder) else putExtra(EXTRA_ADDRESS, address)
    }

    private fun selectIntent(context: Context, kind: WidgetKind, id: Int) =
        Intent(context, kind.providers[0]).setAction(ACTION_SELECT).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            // extras don't tell pending intents apart, the data does
            .setData(Uri.parse("widget:${kind.name}/$id"))

    /** Shows [text] in place of an empty list. */
    fun RemoteViews.emptyText(context: Context, list: Int, text: Int) {
        setTextViewText(R.id.empty_view, context.getString(text))
        setEmptyView(list, R.id.empty_view)
    }

    /** The glyph or the site's picture of a list row: only the glyph takes the widget's colour. */
    fun RemoteViews.rowIcon(glyph: Int, picture: android.graphics.Bitmap?) {
        setViewVisibility(R.id.glyph_view, if (picture == null) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.icon_view, if (picture == null) View.GONE else View.VISIBLE)
        if (picture == null) setImageViewResource(R.id.glyph_view, glyph) else setImageViewBitmap(R.id.icon_view, picture)
    }

    const val ACTION_SELECT = "ch.opumlabs.opumbrowser.ACTION_WIDGET_SELECT"
    const val EXTRA_FOLDER = "EXTRA_FOLDER"
    const val EXTRA_ADDRESS = "EXTRA_ADDRESS"
}

/** The part all widgets share: the system asks for a drawing, a tap on a row opens its folder or its page. */
abstract class WidgetProvider(private val kind: WidgetKind) : android.appwidget.AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        // a widget can be what starts the app's process: the lock and the workspace are read from the settings
        MainApp.loadSettingsOnce(context.applicationContext, context.resources)
        if (intent.action != Widgets.ACTION_SELECT) {
            super.onReceive(context, intent)
            return
        }
        val folder = intent.getStringExtra(Widgets.EXTRA_FOLDER)
        if (folder == null) {
            WidgetOpenActivity.openAddress(context, intent.getStringExtra(Widgets.EXTRA_ADDRESS))
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        if (id != 0) drawAll(context, intArrayOf(id), folder)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = drawAll(context, ids, null)

    /** Draws in the background; the broadcast stays open until that is done, so the process is not stopped meanwhile. */
    private fun drawAll(context: Context, ids: IntArray, folder: String?) {
        val app = context.applicationContext
        val open: BroadcastReceiver.PendingResult? = goAsync()
        val started = Background.run(app) {
            val manager = AppWidgetManager.getInstance(app)
            if (manager != null) for (id in ids) Widgets.draw(app, manager, kind, id, folder)
            open?.finish()
        }
        if (!started) open?.finish()
    }
}

/** The search widget. "Light" is history: until 2026-12-14 there was one widget per colour. */
open class WidgetSearchProviderLight : WidgetProvider(WidgetKind.SEARCH)

/** The former dark one, kept for widgets placed before 2026-12-14 (not offered any more). */
class WidgetSearchProviderDark : WidgetSearchProviderLight()

/** The bookmarks widget (see [WidgetSearchProviderLight] for the name). */
open class WidgetBookProviderLight : WidgetProvider(WidgetKind.BOOKMARKS) {
    override fun onDeleted(context: Context, ids: IntArray) = WidgetFolders.forget(context, ids)
}

/** The former dark one, kept for widgets placed before 2026-12-14 (not offered any more). */
class WidgetBookProviderDark : WidgetBookProviderLight()

/** The favourites of the start page as an icon grid. */
class WidgetFavouritesProvider : WidgetProvider(WidgetKind.FAVOURITES)

/** The unread articles of the read-later list. */
class WidgetReadLaterProvider : WidgetProvider(WidgetKind.READ_LATER)
