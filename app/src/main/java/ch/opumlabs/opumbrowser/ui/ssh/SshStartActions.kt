package ch.opumlabs.opumbrowser.ui.ssh

import android.app.Activity
import android.content.Intent
import android.view.View
import ch.opumlabs.opumbrowser.main.ColorUtil
import ch.opumlabs.opumbrowser.main.Glass
import ch.opumlabs.opumbrowser.quick.DailyPicture
import ch.opumlabs.opumbrowser.ssh.SshFavouriteStore
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.start.StartActions
import ch.opumlabs.opumbrowser.start.StartMenu
import ch.opumlabs.opumbrowser.start.StartPicture
import ch.opumlabs.opumbrowser.view.MyPopupMenu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * What the SSH start screen asks of the SSH screen (2026-12-06): the start page's actions with servers instead of
 * sites. The ⋮ menu is the browser start page's ([StartMenu]): Start page settings, Background (Not used, Own picture…,
 * Picture of the day), Add (a new server), At the bottom.
 */
class SshStartActions(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val host: Host,
) : StartActions {

    /** What only the SSH screen can do. */
    interface Host {
        fun connect(hostId: Long)
        fun addServer()
        fun editServer(hostId: Long, saved: () -> Unit)
        fun editFolder(folderId: Long, saved: () -> Unit)
        fun confirmDelete(count: Int, single: Favourite?, yes: () -> Unit)
        /** Leaves SSH for workspace [number]. */
        fun openSpace(number: Int)
        /** Opens the form for a new workspace. */
        fun newSpace()
        /** Opens the screen that picks an own picture (its answer: [ownPictureSet]). */
        fun pickPicture(intent: Intent)
    }

    private var menu: MyPopupMenu? = null

    override fun openUrl(url: String) = Unit

    override fun openFavourite(favourite: Favourite) {
        SshFavouriteStore.hostId(favourite.path)?.let { host.connect(it) }
    }

    override fun addFavourite() = host.addServer()

    override fun showMenu(anchor: View) {
        if (menu != null) return
        val dark = ColorUtil.isDarkPage(true)
        menu = MyPopupMenu(activity, anchor, anchor, StartMenu.rows(dark, withAdd = true), dark, object : MyPopupMenu.MyPopupListener {
            override fun onClose() { menu = null }

            override fun onItem(view: View?, id: Int): Boolean {
                when (id) {
                    StartMenu.SETTINGS -> activity.startActivity(Intent(activity, ch.opumlabs.opumbrowser.ui.settings.QuickSettingsActivity::class.java))
                    StartMenu.BACKGROUND -> {
                        // the Background choice takes the menu's place at the ⋮ button, as in the browser
                        menu?.dismissNow()
                        anchor.post { showBackground(anchor) }
                        return false
                    }
                    StartMenu.ADD -> host.addServer()
                    StartMenu.AT_BOTTOM -> StartMenu.toggleAtBottom(activity)
                }
                return true
            }
        }).also { it.menuKind = 3 }
    }

    private fun showBackground(anchor: View) {
        if (menu != null) return
        val dark = ColorUtil.isDarkPage(true)
        menu = MyPopupMenu(activity, anchor, anchor, StartMenu.backgroundRows(), dark, object : MyPopupMenu.MyPopupListener {
            override fun onClose() { menu = null }

            override fun onItem(view: View?, id: Int): Boolean {
                when (id) {
                    StartMenu.BACK_OWN -> host.pickPicture(StartMenu.ownPictureIntent(activity))
                    StartMenu.BACK_DAILY -> if (!DailyPicture.enabled()) {
                        DailyPicture.setEnabled(activity, true)
                        refreshDaily()
                    }
                    StartMenu.BACK_NONE -> if (ColorUtil.isDarkMode() || DailyPicture.enabled()) {
                        val wasPicture = ColorUtil.isDarkMode()
                        StartMenu.noPicture(activity)
                        if (wasPicture) scope.launch(Dispatchers.IO) { StartMenu.deletePictureFiles(activity.applicationContext) }
                    }
                }
                return true
            }
        }).also { it.menuKind = 3 }
    }

    /** An own picture was picked and saved. */
    fun ownPictureSet() {
        StartMenu.ownPictureSet(activity)
        Glass.pictureLoaded()
    }

    /** The picture of the day: a new one when due (also when the screen comes back), then drawn. */
    fun refreshDaily() {
        if (!DailyPicture.enabled()) return
        val app = activity.applicationContext
        val metrics = activity.resources.displayMetrics
        val landscape = metrics.widthPixels > metrics.heightPixels
        scope.launch {
            val changed = withContext(Dispatchers.IO) {
                val now = try {
                    StartMenu.refreshDaily(app, minOf(metrics.widthPixels, metrics.heightPixels), maxOf(metrics.widthPixels, metrics.heightPixels))
                } catch (e: Exception) {
                    ch.opumlabs.opumbrowser.main.AppLog.skipped("SshStartActions.refreshDaily", e)
                    false
                }
                if (now) StartPicture.load(app, landscape)
                now
            }
            if (changed) Glass.pictureLoaded()
        }
    }

    override fun confirmDelete(count: Int, single: Favourite?, yes: () -> Unit) = host.confirmDelete(count, single, yes)

    override fun editFavourite(favourite: Favourite, saved: () -> Unit) {
        SshFavouriteStore.hostId(favourite.path)?.let { host.editServer(it, saved) }
        SshFavouriteStore.folderId(favourite.path)?.let { host.editFolder(it, saved) }
    }

    fun closeMenu() {
        menu?.dismissNow()
        menu = null
    }

    override fun openSpace(number: Int) = host.openSpace(number)
    override fun newSpace() = host.newSpace()
    override fun openSsh() = Unit

    // the browser's start page parts SSH doesn't have (news, bookmarks, tiles, pull to refresh, hiding bars)
    override fun openAllBooks() = Unit
    override fun openReadLater(id: Long) = Unit
    override fun openReadLaterList() = Unit
    override fun openPageWatchList() = Unit
    override fun openNewsSettings() = Unit
    override fun editing(on: Boolean) = Unit
    override fun pull(x: Float, y: Float, action: Int): Boolean = false
    override fun loadNews() = Unit
    override fun newsProgress(): Int = 0
    override fun translating(): Boolean = false
    override fun translateNews(list: MutableList<ch.opumlabs.opumbrowser.quick.QuickItem?>) = Unit
    override fun rssButton(on: Boolean) = Unit
    override fun openArticle(item: ch.opumlabs.opumbrowser.quick.QuickItem) = Unit
    override fun articleMenu(item: ch.opumlabs.opumbrowser.quick.QuickItem, longPress: Boolean) = Unit
    override fun scrolled() = Unit
    override fun barScroll(): ch.opumlabs.opumbrowser.ui.browser.BarScroll? = null
}
