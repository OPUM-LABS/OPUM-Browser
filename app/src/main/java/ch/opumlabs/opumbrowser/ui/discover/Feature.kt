package ch.opumlabs.opumbrowser.ui.discover

import android.content.Context
import androidx.annotation.StringRes
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.backup.AutoBackup
import ch.opumlabs.opumbrowser.pref.FeatureSwitch
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.FloatSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import ch.opumlabs.opumbrowser.pref.store.ReadSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.quick.DailyPicture
import ch.opumlabs.opumbrowser.ui.browser.MenuCatalog
import ch.opumlabs.opumbrowser.ui.lists.HighlightsActivity
import ch.opumlabs.opumbrowser.ui.lists.PageWatchActivity
import ch.opumlabs.opumbrowser.ui.lists.ReadLaterActivity
import ch.opumlabs.opumbrowser.ui.settings.SettingsPage
import ch.opumlabs.opumbrowser.ui.tips.Tip
import ch.opumlabs.opumbrowser.ui.tips.TipManager
import ch.opumlabs.opumbrowser.web.TryIt

/** The sections of the Discover page. */
enum class FeatureGroup(@param:StringRes val title: Int) {
    ONE_HANDED(R.string.discover_one_handed),
    TABS(R.string.set_tabs),
    READING(R.string.discover_reading),
    SAFETY(R.string.discover_safety),
    TOOLS(R.string.discover_tools),
}

/** What a card's button does. */
sealed class FeatureControl {
    /** On or off on the card; [page] holds its settings, at the row titled [row] (0 = the top). */
    class OnOff(val page: Int, @param:StringRes val row: Int = 0) : FeatureControl()
    /** Runs [action] in the browser (a menu action or one of [TryIt]'s); [needsPage]: not on the start page. */
    class Try(val action: Int, val needsPage: Boolean = false, val page: Int = 0, @param:StringRes val row: Int = 0) : FeatureControl()
    /** Opens a screen: a list ("Open list"), or another [label] (the text editor's "New text file"). */
    class ItsList(val screen: Class<*>, @param:StringRes val label: Int = R.string.read_later_open) : FeatureControl()
    /** Opens the settings page that sets it up. */
    class SetUp(val page: Int, @param:StringRes val row: Int = 0) : FeatureControl()
}

/**
 * The cards of the Discover page (Settings › Discover, 2026-12-12; list and texts approved by the owner), in the order
 * shown. A new feature worth finding gets a card here: its title, one sentence, its button and, in [FeatureSketch], a
 * drawing; the settings search finds it by itself. Its [since] makes the update tell of it.
 */
enum class Feature(
    val group: FeatureGroup,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    val control: FeatureControl,
    /** The round of cards it came with: give new cards [NEWEST] + 1 and raise that, then an update points them out. */
    val since: Int = 1,
) {
    STICK(FeatureGroup.ONE_HANDED, R.string.scroll_stick, R.string.discover_stick, FeatureControl.OnOff(SettingsPage.SCROLL_STICK)),
    BUTTON_SWIPES(FeatureGroup.ONE_HANDED, R.string.discover_swipes_title, R.string.discover_swipes, FeatureControl.SetUp(SettingsPage.LAYOUT)),
    GESTURES(FeatureGroup.ONE_HANDED, R.string.discover_gestures_title, R.string.discover_gestures, FeatureControl.SetUp(SettingsPage.GESTURE)),
    BARS(FeatureGroup.ONE_HANDED, R.string.discover_bars_title, R.string.discover_bars, FeatureControl.SetUp(SettingsPage.LAYOUT)),

    SPLIT(FeatureGroup.TABS, R.string.split_screen, R.string.discover_split, FeatureControl.Try(MenuCatalog.SPLIT, page = SettingsPage.TAB_OPEN, row = R.string.split_links)),
    TAB_BAR(FeatureGroup.TABS, R.string.discover_tab_bar_title, R.string.discover_tab_bar, FeatureControl.OnOff(SettingsPage.TAB_BAR)),
    WORKSPACES(FeatureGroup.TABS, R.string.workspaces, R.string.discover_workspaces, FeatureControl.SetUp(SettingsPage.WORKSPACES)),
    OVERVIEW(FeatureGroup.TABS, R.string.hd_tab_overview, R.string.discover_overview, FeatureControl.Try(30, page = SettingsPage.TAB_BAR, row = R.string.hd_tab_overview)),

    TAB_TRAIL(FeatureGroup.TABS, R.string.tab_trail, R.string.discover_trail, FeatureControl.Try(MenuCatalog.TAB_TRAIL), since = 3),

    READER(FeatureGroup.READING, R.string.reader_mode, R.string.discover_reader, FeatureControl.Try(31, needsPage = true)),
    READ_LATER(FeatureGroup.READING, R.string.read_later, R.string.discover_read_later, FeatureControl.ItsList(ReadLaterActivity::class.java)),
    HIGHLIGHTS(FeatureGroup.READING, R.string.discover_highlights_title, R.string.discover_highlights, FeatureControl.ItsList(HighlightsActivity::class.java)),
    WATCH(FeatureGroup.READING, R.string.discover_watch_title, R.string.discover_watch, FeatureControl.ItsList(PageWatchActivity::class.java)),

    WEB_FILTER(FeatureGroup.SAFETY, R.string.clean_mode, R.string.discover_filter, FeatureControl.SetUp(SettingsPage.CLEAN)),
    APP_LOCK(FeatureGroup.SAFETY, R.string.app_lock, R.string.discover_lock, FeatureControl.SetUp(SettingsPage.SECURITY, R.string.app_lock)),
    BACKUPS(FeatureGroup.SAFETY, R.string.auto_backup, R.string.discover_backup, FeatureControl.SetUp(SettingsPage.BACKUP, R.string.auto_backup)),

    SSH(FeatureGroup.TOOLS, R.string.ssh_setting, R.string.discover_ssh, FeatureControl.OnOff(SettingsPage.GENERAL, R.string.ssh_setting)),
    BACK_PLAY(FeatureGroup.TOOLS, R.string.back_play, R.string.discover_back_play, FeatureControl.OnOff(SettingsPage.MEDIA, R.string.back_play)),
    TEXT_EDITOR(FeatureGroup.TOOLS, R.string.text_editor, R.string.discover_editor, FeatureControl.ItsList(ch.opumlabs.opumbrowser.ui.viewer.TextEditorActivity::class.java, R.string.text_new), since = 2),
    LONG_SHOT(FeatureGroup.TOOLS, R.string.discover_shot_title, R.string.discover_shot, FeatureControl.Try(TryIt.LONG_SHOT, needsPage = true)),
    START_PAGE(FeatureGroup.TOOLS, R.string.start_page, R.string.discover_start, FeatureControl.SetUp(SettingsPage.QUICK)),
    DAILY_PICTURE(FeatureGroup.TOOLS, R.string.daily_picture, R.string.discover_daily, FeatureControl.OnOff(SettingsPage.QUICK, R.string.daily_picture));

    /** Came with an update since the user last looked ([seen]); someone who never looked knows none of them: no labels. */
    fun isNew(seen: Int): Boolean = seen > 0 && since > seen

    /** In use now, for the features where the app can tell; the others never get a tick. */
    fun inUse(context: Context): Boolean = when (this) {
        STICK -> FloatSettings.stickOn.value
        BUTTON_SWIPES -> !MainSettings.barSwipes.value.isNullOrEmpty()
        TAB_BAR -> BrowserSettings.tabBar.value != 0
        WORKSPACES -> Workspaces.all().isNotEmpty()
        WEB_FILTER -> BrowserSettings.adsBlock.value
        APP_LOCK -> SecretSettings.lockType.value != 0
        BACKUPS -> AutoBackup.state(context).on
        SSH -> MainSettings.sshOn.value
        BACK_PLAY -> ZoneSettings.backPlay.value
        DAILY_PICTURE -> DailyPicture.enabled()
        GESTURES, BARS, SPLIT, OVERVIEW, TAB_TRAIL, READER, READ_LATER, HIGHLIGHTS, WATCH, TEXT_EDITOR, LONG_SHOT, START_PAGE -> false
    }

    /** Turns a card with a switch ([FeatureControl.OnOff]) on or off, as its settings page does. */
    fun turn(context: Context, on: Boolean) {
        when (this) {
            STICK -> FloatSettings.edit(context) { set(FloatSettings.stickOn, on) }
            TAB_BAR -> FeatureSwitch.tabBar(context, on)
            SSH -> MainSettings.edit(context) { set(MainSettings.sshOn, on) }
            BACK_PLAY -> FeatureSwitch.backPlay(context, on)
            DAILY_PICTURE -> FeatureSwitch.dailyPicture(context, on)
            else -> {}
        }
    }

    companion object {
        /** The highest [since] of all cards. */
        const val NEWEST = 3

        /** The Discover page holds cards the user has not seen. */
        fun anyUnseen(seen: Int): Boolean = seen < NEWEST

        /** The Discover page was opened: no dot any more, and no tip about it. */
        fun opened(context: Context) {
            if (anyUnseen(ReadSettings.featuresSeen.value)) ReadSettings.edit(context) { set(ReadSettings.featuresSeen, NEWEST) }
            TipManager.markSeen(context, Tip.DISCOVER)
        }
    }
}
