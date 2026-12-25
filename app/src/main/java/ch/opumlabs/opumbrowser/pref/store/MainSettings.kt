package ch.opumlabs.opumbrowser.pref.store

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefCore
import ch.opumlabs.opumbrowser.pref.PrefMain
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * General app settings (file `PrefMain`): menus, bars, rotation, the measured system-bar heights.
 *
 * The status / navigation bar heights are measured at run time and saved later by `MainUtil` / `MainActivity`
 * (they set the values with [editLocal] and write the file themselves), and the backup restore resets them in the
 * file; both work as before.
 */
object MainSettings : SettingStore() {
    override fun open(context: Context): PrefCore? = PrefMain.get(context, false)

    /** App screen rotation (0 = follow the device). */
    val appRotation = int("mAppRotate") { 0 }
    /** Press back twice to leave. */
    val doubleBack = bool("mDoubleBack") { false }
    /** Notification for the last tab. */
    val lastNoti = bool("mLastNoti") { false }
    /** Measured status bar height. */
    val statusHeight = int("mStatusHeight") { 0 }
    /** [statusHeight] has been measured. */
    val statusConfirmed = bool("mStatusConfirm") { false }
    /** Measured navigation bar height. */
    val naviHeight = int("mNaviHeight2") { 0 }
    /** [naviHeight] has been measured. */
    val naviConfirmed = bool("mNaviConfirm") { false }
    /** Main menu style. */
    val menuType = int("mMenuType") { 4 }
    /** Main menu columns in portrait. */
    val menuColumns = int("mMenuPort") { 5 }
    /** Last main menu page. */
    val menuPage = int("mMenuPage") { 0 }
    /** Main menu items. */
    val menuItems = string("mMenuItems") { ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.STANDARD_MENU }
    /** Main menu bottom row. */
    val midItems = string("mMidItems") { ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.STANDARD_QUICK }
    /** The two free buttons of the menu's top row, between Web Filter and Settings ("0" for an empty one). */
    val headItems = string("mHeadItems") { ch.opumlabs.opumbrowser.ui.browser.MenuCatalog.STANDARD_HEAD }
    /** Top bar buttons. */
    /** The reload button sits in the address pill, so the default top bar no longer has its own (2026-11-19). */
    val topItems = string("mTopItems") { "63,1,31" }
    /** Bottom bar buttons. */
    val botItems = string("mBotItems") { "26,27,28,29,30,2" }
    /** Bottom bar long-press actions. */
    val botLongs = string("mBotLongs") { "86,86,44,45,70,65" }
    /** [moveOldLongs] has run. */
    private val longsMoved = bool("mLongsMoved") { false }
    /** Button swipes toward the page, by button id ([ch.opumlabs.opumbrowser.pref.BarSwipes], 2026-12-06). */
    val barSwipes = string("mBarSwipes") { "" }
    /** The bottom bar's swipe-up actions by place, before [barSwipes]: moved over once by [moveOldSwipes], then removed. */
    private val oldBotSwipe = string("mBotSwipe") { "" }
    /** A short line on the page side of each button that has a swipe (Settings › Gestures). */
    val swipeMarks = bool("mSwipeMarks") { true }
    /** Button groups on the bars: `2000:3,44,45;2001:12,13` (see ui/browser/BarGroups, 2026-11-20). */
    val barGroups = string("mBarGroups") { "" }
    /** Address bar icons. */
    /**
     * The extra buttons of the address bar while typing, in order: 1 QR code, 2 voice. 0 (the "https:// / www." menu) was
     * removed on 2026-11-27 and is skipped where older settings still list it ([addrIds]).
     */
    val addrItems = string("mAddrItems2") { "1,2" }

    /** [addrItems] without the removed button 0. */
    fun addrIds(): IntArray? = ch.opumlabs.opumbrowser.main.TextFormat.parseIntList(addrItems.value)?.filter { it in 1..2 }?.toIntArray()
    /** The bookmark widget's data. */
    val widgetBook = string("mWidgetBook") { "" }

    /** The SSH client (2026-12-06; Settings › General): the menu action, `ssh://` addresses and the SSH row. Off until turned on. */
    val sshOn = bool("mSshOn") { false }
    /** The SSH terminal's text size in sp (pinch to change). */
    val sshFont = int("mSshFont") { 13 }
    /** Keep the screen on while an SSH session is in front. */
    val sshKeepAwake = bool("mSshAwake") { true }
    /** The terminal's colours (2026-12-07): "" = follow the app theme, else a `ssh.TerminalThemes` id. */
    val sshColors = string("mSshColors") { "" }
    /** The SFTP file browser (2026-12-07): hidden files shown, and its order (`ssh.SftpFiles` SORT_*). Its ⋮ menu, not a settings row. */
    val sftpHidden = bool("mSftpHidden") { false }
    val sftpSort = int("mSftpSort") { 0 }
    /** The SSH session overview's pinch steps (columns, like the tab overview's `ZoneSettings.tabZoom`; 2026-12-06). */
    val sshZoom = int("mSshZoom") { 0 }
    /** The SSH key row's keys by row (`ssh.SshKeyRowLayout`; "" = its default; 2026-12-06, Toolbars & controls). */
    val sshKeyRows = string("mSshKeyRows") { "" }
    /** The user's own keys of the SSH key row (a label that types a text). */
    val sshOwnKeys = string("mSshOwnKeys") { "" }
    /** How many key rows are always shown (1 or 2); the others open with the row's arrow. */
    val sshKeyShown = int("mSshKeyShown") { 1 }

    override fun afterLoad() {
        // menu clean-up (2026-11-19): the old default layout becomes the new one; retired "Not used" ids are dropped
        val catalog = ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
        val menu = if (menuItems.value == catalog.OLD_MENU) catalog.STANDARD_MENU
            else TextFormat.joinIntList(catalog.clean(TextFormat.parseIntList(menuItems.value))) ?: menuItems.value
        val quick = if (midItems.value == catalog.OLD_QUICK) catalog.STANDARD_QUICK
            else TextFormat.joinIntList(catalog.clean(TextFormat.parseIntList(midItems.value))) ?: midItems.value
        if (menu != menuItems.value || quick != midItems.value) editLocal { set(menuItems, menu); set(midItems, quick) }
        // PrefMain.r reloads the file while this marker is empty
        PrefMain.loadedTag = "PrefMain"
    }

    /**
     * Holding Back or Forward opened the whole history; since 2026-12-25 it is this tab's (action 86, with a way on to
     * the whole one). Bars that still have the old presets change once, also from a restored older backup; a choice of
     * the user's own stays, and so does the whole history when it is picked again afterwards.
     */
    fun moveOldLongs(context: Context?) {
        if (longsMoved.value) return
        val moved = movedLongs(botLongs.value)
        edit(context) {
            if (moved != botLongs.value.orEmpty()) set(botLongs, moved)
            set(longsMoved, true)
        }
    }

    internal fun movedLongs(stored: String?): String = when (stored) {
        "3,3,44,45,70,65" -> "86,86,44,45,70,65"
        "3,3,51,70,65" -> "86,86,51,70,65"
        else -> stored.orEmpty()
    }

    /**
     * The bottom bar's old swipe-up actions (by place) become button swipes (by id) once, also from a restored older
     * backup; buttons that have a swipe already keep it. The old key is removed afterwards.
     */
    fun moveOldSwipes(context: Context?) {
        val old = oldBotSwipe.value
        if (old.isNullOrEmpty()) return
        val moved = ch.opumlabs.opumbrowser.pref.BarSwipes.migrate(botItems.value, old)
        val map = LinkedHashMap(moved)
        map.putAll(ch.opumlabs.opumbrowser.pref.BarSwipes.parse(barSwipes.value))
        edit(context) { set(barSwipes, ch.opumlabs.opumbrowser.pref.BarSwipes.format(map)) }
        reset(context, listOf(oldBotSwipe))
    }
}
