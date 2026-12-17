package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Extras
import android.app.Activity
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.RequestCode
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.stopAll

/**
 * Opening another workspace from the browser (2026-11-24). A locked one asks for the app's lock first. Then the open
 * page's state, the open tab and a picture of it ([SpaceCover]) are kept, and the browser screen opens again in the
 * new space, its own tabs, data and WebView profile, without restarting the app (2026-11-25). Leaving incognito this
 * way runs incognito's usual exit, which restarts the app (its data is cleared as set).
 */
object WorkspaceSwitch {
    /** The workspace waiting for the lock screen's answer. */
    @Volatile
    private var pending = -1

    /** The browser screen being left for another space: it saves nothing more. */
    @Volatile
    private var leavingScreen: java.lang.ref.WeakReference<WebViewActivity>? = null

    /** Set while the browser screen is rebuilt for another space ([takeRelaunch]). */
    @Volatile
    private var relaunching = false

    /**
     * Whether the browser screen being created is the one rebuilt for another space; asked once, at its creation. It
     * then starts fresh (no saved state, no link of the old screen's start), like after a restart.
     */
    @JvmStatic
    fun takeRelaunch(): Boolean {
        val was = relaunching
        relaunching = false
        return was
    }

    /**
     * An address to open once the screen is rebuilt in the other space (a watched page's notification, 2026-12-04):
     * set by [openFromIntent], taken by the rebuilt screen ([takePendingUrl]).
     */
    @Volatile
    private var pendingUrl: String? = null

    /** The address waiting for the rebuilt screen (null: it starts with its open tab, as usual). */
    @JvmStatic
    fun takePendingUrl(): String? {
        val url = pendingUrl
        pendingUrl = null
        return url
    }

    /** The intent extra naming the workspace an address belongs to ([openFromIntent]). */
    const val EXTRA_SPACE = "EXTRA_SPACE"

    /**
     * Whether workspace [number] can be opened for an address: not the one in use, not from incognito (its exit
     * restarts the app), and it still exists.
     */
    fun otherSpace(number: Int): Boolean {
        if (number < 0 || SyncSettings.secretMode.value || number == Workspaces.currentNumber()) return false
        return number == Workspaces.MAIN || number in Workspaces.all().map { it.number }
    }

    /**
     * An address for another workspace ([EXTRA_SPACE]) reached the open browser screen: that space opens (after its
     * lock, when it has one) and the address in a new tab there. False when the address stays in this space.
     */
    fun openFromIntent(wa: WebViewActivity, intent: android.content.Intent): Boolean {
        val number = intent.getIntExtra(EXTRA_SPACE, -1)
        // checked like any address from outside (the browser screen is exported): a refused one stays out
        val url = intent.getStringExtra("EXTRA_PATH")?.takeIf { !ch.opumlabs.opumbrowser.main.UrlUtil.refusedFromOutside(wa, it) }
        if (url.isNullOrEmpty() || !otherSpace(number)) return false
        pendingUrl = url
        open(wa, number)
        return true
    }

    /**
     * No browser screen is open: workspace [number] is made the one in use before the browser starts, so it starts
     * there. False when that needs the lock screen (the address then opens in the space in use).
     */
    fun switchBeforeStart(context: android.content.Context, number: Int): Boolean {
        if (!otherSpace(number)) return false
        if (SecretSettings.lockType.value != 0 && Workspaces.isLocked(number, Workspaces.all())) return false
        switchNumber(context, number, SyncSettings.normalIndex.value)
        return true
    }

    private const val DELETE_VALID_MS = 15_000L

    /** The workspace in use to be deleted, left by the settings page for the browser ([takeDelete]), and since when. */
    private var doomed = -1
    private var doomedAt = 0L

    /** Deleted once the browser is in Main ([relaunch]); -1 = none. */
    private var deleteAfter = -1

    /** Workspace [number], the one in use, is to be deleted: the browser does it once it is in front again. */
    fun leaveToDelete(number: Int, now: Long = android.os.SystemClock.elapsedRealtime()) {
        doomed = number
        doomedAt = now
    }

    /** Whether the browser still has to delete a workspace; void after a while, so nothing goes by surprise later. */
    fun deletePending(now: Long = android.os.SystemClock.elapsedRealtime()): Boolean {
        if (doomed >= 0 && now - doomedAt > DELETE_VALID_MS) doomed = -1
        return doomed >= 0
    }

    /** The workspace [leaveToDelete] left, once; -1 = none. */
    fun takeDelete(now: Long = android.os.SystemClock.elapsedRealtime()): Int = if (deletePending(now)) doomed.also { doomed = -1 } else -1

    /** Leaves workspace [number] for Main and deletes it (the settings page has asked, and its lock was passed there). */
    fun deleteCurrent(wa: WebViewActivity, number: Int) {
        if (SyncSettings.secretMode.value || number != Workspaces.currentNumber() || isLeaving(wa)) return
        deleteAfter = number
        // nobody comes back to it: no picture
        pictureTaken = true
        enter(wa, Workspaces.MAIN)
        pictureTaken = false
    }

    /** Whether [wa] is being left for another space (it must not save its tabs, page states or pictures now). */
    @JvmStatic
    fun isLeaving(wa: WebViewActivity): Boolean = leavingScreen?.get() === wa

    /** Opens workspace [number] (Main is [Workspaces.MAIN]). */
    fun open(wa: WebViewActivity, number: Int) {
        val incognito = SyncSettings.secretMode.value
        if (number == Workspaces.currentNumber() && !incognito) return
        if (number != Workspaces.MAIN && number !in Workspaces.all().map { it.number }) return
        val lockType = SecretSettings.lockType.value
        if (lockType != 0 && Workspaces.isLocked(number, Workspaces.all())) {
            pending = number
            val ask = Runnable {
                val intent = AppIntents.lockIntent(wa.appContext, lockType)
                // verify only: the lock screen offers "Cancel", not the lock reset
                intent.putExtra(Extras.KIND, LockComposeActivity.VERIFY_FULL_SCREEN)
                wa.launchExternalForResult(intent, RequestCode.UNLOCK_SPACE)
            }
            // the picture of the space being left is taken now: after the lock screen the page is not drawn yet
            if (incognito) {
                ask.run()
            } else {
                pictureTaken = true
                SpaceCover.keep(wa, Workspaces.currentNumber(), wa.currentTabIndex, ask)
            }
            return
        }
        pictureTaken = false
        enter(wa, number)
    }

    /** The lock screen's answer for [open]. */
    fun onUnlockResult(wa: WebViewActivity, resultCode: Int) {
        val number = pending
        pending = -1
        if (resultCode == Activity.RESULT_OK && number >= 0) enter(wa, number) else {
            pendingUrl = null
            LockedSpaceGuard.onSwitchCancelled(wa)
        }
        pictureTaken = false
    }

    /** The picture of the space being left was taken before the lock screen ([open]). */
    private var pictureTaken = false

    private fun enter(wa: WebViewActivity, number: Int) {
        val context = wa.appContext ?: return
        val incognito = SyncSettings.secretMode.value
        if (incognito) {
            // the space's open tab is the one kept when it was left; incognito's own exit restarts the browser
            switchNumber(context, number, SyncSettings.normalIndex.value)
            // unlocked here (or never locked): the restart does not ask again
            if (MainUtil.isLockEnabled() && !SecretSettings.lockSkip.value) {
                SecretSettings.editNow(context) { set(SecretSettings.lockSkip, true) }
            }
            SpaceCover.arm(context, number)
            wa.switchSecretMode(false)
            return
        }
        if (isLeaving(wa)) return
        // from now on the screen being left writes nothing more (it would land in the new space)
        leavingScreen = java.lang.ref.WeakReference(wa)
        val leaving = Workspaces.currentNumber()
        val leftTab = wa.currentTabIndex
        val handler = wa.mainHandler ?: android.os.Handler(android.os.Looper.getMainLooper())
        // the open page's state and the space's picture are written first, still under the space being left
        var waiting = 2
        var done = false
        val go = Runnable {
            if (done) return@Runnable
            done = true
            relaunch(wa, context, number, leftTab)
        }
        val one = Runnable {
            waiting--
            if (waiting <= 0) go.run()
        }
        handler.postDelayed(go, 1000L)
        if (pictureTaken) one.run() else SpaceCover.keep(wa, leaving, leftTab, one)
        val page = wa.currentPage
        val item = wa.tabItemAt(leftTab)
        if (page == null || item == null || page.blank.blankPending) {
            one.run()
            return
        }
        page.save.saveTabState(wa.tabsState.currentFrame, item.uid, item.tabUrl, object : WebNestView.WebBundleListener {
            override fun onBundle() {
                handler.post(one)
            }
        })
    }

    /** Makes [number] the space in use; [leftTab] is the open tab of the one left. */
    private fun switchNumber(context: android.content.Context, number: Int, leftTab: Int) {
        val tab = Workspaces.switchTo(context, number, leftTab)
        SyncSettings.editLocal { set(SyncSettings.normalIndex, tab) }
        PrefSync.normalIndex = tab
        PrefSync.get(context, false).let {
            it.putInt(tab, "mNormalIndex")
            it.save()
        }
    }

    /**
     * Opens the browser screen again in space [number], in the same process: each space's pages run in its own WebView
     * profile, so nothing of the old space's logins reaches the new one. The old screen closes without saving.
     */
    private fun relaunch(wa: WebViewActivity, context: android.content.Context, number: Int, leftTab: Int) {
        // pages of the old space stop loading (their history and tab entries belong to it)
        try {
            wa.currentPage?.stopLoading()
        } catch (e: Exception) {
            AppLog.skipped("WorkspaceSwitch.relaunch", e)
        }
        switchNumber(context, number, leftTab)
        val gone = deleteAfter
        deleteAfter = -1
        if (gone >= 0) WorkspaceData.delete(context, gone)
        // downloads stop, as on any switch: their list entries are kept per space
        val app = MainApp.from(wa.applicationContext)
        if (app != null && app.downBinding) app.downService?.stopAll(false, false)
        // lists the app keeps in memory belong to the old space
        if (app != null) {
            app.bookHistory = null
            app.bookDown = null
            app.bookRecent = null
            app.bookSearch = null
        }
        SpaceCover.arm(context, number)
        try {
            // the screen is rebuilt in place: no starting window (white) as for a new screen, no restart
            if (app != null) app.skipLockOnce = true
            relaunching = true
            wa.recreate()
        } catch (e: Exception) {
            relaunching = false
            android.util.Log.w("OpumSpace", "switch without restart failed: ${e.message}")
            AppIntents.restartTask(wa, "web_restart_url", wa.onStartPage)
        }
    }
}
